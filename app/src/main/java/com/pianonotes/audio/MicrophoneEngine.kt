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

/**
 * Captures real-time mono PCM audio from the smartphone microphone and emits overlapping
 * YIN [PitchFrame]s (~86 frames/sec at 44.1 kHz with hop size 512).
 */
class MicrophoneEngine(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 2048,
    private val hopSize: Int = 512
) {
    @SuppressLint("MissingPermission")
    fun pitchFrames(rmsThresholdProvider: () -> Float): Flow<PitchFrame> = flow {
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        val bufferBytes = maxOf(minBufBytes * 2, windowSize * 2 * 2)

        val audioRecord = createAudioRecord(channelConfig, audioFormat, bufferBytes)
            ?: throw IllegalStateException("Impossible d'initialiser le microphone.")

        val detector = YinPitchDetector(sampleRate = sampleRate)
        val readBuffer = ShortArray(hopSize)
        val ringBuffer = FloatArray(windowSize)
        var filled = 0

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(readBuffer, 0, hopSize)
                if (read <= 0) continue

                if (read >= windowSize) {
                    val start = read - windowSize
                    for (i in 0 until windowSize) {
                        ringBuffer[i] = readBuffer[start + i] / 32768f
                    }
                    filled = windowSize
                } else {
                    System.arraycopy(ringBuffer, read, ringBuffer, 0, windowSize - read)
                    val dstStart = windowSize - read
                    for (i in 0 until read) {
                        ringBuffer[dstStart + i] = readBuffer[i] / 32768f
                    }
                    filled = (filled + read).coerceAtMost(windowSize)
                }

                if (filled >= windowSize) {
                    val frame = detector.detect(
                        samples = ringBuffer,
                        minRmsThreshold = rmsThresholdProvider()
                    )
                    emit(frame)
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
