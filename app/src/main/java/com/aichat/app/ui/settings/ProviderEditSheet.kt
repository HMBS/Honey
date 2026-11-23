package com.aichat.app.ui.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.aichat.app.data.provider.ProviderCatalog
import com.aichat.app.domain.model.ModelInfo
import com.aichat.app.domain.model.ProviderConfig
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.ui.components.AppBottomSheet
import com.aichat.app.ui.components.AppTextField
import com.aichat.app.ui.components.IconTile
import com.aichat.app.ui.components.ProviderAvatar
import com.aichat.app.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderEditSheet(
    provider: ProviderType,
    initial: ProviderConfig,
    validation: ValidationState,
    modelList: ModelListState,
    oauthConfigured: Boolean,
    onDismiss: () -> Unit,
    onValidate: (ProviderConfig) -> Unit,
    onLoadModels: (ProviderConfig) -> Unit,
    onSave: (ProviderConfig, Boolean) -> Unit,
    onClear: (ProviderType) -> Unit,
    onLaunchSso: () -> Boolean,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(provider) { mutableStateOf(initial) }
    var showKey by remember { mutableStateOf(false) }
    var makeActive by remember { mutableStateOf(true) }
    var showSsoInfo by remember { mutableStateOf(false) }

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
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProviderAvatar(provider = provider, size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(provider.displayName, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (draft.isConfigured) draft.model else "Not connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            AppTextField(
                value = draft.apiKey,
                onValueChange = { draft = draft.copy(apiKey = it.trim()) },
                label = if (provider.requiresApiKey) "API key" else "API key (optional)",
                placeholder = ProviderCatalog.keyHint(provider),
                isError = keyFormatWarning(provider, draft.apiKey) != null,
                supportingText = keyFormatWarning(provider, draft.apiKey)
                    ?: if (provider.requiresApiKey) {
                        "Validated live with a read-only /models request."
                    } else {
                        "Local servers ignore this. Add a key only for hosted endpoints, such as Ollama Cloud."
                    },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showKey) "Hide key" else "Show key",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, ProviderCatalog.docsUrl(provider).toUri())
                        runCatching { context.startActivity(intent) }
                    },
                ) {
                    Text(ProviderCatalog.setupLinkLabel(provider))
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (draft.apiKey.isNotBlank() || draft.oauthAccessToken.isNotBlank()) {
                    TextButton(onClick = {
                        onClear(provider)
                        draft = draft.copy(apiKey = "", oauthAccessToken = "")
                    }) {
                        Text("Remove key", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (provider == ProviderType.AZURE_OPENAI) {
                AppTextField(
                    value = draft.azureEndpoint,
                    onValueChange = { draft = draft.copy(azureEndpoint = it.trim()) },
                    label = "Resource endpoint",
                    placeholder = "https://my-resource.openai.azure.com",
                )
                Spacer(Modifier.height(12.dp))
                AppTextField(
                    value = draft.azureDeployment,
                    onValueChange = { draft = draft.copy(azureDeployment = it.trim()) },
                    label = "Deployment name",
                    placeholder = "gpt-4o-mini",
                )
                Spacer(Modifier.height(12.dp))
                AppTextField(
                    value = draft.azureApiVersion,
                    onValueChange = { draft = draft.copy(azureApiVersion = it.trim()) },
                    label = "API version",
                    placeholder = "2024-10-21",
                )
                Spacer(Modifier.height(12.dp))
                AppTextField(
                    value = draft.model,
                    onValueChange = { draft = draft.copy(model = it.trim()) },
                    label = "Model label",
                    placeholder = provider.defaultModel,
                )
            } else {
                AppTextField(
                    value = draft.baseUrl,
                    onValueChange = { draft = draft.copy(baseUrl = it.trim()) },
                    label = "Base URL",
                    placeholder = ProviderCatalog.baseUrlPlaceholder(provider),
                    supportingText = ProviderCatalog.baseUrlHint(provider),
                )
                Spacer(Modifier.height(12.dp))
                AppTextField(
                    value = draft.model,
                    onValueChange = { draft = draft.copy(model = it.trim()) },
                    label = "Model",
                    placeholder = ProviderCatalog.modelPlaceholder(provider),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onLoadModels(draft) },
                        enabled = modelList !is ModelListState.Loading &&
                            (provider == ProviderType.AZURE_OPENAI || draft.baseUrl.isNotBlank()),
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Load models from server")
                    }
                    Spacer(Modifier.weight(1f))
                    when (modelList) {
                        ModelListState.Idle -> Unit
                        ModelListState.Loading -> CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        is ModelListState.Ready -> Text(
                            "${modelList.ids.size} found",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        is ModelListState.Failure -> Text(
                            "Lookup failed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (modelList is ModelListState.Failure) {
                    Text(
                        modelList.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                val suggestions = when (modelList) {
                    is ModelListState.Ready -> modelList.ids.map { id ->
                        ModelInfo(
                            id = id,
                            displayName = id,
                            provider = provider,
                            contextWindow = ProviderCatalog.contextWindowFor(provider, id),
                        )
                    }

                    else -> ProviderCatalog.modelsFor(provider)
                }
                if (suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestions.take(40).forEach { model ->
                            SuggestionPill(
                                label = model.displayName,
                                selected = draft.model == model.id,
                                onClick = { draft = draft.copy(model = model.id) },
                            )
                        }
                    }
                }
                if (provider == ProviderType.OPENAI) {
                    Spacer(Modifier.height(12.dp))
                    AppTextField(
                        value = draft.organization,
                        onValueChange = { draft = draft.copy(organization = it.trim()) },
                        label = "Organization ID",
                        placeholder = "Optional",
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon = Icons.Rounded.Key, size = 34.dp, iconSize = 16.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enterprise SSO", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (oauthConfigured) "Auth0 / OIDC via Custom Tabs"
                        else "Configure Auth0 build properties to enable",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = { if (!onLaunchSso()) showSsoInfo = true },
                    shape = CircleShape,
                ) { Text(if (oauthConfigured) "Sign in" else "Set up") }
            }

            Spacer(Modifier.height(16.dp))
            ValidationRow(validation)

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Set as active provider", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Switch(checked = makeActive, onCheckedChange = { makeActive = it })
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onValidate(draft) },
                    enabled = draft.effectiveToken.isNotBlank() || !provider.requiresApiKey,
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                ) { Text("Test") }
                Button(
                    onClick = { onSave(draft, makeActive) },
                    enabled = draft.model.isNotBlank() &&
                        (provider == ProviderType.AZURE_OPENAI || draft.baseUrl.isNotBlank()),
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                ) { Text("Save") }
            }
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
private fun SuggestionPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ValidationRow(validation: ValidationState) {
    when (validation) {
        ValidationState.Idle -> Unit
        ValidationState.Testing -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(9.dp))
            Text("Testing endpoint and credentials…", style = MaterialTheme.typography.bodySmall)
        }
        ValidationState.Success -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = SuccessGreen,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Connection successful.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        is ValidationState.Failure -> Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                validation.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun keyFormatWarning(provider: ProviderType, key: String): String? {
    if (key.isBlank()) return null
    return when (provider) {
        ProviderType.OPENAI -> if (key.length < 8) "This key looks too short." else null
        ProviderType.ANTHROPIC -> if (!key.startsWith("sk-ant-")) "Anthropic keys usually start with sk-ant-." else null
        ProviderType.GEMINI -> if (!key.startsWith("AIza")) "Google AI keys usually start with AIza." else null
        ProviderType.AZURE_OPENAI -> if (key.length < 16) "Azure keys are typically 32 characters." else null
        ProviderType.DEEPSEEK -> if (key.length < 8) "This key looks too short." else null
        ProviderType.MOONSHOT -> if (key.length < 8) "This key looks too short." else null
        ProviderType.MINIMAX -> if (key.length < 16) "MiniMax keys are usually 100+ characters." else null
        ProviderType.GROQ -> if (!key.startsWith("gsk_")) "Groq keys usually start with gsk_." else null
        ProviderType.OPENROUTER -> if (!key.startsWith("sk-or-")) "OpenRouter keys usually start with sk-or-v1-." else null
        ProviderType.OLLAMA, ProviderType.LM_STUDIO, ProviderType.CUSTOM, ProviderType.HERMES -> null
    }
}
