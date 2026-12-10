package com.aichat.app.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.domain.model.HermesConnection
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.WalletState
import com.aichat.app.ui.components.IconTile
import com.aichat.app.ui.security.rememberBiometricAuthenticator

private enum class SettingsSheet { SOUL, MEMORY, APPEARANCE, VOICE, DATA, ABOUT }

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    walletState: WalletState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDeleteAllChats: () -> Unit,
    onRemoveAllKeys: () -> Unit,
    onOpenProvider: (ProviderType) -> Unit,
    onLaunchSso: (Context) -> Boolean,
    onSaveHermes: (HermesConnection) -> Unit,
    onSaveDeepgramKey: (String) -> Unit,
    onTestDeepgramKey: (String?) -> Unit,
    onClearDeepgramKey: () -> Unit,
    onRequireBiometrics: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val biometricAuthenticator = rememberBiometricAuthenticator()
    var biometricStatus by remember { mutableStateOf(biometricAuthenticator?.status()) }
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var agentInfo by remember { mutableStateOf<String?>(null) }
    var hermesOpen by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        biometricStatus = biometricAuthenticator?.status()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            "Settings",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(18.dp))

        ScreenSectionLabel("Personal agent")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp),
        ) {
            SettingsRow(
                icon = Icons.Rounded.Psychology,
                title = "Soul",
                subtitle = when {
                    !state.settings.useSoul -> "Off · personality not sent"
                    state.settings.soul.isBlank() -> "Write a persona for Honey"
                    else -> "Persona, tone and boundaries"
                },
            ) {
                sheet = SettingsSheet.SOUL
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRow(
                icon = Icons.Rounded.Bookmark,
                title = "Memory",
                subtitle = when {
                    !state.settings.useMemory -> "Off · memories kept but not sent"
                    state.settings.memories.isEmpty() -> "Teach Honey what matters to you"
                    state.settings.memories.size == 1 -> "1 thing remembered"
                    else -> "${state.settings.memories.size} things remembered"
                },
            ) {
                sheet = SettingsSheet.MEMORY
            }
        }

        Spacer(Modifier.height(24.dp))
        ScreenSectionLabel("Agents")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp),
        ) {
            val hermesActive = state.activeProvider == ProviderType.HERMES &&
                state.configs[ProviderType.HERMES]?.isConfigured == true
            SettingsRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Hermes Agent",
                subtitle = if (hermesActive) {
                    "Active · Gateway or SSH connection"
                } else {
                    "Gateway or SSH connection"
                },
                active = hermesActive,
            ) {
                hermesOpen = true
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRow(Icons.Rounded.Hub, "OpenClaw", "Coming soon") {
                agentInfo = "OpenClaw"
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsRow(Icons.Rounded.Bolt, "Grok Bot", "Coming soon") {
                agentInfo = "Grok Bot"
            }
        }

        Spacer(Modifier.height(24.dp))
        ModelsSection(state = state, onOpenProvider = onOpenProvider)

        Spacer(Modifier.height(24.dp))
        ScreenSectionLabel("Security")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp),
        ) {
            SettingsToggleRow(
                icon = Icons.Rounded.Fingerprint,
                title = "Biometric authentication",
                subtitle = "Unlock the app and confirm payments",
                checked = walletState.settings.requireBiometrics,
                enabled = biometricStatus?.isAvailable == true || walletState.settings.requireBiometrics,
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        onRequireBiometrics(false)
                    } else if (biometricAuthenticator == null || biometricStatus?.isAvailable != true) {
                        Toast.makeText(
                            context,
                            "Biometric authentication is not available on this device.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        biometricAuthenticator.authenticate(
                            title = "Enable biometric authentication",
                            subtitle = "Confirm your fingerprint or face to protect the app and payments.",
                            onSuccess = { onRequireBiometrics(true) },
                            onError = { message ->
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                },
            )
        }

        Spacer(Modifier.height(24.dp))
        ScreenSectionLabel("Preferences")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp),
        ) {
            SettingsRow(Icons.Rounded.Palette, "Appearance", "Theme and generation defaults") {
                sheet = SettingsSheet.APPEARANCE
            }
            SettingsRow(Icons.Rounded.GraphicEq, "Voice & speech", "Microphone and playback") {
                sheet = SettingsSheet.VOICE
            }
            SettingsRow(Icons.Rounded.Shield, "Data & privacy", "Encrypted storage and deletion") {
                sheet = SettingsSheet.DATA
            }
            SettingsRow(Icons.AutoMirrored.Rounded.HelpOutline, "Help & support", "About and enterprise SSO") {
                sheet = SettingsSheet.ABOUT
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    when (sheet) {
        SettingsSheet.SOUL -> SoulSheet(
            settings = state.settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { sheet = null },
        )
        SettingsSheet.MEMORY -> MemorySheet(
            settings = state.settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { sheet = null },
        )
        SettingsSheet.APPEARANCE -> AppearanceSheet(
            settings = state.settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { sheet = null },
        )
        SettingsSheet.VOICE -> VoiceSheet(
            settings = state.settings,
            deepgramConfigured = state.deepgramConfigured,
            deepgramValidation = state.deepgramValidation,
            onUpdateSettings = onUpdateSettings,
            onSaveDeepgramKey = onSaveDeepgramKey,
            onTestDeepgramKey = onTestDeepgramKey,
            onClearDeepgramKey = onClearDeepgramKey,
            onDismiss = { sheet = null },
        )
        SettingsSheet.DATA -> DataPrivacySheet(
            onDeleteAllChats = onDeleteAllChats,
            onRemoveAllKeys = onRemoveAllKeys,
            onDismiss = { sheet = null },
        )
        SettingsSheet.ABOUT -> AboutSheet(
            oauthConfigured = state.oauthConfigured,
            onLaunchSso = onLaunchSso,
            onDismiss = { sheet = null },
        )
        null -> Unit
    }

    agentInfo?.let { agent ->
        AlertDialog(
            onDismissRequest = { agentInfo = null },
            title = { Text(agent) },
            text = { Text("$agent setup is coming soon.") },
            confirmButton = {
                TextButton(onClick = { agentInfo = null }) { Text("Got it") }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    if (hermesOpen) {
        HermesConnectScreen(
            initial = state.hermes,
            onSave = onSaveHermes,
            onDismiss = { hermesOpen = false },
        )
    }
}

@Composable
private fun ScreenSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (active) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Active agent",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
