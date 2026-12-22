package com.pianonotes.audio

import com.pianonotes.model.DetectedNote
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Target specification for one playable step in a sheet music piece (1 note or 2 simultaneous notes).
 */
data class ScoreTargetSpec(
    val leftMidi: Int? = null,
    val rightMidi: Int? = null
) {
    val isTwoHand: Boolean get() = leftMidi != null && rightMidi != null
    val allMidis: Set<Int> get() = listOfNotNull(leftMidi, rightMidi).toSet()
}

enum class FastScoreOutcome {
    NONE,
    CURRENT_CONFIRMED,
    LOOKAHEAD_CONFIRMED,
    WRONG_NOTE_ADVANCE
}

data class FastScoreResult(
    val outcome: FastScoreOutcome = FastScoreOutcome.NONE,
    val leftMatched: Boolean = false,
    val rightMatched: Boolean = false,
    val wrongDetectedNote: DetectedNote? = null
)

/**
 * Ultra-low-latency sheet-music follower designed specifically for brisk eighth-note / melody
 * playback on modest tablet CPUs (e.g. Amazon Fire) without running YIN:
 *
 * 1. Short 2048-sample Hann window (~46 ms, center peak at just 23 ms) for notes >= 190 Hz
 *    (all Treble notes + upper Bass), falling back to 4096 samples only for deep Bass (< 190 Hz).
 * 2. Zero refractory delay on genuinely new pitches (confirms in 2 hops ~23–35 ms!) while
 *    excluding ALL recently ringing notes from BOTH hands so fast runs like `Sol4 -> La4 -> Sol4 -> Fa4`
 *    never self-block on adjacent semitones.
 * 3. Damper-dip re-attack tracking for fast repeated (`Do4 -> Do4`) and fast-returning (`Sol4 -> La4 -> Sol4`)
 *    notes so acoustic piano sustain never double-triggers nor stalls the child.
 * 4. Configurable Strict vs Tolerant modes:
 *    - `STRICT`: never skips a step; pauses and reports any wrong note until corrected.
 *    - `TOLERANT`: enables `+1` look-ahead recovery AND non-cascading wrong-note auto-advance
 *      ([FastScoreOutcome.WRONG_NOTE_ADVANCE]) so the score keeps flowing while marking mistakes in red.
 */
class FastScoreDetector(
    private val sampleRate: Int = 44100,
    private val requiredCurrentFrames: Int = 2,
    private val requiredLookaheadFrames: Int = 2,
    private val pairHoldGraceMs: Long = 520L,
    private val strictWrongDelayMs: Long = 160L,
    private val tolerantWrongDelayMs: Long = 100L
) {
    private val hann2048 = FloatArray(2048) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / 2047.0))).toFloat()
    }
    private val hann4096 = FloatArray(4096) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / 4095.0))).toFloat()
    }
    private val windowed2048 = FloatArray(2048)
    private val windowed4096 = FloatArray(4096)
    private var windowed4096PreparedForFrame = false

    private val fft = Fft4096()
    private val fftMagnitudes = FloatArray(fft.halfSize)

    private var currentTarget: ScoreTargetSpec? = null
    private var nextTarget: ScoreTargetSpec? = null
    private var ringingMidis: Set<Int> = emptySet()
    private var stepArmedAtMs: Long = 0L

    private class PitchTracker {
        var midi: Int = -1
        var isRingingAtArm: Boolean = false
        var refractoryUntilMs: Long = 0L
        var baselineScore: Float = 0f
        var baselineM1: Float = 0f
        var baselineCollected: Int = 0
        var minScoreSinceArm: Float = Float.MAX_VALUE
        var minM1SinceArm: Float = Float.MAX_VALUE
        var stableFrames: Int = 0
        var matched: Boolean = false
        var lastSeenMs: Long = -10_000L

        fun arm(targetMidi: Int, isRinging: Boolean, nowMs: Long, ringingRefractoryMs: Long) {
            midi = targetMidi
            isRingingAtArm = isRinging
            refractoryUntilMs = if (isRinging) nowMs + ringingRefractoryMs else nowMs
            baselineScore = 0f
            baselineM1 = 0f
            baselineCollected = 0
            minScoreSinceArm = Float.MAX_VALUE
            minM1SinceArm = Float.MAX_VALUE
            stableFrames = 0
            matched = false
            lastSeenMs = -10_000L
        }

        fun clear() {
            midi = -1
            isRingingAtArm = false
            refractoryUntilMs = 0L
            baselineScore = 0f
            baselineM1 = 0f
            baselineCollected = 0
            minScoreSinceArm = Float.MAX_VALUE
            minM1SinceArm = Float.MAX_VALUE
            stableFrames = 0
            matched = false
            lastSeenMs = -10_000L
        }
    }

    private val curLeft = PitchTracker()
    private val curRight = PitchTracker()
    private val nextLeft = PitchTracker()
    private val nextRight = PitchTracker()

    private var noiseFloorRms: Float = 0.012f
    private var wrongCandidateMidi: Int? = null
    private var wrongCandidateFrames: Int = 0
    private var lastReportedWrongMidi: Int? = null
    private var wrongSilentFrames: Int = 0

    fun reset() {
        currentTarget = null
        nextTarget = null
        ringingMidis = emptySet()
        stepArmedAtMs = 0L
        curLeft.clear()
        curRight.clear()
        nextLeft.clear()
        nextRight.clear()
        noiseFloorRms = 0.012f
        clearWrongTracking()
        lastReportedWrongMidi = null
        wrongSilentFrames = 0
    }

    /**
     * Arms the detector for [current] step and optional `+1` look-ahead [next] step.
     * [recentlyRingingMidis] should include recently struck pitches from BOTH hands (and any
     * wrong note that just triggered an advance in Tolerant mode so holding it never cascades).
     */
    fun armStep(
        current: ScoreTargetSpec,
        next: ScoreTargetSpec?,
        recentlyRingingMidis: Set<Int>,
        nowMs: Long
    ) {
        currentTarget = current
        nextTarget = next
        ringingMidis = recentlyRingingMidis
        stepArmedAtMs = nowMs

        if (current.leftMidi != null) {
            curLeft.arm(
                targetMidi = current.leftMidi,
                isRinging = current.leftMidi in recentlyRingingMidis,
                nowMs = nowMs,
                ringingRefractoryMs = 65L
            )
        } else {
            curLeft.clear()
        }

        if (current.rightMidi != null) {
            curRight.arm(
                targetMidi = current.rightMidi,
                isRinging = current.rightMidi in recentlyRingingMidis,
                nowMs = nowMs,
                ringingRefractoryMs = 65L
            )
        } else {
            curRight.clear()
        }

        // Only enable +1 look-ahead if next step has at least one pitch distinct from current step
        val curMidis = current.allMidis
        if (next != null && next.allMidis.isNotEmpty() && next.allMidis != curMidis) {
            if (next.leftMidi != null) {
                nextLeft.arm(
                    targetMidi = next.leftMidi,
                    isRinging = next.leftMidi in recentlyRingingMidis || next.leftMidi in curMidis,
                    nowMs = nowMs,
                    ringingRefractoryMs = 85L
                )
            } else {
                nextLeft.clear()
            }
            if (next.rightMidi != null) {
                nextRight.arm(
                    targetMidi = next.rightMidi,
                    isRinging = next.rightMidi in recentlyRingingMidis || next.rightMidi in curMidis,
                    nowMs = nowMs,
                    ringingRefractoryMs = 85L
                )
            } else {
                nextRight.clear()
            }
        } else {
            nextLeft.clear()
            nextRight.clear()
        }

        clearWrongTracking()
        lastReportedWrongMidi = null
    }

    fun processBuffer(
        samples4096: FloatArray,
        rms2048: Float,
        nowMs: Long,
        rmsThreshold: Float,
        playMode: com.pianonotes.model.ScorePlayMode = com.pianonotes.model.ScorePlayMode.TOLERANT,
        validMidiRange: IntRange = 45..78
    ): FastScoreResult {
        val current = currentTarget ?: return FastScoreResult()
        if (samples4096.size < 4096) return FastScoreResult()

        // Adaptive ambient noise floor tracking
        if (rms2048 < rmsThreshold) {
            val alpha = if (rms2048 < noiseFloorRms) 0.15f else 0.04f
            noiseFloorRms = (noiseFloorRms * (1f - alpha) + rms2048 * alpha).coerceIn(0.004f, 0.08f)
        }

        prepareWindow2048(samples4096)
        windowed4096PreparedForFrame = false

        val effectiveGate = maxOf(rmsThreshold * 0.85f, noiseFloorRms * 1.9f)
        val isQuiet = rms2048 < effectiveGate

        // Always update ringing baselines even during quiet frames so re-attack dips are captured
        val curLeftPresent = if (current.leftMidi != null) {
            evaluateTracker(
                tracker = curLeft,
                samples4096 = samples4096,
                nowMs = nowMs,
                rmsThreshold = rmsThreshold,
                isQuiet = isQuiet,
                otherTargetMidi = current.rightMidi,
                isLookahead = false
            )
        } else {
            false
        }
        val curRightPresent = if (current.rightMidi != null) {
            evaluateTracker(
                tracker = curRight,
                samples4096 = samples4096,
                nowMs = nowMs,
                rmsThreshold = rmsThreshold,
                isQuiet = isQuiet,
                otherTargetMidi = current.leftMidi,
                isLookahead = false
            )
        } else {
            false
        }

        // Update current-step stable counters & grace latches
        if (current.leftMidi != null) {
            if (curLeftPresent) {
                curLeft.stableFrames++
                if (curLeft.stableFrames >= requiredCurrentFrames) {
                    curLeft.matched = true
                    curLeft.lastSeenMs = nowMs
                } else if (curLeft.matched) {
                    curLeft.lastSeenMs = nowMs
                }
            } else {
                curLeft.stableFrames = 0
                if (curLeft.matched && (nowMs - curLeft.lastSeenMs) > pairHoldGraceMs) {
                    curLeft.matched = false
                }
            }
        }
        if (current.rightMidi != null) {
            if (curRightPresent) {
                curRight.stableFrames++
                if (curRight.stableFrames >= requiredCurrentFrames) {
                    curRight.matched = true
                    curRight.lastSeenMs = nowMs
                } else if (curRight.matched) {
                    curRight.lastSeenMs = nowMs
                }
            } else {
                curRight.stableFrames = 0
                if (curRight.matched && (nowMs - curRight.lastSeenMs) > pairHoldGraceMs) {
                    curRight.matched = false
                }
            }
        }

        val leftDone = current.leftMidi == null || curLeft.matched
        val rightDone = current.rightMidi == null || curRight.matched
        if (leftDone && rightDone) {
            clearWrongTracking()
            return FastScoreResult(
                outcome = FastScoreOutcome.CURRENT_CONFIRMED,
                leftMatched = current.leftMidi != null,
                rightMatched = current.rightMidi != null
            )
        }

        val isTolerant = playMode == com.pianonotes.model.ScorePlayMode.TOLERANT

        // Tolerant +1 look-ahead: only active in TOLERANT mode!
        // Note: on a 2-hand current step where 1 hand was missed, still allow look-ahead on the next step
        // once a distinct next-step pitch sounds cleanly!
        val next = nextTarget
        val curActivelyProgressing = if (current.isTwoHand) {
            curLeftPresent && curRightPresent
        } else {
            curLeftPresent || curRightPresent
        }
        if (isTolerant && next != null && (nextLeft.midi >= 0 || nextRight.midi >= 0) && !curActivelyProgressing) {
            val nextLeftPresent = if (nextLeft.midi >= 0) {
                evaluateTracker(
                    tracker = nextLeft,
                    samples4096 = samples4096,
                    nowMs = nowMs,
                    rmsThreshold = rmsThreshold,
                    isQuiet = isQuiet,
                    otherTargetMidi = next.rightMidi,
                    isLookahead = true
                )
            } else {
                false
            }
            val nextRightPresent = if (nextRight.midi >= 0) {
                evaluateTracker(
                    tracker = nextRight,
                    samples4096 = samples4096,
                    nowMs = nowMs,
                    rmsThreshold = rmsThreshold,
                    isQuiet = isQuiet,
                    otherTargetMidi = next.leftMidi,
                    isLookahead = true
                )
            } else {
                false
            }

            if (nowMs - stepArmedAtMs >= 80L) {
                if (nextLeft.midi >= 0) {
                    if (nextLeftPresent) {
                        nextLeft.stableFrames++
                        if (nextLeft.stableFrames >= requiredLookaheadFrames) {
                            nextLeft.matched = true
                            nextLeft.lastSeenMs = nowMs
                        }
                    } else {
                        nextLeft.stableFrames = 0
                        if (nextLeft.matched && (nowMs - nextLeft.lastSeenMs) > pairHoldGraceMs) {
                            nextLeft.matched = false
                        }
                    }
                }
                if (nextRight.midi >= 0) {
                    if (nextRightPresent) {
                        nextRight.stableFrames++
                        if (nextRight.stableFrames >= requiredLookaheadFrames) {
                            nextRight.matched = true
                            nextRight.lastSeenMs = nowMs
                        }
                    } else {
                        nextRight.stableFrames = 0
                        if (nextRight.matched && (nowMs - nextRight.lastSeenMs) > pairHoldGraceMs) {
                            nextRight.matched = false
                        }
                    }
                }

                val nextLeftDone = nextLeft.midi < 0 || nextLeft.matched
                val nextRightDone = nextRight.midi < 0 || nextRight.matched
                if (nextLeftDone && nextRightDone) {
                    clearWrongTracking()
                    return FastScoreResult(
                        outcome = FastScoreOutcome.LOOKAHEAD_CONFIRMED,
                        leftMatched = false,
                        rightMatched = false
                    )
                }
            }
        }

        if (isQuiet) {
            clearWrongTracking()
            wrongSilentFrames++
            if (wrongSilentFrames >= 8) lastReportedWrongMidi = null
            return FastScoreResult(
                outcome = FastScoreOutcome.NONE,
                leftMatched = curLeft.matched,
                rightMatched = curRight.matched
            )
        }
        wrongSilentFrames = 0

        // Wrong-note detection:
        // - In STRICT mode: pauses on the current step and reports wrongDetectedNote so the child corrects it.
        // - In TOLERANT mode: confirms a clear fresh wrong key (not current, not next, not ringing) and returns
        //   WRONG_NOTE_ADVANCE so the UI marks the step RED and immediately moves forward without blocking!
        var wrongNote: DetectedNote? = null
        val minWrongDelay = if (isTolerant) tolerantWrongDelayMs else strictWrongDelayMs
        val requiredWrongFrames = if (isTolerant) 4 else 5
        val wrongGate = maxOf(rmsThreshold * 1.35f, noiseFloorRms * 2.8f)

        if (!curLeftPresent && !curRightPresent &&
            nextLeft.stableFrames == 0 && nextRight.stableFrames == 0 &&
            (nowMs - stepArmedAtMs) >= minWrongDelay &&
            rms2048 >= wrongGate
        ) {
            val detectedWrongMidi = findDominantWrongMidi(
                samples4096 = samples4096,
                validMidiRange = validMidiRange,
                current = current,
                next = if (isTolerant) next else null,
                rmsThreshold = rmsThreshold
            )
            if (detectedWrongMidi != null && detectedWrongMidi != lastReportedWrongMidi) {
                if (wrongCandidateMidi == detectedWrongMidi) {
                    wrongCandidateFrames++
                } else {
                    wrongCandidateMidi = detectedWrongMidi
                    wrongCandidateFrames = 1
                }
                if (wrongCandidateFrames >= requiredWrongFrames) {
                    lastReportedWrongMidi = detectedWrongMidi
                    clearWrongTracking()
                    wrongNote = DetectedNote(
                        midiNumber = detectedWrongMidi,
                        frequencyHz = midiToFreq(detectedWrongMidi),
                        centsOffset = 0f,
                        confidence = 0.94f
                    )
                    if (isTolerant) {
                        return FastScoreResult(
                            outcome = FastScoreOutcome.WRONG_NOTE_ADVANCE,
                            leftMatched = false,
                            rightMatched = false,
                            wrongDetectedNote = wrongNote
                        )
                    }
                }
            } else {
                clearWrongTracking()
            }
        } else {
            clearWrongTracking()
        }

        return FastScoreResult(
            outcome = FastScoreOutcome.NONE,
            leftMatched = curLeft.matched,
            rightMatched = curRight.matched,
            wrongDetectedNote = wrongNote
        )
    }

    private fun evaluateTracker(
        tracker: PitchTracker,
        samples4096: FloatArray,
        nowMs: Long,
        rmsThreshold: Float,
        isQuiet: Boolean,
        otherTargetMidi: Int?,
        isLookahead: Boolean
    ): Boolean {
        val midi = tracker.midi
        val freq = midiToFreq(midi)
        val use4096 = freq < 190f
        if (use4096) ensureWindow4096(samples4096)

        val m1 = goertzel(freq, use4096)
        val m2 = goertzel(freq * 2f, use4096)
        val m3 = goertzel(freq * 3f, use4096)
        val m4 = goertzel(freq * 4f, use4096)
        val score = combineHarmonics(freq, m1, m2, m3, m4)

        // For ringing/repeated notes, capture initial energy during brief refractory window so we detect a real dip + re-attack
        if (tracker.isRingingAtArm) {
            if (nowMs < tracker.refractoryUntilMs || tracker.baselineCollected < 2) {
                tracker.baselineScore = if (tracker.baselineCollected == 0) score else maxOf(tracker.baselineScore, score)
                tracker.baselineM1 = if (tracker.baselineCollected == 0) m1 else maxOf(tracker.baselineM1, m1)
                tracker.minScoreSinceArm = minOf(tracker.minScoreSinceArm, score)
                tracker.minM1SinceArm = minOf(tracker.minM1SinceArm, m1)
                tracker.baselineCollected++
                return false
            }
            if (score < tracker.baselineScore) tracker.baselineScore = tracker.baselineScore * 0.85f + score * 0.15f
            if (m1 < tracker.baselineM1) tracker.baselineM1 = tracker.baselineM1 * 0.85f + m1 * 0.15f
            if (score < tracker.minScoreSinceArm) tracker.minScoreSinceArm = score
            if (m1 < tracker.minM1SinceArm) tracker.minM1SinceArm = m1
        }

        if (isQuiet) return false

        // 1. Fundamental strength check (blocks octave-UP & 12th-UP)
        val minFundamental = when {
            isLookahead -> maxOf(0.016f, rmsThreshold * 0.36f)
            freq < 210f -> maxOf(0.010f, rmsThreshold * 0.25f)
            else -> maxOf(0.012f, rmsThreshold * 0.28f)
        }
        if (m1 < minFundamental) return false

        val isUpperFifth = otherTargetMidi != null && (midi - otherTargetMidi == 7)
        val isLowerOctave = otherTargetMidi != null && (otherTargetMidi - midi == 12)
        val isUpperOctave = otherTargetMidi != null && (midi - otherTargetMidi == 12)
        val minM1ToM2 = when {
            isLowerOctave -> 0.10f
            isUpperFifth -> 0.16f
            freq < 210f -> 0.20f
            else -> 0.25f
        }
        if (m2 > 0f && m1 < m2 * minM1ToM2) return false
        if (isUpperOctave) {
            val lowerThird = goertzel(freq * 1.5f, use4096)
            if (lowerThird > 0f && m1 < lowerThird * 1.50f) return false
        }

        // 2. If pitch was already ringing at arm time (repeated Do4->Do4 or returning Sol4->La4->Sol4),
        //    require a genuine damper dip + fresh hammer re-attack!
        if (tracker.isRingingAtArm) {
            val riseScoreFactor = if (isLookahead) 1.42f else 1.32f
            val riseM1Factor = if (isLookahead) 1.35f else 1.25f
            val dippedScore = tracker.minScoreSinceArm < tracker.baselineScore * 0.88f
            val dippedM1 = tracker.minM1SinceArm < tracker.baselineM1 * 0.88f
            val reattacked = dippedScore && dippedM1 &&
                score >= tracker.minScoreSinceArm * riseScoreFactor + 0.005f &&
                m1 >= tracker.minM1SinceArm * riseM1Factor + 0.004f
            val clearedBaseline = score >= tracker.baselineScore * 1.85f + 0.006f &&
                m1 >= tracker.baselineM1 * 1.75f + 0.005f
            if (!reattacked && !clearedBaseline) return false
        }

        // 3. Reject octave-DOWN & 12th-DOWN (unless that sub-note is the other target or a ringing note)
        val subOctaveMidi = midi - 12
        val subOctaveAllowed = (otherTargetMidi != null && abs(subOctaveMidi - otherTargetMidi) <= 1) ||
            ringingMidis.any { abs(subOctaveMidi - it) <= 1 }
        if (!subOctaveAllowed && freq / 2f >= 80f) {
            val subM1 = goertzel(freq / 2f, use4096)
            val subM3 = goertzel(freq * 1.5f, use4096)
            if (subM1 > m1 * 0.42f || (subM1 > m1 * 0.28f && subM3 > m1 * 0.20f)) {
                return false
            }
        }
        val sub12Midi = midi - 19
        val sub12Allowed = (otherTargetMidi != null && abs(sub12Midi - otherTargetMidi) <= 1) ||
            ringingMidis.any { abs(sub12Midi - it) <= 1 }
        if (!sub12Allowed && freq / 3f >= 80f) {
            val sub12M1 = goertzel(freq / 3f, use4096)
            val sub12M2 = goertzel((freq * 2f) / 3f, use4096)
            if (sub12M1 > m1 * 0.45f && sub12M2 > m1 * 0.35f) {
                return false
            }
        }

        // 4. Minimum harmonic score & sideband purity (rejects broadband noise / speech)
        val minScore = if (isLookahead) maxOf(0.015f, rmsThreshold * 0.34f) else maxOf(0.011f, rmsThreshold * 0.28f)
        if (score < minScore) return false

        val sidebandFloor = sidebandFloorForFreq(freq, use4096)
        val sidebandRatio = if (isLookahead) 2.5f else 2.2f
        if (sidebandFloor > 0f && score < sidebandFloor * sidebandRatio) return false

        // 5. Beat non-ringing adjacent semitone neighbors (exclude BOTH hands' ringing notes & their octaves!)
        val neighborRatio = if (isLookahead) 1.48f else 1.32f
        for (delta in intArrayOf(-2, -1, 1, 2)) {
            val neighborMidi = midi + delta
            if (isNeighborExcluded(neighborMidi, otherTargetMidi)) continue
            val nf = midiToFreq(neighborMidi)
            val nScore = combineHarmonics(
                nf,
                goertzel(nf, use4096),
                goertzel(nf * 2f, use4096),
                goertzel(nf * 3f, use4096),
                goertzel(nf * 4f, use4096)
            )
            if (score < nScore * neighborRatio) return false
        }

        return true
    }

    private fun isNeighborExcluded(neighborMidi: Int, otherTargetMidi: Int?): Boolean {
        if (otherTargetMidi != null && (
                neighborMidi == otherTargetMidi ||
                    neighborMidi == otherTargetMidi + 12 ||
                    neighborMidi == otherTargetMidi - 12 ||
                    neighborMidi == otherTargetMidi - 19
                )
        ) {
            return true
        }
        for (r in ringingMidis) {
            if (neighborMidi == r || neighborMidi == r + 12 || neighborMidi == r - 12) {
                return true
            }
        }
        return false
    }

    private fun findDominantWrongMidi(
        samples4096: FloatArray,
        validMidiRange: IntRange,
        current: ScoreTargetSpec,
        next: ScoreTargetSpec?,
        rmsThreshold: Float
    ): Int? {
        ensureWindow4096(samples4096)
        fft.computeMagnitudeSpectrum(samples4096, fftMagnitudes)

        val excluded = buildSet {
            current.leftMidi?.let { add(it); add(it + 12); add(it + 19) }
            current.rightMidi?.let { add(it); add(it + 12); add(it + 19) }
            next?.leftMidi?.let { add(it) }
            next?.rightMidi?.let { add(it) }
            for (r in ringingMidis) {
                add(r); add(r + 12)
            }
        }

        var bestMidi = -1
        var bestScore = 0f
        val minWrongScore = maxOf(0.024f, rmsThreshold * 0.50f)

        for (midi in validMidiRange) {
            if (midi in excluded) continue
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

        val f = midiToFreq(bestMidi)
        val exactM1 = goertzel(f, use4096 = true)
        val exactM2 = goertzel(f * 2f, use4096 = true)
        val exactM3 = goertzel(f * 3f, use4096 = true)
        val exactM4 = goertzel(f * 4f, use4096 = true)
        val exactScore = combineHarmonics(f, exactM1, exactM2, exactM3, exactM4)
        if (exactM1 < minWrongScore * 0.60f || exactScore < minWrongScore) return null
        if (exactM2 > 0f && exactM1 < exactM2 * 0.28f) return null

        val lowerM1 = goertzel(midiToFreq(bestMidi - 1), use4096 = true)
        val upperM1 = goertzel(midiToFreq(bestMidi + 1), use4096 = true)
        if (exactM1 < maxOf(lowerM1, upperM1) * 1.20f) return null

        if (f / 2f >= 80f) {
            val subM1 = goertzel(f / 2f, use4096 = true)
            if (subM1 > exactM1 * 0.45f) return null
        }
        val sideband = sidebandFloorForFreq(f, use4096 = true)
        if (sideband > 0f && exactScore < sideband * 2.8f) return null

        return bestMidi
    }

    private fun clearWrongTracking() {
        wrongCandidateMidi = null
        wrongCandidateFrames = 0
    }

    private fun prepareWindow2048(samples4096: FloatArray) {
        val offset = samples4096.size - 2048
        var mean = 0.0
        for (i in 0 until 2048) mean += samples4096[offset + i]
        mean /= 2048.0
        for (i in 0 until 2048) {
            windowed2048[i] = ((samples4096[offset + i] - mean) * hann2048[i]).toFloat()
        }
    }

    private fun ensureWindow4096(samples4096: FloatArray) {
        if (windowed4096PreparedForFrame) return
        val offset = samples4096.size - 4096
        var mean = 0.0
        for (i in 0 until 4096) mean += samples4096[offset + i]
        mean /= 4096.0
        for (i in 0 until 4096) {
            windowed4096[i] = ((samples4096[offset + i] - mean) * hann4096[i]).toFloat()
        }
        windowed4096PreparedForFrame = true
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

    private fun sidebandFloorForFreq(fundamentalHz: Float, use4096: Boolean): Float {
        // For 2048 Hann window, main lobe is ~43 Hz wide -> sample >= 38 Hz away; for 4096, >= 24 Hz
        val minDelta = if (use4096) 24f else 38f
        fun harmonicSideband(hFreq: Float): Float {
            val delta = maxOf(hFreq * 0.032f, minDelta)
            val low = if (hFreq - delta > 40f) goertzel(hFreq - delta, use4096) else Float.MAX_VALUE
            val high = goertzel(hFreq + delta, use4096)
            return minOf(low, high)
        }
        val s1 = harmonicSideband(fundamentalHz)
        val s2 = harmonicSideband(fundamentalHz * 2f)
        val s3 = harmonicSideband(fundamentalHz * 3f)
        val s4 = harmonicSideband(fundamentalHz * 4f)
        return combineHarmonics(fundamentalHz, s1, s2, s3, s4)
    }

    private fun goertzel(targetFreqHz: Float, use4096: Boolean): Float {
        if (targetFreqHz <= 0f || targetFreqHz >= sampleRate * 0.45f) return 0f
        val buf = if (use4096) windowed4096 else windowed2048
        val n = buf.size
        val omega = (2.0 * PI * targetFreqHz) / sampleRate.toDouble()
        val coeff = 2.0 * cos(omega)
        var s0 = 0.0
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until n) {
            s0 = buf[i] + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val power = (s1 * s1 + s2 * s2 - coeff * s1 * s2).coerceAtLeast(0.0)
        return (sqrt(power) / (n * 0.25)).toFloat()
    }

    private fun midiToFreq(midi: Int): Float =
        (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
}
