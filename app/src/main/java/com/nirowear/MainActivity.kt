package com.nirowear

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.text.format.DateFormat
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nirowear.chat.BindRotaryScrollAccumulator
import com.nirowear.chat.ChatViewModel
import com.nirowear.chat.MAX_SCROLL_ANCHORS
import com.nirowear.chat.MathPaletteScreen
import com.nirowear.chat.MathUndoStack
import com.nirowear.chat.NiroBoardController
import com.nirowear.chat.NiroBoardEvent
import com.nirowear.chat.NiroBoardPage
import com.nirowear.chat.ReaderAction
import com.nirowear.chat.ReaderAnchor
import com.nirowear.chat.UndoEditKind
import com.nirowear.chat.buildAnswerUnitKeys
import com.nirowear.chat.buildReaderOutline
import com.nirowear.chat.coalesceDelayMs
import com.nirowear.chat.errorText
import com.nirowear.chat.evictStaleConversations
import com.nirowear.chat.isContinuedCodeChunk
import com.nirowear.chat.jumpToReaderBlock
import com.nirowear.chat.mergeParsed
import com.nirowear.chat.needsParse
import com.nirowear.chat.putBoundedAnchor
import com.nirowear.chat.rememberCodeScrollStates
import com.nirowear.chat.voiceLanguageTag
import com.nirowear.data.Conversation
import com.nirowear.data.ProviderSettingsState
import com.nirowear.data.ReaderTextSize
import com.nirowear.data.SearchHit
import com.nirowear.data.VoiceLanguagePref
import com.nirowear.data.findSearchMatchRanges
import com.nirowear.data.likeTerms
import com.nirowear.data.searchMessagesChecked
import com.nirowear.data.unescapeLikeTerms
import com.nirowear.renderer.ContentBlock
import com.nirowear.renderer.DocumentBlock
import com.nirowear.renderer.InlineContent
import com.nirowear.renderer.RenderUnitView
import com.nirowear.renderer.ResponseParser
import com.nirowear.renderer.renderUnitsFor
import com.nirowear.renderer.unitRangeByBlock
import com.nirowear.settings.ProviderScreen
import com.nirowear.ui.NiroWearColorScheme
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.chordWidthDp
import com.nirowear.ui.rememberWatchMetrics
import com.nirowear.ui.roundEdgeTaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

// ponytail: single-activity app; the reader publishes its crown handler here. Move to a
// CompositionLocal if a second activity or split-screen reader ever exists.
private var rotary: ((Float) -> Boolean)? = null

private enum class ActiveScreen {
    PROVIDERS,
    HISTORY,
    COMPOSER,
    READER,
}

private val TopScrimBrush =
    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))

private val BottomScrimBrush =
    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f), Color.Black))

@Composable
internal fun BindSimpleRotaryScroll(listState: androidx.compose.foundation.lazy.LazyListState) {
    BindRotaryScrollAccumulator(
        listState = listState,
        onRegister = { handler ->
            rotary = handler
            { if (rotary === handler) rotary = null }
        },
    )
}

private class CachedMessageUnits(
    val blockStart: Int,
    val blocks: List<Pair<Long, ContentBlock>>,
    val units: List<com.nirowear.renderer.RenderUnit>,
)

private class ComposerExitSnapshot(
    var editedId: Long? = null,
    var field: TextFieldValue = TextFieldValue(),
    var canSend: Boolean = false,
)

private class ComposerSessionTracker(
    var wasEditing: Boolean = false,
    var sessionSeq: Int = 0,
) {
    fun nextKey(editing: Boolean): Int {
        if (editing && !wasEditing) sessionSeq++
        wasEditing = editing
        return sessionSeq
    }
}

private val NewlineGlyphTransformation =
    VisualTransformation { raw ->
        TransformedText(AnnotatedString(raw.text.replace('\n', '↵')), OffsetMapping.Identity)
    }

private fun systemKeyboardUndoKind(
    before: String,
    after: String,
): UndoEditKind {
    if (after.length != before.length + 1) return UndoEditKind.EXTERNAL
    var prefix = 0
    while (prefix < before.length && before[prefix] == after[prefix]) prefix++
    val inserted = after[prefix]
    val restMatches = after.regionMatches(prefix + 1, before, prefix, before.length - prefix)
    if (!restMatches) return UndoEditKind.EXTERNAL
    return if (inserted.isWhitespace()) UndoEditKind.WHITESPACE else UndoEditKind.TYPING
}

/** A filled field value with the caret after the text — what a programmatic fill must look like. */
private fun fieldOf(text: String) = TextFieldValue(text, TextRange(text.length))

internal fun insertTextAtSelection(
    current: TextFieldValue,
    inserted: String,
): TextFieldValue {
    val clean = inserted.trim()
    if (clean.isEmpty()) return current
    val text = current.text
    val start = current.selection.min.coerceIn(0, text.length)
    val end = current.selection.max.coerceIn(start, text.length)
    val before = text.substring(0, start)
    val after = text.substring(end)
    val needLeadingSpace = before.isNotEmpty() && !before.last().isWhitespace()
    val needTrailingSpace = after.isNotEmpty() && !after.first().isWhitespace()
    val insertChunk =
        buildString {
            if (needLeadingSpace) append(' ')
            append(clean)
            if (needTrailingSpace) append(' ')
        }
    val nextText = before + insertChunk + after
    val caret = before.length + (if (needLeadingSpace) 1 else 0) + clean.length
    return TextFieldValue(nextText, TextRange(caret))
}

class MainActivity : ComponentActivity() {
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL &&
            event.source and InputDevice.SOURCE_ROTARY_ENCODER == InputDevice.SOURCE_ROTARY_ENCODER
        ) {
            val delta = event.getAxisValue(MotionEvent.AXIS_SCROLL)
            val scaled = -delta * ViewConfiguration.get(this).scaledVerticalScrollFactor
            if (scaled != 0f && rotary?.invoke(scaled) == true) return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ponytail: 4.5 KB debug fixture still read on the main thread; move to Dispatchers.IO
        // with a loading state if it ever grows or blocks first-frame measurement.
        val fixture =
            if (BuildConfig.DEBUG) {
                assets.open("RENDER_TORTURE_FIXTURE.md").bufferedReader().use {
                    it.readText()
                }
            } else {
                ""
            }
        setContent {
            MaterialTheme(colorScheme = NiroWearColorScheme) {
                ChatReader(fixture, if (BuildConfig.DEBUG) intent.getStringExtra("render_section") else null)
            }
        }
    }
}

/**
 * B3-03 coalescing window for streaming re-parses.
 *
 * One frame at 60 Hz. Long enough that a burst of token deltas collapses into a single parse,
 * short enough that partial content still becomes visible within a frame of arriving. See the
 * comment on the parse effect in [ChatReader] for why this is a delay rather than a memo change.
 */
private const val STREAM_PARSE_COALESCE_MS = 16L

@Composable
private fun ChatReader(
    fixture: String,
    initialSection: String?,
) {
    val chat: ChatViewModel = viewModel()
    val chatState by chat.state.collectAsStateWithLifecycle()
    val providerState by chat.settings.collectAsStateWithLifecycle(initialValue = ProviderSettingsState())
    val storedMessages by chat.messages.collectAsStateWithLifecycle()
    val deletingIds by chat.deletingIds.collectAsStateWithLifecycle()
    var providerScreen by rememberSaveable { mutableStateOf(false) }
    var providerOpenModelPicker by rememberSaveable { mutableStateOf(false) }
    var historyScreen by rememberSaveable { mutableStateOf(false) }
    // NOT saveable, deliberately. After process death the ViewModel re-opens the NEWEST conversation,
    // so a restored `editedId` points into a conversation that is no longer open: the edit targeted the
    // wrong conversation, threw, and the composer had already cleared itself.
    var editedId by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf(false) }
    // The composer holds the whole TextFieldValue, not just its text (#62). With only a String the
    // field's selection and composing region had nowhere to live, so every onValueChange handed the
    // field back a value with no composition. Measured on the reference watch: the editor reported
    // text='hi' composition=(0,2), the app stored 'hi', and the value it returned to the field
    // carried composition=null. Text + selection + composition must round-trip unchanged.
    // The EDIT BODY lives in its own slot, not in `draft`.
    //
    // Sharing one slot meant an edit had to overwrite the user's typed prompt and then "restore" it on
    // Back — a backup that had to be cleared in three places and could still outlive its edit, and that
    // resurrected the message body as a draft after process death (which then sent a duplicate of the
    // question instead of editing it). Separate slots make the two independent: abandoning an edit
    // cannot touch the draft, and a restored draft is always a draft. `editText` is not saveable, like
    // `editedId`, so the two always agree.
    var editField by remember { mutableStateOf(TextFieldValue()) }
    // The body an edit turn was started with, kept until the write is confirmed. `edit()` returns true
    // when the JOB LAUNCHES, not when the turn succeeds, so an edit refused before it wrote (no
    // profile, a credential that will not decrypt, a target that left the chat) closed the editor and
    // left the typed text nowhere — the row still holds its old content. See the effect below.
    var lastEditAttempt by remember { mutableStateOf<Triple<Long, String, Long>?>(null) }
    var notice by rememberSaveable { mutableStateOf("") }
    var composerNotice by rememberSaveable { mutableStateOf("") }
    var renderLab by rememberSaveable { mutableStateOf(initialSection != null) }
    var sectionMenu by rememberSaveable { mutableStateOf(false) }
    var jumpMenu by rememberSaveable { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(initialSection ?: "Full fixture") }
    var following by rememberSaveable { mutableStateOf(true) }
    var followNewConversation by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val canScrollForward by remember(listState) { derivedStateOf { listState.canScrollForward } }
    val idleLatest =
        !chatState.generating && !following && !renderLab && !sectionMenu && !jumpMenu && canScrollForward &&
            (chatState.rawMarkdown != null || storedMessages.isNotEmpty())
    val editTruncateCount =
        remember(editedId, storedMessages, chatState.conversationId) {
            chat.editTruncateCount(editedId)
        }
    LaunchedEffect(editing, editedId, editTruncateCount) {
        if (editing) chat.setEditingMessage(editedId) else chat.setEditingMessage(null)
    }
    // LocalResources/LocalConfiguration, not LocalContext: a Configuration change does not invalidate
    // a LocalContext read, so a language switch would keep rendering the old language.
    val errorResources = LocalResources.current
    // Confirm or recover the edit: once the turn stops, compare the row on disk with what was typed.
    // Equal means the edit landed. Different with an error on screen means it never wrote, so give the
    // user their text back instead of only telling them it failed.
    LaunchedEffect(
        chatState.turnSeq,
        chatState.error,
        chatState.generating,
        chatState.interrupted,
        storedMessages,
        lastEditAttempt,
    ) {
        val (targetId, attemptedText, turnSeq) = lastEditAttempt ?: return@LaunchedEffect
        val live = chat.state.value
        if (live.turnSeq < turnSeq || live.generating) return@LaunchedEffect
        val stored = storedMessages.firstOrNull { it.id == targetId }?.rawContent
        if (stored == attemptedText) {
            lastEditAttempt = null
        } else if (live.turnSeq == turnSeq && live.error != null && stored != null) {
            editField = fieldOf(attemptedText)
            editedId = targetId
            editing = true
            composerNotice =
                if (live.error == FailureToken.DELETE_FAILED) {
                    errorResources.getString(R.string.chat_error_delete_failed)
                } else {
                    errorText(errorResources, live.error)
                        ?: errorResources.getString(R.string.failure_send_failed)
                }
            lastEditAttempt = null
        } else if (live.interrupted || live.error != null || live.turnSeq > turnSeq) {
            lastEditAttempt = null
        }
    }
    val menuState = rememberLazyListState()
    val jumpListState = rememberLazyListState()
    val labState = rememberLazyListState()
    // Hoisted out of HistoryScreen: the composable leaves the tree when the screen closes, so
    // `rememberLazyListState()` inside it was discarded and reopening History always jumped back to
    // the top (measured: the item that had been at the top was no longer in the tree). A watch has
    // room for ~2 history rows, so losing the offset means re-scrolling a long list every time.
    val historyState = rememberLazyListState()
    // Hoisted out of AnimatedContent so re-entering History never flashes emptyList() and clamps historyState back to 0.
    val historyConversations by chat.conversations.collectAsStateWithLifecycle(initialValue = emptyList())
    // ponytail: saved-instance anchors, not durable force-stop bookmarks; add local persistence only if cold-launch restore is required.
    val anchors =
        rememberSaveable(
            saver =
                Saver<MutableMap<String, ReaderAnchor>, ArrayList<Any>>(
                    save = { map ->
                        ArrayList<Any>().apply {
                            map.forEach { (id, a) ->
                                addAll(
                                    listOf(
                                        id,
                                        a.messageId,
                                        a.block,
                                        a.offset,
                                        a.contentHash,
                                        a.following,
                                        a.unitInBlock,
                                    ),
                                )
                            }
                        }
                    },
                    restore = { values ->
                        values
                            .chunked(7)
                            .takeLast(MAX_SCROLL_ANCHORS)
                            .associate { v ->
                                v[0] as String to
                                    ReaderAnchor(
                                        v[1] as Long,
                                        v[2] as Int,
                                        v[3] as Int,
                                        v[4] as Int,
                                        v[5] as Boolean,
                                        v[6] as Int,
                                    )
                            }.toMutableMap()
                    },
                ),
        ) { mutableMapOf<String, ReaderAnchor>() }
    var historyBlocks by remember { mutableStateOf<List<Pair<Long, ContentBlock>>>(emptyList()) }
    var parsedRows by remember {
        mutableStateOf<Map<com.nirowear.data.StoredMessage, List<Pair<Long, ContentBlock>>>>(emptyMap())
    }
    var parsedConversation by remember { mutableStateOf<String?>(null) }
    // Task 5: recency for the parse-memo bound. The memo keeps raw content plus the block tree
    // per message, so only the last few conversations are retained.
    var recentConversations by remember { mutableStateOf(emptyList<String>()) }
    var restoredConversation by remember { mutableStateOf<String?>(null) }
    // Survives effect restarts, which is what turns the coalescing delay into a throttle rather
    // than a debounce. See the parse effect below.
    var lastParseAt by remember { mutableLongStateOf(0L) }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val parseDispatcher =
        remember {
            kotlinx.coroutines.Dispatchers.Default
                .limitedParallelism(1)
        }
    val streamPrefixCache = remember { HashMap<Long, ResponseParser.IncrementalParseState>() }
    val unitCache = remember { HashMap<Long, CachedMessageUnits>() }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var footerHeight by remember { mutableIntStateOf(0) }
    // Precomputed on parseDispatcher alongside historyBlocks so streaming checkpoints do not
    // rebuild RenderUnit/range structures on the Main thread.
    var renderUnits by remember { mutableStateOf<List<com.nirowear.renderer.RenderUnit>>(emptyList()) }
    var unitRanges by remember { mutableStateOf<List<IntRange>>(emptyList()) }
    val readerTextMeasurer = rememberTextMeasurer()
    // One lookup per message, not one per rendered block. The item body used to call
    // storedMessages.find { it.id == messageId } for EVERY block, which is O(blocks x messages) on
    // every recomposition — with a 200-message conversation and several blocks per message that is
    // thousands of comparisons per frame while streaming.
    val messageById = remember(storedMessages) { storedMessages.associateBy { it.id } }
    val latestMessageById by rememberUpdatedState(messageById)
    val currentSource by rememberUpdatedState(chatState.conversationId to storedMessages)
    // Resolved here: the presentation effect below is not a composable scope.
    val stoppedBeforeStart =
        androidx.compose.ui.res
            .stringResource(R.string.reader_stopped_before_start)
    val stoppedPartial =
        androidx.compose.ui.res
            .stringResource(R.string.reader_stopped_partial)
    // The live status row hardcoded these two strings (English only) while the identical persisted
    // status line already came from resources, so an Indonesian reader saw English mid-stream.
    val streamingLabel =
        androidx.compose.ui.res
            .stringResource(R.string.reader_streaming)
    // The parse effect below runs off-composition, so its row labels are resolved here.
    val youLabel = stringResource(R.string.chat_you)
    val youHoldToEditLabel = stringResource(R.string.chat_you_hold_to_edit)
    val answerLabel = stringResource(R.string.chat_answer)
    // Same reason: the voice callback and the clipboard button are plain lambdas.
    val voicePrompt = stringResource(R.string.chat_voice_prompt)
    val voiceUnavailable = stringResource(R.string.chat_voice_unavailable)
    val voiceBlocked = stringResource(R.string.chat_voice_blocked)
    // Both languages the app ships, resolved from the live configuration so a locale switch is
    // picked up without a restart. See voiceLanguageTag.
    val config = LocalConfiguration.current
    val activeLocale =
        remember(config) {
            if (config.locales.isEmpty) java.util.Locale.getDefault() else config.locales[0]
        }
    val voiceLanguage = voiceLanguageTag(activeLocale, providerState.voiceLanguagePref)
    val copiedNotice = stringResource(R.string.chat_unsaved_copied)
    val thinkingLabel = stringResource(R.string.chat_thinking)
    val stoppingLabel = stringResource(R.string.chat_stopping)
    // Stored failures are ProviderError tokens, so the row text is resolved here — off-composition the
    // effect cannot read resources. The language tag is also a key: a row rendered before a locale
    // change would otherwise keep the old language until the chat was reopened.
    // Resolved here: the LazyColumn content lambda is not @Composable, so `errorText` cannot be called
    // where the rows are declared.
    val transientErrorText =
        if (chatState.error == FailureToken.DELETE_FAILED) {
            stringResource(R.string.chat_error_delete_failed)
        } else {
            errorText(chatState.error)
        }
    val providerErrorText = errorText(providerState.error)
    val localeTag = activeLocale.toLanguageTag()
    val metrics = rememberWatchMetrics()
    val compactChrome = metrics.compactChrome
    val haptics = LocalHapticFeedback.current
    val screenContext = LocalContext.current
    // Keep the watch display awake while streaming or composing so short 15 s watch timeouts never dim mid-turn.
    val keepScreenOn = chatState.generating || editing
    DisposableEffect(keepScreenOn) {
        val window = (screenContext as? Activity)?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    var lastLocaleTag by remember { mutableStateOf<String?>(null) }
    // Presentation includes status/error/provenance, not just Markdown. All fields invalidate it.
    LaunchedEffect(storedMessages, chatState.conversationId, localeTag) {
        val id = chatState.conversationId
        val localeChanged = lastLocaleTag != localeTag
        if (localeChanged) {
            lastLocaleTag = localeTag
            // Every memoised block carries resolved text, so they are all stale now.
            parsedRows = emptyMap()
        }
        val messages = storedMessages
        val retainedForPrevious =
            if (id == null || id in recentConversations) recentConversations else recentConversations + id
        val previous = evictStaleConversations(parsedRows, retainedForPrevious)

        // B3-03: coalesce re-parses, but guarantee progress.
        //
        // This effect restarts on every emission, and `ResponseParser.parse` is non-cooperative
        // once started, so without a suspension point before the work every superseded coroutine
        // still parsed the whole accumulated prefix and only then discarded its result -- 176
        // deltas meant 176 full re-parses (see StreamingReparseWorkloadTest).
        //
        // A plain debounce is WRONG here: if deltas keep arriving faster than the window, every
        // run is cancelled before it parses and the answer stays blank until the stream pauses
        // (measured: 0 parses over 400 ms at a 4 ms cadence, see StreamingParseStarvationTest).
        // So the wait is skipped when a parse is already overdue. `lastParseAt` is remembered
        // across restarts, which turns the debounce into a throttle: at most one parse per
        // STREAM_PARSE_COALESCE_MS, and always at least one, no matter how fast the stream is.
        //
        // The renderer only needs the LATEST accumulated text, so the skipped intermediate
        // snapshots are pure waste. The final state is always parsed.
        if (needsParse(messages, id, previous)) {
            val wait = coalesceDelayMs(System.currentTimeMillis(), lastParseAt, STREAM_PARSE_COALESCE_MS)
            if (wait > 0) kotlinx.coroutines.delay(wait)
        }

        val parsedLayout =
            kotlinx.coroutines.withContext(parseDispatcher) {
                if (localeChanged) {
                    streamPrefixCache.clear()
                    unitCache.clear()
                }
                if (streamPrefixCache.isNotEmpty() || unitCache.isNotEmpty()) {
                    val activeIds = HashSet<Long>(messages.size)
                    for (message in messages) {
                        if (message.conversationId == id) activeIds.add(message.id)
                    }
                    streamPrefixCache.keys.retainAll(activeIds)
                    unitCache.keys.retainAll(activeIds)
                }
                val builtRows = LinkedHashMap<com.nirowear.data.StoredMessage, List<Pair<Long, ContentBlock>>>()
                val flatBlocks = ArrayList<Pair<Long, ContentBlock>>()
                val flatUnits = ArrayList<com.nirowear.renderer.RenderUnit>()
                for (message in messages) {
                    if (message.conversationId != id) continue
                    val msgBlocks =
                        previous[message] ?: run {
                            val label =
                                if (message.role == "USER") {
                                    youHoldToEditLabel
                                } else {
                                    listOfNotNull(message.providerLabel, message.modelId)
                                        .joinToString(" · ")
                                        .ifBlank { answerLabel }
                                }
                            val parsedBlocks =
                                if (message.status == "STREAMING") {
                                    val (nextPrefix, blocks) =
                                        ResponseParser.parseIncremental(
                                            streamPrefixCache[message.id],
                                            message.rawContent,
                                        )
                                    if (nextPrefix != null) {
                                        streamPrefixCache[message.id] = nextPrefix
                                    } else {
                                        streamPrefixCache.remove(message.id)
                                    }
                                    blocks
                                } else {
                                    streamPrefixCache.remove(message.id)
                                    ResponseParser.parse(
                                        message.rawContent,
                                        allowIncompleteDisplayMath = message.role != "USER",
                                    )
                                }
                            val hasFooter = message.status == "STOPPED" || message.error != null
                            ArrayList<Pair<Long, ContentBlock>>(parsedBlocks.size + if (hasFooter) 2 else 1).apply {
                                add(message.id to ContentBlock.Heading(4, listOf(InlineContent(label))))
                                for (block in parsedBlocks) add(message.id to block)
                                if (hasFooter) {
                                    add(
                                        message.id to
                                            ContentBlock.Paragraph(
                                                listOf(
                                                    InlineContent(
                                                        errorText(errorResources, message.error)
                                                            ?: if (message.rawContent.isBlank()) {
                                                                stoppedBeforeStart
                                                            } else {
                                                                stoppedPartial
                                                            },
                                                    ),
                                                ),
                                            ),
                                    )
                                }
                            }
                        }
                    builtRows[message] = msgBlocks
                    val blockStart = flatBlocks.size
                    flatBlocks.addAll(msgBlocks)
                    val cached = unitCache[message.id]
                    val msgUnits =
                        if (cached != null && cached.blockStart == blockStart && cached.blocks === msgBlocks) {
                            cached.units
                        } else {
                            val msgKeys = List(msgBlocks.size) { localIdx -> "${message.id}:$localIdx" }
                            renderUnitsFor(msgBlocks, msgKeys, startBlockIndex = blockStart).also { built ->
                                unitCache[message.id] = CachedMessageUnits(blockStart, msgBlocks, built)
                            }
                        }
                    flatUnits.addAll(msgUnits)
                }
                val flatRanges = unitRangeByBlock(flatUnits, flatBlocks.size)
                Triple(builtRows, flatBlocks, flatUnits to flatRanges)
            }
        currentCoroutineContext().ensureActive()
        if (currentSource != (id to messages)) return@LaunchedEffect
        lastParseAt = System.currentTimeMillis()
        val rows = parsedLayout.first
        // Merge before evicting so switching between recent chats stays cached without unbounded memory growth.
        val merged = mergeParsed(parsedRows, rows, recentConversations, id)
        recentConversations = merged.second
        parsedRows = merged.first
        while (anchors.size > MAX_SCROLL_ANCHORS) {
            val eldest = anchors.keys.firstOrNull() ?: break
            anchors.remove(eldest)
        }
        historyBlocks = parsedLayout.second
        renderUnits = parsedLayout.third.first
        unitRanges = parsedLayout.third.second
        parsedConversation = id
    }

    fun saveReaderPosition() {
        val id = chatState.conversationId ?: return
        if (parsedConversation != id || historyBlocks.isEmpty() || renderLab) return
        val unitIndex =
            (listState.firstVisibleItemIndex - if (notice.isNotEmpty()) 1 else 0).coerceAtLeast(0)
        val unit = renderUnits.getOrNull(unitIndex)
        val index =
            unit?.blockIndex?.coerceIn(historyBlocks.indices)
                ?: renderUnits.lastOrNull()?.blockIndex?.coerceIn(historyBlocks.indices)
                ?: historyBlocks.indices.last
        val messageId = historyBlocks[index].first
        val message = latestMessageById[messageId] ?: return
        var blockOffset = 0
        for (i in 0 until index) {
            if (historyBlocks[i].first == messageId) blockOffset++
        }
        val unitInBlock =
            if (unit != null) {
                (unitIndex - (unitRanges.getOrNull(index)?.first ?: unitIndex)).coerceAtLeast(0)
            } else {
                0
            }
        putBoundedAnchor(
            anchors,
            id,
            ReaderAnchor(
                messageId,
                blockOffset,
                if (unit != null) listState.firstVisibleItemScrollOffset else 0,
                message.rawContent.hashCode(),
                following,
                unitInBlock,
            ),
        )
    }
    LaunchedEffect(sectionMenu) { if (sectionMenu) menuState.scrollToItem(0) }
    LaunchedEffect(jumpMenu) { if (jumpMenu) jumpListState.scrollToItem(0) }
    LaunchedEffect(chatState.conversationId) {
        if (chatState.conversationId == null) {
            listState.scrollToItem(0)
            restoredConversation = null
            jumpMenu = false
        }
    }
    LaunchedEffect(
        chatState.conversationId,
        parsedConversation,
        historyBlocks,
        historyScreen,
        providerScreen,
        sectionMenu,
        jumpMenu,
        renderLab,
    ) {
        val id = chatState.conversationId
        if (!historyScreen && !providerScreen && !sectionMenu && !jumpMenu && !renderLab &&
            parsedConversation == id &&
            restoredConversation != id &&
            historyBlocks.isNotEmpty()
        ) {
            val a = anchors[id]
            following = a?.following ?: (chatState.generating || followNewConversation)
            val position =
                if (a != null) {
                    val anchorHash =
                        messageById[a.messageId]?.let { mapOf(a.messageId to it.rawContent.hashCode()) }.orEmpty()
                    a.resolve(historyBlocks, anchorHash)
                } else {
                    0 to 0
                }
            // resolve() answers in BLOCK indices; scrollToItem counts UNITS.
            val targetUnit =
                unitRanges.getOrNull(position.first)?.takeIf { !it.isEmpty() }?.let { range ->
                    val sameContent =
                        a != null && messageById[a.messageId]?.rawContent?.hashCode() == a.contentHash
                    if (sameContent) (range.first + a.unitInBlock).coerceIn(range.first, range.last) else range.first
                } ?: position.first
            listState.scrollToItem(targetUnit + if (notice.isNotEmpty()) 1 else 0, position.second)
            restoredConversation = id
            followNewConversation = false
        }
    }
    val activity = LocalActivity.current
    val savePosition by rememberUpdatedState({
        if (editing && editedId == null) {
            if (activity?.isFinishing != true) chat.persistDraftIfLive()
        } else if (!sectionMenu && !jumpMenu && !historyScreen && !providerScreen && !editing) {
            saveReaderPosition()
        }
    })
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) savePosition() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(listState, sectionMenu, jumpMenu, historyScreen, providerScreen, renderLab) {
        var dragging = false
        var userScrolled = false

        fun settleIfDone() {
            if (!listState.isScrollInProgress && !dragging && userScrolled) {
                userScrolled = false
                following = !listState.canScrollForward
                saveReaderPosition()
            }
        }
        launch {
            listState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> {
                        dragging = true
                        if (!sectionMenu && !jumpMenu && !historyScreen && !providerScreen && !renderLab) {
                            userScrolled = true
                            if (listState.canScrollBackward) {
                                following = false
                                followNewConversation = false
                            }
                        }
                    }

                    is DragInteraction.Stop, is DragInteraction.Cancel -> {
                        dragging = false
                        settleIfDone()
                    }
                }
            }
        }
        snapshotFlow { listState.isScrollInProgress }.collect {
            settleIfDone()
        }
    }
    val draftScope = rememberCoroutineScope()
    val draftNotice = stringResource(R.string.chat_draft_not_saved)
    val voiceFailedNotice = stringResource(R.string.chat_voice_failed)
    val backUnsavedNotice = stringResource(R.string.chat_back_unsaved_guard)

    var activeComposerVoiceInserter by remember { mutableStateOf<((String) -> Unit)?>(null) }

    fun openComposer(spoken: String?) {
        // Keep recognition in memory even if restoring the saved slot fails or is in flight.
        if (spoken != null) {
            chat.pendingDictation = listOfNotNull(chat.pendingDictation, spoken).joinToString(" ")
        }
        if (chat.composerBusy || chat.state.value.generating) return
        chat.composerBusy = true
        // Enter the finally block even if this composition's scope has just been cancelled.
        draftScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                currentCoroutineContext().ensureActive()
                chat.loadComposerDraft()
                chat.pendingDictation?.let { dictated ->
                    chat.composerField = insertTextAtSelection(chat.composerField, dictated)
                    chat.pendingDictation = null
                }
                if (notice == draftNotice) notice = ""
                composerNotice = ""
                editField = TextFieldValue()
                editedId = null
                chat.composerLive = true
                editing = true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Do not open a blank editor over an unread draft.
                notice = draftNotice
            } finally {
                chat.composerBusy = false
            }
        }
    }
    val voice =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken =
                    result.data
                        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                        ?.takeIf { it.isNotBlank() }
                if (spoken != null) {
                    val inserter = activeComposerVoiceInserter
                    if (editing && inserter != null) {
                        inserter(spoken)
                    } else {
                        // Voice enters through the same guarded path as the keyboard, so a spoken
                        // prompt adds to the draft (in-memory or recovered) and cannot land in the
                        // middle of a save.
                        openComposer(spoken)
                    }
                } else if (editing) {
                    composerNotice = voiceFailedNotice
                } else {
                    notice = voiceFailedNotice
                }
            } else if (result.resultCode != Activity.RESULT_CANCELED) {
                if (editing) {
                    composerNotice = voiceFailedNotice
                } else {
                    notice = voiceFailedNotice
                }
            }
        }

    fun launchVoiceInput() {
        if ((!editing || editedId == null) && chat.composerBusy) return
        try {
            voice.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    putExtra(RecognizerIntent.EXTRA_PROMPT, voicePrompt)
                    if (voiceLanguage != null) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLanguage)
                    }
                },
            )
        } catch (_: ActivityNotFoundException) {
            if (editing) composerNotice = voiceUnavailable else notice = voiceUnavailable
        } catch (_: SecurityException) {
            if (editing) composerNotice = voiceBlocked else notice = voiceBlocked
        }
    }
    BackHandler(editing) {
        if (editedId != null) {
            // Backing out abandons the edit body and NOTHING else: the user's unsent draft lives in
            // its own slot, and an abandoned edit body must never be persisted as that draft.
            composerNotice = ""
            editing = false
            editField = TextFieldValue()
            editedId = null
        } else if (!chat.composerBusy) {
            val closing = chat.composerField.text
            chat.composerBusy = true
            draftScope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    currentCoroutineContext().ensureActive()
                    chat.saveComposerDraft(closing)
                    composerNotice = ""
                    if (notice == draftNotice) notice = ""
                    editing = false
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    composerNotice = draftNotice
                } finally {
                    chat.composerBusy = false
                }
            }
        }
    }
    BackHandler(providerScreen) {
        providerScreen = false
        providerOpenModelPicker = false
    }
    BackHandler(historyScreen) {
        chat.clearTransientError(FailureToken.DELETE_FAILED)
        historyScreen = false
    }
    BackHandler(jumpMenu && !historyScreen && !providerScreen && !editing) { jumpMenu = false }
    BackHandler(sectionMenu && !jumpMenu && !historyScreen && !providerScreen && !editing) { sectionMenu = false }
    // `!sectionMenu` matters: BackHandlers are LIFO and this one is registered after the menu's, so
    // without the guard one Back press closed the menu AND discarded the RenderLab fixture.
    BackHandler(renderLab && !editing && !providerScreen && !historyScreen && !sectionMenu && !jumpMenu) {
        // No `sectionMenu = false` here: the guard already requires the menu to be closed, so that
        // assignment could never change anything.
        renderLab = false
    }
    BackHandler(
        (chatState.unsaved || (chatState.generating && !chatState.unsaved && !renderLab)) &&
            !editing && !providerScreen && !historyScreen && !sectionMenu && !jumpMenu,
    ) {
        if (chatState.unsaved) {
            notice = backUnsavedNotice
        } else if (chatState.generating && !renderLab) {
            chat.stop()
        }
    }
    @OptIn(ExperimentalComposeUiApi::class)
    val rootModifier =
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .semantics {
                isTraversalGroup = true
                testTagsAsResourceId = true
            }
    Box(rootModifier) {
        val activeScreen =
            when {
                providerScreen -> ActiveScreen.PROVIDERS
                historyScreen -> ActiveScreen.HISTORY
                editing -> ActiveScreen.COMPOSER
                else -> ActiveScreen.READER
            }
        AnimatedContent(
            targetState = activeScreen,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.96f)) togetherWith
                    (fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.98f))
            },
            label = "screen",
        ) { screen ->
            when (screen) {
                ActiveScreen.PROVIDERS -> {
                    ProviderScreen(
                        initialModelPicker = providerOpenModelPicker,
                        initialState = providerState,
                        onBack = {
                            providerScreen = false
                            providerOpenModelPicker = false
                        },
                    )
                    return@AnimatedContent
                }

                ActiveScreen.HISTORY -> {
                    HistoryScreen(
                        conversations = historyConversations,
                        deletingIds = deletingIds,
                        generating = chatState.generating,
                        unsaved = chatState.unsaved,
                        currentId = chatState.conversationId,
                        error = chatState.error,
                        listState = historyState,
                        onBack = {
                            chat.clearTransientError(FailureToken.DELETE_FAILED)
                            historyScreen = false
                        },
                        onDismissError = {
                            chat.clearTransientError(FailureToken.DELETE_FAILED)
                        },
                        onRename = { id, newTitle ->
                            chat.renameConversation(id, newTitle)
                        },
                        onTogglePin = { id, pinned ->
                            chat.togglePinConversation(id, pinned)
                        },
                        onSelect = { id, messageId ->
                            chat.clearTransientError(FailureToken.DELETE_FAILED)
                            // A notice belongs to the screen that raised it (clipboard, voice). Leaving it
                            // set pinned that line above every later conversation for the whole process.
                            notice = ""
                            if (id == null) {
                                chat.newChat()
                                following = true
                                followNewConversation = false
                            } else {
                                // A search hit names a MESSAGE. Seed the reading anchor at it, otherwise the
                                // reader fell back to block 0 and dumped the user at the top of a long
                                // conversation after the row promised that message. contentHash = -1 never
                                // matches, so the restore lands on the message's first block rather than a
                                // saved scroll offset.
                                if (messageId != null) {
                                    putBoundedAnchor(anchors, id, ReaderAnchor(messageId, 0, 0, -1, false))
                                }
                                if (id != chatState.conversationId) chat.open(id)
                                // Re-arm the restore effect even for the conversation already open, where the
                                // id is unchanged and nothing else would make it run.
                                restoredConversation = null
                                following = false
                                followNewConversation = false
                            }
                            historyScreen = false
                            renderLab = false
                            jumpMenu = false
                        },
                        onDelete = { id ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            anchors.remove(id)
                            if (id == chatState.conversationId) {
                                following = true
                                followNewConversation = false
                            }
                            chat.deleteConversation(id)
                        },
                    )
                    return@AnimatedContent
                }

                ActiveScreen.COMPOSER -> {
                    val exitSnapshot = remember { ComposerExitSnapshot() }
                    val sessionTracker = remember { ComposerSessionTracker() }
                    val sessionKey = sessionTracker.nextKey(editing)
                    val displayEditedId = if (editing) editedId else exitSnapshot.editedId
                    val composing = displayEditedId != null
                    val editorField =
                        if (editing) {
                            if (composing) editField else chat.composerField
                        } else {
                            exitSnapshot.field
                        }
                    val editorText = editorField.text
                    val liveCanSend =
                        editorText.isNotBlank() &&
                            !chat.composerBusy &&
                            !chatState.generating &&
                            !chatState.unsaved
                    val canSendDisplay = if (editing) liveCanSend else exitSnapshot.canSend
                    if (editing) {
                        exitSnapshot.editedId = editedId
                        exitSnapshot.field = editorField
                        exitSnapshot.canSend = liveCanSend
                    }

                    fun showReader() {
                        editing = false
                        renderLab = false
                        sectionMenu = false
                        following = true
                        followNewConversation = chatState.conversationId == null
                        notice = ""
                        composerNotice = ""
                        editedId = null
                    }

                    // IME Send and the app's button take the same guarded path.
                    fun submitEditor() {
                        if (!editing || editorText.isBlank() || chat.composerBusy || chatState.generating ||
                            chatState.unsaved
                        ) {
                            return
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val editTarget = editedId
                        if (editTarget != null) {
                            val trimmedEdit = editorText.trim()
                            if (chat.edit(editTarget, trimmedEdit)) {
                                anchors.remove(chatState.conversationId)
                                lastEditAttempt = Triple(editTarget, trimmedEdit, chat.state.value.turnSeq)
                                editField = TextFieldValue()
                                showReader()
                            }
                        } else {
                            chat.composerBusy = true
                            if (!chat.sendComposer(editorText) { saved ->
                                    chat.composerBusy = false
                                    if (saved) showReader() else composerNotice = draftNotice
                                }
                            ) {
                                chat.composerBusy = false
                            }
                        }
                    }
                    val focusRequester = remember { FocusRequester() }
                    val keyboardController =
                        androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                    var showMathPalette by remember(sessionKey, displayEditedId) {
                        mutableStateOf(providerState.mathKeyboardEnabled)
                    }
                    var userChoseSystemKeyboard by remember(sessionKey, displayEditedId) { mutableStateOf(false) }
                    var returningFromMathPalette by remember(sessionKey, displayEditedId) { mutableStateOf(false) }
                    val mathUndo = remember(sessionKey, displayEditedId) { MathUndoStack() }
                    DisposableEffect(editing, composing, mathUndo) {
                        if (editing) {
                            activeComposerVoiceInserter = { spoken ->
                                if (editing && !(!composing && chat.composerBusy)) {
                                    val current = if (composing) editField else chat.composerField
                                    val next = insertTextAtSelection(current, spoken)
                                    if (next != current) {
                                        mathUndo.pushEdit(
                                            current.copy(composition = null),
                                            UndoEditKind.EXTERNAL,
                                            SystemClock.uptimeMillis(),
                                        )
                                        if (composing) {
                                            editField = next
                                        } else {
                                            chat.composerField = next
                                        }
                                        composerNotice = ""
                                    }
                                }
                            }
                        }
                        onDispose { activeComposerVoiceInserter = null }
                    }
                    LaunchedEffect(sessionKey, displayEditedId, composing) {
                        if (editing && providerState.mathKeyboardEnabled) {
                            chat.niroBoardPageState =
                                chat.niroBoardPageState.copy(
                                    page = NiroBoardPage.Alphabet,
                                    manualOverrideInsideMath = null,
                                    punctuationLayer = false,
                                    deferPageSwitch = false,
                                )
                        }
                    }
                    LaunchedEffect(providerState.mathKeyboardEnabled, providerState.error) {
                        if (providerState.error == null) {
                            if (!providerState.mathKeyboardEnabled) {
                                showMathPalette = false
                                userChoseSystemKeyboard = false
                            } else if (!userChoseSystemKeyboard) {
                                showMathPalette = true
                            }
                        }
                    }
                    LaunchedEffect(sessionKey, showMathPalette) {
                        if (!editing) return@LaunchedEffect
                        if (showMathPalette) {
                            keyboardController?.hide()
                        } else {
                            // Focus once after BasicTextField is composed; only force-show the full-screen
                            // Wear IME when returning from NiroBoard, not on initial entry.
                            focusRequester.requestFocus()
                            if (returningFromMathPalette) {
                                returningFromMathPalette = false
                                keyboardController?.show()
                            }
                        }
                    }
                    BackHandler(editing && showMathPalette && chat.niroBoardPageState.page is NiroBoardPage.Math) {
                        val curText = if (composing) editField.text else chat.composerField.text
                        val curCaret =
                            (if (composing) editField.selection.min else chat.composerField.selection.min)
                                .coerceIn(0, curText.length)
                        chat.niroBoardPageState =
                            NiroBoardController.reducePage(
                                chat.niroBoardPageState,
                                NiroBoardEvent.ManualToAlphabet(curText, curCaret),
                            )
                    }
                    if (showMathPalette) {
                        MathPaletteScreen(
                            value = editorField,
                            canSend = canSendDisplay,
                            isEditing = composing,
                            isBusy = !composing && chat.composerBusy,
                            notice = composerNotice,
                            undoStack = mathUndo,
                            pageState = chat.niroBoardPageState,
                            mruIds = providerState.mathMruIds,
                            onRecordMru = { keyId ->
                                if (!editing) return@MathPaletteScreen
                                draftScope.launch {
                                    runCatching {
                                        val app =
                                            (activity?.applicationContext as? NiroApplication)
                                                ?: (screenContext.applicationContext as? NiroApplication)
                                        app?.settings?.recordMathMru(keyId)
                                    }
                                }
                            },
                            onPageStateChange = {
                                if (editing) chat.niroBoardPageState = it
                            },
                            onTransformField = { recordUndo, transform ->
                                if (!editing || (!composing && chat.composerBusy)) {
                                    null
                                } else {
                                    val current = if (composing) editField else chat.composerField
                                    val next = transform(current)
                                    if (next != current) {
                                        if (recordUndo) {
                                            mathUndo.pushEdit(
                                                current,
                                                UndoEditKind.EXTERNAL,
                                                SystemClock.uptimeMillis(),
                                            )
                                        }
                                        if (composing) {
                                            editField = next
                                        } else {
                                            chat.composerField = next
                                        }
                                    }
                                    current to next
                                }
                            },
                            onSwitchToSystemKeyboard = {
                                if (!editing) return@MathPaletteScreen
                                userChoseSystemKeyboard = true
                                returningFromMathPalette = true
                                showMathPalette = false
                            },
                            onDismissNotice = {
                                if (editing) composerNotice = ""
                            },
                            onSend = {
                                if (!editing) return@MathPaletteScreen
                                submitEditor()
                            },
                            onVoiceInput = {
                                if (editing) launchVoiceInput()
                            },
                            editTruncateCount = if (composing) editTruncateCount else 0,
                        )
                        return@AnimatedContent
                    }
                    Column(
                        // imePadding, not just adjustResize: this app targets SDK 37, so on Android 15+
                        // it is edge-to-edge by default and the IME arrives as an INSET the window no
                        // longer shrinks for. Without consuming it, the keyboard covered the field and the
                        // Send button on the 466 px dial.
                        Modifier.fillMaxSize().imePadding().padding(
                            horizontal = metrics.composerHorizontalDp,
                            vertical = metrics.composerVerticalDp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.chat_prompt),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        if (composing && editTruncateCount > 0) {
                            Text(
                                pluralStringResource(
                                    R.plurals.chat_edit_truncation_warning,
                                    editTruncateCount,
                                    editTruncateCount,
                                ),
                                color = Color(0xFFFFB74D),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier =
                                    Modifier
                                        .testTag("edit_truncation_warning")
                                        .align(Alignment.CenterHorizontally),
                            )
                        }
                        // A save failure leaves this editor open on purpose, so its error has to be visible
                        // HERE — the reader's notice row is behind the editor and would never be seen.
                        if (composerNotice.isNotEmpty()) {
                            Text(
                                composerNotice,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier =
                                    Modifier
                                        .testTag("composer_notice")
                                        .semantics { liveRegion = LiveRegionMode.Polite }
                                        .align(Alignment.CenterHorizontally),
                            )
                        }
                        // The `semantics` lambda is not a composable scope.
                        val promptEditorLabel = stringResource(R.string.chat_prompt_editor)
                        BasicTextField(
                            value = editorField,
                            onValueChange = {
                                // While a save is settling the snapshot must not move under it; the editor
                                // closes only after that write lands, so a keystroke here would be lost.
                                if (!editing || (!composing && chat.composerBusy)) return@BasicTextField
                                val previous = if (composing) editField else chat.composerField
                                if (it.text != previous.text) {
                                    composerNotice = ""
                                    mathUndo.pushEdit(
                                        previous.copy(composition = null),
                                        systemKeyboardUndoKind(previous.text, it.text),
                                        SystemClock.uptimeMillis(),
                                    )
                                }
                                if (composing) {
                                    editField = it
                                } else {
                                    chat.composerField = it
                                }
                            },
                            modifier =
                                Modifier
                                    .testTag("composer_field")
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Color(0xFF283440), RoundedCornerShape(10.dp))
                                    .background(Color(0xFF161B22))
                                    // The field carries its own label. It used to rely on the visible
                                    // "Prompt" heading above it, so TalkBack reached an unlabelled edit box
                                    // and announced only "edit box" — the heading is a separate node and does
                                    // not describe the field it sits above.
                                    .semantics { contentDescription = promptEditorLabel }
                                    .focusRequester(focusRequester)
                                    .padding(8.dp),
                            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                            cursorBrush =
                                androidx.compose.ui.graphics
                                    .SolidColor(Color.White),
                            visualTransformation = NewlineGlyphTransformation,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions =
                                KeyboardActions(
                                    onSend = {
                                        if (editing) submitEditor()
                                    },
                                ),
                            // singleLine is what makes the ImeAction above real. A multi-line
                            // BasicTextField is flagged TYPE_TEXT_FLAG_MULTI_LINE, so Gboard Wear shows a
                            // return key and the framework routes Enter to a newline instead of onSend —
                            // measured on the reference watch: with the flag off, a composing draft
                            // "hello" plus KEYCODE_ENTER became "hello\n" and nothing was sent. The
                            // keyboard is a full-screen overlay here, so the draft is read in the IME's own
                            // composing strip anyway and losing soft wrap inside the hidden field costs
                            // nothing, while the Send key it buys is the only reachable one.
                            singleLine = true,
                        )
                        val sendLabel =
                            stringResource(if (!composing) R.string.chat_send else R.string.chat_edit_resend)
                        val chordMaxDp =
                            remember(metrics) {
                                if (metrics.isRound) {
                                    val d = minOf(metrics.widthDp, metrics.heightDp).toFloat()
                                    (chordWidthDp(d, metrics.composerVerticalDp.value + 10f) - 4f)
                                        .coerceAtLeast(118f)
                                        .toInt()
                                        .dp
                                } else {
                                    (metrics.widthDp - metrics.composerHorizontalDp.value * 2f)
                                        .coerceAtLeast(118f)
                                        .toInt()
                                        .dp
                                }
                            }
                        if (providerState.mathKeyboardEnabled) {
                            val mathDesc = stringResource(R.string.chat_math_palette_open)
                            val mathSendLabel =
                                stringResource(
                                    if (!composing) R.string.chat_send else R.string.chat_math_edit_resend_short,
                                )
                            Row(
                                modifier =
                                    Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .widthIn(max = chordMaxDp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("composer_sigma")
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF141A21))
                                            .border(1.5.dp, Color(0xFF2D7F6F), CircleShape)
                                            .clickable(role = Role.Button) {
                                                if (!editing) return@clickable
                                                val curText =
                                                    if (composing) editField.text else chat.composerField.text
                                                val curCaret =
                                                    (
                                                        if (composing) {
                                                            editField.selection.min
                                                        } else {
                                                            chat.composerField.selection.min
                                                        }
                                                    ).coerceIn(0, curText.length)
                                                chat.niroBoardPageState =
                                                    NiroBoardController.reducePage(
                                                        chat.niroBoardPageState,
                                                        NiroBoardEvent.ManualToMath(curText, curCaret),
                                                    )
                                                userChoseSystemKeyboard = false
                                                showMathPalette = true
                                            }.semantics { contentDescription = mathDesc },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Σ",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF7EE6CC),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                }
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("composer_send")
                                            .weight(1f, fill = false)
                                            .heightIn(min = 40.dp)
                                            .widthIn(min = 76.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (canSendDisplay) Color(0xFF7EE6CC) else Color(0xFF1E242B))
                                            .clickable(enabled = canSendDisplay, role = Role.Button) {
                                                if (!editing) return@clickable
                                                submitEditor()
                                            }.semantics { contentDescription = sendLabel },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = mathSendLabel,
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (canSendDisplay) Color(0xFF081412) else Color(0xFF7D8794),
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (!editing) return@Button
                                    submitEditor()
                                },
                                enabled = canSendDisplay,
                                modifier =
                                    Modifier
                                        .testTag("composer_send")
                                        .widthIn(max = chordMaxDp)
                                        .align(Alignment.CenterHorizontally),
                            ) {
                                Text(
                                    sendLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    return@AnimatedContent
                }

                ActiveScreen.READER -> {
                    Unit
                }
            }
            Box(Modifier.fillMaxSize()) {
                val liveBlocksShown = renderLab || !chatState.unsaved || historyBlocks.isEmpty()
                val source =
                    if (!renderLab) {
                        if (liveBlocksShown) chatState.rawMarkdown.orEmpty() else ""
                    } else {
                        when (section) {
                            "Unicode" -> {
                                "## Unicode and symbols" +
                                    fixture
                                        .substringAfter(
                                            "## Unicode and symbols",
                                        ).substringBefore("## Inline math")
                            }

                            "Math" -> {
                                "## Inline math" +
                                    fixture.substringAfter("## Inline math").substringBefore("## Code")
                            }

                            "Code" -> {
                                "## Code" + fixture.substringAfter("## Code").substringBefore("## Table")
                            }

                            "Table" -> {
                                "## Table" +
                                    fixture.substringAfter("## Table").substringBefore("## Very long URL")
                            }

                            "Partial syntax" -> {
                                "**unfinished bold\n\n`unfinished code\n\n\\[\\frac{1"
                            }

                            else -> {
                                fixture
                            }
                        }
                    }
                var blocks by remember(
                    renderLab,
                    section,
                    chatState.conversationId,
                ) { mutableStateOf<List<ContentBlock>>(emptyList()) }
                LaunchedEffect(source, renderLab, section, chatState.conversationId) {
                    blocks =
                        if (source.isEmpty()) {
                            emptyList()
                        } else {
                            kotlinx.coroutines.withContext(parseDispatcher) { ResponseParser.parse(source) }
                        }
                }
                // Keyed by the list's own stable key string, not by the block value. `ContentBlock.Paragraph`
                // is a data class holding the whole inline run, so a value key hashed the entire streaming
                // paragraph on every layout write and inserted a fresh entry per parse; `retainAll` then
                // re-hashed every block of the conversation once per frame. A String key is an identity
                // compare, and it also removes the duplicate keys a value key produced for two identical
                // blocks inside one message.
                val blockHeights =
                    remember(chatState.conversationId, LocalDensity.current, providerState.textSize) {
                        if (BuildConfig.DEBUG) {
                            androidx.compose.runtime.mutableStateMapOf<String, Int>()
                        } else {
                            HashMap<String, Int>()
                        }
                    }
                LaunchedEffect(renderUnits) {
                    if (blockHeights.size > renderUnits.size + 16) {
                        blockHeights.keys.retainAll(renderUnits.mapTo(HashSet()) { it.key })
                    }
                }
                val spacingPx = with(LocalDensity.current) { 12.dp.roundToPx() }
                // Height of a trailing action row (`ReaderAction` is a 48 dp box); used to leave room for
                // the Retry row below the answer instead of scrolling the answer itself off screen.
                val trailingRowPx = with(LocalDensity.current) { 48.dp.roundToPx() }
                val answerId = storedMessages.lastOrNull()?.takeIf { it.role == "ASSISTANT" }?.id
                // Find the row BY ID rather than taking the last KEY. `parsedRows` is a LinkedHashMap keyed by
                // the row itself, and `previous + parsed` keeps an existing key's position, so after History
                // A→B→A nothing moved, the last key was B's message, `takeIf` failed and the row read as
                // absent: the STOPPED/error status paragraph was counted as answer content again.
                val answerRow =
                    remember(answerId, parsedRows) {
                        answerId?.let { id -> parsedRows.keys.firstOrNull { it.id == id } }
                    }
                val transientStopped =
                    chatState.interrupted && !chatState.generating && storedMessages.isEmpty()
                // ONE source of truth for which trailing rows exist. The follow effect counts them and the
                // LazyColumn emits them, and the two had drifted: the count ignored the unsaved-answer row
                // and the provider-error row, and it counted live blocks even while they were suppressed —
                // so auto-follow stopped short of the real last item.
                val transientErrorShown =
                    !renderLab && chatState.error != null &&
                        chatState.error != FailureToken.DELETE_FAILED &&
                        storedMessages.lastOrNull()?.error != chatState.error
                val unsavedRowShown = !renderLab && chatState.unsaved
                val providerErrorShown = providerState.error != null
                // "Ask anything" needs the conversation's parse to have run first: `storedMessages` is
                // cleared on every observe(id), so opening a 40-message conversation flashed the empty
                // prompt and then repopulated it. No conversation, or a parse that found nothing, is the
                // only honest moment to invite the user to start.
                val emptyPromptShown =
                    !renderLab && storedMessages.isEmpty() && chatState.rawMarkdown == null &&
                        (
                            chatState.conversationId == null ||
                                (
                                    chatState.loadedConversationId == chatState.conversationId &&
                                        parsedConversation == chatState.conversationId
                                )
                        )
                val retryRowShown =
                    !renderLab && !chatState.generating && !chatState.unsaved &&
                        storedMessages.lastOrNull()?.role == "ASSISTANT"
                val streamingRowShown = !renderLab && (chatState.generating || transientStopped)
                val noticeRowShown = notice.isNotEmpty()
                // Memoised like its two neighbours: it used to allocate an index list, a filter result and
                // two more copies on every recomposition, i.e. once per checkpoint emission.
                val answerIndices =
                    remember(historyBlocks, answerId, answerRow?.status, answerRow?.error) {
                        if (answerId == null) {
                            emptyList()
                        } else {
                            historyBlocks.indices.filter { historyBlocks[it].first == answerId }.drop(1).let {
                                if (answerRow?.status == "STOPPED" ||
                                    answerRow?.error != null
                                ) {
                                    it.dropLast(1)
                                } else {
                                    it
                                }
                            }
                        }
                    }
                val answerUnitKeys =
                    remember(answerIndices, unitRanges, renderUnits) {
                        buildAnswerUnitKeys(answerIndices, unitRanges, renderUnits)
                    }
                val codeScrollStates = rememberCodeScrollStates(chatState.conversationId, renderUnits)
                var measuredAnswer by remember(
                    answerId,
                    chatState.generating,
                ) { mutableStateOf(false) }
                LaunchedEffect(
                    blocks,
                    historyBlocks,
                    // blockHeights is deliberately NOT a key. It is written once per rendered block from
                    // onSizeChanged, and `blockHeights.toMap()` produced a new map on every write, so
                    // every measurement restarted this effect and re-ran the whole scroll decision. The
                    // map is read inside the effect instead, where it is a snapshot read, so new heights
                    // are seen without relaunching.
                    following,
                    renderLab,
                    sectionMenu,
                    jumpMenu,
                    chatState.generating,
                    restoredConversation,
                    footerHeight,
                    answerId,
                    chatState.error,
                    chatState.interrupted,
                    // Trailing rows are appended AFTER the answer's last unit. They were not keys, so a
                    // newly visible Retry/streaming row never re-ran the follow decision and could sit
                    // entirely below the fold.
                    retryRowShown,
                    streamingRowShown,
                ) {
                    if (!renderLab && !sectionMenu && !jumpMenu && following &&
                        (chatState.conversationId == null || restoredConversation == chatState.conversationId) &&
                        (chatState.rawMarkdown != null || storedMessages.isNotEmpty())
                    ) {
                        val count =
                            renderUnits.size +
                                (if (liveBlocksShown) blocks.size else 0) +
                                (if (noticeRowShown) 1 else 0) +
                                (if (transientErrorShown) 1 else 0) +
                                (if (unsavedRowShown) 1 else 0) +
                                (if (providerErrorShown) 1 else 0) +
                                (if (emptyPromptShown) 1 else 0) +
                                (if (retryRowShown) 1 else 0) +
                                (if (streamingRowShown) 1 else 0)

                        // Everything above is a BLOCK index; the list is indexed by UNIT. A long code
                        // fence or a big table is many units, so a block's first item is its anchor and
                        // its last item is what "scroll to the bottom of this block" means.
                        fun firstUnit(blockIndex: Int): Int? =
                            unitRanges.getOrNull(blockIndex)?.takeIf { !it.isEmpty() }?.first

                        fun lastUnit(blockIndex: Int): Int? =
                            unitRanges.getOrNull(blockIndex)?.takeIf { !it.isEmpty() }?.last

                        val noticeItems = if (notice.isNotEmpty()) 1 else 0
                        val firstAnswer = answerIndices.firstOrNull()?.let(::firstUnit)?.plus(noticeItems)

                        // Every unit of the answer, not one per block: a flattened table or fence spans
                        // several items and a per-block height would undercount it and scroll short.
                        fun answerHeightMetrics(): Triple<Int, Boolean, Boolean> {
                            var knownSum = 0
                            var missingAny = false
                            for (key in answerUnitKeys) {
                                val h = blockHeights[key]
                                if (h == null) {
                                    missingAny = true
                                } else {
                                    knownSum += h
                                }
                            }
                            val spacingSum = spacingPx * (answerUnitKeys.size - 1).coerceAtLeast(0)
                            return Triple(knownSum + spacingSum, missingAny, answerUnitKeys.isNotEmpty() && !missingAny)
                        }
                        val (initialTotal, missingInitial, _) = answerHeightMetrics()
                        val viewport =
                            listState.layoutInfo.let {
                                (it.viewportEndOffset - it.viewportStartOffset - it.afterContentPadding)
                                    .coerceAtLeast(
                                        1,
                                    )
                            }
                        val alreadyTooTall = initialTotal > viewport - spacingPx * 2
                        if (!chatState.generating &&
                            !measuredAnswer &&
                            firstAnswer != null &&
                            answerRow?.status != "STOPPED" &&
                            missingInitial &&
                            !alreadyTooTall
                        ) {
                            measuredAnswer = true
                            listState.scrollToItem(firstAnswer)
                            androidx.compose.runtime.withFrameNanos { }
                        } else if (!chatState.generating) {
                            measuredAnswer = true
                        }
                        val (refreshedTotal, _, allMeasured) = answerHeightMetrics()
                        val answerFits = allMeasured && refreshedTotal <= viewport - spacingPx * 2
                        if (!chatState.generating && answerRow?.status == "STOPPED") {
                            // Keep the single persisted status before Retry visible; never follow a detached reader.
                            listState.scrollToItem(
                                lastUnit(historyBlocks.lastIndex)?.plus(noticeItems) ?: (count - 1).coerceAtLeast(0),
                            )
                        } else if (answerFits && firstAnswer != null) {
                            listState.scrollToItem(firstAnswer)
                        } else {
                            if (chatState.generating && !listState.canScrollForward) {
                                androidx.compose.runtime.withFrameNanos { }
                            }
                            if (listState.canScrollForward) {
                                val lastContent = answerIndices.lastOrNull()
                                val lastContentUnit = lastContent?.let(::lastUnit)
                                val height = lastContentUnit?.let { blockHeights[renderUnits.getOrNull(it)?.key] }
                                if (!chatState.generating && lastContentUnit != null && height != null) {
                                    // The Retry action is a trailing list item, and aligning the answer's last
                                    // unit to the viewport bottom left it below the fold: measured "No safe
                                    // touch target: Retry response" with the reader node ending at y=302 and
                                    // the row at 268..364. Scrolling to the tail instead pushed the partial
                                    // answer off screen ("Partial content retained 1.3"), so leave exactly the
                                    // trailing row's height below the answer: both stay visible.
                                    val trailing = if (retryRowShown) trailingRowPx + spacingPx else 0
                                    listState.scrollToItem(
                                        lastContentUnit + noticeItems,
                                        (height - viewport + spacingPx + trailing).coerceAtLeast(0),
                                    )
                                } else {
                                    listState.scrollToItem((count - 1).coerceAtLeast(0))
                                }
                            }
                        }
                    }
                }
                LaunchedEffect(notice, sectionMenu, jumpMenu) {
                    if (notice.isNotEmpty() && !sectionMenu && !jumpMenu && !renderLab && !editing) {
                        following = false
                        listState.scrollToItem(0)
                    }
                }
                val rotaryList =
                    when {
                        jumpMenu -> jumpListState
                        sectionMenu -> menuState
                        renderLab -> labState
                        else -> listState
                    }
                // Single-coroutine debounced crown scroll accumulator; cancelled on dispose/editor takeover.
                BindRotaryScrollAccumulator(
                    listState = rotaryList,
                    enabled = !editing,
                    onTick = { delta ->
                        // Only detach when the crown can actually move the list backwards: an upward
                        // tick on a conversation that fits on screen scrolled nothing, yet it used to
                        // hide following and raise the jump-to-latest arrow over an unmoved reader.
                        if (delta < 0f && !renderLab && !sectionMenu && !jumpMenu && rotaryList.canScrollBackward) {
                            following = false
                            followNewConversation = false
                        }
                    },
                    onAfterScroll = { delta ->
                        if (!renderLab && !sectionMenu && !jumpMenu && delta > 0f && !rotaryList.canScrollForward) {
                            following = true
                        }
                    },
                    onSettled = {
                        if (!renderLab && !sectionMenu && !jumpMenu) {
                            saveReaderPosition()
                        }
                    },
                    onRegister = { handler ->
                        rotary = handler
                        { if (rotary === handler) rotary = null }
                    },
                )
                val activeListState =
                    when {
                        jumpMenu -> jumpListState
                        sectionMenu -> menuState
                        renderLab -> labState
                        else -> listState
                    }
                val baseDensity = LocalDensity.current
                val readerDensity =
                    remember(baseDensity, providerState.textSize) {
                        Density(baseDensity.density, baseDensity.fontScale * providerState.textSize.scale)
                    }
                val copyToClipboard: (String) -> Unit = { value ->
                    val clipboard =
                        screenContext.getSystemService(
                            android.content.Context.CLIPBOARD_SERVICE,
                        ) as android.content.ClipboardManager
                    val clip = android.content.ClipData.newPlainText("NiroWear", value)
                    markClipSensitive(clip)
                    clipboard.setPrimaryClip(clip)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    notice = copiedNotice
                }
                val jumpMenuLabel = stringResource(R.string.chat_jump_to)
                val navMenuLabel = stringResource(R.string.chat_nav_menu)
                val readerLabel = stringResource(R.string.chat_reader_description)
                val menuLabel = stringResource(R.string.chat_menu)
                val menuScope = rememberCoroutineScope()
                val topClearanceDp =
                    if (headerHeightPx > 0) {
                        maxOf(metrics.headerHeightDp, with(baseDensity) { headerHeightPx.toDp() })
                    } else {
                        metrics.headerHeightDp
                    }
                val headerStreamingDot = chatState.generating && !chatState.unsaved && !renderLab
                val headerDotAlpha =
                    if (headerStreamingDot) {
                        val transition = rememberInfiniteTransition(label = "headerStreaming")
                        val animated by
                            transition.animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1.0f,
                                animationSpec =
                                    infiniteRepeatable(
                                        animation = tween(700),
                                        repeatMode = RepeatMode.Reverse,
                                    ),
                                label = "headerDotAlpha",
                            )
                        animated
                    } else {
                        0f
                    }
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        // Bounds keep the 48 dp touch target while adapting width to the display chord
                        // so two-line headers stay inside the circular dial without bezel clipping.
                        .widthIn(min = 110.dp, max = metrics.headerMaxWidthDp)
                        .heightIn(min = metrics.headerHeightDp)
                        .onSizeChanged { headerHeightPx = it.height }
                        .semantics {
                            traversalIndex = 0f
                            contentDescription = menuLabel
                        }.clickable(role = Role.Button) {
                            if (jumpMenu) {
                                jumpMenu = false
                            } else {
                                if (!sectionMenu) saveReaderPosition()
                                sectionMenu = !sectionMenu
                            }
                        },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Row(
                        modifier =
                            Modifier
                                .heightIn(min = metrics.headerHeightDp)
                                .padding(
                                    start = 12.dp,
                                    top = metrics.headerInnerTopDp,
                                    end = 12.dp,
                                    bottom = 4.dp,
                                ).wrapContentHeight(Alignment.CenterVertically),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    ) {
                        if (headerStreamingDot) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .alpha(headerDotAlpha)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Text(
                            if (renderLab) {
                                "RenderLab · $section"
                            } else {
                                providerState.selected?.let { "${it.displayName} · ${it.selectedModelId}" }
                                    ?: stringResource(R.string.chat_header_add_provider)
                            },
                            modifier = Modifier.weight(1f, fill = false),
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            // Two lines at 2.0x instead of one clipped line. The parent's contentDescription
                            // still carries the full text for TalkBack, so nothing is lost if it wraps.
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val isMenuOrJump = sectionMenu || jumpMenu
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(top = topClearanceDp)
                            .semantics {
                                traversalIndex = 1f
                                contentDescription =
                                    when {
                                        jumpMenu -> jumpMenuLabel

                                        sectionMenu -> navMenuLabel

                                        renderLab -> "RenderLab reader"

                                        // Debug-only RenderLab surface.
                                        else -> readerLabel
                                    }
                                if (BuildConfig.DEBUG) {
                                    stateDescription =
                                        "viewport=${listState.layoutInfo.let {
                                            (it.viewportEndOffset - it.viewportStartOffset - it.afterContentPadding)
                                                .coerceAtLeast(1)
                                        }};answer=" +
                                        answerIndices.joinToString(",") { blockIndex ->
                                            val range = unitRanges.getOrNull(blockIndex) ?: IntRange.EMPTY
                                            if (range.isEmpty()) {
                                                "unknown"
                                            } else {
                                                range
                                                    .sumOf { unit ->
                                                        blockHeights[renderUnits.getOrNull(unit)?.key] ?: 0
                                                    }.toString()
                                            }
                                        } +
                                        ";index=${listState.firstVisibleItemIndex}" +
                                        ";offset=${listState.firstVisibleItemScrollOffset}" +
                                        ";forward=${listState.canScrollForward}" +
                                        // Forward extent in PIXELS above content bottom padding.
                                        ";remaining=" +
                                        listState.layoutInfo.let { info ->
                                            val last = info.visibleItemsInfo.lastOrNull()
                                            if (last == null) {
                                                0
                                            } else {
                                                (last.offset + last.size) -
                                                    (info.viewportEndOffset - info.afterContentPadding)
                                            }
                                        } +
                                        ";scrolling=${listState.isScrollInProgress}" +
                                        ";following=$following" +
                                        ";footer=$footerHeight" +
                                        ";visible=${listState.layoutInfo.visibleItemsInfo.joinToString {
                                            "${it.index}:${it.offset}:${it.size}"
                                        }}"
                                }
                            },
                    state = activeListState,
                    contentPadding =
                        PaddingValues(
                            start = if (isMenuOrJump) metrics.menuHorizontalDp else metrics.readerHorizontalDp,
                            end = if (isMenuOrJump) metrics.menuHorizontalDp else metrics.readerHorizontalDp,
                            top =
                                if (isMenuOrJump) {
                                    4.dp
                                } else if (metrics.isRound) {
                                    16.dp
                                } else {
                                    4.dp
                                },
                            bottom =
                                if (isMenuOrJump) {
                                    metrics.listVerticalDp + if (metrics.isRound) 44.dp else 0.dp
                                } else {
                                    with(baseDensity) { footerHeight.toDp() } + 8.dp
                                },
                        ),
                    verticalArrangement = if (isMenuOrJump) Arrangement.spacedBy(4.dp) else Arrangement.Top,
                ) {
                    if (jumpMenu) {
                        val outline =
                            buildReaderOutline(
                                historyBlocks = historyBlocks,
                                messageById = messageById,
                                youLabel = youLabel,
                                answerLabel = answerLabel,
                            )

                        fun performJump(blockIndex: Int) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            jumpMenu = false
                            sectionMenu = false
                            following = false
                            followNewConversation = false
                            menuScope.launch {
                                jumpToReaderBlock(
                                    listState = listState,
                                    blockIndex = blockIndex,
                                    unitRanges = unitRanges,
                                    leadingItems = if (noticeRowShown) 1 else 0,
                                    animate = true,
                                )
                                saveReaderPosition()
                            }
                        }
                        item {
                            Button(
                                onClick = { jumpMenu = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.chat_back),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { performJump(0) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.chat_jump_top),
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        items(outline.turns, key = { "jump-turn-${it.messageId}" }) { turn ->
                            OutlinedButton(
                                onClick = { performJump(turn.blockIndex) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(
                                        stringResource(R.string.chat_jump_turn, turn.turnNumber, turn.label),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (turn.preview.isNotEmpty()) {
                                        Text(
                                            turn.preview,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (outline.headings.isNotEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.chat_jump_outline),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            items(outline.headings, key = { "jump-h-${it.blockIndex}" }) { heading ->
                                OutlinedButton(
                                    onClick = { performJump(heading.blockIndex) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        heading.title,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(start = ((heading.level - 1) * 6).dp),
                                    )
                                }
                            }
                        }
                    } else if (sectionMenu) {
                        if (notice.isNotEmpty()) {
                            item {
                                Text(
                                    notice,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("menu_notice").fillMaxWidth(),
                                )
                            }
                        }
                        item {
                            Button(enabled = !chatState.generating, onClick = {
                                providerOpenModelPicker = false
                                providerScreen = true
                                sectionMenu = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    stringResource(R.string.chat_menu_providers),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (providerState.profiles.isNotEmpty()) {
                            item {
                                OutlinedButton(
                                    enabled = !chatState.generating,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        providerOpenModelPicker = true
                                        providerScreen = true
                                        sectionMenu = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        stringResource(R.string.chat_menu_switch_model),
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        item {
                            Button(onClick = {
                                historyScreen = true
                                sectionMenu = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    stringResource(R.string.chat_history),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        item {
                            Button(enabled = !chatState.generating && !chatState.unsaved, onClick = {
                                chat.newChat()
                                renderLab = false
                                sectionMenu = false
                                following = true
                                followNewConversation = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    stringResource(R.string.chat_new_chat),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (!renderLab && historyBlocks.isNotEmpty()) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        sectionMenu = false
                                        jumpMenu = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        stringResource(R.string.chat_jump_to),
                                        fontSize = 13.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        item {
                            val sizeName =
                                stringResource(
                                    when (providerState.textSize) {
                                        ReaderTextSize.COMPACT -> R.string.chat_text_size_compact
                                        ReaderTextSize.STANDARD -> R.string.chat_text_size_standard
                                        ReaderTextSize.LARGE -> R.string.chat_text_size_large
                                    },
                                )
                            OutlinedButton(
                                onClick = {
                                    val next = providerState.textSize.next()
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    menuScope.launch {
                                        runCatching {
                                            (screenContext.applicationContext as NiroApplication)
                                                .settings
                                                .setTextSize(next)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.chat_text_size, sizeName),
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        item {
                            val voiceLangName =
                                stringResource(
                                    when (providerState.voiceLanguagePref) {
                                        VoiceLanguagePref.AUTO -> R.string.chat_voice_lang_auto
                                        VoiceLanguagePref.ENGLISH -> R.string.chat_voice_lang_english
                                        VoiceLanguagePref.INDONESIAN -> R.string.chat_voice_lang_indonesian
                                        VoiceLanguagePref.SYSTEM -> R.string.chat_voice_lang_system
                                    },
                                )
                            OutlinedButton(
                                onClick = {
                                    val next = providerState.voiceLanguagePref.next()
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    chat.setVoiceLanguagePref(next)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.chat_menu_voice_language, voiceLangName),
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        item {
                            val mathStatus =
                                stringResource(
                                    if (providerState.mathKeyboardEnabled) {
                                        R.string.chat_math_on
                                    } else {
                                        R.string.chat_math_off
                                    },
                                )
                            val mathToggleFailed = stringResource(R.string.chat_math_toggle_failed)
                            OutlinedButton(
                                onClick = {
                                    val next = !providerState.mathKeyboardEnabled
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    menuScope.launch {
                                        runCatching {
                                            (screenContext.applicationContext as NiroApplication)
                                                .settings
                                                .setMathKeyboardEnabled(next)
                                        }.onSuccess {
                                            if (notice == mathToggleFailed) notice = ""
                                        }.onFailure { error ->
                                            if (error is CancellationException) throw error
                                            notice = mathToggleFailed
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.chat_menu_math_keyboard, mathStatus),
                                    fontSize = 13.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (BuildConfig.DEBUG) {
                            items(
                                listOf("Full fixture", "Unicode", "Math", "Code", "Table", "Partial syntax"),
                            ) { name ->
                                Button(onClick = {
                                    section = name
                                    renderLab = true
                                    sectionMenu = false
                                }, modifier = Modifier.fillMaxWidth()) { Text(name) }
                            }
                            item {
                                Button(onClick = {
                                    renderLab = false
                                    sectionMenu = false
                                    following = true
                                    chat.start("RenderLab streaming fixture", fixture)
                                }, enabled = !chatState.generating, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "Stream fixture",
                                    )
                                }
                            }
                        }
                    } else {
                        if (noticeRowShown) {
                            item {
                                Text(
                                    notice,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier =
                                        Modifier.semantics {
                                            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                        },
                                )
                            }
                        }
                        // The newest USER row is already rendered from Room. Painting the composer
                        // prompt again as a second copy ("You · hold to edit" heading plus this line)
                        // showed every question twice.
                        if (!renderLab && parsedConversation == chatState.conversationId) {
                            itemsIndexed(
                                renderUnits,
                                key = { _, unit -> unit.key },
                                contentType = { _, unit ->
                                    when (unit) {
                                        is com.nirowear.renderer.RenderUnit.Whole -> unit.block::class
                                        else -> unit::class
                                    }
                                },
                            ) { index, unit ->
                                val messageId = historyBlocks.getOrNull(unit.blockIndex)?.first
                                val message = messageId?.let { messageById[it] }
                                val turnHeading =
                                    ((unit as? com.nirowear.renderer.RenderUnit.Whole)?.block as? ContentBlock.Heading)
                                        ?.takeIf {
                                            it.level == 4 &&
                                                historyBlocks.getOrNull(unit.blockIndex - 1)?.first != messageId
                                        }
                                val turnFooterBlock =
                                    (
                                        (unit as? com.nirowear.renderer.RenderUnit.Whole)?.block
                                            as? ContentBlock.Paragraph
                                    )?.takeIf {
                                        message != null &&
                                            (message.status == "STOPPED" || message.error != null) &&
                                            unit.blockIndex > 0 &&
                                            historyBlocks.getOrNull(unit.blockIndex - 1)?.first == messageId &&
                                            historyBlocks.getOrNull(unit.blockIndex + 1)?.first != messageId
                                    }
                                val editable =
                                    message?.role == "USER" && !chatState.generating && !chatState.unsaved
                                val editLabel =
                                    if (editable) stringResource(R.string.chat_edit_message) else null
                                val openEditor: () -> Unit = {
                                    message?.let { target ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        saveReaderPosition()
                                        composerNotice = ""
                                        // Use a dedicated edit slot so abandoning an edit never alters the unsent draft.
                                        editField = fieldOf(target.rawContent)
                                        editedId = target.id
                                        editing = true
                                    }
                                }
                                val currentOpenEditor by rememberUpdatedState(openEditor)
                                val editModifier =
                                    if (editable) {
                                        Modifier
                                            .pointerInput(messageId) {
                                                detectTapGestures(onLongPress = { currentOpenEditor() })
                                            }
                                            // Do not set mergeDescendants = true; reader bounds track
                                            // individual child nodes.
                                            .semantics {
                                                onLongClick(label = editLabel, action = {
                                                    currentOpenEditor()
                                                    true
                                                })
                                            }
                                    } else {
                                        Modifier
                                    }
                                val topGap =
                                    if ((index == 0 && !noticeRowShown) || isContinuedCodeChunk(renderUnits, index)) {
                                        0.dp
                                    } else {
                                        12.dp
                                    }
                                Column(Modifier.fillMaxWidth()) {
                                    if (topGap > 0.dp) Spacer(Modifier.height(topGap))
                                    Box(
                                        Modifier
                                            .roundEdgeTaper(activeListState, unit.key, metrics.isRound)
                                            .onSizeChanged {
                                                if (blockHeights[unit.key] != it.height) {
                                                    blockHeights[unit.key] = it.height
                                                }
                                            }.then(editModifier),
                                    ) {
                                        CompositionLocalProvider(LocalDensity provides readerDensity) {
                                            if (turnHeading != null) {
                                                val headerText = turnHeading.content.joinToString("") { it.text }
                                                val isUserTurn = message?.role == "USER"
                                                Column(Modifier.fillMaxWidth()) {
                                                    if (unit.blockIndex > 0) {
                                                        Box(
                                                            Modifier
                                                                .fillMaxWidth()
                                                                .padding(bottom = 8.dp)
                                                                .height(1.dp)
                                                                .background(
                                                                    MaterialTheme.colorScheme.outlineVariant,
                                                                ),
                                                        )
                                                    }
                                                    Text(
                                                        headerText,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color =
                                                            if (isUserTurn) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                        modifier = Modifier.semantics { heading() },
                                                    )
                                                }
                                            } else if (turnFooterBlock != null) {
                                                val footerText = turnFooterBlock.content.joinToString("") { it.text }
                                                val isErrorFooter =
                                                    message?.error != null &&
                                                        message.error != FailureToken.TRUNCATED
                                                val accentColor =
                                                    if (isErrorFooter) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        Color(0xFFD0A95B)
                                                    }
                                                val surfaceBg =
                                                    if (isErrorFooter) {
                                                        Color(0xFF1F1012)
                                                    } else {
                                                        Color(0xFF131820)
                                                    }
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(surfaceBg)
                                                            .border(
                                                                1.dp,
                                                                accentColor.copy(alpha = 0.45f),
                                                                RoundedCornerShape(8.dp),
                                                            ).padding(horizontal = 10.dp, vertical = 6.dp),
                                                ) {
                                                    Text(
                                                        footerText,
                                                        fontSize = 16.sp,
                                                        lineHeight = 22.sp,
                                                        color =
                                                            if (isErrorFooter) {
                                                                MaterialTheme.colorScheme.error
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                    )
                                                }
                                            } else {
                                                RenderUnitView(
                                                    unit,
                                                    readerTextMeasurer,
                                                    codeScrollStates = codeScrollStates,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (liveBlocksShown) {
                            itemsIndexed(blocks, contentType = { _, it -> it::class }) { blockIndex, block ->
                                val topGap =
                                    if (blockIndex == 0 && !noticeRowShown && renderUnits.isEmpty()) 0.dp else 12.dp
                                Column(Modifier.fillMaxWidth()) {
                                    if (topGap > 0.dp) Spacer(Modifier.height(topGap))
                                    CompositionLocalProvider(LocalDensity provides readerDensity) {
                                        DocumentBlock(block, readerTextMeasurer)
                                    }
                                }
                            }
                        }
                        // One copy of the transient failure only. The same string also renders on
                        // the persisted assistant row (:255-266), so a bare `error?.let` prints it
                        // twice once the row exists. Cleared history (edit/retry/new chat) keeps the
                        // transient row as the only copy.
                        if (transientErrorShown) {
                            transientErrorText?.let { message ->
                                item {
                                    Text(
                                        message,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier =
                                            Modifier
                                                .padding(
                                                    top =
                                                        if (noticeRowShown || renderUnits.isNotEmpty() ||
                                                            liveBlocksShown
                                                        ) {
                                                            12.dp
                                                        } else {
                                                            0.dp
                                                        },
                                                ).semantics { liveRegion = LiveRegionMode.Polite },
                                    )
                                }
                            }
                        }
                        if (unsavedRowShown) {
                            item {
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { copyToClipboard(chatState.rawMarkdown.orEmpty()) },
                                    ) {
                                        Text(
                                            stringResource(R.string.chat_copy_unsaved),
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    Button(
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !chatState.generating,
                                        onClick = { chat.retrySaving() },
                                    ) {
                                        Text(
                                            stringResource(R.string.chat_retry_saving),
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                        if (providerErrorShown) {
                            providerErrorText?.let { message ->
                                item {
                                    Text(
                                        message,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier =
                                            Modifier
                                                .padding(
                                                    top =
                                                        if (noticeRowShown ||
                                                            renderUnits.isNotEmpty() ||
                                                            liveBlocksShown ||
                                                            transientErrorShown ||
                                                            unsavedRowShown
                                                        ) {
                                                            12.dp
                                                        } else {
                                                            0.dp
                                                        },
                                                ).semantics { liveRegion = LiveRegionMode.Polite },
                                    )
                                }
                            }
                        }
                        if (emptyPromptShown) {
                            item {
                                val topPad =
                                    if (noticeRowShown || transientErrorShown || providerErrorShown) 12.dp else 0.dp
                                var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
                                LaunchedEffect(Unit) {
                                    while (true) {
                                        delay(30_000L)
                                        clockNow = System.currentTimeMillis()
                                    }
                                }
                                val formattedClock =
                                    remember(clockNow) {
                                        DateFormat.getTimeFormat(screenContext).format(java.util.Date(clockNow))
                                    }
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = topPad),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.chat_ask_anything),
                                        fontSize = if (compactChrome) 16.sp else 18.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        if (providerState.selected == null) {
                                            stringResource(R.string.chat_empty_add_provider)
                                        } else {
                                            stringResource(R.string.chat_empty_start)
                                        },
                                        fontSize = if (compactChrome) 13.sp else 14.sp,
                                        lineHeight = if (compactChrome) 17.sp else 20.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        formattedClock,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        if (retryRowShown) {
                            item {
                                val lastAssistant = storedMessages.lastOrNull()?.takeIf { it.role == "ASSISTANT" }
                                val isIncompleteLast =
                                    lastAssistant != null &&
                                        (lastAssistant.status == "STOPPED" || lastAssistant.error != null)
                                val retryDesc = stringResource(R.string.reader_action_retry)
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp)
                                            .wrapContentWidth(Alignment.CenterHorizontally),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isIncompleteLast) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.outline,
                                                        RoundedCornerShape(999.dp),
                                                    ).semantics { contentDescription = retryDesc }
                                                    .clickable(role = Role.Button) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        anchors.remove(chatState.conversationId)
                                                        following = true
                                                        chat.retry()
                                                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                stringResource(R.string.chat_retry),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                            )
                                        }
                                    } else {
                                        ReaderAction(retry = true, onClick = {
                                            anchors.remove(chatState.conversationId)
                                            following = true
                                            chat.retry()
                                        })
                                    }
                                }
                            }
                        }
                        if (streamingRowShown) {
                            item {
                                val stoppingNow = chatState.generating && chatState.interrupted
                                val waitingFirstDelta =
                                    chatState.generating &&
                                        !chatState.interrupted &&
                                        (
                                            chatState.working ||
                                                (
                                                    answerRow?.rawContent.isNullOrBlank() &&
                                                        chatState.rawMarkdown.isNullOrEmpty()
                                                )
                                        )
                                val pulseAlpha =
                                    if (waitingFirstDelta || stoppingNow) {
                                        val transition = rememberInfiniteTransition(label = "thinking")
                                        val animated by
                                            transition.animateFloat(
                                                initialValue = 0.45f,
                                                targetValue = 1.0f,
                                                animationSpec =
                                                    infiniteRepeatable(
                                                        animation = tween(750),
                                                        repeatMode = RepeatMode.Reverse,
                                                    ),
                                                label = "thinkingAlpha",
                                            )
                                        animated
                                    } else {
                                        1f
                                    }
                                Text(
                                    when {
                                        stoppingNow -> stoppingLabel
                                        waitingFirstDelta -> thinkingLabel
                                        chatState.generating -> streamingLabel
                                        else -> stoppedPartial
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    // Polite, not assertive: this node carries STATE, not answer text.
                                    modifier =
                                        Modifier
                                            .padding(top = 12.dp)
                                            .alpha(pulseAlpha)
                                            .semantics {
                                                liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                            },
                                )
                            }
                        }
                    }
                }
                if (!isMenuOrJump) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = topClearanceDp)
                            .height(14.dp)
                            .background(TopScrimBrush),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(
                                with(baseDensity) { footerHeight.toDp() }.coerceAtLeast(56.dp) + 8.dp,
                            ).background(BottomScrimBrush),
                    )
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .semantics { traversalIndex = 2f }
                            .onSizeChanged {
                                footerHeight = it.height
                            }.padding(
                                bottom =
                                    if (chatState.generating && !renderLab && !following && !chatState.unsaved) {
                                        metrics.footerBottomThreeIconsDp
                                    } else {
                                        metrics.footerBottomTwoIconsDp
                                    },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AnimatedVisibility(
                            visible = idleLatest,
                            enter = fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.88f),
                            exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.9f),
                        ) {
                            ReaderAction(retry = false, onClick = { following = true })
                        }
                        // The `semantics` lambdas below are not composable scopes.
                        val keyboardInputLabel = stringResource(R.string.chat_keyboard_input)
                        val voiceInputLabel = stringResource(R.string.chat_voice_input)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (chatState.generating && !renderLab) {
                                // `unsaved` means the turn is over and only the save is retrying: there
                                // is no stream to stop, and offering Stop there invited a cancel that
                                // was reported as a storage failure.
                                if (!chatState.unsaved) {
                                    // Minimums, not fixed sizes: at a 2.0x font scale "Stop" in a 72.dp box wraps
                                    // and clips inside a 48.dp height. The touch target stays 48 dp (the
                                    // platform minimum) while the label may grow. Centered pill Box avoids
                                    // Wear M3 Button's start-aligned RowScope layout without expanding full width.
                                    Box(
                                        modifier =
                                            Modifier
                                                .widthIn(min = 72.dp, max = (metrics.widthDp - 40).coerceAtLeast(72).dp)
                                                .heightIn(min = 48.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (chatState.interrupted) {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    },
                                                ).clickable(enabled = !chatState.interrupted, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    chat.stop()
                                                }.padding(horizontal = 16.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(
                                                if (chatState.interrupted) {
                                                    R.string.chat_stopping
                                                } else {
                                                    R.string.chat_stop
                                                },
                                            ),
                                            color =
                                                if (chatState.interrupted) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = !following,
                                    enter = fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.88f),
                                    exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.9f),
                                ) {
                                    ReaderAction(retry = false, onClick = { following = true })
                                }
                            } else {
                                val iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                Box(
                                    Modifier
                                        .testTag("reader_keyboard_input")
                                        .size(48.dp)
                                        .semantics { contentDescription = keyboardInputLabel }
                                        // Keeps unsent draft intact on Back while dropping any stale edit target.
                                        .clickable(enabled = !chatState.unsaved, role = Role.Button, onClick = {
                                            saveReaderPosition()
                                            openComposer(null)
                                        }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        painterResource(R.drawable.ic_keyboard),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        colorFilter = ColorFilter.tint(iconColor),
                                    )
                                }
                                Box(
                                    Modifier
                                        .testTag("reader_voice_input")
                                        .size(48.dp)
                                        .semantics { contentDescription = voiceInputLabel }
                                        .clickable(enabled = !chatState.unsaved, role = Role.Button, onClick = {
                                            saveReaderPosition()
                                            launchVoiceInput()
                                        }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        painterResource(R.drawable.ic_mic),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        colorFilter = ColorFilter.tint(iconColor),
                                    )
                                }
                            }
                        }
                    }
                }
                WatchScrollIndicator(state = activeListState, isRound = metrics.isRound)
            }
        }
    }
}

/**
 * History: recent conversations plus a search over every message ever stored.
 *
 * Search lives here rather than on a second screen because History already owns the round-screen
 * budget for a list, and a hit is just a conversation to open. It is a SQLite `LIKE` scan
 * (`likeTerms` escapes the wildcards), not FTS5: Android's bundled SQLite has no fts5 module, which
 * was measured on a Wear emulator as `no such module: fts5`.
 */
@Composable
private fun PinnedBadge(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(12.dp)) {
        val w = size.width
        val h = size.height
        val path =
            androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.25f, h * 0.12f)
                lineTo(w * 0.75f, h * 0.12f)
                lineTo(w * 0.68f, h * 0.55f)
                lineTo(w * 0.85f, h * 0.65f)
                lineTo(w * 0.54f, h * 0.65f)
                lineTo(w * 0.5f, h * 0.94f)
                lineTo(w * 0.46f, h * 0.65f)
                lineTo(w * 0.15f, h * 0.65f)
                lineTo(w * 0.32f, h * 0.55f)
                close()
            }
        drawPath(path, color = tint)
    }
}

private fun highlightSearchMatches(
    text: String,
    plainTerms: List<String>,
    highlightBg: Color,
    highlightFg: Color,
): AnnotatedString {
    val ranges = findSearchMatchRanges(text, plainTerms)
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var cursor = 0
        for (range in ranges) {
            val start = range.first.coerceIn(cursor, text.length)
            val end = (range.last + 1).coerceIn(start, text.length)
            if (start > cursor) append(text.substring(cursor, start))
            if (end > start) {
                withStyle(
                    SpanStyle(
                        color = highlightFg,
                        background = highlightBg,
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(text.substring(start, end))
                }
            }
            cursor = end
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}

@Composable
private fun HistoryScreen(
    conversations: List<Conversation>,
    deletingIds: Set<String> = emptySet(),
    generating: Boolean,
    // `open`/`newChat` refuse while an answer is unsaved. The list used to stay enabled anyway, so a
    // tap closed History, changed nothing, and took the search text with it — a dead tap over a
    // reader that never moved. The menu's own New chat button was fixed for exactly this.
    unsaved: Boolean,
    currentId: String?,
    error: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onBack: () -> Unit,
    onDismissError: () -> Unit,
    onRename: (String, String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onSelect: (String?, Long?) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as NiroApplication
    val metrics = rememberWatchMetrics()
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var searchLimit by rememberSaveable { mutableIntStateOf(SEARCH_LIMIT) }
    var searchRetryNonce by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    var lastFailedDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameField by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val renamingConversation = conversations.firstOrNull { it.id == renamingId }

    BackHandler(renamingConversation != null) {
        renamingId = null
        renameField = TextFieldValue()
    }
    BackHandler(confirmDeleteId != null && renamingConversation == null) { confirmDeleteId = null }
    LaunchedEffect(confirmDeleteId) {
        if (confirmDeleteId != null) {
            delay(5000L)
            confirmDeleteId = null
        }
    }
    LaunchedEffect(query.text) {
        searchLimit = SEARCH_LIMIT
    }
    // Debounced so a fast typist does not issue one SQL query per keystroke on a watch.
    LaunchedEffect(query.text, searchLimit, searchRetryNonce) {
        val rawQuery = query.text
        if (likeTerms(rawQuery).isEmpty()) {
            hits = emptyList()
            searched = ""
            searching = false
            searchFailed = false
        } else {
            // Drop the previous result set BEFORE the wait. It used to stay on screen for the whole
            // debounce window, so the rows shown did not match the text in the field, and tapping
            // one opened a conversation from the query the user had already replaced.
            hits = emptyList()
            searched = ""
            searchFailed = false
            searching = true
            kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)
            val signal = CancellationSignal()
            val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { signal.cancel() }
            try {
                val result =
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        app.database.searchMessagesChecked(rawQuery, searchLimit, signal)
                    }
                result
                    .onSuccess { list ->
                        hits = list
                        searched = rawQuery
                        searchFailed = false
                    }.onFailure {
                        hits = emptyList()
                        searched = rawQuery
                        searchFailed = true
                    }
            } finally {
                searching = false
                handle?.dispose()
            }
        }
    }
    if (renamingConversation != null) {
        val renameFocusRequester = remember { FocusRequester() }
        LaunchedEffect(renamingConversation.id) {
            renameFocusRequester.requestFocus()
            keyboardController?.show()
        }
        val canSaveRename = renameField.text.isNotBlank()
        val submitRename = {
            if (canSaveRename) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRename(renamingConversation.id, renameField.text)
                renamingId = null
                renameField = TextFieldValue()
                keyboardController?.hide()
            }
        }
        val renameLabel = stringResource(R.string.chat_history_rename)
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .imePadding()
                .padding(horizontal = metrics.composerHorizontalDp, vertical = metrics.composerVerticalDp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                renameLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            BasicTextField(
                value = renameField,
                onValueChange = { renameField = it },
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF3A4450), RoundedCornerShape(10.dp))
                        .background(Color(0xFF161B22))
                        .padding(10.dp)
                        .focusRequester(renameFocusRequester)
                        .semantics { contentDescription = renameLabel },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                cursorBrush =
                    androidx.compose.ui.graphics
                        .SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitRename() }),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        renamingId = null
                        renameField = TextFieldValue()
                        keyboardController?.hide()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(
                        stringResource(R.string.chat_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    enabled = canSaveRename,
                    onClick = submitRename,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(
                        stringResource(R.string.chat_history_rename_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        return
    }
    BindSimpleRotaryScroll(listState)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = metrics.listHorizontalDp,
                    end = metrics.listHorizontalDp,
                    top = metrics.listVerticalDp,
                    bottom = metrics.listVerticalDp + 44.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.chat_history),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 18.sp,
                )
            }
            item {
                Button(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
                ) {
                    Text(stringResource(R.string.chat_back))
                }
            }
            if (error == FailureToken.DELETE_FAILED) {
                item {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF241214))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                                    RoundedCornerShape(10.dp),
                                ).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            stringResource(R.string.chat_error_delete_failed),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val retryTargetId = lastFailedDeleteId
                            if (retryTargetId != null) {
                                Box(
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.18f))
                                            .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(999.dp))
                                            .clickable(enabled = !generating && !unsaved, role = Role.Button) {
                                                onDismissError()
                                                onDelete(retryTargetId)
                                            }.padding(horizontal = 8.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        stringResource(R.string.chat_retry),
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Box(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(999.dp))
                                        .background(Color(0xFF161B22))
                                        .clickable(role = Role.Button) {
                                            lastFailedDeleteId = null
                                            onDismissError()
                                        }.padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(R.string.chat_cancel),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            } else if (error == FailureToken.HISTORY_UNREADABLE || error == FailureToken.HISTORY_RETRYING) {
                item {
                    Text(
                        errorText(error) ?: stringResource(R.string.chat_history_load_failed),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            item {
                // The `semantics` lambda is not a composable scope.
                val searchLabel = stringResource(R.string.chat_search_messages)
                val clearSearchLabel = stringResource(R.string.chat_history_clear_search)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .background(Color(0xFF161B22), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF3A4450), RoundedCornerShape(10.dp))
                            .padding(start = 12.dp, end = if (query.text.isNotEmpty()) 4.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp)
                                .semantics { contentDescription = searchLabel },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush =
                            androidx.compose.ui.graphics
                                .SolidColor(Color.White),
                        decorationBox = { field ->
                            if (query.text.isEmpty()) {
                                Text(
                                    stringResource(R.string.chat_search_placeholder),
                                    fontSize = 15.sp,
                                    color = Color(0xFF8E939B),
                                )
                            }
                            field()
                        },
                    )
                    if (query.text.isNotEmpty()) {
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .semantics { contentDescription = clearSearchLabel }
                                    .clickable(role = Role.Button) {
                                        query = TextFieldValue()
                                    },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "×",
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Button(
                    enabled = !generating && !unsaved,
                    onClick = { onSelect(null, null) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.chat_new_chat),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (query.text.isNotBlank()) {
                val plainTerms = unescapeLikeTerms(likeTerms(searched.ifBlank { query.text }))
                if (searching) {
                    item {
                        Text(
                            stringResource(R.string.chat_history_searching),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (searchFailed) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(R.string.chat_history_search_failed),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error,
                            )
                            OutlinedButton(
                                onClick = { searchRetryNonce++ },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.chat_retry))
                            }
                        }
                    }
                } else if (hits.isEmpty() && searched.isNotBlank()) {
                    item { Text(stringResource(R.string.chat_no_matches), fontSize = 14.sp) }
                }
                items(hits, key = { "hit-${it.messageId}" }) { hit ->
                    val roleLabel =
                        stringResource(if (hit.role == "USER") R.string.chat_you else R.string.chat_answer)
                    val isDeleting = hit.conversationId in deletingIds
                    val titleText = hit.conversationTitle.ifBlank { roleLabel }
                    val ageText =
                        if (hit.updatedAt > 0L) formatRelativeTime(resources, hit.updatedAt) else ""
                    val snippetLabel = stringResource(R.string.chat_hit_label, roleLabel, hit.rawContent)
                    val highlightBg = Color(0xFF1F4E46)
                    val highlightFg = MaterialTheme.colorScheme.primary
                    // Same guard as the conversation rows: opening during generation is refused by the
                    // ViewModel, and closing History anyway looked like a dead tap that lost the search.
                    OutlinedButton(
                        enabled = !generating && !unsaved && !isDeleting,
                        onClick = { onSelect(hit.conversationId, hit.messageId) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    highlightSearchMatches(titleText, plainTerms, highlightBg, highlightFg),
                                    modifier = Modifier.weight(1f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ageText.isNotEmpty()) {
                                    Text(
                                        ageText,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                highlightSearchMatches(snippetLabel, plainTerms, highlightBg, highlightFg),
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (hits.size >= searchLimit) {
                    item {
                        OutlinedButton(
                            onClick = { searchLimit += SEARCH_LIMIT },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.chat_history_more_hits),
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else if (conversations.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.chat_history_empty),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                items(conversations, key = { it.id }) { conversation ->
                    val isCurrent = conversation.id == currentId
                    val isDeleting = conversation.id in deletingIds
                    val isConfirmingDelete = confirmDeleteId == conversation.id && !isDeleting
                    val ageText = formatRelativeTime(resources, conversation.updatedAt)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val rowContent: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (conversation.pinned) {
                                    PinnedBadge(
                                        tint =
                                            if (isCurrent) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                    )
                                }
                                Text(
                                    conversation.title,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                )
                                Text(
                                    ageText,
                                    fontSize = 10.sp,
                                    color =
                                        if (isCurrent) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                )
                            }
                        }
                        val cardPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        if (isCurrent) {
                            Button(
                                enabled = !unsaved && !isDeleting,
                                onClick = { onSelect(conversation.id, null) },
                                contentPadding = cardPadding,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { rowContent() }
                        } else {
                            OutlinedButton(
                                enabled = !generating && !unsaved && !isDeleting,
                                onClick = { onSelect(conversation.id, null) },
                                contentPadding = cardPadding,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { rowContent() }
                        }
                        AnimatedContent(
                            targetState = isConfirmingDelete,
                            transitionSpec = {
                                (fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.94f)) togetherWith
                                    (fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.94f))
                            },
                            label = "historyDeleteState",
                            modifier = Modifier.fillMaxWidth(),
                        ) { confirming ->
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                val actionsEnabled = !generating && !unsaved && !isDeleting
                                if (confirming) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.error,
                                                    RoundedCornerShape(999.dp),
                                                ).background(Color(0xFF3A1214))
                                                .clickable(enabled = actionsEnabled, role = Role.Button) {
                                                    confirmDeleteId = null
                                                    lastFailedDeleteId = conversation.id
                                                    onDelete(conversation.id)
                                                }.padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(R.string.chat_history_delete_confirm),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box(
                                        modifier =
                                            Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outline,
                                                    RoundedCornerShape(999.dp),
                                                ).background(Color(0xFF161B22))
                                                .clickable(enabled = actionsEnabled, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    confirmDeleteId = null
                                                }.padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(R.string.chat_cancel),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier =
                                            Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .border(
                                                    1.dp,
                                                    if (conversation.pinned) {
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant
                                                    },
                                                    RoundedCornerShape(999.dp),
                                                ).background(Color(0xFF10141A))
                                                .clickable(enabled = !isDeleting, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onTogglePin(conversation.id, !conversation.pinned)
                                                }.padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(
                                                if (conversation.pinned) {
                                                    R.string.chat_history_unpin
                                                } else {
                                                    R.string.chat_history_pin
                                                },
                                            ),
                                            fontSize = 11.sp,
                                            color =
                                                if (conversation.pinned) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                    Box(
                                        modifier =
                                            Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant,
                                                    RoundedCornerShape(999.dp),
                                                ).background(Color(0xFF10141A))
                                                .clickable(enabled = !isDeleting, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    renamingId = conversation.id
                                                    renameField = fieldOf(conversation.title)
                                                }.padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(R.string.chat_history_rename),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                    Box(
                                        modifier =
                                            Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant,
                                                    RoundedCornerShape(999.dp),
                                                ).background(Color(0xFF10141A))
                                                .clickable(enabled = actionsEnabled, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    confirmDeleteId = conversation.id
                                                }.padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            stringResource(R.string.chat_history_delete),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        WatchScrollIndicator(state = listState, isRound = metrics.isRound)
    }
}

private fun formatRelativeTime(
    resources: android.content.res.Resources,
    updatedAtMs: Long,
    nowMs: Long = System.currentTimeMillis(),
): String {
    val diffMs = (nowMs - updatedAtMs).coerceAtLeast(0L)
    val mins = (diffMs / 60_000L).toInt()
    if (mins < 1) return resources.getString(R.string.chat_time_now)
    if (mins < 60) return resources.getString(R.string.chat_time_minutes, mins)
    val hours = mins / 60
    if (hours < 24) return resources.getString(R.string.chat_time_hours, hours)
    val days = hours / 24
    return resources.getString(R.string.chat_time_days, days)
}

private const val SEARCH_DEBOUNCE_MS = 250L

/** ponytail: 40 hits; a watch list never shows more without another query. */
private const val SEARCH_LIMIT = 40

/**
 * Mark a clip sensitive so Android 13+ does not show a content preview of a conversation answer on
 * the clipboard overlay. This is a preview/visibility control, NOT encryption: the clipboard still
 * holds plaintext and any app the user pastes into can read it.
 *
 * `EXTRA_IS_SENSITIVE` is `public static final String` — a compile-time constant that is inlined to
 * a literal — so referencing it cannot throw on minSdk 30. The InlinedApi warning is cosmetic and
 * is suppressed here, at the one place that uses it, with this reason rather than project-wide.
 */
@Suppress("InlinedApi")
private fun markClipSensitive(clip: android.content.ClipData) {
    clip.description.extras =
        android.os.PersistableBundle().apply {
            putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
}

/** Stable LazyColumn keys for the reader, matching [ReaderAnchor] ordering contracts. */
internal fun historyKeysFor(blocks: List<Pair<Long, com.nirowear.renderer.ContentBlock>>): List<String> {
    val counts = mutableMapOf<Long, Int>()
    return blocks.map { (id, _) ->
        val block = counts[id] ?: 0
        counts[id] = block + 1
        "$id:$block"
    }
}
