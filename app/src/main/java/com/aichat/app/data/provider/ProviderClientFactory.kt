package com.aichat.app.data.provider

import com.aichat.app.core.network.NetworkClient
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.flow.Flow

class ProviderClientFactory(
    private val sse: com.aichat.app.core.network.SseStreamer,
) {
    private val http = NetworkClient.http

    private val openAi = OpenAiClient(sse, http)
    private val anthropic = AnthropicClient(sse, http)
    private val gemini = GeminiClient(sse, http)
    private val azure = AzureOpenAiClient(sse, http)
    private val hermes = HermesClient(sse)

    /** Attribution OpenRouter uses to rank traffic; harmless for other gateways. */
    private val openRouterHeaders: (ProviderConfig) -> Map<String, String> = {
        mapOf(
            "HTTP-Referer" to "https://github.com/aichat-app",
            "X-Title" to "Honey",
        )
    }

    private val openRouter = OpenAiCompatibleClient(sse, http, ProviderType.OPENROUTER, openRouterHeaders)

    private val openAiCompatible: Map<ProviderType, OpenAiCompatibleClient> = listOf(
        ProviderType.DEEPSEEK,
        ProviderType.MOONSHOT,
        ProviderType.MINIMAX,
        ProviderType.GROQ,
        ProviderType.OLLAMA,
        ProviderType.LM_STUDIO,
        ProviderType.CUSTOM,
    ).associateWith { provider -> OpenAiCompatibleClient(sse, http, provider) }

    fun forProvider(provider: ProviderType): ProviderClient = when (provider) {
        ProviderType.OPENAI -> openAi
        ProviderType.ANTHROPIC -> anthropic
        ProviderType.GEMINI -> gemini
        ProviderType.AZURE_OPENAI -> azure
        ProviderType.OPENROUTER -> openRouter
        ProviderType.DEEPSEEK,
        ProviderType.MOONSHOT,
        ProviderType.MINIMAX,
        ProviderType.GROQ,
        ProviderType.OLLAMA,
        ProviderType.LM_STUDIO,
        ProviderType.CUSTOM -> openAiCompatible.getValue(provider)
        ProviderType.HERMES -> hermes
    }

    fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> =
        forProvider(config.provider).stream(config, request)

    suspend fun validate(config: ProviderConfig): Result<Unit> =
        forProvider(config.provider).validate(config)

    suspend fun listModels(config: ProviderConfig): Result<List<String>> =
        forProvider(config.provider).listModels(config)
}
