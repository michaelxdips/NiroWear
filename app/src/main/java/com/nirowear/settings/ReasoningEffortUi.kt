package com.nirowear.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nirowear.NiroApplication
import com.nirowear.R
import com.nirowear.data.reasoningOverrideKey
import com.nirowear.provider.DISCOVERY_BUDGET_MS
import com.nirowear.provider.ProviderError
import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ReasoningEffort
import com.nirowear.provider.ReasoningEffortSupport
import com.nirowear.provider.SafeProviderException
import com.nirowear.provider.canonicalEfforts
import com.nirowear.security.CredentialUnavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@StringRes
internal fun reasoningEffortLabelRes(effort: ReasoningEffort?): Int =
    when (effort) {
        null -> R.string.provider_effort_default
        ReasoningEffort.NONE -> R.string.provider_effort_none
        ReasoningEffort.MINIMAL -> R.string.provider_effort_minimal
        ReasoningEffort.LOW -> R.string.provider_effort_low
        ReasoningEffort.MEDIUM -> R.string.provider_effort_medium
        ReasoningEffort.HIGH -> R.string.provider_effort_high
        ReasoningEffort.XHIGH -> R.string.provider_effort_xhigh
        ReasoningEffort.MAX -> R.string.provider_effort_max
    }

/** Shows the model default next to Default when the provider/catalog supplied one. */
@Composable
internal fun reasoningEffortStatusLabel(
    effort: ReasoningEffort?,
    defaultEffort: ReasoningEffort?,
): String {
    val label = stringResource(reasoningEffortLabelRes(effort))
    return if (effort == null && defaultEffort != null) {
        stringResource(R.string.provider_effort_default_with, stringResource(reasoningEffortLabelRes(defaultEffort)))
    } else {
        label
    }
}

/** The stored choice only applies while the active model still advertises it. */
internal fun effectiveReasoningEffort(
    stored: ReasoningEffort?,
    supported: List<ReasoningEffort>,
): ReasoningEffort? = stored?.takeIf { it in supported }

/**
 * Cycles Default -> each supported level (low to high) -> Default. A stored level that no longer
 * belongs to the current model is treated as Default so a model switch can never send a stale value.
 */
internal fun cycleReasoningEffort(
    current: ReasoningEffort?,
    supported: List<ReasoningEffort>,
): ReasoningEffort? {
    val ordered = supported.canonicalEfforts()
    if (ordered.isEmpty()) return null
    val cycle = listOf<ReasoningEffort?>(null) + ordered
    val effective = current?.takeIf { it in ordered }
    val index = cycle.indexOf(effective)
    return cycle[(index + 1) % cycle.size]
}

/**
 * Process-local memory of verified capabilities, so the Reader Menu can offer the quick toggle
 * without issuing a request every time it opens. Failures are never cached; switching a model changes
 * the key.
 */
internal object ReasoningEffortSupportCache {
    private val entries = java.util.concurrent.ConcurrentHashMap<String, ReasoningEffortSupport>()

    private fun key(profile: ProviderProfile): String =
        "${profile.type.name}|${profile.baseUrl}|${profile.selectedModelId}|${profile.allowLanHttp}"

    fun put(
        profile: ProviderProfile,
        support: ReasoningEffortSupport,
    ) {
        if (support is ReasoningEffortSupport.Supported || support is ReasoningEffortSupport.Unsupported) {
            entries[key(profile)] = support
        }
    }

    fun get(profile: ProviderProfile): ReasoningEffortSupport? = entries[key(profile)]

    fun clear() = entries.clear()
}

/**
 * Reads the active model's effort options. Bounded like model discovery; any credential or network
 * failure surfaces as [ReasoningEffortSupport.Unavailable] and the UI shows no editable control.
 */
internal suspend fun discoverReasoningEffortSupport(
    app: NiroApplication,
    profile: ProviderProfile,
): ReasoningEffortSupport {
    val manual =
        runCatching {
            app.settings.state
                .first()
                .reasoningOverrides[
                reasoningOverrideKey(profile.id, profile.baseUrl, profile.selectedModelId),
            ]
        }.getOrNull()
    if (!manual.isNullOrEmpty()) {
        return ReasoningEffortSupport.Supported(manual.canonicalEfforts())
    }
    val adapter =
        app.provider(profile.type)
            ?: return ReasoningEffortSupport.Unavailable(ProviderError.PROVIDER_UNSUPPORTED)
    val result =
        try {
            val secret = withContext(Dispatchers.IO) { app.secrets.read(profile.credentialRef) }
            withTimeoutOrNull(DISCOVERY_BUDGET_MS) {
                adapter.reasoningEfforts(profile, secret)
            } ?: ReasoningEffortSupport.Unavailable(ProviderError.TIMEOUT)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: CredentialUnavailable) {
            ReasoningEffortSupport.Unavailable(ProviderError.CREDENTIAL_REENTRY)
        } catch (error: SafeProviderException) {
            ReasoningEffortSupport.Unavailable(error.error)
        } catch (_: Exception) {
            ReasoningEffortSupport.Unavailable(ProviderError.PROTOCOL)
        }
    ReasoningEffortSupportCache.put(profile, result)
    return result
}
