package com.nirowear.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Native stateless Responses. Canonical portable text stays independent of OpenAI Items. */
class OpenAiProvider(
    client: OkHttpClient = providerHttpClient(),
    private val allowLocalHttp: Boolean = false,
) : LlmProvider {
    private val http = ProviderHttp(client, allowLargeTerminalFrame = true)

    override suspend fun validate(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ProviderError? = validateWithProbe(profile, secret)

    override suspend fun listModels(
        profile: ProviderProfile,
        secret: SecretValue,
    ): ModelDiscoveryResult =
        try {
            val body =
                http.fetch(
                    authenticated(profile.baseUrl, secret, "models").build(),
                    maxBytes = 8L * 1024L * 1024L,
                    decodeError = { _, errBody -> openAiHttpError(errBody) },
                )
            // Official /models has no pagination or text capability fields. Do not infer from names.
            // One malformed entry must not discard an otherwise valid list.
            val ids =
                Json
                    .parseToJsonElement(body)
                    .jsonObject["data"]
                    ?.jsonArray
                    .orEmpty()
                    .mapNotNull { (it as? JsonObject)?.get("id").stringOrNull() }
                    .filter { it.isNotBlank() && it.length <= 256 }
                    .distinct()
                    .sorted()
            // ponytail: 10k discovered IDs; raise after watch picker/heap acceptance.
            require(ids.size <= 10_000)
            if (ids.isEmpty()) {
                ModelDiscoveryResult.Unavailable(
                    ProviderError.PROTOCOL,
                )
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
    ): ReasoningEffortSupport =
        ReasoningEffortCatalog
            .openAi(profile.selectedModelId)
            ?.let { ReasoningEffortSupport.Supported(it.canonicalEfforts()) }
            ?: ReasoningEffortSupport.Unsupported

    override fun streamChat(
        request: ChatRequest,
        profile: ProviderProfile,
        secret: SecretValue,
    ): Flow<StreamEvent> {
        require(profile.selectedModelId.isNotBlank()) { "Model required" }
        val normalizedBase = Endpoints.normalize(profile.baseUrl, allowLocalHttp)
        val payload =
            buildJsonObject {
                put("model", profile.selectedModelId)
                put("stream", true)
                put("store", false)
                request.reasoningEffort?.let { effort ->
                    put(
                        "reasoning",
                        buildJsonObject {
                            put("effort", effort.wire)
                        },
                    )
                }
                if (request.systemInstruction.isNotBlank()) put("instructions", request.systemInstruction)
                put(
                    "input",
                    buildJsonArray {
                        request.messages.forEachIndexed { index, message ->
                            val local =
                                request.openAiContinuation
                                    ?.takeIf {
                                        it.profileId == profile.id && it.modelId == profile.selectedModelId &&
                                            it.baseUrl == normalizedBase
                                    }?.phases
                                    ?.get(index)
                            if (local != null && message.role == ChatRole.ASSISTANT) {
                                require(
                                    local.isNotEmpty() &&
                                        local.all { part ->
                                            part.length >= 0 &&
                                                (
                                                    part.phase == null ||
                                                        part.phase == "commentary" ||
                                                        part.phase == "final_answer"
                                                )
                                        },
                                )
                                require(local.sumOf { it.length.toLong() } == message.rawContent.length.toLong())
                                var offset = 0
                                local.forEach { part ->
                                    add(
                                        buildJsonObject {
                                            val end = offset + part.length
                                            require(
                                                end == 0 || end == message.rawContent.length ||
                                                    !(
                                                        message.rawContent[end - 1].isHighSurrogate() &&
                                                            message.rawContent[end].isLowSurrogate()
                                                    ),
                                            )
                                            put("role", "assistant")
                                            put("content", message.rawContent.substring(offset, end))
                                            part.phase?.let { put("phase", it) }
                                            offset = end
                                        },
                                    )
                                }
                            } else {
                                add(
                                    buildJsonObject {
                                        put("role", message.role.name.lowercase())
                                        put("content", message.rawContent)
                                    },
                                )
                            }
                        }
                    },
                )
            }
        val wire =
            authenticated(normalizedBase, secret, "responses")
                .header("Accept", "text/event-stream")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        // Each collection gets its own stateful decoder, including validation/retry collectors.
        return flow {
            emitAll(
                http.stream(wire, OpenAiStreamDecoder()::accept, decodeError = {
                    _,
                    body,
                    ->
                    openAiHttpError(body)
                }),
            )
        }
    }

    private fun authenticated(
        baseUrl: String,
        secret: SecretValue,
        path: String,
        allowLanHttp: Boolean = false,
    ): Request.Builder =
        Request
            .Builder()
            .url(Endpoints.compatible(baseUrl, path, allowLocalHttp, allowLanHttp))
            .header("Authorization", "Bearer ${secret.forRequest()}")
            .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp, allowLanHttp))
}

/** Only response.completed with matching final text proves success; no DONE/EOF shortcut. */
internal class OpenAiStreamDecoder {
    private val text = StringBuilder()
    private var responseId: String? = null

    fun accept(payload: String): List<StreamEvent> =
        try {
            val root = Json.parseToJsonElement(payload).jsonObject
            val eventType = root.getValue("type").jsonPrimitive.content
            when (eventType) {
                // Official event list includes response.queued; it precedes created and carries no text.
                "response.created", "response.in_progress", "response.queued" -> {
                    val id =
                        root
                            .getValue("response")
                            .jsonObject
                            .getValue("id")
                            .jsonPrimitive.content
                    require(responseId == null || responseId == id)
                    responseId = id
                    emptyList()
                }

                "response.output_text.delta", "response.refusal.delta" -> {
                    val delta = root.getValue("delta").jsonPrimitive
                    require(delta.isString)
                    if (delta.content.length > MAX_RESPONSE_CHARS - text.length) {
                        listOf(StreamEvent.Failure(ProviderError.RESPONSE_TOO_LARGE))
                    } else {
                        text.append(delta.content)
                        listOf(StreamEvent.TextDelta(delta.content))
                    }
                }

                "response.completed" -> {
                    val phases = mutableListOf<OpenAiPhase>()
                    val response = root.getValue("response").jsonObject
                    require(response.getValue("status").jsonPrimitive.content == "completed")
                    require(responseId == null || response.getValue("id").jsonPrimitive.content == responseId)
                    require(response["error"] == null || response["error"] == JsonNull)
                    val finalText =
                        buildString {
                            response.getValue("output").jsonArray.forEach { element ->
                                val item = element.jsonObject
                                when (item.getValue("type").jsonPrimitive.content) {
                                    "message" -> {
                                        val phase = phase(item)
                                        var length = 0
                                        require(item.getValue("role").jsonPrimitive.content == "assistant")
                                        require(item.getValue("status").jsonPrimitive.content == "completed")
                                        item.getValue("content").jsonArray.forEach { content ->
                                            val part = content.jsonObject
                                            // Only output_text and refusal carry canonical text. Part
                                            // types this build does not render (reasoning_text, ...)
                                            // contribute nothing rather than failing the answer: the
                                            // equality check below still catches text it missed.
                                            val visible =
                                                when (part.getValue("type").jsonPrimitive.content) {
                                                    "output_text" -> part["text"].stringOrNull().orEmpty()
                                                    "refusal" -> part["refusal"].stringOrNull().orEmpty()
                                                    else -> ""
                                                }
                                            length += visible.length
                                            append(visible)
                                        }
                                        phases.add(OpenAiPhase(length, phase))
                                    }

                                    // ResponseOutputItem is a large union (web_search_call,
                                    // file_search_call, function_call, compaction, ...). Items other
                                    // than a message carry no portable text, so they are skipped. The
                                    // old `error("Unsupported item")` discarded a fully streamed answer.
                                    else -> {
                                        Unit
                                    }
                                }
                            }
                        }
                    require(finalText.isNotEmpty() && finalText == text.toString())
                    if (phases.any { it.phase != null }) {
                        listOf(StreamEvent.OpenAiPhases(phases), StreamEvent.Completed)
                    } else {
                        listOf(StreamEvent.Completed)
                    }
                }

                "response.failed" -> {
                    listOf(StreamEvent.Failure(openAiError(root.getValue("response").jsonObject["error"])))
                }

                "error" -> {
                    listOf(StreamEvent.Failure(openAiError((root["error"] as? JsonObject) ?: root)))
                }

                "response.incomplete" -> {
                    // The API documents WHY it stopped in `response.incomplete_details.reason`:
                    // max_output_tokens | max_messages | content_filter | steered. Treating all four as
                    // "cut at the output limit" reported a CONTENT-FILTERED answer as a length cap, and a
                    // zero-text incomplete produced an empty SUCCESS row with a note under it.
                    val reason =
                        ((root["response"] as? JsonObject)?.get("incomplete_details") as? JsonObject)
                            ?.get("reason")
                            ?.stringOrNull()
                    when (reason) {
                        // The provider stopped for policy, not for length: same meaning as a
                        // content-filtered finish in the compatible adapter.
                        "content_filter" -> {
                            listOf(StreamEvent.Failure(ProviderError.PROMPT_BLOCKED))
                        }

                        // Reaches here only over WebSocket in the reference SDK; SSE cannot steer, and
                        // nothing was cut, so the answer stands as complete.
                        "steered" -> {
                            if (text.isNotEmpty()) {
                                listOf(StreamEvent.Completed)
                            } else {
                                listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
                            }
                        }

                        // max_output_tokens / max_messages / anything newer: the answer was cut.
                        else -> {
                            if (text.isNotEmpty()) {
                                listOf(StreamEvent.Truncated)
                            } else {
                                listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
                            }
                        }
                    }
                }

                "response.output_item.added", "response.output_item.done" -> {
                    // Informational for every item type; only a message carries the phase metadata
                    // this client stores. Requiring an exact type set aborted legal streams.
                    val item = root.getValue("item").jsonObject
                    if (item["type"].stringOrNull() == "message") phase(item)
                    emptyList()
                }

                "response.content_part.added", "response.content_part.done" -> {
                    // output_text, refusal and reasoning_text are all legal; only the first two are
                    // rendered, and none of them may fail the stream.
                    emptyList()
                }

                "response.output_text.done", "response.refusal.done", "response.output_text.annotation.added",
                "response.reasoning_summary_part.added", "response.reasoning_summary_part.done",
                "response.reasoning_summary_text.delta", "response.reasoning_summary_text.done",
                "response.reasoning_text.delta", "response.reasoning_text.done",
                -> {
                    // Nothing to render, but a reasoning model can stream these for minutes before
                    // the first visible token. Returning an empty list made that look like a dead
                    // socket, so the idle deadline killed the turn. Working keeps the bound honest.
                    listOf(StreamEvent.Working)
                }

                // Unknown events *inside the response namespace* are informational and must not abort
                // an otherwise valid stream (B3-01 was this exact class). Ignoring them is safe because
                // response.completed restates the full text and line below requires it to equal the
                // accumulated deltas, and a missing terminal still fails at EOF. Anything outside the
                // response namespace stays fatal.
                else -> {
                    if (eventType.startsWith("response.")) {
                        emptyList()
                    } else {
                        listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
                    }
                }
            }
        } catch (_: Exception) {
            listOf(StreamEvent.Failure(ProviderError.PROTOCOL))
        }

    private fun phase(item: JsonObject): String? {
        val value = item["phase"] ?: return null
        if (value == JsonNull) return null
        require(value is JsonPrimitive && value.isString)
        return value.content.takeIf { it == "commentary" || it == "final_answer" }
    }
}

internal fun openAiError(element: JsonElement?): ProviderError {
    val errorObject = element as? JsonObject ?: return ProviderError.HTTP
    val codeElement = errorObject["code"]
    codeElement.stringOrNull()?.let { code ->
        val mapped = openAiErrorToken(code)
        if (mapped != ProviderError.HTTP) return mapped
    }
    val numericCode = (codeElement as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
    if (numericCode != null && numericCode in 401..599) {
        val mapped = httpError(numericCode)
        if (mapped != ProviderError.HTTP) return mapped
    }
    errorObject["type"].stringOrNull()?.let { type ->
        val mapped = openAiErrorToken(type)
        if (mapped != ProviderError.HTTP) return mapped
    }
    return ProviderError.HTTP
}

private fun openAiErrorToken(token: String): ProviderError =
    when (token) {
        "invalid_api_key",
        "authentication_error",
        -> ProviderError.INVALID_CREDENTIAL

        "permission_denied",
        "permission_error",
        -> ProviderError.PERMISSION_DENIED

        "model_not_found",
        "not_found_error",
        -> ProviderError.MODEL_UNAVAILABLE

        "rate_limit_exceeded",
        "rate_limit_error",
        "insufficient_quota",
        "credit_balance_exhausted",
        -> ProviderError.RATE_LIMITED

        "server_error",
        "server_is_overloaded",
        "api_error",
        "overloaded_error",
        -> ProviderError.SERVER

        "timeout",
        "timeout_error",
        -> ProviderError.TIMEOUT

        else -> ProviderError.HTTP
    }

/**
 * The reason OpenAI (or an OpenAI-shaped gateway) gives in a non-2xx body.
 *
 * The status alone cannot separate a bad key from an exhausted quota from a model that was retired —
 * all three arrive as 4xx with `{"error":{"code":…}}`. Only a code this build recognises is returned;
 * null lets the status mapping stand. The compatible adapter shares this because the wire shape is the
 * same one it already parses for `[DONE]` and `error` frames.
 */
internal fun openAiHttpError(body: String): ProviderError? {
    val error = runCatching { Json.parseToJsonElement(body).jsonObject["error"] }.getOrNull() ?: return null
    return openAiError(error).takeIf { it != ProviderError.HTTP }
}
