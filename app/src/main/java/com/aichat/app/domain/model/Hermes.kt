package com.aichat.app.domain.model

/**
 * Saved Hermes Agent connection details. Secrets live in the encrypted vault;
 * the UI uses [rememberSecret] to decide whether they survive a restart.
 */
data class HermesConnection(
    val transport: String = "gateway",
    val address: String = "",
    val port: String = "22",
    val name: String = "",
    val signIn: String = "password",
    val username: String = "",
    val password: String = "",
    val token: String = "",
    val rememberSecret: Boolean = true,
    val connectionOption: String = "Default",
)
