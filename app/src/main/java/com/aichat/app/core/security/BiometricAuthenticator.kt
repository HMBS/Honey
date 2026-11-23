package com.aichat.app.core.security

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricAvailability {
    AVAILABLE,
    NO_HARDWARE,
    NONE_ENROLLED,
    UNAVAILABLE,
    UNKNOWN,
}

data class BiometricStatus(
    val availability: BiometricAvailability,
    val message: String,
) {
    val isAvailable: Boolean get() = availability == BiometricAvailability.AVAILABLE
}

/**
 * Thin AndroidX Biometric wrapper used by Settings → Security and the payment
 * confirmation. The app never receives biometric data; it only receives the
 * success/failure callback from the platform.
 */
class BiometricAuthenticator(private val activity: FragmentActivity) {
    fun status(): BiometricStatus {
        val result = BiometricManager.from(activity).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK,
        )
        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus(
                BiometricAvailability.AVAILABLE,
                "Fingerprint or face unlock is available",
            )
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus(
                BiometricAvailability.NONE_ENROLLED,
                "No fingerprint or face is enrolled on this device",
            )
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus(
                BiometricAvailability.NO_HARDWARE,
                "This device does not have biometric hardware",
            )
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus(
                BiometricAvailability.UNAVAILABLE,
                "Biometric hardware is temporarily unavailable",
            )
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricStatus(
                BiometricAvailability.UNAVAILABLE,
                "A security update is required before biometrics can be used",
            )
            else -> BiometricStatus(
                BiometricAvailability.UNKNOWN,
                "Biometric authentication could not be checked",
            )
        }
    }

    fun authenticate(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        authenticateInternal(title, subtitle, crypto = null, onSuccess = onSuccess, onError = onError)
    }

    /**
     * Authenticate with a crypto operation locked to the result. Pass the
     * `Signature` the caller will complete; biometric success unlocks exactly
     * that operation, so a code path that skipped the prompt could not sign.
     */
    fun authenticate(
        title: String,
        subtitle: String,
        cryptoObject: BiometricPrompt.CryptoObject,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        authenticateInternal(
            title,
            subtitle,
            crypto = cryptoObject,
            onSuccess = onSuccess,
            onError = onError,
        )
    }

    private fun authenticateInternal(
        title: String,
        subtitle: String,
        crypto: BiometricPrompt.CryptoObject?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val message = when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED,
                        -> "Biometric authentication was cancelled."
                        else -> errString.toString().ifBlank { "Biometric authentication failed." }
                    }
                    onError(message)
                }

                override fun onAuthenticationFailed() {
                    // The prompt stays open for another attempt; no UI change.
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Cancel")
            // Crypto-backed prompts must be strong-only; weak authenticators
            // (e.g. passive face unlock without liveness) cannot unlock a key.
            .setAllowedAuthenticators(
                if (crypto != null) BiometricManager.Authenticators.BIOMETRIC_STRONG
                else BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK,
            )
            .build()
        if (crypto != null) {
            prompt.authenticate(info, crypto)
        } else {
            prompt.authenticate(info)
        }
    }

    fun enrollmentIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
}

/** Find the host FragmentActivity through Compose's context wrappers. */
fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return current as? FragmentActivity
}
