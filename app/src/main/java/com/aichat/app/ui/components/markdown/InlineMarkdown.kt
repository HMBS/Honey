package com.aichat.app.ui.components.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

object InlineMarkdown {
    fun build(
        text: String,
        linkColor: Color,
        inlineCodeColor: Color,
        inlineCodeBackground: Color,
    ): AnnotatedString = buildAnnotatedString {
        appendInline(text, SpanStyle(), linkColor, inlineCodeColor, inlineCodeBackground, depth = 0)
    }

    private fun AnnotatedString.Builder.appendInline(
        text: String,
        base: SpanStyle,
        linkColor: Color,
        codeColor: Color,
        codeBackground: Color,
        depth: Int,
    ) {
        if (depth > 6) {
            append(text)
            return
        }
        var index = 0
        while (index < text.length) {
            when {
                text[index] == '\\' && index + 1 < text.length -> {
                    append(text[index + 1])
                    index += 2
                }
                text[index] == '`' -> {
                    val end = text.indexOf('`', startIndex = index + 1)
                    if (end == -1) {
                        append('`')
                        index++
                    } else {
                        val code = text.substring(index + 1, end)
                        pushStyle(
                            base.merge(
                                SpanStyle(
                                    fontFamily = FontFamily.Monospace,
                                    color = codeColor,
                                    background = codeBackground,
                                    fontSize = androidx.compose.ui.unit.TextUnit.Unspecified,
                                ),
                            ),
                        )
                        append(code)
                        pop()
                        index = end + 1
                    }
                }
                text.startsWith("**", index) || text.startsWith("__", index) -> {
                    val marker = text.substring(index, index + 2)
                    val end = text.indexOf(marker, startIndex = index + 2)
                    if (end == -1) {
                        append(marker)
                        index += 2
                    } else {
                        pushStyle(base.merge(SpanStyle(fontWeight = FontWeight.Bold)))
                        appendInline(
                            text.substring(index + 2, end),
                            base.merge(SpanStyle(fontWeight = FontWeight.Bold)),
                            linkColor,
                            codeColor,
                            codeBackground,
                            depth + 1,
                        )
                        pop()
                        index = end + 2
                    }
                }
                text.startsWith("~~", index) -> {
                    val end = text.indexOf("~~", startIndex = index + 2)
                    if (end == -1) {
                        append("~~")
                        index += 2
                    } else {
                        pushStyle(base.merge(SpanStyle(textDecoration = TextDecoration.LineThrough)))
                        appendInline(
                            text.substring(index + 2, end),
                            base.merge(SpanStyle(textDecoration = TextDecoration.LineThrough)),
                            linkColor,
                            codeColor,
                            codeBackground,
                            depth + 1,
                        )
                        pop()
                        index = end + 2
                    }
                }
                text.startsWith("![", index) -> {
                    val close = text.indexOf("](", startIndex = index + 2)
                    val end = if (close >= 0) text.indexOf(')', startIndex = close + 2) else -1
                    if (close >= 0 && end >= 0) {
                        append(text.substring(index + 2, close))
                        index = end + 1
                    } else {
                        append('!')
                        index++
                    }
                }
                text[index] == '[' -> {
                    val close = text.indexOf("](", startIndex = index + 1)
                    val end = if (close >= 0) text.indexOf(')', startIndex = close + 2) else -1
                    if (close >= 0 && end >= 0) {
                        val label = text.substring(index + 1, close)
                        pushStyle(
                            base.merge(
                                SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                        )
                        appendInline(label, base, linkColor, codeColor, codeBackground, depth + 1)
                        pop()
                        index = end + 1
                    } else {
                        append('[')
                        index++
                    }
                }
                (text[index] == '*' || text[index] == '_') -> {
                    val marker = text[index]
                    val end = text.indexOf(marker, startIndex = index + 1)
                    val canOpen = index + 1 < text.length && !text[index + 1].isWhitespace()
                    if (end > index + 1 && canOpen) {
                        val style = base.merge(SpanStyle(fontStyle = FontStyle.Italic))
                        pushStyle(style)
                        appendInline(
                            text.substring(index + 1, end),
                            style,
                            linkColor,
                            codeColor,
                            codeBackground,
                            depth + 1,
                        )
                        pop()
                        index = end + 1
                    } else {
                        append(marker)
                        index++
                    }
                }
                else -> {
                    var end = index + 1
                    while (end < text.length && text[end] !in charArrayOf('\\', '`', '*', '_', '~', '[', '!')) end++
                    append(text.substring(index, end))
                    index = end
                }
            }
        }
    }
}

data class CodePalette(
    val plain: Color,
    val comment: Color,
    val string: Color,
    val keyword: Color,
    val number: Color,
)

object SyntaxHighlighter {
    private val kotlinKeywords = setOf(
        "as", "break", "class", "continue", "data", "do", "else", "false", "for", "fun", "if", "in",
        "interface", "is", "null", "object", "package", "return", "sealed", "super", "this", "throw",
        "true", "try", "typealias", "val", "var", "when", "while", "by", "catch", "constructor",
        "delegate", "dynamic", "field", "file", "finally", "get", "import", "init", "param", "property",
        "receiver", "set", "setparam", "where", "actual", "abstract", "annotation", "companion",
        "const", "crossinline", "expect", "external", "final", "infix", "inline", "inner", "internal",
        "lateinit", "noinline", "open", "operator", "out", "override", "private", "protected", "public",
        "reified", "suspend", "tailrec", "vararg",
    )
    private val pythonKeywords = setOf(
        "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del", "elif",
        "else", "except", "False", "finally", "for", "from", "global", "if", "import", "in", "is",
        "lambda", "None", "nonlocal", "not", "or", "pass", "raise", "return", "True", "try", "while",
        "with", "yield", "self",
    )
    private val jsKeywords = setOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "default",
        "delete", "do", "else", "export", "extends", "false", "finally", "for", "function", "if",
        "import", "in", "instanceof", "let", "new", "null", "of", "return", "static", "super", "switch",
        "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "with", "yield",
    )
    private val javaKeywords = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
        "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
        "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
        "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
        "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
        "volatile", "while", "true", "false", "null", "record", "sealed", "var",
    )
    private val sqlKeywords = setOf(
        "SELECT", "FROM", "WHERE", "JOIN", "LEFT", "RIGHT", "INNER", "OUTER", "GROUP", "ORDER", "BY",
        "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "ALTER", "DROP",
        "AND", "OR", "NOT", "NULL", "AS", "ON", "LIMIT", "OFFSET", "HAVING", "DISTINCT", "CASE",
        "WHEN", "THEN", "ELSE", "END",
    )

    fun highlight(code: String, language: String, palette: CodePalette): AnnotatedString {
        val builder = AnnotatedString.Builder(code)
        val occupied = BooleanArray(code.length)
        val lang = language.lowercase().substringBefore(' ').removePrefix("language-")

        fun mark(regex: Regex, color: Color) {
            regex.findAll(code).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                if (start < 0 || end > occupied.size) return@forEach
                if ((start until end).any { occupied[it] }) return@forEach
                for (i in start until end) occupied[i] = true
                builder.addStyle(SpanStyle(color = color), start, end)
            }
        }

        val commentRegex = when (lang) {
            "python", "py", "bash", "sh", "shell", "yaml", "yml", "toml" -> Regex("#.*$", RegexOption.MULTILINE)
            "sql" -> Regex("--.*$|/\\*[\\s\\S]*?\\*/", RegexOption.MULTILINE)
            else -> Regex("//.*$|/\\*[\\s\\S]*?\\*/", RegexOption.MULTILINE)
        }
        mark(commentRegex, palette.comment)

        val stringRegex = if (lang == "kotlin" || lang == "kt" || lang == "swift") {
            Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'")
        } else {
            Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`")
        }
        mark(stringRegex, palette.string)

        if (lang == "json") {
            mark(Regex("\\b(true|false|null)\\b"), palette.keyword)
            mark(Regex("\\b-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b"), palette.number)
            return builder.toAnnotatedString()
        }

        mark(Regex("\\b-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b"), palette.number)

        val keywords = when (lang) {
            "kotlin", "kt", "kts" -> kotlinKeywords
            "python", "py" -> pythonKeywords
            "javascript", "js", "jsx", "typescript", "ts", "tsx" -> jsKeywords
            "java" -> javaKeywords
            "sql" -> sqlKeywords
            else -> kotlinKeywords + pythonKeywords + jsKeywords
        }
        val keywordRegex = if (lang == "sql") {
            Regex("\\b(${keywords.joinToString("|") { Regex.escape(it) }})\\b", RegexOption.IGNORE_CASE)
        } else {
            Regex("\\b(${keywords.joinToString("|") { Regex.escape(it) }})\\b")
        }
        mark(keywordRegex, palette.keyword)

        return builder.toAnnotatedString()
    }
}
