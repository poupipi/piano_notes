package com.pianonotes.audio

import kotlin.math.PI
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
    val speechContextActive: Boolean = false,
    val hasRecentPercussiveOnset: Boolean = false
)

/**
 * Acoustic-piano vs. human-speech DSP classifier running on overlapping 44.1 kHz mono PCM frames.
 *
 * Tuned for a real acoustic piano recorded on a smartphone/tablet microphone (supporting
 * soundboard bloom of 30-60 ms on bass/tenor strings like Sol3, tablet mic low-end roll-off,
 * slight detuning, soft pianissimo touches, and natural unison string beating) while rejecting
 * spoken human voice nearby:
 * 1. Percussive hammer onset (11.6 ms hop-level envelope over 1-4 hops): acoustic piano notes
 *    jump decisively above pre-onset level and settle within ~65 ms; spoken vowels swell slowly
 *    over 70+ ms or follow noisy consonant bursts.
 * 2. Harmonic line purity on full 4096-sample Hann window (main lobe ±21.5 Hz, sidebands at
 *    >= 26 Hz so zero self-leakage): piano strings concentrate energy tightly on f..4f.
 * 3. Sliding-window micro-pitch stability (last 5 tonal frames): prevents a single noisy hammer
 *    attack frame from permanently poisoning jitter while still catching drifting speech prosody.
 * 4. Post-attack timbral stability (harmonic vector cosine similarity): rejects moving vocal formants.
 * 5. Speech fricative/consonant context: detects sustained unvoiced high-frequency bursts and
 *    rejects immediately following spoken vowels unless cut over by a strong piano strike.
 */
class PianoTimbreValidator(
    private val sampleRate: Int = 44100,
    private val analysisWindowSize: Int = 4096,
    private val hopSize: Int = 512,
    private val minOnsetJumpRatio: Float = 1.70f,
    private val minHarmonicPurity: Float = 2.4f,
    private val minTimbreStability: Float = 0.84f,
    private val maxPitchJitterCents: Float = 14f,
    private val onsetValidityMs: Long = 320L
) {
    private val hannWindow = FloatArray(analysisWindowSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (analysisWindowSize - 1)))).toFloat()
    }
    private val windowed = FloatArray(analysisWindowSize)

    // Circular history of 512-sample (~11.6 ms) hop envelope metrics (last 16 hops ≈ 186 ms)
    private val historySize = 16
    private val hopRmsHistory = FloatArray(historySize)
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

    // Sliding 5-frame window for pitch jitter (prevents a noisy frame-1 hammer transient from sticking!)
    private val centsWindowSize = 5
    private val centsWindow = FloatArray(centsWindowSize)
    private var centsWindowCount = 0
    private var centsWindowWriteIdx = 0

    // Per-candidate harmonic vector tracking across consecutive tonal frames
    private var trackedMidi: Int? = null
    private var trackedFrames: Int = 0
    private var prevHarmonicUnit = FloatArray(4)
    private var hasPrevHarmonicUnit: Boolean = false
    private var lastTimbreStability: Float = 1f

    fun reset() {
        hopRmsHistory.fill(0f)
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

        // Measure 1-to-4 hop local attack jump (11.6 ms .. 46.4 ms) to accommodate real
        // acoustic piano soundboard bloom (especially on bass/tenor strings like Sol3)
        val fallbackFloor = maxOf(noiseFloorRms, 0.004f)
        val h1 = recentHopRms(1, fallback = fallbackFloor)
        val h2 = recentHopRms(2, fallback = fallbackFloor)
        val h3 = recentHopRms(3, fallback = fallbackFloor)
        val h4 = recentHopRms(4, fallback = fallbackFloor)
        val h5 = recentHopRms(5, fallback = fallbackFloor)
        val h6 = recentHopRms(6, fallback = fallbackFloor)

        val localPre = minOf(h1, h2, h3, h4)
        val jump1Hop = hopRms / maxOf(h1, 0.004f)
        val jump2Hop = hopRms / maxOf(h2, 0.004f)
        val jump4Hop = hopRms / maxOf(localPre, 0.004f)
        val jumpRatio = maxOf(jump1Hop, jump2Hop, jump4Hop)

        // Detect a genuinely slow vocal crescendo climbing steadily over >= 6 consecutive hops (70+ ms).
        // Real acoustic piano soundboard bloom peaks within 2-5 hops (~23-58 ms) and then decays.
        val isLongVocalRamp = hopCount >= 6 &&
            hopRms > h1 * 1.05f &&
            h1 > h2 * 1.05f &&
            h2 > h3 * 1.05f &&
            h3 > h4 * 1.05f &&
            h4 > h5 * 1.05f &&
            h5 > h6 * 1.05f

        // Store hop into ring buffer
        hopRmsHistory[hopWriteIndex] = hopRms
        hopWriteIndex = (hopWriteIndex + 1) % historySize
        if (hopCount < historySize) hopCount++

        val effectiveGate = maxOf(rmsThreshold, noiseFloorRms * 2.0f)

        // Track speech-like aperiodic bursts (fricatives/sibilants/breathy consonants lasting >= 3 hops ~35 ms).
        // Evaluated strictly on 512-sample hop ZCR & high-frequency ratio (never lagging 2048-sample YIN).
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

        // Detect percussive piano onset: clear jump within 1-4 hops (accommodates acoustic soundboard bloom)
        val isCleanAttackHop = !isLoudAperiodicHop && !isLongVocalRamp && zcr <= 0.18f && highFreqRatio <= 0.62f
        val absoluteRise = hopRms - localPre
        val hasPianoJump = jump1Hop >= 1.45f ||
            (jump2Hop >= minOnsetJumpRatio && jump1Hop >= 1.08f) ||
            (jump4Hop >= 2.10f && hopRms >= h2 * 1.15f)
        if (isCleanAttackHop &&
            hopRms >= effectiveGate * 0.68f &&
            hasPianoJump &&
            absoluteRise >= maxOf(0.008f, rmsThreshold * 0.20f)
        ) {
            if ((nowMs - lastPercussiveOnsetMs) > 65L) {
                lastPercussiveOnsetMs = nowMs
                lastOnsetSharpness = jumpRatio
                onsetPeakHopRms = hopRms
            } else if (hopRms > onsetPeakHopRms) {
                // Allow real acoustic soundboard peak to settle during the first ~65 ms after hammer impact
                onsetPeakHopRms = hopRms
                lastOnsetSharpness = maxOf(lastOnsetSharpness, jumpRatio)
            }
        } else if (hopRms > onsetPeakHopRms && (nowMs - lastPercussiveOnsetMs) <= 65L && !isLongVocalRamp) {
            onsetPeakHopRms = hopRms
            lastOnsetSharpness = maxOf(lastOnsetSharpness, jumpRatio)
        }

        val hasRecentPercussiveOnset = (nowMs - lastPercussiveOnsetMs) <= onsetValidityMs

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
                speechContextActive = speechContextActive,
                hasRecentPercussiveOnset = hasRecentPercussiveOnset
            )
        }

        // Determine candidate pitch frequency for harmonic analysis
        val freqHz = pitchFrame.frequencyHz
        if (freqHz == null || pitchFrame.confidence < 0.76f) {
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
                speechContextActive = speechContextActive,
                hasRecentPercussiveOnset = hasRecentPercussiveOnset
            )
        }

        val exactMidi = 69.0 + 12.0 * (ln(freqHz.toDouble() / 440.0) / LN2)
        val midi = exactMidi.roundToInt()
        val cents = ((exactMidi - midi) * 100.0).toFloat()

        // 2. Harmonic purity & timbral vector on full 4096-sample Hann-windowed slice
        //    (4096 samples at 44.1 kHz -> Hann main lobe ±21.5 Hz, so ±26+ Hz sidebands have ~0 self-leakage!)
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

        // 3. Track sliding-window pitch jitter & harmonic ratio stability across consecutive frames
        val norm = sqrt((m1 * m1 + m2 * m2 + m3 * m3 + m4 * m4).toDouble()).toFloat()
        val currUnit = if (norm > 1e-6f) {
            floatArrayOf(m1 / norm, m2 / norm, m3 / norm, m4 / norm)
        } else {
            floatArrayOf(0f, 0f, 0f, 0f)
        }

        if (trackedMidi == midi) {
            trackedFrames++
            pushCentsSample(cents)
            if (hasPrevHarmonicUnit) {
                val dot = (currUnit[0] * prevHarmonicUnit[0] +
                    currUnit[1] * prevHarmonicUnit[1] +
                    currUnit[2] * prevHarmonicUnit[2] +
                    currUnit[3] * prevHarmonicUnit[3]).coerceIn(0f, 1f)
                // Ignore frames 1-2 where the brief hammer impact transient is still settling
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
            centsWindowCount = 0
            centsWindowWriteIdx = 0
            pushCentsSample(cents)
            currUnit.copyInto(prevHarmonicUnit)
            hasPrevHarmonicUnit = true
            lastTimbreStability = 1f
        }

        val jitterCents = currentSlidingJitterCents()

        // Tighten slightly when spoken consonant noise was just detected nearby
        val requiredPurity = if (speechContextActive) minHarmonicPurity * 1.25f else minHarmonicPurity
        val allowedJitter = if (speechContextActive) maxPitchJitterCents * 0.80f else maxPitchJitterCents
        val requiredStability = if (speechContextActive) minOf(0.92f, minTimbreStability + 0.04f) else minTimbreStability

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
                speechContextActive = speechContextActive,
                hasRecentPercussiveOnset = hasRecentPercussiveOnset
            )
        }

        // Check sliding-window micro-pitch stability (speech prosody / vibrato)
        if (centsWindowCount >= 2 && jitterCents > allowedJitter) {
            return TimbreAssessment(
                verdict = AudioSourceVerdict.VOICE_OR_NOISE,
                reason = AudioRejectionReason.UNSTABLE_PITCH,
                onsetSharpness = lastOnsetSharpness,
                harmonicPurity = harmonicPurity,
                timbreStability = lastTimbreStability,
                pitchJitterCents = jitterCents,
                highFreqRatio = highFreqRatio,
                speechContextActive = speechContextActive,
                hasRecentPercussiveOnset = hasRecentPercussiveOnset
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
                speechContextActive = speechContextActive,
                hasRecentPercussiveOnset = hasRecentPercussiveOnset
            )
        }

        // Check percussive onset OR sustained piano latch
        val isSustainingLatchedPiano = latchedPianoMidi == midi &&
            pitchFrame.confidence >= 0.86f &&
            jitterCents <= allowedJitter

        // Reject a sound that keeps swelling strongly AFTER the 75 ms acoustic soundboard bloom window
        val isSlowVocalSwell = isLongVocalRamp || (
            hasRecentPercussiveOnset &&
                (nowMs - lastPercussiveOnsetMs) >= 75L &&
                onsetPeakHopRms > 0f &&
                hopRms > onsetPeakHopRms * 1.50f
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
            val warmupBypass = hopCount < 5 &&
                !isLongVocalRamp &&
                !speechContextActive &&
                pitchFrame.confidence >= 0.94f &&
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
                    speechContextActive = speechContextActive,
                    hasRecentPercussiveOnset = hasRecentPercussiveOnset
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
            speechContextActive = speechContextActive,
            hasRecentPercussiveOnset = hasRecentPercussiveOnset
        )
    }

    private fun pushCentsSample(cents: Float) {
        centsWindow[centsWindowWriteIdx] = cents
        centsWindowWriteIdx = (centsWindowWriteIdx + 1) % centsWindowSize
        if (centsWindowCount < centsWindowSize) centsWindowCount++
    }

    private fun currentSlidingJitterCents(): Float {
        if (centsWindowCount < 2) return 0f
        var minC = Float.MAX_VALUE
        var maxC = -Float.MAX_VALUE
        for (i in 0 until centsWindowCount) {
            val c = centsWindow[i]
            if (c < minC) minC = c
            if (c > maxC) maxC = c
        }
        return (maxC - minC).coerceAtLeast(0f)
    }

    private fun clearTrackedCandidate() {
        trackedMidi = null
        trackedFrames = 0
        centsWindowCount = 0
        centsWindowWriteIdx = 0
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
    ): Float = if (fundamentalHz < 210f) {
        // Acoustic bass/tenor strings (C3..G#3) on tablet mics often have attenuated m1 and strong m2/m3
        m1 * 0.10f + m2 * 0.42f + m3 * 0.33f + m4 * 0.15f
    } else {
        m1 * 0.28f + m2 * 0.35f + m3 * 0.25f + m4 * 0.12f
    }

    private fun sidebandFloorForFreq(fundamentalHz: Float): Float {
        fun harmonicSideband(hFreq: Float): Float {
            // Safely outside the 4096-sample Hann main lobe (±21.5 Hz)
            val delta = maxOf(hFreq * 0.032f, 26f)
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
