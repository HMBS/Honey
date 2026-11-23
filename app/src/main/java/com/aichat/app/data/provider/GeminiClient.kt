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

private fun geminiRoot(baseUrl: String): String {
    val base = baseUrl.normalizedBase()
    return if (base.endsWith("/v1beta")) base else "$base/v1beta"
}

@Serializable
private data class GeminiRequest(
    val contents: List<GeminiContent>,
    val systemInstruction: GeminiContent? = null,
    val generationConfig: GeminiGenerationConfig? = null,
)

@Serializable
private data class GeminiContent(val role: String? = null, val parts: List<GeminiPart>)

@Serializable
private data class GeminiPart(val text: String? = null)

@Serializable
private data class GeminiGenerationConfig(
    val temperature: Double? = null,
    @SerialName("maxOutputTokens") val maxOutputTokens: Int? = null,
)

@Serializable
private data class GeminiResponse(
    val candidates: List<GeminiCandidate> = emptyList(),
    val promptFeedback: GeminiPromptFeedback? = null,
    val usageMetadata: GeminiUsage? = null,
    val error: GeminiError? = null,
)

@Serializable
private data class GeminiCandidate(val content: GeminiContent? = null, val finishReason: String? = null)

@Serializable
private data class GeminiPromptFeedback(val blockReason: String? = null)

@Serializable
private data class GeminiUsage(
    @SerialName("promptTokenCount") val promptTokenCount: Int? = null,
    @SerialName("candidatesTokenCount") val candidatesTokenCount: Int? = null,
)

@Serializable
private data class GeminiError(val code: Int? = null, val message: String? = null, val status: String? = null)

class GeminiClient(
    private val sse: SseStreamer,
    private val http: okhttp3.OkHttpClient,
) : ProviderClient {
    override val provider: ProviderType = ProviderType.GEMINI

    override fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> {
        val model = config.model.removePrefix("models/").trim()
        val url = "${geminiRoot(config.baseUrl)}/models/$model:streamGenerateContent?alt=sse"
        return sse.stream(
            providerRequest(
                url = url,
                bodyJson = ProviderJson.encodeToString(buildRequest(request)),
                headers = mapOf("x-goog-api-key" to config.effectiveToken),
            ),
        ).transform { data ->
            parse(data).forEach { emit(it) }
        }
    }

    override suspend fun validate(config: ProviderConfig): Result<Unit> =
        validateRequest(http, modelsRequest(config, pageSize = 1))

    override suspend fun listModels(config: ProviderConfig): Result<List<String>> =
        fetchModelIds(http, modelsRequest(config, pageSize = 1000))
            .map { ids -> ids.filterNot { it.contains("embedding", ignoreCase = true) } }

    private fun modelsRequest(config: ProviderConfig, pageSize: Int): Request =
        Request.Builder()
            .url("${geminiRoot(config.baseUrl)}/models?pageSize=$pageSize")
            .get()
            .header("x-goog-api-key", config.effectiveToken)
            .header("Accept", "application/json")
            .build()

    private fun buildRequest(request: ChatRequest): GeminiRequest {
        val contents = mutableListOf<GeminiContent>()
        request.messages.conversationOnly().forEach { message ->
            val role = if (message.role == MessageRole.USER) "user" else "model"
            if (contents.lastOrNull()?.role == role) {
                val previous = contents.removeAt(contents.lastIndex)
                val merged = (previous.parts.mapNotNull { it.text } + message.content).joinToString("\n\n")
                contents += GeminiContent(role, listOf(GeminiPart(merged)))
            } else {
                contents += GeminiContent(role, listOf(GeminiPart(message.content)))
            }
        }
        if (contents.isEmpty()) contents += GeminiContent("user", listOf(GeminiPart("(continue)")))

        return GeminiRequest(
            contents = contents,
            systemInstruction = request.systemPrompt.takeIf { it.isNotBlank() }?.let {
                GeminiContent(parts = listOf(GeminiPart(it)))
            },
            generationConfig = GeminiGenerationConfig(
                temperature = request.temperature.coerceIn(0.0, 2.0),
                maxOutputTokens = request.maxTokens.coerceAtLeast(1),
            ),
        )
    }

    private fun parse(data: String): List<StreamEvent> {
        val response = runCatching { ProviderJson.decodeFromString<GeminiResponse>(data) }.getOrNull()
            ?: return emptyList()
        response.error?.message?.let { throw ApiException(200, it) }
        response.promptFeedback?.blockReason?.let {
            throw ApiException(200, "Request blocked by Gemini safety filters ($it).")
        }
        val events = mutableListOf<StreamEvent>()
        response.usageMetadata?.let {
            if (it.promptTokenCount != null || it.candidatesTokenCount != null) {
                events += StreamEvent.Usage(it.promptTokenCount, it.candidatesTokenCount)
            }
        }
        response.candidates.firstOrNull()?.content?.parts?.forEach { part ->
            part.text?.takeIf { it.isNotEmpty() }?.let { events += StreamEvent.Delta(it) }
        }
        return events
    }
}
