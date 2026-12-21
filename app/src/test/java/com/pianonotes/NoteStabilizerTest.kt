package com.pianonotes

import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.audio.PitchFrame
import com.pianonotes.model.NoteCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.pow

class NoteStabilizerTest {

    private val do3 = NoteCatalog.bassNaturalNotes.first { it.midiNumber == 48 }
    private val fa3 = NoteCatalog.bassNaturalNotes.first { it.midiNumber == 53 }
    private val do4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 60 }
    private val re4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 62 }
    private val mi4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 64 }
    private val fa4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 65 }
    private val sol4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 67 }
    private val la4 = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 69 }

    @Test
    fun acceptsCleanTargetNoteQuicklyInFourFrames() {
        val stabilizer = NoteStabilizer(targetStableFrames = 4)
        val frame = PitchFrame(frequencyHz = mi4.frequencyHz, confidence = 0.96f, rms = 0.12f)

        assertNull(stabilizer.processFrame(frame, nowMs = 100L, rmsThreshold = 0.042f, targetMidi = mi4.midiNumber))
        assertNull(stabilizer.processFrame(frame, nowMs = 112L, rmsThreshold = 0.042f, targetMidi = mi4.midiNumber))
        assertNull(stabilizer.processFrame(frame, nowMs = 124L, rmsThreshold = 0.042f, targetMidi = mi4.midiNumber))
        val detected = stabilizer.processFrame(frame, nowMs = 136L, rmsThreshold = 0.042f, targetMidi = mi4.midiNumber)

        assertNotNull(detected)
        assertEquals(mi4.midiNumber, detected!!.midiNumber)

        // Holding the same key should NOT emit duplicate events
        assertNull(stabilizer.processFrame(frame, nowMs = 148L, rmsThreshold = 0.042f, targetMidi = mi4.midiNumber))
    }

    @Test
    fun rejectsDriftingHumanVoiceOrHummingAsWrongNote() {
        val stabilizer = NoteStabilizer()
        // Simulate human voice around Re4 drifting by 25 cents across 8 frames
        val centsDrift = floatArrayOf(-12f, -6f, 0f, 8f, 15f, 20f, 10f, -5f)
        for (i in centsDrift.indices) {
            val shiftedFreq = (re4.frequencyHz * 2.0.pow(centsDrift[i] / 1200.0)).toFloat()
            val frame = PitchFrame(frequencyHz = shiftedFreq, confidence = 0.94f, rms = 0.09f)
            val result = stabilizer.processFrame(
                frame = frame,
                nowMs = 100L + i * 12L,
                rmsThreshold = 0.042f,
                targetMidi = sol4.midiNumber,
                validMidiRange = 50..70
            )
            assertNull("Drifting vocal pitch must not trigger a wrong-note reset", result)
        }
    }

    @Test
    fun rejectsOutOfRangeAmbientNoiseAndLowConfidenceWrongNotes() {
        val stabilizer = NoteStabilizer()

        // 1. Deep adult voice around Do3 (MIDI 48) while playing Level 1 (F3..G4 -> validRange 50..70)
        val lowVoice = PitchFrame(frequencyHz = do3.frequencyHz, confidence = 0.95f, rms = 0.10f)
        for (i in 0 until 10) {
            assertNull(
                stabilizer.processFrame(
                    frame = lowVoice,
                    nowMs = i * 12L,
                    rmsThreshold = 0.042f,
                    targetMidi = sol4.midiNumber,
                    validMidiRange = 50..70
                )
            )
        }

        // 2. Moderate ambient noise (RMS 0.052 < 0.042 * 1.45, or confidence 0.89 < 0.92)
        val noisyWrong = PitchFrame(frequencyHz = re4.frequencyHz, confidence = 0.89f, rms = 0.055f)
        for (i in 0 until 10) {
            assertNull(
                stabilizer.processFrame(
                    frame = noisyWrong,
                    nowMs = 200L + i * 12L,
                    rmsThreshold = 0.042f,
                    targetMidi = sol4.midiNumber,
                    validMidiRange = 50..70
                )
            )
        }

        // 3. Genuine loud, rock-steady wrong piano key IS detected after 6 frames
        val realWrongPiano = PitchFrame(frequencyHz = re4.frequencyHz, confidence = 0.97f, rms = 0.14f)
        var wrongHit = null as com.pianonotes.model.DetectedNote?
        for (i in 0 until 6) {
            wrongHit = stabilizer.processFrame(
                frame = realWrongPiano,
                nowMs = 400L + i * 12L,
                rmsThreshold = 0.042f,
                targetMidi = sol4.midiNumber,
                validMidiRange = 50..70
            )
        }
        assertNotNull("Real steady wrong piano note should still be reported", wrongHit)
        assertEquals(re4.midiNumber, wrongHit!!.midiNumber)
    }

    @Test
    fun adaptiveNoiseFloorBlocksRoomChatterWhileAllowingRealPianoStrike() {
        val stabilizer = NoteStabilizer()

        // Feed 40 frames of noisy room background (RMS = 0.045, non-tonal)
        val roomNoise = PitchFrame(frequencyHz = null, confidence = 0f, rms = 0.045f)
        for (i in 0 until 40) {
            stabilizer.processFrame(
                frame = roomNoise,
                nowMs = i * 12L,
                rmsThreshold = 0.042f,
                targetMidi = sol4.midiNumber
            )
        }

        // Brief tonal background spike barely above noise floor (RMS 0.075) must be ignored as wrong note
        val bgSpike = PitchFrame(frequencyHz = re4.frequencyHz, confidence = 0.95f, rms = 0.075f)
        for (i in 0 until 8) {
            assertNull(
                stabilizer.processFrame(
                    frame = bgSpike,
                    nowMs = 600L + i * 12L,
                    rmsThreshold = 0.042f,
                    targetMidi = sol4.midiNumber
                )
            )
        }

        // Strong real piano strike on target Sol4 (RMS 0.18) succeeds cleanly!
        val pianoSol4 = PitchFrame(frequencyHz = sol4.frequencyHz, confidence = 0.97f, rms = 0.18f)
        var hit = null as com.pianonotes.model.DetectedNote?
        for (i in 0 until 5) {
            hit = stabilizer.processFrame(
                frame = pianoSol4,
                nowMs = 800L + i * 12L,
                rmsThreshold = 0.042f,
                targetMidi = sol4.midiNumber
            )
        }
        assertNotNull(hit)
        assertEquals(sol4.midiNumber, hit!!.midiNumber)
    }

    @Test
    fun rejectsDriftingHumanVoiceOnTargetNoteAndRespectsPianoTimbreGate() {
        val stabilizer = NoteStabilizer()

        // 1. Drifting voice right on target Sol4 (+/- 16 cents drift across 8 frames) must NOT validate
        val centsDrift = floatArrayOf(-14f, -8f, -1f, 6f, 13f, 18f, 9f, -4f)
        for (i in centsDrift.indices) {
            val shiftedFreq = (sol4.frequencyHz * 2.0.pow(centsDrift[i] / 1200.0)).toFloat()
            val frame = PitchFrame(frequencyHz = shiftedFreq, confidence = 0.95f, rms = 0.14f)
            assertNull(
                "Drifting human voice on target pitch must never validate target Sol4",
                stabilizer.processFrame(
                    frame = frame,
                    nowMs = 100L + i * 12L,
                    rmsThreshold = 0.042f,
                    targetMidi = sol4.midiNumber
                )
            )
        }

        // 2. When timbre validator marks audio as non-piano (speech), NoteStabilizer blocks it
        //    and lets the adaptive noise floor absorb the background voice level.
        val floorBefore = stabilizer.currentNoiseFloorRms
        val steadyVoiceOnTarget = PitchFrame(frequencyHz = sol4.frequencyHz, confidence = 0.96f, rms = 0.12f)
        for (i in 0 until 10) {
            assertNull(
                "Non-piano timbre must be blocked even on exact target pitch",
                stabilizer.processFrame(
                    frame = steadyVoiceOnTarget,
                    nowMs = 400L + i * 12L,
                    rmsThreshold = 0.042f,
                    targetMidi = sol4.midiNumber,
                    isPianoTimbre = false
                )
            )
        }
        assert(stabilizer.currentNoiseFloorRms > floorBefore) {
            "Expected background speech frames to raise adaptive noise floor"
        }
    }

    @Test
    fun suppressesDecayingSustainOfPreviousNoteAfterTargetAdvances() {
        val stabilizer = NoteStabilizer(targetStableFrames = 3, refractoryMs = 300L)
        val do4Frame = PitchFrame(frequencyHz = do4.frequencyHz, confidence = 0.96f, rms = 0.20f)

        stabilizer.processFrame(do4Frame, nowMs = 0L, rmsThreshold = 0.042f, targetMidi = do4.midiNumber)
        stabilizer.processFrame(do4Frame, nowMs = 12L, rmsThreshold = 0.042f, targetMidi = do4.midiNumber)
        val hit = stabilizer.processFrame(do4Frame, nowMs = 24L, rmsThreshold = 0.042f, targetMidi = do4.midiNumber)
        assertEquals(do4.midiNumber, hit?.midiNumber)

        stabilizer.onTargetAdvanced(do4.midiNumber, nowMs = 24L)

        // Decaying Do4 must NOT trigger a false wrong note when target is now Sol4
        val decayingDo4 = PitchFrame(frequencyHz = do4.frequencyHz, confidence = 0.96f, rms = 0.11f)
        for (t in 350L..440L step 12L) {
            assertNull(
                stabilizer.processFrame(
                    frame = decayingDo4,
                    nowMs = t,
                    rmsThreshold = 0.042f,
                    targetMidi = sol4.midiNumber
                )
            )
        }

        // Playing Sol4 now is recognized cleanly
        val sol4Frame = PitchFrame(frequencyHz = sol4.frequencyHz, confidence = 0.96f, rms = 0.18f)
        assertNull(stabilizer.processFrame(sol4Frame, nowMs = 460L, rmsThreshold = 0.042f, targetMidi = sol4.midiNumber))
        assertNull(stabilizer.processFrame(sol4Frame, nowMs = 472L, rmsThreshold = 0.042f, targetMidi = sol4.midiNumber))
        val secondHit = stabilizer.processFrame(sol4Frame, nowMs = 484L, rmsThreshold = 0.042f, targetMidi = sol4.midiNumber)
        assertEquals(sol4.midiNumber, secondHit?.midiNumber)
    }

    @Test
    fun heldPreviousKeyWithBeatingMicroDipsAndOctaveOvertoneNeverTriggersWrongNote() {
        val stabilizer = NoteStabilizer(targetStableFrames = 3, refractoryMs = 300L, releaseSilentFrames = 16)
        val fa3Hit = PitchFrame(frequencyHz = fa3.frequencyHz, confidence = 0.97f, rms = 0.22f)

        // Child hits Fa3 cleanly
        stabilizer.processFrame(fa3Hit, nowMs = 0L, rmsThreshold = 0.042f, targetMidi = fa3.midiNumber)
        stabilizer.processFrame(fa3Hit, nowMs = 12L, rmsThreshold = 0.042f, targetMidi = fa3.midiNumber)
        val hit = stabilizer.processFrame(fa3Hit, nowMs = 24L, rmsThreshold = 0.042f, targetMidi = fa3.midiNumber)
        assertEquals(fa3.midiNumber, hit?.midiNumber)

        // Target advances to Sol4, child STILL holds finger on Fa3 for ~2 seconds with string beating + micro-dips
        stabilizer.onTargetAdvanced(fa3.midiNumber, nowMs = 24L)
        var t = 350L
        val beatingPattern = floatArrayOf(0.14f, 0.09f, 0.03f, 0.03f, 0.13f, 0.16f, 0.08f, 0.12f)
        repeat(15) {
            for (rms in beatingPattern) {
                val frame = PitchFrame(frequencyHz = fa3.frequencyHz, confidence = 0.97f, rms = rms)
                assertNull(
                    "Held previous key Fa3 with beating/dips must NEVER trigger a wrong note",
                    stabilizer.processFrame(frame, nowMs = t, rmsThreshold = 0.042f, targetMidi = sol4.midiNumber)
                )
                t += 12L
            }
        }

        // Decaying Fa3 shifts to its 2nd harmonic (Fa4 = fa3 + 12) while still held
        val fa4Overtone = PitchFrame(frequencyHz = fa4.frequencyHz, confidence = 0.96f, rms = 0.10f)
        repeat(12) {
            assertNull(
                "2nd harmonic overtone of held previous key must NOT trigger wrong note",
                stabilizer.processFrame(fa4Overtone, nowMs = t, rmsThreshold = 0.042f, targetMidi = sol4.midiNumber)
            )
            t += 12L
        }

        // Child now lifts finger and plays the real target Sol4 -> accepted immediately!
        val sol4Frame = PitchFrame(frequencyHz = sol4.frequencyHz, confidence = 0.97f, rms = 0.18f)
        var nextHit = null as com.pianonotes.model.DetectedNote?
        repeat(3) {
            nextHit = stabilizer.processFrame(sol4Frame, nowMs = t, rmsThreshold = 0.042f, targetMidi = sol4.midiNumber)
            t += 12L
        }
        assertNotNull("Next target Sol4 must still be accepted immediately", nextHit)
        assertEquals(sol4.midiNumber, nextHit!!.midiNumber)
    }

    @Test
    fun detectsFreshRestrikeOfSameKeyAfterDecay() {
        val stabilizer = NoteStabilizer(targetStableFrames = 2, refractoryMs = 200L)
        val la4Strong = PitchFrame(frequencyHz = la4.frequencyHz, confidence = 0.96f, rms = 0.24f)

        stabilizer.processFrame(la4Strong, nowMs = 0L, rmsThreshold = 0.042f, targetMidi = la4.midiNumber)
        val first = stabilizer.processFrame(la4Strong, nowMs = 15L, rmsThreshold = 0.042f, targetMidi = la4.midiNumber)
        assertEquals(la4.midiNumber, first?.midiNumber)

        val la4Decayed = PitchFrame(frequencyHz = la4.frequencyHz, confidence = 0.93f, rms = 0.08f)
        assertNull(stabilizer.processFrame(la4Decayed, nowMs = 300L, rmsThreshold = 0.042f, targetMidi = la4.midiNumber))

        val la4Restrike = PitchFrame(frequencyHz = la4.frequencyHz, confidence = 0.96f, rms = 0.24f)
        assertNull(stabilizer.processFrame(la4Restrike, nowMs = 320L, rmsThreshold = 0.042f, targetMidi = la4.midiNumber))
        val second = stabilizer.processFrame(la4Restrike, nowMs = 335L, rmsThreshold = 0.042f, targetMidi = la4.midiNumber)
        assertEquals(la4.midiNumber, second?.midiNumber)
    }
}
