package com.pianonotes.model

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * The 8 natural notes in treble clef from Middle C (Do4) to C5 (Do5).
 *
 * [staffStep] is measured in half-spaces relative to the bottom staff line (Mi4 = 0):
 * -2 = Do4 (first ledger line below staff)
 * -1 = Ré4 (space below 1st line)
 *  0 = Mi4 (1st line)
 *  1 = Fa4 (1st space)
 *  2 = Sol4 (2nd line)
 *  3 = La4 (2nd space)
 *  4 = Si4 (3rd line)
 *  5 = Do5 (3rd space)
 */
enum class TargetNote(
    val frenchName: String,
    val displayWithOctave: String,
    val midiNumber: Int,
    val frequencyHz: Float,
    val staffStep: Int
) {
    DO_4("Do", "Do (grave)", 60, 261.6256f, -2),
    RE_4("Ré", "Ré", 62, 293.6648f, -1),
    MI_4("Mi", "Mi", 64, 329.6276f, 0),
    FA_4("Fa", "Fa", 65, 349.2282f, 1),
    SOL_4("Sol", "Sol", 67, 391.9954f, 2),
    LA_4("La", "La", 69, 440.0000f, 3),
    SI_4("Si", "Si", 71, 493.8833f, 4),
    DO_5("Do", "Do (aigu)", 72, 523.2511f, 5);

    /** Standard music engraving rule: notes on or above the middle line (Si4) have downward stems. */
    val stemUp: Boolean
        get() = staffStep < 4

    /** True when the note requires a ledger line below the staff (Middle C). */
    val needsLedgerLine: Boolean
        get() = staffStep == -2

    companion object {
        fun fromMidi(midi: Int): TargetNote? = entries.firstOrNull { it.midiNumber == midi }
    }
}

data class DetectedNote(
    val midiNumber: Int,
    val frequencyHz: Float,
    val centsOffset: Float,
    val confidence: Float
) {
    val frenchName: String
        get() = FRENCH_CHROMATIC_NAMES[Math.floorMod(midiNumber, 12)]

    val octave: Int
        get() = (midiNumber / 12) - 1

    val fullFrenchLabel: String
        get() = "$frenchName$octave"

    val matchingTarget: TargetNote?
        get() = TargetNote.fromMidi(midiNumber)

    companion object {
        private val FRENCH_CHROMATIC_NAMES = arrayOf(
            "Do", "Do#", "Ré", "Ré#", "Mi", "Fa",
            "Fa#", "Sol", "Sol#", "La", "La#", "Si"
        )

        private const val LN2 = 0.6931471805599453

        /**
         * Maps a detected frequency in Hz (A4 = 440 Hz) to the closest chromatic MIDI note
         * and deviation in cents (-50..+50).
         */
        fun fromFrequency(frequencyHz: Float, confidence: Float): DetectedNote? {
            if (frequencyHz <= 20f || !frequencyHz.isFinite()) return null
            val exactMidi = 69.0 + 12.0 * (ln(frequencyHz / 440.0) / LN2)
            val roundedMidi = exactMidi.roundToInt()
            val cents = ((exactMidi - roundedMidi) * 100.0).toFloat()
            return DetectedNote(
                midiNumber = roundedMidi,
                frequencyHz = frequencyHz,
                centsOffset = cents,
                confidence = confidence
            )
        }

        fun isWithinTuningTolerance(centsOffset: Float, maxCents: Float = 42f): Boolean =
            abs(centsOffset) <= maxCents
    }
}
