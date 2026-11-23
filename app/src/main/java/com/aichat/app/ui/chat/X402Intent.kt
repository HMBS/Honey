package com.aichat.app.ui.chat

import java.util.Locale

/**
 * Explicit premium-resource requests. Kept separate from the shop router so a
 * normal chat message never turns into a payment by accident.
 */
internal object X402Intent {
    private val phrases = listOf(
        "x402",
        "premium data",
        "premium rpc",
        "paid api",
        "market data api",
        "market data",
        "buy premium",
        "pay for data",
    )

    fun isPaymentRequest(input: String): Boolean {
        val text = input.lowercase(Locale.ROOT)
        return phrases.any { text.contains(it) }
    }
}
