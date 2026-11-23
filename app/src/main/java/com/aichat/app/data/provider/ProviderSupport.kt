package com.aichat.app.data.provider

import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.NetworkClient
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal val JsonMediaType = "application/json; charset=utf-8".toMediaType()
internal val EventStreamMediaType = "text/event-stream".toMediaType()

internal suspend fun validateRequest(client: OkHttpClient, request: Request): Result<Unit> =
    withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    val body = response.body?.string().orEmpty()
                    Result.failure(
                        ApiException(
                            statusCode = response.code,
                            message = providerErrorMessage(body) ?: "HTTP ${response.code}",
                            responseSnippet = body.takeIf { it.isNotBlank() }?.take(2_000),
                        ),
                    )
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

internal fun providerErrorMessage(body: String): String? {
    if (body.isBlank()) return null
    return runCatching {
        val element = kotlinx.serialization.json.Json.parseToJsonElement(body)
        val obj = element as? kotlinx.serialization.json.JsonObject ?: return@runCatching null
        val error = obj["error"]
        when (error) {
            is kotlinx.serialization.json.JsonObject -> error["message"]?.toString()?.trim('"')
            is kotlinx.serialization.json.JsonPrimitive -> error.contentOrNull
            else -> obj["message"]?.toString()?.trim('"')
        }
    }.getOrNull() ?: body.take(240)
}

internal fun providerRequest(
    url: String,
    bodyJson: String,
    headers: Map<String, String>,
): Request = Request.Builder()
    .url(url)
    .post(bodyJson.toRequestBody(JsonMediaType))
    .header("Accept", "text/event-stream")
    .apply { headers.forEach { (name, value) -> if (value.isNotBlank()) header(name, value) } }
    .build()

internal fun bearer(token: String): String = if (token.isBlank()) "" else "Bearer $token"

internal fun safeUrl(url: String): String = runCatching { url }.getOrDefault("")

internal fun errorFromResponse(response: okhttp3.Response): ApiException {
    val body = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
    return ApiException(response.code, providerErrorMessage(body) ?: "HTTP ${response.code}", body.ifBlank { null })
}

/** Executes a model-listing request and normalises the IDs the provider returns. */
internal suspend fun fetchModelIds(client: OkHttpClient, request: Request): Result<List<String>> =
    withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val body = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                if (!response.isSuccessful) {
                    Result.failure(
                        ApiException(
                            statusCode = response.code,
                            message = providerErrorMessage(body) ?: "HTTP ${response.code}",
                            responseSnippet = body.takeIf { it.isNotBlank() }?.take(2_000),
                        ),
                    )
                } else {
                    Result.success(parseModelIds(body))
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

/**
 * Accepts the shapes used by OpenAI (`data[].id`), Gemini (`models[].name`) and
 * Anthropic (`data[].id`) so one parser covers discovery for every provider.
 */
internal fun parseModelIds(body: String): List<String> {
    if (body.isBlank()) return emptyList()
    val element = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) }.getOrNull()
        ?: return emptyList()
    val array = when (element) {
        is kotlinx.serialization.json.JsonArray -> element
        is kotlinx.serialization.json.JsonObject ->
            (element["data"] ?: element["models"]) as? kotlinx.serialization.json.JsonArray
        else -> null
    } ?: return emptyList()

    return array.mapNotNull { entry ->
        val obj = entry as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val raw = obj.stringValue("id") ?: obj.stringValue("name") ?: return@mapNotNull null
        raw.removePrefix("models/").trim().takeIf { it.isNotBlank() }
    }.distinct().sorted()
}

private fun kotlinx.serialization.json.JsonObject.stringValue(key: String): String? =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

internal fun networkClient(): OkHttpClient = NetworkClient.http

internal fun Throwable.asApiFailure(): Throwable =
    if (this is IOException) this else IOException(message, this)
