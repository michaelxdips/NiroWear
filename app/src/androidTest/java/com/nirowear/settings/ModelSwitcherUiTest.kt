package com.nirowear.settings

import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.nirowear.MainActivity
import com.nirowear.NiroApplication
import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ProviderType
import com.nirowear.provider.SecretValue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSwitcherUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NiroApplication
    private val idA = "aaaa1111-1111-1111-1111-111111111111"
    private val idB = "bbbb2222-2222-2222-2222-222222222222"

    @After
    fun cleanupProfiles() =
        runBlocking {
            val ids = setOf(idA, idB)
            app.settings.state
                .first()
                .profiles
                .filter { it.id in ids }
                .forEach { app.settings.delete(it.id) }
        }

    private fun clearCacheIfNeeded() {
        if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
    }

    private fun find(
        value: String,
        node: AccessibilityNodeInfo? = instrumentation.uiAutomation.rootInActiveWindow,
        editableOnly: Boolean = false,
        clickableOnly: Boolean = false,
    ): AccessibilityNodeInfo? {
        node ?: return null
        node.refresh()
        val matched = node.text?.toString()?.contains(value) == true || node.contentDescription?.toString() == value
        if (matched) {
            if (editableOnly) {
                if (node.isEditable) return node
                var parent = node.parent
                while (parent != null) {
                    if (parent.isEditable) return parent
                    parent = parent.parent
                }
            } else if (clickableOnly) {
                var cur: AccessibilityNodeInfo? = node
                while (cur != null) {
                    if (cur.isClickable) return cur
                    cur = cur.parent
                }
            } else {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            find(value, node.getChild(i), editableOnly, clickableOnly)?.let { return it }
        }
        return null
    }

    private fun await(
        value: String,
        editableOnly: Boolean = false,
        clickableOnly: Boolean = false,
        timeoutMs: Long = 10_000,
    ): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            clearCacheIfNeeded()
            find(value, editableOnly = editableOnly, clickableOnly = clickableOnly)?.let { return it }
            SystemClock.sleep(100)
        }
        error("UI element missing: $value (editableOnly=$editableOnly)")
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor
                .AutoCloseInputStream(descriptor)
                .use { it.readBytes() }
        }
    }

    private fun scrollTo(
        value: String,
        clickableOnly: Boolean = false,
    ) {
        val dm = app.resources.displayMetrics
        val x = dm.widthPixels / 2
        val yStart = (dm.heightPixels * 0.72f).toInt()
        val yEnd = (dm.heightPixels * 0.34f).toInt()
        repeat(12) {
            clearCacheIfNeeded()
            if (find(value, clickableOnly = clickableOnly) != null) return
            shell("input swipe $x $yStart $x $yEnd 400")
            SystemClock.sleep(400)
        }
        await(value, clickableOnly = clickableOnly)
    }

    private fun click(value: String) {
        scrollTo(value, clickableOnly = true)
        SystemClock.sleep(300)
        val node = await(value, clickableOnly = true)
        check(node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { "Cannot activate $value" }
        SystemClock.sleep(300)
    }

    @Test
    fun switchModelAndProvidersKeepSavedProfilesAndAvoidClippedButtons() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"discovered-fast"},{"id":"discovered-smart"}]}"""))
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"discovered-fast"},{"id":"discovered-smart"}]}"""))
            server.start()
            val base = server.url("/v1").toString()
            val profileA =
                ProviderProfile(
                    id = idA,
                    type = ProviderType.OPENAI_COMPATIBLE,
                    displayName = "Provider A",
                    baseUrl = base,
                    selectedModelId = "model-a",
                    credentialRef = idA,
                    allowLanHttp = true,
                )
            val profileB =
                ProviderProfile(
                    id = idB,
                    type = ProviderType.OPENAI_COMPATIBLE,
                    displayName = "Provider B",
                    baseUrl = base,
                    selectedModelId = "model-b",
                    credentialRef = idB,
                    allowLanHttp = true,
                )
            runBlocking {
                app.settings.save(profileA, SecretValue("test-key-a")) { _, _ -> null }
                app.settings.save(profileB, SecretValue("test-key-b")) { _, _ -> null }
            }

            val activity =
                instrumentation.startActivitySync(
                    Intent(app, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            try {
                click("Menu")
                await("Providers / model")
                await("Switch model")
                click("Switch model")

                await("Select model")
                val switchPill = await("· Change")
                val dm = app.resources.displayMetrics
                val rect = Rect()
                switchPill.getBoundsInScreen(rect)
                assertTrue("Switcher pill left clipped", rect.left >= 0)
                assertTrue("Switcher pill right clipped", rect.right <= dm.widthPixels)

                // Expand vertical provider pills -> verify bounds across viewport and switch to Provider B
                click("· Change")
                val pillA = await("Provider A")
                pillA.getBoundsInScreen(rect)
                assertTrue("Vertical provider pill left clipped", rect.left >= 0)
                assertTrue("Vertical provider pill right clipped", rect.right <= dm.widthPixels)
                scrollTo("Provider B")
                val pillB = await("Provider B")
                pillB.getBoundsInScreen(rect)
                assertTrue("Vertical provider pill left clipped", rect.left >= 0)
                assertTrue("Vertical provider pill right clipped", rect.right <= dm.widthPixels)
                click("Provider B")
                await("Provider B · Change")

                // Enter manual model override -> save -> verify both profiles stay intact
                scrollTo("Filter or type model ID")
                val filter = await("Filter or type model ID", editableOnly = true)
                check(
                    filter.performAction(
                        AccessibilityNodeInfo.ACTION_SET_TEXT,
                        Bundle().apply {
                            putCharSequence(
                                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                "custom-model-99",
                            )
                        },
                    ),
                ) { "Failed to type manual model filter" }
                click("Use model: custom-model-99")

                val updatedState = runBlocking { app.settings.state.first() }
                assertEquals(idB, updatedState.selectedId)
                assertEquals("custom-model-99", updatedState.selected?.selectedModelId)
                assertTrue(
                    "All previously saved profiles must be retained",
                    updatedState.profiles.map { it.id }.containsAll(listOf(idA, idB)),
                )

                // Also verify Providers screen places Switch model & Edit / replace key at the top
                click("Menu")
                click("Providers / model")
                assertNotNull(await("Switch model"))
                assertNotNull(await("Edit / replace key"))
            } finally {
                activity.finish()
            }
        }
    }

    @Test
    fun selectModelPinsActiveShowsRecentMruAndRetryOnDiscoveryFailure() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(500))
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"discovered-alpha"}]}"""))
            server.start()
            val base = server.url("/v1").toString()
            val profileA =
                ProviderProfile(
                    id = idA,
                    type = ProviderType.OPENAI_COMPATIBLE,
                    displayName = "Provider A",
                    baseUrl = base,
                    selectedModelId = "pinned-active-model",
                    credentialRef = idA,
                    allowLanHttp = true,
                )
            runBlocking {
                app.settings.save(profileA, SecretValue("test-key-a")) { _, _ -> null }
                app.settings.select(idA)
                app.settings.recordRecentModel(idA, "recent-mru-model")
            }

            val activity =
                instrumentation.startActivitySync(
                    Intent(app, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            try {
                click("Menu")
                click("Switch model")
                await("Select model")
                // Wait for the initial HTTP 500 error + Retry block above pinned-active-model to settle.
                scrollTo("Retry", clickableOnly = true)
                scrollTo("pinned-active-model")
                assertNotNull("Active model must be pinned", await("pinned-active-model"))
                scrollTo("Recent")
                assertNotNull("Recent MRU model must be shown", await("recent-mru-model"))

                // Retry sits above the pinned active model; scroll back up to click it.
                val dm = app.resources.displayMetrics
                val x = dm.widthPixels / 2
                val yTop = (dm.heightPixels * 0.34f).toInt()
                val yBottom = (dm.heightPixels * 0.72f).toInt()
                repeat(8) {
                    clearCacheIfNeeded()
                    if (find("Retry", clickableOnly = true) != null) return@repeat
                    shell("input swipe $x $yTop $x $yBottom 400")
                    SystemClock.sleep(400)
                }
                click("Retry")
                scrollTo("discovered-alpha")
                assertNotNull("Retry must discover models on second attempt", await("discovered-alpha"))
            } finally {
                activity.finish()
            }
        }
    }
}
