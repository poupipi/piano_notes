package com.pianonotes.audio

import kotlin.math.sqrt

data class PitchFrame(
    val frequencyHz: Float?,
    val confidence: Float,
    val rms: Float
)

/**
 * Pure-Kotlin implementation of the YIN fundamental frequency estimator
 * (De Cheveigné & Kawahara, 2002) tuned for piano notes around C3–C6.
 */
class YinPitchDetector(
    private val sampleRate: Int = 44100,
    private val minFrequencyHz: Float = 110f,
    private val maxFrequencyHz: Float = 1100f,
    private val cmndfThreshold: Float = 0.15f
) {
    /**
     * Analyzes a mono PCM buffer normalized in [-1f, 1f].
     * Recommended buffer size: 2048 samples at 44.1 kHz (~46 ms).
     */
    fun detect(samples: FloatArray, minRmsThreshold: Float = 0.015f): PitchFrame {
        if (samples.size < 512) {
            return PitchFrame(frequencyHz = null, confidence = 0f, rms = 0f)
        }

        // 1. Remove DC offset and compute RMS energy
        var mean = 0.0
        for (sample in samples) {
            mean += sample
        }
        mean /= samples.size

        val centered = FloatArray(samples.size)
        var energySum = 0.0
        for (i in samples.indices) {
            val v = (samples[i] - mean).toFloat()
            centered[i] = v
            energySum += v * v
        }
        val rms = sqrt(energySum / samples.size).toFloat()
        if (rms < minRmsThreshold) {
            return PitchFrame(frequencyHz = null, confidence = 0f, rms = rms)
        }

        val halfSize = samples.size / 2
        val minTau = (sampleRate / maxFrequencyHz).toInt().coerceAtLeast(2)
        val maxTau = (sampleRate / minFrequencyHz).toInt().coerceAtMost(halfSize - 1)
        if (minTau >= maxTau) {
            return PitchFrame(frequencyHz = null, confidence = 0f, rms = rms)
        }

        // 2. Difference function + Cumulative Mean Normalized Difference Function (CMNDF)
        val diff = FloatArray(maxTau + 1)
        val cmndf = FloatArray(maxTau + 1)
        cmndf[0] = 1f

        var runningSum = 0f
        for (tau in 1..maxTau) {
            var sum = 0f
            for (j in 0 until halfSize) {
                val delta = centered[j] - centered[j + tau]
                sum += delta * delta
            }
            diff[tau] = sum
            runningSum += sum
            cmndf[tau] = if (runningSum == 0f) 1f else (sum * tau) / runningSum
        }

        // 3. Absolute threshold: pick the FIRST local minimum below cmndfThreshold
        //    to identify the true fundamental and avoid octave/sub-harmonic errors.
        var bestTau = -1
        var tau = minTau
        while (tau <= maxTau) {
            if (cmndf[tau] < cmndfThreshold) {
                while (tau + 1 <= maxTau && cmndf[tau + 1] < cmndf[tau]) {
                    tau++
                }
                bestTau = tau
                break
            }
            tau++
        }

        if (bestTau == -1) {
            return PitchFrame(frequencyHz = null, confidence = 0f, rms = rms)
        }

        // 4. Parabolic interpolation for sub-sample frequency precision
        val refinedTau = parabolicInterpolation(cmndf, bestTau, minTau, maxTau)
        val frequencyHz = sampleRate / refinedTau
        val confidence = (1f - cmndf[bestTau]).coerceIn(0f, 1f)

        return if (frequencyHz in minFrequencyHz..maxFrequencyHz) {
            PitchFrame(frequencyHz = frequencyHz, confidence = confidence, rms = rms)
        } else {
            PitchFrame(frequencyHz = null, confidence = 0f, rms = rms)
        }
    }

    private fun parabolicInterpolation(
        cmndf: FloatArray,
        tau: Int,
        minTau: Int,
        maxTau: Int
    ): Float {
        if (tau <= minTau || tau >= maxTau) return tau.toFloat()
        val s0 = cmndf[tau - 1]
        val s1 = cmndf[tau]
        val s2 = cmndf[tau + 1]
        val denom = 2f * (2f * s1 - s2 - s0)
        if (denom == 0f) return tau.toFloat()
        val shift = ((s2 - s0) / denom).coerceIn(-0.5f, 0.5f)
        return tau + shift
    }
}
