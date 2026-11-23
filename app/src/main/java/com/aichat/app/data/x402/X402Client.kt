package com.aichat.app.data.x402

import com.aichat.app.core.network.NetworkClient
import com.aichat.app.domain.model.X402Allowance
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.web3j.utils.Numeric

/**
 * Minimal x402 v2 buyer. The resource server owns verification and settlement;
 * this client only creates the EIP-3009 authorisation, echoes the received
 * requirements verbatim, and retries the same request with PAYMENT-SIGNATURE.
 */
class X402Client(
    private val http: OkHttpClient = NetworkClient.http,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }
    private val random = SecureRandom()
    private val domainSeparators = ConcurrentHashMap<String, String>()

    suspend fun challenge(
        url: String,
        allowance: X402Allowance,
        method: String = "GET",
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): X402Result = withContext(Dispatchers.IO) {
        val response = try {
            execute(url, method, body, headers)
        } catch (t: Throwable) {
            return@withContext X402Result.Failed(t.message ?: "The paid resource could not be reached.")
        }
        response.use {
            val text = it.body?.string().orEmpty()
            if (it.code != 402) {
                return@withContext X402Result.NotPaid(it.code, text)
            }
            val header = it.header("PAYMENT-REQUIRED")
                ?: return@withContext X402Result.Failed("The server returned 402 without PAYMENT-REQUIRED.")
            val parsed = runCatching { decodeChallenge(header) }.getOrElse { error ->
                return@withContext X402Result.Failed("Could not read PAYMENT-REQUIRED: ${error.message}")
            }
            val candidates = parsed.requirementsFor(allowance.network, allowance.asset)
                .filter { (requirement, _) -> supportsEip3009(requirement) }
            if (candidates.isEmpty()) {
                return@withContext X402Result.Failed(
                    "This resource does not accept USDC on ${allowance.network}.",
                    reason = "asset_or_network_mismatch",
                )
            }
            val chosen = candidates
                .filter { (requirement, _) -> requirement.amount.toLongOrNull()?.let { amount ->
                    amount <= allowance.perTaskAtomic
                } == true }
                .minByOrNull { (requirement, _) -> requirement.amount.toLongOrNull() ?: Long.MAX_VALUE }
                ?: candidates.minByOrNull { (requirement, _) ->
                    requirement.amount.toLongOrNull() ?: Long.MAX_VALUE
                }!!
            X402Result.ChallengeReady(parsed, chosen.first, chosen.second)
        }
    }

    suspend fun pay(
        url: String,
        allowance: X402Allowance,
        signer: X402Signer,
        challenge: X402Challenge,
        requirement: X402Requirement,
        acceptedJson: JsonObject,
        method: String = "GET",
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): X402Result = withContext(Dispatchers.IO) {
        if (signer.address.isBlank()) {
            return@withContext X402Result.Failed("Connect a wallet before paying with x402.")
        }
        val acceptedPayTo = acceptedJson["payTo"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val acceptedAmount = acceptedJson["amount"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (!X402Crypto.sameAddress(acceptedPayTo, requirement.payTo) ||
            acceptedAmount != requirement.amount
        ) {
            return@withContext X402Result.Failed(
                "The accepted requirements were changed after approval.",
                reason = "authorization_mismatch",
            )
        }
        val domain = X402Domain(
            name = requirement.extra["name"]?.jsonPrimitive?.contentOrNull ?: "USDC",
            version = requirement.extra["version"]?.jsonPrimitive?.contentOrNull ?: "2",
            chainId = X402Crypto.chainIdOf(requirement.network),
            verifyingContract = requirement.asset,
        )
        verifyDomainSeparator(domain, requirement)?.let { error ->
            return@withContext X402Result.Failed(error, reason = "domain_separator_mismatch")
        }
        var requested = signer.address
        var authorization = authorizationFor(requested, requirement)
        var signature: String
        var recovered: String
        var attempts = 0
        while (true) {
            attempts++
            signature = try {
                signer.sign(domain, authorization)
            } catch (t: Throwable) {
                return@withContext X402Result.Failed(t.message ?: "The wallet did not sign the payment.")
            }
            recovered = runCatching { X402Crypto.recover(domain, authorization, signature) }
                .getOrElse { error ->
                    return@withContext X402Result.Failed("Could not recover the signer: ${error.message}")
                }
            if (X402Crypto.sameAddress(recovered, authorization.from)) break
            if (attempts >= 3) {
                return@withContext X402Result.Failed(
                    "Your wallet kept signing with $recovered, but the payment was built for " +
                        "$requested. These must be the same account.",
                    reason = "invalid_exact_evm_signature",
                    signatureMismatch = true,
                )
            }
            requested = recovered
            authorization = authorizationFor(requested, requirement)
        }

        // Reject a tampered or server-rewritten authorisation before it reaches
        // the facilitator. The displayed requirement is the only source of truth.
        if (!X402Crypto.sameAddress(authorization.to, requirement.payTo) ||
            authorization.value != requirement.amount ||
            !X402Crypto.sameAddress(requirement.asset, allowance.asset) ||
            !requirement.network.equals(allowance.network, ignoreCase = true)
        ) {
            return@withContext X402Result.Failed(
                "The payment authorisation does not match the requirements you approved.",
                reason = "authorization_mismatch",
            )
        }

        val payload = buildJsonObject {
            put("x402Version", 2)
            put("resource", challenge.resourceJson)
            put("accepted", acceptedJson)
            put(
                "payload",
                buildJsonObject {
                    put("signature", signature)
                    put(
                        "authorization",
                        buildJsonObject {
                            put("from", authorization.from)
                            put("to", authorization.to)
                            put("value", authorization.value)
                            put("validAfter", authorization.validAfter)
                            put("validBefore", authorization.validBefore)
                            put("nonce", authorization.nonce)
                        },
                    )
                },
            )
        }
        val encoded = Base64.getEncoder().encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
        val retryHeaders = headers + mapOf("PAYMENT-SIGNATURE" to encoded)
        val response = try {
            execute(url, method, body, retryHeaders)
        } catch (t: Throwable) {
            return@withContext X402Result.Failed(
                "The payment may have been sent, but the network failed before a receipt arrived. " +
                    "Check Recent activity before retrying.",
                reason = "network_error",
            )
        }
        response.use {
            val text = it.body?.string().orEmpty()
            if (it.isSuccessful) {
                val settlementHeader = it.header("PAYMENT-RESPONSE")
                    ?: return@withContext X402Result.Failed(
                        "The resource returned success without a PAYMENT-RESPONSE receipt.",
                    )
                val settlement = runCatching { decodeSettlement(settlementHeader) }
                    .getOrElse { error ->
                        return@withContext X402Result.Failed(
                            "Settlement response could not be read: ${error.message}",
                        )
                    }
                if (!settlement.success) {
                    return@withContext X402Result.Failed(
                        mapFailure(settlement.errorReason, settlement.errorMessage),
                        reason = settlement.errorReason,
                    )
                }
                return@withContext X402Result.Paid(
                    body = text,
                    settlement = settlement.copy(
                        transaction = normalizeTransaction(settlement.transaction),
                        payer = settlement.payer.ifBlank { authorization.from },
                    ),
                    authorization = authorization,
                    signer = recovered,
                    requirement = requirement,
                    acceptedJson = acceptedJson,
                    resource = challenge.payload.resource,
                )
            }
            val responseHeader = it.header("PAYMENT-RESPONSE")
            if (responseHeader != null) {
                val settlement = runCatching { decodeSettlement(responseHeader) }.getOrNull()
                if (settlement != null && !settlement.success) {
                    return@withContext X402Result.Failed(
                        mapFailure(settlement.errorReason, settlement.errorMessage),
                        reason = settlement.errorReason,
                    )
                }
            }
            X402Result.Failed(
                "Payment was not accepted (HTTP ${it.code}). $text".trim(),
                reason = "settlement_failed",
            )
        }
    }

    /**
     * The requirements' name/version are not trusted by assumption. Read the
     * token's DOMAIN_SEPARATOR() and require our computed value to match before
     * any signature is requested.
     */
    private fun verifyDomainSeparator(domain: X402Domain, requirement: X402Requirement): String? {
        val rpc = when (requirement.network) {
            "eip155:84532" -> "https://sepolia.base.org"
            "eip155:8453" -> "https://mainnet.base.org"
            else -> return "No RPC is configured for ${requirement.network}."
        }
        val expected = "0x" + Numeric.toHexStringNoPrefix(X402Crypto.domainSeparator(domain))
        val cacheKey = "${requirement.network}|${requirement.asset}|${domain.name}|${domain.version}"
        val onChain = domainSeparators[cacheKey] ?: run {
            val body = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "eth_call")
                put(
                    "params",
                    kotlinx.serialization.json.buildJsonArray {
                        add(buildJsonObject {
                            put("to", requirement.asset)
                            put("data", "0x3644e515")
                        })
                        add(kotlinx.serialization.json.JsonPrimitive("latest"))
                    },
                )
            }.toString()
            val response = runCatching {
                execute(rpc, "POST", body, mapOf("Content-Type" to "application/json"))
            }.getOrElse {
                return "Could not check the token domain: ${it.message}"
            }
            response.use {
                if (!it.isSuccessful) return "Could not check the token domain (HTTP ${it.code})."
                val text = it.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                val result = root?.get("result")?.jsonPrimitive?.contentOrNull
                    ?: return "The token domain check returned no result."
                result
            }.also { domainSeparators[cacheKey] = it }
        }
        return if (onChain.equals(expected, ignoreCase = true)) {
            null
        } else {
            "The token domain separator does not match ${domain.name}/${domain.version}. " +
                "Payment was stopped before signing."
        }
    }

    private fun supportsEip3009(requirement: X402Requirement): Boolean {
        val name = requirement.extra["name"]?.jsonPrimitive?.contentOrNull
        if (name == "GatewayWalletBatched") return false
        val methods = requirement.extra["assetTransferMethods"]?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
        return methods == null || methods.contains("eip-3009")
    }

    private fun authorizationFor(signer: String, requirement: X402Requirement): X402Authorization {
        val now = System.currentTimeMillis() / 1000L
        val nonce = ByteArray(32)
            .also(random::nextBytes)
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        return X402Authorization(
            from = signer,
            to = requirement.payTo,
            value = requirement.amount,
            validAfter = (now - 60L).toString(),
            validBefore = (now + requirement.maxTimeoutSeconds.coerceAtLeast(60).toLong()).toString(),
            nonce = "0x$nonce",
        )
    }

    private fun decodeChallenge(header: String): X402Challenge {
        val decoded = String(Base64.getDecoder().decode(header.trim()), Charsets.UTF_8)
        val root = json.parseToJsonElement(decoded).jsonObject
        val payload = json.decodeFromJsonElement(X402ChallengePayload.serializer(), root)
        val accepts = root["accepts"]?.jsonArray
            ?: throw X402Exception("PAYMENT-REQUIRED has no accepts list.")
        return X402Challenge(
            payload = payload,
            resourceJson = root["resource"]?.jsonObject ?: buildJsonObject { },
            acceptedJson = accepts.map { it.jsonObject },
        )
    }

    private fun decodeSettlement(header: String): X402Settlement {
        val decoded = String(Base64.getDecoder().decode(header.trim()), Charsets.UTF_8)
        return json.decodeFromString(X402Settlement.serializer(), decoded)
    }

    private fun normalizeTransaction(transaction: String): String {
        val clean = transaction.trim()
        if (clean.isBlank()) return ""
        return if (clean.startsWith("0x")) clean else "0x$clean"
    }

    private fun mapFailure(reason: String?, message: String?): String = when (reason) {
        "invalid_exact_evm_signature", "invalid_signature" ->
            "The approval didn't match the account. Retry and select the funded wallet."
        "invalid_exact_evm_nonce_already_used" ->
            "This payment authorisation was already used. Start a new payment."
        "invalid_exact_evm_insufficient_balance" ->
            "That wallet has no USDC on Base Sepolia. Get test USDC at https://faucet.circle.com."
        "scheme_not_found" ->
            "Payments are unavailable on this network. Check the facilitator and network settings."
        else -> message?.takeIf { it.isNotBlank() }
            ?: "The payment was rejected${reason?.let { " ($it)" } ?: ""}."
    }

    private fun execute(
        url: String,
        method: String,
        body: String?,
        headers: Map<String, String>,
    ): okhttp3.Response {
        val media = "application/json; charset=utf-8".toMediaType()
        val requestBody: RequestBody? = body?.toRequestBody(media)
        val builder = Request.Builder().url(url)
        headers.forEach { (key, value) -> builder.header(key, value) }
        if (requestBody != null) {
            builder.method(method.uppercase(), requestBody)
        } else {
            builder.method(method.uppercase(), null)
        }
        return http.newCall(builder.build()).execute()
    }
}
