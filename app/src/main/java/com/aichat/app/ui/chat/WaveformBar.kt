package com.aichat.app.ui.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun WaveformBar(
    amplitude: Float,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 28,
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waveformPhase",
    )

    Canvas(modifier = modifier.fillMaxWidth().height(44.dp)) {
        val gap = size.width / (barCount * 2f)
        val barWidth = gap
        val maxHeight = size.height
        val level = if (active) amplitude.coerceIn(0.04f, 1f) else 0.06f
        for (i in 0 until barCount) {
            val wave = abs(sin(phase + i * 0.55f))
            val envelope = 0.35f + 0.65f * sin((i + 1f) / barCount * Math.PI).toFloat()
            val h = (maxHeight * (0.10f + level * 0.9f * wave * envelope)).coerceAtLeast(3f)
            val x = i * gap * 2f + gap / 2f
            drawRoundRect(
                color = color.copy(alpha = if (active) 0.9f else 0.35f),
                topLeft = Offset(x, (maxHeight - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
