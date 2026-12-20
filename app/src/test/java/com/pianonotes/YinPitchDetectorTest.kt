package com.pianonotes

import com.pianonotes.audio.YinPitchDetector
import com.pianonotes.model.DetectedNote
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.NoteCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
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
    fun detectsAll25ChromaticNotesAcrossTwoOctavesC3ToC5Accurately() {
        for (midi in 48..72) {
            val freq = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
            val samples = synthesizePianoTone(freq)
            val frame = detector.detect(samples, minRmsThreshold = 0.015f)

            assertNotNull("Expected pitch for MIDI $midi ($freq Hz)", frame.frequencyHz)
            val detected = DetectedNote.fromFrequency(frame.frequencyHz!!, frame.confidence)
            assertNotNull(detected)
            assertEquals(
                "Wrong MIDI note for MIDI $midi (got ${detected!!.fullFrenchLabel} at ${frame.frequencyHz} Hz)",
                midi,
                detected.midiNumber
            )
            assertTrue(
                "Expected tuning error < 10 cents for MIDI $midi, got ${detected.centsOffset}",
                abs(detected.centsOffset) < 10f
            )
            assertTrue("Expected high confidence for MIDI $midi", frame.confidence >= 0.90f)
        }
    }

    @Test
    fun distinguishesDo3Do4AndDo5AcrossThreeOctaves() {
        val do3Freq = NoteCatalog.bassNaturalNotes.first { it.midiNumber == 48 }.frequencyHz
        val do4Freq = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 60 }.frequencyHz
        val do5Freq = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 72 }.frequencyHz

        val do3 = DetectedNote.fromFrequency(detector.detect(synthesizePianoTone(do3Freq)).frequencyHz!!, 1f)!!
        val do4 = DetectedNote.fromFrequency(detector.detect(synthesizePianoTone(do4Freq)).frequencyHz!!, 1f)!!
        val do5 = DetectedNote.fromFrequency(detector.detect(synthesizePianoTone(do5Freq)).frequencyHz!!, 1f)!!

        assertEquals(48, do3.midiNumber)
        assertEquals(60, do4.midiNumber)
        assertEquals(72, do5.midiNumber)
    }

    @Test
    fun matchesEnharmonicBlackKeysRegardlessOfSharpOrFlatSpelling() {
        val level4Notes = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_4_TWO_OCTAVES_ACCIDENTALS)
        val faSharp4 = level4Notes.first { it.id == "T_FA4_SHARP" }
        val solFlat4 = level4Notes.first { it.id == "T_SOL4_FLAT" }

        assertEquals(66, faSharp4.midiNumber)
        assertEquals(66, solFlat4.midiNumber)

        val frame = detector.detect(synthesizePianoTone(faSharp4.frequencyHz))
        val detected = DetectedNote.fromFrequency(frame.frequencyHz!!, frame.confidence)!!
        assertEquals(faSharp4.midiNumber, detected.midiNumber)
        assertEquals(solFlat4.midiNumber, detected.midiNumber)
    }

    @Test
    fun detectsPianoToneInModerateBackgroundNoise() {
        val sol4Freq = NoteCatalog.trebleNaturalNotes.first { it.midiNumber == 67 }.frequencyHz
        val samples = synthesizePianoTone(
            frequencyHz = sol4Freq,
            amplitude = 0.35f,
            noiseAmplitude = 0.02f
        )
        val frame = detector.detect(samples, minRmsThreshold = 0.015f)
        assertNotNull(frame.frequencyHz)
        val detected = DetectedNote.fromFrequency(frame.frequencyHz!!, frame.confidence)!!
        assertEquals(67, detected.midiNumber)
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
