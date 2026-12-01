package com.nirowear.settings

import com.nirowear.provider.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialEntryTest {
    @Test
    fun sanitizeTrimsEdgesOnlyAndFlagsInteriorInvalidChars() {
        // Boundary newlines/whitespace/BOM/ZWSP from clipboard bridges are trimmed.
        assertEquals("sk-proj-abc", sanitizeKey("sk-proj-abc\n"))
        assertEquals("sk-proj-abc", sanitizeKey(" sk-proj-abc\r\n"))
        assertEquals("sk-proj-abc", sanitizeKey("sk-proj-abc\u200B"))
        assertEquals("sk-ant-api03-xyz", sanitizeKey("\uFEFFsk-ant-api03-xyz\t"))

        // Interior invalid characters are preserved so the user can see and fix them (#145).
        val dirty = sanitizeKey("AIza\u00A0abc")
        assertEquals("AIza\u00A0abc", dirty)
        assertTrue(hasInvalidKeyChars(dirty))
        assertFalse(hasInvalidKeyChars("sk-proj-valid_123"))
    }

    @Test
    fun sanitizeKeepsEveryPrintableAsciiCharacter() {
        val key = "sk-" + (33..126).map { it.toChar() }.joinToString("")
        assertEquals(key, sanitizeKey(key))
        assertFalse(hasInvalidKeyChars(key))
    }

    @Test
    fun cleanTrimmedKeysSatisfySecretValueContract() {
        listOf("  ", "\n\n", "sk-proj-x\n\n").forEach { raw ->
            val cleaned = sanitizeKey(raw)
            if (cleaned.isNotEmpty() && !hasInvalidKeyChars(cleaned)) {
                assertTrue(cleaned.all { it.code in 33..126 })
                com.nirowear.provider.SecretValue(cleaned)
            }
        }
    }

    @Test
    fun providerForKeyRecognizesEachPrefix() {
        assertEquals(ProviderType.ANTHROPIC, providerForKey("sk-ant-api03-abc"))
        assertEquals(ProviderType.OPENAI, providerForKey("sk-proj-abc"))
        assertEquals(ProviderType.OPENAI, providerForKey("sk-abc"))
        assertEquals(ProviderType.GEMINI, providerForKey("AIzaSyABC"))
        assertNull(providerForKey(""))
        assertNull(providerForKey("random-key"))
    }

    @Test
    fun mismatchNamesTheLikelyProviderAsACauseNotASentence() {
        // Returns the CAUSE so the screen can render it in the reader's language (#66). The sentence
        // itself now lives in R.string.provider_key_mismatch.
        assertEquals(ProviderType.ANTHROPIC, impliedProviderMismatch("sk-ant-api03-abc", ProviderType.OPENAI))
        assertEquals(ProviderType.GEMINI, impliedProviderMismatch("AIzaSyABC", ProviderType.OPENAI))
        assertEquals(ProviderType.OPENAI, impliedProviderMismatch("sk-proj-abc", ProviderType.ANTHROPIC))
    }

    @Test
    fun mismatchIsSilentWhenItAgreesOrCannotTell() {
        assertNull(impliedProviderMismatch("sk-ant-api03-abc", ProviderType.ANTHROPIC))
        assertNull(impliedProviderMismatch("AIzaSyABC", ProviderType.GEMINI))
        assertNull(impliedProviderMismatch("sk-proj-abc", ProviderType.OPENAI))
        assertNull(impliedProviderMismatch("some-other-format", ProviderType.OPENAI))
        assertNull(impliedProviderMismatch("", ProviderType.OPENAI))
    }

    @Test
    fun mismatchNeverBlocksCompatibleProfiles() {
        // A compatible endpoint may legitimately accept a key that resembles a first-party format.
        assertNull(impliedProviderMismatch("sk-ant-api03-abc", ProviderType.OPENAI_COMPATIBLE))
        assertNull(impliedProviderMismatch("AIzaSyABC", ProviderType.OPENAI_COMPATIBLE))
    }

    @Test
    fun remoteTypingFollowsEnabledImeList() {
        assertTrue(remoteTypingAvailable(setOf("com.google.android.inputmethod.latin")))
        assertFalse(remoteTypingAvailable(setOf("com.example.otherkeyboard")))
        assertFalse(remoteTypingAvailable(emptySet()))
    }}
