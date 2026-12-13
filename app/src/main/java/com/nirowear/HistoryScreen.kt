package com.nirowear

import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nirowear.chat.errorText
import com.nirowear.data.Conversation
import com.nirowear.data.SearchHit
import com.nirowear.data.findSearchMatchRanges
import com.nirowear.data.likeTerms
import com.nirowear.data.searchMessagesChecked
import com.nirowear.data.unescapeLikeTerms
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.rememberWatchMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Small pushpin badge for pinned history items without depending on Material icon fonts. */
@Composable
private fun PinnedBadge(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(12.dp)) {
        val w = size.width
        val h = size.height
        val path =
            Path().apply {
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
internal fun HistoryScreen(
    conversations: List<Conversation>,
    deletingIds: Set<String> = emptySet(),
    failedDeleteId: String? = null,
    generating: Boolean,
    // `open`/`newChat` refuse while an answer is unsaved. The list used to stay enabled anyway, so a
    // tap closed History, changed nothing, and took the search text with it — a dead tap over a
    // reader that never moved. The menu's own New chat button was fixed for exactly this.
    unsaved: Boolean,
    currentId: String?,
    error: String?,
    listState: LazyListState,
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
    val keyboardController = LocalSoftwareKeyboardController.current
    val queryState = rememberTextFieldState()
    val queryText = queryState.text.toString()
    var searchLimit by rememberSaveable { mutableIntStateOf(SEARCH_LIMIT) }
    var searchRetryNonce by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    val renamingConversation = conversations.firstOrNull { it.id == renamingId }

    BackHandler(renamingConversation != null) {
        renamingId = null
    }
    BackHandler(confirmDeleteId != null && renamingConversation == null) { confirmDeleteId = null }
    LaunchedEffect(confirmDeleteId) {
        if (confirmDeleteId != null) {
            delay(5000L)
            confirmDeleteId = null
        }
    }
    LaunchedEffect(queryText) {
        searchLimit = SEARCH_LIMIT
    }
    // Debounced so a fast typist does not issue one SQL query per keystroke on a watch.
    LaunchedEffect(queryText, searchLimit, searchRetryNonce) {
        val rawQuery = queryText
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
            delay(SEARCH_DEBOUNCE_MS)
            val signal = CancellationSignal()
            val cancelWatcher =
                launch(Dispatchers.Unconfined) {
                    try {
                        awaitCancellation()
                    } finally {
                        signal.cancel()
                    }
                }
            try {
                val result =
                    withContext(Dispatchers.IO) {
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
                cancelWatcher.cancel()
            }
        }
    }
    if (renamingConversation != null) {
        key(renamingConversation.id) {
            val renameState = rememberTextFieldState(initialText = renamingConversation.title)
            val renameFocusRequester = remember { FocusRequester() }
            LaunchedEffect(renamingConversation.id) {
                renameFocusRequester.requestFocus()
                keyboardController?.show()
            }
            val renameText = renameState.text.toString()
            val canSaveRename = renameText.isNotBlank()
            val submitRename = {
                if (canSaveRename) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRename(renamingConversation.id, renameText)
                    renamingId = null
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
                    modifier =
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .clearAndSetSemantics {},
                )
                BasicTextField(
                    state = renameState,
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
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { submitRename() },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            renamingId = null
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
                            val retryTargetId = failedDeleteId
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
                            .padding(start = 12.dp, end = if (queryText.isNotEmpty()) 4.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        state = queryState,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp)
                                .semantics { contentDescription = searchLabel },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        onKeyboardAction = { keyboardController?.hide() },
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(Color.White),
                        decorator = { innerTextField ->
                            if (queryText.isEmpty()) {
                                Text(
                                    stringResource(R.string.chat_search_placeholder),
                                    fontSize = 15.sp,
                                    color = Color(0xFF8E939B),
                                )
                            }
                            innerTextField()
                        },
                    )
                    if (queryText.isNotEmpty()) {
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .semantics { contentDescription = clearSearchLabel }
                                    .clickable(role = Role.Button) {
                                        queryState.clearText()
                                    },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "×",
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clearAndSetSemantics {},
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
            if (queryText.isNotBlank()) {
                val plainTerms = unescapeLikeTerms(likeTerms(searched.ifBlank { queryText }))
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
                    val hasTitle = hit.conversationTitle.isNotBlank()
                    val titleText = if (hasTitle) hit.conversationTitle else roleLabel
                    val ageText =
                        if (hit.updatedAt > 0L) formatRelativeTime(resources, hit.updatedAt) else ""
                    val highlightBg = Color(0xFF1F4E46)
                    val highlightFg = MaterialTheme.colorScheme.primary
                    val snippetTemplate = stringResource(R.string.chat_hit_label, roleLabel, "\uE002")
                    val bodyMarkerIdx = snippetTemplate.indexOf('\uE002')
                    val snippetAnnotated =
                        if (bodyMarkerIdx >= 0) {
                            buildAnnotatedString {
                                append(snippetTemplate.substring(0, bodyMarkerIdx))
                                append(highlightSearchMatches(hit.rawContent, plainTerms, highlightBg, highlightFg))
                                if (bodyMarkerIdx + 1 < snippetTemplate.length) {
                                    append(snippetTemplate.substring(bodyMarkerIdx + 1))
                                }
                            }
                        } else {
                            highlightSearchMatches(hit.rawContent, plainTerms, highlightBg, highlightFg)
                        }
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
                                    if (hasTitle) {
                                        highlightSearchMatches(titleText, plainTerms, highlightBg, highlightFg)
                                    } else {
                                        AnnotatedString(titleText)
                                    },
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
                                snippetAnnotated,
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
