package com.pianonotes

import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.audio.PitchFrame
import com.pianonotes.model.TargetNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NoteStabilizerTest {

    @Test
    fun requiresThreeStableFramesBeforeEmittingNote() {
        val stabilizer = NoteStabilizer(requiredStableFrames = 3)
        val frame = PitchFrame(frequencyHz = TargetNote.MI_4.frequencyHz, confidence = 0.95f, rms = 0.12f)

        assertNull(stabilizer.processFrame(frame, nowMs = 100L, rmsThreshold = 0.02f))
        assertNull(stabilizer.processFrame(frame, nowMs = 112L, rmsThreshold = 0.02f))
        val detected = stabilizer.processFrame(frame, nowMs = 124L, rmsThreshold = 0.02f)

        assertNotNull(detected)
        assertEquals(TargetNote.MI_4, detected!!.matchingTarget)

        // Holding the same key should NOT emit duplicate events
        assertNull(stabilizer.processFrame(frame, nowMs = 136L, rmsThreshold = 0.02f))
        assertNull(stabilizer.processFrame(frame, nowMs = 148L, rmsThreshold = 0.02f))
    }

    @Test
    fun suppressesDecayingSustainOfPreviousNoteAfterTargetAdvances() {
        val stabilizer = NoteStabilizer(requiredStableFrames = 3, refractoryMs = 300L)
        val do4 = PitchFrame(frequencyHz = TargetNote.DO_4.frequencyHz, confidence = 0.96f, rms = 0.20f)

        // Play Do4 cleanly
        stabilizer.processFrame(do4, nowMs = 0L, rmsThreshold = 0.02f)
        stabilizer.processFrame(do4, nowMs = 12L, rmsThreshold = 0.02f)
        val hit = stabilizer.processFrame(do4, nowMs = 24L, rmsThreshold = 0.02f)
        assertEquals(TargetNote.DO_4, hit?.matchingTarget)

        // Target advances to Sol4; Do4 is still ringing while decaying
        stabilizer.onTargetAdvanced(TargetNote.DO_4.midiNumber, nowMs = 24L)

        // Even after refractory window ends, decaying Do4 must NOT trigger a false wrong note
        val decayingDo4 = PitchFrame(frequencyHz = TargetNote.DO_4.frequencyHz, confidence = 0.94f, rms = 0.10f)
        for (t in 350L..420L step 12L) {
            assertNull(stabilizer.processFrame(decayingDo4, nowMs = t, rmsThreshold = 0.02f))
        }

        // Playing Sol4 now is recognized immediately after 3 stable frames
        val sol4 = PitchFrame(frequencyHz = TargetNote.SOL_4.frequencyHz, confidence = 0.95f, rms = 0.18f)
        assertNull(stabilizer.processFrame(sol4, nowMs = 440L, rmsThreshold = 0.02f))
        assertNull(stabilizer.processFrame(sol4, nowMs = 452L, rmsThreshold = 0.02f))
        val secondHit = stabilizer.processFrame(sol4, nowMs = 464L, rmsThreshold = 0.02f)
        assertEquals(TargetNote.SOL_4, secondHit?.matchingTarget)
    }

    @Test
    fun detectsFreshRestrikeOfSameKeyAfterDecay() {
        val stabilizer = NoteStabilizer(requiredStableFrames = 2, refractoryMs = 200L)
        val la4Strong = PitchFrame(frequencyHz = TargetNote.LA_4.frequencyHz, confidence = 0.96f, rms = 0.22f)

        stabilizer.processFrame(la4Strong, nowMs = 0L, rmsThreshold = 0.02f)
        val first = stabilizer.processFrame(la4Strong, nowMs = 15L, rmsThreshold = 0.02f)
        assertEquals(TargetNote.LA_4, first?.matchingTarget)

        // Decays down to 0.06 RMS
        val la4Decayed = PitchFrame(frequencyHz = TargetNote.LA_4.frequencyHz, confidence = 0.93f, rms = 0.06f)
        assertNull(stabilizer.processFrame(la4Decayed, nowMs = 300L, rmsThreshold = 0.02f))

        // Player strikes La4 again sharply (RMS jumps back to 0.20)
        val la4Restrike = PitchFrame(frequencyHz = TargetNote.LA_4.frequencyHz, confidence = 0.96f, rms = 0.20f)
        assertNull(stabilizer.processFrame(la4Restrike, nowMs = 320L, rmsThreshold = 0.02f))
        val second = stabilizer.processFrame(la4Restrike, nowMs = 335L, rmsThreshold = 0.02f)
        assertEquals(TargetNote.LA_4, second?.matchingTarget)
    }
}
