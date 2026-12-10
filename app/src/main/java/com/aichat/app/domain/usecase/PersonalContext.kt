package com.aichat.app.domain.usecase

import com.aichat.app.domain.model.AppSettings

/**
 * Marker used to keep the personal block from being added twice when a
 * per-thread prompt already carries it. It is deliberately human-readable:
 * every character here is sent to the model with the request.
 */
internal const val PERSONAL_CONTEXT_MARKER = "Personal context for this conversation:"

private const val MAX_SOUL_CHARS = 8_000
private const val MAX_MEMORY_CHARS = 6_000

/**
 * Builds the block that turns a generic chat model into the user's agent:
 * Honey's name, how it should address the user, the soul document, and the
 * facts the user chose to remember. Everything is local and only leaves the
 * device with the model request itself.
 */
internal fun personalContextFor(
    settings: AppSettings,
    assistantNameFallback: String = "Honey",
): String {
    if (!settings.useSoul && !settings.useMemory) return ""

    val name = settings.assistantName.trim().ifBlank { assistantNameFallback }
    val userName = settings.userName.trim()
    val soul = if (settings.useSoul) settings.soul.trim().take(MAX_SOUL_CHARS) else ""
    val memories = if (settings.useMemory) {
        settings.memories
            .asSequence()
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
            .map { "- $it" }
            .take(AppSettings.MAX_MEMORIES)
            .joinToString("\n")
            .take(MAX_MEMORY_CHARS)
    } else {
        ""
    }

    if (!settings.useSoul && memories.isEmpty()) return ""

    return buildString {
        append(PERSONAL_CONTEXT_MARKER)
        append('\n')
        if (settings.useSoul) {
            append("You are ")
            append(name)
            append(", the user's personal agent.")
            if (userName.isNotEmpty()) {
                append(" The user's name is ")
                append(userName)
                append("; address them by name when it feels natural.")
            }
            if (soul.isNotEmpty()) {
                append('\n')
                append(soul)
            }
        }
        if (memories.isNotEmpty()) {
            if (settings.useSoul) append("\n\n")
            append("Facts the user asked you to remember. Use them when relevant; ")
            append("do not recite the list unprompted:\n")
            append(memories)
        }
    }.trim()
}
