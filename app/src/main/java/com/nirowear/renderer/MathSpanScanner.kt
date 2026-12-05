package com.nirowear.renderer

/**
 * Maximum inline math span length scanned between `$...$` or `\(...\)`.
 * Shared between [ResponseParser] and the NiroBoard palette so both agree on length caps.
 */
internal const val MAX_INLINE_MATH_SCAN = 512

internal enum class MathDelimKind {
    INLINE_DOLLAR,
    DISPLAY_DOLLAR,
    PAREN,
    BRACKET,
}

internal data class MathSpan(
    val outerStart: Int,
    val innerStart: Int,
    val innerEnd: Int,
    val outerEnd: Int,
    val kind: MathDelimKind,
    val closed: Boolean,
)

/**
 * Shared math span scanner used by both the NiroBoard palette and agreement tests against
 * [ResponseParser].
 *
 * When [editingCaret] is `null`, strictly matches finished-text / reader rules (currency `$5`,
 * leading/trailing whitespace inside `$...$`, 512-char inline cap, inline code spans, glued
 * `a$$x$$b` / `a\[x\]b`, no unclosed `$` lock).
 *
 * When [editingCaret] is non-null, additionally recognizes:
 * - An empty `$|$` pair created by toggling math delimiters when no later `$$` exists.
 * - An active `\( | \)` / `\[ | \]` / `$$ | $$` empty span while the caret is inside it.
 * - A trailing space immediately before the closing `$` when the caret is right before that `$`
 *   (so typing spaces inside `$x + y$` does not drop math mode mid-edit).
 */
internal object MathSpanScanner {
    fun scanSpans(
        text: String,
        editingCaret: Int? = null,
    ): List<MathSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = mutableListOf<MathSpan>()
        var i = 0
        var fenceChar: Char? = null
        var fenceLen = 0
        var lastDisplayEnd = -1
        var lineStartIdx = 0
        var inTableRow = false

        while (i < text.length) {
            if (i == lineStartIdx) {
                val endOfLine = findLineEnd(text, i)
                val nextLineStart = advancePastLineBreak(text, endOfLine)
                val line = text.substring(i, endOfLine)

                if (fenceChar != null) {
                    val closeMatch = FENCE_REGEX.find(line)
                    if (closeMatch != null) {
                        val run = closeMatch.groupValues[1]
                        if (run.first() == fenceChar &&
                            run.length >= fenceLen &&
                            closeMatch.groupValues[2].isBlank()
                        ) {
                            fenceChar = null
                            fenceLen = 0
                        }
                    }
                    i = nextLineStart
                    lineStartIdx = nextLineStart
                    continue
                }

                val openFence =
                    FENCE_REGEX.find(line)?.takeIf { match ->
                        val run = match.groupValues[1]
                        run[0] == '~' || !match.groupValues[2].contains('`')
                    }
                if (openFence != null) {
                    val run = openFence.groupValues[1]
                    fenceChar = run[0]
                    fenceLen = run.length
                    i = nextLineStart
                    lineStartIdx = nextLineStart
                    continue
                }

                val leadSpaces = leadingSpaces(line)
                if (leadSpaces >= 4 || line.startsWith('\t')) {
                    i = nextLineStart
                    lineStartIdx = nextLineStart
                    continue
                }

                inTableRow = isTableRow(line)
            }

            val ch = text[i]
            if (ch == '\n' || ch == '\r') {
                val nextLineStart = advancePastLineBreak(text, i)
                i = nextLineStart
                lineStartIdx = nextLineStart
                continue
            }

            // Skip CommonMark inline backtick code spans (e.g., `$x` or ``$x``).
            if (ch == '`') {
                if (!isUnescapedAt(text, i)) {
                    i += 1
                    continue
                }
                var tickLen = 0
                while (i + tickLen < text.length && text[i + tickLen] == '`') tickLen++
                val closeEnd = findClosingBackticks(text, i + tickLen, tickLen)
                if (closeEnd >= 0) {
                    i = closeEnd
                    lineStartIdx = startOfCurrentLine(text, i)
                    continue
                }
                i += tickLen
                continue
            }

            if (ch == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                when {
                    next == '\\' || next == '$' -> {
                        i += 2
                        continue
                    }

                    next == '(' -> {
                        val contentStart = i + 2
                        var j = contentStart
                        var scanned = 0
                        var emitted = false
                        while (j < text.length &&
                            text[j] != '\n' &&
                            text[j] != '\r' &&
                            scanned < MAX_INLINE_MATH_SCAN
                        ) {
                            if (text[j] == '\\') {
                                if (j + 1 < text.length && text[j + 1] == ')') {
                                    val raw = text.substring(contentStart, j)
                                    val activeEmpty = editingCaret != null && editingCaret in contentStart..j
                                    if (raw.isNotBlank() || activeEmpty) {
                                        spans +=
                                            MathSpan(
                                                outerStart = i,
                                                innerStart = contentStart,
                                                innerEnd = j,
                                                outerEnd = j + 2,
                                                kind = MathDelimKind.PAREN,
                                                closed = true,
                                            )
                                        i = j + 2
                                        emitted = true
                                    }
                                    break
                                }
                                scanned++
                                j++
                                if (j < text.length && text[j] != '\n' && text[j] != '\r') {
                                    scanned++
                                    j++
                                }
                            } else {
                                scanned++
                                j++
                            }
                        }
                        if (!emitted) i += 2
                        continue
                    }

                    next == '[' -> {
                        val validDisplayOpener =
                            !inTableRow && (i == 0 || text[i - 1].isWhitespace() || i == lastDisplayEnd)
                        if (validDisplayOpener) {
                            val contentStart = i + 2
                            val closeIdx = findClosingDisplay(text, "\\]", contentStart)
                            if (closeIdx >= 0) {
                                val raw = text.substring(contentStart, closeIdx)
                                val activeEmpty = editingCaret != null && editingCaret in contentStart..closeIdx
                                if (raw.isNotBlank() || activeEmpty) {
                                    spans +=
                                        MathSpan(
                                            outerStart = i,
                                            innerStart = contentStart,
                                            innerEnd = closeIdx,
                                            outerEnd = closeIdx + 2,
                                            kind = MathDelimKind.BRACKET,
                                            closed = true,
                                        )
                                    lastDisplayEnd = closeIdx + 2
                                }
                                i = closeIdx + 2
                                lineStartIdx = startOfCurrentLine(text, i)
                                if (i > lineStartIdx) {
                                    val rowLine = text.substring(lineStartIdx, findLineEnd(text, lineStartIdx))
                                    inTableRow = isTableRow(rowLine)
                                }
                                continue
                            }
                        }
                        i += 2
                        continue
                    }

                    else -> {
                        i += 1
                        continue
                    }
                }
            }

            if (ch == '$') {
                if (i + 1 < text.length && text[i + 1] == '$') {
                    // Empty `$|$` inserted before an already balanced `$$x$$` stays inline rather than
                    // pairing its second `$` with a later block delimiter (#F18).
                    val hasThirdDollar = i + 2 < text.length && text[i + 2] == '$'
                    val prevIsDollar = i > 0 && text[i - 1] == '$'
                    if (!hasThirdDollar &&
                        !prevIsDollar &&
                        editingCaret == i + 1 &&
                        countUnescapedDisplayDollars(text, i + 2) % 2 == 0
                    ) {
                        spans +=
                            MathSpan(
                                outerStart = i,
                                innerStart = i + 1,
                                innerEnd = i + 1,
                                outerEnd = i + 2,
                                kind = MathDelimKind.INLINE_DOLLAR,
                                closed = true,
                            )
                        i += 2
                        continue
                    }
                    val validDisplayOpener =
                        !inTableRow && (i == 0 || text[i - 1].isWhitespace() || i == lastDisplayEnd)
                    if (validDisplayOpener) {
                        val contentStart = i + 2
                        val closeIdx = findClosingDisplay(text, "$$", contentStart)
                        if (closeIdx >= 0) {
                            val raw = text.substring(contentStart, closeIdx)
                            val activeEmpty = editingCaret != null && editingCaret in contentStart..closeIdx
                            if (raw.isNotBlank() || activeEmpty) {
                                spans +=
                                    MathSpan(
                                        outerStart = i,
                                        innerStart = contentStart,
                                        innerEnd = closeIdx,
                                        outerEnd = closeIdx + 2,
                                        kind = MathDelimKind.DISPLAY_DOLLAR,
                                        closed = true,
                                    )
                                lastDisplayEnd = closeIdx + 2
                            }
                            i = closeIdx + 2
                            lineStartIdx = startOfCurrentLine(text, i)
                            if (i > lineStartIdx) {
                                inTableRow = isTableRow(text.substring(lineStartIdx, findLineEnd(text, lineStartIdx)))
                            }
                            continue
                        }
                    }
                    // Empty `$|$` fallback when no matching `$$` exists.
                    if (!hasThirdDollar && !prevIsDollar && editingCaret == i + 1) {
                        spans +=
                            MathSpan(
                                outerStart = i,
                                innerStart = i + 1,
                                innerEnd = i + 1,
                                outerEnd = i + 2,
                                kind = MathDelimKind.INLINE_DOLLAR,
                                closed = true,
                            )
                        i += 2
                        continue
                    }
                    // Consume glued `$$...` runs literally so the second `$` cannot falsely pair.
                    while (i < text.length && text[i] == '$') i++
                    continue
                }

                // Single `$`: reject if followed by whitespace (`$ x$`).
                if (i + 1 >= text.length || text[i + 1].isWhitespace()) {
                    i += 1
                    continue
                }
                val contentStart = i + 1
                var j = contentStart
                var scanned = 0
                var emitted = false
                while (j < text.length &&
                    text[j] != '\n' &&
                    text[j] != '\r' &&
                    scanned < MAX_INLINE_MATH_SCAN
                ) {
                    if (text[j] == '$') {
                        val raw = text.substring(contentStart, j)
                        val nextAfterClose = text.getOrNull(j + 1)
                        val notDigitAfter = nextAfterClose == null || !nextAfterClose.isDigit()
                        val trailingSpaceOk =
                            raw.isNotEmpty() &&
                                (
                                    !raw.last().isWhitespace() ||
                                        (
                                            editingCaret == j &&
                                                (nextAfterClose == null || nextAfterClose.isWhitespace())
                                        )
                                )
                        if (raw.isNotBlank() && notDigitAfter && trailingSpaceOk) {
                            spans +=
                                MathSpan(
                                    outerStart = i,
                                    innerStart = contentStart,
                                    innerEnd = j,
                                    outerEnd = j + 1,
                                    kind = MathDelimKind.INLINE_DOLLAR,
                                    closed = true,
                                )
                            i = j + 1
                            emitted = true
                        }
                        break
                    }
                    if (text[j] == '\\') {
                        scanned++
                        j++
                        if (j < text.length && text[j] != '\n' && text[j] != '\r') {
                            scanned++
                            j++
                        }
                    } else {
                        scanned++
                        j++
                    }
                }
                if (!emitted) i += 1
                continue
            }

            i += 1
        }
        return spans
    }

    fun findActiveSpan(
        text: String,
        caret: Int,
        editingMode: Boolean = true,
    ): MathSpan? {
        val pos = caret.coerceIn(0, text.length)
        val editArg = if (editingMode) pos else null
        return scanSpans(text, editArg).firstOrNull { pos in it.innerStart..it.innerEnd }
    }

    fun isInsideMath(
        text: String,
        caret: Int,
        editingMode: Boolean = true,
    ): Boolean = findActiveSpan(text, caret, editingMode) != null

    internal fun isUnescapedAt(
        text: String,
        index: Int,
    ): Boolean {
        var slashes = 0
        var back = index - 1
        while (back >= 0 && text[back] == '\\') {
            slashes++
            back--
        }
        return slashes % 2 == 0
    }

    internal fun findClosingBackticks(
        text: String,
        from: Int,
        tickLen: Int,
    ): Int {
        var idx = from
        var consecutiveNewlines = 0
        while (idx < text.length) {
            val c = text[idx]
            if (c == '\r') {
                consecutiveNewlines++
                if (consecutiveNewlines >= 2) return -1
                idx += if (idx + 1 < text.length && text[idx + 1] == '\n') 2 else 1
                continue
            }
            if (c == '\n') {
                consecutiveNewlines++
                if (consecutiveNewlines >= 2) return -1
                idx++
                continue
            }
            consecutiveNewlines = 0
            if (c == '`') {
                var run = 0
                while (idx + run < text.length && text[idx + run] == '`') run++
                if (run == tickLen) return idx + run
                idx += run
                continue
            }
            idx++
        }
        return -1
    }

    private fun countUnescapedDisplayDollars(
        text: String,
        from: Int,
    ): Int {
        var count = 0
        var i = from
        while (i < text.length - 1) {
            if (text[i] == '`' && isUnescapedAt(text, i)) {
                var tickLen = 0
                while (i + tickLen < text.length && text[i + tickLen] == '`') tickLen++
                val closeEnd = findClosingBackticks(text, i + tickLen, tickLen)
                i = if (closeEnd >= 0) closeEnd else i + tickLen
                continue
            }
            if (text[i] == '$' && text[i + 1] == '$' && isUnescapedAt(text, i)) {
                count++
                i += 2
                continue
            }
            i++
        }
        return count
    }

    private fun findClosingDisplay(
        text: String,
        closing: String,
        from: Int,
    ): Int {
        var cursor = from
        while (cursor < text.length) {
            val idx = text.indexOf(closing, cursor)
            if (idx < 0) return -1
            if (isUnescapedAt(text, idx)) return idx
            cursor = idx + 1
        }
        return -1
    }

    private fun findLineEnd(
        text: String,
        from: Int,
    ): Int {
        var idx = from
        while (idx < text.length && text[idx] != '\n' && text[idx] != '\r') idx++
        return idx
    }

    private fun advancePastLineBreak(
        text: String,
        lineEnd: Int,
    ): Int =
        when {
            lineEnd >= text.length -> text.length
            text[lineEnd] == '\r' && lineEnd + 1 < text.length && text[lineEnd + 1] == '\n' -> lineEnd + 2
            else -> lineEnd + 1
        }

    private fun startOfCurrentLine(
        text: String,
        pos: Int,
    ): Int {
        var idx = pos
        while (idx > 0 && text[idx - 1] != '\n' && text[idx - 1] != '\r') idx--
        return idx
    }

    private fun leadingSpaces(line: String): Int {
        var count = 0
        while (count < line.length && line[count] == ' ') count++
        return count
    }

    private fun isTableRow(line: String): Boolean {
        if (line.indexOf('|') < 0) return false
        val start = leadingSpaces(line)
        if (start < line.length && line[start] == '|') return true
        return line.count { it == '|' } >= 2
    }

    private val FENCE_REGEX = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
}
