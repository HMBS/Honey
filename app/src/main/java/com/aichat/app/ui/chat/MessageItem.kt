package com.aichat.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aichat.app.core.audio.TtsPlaybackState
import com.aichat.app.core.documents.formatDocumentSize
import com.aichat.app.domain.model.ChatAttachment
import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.MessageRole
import coil.ImageLoader
import com.aichat.app.ui.components.AssistantAvatar
import com.aichat.app.ui.components.MarkdownView
import com.aichat.app.ui.components.TypingDots
import com.aichat.app.ui.shop.ShopProductCard
import com.aichat.app.ui.theme.BrandYellow
import kotlinx.coroutines.delay

@Composable
fun MessageItem(
    message: ChatMessage,
    streaming: Boolean,
    onSpeak: (ChatMessage) -> Unit,
    onRetry: () -> Unit,
    speaking: Boolean = false,
    ttsPlayback: TtsPlaybackState = TtsPlaybackState.Idle,
    onPauseSpeaking: () -> Unit = {},
    onResumeSpeaking: () -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    shopQuantityOf: (String) -> Int = { 0 },
    shopImageLoader: ImageLoader? = null,
    onShopAdd: (String, Int) -> Unit = { _, _ -> },
    onShopAddAll: (List<String>) -> Unit = {},
    onOpenBasket: () -> Unit = {},
    onApproveX402: (String) -> Unit = {},
    onRaiseX402Cap: (String) -> Unit = {},
    onRetryX402: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (message.role) {
        MessageRole.USER -> UserMessage(message, modifier)
        MessageRole.ERROR -> ErrorMessage(message, onRetry, modifier)
        MessageRole.ASSISTANT -> AssistantMessage(
            message = message,
            streaming = streaming,
            onSpeak = onSpeak,
            onRetry = onRetry,
            speaking = speaking,
            ttsPlayback = ttsPlayback,
            onPauseSpeaking = onPauseSpeaking,
            onResumeSpeaking = onResumeSpeaking,
            onStopSpeaking = onStopSpeaking,
            shopQuantityOf = shopQuantityOf,
            shopImageLoader = shopImageLoader,
            onShopAdd = onShopAdd,
            onShopAddAll = onShopAddAll,
            onOpenBasket = onOpenBasket,
            onApproveX402 = onApproveX402,
            onRaiseX402Cap = onRaiseX402Cap,
            onRetryX402 = onRetryX402,
            modifier = modifier,
        )
        MessageRole.SYSTEM -> Unit
    }
}

@Composable
private fun UserMessage(message: ChatMessage, modifier: Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomEnd = 4.dp,
                        bottomStart = 18.dp,
                    ),
                )
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column {
                message.attachment?.let { attachment ->
                    UserAttachmentChip(attachment)
                    if (message.content.isNotBlank()) Spacer(Modifier.height(8.dp))
                }
                if (message.content.isNotBlank()) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun UserAttachmentChip(attachment: ChatAttachment) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                attachment.name,
                style = MaterialTheme.typography.labelMedium,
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
                    if (attachment.truncated) append(" · trimmed")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AssistantMessage(
    message: ChatMessage,
    streaming: Boolean,
    onSpeak: (ChatMessage) -> Unit,
    onRetry: () -> Unit,
    speaking: Boolean,
    ttsPlayback: TtsPlaybackState,
    onPauseSpeaking: () -> Unit,
    onResumeSpeaking: () -> Unit,
    onStopSpeaking: () -> Unit,
    shopQuantityOf: (String) -> Int,
    shopImageLoader: ImageLoader?,
    onShopAdd: (String, Int) -> Unit,
    onShopAddAll: (List<String>) -> Unit,
    onOpenBasket: () -> Unit,
    onApproveX402: (String) -> Unit,
    onRaiseX402Cap: (String) -> Unit,
    onRetryX402: (String) -> Unit,
    modifier: Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.content) { mutableStateOf(false) }
    var reasoningOpen by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AssistantAvatar()
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (message.content.isNotBlank() || message.reasoning.isNotBlank() || streaming || speaking) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                topStart = 4.dp,
                                topEnd = 18.dp,
                                bottomEnd = 18.dp,
                                bottomStart = 18.dp,
                            ),
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                ) {
                if (message.reasoning.isNotBlank()) {
                    Column(modifier = Modifier.animateContentSize()) {
                        TextButton(
                            onClick = { reasoningOpen = !reasoningOpen },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        ) {
                            Text(
                                if (reasoningOpen) "Hide thinking" else "Thinking",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                if (reasoningOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        AnimatedVisibility(reasoningOpen) {
                            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                MarkdownView(message.reasoning, muted = true)
                            }
                        }
                    }
                }

                val display = buildString {
                    append(message.content)
                    if (streaming) {
                        if (isNotEmpty()) append(' ')
                        append("▍")
                    }
                }

                when {
                    message.content.isNotBlank() -> MarkdownView(text = display)
                    streaming -> TypingDots(modifier = Modifier.padding(vertical = 5.dp, horizontal = 2.dp))
                }

                if (speaking) {
                    SpeechPlaybackRow(
                        playback = ttsPlayback,
                        onPause = onPauseSpeaking,
                        onResume = onResumeSpeaking,
                        onStop = onStopSpeaking,
                    )
                }
                }
            }

            message.x402Charge?.let { charge ->
                X402MessageCard(
                    charge = charge,
                    onApprove = { onApproveX402(message.id) },
                    onRaiseCap = { onRaiseX402Cap(message.id) },
                    onRetry = { onRetryX402(message.id) },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (message.shopProducts.isNotEmpty() && shopImageLoader != null) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 8.dp),
                ) {
                    items(message.shopProducts, key = { it.id }) { product ->
                        ShopProductCard(
                            product = product,
                            quantity = shopQuantityOf(product.id),
                            imageLoader = shopImageLoader,
                            onAdd = { onShopAdd(product.id, 1) },
                        )
                    }
                }
            }

            if (message.shopAddProductIds.isNotEmpty()) {
                Button(
                    onClick = { onShopAddAll(message.shopAddProductIds) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.height(38.dp),
                ) {
                    Text(
                        if (message.shopAddProductIds.size > 1) "Add both to basket" else "Add to basket",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (message.shopOpenBasket) {
                FilledTonalButton(
                    onClick = onOpenBasket,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.height(38.dp),
                ) {
                    Text("Open basket", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (!streaming && message.content.isNotBlank()) {
                Row(
                    modifier = Modifier.padding(top = 2.dp, start = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MessageAction(
                        icon = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        description = "Copy response",
                        onClick = {
                            clipboard.setText(AnnotatedString(message.content))
                            copied = true
                        },
                    )
                    MessageAction(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        description = "Read aloud",
                        onClick = { onSpeak(message) },
                    )
                    MessageAction(
                        icon = Icons.Rounded.Refresh,
                        description = "Regenerate",
                        onClick = onRetry,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeechPlaybackRow(
    playback: TtsPlaybackState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            tint = BrandYellow,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "Speaking",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        when (playback) {
            TtsPlaybackState.Paused -> MessageAction(
                icon = Icons.Rounded.PlayArrow,
                description = "Resume speech",
                onClick = onResume,
            )
            TtsPlaybackState.Playing, TtsPlaybackState.Buffering -> MessageAction(
                icon = Icons.Rounded.Pause,
                description = "Pause speech",
                onClick = onPause,
            )
            else -> Unit
        }
        MessageAction(
            icon = Icons.Rounded.Stop,
            description = "Stop speech",
            onClick = onStop,
        )
    }
}

@Composable
private fun MessageAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun ErrorMessage(message: ChatMessage, onRetry: () -> Unit, modifier: Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(
                onClick = onRetry,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
