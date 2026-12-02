package com.nirowear.provider

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class ProviderHardeningTest {
    @Test
    fun rfc1918AndCleartextGuardFailClosedUnlessExplicitlyPermitted() {
        for (ip in listOf("10.0.0.1", "10.255.255.254", "172.16.0.1", "172.31.255.254", "192.168.0.1", "192.168.1.50")) {
            assertTrue("$ip must be RFC1918", Endpoints.isRfc1918Ipv4(ip))
            assertTrue(
                "$ip http:// should normalize when allowLanHttp = true",
                Endpoints.normalize("http://$ip:11434/v1", allowLanHttp = true).startsWith("http://$ip"),
            )
            try {
                Endpoints.normalize("http://$ip:11434/v1", allowLanHttp = false)
                fail("$ip http:// must be rejected when allowLanHttp = false")
            } catch (_: IllegalArgumentException) {
            }
        }

        for (nonPrivate in listOf("172.15.255.255", "172.32.0.1", "100.64.0.1", "169.254.1.1", "8.8.8.8", "ollama.local", "localhost")) {
            assertFalse("$nonPrivate must not qualify as RFC1918", Endpoints.isRfc1918Ipv4(nonPrivate))
            if (nonPrivate != "localhost") {
                assertFalse(
                    "$nonPrivate must be refused even with allowLanHttp = true",
                    Endpoints.isPermittedCleartextHost(nonPrivate, allowLocalHttp = false, allowLanHttp = true),
                )
            }
        }

        // Fail-closed OkHttp interceptor: HTTP requests without matching CleartextAllowance tag must throw IOException.
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"data":[]}"""))
            val client = providerHttpClient()
            val blocked = Request.Builder().url(server.url("/v1/models")).build()
            try {
                client.newCall(blocked).execute().close()
                fail("untagged cleartext HTTP request must be blocked by interceptor")
            } catch (_: IOException) {
            }

            val mismatchedTag =
                Request
                    .Builder()
                    .url(server.url("/v1/models"))
                    .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp = false, allowLanHttp = true))
                    .build()
            try {
                client.newCall(mismatchedTag).execute().close()
                fail("127.0.0.1 must not match allowLanHttp without allowLocalHttp")
            } catch (_: IOException) {
            }

            val allowedTag =
                Request
                    .Builder()
                    .url(server.url("/v1/models"))
                    .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp = true))
                    .build()
            client.newCall(allowedTag).execute().use { resp ->
                assertEquals(200, resp.code)
            }
        }
    }

    @Test
    fun readSseLineStripsLeadingBomAndHandlesCrAndCrlfDelimiters() {
        val raw = "\uFEFFdata: first\rdata: second\r\ndata: third\n\n"
        val buf = Buffer().writeUtf8(raw)
        assertEquals("data: first", readSseLine(buf, maxBytes = 1024L, stripBom = true))
        assertEquals("data: second", readSseLine(buf, maxBytes = 1024L, stripBom = false))
        assertEquals("data: third", readSseLine(buf, maxBytes = 1024L, stripBom = false))
        assertEquals("", readSseLine(buf, maxBytes = 1024L, stripBom = false))
        assertEquals(null, readSseLine(buf, maxBytes = 1024L, stripBom = false))
    }

    @Test
    fun anthropicDropsEmptyTextDeltaAndWorkingTimeoutsAreBounded() =
        runBlocking {
            val decoder = AnthropicStreamDecoder()
            assertEquals(
                emptyList<StreamEvent>(),
                decoder.accept("""{"type":"message_start","message":{"role":"assistant","content":[]}}"""),
            )
            assertEquals(
                emptyList<StreamEvent>(),
                decoder.accept("""{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}"""),
            )
            val emptyDelta =
                buildJsonObject {
                    put("type", "content_block_delta")
                    put("index", 0)
                    put(
                        "delta",
                        JsonObject(mapOf("type" to JsonPrimitive("text_delta"), "text" to JsonPrimitive(""))),
                    )
                }.toString()
            assertEquals(emptyList<StreamEvent>(), decoder.accept(emptyDelta))

            MockWebServer().use { server ->
                val sseWorking =
                    buildString {
                        repeat(10) { append("data: ping\n\n") }
                    }
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sseWorking))
                var clockNs = 0L
                val http =
                    ProviderHttp(
                        client = providerHttpClient(),
                        streamIdleTimeoutMs = 100L,
                        nanoClock = {
                            clockNs += 60_000_000L
                            clockNs
                        },
                        maxThinkingMs = 150L,
                        maxStreamDurationMs = 10_000L,
                    )
                val req =
                    Request
                        .Builder()
                        .url(server.url("/v1/messages"))
                        .tag(CleartextAllowance::class.java, CleartextAllowance(allowLocalHttp = true))
                        .build()
                val events = http.stream(req, { listOf(StreamEvent.Working) }).toList()
                assertEquals(StreamEvent.Failure(ProviderError.TIMEOUT), events.last())

                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sseWorking))
                clockNs = 0L
                val cappedHttp =
                    ProviderHttp(
                        client = providerHttpClient(),
                        streamIdleTimeoutMs = 10_000L,
                        nanoClock = {
                            clockNs += 100_000_000L
                            clockNs
                        },
                        maxThinkingMs = 10_000L,
                        maxStreamDurationMs = 250L,
                    )
                val cappedEvents = cappedHttp.stream(req, { listOf(StreamEvent.TextDelta("x")) }).toList()
                assertEquals(StreamEvent.Failure(ProviderError.TIMEOUT), cappedEvents.last())
            }
        }

    @Test
    fun oversizeNormalSseFrameIsRejectedAt256KiBBudget() =
        runBlocking {
            MockWebServer().use { server ->
                val oversize = "a".repeat(260 * 1024)
                val body = "data: {\"choices\":[{\"delta\":{\"content\":\"$oversize\"}}]}\n\n"
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(body))
                val provider = OpenAiCompatibleProvider(allowLocalHttp = true)
                val profile =
                    ProviderProfile(
                        id = "compat",
                        type = ProviderType.OPENAI_COMPATIBLE,
                        displayName = "Compat",
                        baseUrl = server.url("/v1").toString(),
                        selectedModelId = "test",
                        credentialRef = "ref",
                    )
                val events =
                    provider
                        .streamChat(
                            ChatRequest(listOf(ChatMessage(ChatRole.USER, "hi"))),
                            profile,
                            SecretValue("synthetic-secret"),
                        ).toList()
                assertEquals(StreamEvent.Failure(ProviderError.RESPONSE_TOO_LARGE), events.last())
            }
        }

    @Test
    fun compatibleDecoderAcceptsPartArraysAndLenientFinishReasonsWhileEmptyArraysStillFail() =
        runBlocking {
            val decoder = CompatibleStreamDecoder()
            assertEquals(
                listOf(StreamEvent.TextDelta("Hello world")),
                decoder.accept(
                    """{"choices":[{"delta":{"content":[{"type":"text","text":"Hello "},{"type":"text","text":"world"}]}}]}""",
                ),
            )
            assertEquals(
                listOf(StreamEvent.Completed),
                decoder.accept("""{"choices":[{"delta":{},"finish_reason":"eos"}]}"""),
            )
            val truncatedDecoder = CompatibleStreamDecoder()
            assertEquals(
                listOf(StreamEvent.TextDelta("cut"), StreamEvent.Truncated),
                truncatedDecoder.accept("""{"choices":[{"delta":{"content":"cut"},"finish_reason":"max_tokens_reached"}]}"""),
            )
            assertEquals(
                listOf(StreamEvent.Failure(ProviderError.PROTOCOL)),
                CompatibleStreamDecoder().accept("""{"choices":[{"delta":{"content":[]},"finish_reason":"stop"}]}"""),
            )

            // Anthropic enforces strict boolean|absent `has_more` and native adapters refuse LAN http://.
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setBody("""{"data":[{"id":"claude-sonnet-4"}],"has_more":false}"""))
                val provider = AnthropicProvider(allowLocalHttp = true)
                val profile =
                    ProviderProfile(
                        id = "anth",
                        type = ProviderType.ANTHROPIC,
                        displayName = "Anth",
                        baseUrl = server.url("/v1").toString(),
                        selectedModelId = "claude-sonnet-4",
                        credentialRef = "ref",
                        allowLanHttp = true,
                    )
                val res = provider.listModels(profile, SecretValue("sk-ant-test"))
                assertEquals(ModelDiscoveryResult.Models(listOf("claude-sonnet-4")), res)

                // Defense in depth: native adapters refuse non-local http:// even if profile.allowLanHttp is true.
                val lanNative = profile.copy(baseUrl = "http://192.168.1.50:8080/v1", allowLanHttp = true)
                assertEquals(
                    ModelDiscoveryResult.Unavailable(ProviderError.PROTOCOL),
                    provider.listModels(lanNative, SecretValue("sk-ant-test")),
                )
            }

            // Reordered JSON keys or SSE `event: response.completed` still allow large terminal frame.
            MockWebServer().use { server ->
                val text = "z".repeat(280_000)
                val body =
                    buildString {
                        text.chunked(60_000).forEach { chunk ->
                            append("data: {\"type\":\"response.output_text.delta\",\"delta\":\"$chunk\"}\n\n")
                        }
                        append("event: response.completed\n")
                        append(
                            "data: {\"response\":{\"id\":\"r1\",\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"status\":\"completed\",\"content\":[{\"type\":\"output_text\",\"text\":\"$text\"}]}]},\"type\":\"response.completed\"}\n\n",
                        )
                    }
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(body))
                val openAi = OpenAiProvider(allowLocalHttp = true)
                val profile =
                    ProviderProfile("oa", ProviderType.OPENAI, "OpenAI", server.url("/v1").toString(), "gpt-4o", "ref")
                val events =
                    openAi
                        .streamChat(
                            ChatRequest(listOf(ChatMessage(ChatRole.USER, "hi"))),
                            profile,
                            SecretValue("sk-proj-test"),
                        ).toList()
                assertEquals(StreamEvent.Completed, events.last())
            }

            // Blank finish_reason ("") does not abort/truncate, and reasoning content parts emit Working (#133).
            val blankFinishDecoder = CompatibleStreamDecoder()
            assertEquals(
                emptyList<StreamEvent>(),
                blankFinishDecoder.accept("""{"choices":[{"delta":{"role":"assistant","content":""},"finish_reason":""}]}"""),
            )
            assertEquals(
                listOf(StreamEvent.Working),
                blankFinishDecoder.accept(
                    """{"choices":[{"delta":{"content":[{"type":"reasoning","text":"thinking"}]},"finish_reason":""}]}""",
                ),
            )
            assertEquals(
                listOf(StreamEvent.TextDelta("Final answer")),
                blankFinishDecoder.accept("""{"choices":[{"delta":{"content":"Final answer"},"finish_reason":""}]}"""),
            )
            assertEquals(
                listOf(StreamEvent.Completed),
                blankFinishDecoder.accept("""{"choices":[{"delta":{},"finish_reason":"stop"}]}"""),
            )
        }
}
