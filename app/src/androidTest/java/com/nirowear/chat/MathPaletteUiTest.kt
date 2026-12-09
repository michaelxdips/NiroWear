package com.nirowear.chat

import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.MainActivity
import com.nirowear.NiroApplication
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathPaletteUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NiroApplication

    @After
    fun restoreDefaultSetting() {
        runBlocking { app.settings.setMathKeyboardEnabled(false) }
    }

    private fun clearCacheIfNeeded() {
        if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
    }

    private fun findByTag(tag: String): AccessibilityNodeInfo? {
        clearCacheIfNeeded()
        val roots =
            instrumentation.uiAutomation.windows.mapNotNull { it.root } +
                listOfNotNull(instrumentation.uiAutomation.rootInActiveWindow)
        fun walk(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            node ?: return null
            node.refresh()
            if (node.viewIdResourceName == tag) return node
            for (i in 0 until node.childCount) walk(node.getChild(i))?.let { return it }
            return null
        }
        return roots.firstNotNullOfOrNull { walk(it) }
    }

    private fun findByContent(value: String): AccessibilityNodeInfo? {
        clearCacheIfNeeded()
        val roots =
            instrumentation.uiAutomation.windows.mapNotNull { it.root } +
                listOfNotNull(instrumentation.uiAutomation.rootInActiveWindow)
        fun walk(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            node ?: return null
            node.refresh()
            if (node.text?.toString()?.contains(value) == true || node.contentDescription?.toString()?.contains(value) == true) {
                return node
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))?.let { return it }
            return null
        }
        return roots.firstNotNullOfOrNull { walk(it) }
    }

    private fun awaitTag(
        tag: String,
        timeoutMs: Long = 20_000,
    ): AccessibilityNodeInfo {
        val nudgeAt = SystemClock.uptimeMillis() + 3_000
        val end = SystemClock.uptimeMillis() + timeoutMs
        var nudged = false
        while (SystemClock.uptimeMillis() < end) {
            findByTag(tag)?.let { return it }
            if (!nudged && SystemClock.uptimeMillis() >= nudgeAt) {
                nudged = true
                shell("input keyevent KEYCODE_WAKEUP")
                shell("wm dismiss-keyguard")
                shell("input tap 233 233")
            }
            SystemClock.sleep(150)
        }
        error("UI tag missing: $tag")
    }

    private fun awaitContent(
        value: String,
        timeoutMs: Long = 10_000,
    ): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            findByContent(value)?.let { return it }
            SystemClock.sleep(150)
        }
        error("UI content missing: $value")
    }

    private fun clickTag(tag: String) {
        var node: AccessibilityNodeInfo? = awaitTag(tag)
        while (node != null) {
            if (node.isClickable) {
                check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { "Cannot activate $tag" }
                SystemClock.sleep(250)
                return
            }
            node = node.parent
        }
        error("Cannot click tag: $tag")
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor
                .AutoCloseInputStream(descriptor)
                .use { it.readBytes() }
        }
    }

    private fun assertTagsWithinBounds(tags: List<String>) {
        val dm = app.resources.displayMetrics
        val rect = Rect()
        for (tag in tags) {
            val node = awaitTag(tag)
            node.getBoundsInScreen(rect)
            assertTrue("$tag left clipped (${rect.left})", rect.left >= 0)
            assertTrue("$tag right clipped (${rect.right} > ${dm.widthPixels})", rect.right <= dm.widthPixels)
            assertTrue("$tag top clipped (${rect.top})", rect.top >= 0)
            assertTrue("$tag bottom clipped (${rect.bottom} > ${dm.heightPixels})", rect.bottom <= dm.heightPixels)
        }
    }

    @Test
    fun niroBoardAlphabetMathPreviewUndoAndGboardFallbackWorkWithinBounds() {
        runBlocking { app.settings.setMathKeyboardEnabled(true) }
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        val activity =
            instrumentation.startActivitySync(
                Intent(app, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        try {
            clickTag("reader_keyboard_input")
            awaitTag("niroboard_root")

            // Alphabet home page bounds check (locale-independent via testTags).
            assertTagsWithinBounds(
                listOf(
                    "niroboard_draft",
                    "niroboard_gboard",
                    "niroboard_left",
                    "niroboard_right",
                    "niroboard_undo",
                    "niroboard_mode",
                    "niroboard_alpha_q",
                    "niroboard_alpha_p",
                    "niroboard_alpha_shift",
                    "niroboard_backspace",
                    "niroboard_sigma",
                    "niroboard_alpha_space",
                    "niroboard_send",
                ),
            )

            // Switch to Math page and check bounds.
            clickTag("niroboard_sigma")
            assertTagsWithinBounds(
                listOf(
                    "niroboard_mode",
                    "niroboard_draft",
                    "niroboard_gboard",
                    "niroboard_cat_prev",
                    "niroboard_cat_pick",
                    "niroboard_cat_next",
                    "niroboard_left",
                    "niroboard_right",
                    "niroboard_next_slot",
                    "niroboard_backspace",
                    "niroboard_undo",
                    "niroboard_abc",
                    "niroboard_send",
                ),
            )

            // Open 2x4 category picker -> verify all 8 category tags -> pick Greek -> insert Unicode α
            clickTag("niroboard_cat_pick")
            for (cat in MathCategory.entries) {
                assertNotNull("Category missing: ${cat.name}", awaitTag("niroboard_cat_${cat.name.lowercase()}"))
            }
            clickTag("niroboard_cat_greek")
            clickTag("niroboard_key_alpha")
            awaitContent("α|")

            // Pick Struct -> insert a/b -> auto-flows to KEYPAD in TeX mode; fill 1 and 2 -> scaled preview + Undo
            clickTag("niroboard_cat_pick")
            val heightDp = app.resources.displayMetrics.heightPixels / app.resources.displayMetrics.density
            if (heightDp >= 230f) {
                assertTagsWithinBounds(listOf("niroboard_mru_alpha"))
            }
            clickTag("niroboard_cat_structures")
            clickTag("niroboard_key_frac")
            clickTag("niroboard_key_1")
            clickTag("niroboard_next_slot")
            clickTag("niroboard_key_2")
            awaitTag("niroboard_preview")

            clickTag("niroboard_undo")
            val undoDeadline = SystemClock.uptimeMillis() + 5_000
            while (SystemClock.uptimeMillis() < undoDeadline) {
                clearCacheIfNeeded()
                if (findByContent("\\frac{1}{2}") == null) break
                SystemClock.sleep(150)
            }
            assertNull("Undo must revert denominator 2", findByContent("\\frac{1}{2}"))

            // Review overlay Preview <-> Source controls fit within watch bounds and Edit returns cleanly.
            clickTag("niroboard_draft")
            awaitTag("niroboard_review")
            assertTagsWithinBounds(
                listOf(
                    "niroboard_review_mode_preview",
                    "niroboard_review_mode_source",
                    "niroboard_review_clear",
                    "niroboard_review_edit",
                    "niroboard_review_send",
                ),
            )
            clickTag("niroboard_review_mode_source")
            assertTagsWithinBounds(listOf("niroboard_review_home", "niroboard_review_end"))
            clickTag("niroboard_review_edit")

            // ABC swaps to in-app Alphabet page; Gboard button opens system composer preserving draft.
            clickTag("niroboard_abc")
            awaitTag("niroboard_alpha_a")
            clickTag("niroboard_gboard")
            val preserved = awaitTag("composer_field")
            assertTrue(
                "Composer must preserve draft across Gboard switch, got=${preserved.text}",
                preserved.text?.toString()?.contains("\\frac{1}{}") == true,
            )

            // Tap Send from composer cleanly.
            clickTag("composer_send")
            val sendDeadline = SystemClock.uptimeMillis() + 5_000
            while (SystemClock.uptimeMillis() < sendDeadline) {
                if (findByTag("composer_field") == null) break
                SystemClock.sleep(150)
            }
            assertNull("Send must close composer", findByTag("composer_field"))
        } finally {
            activity.finish()
        }
    }
}
