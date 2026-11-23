package com.aichat.app.data.provider

import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.core.network.SseStreamer
import com.aichat.app.domain.model.ChatRequest
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.StreamEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private data class HermesEndpoint(
    val baseUrl: String,
    val apiKey: String,
)

/**
 * Hermes Agent exposes an OpenAI-compatible API at /v1. The dashboard can be
 * protected by a username/password login; after that login the app asks the
 * dashboard to reveal the API-server port and key, then talks to the API
 * server. `/api/env` only returns redacted previews, so the real key comes
 * from `/api/env/reveal` (loopback dashboards require the SPA's session token
 * for it; gated dashboards accept the login cookie).
 */
class HermesClient(
    private val sse: SseStreamer,
) : ProviderClient {
    override val provider: ProviderType = ProviderType.HERMES

    private val cookieStore = mutableListOf<Cookie>()
    /** Cached API-server endpoint for password sign-in: (fingerprint, discoveredAt, endpoint). */
    private var discovered: Triple<String, Long, HermesEndpoint>? = null

    /** Loopback dashboards inject this into the SPA; gated dashboards use the login cookie. */
    private var cachedSpaToken: String? = null

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(cookieStore) {
                cookies.forEach { fresh ->
                    cookieStore.removeAll { old ->
                        old.name == fresh.name &&
                            old.domain == fresh.domain &&
                            old.path == fresh.path
                    }
                    cookieStore.add(fresh)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            synchronized(cookieStore) { cookieStore.filter { it.matches(url) } }
    }

    private val http: OkHttpClient = NetworkClient.http.newBuilder()
        .cookieJar(cookieJar)
        .followRedirects(false)
        .build()

    private val streaming: OkHttpClient = NetworkClient.streaming.newBuilder()
        .cookieJar(cookieJar)
        .followRedirects(false)
        .build()

    private val streamer = SseStreamer(streaming)

    override fun stream(config: ProviderConfig, request: ChatRequest): Flow<StreamEvent> = flow {
        val endpoint = endpoint(config)
        streamer.stream(
            providerRequest(
                url = "${endpoint.baseUrl}/chat/completions",
                bodyJson = OpenAiProtocol.requestBody(request),
                headers = authHeaders(endpoint.apiKey),
            ),
        ).collect { data ->
            OpenAiProtocol.parse(data).forEach { emit(it) }
        }
    }.catch { error ->
        if (error is ApiException && error.statusCode in 301..302) {
            throw ApiException(
                statusCode = 401,
                message = "Hermes session expired. Reconnect Hermes Agent in Settings.",
            )
        }
        throw error
    }

    override suspend fun validate(config: ProviderConfig): Result<Unit> = runCatching {
        val endpoint = endpoint(config)
        fetchModelIds(http, modelsRequest(endpoint)).getOrThrow()
        Unit
    }

    override suspend fun listModels(config: ProviderConfig): Result<List<String>> = runCatching {
        val endpoint = endpoint(config)
        fetchModelIds(http, modelsRequest(endpoint)).getOrThrow()
    }

    private fun isPasswordLogin(config: ProviderConfig): Boolean =
        config.organization.isNotBlank()

    private suspend fun endpoint(config: ProviderConfig): HermesEndpoint {
        if (!isPasswordLogin(config)) {
            return HermesEndpoint(
                baseUrl = config.baseUrl.normalizedBase(),
                apiKey = config.effectiveToken,
            )
        }
        // Discovery costs a login plus a few dashboard calls, so keep the
        // resolved endpoint until the connection details change or it ages out
        // (a rotated API key or a restarted dashboard invalidates it).
        val fingerprint = "${config.baseUrl}|${config.organization}|${config.effectiveToken}"
        discovered?.takeIf { (key, at, _) ->
            key == fingerprint && System.currentTimeMillis() - at < DISCOVERY_TTL_MS
        }?.let { return it.third }
        login(config)
        val resolved = discoverApiServer(config)
        discovered = Triple(fingerprint, System.currentTimeMillis(), resolved)
        return resolved
    }

    private suspend fun login(config: ProviderConfig) = withContext(Dispatchers.IO) {
        val base = config.baseUrl.normalizedBase().toHttpUrlOrNull()
            ?: throw ApiException(400, "Enter a valid Hermes gateway address.")
        val origin = "${base.scheme}://${base.host}:${base.port}"
        val body = buildJsonObject {
            put("provider", "basic")
            put("username", config.organization)
            put("password", config.effectiveToken)
            put("next", "")
        }.toString()
        val request = Request.Builder()
            .url("$origin/auth/password-login")
            .post(body.toRequestBody(JsonMediaType))
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val text = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                throw ApiException(
                    statusCode = response.code,
                    message = if (response.code == 401) {
                        "Hermes username or password was rejected."
                    } else {
                        "Hermes sign-in failed (${response.code})."
                    },
                    responseSnippet = text.takeIf { it.isNotBlank() }?.take(1_000),
                )
            }
            if (synchronized(cookieStore) { cookieStore.isEmpty() }) {
                throw ApiException(
                    statusCode = response.code,
                    message = "Hermes sign-in succeeded but no session cookie was returned.",
                )
            }
        }
    }

    /**
     * The dashboard holds the API-server settings. `/api/env` only returns
     * redacted previews, so the real key (and the port, when it lives in
     * `.env`) comes from `/api/env/reveal`. Keep them in memory only.
     */
    private suspend fun discoverApiServer(config: ProviderConfig): HermesEndpoint =
        withContext(Dispatchers.IO) {
            val base = config.baseUrl.normalizedBase().toHttpUrlOrNull()
                ?: throw ApiException(400, "Enter a valid Hermes gateway address.")
            val origin = "${base.scheme}://${base.host}:${base.port}"

            val previews = readEnvPreviews(origin)
            val key = revealEnv(origin, "API_SERVER_KEY") ?: flatEnv(previews, "API_SERVER_KEY")
            if (key.isNullOrBlank() || key == "null") {
                throw ApiException(
                    statusCode = 400,
                    message = "Hermes has no API server key. On the Hermes host set API_SERVER_ENABLED=true and API_SERVER_KEY in ~/.hermes/.env, then restart the gateway. You can also paste the key in Settings > Agents > Hermes > Token.",
                )
            }

            val host = revealEnv(origin, "API_SERVER_HOST") ?: flatEnv(previews, "API_SERVER_HOST")
            if (host != null && isLoopbackHost(host) && !isLoopbackHost(base.host)) {
                throw ApiException(
                    statusCode = 400,
                    message = "Hermes API server is bound to $host, so this device cannot reach it. Set API_SERVER_HOST=0.0.0.0 in ~/.hermes/.env and restart the gateway.",
                )
            }

            val port = (revealEnv(origin, "API_SERVER_PORT") ?: flatEnv(previews, "API_SERVER_PORT"))
                ?.toIntOrNull()
                ?: 8642
            HermesEndpoint(
                baseUrl = "${base.scheme}://${base.host}:$port/v1",
                apiKey = key,
            )
        }

    /** Older Hermes releases returned a flat `{NAME: "value"}` map; the current one returns per-key objects. */
    private fun flatEnv(previews: Map<String, String>, key: String): String? =
        previews[key]?.takeUnless(::isRedactedPreview)

    private fun isRedactedPreview(value: String): Boolean =
        value.startsWith("«redacted") || value == "***" || Regex("""\w{4}\.\.\.\w{4}""").matches(value)

    private fun isLoopbackHost(host: String): Boolean =
        host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "[::1]"

    private fun readEnvPreviews(origin: String): Map<String, String> {
        val request = Request.Builder()
            .url("$origin/api/env")
            .get()
            .header("Accept", "application/json")
            .apply { spaToken(origin)?.let { header("X-Hermes-Session-Token", it) } }
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ApiException(
                    statusCode = response.code,
                    message = "Could not read the Hermes API settings (${response.code}).",
                )
            }
            val body = response.body?.string().orEmpty()
            val env = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrElse {
                throw ApiException(502, "Hermes returned an unreadable API settings response.")
            }
            return env.mapNotNull { (name, value) ->
                (value as? JsonPrimitive)?.contentOrNull?.let { name to it }
            }.toMap()
        }
    }

    /** POST /api/env/reveal returns the real value for one variable. */
    private fun revealEnv(origin: String, key: String): String? {
        val (status, value) = revealOnce(origin, key)
        // A restarted dashboard rotates its SPA token; refresh and try once more.
        if (status == 401) {
            cachedSpaToken = null
            return revealOnce(origin, key).second
        }
        return value
    }

    private fun revealOnce(origin: String, key: String): Pair<Int, String?> {
        val body = buildJsonObject { put("key", key) }.toString()
        val builder = Request.Builder()
            .url("$origin/api/env/reveal")
            .post(body.toRequestBody(JsonMediaType))
            .header("Accept", "application/json")
        spaToken(origin)?.let { builder.header("X-Hermes-Session-Token", it) }
        http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return response.code to null
            val json = runCatching {
                Json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
            }.getOrNull() ?: return response.code to null
            val value = (json["value"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() && it != "null" }
            return response.code to value
        }
    }

    /**
     * A loopback dashboard injects its ephemeral session token into the SPA
     * (`window.__HERMES_SESSION_TOKEN__`). A gated dashboard withholds it and
     * authenticates the reveal with the login cookie instead.
     */
    private fun spaToken(origin: String): String? {
        cachedSpaToken?.let { return it }
        val request = Request.Builder()
            .url("$origin/")
            .get()
            .header("Accept", "text/html")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val html = response.body?.string().orEmpty()
            val token = SESSION_TOKEN_PATTERN.find(html)?.groupValues?.getOrNull(1)
                ?.takeIf { it.isNotBlank() }
            if (token != null) cachedSpaToken = token
            return token
        }
    }

    private fun modelsRequest(endpoint: HermesEndpoint): Request =
        Request.Builder()
            .url("${endpoint.baseUrl}/models")
            .get()
            .header("Accept", "application/json")
            .apply {
                authHeaders(endpoint.apiKey).forEach { (name, value) -> header(name, value) }
            }
            .build()

    private fun authHeaders(apiKey: String): Map<String, String> =
        apiKey.takeIf { it.isNotBlank() }
            ?.let { mapOf("Authorization" to bearer(it)) }
            ?: emptyMap()

    private companion object {
        /** Injected into the dashboard SPA for loopback installs. */
        val SESSION_TOKEN_PATTERN = Regex("""__HERMES_SESSION_TOKEN__\s*=\s*"([^"]+)"""")

        const val DISCOVERY_TTL_MS = 10 * 60 * 1000L
    }
}
