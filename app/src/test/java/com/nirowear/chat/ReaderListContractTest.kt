package com.nirowear.chat

import com.nirowear.data.StoredMessage
import com.nirowear.historyKeysFor
import com.nirowear.provider.ChatRole
import com.nirowear.renderer.ContentBlock
import com.nirowear.renderer.InlineContent
import com.nirowear.renderer.RenderUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Characterisation test for the reader list contract (Task 4.1).
 *
 * The reader renders one entry per (messageId, block) pair, in order, and the anchor logic indexes
 * into that flat list. `historyKeysFor` is the LazyColumn key source: keys must be unique per block,
 * stable for the same input, and numbered per message rather than globally.
 *
 * This pins the real production function. An earlier draft of this test built its own list and
 * asserted on it, which could never fail — the defect class this campaign exists to remove.
 */
class ReaderListContractTest {
    private fun block(label: String) =
        ContentBlock.Heading(4, listOf(InlineContent(label)))

    private fun history(vararg spec: Pair<Long, String>) = spec.map { (id, label) -> id to block(label) }

    @Test
    fun keysAreNumberedPerMessageNotGlobally() {
        val keys = historyKeysFor(history(1L to "a1", 1L to "a2", 2L to "b1"))
        assertEquals(listOf("1:0", "1:1", "2:0"), keys)
    }

    @Test
    fun keysAreUniqueForEveryBlock() {
        val keys = historyKeysFor(history(1L to "a1", 1L to "a2", 1L to "a3", 2L to "b1"))
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun keyOrderFollowsRenderOrder() {
        val keys = historyKeysFor(history(2L to "b1", 1L to "a1"))
        assertEquals(listOf("2:0", "1:0"), keys)
    }

    @Test
    fun sameInputGivesSameKeys() {
        val input = history(1L to "a1", 2L to "b1")
        assertEquals(historyKeysFor(input), historyKeysFor(input))
    }

    @Test
    fun differentMessagesDoNotCollideAtTheSameIndex() {
        val a = historyKeysFor(history(1L to "x"))[0]
        val b = historyKeysFor(history(2L to "x"))[0]
        assertNotEquals(a, b)
    }

    @Test
    fun emptyHistoryHasNoKeys() {
        assertEquals(emptyList<String>(), historyKeysFor(emptyList()))
    }

    @Test
    fun readerOutlineBoundedAnchorsContinuedCodeFilterAndCountAfterWork() {
        val mUser = StoredMessage(id = 1L, conversationId = "c", role = ChatRole.USER.name, rawContent = "Ask", status = "SUCCESS")
        val mAssistant =
            StoredMessage(
                id = 2L,
                conversationId = "c",
                role = ChatRole.ASSISTANT.name,
                rawContent = "# H1\n## H2\nAnswer",
                status = "SUCCESS",
                providerLabel = "OpenAI",
                modelId = "gpt-4o",
            )
        val mBlankAssistant =
            StoredMessage(id = 3L, conversationId = "c", role = ChatRole.ASSISTANT.name, rawContent = "   ", status = "ERROR")
        val blocks =
            listOf(
                1L to ContentBlock.Paragraph(listOf(InlineContent("Ask"))),
                2L to ContentBlock.Heading(1, listOf(InlineContent("H1"))),
                2L to ContentBlock.Heading(2, listOf(InlineContent("H2"))),
                2L to ContentBlock.Heading(4, listOf(InlineContent("Ignored H4"))),
            )
        val outline =
            buildReaderOutline(
                historyBlocks = blocks,
                messageById = mapOf(1L to mUser, 2L to mAssistant),
                youLabel = "You",
                answerLabel = "Assistant",
            )
        assertEquals(2, outline.turns.size)
        assertEquals(listOf("H1", "H2"), outline.headings.map { it.title })

        val anchors = linkedMapOf<String, ReaderAnchor>()
        for (i in 1..30) {
            putBoundedAnchor(anchors, "conv-$i", ReaderAnchor(messageId = i.toLong(), block = 0, offset = 0, contentHash = i, following = false))
        }
        assertEquals(MAX_SCROLL_ANCHORS, anchors.size)
        assertFalse(anchors.containsKey("conv-1"))
        assertTrue(anchors.containsKey("conv-30"))

        val c1 = RenderUnit.CodeChunk("k1", 0, "kotlin", listOf("a"), "a", isFirstChunk = true, isLastChunk = false, blockKey = "b1", highlightLanguage = "kotlin")
        val c2 = RenderUnit.CodeChunk("k2", 0, null, listOf("b"), "b", isFirstChunk = false, isLastChunk = true, blockKey = "b1", highlightLanguage = "kotlin")
        assertTrue(isContinuedCodeChunk(listOf(c1, c2), 1))

        val filtered = filterContextMessages(listOf(mUser, mAssistant, mBlankAssistant), excludeId = -1L)
        assertEquals(listOf(1L, 2L), filtered.map { it.id })
        assertEquals(2, countMessagesAfter(listOf(mUser, mAssistant, mBlankAssistant), "c", 1L))

        assertEquals(1, resolveBlockToUnitIndex(0, unitRanges = listOf(0..1), leadingItems = 1))
        assertEquals(0, resolveBlockToUnitIndex(-1, unitRanges = listOf(0..1), leadingItems = 1))
    }
}
