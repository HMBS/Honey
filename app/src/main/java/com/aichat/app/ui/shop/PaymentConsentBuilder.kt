package com.aichat.app.ui.shop

import com.aichat.app.data.shop.ConsentLineItem
import com.aichat.app.data.shop.PAYMENT_CONSENT_TTL_SECONDS
import com.aichat.app.data.shop.PaymentConsentPayload
import java.security.MessageDigest
import java.util.Base64

/**
 * Builds the canonical payment-consent payload from the live basket
 * ([ShopUiState]). Lives in the shop UI layer because it reads the basket
 * state machine; the wire models and canonical encoding live in data/shop.
 *
 * The total is the app's estimate  -  the backend re-prices from its own catalog
 * and refuses to proceed unless the two agree, so a stale shelf price can
 * never be charged.
 */
fun buildPaymentConsentPayload(
    state: ShopUiState,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000,
): PaymentConsentPayload {
    val lines = state.basketLines.map(::consentLineOf)
    return PaymentConsentPayload(
        iat = nowEpochSeconds,
        exp = nowEpochSeconds + PAYMENT_CONSENT_TTL_SECONDS,
        checkoutHash = checkoutHash(lines),
        merchantId = state.merchant.name.ifBlank { "Merchant" }
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-'),
        merchantName = state.merchant.name.ifBlank { "Merchant" },
        amount = lines.sumOf { it.lineTotalMinor },
        currency = state.merchant.currency.uppercase(),
        lineItems = lines,
        ageVerified = state.ageConfirmed,
    )
}

/** Deterministic per-line view of a basket for the consent payload. */
private fun consentLineOf(line: BasketLine) = ConsentLineItem(
    productId = line.product.id,
    name = line.product.name,
    quantity = line.quantity,
    unitPriceMinor = line.product.price,
    lineTotalMinor = line.lineTotal,
)

/** Stable per-line binding used by both app and backend: `id:qty` per line. */
private fun checkoutHash(lines: List<ConsentLineItem>): String {
    val digest = MessageDigest.getInstance("SHA-256")
    lines.sortedBy { it.productId }.forEach { line ->
        digest.update("${line.productId}:${line.quantity}\n".encodeToByteArray())
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest())
}
