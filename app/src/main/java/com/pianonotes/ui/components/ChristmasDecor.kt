package com.pianonotes.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.sin

private data class SnowflakeSeed(
    val xFraction: Float,
    val yOffset: Float,
    val radius: Float,
    val speed: Float,
    val drift: Float,
    val alpha: Float
)

/**
 * Gentle, lightweight falling snowflakes overlay for festive winter atmosphere.
 */
@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    flakeColor: Color = Color(0xFF93C5FD),
    flakeCount: Int = 26
) {
    val seeds = remember(flakeCount) {
        List(flakeCount) { idx ->
            val f = idx.toFloat()
            SnowflakeSeed(
                xFraction = ((idx * 37 + 11) % 100) / 100f,
                yOffset = ((idx * 53 + 7) % 100) / 100f,
                radius = 3.5f + (idx % 4) * 2.2f,
                speed = 0.65f + (idx % 5) * 0.16f,
                drift = 14f + (idx % 3) * 10f,
                alpha = 0.20f + (idx % 4) * 0.10f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "snowfall")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snowProgress"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        for (flake in seeds) {
            val yFraction = (flake.yOffset + progress * flake.speed) % 1f
            val sway = sin((yFraction * 6.28318f) + flake.xFraction * 10f) * flake.drift
            val x = (flake.xFraction * size.width + sway).coerceIn(0f, size.width)
            val y = yFraction * size.height
            drawCircle(
                color = flakeColor.copy(alpha = flake.alpha),
                radius = flake.radius,
                center = Offset(x, y)
            )
        }
    }
}
