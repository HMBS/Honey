package com.aichat.app.data.x402

import com.aichat.app.domain.model.X402Allowance
import com.aichat.app.domain.model.formatUsd
import com.aichat.app.domain.model.formatUsdc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class X402CryptoTest {

    private val key = "0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d"
    private val otherKey = "0x5de4111afa1a4b94908f83103eb1f1706367c2e68ca870fc3fb9a804cdab365a"

    private val allowance = X402Allowance()
    private val domain = X402Crypto.domainFor(allowance)
    private val authorization = X402Authorization(
        from = X402Crypto.addressOf(key),
        to = "0xc4b4A78764ECC94F9e169eee29626d92b9437d40",
        value = "420000",
        validAfter = "100",
        validBefore = "2000",
        nonce = "0x" + "ab".repeat(32),
    )

    @Test
    fun `base sepolia domain separator matches the contract`() {
        assertEquals(
            X402Crypto.BASE_SEPOLIA_DOMAIN_SEPARATOR.lowercase(),
            "0x" + org.web3j.utils.Numeric.toHexStringNoPrefix(X402Crypto.domainSeparator(domain)),
        )
    }

    @Test
    fun `signature recovers the signing account`() {
        val signature = X402Crypto.sign(domain, authorization, key)

        assertEquals(
            X402Crypto.addressOf(key).lowercase(),
            X402Crypto.recover(domain, authorization, signature).lowercase(),
        )
        assertTrue(signature.startsWith("0x"))
        assertEquals(132, signature.length)
    }

    @Test
    fun `a different account is named by recovery`() {
        val signature = X402Crypto.sign(domain, authorization, otherKey)

        assertNotEquals(
            X402Crypto.addressOf(key).lowercase(),
            X402Crypto.recover(domain, authorization, signature).lowercase(),
        )
        assertEquals(
            X402Crypto.addressOf(otherKey).lowercase(),
            X402Crypto.recover(domain, authorization, signature).lowercase(),
        )
    }

    @Test
    fun `tampering the amount changes the recovered account`() {
        val signature = X402Crypto.sign(domain, authorization, key)
        val tampered = authorization.copy(value = "1")

        assertNotEquals(
            X402Crypto.addressOf(key).lowercase(),
            X402Crypto.recover(domain, tampered, signature).lowercase(),
        )
    }

    @Test
    fun `usdc formatting comes from atomic units`() {
        assertEquals("0.42", formatUsdc(420_000))
        assertEquals("0.001", formatUsdc(1_000))
        assertEquals("10", formatUsdc(10_000_000))
        assertEquals("0", formatUsdc(0))
        assertEquals("$0.42", formatUsd(420_000))
    }
}
