package com.nirowear.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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
import com.nirowear.provider.DISCOVERY_BUDGET_MS
import com.nirowear.provider.Endpoints
import com.nirowear.provider.ModelDiscoveryResult
import com.nirowear.provider.ProviderError
import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ProviderType
import com.nirowear.provider.SafeProviderException
import com.nirowear.provider.SecretValue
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
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember(edit?.id) { mutableStateOf(false) }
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
    var pairingShowWifiAction by remember { mutableStateOf(false) }
    var pairingFetchScope by remember { mutableStateOf<CoroutineScope?>(null) }
    var pairingNote by remember { mutableStateOf("") }
    var remainingSecs by remember(pairing) { mutableIntStateOf(pairing?.remainingSeconds() ?: 0) }
    var pendingLocalNetworkAction by remember { mutableStateOf<(() -> Unit)?>(null) }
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
            }
        }
    // Remote input is what makes typing on a watch tolerable, so advertise it only when the enabled
    // IME list actually contains a provider that supports it.
    val remoteTyping = remember { remoteTypingAvailable(enabledImePackages(context)) }
    val listState = rememberLazyListState()
    BindSimpleRotaryScroll(listState)
    LaunchedEffect(adding, edit?.id, pairing != null, modelPicker) { listState.scrollToItem(0) }
    LaunchedEffect(type, base, key, allowLanHttp, edit?.id) { models = emptyList() }
    val selectedProfile = state.selected
    val inPickerMode = modelPicker && !adding && editId == null && selectedProfile != null
    var pickerQuery by remember(selectedProfile?.id) { mutableStateOf("") }
    var pickerModels by remember(selectedProfile?.id) { mutableStateOf<List<String>>(emptyList()) }
    var pickerLoading by remember { mutableStateOf(false) }
    var pickerError by remember(selectedProfile?.id) { mutableStateOf("") }
    var pickingProvider by remember(inPickerMode) { mutableStateOf(false) }
    LaunchedEffect(inPickerMode, selectedProfile?.id) {
        val target = selectedProfile ?: return@LaunchedEffect
        if (!inPickerMode) return@LaunchedEffect
        if (target.allowLanHttp && !hasLocalNetworkPermission(context)) {
            pickerLoading = false
            pickerModels = emptyList()
            pickerError = resources.getString(R.string.provider_local_network_denied)
            return@LaunchedEffect
        }
        pickerLoading = true
        pickerError = ""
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
                    pickerModels = result.ids
                }

                is ModelDiscoveryResult.Unavailable -> {
                    pickerModels = emptyList()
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
        } catch (_: Exception) {
            pickerModels = emptyList()
            pickerError = resources.getString(R.string.provider_models_unavailable)
        } finally {
            pickerLoading = false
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
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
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
    val keepScreenOn = pairing != null
    DisposableEffect(keepScreenOn) {
        val window = (context as? android.app.Activity)?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    fun effectiveAllowLanHttp(selectedType: ProviderType = type): Boolean =
        allowLanHttp && selectedType == ProviderType.OPENAI_COMPATIBLE

    fun profile(): ProviderProfile {
        val currentEdit = editId?.let { id -> state.profiles.find { it.id == id } }
        val lanHttp = effectiveAllowLanHttp()
        return ProviderProfile(
            currentEdit?.id ?: UUID.randomUUID().toString(),
            type,
            name.trim(),
            Endpoints.normalize(base, BuildConfig.DEBUG, lanHttp),
            model.trim(),
            currentEdit?.credentialRef ?: UUID.randomUUID().toString(),
            allowLanHttp = lanHttp,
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
    suspend fun saveProfile(explicit: SecretValue? = null): Boolean {
        busy = true
        val hadPrevious = editId != null && state.profiles.any { it.id == editId }
        try {
            val supplied = explicit ?: key.takeIf { it.isNotBlank() }?.let { requireCleanManualKey(it) }
            val cleaned =
                app.settings.save(profile(), supplied) { p, candidate ->
                    // A missing adapter is a configuration error, not a null to assert away:
                    // report it as a validation failure the user can see.
                    val adapter = app.provider(p.type) ?: return@save ProviderError.PROTOCOL
                    adapter.validate(p, candidate)
                }
            key = ""
            editId = null
            adding = false
            allowLanHttp = false
            models = emptyList()
            confirmDelete = false
            pairingNote = ""
            message =
                if (cleaned) {
                    resources.getString(R.string.provider_saved_ok)
                } else {
                    resources.getString(R.string.provider_saved_cleanup_pending)
                }
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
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
            return false
        } finally {
            busy = false
        }
    }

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
        pairingNote = note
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
            confirmDelete = false
            message = ""
        }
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
        val preset = PairingPreset(type, name.trim(), base.trim(), model.trim(), effectiveAllowLanHttp())
        val wasEditingId = edit?.id
        pairingStarting = true
        pairingConnected = false
        pairingShowWifiAction = false
        pairingNote = resources.getString(R.string.provider_pairing_starting)
        val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        pairingFetchScope?.cancel()
        pairingFetchScope = fetchScope
        pairingJob =
            scope.launch {
                var acquiredWifi: PairingWifiSession? = null
                var acquiredServer: PairingServer? = null
                val result =
                    try {
                        withContext(Dispatchers.IO) {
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
                                                            adapter.listModels(
                                                                temp,
                                                                SecretValue(sanitizeKey(req.apiKey)),
                                                            )
                                                        } ?: ModelDiscoveryResult.Unavailable(ProviderError.TIMEOUT)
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
                                        onAcceptPayload = { payload ->
                                            if (!scope.isActive) {
                                                false
                                            } else {
                                                val deferred = CompletableDeferred<Boolean>()
                                                lateinit var saveJob: Job
                                                saveJob =
                                                    scope.launch {
                                                        try {
                                                            if (pairing !== created || !isActive) {
                                                                deferred.complete(false)
                                                                return@launch
                                                            }
                                                            editId = wasEditingId
                                                            adding = wasEditingId == null
                                                            reveal = false
                                                            validated = false
                                                            models = emptyList()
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
                                                            val saved =
                                                                saveProfile(SecretValue(sanitizeKey(payload.apiKey)))
                                                            if (!saved && message.isNotBlank()) {
                                                                pairingNote = message
                                                            }
                                                            deferred.complete(saved)
                                                        } catch (cancelled: CancellationException) {
                                                            deferred.complete(false)
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            deferred.complete(false)
                                                        } finally {
                                                            if (pairingAcceptJob === saveJob) pairingAcceptJob = null
                                                        }
                                                    }
                                                pairingAcceptJob = saveJob
                                                val accepted =
                                                    runBlocking {
                                                        withTimeoutOrNull(25_000L) { deferred.await() } == true
                                                    }
                                                if (!accepted) saveJob.cancel()
                                                accepted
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
                    bottom = metrics.listVerticalDp + if (metrics.isRound) 44.dp else 0.dp,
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
                            if (isSel) {
                                Button(
                                    onClick = selectProv,
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        p.displayName,
                                        modifier = Modifier.fillMaxWidth(),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = selectProv,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        p.displayName,
                                        modifier = Modifier.fillMaxWidth(),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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
                            onClick = {
                                formOpJob?.cancel()
                                lateinit var job: Job
                                job =
                                    scope.launch {
                                        busy = true
                                        pickerError = ""
                                        try {
                                            app.settings.save(active.copy(selectedModelId = typedModel), null)
                                            if (formOpJob === job) {
                                                message = resources.getString(R.string.provider_saved_ok)
                                                modelPicker = false
                                                if (initialModelPicker) onBack()
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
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
                            },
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
                }
                val filteredPickerModels =
                    if (typedModel.isEmpty()) {
                        pickerModels
                    } else {
                        pickerModels.filter { it.contains(typedModel, ignoreCase = true) }
                    }
                items(filteredPickerModels, key = { "pick-model-$it" }) { id ->
                    val isCurrent = id == active.selectedModelId
                    val applyModel: () -> Unit = {
                        formOpJob?.cancel()
                        lateinit var job: Job
                        job =
                            scope.launch {
                                busy = true
                                pickerError = ""
                                try {
                                    app.settings.save(active.copy(selectedModelId = id), null)
                                    if (formOpJob === job) {
                                        message = resources.getString(R.string.provider_saved_ok)
                                        modelPicker = false
                                        if (initialModelPicker) onBack()
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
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
                    if (isCurrent) {
                        Button(
                            onClick = applyModel,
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
                    } else {
                        OutlinedButton(
                            onClick = applyModel,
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
                if (selectedProfile != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { modelPicker = true },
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
                                onClick = {
                                    editId = selectedProfile.id
                                    adding = false
                                    type = selectedProfile.type
                                    name = selectedProfile.displayName
                                    base = selectedProfile.baseUrl
                                    model = selectedProfile.selectedModelId
                                    allowLanHttp = selectedProfile.allowLanHttp
                                    key = ""
                                    validated = false
                                    reveal = false
                                    models = emptyList()
                                    confirmDelete = false
                                    pairingShowWifiAction = false
                                    pairingNote = ""
                                    message = resources.getString(R.string.provider_key_configured)
                                },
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
                        }
                    }
                }
                val orderedProfiles = state.profiles.sortedByDescending { it.id == state.selectedId }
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
                            } catch (
                                cancelled: CancellationException,
                            ) {
                                throw cancelled
                            } catch (_: Exception) {
                                message = resources.getString(R.string.provider_select_failed)
                            }
                        }
                    }
                    if (isSelected) {
                        Button(onClick = selectProfile, modifier = Modifier.fillMaxWidth()) {
                            Text(label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        OutlinedButton(onClick = selectProfile, modifier = Modifier.fillMaxWidth()) {
                            Text(label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                        // ponytail: recreate password semantics; remove when Compose fixes dynamic isPassword updates.
                        key(reveal) {
                            Entry(
                                stringResource(R.string.provider_label_api_key),
                                key,
                                keyboardType = KeyboardType.Password,
                                visualTransformation =
                                    if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                            ) {
                                // Trim at the boundary: a trailing newline from a clipboard bridge otherwise
                                // surfaces as an invisible character that only fails at save time.
                                key = sanitizeKey(it)
                                validated = false
                            }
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
                        if (effectiveAllowLanHttp()) withLocalNetworkPermission { runDiscover() } else runDiscover()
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
                if (models.isNotEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = { models = emptyList() },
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
                }
                items(models, key = { it }) { id ->
                    Button(onClick = {
                        model = id
                        validated = false
                        models = emptyList()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            id,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                item {
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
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
                                if (effectiveAllowLanHttp()) withLocalNetworkPermission { runSave() } else runSave()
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
                            enabled = !busy,
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor =
                                        if (confirmDelete) Color(0xFF3A1214) else Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                            border =
                                ButtonDefaults.outlinedButtonBorder(
                                    enabled = !busy,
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
                                            editId = null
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
private fun Entry(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit,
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
        BasicTextField(
            value,
            onChange,
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .onFocusChanged { focused = it.isFocused }
                .background(Color(0xFF202124), RoundedCornerShape(14.dp))
                .border(1.dp, if (focused) Color(0xFFA8C7FA) else Color(0xFF41454D), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .semantics { contentDescription = label },
            singleLine = true,
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Color.White),
        )
    }
}
