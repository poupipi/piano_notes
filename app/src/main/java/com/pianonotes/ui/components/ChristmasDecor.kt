package com.pianonotes.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * Rich, luminous Christmas Tree centerpiece with starry winter sky, golden garland swoops,
 * twinkling fairy lights, snowy ground, and bouncy pop-in ornaments.
 *
 * Automatically scales ornament sizes cleanly to the container height (works both as
 * the ~195dp live hero tree on GameScreen and the ~340dp showcase on TreeScreen).
 */
@Composable
fun ChristmasTreeGraphic(
    ornaments: List<ChristmasOrnament>,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val twinkleTransition = rememberInfiniteTransition(label = "treeTwinkle")
    val twinkleAlpha by twinkleTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkleAlpha"
    )

    BoxWithConstraints(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    WinterNight,
                    Color(0xFF1A355B),
                    Color(0xFF1D4D4F)
                )
            )
        )
    ) {
        val boxW = maxWidth
        val boxH = maxHeight
        // Keep tree silhouette well-proportioned horizontally even on wide full-width cards
        val treeSpanFraction = (boxH.value / boxW.value.coerceAtLeast(1f)).coerceIn(0.45f, 1.0f)

        SnowfallOverlay(
            flakeColor = Color.White,
            flakeCount = if (compact) 16 else 24
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val treeHalfBase = (size.height * 0.42f).coerceAtMost(size.width * 0.40f)

            // Distant twinkling winter stars in sky
            val skyStars = listOf(
                Offset(0.10f, 0.16f),
                Offset(0.22f, 0.28f),
                Offset(0.14f, 0.44f),
                Offset(0.88f, 0.18f),
                Offset(0.78f, 0.30f),
                Offset(0.90f, 0.48f),
                Offset(0.32f, 0.14f),
                Offset(0.68f, 0.14f)
            )
            skyStars.forEachIndexed { idx, frac ->
                val a = if (idx % 2 == 0) twinkleAlpha * 0.7f else (1.35f - twinkleAlpha) * 0.55f
                drawCircle(
                    color = Color(0xFFFFF8DC).copy(alpha = a.coerceIn(0.2f, 0.85f)),
                    radius = if (compact) 2.5f else 3.8f,
                    center = Offset(size.width * frac.x, size.height * frac.y)
                )
            }

            // Soft golden glow behind the top star when tree is complete (12/12)
            if (ornaments.size >= 12) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            FestiveGoldBright.copy(alpha = 0.55f * twinkleAlpha),
                            Color.Transparent
                        ),
                        center = Offset(cx, size.height * 0.12f),
                        radius = size.height * 0.24f
                    ),
                    radius = size.height * 0.24f,
                    center = Offset(cx, size.height * 0.12f)
                )
            }

            // Snowy ground hills
            drawOval(
                color = Color(0xFFDBEAFE),
                topLeft = Offset(-size.width * 0.08f, size.height * 0.84f),
                size = Size(size.width * 1.16f, size.height * 0.28f)
            )
            drawOval(
                color = Color(0xFFF8FAFC),
                topLeft = Offset(size.width * 0.06f, size.height * 0.86f),
                size = Size(size.width * 0.88f, size.height * 0.26f)
            )

            // Warm tree trunk
            val trunkW = treeHalfBase * 0.34f
            val trunkH = size.height * 0.14f
            drawRoundRect(
                color = Color(0xFF78350F),
                topLeft = Offset(cx - trunkW / 2f, size.height * 0.76f),
                size = Size(trunkW, trunkH),
                cornerRadius = CornerRadius(8f, 8f)
            )

            // 4 lush layered pine tiers for a fuller, storybook Christmas tree
            val tier1 = Path().apply {
                moveTo(cx, size.height * 0.46f)
                lineTo(cx - treeHalfBase, size.height * 0.81f)
                quadraticTo(cx, size.height * 0.86f, cx + treeHalfBase, size.height * 0.81f)
                close()
            }
            val tier2 = Path().apply {
                moveTo(cx, size.height * 0.31f)
                lineTo(cx - treeHalfBase * 0.84f, size.height * 0.64f)
                quadraticTo(cx, size.height * 0.69f, cx + treeHalfBase * 0.84f, size.height * 0.64f)
                close()
            }
            val tier3 = Path().apply {
                moveTo(cx, size.height * 0.19f)
                lineTo(cx - treeHalfBase * 0.64f, size.height * 0.47f)
                quadraticTo(cx, size.height * 0.51f, cx + treeHalfBase * 0.64f, size.height * 0.47f)
                close()
            }
            val tier4 = Path().apply {
                moveTo(cx, size.height * 0.10f)
                lineTo(cx - treeHalfBase * 0.44f, size.height * 0.33f)
                quadraticTo(cx, size.height * 0.36f, cx + treeHalfBase * 0.44f, size.height * 0.33f)
                close()
            }

            drawPath(tier1, color = Color(0xFF0C4A2B))
            drawPath(tier2, color = PineGreen)
            drawPath(tier3, color = PineGreenLight)
            drawPath(tier4, color = Color(0xFF22A058))

            // Golden draped garland ribbons that light up as the child builds their streak!
            val garlandAlpha = if (ornaments.isEmpty()) 0.25f else (0.45f + (ornaments.size / 12f) * 0.50f)
            val garlandStroke = if (compact) 3.2f else 5.0f
            val garlandColor = FestiveGoldBright.copy(alpha = garlandAlpha)

            val garlands = listOf(
                Triple(0.32f, 0.38f, 0.40f),
                Triple(0.50f, 0.58f, 0.62f),
                Triple(0.68f, 0.77f, 0.86f)
            )
            for ((yStartF, yDipF, widthScale) in garlands) {
                val halfW = treeHalfBase * widthScale
                val gPath = Path().apply {
                    moveTo(cx - halfW * 0.88f, size.height * yStartF)
                    quadraticTo(cx, size.height * yDipF, cx + halfW * 0.88f, size.height * (yStartF + 0.03f))
                }
                drawPath(
                    path = gPath,
                    color = garlandColor,
                    style = Stroke(width = garlandStroke, cap = StrokeCap.Round)
                )
            }

            // Twinkling fairy lights across the pine boughs
            if (ornaments.isNotEmpty()) {
                val lightOffsets = listOf(
                    Offset(-0.22f, 0.30f),
                    Offset(0.24f, 0.32f),
                    Offset(-0.46f, 0.48f),
                    Offset(0.02f, 0.50f),
                    Offset(0.46f, 0.49f),
                    Offset(-0.68f, 0.70f),
                    Offset(-0.14f, 0.72f),
                    Offset(0.44f, 0.71f),
                    Offset(0.72f, 0.74f)
                )
                val dotRadius = if (compact) 4.4f else 6.8f
                lightOffsets.forEachIndexed { idx, rel ->
                    val alpha = if (idx % 2 == 0) twinkleAlpha else (1.42f - twinkleAlpha).coerceIn(0.4f, 1f)
                    val color = when (idx % 3) {
                        0 -> FestiveGoldBright
                        1 -> Color(0xFFFF6B81)
                        else -> Color(0xFF93C5FD)
                    }
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = dotRadius,
                        center = Offset(cx + rel.x * treeHalfBase, size.height * rel.y)
                    )
                }
            }
        }

        // Render each active ornament with bouncy pop-in animation scaled cleanly to the tree!
        for (ornament in ornaments) {
            AnimatedOrnamentBadge(
                ornament = ornament,
                boxW = boxW,
                boxH = boxH,
                treeSpanFraction = treeSpanFraction,
                compact = compact
            )
        }
    }
}

@Composable
private fun AnimatedOrnamentBadge(
    ornament: ChristmasOrnament,
    boxW: androidx.compose.ui.unit.Dp,
    boxH: androidx.compose.ui.unit.Dp,
    treeSpanFraction: Float,
    compact: Boolean
) {
    var visible by remember(ornament.id) { mutableStateOf(false) }
    LaunchedEffect(ornament.id) { visible = true }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ornamentPop"
    )

    val isTopStar = ornament.id == "top_star"
    val badgeSize = when {
        compact && isTopStar -> 34.dp
        compact -> 27.dp
        isTopStar -> 46.dp
        else -> 38.dp
    }
    val emojiSp = when {
        compact && isTopStar -> 22.sp
        compact -> 17.sp
        isTopStar -> 29.sp
        else -> 23.sp
    }

    // Center ornaments horizontally within the actual tree silhouette width
    val centeredXFrac = 0.5f + (ornament.treeXFraction - 0.5f) * (treeSpanFraction * 1.15f).coerceAtMost(1f)

    Box(
        modifier = Modifier
            .offset(
                x = boxW * centeredXFrac - badgeSize / 2,
                y = boxH * ornament.treeYFraction - badgeSize / 2
            )
            .size(badgeSize)
            .scale(scale)
            .clip(CircleShape)
            .background(
                if (isTopStar) FestiveGold.copy(alpha = 0.42f)
                else Color.White.copy(alpha = 0.22f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(text = ornament.emoji, fontSize = emojiSp)
    }
}
