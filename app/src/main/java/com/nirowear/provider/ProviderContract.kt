package com.nirowear.provider

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

enum class ProviderType { OPENAI_COMPATIBLE, OPENAI, GEMINI, ANTHROPIC }

// Brand casing, not title-casing: "Openai"/"Gemini" from name.lowercase() read as typos.
val ProviderType.label: String
    get() =
        when (this) {
            ProviderType.OPENAI_COMPATIBLE -> "compatible"
            ProviderType.OPENAI -> "OpenAI"
            ProviderType.GEMINI -> "Gemini"
            ProviderType.ANTHROPIC -> "Anthropic"
        }

enum class ChatRole { USER, ASSISTANT }

data class ProviderProfile(
    val id: String,
    val type: ProviderType,
    val displayName: String,
    val baseUrl: String,
    val selectedModelId: String,
    val credentialRef: String,
    val allowLanHttp: Boolean = false,
    val reasoningEffort: ReasoningEffort? = null,
)

/**
 * Provider-neutral reasoning depth. The wire spelling is shared by the OpenAI and compatible
 * protocols; each adapter maps it to its native request field (Anthropic `output_config.effort`,
 * Gemini `generationConfig.thinkingConfig.thinkingLevel`, ...).
 *
 * Order is low to high so UI cycling and metadata parsing are deterministic.
 */
enum class ReasoningEffort(
    val wire: String,
) {
    NONE("none"),
    MINIMAL("minimal"),
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    XHIGH("xhigh"),
    MAX("max"),
    ;

    companion object {
        fun fromWire(raw: String?): ReasoningEffort? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wire == normalized }
        }
    }
}

/**
 * What a model actually accepts for reasoning effort, as reported by provider metadata or the
 * official model capabilities for endpoints that expose none (OpenAI). [Unsupported] is a definite
 * "this model has no reasoning effort knob"; [Unavailable] means the capability could not be read
 * right now and the UI must not invent options.
 */
sealed interface ReasoningEffortSupport {
    data object Unsupported : ReasoningEffortSupport

    data class Supported(
        val efforts: List<ReasoningEffort>,
        val defaultEffort: ReasoningEffort? = null,
    ) : ReasoningEffortSupport

    data class Unavailable(
        val error: ProviderError,
    ) : ReasoningEffortSupport
}

data class ChatMessage(
    val role: ChatRole,
    val rawContent: String,
)

data class ChatRequest(
    val messages: List<ChatMessage>,
    val systemInstruction: String = SYSTEM_INSTRUCTION,
    val openAiContinuation: OpenAiContinuation? = null,
    val reasoningEffort: ReasoningEffort? = null,
)

data class OpenAiPhase(
    val length: Int,
    val phase: String? = null,
)

/** Auxiliary phase boundaries only. No opaque Items, reasoning, or canonical text. */
data class OpenAiContinuation(
    val profileId: String,
    val modelId: String,
    val baseUrl: String,
    val phases: Map<Int, List<OpenAiPhase>>,
)

const val SYSTEM_INSTRUCTION =
    // AGENTS.md, UX contract: "Never shorten an answer merely because the screen is small. Solve small
    // screens with layout, scrolling, typography and content transformation." Ask for direct, accurate
    // answers without filler or unsolicited lecturing, and use STRUCTURE (headings, lists, tables,
    // code, display math) so long answers stay navigable on a 466 px round screen without truncation.
    "You are answering on a smartwatch. Be accurate, direct, and strictly to the point: answer the " +
        "user's actual question immediately without filler, unsolicited lecturing, moralizing, or " +
        "unnecessary caveats. Length is set by the question, never by the screen: give the full " +
        "answer the question needs, and never drop required facts, caveats, steps, examples, code, " +
        "math or table rows to make it look shorter. Make a long answer readable with STRUCTURE: lead " +
        "with the answer, then use short paragraphs, headings, bullet or numbered lists, tables, fenced " +
        "code and display math instead of one wall of prose. Avoid repetition, unnecessary preamble, " +
        "and generic closing offers. " +
        "Do not destructively shorten requested code, math, tables, procedures, structured output, " +
        "or other tasks where completeness is the task. " +
        "Use Markdown and LaTeX when useful."

class SecretValue(
    private val value: String,
) {
    init {
        require(
            value.isNotBlank() && value.length <= 8192 && value.all { it.code in 33..126 },
        ) { "Invalid credential format" }
    }

    fun forRequest(): String = value

    override fun toString() = "[REDACTED]"
}

/**
 * Why a turn failed, as a STABLE TOKEN rather than a sentence.
 *
 * The English text used to be the enum's payload and was written straight into `messages.error`, so a
 * stored failure could never be shown in another language: the sentence was already chosen before the
 * row existed. Now the cause is stored as its own name (`NETWORK_UNAVAILABLE`), optionally with the
 * `|partial` marker, and the UI resolves it to a string resource at display time. Rows written before
 * this change hold prose; [parse] returns null for them and the renderer shows that prose unchanged,
 * which is the whole migration.
 */
enum class ProviderError(
    /**
     * True when the cause is one that can leave text behind. "Partial answer kept." is a promise about
     * THIS turn, and it is false whenever no text arrived — a failed connection test, a dead socket
     * before the first token, a portal page. The property is cause-only on purpose (validation paths
     * have no answer at all); [code] is the form that knows whether text survived.
     */
    private val keepsPartial: Boolean = false,
) {
    PROVIDER_REQUIRED,
    PROVIDER_UNSUPPORTED,
    INVALID_CREDENTIAL,
    PERMISSION_DENIED,
    RATE_LIMITED,
    MODEL_UNAVAILABLE,
    NETWORK_UNAVAILABLE,
    TIMEOUT(keepsPartial = true),
    RESPONSE_TOO_LARGE(keepsPartial = true),
    PROTOCOL(keepsPartial = true),
    PROMPT_BLOCKED,
    SERVER,
    HTTP,
    CREDENTIAL_REENTRY,
    ;

    /**
     * What gets stored: the cause, and the "partial answer kept" promise only when text actually
     * survived this turn. [hasText] must be measured, never assumed — an empty answer carrying that
     * promise is the app telling the user something false.
     */
    fun code(hasText: Boolean): String = if (keepsPartial && hasText) "$name$PARTIAL_MARKER" else name

    companion object {
        private const val PARTIAL_MARKER = "|partial"

        /** The cause in a stored value, or null when it is not one of these tokens (older prose rows). */
        fun parse(stored: String?): ProviderError? =
            stored
                ?.substringBefore(PARTIAL_MARKER)
                ?.let { token -> entries.firstOrNull { it.name == token } }

        /** True when the stored value carries the "partial answer kept" promise. */
        fun isPartial(stored: String?): Boolean = stored?.endsWith(PARTIAL_MARKER) == true
    }
}

// ponytail: 1M UTF-16 units per answer; raise only after watch heap/renderer acceptance.
internal const val MAX_RESPONSE_CHARS = 1_048_576

/**
 * Whole-operation budget for model discovery, per adapter.
 *
 * The HTTP client's own limits are per-socket (20 s connect, 90 s read), and discovery PAGES: three
 * slow pages meant the provider screen sat in "Discovering…" for minutes with no way out, because
 * nothing bounded the loop as a whole. This is the budget for one `listModels` call including every
 * page. It is generous enough for a cold radio and a 10k-entry catalog on a watch, and short enough
 * that a wedged endpoint is reported as a failure the user can act on (enter the model manually).
 */
internal const val DISCOVERY_BUDGET_MS = 30_000L

/**
 * Null-safe, type-safe read of a JSON string field. `JsonPrimitive.content` returns the literal
 * string "null" for JSON null, and `.jsonPrimitive` throws for objects/arrays, so untrusted
 * provider payloads must go through this instead.
 */
internal fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/**
 * Native Messages/GenerateContent require alternating roles; first-party combines consecutive
 * same-role turns and Bedrock/Vertex reject them. Canonical history stays provider-neutral, so the
 * adapters that need alternation merge adjacent turns at the wire boundary.
 */
internal fun List<ChatMessage>.withAlternatingRoles(): List<ChatMessage> {
    val merged = mutableListOf<ChatMessage>()
    forEach { message ->
        val previous = merged.lastOrNull()
        if (previous != null && previous.role == message.role) {
            merged[merged.lastIndex] = previous.copy(rawContent = previous.rawContent + "\n" + message.rawContent)
        } else {
            merged += message
        }
    }
    return merged
}

sealed interface StreamEvent {
    data class TextDelta(
        val text: String,
    ) : StreamEvent

    data class Failure(
        val error: ProviderError,
    ) : StreamEvent

    data class OpenAiPhases(
        val phases: List<OpenAiPhase>,
    ) : StreamEvent

    data object Completed : StreamEvent

    /**
     * The provider is WORKING and has nothing to render yet: reasoning/thinking deltas, thought parts
     * and other internal frames the adapters deliberately do not display.
     *
     * The stream idle deadline advances only on a frame that decodes to an EVENT, so a keepalive
     * cannot hold the socket (see [ProviderHttp]); that rule is right, but it made a reasoning model
     * look dead. A turn that thinks for longer than the deadline — testable with an injectable bound —
     * decoded every frame to an empty list and was killed as "Provider timed out" with nothing on
     * screen. Liveness is the adapter's judgement, not the transport's, so it travels as an event.
     */
    data object Working : StreamEvent

    /**
     * Terminal: the stream ended because the model hit its OUTPUT CAP, not because it finished.
     *
     * Every adapter used to report these as [Completed], so a cut answer was indistinguishable from a
     * complete one: it was stored as SUCCESS with no status line, and the reader believed it was whole.
     * AGENTS.md forbids shortening an answer, so the one shortening the app cannot prevent — a protocol
     * output limit — must at least be visible. Distinct from [Failure] because the text is valid and the
     * turn succeeded; only its ending is cut.
     */
    data object Truncated : StreamEvent
}

sealed interface ModelDiscoveryResult {
    data class Models(
        val ids: List<String>,
    ) : ModelDiscoveryResult

    data class Unavailable(
        val error: ProviderError,
    ) : ModelDiscoveryResult
}

interface LlmProvider {
    suspend fun validate(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ProviderError?

    suspend fun listModels(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ModelDiscoveryResult

    /**
     * Available reasoning effort levels for [ProviderProfile.selectedModelId]. Discovery must be
     * model-specific and evidence-based: never guess from a model-name prefix.
     */
    suspend fun reasoningEfforts(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ReasoningEffortSupport

    fun streamChat(
        request: ChatRequest,
        profile: ProviderProfile,
        secret: SecretValue,
    ): Flow<StreamEvent>
}

/**
 * The one implementation of validate(): a real generation proves the key AND the selected model,
 * which listing alone cannot. It is protocol-neutral — only the terminal event an adapter emits
 * decides success — so the four byte-identical copies in the adapters were four places to drift.
 */
suspend fun LlmProvider.validateWithProbe(
    profile: ProviderProfile,
    secret: SecretValue,
): ProviderError? {
    var error: ProviderError? = ProviderError.PROTOCOL
    streamChat(ChatRequest(listOf(ChatMessage(ChatRole.USER, "Reply OK."))), profile, secret).collect {
        when (it) {
            StreamEvent.Completed -> error = null

            // "Reply OK." cannot reach a length cap unless the cap is absurd, but a probe that
            // answered and was merely cut DID prove credentials and reachability. Leaving this in
            // `else` reported "Stream interrupted or unsupported" for a working provider.
            StreamEvent.Truncated -> error = null

            is StreamEvent.Failure -> error = it.error

            else -> Unit
        }
    }
    return error
}
