package com.aichat.app.ui.components.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    @Test
    fun `parses headings, lists, quotes and code fences`() {
        val source = """
            # Title

            Intro paragraph
            spanning two lines.

            - alpha
            - beta

            1. first
            2. second

            > quoted text

            ```kotlin
            val answer = 42
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parse(source)

        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals("Title", (blocks[0] as MarkdownBlock.Heading).text)

        assertEquals(
            "Intro paragraph spanning two lines.",
            (blocks[1] as MarkdownBlock.Paragraph).text,
        )
        assertEquals(listOf("alpha", "beta"), (blocks[2] as MarkdownBlock.BulletList).items)
        assertEquals(listOf("first", "second"), (blocks[3] as MarkdownBlock.NumberedList).items)
        assertEquals("quoted text", (blocks[4] as MarkdownBlock.Quote).text)

        val code = blocks[5] as MarkdownBlock.Code
        assertEquals("kotlin", code.language)
        assertEquals("val answer = 42", code.code)
    }

    @Test
    fun `unclosed code fence still produces a code block`() {
        val blocks = MarkdownParser.parse("```python\nprint('hi')")
        assertEquals(1, blocks.size)
        val code = blocks.single() as MarkdownBlock.Code
        assertEquals("python", code.language)
        assertEquals("print('hi')", code.code)
    }

    @Test
    fun `blank input produces no blocks`() {
        assertTrue(MarkdownParser.parse("   \n\n").isEmpty())
    }
}
