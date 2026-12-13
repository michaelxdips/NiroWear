package com.nirowear.renderer

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ResponseParserTest {
    private val fixture = File("../fixtures/RENDER_TORTURE_FIXTURE.md").readText()

    @Test fun fixturePreservesSemanticContent() {
        val blocks = ResponseParser.parse(fixture)
        assertTrue(blocks.any { it is ContentBlock.Heading })
        assertTrue(blocks.any { it is ContentBlock.Quote })
        assertEquals(
            6,
            blocks.filterIsInstance<ContentBlock.ListEntry>().count {
                it.content
                    .firstOrNull()
                    ?.text
                    ?.contains("item") ==
                    true ||
                    it.content
                        .firstOrNull()
                        ?.text
                        ?.contains("bullet") == true
            },
        )
        val math = blocks.filterIsInstance<ContentBlock.Math>()
        assertEquals(8, math.size)
        assertTrue(math.all { it.complete })
        assertTrue(math.any { it.source == "\\begin{aligned}a&=b+c\\\\d&=e-f\\end{aligned}" })
        assertTrue(
            blocks
                .filterIsInstance<ContentBlock.Code>()
                .single()
                .source
                .contains("    client.newCall"),
        )
        val tables = blocks.filterIsInstance<ContentBlock.Table>()
        assertEquals(2, tables.size)
        assertEquals(
            listOf(
                "Top",
                "TOP-01",
                "First row remains associated",
                "Top",
                "TOP-02",
                "Every cell survives vertical reading",
            ),
            tables
                .first()
                .rows
                .flatten()
                .map { cell -> cell.joinToString("") { it.text } },
        )
        val table = tables.last()
        assertEquals(4, table.headers.size)
        assertEquals(3, table.rows.size)
        assertTrue(
            blocks.filterIsInstance<ContentBlock.Paragraph>().flatMap { it.content }.any {
                it.link?.startsWith("https://example.com") ==
                    true
            },
        )
    }

    @Test fun everyStreamingPrefixParses() {
        for (end in 0..fixture.length) ResponseParser.parse(fixture.take(end))
        assertFalse((ResponseParser.parse("\\[\\frac{1").single() as ContentBlock.Math).complete)
        assertTrue(ResponseParser.parse("```kotlin\n\\[not math").single() is ContentBlock.Code)
        assertEquals(
            "α العربية 中文",
            (ResponseParser.parse("α العربية 中文").single() as ContentBlock.Paragraph).content.single().text,
        )
    }

    @Test fun formattingAndCodeStayDistinct() {
        val content =
            (
                ResponseParser
                    .parse(
                        "**bold** *italic* `x\$y\$` [link](https://example.com) \$x^2\$",
                    ).single() as ContentBlock.Paragraph
            ).content
        assertTrue(content.any { it.bold && it.text == "bold" })
        assertTrue(content.any { it.italic && it.text == "italic" })
        assertTrue(content.any { it.code && it.text == "x\$y\$" && !it.math })
        assertTrue(content.any { it.math && it.text == "x^2" })
    }

    @Test fun indentedCodeKeepsMathDelimitersAndWhitespace() {
        for (source in listOf("    \\[x^2\\]", "    \$\$x^2\$\$", "\t\\[x^2\\]")) {
            val block = ResponseParser.parse(source).single()
            assertTrue("Indented Markdown code must not become math: $source", block is ContentBlock.Code)
            assertEquals(source.trimStart(), (block as ContentBlock.Code).source)
        }
    }

    @Test fun escapesCurrencyAndParenthesizedMath() {
        val spans =
            (
                ResponseParser
                    .parse(
                        "Cost \\$5 and \\$10. Math \\(x_1\\) and \$\\frac{1}{2}\$.",
                    ).single() as ContentBlock.Paragraph
            ).content
        assertEquals(listOf("x_1", "\\frac{1}{2}"), spans.filter { it.math }.map { it.text })
        val currency = (ResponseParser.parse("Cost \$5 and \$10.").single() as ContentBlock.Paragraph).content
        assertTrue(currency.none { it.math })
        assertEquals("Cost \$5 and \$10.", currency.joinToString("") { it.text })
    }

    @Test fun trailingBackslashDoesNotCrossNewlineIntoInlineMath() {
        val dollarNewline = ResponseParser.parse("\$x \\\ny\$")
        assertTrue(
            dollarNewline.filterIsInstance<ContentBlock.Paragraph>().flatMap { it.content }.none { it.math },
        )
        val parenNewline = ResponseParser.parse("\\(x \\\ny\\)")
        assertTrue(
            parenNewline.filterIsInstance<ContentBlock.Paragraph>().flatMap { it.content }.none { it.math },
        )
    }

    @Test fun spacedParenthesizedMathAndEscapesParseCleanly() {
        val spans =
            (ResponseParser.parse("Evaluate \\( x^2 + \\{1\\} \\) now.").single() as ContentBlock.Paragraph).content
        assertEquals(listOf("x^2 + \\{1\\}"), spans.filter { it.math }.map { it.text })
    }

    @Test fun unclosedMidlineDisplayMathPreservesProseOrderAndNewline() {
        val blocks = ResponseParser.parse("The integral is \$\$\n\\int_0^1 x\\,dx\n\$\$")
        assertTrue("Prose must precede display math: $blocks", blocks[0] is ContentBlock.Paragraph)
        assertTrue("Display math follows prose: $blocks", blocks[1] is ContentBlock.Math)
        assertEquals("\\int_0^1 x\\,dx", (blocks[1] as ContentBlock.Math).source)

        val inlineStart = ResponseParser.parse("Compute \$\$\\alpha\nx\$\$")
        assertEquals("\\alpha\nx", (inlineStart[1] as ContentBlock.Math).source)
    }

    @Test fun codeColonsInsideBracketsDoNotDisableIncrementalParse() {
        val prefix = "Summary line " + "word ".repeat(85) + "\n\n"
        val source = prefix + "Map lookup `arr[k]:` stays incremental."
        val (nextState, blocks) = ResponseParser.parseIncremental(null, source)
        assertNotNull("Non-definition ']:' in prose/code must keep incremental caching active", nextState)
        assertEquals(ResponseParser.parse(source), blocks)
    }

    @Test fun trailingEscapedPipeInTableRowIsPreserved() {
        val table =
            ResponseParser
                .parse("| Expr |\n|---|\n| a \\|\n")
                .single() as ContentBlock.Table
        assertEquals("a |", table.rows.single().single().joinToString("") { it.text })
    }

    @Test fun capContainersDoesNotDropFirstTextCharacterOnGluedQuotes() {
        val paragraph = ResponseParser.parse(">".repeat(95) + "hello").single() as ContentBlock.Paragraph
        assertEquals("hello", paragraph.content.joinToString("") { it.text })
    }

    @Test fun midlineDisplayMathSupportsBracketDelimiters() {
        val blocks = ResponseParser.parse("Result: \\[E = mc^2\\]")
        assertEquals(2, blocks.size)
        val para = blocks[0] as ContentBlock.Paragraph
        assertEquals("Result:", para.content.joinToString("") { it.text })
        val math = blocks[1] as ContentBlock.Math
        assertTrue(math.complete)
        assertEquals("E = mc^2", math.source)
    }

    @Test fun tableMathBarsEscapedTildesTaskListsAndUserNewlinesWork() {
        val mathTable =
            ResponseParser
                .parse("| Expr | Norm |\n|---|---|\n| \$|x|\$ | \\(\\|v\\|\\) |\n")
                .single() as ContentBlock.Table
        assertEquals(2, mathTable.headers.size)
        val row = mathTable.rows.single()
        assertEquals(2, row.size)
        assertTrue(row[0].any { it.math && it.text == "|x|" })
        assertTrue(row[1].any { it.math && it.text == "\\|v\\|" })

        val escapedPipeTable =
            ResponseParser
                .parse("| A | B |\n|---|---|\n| foo \\| bar | baz |\n")
                .single() as ContentBlock.Table
        assertEquals(
            listOf("foo | bar", "baz"),
            escapedPipeTable.rows.single().map { it.joinToString("") { s -> s.text }.trim() },
        )

        val escapedTilde = ResponseParser.parse("\\~~not struck~~").single() as ContentBlock.Paragraph
        assertTrue(escapedTilde.content.none { it.strikethrough })
        assertEquals("~~not struck~~", escapedTilde.content.joinToString("") { it.text })

        val taskItem = ResponseParser.parse("- [ ] *done*\n- [x] ~~old~~").filterIsInstance<ContentBlock.ListEntry>()
        assertEquals(2, taskItem.size)
        assertEquals("☐", taskItem[0].marker)
        assertTrue(taskItem[0].content.any { it.italic && it.text == "done" })
        assertEquals("☑", taskItem[1].marker)
        assertTrue(taskItem[1].content.any { it.strikethrough && it.text == "old" })

        val userPara =
            ResponseParser.parse("line1\nline2", preserveSingleNewlines = true).single() as ContentBlock.Paragraph
        assertEquals("line1\nline2", userPara.content.joinToString("") { it.text })
        val assistantPara = ResponseParser.parse("line1\nline2").single() as ContentBlock.Paragraph
        assertEquals("line1 line2", assistantPara.content.joinToString("") { it.text })

        assertNotEquals(InlineContent("x"), InlineContent("x", strikethrough = true))
    }
}
