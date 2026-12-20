package com.pianonotes.audio

import com.pianonotes.model.DetectedNote
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Polyphonic harmonic detector (Goertzel filter bank on a Hann-windowed 4096-sample buffer)
 * designed to detect a newly struck piano target note EVEN WHILE the previous key is still
 * held down (legato overlap).
 *
 * Unlike monophonic YIN (which degrades on two-note chords), this detector evaluates the
 * exact spectral energy at the target note's fundamental and harmonics (1f, 2f, 3f, 4f)
 * relative to:
 * 1. Its own baseline energy when the target first appeared (handles octave/fifth harmonic
 *    overlap with the still-ringing previous note, e.g. Do4 held -> Do5 struck).
 * 2. Nearby non-previous semitone neighbors (rejects wrong adjacent keys).
 * 3. Local off-pitch sideband floor (rejects broadband noise, speech, and knocks).
 */
class PolyphonicTargetDetector(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 4096,
    private val requiredStableFrames: Int = 3,
    private val refractoryMs: Long = 160L
) {
    private val hannWindow = FloatArray(windowSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (windowSize - 1)))).toFloat()
    }
    private val windowed = FloatArray(windowSize)

    private var currentTargetMidi: Int = -1
    private var previousMidi: Int? = null
    private var refractoryUntilMs: Long = 0L

    private var baselineEnergy: Float = 0f
    private var baselineSamplesCollected: Int = 0
    private var stableHitFrames: Int = 0

    fun reset() {
        currentTargetMidi = -1
        previousMidi = null
        refractoryUntilMs = 0L
        baselineEnergy = 0f
        baselineSamplesCollected = 0
        stableHitFrames = 0
    }

    /**
     * Call whenever a new target note is displayed on screen.
     */
    fun onTargetChanged(targetMidi: Int, previousNoteMidi: Int?, nowMs: Long) {
        currentTargetMidi = targetMidi
        previousMidi = previousNoteMidi
        refractoryUntilMs = nowMs + refractoryMs
        baselineEnergy = 0f
        baselineSamplesCollected = 0
        stableHitFrames = 0
    }

    /**
     * Evaluates a mono PCM buffer of length [windowSize] (normalized in [-1f, 1f]) and
     * returns a [DetectedNote] matching [currentTargetMidi] as soon as the target note
     * is clearly struck — even in full legato overlap with [previousMidi].
     */
    fun processBuffer(
        samples: FloatArray,
        nowMs: Long,
        rmsThreshold: Float
    ): DetectedNote? {
        val targetMidi = currentTargetMidi
        if (targetMidi < 0 || samples.size < windowSize) return null

        // Remove DC offset and apply Hann window
        val offset = samples.size - windowSize
        var mean = 0.0
        for (i in 0 until windowSize) {
            mean += samples[offset + i]
        }
        mean /= windowSize

        var energySum = 0.0
        for (i in 0 until windowSize) {
            val v = (samples[offset + i] - mean).toFloat()
            energySum += v * v
            windowed[i] = v * hannWindow[i]
        }
        val rms = sqrt(energySum / windowSize).toFloat()

        // Measure target harmonic energy across harmonics 1..4
        val targetScore = harmonicScoreForMidi(targetMidi)

        // Capture initial baseline while previous note may still be ringing (first 2 frames
        // or during refractory), and allow baseline to decay naturally as previous note fades.
        if (nowMs < refractoryUntilMs || baselineSamplesCollected < 2) {
            baselineEnergy = if (baselineSamplesCollected == 0) {
                targetScore
            } else {
                maxOf(baselineEnergy, targetScore)
            }
            baselineSamplesCollected++
            stableHitFrames = 0
            return null
        }

        // Let baseline gently follow downward as the previous key's overtones decay
        if (targetScore < baselineEnergy) {
            baselineEnergy = baselineEnergy * 0.85f + targetScore * 0.15f
        }

        if (rms < rmsThreshold * 0.90f) {
            stableHitFrames = 0
            return null
        }

        // 1. Absolute minimum harmonic strength scaled to user's sensitivity setting
        val minTargetScore = maxOf(0.012f, rmsThreshold * 0.32f)
        if (targetScore < minTargetScore) {
            stableHitFrames = 0
            return null
        }

        // 2. Must show a clear fresh onset above whatever harmonic energy was already present
        //    from the still-ringing previous key (critical for Do4 held -> Do5 struck!)
        val requiredAboveBaseline = maxOf(baselineEnergy * 2.2f + 0.006f, minTargetScore)
        if (targetScore < requiredAboveBaseline) {
            stableHitFrames = 0
            return null
        }

        // 3. Must stand sharply above local out-of-lobe sidebands (at least 22 Hz = >2 Hann bins
        //    away from each harmonic) so pure low piano notes (C3..G3) do not leak into their own
        //    sideband, while broadband noise/speech raises both sidebands equally.
        val targetFreq = midiToFreq(targetMidi)
        val sidebandFloor = sidebandFloorForFreq(targetFreq)
        if (sidebandFloor > 0f && targetScore < sidebandFloor * 2.6f) {
            stableHitFrames = 0
            return null
        }

        // 4. Must clearly beat nearby semitone neighbors (excluding the still-held previous note
        //    and its octave overtone!) so striking an adjacent WRONG key never false-triggers target.
        val prev = previousMidi
        for (delta in intArrayOf(-2, -1, 1, 2)) {
            val neighborMidi = targetMidi + delta
            if (neighborMidi == prev || (prev != null && neighborMidi == prev + 12)) {
                continue
            }
            val neighborScore = harmonicScoreForMidi(neighborMidi)
            if (targetScore < neighborScore * 1.55f) {
                stableHitFrames = 0
                return null
            }
        }

        stableHitFrames++
        if (stableHitFrames >= requiredStableFrames) {
            stableHitFrames = 0
            return DetectedNote(
                midiNumber = targetMidi,
                frequencyHz = targetFreq,
                centsOffset = 0f,
                confidence = 0.95f
            )
        }

        return null
    }

    private fun harmonicScoreForMidi(midi: Int): Float =
        harmonicScoreForFreq(midiToFreq(midi))

    private fun harmonicScoreForFreq(fundamentalHz: Float): Float {
        // On low bass notes (< 190 Hz, C3..F#3), adjacent semitones are only 7.8–11 Hz apart,
        // narrower than a 4096-sample Hann main lobe at 1f, whereas harmonics 2..4 (260–740 Hz)
        // are cleanly resolved. Weighting harmonics 2..4 strongly gives razor-sharp semitone
        // separation all the way down to C3!
        val m1 = goertzelMagnitude(fundamentalHz)
        val m2 = goertzelMagnitude(fundamentalHz * 2f)
        val m3 = goertzelMagnitude(fundamentalHz * 3f)
        val m4 = goertzelMagnitude(fundamentalHz * 4f)
        return if (fundamentalHz < 190f) {
            m1 * 0.05f + m2 * 0.45f + m3 * 0.35f + m4 * 0.15f
        } else {
            m1 * 0.24f + m2 * 0.36f + m3 * 0.27f + m4 * 0.13f
        }
    }

    /**
     * Measures the out-of-lobe noise floor around each harmonic (>= 22 Hz away from each
     * harmonic peak, using min(below, above) so an adjacent held piano key does not poison it).
     */
    private fun sidebandFloorForFreq(fundamentalHz: Float): Float {
        fun harmonicSideband(hFreq: Float): Float {
            val delta = maxOf(hFreq * 0.026f, 22f)
            val low = if (hFreq - delta > 40f) goertzelMagnitude(hFreq - delta) else Float.MAX_VALUE
            val high = goertzelMagnitude(hFreq + delta)
            return minOf(low, high)
        }
        val s1 = harmonicSideband(fundamentalHz)
        val s2 = harmonicSideband(fundamentalHz * 2f)
        val s3 = harmonicSideband(fundamentalHz * 3f)
        val s4 = harmonicSideband(fundamentalHz * 4f)
        return if (fundamentalHz < 190f) {
            s1 * 0.05f + s2 * 0.45f + s3 * 0.35f + s4 * 0.15f
        } else {
            s1 * 0.24f + s2 * 0.36f + s3 * 0.27f + s4 * 0.13f
        }
    }

    /**
     * Exact single-frequency DFT magnitude using Goertzel's algorithm, normalized by window energy.
     */
    private fun goertzelMagnitude(targetFreqHz: Float): Float {
        if (targetFreqHz <= 0f || targetFreqHz >= sampleRate * 0.45f) return 0f
        val omega = (2.0 * PI * targetFreqHz) / sampleRate.toDouble()
        val coeff = 2.0 * cos(omega)
        var s0 = 0.0
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until windowSize) {
            s0 = windowed[i] + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val power = (s1 * s1 + s2 * s2 - coeff * s1 * s2).coerceAtLeast(0.0)
        // Hann window coherent gain = 0.5 -> divide by (N * 0.25) for peak-equivalent amplitude
        return (sqrt(power) / (windowSize * 0.25)).toFloat()
    }

    private fun midiToFreq(midi: Int): Float =
        (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
}
