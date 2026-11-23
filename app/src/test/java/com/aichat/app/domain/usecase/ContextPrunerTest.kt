package com.aichat.app.domain.usecase

import com.aichat.app.domain.model.ChatMessage
import com.aichat.app.domain.model.MessageRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextPrunerTest {
    private val pruner = ContextPruner(reserveTokens = 128)

    private fun message(
        index: Int,
        role: MessageRole,
        chars: Int = 80,
    ) = ChatMessage(
        id = index.toString(),
        threadId = "thread",
        role = role,
        content = "m$index " + "x".repeat(chars),
        createdAt = index.toLong(),
    )

    @Test
    fun `keeps newest messages that fit the budget`() {
        val messages = (1..10).map {
            message(it, if (it % 2 == 0) MessageRole.ASSISTANT else MessageRole.USER, chars = 240)
        }

        val result = pruner.prune(
            messages = messages,
            systemPrompt = "You are helpful.",
            contextWindow = 700,
            maxOutputTokens = 200,
        )

        assertTrue(result.isNotEmpty())
        assertEquals(messages.last().id, result.last().id)
        assertTrue(result.size < messages.size)
        assertEquals(MessageRole.USER, result.first().role)
    }

    @Test
    fun `truncates a single oversized turn rather than returning nothing`() {
        val huge = message(1, MessageRole.USER, chars = 20_000)
        val result = pruner.prune(
            messages = listOf(huge),
            systemPrompt = "System",
            contextWindow = 2_000,
            maxOutputTokens = 300,
        )

        assertEquals(1, result.size)
        assertTrue(result.single().content.length < huge.content.length)
        assertTrue(result.single().content.startsWith("x"))
    }

    @Test
    fun `never starts the conversation with an assistant turn`() {
        val messages = listOf(
            message(1, MessageRole.ASSISTANT),
            message(2, MessageRole.USER),
            message(3, MessageRole.ASSISTANT),
            message(4, MessageRole.USER),
        )
        val result = pruner.prune(
            messages = messages,
            systemPrompt = "",
            contextWindow = 4_000,
            maxOutputTokens = 100,
        )

        assertFalse(result.first().role == MessageRole.ASSISTANT)
        assertEquals("4", result.last().id)
    }
}
