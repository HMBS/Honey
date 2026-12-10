package com.aichat.app.domain.usecase

import com.aichat.app.domain.model.AgentMemory
import com.aichat.app.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalContextTest {

    @Test
    fun `soul carries the agent name and addressing preference`() {
        val context = personalContextFor(
            AppSettings(
                assistantName = "Ada",
                userName = "Leo",
                soul = "Be concise.",
            ),
        )

        assertTrue(context.startsWith(PERSONAL_CONTEXT_MARKER))
        assertTrue(context.contains("You are Ada"))
        assertTrue(context.contains("The user's name is Leo"))
        assertTrue(context.contains("Be concise."))
    }

    @Test
    fun `memories are rendered as a bullet list`() {
        val context = personalContextFor(
            AppSettings(
                useSoul = false,
                memories = listOf(
                    AgentMemory(id = "1", text = "I live in Berlin"),
                    AgentMemory(id = "2", text = "  I prefer short answers  "),
                ),
            ),
        )

        assertTrue(context.contains("- I live in Berlin"))
        assertTrue(context.contains("- I prefer short answers"))
        assertEquals(1, Regex("Facts the user asked you to remember").findAll(context).count())
    }

    @Test
    fun `disabling both toggles removes the block`() {
        val context = personalContextFor(
            AppSettings(
                useSoul = false,
                useMemory = false,
                memories = listOf(AgentMemory(id = "1", text = "I live in Berlin")),
            ),
        )

        assertTrue(context.isEmpty())
    }

    @Test
    fun `memory off keeps the soul but drops remembered facts`() {
        val context = personalContextFor(
            AppSettings(
                useMemory = false,
                soul = "Be warm.",
                memories = listOf(AgentMemory(id = "1", text = "I live in Berlin")),
            ),
        )

        assertTrue(context.contains("Be warm."))
        assertFalse(context.contains("I live in Berlin"))
    }

    @Test
    fun `effective prompt appends personal context before shop policy`() {
        val personal = personalContextFor(AppSettings(soul = "Be playful."))
        val prompt = effectiveSystemPrompt("You are helpful.", personalContext = personal)

        assertTrue(prompt.startsWith("You are helpful."))
        assertTrue(prompt.contains(PERSONAL_CONTEXT_MARKER))
        assertTrue(prompt.indexOf(PERSONAL_CONTEXT_MARKER) < prompt.indexOf("Shopping policy for this app"))
        assertEquals(1, Regex(PERSONAL_CONTEXT_MARKER).findAll(prompt).count())
    }

    @Test
    fun `already present personal context is not duplicated`() {
        val personal = personalContextFor(AppSettings(soul = "Be playful."))
        val merged = effectiveSystemPrompt(personal)
        val again = effectiveSystemPrompt(merged, personalContext = personal)

        assertEquals(1, Regex(PERSONAL_CONTEXT_MARKER).findAll(again).count())
    }
}
