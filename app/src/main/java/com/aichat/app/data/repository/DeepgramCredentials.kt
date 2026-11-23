package com.aichat.app.data.repository

import com.aichat.app.core.security.EncryptedPrefs

/**
 * Deepgram is a speech-only provider, so its key lives outside the chat
 * [com.aichat.app.domain.model.ProviderType] list but in the same encrypted
 * vault as every model-provider key.
 */
class DeepgramCredentials(private val securePrefs: EncryptedPrefs) {
    fun apiKey(): String = securePrefs.apiKey(KEY_ID)

    fun save(apiKey: String) {
        securePrefs.setApiKey(KEY_ID, apiKey.trim())
    }

    fun clear() {
        securePrefs.removeCredentials(KEY_ID)
    }

    fun isConfigured(): Boolean = apiKey().isNotBlank()

    private companion object {
        const val KEY_ID = "DEEPGRAM"
    }
}
