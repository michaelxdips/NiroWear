package com.nirowear.chat

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
        assertEquals("\$\\begin{cases} \\\\ \\end{cases}\$", cases.text)
        assertEquals(TextRange(15), cases.selection)
        val casesRow2 = MathPaletteEditor.jumpNextSlot(cases)
        val casesExit = MathPaletteEditor.jumpNextSlot(casesRow2)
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
}
