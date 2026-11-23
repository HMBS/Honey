package com.aichat.app.data.shop

import com.aichat.app.core.network.NetworkClient
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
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

/** Small, read-only checks used by the Shop connections sheet in Settings. */
class ShopConnectionTester(
    private val http: OkHttpClient = NetworkClient.http,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun checkStorefront(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeShopBaseUrl(rawUrl)
                ?: throw IOException("Enter a valid http(s) storefront URL.")
            val body = get("$base/catalog.json", "Storefront")
            val catalog = json.decodeFromString(ShopCatalog.serializer(), body)
            val name = catalog.merchant?.name?.ifBlank { null } ?: "Storefront"
            "$name · ${catalog.products.size} products"
        }
    }

    suspend fun checkMcp(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = normalizeShopMcpUrl(rawUrl)
                ?: throw IOException("Enter a valid http(s) MCP server URL.")

            val initialize = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "initialize")
                put(
                    "params",
                    buildJsonObject {
                        put("protocolVersion", "2025-06-18")
                        put("capabilities", buildJsonObject {})
                        put(
                            "clientInfo",
                            buildJsonObject {
                                put("name", "helping-bee-settings")
                                put("version", "1.0.0")
                            },
                        )
                    },
                )
            }
            val (initResult, sessionId) = rpc(url, initialize, expectedId = 1)
            val serverInfo = initResult["serverInfo"]?.jsonObject
            val name = serverInfo?.get("name")?.jsonPrimitive?.contentOrNull
                ?.ifBlank { null } ?: "MCP server"
            val version = serverInfo?.get("version")?.jsonPrimitive?.contentOrNull
                ?.ifBlank { null }

            val listTools = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 2)
                put("method", "tools/list")
            }
            val (toolsResult, _) = rpc(url, listTools, expectedId = 2, sessionId = sessionId)
            val toolCount = toolsResult["tools"]?.jsonArray?.size

            buildString {
                append(name)
                if (version != null) append(' ').append(version)
                if (toolCount != null) append(" · $toolCount tools")
            }
        }
    }

    suspend fun checkStripe(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeShopBaseUrl(rawUrl)
                ?: throw IOException("Enter a valid http(s) Stripe backend URL.")
            val body = get("$base/health", "Stripe backend")
            val status = runCatching {
                json.parseToJsonElement(body).jsonObject["status"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            "Stripe test backend · ${status ?: "reachable"}"
        }
    }

    private fun get(url: String, label: String): String {
        val request = Request.Builder().url(url).get().build()
        val response = try {
            http.newCall(request).execute()
        } catch (error: IOException) {
            throw IOException(friendly(label, url, error), error)
        }
        response.use {
            if (!it.isSuccessful) throw IOException("$label returned HTTP ${it.code}.")
            return it.body?.string().orEmpty()
        }
    }

    private fun rpc(
        url: String,
        payload: JsonObject,
        expectedId: Long,
        sessionId: String? = null,
    ): Pair<JsonObject, String?> {
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON))
            .header("Accept", "application/json, text/event-stream")
            .header("Mcp-Protocol-Version", "2025-06-18")
            .apply { sessionId?.let { header("Mcp-Session-Id", it) } }
            .build()

        val response = try {
            http.newCall(request).execute()
        } catch (error: IOException) {
            throw IOException(friendly("MCP server", url, error), error)
        }

        response.use {
            val body = it.body?.string().orEmpty()
            if (!it.isSuccessful) throw IOException("MCP server returned HTTP ${it.code}.")
            val element = parseRpc(body, it.header("Content-Type"), expectedId)
            val objectPayload = element as? JsonObject
                ?: throw IOException("The MCP server sent an unexpected response.")
            objectPayload["error"]?.let { error ->
                val message = (error as? JsonObject)
                    ?.get("message")
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.ifBlank { null }
                    ?: "The MCP server returned an error."
                throw IOException(message)
            }
            val result = objectPayload["result"]?.jsonObject
                ?: throw IOException("The MCP server returned no result.")
            return result to it.header("Mcp-Session-Id")
        }
    }

    private fun parseRpc(body: String, contentType: String?, expectedId: Long): JsonElement? {
        if (contentType?.contains("text/event-stream", ignoreCase = true) == true) {
            return body.lineSequence()
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { line -> runCatching { json.parseToJsonElement(line) }.getOrNull() }
                .filterIsInstance<JsonObject>()
                .firstOrNull { it["id"]?.jsonPrimitive?.longOrNull == expectedId }
        }
        return runCatching { json.parseToJsonElement(body.trim()) }.getOrNull()
    }

    private fun friendly(label: String, url: String, error: IOException): String {
        val text = error.message.orEmpty()
        return when {
            error is ConnectException || text.contains("Failed to connect") ->
                "Could not reach $label at $url."

            error is UnknownHostException ->
                "Could not resolve the $label host at $url."

            error is SocketTimeoutException ->
                "$label at $url timed out."

            text.isBlank() -> "Could not reach $label at $url."
            else -> text
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
