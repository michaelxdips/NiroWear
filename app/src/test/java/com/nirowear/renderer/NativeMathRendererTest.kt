package com.nirowear.renderer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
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
        assertTrue(macros.contains("""\quad(\text{a_{1}})"""))

        assertFalse(NativeMathRenderer.shouldCacheMiss(NativeMathRenderer.Outcome.TransientError))
    }
}
