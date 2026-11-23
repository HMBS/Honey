package com.aichat.app.ui.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.aichat.app.core.security.BiometricAuthenticator
import com.aichat.app.core.security.findFragmentActivity

@Composable
fun rememberBiometricAuthenticator(): BiometricAuthenticator? {
    val context = LocalContext.current
    return remember(context) {
        context.findFragmentActivity()?.let(::BiometricAuthenticator)
    }
}
