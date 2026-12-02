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
        for (key in MathPalette.allKeys) {
            assertTrue("missing description resource for ${key.label}", key.descriptionRes != 0)
            assertFalse("avoid \\lvert in ${key.insert}", key.insert.contains("\\lvert"))
            assertFalse("avoid \\rvert in ${key.insert}", key.insert.contains("\\rvert"))
            assertFalse("singleLine composer forbids newline in ${key.insert}", key.insert.contains('\n'))
            if (!key.isRaw) {
                assertTrue(
                    "catalog entry ${key.insert} must pass NativeMathGuard",
                    NativeMathGuard.isSafe(key.insert),
                )
            }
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

        val selAbs = MathPaletteEditor.insertKey(TextFieldValue("x", TextRange(0, 1)), MathKey("|x|", "\\left|\\right|", 1, forceMathWrap = true))
        assertEquals("\$\\left|x\\right|\$", selAbs.text)
        assertEquals(TextRange(15), selAbs.selection)

        // Empty |x| places caret between \left| and \right|, and jumpNextSlot exits math.
        val emptyAbs = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), MathKey("|x|", "\\left|\\right|", 1, forceMathWrap = true))
        assertEquals("\$\\left|\\right|\$", emptyAbs.text)
        assertEquals(TextRange(7), emptyAbs.selection)
        val exitedAbs = MathPaletteEditor.jumpNextSlot(TextFieldValue("\$\\left|x\\right|\$", TextRange(8)))
        assertEquals(TextRange(16), exitedAbs.selection)

        // Matrix/cases/aligned place caret in first cell and jump across & and \\.
        val matrixKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.label == "[M]" }
        val matrix = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), matrixKey)
        assertEquals("\$\\begin{pmatrix} & \\\\ & \\end{pmatrix}\$", matrix.text)
        assertEquals(TextRange(17), matrix.selection)
        val jumpedAmp = MathPaletteEditor.jumpNextSlot(matrix)
        assertEquals(TextRange(19), jumpedAmp.selection)
        val jumpedRow = MathPaletteEditor.jumpNextSlot(jumpedAmp)
        assertEquals(TextRange(22), jumpedRow.selection)

        val casesKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.label == "{.." }
        val cases = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), casesKey)
        assertEquals("\$\\begin{cases} \\\\ \\end{cases}\$", cases.text)
        assertEquals(TextRange(15), cases.selection)

        val alignedKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.label == "=" }
        val aligned = MathPaletteEditor.insertKey(TextFieldValue("", TextRange(0)), alignedKey)
        assertEquals("\$\\begin{aligned} &= \\\\ &= \\end{aligned}\$", aligned.text)
        assertEquals(TextRange(17), aligned.selection)
    }

    @Test
    fun toggleMathDelimitersActiveSpanWindowedPreviewAndUndoWork() {
        val wrappedSel = MathPaletteEditor.toggleMathDelimiters(TextFieldValue("x+1", TextRange(0, 3)))
        assertEquals("\$x+1\$", wrappedSel.text)
        assertEquals(TextRange(5), wrappedSel.selection)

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
    }

    @Test
    fun replaceSelectionMoveCaretJumpNextSlotBackspaceAndUndoStackWork() {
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

        val moved = MathPaletteEditor.moveCaret(TextFieldValue("abc", TextRange(2)), -1)
        assertEquals(TextRange(1), moved.selection)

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
        val limit = "\$" + "{".repeat(128) + "}".repeat(128) + "\$"
        assertTrue(NativeMathGuard.isSafe(limit.removeSurrounding("\$")))
        assertFalse(NativeMathGuard.isSafe("{".repeat(129) + "}".repeat(129)))
    }
}
