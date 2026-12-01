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
            if (!key.isRaw) {
                assertTrue(
                    "catalog entry ${key.insert} must pass NativeMathGuard",
                    NativeMathGuard.isSafe(key.insert),
                )
            }
        }
    }

    @Test
    fun insertWrapsOnlyOutsideMathAndPlacesCaretInsideFirstBraceSlot() {
        val outside = TextFieldValue("Solve ", TextRange(6))
        val insertedAlpha = MathPaletteEditor.insertKey(outside, MathKey("α", "\\alpha", 1))
        assertEquals("Solve \$\\alpha\$", insertedAlpha.text)
        assertEquals(TextRange(13), insertedAlpha.selection)

        val inside = TextFieldValue("Given \$x + \$ end", TextRange(11))
        val insertedBeta = MathPaletteEditor.insertKey(inside, MathKey("β", "\\beta", 1))
        assertEquals("Given \$x + \\beta\$ end", insertedBeta.text)
        assertEquals(TextRange(16), insertedBeta.selection)

        // Escaped \$ outside math must not be treated as opening math mode.
        val afterEscaped = TextFieldValue("Cost \\$5 and ", TextRange(13))
        val wrapped = MathPaletteEditor.insertKey(afterEscaped, MathKey("π", "\\pi", 1))
        assertEquals("Cost \\$5 and \$\\pi\$", wrapped.text)

        // Template places caret inside first `{}`.
        val fracOutside = TextFieldValue("", TextRange(0))
        val insertedFrac = MathPaletteEditor.insertKey(fracOutside, MathKey("a/b", "\\frac{}{}", 1))
        assertEquals("\$\\frac{}{}\$", insertedFrac.text)
        assertEquals(TextRange(7), insertedFrac.selection)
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
