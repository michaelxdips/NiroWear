package com.nirowear.chat

import android.app.Application
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nirowear.FailureToken
import com.nirowear.NiroApplication
import com.nirowear.data.Conversation
import com.nirowear.data.StoredMessage
import com.nirowear.data.StoredOpenAiPhases
import com.nirowear.data.VoiceLanguagePref
import com.nirowear.data.formatConversationTitle
import com.nirowear.provider.ChatMessage
import com.nirowear.provider.ChatRequest
import com.nirowear.provider.ChatRole
import com.nirowear.provider.Endpoints
import com.nirowear.provider.OpenAiContinuation
import com.nirowear.provider.OpenAiPhase
import com.nirowear.provider.ProviderError
import com.nirowear.provider.ProviderType
import com.nirowear.provider.SafeProviderException
import com.nirowear.provider.StreamEvent
import com.nirowear.security.CredentialUnavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// Decouple fast in-memory UI streaming from durable SQLite checkpoints, scaling intervals up
// as the accumulated buffer grows (#119) so long answers avoid quadratic string-copy / DB churn.
private const val UI_EMIT_INTERVAL_MS = 50L
private const val CHECKPOINT_INTERVAL_MS = 1000L

internal fun adaptiveUiEmitIntervalMs(length: Int): Long =
    when {
        length >= 131_072 -> 300L
        length >= 32_768 -> 150L
        else -> UI_EMIT_INTERVAL_MS
    }

internal fun adaptiveCheckpointIntervalMs(length: Int): Long =
    when {
        length >= 131_072 -> 5_000L
        length >= 32_768 -> 2_500L
        else -> CHECKPOINT_INTERVAL_MS
    }

/** Attempts before history gives up and shows the error: 1 s, 2 s, 4 s, then stop. */
private const val MAX_HISTORY_RETRIES = 3L

/**
 * A turn refused before anything was sent or written, carrying the message to show. It exists
 * because a bare `error(...)`/`check(...)` throws IllegalStateException, which the generic catch
 * turned into "Cannot send. Check provider setup or local storage." — so a stale edit target told
 * the user their provider was misconfigured and their edited text was gone with no explanation.
 */
private class TurnRefused(
    override val message: String,
) : Exception(message)

data class ChatState(
    val rawMarkdown: String? = null,
    val generating: Boolean = false,
    val working: Boolean = false,
    val interrupted: Boolean = false,
    val error: String? = null,
    val failedDeleteId: String? = null,
    val conversationId: String? = null,
    val loadedConversationId: String? = null,
    val unsaved: Boolean = false,
    val turnSeq: Long = 0L,
    val editTruncateCount: Int = 0,
)

/** Deterministic local stream, not a provider response. */
fun fakeStream(source: String) =
    flow {
        var offset = 0
        var chunk = 0
        val sizes = intArrayOf(32, 1, 47, 7, 53)
        while (offset < source.length) {
            var end = (offset + sizes[chunk++ % sizes.size]).coerceAtMost(source.length)
            if (end < source.length && source[end - 1].isHighSurrogate() && source[end].isLowSurrogate()) end++
            emit(source.substring(offset, end))
            offset = end
            delay(80)
        }
    }

/**
 * Retries transient history queries up to [maxRetries] times with exponential backoff and, when
 * [catchTerminal] is true, emits an empty list after exhaustion so passive collectors do not crash.
 */
internal fun Flow<List<Conversation>>.retryHistoryReads(
    maxRetries: Long = MAX_HISTORY_RETRIES,
    backoffMs: (Long) -> Long = { attempt ->
        (1000L shl attempt.coerceAtMost(2L).toInt()).coerceAtMost(4000L)
    },
    onRetrying: () -> Unit,
    onExhausted: () -> Unit,
    catchTerminal: Boolean,
): Flow<List<Conversation>> {
    val retried =
        retryWhen { error, attempt ->
            if (error is CancellationException) throw error
            if (attempt >= maxRetries) {
                onExhausted()
                false
            } else {
                onRetrying()
                delay(backoffMs(attempt))
                true
            }
        }
    return if (catchTerminal) {
        retried.catch { error ->
            if (error is CancellationException) throw error
            onExhausted()
            emit(emptyList())
        }
    } else {
        retried
    }
}

/** Monotonically advances [current]'s raw content so an out-of-order flush never regresses streamed text. */
internal fun advanceLiveContent(
    current: StoredMessage?,
    snapshot: String,
): StoredMessage? =
    if (current != null && snapshot.length > current.rawContent.length) {
        current.copy(rawContent = snapshot)
    } else {
        current
    }

/** True when [rows] from Room have superseded [live]'s finalized non-streaming overlay. */
internal fun isLivePersisted(
    rows: List<StoredMessage>,
    live: StoredMessage?,
    id: String = live?.conversationId.orEmpty(),
): Boolean {
    if (live == null || live.conversationId != id || live.status == "STREAMING") return false
    var sawId = false
    for (row in rows) {
        if (row.id != live.id) continue
        sawId = true
        if (row.status == live.status &&
            row.rawContent == live.rawContent &&
            row.error == live.error
        ) {
            return true
        }
    }
    // A finalized overlay whose row no longer exists in Room (deleted/truncated) must not be
    // resurrected into the transcript; only an unsaved row still marked STREAMING stays overlaid.
    return !sawId
}

/** Character budget for conversation history sent on each turn; stored history stays complete. */
internal const val MAX_CONTEXT_CHARS = 120_000

internal fun trimHistoryForContext(
    rows: List<StoredMessage>,
    maxChars: Int = MAX_CONTEXT_CHARS,
): List<StoredMessage> {
    if (rows.isEmpty()) return rows
    var total = 0
    var start = rows.size
    for (i in rows.indices.reversed()) {
        val len = rows[i].rawContent.length
        if (start < rows.size && total + len > maxChars) break
        total += len
        start = i
    }
    // Never trim onto a leading ASSISTANT message: Anthropic Messages (and other strict turn APIs)
    // reject conversations whose first turn is not USER.
    while (start < rows.lastIndex && rows[start].role != ChatRole.USER.name) {
        start++
    }
    return if (start == 0) rows else rows.subList(start, rows.size)
}

/** Single-pass merge of the in-memory streaming row onto [rows] for conversation [id]. */
internal fun mergeLiveMessage(
    rows: List<StoredMessage>,
    live: StoredMessage?,
    id: String,
): List<StoredMessage> {
    if (live?.conversationId != id) return rows
    val merged = ArrayList<StoredMessage>(rows.size + 1)
    var replaced = false
    for (row in rows) {
        if (row.id == live.id) {
            merged.add(live)
            replaced = true
        } else {
            merged.add(row)
        }
    }
    if (!replaced) merged.add(live)
    return merged
}

class ChatViewModel private constructor(
    application: Application,
    savedState: SavedStateHandle?,
    private val testScope: CoroutineScope?,
    testDao: com.nirowear.data.ChatDao?,
) : AndroidViewModel(application) {
    @JvmOverloads
    constructor(
        application: Application,
        savedState: SavedStateHandle? = null,
    ) : this(application, savedState, testScope = null, testDao = null)

    internal constructor(
        application: Application,
        testScope: CoroutineScope,
        testDao: com.nirowear.data.ChatDao,
    ) : this(application, savedState = null, testScope = testScope, testDao = testDao)

    private val app = application as NiroApplication

    // Kept as a direct nullable field (not `by lazy` delegate) so reflection in HistoryReadFailureTest
    // can swap `dao` while still deferring Room database open off the Main thread on cold start.
    @Volatile private var dao: com.nirowear.data.ChatDao? = testDao

    private val activeScope: CoroutineScope get() = testScope ?: viewModelScope

    private fun requireDao(): com.nirowear.data.ChatDao = dao ?: app.database.chats().also { dao = it }

    val settings get() = app.settings.state

    /**
     * History list, resilient to a transient Room failure.
     *
     * `catch { emit(emptyList()) }` reported the error and then COMPLETED the flow: one SQLITE_BUSY
     * or disk hiccup left History permanently empty for the life of this ViewModel (which survives
     * rotation, so until process death), and the message was then overwritten by the next
     * conversation open. `retryWhen` keeps the upstream alive and backs off instead.
     */
    private fun retryingConversations(chatsDao: com.nirowear.data.ChatDao = requireDao()): Flow<List<Conversation>> =
        chatsDao
            .conversations()
            .onEach {
                mutableState.update { current ->
                    if (current.error == FailureToken.HISTORY_RETRYING ||
                        current.error == FailureToken.HISTORY_UNREADABLE
                    ) {
                        current.copy(error = null)
                    } else {
                        current
                    }
                }
            }.retryHistoryReads(
                onRetrying = {
                    mutableState.update { it.copy(error = FailureToken.HISTORY_RETRYING) }
                },
                onExhausted = {
                    // Bounded on purpose: retrying every few seconds forever is a radio-and-CPU leak
                    // on a watch when the database is genuinely broken. The error stays on screen,
                    // and reopening the app starts a fresh subscription.
                    mutableState.update { it.copy(error = FailureToken.HISTORY_UNREADABLE) }
                },
                catchTerminal = true,
            )

    // Lazy cold Flow: never opens Room on the Main thread during ChatViewModel construction.
    val conversations: Flow<List<Conversation>> =
        flow {
            val chatsDao = withContext(Dispatchers.IO) { requireDao() }
            emitAll(retryingConversations(chatsDao))
        }
    val messages = MutableStateFlow<List<StoredMessage>>(emptyList())
    private val mutableDeletingIds = MutableStateFlow<Set<String>>(emptySet())
    val deletingIds: StateFlow<Set<String>> = mutableDeletingIds.asStateFlow()
    private val liveAnswer = MutableStateFlow<StoredMessage?>(null)
    private val streamingBaseRows = MutableStateFlow<List<StoredMessage>?>(null)
    private var history: Job? = null
    private val ready = CompletableDeferred<Unit>()

    /** True once init has failed. A completed-exceptionally deferred looks "completed" to isCompleted. */
    private var initFailed = false

    private val mutableState = MutableStateFlow(ChatState())
    val state = mutableState.asStateFlow()
    private var generation: Job? = null
    private var cancelledGeneration: Job? = null
    private var pendingSave: (suspend () -> Unit)? = null

    private fun cancelGeneration() {
        val current = generation ?: return
        cancelledGeneration = current
        generation = null
        current.cancel()
    }

    init {
        if (testScope == null) {
            // Background key cleanup is serialized against save()/delete() by ProviderSettings.mutex, so it
            // runs independently without blocking startup readiness or the first Send.
            activeScope.launch(Dispatchers.IO) {
                try {
                    app.settings.recover()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableState.update { it.copy(error = FailureToken.KEY_CLEANUP_PENDING) }
                }
            }
        }
        activeScope.launch {
            try {
                val latestConversation =
                    withContext(Dispatchers.IO) {
                        val chats = requireDao()
                        chats.recoverInterrupted()
                        chats.latestConversation()
                    }
                latestConversation?.let {
                    mutableState.update { state -> state.copy(conversationId = it.id) }
                    observe(it.id)
                }
                mutableState.update { current ->
                    if (current.error == FailureToken.HISTORY_UNAVAILABLE) current.copy(error = null) else current
                }
                ready.complete(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                initFailed = true
                mutableState.update { it.copy(error = FailureToken.HISTORY_UNAVAILABLE) }
                ready.completeExceptionally(IllegalStateException("History unavailable"))
            }
        }
    }

    fun open(id: String) {
        // `initFailed` matters here too: a deferred completed exceptionally still reports
        // isCompleted, so this used to pass and then wipe the only diagnostic ("History unavailable")
        // with a fresh empty ChatState while starting an observer that can never deliver.
        if (initFailed ||
            mutableState.value.generating ||
            mutableState.value.unsaved ||
            !ready.isCompleted ||
            id in mutableDeletingIds.value
        ) {
            return
        }
        streamingBaseRows.value = null
        liveAnswer.value = null
        mutableState.update { ChatState(conversationId = id, turnSeq = it.turnSeq) }
        observe(id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observe(id: String) {
        history?.cancel()
        messages.value = emptyList()
        history =
            activeScope.launch {
                try {
                    streamingBaseRows
                        .flatMapLatest { frozen ->
                            if (frozen != null && frozen.firstOrNull()?.conversationId == id) {
                                // While streaming, merge in-memory deltas onto the admitted snapshot
                                // without re-querying the full Room messages table on every checkpoint.
                                liveAnswer.map { live -> mergeLiveMessage(frozen, live, id) }
                            } else {
                                combine(requireDao().messages(id), liveAnswer) { rows, live ->
                                    if (isLivePersisted(rows, live, id)) {
                                        // Room now holds the finalized row (or the row was deleted); release
                                        // the in-memory copy without a stale-status or blank-flash window.
                                        liveAnswer.compareAndSet(live, null)
                                        rows
                                    } else {
                                        mergeLiveMessage(rows, live, id)
                                    }
                                }
                            }
                        }.retryWhen { error, attempt ->
                            // Same reason as `conversations`: one transient read error must not end the
                            // observation of the open conversation forever — but bounded, so a broken
                            // database does not retry forever in the background.
                            if (error is CancellationException) throw error
                            if (attempt >= MAX_HISTORY_RETRIES) {
                                mutableState.update { it.copy(error = FailureToken.HISTORY_UNREADABLE) }
                                false
                            } else {
                                mutableState.update { it.copy(error = FailureToken.HISTORY_RETRYING) }
                                delay((1000L shl attempt.coerceAtMost(2L).toInt()).coerceAtMost(4000L))
                                true
                            }
                        }.collect { rows ->
                            messages.value = rows
                            mutableState.update { current ->
                                val clearedError =
                                    if (current.error == FailureToken.HISTORY_RETRYING ||
                                        current.error == FailureToken.HISTORY_UNREADABLE
                                    ) {
                                        null
                                    } else {
                                        current.error
                                    }
                                if (current.conversationId == id &&
                                    (current.loadedConversationId != id || clearedError != current.error)
                                ) {
                                    current.copy(loadedConversationId = id, error = clearedError)
                                } else {
                                    current
                                }
                            }
                        }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableState.update { it.copy(error = FailureToken.HISTORY_UNREADABLE) }
                }
            }
    }

    fun newChat() {
        if (initFailed || mutableState.value.generating || mutableState.value.unsaved || !ready.isCompleted) return
        streamingBaseRows.value = null
        liveAnswer.value = null
        history?.cancel()
        messages.value = emptyList()
        mutableState.update { ChatState(turnSeq = it.turnSeq) }
    }

    fun deleteConversation(id: String) {
        val decision =
            decideConversationDelete(
                initFailed = initFailed,
                generating = mutableState.value.generating,
                unsaved = mutableState.value.unsaved,
                readyCompleted = ready.isCompleted,
                activeConversationId = mutableState.value.conversationId,
                targetId = id,
            )
        if (decision == DeleteDecision.BLOCKED || id in mutableDeletingIds.value) return
        mutableDeletingIds.update { it + id }
        activeScope.launch {
            try {
                withContext(Dispatchers.IO + NonCancellable) {
                    requireDao().deleteConversation(id)
                }
                if (mutableState.value.conversationId == id) {
                    cancelGeneration()
                    streamingBaseRows.value = null
                    liveAnswer.value = null
                    history?.cancel()
                    messages.value = emptyList()
                    mutableState.update { ChatState(turnSeq = it.turnSeq) }
                } else {
                    mutableState.update { current ->
                        if (current.error == FailureToken.DELETE_FAILED &&
                            (current.failedDeleteId == null || current.failedDeleteId == id)
                        ) {
                            current.copy(error = null, failedDeleteId = null)
                        } else {
                            current
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(error = FailureToken.DELETE_FAILED, failedDeleteId = id) }
            } finally {
                mutableDeletingIds.update { it - id }
            }
        }
    }

    fun renameConversation(
        conversationId: String,
        newTitle: String,
    ) {
        val normalized = formatConversationTitle(newTitle, fallback = "")
        if (initFailed || !ready.isCompleted || normalized.isEmpty()) return
        activeScope.launch {
            try {
                withContext(Dispatchers.IO + NonCancellable) {
                    requireDao().retitle(conversationId, normalized)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(error = FailureToken.HISTORY_UNREADABLE) }
            }
        }
    }

    fun togglePinConversation(
        conversationId: String,
        pinned: Boolean,
    ) {
        if (initFailed || !ready.isCompleted) return
        activeScope.launch {
            try {
                withContext(Dispatchers.IO + NonCancellable) {
                    requireDao().setPinned(conversationId, pinned)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(error = FailureToken.HISTORY_UNREADABLE) }
            }
        }
    }

    fun clearTransientError(expected: String? = null) {
        mutableState.update { current ->
            if (expected == null || current.error == expected) {
                current.copy(
                    error = null,
                    failedDeleteId =
                        if (expected == null || expected == FailureToken.DELETE_FAILED) {
                            null
                        } else {
                            current.failedDeleteId
                        },
                )
            } else {
                current
            }
        }
    }

    fun setVoiceLanguagePref(pref: VoiceLanguagePref) {
        activeScope.launch {
            runCatching {
                app.settings.setVoiceLanguagePref(pref)
            }.onFailure { error ->
                if (error is CancellationException) throw error
                mutableState.update { it.copy(error = FailureToken.SETTINGS_UNAVAILABLE) }
            }
        }
    }

    fun editTruncateCount(messageId: Long?): Int =
        countMessagesAfter(messages.value, mutableState.value.conversationId, messageId)

    fun setEditingMessage(messageId: Long?) {
        val count = editTruncateCount(messageId)
        mutableState.update { it.copy(editTruncateCount = count) }
    }

    // Task state can be captured while Send is still writing. Keep its text, but use it only
    // if Room still has the revision this editor opened on. A save or committed Send supersedes it.
    private val draftMutex = Mutex()
    private var restoredComposer = savedState?.get<Bundle>("composer")?.takeIf { it.containsKey("text") }
    private var composerRevision: String? = null
    private var lastPersistedDraft: String? = null
    private var composerLoaded = false
    var composerField by mutableStateOf(TextFieldValue())
    var composerBusy by mutableStateOf(false)
    var composerLive = false
    var pendingDictation: String? = null
    internal var niroBoardPageState by mutableStateOf(NiroBoardPageState())

    init {
        savedState?.setSavedStateProvider("composer", ::composerTaskSnapshot)
    }

    internal fun composerTaskSnapshot(): Bundle {
        if (!composerLoaded) return restoredComposer ?: Bundle()
        return Bundle().apply {
            if (composerLive) {
                putString("text", composerField.text)
                putInt("start", composerField.selection.start)
                putInt("end", composerField.selection.end)
                putString("revision", composerRevision)
            }
        }
    }

    suspend fun loadComposerDraft() {
        draftMutex.withLock {
            if (composerLoaded) return
            val stored = withContext(Dispatchers.IO) { requireDao().composerDraft() }
            val restored = restoredComposer
            composerRevision = stored?.revision
            lastPersistedDraft = stored?.text.orEmpty()
            composerField =
                if (restored != null && restored.getString("revision") == composerRevision) {
                    TextFieldValue(
                        restored.getString("text").orEmpty(),
                        TextRange(restored.getInt("start"), restored.getInt("end")),
                    )
                } else {
                    val text = stored?.text.orEmpty()
                    TextFieldValue(text, TextRange(text.length))
                }
            composerLive = restored != null && restored.getString("revision") == composerRevision
            restoredComposer = null
            composerLoaded = true
        }
    }

    suspend fun saveComposerDraft(
        text: String,
        keepLive: Boolean = false,
    ) {
        draftMutex.withLock { saveComposerDraftLocked(text, keepLive) }
    }

    private suspend fun saveComposerDraftLocked(
        text: String,
        keepLive: Boolean = false,
    ) {
        val revision =
            java.util.UUID
                .randomUUID()
                .toString()
        // Once the write starts, publish its revision even if Activity recreation cancels Back.
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { requireDao().saveComposerDraft(text, revision) }
            lastPersistedDraft = text
            composerRevision = revision
            if (!keepLive) composerLive = false
        }
    }

    fun persistDraftIfLive() {
        if (!composerLoaded || composerBusy || !composerLive) return
        activeScope.launch {
            draftMutex.withLock {
                if (!composerLoaded || composerBusy || !composerLive) return@withLock
                val snapshot = composerField.text
                if (snapshot == lastPersistedDraft) return@withLock
                runCatching { saveComposerDraftLocked(snapshot, keepLive = true) }
            }
        }
    }

    private fun composerCommitted() {
        composerField = TextFieldValue()
        lastPersistedDraft = ""
        composerLoaded = false
        composerLive = false
    }

    /** True means the job started, not that a message committed. */
    fun send(prompt: String?): Boolean = generate(prompt)

    /** Send closes the editor only after the latest text is durable in the draft slot. */
    fun sendComposer(
        prompt: String,
        onDraftSaved: (Boolean) -> Unit,
    ): Boolean = generate(prompt, onDraftSaved = onDraftSaved)

    private fun generate(
        prompt: String?,
        editId: Long? = null,
        editedText: String? = null,
        retry: Boolean = false,
        onDraftSaved: ((Boolean) -> Unit)? = null,
    ): Boolean {
        val activeConversationId = mutableState.value.conversationId
        if (prompt?.isBlank() == true || mutableState.value.unsaved || mutableState.value.generating ||
            generation?.isActive == true ||
            (activeConversationId != null && activeConversationId in mutableDeletingIds.value)
        ) {
            return false
        }
        // `open`/`newChat` refuse to run before init settles; a send must too. Without this a failed
        // init still created a conversation, observed it, then threw at `ready.await()`, so the user
        // saw a provider-setup error over a "History unavailable. No messages changed." state — and
        // a conversation row had in fact been written.
        if (initFailed || !ready.isCompleted) {
            mutableState.update { it.copy(error = FailureToken.HISTORY_UNAVAILABLE) }
            return false
        }
        liveAnswer.value = null
        streamingBaseRows.value = null
        mutableState.update {
            it.copy(
                generating = true,
                working = false,
                interrupted = false,
                error = null,
                rawMarkdown = null,
                turnSeq = it.turnSeq + 1L,
                editTruncateCount = 0,
            )
        }
        // The conversation is created as the FIRST thing the job does, before the settings and
        // credential reads. It used to be created after them, so a failure earlier than that (no
        // profile, missing key, unreadable settings) left `conversationId` null and the typed prompt
        // only in the composer — which the reader unmounts while generating. That send silently cost
        // the user their question.
        val newConversationId =
            if (mutableState.value.conversationId == null) {
                java.util.UUID
                    .randomUUID()
                    .toString()
            } else {
                null
            }
        generation =
            activeScope.launch {
                val chats = requireDao()
                var assistantId: Long? = null
                val text = StringBuilder()
                var terminal = "ERROR"
                var failure: String? = null
                var localPhases: StoredOpenAiPhases? = null
                var checkpoints: Job? = null
                var uiFlusher: Job? = null
                var usedProfile: com.nirowear.provider.ProviderProfile? = null
                var nothingSent = false
                var wrote = false
                try {
                    if (onDraftSaved != null) {
                        nothingSent = true
                        try {
                            saveComposerDraft(requireNotNull(prompt))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            onDraftSaved(false)
                            return@launch
                        } finally {
                            composerBusy = false
                        }
                        nothingSent = false
                        onDraftSaved(true)
                    }
                    if (newConversationId != null) {
                        chats.insertConversation(
                            Conversation(
                                newConversationId,
                                formatConversationTitle(prompt),
                                System.currentTimeMillis(),
                            ),
                        )
                        mutableState.update { it.copy(conversationId = newConversationId) }
                        observe(newConversationId)
                    }
                    ready.await()
                    val config = settings.first()
                    check(config.error == null) { "Provider settings unavailable" }
                    val profile = config.selected ?: throw SafeProviderException(ProviderError.PROVIDER_REQUIRED)
                    usedProfile = profile
                    val secret = withContext(Dispatchers.IO) { app.secrets.read(profile.credentialRef) }
                    val conversationId =
                        mutableState.value.conversationId ?: newConversationId ?: error("No conversation")
                    val newAssistantId =
                        withContext(NonCancellable) {
                            when {
                                editId != null -> {
                                    chats.editAndAdmit(
                                        conversationId,
                                        editId,
                                        requireNotNull(editedText),
                                        profile,
                                    ) ?: run {
                                        nothingSent = true
                                        throw TurnRefused(FailureToken.MESSAGE_GONE)
                                    }
                                }

                                retry -> {
                                    chats.retryAndAdmit(conversationId, profile)
                                        ?: run {
                                            nothingSent = true
                                            throw TurnRefused(FailureToken.NOTHING_TO_RETRY)
                                        }
                                }

                                onDraftSaved != null -> {
                                    draftMutex.withLock {
                                        chats.admit(conversationId, prompt?.trim(), profile, true).also {
                                            composerCommitted()
                                        }
                                    }
                                }

                                else -> {
                                    chats.admit(conversationId, prompt?.trim(), profile, false)
                                }
                            }.also {
                                assistantId = it
                                if (editId != null || retry) wrote = true
                            }
                        }
                    currentCoroutineContext().ensureActive()
                    val admitted = chats.snapshot(conversationId)
                    val assistantRow =
                        admitted.lastOrNull { it.id == newAssistantId }
                            ?: throw TurnRefused(FailureToken.SEND_FAILED)
                    liveAnswer.value = assistantRow
                    streamingBaseRows.value = admitted
                    val rows =
                        trimHistoryForContext(
                            filterContextMessages(admitted, newAssistantId),
                        )
                    var lastUiPublishNs = 0L
                    var publishedUiLength = 0
                    uiFlusher =
                        launch(Dispatchers.Default) {
                            while (isActive) {
                                val intervalMs =
                                    synchronized(text) { adaptiveUiEmitIntervalMs(text.length) }
                                delay(intervalMs)
                                val snapshot =
                                    synchronized(text) {
                                        if (text.length == publishedUiLength) {
                                            null
                                        } else {
                                            publishedUiLength = text.length
                                            lastUiPublishNs = System.nanoTime()
                                            text.toString()
                                        }
                                    }
                                if (snapshot != null) {
                                    liveAnswer.update { advanceLiveContent(it, snapshot) }
                                }
                            }
                        }
                    checkpoints =
                        launch(Dispatchers.IO) {
                            var checkpointedLength = 0
                            while (isActive) {
                                val intervalMs =
                                    synchronized(text) { adaptiveCheckpointIntervalMs(text.length) }
                                delay(intervalMs)
                                val content =
                                    synchronized(text) {
                                        if (text.length == checkpointedLength) {
                                            null
                                        } else {
                                            checkpointedLength = text.length
                                            text.toString()
                                        }
                                    } ?: continue
                                try {
                                    chats.checkpoint(newAssistantId, content, "STREAMING")
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    // Best-effort checkpoint; terminal save reports storage failure.
                                }
                            }
                        }
                    withContext(Dispatchers.Default) {
                        val provider =
                            app.provider(profile.type)
                                ?: throw SafeProviderException(ProviderError.PROVIDER_UNSUPPORTED)
                        val base =
                            Endpoints.normalize(
                                profile.baseUrl,
                                com.nirowear.BuildConfig.DEBUG,
                                profile.allowLanHttp && profile.type == ProviderType.OPENAI_COMPATIBLE,
                            )
                        val continuation =
                            if (profile.type == ProviderType.OPENAI) {
                                val saved =
                                    chats
                                        .openAiPhases(
                                            conversationId,
                                            profile.id,
                                            profile.selectedModelId,
                                            base,
                                        ).associateBy { it.messageId }
                                OpenAiContinuation(
                                    profile.id,
                                    profile.selectedModelId,
                                    base,
                                    rows
                                        .mapIndexedNotNull { index, row ->
                                            saved[row.id]?.let { entry ->
                                                runCatching {
                                                    val parsed =
                                                        Json.parseToJsonElement(entry.phases).jsonArray.map { element ->
                                                            val part = element.jsonObject
                                                            OpenAiPhase(
                                                                part.getValue("length").jsonPrimitive.int,
                                                                part["phase"]?.jsonPrimitive?.contentOrNull,
                                                            )
                                                        }
                                                    index to parsed
                                                }.getOrNull()
                                            }
                                        }.toMap(),
                                )
                            } else {
                                null
                            }
                        val context = rows.map { ChatMessage(ChatRole.valueOf(it.role), it.rawContent) }
                        provider
                            .streamChat(
                                ChatRequest(
                                    messages = context,
                                    openAiContinuation = continuation,
                                    reasoningEffort = profile.reasoningEffort,
                                ),
                                profile,
                                secret,
                            ).collect { event ->
                                when (event) {
                                    is StreamEvent.TextDelta -> {
                                        if (mutableState.value.working) {
                                            mutableState.update { it.copy(working = false) }
                                        }
                                        val immediate =
                                            synchronized(text) {
                                                text.append(event.text)
                                                val now = System.nanoTime()
                                                val intervalNs =
                                                    adaptiveUiEmitIntervalMs(text.length) * 1_000_000L
                                                val thresholdPassed =
                                                    lastUiPublishNs == 0L ||
                                                        now - lastUiPublishNs >= intervalNs
                                                if (text.isNotEmpty() && thresholdPassed) {
                                                    lastUiPublishNs = now
                                                    publishedUiLength = text.length
                                                    text.toString()
                                                } else {
                                                    null
                                                }
                                            }
                                        if (immediate != null) {
                                            liveAnswer.update { advanceLiveContent(it, immediate) }
                                        }
                                    }

                                    is StreamEvent.Failure -> {
                                        if (mutableState.value.working) {
                                            mutableState.update { it.copy(working = false) }
                                        }
                                        val hasAnyText = synchronized(text) { text.isNotEmpty() }
                                        failure = event.error.code(hasText = hasAnyText)
                                        terminal = "ERROR"
                                    }

                                    is StreamEvent.OpenAiPhases -> {
                                        check(profile.type == ProviderType.OPENAI)
                                        localPhases =
                                            StoredOpenAiPhases(
                                                newAssistantId,
                                                profile.id,
                                                profile.selectedModelId,
                                                base,
                                                JsonArray(
                                                    event.phases.map { part ->
                                                        buildJsonObject {
                                                            put("length", part.length)
                                                            part.phase?.let { put("phase", it) }
                                                        }
                                                    },
                                                ).toString(),
                                            )
                                    }

                                    StreamEvent.Completed -> {
                                        if (mutableState.value.working) {
                                            mutableState.update { it.copy(working = false) }
                                        }
                                        if (failure == null) terminal = "SUCCESS"
                                    }

                                    StreamEvent.Working -> {
                                        if (!mutableState.value.working) {
                                            mutableState.update { it.copy(working = true) }
                                        }
                                    }

                                    StreamEvent.Truncated -> {
                                        if (mutableState.value.working) {
                                            mutableState.update { it.copy(working = false) }
                                        }
                                        if (failure == null) {
                                            terminal = "SUCCESS"
                                            failure = FailureToken.TRUNCATED
                                        }
                                    }
                                }
                            }
                    }
                    if (terminal != "SUCCESS" && failure == null) {
                        val hasAnyText = synchronized(text) { text.isNotEmpty() }
                        failure = ProviderError.PROTOCOL.code(hasText = hasAnyText)
                    }
                } catch (cancelled: CancellationException) {
                    if (terminal != "SUCCESS") terminal = "STOPPED"
                    throw cancelled
                } catch (refused: TurnRefused) {
                    failure = refused.message
                } catch (_: CredentialUnavailable) {
                    failure = ProviderError.CREDENTIAL_REENTRY.code(hasText = false)
                } catch (error: SafeProviderException) {
                    val hasAnyText = synchronized(text) { text.isNotEmpty() }
                    failure = error.error.code(hasText = hasAnyText)
                } catch (_: Exception) {
                    failure = FailureToken.SEND_FAILED
                } finally {
                    val streamJob = currentCoroutineContext()[Job]!!
                    withContext(NonCancellable) {
                        uiFlusher?.cancelAndJoin()
                        checkpoints?.cancelAndJoin()
                        if (cancelledGeneration === streamJob) {
                            cancelledGeneration = null
                        } else {
                            val finalText = synchronized(text) { text.toString() }

                            fun settleCancellation() {
                                if (streamJob.isCancelled && terminal != "SUCCESS") {
                                    terminal = "STOPPED"
                                    failure = null
                                    localPhases = null
                                }
                            }
                            try {
                                assistantId?.let {
                                    ChatStorageProbe.finishing()
                                    settleCancellation()
                                    chats.finish(it, finalText, terminal, failure, localPhases)
                                }
                            } catch (_: Exception) {
                                settleCancellation()
                                val savedId = assistantId
                                val savedStatus = terminal
                                val savedFailure = failure
                                val savedPhases = localPhases
                                pendingSave = {
                                    savedId?.let {
                                        ChatStorageProbe.finishing()
                                        chats.finish(it, finalText, savedStatus, savedFailure, savedPhases)
                                        liveAnswer.update { current ->
                                            if (current?.id == it) {
                                                current.copy(
                                                    rawContent = finalText,
                                                    status = savedStatus,
                                                    error = savedFailure,
                                                )
                                            } else {
                                                current
                                            }
                                        }
                                    }
                                }
                                failure = FailureToken.ANSWER_NOT_SAVED
                                mutableState.update { it.copy(rawMarkdown = finalText, unsaved = true) }
                            }
                            val recordingId = mutableState.value.conversationId ?: newConversationId
                            if (assistantId == null && !nothingSent && recordingId != null &&
                                ((editId == null && !retry) || wrote)
                            ) {
                                runCatching {
                                    suspend fun recordFailureWrite() {
                                        chats.ensureConversation(
                                            Conversation(
                                                recordingId,
                                                formatConversationTitle(prompt),
                                                System.currentTimeMillis(),
                                            ),
                                        )
                                        chats.recordFailure(
                                            recordingId,
                                            if (editId == null && !retry) prompt?.trim() else null,
                                            usedProfile,
                                            failure,
                                            status = if (failure == null) "STOPPED" else "ERROR",
                                            consumeComposerDraft = onDraftSaved != null,
                                        )
                                        if (onDraftSaved != null) composerCommitted()
                                    }
                                    if (onDraftSaved != null) {
                                        draftMutex.withLock { recordFailureWrite() }
                                    } else {
                                        recordFailureWrite()
                                    }
                                }.onSuccess {
                                    if (mutableState.value.conversationId == null) {
                                        mutableState.update { it.copy(conversationId = recordingId) }
                                        observe(recordingId)
                                    }
                                }
                            }
                            // Publish the finalized row synchronously BEFORE clearing streamingBaseRows so
                            // `messages` already reflects the terminal status/error on the same commit.
                            val frozen = streamingBaseRows.value
                            val finalized =
                                liveAnswer.value?.copy(rawContent = finalText, status = terminal, error = failure)
                            liveAnswer.value = finalized
                            if (frozen != null &&
                                finalized != null &&
                                frozen.firstOrNull()?.conversationId == finalized.conversationId
                            ) {
                                messages.value = mergeLiveMessage(frozen, finalized, finalized.conversationId)
                            }
                            streamingBaseRows.value = null
                            if (generation === streamJob) generation = null
                            mutableState.update {
                                it.copy(
                                    generating = false,
                                    working = false,
                                    interrupted = terminal == "STOPPED",
                                    error = failure,
                                )
                            }
                        }
                    }
                }
            }
        // The turn was accepted: the job owns the text from here.
        return true
    }

    /** True when the edit was accepted and the turn started. */
    fun edit(
        id: Long,
        text: String,
    ): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || mutableState.value.conversationId == null) return false
        return generate(null, id, trimmed)
    }

    fun retry() {
        if (mutableState.value.conversationId == null) return
        generate(null, retry = true)
    }

    fun retrySaving() {
        val save = pendingSave ?: return
        if (generation?.isActive == true || mutableState.value.generating) return
        mutableState.update { it.copy(generating = true) }
        generation =
            activeScope.launch {
                val retryJob = currentCoroutineContext()[Job]
                try {
                    save()
                    pendingSave = null
                    // Observe releases liveAnswer once Room emits the committed row without flashing STREAMING.
                    mutableState.update { it.copy(rawMarkdown = null, unsaved = false, error = null) }
                } catch (cancelled: CancellationException) {
                    // Stop during a save retry must not be reported as a storage failure: the write is
                    // a @Transaction that still commits, and swallowing cancellation left pendingSave
                    // set with a "Still cannot save" message over text that was in fact saved.
                    throw cancelled
                } catch (_: Exception) {
                    mutableState.update { it.copy(error = FailureToken.SAVE_STILL_FAILING) }
                } finally {
                    if (cancelledGeneration === retryJob) {
                        cancelledGeneration = null
                    } else {
                        if (generation === retryJob) generation = null
                        mutableState.update { it.copy(generating = false) }
                    }
                }
            }
    }

    fun start(
        prompt: String,
        source: String,
    ) {
        if (prompt.isBlank() || mutableState.value.unsaved || mutableState.value.generating ||
            generation?.isActive == true
        ) {
            return
        }
        streamingBaseRows.value = null
        liveAnswer.value = null
        history?.cancel()
        messages.value = emptyList()
        mutableState.value = ChatState(rawMarkdown = "", generating = true)
        generation =
            activeScope.launch {
                val fakeJob = currentCoroutineContext()[Job]
                try {
                    fakeStream(source).collect { chunk ->
                        mutableState.update { it.copy(rawMarkdown = it.rawMarkdown.orEmpty() + chunk) }
                    }
                } finally {
                    if (cancelledGeneration === fakeJob) {
                        cancelledGeneration = null
                    } else {
                        if (generation === fakeJob) generation = null
                        mutableState.update { it.copy(generating = false) }
                    }
                }
            }
    }

    fun stop() {
        generation?.cancel()
        mutableState.update { it.copy(interrupted = true, working = false) }
    }
}

internal fun filterContextMessages(
    rows: List<StoredMessage>,
    excludeId: Long,
): List<StoredMessage> =
    rows.filter { row ->
        row.id != excludeId &&
            if (row.role == ChatRole.ASSISTANT.name) row.rawContent.isNotBlank() else row.rawContent.isNotEmpty()
    }

internal fun countMessagesAfter(
    rows: List<StoredMessage>,
    conversationId: String?,
    messageId: Long?,
): Int {
    if (conversationId == null || messageId == null) return 0
    return rows.count { it.conversationId == conversationId && it.id > messageId }
}

internal enum class DeleteDecision {
    BLOCKED,
    DELETE_KEEP_ACTIVE,
    DELETE_AND_CLEAR_ACTIVE,
}

internal fun decideConversationDelete(
    initFailed: Boolean,
    generating: Boolean,
    unsaved: Boolean,
    readyCompleted: Boolean,
    activeConversationId: String?,
    targetId: String,
): DeleteDecision =
    if (initFailed || generating || unsaved || !readyCompleted) {
        DeleteDecision.BLOCKED
    } else if (activeConversationId == targetId) {
        DeleteDecision.DELETE_AND_CLEAR_ACTIVE
    } else {
        DeleteDecision.DELETE_KEEP_ACTIVE
    }
