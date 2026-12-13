package com.nirowear.chat

import android.content.Intent
import android.content.res.Configuration
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.MainActivity
import com.nirowear.NiroApplication
import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ProviderType
import com.nirowear.provider.SecretValue
import com.nirowear.ui.computeWatchMetrics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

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
        // 1st tap arms the 2-tap Clear? guard without wiping the draft.
        composeRule.onNodeWithTag("niroboard_review_clear").performClick()
        composeRule.onNodeWithText("Clear?").assertIsDisplayed()
        assertEquals("Hi. X'1!", field.text)
        // 2nd tap clears the draft and closes review; Undo restores it.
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

        // Clear and test ?12 1-tap * / | plus hold ' -> smart pair "".
        field = TextFieldValue("")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("niroboard_punct").performClick()
        awaitTag("niroboard_alpha_p_star")
        composeRule.onNodeWithTag("niroboard_alpha_p_star").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_p_pipe").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_p_apos").performTouchInput { longClick() }
        assertEquals("*|\"\"", field.text)
        assertEquals(TextRange(3), field.selection)
        composeRule.onNodeWithTag("niroboard_right").performClick()
        assertEquals(TextRange(4), field.selection)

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
        assertEquals("*|\"\"*\$^{}\$", field.text)
    }

    private class NiroBoardHarness(
        initialField: TextFieldValue = TextFieldValue(""),
        initialPageState: NiroBoardPageState = NiroBoardPageState(),
    ) {
        var field by mutableStateOf(initialField)
        var pageState by mutableStateOf(initialPageState)
        var mruIds by mutableStateOf<List<String>>(emptyList())
        var sentCount by mutableIntStateOf(0)
        val undoStack = MathUndoStack()
        val pagesWhileDeferred = mutableListOf<NiroBoardPage>()
    }

    private fun setNiroBoardContent(
        harness: NiroBoardHarness,
        isEditing: Boolean = false,
        widthDp: Int? = null,
        heightDp: Int? = null,
        isRound: Boolean? = null,
        fontScale: Float? = null,
    ) {
        composeRule.setContent {
            val baseConfig = LocalConfiguration.current
            val baseDensity = LocalDensity.current
            val overrideConfig =
                remember(baseConfig, widthDp, heightDp, isRound) {
                    if (widthDp == null && heightDp == null && isRound == null) {
                        baseConfig
                    } else {
                        Configuration(baseConfig).apply {
                            widthDp?.let { screenWidthDp = it }
                            heightDp?.let { screenHeightDp = it }
                            isRound?.let { round ->
                                screenLayout =
                                    (screenLayout and Configuration.SCREENLAYOUT_ROUND_MASK.inv()) or
                                    if (round) {
                                        Configuration.SCREENLAYOUT_ROUND_YES
                                    } else {
                                        Configuration.SCREENLAYOUT_ROUND_NO
                                    }
                            }
                        }
                    }
                }
            val overrideDensity =
                remember(baseDensity, fontScale) {
                    if (fontScale == null) {
                        baseDensity
                    } else {
                        Density(density = baseDensity.density, fontScale = fontScale)
                    }
                }
            CompositionLocalProvider(
                LocalConfiguration provides overrideConfig,
                LocalDensity provides overrideDensity,
            ) {
                val containerModifier =
                    if (widthDp != null && heightDp != null) {
                        Modifier.size(widthDp.dp, heightDp.dp)
                    } else {
                        Modifier
                    }
                Box(modifier = containerModifier) {
                    MathPaletteScreen(
                        value = harness.field,
                        canSend = harness.field.text.isNotBlank(),
                        isEditing = isEditing,
                        isBusy = false,
                        notice = "",
                        undoStack = harness.undoStack,
                        pageState = harness.pageState,
                        mruIds = harness.mruIds,
                        onRecordMru = { keyId ->
                            harness.mruIds = MathMruCatalog.recordUsage(harness.mruIds, keyId)
                        },
                        onPageStateChange = { next ->
                            if (next.deferPageSwitch) {
                                harness.pagesWhileDeferred += next.page
                            }
                            harness.pageState = next
                        },
                        onTransformField = { recordUndo, transform ->
                            val cur = harness.field
                            val next = transform(cur)
                            if (next != cur) {
                                if (recordUndo) {
                                    harness.undoStack.pushEdit(cur, UndoEditKind.EXTERNAL)
                                }
                                harness.field = next
                            }
                            cur to next
                        },
                        onSwitchToSystemKeyboard = {},
                        onSend = { harness.sentCount++ },
                    )
                }
            }
        }
    }

    @Test
    fun spacebarHorizontalScrubMovesCaretWithoutPageFlickerAndLongPressInsertsNewline() {
        val harness =
            NiroBoardHarness(
                initialField = TextFieldValue("hi \$abcdef\$", TextRange(11)),
                initialPageState = NiroBoardPageState(page = NiroBoardPage.Alphabet),
            )
        setNiroBoardContent(harness)

        awaitTag("niroboard_alpha_space")
        val density = composeRule.density
        val dragStepPx = with(density) { 12.dp.toPx() }
        val slopPx = with(density) { 10.dp.toPx() }
        harness.pagesWhileDeferred.clear()

        composeRule.onNodeWithTag("niroboard_alpha_space").performTouchInput {
            val startX = width * 0.9f
            down(Offset(startX, centerY))
            advanceEventTime(30L)
            moveTo(Offset(startX - slopPx - dragStepPx, centerY))
            advanceEventTime(25L)
            for (step in 2..5) {
                moveTo(Offset(startX - slopPx - dragStepPx * step, centerY))
                advanceEventTime(25L)
            }
        }
        composeRule.waitUntil(3_000) {
            harness.pageState.deferPageSwitch && harness.field.selection.min <= 9
        }
        assertTrue(
            "Spacebar scrub must stay on Alphabet without page flicker while dragging",
            harness.pagesWhileDeferred.all { it == NiroBoardPage.Alphabet },
        )
        composeRule.onNodeWithTag("niroboard_alpha_space").assertIsDisplayed()

        composeRule.onNodeWithTag("niroboard_alpha_space").performTouchInput { up() }
        composeRule.waitUntil(3_000) { !harness.pageState.deferPageSwitch }
        assertTrue(
            "Releasing scrub inside \$abcdef\$ must settle on Math page, caret=${harness.field.selection}",
            harness.pageState.page is NiroBoardPage.Math,
        )

        // Reset outside math and verify long-press spacebar inserts newline.
        harness.field = TextFieldValue("hi", TextRange(2))
        harness.pageState = NiroBoardPageState(page = NiroBoardPage.Alphabet)
        awaitTag("niroboard_alpha_space")

        composeRule.onNodeWithTag("niroboard_alpha_space").performTouchInput {
            down(center)
            advanceEventTime(480L)
            moveTo(center + Offset(1f, 0f))
        }
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithTag("niroboard_key_popup").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("niroboard_alpha_space").performTouchInput { up() }
        composeRule.waitUntil(3_000) { harness.field.text == "hi\n" }
        assertEquals(TextRange(3), harness.field.selection)

        // Punctuation layer `↵` key inserts newline directly and exposes localized "New line" label.
        composeRule.onNodeWithTag("niroboard_punct").performClick()
        awaitTag("niroboard_alpha_p_enter")
        composeRule.onNodeWithContentDescription("New line").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_alpha_p_enter").performClick()
        composeRule.waitForIdle()
        assertEquals("hi\n\n", harness.field.text)
        composeRule.onNodeWithTag("niroboard_punct_abc").performClick()
        awaitTag("niroboard_alpha_m")

        // Alphabet Row 3 rightmost key (`m`) must not have its tap stolen by neighboring `⌫` (auto-caps after `\n` yields `M`).
        composeRule.onNodeWithTag("niroboard_alpha_m").performClick()
        composeRule.waitForIdle()
        assertEquals("hi\n\nM", harness.field.text)

        // Math page long-press on `⇥` inserts newline when outside a matrix environment.
        composeRule.onNodeWithTag("niroboard_sigma").performClick()
        awaitTag("niroboard_next_slot")
        composeRule.onNodeWithTag("niroboard_next_slot").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals("hi\n\nM\n", harness.field.text)
    }

    @Test
    fun macroAutocompleteCompletesPrefixAndPlacesCaretWithoutGrowingHeight() {
        val harness = NiroBoardHarness()
        setNiroBoardContent(harness)

        awaitTag("niroboard_root")
        val initialHeight = composeRule.onNodeWithTag("niroboard_root").getUnclippedBoundsInRoot().height

        // Enter math mode, switch to Alphabet, insert `\`, type `fr` -> Band 2 shows `\frac` chip.
        composeRule.onNodeWithTag("niroboard_mode").performClick()
        composeRule.onNodeWithTag("niroboard_abc").performClick()
        composeRule.onNodeWithTag("niroboard_mode").performTouchInput { longClick() }
        awaitTag("niroboard_alpha_f")
        composeRule.onNodeWithTag("niroboard_alpha_f").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_r").performClick()

        awaitTag("macro_chip_\\frac")
        composeRule.onNodeWithTag("macro_chip_\\frac").assertIsDisplayed()
        assertEquals(
            initialHeight,
            composeRule.onNodeWithTag("niroboard_root").getUnclippedBoundsInRoot().height,
        )

        composeRule.onNodeWithTag("macro_chip_\\frac").performClick()
        assertEquals("\$\\frac{}{}\$", harness.field.text)
        assertEquals(TextRange(7), harness.field.selection)
        assertEquals(
            initialHeight,
            composeRule.onNodeWithTag("niroboard_root").getUnclippedBoundsInRoot().height,
        )

        // Inside numerator slot, already still on Alphabet (MacroCompleted); type `\al` and accept `\alpha`.
        composeRule.onNodeWithTag("niroboard_mode").performTouchInput { longClick() }
        composeRule.onNodeWithTag("niroboard_alpha_a").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_l").performClick()

        awaitTag("macro_chip_\\alpha")
        composeRule.onNodeWithTag("macro_chip_\\alpha").performClick()
        assertEquals("\$\\frac{\\alpha}{}\$", harness.field.text)
        assertEquals(TextRange(13), harness.field.selection)
    }

    @Test
    fun environmentChipsInsertMatrixCellAndRowSeparators() {
        val harness = NiroBoardHarness()
        setNiroBoardContent(harness)

        awaitTag("niroboard_sigma")
        composeRule.onNodeWithTag("niroboard_sigma").performClick()
        awaitTag("niroboard_cat_pick")
        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        composeRule.onNodeWithTag("niroboard_cat_structures").performClick()
        composeRule.onNodeWithTag("niroboard_grid").performScrollToNode(hasTestTag("niroboard_key_bmatrix"))
        composeRule.onNodeWithTag("niroboard_key_bmatrix").performClick()

        awaitTag("niroboard_env_cell")
        composeRule.onNodeWithTag("niroboard_env_cell").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_env_row").assertIsDisplayed()

        composeRule.onNodeWithTag("niroboard_key_1").performClick()
        composeRule.onNodeWithTag("niroboard_env_cell").performClick()
        composeRule.onNodeWithTag("niroboard_key_2").performClick()
        composeRule.onNodeWithTag("niroboard_env_row").performClick()

        assertEquals("\$\\begin{bmatrix} 1 & 2 \\\\ & \\\\ & \\end{bmatrix}\$", harness.field.text)

        // Chips remain available in Band 2 when switching to Alphabet inside pmatrix/bmatrix.
        composeRule.onNodeWithTag("niroboard_abc").performClick()
        awaitTag("niroboard_env_cell")
        composeRule.onNodeWithTag("niroboard_env_cell").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_env_row").assertIsDisplayed()
    }

    @Test
    fun categoryPickerMruRowRendersFiveChipsAndUpdatesOrder() {
        val harness =
            NiroBoardHarness(
                initialPageState = NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.KEYPAD)),
            )
        // Standard 466x466 @ 320dpi (233x233dp) round dial exposes 3rd MRU row.
        setNiroBoardContent(harness, widthDp = 233, heightDp = 233, isRound = true)

        awaitTag("niroboard_cat_pick")
        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        for (defaultId in MathMruCatalog.defaultFallbackIds) {
            composeRule.onNodeWithTag("niroboard_mru_$defaultId").assertIsDisplayed()
        }

        // Insert α from Greek -> MRU updates and puts α first among 5 MRU chips.
        composeRule.onNodeWithTag("niroboard_cat_greek").performClick()
        composeRule.onNodeWithTag("niroboard_key_alpha").performClick()
        assertEquals(listOf("alpha"), harness.mruIds)

        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        awaitTag("niroboard_mru_alpha")
        composeRule.onNodeWithTag("niroboard_mru_alpha").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_mru_frac").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_mru_sqrt").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_mru_sup").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_mru_sub").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("niroboard_mru_sum").fetchSemanticsNodes().isEmpty())

        // Tapping MRU sqrt inserts template and moves sqrt to front of MRU.
        composeRule.onNodeWithTag("niroboard_mru_sqrt").performClick()
        assertEquals("α\$\\sqrt{}\$", harness.field.text)
        assertEquals(listOf("sqrt", "alpha"), harness.mruIds)
    }

    @Test
    fun draftReviewOverlaySupportsPreviewSourceCaretNavAndTwoTapClearGuard() {
        val sample = "Alpha \$x^2\$ omega"
        val harness = NiroBoardHarness(initialField = TextFieldValue(sample, TextRange(sample.length)))
        setNiroBoardContent(harness)

        awaitTag("niroboard_draft")
        composeRule.onNodeWithTag("niroboard_draft").performClick()
        awaitTag("niroboard_review")

        composeRule.onNodeWithTag("niroboard_review_mode_preview").assertIsSelected()
        composeRule.onNodeWithTag("niroboard_review_mode_source").assertIsNotSelected()

        // Switch to SOURCE mode and tap text to move caret before end.
        composeRule.onNodeWithTag("niroboard_review_mode_source").performClick()
        composeRule.onNodeWithTag("niroboard_review_mode_source").assertIsSelected()
        composeRule.onNodeWithTag("niroboard_review_home").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("niroboard_review_end").assertIsDisplayed().assertIsNotEnabled()

        composeRule.onNodeWithText(sample).performTouchInput {
            click(Offset(width * 0.15f, centerY))
        }
        composeRule.waitUntil(3_000) { harness.field.selection.min < sample.length }
        composeRule.onNodeWithTag("niroboard_review_end").assertIsEnabled()

        // Jump to start [⇤] and end [⇥].
        composeRule.onNodeWithTag("niroboard_review_home").performClick()
        assertEquals(TextRange(0), harness.field.selection)
        composeRule.onNodeWithTag("niroboard_review_home").assertIsNotEnabled()
        composeRule.onNodeWithTag("niroboard_review_end").assertIsEnabled()

        composeRule.onNodeWithTag("niroboard_review_end").performClick()
        assertEquals(TextRange(sample.length), harness.field.selection)
        composeRule.onNodeWithTag("niroboard_review_end").assertIsNotEnabled()

        // Switch back to PREVIEW mode.
        composeRule.onNodeWithTag("niroboard_review_mode_preview").performClick()
        composeRule.onNodeWithTag("niroboard_review_mode_preview").assertIsSelected()
        assertTrue(composeRule.onAllNodesWithTag("niroboard_review_home").fetchSemanticsNodes().isEmpty())

        // 2-tap Clear? guard keeps draft on 1st tap and clears on 2nd tap.
        composeRule.onNodeWithTag("niroboard_review_clear").performClick()
        composeRule.onNodeWithText("Clear?").assertIsDisplayed()
        assertEquals(sample, harness.field.text)
        composeRule.onNodeWithTag("niroboard_review").assertIsDisplayed()

        composeRule.onNodeWithTag("niroboard_review_clear").performClick()
        assertEquals("", harness.field.text)
        composeRule.waitUntil(3_000) {
            composeRule.onAllNodesWithTag("niroboard_review").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun continuousHoldBackspaceLeftAndRightAcrossDelimiterSettleCleanly() {
        val harness =
            NiroBoardHarness(
                initialField = TextFieldValue("hi \$abcdefghijkl\$", TextRange(17)),
                initialPageState = NiroBoardPageState(page = NiroBoardPage.Alphabet),
            )
        setNiroBoardContent(harness)

        // 1. Hold ← from outside math across `$` into `$abcdefghijkl$`: no mid-hold flip, settles to Math.
        awaitTag("niroboard_left")
        harness.pagesWhileDeferred.clear()
        composeRule.onNodeWithTag("niroboard_left").performTouchInput { down(center) }
        composeRule.waitUntil(3_000) {
            harness.pageState.deferPageSwitch && harness.field.selection.min in 5..14
        }
        assertTrue(
            "Hold ← must not flip page mid-gesture",
            harness.pagesWhileDeferred.all { it == NiroBoardPage.Alphabet },
        )
        composeRule.onNodeWithTag("niroboard_left").performTouchInput { up() }
        composeRule.waitUntil(3_000) { !harness.pageState.deferPageSwitch }
        assertTrue("Final page after releasing ← inside math must be Math", harness.pageState.page is NiroBoardPage.Math)

        // 2. Hold → from inside `$ab$` out into prose: no mid-hold flip, settles to Alphabet.
        harness.field = TextFieldValue("hi \$ab\$ mnopqrstuvwxyz", TextRange(5))
        harness.pageState = NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.KEYPAD))
        awaitTag("niroboard_right")
        harness.pagesWhileDeferred.clear()
        composeRule.onNodeWithTag("niroboard_right").performTouchInput { down(center) }
        composeRule.waitUntil(3_000) {
            harness.pageState.deferPageSwitch && harness.field.selection.min >= 9
        }
        assertTrue(
            "Hold → must not flip page mid-gesture",
            harness.pagesWhileDeferred.all { it is NiroBoardPage.Math },
        )
        composeRule.onNodeWithTag("niroboard_right").performTouchInput { up() }
        composeRule.waitUntil(3_000) { !harness.pageState.deferPageSwitch }
        assertEquals(NiroBoardPage.Alphabet, harness.pageState.page)

        // 3. Hold ⌫ from inside `$ab$` across `$` into prose: no mid-hold flip, settles to Alphabet.
        harness.field = TextFieldValue("hello world \$ab\$", TextRange(15))
        harness.pageState = NiroBoardPageState(page = NiroBoardPage.Math(MathCategory.KEYPAD))
        awaitTag("niroboard_backspace")
        harness.pagesWhileDeferred.clear()
        composeRule.onNodeWithTag("niroboard_backspace").performTouchInput { down(center) }
        composeRule.waitUntil(3_000) {
            harness.pageState.deferPageSwitch && harness.field.text.length <= 10
        }
        assertTrue(
            "Hold ⌫ must not flip page mid-gesture",
            harness.pagesWhileDeferred.all { it is NiroBoardPage.Math },
        )
        composeRule.onNodeWithTag("niroboard_backspace").performTouchInput { up() }
        composeRule.waitUntil(3_000) { !harness.pageState.deferPageSwitch }
        assertEquals(NiroBoardPage.Alphabet, harness.pageState.page)
    }

    @Test
    fun longPressUndoTriggersRedoAndDoubleTapShiftTriggersCapsLock() {
        val harness = NiroBoardHarness()
        setNiroBoardContent(harness)

        awaitTag("niroboard_alpha_a")
        composeRule.onNodeWithTag("niroboard_alpha_a").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_space").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_b").performClick()
        assertEquals("A b", harness.field.text)

        // Undo shows ↷ redo badge; long-press ↶ performs Redo.
        composeRule.onNodeWithTag("niroboard_undo").performClick()
        assertEquals("A ", harness.field.text)
        assertTrue(harness.undoStack.canRedo)
        composeRule.onNodeWithText("↷").assertIsDisplayed()

        composeRule.onNodeWithTag("niroboard_undo").performTouchInput { longClick() }
        assertEquals("A b", harness.field.text)

        // Double-tap Shift locks Caps Lock (`⇪`), next tap turns it off.
        composeRule.onNodeWithTag("niroboard_alpha_shift").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_shift").performClick()
        composeRule.onNodeWithText("⇪").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_alpha_c").performClick()
        composeRule.onNodeWithTag("niroboard_alpha_d").performClick()
        assertEquals("A bCD", harness.field.text)

        composeRule.onNodeWithTag("niroboard_alpha_shift").performClick()
        composeRule.onNodeWithText("⇧").assertIsDisplayed()
        composeRule.onNodeWithTag("niroboard_alpha_e").performClick()
        assertEquals("A bCDe", harness.field.text)
    }

    @Test
    fun squareDialAndLargeFontScaleRenderWithoutClipping() {
        val harness = NiroBoardHarness()
        setNiroBoardContent(
            harness = harness,
            widthDp = 210,
            heightDp = 210,
            isRound = false,
            fontScale = 1.5f,
        )

        awaitTag("niroboard_root")
        val rootBounds = composeRule.onNodeWithTag("niroboard_root").getUnclippedBoundsInRoot()

        fun assertTagsUnclippedAndTappable(
            tags: List<String>,
            minWidthDp: Dp = 16.dp,
            minHeightDp: Dp = 20.dp,
        ) {
            for (tag in tags) {
                val node = composeRule.onNodeWithTag(tag)
                node.assertIsDisplayed()
                val bounds = node.getUnclippedBoundsInRoot()
                assertTrue("$tag left clipped: $bounds vs $rootBounds", bounds.left >= rootBounds.left - 0.5.dp)
                assertTrue("$tag right clipped: $bounds vs $rootBounds", bounds.right <= rootBounds.right + 0.5.dp)
                assertTrue("$tag top clipped: $bounds vs $rootBounds", bounds.top >= rootBounds.top - 0.5.dp)
                assertTrue("$tag bottom clipped: $bounds vs $rootBounds", bounds.bottom <= rootBounds.bottom + 0.5.dp)
                assertTrue("$tag too narrow: ${bounds.width}", bounds.width >= minWidthDp)
                assertTrue("$tag too short: ${bounds.height}", bounds.height >= minHeightDp)
            }
        }

        assertTagsUnclippedAndTappable(
            listOf(
                "niroboard_draft",
                "niroboard_gboard",
                "niroboard_left",
                "niroboard_right",
                "niroboard_undo",
                "niroboard_punct",
                "niroboard_mode",
                "niroboard_alpha_q",
                "niroboard_alpha_p",
                "niroboard_alpha_a",
                "niroboard_alpha_l",
                "niroboard_alpha_shift",
                "niroboard_alpha_z",
                "niroboard_alpha_m",
                "niroboard_backspace",
                "niroboard_sigma",
                "niroboard_alpha_space",
                "niroboard_send",
            ),
        )

        composeRule.onNodeWithTag("niroboard_alpha_q").performClick()
        assertEquals("Q", harness.field.text)

        composeRule.onNodeWithTag("niroboard_sigma").performClick()
        awaitTag("niroboard_cat_pick")
        assertTagsUnclippedAndTappable(
            listOf(
                "niroboard_mode",
                "niroboard_draft",
                "niroboard_gboard",
                "niroboard_cat_prev",
                "niroboard_cat_pick",
                "niroboard_cat_next",
                "niroboard_key_1",
                "niroboard_key_0",
                "niroboard_left",
                "niroboard_right",
                "niroboard_next_slot",
                "niroboard_backspace",
                "niroboard_undo",
                "niroboard_abc",
                "niroboard_send",
            ),
        )

        composeRule.onNodeWithTag("niroboard_cat_pick").performClick()
        awaitTag("niroboard_cat_greek")
        assertTagsUnclippedAndTappable(
            MathCategory.entries.map { "niroboard_cat_${it.name.lowercase()}" } +
                MathMruCatalog.defaultFallbackIds.map { "niroboard_mru_$it" },
        )
    }

    @Test
    fun backspaceSmartPairDeletesEmptyTemplatesAtomically() {
        var field by mutableStateOf(TextFieldValue("\$\\frac{}{}\$", TextRange(7)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = true,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { recordUndo, transform ->
                    val before = field
                    val after = transform(before)
                    if (after != before) {
                        if (recordUndo) undoStack.push(before)
                        field = after
                    }
                    before to after
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        awaitTag("niroboard_backspace")
        composeRule.onNodeWithTag("niroboard_backspace").performClick()
        composeRule.waitForIdle()
        assertEquals("\$\$", field.text)
    }

    @Test
    fun twoFingerRolloverOnAlphabetCommitsBothKeys() {
        var field by mutableStateOf(TextFieldValue(""))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = true,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { recordUndo, transform ->
                    val before = field
                    val after = transform(before)
                    if (after != before) {
                        if (recordUndo) undoStack.push(before)
                        field = after
                    }
                    before to after
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        awaitTag("niroboard_alpha_a")
        val aBounds = composeRule.onNodeWithTag("niroboard_alpha_a").getUnclippedBoundsInRoot()
        val sBounds = composeRule.onNodeWithTag("niroboard_alpha_s").getUnclippedBoundsInRoot()
        val rootBounds = composeRule.onNodeWithTag("niroboard_root").getUnclippedBoundsInRoot()

        val density = composeRule.density
        val aOffset =
            with(density) {
                Offset(
                    ((aBounds.left + aBounds.right) / 2 - rootBounds.left).toPx(),
                    ((aBounds.top + aBounds.bottom) / 2 - rootBounds.top).toPx(),
                )
            }
        val sOffset =
            with(density) {
                Offset(
                    ((sBounds.left + sBounds.right) / 2 - rootBounds.left).toPx(),
                    ((sBounds.top + sBounds.bottom) / 2 - rootBounds.top).toPx(),
                )
            }

        composeRule.onNodeWithTag("niroboard_root").performTouchInput {
            down(pointerId = 0, position = aOffset)
            advanceEventTime(30)
            down(pointerId = 1, position = sOffset)
            advanceEventTime(30)
            up(pointerId = 0)
            advanceEventTime(30)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertEquals("As", field.text)
    }

    @Test
    fun narrow180DpBand2ShowsAllQuickPillsWithoutOverlap() {
        var field by mutableStateOf(TextFieldValue("\$\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}\$", TextRange(20)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()

        composeRule.setContent {
            val baseConfig = LocalConfiguration.current
            val narrowConfig =
                remember(baseConfig) {
                    Configuration(baseConfig).apply {
                        screenWidthDp = 180
                        screenHeightDp = 220
                    }
                }
            CompositionLocalProvider(LocalConfiguration provides narrowConfig) {
                Box(Modifier.size(180.dp, 220.dp)) {
                    MathPaletteScreen(
                        value = field,
                        canSend = true,
                        isEditing = false,
                        isBusy = false,
                        notice = "",
                        undoStack = undoStack,
                        pageState = pageState,
                        onPageStateChange = { pageState = it },
                        onTransformField = { _, transform ->
                            val before = field
                            val after = transform(before)
                            field = after
                            before to after
                        },
                        onSwitchToSystemKeyboard = {},
                        onSend = {},
                    )
                }
            }
        }

        val band2Tags =
            listOf(
                "niroboard_mode",
                "niroboard_env_cell",
                "niroboard_env_row",
                "niroboard_next_slot",
                "niroboard_left",
                "niroboard_right",
                "niroboard_undo",
            )
        for (tag in band2Tags) {
            awaitTag(tag)
            val b = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("$tag width must be positive", b.width > 0.dp)
            assertTrue("$tag right edge must not clip 180dp", b.right <= 181.dp)
        }
    }

    @Test
    fun macroChipsHaveUniqueTagsAndCompletionStaysOnAlphabet() {
        var field by mutableStateOf(TextFieldValue("\$\\al\$", TextRange(4)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = true,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { _, transform ->
                    val before = field
                    val after = transform(before)
                    field = after
                    before to after
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        val matches = LatexMacroIndex.search("\\al")
        assertTrue(matches.isNotEmpty())
        val firstTag = "macro_chip_${matches.first().id}"
        awaitTag(firstTag)
        for (entry in matches.take(3)) {
            assertEquals(
                "Expected unique testTag for ${entry.id}",
                1,
                composeRule.onAllNodesWithTag("macro_chip_${entry.id}").fetchSemanticsNodes().size,
            )
        }
        composeRule.onNodeWithTag(firstTag).performClick()
        composeRule.waitForIdle()
        assertEquals(
            "Completing a macro from Alphabet must stay on Alphabet",
            NiroBoardPage.Alphabet,
            pageState.page,
        )
        composeRule.onNodeWithTag("niroboard_alpha_space").assertIsDisplayed()
    }

    @Test
    fun swipeLeftOnBackspaceDeletesPreviousWord() {
        var field by mutableStateOf(TextFieldValue("hello world", TextRange(11)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = true,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { _, transform ->
                    val before = field
                    val after = transform(before)
                    field = after
                    before to after
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
            )
        }

        awaitTag("niroboard_backspace")
        composeRule.onNodeWithTag("niroboard_backspace").performTouchInput {
            down(center)
            moveTo(Offset(center.x - 90f, center.y))
            up()
        }
        composeRule.waitForIdle()
        assertEquals("hello ", field.text)
    }

    @Test
    fun voiceButtonInvokesCallbackAndDraftReviewShowsMathPreview() {
        var field by mutableStateOf(TextFieldValue("\$x^2\$", TextRange(3)))
        var pageState by mutableStateOf(NiroBoardPageState(page = NiroBoardPage.Alphabet))
        val undoStack = MathUndoStack()
        var voiceClicks by mutableIntStateOf(0)

        composeRule.setContent {
            MathPaletteScreen(
                value = field,
                canSend = true,
                isEditing = false,
                isBusy = false,
                notice = "",
                undoStack = undoStack,
                pageState = pageState,
                onPageStateChange = { pageState = it },
                onTransformField = { _, transform ->
                    val before = field
                    val after = transform(before)
                    field = after
                    before to after
                },
                onSwitchToSystemKeyboard = {},
                onSend = {},
                onVoiceInput = { voiceClicks++ },
            )
        }

        awaitTag("niroboard_voice")
        composeRule.onNodeWithTag("niroboard_voice").performClick()
        composeRule.waitForIdle()
        assertEquals(1, voiceClicks)
        assertEquals("\$x^2\$", field.text)

        // Open DraftReviewOverlay -> switch to SOURCE -> verify live math preview chip is displayed.
        awaitTag("niroboard_draft")
        composeRule.onNodeWithTag("niroboard_draft").performClick()
        awaitTag("niroboard_review_mode_source")
        composeRule.onNodeWithTag("niroboard_review_mode_source").performClick()
        awaitTag("niroboard_review_math_preview")
        composeRule.onNodeWithTag("niroboard_review_math_preview").assertIsDisplayed()
    }

    @Test
    fun draftReviewPreviewPreservesSingleNewlinesAndRowThreeLeftEdgeKeysStayAccurate() {
        val harness = NiroBoardHarness(initialField = TextFieldValue("line1\nline2", TextRange(11)))
        setNiroBoardContent(harness)

        awaitTag("niroboard_draft")
        composeRule.onNodeWithTag("niroboard_draft").performClick()
        awaitTag("niroboard_review")

        composeRule.onNodeWithTag("niroboard_review_mode_preview").assertIsSelected()
        val previewParagraph = composeRule.onNodeWithText("line1", substring = true)
        previewParagraph.assertIsDisplayed()
        val rawParagraphText =
            previewParagraph
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.Text)
                ?.joinToString("") { it.text }
                .orEmpty()
        val visibleText =
            rawParagraphText
                .replace("\u200E", "")
                .replace("\u200F", "")
                .replace("\u2068", "")
                .replace("\u2069", "")
        assertEquals("line1\nline2", visibleText)

        // Close overlay and test Row 3 left-edge click accuracy (Shift/ABC must not steal Z or `(`).
        composeRule.onNodeWithTag("niroboard_review_edit").performClick()
        harness.field = TextFieldValue("", TextRange(0))
        awaitTag("niroboard_alpha_z")
        composeRule.onNodeWithTag("niroboard_alpha_z").performTouchInput {
            click(Offset(2f, centerY))
        }
        composeRule.waitForIdle()
        assertEquals("Z", harness.field.text)

        composeRule.onNodeWithTag("niroboard_punct").performClick()
        awaitTag("niroboard_alpha_p_lparen")
        composeRule.onNodeWithTag("niroboard_alpha_p_lparen").performTouchInput {
            click(Offset(2f, centerY))
        }
        composeRule.waitForIdle()
        assertEquals("Z()", harness.field.text)
        assertEquals(TextRange(2), harness.field.selection)
        assertTrue(harness.pageState.punctuationLayer)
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

    @Test
    fun editEarlierUserMessageViaNiroBoardUsesResendLinearHistoryAndHasNoCloseFlash() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NiroApplication
        val previousSelectedId = runBlocking { app.settings.state.first().selectedId }
        val profileId = UUID.randomUUID().toString()
        var convId: String? = null
        MockWebServer().use { server ->
            server.start()
            fun sseAnswer(body: String) =
                MockResponse()
                    .setHeader("Content-Type", "text/event-stream")
                    .setBody(
                        "data: {\"choices\":[{\"delta\":{\"content\":\"$body\"}}]}\n\n" +
                            "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n" +
                            "data: [DONE]\n\n",
                    )
            server.enqueue(sseAnswer("First answer alpha"))
            server.enqueue(sseAnswer("Second answer beta"))
            server.enqueue(sseAnswer("Edited answer gamma"))
            runBlocking {
                app.settings.save(
                    ProviderProfile(
                        id = profileId,
                        type = ProviderType.OPENAI_COMPATIBLE,
                        displayName = "Edit Probe",
                        baseUrl = server.url("/v1").toString(),
                        selectedModelId = "edit-model",
                        credentialRef = profileId,
                    ),
                    SecretValue("controlled-not-real"),
                )
                app.settings.select(profileId)
                app.settings.setMathKeyboardEnabled(true)
            }
            try {
                ActivityScenario.launch<MainActivity>(
                    Intent(app, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                ).use {
                    composeRule.waitUntil(10_000) {
                        composeRule.onAllNodesWithContentDescription("Menu").fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.onNodeWithContentDescription("Menu").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule
                            .onAllNodesWithContentDescription("Navigation menu")
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                    composeRule.onNodeWithContentDescription("Navigation menu").performScrollToNode(hasText("New chat"))
                    composeRule.onNodeWithText("New chat").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("reader_keyboard_input").fetchSemanticsNodes().isNotEmpty()
                    }

                    // Turn 1: "Hi" -> "First answer alpha" (Send label, not Resend).
                    composeRule.onNodeWithTag("reader_keyboard_input").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("niroboard_alpha_h").fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.onNodeWithText("Send").assertIsDisplayed()
                    assertTrue(composeRule.onAllNodesWithText("Resend").fetchSemanticsNodes().isEmpty())
                    composeRule.onNodeWithTag("niroboard_alpha_h").performClick()
                    composeRule.onNodeWithTag("niroboard_alpha_i").performClick()
                    composeRule.onNodeWithTag("niroboard_send").performClick()
                    composeRule.waitUntil(10_000) {
                        composeRule.onAllNodesWithText(
                            "First answer alpha",
                            substring = true,
                        ).fetchSemanticsNodes().isNotEmpty() &&
                            composeRule.onAllNodesWithTag("reader_keyboard_input").fetchSemanticsNodes().isNotEmpty()
                    }

                    // Turn 2: "Two" -> "Second answer beta".
                    composeRule.onNodeWithTag("reader_keyboard_input").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("niroboard_alpha_t").fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.onNodeWithTag("niroboard_alpha_t").performClick()
                    composeRule.onNodeWithTag("niroboard_alpha_w").performClick()
                    composeRule.onNodeWithTag("niroboard_alpha_o").performClick()
                    composeRule.onNodeWithTag("niroboard_send").performClick()
                    composeRule.waitUntil(10_000) {
                        composeRule.onAllNodesWithText(
                            "Second answer beta",
                            substring = true,
                        ).fetchSemanticsNodes().isNotEmpty() &&
                            composeRule.onAllNodesWithTag("reader_keyboard_input").fetchSemanticsNodes().isNotEmpty()
                    }

                    convId =
                        runBlocking {
                            app.database.chats().conversations().first().firstNotNullOfOrNull { conv ->
                                val rows = app.database.chats().snapshot(conv.id)
                                if (rows.any { it.rawContent == "Hi" } && rows.any { it.rawContent == "Two" }) {
                                    conv.id
                                } else {
                                    null
                                }
                            }
                        }!!

                    // Scroll to earlier user message "Hi" and long-press to edit.
                    composeRule
                        .onNodeWithContentDescription("Conversation reader")
                        .performScrollToNode(hasText("Hi", substring = true))
                    composeRule.onNodeWithText("Hi", substring = true).performTouchInput { longClick() }
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("niroboard_alpha_space").fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.onNodeWithText("Resend").assertIsDisplayed()
                    assertTrue(composeRule.onAllNodesWithText("Send").fetchSemanticsNodes().isEmpty())

                    // Append " x" via NiroBoard and verify system Composer fallback also shows Resend.
                    composeRule.onNodeWithTag("niroboard_alpha_space").performClick()
                    composeRule.onNodeWithTag("niroboard_alpha_x").performClick()
                    composeRule.onNodeWithTag("niroboard_gboard").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("composer_field").fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.onNodeWithTag("composer_field").assertTextEquals("Hi x")
                    composeRule.onNodeWithText("Resend").assertIsDisplayed()
                    composeRule.onNodeWithTag("composer_sigma").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("niroboard_abc").fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.onNodeWithTag("niroboard_abc").performClick()
                    composeRule.waitUntil(5_000) {
                        composeRule.onAllNodesWithTag("niroboard_send").fetchSemanticsNodes().isNotEmpty()
                    }

                    // Pause clock mid-110ms fadeOut to verify zero close-flash to "Send" or empty draft.
                    composeRule.mainClock.autoAdvance = false
                    try {
                        composeRule.onNodeWithTag("niroboard_send").performClick()
                        composeRule.mainClock.advanceTimeBy(48L)
                        assertTrue(
                            "Closing edit composer must not flash Send",
                            composeRule.onAllNodesWithText("Send").fetchSemanticsNodes().isEmpty(),
                        )
                        assertTrue(
                            "Closing edit composer must preserve Resend during fadeOut",
                            composeRule.onAllNodesWithText("Resend").fetchSemanticsNodes().isNotEmpty(),
                        )
                        assertTrue(
                            "Closing edit composer must not flash empty draft",
                            composeRule.onAllNodesWithText("|").fetchSemanticsNodes().isEmpty(),
                        )
                    } finally {
                        composeRule.mainClock.autoAdvance = true
                    }

                    composeRule.waitUntil(10_000) {
                        composeRule.onAllNodesWithText(
                            "Edited answer gamma",
                            substring = true,
                        ).fetchSemanticsNodes().isNotEmpty() &&
                            composeRule.onAllNodesWithTag("reader_keyboard_input").fetchSemanticsNodes().isNotEmpty()
                    }

                    // Linear history: Turn 2 and old Turn 1 answer were deleted and replaced.
                    composeRule
                        .onNodeWithContentDescription("Conversation reader")
                        .performScrollToNode(hasText("Hi x", substring = true))
                    composeRule.onNodeWithText("Hi x", substring = true).assertIsDisplayed()
                    composeRule
                        .onNodeWithContentDescription("Conversation reader")
                        .performScrollToNode(hasText("Edited answer gamma", substring = true))
                    composeRule.onNodeWithText("Edited answer gamma", substring = true).assertIsDisplayed()
                    assertTrue(
                        composeRule.onAllNodesWithText("First answer alpha", substring = true).fetchSemanticsNodes().isEmpty(),
                    )
                    assertTrue(
                        composeRule.onAllNodesWithText("Second answer beta", substring = true).fetchSemanticsNodes().isEmpty(),
                    )

                    val finalRows = runBlocking { app.database.chats().snapshot(checkNotNull(convId)) }
                    assertEquals(2, finalRows.size)
                    assertEquals("USER", finalRows[0].role)
                    assertEquals("Hi x", finalRows[0].rawContent)
                    assertEquals("ASSISTANT", finalRows[1].role)
                    assertEquals("Edited answer gamma", finalRows[1].rawContent)
                }
            } finally {
                runBlocking {
                    convId?.let { app.database.chats().deleteConversation(it) }
                    if (previousSelectedId != null) app.settings.select(previousSelectedId)
                    app.settings.delete(profileId)
                }
            }
        }
    }
}
