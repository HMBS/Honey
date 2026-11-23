package com.aichat.app.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.core.network.toUserMessage
import com.aichat.app.data.provider.JsonMediaType
import com.aichat.app.data.provider.OpenAiProtocol
import com.aichat.app.data.provider.openai.ProviderJson
import com.aichat.app.data.provider.providerErrorMessage
import com.aichat.app.domain.model.ProviderConfig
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

sealed interface TtsPlaybackState {
    data object Idle : TtsPlaybackState
    data object Buffering : TtsPlaybackState
    data object Playing : TtsPlaybackState
    data object Paused : TtsPlaybackState
    data object Done : TtsPlaybackState
    data class Error(val message: String) : TtsPlaybackState
}

@Serializable
private data class SpeechRequest(
    val model: String,
    val input: String,
    val voice: String,
    val response_format: String = "pcm",
)

/**
 * OpenAI /v1/audio/speech client that writes raw PCM into a streaming AudioTrack,
 * so playback starts before the full response has downloaded.
 */
class OpenAiTtsPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var call: okhttp3.Call? = null
    private var track: AudioTrack? = null
    private val paused = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)

    private val _state = MutableStateFlow<TtsPlaybackState>(TtsPlaybackState.Idle)
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    fun play(text: String, config: ProviderConfig, voice: String = "alloy", model: String = "tts-1") {
        stop()
        stopped.set(false)
        paused.set(false)
        job = scope.launch {
            try {
                _state.value = TtsPlaybackState.Buffering
                val chunks = text.chunked(3_500)
                chunks.forEachIndexed { index, chunk ->
                    if (!isActive || stopped.get()) return@launch
                    playChunk(
                        chunk,
                        config,
                        voice,
                        model,
                        first = index == 0,
                        last = index == chunks.lastIndex,
                    )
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
        config: ProviderConfig,
        voice: String,
        model: String,
        first: Boolean,
        last: Boolean,
    ) = withContext(Dispatchers.IO) {
        val root = OpenAiProtocol.chatUrl(config.baseUrl).removeSuffix("/chat/completions")
        val payload = ProviderJson.encodeToString(
            SpeechRequest(model = model, input = text, voice = voice),
        )
        val request = Request.Builder()
            .url("$root/audio/speech")
            .header("Authorization", "Bearer ${config.effectiveToken}")
            .post(payload.toRequestBody(JsonMediaType))
            .build()

        val activeCall = NetworkClient.streaming.newCall(request)
        call = activeCall
        activeCall.execute().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                throw com.aichat.app.core.network.ApiException(
                    response.code,
                    providerErrorMessage(body) ?: "Speech synthesis failed",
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
            // Give the hardware buffer time to drain, plus a short tail on the
            // final chunk so the last word is never clipped.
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
