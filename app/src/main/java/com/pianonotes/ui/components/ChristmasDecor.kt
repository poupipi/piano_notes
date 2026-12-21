package com.pianonotes.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.pianonotes.model.ChristmasOrnament
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.FestiveGoldBright
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenLight
import com.pianonotes.ui.theme.WinterNight
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class BaubleSpec(
    val relX: Float,
    val relY: Float,
    val color: Color
)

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
 * Unified, hand-crafted 24-stage vector Christmas storybook scene:
 * - Stages 1..11: Glossy ornaments hang across the 4-tier Christmas tree on the left
 * - Stage 12: Radiant 5-pointed golden star crowns the tree
 * - Stages 13..16: 4 ribbon-wrapped Christmas presents pile up at the foot of the tree
 * - Stage 17: Cheerful vector Snowman with scarf, carrot nose, and top hat stands beside the tree
 * - Stage 18: Big crimson & gold Santa Sleigh with curved runners and gift sack flies in the sky
 * - Stages 19..22: 4 galloping vector Reindeer attach to the sleigh with golden harness reins,
 *                  led by glowing-nose Rudolphe!
 * - Stage 23: Christmas Elf sits snugly INSIDE the sleigh next to the gift sack
 * - Stage 24: Santa Claus sits INSIDE the front of the sleigh holding the golden reins,
 *             illuminated with a celebratory golden halo & rays; every subsequent note
 *             ([santaGlowLevel] >= 1) intensifies the halo and magic sparkle around Santa & the sleigh!
 */
@Composable
fun ChristmasTreeGraphic(
    ornaments: List<ChristmasOrnament>,
    compact: Boolean = false,
    celebrationPulse: Int = 0,
    santaGlowLevel: Int = 0,
    modifier: Modifier = Modifier
) {
    val stage = ornaments.size.coerceIn(0, 24)

    val twinkleTransition = rememberInfiniteTransition(label = "treeTwinkle")
    val twinkleAlpha by twinkleTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkleAlpha"
    )
    val rayAngleDeg by twinkleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "santaRayAngle"
    )

    // Smoothly intensify the extra halo/glow for notes beyond 24 (25, 26, 27...)
    val extraGlowFactor by animateFloatAsState(
        targetValue = (santaGlowLevel.coerceAtLeast(0).coerceAtMost(12)) / 12f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "santaExtraGlow"
    )

    // Per-note hit animations: bouncy pop-in on newly unlocked stage + sparkle burst
    val hitBurst = remember { Animatable(1f) }
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(celebrationPulse) {
        if (celebrationPulse > 0) {
            launch {
                hitBurst.snapTo(0f)
                hitBurst.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
                )
            }
            launch {
                val startScale = if (stage >= 24 && santaGlowLevel > 0) 1.18f else 0.28f
                popScale.snapTo(startScale)
                popScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    val burstProgress = hitBurst.value
    val activePopScale = popScale.value

    Box(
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
        SnowfallOverlay(
            flakeColor = Color.White,
            flakeCount = if (compact) 16 else 24
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Crescent moon & twinkling winter stars
            drawCrescentMoon(center = Offset(w * 0.08f, h * 0.16f), radius = h * 0.065f)
            val skyStars = listOf(
                Offset(0.16f, 0.12f),
                Offset(0.36f, 0.15f),
                Offset(0.49f, 0.13f),
                Offset(0.64f, 0.16f),
                Offset(0.81f, 0.13f),
                Offset(0.93f, 0.18f),
                Offset(0.42f, 0.28f),
                Offset(0.73f, 0.25f)
            )
            skyStars.forEachIndexed { idx, frac ->
                val a = if (idx % 2 == 0) twinkleAlpha * 0.8f else (1.35f - twinkleAlpha) * 0.55f
                drawCircle(
                    color = Color(0xFFFFF8DC).copy(alpha = a.coerceIn(0.2f, 0.9f)),
                    radius = if (compact) 2.2f else 3.4f,
                    center = Offset(w * frac.x, h * frac.y)
                )
            }

            // 2. Snowy rolling ground hills
            drawOval(
                color = Color(0xFFDBEAFE),
                topLeft = Offset(-w * 0.10f, h * 0.79f),
                size = Size(w * 1.20f, h * 0.34f)
            )
            drawOval(
                color = Color(0xFFF8FAFC),
                topLeft = Offset(w * 0.04f, h * 0.82f),
                size = Size(w * 0.96f, h * 0.30f)
            )

            // 3. LEFT SIDE: Lush 4-tier Christmas Tree (centered at x = 23% of width)
            val treeCx = w * 0.23f
            val treeHalfBase = (h * 0.35f).coerceAtMost(w * 0.18f)
            val treeTopY = h * 0.15f
            val treeBaseY = h * 0.78f

            drawChristmasTree(
                cx = treeCx,
                topY = treeTopY,
                baseY = treeBaseY,
                halfBase = treeHalfBase,
                stage = stage,
                twinkleAlpha = twinkleAlpha,
                compact = compact,
                newestPopScale = if (stage in 1..12 && santaGlowLevel == 0) activePopScale else 1f
            )

            // 4. Stages 13..16: Wrapped presents piled snugly at the foot of the tree!
            if (stage >= 13) {
                val gLeft = treeCx - treeHalfBase * 0.95f
                val gBottom = h * 0.88f
                val gW = treeHalfBase * 0.56f
                val gH = h * 0.13f
                val s = if (stage == 13 && santaGlowLevel == 0) activePopScale else 1f
                withTransform({ scale(s, s, pivot = Offset(gLeft + gW / 2f, gBottom - gH / 2f)) }) {
                    drawWrappedGift(
                        left = gLeft,
                        bottomY = gBottom,
                        width = gW,
                        height = gH,
                        boxColor = ChristmasRed,
                        ribbonColor = FestiveGoldBright
                    )
                }
            }
            if (stage >= 14) {
                val gLeft = treeCx + treeHalfBase * 0.35f
                val gBottom = h * 0.88f
                val gW = treeHalfBase * 0.58f
                val gH = h * 0.14f
                val s = if (stage == 14 && santaGlowLevel == 0) activePopScale else 1f
                withTransform({ scale(s, s, pivot = Offset(gLeft + gW / 2f, gBottom - gH / 2f)) }) {
                    drawWrappedGift(
                        left = gLeft,
                        bottomY = gBottom,
                        width = gW,
                        height = gH,
                        boxColor = Color(0xFF2563EB),
                        ribbonColor = Color(0xFFE2E8F0)
                    )
                }
            }
            if (stage >= 15) {
                val gLeft = treeCx - treeHalfBase * 0.36f
                val gBottom = h * 0.91f
                val gW = treeHalfBase * 0.52f
                val gH = h * 0.15f
                val s = if (stage == 15 && santaGlowLevel == 0) activePopScale else 1f
                withTransform({ scale(s, s, pivot = Offset(gLeft + gW / 2f, gBottom - gH / 2f)) }) {
                    drawWrappedGift(
                        left = gLeft,
                        bottomY = gBottom,
                        width = gW,
                        height = gH,
                        boxColor = PineGreenLight,
                        ribbonColor = ChristmasRed
                    )
                }
            }
            if (stage >= 16) {
                val gLeft = treeCx + treeHalfBase * 0.02f
                val gBottom = h * 0.92f
                val gW = treeHalfBase * 0.44f
                val gH = h * 0.11f
                val s = if (stage == 16 && santaGlowLevel == 0) activePopScale else 1f
                withTransform({ scale(s, s, pivot = Offset(gLeft + gW / 2f, gBottom - gH / 2f)) }) {
                    drawWrappedGift(
                        left = gLeft,
                        bottomY = gBottom,
                        width = gW,
                        height = gH,
                        boxColor = FestiveGold,
                        ribbonColor = ChristmasRed
                    )
                }
            }

            // 5. Stage 17: Cheerful vector Snowman standing beside the tree!
            if (stage >= 17) {
                val snowCx = treeCx + treeHalfBase * 1.32f
                val snowGroundY = h * 0.86f
                val snowH = h * 0.24f
                val s = if (stage == 17 && santaGlowLevel == 0) activePopScale else 1f
                withTransform({ scale(s, s, pivot = Offset(snowCx, snowGroundY - snowH * 0.45f)) }) {
                    drawSnowman(
                        cx = snowCx,
                        groundY = snowGroundY,
                        scaleH = snowH
                    )
                }
            }

            // 6. RIGHT SKY: Big connected Santa Sleigh + 4 Attached Reindeer + Elf + Santa!
            if (stage >= 18) {
                drawFlyingSleighAndTeam(
                    stage = stage,
                    twinkleAlpha = twinkleAlpha,
                    rayAngleDeg = rayAngleDeg,
                    santaGlowLevel = santaGlowLevel,
                    extraGlowFactor = extraGlowFactor,
                    newestPopScale = activePopScale,
                    hitBurst = burstProgress,
                    compact = compact
                )
            }

            // 7. Celebratory sparkle burst on the newly incremented stage (or Santa/sleigh at 24+)!
            if (celebrationPulse > 0 && stage >= 1 && burstProgress < 0.99f) {
                val burstCenter = stageFocusPoint(
                    stage = stage,
                    w = w,
                    h = h,
                    treeCx = treeCx,
                    treeTopY = treeTopY,
                    treeBaseY = treeBaseY,
                    treeHalfBase = treeHalfBase
                )
                val isGrandSantaBurst = stage >= 24
                drawCelebrationBurst(
                    center = burstCenter,
                    progress = burstProgress,
                    maxRadius = if (isGrandSantaBurst) {
                        (h * (0.28f + extraGlowFactor * 0.12f)).coerceAtMost(w * 0.30f)
                    } else {
                        (h * 0.14f).coerceAtMost(w * 0.14f)
                    },
                    isGrandFinale = isGrandSantaBurst,
                    compact = compact
                )
            }
        }
    }
}

private fun DrawScope.drawCrescentMoon(center: Offset, radius: Float) {
    drawCircle(color = Color(0xFFFEF08A), radius = radius, center = center)
    drawCircle(
        color = WinterNight,
        radius = radius * 0.85f,
        center = Offset(center.x + radius * 0.38f, center.y - radius * 0.12f)
    )
}

private fun DrawScope.drawChristmasTree(
    cx: Float,
    topY: Float,
    baseY: Float,
    halfBase: Float,
    stage: Int,
    twinkleAlpha: Float,
    compact: Boolean,
    newestPopScale: Float = 1f
) {
    val treeH = baseY - topY

    // Tree trunk
    val trunkW = halfBase * 0.34f
    val trunkH = treeH * 0.17f
    drawRoundRect(
        color = Color(0xFF78350F),
        topLeft = Offset(cx - trunkW / 2f, baseY - trunkH * 0.3f),
        size = Size(trunkW, trunkH),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // 4 layered pine tiers
    fun tier(topFrac: Float, botFrac: Float, widthFrac: Float, color: Color) {
        val y0 = topY + treeH * topFrac
        val y1 = topY + treeH * botFrac
        val hw = halfBase * widthFrac
        val p = Path().apply {
            moveTo(cx, y0)
            lineTo(cx - hw, y1)
            quadraticTo(cx, y1 + treeH * 0.06f, cx + hw, y1)
            close()
        }
        drawPath(p, color = color)
    }

    tier(0.50f, 1.00f, 1.00f, Color(0xFF0C4A2B))
    tier(0.32f, 0.78f, 0.84f, PineGreen)
    tier(0.16f, 0.56f, 0.65f, PineGreenLight)
    tier(0.00f, 0.36f, 0.44f, Color(0xFF22A058))

    // Golden garlands draping across tiers
    val treeRatio = (stage.coerceAtMost(12) / 12f)
    val garlandColor = FestiveGoldBright.copy(alpha = 0.28f + treeRatio * 0.65f)
    val garlandStroke = if (compact) 2.6f else 4.0f
    val garlandSpecs = listOf(
        Triple(0.30f, 0.38f, 0.38f),
        Triple(0.52f, 0.62f, 0.62f),
        Triple(0.75f, 0.87f, 0.86f)
    )
    for ((yF, dipF, wF) in garlandSpecs) {
        val hw = halfBase * wF
        val p = Path().apply {
            moveTo(cx - hw * 0.86f, topY + treeH * yF)
            quadraticTo(cx, topY + treeH * dipF, cx + hw * 0.86f, topY + treeH * (yF + 0.04f))
        }
        drawPath(p, color = garlandColor, style = Stroke(width = garlandStroke, cap = StrokeCap.Round))
    }

    // Stages 1..11: Glossy vector Christmas ornaments placed neatly on the tree
    val baubles = TREE_BAUBLES

    val baubleRadius = (halfBase * 0.135f).coerceIn(5.5f, 13f)
    for (i in 0 until stage.coerceAtMost(baubles.size)) {
        val b = baubles[i]
        val pos = Offset(cx + b.relX * halfBase, topY + treeH * b.relY)
        val isNewest = (i == stage - 1 && stage <= baubles.size)
        val r = if (isNewest) baubleRadius * newestPopScale else baubleRadius
        // Soft warm glow
        drawCircle(
            color = b.color.copy(alpha = 0.35f * twinkleAlpha),
            radius = r * 1.45f,
            center = pos
        )
        // Main bauble sphere
        drawCircle(color = b.color, radius = r, center = pos)
        // Specular highlight dot
        drawCircle(
            color = Color.White.copy(alpha = 0.80f),
            radius = r * 0.30f,
            center = Offset(pos.x - r * 0.30f, pos.y - r * 0.30f)
        )
    }

    // Stage 12: Glowing 5-pointed Golden Star crowning the tree!
    if (stage >= 12) {
        val starCenter = Offset(cx, topY - baubleRadius * 0.35f)
        val starScale = if (stage == 12) newestPopScale else 1f
        val r = baubleRadius * starScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(FestiveGoldBright.copy(alpha = 0.72f * twinkleAlpha), Color.Transparent),
                center = starCenter,
                radius = r * 3.4f
            ),
            radius = r * 3.4f,
            center = starCenter
        )
        drawFivePointStar(
            center = starCenter,
            outerRadius = r * 1.65f,
            innerRadius = r * 0.72f,
            color = FestiveGoldBright
        )
    }
}

private fun DrawScope.drawFivePointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color
) {
    val path = Path()
    for (i in 0 until 10) {
        val angle = -PI / 2.0 + i * (PI / 5.0)
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

private fun DrawScope.drawWrappedGift(
    left: Float,
    bottomY: Float,
    width: Float,
    height: Float,
    boxColor: Color,
    ribbonColor: Color
) {
    val top = bottomY - height
    // Box body
    drawRoundRect(
        color = boxColor,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(4f, 4f)
    )
    // Vertical ribbon
    val ribbonW = width * 0.20f
    drawRect(
        color = ribbonColor,
        topLeft = Offset(left + (width - ribbonW) / 2f, top),
        size = Size(ribbonW, height)
    )
    // Horizontal ribbon
    val ribbonH = height * 0.20f
    drawRect(
        color = ribbonColor,
        topLeft = Offset(left, top + (height - ribbonH) / 2f),
        size = Size(width, ribbonH)
    )
    // Top bow loops
    val bowCenterX = left + width / 2f
    val bowR = width * 0.16f
    drawCircle(color = ribbonColor, radius = bowR, center = Offset(bowCenterX - bowR * 0.85f, top - bowR * 0.35f))
    drawCircle(color = ribbonColor, radius = bowR, center = Offset(bowCenterX + bowR * 0.85f, top - bowR * 0.35f))
}

private fun DrawScope.drawSnowman(cx: Float, groundY: Float, scaleH: Float) {
    val rBot = scaleH * 0.30f
    val rTop = scaleH * 0.20f
    val botCenter = Offset(cx, groundY - rBot * 0.85f)
    val topCenter = Offset(cx, botCenter.y - rBot - rTop * 0.65f)

    // Snow body & head
    drawCircle(color = Color(0xFFF8FAFC), radius = rBot, center = botCenter)
    drawCircle(color = Color(0xFFFFFFFF), radius = rTop, center = topCenter)

    // Red scarf around neck
    val neckY = topCenter.y + rTop * 0.72f
    drawLine(
        color = ChristmasRed,
        start = Offset(cx - rTop * 0.95f, neckY),
        end = Offset(cx + rTop * 0.95f, neckY),
        strokeWidth = rTop * 0.42f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = ChristmasRed,
        start = Offset(cx + rTop * 0.55f, neckY),
        end = Offset(cx + rTop * 0.95f, neckY + rBot * 0.80f),
        strokeWidth = rTop * 0.34f,
        cap = StrokeCap.Round
    )

    // Coal eyes & buttons
    val dotR = (rTop * 0.14f).coerceAtLeast(1.8f)
    drawCircle(color = Color(0xFF0F172A), radius = dotR, center = Offset(cx - rTop * 0.32f, topCenter.y - rTop * 0.18f))
    drawCircle(color = Color(0xFF0F172A), radius = dotR, center = Offset(cx + rTop * 0.32f, topCenter.y - rTop * 0.18f))
    drawCircle(color = Color(0xFF0F172A), radius = dotR, center = Offset(cx, botCenter.y - rBot * 0.22f))
    drawCircle(color = Color(0xFF0F172A), radius = dotR, center = Offset(cx, botCenter.y + rBot * 0.22f))

    // Carrot nose
    val nose = Path().apply {
        moveTo(cx, topCenter.y + rTop * 0.05f)
        lineTo(cx + rTop * 0.95f, topCenter.y + rTop * 0.20f)
        lineTo(cx, topCenter.y + rTop * 0.32f)
        close()
    }
    drawPath(nose, color = Color(0xFFF97316))

    // Little black top hat
    val hatY = topCenter.y - rTop * 0.85f
    drawLine(
        color = Color(0xFF0F172A),
        start = Offset(cx - rTop * 0.95f, hatY),
        end = Offset(cx + rTop * 0.95f, hatY),
        strokeWidth = rTop * 0.22f,
        cap = StrokeCap.Round
    )
    drawRoundRect(
        color = Color(0xFF0F172A),
        topLeft = Offset(cx - rTop * 0.58f, hatY - rTop * 0.85f),
        size = Size(rTop * 1.16f, rTop * 0.82f),
        cornerRadius = CornerRadius(3f, 3f)
    )
}

/**
 * Draws the BIG connected Santa Sleigh (stage 18), 4 galloping Reindeer hitched in front
 * by golden reins (stages 19..22), the Christmas Elf seated INSIDE the sleigh (stage 23),
 * and Santa Claus seated INSIDE the sleigh holding the reins (stage 24)!
 */
private fun DrawScope.drawFlyingSleighAndTeam(
    stage: Int,
    twinkleAlpha: Float,
    rayAngleDeg: Float,
    santaGlowLevel: Int,
    extraGlowFactor: Float,
    newestPopScale: Float,
    hitBurst: Float,
    compact: Boolean
) {
    val w = size.width
    val h = size.height

    // Sleigh geometry on right-center sky
    val sleighLeft = w * 0.43f
    val sleighRight = w * 0.65f
    val sleighW = sleighRight - sleighLeft
    val sleighSeatY = h * 0.56f
    val sleighBottomY = h * 0.65f
    val runnerY = h * 0.71f
    val prowTip = Offset(sleighRight + sleighW * 0.04f, sleighSeatY - h * 0.01f)
    val sleighCenter = Offset((sleighLeft + sleighRight) / 2f, sleighSeatY - h * 0.03f)
    val santaSeatX = sleighLeft + sleighW * 0.69f
    val santaUnit = sleighW * 0.26f
    val santaGlowCenter = Offset(santaSeatX, sleighSeatY - santaUnit * 0.68f)

    // Radiant luminous celebration around Santa & the sleigh at stage 24,
    // intensifying progressively with every extra note (santaGlowLevel = 1, 2, 3...)!
    if (stage >= 24) {
        drawSantaAndSleighRadiance(
            sleighCenter = sleighCenter,
            santaCenter = santaGlowCenter,
            sleighW = sleighW,
            twinkleAlpha = twinkleAlpha,
            rayAngleDeg = rayAngleDeg,
            santaGlowLevel = santaGlowLevel,
            extraGlowFactor = extraGlowFactor,
            hitBurst = hitBurst,
            compact = compact
        )
    }

    // Golden magic stardust trail drifting behind the sleigh (brighter & fuller at 24+)
    val trailDots = listOf(
        Offset(sleighLeft - w * 0.02f, runnerY - h * 0.02f),
        Offset(sleighLeft - w * 0.05f, runnerY + h * 0.01f),
        Offset(sleighLeft - w * 0.08f, runnerY - h * 0.03f),
        Offset(sleighLeft - w * 0.04f, sleighSeatY + h * 0.02f),
        Offset(sleighLeft - w * 0.11f, runnerY - h * 0.01f),
        Offset(sleighLeft - w * 0.07f, sleighSeatY - h * 0.01f)
    )
    val visibleTrailCount = if (stage >= 24) trailDots.size else 4
    val trailScaleBoost = if (stage >= 24) 1.15f + extraGlowFactor * 0.55f else 1f
    for (idx in 0 until visibleTrailCount) {
        val p = trailDots[idx]
        val alpha = ((0.38f + (idx % 2) * 0.45f) * twinkleAlpha + if (stage >= 24) 0.15f * extraGlowFactor else 0f)
            .coerceIn(0f, 1f)
        drawCircle(
            color = if (idx % 3 == 0 && stage >= 24) Color(0xFFFFFBEB).copy(alpha = alpha) else FestiveGoldBright.copy(alpha = alpha),
            radius = (if (compact) 2.8f else 4.2f) * trailScaleBoost,
            center = p
        )
    }

    // --- 4 Reindeer positions flying in front of the sleigh (stages 19..22) ---
    val reindeerCount = (stage - 18).coerceIn(0, 4)
    val reindeerPositions = listOf(
        Offset(w * 0.72f, h * 0.55f), // 19: Éclair (closest to sleigh)
        Offset(w * 0.79f, h * 0.50f), // 20: Comète
        Offset(w * 0.86f, h * 0.44f), // 21: Tonnerre
        Offset(w * 0.93f, h * 0.37f)  // 22: Rudolphe leading with glowing red nose!
    )
    val deerScale = (h * 0.14f).coerceAtMost(w * 0.075f)

    // Draw golden harness reins FIRST (so they connect cleanly from sleigh prow / Santa's hands to every reindeer!)
    val reinOrigin = if (stage >= 24) {
        Offset(sleighLeft + sleighW * 0.74f, sleighSeatY - h * 0.04f) // Santa's hands!
    } else {
        prowTip
    }
    if (reindeerCount > 0) {
        val reinStroke = if (compact) 2.2f else 3.2f
        val reinPath = Path().apply {
            moveTo(reinOrigin.x, reinOrigin.y)
            for (i in 0 until reindeerCount) {
                val collar = Offset(
                    reindeerPositions[i].x + deerScale * 0.18f,
                    reindeerPositions[i].y - deerScale * 0.08f
                )
                val prev = if (i == 0) reinOrigin else Offset(
                    reindeerPositions[i - 1].x + deerScale * 0.18f,
                    reindeerPositions[i - 1].y - deerScale * 0.08f
                )
                quadraticTo(
                    (prev.x + collar.x) / 2f,
                    maxOf(prev.y, collar.y) + h * 0.03f,
                    collar.x,
                    collar.y
                )
            }
        }
        if (stage >= 24) {
            // Soft golden glow along the reins once Santa holds them
            drawPath(
                path = reinPath,
                color = FestiveGoldBright.copy(alpha = (0.35f + extraGlowFactor * 0.40f) * twinkleAlpha),
                style = Stroke(width = reinStroke * (2.4f + extraGlowFactor * 0.8f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        drawPath(
            path = reinPath,
            color = if (stage >= 24) Color(0xFFFFF59D) else FestiveGoldBright.copy(alpha = 0.92f),
            style = Stroke(width = reinStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Draw each attached Reindeer (newest reindeer pops in with spring scale)
    for (i in 0 until reindeerCount) {
        val deerStage = 19 + i
        val s = if (stage == deerStage && santaGlowLevel == 0) newestPopScale else 1f
        withTransform({ scale(s, s, pivot = reindeerPositions[i]) }) {
            drawReindeer(
                center = reindeerPositions[i],
                scale = deerScale,
                isRudolph = (i == 3),
                twinkleAlpha = twinkleAlpha
            )
        }
    }

    // Wrap the sleigh + passengers in a gentle pop scale on stage 18 arrival (or subtle celebration bounce at 24+)
    val sleighPop = when {
        stage == 18 && santaGlowLevel == 0 -> newestPopScale
        stage >= 24 && santaGlowLevel > 0 -> 1f + (newestPopScale - 1f) * 0.35f
        else -> 1f
    }

    withTransform({ scale(sleighPop, sleighPop, pivot = sleighCenter) }) {
        // --- PASSENGERS SEATED INSIDE THE SLEIGH (drawn before the sleigh's front side panel!) ---
        // 1. Overflowing brown gift sack in the back of the sleigh (stage 18+)
        val sackCenter = Offset(sleighLeft + sleighW * 0.22f, sleighSeatY - h * 0.03f)
        drawCircle(
            color = Color(0xFF92400E),
            radius = sleighW * 0.17f,
            center = sackCenter
        )
        // Little colorful gift peeking out of the sack
        drawRoundRect(
            color = PineGreenLight,
            topLeft = Offset(sackCenter.x - sleighW * 0.11f, sackCenter.y - sleighW * 0.20f),
            size = Size(sleighW * 0.12f, sleighW * 0.12f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawRoundRect(
            color = FestiveGoldBright,
            topLeft = Offset(sackCenter.x + sleighW * 0.01f, sackCenter.y - sleighW * 0.18f),
            size = Size(sleighW * 0.10f, sleighW * 0.10f),
            cornerRadius = CornerRadius(2f, 2f)
        )

        // 2. Stage 23: Christmas Elf seated INSIDE the sleigh (middle seat)!
        if (stage >= 23) {
            val elfX = sleighLeft + sleighW * 0.44f
            val elfScale = if (stage == 23 && santaGlowLevel == 0) newestPopScale else 1f
            withTransform({ scale(elfScale, elfScale, pivot = Offset(elfX, sleighSeatY - sleighW * 0.10f)) }) {
                drawElfInSleigh(
                    seatX = elfX,
                    seatY = sleighSeatY,
                    unit = sleighW * 0.22f
                )
            }
        }

        // 3. Stage 24: SANTA CLAUS seated INSIDE the front of the sleigh holding the reins!
        if (stage >= 24) {
            // Concentrated bright warm-white & gold celebration halo right behind Santa!
            val santaHaloR = santaUnit * (2.35f + extraGlowFactor * 1.15f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFDF0).copy(alpha = (0.82f + extraGlowFactor * 0.16f).coerceAtMost(0.98f)),
                        FestiveGoldBright.copy(alpha = (0.52f + extraGlowFactor * 0.28f) * twinkleAlpha),
                        Color.Transparent
                    ),
                    center = santaGlowCenter,
                    radius = santaHaloR
                ),
                radius = santaHaloR,
                center = santaGlowCenter
            )

            val santaScale = if (santaGlowLevel == 0) newestPopScale else 1f + (newestPopScale - 1f) * 0.6f
            withTransform({ scale(santaScale, santaScale, pivot = santaGlowCenter) }) {
                drawSantaInSleigh(
                    seatX = santaSeatX,
                    seatY = sleighSeatY,
                    unit = santaUnit
                )
            }
        }

        // --- SLEIGH BODY & RUNNERS (drawn over lower torsos so Elf & Santa sit truly INSIDE!) ---
        val runnerStroke = if (compact) 3.4f else 5.2f

        // Struts connecting sleigh body to golden runner
        drawLine(
            color = FestiveGold,
            start = Offset(sleighLeft + sleighW * 0.22f, sleighBottomY - 2f),
            end = Offset(sleighLeft + sleighW * 0.20f, runnerY),
            strokeWidth = runnerStroke * 0.75f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = FestiveGold,
            start = Offset(sleighRight - sleighW * 0.18f, sleighBottomY - 2f),
            end = Offset(sleighRight - sleighW * 0.12f, runnerY),
            strokeWidth = runnerStroke * 0.75f,
            cap = StrokeCap.Round
        )

        // Sweeping golden runner with curled front tip
        val runnerPath = Path().apply {
            moveTo(sleighLeft - sleighW * 0.04f, runnerY)
            lineTo(sleighRight + sleighW * 0.04f, runnerY)
            cubicTo(
                sleighRight + sleighW * 0.16f, runnerY,
                sleighRight + sleighW * 0.18f, runnerY - h * 0.10f,
                sleighRight + sleighW * 0.07f, runnerY - h * 0.10f
            )
        }
        if (stage >= 24) {
            drawPath(
                path = runnerPath,
                color = FestiveGoldBright.copy(alpha = (0.40f + extraGlowFactor * 0.45f) * twinkleAlpha),
                style = Stroke(width = runnerStroke * (2.2f + extraGlowFactor * 0.9f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        drawPath(
            path = runnerPath,
            color = if (stage >= 24) Color(0xFFFFF59D) else FestiveGoldBright,
            style = Stroke(width = runnerStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Sculpted crimson-red sleigh hull (high curved back, low seat dip, swept golden prow)
        val hullPath = Path().apply {
            moveTo(sleighLeft, sleighSeatY - h * 0.09f) // High back curl
            cubicTo(
                sleighLeft - sleighW * 0.06f, sleighBottomY,
                sleighLeft + sleighW * 0.10f, sleighBottomY + h * 0.02f,
                sleighLeft + sleighW * 0.28f, sleighBottomY + h * 0.01f
            )
            lineTo(sleighRight - sleighW * 0.05f, sleighBottomY)
            cubicTo(
                sleighRight + sleighW * 0.08f, sleighBottomY - h * 0.02f,
                sleighRight + sleighW * 0.10f, sleighSeatY - h * 0.05f,
                prowTip.x, prowTip.y
            )
            // Top rim dipping cleanly across the passenger seat
            cubicTo(
                sleighRight - sleighW * 0.12f, sleighSeatY + h * 0.03f,
                sleighLeft + sleighW * 0.30f, sleighSeatY + h * 0.04f,
                sleighLeft + sleighW * 0.10f, sleighSeatY - h * 0.07f
            )
            close()
        }
        if (stage >= 24) {
            // Radiant outer golden rim glow on the sleigh hull, intensifying with extra hits!
            drawPath(
                hullPath,
                color = FestiveGoldBright.copy(alpha = (0.42f + extraGlowFactor * 0.45f) * twinkleAlpha),
                style = Stroke(width = (if (compact) 6.5f else 9.5f) * (1f + extraGlowFactor * 0.55f), join = StrokeJoin.Round)
            )
        }
        drawPath(hullPath, color = ChristmasRed)
        drawPath(
            hullPath,
            color = if (stage >= 24) Color(0xFFFFF59D) else FestiveGoldBright,
            style = Stroke(width = if (compact) 2.4f else 3.6f, join = StrokeJoin.Round)
        )
    }

    // Foreground twinkling 4-point golden-white stars around Santa, sleigh & reindeer at 24+!
    if (stage >= 24) {
        drawSantaCelebrationSparkles(
            sleighCenter = sleighCenter,
            santaCenter = santaGlowCenter,
            sleighW = sleighW,
            h = h,
            twinkleAlpha = twinkleAlpha,
            rayAngleDeg = rayAngleDeg,
            santaGlowLevel = santaGlowLevel,
            extraGlowFactor = extraGlowFactor,
            compact = compact
        )
    }
}

private fun DrawScope.drawElfInSleigh(seatX: Float, seatY: Float, unit: Float) {
    // Green elf tunic
    drawRoundRect(
        color = PineGreenLight,
        topLeft = Offset(seatX - unit * 0.50f, seatY - unit * 0.45f),
        size = Size(unit * 1.00f, unit * 0.85f),
        cornerRadius = CornerRadius(unit * 0.3f, unit * 0.3f)
    )
    // Rosy head
    val headCenter = Offset(seatX, seatY - unit * 0.78f)
    val headR = unit * 0.38f
    drawCircle(color = Color(0xFFFED7AA), radius = headR, center = headCenter)
    // Happy eye
    drawCircle(
        color = Color(0xFF1E293B),
        radius = (headR * 0.16f).coerceAtLeast(1.5f),
        center = Offset(headCenter.x + headR * 0.32f, headCenter.y - headR * 0.10f)
    )
    // Pointed green elf hat with red trim & golden bell!
    val hatPath = Path().apply {
        moveTo(headCenter.x - headR * 1.05f, headCenter.y - headR * 0.45f)
        lineTo(headCenter.x - headR * 0.40f, headCenter.y - headR * 2.15f)
        lineTo(headCenter.x + headR * 1.00f, headCenter.y - headR * 0.45f)
        close()
    }
    drawPath(hatPath, color = PineGreen)
    drawLine(
        color = ChristmasRed,
        start = Offset(headCenter.x - headR * 1.05f, headCenter.y - headR * 0.45f),
        end = Offset(headCenter.x + headR * 1.00f, headCenter.y - headR * 0.45f),
        strokeWidth = headR * 0.36f,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = FestiveGoldBright,
        radius = headR * 0.24f,
        center = Offset(headCenter.x - headR * 0.40f, headCenter.y - headR * 2.15f)
    )
}

private fun DrawScope.drawSantaInSleigh(seatX: Float, seatY: Float, unit: Float) {
    // Santa's red coat + white fur collar
    drawRoundRect(
        color = Color(0xFFDC2626),
        topLeft = Offset(seatX - unit * 0.56f, seatY - unit * 0.55f),
        size = Size(unit * 1.12f, unit * 0.95f),
        cornerRadius = CornerRadius(unit * 0.35f, unit * 0.35f)
    )
    // Arm reaching forward to hold the golden reins
    drawLine(
        color = Color(0xFFDC2626),
        start = Offset(seatX + unit * 0.15f, seatY - unit * 0.30f),
        end = Offset(seatX + unit * 0.65f, seatY - unit * 0.38f),
        strokeWidth = unit * 0.28f,
        cap = StrokeCap.Round
    )
    // White glove on the reins
    drawCircle(
        color = Color.White,
        radius = unit * 0.15f,
        center = Offset(seatX + unit * 0.68f, seatY - unit * 0.38f)
    )

    // Rosy head
    val headCenter = Offset(seatX, seatY - unit * 0.92f)
    val headR = unit * 0.42f
    drawCircle(color = Color(0xFFFED7AA), radius = headR, center = headCenter)

    // Fluffy white Santa beard!
    val beardPath = Path().apply {
        moveTo(headCenter.x - headR * 0.85f, headCenter.y + headR * 0.10f)
        quadraticTo(
            headCenter.x + headR * 0.15f, headCenter.y + headR * 1.45f,
            headCenter.x + headR * 0.95f, headCenter.y + headR * 0.15f
        )
        close()
    }
    drawPath(beardPath, color = Color.White)

    // Eye & rosy cheek
    drawCircle(
        color = Color(0xFF1E293B),
        radius = (headR * 0.15f).coerceAtLeast(1.6f),
        center = Offset(headCenter.x + headR * 0.34f, headCenter.y - headR * 0.16f)
    )
    drawCircle(
        color = Color(0xFFFB7185),
        radius = headR * 0.18f,
        center = Offset(headCenter.x + headR * 0.50f, headCenter.y + headR * 0.06f)
    )

    // Iconic red Santa hat with white fur band & pom-pom!
    val hatPath = Path().apply {
        moveTo(headCenter.x - headR * 1.05f, headCenter.y - headR * 0.42f)
        quadraticTo(
            headCenter.x - headR * 0.25f, headCenter.y - headR * 1.95f,
            headCenter.x - headR * 1.15f, headCenter.y - headR * 1.45f
        )
        lineTo(headCenter.x + headR * 0.98f, headCenter.y - headR * 0.42f)
        close()
    }
    drawPath(hatPath, color = ChristmasRed)
    drawLine(
        color = Color.White,
        start = Offset(headCenter.x - headR * 1.05f, headCenter.y - headR * 0.42f),
        end = Offset(headCenter.x + headR * 1.00f, headCenter.y - headR * 0.42f),
        strokeWidth = headR * 0.40f,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = Color.White,
        radius = headR * 0.28f,
        center = Offset(headCenter.x - headR * 1.15f, headCenter.y - headR * 1.45f)
    )
}

private fun DrawScope.drawReindeer(
    center: Offset,
    scale: Float,
    isRudolph: Boolean,
    twinkleAlpha: Float
) {
    val brown = Color(0xFF9A5B2F)
    val darkBrown = Color(0xFF5C3418)
    val legStroke = (scale * 0.15f).coerceAtLeast(2.0f)

    // Prancing legs
    drawLine(
        color = darkBrown,
        start = Offset(center.x - scale * 0.36f, center.y + scale * 0.12f),
        end = Offset(center.x - scale * 0.65f, center.y + scale * 0.56f),
        strokeWidth = legStroke,
        cap = StrokeCap.Round
    )
    drawLine(
        color = darkBrown,
        start = Offset(center.x - scale * 0.22f, center.y + scale * 0.14f),
        end = Offset(center.x - scale * 0.35f, center.y + scale * 0.62f),
        strokeWidth = legStroke,
        cap = StrokeCap.Round
    )
    drawLine(
        color = darkBrown,
        start = Offset(center.x + scale * 0.28f, center.y + scale * 0.10f),
        end = Offset(center.x + scale * 0.66f, center.y + scale * 0.38f),
        strokeWidth = legStroke,
        cap = StrokeCap.Round
    )
    drawLine(
        color = darkBrown,
        start = Offset(center.x + scale * 0.18f, center.y + scale * 0.14f),
        end = Offset(center.x + scale * 0.46f, center.y + scale * 0.56f),
        strokeWidth = legStroke,
        cap = StrokeCap.Round
    )

    // Torso oval
    drawOval(
        color = brown,
        topLeft = Offset(center.x - scale * 0.48f, center.y - scale * 0.18f),
        size = Size(scale * 0.96f, scale * 0.44f)
    )

    // Little white tail
    drawCircle(
        color = Color(0xFFFEF3C7),
        radius = scale * 0.12f,
        center = Offset(center.x - scale * 0.50f, center.y - scale * 0.08f)
    )

    // Neck & head
    drawLine(
        color = brown,
        start = Offset(center.x + scale * 0.30f, center.y - scale * 0.04f),
        end = Offset(center.x + scale * 0.54f, center.y - scale * 0.44f),
        strokeWidth = scale * 0.28f,
        cap = StrokeCap.Round
    )
    val headCenter = Offset(center.x + scale * 0.62f, center.y - scale * 0.48f)
    drawOval(
        color = brown,
        topLeft = Offset(headCenter.x - scale * 0.20f, headCenter.y - scale * 0.16f),
        size = Size(scale * 0.46f, scale * 0.30f)
    )

    // Festive red collar + golden bell
    drawLine(
        color = ChristmasRed,
        start = Offset(center.x + scale * 0.24f, center.y - scale * 0.16f),
        end = Offset(center.x + scale * 0.48f, center.y - scale * 0.02f),
        strokeWidth = scale * 0.16f,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = FestiveGoldBright,
        radius = scale * 0.09f,
        center = Offset(center.x + scale * 0.44f, center.y - scale * 0.02f)
    )

    // Branched antlers
    val antlerStroke = (scale * 0.09f).coerceAtLeast(1.5f)
    val antlerBase = Offset(headCenter.x - scale * 0.02f, headCenter.y - scale * 0.12f)
    val antlerTip = Offset(headCenter.x - scale * 0.18f, headCenter.y - scale * 0.56f)
    drawLine(color = Color(0xFFD6B588), start = antlerBase, end = antlerTip, strokeWidth = antlerStroke, cap = StrokeCap.Round)
    drawLine(
        color = Color(0xFFD6B588),
        start = Offset((antlerBase.x + antlerTip.x) / 2f, (antlerBase.y + antlerTip.y) / 2f),
        end = Offset(antlerTip.x + scale * 0.24f, antlerTip.y + scale * 0.06f),
        strokeWidth = antlerStroke,
        cap = StrokeCap.Round
    )

    // Nose (Rudolphe glows bright crimson red!)
    val noseCenter = Offset(headCenter.x + scale * 0.26f, headCenter.y - scale * 0.03f)
    if (isRudolph) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF1E42).copy(alpha = 0.85f * twinkleAlpha), Color.Transparent),
                center = noseCenter,
                radius = scale * 0.45f
            ),
            radius = scale * 0.45f,
            center = noseCenter
        )
        drawCircle(color = Color(0xFFFF1E42), radius = scale * 0.11f, center = noseCenter)
    } else {
        drawCircle(color = darkBrown, radius = scale * 0.08f, center = noseCenter)
    }
}

private val TREE_BAUBLES = listOf(
    BaubleSpec(-0.56f, 0.88f, Color(0xFFEF4444)), // 1 Red
    BaubleSpec(0.56f, 0.87f, Color(0xFFFBBF24)),  // 2 Gold
    BaubleSpec(0.00f, 0.84f, Color(0xFFEC4899)),  // 3 Candy Pink
    BaubleSpec(-0.42f, 0.68f, Color(0xFFF59E0B)), // 4 Golden Bell
    BaubleSpec(0.42f, 0.67f, Color(0xFF38BDF8)),  // 5 Ice Snowflake Blue
    BaubleSpec(0.00f, 0.62f, Color(0xFFDC2626)),  // 6 Crimson Ribbon
    BaubleSpec(-0.34f, 0.49f, Color(0xFF22C55E)), // 7 Emerald Stocking
    BaubleSpec(0.34f, 0.48f, Color(0xFFFDE047)),  // 8 Candle Glow
    BaubleSpec(0.00f, 0.41f, Color(0xFFD97706)),  // 9 Gingerbread
    BaubleSpec(-0.20f, 0.27f, Color(0xFF60A5FA)), // 10 Sapphire
    BaubleSpec(0.20f, 0.26f, Color(0xFFF9A8D4))   // 11 Angel Rose
)

private fun stageFocusPoint(
    stage: Int,
    w: Float,
    h: Float,
    treeCx: Float,
    treeTopY: Float,
    treeBaseY: Float,
    treeHalfBase: Float
): Offset {
    val treeH = treeBaseY - treeTopY
    val sleighLeft = w * 0.43f
    val sleighRight = w * 0.65f
    val sleighW = sleighRight - sleighLeft
    val sleighSeatY = h * 0.56f
    return when (stage) {
        in 1..11 -> {
            val b = TREE_BAUBLES[stage - 1]
            Offset(treeCx + b.relX * treeHalfBase, treeTopY + treeH * b.relY)
        }
        12 -> Offset(treeCx, treeTopY - (treeHalfBase * 0.135f).coerceIn(5.5f, 13f) * 0.35f)
        13 -> Offset(treeCx - treeHalfBase * 0.67f, h * 0.815f)
        14 -> Offset(treeCx + treeHalfBase * 0.64f, h * 0.81f)
        15 -> Offset(treeCx - treeHalfBase * 0.10f, h * 0.835f)
        16 -> Offset(treeCx + treeHalfBase * 0.24f, h * 0.865f)
        17 -> Offset(treeCx + treeHalfBase * 1.32f, h * 0.75f)
        18 -> Offset((sleighLeft + sleighRight) / 2f, sleighSeatY)
        19 -> Offset(w * 0.72f, h * 0.55f)
        20 -> Offset(w * 0.79f, h * 0.50f)
        21 -> Offset(w * 0.86f, h * 0.44f)
        22 -> Offset(w * 0.93f, h * 0.37f)
        23 -> Offset(sleighLeft + sleighW * 0.44f, sleighSeatY - sleighW * 0.14f)
        else -> Offset(sleighLeft + sleighW * 0.69f, sleighSeatY - sleighW * 0.18f) // 24+ Santa!
    }
}

/**
 * Draws the luminous celebratory halo and rotating golden rays behind Santa & the sleigh
 * when reaching 24 notes, progressively intensifying in size, brightness, ray count, and
 * concentric halo rings on every subsequent correct note ([santaGlowLevel] >= 1).
 */
private fun DrawScope.drawSantaAndSleighRadiance(
    sleighCenter: Offset,
    santaCenter: Offset,
    sleighW: Float,
    twinkleAlpha: Float,
    rayAngleDeg: Float,
    santaGlowLevel: Int,
    extraGlowFactor: Float,
    hitBurst: Float,
    compact: Boolean
) {
    // Momentary extra surge on every hit beyond 24
    val hitSurge = if (hitBurst < 1f) (1f - hitBurst) * 0.25f else 0f

    // 1. Wide atmospheric golden sky glow enveloping the entire sleigh & Santa
    val sleighAuraRadius = sleighW * (1.20f + extraGlowFactor * 0.70f + hitSurge * 0.35f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFFBEB).copy(alpha = (0.48f + extraGlowFactor * 0.32f + hitSurge).coerceAtMost(0.92f) * twinkleAlpha),
                FestiveGoldBright.copy(alpha = (0.42f + extraGlowFactor * 0.34f).coerceAtMost(0.82f) * twinkleAlpha),
                FestiveGold.copy(alpha = (0.18f + extraGlowFactor * 0.24f) * twinkleAlpha),
                Color.Transparent
            ),
            center = sleighCenter,
            radius = sleighAuraRadius
        ),
        radius = sleighAuraRadius,
        center = sleighCenter
    )

    // 2. Rotating golden sunbeam rays radiating from behind Santa
    val rayCount = when {
        santaGlowLevel >= 4 -> 18
        santaGlowLevel >= 1 -> 14
        else -> 10
    }
    val rayOuterR = sleighW * (0.92f + extraGlowFactor * 0.62f + hitSurge * 0.25f)
    val rayInnerR = sleighW * 0.14f
    val rayAlpha = ((0.28f + extraGlowFactor * 0.34f + hitSurge * 0.35f) * (0.72f + 0.28f * twinkleAlpha))
        .coerceIn(0f, 0.85f)
    val baseAngleRad = rayAngleDeg * (PI / 180.0)
    for (i in 0 until rayCount) {
        val angle = baseAngleRad + (2.0 * PI * i) / rayCount
        val halfSpread = if (i % 2 == 0) 0.065 else 0.040
        val tipR = if (i % 2 == 0) rayOuterR else rayOuterR * 0.74f
        val beam = Path().apply {
            moveTo(
                santaCenter.x + (cos(angle - halfSpread) * rayInnerR).toFloat(),
                santaCenter.y + (sin(angle - halfSpread) * rayInnerR).toFloat()
            )
            lineTo(
                santaCenter.x + (cos(angle) * tipR).toFloat(),
                santaCenter.y + (sin(angle) * tipR).toFloat()
            )
            lineTo(
                santaCenter.x + (cos(angle + halfSpread) * rayInnerR).toFloat(),
                santaCenter.y + (sin(angle + halfSpread) * rayInnerR).toFloat()
            )
            close()
        }
        drawPath(
            path = beam,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFDF0).copy(alpha = rayAlpha),
                    FestiveGoldBright.copy(alpha = rayAlpha * 0.55f),
                    Color.Transparent
                ),
                center = santaCenter,
                radius = tipR
            )
        )
    }

    // 3. Pulsing golden halo ring(s) framing Santa & the sleigh (intensify with santaGlowLevel!)
    val primaryRingR = sleighW * (0.78f + extraGlowFactor * 0.24f) + (twinkleAlpha - 0.72f) * (if (compact) 4f else 7f)
    drawCircle(
        color = Color(0xFFFFF59D).copy(alpha = (0.28f + extraGlowFactor * 0.42f + hitSurge * 0.4f).coerceAtMost(0.85f) * twinkleAlpha),
        radius = primaryRingR,
        center = sleighCenter,
        style = Stroke(width = (if (compact) 1.8f else 2.8f) * (1f + extraGlowFactor * 0.65f))
    )
    if (santaGlowLevel >= 2) {
        val outerRingR = sleighW * (1.02f + extraGlowFactor * 0.34f)
        drawCircle(
            color = FestiveGoldBright.copy(alpha = (0.22f + extraGlowFactor * 0.36f) * twinkleAlpha),
            radius = outerRingR,
            center = sleighCenter,
            style = Stroke(width = if (compact) 1.4f else 2.2f)
        )
    }
}

private fun DrawScope.drawSantaCelebrationSparkles(
    sleighCenter: Offset,
    santaCenter: Offset,
    sleighW: Float,
    h: Float,
    twinkleAlpha: Float,
    rayAngleDeg: Float,
    santaGlowLevel: Int,
    extraGlowFactor: Float,
    compact: Boolean
) {
    // 6 base sparkles at stage 24, growing up to 14 bright dancing stars as santaGlowLevel increases
    val sparkleCount = (6 + santaGlowLevel).coerceAtMost(14)
    val baseSize = (if (compact) 5.5f else 8.5f) * (1f + extraGlowFactor * 0.40f)
    val orbitRad = rayAngleDeg * (PI / 180.0) * 0.5

    for (i in 0 until sparkleCount) {
        val angle = orbitRad + (2.0 * PI * i) / sparkleCount
        val ringDistX = sleighW * (0.58f + (i % 3) * 0.22f + extraGlowFactor * 0.18f)
        val ringDistY = h * (0.14f + ((i + 1) % 3) * 0.06f + extraGlowFactor * 0.05f)
        val anchor = if (i % 2 == 0) santaCenter else sleighCenter
        val pos = Offset(
            anchor.x + (cos(angle) * ringDistX).toFloat(),
            anchor.y + (sin(angle) * ringDistY).toFloat()
        )
        val phase = if (i % 2 == 0) twinkleAlpha else (1.45f - twinkleAlpha).coerceIn(0.35f, 1f)
        val starR = baseSize * (0.65f + 0.45f * phase)
        drawFourPointSparkle(
            center = pos,
            outerRadius = starR,
            color = if (i % 3 == 0) Color.White.copy(alpha = 0.92f * phase) else FestiveGoldBright.copy(alpha = 0.90f * phase)
        )
    }
}

private fun DrawScope.drawCelebrationBurst(
    center: Offset,
    progress: Float,
    maxRadius: Float,
    isGrandFinale: Boolean,
    compact: Boolean
) {
    val fade = (1f - progress).coerceIn(0f, 1f)
    val currentRadius = maxRadius * (0.20f + 0.80f * progress)

    // Expanding golden shockwave ring
    drawCircle(
        color = Color(0xFFFFF59D).copy(alpha = fade * (if (isGrandFinale) 0.92f else 0.78f)),
        radius = currentRadius,
        center = center,
        style = Stroke(width = ((if (compact) 3.5f else 5.5f) * fade).coerceAtLeast(1f))
    )

    // Second inner ring on grand finale (24 and 25+)
    if (isGrandFinale) {
        drawCircle(
            color = Color.White.copy(alpha = fade * 0.85f),
            radius = currentRadius * 0.62f,
            center = center,
            style = Stroke(width = ((if (compact) 2.5f else 4.0f) * fade).coerceAtLeast(1f))
        )
    }

    // Radiating 4-point sparkles flying outward from the newly unlocked ornament
    val count = if (isGrandFinale) 12 else 8
    val sparkleBase = if (compact) (if (isGrandFinale) 7.5f else 5.0f) else (if (isGrandFinale) 11f else 7.5f)
    for (i in 0 until count) {
        val angle = (2.0 * PI * i) / count + progress * 0.35
        val dist = currentRadius * (0.78f + (i % 2) * 0.25f)
        val pos = Offset(
            center.x + (cos(angle) * dist).toFloat(),
            center.y + (sin(angle) * dist).toFloat()
        )
        val color = when {
            i % 3 == 0 -> Color.White.copy(alpha = fade)
            i % 3 == 1 -> FestiveGoldBright.copy(alpha = fade)
            else -> Color(0xFFFDE047).copy(alpha = fade)
        }
        drawFourPointSparkle(
            center = pos,
            outerRadius = sparkleBase * (0.45f + 0.55f * fade),
            color = color
        )
    }
}

private fun DrawScope.drawFourPointSparkle(
    center: Offset,
    outerRadius: Float,
    color: Color
) {
    val inner = outerRadius * 0.30f
    val path = Path().apply {
        moveTo(center.x, center.y - outerRadius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + outerRadius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + outerRadius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - outerRadius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

