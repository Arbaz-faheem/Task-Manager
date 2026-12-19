package com.voicereminder.app.voice

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.k2fsa.sherpa.onnx.VoiceActivityDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class ModelStatus(
    val isReady: Boolean,
    val hasWhisperModel: Boolean,
    val hasSileroVad: Boolean,
    val encoderName: String?,
    val decoderName: String?,
    val tokensName: String?,
    val modelsDirectoryPath: String
)

/**
 * 100% offline speech recognition & VAD engine powered by Sherpa-ONNX (Whisper + Silero VAD).
 * Loads model files from internal storage (`filesDir/models/`) or bundled `assets/models/` if present.
 */
class SherpaOnnxEngine(private val context: Context) {

    private val mutex = Mutex()
    private var recognizer: OfflineRecognizer? = null
    private var vad: VoiceActivityDetector? = null

    val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    fun inspectModelStatus(): ModelStatus {
        copyBundledAssetsIfNeeded()
        val files = modelsDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()

        val encoder = files.firstOrNull {
            it.name.endsWith(".onnx", ignoreCase = true) &&
                it.name.contains("encoder", ignoreCase = true)
        }
        val decoder = files.firstOrNull {
            it.name.endsWith(".onnx", ignoreCase = true) &&
                it.name.contains("decoder", ignoreCase = true)
        }
        val tokens = files.firstOrNull {
            it.name.endsWith("tokens.txt", ignoreCase = true)
        }
        val silero = files.firstOrNull {
            it.name.contains("silero", ignoreCase = true) &&
                it.name.endsWith(".onnx", ignoreCase = true)
        }

        val hasWhisper = encoder != null && decoder != null && tokens != null
        return ModelStatus(
            isReady = hasWhisper,
            hasWhisperModel = hasWhisper,
            hasSileroVad = silero != null,
            encoderName = encoder?.name,
            decoderName = decoder?.name,
            tokensName = tokens?.name,
            modelsDirectoryPath = modelsDir.absolutePath
        )
    }

    suspend fun importModelFiles(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var copied = 0
        for (uri in uris) {
            val name = resolveFileName(uri) ?: continue
            val lower = name.lowercase()
            if (!lower.endsWith(".onnx") && !lower.endsWith(".txt")) continue
            val target = File(modelsDir, name)
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
                copied++
            }
        }
        if (copied > 0) {
            release()
        }
        copied
    }

    suspend fun ensureLoaded(): ModelStatus = mutex.withLock {
        val status = inspectModelStatus()
        if (!status.hasWhisperModel) return@withLock status

        if (recognizer == null) {
            val encoderPath = File(modelsDir, status.encoderName!!).absolutePath
            val decoderPath = File(modelsDir, status.decoderName!!).absolutePath
            val tokensPath = File(modelsDir, status.tokensName!!).absolutePath

            val whisperConfig = OfflineWhisperModelConfig(
                encoder = encoderPath,
                decoder = decoderPath,
                language = "en",
                task = "transcribe",
                tailPaddings = -1
            )

            val modelConfig = OfflineModelConfig(
                whisper = whisperConfig,
                tokens = tokensPath,
                numThreads = 2,
                debug = false,
                modelType = "whisper"
            )

            val recognizerConfig = OfflineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = modelConfig,
                decodingMethod = "greedy_search"
            )

            recognizer = OfflineRecognizer(config = recognizerConfig)
        }

        if (vad == null && status.hasSileroVad) {
            val sileroFile = modelsDir.listFiles()?.firstOrNull {
                it.name.contains("silero", ignoreCase = true) &&
                    it.name.endsWith(".onnx", ignoreCase = true)
            }
            if (sileroFile != null) {
                val vadConfig = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = sileroFile.absolutePath,
                        threshold = 0.5f,
                        minSilenceDuration = 0.9f,
                        minSpeechDuration = 0.25f,
                        windowSize = 512
                    ),
                    sampleRate = SAMPLE_RATE,
                    numThreads = 1,
                    debug = false
                )
                vad = VoiceActivityDetector(
                    config = vadConfig,
                    bufferSizeInSeconds = 30.0f
                )
            }
        }

        status
    }

    /**
     * Transcribes 16 kHz mono float PCM samples completely offline.
     * Uses Silero VAD segmentation when available, otherwise transcribes the trimmed utterance directly.
     */
    suspend fun transcribe(samples: FloatArray): Result<String> = withContext(Dispatchers.Default) {
        if (samples.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No audio recorded"))
        }

        mutex.withLock {
            val status = inspectModelStatus()
            if (!status.hasWhisperModel) {
                return@withContext Result.failure(
                    IllegalStateException("Offline Whisper model files not found in ${status.modelsDirectoryPath}")
                )
            }
        }

        ensureLoaded()

        mutex.withLock {
            val activeRecognizer = recognizer
                ?: return@withContext Result.failure(IllegalStateException("Speech recognizer failed to initialize"))

            val segments = extractSpeechSegments(samples)
            if (segments.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No speech detected"))
            }

            val combined = buildString {
                for (segment in segments) {
                    val stream = activeRecognizer.createStream()
                    try {
                        stream.acceptWaveform(segment, SAMPLE_RATE)
                        activeRecognizer.decode(stream)
                        val text = activeRecognizer.getResult(stream).text.trim()
                        if (text.isNotEmpty()) {
                            if (isNotEmpty()) append(' ')
                            append(text)
                        }
                    } finally {
                        stream.release()
                    }
                }
            }.trim()

            if (combined.isEmpty()) {
                Result.failure(IllegalStateException("Could not recognize any words"))
            } else {
                Result.success(combined)
            }
        }
    }

    private fun extractSpeechSegments(samples: FloatArray): List<FloatArray> {
        val activeVad = vad ?: return listOf(samples)
        activeVad.reset()

        val windowSize = 512
        var offset = 0
        while (offset < samples.size) {
            val end = minOf(offset + windowSize, samples.size)
            val chunk = samples.copyOfRange(offset, end)
            activeVad.acceptWaveform(chunk)
            offset = end
        }
        activeVad.flush()

        val segments = mutableListOf<FloatArray>()
        while (!activeVad.empty()) {
            val segment = activeVad.front()
            if (segment.samples.isNotEmpty()) {
                segments.add(segment.samples)
            }
            activeVad.pop()
        }
        return if (segments.isEmpty()) listOf(samples) else segments
    }

    fun release() {
        recognizer?.release()
        recognizer = null
        vad?.release()
        vad = null
    }

    private fun copyBundledAssetsIfNeeded() {
        val assetFiles = runCatching { context.assets.list("models")?.toList().orEmpty() }
            .getOrDefault(emptyList())
        for (name in assetFiles) {
            val dest = File(modelsDir, name)
            if (!dest.exists() || dest.length() == 0L) {
                runCatching {
                    context.assets.open("models/$name").use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        const val SAMPLE_RATE = 16_000
    }
}
