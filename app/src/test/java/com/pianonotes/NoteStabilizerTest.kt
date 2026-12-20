package com.pianonotes

import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.audio.PitchFrame
import com.pianonotes.model.NoteCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NoteStabilizerTest {

    private val do4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 60 }
    private val mi4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 64 }
    private val sol4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 67 }
    private val la4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 69 }

    @Test
    fun requiresThreeStableFramesBeforeEmittingNote() {
        val stabilizer = NoteStabilizer(requiredStableFrames = 3)
        val frame = PitchFrame(frequencyHz = mi4.frequencyHz, confidence = 0.95f, rms = 0.12f)

        assertNull(stabilizer.processFrame(frame, nowMs = 100L, rmsThreshold = 0.02f))
        assertNull(stabilizer.processFrame(frame, nowMs = 112L, rmsThreshold = 0.02f))
        val detected = stabilizer.processFrame(frame, nowMs = 124L, rmsThreshold = 0.02f)

        assertNotNull(detected)
        assertEquals(mi4.midiNumber, detected!!.midiNumber)

        // Holding the same key should NOT emit duplicate events
        assertNull(stabilizer.processFrame(frame, nowMs = 136L, rmsThreshold = 0.02f))
        assertNull(stabilizer.processFrame(frame, nowMs = 148L, rmsThreshold = 0.02f))
    }

    @Test
    fun suppressesDecayingSustainOfPreviousNoteAfterTargetAdvances() {
        val stabilizer = NoteStabilizer(requiredStableFrames = 3, refractoryMs = 300L)
        val do4Frame = PitchFrame(frequencyHz = do4.frequencyHz, confidence = 0.96f, rms = 0.20f)

        stabilizer.processFrame(do4Frame, nowMs = 0L, rmsThreshold = 0.02f)
        stabilizer.processFrame(do4Frame, nowMs = 12L, rmsThreshold = 0.02f)
        val hit = stabilizer.processFrame(do4Frame, nowMs = 24L, rmsThreshold = 0.02f)
        assertEquals(do4.midiNumber, hit?.midiNumber)

        stabilizer.onTargetAdvanced(do4.midiNumber, nowMs = 24L)

        // Even after refractory window ends, decaying Do4 must NOT trigger a false wrong note
        val decayingDo4 = PitchFrame(frequencyHz = do4.frequencyHz, confidence = 0.94f, rms = 0.10f)
        for (t in 350L..420L step 12L) {
            assertNull(stabilizer.processFrame(decayingDo4, nowMs = t, rmsThreshold = 0.02f))
        }

        // Playing Sol4 now is recognized immediately after 3 stable frames
        val sol4Frame = PitchFrame(frequencyHz = sol4.frequencyHz, confidence = 0.95f, rms = 0.18f)
        assertNull(stabilizer.processFrame(sol4Frame, nowMs = 440L, rmsThreshold = 0.02f))
        assertNull(stabilizer.processFrame(sol4Frame, nowMs = 452L, rmsThreshold = 0.02f))
        val secondHit = stabilizer.processFrame(sol4Frame, nowMs = 464L, rmsThreshold = 0.02f)
        assertEquals(sol4.midiNumber, secondHit?.midiNumber)
    }

    @Test
    fun detectsFreshRestrikeOfSameKeyAfterDecay() {
        val stabilizer = NoteStabilizer(requiredStableFrames = 2, refractoryMs = 200L)
        val la4Strong = PitchFrame(frequencyHz = la4.frequencyHz, confidence = 0.96f, rms = 0.22f)

        stabilizer.processFrame(la4Strong, nowMs = 0L, rmsThreshold = 0.02f)
        val first = stabilizer.processFrame(la4Strong, nowMs = 15L, rmsThreshold = 0.02f)
        assertEquals(la4.midiNumber, first?.midiNumber)

        val la4Decayed = PitchFrame(frequencyHz = la4.frequencyHz, confidence = 0.93f, rms = 0.06f)
        assertNull(stabilizer.processFrame(la4Decayed, nowMs = 300L, rmsThreshold = 0.02f))

        val la4Restrike = PitchFrame(frequencyHz = la4.frequencyHz, confidence = 0.96f, rms = 0.20f)
        assertNull(stabilizer.processFrame(la4Restrike, nowMs = 320L, rmsThreshold = 0.02f))
        val second = stabilizer.processFrame(la4Restrike, nowMs = 335L, rmsThreshold = 0.02f)
        assertEquals(la4.midiNumber, second?.midiNumber)
    }
}
