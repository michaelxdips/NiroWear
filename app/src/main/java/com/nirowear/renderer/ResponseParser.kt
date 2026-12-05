package com.nirowear.renderer

import org.commonmark.Extension
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.CustomNode
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser
import org.commonmark.parser.beta.InlineContentParser
import org.commonmark.parser.beta.InlineContentParserFactory
import org.commonmark.parser.beta.ParsedInline

/** Raw Markdown remains authoritative. Incomplete trailing syntax stays visible. */
object ResponseParser {
    private class MathInline(
        val source: String,
    ) : CustomNode()

    private val parser =
        Parser
            .builder()
            .extensions(listOf<Extension>(TablesExtension.create(), AutolinkExtension.create()))
            .customInlineContentParserFactory(
                object : InlineContentParserFactory {
                    override fun getTriggerCharacters() = setOf('$', '\\')

                    override fun create() =
                        InlineContentParser { state ->
                            val scanner = state.scanner()
                            val start = scanner.position()
                            val dollar = scanner.next('$')
                            if (!dollar && !scanner.next("\\(")) return@InlineContentParser ParsedInline.none()
                            if (dollar && scanner.peek() == '$') {
                                while (scanner.next('$')) {
                                    // Consume consecutive `$$` literally so glued `a$$x$$b` never pairs the 2nd `$`.
                                }
                                return@InlineContentParser ParsedInline.of(
                                    Text(scanner.getSource(start, scanner.position()).content),
                                    scanner.position(),
                                )
                            }
                            if (dollar && scanner.peek().isWhitespace()) {
                                scanner.setPosition(start)
                                return@InlineContentParser ParsedInline.none()
                            }
                            val contentStart = scanner.position()
                            var scanned = 0
                            while (scanner.hasNext() && scanner.peek() != '\n' && scanned < MAX_INLINE_MATH_SCAN) {
                                val end = scanner.position()
                                val found = if (dollar) scanner.next('$') else scanner.next("\\)")
                                if (found) {
                                    val raw = scanner.getSource(contentStart, end).content
                                    val source = if (dollar) raw else raw.trim()
                                    if (source.isNotBlank() &&
                                        (!dollar || (!raw.last().isWhitespace() && !scanner.peek().isDigit()))
                                    ) {
                                        return@InlineContentParser ParsedInline.of(
                                            MathInline(source),
                                            scanner.position(),
                                        )
                                    }
                                    break
                                }
                                if (scanner.next('\\')) {
                                    scanned++
                                    if (scanner.hasNext() && scanner.peek() != '\n') {
                                        scanner.next()
                                        scanned++
                                    }
                                } else {
                                    scanner.next()
                                    scanned++
                                }
                            }
                            scanner.setPosition(start)
                            ParsedInline.none()
                        }
                },
            ).build()

    // Hoisted out of the per-line loop: the pattern is constant, so building a Regex for every
    // line of every streamed answer was pure overhead. One instance, reused.
    private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")

    /**
     * A fence OPENER, honouring CommonMark's rule that a backtick fence's info string may not itself
     * contain a backtick.
     *
     * "```npm i``` runs it." is prose, not a fence. Opening one there suppressed display-math extraction
     * for the whole chunk and replayed the following lines as sample text, so a display a few lines
     * later rendered as literal dollars. Tilde fences may carry backticks, so only the backtick form is
     * constrained.
     */
    private fun leadingSpaceCount(s: String): Int {
        var i = 0
        while (i < s.length && s[i] == ' ') i++
        return i
    }

    private fun fenceOpening(line: String): MatchResult? {
        if (!line.contains("```") && !line.contains("~~~")) return null
        return FENCE.find(line)?.takeIf { match ->
            val run = match.groupValues[1]
            run[0] == '~' || !match.groupValues[2].contains('`')
        }
    }

    private fun findFence(line: String): MatchResult? =
        if (line.contains("```") || line.contains("~~~")) FENCE.find(line) else null

    private val DEEP_QUOTE = Regex("^\\s*(?:>\\s*)+")
    private val DELIMITER_CELL = Regex(":?-{1,}:?")

    /**
     * Block-level HTML openers, which CommonMark reads as an HTML block up to the next blank line and
     * which therefore never become a table. Deliberately narrow: a stray "<" in prose must not hide a
     * real table from the overflow scan.
     */
    private val HTML_BLOCK =
        Regex(
            "^ {0,3}(?:<!--|<(?:div|table|pre|script|style|section|details|summary|figure|" +
                "blockquote|ul|ol|dl|p|html|body)\\b)",
            RegexOption.IGNORE_CASE,
        )

    /** Block nesting allowed before the subtree is flattened. Deep enough for real answers. */
    private const val MAX_DEPTH = 24

    /**
     * Recursion cap for inline styling. Much lower than [MAX_DEPTH] because inline nesting is
     * pathological past a handful of levels, and each level costs several stack frames.
     */
    private const val MAX_INLINE_DEPTH = 32

    /** Container depth the Markdown library may build. Beyond this it flattens instead of recursing. */
    private const val MAX_CONTAINER_DEPTH = 48

    /**
     * Deepest list level emitted, in list levels (not marker count).
     *
     * [MAX_DEPTH] bounds the RECURSION, but it still let a 24-level list through, and indentation is
     * the one thing that cannot scale: at DocumentBlock's 16dp per level a watch paragraph is empty
     * by level five. A deeper entry keeps its text and is emitted at this level rather than being
     * dropped, and real answers never reach it.
     */
    private const val MAX_LIST_DEPTH = 4

    /**
     * Collapses container markers beyond [MAX_CONTAINER_DEPTH] in one line.
     *
     * CommonMark recurses once per nesting level while building its tree — before any of our code
     * runs — so 200k '>' characters in a single line overflowed the stack inside the library, and
     * `Parser.Builder` exposes no depth limit to configure. Trimming the source is the only place the
     * bound can be enforced. Past the cap the extra markers are dropped, which loses indentation no
     * real answer uses but keeps the text.
     */
    private fun capContainers(line: String): String {
        if (line.isEmpty()) return line
        when (line[0]) {
            ' ', '>', '-', '*', '+', in '0'..'9' -> Unit
            else -> return line
        }
        var index = 0
        var depth = 0
        while (index < line.length) {
            var cursor = index
            var spaces = 0
            while (cursor < line.length && line[cursor] == ' ' && spaces < 3) {
                cursor++
                spaces++
            }
            if (cursor >= line.length) break
            var end = -1
            var needsSpace = true
            when (line[cursor]) {
                // A blockquote marker is `>` and the following space is optional, so `>>>>>>>>x` is
                // deeply nested nesting and must be counted here.
                '>' -> {
                    end = cursor + 1
                    needsSpace = false
                }

                '-', '*', '+' -> {
                    end = cursor + 1
                }

                in '0'..'9' -> {
                    var digits = cursor
                    while (digits < line.length && line[digits].isDigit() && digits - cursor < 9) digits++
                    if (digits > cursor && digits < line.length &&
                        (line[digits] == '.' || line[digits] == ')')
                    ) {
                        end = digits + 1
                    }
                }
            }
            if (end < 0 || (needsSpace && end < line.length && line[end] != ' ')) break
            depth++
            index = if (end < line.length && line[end] == ' ') end + 1 else end
            if (depth >= MAX_CONTAINER_DEPTH) {
                // Drop the REST of the markers, not just the first 48: leaving them lets the library
                // recurse exactly as far as before (`">".repeat(200_000)` is one marker run with no
                // spaces, so uncontainer cannot split it). Three spaces of indent keeps a fence run
                // that sat behind the markers parseable, which is what the deep-quote fence case
                // needs.
                return "   " + line.substring(index).trimStart('>', '-', '*', '+', ' ', '\t')
            }
        }
        return line
    }

    /**
     * Drops list/blockquote markers so a fenced block nested in a container still hides math.
     *
     * Scanned by hand rather than with `^(?:...(?: |$))+`. That regex recursed once per marker, so
     * roughly 700 quote markers in one line — a few hundred bytes of model output — threw
     * `StackOverflowError` and took the app down. A loop cannot overflow.
     */
    private fun uncontainer(line: String): String {
        if (line.isEmpty()) return line
        var index = 0
        while (true) {
            var cursor = index
            // Up to three leading spaces belong to the container marker, not to the content.
            var spaces = 0
            while (cursor < line.length && line[cursor] == ' ' && spaces < 3) {
                cursor++
                spaces++
            }
            if (cursor >= line.length) return if (index == 0) line else line.substring(index)

            var end = -1
            when (line[cursor]) {
                '>', '-', '*', '+' -> {
                    end = cursor + 1
                }

                in '0'..'9' -> {
                    var digits = cursor
                    while (digits < line.length && line[digits].isDigit() && digits - cursor < 9) digits++
                    if (digits > cursor && digits < line.length &&
                        (line[digits] == '.' || line[digits] == ')')
                    ) {
                        end = digits + 1
                    }
                }
            }
            // A marker only counts when followed by a space or the end of the line.
            if (end < 0 || (end < line.length && line[end] != ' ')) {
                return if (index == 0) line else line.substring(index)
            }
            index = if (end < line.length) end + 1 else line.length
            if (index >= line.length) return ""
        }
    }

    /** First unescaped occurrence of a closing token at or after [from]. */
    private fun closingIndex(
        line: String,
        token: String,
        from: Int,
    ): Int {
        var index = from
        while (index <= line.length - token.length) {
            if (line.startsWith(token, index)) {
                var slashes = 0
                var back = index - 1
                while (back >= 0 && line[back] == '\\') {
                    slashes++
                    back--
                }
                if (slashes % 2 == 0) return index
            }
            index++
        }
        return -1
    }

    /** Splits a GFM table row on unescaped pipes, ignoring the outer pipes. */
    private fun splitTableRow(line: String): List<String> {
        var row = line.trim()
        if (row.startsWith("|")) row = row.substring(1)
        if (row.endsWith("|")) {
            var backslashes = 0
            var i = row.length - 2
            while (i >= 0 && row[i] == '\\') {
                backslashes++
                i--
            }
            if (backslashes % 2 == 0) row = row.substring(0, row.length - 1)
        }
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var index = 0
        while (index < row.length) {
            val char = row[index]
            if (char == '\\' && index + 1 < row.length && row[index + 1] == '|') {
                cell.append('|')
                index += 2
            } else if (char == '|') {
                cells += cell.toString()
                cell.clear()
                index++
            } else {
                cell.append(char)
                index++
            }
        }
        cells += cell.toString()
        return cells
    }

    /**
     * A GFM table row. A `$$` inside one is CELL TEXT, not a display opener: extracting it mid-row
     * flushed "| " as a paragraph, clamped the row to one blank cell, and left the rest of the row as
     * a stray "| y |" paragraph under the formula. The cell keeps its dollars and renders as inline
     * math — degraded, but the table survives, and no content is dropped.
     *
     * ponytail: two pipes is a heuristic; a prose line carrying two pipes would also keep its dollars
     * inline. Lossless, so the ceiling is display quality only.
     */
    private fun isTableRow(line: String): Boolean {
        if (line.indexOf('|') < 0) return false
        val start = leadingSpaceCount(line)
        if (start < line.length && line[start] == '|') return true
        return line.count { it == '|' } >= 2
    }

    /**
     * Container identity of a line, used to decide whether two lines belong to the same table.
     *
     * A prefix comparison is wrong for list items: the header carries a `1. ` marker while its
     * continuation rows carry only spaces — and may sit DEEPER than the item's content column while
     * still being the same item. Comparing prefixes said "different container", the scan skipped the
     * region, so a row whose extra cell the renderer clamps vanished with no notice (measured with
     * "1. | a | b |" over rows indented four, which CommonMark does not read as a code block).
     *
     * So the key is STRUCTURAL: quote depth plus the enclosing list's content column, where a line
     * that opens an item and a line indented at least to that column are the same container. Quote
     * markers stay distinct from list markers: the library does not join a quoted header to an
     * unquoted delimiter, and treating them as equal queued a phantom count.
     */
    private fun containerKey(
        raw: String,
        listIndent: Int,
    ): String {
        val content = uncontainer(raw)
        val prefixLen = raw.length - content.length
        var quoteDepth = 0
        for (k in 0 until prefixLen) {
            if (raw[k] == '>') quoteDepth++
        }
        val indent = leadingSpaceCount(content)
        val inItem = listIndent > 0 && (content.length != raw.length || indent >= listIndent)
        return quoteDepth.toString() + ":" + if (inItem) listIndent else indent
    }

    /**
     * Columns of content indent a list marker introduces on this line, or null when the line is not a
     * list item. Used only to measure indentation relative to the enclosing item.
     *
     * [maxLeading] is 3 at top level, where a marker indented four or more columns is an INDENTED CODE
     * BLOCK, but unbounded once we are already inside a list item: a depth-four bullet sits at six
     * columns and three-plus-one spaces is exactly where the cap used to give up, so it returned null,
     * `listContentIndent` stayed at the depth-two value, and the same line's `$$…$$` measured as
     * four-column-indented code — display math inside a deep list was never extracted at all.
     */
    private fun listMarkerContentIndent(
        line: String,
        maxLeading: Int = 3,
    ): Int? {
        var i = 0
        var spaces = 0
        while (i < line.length && line[i] == ' ' && spaces < maxLeading) {
            i++
            spaces++
        }
        if (i >= line.length) return null
        if (line[i] == '-' || line[i] == '*' || line[i] == '+') {
            val end = i + 1
            return if (end < line.length && line[end] == ' ') end + 1 else null
        }
        if (line[i].isDigit()) {
            var digits = i
            while (digits < line.length && line[digits].isDigit() && digits - i < 9) digits++
            if (digits > i && digits < line.length && (line[digits] == '.' || line[digits] == ')') &&
                digits + 1 < line.length && line[digits + 1] == ' '
            ) {
                return digits + 2
            }
        }
        return null
    }

    private fun isDelimiterRow(line: String): Boolean {
        val cells = splitTableRow(line)
        return cells.isNotEmpty() &&
            cells.all { cell -> cell.trim().matches(DELIMITER_CELL) }
    }

    /**
     * Cells the GFM parser will silently drop: body rows wider than the header are clamped to the
     * header width by the library, so count the overflow here and report it explicitly instead.
     * One entry per table region, in document order — which means this scan must see exactly the
     * tables the parser sees:
     *
     * - fence state is tracked, so a table-shaped sample inside a code block (which produces no
     *   TableBlock) no longer queues a count that the NEXT real table then reports;
     * - the header and its delimiter row must carry the SAME container prefix. Stripping them
     *   independently counted regions the parser never builds (a quoted header over an unquoted
     *   delimiter is not a table), which shifted the queue by one: a table that really clamped cells
     *   reported nothing while a clean table claimed to have hidden some.
     */
    private fun scanTableOverflow(markdown: String): ArrayDeque<Int> {
        val dropped = ArrayDeque<Int>()
        if (markdown.indexOf('|') < 0) return dropped
        val lines = markdown.split('\n')
        var index = 0
        var fence: Char? = null
        var fenceLength = 0
        var fenceNested = false
        // Mirror of the parser's list tracking: indentation is relative to the enclosing item, so a
        // table indented past an item's content indent is a valid list continuation, not the indented
        // code block it looks like at top level.
        var listIndent = 0
        // An HTML block is emitted as ONE Paragraph and never becomes a table, so a table-shaped
        // region inside it queued a count that the next real table then reported as its own clamped
        // cells. CommonMark ends the block at the next blank line.
        var inHtml = false
        while (index < lines.size) {
            val raw = lines[index]
            val line = uncontainer(raw)
            if (inHtml) {
                if (line.isBlank()) inHtml = false
                index++
                continue
            }
            if (line.indexOf('<') >= 0 && HTML_BLOCK.find(line) != null) {
                inHtml = true
                index++
                continue
            }
            val contentLeading = leadingSpaceCount(line)
            if (fence == null) {
                val markerIndent = listMarkerContentIndent(raw, if (listIndent > 0) Int.MAX_VALUE else 3)
                if (markerIndent != null) {
                    listIndent = markerIndent
                } else if (line.isNotBlank() && contentLeading < listIndent) {
                    listIndent = 0
                }
            }
            val view =
                if (listIndent > 0 && contentLeading >= listIndent) line.substring(listIndent) else line
            val rawLeading = leadingSpaceCount(raw)
            val listView = if (listIndent > 0 && rawLeading >= listIndent) raw.substring(listIndent) else raw
            if (fence == null) {
                // OPEN detection tolerates container markers: replayFence leaves them in place when the
                // body was properly marked, so a fence can reach this point as "> ```".
                val opener = fenceOpening(raw) ?: fenceOpening(view)
                if (opener != null) {
                    fence = opener.groupValues[1].first()
                    fenceLength = opener.groupValues[1].length
                    fenceNested = view != raw
                    index++
                    continue
                }
            } else {
                // CLOSE detection mirrors the parser's rule: a top-level fence body is literal, so a
                // content line "> ```" must not close it, while a fence that opened behind a container
                // marker or a list indent closes on the same stripped form it opened with. Close ran on
                // the RAW line only, so a properly marked quoted fence (which the parser replays raw)
                // opened a fence here that never closed: every later table in the chunk queued nothing
                // and a clamped table reported no hidden cells.
                val closer = if (fenceNested) findFence(view) else findFence(raw) ?: findFence(listView)
                if (closer != null) {
                    val run = closer.groupValues[1]
                    if (run.first() == fence && run.length >= fenceLength && closer.groupValues[2].isBlank()) {
                        fence = null
                        fenceNested = false
                    }
                }
                index++
                continue
            }
            if (line.indexOf('|') < 0) {
                index++
                continue
            }
            // Container identity of this line, NOT a character count. A list item's header carries a `1. `
            // marker while its continuation rows carry the resulting spaces instead, so comparing
            // removal lengths said "different container" for a table the library actually builds — the
            // scan skipped it and the overflow queue shifted by one.
            val key = containerKey(raw, listIndent)
            // Four spaces of content indentation starts an INDENTED CODE BLOCK, which CommonMark
            // never turns into a table. Counting it queued a phantom that the next real table then
            // reported, so a clean table claimed hidden cells. Measured RELATIVE to the enclosing list
            // item, because four columns under a bullet are a list continuation and DO become a table.
            val indent = contentLeading
            val relativeIndent = if (listIndent > 0) (indent - listIndent).coerceAtLeast(0) else indent
            val delimiterRaw = if (index + 1 < lines.size) lines[index + 1] else ""
            val delimiter = uncontainer(delimiterRaw)
            val headerCells = splitTableRow(line)
            // GFM also requires the delimiter row to have exactly as many cells as the header; without
            // that check a header over a shorter delimiter row was counted although the library parses
            // it as a paragraph.
            if (relativeIndent >= 4 ||
                headerCells.isEmpty() ||
                containerKey(delimiterRaw, listIndent) != key ||
                !isDelimiterRow(delimiter) ||
                splitTableRow(delimiter).size != headerCells.size
            ) {
                index++
                continue
            }
            val width = headerCells.size
            var total = 0
            index += 2
            while (index < lines.size) {
                val nextRaw = lines[index]
                val nextLine = uncontainer(nextRaw)
                // A row only belongs to this table if it sits in the same container.
                if (containerKey(nextRaw, listIndent) != key) break
                val nextIndent = leadingSpaceCount(nextLine)
                val nextRelative = if (listIndent > 0) (nextIndent - listIndent).coerceAtLeast(0) else nextIndent
                if (nextRelative >= 4) break
                if (fenceOpening(nextRaw) != null || nextLine.indexOf('|') < 0 || isDelimiterRow(nextLine)) break
                total += (splitTableRow(nextLine).size - width).coerceAtLeast(0)
                index++
            }
            dropped.addLast(total)
        }
        return dropped
    }

    /**
     * Zero-allocation fast-path guard for [parse]: returns `true` only when [source] contains a
     * construct that requires the line-by-line pre-scanner (`$$`, `\[`, fenced code, or a line with
     * at least [MAX_CONTAINER_DEPTH] container markers). Clean Markdown prose, headings, lists,
     * quotes, links, and tables skip the `split('\n')` + `StringBuilder` copy completely.
     */
    private fun needsPreScan(source: String): Boolean {
        if (source.indexOf("$$") >= 0 ||
            source.indexOf("\\[") >= 0 ||
            source.indexOf("```") >= 0 ||
            source.indexOf("~~~") >= 0
        ) {
            return true
        }
        var pos = 0
        while (pos < source.length) {
            val ch = source[pos]
            if (ch == ' ' || ch == '>' || ch == '-' || ch == '*' || ch == '+' || ch in '0'..'9') {
                var depth = 0
                var cursor = pos
                while (cursor < source.length && depth < MAX_CONTAINER_DEPTH) {
                    val c = source[cursor]
                    val isContainerChar =
                        c == ' ' || c == '>' || c == '-' || c == '*' ||
                            c == '+' || c == '.' || c == ')' || c in '0'..'9'
                    if (isContainerChar) {
                        if (c == '>' || c == '-' || c == '*' || c == '+' || c == '.' || c == ')') {
                            depth++
                        } else {
                            while (cursor + 1 < source.length && source[cursor + 1] in '0'..'9') cursor++
                            if (c != ' ') depth++
                        }
                        cursor++
                    } else {
                        break
                    }
                }
                if (depth >= MAX_CONTAINER_DEPTH) return true
            }
            val nl = source.indexOf('\n', pos)
            if (nl < 0) break
            pos = nl + 1
        }
        return false
    }

    internal fun normalizeLineEndings(source: String): String {
        if (source.indexOf('\r') < 0) return source
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            val ch = source[i]
            if (ch == '\r') {
                out.append('\n')
                if (i + 1 < source.length && source[i + 1] == '\n') i++
            } else {
                out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    fun parse(
        source: String,
        allowIncompleteDisplayMath: Boolean = true,
    ): List<ContentBlock> = parseNormalized(normalizeLineEndings(source), allowIncompleteDisplayMath)

    private fun parseNormalized(
        normalized: String,
        allowIncompleteDisplayMath: Boolean = true,
    ): List<ContentBlock> {
        if (!needsPreScan(normalized)) {
            val fastBlocks = ArrayList<ContentBlock>()
            appendBlocks(parser.parse(normalized), fastBlocks, scanTableOverflow(normalized))
            return fastBlocks
        }
        val blocks = mutableListOf<ContentBlock>()
        val markdown = StringBuilder()
        var math: StringBuilder? = null
        var closing = ""
        var fence: Char? = null
        var fenceLength = 0
        var fenceNested = false
        // Whether the OPEN fence sat behind a container marker. `fenceNested` is cleared at close,
        // before the run is replayed, so the replay decision needs its own copy.
        var fenceOpenedBehindContainer = false
        var mathPrefix = ""
        // Container prefix (`"> "`, `"- "`) the display math was opened behind, kept for the whole
        // block so continuation lines do not put stray markers into the equation source.
        var mathContainer = ""
        // Content indent of the list item we are inside, 0 when not in a list.
        var listContentIndent = 0
        // Columns to strip from lines that follow a display math opened inside that list item.
        var mathDedent = 0
        // List level the open display sits in; 0 at top level. Only used for left padding.
        var mathDepth = 0
        var pendingMathBefore: String? = null
        var mathOpenedOnCurrentLine = false
        var mathReplayDedent = 0
        val mathRawLines = mutableListOf<String>()

        /**
         * Lines of the currently open fence, fed raw so CommonMark sees the exact bytes.
         * At close, the whole run is replayed stripped if a lazy (unmarked, unindented)
         * content line proved the container markers ornamental; otherwise it replays raw
         * and the library parses the quote/list natively.
         */
        val fenceLines = mutableListOf<String>()

        fun replayFence() {
            // Strip container markers only if the fence sat BEHIND one and a CONTENT line proved them
            // ornamental. A top-level fence has no container to strip: `steps:` is a lazy content line,
            // and letting it vote stripped the list markers out of every marked line of the SAME body —
            // "```\nsteps:\n- build\n```" rendered as "build", i.e. the watch showed different code than
            // the model sent. The fence lines themselves must not vote either: an opening "```yaml" is
            // unmarked and unindented, so it always looked lazy and forced stripping for every top-level
            // fence. A properly container-indented body is still left alone, because its lines are
            // indented or marked.
            val lazy = fenceOpenedBehindContainer && fenceLines.any { !isFenceRun(it) && isLazyFenceContent(it) }
            for (index in fenceLines.indices) {
                val fenceLine = fenceLines[index]
                // A fence-looking line is stripped only at the BOUNDARIES — the opener or closer of a
                // nested fence — never in the middle. Stripping a "> ```" that is part of the code
                // SAMPLE produced a bare "```", which closed the block it belonged to: the sample then
                // rendered as an empty block plus prose, and a following $$ line was torn out as
                // display math. The lazy case still needs the boundary strip, because "> ```" around
                // an unmarked body has to become a plain fence for the library to see.
                val boundary = index == 0 || index == fenceLines.lastIndex
                val replay =
                    when {
                        isFenceRun(fenceLine) && !boundary -> fenceLine
                        lazy -> stripForReplay(fenceLine)
                        else -> fenceLine
                    }
                markdown.appendLine(replay)
            }
            fenceLines.clear()
        }

        fun flush() {
            // An unclosed fence has no close to decide on; replay raw so streaming code
            // stays visible and the library parses any containers natively.
            for (index in fenceLines.indices) markdown.appendLine(fenceLines[index])
            fenceLines.clear()
            val rendered = markdown.toString()
            appendBlocks(parser.parse(rendered), blocks, scanTableOverflow(rendered))
            markdown.clear()
        }

        /**
         * Removes the enclosing list item's content indent from a line that follows display math.
         * Only that indent: anything deeper stays, so a code block nested in the item still reads as
         * code (four relative columns), and a shallower line is untouched.
         */
        fun dedentAfterMath(line: String): String {
            if (mathDedent <= 0) return line
            val leading = line.length - line.trimStart(' ').length
            return if (leading >= mathDedent) line.substring(mathDedent) else line
        }
        for (line in normalized.split('\n')) {
            val bounded = capContainers(line)
            // A display may close mid-line; whatever follows is ordinary content again, so the
            // remainder is rescanned instead of being swallowed into the equation.
            var rest: String? = bounded
            mathOpenedOnCurrentLine = false
            while (rest != null) {
                val open = math
                if (open != null) {
                    // A quoted display's continuation line still carries "> "; strip exactly the
                    // prefix the block was opened behind, so the equation reads "x + y" and not
                    // "> x + y" (which typeset as literal greater-than glyphs).
                    val body =
                        if (mathContainer.isNotEmpty() && rest.startsWith(mathContainer)) {
                            rest.substring(mathContainer.length)
                        } else {
                            rest
                        }
                    val index = closingIndex(body, closing, 0)
                    if (index < 0) {
                        // Every consumed line is newline-terminated so an unfinished display keeps
                        // the exact source after its opening delimiter. Later lines arrive raw, so
                        // the opening line's container prefix must not leak into the equation.
                        if (!allowIncompleteDisplayMath && mathRawLines.isNotEmpty() && !mathOpenedOnCurrentLine) {
                            mathRawLines += rest
                        }
                        mathOpenedOnCurrentLine = false
                        mathPrefix = ""
                        open.append(body).append('\n')
                        rest = null
                    } else {
                        if (!allowIncompleteDisplayMath) {
                            pendingMathBefore?.takeIf { it.isNotBlank() }?.let { markdown.appendLine(it) }
                            pendingMathBefore = null
                            mathRawLines.clear()
                            flush()
                        }
                        open.append(body, 0, index).append('\n')
                        // An EMPTY formula is not content: `$$\n$$` and `\[\]` produced a Math block whose
                        // source was "", which renders as nothing at all — an invisible stop in the
                        // document that a scroll motion has to discover.
                        val closed = open.toString().trim()
                        if (closed.isNotEmpty()) blocks += ContentBlock.Math(closed, true, mathDepth)
                        math = null
                        mathContainer = ""
                        rest = mathPrefix + body.substring(index + closing.length)
                        mathPrefix = ""
                        if (rest.isBlank()) rest = null
                    }
                    continue
                }
                // Tracks an open fence through container markers: `uncontainer` strips them
                // for detection only, the lines themselves buffer raw in `fenceLines`.
                val container = uncontainer(rest)
                val inFence = fence != null
                // Indentation is measured RELATIVE to the enclosing list item — the same rule the
                // display-math test below uses, and it has to run BEFORE fence detection. Anchored on
                // the raw line, a fence indented past the item's content indent was invisible
                // ("    ```" is four columns, which FENCE rejects), yet CommonMark builds that fence:
                // its `$$`/`\[` body lines were then torn out as display math, so the sample rendered
                // as an empty code block, a formula and a stray "```". Any fence inside a nested list
                // hit this.
                val contentLeading = leadingSpaceCount(container)
                if (!inFence) {
                    val markerIndent =
                        listMarkerContentIndent(
                            rest,
                            // Inside a list a marker may sit at any depth; only a top-level marker is
                            // limited to three columns (four is an indented code block there).
                            maxLeading = if (listContentIndent > 0) Int.MAX_VALUE else 3,
                        )
                    if (markerIndent != null) {
                        listContentIndent = markerIndent
                        mathDedent = 0
                    } else if (container.isNotBlank() && contentLeading < listContentIndent) {
                        listContentIndent = 0
                        mathDedent = 0
                    }
                }
                val view =
                    if (listContentIndent > 0 && contentLeading >= listContentIndent) {
                        container.substring(listContentIndent)
                    } else {
                        container
                    }
                // The same strip on the RAW line, quote markers included. Close detection for a
                // top-level fence must see the raw bytes (a body line "> ```" is literal content and
                // must not close the block), but a list-indented fence only closes once its list
                // indentation — not its quotes — has been removed.
                val rawLeading = leadingSpaceCount(rest)
                val listView =
                    if (listContentIndent > 0 && rawLeading >= listContentIndent) {
                        rest.substring(listContentIndent)
                    } else {
                        rest
                    }
                // A hostile `>` run without spaces is not a container uncontainer() strips, so a
                // fence buried behind one was never detected. Only the fence hunt gets this
                // fallback; quote parsing still sees the raw line.
                val fenced =
                    if (fenceOpening(view) == null &&
                        (rest.contains("```") || rest.contains("~~~"))
                    ) {
                        view.replaceFirst(DEEP_QUOTE, "")
                    } else {
                        view
                    }
                // Close detection runs on the STRIPPED line only for a fence opened behind a
                // container, and on the list-relative view otherwise: a top-level fence body is
                // literal, so a content line "> ```" must not close it, while a fence inside a quote
                // or list closes on its marker line even when that line's prefix differs from the
                // opener's ("> - ```" opens, ">   ```" closes).
                //
                // `fenced`, not `container`: a GLUED quote run (">```", ">>```") is not something
                // uncontainer() strips — it needs the DEEP_QUOTE fallback. Using `container` here made
                // a quoted code block open and never close, so the block rendered empty and its body
                // spilled out as prose.
                val fenceBody = if (fenceNested) fenced else listView
                if (fence != null) {
                    findFence(fenceBody)?.let { match ->
                        val run = match.groupValues[1]
                        if (run.first() == fence && run.length >= fenceLength && match.groupValues[2].isBlank()) {
                            fence = null
                            fenceNested = false
                        }
                    }
                } else {
                    fenceOpening(fenced)?.let { match ->
                        val run = match.groupValues[1]
                        fence = run.first()
                        fenceLength = run.length
                        // Nested only when stripping CHANGED the line. Testing DEEP_QUOTE's output
                        // without that check made this true for every fence (replaceFirst returns the
                        // input unchanged when it matches nothing, and FENCE matches that line), so the
                        // raw-line branch was dead code.
                        val deep = view.replaceFirst(DEEP_QUOTE, "")
                        fenceNested = uncontainer(rest) != rest || (deep != view && fenceOpening(deep) != null)
                        fenceOpenedBehindContainer = fenceNested
                    }
                }
                var trimStart = 0
                while (trimStart < container.length && container[trimStart].isWhitespace()) trimStart++
                val relativeIndent =
                    if (listContentIndent > 0) (contentLeading - listContentIndent).coerceAtLeast(0) else contentLeading
                val indented =
                    relativeIndent >= 4 || rest.startsWith('\t') || container.startsWith('\t')
                var opening =
                    when {
                        fence != null -> null
                        indented -> null
                        container.startsWith("\\[", trimStart) -> "\\[" to "\\]"
                        container.startsWith("$$", trimStart) -> "$$" to "$$"
                        else -> null
                    }
                if (opening == null && fence == null && !indented && !isTableRow(container)) {
                    // Mid-line `$$` or `\[` preceded by whitespace opens display math; glued to a word
                    // (`a$$x$$b`) both dollars stay literal, like currency.
                    val midMatch = findMidlineDisplay(container)
                    if (midMatch != null) {
                        var (mid, delimPair) = midMatch
                        val prefix = rest.substring(0, rest.length - container.length)
                        // The prose before the opener belongs to the answer. This used to be thrown
                        // away: "The area is $$A=\pi r^2$$ where r" lost "The area is" entirely,
                        // because flush() only emits what was already buffered and the current line
                        // had not been appended yet.
                        val before = prefix + container.substring(0, mid)
                        // The whole rest of the line is consumed HERE, in one left-to-right pass. It
                        // used to hand the remainder back to the line loop (`rest = …substring(…)`),
                        // which re-sliced the tail and rescanned it for the next opener for every pair:
                        // a line of n pairs copied O(n²) characters. Each character is now copied
                        // once, into the segment it belongs to.
                        closing = delimPair.second
                        mathPrefix = prefix
                        mathContainer = prefix
                        // A mid-line display is TOP-LEVEL prose. Reusing the previous display's level
                        // indented a top-level formula as if it sat inside a list, and a stale dedent
                        // kept stripping the following lines' indentation.
                        mathDepth = 0
                        mathDedent = 0
                        math = null
                        var cursor = mid + delimPair.first.length
                        var pairMid = mid
                        var firstMidlinePair = true
                        var pendingProse = ""
                        while (true) {
                            val close = closingIndex(container, delimPair.second, cursor)
                            if (close < 0) {
                                if (allowIncompleteDisplayMath) {
                                    if (firstMidlinePair) {
                                        if (before.isNotBlank()) markdown.appendLine(before)
                                    } else if (pendingProse.isNotBlank()) {
                                        markdown.appendLine(prefix + pendingProse)
                                    }
                                    // Flush preceding prose before entering multi-line math so block order is preserved,
                                    // and keep the line break when inline tail text starts on the opener line.
                                    flush()
                                } else {
                                    mathReplayDedent = 0
                                    pendingMathBefore =
                                        when {
                                            firstMidlinePair -> before
                                            pendingProse.isNotBlank() -> prefix + pendingProse
                                            pendingProse.isNotEmpty() -> pendingProse
                                            else -> ""
                                        }
                                    mathRawLines.clear()
                                    mathRawLines += container.substring(pairMid)
                                }
                                math =
                                    StringBuilder().apply {
                                        append(container, cursor, container.length)
                                        if (cursor < container.length) append('\n')
                                    }
                                break
                            }
                            if (firstMidlinePair) {
                                if (before.isNotBlank()) markdown.appendLine(before)
                            } else if (pendingProse.isNotBlank()) {
                                markdown.appendLine(prefix + pendingProse)
                            }
                            firstMidlinePair = false
                            pendingProse = ""
                            // Flush first so the buffered prose keeps its place above the formula.
                            flush()
                            val formula = container.substring(cursor, close).trim()
                            // An EMPTY formula is not content (see the block-level branch below).
                            if (formula.isNotEmpty()) blocks += ContentBlock.Math(formula, true, 0)
                            val closeEnd = close + delimPair.second.length
                            val nextMatch = findMidlineDisplay(container, closeEnd)
                            val proseEnd = nextMatch?.first ?: container.length
                            val prose = container.substring(closeEnd, proseEnd)
                            if (nextMatch == null) {
                                // The line prefix is re-attached so prose after a formula inside a quote
                                // stays in that quote, exactly as the replayed remainder did before.
                                if (prose.isNotBlank()) markdown.appendLine(prefix + prose)
                                break
                            }
                            pendingProse = prose
                            delimPair = nextMatch.second
                            closing = delimPair.second
                            pairMid = nextMatch.first
                            cursor = nextMatch.first + delimPair.first.length
                        }
                        rest = null
                        continue
                    }
                }
                if (opening == null) {
                    val fenceOpen = findFence(fenced) != null && fence == null
                    if (inFence || fence != null || fenceOpen) {
                        // A fence run buffers raw; at close the whole run replays stripped
                        // only if a lazy (unmarked, unindented) content line proved the
                        // container markers ornamental. Otherwise it replays raw and the
                        // library parses the quote/list natively.
                        fenceLines.add(rest)
                        if (fence == null) replayFence()
                    } else {
                        // Outside a fence the raw line is fed so quotes and lists survive. After a
                        // display math inside a list item the list's container context is gone
                        // (flush() ends the chunk), so a four-column-indented continuation line is
                        // parsed in a fresh document, where four columns mean an INDENTED CODE BLOCK:
                        // "- a / - b / $$x$$ / tail" rendered `tail` as monospace code. Strip the
                        // item's content indent for as long as that list context is current.
                        markdown.appendLine(dedentAfterMath(rest))
                    }
                    rest = null
                } else {
                    if (allowIncompleteDisplayMath) {
                        flush()
                    } else {
                        mathReplayDedent = mathDedent
                        pendingMathBefore = null
                        mathOpenedOnCurrentLine = true
                        mathRawLines.clear()
                        mathRawLines += rest
                    }
                    closing = opening.second
                    math = StringBuilder()
                    mathPrefix = rest.substring(0, rest.length - container.length)
                    mathContainer = mathPrefix
                    // Remember that this math split the document inside a list, so what follows can be
                    // measured without the item's indent.
                    mathDedent = listContentIndent
                    // A list marker's content indent is 2 columns at the first level, 4 at the second
                    // (a wide ordered marker like "10. " is 4 too, so this is a best-effort level).
                    mathDepth = if (listContentIndent > 0) ((listContentIndent / 2) - 1).coerceIn(0, 4) else 0
                    rest = container.substring(trimStart + opening.first.length)
                }
            }
        }
        if (math != null) {
            if (!allowIncompleteDisplayMath) {
                mathDedent = mathReplayDedent
                val head = pendingMathBefore.orEmpty()
                if (mathRawLines.isNotEmpty()) {
                    markdown.appendLine(dedentAfterMath(head + mathRawLines.first()))
                    for (lineIdx in 1 until mathRawLines.size) {
                        markdown.appendLine(dedentAfterMath(mathRawLines[lineIdx]))
                    }
                } else if (head.isNotBlank()) {
                    markdown.appendLine(dedentAfterMath(head))
                }
                flush()
            } else {
                // Same rule as the closed case: a display that never received a character (a stream
                // stopped right after `$$`) must not leave an invisible block behind.
                val partial = math.toString().trimEnd()
                if (partial.isNotBlank()) blocks += ContentBlock.Math(partial, false, mathDepth)
            }
        } else {
            flush()
        }
        return blocks
    }

    /**
     * Completed-prefix snapshot used by [parseIncremental] to avoid re-parsing closed top-level
     * blocks on every streaming delta while preserving bit-identical output to [parse].
     */
    internal data class IncrementalParseState(
        val prefix: String,
        val prefixBlocks: List<ContentBlock>,
        val forcedStreamingSplit: Boolean = false,
    )

    /** CommonMark Type 1-5 HTML block openers that may span blank lines (`<textarea>`, `<?`, `<!`, etc.). */
    private val INCREMENTAL_HTML_BLOCK =
        Regex(
            "^ {0,3}(?:<!--|<\\?|<!|<(?:textarea|div|table|pre|script|style|section|details|summary|figure|" +
                "blockquote|ul|ol|dl|p|html|body)\\b)",
            RegexOption.IGNORE_CASE,
        )

    private fun isUnescapedAt(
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

    /**
     * Linear-time check for any CommonMark link reference definition (`[label]:`), including
     * multi-line labels and definitions nested inside blockquotes or list items. Only invoked when
     * [text] contains `]:`.
     */
    private fun containsReferenceDef(text: String): Boolean {
        var searchFrom = 0
        while (true) {
            val close = text.indexOf("]:", searchFrom)
            if (close < 0) return false
            searchFrom = close + 2
            if (!isUnescapedAt(text, close)) continue
            val floor = (close - 1000).coerceAtLeast(0)
            var i = close - 1
            var prevWasNewline = false
            var hasNonWs = false
            while (i >= floor) {
                val c = text[i]
                if (c == '\n') {
                    if (prevWasNewline) break
                    prevWasNewline = true
                } else {
                    prevWasNewline = false
                    if (c == ']' && isUnescapedAt(text, i)) break
                    if (c == '[' && isUnescapedAt(text, i)) {
                        if (hasNonWs) {
                            var prefixValid = true
                            var k = i - 1
                            while (k >= 0 && text[k] != '\n') {
                                val p = text[k]
                                if (p != ' ' && p != '\t' && p != '>' && p != '-' && p != '*' &&
                                    p != '+' && p != '.' && p != ')' && p !in '0'..'9'
                                ) {
                                    prefixValid = false
                                    break
                                }
                                k--
                            }
                            if (prefixValid) return true
                        }
                        break
                    }
                    if (!c.isWhitespace()) hasNonWs = true
                }
                i--
            }
        }
    }

    private fun hasBlockSpanningMarker(text: String): Boolean =
        text.contains("$$") ||
            text.contains("\\[") ||
            text.contains("```") ||
            text.contains("~~~") ||
            text.indexOf('<') >= 0

    /**
     * Streaming-aware entrypoint: reuses [previous]'s already-parsed [IncrementalParseState.prefixBlocks]
     * whenever [source] extends [IncrementalParseState.prefix] across a verified non-continuable
     * top-level boundary (`\n\n` or plain column-0 `- <word>` bullet) with no link reference
     * definitions. Always falls back to full [parse] when any ambiguity exists.
     */
    internal fun parseIncremental(
        previous: IncrementalParseState?,
        source: String,
    ): Pair<IncrementalParseState?, List<ContentBlock>> {
        val normalized = normalizeLineEndings(source)
        if (normalized.length < MIN_INCREMENTAL_PREFIX_CHARS) {
            return null to parseNormalized(normalized)
        }
        val base =
            if (previous != null &&
                previous.prefix.isNotEmpty() &&
                normalized.length > previous.prefix.length &&
                normalized.startsWith(previous.prefix) &&
                (previous.forcedStreamingSplit || isSafeIncrementalBoundary(previous.prefix, normalized))
            ) {
                previous
            } else {
                null
            }
        val tail = if (base != null) normalized.substring(base.prefix.length) else normalized
        // `base.prefix` was already verified free of reference definitions and ends with '\n', so a
        // reference definition can only appear in `tail`. If one appears anywhere, re-parse in full.
        if (tail.indexOf("]:") >= 0 && containsReferenceDef(tail)) {
            return null to parseNormalized(normalized)
        }
        val tailCut = findSafePrefixCut(tail)
        if (tailCut >= MIN_INCREMENTAL_ADVANCE_CHARS) {
            val addedPrefix = tail.substring(0, tailCut)
            val rest = tail.substring(tailCut)
            val addedBlocks = parseNormalized(addedPrefix)
            val nextPrefix = if (base != null) base.prefix + addedPrefix else addedPrefix
            val nextBlocks = if (base != null) base.prefixBlocks + addedBlocks else addedBlocks
            return IncrementalParseState(nextPrefix, nextBlocks) to (nextBlocks + parseNormalized(rest))
        }
        if (tail.length > MAX_INCREMENTAL_TAIL_CHARS) {
            val fallbackCut = findStreamingFallbackCut(tail)
            if (fallbackCut >= MIN_INCREMENTAL_ADVANCE_CHARS) {
                val addedPrefix = tail.substring(0, fallbackCut)
                val rest = tail.substring(fallbackCut)
                val addedBlocks = parseNormalized(addedPrefix)
                val nextPrefix = if (base != null) base.prefix + addedPrefix else addedPrefix
                val nextBlocks = if (base != null) base.prefixBlocks + addedBlocks else addedBlocks
                return IncrementalParseState(nextPrefix, nextBlocks, forcedStreamingSplit = true) to
                    (nextBlocks + parseNormalized(rest))
            }
        }
        if (base != null) {
            return base to (base.prefixBlocks + parseNormalized(tail))
        }
        return null to parseNormalized(normalized)
    }

    private fun findStreamingFallbackCut(tail: String): Int {
        val searchEnd = (tail.length - STREAMING_TAIL_KEEP_CHARS).coerceAtLeast(MIN_INCREMENTAL_ADVANCE_CHARS)
        val nl = tail.lastIndexOf('\n', searchEnd)
        if (nl >= MIN_INCREMENTAL_ADVANCE_CHARS) return nl + 1
        val space = tail.lastIndexOf(' ', searchEnd)
        if (space >= MIN_INCREMENTAL_ADVANCE_CHARS) return space + 1
        return searchEnd
    }

    private const val MIN_INCREMENTAL_PREFIX_CHARS = 384
    private const val MIN_INCREMENTAL_ADVANCE_CHARS = 384
    private const val MAX_INCREMENTAL_TAIL_CHARS = 16_384
    private const val STREAMING_TAIL_KEEP_CHARS = 2_048

    private fun isSafeContinuationStart(ch: Char): Boolean =
        ch != '\n' && ch != ' ' && ch != '\t' && ch != '>' && ch != '-' && ch != '*' &&
            ch != '+' && ch != '=' && ch != '|' && ch != '<' && ch !in '0'..'9'

    private fun isTopLevelPlainBulletStart(
        source: String,
        pos: Int,
    ): Boolean =
        pos + 2 < source.length &&
            source[pos] == '-' &&
            source[pos + 1] == ' ' &&
            source[pos + 2].isLetterOrDigit()

    private fun isSafeIncrementalBoundary(
        prefix: String,
        normalized: String,
    ): Boolean {
        val pos = prefix.length
        return if (prefix.endsWith("\n\n")) {
            isSafeContinuationStart(normalized[pos]) || isTopLevelPlainBulletStart(normalized, pos)
        } else {
            isTopLevelPlainBulletStart(normalized, pos)
        }
    }

    /**
     * Returns the character index right after the last top-level block boundary (`\n\n` after a
     * closed paragraph, heading, top-level fence, top-level display math, or top-level table, or a
     * `\n` before a single-line plain `- ` top-level bullet) where CommonMark and [ResponseParser]
     * state are clean and the following line cannot lazily continue or alter preceding blocks.
     */
    private fun findSafePrefixCut(source: String): Int {
        var lineStart = 0
        var lastCut = 0
        var fence: Char? = null
        var fenceLen = 0
        var fenceNested = false
        var mathClosing: String? = null
        var listIndent = 0
        var blockDirty = false
        var seenNonBlankInBlock = false
        var inTopDashBullet = false

        while (lineStart < source.length) {
            val nl = source.indexOf('\n', lineStart)
            val lineEnd = if (nl < 0) source.length else nl
            val raw = source.substring(lineStart, lineEnd)
            val nextStart = if (nl < 0) source.length else nl + 1

            if (mathClosing != null) {
                val closeIdx = closingIndex(raw, mathClosing, 0)
                if (closeIdx >= 0) {
                    val trailing = raw.substring(closeIdx + mathClosing.length)
                    if (trailing.isNotBlank() && hasBlockSpanningMarker(trailing)) {
                        return lastCut
                    }
                    mathClosing = null
                    if (trailing.isNotBlank()) blockDirty = true
                }
                seenNonBlankInBlock = true
                inTopDashBullet = false
            } else if (fence != null) {
                val container = uncontainer(raw)
                val contentLeading = leadingSpaceCount(container)
                val view =
                    if (listIndent > 0 && contentLeading >= listIndent) {
                        container.substring(listIndent)
                    } else {
                        container
                    }
                val rawLeading = leadingSpaceCount(raw)
                val listView = if (listIndent > 0 && rawLeading >= listIndent) raw.substring(listIndent) else raw
                val fenced =
                    if (fenceOpening(view) == null && (raw.contains("```") || raw.contains("~~~"))) {
                        view.replaceFirst(DEEP_QUOTE, "")
                    } else {
                        view
                    }
                val matcherTarget = if (fenceNested) fenced else listView
                findFence(matcherTarget)?.let { match ->
                    val run = match.groupValues[1]
                    if (run.first() == fence && run.length >= fenceLen && match.groupValues[2].isBlank()) {
                        fence = null
                        fenceNested = false
                    }
                }
                seenNonBlankInBlock = true
                inTopDashBullet = false
            } else if (raw.isEmpty()) {
                val canCutAfterBlock = seenNonBlankInBlock && !blockDirty
                blockDirty = false
                seenNonBlankInBlock = false
                inTopDashBullet = false
                if (canCutAfterBlock &&
                    nextStart < source.length &&
                    (isSafeContinuationStart(source[nextStart]) || isTopLevelPlainBulletStart(source, nextStart))
                ) {
                    lastCut = nextStart
                }
            } else if (
                listIndent <= 2 &&
                (!seenNonBlankInBlock || inTopDashBullet) &&
                isTopLevelPlainBulletStart(source, lineStart) &&
                raw.indexOf("$$") < 0 &&
                raw.indexOf("\\[") < 0 &&
                raw.indexOf("```") < 0 &&
                raw.indexOf("~~~") < 0 &&
                raw.indexOf('<') < 0 &&
                raw.indexOf('|') < 0
            ) {
                if (inTopDashBullet) {
                    lastCut = lineStart
                }
                inTopDashBullet = true
                listIndent = 2
                blockDirty = true
                seenNonBlankInBlock = true
            } else {
                inTopDashBullet = false
                seenNonBlankInBlock = true
                val container = uncontainer(raw)
                val leading = leadingSpaceCount(container)
                val markerIndent = listMarkerContentIndent(raw, if (listIndent > 0) Int.MAX_VALUE else 3)
                if (markerIndent != null) {
                    listIndent = markerIndent
                } else if (container.isNotBlank() && leading < listIndent) {
                    listIndent = 0
                }
                val rawLeading = leadingSpaceCount(raw)
                val strippedView =
                    if (listIndent > 0 && leading >= listIndent) {
                        container.substring(listIndent)
                    } else {
                        container
                    }
                val fencedView =
                    if (fenceOpening(strippedView) == null && (raw.contains("```") || raw.contains("~~~"))) {
                        strippedView.replaceFirst(DEEP_QUOTE, "")
                    } else {
                        strippedView
                    }
                val opener = fenceOpening(fencedView)
                if (opener != null) {
                    fence = opener.groupValues[1].first()
                    fenceLen = opener.groupValues[1].length
                    val deep = strippedView.replaceFirst(DEEP_QUOTE, "")
                    fenceNested = uncontainer(raw) != raw || (deep != strippedView && fenceOpening(deep) != null)
                    if (fenceNested || rawLeading >= 4 || raw.startsWith('\t') || listIndent != 0) {
                        blockDirty = true
                    }
                } else if (raw.indexOf('<') >= 0 && INCREMENTAL_HTML_BLOCK.find(container) != null) {
                    // HTML blocks (e.g. <pre>, <textarea>, <!--, <?, <!) can span blank lines, so disable split.
                    return lastCut
                } else {
                    var trim = 0
                    while (trim < container.length && container[trim].isWhitespace()) trim++
                    val relativeIndent =
                        if (listIndent > 0) (leading - listIndent).coerceAtLeast(0) else leading
                    val indented =
                        relativeIndent >= 4 || raw.startsWith('\t') || container.startsWith('\t')
                    val openTok =
                        when {
                            indented -> null
                            container.startsWith("\\[", trim) -> "\\[" to "\\]"
                            container.startsWith("$$", trim) -> "$$" to "$$"
                            else -> null
                        }
                    if (openTok != null) {
                        val topLevelMath =
                            rawLeading == 0 && container == raw && listIndent == 0 && !raw.startsWith('\t')
                        if (!topLevelMath) blockDirty = true
                        val after = container.substring(trim + openTok.first.length)
                        val sameLineClose = closingIndex(after, openTok.second, 0)
                        if (sameLineClose < 0) {
                            mathClosing = openTok.second
                        } else {
                            val trailing = after.substring(sameLineClose + openTok.second.length)
                            if (trailing.isNotBlank() && hasBlockSpanningMarker(trailing)) {
                                return lastCut
                            }
                            if (trailing.isNotBlank()) blockDirty = true
                        }
                    } else if (
                        !indented &&
                        !isTableRow(container) &&
                        (raw.contains("$$") || raw.contains("\\["))
                    ) {
                        val midMatch = findMidlineDisplay(container)
                        if (midMatch != null) {
                            var delimPair = midMatch.second
                            var cursor = midMatch.first + delimPair.first.length
                            while (true) {
                                val close = closingIndex(container, delimPair.second, cursor)
                                if (close < 0) {
                                    mathClosing = delimPair.second
                                    break
                                }
                                val closeEnd = close + delimPair.second.length
                                val nextMatch = findMidlineDisplay(container, closeEnd)
                                if (nextMatch == null) {
                                    if (hasBlockSpanningMarker(container.substring(closeEnd))) {
                                        return lastCut
                                    }
                                    break
                                }
                                delimPair = nextMatch.second
                                cursor = nextMatch.first + delimPair.first.length
                            }
                        }
                        blockDirty = true
                    } else if (
                        rawLeading > 0 ||
                        container != raw ||
                        markerIndent != null ||
                        listIndent != 0 ||
                        raw.startsWith('\t')
                    ) {
                        blockDirty = true
                    }
                }
            }
            if (nl < 0) break
            lineStart = nl + 1
        }
        return lastCut
    }

    /** True when the line carries a fence delimiter run, possibly behind container markers. */
    private fun isFenceRun(line: String): Boolean = line.contains("```") || line.contains("~~~")

    /** A content line that cannot continue a container: unindented, unmarked, non-blank. */
    private fun isLazyFenceContent(line: String): Boolean {
        if (line.isBlank()) return false
        val first = line[0]
        if (first == ' ' || first == '\t') return false
        return uncontainer(line) == line
    }

    /** Strips container markers for a replayed fence line, including `>` runs without spaces. */
    private fun stripForReplay(line: String): String {
        val stripped = uncontainer(line)
        if (fenceOpening(stripped) != null) return stripped
        if (line.contains("```") || line.contains("~~~")) {
            val deep = stripped.replaceFirst(DEEP_QUOTE, "")
            if (fenceOpening(deep) != null) return deep
        }
        return stripped
    }

    /**
     * First `$$` or `\[` preceded by whitespace (mid-line display open) at or after [from], or null.
     * Skips code spans.
     */
    private fun findMidlineDisplay(
        container: String,
        from: Int = 0,
    ): Pair<Int, Pair<String, String>>? {
        if (container.indexOf("$$", from) < 0 && container.indexOf("\\[", from) < 0) return null
        var index = from
        while (index < container.length) {
            if (container[index] == '`') {
                if (!MathSpanScanner.isUnescapedAt(container, index)) {
                    index++
                    continue
                }
                var tickLen = 0
                while (index + tickLen < container.length && container[index + tickLen] == '`') tickLen++
                val closeEnd = MathSpanScanner.findClosingBackticks(container, index + tickLen, tickLen)
                index = if (closeEnd >= 0) closeEnd else index + tickLen
                continue
            }
            val boundaryOk =
                (index > 0 && container[index - 1].isWhitespace()) || (from > 0 && index == from)
            if (boundaryOk &&
                index + 1 < container.length &&
                MathSpanScanner.isUnescapedAt(container, index)
            ) {
                if (container[index] == '$' && container[index + 1] == '$') {
                    return index to ("$$" to "$$")
                }
                if (container[index] == '\\' && container[index + 1] == '[') {
                    return index to ("\\[" to "\\]")
                }
            }
            index++
        }
        return null
    }

    /**
     * Collects the text under a node without recursing per level, so a pathologically nested subtree
     * still yields its content instead of being dropped when the depth cap is hit.
     */
    private fun flattenText(root: Node): String {
        val builder = StringBuilder()
        val pending = ArrayDeque<Node>()
        pending.addLast(root)
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            if (node is Text) builder.append(node.literal)
            if (node is Code) builder.append(node.literal)
            if (node is MathInline) builder.append(node.source)
            // Block nodes carry their text on the node itself and have no Text children, so a code
            // block or HTML block inside a flattened (depth-capped) subtree used to vanish entirely
            // instead of degrading to plain text.
            if (node is FencedCodeBlock) builder.append(node.literal).append(' ')
            if (node is IndentedCodeBlock) builder.append(node.literal).append(' ')
            if (node is HtmlBlock) builder.append(node.literal).append(' ')
            if (node is SoftLineBreak || node is HardLineBreak) builder.append(' ')
            // Children pushed in reverse so removeLast() yields document order; Code and
            // MathInline carry text the old Text-only version silently dropped.
            var child = node.firstChild
            var count = 0
            while (child != null) {
                count++
                child = child.next
            }
            val ordered = arrayOfNulls<Node>(count)
            child = node.firstChild
            var slot = count - 1
            while (child != null) {
                ordered[slot--] = child
                child = child.next
            }
            ordered.forEach { pending.addLast(it!!) }
        }
        return builder.toString().trim()
    }

    private fun appendBlocks(
        node: Node,
        out: MutableList<ContentBlock>,
        dropped: ArrayDeque<Int> = ArrayDeque(),
        depth: Int = 0,
        quoted: Boolean = false,
    ) {
        // Nesting is bounded by the document, so a hostile 2000-level blockquote would recurse until
        // the stack dies. Past this depth the remaining subtree is flattened into one paragraph
        // instead of descending, which keeps the text and stops the crash.
        if (depth > MAX_DEPTH) {
            val text = flattenText(node)
            if (text.isNotBlank()) out += ContentBlock.Paragraph(listOf(InlineContent(text)))
            return
        }
        when (node) {
            is Paragraph -> {
                out +=
                    if (quoted) ContentBlock.Quote(inlines(node)) else ContentBlock.Paragraph(inlines(node))
            }

            is Heading -> {
                out += ContentBlock.Heading(node.level, inlines(node))
            }

            is FencedCodeBlock -> {
                out += ContentBlock.Code(node.info.orEmpty(), node.literal.removeSuffix("\n"))
            }

            is IndentedCodeBlock -> {
                out += ContentBlock.Code("", node.literal.removeSuffix("\n"))
            }

            is ThematicBreak -> {
                out += ContentBlock.Divider
            }

            is BlockQuote -> {
                var child = node.firstChild
                while (child != null) {
                    appendBlocks(child, out, dropped, depth + 1, true)
                    child = child.next
                }
            }

            is BulletList, is OrderedList -> {
                val start = (node as? OrderedList)?.markerStartNumber ?: 1
                var index = 0
                var item = node.firstChild
                while (item != null) {
                    var first = true
                    var child = item.firstChild
                    while (child != null) {
                        if (child is Paragraph) {
                            val marker =
                                if (!first) {
                                    ""
                                } else if (node is OrderedList) {
                                    "${start + index}."
                                } else {
                                    "•"
                                }
                            out += ContentBlock.ListEntry(marker, depth.coerceAtMost(MAX_LIST_DEPTH), inlines(child))
                            first = false
                        } else {
                            // Deliberate: an item whose content is a block rather than a paragraph
                            // (fence, quote, table) emits no marker of its own, so the reader gets no
                            // lone bullet above a code block. Pinned for BOTH the bulleted and the
                            // ordered form by
                            // containerFencesKeepLiteralMathAndDoNotHideFollowingDisplay. An audit
                            // flagged this as a numbering bug; the golden case is the contract, so the
                            // behaviour stays and the reason is recorded here.
                            appendBlocks(child, out, dropped, depth + 1, quoted)
                        }
                        child = child.next
                    }
                    index++
                    item = item.next
                }
            }

            is TableBlock -> {
                val rows = ArrayList<List<List<InlineContent>>>()
                var section = node.firstChild
                while (section != null) {
                    var row = section.firstChild
                    while (row != null) {
                        if (row is TableRow) {
                            val cells = ArrayList<List<InlineContent>>()
                            var cell = row.firstChild
                            while (cell != null) {
                                cells += inlines(cell)
                                cell = cell.next
                            }
                            rows += cells
                        }
                        row = row.next
                    }
                    section = section.next
                }
                val overflow = if (dropped.isNotEmpty()) dropped.removeFirst() else 0
                out += ContentBlock.Table(rows.firstOrNull().orEmpty(), rows.drop(1), overflow)
            }

            is HtmlBlock -> {
                out += ContentBlock.Paragraph(listOf(InlineContent(node.literal)))
            }

            else -> {
                var child = node.firstChild
                while (child != null) {
                    appendBlocks(child, out, dropped, depth, quoted)
                    child = child.next
                }
            }
        }
    }

    /**
     * Inline runs, flattened to styled text.
     *
     * `depth` exists because this function is recursive and had no bound. `appendBlocks` was
     * already capped at [MAX_DEPTH], but a 6 KB run of `*` or `_` nests emphasis thousands deep and
     * blew the stack with `StackOverflowError` — which is an `Error`, not an `Exception`, so nothing
     * in the app caught it and the process died. Verified at a 1 MB stack (the Android worker
     * default): 2000 stars survive, 3000 throw.
     *
     * At the cap the remaining subtree is emitted as plain text rather than dropped, so a
     * pathological answer degrades instead of vanishing or crashing.
     */
    private fun inlines(node: Node): List<InlineContent> {
        val out = ArrayList<InlineContent>(4)
        collectInlines(node, InlineContent(""), 0, out)
        return out
    }

    private fun collectInlines(
        node: Node,
        style: InlineContent,
        depth: Int,
        out: MutableList<InlineContent>,
    ) {
        if (depth >= MAX_INLINE_DEPTH) {
            out += style.copy(text = flattenText(node))
            return
        }
        var child = node.firstChild
        while (child != null) {
            when (child) {
                is Text -> out += style.copy(text = child.literal)
                is MathInline -> out += style.copy(text = child.source, math = true)
                is Code -> out += style.copy(text = child.literal, code = true)
                is StrongEmphasis -> collectInlines(child, style.copy(bold = true), depth + 1, out)
                is Emphasis -> collectInlines(child, style.copy(italic = true), depth + 1, out)
                is Link -> collectInlines(child, style.copy(link = child.destination), depth + 1, out)
                is SoftLineBreak -> out += style.copy(text = " ")
                is HardLineBreak -> out += style.copy(text = "\n")
                is HtmlInline -> out += style.copy(text = child.literal)
                else -> collectInlines(child, style, depth + 1, out)
            }
            child = child.next
        }
    }
}
