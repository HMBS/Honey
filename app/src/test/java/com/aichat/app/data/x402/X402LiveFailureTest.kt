package com.aichat.app.data.x402

import com.aichat.app.domain.model.X402Allowance
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class X402LiveFailureTest {

    private fun signer(key: String) = object : X402Signer {
        override val address: String = X402Crypto.addressOf(key)
        override suspend fun sign(
            domain: X402Domain,
            authorization: X402Authorization,
        ): String = X402Crypto.sign(domain, authorization, key)

        override suspend fun revoke() = Unit
    }

    @Test
    fun `empty wallet is reported as the balance gate`() = runBlocking {
        val key = System.getenv("X402_EMPTY_KEY").orEmpty()
        assumeTrue("X402_EMPTY_KEY is not set", key.length == 66)
        val wallet = signer(key)
        val allowance = X402Allowance(
            enabled = true,
            signer = wallet.address,
            perTaskAtomic = 300_000,
            autoApproveUnderAtomic = 300_000,
        )
        val url = System.getenv("X402_RESOURCE_URL").orEmpty().ifBlank { X402Service.DEMO_URL }
        val client = X402Client()
        val challenge = client.challenge(url, allowance, "POST", X402Service.DEMO_BODY).let {
            it as? X402Result.ChallengeReady ?: error("challenge: $it")
        }
        val result = client.pay(
            url = url,
            allowance = allowance,
            signer = wallet,
            challenge = challenge.challenge,
            requirement = challenge.requirement,
            acceptedJson = challenge.acceptedJson,
            method = "POST",
            body = X402Service.DEMO_BODY,
        )
        val failure = result as? X402Result.Failed ?: error("expected failure, got $result")
        println("empty-wallet-reason=${failure.reason}")
        assertEquals("invalid_exact_evm_insufficient_balance", failure.reason)
        assertTrue(failure.message.contains("faucet.circle.com"))
    }

    @Test
    fun `a dropped connection is recoverable not successful`() = runBlocking {
        val key = System.getenv("X402_E2E_KEY").orEmpty()
        val dropUrl = System.getenv("X402_DROP_URL").orEmpty()
        assumeTrue("X402_E2E_KEY / X402_DROP_URL not set", key.length == 66 && dropUrl.isNotBlank())
        val wallet = signer(key)
        val allowance = X402Allowance(
            enabled = true,
            signer = wallet.address,
            perTaskAtomic = 300_000,
            autoApproveUnderAtomic = 300_000,
        )
        val client = X402Client()
        val challenge = client.challenge(dropUrl, allowance, "POST", X402Service.DEMO_BODY).let {
            it as? X402Result.ChallengeReady ?: error("challenge: $it")
        }
        val result = client.pay(
            url = dropUrl,
            allowance = allowance,
            signer = wallet,
            challenge = challenge.challenge,
            requirement = challenge.requirement,
            acceptedJson = challenge.acceptedJson,
            method = "POST",
            body = X402Service.DEMO_BODY,
        )
        val failure = result as? X402Result.Failed ?: error("expected failure, got $result")
        println("drop-reason=${failure.reason}")
        assertEquals("network_error", failure.reason)
        assertTrue(failure.message.contains("Check Recent activity"))
    }
}
