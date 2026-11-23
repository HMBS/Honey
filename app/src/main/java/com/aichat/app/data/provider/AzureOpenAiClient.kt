package com.aichat.app.data.provider

import com.aichat.app.core.network.SseStreamer
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import java.net.URLEncoder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transform
import okhttp3.Request

class AzureOpenAiClient(
    private val sse: SseStreamer,
    private val http: okhttp3.OkHttpClient,
) : ProviderClient {
    override val provider: ProviderType = ProviderType.AZURE_OPENAI

    override fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> {
        val azureModelConfig = config.copy(model = config.azureDeployment)
        return sse.stream(
            providerRequest(
                url = chatUrl(config),
                bodyJson = OpenAiProtocol.requestBody(request.copy(config = azureModelConfig)),
                headers = authHeaders(config),
            ),
        ).transform { data ->
            OpenAiProtocol.parse(data).forEach { emit(it) }
        }
    }

    override suspend fun validate(config: ProviderConfig): Result<Unit> {
        if (config.azureEndpoint.isBlank() || config.azureDeployment.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter the Azure resource endpoint and deployment name."))
        }
        val deployment = URLEncoder.encode(config.azureDeployment.trim(), "UTF-8")
        val version = URLEncoder.encode(config.azureApiVersion.trim(), "UTF-8")
        return validateRequest(
            http,
            Request.Builder()
                .url("${root(config)}/deployments/$deployment?api-version=$version")
                .get()
                .apply { authHeaders(config).forEach { (k, v) -> if (v.isNotBlank()) header(k, v) } }
                .header("Accept", "application/json")
                .build(),
        )
    }

    override suspend fun listModels(config: ProviderConfig): Result<List<String>> {
        if (config.azureEndpoint.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter the Azure resource endpoint first."))
        }
        return fetchModelIds(
            http,
            Request.Builder()
                .url(modelsUrl(config))
                .get()
                .apply { authHeaders(config).forEach { (k, v) -> if (v.isNotBlank()) header(k, v) } }
                .header("Accept", "application/json")
                .build(),
        )
    }

    private fun authHeaders(config: ProviderConfig): Map<String, String> =
        if (config.apiKey.isNotBlank()) {
            mapOf("api-key" to config.apiKey)
        } else {
            mapOf("Authorization" to bearer(config.oauthAccessToken))
        }

    private fun root(config: ProviderConfig): String {
        val endpoint = config.azureEndpoint.trim().trimEnd('/')
        return if (endpoint.endsWith("/openai")) endpoint else "$endpoint/openai"
    }

    private fun chatUrl(config: ProviderConfig): String {
        val deployment = URLEncoder.encode(config.azureDeployment.trim(), "UTF-8")
        val version = URLEncoder.encode(config.azureApiVersion.trim(), "UTF-8")
        return "${root(config)}/deployments/$deployment/chat/completions?api-version=$version"
    }

    private fun modelsUrl(config: ProviderConfig): String {
        val version = URLEncoder.encode(config.azureApiVersion.trim(), "UTF-8")
        return "${root(config)}/models?api-version=$version"
    }
}
