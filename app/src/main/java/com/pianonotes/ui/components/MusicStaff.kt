package com.pianonotes.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pianonotes.model.TargetNote
import com.pianonotes.ui.theme.AmberHint
import com.pianonotes.ui.theme.EmeraldSuccess
import com.pianonotes.ui.theme.GoldStar
import com.pianonotes.ui.theme.SlateDark
import kotlin.math.cos
import kotlin.math.sin

enum class StaffNoteHighlight {
    NORMAL,
    CORRECT,
    HINT
}

/**
 * Vector treble clef musical staff showing a single target note from Do4 to Do5
 * with exact ledger line (for Do4) and standard engraving stem direction.
 */
@Composable
fun MusicStaff(
    note: TargetNote?,
    highlight: StaffNoteHighlight = StaffNoteHighlight.NORMAL,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp
) {
    val targetColor = when (highlight) {
        StaffNoteHighlight.NORMAL -> SlateDark
        StaffNoteHighlight.CORRECT -> EmeraldSuccess
        StaffNoteHighlight.HINT -> AmberHint
    }
    val noteColor by animateColorAsState(targetValue = targetColor, label = "noteColor")
    val noteScale by animateFloatAsState(
        targetValue = if (highlight == StaffNoteHighlight.CORRECT) 1.18f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "noteScale"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val horizontalPadding = size.width * 0.06f
        val staffLeft = horizontalPadding
        val staffRight = size.width - horizontalPadding

        // Reserve space above (treble clef peak) and below (Middle C ledger line + clef tail)
        val lineSpacing = (size.height / 8.8f).coerceIn(18f, 44f)
        val topLineY = size.height * 0.29f
        val bottomLineY = topLineY + 4f * lineSpacing
        val solLineY = bottomLineY - lineSpacing // 2nd line from bottom = Sol4

        val staffLineStroke = (lineSpacing * 0.085f).coerceAtLeast(2.2f)
        val staffLineColor = Color(0xFF334155)

        // Draw 5 staff lines
        for (i in 0 until 5) {
            val y = topLineY + i * lineSpacing
            drawLine(
                color = staffLineColor,
                start = Offset(staffLeft, y),
                end = Offset(staffRight, y),
                strokeWidth = staffLineStroke,
                cap = StrokeCap.Round
            )
        }

        // Draw barlines at ends for clean sheet-music framing
        drawLine(
            color = staffLineColor,
            start = Offset(staffLeft, topLineY),
            end = Offset(staffLeft, bottomLineY),
            strokeWidth = staffLineStroke * 1.4f
        )
        drawLine(
            color = staffLineColor,
            start = Offset(staffRight, topLineY),
            end = Offset(staffRight, bottomLineY),
            strokeWidth = staffLineStroke * 1.4f
        )

        // Draw Treble Clef centered vertically around the Sol4 line
        val clefCenterX = staffLeft + lineSpacing * 1.65f
        drawTrebleClef(
            centerX = clefCenterX,
            solLineY = solLineY,
            unit = lineSpacing,
            color = SlateDark
        )

        // Draw Target Note if present
        if (note != null) {
            val noteCenterX = (clefCenterX + lineSpacing * 1.5f + staffRight) / 2f
            val noteCenterY = bottomLineY - note.staffStep * (lineSpacing / 2f)

            // Ledger line for Middle C (Do4)
            if (note.needsLedgerLine) {
                val ledgerHalfWidth = lineSpacing * 1.05f
                drawLine(
                    color = staffLineColor,
                    start = Offset(noteCenterX - ledgerHalfWidth, noteCenterY),
                    end = Offset(noteCenterX + ledgerHalfWidth, noteCenterY),
                    strokeWidth = staffLineStroke * 1.15f,
                    cap = StrokeCap.Round
                )
            }

            // Celebration sparkles around notehead on correct hit
            if (highlight == StaffNoteHighlight.CORRECT) {
                drawSparkles(
                    center = Offset(noteCenterX, noteCenterY),
                    radius = lineSpacing * 1.55f,
                    color = GoldStar
                )
            }

            val headWidth = lineSpacing * 1.24f * noteScale
            val headHeight = lineSpacing * 0.90f * noteScale
            val stemStroke = (lineSpacing * 0.13f).coerceAtLeast(3f)
            val stemLength = lineSpacing * 3.15f

            // Note stem (up for Do4..La4, down for Si4..Do5)
            val stemX = if (note.stemUp) {
                noteCenterX + headWidth * 0.44f
            } else {
                noteCenterX - headWidth * 0.44f
            }
            val stemEndY = if (note.stemUp) {
                noteCenterY - stemLength
            } else {
                noteCenterY + stemLength
            }
            drawLine(
                color = noteColor,
                start = Offset(stemX, noteCenterY),
                end = Offset(stemX, stemEndY),
                strokeWidth = stemStroke,
                cap = StrokeCap.Round
            )

            // Tilted oval notehead
            withTransform({
                rotate(degrees = -18f, pivot = Offset(noteCenterX, noteCenterY))
            }) {
                drawOval(
                    color = noteColor,
                    topLeft = Offset(noteCenterX - headWidth / 2f, noteCenterY - headHeight / 2f),
                    size = Size(headWidth, headHeight)
                )
            }
        }
    }
}

private fun DrawScope.drawTrebleClef(
    centerX: Float,
    solLineY: Float,
    unit: Float,
    color: Color
) {
    fun pt(dx: Float, dy: Float): Offset = Offset(centerX + dx * unit, solLineY + dy * unit)

    val strokeWidth = (unit * 0.19f).coerceAtLeast(3.5f)
    val path = Path().apply {
        // Inner Sol-line spiral
        val start = pt(0.05f, 0.30f)
        moveTo(start.x, start.y)

        // Curl over the Sol line and down to the bottom belly
        cubicTo(
            pt(-0.55f, 0.15f).x, pt(-0.55f, 0.15f).y,
            pt(-0.40f, -0.78f).x, pt(-0.40f, -0.78f).y,
            pt(0.28f, -0.62f).x, pt(0.28f, -0.62f).y
        )
        cubicTo(
            pt(0.95f, -0.45f).x, pt(0.95f, -0.45f).y,
            pt(0.92f, 0.78f).x, pt(0.92f, 0.78f).y,
            pt(0.05f, 0.88f).x, pt(0.05f, 0.88f).y
        )
        // Outer left sweep up past the top staff line
        cubicTo(
            pt(-0.98f, 0.92f).x, pt(-0.98f, 0.92f).y,
            pt(-1.05f, -0.60f).x, pt(-1.05f, -0.60f).y,
            pt(-0.08f, -1.65f).x, pt(-0.08f, -1.65f).y
        )
        cubicTo(
            pt(0.68f, -2.45f).x, pt(0.68f, -2.45f).y,
            pt(0.62f, -3.95f).x, pt(0.62f, -3.95f).y,
            pt(0.14f, -4.10f).x, pt(0.14f, -4.10f).y
        )
        // Peak loop back down through the vertical spine
        cubicTo(
            pt(-0.34f, -4.22f).x, pt(-0.34f, -4.22f).y,
            pt(-0.32f, -2.75f).x, pt(-0.32f, -2.75f).y,
            pt(-0.02f, -1.05f).x, pt(-0.02f, -1.05f).y
        )
        // Vertical descender to the bottom tail hook
        cubicTo(
            pt(0.14f, 0.15f).x, pt(0.14f, 0.15f).y,
            pt(0.24f, 1.50f).x, pt(0.24f, 1.50f).y,
            pt(-0.18f, 1.88f).x, pt(-0.18f, 1.88f).y
        )
        cubicTo(
            pt(-0.48f, 2.08f).x, pt(-0.48f, 2.08f).y,
            pt(-0.72f, 1.78f).x, pt(-0.72f, 1.78f).y,
            pt(-0.45f, 1.54f).x, pt(-0.45f, 1.54f).y
        )
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )

    // Small decorative dot at the bottom hook tip
    drawCircle(
        color = color,
        radius = strokeWidth * 0.72f,
        center = pt(-0.42f, 1.54f)
    )
}

private fun DrawScope.drawSparkles(center: Offset, radius: Float, color: Color) {
    val count = 8
    for (i in 0 until count) {
        val angleRad = (i * (360.0 / count)) * (Math.PI / 180.0)
        val inner = Offset(
            center.x + (cos(angleRad) * radius * 0.72f).toFloat(),
            center.y + (sin(angleRad) * radius * 0.72f).toFloat()
        )
        val outer = Offset(
            center.x + (cos(angleRad) * radius).toFloat(),
            center.y + (sin(angleRad) * radius).toFloat()
        )
        drawLine(
            color = color,
            start = inner,
            end = outer,
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )
    }
}
