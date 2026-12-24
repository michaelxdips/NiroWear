package com.nirowear.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nirowear.FailureToken
import com.nirowear.provider.ProviderError
import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ProviderType
import com.nirowear.provider.ReasoningEffort
import com.nirowear.provider.SafeProviderException
import com.nirowear.provider.SecretValue
import com.nirowear.security.CredentialPromotionProbe
import com.nirowear.security.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

private val Context.providerData by preferencesDataStore("providers")

/** Bounded like the History flow: a transient read may self-heal, a broken store must not spin. */
private const val MAX_READ_RETRIES = 3L

/** Maximum recent math palette key IDs persisted across sessions. */
internal const val MAX_MATH_MRU_STORED = 12

/** Maximum recent model IDs remembered per provider profile. */
internal const val MAX_RECENT_MODELS_PER_PROFILE = 6

enum class VoiceLanguagePref {
    AUTO,
    ENGLISH,
    INDONESIAN,
    SYSTEM,
    ;

    fun next(): VoiceLanguagePref = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromStored(raw: String?): VoiceLanguagePref = entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

private val credentialRefPattern = Regex("[a-f0-9-]{36}")

enum class ReaderTextSize(
    val scale: Float,
) {
    COMPACT(0.88f),
    STANDARD(1.0f),
    LARGE(1.15f),
    ;

    fun next(): ReaderTextSize = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromStored(raw: String?): ReaderTextSize = entries.firstOrNull { it.name == raw } ?: STANDARD
    }
}

data class ProviderSettingsState(
    val profiles: List<ProviderProfile> = emptyList(),
    val selectedId: String? = null,
    val error: String? = null,
    val textSize: ReaderTextSize = ReaderTextSize.STANDARD,
    val mathKeyboardEnabled: Boolean = false,
    val mathMruIds: List<String> = emptyList(),
    val voiceLanguagePref: VoiceLanguagePref = VoiceLanguagePref.AUTO,
    val recentModelsByProfile: Map<String, List<String>> = emptyMap(),
    val reasoningOverrides: Map<String, List<ReasoningEffort>> = emptyMap(),
) {
    val selected: ProviderProfile? get() = profiles.find { it.id == selectedId }
}

internal fun reasoningOverrideKey(
    profileId: String,
    baseUrl: String,
    modelId: String,
): String = "$profileId|$baseUrl|$modelId"

class ProviderSettings(
    context: Context,
    private val secrets: SecretStore,
) {
    private val store = context.providerData
    private val profilesKey = stringPreferencesKey("profiles_v1")
    private val selectedKey = stringPreferencesKey("selected_profile")
    private val textSizeKey = stringPreferencesKey("reader_text_size")
    private val mathKeyboardKey = booleanPreferencesKey("math_keyboard_enabled")
    private val mathMruKey = stringPreferencesKey("math_mru_ids")
    private val voiceLanguagePrefKey = stringPreferencesKey("voice_language_pref")
    private val recentModelsKey = stringPreferencesKey("recent_models_by_profile")
    private val reasoningOverridesKey = stringPreferencesKey("reasoning_overrides_v1")
    private val mutex = Mutex()
    val state =
        store.data
            // A failing READ is not a broken document. `.catch` below reported it and then COMPLETED
            // the flow, and a completed flow emits nothing ever again: one transient DataStore I/O
            // error left the provider screen showing "unavailable" for the rest of the visit, with no
            // retry affordance. DataStore re-reads on the next collection, so bounded retries make a
            // transient error self-heal; a store that is genuinely broken still ends in that message.
            .retryWhen { error, attempt ->
                if (error is CancellationException) throw error
                if (attempt >= MAX_READ_RETRIES) return@retryWhen false
                delay(1000L shl attempt.coerceAtMost(2L).toInt())
                true
            }.map { prefs ->
                try {
                    val profiles = decode(prefs[profilesKey] ?: "[]")
                    ProviderSettingsState(
                        profiles = profiles,
                        selectedId = readableSelection(profiles, prefs[selectedKey]),
                        textSize = ReaderTextSize.fromStored(prefs[textSizeKey]),
                        mathKeyboardEnabled = prefs[mathKeyboardKey] ?: false,
                        mathMruIds = decodeMathMruIds(prefs[mathMruKey]),
                        voiceLanguagePref = VoiceLanguagePref.fromStored(prefs[voiceLanguagePrefKey]),
                        recentModelsByProfile = decodeRecentModelsByProfile(prefs[recentModelsKey]),
                        reasoningOverrides = decodeReasoningOverrides(prefs[reasoningOverridesKey]),
                    )
                } catch (
                    _: Exception,
                ) {
                    ProviderSettingsState(
                        error = FailureToken.SETTINGS_UNREADABLE,
                    )
                }
            }.catch { error ->
                if (error is CancellationException) throw error
                emit(
                    ProviderSettingsState(
                        error = FailureToken.SETTINGS_UNAVAILABLE,
                    ),
                )
            }

    suspend fun recover() =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val prefs = store.data.first()
                val raw = prefs[profilesKey] ?: "[]"
                val valid = runCatching { decode(raw) }.isSuccess
                // Same rule as save(): refs of entries this build cannot parse are still referenced,
                // so recover() must not delete their ciphertext either.
                if (valid) {
                    secrets.cleanup(referencedCredentialRefs(raw))
                }
            }
        }

    suspend fun save(
        profile: ProviderProfile,
        newSecret: SecretValue?,
        validateReplacement: (
            suspend (ProviderProfile, SecretValue) -> ProviderError?
        )? = null,
    ) = mutex.withLock {
        withContext(Dispatchers.IO) {
            require(profile.displayName.isNotBlank() && profile.displayName.length <= 100) {
                "Display name required"
            }
            require(profile.selectedModelId.isNotBlank() && profile.selectedModelId.length <= 256) {
                "Selected model ID required"
            }
            val current = state.first()
            check(current.error == null) { "Provider settings unavailable" }
            val previous = current.profiles.find { it.id == profile.id }
            require(newSecret != null || previous != null) { "API key required" }
            require(
                previous == null || newSecret == null || validateReplacement != null,
            ) { "Replacement validation required" }
            // The elvis must stay INSIDE the null-secret branch. Hoisting it would throw whenever a
            // brand-new provider is added (newSecret != null, previous == null), which is a normal
            // flow, not an unreachable state.
            val ref =
                if (newSecret == null) {
                    val prev = previous ?: error("unreachable: newSecret == null requires previous != null")
                    prev.credentialRef
                } else {
                    UUID.randomUUID().toString()
                }
            if (newSecret != null) secrets.save(ref, newSecret)
            var promoted = false
            var cleaned = true
            try {
                if (newSecret != null) CredentialPromotionProbe.reached("CANDIDATE_WRITTEN")
                if (newSecret != null) {
                    val candidate = secrets.read(ref)
                    // Only a REPLACEMENT needs validation against the previous profile. Adding a
                    // brand-new provider has previous == null and legitimately passes no validator,
                    // so requiring one unconditionally crashes the normal add-provider path.
                    // The require() above only guarantees a validator when previous != null.
                    if (previous != null) {
                        val validate =
                            validateReplacement
                                ?: error("unreachable: require() guarantees a validator when previous != null")
                        validate(profile, candidate)?.let { throw SafeProviderException(it) }
                    }
                }
                if (newSecret != null) CredentialPromotionProbe.reached("CANDIDATE_VALIDATED")
                currentCoroutineContext().ensureActive()
                withContext(NonCancellable) {
                    store.edit { prefs ->
                        val raw = prefs[profilesKey] ?: "[]"
                        val persisted =
                            profile.copy(
                                credentialRef = ref,
                                allowLanHttp =
                                    profile.allowLanHttp && profile.type == ProviderType.OPENAI_COMPATIBLE,
                            )
                        val decoded = decode(raw)
                        val existingIdx = decoded.indexOfFirst { it.id == profile.id }
                        val profiles =
                            if (existingIdx >= 0) {
                                decoded.toMutableList().apply { set(existingIdx, persisted) }
                            } else {
                                decoded + persisted
                            }
                        // Preserve entries this build cannot decode instead of erasing them: an erased
                        // entry loses its credential reference, and cleanup would then delete its key.
                        prefs[profilesKey] = encodePreserving(profiles, raw)
                        // Selecting is a separate, explicit action (select()). Replacing a key on an
                        // existing profile must not retarget the next send: editing provider B while
                        // A is active used to silently make B the active provider and model, which is
                        // exactly the "never silently change a model" rule.
                        //
                        // "Brand-new profile" is NOT the same as "nothing is selected". A new profile
                        // mints a fresh id, so `previous == null` was true every time one was ADDED, and
                        // adding B while A worked silently moved the next send to B with only "Saved
                        // securely." as feedback. The selection is defaulted only when no selection
                        // exists at all; otherwise the user picks with select().
                        if (previous == null && !prefs.contains(selectedKey)) prefs[selectedKey] = profile.id
                    }
                    promoted = true
                }
            } finally {
                withContext(NonCancellable) {
                    try {
                        if (promoted && newSecret != null) CredentialPromotionProbe.reached("REFERENCE_PROMOTED")
                        if (!promoted && newSecret != null) secrets.delete(ref)
                        // Referenced refs, INCLUDING entries this build cannot parse: cleanup deletes
                        // anything absent from this set, so a dropped entry must still count.
                        secrets
                            .cleanup(
                                referencedCredentialRefs(store.data.first()[profilesKey] ?: "[]"),
                            )
                        if (newSecret != null && promoted) CredentialPromotionProbe.reached("OLD_PAYLOAD_CLEANED")
                    } catch (error: Exception) {
                        if (!promoted) throw error
                        cleaned = false // Metadata committed; never report that previous credential survived.
                    }
                }
            }
            cleaned
        }
    }

    suspend fun select(id: String) =
        mutex.withLock {
            store.edit { prefs ->
                require(decode(prefs[profilesKey] ?: "[]").any { it.id == id })
                prefs[selectedKey] = id
            }
        }

    /**
     * Updates only the active model's reasoning preference. [effort] is null for "Default" (omit the
     * provider field entirely). The capability check happens at discovery/UI time; this stores the
     * user's explicit choice without touching the selection or credentials.
     */
    suspend fun setReasoningEffort(
        id: String,
        effort: ReasoningEffort?,
    ) = mutex.withLock {
        store.edit { prefs ->
            val raw = prefs[profilesKey] ?: "[]"
            val decoded = decode(raw)
            require(decoded.any { it.id == id }) { "Provider not found" }
            val updated =
                decoded.map { profile ->
                    if (profile.id == id) profile.copy(reasoningEffort = effort) else profile
                }
            prefs[profilesKey] = encodePreserving(updated, raw)
        }
    }

    /** Stores (or clears, when null/empty) a user-curated effort list for one profile+base+model. */
    suspend fun setReasoningOverride(
        profileId: String,
        baseUrl: String,
        modelId: String,
        efforts: List<ReasoningEffort>?,
    ) = mutex.withLock {
        store.edit { prefs ->
            val key = reasoningOverrideKey(profileId, baseUrl, modelId)
            val current = decodeReasoningOverrides(prefs[reasoningOverridesKey]).toMutableMap()
            val cleaned =
                efforts
                    ?.distinct()
                    ?.sortedBy { it.ordinal }
                    ?.takeIf { it.isNotEmpty() }
            if (cleaned == null) current.remove(key) else current[key] = cleaned
            prefs[reasoningOverridesKey] = encodeReasoningOverrides(current)
        }
    }

    suspend fun setTextSize(size: ReaderTextSize) =
        mutex.withLock {
            store.edit { prefs ->
                prefs[textSizeKey] = size.name
            }
        }

    suspend fun setMathKeyboardEnabled(enabled: Boolean) =
        mutex.withLock {
            store.edit { prefs ->
                prefs[mathKeyboardKey] = enabled
            }
        }

    suspend fun setVoiceLanguagePref(pref: VoiceLanguagePref) =
        mutex.withLock {
            store.edit { prefs ->
                prefs[voiceLanguagePrefKey] = pref.name
            }
        }

    /** Records [modelId] at the front of [profileId]'s recent-model history (capped at [MAX_RECENT_MODELS_PER_PROFILE]). */
    suspend fun recordRecentModel(
        profileId: String,
        modelId: String,
    ) {
        val cleanProfile = profileId.trim()
        val cleanModel = modelId.trim()
        if (cleanProfile.isEmpty() || cleanModel.isEmpty() || cleanModel.length > 256) return
        mutex.withLock {
            store.edit { prefs ->
                val current = decodeRecentModelsByProfile(prefs[recentModelsKey]).toMutableMap()
                val updatedForProfile =
                    (listOf(cleanModel) + current[cleanProfile].orEmpty())
                        .distinct()
                        .take(MAX_RECENT_MODELS_PER_PROFILE)
                current[cleanProfile] = updatedForProfile
                prefs[recentModelsKey] = encodeRecentModelsByProfile(current)
            }
        }
    }

    /** Prepends [id] to the persisted math-palette MRU list, deduplicating and capping at [MAX_MATH_MRU_STORED]. */
    suspend fun recordMathMru(id: String) {
        val entry =
            com.nirowear.chat.MathPalette
                .canonicalMruId(id) ?: return
        mutex.withLock {
            store.edit { prefs ->
                val current = decodeMathMruIds(prefs[mathMruKey])
                val updated = (listOf(entry) + current).distinct().take(MAX_MATH_MRU_STORED)
                prefs[mathMruKey] = updated.joinToString(",")
            }
        }
    }

    suspend fun delete(id: String) =
        mutex.withLock {
            withContext(Dispatchers.IO + NonCancellable) {
                val current = state.first()
                check(current.error == null) { "Provider settings unavailable" }
                if (current.profiles.none { it.id == id }) return@withContext
                val updated =
                    store.edit { prefs ->
                        // Encode from the document as it is NOW, and carry forward entries this build
                        // cannot decode — otherwise removing one provider silently erases the others'
                        // unreadable entries and takes their keys with them.
                        val raw = prefs[profilesKey] ?: "[]"
                        val kept = decode(raw).filterNot { it.id == id }
                        prefs[profilesKey] = encodePreserving(kept, raw)
                        // Deleting the ACTIVE provider used to just drop the selection, leaving the app
                        // with no provider and nothing on screen saying so until the next send failed.
                        // Fall back to the first survivor so chatting keeps working.
                        //
                        // `storedIds` matters: a selection can name a profile this build cannot DECODE
                        // (a newer provider type, a missing field). Comparing against the decoded list
                        // alone treated that as "gone" and overwrote the stored choice with
                        // `remaining.first()`, so the user's real selection was destroyed by deleting an
                        // unrelated provider — the opposite of what readableSelection promises.
                        val selection = nextSelection(kept, prefs[selectedKey], id, storedIds(raw))
                        if (selection != null) prefs[selectedKey] = selection else prefs.remove(selectedKey)
                        val recent = decodeRecentModelsByProfile(prefs[recentModelsKey])
                        if (id in recent) {
                            prefs[recentModelsKey] = encodeRecentModelsByProfile(recent - id)
                        }
                        val overrides = decodeReasoningOverrides(prefs[reasoningOverridesKey])
                        if (overrides.keys.any { it.startsWith("$id|") }) {
                            prefs[reasoningOverridesKey] =
                                encodeReasoningOverrides(overrides.filterKeys { !it.startsWith("$id|") })
                        }
                    }
                // Same rule as save() and recover(): cleanup deletes any ciphertext whose ref is absent, so
                // the set must include entries this build cannot parse. Using the decoded refs here
                // meant deleting one provider could also destroy the stored key of an entry that was
                // merely unreadable.
                secrets.cleanup(referencedCredentialRefs(updated[profilesKey] ?: "[]"))
            }
        }

    internal fun encodeOne(p: ProviderProfile) =
        buildJsonObject {
            put("id", p.id)
            put("type", p.type.name)
            put("name", p.displayName)
            put("base", p.baseUrl)
            put("model", p.selectedModelId)
            put("credentialRef", p.credentialRef)
            if (p.allowLanHttp) put("allowLanHttp", true)
            p.reasoningEffort?.let { put("effort", it.wire) }
        }

    /**
     * Serialise [profiles], carrying forward any RAW element this build cannot decode.
     *
     * The reason this exists: `encode(decode(x))` silently deletes every entry decode rejected. That is
     * how the cleanup fix was defeated — the unparsable entry was erased from the document FIRST, so by
     * the time `referencedCredentialRefs` looked, its ref was gone and `SecretStore.cleanup` deleted
     * its ciphertext (no plaintext fallback, so permanently). Keeping the raw element keeps both the
     * profile for a future build and the credential reference alive.
     *
     * An element is preserved only if it is genuinely undecodable; anything decodable is replaced by
     * the canonical encoding above.
     */
    internal fun encodePreserving(
        profiles: List<ProviderProfile>,
        previous: String,
    ): String {
        val known = profiles.map { it.credentialRef }.toSet()
        val preserved =
            runCatching { Json.parseToJsonElement(previous).jsonArray }
                .getOrDefault(JsonArray(emptyList()))
                .filter { element ->
                    val ref =
                        runCatching {
                            element.jsonObject
                                .getValue("credentialRef")
                                .jsonPrimitive.content
                        }.getOrNull()
                    ref != null && ref !in known && credentialRefPattern.matches(ref) &&
                        runCatching { decodeOne(element) }.isFailure
                }
        return JsonArray(profiles.map { encodeOne(it) } + preserved).toString()
    }

    /**
     * Per-element decoding.
     *
     * Previously any single bad element (an unknown `type` after an enum change, one missing field,
     * one malformed ref) threw for the whole array. The state then reported "settings unreadable"
     * with an EMPTY profile list, and every writer re-decodes that same poisoned value before it can
     * write, so nothing could repair it: the app was permanently unconfigurable while the ciphertext
     * for every profile still sat on disk with no reference to it. Dropping only the broken entries
     * keeps the rest usable and keeps their credential references alive.
     *
     * A parse failure of the whole document is still fatal — that is real corruption of the envelope,
     * not of one entry.
     */
    private fun decode(source: String): List<ProviderProfile> =
        Json.parseToJsonElement(source).jsonArray.mapNotNull { element ->
            runCatching { decodeOne(element) }.getOrNull()
        }

    private fun decodeOne(element: kotlinx.serialization.json.JsonElement): ProviderProfile {
        val p = element.jsonObject

        fun field(name: String): String {
            val value = p.getValue(name).jsonPrimitive
            require(value.isString) { "Invalid profile field" }
            return value.content
        }
        val ref = field("credentialRef")
        require(credentialRefPattern.matches(ref)) { "Invalid credential reference" }
        val type = ProviderType.valueOf(field("type"))
        val allowLanHttp =
            type == ProviderType.OPENAI_COMPATIBLE &&
                ((p["allowLanHttp"] as? JsonPrimitive)?.booleanOrNull ?: false)
        val reasoningEffort =
            (p["effort"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
                ?.let(ReasoningEffort::fromWire)
        return ProviderProfile(
            field("id"),
            type,
            field("name"),
            field("base"),
            field("model"),
            ref,
            allowLanHttp = allowLanHttp,
            reasoningEffort = reasoningEffort,
        )
    }
}

/**
 * Every credential reference the stored document still mentions, including entries decode() dropped.
 *
 * This is what `SecretStore.cleanup` must be given. Cleanup DELETES ciphertext whose ref is absent, so
 * handing it only the successfully decoded refs turned one malformed entry into permanent key loss on
 * the next save of any provider — and there is no plaintext fallback. A ref that is mentioned in the
 * document is still referenced, whether or not this build can parse its profile.
 */
internal fun referencedCredentialRefs(source: String): Set<String> {
    val elements = Json.parseToJsonElement(source).jsonArray
    val refs = mutableSetOf<String>()
    for (element in elements) {
        // Best-effort on the ref alone: it is the only field cleanup cares about, and it stays valid
        // even when the rest of the entry cannot be decoded.
        runCatching {
            element.jsonObject
                .getValue("credentialRef")
                .jsonPrimitive.content
        }.getOrNull()?.takeIf { credentialRefPattern.matches(it) }?.let { refs += it }
    }
    return refs
}

/**
 * Selection after deleting [deletedId] from [remaining].
 *
 * Keeps the current selection when it survived; otherwise falls back to the first survivor. Returning
 * null only when nothing is left is correct there — the provider screen then shows an empty list and
 * the chat reports "Add or select provider from menu." instead of pointing at a deleted profile.
 */
internal fun nextSelection(
    remaining: List<ProviderProfile>,
    current: String?,
    deletedId: String,
    storedIds: Set<String> = emptySet(),
): String? {
    if (current != deletedId && (remaining.any { it.id == current } || current in storedIds)) return current
    return remaining.firstOrNull()?.id
}

/**
 * Every `id` in the stored document, including entries this build cannot decode. Used so a
 * selection that names an unreadable profile is not mistaken for a deleted one.
 */
internal fun storedIds(raw: String): Set<String> =
    runCatching { Json.parseToJsonElement(raw).jsonArray }
        .getOrDefault(JsonArray(emptyList()))
        .mapNotNull { element ->
            runCatching {
                element.jsonObject
                    .getValue("id")
                    .jsonPrimitive.content
            }.getOrNull()
        }.toSet()

/**
 * The selection a build can actually USE, given what it could read.
 *
 * decode() drops entries it cannot parse (an unknown `type` after a downgrade, one missing field), but
 * the stored `selected_profile` key was passed through untouched. The result was
 * `{profiles: 3, selectedId: "X", selected: null, error: null}`: the reader said "Add provider" while
 * three were listed, every send failed with "Add or select provider from menu.", and nothing ever
 * repaired it. Falling back to the first readable profile keeps the app usable; the STORED key is left
 * alone, so a build that can read the entry gets the user's real choice back.
 */
internal fun readableSelection(
    profiles: List<ProviderProfile>,
    selectedId: String?,
): String? = selectedId?.takeIf { id -> profiles.any { it.id == id } } ?: profiles.firstOrNull()?.id

/** Decodes comma-separated math-palette MRU IDs, ignoring blank entries and capping to [MAX_MATH_MRU_STORED]. */
internal fun decodeMathMruIds(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw
        .split(',')
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(MAX_MATH_MRU_STORED)
        .toList()
}

internal fun decodeReasoningOverrides(raw: String?): Map<String, List<ReasoningEffort>> {
    if (raw.isNullOrBlank()) return emptyMap()
    val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return emptyMap()
    val out = linkedMapOf<String, List<ReasoningEffort>>()
    for ((key, element) in obj) {
        if (key.isBlank()) continue
        val levels =
            runCatching { element.jsonArray }
                .getOrNull()
                ?.mapNotNull { item ->
                    ReasoningEffort.fromWire((item as? JsonPrimitive)?.takeIf { it.isString }?.content)
                }?.toList()
                ?.distinct()
                ?.sortedBy { it.ordinal }
                .orEmpty()
        if (levels.isNotEmpty()) out[key] = levels
    }
    return out
}

internal fun encodeReasoningOverrides(map: Map<String, List<ReasoningEffort>>): String =
    buildJsonObject {
        for ((key, efforts) in map) {
            if (key.isBlank()) continue
            val clean =
                efforts
                    .distinct()
                    .sortedBy { it.ordinal }
                    .takeIf { it.isNotEmpty() }
                    ?: continue
            put(key, JsonArray(clean.map { JsonPrimitive(it.wire) }))
        }
    }.toString()

internal fun decodeRecentModelsByProfile(raw: String?): Map<String, List<String>> {
    if (raw.isNullOrBlank()) return emptyMap()
    val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return emptyMap()
    val out = linkedMapOf<String, List<String>>()
    for ((profileId, element) in obj) {
        if (profileId.isBlank()) continue
        val models =
            runCatching { element.jsonArray }
                .getOrNull()
                ?.mapNotNull { item ->
                    val prim = item as? JsonPrimitive
                    if (prim != null && prim.isString) prim.content.trim().takeIf { it.isNotEmpty() } else null
                }?.distinct()
                ?.take(MAX_RECENT_MODELS_PER_PROFILE)
                .orEmpty()
        if (models.isNotEmpty()) out[profileId] = models
    }
    return out
}

internal fun encodeRecentModelsByProfile(map: Map<String, List<String>>): String =
    buildJsonObject {
        for ((profileId, models) in map) {
            if (profileId.isBlank()) continue
            val clean =
                models
                    .asSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(MAX_RECENT_MODELS_PER_PROFILE)
                    .toList()
            if (clean.isNotEmpty()) {
                put(profileId, JsonArray(clean.map(::JsonPrimitive)))
            }
        }
    }.toString()
