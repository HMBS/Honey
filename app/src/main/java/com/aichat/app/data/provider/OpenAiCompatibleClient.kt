package com.aichat.app.data.provider

import com.aichat.app.core.network.SseStreamer
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transform
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Serves every provider that exposes the OpenAI chat-completions protocol:
 * DeepSeek, Moonshot, MiniMax, Groq, OpenRouter, Ollama, LM Studio and any
 * self-hosted gateway. Only the URL, the token and a few optional headers differ.
 */
class OpenAiCompatibleClient(
    private val sse: SseStreamer,
    private val http: OkHttpClient,
    override val provider: ProviderType,
    private val extraHeaders: (ProviderConfig) -> Map<String, String> = { emptyMap() },
) : ProviderClient {

    override fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> =
        sse.stream(
            providerRequest(
                url = OpenAiProtocol.chatUrl(config.baseUrl),
                bodyJson = OpenAiProtocol.requestBody(request),
                headers = authHeaders(config) + extraHeaders(config),
            ),
        ).transform { data ->
            OpenAiProtocol.parse(data).forEach { emit(it) }
        }

    override suspend fun validate(config: ProviderConfig): Result<Unit> =
        validateRequest(http, modelsRequest(config))

    override suspend fun listModels(config: ProviderConfig): Result<List<String>> =
        fetchModelIds(http, modelsRequest(config))

    /** Local runtimes ignore the token, so a blank key simply omits the header. */
    private fun authHeaders(config: ProviderConfig): Map<String, String> =
        config.effectiveToken.takeIf { it.isNotBlank() }
            ?.let { mapOf("Authorization" to bearer(it)) }
            ?: emptyMap()

    private fun modelsRequest(config: ProviderConfig): Request =
        Request.Builder()
            .url(OpenAiProtocol.modelsUrl(config.baseUrl))
            .get()
            .header("Accept", "application/json")
            .apply {
                authHeaders(config).forEach { (name, value) -> header(name, value) }
                extraHeaders(config).forEach { (name, value) -> if (value.isNotBlank()) header(name, value) }
            }
            .build()
}
