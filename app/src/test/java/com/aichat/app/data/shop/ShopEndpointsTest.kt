package com.aichat.app.data.shop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShopEndpointsTest {

    @Test
    fun `base urls gain a scheme and lose a trailing slash`() {
        assertEquals("http://10.0.2.2:8088", normalizeShopBaseUrl(" 10.0.2.2:8088/ "))
        assertEquals("https://shop.example.com", normalizeShopBaseUrl("https://shop.example.com/"))
        assertEquals("https://example.com/shop", normalizeShopBaseUrl("https://example.com/shop/"))
    }

    @Test
    fun `invalid base urls are rejected`() {
        assertNull(normalizeShopBaseUrl(""))
        assertNull(normalizeShopBaseUrl("ftp://example.com"))
        assertNull(normalizeShopBaseUrl("not a url"))
        assertNull(normalizeShopBaseUrl("https://example.com/shop?token=1"))
    }

    @Test
    fun `mcp urls get the conventional path when it is missing`() {
        assertEquals("http://10.0.2.2:8090/mcp", normalizeShopMcpUrl("10.0.2.2:8090"))
        assertEquals(
            "https://merchant.test/custom/mcp",
            normalizeShopMcpUrl("https://merchant.test/custom/mcp/"),
        )
    }

    @Test
    fun `product links and images follow the configured storefront`() {
        val product = ShopProduct(
            id = "coffee",
            image = "http://localhost:8088/assets/img/coffee.svg",
            url = "http://localhost:8088/index.html#coffee",
        )

        val rewritten = ShopCatalog(products = listOf(product))
            .withStorefront("http://10.0.2.2:8088/")
            .products
            .single()

        assertEquals("http://10.0.2.2:8088/assets/img/coffee.svg", rewritten.image)
        assertEquals("http://10.0.2.2:8088/index.html#coffee", rewritten.url)
    }

    @Test
    fun `relative images are rooted at the storefront`() {
        assertEquals(
            "https://cdn.test/assets/img/coffee.svg",
            rewriteToStorefront("assets/img/coffee.svg", "https://cdn.test/"),
        )
    }

    @Test
    fun `absolute cdn images bypass the storefront rewrite`() {
        val image =
            "https://project.supabase.co/storage/v1/object/public/product-images/new.svg"
        assertEquals(image, rewriteToStorefront(image, "https://shop.example.com"))
    }

    @Test
    fun `blank storefront leaves the merchant urls alone`() {
        val image = "https://merchant.test/assets/img/coffee.svg"
        assertEquals(image, rewriteToStorefront(image, " "))
    }
}
