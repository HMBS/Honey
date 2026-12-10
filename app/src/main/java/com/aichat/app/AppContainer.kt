package com.aichat.app

import android.content.Context
import com.aichat.app.core.audio.AppSoundEffects
import com.aichat.app.core.audio.AudioRecorder
import com.aichat.app.core.audio.DeepgramTtsPlayer
import com.aichat.app.core.audio.OpenAiTtsPlayer
import com.aichat.app.core.audio.SpeechRecognizerManager
import com.aichat.app.core.audio.TtsManager
import com.aichat.app.core.database.DatabaseFactory
import com.aichat.app.core.documents.DocumentReader
import com.aichat.app.core.network.NetworkClient
import com.aichat.app.core.network.SseStreamer
import com.aichat.app.core.security.KeyStoreManager
import com.aichat.app.core.security.OAuthManager
import com.aichat.app.data.provider.DeepgramClient
import com.aichat.app.data.provider.ProviderClientFactory
import com.aichat.app.data.provider.WhisperClient
import com.aichat.app.data.repository.AuthRepository
import com.aichat.app.data.repository.ChatRepository
import com.aichat.app.data.repository.DeepgramCredentials
import com.aichat.app.data.repository.HermesConnectionStore
import com.aichat.app.data.repository.SettingsRepository
import com.aichat.app.data.repository.WalletRepository
import com.aichat.app.data.shop.ShopConnectionTester
import com.aichat.app.data.x402.DebugX402Signer
import com.aichat.app.data.x402.X402Service
import com.aichat.app.domain.usecase.ContextPruner
import com.aichat.app.domain.usecase.StreamMessageUseCase
import com.aichat.app.domain.usecase.TranscribeAudioUseCase

/**
 * Manual dependency container. Keeping it explicit makes the graph easy to
 * reason about and avoids reflection-based DI in a single-module app.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val keyStore = KeyStoreManager(appContext)
    val settings = SettingsRepository(appContext, keyStore.prefs)
    val wallet = WalletRepository(appContext, keyStore.prefs)
    val database = DatabaseFactory.create(appContext, keyStore)
    val chat = ChatRepository(database)
    val documents = DocumentReader(appContext)

    private val sse = SseStreamer(NetworkClient.streaming)
    val providerClients = ProviderClientFactory(sse)
    val auth = AuthRepository(keyStore.prefs, settings, providerClients)
    val hermes = HermesConnectionStore(keyStore.prefs)

    val contextPruner = ContextPruner()
    val streamMessage = StreamMessageUseCase(providerClients, contextPruner)
    val deepgramCredentials = DeepgramCredentials(keyStore.prefs)
    val deepgram = DeepgramClient()
    val transcribeAudio = TranscribeAudioUseCase(
        whisper = WhisperClient(),
        deepgram = deepgram,
        auth = auth,
        deepgramCredentials = deepgramCredentials,
        settings = settings,
    )

    val audioRecorder = AudioRecorder(appContext.cacheDir)
    val sounds = AppSoundEffects(appContext)
    val speechRecognizer = SpeechRecognizerManager(appContext)
    val tts = TtsManager(appContext)
    val openAiTts = OpenAiTtsPlayer()
    val deepgramTts = DeepgramTtsPlayer()
    val oauth = OAuthManager(keyStore.prefs)
    val shopConnections = ShopConnectionTester()
    val x402 = X402Service(wallet, signer = DebugX402Signer)
}
