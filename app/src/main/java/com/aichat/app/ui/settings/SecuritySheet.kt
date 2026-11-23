package com.aichat.app.ui.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aichat.app.core.security.BiometricAvailability
import com.aichat.app.core.security.BiometricStatus
import com.aichat.app.ui.components.AppBottomSheet
import com.aichat.app.ui.components.IconTile
import com.aichat.app.ui.security.rememberBiometricAuthenticator
import com.aichat.app.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuritySheet(
    requireBiometrics: Boolean,
    onRequireBiometrics: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val authenticator = rememberBiometricAuthenticator()
    var status by remember {
        mutableStateOf(
            authenticator?.status() ?: BiometricStatus(
                availability = BiometricAvailability.UNKNOWN,
                message = "Biometric authentication is not available in this context",
            ),
        )
    }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackError by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        status = authenticator?.status() ?: status
    }

    fun requestBiometrics() {
        val auth = authenticator
        if (auth == null) {
            feedbackError = true
            feedback = "Biometric authentication is not available in this context."
            return
        }
        auth.authenticate(
            title = "Enable biometric authentication",
            subtitle = "Confirm your fingerprint or face to protect wallet payments.",
            onSuccess = {
                onRequireBiometrics(true)
                feedbackError = false
                feedback = "Biometric authentication enabled."
            },
            onError = { error ->
                feedbackError = true
                feedback = error
            },
        )
    }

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
            Text("Security", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Protect wallet actions with Android biometrics. Payments sign a " +
                    "device-bound consent receipt with a Keystore key that biometrics unlock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp),
            )
            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(icon = Icons.Rounded.Fingerprint, size = 40.dp, iconSize = 19.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Biometric authentication",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        status.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.isAvailable) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
                Switch(
                    checked = requireBiometrics,
                    enabled = status.isAvailable || requireBiometrics,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            requestBiometrics()
                        } else {
                            onRequireBiometrics(false)
                            feedbackError = false
                            feedback = "App lock disabled. Payments still require biometric authentication."
                        }
                    },
                )
            }

            if (requireBiometrics) {
                Spacer(Modifier.height(12.dp))
                if (status.isAvailable) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = SuccessGreen,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "Enabled  -  biometric app unlock. Payments always require consent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            authenticator?.authenticate(
                                title = "Test biometric authentication",
                                subtitle = "Confirm your fingerprint or face.",
                                onSuccess = {
                                    feedbackError = false
                                    feedback = "Authentication successful."
                                },
                                onError = { error ->
                                    feedbackError = true
                                    feedback = error
                                },
                            )
                        },
                        enabled = status.isAvailable,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Test authentication")
                    }
                } else {
                    Text(
                        "Biometric authentication is required but unavailable. " +
                            "Enroll a fingerprint or face, or turn this switch off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (!status.isAvailable) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        val intent = authenticator?.enrollmentIntent()
                        if (intent == null) {
                            feedbackError = true
                            feedback = "Open Settings → Security to enroll a fingerprint or face."
                        } else {
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                feedbackError = true
                                feedback = "Open Settings → Security to enroll a fingerprint or face."
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Open device security settings")
                }
            }

            feedback?.let { message ->
                Spacer(Modifier.height(12.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (feedbackError) MaterialTheme.colorScheme.error else SuccessGreen,
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "The prompt uses AndroidX Biometric. Biometric data stays in the device's secure hardware; " +
                    "this app only receives a success or failure callback.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Done")
            }
        }
    }
}
