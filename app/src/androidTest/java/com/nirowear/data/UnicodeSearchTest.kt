package com.nirowear.data

import android.os.CancellationSignal
import android.os.OperationCanceledException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnicodeSearchTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: ChatDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChatDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun unicodeCaseInsensitiveMatchesAccentsGreekCyrillicNfdAndMixedTerms(): Unit =
        runBlocking {
            val dao = database.chats()
            dao.insertConversation(Conversation("c-latin", "Paris CAFÉ notes", 100L))
            dao.insertMessage(StoredMessage(conversationId = "c-latin", role = "USER", rawContent = "Ordered espresso at cafe\u0301"))

            dao.insertConversation(Conversation("c-greek", "Physics", 200L))
            dao.insertMessage(StoredMessage(conversationId = "c-greek", role = "ASSISTANT", rawContent = "State ψ(x) with Σ_n"))

            dao.insertConversation(Conversation("c-cyr", "Geography", 300L))
            dao.insertMessage(StoredMessage(conversationId = "c-cyr", role = "ASSISTANT", rawContent = "Столица — москва"))

            dao.insertConversation(Conversation("c-mix", "Quantum Optics", 400L))
            dao.insertMessage(StoredMessage(conversationId = "c-mix", role = "USER", rawContent = "Discussion at the café on entanglement"))

            val cafeHits = database.searchMessagesChecked("café").getOrThrow()
            assertEquals(setOf("c-latin", "c-mix"), cafeHits.map { it.conversationId }.toSet())

            val psiHits = database.searchMessagesChecked("Ψ").getOrThrow()
            assertEquals(listOf("c-greek"), psiHits.map { it.conversationId })

            val moscowHits = database.searchMessagesChecked("Москва").getOrThrow()
            assertEquals(listOf("c-cyr"), moscowHits.map { it.conversationId })

            val mixedHits = database.searchMessagesChecked("quantum CAFÉ").getOrThrow()
            assertEquals(listOf("c-mix"), mixedHits.map { it.conversationId })
        }

    @Test
    fun unicodeChunkScanHandlesLargeBodyAndBoundaryStraddleWithoutCursorOverflow(): Unit =
        runBlocking {
            val dao = database.chats()
            dao.insertConversation(Conversation("c-large", "Long Document", 500L))
            // Place a target exactly across the 8192-char boundary, plus a second hit deep in the body.
            val prefix = "a".repeat(8189)
            val largeBody = "${prefix}CAFÉ_BOUNDARY " + "b".repeat(8000) + " конечный_сигнал end"
            dao.insertMessage(StoredMessage(conversationId = "c-large", role = "ASSISTANT", rawContent = largeBody))

            val boundaryHits = database.searchMessagesChecked("café_boundary").getOrThrow()
            assertEquals(listOf("c-large"), boundaryHits.map { it.conversationId })
            assertTrue(
                "Expected snippet containing CAFÉ_BOUNDARY, got: ${boundaryHits.first().rawContent}",
                boundaryHits.first().rawContent.contains("CAFÉ_BOUNDARY"),
            )

            val deepHits = database.searchMessagesChecked("КОНЕЧНЫЙ_СИГНАЛ").getOrThrow()
            assertEquals(listOf("c-large"), deepHits.map { it.conversationId })
            assertTrue(
                "Expected leading ellipsis on deep hit, got: ${deepHits.first().rawContent}",
                deepHits.first().rawContent.startsWith("…"),
            )
            assertTrue(
                "Expected snippet containing конечный_сигнал, got: ${deepHits.first().rawContent}",
                deepHits.first().rawContent.contains("конечный_сигнал"),
            )
        }

    @Test
    fun unicodeBypassHandlesCaseFoldSafeIKSHangulJamoAndCancellationSignal(): Unit =
        runBlocking {
            val dao = database.chats()
            dao.insertConversation(Conversation("c-turkish", "City", 600L))
            dao.insertMessage(StoredMessage(conversationId = "c-turkish", role = "USER", rawContent = "İstanbul bridge α"))

            dao.insertConversation(Conversation("c-kelvin", "Physics", 700L))
            dao.insertMessage(StoredMessage(conversationId = "c-kelvin", role = "USER", rawContent = "\u212Aelvin scale α"))

            dao.insertConversation(Conversation("c-longs", "Old Print", 800L))
            dao.insertMessage(StoredMessage(conversationId = "c-longs", role = "USER", rawContent = "\u017Ftreet map α"))

            dao.insertConversation(Conversation("c-hangul-nfd", "Korean NFD", 900L))
            dao.insertMessage(StoredMessage(conversationId = "c-hangul-nfd", role = "USER", rawContent = "글자 \u1100\u1161 예시"))

            dao.insertConversation(Conversation("c-hangul-nfc", "Korean NFC", 1000L))
            dao.insertMessage(StoredMessage(conversationId = "c-hangul-nfc", role = "USER", rawContent = "글자 가 예시"))

            assertEquals(listOf("c-turkish"), database.searchMessagesChecked("istanbul α").getOrThrow().map { it.conversationId })
            assertEquals(listOf("c-kelvin"), database.searchMessagesChecked("kelvin α").getOrThrow().map { it.conversationId })
            assertEquals(listOf("c-longs"), database.searchMessagesChecked("street α").getOrThrow().map { it.conversationId })

            assertEquals(
                setOf("c-hangul-nfd", "c-hangul-nfc"),
                database.searchMessagesChecked("가").getOrThrow().map { it.conversationId }.toSet(),
            )
            assertEquals(
                setOf("c-hangul-nfd", "c-hangul-nfc"),
                database.searchMessagesChecked("\u1100\u1161").getOrThrow().map { it.conversationId }.toSet(),
            )

            val signal = CancellationSignal().apply { cancel() }
            var unicodeCanceled = false
            try {
                database.searchMessagesChecked("α", cancellationSignal = signal)
            } catch (_: OperationCanceledException) {
                unicodeCanceled = true
            }
            assertTrue("Expected OperationCanceledException for cancelled Unicode search", unicodeCanceled)

            var asciiCanceled = false
            try {
                database.searchMessagesChecked("bridge", cancellationSignal = signal)
            } catch (_: OperationCanceledException) {
                asciiCanceled = true
            }
            assertTrue("Expected OperationCanceledException for cancelled ASCII search", asciiCanceled)
        }
}
