package com.aichat.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aichat.app.R
import com.aichat.app.domain.model.ProviderType

/**
 * Brand colour behind each provider mark. White-only glyphs are used for every
 * provider, so these all need to stay dark enough for contrast.
 */
private val providerBrandColor: Map<ProviderType, Color> = mapOf(
    ProviderType.OPENAI to Color(0xFF412991),
    ProviderType.ANTHROPIC to Color(0xFF191919),
    ProviderType.GEMINI to Color(0xFF8E75B2),
    ProviderType.AZURE_OPENAI to Color(0xFF0078D4),
    ProviderType.DEEPSEEK to Color(0xFF5786FE),
    ProviderType.MOONSHOT to Color(0xFFC2703A),
    ProviderType.MINIMAX to Color(0xFFE73562),
    ProviderType.GROQ to Color(0xFFF43E01),
    ProviderType.OPENROUTER to Color(0xFF334155),
    ProviderType.OLLAMA to Color(0xFF000000),
    ProviderType.LM_STUDIO to Color(0xFF2F6F5E),
)

/** Drawable for each provider mark, or null when the provider has no brand icon. */
private fun providerIconRes(provider: ProviderType): Int? = when (provider) {
    ProviderType.OPENAI -> R.drawable.ic_provider_openai
    ProviderType.ANTHROPIC -> R.drawable.ic_provider_anthropic
    ProviderType.GEMINI -> R.drawable.ic_provider_gemini
    ProviderType.AZURE_OPENAI -> R.drawable.ic_provider_azure
    ProviderType.DEEPSEEK -> R.drawable.ic_provider_deepseek
    ProviderType.MOONSHOT -> R.drawable.ic_provider_kimi
    ProviderType.MINIMAX -> R.drawable.ic_provider_minimax
    ProviderType.GROQ -> R.drawable.ic_provider_groq
    ProviderType.OPENROUTER -> R.drawable.ic_provider_openrouter
    ProviderType.OLLAMA -> R.drawable.ic_provider_ollama
    ProviderType.LM_STUDIO -> R.drawable.ic_provider_lmstudio
    ProviderType.CUSTOM -> null
    ProviderType.HERMES -> null
}

/**
 * Circular provider avatar. Uses the brand mark on a brand-coloured disc, and
 * falls back to the initials avatar for providers without an icon.
 */
@Composable
fun ProviderAvatar(
    provider: ProviderType,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    contentDescription: String? = null,
) {
    val iconRes = providerIconRes(provider)
    if (iconRes == null) {
        InitialsAvatar(
            text = provider.shortName,
            seed = provider.name,
            modifier = modifier,
            size = size,
        )
        return
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(providerBrandColor[provider] ?: Color(0xFF2A2A2E)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}
