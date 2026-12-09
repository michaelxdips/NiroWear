package com.nirowear.chat

import com.nirowear.renderer.ContentBlock
import com.nirowear.renderer.MAX_INLINE_MATH_SCAN
import com.nirowear.renderer.MathDelimKind
import com.nirowear.renderer.MathSpanScanner
import com.nirowear.renderer.ResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathSpanAgreementTest {
    @Test
    fun paletteAndReaderAgreeOnD1ThroughD12Cases() {
        val cases =
            listOf(
                // D1: opening `$` followed by whitespace
                "\$ x\$ y",
                // D2: closing `$` preceded by whitespace
                "\$x \$ y",
                // D3: closing `$` followed by digit
                "\$x\$5",
                // D4: re-pairing after rejected pair
                "\$a\$1 \$b\$ c",
                // D5: unclosed `$`
                "costs \$5",
                // D6: currency pair
                "costs \$5 and \$10",
                // D7: 512-char inline cap
                "\$" + "a".repeat(600) + "\$",
                // D8: blank `\(...\)`
                "\\( \\) y",
                // D9: empty `$$`
                "\$\$",
                // D10: inline `$` across newline
                "\$x\ny\$",
                // D11: glued `\[...\]`
                "a\\[x\\]b",
                // D12: glued `$$...$$`
                "a\$\$x\$\$b",
                // Escapes, inline code, and valid spans
                "Cost \\\$5 and \\\$10; \$x\$ then \\(y\\), `\$z\$`.",
                "use `\$x` in bash and \$y\$",
                "\$x + y\$",
                "\\(a + b\\)",
                "\$\$x^2 + 1\$\$",
                "\\[\\frac{1}{2}\\]",
                // #9: CommonMark backtick runs & escaped backticks around mid-line display math.
                "`` \$\$x\$\$ ``",
                "it's ` not code \$\$x\$\$",
                "\\` \$\$x\$\$",
                // #17: adjacent & blank display blocks.
                "\$\$a\$\$\$\$b\$\$",
                "\$\$ \$\$a\$\$",
                // #29: tables, 4-space indented code, tilde fences, CRLF.
                "| a | \$\$x\$\$ |",
                "    \$\$x\$\$",
                "~~~\n\$\$x\$\$\n~~~",
                "hi\r\$\$x\$\$",
                // Automata pipes, inline letter followers, currency vs negative limits, bare env, math/latex fences:
                "Because \$|Q| < \\infty\$, \$\$x^2\$\$",
                "Count \$n\$th, \$0\$s, \$q_0\$nya, \$0^-\$, and Price \$100 (\$x\$).",
                "f(x) = \\begin{cases}\n1 & x>0 \\\\\n0 & x\\le 0\n\\end{cases}",
                "```math\nE = mc^2\n```",
                "```latex\nM = (Q, \\Sigma, \\delta)\n```",
            )

        for (input in cases) {
            val scannerMath =
                MathSpanScanner
                    .scanSpans(input, editingCaret = null)
                    .map { span ->
                        val raw = input.substring(span.innerStart, span.innerEnd)
                        if (span.kind == com.nirowear.renderer.MathDelimKind.INLINE_DOLLAR) raw else raw.trim()
                    }
            val parserBlocks = ResponseParser.parse(input, allowIncompleteDisplayMath = false)
            val parserMath =
                parserBlocks.flatMap { block ->
                    when (block) {
                        is ContentBlock.Paragraph -> block.content.filter { it.math }.map { it.text }
                        is ContentBlock.Math -> listOf(block.source)
                        else -> emptyList()
                    }
                }
            assertEquals("Agreement mismatch on '$input'", parserMath, scannerMath)
        }
    }

    @Test
    fun boundedFuzzMatchesResponseParserInlineRules() {
        val alphabet = listOf("$", "\\", "(", ")", "[", "]", "a", "1", " ", "`", "\n")
        val rng = Random(42)
        repeat(2_000) {
            val len = rng.nextInt(1, 14)
            val candidate = buildString(len) { repeat(len) { append(alphabet[rng.nextInt(alphabet.size)]) } }
            // Exclude CommonMark block-prefix triggers like leading spaces/backtick fences so inline
            // parser and MathSpanScanner evaluate the same paragraph context.
            val line = "p:$candidate"
            val scannerMath =
                MathSpanScanner
                    .scanSpans(line, editingCaret = null)
                    .map { span ->
                        val raw = line.substring(span.innerStart, span.innerEnd)
                        if (span.kind == com.nirowear.renderer.MathDelimKind.INLINE_DOLLAR) raw else raw.trim()
                    }
            val parserBlocks = ResponseParser.parse(line, allowIncompleteDisplayMath = false)
            val parserMath =
                parserBlocks.flatMap { block ->
                    when (block) {
                        is ContentBlock.Paragraph -> block.content.filter { it.math }.map { it.text }
                        is ContentBlock.Math -> listOf(block.source)
                        else -> emptyList()
                    }
                }
            assertEquals("Fuzz mismatch on '$line'", parserMath, scannerMath)
        }
    }

    @Test
    fun scannerEditingEdgeCasesAndIncompleteUserReplayWorkCleanly() {
        // #16: trailing space check never turns a later opener `$x$` into math at caret 13.
        assertEquals(false, MathSpanScanner.isInsideMath("costs \$5 and \$x\$", 13, editingMode = true))
        assertEquals(true, MathSpanScanner.isInsideMath("\$x \$", 3, editingMode = true))

        // #18: isolated empty `$|$` before balanced `$$x$$` stays inline instead of pairing across prose.
        val spansBeforeBalanced = MathSpanScanner.scanSpans("a \$\$ b \$\$x\$\$", editingCaret = 3)
        assertEquals(2, spansBeforeBalanced.size)
        assertEquals(com.nirowear.renderer.MathDelimKind.INLINE_DOLLAR, spansBeforeBalanced[0].kind)
        assertEquals(com.nirowear.renderer.MathDelimKind.DISPLAY_DOLLAR, spansBeforeBalanced[1].kind)

        // #19: unclosed second mid-line display stays attached to its preceding prose on one line.
        val midlineTail = ResponseParser.parse("a \$\$x\$\$ tail \$\$y", allowIncompleteDisplayMath = false)
        assertEquals(3, midlineTail.size)
        assertEquals(ContentBlock.Math("x", complete = true), midlineTail[1])
        assertEquals(ContentBlock.Paragraph(listOf(com.nirowear.renderer.InlineContent("tail \$\$y"))), midlineTail[2])

        val midlineDash = ResponseParser.parse("a \$\$x\$\$ - \$\$y", allowIncompleteDisplayMath = false)
        assertEquals(3, midlineDash.size)
        assertEquals(ContentBlock.Math("x", complete = true), midlineDash[1])
        assertEquals(
            ContentBlock.ListEntry("•", 0, listOf(com.nirowear.renderer.InlineContent("\$\$y"))),
            midlineDash[2],
        )

        val nestedUnclosed =
            ResponseParser.parse(
                "- outer\n  - inner\n    \$\$x\$\$\n    \$\$unclosed",
                allowIncompleteDisplayMath = false,
            )
        assertTrue(nestedUnclosed.none { it is ContentBlock.Code })
        assertTrue(nestedUnclosed.any { it is ContentBlock.Math && it.source == "x" })

        val unclosedBracket = ResponseParser.parse("hello \\[ world", allowIncompleteDisplayMath = false)
        assertTrue(unclosedBracket.none { it is ContentBlock.Math })
        assertEquals(
            "hello [ world",
            (unclosedBracket.single() as ContentBlock.Paragraph).content.joinToString("") { it.text },
        )
    }

    @Test
    fun userMessagesDoNotSwallowUnclosedDisplayMathF37() {
        val unclosedEmpty = ResponseParser.parse("\$\$", allowIncompleteDisplayMath = false)
        assertEquals(listOf(ContentBlock.Paragraph(listOf(com.nirowear.renderer.InlineContent("\$\$")))), unclosedEmpty)

        val unclosedStart = ResponseParser.parse("\$\$hello world", allowIncompleteDisplayMath = false)
        assertTrue(unclosedStart.none { it is ContentBlock.Math })
        assertEquals("\$\$hello world", (unclosedStart.single() as ContentBlock.Paragraph).content.joinToString("") { it.text })

        val unclosedMid = ResponseParser.parse("hello \$\$ world", allowIncompleteDisplayMath = false)
        assertTrue(unclosedMid.none { it is ContentBlock.Math })
        assertEquals("hello \$\$ world", (unclosedMid.single() as ContentBlock.Paragraph).content.joinToString("") { it.text })

        val unclosedTrailing = ResponseParser.parse("hello \$\$", allowIncompleteDisplayMath = false)
        assertTrue(unclosedTrailing.none { it is ContentBlock.Math })
        assertEquals("hello \$\$", (unclosedTrailing.single() as ContentBlock.Paragraph).content.joinToString("") { it.text })

        // Closed display math in user messages still renders as Math.
        val closed = ResponseParser.parse("hello \$\$x^2\$\$", allowIncompleteDisplayMath = false)
        assertEquals(2, closed.size)
        assertTrue(closed[0] is ContentBlock.Paragraph)
        assertEquals(ContentBlock.Math("x^2", complete = true), closed[1])
    }

    @Test
    fun scannerFixesTrailingLeadingSpaceTableRefreshCapsAndQuotedFences() {
        // 1. trailingSpaceOk + validCloseFollower
        assertTrue(MathSpanScanner.scanSpans("\$5 \$10", editingCaret = null).isEmpty())
        assertTrue(MathSpanScanner.scanSpans("\$5 \$10", editingCaret = 3).isEmpty())
        assertTrue(MathSpanScanner.scanSpans("\$x \$1", editingCaret = null).isEmpty())
        assertTrue(MathSpanScanner.scanSpans("\$x \$1", editingCaret = 3).isEmpty())
        assertTrue(MathSpanScanner.scanSpans("\$x \$y", editingCaret = 3).isEmpty())

        assertFalse(MathSpanScanner.isInsideMath("\$x \$ ", 3, editingMode = false))
        assertTrue(MathSpanScanner.isInsideMath("\$x \$ ", 3, editingMode = true))
        assertFalse(MathSpanScanner.isInsideMath("(\$x \$)", 4, editingMode = false))
        assertTrue(MathSpanScanner.isInsideMath("(\$x \$)", 4, editingMode = true))

        // 2. Leading space during editing `$ |$` vs completed `$ x$` prose
        assertFalse(MathSpanScanner.isInsideMath("\$ \$", 2, editingMode = false))
        assertTrue(MathSpanScanner.isInsideMath("\$ \$", 2, editingMode = true))
        assertFalse(MathSpanScanner.isInsideMath("\$ x\$", 2, editingMode = false))
        assertTrue(MathSpanScanner.isInsideMath("\$ x\$", 2, editingMode = true))
        assertTrue(MathSpanScanner.isInsideMath("\$ x\$", 3, editingMode = true))
        assertTrue(MathSpanScanner.scanSpans("\$ x\$ y", editingCaret = null).isEmpty())

        // 3. inTableRow recomputed cleanly after multi-line inline backticks and multiline math
        val backtickIntoTable = "`a\n| b` \$\$x\$\$"
        val btTableSpans = MathSpanScanner.scanSpans(backtickIntoTable, editingCaret = null)
        assertEquals(1, btTableSpans.size)
        assertEquals(MathDelimKind.PAREN, btTableSpans[0].kind)
        assertEquals("x", backtickIntoTable.substring(btTableSpans[0].innerStart, btTableSpans[0].innerEnd))

        val tableBacktickOut = "| a | `b\nprose` \$\$x\$\$"
        val btProseSpans = MathSpanScanner.scanSpans(tableBacktickOut, editingCaret = null)
        assertEquals(1, btProseSpans.size)
        assertEquals(MathDelimKind.DISPLAY_DOLLAR, btProseSpans[0].kind)

        val multilineMathIntoTable = "\$\$\ny\n\$\$ | a | \$\$x\$\$ |"
        val mmTableSpans = MathSpanScanner.scanSpans(multilineMathIntoTable, editingCaret = null)
        assertEquals(2, mmTableSpans.size)
        assertEquals(MathDelimKind.DISPLAY_DOLLAR, mmTableSpans[0].kind)
        assertEquals(MathDelimKind.PAREN, mmTableSpans[1].kind)

        val multilineMathIntoProse = "| a |\n\$\$\ny\n\$\$ \$\$x\$\$"
        val mmProseSpans = MathSpanScanner.scanSpans(multilineMathIntoProse, editingCaret = null)
        assertEquals(2, mmProseSpans.size)
        assertEquals(MathDelimKind.DISPLAY_DOLLAR, mmProseSpans[0].kind)
        assertEquals(MathDelimKind.DISPLAY_DOLLAR, mmProseSpans[1].kind)

        // 4. Table-row \[...\] and $$...$$ MAX_INLINE_MATH_SCAN limit + activeEmpty
        val emptyTableDollar = "| \$\$\$\$ |"
        assertTrue(MathSpanScanner.scanSpans(emptyTableDollar, editingCaret = null).isEmpty())
        val activeTableDollar = MathSpanScanner.scanSpans(emptyTableDollar, editingCaret = 4)
        assertEquals(1, activeTableDollar.size)
        assertEquals(MathDelimKind.PAREN, activeTableDollar[0].kind)
        assertEquals(4, activeTableDollar[0].innerStart)
        assertEquals(4, activeTableDollar[0].innerEnd)

        val emptyTableBracket = "| \\[\\] |"
        assertTrue(MathSpanScanner.scanSpans(emptyTableBracket, editingCaret = null).isEmpty())
        val activeTableBracket = MathSpanScanner.scanSpans(emptyTableBracket, editingCaret = 4)
        assertEquals(1, activeTableBracket.size)
        assertEquals(MathDelimKind.PAREN, activeTableBracket[0].kind)
        assertEquals(4, activeTableBracket[0].innerStart)
        assertEquals(4, activeTableBracket[0].innerEnd)

        val overLimitDollar = "| \$\$" + "a".repeat(MAX_INLINE_MATH_SCAN) + "\$\$ |"
        assertTrue(MathSpanScanner.scanSpans(overLimitDollar, editingCaret = null).isEmpty())
        val overLimitBracket = "| \\[" + "a".repeat(MAX_INLINE_MATH_SCAN) + "\\] |"
        assertTrue(MathSpanScanner.scanSpans(overLimitBracket, editingCaret = null).isEmpty())
        val withinLimitDollar = "| \$\$" + "a".repeat(MAX_INLINE_MATH_SCAN - 1) + "\$\$ |"
        assertEquals(1, MathSpanScanner.scanSpans(withinLimitDollar, editingCaret = null).size)

        // 5. Quote `>` prefix stripping before code fence matching + top-level fence NOT closed by `> ``` `
        val quotedFence = "> ```\n> \$not_math\$\n> ```\n\$real\$"
        val quotedSpans = MathSpanScanner.scanSpans(quotedFence, editingCaret = null)
        assertEquals(listOf("real"), quotedSpans.map { quotedFence.substring(it.innerStart, it.innerEnd) })
        val quotedBlocks = ResponseParser.parse(quotedFence, allowIncompleteDisplayMath = false)
        val quotedParserMath =
            quotedBlocks.flatMap { block ->
                when (block) {
                    is ContentBlock.Paragraph -> block.content.filter { it.math }.map { it.text }
                    is ContentBlock.Math -> listOf(block.source)
                    else -> emptyList()
                }
            }
        assertEquals(listOf("real"), quotedParserMath)

        val topLevelFenceWithQuotedMarker = "```\n> ```\n\$still_code\$\n```"
        assertTrue(MathSpanScanner.scanSpans(topLevelFenceWithQuotedMarker, editingCaret = null).isEmpty())
        val topLevelBlocks = ResponseParser.parse(topLevelFenceWithQuotedMarker, allowIncompleteDisplayMath = false)
        assertTrue(topLevelBlocks.none { it is ContentBlock.Math })
        assertTrue(topLevelBlocks.any { it is ContentBlock.Code })

        val quotedMathFence = "> ```math\n> x^2\n> ```"
        val quotedMathSpans = MathSpanScanner.scanSpans(quotedMathFence, editingCaret = null)
        assertEquals(1, quotedMathSpans.size)
        assertEquals(MathDelimKind.FENCED_MATH, quotedMathSpans[0].kind)
        assertEquals(
            "x^2",
            quotedMathFence.substring(quotedMathSpans[0].innerStart, quotedMathSpans[0].innerEnd).trim(),
        )
    }

    @Test
    fun editingCaretFuzzSweepPreservesBoundsNonOverlapAndEditorAgreement() {
        val tokens = listOf("\$", "\$\$", "\\(", "\\)", "\\[", "\\]", "`", ">", "|", "a", "1", " ", "\n")
        val rng = Random(2026)
        repeat(2_000) {
            val count = rng.nextInt(1, 16)
            val text = buildString { repeat(count) { append(tokens[rng.nextInt(tokens.size)]) } }
            val carets =
                if (text.length <= 4) {
                    (0..text.length).toList()
                } else {
                    listOf(0, 1, text.length / 2, text.length - 1, text.length)
                }
            for (caret in carets) {
                val spans = MathSpanScanner.scanSpans(text, editingCaret = caret)
                var prevEnd = 0
                for (span in spans) {
                    assertTrue("outerStart >= prevEnd in '$text' @ $caret", span.outerStart >= prevEnd)
                    assertTrue("outerStart <= innerStart in '$text' @ $caret", span.outerStart <= span.innerStart)
                    assertTrue("innerStart <= innerEnd in '$text' @ $caret", span.innerStart <= span.innerEnd)
                    assertTrue("innerEnd <= outerEnd in '$text' @ $caret", span.innerEnd <= span.outerEnd)
                    assertTrue("outerEnd <= len in '$text' @ $caret", span.outerEnd <= text.length)
                    prevEnd = span.outerEnd
                }
                val active = MathSpanScanner.findActiveSpan(text, caret, editingMode = true)
                assertEquals(active != null, MathSpanScanner.isInsideMath(text, caret, editingMode = true))
                if (active != null) {
                    assertTrue(caret in active.innerStart..active.innerEnd)
                    assertTrue(MathPaletteEditor.isInsideMath(text, caret))
                } else {
                    val fencedBodyActive =
                        spans.any {
                            it.kind == MathDelimKind.FENCED_MATH && caret in it.innerStart until it.outerEnd
                        }
                    if (!fencedBodyActive) {
                        assertFalse(
                            "Editor and scanner disagree on '$text' @ $caret",
                            MathPaletteEditor.isInsideMath(text, caret),
                        )
                        assertNull(MathPaletteEditor.activeMathSpan(text, caret))
                    }
                }
                if (MathPaletteEditor.isInsideMath(text, caret)) {
                    // Editor activeMathSpan should never throw on any valid editing caret
                    MathPaletteEditor.activeMathSpan(text, caret)
                }
            }
        }
    }
}
