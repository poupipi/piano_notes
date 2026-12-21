package com.pianonotes

import com.pianonotes.audio.PolyphonicTargetDetector
import com.pianonotes.model.DetectedNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class PolyphonicTargetDetectorTest {

    private val sampleRate = 44100
    private val windowSize = 4096

    private fun midiFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    private fun synthesizeChord(
        notesWithAmplitudes: List<Pair<Int, Float>>,
        noiseAmplitude: Float = 0f
    ): FloatArray {
        val rng = Random(99)
        val harmonics = doubleArrayOf(1.0, 0.55, 0.30, 0.18, 0.09)
        return FloatArray(windowSize) { i ->
            val t = i.toDouble() / sampleRate.toDouble()
            var sum = 0.0
            for ((midi, amp) in notesWithAmplitudes) {
                val f = midiFreq(midi)
                var noteVal = 0.0
                for (h in harmonics.indices) {
                    noteVal += harmonics[h] * sin(2.0 * PI * f * (h + 1) * t)
                }
                sum += (noteVal / 2.12) * amp
            }
            if (noiseAmplitude > 0f) {
                sum += (rng.nextFloat() * 2f - 1f) * noiseAmplitude
            }
            sum.toFloat()
        }
    }

    @Test
    fun detectsSemitoneLegatoOverlapMi4HeldWhileFa4Struck() {
        val detector = PolyphonicTargetDetector(refractoryMs = 100L)
        val mi4 = 64
        val fa4 = 65
        detector.onTargetChanged(targetMidi = fa4, previousNoteMidi = mi4, nowMs = 0L)

        // Baseline while only Mi4 is still held
        val onlyMi4 = synthesizeChord(listOf(mi4 to 0.25f))
        assertNull(detector.processBuffer(onlyMi4, nowMs = 20L, rmsThreshold = 0.042f))
        assertNull(detector.processBuffer(onlyMi4, nowMs = 60L, rmsThreshold = 0.042f))
        // After refractory, holding Mi4 alone must NOT trigger Fa4
        for (i in 0 until 6) {
            assertNull(detector.processBuffer(onlyMi4, nowMs = 130L + i * 12L, rmsThreshold = 0.042f))
        }

        // Now child plays Fa4 WHILE STILL HOLDING Mi4 (full semitone legato overlap!)
        val mi4PlusFa4 = synthesizeChord(listOf(mi4 to 0.20f, fa4 to 0.24f))
        var hit: DetectedNote? = null
        for (i in 0 until 4) {
            hit = detector.processBuffer(mi4PlusFa4, nowMs = 250L + i * 12L, rmsThreshold = 0.042f)
            if (hit != null) break
        }
        assertNotNull("Expected Fa4 to be detected even while Mi4 is still held", hit)
        assertEquals(fa4, hit!!.midiNumber)
    }

    @Test
    fun detectsBassClefSemitoneLegatoOverlapDo3HeldWhileDoSharp3Struck() {
        val detector = PolyphonicTargetDetector(refractoryMs = 100L)
        val do3 = 48
        val doSharp3 = 49
        detector.onTargetChanged(targetMidi = doSharp3, previousNoteMidi = do3, nowMs = 0L)

        val onlyDo3 = synthesizeChord(listOf(do3 to 0.25f))
        detector.processBuffer(onlyDo3, nowMs = 20L, rmsThreshold = 0.042f)
        detector.processBuffer(onlyDo3, nowMs = 60L, rmsThreshold = 0.042f)
        for (i in 0 until 5) {
            assertNull(detector.processBuffer(onlyDo3, nowMs = 140L + i * 12L, rmsThreshold = 0.042f))
        }

        val overlap = synthesizeChord(listOf(do3 to 0.20f, doSharp3 to 0.25f))
        var hit: DetectedNote? = null
        for (i in 0 until 4) {
            hit = detector.processBuffer(overlap, nowMs = 260L + i * 12L, rmsThreshold = 0.042f)
            if (hit != null) break
        }
        assertNotNull("Expected Do#3 to be detected even while Do3 is held", hit)
        assertEquals(doSharp3, hit!!.midiNumber)
    }

    @Test
    fun handlesOctaveOverlapDo4HeldToDo5WithoutFalseTriggerThenDetectsDo5Strike() {
        val detector = PolyphonicTargetDetector(refractoryMs = 100L)
        val do4 = 60
        val do5 = 72
        detector.onTargetChanged(targetMidi = do5, previousNoteMidi = do4, nowMs = 0L)

        // Do4 ringing alone has a strong 2nd harmonic at Do5 — baseline must suppress it!
        val onlyDo4 = synthesizeChord(listOf(do4 to 0.26f))
        detector.processBuffer(onlyDo4, nowMs = 20L, rmsThreshold = 0.042f)
        detector.processBuffer(onlyDo4, nowMs = 60L, rmsThreshold = 0.042f)
        for (i in 0 until 8) {
            assertNull(
                "Held Do4 overtone must NOT prematurely trigger Do5",
                detector.processBuffer(onlyDo4, nowMs = 130L + i * 12L, rmsThreshold = 0.042f)
            )
        }

        // Now child strikes Do5 while Do4 is STILL ringing -> must trigger Do5!
        val do4PlusDo5 = synthesizeChord(listOf(do4 to 0.16f, do5 to 0.30f))
        var hit: DetectedNote? = null
        for (i in 0 until 4) {
            hit = detector.processBuffer(do4PlusDo5, nowMs = 300L + i * 12L, rmsThreshold = 0.042f)
            if (hit != null) break
        }
        assertNotNull("Striking Do5 while Do4 is held should be detected", hit)
        assertEquals(do5, hit!!.midiNumber)
    }

    @Test
    fun rejectsWrongAdjacentKeyDuringLegatoOverlapAndRejectsWhiteNoise() {
        val detector = PolyphonicTargetDetector(refractoryMs = 100L)
        val do4 = 60
        val re4 = 62
        val mi4 = 64
        detector.onTargetChanged(targetMidi = mi4, previousNoteMidi = do4, nowMs = 0L)

        val onlyDo4 = synthesizeChord(listOf(do4 to 0.25f))
        detector.processBuffer(onlyDo4, nowMs = 20L, rmsThreshold = 0.042f)
        detector.processBuffer(onlyDo4, nowMs = 60L, rmsThreshold = 0.042f)

        // Child holds Do4 and mistakenly plays Re4 instead of Mi4 -> must NOT trigger Mi4
        val wrongOverlap = synthesizeChord(listOf(do4 to 0.20f, re4 to 0.25f))
        for (i in 0 until 8) {
            assertNull(
                "Wrong overlapping key Re4 must never trigger target Mi4",
                detector.processBuffer(wrongOverlap, nowMs = 140L + i * 12L, rmsThreshold = 0.042f)
            )
        }

        // Loud broadband white noise must NOT trigger Mi4
        val noise = synthesizeChord(emptyList(), noiseAmplitude = 0.25f)
        for (i in 0 until 8) {
            assertNull(
                "Broadband noise must never trigger target Mi4",
                detector.processBuffer(noise, nowMs = 300L + i * 12L, rmsThreshold = 0.042f)
            )
        }
    }

    @Test
    fun strictlyRejectsOctaveUpOctaveDownAndTwelfthHarmonics() {
        val silence = FloatArray(windowSize) { 0f }

        // 1. Target = Fa3 (53), child plays Fa4 (65, octave UP) -> MUST REJECT!
        val det1 = PolyphonicTargetDetector(refractoryMs = 100L)
        det1.onTargetChanged(targetMidi = 53, previousNoteMidi = null, nowMs = 0L)
        det1.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        det1.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        val fa4Played = synthesizeChord(listOf(65 to 0.28f))
        for (i in 0 until 10) {
            assertNull(
                "Playing Fa4 MUST NEVER validate target Fa3",
                det1.processBuffer(fa4Played, nowMs = 150L + i * 12L, rmsThreshold = 0.042f)
            )
        }
        // Playing the real Fa3 MUST succeed!
        val fa3Played = synthesizeChord(listOf(53 to 0.26f))
        var realFa3Hit: DetectedNote? = null
        for (i in 0 until 4) {
            realFa3Hit = det1.processBuffer(fa3Played, nowMs = 350L + i * 12L, rmsThreshold = 0.042f)
            if (realFa3Hit != null) break
        }
        assertNotNull("Real Fa3 should be accepted", realFa3Hit)
        assertEquals(53, realFa3Hit!!.midiNumber)

        // 2. Target = Fa4 (65), child plays Fa3 (53, octave DOWN) -> MUST REJECT!
        val det2 = PolyphonicTargetDetector(refractoryMs = 100L)
        det2.onTargetChanged(targetMidi = 65, previousNoteMidi = 60, nowMs = 0L)
        det2.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        det2.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        for (i in 0 until 10) {
            assertNull(
                "Playing Fa3 MUST NEVER validate target Fa4",
                det2.processBuffer(fa3Played, nowMs = 150L + i * 12L, rmsThreshold = 0.042f)
            )
        }

        // 3. Target = Do4 (60), child plays Do5 (72, octave UP) -> MUST REJECT!
        val det3 = PolyphonicTargetDetector(refractoryMs = 100L)
        det3.onTargetChanged(targetMidi = 60, previousNoteMidi = null, nowMs = 0L)
        det3.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        det3.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        val do5Played = synthesizeChord(listOf(72 to 0.28f))
        for (i in 0 until 10) {
            assertNull(
                "Playing Do5 MUST NEVER validate target Do4",
                det3.processBuffer(do5Played, nowMs = 150L + i * 12L, rmsThreshold = 0.042f)
            )
        }

        // 4. Target = Do3 (48), child plays Sol4 (67, 12th UP) and vice versa -> MUST REJECT!
        val det4 = PolyphonicTargetDetector(refractoryMs = 100L)
        det4.onTargetChanged(targetMidi = 48, previousNoteMidi = null, nowMs = 0L)
        det4.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        det4.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        val sol4Played = synthesizeChord(listOf(67 to 0.28f))
        for (i in 0 until 10) {
            assertNull(
                "Playing Sol4 MUST NEVER validate target Do3",
                det4.processBuffer(sol4Played, nowMs = 150L + i * 12L, rmsThreshold = 0.042f)
            )
        }

        val det5 = PolyphonicTargetDetector(refractoryMs = 100L)
        det5.onTargetChanged(targetMidi = 67, previousNoteMidi = null, nowMs = 0L)
        det5.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        det5.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        val do3Played = synthesizeChord(listOf(48 to 0.28f))
        for (i in 0 until 10) {
            assertNull(
                "Playing Do3 MUST NEVER validate target Sol4",
                det5.processBuffer(do3Played, nowMs = 150L + i * 12L, rmsThreshold = 0.042f)
            )
        }
    }

    @Test
    fun rejectsGlidingSpokenVoiceAndEnforcesPreviousNoteOverlapWhenRequested() {
        val silence = FloatArray(windowSize) { 0f }
        val targetFa4 = 65

        // 1. When requirePreviousNoteOverlap=true and no previous key is ringing, Path A must defer to Path B
        val detOverlap = PolyphonicTargetDetector(refractoryMs = 100L)
        detOverlap.onTargetChanged(targetMidi = targetFa4, previousNoteMidi = 60, nowMs = 0L)
        detOverlap.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        detOverlap.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        val onlyFa4 = synthesizeChord(listOf(targetFa4 to 0.24f))
        for (i in 0 until 8) {
            assertNull(
                "Path A must not bypass monophonic voice validator when previous key is not ringing",
                detOverlap.processBuffer(
                    samples = onlyFa4,
                    nowMs = 150L + i * 12L,
                    rmsThreshold = 0.042f,
                    requirePreviousNoteOverlap = true
                )
            )
        }

        // 2. Gliding spoken pitch across Fa4 (-24c -> +24c) must be rejected even standalone
        val detGlide = PolyphonicTargetDetector(refractoryMs = 100L)
        detGlide.onTargetChanged(targetMidi = targetFa4, previousNoteMidi = null, nowMs = 0L)
        detGlide.processBuffer(silence, nowMs = 20L, rmsThreshold = 0.042f)
        detGlide.processBuffer(silence, nowMs = 60L, rmsThreshold = 0.042f)
        val baseF = midiFreq(targetFa4)
        val glideCents = doubleArrayOf(-24.0, -10.0, 4.0, 18.0, 26.0, 12.0, -6.0, -20.0)
        for (idx in glideCents.indices) {
            val f = baseF * 2.0.pow(glideCents[idx] / 1200.0)
            val glidingVowel = FloatArray(windowSize) { i ->
                val t = i.toDouble() / sampleRate.toDouble()
                val tone = sin(2.0 * PI * f * t) +
                    0.55 * sin(2.0 * PI * f * 2.0 * t) +
                    0.30 * sin(2.0 * PI * f * 3.0 * t)
                ((tone / 1.85) * 0.24).toFloat()
            }
            assertNull(
                "Gliding spoken vowel across Fa4 must be rejected by pitch-drift check",
                detGlide.processBuffer(glidingVowel, nowMs = 150L + idx * 12L, rmsThreshold = 0.042f)
            )
        }
    }
}

