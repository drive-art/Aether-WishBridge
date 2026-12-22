package com.aether.app.data

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Mutex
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
 */
internal class OfflineSpeech(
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
        scope.launch {
            ensureModelDownloaded()
        }
    }

    /** Initialize the recognizer with downloaded model. */
    private suspend fun ensureModelDownloaded() {
        if (isInitialized) return

        recognitionMutex.withLock {
            if (!modelDir.exists()) modelDir.mkdirs()

            // Download model if not present
            if (!modelFile.exists() || !tokensFile.exists() || !configFile.exists()) {
                _recognitionState.value = RecognitionState.DownloadingModel
                downloadModel()
            }

            // Initialize native recognizer
            initRecognizer()
        }
    }

    /** Download sherpa-onnx model (small streaming model ~50MB). */
    private suspend fun downloadModel() {
        // Model URLs - using small streaming conformer model
        val baseUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-16/"
        val files = mapOf(
            "model.onnx" to "${baseUrl}model.onnx",
            "tokens.txt" to "${baseUrl}tokens.txt",
            "config.json" to "${baseUrl}config.json",
        )

        for ((fileName, url) in files) {
            val file = File(modelDir, fileName)
            if (!file.exists()) {
                downloadFile(url, file)
            }
        }
    }

    private suspend fun downloadFile(urlString: String, file: File) {
        withContext(Dispatchers.IO) {
            val url = URL(urlString)
            val connection = url.openConnection()
            connection.connect()

            val input = connection.getInputStream()
            val output = FileOutputStream(file)

            input.copyTo(output)
            input.close()
            output.close()
        }
    }

    /** Initialize native sherpa-onnx recognizer. */
    private fun initRecognizer() {
        try {
            // Load native library
            System.loadLibrary("sherpa-onnx")

            // Create recognizer via JNI
            recognizerHandle = createRecognizer(
                modelFile.absolutePath,
                tokensFile.absolutePath,
                configFile.absolutePath,
            )

            isInitialized = true
            _recognitionState.value = RecognitionState.Ready

        } catch (e: Exception) {
            Log.e("OfflineSpeech", "Failed to initialize recognizer", e)
            _recognitionState.value = RecognitionState.Error(e.message ?: "Init failed")
        }
    }

    /** Start listening for speech. */
    suspend fun startListening(): RecognitionResult {
        return recognitionMutex.withLock {
            if (!isInitialized) {
                return RecognitionResult.Failure("Recognizer not initialized")
            }

            if (isRecording) {
                return RecognitionResult.Failure("Already recording")
            }

            startAudioRecording()
            startRecognition()

            _recognitionState.value = RecognitionState.Listening
            RecognitionResult.Success
        }
    }

    /** Stop listening and return recognized text. */
    suspend fun stopListening(): RecognitionResult {
        return recognitionMutex.withLock {
            if (!isRecording) {
                return RecognitionResult.Failure("Not recording")
            }

            stopAudioRecording()
            val text = stopRecognition()

            _recognitionState.value = RecognitionState.Ready
            RecognitionResult.Success(text)
        }
    }

    /** Cancel current recognition. */
    suspend fun cancel() {
        recognitionMutex.withLock {
            if (isRecording) {
                stopAudioRecording()
                stopRecognition()
                _recognitionState.value = RecognitionState.Ready
            }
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

        // Start audio feed loop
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
