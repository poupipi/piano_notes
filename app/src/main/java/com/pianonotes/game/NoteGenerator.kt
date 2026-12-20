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
    private var level: DifficultyLevel = DifficultyLevel.LEVEL_1_TREBLE_NATURAL
    private val bag = ArrayDeque<StaffNote>()
    private var lastMidi: Int? = null

    fun reset(difficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_TREBLE_NATURAL) {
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
