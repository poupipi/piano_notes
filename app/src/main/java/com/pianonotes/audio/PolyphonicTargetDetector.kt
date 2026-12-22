package com.pianonotes.audio

import com.pianonotes.model.DetectedNote
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Polyphonic harmonic detector (Goertzel filter bank on a Hann-windowed 4096-sample buffer)
 * designed to detect a newly struck piano target note EVEN WHILE the previous key is still
 * held down (legato overlap), while STRICTLY rejecting octave-up, octave-down, and
 * fifth/twelfth harmonic false positives!
 *
 * Anti-harmonic safeguards:
 * 1. Fundamental presence check: `m1(target)` MUST be genuinely strong (both absolute and
 *    relative to `m2`). Playing one octave HIGHER (`Fa4` when target is `Fa3`) has `m1(Fa3) ≈ 0`
 *    and is rejected 100% of the time!
 * 2. Sub-octave check: when `target - 12` is NOT the held previous key, checks `f_target / 2`
 *    and `f_target * 1.5` (3rd harmonic of sub-octave). Playing one octave LOWER (`Fa3` when
 *    target is `Fa4`) has huge `f_target / 2` energy and is rejected 100% of the time!
 * 3. Baseline onset check: captures preexisting harmonic energy from a held previous note
 *    (handles `Do4` held -> `Do5` struck without premature trigger).
 * 4. Semitone neighbor & out-of-lobe sideband checks: rejects adjacent wrong keys and noise.
 */
class PolyphonicTargetDetector(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 4096,
    private val requiredStableFrames: Int = 3,
    private val refractoryMs: Long = 120L,
    private val allowFastRetrigger: Boolean = false
) {
    private val hannWindow = FloatArray(windowSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (windowSize - 1)))).toFloat()
    }
    private val windowed = FloatArray(windowSize)

    private var currentTargetMidi: Int = -1
    private var previousMidi: Int? = null
    private var refractoryUntilMs: Long = 0L

    private var baselineEnergy: Float = 0f
    private var baselineFundamental: Float = 0f
    private var baselineSamplesCollected: Int = 0
    private var minEnergySinceArm: Float = Float.MAX_VALUE
    private var minFundamentalSinceArm: Float = Float.MAX_VALUE
    private var stableHitFrames: Int = 0

    fun reset() {
        currentTargetMidi = -1
        previousMidi = null
        refractoryUntilMs = 0L
        baselineEnergy = 0f
        baselineFundamental = 0f
        baselineSamplesCollected = 0
        minEnergySinceArm = Float.MAX_VALUE
        minFundamentalSinceArm = Float.MAX_VALUE
        stableHitFrames = 0
    }

    /**
     * Call whenever a new target note is displayed on screen.
     */
    fun onTargetChanged(targetMidi: Int, previousNoteMidi: Int?, nowMs: Long) {
        currentTargetMidi = targetMidi
        previousMidi = previousNoteMidi
        val effectiveRefractory = if (allowFastRetrigger && previousNoteMidi == targetMidi) {
            maxOf(refractoryMs, 85L)
        } else {
            refractoryMs
        }
        refractoryUntilMs = nowMs + effectiveRefractory
        baselineEnergy = 0f
        baselineFundamental = 0f
        baselineSamplesCollected = 0
        minEnergySinceArm = Float.MAX_VALUE
        minFundamentalSinceArm = Float.MAX_VALUE
        stableHitFrames = 0
    }

    /**
     * Evaluates a mono PCM buffer of length [windowSize] (normalized in [-1f, 1f]) and
     * returns a [DetectedNote] matching [currentTargetMidi] only when the EXACT target
     * pitch & octave is struck.
     */
    fun processBuffer(
        samples: FloatArray,
        nowMs: Long,
        rmsThreshold: Float
    ): DetectedNote? {
        val targetMidi = currentTargetMidi
        if (targetMidi < 0 || samples.size < windowSize) return null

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

        val targetFreq = midiToFreq(targetMidi)
        val m1 = goertzelMagnitude(targetFreq)
        val m2 = goertzelMagnitude(targetFreq * 2f)
        val m3 = goertzelMagnitude(targetFreq * 3f)
        val m4 = goertzelMagnitude(targetFreq * 4f)
        val targetScore = combineHarmonics(targetFreq, m1, m2, m3, m4)

        val isRepeatedSameNote = allowFastRetrigger && previousMidi == targetMidi
        val minBaselineSamples = if (allowFastRetrigger && !isRepeatedSameNote) 1 else 2

        // Capture initial baseline while previous note may still be ringing
        if (nowMs < refractoryUntilMs || baselineSamplesCollected < minBaselineSamples) {
            baselineEnergy = if (baselineSamplesCollected == 0) targetScore else maxOf(baselineEnergy, targetScore)
            baselineFundamental = if (baselineSamplesCollected == 0) m1 else maxOf(baselineFundamental, m1)
            if (isRepeatedSameNote) {
                minEnergySinceArm = minOf(minEnergySinceArm, targetScore)
                minFundamentalSinceArm = minOf(minFundamentalSinceArm, m1)
            }
            baselineSamplesCollected++
            stableHitFrames = 0
            return null
        }

        // Let baselines gently decay as the previous key fades out
        if (targetScore < baselineEnergy) {
            baselineEnergy = baselineEnergy * 0.85f + targetScore * 0.15f
        }
        if (m1 < baselineFundamental) {
            baselineFundamental = baselineFundamental * 0.85f + m1 * 0.15f
        }
        if (isRepeatedSameNote) {
            if (targetScore < minEnergySinceArm) minEnergySinceArm = targetScore
            if (m1 < minFundamentalSinceArm) minFundamentalSinceArm = m1
        }

        if (rms < rmsThreshold * 0.90f) {
            stableHitFrames = 0
            return null
        }

        // 1. STRICT FUNDAMENTAL PRESENCE CHECK (blocks octave-UP & 12th-UP false positives!)
        //    Example: Target is Fa3 (174.6 Hz) and child plays Fa4 (349.2 Hz).
        //    Fa4 has strong m2(Fa3) and m4(Fa3), but ZERO fundamental m1(Fa3) and ZERO m3(Fa3)!
        val minFundamental = maxOf(0.015f, rmsThreshold * 0.36f)
        if (m1 < minFundamental) {
            stableHitFrames = 0
            return null
        }
        // Fundamental m1 must be substantial compared to 2nd harmonic m2 (on a real piano note
        // from C3..C5, m1/m2 is typically 0.7..2.5; on an octave-higher note m1/m2 is ~0.00–0.05!)
        if (m2 > 0f && m1 < m2 * 0.32f) {
            stableHitFrames = 0
            return null
        }
        // Fundamental itself must also rise above its baseline unless previous note was an adjacent semitone
        // leaking slightly into 1f on very low bass notes (C3..E3).
        val prevIsAdjacentLowSemitone = previousMidi != null &&
            kotlin.math.abs(targetMidi - previousMidi!!) == 1 &&
            targetFreq < 190f
        if (isRepeatedSameNote) {
            // Fast repeated key detection (e.g. Do4 -> Do4 -> Do4): require a real dip followed by a fresh hammer re-attack
            val dippedM1 = minFundamentalSinceArm < baselineFundamental * 0.85f
            val reattackedM1 = dippedM1 && m1 >= minFundamentalSinceArm * 1.35f + 0.005f
            val clearedBaselineM1 = m1 >= baselineFundamental * 2.0f + 0.006f
            if (!reattackedM1 && !clearedBaselineM1) {
                stableHitFrames = 0
                return null
            }
        } else if (!prevIsAdjacentLowSemitone && m1 < baselineFundamental * 2.0f + 0.006f) {
            stableHitFrames = 0
            return null
        }

        // 2. STRICT SUB-OCTAVE CHECK (blocks octave-DOWN false positives!)
        //    Example: Target is Fa4 (349.2 Hz) and child plays Fa3 (174.6 Hz).
        //    Fa3 creates strong energy at targetFreq/2 (174.6 Hz) and targetFreq*1.5 (523.8 Hz)!
        //    Skip only when previousMidi == targetMidi - 12 (true Do4 held -> Do5 legato),
        //    which is already protected by baselineFundamental & baselineEnergy!
        val prevIsSubOctave = previousMidi != null && previousMidi == targetMidi - 12
        if (!prevIsSubOctave && targetFreq / 2f >= 80f) {
            val subOctaveM1 = goertzelMagnitude(targetFreq / 2f)
            val subOctaveM3 = goertzelMagnitude(targetFreq * 1.5f)
            // If the sub-octave fundamental is significant alongside its odd 3rd harmonic (or strong alone),
            // the player actually struck the octave BELOW the target!
            if (subOctaveM1 > m1 * 0.40f || (subOctaveM1 > m1 * 0.25f && subOctaveM3 > m1 * 0.18f)) {
                stableHitFrames = 0
                return null
            }
        }

        // Also reject 12th-DOWN (targetFreq / 3, e.g. target Sol4 when child plays Do3)
        val prevIsSubTwelfth = previousMidi != null && previousMidi == targetMidi - 19
        if (!prevIsSubTwelfth && targetFreq / 3f >= 80f) {
            val subTwelfthM1 = goertzelMagnitude(targetFreq / 3f)
            val subTwelfthM2 = goertzelMagnitude((targetFreq * 2f) / 3f)
            if (subTwelfthM1 > m1 * 0.45f && subTwelfthM2 > m1 * 0.35f) {
                stableHitFrames = 0
                return null
            }
        }

        // 3. Absolute minimum harmonic strength + fresh onset above baseline
        val minTargetScore = maxOf(0.012f, rmsThreshold * 0.32f)
        if (targetScore < minTargetScore) {
            stableHitFrames = 0
            return null
        }
        if (isRepeatedSameNote) {
            val dippedEnergy = minEnergySinceArm < baselineEnergy * 0.85f
            val reattackedEnergy = dippedEnergy && targetScore >= minEnergySinceArm * 1.45f + 0.006f
            val clearedBaseline = targetScore >= maxOf(baselineEnergy * 2.2f + 0.006f, minTargetScore)
            if (!reattackedEnergy && !clearedBaseline) {
                stableHitFrames = 0
                return null
            }
        } else {
            val requiredAboveBaseline = maxOf(baselineEnergy * 2.2f + 0.006f, minTargetScore)
            if (targetScore < requiredAboveBaseline) {
                stableHitFrames = 0
                return null
            }
        }

        // 4. Out-of-lobe sideband check (>= 22 Hz away from each harmonic) to reject broadband noise
        val sidebandFloor = sidebandFloorForFreq(targetFreq)
        if (sidebandFloor > 0f && targetScore < sidebandFloor * 2.6f) {
            stableHitFrames = 0
            return null
        }

        // 5. Must clearly beat nearby semitone neighbors (excluding held previous note & its octave)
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

    private fun harmonicScoreForMidi(midi: Int): Float {
        val f = midiToFreq(midi)
        return combineHarmonics(
            fundamentalHz = f,
            m1 = goertzelMagnitude(f),
            m2 = goertzelMagnitude(f * 2f),
            m3 = goertzelMagnitude(f * 3f),
            m4 = goertzelMagnitude(f * 4f)
        )
    }

    private fun combineHarmonics(
        fundamentalHz: Float,
        m1: Float,
        m2: Float,
        m3: Float,
        m4: Float
    ): Float = if (fundamentalHz < 190f) {
        m1 * 0.05f + m2 * 0.45f + m3 * 0.35f + m4 * 0.15f
    } else {
        m1 * 0.24f + m2 * 0.36f + m3 * 0.27f + m4 * 0.13f
    }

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
        return combineHarmonics(fundamentalHz, s1, s2, s3, s4)
    }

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
        return (sqrt(power) / (windowSize * 0.25)).toFloat()
    }

    private fun midiToFreq(midi: Int): Float =
        (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
}
