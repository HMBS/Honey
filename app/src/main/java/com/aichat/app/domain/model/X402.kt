package com.aichat.app.domain.model

import kotlinx.serialization.Serializable

/**
 * x402 is a separate rail from the EUR wallet. All amounts stay in USDC atomic
 * units (6 decimals) until they are rendered.
 */
@Serializable
data class X402Allowance(
    val enabled: Boolean = false,
    val network: String = "eip155:84532",
    val asset: String = "0x036CbD53842c5426634e7929541eC2318f3dCF7e",
    val payee: String = "",
    /** Recovered signer address, never a connected-account hint. */
    val signer: String = "",
    val perTaskAtomic: Long = 300_000L,
    val monthlyAtomic: Long = 10_000_000L,
    val spentThisMonthAtomic: Long = 0L,
    val autoApproveUnderAtomic: Long = 100_000L,
    val monthKey: String = "",
)

@Serializable
data class X402Payment(
    val id: String,
    val merchant: String,
    val resourceUrl: String,
    val description: String = "",
    val amountAtomic: Long,
    val network: String,
    val asset: String,
    val payee: String,
    val signer: String,
    val txHash: String,
    val settledAt: Long,
    val auto: Boolean,
)

@Serializable
data class X402Charge(
    val resourceUrl: String,
    val resourceDescription: String,
    val mimeType: String,
    /** The accepted requirements exactly as received, so verification gets the same object. */
    val acceptedJson: String,
    val merchant: String,
    val amountAtomic: Long,
    val payee: String,
    val asset: String,
    val network: String,
    val maxTimeoutSeconds: Int,
    val requestMethod: String = "POST",
    val requestBody: String? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val overCap: Boolean,
    val autoApprove: Boolean,
    val createdAt: Long,
    val status: String = X402_CHARGE_PENDING,
    val receipt: X402Payment? = null,
    val error: String? = null,
)

const val X402_CHARGE_PENDING = "pending"
const val X402_CHARGE_PAID = "paid"
const val X402_CHARGE_FAILED = "failed"

const val X402_USDC_DECIMALS = 6

/** 1:1 display conversion used by the demo wallet summary, never on the wire. */
fun x402EurMinor(amountAtomic: Long): Long = amountAtomic / 10_000L

fun formatUsdc(amountAtomic: Long, decimals: Int = X402_USDC_DECIMALS): String {
    if (decimals <= 0) return amountAtomic.toString()
    val unit = pow10(decimals)
    val whole = amountAtomic / unit
    val fraction = (amountAtomic % unit).toString().padStart(decimals, '0').trimEnd('0')
    return if (fraction.isEmpty()) "$whole" else "$whole.$fraction"
}

/** USDC is dollar-pegged, so wallet UI shows the same value with a dollar symbol. */
fun formatUsd(amountAtomic: Long): String = "$" + formatUsdc(amountAtomic)

private fun pow10(exponent: Int): Long {
    var value = 1L
    repeat(exponent) { value *= 10L }
    return value
}
