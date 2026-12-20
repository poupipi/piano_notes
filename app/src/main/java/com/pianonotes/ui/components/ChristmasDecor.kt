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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import com.pianonotes.model.ChristmasOrnament
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.FestiveGoldBright
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.PineGreenLight
import com.pianonotes.ui.theme.WinterNight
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
 * - Stage 24: Santa Claus sits INSIDE the front of the sleigh holding the golden reins!
 */
@Composable
fun ChristmasTreeGraphic(
    ornaments: List<ChristmasOrnament>,
    compact: Boolean = false,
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
                compact = compact
            )

            // 4. Stages 13..16: Wrapped presents piled snugly at the foot of the tree!
            if (stage >= 13) {
                drawWrappedGift(
                    left = treeCx - treeHalfBase * 0.95f,
                    bottomY = h * 0.88f,
                    width = treeHalfBase * 0.56f,
                    height = h * 0.13f,
                    boxColor = ChristmasRed,
                    ribbonColor = FestiveGoldBright
                )
            }
            if (stage >= 14) {
                drawWrappedGift(
                    left = treeCx + treeHalfBase * 0.35f,
                    bottomY = h * 0.88f,
                    width = treeHalfBase * 0.58f,
                    height = h * 0.14f,
                    boxColor = Color(0xFF2563EB),
                    ribbonColor = Color(0xFFE2E8F0)
                )
            }
            if (stage >= 15) {
                drawWrappedGift(
                    left = treeCx - treeHalfBase * 0.36f,
                    bottomY = h * 0.91f,
                    width = treeHalfBase * 0.52f,
                    height = h * 0.15f,
                    boxColor = PineGreenLight,
                    ribbonColor = ChristmasRed
                )
            }
            if (stage >= 16) {
                drawWrappedGift(
                    left = treeCx + treeHalfBase * 0.02f,
                    bottomY = h * 0.92f,
                    width = treeHalfBase * 0.44f,
                    height = h * 0.11f,
                    boxColor = FestiveGold,
                    ribbonColor = ChristmasRed
                )
            }

            // 5. Stage 17: Cheerful vector Snowman standing beside the tree!
            if (stage >= 17) {
                drawSnowman(
                    cx = treeCx + treeHalfBase * 1.32f,
                    groundY = h * 0.86f,
                    scaleH = h * 0.24f
                )
            }

            // 6. RIGHT SKY: Big connected Santa Sleigh + 4 Attached Reindeer + Elf + Santa!
            if (stage >= 18) {
                drawFlyingSleighAndTeam(
                    stage = stage,
                    twinkleAlpha = twinkleAlpha,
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
    compact: Boolean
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
    val baubles = listOf(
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

    val baubleRadius = (halfBase * 0.135f).coerceIn(5.5f, 13f)
    for (i in 0 until stage.coerceAtMost(baubles.size)) {
        val b = baubles[i]
        val pos = Offset(cx + b.relX * halfBase, topY + treeH * b.relY)
        // Soft warm glow
        drawCircle(
            color = b.color.copy(alpha = 0.35f * twinkleAlpha),
            radius = baubleRadius * 1.45f,
            center = pos
        )
        // Main bauble sphere
        drawCircle(color = b.color, radius = baubleRadius, center = pos)
        // Specular highlight dot
        drawCircle(
            color = Color.White.copy(alpha = 0.80f),
            radius = baubleRadius * 0.30f,
            center = Offset(pos.x - baubleRadius * 0.30f, pos.y - baubleRadius * 0.30f)
        )
    }

    // Stage 12: Glowing 5-pointed Golden Star crowning the tree!
    if (stage >= 12) {
        val starCenter = Offset(cx, topY - baubleRadius * 0.35f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(FestiveGoldBright.copy(alpha = 0.72f * twinkleAlpha), Color.Transparent),
                center = starCenter,
                radius = baubleRadius * 3.4f
            ),
            radius = baubleRadius * 3.4f,
            center = starCenter
        )
        drawFivePointStar(
            center = starCenter,
            outerRadius = baubleRadius * 1.65f,
            innerRadius = baubleRadius * 0.72f,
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

    // Radiant golden Christmas magic aura around the completed sleigh (stage 24!)
    if (stage >= 24) {
        val auraCenter = Offset((sleighLeft + sleighRight) / 2f, sleighSeatY - h * 0.06f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(FestiveGoldBright.copy(alpha = 0.45f * twinkleAlpha), Color.Transparent),
                center = auraCenter,
                radius = sleighW * 0.95f
            ),
            radius = sleighW * 0.95f,
            center = auraCenter
        )
    }

    // Golden magic stardust trail drifting behind the sleigh
    val trailDots = listOf(
        Offset(sleighLeft - w * 0.02f, runnerY - h * 0.02f),
        Offset(sleighLeft - w * 0.05f, runnerY + h * 0.01f),
        Offset(sleighLeft - w * 0.08f, runnerY - h * 0.03f),
        Offset(sleighLeft - w * 0.04f, sleighSeatY + h * 0.02f)
    )
    trailDots.forEachIndexed { idx, p ->
        drawCircle(
            color = FestiveGoldBright.copy(alpha = (0.35f + (idx % 2) * 0.45f) * twinkleAlpha),
            radius = if (compact) 2.8f else 4.2f,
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
        drawPath(
            path = reinPath,
            color = FestiveGoldBright.copy(alpha = 0.92f),
            style = Stroke(width = reinStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Draw each attached Reindeer
    for (i in 0 until reindeerCount) {
        drawReindeer(
            center = reindeerPositions[i],
            scale = deerScale,
            isRudolph = (i == 3),
            twinkleAlpha = twinkleAlpha
        )
    }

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
        drawElfInSleigh(
            seatX = sleighLeft + sleighW * 0.44f,
            seatY = sleighSeatY,
            unit = sleighW * 0.22f
        )
    }

    // 3. Stage 24: SANTA CLAUS seated INSIDE the front of the sleigh holding the reins!
    if (stage >= 24) {
        drawSantaInSleigh(
            seatX = sleighLeft + sleighW * 0.69f,
            seatY = sleighSeatY,
            unit = sleighW * 0.26f
        )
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
    drawPath(
        path = runnerPath,
        color = FestiveGoldBright,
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
    drawPath(hullPath, color = ChristmasRed)
    drawPath(
        hullPath,
        color = FestiveGoldBright,
        style = Stroke(width = if (compact) 2.2f else 3.4f, join = StrokeJoin.Round)
    )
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
