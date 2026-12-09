package com.nirowear.chat

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import com.nirowear.R
import com.nirowear.data.StoredMessage
import com.nirowear.renderer.ContentBlock
import com.nirowear.renderer.RenderUnit
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

internal const val MAX_SCROLL_ANCHORS = 24
private const val ROTARY_SETTLE_DEBOUNCE_MS = 120L

/** Inserts or promotes [conversationId]'s scroll anchor while capping retained entries at [maxSize]. */
internal fun putBoundedAnchor(
    anchors: MutableMap<String, ReaderAnchor>,
    conversationId: String,
    anchor: ReaderAnchor,
    maxSize: Int = MAX_SCROLL_ANCHORS,
) {
    anchors.remove(conversationId)
    anchors[conversationId] = anchor
    while (anchors.size > maxSize) {
        val eldest = anchors.keys.firstOrNull() ?: break
        anchors.remove(eldest)
    }
}

/**
 * Single-coroutine debounced rotary scroll accumulator. Buffers incoming crown ticks without
 * launching one coroutine per motion event, coalesces bursts into one `scrollBy`, and notifies
 * [onSettled] only after [ROTARY_SETTLE_DEBOUNCE_MS] of idle crown input.
 */
@Composable
internal fun BindRotaryScrollAccumulator(
    listState: LazyListState,
    enabled: Boolean = true,
    onTick: (Float) -> Unit = {},
    onAfterScroll: (Float) -> Unit = {},
    onSettled: () -> Unit = {},
    onRegister: ((Float) -> Boolean) -> (() -> Unit),
) {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnTick by rememberUpdatedState(onTick)
    val currentOnAfterScroll by rememberUpdatedState(onAfterScroll)
    val currentOnSettled by rememberUpdatedState(onSettled)
    val currentOnRegister by rememberUpdatedState(onRegister)
    val channel = remember(listState) { Channel<Float>(Channel.UNLIMITED) }

    LaunchedEffect(listState, enabled) {
        if (!enabled) return@LaunchedEffect
        var pending: Float? = null
        while (true) {
            var total = pending ?: channel.receiveCatching().getOrNull() ?: break
            pending = null
            while (true) {
                val next = channel.tryReceive().getOrNull() ?: break
                total += next
            }
            if (total != 0f) {
                listState.scrollBy(total)
                currentOnAfterScroll(total)
            }
            val nextResult = withTimeoutOrNull(ROTARY_SETTLE_DEBOUNCE_MS) { channel.receiveCatching() }
            if (nextResult == null) {
                currentOnSettled()
            } else {
                pending = nextResult.getOrNull() ?: break
            }
        }
    }

    DisposableEffect(listState, channel) {
        val unregister =
            currentOnRegister { delta ->
                if (!currentEnabled) {
                    false
                } else {
                    currentOnTick(delta)
                    channel.trySend(delta)
                    true
                }
            }
        onDispose {
            unregister()
            channel.close()
        }
    }
}

/**
 * Maintains shared horizontal [ScrollState] instances keyed by [RenderUnit.CodeChunk.blockKey]
 * across chunked code blocks so scrolling any chunk moves the entire code fence in lockstep.
 */
@Composable
internal fun rememberCodeScrollStates(
    conversationId: String?,
    renderUnits: List<RenderUnit>,
): Map<String, ScrollState> {
    val states = remember(conversationId) { HashMap<String, ScrollState>() }
    val activeKeys =
        remember(renderUnits) {
            buildSet {
                for (unit in renderUnits) {
                    if (unit is RenderUnit.CodeChunk) add(unit.blockKey)
                }
            }
        }
    for (key in activeKeys) {
        if (key !in states) {
            states[key] = ScrollState(0)
        }
    }
    if (states.size > activeKeys.size) {
        states.keys.retainAll(activeKeys)
    }
    return states
}

/** True when [index] is a continuation chunk of the same code fence as [index] - 1. */
internal fun isContinuedCodeChunk(
    units: List<RenderUnit>,
    index: Int,
): Boolean {
    val current = units.getOrNull(index) as? RenderUnit.CodeChunk ?: return false
    val previous = units.getOrNull(index - 1) as? RenderUnit.CodeChunk ?: return false
    return !current.isFirstChunk && current.blockKey == previous.blockKey
}

/**
 * Precomputes the flat list of render-unit keys belonging to the latest answer so the auto-follow
 * effect can read `blockHeights` directly without per-tick `flatMap` allocations.
 */
internal fun buildAnswerUnitKeys(
    answerIndices: List<Int>,
    unitRanges: List<IntRange>,
    renderUnits: List<RenderUnit>,
): List<String> {
    if (answerIndices.isEmpty()) return emptyList()
    return buildList(answerIndices.size) {
        for (blockIndex in answerIndices) {
            val range = unitRanges.getOrNull(blockIndex) ?: IntRange.EMPTY
            for (unitIdx in range) {
                renderUnits.getOrNull(unitIdx)?.key?.let(::add)
            }
        }
    }
}

@Immutable
internal data class TurnJumpTarget(
    val turnNumber: Int,
    val messageId: Long,
    val role: String,
    val label: String,
    val preview: String,
    val blockIndex: Int,
)

@Immutable
internal data class HeadingJumpTarget(
    val level: Int,
    val title: String,
    val messageId: Long,
    val blockIndex: Int,
)

@Immutable
internal data class ReaderOutline(
    val turns: List<TurnJumpTarget>,
    val headings: List<HeadingJumpTarget>,
)

/** Extracts turns and H1–H3 assistant headings from [historyBlocks] for "Jump to…". */
internal fun buildReaderOutline(
    historyBlocks: List<Pair<Long, ContentBlock>>,
    messageById: Map<Long, StoredMessage>,
    youLabel: String,
    answerLabel: String,
): ReaderOutline {
    if (historyBlocks.isEmpty()) return ReaderOutline(emptyList(), emptyList())
    val turns = ArrayList<TurnJumpTarget>()
    val headings = ArrayList<HeadingJumpTarget>()
    var lastMessageId = Long.MIN_VALUE
    var turnNum = 0
    historyBlocks.forEachIndexed { blockIndex, (messageId, block) ->
        val message = messageById[messageId]
        if (messageId != lastMessageId) {
            lastMessageId = messageId
            turnNum++
            val label =
                if (message?.role == "USER") {
                    youLabel
                } else {
                    listOfNotNull(message?.providerLabel, message?.modelId)
                        .joinToString(" · ")
                        .ifBlank { answerLabel }
                }
            val preview =
                message
                    ?.rawContent
                    .orEmpty()
                    .trim()
                    .replace(Regex("\\s+"), " ")
                    .take(64)
            turns +=
                TurnJumpTarget(
                    turnNumber = turnNum,
                    messageId = messageId,
                    role = message?.role ?: "ASSISTANT",
                    label = label,
                    preview = preview,
                    blockIndex = blockIndex,
                )
        }
        if (message?.role == "ASSISTANT" && block is ContentBlock.Heading && block.level in 1..3) {
            val title = block.content.joinToString("") { it.text }.trim()
            if (title.isNotEmpty()) {
                headings +=
                    HeadingJumpTarget(
                        level = block.level,
                        title = title,
                        messageId = messageId,
                        blockIndex = blockIndex,
                    )
            }
        }
    }
    return ReaderOutline(turns = turns, headings = headings)
}

internal fun resolveBlockToUnitIndex(
    blockIndex: Int,
    unitRanges: List<IntRange>,
    leadingItems: Int = 0,
): Int {
    if (blockIndex <= 0) return 0
    val unitIndex =
        unitRanges.getOrNull(blockIndex)?.takeIf { !it.isEmpty() }?.first
            ?: blockIndex
    return (unitIndex + leadingItems).coerceAtLeast(0)
}

internal suspend fun jumpToReaderBlock(
    listState: LazyListState,
    blockIndex: Int,
    unitRanges: List<IntRange>,
    leadingItems: Int = 0,
    animate: Boolean = true,
) {
    val targetUnit = resolveBlockToUnitIndex(blockIndex, unitRanges, leadingItems)
    if (animate) {
        listState.animateScrollToItem(targetUnit)
    } else {
        listState.scrollToItem(targetUnit)
    }
}

/**
 * Small round action shown over the transcript: retry after a failure, or jump-to-latest
 * when the user has scrolled away from the stream.
 */
@Composable
internal fun ReaderAction(
    retry: Boolean,
    onClick: () -> Unit,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val description =
        stringResource(
            if (retry) R.string.reader_action_retry else R.string.reader_action_latest,
        )
    Box(
        Modifier
            .size(48.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(18.dp)
                .drawWithCache {
                    val stroke = Stroke(2.dp.toPx())
                    val path =
                        Path().apply {
                            if (retry) {
                                moveTo(size.width * .85f, size.height * .08f)
                                lineTo(size.width * .85f, size.height * .36f)
                                lineTo(size.width * .57f, size.height * .36f)
                            } else {
                                moveTo(size.width * .5f, size.height * .12f)
                                lineTo(size.width * .5f, size.height * .85f)
                                moveTo(size.width * .2f, size.height * .55f)
                                lineTo(size.width * .5f, size.height * .85f)
                                lineTo(size.width * .8f, size.height * .55f)
                            }
                        }
                    val arcTopLeft = Offset(size.width * .15f, size.height * .15f)
                    val arcSize = Size(size.width * .7f, size.height * .7f)
                    onDrawBehind {
                        if (retry) {
                            drawArc(
                                color,
                                45f,
                                285f,
                                false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = stroke,
                            )
                        }
                        drawPath(path, color, style = stroke)
                    }
                },
        )
    }
}
