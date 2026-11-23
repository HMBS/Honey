package com.aichat.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aichat.app.domain.model.HermesConnection
import com.aichat.app.ui.components.AppTextField
import com.aichat.app.ui.theme.BrandYellow
import com.aichat.app.ui.theme.OnBrandYellow

private enum class HermesTransport { GATEWAY, SSH }
private enum class HermesSignIn { PASSWORD, BROWSER, TOKEN }

@Composable
fun HermesConnectScreen(
    initial: HermesConnection,
    onSave: (HermesConnection) -> Unit,
    onDismiss: () -> Unit,
) {
    var transport by rememberSaveable {
        mutableStateOf(
            if (initial.transport == "ssh") HermesTransport.SSH else HermesTransport.GATEWAY,
        )
    }
    var address by rememberSaveable { mutableStateOf(initial.address) }
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var port by rememberSaveable { mutableStateOf(initial.port.ifBlank { "22" }) }
    var signIn by rememberSaveable {
        mutableStateOf(
            when (initial.signIn) {
                "browser" -> HermesSignIn.BROWSER
                "token" -> HermesSignIn.TOKEN
                else -> HermesSignIn.PASSWORD
            },
        )
    }
    var username by rememberSaveable { mutableStateOf(initial.username) }
    var password by rememberSaveable { mutableStateOf(initial.password) }
    var token by rememberSaveable { mutableStateOf(initial.token) }
    var rememberSecret by rememberSaveable { mutableStateOf(initial.rememberSecret) }
    var showPassword by remember { mutableStateOf(false) }
    var showToken by remember { mutableStateOf(false) }
    var connectionOption by rememberSaveable { mutableStateOf(initial.connectionOption) }
    var optionsOpen by remember { mutableStateOf(false) }

    val addressValid = if (transport == HermesTransport.GATEWAY) {
        address.startsWith("http://") || address.startsWith("https://")
    } else {
        address.isNotBlank() && port.toIntOrNull()?.let { it in 1..65535 } == true
    }
    val signInValid = when (signIn) {
        HermesSignIn.PASSWORD -> username.isNotBlank() && password.isNotBlank()
        HermesSignIn.BROWSER -> true
        HermesSignIn.TOKEN -> token.isNotBlank()
    }
    val canConnect = addressValid && signInValid

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(onClickLabel = "Back", onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Connect",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.size(40.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    HermesSegmentedControl(
                        options = listOf("Gateway address", "SSH & Mosh"),
                        selected = transport.ordinal,
                        onSelect = { transport = HermesTransport.entries[it] },
                    )

                    Spacer(Modifier.height(18.dp))
                    HermesSectionLabel("Server")
                    HermesCard {
                        AppTextField(
                            value = address,
                            onValueChange = { address = it.trim() },
                            label = if (transport == HermesTransport.GATEWAY) "Address" else "Host",
                            placeholder = if (transport == HermesTransport.GATEWAY) {
                                "https://hermes.example.com"
                            } else {
                                "hermes.example.com"
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (transport == HermesTransport.GATEWAY) {
                                    KeyboardType.Uri
                                } else {
                                    KeyboardType.Text
                                },
                            ),
                        )
                        if (transport == HermesTransport.SSH) {
                            Spacer(Modifier.height(12.dp))
                            AppTextField(
                                value = port,
                                onValueChange = { value ->
                                    port = value.filter(Char::isDigit).take(5)
                                },
                                label = "Port",
                                placeholder = "22",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        AppTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = "Name · optional",
                            placeholder = "Home, Studio...",
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (transport == HermesTransport.GATEWAY) {
                                "Use your Hermes API server address, for example https://hermes.example.com or http://100.x.x.x:8642. Honey adds /v1 when it is missing."
                            } else {
                                "Your Hermes host and SSH port. Mosh is used when the server supports it."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    HermesSectionLabel("Sign In")
                    HermesCard {
                        HermesSegmentedControl(
                            options = listOf("Password", "Browser", "Token"),
                            selected = signIn.ordinal,
                            onSelect = { signIn = HermesSignIn.entries[it] },
                        )
                        Spacer(Modifier.height(10.dp))
                        if (signIn != HermesSignIn.TOKEN) {
                            Text(
                                if (signIn == HermesSignIn.PASSWORD) {
                                    "Honey signs in to your dashboard and reads the API server key automatically. If that fails, switch to Token and paste API_SERVER_KEY."
                                } else {
                                    "Browser sign-in is not available yet. Use Password or Token."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        when (signIn) {
                            HermesSignIn.PASSWORD -> {
                                AppTextField(
                                    value = username,
                                    onValueChange = { username = it.trim() },
                                    label = "Username",
                                    placeholder = "Your dashboard username",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                )
                                Spacer(Modifier.height(12.dp))
                                AppTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = "Password",
                                    placeholder = "Your dashboard password",
                                    visualTransformation = if (showPassword) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                HermesRememberRow(
                                    label = "Remember password",
                                    checked = rememberSecret,
                                    onCheckedChange = { rememberSecret = it },
                                )
                            }

                            HermesSignIn.BROWSER -> {
                                Text(
                                    "A browser window will open so you can sign in to your Hermes dashboard.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            HermesSignIn.TOKEN -> {
                                AppTextField(
                                    value = token,
                                    onValueChange = { token = it.trim() },
                                    label = "Token",
                                    placeholder = "Paste your Hermes token",
                                    visualTransformation = if (showToken) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { showToken = !showToken }) {
                                            Icon(
                                                if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showToken) "Hide token" else "Show token",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                HermesRememberRow(
                                    label = "Remember token",
                                    checked = rememberSecret,
                                    onCheckedChange = { rememberSecret = it },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { optionsOpen = true }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Connection Options",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                connectionOption,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = optionsOpen,
                            onDismissRequest = { optionsOpen = false },
                        ) {
                            listOf("Default", "Tailscale", "Custom").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        connectionOption = option
                                        optionsOpen = false
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }

                Button(
                    onClick = {
                        onSave(
                            HermesConnection(
                                transport = if (transport == HermesTransport.SSH) "ssh" else "gateway",
                                address = address,
                                port = port,
                                name = name,
                                signIn = when (signIn) {
                                    HermesSignIn.BROWSER -> "browser"
                                    HermesSignIn.TOKEN -> "token"
                                    HermesSignIn.PASSWORD -> "password"
                                },
                                username = username,
                                password = password,
                                token = token,
                                rememberSecret = rememberSecret,
                                connectionOption = connectionOption,
                            ),
                        )
                        onDismiss()
                    },
                    enabled = canConnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandYellow,
                        contentColor = OnBrandYellow,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Text(
                        "Connect",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HermesSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

@Composable
private fun HermesCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                RoundedCornerShape(18.dp),
            )
            .padding(16.dp),
    ) {
        content()
    }
}

@Composable
private fun HermesSegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (index == selected) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
                        } else {
                            androidx.compose.ui.graphics.Color.Transparent
                        },
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (index == selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun HermesRememberRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
