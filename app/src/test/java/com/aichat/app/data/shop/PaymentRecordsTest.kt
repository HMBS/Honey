package com.aichat.app.data.shop

import com.aichat.app.domain.model.WalletCheckoutIntent
import com.aichat.app.domain.model.WalletPaymentIntent
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentRecordsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `backend checkout intent maps into the wallet receipt`() {
        val response = json.decodeFromString(
            PaymentIntentResponse.serializer(),
            """
            {
              "clientSecret": "pi_123_secret_x",
              "publishableKey": "pk_test_x",
              "paymentIntentId": "pi_123",
              "amount": 4600,
              "currency": "eur",
              "status": "requires_payment_method",
              "checkoutIntent": {
                "id": "ci_abc",
                "created": 1760000000,
                "merchant": "Merchant",
                "amount": 4600,
                "currency": "eur",
                "line_items": [
                  {"product_id": "barolo", "name": "Barolo", "quantity": 1,
                   "unit_price": 4600, "line_total": 4600, "age_restricted": true}
                ],
                "age_verified": true,
                "auth_method": "biometric_strong",
                "consent_verified": true,
                "consent_jti": "jti-123",
                "checkout_hash": "chk",
                "consent_hash": "sig",
                "consent_key_fingerprint": "key"
              }
            }
            """.trimIndent(),
        )

        val fallback = WalletCheckoutIntent(
            id = "ci_local",
            createdAt = 1,
            merchantName = "Local",
            amountMinor = 1,
            currency = "eur",
        )
        val mapped = requireNotNull(response.checkoutIntent).toWalletCheckoutIntent(fallback)

        assertEquals("ci_abc", mapped.id)
        assertEquals(1760000000L, mapped.createdAt)
        assertEquals("Merchant", mapped.merchantName)
        assertEquals(4600L, mapped.amountMinor)
        assertEquals(1, mapped.lineItems.size)
        assertEquals("barolo", mapped.lineItems.first().productId)
        assertEquals(4600L, mapped.lineItems.first().lineTotalMinor)
        assertEquals(1, mapped.lineItems.first().quantity)
        assertTrue(mapped.ageVerified)
        assertTrue(mapped.consentVerified)
        assertEquals("biometric_strong", mapped.authMethod)
        assertEquals("jti-123", mapped.consentJti)
        assertEquals("chk", mapped.checkoutHash)
        assertEquals("sig", mapped.consentHash)
        assertEquals("key", mapped.consentKeyFingerprint)
    }

    @Test
    fun `live payment intent keeps stripe status and card details`() {
        val details = json.decodeFromString(
            PaymentIntentDetailsResponse.serializer(),
            """
            {
              "id": "pi_123",
              "status": "succeeded",
              "amount": 4600,
              "amount_received": 4600,
              "currency": "eur",
              "created": 1760000100,
              "description": "Test order",
              "payment_method_types": ["card"],
              "payment_method": "pm_123",
              "receipt_url": "https://pay.stripe.com/receipts/x",
              "card_brand": "visa",
              "card_last4": "4242",
              "livemode": false
            }
            """.trimIndent(),
        )
        val fallback = WalletPaymentIntent(
            id = "pi_123",
            status = "succeeded",
            amountMinor = 4600,
            currency = "eur",
            createdAt = 1,
        )
        val mapped = details.toWalletPaymentIntent(fallback)

        assertEquals("succeeded", mapped.status)
        assertEquals(4600L, mapped.amountReceivedMinor)
        assertEquals("visa", mapped.cardBrand)
        assertEquals("4242", mapped.cardLast4)
        assertEquals("pm_123", mapped.paymentMethodId)
        assertEquals("https://pay.stripe.com/receipts/x", mapped.receiptUrl)
        assertFalse(mapped.liveMode)
    }

    @Test
    fun `blank backend fields fall back to the locally built checkout`() {
        val fallback = WalletCheckoutIntent(
            id = "ci_local",
            createdAt = 1760000000,
            merchantName = "Merchant",
            amountMinor = 4600,
            currency = "eur",
            ageVerified = true,
            authMethod = "none",
        )

        val mapped = CheckoutIntentResponse().toWalletCheckoutIntent(fallback)

        assertEquals(fallback, mapped)
    }
}
