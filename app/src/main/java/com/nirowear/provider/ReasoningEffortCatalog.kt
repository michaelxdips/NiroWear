package com.nirowear.provider

/**
 * Documented per-model effort capabilities for endpoints that do not expose them in metadata.
 *
 * Source of truth (inspected 2026-12-24):
 * - OpenAI model pages / reasoning guide: developers.openai.com/api/docs/models and
 *   developers.openai.com/api/docs/guides/reasoning. `/v1/models` and `/v1/models/{id}` carry no
 *   capability fields, so only exact documented model IDs are listed; unknown or dated snapshot
 *   IDs return null instead of guessing from a model-name family.
 * - Gemini thinking guide: ai.google.dev/gemini-api/docs/generate-content/thinking and
 *   ai.google.dev/gemini-api/docs/thinking. `/v1beta/models/{model}` reports only a `thinking`
 *   boolean, not the supported levels, so supported `thinkingLevel` values come from the documented
 *   model table and the boolean is still checked at discovery time.
 */
internal object ReasoningEffortCatalog {
    private val openAiEfforts: Map<String, List<ReasoningEffort>> =
        buildMap {
            // GPT-6 family (Responses reasoning.effort).
            val lowToMax =
                listOf(
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                    ReasoningEffort.XHIGH,
                    ReasoningEffort.MAX,
                )
            val noneToMax = listOf(ReasoningEffort.NONE) + lowToMax
            for (id in listOf("gpt-6.3-astra", "gpt-6.2-astra", "gpt-6.2-sol", "gpt-6-astra")) {
                put(id, lowToMax)
            }
            for (id in listOf("gpt-6.1-terra", "gpt-6-luna")) {
                put(id, noneToMax)
            }
            // GPT-5 family.
            for (id in listOf("gpt-5.6", "gpt-5.6-terra", "gpt-5.6-luna")) {
                put(id, noneToMax)
            }
            val noneToXhigh =
                listOf(
                    ReasoningEffort.NONE,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                    ReasoningEffort.XHIGH,
                )
            for (id in listOf("gpt-5.5", "gpt-5.4", "gpt-5.4-mini", "gpt-5.2")) {
                put(id, noneToXhigh)
            }
            for (id in listOf("gpt-5.4-pro", "gpt-5.2-pro")) {
                put(id, listOf(ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH))
            }
            val minimalToHigh =
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                )
            for (id in listOf("gpt-5", "gpt-5-mini", "gpt-5-nano")) {
                put(id, minimalToHigh)
            }
            // Earlier reasoning models documented as low/medium/high only.
            for (id in listOf("o1", "o3", "o3-mini", "o4-mini")) {
                put(id, listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH))
            }
        }

    private val geminiEfforts: Map<String, List<ReasoningEffort>> =
        mapOf(
            "gemini-4-carbon" to listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            "gemini-4-argon" to listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            "gemini-4-neon" to
                listOf(
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                    ReasoningEffort.XHIGH,
                ),
            "gemini-4-hydrogen" to
                listOf(
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                    ReasoningEffort.XHIGH,
                ),
            "gemini-helium" to
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                    ReasoningEffort.XHIGH,
                ),
            "gemini-3.8-flash" to listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            "gemini-3.7-flash" to listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            "gemini-3.6-flash" to
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                ),
            "gemini-3.5-flash-lite" to
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                ),
            "gemini-3.1-pro-preview" to listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            "gemini-3.1-flash-lite" to
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                ),
            "gemini-3.1-flash-lite-image" to listOf(ReasoningEffort.MINIMAL, ReasoningEffort.HIGH),
            "gemini-3-flash-preview" to
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                ),
            "gemini-3-pro-preview" to listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            "gemini-robotics-er-2-preview" to
                listOf(
                    ReasoningEffort.MINIMAL,
                    ReasoningEffort.LOW,
                    ReasoningEffort.MEDIUM,
                    ReasoningEffort.HIGH,
                ),
        )

    fun openAi(modelId: String): List<ReasoningEffort>? = openAiEfforts[modelId.trim()]

    fun gemini(modelId: String): List<ReasoningEffort>? = geminiEfforts[modelId.trim().removePrefix("models/")]
}

internal fun List<ReasoningEffort>.canonicalEfforts(): List<ReasoningEffort> = distinct().sortedBy { it.ordinal }

internal fun List<ReasoningEffort>?.supportedOrUnsupported(
    defaultEffort: ReasoningEffort? = null,
): ReasoningEffortSupport {
    val canonical = this?.canonicalEfforts().orEmpty()
    if (canonical.isEmpty()) return ReasoningEffortSupport.Unsupported
    val validDefault = defaultEffort?.takeIf { it in canonical }
    return ReasoningEffortSupport.Supported(canonical, validDefault)
}
