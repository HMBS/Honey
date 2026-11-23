package com.aichat.app.data.x402

import com.aichat.app.BuildConfig

/** The wallet surface. The app never persists a private key. */
interface X402Signer {
    val address: String
    suspend fun sign(domain: X402Domain, authorization: X402Authorization): String
    suspend fun revoke()
}

class X402SignerException(message: String) : Exception(message)

/**
 * Debug-only signer. The key is supplied through an adb launch extra and kept
 * in memory only. It is disabled in release builds, which ship no key path.
 */
object DebugX402Signer : X402Signer {
    @Volatile
    private var privateKey: String? = null

    @Volatile
    private var signerAddress: String = ""

    override val address: String get() = signerAddress

    fun install(privateKeyHex: String) {
        if (!BuildConfig.DEBUG) return
        val clean = privateKeyHex.trim()
        if (clean.length != 66 || !clean.startsWith("0x")) return
        runCatching {
            signerAddress = X402Crypto.addressOf(clean)
            privateKey = clean
        }
    }

    override suspend fun sign(domain: X402Domain, authorization: X402Authorization): String {
        if (!BuildConfig.DEBUG) {
            throw X402SignerException("No wallet is connected.")
        }
        val key = privateKey ?: throw X402SignerException("No wallet is connected.")
        return X402Crypto.sign(domain, authorization, key)
    }

    override suspend fun revoke() {
        privateKey = null
        signerAddress = ""
    }
}

object UnavailableX402Signer : X402Signer {
    override val address: String = ""

    override suspend fun sign(domain: X402Domain, authorization: X402Authorization): String {
        throw X402SignerException("Connect a wallet before paying with x402.")
    }

    override suspend fun revoke() = Unit
}
