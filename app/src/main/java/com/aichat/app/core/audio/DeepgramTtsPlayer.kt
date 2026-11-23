package com.aichat.app.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.aichat.app.core.network.ApiException
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.core.network.toUserMessage
import com.aichat.app.data.provider.JsonMediaType
import com.aichat.app.data.provider.deepgramErrorMessage
import com.aichat.app.data.provider.deepgramSpeakUrl
import com.aichat.app.data.provider.openai.ProviderJson
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
private data class DeepgramSpeechRequest(val text: String)

/** Splits long replies below Deepgram's 2,000-character TTS limit without cutting words. */
internal fun deepgramTextChunks(text: String, limit: Int = 1_800): List<String> {
    if (text.length <= limit) return listOf(text)
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        val hardEnd = minOf(start + limit, text.length)
        if (hardEnd == text.length) {
            chunks += text.substring(start)
            break
        }
        val space = text.lastIndexOf(' ', hardEnd - 1)
        val newline = text.lastIndexOf('\n', hardEnd - 1)
        val cut = maxOf(space, newline).takeIf { it > start } ?: hardEnd
        chunks += text.substring(start, cut)
        start = cut
        while (start < text.length && text[start].isWhitespace()) start++
    }
    return chunks.filter(String::isNotBlank)
}

/**
 * Deepgram Aura-2 client. Requests raw 24 kHz linear16 PCM so playback can
 * start on the first byte instead of waiting for a complete audio file.
 */
class DeepgramTtsPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var call: okhttp3.Call? = null
    private var track: AudioTrack? = null
    private val paused = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)

    private val _state = MutableStateFlow<TtsPlaybackState>(TtsPlaybackState.Idle)
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    fun play(text: String, apiKey: String, voice: String = "aura-2-thalia-en") {
        stop()
        stopped.set(false)
        paused.set(false)
        job = scope.launch {
            try {
                _state.value = TtsPlaybackState.Buffering
                val chunks = deepgramTextChunks(text)
                chunks.forEachIndexed { index, chunk ->
                    if (!isActive || stopped.get()) return@launch
                    playChunk(chunk, apiKey, voice, last = index == chunks.lastIndex)
                }
                if (!stopped.get()) _state.value = TtsPlaybackState.Done
            } catch (t: Throwable) {
                if (!stopped.get()) _state.value = TtsPlaybackState.Error(t.toUserMessage())
            } finally {
                releaseTrack()
            }
        }
    }

    fun pause() {
        if (_state.value == TtsPlaybackState.Playing) {
            paused.set(true)
            runCatching { track?.pause() }
            _state.value = TtsPlaybackState.Paused
        }
    }

    fun resume() {
        if (_state.value == TtsPlaybackState.Paused) {
            paused.set(false)
            runCatching { track?.play() }
            _state.value = TtsPlaybackState.Playing
        }
    }

    fun stop() {
        stopped.set(true)
        paused.set(false)
        runCatching { call?.cancel() }
        call = null
        job?.cancel()
        job = null
        releaseTrack()
        _state.value = TtsPlaybackState.Idle
    }

    suspend fun stopAndWait() {
        stopped.set(true)
        paused.set(false)
        runCatching { call?.cancel() }
        call = null
        job?.cancelAndJoin()
        job = null
        releaseTrack()
        _state.value = TtsPlaybackState.Idle
    }

    private suspend fun playChunk(
        text: String,
        apiKey: String,
        voice: String,
        last: Boolean,
    ) = withContext(Dispatchers.IO) {
        val payload = ProviderJson.encodeToString(DeepgramSpeechRequest(text = text))
        val request = Request.Builder()
            .url(deepgramSpeakUrl(voice))
            .header("Authorization", "Token ${apiKey.trim()}")
            .post(payload.toRequestBody(JsonMediaType))
            .build()

        val activeCall = NetworkClient.streaming.newCall(request)
        call = activeCall
        activeCall.execute().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                throw ApiException(
                    response.code,
                    deepgramErrorMessage(body) ?: "Deepgram speech synthesis failed",
                    body,
                )
            }
            val stream = response.body?.byteStream() ?: error("Empty speech response")
            val minBuffer = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(16_384)

            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuffer * 2)
                .build()

            track = audioTrack
            audioTrack.play()
            _state.value = TtsPlaybackState.Playing
            val buffer = ByteArray(8_192)
            stream.use { input ->
                while (isActive && !stopped.get()) {
                    while (paused.get() && isActive) delay(40)
                    val read = input.read(buffer)
                    if (read <= 0) break
                    audioTrack.write(buffer, 0, read)
                }
            }
            // The stream can end while the AudioTrack still has buffered audio.
            // Leave enough time for that buffer to drain, plus a short tail on
            // the final chunk so the last word is never clipped.
            delay(if (last) FINAL_TAIL_MS else CHUNK_TAIL_MS)
            runCatching { audioTrack.stop() }
            releaseTrack()
        }
        if (call === activeCall) call = null
    }

    private fun releaseTrack() {
        runCatching { track?.pause() }
        runCatching { track?.flush() }
        runCatching { track?.release() }
        track = null
    }

    private companion object {
        const val SAMPLE_RATE = 24_000
        const val CHUNK_TAIL_MS = 800L
        const val FINAL_TAIL_MS = 1_500L
    }
}
