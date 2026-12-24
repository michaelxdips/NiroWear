package com.nirowear.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import okio.ByteString.Companion.encodeUtf8
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

internal data class HttpProbeResult(
    val code: Int,
    val body: String,
)

internal data class CleartextAllowance(
    val allowLocalHttp: Boolean = false,
    val allowLanHttp: Boolean = false,
)

internal fun providerHttpClient(): OkHttpClient =
    OkHttpClient
        .Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            if (!url.isHttps) {
                val allowance = request.tag(CleartextAllowance::class.java)
                if (allowance == null ||
                    !Endpoints.isPermittedCleartextHost(
                        url.host,
                        allowance.allowLocalHttp,
                        allowance.allowLanHttp,
                    )
                ) {
                    throw IOException("Cleartext HTTP blocked")
                }
            }
            chain.proceed(request)
        }.connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

/** HTTP/SSE framing only. Adapters own JSON, native lifecycle and completion. No logging/replay. */
internal class ProviderHttp(
    private val client: OkHttpClient,
    /**
     * How long the stream may make NO PROGRESS before it is treated as dead. Injectable so the bound
     * can be tested in milliseconds instead of two minutes.
     */
    private val streamIdleTimeoutMs: Long = 120_000L,
    /**
     * Monotonic nanosecond clock for progress deadlines so NTP steps or manual wall-clock shifts never
     * spuriously trip or extend the SSE idle timeout.
     */
    private val nanoClock: () -> Long = System::nanoTime,
    /**
     * Only OpenAI Responses repeats the full accumulated text inside its terminal `response.completed`
     * event. Every other frame and adapter stays bounded at [NORMAL_MAX_FRAME_BYTES] so a hostile
     * or buggy gateway cannot force a huge JSON tree allocation.
     */
    private val allowLargeTerminalFrame: Boolean = false,
    private val maxThinkingMs: Long = 300_000L,
    private val maxStreamDurationMs: Long = 900_000L,
) {
    private val normalMaxFrameBytes = 256L * 1024

    // Native completion repeats accepted text; JSON escaping can use six wire bytes per unit.
    private val largeMaxFrameBytes = 6L * MAX_RESPONSE_CHARS + 256 * 1024

    /**
     * Plain JSON GET.
     *
     * @param timeoutMs optional deadline for THIS call. Side requests that sit on the critical path of a
     *   send (Anthropic's per-turn model metadata) get their own deadline, and it is the SMALLER of this
     *   value and the client's configured read timeout: a caller that built a client with a tighter
     *   budget (a test, or a future low-latency configuration) keeps it, while production is bounded
     *   instead of inheriting the 90 s stream read timeout — a hanging metadata endpoint would otherwise
     *   delay the first token by a minute and a half with the UI already showing "generating".
     */
    suspend fun fetch(
        request: Request,
        timeoutMs: Long? = null,
        maxBytes: Long = 1024L * 1024L,
        decodeError: ((Int, String) -> ProviderError?)? = null,
    ): String =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            if (timeoutMs != null) {
                val clientRead = client.readTimeoutMillis.toLong()
                val effective = if (clientRead > 0) minOf(timeoutMs, clientRead) else timeoutMs
                call.timeout().timeout(effective, TimeUnit.MILLISECONDS)
            }
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        if (continuation.isActive) {
                            continuation.resumeWith(
                                Result.failure(SafeProviderException(networkError(e))),
                            )
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        val result =
                            runCatching {
                                response.use {
                                    if (!it.isSuccessful) {
                                        val mapped =
                                            decodeError?.let { hook ->
                                                runCatching {
                                                    hook(it.code, it.peekBody(8 * 1024).string())
                                                }.getOrNull()
                                            }
                                        throw SafeProviderException(mapped ?: httpError(it.code))
                                    }
                                    val source = it.body.source()
                                    if (source.request(
                                            maxBytes + 1L,
                                        )
                                    ) {
                                        throw SafeProviderException(ProviderError.PROTOCOL)
                                    }
                                    source.readUtf8()
                                }
                            }
                        if (continuation.isActive) continuation.resumeWith(result)
                    }
                },
            )
        }

    /**
     * Minimal non-streaming check used only by explicit capability discovery. A 2xx response is
     * closed immediately without reading the body so an unvalidated sentinel does not pull a whole
     * generation; error bodies are capped and returned for allow-list parsing only (never logged).
     */
    suspend fun probe(
        request: Request,
        timeoutMs: Long = 15_000L,
    ): HttpProbeResult =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        if (continuation.isActive) {
                            continuation.resumeWith(
                                Result.failure(SafeProviderException(networkError(e))),
                            )
                        }
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        val result =
                            runCatching {
                                response.use {
                                    if (it.isSuccessful) {
                                        HttpProbeResult(it.code, "")
                                    } else {
                                        HttpProbeResult(it.code, it.peekBody(8 * 1024).string())
                                    }
                                }
                            }
                        if (continuation.isActive) continuation.resumeWith(result)
                    }
                },
            )
        }

    @OptIn(DelicateCoroutinesApi::class)
    fun stream(
        request: Request,
        decode: (String) -> List<StreamEvent>,
        /**
         * Optional mapping for a non-2xx response, given the status and a bounded body. Some providers
         * report an authentication failure as HTTP 400 with the reason in the body (Gemini's
         * `API_KEY_INVALID`), and the status alone cannot tell that apart from a malformed request —
         * the old code threw on the status before the body was ever read, so a wrong key read as
         * "Provider rejected request. Check configuration."
         */
        decodeError: ((Int, String) -> ProviderError?)? = null,
    ): Flow<StreamEvent> =
        callbackFlow {
            val call = client.newCall(request)
            val reader = AtomicReference<Job?>(null)
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        if (!call.isCanceled()) trySend(StreamEvent.Failure(networkError(e)))
                        close()
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        if (!isActive) {
                            response.close()
                            return
                        }
                        // ATOMIC enters finally even if cancellation precedes dispatch.
                        reader.set(
                            launch(Dispatchers.IO, start = CoroutineStart.ATOMIC) {
                                try {
                                    response.use {
                                        if (!it.isSuccessful) {
                                            val mapped =
                                                decodeError?.let { hook ->
                                                    runCatching {
                                                        hook(it.code, it.peekBody(8 * 1024).string())
                                                    }.getOrNull()
                                                }
                                            send(StreamEvent.Failure(mapped ?: httpError(it.code)))
                                            return@launch
                                        }
                                        if (!it
                                                .header(
                                                    "Content-Type",
                                                ).orEmpty()
                                                .startsWith("text/event-stream", ignoreCase = true)
                                        ) {
                                            // A 200 that is not an event stream never reached the model.
                                            // An HTML body means a WEB PAGE answered — captive portal,
                                            // hotel Wi-Fi, or a base URL pointing at a site rather than
                                            // the endpoint. Reporting that as "stream interrupted or
                                            // unsupported" described a stream that never existed and
                                            // promised a partial answer that was never there.
                                            send(StreamEvent.Failure(portalOrProtocol(it)))
                                            return@launch
                                        }
                                        val source = it.body.source()
                                        val frame = StringBuilder()
                                        var visibleChars = 0
                                        val streamStartedAtNs = nanoClock()
                                        var lastFrameAtNs = streamStartedAtNs
                                        var thinkingStartedAtNs = 0L
                                        var isFirstLine = true
                                        var currentEvent = ""

                                        fun frameLimit(candidate: CharSequence): Long {
                                            if (!allowLargeTerminalFrame) return normalMaxFrameBytes
                                            val head = if (frame.isNotEmpty()) frame else candidate
                                            return if (isLargeTerminalFrame(currentEvent, head)) {
                                                largeMaxFrameBytes
                                            } else {
                                                normalMaxFrameBytes
                                            }
                                        }

                                        suspend fun dispatch(): Boolean {
                                            currentEvent = ""
                                            if (frame.isEmpty()) return false
                                            if (frame[frame.length - 1] == '\n') frame.setLength(frame.length - 1)
                                            val events = decode(frame.toString())
                                            frame.clear()
                                            val hasVisibleText =
                                                events.any { event ->
                                                    event is StreamEvent.TextDelta && event.text.isNotEmpty()
                                                }
                                            val hasWorking = events.any { event -> event == StreamEvent.Working }
                                            val hasTerminal =
                                                events.any { event ->
                                                    event is StreamEvent.Failure ||
                                                        event == StreamEvent.Completed ||
                                                        event == StreamEvent.Truncated
                                                }
                                            if (hasVisibleText || hasTerminal) {
                                                lastFrameAtNs = nanoClock()
                                                if (hasVisibleText) thinkingStartedAtNs = 0L
                                            } else if (hasWorking) {
                                                val now = nanoClock()
                                                if (thinkingStartedAtNs == 0L) thinkingStartedAtNs = now
                                                if ((now - thinkingStartedAtNs) / 1_000_000L <= maxThinkingMs) {
                                                    lastFrameAtNs = now
                                                }
                                            }
                                            for (event in events) {
                                                if (event is StreamEvent.TextDelta) {
                                                    if (event.text.length > MAX_RESPONSE_CHARS - visibleChars) {
                                                        send(StreamEvent.Failure(ProviderError.RESPONSE_TOO_LARGE))
                                                        return true
                                                    }
                                                    visibleChars += event.text.length
                                                }
                                                send(event)
                                            }
                                            // Terminal proof. EOF alone is NOT success, so the read loop stops only on an event
                                            // that proves the protocol ended. Truncated is such a proof: the
                                            // provider sent its output-cap reason, which ends the answer. It
                                            // was left out here, so a truncated stream kept looping to EOF and
                                            // then appended Failure(PROTOCOL) — a cut answer reported as a
                                            // broken stream, which is why the adapters could not disclose
                                            // truncation.
                                            return hasTerminal
                                        }
                                        // Idle deadline and total stream ceiling; see the progress clock above.
                                        while (isActive) {
                                            val readMax =
                                                if (allowLargeTerminalFrame &&
                                                    (frame.isEmpty() || frameLimit("") == largeMaxFrameBytes)
                                                ) {
                                                    (largeMaxFrameBytes - frame.length).coerceAtLeast(1L)
                                                } else {
                                                    (normalMaxFrameBytes - frame.length).coerceAtLeast(1L)
                                                }
                                            val line =
                                                readSseLine(source, readMax, stripBom = isFirstLine)
                                                    ?: break
                                            isFirstLine = false
                                            if (line.isEmpty()) {
                                                // The blank line terminator itself is not progress;
                                                // dispatch() decides, because only it knows whether the
                                                // frame carried anything.
                                                if (dispatch()) return@launch
                                            } else if (line.startsWith("event:")) {
                                                if (line.length > normalMaxFrameBytes) {
                                                    throw SafeProviderException(ProviderError.RESPONSE_TOO_LARGE)
                                                }
                                                val start = if (line.length > 6 && line[6] == ' ') 7 else 6
                                                currentEvent = line.substring(start).trim()
                                            } else if (line.startsWith("data:")) {
                                                val start = if (line.length > 5 && line[5] == ' ') 6 else 5
                                                val candidate = line.substring(start)
                                                val limit = frameLimit(candidate)
                                                if (frame.length.toLong() + candidate.length + 1L > limit) {
                                                    throw SafeProviderException(ProviderError.RESPONSE_TOO_LARGE)
                                                }
                                                frame.append(candidate).append('\n')
                                            } else if (line.length > normalMaxFrameBytes) {
                                                throw SafeProviderException(ProviderError.RESPONSE_TOO_LARGE)
                                            }
                                            val nowNs = nanoClock()
                                            if ((nowNs - lastFrameAtNs) / 1_000_000L > streamIdleTimeoutMs ||
                                                (nowNs - streamStartedAtNs) / 1_000_000L > maxStreamDurationMs
                                            ) {
                                                throw SafeProviderException(ProviderError.TIMEOUT)
                                            }
                                        }
                                        if (!dispatch()) send(StreamEvent.Failure(ProviderError.PROTOCOL))
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: OutOfMemoryError) {
                                    if (isActive && !call.isCanceled()) {
                                        send(StreamEvent.Failure(ProviderError.RESPONSE_TOO_LARGE))
                                    }
                                } catch (error: Exception) {
                                    if (isActive && !call.isCanceled()) {
                                        send(
                                            StreamEvent.Failure(
                                                if (error is SafeProviderException) {
                                                    error.error
                                                } else if (error is IOException) {
                                                    networkError(error)
                                                } else {
                                                    ProviderError.PROTOCOL
                                                },
                                            ),
                                        )
                                    }
                                } finally {
                                    response.close()
                                    close()
                                }
                            },
                        )
                    }
                },
            )
            awaitClose {
                call.cancel()
                reader.getAndSet(null)?.cancel()
            }
        }
}

private val SSE_LINE_DELIMS = "\r\n".encodeUtf8()

private val LARGE_TERMINAL_EVENT_TYPES =
    setOf(
        "response.completed",
        "response.incomplete",
        "response.output_text.done",
        "response.content_part.done",
        "response.output_item.done",
        "response.refusal.done",
        "response.reasoning_text.done",
        "response.reasoning_summary_text.done",
        "response.reasoning_summary_part.done",
    )

private fun isLargeTerminalFrame(
    currentEvent: String,
    head: CharSequence,
): Boolean =
    currentEvent in LARGE_TERMINAL_EVENT_TYPES ||
        LARGE_TERMINAL_EVENT_TYPES.any { eventType -> head.contains("\"$eventType\"") }

/**
 * Reads one SSE line ended by `\n`, `\r\n`, or bare `\r` (or EOF), enforcing [maxBytes] across the
 * underlying source buffer and stripping a leading UTF-8 BOM on the first line when [stripBom] is true.
 */
internal fun readSseLine(
    source: BufferedSource,
    maxBytes: Long,
    stripBom: Boolean = false,
): String? {
    val out = Buffer()
    while (true) {
        val avail = source.buffer.size
        if (avail > 0L) {
            val idx = source.buffer.indexOfElement(SSE_LINE_DELIMS)
            if (idx >= 0L) {
                if (out.size + idx > maxBytes) {
                    throw SafeProviderException(ProviderError.RESPONSE_TOO_LARGE)
                }
                source.readFully(out, idx)
                val sep = source.readByte()
                if (sep == '\r'.code.toByte() &&
                    !source.exhausted() &&
                    source.peek().readByte() == '\n'.code.toByte()
                ) {
                    source.readByte()
                }
                break
            }
            if (out.size + avail > maxBytes) {
                throw SafeProviderException(ProviderError.RESPONSE_TOO_LARGE)
            }
            source.readFully(out, avail)
        }
        if (source.exhausted()) {
            if (out.size == 0L) return null
            break
        }
    }
    val text = out.readUtf8()
    return if (stripBom && text.startsWith('\uFEFF')) text.substring(1) else text
}

private fun networkError(error: IOException) =
    if (error is SocketTimeoutException) ProviderError.TIMEOUT else ProviderError.NETWORK_UNAVAILABLE

/**
 * A 200 whose body is not an event stream. An HTML body means a WEB PAGE answered instead of the API
 * — captive portal, hotel Wi-Fi, or a base URL pointing at a site rather than the endpoint — so the
 * request never reached the model and the connection is the thing to check. Anything else stays a
 * protocol problem: the provider answered, it just did not speak SSE.
 */
internal fun portalOrProtocol(response: Response): ProviderError {
    val head =
        runCatching { response.peekBody(1024).string() }.getOrDefault("")
    return if (head.trimStart().startsWith("<")) ProviderError.NETWORK_UNAVAILABLE else ProviderError.PROTOCOL
}
