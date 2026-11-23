package com.aichat.app.data.provider

import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.data.provider.openai.ProviderJson
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

internal const val DEEPGRAM_BASE_URL = "https://api.deepgram.com"

internal fun deepgramListenUrl(model: String, language: String?): String {
    val builder = "$DEEPGRAM_BASE_URL/v1/listen".toHttpUrl().newBuilder()
        .addQueryParameter("model", model.ifBlank { "nova-3" })
        .addQueryParameter("smart_format", "true")
        .addQueryParameter("punctuate", "true")
    language?.trim()?.takeIf(String::isNotEmpty)?.let { builder.addQueryParameter("language", it) }
    return builder.build().toString()
}

internal fun deepgramSpeakUrl(voice: String): String =
    "$DEEPGRAM_BASE_URL/v1/speak".toHttpUrl().newBuilder()
        .addQueryParameter("model", voice.ifBlank { "aura-2-thalia-en" })
        .addQueryParameter("encoding", "linear16")
        .addQueryParameter("container", "none")
        .addQueryParameter("sample_rate", "24000")
        .build()
        .toString()

@Serializable
internal data class DeepgramListenResponse(val results: DeepgramResults? = null)

@Serializable
internal data class DeepgramResults(val channels: List<DeepgramChannel> = emptyList())

@Serializable
internal data class DeepgramChannel(val alternatives: List<DeepgramAlternative> = emptyList())

@Serializable
internal data class DeepgramAlternative(val transcript: String = "")

internal fun parseDeepgramTranscript(body: String): String? =
    runCatching {
        ProviderJson.decodeFromString<DeepgramListenResponse>(body)
            .results
            ?.channels
            ?.firstOrNull()
            ?.alternatives
            ?.firstOrNull()
            ?.transcript
            ?.trim()
            ?.takeIf(String::isNotEmpty)
    }.getOrNull()

internal fun deepgramErrorMessage(body: String): String? {
    if (body.isBlank()) return null
    return runCatching {
        val obj = ProviderJson.parseToJsonElement(body).jsonObject
        (obj["err_msg"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["error"] as? JsonObject)?.get("message")?.let { (it as? JsonPrimitive)?.contentOrNull }
            ?: (obj["message"] as? JsonPrimitive)?.contentOrNull
    }.getOrNull() ?: providerErrorMessage(body)
}

/**
 * Deepgram's pre-recorded speech-to-text API and the small auth check used by
 * the Voice & speech settings sheet.
 */
class DeepgramClient {
    suspend fun transcribe(
        file: File,
        apiKey: String,
        language: String? = null,
        model: String = "nova-3",
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(deepgramListenUrl(model, language))
                .header("Authorization", "Token ${apiKey.trim()}")
                .post(file.asRequestBody("audio/wav".toMediaType()))
                .build()

            NetworkClient.http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        ApiException(
                            response.code,
                            deepgramErrorMessage(body) ?: "Deepgram transcription failed",
                            body,
                        ),
                    )
                }
                val text = parseDeepgramTranscript(body)
                if (text.isNullOrBlank()) {
                    Result.failure(ApiException(response.code, "No speech was detected in the recording."))
                } else {
                    Result.success(text)
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun validate(apiKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add a Deepgram API key first."))
        }
        try {
            val request = Request.Builder()
                .url("$DEEPGRAM_BASE_URL/v1/auth/token")
                .header("Authorization", "Token ${apiKey.trim()}")
                .get()
                .build()

            NetworkClient.http.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    val body = response.body?.string().orEmpty()
                    Result.failure(
                        ApiException(
                            response.code,
                            deepgramErrorMessage(body) ?: "Deepgram key validation failed",
                            body,
                        ),
                    )
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
