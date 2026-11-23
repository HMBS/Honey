package com.aichat.app.data.provider

import com.aichat.app.domain.model.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderCatalogTest {
    @Test
    fun `open compatible base urls resolve to chat completions`() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            OpenAiProtocol.chatUrl(ProviderType.DEEPSEEK.defaultBaseUrl),
        )
        assertEquals(
            "https://api.moonshot.ai/v1/chat/completions",
            OpenAiProtocol.chatUrl(ProviderType.MOONSHOT.defaultBaseUrl),
        )
        assertEquals(
            "https://api.minimax.io/v1/chat/completions",
            OpenAiProtocol.chatUrl(ProviderType.MINIMAX.defaultBaseUrl),
        )
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            OpenAiProtocol.chatUrl(ProviderType.GROQ.defaultBaseUrl),
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            OpenAiProtocol.chatUrl(ProviderType.OPENROUTER.defaultBaseUrl),
        )
        assertEquals(
            "http://10.0.2.2:11434/v1/chat/completions",
            OpenAiProtocol.chatUrl(ProviderType.OLLAMA.defaultBaseUrl),
        )
        assertEquals(
            "http://10.0.2.2:11434/v1/models",
            OpenAiProtocol.modelsUrl(ProviderType.OLLAMA.defaultBaseUrl),
        )
    }

    @Test
    fun `every new provider has a model and a docs link`() {
        val added = listOf(
            ProviderType.DEEPSEEK,
            ProviderType.MOONSHOT,
            ProviderType.MINIMAX,
            ProviderType.GROQ,
            ProviderType.OPENROUTER,
            ProviderType.OLLAMA,
            ProviderType.LM_STUDIO,
            ProviderType.HERMES,
        )
        added.forEach { provider ->
            assertTrue("${provider.name} needs a default model", provider.defaultModel.isNotBlank())
            assertTrue("${provider.name} needs models", ProviderCatalog.modelsFor(provider).isNotEmpty())
            assertTrue("${provider.name} needs a docs url", ProviderCatalog.docsUrl(provider).startsWith("http"))
            assertTrue(
                "${provider.name} context window",
                ProviderCatalog.contextWindowFor(provider, provider.defaultModel) > 1_000,
            )
        }
    }

    @Test
    fun `local providers are grouped separately and need no key`() {
        assertTrue(ProviderType.OLLAMA.group == ProviderType.LM_STUDIO.group)
        assertEquals(false, ProviderType.OLLAMA.requiresApiKey)
        assertEquals(false, ProviderType.LM_STUDIO.requiresApiKey)
        assertEquals(true, ProviderType.DEEPSEEK.requiresApiKey)
    }

    @Test
    fun `model discovery understands openai and gemini payloads`() {
        assertEquals(
            listOf("deepseek-flash", "deepseek-v4-pro"),
            parseModelIds("""{"object":"list","data":[{"id":"deepseek-v4-pro"},{"id":"deepseek-flash"}]}"""),
        )
        assertEquals(
            listOf("gemini-2.0-flash", "gemini-2.5-pro"),
            parseModelIds(
                """{"models":[{"name":"models/gemini-2.5-pro"},{"name":"models/gemini-2.0-flash"}]}""",
            ),
        )
        assertEquals(emptyList<String>(), parseModelIds("not json"))
    }
}
