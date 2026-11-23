package com.aichat.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Palette from the Linear design reference (`linear.app-DESIGN.md`).
 *
 * Dark-first and deliberately monochrome: a near-black canvas (#08090A),
 * a slightly lifted surface (#0F1011), raised controls (#222324), and white
 * as the only accent. Colour is reserved for state (age, success, errors).
 */

// Surfaces
val Canvas = Color(0xFF08090A)
val SurfaceColor = Color(0xFF0F1011)
val SurfaceRaised = Color(0xFF222324)
val SurfaceSunken = Color(0xFF050506)
val AccentContainer = Color(0xFF1A1B1C)

// Text
val Ink = Color(0xFFF7F8F8)
val Body = Color(0xFFD0D6E0)
val Muted = Color(0xFF8A8F98)
val Faint = Color(0xFF62666D)
val White = Color(0xFFFFFFFF)

// Accent
val Accent = Color(0xFFFFFFFF)
val AccentDeep = Color(0xFFE5E5E6)
val AccentLight = Color(0xFFFFFFFF)

// Status
val ErrorRed = Color(0xFFF97066)
val SuccessGreen = Color(0xFF3DD68C)

/**
 * Conversation avatar tints, in the order the design uses them. Each pair is a
 * (container, content) combination so initials stay legible.
 */
data class AvatarColors(val container: Color, val content: Color)

val AvatarPalette: List<AvatarColors> = listOf(
    AvatarColors(Color(0xFFEDEAFE), Color(0xFF6C5CE7)),
    AvatarColors(Color(0xFF3A2A1C), Color(0xFFE8833A)),
    AvatarColors(Color(0xFF1C2E22), Color(0xFF2FA36B)),
    AvatarColors(Color(0xFF1D2740), Color(0xFF4A7DFF)),
    AvatarColors(Color(0xFF301B27), Color(0xFFD6559C)),
)

fun avatarColorsFor(seed: String): AvatarColors {
    val index = ((seed.hashCode() % AvatarPalette.size) + AvatarPalette.size) % AvatarPalette.size
    return AvatarPalette[index]
}

/**
 * Honey's honey accent. Used for the voice-mode control in the chat
 * composer so the button reads as the one warm action on an otherwise
 * monochrome surface.
 */
val BrandYellow = Color(0xFFF4B62B)
val OnBrandYellow = Color(0xFF1C1400)

// Legacy aliases kept so existing references keep compiling.
val Ink950 = Canvas
val Ink900 = SurfaceColor
val Ink850 = SurfaceColor
val Ink800 = SurfaceRaised
val Ink700 = SurfaceRaised
val Ink600 = SurfaceRaised
val Ink500 = SurfaceRaised
val Mist300 = Muted
val Mist200 = Ink
val Mist100 = Ink
val Hairline = Color(0xFFE5E5E6)
val Border = Color(0xFF242526)
val BorderStrong = Color(0xFF2E2F31)
val AccentForeground = Color(0xFF0B0B0C)
