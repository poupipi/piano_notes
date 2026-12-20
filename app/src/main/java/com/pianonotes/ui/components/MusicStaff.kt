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
import com.pianonotes.model.Accidental
import com.pianonotes.model.Clef
import com.pianonotes.model.StaffNote
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.WarmAmber
import kotlin.math.cos
import kotlin.math.sin

enum class StaffNoteHighlight {
    NORMAL,
    CORRECT,
    HINT
}

/**
 * Vector musical staff supporting both Treble Clef (Clé de sol) and Bass Clef (Clé de fa),
 * upper & lower ledger lines (Do4 in both clefs), sharp (♯) and flat (♭) accidentals,
 * standard engraving stem direction, and festive Christmas hit sparkles.
 */
@Composable
fun MusicStaff(
    note: StaffNote?,
    defaultClef: Clef = Clef.TREBLE,
    highlight: StaffNoteHighlight = StaffNoteHighlight.NORMAL,
    modifier: Modifier = Modifier,
    height: Dp = 225.dp
) {
    val activeClef = note?.clef ?: defaultClef
    val targetColor = when (highlight) {
        StaffNoteHighlight.NORMAL -> SlateDark
        StaffNoteHighlight.CORRECT -> PineGreen
        StaffNoteHighlight.HINT -> WarmAmber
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
        val horizontalPadding = size.width * 0.055f
        val staffLeft = horizontalPadding
        val staffRight = size.width - horizontalPadding

        // Generous space above (treble clef peak + bass clef Do4 ledger line) and below (treble Do4 ledger line)
        val lineSpacing = (size.height / 9.2f).coerceIn(17f, 42f)
        val topLineY = size.height * 0.30f
        val bottomLineY = topLineY + 4f * lineSpacing
        val solLineY = bottomLineY - lineSpacing // 2nd line from bottom (Treble G4)
        val faLineY = topLineY + lineSpacing     // 4th line from bottom (Bass F3)

        val staffLineStroke = (lineSpacing * 0.085f).coerceAtLeast(2.2f)
        val staffLineColor = Color(0xFF334155)

        // Draw 5 horizontal staff lines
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

        // Draw vertical barlines at start & end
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

        // Draw Clef (Treble or Bass)
        val clefCenterX = staffLeft + lineSpacing * 1.75f
        val clefColor = if (activeClef == Clef.TREBLE) ChristmasRed else Color(0xFF1D4ED8)
        when (activeClef) {
            Clef.TREBLE -> drawTrebleClef(
                centerX = clefCenterX,
                solLineY = solLineY,
                unit = lineSpacing,
                color = clefColor
            )
            Clef.BASS -> drawBassClef(
                centerX = clefCenterX,
                faLineY = faLineY,
                unit = lineSpacing,
                color = clefColor
            )
        }

        // Draw Target Note if present
        if (note != null) {
            val noteCenterX = (clefCenterX + lineSpacing * 1.9f + staffRight) / 2f
            val noteCenterY = bottomLineY - note.staffStep * (lineSpacing / 2f)

            // Ledger line below bottom line (Do4 in Treble Clef)
            if (note.needsBottomLedgerLine) {
                val ledgerHalfWidth = lineSpacing * 1.05f
                drawLine(
                    color = staffLineColor,
                    start = Offset(noteCenterX - ledgerHalfWidth, bottomLineY + lineSpacing),
                    end = Offset(noteCenterX + ledgerHalfWidth, bottomLineY + lineSpacing),
                    strokeWidth = staffLineStroke * 1.15f,
                    cap = StrokeCap.Round
                )
            }

            // Ledger line above top line (Do4 in Bass Clef)
            if (note.needsTopLedgerLine) {
                val ledgerHalfWidth = lineSpacing * 1.05f
                drawLine(
                    color = staffLineColor,
                    start = Offset(noteCenterX - ledgerHalfWidth, topLineY - lineSpacing),
                    end = Offset(noteCenterX + ledgerHalfWidth, topLineY - lineSpacing),
                    strokeWidth = staffLineStroke * 1.15f,
                    cap = StrokeCap.Round
                )
            }

            // Accidental symbol (♯ or ♭) immediately to the left of the notehead
            when (note.accidental) {
                Accidental.SHARP -> drawSharpSymbol(
                    center = Offset(noteCenterX - lineSpacing * 1.45f, noteCenterY),
                    unit = lineSpacing,
                    color = noteColor
                )
                Accidental.FLAT -> drawFlatSymbol(
                    center = Offset(noteCenterX - lineSpacing * 1.38f, noteCenterY),
                    unit = lineSpacing,
                    color = noteColor
                )
                Accidental.NATURAL -> Unit
            }

            // Festive celebration sparkles on correct hit
            if (highlight == StaffNoteHighlight.CORRECT) {
                drawFestiveSparkles(
                    center = Offset(noteCenterX, noteCenterY),
                    radius = lineSpacing * 1.65f
                )
            }

            val headWidth = lineSpacing * 1.24f * noteScale
            val headHeight = lineSpacing * 0.90f * noteScale
            val stemStroke = (lineSpacing * 0.13f).coerceAtLeast(3f)
            val stemLength = lineSpacing * 3.10f

            // Stem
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
        val start = pt(0.05f, 0.30f)
        moveTo(start.x, start.y)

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
        cubicTo(
            pt(-0.34f, -4.22f).x, pt(-0.34f, -4.22f).y,
            pt(-0.32f, -2.75f).x, pt(-0.32f, -2.75f).y,
            pt(-0.02f, -1.05f).x, pt(-0.02f, -1.05f).y
        )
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
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(color = color, radius = strokeWidth * 0.72f, center = pt(-0.42f, 1.54f))
}

/**
 * Vector Bass Clef (Clé de fa) anchored on the 4th line from bottom (Fa3).
 */
private fun DrawScope.drawBassClef(
    centerX: Float,
    faLineY: Float,
    unit: Float,
    color: Color
) {
    fun pt(dx: Float, dy: Float): Offset = Offset(centerX + dx * unit, faLineY + dy * unit)

    val strokeWidth = (unit * 0.24f).coerceAtLeast(4f)

    // Starting bulb anchored right on the 4th line (Fa3)
    drawCircle(color = color, radius = unit * 0.34f, center = pt(-0.48f, 0.0f))

    // Classic curved ear sweeping up to the 5th line and down toward the 1st/2nd line
    val path = Path().apply {
        moveTo(pt(-0.55f, 0.0f).x, pt(-0.55f, 0.0f).y)
        cubicTo(
            pt(-0.65f, -0.95f).x, pt(-0.65f, -0.95f).y,
            pt(0.65f, -1.15f).x, pt(0.65f, -1.15f).y,
            pt(0.68f, 0.10f).x, pt(0.68f, 0.10f).y
        )
        cubicTo(
            pt(0.70f, 1.25f).x, pt(0.70f, 1.25f).y,
            pt(-0.08f, 2.05f).x, pt(-0.08f, 2.05f).y,
            pt(-0.78f, 2.48f).x, pt(-0.78f, 2.48f).y
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Two characteristic Bass Clef dots straddling the 4th line (Fa3)
    val dotRadius = (unit * 0.19f).coerceAtLeast(3.5f)
    drawCircle(color = color, radius = dotRadius, center = pt(1.22f, -0.50f))
    drawCircle(color = color, radius = dotRadius, center = pt(1.22f, 0.50f))
}

private fun DrawScope.drawSharpSymbol(center: Offset, unit: Float, color: Color) {
    val vStroke = (unit * 0.11f).coerceAtLeast(2.4f)
    val hStroke = (unit * 0.19f).coerceAtLeast(3.6f)
    val halfW = unit * 0.36f
    val halfH = unit * 0.85f
    val barHalfW = unit * 0.54f
    val barYOffset = unit * 0.30f
    val tilt = unit * 0.13f

    // Two vertical strokes
    drawLine(
        color = color,
        start = Offset(center.x - halfW * 0.55f, center.y - halfH),
        end = Offset(center.x - halfW * 0.55f, center.y + halfH),
        strokeWidth = vStroke,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(center.x + halfW * 0.55f, center.y - halfH),
        end = Offset(center.x + halfW * 0.55f, center.y + halfH),
        strokeWidth = vStroke,
        cap = StrokeCap.Round
    )

    // Two slanted horizontal bars
    drawLine(
        color = color,
        start = Offset(center.x - barHalfW, center.y - barYOffset + tilt),
        end = Offset(center.x + barHalfW, center.y - barYOffset - tilt),
        strokeWidth = hStroke,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(center.x - barHalfW, center.y + barYOffset + tilt),
        end = Offset(center.x + barHalfW, center.y + barYOffset - tilt),
        strokeWidth = hStroke,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawFlatSymbol(center: Offset, unit: Float, color: Color) {
    val stroke = (unit * 0.14f).coerceAtLeast(2.8f)
    val stemX = center.x - unit * 0.25f

    // Vertical stem rising above the notehead
    drawLine(
        color = color,
        start = Offset(stemX, center.y - unit * 1.45f),
        end = Offset(stemX, center.y + unit * 0.45f),
        strokeWidth = stroke,
        cap = StrokeCap.Round
    )

    // Teardrop belly centered on the note's vertical position
    val belly = Path().apply {
        moveTo(stemX, center.y - unit * 0.18f)
        cubicTo(
            stemX + unit * 0.65f, center.y - unit * 0.55f,
            stemX + unit * 0.72f, center.y + unit * 0.22f,
            stemX, center.y + unit * 0.46f
        )
    }
    drawPath(
        path = belly,
        color = color,
        style = Stroke(width = stroke * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawFestiveSparkles(center: Offset, radius: Float) {
    val count = 8
    for (i in 0 until count) {
        val angleRad = (i * (360.0 / count)) * (Math.PI / 180.0)
        val inner = Offset(
            center.x + (cos(angleRad) * radius * 0.70f).toFloat(),
            center.y + (sin(angleRad) * radius * 0.70f).toFloat()
        )
        val outer = Offset(
            center.x + (cos(angleRad) * radius).toFloat(),
            center.y + (sin(angleRad) * radius).toFloat()
        )
        val sparkleColor = when (i % 3) {
            0 -> FestiveGold
            1 -> ChristmasRed
            else -> PineGreen
        }
        drawLine(
            color = sparkleColor,
            start = inner,
            end = outer,
            strokeWidth = 5.5f,
            cap = StrokeCap.Round
        )
    }
}
