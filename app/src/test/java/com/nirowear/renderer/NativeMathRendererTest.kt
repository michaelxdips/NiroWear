package com.nirowear.renderer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeMathRendererTest {
    @Test
    fun parseFailureDoesNotRebuildExecutorAndTimeoutIsNotCachedAsMiss() =
        runBlocking {
            val initialExecutor = NativeMathRenderer.currentExecutorIdentity()

            repeat(10) {
                val outcome =
                    NativeMathRenderer.executeLayoutWithTimeout<String>(timeoutMs = 500L) {
                        null
                    }
                assertSame(NativeMathRenderer.Outcome.Failed, outcome)
                assertTrue(NativeMathRenderer.shouldCacheMiss(outcome))
            }
            assertSame(
                "F44: failed LaTeX parses must never churn layoutExecutor",
                initialExecutor,
                NativeMathRenderer.currentExecutorIdentity(),
            )

            val timedOut =
                NativeMathRenderer.executeLayoutWithTimeout<String>(timeoutMs = 30L) {
                    Thread.sleep(200L)
                    "late"
                }
            assertSame(NativeMathRenderer.Outcome.TimedOut, timedOut)
            assertFalse(
                "F32: transient timeout must not be cached as permanent Miss",
                NativeMathRenderer.shouldCacheMiss(timedOut),
            )
            assertNotSame(
                "True timeout must replace wedged layoutExecutor",
                initialExecutor,
                NativeMathRenderer.currentExecutorIdentity(),
            )
        }
}
