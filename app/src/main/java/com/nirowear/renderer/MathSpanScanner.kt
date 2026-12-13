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
    FENCED_MATH,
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
        var fenceOpenStart = 0
        var fenceOpenInfo = ""
        var fenceContentStart = 0
        var fenceQuoted = false
        var lastDisplayEnd = -1
        var lineStartIdx = 0
        var inTableRow = false

        while (i < text.length) {
            if (i == lineStartIdx) {
                val endOfLine = findLineEnd(text, i)
                val nextLineStart = advancePastLineBreak(text, endOfLine)
                val line = text.substring(i, endOfLine)
                val strippedLine = stripLeadingQuoteMarkers(line)
                val hasQuotePrefix = strippedLine.length != line.length

                if (fenceChar != null) {
                    // Only fences opened behind a blockquote strip `>` when matching their closer;
                    // a top-level fence treats `> ``` ` as literal body text per CommonMark.
                    val closeLine = if (fenceQuoted) strippedLine else line
                    val closeMatch = FENCE_REGEX.find(closeLine)
                    if (closeMatch != null) {
                        val run = closeMatch.groupValues[1]
                        if (run.first() == fenceChar &&
                            run.length >= fenceLen &&
                            closeMatch.groupValues[2].isBlank()
                        ) {
                            val bodyBounds =
                                if (fenceQuoted) {
                                    extractSingleLineQuotedFenceBodyBounds(text, fenceContentStart, i)
                                } else {
                                    fenceContentStart to i
                                }
                            val innerBounds =
                                bodyBounds?.let { (start, end) ->
                                    extractPromotableFenceOffsets(
                                        info = fenceOpenInfo,
                                        text = text,
                                        bodyStart = start,
                                        bodyEnd = end,
                                    )
                                }
                            if (innerBounds != null) {
                                spans +=
                                    MathSpan(
                                        outerStart = fenceOpenStart,
                                        innerStart = innerBounds.first,
                                        innerEnd = innerBounds.second,
                                        outerEnd = nextLineStart,
                                        kind = MathDelimKind.FENCED_MATH,
                                        closed = true,
                                    )
                            }
                            fenceChar = null
                            fenceLen = 0
                            fenceOpenInfo = ""
                            fenceQuoted = false
                        }
                    }
                    i = nextLineStart
                    lineStartIdx = nextLineStart
                    continue
                }

                val openFence =
                    FENCE_REGEX.find(strippedLine)?.takeIf { match ->
                        val run = match.groupValues[1]
                        run[0] == '~' || !match.groupValues[2].contains('`')
                    }
                if (openFence != null) {
                    val run = openFence.groupValues[1]
                    fenceChar = run[0]
                    fenceLen = run.length
                    fenceOpenStart = i
                    fenceOpenInfo = openFence.groupValues[2]
                    fenceContentStart = nextLineStart
                    fenceQuoted = hasQuotePrefix
                    i = nextLineStart
                    lineStartIdx = nextLineStart
                    continue
                }

                val leadSpaces = leadingSpaces(strippedLine)
                if (leadSpaces >= 4 || strippedLine.startsWith('\t')) {
                    i = nextLineStart
                    lineStartIdx = nextLineStart
                    continue
                }

                inTableRow = isTableRow(strippedLine)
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
                    val newLineStart = startOfCurrentLine(text, i)
                    if (newLineStart != lineStartIdx) {
                        lineStartIdx = newLineStart
                        inTableRow = refreshTableRow(text, i, lineStartIdx)
                    }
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
                        val prev = if (i > 0) text[i - 1] else ' '
                        val validDisplayOpener =
                            !inTableRow && (i == 0 || !prev.isAsciiLetterOrDigit() || i == lastDisplayEnd)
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
                                val newLineStart = startOfCurrentLine(text, i)
                                if (newLineStart != lineStartIdx) {
                                    lineStartIdx = newLineStart
                                    inTableRow = refreshTableRow(text, i, lineStartIdx)
                                }
                                continue
                            }
                        } else if (inTableRow) {
                            val contentStart = i + 2
                            val lineEnd = findLineEnd(text, i)
                            val searchEnd = minOf(lineEnd, contentStart + MAX_INLINE_MATH_SCAN + 1)
                            val closeIdx = findInlineClosingSameLine(text, "\\]", contentStart, searchEnd)
                            if (closeIdx >= 0 && closeIdx - contentStart < MAX_INLINE_MATH_SCAN) {
                                val raw = text.substring(contentStart, closeIdx)
                                val activeEmpty = editingCaret != null && editingCaret in contentStart..closeIdx
                                if (raw.isNotBlank() || activeEmpty) {
                                    spans +=
                                        MathSpan(
                                            outerStart = i,
                                            innerStart = contentStart,
                                            innerEnd = closeIdx,
                                            outerEnd = closeIdx + 2,
                                            kind = MathDelimKind.PAREN,
                                            closed = true,
                                        )
                                    i = closeIdx + 2
                                    continue
                                }
                            }
                        }
                        i += 2
                        continue
                    }

                    next == 'b' && text.startsWith("\\begin{", i) -> {
                        val prev = if (i > 0) text[i - 1] else ' '
                        val bareOpener = matchBareEnvOpener(text, i)
                        val validBareOpener =
                            bareOpener != null &&
                                !inTableRow &&
                                (i == 0 || !prev.isAsciiLetterOrDigit() || i == lastDisplayEnd)
                        if (validBareOpener) {
                            val (env, afterOpener) = bareOpener
                            val closeEnd = findClosingBareEnv(text, env, afterOpener)
                            if (closeEnd >= 0) {
                                spans +=
                                    MathSpan(
                                        outerStart = i,
                                        innerStart = i,
                                        innerEnd = closeEnd,
                                        outerEnd = closeEnd,
                                        kind = MathDelimKind.BRACKET,
                                        closed = true,
                                    )
                                lastDisplayEnd = closeEnd
                                i = closeEnd
                                val newLineStart = startOfCurrentLine(text, i)
                                if (newLineStart != lineStartIdx) {
                                    lineStartIdx = newLineStart
                                    inTableRow = refreshTableRow(text, i, lineStartIdx)
                                }
                                continue
                            } else if (editingCaret != null && editingCaret in i..text.length) {
                                spans +=
                                    MathSpan(
                                        outerStart = i,
                                        innerStart = i,
                                        innerEnd = text.length,
                                        outerEnd = text.length,
                                        kind = MathDelimKind.BRACKET,
                                        closed = false,
                                    )
                                i = text.length
                                continue
                            }
                        }
                        i += 1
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
                    val prev = if (i > 0) text[i - 1] else ' '
                    val validDisplayOpener =
                        !inTableRow && (i == 0 || !prev.isAsciiLetterOrDigit() || i == lastDisplayEnd)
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
                            val newLineStart = startOfCurrentLine(text, i)
                            if (newLineStart != lineStartIdx) {
                                lineStartIdx = newLineStart
                                inTableRow = refreshTableRow(text, i, lineStartIdx)
                            }
                            continue
                        }
                    } else if (
                        (inTableRow && !hasThirdDollar && !prevIsDollar) ||
                        (
                            inTableRow &&
                                !prevIsDollar &&
                                editingCaret == i + 2 &&
                                text.startsWith("$$", i + 2) &&
                                text.getOrNull(i + 4) != '$'
                        )
                    ) {
                        val contentStart = i + 2
                        val lineEnd = findLineEnd(text, i)
                        val searchEnd = minOf(lineEnd, contentStart + MAX_INLINE_MATH_SCAN + 1)
                        val closeIdx = findInlineClosingSameLine(text, "$$", contentStart, searchEnd)
                        if (closeIdx >= 0 && closeIdx - contentStart < MAX_INLINE_MATH_SCAN) {
                            val raw = text.substring(contentStart, closeIdx)
                            val activeEmpty = editingCaret != null && editingCaret in contentStart..closeIdx
                            if (raw.isNotBlank() || activeEmpty) {
                                spans +=
                                    MathSpan(
                                        outerStart = i,
                                        innerStart = contentStart,
                                        innerEnd = closeIdx,
                                        outerEnd = closeIdx + 2,
                                        kind = MathDelimKind.PAREN,
                                        closed = true,
                                    )
                                i = closeIdx + 2
                                continue
                            }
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

                // Single `$`: reject leading whitespace (`$ x$`) unless actively editing `$ |$` / `$ x|$`.
                val startsWithWhitespace = i + 1 < text.length && text[i + 1].isWhitespace()
                if (i + 1 >= text.length || (startsWithWhitespace && (editingCaret == null || editingCaret <= i))) {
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
                        val validCloseFollower = nextAfterClose == null || !nextAfterClose.isDigit()
                        val currencyOpenSep = isCurrencyOpenSpan(raw)
                        val activeCaretInSpan = editingCaret != null && editingCaret in contentStart..j
                        val activeEmptySpace =
                            startsWithWhitespace &&
                                raw.isBlank() &&
                                activeCaretInSpan &&
                                isValidEditingSpaceCloseFollower(nextAfterClose)
                        val leadingSpaceOk =
                            !startsWithWhitespace ||
                                (activeCaretInSpan && isValidEditingSpaceCloseFollower(nextAfterClose))
                        val trailingSpaceOk =
                            activeEmptySpace ||
                                (
                                    raw.isNotEmpty() &&
                                        (
                                            !raw.last().isWhitespace() ||
                                                (
                                                    editingCaret == j &&
                                                        isValidEditingSpaceCloseFollower(nextAfterClose)
                                                )
                                        )
                                )
                        if ((raw.isNotBlank() || activeEmptySpace) &&
                            validCloseFollower &&
                            !currencyOpenSep &&
                            leadingSpaceOk &&
                            trailingSpaceOk
                        ) {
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

    private fun isValidEditingSpaceCloseFollower(next: Char?): Boolean =
        next == null || next.isWhitespace() || next in ",.;:!?)]}\"'"

    private fun refreshTableRow(
        text: String,
        pos: Int,
        newLineStart: Int,
    ): Boolean {
        if (pos <= newLineStart) return false
        val lineEnd = findLineEnd(text, newLineStart)
        val fullLine = stripLeadingQuoteMarkers(text.substring(newLineStart, lineEnd))
        val lead = leadingSpaces(fullLine)
        if (lead < fullLine.length && fullLine[lead] == '|') return true
        if (pos >= lineEnd) return false
        return isTableRow(text.substring(pos, lineEnd))
    }

    private fun stripLeadingQuoteMarkers(line: String): String {
        var idx = 0
        while (idx < line.length) {
            var cursor = idx
            var spaces = 0
            while (cursor < line.length && line[cursor] == ' ' && spaces < 3) {
                cursor++
                spaces++
            }
            if (cursor < line.length && line[cursor] == '>') {
                idx = if (cursor + 1 < line.length && line[cursor + 1] == ' ') cursor + 2 else cursor + 1
            } else {
                break
            }
        }
        return if (idx == 0) line else line.substring(idx)
    }

    private fun extractSingleLineQuotedFenceBodyBounds(
        text: String,
        bodyStart: Int,
        bodyEnd: Int,
    ): Pair<Int, Int>? {
        if (bodyStart >= bodyEnd) return null
        val body = text.substring(bodyStart, bodyEnd)
        val stripped = stripLeadingQuoteMarkers(body)
        val trimmedLine = stripped.trimEnd('\r', '\n')
        return if (!trimmedLine.contains('\n') && !trimmedLine.contains('\r')) {
            (bodyStart + (body.length - stripped.length)) to bodyEnd
        } else {
            null
        }
    }

    internal val BARE_MATH_ENVS =
        setOf(
            "align",
            "align*",
            "aligned",
            "aligned*",
            "alignat",
            "alignat*",
            "alignedat",
            "alignedat*",
            "gather",
            "gather*",
            "gathered",
            "gathered*",
            "equation",
            "equation*",
            "subequations",
            "multline",
            "multline*",
            "eqnarray",
            "eqnarray*",
            "flalign",
            "flalign*",
            "split",
            "cases",
            "cases*",
            "dcases",
            "dcases*",
            "rcases",
            "rcases*",
            "drcases",
            "drcases*",
            "matrix",
            "matrix*",
            "pmatrix",
            "pmatrix*",
            "bmatrix",
            "bmatrix*",
            "Bmatrix",
            "Bmatrix*",
            "vmatrix",
            "vmatrix*",
            "Vmatrix",
            "Vmatrix*",
            "smallmatrix",
            "psmallmatrix",
            "bsmallmatrix",
            "Bsmallmatrix",
            "vsmallmatrix",
            "Vsmallmatrix",
            "array",
        )

    private val BARE_BEGIN_PATTERN = Regex("\\\\begin\\{\\s*([a-zA-Z]+\\*?)\\s*\\}")

    internal fun matchBareEnvOpener(
        text: String,
        at: Int,
    ): Pair<String, Int>? {
        if (at < 0 || at + 7 >= text.length || !text.startsWith("\\begin{", at)) return null
        if (!isUnescapedAt(text, at)) return null
        val match = BARE_BEGIN_PATTERN.matchAt(text, at) ?: return null
        val env = match.groupValues[1]
        if (env !in BARE_MATH_ENVS) return null
        return env to (match.range.last + 1)
    }

    internal fun scanBareEnvLine(
        line: String,
        env: String,
        initialDepth: Int,
        from: Int = 0,
    ): Pair<Int, Int> {
        var depth = initialDepth
        var idx = from
        while (idx < line.length) {
            if (line[idx] == '\\' && isUnescapedAt(line, idx)) {
                if (line.startsWith("\\begin{", idx)) {
                    val m = BARE_BEGIN_PATTERN.matchAt(line, idx)
                    if (m != null && m.groupValues[1] == env) {
                        depth++
                        idx = m.range.last + 1
                        continue
                    }
                } else if (line.startsWith("\\end{", idx)) {
                    val closeBrace = line.indexOf('}', idx + 5)
                    if (closeBrace >= 0 && line.substring(idx + 5, closeBrace).trim() == env) {
                        depth--
                        val endTokenEnd = closeBrace + 1
                        if (depth == 0) return endTokenEnd to 0
                        idx = endTokenEnd
                        continue
                    }
                }
            }
            idx++
        }
        return -1 to depth
    }

    private fun findClosingBareEnv(
        text: String,
        env: String,
        from: Int,
    ): Int {
        val (endIdx, depth) = scanBareEnvLine(text, env, initialDepth = 1, from = from)
        return if (depth == 0) endIdx else -1
    }

    private fun skipTableBarBlock(
        line: String,
        beginEnd: Int,
    ): Int? {
        if (beginEnd !in 0..line.length) return null
        return beginEnd
    }

    internal fun isTableRow(line: String): Boolean {
        if (line.indexOf('|') < 0) return false
        val start = leadingSpaces(line)
        if (start < line.length && line[start] == '|') return true
        var pipesOutside = 0
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '`' && isUnescapedAt(line, i)) {
                var tickLen = 0
                while (i + tickLen < line.length && line[i + tickLen] == '`') tickLen++
                val closeEnd = findClosingBackticks(line, i + tickLen, tickLen)
                i = if (closeEnd in 0..line.length) closeEnd else i + tickLen
                continue
            }
            if (c == '\\' && i + 1 < line.length) {
                val n = line[i + 1]
                if ((n == '(' || n == '[') && isUnescapedAt(line, i)) {
                    val closeTok = if (n == '(') "\\)" else "\\]"
                    val closeIdx = findInlineClosingSameLine(line, closeTok, i + 2, line.length)
                    if (closeIdx >= 0) {
                        i = closeIdx + 2
                        continue
                    }
                }
                if (line.startsWith("\\begin{", i) && isUnescapedAt(line, i)) {
                    val bare = matchBareEnvOpener(line, i)
                    if (bare != null) {
                        val (closeEnd, depthAfter) = scanBareEnvLine(line, bare.first, 1, bare.second)
                        i =
                            if (closeEnd >= 0 && depthAfter == 0) {
                                closeEnd
                            } else {
                                // Unclosed `\begin{env}` (e.g., multiline `\begin{array}{|c|c|}`) owns its line.
                                line.length
                            }
                        continue
                    }
                }
                if (isUnescapedAt(line, i) && (n == '|' || n == '$')) {
                    i += 2
                    continue
                }
            }
            if (c == '$' && isUnescapedAt(line, i)) {
                if (i + 1 < line.length && line[i + 1] == '$') {
                    val closeIdx = findInlineClosingSameLine(line, "$$", i + 2, line.length)
                    if (closeIdx >= 0) {
                        i = closeIdx + 2
                        continue
                    }
                } else {
                    val hasDigitOrSpace = i + 1 < line.length && !line[i + 1].isWhitespace()
                    val closeIdx =
                        if (hasDigitOrSpace) {
                            findInlineClosingSameLine(line, "$", i + 1, line.length)
                        } else {
                            -1
                        }
                    if (closeIdx > i + 1) {
                        val rawInner = line.substring(i + 1, closeIdx)
                        val afterClose = closeIdx + 1 < line.length && line[closeIdx + 1].isDigit()
                        if (!rawInner.last().isWhitespace() && !afterClose && !isCurrencyOpenSpan(rawInner)) {
                            i = closeIdx + 1
                            continue
                        }
                    }
                }
            }
            if (c == '|') {
                pipesOutside++
                if (pipesOutside >= 2) return true
            }
            i++
        }
        return false
    }

    internal fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

    private val CURRENCY_OPEN_SPAN = Regex("^\\d[\\d,.]*(?:\\s*[kKmMbBtT])?\\s*[(\\[{/\\-–—,;:]$")

    internal fun isCurrencyOpenSpan(raw: String): Boolean =
        raw.isNotEmpty() && raw.first().isDigit() && CURRENCY_OPEN_SPAN.matches(raw)

    private val DOC_LATEX_CMD_PATTERN =
        Regex(
            "\\\\(?:" +
                listOf(
                    "documentclass",
                    "usepackage",
                    "RequirePackage",
                    "title",
                    "author",
                    "date",
                    "maketitle",
                    "tableofcontents",
                    "section",
                    "subsection",
                    "subsubsection",
                    "chapter",
                    "part",
                    "paragraph",
                    "subparagraph",
                    "bibliography",
                    "bibliographystyle",
                    "cite",
                    "citep",
                    "citet",
                    "pageref",
                    "footnote",
                    "caption",
                    "centering",
                    "item",
                    "noindent",
                    "newpage",
                    "clearpage",
                    "href",
                    "url",
                    "setlength",
                    "setcounter",
                    "pagestyle",
                    "hypersetup",
                    "usetikzlibrary",
                    "tikz",
                    "draw",
                    "node",
                    "path",
                    "fill",
                    "coordinate",
                ).joinToString("|") + ")(?![a-zA-Z])",
        )

    private val DOC_LATEX_ENV_PATTERN =
        Regex(
            "\\\\begin\\{\\s*(?:" +
                listOf(
                    "document",
                    "itemize",
                    "enumerate",
                    "description",
                    "figure\\*?",
                    "table\\*?",
                    "tabularx?",
                    "longtable",
                    "verbatim",
                    "lstlisting",
                    "minted",
                    "tikzpicture",
                    "pgfpicture",
                    "axis",
                    "abstract",
                    "center",
                    "flushleft",
                    "flushright",
                    "quote",
                    "quotation",
                    "verse",
                    "minipage",
                    "frame",
                    "columns",
                    "column",
                    "block",
                    "proof",
                    "theorem",
                    "lemma",
                    "proposition",
                    "corollary",
                    "definition",
                    "remark",
                    "example",
                    "algorithm",
                    "algorithmic",
                ).joinToString("|") + ")\\s*\\}",
        )

    private fun containsUnescapedPercentLine(body: String): Boolean {
        for (line in body.split('\n')) {
            var idx = 0
            while (idx < line.length && line[idx].isWhitespace()) idx++
            if (idx < line.length && line[idx] == '%' && isUnescapedAt(line, idx)) return true
        }
        return false
    }

    private fun containsUnescapedMathDelimiters(body: String): Boolean {
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (c == '\\' && i + 1 < body.length) {
                val n = body[i + 1]
                if ((n == '(' || n == ')' || n == '[' || n == ']') && isUnescapedAt(body, i)) {
                    return true
                }
                i += if (n == '\\' || n == '$') 2 else 1
                continue
            }
            if (c == '$' && isUnescapedAt(body, i)) return true
            i++
        }
        return false
    }

    private fun looksLikeMathContent(body: String): Boolean {
        if (body.indexOf('\\') >= 0) return true
        for (ch in body) {
            if (ch in "=^_<>±×÷∑∫∏√∞≤≥≠≈∈∉⊂⊆∪∩→←⇒⇔⊢∀∃∧∨¬") return true
        }
        return false
    }

    private fun unwrapSingleOuterMathDelims(body: String): Pair<Int, Int> {
        var start = 0
        var end = body.length
        while (start < end && body[start].isWhitespace()) start++
        while (end > start && body[end - 1].isWhitespace()) end--
        val trimmedLen = end - start
        if (trimmedLen >= 4) {
            val startsDollar = body.startsWith("$$", start) && body.startsWith("$$", end - 2)
            val startsBracket = body.startsWith("\\[", start) && body.startsWith("\\]", end - 2)
            if (startsDollar || startsBracket) {
                val innerStart = start + 2
                val innerEnd = end - 2
                val closeToken = if (startsDollar) "$$" else "\\]"
                val interiorClose = findClosingDisplay(body.substring(innerStart, innerEnd), closeToken, 0)
                if (interiorClose < 0) {
                    return innerStart to innerEnd
                }
            }
        }
        return start to end
    }

    private fun qualifiesPromotedFence(
        lang: String,
        unwrapped: String,
        closed: Boolean,
        allowIncomplete: Boolean,
    ): Boolean {
        if (unwrapped.isBlank() || unwrapped.length > 4096) return false
        if (containsUnescapedMathDelimiters(unwrapped)) return false
        return when (lang) {
            "math", "katex" -> {
                closed || allowIncomplete
            }

            "latex", "tex" -> {
                closed &&
                    !DOC_LATEX_CMD_PATTERN.containsMatchIn(unwrapped) &&
                    !DOC_LATEX_ENV_PATTERN.containsMatchIn(unwrapped) &&
                    !containsUnescapedPercentLine(unwrapped) &&
                    NativeMathGuard.isSafe(unwrapped) &&
                    looksLikeMathContent(unwrapped)
            }

            else -> {
                false
            }
        }
    }

    internal fun extractPromotableFenceMath(
        info: String,
        body: String,
        closed: Boolean,
        allowIncomplete: Boolean,
    ): String? {
        val lang = info.trim().takeWhile { !it.isWhitespace() }.lowercase()
        if (lang != "math" && lang != "katex" && lang != "latex" && lang != "tex") return null
        val (s, e) = unwrapSingleOuterMathDelims(body)
        if (s >= e) return null
        val unwrapped = body.substring(s, e).trim()
        return if (qualifiesPromotedFence(lang, unwrapped, closed, allowIncomplete)) unwrapped else null
    }

    private fun extractPromotableFenceOffsets(
        info: String,
        text: String,
        bodyStart: Int,
        bodyEnd: Int,
    ): Pair<Int, Int>? {
        val lang = info.trim().takeWhile { !it.isWhitespace() }.lowercase()
        if (lang != "math" && lang != "katex" && lang != "latex" && lang != "tex") return null
        if (bodyStart >= bodyEnd) return null
        val body = text.substring(bodyStart, bodyEnd)
        val (s, e) = unwrapSingleOuterMathDelims(body)
        if (s >= e) return null
        val unwrapped = body.substring(s, e).trim()
        if (!qualifiesPromotedFence(lang, unwrapped, closed = true, allowIncomplete = false)) return null
        return (bodyStart + s) to (bodyStart + e)
    }

    internal fun findInlineClosingSameLine(
        text: String,
        closing: String,
        from: Int,
        lineEnd: Int,
    ): Int {
        var cursor = from
        while (cursor < lineEnd) {
            if (text[cursor] == '`' && isUnescapedAt(text, cursor)) {
                var tickLen = 0
                while (cursor + tickLen < lineEnd && text[cursor + tickLen] == '`') tickLen++
                val closeEnd = findClosingBackticks(text, cursor + tickLen, tickLen)
                cursor = if (closeEnd in 0..lineEnd) closeEnd else cursor + tickLen
                continue
            }
            if (text.startsWith(closing, cursor) && isUnescapedAt(text, cursor)) {
                return cursor
            }
            cursor++
        }
        return -1
    }

    private val FENCE_REGEX = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
}
