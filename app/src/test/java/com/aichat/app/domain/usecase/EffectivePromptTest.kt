package com.aichat.app.domain.usecase

import com.aichat.app.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectivePromptTest {

    @Test
    fun `default prompt carries the no em dash rule`() {
        assertTrue(
            AppSettings().defaultSystemPrompt.contains(
                "Never use this symbol in chat replies",
            ),
        )
    }

    @Test
    fun `effective prompt includes both policies once`() {
        val prompt = effectiveSystemPrompt("You are helpful.")

        assertEquals(1, Regex("Shopping policy for this app").findAll(prompt).count())
        assertEquals(1, Regex("Never use this symbol in chat replies").findAll(prompt).count())
    }

    @Test
    fun `already merged prompt is left unchanged`() {
        val merged = buildString {
            append("You are helpful.\n\n")
            append(SHOP_SYSTEM_POLICY)
            append("\n\n")
            append(STYLE_SYSTEM_POLICY)
        }

        assertEquals(merged, effectiveSystemPrompt(merged))
    }

    @Test
    fun `shop-only prompt gains the style rule without duplicating shop policy`() {
        val shopOnly = "You are helpful.\n\n$SHOP_SYSTEM_POLICY"
        val prompt = effectiveSystemPrompt(shopOnly)

        assertEquals(1, Regex("Shopping policy for this app").findAll(prompt).count())
        assertEquals(1, Regex("Never use this symbol in chat replies").findAll(prompt).count())
    }

    @Test
    fun `voice mode tells the model the user is speaking`() {
        val prompt = effectiveSystemPrompt("You are helpful.", voiceMode = true)

        assertTrue(prompt.contains("Voice conversation mode is active"))
        assertTrue(prompt.contains("I can hear you perfectly"))
        assertEquals(1, Regex("Voice conversation mode is active").findAll(prompt).count())
    }

    @Test
    fun `text chat does not carry the voice rule`() {
        val prompt = effectiveSystemPrompt("You are helpful.")

        assertFalse(prompt.contains("Voice conversation mode is active"))
    }
}
