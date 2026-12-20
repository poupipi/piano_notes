package com.pianonotes.audio

import com.pianonotes.model.DetectedNote
import kotlin.math.abs

/**
 * Turns raw pitch frames into clean, debounced piano note events while aggressively
 * rejecting ambient room noise, human speech, footsteps, knocks, and appliance hums.
 *
 * Piano-specific robustness safeguards:
 * 1. Adaptive ambient noise floor: tracks background room level and requires piano notes
 *    to stand clearly above it.
 * 2. Asymmetric strictness:
 *    - Target note: fast & responsive (4 stable frames ~46 ms, confidence >= 0.86)
 *    - Wrong note: extra strict (6 stable frames ~70 ms, confidence >= 0.92, louder RMS,
 *      tight pitch stability <= 14 cents spread, and inside valid piano range) so ambient
 *      noise never unfairly resets the Christmas tree!
 * 3. Pitch-jitter rejection: human speech/singing drifts in pitch across frames, whereas
 *    a struck piano string stays rock-steady within a few cents.
 * 4. Sustain suppression & re-strike detection: decaying tails never cause duplicate hits.
 */
class NoteStabilizer(
    private val targetStableFrames: Int = 4,
    private val wrongNoteStableFrames: Int = 6,
    private val targetCentsTolerance: Float = 38f,
    private val wrongNoteCentsTolerance: Float = 30f,
    private val targetMaxJitterCents: Float = 22f,
    private val wrongNoteMaxJitterCents: Float = 14f,
    private val targetMinConfidence: Float = 0.86f,
    private val wrongNoteMinConfidence: Float = 0.92f,
    private val refractoryMs: Long = 340L
) {
    private var candidateMidi: Int? = null
    private var candidateFrames: Int = 0
    private var candidateMinCents: Float = Float.MAX_VALUE
    private var candidateMaxCents: Float = -Float.MAX_VALUE

    private var activeHeldMidi: Int? = null
    private var heldPeakRms: Float = 0f
    private var minRmsSinceLastTrigger: Float = Float.MAX_VALUE
    private var lastFrameRms: Float = 0f

    private var noiseFloorRms: Float = 0.012f
    private var refractoryUntilMs: Long = 0L

    val currentNoiseFloorRms: Float
        get() = noiseFloorRms

    fun reset() {
        candidateMidi = null
        candidateFrames = 0
        candidateMinCents = Float.MAX_VALUE
        candidateMaxCents = -Float.MAX_VALUE
        activeHeldMidi = null
        heldPeakRms = 0f
        minRmsSinceLastTrigger = Float.MAX_VALUE
        lastFrameRms = 0f
        noiseFloorRms = 0.012f
        refractoryUntilMs = 0L
    }

    /**
     * Call immediately after the target note advances (on a correct hit) so the decaying
     * sustain of the previous key does not register as an error on the new target.
     */
    fun onTargetAdvanced(previousMidi: Int, nowMs: Long) {
        refractoryUntilMs = nowMs + refractoryMs
        activeHeldMidi = previousMidi
        heldPeakRms = maxOf(heldPeakRms, lastFrameRms)
        minRmsSinceLastTrigger = lastFrameRms
        clearCandidate()
    }

    /**
     * Feeds one [PitchFrame] and returns a [DetectedNote] only when a fresh, stable
     * piano note press is confirmed.
     *
     * @param targetMidi Expected target MIDI note (enables asymmetric strictness for wrong notes).
     * @param validMidiRange Allowed MIDI range for accepting non-target (wrong) notes.
     */
    fun processFrame(
        frame: PitchFrame,
        nowMs: Long,
        rmsThreshold: Float,
        targetMidi: Int? = null,
        validMidiRange: IntRange = 45..75
    ): DetectedNote? {
        val prevRms = lastFrameRms
        lastFrameRms = frame.rms

        // Update adaptive ambient noise floor whenever signal is quiet or non-musical/noisy
        val looksLikeAmbientNoise = frame.frequencyHz == null ||
            frame.confidence < targetMinConfidence ||
            frame.rms < rmsThreshold
        if (looksLikeAmbientNoise) {
            // Fast drop when room gets quiet, gentle rise on steady ambient hum
            val alpha = if (frame.rms < noiseFloorRms) 0.15f else 0.04f
            noiseFloorRms = (noiseFloorRms * (1f - alpha) + frame.rms * alpha)
                .coerceIn(0.004f, 0.09f)
        }

        val baseGateRms = maxOf(rmsThreshold, noiseFloorRms * 2.1f)

        if (frame.rms < baseGateRms || frame.frequencyHz == null || frame.confidence < targetMinConfidence) {
            clearCandidate()
            if (frame.rms < baseGateRms * 0.80f) {
                activeHeldMidi = null
                heldPeakRms = 0f
                minRmsSinceLastTrigger = Float.MAX_VALUE
            } else {
                minRmsSinceLastTrigger = minOf(minRmsSinceLastTrigger, frame.rms)
            }
            return null
        }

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
            val decayedEnough = minRmsSinceLastTrigger < heldPeakRms * 0.55f
            val sharpAttack = frame.rms > minRmsSinceLastTrigger * 1.65f && frame.rms > prevRms * 1.25f
            if (decayedEnough && sharpAttack) {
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
                // Unstable / drifting pitch (typical of speech or singing) — reset window!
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
