package com.aichat.app.core.security

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom
import java.util.Base64

/**
 * Owns the Android Keystore master key used to encrypt credentials and the
 * SQLCipher database passphrase.
 */
class KeyStoreManager(context: Context) {
    private val appContext = context.applicationContext

    val masterKey: MasterKey by lazy {
        MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .setUserAuthenticationRequired(false)
            .build()
    }

    val prefs: EncryptedPrefs by lazy { EncryptedPrefs(appContext, masterKey) }

    fun databasePassphrase(): ByteArray {
        val encoded = prefs.getOrCreateDatabasePassphrase()
        return Base64.getDecoder().decode(encoded)
    }

    internal fun newRandomPassphrase(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().withoutPadding().encodeToString(bytes)
    }
}

/**
 * Small typed wrapper around Jetpack Security's EncryptedSharedPreferences.
 * All values are encrypted with AES-256-GCM using a Keystore-backed master key.
 */
@Suppress("DEPRECATION")
class EncryptedPrefs(
    context: Context,
    masterKey: MasterKey,
) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        FILE_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun apiKey(providerId: String): String = prefs.getString(key(providerId), null).orEmpty()

    fun setApiKey(providerId: String, value: String) {
        prefs.edit { putString(key(providerId), value) }
    }

    fun oauthToken(providerId: String): String = prefs.getString(oauthKey(providerId), null).orEmpty()

    fun setOAuthToken(providerId: String, value: String) {
        prefs.edit { putString(oauthKey(providerId), value) }
    }

    fun removeCredentials(providerId: String) {
        prefs.edit {
            remove(key(providerId))
            remove(oauthKey(providerId))
        }
    }

    fun getString(key: String): String = prefs.getString(key, null).orEmpty()

    fun contains(key: String): Boolean = prefs.contains(key)

    fun setString(key: String, value: String) {
        prefs.edit { putString(key, value) }
    }

    fun remove(key: String) {
        prefs.edit { remove(key) }
    }

    @SuppressLint("ApplySharedPref")
    fun getOrCreateDatabasePassphrase(): String {
        val existing = prefs.getString(DB_PASSPHRASE, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val generated = Base64.getEncoder().withoutPadding().encodeToString(bytes)
        // Must be durable before Room opens the database, so commit synchronously.
        prefs.edit(commit = true) { putString(DB_PASSPHRASE, generated) }
        return generated
    }

    fun clearAll() {
        prefs.edit { clear() }
    }

    private fun key(providerId: String) = "api_key_$providerId"
    private fun oauthKey(providerId: String) = "oauth_token_$providerId"

    private companion object {
        const val FILE_NAME = "secure_credentials"
        const val DB_PASSPHRASE = "db_passphrase"
    }
}
