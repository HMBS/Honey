package com.aichat.app.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.aichat.app.data.shop.normalizeShopBaseUrl
import com.aichat.app.data.shop.normalizeShopMcpUrl
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.SttEngine
import com.aichat.app.domain.model.ThemeMode
import com.aichat.app.domain.model.TtsEngine
import com.aichat.app.ui.components.AppBottomSheet
import com.aichat.app.ui.components.AppTextField
import com.aichat.app.ui.components.IconTile
import com.aichat.app.ui.theme.SuccessGreen
import kotlinx.coroutines.delay

/** Shared bottom-sheet shell: big title, muted subtitle, then scrollable content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSheet(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp),
            )
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

@Composable
fun AppearanceSheet(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var prompt by remember(settings.defaultSystemPrompt) { mutableStateOf(settings.defaultSystemPrompt) }
    var temperature by remember(settings.temperature) { mutableStateOf(settings.temperature.toFloat()) }
    var maxTokensText by remember(settings.maxTokens) { mutableStateOf(settings.maxTokens.toString()) }

    LaunchedEffect(prompt) {
        delay(600)
        if (prompt != settings.defaultSystemPrompt) {
            onUpdateSettings { it.copy(defaultSystemPrompt = prompt) }
        }
    }
    LaunchedEffect(maxTokensText) {
        delay(600)
        val value = maxTokensText.toIntOrNull()
        if (value != null && value in 64..32_000 && value != settings.maxTokens) {
            onUpdateSettings { it.copy(maxTokens = value) }
        }
    }

    SettingsSheet(
        title = "Appearance & defaults",
        subtitle = "Theme, system prompt and generation defaults for new chats.",
        onDismiss = onDismiss,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                ChoicePill(
                    label = when (mode) {
                        ThemeMode.SYSTEM -> "System"
                        ThemeMode.DARK -> "Dark"
                        ThemeMode.LIGHT -> "Light"
                    },
                    selected = settings.themeMode == mode,
                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        AppTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = "Default system prompt",
            placeholder = "You are a helpful assistant…",
            singleLine = false,
            minLines = 3,
            maxLines = 6,
        )

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Temperature", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text(
                "%.1f".format(temperature),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = temperature,
            onValueChange = { temperature = it },
            onValueChangeFinished = { onUpdateSettings { it.copy(temperature = temperature.toDouble()) } },
            valueRange = 0f..2f,
            steps = 19,
        )

        AppTextField(
            value = maxTokensText,
            onValueChange = { value -> maxTokensText = value.filter(Char::isDigit).take(6) },
            label = "Default max output tokens",
            placeholder = "2048",
            supportingText = "64 – 32,000",
        )

        Spacer(Modifier.height(10.dp))
        ToggleRow(
            title = "Auto-speak replies",
            subtitle = "Read every assistant response aloud.",
            checked = settings.autoSpeak,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoSpeak = enabled) } },
        )
    }
}

@Composable
fun VoiceSheet(
    settings: AppSettings,
    deepgramConfigured: Boolean,
    deepgramValidation: ValidationState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSaveDeepgramKey: (String) -> Unit,
    onTestDeepgramKey: (String?) -> Unit,
    onClearDeepgramKey: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var deepgramKey by remember { mutableStateOf("") }
    val usesDeepgram = settings.sttEngine == SttEngine.DEEPGRAM ||
        settings.ttsEngine == TtsEngine.DEEPGRAM

    SettingsSheet(
        title = "Voice & speech",
        subtitle = "Choose how the mic listens and how replies are spoken.",
        onDismiss = onDismiss,
    ) {
        SectionLabel("Speech-to-text")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoicePill(
                label = "Native",
                selected = settings.sttEngine == SttEngine.NATIVE,
                onClick = { onUpdateSettings { it.copy(sttEngine = SttEngine.NATIVE) } },
            )
            ChoicePill(
                label = "Whisper",
                selected = settings.sttEngine == SttEngine.WHISPER,
                onClick = { onUpdateSettings { it.copy(sttEngine = SttEngine.WHISPER) } },
            )
            ChoicePill(
                label = "Deepgram",
                selected = settings.sttEngine == SttEngine.DEEPGRAM,
                onClick = { onUpdateSettings { it.copy(sttEngine = SttEngine.DEEPGRAM) } },
            )
        }
        Text(
            when (settings.sttEngine) {
                SttEngine.NATIVE ->
                    "Continuous on-device recognition with a live waveform. Used by hands-free mode."
                SttEngine.WHISPER ->
                    "Records a clip and sends it to OpenAI /audio/transcriptions. Requires an OpenAI key."
                SttEngine.DEEPGRAM ->
                    "Records a clip and sends it to Deepgram /v1/listen. Manual recording only."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (settings.sttEngine == SttEngine.DEEPGRAM) {
            Spacer(Modifier.height(12.dp))
            AppTextField(
                value = settings.deepgramSttModel,
                onValueChange = { value ->
                    onUpdateSettings { it.copy(deepgramSttModel = value.trim().take(40)) }
                },
                label = "Deepgram model",
                placeholder = "nova-3",
                supportingText = "Nova-3 is Deepgram's latest general-purpose speech model.",
            )
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("Text-to-speech")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoicePill(
                label = "Android TTS",
                selected = settings.ttsEngine == TtsEngine.ANDROID,
                onClick = { onUpdateSettings { it.copy(ttsEngine = TtsEngine.ANDROID) } },
            )
            ChoicePill(
                label = "OpenAI TTS",
                selected = settings.ttsEngine == TtsEngine.OPENAI,
                onClick = { onUpdateSettings { it.copy(ttsEngine = TtsEngine.OPENAI) } },
            )
            ChoicePill(
                label = "Deepgram",
                selected = settings.ttsEngine == TtsEngine.DEEPGRAM,
                onClick = { onUpdateSettings { it.copy(ttsEngine = TtsEngine.DEEPGRAM) } },
            )
        }

        when (settings.ttsEngine) {
            TtsEngine.OPENAI -> {
                Spacer(Modifier.height(12.dp))
                SectionLabel("Voice")
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    listOf("alloy", "echo", "fable", "onyx", "nova", "shimmer").forEach { voice ->
                        ChoicePill(
                            label = voice.replaceFirstChar(Char::uppercase),
                            selected = settings.openAiVoice == voice,
                            onClick = { onUpdateSettings { it.copy(openAiVoice = voice) } },
                        )
                    }
                }
                Text(
                    "Streams raw PCM from /v1/audio/speech with pause and resume support.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            TtsEngine.DEEPGRAM -> {
                Spacer(Modifier.height(12.dp))
                SectionLabel("Aura-2 voice")
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    DEEPGRAM_VOICES.forEach { voice ->
                        ChoicePill(
                            label = voice.second,
                            selected = settings.deepgramVoice == voice.first,
                            onClick = { onUpdateSettings { it.copy(deepgramVoice = voice.first) } },
                        )
                    }
                }
                Text(
                    "Streams raw 24 kHz PCM from /v1/speak with pause and resume support.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            TtsEngine.ANDROID -> Unit
        }

        if (usesDeepgram || deepgramConfigured) {
            Spacer(Modifier.height(22.dp))
            SectionLabel("Deepgram account")
            if (deepgramConfigured) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("API key saved", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Sealed in the Android Keystore vault.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onTestDeepgramKey(deepgramKey.ifBlank { null }) },
                        shape = CircleShape,
                    ) { Text("Test key") }
                    TextButton(onClick = {
                        deepgramKey = ""
                        onClearDeepgramKey()
                    }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(6.dp))
                AppTextField(
                    value = deepgramKey,
                    onValueChange = { deepgramKey = it.trim() },
                    label = "Replace key (optional)",
                    placeholder = "Paste a new Deepgram key",
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onSaveDeepgramKey(deepgramKey)
                        deepgramKey = ""
                    },
                    enabled = deepgramKey.isNotBlank(),
                    shape = CircleShape,
                ) { Text("Save new key") }
            } else {
                AppTextField(
                    value = deepgramKey,
                    onValueChange = { deepgramKey = it.trim() },
                    label = "Deepgram API key",
                    placeholder = "Paste your Deepgram key",
                    supportingText = "Stored encrypted and sent only to api.deepgram.com.",
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onSaveDeepgramKey(deepgramKey)
                            deepgramKey = ""
                        },
                        enabled = deepgramKey.isNotBlank(),
                        shape = CircleShape,
                    ) { Text("Save key") }
                    TextButton(onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, "https://console.deepgram.com".toUri())
                        runCatching { context.startActivity(intent) }
                    }) {
                        Text("Get a key")
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            ValidationRow(deepgramValidation)
        }

        Spacer(Modifier.height(20.dp))
        AppTextField(
            value = settings.preferredSpeechLanguage,
            onValueChange = { value -> onUpdateSettings { it.copy(preferredSpeechLanguage = value.take(12)) } },
            label = "Speech language tag",
            placeholder = "en-US",
            supportingText = "BCP-47 tag, e.g. en-US, de-DE, pt-BR",
        )
    }
}

private val DEEPGRAM_VOICES = listOf(
    "aura-2-thalia-en" to "Thalia",
    "aura-2-andromeda-en" to "Andromeda",
    "aura-2-helena-en" to "Helena",
    "aura-2-apollo-en" to "Apollo",
    "aura-2-arcas-en" to "Arcas",
    "aura-2-aries-en" to "Aries",
    "aura-2-asteria-en" to "Asteria",
    "aura-2-athena-en" to "Athena",
    "aura-2-aurora-en" to "Aurora",
    "aura-2-zeus-en" to "Zeus",
)

@Composable
fun ShopConnectionsSheet(
    settings: AppSettings,
    probes: ShopProbes,
    onSave: (String, String, String) -> Unit,
    onTest: (String, String, String) -> Unit,
    onResetProbes: () -> Unit,
    onDismiss: () -> Unit,
) {
    val defaults = remember { AppSettings() }
    var storefront by remember(settings.shopStorefrontUrl) {
        mutableStateOf(settings.shopStorefrontUrl)
    }
    var mcp by remember(settings.shopMcpServerUrl) {
        mutableStateOf(settings.shopMcpServerUrl)
    }
    var stripe by remember(settings.shopStripeBackendUrl) {
        mutableStateOf(settings.shopStripeBackendUrl)
    }

    val normalizedStorefront = normalizeShopBaseUrl(storefront)
    val normalizedMcp = normalizeShopMcpUrl(mcp)
    val normalizedStripe = normalizeShopBaseUrl(stripe)
    val canSave = normalizedStorefront != null && normalizedMcp != null && normalizedStripe != null

    fun resetProbe() = onResetProbes()

    SettingsSheet(
        title = "Shop connections",
        subtitle = "Point the shop at your storefront, merchant MCP server and test payment backend.",
        onDismiss = onDismiss,
    ) {
        AppTextField(
            value = storefront,
            onValueChange = {
                storefront = it
                resetProbe()
            },
            label = "Storefront URL",
            placeholder = "https://shop.example.com",
            isError = probes.storefront is ShopProbeState.Failed,
            supportingContent = {
                ShopProbeSupport(
                    state = probes.storefront,
                    hint = "Serves the catalog and product images. Not configured by default.",
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(Modifier.height(16.dp))
        AppTextField(
            value = mcp,
            onValueChange = {
                mcp = it
                resetProbe()
            },
            label = "MCP server URL",
            placeholder = "https://shop.example.com/mcp",
            isError = probes.mcp is ShopProbeState.Failed,
            supportingContent = {
                ShopProbeSupport(
                    state = probes.mcp,
                    hint = "The merchant's Model Context Protocol endpoint. /mcp is added if you omit the path.",
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(Modifier.height(16.dp))
        AppTextField(
            value = stripe,
            onValueChange = {
                stripe = it
                resetProbe()
            },
            label = "Stripe test backend URL",
            placeholder = "https://payments.example.com",
            isError = probes.stripe is ShopProbeState.Failed,
            supportingContent = {
                ShopProbeSupport(
                    state = probes.stripe,
                    hint = "Creates test PaymentIntents and opens PaymentSheet. Not configured by default; use http://10.0.2.2:4242 locally.",
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
        )

        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                onSave(normalizedStorefront!!, normalizedMcp!!, normalizedStripe!!)
                onDismiss()
            },
            enabled = canSave,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Save")
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onTest(storefront, mcp, stripe) },
                shape = CircleShape,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Test")
            }
            TextButton(
                onClick = {
                    storefront = defaults.shopStorefrontUrl
                    mcp = defaults.shopMcpServerUrl
                    stripe = defaults.shopStripeBackendUrl
                    resetProbe()
                },
            ) {
                Text("Use defaults")
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "This is a test service - no real payment is performed.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ShopProbeSupport(state: ShopProbeState, hint: String) {
    when (state) {
        ShopProbeState.Idle, ShopProbeState.Checking -> Text(
            if (state == ShopProbeState.Checking) "Checking…" else hint,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        is ShopProbeState.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Connection successful",
                tint = SuccessGreen,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                state.message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        is ShopProbeState.Failed -> Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                state.message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun DataPrivacySheet(
    onDeleteAllChats: () -> Unit,
    onRemoveAllKeys: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmChats by remember { mutableStateOf(false) }
    var confirmKeys by remember { mutableStateOf(false) }

    SettingsSheet(
        title = "Data & privacy",
        subtitle = "Everything stays on this device unless you send it to a provider.",
        onDismiss = onDismiss,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                IconTile(icon = Icons.Rounded.Lock, size = 34.dp, iconSize = 16.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Encrypted on device", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Conversations live in a SQLCipher database. Keys and tokens are sealed " +
                            "with AES-256-GCM using a master key held by the Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        OutlinedButton(
            onClick = { confirmChats = true },
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Delete all conversations")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { confirmKeys = true },
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Remove all API keys")
        }
    }

    ConfirmDialog(
        visible = confirmChats,
        title = "Delete all conversations?",
        body = "Every thread and message will be permanently removed from this device.",
        confirmLabel = "Delete",
        onConfirm = {
            confirmChats = false
            onDeleteAllChats()
        },
        onDismiss = { confirmChats = false },
    )
    ConfirmDialog(
        visible = confirmKeys,
        title = "Remove all API keys?",
        body = "Stored keys and OAuth tokens will be erased. You can add them again at any time.",
        confirmLabel = "Remove",
        onConfirm = {
            confirmKeys = false
            onRemoveAllKeys()
        },
        onDismiss = { confirmKeys = false },
    )
}

@Composable
fun AboutSheet(
    oauthConfigured: Boolean,
    onLaunchSso: (Context) -> Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }
    var showSsoInfo by remember { mutableStateOf(false) }

    SettingsSheet(
        title = "Help & support",
        subtitle = "Honey is a bring-your-own-key client. No account required.",
        onDismiss = onDismiss,
    ) {
        InfoRow("Version", version)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 12.dp))
        InfoRow(
            "Providers",
            "OpenAI · Anthropic · Gemini · Azure OpenAI · any OpenAI-compatible endpoint",
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Enterprise SSO", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (oauthConfigured) "Auth0 / OIDC via Custom Tabs" else "Not configured in this build",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { if (!onLaunchSso(context)) showSsoInfo = true },
                shape = CircleShape,
            ) { Text(if (oauthConfigured) "Sign in" else "Set up") }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Responses come directly from the provider you select. Verify anything important  -  " +
                "models can make mistakes.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, "https://platform.openai.com/docs".toUri()),
                )
            }
        }) {
            Text("Provider documentation")
            Spacer(Modifier.width(5.dp))
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
        }
    }

    if (showSsoInfo) {
        AlertDialog(
            onDismissRequest = { showSsoInfo = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Enterprise SSO") },
            text = {
                Text(
                    "Set AUTH0_DOMAIN, AUTH0_CLIENT_ID and AUTH0_REDIRECT_URI in gradle.properties, " +
                        "then register com.aichat.app://oauth as an allowed callback URL. " +
                        "The Custom Tabs flow stores the returned token in the encrypted vault.",
                )
            },
            confirmButton = { TextButton(onClick = { showSsoInfo = false }) { Text("Got it") } },
        )
    }
}

@Composable
internal fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ConfirmDialog(
    visible: Boolean,
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
