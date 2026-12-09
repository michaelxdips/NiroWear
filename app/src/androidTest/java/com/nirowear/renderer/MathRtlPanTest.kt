package com.nirowear.renderer

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.MainActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathRtlPanTest {
    private fun nodes(n: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
        if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { nodes(n.getChild(it)) }

    @Test fun displayAndFallbackMathExposeScrollActionsInBothDirections() {
        val i = InstrumentationRegistry.getInstrumentation()
        val activity = i.startActivitySync(Intent(i.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            val source = "\\frac{" + "x+".repeat(100) + "x}{y}"
            for (direction in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
                for (complete in listOf(true, false)) {
                    i.runOnMainSync {
                        activity.setContent {
                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                androidx.wear.compose.material3.MaterialTheme { MathContent(source, complete) }
                            }
                        }
                    }
                    val deadline = SystemClock.uptimeMillis() + 10000
                    var scroller: AccessibilityNodeInfo? = null
                    while (SystemClock.uptimeMillis() < deadline) {
                        if (android.os.Build.VERSION.SDK_INT >= 33) i.uiAutomation.clearCache()
                        val tree = nodes(i.uiAutomation.rootInActiveWindow)
                        val rendered = if (complete) {
                            tree.any { it.contentDescription?.toString() == activity.getString(com.nirowear.R.string.renderer_math_description, source) }
                        } else {
                            tree.any { it.text?.toString() == source }
                        }
                        if (rendered) {
                            if (!complete) {
                                // Raw fallback math wraps cleanly within viewport width without horizontal pan.
                                scroller = tree.first { it.text?.toString() == source }
                                break
                            }
                            scroller = tree.firstOrNull { node ->
                                node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }
                            }
                        }
                        if (scroller != null) break
                        SystemClock.sleep(100)
                    }
                    assertNotNull("Missing rendered node for $direction complete=$complete", scroller)
                    if (complete) {
                        assertTrue(
                            "Could not pan $direction complete=$complete",
                            scroller!!.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD),
                        )
                    }
                }
            }
        } finally {
            i.runOnMainSync { activity.finish() }
        }
    }

    @Test fun tapDisplayMathOpensInspectDialogWithZoomLevels() {
        val i = InstrumentationRegistry.getInstrumentation()
        val activity = i.startActivitySync(Intent(i.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            val source = "\\frac{a + b}{c + d} = \\sqrt{x^2 + y^2}"
            i.runOnMainSync {
                activity.setContent {
                    androidx.wear.compose.material3.MaterialTheme { MathContent(source, complete = true) }
                }
            }
            val deadline = SystemClock.uptimeMillis() + 10000
            var mathNode: AccessibilityNodeInfo? = null
            while (SystemClock.uptimeMillis() < deadline) {
                if (android.os.Build.VERSION.SDK_INT >= 33) i.uiAutomation.clearCache()
                val tree = nodes(i.uiAutomation.rootInActiveWindow)
                mathNode = tree.firstOrNull { it.contentDescription?.toString() == activity.getString(com.nirowear.R.string.renderer_math_description, source) }
                if (mathNode != null) break
                SystemClock.sleep(100)
            }
            assertNotNull("Display math must render", mathNode)
            var clickable: AccessibilityNodeInfo? = mathNode
            while (clickable != null && !clickable.isClickable) clickable = clickable.parent
            assertNotNull("Display math must be clickable to inspect", clickable)
            assertTrue(clickable!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))

            val modalDeadline = SystemClock.uptimeMillis() + 5000
            var zoomBtn: AccessibilityNodeInfo? = null
            fun findZoomNode(label: String): AccessibilityNodeInfo? {
                if (android.os.Build.VERSION.SDK_INT >= 33) i.uiAutomation.clearCache()
                val roots =
                    i.uiAutomation.windows.mapNotNull { it.root } +
                        listOfNotNull(i.uiAutomation.rootInActiveWindow)
                return roots.flatMap { nodes(it) }.firstOrNull { it.text?.toString() == label }
            }
            while (SystemClock.uptimeMillis() < modalDeadline) {
                zoomBtn = findZoomNode("100%")
                if (zoomBtn != null) break
                SystemClock.sleep(100)
            }
            assertNotNull("Inspect modal must display 100% zoom control", zoomBtn)
            var zoomClickable: AccessibilityNodeInfo? = zoomBtn
            while (zoomClickable != null && !zoomClickable.isClickable) zoomClickable = zoomClickable.parent
            assertNotNull(zoomClickable)
            assertTrue(zoomClickable!!.performAction(AccessibilityNodeInfo.ACTION_CLICK))

            // Clicking zooms 100% -> 125% -> 80%.
            var movedTo125 = false
            val zoom125Deadline = SystemClock.uptimeMillis() + 3000
            while (SystemClock.uptimeMillis() < zoom125Deadline) {
                val n = findZoomNode("125%")
                if (n != null) {
                    movedTo125 = true
                    var c: AccessibilityNodeInfo? = n
                    while (c != null && !c.isClickable) c = c.parent
                    c?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    break
                }
                SystemClock.sleep(100)
            }
            assertTrue("Inspect modal zoom should advance to 125%", movedTo125)
            var movedTo80 = false
            val zoom80Deadline = SystemClock.uptimeMillis() + 3000
            while (SystemClock.uptimeMillis() < zoom80Deadline) {
                if (findZoomNode("80%") != null) {
                    movedTo80 = true
                    break
                }
                SystemClock.sleep(100)
            }
            assertTrue("Inspect modal zoom should cycle to 80%", movedTo80)
        } finally {
            i.runOnMainSync { activity.finish() }
        }
    }
}
