package com.nirowear.chat

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nirowear.renderer.MathDelimKind
import com.nirowear.renderer.MathSpan
import com.nirowear.data.MAX_MATH_MRU_STORED
import com.nirowear.data.decodeMathMruIds
import com.nirowear.renderer.MathSpanScanner
import com.nirowear.renderer.NativeMathGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathPaletteTest {
    @Test
    fun everyCatalogKeyPassesNativeMathGuardAndUsesUniqueValidResourceIds() {
        assertTrue(MathPalette.allKeys.isNotEmpty())
        val seenIds = mutableSetOf<String>()
        val seenDescRes = mutableSetOf<Int>()
        for (key in MathPalette.allKeys) {
            assertTrue("missing description resource for ${key.label}", key.descriptionRes != 0)
            assertTrue("duplicate id ${key.id}", seenIds.add(key.id))
            assertTrue("duplicate descriptionRes for ${key.id}", seenDescRes.add(key.descriptionRes))
            assertFalse("avoid \\lvert in ${key.insert}", key.insert.contains("\\lvert"))
            assertFalse("avoid \\rvert in ${key.insert}", key.insert.contains("\\rvert"))
            assertFalse("singleLine composer forbids newline in ${key.insert}", key.insert.contains('\n'))
            if (!key.isRaw) {
                assertTrue(
                    "catalog entry ${key.insert} must pass NativeMathGuard",
                    NativeMathGuard.isSafe(key.insert),
                )
            }
            key.secondary?.let { sec ->
                assertTrue("missing secondary description resource for ${sec.id}", sec.descriptionRes != 0)
                assertFalse("avoid \\lvert in secondary ${sec.insert}", sec.insert.contains("\\lvert"))
                assertFalse("avoid \\rvert in secondary ${sec.insert}", sec.insert.contains("\\rvert"))
                assertFalse("singleLine composer forbids newline in secondary ${sec.insert}", sec.insert.contains('\n'))
                if (!sec.isRaw) {
                    assertTrue(
                        "secondary entry ${sec.insert} must pass NativeMathGuard",
                        NativeMathGuard.isSafe(sec.insert),
                    )
                }
            }
        }
        for ((ch, sec) in NiroBoardController.mathSecondaryByChar) {
            assertTrue("missing math secondary description resource for '$ch'", sec.descriptionRes != 0)
            assertFalse("singleLine composer forbids newline for '$ch'", sec.insert.contains('\n'))
            if (!sec.isRaw) {
                assertTrue(
                    "math secondary entry ${sec.insert} must pass NativeMathGuard",
                    NativeMathGuard.isSafe(sec.insert),
                )
            }
        }
        // F6 + CS/STEM key coverage verification
        val ids = MathPalette.allKeys.map { it.id }.toSet()
        for (required in listOf(
            "lt", "gt", "lbracket", "rbracket", "lbrace", "rbrace", "percent", "bang", "colon", "semicolon", "pipe",
            "star", "varepsilon", "ast", "star_op", "vdash", "models", "setminus",
            "var_x", "var_y", "var_n", "var_a", "var_b",
            "zeta", "eta", "iota", "kappa", "nu", "xi", "chi",
            "cap_gamma", "cap_theta", "cap_lambda", "cap_pi", "cap_phi", "cap_psi",
            "prod", "binom", "bar", "hat", "overline", "cdots", "ldots", "angle", "therefore", "oint",
        )) {
            assertTrue("missing key id=$required", required in ids)
        }
    }

    @Test
    fun hybridInsertUsesUnicodeOutsideMathAndLatexWithSmartSpacingInsideMath() {
        val outsideAlpha = TextFieldValue("Solve ", TextRange(6))
        val insertedAlpha = MathPaletteEditor.insertKey(outsideAlpha, MathKey("α", "\\alpha", 1))
        assertEquals("Solve α", insertedAlpha.text)
        assertEquals(TextRange(7), insertedAlpha.selection)

        val outsideFn = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), MathKey("sin", "\\sin", 1, unicodeInsert = "sin("))
        assertEquals("sin(", outsideFn.text)
        assertEquals(TextRange(4), outsideFn.selection)

        val outsideSet = MathPaletteEditor.insertKey(TextFieldValue("x ∈ ", TextRange(4)), MathKey("ℝ", "\\mathbb{R}", 1, unicodeInsert = "ℝ"))
        assertEquals("x ∈ ℝ", outsideSet.text)
        assertEquals(TextRange(5), outsideSet.selection)

        // Escaped \$ outside math must not be treated as opening math mode.
        val afterEscaped = TextFieldValue("Cost \\$5 and ", TextRange(13))
        val outsidePi = MathPaletteEditor.insertKey(afterEscaped, MathKey("π", "\\pi", 1))
        assertEquals("Cost \\$5 and π", outsidePi.text)
        assertEquals(TextRange(14), outsidePi.selection)

        // Inside math inserts LaTeX command and respects smart spacing between commands and letters.
        val inside = TextFieldValue("Given \$x + \$ end", TextRange(11))
        val insertedBeta = MathPaletteEditor.insertKey(inside, MathKey("β", "\\beta", 1))
        assertEquals("Given \$x + \\beta\$ end", insertedBeta.text)
        assertEquals(TextRange(16), insertedBeta.selection)

        val afterSin = TextFieldValue("\$\\sin\$", TextRange(5))
        val chainedTheta = MathPaletteEditor.insertKey(afterSin, MathKey("θ", "\\theta", 1))
        assertEquals("\$\\sin \\theta\$", chainedTheta.text)
        assertEquals(TextRange(12), chainedTheta.selection)

        val beforeLetter = TextFieldValue("\$x\$", TextRange(1))
        val insertedBeforeX = MathPaletteEditor.insertKey(beforeLetter, MathKey("α", "\\alpha", 1))
        assertEquals("\$\\alpha x\$", insertedBeforeX.text)
        assertEquals(TextRange(7), insertedBeforeX.selection)
    }

    @Test
    fun structureInsertionSupportsSelectionWrappingSmartCaretAndSlotNavigation() {
        // Template outside math auto-wraps in $...$ and places caret inside first `{}`.
        val insertedFrac = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), MathKey("a/b", "\\frac{}{}", 1, forceMathWrap = true))
        assertEquals("\$\\frac{}{}\$", insertedFrac.text)
        assertEquals(TextRange(7), insertedFrac.selection)

        // Selection wrapping puts selected text in the numerator and moves caret to denominator.
        val selFrac = MathPaletteEditor.insertKey(TextFieldValue("a+b", TextRange(0, 3)), MathKey("a/b", "\\frac{}{}", 1, forceMathWrap = true))
        assertEquals("\$\\frac{a+b}{}\$", selFrac.text)
        assertEquals(TextRange(12), selFrac.selection)

        // F40: superscript/subscript keep selection as the base, not inside the exponent/index.
        val supKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.id == "sup" }
        val selSup = MathPaletteEditor.insertKey(TextFieldValue("x", TextRange(0, 1)), supKey)
        assertEquals("\$x^{}\$", selSup.text)
        assertEquals(TextRange(4), selSup.selection)

        val subKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.id == "sub" }
        val selSub = MathPaletteEditor.insertKey(TextFieldValue("a", TextRange(0, 1)), subKey)
        assertEquals("\$a_{}\$", selSub.text)
        assertEquals(TextRange(4), selSub.selection)

        val selAbs = MathPaletteEditor.insertKey(TextFieldValue("x", TextRange(0, 1)), MathKey("|x|", "\\left|\\right|", 1, forceMathWrap = true))
        assertEquals("\$\\left|x\\right|\$", selAbs.text)
        assertEquals(TextRange(15), selAbs.selection)

        // Empty |x| places caret between \left| and \right|, and jumpNextSlot exits math.
        val emptyAbs = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), MathKey("|x|", "\\left|\\right|", 1, forceMathWrap = true))
        assertEquals("\$\\left|\\right|\$", emptyAbs.text)
        assertEquals(TextRange(7), emptyAbs.selection)
        val exitedAbs = MathPaletteEditor.jumpNextSlot(TextFieldValue("\$\\left|x\\right|\$", TextRange(8)))
        assertEquals(TextRange(16), exitedAbs.selection)

        // Matrix/cases/aligned place caret in first cell and jump across & and \\ without landing in \end{...} (F38).
        val matrixKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.label == "[M]" }
        val matrix = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), matrixKey)
        assertEquals("\$\\begin{pmatrix} & \\\\ & \\end{pmatrix}\$", matrix.text)
        assertEquals(TextRange(17), matrix.selection)
        val jumpedAmp1 = MathPaletteEditor.jumpNextSlot(matrix)
        assertEquals(TextRange(19), jumpedAmp1.selection)
        val jumpedRow = MathPaletteEditor.jumpNextSlot(jumpedAmp1)
        assertEquals(TextRange(22), jumpedRow.selection)
        val jumpedAmp2 = MathPaletteEditor.jumpNextSlot(jumpedRow)
        assertEquals(TextRange(24), jumpedAmp2.selection)
        val jumpedExitMatrix = MathPaletteEditor.jumpNextSlot(jumpedAmp2)
        assertEquals(TextRange(matrix.text.length), jumpedExitMatrix.selection)

        val casesKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.label == "{.." }
        val cases = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), casesKey)
        assertEquals("\$\\begin{cases} & \\\\ & \\end{cases}\$", cases.text)
        assertEquals(TextRange(15), cases.selection)
        val casesAmp1 = MathPaletteEditor.jumpNextSlot(cases)
        assertEquals(TextRange(17), casesAmp1.selection)
        val casesRow2 = MathPaletteEditor.jumpNextSlot(casesAmp1)
        assertEquals(TextRange(20), casesRow2.selection)
        val casesAmp2 = MathPaletteEditor.jumpNextSlot(casesRow2)
        assertEquals(TextRange(22), casesAmp2.selection)
        val casesExit = MathPaletteEditor.jumpNextSlot(casesAmp2)
        assertEquals(TextRange(cases.text.length), casesExit.selection)

        val alignedKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.label == "=" }
        val aligned = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), alignedKey)
        assertEquals("\$\\begin{aligned} &= \\\\ &= \\end{aligned}\$", aligned.text)
        assertEquals(TextRange(17), aligned.selection)
        val alignedRhs1 = MathPaletteEditor.jumpNextSlot(aligned)
        val alignedLhs2 = MathPaletteEditor.jumpNextSlot(alignedRhs1)
        val alignedRhs2 = MathPaletteEditor.jumpNextSlot(alignedLhs2)
        val alignedExit = MathPaletteEditor.jumpNextSlot(alignedRhs2)
        assertEquals(TextRange(aligned.text.length), alignedExit.selection)
    }

    @Test
    fun unclosedAndCurrencyDollarsNeverLockMathModeAndExitDigitIsSpaced() {
        // F16 / F47: unclosed `$` or dictated `"5$"` must NOT lock TeX mode.
        assertFalse(MathPaletteEditor.isInsideMath("price \$", 7))
        assertFalse(MathPaletteEditor.isInsideMath("costs \$5", 8))
        assertFalse(MathPaletteEditor.isInsideMath("5\$", 2))
        val afterDictation = MathPaletteEditor.insertKey(TextFieldValue("5\$ ", TextRange(3)), MathKey("α", "\\alpha", 1))
        assertEquals("5\$ α", afterDictation.text)

        // F7: currency pair `"costs $5 and $10 total"` is NOT math anywhere inside.
        val currency = "costs \$5 and \$10 total"
        for (pos in 0..currency.length) {
            assertFalse("pos=$pos in currency must not be inside math", MathPaletteEditor.isInsideMath(currency, pos))
        }

        // F43: `$$a$$ then $$b$$` does not depend on caret position between closing `$$`.
        val twoDisplays = "\$\$a\$\$ then \$\$b\$\$"
        assertNull(MathPaletteEditor.activeMathSpan(twoDisplays, 4))
        assertFalse(MathPaletteEditor.isInsideMath(twoDisplays, 4))
        assertEquals("b", MathPaletteEditor.activeMathSpan(twoDisplays, 13))

        // F34: inline code spans ignore `$` delimiters.
        assertFalse(MathPaletteEditor.isInsideMath("use `\$x` in \$y\$", 7))
        assertTrue(MathPaletteEditor.isInsideMath("use `\$x` in \$y\$", 14))

        // F4: jumpNextSlot ignores plain-text `&` or `{` outside math.
        val plainAmp = TextFieldValue("R&D costs {x} ok", TextRange(0))
        assertEquals(plainAmp, MathPaletteEditor.jumpNextSlot(plainAmp))

        // F24: typing a digit immediately after exiting `$...$` inserts a separating space so the reader keeps math.
        val afterFracExit = MathPaletteEditor.insertKey(TextFieldValue("\$\\frac{1}{2}\$", TextRange(13)), MathKey("5", "5", 1, isRaw = true))
        assertEquals("\$\\frac{1}{2}\$ 5", afterFracExit.text)
    }

    @Test
    fun toggleMathDelimitersGuardsSelectionsAndTwoCharDelimiters() {
        val wrappedSel = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("x+1", TextRange(0, 3)))
        assertEquals("\$x+1\$", wrappedSel.text)
        assertEquals(TextRange(5), wrappedSel.selection)

        // F41: toggling over a selection that already contains `$b$` cleans inner delimiters.
        val selWithMath = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("a \$b\$ c", TextRange(0, 7)))
        assertEquals("\$a b c\$", selWithMath.text)
        assertEquals(TextRange(7), selWithMath.selection)

        // F7: caret inside `\(` or `\)` must not split the delimiter.
        val splitGuard = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("\\(x\\)", TextRange(1)))
        assertEquals("\\(x\\)", splitGuard.text)
        assertEquals(TextRange(5), splitGuard.selection)

        val openedEmpty = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("hi ", TextRange(3)))
        assertEquals("hi \$\$", openedEmpty.text)
        assertEquals(TextRange(4), openedEmpty.selection)
        assertTrue(MathPaletteEditor.isInsideMath(openedEmpty.text, openedEmpty.selection.start))
        val removedEmpty = MathPaletteEditor.toggleMathDelimiters(openedEmpty)
        assertEquals("hi ", removedEmpty.text)
        assertEquals(TextRange(3), removedEmpty.selection)

        val spanText = "Text \$\\frac{1}{2}\$ tail"
        assertEquals("\\frac{1}{2}", MathPaletteEditor.activeMathSpan(spanText, 8))
        assertNull(MathPaletteEditor.activeMathSpan(spanText, 2))
        val jumpedOut = MathPaletteEditor.toggleMathDelimiters(TextFieldValue(spanText, TextRange(8)))
        assertEquals(TextRange(18), jumpedOut.selection)
    }

    @Test
    fun windowedPreviewRespectsBudgetAndCodePoints() {
        val longText = "0123456789abcdefghijKLMNOPQRSTUVWXYZ"
        val previewEnd = MathPaletteEditor.windowedPreview(longText, longText.length, maxChars = 16)
        assertTrue(previewEnd.length <= 16)
        assertTrue(previewEnd.startsWith("…"))
        assertTrue(previewEnd.endsWith("|"))
        val previewMid = MathPaletteEditor.windowedPreview(longText, 20, maxChars = 16)
        assertTrue(previewMid.length <= 16)
        assertTrue(previewMid.contains("|"))
        assertTrue(previewMid.startsWith("…") && previewMid.endsWith("…"))
        val fracPreview = MathPaletteEditor.windowedPreview("α\$\\frac{1}{2}\$", 12, maxChars = 9)
        assertTrue(fracPreview.length <= 9)
        assertTrue(fracPreview.contains("|"))

        // F11: Emoji surrogate pairs are never split across any caret or budget.
        val emojis = "😀😀😀😀😀"
        for (budget in 3..10) {
            for (c in 0..emojis.length) {
                val win = MathPaletteEditor.windowedPreview(emojis, c, maxChars = budget)
                assertTrue("code point count <= $budget for '$win'", win.codePointCount(0, win.length) <= budget)
                for (i in win.indices) {
                    val ch = win[i]
                    if (Character.isHighSurrogate(ch)) {
                        assertTrue("unpaired high surrogate in '$win'", i + 1 < win.length && Character.isLowSurrogate(win[i + 1]))
                    }
                    if (Character.isLowSurrogate(ch)) {
                        assertTrue("unpaired low surrogate in '$win'", i > 0 && Character.isHighSurrogate(win[i - 1]))
                    }
                }
            }
        }
    }

    @Test
    fun replaceSelectionMoveCaretBackspaceAndUndoStackWork() {
        val selected = TextFieldValue("old text", TextRange(0, 3))
        val replaced = MathPaletteEditor.insertKey(selected, MathKey("1", "1", 1, isRaw = true))
        assertEquals("1 text", replaced.text)
        assertEquals(TextRange(1), replaced.selection)

        val frac = TextFieldValue("\$\\frac{a}{}\$", TextRange(8))
        val jumpedToDenom = MathPaletteEditor.jumpNextSlot(frac)
        assertEquals(TextRange(10), jumpedToDenom.selection)

        val filled = TextFieldValue("\$\\frac{a}{b}\$", TextRange(11))
        val exitedMath = MathPaletteEditor.jumpNextSlot(filled)
        assertEquals(TextRange(13), exitedMath.selection)

        val deleted = MathPaletteEditor.backspace(TextFieldValue("xy", TextRange(2)))
        assertEquals("x", deleted.text)
        assertEquals(TextRange(1), deleted.selection)

        // F9: atomic LaTeX command deletion, empty `$|$` deletion, and mid-surrogate safety.
        val delTexCmd = MathPaletteEditor.backspace(TextFieldValue("\$\\alpha\$", TextRange(7)))
        assertEquals("\$\$", delTexCmd.text)
        assertEquals(TextRange(1), delTexCmd.selection)
        val delEmptyPair = MathPaletteEditor.backspace(delTexCmd)
        assertEquals("", delEmptyPair.text)
        assertEquals(TextRange(0), delEmptyPair.selection)

        val midSurrogate = MathPaletteEditor.backspace(TextFieldValue("😀a", TextRange(1)))
        assertEquals("a", midSurrogate.text)
        assertEquals(TextRange(0), midSurrogate.selection)

        // F42: moveCaret collapses non-collapsed selections to min/max edges.
        val moved = MathPaletteEditor.moveCaret(TextFieldValue("abc", TextRange(2)), -1)
        assertEquals(TextRange(1), moved.selection)
        assertEquals(TextRange(2), MathPaletteEditor.moveCaret(TextFieldValue("abcdef", TextRange(2, 5)), -1).selection)
        assertEquals(TextRange(5), MathPaletteEditor.moveCaret(TextFieldValue("abcdef", TextRange(2, 5)), 1).selection)
        assertEquals(TextRange(2), MathPaletteEditor.moveCaret(TextFieldValue("abcdef", TextRange(5, 2)), -1).selection)

        val stack = MathUndoStack(maxDepth = 20)
        for (i in 1..25) {
            stack.push(TextFieldValue("v$i", TextRange(2)))
        }
        var pops = 0
        while (stack.canUndo) {
            assertNotNull(stack.pop())
            pops++
        }
        assertEquals(20, pops)
        assertNull(stack.pop())
    }

    @Test
    fun mathGuardBoundary128GroupsDoesNotCrash() {
        val depthLimit = "\$" + "{".repeat(32) + "}".repeat(32) + "\$"
        assertTrue(NativeMathGuard.isSafe(depthLimit.removeSurrounding("\$")))
        assertFalse(NativeMathGuard.isSafe("{".repeat(33) + "}".repeat(33)))
        assertTrue(NativeMathGuard.isSafe("{a}".repeat(512)))
        assertFalse(NativeMathGuard.isSafe("{a}".repeat(513)))
    }

    @Test
    fun regressionGuardsCoverPartialToggleAdjacentDollarsNestedEnvAndEscapedBackspace() {
        // #10: partial overlap across either boundary jumps cleanly to outerEnd without corrupting pairing.
        assertEquals(
            TextRange(7),
            MathPaletteEditor.toggleMathDelimiters(TextFieldValue("\$a + b\$", TextRange(0, 3))).selection,
        )
        assertEquals(
            TextRange(7),
            MathPaletteEditor.toggleMathDelimiters(TextFieldValue("\$a + b\$", TextRange(4, 7))).selection,
        )
        assertEquals(
            TextRange(9),
            MathPaletteEditor.toggleMathDelimiters(TextFieldValue("\\(a + b\\)", TextRange(1, 8))).selection,
        )

        // #18: empty `$$` inserted next to an existing `$` never merges into `$$$`.
        val afterClose = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("\$x\$", TextRange(3)))
        assertEquals("\$x\$ \$\$", afterClose.text)
        assertEquals(TextRange(5), afterClose.selection)
        val beforeOpen = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("\$x\$", TextRange(0)))
        assertEquals("\$\$ \$x\$", beforeOpen.text)
        assertEquals(TextRange(1), beforeOpen.selection)

        // #28: selection wrapping keeps whitespace outside, guards trailing `\`, and uses `$$` on newlines.
        val wsWrapped = MathPaletteEditor.toggleMathDelimiters(TextFieldValue(" x ", TextRange(0, 3)))
        assertEquals(" \$x\$ ", wsWrapped.text)
        assertEquals(TextRange(4), wsWrapped.selection)
        val slashSafe = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("a\\", TextRange(0, 2)))
        assertEquals("\$a\\{}\$", slashSafe.text)
        val multiLineWrapped = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("a\nb", TextRange(0, 3)))
        assertEquals("\$\$a\nb\$\$", multiLineWrapped.text)

        // #21 + F39: forceMathWrap strips inner `$` and guards partial-span crossings cleanly.
        val fracKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.id == "frac" }
        val wrapInnerDollar = MathPaletteEditor.insertKey(TextFieldValue("a \$x\$ b", TextRange(0, 7)), fracKey)
        assertEquals("\$\\frac{a x b}{}\$", wrapInnerDollar.text)
        val partialWrap = MathPaletteEditor.insertKey(TextFieldValue("\$a + b\$", TextRange(0, 3)), fracKey)
        assertEquals("\$a + b\$\$\\frac{}{}\$", partialWrap.text)

        // #20: nested `\begin{pmatrix}...\end{pmatrix}` inside `\sqrt{...}` skips env brace and lands on `+`.
        val nestedEnv = "\$\\sqrt{\\begin{pmatrix} a \\end{pmatrix}} + x\$"
        val envCaret = nestedEnv.indexOf(" a ") + 1
        val afterEnv = MathPaletteEditor.jumpNextSlot(TextFieldValue(nestedEnv, TextRange(envCaret)))
        assertEquals(nestedEnv.indexOf(" + x"), afterEnv.selection.start)

        // #27: `\sum_{i=1}^{}` jumps straight into superscript `{|}`.
        val sumSample = "\$\\sum_{i=1}^{}\$"
        val afterSub = MathPaletteEditor.jumpNextSlot(TextFieldValue(sumSample, TextRange(10)))
        assertEquals(sumSample.indexOf("^{}") + 2, afterSub.selection.start)

        // #22: escaped 2-char symbols and empty `\(|\)` / `\[|\]` delete atomically inside math.
        val delEscBrace = MathPaletteEditor.backspace(TextFieldValue("\$\\{\$", TextRange(3)))
        assertEquals("\$\$", delEscBrace.text)
        val delEscPct = MathPaletteEditor.backspace(TextFieldValue("\$\\%\$", TextRange(3)))
        assertEquals("\$\$", delEscPct.text)
        val delEmptyParen = MathPaletteEditor.backspace(TextFieldValue("\\(\\)", TextRange(2)))
        assertEquals("", delEmptyParen.text)
        val delEmptyBracket = MathPaletteEditor.backspace(TextFieldValue("\\[\\]", TextRange(2)))
        assertEquals("", delEmptyBracket.text)
    }

    @Test
    fun keypadStartsWithTenDigitsOperatorsAndExposesSecondariesAcrossAll38Ids() {
        val keypad = MathPalette.keysByCategory.getValue(MathCategory.KEYPAD)
        assertEquals(38, keypad.size)
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), keypad.take(10).map { it.id })
        assertEquals(listOf("plus", "minus", "equals", "lparen", "rparen"), keypad.subList(10, 15).map { it.id })
        assertEquals("*", keypad.first { it.id == "8" }.secondary?.insert)
        assertEquals("^{}", keypad.first { it.id == "6" }.secondary?.insert)
        assertEquals("|", keypad.first { it.id == "7" }.secondary?.insert)
        assertEquals("_{}", keypad.first { it.id == "minus" }.secondary?.insert)
        assertEquals("\\to", keypad.first { it.id == "equals" }.secondary?.insert)
        assertEquals(38, keypad.map { it.id }.toSet().size)
    }

    @Test
    fun rawLetterInsertionInsideMathAutoSpacesAfterCompleteLatexCommands() {
        fun rawKey(s: String) = MathKey(s, s, 1, isRaw = true, id = "raw_$s")

        val inQ = MathPaletteEditor.insertKey(TextFieldValue("\$\\in\$", TextRange(4)), rawKey("Q"))
        assertEquals("\$\\in Q\$", inQ.text)
        assertEquals(TextRange(6), inQ.selection)

        val toQ = MathPaletteEditor.insertKey(TextFieldValue("\$\\to\$", TextRange(4)), rawKey("q"))
        assertEquals("\$\\to q\$", toQ.text)
        assertEquals(TextRange(6), toQ.selection)

        val muX = MathPaletteEditor.insertKey(TextFieldValue("\$\\mu\$", TextRange(4)), rawKey("x"))
        assertEquals("\$\\mu x\$", muX.text)
        assertEquals(TextRange(6), muX.selection)

        val muSub = MathPaletteEditor.insertKey(TextFieldValue("\$\\mu\$", TextRange(4)), rawKey("_"))
        assertEquals("\$\\mu_\$", muSub.text)
        assertEquals(TextRange(5), muSub.selection)

        val manualInt = MathPaletteEditor.insertKey(TextFieldValue("\$\\in\$", TextRange(4)), rawKey("t"))
        assertEquals("\$\\int\$", manualInt.text)
        assertEquals(TextRange(5), manualInt.selection)

        val manualAlpha = MathPaletteEditor.insertKey(TextFieldValue("\$\\a\$", TextRange(3)), rawKey("l"))
        assertEquals("\$\\al\$", manualAlpha.text)
        assertEquals(TextRange(4), manualAlpha.selection)
    }

    @Test
    fun insertSpaceOrPeriodAndDeleteWordBackwardHandleBoundariesCleanly() {
        val outsideWindow = MathPaletteEditor.insertSpaceOrPeriod(TextFieldValue("hi ", TextRange(3)), withinDoubleTapWindow = false)
        assertEquals("hi  " to false, outsideWindow.first.text to outsideWindow.second)

        val converted = MathPaletteEditor.insertSpaceOrPeriod(TextFieldValue("hi ", TextRange(3)), withinDoubleTapWindow = true)
        assertEquals("hi. " to true, converted.first.text to converted.second)
        assertEquals(TextRange(4), converted.first.selection)

        val convertedAfterMath =
            MathPaletteEditor.insertSpaceOrPeriod(TextFieldValue("\$x\$ ", TextRange(4)), withinDoubleTapWindow = true)
        assertEquals("\$x\$. " to true, convertedAfterMath.first.text to convertedAfterMath.second)

        val notInsideMath =
            MathPaletteEditor.insertSpaceOrPeriod(TextFieldValue("\$a \$", TextRange(3)), withinDoubleTapWindow = true)
        assertEquals("\$a  \$" to false, notInsideMath.first.text to notInsideMath.second)

        val notAfterPunct =
            MathPaletteEditor.insertSpaceOrPeriod(TextFieldValue("hi, ", TextRange(4)), withinDoubleTapWindow = true)
        assertEquals("hi,  " to false, notAfterPunct.first.text to notAfterPunct.second)

        val wordDel1 = MathPaletteEditor.deleteWordBackward(TextFieldValue("hello world", TextRange(11)))
        assertEquals("hello ", wordDel1.text)
        assertEquals(TextRange(6), wordDel1.selection)

        val wordDelTrailingSpace = MathPaletteEditor.deleteWordBackward(wordDel1)
        assertEquals("", wordDelTrailingSpace.text)

        val stopAtMath = MathPaletteEditor.deleteWordBackward(TextFieldValue("\$x\$ tail", TextRange(8)))
        assertEquals("\$x\$ ", stopAtMath.text)
        val stopAtMathEdge = MathPaletteEditor.deleteWordBackward(stopAtMath)
        assertEquals("\$x\$", stopAtMathEdge.text)
        val stepIntoMath = MathPaletteEditor.deleteWordBackward(stopAtMathEdge)
        assertEquals("\$x", stepIntoMath.text)
        assertEquals(TextRange(2), stepIntoMath.selection)

        val insideMathWord = MathPaletteEditor.deleteWordBackward(TextFieldValue("\$\\alpha + beta\$", TextRange(7)))
        assertEquals("\$ + beta\$", insideMathWord.text)
    }

    @Test
    fun catalogIntegrityCoversAllKeysSecondariesInverseTrigOperatorsAndMathSecondaryByChar() {
        val allSeenIds = mutableSetOf<String>()
        for (key in MathPalette.allKeysWithSecondaries) {
            assertTrue("unique id across primaries+secondaries: ${key.id}", allSeenIds.add(key.id))
            assertFalse("no newline in label for ${key.id}", key.label.contains('\n'))
            assertFalse("no newline in insert for ${key.id}", key.insert.contains('\n'))
            assertFalse("no newline in unicodeInsert for ${key.id}", key.unicodeInsert.contains('\n'))
            assertNotNull("findKeyById must resolve ${key.id}", MathPalette.findKeyById(key.id))
        }

        val alphaSecIds = mutableSetOf<String>()
        for ((ch, sec) in NiroBoardController.mathSecondaryByChar) {
            assertTrue("blank mathSecondaryByChar id for '$ch'", sec.id.isNotBlank())
            assertTrue("duplicate mathSecondaryByChar id ${sec.id}", alphaSecIds.add(sec.id))
            assertTrue("invalid descriptionRes for '$ch'", sec.descriptionRes != 0)
        }

        val dollar = MathPalette.findKeyById("dollar")!!
        assertEquals("\\$", dollar.insert)
        assertEquals("$", dollar.unicodeInsert)

        val cases = MathPalette.findKeyById("cases")!!
        assertTrue("cases must contain & slot", cases.insert.contains("&"))
        assertEquals("\\begin{cases} & \\\\ & \\end{cases}", cases.insert)

        for (id in listOf(
            "sec_var_i", "sec_var_j", "sec_var_k", "sec_var_q", "sec_var_z",
            "sec_arcsin", "sec_arccos", "sec_arctan",
            "bmatrix", "vmatrix", "norm", "langle_rangle", "floor", "ceil",
            "nroot", "text_box", "big_o", "det", "trace", "gcd", "bmod",
            "varphi", "phi", "oplus", "otimes", "perp", "top", "parallel",
        )) {
            assertNotNull("missing catalog id=$id", MathPalette.findKeyById(id))
        }

        assertEquals("\\arcsin", MathPalette.findKeyById("sin")?.secondary?.insert)
        assertEquals("\\arccos", MathPalette.findKeyById("cos")?.secondary?.insert)
        assertEquals("\\arctan", MathPalette.findKeyById("tan")?.secondary?.insert)

        val varphi = MathPalette.findKeyById("varphi")!!
        val phi = MathPalette.findKeyById("phi")!!
        assertEquals("\\varphi", varphi.insert)
        assertEquals("φ", varphi.label)
        assertEquals("\\phi", phi.insert)
        assertEquals("ϕ", phi.label)

        assertEquals("\\oplus", MathPalette.findKeyById("oplus")?.insert)
        assertEquals("⊕", MathPalette.findKeyById("oplus")?.label)
        assertEquals("\\otimes", MathPalette.findKeyById("otimes")?.insert)
        assertEquals("⊗", MathPalette.findKeyById("otimes")?.label)
        assertEquals("\\perp", MathPalette.findKeyById("perp")?.insert)
        assertEquals("⊥", MathPalette.findKeyById("perp")?.label)
        assertEquals("\\top", MathPalette.findKeyById("top")?.insert)
        assertEquals("⊤", MathPalette.findKeyById("top")?.label)
        assertEquals("\\parallel", MathPalette.findKeyById("parallel")?.insert)
        assertEquals("∥", MathPalette.findKeyById("parallel")?.label)
    }

    @Test
    fun fencedMathEditingSlotJumpAndDelimiterToggleWorkCleanly() {
        val fenced = "```math\n\\frac{a}{}\n```"
        assertTrue(MathPaletteEditor.isInsideMath(fenced, 12))
        assertEquals("\\frac{a}{}", MathPaletteEditor.activeMathSpan(fenced, 12))
        assertFalse(MathPaletteEditor.isInsideMath(fenced, 3))

        val alpha = MathPalette.findKeyById("alpha")!!
        val inserted = MathPaletteEditor.insertKey(TextFieldValue(fenced, TextRange(17)), alpha)
        assertEquals("```math\n\\frac{a}{\\alpha}\n```", inserted.text)
        assertEquals(TextRange(23), inserted.selection)

        val jumpedDenom = MathPaletteEditor.jumpNextSlot(TextFieldValue(fenced, TextRange(15)))
        assertEquals(TextRange(17), jumpedDenom.selection)
        val jumpedExit = MathPaletteEditor.jumpNextSlot(jumpedDenom)
        assertEquals(TextRange(fenced.length), jumpedExit.selection)

        // Toggling on opening fence header, closing fence, or inside body exits cleanly without splitting fences.
        assertEquals(
            TextRange(fenced.length),
            MathPaletteEditor.toggleMathDelimiters(TextFieldValue(fenced, TextRange(3))).selection,
        )
        assertEquals(
            TextRange(fenced.length),
            MathPaletteEditor.toggleMathDelimiters(TextFieldValue(fenced, TextRange(20))).selection,
        )
        assertEquals(
            TextRange(fenced.length),
            MathPaletteEditor.toggleMathDelimiters(TextFieldValue(fenced, TextRange(10))).selection,
        )
    }

    @Test
    fun dollarEscapingDigitSpacingAndLatexCommandBoundariesWork() {
        val five = MathPalette.findKeyById("5")!!
        val zero = MathPalette.findKeyById("0")!!
        val dollar = MathPalette.findKeyById("dollar")!!

        val digitAfterClosed = MathPaletteEditor.insertKey(TextFieldValue("\$x\$", TextRange(3)), five)
        assertEquals("\$x\$ 5", digitAfterClosed.text)
        val shorthandDigitAfterClosed =
            MathPaletteEditor.insertRawWithShorthand(TextFieldValue("\$x\$", TextRange(3)), "5")
        assertEquals("\$x\$ 5", shorthandDigitAfterClosed.result.text)

        val currencyZero = MathPaletteEditor.insertKey(TextFieldValue("costs \$5", TextRange(8)), zero)
        assertEquals("costs \$50", currencyZero.text)

        val dollarInMath = MathPaletteEditor.insertKey(TextFieldValue("\$x\$", TextRange(2)), dollar)
        assertEquals("\$x\\\$\$", dollarInMath.text)
        assertTrue(MathSpanScanner.isInsideMath(dollarInMath.text, dollarInMath.selection.start))

        val dollarOutsideMath = MathPaletteEditor.insertKey(TextFieldValue("price ", TextRange(6)), dollar)
        assertEquals("price \$", dollarOutsideMath.text)

        // Command token boundary: \sin + z -> \sin z, while \sin + h -> \sinh
        val sinZ = MathPaletteEditor.insertRawWithShorthand(TextFieldValue("\$\\sin\$", TextRange(5)), "z")
        assertEquals("\$\\sin z\$", sinZ.result.text)
        val sinH = MathPaletteEditor.insertRawWithShorthand(TextFieldValue("\$\\sin\$", TextRange(5)), "h")
        assertEquals("\$\\sinh\$", sinH.result.text)

        val rawZ =
            MathPaletteEditor.insertKey(
                TextFieldValue("\$\\sin\$", TextRange(5)),
                MathKey("z", "z", 1, isRaw = true, id = "tz"),
            )
        assertEquals("\$\\sin z\$", rawZ.text)
        val rawH =
            MathPaletteEditor.insertKey(
                TextFieldValue("\$\\sin\$", TextRange(5)),
                MathKey("h", "h", 1, isRaw = true, id = "th"),
            )
        assertEquals("\$\\sinh\$", rawH.text)
    }

    @Test
    fun emptyTemplateBackspaceTwoStageExitAndGraphemeSurrogateSafetyWork() {
        assertEquals(
            TextFieldValue("\$\$", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("\$\\frac{}{}\$", TextRange(7))),
        )
        assertEquals(
            TextFieldValue("\$\\frac{a}{}\$", TextRange(8)),
            MathPaletteEditor.backspace(TextFieldValue("\$\\frac{a}{}\$", TextRange(10))),
        )
        assertEquals(
            TextFieldValue("\$\$", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("\$\\sqrt[]{}\$", TextRange(7))),
        )
        assertEquals(
            TextFieldValue("\$\\sqrt[3]{}\$", TextRange(8)),
            MathPaletteEditor.backspace(TextFieldValue("\$\\sqrt[3]{}\$", TextRange(10))),
        )
        assertEquals(
            TextFieldValue("\$\$", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("\$\\left\\|\\right\\|\$", TextRange(8))),
        )
        assertEquals(
            TextFieldValue("\$\$", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("\$\\text{}\$", TextRange(7))),
        )
        assertEquals(
            TextFieldValue("", TextRange(0)),
            MathPaletteEditor.backspace(TextFieldValue("\$\$\$\$", TextRange(2))),
        )
        assertEquals(
            TextFieldValue("a  b", TextRange(2)),
            MathPaletteEditor.backspace(TextFieldValue("a \$\$\$\$ b", TextRange(4))),
        )

        // Two-stage tab exit on \sqrt[]{} and \left\|...\right\|
        val nrootStep1 = MathPaletteEditor.jumpNextSlot(TextFieldValue("\$\\sqrt[]{}\$", TextRange(7)))
        assertEquals(TextRange(9), nrootStep1.selection)
        val nrootStep2 = MathPaletteEditor.jumpNextSlot(nrootStep1)
        assertEquals(TextRange(11), nrootStep2.selection)

        val normText = "\$\\left\\|x\\right\\| + y\$"
        val normStep1 = MathPaletteEditor.jumpNextSlot(TextFieldValue(normText, TextRange(8)))
        assertEquals(TextRange(17), normStep1.selection)
        val normStep2 = MathPaletteEditor.jumpNextSlot(normStep1)
        assertEquals(TextRange(normText.length), normStep2.selection)

        // Grapheme & surrogate safety: emoji 😊, combining accent é, supplementary math glyph 𝑥
        val emoji = "\uD83D\uDE0A"
        assertEquals(TextRange(3), MathPaletteEditor.moveRight(TextFieldValue("a${emoji}b", TextRange(1))).selection)
        assertEquals(TextRange(1), MathPaletteEditor.moveLeft(TextFieldValue("a${emoji}b", TextRange(3))).selection)
        assertEquals(
            TextFieldValue("ab", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("a${emoji}b", TextRange(3))),
        )
        assertEquals(
            TextFieldValue("ab", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("a${emoji}b", TextRange(2))),
        )
        assertEquals(
            TextFieldValue("hi ", TextRange(3)),
            MathPaletteEditor.deleteWordBackward(TextFieldValue("hi $emoji", TextRange(5))),
        )
        assertEquals(
            TextFieldValue("hi ", TextRange(3)),
            MathPaletteEditor.deleteWordBackward(TextFieldValue("hi $emoji", TextRange(4))),
        )

        val accented = "cafe\u0301"
        assertEquals(TextRange(3), MathPaletteEditor.moveLeft(TextFieldValue(accented, TextRange(5))).selection)
        assertEquals(TextRange(5), MathPaletteEditor.moveRight(TextFieldValue(accented, TextRange(3))).selection)
        assertEquals(
            TextFieldValue("caf", TextRange(3)),
            MathPaletteEditor.backspace(TextFieldValue(accented, TextRange(5))),
        )
        assertEquals(
            TextFieldValue("my ", TextRange(3)),
            MathPaletteEditor.deleteWordBackward(TextFieldValue("my $accented", TextRange(8))),
        )

        val suppMath = "\uD835\uDC65"
        assertEquals(TextRange(1), MathPaletteEditor.moveLeft(TextFieldValue("a${suppMath}b", TextRange(3))).selection)
        assertEquals(
            TextFieldValue("ab", TextRange(1)),
            MathPaletteEditor.backspace(TextFieldValue("a${suppMath}b", TextRange(3))),
        )
        assertEquals(
            TextFieldValue("val ", TextRange(4)),
            MathPaletteEditor.deleteWordBackward(TextFieldValue("val $suppMath", TextRange(6))),
        )
    }

    @Test
    fun mathUndoStackV2WordGroupingMaxDepthRedoAndTwoStepShorthandWork() {
        val stack = MathUndoStack(maxDepth = 40)
        val s0 = TextFieldValue("", TextRange(0))
        val s1 = TextFieldValue("h", TextRange(1))
        val s2 = TextFieldValue("hi", TextRange(2))
        val s3 = TextFieldValue("hi ", TextRange(3))
        val s4 = TextFieldValue("hi w", TextRange(4))

        // Consecutive TYPING within 2000 ms groups into one snapshot; >2000 ms or different kind splits.
        stack.pushEdit(s0, UndoEditKind.TYPING, timestampMs = 100L)
        stack.pushEdit(s1, UndoEditKind.TYPING, timestampMs = 500L)
        stack.pushEdit(s2, UndoEditKind.WHITESPACE, timestampMs = 700L)
        stack.pushEdit(s3, UndoEditKind.TYPING, timestampMs = 800L)
        stack.pushEdit(s4, UndoEditKind.TYPING, timestampMs = 3_500L)

        assertEquals(s4, stack.undo(TextFieldValue("hi wo", TextRange(5))))
        assertEquals(s3, stack.undo(s4))
        assertEquals(s2, stack.undo(s3))
        assertEquals(s0, stack.undo(s2))
        assertFalse(stack.canUndo)
        assertTrue(stack.canRedo)

        // Redo round-trip and clearing redo on new forward edit.
        assertEquals(s2, stack.redo(s0))
        assertEquals(s3, stack.redo(s2))
        assertTrue(stack.canRedo)
        stack.pushEdit(s3, UndoEditKind.MACRO, timestampMs = 4_000L)
        assertFalse(stack.canRedo)
        assertNull(stack.redo(s3))

        // maxDepth = 40 eviction
        stack.clear()
        for (i in 1..45) {
            stack.pushEdit(TextFieldValue("m$i", TextRange(2)), UndoEditKind.MACRO, timestampMs = i * 100L)
        }
        var undoCount = 0
        var cur = TextFieldValue("m46", TextRange(3))
        while (stack.canUndo) {
            cur = stack.undo(cur)!!
            undoCount++
        }
        assertEquals(40, undoCount)
        assertEquals("m6", cur.text)

        // 2-step shorthand undo: 1st undo restores literal trigger ("$a->$"), 2nd removes last char ("$a-$")
        stack.clear()
        val beforeArrow = TextFieldValue("\$a-\$", TextRange(3))
        val expanded = MathPaletteEditor.insertRawWithShorthand(beforeArrow, ">") as ShorthandOutcome.Expanded
        val afterExpand = stack.applyShorthand(beforeArrow, expanded, timestampMs = 3_000L)
        assertEquals("\$a\\to \$", afterExpand.text)

        val step1 = stack.undo(afterExpand)!!
        assertEquals("\$a->\$", step1.text)
        val step2 = stack.undo(step1)!!
        assertEquals("\$a-\$", step2.text)
    }

    @Test
    fun mathShorthandsExpandInsideMathAndSkipTextCommandAndProse() {
        val cases =
            listOf(
                Triple("\$a.\$", "..", "\$a\\ldots \$"),
                Triple("\$a-\$", ">", "\$a\\to \$"),
                Triple("\$a=\$", ">", "\$a\\Rightarrow \$"),
                Triple("\$a<\$", "=", "\$a\\leq \$"),
                Triple("\$a>\$", "=", "\$a\\geq \$"),
                Triple("\$a!\$", "=", "\$a\\neq \$"),
                Triple("\$a+\$", "-", "\$a\\pm \$"),
                Triple("\$a-\$", "+", "\$a\\mp \$"),
                Triple("\$a~\$", "=", "\$a\\approx \$"),
                Triple("\$a<\$", "<", "\$a\\ll \$"),
                Triple("\$a>\$", ">", "\$a\\gg \$"),
            )
        for ((initial, typed, expected) in cases) {
            val caret = initial.length - 1
            val outcome = MathPaletteEditor.insertRawWithShorthand(TextFieldValue(initial, TextRange(caret)), typed)
            assertTrue(
                "Expected ShorthandOutcome.Expanded for '$initial' + '$typed'",
                outcome is ShorthandOutcome.Expanded,
            )
            assertEquals(expected, outcome.result.text)
        }

        // Skipped inside \text{...}
        val inText = MathPaletteEditor.insertRawWithShorthand(TextFieldValue("\$\\text{a-}\$", TextRange(9)), ">")
        assertTrue(inText is ShorthandOutcome.Plain)
        assertEquals("\$\\text{a->}\$", inText.result.text)

        // Skipped outside math
        val inProse = MathPaletteEditor.insertRawWithShorthand(TextFieldValue("a-", TextRange(2)), ">")
        assertTrue(inProse is ShorthandOutcome.Plain)
        assertEquals("a->", inProse.result.text)

        // Skipped when escaped
        val escaped = MathPaletteEditor.insertRawWithShorthand(TextFieldValue("\$\\-\$", TextRange(3)), ">")
        assertTrue(escaped is ShorthandOutcome.Plain)
        assertEquals("\$\\->\$", escaped.result.text)
    }

    @Test
    fun latexMacroIndexPrefixDetectionSearchAndCompletionWork() {
        assertNull(LatexMacroIndex.activeLatexMacroPrefix("\\al", TextRange(0, 3)))
        assertNull(LatexMacroIndex.activeLatexMacroPrefix("\\", TextRange(1)))
        assertNull(LatexMacroIndex.activeLatexMacroPrefix("\\\\al", TextRange(4)))
        assertNull(LatexMacroIndex.activeLatexMacroPrefix("\\zzzznope", TextRange(9)))

        val unclosedMatch = LatexMacroIndex.activeLatexMacroPrefix("\$\\al", TextRange(4))
        assertNotNull(unclosedMatch)
        assertFalse(unclosedMatch!!.insideMath)
        assertEquals("\\alpha", unclosedMatch.matches.first().command)

        val inMathMatch = LatexMacroIndex.activeLatexMacroPrefix("\$\\al\$", TextRange(4))
        assertNotNull(inMathMatch)
        assertEquals(1, inMathMatch!!.prefixStart)
        assertEquals(4, inMathMatch.prefixEnd)
        assertEquals("\\al", inMathMatch.query)
        assertTrue(inMathMatch.insideMath)
        assertEquals("\\alpha", inMathMatch.matches.first().command)

        // Outside math wraps in $...$ and lands inside {} for templates
        val fracEntry = LatexMacroIndex.search("\\frac").first { it.command == "\\frac" }
        val completedFrac = LatexMacroIndex.applyLatexMacroCompletion("\\fr", TextRange(3), fracEntry)
        assertEquals("\$\\frac{}{}\$", completedFrac.text)
        assertEquals(TextRange(7), completedFrac.selection)

        // Outside math plain macro before digit adds trailing space after closing $
        val alphaEntry = inMathMatch.matches.first()
        val completedAlpha = LatexMacroIndex.applyLatexMacroCompletion("\\al1", TextRange(3), alphaEntry)
        assertEquals("\$\\alpha\$ 1", completedAlpha.text)
        assertEquals(TextRange(7), completedAlpha.selection)

        // Inside math inserts space after preceding command
        val completedInside = LatexMacroIndex.applyLatexMacroCompletion("\$\\sin\\al\$", TextRange(8), alphaEntry)
        assertEquals("\$\\sin \\alpha\$", completedInside.text)
        assertEquals(TextRange(12), completedInside.selection)
    }

    @Test
    fun activeMathEnvDetectionCellRowAndNewlinePromotionWork() {
        for (env in listOf("bmatrix", "pmatrix", "cases", "aligned")) {
            val sample = "\$\\begin{$env} x \\end{$env}\$"
            val caret = sample.indexOf(" x ") + 1
            val active = MathPaletteEditor.activeMathEnv(sample, caret)
            assertNotNull("Expected active env for $env", active)
            assertEquals(env, active!!.envName)
        }

        // Unclosed env inside math is detected while editing
        val unclosed = MathPaletteEditor.activeMathEnv("\$\\begin{bmatrix} 1", 18)
        assertNotNull(unclosed)
        assertEquals("bmatrix", unclosed!!.envName)

        // Outside math or inside \begin{...} tag name returns null
        assertNull(MathPaletteEditor.activeMathEnv("plain text", 5))
        assertNull(MathPaletteEditor.activeMathEnv("\$\\begin{bmatrix} 1 \\end{bmatrix}\$", 4))

        val cell = MathPaletteEditor.insertEnvCell(TextFieldValue("\$\\begin{bmatrix}a\\end{bmatrix}\$", TextRange(17)))
        assertEquals("\$\\begin{bmatrix}a & \\end{bmatrix}\$", cell.text)
        assertEquals(TextRange(20), cell.selection)

        val row =
            MathPaletteEditor.insertEnvRow(TextFieldValue("\$\\begin{bmatrix}a & b\\end{bmatrix}\$", TextRange(21)))
        assertEquals("\$\\begin{bmatrix}a & b \\\\ \\end{bmatrix}\$", row.text)
        assertEquals(TextRange(25), row.selection)

        // Newline inside inline $...$ env promotes to $$...$$
        val inlineEnv = "\$\\begin{cases} x & y \\end{cases}\$"
        val promotedInline =
            MathPaletteEditor.insertNewline(TextFieldValue(inlineEnv, TextRange(inlineEnv.indexOf("&") + 1)))
        assertTrue(promotedInline.text.startsWith("\$\$\\begin{cases}"))
        assertTrue(promotedInline.text.endsWith("\\end{cases}\$\$"))
        assertTrue(promotedInline.text.contains('\n'))

        // Newline inside \(...\) env also promotes to $$...$$
        val parenEnv = "\\(\\begin{bmatrix} a \\end{bmatrix}\\)"
        val promotedParen = MathPaletteEditor.insertNewline(TextFieldValue(parenEnv, TextRange(19)))
        assertTrue(promotedParen.text.startsWith("\$\$\\begin{bmatrix}"))
        assertTrue(promotedParen.text.endsWith("\\end{bmatrix}\$\$"))
        assertTrue(promotedParen.text.contains('\n'))

        // Display $$...$$ env stays $$...$$
        val displayEnv = "\$\$\\begin{aligned} a &= b \\end{aligned}\$\$"
        val stayedDisplay =
            MathPaletteEditor.insertNewline(TextFieldValue(displayEnv, TextRange(displayEnv.indexOf("="))))
        assertEquals("\$\$\\begin{aligned} a &\n= b \\end{aligned}\$\$", stayedDisplay.text)
    }

    @Test
    fun smartPunctuationAndSmartPairsBehaveCleanly() {
        val slid = MathPaletteEditor.insertSmartPunctuation(TextFieldValue("hello ", TextRange(6)), ",")
        assertEquals("hello, ", slid.text)
        assertEquals(TextRange(7), slid.selection)

        val slidMid = MathPaletteEditor.insertSmartPunctuation(TextFieldValue("hello world", TextRange(6)), ",")
        assertEquals("hello, world", slidMid.text)
        assertEquals(TextRange(7), slidMid.selection)

        // Decimal protection & no slide on double space, inside math, or after command
        val decimal = MathPaletteEditor.insertSmartPunctuation(TextFieldValue("3", TextRange(1)), ".")
        assertEquals("3.", decimal.text)
        assertEquals(TextRange(2), decimal.selection)

        val doubleSpace = MathPaletteEditor.insertSmartPunctuation(TextFieldValue("hello  ", TextRange(7)), ",")
        assertEquals("hello  ,", doubleSpace.text)

        val insideMathPunct = MathPaletteEditor.insertSmartPunctuation(TextFieldValue("\$a \$", TextRange(3)), ",")
        assertEquals("\$a ,\$", insideMathPunct.text)

        val afterMacroPunct = MathPaletteEditor.insertSmartPunctuation(TextFieldValue("\\alpha ", TextRange(7)), ".")
        assertEquals("\\alpha .", afterMacroPunct.text)

        // Smart pairs, selection wrapping, overtype-skip, backslash guard, and empty-pair backspace
        assertEquals(
            TextFieldValue("()", TextRange(1)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("", TextRange(0)), '('),
        )
        assertEquals(
            TextFieldValue("[]", TextRange(1)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("", TextRange(0)), '['),
        )
        assertEquals(
            TextFieldValue("{}", TextRange(1)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("", TextRange(0)), '{'),
        )
        assertEquals(
            TextFieldValue("\"\"", TextRange(1)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("", TextRange(0)), '"'),
        )

        assertEquals(
            TextFieldValue("(expr)", TextRange(6)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("expr", TextRange(0, 4)), '('),
        )

        assertEquals(
            TextFieldValue("()", TextRange(2)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("()", TextRange(1)), ')'),
        )
        assertEquals(
            TextFieldValue("[]", TextRange(2)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("[]", TextRange(1)), ']'),
        )
        assertEquals(
            TextFieldValue("{}", TextRange(2)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("{}", TextRange(1)), '}'),
        )
        assertEquals(
            TextFieldValue("\"\"", TextRange(2)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("\"\"", TextRange(1)), '"'),
        )

        assertEquals(
            TextFieldValue("\\(", TextRange(2)),
            MathPaletteEditor.insertSmartPair(TextFieldValue("\\", TextRange(1)), '('),
        )

        assertEquals(
            TextFieldValue("", TextRange(0)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("()", TextRange(1))),
        )
        assertEquals(
            TextFieldValue("", TextRange(0)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("[]", TextRange(1))),
        )
        assertEquals(
            TextFieldValue("", TextRange(0)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("{}", TextRange(1))),
        )
        assertEquals(
            TextFieldValue("", TextRange(0)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("\"\"", TextRange(1))),
        )
        assertEquals(
            TextFieldValue("()", TextRange(1)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("(a)", TextRange(2))),
        )
    }

    @Test
    fun mathMruCatalogAndDecodeMathMruIdsPreserveOrderDeduplicateAndPad() {
        // Empty resolves to 5 timeless defaults
        val defaults = MathMruCatalog.resolveMruKeys(emptyList())
        assertEquals(listOf("frac", "sqrt", "sup", "sub", "sum"), defaults.map { it.id })
        assertEquals(emptyList<MathKey>(), MathMruCatalog.resolveMruKeys(emptyList(), padWithDefaults = false))

        // Recency ordering, deduplication, unknown ID resilience, and fallback padding to 5
        val resolved =
            MathMruCatalog.resolveMruKeys(
                listOf("bogus_id", "alpha", "frac", "alpha", "ghost", "bmatrix"),
                maxCount = 5,
                padWithDefaults = true,
            )
        assertEquals(listOf("alpha", "frac", "bmatrix", "sqrt", "sup"), resolved.map { it.id })

        // recordUsage prepends, deduplicates, drops unknown IDs, and caps at maxStored
        val recorded1 = MathMruCatalog.recordUsage(listOf("sqrt", "bad_id", "alpha"), "alpha", maxStored = 12)
        assertEquals(listOf("alpha", "sqrt"), recorded1)
        val ignoredUnknown = MathMruCatalog.recordUsage(recorded1, "does_not_exist", maxStored = 12)
        assertEquals(recorded1, ignoredUnknown)
        val capped = MathMruCatalog.recordUsage(listOf("sqrt", "sup", "sub"), "sum", maxStored = 3)
        assertEquals(listOf("sum", "sqrt", "sup"), capped)

        // decodeMathMruIds from ProviderSettings
        assertEquals(emptyList<String>(), decodeMathMruIds(null))
        assertEquals(emptyList<String>(), decodeMathMruIds("   "))
        assertEquals(listOf("alpha", "frac", "sum"), decodeMathMruIds(" alpha , frac, , alpha , sum "))
        val many = (1..20).joinToString(",") { "k$it" }
        assertEquals(MAX_MATH_MRU_STORED, decodeMathMruIds(many).size)
    }

    @Test
    fun backspaceSmartPairDeletesEmptyTemplatesAndBackticksAtomically() {
        for (template in listOf("\\frac{}{}", "\\sqrt[]{}", "\\sqrt{}", "\\binom{}{}", "\\sum_{}^{}", "\\int_{}^{}")) {
            val wrapped = "\$$template\$"
            val caretAfterOpening = wrapped.indexOf('{') + 1
            assertEquals(
                "Empty template $template should delete atomically",
                TextFieldValue("\$\$", TextRange(1)),
                MathPaletteEditor.backspaceSmartPair(TextFieldValue(wrapped, TextRange(caretAfterOpening))),
            )
        }
        assertEquals(
            TextFieldValue("", TextRange(0)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("``", TextRange(1))),
        )
        assertEquals(
            TextFieldValue("`a`", TextRange(2)),
            MathPaletteEditor.backspaceSmartPair(TextFieldValue("`ab`", TextRange(3))),
        )
    }

    @Test
    fun v051ShorthandsTrailingSpaceSmartKeysCodeFenceAndDelimiterMatchWork() {
        val directCases =
            listOf(
                "<-" to "\\leftarrow ",
                "~~" to "\\approx ",
                "===" to "\\equiv ",
                "=/=" to "\\neq ",
                "|-" to "\\vdash ",
                "|=" to "\\models ",
            )
        for ((trigger, expectedPrefix) in directCases) {
            val base = "\$a ${trigger.dropLast(1)}"
            val outcome =
                MathPaletteEditor.insertRawWithShorthand(
                    TextFieldValue("$base\$", TextRange(base.length)),
                    trigger.last().toString(),
                )
            assertTrue("Expected expansion for $trigger", outcome is ShorthandOutcome.Expanded)
            val expanded = outcome as ShorthandOutcome.Expanded
            assertTrue(
                "Expected $trigger -> '$expectedPrefix', got '${expanded.replacement}'",
                expanded.replacement == expectedPrefix,
            )
        }

        // Sequential keystroke typing exercises 2-stage shorthandUpgrades (<->, <=>, |->).
        val upgradeSequences =
            listOf(
                "<->" to "\\leftrightarrow ",
                "<=>" to "\\Leftrightarrow ",
                "|->" to "\\mapsto ",
            )
        for ((seq, expectedFragment) in upgradeSequences) {
            var cur = TextFieldValue("\$a \$", TextRange(3))
            for (ch in seq) {
                cur = MathPaletteEditor.insertRawWithShorthand(cur, ch.toString()).result
            }
            assertTrue(
                "Expected sequential $seq -> '$expectedFragment', got '${cur.text}'",
                cur.text.contains(expectedFragment),
            )
        }

        // exitInlineTrailingSpace strips unescaped trailing space when exiting an inline $...$ span.
        val syntheticInlineSpan = MathSpan(0, 1, 3, 4, MathDelimKind.INLINE_DOLLAR, closed = true)
        val exited = MathPaletteEditor.exitInlineTrailingSpace("\$x \$", syntheticInlineSpan, 4)
        assertEquals("\$x\$", exited.text)
        assertEquals(TextRange(3), exited.selection)
        val preservedNonInline =
            MathPaletteEditor.exitInlineTrailingSpace(
                "\$\$x \$\$",
                MathSpan(0, 2, 4, 6, MathDelimKind.DISPLAY_DOLLAR, closed = true),
                6,
            )
        assertEquals("\$\$x \$\$", preservedNonInline.text)

        // insertCodeFence wraps/starts cleanly.
        val fenced = MathPaletteEditor.insertCodeFence(TextFieldValue("Note", TextRange(4)))
        assertTrue(fenced.text.contains("```\n") && fenced.text.contains("\n```"))

        // matchingDelimiterPair matches braces & parens accurately.
        val match = MathPaletteEditor.matchingDelimiterPair("(a + {b})", caret = 1)
        assertEquals(0 to 8, match)
        val innerMatch = MathPaletteEditor.matchingDelimiterPair("(a + {b})", caret = 6)
        assertEquals(5 to 7, innerMatch)

        // insertMathKeyWithSmart inserts outside math wrapped in $...$ and inside math directly.
        val fracKey = MathPalette.allKeysWithSecondaries.first { it.id == "frac" }
        val outsideOutcome = MathPaletteEditor.insertMathKeyWithSmart(TextFieldValue("", TextRange(0)), fracKey)
        assertTrue(outsideOutcome is ShorthandOutcome.Plain)
        val outsideText = (outsideOutcome as ShorthandOutcome.Plain).result.text
        assertTrue(outsideText.startsWith("\$") && outsideText.contains("\\frac{}{}"))

        // LatexMacroIndex includes disambiguated aliases/new macros.
        assertTrue(LatexMacroIndex.search("\\lrarr").any { it.command == "\\leftrightarrow" })
        assertTrue(LatexMacroIndex.search("\\iff").isNotEmpty())
    }

    @Test
    fun enterAndCanonicalMruAndWordRightInlineMathContracts() {
        // Enter at the end of inline `$x+y$` exits outside the closing `$` onto a new line.
        val endInline = MathPaletteEditor.insertNewline("\$x+y\$tail", TextRange(4))
        assertEquals("\$x+y\$\ntail", endInline.text)
        assertEquals(TextRange(6), endInline.selection)

        // Enter in the middle of `$a+b$` promotes cleanly to `$$...$$`.
        val midInline = MathPaletteEditor.insertNewline("\$a+b\$", TextRange(3))
        assertEquals("\$\$a+\nb\$\$", midInline.text)
        assertEquals(TextRange(5), midInline.selection)

        // Cross-span selection never throws StringIndexOutOfBoundsException.
        val crossSpan = MathPaletteEditor.insertNewline("prefix \$a+b\$ suffix", TextRange(3, 14))
        assertTrue(crossSpan.text.contains("\n"))

        // All alphabet math secondary IDs resolve canonically to persisted MathPalette keys.
        for (sec in NiroBoardController.mathSecondaryByChar.values) {
            val canonical = MathPalette.canonicalMruId(sec.id)
            assertNotNull("Expected canonical MRU ID for ${sec.id}", canonical)
            assertNotNull("Expected MathPalette key for $canonical", MathPalette.findKeyById(canonical!!))
        }
        assertEquals(null, MathPalette.canonicalMruId("does_not_exist"))

        // Word-right exiting `$abc |$` cleans the trailing space inside the closing `$` delimiter.
        val wordExit = moveWordRight(TextFieldValue("\$abc \$", TextRange(5)))
        assertEquals("\$abc\$", wordExit.text)
        assertEquals(TextRange(5), wordExit.selection)
    }

    @Test
    fun insertNewlineAtSpanInnerStartMovesWholeInlineSpanToNextLine() {
        val dollarAtStart = MathPaletteEditor.insertNewline("\$x\$", TextRange(1))
        assertEquals("\n\$x\$", dollarAtStart.text)
        assertEquals(TextRange(2), dollarAtStart.selection)
        val dollarSpans = MathSpanScanner.scanSpans(dollarAtStart.text, editingCaret = null)
        assertEquals(1, dollarSpans.size)
        assertEquals(MathDelimKind.INLINE_DOLLAR, dollarSpans[0].kind)
        assertFalse(dollarAtStart.text.substring(dollarSpans[0].innerStart, dollarSpans[0].innerEnd).contains('\n'))

        val prefixedDollar = MathPaletteEditor.insertNewline("a\$x\$", TextRange(2))
        assertEquals("a\n\$x\$", prefixedDollar.text)
        assertEquals(TextRange(3), prefixedDollar.selection)

        val parenAtStart = MathPaletteEditor.insertNewline("\\(x\\)", TextRange(2))
        assertEquals("\n\\(x\\)", parenAtStart.text)
        assertEquals(TextRange(3), parenAtStart.selection)
        val parenSpans = MathSpanScanner.scanSpans(parenAtStart.text, editingCaret = null)
        assertEquals(1, parenSpans.size)
        assertEquals(MathDelimKind.PAREN, parenSpans[0].kind)
        assertFalse(parenAtStart.text.substring(parenSpans[0].innerStart, parenSpans[0].innerEnd).contains('\n'))

        val prefixedParen = MathPaletteEditor.insertNewline("a\\(x\\)", TextRange(3))
        assertEquals("a\n\\(x\\)", prefixedParen.text)
        assertEquals(TextRange(4), prefixedParen.selection)
    }
}
