package com.aichat.app.data.shop

import com.aichat.app.BuildConfig
import com.aichat.app.core.network.NetworkClient
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Discovers the merchant's shelf through the MCP server.
 *
 * The shop is no longer read from `/catalog.json`; the app performs the MCP
 * handshake and calls the `list_products` tool. The server returns the same
 * catalog document, but it is now the merchant's machine surface that decides
 * what is on the shelf, what it costs and which lines are age-restricted.
 *
 * The basket is still priced locally for display, then re-priced and validated
 * by the Stripe test backend before a PaymentIntent is created. The MCP
 * `price_basket` tool is available for callers that need the merchant's own
 * quote.
 */
class ShopClient(
    private val http: OkHttpClient = NetworkClient.http,
    endpoint: String = BuildConfig.SHOP_MCP_URL,
    storefrontUrl: String = BuildConfig.SHOP_STOREFRONT_URL,
) {

    private val endpoint = endpoint.trim().ifBlank { BuildConfig.SHOP_MCP_URL }
    private val storefront = storefrontUrl.trim()

    /**
     * Neither the build nor Settings supplied an endpoint. Reported as a normal
     * shop error so the user is pointed at Shop connections instead of seeing a
     * bare URL parse failure.
     */
    private val unconfigured = IllegalStateException(
        "Shop is not configured. Set the storefront, MCP server and payment backend URLs in Settings → Shop → Shop connections.",
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val nextId = AtomicLong(1)
    private val initialization = Mutex()

    @Volatile
    private var initialized = false

    @Volatile
    private var protocolVersion = PROTOCOL_VERSION

    @Volatile
    private var sessionId: String? = null

    /** Fetch the complete shelf through the MCP `list_products` tool. */
    suspend fun catalog(): Result<ShopCatalog> {
        if (endpoint.isBlank()) return Result.failure(unconfigured)
        return withContext(Dispatchers.IO) {
            runCatching {
                val arguments = buildJsonObject {
                    put("in_stock_only", false)
                }
                val structured = callTool("list_products", arguments)
                json.decodeFromJsonElement(ShopCatalog.serializer(), structured)
                    .withStorefront(storefront)
            }
        }
    }

    /** Free-text discovery through the MCP `search_products` tool. */
    suspend fun searchProducts(query: String, limit: Int = 20): Result<List<ShopProduct>> {
        if (endpoint.isBlank()) return Result.failure(unconfigured)
        return withContext(Dispatchers.IO) {
            runCatching {
                val arguments = buildJsonObject {
                    put("query", query)
                    put("limit", limit.coerceIn(1, 100))
                }
                val structured = callTool("search_products", arguments)
                json.decodeFromJsonElement(ShopCatalog.serializer(), structured)
                    .withStorefront(storefront)
                    .products
            }
        }
    }

    private suspend fun callTool(name: String, arguments: JsonObject): JsonObject {
        val response = rpc(
            "tools/call",
            buildJsonObject {
                put("name", name)
                put("arguments", arguments)
            },
        )
        val result = response.jsonObject
        val structured = result["structuredContent"]?.jsonObject

        val isError = result["isError"]?.jsonPrimitive?.booleanOrNull ?: false
        if (isError) {
            val message = result["content"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("text")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.ifBlank { null }
                ?: "The merchant rejected the request."
            throw IOException(message)
        }
        return structured
            ?: throw IOException("The merchant MCP server returned no structured content.")
    }

    private suspend fun rpc(method: String, params: JsonObject?): JsonElement {
        ensureInitialized()
        val id = nextId.getAndIncrement()
        val message = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            if (params != null) put("params", params)
        }
        val raw = post(message, expectResponse = true)
        return parseResponse(raw, id)["result"]
            ?: throw IOException("The merchant MCP server returned no result.")
    }

    /**
     * One MCP handshake per client. The notification that follows initialize
     * has no response; a server that refuses it must not break discovery.
     */
    private suspend fun ensureInitialized() {
        if (initialized) return
        initialization.withLock {
            if (initialized) return
            val id = nextId.getAndIncrement()
            val message = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                put("method", "initialize")
                put(
                    "params",
                    buildJsonObject {
                        put("protocolVersion", PROTOCOL_VERSION)
                        put("capabilities", buildJsonObject {})
                        put(
                            "clientInfo",
                            buildJsonObject {
                                put("name", "helping-bee-android")
                                put("version", BuildConfig.VERSION_NAME)
                            },
                        )
                    },
                )
            }
            val raw = post(message, expectResponse = true)
            val result = parseResponse(raw, id)["result"]?.jsonObject
                ?: throw IOException("The merchant MCP server did not complete initialization.")
            protocolVersion = result["protocolVersion"]
                ?.jsonPrimitive
                ?.contentOrNull
                ?.ifBlank { null }
                ?: PROTOCOL_VERSION
            initialized = true

            runCatching {
                post(
                    buildJsonObject {
                        put("jsonrpc", "2.0")
                        put("method", "notifications/initialized")
                    },
                    expectResponse = false,
                )
            }
        }
    }

    private data class RawResponse(val body: String, val contentType: String?)

    private fun post(message: JsonObject, expectResponse: Boolean): RawResponse {
        val request = Request.Builder()
            .url(endpoint)
            .post(message.toString().toRequestBody(JSON))
            .header("Accept", "application/json, text/event-stream")
            .header("Mcp-Protocol-Version", protocolVersion)
            .apply { sessionId?.let { header("Mcp-Session-Id", it) } }
            .build()

        val response = try {
            http.newCall(request).execute()
        } catch (error: IOException) {
            throw friendly(error)
        }

        response.use {
            sessionId = it.header("Mcp-Session-Id") ?: sessionId
            val body = it.body?.string().orEmpty()

            if (!expectResponse) {
                if (it.code !in 200..299) {
                    throw IOException(
                        "The merchant MCP server rejected the initialized notification " +
                            "(HTTP ${it.code}).",
                    )
                }
                return RawResponse(body, it.header("Content-Type"))
            }

            if (!it.isSuccessful) {
                val snippet = body.trim().take(240).ifBlank { null }
                throw IOException(
                    buildString {
                        append("The merchant MCP server returned HTTP ${it.code}.")
                        if (snippet != null) append(' ').append(snippet)
                    },
                )
            }
            return RawResponse(body, it.header("Content-Type"))
        }
    }

    private fun parseResponse(raw: RawResponse, expectedId: Long): JsonObject {
        val payload = if (raw.contentType?.contains("text/event-stream", ignoreCase = true) == true) {
            raw.body.lineSequence()
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { line -> runCatching { json.parseToJsonElement(line) }.getOrNull() }
                .filterIsInstance<JsonObject>()
                .firstOrNull { it["id"]?.jsonPrimitive?.longOrNull == expectedId }
        } else {
            runCatching { json.parseToJsonElement(raw.body.trim()) }.getOrNull()
        } ?: throw IOException("The merchant MCP server sent an unreadable response.")

        val objectPayload = payload as? JsonObject
            ?: throw IOException("The merchant MCP server sent an unexpected response shape.")

        objectPayload["error"]?.let { error ->
            val message = (error as? JsonObject)
                ?.get("message")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.ifBlank { null }
                ?: "The merchant MCP server returned an error."
            throw IOException(message)
        }
        return objectPayload
    }

    private fun friendly(error: IOException): IOException {
        val text = error.message.orEmpty()
        return when {
            error is ConnectException || text.contains("Failed to connect") ->
                IOException(
                    "Could not reach the merchant MCP server at $endpoint. " +
                        "Start it with `python3 mcp_server.py` in Agentic-Commerce.",
                    error,
                )

            error is SocketTimeoutException ->
                IOException("The merchant MCP server timed out. Try again.", error)

            else -> error
        }
    }

    companion object {
        const val PROTOCOL_VERSION = "2025-06-18"
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
