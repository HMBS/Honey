package com.aichat.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Local, non-sensitive wallet state used by the Wallet POC.
 *
 * Only the card brand, last four digits, expiry and cardholder name are kept.
 * The full PAN and CVC never leave [com.aichat.app.ui.wallet.AddCardSheet].
 */
@Serializable
data class WalletCard(
    val id: String,
    val brand: String,
    val last4: String,
    val expiry: String,
    val cardholder: String,
    val isDefault: Boolean = false,
)

/** A simulated Open Banking connection. No bank credentials are stored. */
@Serializable
data class BankConnection(
    val bankName: String,
    val accountMask: String,
    val connectedAt: Long = 0L,
)

@Serializable
data class WalletSettings(
    val monthlyLimitMinor: Long = 20_000L,
    val perPurchaseLimitMinor: Long = 1_000L,
    val requireBiometrics: Boolean = false,
    val frozen: Boolean = false,
    /** False until the user has explicitly changed the biometrics toggle. */
    val biometricsConfigured: Boolean = false,
)

/** One priced line in a checkout intent, in minor currency units. */
@Serializable
data class WalletLineItem(
    val productId: String,
    val name: String,
    val quantity: Int,
    val unitPriceMinor: Long,
    val lineTotalMinor: Long,
)

/**
 * The pre-Stripe checkout record: what the user agreed to buy, at what price,
 * with which authorization. The backend returns the authoritative copy after
 * re-pricing the basket, and the app keeps it as part of the wallet receipt.
 */
@Serializable
data class WalletCheckoutIntent(
    val id: String,
    /** Epoch seconds, matching Stripe's timestamp convention. */
    val createdAt: Long,
    val merchantName: String,
    val amountMinor: Long,
    val currency: String,
    val lineItems: List<WalletLineItem> = emptyList(),
    val ageVerified: Boolean = false,
    /** `biometric_strong` when a device-signed consent was used, `none` otherwise. */
    val authMethod: String = WALLET_AUTH_NONE,
    val consentVerified: Boolean = false,
    val consentJti: String? = null,
    val checkoutHash: String? = null,
    val consentHash: String? = null,
    val consentKeyFingerprint: String? = null,
)

/** The Stripe PaymentIntent snapshot shown in the wallet receipt. */
@Serializable
data class WalletPaymentIntent(
    val id: String,
    val status: String,
    val amountMinor: Long,
    val amountReceivedMinor: Long = 0L,
    val currency: String,
    /** Epoch seconds, as returned by Stripe. */
    val createdAt: Long,
    val description: String = "",
    val paymentMethodTypes: List<String> = emptyList(),
    val paymentMethodId: String? = null,
    val cardBrand: String? = null,
    val cardLast4: String? = null,
    val receiptUrl: String? = null,
    val liveMode: Boolean = false,
)

/** A completed test payment kept on-device for the wallet's Recent activity. */
@Serializable
data class WalletPayment(
    val id: String,
    /** Epoch milliseconds, when the app recorded the receipt. */
    val recordedAt: Long,
    val checkoutIntent: WalletCheckoutIntent,
    val paymentIntent: WalletPaymentIntent,
) {
    val amountMinor: Long get() = paymentIntent.amountMinor
    val currency: String get() = paymentIntent.currency
    val status: String get() = paymentIntent.status
}

const val WALLET_AUTH_BIOMETRIC_STRONG = "biometric_strong"
const val WALLET_AUTH_NONE = "none"

@Serializable
data class WalletState(
    val cards: List<WalletCard> = emptyList(),
    val bank: BankConnection? = null,
    val settings: WalletSettings = WalletSettings(),
    /** Minor units spent through the demo wallet in [spendMonthKey]. */
    val spentThisMonthMinor: Long = 0L,
    /** `YYYY-MM`; a new month silently resets the spent counter. */
    val spendMonthKey: String = "",
    /** Newest first; capped by [WalletRepository]. */
    val payments: List<WalletPayment> = emptyList(),
    /** HTTP 402 agent-payment rail, separate from the EUR wallet fields above. */
    val x402: X402Allowance = X402Allowance(),
    /** Newest first; settled x402 claims shown in Recent activity. */
    val x402Payments: List<X402Payment> = emptyList(),
)
