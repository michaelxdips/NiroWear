package com.nirowear.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {
    @Test
    fun blankInputHasNoTerms() {
        assertEquals(emptyList<String>(), likeTerms(""))
        assertEquals(emptyList<String>(), likeTerms("   \n\t "))
    }

    @Test
    fun wordsSplitAndKeepOrder() {
        assertEquals(listOf("rayleigh", "scatter"), likeTerms("rayleigh scatter"))
    }

    @Test
    fun sqliteWildcardsAreEscaped() {
        // Unescaped, these would turn one query into a wildcard scan of everything.
        assertEquals(listOf("100\\%"), likeTerms("100%"))
        assertEquals(listOf("snake\\_case"), likeTerms("snake_case"))
        assertEquals(listOf("a\\\\b"), likeTerms("a\\b"))
        assertEquals(listOf("C++"), likeTerms("C++"))
    }

    @Test
    fun termCountIsBounded() {
        val many = (1..20).joinToString(" ") { "t$it" }
        val terms = likeTerms(many)
        assertEquals(8, terms.size)
        assertTrue(terms.first() == "t1" && terms.last() == "t8")
    }

    @Test
    fun snippetCentersAroundMatchAndCollapsesWhitespace() {
        val longBody = "Intro ".repeat(25) + "needle_100%   in\n\tthe   haystack " + "tail ".repeat(20)
        val snippet = extractSearchSnippet(longBody, likeTerms("needle_100%"))
        assertTrue("Expected centered snippet around match, got: $snippet", snippet.contains("needle_100% in the haystack"))
        assertTrue("Snippet must remain compact (len=${snippet.length})", snippet.length <= 82)
    }

    @Test
    fun snippetHandlesHugeBodyAndLeadingWhitespaceWithoutOomOrSpuriousEllipsis() {
        val hugeBody = "prefix ".repeat(20_000) + "deep_target_99%   found\nhere " + "suffix ".repeat(20_000)
        val deepSnippet = extractSearchSnippet(hugeBody, likeTerms("deep_target_99%"))
        assertTrue("Deep hit must start with ellipsis, got: $deepSnippet", deepSnippet.startsWith("…"))
        assertTrue("Deep hit must include match, got: $deepSnippet", deepSnippet.contains("deep_target_99% found here"))
        assertTrue("Deep hit must stay compact, len=${deepSnippet.length}", deepSnippet.length <= 82)

        val paddedShort = " ".repeat(500) + "short   answer\twith\nspaces"
        assertEquals("short answer with spaces", extractSearchSnippet(paddedShort, likeTerms("answer")))
        assertEquals("", extractSearchSnippet(" ".repeat(500), likeTerms("anything")))

        val wideSpacesBetweenWords = "alpha" + " ".repeat(500) + "needle" + " ".repeat(500) + "omega"
        assertEquals("alpha needle omega", extractSearchSnippet(wideSpacesBetweenWords, likeTerms("needle")))
        assertEquals("alpha needle omega", extractSearchSnippet(wideSpacesBetweenWords, likeTerms("missing")))
        assertEquals("", extractSearchSnippet("hello world", likeTerms("hello"), maxChars = 0))
        assertEquals(
            "truncating right at a whitespace run must not leave a trailing space",
            "a".repeat(19),
            extractSearchSnippet("a".repeat(19) + "   hello", likeTerms("missing"), maxChars = 20),
        )
        assertEquals(
            "huge maxChars must not overflow Int arithmetic",
            "hello world",
            extractSearchSnippet("hello   world", likeTerms("world"), maxChars = Int.MAX_VALUE),
        )
        assertEquals(
            "empty plain term must be ignored cleanly",
            "hello world",
            extractSearchSnippetPlain("hello   world", listOf(""), maxChars = 80),
        )
    }

    @Test
    fun snippetPreservesSurrogatePairsWithoutUnpairedCodeUnits() {
        val emoji = "\uD83D\uDE80"
        val mathDoubleStruck = "\uD835\uDD4D" // 𝕍
        val body = "${emoji.repeat(10)}   target_hit   ${mathDoubleStruck.repeat(40)}"
        val snippet = extractSearchSnippetPlain(body, listOf("target_hit"), maxChars = 28)
        for (i in snippet.indices) {
            val ch = snippet[i]
            if (Character.isHighSurrogate(ch)) {
                assertTrue(
                    "High surrogate at index $i must be followed by low surrogate in '$snippet'",
                    i + 1 < snippet.length && Character.isLowSurrogate(snippet[i + 1]),
                )
            }
            if (Character.isLowSurrogate(ch)) {
                assertTrue(
                    "Low surrogate at index $i must be preceded by high surrogate in '$snippet'",
                    i - 1 >= 0 && Character.isHighSurrogate(snippet[i - 1]),
                )
            }
        }
    }

    @Test
    fun findSearchMatchRangesAndWordBoundaryEllipsisWork() {
        val text = "Linear algebra eigenvalues converge quickly"
        val ranges = findSearchMatchRanges(text, listOf("eigen", "ALGEBRA"))
        assertEquals(2, ranges.size)
        assertEquals("algebra", text.substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("eigen", text.substring(ranges[1].first, ranges[1].last + 1))

        val longText = "prefix word " + "filler ".repeat(12) + "eigenvalue target suffix " + "tail ".repeat(10)
        val snippet = extractSearchSnippetPlain(longText, listOf("eigenvalue"), maxChars = 40)
        assertTrue(snippet.contains("eigenvalue"))
        assertTrue(snippet.startsWith("…") || snippet.endsWith("…"))
    }

    @Test
    fun unicodeCaseInsensitiveAndNfdNormalizedMatchingWork() {
        assertTrue(hasNonAsciiTerm(listOf("café")))
        assertTrue(hasNonAsciiTerm(listOf("quantum", "Σ")))
        assertTrue(!hasNonAsciiTerm(listOf("eigenvalue", "matrix_2d")))

        assertTrue(containsUnicodeIgnoreCase("Best CAFÉ in town", normalizeSearchNfc("café")))
        assertTrue(containsUnicodeIgnoreCase("Best cafe\u0301 in town", normalizeSearchNfc("CAFÉ")))
        assertTrue(containsUnicodeIgnoreCase("NAÏVE Bayes & ÜBER", normalizeSearchNfc("naïve")))
        assertTrue(containsUnicodeIgnoreCase("Wavefunction ψ(x)", normalizeSearchNfc("Ψ")))
        assertTrue(containsUnicodeIgnoreCase("Космос и москва", normalizeSearchNfc("Москва")))

        val nfdInput = "Go to cafe\u0301 for NAÏVE tea"
        val nfdRanges = findSearchMatchRanges(nfdInput, listOf("CAFÉ", "naïve"))
        assertEquals(2, nfdRanges.size)
        assertEquals("cafe\u0301", nfdInput.substring(nfdRanges[0].first, nfdRanges[0].last + 1))
        assertEquals("NAÏVE", nfdInput.substring(nfdRanges[1].first, nfdRanges[1].last + 1))

        val nfdSnippet = extractSearchSnippetPlain("Intro ".repeat(20) + "drink cafe\u0301 daily", listOf("CAFÉ"), maxChars = 40)
        assertTrue("Expected NFD snippet hit, got: $nfdSnippet", nfdSnippet.contains("cafe\u0301"))
    }

    @Test
    fun hangulNfdSyllableBoundaryAndSpecialCasefoldMatchAccurately() {
        val nfdHangul = "\u1100\u1161\u1102\u1161"
        val hangulRanges = findSearchMatchRanges(nfdHangul, listOf("\u1102\u1161"))
        assertEquals(listOf(2..3), hangulRanges)

        val turkish = "İstanbul yürüyüş"
        assertTrue(containsUnicodeIgnoreCase(turkish, "istanbul"))
        assertEquals(listOf(0..7), findSearchMatchRanges(turkish, listOf("istanbul")))

        assertTrue(containsUnicodeIgnoreCase("\u212Aelvin", "kelvin"))
        assertTrue(containsUnicodeIgnoreCase("\u017Ftreet", "street"))
    }
}