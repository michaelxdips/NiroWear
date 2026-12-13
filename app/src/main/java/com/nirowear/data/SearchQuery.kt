package com.nirowear.data

import java.text.Normalizer

/**
 * Returns `true` when any plain search term contains a non-ASCII code point (`>= U+0080`),
 * meaning SQLite's ASCII-only `LIKE` case folding cannot match uppercase/lowercase variants.
 */
internal fun hasNonAsciiTerm(plainTerms: List<String>): Boolean = plainTerms.any { term -> term.any { it.code >= 128 } }

/**
 * Returns the Unicode NFC form of [text], avoiding allocation when already normalized.
 */
internal fun normalizeSearchNfc(text: String): String =
    if (text.isEmpty() || Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
        text
    } else {
        Normalizer.normalize(text, Normalizer.Form.NFC)
    }

/**
 * Unicode-aware case-insensitive substring check using NFC normalization so both composed
 * (`café`) and decomposed (`cafe\u0301`) stored strings match against `CAFÉ`.
 */
internal fun containsUnicodeIgnoreCase(
    text: String,
    nfcTerm: String,
): Boolean {
    if (nfcTerm.isEmpty()) return true
    if (text.isEmpty()) return false
    val normalized = normalizeSearchNfc(text)
    return normalized.indexOf(nfcTerm, startIndex = 0, ignoreCase = true) >= 0
}

/**
 * Turn what someone types into LIKE operands.
 *
 * SQLite's LIKE treats `%` and `_` as wildcards, so a search for `100%` or `snake_case` would match
 * far more than the user asked for; both are escaped here and the query supplies `ESCAPE '\'`.
 * Every whitespace-separated term is kept and the caller ANDs them, which is what a person means by
 * typing two words. At most 8 terms: a watch keyboard will not produce more, and an unbounded list
 * turns one query into an arbitrarily long WHERE clause.
 *
 * Returns an empty list for blank input, which the caller renders as "no results".
 */
internal fun likeTerms(input: String): List<String> =
    input
        .split(' ', '\t', '\n', '\r')
        .filter { it.isNotEmpty() }
        .take(8)
        .map { term ->
            buildString {
                for (char in term) {
                    if (char == '\\' || char == '%' || char == '_') append('\\')
                    append(char)
                }
            }
        }

internal fun unescapeLikeTerms(terms: List<String>): List<String> =
    terms
        .map { escaped ->
            buildString(escaped.length) {
                var i = 0
                while (i < escaped.length) {
                    if (escaped[i] == '\\' && i + 1 < escaped.length) i++
                    append(escaped[i])
                    i++
                }
            }
        }.filter { it.isNotEmpty() }

/**
 * Collapses whitespace and returns up to [maxChars] centered on the first matching term so
 * `searchMessages` never keeps multi-MB message bodies in memory for UI rendering.
 */
internal fun extractSearchSnippet(
    rawContent: String,
    terms: List<String>,
    maxChars: Int = 80,
): String = extractSearchSnippetPlain(rawContent, unescapeLikeTerms(terms), maxChars)

private data class HitMatch(
    val index: Int,
    val length: Int,
)

private fun isClusterContinuation(
    prevCp: Int,
    nextCp: Int,
): Boolean {
    if (nextCp < 0x0300) return false
    return when (Character.getType(nextCp).toByte()) {
        Character.NON_SPACING_MARK,
        Character.COMBINING_SPACING_MARK,
        Character.ENCLOSING_MARK,
        Character.FORMAT,
        -> {
            true
        }

        else -> {
            when (nextCp) {
                in 0x1160..0x11A7 -> {
                    prevCp in 0x1100..0x115F
                }

                in 0x11A8..0x11FF -> {
                    prevCp in 0x1160..0x11A7 ||
                        (prevCp in 0xAC00..0xD7A3 && (prevCp - 0xAC00) % 28 == 0)
                }

                in 0xFE00..0xFE0F,
                in 0xE0100..0xE01EF,
                -> {
                    true
                }

                else -> {
                    false
                }
            }
        }
    }
}

private data class NfcTextMap(
    val nfc: String,
    val origStart: IntArray,
    val origEnd: IntArray,
)

private fun normalizeWithIndexMap(text: String): NfcTextMap {
    val nfcBuilder = StringBuilder(text.length)
    val starts = ArrayList<Int>(text.length)
    val ends = ArrayList<Int>(text.length)
    var i = 0
    while (i < text.length) {
        val clusterStart = i
        var prevCp = Character.codePointAt(text, i)
        i += Character.charCount(prevCp)
        while (i < text.length) {
            val nextCp = Character.codePointAt(text, i)
            if (!isClusterContinuation(prevCp, nextCp)) break
            i += Character.charCount(nextCp)
            prevCp = nextCp
        }
        val slice = text.substring(clusterStart, i)
        val nfcSlice = normalizeSearchNfc(slice)
        nfcBuilder.append(nfcSlice)
        for (j in 0 until nfcSlice.length) {
            starts += clusterStart
            ends += i
        }
    }
    return NfcTextMap(
        nfc = nfcBuilder.toString(),
        origStart = starts.toIntArray(),
        origEnd = ends.toIntArray(),
    )
}

private fun firstTermMatch(
    text: String,
    plainTerms: List<String>,
    startIndex: Int = 0,
): HitMatch? {
    val nfcTerms = plainTerms.map(::normalizeSearchNfc).filter { it.isNotEmpty() }
    if (nfcTerms.isEmpty() || startIndex >= text.length) return null
    if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
        var bestIndex = Int.MAX_VALUE
        var bestLength = 0
        for (plain in nfcTerms) {
            val hit = text.indexOf(plain, startIndex = startIndex, ignoreCase = true)
            if (hit >= 0 && (hit < bestIndex || (hit == bestIndex && plain.length > bestLength))) {
                bestIndex = hit
                bestLength = plain.length
            }
        }
        return if (bestIndex == Int.MAX_VALUE) null else HitMatch(bestIndex, bestLength)
    }
    val mapped = normalizeWithIndexMap(text)
    val nfcStartIndex =
        mapped.origStart.indexOfFirst { it >= startIndex }.let { idx ->
            if (idx < 0) mapped.nfc.length else idx
        }
    var bestOrigStart = Int.MAX_VALUE
    var bestOrigLen = 0
    for (plain in nfcTerms) {
        val nfcHit = mapped.nfc.indexOf(plain, startIndex = nfcStartIndex, ignoreCase = true)
        if (nfcHit >= 0 && nfcHit + plain.length - 1 < mapped.origEnd.size) {
            val origStart = mapped.origStart[nfcHit]
            val origEnd = mapped.origEnd[nfcHit + plain.length - 1]
            val origLen = (origEnd - origStart).coerceAtLeast(1)
            if (origStart < bestOrigStart || (origStart == bestOrigStart && origLen > bestOrigLen)) {
                bestOrigStart = origStart
                bestOrigLen = origLen
            }
        }
    }
    return if (bestOrigStart == Int.MAX_VALUE) null else HitMatch(bestOrigStart, bestOrigLen)
}

private fun findWindowStart(
    raw: String,
    firstNonWs: Int,
    hitIndex: Int,
    backBudget: Int,
): Int {
    var i = hitIndex
    var count = 0
    var inWs = false
    while (i > firstNonWs && count < backBudget) {
        i--
        if (raw[i].isWhitespace()) {
            if (!inWs) {
                inWs = true
                count++
            }
        } else {
            inWs = false
            count++
        }
    }
    return i
}

private data class CollapsedWindow(
    val text: String,
    val trackedIndex: Int,
    val hasMore: Boolean,
)

private fun isAtLineStartAfterIndent(
    raw: String,
    pos: Int,
): Boolean {
    var i = pos - 1
    while (i >= 0) {
        val c = raw[i]
        if (c == '\n' || c == '\r') return true
        if (c != ' ' && c != '\t') return false
        i--
    }
    return true
}

private fun headingMarkerLength(
    raw: String,
    pos: Int,
): Int {
    if (raw[pos] != '#' || !isAtLineStartAfterIndent(raw, pos)) return 0
    var hashes = 0
    while (pos + hashes < raw.length && hashes < 7 && raw[pos + hashes] == '#') {
        hashes++
    }
    if (hashes !in 1..6) return 0
    val after = pos + hashes
    return if (after == raw.length || raw[after] == ' ' || raw[after] == '\t') hashes else 0
}

private fun collapseForward(
    raw: String,
    start: Int,
    maxCollapsed: Int,
    trackIndex: Int = -1,
    stripMarkdown: Boolean = true,
): CollapsedWindow {
    val out = StringBuilder(maxCollapsed.coerceAtMost((raw.length - start).coerceAtLeast(0)))
    var i = start
    while (i < raw.length && raw[i].isWhitespace()) i++
    var pendingSpace = false
    var tracked = -1
    var stoppedEarly = false
    while (i < raw.length) {
        if (i >= trackIndex && trackIndex >= 0 && tracked < 0) {
            if (pendingSpace && out.isNotEmpty()) {
                if (out.length + 1 >= maxCollapsed) {
                    tracked = out.length
                    stoppedEarly = true
                    break
                }
                out.append(' ')
                pendingSpace = false
            }
            tracked = out.length
        }
        val c = raw[i]
        if (stripMarkdown) {
            if (c == '`') {
                i++
                continue
            }
            if ((c == '*' || c == '_') && i + 1 < raw.length && raw[i + 1] == c) {
                i += 2
                continue
            }
            val hashes = headingMarkerLength(raw, i)
            if (hashes > 0) {
                i += hashes
                continue
            }
        }
        if (c.isWhitespace()) {
            pendingSpace = true
        } else {
            if (out.length >= maxCollapsed) {
                stoppedEarly = true
                break
            }
            if (pendingSpace && out.isNotEmpty()) {
                if (out.length + 1 >= maxCollapsed) {
                    stoppedEarly = true
                    break
                }
                out.append(' ')
            }
            pendingSpace = false
            out.append(c)
        }
        i++
    }
    val hasMore =
        if (!stoppedEarly) {
            false
        } else {
            var k = i
            var found = false
            while (k < raw.length) {
                val c = raw[k]
                if (stripMarkdown) {
                    if (c == '`') {
                        k++
                        continue
                    }
                    if ((c == '*' || c == '_') && k + 1 < raw.length && raw[k + 1] == c) {
                        k += 2
                        continue
                    }
                    val hashes = headingMarkerLength(raw, k)
                    if (hashes > 0) {
                        k += hashes
                        continue
                    }
                }
                if (!c.isWhitespace()) {
                    found = true
                    break
                }
                k++
            }
            found
        }
    return CollapsedWindow(out.toString(), tracked, hasMore)
}

private fun hasVisibleContentBetween(
    raw: String,
    from: Int,
    to: Int,
): Boolean {
    var i = from
    while (i < to && i < raw.length) {
        val c = raw[i]
        if (c == '`') {
            i++
            continue
        }
        if ((c == '*' || c == '_') && i + 1 < to && raw[i + 1] == c) {
            i += 2
            continue
        }
        val hashes = headingMarkerLength(raw, i)
        if (hashes > 0) {
            i += hashes
            continue
        }
        if (!c.isWhitespace()) return true
        i++
    }
    return false
}

private fun snapStartToWordBoundary(
    text: String,
    start: Int,
    maxStart: Int,
): Int {
    if (start <= 0 || start >= text.length) return start
    if (text[start].isWhitespace() || text[start - 1].isWhitespace()) {
        var s = start
        while (s < maxStart && s < text.length && text[s].isWhitespace()) s++
        return s
    }
    var i = start
    while (i < maxStart && i < text.length && !text[i].isWhitespace()) i++
    if (i >= maxStart || i >= text.length) return start
    while (i < maxStart && i < text.length && text[i].isWhitespace()) i++
    return if (i < maxStart) i else start
}

private fun snapEndToWordBoundary(
    text: String,
    start: Int,
    end: Int,
    minEnd: Int,
): Int {
    if (end >= text.length || end <= start) return end
    if (text[end].isWhitespace() || text[end - 1].isWhitespace()) return end
    var i = end - 1
    val floor = minEnd.coerceAtLeast(start + 1)
    while (i > floor && !text[i].isWhitespace()) i--
    return if (i > floor && text[i].isWhitespace()) i else end
}

private fun trimToCodePointBoundaries(
    text: String,
    rawStart: Int,
    rawEnd: Int,
): Pair<Int, Int> {
    var start = rawStart.coerceIn(0, text.length)
    var end = rawEnd.coerceIn(start, text.length)
    if (start > 0 && start < text.length && text[start].isLowSurrogate() && text[start - 1].isHighSurrogate()) {
        start++
    }
    if (end > start && end < text.length && text[end].isLowSurrogate() && text[end - 1].isHighSurrogate()) {
        end--
    }
    return start to end
}

internal fun extractSearchSnippetPlain(
    rawContent: String,
    plainTerms: List<String>,
    maxChars: Int = 80,
): String {
    if (maxChars <= 0) return ""
    var firstNonWs = 0
    while (firstNonWs < rawContent.length && rawContent[firstNonWs].isWhitespace()) firstNonWs++
    if (firstNonWs >= rawContent.length) return ""
    val hit = firstTermMatch(rawContent, plainTerms, startIndex = firstNonWs)
    if (hit == null) {
        val raw = collapseForward(rawContent, firstNonWs, maxChars, stripMarkdown = true).text
        val (_, safeEnd) = trimToCodePointBoundaries(raw, 0, raw.length)
        return raw.substring(0, safeEnd)
    }
    val windowStart = findWindowStart(rawContent, firstNonWs, hit.index, backBudget = maxChars)
    val hasLeadingContent = hasVisibleContentBetween(rawContent, firstNonWs, windowStart)
    val doubleBudget = if (maxChars > Int.MAX_VALUE / 2) Int.MAX_VALUE else maxChars * 2
    val (collapsed, hitInCollapsed, hasMoreAfterCollapse) =
        collapseForward(
            rawContent,
            windowStart,
            maxCollapsed = doubleBudget,
            trackIndex = hit.index,
            stripMarkdown = true,
        )
    if (!hasLeadingContent && collapsed.length <= maxChars && !hasMoreAfterCollapse) return collapsed
    if (!hasLeadingContent && (hitInCollapsed < 0 || hitInCollapsed + maxChars / 2 < maxChars)) {
        val rawEnd = maxChars.coerceAtMost(collapsed.length)
        var (_, end) = trimToCodePointBoundaries(collapsed, 0, rawEnd)
        val truncatedEnd = end < collapsed.length || hasMoreAfterCollapse
        if (truncatedEnd && end < collapsed.length) {
            val minEnd = if (hitInCollapsed >= 0) hitInCollapsed + hit.length else 1
            end = snapEndToWordBoundary(collapsed, 0, end, minEnd = minEnd)
            end = trimToCodePointBoundaries(collapsed, 0, end).second
        }
        val core = collapsed.substring(0, end).trimEnd()
        return if (truncatedEnd && core.isNotEmpty()) "$core…" else core
    }
    val rawStart =
        if (hitInCollapsed < 0) {
            0
        } else {
            (hitInCollapsed - maxChars / 3).coerceIn(0, (collapsed.length - maxChars).coerceAtLeast(0))
        }
    val rawEnd = (rawStart + maxChars).coerceAtMost(collapsed.length)
    var (start, end) = trimToCodePointBoundaries(collapsed, rawStart, rawEnd)
    val truncatedStart = hasLeadingContent || start > 0
    val truncatedEnd = end < collapsed.length || hasMoreAfterCollapse
    if (start > 0) {
        val maxStart = if (hitInCollapsed >= 0) hitInCollapsed.coerceAtLeast(start) else end
        start = snapStartToWordBoundary(collapsed, start, maxStart)
    }
    if (end < collapsed.length) {
        val minEnd = if (hitInCollapsed >= 0) (hitInCollapsed + hit.length).coerceAtLeast(start + 1) else start + 1
        end = snapEndToWordBoundary(collapsed, start, end, minEnd)
    }
    val (safeStart, safeEnd) = trimToCodePointBoundaries(collapsed, start, end)
    val core = collapsed.substring(safeStart, safeEnd).trim()
    if (core.isEmpty()) return ""
    return buildString {
        if (truncatedStart) append('…')
        append(core)
        if (truncatedEnd) append('…')
    }
}

/**
 * Returns sorted, non-overlapping, merged inclusive [IntRange]s for case-insensitive occurrences of
 * [terms] inside [text], suitable for Compose UI match highlighting.
 */
internal fun findSearchMatchRanges(
    text: String,
    terms: List<String>,
): List<IntRange> {
    if (text.isEmpty() || terms.isEmpty()) return emptyList()
    val nfcTerms = terms.map(::normalizeSearchNfc).filter { it.isNotEmpty() }
    if (nfcTerms.isEmpty()) return emptyList()
    val raw = mutableListOf<IntRange>()
    if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
        for (term in nfcTerms) {
            var start = 0
            while (start <= text.length - term.length) {
                val hit = text.indexOf(term, startIndex = start, ignoreCase = true)
                if (hit < 0) break
                raw += hit until (hit + term.length)
                start = hit + term.length
            }
        }
    } else {
        val mapped = normalizeWithIndexMap(text)
        for (term in nfcTerms) {
            var start = 0
            while (start <= mapped.nfc.length - term.length) {
                val hit = mapped.nfc.indexOf(term, startIndex = start, ignoreCase = true)
                if (hit < 0) break
                val endIdx = hit + term.length - 1
                if (endIdx < mapped.origEnd.size) {
                    val origStart = mapped.origStart[hit]
                    val origEnd = mapped.origEnd[endIdx]
                    if (origEnd > origStart) {
                        raw += origStart until origEnd
                    }
                }
                start = hit + term.length
            }
        }
    }
    if (raw.isEmpty()) return emptyList()
    raw.sortWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
    val merged = ArrayList<IntRange>(raw.size)
    var current = raw[0]
    for (i in 1 until raw.size) {
        val next = raw[i]
        if (next.first <= current.last + 1) {
            if (next.last > current.last) {
                current = current.first..next.last
            }
        } else {
            merged += current
            current = next
        }
    }
    merged += current
    return merged
}
