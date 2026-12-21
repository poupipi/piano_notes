package com.pianonotes.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class AudioSourceVerdict {
    SILENCE,
    PIANO,
    VOICE_OR_NOISE
}

enum class AudioRejectionReason(val labelFr: String) {
    NONE(""),
    BELOW_NOISE_FLOOR("Sous le seuil"),
    NO_PERCUSSIVE_ONSET("Pas d'attaque piano"),
    UNSTABLE_PITCH("Hauteur instable (voix)"),
    HARMONIC_IMPURITY("Son bruité / voix"),
    TIMBRE_DRIFT("Formants mobiles (voix)"),
    SPEECH_BURST_CONTEXT("Souffle / consonne (voix)")
}

/**
 * Snapshot of the DSP classification for the current audio frame, used both to gate
 * note validation and to power the debug diagnostic indicator during real-world testing.
 */
data class TimbreAssessment(
    val verdict: AudioSourceVerdict = AudioSourceVerdict.SILENCE,
    val reason: AudioRejectionReason = AudioRejectionReason.NONE,
    val onsetSharpness: Float = 0f,
    val harmonicPurity: Float = 0f,
    val timbreStability: Float = 0f,
    val pitchJitterCents: Float = 0f,
    val highFreqRatio: Float = 0f,
    val speechContextActive: Boolean = false
)

/**
 * Acoustic-piano vs. human-speech DSP classifier running on overlapping 44.1 kHz mono PCM frames.
 *
 * Designed specifically for an acoustic piano (allowing slight detuning, bass inharmonicity,
 * soft pianissimo touches, and natural sustain) while rejecting spoken human voice nearby:
 * 1. Percussive hammer onset (11.6 ms hop-level envelope): piano strikes jump rapidly in 1-3 hops
 *    and then plateau or decay; spoken vowels swell slowly or follow noisy consonant bursts.
 * 2. Harmonic line purity (HNR / out-of-lobe sidebands): piano strings concentrate energy tightly
 *    around f, 2f, 3f, 4f; speech has breathiness and pitch-gliding spectral smear.
 * 3. Post-attack timbral stability (harmonic ratio cosine similarity): piano harmonic ratios
 *    remain nearly constant hop-to-hop after the brief hammer impact, whereas speech articulation
 *    shifts formants rapidly.
 * 4. Micro-pitch stability (cents spread over recent frames): acoustic piano strings vibrate at
 *    a rock-steady frequency (< 5 cents spread even if detuned by +25 cents), while spoken vowels
 *    drift continuously (prosody/intonation).
 * 5. Speech consonant/fricative context: detects sustained unvoiced high-frequency bursts
 *    (fricatives/sibilants) and tightens piano acceptance criteria while speech is active.
 */
class PianoTimbreValidator(
    private val sampleRate: Int = 44100,
    private val analysisWindowSize: Int = 2048,
    private val hopSize: Int = 512,
    private val minOnsetJumpRatio: Float = 1.75f,
    private val minHarmonicPurity: Float = 2.8f,
    private val minTimbreStability: Float = 0.90f,
    private val maxPitchJitterCents: Float = 11f,
    private val onsetValidityMs: Long = 280L
) {
    private val hannWindow = FloatArray(analysisWindowSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (analysisWindowSize - 1)))).toFloat()
    }
    private val windowed = FloatArray(analysisWindowSize)

    // Circular history of 512-sample (~11.6 ms) hop envelope metrics (last 16 hops ≈ 186 ms)
    private val historySize = 16
    private val hopRmsHistory = FloatArray(historySize)
    private val hopHighFreqHistory = FloatArray(historySize)
    private var hopWriteIndex = 0
    private var hopCount = 0

    // Percussive onset tracking
    private var lastPercussiveOnsetMs: Long = -10_000L
    private var lastOnsetSharpness: Float = 0f
    private var onsetPeakHopRms: Float = 0f

    // Recent speech-like unvoiced/fricative burst tracking
    private var consecutiveSpeechNoiseHops: Int = 0
    private var lastSpeechBurstMs: Long = -10_000L
    private var lastSpeechBurstPeakRms: Float = 0f

    // Sustained piano note latch (so holding a key in Calibration keeps reporting PIANO)
    private var latchedPianoMidi: Int? = null
    private var latchedSilentFrames: Int = 0

    // Per-candidate pitch & harmonic vector tracking across consecutive tonal frames
    private var trackedMidi: Int? = null
    private var trackedFrames: Int = 0
    private var trackedMinCents: Float = Float.MAX_VALUE
    private var trackedMaxCents: Float = -Float.MAX_VALUE
    private var prevHarmonicUnit = FloatArray(4)
    private var hasPrevHarmonicUnit: Boolean = false
    private var lastTimbreStability: Float = 1f

    fun reset() {
        hopRmsHistory.fill(0f)
        hopHighFreqHistory.fill(0f)
        hopWriteIndex = 0
        hopCount = 0
        lastPercussiveOnsetMs = -10_000L
        lastOnsetSharpness = 0f
        onsetPeakHopRms = 0f
        consecutiveSpeechNoiseHops = 0
        lastSpeechBurstMs = -10_000L
        lastSpeechBurstPeakRms = 0f
        latchedPianoMidi = null
        latchedSilentFrames = 0
        clearTrackedCandidate()
    }

    /**
     * Evaluates the latest audio buffer and pitch frame, returning an [AudioSourceVerdict]
     * plus detailed acoustic metrics for gating and debug display.
     *
     * @param samples Mono PCM buffer (at least [analysisWindowSize] samples, e.g. 2048 or 4096).
     * @param pitchFrame Latest YIN [PitchFrame] for the buffer.
     * @param nowMs Current monotonic timestamp in milliseconds.
     * @param rmsThreshold User-configured RMS gate.
     * @param noiseFloorRms Adaptive ambient noise floor tracked by [NoteStabilizer].
     * @param expectedMidi Optional target MIDI note (used when evaluating harmonic signature).
     */
    fun evaluate(
        samples: FloatArray,
        pitchFrame: PitchFrame,
        nowMs: Long,
        rmsThreshold: Float,
        noiseFloorRms: Float = 0.012f,
        expectedMidi: Int? = null
    ): TimbreAssessment {
        if (samples.size < analysisWindowSize) {
            return TimbreAssessment(verdict = AudioSourceVerdict.SILENCE)
        }

        // 1. Compute crisp 512-sample (~11.6 ms) hop metrics from the tail of the buffer
        val hopStart = samples.size - hopSize
        var hopMean = 0.0
        for (i in hopStart until samples.size) {
            hopMean += samples[i]
        }
        hopMean /= hopSize

        var hopEnergy = 0.0
        var diffEnergy = 0.0
        var zeroCrossings = 0
        var prevCentered = (samples[hopStart] - hopMean).toFloat()
        hopEnergy += prevCentered * prevCentered
        for (i in (hopStart + 1) until samples.size) {
            val v = (samples[i] - hopMean).toFloat()
            hopEnergy += v * v
            val d = v - prevCentered
            diffEnergy += d * d
            if ((v >= 0f && prevCentered < 0f) || (v < 0f && prevCentered >= 0f)) {
                zeroCrossings++
            }
            prevCentered = v
        }
        val hopRms = sqrt(hopEnergy / hopSize).toFloat()
        val diffRms = sqrt(diffEnergy / (hopSize - 1)).toFloat()
        val highFreqRatio = if (hopRms > 1e-5f) diffRms / hopRms else 0f
        val zcr = zeroCrossings.toFloat() / hopSize.toFloat()

        // Measure crisp 1-hop and 2-hop local attack jump (11.6 ms and 23.2 ms)
        val fallbackFloor = maxOf(noiseFloorRms, 0.004f)
        val oneHopAgo = recentHopRms(1, fallback = fallbackFloor)
        val twoHopAgo = recentHopRms(2, fallback = fallbackFloor)
        val threeHopAgo = recentHopRms(3, fallback = fallbackFloor)
        val fourHopAgo = recentHopRms(4, fallback = fallbackFloor)
        val jump1Hop = hopRms / maxOf(oneHopAgo, 0.004f)
        val jump2Hop = hopRms / maxOf(twoHopAgo, 0.004f)
        val jumpRatio = maxOf(jump1Hop, jump2Hop)

        // Detect a slow multi-hop vocal swell (climbing steadily over >= 4 consecutive hops = 46+ ms)
        val isMultiHopRamp = hopCount >= 4 &&
            hopRms > oneHopAgo * 1.08f &&
            oneHopAgo > twoHopAgo * 1.08f &&
            twoHopAgo > threeHopAgo * 1.08f &&
            threeHopAgo > fourHopAgo * 1.08f

        // Store hop into ring buffer
        hopRmsHistory[hopWriteIndex] = hopRms
        hopHighFreqHistory[hopWriteIndex] = highFreqRatio
        hopWriteIndex = (hopWriteIndex + 1) % historySize
        if (hopCount < historySize) hopCount++

        val effectiveGate = maxOf(rmsThreshold, noiseFloorRms * 2.0f)

        // Track speech-like aperiodic bursts (fricatives/sibilants/breathy consonants lasting >= 3 hops ~35 ms).
        // Evaluated strictly on 512-sample hop ZCR & high-frequency ratio (never 2048-sample YIN confidence,
        // which naturally lags on the very first 11.6 ms attack hop of a piano hammer strike).
        val isLoudAperiodicHop = hopRms >= effectiveGate * 0.65f &&
            (zcr > 0.16f || highFreqRatio > 0.62f)
        if (isLoudAperiodicHop) {
            consecutiveSpeechNoiseHops++
            if (consecutiveSpeechNoiseHops >= 3) {
                lastSpeechBurstMs = nowMs
                lastSpeechBurstPeakRms = maxOf(lastSpeechBurstPeakRms * 0.9f, hopRms)
            }
        } else {
            consecutiveSpeechNoiseHops = 0
            if (nowMs - lastSpeechBurstMs > 240L) {
                lastSpeechBurstPeakRms = 0f
            }
        }
        val speechContextActive = (nowMs - lastSpeechBurstMs) <= 220L

        // Detect percussive piano onset: sharp jump in 1-2 hops, not an unvoiced fricative burst or slow ramp
        val isCleanAttackHop = !isLoudAperiodicHop && !isMultiHopRamp && zcr <= 0.16f && highFreqRatio <= 0.60f
        val localPre = minOf(oneHopAgo, twoHopAgo)
        val absoluteRise = hopRms - localPre
        val hasSharpJump = jump1Hop >= 1.50f || (jump2Hop >= minOnsetJumpRatio && jump1Hop >= 1.15f)
        if (isCleanAttackHop &&
            hopRms >= effectiveGate * 0.72f &&
            hasSharpJump &&
            absoluteRise >= maxOf(0.010f, rmsThreshold * 0.24f)
        ) {
            lastPercussiveOnsetMs = nowMs
            lastOnsetSharpness = jumpRatio
            onsetPeakHopRms = hopRms
        } else if (hopRms > onsetPeakHopRms && (nowMs - lastPercussiveOnsetMs) <= 28L && !isMultiHopRamp) {
            // Allow hammer energy peak to settle within ~2 hops (~23 ms) after initial contact
            onsetPeakHopRms = hopRms
            lastOnsetSharpness = maxOf(lastOnsetSharpness, jumpRatio)
        }

        // Below gate -> silence
        if (pitchFrame.rms < effectiveGate * 0.85f && hopRms < effectiveGate * 0.85f) {
            clearTrackedCandidate()
            if (latchedPianoMidi != null) {
                latchedSilentFrames++
                if (latchedSilentFrames >= 8) {
                    latchedPianoMidi = null
                    latchedSilentFrames = 0
                    onsetPeakHopRms = 0f
                }
            }
            return TimbreAssessment(
                verdict = AudioSourceVerdict.SILENCE,
                reason = AudioRejectionReason.BELOW_NOISE_FLOOR,
                onsetSharpness = lastOnsetSharpness,
                highFreqRatio = highFreqRatio,
                speechContextActive = speechContextActive
            )
        }

        // Determine candidate pitch frequency for harmonic analysis
        val freqHz = pitchFrame.frequencyHz
        if (freqHz == null || pitchFrame.confidence < 0.78f) {
            clearTrackedCandidate()
            return TimbreAssessment(
                verdict = AudioSourceVerdict.VOICE_OR_NOISE,
                reason = if (speechContextActive || isLoudAperiodicHop) {
                    AudioRejectionReason.SPEECH_BURST_CONTEXT
                } else {
                    AudioRejectionReason.HARMONIC_IMPURITY
                },
                onsetSharpness = lastOnsetSharpness,
                highFreqRatio = highFreqRatio,
                speechContextActive = speechContextActive
            )
        }

        val exactMidi = 69.0 + 12.0 * (ln(freqHz.toDouble() / 440.0) / LN2)
        val midi = exactMidi.roundToInt()
        val cents = ((exactMidi - midi) * 100.0).toFloat()

        // 2. Harmonic purity & timbral vector on Hann-windowed analysis slice
        val offset = samples.size - analysisWindowSize
        var winMean = 0.0
        for (i in 0 until analysisWindowSize) {
            winMean += samples[offset + i]
        }
        winMean /= analysisWindowSize
        for (i in 0 until analysisWindowSize) {
            windowed[i] = ((samples[offset + i] - winMean) * hannWindow[i]).toFloat()
        }

        val m1 = goertzelMagnitude(freqHz)
        val m2 = goertzelMagnitude(freqHz * 2f)
        val m3 = goertzelMagnitude(freqHz * 3f)
        val m4 = goertzelMagnitude(freqHz * 4f)
        val harmonicScore = combineHarmonics(freqHz, m1, m2, m3, m4)
        val sidebandFloor = sidebandFloorForFreq(freqHz)
        val harmonicPurity = if (sidebandFloor > 1e-6f) {
            (harmonicScore / sidebandFloor).coerceAtMost(99f)
        } else {
            10f
        }

        // 3. Track pitch jitter & harmonic ratio stability across consecutive frames of this note
        val norm = sqrt((m1 * m1 + m2 * m2 + m3 * m3 + m4 * m4).toDouble()).toFloat()
        val currUnit = if (norm > 1e-6f) {
            floatArrayOf(m1 / norm, m2 / norm, m3 / norm, m4 / norm)
        } else {
            floatArrayOf(0f, 0f, 0f, 0f)
        }

        if (trackedMidi == midi) {
            trackedFrames++
            trackedMinCents = minOf(trackedMinCents, cents)
            trackedMaxCents = maxOf(trackedMaxCents, cents)
            if (hasPrevHarmonicUnit) {
                val dot = (currUnit[0] * prevHarmonicUnit[0] +
                    currUnit[1] * prevHarmonicUnit[1] +
                    currUnit[2] * prevHarmonicUnit[2] +
                    currUnit[3] * prevHarmonicUnit[3]).coerceIn(0f, 1f)
                // Ignore frame 2 where the brief hammer impact is still leaving the window
                lastTimbreStability = if (trackedFrames <= 2) {
                    maxOf(dot, 0.95f)
                } else {
                    lastTimbreStability * 0.45f + dot * 0.55f
                }
            }
            currUnit.copyInto(prevHarmonicUnit)
            hasPrevHarmonicUnit = true
        } else {
            trackedMidi = midi
            trackedFrames = 1
            trackedMinCents = cents
            trackedMaxCents = cents
            currUnit.copyInto(prevHarmonicUnit)
            hasPrevHarmonicUnit = true
            lastTimbreStability = 1f
        }

        val jitterCents = if (trackedFrames >= 2) {
            (trackedMaxCents - trackedMinCents).coerceAtLeast(0f)
        } else {
            0f
        }

        // Tighten slightly when spoken consonant noise was just detected nearby
        val requiredPurity = if (speechContextActive) minHarmonicPurity * 1.25f else minHarmonicPurity
        val allowedJitter = if (speechContextActive) maxPitchJitterCents * 0.85f else maxPitchJitterCents
        val requiredStability = if (speechContextActive) minOf(0.95f, minTimbreStability + 0.03f) else minTimbreStability

        // Check harmonic purity first
        if (harmonicPurity < requiredPurity) {
            return TimbreAssessment(
                verdict = AudioSourceVerdict.VOICE_OR_NOISE,
                reason = AudioRejectionReason.HARMONIC_IMPURITY,
                onsetSharpness = lastOnsetSharpness,
                harmonicPurity = harmonicPurity,
                timbreStability = lastTimbreStability,
                pitchJitterCents = jitterCents,
                highFreqRatio = highFreqRatio,
                speechContextActive = speechContextActive
            )
        }

        // Check micro-pitch stability (speech prosody / vibrato)
        if (trackedFrames >= 2 && jitterCents > allowedJitter) {
            return TimbreAssessment(
                verdict = AudioSourceVerdict.VOICE_OR_NOISE,
                reason = AudioRejectionReason.UNSTABLE_PITCH,
                onsetSharpness = lastOnsetSharpness,
                harmonicPurity = harmonicPurity,
                timbreStability = lastTimbreStability,
                pitchJitterCents = jitterCents,
                highFreqRatio = highFreqRatio,
                speechContextActive = speechContextActive
            )
        }

        // Check formant/timbre stability (speech articulation moves harmonic weights rapidly)
        if (trackedFrames >= 3 && lastTimbreStability < requiredStability) {
            return TimbreAssessment(
                verdict = AudioSourceVerdict.VOICE_OR_NOISE,
                reason = AudioRejectionReason.TIMBRE_DRIFT,
                onsetSharpness = lastOnsetSharpness,
                harmonicPurity = harmonicPurity,
                timbreStability = lastTimbreStability,
                pitchJitterCents = jitterCents,
                highFreqRatio = highFreqRatio,
                speechContextActive = speechContextActive
            )
        }

        // Check percussive onset OR sustained piano latch
        val hasRecentPercussiveOnset = (nowMs - lastPercussiveOnsetMs) <= onsetValidityMs
        val isSustainingLatchedPiano = latchedPianoMidi == midi &&
            pitchFrame.confidence >= 0.90f &&
            jitterCents <= allowedJitter
        // Reject a sound that keeps swelling strongly after its putative onset (characteristic of slow vowels)
        val isSlowVocalSwell = isMultiHopRamp || (
            hasRecentPercussiveOnset &&
                (nowMs - lastPercussiveOnsetMs) >= 35L &&
                onsetPeakHopRms > 0f &&
                hopRms > onsetPeakHopRms * 1.35f
            )

        // Right after a loud fricative consonant burst ("s"/"ch"/"f"), reject the following
        // vowel UNLESS a clearly stronger percussive piano strike cuts right over it.
        val blockedBySpeechSyllableContext = speechContextActive &&
            !isSustainingLatchedPiano &&
            !(hasRecentPercussiveOnset &&
                lastOnsetSharpness >= 2.2f &&
                onsetPeakHopRms > lastSpeechBurstPeakRms * 1.25f)

        if ((!hasRecentPercussiveOnset && !isSustainingLatchedPiano) ||
            isSlowVocalSwell ||
            blockedBySpeechSyllableContext
        ) {
            // Very clean, ultra-steady piano note starting right as recording began (before hop history filled)
            val warmupBypass = hopCount < 5 &&
                !isMultiHopRamp &&
                !speechContextActive &&
                pitchFrame.confidence >= 0.95f &&
                harmonicPurity >= minHarmonicPurity * 1.6f &&
                jitterCents <= 6f
            if (!warmupBypass) {
                return TimbreAssessment(
                    verdict = AudioSourceVerdict.VOICE_OR_NOISE,
                    reason = if (speechContextActive) {
                        AudioRejectionReason.SPEECH_BURST_CONTEXT
                    } else {
                        AudioRejectionReason.NO_PERCUSSIVE_ONSET
                    },
                    onsetSharpness = lastOnsetSharpness,
                    harmonicPurity = harmonicPurity,
                    timbreStability = lastTimbreStability,
                    pitchJitterCents = jitterCents,
                    highFreqRatio = highFreqRatio,
                    speechContextActive = speechContextActive
                )
            }
        }

        // Confirmed acoustic piano signature! Latch so holding the key in calibration stays green.
        if (trackedFrames >= 2 || expectedMidi == midi) {
            latchedPianoMidi = midi
            latchedSilentFrames = 0
        }

        return TimbreAssessment(
            verdict = AudioSourceVerdict.PIANO,
            reason = AudioRejectionReason.NONE,
            onsetSharpness = lastOnsetSharpness,
            harmonicPurity = harmonicPurity,
            timbreStability = lastTimbreStability,
            pitchJitterCents = jitterCents,
            highFreqRatio = highFreqRatio,
            speechContextActive = speechContextActive
        )
    }

    private fun clearTrackedCandidate() {
        trackedMidi = null
        trackedFrames = 0
        trackedMinCents = Float.MAX_VALUE
        trackedMaxCents = -Float.MAX_VALUE
        hasPrevHarmonicUnit = false
        lastTimbreStability = 1f
    }

    private fun recentHopRms(stepsBack: Int, fallback: Float): Float {
        if (hopCount < stepsBack) return fallback
        val idx = Math.floorMod(hopWriteIndex - stepsBack, historySize)
        return hopRmsHistory[idx]
    }

    private fun combineHarmonics(
        fundamentalHz: Float,
        m1: Float,
        m2: Float,
        m3: Float,
        m4: Float
    ): Float = if (fundamentalHz < 190f) {
        m1 * 0.10f + m2 * 0.42f + m3 * 0.33f + m4 * 0.15f
    } else {
        m1 * 0.28f + m2 * 0.35f + m3 * 0.25f + m4 * 0.12f
    }

    private fun sidebandFloorForFreq(fundamentalHz: Float): Float {
        fun harmonicSideband(hFreq: Float): Float {
            // Stay safely outside the 2048-sample Hann main lobe (~43 Hz half-width ~ 21.5 Hz)
            val delta = maxOf(hFreq * 0.035f, 30f)
            val low = if (hFreq - delta > 45f) goertzelMagnitude(hFreq - delta) else Float.MAX_VALUE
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
        for (i in 0 until analysisWindowSize) {
            s0 = windowed[i] + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val power = (s1 * s1 + s2 * s2 - coeff * s1 * s2).coerceAtLeast(0.0)
        return (sqrt(power) / (analysisWindowSize * 0.25)).toFloat()
    }

    companion object {
        private const val LN2 = 0.6931471805599453
    }
}
