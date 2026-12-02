package com.nirowear.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Pinned per the reference implementation; the API version header is exact, never "latest". */
private const val ANTHROPIC_VERSION = "2026-10-21"

/**
 * Deadline for the per-turn model metadata GET, which sits before the messages POST.
 *
 * Short enough that a hanging metadata endpoint cannot delay the first token for long, long enough that
 * a COLD connection succeeds: Call.timeout() covers DNS + TCP + TLS + write + read, and on a watch with
 * the radio asleep (or proxied over Bluetooth) that handshake alone can take several seconds. A 4 s
 * deadline aborted those, silently falling back to 8192 — the very outcome the metadata fetch exists to
 * avoid. Still far below the 90 s stream read timeout.
 *
 * ponytail: when the fetch fails we still send 8192, which a model with a smaller output cap answers
 * with a 400. Fix by retrying once with a conservative cap when the POST 400s on an assumed value —
 * not by guessing a limit from the model name.
 */
private const val METADATA_TIMEOUT_MS = 15_000L
private const val MAX_METADATA_CACHE_ENTRIES = 64

/**
 * Documented StopReason values. All of them end the message; only the presence of `message_stop`
 * proves the stream completed, so none of these may be treated as a failure.
 */
private val KNOWN_STOP_REASONS =
    setOf(
        "end_turn",
        "max_tokens",
        "stop_sequence",
        "tool_use",
        "pause_turn",
        "refusal",
        "model_context_window_exceeded",
    )

/**
 * Stop reasons that END the answer EARLY, whatever caused them.
 *
 * `max_tokens` and `model_context_window_exceeded` are length caps. `pause_turn` means the server
 * paused a long turn and expects the client to resend to continue — this client never resends, so the
 * answer is genuinely unfinished. `tool_use` means the model stopped to call a tool that this product
 * neither renders nor executes. All four were counted as Completed, so a cut answer was stored
 * SUCCESS with no status line: the exact undisclosed-cut class [StreamEvent.Truncated] exists to
 * remove, and Gemini's CONTINUATION was already reported this way.
 */
private val CUT_STOP_REASONS =
    setOf(
        "max_tokens",
        "model_context_window_exceeded",
        "pause_turn",
        "tool_use",
    )

class AnthropicProvider(
    client: OkHttpClient = providerHttpClient(),
    private val allowLocalHttp: Boolean = false,
) : LlmProvider {
    private val http = ProviderHttp(client)

    /**
     * Model metadata answers, per endpoint and model, for the process lifetime.
     *
     * Both a cache hit and a miss ended in the same `max_tokens` before this: the GET ran on EVERY
     * turn, so a watch paid a radio wakeup per send and a hanging metadata host delayed the first token
     * by the whole deadline. Only a positive answer is stored, so a transport failure is retried on the
     * next turn instead of pinning the fallback.
     */
    private val maxTokensByModel = java.util.concurrent.ConcurrentHashMap<String, Int>()

    override suspend fun validate(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ProviderError? = validateWithProbe(profile, secret)

    override suspend fun listModels(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ModelDiscoveryResult =
        try {
            val ids = mutableSetOf<String>()
            val cursors = mutableSetOf<String>()
            var cursor: String? = null
            do {
                val url =
                    Endpoints
                        .compatible(profile.baseUrl, "models", allowLocalHttp)
                        .newBuilder()
                        .addQueryParameter("limit", "1000")
                        .apply { cursor?.let { addQueryParameter("after_id", it) } }
                        .build()
                val payloadText =
                    http.fetch(
                        authenticated(url, secret).build(),
                        maxBytes = 8L * 1024L * 1024L,
                        decodeError = { _, body -> anthropicHttpError(body) },
                    )
                val root = Json.parseToJsonElement(payloadText).jsonObject
                // One malformed entry must not discard an otherwise valid list.
                root["data"]?.jsonArray.orEmpty().forEach { element ->
                    val id = (element as? JsonObject)?.get("id").stringOrNull()
                    if (id != null && id.isNotBlank() && id.length <= 256) ids += id
                    // ponytail: 10k discovered IDs; raise after watch picker/heap acceptance.
                    require(ids.size <= 10_000)
                }
                val hasMore = root["has_more"]
                require(
                    hasMore == null || (hasMore is JsonPrimitive && !hasMore.isString && hasMore.booleanOrNull != null),
                )
                cursor =
                    if (hasMore?.jsonPrimitive?.booleanOrNull ==
                        true
                    ) {
                        requireNotNull(root["last_id"].stringOrNull())
                    } else {
                        null
                    }
                // ponytail: 4096 cursor chars; raise only for documented larger provider tokens.
                require(
                    cursor == null ||
                        (cursor.isNotBlank() && cursor.length <= 4096 && cursors.size < 100 && cursors.add(cursor)),
                )
            } while (cursor != null)
            if (ids.isEmpty()) {
                ModelDiscoveryResult.Unavailable(ProviderError.PROTOCOL)
            } else {
                ModelDiscoveryResult.Models(ids.sorted())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SafeProviderException) {
            ModelDiscoveryResult.Unavailable(error.error)
        } catch (_: Exception) {
            ModelDiscoveryResult.Unavailable(ProviderError.PROTOCOL)
        }

    override fun streamChat(
        request: ChatRequest,
        profile: ProviderProfile,
        secret: SecretValue,
    ): Flow<StreamEvent> =
        flow {
            require(profile.selectedModelId.isNotBlank()) { "Model required" }
            try {
                // Messages requires max_tokens. Model metadata is the only honest source; never guess a
                // limit from a model name. Discovery and generation are separate, so a metadata failure
                // falls back to the documented default instead of blocking the turn. A bad credential or
                // unreachable host still fails on the messages call itself.
                //
                // Cached per endpoint+model for the process: this GET sits on the critical path of EVERY
                // turn, so an uncached watch paid a radio wakeup per send before the first token.
                val normalizedBase = Endpoints.normalize(profile.baseUrl, allowLocalHttp)
                val metadataKey = "$normalizedBase|${profile.selectedModelId}"
                val cachedTokens = maxTokensByModel[metadataKey]
                val reportedMaxTokens =
                    if (cachedTokens != null) {
                        cachedTokens
                    } else {
                        var deterministic = false
                        val fetched =
                            try {
                                val modelUrl =
                                    Endpoints
                                        .compatible(normalizedBase, "models", allowLocalHttp)
                                        .newBuilder()
                                        .addPathSegment(profile.selectedModelId)
                                        .build()
                                val parsed =
                                    (
                                        Json
                                            .parseToJsonElement(
                                                http.fetch(
                                                    authenticated(modelUrl, secret).build(),
                                                    METADATA_TIMEOUT_MS,
                                                    decodeError = { _, body -> anthropicHttpError(body) },
                                                ),
                                            ).jsonObject["max_tokens"] as? JsonPrimitive
                                    )?.intOrNull
                                deterministic = true
                                parsed
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: SafeProviderException) {
                                if (error.error == ProviderError.MODEL_UNAVAILABLE) deterministic = true
                                null
                            } catch (_: Exception) {
                                null
                            }
                        if (fetched != null && fetched > 0) {
                            if (maxTokensByModel.size >= MAX_METADATA_CACHE_ENTRIES) maxTokensByModel.clear()
                            maxTokensByModel[metadataKey] = fetched
                            fetched
                        } else if (deterministic) {
                            if (maxTokensByModel.size >= MAX_METADATA_CACHE_ENTRIES) maxTokensByModel.clear()
                            maxTokensByModel[metadataKey] = -1
                            -1
                        } else {
                            null
                        }
                    }
                // Fallback output budget when model metadata is unavailable.
                //
                // 4096, not 8192: metadata is the only honest source, and a value ABOVE a model's own
                // cap is rejected with a 400, which fails the whole turn. 4096 is within the documented
                // maximum for every Messages model, so the worst case with unknown metadata is a
                // disclosed Truncated answer instead of no answer at all.
                // ponytail: raise only from provider limit metadata; a one-shot retry with a smaller cap
                // on a 400 would let this be optimistic again.
                val maxTokens = reportedMaxTokens?.takeIf { it > 0 } ?: 4_096
                val payload =
                    buildJsonObject {
                        put("model", profile.selectedModelId)
                        put("max_tokens", maxTokens)
                        put("stream", true)
                        if (request.systemInstruction.isNotBlank()) put("system", request.systemInstruction)
                        put(
                            "messages",
                            buildJsonArray {
                                // Messages requires alternating turns on Bedrock/Vertex; first-party merges them.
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
                val url = Endpoints.compatible(normalizedBase, "messages", allowLocalHttp)
                val wire =
                    authenticated(url, secret)
                        .header("Accept", "text/event-stream")
                        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                        .build()
                emitAll(
                    http.stream(
                        wire,
                        AnthropicStreamDecoder()::accept,
                        decodeError = { _, body -> anthropicHttpError(body) },
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SafeProviderException) {
                emit(StreamEvent.Failure(error.error))
            } catch (_: Exception) {
                emit(StreamEvent.Failure(ProviderError.PROTOCOL))
            }
        }

    private fun authenticated(
        url: HttpUrl,
        secret: SecretValue,
        allowLanHttp: Boolean = false,
    ) = Request
        .Builder()
        .url(url)
        // Both headers authenticate an API key. The API overview documents
        // "Authorization: Bearer <key>" as primary ("required unless x-api-key is set") and
        // "x-api-key" as a legacy fallback that is still supported; the get-started cURL example for
        // the API-key tab uses x-api-key, which is why this adapter sends it, while the official SDKs
        // send Bearer. Neither is wrong — do not "correct" one to the other without reading both.
        .header("x-api-key", secret.forRequest())
        .header("anthropic-version", ANTHROPIC_VERSION)
        .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp, allowLanHttp))
}

internal class AnthropicStreamDecoder {
    private var started = false
    private var block: Int? = null
    private var nextIndex = 0
    private var reason: String? = null
    private var hasText = false

    /** Indices of blocks we deliberately do not render (thinking, tool_use, ...). */
    private val skipped = mutableSetOf<Int>()

    fun accept(payload: String): List<StreamEvent> =
        try {
            val root = Json.parseToJsonElement(payload).jsonObject
            when (root.getValue("type").jsonPrimitive.content) {
                "ping" -> {
                    emptyList()
                }

                "message_start" -> {
                    require(!started)
                    val message = root.getValue("message").jsonObject
                    require(
                        message.getValue("role").jsonPrimitive.content == "assistant" &&
                            message.getValue("content").jsonArray.isEmpty(),
                    )
                    started = true
                    emptyList()
                }

                "content_block_start" -> {
                    require(started && block == null && reason == null)
                    val index = root.getValue("index").jsonPrimitive.int
                    require(index == nextIndex++)
                    val content = root.getValue("content_block").jsonObject
                    // A gateway with extended thinking or tools enabled sends thinking,
                    // redacted_thinking, tool_use or server_tool_use blocks. The old code required
                    // every block to be text, so the first such block aborted a perfectly good
                    // answer. Track the block index and skip non-text blocks instead: message_stop
                    // is still the only thing that proves success.
                    if (content.getValue("type").jsonPrimitive.content != "text") {
                        skipped.add(index)
                        // A thinking block that streams for minutes is the provider WORKING, not a
                        // dead socket: it must keep the idle deadline alive without being rendered.
                        listOf(StreamEvent.Working)
                    } else {
                        block = index
                        val text = requireNotNull(content["text"].stringOrNull())
                        if (text.isNotEmpty()) {
                            hasText = true
                            listOf(StreamEvent.TextDelta(text))
                        } else {
                            emptyList()
                        }
                    }
                }

                "content_block_delta" -> {
                    val index = root.getValue("index").jsonPrimitive.int
                    // Deltas for a skipped (non-text) block are expected; ignore them rather than
                    // failing the stream.
                    if (index in skipped) {
                        listOf(StreamEvent.Working)
                    } else {
                        require(started && block != null && index == block)
                        val delta = root.getValue("delta").jsonObject
                        val deltaType = delta.getValue("type").jsonPrimitive.content
                        if (deltaType != "text_delta") {
                            listOf(StreamEvent.Working)
                        } else {
                            val text = delta.getValue("text").jsonPrimitive
                            require(text.isString)
                            if (text.content.isNotEmpty()) {
                                hasText = true
                                listOf(StreamEvent.TextDelta(text.content))
                            } else {
                                emptyList()
                            }
                        }
                    }
                }

                "content_block_stop" -> {
                    val index = root.getValue("index").jsonPrimitive.int
                    if (index in skipped) {
                        skipped.remove(index)
                        emptyList()
                    } else {
                        require(block != null && index == block)
                        block = null
                        emptyList()
                    }
                }

                "message_delta" -> {
                    require(started && block == null)
                    root
                        .getValue("delta")
                        .jsonObject["stop_reason"]
                        .stringOrNull()
                        ?.let { reason = it }
                    // Every StopReason value is a documented terminal state, not a framing fault:
                    // end_turn, max_tokens, stop_sequence, tool_use, pause_turn, refusal,
                    // model_context_window_exceeded. Rejecting max_tokens (the common case once the
                    // answer reaches the model's cap) relabelled a complete answer as
                    // "Stream interrupted". Only a reason this build has never heard of is suspicious,
                    // and message_stop still has the final word.
                    emptyList()
                }

                "message_stop" -> {
                    // `hasText` is deliberately NOT required: a refusal, or a reply made only of
                    // thinking blocks, legitimately ends with no text. message_stop plus a stop_reason
                    // is the protocol's own completion proof.
                    //
                    // A MISSING stop_reason is not a framing fault either (the SDK types it
                    // `StopReason | null`): requiring it turned a fully delivered answer into
                    // "Stream interrupted" with the whole text underneath. But text IS required when
                    // the reason is absent — a stream that ends here having said nothing proves
                    // nothing, and saving it as SUCCESS left a permanently blank answer.
                    require(started && block == null && (reason == null || reason in KNOWN_STOP_REASONS))
                    if (reason == "refusal") {
                        listOf(
                            if (hasText) StreamEvent.Truncated else StreamEvent.Failure(ProviderError.PROMPT_BLOCKED),
                        )
                    } else if (reason == null && !hasText) {
                        listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
                    } else if (reason in CUT_STOP_REASONS) {
                        listOf(StreamEvent.Truncated)
                    } else {
                        listOf(StreamEvent.Completed)
                    }
                }

                "error" -> {
                    listOf(
                        StreamEvent.Failure(
                            anthropicError((root["error"] as? JsonObject)?.get("type").stringOrNull()),
                        ),
                    )
                }

                // Native API allows new informational event types; none can prove completion.
                else -> {
                    emptyList()
                }
            }
        } catch (_: Exception) {
            listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
        }
}

/** One mapping for the error type, whether it arrives in the stream or in a non-2xx body. */
private fun anthropicError(type: String?): ProviderError =
    when (type) {
        "authentication_error" -> ProviderError.INVALID_CREDENTIAL
        "permission_error" -> ProviderError.PERMISSION_DENIED
        "not_found_error" -> ProviderError.MODEL_UNAVAILABLE
        "rate_limit_error" -> ProviderError.RATE_LIMITED
        "api_error", "overloaded_error" -> ProviderError.SERVER
        else -> ProviderError.HTTP
    }

/**
 * The reason Anthropic gives in a non-2xx body, which the status alone cannot express.
 *
 * A 400 is `invalid_request_error` for a malformed request, a `max_tokens` above the model's cap (the
 * case the 4096 fallback invites) or an exhausted credit balance — three different user actions behind
 * one status. Only a type this build recognises is returned; null lets the status mapping stand.
 */
internal fun anthropicHttpError(body: String): ProviderError? {
    val type =
        runCatching {
            Json
                .parseToJsonElement(body)
                .jsonObject["error"]
                ?.jsonObject
                ?.get("type")
                .stringOrNull()
        }.getOrNull()
    return when (type) {
        "authentication_error",
        "permission_error",
        "not_found_error",
        "rate_limit_error",
        "api_error",
        "overloaded_error",
        -> anthropicError(type)

        else -> null
    }
}
