package com.nirowear.renderer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeMathRendererTest {
    @Test
    fun parseFailureDoesNotRebuildExecutorAndTimeoutIsNotCachedAsMiss() =
        runBlocking {
            val initialExecutor = NativeMathRenderer.currentExecutorIdentity()

            repeat(10) {
                val outcome =
                    NativeMathRenderer.executeLayoutWithTimeout<String>(timeoutMs = 500L) {
                        null
                    }
                assertSame(NativeMathRenderer.Outcome.Failed, outcome)
                assertTrue(NativeMathRenderer.shouldCacheMiss(outcome))
            }
            assertSame(
                "F44: failed LaTeX parses must never churn layoutExecutor",
                initialExecutor,
                NativeMathRenderer.currentExecutorIdentity(),
            )

            val timedOut =
                NativeMathRenderer.executeLayoutWithTimeout<String>(timeoutMs = 30L) {
                    Thread.sleep(200L)
                    "late"
                }
            assertSame(NativeMathRenderer.Outcome.TimedOut, timedOut)
            assertFalse(
                "F32: transient timeout must not be cached as permanent Miss",
                NativeMathRenderer.shouldCacheMiss(timedOut),
            )
            assertNotSame(
                "True timeout must replace wedged layoutExecutor",
                initialExecutor,
                NativeMathRenderer.currentExecutorIdentity(),
            )
        }

    @Test
    fun normalizesUnsupportedAmsEnvironmentsAndMacrosForJLatexMath() {
        val align = normalizeLatexForJLatexMath("""\begin{align*} a &= b \nonumber \\ c &= d \tag{1} \end{align*}""")
        assertTrue(align.contains("""\begin{align}""") && align.contains("""\end{align}"""))
        assertFalse(align.contains("""\nonumber"""))
        assertTrue(align.contains("""\quad(\text{1})"""))

        val equation = normalizeLatexForJLatexMath("""\begin{equation*} x \coloneqq \bm{y} \notag \end{equation*}""")
        assertTrue(equation.contains("""\begin{gathered}""") && equation.contains("""\end{gathered}"""))
        assertTrue(equation.contains(""":="""))
        assertTrue(equation.contains("""\boldsymbol{y}"""))
        assertFalse(equation.contains("""\\boldsymbol"""))
        assertFalse(equation.contains("""\notag"""))

        val dcases = normalizeLatexForJLatexMath("""\begin{dcases} 1 & x>0 \\ 0 & x\le 0 \end{dcases}""")
        assertTrue(dcases.contains("""\begin{cases}""") && dcases.contains("""\end{cases}"""))

        val flalign = normalizeLatexForJLatexMath("""\begin{flalign*} x &= 1 \end{flalign*}""")
        assertEquals("""\begin{flalign} x &= 1 \end{flalign}""", flalign)
    }

    @Test
    fun normalizesExtendedLlmEnvironmentsMacrosUnicodeAndTextEscapes() {
        // Unicode pass without backslash triggers cleanly:
        val unicodeOnly = normalizeLatexForJLatexMath("q′ = a ⪯ b ≦ c ≧ d ≫ e ∋ x • y ∗ z ∆t Ω ⅔")
        assertTrue(unicodeOnly.contains("q'"))
        assertTrue(unicodeOnly.contains("""\preceq"""))
        assertTrue(unicodeOnly.contains("""\leqq"""))
        assertTrue(unicodeOnly.contains("""\geqq"""))
        assertTrue(unicodeOnly.contains("""\gg"""))
        assertTrue(unicodeOnly.contains("""\ni"""))
        assertTrue(unicodeOnly.contains("""\bullet"""))
        assertTrue(unicodeOnly.contains("""\ast"""))
        assertTrue(unicodeOnly.contains("""\Delta"""))
        assertTrue(unicodeOnly.contains("""\Omega"""))
        assertTrue(unicodeOnly.contains("""\frac{2}{3}"""))

        // Greek + %, &, @, trailing $ inside \text{...} (while keeping inner $x>0$ math intact):
        val textClean =
            normalizeLatexForJLatexMath(
                "\\text{for α and Ω: 50% & user@host if \$x > 0\$ cost$}",
            )
        assertTrue(textClean.contains("\$\\alpha\$"))
        assertTrue(textClean.contains("\$\\Omega\$"))
        assertTrue(textClean.contains("""50\%"""))
        assertTrue(textClean.contains("""\&"""))
        assertTrue(textClean.contains("""user\@host"""))
        assertTrue(textClean.contains("if \$x > 0\$"))
        assertTrue(textClean.contains("""cost\$"""))

        // Missing envs + colspec + linebreak + operator/cancel/delimiter/color/tag macros:
        val envs =
            normalizeLatexForJLatexMath(
                """\begin{rcases} a & b \\[4pt] c & d \end{rcases} + \begin{bsmallmatrix} 1 & 2 \end{bsmallmatrix} + \begin{alignat*}{2} x &= 1 \end{alignat*}""",
            )
        assertTrue(envs.contains("""\left.\begin{array}{l@{\!}l}"""))
        assertTrue(envs.contains("""\end{array}\right\}"""))
        assertFalse(envs.contains("[4pt]"))
        assertTrue(envs.contains("""\left[\begin{smallmatrix}"""))
        assertTrue(envs.contains("""\end{smallmatrix}\right]"""))
        assertTrue(envs.contains("""\begin{align} x &= 1 \end{align}"""))

        val arrayColspec = normalizeLatexForJLatexMath("""\begin{array}{p{2cm}|m{1cm}@{,}c} a & b \end{array}""")
        assertTrue(arrayColspec.contains("""\begin{array}{l|l@{,}c}"""))

        val macros =
            normalizeLatexForJLatexMath(
                """\lvert x \rvert + \operatorname*{arg\,max}_{q} \argmax \cancelto{0}{y} \textcolor{red}{\bm{z}} \tag{a_{1}}""",
            )
        assertTrue(macros.contains("""\vert x \vert"""))
        assertTrue(macros.contains("""\mathop{\mathrm{arg\,max}}\limits"""))
        assertTrue(macros.contains("""\overset{0}{\st{y}}"""))
        assertTrue(macros.contains("""\boldsymbol{z}"""))
        assertFalse(macros.contains("""\textcolor"""))
        assertTrue(macros.contains("""\quad(\text{a\_{1}})"""))

        assertFalse(NativeMathRenderer.shouldCacheMiss(NativeMathRenderer.Outcome.TransientError))
    }

    @Test
    fun mathLineBreakerWrapsLongEquationAndRespectsSkipEnvironments() {
        val longEq = "a_1 + a_2 + a_3 + a_4 + a_5 + a_6 + a_7 = b_1 + b_2 + b_3 + b_4 + b_5 + b_6"
        val wrapped = MathLineBreaker.wrapTopLevelEquation(longEq, maxColsEstimate = 20)
        assertNotNull("Long equation should wrap into aligned lines", wrapped)
        assertTrue(wrapped!!.contains("\\begin{aligned}"))
        assertTrue(wrapped.contains("\\\\"))

        val alreadyAligned = "\\begin{aligned} a + b &= c + d + e + f + g + h \\\\ x &= y \\end{aligned}"
        assertNull("Multi-row / skip environments must not be double-wrapped", MathLineBreaker.wrapTopLevelEquation(alreadyAligned, 12))
    }

    @Test
    fun normalizerHandlesV051UnicodeScriptsTextEscapesAndNewMacros() {
        val out =
            normalizeLatexForJLatexMath(
                "x² + y³ + aₙ + \\coloneq + \\eqcolon + \\xleftrightarrow{f} + \\xlongequal{!} + \\dv{y}{x} + \\pdv{u}{t} + \\text{v_1 #2}",
            )
        assertFalse("Superscript Unicode should normalize", out.contains("²"))
        assertFalse("Subscript Unicode should normalize", out.contains("ₙ"))
        assertTrue("Expected \\text underscore escape", out.contains("v\\_1"))
        assertTrue("Expected \\text hash escape", out.contains("\\#2"))
        assertTrue("Expected \\dv differential normalization", out.contains("\\frac{d"))
        assertTrue("Expected \\pdv partial differential normalization", out.contains("\\partial"))
    }

    @Test
    fun mathLineBreakerRespectsParensNotNegatedRelationsLeftRightAndUnicodeOps() {
        val parenEq = MathLineBreaker.wrapTopLevelEquation("f(a+b+c+d+e+f+g) = h(x+y+z+w)", maxColsEstimate = 16)
        assertNotNull(parenEq)
        val linesParen = parenEq!!.substringAfter("\\begin{aligned}").substringBefore("\\end{aligned}").split("\\\\")
        assertTrue("Break must happen at '=' not inside (a+b...): $parenEq", linesParen[1].trimStart().startsWith("&="))

        val notEq = MathLineBreaker.wrapTopLevelEquation("A+B+C+D \\not= E+F+G+H", maxColsEstimate = 14)
        assertNotNull(notEq)
        val notLines = notEq!!.substringAfter("\\begin{aligned}").substringBefore("\\end{aligned}").split("\\\\")
        assertTrue("Must keep \\not= together: $notEq", notLines[1].trimStart().startsWith("&\\not="))

        val expNeg = MathLineBreaker.wrapTopLevelEquation("e^-x + y + z + w + k = 1 + 2", maxColsEstimate = 10)
        assertNotNull(expNeg)
        assertFalse("Must not break unary minus after '^': $expNeg", expNeg!!.contains("&-x"))

        val unicodeRel = MathLineBreaker.wrapTopLevelEquation("a+b+c+d+e ≤ f+g+h+i+j", maxColsEstimate = 12)
        assertNotNull(unicodeRel)
        assertTrue("Expected aligned break before '≤': $unicodeRel", unicodeRel!!.contains("&≤"))
    }
}
