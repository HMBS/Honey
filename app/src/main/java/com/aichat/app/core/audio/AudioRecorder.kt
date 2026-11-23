package com.aichat.app.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Records 16 kHz mono PCM and wraps it in a WAV container for Whisper.
 */
class AudioRecorder(
    private val cacheDir: File,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private var job: Job? = null

    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private var lastFile: File? = null

    @SuppressLint("MissingPermission")
    fun start(): Result<File> {
        if (running.get()) return lastFile?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("Recorder is already running"))
        val file = File(cacheDir, "voice-${System.currentTimeMillis()}.wav")
        val bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
            .coerceAtLeast(BUFFER_BYTES * 2)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL,
                ENCODING,
                bufferSize,
            )
        } catch (t: Throwable) {
            return Result.failure(t)
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return Result.failure(IllegalStateException("Microphone is unavailable."))
        }

        running.set(true)
        _recording.value = true
        lastFile = file
        job = scope.launch {
            val out = FileOutputStream(file)
            var pcmBytes = 0L
            try {
                out.write(ByteArray(WAV_HEADER_SIZE))
                recorder.startRecording()
                val buffer = ShortArray(BUFFER_BYTES / 2)
                val bytes = ByteBuffer.allocate(BUFFER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
                while (running.get() && isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) continue
                    bytes.clear()
                    for (i in 0 until read) bytes.putShort(buffer[i])
                    out.write(bytes.array(), 0, read * 2)
                    pcmBytes += read * 2

                    var sum = 0.0
                    for (i in 0 until read) {
                        val sample = buffer[i] / 32768.0
                        sum += sample * sample
                    }
                    val rms = sqrt(sum / read.coerceAtLeast(1))
                    _amplitude.value = (rms * 6.0).coerceIn(0.0, 1.0).toFloat()
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { out.close() }
                writeHeader(file, pcmBytes)
                _recording.value = false
                _amplitude.value = 0f
                running.set(false)
            }
        }
        return Result.success(file)
    }

    suspend fun stopAndGetFile(): File? {
        if (!running.get()) return lastFile
        running.set(false)
        job?.join()
        return lastFile?.takeIf { it.exists() && it.length() > WAV_HEADER_SIZE }
    }

    fun cancel() {
        running.set(false)
        job?.cancel()
        _recording.value = false
        _amplitude.value = 0f
    }

    private fun writeHeader(file: File, pcmBytes: Long) {
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write("RIFF".toByteArray())
                raf.write(intLe((36 + pcmBytes).toInt()))
                raf.write("WAVE".toByteArray())
                raf.write("fmt ".toByteArray())
                raf.write(intLe(16))
                raf.write(shortLe(1)) // PCM
                raf.write(shortLe(CHANNELS))
                raf.write(intLe(SAMPLE_RATE))
                raf.write(intLe(SAMPLE_RATE * CHANNELS * 2))
                raf.write(shortLe(CHANNELS * 2))
                raf.write(shortLe(16))
                raf.write("data".toByteArray())
                raf.write(intLe(pcmBytes.toInt()))
            }
        }
    }

    private fun intLe(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun shortLe(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNELS = 1
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val BUFFER_BYTES = 8_192
        const val WAV_HEADER_SIZE = 44
    }
}
