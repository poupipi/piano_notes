package com.pianonotes.audio

import com.pianonotes.model.DetectedNote
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Live detection snapshot for simultaneous two-hand playing (Left Hand Bass + Right Hand Treble).
 */
data class TwoHandDetectionState(
    val leftMatched: Boolean = false,
    val rightMatched: Boolean = false,
    val bothConfirmed: Boolean = false,
    val wrongDetectedNote: DetectedNote? = null
)

/**
 * Polyphonic two-note detector designed for simultaneous two-hand piano sight-reading
 * (1 Bass Clef note + 1 Treble Clef note on an acoustic or digital piano).
 *
 * Key design safeguards:
 * 1. Exact Goertzel harmonic evaluation (4096 samples, Hann window) for both target notes
 *    with strict fundamental (`m1`) presence so a single bass note's 2nd or 3rd harmonic
 *    (e.g. Fa3 alone on a Fa3+Do4 fifth) NEVER falsely validates the upper note!
 * 2. Natural child finger asynchrony tolerance (`pairHoldGraceMs = 550 ms`): if the child
 *    strikes one hand slightly before the other, the first hand lights up green immediately
 *    and stays latched while ringing so the pair validates cleanly when the second hand lands.
 * 3. Previous-pair decay baseline suppression: lingering sustain from the previous two-hand
 *    pair never prematurely validates the new pair or triggers unfair wrong notes.
 * 4. Full-spectrum 4096-point FFT wrong-note detector: identifies genuinely held wrong keys
 *    (8 consecutive stable frames) while ignoring sympathetic strings and target harmonics.
 */
class TwoHandChordDetector(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 4096,
    private val requiredStableFrames: Int = 3,
    private val wrongNoteStableFrames: Int = 8,
    private val refractoryMs: Long = 160L,
    private val pairHoldGraceMs: Long = 550L
) {
    private val hannWindow = FloatArray(windowSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (windowSize - 1)))).toFloat()
    }
    private val windowed = FloatArray(windowSize)
    private val fft = Fft4096()
    private val fftMagnitudes = FloatArray(fft.halfSize)

    private var targetLeftMidi: Int = -1
    private var targetRightMidi: Int = -1
    private var prevLeftMidi: Int? = null
    private var prevRightMidi: Int? = null
    private var refractoryUntilMs: Long = 0L

    private var baselineLeftScore: Float = 0f
    private var baselineLeftM1: Float = 0f
    private var baselineRightScore: Float = 0f
    private var baselineRightM1: Float = 0f
    private var baselineSamplesCollected: Int = 0

    private var leftStableFrames: Int = 0
    private var rightStableFrames: Int = 0
    private var leftMatched: Boolean = false
    private var rightMatched: Boolean = false
    private var leftLastSeenMs: Long = -10_000L
    private var rightLastSeenMs: Long = -10_000L

    private var wrongCandidateMidi: Int? = null
    private var wrongCandidateFrames: Int = 0
    private var lastReportedWrongMidi: Int? = null
    private var wrongSilentFrames: Int = 0

    private var noiseFloorRms: Float = 0.012f

    fun reset() {
        targetLeftMidi = -1
        targetRightMidi = -1
        prevLeftMidi = null
        prevRightMidi = null
        refractoryUntilMs = 0L
        baselineLeftScore = 0f
        baselineLeftM1 = 0f
        baselineRightScore = 0f
        baselineRightM1 = 0f
        baselineSamplesCollected = 0
        clearMatchState()
        clearWrongTracking()
        lastReportedWrongMidi = null
        wrongSilentFrames = 0
        noiseFloorRms = 0.012f
    }

    /**
     * Call whenever a new two-hand pair is presented on screen.
     */
    fun onTargetPairChanged(
        leftMidi: Int,
        rightMidi: Int,
        previousLeftMidi: Int?,
        previousRightMidi: Int?,
        nowMs: Long
    ) {
        targetLeftMidi = leftMidi
        targetRightMidi = rightMidi
        prevLeftMidi = previousLeftMidi
        prevRightMidi = previousRightMidi
        refractoryUntilMs = nowMs + refractoryMs
        baselineLeftScore = 0f
        baselineLeftM1 = 0f
        baselineRightScore = 0f
        baselineRightM1 = 0f
        baselineSamplesCollected = 0
        clearMatchState()
        clearWrongTracking()
        lastReportedWrongMidi = null
    }

    fun processBuffer(
        samples: FloatArray,
        nowMs: Long,
        rmsThreshold: Float,
        validMidiRange: IntRange = 45..75
    ): TwoHandDetectionState {
        val leftMidi = targetLeftMidi
        val rightMidi = targetRightMidi
        if (leftMidi < 0 || rightMidi < 0 || samples.size < windowSize) {
            return TwoHandDetectionState()
        }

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

        // Update adaptive noise floor when quiet
        if (rms < rmsThreshold) {
            val alpha = if (rms < noiseFloorRms) 0.15f else 0.04f
            noiseFloorRms = (noiseFloorRms * (1f - alpha) + rms * alpha).coerceIn(0.004f, 0.08f)
        }

        val leftFreq = midiToFreq(leftMidi)
        val rightFreq = midiToFreq(rightMidi)
        val l1 = goertzelMagnitude(leftFreq)
        val l2 = goertzelMagnitude(leftFreq * 2f)
        val l3 = goertzelMagnitude(leftFreq * 3f)
        val l4 = goertzelMagnitude(leftFreq * 4f)
        val leftScore = combineHarmonics(leftFreq, l1, l2, l3, l4)

        val r1 = goertzelMagnitude(rightFreq)
        val r2 = goertzelMagnitude(rightFreq * 2f)
        val r3 = goertzelMagnitude(rightFreq * 3f)
        val r4 = goertzelMagnitude(rightFreq * 4f)
        val rightScore = combineHarmonics(rightFreq, r1, r2, r3, r4)

        // Capture initial baseline while previous pair may still be decaying
        if (nowMs < refractoryUntilMs || baselineSamplesCollected < 2) {
            baselineLeftScore = if (baselineSamplesCollected == 0) leftScore else maxOf(baselineLeftScore, leftScore)
            baselineLeftM1 = if (baselineSamplesCollected == 0) l1 else maxOf(baselineLeftM1, l1)
            baselineRightScore = if (baselineSamplesCollected == 0) rightScore else maxOf(baselineRightScore, rightScore)
            baselineRightM1 = if (baselineSamplesCollected == 0) r1 else maxOf(baselineRightM1, r1)
            baselineSamplesCollected++
            return TwoHandDetectionState()
        }

        // Gently decay baselines as previous keys fade
        if (leftScore < baselineLeftScore) baselineLeftScore = baselineLeftScore * 0.85f + leftScore * 0.15f
        if (l1 < baselineLeftM1) baselineLeftM1 = baselineLeftM1 * 0.85f + l1 * 0.15f
        if (rightScore < baselineRightScore) baselineRightScore = baselineRightScore * 0.85f + rightScore * 0.15f
        if (r1 < baselineRightM1) baselineRightM1 = baselineRightM1 * 0.85f + r1 * 0.15f

        val effectiveGate = maxOf(rmsThreshold * 0.90f, noiseFloorRms * 2.0f)
        if (rms < effectiveGate) {
            leftStableFrames = 0
            rightStableFrames = 0
            clearWrongTracking()
            wrongSilentFrames++
            if (wrongSilentFrames >= 10) {
                lastReportedWrongMidi = null
            }
            expireStaleMatches(nowMs)
            return TwoHandDetectionState(
                leftMatched = leftMatched,
                rightMatched = rightMatched,
                bothConfirmed = false
            )
        }
        wrongSilentFrames = 0

        val leftPresent = isTargetPresent(
            midi = leftMidi,
            freq = leftFreq,
            m1 = l1,
            m2 = l2,
            score = leftScore,
            baselineScore = baselineLeftScore,
            baselineM1 = baselineLeftM1,
            otherTargetMidi = rightMidi,
            rmsThreshold = rmsThreshold
        )
        val rightPresent = isTargetPresent(
            midi = rightMidi,
            freq = rightFreq,
            m1 = r1,
            m2 = r2,
            score = rightScore,
            baselineScore = baselineRightScore,
            baselineM1 = baselineRightM1,
            otherTargetMidi = leftMidi,
            rmsThreshold = rmsThreshold
        )

        if (leftPresent) {
            leftStableFrames++
            if (leftStableFrames >= requiredStableFrames) {
                leftMatched = true
                leftLastSeenMs = nowMs
            } else if (leftMatched) {
                leftLastSeenMs = nowMs
            }
        } else {
            leftStableFrames = 0
        }

        if (rightPresent) {
            rightStableFrames++
            if (rightStableFrames >= requiredStableFrames) {
                rightMatched = true
                rightLastSeenMs = nowMs
            } else if (rightMatched) {
                rightLastSeenMs = nowMs
            }
        } else {
            rightStableFrames = 0
        }

        expireStaleMatches(nowMs)

        // Confirm simultaneous pair when BOTH hands are matched within the natural asynchrony window!
        if (leftMatched && rightMatched) {
            clearMatchState()
            clearWrongTracking()
            return TwoHandDetectionState(
                leftMatched = true,
                rightMatched = true,
                bothConfirmed = true
            )
        }

        // Strict wrong-note check via 4096-point FFT: only when a loud, steady non-target key is played
        var wrongNote: DetectedNote? = null
        val wrongRmsGate = maxOf(rmsThreshold * 1.35f, noiseFloorRms * 2.8f)
        if (!leftPresent && !rightPresent && rms >= wrongRmsGate) {
            val detectedWrongMidi = findDominantWrongNoteMidi(
                samples = samples,
                validMidiRange = validMidiRange,
                leftMidi = leftMidi,
                rightMidi = rightMidi,
                leftScore = leftScore,
                rightScore = rightScore,
                rmsThreshold = rmsThreshold
            )
            if (detectedWrongMidi != null && detectedWrongMidi != lastReportedWrongMidi) {
                if (wrongCandidateMidi == detectedWrongMidi) {
                    wrongCandidateFrames++
                } else {
                    wrongCandidateMidi = detectedWrongMidi
                    wrongCandidateFrames = 1
                }
                if (wrongCandidateFrames >= wrongNoteStableFrames) {
                    lastReportedWrongMidi = detectedWrongMidi
                    clearWrongTracking()
                    wrongNote = DetectedNote(
                        midiNumber = detectedWrongMidi,
                        frequencyHz = midiToFreq(detectedWrongMidi),
                        centsOffset = 0f,
                        confidence = 0.94f
                    )
                }
            } else {
                clearWrongTracking()
            }
        } else {
            clearWrongTracking()
        }

        return TwoHandDetectionState(
            leftMatched = leftMatched,
            rightMatched = rightMatched,
            bothConfirmed = false,
            wrongDetectedNote = wrongNote
        )
    }

    private fun expireStaleMatches(nowMs: Long) {
        if (leftMatched && (nowMs - leftLastSeenMs) > pairHoldGraceMs) {
            leftMatched = false
            leftStableFrames = 0
        }
        if (rightMatched && (nowMs - rightLastSeenMs) > pairHoldGraceMs) {
            rightMatched = false
            rightStableFrames = 0
        }
    }

    private fun isTargetPresent(
        midi: Int,
        freq: Float,
        m1: Float,
        m2: Float,
        score: Float,
        baselineScore: Float,
        baselineM1: Float,
        otherTargetMidi: Int,
        rmsThreshold: Float
    ): Boolean {
        // 1. Strict fundamental presence (prevents single bass note harmonics from validating upper note!)
        val minFundamental = if (freq < 210f) {
            maxOf(0.010f, rmsThreshold * 0.25f)
        } else {
            maxOf(0.013f, rmsThreshold * 0.30f)
        }
        if (m1 < minFundamental) return false

        // On a perfect 5th (e.g. Fa3 + Do4), 3*f_left coincides with 2*f_right, boosting m2(right).
        // On an exact octave (e.g. Do3 + Do4 in a real sheet music score), 1*f_right coincides with 2*f_left,
        // boosting m2(left), so relax m1/m2 for the lower octave and check upper-octave energy vs 3*f_left.
        val isUpperFifthOfOther = (midi - otherTargetMidi == 7)
        val isLowerOctaveOfOther = (otherTargetMidi - midi == 12)
        val isUpperOctaveOfOther = (midi - otherTargetMidi == 12)
        val minM1ToM2 = when {
            isLowerOctaveOfOther -> 0.10f
            isUpperFifthOfOther -> 0.16f
            freq < 210f -> 0.20f
            else -> 0.26f
        }
        if (m2 > 0f && m1 < m2 * minM1ToM2) return false
        if (isUpperOctaveOfOther) {
            val lowerThirdHarmonic = goertzelMagnitude(freq * 1.5f)
            if (lowerThirdHarmonic > 0f && m1 < lowerThirdHarmonic * 1.50f) return false
        }

        // Fundamental must also rise above decaying baseline from previous pair
        if (m1 < baselineM1 * 1.8f + 0.005f) return false

        // 2. Reject octave-DOWN (unless the sub-octave is near the other target or a held previous key,
        //    e.g. Fa3+Mi4 major 7th where Mi3 is 1 semitone from Fa3 and catches Hann main-lobe leakage)
        val subOctaveMidi = midi - 12
        val subNearOtherOrPrev = abs(subOctaveMidi - otherTargetMidi) <= 1 ||
            (prevLeftMidi != null && abs(subOctaveMidi - prevLeftMidi!!) <= 1) ||
            (prevRightMidi != null && abs(subOctaveMidi - prevRightMidi!!) <= 1)
        if (!subNearOtherOrPrev && freq / 2f >= 80f) {
            val subM1 = goertzelMagnitude(freq / 2f)
            val subM3 = goertzelMagnitude(freq * 1.5f)
            if (subM1 > m1 * 0.42f || (subM1 > m1 * 0.28f && subM3 > m1 * 0.20f)) {
                return false
            }
        }

        // Reject 12th-DOWN (unless near the other target or a held previous key)
        val subTwelfthMidi = midi - 19
        val sub12NearOtherOrPrev = abs(subTwelfthMidi - otherTargetMidi) <= 1 ||
            (prevLeftMidi != null && abs(subTwelfthMidi - prevLeftMidi!!) <= 1) ||
            (prevRightMidi != null && abs(subTwelfthMidi - prevRightMidi!!) <= 1)
        if (!sub12NearOtherOrPrev && freq / 3f >= 80f) {
            val sub12M1 = goertzelMagnitude(freq / 3f)
            val sub12M2 = goertzelMagnitude((freq * 2f) / 3f)
            if (sub12M1 > m1 * 0.45f && sub12M2 > m1 * 0.35f) {
                return false
            }
        }

        // 3. Minimum harmonic strength + onset above baseline
        val minTargetScore = maxOf(0.011f, rmsThreshold * 0.28f)
        if (score < minTargetScore) return false
        if (score < maxOf(baselineScore * 1.9f + 0.005f, minTargetScore)) return false

        // 4. Sideband purity check (rejects broadband noise & breathy speech)
        val sidebandFloor = sidebandFloorForFreq(freq)
        if (sidebandFloor > 0f && score < sidebandFloor * 2.3f) return false

        // 5. Must clearly beat adjacent non-target semitone neighbors
        //    Skip neighbors that coincide with the other target's or previous keys' harmonics/sub-harmonics
        //    (e.g. on Fa3+Mi4, neighbor Mi3 has its 2nd & 4th harmonics directly on Mi4!)
        for (delta in intArrayOf(-2, -1, 1, 2)) {
            val neighborMidi = midi + delta
            if (neighborMidi == otherTargetMidi ||
                neighborMidi == otherTargetMidi + 12 ||
                neighborMidi == otherTargetMidi - 12 ||
                neighborMidi == otherTargetMidi - 19 ||
                neighborMidi == prevLeftMidi ||
                neighborMidi == prevRightMidi ||
                (prevLeftMidi != null && (neighborMidi == prevLeftMidi!! + 12 || neighborMidi == prevLeftMidi!! - 12)) ||
                (prevRightMidi != null && (neighborMidi == prevRightMidi!! + 12 || neighborMidi == prevRightMidi!! - 12))
            ) {
                continue
            }
            val neighborScore = harmonicScoreForMidi(neighborMidi)
            if (score < neighborScore * 1.45f) return false
        }

        return true
    }

    private fun findDominantWrongNoteMidi(
        samples: FloatArray,
        validMidiRange: IntRange,
        leftMidi: Int,
        rightMidi: Int,
        leftScore: Float,
        rightScore: Float,
        rmsThreshold: Float
    ): Int? {
        fft.computeMagnitudeSpectrum(samples, fftMagnitudes)

        var bestMidi = -1
        var bestScore = 0f
        val minWrongScore = maxOf(0.022f, rmsThreshold * 0.48f)

        for (midi in validMidiRange) {
            if (isExcludedFromWrongNote(midi, leftMidi, rightMidi)) continue
            val f = midiToFreq(midi)
            val m1 = fft.peakMagnitudeNear(f, fftMagnitudes, sampleRate)
            if (m1 < minWrongScore * 0.65f) continue
            val m2 = fft.peakMagnitudeNear(f * 2f, fftMagnitudes, sampleRate)
            if (m2 > 0f && m1 < m2 * 0.28f) continue
            val m3 = fft.peakMagnitudeNear(f * 3f, fftMagnitudes, sampleRate)
            val m4 = fft.peakMagnitudeNear(f * 4f, fftMagnitudes, sampleRate)
            val score = combineHarmonics(f, m1, m2, m3, m4)
            if (score > bestScore) {
                bestScore = score
                bestMidi = midi
            }
        }

        if (bestMidi < 0 || bestScore < minWrongScore) return null
        if (bestScore < maxOf(leftScore, rightScore) * 1.45f) return null

        // Verify exact Goertzel fundamental & sidebands + local peak + no sub-octave on the winning wrong candidate
        val f = midiToFreq(bestMidi)
        val exactM1 = goertzelMagnitude(f)
        val exactM2 = goertzelMagnitude(f * 2f)
        val exactM3 = goertzelMagnitude(f * 3f)
        val exactM4 = goertzelMagnitude(f * 4f)
        val exactScore = combineHarmonics(f, exactM1, exactM2, exactM3, exactM4)
        if (exactM1 < minWrongScore * 0.60f || exactScore < minWrongScore) return null
        if (exactM2 > 0f && exactM1 < exactM2 * 0.28f) return null

        // Candidate fundamental must be a true local peak vs +/-1 semitone neighbors
        // (blocks Hann-window leakage phantoms adjacent to ringing target/previous keys!)
        val lowerNeighborM1 = goertzelMagnitude(midiToFreq(bestMidi - 1))
        val upperNeighborM1 = goertzelMagnitude(midiToFreq(bestMidi + 1))
        if (exactM1 < maxOf(lowerNeighborM1, upperNeighborM1) * 1.20f) return null

        if (f / 2f >= 80f) {
            val subM1 = goertzelMagnitude(f / 2f)
            if (subM1 > exactM1 * 0.45f) return null
        }
        val sideband = sidebandFloorForFreq(f)
        if (sideband > 0f && exactScore < sideband * 2.8f) return null

        return bestMidi
    }

    private fun isExcludedFromWrongNote(midi: Int, leftMidi: Int, rightMidi: Int): Boolean {
        if (midi == leftMidi || midi == rightMidi) return true
        // Ignore ringing overtones of either target or held previous keys
        if (midi == leftMidi + 12 || midi == rightMidi + 12) return true
        if (midi == leftMidi + 19 || midi == rightMidi + 19) return true
        if (prevLeftMidi != null && (midi == prevLeftMidi || midi == prevLeftMidi!! + 12)) return true
        if (prevRightMidi != null && (midi == prevRightMidi || midi == prevRightMidi!! + 12)) return true
        return false
    }

    private fun clearMatchState() {
        leftStableFrames = 0
        rightStableFrames = 0
        leftMatched = false
        rightMatched = false
        leftLastSeenMs = -10_000L
        rightLastSeenMs = -10_000L
    }

    private fun clearWrongTracking() {
        wrongCandidateMidi = null
        wrongCandidateFrames = 0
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
    ): Float = if (fundamentalHz < 210f) {
        m1 * 0.10f + m2 * 0.42f + m3 * 0.33f + m4 * 0.15f
    } else {
        m1 * 0.24f + m2 * 0.36f + m3 * 0.27f + m4 * 0.13f
    }

    private fun sidebandFloorForFreq(fundamentalHz: Float): Float {
        fun harmonicSideband(hFreq: Float): Float {
            val delta = maxOf(hFreq * 0.028f, 24f)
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
