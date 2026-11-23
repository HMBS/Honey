@file:Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")

package com.aichat.app.core.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TtsEvent {
    data object Done : TtsEvent
    data class Error(val message: String) : TtsEvent
}

class TtsManager(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, String>? = null
    private var generation = 0
    private var expectedUtterances = 0
    private var completedUtterances = 0

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _events = MutableSharedFlow<TtsEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<TtsEvent> = _events.asSharedFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)
                tts?.setOnUtteranceProgressListener(progress)
                pending?.let { (text, language) ->
                    pending = null
                    speak(text, language)
                }
            } else {
                _events.tryEmit(TtsEvent.Error("Android text-to-speech is unavailable."))
            }
        }
    }

    fun speak(text: String, languageTag: String = "en-US") {
        if (text.isBlank()) {
            _events.tryEmit(TtsEvent.Done)
            return
        }
        if (!ready) {
            pending = text to languageTag
            return
        }
        val engine = tts ?: return
        engine.stop()
        generation++
        expectedUtterances = 0
        completedUtterances = 0
        val locale = Locale.forLanguageTag(languageTag.ifBlank { "en-US" })
        val languageResult = engine.setLanguage(locale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        engine.setSpeechRate(1.0f)

        val chunks = chunk(text)
        expectedUtterances = chunks.size
        _speaking.value = true
        chunks.forEachIndexed { index, chunk ->
            val id = "$generation-$index"
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, mode, Bundle(), id)
        }
    }

    fun stop() {
        generation++
        pending = null
        _speaking.value = false
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            _speaking.value = true
        }

        override fun onDone(utteranceId: String?) {
            completedUtterances++
            if (completedUtterances >= expectedUtterances) {
                _speaking.value = false
                _events.tryEmit(TtsEvent.Done)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            _speaking.value = false
            _events.tryEmit(TtsEvent.Error("Text-to-speech playback failed."))
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            _speaking.value = false
            _events.tryEmit(TtsEvent.Error("Text-to-speech playback failed ($errorCode)."))
        }
    }

    private fun chunk(text: String, maxChars: Int = 3_200): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val chunks = mutableListOf<String>()
        val builder = StringBuilder()
        text.split(Regex("(?<=[.!?])\\s+")).forEach { sentence ->
            if (builder.length + sentence.length + 1 > maxChars && builder.isNotEmpty()) {
                chunks += builder.toString().trim()
                builder.clear()
            }
            if (sentence.length > maxChars) {
                sentence.chunked(maxChars).forEach { chunks += it }
            } else {
                builder.append(sentence).append(' ')
            }
        }
        if (builder.isNotBlank()) chunks += builder.toString().trim()
        return chunks.ifEmpty { listOf(text.take(maxChars)) }
    }
}

/**
 * Removes Markdown scaffolding so spoken responses sound natural rather than
 * reading asterisks, backticks and code blocks aloud.
 */
fun String.toSpeechText(): String = this
    .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
    .replace(Regex("`([^`]+)`"), "$1")
    .replace(Regex("!\\[([^]]*)]\\([^)]*\\)"), "$1")
    .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
    .replace(Regex("[#>*_~]"), "")
    .replace(Regex("\\s+"), " ")
    .trim()
