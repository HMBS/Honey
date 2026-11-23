package com.aichat.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.aichat.app.domain.model.ThemeMode

/**
 * Radii kept from the existing layout so menus and settings keep their shapes.
 * Linear's palette and Inter type carry the restyle.
 */
val AiChatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Monochrome surface gradient used for primary calls to action and the logo. */
fun accentGradient(reverse: Boolean = false): Brush = Brush.linearGradient(
    colors = if (reverse) listOf(Accent, AccentDeep) else listOf(AccentDeep, Accent),
)

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = AccentForeground,
    primaryContainer = AccentContainer,
    onPrimaryContainer = Ink,
    secondary = SurfaceRaised,
    onSecondary = Ink,
    secondaryContainer = SurfaceRaised,
    onSecondaryContainer = Ink,
    tertiary = Accent,
    onTertiary = AccentForeground,
    background = Canvas,
    onBackground = Ink,
    surface = SurfaceColor,
    onSurface = Ink,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Canvas,
    surfaceContainerLow = Color(0xFF0B0C0D),
    surfaceContainer = SurfaceColor,
    surfaceContainerHigh = SurfaceRaised,
    surfaceContainerHighest = Color(0xFF2A2B2C),
    outline = Color(0xFF3A3B3D),
    outlineVariant = Color(0xFF242526),
    error = ErrorRed,
    onError = Color(0xFF2A0B0B),
    errorContainer = Color(0xFF3A1518),
    onErrorContainer = Color(0xFFFFB4AB),
    inverseSurface = Ink,
    inverseOnSurface = Canvas,
    inversePrimary = AccentDeep,
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D1D1D),
    onPrimary = White,
    primaryContainer = Color(0xFFE9E9E9),
    onPrimaryContainer = Color(0xFF1D1D1D),
    secondary = Color(0xFF707070),
    onSecondary = White,
    secondaryContainer = Color(0xFFE9E9E9),
    onSecondaryContainer = Color(0xFF1D1D1D),
    tertiary = Color(0xFF707070),
    onTertiary = White,
    background = Color(0xFFFBFBFB),
    onBackground = Color(0xFF1D1D1D),
    surface = Color(0xFFF1F1F1),
    onSurface = Color(0xFF1D1D1D),
    surfaceVariant = Color(0xFFE9E9E9),
    onSurfaceVariant = Color(0xFF707070),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFF1F1F1),
    surfaceContainerHigh = Color(0xFFE9E9E9),
    surfaceContainerHighest = Color(0xFFE2E2E2),
    outline = Color(0xFFD8D8D8),
    outlineVariant = Color(0xFFE5E5E5),
    error = Color(0xFFB3261E),
    onError = White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF1D1D1D),
    inverseOnSurface = Color(0xFFFBFBFB),
    inversePrimary = Color(0xFFFFFFFF),
    scrim = Color(0xFF000000),
)

@Composable
fun AiChatTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AiChatTypography,
        shapes = AiChatShapes,
        content = content,
    )
}
