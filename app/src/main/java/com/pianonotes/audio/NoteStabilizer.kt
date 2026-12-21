package com.pianonotes.audio

import com.pianonotes.model.DetectedNote
import kotlin.math.abs

/**
 * Turns raw pitch frames into clean, debounced piano note events while aggressively
 * rejecting ambient room noise, human speech, knocks, held previous keys, and decaying
 * piano overtones.
 *
 * Piano-specific robustness safeguards:
 * 1. Adaptive ambient noise floor: tracks background room level and requires piano notes
 *    to stand clearly above it.
 * 2. Asymmetric strictness:
 *    - Target note: fast & responsive (4 stable frames ~46 ms, confidence >= 0.86)
 *    - Wrong note: extra strict (6 stable frames ~70 ms, confidence >= 0.92, louder RMS,
 *      tight pitch stability <= 14 cents spread, and inside valid piano range).
 * 3. Held previous-key protection:
 *    - After a correct hit on [previousCorrectMidi], both [previousCorrectMidi] AND its
 *      ringing 2nd-harmonic octave ([previousCorrectMidi + 12], unless it equals [targetMidi])
 *      are ignored until the key has been genuinely silent for [releaseSilentFrames]
 *      consecutive frames (~185 ms) — preventing finger-hold & string-beating false resets!
 * 4. Pitch-jitter rejection: rejects drifting vocal pitch while accepting steady piano strings.
 */
class NoteStabilizer(
    private val targetStableFrames: Int = 4,
    private val wrongNoteStableFrames: Int = 6,
    private val targetCentsTolerance: Float = 38f,
    private val wrongNoteCentsTolerance: Float = 30f,
    private val targetMaxJitterCents: Float = 11f,
    private val wrongNoteMaxJitterCents: Float = 11f,
    private val targetMinConfidence: Float = 0.86f,
    private val wrongNoteMinConfidence: Float = 0.92f,
    private val refractoryMs: Long = 340L,
    private val releaseSilentFrames: Int = 16
) {
    private var candidateMidi: Int? = null
    private var candidateFrames: Int = 0
    private var candidateMinCents: Float = Float.MAX_VALUE
    private var candidateMaxCents: Float = -Float.MAX_VALUE

    private var activeHeldMidi: Int? = null
    private var heldPeakRms: Float = 0f
    private var minRmsSinceLastTrigger: Float = Float.MAX_VALUE
    private var consecutiveSilentFrames: Int = 0
    private var lastFrameRms: Float = 0f

    // Extra guard for the immediately preceding correct key (held finger + decaying octave overtone)
    private var previousCorrectMidi: Int? = null
    private var previousCorrectSilentFrames: Int = 0

    private var noiseFloorRms: Float = 0.012f
    private var refractoryUntilMs: Long = 0L

    val currentNoiseFloorRms: Float
        get() = noiseFloorRms

    fun reset() {
        clearCandidate()
        activeHeldMidi = null
        heldPeakRms = 0f
        minRmsSinceLastTrigger = Float.MAX_VALUE
        consecutiveSilentFrames = 0
        lastFrameRms = 0f
        previousCorrectMidi = null
        previousCorrectSilentFrames = 0
        noiseFloorRms = 0.012f
        refractoryUntilMs = 0L
    }

    /**
     * Call immediately after the target note advances (on a correct hit) so the held finger
     * or decaying sustain (and its octave harmonic) of the previous key cannot register as
     * a wrong note on the new target.
     */
    fun onTargetAdvanced(previousMidi: Int, nowMs: Long) {
        refractoryUntilMs = nowMs + refractoryMs
        activeHeldMidi = previousMidi
        heldPeakRms = maxOf(heldPeakRms, lastFrameRms)
        minRmsSinceLastTrigger = lastFrameRms
        consecutiveSilentFrames = 0
        previousCorrectMidi = previousMidi
        previousCorrectSilentFrames = 0
        clearCandidate()
    }

    /**
     * Feeds one [PitchFrame] and returns a [DetectedNote] only when a fresh, stable
     * piano note press is confirmed.
     *
     * @param targetMidi Expected target MIDI note (enables asymmetric strictness for wrong notes).
     * @param validMidiRange Allowed MIDI range for accepting non-target (wrong) notes.
     * @param isPianoTimbre Verdict from [PianoTimbreValidator] (false rejects voice/non-piano audio
     *        and allows the adaptive noise floor to absorb background speech).
     */
    fun processFrame(
        frame: PitchFrame,
        nowMs: Long,
        rmsThreshold: Float,
        targetMidi: Int? = null,
        validMidiRange: IntRange = 45..75,
        isPianoTimbre: Boolean = true
    ): DetectedNote? {
        val prevRms = lastFrameRms
        lastFrameRms = frame.rms

        // Update adaptive ambient noise floor whenever signal is quiet, noisy, or rejected as speech
        val looksLikeAmbientNoise = frame.frequencyHz == null ||
            frame.confidence < targetMinConfidence ||
            frame.rms < rmsThreshold ||
            !isPianoTimbre
        if (looksLikeAmbientNoise) {
            val alpha = when {
                frame.rms < noiseFloorRms -> 0.15f
                !isPianoTimbre -> 0.025f
                else -> 0.04f
            }
            noiseFloorRms = (noiseFloorRms * (1f - alpha) + frame.rms * alpha)
                .coerceIn(0.004f, 0.09f)
        }

        val baseGateRms = maxOf(rmsThreshold, noiseFloorRms * 2.1f)

        if (!isPianoTimbre || frame.rms < baseGateRms || frame.frequencyHz == null || frame.confidence < targetMinConfidence) {
            clearCandidate()
            if (frame.rms < baseGateRms * 0.85f) {
                consecutiveSilentFrames++
                if (consecutiveSilentFrames >= releaseSilentFrames) {
                    activeHeldMidi = null
                    heldPeakRms = 0f
                    minRmsSinceLastTrigger = Float.MAX_VALUE
                }
                if (previousCorrectMidi != null) {
                    previousCorrectSilentFrames++
                    if (previousCorrectSilentFrames >= releaseSilentFrames) {
                        previousCorrectMidi = null
                        previousCorrectSilentFrames = 0
                    }
                }
            } else {
                consecutiveSilentFrames = 0
                minRmsSinceLastTrigger = minOf(minRmsSinceLastTrigger, frame.rms)
            }
            return null
        }

        // Active tonal sound above gate — reset silence counters
        consecutiveSilentFrames = 0

        if (nowMs < refractoryUntilMs) {
            minRmsSinceLastTrigger = minOf(minRmsSinceLastTrigger, frame.rms)
            return null
        }

        val detected = DetectedNote.fromFrequency(frame.frequencyHz, frame.confidence) ?: run {
            clearCandidate()
            return null
        }

        val midi = detected.midiNumber
        val isTarget = targetMidi != null && midi == targetMidi

        // Held previous-key guard:
        // While the previous correct key is still ringing (has not been truly silent for
        // releaseSilentFrames), ignore BOTH the previous key itself AND its 2nd-harmonic
        // octave overtone (+12 semitones, unless that octave happens to be the new target).
        val prevCorrect = previousCorrectMidi
        if (prevCorrect != null) {
            val isHeldPrevKey = midi == prevCorrect && !isTarget
            val isHeldPrevOctaveOvertone = midi == prevCorrect + 12 && !isTarget
            if (isHeldPrevKey || isHeldPrevOctaveOvertone) {
                previousCorrectSilentFrames = 0
                minRmsSinceLastTrigger = minOf(minRmsSinceLastTrigger, frame.rms)
                clearCandidate()
                return null
            }
        }

        // Apply stricter gates for non-target (wrong) notes so ambient noise never resets the tree
        val requiredRms = if (isTarget || targetMidi == null) {
            baseGateRms
        } else {
            maxOf(rmsThreshold * 1.45f, noiseFloorRms * 2.9f)
        }
        val requiredConfidence = if (isTarget || targetMidi == null) {
            targetMinConfidence
        } else {
            wrongNoteMinConfidence
        }
        val maxCents = if (isTarget || targetMidi == null) {
            targetCentsTolerance
        } else {
            wrongNoteCentsTolerance
        }
        val requiredFrames = if (isTarget || targetMidi == null) {
            targetStableFrames
        } else {
            wrongNoteStableFrames
        }
        val maxJitterCents = if (isTarget || targetMidi == null) {
            targetMaxJitterCents
        } else {
            wrongNoteMaxJitterCents
        }

        if (!isTarget && targetMidi != null && midi !in validMidiRange) {
            clearCandidate()
            return null
        }

        if (frame.rms < requiredRms ||
            frame.confidence < requiredConfidence ||
            abs(detected.centsOffset) > maxCents
        ) {
            clearCandidate()
            return null
        }

        // Handle sustain vs genuine re-strike of the same key
        if (activeHeldMidi == midi) {
            val decayedEnough = minRmsSinceLastTrigger < heldPeakRms * 0.45f
            val sharpAttack = frame.rms > minRmsSinceLastTrigger * 1.85f && frame.rms > prevRms * 1.35f
            if (decayedEnough && sharpAttack && isTarget) {
                // Only allow mid-sustain re-strike when aiming at the target note itself
                activeHeldMidi = null
                clearCandidate()
            } else {
                minRmsSinceLastTrigger = minOf(minRmsSinceLastTrigger, frame.rms)
                return null
            }
        }

        if (candidateMidi == midi) {
            val nextMinCents = minOf(candidateMinCents, detected.centsOffset)
            val nextMaxCents = maxOf(candidateMaxCents, detected.centsOffset)
            if (nextMaxCents - nextMinCents > maxJitterCents) {
                candidateMinCents = detected.centsOffset
                candidateMaxCents = detected.centsOffset
                candidateFrames = 1
            } else {
                candidateMinCents = nextMinCents
                candidateMaxCents = nextMaxCents
                candidateFrames++
            }
        } else {
            candidateMidi = midi
            candidateMinCents = detected.centsOffset
            candidateMaxCents = detected.centsOffset
            candidateFrames = 1
        }

        if (candidateFrames >= requiredFrames) {
            activeHeldMidi = midi
            heldPeakRms = frame.rms
            minRmsSinceLastTrigger = frame.rms
            // A different confirmed note press clears the previous-key hold guard
            if (midi != previousCorrectMidi) {
                previousCorrectMidi = null
                previousCorrectSilentFrames = 0
            }
            clearCandidate()
            return detected
        }

        return null
    }

    private fun clearCandidate() {
        candidateMidi = null
        candidateFrames = 0
        candidateMinCents = Float.MAX_VALUE
        candidateMaxCents = -Float.MAX_VALUE
    }
}
