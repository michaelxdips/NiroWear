package com.nirowear.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Zero-dependency O(N) syntax highlighter tuned for dark slate (`#10141A`) code blocks on Wear OS.
 *
 * Output [AnnotatedString.text] is always character-for-character identical to the input [code].
 */
internal object CodeSyntaxHighlighter {
    private val COLOR_KEYWORD = Color(0xFF7CC6FE)
    private val COLOR_STRING = Color(0xFF9BE9A8)
    private val COLOR_NUMBER = Color(0xFFFFCC80)
    private val COLOR_COMMENT = Color(0xFF8B99AB)
    private val COLOR_META = Color(0xFFC4B5FD)

    private val STYLE_KEYWORD = SpanStyle(color = COLOR_KEYWORD, fontWeight = FontWeight.Medium)
    private val STYLE_STRING = SpanStyle(color = COLOR_STRING)
    private val STYLE_NUMBER = SpanStyle(color = COLOR_NUMBER)
    private val STYLE_COMMENT = SpanStyle(color = COLOR_COMMENT, fontStyle = FontStyle.Italic)
    private val STYLE_META = SpanStyle(color = COLOR_META)

    private enum class LangFamily {
        KOTLIN,
        JAVA,
        PYTHON,
        JS_TS,
        RUST,
        GO,
        C_CPP,
        SHELL,
        JSON,
        SQL,
        XML_HTML,
        LATEX,
        MARKDOWN,
        PLAIN,
    }

    private fun resolveLanguage(language: String?): LangFamily {
        val raw =
            language
                ?.trim()
                ?.lowercase()
                ?.substringBefore(' ')
                ?.substringBefore(',')
                ?.substringBefore('{')
                .orEmpty()
        return when (raw) {
            "kotlin", "kt", "kts" -> LangFamily.KOTLIN
            "java" -> LangFamily.JAVA
            "python", "py" -> LangFamily.PYTHON
            "javascript", "js", "jsx", "mjs", "cjs", "typescript", "ts", "tsx" -> LangFamily.JS_TS
            "rust", "rs" -> LangFamily.RUST
            "go", "golang" -> LangFamily.GO
            "c", "cpp", "c++", "cc", "cxx", "h", "hpp" -> LangFamily.C_CPP
            "bash", "sh", "zsh", "shell" -> LangFamily.SHELL
            "json", "jsonc" -> LangFamily.JSON
            "sql" -> LangFamily.SQL
            "xml", "html", "htm", "svg" -> LangFamily.XML_HTML
            "latex", "tex" -> LangFamily.LATEX
            "markdown", "md" -> LangFamily.MARKDOWN
            else -> LangFamily.PLAIN
        }
    }

    private const val HIGHLIGHT_CACHE_ENTRIES = 64

    private data class HighlightCacheKey(
        val family: LangFamily,
        val code: String,
    )

    private val highlightCache =
        object : LinkedHashMap<HighlightCacheKey, AnnotatedString>(HIGHLIGHT_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<HighlightCacheKey, AnnotatedString>) =
                size > HIGHLIGHT_CACHE_ENTRIES
        }

    fun highlight(
        code: String,
        language: String?,
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val family = resolveLanguage(language)
        if (family == LangFamily.PLAIN) return AnnotatedString(code)
        val cacheKey = HighlightCacheKey(family, code)
        synchronized(highlightCache) {
            highlightCache[cacheKey]?.let { return it }
        }
        val builder = AnnotatedString.Builder(code.length)
        when (family) {
            LangFamily.JSON -> highlightJson(code, builder)
            LangFamily.XML_HTML -> highlightXmlHtml(code, builder)
            LangFamily.LATEX -> highlightLatex(code, builder)
            LangFamily.MARKDOWN -> highlightMarkdown(code, builder)
            LangFamily.SQL -> highlightSql(code, builder)
            else -> highlightCLikeOrScript(code, family, builder)
        }
        val result = builder.toAnnotatedString()
        synchronized(highlightCache) {
            highlightCache[cacheKey] = result
        }
        return result
    }

    private fun highlightCLikeOrScript(
        code: String,
        family: LangFamily,
        out: AnnotatedString.Builder,
    ) {
        val hasSlashComments = family != LangFamily.PYTHON && family != LangFamily.SHELL
        val hasHashComments = family == LangFamily.PYTHON || family == LangFamily.SHELL
        val hasTripleQuotes = family == LangFamily.KOTLIN || family == LangFamily.PYTHON
        val hasBacktickStrings = family == LangFamily.JS_TS || family == LangFamily.GO || family == LangFamily.SHELL
        val hasCharSingleQuote =
            family == LangFamily.KOTLIN ||
                family == LangFamily.JAVA ||
                family == LangFamily.C_CPP ||
                family == LangFamily.GO ||
                family == LangFamily.RUST
        val keywords = keywordsFor(family)
        val literals = literalsFor(family)

        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]

            if (hasSlashComments && ch == '/' && i + 1 < n) {
                val next = code[i + 1]
                if (next == '/') {
                    val end = findLineEnd(code, i + 2)
                    appendStyled(out, code, i, end, STYLE_COMMENT)
                    i = end
                    continue
                }
                if (next == '*') {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close >= 0) close + 2 else n
                    appendStyled(out, code, i, end, STYLE_COMMENT)
                    i = end
                    continue
                }
            }

            if (hasHashComments && ch == '#') {
                val end = findLineEnd(code, i + 1)
                appendStyled(out, code, i, end, STYLE_COMMENT)
                i = end
                continue
            }

            if (family == LangFamily.C_CPP && ch == '#' && isLineStartWhitespace(code, i)) {
                val end = scanIdentEnd(code, i + 1)
                appendStyled(out, code, i, end, STYLE_META)
                i = end
                continue
            }

            if (ch == '@' &&
                i + 1 < n &&
                isIdentStart(code[i + 1]) &&
                (
                    family == LangFamily.KOTLIN ||
                        family == LangFamily.JAVA ||
                        family == LangFamily.PYTHON ||
                        family == LangFamily.JS_TS
                )
            ) {
                val end = scanIdentEnd(code, i + 1)
                appendStyled(out, code, i, end, STYLE_META)
                i = end
                continue
            }

            if (hasTripleQuotes &&
                i + 2 < n &&
                (
                    (ch == '"' && code[i + 1] == '"' && code[i + 2] == '"') ||
                        (family == LangFamily.PYTHON && ch == '\'' && code[i + 1] == '\'' && code[i + 2] == '\'')
                )
            ) {
                val delim = if (ch == '"') "\"\"\"" else "'''"
                val close = code.indexOf(delim, i + 3)
                val end = if (close >= 0) close + 3 else n
                appendStyled(out, code, i, end, STYLE_STRING)
                i = end
                continue
            }

            if (ch == '"') {
                val end = scanQuotedString(code, i, '"', multiline = family == LangFamily.SHELL)
                appendStyled(out, code, i, end, STYLE_STRING)
                i = end
                continue
            }

            if (ch == '\'') {
                if (family == LangFamily.RUST &&
                    i + 1 < n &&
                    isIdentStart(code[i + 1]) &&
                    (i + 2 >= n || code[i + 2] != '\'')
                ) {
                    val end = scanIdentEnd(code, i + 1)
                    appendStyled(out, code, i, end, STYLE_META)
                    i = end
                    continue
                }
                val end =
                    if (family == LangFamily.SHELL) {
                        val close = code.indexOf('\'', i + 1)
                        if (close >= 0) close + 1 else n
                    } else if (hasCharSingleQuote || family == LangFamily.PYTHON || family == LangFamily.JS_TS) {
                        scanQuotedString(code, i, '\'', multiline = false)
                    } else {
                        i + 1
                    }
                appendStyled(out, code, i, end, STYLE_STRING)
                i = end
                continue
            }

            if (hasBacktickStrings && ch == '`') {
                val end = scanQuotedString(code, i, '`', multiline = true)
                appendStyled(out, code, i, end, STYLE_STRING)
                i = end
                continue
            }

            if (ch in '0'..'9' || (ch == '.' && i + 1 < n && code[i + 1] in '0'..'9')) {
                val prev = if (i > 0) code[i - 1] else ' '
                if (!isIdentPart(prev)) {
                    val end = scanNumberEnd(code, i)
                    appendStyled(out, code, i, end, STYLE_NUMBER)
                    i = end
                    continue
                }
            }

            if (isIdentStart(ch)) {
                val end = scanIdentEnd(code, i + 1)
                val token = code.substring(i, end)
                when {
                    token in keywords -> appendStyled(out, code, i, end, STYLE_KEYWORD)
                    token in literals -> appendStyled(out, code, i, end, STYLE_NUMBER)
                    else -> out.append(code, i, end)
                }
                i = end
                continue
            }

            val start = i
            i++
            while (i < n && !isSpecialCLikeStart(code[i])) i++
            out.append(code, start, i)
        }
    }

    private fun isSpecialCLikeStart(ch: Char): Boolean =
        ch == '/' ||
            ch == '#' ||
            ch == '@' ||
            ch == '"' ||
            ch == '\'' ||
            ch == '`' ||
            ch == '.' ||
            ch in '0'..'9' ||
            isIdentStart(ch)

    private fun highlightSql(
        code: String,
        out: AnnotatedString.Builder,
    ) {
        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]
            if (ch == '-' && i + 1 < n && code[i + 1] == '-') {
                val end = findLineEnd(code, i + 2)
                appendStyled(out, code, i, end, STYLE_COMMENT)
                i = end
                continue
            }
            if (ch == '/' && i + 1 < n && code[i + 1] == '*') {
                val close = code.indexOf("*/", i + 2)
                val end = if (close >= 0) close + 2 else n
                appendStyled(out, code, i, end, STYLE_COMMENT)
                i = end
                continue
            }
            if (ch == '\'' || ch == '"') {
                val end = scanSqlString(code, i, ch)
                appendStyled(out, code, i, end, STYLE_STRING)
                i = end
                continue
            }
            if (ch in '0'..'9') {
                val prev = if (i > 0) code[i - 1] else ' '
                if (!isIdentPart(prev)) {
                    val end = scanNumberEnd(code, i)
                    appendStyled(out, code, i, end, STYLE_NUMBER)
                    i = end
                    continue
                }
            }
            if (isIdentStart(ch)) {
                val end = scanIdentEnd(code, i + 1)
                val upper = code.substring(i, end).uppercase()
                when {
                    upper in SQL_KEYWORDS -> appendStyled(out, code, i, end, STYLE_KEYWORD)
                    upper in SQL_LITERALS -> appendStyled(out, code, i, end, STYLE_NUMBER)
                    else -> out.append(code, i, end)
                }
                i = end
                continue
            }
            out.append(ch)
            i++
        }
    }

    private fun highlightJson(
        code: String,
        out: AnnotatedString.Builder,
    ) {
        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]
            if (ch == '/' && i + 1 < n) {
                if (code[i + 1] == '/') {
                    val end = findLineEnd(code, i + 2)
                    appendStyled(out, code, i, end, STYLE_COMMENT)
                    i = end
                    continue
                }
                if (code[i + 1] == '*') {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close >= 0) close + 2 else n
                    appendStyled(out, code, i, end, STYLE_COMMENT)
                    i = end
                    continue
                }
            }
            if (ch == '"') {
                val end = scanQuotedString(code, i, '"', multiline = false)
                var ws = end
                while (ws < n && (code[ws] == ' ' || code[ws] == '\t')) ws++
                val style = if (ws < n && code[ws] == ':') STYLE_KEYWORD else STYLE_STRING
                appendStyled(out, code, i, end, style)
                i = end
                continue
            }
            if (ch == '-' || ch in '0'..'9') {
                val prev = if (i > 0) code[i - 1] else ' '
                if (!isIdentPart(prev) && (ch != '-' || (i + 1 < n && code[i + 1] in '0'..'9'))) {
                    val end = scanNumberEnd(code, if (ch == '-') i + 1 else i)
                    appendStyled(out, code, i, end, STYLE_NUMBER)
                    i = end
                    continue
                }
            }
            if (isIdentStart(ch)) {
                val end = scanIdentEnd(code, i + 1)
                val token = code.substring(i, end)
                if (token == "true" || token == "false" || token == "null") {
                    appendStyled(out, code, i, end, STYLE_NUMBER)
                } else {
                    out.append(code, i, end)
                }
                i = end
                continue
            }
            out.append(ch)
            i++
        }
    }

    private fun highlightXmlHtml(
        code: String,
        out: AnnotatedString.Builder,
    ) {
        var i = 0
        val n = code.length
        while (i < n) {
            if (code[i] == '<') {
                if (code.startsWith("<!--", i)) {
                    val close = code.indexOf("-->", i + 4)
                    val end = if (close >= 0) close + 3 else n
                    appendStyled(out, code, i, end, STYLE_COMMENT)
                    i = end
                    continue
                }
                val tagClose = code.indexOf('>', i + 1)
                val tagEnd = if (tagClose >= 0) tagClose + 1 else n
                highlightTagInterior(code, i, tagEnd, out)
                i = tagEnd
                continue
            }
            val next = code.indexOf('<', i)
            val end = if (next >= 0) next else n
            out.append(code, i, end)
            i = end
        }
    }

    private fun highlightTagInterior(
        code: String,
        start: Int,
        end: Int,
        out: AnnotatedString.Builder,
    ) {
        var i = start
        out.append('<')
        i++
        if (i < end && (code[i] == '/' || code[i] == '!' || code[i] == '?')) {
            out.append(code[i])
            i++
        }
        val nameStart = i
        while (i < end && !code[i].isWhitespace() && code[i] != '>' && code[i] != '/') i++
        if (i > nameStart) appendStyled(out, code, nameStart, i, STYLE_KEYWORD)
        while (i < end) {
            val ch = code[i]
            if (ch == '"' || ch == '\'') {
                val qEnd = scanQuotedString(code, i, ch, multiline = true).coerceAtMost(end)
                appendStyled(out, code, i, qEnd, STYLE_STRING)
                i = qEnd
                continue
            }
            if (isIdentStart(ch)) {
                val attrStart = i
                while (i < end && (isIdentPart(code[i]) || code[i] == '-' || code[i] == ':')) i++
                appendStyled(out, code, attrStart, i, STYLE_META)
                continue
            }
            out.append(ch)
            i++
        }
    }

    private fun highlightLatex(
        code: String,
        out: AnnotatedString.Builder,
    ) {
        var i = 0
        val n = code.length
        while (i < n) {
            val ch = code[i]
            if (ch == '%' && (i == 0 || code[i - 1] != '\\')) {
                val end = findLineEnd(code, i + 1)
                appendStyled(out, code, i, end, STYLE_COMMENT)
                i = end
                continue
            }
            if (ch == '\\' && i + 1 < n) {
                if (code[i + 1].isLetter()) {
                    var end = i + 2
                    while (end < n && code[end].isLetter()) end++
                    if (end < n && code[end] == '*') end++
                    appendStyled(out, code, i, end, STYLE_KEYWORD)
                    i = end
                } else {
                    appendStyled(out, code, i, i + 2, STYLE_META)
                    i += 2
                }
                continue
            }
            if (ch in '0'..'9') {
                val prev = if (i > 0) code[i - 1] else ' '
                if (!prev.isLetter()) {
                    var end = i + 1
                    while (end < n && (code[end] in '0'..'9' || code[end] == '.')) end++
                    appendStyled(out, code, i, end, STYLE_NUMBER)
                    i = end
                    continue
                }
            }
            out.append(ch)
            i++
        }
    }

    private fun highlightMarkdown(
        code: String,
        out: AnnotatedString.Builder,
    ) {
        var i = 0
        val n = code.length
        while (i < n) {
            val lineEnd = findLineEnd(code, i)
            val trimmedStart = skipLeadingSpaces(code, i, lineEnd)
            if (trimmedStart < lineEnd && code[trimmedStart] == '#') {
                appendStyled(out, code, i, lineEnd, STYLE_KEYWORD)
            } else {
                var j = i
                while (j < lineEnd) {
                    if (code[j] == '`') {
                        val close = code.indexOf('`', j + 1)
                        if (close in (j + 1) until lineEnd) {
                            appendStyled(out, code, j, close + 1, STYLE_STRING)
                            j = close + 1
                            continue
                        }
                    }
                    out.append(code[j])
                    j++
                }
            }
            if (lineEnd < n) {
                out.append(code[lineEnd])
                i = lineEnd + 1
            } else {
                i = lineEnd
            }
        }
    }

    private fun appendStyled(
        out: AnnotatedString.Builder,
        code: String,
        start: Int,
        end: Int,
        style: SpanStyle,
    ) {
        if (end <= start) return
        out.withStyle(style) { append(code, start, end) }
    }

    private fun findLineEnd(
        code: String,
        from: Int,
    ): Int {
        var idx = from
        while (idx < code.length && code[idx] != '\n' && code[idx] != '\r') idx++
        return idx
    }

    private fun skipLeadingSpaces(
        code: String,
        from: Int,
        limit: Int,
    ): Int {
        var idx = from
        while (idx < limit && (code[idx] == ' ' || code[idx] == '\t')) idx++
        return idx
    }

    private fun isLineStartWhitespace(
        code: String,
        pos: Int,
    ): Boolean {
        var idx = pos - 1
        while (idx >= 0 && code[idx] != '\n' && code[idx] != '\r') {
            if (code[idx] != ' ' && code[idx] != '\t') return false
            idx--
        }
        return true
    }

    private fun scanQuotedString(
        code: String,
        start: Int,
        quote: Char,
        multiline: Boolean,
    ): Int {
        var i = start + 1
        val n = code.length
        while (i < n) {
            val c = code[i]
            if (!multiline && (c == '\n' || c == '\r')) return i
            if (c == '\\' && i + 1 < n) {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            i++
        }
        return n
    }

    private fun scanSqlString(
        code: String,
        start: Int,
        quote: Char,
    ): Int {
        var i = start + 1
        val n = code.length
        while (i < n) {
            if (code[i] == quote) {
                if (i + 1 < n && code[i + 1] == quote) {
                    i += 2
                    continue
                }
                return i + 1
            }
            i++
        }
        return n
    }

    private fun scanNumberEnd(
        code: String,
        start: Int,
    ): Int {
        var i = start
        val n = code.length
        if (i + 1 < n &&
            code[i] == '0' &&
            (code[i + 1] == 'x' || code[i + 1] == 'X' || code[i + 1] == 'b' || code[i + 1] == 'B')
        ) {
            i += 2
            while (i < n &&
                (
                    code[i] in '0'..'9' ||
                        code[i] in 'a'..'f' ||
                        code[i] in 'A'..'F' ||
                        code[i] == '_'
                )
            ) {
                i++
            }
            while (i < n && (code[i] == 'u' || code[i] == 'U' || code[i] == 'l' || code[i] == 'L')) i++
            return i
        }
        while (i < n && (code[i] in '0'..'9' || code[i] == '_')) i++
        if (i + 1 < n && code[i] == '.' && code[i + 1] in '0'..'9') {
            i++
            while (i < n && (code[i] in '0'..'9' || code[i] == '_')) i++
        }
        if (i < n && (code[i] == 'e' || code[i] == 'E')) {
            val expStart = i + 1
            var j = expStart
            if (j < n && (code[j] == '+' || code[j] == '-')) j++
            if (j < n && code[j] in '0'..'9') {
                while (j < n && (code[j] in '0'..'9' || code[j] == '_')) j++
                i = j
            }
        }
        while (i < n &&
            (
                code[i] == 'f' || code[i] == 'F' ||
                    code[i] == 'd' || code[i] == 'D' ||
                    code[i] == 'l' || code[i] == 'L' ||
                    code[i] == 'u' || code[i] == 'U'
            )
        ) {
            i++
        }
        return i
    }

    private fun scanIdentEnd(
        code: String,
        start: Int,
    ): Int {
        var i = start
        while (i < code.length && isIdentPart(code[i])) i++
        return i
    }

    private fun isIdentStart(ch: Char): Boolean = ch == '_' || ch == '$' || ch in 'a'..'z' || ch in 'A'..'Z'

    private fun isIdentPart(ch: Char): Boolean = isIdentStart(ch) || ch in '0'..'9'

    private fun keywordsFor(family: LangFamily): Set<String> =
        when (family) {
            LangFamily.KOTLIN -> KOTLIN_KEYWORDS
            LangFamily.JAVA -> JAVA_KEYWORDS
            LangFamily.PYTHON -> PYTHON_KEYWORDS
            LangFamily.JS_TS -> JS_TS_KEYWORDS
            LangFamily.RUST -> RUST_KEYWORDS
            LangFamily.GO -> GO_KEYWORDS
            LangFamily.C_CPP -> C_CPP_KEYWORDS
            LangFamily.SHELL -> SHELL_KEYWORDS
            else -> emptySet()
        }

    private fun literalsFor(family: LangFamily): Set<String> =
        when (family) {
            LangFamily.PYTHON -> PYTHON_LITERALS
            LangFamily.GO -> GO_LITERALS
            LangFamily.JS_TS -> JS_LITERALS
            else -> COMMON_LITERALS
        }

    private val COMMON_LITERALS = setOf("true", "false", "null", "nullptr")
    private val JS_LITERALS = setOf("true", "false", "null", "undefined", "NaN", "Infinity")
    private val PYTHON_LITERALS = setOf("True", "False", "None")
    private val GO_LITERALS = setOf("true", "false", "nil", "iota")

    private val KOTLIN_KEYWORDS =
        setOf(
            "as",
            "break",
            "class",
            "continue",
            "do",
            "else",
            "for",
            "fun",
            "if",
            "in",
            "interface",
            "is",
            "object",
            "package",
            "return",
            "super",
            "this",
            "throw",
            "try",
            "typealias",
            "typeof",
            "val",
            "var",
            "when",
            "while",
            "by",
            "catch",
            "constructor",
            "data",
            "enum",
            "finally",
            "import",
            "init",
            "inner",
            "internal",
            "lateinit",
            "noinline",
            "open",
            "operator",
            "out",
            "override",
            "private",
            "protected",
            "public",
            "reified",
            "sealed",
            "suspend",
            "tailrec",
            "vararg",
            "companion",
            "const",
            "inline",
        )

    private val JAVA_KEYWORDS =
        setOf(
            "abstract",
            "assert",
            "boolean",
            "break",
            "byte",
            "case",
            "catch",
            "char",
            "class",
            "const",
            "continue",
            "default",
            "do",
            "double",
            "else",
            "enum",
            "extends",
            "final",
            "finally",
            "float",
            "for",
            "if",
            "implements",
            "import",
            "instanceof",
            "int",
            "interface",
            "long",
            "native",
            "new",
            "package",
            "private",
            "protected",
            "public",
            "record",
            "return",
            "sealed",
            "short",
            "static",
            "super",
            "switch",
            "synchronized",
            "this",
            "throw",
            "throws",
            "transient",
            "try",
            "var",
            "void",
            "volatile",
            "while",
        )

    private val PYTHON_KEYWORDS =
        setOf(
            "and",
            "as",
            "assert",
            "async",
            "await",
            "break",
            "class",
            "continue",
            "def",
            "del",
            "elif",
            "else",
            "except",
            "finally",
            "for",
            "from",
            "global",
            "if",
            "import",
            "in",
            "is",
            "lambda",
            "match",
            "case",
            "nonlocal",
            "not",
            "or",
            "pass",
            "raise",
            "return",
            "try",
            "while",
            "with",
            "yield",
        )

    private val JS_TS_KEYWORDS =
        setOf(
            "as",
            "async",
            "await",
            "break",
            "case",
            "catch",
            "class",
            "const",
            "continue",
            "debugger",
            "default",
            "delete",
            "do",
            "else",
            "enum",
            "export",
            "extends",
            "finally",
            "for",
            "from",
            "function",
            "if",
            "implements",
            "import",
            "in",
            "instanceof",
            "interface",
            "let",
            "new",
            "of",
            "package",
            "private",
            "protected",
            "public",
            "readonly",
            "return",
            "static",
            "super",
            "switch",
            "this",
            "throw",
            "try",
            "type",
            "typeof",
            "var",
            "void",
            "while",
            "with",
            "yield",
        )

    private val RUST_KEYWORDS =
        setOf(
            "as",
            "async",
            "await",
            "break",
            "const",
            "continue",
            "crate",
            "dyn",
            "else",
            "enum",
            "extern",
            "fn",
            "for",
            "if",
            "impl",
            "in",
            "let",
            "loop",
            "match",
            "mod",
            "move",
            "mut",
            "pub",
            "ref",
            "return",
            "self",
            "Self",
            "static",
            "struct",
            "super",
            "trait",
            "type",
            "unsafe",
            "use",
            "where",
            "while",
        )

    private val GO_KEYWORDS =
        setOf(
            "break",
            "case",
            "chan",
            "const",
            "continue",
            "default",
            "defer",
            "else",
            "fallthrough",
            "for",
            "func",
            "go",
            "goto",
            "if",
            "import",
            "interface",
            "map",
            "package",
            "range",
            "return",
            "select",
            "struct",
            "switch",
            "type",
            "var",
        )

    private val C_CPP_KEYWORDS =
        setOf(
            "auto",
            "bool",
            "break",
            "case",
            "catch",
            "char",
            "class",
            "const",
            "constexpr",
            "continue",
            "default",
            "delete",
            "do",
            "double",
            "else",
            "enum",
            "explicit",
            "extern",
            "float",
            "for",
            "friend",
            "goto",
            "if",
            "inline",
            "int",
            "long",
            "namespace",
            "new",
            "noexcept",
            "operator",
            "override",
            "private",
            "protected",
            "public",
            "register",
            "return",
            "short",
            "signed",
            "sizeof",
            "static",
            "struct",
            "switch",
            "template",
            "this",
            "throw",
            "try",
            "typedef",
            "typename",
            "union",
            "unsigned",
            "using",
            "virtual",
            "void",
            "volatile",
            "while",
        )

    private val SHELL_KEYWORDS =
        setOf(
            "case",
            "do",
            "done",
            "elif",
            "else",
            "esac",
            "fi",
            "for",
            "function",
            "if",
            "in",
            "local",
            "export",
            "readonly",
            "return",
            "select",
            "then",
            "until",
            "while",
            "exit",
        )

    private val SQL_KEYWORDS =
        setOf(
            "ADD",
            "ALL",
            "ALTER",
            "AND",
            "AS",
            "ASC",
            "BETWEEN",
            "BY",
            "CASE",
            "CHECK",
            "COLUMN",
            "CONSTRAINT",
            "CREATE",
            "CROSS",
            "DEFAULT",
            "DELETE",
            "DESC",
            "DISTINCT",
            "DROP",
            "ELSE",
            "END",
            "EXISTS",
            "FOREIGN",
            "FROM",
            "FULL",
            "GROUP",
            "HAVING",
            "IN",
            "INDEX",
            "INNER",
            "INSERT",
            "INTO",
            "IS",
            "JOIN",
            "KEY",
            "LEFT",
            "LIKE",
            "LIMIT",
            "NOT",
            "OFFSET",
            "ON",
            "OR",
            "ORDER",
            "OUTER",
            "PRIMARY",
            "REFERENCES",
            "RIGHT",
            "SELECT",
            "SET",
            "TABLE",
            "THEN",
            "UNION",
            "UNIQUE",
            "UPDATE",
            "VALUES",
            "VIEW",
            "WHEN",
            "WHERE",
            "WITH",
        )

    private val SQL_LITERALS = setOf("TRUE", "FALSE", "NULL")
}
