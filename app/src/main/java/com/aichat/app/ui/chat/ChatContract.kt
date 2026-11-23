package com.aichat.app.ui.chat

import com.aichat.app.core.audio.TtsPlaybackState
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.ChatAttachment
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatThread
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.ThreadSummary
import com.aichat.app.domain.model.X402Allowance
import com.aichat.app.ui.shop.ShopUiState

@androidx.compose.runtime.Immutable
data class ChatUiState(
    val threads: List<ChatThread> = emptyList(),
    val threadSummaries: List<ThreadSummary> = emptyList(),
    val seenThreadIds: Set<String> = emptySet(),
    val activeThread: ChatThread? = null,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val activeProvider: ProviderType = ProviderType.OPENAI,
    val configs: Map<ProviderType, ProviderConfig> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    val input: String = "",
    val pendingAttachment: ChatAttachment? = null,
    val isReadingAttachment: Boolean = false,
    val isStreaming: Boolean = false,
    val error: String? = null,
    val voiceMode: Boolean = false,
    val isListening: Boolean = false,
    val isRecording: Boolean = false,
    val isTranscribing: Boolean = false,
    val isSpeaking: Boolean = false,
    val speakingMessageId: String? = null,
    val amplitude: Float = 0f,
    val speechPartial: String = "",
    val ttsPlayback: TtsPlaybackState = TtsPlaybackState.Idle,
    val lastUsage: String? = null,
    /** MCP shelf, basket and Stripe state owned by the shared Honey chat. */
    val shop: ShopUiState = ShopUiState(),
    val x402: X402Allowance = X402Allowance(),
) {
    val activeConfig: ProviderConfig?
        get() = configs[activeProvider]

    val isConfigured: Boolean
        get() = activeConfig?.isConfigured == true

    val displayedMessages: List<ChatMessage>
        get() = streamingMessage?.let { messages + it } ?: messages
}

sealed interface ChatIntent {
    data class InputChanged(val text: String) : ChatIntent
    data class SendText(val text: String) : ChatIntent
    data class AttachDocument(val uri: String) : ChatIntent
    data object RemoveAttachment : ChatIntent
    data object Send : ChatIntent
    data object Stop : ChatIntent
    data object Retry : ChatIntent
    data object NewThread : ChatIntent
    data class SelectThread(val threadId: String) : ChatIntent
    data class DeleteThread(val threadId: String) : ChatIntent
    data class SelectProvider(val provider: ProviderType) : ChatIntent
    data class SelectModel(val model: String) : ChatIntent
    data object ToggleVoiceMode : ChatIntent
    data object MicPressed : ChatIntent
    data class SpeakMessage(val message: ChatMessage) : ChatIntent
    data object StopSpeaking : ChatIntent
    data object PauseSpeaking : ChatIntent
    data object ResumeSpeaking : ChatIntent
    data object ToggleAutoSpeak : ChatIntent
    data class UpdateThreadSettings(
        val systemPrompt: String,
        val temperature: Double,
        val maxTokens: Int,
    ) : ChatIntent
    data object DismissError : ChatIntent
    data class ApproveX402(val messageId: String) : ChatIntent
    data class RaiseX402Cap(val messageId: String) : ChatIntent
    data class RetryX402(val messageId: String) : ChatIntent
}
