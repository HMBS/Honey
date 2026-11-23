package com.aichat.app.core.network

import com.aichat.app.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor

object NetworkClient {
    private val logging = HttpLoggingInterceptor().apply {
        // BASIC never logs headers (and therefore never logs API keys).
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
    }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request()
            chain.proceed(
                request.newBuilder()
                    .header("User-Agent", "AI-Chat-Android/${BuildConfig.VERSION_NAME}")
                    // Never overwrite a provider-specific Accept header (SSE streams).
                    .apply { if (request.header("Accept") == null) header("Accept", "application/json") }
                    .build(),
            )
        }
        .addInterceptor(logging)
        .build()

    /** Streaming calls must never time out while tokens are being generated. */
    val streaming: OkHttpClient = http.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        // A chat completion is expensive; never silently replay it after a socket failure.
        .retryOnConnectionFailure(false)
        .build()
}

class ApiException(
    val statusCode: Int,
    override val message: String,
    val responseSnippet: String? = null,
) : IOException(message)

fun Throwable.toUserMessage(): String = when (this) {
    is ApiException -> when (statusCode) {
        401, 403 -> "Authentication failed. Check the API key and try again."
        404 -> "Endpoint not found. Verify the base URL, model, or deployment name."
        429 -> "Rate limit or quota reached. Wait a moment and retry."
        in 500..599 -> "The provider is temporarily unavailable ($statusCode). Try again shortly."
        else -> message
    }
    is java.net.UnknownHostException -> "No connection to the provider. Check your network and base URL."
    is java.net.SocketTimeoutException -> "The request timed out. Try again."
    else -> message.orEmpty().ifBlank { "Something went wrong." }
}
