package com.nirowear.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NativeMathTest {
    @Test fun fixtureMathDrawsOnWearRuntime() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val fixture =
                context.assets
                    .open("RENDER_TORTURE_FIXTURE.md")
                    .bufferedReader()
                    .use { it.readText() }
            val blocks = ResponseParser.parse(fixture)
            val inline =
                blocks
                    .filterIsInstance<ContentBlock.Paragraph>()
                    .flatMap { it.content }
                    .filter { it.math }
                    .map { it.text }
            assertTrue("Permanent wide inline coverage", inline.size >= 8)
            val formulas =
                blocks.filterIsInstance<ContentBlock.Math>().map { it.source } + inline +
                    listOf(
                        "E=mc^2",
                        "\\begin{aligned}a&=b+c\\\\d&=e-f\\end{aligned}",
                        "\\sum_{n=1}^{\\infty}\\frac{1}{n^2}=\\frac{\\pi^2}{6}",
                    )
            for (source in formulas) {
                val drawable = NativeMathRenderer.render(source, 36f)
                assertNotNull(source, drawable)
                drawable!!
                val bitmap =
                    Bitmap.createBitmap(
                        drawable.intrinsicWidth,
                        drawable.intrinsicHeight,
                        Bitmap.Config.ARGB_8888,
                    )
                drawable.setBounds(0, 0, bitmap.width, bitmap.height)
                drawable.draw(Canvas(bitmap))
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                assertTrue(source, pixels.any { it != 0 })
                bitmap.recycle()
            }
            assertNull(NativeMathRenderer.render("\\includegraphics{/sdcard/private}", 36f))
            assertNull(NativeMathRenderer.render("\\frac{1", 36f))
        }

    @Test fun realLlmAutomataFuzzyAndNormalizerCorpusDrawsCleanly() =
        runBlocking {
            val corpus =
                listOf(
                    // Exact Claude Turing Machine formulas observed on Watch 2
                    "M = (Q, \\Sigma, \\Gamma, \\delta, q_0, Z_0, F)",
                    "\\delta(q, x) = \\begin{cases}\n(q_1, a, R) & q = q_0,\\ x = a \\\\\n(q_2, b, R) & q = q_1,\\ x = b \\\\\n(q_3, b, R) & q = q_2,\\ x = b \\\\\n(q_4, a, R) & q = q_3,\\ x = a \\\\\n(q_{acc}, B, R) & q = q_4,\\ x = B \\\\\n(q_{rej}, x, R) & \\text{otherwise}\n\\end{cases}",
                    // Long multi-row align* & equation* with tags and \nonumber / \notag
                    "\\begin{align*}\n\\mu_{A \\cup B}(x) &= \\max(\\mu_A(x), \\mu_B(x)) \\nonumber \\\\\n\\mu_{A \\cap B}(x) &= \\min(\\mu_A(x), \\mu_B(x)) \\tag{1} \\\\\n\\mu_{\\bar{A}}(x) &= 1 - \\mu_A(x) \\notag\n\\end{align*}",
                    "\\begin{equation*}\nx \\coloneqq \\bm{W}^T \\phi(z) + b\n\\end{equation*}",
                    // 10-row cases exceeding old 1024px height cap at 36px
                    "\\begin{cases}\n" + (1..10).joinToString(" \\\\\n") { i -> "\\frac{x_$i}{y_$i} & q = q_$i" } + "\n\\end{cases}",
                    // 8x8 fraction matrix
                    "\\begin{bmatrix}" + (1..8).joinToString(" \\\\ ") { (1..8).joinToString(" & ") { "\\frac{1}{2}" } } + "\\end{bmatrix}",
                    // Missing JLaTeXMath envs & macros fixed by normalizer
                    "\\begin{rcases} a & x>0 \\\\ b & x\\le 0 \\end{rcases}",
                    "\\begin{bsmallmatrix} 1 & 0 \\\\ 0 & 1 \\end{bsmallmatrix}",
                    "\\begin{alignat*}{2} x &= 1 &\\quad y &= 2 \\end{alignat*}",
                    "\\lvert q_0 \\rvert + \\operatorname*{arg\\,max}_{a \\in \\Sigma} \\mu(a) + \\cancelto{0}{\\varepsilon}",
                    "\\text{for \u03B1 and 50% & user@host \\$10} \\\\[4pt] \\textcolor{red}{\\mathbfit{v}}",
                    "q′ \\preceq q_1 \\leqq q_2 \\geqq q_3 \\gg q_4 \\in Q \\bullet \\ast",
                )
            for (source in corpus) {
                val drawable = NativeMathRenderer.render(source, 36f)
                assertNotNull("Failed to render real-LLM math: $source", drawable)
                drawable!!
                assertTrue(drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
            }
        }
}
