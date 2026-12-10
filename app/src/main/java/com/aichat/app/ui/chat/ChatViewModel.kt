package com.aichat.app.ui.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aichat.app.AppContainer
import com.aichat.app.core.audio.SpeechEvent
import com.aichat.app.core.audio.TtsEvent
import com.aichat.app.core.audio.TtsPlaybackState
import com.aichat.app.core.audio.toSpeechText
import com.aichat.app.core.network.toUserMessage
import com.aichat.app.data.shop.PaymentConsentArtifact
import com.aichat.app.data.shop.ShopProduct
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.data.x402.X402Quote
import com.aichat.app.data.x402.X402QuoteResult
import com.aichat.app.data.x402.X402Result
import com.aichat.app.data.x402.X402Service
import com.aichat.app.domain.model.ChatAttachment
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.ChatThread
import com.aichat.app.domain.model.MessageRole
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.SttEngine
import com.aichat.app.domain.model.StreamEvent
import com.aichat.app.domain.model.TtsEngine
import com.aichat.app.domain.model.X402Charge
import com.aichat.app.domain.model.X402_CHARGE_FAILED
import com.aichat.app.domain.model.X402_CHARGE_PAID
import com.aichat.app.domain.model.formatUsd
import com.aichat.app.domain.usecase.personalContextFor
import com.aichat.app.ui.shop.ShopAssistant
import com.aichat.app.ui.shop.ShopChatAction
import com.aichat.app.ui.shop.ShopIntent
import com.aichat.app.ui.shop.ShopReply
import com.aichat.app.ui.shop.ShopSession
import com.aichat.app.ui.shop.toWalletPayment
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ChatViewModel(private val container: AppContainer) : ViewModel() {
    private val chat = container.chat
    private val auth = container.auth
    private val settingsRepo = container.settings
    private val wallet = container.wallet
    private val shop = ShopSession(settingsRepo, viewModelScope)

    private val _state = MutableStateFlow(
        ChatUiState(
            activeProvider = auth.activeProvider.value,
            configs = auth.configs.value,
            settings = settingsRepo.settings.value,
        ),
    )
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var activeThreadId: String? = null
    private var messagesJob: Job? = null
    private var threadJob: Job? = null
    private var sendJob: Job? = null
    private var streamJob: Job? = null
    private var voiceListenJob: Job? = null
    private var transcriptionJob: Job? = null
    private var recordingTimeout: Job? = null
    private var speechRequested = false
    private var listeningCuePlayed = false
    private val selectionMutex = Mutex()

    init {
        observeThreads()
        observeThreadSummaries()
        observePreferences()
        observeShop()
        observeAudio()
        observeTts()
        observeX402()
    }

    fun onIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.InputChanged -> _state.update { it.copy(input = intent.text) }
            is ChatIntent.SendText -> sendText(intent.text)
            is ChatIntent.AttachDocument -> attachDocument(intent.uri)
            ChatIntent.RemoveAttachment -> _state.update { it.copy(pendingAttachment = null) }
            ChatIntent.Send -> sendCurrentInput()
            ChatIntent.Stop -> stopGeneration()
            ChatIntent.Retry -> retryLast()
            ChatIntent.NewThread -> createThread()
            is ChatIntent.SelectThread -> selectThread(intent.threadId)
            is ChatIntent.DeleteThread -> deleteThread(intent.threadId)
            is ChatIntent.SelectProvider -> selectProvider(intent.provider)
            is ChatIntent.SelectModel -> selectModel(intent.model)
            ChatIntent.ToggleVoiceMode -> toggleVoiceMode()
            ChatIntent.MicPressed -> onMicPressed()
            is ChatIntent.SpeakMessage -> speak(intent.message.content, intent.message.id)
            ChatIntent.StopSpeaking -> stopSpeaking()
            ChatIntent.PauseSpeaking -> pauseSpeaking()
            ChatIntent.ResumeSpeaking -> resumeSpeaking()
            ChatIntent.ToggleAutoSpeak -> settingsRepo.update { it.copy(autoSpeak = !it.autoSpeak) }
            is ChatIntent.UpdateThreadSettings -> updateThreadSettings(intent)
            ChatIntent.DismissError -> _state.update { it.copy(error = null) }
            is ChatIntent.ApproveX402 -> approveX402(intent.messageId)
            is ChatIntent.RaiseX402Cap -> raiseX402Cap(intent.messageId)
            is ChatIntent.RetryX402 -> retryX402(intent.messageId)
        }
    }

    private fun observeThreads() {
        viewModelScope.launch {
            chat.observeThreads().collect { threads ->
                val active = activeThreadId
                _state.update { it.copy(threads = threads) }
                if (active != null && threads.none { it.id == active }) {
                    messagesJob?.cancel()
                    threadJob?.cancel()
                    activeThreadId = null
                    _state.update {
                        it.copy(activeThread = null, messages = emptyList(), streamingMessage = null)
                    }
                }
            }
        }
    }

    private fun observeThreadSummaries() {
        viewModelScope.launch {
            chat.observeThreadSummaries().collect { summaries ->
                _state.update { it.copy(threadSummaries = summaries) }
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            auth.configs.collect { configs -> _state.update { it.copy(configs = configs) } }
        }
        viewModelScope.launch {
            auth.activeProvider.collect { provider -> _state.update { it.copy(activeProvider = provider) } }
        }
        viewModelScope.launch {
            settingsRepo.settings.collect { settings -> _state.update { it.copy(settings = settings) } }
        }
    }

    private fun observeShop() {
        viewModelScope.launch {
            shop.state.collect { shopState ->
                _state.update { it.copy(shop = shopState) }
            }
        }
    }

    private fun observeX402() {
        viewModelScope.launch {
            wallet.state.collect { walletState ->
                _state.update { it.copy(x402 = walletState.x402) }
            }
        }
    }

    private fun observeAudio() {
        viewModelScope.launch {
            container.speechRecognizer.listening.collect { listening ->
                _state.update { it.copy(isListening = listening) }
            }
        }
        viewModelScope.launch {
            container.speechRecognizer.events.collect { event ->
                when (event) {
                    is SpeechEvent.Partial -> _state.update { it.copy(speechPartial = event.text) }
                    is SpeechEvent.Final -> {
                        _state.update { it.copy(speechPartial = "") }
                        if (_state.value.voiceMode) {
                            container.speechRecognizer.stop()
                            stopSpeaking()
                            sendText(event.text)
                        } else {
                            _state.update { it.copy(input = event.text) }
                        }
                    }
                    is SpeechEvent.Amplitude -> _state.update { it.copy(amplitude = event.level) }
                    is SpeechEvent.Error -> _state.update { it.copy(error = event.message) }
                    SpeechEvent.Ready, SpeechEvent.Listening -> Unit
                }
            }
        }
        viewModelScope.launch {
            container.audioRecorder.recording.collect { recording ->
                _state.update { it.copy(isRecording = recording) }
            }
        }
        viewModelScope.launch {
            container.audioRecorder.amplitude.collect { amplitude ->
                if (_state.value.isRecording) _state.update { it.copy(amplitude = amplitude) }
            }
        }
    }

    private fun observeTts() {
        viewModelScope.launch {
            container.tts.speaking.collect { speaking ->
                if (_state.value.settings.ttsEngine == TtsEngine.ANDROID) {
                    _state.update { it.copy(isSpeaking = speaking) }
                }
            }
        }
        viewModelScope.launch {
            container.tts.events.collect { event ->
                when (event) {
                    TtsEvent.Done -> onSpeechFinished()
                    is TtsEvent.Error -> {
                        _state.update { it.copy(error = event.message) }
                        onSpeechFinished()
                    }
                }
            }
        }
        observeCloudPlayback(container.openAiTts.state)
        observeCloudPlayback(container.deepgramTts.state)
    }

    private fun observeCloudPlayback(states: StateFlow<TtsPlaybackState>) {
        viewModelScope.launch {
            states.collect { playback ->
                val speaking = playback is TtsPlaybackState.Buffering ||
                    playback is TtsPlaybackState.Playing ||
                    playback is TtsPlaybackState.Paused
                _state.update { it.copy(ttsPlayback = playback, isSpeaking = speaking) }
                when (playback) {
                    TtsPlaybackState.Done -> onSpeechFinished()
                    is TtsPlaybackState.Error -> {
                        _state.update { it.copy(error = playback.message) }
                        onSpeechFinished()
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun openThread(threadId: String) {
        _state.update { it.copy(seenThreadIds = it.seenThreadIds + threadId) }
        activeThreadId = threadId
        messagesJob?.cancel()
        threadJob?.cancel()
        _state.update { it.copy(streamingMessage = null, messages = emptyList(), lastUsage = null) }

        threadJob = viewModelScope.launch {
            chat.observeThread(threadId).collect { thread ->
                _state.update { it.copy(activeThread = thread) }
                if (thread == null && activeThreadId == threadId) {
                    activeThreadId = null
                    _state.update { it.copy(messages = emptyList(), streamingMessage = null) }
                }
            }
        }
        messagesJob = viewModelScope.launch {
            chat.observeMessages(threadId).collect { messages ->
                _state.update { it.copy(messages = messages) }
            }
        }
    }

    private fun createThread() {
        viewModelScope.launch {
            selectionMutex.withLock {
                val current = _state.value
                // Re-use the empty thread already on screen so repeated "new chat"
                // taps do not litter the list with blank conversations.
                if (current.activeThread != null &&
                    current.messages.isEmpty() &&
                    current.streamingMessage == null
                ) {
                    return@withLock
                }
                // Also adopt any older blank thread instead of adding another.
                val staleEmpty = current.threadSummaries.firstOrNull { it.messageCount == 0 }
                if (staleEmpty != null) {
                    openThread(staleEmpty.thread.id)
                    return@withLock
                }
                val thread = createThreadInternal()
                openThread(thread.id)
            }
        }
    }

    private suspend fun createThreadInternal(): ChatThread {
        val settings = settingsRepo.settings.value
        return chat.createThread(
            systemPrompt = settings.defaultSystemPrompt,
            temperature = settings.temperature,
            maxTokens = settings.maxTokens,
        )
    }

    private fun selectThread(threadId: String) {
        _state.update { it.copy(seenThreadIds = it.seenThreadIds + threadId) }
        if (threadId == activeThreadId) return
        stopGeneration()
        stopSpeaking()
        viewModelScope.launch {
            selectionMutex.withLock { openThread(threadId) }
        }
    }

    private fun deleteThread(threadId: String) {
        viewModelScope.launch {
            if (threadId == activeThreadId) {
                stopGeneration()
                stopSpeaking()
                activeThreadId = null
                messagesJob?.cancel()
                threadJob?.cancel()
            }
            chat.deleteThread(threadId)
            val next = _state.value.threads.firstOrNull { it.id != threadId }
            if (threadId == activeThreadId || activeThreadId == null) {
                if (next != null) openThread(next.id) else {
                    val created = createThreadInternal()
                    openThread(created.id)
                }
            }
        }
    }

    private fun sendCurrentInput() {
        val current = _state.value
        val text = current.input.trim()
        val attachment = current.pendingAttachment
        if (text.isNotBlank() || attachment != null) sendText(text, attachment)
    }

    private fun sendText(text: String, attachment: ChatAttachment? = null) {
        if ((text.isBlank() && attachment == null) || _state.value.isStreaming) return
        sendJob = viewModelScope.launch {
            val thread = _state.value.activeThread ?: run {
                val created = createThreadInternal()
                openThread(created.id)
                created
            }
            val activeConfig = auth.config(_state.value.activeProvider)

            val userMessage = ChatMessage(
                id = UUID.randomUUID().toString(),
                threadId = thread.id,
                role = MessageRole.USER,
                content = text,
                provider = activeConfig.provider,
                model = activeConfig.model,
                attachment = attachment,
            )
            chat.insertMessage(userMessage)
            if (chat.messageCount(thread.id) <= 1) {
                chat.autoTitle(thread.id, text.ifBlank { attachment?.name ?: "Document" })
            }
            _state.update { it.copy(input = "", pendingAttachment = null, error = null, lastUsage = null) }

            // A premium API request is negotiated over HTTP 402 before the
            // model provider is contacted. The receipt or consent card lives in
            // the same conversation turn.
            if (attachment == null && X402Intent.isPaymentRequest(text)) {
                handleX402Message(thread, userMessage.createdAt)
                return@launch
            }

            // Product mentions and shop questions are answered from the
            // merchant's MCP shelf, before any provider is contacted. This is
            // what makes the combined Honey tab provider-independent.
            if (attachment == null &&
                settingsRepo.settings.value.shopMcpServerUrl.isNotBlank() &&
                ShopIntent.isShopCandidate(text, shop.state.value.products) &&
                answerShopMessage(thread, text, userMessage.createdAt)
            ) {
                return@launch
            }

            val config = activeConfig
            if (!config.isConfigured) {
                _state.update {
                    it.copy(error = "Add an API key for ${config.provider.displayName} in Settings before sending.")
                }
                return@launch
            }

            val history = chat.getMessages(thread.id)
            startStream(thread, history, config)
        }
    }

    /**
     * Answer a shop line from the local shelf assistant, falling back to the
     * merchant's MCP search for names the local aliases do not know. Returns
     * false only when the line is not really a shop request and normal AI chat
     * should handle it.
     */
    private suspend fun answerShopMessage(thread: ChatThread, input: String, after: Long): Boolean {
        val snapshot = shop.state.value
        val recentProducts = chat.getMessages(thread.id)
            .lastOrNull { it.role == MessageRole.ASSISTANT && it.shopProducts.isNotEmpty() }
            ?.shopProducts
            .orEmpty()
        val local = if (snapshot.products.isNotEmpty()) {
            ShopAssistant.reply(input, snapshot.products, snapshot.basket, recentProducts)
        } else {
            null
        }
        if (local != null && !local.fallback) {
            insertShopAnswer(thread, local, snapshot.products, after)
            return true
        }

        val loading = startShopLoading(thread)
        try {
            var products = snapshot.products
            if (products.isEmpty()) {
                val catalog = shop.ensureCatalog()
                products = catalog.getOrElse { error ->
                    if (!ShopIntent.isExplicit(input)) return false
                    insertShopAnswer(
                        thread,
                        ShopReply(
                            "I can't reach the merchant's shelf right now. ${error.toUserMessage()}",
                        ),
                        products,
                        after,
                    )
                    return true
                }
                val retry = ShopAssistant.reply(input, products, snapshot.basket)
                if (!retry.fallback) {
                    insertShopAnswer(thread, retry, products, after)
                    return true
                }
            }

            val matches = shop.searchProducts(input).getOrElse { error ->
                if (!ShopIntent.isExplicit(input)) return false
                insertShopAnswer(
                    thread,
                    ShopReply("I can't reach the merchant's shelf right now. ${error.toUserMessage()}"),
                    products,
                    after,
                )
                return true
            }
            if (matches.isEmpty()) {
                if (!ShopIntent.isExplicit(input)) return false
                insertShopAnswer(
                    thread,
                    ShopReply("I couldn't find that on the shelf. Try another product or ask what's on the shelf."),
                    products,
                    after,
                )
                return true
            }

            val known = (products + matches).distinctBy { it.id }
            insertShopAnswer(thread, ShopAssistant.replyToMatches(input, matches), known, after)
            return true
        } finally {
            if (loading) stopShopLoading()
        }
    }

    private fun startShopLoading(thread: ChatThread): Boolean {
        if (_state.value.isStreaming) return false
        _state.update {
            it.copy(
                isStreaming = true,
                streamingMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    threadId = thread.id,
                    role = MessageRole.ASSISTANT,
                    content = "",
                    isStreaming = true,
                ),
            )
        }
        return true
    }

    private fun stopShopLoading() {
        _state.update { it.copy(isStreaming = false, streamingMessage = null) }
    }

    private suspend fun insertShopAnswer(
        thread: ChatThread,
        reply: ShopReply,
        products: List<ShopProduct>,
        after: Long,
    ) {
        val effectiveReply = if (reply.autoAddProductIds.isNotEmpty()) {
            val added = shop.addProducts(reply.autoAddProductIds)
            val current = shop.state.value
            ShopAssistant.confirmAdded(added, current.products, current.basket)
        } else {
            reply
        }
        val byId = (products + shop.state.value.products)
            .distinctBy { it.id }
            .associateBy { it.id }
        val action = effectiveReply.action as? ShopChatAction.AddToBasket
        val messageId = UUID.randomUUID().toString()
        chat.insertMessage(
            ChatMessage(
                id = messageId,
                threadId = thread.id,
                role = MessageRole.ASSISTANT,
                content = effectiveReply.text,
                createdAt = System.currentTimeMillis().coerceAtLeast(after + 1),
                shopProducts = effectiveReply.productIds.mapNotNull { id -> byId[id] },
                shopAddProductIds = action?.productIds.orEmpty(),
                shopOpenBasket = effectiveReply.action == ShopChatAction.OpenBasket,
            ),
        )
        if (effectiveReply.text.isNotBlank() &&
            (settingsRepo.settings.value.autoSpeak || _state.value.voiceMode)
        ) {
            speak(effectiveReply.text, messageId)
        }
    }

    private suspend fun handleX402Message(thread: ChatThread, after: Long) {
        val allowance = _state.value.x402
        if (!allowance.enabled) {
            insertX402Notice(
                thread,
                "X402 is off. Open Wallet, tap X402, and enable the allowance before asking HelperBee to pay an API.",
                after,
            )
            return
        }
        if (container.x402.signerAddress().isBlank()) {
            insertX402Notice(
                thread,
                "No wallet is connected for x402. Connect the wallet that holds Base Sepolia USDC, then try again.",
                after,
            )
            return
        }
        when (val quoted = container.x402.quote(allowance)) {
            is X402QuoteResult.Ready -> {
                val charge = quoted.quote.toCharge()
                if (quoted.quote.overCap || !quoted.quote.autoApprove) {
                    insertX402Card(thread, charge, after)
                } else {
                    settleX402(thread, quote = quoted.quote, charge = charge, auto = true, after = after)
                }
            }
            is X402QuoteResult.Failed -> insertX402Notice(thread, quoted.message, after)
            X402QuoteResult.NotPaid -> insertX402Notice(
                thread,
                "That resource did not require payment, so nothing was signed.",
                after,
            )
        }
    }

    private fun X402Quote.toCharge(): X402Charge = X402Charge(
        resourceUrl = url,
        resourceDescription = challenge.payload.resource.description,
        mimeType = challenge.payload.resource.mimeType,
        acceptedJson = acceptedJson.toString(),
        merchant = merchant,
        amountAtomic = amountAtomic,
        payee = requirement.payTo,
        asset = requirement.asset,
        network = requirement.network,
        maxTimeoutSeconds = requirement.maxTimeoutSeconds,
        requestMethod = method,
        requestBody = body,
        requestHeaders = headers,
        overCap = overCap,
        autoApprove = autoApprove,
        createdAt = System.currentTimeMillis(),
    )

    private suspend fun insertX402Card(thread: ChatThread, charge: X402Charge, after: Long) {
        val messageId = UUID.randomUUID().toString()
        chat.insertMessage(
            ChatMessage(
                id = messageId,
                threadId = thread.id,
                role = MessageRole.ASSISTANT,
                content = "",
                createdAt = System.currentTimeMillis().coerceAtLeast(after + 1),
                x402Charge = charge,
            ),
        )
        if (settingsRepo.settings.value.autoSpeak || _state.value.voiceMode) {
            speak(consentSpeech(charge), messageId)
        }
    }

    private suspend fun insertX402Notice(thread: ChatThread, message: String, after: Long) {
        val messageId = UUID.randomUUID().toString()
        chat.insertMessage(
            ChatMessage(
                id = messageId,
                threadId = thread.id,
                role = MessageRole.ASSISTANT,
                content = message,
                createdAt = System.currentTimeMillis().coerceAtLeast(after + 1),
            ),
        )
        if (settingsRepo.settings.value.autoSpeak || _state.value.voiceMode) speak(message, messageId)
    }

    private suspend fun settleX402(
        thread: ChatThread,
        quote: X402Quote,
        charge: X402Charge,
        auto: Boolean,
        after: Long,
        existingMessageId: String? = null,
    ) {
        val result = container.x402.settle(quote, _state.value.x402, auto)
        when (result) {
            is X402Result.Paid -> {
                val payment = wallet.state.value.x402Payments
                    .firstOrNull { it.txHash == result.settlement.transaction }
                val paid = charge.copy(
                    status = X402_CHARGE_PAID,
                    receipt = payment,
                    error = null,
                )
                val speech = payment?.let {
                    "${formatUsd(it.amountAtomic)} paid to ${it.merchant}."
                } ?: "Payment settled."
                val speechMessageId = existingMessageId ?: UUID.randomUUID().toString()
                if (existingMessageId != null) {
                    chat.updateX402Charge(existingMessageId, paid)
                } else {
                    chat.insertMessage(
                        ChatMessage(
                            id = speechMessageId,
                            threadId = thread.id,
                            role = MessageRole.ASSISTANT,
                            content = "",
                            createdAt = System.currentTimeMillis().coerceAtLeast(after + 1),
                            x402Charge = paid,
                        ),
                    )
                }
                if (settingsRepo.settings.value.autoSpeak || _state.value.voiceMode) speak(speech, speechMessageId)
            }
            is X402Result.Failed -> {
                val failed = charge.copy(status = X402_CHARGE_FAILED, error = result.message)
                val speechMessageId = existingMessageId ?: UUID.randomUUID().toString()
                if (existingMessageId != null) {
                    chat.updateX402Charge(existingMessageId, failed)
                } else {
                    chat.insertMessage(
                        ChatMessage(
                            id = speechMessageId,
                            threadId = thread.id,
                            role = MessageRole.ASSISTANT,
                            content = "",
                            createdAt = System.currentTimeMillis().coerceAtLeast(after + 1),
                            x402Charge = failed,
                        ),
                    )
                }
                if (settingsRepo.settings.value.autoSpeak || _state.value.voiceMode) speak(result.message, speechMessageId)
            }
            is X402Result.ChallengeReady, is X402Result.NotPaid -> Unit
        }
    }

    private fun consentSpeech(charge: X402Charge): String {
        val reason = if (charge.overCap) {
            "It is above your per-task cap."
        } else {
            "Automatic approval is off for this amount."
        }
        return "Payment required. ${formatUsd(charge.amountAtomic)} to ${charge.merchant}. $reason"
    }

    private fun approveX402(messageId: String) {
        val thread = _state.value.activeThread ?: return
        viewModelScope.launch {
            val message = chat.getMessages(thread.id).firstOrNull { it.id == messageId } ?: return@launch
            val charge = message.x402Charge ?: return@launch
            val quote = runCatching { container.x402.quoteFromCharge(charge) }.getOrElse { error ->
                chat.updateX402Charge(
                    messageId,
                    charge.copy(status = X402_CHARGE_FAILED, error = error.message),
                )
                return@launch
            }
            settleX402(
                thread = thread,
                quote = quote,
                charge = charge.copy(status = X402_CHARGE_FAILED, error = null),
                auto = false,
                after = charge.createdAt,
                existingMessageId = messageId,
            )
        }
    }

    private fun raiseX402Cap(messageId: String) {
        val thread = _state.value.activeThread ?: return
        viewModelScope.launch {
            val message = chat.getMessages(thread.id).firstOrNull { it.id == messageId } ?: return@launch
            val charge = message.x402Charge ?: return@launch
            wallet.setX402PerTask(maxOf(_state.value.x402.perTaskAtomic, charge.amountAtomic))
            val quote = runCatching { container.x402.quoteFromCharge(charge) }.getOrElse { error ->
                chat.updateX402Charge(
                    messageId,
                    charge.copy(status = X402_CHARGE_FAILED, error = error.message),
                )
                return@launch
            }
            settleX402(
                thread = thread,
                quote = quote,
                charge = charge.copy(status = X402_CHARGE_FAILED, error = null),
                auto = false,
                after = charge.createdAt,
                existingMessageId = messageId,
            )
        }
    }

    private fun retryX402(messageId: String) {
        val thread = _state.value.activeThread ?: return
        viewModelScope.launch {
            val message = chat.getMessages(thread.id).firstOrNull { it.id == messageId } ?: return@launch
            val charge = message.x402Charge ?: return@launch
            val quote = runCatching { container.x402.quoteFromCharge(charge) }.getOrElse { error ->
                chat.updateX402Charge(
                    messageId,
                    charge.copy(status = X402_CHARGE_FAILED, error = error.message),
                )
                return@launch
            }
            settleX402(
                thread = thread,
                quote = quote,
                charge = charge.copy(status = X402_CHARGE_FAILED, error = null),
                auto = false,
                after = charge.createdAt,
                existingMessageId = messageId,
            )
        }
    }

    private fun attachDocument(uri: String) {
        if (_state.value.isReadingAttachment || _state.value.isStreaming) return
        viewModelScope.launch {
            _state.update { it.copy(isReadingAttachment = true, error = null) }
            container.documents.read(Uri.parse(uri)).fold(
                onSuccess = { attachment ->
                    _state.update { it.copy(isReadingAttachment = false, pendingAttachment = attachment) }
                },
                onFailure = { failure ->
                    _state.update { it.copy(isReadingAttachment = false, error = failure.toUserMessage()) }
                },
            )
        }
    }

    private fun retryLast() {
        if (_state.value.isStreaming) return
        val thread = _state.value.activeThread ?: return
        val threadId = thread.id
        sendJob = viewModelScope.launch {
            val all = chat.getMessages(threadId)
            val lastUserIndex = all.indexOfLast { it.role == MessageRole.USER }
            if (lastUserIndex < 0) return@launch
            all.drop(lastUserIndex + 1).forEach { chat.deleteMessage(it.id) }
            val history = all.take(lastUserIndex + 1)
            val lastUser = history[lastUserIndex]
            _state.update { it.copy(error = null, lastUsage = null) }

            if (lastUser.attachment == null &&
                ShopIntent.isShopCandidate(lastUser.content, shop.state.value.products) &&
                answerShopMessage(thread, lastUser.content, lastUser.createdAt)
            ) {
                return@launch
            }

            val config = auth.config(_state.value.activeProvider)
            if (!config.isConfigured) {
                _state.update {
                    it.copy(error = "Add an API key for ${config.provider.displayName} in Settings before retrying.")
                }
                return@launch
            }
            startStream(thread, history, config)
        }
    }

    private fun startStream(thread: ChatThread, history: List<ChatMessage>, config: ProviderConfig) {
        if (streamJob?.isActive == true) return
        val assistantId = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()
        val content = StringBuilder()
        val reasoning = StringBuilder()
        var lastPublish = 0L

        fun snapshot(streaming: Boolean = true) = ChatMessage(
            id = assistantId,
            threadId = thread.id,
            role = MessageRole.ASSISTANT,
            content = content.toString(),
            reasoning = reasoning.toString(),
            createdAt = startedAt,
            provider = config.provider,
            model = config.model,
            isStreaming = streaming,
        )

        fun publish(force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastPublish < 32L) return
            lastPublish = now
            _state.update { it.copy(streamingMessage = snapshot()) }
        }

        _state.update {
            it.copy(
                isStreaming = true,
                error = null,
                streamingMessage = snapshot(),
            )
        }

        streamJob = viewModelScope.launch {
            var failed = false
            try {
                container.streamMessage(
                    thread,
                    history,
                    config,
                    voiceMode = _state.value.voiceMode,
                    personalContext = personalContextFor(settingsRepo.settings.value),
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            content.append(event.text)
                            publish()
                        }
                        is StreamEvent.ReasoningDelta -> {
                            reasoning.append(event.text)
                            publish()
                        }
                        is StreamEvent.Usage -> {
                            val usage = listOfNotNull(
                                event.promptTokens?.let { "in $it" },
                                event.completionTokens?.let { "out $it" },
                            ).joinToString(" · ")
                            if (usage.isNotBlank()) _state.update { it.copy(lastUsage = usage) }
                        }
                        StreamEvent.Done -> Unit
                    }
                }
                publish(force = true)
                val finalContent = content.toString()
                val finalReasoning = reasoning.toString()
                if (finalContent.isBlank() && finalReasoning.isBlank()) {
                    failed = true
                    chat.insertMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            threadId = thread.id,
                            role = MessageRole.ERROR,
                            content = "The provider returned an empty response.",
                            createdAt = System.currentTimeMillis(),
                            provider = config.provider,
                            model = config.model,
                            isError = true,
                        ),
                    )
                } else {
                    chat.insertMessage(
                        snapshot(streaming = false).copy(
                            content = finalContent,
                            reasoning = finalReasoning,
                            createdAt = startedAt,
                        ),
                    )
                    if (finalContent.isNotBlank() &&
                        (settingsRepo.settings.value.autoSpeak || _state.value.voiceMode)
                    ) {
                        speak(finalContent, assistantId)
                    }
                }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    persistPartial(thread, config, assistantId, startedAt, content.toString(), reasoning.toString())
                }
                throw cancelled
            } catch (t: Throwable) {
                failed = true
                withContext(NonCancellable) {
                    persistPartial(thread, config, assistantId, startedAt, content.toString(), reasoning.toString())
                    chat.insertMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            threadId = thread.id,
                            role = MessageRole.ERROR,
                            content = t.toUserMessage(),
                            createdAt = System.currentTimeMillis(),
                            provider = config.provider,
                            model = config.model,
                            isError = true,
                        ),
                    )
                }
                _state.update { it.copy(error = t.toUserMessage()) }
            } finally {
                _state.update { it.copy(isStreaming = false, streamingMessage = null) }
                if (_state.value.voiceMode && !speechRequested) {
                    delay(if (failed) 700 else 250)
                    if (_state.value.voiceMode && !_state.value.isStreaming && !speechRequested) {
                        startVoiceListening()
                    }
                }
            }
        }
    }

    private suspend fun persistPartial(
        thread: ChatThread,
        config: ProviderConfig,
        assistantId: String,
        startedAt: Long,
        content: String,
        reasoning: String,
    ) {
        if (content.isBlank() && reasoning.isBlank()) return
        chat.insertMessage(
            ChatMessage(
                id = assistantId,
                threadId = thread.id,
                role = MessageRole.ASSISTANT,
                content = content,
                reasoning = reasoning,
                createdAt = startedAt,
                provider = config.provider,
                model = config.model,
            ),
        )
    }

    private fun stopGeneration() {
        sendJob?.cancel()
        sendJob = null
        streamJob?.cancel()
        streamJob = null
        _state.update { it.copy(isStreaming = false, streamingMessage = null) }
    }

    private fun selectProvider(provider: ProviderType) {
        auth.setActiveProvider(provider)
        _state.update { it.copy(activeProvider = provider) }
    }

    private fun selectModel(model: String) {
        val provider = _state.value.activeProvider
        val updated = auth.config(provider).copy(model = model)
        auth.save(updated, makeActive = true)
        _state.update { it.copy(configs = auth.configs.value) }
    }

    // ---------------------------------------------------------------- shop

    fun refreshShop() = shop.refresh()

    fun addToBasket(productId: String, quantity: Int = 1) = shop.addToBasket(productId, quantity)

    fun addProducts(messageId: String, productIds: List<String>) {
        shop.addProducts(productIds)
        if (productIds.isNotEmpty()) {
            viewModelScope.launch { chat.clearShopAddAction(messageId) }
        }
    }

    fun setBasketQuantity(productId: String, quantity: Int) = shop.setQuantity(productId, quantity)

    fun clearBasket() = shop.clearBasket()

    fun setAgeConfirmed(confirmed: Boolean) = shop.setAgeConfirmed(confirmed)

    fun pay(consent: PaymentConsentArtifact? = null) {
        val shopState = shop.state.value
        val walletState = wallet.state.value
        val total = shopState.estimatedTotal
        if (walletState.settings.frozen) {
            shop.onPaymentFailed("Wallet is frozen. Unfreeze it in Wallet before paying.")
            return
        }
        if (total > walletState.settings.perPurchaseLimitMinor) {
            shop.onPaymentFailed(
                "This basket is ${formatMoney(total)}. Your per-purchase limit is " +
                    "${formatMoney(walletState.settings.perPurchaseLimitMinor)}. " +
                    "Raise it in Wallet or reduce the basket.",
            )
            return
        }
        val remaining = (walletState.settings.monthlyLimitMinor - walletState.spentThisMonthMinor)
            .coerceAtLeast(0L)
        if (total > remaining) {
            shop.onPaymentFailed(
                "This basket exceeds your remaining monthly budget of " +
                    "${formatMoney(remaining)}. Raise the limit in Wallet.",
            )
            return
        }
        shop.pay(consent)
    }

    fun markPaymentPresented() = shop.markPaymentPresented()

    fun onPaymentCompleted() {
        val paid = shop.onPaymentCompleted() ?: return
        wallet.recordSpend(paid.amount)
        wallet.recordPayment(paid.toWalletPayment())
        // Stripe's callback says "completed"; fetch the intent itself for the
        // final status, card brand/last4 and receipt URL kept in the wallet.
        viewModelScope.launch {
            val authoritative = shop.refreshPaymentIntentDetails(paid) ?: return@launch
            wallet.updatePaymentIntent(paid.checkoutIntent.id, authoritative)
        }
    }

    fun onPaymentCanceled() = shop.onPaymentCanceled()

    fun onPaymentFailed(message: String) = shop.onPaymentFailed(message)

    fun dismissPayment() = shop.dismissPayment()

    fun consumeShopNotice() = shop.consumeNotice()

    // ------------------------------------------------------------- end shop

    private fun updateThreadSettings(intent: ChatIntent.UpdateThreadSettings) {
        val thread = _state.value.activeThread ?: return
        val updated = thread.copy(
            systemPrompt = intent.systemPrompt,
            temperature = intent.temperature.coerceIn(0.0, 2.0),
            maxTokens = intent.maxTokens.coerceIn(64, 32_000),
        )
        viewModelScope.launch {
            chat.updateThread(updated)
            _state.update { it.copy(activeThread = updated) }
        }
    }

    private fun toggleVoiceMode() {
        val enabling = !_state.value.voiceMode
        if (enabling) {
            if (_state.value.settings.sttEngine != SttEngine.NATIVE) {
                _state.update {
                    it.copy(error = "Hands-free mode needs on-device speech recognition. Switch STT to Native in Settings.")
                }
                return
            }
            if (!container.speechRecognizer.isAvailable) {
                _state.update { it.copy(error = "Speech recognition is not available on this device.") }
                return
            }
            stopSpeaking()
            listeningCuePlayed = false
            _state.update { it.copy(voiceMode = true, error = null) }
            if (!_state.value.isStreaming) startVoiceListening()
        } else {
            voiceListenJob?.cancel()
            voiceListenJob = null
            listeningCuePlayed = false
            _state.update { it.copy(voiceMode = false, speechPartial = "") }
            container.speechRecognizer.stop()
            stopSpeaking()
        }
    }

    private fun startVoiceListening() {
        if (!_state.value.voiceMode) return
        val language = _state.value.settings.preferredSpeechLanguage
        if (!listeningCuePlayed) {
            listeningCuePlayed = true
            container.sounds.playListeningCue()
        }
        voiceListenJob?.cancel()
        voiceListenJob = viewModelScope.launch {
            // Let the cue finish before opening the microphone so the chime is
            // not captured as the first thing the recognizer hears.
            delay(LISTENING_CUE_DELAY_MS)
            if (!_state.value.voiceMode || _state.value.isStreaming) return@launch
            container.speechRecognizer.start(language, continuous = true, preferOnDevice = true)
        }
    }

    private fun onMicPressed() {
        if (_state.value.isSpeaking) {
            stopSpeaking()
            return
        }
        if (_state.value.settings.sttEngine != SttEngine.NATIVE) {
            if (_state.value.isTranscribing) return
            if (container.audioRecorder.recording.value) finishCloudRecording() else startCloudRecording()
            return
        }
        if (!container.speechRecognizer.isAvailable) {
            _state.update { it.copy(error = "Speech recognition is not available on this device.") }
            return
        }
        if (_state.value.isListening) {
            container.speechRecognizer.stop()
        } else if (_state.value.voiceMode) {
            startVoiceListening()
        } else {
            container.speechRecognizer.start(
                languageTag = _state.value.settings.preferredSpeechLanguage,
                continuous = false,
                preferOnDevice = true,
            )
        }
    }

    private fun startCloudRecording() {
        if (_state.value.voiceMode) {
            _state.update { it.copy(error = "Cloud recording is available in manual mode.") }
            return
        }
        val result = container.audioRecorder.start()
        result.onFailure { t -> _state.update { it.copy(error = t.message ?: "Could not start recording.") } }
        if (result.isSuccess) {
            recordingTimeout?.cancel()
            recordingTimeout = viewModelScope.launch {
                delay(120_000)
                if (container.audioRecorder.recording.value) finishCloudRecording()
            }
        }
    }

    private fun finishCloudRecording() {
        recordingTimeout?.cancel()
        transcriptionJob?.cancel()
        transcriptionJob = viewModelScope.launch {
            _state.update { it.copy(isTranscribing = true, error = null) }
            val file = container.audioRecorder.stopAndGetFile()
            if (file == null) {
                _state.update { it.copy(isTranscribing = false, error = "No audio was recorded.") }
                return@launch
            }
            val result = container.transcribeAudio(file, _state.value.settings.preferredSpeechLanguage)
            file.delete()
            result.fold(
                onSuccess = { text ->
                    _state.update { it.copy(isTranscribing = false, input = text) }
                },
                onFailure = { t ->
                    _state.update { it.copy(isTranscribing = false, error = t.toUserMessage()) }
                },
            )
        }
    }

    private fun speak(text: String, messageId: String? = null) {
        val spoken = text.toSpeechText()
        if (spoken.isBlank()) {
            speechRequested = false
            _state.update { it.copy(speakingMessageId = null) }
            return
        }
        speechRequested = true
        _state.update { it.copy(speakingMessageId = messageId) }
        when (_state.value.settings.ttsEngine) {
            TtsEngine.OPENAI -> {
                val openAi = auth.config(ProviderType.OPENAI)
                if (openAi.effectiveToken.isNotBlank()) {
                    container.openAiTts.play(
                        text = spoken,
                        config = openAi,
                        voice = _state.value.settings.openAiVoice,
                    )
                    return
                }
                _state.update { it.copy(error = "Add an OpenAI API key to use OpenAI speech. Falling back to Android TTS.") }
            }

            TtsEngine.DEEPGRAM -> {
                val apiKey = container.deepgramCredentials.apiKey()
                if (apiKey.isNotBlank()) {
                    container.deepgramTts.play(
                        text = spoken,
                        apiKey = apiKey,
                        voice = _state.value.settings.deepgramVoice,
                    )
                    return
                }
                _state.update { it.copy(error = "Add a Deepgram API key to use Deepgram speech. Falling back to Android TTS.") }
            }

            TtsEngine.ANDROID -> Unit
        }
        container.tts.speak(spoken, _state.value.settings.preferredSpeechLanguage)
    }

    private fun pauseSpeaking() {
        when (_state.value.settings.ttsEngine) {
            TtsEngine.OPENAI -> container.openAiTts.pause()
            TtsEngine.DEEPGRAM -> container.deepgramTts.pause()
            TtsEngine.ANDROID -> Unit
        }
    }

    private fun resumeSpeaking() {
        when (_state.value.settings.ttsEngine) {
            TtsEngine.OPENAI -> container.openAiTts.resume()
            TtsEngine.DEEPGRAM -> container.deepgramTts.resume()
            TtsEngine.ANDROID -> Unit
        }
    }

    private fun stopSpeaking() {
        speechRequested = false
        container.tts.stop()
        container.openAiTts.stop()
        container.deepgramTts.stop()
        _state.update { it.copy(isSpeaking = false, speakingMessageId = null) }
    }

    private fun onSpeechFinished() {
        speechRequested = false
        _state.update { it.copy(speakingMessageId = null) }
        if (_state.value.voiceMode && !_state.value.isStreaming) {
            viewModelScope.launch {
                delay(400)
                if (_state.value.voiceMode && !_state.value.isStreaming && !speechRequested) startVoiceListening()
            }
        }
    }

    override fun onCleared() {
        sendJob?.cancel()
        streamJob?.cancel()
        voiceListenJob?.cancel()
        messagesJob?.cancel()
        threadJob?.cancel()
        transcriptionJob?.cancel()
        recordingTimeout?.cancel()
        container.speechRecognizer.cancel()
        container.audioRecorder.cancel()
        container.tts.stop()
        container.openAiTts.stop()
        container.deepgramTts.stop()
        super.onCleared()
    }

    private companion object {
        const val LISTENING_CUE_DELAY_MS = 800L
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ChatViewModel(container) as T
    }
}
