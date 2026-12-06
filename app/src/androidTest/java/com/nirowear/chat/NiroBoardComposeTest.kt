package com.nirowear.chat

import android.content.Intent
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.width
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.MainActivity
import com.nirowear.NiroApplication
import com.nirowear.ui.computeWatchMetrics
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NiroBoardComposeTest {
    @get:Rule(order = 0)
    val composeRule = createComposeRule()

    @After
    fun restoreSetting() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NiroApplication
        runBlocking { app.settings.setMathKeyboardEnabled(false) }
    }

    private fun awaitTag(tag: String) {
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
    }

    @Test
    fun mixedPromptCanBeTypedAndSentWithoutLeavingNiroBoard() {
        var field by mutableStateOf(TextFieldValue(""))
        var pageState by mutableStateOf(NiroBoardPageState())
        var sentCount by mutableIntStateOf(0)
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = field.text.isNotBlank(),
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { recordUndo, transform ->
                    val current = field
                    val next = transform(current)
                    if (next != current) {
                        if (recordUndo) undoStack.push(current)
                        field = next
                    }
                    current to next
                },
                onSwitchToSystemKeyboard = {},
                onSend = { sentCount++ },
            )
        }

        // Starts on Alphabet home page with auto-capitalization at index 0.
        awaitTag("niroboard_alpha_s")
        composeRule.onNodeWithTag("niroboard_alpha_s").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_o").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_l").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_v").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_e").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_space").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_x").performClick()

        // Switch to Math -> Struct -> sup (`$x^{}$`) -> 2 -> Tab exits back to Alphabet.
        composeRule.onNodeWithTag("niroboard_sigma").performClick()
        awaitTag("niroboard_cat_pick")
        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        composeRule.onNodeWithTag("niroboard_cat_structures").performClick()
        composeRule.onNodeWithTag("niroboard_key_sup").performClick()
        awaitTag("niroboard_cat_pick")
        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        composeRule.onNodeWithTag("niroboard_cat_keypad").performClick()
        composeRule.onNodeWithTag("niroboard_key_2").performClick()
        composeRule.onNodeWithTag("niroboard_next_slot").performClick()

        // Auto-switched back to Alphabet! Continue typing ` for ` then insert Greek α.
        composeRule.onNodeWithTag("niroboard_alpha_space").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("niroboard_alpha_f").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_o").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_r").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_space").performClick()

        composeRule.onNodeWithTag("niroboard_sigma").performClick()
        awaitTag("niroboard_cat_pick")
        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        composeRule.onNodeWithTag("niroboard_cat_greek").performClick()
        composeRule.onNodeWithTag("niroboard_key_alpha").performClick()

        composeRule.onNodeWithTag("niroboard_send").performClick()

        assertEquals("Solve x\$^{2}\$ for α", field.text)
        assertEquals(1, sentCount)
    }

    @Test
    fun noticeIsVisibleAndBusyStateBlocksEditsAndUndo() {
        var field by mutableStateOf(TextFieldValue("x", TextRange(1)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.KEYPAD)))
        var busy by mutableStateOf(true)
        var notice by mutableStateOf("Draft not saved")
        val undoStack = MathUndoStack().apply { push(TextFieldValue("", TextRange(0))) }

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = !busy && field.text.isNotBlank(),
                isEditing = false,
                isBusy = busy,
                notice = notice,
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { recordUndo, transform ->
                    if (busy) {
                        null
                    } else {
                        val current = field
                        val next = transform(current)
                        if (next != current) {
                            if (recordUndo) undoStack.push(current)
                            field = next
                        }
                        current to next
                    }
                },
                onSwitchToSystemKeyboard = {},
                onDismissNotice = { notice = "" },
                onSend = {},
            )
        }

        // F1 + #2: in-place Band 1 notice on Math without pushing Send off-screen.
        awaitTag("niroboard_notice")
        composeRule.onNodeWithTag("niroboard_notice").assertIsDisplayed()
        composeRule.onNodeWithText("Draft not saved").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_send").assertIsDisplayed()

        // F8 + F54 + #23: while busy, Undo and Repeatable Backspace are disabled and taps don't mutate.
        composeRule.onNodeWithTag("niroboard_undo").assertIsNotEnabled()
        composeRule.onNodeWithTag("niroboard_backspace").assertIsNotEnabled()
        composeRule.onNodeWithTag("niroboard_key_1").performClick()
        composeRule.waitForIdle()
        assertEquals("x", field.text)
        assertTrue(undoStack.canUndo)

        // Tap-to-dismiss clears notice cleanly and reveals draft preview.
        composeRule.onNodeWithTag("niroboard_notice").performClick()
        assertEquals("", notice)
        composeRule.onNodeWithTag("niroboard_draft").assertIsDisplayed()

        // Switching to Alphabet with a notice also keeps notice visible + Send in bounds.
        notice = "Save error"
        composeRule.onNodeWithTag("niroboard_abc").performClick()
        composeRule.onNodeWithTag("niroboard_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_send").assertIsDisplayed()

        busy = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("niroboard_undo").performClick()
        assertEquals("", field.text)
    }

    @Test
    fun editModePreservesSpacebarAndSendWithinBounds() {
        var field by mutableStateOf(TextFieldValue("hello", TextRange(5)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = true,
                isEditing = true,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { _, transform ->
                    val cur = field
                    val next = transform(cur)
                    field = next
                    cur to next
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        val dm = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        val minSpaceDp =
            computeAlphabetBoardMetrics(
                computeWatchMetrics(
                    widthDp = (dm.widthPixels / dm.density).toInt(),
                    heightDp = (dm.heightPixels / dm.density).toInt(),
                    isRound = true,
                ),
            ).spaceMinWidthDp

        val spaceNode =
            run {
                awaitTag("niroboard_alpha_space")
                composeRule.onNodeWithTag("niroboard_alpha_space").assertIsDisplayed().assertIsEnabled()
            }
        assertTrue(spaceNode.getUnclippedBoundsInRoot().width >= minSpaceDp - androidx.compose.ui.unit.Dp(1f))
        spaceNode.performClick()
        assertEquals("hello ", field.text)
        composeRule.onNodeWithTag("niroboard_sigma").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_send").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun shiftUncapCapsLockAndLongPressSecondaryDigitWork() {
        var field by mutableStateOf(TextFieldValue(""))
        var pageState by mutableStateOf(NiroBoardPageState())
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = false,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { _, transform ->
                    val cur = field
                    val next = transform(cur)
                    field = next
                    cur to next
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        // Tap Shift at index 0 to suppress auto-cap and type lowercase 'a'.
        awaitTag("niroboard_alpha_shift")
        composeRule.onNodeWithTag("niroboard_alpha_shift").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_a").performClick()
        // Long-press Shift for Caps Lock, then type two uppercase letters 'B', 'C'.
        composeRule.onNodeWithTag("niroboard_alpha_shift").performTouchInput { longClick() }
        composeRule.onNodeWithTag("niroboard_alpha_b").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_c").performClick()
        // Long-press 'q' inserts secondary digit '1'.
        composeRule.onNodeWithTag("niroboard_alpha_q").performTouchInput { longClick() }

        assertEquals("aBC1", field.text)
    }

    @Test
    fun backHandlerDismissesCategoryPickerWithoutLeavingMath() {
        var field by mutableStateOf(TextFieldValue(""))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.KEYPAD)))
        val undoStack = MathUndoStack()
        var backDispatcher: OnBackPressedDispatcher? = null

        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MathPaletteScreen(
                value = field,
                canSend = false,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { _, transform ->
                    val cur = field
                    val next = transform(cur)
                    field = next
                    cur to next
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        awaitTag("niroboard_cat_pick")
        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        composeRule.onNodeWithTag("niroboard_cat_greek").assertIsDisplayed()
        composeRule.runOnUiThread { backDispatcher!!.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("niroboard_cat_greek").fetchSemanticsNodes().isEmpty())
        assertTrue(pageState.page is NiroBoardPage.Math)
    }

    @Test
    fun keyPopupPunctuationLayerDoubleSpaceKeypadDigitsAndDraftReviewWork() {
        var field by mutableStateOf(TextFieldValue(""))
        var pageState by mutableStateOf(NiroBoardPageState())
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = field.text.isNotBlank(),
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { recordUndo, transform ->
                    val cur = field
                    val next = transform(cur)
                    if (recordUndo && next != cur) undoStack.push(cur)
                    field = next
                    cur to next
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        // Key-press magnification popup appears on pointer down and clears on release.
        awaitTag("niroboard_alpha_h")
        composeRule.onNodeWithTag("niroboard_alpha_h").performTouchInput { down(center) }
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithTag("niroboard_key_popup").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("niroboard_key_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_alpha_h").performTouchInput { up() }
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithTag("niroboard_key_popup").fetchSemanticsNodes().isEmpty()
        }

        composeRule.onNodeWithTag("niroboard_alpha_i").performClick()
        // Double-space converts "Hi " -> "Hi. " and auto-capitalizes the next letter.
        composeRule.onNodeWithTag("niroboard_alpha_space").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_space").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_x").performClick()

        // 1-tap ?12 layer inserts punctuation and digits, then returns cleanly via ABC.
        composeRule.onNodeWithTag("niroboard_punct").performClick()
        awaitTag("niroboard_alpha_p_apos")
        composeRule.onNodeWithTag("niroboard_alpha_p_apos").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_p_1").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_p_bang").performClick()
        composeRule.onNodeWithTag("niroboard_punct_abc").performClick()
        awaitTag("niroboard_alpha_q")
        assertEquals("Hi. X'1!", field.text)

        // Switching to Math 123 exposes 9 and 0 without scrolling.
        composeRule.onNodeWithTag("niroboard_sigma").performClick()
        awaitTag("niroboard_key_9")
        composeRule.onNodeWithTag("niroboard_key_9").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_key_0").assertIsDisplayed()

        // Tapping draft box opens Full Prompt Review overlay; Edit closes it, Clear is undoable.
        composeRule.onNodeWithTag("niroboard_draft").performClick()
        awaitTag("niroboard_review")
        composeRule.onNodeWithTag("niroboard_review_edit").performClick()
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithTag("niroboard_review").fetchSemanticsNodes().isEmpty()
        }

        composeRule.onNodeWithTag("niroboard_draft").performClick()
        awaitTag("niroboard_review")
        composeRule.onNodeWithTag("niroboard_review_clear").performClick()
        assertEquals("", field.text)
        composeRule.onNodeWithTag("niroboard_undo").performClick()
        assertEquals("Hi. X'1!", field.text)
    }

    @Test
    fun mathSmartQwertyPunctSecondariesAndKeypadHoldWorkWithoutPingPong() {
        var field by mutableStateOf(TextFieldValue(""))
        var pageState by mutableStateOf(NiroBoardPageState())
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = field.text.isNotBlank(),
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { recordUndo, transform ->
                    val cur = field
                    val next = transform(cur)
                    if (recordUndo && next != cur) undoStack.push(cur)
                    field = next
                    cur to next
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        // Enter $...$ on Alphabet, tap ABC to stay on Alphabet inside math, and type $a^{n}b^{n}$ without mode hops.
        awaitTag("niroboard_mode")
        composeRule.onNodeWithTag("niroboard_mode").performClick()
        awaitTag("niroboard_abc")
        composeRule.onNodeWithTag("niroboard_abc").performClick()
        awaitTag("niroboard_next_slot")
        composeRule.onNodeWithTag("niroboard_alpha_a").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_a").performTouchInput { longClick() }
        composeRule.onNodeWithTag("niroboard_alpha_n").performClick()
        composeRule.onNodeWithTag("niroboard_right").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_b").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_a").performTouchInput { longClick() }
        composeRule.onNodeWithTag("niroboard_alpha_n").performClick()
        composeRule.onNodeWithTag("niroboard_next_slot").performClick()
        awaitTag("niroboard_punct")
        assertEquals("\$a^{n}b^{n}\$", field.text)

        // Clear and test ?12 1-tap * / | plus hold ' -> ".
        field = TextFieldValue("")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("niroboard_punct").performClick()
        awaitTag("niroboard_alpha_p_star")
        composeRule.onNodeWithTag("niroboard_alpha_p_star").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_p_pipe").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_p_apos").performTouchInput { longClick() }
        assertEquals("*|\"", field.text)

        // Long-press Σ on Alphabet opens the 2x4 category picker directly.
        composeRule.onNodeWithTag("niroboard_punct_abc").performClick()
        awaitTag("niroboard_sigma")
        composeRule.onNodeWithTag("niroboard_sigma").performTouchInput { longClick() }
        awaitTag("niroboard_cat_greek")
        composeRule.onNodeWithTag("niroboard_cat_keypad").performClick()

        // Math 123 long-press secondaries: 8 -> *, 6 -> ^{}.
        awaitTag("niroboard_key_8")
        composeRule.onNodeWithTag("niroboard_key_8").performTouchInput { longClick() }
        composeRule.onNodeWithTag("niroboard_key_6").performTouchInput { longClick() }
        assertEquals("*|\"*\$^{}\$", field.text)
    }
}

@RunWith(AndroidJUnit4::class)
class NiroBoardMainActivityComposeTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @After
    fun restoreSetting() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NiroApplication
        runBlocking { app.settings.setMathKeyboardEnabled(false) }
    }

    @Test
    fun gboardFallbackPreservesExternalUndoAndImeSendWorks() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NiroApplication
        runBlocking { app.settings.setMathKeyboardEnabled(true) }
        ActivityScenario.launch<MainActivity>(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        ).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("reader_keyboard_input").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("reader_keyboard_input").performClick()

            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("niroboard_alpha_h").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("niroboard_alpha_h").performClick()
            composeRule.onNodeWithTag("niroboard_alpha_i").performClick()

            // Switch to system keyboard fallback, add external text, return to NiroBoard, Undo only reverts external edit (F2).
            composeRule.onNodeWithTag("niroboard_gboard").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("composer_field").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("composer_field").performTextReplacement("Hi there")
            composeRule.onNodeWithTag("composer_sigma").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("niroboard_undo").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("niroboard_undo").performClick()

            // Return to composer_field and verify "Hi" actually survived Undo before triggering IME Send.
            composeRule.onNodeWithTag("niroboard_gboard").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("composer_field").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("composer_field").assertTextEquals("Hi")
            composeRule.onNodeWithTag("composer_field").performImeAction()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("composer_field").fetchSemanticsNodes().isEmpty()
            }
        }
    }

    @Test
    fun composerSigmaOpensMathPageAndNiroBoardSendSubmits() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NiroApplication
        runBlocking { app.settings.setMathKeyboardEnabled(true) }
        ActivityScenario.launch<MainActivity>(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        ).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("reader_keyboard_input").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("reader_keyboard_input").performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("niroboard_gboard").fetchSemanticsNodes().isNotEmpty()
            }

            // Switch to Gboard, then tap Σ ("Open math symbols"): must open directly on Math page (#15).
            composeRule.onNodeWithTag("niroboard_gboard").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("composer_sigma").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("composer_sigma").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("niroboard_abc").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("niroboard_key_1").performClick()
            composeRule.onNodeWithTag("niroboard_send").assertIsDisplayed().performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("niroboard_send").fetchSemanticsNodes().isEmpty()
            }
        }
    }
}
