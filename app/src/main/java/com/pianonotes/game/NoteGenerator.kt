package com.pianonotes.game

import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.NoteCatalog
import com.pianonotes.model.StaffNote
import kotlin.random.Random

/**
 * Generates notes for the chosen [DifficultyLevel] using a shuffled bag so every note
 * (and both sharp/flat spellings & clefs when enabled) appears regularly, while never
 * repeating the exact same MIDI pitch twice in a row.
 */
class NoteGenerator(
    private val random: Random = Random.Default
) {
    private var level: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL
    private val bag = ArrayDeque<StaffNote>()
    private var lastMidi: Int? = null

    fun reset(difficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL) {
        level = difficulty
        bag.clear()
        lastMidi = null
    }

    fun nextNote(): StaffNote {
        if (bag.isEmpty()) {
            refillBag()
        }
        var candidate = bag.removeFirst()
        // Avoid repeating the exact same piano key twice in a row (even enharmonically, e.g. Do#4 -> Reb4)
        var attempts = 0
        while (candidate.midiNumber == lastMidi && attempts < bag.size) {
            bag.addLast(candidate)
            candidate = bag.removeFirst()
            attempts++
        }
        lastMidi = candidate.midiNumber
        return candidate
    }

    private fun refillBag() {
        val pool = NoteCatalog.notesForLevel(level).toMutableList()
        pool.shuffle(random)
        if (lastMidi != null && pool.first().midiNumber == lastMidi && pool.size > 1) {
            val swapIndex = pool.indexOfFirst { it.midiNumber != lastMidi }
            if (swapIndex > 0) {
                val tmp = pool[0]
                pool[0] = pool[swapIndex]
                pool[swapIndex] = tmp
            }
        }
        bag.addAll(pool)
    }
}

/**
 * A simultaneous two-hand prompt combining one Bass Clef (left hand) note and one Treble Clef (right hand) note.
 */
data class TwoHandPair(
    val bassNote: StaffNote,
    val trebleNote: StaffNote
)

/**
 * Generates comfortable, harmonious simultaneous two-hand pairs (Bass Clef < C4 + Treble Clef >= C4)
 * for any [DifficultyLevel]:
 * - Keeps only classical consonances: minor/major 3rds, perfect 4ths, perfect 5ths, minor/major 6ths,
 *   and their compound equivalents at Level 3 (10ths, 11ths, 13ths), while excluding exact octaves (12)
 *   and twelfths (19) to prevent acoustic piano harmonic collisions.
 * - Enforces orthographic interval spelling via `(semitones, diatonicSteps)` and avoids mixing
 *   sharps (`♯`) and flats (`♭`) across hands so pairs are never visually awkward (e.g. `Fa♯3 + Do♯4`
 *   is allowed, whereas `Fa♯3 + Ré♭4` is rejected).
 * - Avoids consecutive repeats on either hand.
 */
class TwoHandNoteGenerator(
    private val random: Random = Random.Default
) {
    private var level: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL
    private val bag = ArrayDeque<TwoHandPair>()
    private var lastBassMidi: Int? = null
    private var lastTrebleMidi: Int? = null

    fun reset(difficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL) {
        level = difficulty
        bag.clear()
        lastBassMidi = null
        lastTrebleMidi = null
    }

    fun nextPair(): TwoHandPair {
        if (bag.isEmpty()) {
            refillBag()
        }
        var candidate = bag.removeFirst()
        // Prefer pairs that don't repeat either hand's previous key (prevents held-key carryover)
        var attempts = 0
        while (attempts < bag.size &&
            (candidate.bassNote.midiNumber == lastBassMidi || candidate.trebleNote.midiNumber == lastTrebleMidi)
        ) {
            bag.addLast(candidate)
            candidate = bag.removeFirst()
            attempts++
        }
        // Fallback: at minimum avoid repeating the exact same pair twice in a row
        if (candidate.bassNote.midiNumber == lastBassMidi &&
            candidate.trebleNote.midiNumber == lastTrebleMidi &&
            bag.isNotEmpty()
        ) {
            bag.addLast(candidate)
            candidate = bag.removeFirst()
        }
        lastBassMidi = candidate.bassNote.midiNumber
        lastTrebleMidi = candidate.trebleNote.midiNumber
        return candidate
    }

    private fun refillBag() {
        val pool = pairsForLevel(level).toMutableList()
        pool.shuffle(random)
        if (lastBassMidi != null && lastTrebleMidi != null && pool.size > 1) {
            val freshIndex = pool.indexOfFirst {
                it.bassNote.midiNumber != lastBassMidi && it.trebleNote.midiNumber != lastTrebleMidi
            }
            if (freshIndex > 0) {
                val tmp = pool[0]
                pool[0] = pool[freshIndex]
                pool[freshIndex] = tmp
            }
        }
        bag.addAll(pool)
    }

    companion object {
        /**
         * Allowed harmonious intervals expressed as `(semitones, diatonicSteps)`:
         * - 3rds (3/4, step 2), perfect 4th (5, step 3), perfect 5th (7, step 4), 6ths (8/9, step 5)
         * - Compound equivalents for Level 3: 10ths (15/16, step 9), 11th (17, step 10), 13ths (20/21, step 12)
         * Matching both semitones and diatonic steps simultaneously guarantees consonance to the ear
         * AND standard musical spelling on the grand staff (no diminished 6ths / augmented 5ths).
         */
        private val HARMONIOUS_INTERVALS: Set<Pair<Int, Int>> = setOf(
            3 to 2,   // minor 3rd
            4 to 2,   // major 3rd
            5 to 3,   // perfect 4th
            7 to 4,   // perfect 5th
            8 to 5,   // minor 6th
            9 to 5,   // major 6th
            15 to 9,  // minor 10th
            16 to 9,  // major 10th
            17 to 10, // perfect 11th
            20 to 12, // minor 13th
            21 to 12  // major 13th
        )

        private val DIATONIC_INDEX_BY_FRENCH_BASE: Map<String, Int> = mapOf(
            "Do" to 0,
            "Ré" to 1,
            "Mi" to 2,
            "Fa" to 3,
            "Sol" to 4,
            "La" to 5,
            "Si" to 6
        )

        fun diatonicPosition(note: StaffNote): Int =
            note.octave * 7 + (DIATONIC_INDEX_BY_FRENCH_BASE[note.baseFrenchName] ?: 0)

        fun isHarmoniousPair(bass: StaffNote, treble: StaffNote): Boolean {
            if ((bass.accidental == com.pianonotes.model.Accidental.SHARP &&
                    treble.accidental == com.pianonotes.model.Accidental.FLAT) ||
                (bass.accidental == com.pianonotes.model.Accidental.FLAT &&
                    treble.accidental == com.pianonotes.model.Accidental.SHARP)
            ) {
                return false
            }
            val semitones = treble.midiNumber - bass.midiNumber
            val diatonicSteps = diatonicPosition(treble) - diatonicPosition(bass)
            return (semitones to diatonicSteps) in HARMONIOUS_INTERVALS
        }

        fun pairsForLevel(level: DifficultyLevel): List<TwoHandPair> {
            val notes = NoteCatalog.notesForLevel(level)
            val bassNotes = notes.filter { it.clef == com.pianonotes.model.Clef.BASS && it.midiNumber < 60 }
            val trebleNotes = notes.filter { it.clef == com.pianonotes.model.Clef.TREBLE && it.midiNumber >= 60 }
            val pairs = mutableListOf<TwoHandPair>()
            for (bass in bassNotes) {
                for (treble in trebleNotes) {
                    if (isHarmoniousPair(bass, treble)) {
                        pairs.add(TwoHandPair(bassNote = bass, trebleNote = treble))
                    }
                }
            }
            return pairs
        }
    }
}

