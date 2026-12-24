package com.nirowear.settings

import com.nirowear.provider.ReasoningEffort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReasoningEffortUiTest {
    @Test
    fun cycleOrdersSupportedEffortsAndWrapsThroughDefault() {
        val supported =
            listOf(ReasoningEffort.HIGH, ReasoningEffort.LOW, ReasoningEffort.MEDIUM)
        assertNull(cycleReasoningEffort(ReasoningEffort.HIGH, emptyList()))
        assertEquals(ReasoningEffort.LOW, cycleReasoningEffort(null, supported))
        assertEquals(ReasoningEffort.MEDIUM, cycleReasoningEffort(ReasoningEffort.LOW, supported))
        assertEquals(ReasoningEffort.HIGH, cycleReasoningEffort(ReasoningEffort.MEDIUM, supported))
        assertNull(cycleReasoningEffort(ReasoningEffort.HIGH, supported))
    }

    @Test
    fun storedEffortOutsideCurrentModelSupportIsTreatedAsDefault() {
        val supported = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)
        assertNull(effectiveReasoningEffort(ReasoningEffort.MAX, supported))
        assertEquals(ReasoningEffort.HIGH, effectiveReasoningEffort(ReasoningEffort.HIGH, supported))
        assertEquals(ReasoningEffort.LOW, cycleReasoningEffort(ReasoningEffort.MAX, supported))
    }
}
