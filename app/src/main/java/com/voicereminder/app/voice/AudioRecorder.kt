package com.voicereminder.app.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * Captures 16 kHz mono PCM16 audio and automatically stops on trailing silence
 * once speech has occurred, with a hard maximum duration guard.
 */
class AudioRecorder {

    @Volatile
    private var stopRequested = false

    fun requestStop() {
        stopRequested = true
    }

    @SuppressLint("MissingPermission")
    suspend fun recordUntilSilence(
        maxDurationMs: Long = 20_000L,
        silenceStopMs: Long = 1_400L,
        speechRmsThreshold: Float = 0.018f,
        onAmplitude: (Float) -> Unit = {}
    ): FloatArray = withContext(Dispatchers.IO) {
        stopRequested = false
        val sampleRate = SherpaOnnxEngine.SAMPLE_RATE
        val minBufferBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 5 * 2)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBufferBytes * 2
        )

        val shortChunk = ShortArray(1024)
        val collected = ArrayList<Float>(sampleRate * 8)

        try {
            recorder.startRecording()
            val startTime = System.currentTimeMillis()
            var lastSpeechTime = startTime
            var heardSpeech = false

            while (isActive && !stopRequested) {
                val now = System.currentTimeMillis()
                if (now - startTime >= maxDurationMs) break

                val readCount = recorder.read(shortChunk, 0, shortChunk.size)
                if (readCount <= 0) continue

                var sumSquares = 0.0
                for (i in 0 until readCount) {
                    val norm = shortChunk[i] / 32768.0f
                    collected.add(norm)
                    sumSquares += norm * norm
                }

                val rms = sqrt(sumSquares / readCount).toFloat()
                onAmplitude((rms * 8f).coerceIn(0f, 1f))

                if (rms >= speechRmsThreshold) {
                    heardSpeech = true
                    lastSpeechTime = now
                } else if (heardSpeech && (now - lastSpeechTime) >= silenceStopMs) {
                    break
                } else if (!heardSpeech && (now - startTime) >= 6_000L) {
                    // Nothing spoken after 6 seconds
                    break
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            onAmplitude(0f)
        }

        collected.toFloatArray()
    }
}
