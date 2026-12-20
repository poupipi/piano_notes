package com.pianonotes.model

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

enum class NoteNotationSystem(val labelFr: String, val exampleLabel: String) {
    FRENCH("Français", "Do, Ré, Mi, Fa, Sol, La, Si"),
    GERMAN("Allemand (animaux)", "C, D, E, F, G, A, H + figurines")
}

data class GermanNoteMascot(
    val letter: String,
    val emoji: String,
    val animalName: String
)

enum class Clef(val labelFr: String) {
    TREBLE("Clé de sol"),
    BASS("Clé de fa")
}

enum class Accidental(val symbol: String, val spokenFr: String) {
    NATURAL("", ""),
    SHARP("♯", "dièse"),
    FLAT("♭", "bémol")
}

enum class DifficultyLevel(
    val levelNumber: Int,
    val shortTitleFr: String,
    val titleFr: String,
    val subtitleFr: String,
    val titleDe: String,
    val subtitleDe: String,
    val emoji: String
) {
    LEVEL_1_F3_G4_NATURAL(
        levelNumber = 1,
        shortTitleFr = "Niveau 1",
        titleFr = "Niveau 1 • Fa3 à Sol4",
        subtitleFr = "Fa3–Do4 (clé de fa) + Do4–Sol4 (clé de sol)",
        titleDe = "Niveau 1 • F3 à G4",
        subtitleDe = "F3–C4 (clé de fa) + C4–G4 (clé de sol)",
        emoji = "❄️"
    ),
    LEVEL_2_F3_G4_ACCIDENTALS(
        levelNumber = 2,
        shortTitleFr = "Niveau 2",
        titleFr = "Niveau 2 • Fa3 à Sol4 (♯ / ♭)",
        subtitleFr = "Fa3 à Sol4 avec touches noires dièses ♯ et bémols ♭",
        titleDe = "Niveau 2 • F3 à G4 (♯ / ♭)",
        subtitleDe = "F3 à G4 avec touches noires ♯ et ♭",
        emoji = "🎁"
    ),
    LEVEL_3_C3_C5_ACCIDENTALS(
        levelNumber = 3,
        shortTitleFr = "Niveau 3",
        titleFr = "Niveau 3 • Do3 à Do5 (♯ / ♭)",
        subtitleFr = "2 octaves complètes (clé de fa + sol) avec ♯ et ♭",
        titleDe = "Niveau 3 • C3 à C5 (♯ / ♭)",
        subtitleDe = "2 octaves complètes (F + G) avec ♯ et ♭",
        emoji = "🌟"
    );

    fun titleFor(notation: NoteNotationSystem): String =
        if (notation == NoteNotationSystem.GERMAN) titleDe else titleFr

    fun subtitleFor(notation: NoteNotationSystem): String =
        if (notation == NoteNotationSystem.GERMAN) subtitleDe else subtitleFr

    companion object {
        fun fromNumber(number: Int): DifficultyLevel =
            entries.firstOrNull { it.levelNumber == number.coerceIn(1, entries.size) }
                ?: LEVEL_1_F3_G4_NATURAL
    }
}

/**
 * A single playable musical prompt on either Treble or Bass clef, including optional
 * sharp or flat accidental spelling and both French (Do..Si) and German (C..H + mascot) naming.
 */
data class StaffNote(
    val id: String,
    val baseFrenchName: String,
    val octave: Int,
    val clef: Clef,
    val accidental: Accidental,
    val midiNumber: Int,
    val staffStep: Int
) {
    val frequencyHz: Float
        get() = (440.0 * 2.0.pow((midiNumber - 69) / 12.0)).toFloat()

    /** French name like "Do", "Fa♯", "Si♭". */
    val shortFrenchName: String
        get() = "$baseFrenchName${accidental.symbol}"

    /** French name with octave, e.g. "Fa♯3", "Do4", "Si♭4". */
    val displayFrenchName: String
        get() = "$shortFrenchName$octave"

    /** German mascot paired with the base note letter (C=Clown, D=Dino, E=Elefant, F=Frosch, G=Giraffe, A=Affe, H=Hund). */
    val germanMascot: GermanNoteMascot
        get() = NoteNotationHelper.germanMascotForFrenchBase(baseFrenchName)

    /** German note name without octave (e.g. "C", "F♯", "H♭ (B)"). */
    val shortGermanName: String
        get() = if (germanMascot.letter == "H" && accidental == Accidental.FLAT) {
            "H♭ (B)"
        } else {
            "${germanMascot.letter}${accidental.symbol}"
        }

    /** Display name formatted for the active [NoteNotationSystem]. */
    fun displayName(notation: NoteNotationSystem): String = when (notation) {
        NoteNotationSystem.FRENCH -> displayFrenchName
        NoteNotationSystem.GERMAN -> "${shortGermanName}$octave"
    }

    /** Short kid-friendly label shown right under the staff (no redundant octave clutter on main badge). */
    fun staffCaptionName(notation: NoteNotationSystem): String = when (notation) {
        NoteNotationSystem.FRENCH -> shortFrenchName
        NoteNotationSystem.GERMAN -> shortGermanName
    }

    /** Standard music engraving rule: notes on or above the 3rd (middle) line have downward stems. */
    val stemUp: Boolean
        get() = staffStep < 4

    /** Ledger line below bottom line (Do4 in treble clef). */
    val needsBottomLedgerLine: Boolean
        get() = staffStep <= -2

    /** Ledger line above top line (Do4 in bass clef). */
    val needsTopLedgerLine: Boolean
        get() = staffStep >= 10
}

object NoteNotationHelper {
    val germanMascotsByFrenchBase: Map<String, GermanNoteMascot> = mapOf(
        "Do" to GermanNoteMascot("C", "🤡", "Clown"),
        "Ré" to GermanNoteMascot("D", "🦕", "Dino"),
        "Mi" to GermanNoteMascot("E", "🐘", "Elefant"),
        "Fa" to GermanNoteMascot("F", "🐸", "Frosch"),
        "Sol" to GermanNoteMascot("G", "🦒", "Giraffe"),
        "La" to GermanNoteMascot("A", "🐵", "Affe"),
        "Si" to GermanNoteMascot("H", "🐶", "Hund")
    )

    fun germanMascotForFrenchBase(baseFrenchName: String): GermanNoteMascot =
        germanMascotsByFrenchBase[baseFrenchName] ?: GermanNoteMascot("C", "🤡", "Clown")
}

object NoteCatalog {

    // --- Treble Clef (C4..C5) Natural Notes ---
    val trebleNaturalNotes: List<StaffNote> = listOf(
        StaffNote("T_DO4", "Do", 4, Clef.TREBLE, Accidental.NATURAL, 60, -2),
        StaffNote("T_RE4", "Ré", 4, Clef.TREBLE, Accidental.NATURAL, 62, -1),
        StaffNote("T_MI4", "Mi", 4, Clef.TREBLE, Accidental.NATURAL, 64, 0),
        StaffNote("T_FA4", "Fa", 4, Clef.TREBLE, Accidental.NATURAL, 65, 1),
        StaffNote("T_SOL4", "Sol", 4, Clef.TREBLE, Accidental.NATURAL, 67, 2),
        StaffNote("T_LA4", "La", 4, Clef.TREBLE, Accidental.NATURAL, 69, 3),
        StaffNote("T_SI4", "Si", 4, Clef.TREBLE, Accidental.NATURAL, 71, 4),
        StaffNote("T_DO5", "Do", 5, Clef.TREBLE, Accidental.NATURAL, 72, 5)
    )

    // --- Treble Clef (C4..C5) Black Keys (both # and b spellings mixed) ---
    val trebleBlackKeyNotes: List<StaffNote> = listOf(
        StaffNote("T_DO4_SHARP", "Do", 4, Clef.TREBLE, Accidental.SHARP, 61, -2),
        StaffNote("T_RE4_FLAT", "Ré", 4, Clef.TREBLE, Accidental.FLAT, 61, -1),
        StaffNote("T_RE4_SHARP", "Ré", 4, Clef.TREBLE, Accidental.SHARP, 63, -1),
        StaffNote("T_MI4_FLAT", "Mi", 4, Clef.TREBLE, Accidental.FLAT, 63, 0),
        StaffNote("T_FA4_SHARP", "Fa", 4, Clef.TREBLE, Accidental.SHARP, 66, 1),
        StaffNote("T_SOL4_FLAT", "Sol", 4, Clef.TREBLE, Accidental.FLAT, 66, 2),
        StaffNote("T_SOL4_SHARP", "Sol", 4, Clef.TREBLE, Accidental.SHARP, 68, 2),
        StaffNote("T_LA4_FLAT", "La", 4, Clef.TREBLE, Accidental.FLAT, 68, 3),
        StaffNote("T_LA4_SHARP", "La", 4, Clef.TREBLE, Accidental.SHARP, 70, 3),
        StaffNote("T_SI4_FLAT", "Si", 4, Clef.TREBLE, Accidental.FLAT, 70, 4)
    )

    // --- Bass Clef (C3..C4) Natural Notes ---
    val bassNaturalNotes: List<StaffNote> = listOf(
        StaffNote("B_DO3", "Do", 3, Clef.BASS, Accidental.NATURAL, 48, 3),
        StaffNote("B_RE3", "Ré", 3, Clef.BASS, Accidental.NATURAL, 50, 4),
        StaffNote("B_MI3", "Mi", 3, Clef.BASS, Accidental.NATURAL, 52, 5),
        StaffNote("B_FA3", "Fa", 3, Clef.BASS, Accidental.NATURAL, 53, 6),
        StaffNote("B_SOL3", "Sol", 3, Clef.BASS, Accidental.NATURAL, 55, 7),
        StaffNote("B_LA3", "La", 3, Clef.BASS, Accidental.NATURAL, 57, 8),
        StaffNote("B_SI3", "Si", 3, Clef.BASS, Accidental.NATURAL, 59, 9),
        StaffNote("B_DO4", "Do", 4, Clef.BASS, Accidental.NATURAL, 60, 10)
    )

    // --- Bass Clef (C3..C4) Black Keys (both # and b spellings mixed) ---
    val bassBlackKeyNotes: List<StaffNote> = listOf(
        StaffNote("B_DO3_SHARP", "Do", 3, Clef.BASS, Accidental.SHARP, 49, 3),
        StaffNote("B_RE3_FLAT", "Ré", 3, Clef.BASS, Accidental.FLAT, 49, 4),
        StaffNote("B_RE3_SHARP", "Ré", 3, Clef.BASS, Accidental.SHARP, 51, 4),
        StaffNote("B_MI3_FLAT", "Mi", 3, Clef.BASS, Accidental.FLAT, 51, 5),
        StaffNote("B_FA3_SHARP", "Fa", 3, Clef.BASS, Accidental.SHARP, 54, 6),
        StaffNote("B_SOL3_FLAT", "Sol", 3, Clef.BASS, Accidental.FLAT, 54, 7),
        StaffNote("B_SOL3_SHARP", "Sol", 3, Clef.BASS, Accidental.SHARP, 56, 7),
        StaffNote("B_LA3_FLAT", "La", 3, Clef.BASS, Accidental.FLAT, 56, 8),
        StaffNote("B_LA3_SHARP", "La", 3, Clef.BASS, Accidental.SHARP, 58, 8),
        StaffNote("B_SI3_FLAT", "Si", 3, Clef.BASS, Accidental.FLAT, 58, 9)
    )

    private const val MIDI_F3 = 53
    private const val MIDI_G4 = 67

    fun notesForLevel(level: DifficultyLevel): List<StaffNote> = when (level) {
        DifficultyLevel.LEVEL_1_F3_G4_NATURAL ->
            (bassNaturalNotes + trebleNaturalNotes).filter { it.midiNumber in MIDI_F3..MIDI_G4 }

        DifficultyLevel.LEVEL_2_F3_G4_ACCIDENTALS ->
            (bassNaturalNotes + bassBlackKeyNotes + trebleNaturalNotes + trebleBlackKeyNotes)
                .filter { it.midiNumber in MIDI_F3..MIDI_G4 }

        DifficultyLevel.LEVEL_3_C3_C5_ACCIDENTALS ->
            bassNaturalNotes + bassBlackKeyNotes + trebleNaturalNotes + trebleBlackKeyNotes
    }

    /**
     * Maps any played MIDI note in C3..C5 to a clean [StaffNote] for live calibration display.
     * Uses Bass Clef for C3..B3 (48..59) and Treble Clef for C4..C5 (60..72).
     */
    fun calibrationNoteForMidi(midiNumber: Int): StaffNote? {
        if (midiNumber in 60..72) {
            return (trebleNaturalNotes + trebleBlackKeyNotes).firstOrNull { it.midiNumber == midiNumber }
        }
        if (midiNumber in 48..59) {
            return (bassNaturalNotes + bassBlackKeyNotes).firstOrNull { it.midiNumber == midiNumber }
        }
        return null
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

    val germanName: String
        get() = GERMAN_CHROMATIC_NAMES[Math.floorMod(midiNumber, 12)]

    val octave: Int
        get() = (midiNumber / 12) - 1

    val fullFrenchLabel: String
        get() = "$frenchName$octave"

    val fullGermanLabel: String
        get() = "$germanName$octave"

    fun fullLabel(notation: NoteNotationSystem): String = when (notation) {
        NoteNotationSystem.FRENCH -> fullFrenchLabel
        NoteNotationSystem.GERMAN -> fullGermanLabel
    }

    val calibrationStaffNote: StaffNote?
        get() = NoteCatalog.calibrationNoteForMidi(midiNumber)

    companion object {
        private val FRENCH_CHROMATIC_NAMES = arrayOf(
            "Do", "Do♯", "Ré", "Ré♯", "Mi", "Fa",
            "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si"
        )
        private val GERMAN_CHROMATIC_NAMES = arrayOf(
            "C", "C♯", "D", "D♯", "E", "F",
            "F♯", "G", "G♯", "A", "H♭", "H"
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
