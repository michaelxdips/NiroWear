package com.nirowear.chat

import com.nirowear.renderer.ContentBlock
import com.nirowear.renderer.MathSpanScanner
import com.nirowear.renderer.ResponseParser
import org.junit.Assert.assertEquals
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
}
