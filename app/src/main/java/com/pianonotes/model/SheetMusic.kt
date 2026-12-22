package com.pianonotes.model

/**
 * Configurable verification strictness while a sheet music score is open:
 * - [STRICT]: pauses on any wrong or missed note until the child plays the exact expected note(s).
 * - [TOLERANT]: keeps the score flowing (via +1 look-ahead and wrong-note advance) while marking
 *   any missed or badly played note in red.
 */
enum class ScorePlayMode(val shortLabelFr: String, val descriptionFr: String) {
    STRICT("Strict", "S'arrête à la moindre fausse note"),
    TOLERANT("Tolérant", "Continue et marque les notes ratées en rouge")
}

/**
 * End-of-piece summary combining clean notes, wrong/missed notes, proportional accuracy,
 * points score, and a 1–5 star rating (5 stars strictly reserved for zero mistakes).
 */
data class ScoreCompletionSummary(
    val totalSteps: Int,
    val correctNotes: Int,
    val wrongNotes: Int,
    val accuracyPercent: Int,
    val scorePoints: Int,
    val stars: Int
)

object ScoreResultCalculator {
    fun evaluate(
        totalSteps: Int,
        missedStepCount: Int,
        wrongAttempts: Int
    ): ScoreCompletionSummary {
        val safeTotal = totalSteps.coerceAtLeast(1)
        val clampedMissed = missedStepCount.coerceIn(0, safeTotal)
        val correctNotes = (safeTotal - clampedMissed).coerceAtLeast(0)
        val wrongNotes = maxOf(clampedMissed, wrongAttempts.coerceAtLeast(0))

        val accuracyPercent = if (wrongNotes == 0) {
            100
        } else {
            val denom = (correctNotes + wrongNotes).coerceAtLeast(1)
            ((correctNotes * 100) / denom).coerceIn(0, 99)
        }

        // 5 stars strictly when ZERO wrong/missed notes; otherwise based on good/wrong proportion
        val stars = when {
            wrongNotes == 0 -> 5
            accuracyPercent >= 85 -> 4
            accuracyPercent >= 70 -> 3
            accuracyPercent >= 50 -> 2
            else -> 1
        }

        val perfectBonus = if (wrongNotes == 0) safeTotal * 50 else 0
        val rawScore = (correctNotes * 100) - (wrongNotes * 25) + perfectBonus
        val scorePoints = rawScore.coerceAtLeast(50)

        return ScoreCompletionSummary(
            totalSteps = safeTotal,
            correctNotes = correctNotes,
            wrongNotes = wrongNotes,
            accuracyPercent = accuracyPercent,
            scorePoints = scorePoints,
            stars = stars
        )
    }
}

/**
 * Standard musical note/rest visual duration types for rendering on [ScoreGrandStaff].
 * Rhythm is visual-only in V1 (verification is note-only without tempo pressure).
 */
enum class NoteDurationType(
    val quarterBeats: Float,
    val isHollowHead: Boolean,
    val hasStem: Boolean,
    val flagCount: Int
) {
    WHOLE(4.0f, isHollowHead = true, hasStem = false, flagCount = 0),
    HALF(2.0f, isHollowHead = true, hasStem = true, flagCount = 0),
    QUARTER(1.0f, isHollowHead = false, hasStem = true, flagCount = 0),
    EIGHTH(0.5f, isHollowHead = false, hasStem = true, flagCount = 1),
    SIXTEENTH(0.25f, isHollowHead = false, hasStem = true, flagCount = 2);

    companion object {
        fun fromMusicXmlType(typeText: String?, durationTicks: Int, divisions: Int): NoteDurationType {
            return when (typeText?.trim()?.lowercase()) {
                "whole", "breve" -> WHOLE
                "half" -> HALF
                "quarter" -> QUARTER
                "eighth" -> EIGHTH
                "16th", "32nd", "64th" -> SIXTEENTH
                else -> {
                    val quarters = if (divisions > 0) durationTicks.toFloat() / divisions.toFloat() else 1f
                    when {
                        quarters >= 3.5f -> WHOLE
                        quarters >= 1.75f -> HALF
                        quarters >= 0.85f -> QUARTER
                        quarters >= 0.4f -> EIGHTH
                        else -> SIXTEENTH
                    }
                }
            }
        }
    }
}

/**
 * Explicit accidental symbol drawn immediately before a notehead on the staff,
 * taking the measure's key signature and prior accidentals in the same measure into account.
 */
enum class DisplayedAccidental(val symbol: String) {
    NONE(""),
    SHARP("♯"),
    FLAT("♭"),
    NATURAL("♮")
}

/**
 * One visual event (a note or a rest) on a single staff (Treble or Bass) at a specific tick offset.
 */
data class ScoreNoteEvent(
    val note: StaffNote?,
    val durationType: NoteDurationType,
    val durationTicks: Int = 1,
    val dotted: Boolean = false,
    val isTiedContinuation: Boolean = false,
    val displayedAccidental: DisplayedAccidental = DisplayedAccidental.NONE
) {
    val isRest: Boolean get() = note == null
    val requiresAttack: Boolean get() = note != null && !isTiedContinuation
}

/**
 * One vertical chronological slice inside a [ScoreMeasure], combining up to one Treble (right hand)
 * event and up to one Bass (left hand) event.
 */
data class ScoreStep(
    val measureIndex: Int,
    val stepInMeasure: Int,
    val tickOffset: Int,
    val playableIndex: Int?,
    val treble: ScoreNoteEvent? = null,
    val bass: ScoreNoteEvent? = null
) {
    val trebleAttackNote: StaffNote? get() = treble?.takeIf { it.requiresAttack }?.note
    val bassAttackNote: StaffNote? get() = bass?.takeIf { it.requiresAttack }?.note
    val isPlayable: Boolean get() = trebleAttackNote != null || bassAttackNote != null
    val isTwoHandAttack: Boolean get() = trebleAttackNote != null && bassAttackNote != null
}

/**
 * A single bar/measure of a [ScorePiece].
 */
data class ScoreMeasure(
    val number: Int,
    val totalTicks: Int,
    val steps: List<ScoreStep>
)

/**
 * Complete parsed sheet music piece ready for multi-measure display and step-by-step verification.
 */
data class ScorePiece(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val composer: String = "",
    val keySignatureFifths: Int = 0,
    val timeNumerator: Int = 4,
    val timeDenominator: Int = 4,
    val measures: List<ScoreMeasure>,
    val isBuiltIn: Boolean = false,
    val importWarnings: List<String> = emptyList()
) {
    val playableSteps: List<ScoreStep> by lazy {
        measures.flatMap { it.steps }.filter { it.isPlayable }
    }

    val totalPlayableSteps: Int get() = playableSteps.size
    val totalMeasures: Int get() = measures.size

    val hasTwoHands: Boolean by lazy {
        val steps = playableSteps
        steps.any { it.bassAttackNote != null } && steps.any { it.trebleAttackNote != null }
    }

    val midiRange: IntRange by lazy {
        val midis = playableSteps.flatMap { listOfNotNull(it.trebleAttackNote?.midiNumber, it.bassAttackNote?.midiNumber) }
        if (midis.isEmpty()) {
            45..75
        } else {
            val minMidi = (midis.min() - 4).coerceIn(36, 60)
            val maxMidi = (midis.max() + 4).coerceIn(60, 84)
            minMidi..maxMidi
        }
    }

    fun toLibraryEntry(): ScoreLibraryEntry = ScoreLibraryEntry(
        id = id,
        title = title,
        subtitle = subtitle,
        measureCount = totalMeasures,
        noteStepCount = totalPlayableSteps,
        isBuiltIn = isBuiltIn,
        hasTwoHands = hasTwoHands,
        importWarnings = importWarnings
    )
}

/**
 * Lightweight metadata displayed in the Sheet Music Library list.
 */
data class ScoreLibraryEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val measureCount: Int,
    val noteStepCount: Int,
    val isBuiltIn: Boolean,
    val hasTwoHands: Boolean,
    val importWarnings: List<String> = emptyList()
)

/**
 * Factory converting arbitrary MusicXML pitches (`step`, `alter`, `octave`, `clef`) into [StaffNote]
 * instances aligned with [NoteCatalog]'s staffStep convention:
 * - Treble Clef: bottom line E4 = 0 (C4 = -2, G4 = 2, C5 = 5)
 * - Bass Clef: bottom line G2 = 0 (C3 = 3, F3 = 6, C4 = 10)
 */
object StaffNoteFactory {
    private val stepToFrench: Map<String, String> = mapOf(
        "C" to "Do",
        "D" to "Ré",
        "E" to "Mi",
        "F" to "Fa",
        "G" to "Sol",
        "A" to "La",
        "B" to "Si"
    )

    private val stepToSemitone: Map<String, Int> = mapOf(
        "C" to 0,
        "D" to 2,
        "E" to 4,
        "F" to 5,
        "G" to 7,
        "A" to 9,
        "B" to 11
    )

    private val stepToDiatonic: Map<String, Int> = mapOf(
        "C" to 0,
        "D" to 1,
        "E" to 2,
        "F" to 3,
        "G" to 4,
        "A" to 5,
        "B" to 6
    )

    fun fromMusicXml(
        step: String,
        alter: Int,
        octave: Int,
        clef: Clef
    ): StaffNote {
        val cleanStep = step.trim().uppercase()
        val frenchBase = stepToFrench[cleanStep] ?: "Do"
        val baseSemitone = stepToSemitone[cleanStep] ?: 0
        val diatonicIndex = stepToDiatonic[cleanStep] ?: 0

        val clampedAlter = alter.coerceIn(-1, 1)
        val accidental = when {
            clampedAlter > 0 -> Accidental.SHARP
            clampedAlter < 0 -> Accidental.FLAT
            else -> Accidental.NATURAL
        }

        val midiNumber = ((octave + 1) * 12 + baseSemitone + alter).coerceIn(21, 108)
        val diatonicAbs = octave * 7 + diatonicIndex
        val staffStep = when (clef) {
            Clef.TREBLE -> diatonicAbs - (4 * 7 + 2) // E4 = 0
            Clef.BASS -> diatonicAbs - (2 * 7 + 4)   // G2 = 0
        }

        val clefPrefix = if (clef == Clef.TREBLE) "T" else "B"
        val accSuffix = when (accidental) {
            Accidental.SHARP -> "_SHARP"
            Accidental.FLAT -> "_FLAT"
            Accidental.NATURAL -> ""
        }
        return StaffNote(
            id = "${clefPrefix}_${cleanStep}${octave}${accSuffix}",
            baseFrenchName = frenchBase,
            octave = octave,
            clef = clef,
            accidental = accidental,
            midiNumber = midiNumber,
            staffStep = staffStep
        )
    }

    /**
     * Returns the default key-signature alteration (-1, 0, +1) for a diatonic pitch letter ("C".."B")
     * given MusicXML `<fifths>` (-7..+7).
     */
    fun keySignatureAlterForStep(step: String, fifths: Int): Int {
        val sharpOrder = listOf("F", "C", "G", "D", "A", "E", "B")
        val flatOrder = listOf("B", "E", "A", "D", "G", "C", "F")
        val s = step.trim().uppercase()
        return when {
            fifths > 0 -> if (s in sharpOrder.take(fifths.coerceAtMost(7))) 1 else 0
            fifths < 0 -> if (s in flatOrder.take((-fifths).coerceAtMost(7))) -1 else 0
            else -> 0
        }
    }
}
