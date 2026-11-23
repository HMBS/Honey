package com.aichat.app.ui.shop

import com.aichat.app.data.shop.SHOP_BUDGET_MINOR
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.data.shop.formatMoneyCompact
import com.aichat.app.data.shop.isAgeRestricted
import com.aichat.app.data.shop.moneyLabel
import com.aichat.app.data.shop.shopCurrencyOf
import java.util.Locale

/** A tappable follow-up attached to an assistant message. */
sealed interface ShopChatAction {
    data class AddToBasket(val productIds: List<String>) : ShopChatAction
    data object OpenBasket : ShopChatAction
}

internal data class ShopReply(
    val text: String,
    val productIds: List<String> = emptyList(),
    val action: ShopChatAction? = null,
    /** Products the chat turn should add immediately, without waiting for a tap. */
    val autoAddProductIds: List<String> = emptyList(),
    /** True when the local assistant had to fall back to its generic hint. */
    val fallback: Boolean = false,
)

/**
 * A small, deterministic shop assistant. It understands the five starter
 * prompts plus free text (shelf, under budget, basket, and product names), and
 * returns product cards for anything it finds. No model call is involved, so
 * the basket and Stripe test flow stay predictable.
 */
internal object ShopAssistant {

    private const val MAX_LINE_QUANTITY = 99

    private val addWords = listOf("add", "buy", "order", "want", "like", "take")

    private val addCommandWords = listOf("add", "put", "throw", "stick", "drop", "buy", "purchase")

    private val addCommandPhrases = listOf("i'll take", "i will take", "order the", "order a", "order some")

    private val nameStopWords = setOf(
        "with", "first", "press", "whole", "bean", "single", "origin",
        "early", "harvest", "stoneground", "linen", "cloth", "handle",
        "salt", "steel", "carbon",
    )

    fun reply(
        input: String,
        products: List<ShopProduct>,
        basket: Map<String, Int>,
        recentProducts: List<ShopProduct> = emptyList(),
    ): ShopReply {
        val query = input.lowercase(Locale.ROOT).trim()
        if (products.isEmpty()) {
            return ShopReply("I'm still reading the shelf. Give me a second and ask again.")
        }

        val addCommand = isAddCommand(query)
        val directMatches = products.filter { product -> matchesProduct(product, query) }
        val matches = if (directMatches.isNotEmpty()) {
            directMatches
        } else if (addCommand && shouldUseContext(query)) {
            contextualMatches(query, recentProducts)
        } else {
            emptyList()
        }

        if (matches.isNotEmpty()) {
            return when {
                addCommand && isExplicitBasketAdd(query) -> addReply(matches)
                addCommand || wantsAdd(query) -> offerReply(matches)
                else -> showReply(matches)
            }
        }
        if (addCommand && isBasketAddRequest(query)) {
            return ShopReply("Tell me which product to add, or ask what's on the shelf.")
        }
        if (isUnderTwentyQuery(query)) {
            return underTwentyReply(products)
        }
        if (isShelfQuery(query)) {
            return ShopReply(
                text = "Here's the shelf right now  -  ${products.size} lines, prices include VAT.",
                productIds = products.map { it.id },
            )
        }
        if (isBasketQuery(query)) {
            return basketReply(products, basket)
        }
        return ShopReply(
            "I can show the shelf, find something under ${budgetLabel(products)}, fetch coffee " +
                "or chocolate, find the Barolo, or open your basket. Tap a prompt below or name " +
                "something you'd like.",
            fallback = true,
        )
    }

    /**
     * Turn products found by the merchant's MCP search into the same answer
     * shape the local matcher produces. Used only when the local assistant
     * has no answer, so the deterministic prompts keep working offline.
     */
    fun replyToMatches(
        input: String,
        matches: List<ShopProduct>,
    ): ShopReply {
        if (matches.isEmpty()) {
            return ShopReply("I couldn't find that on the shelf.", fallback = true)
        }
        val query = input.lowercase(Locale.ROOT).trim()
        return when {
            isAddCommand(query) && isExplicitBasketAdd(query) -> addReply(matches)
            isAddCommand(query) || wantsAdd(query) -> offerReply(matches)
            else -> showReply(matches)
        }
    }

    /**
     * A spoken command such as "add the coffee to my basket" performs the add
     * in the same turn. Softer wishes such as "I'd like the coffee" still show
     * the product and wait for a tap.
     */
    fun confirmAdded(
        added: List<ShopProduct>,
        products: List<ShopProduct>,
        basket: Map<String, Int>,
    ): ShopReply {
        if (added.isEmpty()) {
            return ShopReply(
                text = "I couldn't add those lines. They may be sold out or already at the maximum.",
            )
        }
        val text = buildString {
            append("Added ${joinNames(added)} to your basket.")
            append(" Total ${formatMoney(total(basket, products))}.")
            if (added.any { it.isAgeRestricted }) {
                append(" 18+ confirmation is required in the basket before paying.")
            }
        }
        return ShopReply(
            text = text,
            productIds = added.map { it.id },
            // The basket bar above the composer is the way back into the
            // basket. Do not add an extra "Open basket" bubble to the chat.
        )
    }

    private fun wantsAdd(query: String): Boolean =
        addWords.any { word -> Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(query) }

    private fun isAddCommand(query: String): Boolean =
        addCommandWords.any { word -> Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(query) } ||
            addCommandPhrases.any { phrase -> query.contains(phrase) }

    private fun shouldUseContext(query: String): Boolean =
        query.contains("basket") ||
            query.contains("cart") ||
            Regex("\\b(it|them|that|this|those|these|both)\\b").containsMatchIn(query)

    private fun isBasketAddRequest(query: String): Boolean =
        Regex("\\b(add|put|throw|stick|drop)\\b").containsMatchIn(query) ||
            query.contains("basket") ||
            query.contains("cart")

    /**
     * Only an explicit basket/cart command adds automatically. A soft request
     * such as "I would like to buy a jar of honey" still shows the product and
     * waits for the Add button.
     */
    private fun isExplicitBasketAdd(query: String): Boolean =
        Regex("\\b(add|put|throw|stick|drop)\\b").containsMatchIn(query) &&
            (query.contains("basket") || query.contains("cart"))

    private fun contextualMatches(
        query: String,
        recentProducts: List<ShopProduct>,
    ): List<ShopProduct> {
        if (recentProducts.isEmpty()) return emptyList()
        return if (Regex("\\bit\\b").containsMatchIn(query)) {
            recentProducts.takeLast(1)
        } else {
            recentProducts
        }
    }

    private fun addReply(matches: List<ShopProduct>): ShopReply {
        val addable = matches.filter { it.inStock && it.stock > 0 }
        if (addable.isEmpty()) {
            return ShopReply(
                text = "Those lines are sold out, so I couldn't add them to your basket.",
                productIds = matches.map { it.id },
            )
        }
        return ShopReply(
            text = "Adding ${joinNames(addable)} to your basket.",
            productIds = matches.map { it.id },
            autoAddProductIds = addable.map { it.id },
        )
    }

    fun withAdded(
        basket: Map<String, Int>,
        products: List<ShopProduct>,
        ids: List<String>,
    ): Map<String, Int> {
        if (ids.isEmpty()) return basket
        val result = basket.toMutableMap()
        ids.distinct().forEach { id ->
            val product = products.firstOrNull { it.id == id } ?: return@forEach
            if (!product.inStock || product.stock <= 0) return@forEach
            val current = result[id] ?: 0
            val ceiling = minOf(product.stock, MAX_LINE_QUANTITY)
            if (current < ceiling) result[id] = current + 1
        }
        return result
    }

    fun total(basket: Map<String, Int>, products: List<ShopProduct>): Long =
        products.sumOf { (basket[it.id] ?: 0).toLong() * it.price }

    private fun offerReply(matches: List<ShopProduct>): ShopReply {
        val addable = matches.filter { it.inStock && it.stock > 0 }
        val total = addable.sumOf { it.price }
        val text = buildString {
            if (matches.size == 1) {
                append("Here's ${matches.first().name}  -  ${matches.first().moneyLabel()}.")
                append(" Tap Add to put it in your basket.")
            } else {
                append("Here are ${joinNames(matches)}. Tap Add to choose")
                if (total > 0) {
                    append(", or add ${if (addable.size == 1) "it" else "them"} for ${formatMoney(total)}")
                }
                append(".")
            }
            if (matches.any { it.isAgeRestricted }) {
                append(" 18+ confirmation happens in the basket.")
            }
            if (addable.size < matches.size) {
                append(" Some lines are sold out.")
            }
        }
        return ShopReply(
            text = text,
            productIds = matches.map { it.id },
            // Softer requests ("I'd like the coffee") wait for the tap; explicit
            // add commands take the addReply path above.
            action = if (addable.size > 1) {
                ShopChatAction.AddToBasket(addable.map { it.id })
            } else {
                null
            },
        )
    }

    private fun showReply(matches: List<ShopProduct>): ShopReply {
        val text = if (matches.size == 1) {
            "Here's ${matches.first().name}  -  ${matches.first().moneyLabel()}."
        } else {
            "I found ${matches.size} lines on the shelf."
        }
        val ageNote = if (matches.any { it.isAgeRestricted }) {
            " 18+ items need a confirmation in the basket."
        } else {
            ""
        }
        return ShopReply(text = text + ageNote, productIds = matches.map { it.id })
    }

    /** `€20` in whatever currency this shelf prices in, for "under …" copy. */
    private fun budgetLabel(products: List<ShopProduct>): String =
        formatMoneyCompact(SHOP_BUDGET_MINOR, shopCurrencyOf(products))

    private fun underTwentyReply(products: List<ShopProduct>): ShopReply {
        val budget = budgetLabel(products)
        val currency = shopCurrencyOf(products)
        val under = products.filter { it.inStock && it.price < SHOP_BUDGET_MINOR }
        if (under.isEmpty()) {
            return ShopReply("Nothing is under $budget on the shelf right now.")
        }
        val total = under.sumOf { it.price }
        val text = if (under.size == 1) {
            "${under.first().name} is under $budget  -  ${formatMoney(total, currency)}."
        } else {
            "${under.size} lines are under $budget each  -  ${joinNames(under)}. " +
                "Together they're ${formatMoney(total, currency)}."
        }
        return ShopReply(
            text = text,
            productIds = under.map { it.id },
            action = ShopChatAction.AddToBasket(under.map { it.id }),
        )
    }

    private fun basketReply(products: List<ShopProduct>, basket: Map<String, Int>): ShopReply {
        val lines = products.mapNotNull { product ->
            basket[product.id]?.takeIf { it > 0 }?.let { product to it }
        }
        if (lines.isEmpty()) {
            return ShopReply(
                "Your basket is empty. Try the coffee and chocolate, or ask what's under " +
                    "${budgetLabel(products)}.",
            )
        }
        val summary = lines.joinToString(" · ") { (product, quantity) ->
            "${product.name} ×$quantity"
        }
        val total = lines.sumOf { (product, quantity) -> product.price * quantity }
        return ShopReply(
            text = "Your basket: $summary. Total ${formatMoney(total)}.",
            action = ShopChatAction.OpenBasket,
        )
    }

    /** True when the text names a product or one of its shelf aliases. */
    fun mentionsProduct(input: String, product: ShopProduct): Boolean {
        val query = input.lowercase(Locale.ROOT).trim()
        return matchesProduct(product, query)
    }

    private fun matchesProduct(product: ShopProduct, query: String): Boolean {
        val terms = aliasesFor(product) + tokens(product.id) + tokens(product.name)
        return terms.any { query.contains(it) }
    }

    private fun tokens(value: String): List<String> =
        value.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 && it !in nameStopWords }

    private fun aliasesFor(product: ShopProduct): List<String> = when (product.id) {
        ShopProducts.COFFEE -> listOf("coffee", "yirgacheffe", "gasharu", "beans")
        ShopProducts.CHOCOLATE -> listOf("chocolate", "cacao", "sea salt", "seventy")
        ShopProducts.BAROLO -> listOf("barolo", "vigna rionda", "nebbiolo", "red wine", "wine")
        "win-pet-2023" -> listOf(
            "pét-nat", "pet nat", "pét nat", "pet-nat", "sparkling", "skin contact",
            "white wine", "wine", "loam", "lilt",
        )
        "oil-kor-500" -> listOf("olive", "olive oil", "koroneiki")
        "kit-sour-001" -> listOf("sourdough", "starter", "bread")
        "kni-gyu-210" -> listOf("knife", "gyuto", "carbon steel", "chef")
        else -> emptyList()
    }

    private fun isUnderTwentyQuery(query: String): Boolean {
        val under = query.contains("under") || query.contains("below") ||
            query.contains("less than") || query.contains("cheap") || query.contains("budget")
        val twenty = query.contains("20") || query.contains("twenty")
        return (under && twenty) || query.contains("cheap") || query.contains("budget")
    }

    private fun isShelfQuery(query: String): Boolean =
        query.contains("shelf") ||
            query.contains("stock") ||
            query.contains("availab") ||
            query.contains("rundown") ||
            query.contains("catalog") ||
            query.contains("what do you have") ||
            query.contains("what have you got") ||
            query.contains("what do you sell")

    private fun isBasketQuery(query: String): Boolean =
        query.contains("basket") || query.contains("cart") || query.contains("my order")

    private fun joinNames(products: List<ShopProduct>): String = when (products.size) {
        0 -> ""
        1 -> products.first().name
        2 -> "${products[0].name} and ${products[1].name}"
        else -> products.dropLast(1).joinToString(", ") { it.name } + " and " + products.last().name
    }
}
