package com.nirowear.provider

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningEffortTest {
    private val secret = SecretValue("synthetic-key")

    private fun profile(
        type: ProviderType,
        base: String,
        model: String,
    ) = ProviderProfile("p", type, "Provider", base, model, "ref")

    @Test
    fun openAiCatalogIsExactModelSpecificAndUnknownModelsAreUnsupported() =
        runBlocking {
            val provider = OpenAiProvider()
            val reasoning =
                ProviderProfile("p", ProviderType.OPENAI, "OpenAI", "https://api.openai.com/v1", "gpt-5.6", "ref")
            assertEquals(
                ReasoningEffortSupport.Supported(
                    listOf(
                        ReasoningEffort.NONE,
                        ReasoningEffort.LOW,
                        ReasoningEffort.MEDIUM,
                        ReasoningEffort.HIGH,
                        ReasoningEffort.XHIGH,
                        ReasoningEffort.MAX,
                    ),
                ),
                provider.reasoningEfforts(reasoning, secret),
            )
            assertEquals(
                ReasoningEffortSupport.Supported(
                    listOf(ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
                ),
                provider.reasoningEfforts(reasoning.copy(selectedModelId = "gpt-5.4-pro"), secret),
            )
            assertEquals(
                ReasoningEffortSupport.Unsupported,
                provider.reasoningEfforts(reasoning.copy(selectedModelId = "gpt-4o"), secret),
            )
            assertEquals(
                ReasoningEffortSupport.Unsupported,
                provider.reasoningEfforts(reasoning.copy(selectedModelId = "gpt-5.6-dated-snapshot"), secret),
            )
        }

    @Test
    fun anthropicCapabilityParsingUsesOnlyReportedLevels() {
        val body =
            """
            {"id":"claude-opus-5-6","capabilities":{"effort":{"supported":true,
              "low":{"supported":true},"medium":{"supported":false},
              "high":{"supported":true},"xhigh":null,"max":{"supported":true}}}}
            """.trimIndent()
        assertEquals(
            ReasoningEffortSupport.Supported(
                listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            ),
            parseAnthropicReasoningSupport(body),
        )
        assertEquals(ReasoningEffortSupport.Unsupported, parseAnthropicReasoningSupport("""{"capabilities":{}}"""))
        assertEquals(
            ReasoningEffortSupport.Unsupported,
            parseAnthropicReasoningSupport("""{"capabilities":{"effort":{"supported":false}}}"""),
        )
    }

    @Test
    fun geminiCapabilityUsesThinkingFlagAndModelTable() {
        val model = "gemini-3.8-flash"
        assertEquals(
            ReasoningEffortSupport.Supported(
                listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            ),
            parseGeminiReasoningSupport(model, Json.parseToJsonElement("""{"thinking":true}""").jsonObject),
        )
        assertEquals(
            ReasoningEffortSupport.Unsupported,
            parseGeminiReasoningSupport(model, Json.parseToJsonElement("""{"thinking":false}""").jsonObject),
        )
        assertEquals(
            ReasoningEffortSupport.Supported(listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)),
            parseGeminiReasoningSupport(
                "unknown-model",
                Json.parseToJsonElement("""{"thinking":true,"thinkingLevels":["HIGH","LOW"]}""").jsonObject,
            ),
        )
        assertEquals(
            ReasoningEffortSupport.Unsupported,
            parseGeminiReasoningSupport("unknown-model", Json.parseToJsonElement("""{"thinking":true}""").jsonObject),
        )
    }

    @Test
    fun compatibleMetadataShapesAreParsedAndMissingMetadataIsUnsupported() {
        val openRouter =
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement(
                    """{"id":"x","reasoning":{"supported_efforts":["high","low","medium"]}}""",
                ).jsonObject,
            )
        assertEquals(
            ReasoningEffortSupport.Supported(
                listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            ),
            openRouter,
        )
        assertEquals(
            ReasoningEffortSupport.Unsupported,
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement("""{"id":"x","reasoning":{"supported_efforts":null}}""").jsonObject,
            ),
        )
        assertEquals(
            ReasoningEffortSupport.Supported(
                listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                defaultEffort = ReasoningEffort.HIGH,
            ),
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement(
                    """{"id":"deepseek-v4.1-flash-1214","effort":{"supported_levels":["low","high","max"],"default_level":"high"}}""",
                ).jsonObject,
            ),
        )
        assertEquals(
            ReasoningEffortSupport.Supported(
                listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            ),
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement(
                    """{"id":"tokenharbor","reasoning_options":[{"type":"toggle"},{"type":"effort","values":["low","high","max"]}]}""",
                ).jsonObject,
            ),
        )
        assertEquals(
            ReasoningEffortSupport.Unsupported,
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement("""{"id":"x","reasoning_options":[{"type":"toggle"}]}""").jsonObject,
            ),
        )
        assertEquals(
            ReasoningEffortSupport.Supported(listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)),
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement(
                    """{"id":"x","reasoning_options":[{"type":"effort","values":["low","high"]}]}""",
                ).jsonObject,
            ),
        )
        assertEquals(
            ReasoningEffortSupport.Unsupported,
            parseCompatibleReasoningSupport(
                Json.parseToJsonElement("""{"id":"x","supported_parameters":["reasoning_effort"]}""").jsonObject,
            ),
        )
    }

    @Test
    fun modelsDevTomlParserReadsEffortValuesAndIgnoresToggle() {
        val toml =
            """
            schema = 2
            base_model = "deepseek/deepseek-v4.1-flash-1214"
            [capabilities]
            reasoning = { supported = true, toggle = true, effort = ["low", "high", "max"] }
            top_k = false
            """.trimIndent()
        assertEquals(
            ModelsDevLookup.Found(
                listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            ),
            parseModelsDevModelToml(toml),
        )
        assertEquals(
            ModelsDevLookup.NoEffort,
            parseModelsDevModelToml("""[capabilities]
reasoning = { supported = true, toggle = true }
"""),
        )
        assertEquals(
            "https://tokenharbor.ai/v1",
            parseModelsDevProviderApi("""name = "Token Harbor"
api = "https://tokenharbor.ai/v1"
"""),
        )
    }

    @Test
    fun modelsDevCatalogMatchesProviderBaseAndFetchesOnlySmallTomlFiles() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(
                    MockResponse().setBody(
                        """name = "Token Harbor"
api = "https://tokenharbor.ai/v1"
""",
                    ),
                )
                server.enqueue(
                    MockResponse().setBody(
                        """[capabilities]
reasoning = { supported = true, toggle = true, effort = ["low", "high", "max"] }
""",
                    ),
                )
                val catalog = ModelsDevCatalog(ProviderHttp(providerHttpClient()), server.url("/").toString().trimEnd('/'))
                val result = catalog.lookup("https://tokenharbor.ai/v1", "deepseek-v4.1-flash-1214")
                assertEquals(
                    ModelsDevLookup.Found(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    ),
                    result,
                )
                val first = server.takeRequest().path.orEmpty()
                val second = server.takeRequest().path.orEmpty()
                assertTrue(first.endsWith("/providers/tokenharbor/provider.toml"))
                assertTrue(second.endsWith("/providers/tokenharbor/models/deepseek-v4.1-flash-1214.toml"))
            }
        }

    @Test
    fun compatibleDiscoveryFallsBackToDeepSeekEffortMetadataAndProbe() =
        runBlocking {
            MockWebServer().use { server ->
                val provider = OpenAiCompatibleProvider(allowLocalHttp = true)
                val p = profile(ProviderType.OPENAI_COMPATIBLE, server.url("/v1").toString(), "deepseek-flash")
                server.enqueue(
                    MockResponse().setBody(
                        """{"data":[{"id":"deepseek-flash","effort":{"supported_levels":["low","high","max"],"default_level":"high"}}]}""",
                    ),
                )
                assertEquals(
                    ReasoningEffortSupport.Supported(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                        defaultEffort = ReasoningEffort.HIGH,
                    ),
                    provider.reasoningEfforts(p, secret),
                )
                server.takeRequest()

                val q = profile(ProviderType.OPENAI_COMPATIBLE, server.url("/v1").toString(), "probe-model")
                server.enqueue(MockResponse().setBody("""{"data":[{"id":"probe-model"}]}"""))
                server.enqueue(
                    MockResponse().setResponseCode(400).setBody(
                        """{"error":{"message":"Unsupported value: 'reasoning_effort' does not support this value. Supported values are: 'low', 'high', and 'max'.","param":"reasoning_effort","code":"unsupported_value"}}""",
                    ),
                )
                assertEquals(
                    ReasoningEffortSupport.Supported(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
                    ),
                    provider.reasoningEfforts(q, secret),
                )
                server.takeRequest()
                val probe = server.takeRequest()
                assertTrue(probe.path.orEmpty().endsWith("/v1/chat/completions"))
                assertTrue(probe.body.readUtf8().contains("__nirowear_probe__"))
            }
        }

    @Test
    fun openAiRequestSendsReasoningEffortOnlyWhenSelected() =
        runBlocking {
            MockWebServer().use { server ->
                val sse =
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"ok\"}\n\n" +
                        "data: {\"type\":\"response.completed\",\"response\":{\"id\":\"r\",\"status\":\"completed\"," +
                        "\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"status\":\"completed\"," +
                        "\"content\":[{\"type\":\"output_text\",\"text\":\"ok\"}]}]}}\n\n"
                val provider = OpenAiProvider(allowLocalHttp = true)
                val p = profile(ProviderType.OPENAI, server.url("/v1").toString(), "gpt-6.3-astra")
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
                provider
                    .streamChat(
                        ChatRequest(listOf(ChatMessage(ChatRole.USER, "hi")), reasoningEffort = ReasoningEffort.HIGH),
                        p,
                        secret,
                    ).toList()
                val withEffort = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
                assertEquals("high", withEffort["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)

                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
                provider
                    .streamChat(ChatRequest(listOf(ChatMessage(ChatRole.USER, "hi"))), p, secret)
                    .toList()
                val withoutEffort = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
                assertFalse(withoutEffort.containsKey("reasoning"))
            }
        }

    @Test
    fun compatibleRequestSendsReasoningEffortOnlyWhenSelected() =
        runBlocking {
            MockWebServer().use { server ->
                val sse =
                    "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}\n\n"
                val provider = OpenAiCompatibleProvider(allowLocalHttp = true)
                val p = profile(ProviderType.OPENAI_COMPATIBLE, server.url("/v1").toString(), "manual-model")
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
                provider
                    .streamChat(
                        ChatRequest(listOf(ChatMessage(ChatRole.USER, "hi")), reasoningEffort = ReasoningEffort.LOW),
                        p,
                        secret,
                    ).toList()
                val withEffort = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
                assertEquals("low", withEffort["reasoning_effort"]!!.jsonPrimitive.content)

                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
                provider
                    .streamChat(ChatRequest(listOf(ChatMessage(ChatRole.USER, "hi"))), p, secret)
                    .toList()
                val withoutEffort = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
                assertFalse(withoutEffort.containsKey("reasoning_effort"))
            }
        }

    @Test
    fun geminiRequestAndDiscoveryUseThinkingConfig() =
        runBlocking {
            MockWebServer().use { server ->
                val sse =
                    "data: {\"candidates\":[{\"index\":0,\"content\":{\"role\":\"model\"," +
                        "\"parts\":[{\"text\":\"ok\"}]},\"finishReason\":\"STOP\"}]}\n\n"
                val provider = GeminiProvider(allowLocalHttp = true)
                val p = profile(ProviderType.GEMINI, server.url("/v1beta").toString(), "gemini-3.8-flash")
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
                provider
                    .streamChat(
                        ChatRequest(
                            listOf(ChatMessage(ChatRole.USER, "hi")),
                            reasoningEffort = ReasoningEffort.HIGH,
                        ),
                        p,
                        secret,
                    ).toList()
                val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
                val level =
                    body["generationConfig"]!!
                        .jsonObject["thinkingConfig"]!!
                        .jsonObject["thinkingLevel"]!!
                        .jsonPrimitive.content
                assertEquals("HIGH", level)

                server.enqueue(MockResponse().setBody("""{"name":"models/gemini-3.8-flash","thinking":true}"""))
                val support = provider.reasoningEfforts(p, secret)
                assertTrue(support is ReasoningEffortSupport.Supported)
                assertEquals(
                    listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
                    (support as ReasoningEffortSupport.Supported).efforts,
                )
                assertTrue(server.takeRequest().path!!.endsWith("/models/gemini-3.8-flash"))
            }
        }

    @Test
    fun anthropicRequestAndDiscoveryUseOutputConfigAndCapabilities() =
        runBlocking {
            MockWebServer().use { server ->
                val provider = AnthropicProvider(allowLocalHttp = true)
                val p = profile(ProviderType.ANTHROPIC, server.url("/v1").toString(), "claude-opus-5-6")
                server.enqueue(MockResponse().setBody("""{"id":"claude-opus-5-6","max_tokens":4096}"""))
                val sse =
                    "data: {\"type\":\"message_start\",\"message\":{\"role\":\"assistant\",\"content\":[]}}\n\n" +
                        "data: {\"type\":\"content_block_start\",\"index\":0,\"content_block\":{\"type\":\"text\",\"text\":\"\"}}\n\n" +
                        "data: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"text_delta\",\"text\":\"ok\"}}\n\n" +
                        "data: {\"type\":\"content_block_stop\",\"index\":0}\n\n" +
                        "data: {\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\"}}\n\n" +
                        "data: {\"type\":\"message_stop\"}\n\n"
                server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse))
                provider
                    .streamChat(
                        ChatRequest(
                            listOf(ChatMessage(ChatRole.USER, "hi")),
                            reasoningEffort = ReasoningEffort.MAX,
                        ),
                        p,
                        secret,
                    ).toList()
                server.takeRequest() // metadata GET
                val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
                assertEquals("max", body["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)

                val capabilities =
                    """{"id":"claude-opus-5-6","capabilities":{"effort":{"supported":true,""" +
                        """"low":{"supported":true},"medium":{"supported":true},"high":{"supported":true}}}}"""
                server.enqueue(MockResponse().setBody(capabilities))
                val support = provider.reasoningEfforts(p, secret)
                assertEquals(
                    ReasoningEffortSupport.Supported(
                        listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
                    ),
                    support,
                )
            }
        }
}
