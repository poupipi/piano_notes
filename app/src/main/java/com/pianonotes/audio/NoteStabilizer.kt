package com.pianonotes.audio

import com.pianonotes.model.DetectedNote

/**
 * Turns raw pitch frames into clean, debounced piano note events.
 *
 * Key piano-specific safeguards:
 * 1. Stability window: requires [requiredStableFrames] consecutive matching frames.
 * 2. Sustain suppression: after a note is accepted or reported, its decaying tail will not
 *    trigger duplicate events or false wrong-note hits on the next target.
 * 3. Refractory period: ignores incoming frames for [refractoryMs] right after a correct hit
 *    while the UI plays its celebration animation.
 * 4. Re-strike detection: if the player genuinely strikes the same key again (RMS attack jump
 *    after decay), the new note press is emitted cleanly.
 */
class NoteStabilizer(
    private val requiredStableFrames: Int = 3,
    private val maxCentsTolerance: Float = 42f,
    private val minConfidence: Float = 0.80f,
    private val refractoryMs: Long = 320L
) {
    private var candidateMidi: Int? = null
    private var candidateFrames: Int = 0

    private var activeHeldMidi: Int? = null
    private var heldPeakRms: Float = 0f
    private var minRmsSinceLastTrigger: Float = Float.MAX_VALUE
    private var lastFrameRms: Float = 0f

    private var refractoryUntilMs: Long = 0L

    fun reset() {
        candidateMidi = null
        candidateFrames = 0
        activeHeldMidi = null
        heldPeakRms = 0f
        minRmsSinceLastTrigger = Float.MAX_VALUE
        lastFrameRms = 0f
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
        candidateMidi = null
        candidateFrames = 0
    }

    /**
     * Feeds one [PitchFrame] and returns a [DetectedNote] only when a fresh, stable note press
     * is confirmed.
     */
    fun processFrame(frame: PitchFrame, nowMs: Long, rmsThreshold: Float): DetectedNote? {
        val prevRms = lastFrameRms
        lastFrameRms = frame.rms

        if (frame.rms < rmsThreshold || frame.frequencyHz == null || frame.confidence < minConfidence) {
            candidateMidi = null
            candidateFrames = 0
            if (frame.rms < rmsThreshold * 0.85f) {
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

        val detected = DetectedNote.fromFrequency(frame.frequencyHz, frame.confidence) ?: return null
        if (!DetectedNote.isWithinTuningTolerance(detected.centsOffset, maxCentsTolerance)) {
            candidateMidi = null
            candidateFrames = 0
            return null
        }

        val midi = detected.midiNumber

        // Handle sustain vs genuine re-strike of the same key
        if (activeHeldMidi == midi) {
            val decayedEnough = minRmsSinceLastTrigger < heldPeakRms * 0.55f
            val sharpAttack = frame.rms > minRmsSinceLastTrigger * 1.65f && frame.rms > prevRms * 1.25f
            if (decayedEnough && sharpAttack) {
                // Player re-struck the same key! Reset held state and require normal stability frames.
                activeHeldMidi = null
                candidateMidi = null
                candidateFrames = 0
            } else {
                minRmsSinceLastTrigger = minOf(minRmsSinceLastTrigger, frame.rms)
                return null
            }
        }

        if (candidateMidi == midi) {
            candidateFrames++
        } else {
            candidateMidi = midi
            candidateFrames = 1
        }

        if (candidateFrames >= requiredStableFrames) {
            activeHeldMidi = midi
            heldPeakRms = frame.rms
            minRmsSinceLastTrigger = frame.rms
            candidateMidi = null
            candidateFrames = 0
            return detected
        }

        return null
    }
}
