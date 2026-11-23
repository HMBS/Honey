package com.aichat.app.data.shop

import java.net.URI

/**
 * URL rules for the shop connections exposed in Settings.
 *
 * The fields are forgiving: `10.0.2.2:8090` becomes `http://10.0.2.2:8090`,
 * and an MCP URL without a path gets the conventional `/mcp` suffix. Anything
 * that is not an absolute http(s) URL is rejected before it can be saved.
 */
internal fun normalizeShopBaseUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    val candidate = if ("://" in trimmed) trimmed else "http://$trimmed"
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.rawAuthority.isNullOrBlank() || uri.host.isNullOrBlank()) return null
    if (uri.rawFragment != null || uri.rawQuery != null) return null

    val path = uri.rawPath.orEmpty().trimEnd('/')
    return "$scheme://${uri.rawAuthority}$path"
}

/** Normalize an MCP endpoint, adding `/mcp` when only a host was entered. */
internal fun normalizeShopMcpUrl(raw: String): String? {
    val base = normalizeShopBaseUrl(raw) ?: return null
    val path = runCatching { URI(base).rawPath.orEmpty() }.getOrDefault("")
    return if (path.isBlank()) "$base/mcp" else base
}

/**
 * Point a product image or link at the configured storefront while keeping
 * the path, query and fragment the merchant sent.
 */
internal fun rewriteToStorefront(value: String, storefrontUrl: String): String {
    if (value.isBlank()) return value
    val storefront = normalizeShopBaseUrl(storefrontUrl) ?: return value
    val uri = runCatching { URI(value) }.getOrNull() ?: return value
    val path = uri.rawPath.orEmpty()
    if (path.isBlank()) return value

    // Absolute URLs on a merchant/CDN/Supabase Storage host are already
    // device-reachable. Only rewrite local development origins and relative
    // paths, otherwise a Supabase Storage image would be pointed at the
    // storefront and 404.
    val scheme = uri.scheme?.lowercase()
    if (scheme == "http" || scheme == "https") {
        val host = uri.host?.lowercase()
        if (host != null && host !in LOCAL_SHOP_HOSTS) return value
    }

    val suffix = buildString {
        uri.rawQuery?.let { append('?').append(it) }
        uri.rawFragment?.let { append('#').append(it) }
    }
    return "$storefront/${path.removePrefix("/")}$suffix"
}

private val LOCAL_SHOP_HOSTS = setOf("localhost", "127.0.0.1", "::1", "10.0.2.2")

internal fun ShopCatalog.withStorefront(storefrontUrl: String): ShopCatalog =
    copy(
        products = products.map { product ->
            product.copy(
                image = rewriteToStorefront(product.image, storefrontUrl),
                url = rewriteToStorefront(product.url, storefrontUrl),
            )
        },
    )
