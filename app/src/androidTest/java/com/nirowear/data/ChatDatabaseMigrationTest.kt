package com.nirowear.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatDatabaseMigrationTest {
    private val dbName = "migration_3_4_test.db"
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun cleanup() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migration3To4AddsPinnedPreservesDataAndSupportsPinRenameAndSearch() =
        runBlocking {
            context.deleteDatabase(dbName)
            val dbFile = context.getDatabasePath(dbName)
            dbFile.parentFile?.mkdirs()

            // Create an exact v3 schema matching app/schemas/com.nirowear.data.ChatDatabase/3.json.
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `conversations` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `conversationId` TEXT NOT NULL, `role` TEXT NOT NULL, `rawContent` TEXT NOT NULL, `status` TEXT NOT NULL, `providerProfileId` TEXT, `providerLabel` TEXT, `modelId` TEXT, `error` TEXT, FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_conversationId` ON `messages` (`conversationId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `openai_phases` (`messageId` INTEGER NOT NULL, `profileId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `phases` TEXT NOT NULL, PRIMARY KEY(`messageId`), FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `composer_draft` (`text` TEXT NOT NULL, `revision` TEXT NOT NULL, `id` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'b8fedd0c9f4b2b75c77bf28e70c8123a')",
                )
                db.execSQL(
                    "INSERT INTO conversations (id, title, updatedAt) VALUES ('c-old', 'Older Algebra', 1000)",
                )
                db.execSQL(
                    "INSERT INTO conversations (id, title, updatedAt) VALUES ('c-new', 'Newer Calculus', 2000)",
                )
                db.execSQL(
                    "INSERT INTO messages (conversationId, role, rawContent, status) VALUES ('c-old', 'USER', 'Compute the eigenvalue of matrix A', 'SUCCESS')",
                )
                db.execSQL(
                    "INSERT INTO messages (conversationId, role, rawContent, status) VALUES ('c-new', 'ASSISTANT', 'Integral converges cleanly', 'SUCCESS')",
                )
                db.version = 3
            }

            val migrated =
                Room
                    .databaseBuilder(context, ChatDatabase::class.java, dbName)
                    .addMigrations(
                        ChatDatabase.MIGRATION_1_2,
                        ChatDatabase.MIGRATION_2_3,
                        ChatDatabase.MIGRATION_3_4,
                    ).build()
            try {
                val dao = migrated.chats()
                val initial = dao.conversations().first()
                assertEquals(listOf("c-new", "c-old"), initial.map { it.id })
                assertTrue("All migrated rows default to unpinned", initial.all { !it.pinned })

                // Pin the older conversation and verify ORDER BY pinned DESC, updatedAt DESC.
                assertEquals(1, dao.setPinned("c-old", true))
                val afterPin = dao.conversations().first()
                assertEquals(listOf("c-old", "c-new"), afterPin.map { it.id })
                assertTrue(afterPin.first().pinned)
                assertFalse(afterPin.last().pinned)

                // Rename and verify title + content search both succeed via searchMessagesChecked.
                dao.retitle("c-old", "Renamed Quantum Notes")
                val titleHits = migrated.searchMessagesChecked("Quantum").getOrThrow()
                assertEquals(1, titleHits.size)
                assertEquals("c-old", titleHits.single().conversationId)
                assertEquals("Renamed Quantum Notes", titleHits.single().conversationTitle)
                assertEquals(1000L, titleHits.single().updatedAt)

                val bodyHits = migrated.searchMessagesChecked("eigenvalue").getOrThrow()
                assertEquals(1, bodyHits.size)
                assertEquals("c-old", bodyHits.single().conversationId)
                assertTrue(bodyHits.single().rawContent.contains("eigenvalue"))
            } finally {
                migrated.close()
            }
        }
}
