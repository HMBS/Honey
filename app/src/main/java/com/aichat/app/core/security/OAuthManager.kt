package com.aichat.app.core.security

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.aichat.app.BuildConfig
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.domain.model.ProviderType
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/** A completed OAuth sign-in bound to the provider that started it. */
data class OAuthSession(
    val provider: ProviderType,
    val accessToken: String,
)

/**
 * Authorization-code + PKCE OAuth entry point for Auth0 (or any OIDC provider).
 *
 * [launch] persists a random `state`, `nonce` and PKCE verifier in the encrypted
 * vault. [complete] only accepts a callback whose `state` matches that pending
 * flow, exchanges the code at the token endpoint, checks the `id_token` nonce
 * and returns a token bound to the provider that started the flow. A callback
 * that does not match a pending flow is ignored, so another app cannot inject a
 * token into the vault through the exported launcher activity.
 */
class OAuthManager(
    private val prefs: EncryptedPrefs,
    private val http: OkHttpClient = NetworkClient.http,
) {
    val isConfigured: Boolean
        get() = BuildConfig.AUTH0_DOMAIN.isNotBlank() && BuildConfig.AUTH0_CLIENT_ID.isNotBlank()

    private val json = Json { ignoreUnknownKeys = true }

    fun launch(context: Context, provider: ProviderType): Boolean {
        if (!isConfigured) return false
        val redirectUri = BuildConfig.AUTH0_REDIRECT_URI.trim()
        if (redirectUri.isBlank()) return false
        val domain = domain()
        val state = randomToken()
        val nonce = randomToken()
        val verifier = randomToken(48)
        val challenge = challengeFor(verifier)

        prefs.setString(KEY_PENDING_STATE, state)
        prefs.setString(KEY_PENDING_NONCE, nonce)
        prefs.setString(KEY_PENDING_VERIFIER, verifier)
        prefs.setString(KEY_PENDING_PROVIDER, provider.name)
        prefs.setString(KEY_PENDING_CREATED_AT, System.currentTimeMillis().toString())

        val url = "https://$domain/authorize" +
            "?response_type=code" +
            "&client_id=${BuildConfig.AUTH0_CLIENT_ID}" +
            "&redirect_uri=${encode(redirectUri)}" +
            "&scope=${encode("openid profile email offline_access")}" +
            "&state=${encode(state)}" +
            "&nonce=${encode(nonce)}" +
            "&code_challenge=${encode(challenge)}" +
            "&code_challenge_method=S256"

        return runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, url.toUri())
        }.onFailure {
            clearPending()
        }.isSuccess
    }

    suspend fun complete(intentData: Uri?): Result<OAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = intentData ?: throw IOException("The OAuth callback had no data.")
            val expected = Uri.parse(BuildConfig.AUTH0_REDIRECT_URI.trim())
            if (!uri.scheme.equals(expected.scheme, ignoreCase = true) ||
                !uri.host.equals(expected.host, ignoreCase = true)
            ) {
                throw IOException("The OAuth callback did not match the configured redirect.")
            }

            uri.getQueryParameter("error")?.let { error ->
                throw IOException(
                    uri.getQueryParameter("error_description")?.ifBlank { null } ?: error,
                )
            }

            val state = prefs.getString(KEY_PENDING_STATE)
            val nonce = prefs.getString(KEY_PENDING_NONCE)
            val verifier = prefs.getString(KEY_PENDING_VERIFIER)
            val providerName = prefs.getString(KEY_PENDING_PROVIDER)
            val createdAt = prefs.getString(KEY_PENDING_CREATED_AT).toLongOrNull() ?: 0L
            val returnedState = uri.getQueryParameter("state").orEmpty()
            if (state.isBlank() || returnedState.isBlank() ||
                !MessageDigest.isEqual(state.toByteArray(), returnedState.toByteArray())
            ) {
                throw IOException("The OAuth callback state did not match a pending sign-in.")
            }
            if (System.currentTimeMillis() - createdAt > PENDING_TTL_MS) {
                clearPending()
                throw IOException("The OAuth sign-in expired. Start again from Settings.")
            }
            val provider = ProviderType.entries.firstOrNull { it.name == providerName }
                ?: throw IOException("The OAuth sign-in lost its provider.")

            // One-time use: a replayed callback cannot reuse the verifier.
            clearPending()

            val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
                ?: throw IOException("The OAuth callback had no authorization code.")
            val token = exchangeCode(code, verifier, domain())
            if (nonce.isNotBlank() && token.idToken.isNotBlank() &&
                idTokenNonce(token.idToken) != nonce
            ) {
                throw IOException("The OAuth identity token nonce did not match.")
            }
            if (token.accessToken.isBlank()) {
                throw IOException("The OAuth provider returned no access token.")
            }
            OAuthSession(provider = provider, accessToken = token.accessToken)
        }
    }

    private fun exchangeCode(code: String, verifier: String, domain: String): TokenResponse {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", BuildConfig.AUTH0_CLIENT_ID)
            .add("code", code)
            .add("redirect_uri", BuildConfig.AUTH0_REDIRECT_URI.trim())
            .add("code_verifier", verifier)
            .build()
        val request = Request.Builder()
            .url("https://$domain/oauth/token")
            .post(form)
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val error = runCatching {
                    json.decodeFromString(TokenError.serializer(), body).errorDescription
                }.getOrNull().orEmpty()
                throw IOException(
                    error.ifBlank { "The OAuth token exchange failed (HTTP ${response.code})." },
                )
            }
            return json.decodeFromString(TokenResponse.serializer(), body)
        }
    }

    private fun idTokenNonce(idToken: String): String? = runCatching {
        val payload = idToken.split('.').getOrNull(1)
            ?: throw IllegalArgumentException("Malformed id_token.")
        val decoded = Base64.getUrlDecoder().decode(payload)
        json.parseToJsonElement(String(decoded, Charsets.UTF_8))
            .jsonObject["nonce"]
            ?.jsonPrimitive
            ?.contentOrNull
    }.getOrNull()

    private fun domain(): String = BuildConfig.AUTH0_DOMAIN
        .trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')

    private fun clearPending() {
        prefs.setString(KEY_PENDING_STATE, "")
        prefs.setString(KEY_PENDING_NONCE, "")
        prefs.setString(KEY_PENDING_VERIFIER, "")
        prefs.setString(KEY_PENDING_PROVIDER, "")
        prefs.setString(KEY_PENDING_CREATED_AT, "")
    }

    private fun randomToken(byteCount: Int = 32): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun challengeFor(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token") val accessToken: String = "",
        @SerialName("id_token") val idToken: String = "",
    )

    @Serializable
    private data class TokenError(
        val error: String = "",
        @SerialName("error_description") val errorDescription: String = "",
    )

    private companion object {
        const val PENDING_TTL_MS = 10 * 60 * 1000L
        const val KEY_PENDING_STATE = "oauth_pending_state"
        const val KEY_PENDING_NONCE = "oauth_pending_nonce"
        const val KEY_PENDING_VERIFIER = "oauth_pending_verifier"
        const val KEY_PENDING_PROVIDER = "oauth_pending_provider"
        const val KEY_PENDING_CREATED_AT = "oauth_pending_created_at"
    }
}
