package com.aichat.app.domain.usecase

import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.TokenEstimator
import com.aichat.app.domain.model.MessageRole

/**
 * Keeps the most recent turns that fit into the model context window.
 * A reserve is kept for the completion and protocol overhead.
 */
class ContextPruner(
    private val reserveTokens: Int = 512,
    private val maxMessages: Int = 200,
) {
    fun prune(
        messages: List<ChatMessage>,
        systemPrompt: String,
        contextWindow: Int,
        maxOutputTokens: Int,
    ): List<ChatMessage> {
        if (messages.isEmpty()) return emptyList()
        val budget = (contextWindow - maxOutputTokens.coerceAtLeast(0) - reserveTokens).coerceAtLeast(512)
        var used = TokenEstimator.estimate(systemPrompt)
        val kept = ArrayDeque<ChatMessage>()

        for (message in messages.asReversed()) {
            if (kept.size >= maxMessages) break
            val cost = TokenEstimator.estimate(message)
            if (used + cost > budget && kept.isNotEmpty()) break
            if (cost > budget - used) {
                // The newest turn alone exceeds the budget: truncate it rather than send nothing.
                val allowedChars = ((budget - used - 4).coerceAtLeast(64) * 3.6).toInt()
                kept.addFirst(message.copy(content = message.content.takeLast(allowedChars)))
                used = budget
                break
            }
            kept.addFirst(message)
            used += cost
        }

        // Never send a dangling assistant turn at the very start.
        while (kept.size > 1 && kept.first().role == MessageRole.ASSISTANT) kept.removeFirst()
        return kept.toList()
    }
}
