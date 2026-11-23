package com.aichat.app.data.provider

import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.SseStreamer
import com.aichat.app.data.provider.openai.ProviderJson
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transform
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.Request

private fun anthropicRoot(baseUrl: String): String {
    val base = baseUrl.normalizedBase()
    return if (base.endsWith("/v1")) base else "$base/v1"
}

@Serializable
private data class AnthropicRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String? = null,
    val messages: List<AnthropicMessage>,
    val stream: Boolean = true,
    val temperature: Double? = null,
)

@Serializable
private data class AnthropicMessage(val role: String, val content: String)

@Serializable
private data class AnthropicStreamEvent(
    val type: String = "",
    val delta: AnthropicDelta? = null,
    val content_block: AnthropicContent? = null,
    val message: AnthropicMessageResponse? = null,
    val usage: AnthropicUsage? = null,
    val error: AnthropicError? = null,
)

@Serializable
private data class AnthropicDelta(
    val type: String? = null,
    val text: String? = null,
    @SerialName("stop_reason") val stopReason: String? = null,
)

@Serializable
private data class AnthropicContent(val type: String? = null, val text: String? = null)

@Serializable
private data class AnthropicUsage(
    @SerialName("input_tokens") val inputTokens: Int? = null,
    @SerialName("output_tokens") val outputTokens: Int? = null,
)

@Serializable
private data class AnthropicMessageResponse(val usage: AnthropicUsage? = null)

@Serializable
private data class AnthropicError(val type: String? = null, val message: String? = null)

class AnthropicClient(
    private val sse: SseStreamer,
    private val http: okhttp3.OkHttpClient,
) : ProviderClient {
    override val provider: ProviderType = ProviderType.ANTHROPIC

    override fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> {
        val body = ProviderJson.encodeToString(buildRequest(config, request))
        return sse.stream(
            providerRequest(
                url = "${anthropicRoot(config.baseUrl)}/messages",
                bodyJson = body,
                headers = authHeaders(config),
            ),
        ).transform { data ->
            parse(data).forEach { emit(it) }
        }
    }

    override suspend fun validate(config: ProviderConfig): Result<Unit> =
        validateRequest(http, modelsRequest(config, limit = 1))

    override suspend fun listModels(config: ProviderConfig): Result<List<String>> =
        fetchModelIds(http, modelsRequest(config, limit = 1000))

    private fun modelsRequest(config: ProviderConfig, limit: Int): Request =
        Request.Builder()
            .url("${anthropicRoot(config.baseUrl)}/models?limit=$limit")
            .get()
            .header("anthropic-version", "2023-06-01")
            .apply {
                if (config.oauthAccessToken.isNotBlank()) {
                    header("Authorization", bearer(config.oauthAccessToken))
                } else {
                    header("x-api-key", config.apiKey)
                }
            }
            .header("Accept", "application/json")
            .build()

    private fun authHeaders(config: ProviderConfig): Map<String, String> = buildMap {
        put("anthropic-version", "2023-06-01")
        if (config.oauthAccessToken.isNotBlank()) {
            put("Authorization", bearer(config.oauthAccessToken))
        } else {
            put("x-api-key", config.apiKey)
        }
    }

    private fun buildRequest(config: ProviderConfig, request: ChatRequest): AnthropicRequest {
        val messages = mutableListOf<AnthropicMessage>()
        request.messages.conversationOnly().forEach { message ->
            val role = if (message.role == MessageRole.USER) "user" else "assistant"
            if (messages.lastOrNull()?.role == role) {
                val previous = messages.removeAt(messages.lastIndex)
                messages += AnthropicMessage(role, previous.content + "\n\n" + message.content)
            } else {
                messages += AnthropicMessage(role, message.content)
            }
        }
        // Anthropic requires the conversation to begin with a user turn.
        if (messages.firstOrNull()?.role == "assistant") messages.removeAt(0)
        if (messages.isEmpty()) messages += AnthropicMessage("user", "(continue)")

        return AnthropicRequest(
            model = config.model,
            maxTokens = request.maxTokens.coerceIn(1, 32_000),
            system = request.systemPrompt.takeIf { it.isNotBlank() },
            messages = messages,
            temperature = request.temperature.coerceIn(0.0, 1.0),
        )
    }

    private fun parse(data: String): List<StreamEvent> {
        val event = runCatching { ProviderJson.decodeFromString<AnthropicStreamEvent>(data) }.getOrNull()
            ?: return emptyList()
        event.error?.message?.let { throw ApiException(200, it) }
        val events = mutableListOf<StreamEvent>()
        when (event.type) {
            "content_block_delta" -> event.delta?.text?.takeIf { it.isNotEmpty() }?.let {
                events += StreamEvent.Delta(it)
            }
            "content_block_start" -> event.content_block?.text?.takeIf { it.isNotEmpty() }?.let {
                events += StreamEvent.Delta(it)
            }
            "message_start" -> event.message?.usage?.let {
                events += StreamEvent.Usage(it.inputTokens, it.outputTokens)
            }
            "message_delta" -> event.usage?.let {
                events += StreamEvent.Usage(it.inputTokens, it.outputTokens)
            }
        }
        return events
    }
}
