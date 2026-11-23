package com.aichat.app

import android.app.Application
import com.aichat.app.core.database.DatabaseFactory
import com.aichat.app.core.security.KeyStoreManager

class AiChatApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Force SQLCipher's native library to load before Room opens the database.
        runCatching { System.loadLibrary("sqlcipher") }
        container = AppContainer(this)
    }
}
