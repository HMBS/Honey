package com.aichat.app.core.network

import java.io.IOException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Minimal, dependency-light SSE reader. It exposes raw `data:` payloads and
 * lets each provider decode its own event schema.
 */
class SseStreamer(private val client: OkHttpClient) {

    fun stream(request: Request): Flow<String> = callbackFlow {
        var response: Response? = null
        val call = client.newCall(request)
        try {
            response = call.execute()
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty().take(4_000)
                throw ApiException(
                    statusCode = response.code,
                    message = extractError(body) ?: "HTTP ${response.code}",
                    responseSnippet = body.ifBlank { null },
                )
            }

            val contentType = response.header("Content-Type").orEmpty()
            val body = response.body ?: throw IOException("Empty response body")
            if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                val raw = body.string().take(4_000)
                throw ApiException(response.code, extractError(raw) ?: "Provider did not return an SSE stream", raw)
            }

            val source = body.source()
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                when {
                    line.startsWith("data:") -> {
                        val data = line.removePrefix("data:").trim()
                        if (data.isNotEmpty()) {
                            if (data == "[DONE]") break
                            trySend(data)
                        }
                    }
                    line.startsWith(":") -> Unit // heartbeat / comment
                }
            }
            close()
        } catch (t: Throwable) {
            if (t is IOException && call.isCanceled()) {
                close()
            } else {
                close(t)
            }
        } finally {
            response?.close()
        }
        awaitClose {
            call.cancel()
            response?.close()
        }
    }
        .buffer(capacity = SSE_BUFFER_CAPACITY)
        .flowOn(Dispatchers.IO)

    private companion object {
        /** Bound the queue so a misbehaving endpoint cannot grow memory without limit. */
        const val SSE_BUFFER_CAPACITY = 256
    }

    private fun extractError(body: String): String? {
        if (body.isBlank()) return null
        return runCatching {
            val json = kotlinx.serialization.json.Json.parseToJsonElement(body)
            val obj = json as? kotlinx.serialization.json.JsonObject
            val error = obj?.get("error")
            when (error) {
                is kotlinx.serialization.json.JsonObject ->
                    error["message"]?.toString()?.trim('"')
                else -> null
            }
        }.getOrNull() ?: body.take(240)
    }
}
