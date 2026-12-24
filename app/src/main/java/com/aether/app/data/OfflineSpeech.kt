package com.aether.app.data

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URL
import java.nio.ByteBuffer
import java.nio.channels.Channels

/**
 * Offline speech recognition using sherpa-onnx.
 * Replaces Gboard dependency for voice input.
 * Toggle offlineSpeechEnabled is OFF by default; TTS and dictation are unaffected.
 */
class OfflineSpeech(
    private val context: Context,
    private val settings: SettingsRepository,
) {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val recognitionMutex = Mutex()
    private val _recognitionState = MutableStateFlow<RecognitionState>(RecognitionState.Idle)
    val recognitionState = _recognitionState.asStateFlow()

    private val modelDir by lazy { File(context.filesDir, "sherpa-onnx") }
    private val modelFile by lazy { File(modelDir, "model.onnx") }
    private val tokensFile by lazy { File(modelDir, "tokens.txt") }
    private val configFile by lazy { File(modelDir, "config.json") }

    // Audio recording
    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private val audioBuffer = ByteBuffer.allocateDirect(4096)

    // sherpa-onnx native library
    private var recognizerHandle: Long = 0
    private var isInitialized = false

    init {
        _recognitionState.value = RecognitionState.Idle
    }

    /** Check if model files are present. */
    fun isModelAvailable(): Boolean {
        return modelFile.exists() && tokensFile.exists() && configFile.exists()
    }

    /** Initialize recognizer if model available. */
    suspend fun initialize(): Boolean = recognitionMutex.withLock {
        if (isInitialized) return@withLock true
        if (!isModelAvailable()) {
            _recognitionState.value = RecognitionState.Error("Model not downloaded")
            return@withLock false
        }
        return try {
            recognizerHandle = createRecognizer(modelFile.absolutePath, tokensFile.absolutePath, configFile.absolutePath)
            isInitialized = recognizerHandle != 0L
            if (isInitialized) _recognitionState.value = RecognitionState.Ready
            else _recognitionState.value = RecognitionState.Error("Failed to create recognizer")
            isInitialized
        } catch (e: Exception) {
            Log.e("OfflineSpeech", "Initialization failed", e)
            _recognitionState.value = RecognitionState.Error(e.message ?: "Unknown error")
            false
        }
    }

    /** Start recognition. */
    suspend fun startRecognition() = recognitionMutex.withLock {
        if (!isInitialized) {
            if (!initialize()) return@withLock
        }
        _recognitionState.value = RecognitionState.Listening
        startAudioRecording()
        startRecognitionNative()
    }

    /** Stop recognition and return text. */
    suspend fun stopRecognition(): String = recognitionMutex.withLock {
        stopAudioRecording()
        val result = stopRecognitionNative()
        _recognitionState.value = RecognitionState.Ready
        result
    }

    /** Cancel recognition. */
    suspend fun cancel() = recognitionMutex.withLock {
        stopAudioRecording()
        _recognitionState.value = RecognitionState.Ready
    }

    /** Download model files. */
    suspend fun downloadModel(url: String): Boolean = withContext(Dispatchers.IO) {
        _recognitionState.value = RecognitionState.DownloadingModel
        try {
            modelDir.mkdirs()
            // Download model, tokens, config
            URL(url).openStream().use { input ->
                FileOutputStream(modelFile).use { output ->
                    input.copyTo(output)
                }
            }
            _recognitionState.value = RecognitionState.Ready
            true
        } catch (e: Exception) {
            Log.e("OfflineSpeech", "Download failed", e)
            _recognitionState.value = RecognitionState.Error(e.message ?: "Download failed")
            false
        }
    }

    private fun startAudioRecording() {
        val sampleRate = 16000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat) * 2

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize,
        )

        audioRecord?.startRecording()
        isRecording = true

        scope.launch {
            while (isRecording) {
                val read = audioRecord?.read(audioBuffer, audioBuffer.capacity()) ?: 0
                if (read > 0) {
                    feedAudio(audioBuffer, read)
                }
            }
        }
    }

    private fun stopAudioRecording() {
        isRecording = false
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
    }

    private fun startRecognitionNative() {
        if (isInitialized) startRecognition()
    }

    private fun stopRecognitionNative(): String {
        return if (isInitialized) stopRecognition() else ""
    }

    /** Native JNI methods. */
    external fun createRecognizer(modelPath: String, tokensPath: String, configPath: String): Long
    external fun feedAudio(buffer: ByteBuffer, length: Int)
    external fun startRecognition()
    external fun stopRecognition(): String
    external fun destroyRecognizer(handle: Long)

    companion object {
        init {
            try {
                System.loadLibrary("sherpa-onnx")
            } catch (e: Exception) {
                Log.w("OfflineSpeech", "sherpa-onnx library not loaded yet")
            }
        }
    }
}

sealed class RecognitionState {
    object Idle : RecognitionState()
    object DownloadingModel : RecognitionState()
    object Ready : RecognitionState()
    object Listening : RecognitionState()
    data class Error(val message: String) : RecognitionState()
}

sealed class RecognitionResult {
    data class Success(val text: String) : RecognitionResult()
    data class Failure(val reason: String) : RecognitionResult()
}
