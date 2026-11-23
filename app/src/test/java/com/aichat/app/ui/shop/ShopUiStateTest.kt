package com.aichat.app.ui.shop

import com.aichat.app.data.shop.SHOP_BUDGET_MINOR
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.data.shop.formatMoneyCompact
import com.aichat.app.data.shop.isAgeRestricted
import com.aichat.app.data.shop.moneyLabel
import com.aichat.app.domain.model.WalletCheckoutIntent
import com.aichat.app.domain.model.WalletPaymentIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopUiStateTest {

    private fun product(
        id: String,
        name: String = id,
        price: Long,
        category: String = "pantry",
        stock: Int = 10,
        ageRestriction: String? = null,
        priceDisplay: String = "",
    ) = ShopProduct(
        id = id,
        name = name,
        price = price,
        priceDisplay = priceDisplay,
        category = category,
        stock = stock,
        inStock = stock > 0,
        ageRestriction = ageRestriction,
        requiresAgeVerification = ageRestriction != null,
    )

    private val shelf = listOf(
        product("coffee", "Gasharu Yirgacheffe", 1_850),
        product("chocolate", "Sea Salt, Seventy", 690),
        product("barolo", "Barolo, Vigna Rionda", 4_600, category = "wine", ageRestriction = "alcohol_18"),
        product("knife", "Carbon Steel Gyuto", 3_200, category = "kitchen", ageRestriction = "bladed_article_18"),
        product("sold-out", "Sold Out Preserve", 900, stock = 0),
    )

    @Test
    fun `money is formatted from minor units without the device locale`() {
        assertEquals("€18.50", formatMoney(1_850))
        assertEquals("€0.00", formatMoney(0))
        assertEquals("$12.34", formatMoney(1_234, "USD"))
        assertEquals("£9.99", formatMoney(999, "GBP"))
        assertEquals("€1,250.00", formatMoney(125_000))
        assertEquals("XYZ 12.34", formatMoney(1_234, "XYZ"))
    }

    @Test
    fun `product label prefers the shop display price and adds the currency`() {
        assertEquals("€18.50", product("x", price = 1_850, priceDisplay = "18.50").moneyLabel())
        assertEquals("€18.50", product("x", price = 1_850).moneyLabel())
    }

    @Test
    fun `under twenty answer lists only in-stock lines below twenty euro`() {
        val state = ShopUiState(products = shelf)

        assertEquals(listOf("coffee", "chocolate"), state.underTwentyProducts.map { it.id })
    }

    @Test
    fun `basket totals and the restricted count come from catalog prices`() {
        val state = ShopUiState(
            products = shelf,
            basket = mapOf("coffee" to 2, "barolo" to 1),
        )

        assertEquals(3, state.itemCount)
        assertEquals(2, state.quantityOf("coffee"))
        assertEquals(0, state.quantityOf("knife"))
        assertEquals(8_300L, state.estimatedTotal)
        assertEquals(1, state.restrictedItemCount)
        assertEquals(3, state.basketLines.sumOf { it.quantity })
    }

    @Test
    fun `basket lines ignore ids no longer on the shelf`() {
        val state = ShopUiState(products = shelf, basket = mapOf("coffee" to 1, "gone" to 4))

        assertEquals(listOf("coffee"), state.basketLines.map { it.product.id })
        assertEquals(1, state.itemCount)
        assertEquals(1_850L, state.estimatedTotal)
    }

    @Test
    fun `paying is blocked until an age-restricted basket is confirmed`() {
        val basket = ShopUiState(products = shelf, basket = mapOf("barolo" to 1))

        assertFalse(basket.canPay)
        assertTrue(basket.copy(ageConfirmed = true).canPay)
        assertFalse(basket.copy(ageConfirmed = true, payment = PaymentUiState.Creating).canPay)
        assertFalse(
            basket.copy(
                ageConfirmed = true,
                payment = PaymentUiState.Ready(
                    clientSecret = "secret",
                    publishableKey = "pk_test",
                    checkoutIntent = WalletCheckoutIntent(
                        id = "ci_test",
                        createdAt = 0,
                        merchantName = "Merchant",
                        amountMinor = 4_600,
                        currency = "eur",
                    ),
                    paymentIntent = WalletPaymentIntent(
                        id = "pi_123",
                        status = "requires_payment_method",
                        amountMinor = 4_600,
                        currency = "eur",
                        createdAt = 0,
                    ),
                ),
            ).canPay,
        )
    }

    @Test
    fun `age restriction is read from either wire flag`() {
        assertTrue(product("wine", price = 4_600, ageRestriction = "alcohol_18").isAgeRestricted)
        assertTrue(product("knife", price = 3_200).copy(requiresAgeVerification = true).isAgeRestricted)
        assertFalse(product("coffee", price = 1_850).isAgeRestricted)
    }

    @Test
    fun `shelf question answers with every product card`() {
        val reply = ShopAssistant.reply("What's on the shelf?", shelf, emptyMap())

        assertEquals(shelf.map { it.id }, reply.productIds)
        assertTrue(reply.text.contains("5 lines"))
    }

    @Test
    fun `under twenty answer offers a one tap pair`() {
        val reply = ShopAssistant.reply("What can I get for under $20?", shelf, emptyMap())

        assertEquals(listOf("coffee", "chocolate"), reply.productIds)
        val action = reply.action as ShopChatAction.AddToBasket
        assertEquals(setOf("coffee", "chocolate"), action.productIds.toSet())
        assertTrue(reply.text.contains("€25.40"))
        assertTrue(reply.text.contains("under €20 each"))
    }

    @Test
    fun `budget copy follows the shelf currency`() {
        assertEquals("€20", formatMoneyCompact(SHOP_BUDGET_MINOR))
        assertEquals("$19.50", formatMoneyCompact(1_950, "USD"))

        val reply = ShopAssistant.reply("What can I get for under €20?", shelf, emptyMap())
        assertTrue(reply.text.contains("under €20"))

        val dollars = shelf.map { it.copy(currency = "USD") }
        val usReply = ShopAssistant.reply("What can I get for under $20?", dollars, emptyMap())
        assertTrue(usReply.text.contains("under $20"))
    }

    @Test
    fun `explicit add command adds both named lines`() {
        val reply = ShopAssistant.reply(
            "Add the coffee and the sea salt chocolate to my basket and tell me the total.",
            shelf,
            emptyMap(),
        )

        assertEquals(setOf("coffee", "chocolate"), reply.autoAddProductIds.toSet())
        assertNull(reply.action)
        val updated = ShopAssistant.withAdded(emptyMap(), shelf, reply.autoAddProductIds)
        assertEquals(1, updated["coffee"])
        assertEquals(1, updated["chocolate"])

        val confirmation = ShopAssistant.confirmAdded(
            shelf.filter { it.id in updated },
            shelf,
            updated,
        )
        assertTrue(confirmation.text.contains("Added"))
        assertTrue(confirmation.text.contains("€25.40"))
        assertNull(confirmation.action)
    }

    @Test
    fun `barolo add command adds the bottle and flags the age gate`() {
        val reply = ShopAssistant.reply(
            "I'd like the Barolo. Add it to my basket and get me a price.",
            shelf,
            emptyMap(),
        )

        assertEquals(listOf("barolo"), reply.autoAddProductIds)
        assertNull(reply.action)
        val updated = ShopAssistant.withAdded(emptyMap(), shelf, reply.autoAddProductIds)
        val confirmation = ShopAssistant.confirmAdded(
            shelf.filter { it.id in updated },
            shelf,
            updated,
        )
        assertTrue(confirmation.text.contains("Added"))
        assertTrue(confirmation.text.contains("€46.00"))
        assertTrue(confirmation.text.contains("18+"))
    }

    @Test
    fun `add it uses the last product already shown`() {
        val reply = ShopAssistant.reply(
            "Add it to my basket.",
            shelf,
            emptyMap(),
            recentProducts = listOf(shelf[0], shelf[1]),
        )

        assertEquals(listOf("chocolate"), reply.autoAddProductIds)
    }

    @Test
    fun `add to basket without a name adds the shown cards`() {
        val reply = ShopAssistant.reply(
            "Add to basket",
            shelf,
            emptyMap(),
            recentProducts = listOf(shelf[0], shelf[1]),
        )

        assertEquals(setOf("coffee", "chocolate"), reply.autoAddProductIds.toSet())
    }

    @Test
    fun `add to basket without a product or context asks which product`() {
        val reply = ShopAssistant.reply("Add to basket", shelf, emptyMap())

        assertTrue(reply.autoAddProductIds.isEmpty())
        assertTrue(reply.text.contains("which product"))
    }

    @Test
    fun `loose purchase question does not reuse recent products`() {
        val reply = ShopAssistant.reply(
            "Can I buy a house?",
            shelf,
            emptyMap(),
            recentProducts = listOf(shelf[0]),
        )

        assertTrue(reply.autoAddProductIds.isEmpty())
        assertTrue(reply.fallback)
    }

    @Test
    fun `naming a product answers with its card without adding it`() {
        val reply = ShopAssistant.reply("Tell me about the gyuto", shelf, emptyMap())

        assertEquals(listOf("knife"), reply.productIds)
        assertEquals(null, reply.action)
    }

    @Test
    fun `soft buy request shows the product without adding it`() {
        val honey = product("honey", "Irish Wildflower Honey", 1_200)
        val reply = ShopAssistant.reply(
            "I would like to buy a jar of honey",
            listOf(honey),
            emptyMap(),
        )

        assertEquals(listOf("honey"), reply.productIds)
        assertTrue(reply.autoAddProductIds.isEmpty())
        assertFalse(reply.text.contains("Adding"))
    }

    @Test
    fun `basket question returns a summary and an open action`() {
        val reply = ShopAssistant.reply(
            "What's in my basket?",
            shelf,
            mapOf("coffee" to 1, "barolo" to 1),
        )

        assertEquals(ShopChatAction.OpenBasket, reply.action)
        assertTrue(reply.text.contains("€64.50"))
        assertTrue(reply.productIds.isEmpty())
    }

    @Test
    fun `asking for a sold out product shows its card and adds nothing`() {
        val reply = ShopAssistant.reply("Add the sold out preserve", shelf, emptyMap())

        assertEquals(listOf("sold-out"), reply.productIds)
        assertNull(reply.action)
        assertTrue(reply.autoAddProductIds.isEmpty())
        assertTrue(reply.text.contains("sold out"))
        assertTrue(ShopAssistant.withAdded(emptyMap(), shelf, reply.productIds).isEmpty())
    }

    @Test
    fun `an unrecognized prompt asks the merchant search for help`() {
        val reply = ShopAssistant.reply("Something peppery", shelf, emptyMap())

        assertTrue(reply.fallback)
        assertTrue(reply.productIds.isEmpty())
    }

    @Test
    fun `merchant search results become a normal product answer`() {
        val reply = ShopAssistant.replyToMatches("Something peppery", listOf(shelf[0]))

        assertEquals(listOf("coffee"), reply.productIds)
        assertFalse(reply.fallback)
        assertTrue(reply.text.contains("€18.50"))
    }

    @Test
    fun `merchant search add command adds the matched line`() {
        val reply = ShopAssistant.replyToMatches("Add the coffee to my basket", listOf(shelf[0]))

        assertEquals(listOf("coffee"), reply.autoAddProductIds)
        assertFalse(reply.fallback)
    }
}
