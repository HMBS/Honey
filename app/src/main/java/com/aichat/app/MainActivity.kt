package com.aichat.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.aichat.app.data.x402.DebugX402Signer
import com.aichat.app.ui.navigation.AiChatApp
import com.aichat.app.ui.theme.AiChatTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Chat, API keys and payment receipts must not appear in the recents
        // thumbnail or in screenshots taken by other apps.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        container = (application as AiChatApplication).container
        handleOAuthIntent(intent)
        handleX402Intent(intent)

        setContent {
            val settings = container.settings.settings.collectAsStateWithLifecycle()
            AiChatTheme(themeMode = settings.value.themeMode) {
                AiChatApp(container = container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
        handleX402Intent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (!container.oauth.isConfigured) return
        lifecycleScope.launch {
            container.oauth.complete(data)
                .onSuccess { session ->
                    container.auth.setOAuthToken(session.provider, session.accessToken)
                }
                .onFailure { error ->
                    Toast.makeText(
                        this@MainActivity,
                        error.message?.ifBlank { null } ?: "OAuth sign-in failed.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
        }
    }

    /**
     * Debug-only settlement harness. The key arrives in memory through an adb
     * launch extra and is never written to prefs, logs, or crash reports.
     */
    private fun handleX402Intent(intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        val key = intent?.getStringExtra("x402_key") ?: return
        DebugX402Signer.install(key)
        if (DebugX402Signer.address.isNotBlank()) {
            container.wallet.setX402Signer(DebugX402Signer.address)
        }
    }
}
