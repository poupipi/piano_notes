package com.pianonotes.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianonotes.model.ChristmasOrnament
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.FestiveGoldBright
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenLight
import com.pianonotes.ui.theme.WinterNight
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

/**
 * Reusable Christmas Tree view used both in compact live mode on GameScreen
 * and full showcase mode on TreeScreen.
 */
@Composable
fun ChristmasTreeGraphic(
    ornaments: List<ChristmasOrnament>,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val twinkleTransition = rememberInfiniteTransition(label = "treeTwinkle")
    val twinkleAlpha by twinkleTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkleAlpha"
    )

    BoxWithConstraints(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(WinterNight, Color(0xFF1E3A5F), Color(0xFF234E52))
            )
        )
    ) {
        val boxW = maxWidth
        val boxH = maxHeight

        if (!compact) {
            SnowfallOverlay(flakeColor = Color.White, flakeCount = 22)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f

            // Snowy ground mound
            drawOval(
                color = Color(0xFFEFF6FF),
                topLeft = Offset(-size.width * 0.1f, size.height * 0.84f),
                size = Size(size.width * 1.2f, size.height * 0.28f)
            )

            // Tree trunk
            val trunkW = size.width * 0.12f
            val trunkH = size.height * 0.14f
            drawRoundRect(
                color = Color(0xFF78350F),
                topLeft = Offset(cx - trunkW / 2f, size.height * 0.77f),
                size = Size(trunkW, trunkH),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // 3 layered pine tiers
            val bottomTier = Path().apply {
                moveTo(cx, size.height * 0.44f)
                lineTo(cx - size.width * 0.36f, size.height * 0.80f)
                lineTo(cx + size.width * 0.36f, size.height * 0.80f)
                close()
            }
            val midTier = Path().apply {
                moveTo(cx, size.height * 0.27f)
                lineTo(cx - size.width * 0.28f, size.height * 0.60f)
                lineTo(cx + size.width * 0.28f, size.height * 0.60f)
                close()
            }
            val topTier = Path().apply {
                moveTo(cx, size.height * 0.13f)
                lineTo(cx - size.width * 0.20f, size.height * 0.40f)
                lineTo(cx + size.width * 0.20f, size.height * 0.40f)
                close()
            }

            drawPath(bottomTier, color = Color(0xFF0F5132))
            drawPath(midTier, color = PineGreen)
            drawPath(topTier, color = PineGreenLight)

            // Fairy lights glow brighter once ornaments start appearing
            if (ornaments.isNotEmpty()) {
                val lightOffsets = listOf(
                    Offset(0.45f, 0.32f),
                    Offset(0.56f, 0.34f),
                    Offset(0.36f, 0.50f),
                    Offset(0.50f, 0.51f),
                    Offset(0.64f, 0.50f),
                    Offset(0.30f, 0.70f),
                    Offset(0.46f, 0.72f),
                    Offset(0.69f, 0.71f)
                )
                val dotRadius = if (compact) 3.2f else 7f
                lightOffsets.forEachIndexed { idx, frac ->
                    val alpha = if (idx % 2 == 0) twinkleAlpha else (1.45f - twinkleAlpha).coerceIn(0.4f, 1f)
                    val color = when (idx % 3) {
                        0 -> FestiveGoldBright
                        1 -> Color(0xFFFF6B81)
                        else -> Color(0xFF93C5FD)
                    }
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = dotRadius,
                        center = Offset(size.width * frac.x, size.height * frac.y)
                    )
                }
            }
        }

        // Render each active ornament on the tree
        for (ornament in ornaments) {
            val isTopStar = ornament.id == "top_star"
            val badgeSize = when {
                compact && isTopStar -> 20.dp
                compact -> 16.dp
                isTopStar -> 44.dp
                else -> 36.dp
            }
            val emojiSp = when {
                compact && isTopStar -> 13.sp
                compact -> 10.sp
                isTopStar -> 28.sp
                else -> 22.sp
            }
            Box(
                modifier = Modifier
                    .offset(
                        x = boxW * ornament.treeXFraction - badgeSize / 2,
                        y = boxH * ornament.treeYFraction - badgeSize / 2
                    )
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(
                        if (isTopStar) FestiveGold.copy(alpha = 0.38f)
                        else Color.White.copy(alpha = if (compact) 0.16f else 0.22f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(text = ornament.emoji, fontSize = emojiSp)
            }
        }
    }
}
