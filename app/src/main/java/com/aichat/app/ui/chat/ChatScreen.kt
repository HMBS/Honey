package com.aichat.app.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aichat.app.R
import com.aichat.app.core.documents.formatDocumentSize
import com.aichat.app.core.security.BiometricAuthenticator
import com.aichat.app.core.security.PaymentConsentSigner
import com.aichat.app.data.provider.ProviderCatalog
import com.aichat.app.data.shop.PaymentConsentArtifact
import com.aichat.app.data.shop.base64Url
import com.aichat.app.data.shop.canonicalBytes
import com.aichat.app.data.shop.formatMoney
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.ChatAttachment
import com.aichat.app.ui.components.AppBottomSheet
import com.aichat.app.ui.components.AppSnackbarHost
import com.aichat.app.ui.components.AnimatedAssistantAvatar
import com.aichat.app.ui.components.CircleIconButton
import com.aichat.app.ui.components.IconTile
import com.aichat.app.ui.shop.BasketSheet
import com.aichat.app.ui.shop.PaymentReceiptSheet
import com.aichat.app.ui.shop.PaymentUiState
import com.aichat.app.ui.shop.ShopBasketBar
import com.aichat.app.ui.shop.ShopUiState
import com.aichat.app.ui.shop.buildPaymentConsentPayload
import com.aichat.app.ui.shop.rememberShopImageLoader
import com.aichat.app.ui.security.rememberBiometricAuthenticator
import androidx.biometric.BiometricPrompt
import coil.ImageLoader
import com.aichat.app.ui.theme.BrandYellow
import com.aichat.app.ui.theme.Faint
import com.aichat.app.ui.theme.OnBrandYellow
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    state: ChatUiState,
    onIntent: (ChatIntent) -> Unit,
    onNewChat: () -> Unit,
    onShopRefresh: () -> Unit,
    onAddToBasket: (String, Int) -> Unit,
    onAddProducts: (String, List<String>) -> Unit,
    onBasketQuantity: (String, Int) -> Unit,
    onClearBasket: () -> Unit,
    onAgeConfirmed: (Boolean) -> Unit,
    onPay: (PaymentConsentArtifact?) -> Unit,
    onPaymentPresented: () -> Unit,
    onPaymentCompleted: () -> Unit,
    onPaymentCanceled: () -> Unit,
    onPaymentFailed: (String) -> Unit,
    onDismissPayment: () -> Unit,
    bottomBarHeight: Dp = 0.dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val microphoneRationale = stringResource(R.string.permission_microphone_rationale)
    val inputFocus = remember { FocusRequester() }
    var showThreadSettings by remember { mutableStateOf(false) }
    var showCustomModel by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    var basketOpen by rememberSaveable { mutableStateOf(false) }
    val shop = state.shop
    val shopImageLoader = rememberShopImageLoader()
    val biometricAuthenticator = rememberBiometricAuthenticator()
    val consentSigner = remember { PaymentConsentSigner(context.applicationContext) }

    // Refresh the Supabase-backed shelf whenever the app returns to the
    // foreground, so a product added in the dashboard shows up without a
    // force-stop. The manual action in the overflow sheet does the same thing.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onShopRefresh()
    }

    // The Stripe callback can fire after recomposition; always read the
    // freshest lambdas rather than the composition that built the sheet.
    val latestCompleted by rememberUpdatedState(onPaymentCompleted)
    val latestCanceled by rememberUpdatedState(onPaymentCanceled)
    val latestFailed by rememberUpdatedState(onPaymentFailed)

    val paymentSheet = PaymentSheet.Builder { result ->
        when (result) {
            is PaymentSheetResult.Completed -> latestCompleted()
            is PaymentSheetResult.Canceled -> latestCanceled()
            is PaymentSheetResult.Failed ->
                latestFailed(result.error.message?.ifBlank { null } ?: "The test payment failed.")
        }
    }.build()

    LaunchedEffect(shop.itemCount) {
        if (shop.itemCount == 0) basketOpen = false
    }

    val payment = shop.payment
    LaunchedEffect(payment) {
        if (payment is PaymentUiState.Ready && !payment.presented) {
            onPaymentPresented()
            PaymentConfiguration.init(context, payment.publishableKey)
            runCatching {
                paymentSheet.presentWithPaymentIntent(
                    paymentIntentClientSecret = payment.clientSecret,
                    configuration = PaymentSheet.Configuration.Builder("Merchant (test)")
                        .allowsDelayedPaymentMethods(false)
                        .build(),
                )
            }.onFailure { error ->
                onPaymentFailed(error.message?.ifBlank { null } ?: "Could not open the Stripe sheet.")
            }
        }
    }

    // The app shell's menu bar is below this screen. When the keyboard opens it
    // covers that bar, so lift by the difference rather than the full IME height.
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val keyboardLift = (imeBottom - bottomBarHeight).coerceAtLeast(0.dp)

    var pendingVoiceMode by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val startVoiceMode = pendingVoiceMode
        pendingVoiceMode = false
        if (granted) {
            onIntent(if (startVoiceMode) ChatIntent.ToggleVoiceMode else ChatIntent.MicPressed)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(microphoneRationale)
            }
        }
    }

    // The picked file is read right away, so no persistable URI permission is needed.
    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { onIntent(ChatIntent.AttachDocument(it.toString())) }
    }

    fun requestMic() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) onIntent(ChatIntent.MicPressed) else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun requestVoiceMode() {
        focusManager.clearFocus()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            onIntent(ChatIntent.ToggleVoiceMode)
        } else {
            pendingVoiceMode = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun exitVoiceMode() {
        focusManager.clearFocus()
        onIntent(ChatIntent.ToggleVoiceMode)
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
            onIntent(ChatIntent.DismissError)
        }
    }

    val isEmpty = state.displayedMessages.isEmpty()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            ConversationTopBar(
                state = state,
                empty = isEmpty,
                onNewChat = onNewChat,
                onActions = { showActions = true },
                onOpenThread = {
                    onIntent(ChatIntent.SelectThread(it))
                    focusManager.clearFocus()
                },
            )
        },
        bottomBar = {
            Column {
                if (shop.itemCount > 0) {
                    ShopBasketBar(
                        itemCount = shop.itemCount,
                        total = shop.estimatedTotal,
                        onClick = { basketOpen = true },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Composer(
                    state = state,
                    onIntent = onIntent,
                    onMicClick = ::requestMic,
                    onVoiceModeClick = ::requestVoiceMode,
                    onExitVoiceMode = ::exitVoiceMode,
                    onPickDocument = {
                        documentLauncher.launch(
                            arrayOf(
                                "text/*",
                                "application/pdf",
                                "application/json",
                                "application/xml",
                                "application/yaml",
                                "application/x-yaml",
                            ),
                        )
                    },
                    focusRequester = inputFocus,
                    keyboardLift = keyboardLift,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.input, imeBottom) {
                    if (state.input.isNotBlank() && imeBottom > 0.dp) {
                        detectTapGestures(
                            onTap = { focusManager.clearFocus() },
                        )
                    }
                },
        ) {
            ConversationContent(
                state = state,
                padding = padding,
                onIntent = onIntent,
                onShopRefresh = onShopRefresh,
                shopImageLoader = shopImageLoader,
                onAddToBasket = onAddToBasket,
                onAddProducts = onAddProducts,
                onOpenBasket = { basketOpen = true },
            )
        }
    }

    if (basketOpen) {
        BasketSheet(
            state = shop,
            onDismiss = { basketOpen = false },
            onQuantity = onBasketQuantity,
            onClearBasket = onClearBasket,
            onAgeConfirmed = onAgeConfirmed,
            onPay = {
                val auth = biometricAuthenticator
                if (auth == null) {
                    onPaymentFailed("Biometric authentication is required to pay.")
                } else {
                    signPaymentConsent(
                        auth = auth,
                        signer = consentSigner,
                        shop = shop,
                        onSigned = onPay,
                        onError = onPaymentFailed,
                    )
                }
            },
        )
    }

    (shop.payment as? PaymentUiState.Paid)?.let { paid ->
        PaymentReceiptSheet(paid = paid, onDismiss = onDismissPayment)
    }

    if (showActions) {
        ConversationActionsSheet(
            state = state,
            onDismiss = { showActions = false },
            onIntent = onIntent,
            onShopRefresh = onShopRefresh,
            onThreadSettings = {
                showActions = false
                showThreadSettings = true
            },
            onCustomModel = {
                showActions = false
                showCustomModel = true
            },
        )
    }

    if (showThreadSettings) {
        ThreadSettingsDialog(
            state = state,
            onDismiss = { showThreadSettings = false },
            onSave = { prompt, temperature, maxTokens ->
                onIntent(ChatIntent.UpdateThreadSettings(prompt, temperature, maxTokens))
                showThreadSettings = false
            },
        )
    }

    if (showCustomModel) {
        var model by remember { mutableStateOf(state.activeConfig?.model.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showCustomModel = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Custom model") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter a model ID supported by ${state.activeProvider.displayName}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextField(
                        value = model,
                        onValueChange = { model = it },
                        placeholder = { Text("Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = model.isNotBlank(),
                    onClick = {
                        onIntent(ChatIntent.SelectModel(model.trim()))
                        showCustomModel = false
                    },
                ) { Text("Use model") }
            },
            dismissButton = { TextButton(onClick = { showCustomModel = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ConversationTopBar(
    state: ChatUiState,
    empty: Boolean,
    onNewChat: () -> Unit,
    onActions: () -> Unit,
    onOpenThread: (String) -> Unit,
) {
    val thread = state.activeThread
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (empty) {
                Spacer(Modifier.size(36.dp))
            } else {
                CircleIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "New chat",
                    onClick = onNewChat,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (empty) "Honey" else thread?.title ?: "Honey",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (!state.isConfigured) {
                        AnnotatedString("LLM provider not connected")
                    } else {
                        buildAnnotatedString {
                            append("Powered by: ")
                            withStyle(SpanStyle(color = BrandYellow)) {
                                append(state.activeProvider.displayName)
                            }
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (empty) {
                RecentThreadsButton(state = state, onOpenThread = onOpenThread)
            } else {
                CircleIconButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "Conversation options",
                    onClick = onActions,
                )
            }
        }
    }
}

@Composable
private fun RecentThreadsButton(state: ChatUiState, onOpenThread: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        CircleIconButton(
            icon = Icons.Rounded.History,
            contentDescription = "Recent chats",
            onClick = { open = true },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            val recent = state.threadSummaries.take(8)
            if (recent.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No conversations yet") },
                    onClick = { open = false },
                )
            } else {
                recent.forEach { summary ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    summary.thread.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        },
                        onClick = {
                            open = false
                            onOpenThread(summary.thread.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationContent(
    state: ChatUiState,
    padding: PaddingValues,
    onIntent: (ChatIntent) -> Unit,
    onShopRefresh: () -> Unit,
    shopImageLoader: ImageLoader,
    onAddToBasket: (String, Int) -> Unit,
    onAddProducts: (String, List<String>) -> Unit,
    onOpenBasket: () -> Unit,
) {
    val listState = rememberLazyListState()
    val messages = state.displayedMessages
    val empty = messages.isEmpty()
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || last >= info.totalItemsCount - 2
        }
    }

    LaunchedEffect(messages.size, state.streamingMessage?.content?.length) {
        if (messages.isNotEmpty() && (atBottom || state.isStreaming)) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = when {
            empty && state.voiceMode -> Arrangement.Top
            empty -> Arrangement.Center
            else -> Arrangement.spacedBy(18.dp)
        },
    ) {
        if (empty) {
            item(key = "empty") {
                EmptyConversation(
                    shopError = state.shop.error,
                    onShopRefresh = onShopRefresh,
                    voiceMode = state.voiceMode,
                    settings = state.settings,
                )
            }
        } else {
            items(messages, key = { it.id }) { message ->
                MessageItem(
                    message = message,
                    streaming = message.id == state.streamingMessage?.id,
                    onSpeak = { onIntent(ChatIntent.SpeakMessage(it)) },
                    onRetry = { onIntent(ChatIntent.Retry) },
                    speaking = state.isSpeaking && message.id == state.speakingMessageId,
                    ttsPlayback = state.ttsPlayback,
                    onPauseSpeaking = { onIntent(ChatIntent.PauseSpeaking) },
                    onResumeSpeaking = { onIntent(ChatIntent.ResumeSpeaking) },
                    onStopSpeaking = { onIntent(ChatIntent.StopSpeaking) },
                    shopQuantityOf = state.shop::quantityOf,
                    shopImageLoader = shopImageLoader,
                    onShopAdd = onAddToBasket,
                    onShopAddAll = { ids -> onAddProducts(message.id, ids) },
                    onOpenBasket = onOpenBasket,
                    onApproveX402 = { onIntent(ChatIntent.ApproveX402(it)) },
                    onRaiseX402Cap = { onIntent(ChatIntent.RaiseX402Cap(it)) },
                    onRetryX402 = { onIntent(ChatIntent.RetryX402(it)) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun EmptyConversation(
    shopError: String?,
    onShopRefresh: () -> Unit,
    voiceMode: Boolean,
    settings: AppSettings,
) {
    val agentName = settings.assistantName.trim().ifBlank { "Honey" }
    val userName = settings.userName.trim()
    val greeting = if (userName.isEmpty()) {
        "Hi there, I'm $agentName,\n" + if (agentName == "Honey") "your helper bee!" else "your personal agent."
    } else {
        "Hi $userName, I'm $agentName."
    }
    val subtitle = when {
        settings.useMemory && settings.memories.isNotEmpty() ->
            "Ask anything. I remember what matters to you."
        settings.useSoul -> "Ask anything. I follow the personality you gave me."
        else -> "Ask anything, or search for products."
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (voiceMode) 64.dp else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedAssistantAvatar(size = 163.dp, voiceMode = voiceMode)
        if (!voiceMode) {
            Spacer(Modifier.height(20.dp))
            Text(
                greeting,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        if (shopError != null) {
            Spacer(Modifier.height(20.dp))
            ShopErrorCard(message = shopError, onRetry = onShopRefresh)
        }
    }
}

@Composable
private fun ShopErrorCard(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onRetry)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = Icons.Rounded.Storefront, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Shelf unavailable",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Rounded.Refresh,
            contentDescription = "Retry shelf",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun Composer(
    state: ChatUiState,
    onIntent: (ChatIntent) -> Unit,
    onMicClick: () -> Unit,
    onVoiceModeClick: () -> Unit,
    onExitVoiceMode: () -> Unit,
    onPickDocument: () -> Unit,
    focusRequester: FocusRequester,
    keyboardLift: Dp,
) {
    val hasContent = state.input.isNotBlank() || state.pendingAttachment != null
    val showInlineAction = !state.voiceMode || hasContent || state.isStreaming
    val inlineAction = when {
        state.isStreaming -> ComposerAction.STOP
        state.voiceMode && hasContent -> ComposerAction.SEND
        else -> ComposerAction.VOICE
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 16.dp, end = 20.dp, bottom = 16.dp + keyboardLift),
    ) {
        AnimatedVisibility(
            visible = state.isRecording || state.isTranscribing ||
                (state.isListening && !state.voiceMode),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        when {
                            state.isRecording -> "Recording · tap the mic to transcribe"
                            state.isTranscribing -> "Transcribing…"
                            else -> "Listening…"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    if (state.isTranscribing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }
                WaveformBar(
                    amplitude = state.amplitude,
                    active = state.isListening || state.isRecording,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        if (state.speechPartial.isNotBlank()) {
            Text(
                text = state.speechPartial,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        AnimatedVisibility(visible = state.isReadingAttachment || state.pendingAttachment != null) {
            AttachmentDraftChip(
                attachment = state.pendingAttachment,
                reading = state.isReadingAttachment,
                onRemove = { onIntent(ChatIntent.RemoveAttachment) },
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            ComposerPill(
                state = state,
                focusRequester = focusRequester,
                onIntent = onIntent,
                onMicClick = onMicClick,
                onPickDocument = onPickDocument,
                action = if (showInlineAction) inlineAction else null,
                trailing = if (state.voiceMode) {
                    null
                } else if (hasContent) {
                    { ComposerYellowSendButton(onClick = { onIntent(ChatIntent.Send) }) }
                } else {
                    { VoiceModeButton(onClick = onVoiceModeClick) }
                },
                modifier = Modifier.weight(1f),
            )
            if (state.voiceMode) {
                VoiceMuteButton(state = state, onClick = onMicClick)
                VoiceExitButton(onClick = onExitVoiceMode)
            }
        }

        Text(
            "AI can make mistakes. Check important info.",
            style = MaterialTheme.typography.labelSmall,
            color = Faint,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}

/**
 * The rounded input bar itself. It holds the attachment button, the text
 * field and an optional trailing slot. In normal chat the trailing slot is
 * the honey voice-mode button; in voice mode the bar shrinks and the new
 * mic / close circles sit outside it.
 */
@Composable
private fun ComposerPill(
    state: ChatUiState,
    focusRequester: FocusRequester,
    onIntent: (ChatIntent) -> Unit,
    onMicClick: () -> Unit,
    onPickDocument: () -> Unit,
    action: ComposerAction?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .size(40.dp)
                .clip(CircleShape)
                .clickable(enabled = !state.isReadingAttachment, onClick = onPickDocument),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "Attach a document",
                tint = if (state.pendingAttachment != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(22.dp),
            )
        }

        BasicTextField(
            value = state.input,
            onValueChange = { onIntent(ChatIntent.InputChanged(it)) },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .padding(horizontal = 8.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            maxLines = 5,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onIntent(ChatIntent.Send) }),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.input.isEmpty()) {
                        Text(
                            "Ask Honey",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )

        if (action != null) {
            Box(modifier = Modifier.padding(bottom = 4.dp)) {
                ComposerActionButton(
                    action = action,
                    state = state,
                    sendEnabled = state.input.isNotBlank() || state.pendingAttachment != null,
                    onIntent = onIntent,
                    onMicClick = onMicClick,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            Box(modifier = Modifier.padding(bottom = 4.dp)) {
                trailing()
            }
        }
    }
}

/** Yellow circle that starts hands-free voice mode from the idle composer. */
@Composable
private fun VoiceModeButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(BrandYellow)
            .clickable(onClickLabel = "Start voice mode", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.GraphicEq,
            contentDescription = "Start voice mode",
            tint = OnBrandYellow,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** The same yellow action becomes Send while the composer has text or an attachment. */
@Composable
private fun ComposerYellowSendButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(BrandYellow)
            .clickable(onClickLabel = "Send message", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Send message",
            tint = OnBrandYellow,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Voice mode's own mic control. It shows the muted state while the recognizer
 * is listening (tap to mute) and the plain mic while paused (tap to resume).
 */
@Composable
private fun VoiceMuteButton(state: ChatUiState, onClick: () -> Unit) {
    val listening = state.isListening
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                onClickLabel = if (listening) "Mute microphone" else "Resume listening",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (listening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            contentDescription = if (listening) "Mute microphone" else "Resume listening",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** White circle that ends voice mode and returns to the normal composer. */
@Composable
private fun VoiceExitButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface)
            .clickable(onClickLabel = "Exit voice mode", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Close,
            contentDescription = "Exit voice mode",
            tint = MaterialTheme.colorScheme.surface,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun AttachmentDraftChip(
    attachment: ChatAttachment?,
    reading: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reading || attachment == null) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Reading document…",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
        } else {
            Icon(
                Icons.Rounded.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    attachment.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(
                            if (attachment.sizeBytes > 0) {
                                formatDocumentSize(attachment.sizeBytes)
                            } else {
                                attachment.mimeType.ifBlank { "Document" }
                            },
                        )
                        append(" · ")
                        append(if (attachment.truncated) "Trimmed to fit" else "Ready to send")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove document",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private enum class ComposerAction { VOICE, SEND, STOP }

/**
 * One trailing control inside the input pill, the pattern used by most chat
 * apps: voice while the field is idle, a send arrow as soon as the field is
 * focused (muted until there is text to send), and stop while a reply is
 * streaming. Sharing the slot keeps the field compact and avoids two competing
 * buttons.
 */
@Composable
private fun ComposerActionButton(
    action: ComposerAction,
    state: ChatUiState,
    sendEnabled: Boolean,
    onIntent: (ChatIntent) -> Unit,
    onMicClick: () -> Unit,
) {
    AnimatedContent(
        targetState = action,
        transitionSpec = {
            (fadeIn(tween(120)) + scaleIn(initialScale = 0.82f, animationSpec = tween(120)))
                .togetherWith(fadeOut(tween(90)))
        },
        modifier = Modifier.size(36.dp),
        label = "composerAction",
    ) { target ->
        when (target) {
            ComposerAction.VOICE -> {
                val active = state.isListening || state.isRecording
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .clickable(onClick = onMicClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (active) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (active) "Stop voice input" else "Voice input",
                        tint = if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            ComposerAction.SEND -> ComposerSendButton(
                streaming = false,
                enabled = sendEnabled,
            ) {
                onIntent(ChatIntent.Send)
            }

            ComposerAction.STOP -> ComposerSendButton(
                streaming = true,
                enabled = true,
            ) {
                onIntent(ChatIntent.Stop)
            }
        }
    }
}

@Composable
private fun ComposerSendButton(streaming: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(
                if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (streaming) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
            contentDescription = if (streaming) "Stop generating" else "Send message",
            tint = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationActionsSheet(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onIntent: (ChatIntent) -> Unit,
    onShopRefresh: () -> Unit,
    onThreadSettings: () -> Unit,
    onCustomModel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val models = ProviderCatalog.modelsFor(state.activeProvider)
    val currentModel = state.activeConfig?.model.orEmpty()

    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text(
                state.activeThread?.title ?: "Conversation",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${state.activeProvider.displayName} · ${currentModel.ifBlank { "no model" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp),
            )

            Spacer(Modifier.height(20.dp))
            Text(
                "Model",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            models.forEach { model ->
                SheetRow(
                    title = model.displayName,
                    subtitle = "${model.id} · ${model.contextWindow / 1000}k context",
                    selected = currentModel == model.id,
                    onClick = {
                        onIntent(ChatIntent.SelectModel(model.id))
                        onDismiss()
                    },
                )
            }
            SheetRow(
                title = "Custom model…",
                subtitle = "Enter any model ID this provider supports",
                selected = currentModel.isNotBlank() && models.none { it.id == currentModel },
                onClick = onCustomModel,
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))

            ActionToggleRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = "Auto-speak replies",
                checked = state.settings.autoSpeak,
                onCheckedChange = { onIntent(ChatIntent.ToggleAutoSpeak) },
            )
            ActionToggleRow(
                icon = Icons.Rounded.Mic,
                title = "Hands-free mode",
                checked = state.voiceMode,
                onCheckedChange = { onIntent(ChatIntent.ToggleVoiceMode) },
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onDismiss()
                        onShopRefresh()
                    }
                    .padding(vertical = 14.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(icon = Icons.Rounded.Refresh, size = 32.dp, iconSize = 15.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Refresh shop", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (state.shop.refreshing) "Refreshing products…" else "Reload products from the merchant",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onThreadSettings)
                    .padding(vertical = 14.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(icon = Icons.Rounded.Tune, size = 32.dp, iconSize = 15.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Conversation settings", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "System prompt, temperature, max tokens",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Text(
                "Active",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ActionToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ThreadSettingsDialog(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onSave: (String, Double, Int) -> Unit,
) {
    val thread = state.activeThread ?: return
    var prompt by remember(thread.id) { mutableStateOf(thread.systemPrompt) }
    var temperature by remember(thread.id) { mutableStateOf(thread.temperature.toFloat()) }
    var maxTokens by remember(thread.id) { mutableStateOf(thread.maxTokens.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Conversation settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "These settings apply only to this conversation thread.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("System prompt") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                Column {
                    Text(
                        "Temperature · ${"%.1f".format(temperature)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        value = temperature,
                        onValueChange = { temperature = it },
                        valueRange = 0f..2f,
                        steps = 19,
                    )
                }
                TextField(
                    value = maxTokens,
                    onValueChange = { value -> maxTokens = value.filter(Char::isDigit).take(6) },
                    placeholder = { Text("Max output tokens") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        prompt.trim(),
                        temperature.toDouble(),
                        maxTokens.toIntOrNull() ?: thread.maxTokens,
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * The AP2-style consent gate: build the canonical consent payload for the
 * current basket, then require a BiometricPrompt whose `CryptoObject` wraps
 * the `Signature` over exactly those bytes. Only a biometric success can
 * complete the signature  -  a plain success callback cannot  -  and the signed
 * artifact is handed to [onSigned] to travel with the basket to the backend,
 * which verifies it before creating the PaymentIntent.
 *
 * If the prompt is cancelled, or the keystore refuses the operation, nothing
 * is signed and no payment starts.
 */
private fun signPaymentConsent(
    auth: BiometricAuthenticator,
    signer: PaymentConsentSigner,
    shop: ShopUiState,
    onSigned: (PaymentConsentArtifact) -> Unit,
    onError: (String) -> Unit,
) {
    val payload = buildPaymentConsentPayload(shop)
    val bytes = payload.canonicalBytes()
    val signature = signer.newSignature().fold(
        onSuccess = { it },
        onFailure = { error ->
            onError(
                error.message?.ifBlank { null }
                    ?: "The payment consent key could not be initialised.",
            )
            return
        },
    )
    auth.authenticate(
        title = "Confirm payment",
        subtitle = "Authenticate to consent to ${formatMoney(payload.amount, payload.currency)}.",
        cryptoObject = BiometricPrompt.CryptoObject(signature),
        onSuccess = {
            signer.sign(signature, bytes)
                .onSuccess { rawSignature ->
                    signer.publicJwk()
                        .onSuccess { jwk ->
                            onSigned(
                                PaymentConsentArtifact(
                                    payload = payload,
                                    payloadBase64 = bytes.base64Url(),
                                    signature = rawSignature.base64Url(),
                                    jwk = jwk,
                                ),
                            )
                        }
                        .onFailure { error ->
                            onError("Payment consent could not be sealed: ${error.message}")
                        }
                }
                .onFailure { error ->
                    onError("Payment consent signing failed: ${error.message}")
                }
        },
        onError = { message -> onError("Biometric authentication failed: $message") },
    )
}
