package com.pianonotes.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pianonotes.model.Clef
import com.pianonotes.model.DisplayedAccidental
import com.pianonotes.model.NoteDurationType
import com.pianonotes.model.ScoreNoteEvent
import com.pianonotes.model.ScorePiece
import com.pianonotes.ui.theme.ChristmasRed
import com.pianonotes.ui.theme.FestiveGold
import com.pianonotes.ui.theme.PineGreen
import com.pianonotes.ui.theme.SlateDark
import com.pianonotes.ui.theme.SlateMuted
import com.pianonotes.ui.theme.WarmAmber
import kotlin.math.abs

/**
 * Multi-measure Vector Piano Grand Staff displaying 2 or 3 measures of a [ScorePiece] at a time:
 * - Always renders BOTH staves (Treble + Bass) connected by a piano brace and continuous barlines.
 * - Draws key signature accidentals, time signature (on first page), measure numbers, barlines,
 *   double final barline, real musical figures (whole, half, quarter, eighth, sixteenth, dots, rests),
 *   multiple ledger lines, explicit accidentals (♯, ♭, ♮), and tie arcs.
 * - Highlights the active step with a luminous vertical cursor, turns completed notes green,
 *   and provides live per-hand green confirmation on simultaneous two-hand steps.
 */
@Composable
fun ScoreGrandStaff(
    piece: ScorePiece,
    pageStartMeasureIndex: Int,
    measuresPerPage: Int,
    currentPlayableIndex: Int,
    leftHandMatched: Boolean,
    rightHandMatched: Boolean,
    isTransitioning: Boolean,
    isWrongHint: Boolean,
    completed: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 276.dp
) {
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }
    val measureNumPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val visibleStart = pageStartMeasureIndex.coerceIn(0, (piece.measures.size - 1).coerceAtLeast(0))
        val visibleEnd = (visibleStart + measuresPerPage.coerceIn(2, 3)).coerceAtMost(piece.measures.size)
        val visibleMeasures = piece.measures.subList(visibleStart, visibleEnd)
        if (visibleMeasures.isEmpty()) return@Canvas

        // Vertical layout: 15.6 * S gives comfortable room above/below for ledger lines & measure numbers
        val lineSpacing = (size.height / 15.6f).coerceIn(11f, 30f)
        val trebleTopY = lineSpacing * 2.15f
        val trebleBottomY = trebleTopY + 4f * lineSpacing
        val trebleSolY = trebleBottomY - lineSpacing // 2nd line from bottom (Sol4)

        val interStaffGap = lineSpacing * 3.65f
        val bassTopY = trebleBottomY + interStaffGap
        val bassBottomY = bassTopY + 4f * lineSpacing
        val bassFaY = bassTopY + lineSpacing // 4th line from bottom (Fa3)

        val staffLineStroke = (lineSpacing * 0.088f).coerceAtLeast(1.5f)
        val staffLineColor = Color(0xFF334155)

        val bracePadding = (lineSpacing * 2.1f).coerceAtLeast(size.width * 0.042f)
        val rightPadding = (lineSpacing * 0.85f).coerceAtLeast(size.width * 0.02f)
        val staffLeft = bracePadding
        val staffRight = size.width - rightPadding

        // Draw 5 lines of Treble and Bass staves
        for (i in 0 until 5) {
            val yt = trebleTopY + i * lineSpacing
            drawLine(staffLineColor, Offset(staffLeft, yt), Offset(staffRight, yt), staffLineStroke, StrokeCap.Round)
            val yb = bassTopY + i * lineSpacing
            drawLine(staffLineColor, Offset(staffLeft, yb), Offset(staffRight, yb), staffLineStroke, StrokeCap.Round)
        }

        // Left vertical grand-staff line + curly piano brace
        drawLine(
            color = staffLineColor,
            start = Offset(staffLeft, trebleTopY),
            end = Offset(staffLeft, bassBottomY),
            strokeWidth = staffLineStroke * 1.45f
        )
        drawPianoBrace(
            xRight = staffLeft - lineSpacing * 0.28f,
            topY = trebleTopY,
            bottomY = bassBottomY,
            width = (bracePadding * 0.56f).coerceAtLeast(9f),
            strokeWidth = (lineSpacing * 0.13f).coerceAtLeast(2.2f),
            color = SlateDark
        )

        // Clefs
        val clefCenterX = staffLeft + lineSpacing * 1.45f
        drawTrebleClef(
            centerX = clefCenterX,
            solLineY = trebleSolY,
            unit = lineSpacing * 0.92f,
            color = ChristmasRed
        )
        drawBassClef(
            centerX = clefCenterX,
            faLineY = bassFaY,
            unit = lineSpacing * 0.92f,
            color = Color(0xFF1D4ED8)
        )

        // Key signature (sharps or flats) on both staves
        var headerCursorX = clefCenterX + lineSpacing * 1.55f
        val fifths = piece.keySignatureFifths.coerceIn(-7, 7)
        if (fifths != 0) {
            val count = abs(fifths)
            val isSharp = fifths > 0
            val trebleSteps = if (isSharp) TREBLE_SHARP_STEPS else TREBLE_FLAT_STEPS
            val bassSteps = if (isSharp) BASS_SHARP_STEPS else BASS_FLAT_STEPS
            val accStepX = lineSpacing * 0.85f
            for (k in 0 until count) {
                val ax = headerCursorX + k * accStepX
                val yt = trebleBottomY - trebleSteps[k] * (lineSpacing / 2f)
                val yb = bassBottomY - bassSteps[k] * (lineSpacing / 2f)
                if (isSharp) {
                    drawSharpSymbol(Offset(ax, yt), lineSpacing * 0.72f, SlateDark)
                    drawSharpSymbol(Offset(ax, yb), lineSpacing * 0.72f, SlateDark)
                } else {
                    drawFlatSymbol(Offset(ax, yt), lineSpacing * 0.72f, SlateDark)
                    drawFlatSymbol(Offset(ax, yb), lineSpacing * 0.72f, SlateDark)
                }
            }
            headerCursorX += count * accStepX + lineSpacing * 0.45f
        }

        // Time signature (displayed on the opening page)
        if (visibleStart == 0) {
            val timeX = headerCursorX + lineSpacing * 0.55f
            textPaint.color = SlateDark.toArgb()
            textPaint.textSize = lineSpacing * 2.05f
            val metrics = textPaint.fontMetrics
            val baselineAdjust = -(metrics.ascent + metrics.descent) / 2f
            // Treble time signature
            drawContext.canvas.nativeCanvas.drawText(
                piece.timeNumerator.toString(),
                timeX,
                trebleTopY + lineSpacing * 1.0f + baselineAdjust,
                textPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                piece.timeDenominator.toString(),
                timeX,
                trebleTopY + lineSpacing * 3.0f + baselineAdjust,
                textPaint
            )
            // Bass time signature
            drawContext.canvas.nativeCanvas.drawText(
                piece.timeNumerator.toString(),
                timeX,
                bassTopY + lineSpacing * 1.0f + baselineAdjust,
                textPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                piece.timeDenominator.toString(),
                timeX,
                bassTopY + lineSpacing * 3.0f + baselineAdjust,
                textPaint
            )
            headerCursorX = timeX + lineSpacing * 1.15f
        } else {
            headerCursorX += lineSpacing * 0.35f
        }

        // Layout visible measures horizontally
        val musicAreaLeft = headerCursorX
        val musicAreaWidth = (staffRight - musicAreaLeft).coerceAtLeast(40f)
        val measureWidth = musicAreaWidth / visibleMeasures.size.toFloat()

        measureNumPaint.color = SlateMuted.toArgb()
        measureNumPaint.textSize = (lineSpacing * 0.92f).coerceIn(18f, 34f)

        for ((localIdx, measure) in visibleMeasures.withIndex()) {
            val globalMeasureIdx = visibleStart + localIdx
            val mLeft = musicAreaLeft + localIdx * measureWidth
            val mRight = mLeft + measureWidth

            // Measure number above top staff
            drawContext.canvas.nativeCanvas.drawText(
                measure.number.toString(),
                mLeft + lineSpacing * 0.25f,
                trebleTopY - lineSpacing * 0.85f,
                measureNumPaint
            )

            // Draw barline at right edge of measure (double barline on very last measure of the piece)
            val isFinalMeasure = globalMeasureIdx == piece.measures.lastIndex
            if (isFinalMeasure) {
                val thickW = staffLineStroke * 2.8f
                val thinX = mRight - thickW * 1.9f
                drawLine(staffLineColor, Offset(thinX, trebleTopY), Offset(thinX, bassBottomY), staffLineStroke * 1.15f)
                drawLine(staffLineColor, Offset(mRight - thickW * 0.5f, trebleTopY), Offset(mRight - thickW * 0.5f, bassBottomY), thickW)
            } else {
                drawLine(staffLineColor, Offset(mRight, trebleTopY), Offset(mRight, bassBottomY), staffLineStroke * 1.3f)
            }

            // Place steps cleanly across the measure (blending rhythmic position + even readability)
            val steps = measure.steps
            if (steps.isEmpty()) continue
            val padLeft = (lineSpacing * 1.35f).coerceAtMost(measureWidth * 0.22f)
            val padRight = (lineSpacing * 1.25f).coerceAtMost(measureWidth * 0.20f)
            val usableWidth = (measureWidth - padLeft - padRight).coerceAtLeast(lineSpacing)

            for ((stepIdx, step) in steps.withIndex()) {
                val propFraction = if (measure.totalTicks > 0) {
                    (step.tickOffset.toFloat() / measure.totalTicks.toFloat()).coerceIn(0f, 0.92f)
                } else {
                    0f
                }
                val evenFraction = if (steps.size == 1) {
                    0.32f
                } else {
                    stepIdx.toFloat() / steps.size.toFloat()
                }
                val blendedFraction = propFraction * 0.45f + evenFraction * 0.55f
                val stepX = mLeft + padLeft + blendedFraction * usableWidth

                val playableIdx = step.playableIndex
                val isStepActive = !completed && playableIdx != null && playableIdx == currentPlayableIndex
                val isStepDone = completed || (playableIdx != null && playableIdx < currentPlayableIndex)

                // Active step vertical luminous cursor spanning both staves
                if (isStepActive) {
                    val cursorWidth = (lineSpacing * 2.5f).coerceAtMost(usableWidth * 0.48f)
                    val cursorColor = when {
                        isTransitioning -> PineGreen.copy(alpha = 0.20f)
                        isWrongHint -> WarmAmber.copy(alpha = 0.20f)
                        else -> FestiveGold.copy(alpha = 0.22f)
                    }
                    val cursorBorder = when {
                        isTransitioning -> PineGreen.copy(alpha = 0.65f)
                        isWrongHint -> WarmAmber.copy(alpha = 0.70f)
                        else -> FestiveGold.copy(alpha = 0.75f)
                    }
                    drawRoundRect(
                        color = cursorColor,
                        topLeft = Offset(stepX - cursorWidth / 2f, trebleTopY - lineSpacing * 0.75f),
                        size = Size(cursorWidth, (bassBottomY - trebleTopY) + lineSpacing * 1.5f),
                        cornerRadius = CornerRadius(lineSpacing * 0.55f, lineSpacing * 0.55f)
                    )
                    drawRoundRect(
                        color = cursorBorder,
                        topLeft = Offset(stepX - cursorWidth / 2f, trebleTopY - lineSpacing * 0.75f),
                        size = Size(cursorWidth, (bassBottomY - trebleTopY) + lineSpacing * 1.5f),
                        cornerRadius = CornerRadius(lineSpacing * 0.55f, lineSpacing * 0.55f),
                        style = Stroke(width = (lineSpacing * 0.10f).coerceAtLeast(1.8f))
                    )
                }

                // Draw Treble (Right Hand) event
                step.treble?.let { ev ->
                    val evColor = eventColor(
                        event = ev,
                        clef = Clef.TREBLE,
                        isStepActive = isStepActive,
                        isStepDone = isStepDone,
                        isHandMatched = rightHandMatched || isTransitioning,
                        isWrongHint = isWrongHint
                    )
                    val showSparkles = isStepActive && ev.requiresAttack && (rightHandMatched || isTransitioning)
                    drawScoreEvent(
                        event = ev,
                        clef = Clef.TREBLE,
                        centerX = stepX,
                        staffBottomY = trebleBottomY,
                        lineSpacing = lineSpacing,
                        staffLineStroke = staffLineStroke,
                        staffLineColor = staffLineColor,
                        color = evColor,
                        showSparkles = showSparkles
                    )
                }

                // Draw Bass (Left Hand) event
                step.bass?.let { ev ->
                    val evColor = eventColor(
                        event = ev,
                        clef = Clef.BASS,
                        isStepActive = isStepActive,
                        isStepDone = isStepDone,
                        isHandMatched = leftHandMatched || isTransitioning,
                        isWrongHint = isWrongHint
                    )
                    val showSparkles = isStepActive && ev.requiresAttack && (leftHandMatched || isTransitioning)
                    drawScoreEvent(
                        event = ev,
                        clef = Clef.BASS,
                        centerX = stepX,
                        staffBottomY = bassBottomY,
                        lineSpacing = lineSpacing,
                        staffLineStroke = staffLineStroke,
                        staffLineColor = staffLineColor,
                        color = evColor,
                        showSparkles = showSparkles
                    )
                }
            }
        }
    }
}

private fun eventColor(
    event: ScoreNoteEvent,
    clef: Clef,
    isStepActive: Boolean,
    isStepDone: Boolean,
    isHandMatched: Boolean,
    isWrongHint: Boolean
): Color {
    if (event.isRest) {
        return if (isStepDone) SlateMuted.copy(alpha = 0.45f) else SlateMuted
    }
    if (event.isTiedContinuation) {
        return if (isStepDone) PineGreen.copy(alpha = 0.50f) else SlateMuted.copy(alpha = 0.72f)
    }
    return when {
        isStepDone -> PineGreen.copy(alpha = 0.75f)
        isStepActive && isHandMatched -> PineGreen
        isStepActive && isWrongHint -> WarmAmber
        isStepActive && clef == Clef.TREBLE -> ChristmasRed
        isStepActive && clef == Clef.BASS -> Color(0xFF1D4ED8)
        else -> SlateDark
    }
}

private fun DrawScope.drawScoreEvent(
    event: ScoreNoteEvent,
    clef: Clef,
    centerX: Float,
    staffBottomY: Float,
    lineSpacing: Float,
    staffLineStroke: Float,
    staffLineColor: Color,
    color: Color,
    showSparkles: Boolean
) {
    val note = event.note
    if (note == null) {
        drawRestSymbol(
            durationType = event.durationType,
            centerX = centerX,
            staffBottomY = staffBottomY,
            lineSpacing = lineSpacing,
            color = color
        )
        return
    }

    val noteY = staffBottomY - note.staffStep * (lineSpacing / 2f)

    // Draw all required ledger lines below (< 0) or above (> 8) the 5-line staff
    val ledgerHalfW = lineSpacing * 0.92f
    if (note.staffStep <= -2) {
        var step = -2
        while (step >= note.staffStep) {
            val ly = staffBottomY - step * (lineSpacing / 2f)
            drawLine(staffLineColor, Offset(centerX - ledgerHalfW, ly), Offset(centerX + ledgerHalfW, ly), staffLineStroke * 1.1f, StrokeCap.Round)
            step -= 2
        }
    }
    if (note.staffStep >= 10) {
        var step = 10
        while (step <= note.staffStep) {
            val ly = staffBottomY - step * (lineSpacing / 2f)
            drawLine(staffLineColor, Offset(centerX - ledgerHalfW, ly), Offset(centerX + ledgerHalfW, ly), staffLineStroke * 1.1f, StrokeCap.Round)
            step += 2
        }
    }

    // Explicit accidental (♯, ♭, ♮) left of notehead
    val accX = centerX - lineSpacing * 1.18f
    when (event.displayedAccidental) {
        DisplayedAccidental.SHARP -> drawSharpSymbol(Offset(accX, noteY), lineSpacing * 0.78f, color)
        DisplayedAccidental.FLAT -> drawFlatSymbol(Offset(accX, noteY), lineSpacing * 0.78f, color)
        DisplayedAccidental.NATURAL -> drawNaturalSymbol(Offset(accX, noteY), lineSpacing * 0.78f, color)
        DisplayedAccidental.NONE -> Unit
    }

    // Incoming tie arc for sustained tied notes
    if (event.isTiedContinuation) {
        val tieDir = if (note.stemUp) 1f else -1f
        val tiePath = Path().apply {
            moveTo(centerX - lineSpacing * 1.6f, noteY + tieDir * lineSpacing * 0.45f)
            quadraticTo(
                centerX - lineSpacing * 0.95f,
                noteY + tieDir * lineSpacing * 0.95f,
                centerX - lineSpacing * 0.35f,
                noteY + tieDir * lineSpacing * 0.42f
            )
        }
        drawPath(tiePath, color = color, style = Stroke(width = (lineSpacing * 0.11f).coerceAtLeast(1.8f), cap = StrokeCap.Round))
    }

    if (showSparkles) {
        drawFestiveSparkles(center = Offset(centerX, noteY), radius = lineSpacing * 1.35f)
    }

    val headW = if (event.durationType == NoteDurationType.WHOLE) lineSpacing * 1.24f else lineSpacing * 1.12f
    val headH = lineSpacing * 0.84f

    // Stem + flags (for half, quarter, eighth, sixteenth)
    if (event.durationType.hasStem) {
        val stemUp = note.stemUp
        val stemStroke = (lineSpacing * 0.125f).coerceAtLeast(2.0f)
        val stemLen = lineSpacing * 2.85f
        val stemX = if (stemUp) centerX + headW * 0.43f else centerX - headW * 0.43f
        val stemEndY = if (stemUp) noteY - stemLen else noteY + stemLen
        drawLine(color, Offset(stemX, noteY), Offset(stemX, stemEndY), stemStroke, StrokeCap.Round)

        // Flags for eighth / sixteenth notes
        for (f in 0 until event.durationType.flagCount) {
            val flagStartY = if (stemUp) stemEndY + f * lineSpacing * 0.55f else stemEndY - f * lineSpacing * 0.55f
            val dir = if (stemUp) 1f else -1f
            val flagPath = Path().apply {
                moveTo(stemX, flagStartY)
                cubicTo(
                    stemX + lineSpacing * 0.72f, flagStartY + dir * lineSpacing * 0.42f,
                    stemX + lineSpacing * 0.80f, flagStartY + dir * lineSpacing * 1.05f,
                    stemX + lineSpacing * 0.25f, flagStartY + dir * lineSpacing * 1.48f
                )
            }
            drawPath(
                path = flagPath,
                color = color,
                style = Stroke(width = stemStroke * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    // Notehead (hollow for whole/half, filled for quarter/eighth/sixteenth)
    val tiltDegrees = if (event.durationType == NoteDurationType.WHOLE) -6f else -18f
    withTransform({
        rotate(degrees = tiltDegrees, pivot = Offset(centerX, noteY))
    }) {
        if (event.durationType.isHollowHead) {
            drawOval(
                color = Color.White,
                topLeft = Offset(centerX - headW / 2f, noteY - headH / 2f),
                size = Size(headW, headH)
            )
            drawOval(
                color = color,
                topLeft = Offset(centerX - headW / 2f, noteY - headH / 2f),
                size = Size(headW, headH),
                style = Stroke(width = (lineSpacing * 0.20f).coerceAtLeast(2.4f))
            )
        } else {
            drawOval(
                color = color,
                topLeft = Offset(centerX - headW / 2f, noteY - headH / 2f),
                size = Size(headW, headH)
            )
        }
    }

    // Augmentation dot (nudged slightly above line if note sits on a staff line)
    if (event.dotted) {
        val dotY = if (note.staffStep % 2 == 0) noteY - lineSpacing * 0.24f else noteY
        drawCircle(
            color = color,
            radius = (lineSpacing * 0.16f).coerceAtLeast(2.4f),
            center = Offset(centerX + headW * 0.82f, dotY)
        )
    }
}

private fun DrawScope.drawRestSymbol(
    durationType: NoteDurationType,
    centerX: Float,
    staffBottomY: Float,
    lineSpacing: Float,
    color: Color
) {
    when (durationType) {
        NoteDurationType.WHOLE -> {
            // Hangs down from the 4th line from bottom (staffStep = 6)
            val line4Y = staffBottomY - 3f * lineSpacing
            drawRect(
                color = color,
                topLeft = Offset(centerX - lineSpacing * 0.48f, line4Y),
                size = Size(lineSpacing * 0.96f, lineSpacing * 0.44f)
            )
        }

        NoteDurationType.HALF -> {
            // Sits on top of the 3rd (middle) line (staffStep = 4)
            val line3Y = staffBottomY - 2f * lineSpacing
            drawRect(
                color = color,
                topLeft = Offset(centerX - lineSpacing * 0.48f, line3Y - lineSpacing * 0.44f),
                size = Size(lineSpacing * 0.96f, lineSpacing * 0.44f)
            )
        }

        NoteDurationType.QUARTER -> {
            // Classic stylized quarter rest zigzag centered on middle line
            val midY = staffBottomY - 2f * lineSpacing
            val stroke = (lineSpacing * 0.17f).coerceAtLeast(2.2f)
            val path = Path().apply {
                moveTo(centerX - lineSpacing * 0.18f, midY - lineSpacing * 1.15f)
                lineTo(centerX + lineSpacing * 0.28f, midY - lineSpacing * 0.45f)
                lineTo(centerX - lineSpacing * 0.22f, midY + lineSpacing * 0.15f)
                lineTo(centerX + lineSpacing * 0.22f, midY + lineSpacing * 0.72f)
                cubicTo(
                    centerX - lineSpacing * 0.30f, midY + lineSpacing * 0.65f,
                    centerX - lineSpacing * 0.32f, midY + lineSpacing * 1.25f,
                    centerX + lineSpacing * 0.14f, midY + lineSpacing * 1.32f
                )
            }
            drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        NoteDurationType.EIGHTH,
        NoteDurationType.SIXTEENTH -> {
            val midY = staffBottomY - 2f * lineSpacing
            val stroke = (lineSpacing * 0.15f).coerceAtLeast(2.0f)
            drawCircle(color, radius = lineSpacing * 0.20f, center = Offset(centerX - lineSpacing * 0.20f, midY - lineSpacing * 0.35f))
            val path = Path().apply {
                moveTo(centerX - lineSpacing * 0.15f, midY - lineSpacing * 0.30f)
                quadraticTo(centerX + lineSpacing * 0.22f, midY - lineSpacing * 0.12f, centerX + lineSpacing * 0.32f, midY - lineSpacing * 0.45f)
                lineTo(centerX - lineSpacing * 0.12f, midY + lineSpacing * 0.95f)
            }
            drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.drawNaturalSymbol(center: Offset, unit: Float, color: Color) {
    val vStroke = (unit * 0.12f).coerceAtLeast(2.0f)
    val hStroke = (unit * 0.18f).coerceAtLeast(2.6f)
    val halfW = unit * 0.26f
    val barY = unit * 0.28f
    val tilt = unit * 0.10f

    // Left vertical bar (extends up)
    drawLine(color, Offset(center.x - halfW, center.y - unit * 0.95f), Offset(center.x - halfW, center.y + barY + tilt), vStroke, StrokeCap.Round)
    // Right vertical bar (extends down)
    drawLine(color, Offset(center.x + halfW, center.y - barY - tilt), Offset(center.x + halfW, center.y + unit * 0.95f), vStroke, StrokeCap.Round)
    // Top & bottom angled crossbars
    drawLine(color, Offset(center.x - halfW, center.y - barY + tilt), Offset(center.x + halfW, center.y - barY - tilt), hStroke, StrokeCap.Round)
    drawLine(color, Offset(center.x - halfW, center.y + barY + tilt), Offset(center.x + halfW, center.y + barY - tilt), hStroke, StrokeCap.Round)
}

// Standard key signature staff steps on Treble (E4 = 0) and Bass (G2 = 0)
private val TREBLE_SHARP_STEPS = intArrayOf(8, 5, 9, 6, 3, 7, 4) // F5 C5 G5 D5 A4 E5 B4
private val TREBLE_FLAT_STEPS = intArrayOf(4, 7, 3, 6, 2, 5, 1)  // B4 E5 A4 D5 G4 C5 F4
private val BASS_SHARP_STEPS = intArrayOf(6, 3, 7, 4, 1, 5, 2)   // F3 C3 G3 D3 A2 E3 B2
private val BASS_FLAT_STEPS = intArrayOf(2, 5, 1, 4, 0, 3, -1)   // B2 E3 A2 D3 G2 C3 F2
