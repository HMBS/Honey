package com.aichat.app.ui.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aichat.app.domain.model.ChatThread
import com.aichat.app.domain.model.ThreadSummary
import com.aichat.app.ui.components.InitialsAvatar
import com.aichat.app.ui.components.SquircleIconButton
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private enum class ThreadFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    WEEK("Week"),
    OLDER("Older"),
}

@Composable
fun ChatsListScreen(
    summaries: List<ThreadSummary>,
    seenThreadIds: Set<String>,
    onOpenThread: (ChatThread) -> Unit,
    onNewChat: () -> Unit,
    onDeleteThread: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ThreadFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<ChatThread?>(null) }

    val visible = remember(summaries, query, filter) {
        summaries
            .filter { summary ->
                query.isBlank() ||
                    summary.thread.title.contains(query, ignoreCase = true) ||
                    summary.preview?.contains(query, ignoreCase = true) == true
            }
            .filter { summary -> filter.matches(summary.thread) }
    }

    Column(modifier = modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Chats",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            SquircleIconButton(
                icon = Icons.Rounded.Edit,
                contentDescription = "New chat",
                onClick = onNewChat,
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            placeholder = { Text("Search conversations", style = MaterialTheme.typography.bodyLarge) },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
            ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThreadFilter.entries.forEach { entry ->
                FilterChipPill(
                    label = entry.label,
                    selected = entry == filter,
                    onClick = { filter = entry },
                )
            }
        }

        if (visible.isEmpty()) {
            ChatsEmptyState(
                filtered = summaries.isNotEmpty(),
                onNewChat = onNewChat,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 24.dp),
            ) {
                items(visible, key = { it.thread.id }) { summary ->
                    ChatRow(
                        summary = summary,
                        unread = summary.thread.id !in seenThreadIds &&
                            summary.messageCount > 0,
                        onOpen = { onOpenThread(summary.thread) },
                        onLongPress = { pendingDelete = summary.thread },
                    )
                }
            }
        }
    }

    pendingDelete?.let { thread ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Delete conversation?") },
            text = { Text("\"${thread.title}\" and all of its messages will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDeleteThread(thread.id)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    summary: ThreadSummary,
    unread: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InitialsAvatar(text = initials(summary.thread.title), seed = summary.thread.id)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                summary.thread.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                summary.preview?.let(::previewText) ?: "No messages yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                relativeTime(summary.thread.updatedAt),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (unread) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        summary.messageCount.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else {
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun ChatsEmptyState(filtered: Boolean, onNewChat: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (filtered) "No matches" else "No conversations yet",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (filtered) "Try a different search or filter."
            else "Start a chat and it will show up here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        TextButton(onClick = onNewChat) { Text("Start a new chat") }
    }
}

private fun ThreadFilter.matches(thread: ChatThread): Boolean {
    if (this == ThreadFilter.ALL) return true
    val now = System.currentTimeMillis()
    val age = now - thread.updatedAt
    return when (this) {
        ThreadFilter.ALL -> true
        ThreadFilter.TODAY -> age < DAY
        ThreadFilter.WEEK -> age >= DAY && age < 7 * DAY
        ThreadFilter.OLDER -> age >= 7 * DAY
    }
}

/** Strip the most common Markdown markers so the list preview reads as prose. */
private fun previewText(raw: String): String =
    raw.lineSequence()
        .map { line ->
            line.trim()
                .removePrefix("```")
                .trimStart('#', '>', '-', '*', '+')
                .replace("`", "")
                .replace("**", "")
                .replace("__", "")
                .trim()
        }
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .take(160)

private fun initials(title: String): String {
    val words = title.trim().split(' ').filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "AI"
        words.size == 1 -> words[0].take(1).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

private fun relativeTime(epochMillis: Long): String {
    val delta = System.currentTimeMillis() - epochMillis
    return when {
        delta < 60_000L -> "now"
        delta < 3_600_000L -> "${delta / 60_000L}m"
        delta < 86_400_000L -> "${delta / 3_600_000L}h"
        delta < 7 * DAY -> when (weekdayOf(epochMillis)) {
            Calendar.MONDAY -> "Mon"
            Calendar.TUESDAY -> "Tue"
            Calendar.WEDNESDAY -> "Wed"
            Calendar.THURSDAY -> "Thu"
            Calendar.FRIDAY -> "Fri"
            Calendar.SATURDAY -> "Sat"
            else -> "Sun"
        }
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epochMillis))
    }
}

private fun weekdayOf(epochMillis: Long): Int =
    Calendar.getInstance().apply { timeInMillis = epochMillis }.get(Calendar.DAY_OF_WEEK)

private const val DAY = 86_400_000L
