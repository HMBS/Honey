package com.aichat.app.data.shop

import com.aichat.app.domain.model.WalletCheckoutIntent
import com.aichat.app.domain.model.WalletLineItem
import com.aichat.app.domain.model.WalletPaymentIntent

/**
 * Maps the backend's authoritative checkout-intent snapshot onto the wallet
 * record. Blank or missing fields fall back to the locally built intent so an
 * older backend cannot erase the receipt.
 */
fun CheckoutIntentResponse.toWalletCheckoutIntent(
    fallback: WalletCheckoutIntent,
): WalletCheckoutIntent {
    if (id.isBlank() && lineItems.isEmpty() && amount <= 0L) return fallback
    return WalletCheckoutIntent(
        id = id.ifBlank { fallback.id },
        createdAt = created.takeIf { it > 0 } ?: fallback.createdAt,
        merchantName = merchant.ifBlank { fallback.merchantName },
        amountMinor = amount.takeIf { it > 0 } ?: fallback.amountMinor,
        currency = currency.ifBlank { fallback.currency }.lowercase(),
        lineItems = if (lineItems.isNotEmpty()) {
            lineItems.map { line ->
                WalletLineItem(
                    productId = line.productId,
                    name = line.name,
                    quantity = line.quantity,
                    unitPriceMinor = line.unitPrice,
                    lineTotalMinor = line.lineTotal,
                )
            }
        } else {
            fallback.lineItems
        },
        ageVerified = ageVerified,
        authMethod = authMethod.ifBlank { fallback.authMethod },
        consentVerified = consentVerified,
        consentJti = consentJti ?: fallback.consentJti,
        checkoutHash = checkoutHash ?: fallback.checkoutHash,
        consentHash = consentHash ?: fallback.consentHash,
        consentKeyFingerprint = consentKeyFingerprint ?: fallback.consentKeyFingerprint,
    )
}

/**
 * Maps a live Stripe PaymentIntent (or the creation response) onto the wallet
 * record, preserving fallback values for fields the endpoint may omit.
 */
fun PaymentIntentDetailsResponse.toWalletPaymentIntent(
    fallback: WalletPaymentIntent,
): WalletPaymentIntent = WalletPaymentIntent(
    id = id.ifBlank { fallback.id },
    status = status.ifBlank { fallback.status },
    amountMinor = amount.takeIf { it > 0 } ?: fallback.amountMinor,
    amountReceivedMinor = amountReceived.takeIf { it > 0 } ?: fallback.amountReceivedMinor,
    currency = currency.ifBlank { fallback.currency }.lowercase(),
    createdAt = created.takeIf { it > 0 } ?: fallback.createdAt,
    description = description.ifBlank { fallback.description },
    paymentMethodTypes = paymentMethodTypes.ifEmpty { fallback.paymentMethodTypes },
    paymentMethodId = paymentMethod ?: fallback.paymentMethodId,
    cardBrand = cardBrand ?: fallback.cardBrand,
    cardLast4 = cardLast4 ?: fallback.cardLast4,
    receiptUrl = receiptUrl ?: fallback.receiptUrl,
    liveMode = livemode || fallback.liveMode,
)
