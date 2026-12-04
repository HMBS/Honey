package com.aichat.app.core.audio

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data object Listening : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Final(val text: String) : SpeechEvent
    data class Amplitude(val level: Float) : SpeechEvent
    data class Error(val message: String) : SpeechEvent
}

/**
 * Thin, lifecycle-safe wrapper around Android's SpeechRecognizer with optional
 * continuous listening and an amplitude signal for the waveform visualizer.
 */
class SpeechRecognizerManager(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var continuous = false
    private var language = "en-US"
    private var onDevice = false
    private var stopped = true
    private var segmentedSession = false
    private var finalEmitted = false
    private var usingOnDevice = false
    // Remembered for this manager's lifetime so a missing on-device language pack
    // is not retried (and rejected) on every dictation turn.
    private var onDeviceUnavailableFor: String? = null
    private var languageFallbackTried = false
    private val forceStop = Runnable {
        if (!finalEmitted && !stopped) stop()
    }

    private val _events = MutableSharedFlow<SpeechEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<SpeechEvent> = _events.asSharedFlow()

    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(languageTag: String = "en-US", continuous: Boolean = false, preferOnDevice: Boolean = false) {
        this.language = languageTag.ifBlank { "en-US" }
        this.continuous = continuous
        this.onDevice = preferOnDevice
        main.removeCallbacks(forceStop)
        main.post {
            stopped = false
            finalEmitted = false
            languageFallbackTried = false
            // Android 13+ can keep one recognition session open across pauses. Without it
            // the system recognizer ends after each silence timeout and every restart plays
            // its start cue, which is heard as a repeating beep while the user is idle.
            segmentedSession = continuous && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ensureRecognizer()
            val intent = recognitionIntent()
            runCatching { recognizer?.startListening(intent) }
                .onFailure { _events.tryEmit(SpeechEvent.Error(it.message ?: "Speech recognition is unavailable.")) }
        }
    }

    fun stop() {
        stopped = true
        main.removeCallbacks(forceStop)
        main.post {
            _listening.value = false
            runCatching { recognizer?.stopListening() }
        }
    }

    fun cancel() {
        stopped = true
        main.removeCallbacks(forceStop)
        main.post {
            _listening.value = false
            runCatching { recognizer?.cancel() }
        }
    }

    fun destroy() {
        stopped = true
        main.removeCallbacks(forceStop)
        main.post {
            runCatching { recognizer?.destroy() }
            recognizer = null
            _listening.value = false
        }
    }

    private fun recognitionIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        if (continuous) {
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS)
            if (segmentedSession) {
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, true)
            }
        }
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        usingOnDevice = preferOnDeviceRecognizer() && onDeviceUnavailableFor != language
        recognizer = if (usingOnDevice) {
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }
                .getOrElse {
                    usingOnDevice = false
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }.also { it.setRecognitionListener(listener) }
    }

    /**
     * The on-device recognizer can be installed while still lacking the model for the
     * requested language (Google reports this as error 13, LANGUAGE_PACK_ERROR). Retry
     * once with the regular device recognizer instead of failing the whole turn.
     */
    private fun fallBackToSystemRecognizer() {
        onDeviceUnavailableFor = language
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        usingOnDevice = false
        // The fallback service may not implement Android 13 segmented sessions.
        segmentedSession = false
        ensureRecognizer()
        _events.tryEmit(
            SpeechEvent.Error("On-device speech for $language isn't installed. Using the device's speech service."),
        )
        runCatching { recognizer?.startListening(recognitionIntent()) }
            .onFailure { _events.tryEmit(SpeechEvent.Error(it.message ?: "Speech recognition is unavailable.")) }
    }

    private fun preferOnDeviceRecognizer(): Boolean =
        onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    private fun isLanguageError(error: Int): Boolean =
        error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _listening.value = true
            _events.tryEmit(SpeechEvent.Ready)
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _events.tryEmit(SpeechEvent.Amplitude(normalized))
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _listening.value = false
            // Some RecognitionService implementations keep the session open after
            // end-of-speech and never deliver a final result until stopListening()
            // is called. Force a final result for hands-free turns if the service
            // has not already delivered one.
            if (continuous) main.postDelayed(forceStop, FORCE_STOP_DELAY_MS)
        }

        override fun onError(error: Int) {
            main.removeCallbacks(forceStop)
            _listening.value = false
            // Errors delivered while tearing a session down are expected and should not
            // surface as a snackbar after the user exits voice mode.
            if (stopped) return
            // Hands-free mode silently waits for the next tap after an idle timeout instead
            // of restarting the recognizer. Restarting here is what produced the beep loop.
            if (continuous && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                return
            }
            if (isLanguageError(error)) {
                if (usingOnDevice && !languageFallbackTried) {
                    languageFallbackTried = true
                    fallBackToSystemRecognizer()
                    return
                }
            }
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NETWORK -> "Speech recognition needs a network connection."
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition timed out."
                SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Try again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
                SpeechRecognizer.ERROR_SERVER -> "Speech service error."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Speech recognition doesn't support $language."
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "The $language speech language pack isn't installed. Download it in the Google app's offline speech settings."
                else -> "Speech recognition error ($error)."
            }
            _events.tryEmit(SpeechEvent.Error(message))
        }

        override fun onResults(results: Bundle?) {
            main.removeCallbacks(forceStop)
            _listening.value = false
            emitFinal(results)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (text.isNotBlank()) _events.tryEmit(SpeechEvent.Partial(text))
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        override fun onSegmentResults(segmentResults: Bundle) {
            // A segment ends on a natural pause but the session itself keeps listening,
            // so the recognizer no longer has to be restarted (and beep) in between.
            _listening.value = true
            emitFinal(segmentResults)
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        override fun onEndOfSegmentedSession() {
            _listening.value = false
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun emitFinal(results: Bundle?) {
        if (finalEmitted) return
        val text = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (text.isBlank()) return
        main.removeCallbacks(forceStop)
        finalEmitted = true
        _events.tryEmit(SpeechEvent.Final(text))
    }

    private companion object {
        const val COMPLETE_SILENCE_MS = 3_000L
        const val POSSIBLY_COMPLETE_SILENCE_MS = 2_000L
        const val FORCE_STOP_DELAY_MS = 1_200L
    }
}
