package com.aichat.app.data.provider

import com.aichat.app.core.network.NetworkClient
import com.aichat.app.core.network.SseStreamer
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HermesClientTest {
    @Test
    fun `password sign-in reveals the api key from the dashboard`() = runBlocking {
        val server = MockWebServer()
        server.start()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Set-Cookie", "hermes_session=abc; Path=/")
                .setHeader("Content-Type", "application/json")
                .setBody("""{"ok":true}"""),
        )
        // GET / injects the ephemeral SPA token used by loopback dashboards.
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html")
                .setBody("""<script>window.__HERMES_SESSION_TOKEN__="spa-token";</script>"""),
        )
        // /api/env only carries redacted previews on current Hermes releases.
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """{"API_SERVER_KEY":{"is_set":true,"redacted_value":"«redacted:chan…dev»"}}""",
                ),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"key":"API_SERVER_KEY","value":"real-server-key"}"""),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"key":"API_SERVER_HOST","value":"0.0.0.0"}"""),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"key":"API_SERVER_PORT","value":"${server.port}"}"""),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"object":"list","data":[{"id":"hermes-agent"}]}"""),
        )

        try {
            val config = ProviderConfig(
                provider = ProviderType.HERMES,
                organization = "leo",
                apiKey = "dashboard-password",
                baseUrl = server.url("/v1").toString().trimEnd('/'),
                model = "hermes-agent",
            )
            val client = HermesClient(SseStreamer(NetworkClient.streaming))

            assertEquals(listOf("hermes-agent"), client.listModels(config).getOrThrow())

            assertEquals("/auth/password-login", server.takeRequest().path)
            assertEquals("/", server.takeRequest().path)
            assertEquals("/api/env", server.takeRequest().path)
            val revealKey = server.takeRequest()
            assertEquals("/api/env/reveal", revealKey.path)
            assertEquals("spa-token", revealKey.getHeader("X-Hermes-Session-Token"))
            assertEquals("""{"key":"API_SERVER_KEY"}""", revealKey.body.readUtf8())
            assertEquals("/api/env/reveal", server.takeRequest().path)
            assertEquals("/api/env/reveal", server.takeRequest().path)
            val modelsRequest = server.takeRequest()
            assertEquals("/v1/models", modelsRequest.path)
            assertEquals("Bearer real-server-key", modelsRequest.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `api token uses the openai compatible hermes endpoint`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"object":"list","data":[{"id":"hermes-agent"}]}"""),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"choices\":[{\"delta\":{\"content\":\"Hello from Hermes\"}}]}\n\n" +
                        "data: [DONE]\n\n",
                ),
        )
        server.start()

        try {
            val config = ProviderConfig(
                provider = ProviderType.HERMES,
                apiKey = "test-key",
                baseUrl = server.url("/v1").toString().trimEnd('/'),
                model = "hermes-agent",
            )
            val client = HermesClient(SseStreamer(NetworkClient.streaming))

            assertEquals(listOf("hermes-agent"), client.listModels(config).getOrThrow())
            val modelsRequest = server.takeRequest()
            assertEquals("/v1/models", modelsRequest.path)
            assertEquals("Bearer test-key", modelsRequest.getHeader("Authorization"))

            val events = client.stream(
                config,
                ChatRequest(
                    config = config,
                    messages = listOf(
                        ChatMessage(
                            id = "m1",
                            threadId = "t1",
                            role = MessageRole.USER,
                            content = "hello",
                        ),
                    ),
                    systemPrompt = "",
                    temperature = 0.7,
                    maxTokens = 128,
                    contextWindow = 131_072,
                ),
            ).toList()

            assertTrue(events.any { it is StreamEvent.Delta && it.text == "Hello from Hermes" })
            val chatRequest = server.takeRequest()
            assertEquals("/v1/chat/completions", chatRequest.path)
            assertEquals("Bearer test-key", chatRequest.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }
}
