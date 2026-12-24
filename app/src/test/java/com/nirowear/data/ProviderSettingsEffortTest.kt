package com.nirowear.data

import com.nirowear.provider.ProviderProfile
import com.nirowear.provider.ProviderType
import com.nirowear.provider.ReasoningEffort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSettingsEffortTest {
    private fun settings(): ProviderSettings {
        val unsafe =
            sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
                as sun.misc.Unsafe
        return unsafe.allocateInstance(ProviderSettings::class.java) as ProviderSettings
    }

    private fun profile(effort: ReasoningEffort?) =
        ProviderProfile(
            id = "a",
            type = ProviderType.OPENAI,
            displayName = "n",
            baseUrl = "https://example.com/v1",
            selectedModelId = "gpt-5",
            credentialRef = "11111111-2222-3333-4444-555555555555",
            reasoningEffort = effort,
        )

    @Suppress("UNCHECKED_CAST")
    private fun decode(
        s: ProviderSettings,
        source: String,
    ): List<ProviderProfile> {
        val method = ProviderSettings::class.java.getDeclaredMethod("decode", String::class.java)
        method.isAccessible = true
        return method.invoke(s, source) as List<ProviderProfile>
    }

    @Test
    fun effortRoundTripsThroughStoredProfileJsonAndUnknownValuesAreIgnored() {
        val s = settings()
        val encoded = s.encodeOne(profile(ReasoningEffort.HIGH)).toString()
        assertTrue(encoded.contains("\"effort\":\"high\""))
        assertEquals(ReasoningEffort.HIGH, decode(s, "[$encoded]").single().reasoningEffort)

        val absent = s.encodeOne(profile(null)).toString()
        assertTrue(!absent.contains("effort"))
        assertNull(decode(s, "[$absent]").single().reasoningEffort)

        val unknown = encoded.replace("\"high\"", "\"turbo\"")
        assertNull(decode(s, "[$unknown]").single().reasoningEffort)
    }

    @Test
    fun manualEffortOverridesRoundTripThroughPreferencesJson() {
        val key = reasoningOverrideKey("p1", "https://example.com/v1", "m1")
        val raw =
            encodeReasoningOverrides(
                mapOf(
                    key to listOf(ReasoningEffort.MAX, ReasoningEffort.LOW, ReasoningEffort.LOW),
                ),
            )
        val decoded = decodeReasoningOverrides(raw)
        assertEquals(listOf(ReasoningEffort.LOW, ReasoningEffort.MAX), decoded[key])
        assertTrue(decodeReasoningOverrides("not-json").isEmpty())
    }
}
