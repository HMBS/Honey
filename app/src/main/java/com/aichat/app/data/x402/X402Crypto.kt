package com.aichat.app.data.x402

import com.aichat.app.domain.model.X402Allowance
import java.math.BigInteger
import org.web3j.crypto.ECKeyPair
import org.web3j.crypto.Hash
import org.web3j.crypto.Keys
import org.web3j.crypto.Sign
import org.web3j.utils.Numeric

data class X402Domain(
    val name: String,
    val version: String,
    val chainId: Long,
    val verifyingContract: String,
)

data class X402Authorization(
    val from: String,
    val to: String,
    val value: String,
    val validAfter: String,
    val validBefore: String,
    val nonce: String,
)

/**
 * EIP-712 TransferWithAuthorization signing and recovery. The app never stores
 * a private key; this object is only a pure transformation used by the signer
 * implementations and by the integration tests.
 */
object X402Crypto {

    private val DOMAIN_TYPEHASH = Hash.sha3(
        "EIP712Domain(string name,string version,uint256 chainId,address verifyingContract)"
            .toByteArray(Charsets.UTF_8),
    )
    private val TRANSFER_TYPEHASH = Hash.sha3(
        ("TransferWithAuthorization(address from,address to,uint256 value," +
            "uint256 validAfter,uint256 validBefore,bytes32 nonce)")
            .toByteArray(Charsets.UTF_8),
    )
    val BASE_SEPOLIA_USDC = "0x036CbD53842c5426634e7929541eC2318f3dCF7e"
    val BASE_SEPOLIA_DOMAIN_SEPARATOR =
        "0x71f17a3b2ff373b803d70a5a07c046c1a2bc8e89c09ef722fcb047abe94c9818"

    fun domainFor(allowance: X402Allowance): X402Domain = X402Domain(
        name = "USDC",
        version = "2",
        chainId = chainIdOf(allowance.network),
        verifyingContract = allowance.asset,
    )

    fun chainIdOf(network: String): Long {
        val raw = network.substringAfter("eip155:", "")
        return raw.toLongOrNull() ?: 84532L
    }

    fun domainSeparator(domain: X402Domain): ByteArray {
        val nameHash = Hash.sha3(domain.name.toByteArray(Charsets.UTF_8))
        val versionHash = Hash.sha3(domain.version.toByteArray(Charsets.UTF_8))
        return Hash.sha3(
            concat(
                DOMAIN_TYPEHASH,
                nameHash,
                versionHash,
                uint256(BigInteger.valueOf(domain.chainId)),
                addressWord(domain.verifyingContract),
            ),
        )
    }

    fun structHash(authorization: X402Authorization): ByteArray = Hash.sha3(
        concat(
            TRANSFER_TYPEHASH,
            addressWord(authorization.from),
            addressWord(authorization.to),
            uint256(BigInteger(authorization.value)),
            uint256(BigInteger(authorization.validAfter)),
            uint256(BigInteger(authorization.validBefore)),
            bytes32(authorization.nonce),
        ),
    )

    fun digest(domain: X402Domain, authorization: X402Authorization): ByteArray {
        val prefix = byteArrayOf(0x19, 0x01)
        return Hash.sha3(concat(prefix, domainSeparator(domain), structHash(authorization)))
    }

    fun sign(domain: X402Domain, authorization: X402Authorization, privateKeyHex: String): String {
        val privateKey = BigInteger(cleanHex(privateKeyHex), 16)
        val keyPair = ECKeyPair(privateKey, Sign.publicKeyFromPrivate(privateKey))
        val signed = Sign.signMessage(digest(domain, authorization), keyPair, false)
        return signatureHex(signed)
    }

    /** Recover the account behind a signature. This is the source of truth for `from`. */
    fun recover(domain: X402Domain, authorization: X402Authorization, signature: String): String {
        val data = signatureData(signature)
        val publicKey = Sign.signedMessageHashToKey(digest(domain, authorization), data)
        return Keys.toChecksumAddress("0x" + Keys.getAddress(publicKey))
    }

    fun addressOf(privateKeyHex: String): String {
        val privateKey = BigInteger(cleanHex(privateKeyHex), 16)
        val publicKey = Sign.publicKeyFromPrivate(privateKey)
        return Keys.toChecksumAddress("0x" + Keys.getAddress(publicKey))
    }

    fun sameAddress(left: String, right: String): Boolean =
        left.equals(right, ignoreCase = true)

    private fun signatureData(signature: String): Sign.SignatureData {
        val clean = cleanHex(signature)
        require(clean.length == 130) { "Signature must be 65 bytes." }
        val v = clean.substring(128, 130).toInt(16)
        val normalizedV = if (v < 27) v + 27 else v
        return Sign.SignatureData(
            normalizedV.toByte(),
            Numeric.hexStringToByteArray(clean.substring(0, 64)),
            Numeric.hexStringToByteArray(clean.substring(64, 128)),
        )
    }

    private fun signatureHex(data: Sign.SignatureData): String {
        val v = (data.v.lastOrNull()?.toInt()?.and(0xff) ?: 27).let {
            if (it < 27) it + 27 else it
        }
        return "0x" +
            Numeric.toHexStringNoPrefixZeroPadded(BigInteger(1, data.r), 64) +
            Numeric.toHexStringNoPrefixZeroPadded(BigInteger(1, data.s), 64) +
            v.toString(16).padStart(2, '0')
    }

    private fun uint256(value: BigInteger): ByteArray =
        Numeric.toBytesPadded(value, 32)

    private fun addressWord(address: String): ByteArray =
        Numeric.toBytesPadded(BigInteger(cleanHex(address), 16), 32)

    private fun bytes32(value: String): ByteArray =
        Numeric.toBytesPadded(BigInteger(cleanHex(value), 16), 32)

    private fun cleanHex(value: String): String = value.removePrefix("0x")

    private fun concat(vararg parts: ByteArray): ByteArray {
        val size = parts.sumOf { it.size }
        val out = ByteArray(size)
        var offset = 0
        parts.forEach { part ->
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }
}
