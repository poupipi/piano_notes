package com.pianonotes.game

import com.pianonotes.model.TargetNote
import kotlin.random.Random

/**
 * Generates notes across Do4..Do5 using a shuffled bag so every note appears regularly
 * and the exact same note never repeats twice in a row.
 */
class NoteGenerator(
    private val random: Random = Random.Default
) {
    private val bag = ArrayDeque<TargetNote>()
    private var lastNote: TargetNote? = null

    fun reset() {
        bag.clear()
        lastNote = null
    }

    fun nextNote(): TargetNote {
        if (bag.isEmpty()) {
            refillBag()
        }
        var candidate = bag.removeFirst()
        if (candidate == lastNote && bag.isNotEmpty()) {
            bag.addLast(candidate)
            candidate = bag.removeFirst()
        }
        lastNote = candidate
        return candidate
    }

    private fun refillBag() {
        val shuffled = TargetNote.entries.toMutableList()
        shuffled.shuffle(random)
        if (lastNote != null && shuffled.first() == lastNote && shuffled.size > 1) {
            val swapIndex = random.nextInt(1, shuffled.size)
            val tmp = shuffled[0]
            shuffled[0] = shuffled[swapIndex]
            shuffled[swapIndex] = tmp
        }
        bag.addAll(shuffled)
    }
}
