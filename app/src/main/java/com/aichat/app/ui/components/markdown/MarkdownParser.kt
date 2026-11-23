package com.aichat.app.ui.components.markdown

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletList(val items: List<String>) : MarkdownBlock
    data class NumberedList(val items: List<String>) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
    data object Rule : MarkdownBlock
}

/**
 * A deliberately small, dependency-free Markdown block parser tuned for LLM
 * output. It supports headings, paragraphs, lists, quotes, rules and fenced
 * code; inline styles are applied separately by [InlineMarkdown].
 */
object MarkdownParser {
    private val heading = Regex("^(#{1,6})\\s+(.*)$")
    private val bullet = Regex("^\\s*[-*+]\\s+(.*)$")
    private val numbered = Regex("^\\s*\\d+[.)]\\s+(.*)$")
    private val rule = Regex("^\\s*((\\*\\s*){3,}|(-\\s*){3,}|(_\\s*){3,})$")

    fun parse(source: String): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val lines = source.replace("\r\n", "\n").split('\n')
        val paragraph = StringBuilder()
        var index = 0

        fun flushParagraph() {
            if (paragraph.isNotBlank()) {
                blocks += MarkdownBlock.Paragraph(paragraph.toString().trim())
                paragraph.clear()
            }
        }

        while (index < lines.size) {
            val raw = lines[index]
            val line = raw.trimEnd()
            val trimmed = line.trim()

            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                flushParagraph()
                val fence = trimmed.take(3)
                val language = trimmed.removePrefix(fence).trim().lowercase()
                val code = StringBuilder()
                index++
                while (index < lines.size && !lines[index].trim().startsWith(fence)) {
                    code.appendLine(lines[index])
                    index++
                }
                if (index < lines.size) index++
                blocks += MarkdownBlock.Code(language, code.toString().trimEnd('\n'))
                continue
            }

            if (trimmed.isEmpty()) {
                flushParagraph()
                index++
                continue
            }

            val headingMatch = heading.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                blocks += MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim(),
                )
                index++
                continue
            }

            if (rule.matches(trimmed)) {
                flushParagraph()
                blocks += MarkdownBlock.Rule
                index++
                continue
            }

            if (trimmed.startsWith(">")) {
                flushParagraph()
                val quote = mutableListOf<String>()
                while (index < lines.size && lines[index].trimStart().startsWith(">")) {
                    quote += lines[index].trimStart().removePrefix(">").trimStart()
                    index++
                }
                blocks += MarkdownBlock.Quote(quote.joinToString("\n").trim())
                continue
            }

            if (bullet.matches(line)) {
                flushParagraph()
                val items = mutableListOf<String>()
                while (index < lines.size) {
                    val match = bullet.matchEntire(lines[index].trimEnd()) ?: break
                    items += match.groupValues[1].trim()
                    index++
                }
                blocks += MarkdownBlock.BulletList(items)
                continue
            }

            if (numbered.matches(line)) {
                flushParagraph()
                val items = mutableListOf<String>()
                while (index < lines.size) {
                    val match = numbered.matchEntire(lines[index].trimEnd()) ?: break
                    items += match.groupValues[1].trim()
                    index++
                }
                blocks += MarkdownBlock.NumberedList(items)
                continue
            }

            // Plain text: merge consecutive lines into a paragraph.
            if (paragraph.isNotEmpty()) paragraph.append(' ')
            paragraph.append(trimmed)
            index++
        }
        flushParagraph()
        return blocks
    }
}
