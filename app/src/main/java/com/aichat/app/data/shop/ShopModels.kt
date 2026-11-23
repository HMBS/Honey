package com.aichat.app.data.shop

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Wire models for the merchant shelf served by the MCP shop endpoint.
 *
 * The shop publishes snake_case JSON; Kotlin properties are camelCase with an
 * explicit [SerialName]. Every field carries a default so a future server that
 * drops or renames an optional key degrades instead of throwing. Money is in
 * minor units (euro cents) and is VAT-inclusive, matching the shop's convention.
 */

@Serializable
data class ShopMerchant(
    val name: String = "",
    @SerialName("legal_name") val legalName: String = "",
    val address: String = "",
    val currency: String = "EUR",
    @SerialName("age_policy") val agePolicy: String = "",
    @SerialName("support_email") val supportEmail: String = "",
)

@Serializable
data class ShopProduct(
    val id: String,
    val sku: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "",
    /** Shelf price in minor units (cents), VAT included. */
    val price: Long = 0L,
    val currency: String = "EUR",
    /** Server-formatted major units, e.g. "18.50"  -  never parsed, only echoed. */
    @SerialName("price_display") val priceDisplay: String = "",
    val stock: Int = 0,
    @SerialName("in_stock") val inStock: Boolean = false,
    /** Restriction code (`alcohol_18`, `bladed_article_18`) or null when unrestricted. */
    @SerialName("age_restriction") val ageRestriction: String? = null,
    @SerialName("requires_age_verification") val requiresAgeVerification: Boolean = false,
    @SerialName("vat_rate") val vatRate: Double = 0.0,
    val url: String = "",
    val image: String = "",
    @SerialName("flavour_notes") val flavourNotes: List<String> = emptyList(),
)

@Serializable
data class ShopCatalog(
    val merchant: ShopMerchant? = null,
    val currency: String = "EUR",
    val count: Int = 0,
    val products: List<ShopProduct> = emptyList(),
)

/** One basket line sent to the Stripe test backend. */
@Serializable
data class BasketItem(val id: String, val quantity: Int)

@Serializable
data class PaymentIntentRequest(
    val items: List<BasketItem>,
    val ageVerified: Boolean,
    /** Device-signed consent; verified by the backend before Stripe is called. */
    val consent: PaymentConsentArtifact? = null,
)

/** One server-priced line returned with a checkout intent. */
@Serializable
data class CheckoutIntentLine(
    @SerialName("product_id") val productId: String = "",
    val name: String = "",
    val quantity: Int = 0,
    @SerialName("unit_price") val unitPrice: Long = 0L,
    @SerialName("line_total") val lineTotal: Long = 0L,
    @SerialName("age_restricted") val ageRestricted: Boolean = false,
)

/**
 * The backend's priced basket snapshot. It is created before Stripe and
 * returned alongside the PaymentIntent so the wallet can keep both halves of
 * the receipt: what was agreed, and what was charged.
 */
@Serializable
data class CheckoutIntentResponse(
    val id: String = "",
    val created: Long = 0L,
    val merchant: String = "",
    val amount: Long = 0L,
    val currency: String = "",
    @SerialName("line_items") val lineItems: List<CheckoutIntentLine> = emptyList(),
    @SerialName("age_verified") val ageVerified: Boolean = false,
    @SerialName("auth_method") val authMethod: String = "none",
    @SerialName("consent_verified") val consentVerified: Boolean = false,
    @SerialName("consent_jti") val consentJti: String? = null,
    @SerialName("checkout_hash") val checkoutHash: String? = null,
    @SerialName("consent_hash") val consentHash: String? = null,
    @SerialName("consent_key_fingerprint") val consentKeyFingerprint: String? = null,
)

@Serializable
data class PaymentIntentDetailsResponse(
    val id: String = "",
    val status: String = "",
    val amount: Long = 0L,
    @SerialName("amount_received") val amountReceived: Long = 0L,
    val currency: String = "",
    val created: Long = 0L,
    val description: String = "",
    @SerialName("payment_method_types") val paymentMethodTypes: List<String> = emptyList(),
    @SerialName("payment_method") val paymentMethod: String? = null,
    @SerialName("receipt_url") val receiptUrl: String? = null,
    @SerialName("card_brand") val cardBrand: String? = null,
    @SerialName("card_last4") val cardLast4: String? = null,
    val livemode: Boolean = false,
)

/** A test-mode PaymentIntent created by the local backend. */
@Serializable
data class PaymentIntentResponse(
    val clientSecret: String = "",
    val publishableKey: String = "",
    val paymentIntentId: String = "",
    val amount: Long = 0L,
    val currency: String = "eur",
    val status: String = "",
    val checkoutIntent: CheckoutIntentResponse? = null,
    val paymentIntent: PaymentIntentDetailsResponse? = null,
)

@Serializable
data class ShopErrorBody(
    val code: String = "",
    val message: String = "",
)

@Serializable
data class ShopErrorEnvelope(val error: ShopErrorBody = ShopErrorBody())

/**
 * The "anything under X?" budget, in minor units of whatever currency the
 * shelf prices in (€20 for a euro shop). One constant for the assistant copy,
 * the shortcut chip and [com.aichat.app.ui.shop.ShopUiState.underTwentyProducts].
 */
const val SHOP_BUDGET_MINOR = 2_000L

/**
 * Symbol and grouping conventions for money. English conventions, never the
 * device locale: the currency code alone decides whether it reads `€18.50`,
 * `$18.50` or `CHF 18.50`.
 */
private val MONEY_LOCALE = Locale.US

/**
 * `€18.50` from 1850. The [currency] code picks both the symbol and the
 * grouping, so a euro shop never renders dollars and the figure is identical
 * on every device.
 */
fun formatMoney(minor: Long, currency: String = "EUR"): String =
    moneyFormatter(currency)?.format(BigDecimal.valueOf(minor, 2))
        ?: "${moneyCurrencyCode(currency)} ${String.format(Locale.ROOT, "%.2f", minor / 100.0)}"

/**
 * `€20` from 2000, `€19.50` from 1950. Prompt copy reads better without a
 * trailing `.00`, so whole amounts drop the fraction.
 */
fun formatMoneyCompact(minor: Long, currency: String = "EUR"): String {
    val digits = if (minor % 100L == 0L) 0 else 2
    return moneyFormatter(currency, digits)?.format(BigDecimal.valueOf(minor, 2))
        ?: "${moneyCurrencyCode(currency)} ${String.format(Locale.ROOT, "%.${digits}f", minor / 100.0)}"
}

/** The currency a shelf's prices are in. */
fun shopCurrencyOf(products: List<ShopProduct>): String =
    products.firstOrNull()?.currency?.takeIf { it.isNotBlank() } ?: "EUR"

/** Prefer the shop's own display string, falling back to the minor-unit price. */
fun ShopProduct.moneyLabel(): String =
    if (priceDisplay.isNotBlank()) {
        moneySymbol(currency) + priceDisplay
    } else {
        formatMoney(price, currency)
    }

private fun moneyFormatter(currency: String, fractionDigits: Int = 2): NumberFormat? =
    runCatching {
        NumberFormat.getCurrencyInstance(MONEY_LOCALE).apply {
            this.currency = Currency.getInstance(moneyCurrencyCode(currency))
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
    }.getOrNull()

private fun moneyCurrencyCode(currency: String): String =
    currency.trim().uppercase(Locale.ROOT).ifBlank { "EUR" }

private fun moneySymbol(currency: String): String {
    val code = moneyCurrencyCode(currency)
    val symbol = runCatching { Currency.getInstance(code).getSymbol(MONEY_LOCALE) }.getOrNull()
    return when {
        symbol.isNullOrBlank() -> "$code "
        symbol.last().isLetter() -> "$symbol "
        else -> symbol
    }
}

/** Products this shop treats as 18+ (alcohol, bladed kitchen goods). */
val ShopProduct.isAgeRestricted: Boolean
    get() = requiresAgeVerification || ageRestriction != null
