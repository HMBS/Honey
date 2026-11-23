package com.aichat.app.ui.shop

import com.aichat.app.data.shop.ShopProduct
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopIntentTest {

    private fun product(id: String, name: String) = ShopProduct(
        id = id,
        name = name,
        stock = 5,
        inStock = true,
    )

    private val shelf = listOf(
        product("coffee", "Gasharu Yirgacheffe"),
        product("barolo", "Barolo, Vigna Rionda"),
        product("knife", "Carbon Steel Gyuto"),
    )

    @Test
    fun `ordinary chat is not sent to the shelf`() {
        assertFalse(ShopIntent.isShopCandidate("Explain this Kotlin code", shelf))
        assertFalse(ShopIntent.isShopCandidate("What's the capital of France?", shelf))
        assertFalse(ShopIntent.isExplicit("What's the capital of France?"))
    }

    @Test
    fun `product names and aliases are shop candidates`() {
        assertTrue(ShopIntent.isShopCandidate("Tell me about the gyuto", shelf))
        assertTrue(ShopIntent.isShopCandidate("I'd like the Barolo", shelf))
        assertTrue(ShopIntent.isShopCandidate("Some coffee please", shelf))
    }

    @Test
    fun `strong shop phrases are explicit`() {
        assertTrue(ShopIntent.isShopCandidate("What's on the shelf?", shelf))
        assertTrue(ShopIntent.isExplicit("What's on the shelf?"))
        assertTrue(ShopIntent.isShopCandidate("Add the coffee to my basket", shelf))
        assertTrue(ShopIntent.isExplicit("Add the coffee to my basket"))
        assertTrue(ShopIntent.isShopCandidate("What can I get for under $20?", shelf))
        assertTrue(ShopIntent.isExplicit("What can I get for under $20?"))
        assertTrue(ShopIntent.isShopCandidate("Do you have a gift card?", shelf))
        assertTrue(ShopIntent.isExplicit("Do you have a gift card?"))
    }

    @Test
    fun `looking for a product is a candidate but can fall back`() {
        assertTrue(ShopIntent.isShopCandidate("I'm looking for something peppery", shelf))
        assertFalse(ShopIntent.isExplicit("I'm looking for something peppery"))
    }

    @Test
    fun `a loose purchase word is a candidate but not explicit`() {
        assertTrue(ShopIntent.isShopCandidate("Can I buy a house?", shelf))
        assertFalse(ShopIntent.isExplicit("Can I buy a house?"))
    }

    @Test
    fun `standalone words do not match inside unrelated words`() {
        assertFalse(ShopIntent.isShopCandidate("Cartoon animation tips", shelf))
    }
}
