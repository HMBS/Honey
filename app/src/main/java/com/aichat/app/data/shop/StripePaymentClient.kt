package com.aichat.app.data.shop

import com.aichat.app.BuildConfig
import com.aichat.app.core.network.NetworkClient
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Talks to the local Stripe test backend (tools/stripe-test-server).
 *
 * The app sends product ids and quantities only  -  never prices and never a
 * secret key. The backend re-prices the basket from the live catalog, enforces
 * the 18+ flag, and returns a test PaymentIntent client secret plus the
 * publishable key for PaymentSheet.
 */
class StripePaymentClient(
    private val http: OkHttpClient = NetworkClient.http,
    private val baseUrl: String = BuildConfig.STRIPE_BACKEND_URL,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        // Consent fields rely on defaults (alg = ES256, iss, aud…); they must
        // be on the wire, not just in the signed bytes.
        encodeDefaults = true
    }

    suspend fun createPaymentIntent(
        items: List<BasketItem>,
        ageVerified: Boolean,
        consent: PaymentConsentArtifact? = null,
    ): Result<PaymentIntentResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = baseUrl.trimEnd('/') + "/create-payment-intent"
            val payload = json.encodeToString(
                PaymentIntentRequest.serializer(),
                PaymentIntentRequest(items = items, ageVerified = ageVerified, consent = consent),
            )
            val request = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(JSON))
                .build()

            try {
                http.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = runCatching {
                            json.decodeFromString(ShopErrorEnvelope.serializer(), body).error.message
                        }.getOrNull().orEmpty().ifBlank {
                            "The Stripe test backend returned HTTP ${response.code}."
                        }
                        throw IOException(message)
                    }

                    val session = json.decodeFromString(PaymentIntentResponse.serializer(), body)
                    if (session.clientSecret.isBlank() || session.publishableKey.isBlank()) {
                        throw IOException("The Stripe backend sent an incomplete payment session.")
                    }
                    session
                }
            } catch (error: IOException) {
                throw IOException(friendlyMessage(error), error)
            }
        }
    }

    /**
     * Fetch the authoritative PaymentIntent after PaymentSheet completes. The
     * PaymentSheet callback only says "completed"; Stripe holds the final
     * status, card brand/last4 and receipt URL shown in the wallet.
     */
    suspend fun getPaymentIntent(
        paymentIntentId: String,
        clientSecret: String,
    ): Result<PaymentIntentDetailsResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!paymentIntentId.startsWith("pi_")) {
                    throw IOException("Not a Stripe PaymentIntent id.")
                }
                if (clientSecret.isBlank()) {
                    throw IOException("The payment session is missing its client secret.")
                }
                val endpoint = baseUrl.trimEnd('/') + "/payment-intent/" + paymentIntentId
                val request = Request.Builder()
                    .url(endpoint)
                    .get()
                    .header("X-Client-Secret", clientSecret)
                    .build()

                http.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = runCatching {
                            json.decodeFromString(ShopErrorEnvelope.serializer(), body).error.message
                        }.getOrNull().orEmpty().ifBlank {
                            "The Stripe test backend returned HTTP ${response.code}."
                        }
                        throw IOException(message)
                    }
                    json.decodeFromString(PaymentIntentDetailsResponse.serializer(), body)
                }
            }
        }

    private fun friendlyMessage(error: IOException): String {
        val text = error.message.orEmpty()
        return when {
            error is ConnectException || text.contains("Failed to connect") ->
                "Could not reach the Stripe test backend at $baseUrl. " +
                    "Start it with npm start in tools/stripe-test-server."

            error is SocketTimeoutException -> "The Stripe test backend timed out. Try again."
            text.isBlank() -> "Could not start Stripe."
            else -> text
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
