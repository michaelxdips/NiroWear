package com.nirowear.chat

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.MainActivity
import com.nirowear.NiroApplication
import com.nirowear.data.Conversation
import com.nirowear.data.StoredMessage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class RotaryInputTest {
    @Test fun rotarySourceMovesReaderAndLeavesTouchNavigationAvailable() =
        runBlocking {
            val i = InstrumentationRegistry.getInstrumentation()
            val dao = (i.targetContext.applicationContext as NiroApplication).database.chats()
            val id = "rotary-${UUID.randomUUID()}"
            dao.insertConversation(Conversation(id, "Rotary fixture", System.currentTimeMillis() + 100000))
            dao.insertMessage(
                StoredMessage(
                    conversationId = id,
                    role = "ASSISTANT",
                    rawContent = (1..80).joinToString("\n\n") { "Rotary paragraph $it." },
                ),
            )
            val activity =
                i.startActivitySync(
                    Intent(i.targetContext, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )

            fun reader(n: AccessibilityNodeInfo? = i.uiAutomation.rootInActiveWindow): AccessibilityNodeInfo? =
                if (n == null) {
                    null
                } else if (n.contentDescription?.toString() == "Conversation reader") {
                    n
                } else {
                    (0 until n.childCount).firstNotNullOfOrNull { reader(n.getChild(it)) }
                }

            fun state(): String {
                if (android.os.Build.VERSION.SDK_INT >= 34) i.uiAutomation.clearCache()
                return reader()?.stateDescription?.toString().orEmpty()
            }

            fun find(label: String): AccessibilityNodeInfo? {
                if (android.os.Build.VERSION.SDK_INT >= 34) i.uiAutomation.clearCache()

                fun scan(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? =
                    if (n == null) {
                        null
                    } else if (n.contentDescription?.toString() == label || n.text?.toString() == label) {
                        n
                    } else {
                        (0 until n.childCount).firstNotNullOfOrNull { scan(n.getChild(it)) }
                    }
                return scan(i.uiAutomation.rootInActiveWindow)
            }

            fun shell(command: String) =
                i.uiAutomation.executeShellCommand(command).use {
                    android.os.ParcelFileDescriptor
                        .AutoCloseInputStream(it)
                        .readBytes()
                }

            fun tap(label: String) {
                val end = SystemClock.uptimeMillis() + 12000
                while (SystemClock.uptimeMillis() < end) {
                    var node = find(label)
                    while (node != null && !node.isClickable && node.parent != null) node = node.parent
                    if (node != null) {
                        val r = android.graphics.Rect().also(node::getBoundsInScreen)
                        if (label == "Menu" || (r.centerY() in 96..360 && r.bottom <= 400)) {
                            shell("input tap ${r.centerX()} ${r.centerY()}")
                            SystemClock.sleep(700)
                            return
                        }
                    }
                    shell("input swipe 233 250 233 170 300")
                    SystemClock.sleep(500)
                }
                error("Missing $label")
            }
            try {
                // Open the seeded conversation through History so the reader owns real content.
                tap("Menu")
                tap("History")
                tap("Rotary fixture")
                val end = SystemClock.uptimeMillis() + 15000
                while (SystemClock.uptimeMillis() < end && state().isEmpty()) {
                    if (reader() == null && find("Rotary fixture") != null) {
                        tap("Rotary fixture")
                    }
                    SystemClock.sleep(150)
                }
                val before = state()
                assertTrue("Reader metrics expected: '$before'", before.contains("index="))
                val handled = mutableListOf<Boolean>()
                repeat(8) {
                    i.runOnMainSync {
                        val pointer =
                            MotionEvent.PointerProperties().apply {
                                this.id = 0
                                toolType =
                                    MotionEvent.TOOL_TYPE_UNKNOWN
                            }
                        // Real Wear OS hardware emits negative AXIS_SCROLL for clockwise (scroll down/forward).
                        val coords = MotionEvent.PointerCoords().apply { setAxisValue(MotionEvent.AXIS_SCROLL, -1f) }
                        val time = SystemClock.uptimeMillis()
                        val event =
                            MotionEvent.obtain(
                                time,
                                time,
                                MotionEvent.ACTION_SCROLL,
                                1,
                                arrayOf(pointer),
                                arrayOf(coords),
                                0,
                                0,
                                1f,
                                1f,
                                0,
                                0,
                                InputDevice.SOURCE_ROTARY_ENCODER,
                                0,
                            )
                        try {
                            handled += activity.dispatchGenericMotionEvent(event)
                        } finally {
                            event.recycle()
                        }
                    }
                    SystemClock.sleep(100)
                }
                assertTrue("Rotary encoder events must be consumed by the reader", handled.any { it })
                assertNotEquals(
                    "Rotary must move the reading position; before=$before after=${state()}",
                    before,
                    state(),
                )
                i.uiAutomation.executeShellCommand("input swipe 233 300 233 160 300").close()
                SystemClock.sleep(400)
                assertNotNull(reader())
            } finally {
                i.runOnMainSync { activity.finish() }
                dao.deleteConversation(id)
            }
        }
}
