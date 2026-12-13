package com.nirowear.chat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import java.text.BreakIterator

internal fun moveWordLeft(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val pos = value.selection.min.coerceIn(0, text.length)
    if (pos <= 0) return TextFieldValue(text, TextRange(0))
    val bi = BreakIterator.getWordInstance()
    bi.setText(text)
    var target = bi.preceding(pos)
    while (target != BreakIterator.DONE && target > 0 && text.substring(target, pos).isBlank()) {
        val prev = bi.preceding(target)
        if (prev == BreakIterator.DONE) break
        target = prev
    }
    val resolved = if (target == BreakIterator.DONE) 0 else target.coerceIn(0, text.length)
    return TextFieldValue(text, TextRange(resolved))
}

internal fun moveWordRight(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val pos = value.selection.max.coerceIn(0, text.length)
    if (pos >= text.length) return TextFieldValue(text, TextRange(text.length))
    val enclosing = MathPaletteEditor.findEditorSpan(text, pos)
    val bi = BreakIterator.getWordInstance()
    bi.setText(text)
    var prevEnd = pos
    var target = bi.following(pos)
    while (target != BreakIterator.DONE && target < text.length && text.substring(prevEnd, target).isBlank()) {
        prevEnd = target
        val next = bi.following(target)
        if (next == BreakIterator.DONE) break
        target = next
    }
    val resolved = if (target == BreakIterator.DONE) text.length else target.coerceIn(0, text.length)
    if (enclosing != null && resolved >= enclosing.outerEnd) {
        return MathPaletteEditor.exitInlineTrailingSpace(text, enclosing, resolved)
    }
    return TextFieldValue(text, TextRange(resolved))
}

internal data class IndexedGraphemeToken(
    val display: String,
    val sourceStart: Int,
    val sourceEnd: Int,
)

internal data class IndexedPreviewWindow(
    val window: PreviewWindow,
    val beforeTokens: List<IndexedGraphemeToken>,
    val afterTokens: List<IndexedGraphemeToken>,
)

private fun splitIndexedGraphemeDisplayTokens(
    text: String,
    rangeStart: Int,
    rangeEnd: Int,
): List<IndexedGraphemeToken> {
    if (rangeEnd <= rangeStart) return emptyList()
    val sub = text.substring(rangeStart, rangeEnd)
    val tokens = ArrayList<IndexedGraphemeToken>(sub.length)
    val bi = BreakIterator.getCharacterInstance()
    bi.setText(sub)
    var start = bi.first()
    var end = bi.next()
    while (end != BreakIterator.DONE) {
        val raw = sub.substring(start, end)
        val display = if (raw == "\n" || raw == "\r" || raw == "\r\n") "↵" else raw
        tokens += IndexedGraphemeToken(display, rangeStart + start, rangeStart + end)
        start = end
        end = bi.next()
    }
    return tokens
}

internal fun buildDelimiterHighlightSet(
    text: String,
    pair: Pair<Int, Int>?,
): Set<Int> {
    if (pair == null) return emptySet()
    val set = HashSet<Int>(4)
    val (openIdx, closeIdx) = pair
    if (openIdx in text.indices) {
        set.add(openIdx)
        if (text[openIdx] == '$' &&
            openIdx + 1 in text.indices &&
            text[openIdx + 1] == '$' &&
            closeIdx - openIdx >= 3 &&
            text.getOrNull(closeIdx) == '$' &&
            text.getOrNull(closeIdx - 1) == '$'
        ) {
            set.add(openIdx + 1)
            set.add(closeIdx - 1)
        }
    }
    if (closeIdx in text.indices) {
        set.add(closeIdx)
    }
    return set
}

internal fun computePixelPreviewWindowIndexed(
    text: String,
    caret: Int,
    innerWidthPx: Float,
    textMeasurer: TextMeasurer,
    monoStyle: TextStyle,
): IndexedPreviewWindow {
    if (text.isEmpty()) {
        return IndexedPreviewWindow(
            window = PreviewWindow(prefixEllipsis = false, beforeCaret = "", afterCaret = "", suffixEllipsis = false),
            beforeTokens = emptyList(),
            afterTokens = emptyList(),
        )
    }
    val bi = BreakIterator.getCharacterInstance()
    bi.setText(text)
    var safeCaret = caret.coerceIn(0, text.length)
    if (safeCaret > 0 && safeCaret < text.length && !bi.isBoundary(safeCaret)) {
        val prev = bi.preceding(safeCaret)
        if (prev != BreakIterator.DONE) safeCaret = prev
    }

    var winStart = (safeCaret - 128).coerceAtLeast(0)
    if (winStart > 0 && !bi.isBoundary(winStart)) {
        val next = bi.following(winStart)
        if (next != BreakIterator.DONE && next <= safeCaret) winStart = next
    }
    var winEnd = (safeCaret + 128).coerceAtMost(text.length)
    if (winEnd < text.length && !bi.isBoundary(winEnd)) {
        val prev = bi.preceding(winEnd)
        if (prev != BreakIterator.DONE && prev >= safeCaret) winEnd = prev
    }

    val hasMoreBefore = winStart > 0
    val hasMoreAfter = winEnd < text.length
    val beforeTokens = splitIndexedGraphemeDisplayTokens(text, winStart, safeCaret)
    val afterTokens = splitIndexedGraphemeDisplayTokens(text, safeCaret, winEnd)

    fun buildCandidate(
        leftCount: Int,
        rightCount: Int,
        prefixEllipsis: Boolean,
        suffixEllipsis: Boolean,
    ): String {
        val sb = StringBuilder(leftCount + rightCount + 3)
        if (prefixEllipsis) sb.append('…')
        val leftStart = (beforeTokens.size - leftCount).coerceAtLeast(0)
        for (i in leftStart until beforeTokens.size) sb.append(beforeTokens[i].display)
        sb.append('|')
        for (i in 0 until rightCount.coerceAtMost(afterTokens.size)) sb.append(afterTokens[i].display)
        if (suffixEllipsis) sb.append('…')
        return sb.toString()
    }

    fun fits(
        leftCount: Int,
        rightCount: Int,
        prefixEllipsis: Boolean,
        suffixEllipsis: Boolean,
    ): Boolean {
        val candidate = buildCandidate(leftCount, rightCount, prefixEllipsis, suffixEllipsis)
        return textMeasurer
            .measure(candidate, monoStyle)
            .size.width
            .toFloat() <= innerWidthPx
    }

    if (!hasMoreBefore && !hasMoreAfter && fits(beforeTokens.size, afterTokens.size, false, false)) {
        return IndexedPreviewWindow(
            window =
                PreviewWindow(
                    prefixEllipsis = false,
                    beforeCaret = beforeTokens.joinToString("") { it.display },
                    afterCaret = afterTokens.joinToString("") { it.display },
                    suffixEllipsis = false,
                ),
            beforeTokens = beforeTokens,
            afterTokens = afterTokens,
        )
    }

    fun splitBudget(total: Int): Pair<Int, Int> {
        val t = total.coerceIn(0, beforeTokens.size + afterTokens.size)
        val halfUp = (t + 1) / 2
        val halfDown = t / 2
        return when {
            beforeTokens.size >= halfUp && afterTokens.size >= halfDown -> halfUp to halfDown
            beforeTokens.size < halfUp -> beforeTokens.size to (t - beforeTokens.size).coerceAtMost(afterTokens.size)
            else -> (t - afterTokens.size).coerceAtMost(beforeTokens.size) to afterTokens.size
        }
    }

    fun budgetFits(total: Int): Boolean {
        val (l, r) = splitBudget(total)
        val needLeft = hasMoreBefore || l < beforeTokens.size
        val needRight = hasMoreAfter || r < afterTokens.size
        return fits(l, r, needLeft, needRight)
    }

    var lo = 0
    var hi = beforeTokens.size + afterTokens.size
    var bestTotal = 0
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (budgetFits(mid)) {
            bestTotal = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    var (leftCount, rightCount) = splitBudget(bestTotal)
    if (leftCount < beforeTokens.size) {
        val nextLeft = leftCount + 1
        val needLeft = hasMoreBefore || nextLeft < beforeTokens.size
        val needRight = hasMoreAfter || rightCount < afterTokens.size
        if (fits(nextLeft, rightCount, needLeft, needRight)) leftCount = nextLeft
    }
    if (rightCount < afterTokens.size) {
        val nextRight = rightCount + 1
        val needLeft = hasMoreBefore || leftCount < beforeTokens.size
        val needRight = hasMoreAfter || nextRight < afterTokens.size
        if (fits(leftCount, nextRight, needLeft, needRight)) rightCount = nextRight
    }

    val finalNeedLeft = hasMoreBefore || leftCount < beforeTokens.size
    val finalNeedRight = hasMoreAfter || rightCount < afterTokens.size
    val chosenBefore = beforeTokens.takeLast(leftCount)
    val chosenAfter = afterTokens.take(rightCount)
    return IndexedPreviewWindow(
        window =
            PreviewWindow(
                prefixEllipsis = finalNeedLeft,
                beforeCaret = chosenBefore.joinToString("") { it.display },
                afterCaret = chosenAfter.joinToString("") { it.display },
                suffixEllipsis = finalNeedRight,
            ),
        beforeTokens = chosenBefore,
        afterTokens = chosenAfter,
    )
}

private fun AnnotatedString.Builder.appendIndexedDraftTokens(
    tokens: List<IndexedGraphemeToken>,
    highlightIndices: Set<Int>,
) {
    for (token in tokens) {
        var isMatched = false
        if (highlightIndices.isNotEmpty()) {
            for (pos in token.sourceStart until token.sourceEnd) {
                if (pos in highlightIndices) {
                    isMatched = true
                    break
                }
            }
        }
        when {
            isMatched -> {
                withStyle(
                    SpanStyle(
                        color = Color(0xFF7EE6CC),
                        background = Color(0xFF1A4640),
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(token.display)
                }
            }

            token.display == "↵" -> {
                withStyle(SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.Medium)) {
                    append("↵")
                }
            }

            else -> {
                append(token.display)
            }
        }
    }
}

internal fun annotatedDraftPreview(
    indexed: IndexedPreviewWindow,
    highlightIndices: Set<Int>,
): AnnotatedString =
    buildAnnotatedString {
        if (indexed.window.prefixEllipsis) {
            withStyle(SpanStyle(color = Color(0xFF7D8794))) { append("…") }
        }
        appendIndexedDraftTokens(indexed.beforeTokens, highlightIndices)
        withStyle(SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.Bold)) { append("|") }
        appendIndexedDraftTokens(indexed.afterTokens, highlightIndices)
        if (indexed.window.suffixEllipsis) {
            withStyle(SpanStyle(color = Color(0xFF7D8794))) { append("…") }
        }
    }

internal fun highlightSourceDraft(
    text: String,
    caret: Int,
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val matchPair = MathPaletteEditor.matchingDelimiterPair(text, caret)
    val highlightIndices = buildDelimiterHighlightSet(text, matchPair)
    val delimMatchStyle =
        SpanStyle(
            color = Color(0xFF7EE6CC),
            background = Color(0xFF1A4640),
            fontWeight = FontWeight.Bold,
        )
    val mathDelimStyle = SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.SemiBold)
    val macroStyle = SpanStyle(color = Color(0xFF80CBC4))
    val numberStyle = SpanStyle(color = Color(0xFFFFCA7A))
    val markdownStyle = SpanStyle(color = Color(0xFFA8C7FA), fontWeight = FontWeight.Medium)
    val mathPunctStyle = SpanStyle(color = Color(0xFF9EC5D6))

    return buildAnnotatedString {
        append(text)
        val n = text.length.coerceAtMost(8_000)
        var i = 0
        var atLineStart = true
        while (i < n) {
            val ch = text[i]
            if (ch == '\n' || ch == '\r') {
                atLineStart = true
                i++
                continue
            }
            if (atLineStart && (ch == '#' || ch == '>' || ((ch == '-' || ch == '*') && text.getOrNull(i + 1) == ' '))) {
                var end = i + 1
                if (ch == '#') {
                    while (end < n && text[end] == '#') end++
                }
                addStyle(markdownStyle, i, end)
                atLineStart = false
                i = end
                continue
            }
            if (ch != ' ' && ch != '\t') {
                atLineStart = false
            }
            when {
                ch == '\\' -> {
                    if (i + 1 < n && text[i + 1].isLetter()) {
                        var end = i + 2
                        while (end < n && (text[end].isLetter() || text[end] == '*')) end++
                        addStyle(macroStyle, i, end)
                        i = end
                    } else if (i + 1 < n) {
                        val next = text[i + 1]
                        val style =
                            if (next == '(' || next == ')' || next == '[' || next == ']') {
                                mathDelimStyle
                            } else {
                                macroStyle
                            }
                        addStyle(style, i, i + 2)
                        i += 2
                    } else {
                        i++
                    }
                }

                ch == '$' -> {
                    val end = if (i + 1 < n && text[i + 1] == '$') i + 2 else i + 1
                    addStyle(mathDelimStyle, i, end)
                    i = end
                }

                ch == '`' -> {
                    var end = i + 1
                    while (end < n && text[end] == '`') end++
                    addStyle(markdownStyle, i, end)
                    i = end
                }

                (ch == '*' || ch == '_') && text.getOrNull(i + 1) == ch -> {
                    addStyle(markdownStyle, i, i + 2)
                    i += 2
                }

                ch.isDigit() -> {
                    var end = i + 1
                    while (end < n &&
                        (text[end].isDigit() || (text[end] == '.' && text.getOrNull(end + 1)?.isDigit() == true))
                    ) {
                        end++
                    }
                    addStyle(numberStyle, i, end)
                    i = end
                }

                ch in charArrayOf('{', '}', '^', '_', '&', '(', ')', '[', ']') -> {
                    addStyle(mathPunctStyle, i, i + 1)
                    i++
                }

                else -> {
                    i++
                }
            }
        }
        for (idx in highlightIndices) {
            if (idx in 0 until text.length) {
                addStyle(delimMatchStyle, idx, idx + 1)
            }
        }
    }
}
