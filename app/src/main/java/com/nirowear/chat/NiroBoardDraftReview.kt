package com.nirowear.chat

import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.wear.compose.material3.Text
import com.nirowear.BindSimpleRotaryScroll
import com.nirowear.R
import com.nirowear.renderer.DocumentBlock
import com.nirowear.renderer.MathSpanScanner
import com.nirowear.renderer.NativeMathRenderer
import com.nirowear.renderer.ResponseParser
import com.nirowear.ui.WatchMetrics
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.chordWidthDp
import com.nirowear.ui.rememberWatchMetrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DraftReviewOverlay(
    watchMetrics: WatchMetrics,
    paletteMetrics: MathPaletteMetrics,
    draftText: String,
    caret: Int,
    notice: String,
    canSend: Boolean,
    isEditing: Boolean,
    editTruncateCount: Int,
    isBusy: Boolean,
    onDismissNotice: () -> Unit,
    onMoveCaret: (Int) -> Unit,
    onEdit: () -> Unit,
    onClear: () -> Unit,
    onSend: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val previewListState = rememberLazyListState()
    val sourceListState = rememberLazyListState()
    var reviewSourceMode by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var sourceLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val activeListState = if (reviewSourceMode) sourceListState else previewListState
    BindSimpleRotaryScroll(activeListState)

    LaunchedEffect(confirmClear) {
        if (confirmClear) {
            delay(2_500L)
            confirmClear = false
        }
    }
    LaunchedEffect(draftText) {
        if (draftText.isEmpty()) confirmClear = false
    }

    val measurer = rememberTextMeasurer()
    val blocks =
        remember(draftText) {
            ResponseParser.parse(
                draftText,
                allowIncompleteDisplayMath = false,
                preserveSingleNewlines = true,
            )
        }
    val reviewTitle = stringResource(R.string.chat_math_review_title)
    val editLabel = stringResource(R.string.chat_math_review_edit)
    val clearLabel = stringResource(R.string.chat_math_review_clear)
    val clearConfirmLabel = stringResource(R.string.chat_math_review_clear_confirm)
    val clearConfirmDesc = stringResource(R.string.chat_math_clear_confirm_desc)
    val previewLabel = stringResource(R.string.chat_math_review_preview)
    val sourceLabel = stringResource(R.string.chat_math_review_source)
    val tapToEditDesc = stringResource(R.string.chat_math_review_tap_to_edit)
    val sendLabel = stringResource(if (isEditing) R.string.chat_math_edit_resend_short else R.string.chat_send)
    val sendDesc = stringResource(if (isEditing) R.string.chat_edit_resend else R.string.chat_send)
    val clampedCaret = caret.coerceIn(0, draftText.length)
    val sourceActiveLatex =
        remember(reviewSourceMode, draftText, clampedCaret) {
            if (reviewSourceMode) MathPaletteEditor.activeMathSpan(draftText, clampedCaret) else null
        }
    val sourceActiveSpanStart =
        remember(reviewSourceMode, draftText, clampedCaret) {
            if (!reviewSourceMode) {
                null
            } else {
                MathSpanScanner.findActiveSpan(draftText, clampedCaret, editingMode = true)?.outerStart
                    ?: MathSpanScanner
                        .scanSpans(draftText, editingCaret = clampedCaret)
                        .firstOrNull { clampedCaret in it.innerStart..it.innerEnd }
                        ?.outerStart
            }
        }
    val sourcePreviewPx = with(density) { paletteMetrics.previewFontSp.sp.toPx() }
    var sourcePreviewState by remember { mutableStateOf<MathPreviewState?>(null) }
    LaunchedEffect(reviewSourceMode, sourceActiveSpanStart, sourceActiveLatex, sourcePreviewPx) {
        if (!reviewSourceMode || sourceActiveLatex == null || sourceActiveSpanStart == null) {
            sourcePreviewState = null
        } else {
            val currentPreview = sourcePreviewState
            if (currentPreview != null && currentPreview.spanStart != sourceActiveSpanStart) {
                sourcePreviewState = null
            }
            val rendered = NativeMathRenderer.renderPreview(sourceActiveLatex, sourcePreviewPx)
            if (rendered != null) {
                sourcePreviewState = MathPreviewState(sourceActiveSpanStart, sourceActiveLatex, rendered)
            } else if (sourcePreviewState?.spanStart != sourceActiveSpanStart) {
                sourcePreviewState = null
            }
        }
    }
    val topPadPx = with(density) { 10.dp.toPx() }
    LaunchedEffect(reviewSourceMode, clampedCaret, sourceLayoutResult) {
        if (!reviewSourceMode) return@LaunchedEffect
        val layout = sourceLayoutResult ?: return@LaunchedEffect
        val safeOffset = clampedCaret.coerceIn(0, draftText.length)
        val cursorRect = layout.getCursorRect(safeOffset)
        val viewportH = sourceListState.layoutInfo.viewportSize.height
        if (viewportH > 0) {
            val caretTopInList = cursorRect.top + topPadPx
            val caretBottomInList = cursorRect.bottom + topPadPx
            val visibleStart =
                if (sourceListState.firstVisibleItemIndex == 0) {
                    sourceListState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    Float.MAX_VALUE
                }
            val visibleEnd = visibleStart + viewportH
            if (caretTopInList < visibleStart + cursorRect.height * 0.5f ||
                caretBottomInList > visibleEnd - cursorRect.height * 0.5f
            ) {
                val targetY = (caretTopInList - viewportH * 0.35f).roundToInt().coerceAtLeast(0)
                sourceListState.scrollToItem(index = 0, scrollOffset = targetY)
            }
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .semantics { paneTitle = reviewTitle }
                .testTag("niroboard_review"),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = paletteMetrics.topInsetDp, bottom = paletteMetrics.bottomInsetDp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Segmented PREVIEW <-> SOURCE toggle in the top band (0 dp extra height vs title)
            Row(
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = paletteMetrics.topHorizontalDp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(KeyBgChrome)
                        .border(1.dp, KeyBorderChrome, RoundedCornerShape(999.dp))
                        .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReviewModeSegment(
                    label = previewLabel,
                    selected = !reviewSourceMode,
                    tag = "niroboard_review_mode_preview",
                    onClick = {
                        reviewSourceMode = false
                        NiroBoardHaptics.tap(haptics)
                    },
                )
                ReviewModeSegment(
                    label = sourceLabel,
                    selected = reviewSourceMode,
                    tag = "niroboard_review_mode_source",
                    onClick = {
                        reviewSourceMode = true
                        NiroBoardHaptics.tap(haptics)
                    },
                )
            }
            if (isEditing && editTruncateCount > 0) {
                EditTruncateBanner(
                    count = editTruncateCount,
                    horizontalPaddingDp = paletteMetrics.topHorizontalDp,
                    heightDp = 14.dp,
                )
            }
            if (notice.isNotEmpty()) {
                val dismissDesc = stringResource(R.string.chat_math_dismiss_notice)
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = paletteMetrics.topHorizontalDp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2B1214))
                            .border(1.dp, Color(0xFFFF8A80), RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onDismissNotice)
                            .semantics { contentDescription = "$notice. $dismissDesc" }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = notice,
                        color = Color(0xFFFF8A80),
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val reviewHorizontal =
                if (watchMetrics.isRound) {
                    maxOf(watchMetrics.readerHorizontalDp, paletteMetrics.catHorizontalDp)
                } else {
                    watchMetrics.readerHorizontalDp
                }
            if (reviewSourceMode) {
                val currentDraftLen by rememberUpdatedState(draftText.length)
                val currentOnMoveCaret by rememberUpdatedState(onMoveCaret)
                val currentOnEdit by rememberUpdatedState(onEdit)
                val shownSourcePreview = sourcePreviewState?.takeIf { it.spanStart == sourceActiveSpanStart }
                if (sourceActiveLatex != null && shownSourcePreview != null) {
                    val chipScrollState = rememberScrollState()
                    LaunchedEffect(shownSourcePreview.latex, chipScrollState.maxValue) {
                        chipScrollState.scrollTo(chipScrollState.maxValue)
                    }
                    BoxWithConstraints(
                        modifier =
                            Modifier
                                .testTag("niroboard_review_math_preview")
                                .fillMaxWidth()
                                .padding(horizontal = reviewHorizontal)
                                .height(22.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0E141B))
                                .border(1.dp, Color(0xFF2D7F6F), RoundedCornerShape(8.dp))
                                .clipToBounds()
                                .horizontalScroll(chipScrollState)
                                .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val maxHeightPx = with(density) { (maxHeight - 2.dp).toPx().coerceAtLeast(1f) }
                        val stale = shownSourcePreview.latex != sourceActiveLatex
                        Box(Modifier.alpha(if (stale) 0.5f else 1f)) {
                            ScaledMathCanvas(
                                drawable = shownSourcePreview.drawable,
                                source = shownSourcePreview.latex,
                                maxHeightPx = maxHeightPx,
                            )
                        }
                    }
                }
                val highlightedSource =
                    remember(draftText, clampedCaret) {
                        highlightSourceDraft(draftText, clampedCaret)
                    }
                LazyColumn(
                    state = sourceListState,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    contentPadding =
                        PaddingValues(
                            start = reviewHorizontal,
                            end = reviewHorizontal,
                            top = 10.dp,
                            bottom = 10.dp,
                        ),
                ) {
                    item {
                        Text(
                            text = highlightedSource,
                            style =
                                TextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White,
                                ),
                            onTextLayout = { sourceLayoutResult = it },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentDescription = tapToEditDesc
                                    }.pointerInput(draftText) {
                                        detectTapGestures(
                                            onTap = { pos ->
                                                val layout = sourceLayoutResult ?: return@detectTapGestures
                                                val offset =
                                                    layout
                                                        .getOffsetForPosition(pos)
                                                        .coerceIn(0, currentDraftLen)
                                                currentOnMoveCaret(offset)
                                                NiroBoardHaptics.tap(haptics)
                                            },
                                            onDoubleTap = { pos ->
                                                val layout = sourceLayoutResult
                                                if (layout != null) {
                                                    val offset =
                                                        layout
                                                            .getOffsetForPosition(pos)
                                                            .coerceIn(0, currentDraftLen)
                                                    currentOnMoveCaret(offset)
                                                }
                                                NiroBoardHaptics.tap(haptics)
                                                currentOnEdit()
                                            },
                                        )
                                    }.drawWithContent {
                                        drawContent()
                                        val layout = sourceLayoutResult ?: return@drawWithContent
                                        val safeOffset = clampedCaret.coerceIn(0, draftText.length)
                                        val cursorRect = layout.getCursorRect(safeOffset)
                                        val strokePx = 2.dp.toPx()
                                        val x = cursorRect.left.coerceIn(strokePx * 0.5f, size.width - strokePx * 0.5f)
                                        drawLine(
                                            color = Color(0xFF7EE6CC),
                                            start = Offset(x, cursorRect.top),
                                            end = Offset(x, cursorRect.bottom),
                                            strokeWidth = strokePx,
                                            cap = StrokeCap.Round,
                                        )
                                    },
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = previewListState,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    contentPadding =
                        PaddingValues(
                            start = reviewHorizontal,
                            end = reviewHorizontal,
                            top = 12.dp,
                            bottom = 12.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (blocks.isEmpty()) {
                        item {
                            Text(
                                text = draftText,
                                fontSize = 14.sp,
                                color = Color.White,
                            )
                        }
                    } else {
                        items(blocks) { block ->
                            DocumentBlock(block, measurer)
                        }
                    }
                }
            }
            KeycapDensity {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = paletteMetrics.utilityHorizontalDp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (reviewSourceMode) {
                        ReviewCaretEdgeButton(
                            symbol = "⇤",
                            desc = stringResource(R.string.chat_math_cursor_left),
                            tag = "niroboard_review_home",
                            heightDp = paletteMetrics.utilityHeightDp,
                            enabled = !isBusy && clampedCaret > 0,
                            onClick = {
                                onMoveCaret(0)
                                NiroBoardHaptics.tap(haptics)
                            },
                        )
                    }
                    val clearInteraction = remember { MutableInteractionSource() }
                    val clearPressed by clearInteraction.collectIsPressedAsState()
                    val clearEnabled = !isBusy && draftText.isNotEmpty()
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_review_clear")
                                .weight(1f)
                                .height(paletteMetrics.utilityHeightDp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        confirmClear && clearEnabled -> Color(0xFF5A1D22)
                                        clearPressed && !isBusy -> Color(0xFF3A1B1D)
                                        else -> KeyBgChrome
                                    },
                                ).border(
                                    1.dp,
                                    if ((confirmClear || clearPressed) && !isBusy) {
                                        Color(0xFFFF8A80)
                                    } else {
                                        KeyBorderChrome
                                    },
                                    RoundedCornerShape(999.dp),
                                ).clickable(
                                    enabled = clearEnabled,
                                    interactionSource = clearInteraction,
                                    indication = null,
                                    role = Role.Button,
                                ) {
                                    if (!confirmClear) {
                                        confirmClear = true
                                        NiroBoardHaptics.destructive(haptics)
                                    } else {
                                        confirmClear = false
                                        NiroBoardHaptics.destructive(haptics)
                                        onClear()
                                    }
                                }.semantics {
                                    if (confirmClear) {
                                        stateDescription = clearConfirmDesc
                                    }
                                }.padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (confirmClear) clearConfirmLabel else clearLabel,
                            style =
                                centeredTextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = if (confirmClear) FontWeight.Bold else FontWeight.Medium,
                                    color =
                                        if (draftText.isNotEmpty() &&
                                            !isBusy
                                        ) {
                                            Color(0xFFFF8A80)
                                        } else {
                                            Color(0xFF7D8794)
                                        },
                                ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val editInteraction = remember { MutableInteractionSource() }
                    val editPressed by editInteraction.collectIsPressedAsState()
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_review_edit")
                                .weight(1f)
                                .height(paletteMetrics.utilityHeightDp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (editPressed) KeyBgPressed else KeyBgChrome)
                                .border(
                                    1.dp,
                                    if (editPressed) KeyBorderPressed else KeyBorderChrome,
                                    RoundedCornerShape(999.dp),
                                ).clickable(
                                    interactionSource = editInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onEdit,
                                ).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = editLabel,
                            style = centeredTextStyle(11.sp, FontWeight.Bold, Color.White),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (reviewSourceMode) {
                        ReviewCaretEdgeButton(
                            symbol = "⇥",
                            desc = stringResource(R.string.chat_math_cursor_right),
                            tag = "niroboard_review_end",
                            heightDp = paletteMetrics.utilityHeightDp,
                            enabled = !isBusy && clampedCaret < draftText.length,
                            onClick = {
                                onMoveCaret(draftText.length)
                                NiroBoardHaptics.tap(haptics)
                            },
                        )
                    }
                }
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .widthIn(min = paletteMetrics.sendMinWidthDp, max = paletteMetrics.actionMaxWidthDp)
                            .height(paletteMetrics.actionHeightDp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (canSend) Color(0xFF7EE6CC) else Color(0xFF1E242B))
                            .clickable(enabled = canSend, role = Role.Button, onClick = onSend)
                            .testTag("niroboard_review_send")
                            .semantics { contentDescription = sendDesc }
                            .padding(horizontal = paletteMetrics.actionHorizontalPaddingDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = sendLabel,
                        style =
                            centeredTextStyle(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (canSend) Color(0xFF081412) else Color(0xFF7D8794),
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        WatchScrollIndicator(state = activeListState, isRound = watchMetrics.isRound)
    }
}

@Composable
private fun ReviewModeSegment(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier =
            Modifier
                .testTag(tag)
                .height(18.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    when {
                        selected -> Color(0xFF7EE6CC)
                        pressed -> KeyBgPressed
                        else -> Color.Transparent
                    },
                ).clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                ).semantics { this.selected = selected }
                .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style =
                centeredTextStyle(
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color(0xFF081412) else Color(0xFFD0D8E2),
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReviewCaretEdgeButton(
    symbol: String,
    desc: String,
    tag: String,
    heightDp: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier =
            Modifier
                .testTag(tag)
                .size(heightDp)
                .alpha(if (enabled) 1f else 0.35f)
                .clip(CircleShape)
                .background(if (pressed && enabled) KeyBgPressed else KeyBgChrome)
                .border(1.dp, if (pressed && enabled) KeyBorderPressed else KeyBorderChrome, CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = centeredTextStyle(11.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
            maxLines = 1,
            modifier = Modifier.offset(y = opticalYOffsetDp(symbol)),
        )
    }
}
