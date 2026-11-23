package com.aichat.app.data.provider

import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.SseStreamer
import com.aichat.app.data.provider.openai.OpenAiChatRequest
import com.aichat.app.data.provider.openai.OpenAiMessage
import com.aichat.app.data.provider.openai.OpenAiStreamChunk
import com.aichat.app.data.provider.openai.OpenAiStreamOptions
import com.aichat.app.data.provider.openai.ProviderJson
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transform
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.Request

internal object OpenAiProtocol {
    fun chatUrl(baseUrl: String): String {
        val normalized = baseUrl.normalizedBase()
        val path = runCatching { URI(normalized).path.orEmpty() }.getOrDefault("")
        return if (path.isBlank() || path == "/") "$normalized/v1/chat/completions" else "$normalized/chat/completions"
    }

    fun modelsUrl(baseUrl: String): String {
        val chat = chatUrl(baseUrl)
        return chat.removeSuffix("/chat/completions") + "/models"
    }

    fun isReasoningModel(model: String): Boolean {
        val id = model.lowercase()
        return id.startsWith("o1") || id.startsWith("o3") || id.startsWith("o4") || id.startsWith("gpt-5")
    }

    fun requestBody(request: ChatRequest): String {
        val model = request.config.model
        val reasoning = isReasoningModel(model)
        val messages = buildList {
            val conversation = request.messages.conversationOnly()
            if (request.systemPrompt.isNotBlank()) {
                if (reasoning) {
                    val firstUser = conversation.indexOfFirst { it.role == MessageRole.USER }
                    if (firstUser >= 0) {
                        conversation.forEachIndexed { index, message ->
                            add(
                                OpenAiMessage(
                                    role = if (message.role == MessageRole.USER) "user" else "assistant",
                                    content = if (index == firstUser) {
                                        "Instructions for this conversation:\n${request.systemPrompt}\n\n${message.content}"
                                    } else {
                                        message.content
                                    },
                                ),
                            )
                        }
                    } else {
                        add(OpenAiMessage("user", "Instructions for this conversation:\n${request.systemPrompt}"))
                        conversation.forEach { add(OpenAiMessage(it.role.wire(), it.content)) }
                    }
                } else {
                    add(OpenAiMessage("system", request.systemPrompt))
                    conversation.forEach { add(OpenAiMessage(it.role.wire(), it.content)) }
                }
            } else {
                conversation.forEach { add(OpenAiMessage(it.role.wire(), it.content)) }
            }
        }

        val body = OpenAiChatRequest(
            model = model,
            messages = messages,
            stream = true,
            temperature = if (reasoning) null else request.temperature.coerceIn(0.0, 2.0),
            maxTokens = if (reasoning) null else request.maxTokens.coerceAtLeast(1),
            maxCompletionTokens = if (reasoning) request.maxTokens.coerceAtLeast(1) else null,
            streamOptions = if (request.config.provider == ProviderType.OPENAI) OpenAiStreamOptions() else null,
        )
        return ProviderJson.encodeToString(body)
    }

    fun parse(data: String): List<StreamEvent> {
        val chunk = try {
            ProviderJson.decodeFromString<OpenAiStreamChunk>(data)
        } catch (t: Throwable) {
            if (data.contains("\"error\"")) {
                throw ApiException(200, providerErrorMessage(data) ?: "Provider stream error", data.take(1_000))
            }
            return emptyList()
        }
        chunk.error?.message?.let { throw ApiException(200, it) }
        val events = mutableListOf<StreamEvent>()
        chunk.usage?.let { usage ->
            if (usage.promptTokens != null || usage.completionTokens != null) {
                events += StreamEvent.Usage(usage.promptTokens, usage.completionTokens)
            }
        }
        val delta = chunk.choices.firstOrNull()?.delta
        if (!delta?.reasoningContent.isNullOrEmpty()) {
            events += StreamEvent.ReasoningDelta(delta.reasoningContent)
        }
        if (!delta?.content.isNullOrEmpty()) {
            events += StreamEvent.Delta(delta.content)
        }
        return events
    }

    private fun MessageRole.wire(): String = when (this) {
        MessageRole.USER -> "user"
        MessageRole.ASSISTANT -> "assistant"
        else -> "user"
    }
}

class OpenAiClient(
    private val sse: SseStreamer,
    private val http: okhttp3.OkHttpClient,
) : ProviderClient {
    override val provider: ProviderType = ProviderType.OPENAI

    override fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> =
        sse.stream(
            providerRequest(
                url = OpenAiProtocol.chatUrl(config.baseUrl),
                bodyJson = OpenAiProtocol.requestBody(request),
                headers = mapOf(
                    "Authorization" to bearer(config.effectiveToken),
                    "OpenAI-Organization" to config.organization,
                ),
            ),
        ).transform { data ->
            OpenAiProtocol.parse(data).forEach { emit(it) }
        }

    override suspend fun validate(config: ProviderConfig): Result<Unit> =
        validateRequest(http, modelsRequest(config))

    override suspend fun listModels(config: ProviderConfig): Result<List<String>> =
        fetchModelIds(http, modelsRequest(config))

    private fun modelsRequest(config: ProviderConfig): Request =
        Request.Builder()
            .url(OpenAiProtocol.modelsUrl(config.baseUrl))
            .get()
            .header("Authorization", bearer(config.effectiveToken))
            .header("Accept", "application/json")
            .apply { if (config.organization.isNotBlank()) header("OpenAI-Organization", config.organization) }
            .build()
}
