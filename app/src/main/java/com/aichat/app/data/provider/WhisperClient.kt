package com.aichat.app.data.provider

import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.data.provider.openai.ProviderJson
import com.aichat.app.domain.model.ProviderConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

@Serializable
private data class WhisperResponse(val text: String = "")

class WhisperClient {
    suspend fun transcribe(
        file: File,
        config: ProviderConfig,
        language: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val root = OpenAiProtocol.chatUrl(config.baseUrl).removeSuffix("/chat/completions")
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.name, file.asRequestBody("audio/wav".toMediaType()))
                .addFormDataPart("model", "whisper-1")
                .addFormDataPart("response_format", "json")
                .apply { if (!language.isNullOrBlank()) addFormDataPart("language", language.substringBefore('-')) }
                .build()

            val request = Request.Builder()
                .url("$root/audio/transcriptions")
                .header("Authorization", bearer(config.effectiveToken))
                .post(multipart)
                .build()

            NetworkClient.http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        ApiException(response.code, providerErrorMessage(body) ?: "Transcription failed", body),
                    )
                }
                val text = runCatching { ProviderJson.decodeFromString<WhisperResponse>(body).text }
                    .getOrDefault("")
                    .trim()
                if (text.isBlank()) {
                    Result.failure(ApiException(response.code, "No speech was detected in the recording."))
                } else {
                    Result.success(text)
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
