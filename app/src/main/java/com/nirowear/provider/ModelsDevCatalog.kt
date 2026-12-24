package com.nirowear.provider

import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

internal sealed interface ModelsDevLookup {
    data object NotFound : ModelsDevLookup

    data object NoEffort : ModelsDevLookup

    data class Found(
        val efforts: List<ReasoningEffort>,
        val defaultEffort: ReasoningEffort? = null,
    ) : ModelsDevLookup
}

/**
 * First-pass capability lookup against the community models.dev catalog.
 *
 * The full `api.json` is ~7.5 MB, too heavy to pull on a watch. Provider catalog files are tiny TOML
 * documents in the same repository, so only `provider.toml` (to verify the API base) and the exact
 * model file are fetched, with a short per-request deadline. No credentials are sent; failures are
 * silent so the caller can fall back to the provider's own metadata.
 */
internal class ModelsDevCatalog(
    private val http: ProviderHttp,
    private val rawBaseUrl: String = "https://raw.githubusercontent.com/anomalyco/models.dev/dev",
) {
    suspend fun lookup(
        profileBaseUrl: String,
        modelId: String,
    ): ModelsDevLookup {
        val base = canonicalBase(profileBaseUrl) ?: return ModelsDevLookup.NotFound
        val host = profileBaseUrl.toHttpUrlOrNull()?.host ?: return ModelsDevLookup.NotFound
        if (isLocalOrPrivateHost(host)) return ModelsDevLookup.NotFound
        val model = modelId.trim()
        if (model.isEmpty() || model.length > 256) return ModelsDevLookup.NotFound
        for (slug in slugCandidates(host)) {
            val providerToml = fetchText(providersUrl(slug, "provider.toml")) ?: continue
            val api = parseModelsDevProviderApi(providerToml) ?: continue
            if (canonicalBase(api) != base) continue
            val modelToml = fetchModelToml(slug, model) ?: return ModelsDevLookup.NotFound
            return parseModelsDevModelToml(modelToml)
        }
        return ModelsDevLookup.NotFound
    }

    private suspend fun fetchModelToml(
        slug: String,
        modelId: String,
    ): String? {
        val segments = modelId.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null
        val path =
            listOf("providers", slug, "models") +
                segments.dropLast(1) + (segments.last() + ".toml")
        return fetchText(rawUrl(*path.toTypedArray()))
    }

    private suspend fun fetchText(url: HttpUrl): String? =
        try {
            http.fetch(
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", "NiroWear")
                    .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp = true))
                    .build(),
                timeoutMs = PER_REQUEST_TIMEOUT_MS,
                maxBytes = MAX_TOML_BYTES,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private fun providersUrl(
        slug: String,
        file: String,
    ): HttpUrl = rawUrl("providers", slug, file)

    private fun rawUrl(vararg path: String): HttpUrl {
        val builder = requireNotNull(rawBaseUrl.trimEnd('/').toHttpUrlOrNull()).newBuilder()
        for (segment in path) {
            builder.addPathSegment(segment)
        }
        return builder.build()
    }

    private fun slugCandidates(host: String): List<String> {
        val labels = host.lowercase().split('.').filter { it.isNotEmpty() }
        val withoutTld = if (labels.size > 1) labels.dropLast(1) else labels
        val generic = setOf("api", "www", "inference", "app", "chat", "go", "gateway", "proxy", "v1")
        val cleaned = withoutTld.dropWhile { it in generic }.ifEmpty { withoutTld }
        val candidates = linkedSetOf<String>()
        candidates += cleaned.joinToString("-")
        if (cleaned.size > 1) candidates += cleaned.joinToString(".")
        candidates += cleaned.last()
        candidates += labels.first()
        candidates += host.replace('.', '-')
        return candidates
            .filter { it.matches(Regex("[a-z0-9][a-z0-9-]{0,63}")) }
            .distinct()
            .take(MAX_SLUG_CANDIDATES)
    }

    private fun isLocalOrPrivateHost(host: String): Boolean {
        val lower = host.lowercase()
        if (lower == "localhost" || lower.endsWith(".local") || ':' in lower) return true
        val parts = lower.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) return true
        return false
    }

    private fun canonicalBase(raw: String): String? {
        val url = raw.trim().toHttpUrlOrNull() ?: return null
        val segments = url.encodedPathSegments.filter { it.isNotEmpty() }
        val defaultPort =
            if (url.scheme == "https") {
                443
            } else if (url.scheme == "http") {
                80
            } else {
                -1
            }
        val port = if (url.port == defaultPort) "" else ":${url.port}"
        val path = if (segments.isEmpty()) "" else "/" + segments.joinToString("/")
        return "${url.scheme.lowercase()}://${url.host.lowercase()}$port$path"
    }

    companion object {
        private const val PER_REQUEST_TIMEOUT_MS = 5_000L
        private const val MAX_TOML_BYTES = 64L * 1024L
        private const val MAX_SLUG_CANDIDATES = 4
    }
}

internal fun parseModelsDevProviderApi(toml: String): String? =
    Regex("""(?m)^\s*api\s*=\s*["']([^"']+)["']""")
        .find(toml)
        ?.groupValues
        ?.get(1)

internal fun parseModelsDevModelToml(toml: String): ModelsDevLookup {
    val block =
        Regex("""(?m)^\s*reasoning\s*=\s*\{([^}]*)\}""")
            .find(toml)
            ?.groupValues
            ?.get(1)
            ?: Regex("""(?ms)^\s*\[capabilities\.reasoning\]\s*\n(.*?)(?=^\s*\[|\z)""")
                .find(toml)
                ?.groupValues
                ?.get(1)
            ?: return ModelsDevLookup.NoEffort
    if (Regex("""\bsupported\s*=\s*false\b""").containsMatchIn(block)) return ModelsDevLookup.NoEffort
    val effortRaw =
        Regex("""\beffort\s*=\s*\[([^\]]*)\]""")
            .find(block)
            ?.groupValues
            ?.get(1)
            ?: return ModelsDevLookup.NoEffort
    val efforts =
        Regex("""["']([^"']+)["']""")
            .findAll(effortRaw)
            .mapNotNull { ReasoningEffort.fromWire(it.groupValues[1]) }
            .toList()
            .canonicalEfforts()
    if (efforts.isEmpty()) return ModelsDevLookup.NoEffort
    val defaultRaw =
        Regex("""\b(?:default_effort|default_level|default)\s*=\s*["']([^"']+)["']""")
            .find(block)
            ?.groupValues
            ?.get(1)
    val default = ReasoningEffort.fromWire(defaultRaw)?.takeIf { it in efforts }
    return ModelsDevLookup.Found(efforts, default)
}
