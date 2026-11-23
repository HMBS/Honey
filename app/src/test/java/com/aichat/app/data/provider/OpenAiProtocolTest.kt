package com.aichat.app.data.provider

import com.aichat.app.core.audio.toSpeechText
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiProtocolTest {
    private fun message(role: MessageRole, content: String) = ChatMessage(
        id = content,
        threadId = "t",
        role = role,
        content = content,
    )

    @Test
    fun `appends v1 only when the base url has no path`() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            OpenAiProtocol.chatUrl("https://api.openai.com"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            OpenAiProtocol.chatUrl("https://api.openai.com/v1/"),
        )
        assertEquals(
            "https://gateway.example.com/openai/v1/chat/completions",
            OpenAiProtocol.chatUrl("https://gateway.example.com/openai/v1"),
        )
        assertEquals(
            "https://api.openai.com/v1/models",
            OpenAiProtocol.modelsUrl("https://api.openai.com/v1"),
        )
    }

    @Test
    fun `standard models receive a system turn and max_tokens`() {
        val body = OpenAiProtocol.requestBody(
            ChatRequest(
                config = ProviderConfig(ProviderType.OPENAI, model = "gpt-4o-mini"),
                messages = listOf(message(MessageRole.USER, "Hello")),
                systemPrompt = "Be concise.",
                temperature = 0.5,
                maxTokens = 256,
                contextWindow = 128_000,
            ),
        )

        assertTrue(body.contains("\"role\":\"system\""))
        assertTrue(body.contains("\"max_tokens\":256"))
        assertTrue(body.contains("\"temperature\":0.5"))
        assertFalse(body.contains("max_completion_tokens"))
    }

    @Test
    fun `reasoning models fold the system prompt into the first user turn`() {
        val body = OpenAiProtocol.requestBody(
            ChatRequest(
                config = ProviderConfig(ProviderType.OPENAI, model = "o3-mini"),
                messages = listOf(
                    message(MessageRole.USER, "Hello"),
                    message(MessageRole.ASSISTANT, "Hi"),
                ),
                systemPrompt = "Be concise.",
                temperature = 0.5,
                maxTokens = 256,
                contextWindow = 200_000,
            ),
        )

        assertFalse(body.contains("\"role\":\"system\""))
        assertTrue(body.contains("Instructions for this conversation"))
        assertTrue(body.contains("\"max_completion_tokens\":256"))
        assertFalse(body.contains("\"temperature\""))
    }

    @Test
    fun `parses delta and usage chunks`() {
        val events = OpenAiProtocol.parse(
            """{"choices":[{"delta":{"content":"hi"}}],"usage":{"prompt_tokens":3,"completion_tokens":2}}""",
        )
        assertTrue(events.any { it is com.aichat.app.domain.model.StreamEvent.Delta })
        assertTrue(events.any { it is com.aichat.app.domain.model.StreamEvent.Usage })
    }

    @Test
    fun `speech text strips markdown scaffolding`() {
        val spoken = "**Bold** and `code`\n\n```kotlin\nval x = 1\n```".toSpeechText()
        assertEquals("Bold and code Code block omitted.", spoken)
    }
}
