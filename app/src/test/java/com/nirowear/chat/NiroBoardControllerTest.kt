package com.nirowear.chat

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nirowear.data.formatConversationTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NiroBoardControllerTest {
    @Test
    fun smartPageSwitchingFollowsAllSixRulesAndManualOverride() {
        var state = NiroBoardPageState()
        assertEquals(NiroBoardPage.Alphabet, state.page)

        // Rule 4: opening a forceMathWrap template switches to Math(lastMathCategory) or KEYPAD from STRUCTURES.
        val fracKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.id == "frac" }
        val f0 = TextFieldValue("f(x) = ", TextRange(7))
        val f1 = MathPaletteEditor.insertKey(f0, fracKey)
        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.MathKeyInserted(fracKey, f0.text, 7, f1.text, f1.selection.min),
            )
        assertEquals(NiroBoardPage.Math(MathCategory.KEYPAD), state.page)

        // Rule 3: chaining digits/operators keeps Math page open.
        val oneKey = MathPalette.keysByCategory.getValue(MathCategory.KEYPAD).first { it.id == "1" }
        val f2 = MathPaletteEditor.insertKey(f1, oneKey)
        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.MathKeyInserted(oneKey, f1.text, f1.selection.min, f2.text, f2.selection.min),
            )
        assertTrue(state.page is NiroBoardPage.Math)

        // Slot jump to denominator stays inside Math.
        val f3 = MathPaletteEditor.jumpNextSlot(f2)
        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.SlotJumped(f2.text, f2.selection.min, f3.text, f3.selection.min),
            )
        assertTrue(state.page is NiroBoardPage.Math)

        // Fill denominator and exit last slot -> Rule 1 switches back to Alphabet.
        val twoKey = MathPalette.keysByCategory.getValue(MathCategory.KEYPAD).first { it.id == "2" }
        val f4 = MathPaletteEditor.insertKey(f3, twoKey)
        val f5 = MathPaletteEditor.jumpNextSlot(f4)
        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.SlotJumped(f4.text, f4.selection.min, f5.text, f5.selection.min),
            )
        assertEquals(NiroBoardPage.Alphabet, state.page)

        // Rule 2 (fixed): closing brackets inside `$...$` remain in Math so equations like `(a|b)*` can chain cleanly.
        state = state.copy(page = NiroBoardPage.Math(MathCategory.KEYPAD), manualOverrideInsideMath = null)
        val rparen = MathPalette.keysByCategory.getValue(MathCategory.KEYPAD).first { it.id == "rparen" }
        val innerBefore = "\$((a+b\$"
        val innerAfter = "\$((a+b)\$"
        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.MathKeyInserted(rparen, innerBefore, 6, innerAfter, 7),
            )
        assertTrue("Inner closing bracket must stay on Math", state.page is NiroBoardPage.Math)

        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.MathKeyInserted(rparen, innerAfter, 7, "\$((a+b))\$", 8),
            )
        assertTrue(
            "Closing bracket inside active math span must remain on Math for chaining operators",
            state.page is NiroBoardPage.Math,
        )
        state =
            NiroBoardController.reducePage(
                state,
                NiroBoardEvent.SlotJumped("\$((a+b))\$", 8, "\$((a+b))\$", 9),
            )
        assertEquals("Jumping past closing delimiter must return to Alphabet", NiroBoardPage.Alphabet, state.page)

        // Rule 5: manual ABC inside math pauses auto-switch until caret exits math.
        state = state.copy(page = NiroBoardPage.Math(MathCategory.GREEK), lastMathCategory = MathCategory.GREEK)
        state = NiroBoardController.reducePage(state, NiroBoardEvent.ManualToAlphabet("\$x+y\$", 2))
        assertEquals(NiroBoardPage.Alphabet, state.page)
        assertEquals(true, state.manualOverrideInsideMath)
        state = NiroBoardController.reducePage(state, NiroBoardEvent.CaretMoved("\$x+y\$", 3))
        assertEquals("Must respect manual override while still inside math", NiroBoardPage.Alphabet, state.page)
        state = NiroBoardController.reducePage(state, NiroBoardEvent.CaretMoved("\$x+y\$", 5))
        assertEquals(null, state.manualOverrideInsideMath)
        // Moving back inside math now auto-switches to lastMathCategory (GREEK).
        state = NiroBoardController.reducePage(state, NiroBoardEvent.CaretMoved("\$x+y\$", 2))
        assertEquals(NiroBoardPage.Math(MathCategory.GREEK), state.page)
    }

    @Test
    fun shiftAutoCapAndConversationTitleFormattingWork() {
        assertTrue(NiroBoardController.shouldAutoCapitalize("", 0))
        assertTrue(NiroBoardController.shouldAutoCapitalize("Hi. ", 4))
        assertTrue(NiroBoardController.shouldAutoCapitalize("Why? ", 5))
        assertTrue(NiroBoardController.shouldAutoCapitalize("Go! ", 4))
        assertFalse(NiroBoardController.shouldAutoCapitalize("Hi.", 3))
        assertFalse(NiroBoardController.shouldAutoCapitalize("Hello", 5))
        // #3: Never auto-capitalize inside math (e.g. `$n! |$` factorial).
        assertFalse(NiroBoardController.shouldAutoCapitalize("\$n! \$", 4))

        // #3: Tapping Shift during auto-cap suppresses capitalization explicitly until typing/navigation.
        val suppressedAtStart = NiroBoardController.toggleShift(ShiftMode.OFF, ShiftMode.ONCE, lock = false)
        assertEquals(ShiftMode.SUPPRESSED, suppressedAtStart)
        assertEquals(ShiftMode.OFF, NiroBoardController.effectiveShiftForDisplay(suppressedAtStart, "", 0))
        assertEquals('a', NiroBoardController.applyShift('a', ShiftMode.OFF))
        assertEquals(ShiftMode.OFF, NiroBoardController.nextShiftAfterLetter(suppressedAtStart))

        assertEquals('A', NiroBoardController.applyShift('a', ShiftMode.ONCE))
        assertEquals(ShiftMode.OFF, NiroBoardController.nextShiftAfterLetter(ShiftMode.ONCE))
        assertEquals(ShiftMode.LOCKED, NiroBoardController.nextShiftAfterLetter(ShiftMode.LOCKED))

        // #12: Closing `)` inside `\frac{(1+2)|}{}` stays on Math while `{}` remains open, and
        // Undo re-entering a math span restores the Math page.
        val mathFracState = NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.KEYPAD))
        val rparen = MathPalette.keysByCategory.getValue(MathCategory.KEYPAD).first { it.id == "rparen" }
        val fracClosedParen =
            NiroBoardController.reducePage(
                mathFracState,
                NiroBoardEvent.MathKeyInserted(
                    rparen,
                    beforeText = "\$\\frac{(1+2\$",
                    beforeCaret = 11,
                    afterText = "\$\\frac{(1+2)\$",
                    afterCaret = 12,
                ),
            )
        assertTrue("Outer braces still open in \\frac{(1+2)}{}", fracClosedParen.page is NiroBoardPage.Math)

        val undoIntoMath =
            NiroBoardController.reducePage(
                NiroBoardPageState(page = NiroBoardPage.Alphabet, lastMathCategory = MathCategory.GREEK),
                NiroBoardEvent.Deleted(
                    beforeText = "\$x\$+",
                    beforeCaret = 4,
                    afterText = "\$x\$",
                    afterCaret = 2,
                ),
            )
        assertEquals(NiroBoardPage.Math(MathCategory.GREEK), undoIntoMath.page)

        // F28 + F52: leading spaces/newlines trimmed, whitespace collapsed, emoji not split at 60 chars.
        assertEquals("New chat", formatConversationTitle("   \n\t  "))
        assertEquals("Hello world", formatConversationTitle("  \n Hello   world \n "))
        val withEmojiAt60 = "a".repeat(59) + "😀tail"
        val title = formatConversationTitle(withEmojiAt60, maxChars = 60)
        assertEquals(59, title.length)
        assertFalse(Character.isHighSurrogate(title.last()))
    }

    @Test
    fun punctuationLayerTogglesResetsAndExposesApostropheAndBangHints() {
        val row3Hints = NiroBoardController.qwertyRow3.associate { it.char to it.secondary }
        assertEquals("!", row3Hints['z'])
        assertEquals("'", row3Hints['x'])
        assertEquals("?", row3Hints['m'])

        val start = NiroBoardPageState()
        val punctOn = NiroBoardController.reducePage(start, NiroBoardEvent.TogglePunctuation)
        assertEquals(NiroBoardPage.Alphabet, punctOn.page)
        assertTrue(punctOn.punctuationLayer)

        val punctRow2 = NiroBoardController.punctRow2.associateBy { it.id }
        val punctRow3 = NiroBoardController.punctRow3.associateBy { it.id }
        assertEquals("*", punctRow2.getValue("p_star").insert)
        assertEquals("^", punctRow2.getValue("p_star").secondary)
        assertEquals("\"", punctRow2.getValue("p_apos").secondary)
        assertEquals("|", punctRow3.getValue("p_pipe").insert)
        assertEquals("≠", punctRow3.getValue("p_eq").secondary)

        val punctOff = NiroBoardController.reducePage(punctOn, NiroBoardEvent.TogglePunctuation)
        assertFalse(punctOff.punctuationLayer)

        val mathAuto = NiroBoardController.reducePage(punctOn, NiroBoardEvent.ManualToMath("hi", 2))
        assertEquals(NiroBoardPage.Math(MathCategory.KEYPAD), mathAuto.page)
        assertFalse(mathAuto.punctuationLayer)

        val fromMathToPunct = NiroBoardController.reducePage(mathAuto, NiroBoardEvent.TogglePunctuation)
        assertEquals(NiroBoardPage.Alphabet, fromMathToPunct.page)
        assertTrue(fromMathToPunct.punctuationLayer)

        val manualBackToLetters = NiroBoardController.reducePage(fromMathToPunct, NiroBoardEvent.ManualToAlphabet("hi", 2))
        assertEquals(NiroBoardPage.Alphabet, manualBackToLetters.page)
        assertFalse(manualBackToLetters.punctuationLayer)
    }

    @Test
    fun structuresFlowToKeypadOnTemplatesAndMathSmartQwertyMappingsAreComplete() {
        val supKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.id == "sup" }
        val structState = NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.STRUCTURES))
        val afterTemplate =
            NiroBoardController.reducePage(
                structState,
                NiroBoardEvent.MathKeyInserted(supKey, "\$a\$", 2, "\$a^{}\$", 4),
            )
        assertEquals(NiroBoardPage.Math(MathCategory.KEYPAD), afterTemplate.page)
        assertEquals(MathCategory.KEYPAD, afterTemplate.lastMathCategory)

        val cdotsKey = MathPalette.keysByCategory.getValue(MathCategory.STRUCTURES).first { it.id == "cdots" }
        val afterNonTemplate =
            NiroBoardController.reducePage(
                structState,
                NiroBoardEvent.MathKeyInserted(cdotsKey, "\$a\$", 2, "\$a\\cdots\$", 9),
            )
        assertEquals(NiroBoardPage.Math(MathCategory.STRUCTURES), afterNonTemplate.page)

        for (digitKey in NiroBoardController.qwertyRow1) {
            assertEquals(null, NiroBoardController.mathSecondaryFor(digitKey.char))
        }
        assertEquals("^{}", NiroBoardController.mathSecondaryFor('a')?.insert)
        assertEquals("_{}", NiroBoardController.mathSecondaryFor('s')?.insert)
        assertEquals("*", NiroBoardController.mathSecondaryFor('d')?.insert)
        assertEquals("/", NiroBoardController.mathSecondaryFor('f')?.insert)
        assertEquals("|", NiroBoardController.mathSecondaryFor('g')?.insert)
        assertEquals("=", NiroBoardController.mathSecondaryFor('z')?.insert)
        assertEquals("\\to", NiroBoardController.mathSecondaryFor('x')?.insert)
        assertEquals("\\{", NiroBoardController.mathSecondaryFor('c')?.insert)
        assertEquals("\\}", NiroBoardController.mathSecondaryFor('v')?.insert)
        assertEquals("\\in", NiroBoardController.mathSecondaryFor('n')?.insert)
        assertEquals("\\varepsilon", NiroBoardController.mathSecondaryFor('m')?.insert)
    }

    @Test
    fun punctuationRowsHaveZeroDuplicatesAndExposeAllRequiredProgrammingTokens() {
        val allPunct = NiroBoardController.punctRow1 + NiroBoardController.punctRow2 + NiroBoardController.punctRow3
        val seenIds = mutableSetOf<String>()
        val seenTokens = mutableSetOf<String>()
        for (key in allPunct) {
            assertTrue("duplicate punct id: ${key.id}", seenIds.add(key.id))
            assertTrue("duplicate punct primary insert: ${key.insert}", seenTokens.add(key.insert))
            key.secondary?.let { sec ->
                assertTrue("duplicate punct secondary token: $sec", seenTokens.add(sec))
            }
        }
        val enterKey = allPunct.single { it.id == "p_enter" }
        assertTrue(enterKey.isNewline)
        assertEquals("↵", enterKey.label)

        for (required in listOf("`", "```", "\n", "\\", "&", "'", "<", ">", "{", "}", "°")) {
            assertTrue("missing required token '$required' in punctRow1..3", required in seenTokens)
        }

        val mathA = NiroBoardController.mathSecondaryByChar.getValue('a')
        assertEquals("^{}", mathA.insert)
        assertTrue(mathA.forceMathWrap)
        val mathS = NiroBoardController.mathSecondaryByChar.getValue('s')
        assertEquals("_{}", mathS.insert)
        assertTrue(mathS.forceMathWrap)
    }

    @Test
    fun autoCapitalizeAndShiftLockTransitionsHandleNewlinesQuotesAndEdits() {
        // After newline and after fenced code block + newline
        assertTrue(NiroBoardController.shouldAutoCapitalize("hello\n", 6))
        assertTrue(NiroBoardController.shouldAutoCapitalize("hello\n  ", 8))
        val afterFence = "```kotlin\nval x = 1\n```\n"
        assertTrue(NiroBoardController.shouldAutoCapitalize(afterFence, afterFence.length))

        // After opening quote/apostrophe at start or after sentence end + space
        assertTrue(NiroBoardController.shouldAutoCapitalize("\"", 1))
        assertTrue(NiroBoardController.shouldAutoCapitalize("'", 1))
        assertTrue(NiroBoardController.shouldAutoCapitalize("Hi. \"", 5))
        assertTrue(NiroBoardController.shouldAutoCapitalize("Wait! '", 7))
        assertFalse(NiroBoardController.shouldAutoCapitalize("don'", 4))
        assertFalse(NiroBoardController.shouldAutoCapitalize("Hi \"", 4))

        // toggleShift state transitions including double-tap lock and nextShiftAfterEdit
        assertEquals(ShiftMode.ONCE, NiroBoardController.toggleShift(ShiftMode.OFF, ShiftMode.OFF, lock = false))
        assertEquals(ShiftMode.SUPPRESSED, NiroBoardController.toggleShift(ShiftMode.OFF, ShiftMode.ONCE, lock = false))
        assertEquals(
            ShiftMode.SUPPRESSED,
            NiroBoardController.toggleShift(ShiftMode.ONCE, ShiftMode.ONCE, lock = false),
        )
        assertEquals(ShiftMode.LOCKED, NiroBoardController.toggleShift(ShiftMode.OFF, ShiftMode.OFF, lock = true))
        assertEquals(ShiftMode.LOCKED, NiroBoardController.toggleShift(ShiftMode.ONCE, ShiftMode.ONCE, lock = true))
        assertEquals(ShiftMode.OFF, NiroBoardController.toggleShift(ShiftMode.LOCKED, ShiftMode.LOCKED, lock = true))
        assertEquals(ShiftMode.OFF, NiroBoardController.toggleShift(ShiftMode.LOCKED, ShiftMode.LOCKED, lock = false))

        assertEquals(ShiftMode.OFF, NiroBoardController.nextShiftAfterEdit(ShiftMode.SUPPRESSED))
        assertEquals(ShiftMode.LOCKED, NiroBoardController.nextShiftAfterEdit(ShiftMode.LOCKED))
        assertEquals(ShiftMode.ONCE, NiroBoardController.nextShiftAfterEdit(ShiftMode.ONCE))
        assertEquals(ShiftMode.OFF, NiroBoardController.nextShiftAfterEdit(ShiftMode.OFF))
    }

    @Test
    fun punctuationLayerAutoReturnsOnSpaceAndDeferredPageSwitchHoldsUntilSettle() {
        val punctState = NiroBoardPageState(page = NiroBoardPage.Alphabet, punctuationLayer = true)

        // Non-space punctuation keeps ?123 open
        val afterComma =
            NiroBoardController.reducePage(
                punctState,
                NiroBoardEvent.AlphabetTextInserted(",", "hi", 2, "hi,", 3),
            )
        assertTrue(afterComma.punctuationLayer)

        // Space and double-space-period auto-return from ?123 to letters
        val afterSpace =
            NiroBoardController.reducePage(
                punctState,
                NiroBoardEvent.AlphabetTextInserted(" ", "hi,", 3, "hi, ", 4),
            )
        assertFalse(afterSpace.punctuationLayer)
        assertEquals(NiroBoardPage.Alphabet, afterSpace.page)

        val afterPeriodSpace =
            NiroBoardController.reducePage(
                punctState,
                NiroBoardEvent.AlphabetTextInserted(". ", "hi ", 3, "hi. ", 4),
            )
        assertFalse(afterPeriodSpace.punctuationLayer)

        // BeginDeferredPageSwitch + continuous CaretMoved / Deleted gestures do not flip page mid-gesture
        var gestureState =
            NiroBoardPageState(
                page = NiroBoardPage.Math(MathCategory.KEYPAD),
                lastMathCategory = MathCategory.KEYPAD,
            )
        gestureState = NiroBoardController.reducePage(gestureState, NiroBoardEvent.BeginDeferredPageSwitch)
        assertTrue(gestureState.deferPageSwitch)

        gestureState =
            NiroBoardController.reducePage(
                gestureState,
                NiroBoardEvent.CaretMoved("hi \$x\$", caret = 1, fromContinuousGesture = true),
            )
        assertEquals(NiroBoardPage.Math(MathCategory.KEYPAD), gestureState.page)
        assertTrue(gestureState.deferPageSwitch)

        gestureState =
            NiroBoardController.reducePage(
                gestureState,
                NiroBoardEvent.Deleted("hi \$x\$", 4, "hi ", 3, fromContinuousGesture = true),
            )
        assertEquals(NiroBoardPage.Math(MathCategory.KEYPAD), gestureState.page)
        assertTrue(gestureState.deferPageSwitch)

        // SettleDeferredPageSwitch clears defer flag and syncs page to final caret position
        val settledOutside =
            NiroBoardController.reducePage(
                gestureState,
                NiroBoardEvent.SettleDeferredPageSwitch("hi \$x\$", caret = 1),
            )
        assertFalse(settledOutside.deferPageSwitch)
        assertEquals(NiroBoardPage.Alphabet, settledOutside.page)

        // Continuous gesture directly from Alphabet into math also defers until Settle
        val fromAlphaContinuous =
            NiroBoardController.reducePage(
                NiroBoardPageState(page = NiroBoardPage.Alphabet, lastMathCategory = MathCategory.GREEK),
                NiroBoardEvent.CaretMoved("hi \$x\$", caret = 4, fromContinuousGesture = true),
            )
        assertEquals(NiroBoardPage.Alphabet, fromAlphaContinuous.page)
        assertTrue(fromAlphaContinuous.deferPageSwitch)
        val settledInside =
            NiroBoardController.reducePage(
                fromAlphaContinuous,
                NiroBoardEvent.SettleDeferredPageSwitch("hi \$x\$", caret = 4),
            )
        assertFalse(settledInside.deferPageSwitch)
        assertEquals(NiroBoardPage.Math(MathCategory.GREEK), settledInside.page)

        // Accepting a \macro autocomplete suggestion keeps the user on Alphabet.
        val macroStaysAlphabet =
            NiroBoardController.reducePage(
                NiroBoardPageState(page = NiroBoardPage.Alphabet),
                NiroBoardEvent.MacroCompleted(
                    beforeText = "\$\\al\$",
                    beforeCaret = 4,
                    afterText = "\$\\alpha \$",
                    afterCaret = 9,
                ),
            )
        assertEquals(NiroBoardPage.Alphabet, macroStaysAlphabet.page)
    }
}
