package com.nirowear.chat

import com.nirowear.data.StoredMessage
import com.nirowear.provider.ChatRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryBudgetTest {
    private fun msg(
        id: Long,
        role: ChatRole,
        rawContent: String,
    ) = StoredMessage(
        id = id,
        conversationId = "conv",
        role = role.name,
        rawContent = rawContent,
    )

    @Test
    fun dropsOldestTurnsWhilePreservingChronologicalOrderAndLatestMessage() {
        val rows =
            listOf(
                msg(1L, ChatRole.USER, "a".repeat(50)),
                msg(2L, ChatRole.ASSISTANT, "b".repeat(50)),
                msg(3L, ChatRole.USER, "c".repeat(40)),
                msg(4L, ChatRole.ASSISTANT, "d".repeat(40)),
                msg(5L, ChatRole.USER, "e".repeat(30)),
            )
        val trimmed = trimHistoryForContext(rows, maxChars = 115)
        assertEquals(listOf(3L, 4L, 5L), trimmed.map { it.id })
        assertTrue(trimmed.sumOf { it.rawContent.length } <= 115)

        val giantOnly = listOf(msg(1L, ChatRole.USER, "x".repeat(50)), msg(2L, ChatRole.USER, "y".repeat(200)))
        val forced = trimHistoryForContext(giantOnly, maxChars = 100)
        assertEquals(listOf(2L), forced.map { it.id })
        assertEquals(emptyList<StoredMessage>(), trimHistoryForContext(emptyList(), maxChars = 100))

        // Budget landing on an ASSISTANT turn must advance to the next USER turn.
        val assistantBoundary =
            listOf(
                msg(1L, ChatRole.USER, "u1".repeat(25)),
                msg(2L, ChatRole.ASSISTANT, "a1".repeat(30)),
                msg(3L, ChatRole.USER, "u2"),
            )
        val aligned = trimHistoryForContext(assistantBoundary, maxChars = 80)
        assertEquals(listOf(3L), aligned.map { it.id })
        assertEquals(ChatRole.USER.name, aligned.first().role)
    }
}
