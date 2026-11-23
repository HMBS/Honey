package com.aichat.app.data.x402

import com.aichat.app.data.repository.WalletRepository
import com.aichat.app.domain.model.X402Allowance
import com.aichat.app.domain.model.X402Charge
import com.aichat.app.domain.model.X402Payment
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** A challenge that has been fetched but not signed. */
data class X402Quote(
    val url: String,
    val method: String,
    val body: String?,
    val headers: Map<String, String>,
    val challenge: X402Challenge,
    val requirement: X402Requirement,
    val acceptedJson: JsonObject,
    val amountAtomic: Long,
    val merchant: String,
    val overCap: Boolean,
    val autoApprove: Boolean,
)

/**
 * Owns the x402 rail: quote, sign, settle, and write the wallet claim. It keeps
 * no key; the signer is a wallet surface.
 */
class X402Service(
    private val wallet: WalletRepository,
    private val client: X402Client = X402Client(),
    private val signer: X402Signer = DebugX402Signer,
) {
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun quote(
        allowance: X402Allowance,
        url: String = DEMO_URL,
        method: String = "POST",
        body: String? = DEMO_BODY,
        headers: Map<String, String> = mapOf("Content-Type" to "application/json"),
    ): X402QuoteResult {
        return try {
            val result = client.challenge(url, allowance, method, body, headers)
            when (result) {
                is X402Result.ChallengeReady -> {
                    val amount = result.requirement.amount.toLongOrNull()
                        ?: return X402QuoteResult.Failed("The payment amount is not a decimal string.")
                    X402QuoteResult.Ready(
                        X402Quote(
                            url = url,
                            method = method,
                            body = body,
                            headers = headers,
                            challenge = result.challenge,
                            requirement = result.requirement,
                            acceptedJson = result.acceptedJson,
                            amountAtomic = amount,
                            merchant = merchantLabel(url),
                            overCap = amount > allowance.perTaskAtomic,
                            autoApprove = allowance.autoApproveUnderAtomic > 0L &&
                                amount <= allowance.autoApproveUnderAtomic,
                        ),
                    )
                }
                is X402Result.NotPaid -> X402QuoteResult.NotPaid
                is X402Result.Failed -> X402QuoteResult.Failed(result.message, result.reason)
                is X402Result.Paid -> X402QuoteResult.Failed("The resource did not ask for payment.")
            }
        } catch (t: Throwable) {
            X402QuoteResult.Failed(t.message ?: "Could not reach the paid resource.")
        }
    }

    /** Rebuild a signable quote from a stored consent card without re-fetching. */
    fun quoteFromCharge(charge: X402Charge): X402Quote {
        val accepted = json.parseToJsonElement(charge.acceptedJson).jsonObject
        val requirement = json.decodeFromJsonElement<X402Requirement>(accepted)
        require(requirement.amount.toLongOrNull() == charge.amountAtomic) {
            "The stored payment amount no longer matches the approved amount."
        }
        require(X402Crypto.sameAddress(requirement.payTo, charge.payee)) {
            "The stored payee no longer matches the approved wallet."
        }
        require(requirement.asset.equals(charge.asset, ignoreCase = true)) {
            "The stored asset no longer matches the approved asset."
        }
        require(requirement.network.equals(charge.network, ignoreCase = true)) {
            "The stored network no longer matches the approved network."
        }
        val resource = X402Resource(
            url = charge.resourceUrl,
            description = charge.resourceDescription,
            mimeType = charge.mimeType,
        )
        val resourceJson = buildJsonObject {
            put("url", resource.url)
            put("description", resource.description)
            put("mimeType", resource.mimeType)
        }
        val challenge = X402Challenge(
            payload = X402ChallengePayload(
                x402Version = 2,
                resource = resource,
                accepts = listOf(requirement),
            ),
            resourceJson = resourceJson,
            acceptedJson = listOf(accepted),
        )
        return X402Quote(
            url = charge.resourceUrl,
            method = charge.requestMethod,
            body = charge.requestBody,
            headers = charge.requestHeaders,
            challenge = challenge,
            requirement = requirement,
            acceptedJson = accepted,
            amountAtomic = charge.amountAtomic,
            merchant = charge.merchant,
            overCap = charge.overCap,
            autoApprove = charge.autoApprove,
        )
    }

    suspend fun settle(
        quote: X402Quote,
        allowance: X402Allowance,
        auto: Boolean,
    ): X402Result {
        val amount = quote.amountAtomic
        if (!allowance.enabled) {
            return X402Result.Failed("x402 is disabled in the wallet.", "disabled")
        }
        if (amount <= 0L) {
            return X402Result.Failed("The payment amount is not positive.", "invalid_amount")
        }
        // Hard guardrails, re-checked here so a stale or tampered quote cannot
        // bypass them even if a caller skips the UI.
        if (allowance.spentThisMonthAtomic + amount > allowance.monthlyAtomic) {
            return X402Result.Failed(
                "This payment would exceed the monthly x402 limit.",
                "monthly_cap",
            )
        }
        if (auto) {
            if (amount > allowance.perTaskAtomic) {
                return X402Result.Failed(
                    "This payment exceeds the per-task limit and needs your approval.",
                    "over_cap",
                )
            }
            if (amount > allowance.autoApproveUnderAtomic) {
                return X402Result.Failed(
                    "This payment is above the auto-approve amount and needs your approval.",
                    "approval_required",
                )
            }
        }
        if (allowance.payee.isNotBlank() &&
            !X402Crypto.sameAddress(quote.requirement.payTo, allowance.payee)
        ) {
            return X402Result.Failed(
                "The payment payee does not match the wallet allowance.",
                "payee_mismatch",
            )
        }
        if (allowance.asset.isNotBlank() &&
            !quote.requirement.asset.equals(allowance.asset, ignoreCase = true)
        ) {
            return X402Result.Failed(
                "The payment asset does not match the wallet allowance.",
                "asset_mismatch",
            )
        }
        if (allowance.network.isNotBlank() && quote.requirement.network != allowance.network) {
            return X402Result.Failed(
                "The payment network does not match the wallet allowance.",
                "network_mismatch",
            )
        }
        val result = client.pay(
            url = quote.url,
            allowance = allowance,
            signer = signer,
            challenge = quote.challenge,
            requirement = quote.requirement,
            acceptedJson = quote.acceptedJson,
            method = quote.method,
            body = quote.body,
            headers = quote.headers,
        )
        if (result is X402Result.Paid) {
            val settlement = result.settlement
            if (settlement.transaction.isBlank()) {
                return X402Result.Failed("Settlement succeeded but no transaction hash was returned.")
            }
            wallet.setX402Signer(result.signer)
            wallet.recordX402(
                X402Payment(
                    id = UUID.randomUUID().toString(),
                    merchant = quote.merchant,
                    resourceUrl = quote.url,
                    description = quote.challenge.payload.resource.description,
                    amountAtomic = quote.amountAtomic,
                    network = quote.requirement.network,
                    asset = quote.requirement.asset,
                    payee = quote.requirement.payTo,
                    signer = result.signer,
                    txHash = settlement.transaction,
                    settledAt = System.currentTimeMillis(),
                    auto = auto,
                ),
            )
        }
        return result
    }

    suspend fun revoke() {
        signer.revoke()
        wallet.revokeX402()
    }

    fun signerAddress(): String = signer.address

    private fun merchantLabel(url: String): String = runCatching {
        java.net.URI(url).host?.removePrefix("www.").orEmpty().ifBlank { url }
    }.getOrDefault(url)

    companion object {
        const val DEMO_URL = "https://x402.quicknode.com/base-sepolia"
        const val DEMO_BODY =
            """{"jsonrpc":"2.0","id":1,"method":"eth_blockNumber","params":[]}"""
        const val DEMO_TITLE = "Premium RPC data"
    }
}

sealed interface X402QuoteResult {
    data class Ready(val quote: X402Quote) : X402QuoteResult
    data object NotPaid : X402QuoteResult
    data class Failed(val message: String, val reason: String? = null) : X402QuoteResult
}
