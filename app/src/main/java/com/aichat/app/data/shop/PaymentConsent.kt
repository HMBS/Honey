package com.aichat.app.data.shop

import java.util.Base64
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The device-signed payment consent that gates a Stripe test checkout.
 *
 * This is an AP2-style consent receipt, not an AP2-compliant mandate: it is
 * signed by a biometric-gated Android Keystore key that only this backend
 * trusts, and Stripe itself never verifies it. It binds the exact basket the
 * user biometrically approved to the PaymentIntent the backend creates, so the
 * backend can refuse to charge anything the user did not sign for.
 *
 * Flow: the shop layer builds the canonical payload bytes (see
 * `buildPaymentConsentPayload` in ui/shop), the user authenticates with
 * [androidx.biometric.BiometricPrompt.CryptoObject] wrapping a `Signature`
 * over those bytes, and the resulting [PaymentConsentArtifact] travels with
 * the basket to `/create-payment-intent`, where the signature is verified
 * before Stripe is called.
 */

/** Consent TTL in seconds  -  short on purpose; the payment happens immediately. */
const val PAYMENT_CONSENT_TTL_SECONDS = 300L

@Serializable
data class ConsentLineItem(
    @SerialName("product_id") val productId: String,
    val name: String,
    val quantity: Int,
    /** Unit price in minor units, as the shelf priced it when consented. */
    @SerialName("unit_price_minor") val unitPriceMinor: Long,
    @SerialName("line_total_minor") val lineTotalMinor: Long,
)

/**
 * The payload that is actually signed. Property order is the canonical wire
 * order  -  [canonicalBytes] serialises without spaces and the backend verifies
 * the signature over these exact bytes.
 */
@Serializable
data class PaymentConsentPayload(
    /** Who signed: the app. The backend is the only trusted audience. */
    val iss: String = "helping-bee-android",
    val aud: String = "aichat-stripe-test",
    val sub: String = "device-key",
    /** One-time nonce; the backend refuses to see the same jti twice. */
    val jti: String = UUID.randomUUID().toString(),
    val iat: Long,
    val exp: Long,
    @SerialName("auth_method") val authMethod: String = "biometric_strong",
    @SerialName("checkout_hash") val checkoutHash: String,
    @SerialName("merchant_id") val merchantId: String,
    @SerialName("merchant_name") val merchantName: String,
    val amount: Long,
    val currency: String,
    @SerialName("line_items") val lineItems: List<ConsentLineItem>,
    @SerialName("age_verified") val ageVerified: Boolean,
)

/**
 * What the app sends to the backend after a successful biometric signature.
 * `payloadBase64` carries the exact signed bytes; `payload` is the parsed view
 * the backend cross-checks against its own re-priced basket.
 */
@Serializable
data class PaymentConsentArtifact(
    val alg: String = "ES256",
    val payload: PaymentConsentPayload,
    @SerialName("payload_base64") val payloadBase64: String,
    /** Raw ECDSA signature (DER, as Android Keystore emits), base64url. */
    val signature: String,
    /** The signing key's public half so the backend can verify and register it. */
    val jwk: ConsentJwk,
)

@Serializable
data class ConsentJwk(
    val kty: String,
    val crv: String,
    /** base64url, unpadded. */
    val x: String,
    /** base64url, unpadded. */
    val y: String,
)

private val consentJson = Json { encodeDefaults = true }

/** Canonical JSON for the payload  -  the exact bytes that get signed. */
fun PaymentConsentPayload.canonicalBytes(): ByteArray =
    consentJson.encodeToString(PaymentConsentPayload.serializer(), this).encodeToByteArray()

/** base64url without padding  -  matches what the backend decodes. */
fun ByteArray.base64Url(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(this)
