package com.nirowear.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeSyntaxHighlighterTest {
    @Test
    fun highlightsMultipleLanguagesPreservingExactText() {
        val samples =
            listOf(
                "kotlin" to "val count = 42 // note\nfun hi() = \"ok\"\n",
                "python" to "# comment\ndef solve(x):\n    return x + 3.14\n",
                "json" to "{\"ok\": true, \"n\": 12, \"msg\": \"hi\"}\n",
                "javascript" to "const fn = (a) => /* c */ `v=${'$'}{a}`;\n",
                "bash" to "if [ -n \"\$HOME\" ]; then echo 1; fi # end\n",
                "sql" to "SELECT id, title FROM conversations WHERE pinned = 1;\n",
                "cpp" to "int main() { return 0; } // end\n",
            )
        for ((lang, src) in samples) {
            val annotated = CodeSyntaxHighlighter.highlight(src, lang)
            assertEquals("Text must stay identical for $lang", src, annotated.text)
            assertTrue("Expected at least one highlight span for $lang", annotated.spanStyles.isNotEmpty())
        }
    }

    @Test
    fun plainAndEmptyAndLargeInputsRemainBounded() {
        assertEquals("", CodeSyntaxHighlighter.highlight("", "kotlin").text)
        val plain = "just plain text 123"
        val plainOut = CodeSyntaxHighlighter.highlight(plain, null)
        assertEquals(plain, plainOut.text)
        assertTrue(plainOut.spanStyles.isEmpty())

        val large = "val x = 1 // line\n".repeat(2500)
        val largeOut = CodeSyntaxHighlighter.highlight(large, "kt")
        assertEquals(large.length, largeOut.length)
        assertTrue(largeOut.spanStyles.isNotEmpty())
    }
}
