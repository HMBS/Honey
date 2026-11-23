package com.aichat.app.ui.shop

import com.aichat.app.data.shop.ShopProduct
import java.util.Locale

/**
 * A deliberately small, provider-independent router. It only decides whether a
 * line is worth asking the merchant MCP server about; the actual answer still
 * comes from the shelf. Strong shop phrases can produce a "not found" answer,
 * while a loose purchase/product mention falls back to normal AI chat when the
 * shelf has nothing.
 */
internal object ShopIntent {

    private val strongPhrases = listOf(
        "add to basket",
        "add to cart",
        "in my basket",
        "my basket",
        "my cart",
        "my order",
        "place an order",
        "checkout",
        "check out",
        "the shelf",
        "on the shelf",
        "shelf",
        "catalog",
        "in stock",
        "out of stock",
        "sold out",
        "what do you have",
        "what do you sell",
        "what have you got",
        "do you have",
        "do you stock",
        "do you sell",
        "have you got",
        "how much is",
        "how much are",
        "what's the price",
        "what is the price",
        "price of",
        "cost of",
        "under €",
        "under eur",
        "under $",
        "under usd",
        "under 20",
        "under twenty",
        "cheap",
        "budget",
        "basket",
        "cart",
    )

    private val candidatePhrases = strongPhrases + listOf(
        "buy",
        "purchase",
        "order the",
        "order a ",
        "order some",
        "add the",
        "i'd like",
        "i would like",
        "i want the",
        "i want a ",
        "i'm looking for",
        "i am looking for",
        "show me",
        "get me",
        "pay for",
    )

    /**
     * Product words are a last-resort trigger when the catalog has not loaded
     * yet. Once products are available, their own names and aliases are used.
     */
    private val knownProductWords = listOf(
        "coffee",
        "chocolate",
        "barolo",
        "wine",
        "olive",
        "sourdough",
        "knife",
        "gyuto",
        "pét-nat",
        "pet nat",
        "yirgacheffe",
        "gasharu",
        "nebbiolo",
        "sea salt",
        "cacao",
    )

    private fun normalized(input: String): String = input.lowercase(Locale.ROOT)

    private fun containsPhrase(text: String, phrase: String): Boolean =
        if (phrase.any { it.isLetterOrDigit() } && phrase.length <= 8 && !phrase.contains(' ')) {
            Regex("\\b${Regex.escape(phrase)}\\b").containsMatchIn(text)
        } else {
            text.contains(phrase)
        }

    fun isShopCandidate(input: String, products: List<ShopProduct>): Boolean {
        val text = normalized(input)
        return candidatePhrases.any { containsPhrase(text, it) } ||
            knownProductWords.any { containsPhrase(text, it) } ||
            products.any { ShopAssistant.mentionsProduct(text, it) }
    }

    /**
     * True for lines that are unambiguously about the shop, so an empty MCP
     * result should be reported as "not on the shelf" rather than handed to the
     * general chat model.
     */
    fun isExplicit(input: String): Boolean {
        val text = normalized(input)
        return strongPhrases.any { containsPhrase(text, it) }
    }
}
