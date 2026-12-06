package com.nirowear.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the fence/overflow measurements from the 2026-11-06 renderer audit. Every expectation below
 * was measured on the parser before the fix; each case produced a user-visible lie on the watch (a
 * code sample rewritten, a formula torn out of a sample, or a clamped table reported as complete).
 */
class RendererFenceAndOverflowTest {
    private fun text(c: List<InlineContent>) = c.joinToString("") { it.text }

    @Test
    fun quotedFenceDoesNotSwallowTheNextTablesOverflowCount() {
        // The overflow scan opened a fence on a properly marked quoted fence and could never close it
        // (open tolerated the stripped line, close did not), so every later table queued nothing: the
        // third cell vanished with no "… 1 more cell" line.
        val blocks = ResponseParser.parse("> ```\n> code\n> ```\n\n| a | b |\n|---|---|\n| 1 | 2 | 3 |\n")
        assertEquals("code", (blocks[0] as ContentBlock.Code).source)
        val table = blocks.filterIsInstance<ContentBlock.Table>().single()
        assertEquals(listOf("a", "b"), table.headers.map { text(it) })
        assertEquals(1, table.droppedCells)
    }

    @Test
    fun aTopLevelFenceBodyKeepsItsListMarkers() {
        // One unmarked interior line voted "lazy" and the whole body was container-stripped, so a
        // shell/YAML sample rendered as different code than the model sent.
        val blocks = ResponseParser.parse("```\nsteps:\n- build\n- test\n```\n")
        assertEquals("steps:\n- build\n- test", (blocks.single() as ContentBlock.Code).source)
    }

    @Test
    fun aFenceIndentedInsideAListIsStillAFence() {
        // Fence detection was anchored on the raw line (at most three columns), while indentation for
        // the math test is measured relative to the list item. The fence was therefore invisible, its
        // `$$x$$` body line was torn out as display math, and the sample rendered as an empty code
        // block, a formula and a stray "```".
        val blocks = ResponseParser.parse("- a\n  - b\n    ```\n    \$\$x\$\$\n    ```\n")
        assertEquals(listOf(0, 1), blocks.filterIsInstance<ContentBlock.ListEntry>().map { it.depth })
        assertTrue("no display math may be extracted from a fence body", blocks.none { it is ContentBlock.Math })
        assertEquals("\$\$x\$\$", blocks.filterIsInstance<ContentBlock.Code>().single().source)
    }

    @Test
    fun tablesInsideListItemsReportTheirClampedCells() {
        // The scan compared ABSOLUTE indentation, so a table indented past the item's content indent
        // looked like an indented code block, and containerKey clamped the indent to three columns so a
        // four-wide marker never matched its own continuation rows. Both dropped the queue entry: the
        // table was clamped by the library with no notice, and the next table claimed its count.
        val wideMarker = ResponseParser.parse("10. | a | b |\n    |---|---|\n    | 1 | 2 | 3 |\n")
        assertEquals(1, wideMarker.filterIsInstance<ContentBlock.Table>().single().droppedCells)
        val indented = ResponseParser.parse("- a\n\n    | a | b |\n    |---|---|\n    | 1 | 2 | 3 |\n")
        assertEquals(1, indented.filterIsInstance<ContentBlock.Table>().single().droppedCells)
    }

    @Test
    fun displayMathInsideATableRowDoesNotShredTheTable() {
        // Measured: the mid-line `$$` hunt fired inside a row, so the renderer emitted a blank one-cell
        // table, the formula, and a stray "| y |" paragraph — the row's real content destroyed and the
        // clamped-cell count wrong. A row is cell text: the table must survive.
        val blocks = ResponseParser.parse("| a | b |\n|---|---|\n| \$\$x^2\$\$ | y |\n")
        val table = blocks.filterIsInstance<ContentBlock.Table>().single()
        assertEquals(listOf("a", "b"), table.headers.map { text(it) })
        assertEquals(1, table.rows.size)
        assertTrue("no display math may be torn out of a row", blocks.none { it is ContentBlock.Math })
        assertTrue("no row tail may become a paragraph", blocks.none { it is ContentBlock.Paragraph })
        assertTrue("the cell keeps the formula", text(table.rows.single()[0]).contains("x^2"))
    }

    @Test
    fun anHtmlBlockDoesNotQueueAPhantomOverflowCount() {
        // The scan tracked fences but not HTML blocks, while the library builds no table inside one: the
        // phantom count was popped by the next REAL table, which then claimed hidden cells it never had.
        val blocks =
            ResponseParser.parse(
                "<div>\n| a | b |\n|---|---|\n| 1 | 2 | 3 |\n</div>\n\n| H | K |\n|---|---|\n| 1 | 2 |\n",
            )
        assertEquals(
            "the clean table hid nothing",
            0,
            blocks.filterIsInstance<ContentBlock.Table>().single().droppedCells,
        )
    }

    @Test
    fun aProseLineWithBackticksIsNotAFence() {
        // CommonMark forbids a backtick in a backtick fence's info string. Opening a fence there
        // suppressed display-math extraction for the rest of the chunk, so a formula a few lines later
        // rendered as literal dollars inside prose.
        val blocks = ResponseParser.parse("\$\$E=mc^2\$\$\n\n```npm i``` runs it.\n\n\$\$a^2+b^2=c^2\$\$\n")
        assertEquals(
            listOf("E=mc^2", "a^2+b^2=c^2"),
            blocks.filterIsInstance<ContentBlock.Math>().map { it.source },
        )
        assertTrue(blocks.none { it is ContentBlock.Code })
    }

    @Test
    fun aMidlineDisplayAfterAListFormulaIsTopLevel() {
        // The mid-line branch reused the previous display's list level and dedent, so a top-level
        // formula was indented as if it were inside the list and the lines after it kept losing their
        // indent.
        val blocks =
            ResponseParser.parse("- a\n  - b\n\n    \$\$x\$\$\nArea: \$\$A=\\pi r^2\$\$\n")
        val mid = blocks.filterIsInstance<ContentBlock.Math>().first { it.source == "A=\\pi r^2" }
        assertEquals("a mid-line display is top-level prose", 0, mid.depth)
    }

    @Test
    fun aListTableIndentedDeeperThanItsMarkerStillReportsClampedCells() {
        // Measured: the header's `1. ` masked to three columns while its rows were indented four, so
        // the keys differed, the scan skipped the region and the row's extra cell was dropped with no
        // "… 1 more cell" line. Four columns under a three-wide marker is still the same list item
        // (only marker-width + 4 starts an indented code block), and the library does build the table.
        for (source in
            listOf(
                "1. | a | b |\n    |---|---|\n    | 1 | 2 | 3 |\n",
                "- | a | b |\n   |---|---|\n   | 1 | 2 | 3 |\n",
            )) {
            assertEquals(source, 1, ResponseParser.parse(source).filterIsInstance<ContentBlock.Table>().single().droppedCells)
        }
    }

    @Test
    fun aQuoteHeaderOverAListDelimiterIsNotATable() {
        // containerKey masked quote markers to spaces, so a quoted header and a list delimiter compared
        // equal: the scan queued a count for a table the library never builds, and the real table after
        // it reported zero hidden cells.
        val blocks =
            ResponseParser.parse("> | a | b |\n- |---|---|\n\n| x | y |\n|---|---|\n| 1 | 2 | 3 |\n")
        assertTrue("no table may be built from a quote header over a list delimiter", blocks.size >= 3)
        assertEquals(1, blocks.filterIsInstance<ContentBlock.Table>().single().droppedCells)
    }

    @Test
    fun tableCellDisplayMathAndCurrencyAndCjkBoundariesParseCleanly() {
        val tableBlocks =
            ResponseParser.parse("| Formula | Bracket |\n|---|---|\n| \$\$x^2\$\$ | \\[y^2\\] |\n")
        val table = tableBlocks.filterIsInstance<ContentBlock.Table>().single()
        val cell0 = table.rows.single()[0]
        val cell1 = table.rows.single()[1]
        assertTrue("Expected $$ formula inside table cell to render as math", cell0.any { it.math && it.text == "x^2" })
        assertTrue("Expected bracket formula inside table cell to render as math", cell1.any { it.math && it.text == "y^2" })

        val currencyBlocks = ResponseParser.parse("Price \$100 (\$x\$)")
        val currencyParagraph = currencyBlocks.single() as ContentBlock.Paragraph
        assertEquals(listOf(InlineContent("Price \$100 ("), InlineContent("x", math = true), InlineContent(")")), currencyParagraph.content)

        val cjkBlocks = ResponseParser.parse("Formula:\\[x^2\\]\n\n公式：\$\$E=mc^2\$\$")
        val maths = cjkBlocks.filterIsInstance<ContentBlock.Math>().map { it.source }
        assertEquals(listOf("x^2", "E=mc^2"), maths)

        val quotedList = ResponseParser.parse("> - quoted bullet\n")
        val entry = quotedList.filterIsInstance<ContentBlock.ListEntry>().single()
        assertTrue("Quoted list item must preserve quoted = true", entry.quoted)
    }

    @Test
    fun largeFenceAndTableExceeding16KbPreserveStreamingFallbackParity() {
        val largeFence =
            buildString {
                append("```kotlin\n")
                repeat(450) { idx ->
                    append("val lineNumber$idx = ${idx * 2} // filler text to push past 16384 bytes safely\n")
                }
                append("```\n\nTrailing prose after huge fence.\n")
            }
        assertTrue(largeFence.length > 16_384)
        val (midFenceState, _) = ResponseParser.parseIncremental(null, largeFence.substring(0, 17_500))
        assertTrue("Expected non-null fallback state for >16 KB fence", midFenceState != null)
        val (_, finalFenceBlocks) = ResponseParser.parseIncremental(midFenceState, largeFence)
        val codeBlocks = finalFenceBlocks.filterIsInstance<ContentBlock.Code>()
        assertTrue("Expected split code blocks after >16 KB fence", codeBlocks.size >= 2)
        assertTrue(codeBlocks.all { it.language == "kotlin" })
        val allCodeText = codeBlocks.joinToString("\n") { it.source }
        for (idx in 0 until 450) {
            assertTrue("Missing val lineNumber$idx in split code output", allCodeText.contains("lineNumber$idx"))
        }
        val fenceParagraphs = finalFenceBlocks.filterIsInstance<ContentBlock.Paragraph>().map { text(it.content) }
        assertTrue("No raw fence backticks may leak into prose", fenceParagraphs.none { it.contains("```") })
        assertTrue(fenceParagraphs.any { it.contains("Trailing prose after huge fence.") })

        val largeTable =
            buildString {
                append("| State | Symbol | Transition |\n|---|---|---|\n")
                repeat(350) { idx ->
                    append("| q$idx | sym_$idx | delta(q$idx, a) -> q${idx + 1} extra padding column data |\n")
                }
                append("\nAfter large table.\n")
            }
        assertTrue(largeTable.length > 16_384)
        val (midTableState, _) = ResponseParser.parseIncremental(null, largeTable.substring(0, 17_500))
        assertTrue("Expected non-null fallback state for >16 KB table", midTableState != null)
        val (_, finalTableBlocks) = ResponseParser.parseIncremental(midTableState, largeTable)
        val tables = finalTableBlocks.filterIsInstance<ContentBlock.Table>()
        assertTrue("Expected split tables after >16 KB table", tables.size >= 2)
        assertTrue(tables.all { it.headers.map(::text) == listOf("State", "Symbol", "Transition") })
        val allRowsFirstCol = tables.flatMap { it.rows }.map { text(it[0]) }.toSet()
        for (idx in 0 until 350) {
            assertTrue("Missing table row q$idx", "q$idx" in allRowsFirstCol)
        }
        val tableParagraphs = finalTableBlocks.filterIsInstance<ContentBlock.Paragraph>().map { text(it.content) }
        assertTrue("No raw pipe lines may leak into prose", tableParagraphs.none { it.contains("| q") })
        assertTrue(tableParagraphs.any { it.contains("After large table.") })
    }

    @Test
    fun fencedLatexMathAndBareEnvsAndAutomataPipesAndInlineFollowersParseCleanly() {
        val claudeWatchSample =
            """
            1. Formal Definition

            ```latex
            M = (Q, \Sigma, \Gamma, \delta, q_0, Z_0, F)
            ```

            ```latex
            \delta(q, x) = \begin{cases}
            (q_1, a, R) & q = q_0,\ x = a \\
            (q_{rej}, x, R) & \text{otherwise}
            \end{cases}
            ```

            ```latex
            \documentclass{article}
            \begin{document}Hello ${'$'}x${'$'} \end{document}
            ```

            ```latex
            The energy is ${'$'}E = mc^2${'$'} in prose.
            ```
            """.trimIndent()
        val parsed = ResponseParser.parse(claudeWatchSample)
        val maths = parsed.filterIsInstance<ContentBlock.Math>()
        val codes = parsed.filterIsInstance<ContentBlock.Code>()
        assertEquals("Both pure-math ```latex blocks must promote to Math", 2, maths.size)
        assertTrue(maths[0].source.contains("M = (Q, \\Sigma"))
        assertTrue(maths[1].source.contains("\\begin{cases}"))
        assertEquals("Document snippet and prose-with-inline-$ latex fence must remain Code", 2, codes.size)

        // Automata set cardinality |Q| inside inline math must NOT trip isTableRow:
        val pipeSwallowGuard =
            """
            Because $|Q| < \infty$, we have $$
            \begin{cases} 1 & x > 0 \\ 0 & x \le 0 \end{cases}
            $$
            Next paragraph intact.
            """.trimIndent()
        val pipeBlocks = ResponseParser.parse(pipeSwallowGuard)
        assertTrue(pipeBlocks.any { it is ContentBlock.Math && it.source.contains("\\begin{cases}") })
        assertTrue(
            "Next paragraph must never be swallowed",
            pipeBlocks.filterIsInstance<ContentBlock.Paragraph>().any { text(it.content).contains("Next paragraph intact.") },
        )

        // Inline followers ($n$th, $0$s, $q_0$nya) and negative limit $0^-$ must all parse cleanly:
        val inlineSeq = ResponseParser.parse("Check \$n\$th, \$0\$s and \$1\$s, \$q_0\$nya, as x -> \$0^-\$ with \$100 (\$x\$).")
        val p = inlineSeq.filterIsInstance<ContentBlock.Paragraph>().single()
        val mathTerms = p.content.filter { it.math }.map { it.text }
        assertEquals(listOf("n", "0", "1", "q_0", "0^-", "x"), mathTerms)

        // Bare \begin{cases} and \begin{align*} without $$ wrappers:
        val bareDoc = "Definition:\n\\begin{align*}\nx &= 1 \\\\\ny &= 2\n\\end{align*}\nDone."
        val bareParsed = ResponseParser.parse(bareDoc)
        val bareMath = bareParsed.filterIsInstance<ContentBlock.Math>().single()
        assertTrue(bareMath.source.startsWith("\\begin{align*}") && bareMath.source.endsWith("\\end{align*}"))

        // Inline math containing \begin{bmatrix} stays intact inline:
        val inlineMatrix = ResponseParser.parse("Single \$\\begin{bmatrix}a\\\\b\\end{bmatrix}\$ done.")
        val inlineMatrixSpans = (inlineMatrix.single() as ContentBlock.Paragraph).content.filter { it.math }
        assertEquals(1, inlineMatrixSpans.size)

        // Leading minus sign inside list display math must survive:
        val listMinus = ResponseParser.parse("- \$\$\n- x^2 + 1\n\$\$")
        assertEquals("- x^2 + 1", listMinus.filterIsInstance<ContentBlock.Math>().single().source)
    }
}
