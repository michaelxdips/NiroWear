package com.nirowear.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.chat.LatexMacroIndex
import com.nirowear.chat.MathPalette
import com.nirowear.chat.MathPaletteEditor
import com.nirowear.chat.NiroBoardController
import com.nirowear.chat.ShorthandOutcome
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

    private fun sampleForCatalogInsert(raw: String): String {
        val normalized =
            when (raw) {
                "^" -> return "x^2"
                "_" -> return "x_n"
                "^\\circ" -> return "90^\\circ"
                "\\begin{pmatrix} & \\\\ & \\end{pmatrix}" -> "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}"
                "\\begin{bmatrix} & \\\\ & \\end{bmatrix}" -> "\\begin{bmatrix} a & b \\\\ c & d \\end{bmatrix}"
                "\\begin{vmatrix} & \\\\ & \\end{vmatrix}" -> "\\begin{vmatrix} a & b \\\\ c & d \\end{vmatrix}"
                "\\begin{matrix} & \\\\ & \\end{matrix}" -> "\\begin{matrix} a & b \\\\ c & d \\end{matrix}"
                "\\begin{cases} & \\\\ & \\end{cases}" -> "\\begin{cases} a & x>0 \\\\ b & x\\le 0 \\end{cases}"
                "\\begin{aligned} &= \\\\ &= \\end{aligned}" -> "\\begin{aligned} a &= b \\\\ c &= d \\end{aligned}"
                "\\begin{align} &= \\\\ &= \\end{align}" -> "\\begin{align} a &= b \\\\ c &= d \\end{align}"
                "\\begin{gather} \\\\ \\end{gather}" -> "\\begin{gather} a \\\\ b \\end{gather}"
                "\\left|\\right|" -> "\\left|X\\right|"
                "\\left\\|\\right\\|" -> "\\left\\|X\\right\\|"
                "\\langle \\rangle" -> "\\langle X \\rangle"
                "\\lfloor \\rfloor" -> "\\lfloor X \\rfloor"
                "\\lceil \\rceil" -> "\\lceil X \\rceil"
                else -> raw
            }
        val plugged =
            normalized
                .replace("[]", "[3]")
                .replace("{}", "{X}")
        return if (plugged.startsWith("^{") || plugged.startsWith("_{")) {
            "x$plugged"
        } else {
            plugged
        }
    }

    @Test fun entireMathCatalogMacrosAndShorthandsRenderInJLatexMath() =
        runBlocking {
            val targets = linkedMapOf<String, String>()

            for (key in MathPalette.allKeysWithSecondaries) {
                targets["catalog:${key.id}"] = sampleForCatalogInsert(key.insert)
            }
            for ((ch, key) in NiroBoardController.mathSecondaryByChar) {
                targets["alphaSec:$ch:${key.id}"] = sampleForCatalogInsert(key.insert)
            }
            for (entry in LatexMacroIndex.entries) {
                targets["macro:${entry.command}"] = sampleForCatalogInsert(entry.insert)
            }

            val shorthandTriggers =
                listOf(
                    "...",
                    "->",
                    "<-",
                    "=>",
                    "<=",
                    ">=",
                    "!=",
                    "+-",
                    "-+",
                    "~=",
                    "~~",
                    "===",
                    "=/=",
                    "|-",
                    "|=",
                    "<<",
                    ">>",
                )
            for (trigger in shorthandTriggers) {
                val base = "\$a ${trigger.dropLast(1)}"
                val state = TextFieldValue("$base\$", TextRange(base.length))
                val outcome = MathPaletteEditor.insertRawWithShorthand(state, trigger.last().toString())
                assertTrue("Expected shorthand expansion for $trigger", outcome is ShorthandOutcome.Expanded)
                val expanded = outcome as ShorthandOutcome.Expanded
                targets["shorthand:$trigger"] = sampleForCatalogInsert(expanded.replacement.trim())
            }
            for (seq in listOf("<->", "<=>", "|->")) {
                var cur = TextFieldValue("\$a \$", TextRange(3))
                for (ch in seq) {
                    cur = MathPaletteEditor.insertRawWithShorthand(cur, ch.toString()).result
                }
                val inner = cur.text.removePrefix("\$").removeSuffix("\$").trim()
                targets["shorthandSeq:$seq"] = sampleForCatalogInsert(inner)
            }

            assertTrue("Expected non-trivial catalog sweep", targets.size >= 140)
            val failures = mutableListOf<String>()
            for ((name, source) in targets) {
                val result = runCatching { NativeMathRenderer.renderPreview(source, 24f) }
                result.exceptionOrNull()?.let { ex ->
                    failures += "$name ($source) threw ${ex::class.simpleName}: ${ex.message}"
                    return@let
                }
                val drawable = result.getOrNull()
                if (drawable == null) {
                    failures += "$name ($source) returned null Drawable"
                } else if (drawable.intrinsicWidth <= 0 || drawable.intrinsicHeight <= 0) {
                    failures +=
                        "$name ($source) invalid size ${drawable.intrinsicWidth}x${drawable.intrinsicHeight}"
                }
            }
            assertTrue("Catalog render failures:\n${failures.joinToString("\n")}", failures.isEmpty())
        }

    @Test fun v051NormalizedMacrosAndMathLineBreakerDrawCleanly() =
        runBlocking {
            val corpus =
                listOf(
                    "a \\coloneq b \\eqcolon c",
                    "A \\xleftrightarrow{f} B \\xlongequal{!} C",
                    "\\dv{y}{x} + \\pdv{u}{t}",
                    "x² + y³ + z⁴ + a₀ + b₁ + cₙ",
                    "\\text{a_1 & #2}",
                )
            for (source in corpus) {
                val drawable = NativeMathRenderer.render(source, 36f)
                assertNotNull("Failed to render v0.5.1 normalized math: $source", drawable)
                drawable!!
                assertTrue(drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
            }

            // Long flat sum wrapped via MathLineBreaker under a constrained watch width.
            val longSum =
                "a_1 + a_2 + a_3 + a_4 + a_5 + a_6 + a_7 + a_8 = b_1 + b_2 + b_3 + b_4 + b_5 + b_6"
            val unwrapped = NativeMathRenderer.render(longSum, 36f, maxWidthPx = 0)
            val wrapped = NativeMathRenderer.render(longSum, 36f, maxWidthPx = 300)
            assertNotNull("Unwrapped long sum must render", unwrapped)
            assertNotNull("Wrapped long sum must render", wrapped)
            assertTrue(
                "Wrapped multi-line formula should be taller than single-line (${wrapped!!.intrinsicHeight} vs ${unwrapped!!.intrinsicHeight})",
                wrapped.intrinsicHeight > unwrapped.intrinsicHeight,
            )
            assertTrue(
                "Wrapped multi-line formula should be narrower than single-line (${wrapped.intrinsicWidth} vs ${unwrapped.intrinsicWidth})",
                wrapped.intrinsicWidth < unwrapped.intrinsicWidth,
            )
        }
}
