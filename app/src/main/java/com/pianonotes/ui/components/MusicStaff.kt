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
 * Vector Piano Grand Staff always displaying BOTH staves simultaneously:
 * - Upper staff: Treble Clef (Clé de sol) for C4..C5
 * - Lower staff: Bass Clef (Clé de fa) for C3..C4
 * Connected on the left by a piano brace and continuous barlines, with upper/lower
 * ledger lines (Middle C in both clefs), sharps (♯) and flats (♭), standard engraving
 * stem direction, and festive Christmas sparkles on hit.
 */
@Composable
fun MusicStaff(
    note: StaffNote?,
    highlight: StaffNoteHighlight = StaffNoteHighlight.NORMAL,
    modifier: Modifier = Modifier,
    height: Dp = 270.dp,
    secondaryNote: StaffNote? = null,
    secondaryHighlight: StaffNoteHighlight = StaffNoteHighlight.NORMAL
) {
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

    val secondaryTargetColor = when (secondaryHighlight) {
        StaffNoteHighlight.NORMAL -> SlateDark
        StaffNoteHighlight.CORRECT -> PineGreen
        StaffNoteHighlight.HINT -> WarmAmber
    }
    val secondaryColor by animateColorAsState(targetValue = secondaryTargetColor, label = "secondaryNoteColor")
    val secondaryScale by animateFloatAsState(
        targetValue = if (secondaryHighlight == StaffNoteHighlight.CORRECT) 1.18f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "secondaryNoteScale"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        // Reserve room on the left for the curved piano brace
        val bracePadding = size.width * 0.085f
        val rightPadding = size.width * 0.045f
        val staffLeft = bracePadding
        val staffRight = size.width - rightPadding

        // Total vertical layout = 14.8 * S:
        //   1.65S top margin + 4S treble + 3.5S inter-staff gap (clean room for both C4 ledger lines!)
        //   + 4S bass + 1.65S bottom margin
        val lineSpacing = (size.height / 14.8f).coerceIn(12f, 34f)
        val trebleTopY = lineSpacing * 1.65f
        val trebleBottomY = trebleTopY + 4f * lineSpacing
        val trebleSolY = trebleBottomY - lineSpacing // 2nd line from bottom (Sol4)

        val interStaffGap = lineSpacing * 3.5f
        val bassTopY = trebleBottomY + interStaffGap
        val bassBottomY = bassTopY + 4f * lineSpacing
        val bassFaY = bassTopY + lineSpacing // 4th line from bottom (Fa3)

        val staffLineStroke = (lineSpacing * 0.095f).coerceAtLeast(1.8f)
        val staffLineColor = Color(0xFF334155)

        // Subtle highlight behind each active staff so young learners notice immediately which hand(s) play
        fun drawStaffTint(clef: Clef, isMatched: Boolean) {
            val activeTop = if (clef == Clef.TREBLE) trebleTopY - lineSpacing * 0.6f else bassTopY - lineSpacing * 0.6f
            val activeHeight = 5.2f * lineSpacing
            val tint = when {
                isMatched -> PineGreen.copy(alpha = 0.085f)
                clef == Clef.TREBLE -> ChristmasRed.copy(alpha = 0.045f)
                else -> Color(0xFF1D4ED8).copy(alpha = 0.045f)
            }
            drawRect(
                color = tint,
                topLeft = Offset(staffLeft, activeTop),
                size = Size(staffRight - staffLeft, activeHeight)
            )
        }
        if (note != null) {
            drawStaffTint(note.clef, isMatched = highlight == StaffNoteHighlight.CORRECT)
        }
        if (secondaryNote != null && secondaryNote.clef != note?.clef) {
            drawStaffTint(secondaryNote.clef, isMatched = secondaryHighlight == StaffNoteHighlight.CORRECT)
        }

        // Draw 5 lines of Upper (Treble) Staff
        for (i in 0 until 5) {
            val y = trebleTopY + i * lineSpacing
            drawLine(
                color = staffLineColor,
                start = Offset(staffLeft, y),
                end = Offset(staffRight, y),
                strokeWidth = staffLineStroke,
                cap = StrokeCap.Round
            )
        }

        // Draw 5 lines of Lower (Bass) Staff
        for (i in 0 until 5) {
            val y = bassTopY + i * lineSpacing
            drawLine(
                color = staffLineColor,
                start = Offset(staffLeft, y),
                end = Offset(staffRight, y),
                strokeWidth = staffLineStroke,
                cap = StrokeCap.Round
            )
        }

        // Continuous vertical barlines connecting both staves (true piano grand staff)
        drawLine(
            color = staffLineColor,
            start = Offset(staffLeft, trebleTopY),
            end = Offset(staffLeft, bassBottomY),
            strokeWidth = staffLineStroke * 1.5f
        )
        drawLine(
            color = staffLineColor,
            start = Offset(staffRight, trebleTopY),
            end = Offset(staffRight, bassBottomY),
            strokeWidth = staffLineStroke * 1.5f
        )

        // Piano Grand Staff curly brace on the left
        drawPianoBrace(
            xRight = staffLeft - lineSpacing * 0.35f,
            topY = trebleTopY,
            bottomY = bassBottomY,
            width = (bracePadding * 0.58f).coerceAtLeast(10f),
            strokeWidth = (lineSpacing * 0.14f).coerceAtLeast(2.4f),
            color = SlateDark
        )

        // Draw BOTH clefs simultaneously!
        val clefCenterX = staffLeft + lineSpacing * 1.75f
        drawTrebleClef(
            centerX = clefCenterX,
            solLineY = trebleSolY,
            unit = lineSpacing,
            color = ChristmasRed
        )
        drawBassClef(
            centerX = clefCenterX,
            faLineY = bassFaY,
            unit = lineSpacing,
            color = Color(0xFF1D4ED8)
        )

        val noteCenterX = (clefCenterX + lineSpacing * 2.1f + staffRight) / 2f

        // Draw Primary Target Note (Treble or Bass)
        if (note != null) {
            drawSingleStaffNote(
                note = note,
                noteCenterX = noteCenterX,
                trebleBottomY = trebleBottomY,
                bassTopY = bassTopY,
                bassBottomY = bassBottomY,
                lineSpacing = lineSpacing,
                staffLineStroke = staffLineStroke,
                staffLineColor = staffLineColor,
                noteColor = noteColor,
                noteScale = noteScale,
                showSparkles = highlight == StaffNoteHighlight.CORRECT
            )
        }

        // Draw Secondary Target Note simultaneously (e.g. Left Hand Bass note in Two-Hands mode)
        if (secondaryNote != null) {
            drawSingleStaffNote(
                note = secondaryNote,
                noteCenterX = noteCenterX,
                trebleBottomY = trebleBottomY,
                bassTopY = bassTopY,
                bassBottomY = bassBottomY,
                lineSpacing = lineSpacing,
                staffLineStroke = staffLineStroke,
                staffLineColor = staffLineColor,
                noteColor = secondaryColor,
                noteScale = secondaryScale,
                showSparkles = secondaryHighlight == StaffNoteHighlight.CORRECT
            )
        }
    }
}

private fun DrawScope.drawSingleStaffNote(
    note: StaffNote,
    noteCenterX: Float,
    trebleBottomY: Float,
    bassTopY: Float,
    bassBottomY: Float,
    lineSpacing: Float,
    staffLineStroke: Float,
    staffLineColor: Color,
    noteColor: Color,
    noteScale: Float,
    showSparkles: Boolean
) {
    val baseBottomY = if (note.clef == Clef.TREBLE) trebleBottomY else bassBottomY
    val noteCenterY = baseBottomY - note.staffStep * (lineSpacing / 2f)

    // Ledger line below bottom line of Treble Staff (Do4 in Treble Clef)
    if (note.clef == Clef.TREBLE && note.needsBottomLedgerLine) {
        val ledgerHalfWidth = lineSpacing * 1.05f
        drawLine(
            color = staffLineColor,
            start = Offset(noteCenterX - ledgerHalfWidth, trebleBottomY + lineSpacing),
            end = Offset(noteCenterX + ledgerHalfWidth, trebleBottomY + lineSpacing),
            strokeWidth = staffLineStroke * 1.2f,
            cap = StrokeCap.Round
        )
    }

    // Ledger line above top line of Bass Staff (Do4 in Bass Clef)
    if (note.clef == Clef.BASS && note.needsTopLedgerLine) {
        val ledgerHalfWidth = lineSpacing * 1.05f
        drawLine(
            color = staffLineColor,
            start = Offset(noteCenterX - ledgerHalfWidth, bassTopY - lineSpacing),
            end = Offset(noteCenterX + ledgerHalfWidth, bassTopY - lineSpacing),
            strokeWidth = staffLineStroke * 1.2f,
            cap = StrokeCap.Round
        )
    }

    // Accidental symbol (♯ or ♭) immediately to the left of the notehead
    when (note.accidental) {
        Accidental.SHARP -> drawSharpSymbol(
            center = Offset(noteCenterX - lineSpacing * 1.48f, noteCenterY),
            unit = lineSpacing,
            color = noteColor
        )
        Accidental.FLAT -> drawFlatSymbol(
            center = Offset(noteCenterX - lineSpacing * 1.40f, noteCenterY),
            unit = lineSpacing,
            color = noteColor
        )
        Accidental.NATURAL -> Unit
    }

    // Festive celebration sparkles on correct hit
    if (showSparkles) {
        drawFestiveSparkles(
            center = Offset(noteCenterX, noteCenterY),
            radius = lineSpacing * 1.65f
        )
    }

    val headWidth = lineSpacing * 1.26f * noteScale
    val headHeight = lineSpacing * 0.92f * noteScale
    val stemStroke = (lineSpacing * 0.14f).coerceAtLeast(2.6f)
    val stemLength = lineSpacing * 3.05f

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

internal fun DrawScope.drawPianoBrace(
    xRight: Float,
    topY: Float,
    bottomY: Float,
    width: Float,
    strokeWidth: Float,
    color: Color
) {
    val midY = (topY + bottomY) / 2f
    val xLeft = xRight - width
    val quarter = (midY - topY) * 0.5f

    val path = Path().apply {
        moveTo(xRight, topY)
        cubicTo(
            xLeft + width * 0.15f, topY + quarter * 0.35f,
            xRight - width * 0.15f, midY - quarter * 0.65f,
            xLeft, midY
        )
        cubicTo(
            xRight - width * 0.15f, midY + quarter * 0.65f,
            xLeft + width * 0.15f, bottomY - quarter * 0.35f,
            xRight, bottomY
        )
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

internal fun DrawScope.drawTrebleClef(
    centerX: Float,
    solLineY: Float,
    unit: Float,
    color: Color
) {
    fun pt(dx: Float, dy: Float): Offset = Offset(centerX + dx * unit, solLineY + dy * unit)

    val strokeWidth = (unit * 0.20f).coerceAtLeast(2.8f)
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
internal fun DrawScope.drawBassClef(
    centerX: Float,
    faLineY: Float,
    unit: Float,
    color: Color
) {
    fun pt(dx: Float, dy: Float): Offset = Offset(centerX + dx * unit, faLineY + dy * unit)

    val strokeWidth = (unit * 0.25f).coerceAtLeast(3.2f)

    drawCircle(color = color, radius = unit * 0.34f, center = pt(-0.48f, 0.0f))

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

    val dotRadius = (unit * 0.20f).coerceAtLeast(3.0f)
    drawCircle(color = color, radius = dotRadius, center = pt(1.22f, -0.50f))
    drawCircle(color = color, radius = dotRadius, center = pt(1.22f, 0.50f))
}

internal fun DrawScope.drawSharpSymbol(center: Offset, unit: Float, color: Color) {
    val vStroke = (unit * 0.12f).coerceAtLeast(2.2f)
    val hStroke = (unit * 0.20f).coerceAtLeast(3.2f)
    val halfW = unit * 0.36f
    val halfH = unit * 0.85f
    val barHalfW = unit * 0.54f
    val barYOffset = unit * 0.30f
    val tilt = unit * 0.13f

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

internal fun DrawScope.drawFlatSymbol(center: Offset, unit: Float, color: Color) {
    val stroke = (unit * 0.15f).coerceAtLeast(2.4f)
    val stemX = center.x - unit * 0.25f

    drawLine(
        color = color,
        start = Offset(stemX, center.y - unit * 1.45f),
        end = Offset(stemX, center.y + unit * 0.45f),
        strokeWidth = stroke,
        cap = StrokeCap.Round
    )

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

internal fun DrawScope.drawFestiveSparkles(center: Offset, radius: Float) {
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
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )
    }
}
