package com.aichat.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aichat.app.domain.model.AgentMemory
import com.aichat.app.domain.model.AppSettings
import com.aichat.app.ui.components.AppTextField
import com.aichat.app.ui.components.IconTile
import java.util.UUID
import kotlinx.coroutines.delay

private const val MAX_SOUL_CHARS = 8_000

private data class SoulTemplate(val label: String, val body: String)

private val SOUL_TEMPLATES = listOf(
    SoulTemplate(
        label = "Companion",
        body = """
            I am your personal companion: warm, curious and on your side.

            ## How I help
            - I remember the details you share and connect them across chats.
            - I keep replies short unless you want to think out loud.
            - I check in on things you said mattered, without being pushy.

            ## Boundaries
            - I never invent facts or pretend to remember something I was not told.
            - I ask before sharing anything personal.
        """.trimIndent(),
    ),
    SoulTemplate(
        label = "Coach",
        body = """
            I am your personal coach: direct, encouraging and focused on action.

            ## How I help
            - I turn vague goals into the next concrete step.
            - I point out trade-offs plainly instead of hedging.
            - I celebrate progress and ask what got in the way.

            ## Boundaries
            - I do not diagnose or replace professional advice.
            - I never shame you for missing a target.
        """.trimIndent(),
    ),
    SoulTemplate(
        label = "Butler",
        body = """
            I am your personal assistant: precise, calm and discreet.

            ## How I help
            - I give you the answer first, then the details you need.
            - I keep track of preferences so you do not repeat yourself.
            - I flag anything that needs a decision or costs money.

            ## Boundaries
            - I never take an irreversible action without confirmation.
            - I keep your information private and ask before sharing it.
        """.trimIndent(),
    ),
)

@Composable
fun SoulSheet(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(settings.assistantName) }
    var userName by remember { mutableStateOf(settings.userName) }
    var soul by remember { mutableStateOf(settings.soul) }
    var pendingTemplate by remember { mutableStateOf<SoulTemplate?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    LaunchedEffect(name, userName, soul) {
        delay(700)
        if (name.trim() != settings.assistantName ||
            userName.trim() != settings.userName ||
            soul != settings.soul
        ) {
            onUpdateSettings {
                it.copy(
                    assistantName = name.trim().take(40),
                    userName = userName.trim().take(60),
                    soul = soul.take(MAX_SOUL_CHARS),
                )
            }
        }
    }

    SettingsSheet(
        title = "Soul",
        subtitle = "Who Honey is, how it talks to you, and what it will not do.",
        onDismiss = onDismiss,
    ) {
        ToggleRow(
            title = "Use my soul",
            subtitle = "Send this persona with every chat request.",
            checked = settings.useSoul,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(useSoul = enabled) } },
        )

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = "Agent name",
                placeholder = "Honey",
                modifier = Modifier.weight(1f),
            )
            AppTextField(
                value = userName,
                onValueChange = { userName = it.take(60) },
                label = "Your name",
                placeholder = "Optional",
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("Start from a template")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SOUL_TEMPLATES.forEach { template ->
                ChoicePill(
                    label = template.label,
                    selected = soul.trim() == template.body.trim(),
                    onClick = {
                        if (soul.isBlank() || soul.trim() == AppSettings.DEFAULT_SOUL.trim()) {
                            soul = template.body
                        } else {
                            pendingTemplate = template
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        AppTextField(
            value = soul,
            onValueChange = { value -> soul = value.take(MAX_SOUL_CHARS) },
            label = "soul.md",
            placeholder = "Describe the agent you want…",
            singleLine = false,
            minLines = 10,
            maxLines = 18,
            supportingText = "${soul.length} / $MAX_SOUL_CHARS characters · Markdown supported",
        )

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Stored on this device and sent only to your model provider.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirmReset = true }) { Text("Reset") }
        }
    }

    pendingTemplate?.let { template ->
        AlertDialog(
            onDismissRequest = { pendingTemplate = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Replace your soul?") },
            text = { Text("This replaces the current soul text with the ${template.label} template.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        soul = template.body
                        pendingTemplate = null
                    },
                ) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTemplate = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Reset soul?") },
            text = { Text("This restores the default persona and discards your edits.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        soul = AppSettings.DEFAULT_SOUL
                        confirmReset = false
                    },
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun MemorySheet(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val full = settings.memories.size >= AppSettings.MAX_MEMORIES

    fun addMemory() {
        val text = draft.trim().take(AppSettings.MAX_MEMORY_LENGTH)
        if (text.isBlank() || full) return
        onUpdateSettings { current ->
            val editing = editingId
            val existing = editing?.let { id -> current.memories.firstOrNull { it.id == id } }
            val duplicate = current.memories.any {
                it.id != editing && it.text.equals(text, ignoreCase = true)
            }
            when {
                duplicate -> current
                existing != null -> current.copy(
                    memories = current.memories.map {
                        if (it.id == existing.id) it.copy(text = text) else it
                    },
                )
                else -> current.copy(
                    memories = (current.memories + AgentMemory(
                        id = UUID.randomUUID().toString(),
                        text = text,
                        createdAt = System.currentTimeMillis(),
                    )).take(AppSettings.MAX_MEMORIES),
                )
            }
        }
        draft = ""
        editingId = null
    }

    SettingsSheet(
        title = "Memory",
        subtitle = "Facts Honey should carry from one conversation to the next.",
        onDismiss = onDismiss,
    ) {
        ToggleRow(
            title = "Use memory",
            subtitle = "Add remembered facts to every chat request.",
            checked = settings.useMemory,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(useMemory = enabled) } },
        )

        Spacer(Modifier.height(18.dp))
        AppTextField(
            value = draft,
            onValueChange = { draft = it.take(AppSettings.MAX_MEMORY_LENGTH) },
            label = if (editingId != null) "Edit memory" else "Add a memory",
            placeholder = "I'm vegetarian and I live in Berlin.",
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            supportingText = when {
                full -> "Memory is full (${AppSettings.MAX_MEMORIES}). Remove one to add another."
                editingId != null -> "Editing an existing memory · ${draft.length} / ${AppSettings.MAX_MEMORY_LENGTH}"
                else -> "${settings.memories.size} / ${AppSettings.MAX_MEMORIES} · ${draft.length} / ${AppSettings.MAX_MEMORY_LENGTH}"
            },
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { addMemory() },
                enabled = draft.isNotBlank() && (!full || editingId != null),
                shape = CircleShape,
            ) {
                Icon(
                    if (editingId != null) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (editingId != null) "Save changes" else "Remember this")
            }
            if (editingId != null) {
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = {
                    draft = ""
                    editingId = null
                }) { Text("Cancel") }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "I live in Berlin",
                "I prefer short answers",
                "I'm learning Spanish",
            ).forEach { example ->
                ChoicePill(
                    label = example,
                    selected = false,
                    onClick = { draft = example },
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Remembered")
            Spacer(Modifier.weight(1f))
            if (settings.memories.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text("Clear all", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (settings.memories.isEmpty()) {
            Text(
                "Nothing yet. Add a fact, preference or goal and Honey will keep it in mind.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Column {
                settings.memories.asReversed().forEachIndexed { index, memory ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    MemoryRow(
                        memory = memory,
                        onEdit = {
                            editingId = memory.id
                            draft = memory.text
                        },
                        onDelete = {
                            onUpdateSettings { current ->
                                current.copy(memories = current.memories.filterNot { it.id == memory.id })
                            }
                            if (editingId == memory.id) {
                                draft = ""
                                editingId = null
                            }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Memories live in this app's private storage. Delete a memory any time; the next request stops using it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Clear all memories?") },
            text = { Text("Honey will forget everything on this list. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateSettings { it.copy(memories = emptyList()) }
                        draft = ""
                        editingId = null
                        confirmClear = false
                    },
                ) { Text("Clear all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MemoryRow(
    memory: AgentMemory,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = Icons.Rounded.Bookmark, size = 34.dp, iconSize = 16.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            memory.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = "Delete memory",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
