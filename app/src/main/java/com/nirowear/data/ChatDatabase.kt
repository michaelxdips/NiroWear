package com.nirowear.data

import android.os.CancellationSignal
import android.os.OperationCanceledException
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "openai_phases",
    foreignKeys = [
        ForeignKey(
            entity = StoredMessage::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class StoredOpenAiPhases(
    @PrimaryKey val messageId: Long,
    val profileId: String,
    val modelId: String,
    val baseUrl: String,
    val phases: String,
)

@Entity(tableName = "composer_draft")
data class StoredComposerDraft(
    val text: String,
    val revision: String,
    @PrimaryKey val id: Int = 1,
)

@Entity(tableName = "conversations")
data class Conversation(
    @PrimaryKey val id: String,
    val title: String,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
)

@Entity(
    tableName = "messages",
    indices = [Index("conversationId")],
    foreignKeys = [
        ForeignKey(
            entity = Conversation::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class StoredMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val role: String,
    val rawContent: String,
    val status: String = "SUCCESS",
    val providerProfileId: String? = null,
    val providerLabel: String? = null,
    val modelId: String? = null,
    val error: String? = null,
)

/**
 * One search hit: a message whose text matched.
 *
 * Search does not use FTS5. Measured on the Wear emulator (Android 14), Android's bundled SQLite
 * answers `no such module: fts5` — it ships FTS3/FTS4 only — so an FTS table would crash the app on
 * the very migration that creates it. A LIKE scan over the messages table is the portable option, and
 * at this data size (one user's chat history) it is also the cheapest: no virtual table, no
 * triggers, no migration, nothing to keep in sync.
 */
data class SearchHit(
    val messageId: Long,
    val conversationId: String,
    val role: String,
    val rawContent: String,
    val conversationTitle: String = "",
    val updatedAt: Long = 0L,
)

/**
 * Case-insensitive substring search over stored message bodies and conversation titles.
 *
 * Pure-ASCII queries stay entirely inside SQLite's ASCII `LIKE` path (single bounded query). When
 * any search term contains non-ASCII Unicode (accents, Greek, Cyrillic, CJK), pure-ASCII terms
 * pre-filter candidates in SQLite while Kotlin evaluates NFC-normalized Unicode case-insensitive
 * matching across bounded 8192-char SQLite `substr(...)` windows so Android's 2 MB `CursorWindow`
 * limit is never exceeded and no schema migration or FTS virtual table is needed. Returns empty
 * rather than throwing: a search box must never crash its screen.
 */
fun ChatDatabase.searchMessages(
    input: String,
    limit: Int = 40,
    cancellationSignal: CancellationSignal? = null,
): List<SearchHit> = searchMessagesChecked(input, limit, cancellationSignal).getOrElse { emptyList() }

private const val SEARCH_CELL_CHAR_LIMIT = 8192

private fun ChatDatabase.rawSearchQuery(
    query: SimpleSQLiteQuery,
    cancellationSignal: CancellationSignal?,
) = if (cancellationSignal != null) {
    openHelper.readableDatabase.query(query, cancellationSignal)
} else {
    openHelper.readableDatabase.query(query)
}

/**
 * Checked variant of [searchMessages] that returns [Result.failure] on SQLite / I/O errors
 * instead of masking them as empty results. Matches across both message bodies and conversation
 * titles, including Unicode case-insensitive queries when any term contains non-ASCII text.
 */
fun ChatDatabase.searchMessagesChecked(
    input: String,
    limit: Int = 40,
    cancellationSignal: CancellationSignal? = null,
): Result<List<SearchHit>> {
    if (limit <= 0) return Result.success(emptyList())
    val terms = likeTerms(input)
    if (terms.isEmpty()) return Result.success(emptyList())
    val plainTerms = unescapeLikeTerms(terms)
    return if (hasNonAsciiTerm(plainTerms)) {
        searchMessagesUnicodeChecked(terms, plainTerms, limit, cancellationSignal)
    } else {
        searchMessagesAsciiChecked(terms, plainTerms, limit, cancellationSignal)
    }
}

private fun ChatDatabase.searchMessagesAsciiChecked(
    terms: List<String>,
    plainTerms: List<String>,
    limit: Int,
    cancellationSignal: CancellationSignal?,
): Result<List<SearchHit>> {
    val anchorTerm = plainTerms.firstOrNull().orEmpty()
    val where = terms.joinToString(" AND ") { "(m.rawContent LIKE ? ESCAPE '\\' OR c.title LIKE ? ESCAPE '\\')" }
    // Bound each cell in SQLite before crossing Android's 2 MB CursorWindow so a single >2 MB row
    // cannot throw SQLiteBlobTooBigException and wipe all matching search results.
    val sql =
        "SELECT m.id, m.conversationId, m.role, " +
            "CASE WHEN length(m.rawContent) <= $SEARCH_CELL_CHAR_LIMIT THEN m.rawContent " +
            "ELSE substr(m.rawContent, max(1, instr(lower(m.rawContent), lower(?)) - 200), 600) END, " +
            "CASE WHEN length(m.rawContent) > $SEARCH_CELL_CHAR_LIMIT " +
            "AND instr(lower(m.rawContent), lower(?)) > 201 THEN 1 ELSE 0 END, " +
            "CASE WHEN length(c.title) <= 2048 THEN c.title ELSE substr(c.title, 1, 2048) END, " +
            "c.updatedAt " +
            "FROM messages m " +
            "JOIN conversations c ON m.conversationId = c.id " +
            "WHERE $where ORDER BY m.id DESC LIMIT ?"
    val bindArgs =
        buildList<Any> {
            add(anchorTerm)
            add(anchorTerm)
            for (term in terms) {
                add("%$term%")
                add("%$term%")
            }
            add(limit.toString())
        }.toTypedArray()
    return try {
        val hits =
            rawSearchQuery(SimpleSQLiteQuery(sql, bindArgs), cancellationSignal).use { cursor ->
                val list = mutableListOf<SearchHit>()
                while (cursor.moveToNext()) {
                    val snippet = extractSearchSnippetPlain(cursor.getString(3).orEmpty(), plainTerms)
                    val leadingTruncated = cursor.getInt(4) == 1 && !snippet.startsWith("…")
                    list +=
                        SearchHit(
                            messageId = cursor.getLong(0),
                            conversationId = cursor.getString(1),
                            role = cursor.getString(2),
                            rawContent = if (leadingTruncated && snippet.isNotEmpty()) "…$snippet" else snippet,
                            conversationTitle = cursor.getString(5).orEmpty(),
                            updatedAt = cursor.getLong(6),
                        )
                }
                list
            }
        Result.success(hits)
    } catch (e: CancellationException) {
        throw e
    } catch (e: OperationCanceledException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

private fun isAsciiCaseFoldSafe(ch: Char): Boolean {
    if (ch.code >= 128) return false
    val lower = ch.lowercaseChar()
    // Exclude i/k/s because Kotlin Unicode ignoreCase folds them with Turkish İ/ı, Kelvin K, and ſ.
    return lower != 'i' && lower != 'k' && lower != 's'
}

private fun ChatDatabase.searchMessagesUnicodeChecked(
    escapedTerms: List<String>,
    plainTerms: List<String>,
    limit: Int,
    cancellationSignal: CancellationSignal?,
): Result<List<SearchHit>> {
    val nfcTerms = plainTerms.map(::normalizeSearchNfc).filter { it.isNotEmpty() }.distinct()
    if (nfcTerms.isEmpty()) return Result.success(emptyList())
    val asciiLikeTerms =
        escapedTerms
            .zip(plainTerms)
            .filter { (_, plain) -> plain.isNotEmpty() && plain.all(::isAsciiCaseFoldSafe) }
            .map { (escaped, _) -> escaped }
    val whereClause =
        if (asciiLikeTerms.isEmpty()) {
            ""
        } else {
            "WHERE " +
                asciiLikeTerms.joinToString(" AND ") {
                    "(m.rawContent LIKE ? ESCAPE '\\' OR c.title LIKE ? ESCAPE '\\')"
                } +
                " "
        }
    val sql =
        "SELECT m.id, m.conversationId, m.role, " +
            "CASE WHEN length(m.rawContent) <= $SEARCH_CELL_CHAR_LIMIT THEN m.rawContent ELSE NULL END, " +
            "length(m.rawContent), " +
            "CASE WHEN length(c.title) <= 2048 THEN c.title ELSE substr(c.title, 1, 2048) END, " +
            "c.updatedAt " +
            "FROM messages m " +
            "JOIN conversations c ON m.conversationId = c.id " +
            whereClause +
            "ORDER BY m.id DESC"
    val bindArgs =
        buildList<Any> {
            for (term in asciiLikeTerms) {
                add("%$term%")
                add("%$term%")
            }
        }.toTypedArray()
    val maxTermLen = nfcTerms.maxOf { it.length }
    val chunkOverlap = (maxTermLen * 3).coerceIn(64, 1024)
    val chunkStep = (SEARCH_CELL_CHAR_LIMIT - chunkOverlap).coerceAtLeast(1024)
    return try {
        val hits = mutableListOf<SearchHit>()
        rawSearchQuery(SimpleSQLiteQuery(sql, bindArgs), cancellationSignal).use { cursor ->
            while (cursor.moveToNext() && hits.size < limit) {
                cancellationSignal?.throwIfCanceled()
                val messageId = cursor.getLong(0)
                val conversationId = cursor.getString(1)
                val role = cursor.getString(2)
                val smallBody = cursor.getString(3)
                val bodyLen = cursor.getLong(4)
                val title = cursor.getString(5).orEmpty()
                val updatedAt = cursor.getLong(6)
                val normalizedTitle = normalizeSearchNfc(title)

                if (smallBody != null) {
                    val normalizedBody = normalizeSearchNfc(smallBody)
                    val allMatched =
                        nfcTerms.all { term ->
                            normalizedBody.indexOf(term, ignoreCase = true) >= 0 ||
                                normalizedTitle.indexOf(term, ignoreCase = true) >= 0
                        }
                    if (allMatched) {
                        val snippet = extractSearchSnippetPlain(smallBody, nfcTerms)
                        hits += SearchHit(messageId, conversationId, role, snippet, title, updatedAt)
                    }
                } else {
                    val matched =
                        BooleanArray(nfcTerms.size) { idx ->
                            normalizedTitle.indexOf(nfcTerms[idx], ignoreCase = true) >= 0
                        }
                    var remaining = matched.count { !it }
                    var firstChunk = ""
                    var snippetChunk: String? = null
                    var snippetOffset = 1L
                    var offset = 1L
                    while (offset <= bodyLen && (remaining > 0 || (offset == 1L && snippetChunk == null))) {
                        cancellationSignal?.throwIfCanceled()
                        val chunkSql =
                            "SELECT substr(rawContent, ?, ?) FROM messages WHERE id = ?"
                        val chunkArgs =
                            arrayOf<Any>(
                                offset.toString(),
                                SEARCH_CELL_CHAR_LIMIT.toString(),
                                messageId.toString(),
                            )
                        val chunk =
                            rawSearchQuery(SimpleSQLiteQuery(chunkSql, chunkArgs), cancellationSignal).use { cc ->
                                if (cc.moveToFirst()) cc.getString(0).orEmpty() else ""
                            }
                        if (chunk.isEmpty()) break
                        if (offset == 1L) firstChunk = chunk
                        val normalizedChunk = normalizeSearchNfc(chunk)
                        var chunkMatchedAny = false
                        for (i in nfcTerms.indices) {
                            if (normalizedChunk.indexOf(nfcTerms[i], ignoreCase = true) >= 0) {
                                chunkMatchedAny = true
                                if (!matched[i]) {
                                    matched[i] = true
                                    remaining--
                                }
                            }
                        }
                        if (snippetChunk == null && chunkMatchedAny) {
                            snippetChunk = chunk
                            snippetOffset = offset
                        }
                        if (remaining == 0 && (snippetChunk != null || offset == 1L)) break
                        offset += chunkStep
                    }
                    if (remaining == 0) {
                        val sourceForSnippet = snippetChunk ?: firstChunk
                        val rawSnippet = extractSearchSnippetPlain(sourceForSnippet, nfcTerms)
                        val leadingTruncated =
                            snippetOffset > 1L &&
                                rawSnippet.isNotEmpty() &&
                                !rawSnippet.startsWith("…")
                        hits +=
                            SearchHit(
                                messageId = messageId,
                                conversationId = conversationId,
                                role = role,
                                rawContent = if (leadingTruncated) "…$rawSnippet" else rawSnippet,
                                conversationTitle = title,
                                updatedAt = updatedAt,
                            )
                    }
                }
            }
        }
        Result.success(hits)
    } catch (e: CancellationException) {
        throw e
    } catch (e: OperationCanceledException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM composer_draft WHERE id = 1")
    suspend fun composerDraft(): StoredComposerDraft?

    suspend fun readComposerDraft(): String? = composerDraft()?.text?.takeIf { it.isNotEmpty() }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putComposerDraft(draft: StoredComposerDraft)

    // Keep the new revision even when the slot is empty, so an older task cannot replay sent text.
    @Query("UPDATE composer_draft SET text = '', revision = lower(hex(randomblob(16))) WHERE id = 1")
    suspend fun clearComposerDraft()

    suspend fun saveComposerDraft(
        text: String,
        revision: String =
            java.util.UUID
                .randomUUID()
                .toString(),
    ) = putComposerDraft(StoredComposerDraft(text, revision))

    @Query("SELECT * FROM conversations ORDER BY pinned DESC, updatedAt DESC")
    fun conversations(): Flow<List<Conversation>>

    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(
        id: String,
        pinned: Boolean,
    ): Int

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestConversation(): Conversation?

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id")
    fun messages(id: String): Flow<List<StoredMessage>>

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id")
    suspend fun snapshot(id: String): List<StoredMessage>

    @Insert suspend fun insertConversation(conversation: Conversation)

    /**
     * Insert a conversation only if it is not already there.
     *
     * A turn cancelled in the window between `insertConversation` and the state write left the prompt
     * with no row at all, so the failure record had nowhere to land (and a committed insert made the
     * retry a duplicate-key crash). IGNORE makes the recovery path idempotent: either the row exists
     * and the record is written, or it is created now.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureConversation(conversation: Conversation)

    /** Unconditional rename, used when the FIRST message of a chat is edited. */
    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun retitle(
        id: String,
        title: String,
    )

    @Insert suspend fun insertMessage(message: StoredMessage): Long

    @Insert suspend fun insertOpenAiPhases(value: StoredOpenAiPhases)

    @Query("DELETE FROM openai_phases WHERE messageId = :id")
    suspend fun deleteOpenAiPhases(id: Long)

    @Query(
        "SELECT p.* FROM openai_phases p JOIN messages m ON m.id = p.messageId WHERE m.conversationId = :id AND m.role = 'ASSISTANT' AND m.status = 'SUCCESS' AND p.profileId = :profileId AND p.modelId = :modelId AND p.baseUrl = :baseUrl",
    )
    suspend fun openAiPhases(
        id: String,
        profileId: String,
        modelId: String,
        baseUrl: String,
    ): List<StoredOpenAiPhases>

    /**
     * Streaming checkpoint.
     *
     * Guarded on the row still being STREAMING. `checkpoints?.cancelAndJoin()` orders the coroutine,
     * not Room's submitted write: a cancel that lands inside an in-flight UPDATE cannot stop it, so a
     * late checkpoint could commit AFTER `finish()` and leave the answer as a stale prefix marked
     * STREAMING with its phase row already inserted. The WHERE clause makes the terminal write win
     * regardless of commit order.
     */
    @Query(
        "UPDATE messages SET rawContent = :text, status = :status, error = :error " +
            "WHERE id = :id AND (:status != 'STREAMING' OR status = 'STREAMING')",
    )
    suspend fun checkpoint(
        id: Long,
        text: String,
        status: String,
        error: String? = null,
    )

    @Transaction
    suspend fun finish(
        id: Long,
        text: String,
        status: String,
        error: String?,
        phases: StoredOpenAiPhases?,
    ) {
        checkpoint(id, text, status, error)
        if (status != "SUCCESS") deleteOpenAiPhases(id)
        if (status == "SUCCESS" && phases != null) {
            require(phases.messageId == id)
            insertOpenAiPhases(phases)
        }
    }

    @Query("UPDATE conversations SET updatedAt = :time WHERE id = :id")
    suspend fun touch(
        id: String,
        time: Long,
    )

    /**
     * Name a conversation that still carries the "New chat" fallback, and only such a conversation.
     *
     * The guard is the point: calling this on every send re-labelled every chat with its latest
     * message, so History stopped showing the question that opened each conversation.
     */
    @Query("UPDATE conversations SET title = :title WHERE id = :id AND title = 'New chat'")
    suspend fun retitleIfUnnamed(
        id: String,
        title: String,
    )

    /**
     * Marks rows a killed process left mid-stream, and drops their continuation records.
     *
     * The status write alone broke the "non-SUCCESS rows carry no phases" invariant that `finish`
     * maintains, leaving orphan rows behind that only the SUCCESS join kept invisible. One transaction,
     * so a crash between the two cannot leave the pair inconsistent again.
     */
    @Transaction
    suspend fun recoverInterrupted() {
        markStreamingStopped()
        deletePhasesOfNonSuccessful()
    }

    @Query("UPDATE messages SET status = 'STOPPED' WHERE status = 'STREAMING'")
    suspend fun markStreamingStopped()

    @Query(
        "DELETE FROM openai_phases " +
            "WHERE EXISTS (SELECT 1 FROM messages m WHERE m.id = openai_phases.messageId AND m.status != 'SUCCESS')",
    )
    suspend fun deletePhasesOfNonSuccessful()

    /**
     * A turn that failed before any assistant row existed.
     *
     * Called when `admit()` never ran, which includes a Stop landing during the credential read. In that
     * window nothing had been written for the turn: a new chat was left as an EMPTY conversation with
     * the typed question gone and the reader claiming "Stopped · partial answer kept" over nothing, and
     * an edit had already replaced the message and truncated the rest, leaving a dangling question.
     * So the USER row is written here (it is what makes the turn exist) and the ASSISTANT row carries
     * the status the turn actually ended in.
     *
     * @param status "STOPPED" for a user cancel, "ERROR" for a failure.
     */
    @Transaction
    suspend fun recordFailure(
        conversationId: String,
        prompt: String?,
        profile: com.nirowear.provider.ProviderProfile?,
        error: String?,
        status: String = "ERROR",
        consumeComposerDraft: Boolean = false,
    ) {
        // No duplicate check on the prompt. This function runs only when `admit()` never ran
        // (ChatViewModel gates it on assistantId == null), and admit is what writes the USER row — so
        // there is no row for this attempt. A text-equality check over the whole conversation was
        // worse than useless: asking "continue" or "yes" a second time matched an OLDER identical
        // message, skipped the insert, and hung the error row under a question the user had not just
        // sent.
        if (prompt != null) {
            insertMessage(StoredMessage(conversationId = conversationId, role = "USER", rawContent = prompt))
        }
        insertMessage(
            StoredMessage(
                conversationId = conversationId,
                role = "ASSISTANT",
                rawContent = "",
                status = status,
                providerProfileId = profile?.id,
                providerLabel = profile?.displayName,
                modelId = profile?.selectedModelId,
                error = error,
            ),
        )
        touch(conversationId, System.currentTimeMillis())
        if (prompt != null && consumeComposerDraft) clearComposerDraft()
    }

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND id > :id")
    suspend fun truncate(
        conversationId: String,
        id: Long,
    )

    @Query(
        "UPDATE messages SET rawContent = :text " +
            "WHERE id = :id AND conversationId = :conversationId AND role = 'USER'",
    )
    suspend fun replaceUser(
        conversationId: String,
        id: Long,
        text: String,
    ): Int

    /** Deletes a conversation and cascades to its messages and OpenAI phase sidecars. */
    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT id FROM messages WHERE conversationId = :conversationId AND role = 'USER' ORDER BY id LIMIT 1")
    suspend fun firstUserMessageId(conversationId: String): Long?

    @Query("SELECT id FROM messages WHERE conversationId = :conversationId AND role = 'USER' ORDER BY id DESC LIMIT 1")
    suspend fun lastUserMessageId(conversationId: String): Long?

    @Transaction
    suspend fun tryEdit(
        conversationId: String,
        id: Long,
        text: String,
    ): Boolean {
        require(text.isNotBlank())
        // The UPDATE is the ownership check: it is scoped to this conversation and to a USER row, so
        // a target that belongs elsewhere matches nothing and nothing is mutated.
        if (replaceUser(conversationId, id, text) != 1) return false
        truncate(conversationId, id)
        return true
    }

    @Transaction
    suspend fun edit(
        conversationId: String,
        id: Long,
        text: String,
    ) {
        require(tryEdit(conversationId, id, text)) { "Not a user message in this conversation" }
    }

    @Transaction
    suspend fun editAndAdmit(
        conversationId: String,
        editId: Long,
        editedText: String,
        profile: com.nirowear.provider.ProviderProfile,
        now: Long = System.currentTimeMillis(),
    ): Long? {
        val firstUserId = firstUserMessageId(conversationId)
        if (!tryEdit(conversationId, editId, editedText)) return null
        if (firstUserId == editId) {
            retitle(conversationId, formatConversationTitle(editedText))
        }
        touch(conversationId, now)
        return insertMessage(
            StoredMessage(
                conversationId = conversationId,
                role = "ASSISTANT",
                rawContent = "",
                status = "STREAMING",
                providerProfileId = profile.id,
                providerLabel = profile.displayName,
                modelId = profile.selectedModelId,
            ),
        )
    }

    @Transaction
    suspend fun retryAndAdmit(
        conversationId: String,
        profile: com.nirowear.provider.ProviderProfile,
        now: Long = System.currentTimeMillis(),
    ): Long? {
        val userId = lastUserMessageId(conversationId) ?: return null
        truncate(conversationId, userId)
        touch(conversationId, now)
        return insertMessage(
            StoredMessage(
                conversationId = conversationId,
                role = "ASSISTANT",
                rawContent = "",
                status = "STREAMING",
                providerProfileId = profile.id,
                providerLabel = profile.displayName,
                modelId = profile.selectedModelId,
            ),
        )
    }

    @Transaction
    suspend fun admit(
        conversationId: String,
        prompt: String?,
        profile: com.nirowear.provider.ProviderProfile,
        consumeComposerDraft: Boolean = false,
    ): Long {
        if (prompt != null) {
            insertMessage(StoredMessage(conversationId = conversationId, role = "USER", rawContent = prompt))
            if (prompt.isNotBlank()) retitleIfUnnamed(conversationId, formatConversationTitle(prompt))
            if (consumeComposerDraft) clearComposerDraft()
        }
        touch(conversationId, System.currentTimeMillis())
        return insertMessage(
            StoredMessage(
                conversationId = conversationId,
                role = "ASSISTANT",
                rawContent = "",
                status = "STREAMING",
                providerProfileId = profile.id,
                providerLabel = profile.displayName,
                modelId = profile.selectedModelId,
            ),
        )
    }
}

internal fun formatConversationTitle(
    raw: String?,
    fallback: String = "New chat",
    maxChars: Int = 60,
): String {
    val normalized = raw.orEmpty().trim().replace(Regex("\\s+"), " ")
    if (normalized.isEmpty()) return fallback
    if (normalized.length <= maxChars) return normalized
    var end = 0
    while (end < normalized.length) {
        val cp = Character.codePointAt(normalized, end)
        val count = Character.charCount(cp)
        if (end + count > maxChars) break
        end += count
    }
    return normalized.substring(0, end).ifEmpty { fallback }
}

@Database(
    entities = [Conversation::class, StoredMessage::class, StoredOpenAiPhases::class, StoredComposerDraft::class],
    version = 4,
    exportSchema = true,
)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chats(): ChatDao

    companion object {
        val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE conversations ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                }
            }

        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS composer_draft " +
                            "(text TEXT NOT NULL, revision TEXT NOT NULL, id INTEGER NOT NULL PRIMARY KEY)",
                    )
                }
            }

        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS openai_phases (messageId INTEGER NOT NULL, profileId TEXT NOT NULL, modelId TEXT NOT NULL, baseUrl TEXT NOT NULL, phases TEXT NOT NULL, PRIMARY KEY(messageId), FOREIGN KEY(messageId) REFERENCES messages(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
                    )
                }
            }
    }
}
