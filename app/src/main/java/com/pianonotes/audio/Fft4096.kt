package com.pianonotes.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin, zero-allocation-per-frame radix-2 4096-point FFT with a Hann window
 * for real-time polyphonic spectrum analysis (~10.77 Hz bin resolution at 44.1 kHz).
 */
class Fft4096 {

    val size: Int = 4096
    val halfSize: Int = size / 2

    private val hannWindow = FloatArray(size) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (size - 1)))).toFloat()
    }
    private val bitRev = IntArray(size)
    private val cosTable = FloatArray(halfSize)
    private val sinTable = FloatArray(halfSize)

    private val re = FloatArray(size)
    private val im = FloatArray(size)

    init {
        val bits = 12 // 2^12 = 4096
        for (i in 0 until size) {
            var x = i
            var r = 0
            for (b in 0 until bits) {
                r = (r shl 1) or (x and 1)
                x = x ushr 1
            }
            bitRev[i] = r
        }
        for (i in 0 until halfSize) {
            val angle = -2.0 * PI * i / size.toDouble()
            cosTable[i] = cos(angle).toFloat()
            sinTable[i] = sin(angle).toFloat()
        }
    }

    /**
     * Computes normalized single-sided magnitudes (length >= [halfSize]) for the latest 4096 samples.
     * Normalized by `size * 0.25f` to match Goertzel Hann-windowed sine amplitude scale (~1.0 for unit sine).
     */
    fun computeMagnitudeSpectrum(samples: FloatArray, outMagnitudes: FloatArray) {
        require(samples.size >= size) { "Expected at least $size samples, got ${samples.size}" }
        require(outMagnitudes.size >= halfSize) { "Output array must hold at least $halfSize bins" }

        val offset = samples.size - size
        var mean = 0.0
        for (i in 0 until size) {
            mean += samples[offset + i]
        }
        mean /= size

        for (i in 0 until size) {
            val rev = bitRev[i]
            re[rev] = ((samples[offset + i] - mean) * hannWindow[i]).toFloat()
            im[rev] = 0f
        }

        // Iterative Cooley-Tukey radix-2 DIT FFT
        var len = 2
        while (len <= size) {
            val halfLen = len ushr 1
            val step = size / len
            var i = 0
            while (i < size) {
                var tableIdx = 0
                for (j in 0 until halfLen) {
                    val c = cosTable[tableIdx]
                    val s = sinTable[tableIdx]
                    val idx1 = i + j
                    val idx2 = idx1 + halfLen
                    val tRe = re[idx2] * c - im[idx2] * s
                    val tIm = re[idx2] * s + im[idx2] * c
                    re[idx2] = re[idx1] - tRe
                    im[idx2] = im[idx1] - tIm
                    re[idx1] += tRe
                    im[idx1] += tIm
                    tableIdx += step
                }
                i += len
            }
            len = len shl 1
        }

        val scale = 1f / (size * 0.25f)
        for (k in 0 until halfSize) {
            val r = re[k]
            val q = im[k]
            outMagnitudes[k] = sqrt((r * r + q * q).toDouble()).toFloat() * scale
        }
    }

    /**
     * Reads the peak magnitude near [freqHz] from a magnitude spectrum computed by [computeMagnitudeSpectrum].
     */
    fun peakMagnitudeNear(freqHz: Float, magnitudes: FloatArray, sampleRate: Int = 44100): Float {
        if (freqHz <= 0f || freqHz >= sampleRate * 0.45f) return 0f
        val exactBin = (freqHz * size.toFloat()) / sampleRate.toFloat()
        val center = exactBin.roundToInt().coerceIn(1, halfSize - 2)
        return maxOf(magnitudes[center - 1], magnitudes[center], magnitudes[center + 1])
    }
}
