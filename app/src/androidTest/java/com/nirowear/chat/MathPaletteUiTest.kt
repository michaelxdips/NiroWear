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

    private fun find(value: String): AccessibilityNodeInfo? {
        clearCacheIfNeeded()
        val roots =
            instrumentation.uiAutomation.windows.mapNotNull { it.root } +
                listOfNotNull(instrumentation.uiAutomation.rootInActiveWindow)
        fun walk(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            node ?: return null
            node.refresh()
            if (node.text?.toString()?.contains(value) == true || node.contentDescription?.toString() == value) {
                return node
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))?.let { return it }
            return null
        }
        return roots.firstNotNullOfOrNull { walk(it) }
    }

    private fun describeVisibleRoots(): String {
        clearCacheIfNeeded()
        val roots =
            (instrumentation.uiAutomation.windows.mapNotNull { it.root } +
                listOfNotNull(instrumentation.uiAutomation.rootInActiveWindow))
                .distinct()
        val packages = roots.mapNotNull { it.packageName?.toString() }.distinct()
        val samples = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            if (samples.size >= 16) return
            node.refresh()
            val label =
                node.text?.toString()?.takeIf { it.isNotBlank() }
                    ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
            if (label != null) samples += label
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        roots.forEach { walk(it) }
        return "pkgs=$packages labels=$samples"
    }

    private fun await(
        value: String,
        timeoutMs: Long = 20_000,
    ): AccessibilityNodeInfo {
        val nudgeAt = SystemClock.uptimeMillis() + 3_000
        val end = SystemClock.uptimeMillis() + timeoutMs
        var nudged = false
        while (SystemClock.uptimeMillis() < end) {
            find(value)?.let { return it }
            if (!nudged && SystemClock.uptimeMillis() >= nudgeAt) {
                nudged = true
                shell("input keyevent KEYCODE_WAKEUP")
                shell("wm dismiss-keyguard")
                shell("input tap 233 233")
            }
            SystemClock.sleep(150)
        }
        error("UI element missing: $value (${describeVisibleRoots()})")
    }

    private fun click(value: String) {
        val target = await(value)
        var node: AccessibilityNodeInfo? = target
        while (node != null) {
            if (node.isClickable) {
                check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { "Cannot activate $value" }
                SystemClock.sleep(300)
                return
            }
            node = node.parent
        }
        error("Cannot click: $value")
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor
                .AutoCloseInputStream(descriptor)
                .use { it.readBytes() }
        }
    }

    @Test
    fun hybridMathPaletteCategoryPickerPreviewUndoAndAbcRoundTripWorkWithinBounds() {
        runBlocking { app.settings.setMathKeyboardEnabled(true) }
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        val activity =
            instrumentation.startActivitySync(
                Intent(app, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        try {
            click("Keyboard input")
            SystemClock.sleep(600)
            clearCacheIfNeeded()
            if (find("Open math symbols") == null) {
                shell("input keyevent 4")
                SystemClock.sleep(400)
            }
            click("Open math symbols")

            val dm = app.resources.displayMetrics
            val rect = Rect()
            for (control in listOf(
                "Sym",
                "Previous category",
                "Choose category",
                "Next category",
                "Move cursor left",
                "Move cursor right",
                "Next slot",
                "Backspace",
                "Undo",
                "Switch to system keyboard",
                "Send",
            )) {
                val node = await(control)
                node.getBoundsInScreen(rect)
                assertTrue("$control left clipped (${rect.left})", rect.left >= 0)
                assertTrue("$control right clipped (${rect.right} > ${dm.widthPixels})", rect.right <= dm.widthPixels)
                assertTrue("$control top clipped (${rect.top})", rect.top >= 0)
                assertTrue("$control bottom clipped (${rect.bottom} > ${dm.heightPixels})", rect.bottom <= dm.heightPixels)
            }

            // Open 2x4 category picker -> verify all 8 categories -> pick Greek -> insert Unicode α
            click("Choose category")
            for (cat in listOf("123", "Greek", "Ops", "Rel", "Sets", "Arrows", "Struct", "Func")) {
                assertNotNull("Category missing from picker: $cat", await(cat))
            }
            click("Greek")
            click("Alpha")
            await("α|")
            assertNotNull("Outside-math Unicode insert must keep Sym mode", find("Sym"))

            // Pick Struct -> insert a/b -> enters TeX mode with live MathCanvas preview once filled
            click("Choose category")
            click("Struct")
            click("Fraction")
            await("TeX")

            // Fill numerator/denominator via 123 + Next slot, verify live MathCanvas + visible cursor, then Undo
            click("Choose category")
            click("123")
            click("One")
            click("Next slot")
            click("Two")
            await("Math: \\frac{1}{2}")
            val draftNode = await("|")
            assertTrue("Draft box must keep caret visible", draftNode.text?.toString()?.contains("|") == true)

            click("Undo")
            val undoDeadline = SystemClock.uptimeMillis() + 5_000
            while (SystemClock.uptimeMillis() < undoDeadline) {
                clearCacheIfNeeded()
                if (find("Math: \\frac{1}{2}") == null) break
                SystemClock.sleep(150)
            }
            assertNull("Undo must revert denominator 2", find("Math: \\frac{1}{2}"))

            // Return to system keyboard composer and verify draft survives
            click("Switch to system keyboard")
            await("Prompt editor")
            assertNull("Must exit math palette on ABC switch", find("Choose category"))
            val preserved = await("\\frac{1}{}")
            assertTrue(
                "Composer must preserve draft across ABC switch, got=${preserved.text}",
                preserved.text?.toString()?.contains("\\frac{1}{}") == true,
            )
        } finally {
            activity.finish()
        }
    }
}
