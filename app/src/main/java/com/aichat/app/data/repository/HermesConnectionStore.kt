package com.aichat.app.data.repository

import com.aichat.app.core.security.EncryptedPrefs
import com.aichat.app.domain.model.HermesConnection

/** Persists the Hermes connection form. All values stay in the encrypted vault. */
class HermesConnectionStore(private val prefs: EncryptedPrefs) {
    fun load(): HermesConnection = HermesConnection(
        transport = prefs.getString(KEY_TRANSPORT).ifBlank { "gateway" },
        address = prefs.getString(KEY_ADDRESS),
        port = prefs.getString(KEY_PORT).ifBlank { "22" },
        name = prefs.getString(KEY_NAME),
        signIn = prefs.getString(KEY_SIGN_IN).ifBlank { "password" },
        username = prefs.getString(KEY_USERNAME),
        password = prefs.getString(KEY_PASSWORD),
        token = prefs.getString(KEY_TOKEN),
        rememberSecret = prefs.getString(KEY_REMEMBER_SECRET) != "false",
        connectionOption = prefs.getString(KEY_CONNECTION_OPTION).ifBlank { "Default" },
    )

    fun save(connection: HermesConnection): HermesConnection {
        val stored = if (connection.rememberSecret) {
            connection
        } else {
            connection.copy(password = "", token = "")
        }
        prefs.setString(KEY_TRANSPORT, stored.transport)
        prefs.setString(KEY_ADDRESS, stored.address)
        prefs.setString(KEY_PORT, stored.port)
        prefs.setString(KEY_NAME, stored.name)
        prefs.setString(KEY_SIGN_IN, stored.signIn)
        prefs.setString(KEY_USERNAME, stored.username)
        prefs.setString(KEY_PASSWORD, stored.password)
        prefs.setString(KEY_TOKEN, stored.token)
        prefs.setString(KEY_REMEMBER_SECRET, stored.rememberSecret.toString())
        prefs.setString(KEY_CONNECTION_OPTION, stored.connectionOption)
        return stored
    }

    private companion object {
        const val KEY_TRANSPORT = "hermes_transport"
        const val KEY_ADDRESS = "hermes_address"
        const val KEY_PORT = "hermes_port"
        const val KEY_NAME = "hermes_name"
        const val KEY_SIGN_IN = "hermes_sign_in"
        const val KEY_USERNAME = "hermes_username"
        const val KEY_PASSWORD = "hermes_password"
        const val KEY_TOKEN = "hermes_token"
        const val KEY_REMEMBER_SECRET = "hermes_remember_secret"
        const val KEY_CONNECTION_OPTION = "hermes_connection_option"
    }
}
