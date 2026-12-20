package com.pianonotes

import com.pianonotes.audio.YinPitchDetector
import com.pianonotes.model.DetectedNote
import com.pianonotes.model.TargetNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class YinPitchDetectorTest {

    private val sampleRate = 44100
    private val detector = YinPitchDetector(sampleRate = sampleRate)

    /**
     * Synthesizes a piano-like multi-harmonic tone (fundamental + harmonics 2..5)
     * with realistic overtone amplitudes to verify there is zero octave confusion.
     */
    private fun synthesizePianoTone(
        frequencyHz: Float,
        length: Int = 2048,
        amplitude: Float = 0.35f,
        noiseAmplitude: Float = 0.0f
    ): FloatArray {
        val rng = Random(42)
        val harmonics = floatArrayOf(1.0f, 0.55f, 0.30f, 0.16f, 0.08f)
        return FloatArray(length) { i ->
            val t = i.toDouble() / sampleRate.toDouble()
            var value = 0.0
            for (h in harmonics.indices) {
                value += harmonics[h] * sin(2.0 * PI * frequencyHz * (h + 1) * t)
            }
            val normalized = (value / 2.1) * amplitude
            val noise = if (noiseAmplitude > 0f) (rng.nextFloat() * 2f - 1f) * noiseAmplitude else 0f
            (normalized + noise).toFloat()
        }
    }

    @Test
    fun detectsAllEightTargetNotesAccuratelyWithoutOctaveErrors() {
        for (target in TargetNote.entries) {
            val samples = synthesizePianoTone(target.frequencyHz)
            val frame = detector.detect(samples, minRmsThreshold = 0.015f)

            assertNotNull("Expected pitch for ${target.displayWithOctave}", frame.frequencyHz)
            val detected = DetectedNote.fromFrequency(frame.frequencyHz!!, frame.confidence)
            assertNotNull(detected)
            assertEquals(
                "Wrong MIDI note for ${target.displayWithOctave} (got ${detected!!.fullFrenchLabel} at ${frame.frequencyHz} Hz)",
                target.midiNumber,
                detected.midiNumber
            )
            assertEquals(target, detected.matchingTarget)
            assertTrue(
                "Expected tuning error < 10 cents for ${target.displayWithOctave}, got ${detected.centsOffset}",
                abs(detected.centsOffset) < 10f
            )
            assertTrue("Expected high confidence for ${target.displayWithOctave}", frame.confidence >= 0.90f)
        }
    }

    @Test
    fun distinguishesDo4FromDo5OctaveEvenWithStrongSecondHarmonic() {
        val do4Samples = synthesizePianoTone(TargetNote.DO_4.frequencyHz)
        val do5Samples = synthesizePianoTone(TargetNote.DO_5.frequencyHz)

        val do4Detected = DetectedNote.fromFrequency(
            detector.detect(do4Samples).frequencyHz!!,
            1f
        )!!
        val do5Detected = DetectedNote.fromFrequency(
            detector.detect(do5Samples).frequencyHz!!,
            1f
        )!!

        assertEquals(TargetNote.DO_4, do4Detected.matchingTarget)
        assertEquals(TargetNote.DO_5, do5Detected.matchingTarget)
    }

    @Test
    fun detectsPianoToneInModerateBackgroundNoise() {
        val samples = synthesizePianoTone(
            frequencyHz = TargetNote.SOL_4.frequencyHz,
            amplitude = 0.35f,
            noiseAmplitude = 0.02f
        )
        val frame = detector.detect(samples, minRmsThreshold = 0.015f)
        assertNotNull(frame.frequencyHz)
        val detected = DetectedNote.fromFrequency(frame.frequencyHz!!, frame.confidence)!!
        assertEquals(TargetNote.SOL_4, detected.matchingTarget)
    }

    @Test
    fun rejectsSilenceAndPureWhiteNoise() {
        val silence = FloatArray(2048) { 0f }
        assertNull(detector.detect(silence, minRmsThreshold = 0.015f).frequencyHz)

        val rng = Random(123)
        val whiteNoise = FloatArray(2048) { (rng.nextFloat() * 2f - 1f) * 0.25f }
        assertNull(detector.detect(whiteNoise, minRmsThreshold = 0.015f).frequencyHz)
    }
}
