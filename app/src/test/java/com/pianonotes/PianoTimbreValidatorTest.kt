package com.pianonotes

import com.pianonotes.audio.AudioRejectionReason
import com.pianonotes.audio.AudioSourceVerdict
import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.audio.PianoTimbreValidator
import com.pianonotes.audio.PolyphonicTargetDetector
import com.pianonotes.audio.YinPitchDetector
import com.pianonotes.model.DetectedNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class PianoTimbreValidatorTest {

    private val sampleRate = 44100
    private val hopSize = 512
    private val polyWindowSize = 4096
    private val yinWindowSize = 2048

    private fun midiFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    /**
     * Synthesizes a realistic acoustic piano waveform:
     * - Brief silence lead-in
     * - Fast percussive hammer attack (~8 ms) + natural string exponential decay
     * - Slight acoustic string inharmonicity B
     * - Optional constant detuning in cents (common on upright acoustic pianos)
     */
    private fun synthesizeAcousticPiano(
        midi: Int,
        amplitude: Float = 0.24f,
        leadSilenceMs: Int = 120,
        noteDurationMs: Int = 450,
        detuneCents: Double = 0.0,
        inharmonicityB: Double = 0.0002,
        roomNoiseAmp: Float = 0.004f
    ): FloatArray {
        val leadSamples = (sampleRate * leadSilenceMs) / 1000
        val noteSamples = (sampleRate * noteDurationMs) / 1000
        val total = leadSamples + noteSamples
        val f0 = midiFreq(midi) * 2.0.pow(detuneCents / 1200.0)
        val harmonics = doubleArrayOf(1.0, 0.56, 0.31, 0.17, 0.08)
        val rng = Random(42)

        return FloatArray(total) { i ->
            var v = (rng.nextDouble() * 2.0 - 1.0) * roomNoiseAmp
            if (i >= leadSamples) {
                val t = (i - leadSamples).toDouble() / sampleRate.toDouble()
                val attack = 1.0 - exp(-t / 0.004)
                val decay = exp(-t / 1.15)
                val env = attack * decay
                var tone = 0.0
                for (h in harmonics.indices) {
                    val n = h + 1
                    val partialFreq = f0 * n * kotlin.math.sqrt(1.0 + inharmonicityB * n * n)
                    val partialDecay = exp(-t * (0.6 + h * 0.55))
                    tone += harmonics[h] * partialDecay * sin(2.0 * PI * partialFreq * t)
                }
                v += (tone / 2.12) * amplitude * env
            }
            v.toFloat()
        }
    }

    /**
     * Synthesizes a spoken human vowel on the exact target pitch:
     * - Slow vocal swell (no percussive hammer strike)
     * - Prosodic pitch glide / vibrato
     * - Shifting vocal formants (harmonic amplitudes changing over time)
     * - Light breath aspiration noise
     */
    private fun synthesizeSpokenVowel(
        midi: Int,
        amplitude: Float = 0.20f,
        leadSilenceMs: Int = 120,
        durationMs: Int = 320,
        swellMs: Double = 95.0,
        pitchDriftCents: Double = 28.0,
        shiftFormants: Boolean = true,
        breathNoiseAmp: Float = 0.018f
    ): FloatArray {
        val leadSamples = (sampleRate * leadSilenceMs) / 1000
        val voiceSamples = (sampleRate * durationMs) / 1000
        val total = leadSamples + voiceSamples
        val baseF = midiFreq(midi)
        val rng = Random(77)
        var phase = 0.0

        return FloatArray(total) { i ->
            var v = (rng.nextDouble() * 2.0 - 1.0) * 0.003
            if (i >= leadSamples) {
                val n = i - leadSamples
                val tSec = n.toDouble() / sampleRate.toDouble()
                val frac = n.toDouble() / voiceSamples.toDouble()
                val swell = ((tSec * 1000.0) / swellMs).coerceIn(0.0, 1.0)
                val env = swell * (1.0 - 0.15 * frac)

                val centsNow = -pitchDriftCents * 0.5 + pitchDriftCents * frac +
                    4.0 * sin(2.0 * PI * 5.5 * tSec)
                val instFreq = baseF * 2.0.pow(centsNow / 1200.0)
                phase += (2.0 * PI * instFreq) / sampleRate.toDouble()

                val h1 = if (shiftFormants) 0.9 - 0.55 * frac else 0.85
                val h2 = if (shiftFormants) 0.2 + 0.70 * frac else 0.55
                val h3 = if (shiftFormants) 0.65 - 0.45 * frac else 0.30
                val h4 = if (shiftFormants) 0.15 + 0.35 * frac else 0.15

                val tone = h1 * sin(phase) +
                    h2 * sin(2.0 * phase) +
                    h3 * sin(3.0 * phase) +
                    h4 * sin(4.0 * phase)
                val breath = (rng.nextDouble() * 2.0 - 1.0) * breathNoiseAmp * swell
                v += (tone / 2.0) * amplitude * env + breath
            }
            v.toFloat()
        }
    }

    private fun runPipeline(
        pcm: FloatArray,
        targetMidi: Int,
        rmsThreshold: Float = 0.042f
    ): Pair<DetectedNote?, List<AudioSourceVerdict>> {
        val yin = YinPitchDetector(sampleRate = sampleRate)
        val validator = PianoTimbreValidator(sampleRate = sampleRate)
        val stabilizer = NoteStabilizer()
        val poly = PolyphonicTargetDetector(refractoryMs = 120L)
        poly.onTargetChanged(targetMidi = targetMidi, previousNoteMidi = null, nowMs = 0L)

        val ring = FloatArray(polyWindowSize)
        val yinSlice = FloatArray(yinWindowSize)
        var filled = 0
        var nowMs = 0L
        val verdicts = mutableListOf<AudioSourceVerdict>()
        var hit: DetectedNote? = null

        var cursor = 0
        while (cursor + hopSize <= pcm.size) {
            System.arraycopy(ring, hopSize, ring, 0, polyWindowSize - hopSize)
            System.arraycopy(pcm, cursor, ring, polyWindowSize - hopSize, hopSize)
            filled = (filled + hopSize).coerceAtMost(polyWindowSize)
            cursor += hopSize
            nowMs += 12L

            if (filled < polyWindowSize) continue

            System.arraycopy(ring, polyWindowSize - yinWindowSize, yinSlice, 0, yinWindowSize)
            val pitchFrame = yin.detect(yinSlice, minRmsThreshold = rmsThreshold)
            val noiseFloor = stabilizer.currentNoiseFloorRms
            val assessment = validator.evaluate(
                samples = ring,
                pitchFrame = pitchFrame,
                nowMs = nowMs,
                rmsThreshold = rmsThreshold,
                noiseFloorRms = noiseFloor,
                expectedMidi = targetMidi
            )
            verdicts.add(assessment.verdict)
            val isPiano = assessment.verdict == AudioSourceVerdict.PIANO

            val allowBassAssist = targetMidi <= 58 &&
                assessment.hasRecentPercussiveOnset &&
                !assessment.speechContextActive
            val polyHit = poly.processBuffer(
                samples = ring,
                nowMs = nowMs,
                rmsThreshold = rmsThreshold,
                noiseFloorRms = noiseFloor,
                requirePreviousNoteOverlap = !allowBassAssist
            )
            if (polyHit != null && hit == null) {
                hit = polyHit
            }

            val monoHit = stabilizer.processFrame(
                frame = pitchFrame,
                nowMs = nowMs,
                rmsThreshold = rmsThreshold,
                targetMidi = targetMidi,
                isPianoTimbre = isPiano
            )
            if (monoHit != null && hit == null) {
                hit = monoHit
            }
        }
        return hit to verdicts
    }

    @Test
    fun acceptsRealAcousticPianoNotesIncludingSoftDetunedAndBassInharmonicity() {
        // 1. Standard acoustic Fa4
        val (hit1, verdicts1) = runPipeline(
            pcm = synthesizeAcousticPiano(midi = 65, amplitude = 0.24f),
            targetMidi = 65
        )
        assertNotNull("Standard acoustic piano Fa4 must be accepted", hit1)
        assertEquals(65, hit1!!.midiNumber)
        assertTrue(verdicts1.contains(AudioSourceVerdict.PIANO))

        // 2. Soft pianissimo child touch on Do4 (RMS ~0.056, just above 0.042 gate)
        val (hit2, _) = runPipeline(
            pcm = synthesizeAcousticPiano(midi = 60, amplitude = 0.15f),
            targetMidi = 60
        )
        assertNotNull("Soft pianissimo acoustic piano Do4 must be accepted", hit2)
        assertEquals(60, hit2!!.midiNumber)

        // 3. Slightly detuned upright acoustic piano (+24 cents constant) on Sol4
        val (hit3, _) = runPipeline(
            pcm = synthesizeAcousticPiano(midi = 67, amplitude = 0.22f, detuneCents = 24.0),
            targetMidi = 67
        )
        assertNotNull("Detuned upright piano (+24c steady) must still be accepted", hit3)
        assertEquals(67, hit3!!.midiNumber)

        // 4. Low acoustic bass string Do3 (MIDI 48) with string inharmonicity
        val (hit4, _) = runPipeline(
            pcm = synthesizeAcousticPiano(midi = 48, amplitude = 0.26f, inharmonicityB = 0.00035),
            targetMidi = 48
        )
        assertNotNull("Low acoustic bass Do3 with inharmonicity must be accepted", hit4)
        assertEquals(48, hit4!!.midiNumber)
    }

    @Test
    fun rejectsSpokenHumanVowelDirectlyOnTargetPitch() {
        val spokenFa4 = synthesizeSpokenVowel(
            midi = 65,
            amplitude = 0.22f,
            swellMs = 95.0,
            pitchDriftCents = 28.0,
            shiftFormants = true,
            breathNoiseAmp = 0.02f
        )
        val (hit, verdicts) = runPipeline(pcm = spokenFa4, targetMidi = 65)
        assertNull("Spoken vowel on exact target pitch Fa4 must NEVER validate the note", hit)
        assertTrue(
            "Expected VOICE_OR_NOISE verdict for spoken vowel",
            verdicts.contains(AudioSourceVerdict.VOICE_OR_NOISE)
        )
    }

    @Test
    fun rejectsSlowMonotonousVocalSwellWithoutPercussiveAttack() {
        // Even if someone hums/speaks steadily right on Sol4 with minimal pitch drift,
        // a slow vocal swell without percussive hammer onset must be rejected.
        val slowHum = synthesizeSpokenVowel(
            midi = 67,
            amplitude = 0.20f,
            swellMs = 140.0,
            pitchDriftCents = 4.0,
            shiftFormants = false,
            breathNoiseAmp = 0.005f
        )
        val (hit, verdicts) = runPipeline(pcm = slowHum, targetMidi = 67)
        assertNull("Slow non-percussive vocal swell must NOT validate target Sol4", hit)
        assertTrue(verdicts.contains(AudioSourceVerdict.VOICE_OR_NOISE))
    }

    @Test
    fun rejectsFricativeConsonantFollowedBySpokenSyllable() {
        val leadSamples = (sampleRate * 100) / 1000
        val fricativeSamples = (sampleRate * 65) / 1000
        val vowelSamples = (sampleRate * 220) / 1000
        val total = leadSamples + fricativeSamples + vowelSamples
        val f0 = midiFreq(64)
        val rng = Random(123)
        var prevNoise = 0.0
        var phase = 0.0

        val pcm = FloatArray(total) { i ->
            when {
                i < leadSamples -> ((rng.nextDouble() * 2.0 - 1.0) * 0.003).toFloat()
                i < leadSamples + fricativeSamples -> {
                    // High-frequency fricative consonant ("s"/"ch") via first-difference white noise
                    val raw = (rng.nextDouble() * 2.0 - 1.0) * 0.16
                    val highPassed = raw - prevNoise * 0.85
                    prevNoise = raw
                    highPassed.toFloat()
                }
                else -> {
                    val n = i - (leadSamples + fricativeSamples)
                    val t = n.toDouble() / sampleRate.toDouble()
                    val frac = n.toDouble() / vowelSamples.toDouble()
                    val cents = 18.0 * sin(2.0 * PI * 4.5 * t)
                    phase += (2.0 * PI * f0 * 2.0.pow(cents / 1200.0)) / sampleRate.toDouble()
                    val env = ((t * 1000.0) / 45.0).coerceIn(0.0, 1.0) * (1.0 - 0.2 * frac)
                    val tone = 0.8 * sin(phase) + 0.5 * sin(2.0 * phase) + 0.25 * sin(3.0 * phase)
                    ((tone / 1.6) * 0.20 * env).toFloat()
                }
            }
        }

        val (hit, verdicts) = runPipeline(pcm = pcm, targetMidi = 64)
        assertNull("Spoken consonant+vowel syllable must NEVER validate target Mi4", hit)
        assertTrue(verdicts.contains(AudioSourceVerdict.VOICE_OR_NOISE))
    }

    @Test
    fun latchedAcousticPianoSustainsAsPianoForCalibrationDisplay() {
        val pcm = synthesizeAcousticPiano(
            midi = 69,
            amplitude = 0.26f,
            leadSilenceMs = 120,
            noteDurationMs = 700
        )
        val yin = YinPitchDetector(sampleRate = sampleRate)
        val validator = PianoTimbreValidator(sampleRate = sampleRate)
        val ring = FloatArray(polyWindowSize)
        val yinSlice = FloatArray(yinWindowSize)
        var filled = 0
        var nowMs = 0L
        var lateSustainPianoFrames = 0

        var cursor = 0
        while (cursor + hopSize <= pcm.size) {
            System.arraycopy(ring, hopSize, ring, 0, polyWindowSize - hopSize)
            System.arraycopy(pcm, cursor, ring, polyWindowSize - hopSize, hopSize)
            filled = (filled + hopSize).coerceAtMost(polyWindowSize)
            cursor += hopSize
            nowMs += 12L
            if (filled < polyWindowSize) continue

            System.arraycopy(ring, polyWindowSize - yinWindowSize, yinSlice, 0, yinWindowSize)
            val frame = yin.detect(yinSlice, minRmsThreshold = 0.042f)
            val assessment = validator.evaluate(
                samples = ring,
                pitchFrame = frame,
                nowMs = nowMs,
                rmsThreshold = 0.042f
            )
            if (nowMs >= 450L && assessment.verdict == AudioSourceVerdict.PIANO) {
                lateSustainPianoFrames++
            }
        }

        assertTrue(
            "Held acoustic piano key should remain classified as PIANO during sustain (got $lateSustainPianoFrames)",
            lateSustainPianoFrames >= 10
        )
    }

    @Test
    fun acceptsAcousticSol3WithSoundboardBloomTabletMicRollOffAndInitialHammerTransient() {
        // Real acoustic piano Sol3 (MIDI 55, 196 Hz) on a tablet mic:
        // - 45 ms acoustic soundboard bloom (reaches peak across 4 hops)
        // - Tablet microphone low-end roll-off (m1 attenuated to 0.40x vs m2 = 1.0, m3 = 0.65)
        // - Brief 18 ms hammer impact transient at start
        val sol3 = 55
        val leadSamples = (sampleRate * 120) / 1000
        val noteSamples = (sampleRate * 480) / 1000
        val total = leadSamples + noteSamples
        val f0 = midiFreq(sol3)
        val rng = Random(303)

        val pcm = FloatArray(total) { i ->
            var v = (rng.nextDouble() * 2.0 - 1.0) * 0.005
            if (i >= leadSamples) {
                val t = (i - leadSamples).toDouble() / sampleRate.toDouble()
                // 45 ms acoustic soundboard bloom followed by exponential string decay
                val bloom = (1.0 - exp(-t / 0.018))
                val decay = exp(-t / 1.25)
                val env = bloom * decay
                // Attenuated fundamental (tablet mic roll-off below 200 Hz) + strong 2nd/3rd harmonics
                val tone = 0.42 * sin(2.0 * PI * f0 * t) +
                    1.00 * sin(2.0 * PI * f0 * 2.0 * t) +
                    0.65 * sin(2.0 * PI * f0 * 3.0 * t) +
                    0.28 * sin(2.0 * PI * f0 * 4.0 * t)
                // Brief 15 ms felt hammer thump
                val hammerNoise = if (t < 0.015) (rng.nextDouble() * 2.0 - 1.0) * 0.08 * exp(-t / 0.006) else 0.0
                v += (tone / 2.35) * 0.24 * env + hammerNoise
            }
            v.toFloat()
        }

        val (hit, verdicts) = runPipeline(pcm = pcm, targetMidi = sol3)
        assertNotNull("Real acoustic Sol3 with 45ms soundboard bloom & tablet mic roll-off must be accepted", hit)
        assertEquals(sol3, hit!!.midiNumber)
        assertTrue(verdicts.contains(AudioSourceVerdict.PIANO))
    }
}

