package com.pianonotes.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

data class AudioAnalysisFrame(
    val pitchFrame: PitchFrame,
    val samples4096: FloatArray?
)

data class RawAudioFrame(
    val samples4096: FloatArray,
    val rms2048: Float
)

/**
 * Captures real-time mono PCM audio from the smartphone microphone and emits overlapping
 * [AudioAnalysisFrame]s (~86 frames/sec at 44.1 kHz with hop size 512):
 * - YIN pitch analysis on the latest 2048 samples (~46 ms) for fast monophonic detection.
 * - Full 4096-sample buffer (~93 ms) for high-resolution polyphonic Goertzel legato detection.
 * - [rawAudioFrames] bypasses YIN completely for ultra-low-latency sheet music following.
 */
class MicrophoneEngine(
    private val sampleRate: Int = 44100,
    private val yinWindowSize: Int = 2048,
    private val polyWindowSize: Int = 4096,
    private val hopSize: Int = 512
) {
    @SuppressLint("MissingPermission")
    fun rawAudioFrames(): Flow<RawAudioFrame> = flow {
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        val bufferBytes = maxOf(minBufBytes * 2, polyWindowSize * 2 * 2)

        val audioRecord = createAudioRecord(channelConfig, audioFormat, bufferBytes)
            ?: throw IllegalStateException("Impossible d'initialiser le microphone.")

        val readBuffer = ShortArray(hopSize)
        val ringBuffer = FloatArray(polyWindowSize)
        var filled = 0

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(readBuffer, 0, hopSize)
                if (read <= 0) continue

                if (read >= polyWindowSize) {
                    val start = read - polyWindowSize
                    for (i in 0 until polyWindowSize) {
                        ringBuffer[i] = readBuffer[start + i] / 32768f
                    }
                    filled = polyWindowSize
                } else {
                    System.arraycopy(ringBuffer, read, ringBuffer, 0, polyWindowSize - read)
                    val dstStart = polyWindowSize - read
                    for (i in 0 until read) {
                        ringBuffer[dstStart + i] = readBuffer[i] / 32768f
                    }
                    filled = (filled + read).coerceAtMost(polyWindowSize)
                }

                if (filled >= yinWindowSize) {
                    val start2048 = polyWindowSize - yinWindowSize
                    var mean = 0.0
                    for (i in start2048 until polyWindowSize) mean += ringBuffer[i]
                    mean /= yinWindowSize
                    var sumSq = 0.0
                    for (i in start2048 until polyWindowSize) {
                        val v = ringBuffer[i] - mean
                        sumSq += v * v
                    }
                    val rms = kotlin.math.sqrt(sumSq / yinWindowSize).toFloat()
                    emit(RawAudioFrame(samples4096 = ringBuffer.copyOf(), rms2048 = rms))
                }
            }
        } finally {
            runCatching {
                if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop()
                }
            }
            runCatching { audioRecord.release() }
        }
    }.flowOn(Dispatchers.Default)

    @SuppressLint("MissingPermission")
    fun analysisFrames(rmsThresholdProvider: () -> Float): Flow<AudioAnalysisFrame> = flow {
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        val bufferBytes = maxOf(minBufBytes * 2, polyWindowSize * 2 * 2)

        val audioRecord = createAudioRecord(channelConfig, audioFormat, bufferBytes)
            ?: throw IllegalStateException("Impossible d'initialiser le microphone.")

        val detector = YinPitchDetector(sampleRate = sampleRate)
        val readBuffer = ShortArray(hopSize)
        val ringBuffer = FloatArray(polyWindowSize)
        val yinSlice = FloatArray(yinWindowSize)
        var filled = 0

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(readBuffer, 0, hopSize)
                if (read <= 0) continue

                if (read >= polyWindowSize) {
                    val start = read - polyWindowSize
                    for (i in 0 until polyWindowSize) {
                        ringBuffer[i] = readBuffer[start + i] / 32768f
                    }
                    filled = polyWindowSize
                } else {
                    System.arraycopy(ringBuffer, read, ringBuffer, 0, polyWindowSize - read)
                    val dstStart = polyWindowSize - read
                    for (i in 0 until read) {
                        ringBuffer[dstStart + i] = readBuffer[i] / 32768f
                    }
                    filled = (filled + read).coerceAtMost(polyWindowSize)
                }

                if (filled >= yinWindowSize) {
                    System.arraycopy(
                        ringBuffer,
                        polyWindowSize - yinWindowSize,
                        yinSlice,
                        0,
                        yinWindowSize
                    )
                    val frame = detector.detect(
                        samples = yinSlice,
                        minRmsThreshold = rmsThresholdProvider()
                    )
                    val polyCopy = if (filled >= polyWindowSize) ringBuffer.copyOf() else null
                    emit(AudioAnalysisFrame(pitchFrame = frame, samples4096 = polyCopy))
                }
            }
        } finally {
            runCatching {
                if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop()
                }
            }
            runCatching { audioRecord.release() }
        }
    }.flowOn(Dispatchers.Default)

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(
        channelConfig: Int,
        audioFormat: Int,
        bufferBytes: Int
    ): AudioRecord? {
        // UNPROCESSED avoids voice-focused AGC / noise suppression that cuts sustained piano tones.
        val preferredSources = listOf(
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in preferredSources) {
            val recorder = runCatching {
                AudioRecord(source, sampleRate, channelConfig, audioFormat, bufferBytes)
            }.getOrNull()
            if (recorder != null && recorder.state == AudioRecord.STATE_INITIALIZED) {
                return recorder
            }
            recorder?.release()
        }
        return null
    }
}
