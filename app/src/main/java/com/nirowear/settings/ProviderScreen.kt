package com.nirowear.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nirowear.BindSimpleRotaryScroll
import com.nirowear.BuildConfig
import com.nirowear.NiroApplication
import com.nirowear.R
import com.nirowear.chat.errorText
import com.nirowear.data.ProviderSettingsState
import com.nirowear.data.reasoningOverrideKey
import com.nirowear.provider.DISCOVERY_BUDGET_MS
import com.nirowear.provider.Endpoints
import com.nirowear.provider.ModelDiscoveryResult
import com.nirowear.provider.ProviderError
import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ProviderType
import com.nirowear.provider.ReasoningEffort
import com.nirowear.provider.ReasoningEffortSupport
import com.nirowear.provider.SafeProviderException
import com.nirowear.provider.SecretValue
import com.nirowear.provider.canonicalEfforts
import com.nirowear.provider.supportedOrUnsupported
import com.nirowear.security.CredentialUnavailable
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.rememberWatchMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.Locale
import java.util.UUID

/** The four add-provider presets. Only the literals differ, so the button logic is written once. */
private data class Preset(
    @param:StringRes val label: Int,
    val type: ProviderType,
    @param:StringRes val name: Int,
    val base: String,
    @param:StringRes val message: Int,
)

private val PRESETS =
    listOf(
        Preset(
            R.string.provider_add_compatible,
            ProviderType.OPENAI_COMPATIBLE,
            R.string.provider_name_custom,
            "",
            R.string.provider_preset_compatible_message,
        ),
        Preset(
            R.string.provider_add_openai,
            ProviderType.OPENAI,
            R.string.provider_name_openai,
            "https://api.openai.com/v1",
            R.string.provider_preset_openai_message,
        ),
        Preset(
            R.string.provider_add_gemini,
            ProviderType.GEMINI,
            R.string.provider_name_gemini,
            "https://generativelanguage.googleapis.com/v1beta",
            R.string.provider_preset_gemini_message,
        ),
        Preset(
            R.string.provider_add_anthropic,
            ProviderType.ANTHROPIC,
            R.string.provider_name_anthropic,
            "https://api.anthropic.com/v1",
            R.string.provider_preset_anthropic_message,
        ),
    )

/** Localized provider type name: the brand name stays, the compatible adapter's name is translated. */
private const val INVALID_KEY_CHARS_MSG = "INVALID_KEY_CHARS"
private const val ACCESS_LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

internal fun hasLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(context, ACCESS_LOCAL_NETWORK_PERMISSION) ==
        PackageManager.PERMISSION_GRANTED

private fun needsLocalNetworkPermission(
    baseUrl: String,
    allowLanHttp: Boolean,
): Boolean {
    if (allowLanHttp) return true
    val host =
        runCatching {
            baseUrl
                .trim()
                .toHttpUrl()
                .host
                .lowercase(Locale.US)
        }.getOrNull() ?: return false
    return Endpoints.isRfc1918Ipv4(host) ||
        host == "localhost" ||
        host == "127.0.0.1" ||
        host == "10.0.2.2" ||
        host.endsWith(".local")
}

private fun ProviderType.nameRes(): Int =
    when (this) {
        ProviderType.OPENAI_COMPATIBLE -> R.string.provider_type_compatible
        ProviderType.OPENAI -> R.string.provider_type_openai
        ProviderType.GEMINI -> R.string.provider_type_gemini
        ProviderType.ANTHROPIC -> R.string.provider_type_anthropic
    }

private fun validationErrorText(
    resources: android.content.res.Resources,
    failure: Exception,
): String? =
    when (failure.message) {
        "Enter valid HTTPS API base URL",
        "Base URL cannot contain credentials, query or fragment",
        -> resources.getString(R.string.provider_error_invalid_url)

        "HTTPS required" -> resources.getString(R.string.provider_error_https_required)

        "Enter API base, not request endpoint" -> resources.getString(R.string.provider_error_base_not_endpoint)

        "API key required" -> resources.getString(R.string.provider_error_key_required)

        "Invalid credential format" -> resources.getString(R.string.provider_error_key_format)

        "Display name required" -> resources.getString(R.string.provider_error_name_required)

        "Selected model ID required" -> resources.getString(R.string.provider_error_model_required)

        else -> null
    }

@Composable
fun ProviderScreen(
    initialModelPicker: Boolean = false,
    initialState: ProviderSettingsState = ProviderSettingsState(),
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // Resolved ONCE here and read inside the coroutine callbacks. Lint's
    // LocalContextGetResourceValueCall exists because calling resources.getString(...) from a
    // composable re-reads configuration state on every recomposition; LocalResources is the
    // configuration-aware handle Compose provides for exactly this, and the renderer already
    // uses it the same way.
    val resources = androidx.compose.ui.platform.LocalResources.current
    val app = context.applicationContext as NiroApplication
    val state by app.settings.state.collectAsStateWithLifecycle(initialValue = initialState)
    val scope = rememberCoroutineScope()
    var modelPicker by rememberSaveable { mutableStateOf(initialModelPicker) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val edit = editId?.let { id -> state.profiles.find { it.id == id } }
    // Survive Activity recreation (rotation, theme change, a Watch-face handoff). These are the
    // non-secret fields of a half-filled form; losing them meant re-typing a base URL on a watch
    // keyboard. The API KEY below stays `remember` on purpose: a saved-instance bundle is plaintext
    // on disk, and the credential contract forbids repopulating it.
    var type by rememberSaveable { mutableStateOf(ProviderType.OPENAI_COMPATIBLE) }
    val customProviderName = stringResource(R.string.provider_name_custom)
    var name by rememberSaveable { mutableStateOf(customProviderName) }
    var base by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var allowLanHttp by rememberSaveable { mutableStateOf(false) }
    var key by remember { mutableStateOf("") } // Never rememberSaveable, persist or repopulate decrypted secret.
    var reveal by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var formModelFilter by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember(edit?.id) { mutableStateOf(false) }
    var savedSecondaryProfileId by remember { mutableStateOf<String?>(null) }
    // Guards a double tap while the listener is being created off the UI thread: a second tap would
    // otherwise build a second server and bind a second port.
    var pairingStarting by remember { mutableStateOf(false) }
    var pairingJob by remember { mutableStateOf<Job?>(null) }
    var pairingAcceptJob by remember { mutableStateOf<Job?>(null) }
    var formOpJob by remember { mutableStateOf<Job?>(null) }
    var validated by remember { mutableStateOf(false) }
    // Pairing listener: exists only while this screen is composed. Never a service, never at boot.
    var pairing by remember { mutableStateOf<PairingServer?>(null) }
    var pairingWifi by remember { mutableStateOf<PairingWifiSession?>(null) }
    var pairingConnected by remember { mutableStateOf(false) }
    var pairingHasSavedKey by remember { mutableStateOf(false) }
    var pairingShowWifiAction by remember { mutableStateOf(false) }
    var pairingFetchScope by remember { mutableStateOf<CoroutineScope?>(null) }
    var pairingNote by remember { mutableStateOf("") }
    var remainingSecs by remember(pairing) { mutableIntStateOf(pairing?.remainingSeconds() ?: 0) }
    val selectedProfile = state.selected
    val inPickerMode = modelPicker && !adding && editId == null && selectedProfile != null
    var pickerQuery by remember(selectedProfile?.id) { mutableStateOf("") }
    var pickerModelCache by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var pickerLoading by remember(selectedProfile?.id) { mutableStateOf(false) }
    var pickerError by remember(selectedProfile?.id) { mutableStateOf("") }
    var pickerNeedsLanPermission by remember(selectedProfile?.id) { mutableStateOf(false) }
    var pickerRetryNonce by remember { mutableIntStateOf(0) }
    var pickerForceRefreshId by remember { mutableStateOf<String?>(null) }
    var pickingProvider by remember(inPickerMode) { mutableStateOf(false) }
    var pendingLocalNetworkAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var effortSupport by remember { mutableStateOf<ReasoningEffortSupport?>(null) }
    var effortLoading by remember { mutableStateOf(false) }
    var editingEffortLevels by remember { mutableStateOf(false) }
    var effortLevelsDraft by remember { mutableStateOf<Set<ReasoningEffort>>(emptySet()) }
    val localNetworkPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingLocalNetworkAction
            pendingLocalNetworkAction = null
            if (granted) {
                action?.invoke()
            } else {
                val denied = resources.getString(R.string.provider_local_network_denied)
                pairingNote = denied
                message = denied
                pickerError = denied
                pickerNeedsLanPermission = true
            }
        }
    // Remote input is what makes typing on a watch tolerable, so advertise it only when the enabled
    // IME list actually contains a provider that supports it.
    val remoteTyping = remember { remoteTypingAvailable(enabledImePackages(context)) }
    val listState = rememberLazyListState()
    BindSimpleRotaryScroll(listState)
    LaunchedEffect(adding, edit?.id, pairing != null, modelPicker) { listState.scrollToItem(0) }
    LaunchedEffect(type, base, key, allowLanHttp, edit?.id) {
        models = emptyList()
        formModelFilter = ""
    }
    LaunchedEffect(inPickerMode, selectedProfile?.id, pickerRetryNonce) {
        val target = selectedProfile ?: return@LaunchedEffect
        if (!inPickerMode) return@LaunchedEffect
        val forceRefresh = pickerForceRefreshId == target.id
        if (forceRefresh) pickerForceRefreshId = null
        val cached = pickerModelCache[target.id]
        if (cached != null && !forceRefresh) {
            pickerLoading = false
            pickerError = ""
            pickerNeedsLanPermission = false
            return@LaunchedEffect
        }
        if (needsLocalNetworkPermission(target.baseUrl, target.allowLanHttp) &&
            !hasLocalNetworkPermission(context)
        ) {
            pickerLoading = false
            pickerNeedsLanPermission = true
            pickerError = resources.getString(R.string.provider_local_network_denied)
            return@LaunchedEffect
        }
        pickerLoading = true
        pickerError = ""
        pickerNeedsLanPermission = false
        try {
            val adapter = app.provider(target.type)
            if (adapter == null) {
                pickerError = resources.getString(R.string.provider_type_unavailable)
                return@LaunchedEffect
            }
            val storedSecret = withContext(Dispatchers.IO) { app.secrets.read(target.credentialRef) }
            val result =
                withTimeoutOrNull(DISCOVERY_BUDGET_MS) {
                    adapter.listModels(target, storedSecret)
                } ?: ModelDiscoveryResult.Unavailable(ProviderError.TIMEOUT)
            when (result) {
                is ModelDiscoveryResult.Models -> {
                    pickerModelCache = pickerModelCache + (target.id to result.ids)
                    pickerError = ""
                    pickerNeedsLanPermission = false
                }

                is ModelDiscoveryResult.Unavailable -> {
                    val specific = errorText(resources, result.error.code(hasText = false))
                    pickerError =
                        if (specific != null) {
                            resources.getString(R.string.provider_models_unavailable_reason, specific)
                        } else {
                            resources.getString(R.string.provider_models_unavailable)
                        }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: CredentialUnavailable) {
            pickerError = resources.getString(R.string.provider_error_credential_reentry)
            pickerNeedsLanPermission = false
        } catch (_: Exception) {
            pickerError = resources.getString(R.string.provider_models_unavailable)
        } finally {
            pickerLoading = false
        }
    }
    LaunchedEffect(
        state.selected?.id,
        state.selected?.type,
        state.selected?.baseUrl,
        state.selected?.selectedModelId,
        state.selected?.allowLanHttp,
        state.error,
        state.reasoningOverrides,
        adding,
        editId,
        modelPicker,
        pairing != null,
    ) {
        val target = state.selected
        effortLoading = false
        if (target == null || adding || editId != null || modelPicker || pairing != null || state.error != null) {
            effortSupport = null
            return@LaunchedEffect
        }
        val manual = state.reasoningOverrides[reasoningOverrideKey(target.id, target.baseUrl, target.selectedModelId)]
        effortSupport =
            if (!manual.isNullOrEmpty()) {
                ReasoningEffortSupport.Supported(manual)
            } else {
                ReasoningEffortSupportCache.get(target)
            }
        if (effortSupport == null && target.type == ProviderType.OPENAI) {
            effortSupport = discoverReasoningEffortSupport(app, target)
        }
    }

    fun checkReasoningSupport(target: ProviderProfile) {
        if (effortLoading) return
        effortLoading = true
        scope.launch {
            val result = discoverReasoningEffortSupport(app, target)
            val current = state.selected
            if (current != null &&
                current.id == target.id &&
                current.type == target.type &&
                current.baseUrl == target.baseUrl &&
                current.selectedModelId == target.selectedModelId &&
                current.allowLanHttp == target.allowLanHttp
            ) {
                effortSupport = result
            }
            effortLoading = false
        }
    }
    LaunchedEffect(pairing) {
        val server = pairing ?: return@LaunchedEffect
        var elapsedTicks = 0
        while (isActive) {
            remainingSecs = server.remainingSeconds()
            if (server.isExpired()) {
                pairingAcceptJob?.cancel()
                pairingAcceptJob = null
                pairingFetchScope?.cancel()
                pairingFetchScope = null
                pairing?.close()
                pairing = null
                pairingWifi?.close()
                pairingWifi = null
                pairingConnected = false
                pairingNote = resources.getString(R.string.provider_pairing_expired)
                break
            }
            elapsedTicks++
            if (!pairingConnected &&
                elapsedTicks == 30 &&
                (pairingNote.isBlank() || pairingNote == resources.getString(R.string.provider_opened_on_phone))
            ) {
                pairingNote = resources.getString(R.string.provider_pairing_troubleshoot)
            }
            delay(500L)
        }
    }
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            key = ""
            // Leaving the screen kills the listener and any in-flight model fetch/save immediately.
            formOpJob?.cancel()
            formOpJob = null
            pairingJob?.cancel()
            pairingJob = null
            pairingAcceptJob?.cancel()
            pairingAcceptJob = null
            pairingFetchScope?.cancel()
            pairingFetchScope = null
            pairing?.close()
            pairing = null
            pairingWifi?.close()
            pairingWifi = null
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    val keepScreenOn = pairingStarting || pairing != null
    val view = LocalView.current
    DisposableEffect(keepScreenOn, view, activity) {
        val window = activity?.window
        if (keepScreenOn) {
            view.keepScreenOn = true
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn) {
                view.keepScreenOn = false
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    fun effectiveAllowLanHttp(selectedType: ProviderType = type): Boolean =
        allowLanHttp && selectedType == ProviderType.OPENAI_COMPATIBLE

    fun profile(): ProviderProfile {
        val currentEdit = editId?.let { id -> state.profiles.find { it.id == id } }
        val lanHttp = effectiveAllowLanHttp()
        val normalizedBase = Endpoints.normalize(base, BuildConfig.DEBUG, lanHttp)
        val trimmedModel = model.trim()
        val keepEffort =
            currentEdit != null &&
                currentEdit.type == type &&
                currentEdit.baseUrl == normalizedBase &&
                currentEdit.selectedModelId == trimmedModel
        return ProviderProfile(
            currentEdit?.id ?: UUID.randomUUID().toString(),
            type,
            name.trim(),
            normalizedBase,
            trimmedModel,
            currentEdit?.credentialRef ?: UUID.randomUUID().toString(),
            allowLanHttp = lanHttp,
            reasoningEffort = if (keepEffort) currentEdit.reasoningEffort else null,
        )
    }

    fun requireCleanManualKey(raw: String): SecretValue {
        val cleaned = sanitizeKey(raw)
        require(!hasInvalidKeyChars(cleaned)) { INVALID_KEY_CHARS_MSG }
        return SecretValue(cleaned)
    }

    suspend fun secret(profile: ProviderProfile): SecretValue =
        if (key.isNotBlank()) {
            requireCleanManualKey(key)
        } else {
            withContext(Dispatchers.IO) { app.secrets.read(profile.credentialRef) }
        }

    // The one save tail. Manual entry and LAN pairing both end here, so there is no second
    // persistence path and no way for an arriving key to skip the promotion probe. Manual entry
    // passes its field value; a paired key is handed over directly so it never has to exist in
    // the revealable editing state.
    suspend fun saveProfileWithError(explicit: SecretValue? = null): String? {
        busy = true
        val hadPrevious = editId != null && state.profiles.any { it.id == editId }
        val priorSelectedId = state.selectedId
        try {
            val targetProfile = profile()
            val supplied = explicit ?: key.takeIf { it.isNotBlank() }?.let { requireCleanManualKey(it) }
            val cleaned =
                app.settings.save(targetProfile, supplied) { p, candidate ->
                    // A missing adapter is a configuration error, not a null to assert away:
                    // report it as a validation failure the user can see.
                    val adapter = app.provider(p.type) ?: return@save ProviderError.PROTOCOL
                    withTimeoutOrNull(DISCOVERY_BUDGET_MS) {
                        adapter.validate(p, candidate)
                    } ?: ProviderError.TIMEOUT
                }
            runCatching { app.settings.recordRecentModel(targetProfile.id, targetProfile.selectedModelId) }
            pickerModelCache = pickerModelCache - targetProfile.id
            savedSecondaryProfileId =
                if (priorSelectedId != null && priorSelectedId != targetProfile.id) {
                    targetProfile.id
                } else {
                    null
                }
            key = ""
            editId = null
            adding = false
            allowLanHttp = false
            models = emptyList()
            formModelFilter = ""
            confirmDelete = false
            pairingNote = ""
            message =
                if (cleaned) {
                    resources.getString(R.string.provider_saved_ok)
                } else {
                    resources.getString(R.string.provider_saved_cleanup_pending)
                }
            return null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: CredentialUnavailable) {
            val reentry = resources.getString(R.string.provider_error_credential_reentry)
            message = reentry
            return reentry
        } catch (failure: Exception) {
            // A rejected replacement key arrives as SafeProviderException from the promotion probe.
            // Naming the cause beats "Secure save failed" when the real problem is a 401.
            val specific =
                (failure as? SafeProviderException)
                    ?.error
                    ?.let { errorText(resources, it.code(hasText = false)) }
            val localizedValidation =
                if (failure.message == INVALID_KEY_CHARS_MSG) {
                    resources.getString(R.string.provider_key_invalid_chars)
                } else {
                    validationErrorText(resources, failure)
                }
            message =
                when {
                    specific != null && hadPrevious -> {
                        resources.getString(R.string.provider_error_previous_kept, specific)
                    }

                    specific != null -> {
                        specific
                    }

                    localizedValidation != null -> {
                        localizedValidation
                    }

                    failure is IllegalArgumentException || failure is IllegalStateException -> {
                        resources.getString(R.string.provider_check_config)
                    }

                    hadPrevious -> {
                        resources.getString(R.string.provider_save_failed_prev_kept)
                    }

                    else -> {
                        resources.getString(R.string.provider_save_failed)
                    }
                }
            return when {
                failure is SafeProviderException -> {
                    if (failure.error == ProviderError.CREDENTIAL_REENTRY) {
                        resources.getString(R.string.provider_error_credential_reentry)
                    } else {
                        failure.error.name
                    }
                }

                failure.message == INVALID_KEY_CHARS_MSG ||
                    failure.message == "Invalid credential format" ||
                    failure.message == "API key required" -> {
                    "INVALID_KEY"
                }

                failure.message == "HTTPS required" -> {
                    "HTTPS_REQUIRED"
                }

                failure.message == "Enter API base, not request endpoint" -> {
                    "BASE_IS_ENDPOINT"
                }

                failure.message == "Enter valid HTTPS API base URL" ||
                    failure.message == "Base URL cannot contain credentials, query or fragment" -> {
                    "INVALID_URL"
                }

                failure.message == "Selected model ID required" -> {
                    "MODEL_REQUIRED"
                }

                failure.message == "Display name required" -> {
                    resources.getString(R.string.provider_error_name_required)
                }

                else -> {
                    "WATCH_SAVE_FAILED"
                }
            }
        } finally {
            busy = false
        }
    }

    suspend fun saveProfile(explicit: SecretValue? = null): Boolean = saveProfileWithError(explicit) == null

    fun stopPairing(note: String = "") {
        pairingJob?.cancel()
        pairingJob = null
        pairingAcceptJob?.cancel()
        pairingAcceptJob = null
        pairingStarting = false
        pairingFetchScope?.cancel()
        pairingFetchScope = null
        // close() shuts the sockets synchronously, which is fast; the worker join it also starts is
        // on its own daemon thread, so this no longer freezes the dial while a peer sits in read().
        pairing?.close()
        pairing = null
        pairingWifi?.close()
        pairingWifi = null
        pairingConnected = false
        pairingHasSavedKey = false
        pairingNote = note
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP && (pairing != null || pairingStarting)) {
                    stopPairing()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun stepBack() {
        if (pairing != null || pairingStarting) {
            stopPairing()
        } else {
            stopPairing()
            formOpJob?.cancel()
            formOpJob = null
            busy = false
            key = ""
            editId = null
            adding = false
            allowLanHttp = false
            pairingShowWifiAction = false
            models = emptyList()
            formModelFilter = ""
            confirmDelete = false
            message = ""
        }
    }

    fun openEdit(target: ProviderProfile) {
        stopPairing()
        formOpJob?.cancel()
        formOpJob = null
        busy = false
        editId = target.id
        adding = false
        type = target.type
        name = target.displayName
        base = target.baseUrl
        model = target.selectedModelId
        allowLanHttp = target.allowLanHttp
        key = ""
        validated = false
        reveal = false
        models = emptyList()
        formModelFilter = ""
        confirmDelete = false
        pairingShowWifiAction = false
        pairingNote = ""
        savedSecondaryProfileId = null
        message = resources.getString(R.string.provider_key_configured)
    }

    fun closeModelPicker() {
        formOpJob?.cancel()
        formOpJob = null
        busy = false
        if (initialModelPicker) onBack() else modelPicker = false
    }

    fun withLocalNetworkPermission(action: () -> Unit) {
        if (hasLocalNetworkPermission(context)) {
            action()
        } else {
            pendingLocalNetworkAction = action
            localNetworkPermissionLauncher.launch(ACCESS_LOCAL_NETWORK_PERMISSION)
        }
    }

    val inFormMode = adding || editId != null
    BackHandler(editingEffortLevels) { editingEffortLevels = false }
    BackHandler(inFormMode || inPickerMode) {
        when {
            inPickerMode && pickingProvider -> pickingProvider = false
            inPickerMode -> closeModelPicker()
            else -> stepBack()
        }
    }

    /**
     * Starts the pairing listener WITHOUT blocking the UI thread.
     *
     * Requests Wear OS `TRANSPORT_WIFI`, binds pairing sockets, mints cert/keys, and starts listener.
     */
    fun startPairing() {
        if (pairingStarting) return
        val wasEditingProfile = edit
        val wasEditingId = wasEditingProfile?.id
        val basePreset = PairingPreset(type, name.trim(), base.trim(), model.trim(), effectiveAllowLanHttp())
        pairingStarting = true
        pairingConnected = false
        pairingHasSavedKey = false
        pairingShowWifiAction = false
        pairingNote = resources.getString(R.string.provider_pairing_starting)
        val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        pairingFetchScope?.cancel()
        pairingFetchScope = fetchScope
        pairingJob =
            scope.launch {
                var acquiredWifi: PairingWifiSession? = null
                var acquiredServer: PairingServer? = null
                var presetHasSavedKey = false
                val result =
                    try {
                        withContext(Dispatchers.IO) {
                            presetHasSavedKey =
                                wasEditingProfile != null &&
                                runCatching { app.secrets.read(wasEditingProfile.credentialRef) }.isSuccess
                            val preset = basePreset.copy(hasSavedKey = presetHasSavedKey)
                            val wifi =
                                acquirePairingWifi(
                                    context,
                                    onLost = {
                                        scope.launch {
                                            if (pairingWifi === acquiredWifi && acquiredWifi != null) {
                                                stopPairing(resources.getString(R.string.provider_wifi_dropped))
                                            }
                                        }
                                    },
                                ) ?: return@withContext null
                            acquiredWifi = wifi
                            try {
                                lateinit var created: PairingServer
                                created =
                                    PairingServer(
                                        host = wifi.host,
                                        clock = SystemClock::elapsedRealtime,
                                        initialPreset = preset,
                                        allowLocalHttp = BuildConfig.DEBUG,
                                        onFetchModels = { req ->
                                            runBlocking {
                                                fetchScope
                                                    .async {
                                                        val adapter =
                                                            app.provider(req.type)
                                                                ?: return@async ModelDiscoveryResult.Unavailable(
                                                                    ProviderError.PROVIDER_UNSUPPORTED,
                                                                )
                                                        val secretToUse =
                                                            if (req.apiKey.isNotBlank()) {
                                                                SecretValue(sanitizeKey(req.apiKey))
                                                            } else if (wasEditingProfile != null) {
                                                                try {
                                                                    app.secrets.read(wasEditingProfile.credentialRef)
                                                                } catch (_: CredentialUnavailable) {
                                                                    return@async ModelDiscoveryResult.Unavailable(
                                                                        ProviderError.CREDENTIAL_REENTRY,
                                                                    )
                                                                }
                                                            } else {
                                                                return@async ModelDiscoveryResult.Unavailable(
                                                                    ProviderError.INVALID_CREDENTIAL,
                                                                )
                                                            }
                                                        val temp =
                                                            ProviderProfile(
                                                                "pairing-fetch",
                                                                req.type,
                                                                req.type.name,
                                                                Endpoints.normalize(
                                                                    req.baseUrl,
                                                                    BuildConfig.DEBUG,
                                                                    req.allowLanHttp,
                                                                ),
                                                                "",
                                                                "00000000-0000-0000-0000-000000000000",
                                                                allowLanHttp = req.allowLanHttp,
                                                            )
                                                        withTimeoutOrNull(DISCOVERY_BUDGET_MS) {
                                                            adapter.listModels(temp, secretToUse)
                                                        } ?: ModelDiscoveryResult.Unavailable(ProviderError.TIMEOUT)
                                                    }.await()
                                            }
                                        },
                                        onValidatePayload = { payload ->
                                            runBlocking {
                                                fetchScope
                                                    .async {
                                                        val adapter =
                                                            app.provider(payload.type)
                                                                ?: return@async ProviderError.PROVIDER_UNSUPPORTED
                                                        val secretToUse =
                                                            if (payload.apiKey.isNotBlank()) {
                                                                SecretValue(sanitizeKey(payload.apiKey))
                                                            } else if (wasEditingProfile != null) {
                                                                try {
                                                                    app.secrets.read(wasEditingProfile.credentialRef)
                                                                } catch (_: CredentialUnavailable) {
                                                                    return@async ProviderError.CREDENTIAL_REENTRY
                                                                }
                                                            } else {
                                                                return@async ProviderError.INVALID_CREDENTIAL
                                                            }
                                                        val temp =
                                                            ProviderProfile(
                                                                id = wasEditingProfile?.id ?: "pairing-validate",
                                                                type = payload.type,
                                                                displayName =
                                                                    payload.name.ifBlank {
                                                                        resources.getString(payload.type.nameRes())
                                                                    },
                                                                baseUrl =
                                                                    Endpoints.normalize(
                                                                        payload.baseUrl,
                                                                        BuildConfig.DEBUG,
                                                                        payload.allowLanHttp,
                                                                    ),
                                                                selectedModelId = payload.modelId,
                                                                credentialRef =
                                                                    wasEditingProfile?.credentialRef
                                                                        ?: "00000000-0000-0000-0000-000000000000",
                                                                allowLanHttp = payload.allowLanHttp,
                                                            )
                                                        withTimeoutOrNull(DISCOVERY_BUDGET_MS) {
                                                            adapter.validate(temp, secretToUse)
                                                        } ?: ProviderError.TIMEOUT
                                                    }.await()
                                            }
                                        },
                                        onClientConnected = {
                                            scope.launch {
                                                if (pairing === created) {
                                                    pairingConnected = true
                                                    pairingNote =
                                                        resources.getString(R.string.provider_pairing_connected)
                                                }
                                            }
                                        },
                                        onClientRejected = {
                                            scope.launch {
                                                if (pairing === created) {
                                                    pairingNote =
                                                        resources.getString(R.string.provider_pairing_invalid_payload)
                                                }
                                            }
                                        },
                                        onAcceptPayloadWithError = { payload ->
                                            if (!scope.isActive) {
                                                "WATCH_SAVE_FAILED"
                                            } else {
                                                // Empty string sentinel means success; null from withTimeoutOrNull means timeout.
                                                val deferred = CompletableDeferred<String>()
                                                val saveJob =
                                                    scope.launch {
                                                        val selfJob = currentCoroutineContext()[Job]
                                                        if (pairing !== created || !isActive) {
                                                            deferred.complete("WATCH_SAVE_FAILED")
                                                            return@launch
                                                        }
                                                        pairingAcceptJob = selfJob
                                                        try {
                                                            editId = wasEditingId
                                                            adding = wasEditingId == null
                                                            reveal = false
                                                            validated = false
                                                            models = emptyList()
                                                            formModelFilter = ""
                                                            type = payload.type
                                                            name =
                                                                payload.name.ifBlank {
                                                                    resources.getString(payload.type.nameRes())
                                                                }
                                                            base = payload.baseUrl
                                                            model = payload.modelId
                                                            allowLanHttp = payload.allowLanHttp
                                                            // Never repopulate a saved key into an editable field.
                                                            key = ""
                                                            val suppliedSecret =
                                                                payload.apiKey
                                                                    .takeIf { it.isNotBlank() }
                                                                    ?.let { SecretValue(sanitizeKey(it)) }
                                                            val errorCode = saveProfileWithError(suppliedSecret)
                                                            if (errorCode != null && message.isNotBlank()) {
                                                                pairingNote = message
                                                            }
                                                            deferred.complete(errorCode.orEmpty())
                                                        } catch (cancelled: CancellationException) {
                                                            deferred.complete("WATCH_SAVE_FAILED")
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            deferred.complete("WATCH_SAVE_FAILED")
                                                        } finally {
                                                            if (pairingAcceptJob === selfJob) pairingAcceptJob = null
                                                        }
                                                    }
                                                val outcome =
                                                    runBlocking {
                                                        withTimeoutOrNull(
                                                            DISCOVERY_BUDGET_MS + 10_000L,
                                                        ) {
                                                            deferred.await()
                                                        }
                                                    }
                                                if (outcome == null) {
                                                    saveJob.cancel()
                                                    "WATCH_SAVE_FAILED"
                                                } else {
                                                    outcome.ifEmpty { null }
                                                }
                                            }
                                        },
                                        onPayload = {
                                            scope.launch {
                                                if (pairing === created) {
                                                    stopPairing(resources.getString(R.string.provider_key_received))
                                                }
                                            }
                                        },
                                    )
                                acquiredServer = created
                                try {
                                    if (!currentCoroutineContext().isActive) throw CancellationException()
                                    created.start()
                                    if (!currentCoroutineContext().isActive) throw CancellationException()
                                    Result.success(wifi to created)
                                } catch (t: Throwable) {
                                    runCatching { created.close() }
                                    acquiredServer = null
                                    throw t
                                }
                            } catch (cancelled: CancellationException) {
                                wifi.close()
                                acquiredWifi = null
                                fetchScope.cancel()
                                throw cancelled
                            } catch (failure: Throwable) {
                                wifi.close()
                                acquiredWifi = null
                                fetchScope.cancel()
                                Result.failure(failure)
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        if (pairing !== acquiredServer) runCatching { acquiredServer?.close() }
                        if (pairingWifi !== acquiredWifi) runCatching { acquiredWifi?.close() }
                        fetchScope.cancel()
                        if (pairingFetchScope === fetchScope) pairingFetchScope = null
                        throw cancelled
                    }
                pairingStarting = false
                if (result == null) {
                    fetchScope.cancel()
                    if (pairingFetchScope === fetchScope) pairingFetchScope = null
                    pairingShowWifiAction = true
                    pairingNote =
                        resources.getString(
                            if (remoteTyping) R.string.provider_no_wifi_remote else R.string.provider_no_wifi,
                        )
                    return@launch
                }
                result
                    .onSuccess { (wifi, created) ->
                        if ((!adding && editId == null) || wifi.isLost) {
                            fetchScope.cancel()
                            if (pairingFetchScope === fetchScope) pairingFetchScope = null
                            runCatching { created.close() }
                            wifi.close()
                            if (wifi.isLost && (adding || editId != null)) {
                                pairingShowWifiAction = true
                                pairingNote = resources.getString(R.string.provider_wifi_dropped)
                            }
                            return@onSuccess
                        }
                        pairingWifi = wifi
                        pairing = created
                        pairingHasSavedKey = presetHasSavedKey
                        pairingShowWifiAction = false
                        pairingNote =
                            if (isPrivateAddress(wifi.host)) {
                                ""
                            } else {
                                resources.getString(R.string.provider_not_home_network)
                            }
                    }.onFailure {
                        if (pairingFetchScope === fetchScope) pairingFetchScope = null
                        pairingNote = resources.getString(R.string.provider_pairing_unavailable)
                    }
            }
    }

    val metrics = rememberWatchMetrics()
    val fontScale = LocalDensity.current.fontScale
    val haptics = LocalHapticFeedback.current

    if (editingEffortLevels) {
        val target = selectedProfile
        val effortLevelsListState = rememberLazyListState()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = effortLevelsListState,
                contentPadding =
                    PaddingValues(
                        start = metrics.listHorizontalDp,
                        end = metrics.listHorizontalDp,
                        top = metrics.listVerticalDp,
                        bottom = metrics.listVerticalDp + if (metrics.isRound) 44.dp else 0.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        stringResource(R.string.provider_reasoning_title),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        fontSize = 17.sp,
                    )
                }
                item {
                    Button(
                        onClick = { editingEffortLevels = false },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.provider_back),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                items(ReasoningEffort.entries, key = { it.name }) { level ->
                    val checked = level in effortLevelsDraft
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            effortLevelsDraft =
                                if (checked) effortLevelsDraft - level else effortLevelsDraft + level
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .testTag("effort_level_${level.wire}"),
                    ) {
                        Text(
                            (if (checked) "☑ " else "☐ ") + stringResource(reasoningEffortLabelRes(level)),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp,
                        )
                    }
                }
                item {
                    Button(
                        enabled = target != null && !busy,
                        onClick = {
                            val profile = target ?: return@Button
                            val efforts = effortLevelsDraft.toList().canonicalEfforts()
                            val updated = efforts.supportedOrUnsupported()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                busy = true
                                try {
                                    stopPairing()
                                    app.settings.setReasoningOverride(
                                        profile.id,
                                        profile.baseUrl,
                                        profile.selectedModelId,
                                        efforts.takeIf { it.isNotEmpty() },
                                    )
                                    if (efforts.isNotEmpty()) {
                                        ReasoningEffortSupportCache.put(profile, updated)
                                    }
                                    effortSupport = if (efforts.isNotEmpty()) updated else null
                                    if (profile.reasoningEffort != null && profile.reasoningEffort !in efforts) {
                                        app.settings.setReasoningEffort(profile.id, null)
                                    }
                                    editingEffortLevels = false
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = resources.getString(R.string.provider_reasoning_save_failed)
                                    editingEffortLevels = false
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("effort_levels_save"),
                    ) {
                        Text(
                            stringResource(R.string.provider_save),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            WatchScrollIndicator(state = effortLevelsListState, isRound = metrics.isRound)
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(
            // imePadding: targetSdk 37 means edge-to-edge on Android 15+, where adjustResize no longer
            // shrinks the window. Without this the keyboard sat over the API-key field and Save on the
            // dial — the one screen where typing is the whole task.
            Modifier.fillMaxSize().imePadding(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = metrics.listHorizontalDp,
                    end = metrics.listHorizontalDp,
                    top = metrics.listVerticalDp,
                    bottom = metrics.listVerticalDp + if (metrics.isRound) 48.dp else 0.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                val title =
                    if (pairing != null) {
                        stringResource(R.string.provider_setup_from_phone)
                    } else if (inPickerMode) {
                        stringResource(R.string.provider_model_picker_title)
                    } else if (adding || edit != null) {
                        stringResource(
                            if (edit != null) R.string.provider_title_edit else R.string.provider_title_add,
                            stringResource(type.nameRes()),
                        )
                    } else {
                        stringResource(R.string.provider_title)
                    }
                Text(
                    title,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (metrics.isRound) 16.dp else 0.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 18.sp,
                )
            }
            item {
                Button(
                    onClick = {
                        when {
                            inPickerMode -> closeModelPicker()
                            inFormMode -> stepBack()
                            else -> onBack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
                ) {
                    Text(stringResource(R.string.provider_back))
                }
            }
            if (busy) {
                item {
                    Text(
                        stringResource(R.string.provider_working),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            val stateError = state.error
            val activePairing = pairing
            if (stateError != null) {
                item {
                    Text(
                        errorText(stateError) ?: stateError,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else if (inPickerMode) {
                val active = selectedProfile
                val applyPickerModel: (String) -> Unit = { chosenId ->
                    formOpJob?.cancel()
                    lateinit var job: Job
                    job =
                        scope.launch {
                            busy = true
                            pickerError = ""
                            try {
                                app.settings.save(
                                    active.copy(
                                        selectedModelId = chosenId,
                                        reasoningEffort =
                                            if (chosenId == active.selectedModelId) {
                                                active.reasoningEffort
                                            } else {
                                                null
                                            },
                                    ),
                                    null,
                                )
                                runCatching { app.settings.recordRecentModel(active.id, chosenId) }
                                if (formOpJob === job) {
                                    message = resources.getString(R.string.provider_saved_ok)
                                    savedSecondaryProfileId = null
                                    modelPicker = false
                                    if (initialModelPicker) onBack()
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: CredentialUnavailable) {
                                if (formOpJob === job) {
                                    pickerError = resources.getString(R.string.provider_error_credential_reentry)
                                }
                            } catch (_: Exception) {
                                if (formOpJob === job) {
                                    pickerError = resources.getString(R.string.provider_save_failed)
                                }
                            } finally {
                                if (formOpJob === job) {
                                    formOpJob = null
                                    busy = false
                                }
                            }
                        }
                    formOpJob = job
                }
                if (state.profiles.size >= 2) {
                    item {
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { pickingProvider = !pickingProvider },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.provider_active_switch, active.displayName),
                                modifier = Modifier.fillMaxWidth(),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (pickingProvider) {
                        val sortedProviders = state.profiles.sortedByDescending { it.id == active.id }
                        items(sortedProviders, key = { "pick-prov-${it.id}" }) { p ->
                            val isSel = p.id == active.id
                            val selectProv: () -> Unit = {
                                pickingProvider = false
                                if (!isSel) {
                                    scope.launch {
                                        runCatching { app.settings.select(p.id) }
                                    }
                                }
                            }
                            val pillContent: @Composable () -> Unit = {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        p.displayName,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        p.selectedModelId,
                                        fontSize = 11.sp,
                                        color =
                                            if (isSel) {
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isSel) {
                                Button(
                                    onClick = selectProv,
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    pillContent()
                                }
                            } else {
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = selectProv,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    pillContent()
                                }
                            }
                        }
                    }
                }
                item {
                    Entry(stringResource(R.string.provider_model_filter_hint), pickerQuery) {
                        pickerQuery = it
                    }
                }
                val typedModel = pickerQuery.trim()
                if (typedModel.isNotEmpty()) {
                    item {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            onClick = { applyPickerModel(typedModel) },
                        ) {
                            Text(
                                "${stringResource(R.string.provider_model_use_manual)}: $typedModel",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (pickerLoading) {
                    item {
                        Text(
                            stringResource(R.string.provider_model_loading),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (pickerError.isNotBlank()) {
                    item { Text(pickerError, fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
                    if (pickerNeedsLanPermission ||
                        (
                            needsLocalNetworkPermission(active.baseUrl, active.allowLanHttp) &&
                                !hasLocalNetworkPermission(context)
                        )
                    ) {
                        item {
                            OutlinedButton(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    withLocalNetworkPermission {
                                        pickerForceRefreshId = active.id
                                        pickerRetryNonce++
                                    }
                                },
                            ) {
                                Text(
                                    stringResource(R.string.chat_model_grant_lan),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val triggerRetry = {
                                    pickerForceRefreshId = active.id
                                    pickerRetryNonce++
                                }
                                if (needsLocalNetworkPermission(active.baseUrl, active.allowLanHttp)) {
                                    withLocalNetworkPermission { triggerRetry() }
                                } else {
                                    triggerRetry()
                                }
                            },
                        ) {
                            Text(
                                stringResource(R.string.chat_model_retry),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                val activeModelId = active.selectedModelId.trim()
                val recentModels =
                    state.recentModelsByProfile[active.id]
                        .orEmpty()
                        .asSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && it != activeModelId }
                        .distinct()
                        .take(6)
                        .toList()
                val cachedModels = pickerModelCache[active.id].orEmpty()
                val discoveredOnly =
                    cachedModels
                        .asSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && it != activeModelId && it !in recentModels }
                        .distinct()
                        .toList()
                val showPinnedActive =
                    activeModelId.isNotEmpty() &&
                        (typedModel.isEmpty() || activeModelId.contains(typedModel, ignoreCase = true))
                val filteredRecent =
                    if (typedModel.isEmpty()) {
                        recentModels
                    } else {
                        recentModels.filter { it.contains(typedModel, ignoreCase = true) }
                    }
                val filteredDiscovered =
                    if (typedModel.isEmpty()) {
                        discoveredOnly
                    } else {
                        discoveredOnly.filter { it.contains(typedModel, ignoreCase = true) }
                    }
                if (showPinnedActive) {
                    item(key = "pick-pinned-$activeModelId") {
                        Button(
                            onClick = { applyPickerModel(activeModelId) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                activeModelId,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (filteredRecent.isNotEmpty()) {
                    item(key = "pick-recent-header") {
                        Text(
                            stringResource(R.string.chat_model_recent),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    items(filteredRecent, key = { "pick-recent-$it" }) { id ->
                        OutlinedButton(
                            onClick = { applyPickerModel(id) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                id,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                items(filteredDiscovered, key = { "pick-model-$it" }) { id ->
                    OutlinedButton(
                        onClick = { applyPickerModel(id) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            id,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else if (!adding && editId == null) {
                // Save lands here (adding=false). The confirmation must survive the mode flip:
                // keep the same visible result row in list mode so "Saved securely." stays on screen.
                if (message.isNotBlank()) {
                    item {
                        val savedMsg = stringResource(R.string.provider_saved_ok)
                        val deletedMsg = stringResource(R.string.provider_deleted)
                        val positive = message == savedMsg || message == deletedMsg
                        Text(
                            message,
                            fontSize = 14.sp,
                            color =
                                if (positive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                        )
                    }
                }
                val savedSecondary = savedSecondaryProfileId?.let { id -> state.profiles.find { it.id == id } }
                val currentActive = state.selected
                if (savedSecondary != null && currentActive != null && savedSecondary.id != currentActive.id) {
                    item(key = "secondary-provider-hint") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(
                                    R.string.provider_row_selected,
                                    currentActive.displayName,
                                    currentActive.selectedModelId,
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        try {
                                            app.settings.select(savedSecondary.id)
                                            savedSecondaryProfileId = null
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            message = resources.getString(R.string.provider_select_failed)
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    "→ ${savedSecondary.displayName}",
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (selectedProfile != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    savedSecondaryProfileId = null
                                    modelPicker = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.provider_switch_model),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { openEdit(selectedProfile) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.provider_edit_replace_key),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val support = effortSupport
                            val supportedEfforts =
                                (support as? ReasoningEffortSupport.Supported)?.efforts.orEmpty()
                            if (effortLoading) {
                                Text(
                                    stringResource(R.string.provider_reasoning_checking),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (supportedEfforts.isNotEmpty()) {
                                val activeEffort =
                                    effectiveReasoningEffort(selectedProfile.reasoningEffort, supportedEfforts)
                                val effortLabel =
                                    reasoningEffortStatusLabel(
                                        activeEffort,
                                        (support as? ReasoningEffortSupport.Supported)?.defaultEffort,
                                    )
                                OutlinedButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val next = cycleReasoningEffort(activeEffort, supportedEfforts)
                                        scope.launch {
                                            try {
                                                app.settings.setReasoningEffort(selectedProfile.id, next)
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (_: Exception) {
                                                message = resources.getString(R.string.provider_reasoning_save_failed)
                                            }
                                        }
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .testTag("provider_reasoning_effort"),
                                ) {
                                    Text(
                                        stringResource(R.string.provider_reasoning_effort, effortLabel),
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        effortLevelsDraft = supportedEfforts.toSet()
                                        editingEffortLevels = true
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .testTag("provider_reasoning_edit"),
                                ) {
                                    Text(
                                        stringResource(R.string.provider_reasoning_edit_levels),
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else if (support !is ReasoningEffortSupport.Unsupported) {
                                OutlinedButton(
                                    onClick = {
                                        val runCheck = { checkReasoningSupport(selectedProfile) }
                                        if (needsLocalNetworkPermission(
                                                selectedProfile.baseUrl,
                                                selectedProfile.allowLanHttp,
                                            )
                                        ) {
                                            withLocalNetworkPermission { runCheck() }
                                        } else {
                                            runCheck()
                                        }
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .testTag("provider_reasoning_check"),
                                ) {
                                    Text(
                                        stringResource(R.string.provider_reasoning_check),
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (support is ReasoningEffortSupport.Unavailable) {
                                    OutlinedButton(
                                        onClick = {
                                            effortLevelsDraft = emptySet()
                                            editingEffortLevels = true
                                        },
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .testTag("provider_reasoning_set"),
                                    ) {
                                        Text(
                                            stringResource(R.string.provider_reasoning_set_levels),
                                            fontSize = 13.sp,
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val orderedProfiles = state.profiles.sortedByDescending { it.id == state.selectedId }
                val stackProfileRow = fontScale >= 1.3f || (metrics.compactChrome && fontScale >= 1.15f)
                items(orderedProfiles, key = { it.id }) { p ->
                    val isSelected = state.selectedId == p.id
                    val label =
                        stringResource(
                            if (isSelected) {
                                R.string.provider_row_selected
                            } else {
                                R.string.provider_row
                            },
                            p.displayName,
                            p.selectedModelId,
                        )
                    val selectProfile: () -> Unit = {
                        scope.launch {
                            try {
                                app.settings.select(p.id)
                                savedSecondaryProfileId = null
                            } catch (
                                cancelled: CancellationException,
                            ) {
                                throw cancelled
                            } catch (_: Exception) {
                                message = resources.getString(R.string.provider_select_failed)
                            }
                        }
                    }
                    val selectButton: @Composable (Modifier) -> Unit = { mod ->
                        if (isSelected) {
                            Button(onClick = selectProfile, modifier = mod) {
                                Text(label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            OutlinedButton(onClick = selectProfile, modifier = mod) {
                                Text(label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    val editButton: @Composable (Modifier) -> Unit = { mod ->
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { openEdit(p) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = mod,
                        ) {
                            Text(
                                stringResource(R.string.chat_math_review_edit),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (stackProfileRow) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            selectButton(Modifier.fillMaxWidth())
                            editButton(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            selectButton(Modifier.weight(1f))
                            editButton(Modifier.wrapContentWidth())
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.provider_add_section),
                        fontSize = 12.sp,
                        color = Color(0xFF9BA5AE),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                // Compact 2x2 grid on standard scales; fall back to 1 column on compact or >= 1.3x fontScale.
                val presetColumns = if (fontScale >= 1.3f || (metrics.compactChrome && fontScale >= 1.15f)) 1 else 2
                items(PRESETS.chunked(presetColumns)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (preset in pair) {
                            val presetLabel = stringResource(preset.label)
                            val presetName = stringResource(preset.name)
                            val presetMessage = stringResource(preset.message)
                            Button(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                onClick = {
                                    adding = true
                                    editId = null
                                    type = preset.type
                                    name = presetName
                                    base = preset.base
                                    model = ""
                                    allowLanHttp = false
                                    key = ""
                                    validated = false
                                    reveal = false
                                    models = emptyList()
                                    formModelFilter = ""
                                    savedSecondaryProfileId = null
                                    pairingShowWifiAction = false
                                    pairingNote = ""
                                    message = presetMessage
                                },
                            ) {
                                Text(
                                    presetLabel,
                                    modifier = Modifier.fillMaxWidth(),
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            } else if (activePairing != null) {
                item {
                    val server = activePairing
                    val formattedCountdown =
                        String.format(Locale.US, "%d:%02d", remainingSecs / 60, remainingSecs % 60)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.provider_pairing_expires, formattedCountdown),
                            fontSize = 13.sp,
                            color = Color(0xFFFFD28A),
                            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
                        )
                        if (pairingHasSavedKey) {
                            Text(
                                stringResource(R.string.chat_pairing_saved_key),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                stringResource(R.string.chat_pairing_secondary_hint),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (pairingNote.isNotBlank()) {
                            Text(pairingNote, fontSize = 13.sp, color = Color(0xFFFFD28A))
                        }
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pairingNote = resources.getString(R.string.provider_opening_on_phone)
                                scope.launch {
                                    val opened = openUrlOnPairedPhone(context, server.url)
                                    if (pairing === server) {
                                        pairingNote =
                                            resources.getString(
                                                if (opened.isSuccess) {
                                                    R.string.provider_opened_on_phone
                                                } else {
                                                    R.string.provider_open_on_phone_failed
                                                },
                                            )
                                    }
                                }
                            },
                        ) {
                            Text(
                                stringResource(R.string.provider_open_on_phone),
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                        // Drawn from the SAME capability URL the phone page is served from, centered
                        // inside the circular safe area so corners are never bezel-clipped.
                        val qr = remember(server.url) { QrCode.matrix(server.url) }
                        val qrLabel = stringResource(R.string.provider_pairing_qr)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = metrics.qrHorizontalPaddingDp, vertical = 4.dp)
                                .aspectRatio(1f)
                                .semantics { contentDescription = qrLabel }
                                .drawWithCache {
                                    val side = QrCode.sidePx(qr, minOf(size.width, size.height).toInt())
                                    if (side <= 0) {
                                        onDrawBehind {}
                                    } else {
                                        val module = side.toFloat() / qr.size
                                        val left = ((size.width.toInt() - side) / 2).toFloat()
                                        val top = ((size.height.toInt() - side) / 2).toFloat()
                                        val bgTopLeft = Offset(left, top)
                                        val bgSize = Size(side.toFloat(), side.toFloat())
                                        val darkPath =
                                            Path().apply {
                                                for (y in 0 until qr.size) {
                                                    val rowTop = top + y * module
                                                    val rowBottom = rowTop + module
                                                    var x = 0
                                                    while (x < qr.size) {
                                                        if (!qr.isDark(x, y)) {
                                                            x++
                                                            continue
                                                        }
                                                        val runStart = x
                                                        while (x < qr.size && qr.isDark(x, y)) x++
                                                        addRect(
                                                            Rect(
                                                                left + runStart * module,
                                                                rowTop,
                                                                left + x * module,
                                                                rowBottom,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                        onDrawBehind {
                                            drawRect(Color.White, bgTopLeft, bgSize)
                                            drawPath(darkPath, Color.Black)
                                        }
                                    }
                                },
                        )
                        OutlinedButton(
                            onClick = { stopPairing() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.provider_cancel_pairing),
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                        Text(
                            stringResource(R.string.provider_pairing_hint),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // Kept as the last resort and for URL verification on untrusted Wi-Fi.
                        Text(server.url, fontSize = 14.sp, color = Color(0xFFA8C7FA))
                    }
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy && !pairingStarting,
                            onClick = { withLocalNetworkPermission { startPairing() } },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.provider_setup_from_phone),
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (pairingNote.isNotBlank()) {
                            Text(
                                pairingNote,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (pairingShowWifiAction) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.provider_open_wifi_settings),
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                item {
                    Entry(stringResource(R.string.provider_label_name), name) {
                        name = it
                        validated = false
                    }
                }
                item {
                    Entry(stringResource(R.string.provider_label_base_url), base, keyboardType = KeyboardType.Uri) {
                        base = it
                        validated = false
                    }
                }
                if (type == ProviderType.OPENAI_COMPATIBLE) {
                    item {
                        OutlinedButton(
                            onClick = {
                                allowLanHttp = !allowLanHttp
                                validated = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(
                                    if (allowLanHttp) {
                                        R.string.provider_allow_lan_http_on
                                    } else {
                                        R.string.provider_allow_lan_http_off
                                    },
                                ),
                                fontSize = 13.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                item {
                    Entry(stringResource(R.string.provider_label_manual_model), model) {
                        model = it
                        validated = false
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecretEntry(
                            label = stringResource(R.string.provider_label_api_key),
                            value = key,
                            reveal = reveal,
                            resetKey = edit?.id to adding,
                        ) {
                            // Trim at the boundary: a trailing newline from a clipboard bridge otherwise
                            // surfaces as an invisible character that only fails at save time.
                            key = sanitizeKey(it)
                            validated = false
                        }
                        if (edit != null) {
                            Text(
                                stringResource(R.string.provider_configured_replace),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        impliedProviderMismatch(key, type)?.let {
                            Text(
                                stringResource(R.string.provider_key_mismatch, stringResource(it.nameRes())),
                                fontSize = 14.sp,
                                color = Color(0xFFFFD28A),
                            )
                        }
                        if (hasInvalidKeyChars(key)) {
                            Text(
                                stringResource(R.string.provider_key_invalid_chars),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (key.isBlank() && remoteTyping) {
                            Text(
                                stringResource(R.string.provider_remote_typing),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(onClick = {
                            reveal = !reveal
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                stringResource(
                                    if (reveal) R.string.provider_hide_key else R.string.provider_reveal_key,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                item {
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                        fun runDiscover() {
                            formOpJob?.cancel()
                            lateinit var job: Job
                            job =
                                scope.launch {
                                    busy = true
                                    message = ""
                                    val input = Triple(type, base, key)
                                    val inputLan = allowLanHttp
                                    val inputProfileId = edit?.id
                                    try {
                                        val p = profile()
                                        val adapter = app.provider(p.type)
                                        if (adapter == null) {
                                            message = resources.getString(R.string.provider_type_unavailable)
                                            return@launch
                                        }
                                        val result =
                                            withTimeoutOrNull(DISCOVERY_BUDGET_MS) {
                                                adapter.listModels(p, secret(p))
                                            } ?: ModelDiscoveryResult.Unavailable(ProviderError.TIMEOUT)
                                        if (input != Triple(type, base, key) ||
                                            inputLan != allowLanHttp ||
                                            inputProfileId != edit?.id ||
                                            (!adding && editId == null)
                                        ) {
                                            return@launch
                                        }
                                        when (result) {
                                            is ModelDiscoveryResult.Models -> {
                                                models = result.ids
                                                message = resources.getString(R.string.provider_models_listed)
                                            }

                                            is ModelDiscoveryResult.Unavailable -> {
                                                models = emptyList()
                                                val specific = errorText(resources, result.error.code(hasText = false))
                                                message =
                                                    if (specific != null) {
                                                        resources.getString(
                                                            R.string.provider_models_unavailable_reason,
                                                            specific,
                                                        )
                                                    } else {
                                                        resources.getString(R.string.provider_models_unavailable)
                                                    }
                                            }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: CredentialUnavailable) {
                                        if (input == Triple(type, base, key) &&
                                            inputLan == allowLanHttp &&
                                            inputProfileId == edit?.id &&
                                            (adding || editId != null)
                                        ) {
                                            models = emptyList()
                                            formModelFilter = ""
                                            message = resources.getString(R.string.provider_error_credential_reentry)
                                        }
                                    } catch (failure: Exception) {
                                        if (input == Triple(type, base, key) &&
                                            inputLan == allowLanHttp &&
                                            inputProfileId == edit?.id &&
                                            (adding || editId != null)
                                        ) {
                                            message =
                                                if (failure.message == INVALID_KEY_CHARS_MSG) {
                                                    resources.getString(R.string.provider_key_invalid_chars)
                                                } else {
                                                    validationErrorText(resources, failure)
                                                        ?: resources.getString(R.string.provider_check_url_key)
                                                }
                                        }
                                    } finally {
                                        if (formOpJob === job) {
                                            formOpJob = null
                                            busy = false
                                        }
                                    }
                                }
                            formOpJob = job
                        }
                        if (needsLocalNetworkPermission(base, effectiveAllowLanHttp())) {
                            withLocalNetworkPermission { runDiscover() }
                        } else {
                            runDiscover()
                        }
                    }) {
                        Text(
                            stringResource(R.string.provider_discover_models),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (message.isNotBlank()) {
                    item {
                        val connectedMsg = stringResource(R.string.provider_connected)
                        val listedMsg = stringResource(R.string.provider_models_listed)
                        val keyConfiguredMsg = stringResource(R.string.provider_key_configured)
                        val presetInfoMsg =
                            PRESETS.firstOrNull { it.type == type }?.let { stringResource(it.message) }
                        val msgColor =
                            when {
                                message == connectedMsg || message == listedMsg -> {
                                    MaterialTheme.colorScheme.primary
                                }

                                message == keyConfiguredMsg || message == presetInfoMsg -> {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }

                                else -> {
                                    MaterialTheme.colorScheme.error
                                }
                            }
                        Text(message, fontSize = 14.sp, color = msgColor)
                    }
                }
                item {
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                        fun runValidate() {
                            formOpJob?.cancel()
                            lateinit var job: Job
                            job =
                                scope.launch {
                                    busy = true
                                    validated = false
                                    message = ""
                                    val inputKey = key
                                    val inputType = type
                                    val inputProfileId = edit?.id
                                    try {
                                        val p = profile()
                                        val adapter = app.provider(p.type)
                                        if (adapter == null) {
                                            message = resources.getString(R.string.provider_type_unavailable)
                                            return@launch
                                        }
                                        val error = adapter.validate(p, secret(p))
                                        if (!adding && editId == null) return@launch
                                        if (p.type != type || p.displayName != name.trim() ||
                                            p.baseUrl !=
                                            runCatching {
                                                Endpoints.normalize(base, BuildConfig.DEBUG, effectiveAllowLanHttp())
                                            }.getOrNull() ||
                                            p.selectedModelId != model.trim() ||
                                            p.allowLanHttp != effectiveAllowLanHttp() ||
                                            key != inputKey ||
                                            inputProfileId != edit?.id
                                        ) {
                                            message = resources.getString(R.string.provider_inputs_changed)
                                            return@launch
                                        }
                                        validated = error == null
                                        message =
                                            error
                                                ?.let { errorText(resources, it.code(hasText = false)) }
                                                ?: resources.getString(R.string.provider_connected)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: CredentialUnavailable) {
                                        if (inputProfileId == edit?.id &&
                                            inputType == type &&
                                            (adding || editId != null)
                                        ) {
                                            validated = false
                                            message = resources.getString(R.string.provider_error_credential_reentry)
                                        }
                                    } catch (failure: Exception) {
                                        if (inputProfileId == edit?.id &&
                                            inputType == type &&
                                            (adding || editId != null)
                                        ) {
                                            message =
                                                if (failure.message == INVALID_KEY_CHARS_MSG) {
                                                    resources.getString(R.string.provider_key_invalid_chars)
                                                } else {
                                                    validationCause(failure)
                                                        ?.let { errorText(resources, it.code(hasText = false)) }
                                                        ?: validationErrorText(resources, failure)
                                                        ?: resources.getString(R.string.provider_error_check_fields)
                                                }
                                        }
                                    } finally {
                                        if (formOpJob === job) {
                                            formOpJob = null
                                            busy = false
                                        }
                                    }
                                }
                            formOpJob = job
                        }
                        if (needsLocalNetworkPermission(base, effectiveAllowLanHttp())) {
                            withLocalNetworkPermission { runValidate() }
                        } else {
                            runValidate()
                        }
                    }) {
                        Text(
                            stringResource(R.string.provider_validate),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                item {
                    val original = edit
                    val connectivityChanged =
                        original == null ||
                            type != original.type ||
                            base.trim() != original.baseUrl ||
                            model.trim() != original.selectedModelId ||
                            effectiveAllowLanHttp() != original.allowLanHttp
                    val needsValidation = key.isNotBlank() || connectivityChanged
                    val ready =
                        name.isNotBlank() && base.isNotBlank() && model.isNotBlank() &&
                            (key.isNotBlank() || original != null)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && ready,
                            onClick = {
                                fun runSave() {
                                    formOpJob?.cancel()
                                    lateinit var job: Job
                                    job =
                                        scope.launch {
                                            try {
                                                stopPairing()
                                                saveProfile()
                                            } finally {
                                                if (formOpJob === job) {
                                                    formOpJob = null
                                                    busy = false
                                                }
                                            }
                                        }
                                    formOpJob = job
                                }
                                if (needsLocalNetworkPermission(base, effectiveAllowLanHttp())) {
                                    withLocalNetworkPermission { runSave() }
                                } else {
                                    runSave()
                                }
                            },
                        ) {
                            Text(
                                stringResource(R.string.provider_save),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (needsValidation && !validated && ready) {
                            Text(
                                stringResource(R.string.provider_not_validated),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (models.isNotEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = {
                                models = emptyList()
                                formModelFilter = ""
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.provider_hide_models),
                                fontSize = 13.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    item {
                        Entry(stringResource(R.string.provider_model_filter_hint), formModelFilter) {
                            formModelFilter = it
                        }
                    }
                    val filterQuery = formModelFilter.trim()
                    val filteredFormModels =
                        if (filterQuery.isEmpty()) {
                            models
                        } else {
                            models.filter { it.contains(filterQuery, ignoreCase = true) }
                        }
                    items(filteredFormModels, key = { "form-model-$it" }) { id ->
                        Button(onClick = {
                            model = id
                            validated = false
                            models = emptyList()
                            formModelFilter = ""
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                id,
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                val deleting = edit
                if (deleting != null) {
                    item {
                        LaunchedEffect(confirmDelete) {
                            if (confirmDelete) {
                                delay(5000L)
                                confirmDelete = false
                            }
                        }
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && !pairingStarting && pairing == null,
                            colors =
                                if (confirmDelete) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF3A1214),
                                        contentColor = MaterialTheme.colorScheme.error,
                                    )
                                } else {
                                    ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    )
                                },
                            border =
                                ButtonDefaults.outlinedButtonBorder(
                                    enabled = !busy && !pairingStarting && pairing == null,
                                    borderColor =
                                        if (confirmDelete) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                        },
                                ),
                            onClick = {
                                if (!confirmDelete) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    confirmDelete = true
                                    return@OutlinedButton
                                }
                                formOpJob?.cancel()
                                lateinit var job: Job
                                job =
                                    scope.launch {
                                        stopPairing()
                                        busy = true
                                        try {
                                            app.settings.delete(deleting.id)
                                            pickerModelCache = pickerModelCache - deleting.id
                                            editId = null
                                            adding = false
                                            allowLanHttp = false
                                            models = emptyList()
                                            formModelFilter = ""
                                            validated = false
                                            savedSecondaryProfileId = null
                                            modelPicker = false
                                            key = ""
                                            confirmDelete = false
                                            message = resources.getString(R.string.provider_deleted)
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            message = resources.getString(R.string.provider_delete_failed)
                                        } finally {
                                            if (formOpJob === job) {
                                                formOpJob = null
                                                busy = false
                                            }
                                        }
                                    }
                                formOpJob = job
                            },
                        ) {
                            Text(
                                stringResource(
                                    if (confirmDelete) R.string.provider_delete_confirm else R.string.provider_delete,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        WatchScrollIndicator(state = listState, isRound = metrics.isRound)
    }
}

@Composable
private fun rememberSyncedTextFieldState(
    value: String,
    resetKey: Any? = Unit,
    onChange: (String) -> Unit,
): TextFieldState {
    val state = remember(resetKey) { TextFieldState(value) }
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    val pendingEchoes = remember(resetKey) { ArrayDeque<String>() }
    LaunchedEffect(value) {
        val idx = pendingEchoes.indexOf(value)
        if (idx >= 0) {
            repeat(idx + 1) { pendingEchoes.removeFirst() }
        } else {
            pendingEchoes.clear()
            if (state.text.toString() != value) {
                state.setTextAndPlaceCursorAtEnd(value)
            }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .collect { text ->
                if (text != currentValue) {
                    pendingEchoes.addLast(text)
                    currentOnChange(text)
                }
            }
    }
    return state
}

@Composable
private fun LabeledFieldShell(
    label: String,
    field: @Composable (Modifier) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Decorative. The field below carries the same label as its contentDescription, so leaving
        // this Text in the accessibility tree made TalkBack read every entry's name twice: once for
        // the label node, once for the field it labels.
        Text(
            label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
        field(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .onFocusChanged { focused = it.isFocused }
                .background(Color(0xFF202124), RoundedCornerShape(14.dp))
                .border(1.dp, if (focused) Color(0xFFA8C7FA) else Color(0xFF41454D), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
private fun Entry(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    val state = rememberSyncedTextFieldState(value = value, onChange = onChange)
    LabeledFieldShell(label) { modifier ->
        BasicTextField(
            state = state,
            modifier = modifier,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Color.White),
        )
    }
}

@Composable
private fun SecretEntry(
    label: String,
    value: String,
    reveal: Boolean,
    resetKey: Any?,
    onChange: (String) -> Unit,
) {
    // Non-saveable by contract: secret text must never be persisted to SavedStateRegistry.
    val state = rememberSyncedTextFieldState(value = value, resetKey = resetKey, onChange = onChange)
    LabeledFieldShell(label) { modifier ->
        BasicSecureTextField(
            state = state,
            modifier = modifier,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Color.White),
            textObfuscationMode =
                if (reveal) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        )
    }
}
