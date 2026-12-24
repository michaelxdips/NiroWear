package com.nirowear.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Generic [OI]-compatible Chat Completions adapter.
 *
 * HTTP framing, redirects, idle timeout and cancellation live in [ProviderHttp], shared with the
 * three native adapters. This file used to carry its own copy of that loop; the copy drifted (its
 * own hardcoded idle value, different EOF classification) and is gone.
 */
class OpenAiCompatibleProvider(
    client: OkHttpClient = providerHttpClient(),
    private val allowLocalHttp: Boolean = false,
) : LlmProvider {
    private val http = ProviderHttp(client)
    private val modelsDev = ModelsDevCatalog(http)

    override suspend fun validate(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ProviderError? = validateWithProbe(profile, secret)

    override suspend fun listModels(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ModelDiscoveryResult =
        try {
            val request =
                Request
                    .Builder()
                    .url(Endpoints.compatible(profile.baseUrl, "models", allowLocalHttp, profile.allowLanHttp))
                    .header("Authorization", "Bearer ${secret.forRequest()}")
                    .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp, profile.allowLanHttp))
                    .build()
            val body =
                http.fetch(
                    request,
                    maxBytes = 8L * 1024L * 1024L,
                    decodeError = { _, errBody -> openAiHttpError(errBody) },
                )
            val entries = compatibleModelEntries(Json.parseToJsonElement(body))
            val ids =
                entries
                    .mapNotNull { (it as? JsonObject)?.get("id").stringOrNull() }
                    .filter { it.isNotBlank() && it.length <= 256 }
                    .distinct()
                    .sorted()
            // ponytail: 10k discovered IDs; raise after watch picker/heap acceptance.
            require(ids.size <= 10_000)
            if (ids.isEmpty()) {
                ModelDiscoveryResult.Unavailable(ProviderError.PROTOCOL)
            } else {
                ModelDiscoveryResult.Models(ids)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SafeProviderException) {
            ModelDiscoveryResult.Unavailable(error.error)
        } catch (_: Exception) {
            ModelDiscoveryResult.Unavailable(ProviderError.PROTOCOL)
        }

    override suspend fun reasoningEfforts(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ReasoningEffortSupport {
        val normalizedBase =
            try {
                Endpoints.normalize(profile.baseUrl, allowLocalHttp, profile.allowLanHttp)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return ReasoningEffortSupport.Unavailable(ProviderError.PROTOCOL)
            }
        when (val catalog = modelsDev.lookup(normalizedBase, profile.selectedModelId)) {
            is ModelsDevLookup.Found -> {
                return ReasoningEffortSupport.Supported(catalog.efforts, catalog.defaultEffort)
            }

            ModelsDevLookup.NoEffort -> {
                return ReasoningEffortSupport.Unsupported
            }

            ModelsDevLookup.NotFound -> {
                Unit
            }
        }
        when (val metadata = fetchProviderReasoningCapability(profile, normalizedBase, secret)) {
            is CompatibleCapability.Supported -> {
                return ReasoningEffortSupport.Supported(metadata.efforts, metadata.defaultEffort)
            }

            CompatibleCapability.Unsupported -> {
                return ReasoningEffortSupport.Unsupported
            }

            CompatibleCapability.Unknown -> {
                Unit
            }

            is CompatibleCapability.Failed -> {
                if (metadata.error != ProviderError.MODEL_UNAVAILABLE &&
                    metadata.error != ProviderError.PROTOCOL
                ) {
                    return ReasoningEffortSupport.Unavailable(metadata.error)
                }
            }
        }
        return probeProviderReasoningEfforts(profile, normalizedBase, secret)
    }

    private suspend fun fetchProviderReasoningCapability(
        profile: ProviderProfile,
        normalizedBase: String,
        secret: SecretValue,
    ): CompatibleCapability =
        try {
            val request =
                Request
                    .Builder()
                    .url(Endpoints.compatible(normalizedBase, "models", allowLocalHttp, profile.allowLanHttp))
                    .header("Authorization", "Bearer ${secret.forRequest()}")
                    .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp, profile.allowLanHttp))
                    .build()
            val body =
                http.fetch(
                    request,
                    maxBytes = 8L * 1024L * 1024L,
                    decodeError = { _, errBody -> openAiHttpError(errBody) },
                )
            val entry =
                compatibleModelEntries(Json.parseToJsonElement(body))
                    .mapNotNull { it as? JsonObject }
                    .firstOrNull { it["id"].stringOrNull() == profile.selectedModelId }
                    ?: return CompatibleCapability.Unknown
            parseCompatibleReasoningCapability(entry)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SafeProviderException) {
            CompatibleCapability.Failed(error.error)
        } catch (_: Exception) {
            CompatibleCapability.Failed(ProviderError.PROTOCOL)
        }

    private suspend fun probeProviderReasoningEfforts(
        profile: ProviderProfile,
        normalizedBase: String,
        secret: SecretValue,
    ): ReasoningEffortSupport {
        val payload =
            buildJsonObject {
                put("model", profile.selectedModelId)
                put("stream", false)
                put("max_tokens", 1)
                put("reasoning_effort", "__nirowear_probe__")
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", "ping")
                            },
                        )
                    },
                )
            }
        val request =
            Request
                .Builder()
                .url(Endpoints.compatible(normalizedBase, "chat/completions", allowLocalHttp, profile.allowLanHttp))
                .header("Authorization", "Bearer ${secret.forRequest()}")
                .header("Accept", "application/json")
                .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp, profile.allowLanHttp))
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        return try {
            val result = http.probe(request, timeoutMs = 15_000L)
            when {
                result.code == 400 || result.code == 422 -> {
                    val levels = parseSupportedEffortsFromError(result.body)
                    if (levels.isNotEmpty()) {
                        levels.supportedOrUnsupported()
                    } else if (
                        result.body.contains("does not support reasoning", ignoreCase = true) ||
                        result.body.contains("unsupported_parameter", ignoreCase = true)
                    ) {
                        ReasoningEffortSupport.Unsupported
                    } else {
                        ReasoningEffortSupport.Unavailable(ProviderError.PROTOCOL)
                    }
                }

                result.code in 200..299 -> {
                    ReasoningEffortSupport.Unavailable(ProviderError.PROTOCOL)
                }

                else -> {
                    ReasoningEffortSupport.Unavailable(openAiHttpError(result.body) ?: httpError(result.code))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SafeProviderException) {
            ReasoningEffortSupport.Unavailable(error.error)
        } catch (_: Exception) {
            ReasoningEffortSupport.Unavailable(ProviderError.PROTOCOL)
        }
    }

    override fun streamChat(
        request: ChatRequest,
        profile: ProviderProfile,
        secret: SecretValue,
    ): Flow<StreamEvent> {
        require(profile.selectedModelId.isNotBlank()) { "Model required" }
        val payload =
            buildJsonObject {
                put("model", profile.selectedModelId)
                put("stream", true)
                request.reasoningEffort?.let { effort -> put("reasoning_effort", effort.wire) }
                put(
                    "messages",
                    buildJsonArray {
                        if (request.systemInstruction.isNotBlank()) {
                            add(
                                buildJsonObject {
                                    put("role", "system")
                                    put("content", request.systemInstruction)
                                },
                            )
                        }
                        // Some strict templates reject consecutive user turns after an empty failed/stopped turn.
                        request.messages.withAlternatingRoles().forEach { message ->
                            add(
                                buildJsonObject {
                                    put("role", message.role.name.lowercase())
                                    put("content", message.rawContent)
                                },
                            )
                        }
                    },
                )
            }
        val wire =
            Request
                .Builder()
                .url(Endpoints.compatible(profile.baseUrl, "chat/completions", allowLocalHttp, profile.allowLanHttp))
                .header("Authorization", "Bearer ${secret.forRequest()}")
                .header("Accept", "text/event-stream")
                .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp, profile.allowLanHttp))
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        // A fresh decoder per collection: it is stateful (hasText across frames).
        return flow {
            emitAll(
                http.stream(wire, CompatibleStreamDecoder()::accept, decodeError = {
                    _,
                    body,
                    ->
                    openAiHttpError(body)
                }),
            )
        }
    }
}

private fun compatibleModelEntries(parsed: JsonElement): JsonArray =
    when (parsed) {
        is JsonArray -> {
            parsed
        }

        is JsonObject -> {
            parsed["data"]?.jsonArray
                ?: parsed["models"]?.jsonArray
                ?: throw IllegalStateException("Missing model array")
        }

        else -> {
            throw IllegalStateException("Unexpected model payload")
        }
    }

internal sealed interface CompatibleCapability {
    data class Supported(
        val efforts: List<ReasoningEffort>,
        val defaultEffort: ReasoningEffort? = null,
    ) : CompatibleCapability

    data object Unsupported : CompatibleCapability

    data object Unknown : CompatibleCapability

    data class Failed(
        val error: ProviderError,
    ) : CompatibleCapability
}

private fun parseEffortsCapability(
    element: JsonElement?,
    defaultElement: JsonElement? = null,
): CompatibleCapability {
    val array = element as? JsonArray ?: return CompatibleCapability.Unsupported
    val efforts =
        array
            .mapNotNull { ReasoningEffort.fromWire(it.stringOrNull()) }
            .toList()
            .canonicalEfforts()
    if (efforts.isEmpty()) return CompatibleCapability.Unsupported
    val defaultEffort = ReasoningEffort.fromWire(defaultElement?.stringOrNull())?.takeIf { it in efforts }
    return CompatibleCapability.Supported(efforts, defaultEffort)
}

/**
 * Reads explicit effort metadata from a compatible `/models` entry. Precedence follows how specific
 * the declaration is: DeepSeek-style `effort.supported_levels`, then `reasoning.supported_efforts`,
 * `reasoning_options`, and flat `reasoning_efforts` arrays. `null` never means "every level"; with no
 * explicit list the result is [CompatibleCapability.Unknown] so the caller can probe or stay hidden.
 */
internal fun parseCompatibleReasoningCapability(entry: JsonObject): CompatibleCapability {
    val effort = entry["effort"] as? JsonObject
    if (effort != null && effort.containsKey("supported_levels")) {
        return parseEffortsCapability(effort["supported_levels"], effort["default_level"])
    }
    val reasoning = entry["reasoning"] as? JsonObject
    if (reasoning != null && reasoning.containsKey("supported_efforts")) {
        return parseEffortsCapability(reasoning["supported_efforts"], reasoning["default_effort"])
    }
    val options = entry["reasoning_options"] as? JsonArray
    if (options != null) {
        val effortOption =
            options.mapNotNull { it as? JsonObject }.firstOrNull { it["type"].stringOrNull() == "effort" }
                ?: return CompatibleCapability.Unsupported
        return parseEffortsCapability(
            effortOption["values"],
            effortOption["default"] ?: effortOption["default_value"],
        )
    }
    for (key in listOf("supported_reasoning_efforts", "reasoning_efforts")) {
        if (entry.containsKey(key)) return parseEffortsCapability(entry[key])
    }
    return CompatibleCapability.Unknown
}

internal fun parseCompatibleReasoningSupport(entry: JsonObject): ReasoningEffortSupport =
    when (val capability = parseCompatibleReasoningCapability(entry)) {
        is CompatibleCapability.Supported -> {
            ReasoningEffortSupport.Supported(capability.efforts, capability.defaultEffort)
        }

        else -> {
            ReasoningEffortSupport.Unsupported
        }
    }

private fun findEffortArray(element: JsonElement?): List<ReasoningEffort>? {
    when (element) {
        is JsonObject -> {
            for ((key, value) in element) {
                val lower = key.lowercase()
                if (value is JsonArray &&
                    (
                        lower.contains("supported") ||
                            lower.contains("allowed") ||
                            lower.contains("valid") ||
                            lower == "enum" ||
                            lower.contains("values") ||
                            lower.contains("efforts") ||
                            lower.contains("levels")
                    )
                ) {
                    val parsed =
                        value
                            .mapNotNull { ReasoningEffort.fromWire(it.stringOrNull()) }
                            .toList()
                            .canonicalEfforts()
                    if (parsed.isNotEmpty()) return parsed
                }
                findEffortArray(value)?.let { return it }
            }
        }

        is JsonArray -> {
            for (item in element) {
                findEffortArray(item)?.let { return it }
            }
        }

        else -> {
            Unit
        }
    }
    return null
}

private fun collectStrings(
    element: JsonElement?,
    out: MutableList<String>,
) {
    when (element) {
        is JsonObject -> element.values.forEach { collectStrings(it, out) }
        is JsonArray -> element.forEach { collectStrings(it, out) }
        is JsonPrimitive -> element.takeIf { it.isString }?.content?.let { out += it }
        else -> Unit
    }
}

internal fun parseSupportedEffortsFromError(body: String): List<ReasoningEffort> {
    if (!body.contains("reasoning", ignoreCase = true) && !body.contains("effort", ignoreCase = true)) {
        return emptyList()
    }
    val json = runCatching { Json.parseToJsonElement(body) }.getOrNull()
    findEffortArray(json)?.let { return it }
    val strings = mutableListOf<String>()
    collectStrings(json, strings)
    strings += body
    val phrases =
        listOf(
            Regex(
                """(?i)(?:supported|allowed|valid|available)\s+(?:values?|efforts?|levels?|choices?)?\s*(?:are|is|:|=|includes?)?\s*[:=]?\s*([^\n\r}]{1,300})""",
            ),
            Regex("""(?i)must be one of\s*[:=]?\s*([^\n\r}]{1,300})"""),
        )
    for (text in strings) {
        for (phrase in phrases) {
            val captured = phrase.find(text)?.groupValues?.get(1) ?: continue
            val levels =
                Regex("""(?i)(?<![a-z0-9_])(none|minimal|low|medium|high|xhigh|max)(?![a-z0-9_])""")
                    .findAll(captured)
                    .mapNotNull { ReasoningEffort.fromWire(it.groupValues[1]) }
                    .toList()
                    .canonicalEfforts()
            if (levels.isNotEmpty()) return levels
        }
    }
    return emptyList()
}

class SafeProviderException(
    val error: ProviderError,
) : Exception(error.name)

fun httpError(code: Int): ProviderError =
    when (code) {
        401 -> ProviderError.INVALID_CREDENTIAL

        402 -> ProviderError.RATE_LIMITED

        403 -> ProviderError.PERMISSION_DENIED

        404 -> ProviderError.MODEL_UNAVAILABLE

        408 -> ProviderError.TIMEOUT

        429 -> ProviderError.RATE_LIMITED

        // Redirects are disabled, so a 3xx cannot be followed. In practice it is a captive portal,
        // hotel Wi-Fi or a gateway rewriting http->https — the provider is fine and the NETWORK is
        // the problem. Falling through to `else` said "Provider rejected request. Check
        // configuration.", which blames the one thing that was right.
        in 300..399 -> ProviderError.NETWORK_UNAVAILABLE

        in 500..599 -> ProviderError.SERVER

        else -> ProviderError.HTTP
    }

/** Compatible text subset: only a documented finish_reason proves successful completion. */
class CompatibleStreamDecoder {
    private var hasText = false

    fun accept(payload: String): List<StreamEvent> =
        try {
            if (payload.trim() == "[DONE]") {
                // `[DONE]` IS the documented terminator for Chat Completions, so treating it as a
                // protocol error made a compliant gateway unable to ever succeed: its answer would
                // be saved as ERROR with "Stream interrupted". Success still requires text — an
                // empty stream ending in [DONE] is a real failure, just not the same one.
                listOf(
                    if (hasText) {
                        StreamEvent.Completed
                    } else {
                        StreamEvent.Failure(ProviderError.PROTOCOL)
                    },
                )
            } else {
                val root = Json.parseToJsonElement(payload).jsonObject
                val error = root["error"]
                if (error != null && error != JsonNull) return listOf(StreamEvent.Failure(openAiError(error)))
                val choicesEl = root["choices"]
                val choices =
                    if (choicesEl == null || choicesEl == JsonNull) {
                        emptyList()
                    } else {
                        choicesEl.jsonArray
                    }
                if (choices.isEmpty()) {
                    emptyList()
                } else {
                    var choice0: JsonObject? = null
                    choices.forEach { entry ->
                        val obj = entry.jsonObject
                        val index = obj["index"]
                        require(
                            index == null || index == JsonNull ||
                                (index is JsonPrimitive && !index.isString && index.intOrNull != null),
                        )
                        if (choice0 == null && (index as? JsonPrimitive)?.intOrNull == 0) choice0 = obj
                    }
                    val choice = choice0 ?: choices[0].jsonObject
                    val rawDelta = choice["delta"]
                    require(rawDelta == null || rawDelta == JsonNull || rawDelta is JsonObject)
                    val delta = (rawDelta as? JsonObject) ?: JsonObject(emptyMap())
                    val contentEl = delta["content"]
                    val refusalEl = delta["refusal"]
                    val reasoningEl = delta["reasoning_content"] ?: delta["reasoning"]
                    val reasoningDetailsEl = delta["reasoning_details"]
                    val thinkingEl = delta["thinking"]
                    val finishEl = choice["finish_reason"]
                    val extractedContent = extractCompatibleContent(contentEl, includeReasoning = false)
                    val hasContentReasoning =
                        !extractCompatibleContent(contentEl, includeReasoning = true).isNullOrBlank()
                    val hasReasoningField =
                        hasReasoningActivity(reasoningEl) ||
                            hasReasoningActivity(reasoningDetailsEl) ||
                            hasReasoningActivity(thinkingEl)
                    require(
                        (contentEl == null || contentEl == JsonNull || extractedContent != null) &&
                            (refusalEl == null || refusalEl == JsonNull || refusalEl.stringOrNull() != null) &&
                            (finishEl == null || finishEl == JsonNull || finishEl.stringOrNull() != null),
                    )
                    val text = extractedContent?.takeIf { it.isNotEmpty() } ?: refusalEl.stringOrNull()
                    val finish = finishEl.stringOrNull()?.takeIf { it.isNotBlank() }
                    if (!text.isNullOrEmpty()) hasText = true
                    buildList {
                        if (!text.isNullOrEmpty()) {
                            add(StreamEvent.TextDelta(text))
                        } else if (finish == null && (hasContentReasoning || hasReasoningField)) {
                            add(StreamEvent.Working)
                        }
                        when (finish) {
                            null -> {
                                Unit
                            }

                            "stop" -> {
                                add(
                                    if (hasText) StreamEvent.Completed else StreamEvent.Failure(ProviderError.PROTOCOL),
                                )
                            }

                            "length", "tool_calls", "function_call" -> {
                                add(
                                    if (hasText) StreamEvent.Truncated else StreamEvent.Failure(ProviderError.PROTOCOL),
                                )
                            }

                            "content_filter" -> {
                                add(
                                    if (hasText) {
                                        StreamEvent.Truncated
                                    } else {
                                        StreamEvent.Failure(ProviderError.PROMPT_BLOCKED)
                                    },
                                )
                            }

                            else -> {
                                // Lenient gateway fallback (#120): custom string finish_reasons after
                                // visible text preserve the delivered answer instead of failing.
                                add(
                                    when {
                                        !hasText -> StreamEvent.Failure(ProviderError.PROTOCOL)

                                        finish.contains("length", ignoreCase = true) ||
                                            finish.contains("limit", ignoreCase = true) ||
                                            finish.contains("max", ignoreCase = true) ||
                                            finish.contains("filter", ignoreCase = true) -> StreamEvent.Truncated

                                        else -> StreamEvent.Completed
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
        }

    private fun extractCompatibleContent(
        element: JsonElement?,
        includeReasoning: Boolean,
    ): String? {
        if (element == null || element == JsonNull) return null
        element.stringOrNull()?.let { return it }
        if (element is JsonArray) {
            if (element.isEmpty()) return null
            val sb = StringBuilder()
            for (part in element) {
                val obj = part as? JsonObject ?: return null
                val partType = obj["type"]?.let { it.stringOrNull() ?: return null }
                val isReasoningPart = partType == "reasoning" || partType == "thinking"
                if (partType != null &&
                    partType != "" &&
                    partType != "text" &&
                    partType != "output_text" &&
                    !isReasoningPart
                ) {
                    return null
                }
                val partText =
                    if (isReasoningPart) {
                        obj["thinking"].stringOrNull()
                            ?: obj["reasoning"].stringOrNull()
                            ?: obj["text"].stringOrNull()
                            ?: ""
                    } else {
                        obj["text"].stringOrNull() ?: return null
                    }
                if (includeReasoning == isReasoningPart) {
                    sb.append(partText)
                }
            }
            return sb.toString()
        }
        return null
    }

    private fun hasReasoningActivity(element: JsonElement?): Boolean =
        when (element) {
            null, JsonNull -> {
                false
            }

            is JsonPrimitive -> {
                !element.stringOrNull().isNullOrBlank()
            }

            is JsonArray -> {
                element.any { hasReasoningActivity(it) }
            }

            is JsonObject -> {
                element.entries.any { (key, value) ->
                    key != "type" &&
                        key != "index" &&
                        key != "id" &&
                        key != "format" &&
                        hasReasoningActivity(value)
                }
            }
        }
}
