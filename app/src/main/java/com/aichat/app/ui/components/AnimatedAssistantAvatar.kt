package com.aichat.app.ui.components

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.aichat.app.R
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition

/**
 * Assistant avatar shown on an empty conversation. The animated bee is a
 * transparent looping WebP derived from the supplied character clip. While
 * voice mode is active the supplied Lottie aura plays behind it.
 *
 * The aura clock is driven by [withFrameNanos] rather than Compose's infinite
 * transition. That keeps it moving when the device's animation scale is 0,
 * which is common on Pixel devices with animations turned off.
 */
@Composable
fun AnimatedAssistantAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    voiceMode: Boolean = false,
) {
    var auraElapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(voiceMode) {
        if (!voiceMode) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> auraElapsedMs = (now - start) / 1_000_000L }
        }
    }

    val aura by rememberLottieComposition(
        spec = LottieCompositionSpec.Asset("animation_dark_yellow.lottie"),
    )
    val auraDurationMs = (aura?.duration?.takeIf { it > 0f } ?: 2_000f).toLong()
    val auraProgress = (auraElapsedMs % auraDurationMs).toFloat() / auraDurationMs.toFloat()

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (voiceMode && aura != null) {
            LottieAnimation(
                composition = aura,
                progress = { auraProgress },
                modifier = Modifier.requiredSize(size * AURA_SCALE),
            )
        }
        AssistantBee()
    }
}

/**
 * The source clip has a black background, so it is bundled as a 20 second
 * ping-pong WebP with the black keyed to alpha. That keeps the loop seamless
 * and lets the bee sit directly on the app canvas. Coil's ImageDecoder path
 * animates it on API 28+; older devices keep the original static bitmap.
 */
@Composable
private fun AssistantBee() {
    val placeholder = painterResource(R.drawable.ic_helping_bee)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        Image(
            painter = placeholder,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(R.raw.bee_avatar)
            .decoderFactory(ImageDecoderDecoder.Factory())
            .build(),
        placeholder = placeholder,
        error = placeholder,
        fallback = placeholder,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )
}

private const val AURA_SCALE = 2.4f
