package com.aichat.app.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import com.aichat.app.data.shop.ConsentJwk
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.util.Base64

/**
 * Owns the Android Keystore key that signs payment consents.
 *
 * The key is EC P-256, `PURPOSE_SIGN` only, `SHA256withECDSA`, generated inside
 * the hardware-backed keystore (StrongBox when the device has one), and marked
 * `setUserAuthenticationRequired(true)` with no validity window  -  every use
 * must be authorised. Signing therefore only succeeds inside a
 * `BiometricPrompt` flow whose `CryptoObject` wraps the very `Signature`
 * instance: a compromised call site cannot skip the prompt and mint consents,
 * because the key material never leaves the keystore and the operation itself
 * stays locked until biometric success.
 *
 * The key is invalidated if the user re-enrolls biometrics, so a biometric that
 * was removed and re-added can never sign consents made under the old one.
 */
class PaymentConsentSigner(private val context: Context) {

    /** Thrown when no usable signing key or signature could be prepared. */
    class SignerUnavailable(message: String, cause: Throwable? = null) :
        Exception(message, cause)

    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    }

    /**
     * Prepare the signature object for a biometric-gated signing operation.
     * Call this before prompting, hand it to
     * [androidx.biometric.BiometricPrompt.CryptoObject], and only call
     * [sign] from the success callback. Regenerates the key if it was
     * invalidated (biometric re-enrollment) or is missing.
     */
    fun newSignature(): Result<Signature> = runCatching {
        try {
            preparedSignature()
        } catch (first: Exception) {
            // The most likely cause is an invalidated or missing key. Rebuild
            // once; if that also fails the device genuinely cannot consent.
            try {
                deleteKey()
                generateKey()
                preparedSignature()
            } catch (second: Exception) {
                throw SignerUnavailable(
                    "The payment consent key could not be initialised.",
                    second,
                )
            }
        }
    }.recoverCatching { error ->
        if (error is SignerUnavailable) throw error
        throw SignerUnavailable(
            "The payment consent key could not be initialised.",
            error,
        )
    }

    /**
     * Complete the biometric-authorised signature over [payloadBytes]. Must be
     * called with the same [Signature] instance that was wrapped in the
     * prompt's `CryptoObject`, immediately after authentication succeeds.
     */
    fun sign(signature: Signature, payloadBytes: ByteArray): Result<ByteArray> =
        runCatching {
            signature.update(payloadBytes)
            signature.sign()
        }

    /** The signing key's public half as a JWK, for backend verification. */
    fun publicJwk(): Result<ConsentJwk> = runCatching {
        val certificate = keyStore.getCertificate(KEY_ALIAS)
            ?: throw SignerUnavailable("The payment consent key is missing.")
        val publicKey = certificate.publicKey as? ECPublicKey
            ?: throw SignerUnavailable("The payment consent key is not an EC key.")
        ConsentJwk(
            kty = "EC",
            crv = "P-256",
            x = base64UrlUnsigned(publicKey.w.affineX),
            y = base64UrlUnsigned(publicKey.w.affineY),
        )
    }

    fun hasKey(): Boolean = keyStore.containsAlias(KEY_ALIAS)

    private fun preparedSignature(): Signature {
        if (!keyStore.containsAlias(KEY_ALIAS)) generateKey()
        val entry = keyStore.getEntry(
            KEY_ALIAS,
            null,
        ) as? KeyStore.PrivateKeyEntry ?: throw SignerUnavailable(
            "The payment consent key could not be loaded.",
        )
        return Signature.getInstance(SIGNATURE_ALGORITHM).apply {
            initSign(entry.privateKey)
        }
    }

    private fun generateKey() {
        val generator = KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC,
            ANDROID_KEYSTORE,
        )
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_SIGN,
        )
            .setKeySize(256)
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            // A removed-then-re-enrolled biometric cannot sign with the old key.
            .setInvalidatedByBiometricEnrollment(true)

        // API 30+: require a biometric for every use, and don't accept the
        // device credential for this key.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG,
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            hasStrongBox()
        ) {
            generateStrongBoxKey(generator, builder)
        } else {
            generator.initialize(builder.build())
        }
        generator.generateKeyPair()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    private fun generateStrongBoxKey(
        generator: KeyPairGenerator,
        builder: KeyGenParameterSpec.Builder,
    ) {
        try {
            builder.setIsStrongBoxBacked(true)
            generator.initialize(builder.build())
        } catch (error: StrongBoxUnavailableException) {
            // StrongBox is a bonus, not a requirement  -  fall back to the TEE.
            builder.setIsStrongBoxBacked(false)
            generator.initialize(builder.build())
        }
    }

    private fun hasStrongBox(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

    private fun deleteKey() {
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "hb_payment_consent"
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
    }
}

private fun base64UrlUnsigned(value: BigInteger): String {
    val bytes = value.toByteArray()
    // Drop BigInteger's sign byte if present, then left-pad to the 32-byte
    // coordinate length required by a P-256 JWK.
    val trimmed = if (bytes.size > 32) bytes.copyOfRange(bytes.size - 32, bytes.size) else bytes
    val padded = if (trimmed.size < 32) ByteArray(32 - trimmed.size) + trimmed else trimmed
    return Base64.getUrlEncoder().withoutPadding().encodeToString(padded)
}
