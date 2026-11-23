package com.aichat.app.ui.shop

import com.aichat.app.data.shop.SHOP_BUDGET_MINOR
import com.aichat.app.data.shop.formatMoneyCompact

/**
 * The five starter prompts from the ace-android commerce workspace. They are
 * kept verbatim and appear as chips above the shop composer; the local
 * assistant matches each one to the shelf action it describes.
 */
data class ShopShortcut(val label: String, val prompt: String)

enum class ShopShortcutId { SHELF, COFFEE_CHOCOLATE, UNDER_TWENTY, BAROLO, BASKET }

/** Chips for the shelf; the budget chip follows the shelf currency. */
fun shopShortcuts(currency: String = "EUR"): List<Pair<ShopShortcutId, ShopShortcut>> = listOf(
    ShopShortcutId.SHELF to ShopShortcut(
        label = "What's on the shelf?",
        prompt = "What's on the shelf right now? Give me a quick rundown with prices.",
    ),
    ShopShortcutId.COFFEE_CHOCOLATE to ShopShortcut(
        label = "Coffee and chocolate",
        prompt = "Add the coffee and the sea salt chocolate to my basket and tell me the total.",
    ),
    ShopShortcutId.UNDER_TWENTY to ShopShortcut(
        label = "Anything under ${formatMoneyCompact(SHOP_BUDGET_MINOR, currency)}?",
        prompt = "What can I get for under ${formatMoneyCompact(SHOP_BUDGET_MINOR, currency)}?",
    ),
    ShopShortcutId.BAROLO to ShopShortcut(
        label = "I'd like the Barolo",
        prompt = "I'd like the Barolo. Add it to my basket and get me a price.",
    ),
    ShopShortcutId.BASKET to ShopShortcut(
        label = "What's in my basket?",
        prompt = "What's in my basket right now?",
    ),
)

/** Product ids the shortcuts act on. */
object ShopProducts {
    const val COFFEE = "cof-yir-250"
    const val CHOCOLATE = "cho-sea-090"
    const val BAROLO = "win-bar-2019"
}
