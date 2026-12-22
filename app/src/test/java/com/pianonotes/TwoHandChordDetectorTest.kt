package com.pianonotes

import com.pianonotes.audio.Fft4096
import com.pianonotes.audio.TwoHandChordDetector
import com.pianonotes.audio.TwoHandDetectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class TwoHandChordDetectorTest {

    private val sampleRate = 44100
    private val windowSize = 4096

    @Test
    fun fft4096ResolvesTwoSimultaneousNotesAndHarmonics() {
        val fft = Fft4096()
        val magnitudes = FloatArray(fft.halfSize)
        val buffer = synthesizeChord(
            notes = listOf(53 to 0.25f, 64 to 0.25f) // Fa3 (174.6 Hz) + Mi4 (329.6 Hz)
        )
        fft.computeMagnitudeSpectrum(buffer, magnitudes)

        val fa3Mag = fft.peakMagnitudeNear(midiToFreq(53), magnitudes, sampleRate)
        val mi4Mag = fft.peakMagnitudeNear(midiToFreq(64), magnitudes, sampleRate)
        val noiseMag = fft.peakMagnitudeNear(midiToFreq(58), magnitudes, sampleRate) // Sib3 (absent)

        assertTrue("Expected strong Fa3 peak, got $fa3Mag", fa3Mag > 0.08f)
        assertTrue("Expected strong Mi4 peak, got $mi4Mag", mi4Mag > 0.08f)
        assertTrue("Expected absent Sib3 to be tiny ($noiseMag vs $fa3Mag)", noiseMag < fa3Mag * 0.10f)
    }

    @Test
    fun confirmsSimultaneousTwoHandChordsIncludingPerfectFifth() {
        val pairs = listOf(
            53 to 64, // Fa3 + Mi4 (major 7th)
            55 to 60, // Sol3 + Do4 (perfect 4th)
            53 to 60  // Fa3 + Do4 (perfect 5th — 3*f_left == 2*f_right)
        )
        for ((leftMidi, rightMidi) in pairs) {
            val detector = TwoHandChordDetector(sampleRate = sampleRate)
            var nowMs = 1000L
            detector.onTargetPairChanged(
                leftMidi = leftMidi,
                rightMidi = rightMidi,
                previousLeftMidi = null,
                previousRightMidi = null,
                nowMs = nowMs
            )

            // Feed silence during refractory period
            val silence = FloatArray(windowSize)
            repeat(15) {
                nowMs += 15L
                val state = detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
                assertFalse(state.bothConfirmed)
            }

            // Now play both notes simultaneously with realistic acoustic piano harmonics
            val chord = synthesizeChord(listOf(leftMidi to 0.24f, rightMidi to 0.24f))
            var confirmed = false
            repeat(6) {
                nowMs += 15L
                val state = detector.processBuffer(chord, nowMs, rmsThreshold = 0.020f)
                if (state.bothConfirmed) {
                    confirmed = true
                    assertTrue(state.leftMatched)
                    assertTrue(state.rightMatched)
                }
            }
            assertTrue("Expected pair ($leftMidi, $rightMidi) to confirm", confirmed)
        }
    }

    @Test
    fun confirmsEveryGeneratedLevel1TwoHandPair() {
        val pairs = com.pianonotes.game.TwoHandNoteGenerator.pairsForLevel(
            com.pianonotes.model.DifficultyLevel.LEVEL_1_F3_G4_NATURAL
        )
        val silence = FloatArray(windowSize)
        for (pair in pairs) {
            val detector = TwoHandChordDetector(sampleRate = sampleRate)
            var nowMs = 1000L
            detector.onTargetPairChanged(
                leftMidi = pair.bassNote.midiNumber,
                rightMidi = pair.trebleNote.midiNumber,
                previousLeftMidi = null,
                previousRightMidi = null,
                nowMs = nowMs
            )
            repeat(15) {
                nowMs += 15L
                detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
            }
            val chord = synthesizeChord(
                listOf(pair.bassNote.midiNumber to 0.24f, pair.trebleNote.midiNumber to 0.24f)
            )
            var confirmed = false
            repeat(6) {
                nowMs += 15L
                if (detector.processBuffer(chord, nowMs, rmsThreshold = 0.020f).bothConfirmed) {
                    confirmed = true
                }
            }
            assertTrue(
                "Expected Level 1 pair ${pair.bassNote.id} (${pair.bassNote.midiNumber}) + " +
                    "${pair.trebleNote.id} (${pair.trebleNote.midiNumber}) to confirm",
                confirmed
            )
        }
    }

    @Test
    fun confirmsExactOctaveInSheetMusicWhileRejectingBassAlone() {
        val detector = TwoHandChordDetector(sampleRate = sampleRate)
        var nowMs = 1000L
        val silence = FloatArray(windowSize)

        // Target: Do3 (48) + Do4 (60) — common in child sheet music scores (e.g. Au clair de la lune)
        detector.onTargetPairChanged(
            leftMidi = 48,
            rightMidi = 60,
            previousLeftMidi = null,
            previousRightMidi = null,
            nowMs = nowMs
        )
        repeat(15) {
            nowMs += 15L
            detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
        }

        // Playing ONLY Do3 alone must NOT confirm Do3 + Do4
        val do3Only = synthesizeChord(listOf(48 to 0.26f))
        repeat(15) {
            nowMs += 15L
            val state = detector.processBuffer(do3Only, nowMs, rmsThreshold = 0.020f)
            assertFalse("Do3 alone must not confirm exact octave Do3+Do4", state.bothConfirmed)
        }

        // Playing BOTH Do3 + Do4 simultaneously MUST confirm cleanly
        detector.onTargetPairChanged(
            leftMidi = 48,
            rightMidi = 60,
            previousLeftMidi = null,
            previousRightMidi = null,
            nowMs = nowMs
        )
        repeat(15) {
            nowMs += 15L
            detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
        }
        val octaveChord = synthesizeChord(listOf(48 to 0.24f, 60 to 0.24f))
        var confirmed = false
        repeat(6) {
            nowMs += 15L
            if (detector.processBuffer(octaveChord, nowMs, rmsThreshold = 0.020f).bothConfirmed) {
                confirmed = true
            }
        }
        assertTrue("Simultaneous exact octave Do3 + Do4 should confirm for sheet music", confirmed)
    }

    @Test
    fun singleHandAloneNeverConfirmsTwoHandPairEvenOnPerfectFifth() {
        val detector = TwoHandChordDetector(sampleRate = sampleRate)
        var nowMs = 1000L
        // Target: Fa3 (53) + Do4 (60) — Fa3's 3rd harmonic matches Do4's 2nd harmonic!
        detector.onTargetPairChanged(
            leftMidi = 53,
            rightMidi = 60,
            previousLeftMidi = null,
            previousRightMidi = null,
            nowMs = nowMs
        )

        val silence = FloatArray(windowSize)
        repeat(15) {
            nowMs += 15L
            detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
        }

        // Play ONLY Fa3 (left hand) for 20 frames
        val fa3Only = synthesizeChord(listOf(53 to 0.28f))
        var lastState = TwoHandDetectionState()
        repeat(20) {
            nowMs += 15L
            lastState = detector.processBuffer(fa3Only, nowMs, rmsThreshold = 0.020f)
            assertFalse("Fa3 alone must NEVER confirm Fa3+Do4!", lastState.bothConfirmed)
            assertFalse("Fa3's harmonics must NEVER falsely match Do4!", lastState.rightMatched)
            assertNull("Playing a valid half-chord must not trigger a wrong note", lastState.wrongDetectedNote)
        }
        assertTrue("Left hand Fa3 should show as matched", lastState.leftMatched)

        // Reset and test playing ONLY Do4 (right hand)
        detector.onTargetPairChanged(
            leftMidi = 53,
            rightMidi = 60,
            previousLeftMidi = null,
            previousRightMidi = null,
            nowMs = nowMs
        )
        repeat(15) {
            nowMs += 15L
            detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
        }
        val do4Only = synthesizeChord(listOf(60 to 0.28f))
        repeat(20) {
            nowMs += 15L
            lastState = detector.processBuffer(do4Only, nowMs, rmsThreshold = 0.020f)
            assertFalse("Do4 alone must NEVER confirm Fa3+Do4!", lastState.bothConfirmed)
            assertFalse("Do4 alone must NEVER match Fa3!", lastState.leftMatched)
            assertNull("Playing a valid half-chord must not trigger a wrong note", lastState.wrongDetectedNote)
        }
        assertTrue("Right hand Do4 should show as matched", lastState.rightMatched)
    }

    @Test
    fun supportsNaturalChildFingerAsynchronyBetweenHands() {
        val detector = TwoHandChordDetector(sampleRate = sampleRate)
        var nowMs = 1000L
        // Target: Fa3 (53) + Mi4 (64)
        detector.onTargetPairChanged(
            leftMidi = 53,
            rightMidi = 64,
            previousLeftMidi = null,
            previousRightMidi = null,
            nowMs = nowMs
        )

        val silence = FloatArray(windowSize)
        repeat(15) {
            nowMs += 15L
            detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
        }

        // Child presses Left hand Fa3 first (~180 ms before Right hand)
        val fa3Only = synthesizeChord(listOf(53 to 0.24f))
        var leftLitUp = false
        repeat(12) {
            nowMs += 15L
            val state = detector.processBuffer(fa3Only, nowMs, rmsThreshold = 0.020f)
            assertFalse(state.bothConfirmed)
            if (state.leftMatched && !state.rightMatched) {
                leftLitUp = true
            }
        }
        assertTrue("Left hand should light up green while waiting for right hand", leftLitUp)

        // Child now adds Right hand Mi4 (even if Fa3 has partially decayed)
        val fa3DecayingPlusMi4 = synthesizeChord(listOf(53 to 0.06f, 64 to 0.25f))
        var confirmed = false
        repeat(6) {
            nowMs += 15L
            val state = detector.processBuffer(fa3DecayingPlusMi4, nowMs, rmsThreshold = 0.020f)
            if (state.bothConfirmed) {
                confirmed = true
            }
        }
        assertTrue("Chord should confirm once second hand lands within grace window", confirmed)
    }

    @Test
    fun decayingPreviousPairDoesNotPrematurelyValidateNextPair() {
        val detector = TwoHandChordDetector(sampleRate = sampleRate)
        var nowMs = 1000L
        // Previous pair was (Fa3=53, Mi4=64); new pair is (Sol3=55, Re4=62)
        detector.onTargetPairChanged(
            leftMidi = 55,
            rightMidi = 62,
            previousLeftMidi = 53,
            previousRightMidi = 64,
            nowMs = nowMs
        )

        // Feed lingering previous pair during and after refractory period
        val lingeringPrev = synthesizeChord(listOf(53 to 0.22f, 64 to 0.22f))
        repeat(25) {
            nowMs += 15L
            val state = detector.processBuffer(lingeringPrev, nowMs, rmsThreshold = 0.020f)
            assertFalse("Lingering previous pair must not confirm new target", state.bothConfirmed)
            assertNull("Lingering previous pair must not trigger unfair wrong note", state.wrongDetectedNote)
        }

        // Now child plays the new pair while previous pair is still faintly sustaining (legato!)
        val legatoNewPair = synthesizeChord(
            listOf(53 to 0.09f, 64 to 0.09f, 55 to 0.25f, 62 to 0.25f)
        )
        var confirmed = false
        repeat(8) {
            nowMs += 15L
            val state = detector.processBuffer(legatoNewPair, nowMs, rmsThreshold = 0.020f)
            if (state.bothConfirmed) {
                confirmed = true
            }
        }
        assertTrue("New two-hand pair should confirm cleanly even over fading previous pair", confirmed)
    }

    @Test
    fun detectsLoudSteadyWrongKeyAndIgnoresBroadbandNoise() {
        val detector = TwoHandChordDetector(sampleRate = sampleRate)
        var nowMs = 1000L
        // Target: Fa3 (53) + Mi4 (64)
        detector.onTargetPairChanged(
            leftMidi = 53,
            rightMidi = 64,
            previousLeftMidi = null,
            previousRightMidi = null,
            nowMs = nowMs
        )

        val silence = FloatArray(windowSize)
        repeat(15) {
            nowMs += 15L
            detector.processBuffer(silence, nowMs, rmsThreshold = 0.020f)
        }

        // Feed broadband white noise — must never confirm or trigger wrong note
        val rng = Random(42)
        val noise = FloatArray(windowSize) { (rng.nextFloat() * 2f - 1f) * 0.06f }
        repeat(15) {
            nowMs += 15L
            val state = detector.processBuffer(noise, nowMs, rmsThreshold = 0.020f)
            assertFalse(state.bothConfirmed)
            assertNull("Broadband noise must not trigger a wrong note", state.wrongDetectedNote)
        }

        // Feed a loud, steady wrong note: La4 (MIDI 69)
        val wrongKey = synthesizeChord(listOf(69 to 0.28f))
        var detectedWrongMidi: Int? = null
        repeat(15) {
            nowMs += 15L
            val state = detector.processBuffer(wrongKey, nowMs, rmsThreshold = 0.020f)
            assertFalse(state.bothConfirmed)
            if (state.wrongDetectedNote != null) {
                detectedWrongMidi = state.wrongDetectedNote.midiNumber
            }
        }
        assertNotNull("Loud steady wrong key La4 should be reported", detectedWrongMidi)
        assertEquals(69, detectedWrongMidi)
    }

    private fun synthesizeChord(notes: List<Pair<Int, Float>>): FloatArray {
        val out = FloatArray(windowSize)
        for ((midi, amp) in notes) {
            val f0 = midiToFreq(midi).toDouble()
            // Acoustic piano harmonic profile (bass notes have stronger 2nd/3rd harmonics)
            val weights = if (f0 < 210.0) {
                doubleArrayOf(0.55, 1.00, 0.72, 0.38)
            } else {
                doubleArrayOf(1.00, 0.52, 0.28, 0.14)
            }
            for (i in 0 until windowSize) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                for (h in weights.indices) {
                    sample += weights[h] * sin(2.0 * PI * f0 * (h + 1) * t)
                }
                out[i] += (sample * amp).toFloat()
            }
        }
        return out
    }

    private fun midiToFreq(midi: Int): Float =
        (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
}
