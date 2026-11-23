package com.aichat.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderConfigTest {
    @Test
    fun `an api key makes a hosted provider configured`() {
        val config = ProviderConfig(ProviderType.OPENAI, apiKey = "sk-test")
        assertTrue(config.isConfigured)
        assertEquals("api.openai.com", config.endpointHost)
    }

    @Test
    fun `oauth token takes precedence over an api key`() {
        val config = ProviderConfig(
            ProviderType.ANTHROPIC,
            apiKey = "key",
            oauthAccessToken = "token",
        )
        assertEquals("token", config.effectiveToken)
    }

    @Test
    fun `azure needs endpoint and deployment`() {
        val partial = ProviderConfig(ProviderType.AZURE_OPENAI, apiKey = "k", azureEndpoint = "https://x.openai.azure.com")
        assertFalse(partial.isConfigured)
        val complete = partial.copy(azureDeployment = "gpt-4o")
        assertTrue(complete.isConfigured)
        assertEquals("x.openai.azure.com", complete.endpointHost)
    }

    @Test
    fun `local runtimes are configured without an api key`() {
        val ollama = ProviderConfig(ProviderType.OLLAMA)
        assertTrue(ollama.isConfigured)
        assertEquals("10.0.2.2:11434", ollama.endpointHost)

        val lmStudio = ProviderConfig(ProviderType.LM_STUDIO)
        assertTrue(lmStudio.isConfigured)
    }

    @Test
    fun `hermes accepts a token or dashboard credentials`() {
        val token = ProviderConfig(
            provider = ProviderType.HERMES,
            apiKey = "api-server-key",
            baseUrl = "http://100.64.0.10:8642/v1",
            model = "hermes-agent",
        )
        assertTrue(token.isConfigured)

        val password = token.copy(apiKey = "dashboard-password", organization = "fleet")
        assertTrue(password.isConfigured)

        val missingSecret = token.copy(apiKey = "")
        assertFalse(missingSecret.isConfigured)
    }

    @Test
    fun `hosted open models still require a key`() {
        val deepSeek = ProviderConfig(ProviderType.DEEPSEEK)
        assertFalse(deepSeek.isConfigured)
        assertTrue(deepSeek.copy(apiKey = "sk-test").isConfigured)
    }

    @Test
    fun `custom endpoint needs a base url and a model`() {
        val empty = ProviderConfig(ProviderType.CUSTOM)
        assertFalse(empty.isConfigured)
        val configured = empty.copy(baseUrl = "http://192.168.1.20:8000/v1", model = "local-llm")
        assertTrue(configured.isConfigured)
        assertEquals("192.168.1.20:8000", configured.endpointHost)
    }

    @Test
    fun `token estimates grow with content`() {
        assertEquals(0, TokenEstimator.estimate(""))
        assertTrue(TokenEstimator.estimate("a".repeat(360)) > TokenEstimator.estimate("a".repeat(36)))
    }
}
