package com.aichat.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aichat.app.AppContainer
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.ui.chat.ChatIntent
import com.aichat.app.ui.chat.ChatScreen
import com.aichat.app.ui.chat.ChatViewModel
import com.aichat.app.ui.components.AppSnackbarHost
import com.aichat.app.ui.components.AppTab
import com.aichat.app.ui.components.MenuBar
import com.aichat.app.ui.settings.ProviderEditSheet
import com.aichat.app.ui.security.rememberBiometricAuthenticator
import com.aichat.app.ui.settings.SettingsScreen
import com.aichat.app.ui.settings.SettingsViewModel
import com.aichat.app.ui.wallet.WalletScreen
import kotlinx.coroutines.launch

@Composable
fun AiChatApp(container: AppContainer) {
    val chatViewModel: ChatViewModel = viewModel(factory = ChatViewModel.Factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(container))
    val chatState by chatViewModel.state.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.state.collectAsStateWithLifecycle()
    val walletState by container.wallet.state.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val biometricAuthenticator = rememberBiometricAuthenticator()
    val biometricStatus = remember(biometricAuthenticator) { biometricAuthenticator?.status() }

    var tab by rememberSaveable { mutableStateOf(AppTab.HELPING_BEE) }
    var editingProvider by remember { mutableStateOf<ProviderType?>(null) }
    var showBiometricOptIn by rememberSaveable { mutableStateOf(false) }
    val shouldLock = walletState.settings.biometricsConfigured &&
        walletState.settings.requireBiometrics &&
        biometricStatus?.isAvailable == true
    var unlocked by remember { mutableStateOf(!shouldLock) }
    var unlockError by remember { mutableStateOf<String?>(null) }

    fun requestUnlock() {
        val auth = biometricAuthenticator
        if (auth == null) {
            unlockError = "Biometric authentication is not available on this device."
            return
        }
        auth.authenticate(
            title = "Unlock Honey",
            subtitle = "Confirm your fingerprint or face to continue.",
            onSuccess = {
                unlocked = true
                unlockError = null
            },
            onError = { message -> unlockError = message },
        )
    }

    LaunchedEffect(Unit) {
        if (!unlocked) requestUnlock()
    }

    LaunchedEffect(Unit) {
        if (!walletState.settings.biometricsConfigured &&
            biometricStatus?.isAvailable == true
        ) {
            showBiometricOptIn = true
        }
    }

    LaunchedEffect(settingsState.notice) {
        settingsState.notice?.let { message ->
            snackbarHostState.showSnackbar(message)
            settingsViewModel.consumeNotice()
        }
    }

    LaunchedEffect(chatState.shop.notice) {
        chatState.shop.notice?.let { message ->
            snackbarHostState.showSnackbar(message)
            chatViewModel.consumeShopNotice()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        bottomBar = {
            Box(modifier = Modifier.navigationBarsPadding()) {
                MenuBar(
                    current = tab,
                    onSelect = { selected ->
                        tab = selected
                        if (selected == AppTab.HELPING_BEE) {
                            // Honey is a fresh chat surface; past threads
                            // live in Recent chats.
                            chatViewModel.onIntent(ChatIntent.NewThread)
                        }
                        scope.launch { snackbarHostState.currentSnackbarData?.dismiss() }
                    },
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                AppTab.HELPING_BEE -> ChatScreen(
                    state = chatState,
                    onIntent = chatViewModel::onIntent,
                    onNewChat = { chatViewModel.onIntent(ChatIntent.NewThread) },
                    onShopRefresh = chatViewModel::refreshShop,
                    onAddToBasket = chatViewModel::addToBasket,
                    onAddProducts = chatViewModel::addProducts,
                    onBasketQuantity = chatViewModel::setBasketQuantity,
                    onClearBasket = chatViewModel::clearBasket,
                    onAgeConfirmed = chatViewModel::setAgeConfirmed,
                    onPay = chatViewModel::pay,
                    onPaymentPresented = chatViewModel::markPaymentPresented,
                    onPaymentCompleted = chatViewModel::onPaymentCompleted,
                    onPaymentCanceled = chatViewModel::onPaymentCanceled,
                    onPaymentFailed = chatViewModel::onPaymentFailed,
                    onDismissPayment = chatViewModel::dismissPayment,
                    bottomBarHeight = padding.calculateBottomPadding(),
                )

                AppTab.WALLET -> WalletScreen(
                    state = walletState,
                    onAddCard = container.wallet::addCard,
                    onRemoveCard = container.wallet::removeCard,
                    onMakeDefaultCard = container.wallet::makeDefaultCard,
                    onConnectBank = container.wallet::connectBank,
                    onDisconnectBank = container.wallet::disconnectBank,
                    onUpdateLimits = container.wallet::updateLimits,
                    onFreezeWallet = container.wallet::setFrozen,
                    onSetX402Enabled = container.wallet::setX402Enabled,
                    onSetX402AutoApprove = container.wallet::setX402AutoApprove,
                    onRevokeX402 = container.x402::revoke,
                )

                AppTab.SETTINGS -> SettingsScreen(
                    state = settingsState,
                    walletState = walletState,
                    onUpdateSettings = settingsViewModel::updateSettings,
                    onDeleteAllChats = settingsViewModel::deleteAllConversations,
                    onRemoveAllKeys = settingsViewModel::clearAllCredentials,
                    onOpenProvider = { provider -> editingProvider = provider },
                    onLaunchSso = settingsViewModel::launchSso,
                    onSaveHermes = settingsViewModel::saveHermes,
                    onSaveDeepgramKey = settingsViewModel::saveDeepgramKey,
                    onTestDeepgramKey = settingsViewModel::testDeepgramKey,
                    onClearDeepgramKey = settingsViewModel::clearDeepgramKey,
                    onRequireBiometrics = container.wallet::setRequireBiometrics,
                )
            }
        }
    }

    editingProvider?.let { provider ->
        ProviderEditSheet(
            provider = provider,
            initial = settingsState.configs[provider] ?: ProviderConfig(provider),
            validation = settingsState.validation,
            modelList = settingsState.modelList,
            oauthConfigured = settingsState.oauthConfigured,
            onDismiss = {
                editingProvider = null
                settingsViewModel.resetValidation()
                settingsViewModel.resetModelList()
            },
            onValidate = { config -> settingsViewModel.validate(config) },
            onLoadModels = { config -> settingsViewModel.loadModels(config) },
            onSave = { config, makeActive ->
                settingsViewModel.save(config, makeActive)
                editingProvider = null
                settingsViewModel.resetValidation()
                settingsViewModel.resetModelList()
            },
            onClear = { target -> settingsViewModel.clearCredentials(target) },
            onLaunchSso = { settingsViewModel.launchSso(context) },
        )
    }

    if (showBiometricOptIn && unlocked) {
        AlertDialog(
            onDismissRequest = {
                showBiometricOptIn = false
                container.wallet.setRequireBiometrics(false)
            },
            title = { Text("Enable biometric authentication?") },
            text = {
                Text("Unlock the app and confirm payments with your fingerprint or face.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val auth = biometricAuthenticator
                        if (auth == null) {
                            showBiometricOptIn = false
                            container.wallet.setRequireBiometrics(false)
                        } else {
                            auth.authenticate(
                                title = "Enable biometric authentication",
                                subtitle = "Confirm your fingerprint or face to protect the app and payments.",
                                onSuccess = {
                                    container.wallet.setRequireBiometrics(true)
                                    showBiometricOptIn = false
                                },
                                onError = {
                                    container.wallet.setRequireBiometrics(false)
                                    showBiometricOptIn = false
                                },
                            )
                        }
                    },
                ) {
                    Text("Enable")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBiometricOptIn = false
                        container.wallet.setRequireBiometrics(false)
                    },
                ) {
                    Text("Not now")
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    if (!unlocked) {
        LockedAppScreen(
            error = unlockError,
            onUnlock = ::requestUnlock,
        )
    }
}

@Composable
private fun LockedAppScreen(
    error: String?,
    onUnlock: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(42.dp),
        )
        Spacer(Modifier.height(18.dp))
        Text(
            "Honey is locked",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Confirm your fingerprint or face to continue.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onUnlock,
            shape = RoundedCornerShape(24.dp),
        ) {
            Text("Unlock")
        }
    }
}
