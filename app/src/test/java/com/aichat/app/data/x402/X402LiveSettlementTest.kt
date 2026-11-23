package com.aichat.app.data.x402

import com.aichat.app.domain.model.X402Allowance
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Opt-in live settlement against the public x402.org facilitator through the
 * Quicknode Base Sepolia resource. Run with:
 *
 *   X402_E2E_KEY=0x... ./gradlew testDebugUnitTest --tests '*X402LiveSettlementTest*'
 *
 * The key is read from the environment, never stored in the app.
 */
class X402LiveSettlementTest {

    @Test
    fun `settles a real base sepolia payment`() = runBlocking {
        val key = System.getenv("X402_E2E_KEY").orEmpty()
        assumeTrue("X402_E2E_KEY is not set", key.length == 66)

        val signer = object : X402Signer {
            override val address: String = X402Crypto.addressOf(key)
            override suspend fun sign(
                domain: X402Domain,
                authorization: X402Authorization,
            ): String = X402Crypto.sign(domain, authorization, key)

            override suspend fun revoke() = Unit
        }
        val allowance = X402Allowance(
            enabled = true,
            signer = signer.address,
            perTaskAtomic = 300_000L,
            autoApproveUnderAtomic = 300_000L,
        )
        val client = X402Client()
        val resourceUrl = System.getenv("X402_RESOURCE_URL").orEmpty()
            .ifBlank { X402Service.DEMO_URL }

        val challenge = client.challenge(
            url = resourceUrl,
            allowance = allowance,
            method = "POST",
            body = X402Service.DEMO_BODY,
            headers = mapOf("Content-Type" to "application/json"),
        )
        val ready = challenge as? X402Result.ChallengeReady
            ?: error("Expected an x402 challenge, got $challenge")
        val paid = client.pay(
            url = resourceUrl,
            allowance = allowance,
            signer = signer,
            challenge = ready.challenge,
            requirement = ready.requirement,
            acceptedJson = ready.acceptedJson,
            method = "POST",
            body = X402Service.DEMO_BODY,
            headers = mapOf("Content-Type" to "application/json"),
        )
        val settlement = paid as? X402Result.Paid
            ?: error("Expected a settlement, got $paid")
        println("payer=${signer.address}")
        println("payee=${settlement.requirement.payTo}")
        println("amount=${settlement.requirement.amount}")
        println("tx=${settlement.settlement.transaction}")
        println("body=${settlement.body.take(200)}")
        assertTrue(settlement.settlement.success)
        assertTrue(settlement.settlement.transaction.startsWith("0x"))
    }

    @Test
    fun `a wallet that signs with another account is rebuilt and succeeds`() = runBlocking {
        val fundedKey = System.getenv("X402_MISMATCH_KEY").orEmpty()
        assumeTrue("X402_MISMATCH_KEY is not set", fundedKey.length == 66)
        val requested = X402Crypto.addressOf(
            "0x5de4111afa1a4b94908f83103eb1f1706367c2e68ca870fc3fb9a804cdab365a",
        )
        val funded = X402Crypto.addressOf(fundedKey)
        val misleadingSigner = object : X402Signer {
            override val address: String = requested
            override suspend fun sign(
                domain: X402Domain,
                authorization: X402Authorization,
            ): String = X402Crypto.sign(domain, authorization, fundedKey)

            override suspend fun revoke() = Unit
        }
        val allowance = X402Allowance(
            enabled = true,
            signer = requested,
            perTaskAtomic = 300_000,
            autoApproveUnderAtomic = 300_000,
        )
        val client = X402Client()
        val url = System.getenv("X402_RESOURCE_URL").orEmpty().ifBlank { X402Service.DEMO_URL }
        val challenge = client.challenge(url, allowance, "POST", X402Service.DEMO_BODY)
            .let { it as? X402Result.ChallengeReady ?: error("challenge: $it") }
        val result = client.pay(
            url = url,
            allowance = allowance,
            signer = misleadingSigner,
            challenge = challenge.challenge,
            requirement = challenge.requirement,
            acceptedJson = challenge.acceptedJson,
            method = "POST",
            body = X402Service.DEMO_BODY,
        )
        val paid = result as? X402Result.Paid ?: error("expected settlement, got $result")
        println("requested=$requested")
        println("recovered=${paid.signer}")
        println("authorization.from=${paid.authorization.from}")
        assertTrue(X402Crypto.sameAddress(paid.authorization.from, funded))
        assertTrue(!X402Crypto.sameAddress(paid.authorization.from, requested))
    }
}
