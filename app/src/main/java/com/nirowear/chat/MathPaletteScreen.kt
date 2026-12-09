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

private object NiroBoardHaptics {
    fun tap(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun secondary(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun repeatStep(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun scrubStep(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun toggleLock(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun destructive(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

private val KeyBgNormal = Color(0xFF161E27)
private val KeyBgUtility = Color(0xFF11171F)
private val KeyBgChrome = Color(0xFF141A21)
private val KeyBgPressed = Color(0xFF223344)
private val KeyBorderNormal = Color(0xFF2B3948)
private val KeyBorderAlpha = Color(0xFF283442)
private val KeyBorderUtility = Color(0xFF263240)
private val KeyBorderChrome = Color(0xFF2C3947)
private val KeyBorderPressed = Color(0xFF7EE6CC)

@Immutable
internal data class MathPaletteMetrics(
    val topInsetDp: Dp,
    val bottomInsetDp: Dp,
    val bandGapDp: Dp,
    val band1HeightDp: Dp,
    val band2HeightDp: Dp,
    val previewHeightDp: Dp,
    val keyHeightDp: Dp,
    val visibleGridRows: Int,
    val gridHeightDp: Dp,
    val utilityHeightDp: Dp,
    val actionHeightDp: Dp,
    val topHorizontalDp: Dp,
    val catHorizontalDp: Dp,
    val gridHorizontalDp: Dp,
    val utilityHorizontalDp: Dp,
    val catPillMaxWidthDp: Dp,
    val abcMinWidthDp: Dp,
    val sendMinWidthDp: Dp,
    val actionMaxWidthDp: Dp,
    val actionGapDp: Dp,
    val actionHorizontalPaddingDp: Dp,
    val previewFontSp: Float,
)

@Immutable
internal data class AlphabetBoardMetrics(
    val topInsetDp: Dp,
    val bottomInsetDp: Dp,
    val rowGapDp: Dp,
    val band1HeightDp: Dp,
    val utilityHeightDp: Dp,
    val keyHeightDp: Dp,
    val actionHeightDp: Dp,
    val topHorizontalDp: Dp,
    val utilityHorizontalDp: Dp,
    val row1HorizontalDp: Dp,
    val row2HorizontalDp: Dp,
    val row3HorizontalDp: Dp,
    val actionMaxWidthDp: Dp,
    val sigmaWidthDp: Dp,
    val spaceMinWidthDp: Dp,
    val sendMinWidthDp: Dp,
    val sendMaxWidthDp: Dp,
    val actionGapDp: Dp,
    val compact: Boolean,
)

internal fun computeMathPaletteMetrics(
    metrics: WatchMetrics,
    hasEditWarning: Boolean = false,
): MathPaletteMetrics {
    val compact = metrics.compactChrome || metrics.heightDp < 230
    val isRound = metrics.isRound
    val topInsetDp = if (isRound) (if (compact) 13 else 16).dp else (if (compact) 6 else 8).dp
    val bottomInsetDp = if (isRound) (if (compact) 16 else 18).dp else (if (compact) 6 else 8).dp
    val bandGapDp = 2.dp
    val band1HeightDp = if (compact) 22.dp else 24.dp
    // Band 2 hosts either the category bar OR the compact category pill + scaled formula preview,
    // so height never shifts when entering or leaving math (F5) and complete grid rows fit cleanly.
    val band2HeightDp = if (compact) 24.dp else 28.dp
    val previewHeightDp = band2HeightDp
    val utilityHeightDp = if (compact) 22.dp else 26.dp
    val actionHeightDp = if (compact) 24.dp else 28.dp
    val editWarningExtra = if (hasEditWarning) 14f + bandGapDp.value else 0f
    val fixedHeight =
        topInsetDp.value +
            bottomInsetDp.value +
            band1HeightDp.value +
            band2HeightDp.value +
            utilityHeightDp.value +
            actionHeightDp.value +
            bandGapDp.value * 4f +
            editWarningExtra
    val remainingForGrid = (metrics.heightDp.toFloat() - fixedHeight).coerceAtLeast(48f)
    val visibleGridRows = if (remainingForGrid >= (if (hasEditWarning) 72f else 84f)) 3 else 2
    val keyHeightDp =
        floor((remainingForGrid / visibleGridRows.toFloat()).toDouble())
            .toInt()
            .coerceIn(24, 34)
            .dp
    val gridHeightDp = (keyHeightDp.value * visibleGridRows).dp
    val catPillMaxWidthDp = (minOf(metrics.widthDp, metrics.heightDp) * 0.33f).roundToInt().coerceIn(58, 82).dp
    val abcMinWidthDp = if (compact) 42.dp else 50.dp
    val sendMinWidthDp = if (compact) 50.dp else 62.dp
    val actionGapDp = if (compact) 4.dp else 6.dp
    val actionHorizontalPaddingDp = if (compact) 6.dp else 10.dp
    val previewFontSp = if (compact) 10.5f else 12f

    if (!isRound) {
        return MathPaletteMetrics(
            topInsetDp = topInsetDp,
            bottomInsetDp = bottomInsetDp,
            bandGapDp = bandGapDp,
            band1HeightDp = band1HeightDp,
            band2HeightDp = band2HeightDp,
            previewHeightDp = previewHeightDp,
            keyHeightDp = keyHeightDp,
            visibleGridRows = visibleGridRows,
            gridHeightDp = gridHeightDp,
            utilityHeightDp = utilityHeightDp,
            actionHeightDp = actionHeightDp,
            topHorizontalDp = 8.dp,
            catHorizontalDp = 8.dp,
            gridHorizontalDp = 8.dp,
            utilityHorizontalDp = 8.dp,
            catPillMaxWidthDp = catPillMaxWidthDp,
            abcMinWidthDp = abcMinWidthDp,
            sendMinWidthDp = sendMinWidthDp,
            actionMaxWidthDp = (metrics.widthDp - 16).coerceAtLeast(100).dp,
            actionGapDp = actionGapDp,
            actionHorizontalPaddingDp = actionHorizontalPaddingDp,
            previewFontSp = previewFontSp,
        )
    }

    val d = minOf(metrics.widthDp, metrics.heightDp).toFloat()

    fun bandInset(
        yFromEdge: Float,
        safety: Float,
        minInset: Float,
    ): Dp = ceil(((d - chordWidthDp(d, yFromEdge)) * 0.5f + safety).coerceAtLeast(minInset)).toInt().dp

    val band2Y = topInsetDp.value + band1HeightDp.value + bandGapDp.value
    val gridTopY = band2Y + band2HeightDp.value + bandGapDp.value
    val utilityYFromBottom = bottomInsetDp.value + actionHeightDp.value + bandGapDp.value
    val gridBottomYFromBottom = utilityYFromBottom + utilityHeightDp.value + bandGapDp.value
    val gridHorizontalDp =
        maxOf(
            bandInset(gridTopY, safety = 2f, minInset = 10f),
            bandInset(gridBottomYFromBottom, safety = 2f, minInset = 10f),
        )
    val bottomChord = chordWidthDp(d, bottomInsetDp.value)

    return MathPaletteMetrics(
        topInsetDp = topInsetDp,
        bottomInsetDp = bottomInsetDp,
        bandGapDp = bandGapDp,
        band1HeightDp = band1HeightDp,
        band2HeightDp = band2HeightDp,
        previewHeightDp = previewHeightDp,
        keyHeightDp = keyHeightDp,
        visibleGridRows = visibleGridRows,
        gridHeightDp = gridHeightDp,
        utilityHeightDp = utilityHeightDp,
        actionHeightDp = actionHeightDp,
        topHorizontalDp = bandInset(topInsetDp.value, safety = 2f, minInset = 12f),
        catHorizontalDp = bandInset(band2Y, safety = 2f, minInset = 12f),
        gridHorizontalDp = gridHorizontalDp,
        utilityHorizontalDp = bandInset(utilityYFromBottom, safety = 2f, minInset = 12f),
        catPillMaxWidthDp = catPillMaxWidthDp,
        abcMinWidthDp = abcMinWidthDp,
        sendMinWidthDp = sendMinWidthDp,
        actionMaxWidthDp =
            (bottomChord - 4f)
                .coerceAtLeast(abcMinWidthDp.value + sendMinWidthDp.value + actionGapDp.value)
                .toInt()
                .dp,
        actionGapDp = actionGapDp,
        actionHorizontalPaddingDp = actionHorizontalPaddingDp,
        previewFontSp = previewFontSp,
    )
}

internal fun computeAlphabetBoardMetrics(
    metrics: WatchMetrics,
    extraBandHeightDp: Dp = 0.dp,
): AlphabetBoardMetrics {
    val compact = metrics.compactChrome || metrics.heightDp < 230
    val isRound = metrics.isRound
    val topInsetDp = if (isRound) (if (compact) 14 else 16).dp else (if (compact) 6 else 8).dp
    val bottomInsetDp = if (isRound) (if (compact) 18 else 20).dp else (if (compact) 6 else 8).dp
    val rowGapDp = if (compact || extraBandHeightDp > 0.dp) 2.dp else 3.dp
    val band1HeightDp = if (compact) 24.dp else 28.dp
    val utilityHeightDp = if (compact) 22.dp else 26.dp
    val actionHeightDp = if (compact) 24.dp else 30.dp
    val fixedHeight =
        topInsetDp.value +
            bottomInsetDp.value +
            band1HeightDp.value +
            utilityHeightDp.value +
            actionHeightDp.value +
            rowGapDp.value * 5f +
            extraBandHeightDp.value
    val ultraCompact = metrics.heightDp <= 185
    val minKeyHeight = if (ultraCompact) 22 else 26
    val keyHeightDp =
        floor(((metrics.heightDp.toFloat() - fixedHeight) / 3f).toDouble())
            .toInt()
            .coerceIn(minKeyHeight, 35)
            .dp
    val sigmaWidthDp =
        when {
            ultraCompact -> 26.dp
            compact -> 28.dp
            else -> 34.dp
        }
    val spaceMinWidthDp =
        when {
            ultraCompact -> 30.dp
            compact -> 32.dp
            else -> 38.dp
        }
    val sendMinWidthDp =
        when {
            ultraCompact -> 40.dp
            compact -> 42.dp
            else -> 50.dp
        }
    val actionGapDp = if (ultraCompact) 3.dp else 4.dp

    if (!isRound) {
        val actionMaxWidthDp = (metrics.widthDp - 12).coerceAtLeast(108).dp
        val sendMaxWidthDp =
            (actionMaxWidthDp - sigmaWidthDp - spaceMinWidthDp - actionGapDp * 2)
                .coerceAtLeast(sendMinWidthDp)
        return AlphabetBoardMetrics(
            topInsetDp = topInsetDp,
            bottomInsetDp = bottomInsetDp,
            rowGapDp = rowGapDp,
            band1HeightDp = band1HeightDp,
            utilityHeightDp = utilityHeightDp,
            keyHeightDp = keyHeightDp,
            actionHeightDp = actionHeightDp,
            topHorizontalDp = 6.dp,
            utilityHorizontalDp = 6.dp,
            row1HorizontalDp = 4.dp,
            row2HorizontalDp = 6.dp,
            row3HorizontalDp = 6.dp,
            actionMaxWidthDp = actionMaxWidthDp,
            sigmaWidthDp = sigmaWidthDp,
            spaceMinWidthDp = spaceMinWidthDp,
            sendMinWidthDp = sendMinWidthDp,
            sendMaxWidthDp = sendMaxWidthDp,
            actionGapDp = actionGapDp,
            compact = compact,
        )
    }

    val d = minOf(metrics.widthDp, metrics.heightDp).toFloat()

    fun bandInset(
        yFromEdge: Float,
        safety: Float,
        minInset: Float,
    ): Dp = ceil(((d - chordWidthDp(d, yFromEdge)) * 0.5f + safety).coerceAtLeast(minInset)).toInt().dp

    val utilityY = topInsetDp.value + band1HeightDp.value + rowGapDp.value
    val row1Y = utilityY + utilityHeightDp.value + rowGapDp.value
    val row2Y = row1Y + keyHeightDp.value + rowGapDp.value
    val row3YFromBottom = bottomInsetDp.value + actionHeightDp.value + rowGapDp.value
    val bottomChord = chordWidthDp(d, bottomInsetDp.value)
    val actionMaxWidthDp =
        (bottomChord - 4f)
            .coerceAtLeast(
                sigmaWidthDp.value + spaceMinWidthDp.value + sendMinWidthDp.value + actionGapDp.value * 2f,
            ).toInt()
            .dp
    val sendMaxWidthDp =
        (actionMaxWidthDp - sigmaWidthDp - spaceMinWidthDp - actionGapDp * 2)
            .coerceAtLeast(sendMinWidthDp)

    return AlphabetBoardMetrics(
        topInsetDp = topInsetDp,
        bottomInsetDp = bottomInsetDp,
        rowGapDp = rowGapDp,
        band1HeightDp = band1HeightDp,
        utilityHeightDp = utilityHeightDp,
        keyHeightDp = keyHeightDp,
        actionHeightDp = actionHeightDp,
        topHorizontalDp = bandInset(topInsetDp.value, safety = 2f, minInset = 10f),
        utilityHorizontalDp = bandInset(utilityY, safety = 2f, minInset = 10f),
        row1HorizontalDp = bandInset(row1Y, safety = 1f, minInset = 4f),
        row2HorizontalDp = bandInset(row2Y, safety = 2f, minInset = 8f),
        row3HorizontalDp = bandInset(row3YFromBottom, safety = 2f, minInset = 8f),
        actionMaxWidthDp = actionMaxWidthDp,
        sigmaWidthDp = sigmaWidthDp,
        spaceMinWidthDp = spaceMinWidthDp,
        sendMinWidthDp = sendMinWidthDp,
        sendMaxWidthDp = sendMaxWidthDp,
        actionGapDp = actionGapDp,
        compact = compact,
    )
}

private fun centeredTextStyle(
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Medium,
    color: Color = Color.White,
): TextStyle =
    TextStyle(
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        textAlign = TextAlign.Center,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle =
            LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
    )

@Composable
private fun KeycapDensity(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val capped =
        remember(base.density, base.fontScale) {
            Density(density = base.density, fontScale = base.fontScale.coerceAtMost(1.15f))
        }
    CompositionLocalProvider(LocalDensity provides capped, content = content)
}

private data class PressedKeyPreview(
    val boundsInRoot: Rect,
    val primary: String,
    val secondary: String?,
    val showingSecondary: Boolean,
)

private data class MathPreviewState(
    val spanStart: Int,
    val latex: String,
    val drawable: Drawable,
)

private class ShiftHolder(
    var mode: ShiftMode = ShiftMode.OFF,
)

private class BoundsHolder(
    var rect: Rect = Rect.Zero,
)

private class CoordHolder(
    var origin: Offset = Offset.Zero,
    var size: IntSize = IntSize.Zero,
)

@Composable
internal fun MathPaletteScreen(
    value: TextFieldValue,
    canSend: Boolean,
    isEditing: Boolean,
    isBusy: Boolean,
    notice: String,
    undoStack: MathUndoStack,
    pageState: NiroBoardPageState,
    onPageStateChange: (NiroBoardPageState) -> Unit,
    onTransformField: (
        recordUndo: Boolean,
        transform: (TextFieldValue) -> TextFieldValue,
    ) -> Pair<TextFieldValue, TextFieldValue>?,
    onSwitchToSystemKeyboard: () -> Unit,
    onSend: () -> Unit,
    onDismissNotice: () -> Unit = {},
    mruIds: List<String> = emptyList(),
    onRecordMru: (String) -> Unit = {},
    onVoiceInput: (() -> Unit)? = null,
    editTruncateCount: Int = 0,
) {
    val metrics = rememberWatchMetrics()
    val hasEditTruncateWarning = isEditing && editTruncateCount > 0
    val paletteMetrics =
        remember(metrics, hasEditTruncateWarning) {
            computeMathPaletteMetrics(metrics, hasEditWarning = hasEditTruncateWarning)
        }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDraftReview by remember { mutableStateOf(false) }
    var shiftMode by remember { mutableStateOf(ShiftMode.OFF) }
    val shiftHolder = remember { ShiftHolder(ShiftMode.OFF) }
    var lastSpaceTapMs by remember { mutableLongStateOf(0L) }
    var lastShiftTapMs by remember { mutableLongStateOf(0L) }
    val gridState = rememberLazyListState()

    val currentValue by rememberUpdatedState(value)
    val currentPageState by rememberUpdatedState(pageState)
    val currentNotice by rememberUpdatedState(notice)

    val activeMathCategory =
        when (val p = pageState.page) {
            is NiroBoardPage.Math -> p.category
            NiroBoardPage.Alphabet -> pageState.lastMathCategory
        }

    LaunchedEffect(activeMathCategory) { gridState.scrollToItem(0) }
    LaunchedEffect(pageState.page) {
        if (pageState.page is NiroBoardPage.Alphabet) showCategoryPicker = false
    }
    LaunchedEffect(value.text.isEmpty()) {
        if (value.text.isEmpty()) {
            showDraftReview = false
            shiftHolder.mode = ShiftMode.OFF
            shiftMode = ShiftMode.OFF
            lastShiftTapMs = 0L
        }
    }
    BackHandler(pageState.page is NiroBoardPage.Alphabet && pageState.punctuationLayer) {
        lastSpaceTapMs = 0L
        onPageStateChange(NiroBoardController.reducePage(currentPageState, NiroBoardEvent.TogglePunctuation))
    }
    BackHandler(showCategoryPicker) { showCategoryPicker = false }
    BackHandler(showDraftReview) {
        lastSpaceTapMs = 0L
        showDraftReview = false
    }

    val caret = value.selection.min.coerceIn(0, value.text.length)
    val inMathMode = remember(value.text, caret) { MathPaletteEditor.isInsideMath(value.text, caret) }
    val activeLatex = remember(value.text, caret) { MathPaletteEditor.activeMathSpan(value.text, caret) }
    val activeSpanStart =
        remember(value.text, caret) {
            MathSpanScanner.findActiveSpan(value.text, caret, editingMode = true)?.outerStart
                ?: MathSpanScanner
                    .scanSpans(value.text, editingCaret = caret)
                    .firstOrNull { caret in it.innerStart..it.innerEnd }
                    ?.outerStart
        }
    val activeEnv =
        remember(value.text, value.selection) {
            MathPaletteEditor.activeMathEnv(value.text, value.selection)
        }
    val macroMatch =
        remember(value.text, value.selection) {
            LatexMacroIndex.activeLatexMacroPrefix(value.text, value.selection)
        }
    if (!showDraftReview && pageState.page is NiroBoardPage.Math && !showCategoryPicker && macroMatch == null) {
        BindSimpleRotaryScroll(gridState)
    }
    val previewPx = with(density) { paletteMetrics.previewFontSp.sp.toPx() }
    var previewState by remember { mutableStateOf<MathPreviewState?>(null) }
    LaunchedEffect(activeSpanStart, activeLatex, previewPx) {
        if (activeLatex == null || activeSpanStart == null) {
            previewState = null
        } else {
            val currentPreview = previewState
            if (currentPreview != null && currentPreview.spanStart != activeSpanStart) {
                previewState = null
            }
            val rendered = NativeMathRenderer.renderPreview(activeLatex, previewPx)
            if (rendered != null) {
                previewState = MathPreviewState(activeSpanStart, activeLatex, rendered)
            } else if (previewState?.spanStart != activeSpanStart) {
                previewState = null
            }
        }
    }

    val shownPreview = previewState?.takeIf { it.spanStart == activeSpanStart }
    val showAlphaMathPreviewBadge =
        inMathMode &&
            activeLatex != null &&
            shownPreview != null &&
            macroMatch == null &&
            metrics.heightDp >= 200
    val alphaGapDp = if (metrics.compactChrome || metrics.heightDp < 230) 2.dp else 3.dp
    val alphaEditWarningHeightDp = 14.dp
    val alphaPreviewBadgeHeightDp = if (metrics.compactChrome || metrics.heightDp < 230) 16.dp else 18.dp
    val alphaExtraBandDp =
        (if (hasEditTruncateWarning) alphaEditWarningHeightDp + 2.dp else 0.dp) +
            (if (showAlphaMathPreviewBadge) alphaPreviewBadgeHeightDp + alphaGapDp else 0.dp)
    val alphabetMetrics =
        remember(metrics, alphaExtraBandDp) {
            computeAlphabetBoardMetrics(metrics, extraBandHeightDp = alphaExtraBandDp)
        }

    fun applyTransform(
        undoKind: UndoEditKind?,
        emitHaptic: Boolean = true,
        eventFactory: ((before: TextFieldValue, after: TextFieldValue) -> NiroBoardEvent)? = null,
        transform: (TextFieldValue) -> TextFieldValue,
    ): Boolean {
        if (isBusy) return false
        lastSpaceTapMs = 0L
        lastShiftTapMs = 0L
        val (before, after) = onTransformField(false, transform) ?: return false
        if (currentNotice.isNotEmpty()) onDismissNotice()
        if (after != before) {
            if (undoKind != null) {
                undoStack.pushEdit(before, undoKind, SystemClock.uptimeMillis())
            }
            if (eventFactory != null) {
                onPageStateChange(NiroBoardController.reducePage(currentPageState, eventFactory(before, after)))
            }
            if (emitHaptic) {
                NiroBoardHaptics.tap(haptics)
            }
            return true
        }
        return false
    }

    fun applyRawWithShorthand(
        usedShift: ShiftMode,
        isLetter: Boolean,
        rawText: String,
        switchToAlphabetAfter: Boolean = false,
        emitHaptic: Boolean = true,
    ): Boolean {
        if (isBusy) return false
        lastSpaceTapMs = 0L
        lastShiftTapMs = 0L
        var capturedOutcome: ShorthandOutcome? = null
        var insertedString = rawText
        val pair =
            onTransformField(false) { cur ->
                val curCaret = cur.selection.min.coerceIn(0, cur.text.length)
                val token =
                    if (isLetter && rawText.length == 1) {
                        val eff = NiroBoardController.effectiveShiftForDisplay(usedShift, cur.text, curCaret)
                        NiroBoardController.applyShift(rawText[0], eff).toString()
                    } else {
                        rawText
                    }
                insertedString = token
                val outcome = MathPaletteEditor.insertRawWithShorthand(cur, token)
                capturedOutcome = outcome
                outcome.result
            } ?: return false
        val (before, after) = pair
        if (currentNotice.isNotEmpty()) onDismissNotice()
        if (after != before) {
            val now = SystemClock.uptimeMillis()
            val outcome = capturedOutcome
            if (outcome is ShorthandOutcome.Expanded) {
                undoStack.applyShorthand(before, outcome, now)
            } else {
                undoStack.pushEdit(before, UndoEditKind.TYPING, now)
            }
            val reduced =
                NiroBoardController.reducePage(
                    currentPageState,
                    NiroBoardEvent.AlphabetTextInserted(
                        inserted = insertedString,
                        beforeText = before.text,
                        beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                        afterText = after.text,
                        afterCaret = after.selection.min.coerceIn(0, after.text.length),
                    ),
                )
            val afterCaret = after.selection.min.coerceIn(0, after.text.length)
            val finalState =
                if (switchToAlphabetAfter && reduced.page is NiroBoardPage.Math) {
                    NiroBoardController.reducePage(
                        reduced,
                        NiroBoardEvent.ManualToAlphabet(after.text, afterCaret),
                    )
                } else {
                    reduced
                }
            onPageStateChange(finalState)
            if (emitHaptic) {
                NiroBoardHaptics.tap(haptics)
            }
            return true
        }
        return false
    }

    fun performBackspace(
        recordUndo: Boolean,
        fromContinuousGesture: Boolean = false,
    ) {
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        val changed =
            applyTransform(
                undoKind = if (recordUndo) UndoEditKind.DELETE else null,
                emitHaptic = !fromContinuousGesture,
                eventFactory = { before, after ->
                    NiroBoardEvent.Deleted(
                        beforeText = before.text,
                        beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                        afterText = after.text,
                        afterCaret = after.selection.min.coerceIn(0, after.text.length),
                        fromContinuousGesture = fromContinuousGesture,
                    )
                },
            ) { cur -> MathPaletteEditor.backspaceSmartPair(cur) }
        if (fromContinuousGesture && changed) NiroBoardHaptics.repeatStep(haptics)
    }

    fun performWordDelete(
        recordUndo: Boolean = false,
        fromContinuousGesture: Boolean = true,
    ) {
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        val changed =
            applyTransform(
                undoKind = if (recordUndo) UndoEditKind.DELETE else null,
                emitHaptic = false,
                eventFactory = { before, after ->
                    NiroBoardEvent.Deleted(
                        beforeText = before.text,
                        beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                        afterText = after.text,
                        afterCaret = after.selection.min.coerceIn(0, after.text.length),
                        fromContinuousGesture = fromContinuousGesture,
                    )
                },
            ) { cur -> MathPaletteEditor.deleteWordBackward(cur) }
        if (changed) NiroBoardHaptics.repeatStep(haptics)
    }

    fun backspaceRepeatStep(repeatIndex: Int): Long {
        if (repeatIndex == 0) {
            performBackspace(recordUndo = true, fromContinuousGesture = true)
            return 65L
        }
        if (repeatIndex in 1..5) {
            performBackspace(recordUndo = false, fromContinuousGesture = true)
            return 65L
        }
        val cur = currentValue
        val curCaret = cur.selection.min.coerceIn(0, cur.text.length)
        return if (!MathPaletteEditor.isInsideMath(cur.text, curCaret)) {
            performWordDelete(recordUndo = false, fromContinuousGesture = true)
            140L
        } else {
            performBackspace(recordUndo = false, fromContinuousGesture = true)
            65L
        }
    }

    fun moveCaretStep(
        delta: Int,
        fromContinuousGesture: Boolean = false,
        wordJump: Boolean = false,
    ) {
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        val changed =
            applyTransform(
                undoKind = null,
                emitHaptic = !fromContinuousGesture,
                eventFactory = { _, after ->
                    NiroBoardEvent.CaretMoved(
                        text = after.text,
                        caret = after.selection.min.coerceIn(0, after.text.length),
                        fromContinuousGesture = fromContinuousGesture,
                    )
                },
            ) { cur ->
                when {
                    wordJump && delta < 0 -> moveWordLeft(cur)
                    wordJump && delta > 0 -> moveWordRight(cur)
                    else -> MathPaletteEditor.moveCaret(cur, delta)
                }
            }
        if (fromContinuousGesture && changed) {
            NiroBoardHaptics.repeatStep(haptics)
        }
    }

    fun arrowRepeatStep(
        dir: Int,
        repeatIndex: Int,
    ): Long =
        if (repeatIndex < 4) {
            moveCaretStep(dir, fromContinuousGesture = true, wordJump = false)
            65L
        } else {
            moveCaretStep(dir, fromContinuousGesture = true, wordJump = true)
            130L
        }

    fun beginDeferredPageSwitch() {
        onPageStateChange(
            NiroBoardController.reducePage(currentPageState, NiroBoardEvent.BeginDeferredPageSwitch),
        )
    }

    fun settleDeferredPageSwitch() {
        val latest = currentValue
        val latestCaret = latest.selection.min.coerceIn(0, latest.text.length)
        onPageStateChange(
            NiroBoardController.reducePage(
                currentPageState,
                NiroBoardEvent.SettleDeferredPageSwitch(latest.text, latestCaret),
            ),
        )
    }

    fun stepCategory(delta: Int) {
        val all = MathCategory.entries
        val idx = (all.indexOf(activeMathCategory) + delta).mod(all.size)
        onPageStateChange(
            NiroBoardController.reducePage(currentPageState, NiroBoardEvent.SelectCategory(all[idx])),
        )
        showCategoryPicker = false
        NiroBoardHaptics.tap(haptics)
    }

    fun performUndo() {
        if (isBusy) return
        lastSpaceTapMs = 0L
        lastShiftTapMs = 0L
        val restored = undoStack.undo(currentValue) ?: return
        val (before, applied) = onTransformField(false) { restored } ?: return
        if (currentNotice.isNotEmpty()) onDismissNotice()
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        onPageStateChange(
            NiroBoardController.reducePage(
                currentPageState,
                NiroBoardEvent.Deleted(
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = applied.text,
                    afterCaret = applied.selection.min.coerceIn(0, applied.text.length),
                ),
            ),
        )
        if (applied != before) {
            NiroBoardHaptics.tap(haptics)
        }
    }

    fun performRedo() {
        if (isBusy) return
        lastSpaceTapMs = 0L
        lastShiftTapMs = 0L
        val restored = undoStack.redo(currentValue) ?: return
        val (before, applied) = onTransformField(false) { restored } ?: return
        if (currentNotice.isNotEmpty()) onDismissNotice()
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        onPageStateChange(
            NiroBoardController.reducePage(
                currentPageState,
                NiroBoardEvent.Deleted(
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = applied.text,
                    afterCaret = applied.selection.min.coerceIn(0, applied.text.length),
                ),
            ),
        )
        if (applied != before) {
            NiroBoardHaptics.secondary(haptics)
        }
    }

    fun insertMacroCompletion(entry: LatexMacroEntry) {
        applyTransform(
            undoKind = UndoEditKind.MACRO,
            eventFactory = { before, after ->
                NiroBoardEvent.MacroCompleted(
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = after.text,
                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                )
            },
        ) { cur ->
            LatexMacroIndex.applyLatexMacroCompletion(cur.text, cur.selection, entry).toTextFieldValue()
        }
        MathPalette.allKeysWithSecondaries
            .firstOrNull { !it.isRaw && it.insert == entry.insert }
            ?.let { onRecordMru(it.id) }
    }

    fun insertEnvCell() {
        applyTransform(undoKind = UndoEditKind.MACRO) { cur ->
            MathPaletteEditor.insertEnvCell(cur)
        }
    }

    fun insertEnvRow(emitHaptic: Boolean = true) {
        applyTransform(undoKind = UndoEditKind.MACRO, emitHaptic = emitHaptic) { cur ->
            MathPaletteEditor.insertEnvRow(cur)
        }
    }

    fun insertNewline(emitHaptic: Boolean = true) {
        val usedShift = shiftHolder.mode
        applyTransform(
            undoKind = UndoEditKind.NEWLINE,
            emitHaptic = emitHaptic,
            eventFactory = { before, after ->
                NiroBoardEvent.AlphabetTextInserted(
                    inserted = "\n",
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = after.text,
                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                )
            },
        ) { cur -> MathPaletteEditor.insertNewline(cur) }
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(usedShift)
        shiftMode = shiftHolder.mode
    }

    fun insertCodeFenceAction(emitHaptic: Boolean = true) {
        val usedShift = shiftHolder.mode
        applyTransform(
            undoKind = UndoEditKind.MACRO,
            emitHaptic = emitHaptic,
            eventFactory = { before, after ->
                NiroBoardEvent.AlphabetTextInserted(
                    inserted = "```",
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = after.text,
                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                )
            },
        ) { cur -> MathPaletteEditor.insertCodeFence(cur) }
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(usedShift)
        shiftMode = shiftHolder.mode
    }

    fun toggleMathModeTap() {
        applyTransform(
            undoKind = UndoEditKind.MACRO,
            eventFactory = { _, after ->
                NiroBoardEvent.DelimToggled(
                    after.text,
                    after.selection.min.coerceIn(0, after.text.length),
                )
            },
        ) { cur -> MathPaletteEditor.toggleMathDelimiters(cur) }
    }

    fun toggleMathModeLongPress() {
        val cur = currentValue
        val curCaret = cur.selection.min.coerceIn(0, cur.text.length)
        if (MathPaletteEditor.isInsideMath(cur.text, curCaret)) {
            val changed =
                applyRawWithShorthand(
                    usedShift = shiftHolder.mode,
                    isLetter = false,
                    rawText = "\\",
                    switchToAlphabetAfter = currentPageState.page is NiroBoardPage.Math,
                    emitHaptic = false,
                )
            if (changed) NiroBoardHaptics.secondary(haptics)
        } else {
            val changed =
                applyTransform(
                    undoKind = UndoEditKind.MACRO,
                    emitHaptic = false,
                    eventFactory = { _, after ->
                        NiroBoardEvent.DelimToggled(
                            after.text,
                            after.selection.min.coerceIn(0, after.text.length),
                        )
                    },
                ) { v ->
                    val start = v.selection.min.coerceIn(0, v.text.length)
                    val end = v.selection.max.coerceIn(start, v.text.length)
                    val leadSpace = if (start > 0 && v.text[start - 1] == '$') " " else ""
                    val trailSpace =
                        if (end < v.text.length &&
                            (v.text[end] == '$' || v.text[end].isDigit())
                        ) {
                            " "
                        } else {
                            ""
                        }
                    val updated = v.text.take(start) + leadSpace + "$$$$" + trailSpace + v.text.substring(end)
                    TextFieldValue(updated, TextRange(start + leadSpace.length + 2))
                }
            if (changed) NiroBoardHaptics.secondary(haptics)
        }
    }

    fun jumpNextSlotOrEnvRow(longPress: Boolean) {
        if (longPress) {
            val cur = currentValue
            if (MathPaletteEditor.activeMathEnv(cur.text, cur.selection) != null) {
                insertEnvRow(emitHaptic = false)
            } else {
                insertNewline(emitHaptic = false)
            }
            NiroBoardHaptics.secondary(haptics)
        } else {
            shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
            shiftMode = shiftHolder.mode
            applyTransform(
                undoKind = null,
                eventFactory = { before, after ->
                    NiroBoardEvent.SlotJumped(
                        beforeText = before.text,
                        beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                        afterText = after.text,
                        afterCaret = after.selection.min.coerceIn(0, after.text.length),
                    )
                },
            ) { cur -> MathPaletteEditor.jumpNextSlot(cur) }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("niroboard_root"),
    ) {
        if (showDraftReview) {
            DraftReviewOverlay(
                watchMetrics = metrics,
                paletteMetrics = paletteMetrics,
                draftText = value.text,
                caret = caret,
                notice = notice,
                canSend = canSend,
                isEditing = isEditing,
                editTruncateCount = editTruncateCount,
                isBusy = isBusy,
                onDismissNotice = onDismissNotice,
                onMoveCaret = { targetOffset ->
                    applyTransform(
                        undoKind = null,
                        emitHaptic = false,
                        eventFactory = { _, after ->
                            NiroBoardEvent.CaretMoved(
                                text = after.text,
                                caret = after.selection.min.coerceIn(0, after.text.length),
                            )
                        },
                    ) { cur ->
                        TextFieldValue(cur.text, TextRange(targetOffset.coerceIn(0, cur.text.length)))
                    }
                },
                onEdit = {
                    lastSpaceTapMs = 0L
                    showDraftReview = false
                },
                onClear = {
                    lastSpaceTapMs = 0L
                    shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
                    shiftMode = shiftHolder.mode
                    applyTransform(
                        undoKind = UndoEditKind.DELETE,
                        emitHaptic = false,
                        eventFactory = { before, after ->
                            NiroBoardEvent.Deleted(
                                beforeText = before.text,
                                beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                afterText = after.text,
                                afterCaret = after.selection.min.coerceIn(0, after.text.length),
                            )
                        },
                    ) { TextFieldValue("", TextRange(0)) }
                    showDraftReview = false
                },
                onSend = onSend,
            )
        } else if (pageState.page is NiroBoardPage.Alphabet) {
            val effectiveShift = NiroBoardController.effectiveShiftForDisplay(shiftMode, value.text, caret)
            KeycapDensity {
                AlphabetBoardView(
                    watchMetrics = metrics,
                    metrics = alphabetMetrics,
                    rawDensity = density,
                    draftText = value.text,
                    draftCaret = caret,
                    notice = notice,
                    inMathMode = inMathMode,
                    activeEnv = activeEnv,
                    macroMatch = macroMatch,
                    activeLatex = activeLatex,
                    activeSpanStart = activeSpanStart,
                    previewState = previewState,
                    showMathPreviewBadge = showAlphaMathPreviewBadge,
                    mathPreviewBadgeHeightDp = alphaPreviewBadgeHeightDp,
                    punctuationLayer = pageState.punctuationLayer,
                    effectiveShift = effectiveShift,
                    lockedShift = shiftMode == ShiftMode.LOCKED,
                    canUndo = undoStack.canUndo && !isBusy,
                    canRedo = undoStack.canRedo && !isBusy,
                    canSend = canSend,
                    isEditing = isEditing,
                    editTruncateCount = editTruncateCount,
                    isBusy = isBusy,
                    onLetterPress = { letter ->
                        val usedShift = shiftHolder.mode
                        applyRawWithShorthand(
                            usedShift = usedShift,
                            isLetter = true,
                            rawText = letter.toString(),
                        )
                        shiftHolder.mode = NiroBoardController.nextShiftAfterLetter(usedShift)
                        shiftMode = shiftHolder.mode
                    },
                    onRawPress = { inserted, emitHaptic ->
                        val usedShift = shiftHolder.mode
                        when {
                            inserted == "\n" -> {
                                insertNewline(emitHaptic = emitHaptic)
                            }

                            inserted == "```" -> {
                                insertCodeFenceAction(emitHaptic = emitHaptic)
                            }

                            inserted.length == 1 &&
                                inserted[0] in charArrayOf('(', '[', '{', '"', '`', ')', ']', '}') -> {
                                applyTransform(
                                    undoKind = UndoEditKind.TYPING,
                                    emitHaptic = emitHaptic,
                                    eventFactory = { before, after ->
                                        NiroBoardEvent.AlphabetTextInserted(
                                            inserted = inserted,
                                            beforeText = before.text,
                                            beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                            afterText = after.text,
                                            afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                        )
                                    },
                                ) { cur -> MathPaletteEditor.insertSmartPair(cur, inserted[0]) }
                            }

                            inserted in setOf(".", ",", "?", "!", ":", ";") -> {
                                val cur = currentValue
                                val curCaret = cur.selection.min.coerceIn(0, cur.text.length)
                                if (MathPaletteEditor.isInsideMath(cur.text, curCaret)) {
                                    applyRawWithShorthand(
                                        usedShift = usedShift,
                                        isLetter = false,
                                        rawText = inserted,
                                        emitHaptic = emitHaptic,
                                    )
                                } else {
                                    applyTransform(
                                        undoKind = UndoEditKind.TYPING,
                                        emitHaptic = emitHaptic,
                                        eventFactory = { before, after ->
                                            NiroBoardEvent.AlphabetTextInserted(
                                                inserted = inserted,
                                                beforeText = before.text,
                                                beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                                afterText = after.text,
                                                afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                            )
                                        },
                                    ) { v -> MathPaletteEditor.insertSmartPunctuation(v, inserted) }
                                }
                            }

                            else -> {
                                applyRawWithShorthand(
                                    usedShift = usedShift,
                                    isLetter = false,
                                    rawText = inserted,
                                    emitHaptic = emitHaptic,
                                )
                            }
                        }
                        if (inserted.length == 1 && inserted[0].isLetter()) {
                            shiftHolder.mode = NiroBoardController.nextShiftAfterLetter(usedShift)
                        } else {
                            shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(usedShift)
                        }
                        shiftMode = shiftHolder.mode
                    },
                    onSpacePress = {
                        val now = SystemClock.uptimeMillis()
                        val withinWindow = lastSpaceTapMs != 0L && (now - lastSpaceTapMs) <= 450L
                        val usedShift = shiftHolder.mode
                        var converted = false
                        applyTransform(
                            undoKind = UndoEditKind.WHITESPACE,
                            eventFactory = { before, after ->
                                NiroBoardEvent.AlphabetTextInserted(
                                    inserted = if (converted) ". " else " ",
                                    beforeText = before.text,
                                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                    afterText = after.text,
                                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur ->
                            val (next, didConvert) = MathPaletteEditor.insertSpaceOrPeriod(cur, withinWindow)
                            converted = didConvert
                            next
                        }
                        lastSpaceTapMs = if (converted) 0L else now
                        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(usedShift)
                        shiftMode = shiftHolder.mode
                    },
                    onNewlinePress = ::insertNewline,
                    onScrubCaret = { delta ->
                        moveCaretStep(delta, fromContinuousGesture = true, wordJump = false)
                    },
                    onRotaryScrubCaret = { delta ->
                        moveCaretStep(delta, fromContinuousGesture = false, wordJump = false)
                    },
                    onScrubStart = ::beginDeferredPageSwitch,
                    onScrubEnd = ::settleDeferredPageSwitch,
                    onToggleShift = { lock ->
                        lastSpaceTapMs = 0L
                        val now = SystemClock.uptimeMillis()
                        val isDoubleTap =
                            !lock &&
                                shiftHolder.mode != ShiftMode.LOCKED &&
                                lastShiftTapMs != 0L &&
                                (now - lastShiftTapMs) <= 360L
                        val effectiveLock = lock || isDoubleTap
                        lastShiftTapMs = if (effectiveLock) 0L else now
                        val latest = currentValue
                        val latestCaret = latest.selection.min.coerceIn(0, latest.text.length)
                        val curEffective =
                            NiroBoardController.effectiveShiftForDisplay(shiftHolder.mode, latest.text, latestCaret)
                        shiftHolder.mode =
                            NiroBoardController.toggleShift(shiftHolder.mode, curEffective, effectiveLock)
                        shiftMode = shiftHolder.mode
                        if (effectiveLock) {
                            NiroBoardHaptics.toggleLock(haptics)
                        } else {
                            NiroBoardHaptics.tap(haptics)
                        }
                    },
                    onMoveCaret = { delta -> moveCaretStep(delta) },
                    onRepeatCaretStep = ::arrowRepeatStep,
                    onRepeatGestureStart = ::beginDeferredPageSwitch,
                    onRepeatGestureEnd = ::settleDeferredPageSwitch,
                    onBackspace = { performBackspace(recordUndo = true) },
                    onRepeatBackspaceStep = ::backspaceRepeatStep,
                    onSwipeLeftBackspace = { performWordDelete(recordUndo = true, fromContinuousGesture = false) },
                    onUndo = ::performUndo,
                    onRedo = ::performRedo,
                    onTogglePunctuation = {
                        lastSpaceTapMs = 0L
                        onPageStateChange(
                            NiroBoardController.reducePage(currentPageState, NiroBoardEvent.TogglePunctuation),
                        )
                        NiroBoardHaptics.tap(haptics)
                    },
                    onToggleMath = ::toggleMathModeTap,
                    onToggleMathLongPress = ::toggleMathModeLongPress,
                    onSelectMacro = ::insertMacroCompletion,
                    onInsertEnvCell = ::insertEnvCell,
                    onInsertEnvRow = { insertEnvRow(emitHaptic = true) },
                    onInsertCodeFence = { insertCodeFenceAction(emitHaptic = true) },
                    onOpenMathPage = {
                        lastSpaceTapMs = 0L
                        showCategoryPicker = false
                        val latest = currentValue
                        val latestCaret = latest.selection.min.coerceIn(0, latest.text.length)
                        onPageStateChange(
                            NiroBoardController.reducePage(
                                currentPageState,
                                NiroBoardEvent.ManualToMath(latest.text, latestCaret),
                            ),
                        )
                        NiroBoardHaptics.tap(haptics)
                    },
                    onOpenMathPicker = {
                        lastSpaceTapMs = 0L
                        val latest = currentValue
                        val latestCaret = latest.selection.min.coerceIn(0, latest.text.length)
                        onPageStateChange(
                            NiroBoardController.reducePage(
                                currentPageState,
                                NiroBoardEvent.ManualToMath(latest.text, latestCaret),
                            ),
                        )
                        showCategoryPicker = true
                        NiroBoardHaptics.secondary(haptics)
                    },
                    onMathSecondaryPress = { key, emitHaptic ->
                        val usedShift = shiftHolder.mode
                        var capturedOutcome: ShorthandOutcome? = null
                        val pair =
                            if (isBusy) {
                                null
                            } else {
                                lastSpaceTapMs = 0L
                                lastShiftTapMs = 0L
                                onTransformField(false) { cur ->
                                    val outcome = MathPaletteEditor.insertMathKeyWithSmart(cur, key)
                                    capturedOutcome = outcome
                                    outcome.result
                                }
                            }
                        if (pair != null) {
                            val (before, after) = pair
                            if (currentNotice.isNotEmpty()) onDismissNotice()
                            if (after != before) {
                                val now = SystemClock.uptimeMillis()
                                val outcome = capturedOutcome
                                if (outcome is ShorthandOutcome.Expanded) {
                                    undoStack.applyShorthand(before, outcome, now)
                                } else {
                                    undoStack.pushEdit(before, UndoEditKind.MACRO, now)
                                }
                                onPageStateChange(
                                    NiroBoardController.reducePage(
                                        currentPageState,
                                        NiroBoardEvent.AlphabetTextInserted(
                                            inserted = key.insert,
                                            beforeText = before.text,
                                            beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                            afterText = after.text,
                                            afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                        ),
                                    ),
                                )
                                if (emitHaptic) {
                                    NiroBoardHaptics.tap(haptics)
                                }
                            }
                        }
                        onRecordMru(key.id)
                        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(usedShift)
                        shiftMode = shiftHolder.mode
                    },
                    onJumpNextSlot = { jumpNextSlotOrEnvRow(longPress = false) },
                    onJumpNextSlotLongPress = { jumpNextSlotOrEnvRow(longPress = true) },
                    onVoiceInput =
                        onVoiceInput?.let { callback ->
                            {
                                if (!isBusy) {
                                    NiroBoardHaptics.tap(haptics)
                                    callback()
                                }
                            }
                        },
                    onSwitchToSystemKeyboard = onSwitchToSystemKeyboard,
                    onReviewDraft = {
                        if (currentValue.text.isNotEmpty() && currentNotice.isEmpty()) {
                            lastSpaceTapMs = 0L
                            showDraftReview = true
                            NiroBoardHaptics.tap(haptics)
                        }
                    },
                    onDismissNotice = onDismissNotice,
                    onSend = onSend,
                )
            }
        } else {
            // Math Symbols Page
            val topInset = paletteMetrics.topInsetDp
            val bottomInset = paletteMetrics.bottomInsetDp
            val topHorizontal = paletteMetrics.topHorizontalDp
            val catHorizontal = paletteMetrics.catHorizontalDp
            val gridHorizontal = paletteMetrics.gridHorizontalDp
            val utilityHorizontal = paletteMetrics.utilityHorizontalDp

            val columns =
                when (activeMathCategory) {
                    MathCategory.KEYPAD -> 5
                    MathCategory.STRUCTURES, MathCategory.FUNCTIONS -> 3
                    else -> 4
                }
            val rows =
                remember(activeMathCategory, columns) {
                    MathPalette.keysByCategory[activeMathCategory].orEmpty().chunked(columns)
                }
            val previewScrollState = rememberScrollState()
            var mathPressedPreview by remember { mutableStateOf<PressedKeyPreview?>(null) }
            val mathRootCoords = remember { CoordHolder() }
            LaunchedEffect(activeMathCategory, showCategoryPicker) { mathPressedPreview = null }
            DisposableEffect(Unit) { onDispose { mathPressedPreview = null } }

            fun insertMathKey(
                key: MathKey,
                emitHaptic: Boolean = true,
            ) {
                if (isBusy) return
                lastSpaceTapMs = 0L
                lastShiftTapMs = 0L
                var capturedOutcome: ShorthandOutcome? = null
                val pair =
                    onTransformField(false) { cur ->
                        val outcome = MathPaletteEditor.insertMathKeyWithSmart(cur, key)
                        capturedOutcome = outcome
                        outcome.result
                    } ?: return
                val (before, after) = pair
                if (currentNotice.isNotEmpty()) onDismissNotice()
                if (after != before) {
                    val now = SystemClock.uptimeMillis()
                    val outcome = capturedOutcome
                    if (outcome is ShorthandOutcome.Expanded) {
                        undoStack.applyShorthand(before, outcome, now)
                    } else {
                        undoStack.pushEdit(before, UndoEditKind.MACRO, now)
                    }
                    val bCaret = before.selection.min.coerceIn(0, before.text.length)
                    val aCaret = after.selection.min.coerceIn(0, after.text.length)
                    onPageStateChange(
                        NiroBoardController.reducePage(
                            currentPageState,
                            NiroBoardEvent.MathKeyInserted(
                                key = key,
                                beforeText = before.text,
                                beforeCaret = bCaret,
                                afterText = after.text,
                                afterCaret = aCaret,
                            ),
                        ),
                    )
                    if (emitHaptic) {
                        NiroBoardHaptics.tap(haptics)
                    }
                }
                onRecordMru(key.id)
            }

            KeycapDensity {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                mathRootCoords.origin = coords.positionInRoot()
                                mathRootCoords.size = coords.size
                            },
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(top = topInset, bottom = bottomInset),
                        verticalArrangement = Arrangement.spacedBy(paletteMetrics.bandGapDp),
                    ) {
                        // Band 1: Mode/delimiter toggle + windowed cursor draft (or error notice) + Voice + Gboard fallback
                        val band1Horizontal =
                            if (onVoiceInput != null) {
                                (topHorizontal - 5.dp).coerceAtLeast(22.dp)
                            } else {
                                topHorizontal
                            }
                        val band1IconSize =
                            if (onVoiceInput != null) {
                                (paletteMetrics.band1HeightDp - 2.dp).coerceAtLeast(22.dp)
                            } else {
                                paletteMetrics.band1HeightDp
                            }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = band1Horizontal),
                            horizontalArrangement = Arrangement.spacedBy(if (onVoiceInput != null) 2.5.dp else 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val toggleDesc = stringResource(R.string.chat_math_toggle_delim)
                            val modeStateDesc =
                                stringResource(
                                    if (inMathMode) {
                                        R.string.chat_math_mode_tex_state
                                    } else {
                                        R.string.chat_math_mode_sym_state
                                    },
                                )
                            val modeInteraction = remember { MutableInteractionSource() }
                            val modePressed by modeInteraction.collectIsPressedAsState()
                            val modeShape = RoundedCornerShape(paletteMetrics.band1HeightDp / 2)
                            Box(
                                modifier =
                                    Modifier
                                        .testTag("niroboard_mode")
                                        .height(paletteMetrics.band1HeightDp)
                                        .clip(modeShape)
                                        .background(
                                            when {
                                                inMathMode && modePressed -> Color(0xFF174D46)
                                                modePressed -> KeyBgPressed
                                                inMathMode -> Color(0xFF0E3A34)
                                                else -> KeyBgChrome
                                            },
                                        ).border(
                                            1.dp,
                                            if (inMathMode || modePressed) KeyBorderPressed else KeyBorderChrome,
                                            modeShape,
                                        ).combinedClickable(
                                            enabled = !isBusy,
                                            interactionSource = modeInteraction,
                                            indication = null,
                                            role = Role.Button,
                                            onClick = ::toggleMathModeTap,
                                            onLongClick = ::toggleMathModeLongPress,
                                        ).semantics {
                                            contentDescription = toggleDesc
                                            stateDescription = modeStateDesc
                                        }.padding(
                                            horizontal =
                                                when {
                                                    onVoiceInput != null -> 4.dp
                                                    metrics.compactChrome -> 6.dp
                                                    else -> 8.dp
                                                },
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text =
                                        stringResource(
                                            if (inMathMode) {
                                                R.string.chat_math_mode_tex
                                            } else {
                                                R.string.chat_math_mode_sym
                                            },
                                        ),
                                    style =
                                        centeredTextStyle(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (inMathMode) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
                                        ),
                                    maxLines = 1,
                                )
                            }
                            DraftPreviewBox(
                                text = value.text,
                                caret = caret,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                heightDp = paletteMetrics.band1HeightDp,
                                notice = notice,
                                onDismissNotice = onDismissNotice,
                                onReviewDraft = {
                                    if (currentValue.text.isNotEmpty() && currentNotice.isEmpty()) {
                                        lastSpaceTapMs = 0L
                                        showDraftReview = true
                                        NiroBoardHaptics.tap(haptics)
                                    }
                                },
                                rawDensity = density,
                                modifier = Modifier.weight(1f),
                            )
                            if (onVoiceInput != null) {
                                VoiceInputButton(
                                    sizeDp = band1IconSize,
                                    enabled = !isBusy,
                                    onClick = {
                                        NiroBoardHaptics.tap(haptics)
                                        onVoiceInput()
                                    },
                                )
                            }
                            GboardFallbackButton(
                                sizeDp = band1IconSize,
                                onClick = onSwitchToSystemKeyboard,
                            )
                        }
                        if (hasEditTruncateWarning) {
                            EditTruncateBanner(
                                count = editTruncateCount,
                                horizontalPaddingDp = catHorizontal,
                                heightDp = 14.dp,
                            )
                        }

                        // Band 2 (Fixed height): Macro autocomplete OR Category stepper OR picker + preview + env chips
                        val prevDesc = stringResource(R.string.chat_math_prev_cat)
                        val nextDesc = stringResource(R.string.chat_math_next_cat)
                        val pickDesc = stringResource(R.string.chat_math_pick_cat)
                        val catName = stringResource(activeMathCategory.labelRes)
                        val pickerStateDesc =
                            stringResource(
                                if (showCategoryPicker) {
                                    R.string.chat_math_cat_picker_open
                                } else {
                                    R.string.chat_math_cat_picker_closed
                                },
                            )
                        val catShape = RoundedCornerShape(paletteMetrics.band2HeightDp / 2)
                        if (macroMatch != null && !showCategoryPicker) {
                            LatexMacroAutocompleteRow(
                                matches = macroMatch.matches,
                                heightDp = paletteMetrics.band2HeightDp,
                                horizontalPaddingDp = catHorizontal,
                                enabled = !isBusy,
                                onSelect = ::insertMacroCompletion,
                            )
                        } else if (activeLatex != null && !showCategoryPicker) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = catHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val pickInteraction = remember { MutableInteractionSource() }
                                val pickPressed by pickInteraction.collectIsPressedAsState()
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_cat_pick")
                                            .widthIn(max = paletteMetrics.catPillMaxWidthDp)
                                            .height(paletteMetrics.band2HeightDp)
                                            .clip(catShape)
                                            .background(if (pickPressed) KeyBgPressed else Color(0xFF14272B))
                                            .border(
                                                1.dp,
                                                if (pickPressed) KeyBorderPressed else Color(0xFF2D7F6F),
                                                catShape,
                                            ).clickable(
                                                interactionSource = pickInteraction,
                                                indication = null,
                                                role = Role.Button,
                                            ) {
                                                showCategoryPicker = true
                                                NiroBoardHaptics.tap(haptics)
                                            }.semantics {
                                                contentDescription = "$pickDesc, $catName"
                                                stateDescription = pickerStateDesc
                                            }.padding(horizontal = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = catName,
                                            style = centeredTextStyle(10.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Text(
                                            text = "▾",
                                            style = centeredTextStyle(9.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                BoxWithConstraints(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_preview")
                                            .weight(1f)
                                            .height(paletteMetrics.band2HeightDp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF0E141B))
                                            .clipToBounds()
                                            .horizontalScroll(previewScrollState)
                                            .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    val shown = previewState?.takeIf { it.spanStart == activeSpanStart }
                                    LaunchedEffect(shown?.latex, previewScrollState.maxValue) {
                                        if (shown != null) {
                                            previewScrollState.scrollTo(previewScrollState.maxValue)
                                        }
                                    }
                                    if (shown != null) {
                                        val maxHeightPx =
                                            with(density) { (maxHeight - 2.dp).toPx().coerceAtLeast(1f) }
                                        val stale = shown.latex != activeLatex
                                        Box(Modifier.alpha(if (stale) 0.5f else 1f)) {
                                            ScaledMathCanvas(
                                                drawable = shown.drawable,
                                                source = shown.latex,
                                                maxHeightPx = maxHeightPx,
                                            )
                                        }
                                    }
                                }
                                if (activeEnv != null) {
                                    EnvActionChip(
                                        symbol = "&",
                                        desc = stringResource(R.string.chat_math_env_cell),
                                        tag = "niroboard_env_cell",
                                        heightDp = paletteMetrics.band2HeightDp,
                                        enabled = !isBusy,
                                        onClick = ::insertEnvCell,
                                    )
                                    EnvActionChip(
                                        symbol = "↵",
                                        desc = stringResource(R.string.chat_math_env_row),
                                        tag = "niroboard_env_row",
                                        heightDp = paletteMetrics.band2HeightDp,
                                        enabled = !isBusy,
                                        onClick = ::insertEnvRow,
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = catHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val prevInteraction = remember { MutableInteractionSource() }
                                val prevPressed by prevInteraction.collectIsPressedAsState()
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_cat_prev")
                                            .size(paletteMetrics.band2HeightDp)
                                            .clip(CircleShape)
                                            .background(if (prevPressed) KeyBgPressed else KeyBgChrome)
                                            .border(
                                                1.dp,
                                                if (prevPressed) KeyBorderPressed else KeyBorderChrome,
                                                CircleShape,
                                            ).clickable(
                                                interactionSource = prevInteraction,
                                                indication = null,
                                                role = Role.Button,
                                            ) { stepCategory(-1) }
                                            .semantics { contentDescription = prevDesc },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "‹",
                                        style = centeredTextStyle(14.sp, FontWeight.Bold, Color(0xFFD0D8E2)),
                                        maxLines = 1,
                                    )
                                }
                                val pickInteraction = remember { MutableInteractionSource() }
                                val pickPressed by pickInteraction.collectIsPressedAsState()
                                val pickFg = if (showCategoryPicker) Color(0xFF081412) else Color(0xFF7EE6CC)
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_cat_pick")
                                            .weight(1f)
                                            .height(paletteMetrics.band2HeightDp)
                                            .clip(catShape)
                                            .background(
                                                when {
                                                    showCategoryPicker -> Color(0xFF7EE6CC)
                                                    pickPressed -> KeyBgPressed
                                                    else -> Color(0xFF14272B)
                                                },
                                            ).border(
                                                1.dp,
                                                if (showCategoryPicker || pickPressed) {
                                                    KeyBorderPressed
                                                } else {
                                                    Color(0xFF2D7F6F)
                                                },
                                                catShape,
                                            ).clickable(
                                                interactionSource = pickInteraction,
                                                indication = null,
                                                role = Role.Button,
                                            ) {
                                                showCategoryPicker = !showCategoryPicker
                                                NiroBoardHaptics.tap(haptics)
                                            }.semantics {
                                                contentDescription = "$pickDesc, $catName"
                                                stateDescription = pickerStateDesc
                                            }.padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val indicator = if (showCategoryPicker) "▴" else "▾"
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = catName,
                                            style = centeredTextStyle(11.sp, FontWeight.Bold, pickFg),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Text(
                                            text = indicator,
                                            style = centeredTextStyle(9.sp, FontWeight.Bold, pickFg),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                val nextInteraction = remember { MutableInteractionSource() }
                                val nextPressed by nextInteraction.collectIsPressedAsState()
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_cat_next")
                                            .size(paletteMetrics.band2HeightDp)
                                            .clip(CircleShape)
                                            .background(if (nextPressed) KeyBgPressed else KeyBgChrome)
                                            .border(
                                                1.dp,
                                                if (nextPressed) KeyBorderPressed else KeyBorderChrome,
                                                CircleShape,
                                            ).clickable(
                                                interactionSource = nextInteraction,
                                                indication = null,
                                                role = Role.Button,
                                            ) { stepCategory(1) }
                                            .semantics { contentDescription = nextDesc },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "›",
                                        style = centeredTextStyle(14.sp, FontWeight.Bold, Color(0xFFD0D8E2)),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        // Band 3: 2x4 Category Picker (+ Row 3 MRU chips) OR Complete-Row Symbol Grid
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showCategoryPicker) {
                                val recentDesc = stringResource(R.string.chat_math_recent)
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(paletteMetrics.gridHeightDp)
                                            .padding(horizontal = gridHorizontal),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    for (catRow in MathCategory.entries.chunked(4)) {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            for (cat in catRow) {
                                                val selected = cat == activeMathCategory
                                                val label = stringResource(cat.labelRes)
                                                val catInteraction = remember { MutableInteractionSource() }
                                                val catPressed by catInteraction.collectIsPressedAsState()
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .testTag("niroboard_cat_${cat.name.lowercase()}")
                                                            .weight(1f)
                                                            .height(paletteMetrics.keyHeightDp)
                                                            .clickable(
                                                                interactionSource = catInteraction,
                                                                indication = null,
                                                                role = Role.Tab,
                                                            ) {
                                                                onPageStateChange(
                                                                    NiroBoardController.reducePage(
                                                                        currentPageState,
                                                                        NiroBoardEvent.SelectCategory(cat),
                                                                    ),
                                                                )
                                                                showCategoryPicker = false
                                                                NiroBoardHaptics.tap(haptics)
                                                            }.semantics { this.selected = selected }
                                                            .padding(1.5.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(
                                                                when {
                                                                    selected -> Color(0xFF7EE6CC)
                                                                    catPressed -> KeyBgPressed
                                                                    else -> KeyBgNormal
                                                                },
                                                            ).border(
                                                                1.dp,
                                                                if (selected || catPressed) {
                                                                    KeyBorderPressed
                                                                } else {
                                                                    KeyBorderNormal
                                                                },
                                                                RoundedCornerShape(10.dp),
                                                            ).padding(horizontal = 2.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style =
                                                            centeredTextStyle(
                                                                fontSize = 10.sp,
                                                                fontWeight =
                                                                    if (selected) {
                                                                        FontWeight.Bold
                                                                    } else {
                                                                        FontWeight.Medium
                                                                    },
                                                                color =
                                                                    if (selected) {
                                                                        Color(
                                                                            0xFF081412,
                                                                        )
                                                                    } else {
                                                                        Color.White
                                                                    },
                                                            ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (paletteMetrics.visibleGridRows >= 3) {
                                        val mruKeys =
                                            remember(mruIds) {
                                                MathMruCatalog.resolveMruKeys(
                                                    mruIds,
                                                    maxCount = 5,
                                                    padWithDefaults = true,
                                                )
                                            }
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            for (mruKey in mruKeys) {
                                                val mruDesc = "$recentDesc, ${stringResource(mruKey.descriptionRes)}"
                                                val mruInteraction = remember { MutableInteractionSource() }
                                                val mruPressed by mruInteraction.collectIsPressedAsState()
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .testTag("niroboard_mru_${mruKey.id}")
                                                            .weight(1f)
                                                            .height(paletteMetrics.keyHeightDp)
                                                            .clickable(
                                                                enabled = !isBusy,
                                                                interactionSource = mruInteraction,
                                                                indication = null,
                                                                role = Role.Button,
                                                            ) {
                                                                insertMathKey(mruKey)
                                                                showCategoryPicker = false
                                                            }.semantics { contentDescription = mruDesc }
                                                            .padding(1.5.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(
                                                                if (mruPressed) KeyBgPressed else Color(0xFF14272B),
                                                            ).border(
                                                                1.dp,
                                                                if (mruPressed) KeyBorderPressed else Color(0xFF2D7F6F),
                                                                RoundedCornerShape(10.dp),
                                                            ).padding(horizontal = 2.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = mruKey.label,
                                                        style =
                                                            centeredTextStyle(
                                                                fontSize =
                                                                    if (mruKey.label.length <= 2) 13.sp else 10.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color = Color(0xFF7EE6CC),
                                                            ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = gridState,
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_grid")
                                            .fillMaxWidth()
                                            .height(paletteMetrics.gridHeightDp)
                                            .padding(horizontal = gridHorizontal),
                                ) {
                                    items(
                                        items = rows,
                                        key = { row -> "${activeMathCategory.name}_${row.first().id}" },
                                    ) { rowKeys ->
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            for (key in rowKeys) {
                                                val desc = stringResource(key.descriptionRes)
                                                val secondaryActionDesc =
                                                    key.secondary?.let {
                                                        stringResource(
                                                            R.string.chat_math_key_secondary_action,
                                                            it.label,
                                                        )
                                                    }
                                                TouchPreviewKeySurface(
                                                    tag = "niroboard_key_${key.id}",
                                                    primaryLabel = key.label,
                                                    secondaryHint = key.secondary?.label,
                                                    secondaryActionDesc = secondaryActionDesc,
                                                    contentDesc = desc,
                                                    fontSize =
                                                        when {
                                                            activeMathCategory == MathCategory.FUNCTIONS &&
                                                                key.label.all { it in 'a'..'z' } -> 12.sp

                                                            key.label.length <= 2 -> 14.sp

                                                            else -> 11.sp
                                                        },
                                                    heightDp = paletteMetrics.keyHeightDp,
                                                    cornerRadiusDp = 10.dp,
                                                    outerPaddingDp = 1.5.dp,
                                                    normalBorderColor = KeyBorderNormal,
                                                    allowScrollPassthrough = true,
                                                    enabled = !isBusy,
                                                    modifier = Modifier.weight(1f),
                                                    onPreviewChange = { mathPressedPreview = it },
                                                    onTap = { insertMathKey(key) },
                                                    onLongTap =
                                                        key.secondary?.let { sec ->
                                                            { emitHaptic ->
                                                                insertMathKey(sec, emitHaptic = emitHaptic)
                                                            }
                                                        },
                                                )
                                            }
                                            repeat(columns - rowKeys.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Band 4: Pinned utility row with hold-to-repeat on ←, →, ⌫
                        val leftLabel = stringResource(R.string.chat_math_cursor_left)
                        val rightLabel = stringResource(R.string.chat_math_cursor_right)
                        val nextLabel = stringResource(R.string.chat_math_next_slot)
                        val delLabel = stringResource(R.string.chat_math_backspace)
                        val undoLabel = stringResource(R.string.chat_math_undo)
                        val redoLabel = stringResource(R.string.chat_math_redo)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = utilityHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            RepeatableUtilityKey(
                                symbol = "←",
                                desc = leftLabel,
                                tag = "niroboard_left",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                onAction = { moveCaretStep(-1) },
                                onRepeatStep = { idx -> arrowRepeatStep(-1, idx) },
                                onRepeatGestureStart = ::beginDeferredPageSwitch,
                                onRepeatGestureEnd = ::settleDeferredPageSwitch,
                            )
                            RepeatableUtilityKey(
                                symbol = "→",
                                desc = rightLabel,
                                tag = "niroboard_right",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                onAction = { moveCaretStep(1) },
                                onRepeatStep = { idx -> arrowRepeatStep(1, idx) },
                                onRepeatGestureStart = ::beginDeferredPageSwitch,
                                onRepeatGestureEnd = ::settleDeferredPageSwitch,
                            )
                            val slotInteraction = remember { MutableInteractionSource() }
                            val slotPressed by slotInteraction.collectIsPressedAsState()
                            val slotShape = RoundedCornerShape(paletteMetrics.utilityHeightDp / 2)
                            val slotLongDesc =
                                stringResource(
                                    if (activeEnv != null) R.string.chat_math_env_row else R.string.chat_math_enter,
                                )
                            Box(
                                modifier =
                                    Modifier
                                        .testTag("niroboard_next_slot")
                                        .weight(1f)
                                        .height(paletteMetrics.utilityHeightDp)
                                        .alpha(if (!isBusy) 1f else 0.35f)
                                        .combinedClickable(
                                            enabled = !isBusy,
                                            interactionSource = slotInteraction,
                                            indication = null,
                                            role = Role.Button,
                                            onClick = { jumpNextSlotOrEnvRow(longPress = false) },
                                            onLongClick = { jumpNextSlotOrEnvRow(longPress = true) },
                                            onLongClickLabel = slotLongDesc,
                                        ).semantics { contentDescription = nextLabel }
                                        .padding(1.dp)
                                        .clip(slotShape)
                                        .background(if (slotPressed && !isBusy) KeyBgPressed else KeyBgUtility)
                                        .border(
                                            1.dp,
                                            if (slotPressed && !isBusy) KeyBorderPressed else KeyBorderUtility,
                                            slotShape,
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "⇥",
                                    style = centeredTextStyle(13.sp, FontWeight.Medium, Color.White),
                                    maxLines = 1,
                                    modifier = Modifier.offset(y = opticalYOffsetDp("⇥")),
                                )
                            }
                            RepeatableUtilityKey(
                                symbol = "⌫",
                                desc = delLabel,
                                tag = "niroboard_backspace",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                stateDesc = stringResource(R.string.chat_math_swipe_backspace),
                                onAction = { performBackspace(recordUndo = true) },
                                onRepeatStep = ::backspaceRepeatStep,
                                onSwipeLeft = { performWordDelete(recordUndo = true, fromContinuousGesture = false) },
                                onRepeatGestureStart = ::beginDeferredPageSwitch,
                                onRepeatGestureEnd = ::settleDeferredPageSwitch,
                            )
                            UndoRedoUtilityKey(
                                desc = undoLabel,
                                redoDesc = redoLabel,
                                tag = "niroboard_undo",
                                heightDp = paletteMetrics.utilityHeightDp,
                                canUndo = undoStack.canUndo && !isBusy,
                                canRedo = undoStack.canRedo && !isBusy,
                                modifier = Modifier.weight(1f),
                                onUndo = ::performUndo,
                                onRedo = ::performRedo,
                            )
                        }

                        // Band 5: Chord-constrained ABC (in-app alphabet page) / Send pills
                        Row(
                            modifier =
                                Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .widthIn(max = paletteMetrics.actionMaxWidthDp),
                            horizontalArrangement = Arrangement.spacedBy(paletteMetrics.actionGapDp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val abcDesc = stringResource(R.string.chat_math_abc_desc)
                            val abcInteraction = remember { MutableInteractionSource() }
                            val abcPressed by abcInteraction.collectIsPressedAsState()
                            Box(
                                modifier =
                                    Modifier
                                        .testTag("niroboard_abc")
                                        .widthIn(min = paletteMetrics.abcMinWidthDp)
                                        .height(paletteMetrics.actionHeightDp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (abcPressed) KeyBgPressed else KeyBgChrome)
                                        .border(
                                            1.dp,
                                            if (abcPressed) KeyBorderPressed else KeyBorderChrome,
                                            RoundedCornerShape(999.dp),
                                        ).clickable(
                                            interactionSource = abcInteraction,
                                            indication = null,
                                            role = Role.Button,
                                        ) {
                                            showCategoryPicker = false
                                            val latest = currentValue
                                            val latestCaret = latest.selection.min.coerceIn(0, latest.text.length)
                                            onPageStateChange(
                                                NiroBoardController.reducePage(
                                                    currentPageState,
                                                    NiroBoardEvent.ManualToAlphabet(latest.text, latestCaret),
                                                ),
                                            )
                                            NiroBoardHaptics.tap(haptics)
                                        }.semantics { contentDescription = abcDesc }
                                        .padding(horizontal = paletteMetrics.actionHorizontalPaddingDp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.chat_math_abc),
                                    style = centeredTextStyle(12.sp, FontWeight.Bold, Color.White),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val mathSendDesc =
                                stringResource(
                                    if (isEditing) R.string.chat_edit_resend else R.string.chat_send,
                                )
                            Box(
                                modifier =
                                    Modifier
                                        .testTag("niroboard_send")
                                        .weight(1f, fill = false)
                                        .widthIn(min = paletteMetrics.sendMinWidthDp)
                                        .height(paletteMetrics.actionHeightDp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (canSend) Color(0xFF7EE6CC) else Color(0xFF1E242B))
                                        .clickable(enabled = canSend, role = Role.Button, onClick = onSend)
                                        .semantics { contentDescription = mathSendDesc }
                                        .padding(horizontal = paletteMetrics.actionHorizontalPaddingDp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text =
                                        stringResource(
                                            if (isEditing) {
                                                R.string.chat_math_edit_resend_short
                                            } else {
                                                R.string.chat_send
                                            },
                                        ),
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
                    KeyPreviewPopupOverlay(
                        activePreview = mathPressedPreview,
                        rootOriginInRoot = mathRootCoords.origin,
                        rootSizePx = mathRootCoords.size,
                        watchMetrics = metrics,
                        compact = metrics.compactChrome || metrics.heightDp < 230,
                        density = density,
                    )
                }
            }
        }
        if (!showDraftReview && pageState.page is NiroBoardPage.Math && !showCategoryPicker) {
            WatchScrollIndicator(state = gridState, isRound = metrics.isRound)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DraftReviewOverlay(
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
            ResponseParser.parse(draftText, allowIncompleteDisplayMath = false)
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

private class FloatHolder(
    var value: Float = 0f,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlphabetBoardView(
    watchMetrics: WatchMetrics,
    metrics: AlphabetBoardMetrics,
    rawDensity: Density,
    draftText: String,
    draftCaret: Int,
    notice: String,
    inMathMode: Boolean,
    activeEnv: ActiveMathEnv?,
    macroMatch: ActiveMacroMatch?,
    activeLatex: String?,
    activeSpanStart: Int?,
    previewState: MathPreviewState?,
    showMathPreviewBadge: Boolean,
    mathPreviewBadgeHeightDp: Dp,
    punctuationLayer: Boolean,
    effectiveShift: ShiftMode,
    lockedShift: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    canSend: Boolean,
    isEditing: Boolean,
    editTruncateCount: Int,
    isBusy: Boolean,
    onLetterPress: (Char) -> Unit,
    onRawPress: (String, emitHaptic: Boolean) -> Unit,
    onMathSecondaryPress: (MathKey, emitHaptic: Boolean) -> Unit,
    onSpacePress: () -> Unit,
    onNewlinePress: (emitHaptic: Boolean) -> Unit,
    onScrubCaret: (Int) -> Unit,
    onRotaryScrubCaret: (Int) -> Unit,
    onScrubStart: () -> Unit,
    onScrubEnd: () -> Unit,
    onToggleShift: (lock: Boolean) -> Unit,
    onMoveCaret: (Int) -> Unit,
    onRepeatCaretStep: (dir: Int, repeatIndex: Int) -> Long,
    onRepeatGestureStart: () -> Unit,
    onRepeatGestureEnd: () -> Unit,
    onJumpNextSlot: () -> Unit,
    onJumpNextSlotLongPress: () -> Unit,
    onBackspace: () -> Unit,
    onRepeatBackspaceStep: (repeatIndex: Int) -> Long,
    onSwipeLeftBackspace: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePunctuation: () -> Unit,
    onToggleMath: () -> Unit,
    onToggleMathLongPress: () -> Unit,
    onSelectMacro: (LatexMacroEntry) -> Unit,
    onInsertEnvCell: () -> Unit,
    onInsertEnvRow: () -> Unit,
    onInsertCodeFence: () -> Unit,
    onOpenMathPage: () -> Unit,
    onOpenMathPicker: () -> Unit,
    onVoiceInput: (() -> Unit)?,
    onSwitchToSystemKeyboard: () -> Unit,
    onReviewDraft: () -> Unit,
    onDismissNotice: () -> Unit,
    onSend: () -> Unit,
) {
    val leftLabel = stringResource(R.string.chat_math_cursor_left)
    val rightLabel = stringResource(R.string.chat_math_cursor_right)
    val delLabel = stringResource(R.string.chat_math_backspace)
    val undoLabel = stringResource(R.string.chat_math_undo)
    val redoLabel = stringResource(R.string.chat_math_redo)
    val punctLabel =
        if (punctuationLayer) {
            stringResource(
                R.string.chat_math_abc,
            )
        } else {
            stringResource(R.string.chat_math_punct)
        }
    val punctDesc =
        if (punctuationLayer) {
            stringResource(R.string.chat_math_abc_desc)
        } else {
            stringResource(R.string.chat_math_punct_desc)
        }
    val shiftLabel = stringResource(if (lockedShift) R.string.chat_math_shift_locked else R.string.chat_math_shift)
    val shiftState =
        stringResource(
            when {
                lockedShift -> R.string.chat_math_shift_locked
                effectiveShift != ShiftMode.OFF -> R.string.chat_math_shift_on
                else -> R.string.chat_math_shift_off
            },
        )
    val shiftLockAction = stringResource(R.string.chat_math_shift_lock_action)
    val spaceLabel = stringResource(R.string.chat_math_space)
    val enterLabel = stringResource(R.string.chat_math_enter)
    val scrubHint = stringResource(R.string.chat_math_space_scrub_hint)
    val sigmaLabel = stringResource(R.string.chat_math_sigma_desc)
    val toggleDesc = stringResource(R.string.chat_math_toggle_delim)
    val modeStateDesc =
        stringResource(
            if (inMathMode) R.string.chat_math_mode_tex_state else R.string.chat_math_mode_sym_state,
        )

    var pressedPreview by remember { mutableStateOf<PressedKeyPreview?>(null) }
    val rootCoords = remember { CoordHolder() }
    LaunchedEffect(punctuationLayer) { pressedPreview = null }
    DisposableEffect(Unit) { onDispose { pressedPreview = null } }
    val density = LocalDensity.current
    val rotaryFocusRequester = remember { FocusRequester() }
    val rotaryAccum = remember { FloatHolder() }
    val currentRotaryScrub by rememberUpdatedState(onRotaryScrubCaret)
    LaunchedEffect(macroMatch == null, punctuationLayer) {
        if (macroMatch == null) {
            runCatching { rotaryFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootCoords.origin = coords.positionInRoot()
                    rootCoords.size = coords.size
                }.focusRequester(rotaryFocusRequester)
                .focusable(enabled = macroMatch == null)
                .onRotaryScrollEvent { event ->
                    if (macroMatch != null || isBusy) return@onRotaryScrollEvent false
                    val delta =
                        if (event.verticalScrollPixels != 0f) {
                            event.verticalScrollPixels
                        } else {
                            event.horizontalScrollPixels
                        }
                    if (delta == 0f) return@onRotaryScrollEvent true
                    val stepPx = with(density) { 10.dp.toPx() }
                    if ((delta > 0f && rotaryAccum.value < 0f) || (delta < 0f && rotaryAccum.value > 0f)) {
                        rotaryAccum.value = 0f
                    }
                    rotaryAccum.value += delta
                    if (abs(rotaryAccum.value) >= stepPx) {
                        val dir = if (rotaryAccum.value > 0f) 1 else -1
                        rotaryAccum.value = 0f
                        currentRotaryScrub(dir)
                    }
                    true
                },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = metrics.topInsetDp, bottom = metrics.bottomInsetDp),
            verticalArrangement = Arrangement.spacedBy(metrics.rowGapDp),
        ) {
            // Band 1: Wide draft preview (or in-place error notice) + Voice + system Gboard fallback
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.topHorizontalDp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DraftPreviewBox(
                    text = draftText,
                    caret = draftCaret,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    heightDp = metrics.band1HeightDp,
                    notice = notice,
                    onDismissNotice = onDismissNotice,
                    onReviewDraft = onReviewDraft,
                    rawDensity = rawDensity,
                    modifier = Modifier.weight(1f),
                )
                if (onVoiceInput != null) {
                    VoiceInputButton(
                        sizeDp = metrics.band1HeightDp,
                        enabled = !isBusy,
                        onClick = onVoiceInput,
                    )
                }
                GboardFallbackButton(
                    sizeDp = metrics.band1HeightDp,
                    onClick = onSwitchToSystemKeyboard,
                )
            }
            if (isEditing && editTruncateCount > 0) {
                EditTruncateBanner(
                    count = editTruncateCount,
                    horizontalPaddingDp = metrics.utilityHorizontalDp,
                    heightDp = 14.dp,
                )
            }

            // Band 2: Macro autocomplete strip OR Compact utility strip (←, →, ↶, [&]/[↵], ```/?12/⇥, $/TeX)
            val narrowBand2 = watchMetrics.widthDp <= 219 || metrics.compact
            val pillGap = if (narrowBand2) 1.dp else 2.dp
            val pillOuterPad = if (narrowBand2) 0.5.dp else 1.dp
            if (macroMatch != null) {
                LatexMacroAutocompleteRow(
                    matches = macroMatch.matches,
                    heightDp = metrics.utilityHeightDp,
                    horizontalPaddingDp = metrics.utilityHorizontalDp,
                    enabled = !isBusy,
                    onSelect = onSelectMacro,
                )
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.utilityHorizontalDp),
                    horizontalArrangement = Arrangement.spacedBy(pillGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RepeatableUtilityKey(
                        symbol = "←",
                        desc = leftLabel,
                        tag = "niroboard_left",
                        heightDp = metrics.utilityHeightDp,
                        outerPaddingDp = pillOuterPad,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onAction = { onMoveCaret(-1) },
                        onRepeatStep = { idx -> onRepeatCaretStep(-1, idx) },
                        onRepeatGestureStart = onRepeatGestureStart,
                        onRepeatGestureEnd = onRepeatGestureEnd,
                    )
                    RepeatableUtilityKey(
                        symbol = "→",
                        desc = rightLabel,
                        tag = "niroboard_right",
                        heightDp = metrics.utilityHeightDp,
                        outerPaddingDp = pillOuterPad,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onAction = { onMoveCaret(1) },
                        onRepeatStep = { idx -> onRepeatCaretStep(1, idx) },
                        onRepeatGestureStart = onRepeatGestureStart,
                        onRepeatGestureEnd = onRepeatGestureEnd,
                    )
                    UndoRedoUtilityKey(
                        desc = undoLabel,
                        redoDesc = redoLabel,
                        tag = "niroboard_undo",
                        heightDp = metrics.utilityHeightDp,
                        outerPaddingDp = pillOuterPad,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        modifier = Modifier.weight(1f),
                        onUndo = onUndo,
                        onRedo = onRedo,
                    )
                    if (inMathMode && !punctuationLayer) {
                        if (activeEnv != null) {
                            EnvActionChip(
                                symbol = "&",
                                desc = stringResource(R.string.chat_math_env_cell),
                                tag = "niroboard_env_cell",
                                heightDp = metrics.utilityHeightDp,
                                enabled = !isBusy,
                                outerPaddingDp = pillOuterPad,
                                minWidthDp = 0.dp,
                                horizontalPaddingDp = if (narrowBand2) 2.dp else 4.dp,
                                modifier = Modifier.weight(1f),
                                onClick = onInsertEnvCell,
                            )
                            EnvActionChip(
                                symbol = "↵",
                                desc = stringResource(R.string.chat_math_env_row),
                                tag = "niroboard_env_row",
                                heightDp = metrics.utilityHeightDp,
                                enabled = !isBusy,
                                outerPaddingDp = pillOuterPad,
                                minWidthDp = 0.dp,
                                horizontalPaddingDp = if (narrowBand2) 2.dp else 4.dp,
                                modifier = Modifier.weight(1f),
                                onClick = onInsertEnvRow,
                            )
                        }
                        val slotInteraction = remember { MutableInteractionSource() }
                        val slotPressed by slotInteraction.collectIsPressedAsState()
                        val slotShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                        val nextLabel = stringResource(R.string.chat_math_next_slot)
                        val slotLongDesc =
                            stringResource(
                                if (activeEnv != null) R.string.chat_math_env_row else R.string.chat_math_enter,
                            )
                        Box(
                            modifier =
                                Modifier
                                    .testTag("niroboard_next_slot")
                                    .weight(1f)
                                    .height(metrics.utilityHeightDp)
                                    .padding(pillOuterPad)
                                    .clip(slotShape)
                                    .background(if (slotPressed) KeyBgPressed else Color(0xFF0E3A34))
                                    .border(
                                        1.dp,
                                        if (slotPressed) KeyBorderPressed else Color(0xFF2D7F6F),
                                        slotShape,
                                    ).combinedClickable(
                                        enabled = !isBusy,
                                        interactionSource = slotInteraction,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = onJumpNextSlot,
                                        onLongClick = onJumpNextSlotLongPress,
                                        onLongClickLabel = slotLongDesc,
                                    ).semantics { contentDescription = nextLabel },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "⇥",
                                style = centeredTextStyle(12.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
                                maxLines = 1,
                                modifier = Modifier.offset(y = opticalYOffsetDp("⇥")),
                            )
                        }
                    } else {
                        val fenceInteraction = remember { MutableInteractionSource() }
                        val fencePressed by fenceInteraction.collectIsPressedAsState()
                        val fenceShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                        val fenceDesc = stringResource(R.string.chat_math_macro_complete, "```")
                        Box(
                            modifier =
                                Modifier
                                    .testTag("niroboard_code_fence")
                                    .weight(1f)
                                    .height(metrics.utilityHeightDp)
                                    .padding(pillOuterPad)
                                    .clip(fenceShape)
                                    .background(if (fencePressed && !isBusy) KeyBgPressed else KeyBgUtility)
                                    .border(
                                        1.dp,
                                        if (fencePressed && !isBusy) KeyBorderPressed else KeyBorderUtility,
                                        fenceShape,
                                    ).clickable(
                                        enabled = !isBusy,
                                        interactionSource = fenceInteraction,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = onInsertCodeFence,
                                    ).semantics { contentDescription = fenceDesc },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "```",
                                style =
                                    centeredTextStyle(
                                        fontSize = if (narrowBand2) 8.sp else 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD0D8E2),
                                    ),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        val punctInteraction = remember { MutableInteractionSource() }
                        val punctPressed by punctInteraction.collectIsPressedAsState()
                        val punctShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                        Box(
                            modifier =
                                Modifier
                                    .testTag("niroboard_punct")
                                    .weight(if (narrowBand2) 1.3f else 1.15f)
                                    .height(metrics.utilityHeightDp)
                                    .padding(pillOuterPad)
                                    .clip(punctShape)
                                    .background(
                                        when {
                                            punctuationLayer && punctPressed -> Color(0xFF174D46)
                                            punctPressed -> KeyBgPressed
                                            punctuationLayer -> Color(0xFF0E3A34)
                                            else -> KeyBgUtility
                                        },
                                    ).border(
                                        1.dp,
                                        if (punctuationLayer || punctPressed) KeyBorderPressed else KeyBorderUtility,
                                        punctShape,
                                    ).clickable(
                                        enabled = !isBusy,
                                        interactionSource = punctInteraction,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = onTogglePunctuation,
                                    ).semantics { contentDescription = punctDesc },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = punctLabel,
                                style =
                                    centeredTextStyle(
                                        fontSize = if (narrowBand2) 8.sp else 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (punctuationLayer) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
                                    ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val alphaModeInteraction = remember { MutableInteractionSource() }
                    val alphaModePressed by alphaModeInteraction.collectIsPressedAsState()
                    val alphaModeShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                    val texActive = inMathMode && !punctuationLayer
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_mode")
                                .weight(if (texActive && activeEnv != null && narrowBand2) 1.25f else 1f)
                                .height(metrics.utilityHeightDp)
                                .padding(pillOuterPad)
                                .clip(alphaModeShape)
                                .background(
                                    when {
                                        inMathMode && alphaModePressed -> Color(0xFF174D46)
                                        alphaModePressed -> KeyBgPressed
                                        inMathMode -> Color(0xFF0E3A34)
                                        else -> KeyBgUtility
                                    },
                                ).border(
                                    1.dp,
                                    if (inMathMode || alphaModePressed) KeyBorderPressed else KeyBorderUtility,
                                    alphaModeShape,
                                ).combinedClickable(
                                    enabled = !isBusy,
                                    interactionSource = alphaModeInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onToggleMath,
                                    onLongClick = onToggleMathLongPress,
                                ).semantics {
                                    contentDescription = toggleDesc
                                    stateDescription = modeStateDesc
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (inMathMode) "TeX" else "$",
                            style =
                                centeredTextStyle(
                                    fontSize = if (texActive && activeEnv != null && narrowBand2) 8.5.sp else 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (inMathMode) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
                                ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            val shownAlphaPreview = previewState?.takeIf { it.spanStart == activeSpanStart }
            if (showMathPreviewBadge && activeLatex != null && shownAlphaPreview != null) {
                val badgeScrollState = rememberScrollState()
                LaunchedEffect(shownAlphaPreview.latex, badgeScrollState.maxValue) {
                    badgeScrollState.scrollTo(badgeScrollState.maxValue)
                }
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .testTag("niroboard_alpha_math_preview")
                            .fillMaxWidth()
                            .padding(horizontal = metrics.utilityHorizontalDp)
                            .height(mathPreviewBadgeHeightDp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0E141B))
                            .border(1.dp, Color(0xFF1F4D44), RoundedCornerShape(8.dp))
                            .clipToBounds()
                            .horizontalScroll(badgeScrollState)
                            .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val maxHeightPx = with(density) { (maxHeight - 2.dp).toPx().coerceAtLeast(1f) }
                    val stale = shownAlphaPreview.latex != activeLatex
                    Box(Modifier.alpha(if (stale) 0.5f else 1f)) {
                        ScaledMathCanvas(
                            drawable = shownAlphaPreview.drawable,
                            source = shownAlphaPreview.latex,
                            maxHeightPx = maxHeightPx,
                        )
                    }
                }
            }

            AlphabetKeyGridSection(
                metrics = metrics,
                rawFontScale = rawDensity.fontScale,
                inMathMode = inMathMode,
                punctuationLayer = punctuationLayer,
                effectiveShift = effectiveShift,
                lockedShift = lockedShift,
                shiftLabel = shiftLabel,
                shiftState = shiftState,
                shiftLockAction = shiftLockAction,
                delLabel = delLabel,
                isBusy = isBusy,
                onPreviewChange = { pressedPreview = it },
                onLetterPress = onLetterPress,
                onRawPress = onRawPress,
                onMathSecondaryPress = onMathSecondaryPress,
                onToggleShift = onToggleShift,
                onBackspace = onBackspace,
                onRepeatBackspaceStep = onRepeatBackspaceStep,
                onSwipeLeftBackspace = onSwipeLeftBackspace,
                onRepeatGestureStart = onRepeatGestureStart,
                onRepeatGestureEnd = onRepeatGestureEnd,
                onTogglePunctuation = onTogglePunctuation,
            )

            // Bottom Chord Action Row: Σ | Scrubbable Space | Send / Edit & resend
            Row(
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = metrics.actionMaxWidthDp),
                horizontalArrangement = Arrangement.spacedBy(metrics.actionGapDp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sigmaInteraction = remember { MutableInteractionSource() }
                val sigmaPressed by sigmaInteraction.collectIsPressedAsState()
                val pickDesc = stringResource(R.string.chat_math_pick_cat)
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_sigma")
                            .width(metrics.sigmaWidthDp)
                            .height(metrics.actionHeightDp)
                            .clip(CircleShape)
                            .background(if (sigmaPressed) KeyBgPressed else KeyBgChrome)
                            .border(
                                1.dp,
                                if (sigmaPressed) KeyBorderPressed else Color(0xFF2D7F6F),
                                CircleShape,
                            ).combinedClickable(
                                interactionSource = sigmaInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenMathPage,
                                onLongClick = onOpenMathPicker,
                                onLongClickLabel = pickDesc,
                            ).semantics { contentDescription = sigmaLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Σ",
                        style = centeredTextStyle(13.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
                        maxLines = 1,
                    )
                }
                ScrubbableSpacebarKey(
                    spaceLabel = spaceLabel,
                    enterLabel = enterLabel,
                    scrubHint = scrubHint,
                    heightDp = metrics.actionHeightDp,
                    enabled = !isBusy,
                    modifier =
                        Modifier
                            .weight(1f)
                            .widthIn(min = metrics.spaceMinWidthDp),
                    onPreviewChange = { pressedPreview = it },
                    onSpacePress = onSpacePress,
                    onNewlinePress = { emitHaptic -> onNewlinePress(emitHaptic) },
                    onScrubCaret = onScrubCaret,
                    onScrubStart = onScrubStart,
                    onScrubEnd = onScrubEnd,
                )
                val alphaSendDesc =
                    stringResource(if (isEditing) R.string.chat_edit_resend else R.string.chat_send)
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_send")
                            .widthIn(min = metrics.sendMinWidthDp, max = metrics.sendMaxWidthDp)
                            .height(metrics.actionHeightDp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (canSend) Color(0xFF7EE6CC) else Color(0xFF1E242B))
                            .clickable(enabled = canSend, role = Role.Button, onClick = onSend)
                            .semantics { contentDescription = alphaSendDesc }
                            .padding(horizontal = if (metrics.compact) 6.dp else 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text =
                            stringResource(
                                if (isEditing) R.string.chat_math_edit_resend_short else R.string.chat_send,
                            ),
                        style =
                            centeredTextStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (canSend) Color(0xFF081412) else Color(0xFF7D8794),
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        KeyPreviewPopupOverlay(
            activePreview = pressedPreview,
            rootOriginInRoot = rootCoords.origin,
            rootSizePx = rootCoords.size,
            watchMetrics = watchMetrics,
            compact = metrics.compact,
            density = density,
        )
    }
}

private class GridKeyEntry(
    var boundsInRoot: Rect = Rect.Zero,
    var primary: String = "",
    var secondary: String? = null,
    var onTap: () -> Unit = {},
    var onLongTap: ((emitHaptic: Boolean) -> Unit)? = null,
)

@Composable
private fun AlphabetKeyGridSection(
    metrics: AlphabetBoardMetrics,
    rawFontScale: Float,
    inMathMode: Boolean,
    punctuationLayer: Boolean,
    effectiveShift: ShiftMode,
    lockedShift: Boolean,
    shiftLabel: String,
    shiftState: String,
    shiftLockAction: String,
    delLabel: String,
    isBusy: Boolean,
    onPreviewChange: (PressedKeyPreview?) -> Unit,
    onLetterPress: (Char) -> Unit,
    onRawPress: (String, emitHaptic: Boolean) -> Unit,
    onMathSecondaryPress: (MathKey, emitHaptic: Boolean) -> Unit,
    onToggleShift: (lock: Boolean) -> Unit,
    onBackspace: () -> Unit,
    onRepeatBackspaceStep: (repeatIndex: Int) -> Long,
    onSwipeLeftBackspace: () -> Unit,
    onRepeatGestureStart: () -> Unit,
    onRepeatGestureEnd: () -> Unit,
    onTogglePunctuation: () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentOnLetter by rememberUpdatedState(onLetterPress)
    val currentOnRaw by rememberUpdatedState(onRawPress)
    val currentOnMathSec by rememberUpdatedState(onMathSecondaryPress)
    val currentOnPreview by rememberUpdatedState(onPreviewChange)
    val currentOnToggleShift by rememberUpdatedState(onToggleShift)
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnRepeatBackspace by rememberUpdatedState(onRepeatBackspaceStep)
    val currentOnSwipeLeftBackspace by rememberUpdatedState(onSwipeLeftBackspace)
    val currentOnRepeatStart by rememberUpdatedState(onRepeatGestureStart)
    val currentOnRepeatEnd by rememberUpdatedState(onRepeatGestureEnd)
    val currentOnTogglePunct by rememberUpdatedState(onTogglePunctuation)
    val currentBusy by rememberUpdatedState(isBusy)

    val gridCoords = remember { CoordHolder() }
    val rowBounds = remember(punctuationLayer) { Array(3) { Rect.Zero } }
    val keyEntries = remember(punctuationLayer) { LinkedHashMap<String, Pair<Int, GridKeyEntry>>() }
    var activeKeyId by remember(punctuationLayer, isBusy) { mutableStateOf<String?>(null) }

    fun resolveTargetKey(localPos: Offset): Pair<String, GridKeyEntry>? {
        val gridOrigin = gridCoords.origin
        val gridHeight = gridCoords.size.height.toFloat()
        if (gridHeight <= 0f) return null
        val verticalCancelSlopPx = with(density) { 18.dp.toPx() }
        if (localPos.y < -verticalCancelSlopPx || localPos.y > gridHeight + verticalCancelSlopPx) {
            return null
        }
        val verticalBiasPx = with(density) { 2.dp.toPx() }
        val edgeAbsorbPx = with(density) { 12.dp.toPx() }
        val rootX = gridOrigin.x + localPos.x
        val effectiveRootY = gridOrigin.y + localPos.y - verticalBiasPx

        var bestRow = -1
        var bestRowScore = Float.MAX_VALUE
        for (r in 0..2) {
            val rb = rowBounds[r]
            if (rb.isEmpty) continue
            val dist =
                when {
                    effectiveRootY < rb.top -> rb.top - effectiveRootY
                    effectiveRootY > rb.bottom -> effectiveRootY - rb.bottom
                    else -> 0f
                }
            val centerDist = abs(effectiveRootY - (rb.top + rb.bottom) * 0.5f)
            val score = dist * 1000f + centerDist
            if (score < bestRowScore) {
                bestRowScore = score
                bestRow = r
            }
        }
        if (bestRow < 0) return null

        var minLeft = Float.MAX_VALUE
        var maxRight = -Float.MAX_VALUE
        var bestId: String? = null
        var bestEntry: GridKeyEntry? = null
        var bestKeyScore = Float.MAX_VALUE
        for ((id, pair) in keyEntries) {
            if (pair.first != bestRow) continue
            val entry = pair.second
            val b = entry.boundsInRoot
            if (b.isEmpty) continue
            if (b.left < minLeft) minLeft = b.left
            if (b.right > maxRight) maxRight = b.right
            val dist =
                when {
                    rootX < b.left -> b.left - rootX
                    rootX > b.right -> rootX - b.right
                    else -> 0f
                }
            val centerDist = abs(rootX - (b.left + b.right) * 0.5f)
            val score = dist * 1000f + centerDist
            if (score < bestKeyScore) {
                bestKeyScore = score
                bestId = id
                bestEntry = entry
            }
        }
        if (bestId == null || bestEntry == null) return null
        if (rootX < minLeft - edgeAbsorbPx || rootX > maxRight + edgeAbsorbPx) return null
        return bestId to bestEntry
    }

    val arbiterModifier =
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                gridCoords.origin = coords.positionInRoot()
                gridCoords.size = coords.size
            }.pointerInput(punctuationLayer, isBusy) {
                if (isBusy) return@pointerInput
                val stationarySlopPx = with(density) { 8.dp.toPx() }
                val holdThresholdMs = 360L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (currentBusy || down.isConsumed) return@awaitEachGesture
                    val initial = resolveTargetKey(down.position) ?: return@awaitEachGesture
                    down.consume()
                    var activePointerId = down.id
                    var currentId = initial.first
                    var currentEntry = initial.second
                    var stationaryAnchor = down.position
                    var stationarySinceMs = down.uptimeMillis
                    var lastTimeMs = down.uptimeMillis
                    var secondaryTriggered = false
                    var cancelled = true
                    activeKeyId = currentId
                    currentOnPreview(
                        PressedKeyPreview(
                            boundsInRoot = currentEntry.boundsInRoot,
                            primary = currentEntry.primary,
                            secondary = currentEntry.secondary,
                            showingSecondary = false,
                        ),
                    )
                    try {
                        while (true) {
                            val hasSecondary = currentEntry.secondary != null && currentEntry.onLongTap != null
                            val event =
                                if (hasSecondary && !secondaryTriggered) {
                                    val elapsed = lastTimeMs - stationarySinceMs
                                    val remainingMs = (holdThresholdMs - elapsed).coerceAtLeast(1L)
                                    withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                                } else {
                                    awaitPointerEvent()
                                }
                            if (event == null) {
                                secondaryTriggered = true
                                NiroBoardHaptics.secondary(haptics)
                                currentOnPreview(
                                    PressedKeyPreview(
                                        boundsInRoot = currentEntry.boundsInRoot,
                                        primary = currentEntry.primary,
                                        secondary = currentEntry.secondary,
                                        showingSecondary = true,
                                    ),
                                )
                                continue
                            }
                            val newDown =
                                event.changes.firstOrNull {
                                    it.id != activePointerId &&
                                        it.changedToDownIgnoreConsumed() &&
                                        !it.isConsumed
                                }
                            if (newDown != null) {
                                val rolloverTarget = resolveTargetKey(newDown.position)
                                if (rolloverTarget != null) {
                                    newDown.consume()
                                    if (secondaryTriggered && currentEntry.onLongTap != null) {
                                        currentEntry.onLongTap?.invoke(false)
                                    } else {
                                        currentEntry.onTap()
                                    }
                                    activePointerId = newDown.id
                                    currentId = rolloverTarget.first
                                    currentEntry = rolloverTarget.second
                                    activeKeyId = currentId
                                    stationaryAnchor = newDown.position
                                    stationarySinceMs = newDown.uptimeMillis
                                    lastTimeMs = newDown.uptimeMillis
                                    secondaryTriggered = false
                                    cancelled = true
                                    currentOnPreview(
                                        PressedKeyPreview(
                                            boundsInRoot = currentEntry.boundsInRoot,
                                            primary = currentEntry.primary,
                                            secondary = currentEntry.secondary,
                                            showingSecondary = false,
                                        ),
                                    )
                                    continue
                                }
                            }
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                            if (change == null) {
                                if (event.changes.none { it.pressed }) break
                                continue
                            }
                            if (change.isConsumed) break
                            lastTimeMs = change.uptimeMillis
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                change.consume()
                                cancelled = false
                                break
                            }
                            val target = resolveTargetKey(change.position)
                            if (target == null) {
                                break
                            }
                            if (target.first != currentId) {
                                currentId = target.first
                                currentEntry = target.second
                                activeKeyId = currentId
                                stationaryAnchor = change.position
                                stationarySinceMs = lastTimeMs
                                secondaryTriggered = false
                                currentOnPreview(
                                    PressedKeyPreview(
                                        boundsInRoot = currentEntry.boundsInRoot,
                                        primary = currentEntry.primary,
                                        secondary = currentEntry.secondary,
                                        showingSecondary = false,
                                    ),
                                )
                            } else {
                                if (!secondaryTriggered &&
                                    (change.position - stationaryAnchor).getDistance() > stationarySlopPx
                                ) {
                                    stationaryAnchor = change.position
                                    stationarySinceMs = lastTimeMs
                                }
                                if (hasSecondary &&
                                    !secondaryTriggered &&
                                    (lastTimeMs - stationarySinceMs) >= holdThresholdMs
                                ) {
                                    secondaryTriggered = true
                                    NiroBoardHaptics.secondary(haptics)
                                    currentOnPreview(
                                        PressedKeyPreview(
                                            boundsInRoot = currentEntry.boundsInRoot,
                                            primary = currentEntry.primary,
                                            secondary = currentEntry.secondary,
                                            showingSecondary = true,
                                        ),
                                    )
                                }
                            }
                        }
                    } finally {
                        activeKeyId = null
                        currentOnPreview(null)
                        if (!cancelled) {
                            if (secondaryTriggered && currentEntry.onLongTap != null) {
                                currentEntry.onLongTap?.invoke(false)
                            } else {
                                currentEntry.onTap()
                            }
                        }
                    }
                }
            }

    Column(
        modifier = arbiterModifier,
        verticalArrangement = Arrangement.spacedBy(metrics.rowGapDp),
    ) {
        if (punctuationLayer) {
            // Punctuation Row 1: 1..0
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowBounds[0] = it.boundsInRoot() }
                        .padding(horizontal = metrics.row1HorizontalDp),
            ) {
                for (key in NiroBoardController.punctRow1) {
                    val sec = key.secondary
                    PunctKeyButton(
                        key = key,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        rawFontScale = rawFontScale,
                        enabled = !isBusy,
                        pressed = activeKeyId == key.id,
                        rowIndex = 0,
                        keyEntries = keyEntries,
                        modifier = Modifier.weight(1f),
                        onTap = { currentOnRaw(key.insert, true) },
                        onLongTap = { emitHaptic -> sec?.let { currentOnRaw(it, emitHaptic) } },
                    )
                }
            }
            // Punctuation Row 2: . , ? ! ' - + * /
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowBounds[1] = it.boundsInRoot() }
                        .padding(horizontal = metrics.row2HorizontalDp),
            ) {
                for (key in NiroBoardController.punctRow2) {
                    val sec = key.secondary
                    PunctKeyButton(
                        key = key,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        rawFontScale = rawFontScale,
                        enabled = !isBusy,
                        pressed = activeKeyId == key.id,
                        rowIndex = 1,
                        keyEntries = keyEntries,
                        modifier = Modifier.weight(1f),
                        onTap = { currentOnRaw(key.insert, true) },
                        onLongTap = { emitHaptic -> sec?.let { currentOnRaw(it, emitHaptic) } },
                    )
                }
            }
            // Punctuation Row 3: ABC | ( ) : | = ` ↵ | ⌫
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowBounds[2] = it.boundsInRoot() }
                        .padding(horizontal = metrics.row3HorizontalDp),
            ) {
                val abcDesc = stringResource(R.string.chat_math_abc_desc)
                val abcInteraction = remember { MutableInteractionSource() }
                val abcPressed by abcInteraction.collectIsPressedAsState()
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_punct_abc")
                            .weight(1.25f)
                            .height(metrics.keyHeightDp)
                            .padding(1.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (abcPressed) KeyBgPressed else KeyBgUtility)
                            .border(
                                1.dp,
                                if (abcPressed) KeyBorderPressed else KeyBorderUtility,
                                RoundedCornerShape(7.dp),
                            ).clickable(
                                interactionSource = abcInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = { currentOnTogglePunct() },
                            ).semantics { contentDescription = abcDesc },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.chat_math_abc),
                        style =
                            centeredTextStyle(
                                fontSize = if (metrics.compact) 8.5.sp else 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7EE6CC),
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                for (key in NiroBoardController.punctRow3) {
                    val sec = key.secondary
                    PunctKeyButton(
                        key = key,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        rawFontScale = rawFontScale,
                        enabled = !isBusy,
                        pressed = activeKeyId == key.id,
                        rowIndex = 2,
                        keyEntries = keyEntries,
                        modifier = Modifier.weight(1f),
                        onTap = { currentOnRaw(key.insert, true) },
                        onLongTap = { emitHaptic -> sec?.let { currentOnRaw(it, emitHaptic) } },
                    )
                }
                RepeatableUtilityKey(
                    symbol = "⌫",
                    desc = delLabel,
                    tag = "niroboard_backspace",
                    heightDp = metrics.keyHeightDp,
                    cornerRadiusDp = 7.dp,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1.25f),
                    stateDesc = stringResource(R.string.chat_math_swipe_backspace),
                    onAction = { currentOnBackspace() },
                    onRepeatStep = { currentOnRepeatBackspace(it) },
                    onSwipeLeft = { currentOnSwipeLeftBackspace() },
                    onRepeatGestureStart = { currentOnRepeatStart() },
                    onRepeatGestureEnd = { currentOnRepeatEnd() },
                )
            }
        } else {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowBounds[0] = it.boundsInRoot() }
                        .padding(horizontal = metrics.row1HorizontalDp),
            ) {
                for (key in NiroBoardController.qwertyRow1) {
                    AlphabetLetterKey(
                        key = key,
                        effectiveShift = effectiveShift,
                        inMathMode = inMathMode,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        rawFontScale = rawFontScale,
                        enabled = !isBusy,
                        pressed = activeKeyId == key.id,
                        rowIndex = 0,
                        keyEntries = keyEntries,
                        modifier = Modifier.weight(1f),
                        onTap = { currentOnLetter(key.char) },
                        onLongTap = { emitHaptic ->
                            val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
                            if (mathSec != null) {
                                currentOnMathSec(mathSec, emitHaptic)
                            } else {
                                key.secondary?.let { currentOnRaw(it, emitHaptic) }
                            }
                        },
                    )
                }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowBounds[1] = it.boundsInRoot() }
                        .padding(horizontal = metrics.row2HorizontalDp),
            ) {
                for (key in NiroBoardController.qwertyRow2) {
                    AlphabetLetterKey(
                        key = key,
                        effectiveShift = effectiveShift,
                        inMathMode = inMathMode,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        rawFontScale = rawFontScale,
                        enabled = !isBusy,
                        pressed = activeKeyId == key.id,
                        rowIndex = 1,
                        keyEntries = keyEntries,
                        modifier = Modifier.weight(1f),
                        onTap = { currentOnLetter(key.char) },
                        onLongTap = { emitHaptic ->
                            val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
                            if (mathSec != null) {
                                currentOnMathSec(mathSec, emitHaptic)
                            } else {
                                key.secondary?.let { currentOnRaw(it, emitHaptic) }
                            }
                        },
                    )
                }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowBounds[2] = it.boundsInRoot() }
                        .padding(horizontal = metrics.row3HorizontalDp),
            ) {
                ShiftKeyButton(
                    active = effectiveShift != ShiftMode.OFF,
                    locked = lockedShift,
                    desc = shiftLabel,
                    stateDesc = shiftState,
                    longClickLabel = shiftLockAction,
                    heightDp = metrics.keyHeightDp,
                    modifier = Modifier.weight(1.25f),
                    onTap = { currentOnToggleShift(false) },
                    onLongTap = { currentOnToggleShift(true) },
                )
                for (key in NiroBoardController.qwertyRow3) {
                    AlphabetLetterKey(
                        key = key,
                        effectiveShift = effectiveShift,
                        inMathMode = inMathMode,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        rawFontScale = rawFontScale,
                        enabled = !isBusy,
                        pressed = activeKeyId == key.id,
                        rowIndex = 2,
                        keyEntries = keyEntries,
                        modifier = Modifier.weight(1f),
                        onTap = { currentOnLetter(key.char) },
                        onLongTap = { emitHaptic ->
                            val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
                            if (mathSec != null) {
                                currentOnMathSec(mathSec, emitHaptic)
                            } else {
                                key.secondary?.let { currentOnRaw(it, emitHaptic) }
                            }
                        },
                    )
                }
                RepeatableUtilityKey(
                    symbol = "⌫",
                    desc = delLabel,
                    tag = "niroboard_backspace",
                    heightDp = metrics.keyHeightDp,
                    cornerRadiusDp = 7.dp,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1.25f),
                    stateDesc = stringResource(R.string.chat_math_swipe_backspace),
                    onAction = { currentOnBackspace() },
                    onRepeatStep = { currentOnRepeatBackspace(it) },
                    onSwipeLeft = { currentOnSwipeLeftBackspace() },
                    onRepeatGestureStart = { currentOnRepeatStart() },
                    onRepeatGestureEnd = { currentOnRepeatEnd() },
                )
            }
        }
    }
}

@Composable
private fun KeyPreviewPopupOverlay(
    activePreview: PressedKeyPreview?,
    rootOriginInRoot: Offset,
    rootSizePx: IntSize,
    watchMetrics: WatchMetrics,
    compact: Boolean,
    density: Density,
) {
    if (activePreview == null || activePreview.boundsInRoot.isEmpty || rootSizePx.width <= 0) return
    val shownGlyph =
        if (activePreview.showingSecondary && activePreview.secondary != null) {
            activePreview.secondary
        } else {
            activePreview.primary
        }
    val extraWide = shownGlyph.length >= 3
    val popupWidthDp = (if (compact) 32.dp else 36.dp) + if (extraWide) 14.dp else 0.dp
    val popupHeightDp = if (compact) 34.dp else 38.dp
    val popupWidthPx = with(density) { popupWidthDp.toPx() }
    val popupHeightPx = with(density) { popupHeightDp.toPx() }
    val gapPx = with(density) { 4.dp.toPx() }
    val relTop = activePreview.boundsInRoot.top - rootOriginInRoot.y
    val relCenterX =
        (activePreview.boundsInRoot.left - rootOriginInRoot.x) + activePreview.boundsInRoot.width * 0.5f
    val popupTopPx = (relTop - popupHeightPx - gapPx).coerceAtLeast(gapPx)
    val rootWidthPx = rootSizePx.width.toFloat()
    val chordPx =
        if (watchMetrics.isRound) {
            val d = minOf(watchMetrics.widthDp, watchMetrics.heightDp).toFloat()
            val topDp = with(density) { popupTopPx.toDp().value }
            val safeChordDp =
                minOf(
                    chordWidthDp(d, topDp),
                    chordWidthDp(d, topDp + popupHeightDp.value),
                )
            with(density) { (safeChordDp - 4f).coerceAtLeast(popupWidthDp.value).dp.toPx() }
        } else {
            rootWidthPx
        }
    val minX = ((rootWidthPx - chordPx) * 0.5f).coerceAtLeast(0f)
    val maxX = ((rootWidthPx + chordPx) * 0.5f - popupWidthPx).coerceAtLeast(minX)
    val popupLeftPx = (relCenterX - popupWidthPx * 0.5f).coerceIn(minX, maxX)
    val glyphColor =
        if (activePreview.showingSecondary && activePreview.secondary != null) {
            Color(0xFF7EE6CC)
        } else {
            Color.White
        }
    val popupFontSp =
        when {
            shownGlyph.length <= 1 -> if (compact) 17.sp else 19.sp
            shownGlyph.length == 2 -> if (compact) 14.sp else 16.sp
            shownGlyph.length == 3 -> if (compact) 12.sp else 13.sp
            else -> if (compact) 10.sp else 11.sp
        }
    Box(
        modifier =
            Modifier
                .offset { IntOffset(popupLeftPx.roundToInt(), popupTopPx.roundToInt()) }
                .zIndex(10f)
                .testTag("niroboard_key_popup")
                .size(popupWidthDp, popupHeightDp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF1F2D3A))
                .border(1.5.dp, KeyBorderPressed, RoundedCornerShape(9.dp))
                .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = shownGlyph,
            style =
                centeredTextStyle(
                    fontSize = popupFontSp,
                    fontWeight = FontWeight.Bold,
                    color = glyphColor,
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(y = opticalYOffsetDp(shownGlyph)),
        )
        if (!activePreview.showingSecondary && activePreview.secondary != null) {
            Text(
                text = activePreview.secondary,
                style = centeredTextStyle(8.sp, FontWeight.Medium, Color(0xFF9BA5AE)),
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 3.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun DraftPreviewBox(
    text: String,
    caret: Int,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    heightDp: Dp,
    notice: String,
    onDismissNotice: () -> Unit,
    onReviewDraft: () -> Unit,
    modifier: Modifier = Modifier,
    rawDensity: Density = LocalDensity.current,
) {
    CompositionLocalProvider(LocalDensity provides rawDensity) {
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        val monoStyle =
            remember(fontSize, lineHeight) {
                TextStyle(fontSize = fontSize, lineHeight = lineHeight, fontFamily = FontFamily.Monospace)
            }
        if (notice.isNotEmpty()) {
            val dismissDesc = stringResource(R.string.chat_math_dismiss_notice)
            Box(
                modifier =
                    modifier
                        .testTag("niroboard_notice")
                        .height(heightDp)
                        .border(1.dp, Color(0xFFFF8A80), RoundedCornerShape(10.dp))
                        .background(Color(0xFF2B1214), RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onDismissNotice)
                        .semantics { contentDescription = "$notice. $dismissDesc" }
                        .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = notice,
                    color = Color(0xFFFF8A80),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            return@CompositionLocalProvider
        }
        val draftLabel = stringResource(R.string.chat_math_draft_preview)
        val reviewDesc = stringResource(R.string.chat_math_review_open)
        val canReview = text.isNotEmpty()
        BoxWithConstraints(
            modifier =
                modifier
                    .testTag("niroboard_draft")
                    .height(heightDp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF2B3847), RoundedCornerShape(10.dp))
                    .background(Color(0xFF151B22), RoundedCornerShape(10.dp))
                    .clickable(enabled = canReview, role = Role.Button, onClick = onReviewDraft)
                    .semantics {
                        contentDescription = if (canReview) "$draftLabel, $reviewDesc" else draftLabel
                    }.padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val cueReserveDp = if (canReview) 8.dp else 0.dp
            val innerWidthPx = with(density) { (maxWidth - 8.dp - cueReserveDp).toPx().coerceAtLeast(1f) }
            val fontScale = density.fontScale
            val indexedWin =
                remember(text, caret, innerWidthPx, fontScale, density.density) {
                    computePixelPreviewWindowIndexed(text, caret, innerWidthPx, textMeasurer, monoStyle)
                }
            val matchPair =
                remember(text, caret) {
                    MathPaletteEditor.matchingDelimiterPair(text, caret)
                }
            val highlightIndices =
                remember(text, matchPair) {
                    buildDelimiterHighlightSet(text, matchPair)
                }
            val draftAnnotated =
                remember(indexedWin, highlightIndices) {
                    annotatedDraftPreview(indexedWin, highlightIndices)
                }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = draftAnnotated,
                    style = monoStyle,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f),
                )
                if (canReview) {
                    val hasOverflow =
                        indexedWin.window.prefixEllipsis || indexedWin.window.suffixEllipsis
                    Text(
                        text = "▾",
                        style =
                            centeredTextStyle(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (hasOverflow) Color(0xFF7EE6CC) else Color(0xFF6D7C8C),
                            ),
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GridKeyCap(
    primaryLabel: String,
    secondaryHint: String?,
    fontSize: TextUnit,
    heightDp: Dp,
    highlighted: Boolean,
    secondaryHintColor: Color,
    cornerRadiusDp: Dp,
    outerPaddingDp: Dp,
    normalBorderColor: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadiusDp)
    Box(
        modifier =
            modifier
                .height(heightDp)
                .padding(outerPaddingDp)
                .clip(shape)
                .background(if (highlighted) KeyBgPressed else KeyBgNormal)
                .border(
                    1.dp,
                    if (highlighted) KeyBorderPressed else normalBorderColor,
                    shape,
                ).padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = primaryLabel,
            style = centeredTextStyle(fontSize = fontSize, fontWeight = FontWeight.Medium, color = Color.White),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .padding(top = if (secondaryHint != null) 2.dp else 0.dp)
                    .offset(y = opticalYOffsetDp(primaryLabel)),
        )
        if (secondaryHint != null) {
            val hintEndPadding = if (cornerRadiusDp >= 9.dp) 4.5.dp else 2.dp
            val hintTopPadding = if (cornerRadiusDp >= 9.dp) 1.5.dp else 0.5.dp
            Text(
                text = secondaryHint,
                style = centeredTextStyle(7.sp, FontWeight.Normal, secondaryHintColor),
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = hintEndPadding, top = hintTopPadding),
            )
        }
    }
}

@Composable
private fun TouchPreviewKeySurface(
    tag: String,
    primaryLabel: String,
    secondaryHint: String?,
    secondaryActionDesc: String?,
    fontSize: TextUnit,
    heightDp: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    contentDesc: String = primaryLabel,
    secondaryHintColor: Color = Color(0xFF9BA5AE),
    cornerRadiusDp: Dp = 7.dp,
    outerPaddingDp: Dp = 1.dp,
    normalBorderColor: Color = KeyBorderAlpha,
    allowScrollPassthrough: Boolean = false,
    onPreviewChange: (PressedKeyPreview?) -> Unit,
    onTap: () -> Unit,
    onLongTap: ((emitHaptic: Boolean) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentTap by rememberUpdatedState(onTap)
    val currentLongTap by rememberUpdatedState(onLongTap)
    val currentPreviewChange by rememberUpdatedState(onPreviewChange)
    val currentPrimary by rememberUpdatedState(primaryLabel)
    val currentSecondary by rememberUpdatedState(secondaryHint)
    val boundsHolder = remember { BoundsHolder() }
    var pressed by remember(enabled) { mutableStateOf(false) }

    val highlighted = pressed && enabled
    GridKeyCap(
        primaryLabel = primaryLabel,
        secondaryHint = secondaryHint,
        fontSize = fontSize,
        heightDp = heightDp,
        highlighted = highlighted,
        secondaryHintColor = secondaryHintColor,
        cornerRadiusDp = cornerRadiusDp,
        outerPaddingDp = outerPaddingDp,
        normalBorderColor = normalBorderColor,
        modifier =
            modifier
                .testTag(tag)
                .onGloballyPositioned { boundsHolder.rect = it.boundsInRoot() }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = contentDesc
                    if (!enabled) {
                        disabled()
                    } else {
                        onClick {
                            currentTap()
                            true
                        }
                        if (secondaryHint != null && currentLongTap != null) {
                            onLongClick(label = secondaryActionDesc) {
                                currentLongTap?.invoke(true)
                                true
                            }
                        }
                    }
                }.pointerInput(enabled, allowScrollPassthrough) {
                    if (!enabled) return@pointerInput
                    val slopPx = with(density) { 18.dp.toPx() }
                    val scrollTouchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (down.isConsumed) return@awaitEachGesture
                        if (!allowScrollPassthrough) {
                            down.consume()
                        }
                        val downPos = down.position
                        pressed = true
                        val hasSecondary = currentSecondary != null && currentLongTap != null
                        val holdThresholdMs = 380L
                        var secondaryTriggered = false
                        var lastEventTimeMs = down.uptimeMillis
                        currentPreviewChange(
                            PressedKeyPreview(
                                boundsInRoot = boundsHolder.rect,
                                primary = currentPrimary,
                                secondary = currentSecondary,
                                showingSecondary = false,
                            ),
                        )
                        var cancelled = true
                        try {
                            while (true) {
                                val event =
                                    if (hasSecondary && !secondaryTriggered) {
                                        val elapsed = lastEventTimeMs - down.uptimeMillis
                                        val remainingMs = (holdThresholdMs - elapsed).coerceAtLeast(1L)
                                        this@awaitEachGesture.withTimeoutOrNull(remainingMs) {
                                            awaitPointerEvent()
                                        }
                                    } else {
                                        awaitPointerEvent()
                                    }
                                if (event == null) {
                                    secondaryTriggered = true
                                    NiroBoardHaptics.secondary(haptics)
                                    currentPreviewChange(
                                        PressedKeyPreview(
                                            boundsInRoot = boundsHolder.rect,
                                            primary = currentPrimary,
                                            secondary = currentSecondary,
                                            showingSecondary = true,
                                        ),
                                    )
                                    continue
                                }
                                val change =
                                    event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null || change.isConsumed) break
                                lastEventTimeMs = change.uptimeMillis
                                if (hasSecondary &&
                                    !secondaryTriggered &&
                                    (lastEventTimeMs - down.uptimeMillis) >= holdThresholdMs
                                ) {
                                    secondaryTriggered = true
                                    NiroBoardHaptics.secondary(haptics)
                                    currentPreviewChange(
                                        PressedKeyPreview(
                                            boundsInRoot = boundsHolder.rect,
                                            primary = currentPrimary,
                                            secondary = currentSecondary,
                                            showingSecondary = true,
                                        ),
                                    )
                                }
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    if (!change.isConsumed) {
                                        change.consume()
                                        cancelled = false
                                    }
                                    break
                                }
                                val pos = change.position
                                if (allowScrollPassthrough) {
                                    if ((pos - downPos).getDistance() > scrollTouchSlopPx) {
                                        break
                                    }
                                } else if (pos.x < -slopPx ||
                                    pos.x > size.width + slopPx ||
                                    pos.y < -slopPx ||
                                    pos.y > size.height + slopPx
                                ) {
                                    break
                                }
                            }
                        } finally {
                            pressed = false
                            currentPreviewChange(null)
                            if (!cancelled) {
                                if (secondaryTriggered && hasSecondary) {
                                    currentLongTap?.invoke(false)
                                } else {
                                    currentTap()
                                }
                            }
                        }
                    }
                },
    )
}

@Composable
private fun AlphabetLetterKey(
    key: AlphabetKey,
    effectiveShift: ShiftMode,
    inMathMode: Boolean,
    heightDp: Dp,
    compact: Boolean,
    rawFontScale: Float,
    enabled: Boolean,
    pressed: Boolean,
    rowIndex: Int,
    keyEntries: MutableMap<String, Pair<Int, GridKeyEntry>>,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongTap: (emitHaptic: Boolean) -> Unit,
) {
    val shown = NiroBoardController.applyShift(key.char, effectiveShift).toString()
    val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
    val effectiveSecondary = mathSec?.label ?: key.secondary
    val secondaryActionDesc =
        effectiveSecondary?.let { stringResource(R.string.chat_math_key_secondary_action, it) }
    val secondaryHint = effectiveSecondary?.takeUnless { compact && rawFontScale > 1.2f }
    val hintColor = if (mathSec != null) Color(0xCC7EE6CC) else Color(0xFF9BA5AE)

    val currentTap by rememberUpdatedState(onTap)
    val currentLongTap by rememberUpdatedState(onLongTap)
    val entry = remember(key.id) { GridKeyEntry() }
    entry.primary = shown
    entry.secondary = effectiveSecondary
    entry.onTap = { currentTap() }
    entry.onLongTap = if (effectiveSecondary != null) ({ emitHaptic -> currentLongTap(emitHaptic) }) else null
    keyEntries[key.id] = rowIndex to entry
    DisposableEffect(key.id) {
        onDispose { keyEntries.remove(key.id) }
    }

    GridKeyCap(
        primaryLabel = shown,
        secondaryHint = secondaryHint,
        fontSize = if (compact || rawFontScale > 1.15f) 11.5.sp else 13.sp,
        heightDp = heightDp,
        highlighted = pressed && enabled,
        secondaryHintColor = hintColor,
        cornerRadiusDp = 7.dp,
        outerPaddingDp = 1.dp,
        normalBorderColor = KeyBorderAlpha,
        modifier =
            modifier
                .testTag("niroboard_alpha_${key.id}")
                .onGloballyPositioned { entry.boundsInRoot = it.boundsInRoot() }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = shown
                    if (!enabled) {
                        disabled()
                    } else {
                        onClick {
                            currentTap()
                            true
                        }
                        if (effectiveSecondary != null) {
                            onLongClick(label = secondaryActionDesc) {
                                currentLongTap(true)
                                true
                            }
                        }
                    }
                },
    )
}

@Composable
private fun PunctKeyButton(
    key: PunctKey,
    heightDp: Dp,
    compact: Boolean,
    rawFontScale: Float,
    enabled: Boolean,
    pressed: Boolean,
    rowIndex: Int,
    keyEntries: MutableMap<String, Pair<Int, GridKeyEntry>>,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongTap: (emitHaptic: Boolean) -> Unit,
) {
    val secondaryActionDesc =
        key.secondary?.let { stringResource(R.string.chat_math_key_secondary_action, it) }
    val currentTap by rememberUpdatedState(onTap)
    val currentLongTap by rememberUpdatedState(onLongTap)
    val entry = remember(key.id) { GridKeyEntry() }
    entry.primary = key.label
    entry.secondary = key.secondary
    entry.onTap = { currentTap() }
    entry.onLongTap = if (key.secondary != null) ({ emitHaptic -> currentLongTap(emitHaptic) }) else null
    keyEntries[key.id] = rowIndex to entry
    DisposableEffect(key.id) {
        onDispose { keyEntries.remove(key.id) }
    }

    GridKeyCap(
        primaryLabel = key.label,
        secondaryHint = key.secondary,
        fontSize = if (compact || rawFontScale > 1.15f) 11.5.sp else 13.sp,
        heightDp = heightDp,
        highlighted = pressed && enabled,
        secondaryHintColor = Color(0xFF9BA5AE),
        cornerRadiusDp = 7.dp,
        outerPaddingDp = 1.dp,
        normalBorderColor = KeyBorderAlpha,
        modifier =
            modifier
                .testTag("niroboard_alpha_${key.id}")
                .onGloballyPositioned { entry.boundsInRoot = it.boundsInRoot() }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = key.label
                    if (!enabled) {
                        disabled()
                    } else {
                        onClick {
                            currentTap()
                            true
                        }
                        if (key.secondary != null) {
                            onLongClick(label = secondaryActionDesc) {
                                currentLongTap(true)
                                true
                            }
                        }
                    }
                },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShiftKeyButton(
    active: Boolean,
    locked: Boolean,
    desc: String,
    stateDesc: String,
    longClickLabel: String,
    heightDp: Dp,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongTap: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier =
            modifier
                .testTag("niroboard_alpha_shift")
                .height(heightDp)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onTap,
                    onLongClick = onLongTap,
                    onLongClickLabel = longClickLabel,
                ).semantics {
                    contentDescription = desc
                    stateDescription = stateDesc
                }.padding(1.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(
                    when {
                        pressed -> KeyBgPressed
                        active -> Color(0xFF0E3A34)
                        else -> KeyBgUtility
                    },
                ).border(
                    1.dp,
                    when {
                        pressed || locked -> KeyBorderPressed
                        active -> Color(0xFF2D7F6F)
                        else -> KeyBorderUtility
                    },
                    RoundedCornerShape(7.dp),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (locked) "⇪" else "⇧",
            style =
                centeredTextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active || pressed) Color(0xFF7EE6CC) else Color.White,
                ),
            maxLines = 1,
        )
    }
}

@Composable
private fun VoiceInputButton(
    sizeDp: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val desc = stringResource(R.string.chat_composer_voice_desc)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier =
            Modifier
                .testTag("niroboard_voice")
                .size(sizeDp)
                .alpha(if (enabled) 1f else 0.35f)
                .clip(CircleShape)
                .background(if (pressed && enabled) KeyBgPressed else KeyBgChrome)
                .border(1.dp, if (pressed && enabled) KeyBorderPressed else KeyBorderChrome, CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_mic),
            contentDescription = null,
            modifier = Modifier.size(sizeDp * 0.56f),
            colorFilter = ColorFilter.tint(Color(0xFF7EE6CC)),
        )
    }
}

@Composable
private fun EditTruncateBanner(
    count: Int,
    horizontalPaddingDp: Dp,
    heightDp: Dp,
) {
    val text = pluralStringResource(R.plurals.chat_edit_truncation_warning, count, count)
    Box(
        modifier =
            Modifier
                .testTag("niroboard_edit_truncate_warning")
                .fillMaxWidth()
                .padding(horizontal = horizontalPaddingDp)
                .height(heightDp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF281F10))
                .border(1.dp, Color(0xFF7D5D28), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = centeredTextStyle(8.5.sp, FontWeight.Medium, Color(0xFFFFCA7A)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GboardFallbackButton(
    sizeDp: Dp,
    onClick: () -> Unit,
) {
    val desc = stringResource(R.string.chat_math_gboard_desc)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier =
            Modifier
                .testTag("niroboard_gboard")
                .size(sizeDp)
                .clip(CircleShape)
                .background(if (pressed) KeyBgPressed else KeyBgChrome)
                .border(1.dp, if (pressed) KeyBorderPressed else KeyBorderChrome, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⌨",
            style = centeredTextStyle(11.sp, FontWeight.Medium, Color(0xFFD0D8E2)),
            maxLines = 1,
        )
    }
}

@Composable
private fun ScaledMathCanvas(
    drawable: Drawable,
    source: String,
    maxHeightPx: Float,
) {
    val density = LocalDensity.current
    val description = LocalResources.current.getString(R.string.renderer_math_description, source)
    val rawW = drawable.intrinsicWidth.coerceAtLeast(1)
    val rawH = drawable.intrinsicHeight.coerceAtLeast(1)
    val scale = minOf(1f, maxHeightPx / rawH.toFloat())
    val scaledW = (rawW * scale).roundToInt().coerceAtLeast(1)
    val scaledH = (rawH * scale).roundToInt().coerceAtLeast(1)
    Canvas(
        Modifier
            .size(
                with(density) { scaledW.toDp() },
                with(density) { scaledH.toDp() },
            ).semantics { contentDescription = description },
    ) {
        val native = drawContext.canvas.nativeCanvas
        val saveCount = native.save()
        try {
            native.scale(scale, scale)
            drawable.setBounds(0, 0, rawW, rawH)
            drawable.draw(native)
        } finally {
            native.restoreToCount(saveCount)
        }
    }
}

private fun opticalYOffsetDp(symbol: String): Dp =
    when (symbol) {
        "←", "→", "⇤", "⇥" -> (-1.5).dp
        "↵" -> (-1).dp
        else -> 0.dp
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UndoRedoUtilityKey(
    desc: String,
    redoDesc: String,
    tag: String,
    heightDp: Dp,
    canUndo: Boolean,
    canRedo: Boolean,
    modifier: Modifier = Modifier,
    outerPaddingDp: Dp = 1.dp,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    val enabled = canUndo || canRedo
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlighted = pressed && enabled
    val shape = RoundedCornerShape(heightDp / 2)
    Box(
        modifier =
            modifier
                .testTag(tag)
                .height(heightDp)
                .alpha(if (enabled) 1f else 0.35f)
                .combinedClickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = { if (canUndo) onUndo() },
                    onLongClick = if (canRedo) onRedo else null,
                    onLongClickLabel = if (canRedo) redoDesc else null,
                ).semantics {
                    contentDescription = desc
                    if (canRedo) {
                        stateDescription = redoDesc
                    }
                }.padding(outerPaddingDp)
                .clip(shape)
                .background(if (highlighted) KeyBgPressed else KeyBgUtility)
                .border(1.dp, if (highlighted) KeyBorderPressed else KeyBorderUtility, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "↶",
            style = centeredTextStyle(13.sp, FontWeight.Medium, Color.White),
            maxLines = 1,
        )
        if (canRedo) {
            Text(
                text = "↷",
                style = centeredTextStyle(7.sp, FontWeight.Bold, Color(0xCC7EE6CC)),
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 3.dp, top = 1.dp),
            )
        }
    }
}

@Composable
private fun LatexMacroAutocompleteRow(
    matches: List<LatexMacroEntry>,
    heightDp: Dp,
    horizontalPaddingDp: Dp,
    enabled: Boolean,
    onSelect: (LatexMacroEntry) -> Unit,
) {
    val shape = RoundedCornerShape(heightDp / 2)
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(matches) {
        runCatching { focusRequester.requestFocus() }
    }
    val labeledMatches =
        remember(matches) {
            val baseLabels =
                matches.map { entry ->
                    if (entry.label.isNotEmpty() &&
                        entry.label.length <= 2 &&
                        entry.label != entry.command.removePrefix("\\")
                    ) {
                        "${entry.command} ${entry.label}"
                    } else {
                        entry.command
                    }
                }
            val baseCounts = baseLabels.groupingBy { it }.eachCount()
            val seenLabels = HashSet<String>(matches.size)
            matches.mapIndexed { idx, entry ->
                val base = baseLabels[idx]
                val candidate =
                    if ((baseCounts[base] ?: 0) <= 1) {
                        base
                    } else {
                        val suffix =
                            entry.insert
                                .removePrefix(entry.command)
                                .trim()
                                .takeIf { it.isNotEmpty() && !base.endsWith(it) }
                                ?: entry.label.takeIf { it.isNotEmpty() && !base.endsWith(it) }
                                ?: entry.id
                                    .removePrefix(entry.command)
                                    .removePrefix("_")
                                    .takeIf { it.isNotEmpty() }
                        if (suffix != null) "$base ($suffix)" else "$base #${idx + 1}"
                    }
                var finalLabel = candidate
                if (!seenLabels.add(finalLabel)) {
                    var n = 2
                    while (!seenLabels.add("$candidate #$n")) n++
                    finalLabel = "$candidate #$n"
                }
                entry to finalLabel
            }
        }
    LazyRow(
        state = listState,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(heightDp)
                .padding(horizontal = horizontalPaddingDp)
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    val delta =
                        if (event.verticalScrollPixels != 0f) {
                            event.verticalScrollPixels
                        } else {
                            event.horizontalScrollPixels
                        }
                    if (delta != 0f) {
                        scope.launch { listState.scrollBy(delta) }
                    }
                    true
                },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = labeledMatches,
            key = { it.first.id },
        ) { (entry, displayText) ->
            val desc = stringResource(R.string.chat_math_macro_complete, entry.command)
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            Box(
                modifier =
                    Modifier
                        .testTag("macro_chip_${entry.id}")
                        .height(heightDp)
                        .padding(vertical = 1.dp)
                        .clip(shape)
                        .background(if (pressed && enabled) KeyBgPressed else Color(0xFF0E3A34))
                        .border(
                            1.dp,
                            if (pressed && enabled) KeyBorderPressed else Color(0xFF2D7F6F),
                            shape,
                        ).clickable(
                            enabled = enabled,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = { onSelect(entry) },
                        ).semantics { contentDescription = desc }
                        .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = displayText,
                    style = centeredTextStyle(10.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EnvActionChip(
    symbol: String,
    desc: String,
    tag: String,
    heightDp: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    outerPaddingDp: Dp = 1.dp,
    minWidthDp: Dp = 24.dp,
    horizontalPaddingDp: Dp = 5.dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(heightDp / 2)
    Box(
        modifier =
            modifier
                .testTag(tag)
                .widthIn(min = minWidthDp)
                .height(heightDp)
                .padding(outerPaddingDp)
                .clip(shape)
                .background(if (pressed && enabled) KeyBgPressed else Color(0xFF14272B))
                .border(
                    1.dp,
                    if (pressed && enabled) KeyBorderPressed else Color(0xFF2D7F6F),
                    shape,
                ).clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = desc }
                .padding(horizontal = horizontalPaddingDp),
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

private enum class SpaceGestureMode {
    PENDING,
    SCRUBBING,
    NEWLINE,
}

@Composable
private fun ScrubbableSpacebarKey(
    spaceLabel: String,
    enterLabel: String,
    scrubHint: String,
    heightDp: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPreviewChange: (PressedKeyPreview?) -> Unit,
    onSpacePress: () -> Unit,
    onNewlinePress: (emitHaptic: Boolean) -> Unit,
    onScrubCaret: (Int) -> Unit,
    onScrubStart: () -> Unit,
    onScrubEnd: () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentSpace by rememberUpdatedState(onSpacePress)
    val currentNewline by rememberUpdatedState(onNewlinePress)
    val currentScrub by rememberUpdatedState(onScrubCaret)
    val currentScrubStart by rememberUpdatedState(onScrubStart)
    val currentScrubEnd by rememberUpdatedState(onScrubEnd)
    val currentPreview by rememberUpdatedState(onPreviewChange)
    val boundsHolder = remember { BoundsHolder() }
    var pressed by remember(enabled) { mutableStateOf(false) }

    Box(
        modifier =
            modifier
                .testTag("niroboard_alpha_space")
                .height(heightDp)
                .onGloballyPositioned { boundsHolder.rect = it.boundsInRoot() }
                .clip(RoundedCornerShape(999.dp))
                .background(if (pressed && enabled) KeyBgPressed else KeyBgNormal)
                .border(
                    1.dp,
                    if (pressed && enabled) KeyBorderPressed else KeyBorderNormal,
                    RoundedCornerShape(999.dp),
                ).semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = spaceLabel
                    stateDescription = scrubHint
                    if (!enabled) {
                        disabled()
                    } else {
                        onClick {
                            currentSpace()
                            true
                        }
                        onLongClick(label = enterLabel) {
                            currentNewline(true)
                            true
                        }
                    }
                }.pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val dragSlopPx = with(density) { 8.dp.toPx() }
                    val stepPx = with(density) { 10.dp.toPx() }
                    val longPressMs = 420L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (down.isConsumed) return@awaitEachGesture
                        down.consume()
                        pressed = true
                        var mode = SpaceGestureMode.PENDING
                        var scrubAccumPx = 0f
                        var lastX = down.position.x
                        var lastTimeMs = down.uptimeMillis
                        var cancelled = true
                        try {
                            while (true) {
                                val event =
                                    if (mode == SpaceGestureMode.PENDING) {
                                        val elapsed = lastTimeMs - down.uptimeMillis
                                        val remainingMs = (longPressMs - elapsed).coerceAtLeast(1L)
                                        withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                                    } else {
                                        awaitPointerEvent()
                                    }
                                if (event == null) {
                                    mode = SpaceGestureMode.NEWLINE
                                    NiroBoardHaptics.secondary(haptics)
                                    currentPreview(
                                        PressedKeyPreview(
                                            boundsInRoot = boundsHolder.rect,
                                            primary = "↵",
                                            secondary = null,
                                            showingSecondary = true,
                                        ),
                                    )
                                    continue
                                }
                                val change =
                                    event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null || change.isConsumed) break
                                lastTimeMs = change.uptimeMillis
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    change.consume()
                                    cancelled = false
                                    break
                                }
                                val dxTotal = change.position.x - down.position.x
                                if (mode == SpaceGestureMode.PENDING) {
                                    if (abs(dxTotal) > dragSlopPx) {
                                        mode = SpaceGestureMode.SCRUBBING
                                        currentScrubStart()
                                        scrubAccumPx = dxTotal
                                        while (abs(scrubAccumPx) >= stepPx) {
                                            val dir = if (scrubAccumPx > 0f) 1 else -1
                                            currentScrub(dir)
                                            scrubAccumPx -= dir * stepPx
                                        }
                                    } else if ((lastTimeMs - down.uptimeMillis) >= longPressMs) {
                                        mode = SpaceGestureMode.NEWLINE
                                        NiroBoardHaptics.secondary(haptics)
                                        currentPreview(
                                            PressedKeyPreview(
                                                boundsInRoot = boundsHolder.rect,
                                                primary = "↵",
                                                secondary = null,
                                                showingSecondary = true,
                                            ),
                                        )
                                    }
                                } else if (mode == SpaceGestureMode.SCRUBBING) {
                                    change.consume()
                                    scrubAccumPx += (change.position.x - lastX)
                                    while (abs(scrubAccumPx) >= stepPx) {
                                        val dir = if (scrubAccumPx > 0f) 1 else -1
                                        currentScrub(dir)
                                        scrubAccumPx -= dir * stepPx
                                    }
                                }
                                lastX = change.position.x
                            }
                        } finally {
                            pressed = false
                            currentPreview(null)
                            if (mode == SpaceGestureMode.SCRUBBING) {
                                currentScrubEnd()
                            }
                            if (!cancelled) {
                                when (mode) {
                                    SpaceGestureMode.PENDING -> currentSpace()
                                    SpaceGestureMode.NEWLINE -> currentNewline(false)
                                    SpaceGestureMode.SCRUBBING -> Unit
                                }
                            }
                        }
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .width(18.dp)
                    .height(6.dp),
        ) {
            val stroke = 1.6.dp.toPx()
            val halfStroke = stroke * 0.5f
            val path =
                Path().apply {
                    moveTo(halfStroke, 0f)
                    lineTo(halfStroke, size.height - halfStroke)
                    lineTo(size.width - halfStroke, size.height - halfStroke)
                    lineTo(size.width - halfStroke, 0f)
                }
            drawPath(
                path = path,
                color = Color(0xFFD0D8E2),
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private enum class UtilityReleaseOutcome {
    RELEASED,
    SWIPE_LEFT,
    CANCELLED,
}

private suspend fun AwaitPointerEventScope.awaitUtilityReleaseOrSwipe(
    pointerId: PointerId,
    downPos: Offset,
    slopPx: Float,
    swipeLeftThresholdPx: Float?,
): UtilityReleaseOutcome {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
        if (change == null || change.isConsumed) return UtilityReleaseOutcome.CANCELLED
        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
            change.consume()
            return UtilityReleaseOutcome.RELEASED
        }
        val dx = change.position.x - downPos.x
        val dy = change.position.y - downPos.y
        if (swipeLeftThresholdPx != null && dx <= -swipeLeftThresholdPx && abs(dx) > abs(dy)) {
            change.consume()
            return UtilityReleaseOutcome.SWIPE_LEFT
        }
        if ((change.position - downPos).getDistance() > slopPx) {
            return UtilityReleaseOutcome.CANCELLED
        }
    }
}

@Composable
private fun RepeatableUtilityKey(
    symbol: String,
    desc: String,
    tag: String,
    heightDp: Dp,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Dp = heightDp / 2,
    outerPaddingDp: Dp = 1.dp,
    stateDesc: String? = null,
    enabled: Boolean = true,
    onAction: () -> Unit,
    onRepeatStep: ((repeatIndex: Int) -> Long)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    onRepeatGestureStart: () -> Unit = {},
    onRepeatGestureEnd: () -> Unit = {},
) {
    val density = LocalDensity.current
    val currentAction by rememberUpdatedState(onAction)
    val currentRepeatStep by rememberUpdatedState(onRepeatStep)
    val currentSwipeLeft by rememberUpdatedState(onSwipeLeft)
    val currentGestureStart by rememberUpdatedState(onRepeatGestureStart)
    val currentGestureEnd by rememberUpdatedState(onRepeatGestureEnd)
    val currentEnabled by rememberUpdatedState(enabled)
    var pressed by remember(enabled) { mutableStateOf(false) }
    val highlighted = pressed && enabled
    val shape = RoundedCornerShape(cornerRadiusDp)
    Box(
        modifier =
            modifier
                .testTag(tag)
                .height(heightDp)
                .alpha(if (enabled) 1f else 0.35f)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = desc
                    if (stateDesc != null) {
                        stateDescription = stateDesc
                    }
                    if (!enabled) {
                        disabled()
                    } else {
                        onClick {
                            currentAction()
                            true
                        }
                    }
                }.pointerInput(enabled, currentSwipeLeft != null) {
                    if (!enabled) return@pointerInput
                    val slopPx = maxOf(viewConfiguration.touchSlop, with(density) { 20.dp.toPx() })
                    val swipeLeftThresholdPx =
                        if (currentSwipeLeft != null) {
                            maxOf(viewConfiguration.touchSlop, with(density) { 16.dp.toPx() })
                        } else {
                            null
                        }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (down.isConsumed) return@awaitEachGesture
                        down.consume()
                        pressed = true
                        var repeatStarted = false
                        try {
                            val earlyOutcome =
                                withTimeoutOrNull(360L) {
                                    awaitUtilityReleaseOrSwipe(
                                        pointerId = down.id,
                                        downPos = down.position,
                                        slopPx = slopPx,
                                        swipeLeftThresholdPx = swipeLeftThresholdPx,
                                    )
                                }
                            if (earlyOutcome != null) {
                                when (earlyOutcome) {
                                    UtilityReleaseOutcome.RELEASED -> {
                                        if (currentEnabled) currentAction()
                                    }

                                    UtilityReleaseOutcome.SWIPE_LEFT -> {
                                        if (currentEnabled) currentSwipeLeft?.invoke()
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                            ch.consume()
                                            if (ch.changedToUpIgnoreConsumed() || !ch.pressed) break
                                        }
                                    }

                                    UtilityReleaseOutcome.CANCELLED -> {
                                        Unit
                                    }
                                }
                                return@awaitEachGesture
                            }
                            repeatStarted = true
                            currentGestureStart()
                            var repeatIndex = 0
                            while (currentEnabled) {
                                val delayMs =
                                    currentRepeatStep?.invoke(repeatIndex) ?: run {
                                        currentAction()
                                        65L
                                    }
                                repeatIndex++
                                val outcome =
                                    withTimeoutOrNull(delayMs) {
                                        awaitUtilityReleaseOrSwipe(
                                            pointerId = down.id,
                                            downPos = down.position,
                                            slopPx = slopPx,
                                            swipeLeftThresholdPx = null,
                                        )
                                    }
                                if (outcome != null) break
                            }
                        } finally {
                            pressed = false
                            if (repeatStarted) {
                                currentGestureEnd()
                            }
                        }
                    }
                }.padding(outerPaddingDp)
                .clip(shape)
                .background(if (highlighted) KeyBgPressed else KeyBgUtility)
                .border(1.dp, if (highlighted) KeyBorderPressed else KeyBorderUtility, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = centeredTextStyle(13.sp, FontWeight.Medium, Color.White),
            maxLines = 1,
            modifier = Modifier.offset(y = opticalYOffsetDp(symbol)),
        )
    }
}

private fun moveWordLeft(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val pos = value.selection.min.coerceIn(0, text.length)
    if (pos <= 0) return TextFieldValue(text, TextRange(0))
    val bi = BreakIterator.getWordInstance()
    bi.setText(text)
    var target = bi.preceding(pos)
    while (target != BreakIterator.DONE && target > 0 && text.substring(target, pos).isBlank()) {
        val prev = bi.preceding(target)
        if (prev == BreakIterator.DONE) break
        target = prev
    }
    val resolved = if (target == BreakIterator.DONE) 0 else target.coerceIn(0, text.length)
    return TextFieldValue(text, TextRange(resolved))
}

private fun moveWordRight(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val pos = value.selection.max.coerceIn(0, text.length)
    if (pos >= text.length) return TextFieldValue(text, TextRange(text.length))
    val bi = BreakIterator.getWordInstance()
    bi.setText(text)
    var prevEnd = pos
    var target = bi.following(pos)
    while (target != BreakIterator.DONE && target < text.length && text.substring(prevEnd, target).isBlank()) {
        prevEnd = target
        val next = bi.following(target)
        if (next == BreakIterator.DONE) break
        target = next
    }
    val resolved = if (target == BreakIterator.DONE) text.length else target.coerceIn(0, text.length)
    return TextFieldValue(text, TextRange(resolved))
}

private data class IndexedGraphemeToken(
    val display: String,
    val sourceStart: Int,
    val sourceEnd: Int,
)

private data class IndexedPreviewWindow(
    val window: PreviewWindow,
    val beforeTokens: List<IndexedGraphemeToken>,
    val afterTokens: List<IndexedGraphemeToken>,
)

private fun splitIndexedGraphemeDisplayTokens(
    text: String,
    rangeStart: Int,
    rangeEnd: Int,
): List<IndexedGraphemeToken> {
    if (rangeEnd <= rangeStart) return emptyList()
    val sub = text.substring(rangeStart, rangeEnd)
    val tokens = ArrayList<IndexedGraphemeToken>(sub.length)
    val bi = BreakIterator.getCharacterInstance()
    bi.setText(sub)
    var start = bi.first()
    var end = bi.next()
    while (end != BreakIterator.DONE) {
        val raw = sub.substring(start, end)
        val display = if (raw == "\n" || raw == "\r" || raw == "\r\n") "↵" else raw
        tokens += IndexedGraphemeToken(display, rangeStart + start, rangeStart + end)
        start = end
        end = bi.next()
    }
    return tokens
}

private fun buildDelimiterHighlightSet(
    text: String,
    pair: Pair<Int, Int>?,
): Set<Int> {
    if (pair == null) return emptySet()
    val set = HashSet<Int>(4)
    val (openIdx, closeIdx) = pair
    if (openIdx in text.indices) {
        set.add(openIdx)
        if (text[openIdx] == '$' &&
            openIdx + 1 in text.indices &&
            text[openIdx + 1] == '$' &&
            closeIdx - openIdx >= 3 &&
            text.getOrNull(closeIdx) == '$' &&
            text.getOrNull(closeIdx - 1) == '$'
        ) {
            set.add(openIdx + 1)
            set.add(closeIdx - 1)
        }
    }
    if (closeIdx in text.indices) {
        set.add(closeIdx)
    }
    return set
}

private fun computePixelPreviewWindowIndexed(
    text: String,
    caret: Int,
    innerWidthPx: Float,
    textMeasurer: TextMeasurer,
    monoStyle: TextStyle,
): IndexedPreviewWindow {
    if (text.isEmpty()) {
        return IndexedPreviewWindow(
            window = PreviewWindow(prefixEllipsis = false, beforeCaret = "", afterCaret = "", suffixEllipsis = false),
            beforeTokens = emptyList(),
            afterTokens = emptyList(),
        )
    }
    val bi = BreakIterator.getCharacterInstance()
    bi.setText(text)
    var safeCaret = caret.coerceIn(0, text.length)
    if (safeCaret > 0 && safeCaret < text.length && !bi.isBoundary(safeCaret)) {
        val prev = bi.preceding(safeCaret)
        if (prev != BreakIterator.DONE) safeCaret = prev
    }

    var winStart = (safeCaret - 128).coerceAtLeast(0)
    if (winStart > 0 && !bi.isBoundary(winStart)) {
        val next = bi.following(winStart)
        if (next != BreakIterator.DONE && next <= safeCaret) winStart = next
    }
    var winEnd = (safeCaret + 128).coerceAtMost(text.length)
    if (winEnd < text.length && !bi.isBoundary(winEnd)) {
        val prev = bi.preceding(winEnd)
        if (prev != BreakIterator.DONE && prev >= safeCaret) winEnd = prev
    }

    val hasMoreBefore = winStart > 0
    val hasMoreAfter = winEnd < text.length
    val beforeTokens = splitIndexedGraphemeDisplayTokens(text, winStart, safeCaret)
    val afterTokens = splitIndexedGraphemeDisplayTokens(text, safeCaret, winEnd)

    fun buildCandidate(
        leftCount: Int,
        rightCount: Int,
        prefixEllipsis: Boolean,
        suffixEllipsis: Boolean,
    ): String {
        val sb = StringBuilder(leftCount + rightCount + 3)
        if (prefixEllipsis) sb.append('…')
        val leftStart = (beforeTokens.size - leftCount).coerceAtLeast(0)
        for (i in leftStart until beforeTokens.size) sb.append(beforeTokens[i].display)
        sb.append('|')
        for (i in 0 until rightCount.coerceAtMost(afterTokens.size)) sb.append(afterTokens[i].display)
        if (suffixEllipsis) sb.append('…')
        return sb.toString()
    }

    fun fits(
        leftCount: Int,
        rightCount: Int,
        prefixEllipsis: Boolean,
        suffixEllipsis: Boolean,
    ): Boolean {
        val candidate = buildCandidate(leftCount, rightCount, prefixEllipsis, suffixEllipsis)
        return textMeasurer
            .measure(candidate, monoStyle)
            .size.width
            .toFloat() <= innerWidthPx
    }

    if (!hasMoreBefore && !hasMoreAfter && fits(beforeTokens.size, afterTokens.size, false, false)) {
        return IndexedPreviewWindow(
            window =
                PreviewWindow(
                    prefixEllipsis = false,
                    beforeCaret = beforeTokens.joinToString("") { it.display },
                    afterCaret = afterTokens.joinToString("") { it.display },
                    suffixEllipsis = false,
                ),
            beforeTokens = beforeTokens,
            afterTokens = afterTokens,
        )
    }

    var leftCount = 0
    var rightCount = 0
    var preferLeft = true
    while (true) {
        var grew = false
        val firstLeft = preferLeft
        for (attempt in 0..1) {
            val tryLeft = if (attempt == 0) firstLeft else !firstLeft
            if (tryLeft && leftCount < beforeTokens.size) {
                val nextLeft = leftCount + 1
                val needLeft = hasMoreBefore || nextLeft < beforeTokens.size
                val needRight = hasMoreAfter || rightCount < afterTokens.size
                if (fits(nextLeft, rightCount, needLeft, needRight)) {
                    leftCount = nextLeft
                    grew = true
                    break
                }
            } else if (!tryLeft && rightCount < afterTokens.size) {
                val nextRight = rightCount + 1
                val needLeft = hasMoreBefore || leftCount < beforeTokens.size
                val needRight = hasMoreAfter || nextRight < afterTokens.size
                if (fits(leftCount, nextRight, needLeft, needRight)) {
                    rightCount = nextRight
                    grew = true
                    break
                }
            }
        }
        if (!grew) break
        preferLeft = !preferLeft
    }

    val finalNeedLeft = hasMoreBefore || leftCount < beforeTokens.size
    val finalNeedRight = hasMoreAfter || rightCount < afterTokens.size
    val chosenBefore = beforeTokens.takeLast(leftCount)
    val chosenAfter = afterTokens.take(rightCount)
    return IndexedPreviewWindow(
        window =
            PreviewWindow(
                prefixEllipsis = finalNeedLeft,
                beforeCaret = chosenBefore.joinToString("") { it.display },
                afterCaret = chosenAfter.joinToString("") { it.display },
                suffixEllipsis = finalNeedRight,
            ),
        beforeTokens = chosenBefore,
        afterTokens = chosenAfter,
    )
}

private fun AnnotatedString.Builder.appendIndexedDraftTokens(
    tokens: List<IndexedGraphemeToken>,
    highlightIndices: Set<Int>,
) {
    for (token in tokens) {
        var isMatched = false
        if (highlightIndices.isNotEmpty()) {
            for (pos in token.sourceStart until token.sourceEnd) {
                if (pos in highlightIndices) {
                    isMatched = true
                    break
                }
            }
        }
        when {
            isMatched -> {
                withStyle(
                    SpanStyle(
                        color = Color(0xFF7EE6CC),
                        background = Color(0xFF1A4640),
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(token.display)
                }
            }

            token.display == "↵" -> {
                withStyle(SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.Medium)) {
                    append("↵")
                }
            }

            else -> {
                append(token.display)
            }
        }
    }
}

private fun annotatedDraftPreview(
    indexed: IndexedPreviewWindow,
    highlightIndices: Set<Int>,
): AnnotatedString =
    buildAnnotatedString {
        if (indexed.window.prefixEllipsis) {
            withStyle(SpanStyle(color = Color(0xFF7D8794))) { append("…") }
        }
        appendIndexedDraftTokens(indexed.beforeTokens, highlightIndices)
        withStyle(SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.Bold)) { append("|") }
        appendIndexedDraftTokens(indexed.afterTokens, highlightIndices)
        if (indexed.window.suffixEllipsis) {
            withStyle(SpanStyle(color = Color(0xFF7D8794))) { append("…") }
        }
    }

private fun highlightSourceDraft(
    text: String,
    caret: Int,
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val matchPair = MathPaletteEditor.matchingDelimiterPair(text, caret)
    val highlightIndices = buildDelimiterHighlightSet(text, matchPair)
    val delimMatchStyle =
        SpanStyle(
            color = Color(0xFF7EE6CC),
            background = Color(0xFF1A4640),
            fontWeight = FontWeight.Bold,
        )
    val mathDelimStyle = SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.SemiBold)
    val macroStyle = SpanStyle(color = Color(0xFF80CBC4))
    val numberStyle = SpanStyle(color = Color(0xFFFFCA7A))
    val markdownStyle = SpanStyle(color = Color(0xFFA8C7FA), fontWeight = FontWeight.Medium)
    val mathPunctStyle = SpanStyle(color = Color(0xFF9EC5D6))

    return buildAnnotatedString {
        append(text)
        val n = text.length.coerceAtMost(8_000)
        var i = 0
        var atLineStart = true
        while (i < n) {
            val ch = text[i]
            if (ch == '\n' || ch == '\r') {
                atLineStart = true
                i++
                continue
            }
            if (atLineStart && (ch == '#' || ch == '>' || ((ch == '-' || ch == '*') && text.getOrNull(i + 1) == ' '))) {
                var end = i + 1
                if (ch == '#') {
                    while (end < n && text[end] == '#') end++
                }
                addStyle(markdownStyle, i, end)
                atLineStart = false
                i = end
                continue
            }
            if (ch != ' ' && ch != '\t') {
                atLineStart = false
            }
            when {
                ch == '\\' -> {
                    if (i + 1 < n && text[i + 1].isLetter()) {
                        var end = i + 2
                        while (end < n && (text[end].isLetter() || text[end] == '*')) end++
                        addStyle(macroStyle, i, end)
                        i = end
                    } else if (i + 1 < n) {
                        val next = text[i + 1]
                        val style =
                            if (next == '(' || next == ')' || next == '[' || next == ']') {
                                mathDelimStyle
                            } else {
                                macroStyle
                            }
                        addStyle(style, i, i + 2)
                        i += 2
                    } else {
                        i++
                    }
                }

                ch == '$' -> {
                    val end = if (i + 1 < n && text[i + 1] == '$') i + 2 else i + 1
                    addStyle(mathDelimStyle, i, end)
                    i = end
                }

                ch == '`' -> {
                    var end = i + 1
                    while (end < n && text[end] == '`') end++
                    addStyle(markdownStyle, i, end)
                    i = end
                }

                (ch == '*' || ch == '_') && text.getOrNull(i + 1) == ch -> {
                    addStyle(markdownStyle, i, i + 2)
                    i += 2
                }

                ch.isDigit() -> {
                    var end = i + 1
                    while (end < n &&
                        (text[end].isDigit() || (text[end] == '.' && text.getOrNull(end + 1)?.isDigit() == true))
                    ) {
                        end++
                    }
                    addStyle(numberStyle, i, end)
                    i = end
                }

                ch in charArrayOf('{', '}', '^', '_', '&', '(', ')', '[', ']') -> {
                    addStyle(mathPunctStyle, i, i + 1)
                    i++
                }

                else -> {
                    i++
                }
            }
        }
        for (idx in highlightIndices) {
            if (idx in 0 until text.length) {
                addStyle(delimMatchStyle, idx, idx + 1)
            }
        }
    }
}
