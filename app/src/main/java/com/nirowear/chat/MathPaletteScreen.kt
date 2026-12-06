package com.nirowear.chat

import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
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
import com.nirowear.renderer.NativeMathRenderer
import com.nirowear.renderer.ResponseParser
import com.nirowear.ui.WatchMetrics
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.chordWidthDp
import com.nirowear.ui.rememberWatchMetrics
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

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

internal fun computeMathPaletteMetrics(metrics: WatchMetrics): MathPaletteMetrics {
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
    val fixedHeight =
        topInsetDp.value +
            bottomInsetDp.value +
            band1HeightDp.value +
            band2HeightDp.value +
            utilityHeightDp.value +
            actionHeightDp.value +
            bandGapDp.value * 4f
    val remainingForGrid = (metrics.heightDp.toFloat() - fixedHeight).coerceAtLeast(48f)
    val visibleGridRows = if (remainingForGrid >= 84f) 3 else 2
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
    val actionHorizontalPaddingDp = if (compact) 8.dp else 10.dp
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

internal fun computeAlphabetBoardMetrics(metrics: WatchMetrics): AlphabetBoardMetrics {
    val compact = metrics.compactChrome || metrics.heightDp < 230
    val isRound = metrics.isRound
    val topInsetDp = if (isRound) (if (compact) 14 else 16).dp else (if (compact) 6 else 8).dp
    val bottomInsetDp = if (isRound) (if (compact) 18 else 20).dp else (if (compact) 6 else 8).dp
    val rowGapDp = if (compact) 2.dp else 3.dp
    val band1HeightDp = if (compact) 24.dp else 28.dp
    val utilityHeightDp = if (compact) 22.dp else 26.dp
    val actionHeightDp = if (compact) 24.dp else 30.dp
    val fixedHeight =
        topInsetDp.value +
            bottomInsetDp.value +
            band1HeightDp.value +
            utilityHeightDp.value +
            actionHeightDp.value +
            rowGapDp.value * 5f
    val keyHeightDp =
        floor(((metrics.heightDp.toFloat() - fixedHeight) / 3f).toDouble())
            .toInt()
            .coerceIn(26, 35)
            .dp
    val sigmaWidthDp = if (compact) 28.dp else 34.dp
    val spaceMinWidthDp = if (compact) 32.dp else 38.dp
    val sendMinWidthDp = if (compact) 42.dp else 50.dp
    val actionGapDp = 4.dp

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
) {
    val metrics = rememberWatchMetrics()
    val paletteMetrics = remember(metrics) { computeMathPaletteMetrics(metrics) }
    val alphabetMetrics = remember(metrics) { computeAlphabetBoardMetrics(metrics) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDraftReview by remember { mutableStateOf(false) }
    var shiftMode by remember { mutableStateOf(ShiftMode.OFF) }
    val shiftHolder = remember { ShiftHolder(ShiftMode.OFF) }
    var lastSpaceTapMs by remember { mutableLongStateOf(0L) }
    val gridState = rememberLazyListState()
    if (!showDraftReview && pageState.page is NiroBoardPage.Math && !showCategoryPicker) {
        BindSimpleRotaryScroll(gridState)
    }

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
        if (value.text.isEmpty()) showDraftReview = false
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
    val previewPx = with(density) { paletteMetrics.previewFontSp.sp.toPx() }
    var previewState by remember { mutableStateOf<Pair<String, Drawable>?>(null) }
    LaunchedEffect(activeLatex, previewPx) {
        if (activeLatex == null) {
            previewState = null
        } else {
            NativeMathRenderer.renderPreview(activeLatex, previewPx)?.let {
                previewState = activeLatex to it
            }
        }
    }

    fun applyTransform(
        recordUndo: Boolean,
        eventFactory: ((before: TextFieldValue, after: TextFieldValue) -> NiroBoardEvent)? = null,
        transform: (TextFieldValue) -> TextFieldValue,
    ) {
        if (isBusy) return
        lastSpaceTapMs = 0L
        val (before, after) = onTransformField(recordUndo, transform) ?: return
        if (currentNotice.isNotEmpty()) onDismissNotice()
        if (after != before) {
            if (eventFactory != null) {
                onPageStateChange(NiroBoardController.reducePage(currentPageState, eventFactory(before, after)))
            }
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun performBackspace(recordUndo: Boolean) {
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        applyTransform(
            recordUndo = recordUndo,
            eventFactory = { before, after ->
                NiroBoardEvent.Deleted(
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = after.text,
                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                )
            },
        ) { cur -> MathPaletteEditor.backspace(cur) }
    }

    fun performWordDelete() {
        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
        shiftMode = shiftHolder.mode
        applyTransform(
            recordUndo = false,
            eventFactory = { before, after ->
                NiroBoardEvent.Deleted(
                    beforeText = before.text,
                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                    afterText = after.text,
                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                )
            },
        ) { cur -> MathPaletteEditor.deleteWordBackward(cur) }
    }

    fun backspaceRepeatStep(repeatIndex: Int): Long {
        if (repeatIndex == 0) {
            performBackspace(recordUndo = true)
            return 65L
        }
        if (repeatIndex in 1..5) {
            performBackspace(recordUndo = false)
            return 65L
        }
        val cur = currentValue
        val curCaret = cur.selection.min.coerceIn(0, cur.text.length)
        return if (!MathPaletteEditor.isInsideMath(cur.text, curCaret)) {
            performWordDelete()
            140L
        } else {
            performBackspace(recordUndo = false)
            65L
        }
    }

    fun stepCategory(delta: Int) {
        val all = MathCategory.entries
        val idx = (all.indexOf(activeMathCategory) + delta).mod(all.size)
        onPageStateChange(
            NiroBoardController.reducePage(currentPageState, NiroBoardEvent.SelectCategory(all[idx])),
        )
        showCategoryPicker = false
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun performUndo() {
        if (isBusy) return
        lastSpaceTapMs = 0L
        val restored = undoStack.peek() ?: return
        val (before, applied) = onTransformField(false) { restored } ?: return
        undoStack.pop()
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
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                notice = notice,
                canSend = canSend,
                isEditing = isEditing,
                isBusy = isBusy,
                onDismissNotice = onDismissNotice,
                onEdit = {
                    lastSpaceTapMs = 0L
                    showDraftReview = false
                },
                onClear = {
                    lastSpaceTapMs = 0L
                    shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
                    shiftMode = shiftHolder.mode
                    applyTransform(
                        recordUndo = true,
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
                    punctuationLayer = pageState.punctuationLayer,
                    effectiveShift = effectiveShift,
                    lockedShift = shiftMode == ShiftMode.LOCKED,
                    canUndo = undoStack.canUndo && !isBusy,
                    canSend = canSend,
                    isEditing = isEditing,
                    isBusy = isBusy,
                    onLetterPress = { letter ->
                        val usedShift = shiftHolder.mode
                        applyTransform(
                            recordUndo = true,
                            eventFactory = { before, after ->
                                val inserted =
                                    NiroBoardController
                                        .applyShift(
                                            letter,
                                            NiroBoardController.effectiveShiftForDisplay(
                                                usedShift,
                                                before.text,
                                                before.selection.min.coerceIn(0, before.text.length),
                                            ),
                                        ).toString()
                                NiroBoardEvent.AlphabetTextInserted(
                                    inserted = inserted,
                                    beforeText = before.text,
                                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                    afterText = after.text,
                                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur ->
                            val curCaret = cur.selection.min.coerceIn(0, cur.text.length)
                            val eff = NiroBoardController.effectiveShiftForDisplay(usedShift, cur.text, curCaret)
                            val ch = NiroBoardController.applyShift(letter, eff).toString()
                            MathPaletteEditor.insertKey(
                                cur,
                                MathKey(ch, ch, R.string.chat_math_key_1, isRaw = true, id = ch),
                            )
                        }
                        shiftHolder.mode = NiroBoardController.nextShiftAfterLetter(usedShift)
                        shiftMode = shiftHolder.mode
                    },
                    onRawPress = { inserted ->
                        val usedShift = shiftHolder.mode
                        applyTransform(
                            recordUndo = true,
                            eventFactory = { before, after ->
                                NiroBoardEvent.AlphabetTextInserted(
                                    inserted = inserted,
                                    beforeText = before.text,
                                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                    afterText = after.text,
                                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur ->
                            MathPaletteEditor.insertKey(
                                cur,
                                MathKey(inserted, inserted, R.string.chat_math_key_1, isRaw = true, id = inserted),
                            )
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
                            recordUndo = true,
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
                    onToggleShift = { lock ->
                        lastSpaceTapMs = 0L
                        val latest = currentValue
                        val latestCaret = latest.selection.min.coerceIn(0, latest.text.length)
                        val curEffective =
                            NiroBoardController.effectiveShiftForDisplay(shiftHolder.mode, latest.text, latestCaret)
                        shiftHolder.mode = NiroBoardController.toggleShift(shiftHolder.mode, curEffective, lock)
                        shiftMode = shiftHolder.mode
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onMoveCaret = { delta ->
                        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
                        shiftMode = shiftHolder.mode
                        applyTransform(
                            recordUndo = false,
                            eventFactory = { _, after ->
                                NiroBoardEvent.CaretMoved(
                                    after.text,
                                    after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur -> MathPaletteEditor.moveCaret(cur, delta) }
                    },
                    onBackspace = { performBackspace(recordUndo = true) },
                    onRepeatBackspaceStep = ::backspaceRepeatStep,
                    onUndo = ::performUndo,
                    onTogglePunctuation = {
                        lastSpaceTapMs = 0L
                        onPageStateChange(
                            NiroBoardController.reducePage(currentPageState, NiroBoardEvent.TogglePunctuation),
                        )
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onToggleMath = {
                        applyTransform(
                            recordUndo = true,
                            eventFactory = { _, after ->
                                NiroBoardEvent.DelimToggled(
                                    after.text,
                                    after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur -> MathPaletteEditor.toggleMathDelimiters(cur) }
                    },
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
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onMathSecondaryPress = { key ->
                        val usedShift = shiftHolder.mode
                        applyTransform(
                            recordUndo = true,
                            eventFactory = { before, after ->
                                NiroBoardEvent.AlphabetTextInserted(
                                    inserted = key.insert,
                                    beforeText = before.text,
                                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                    afterText = after.text,
                                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur -> MathPaletteEditor.insertKey(cur, key) }
                        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(usedShift)
                        shiftMode = shiftHolder.mode
                    },
                    onJumpNextSlot = {
                        shiftHolder.mode = NiroBoardController.nextShiftAfterEdit(shiftHolder.mode)
                        shiftMode = shiftHolder.mode
                        applyTransform(
                            recordUndo = false,
                            eventFactory = { before, after ->
                                NiroBoardEvent.SlotJumped(
                                    beforeText = before.text,
                                    beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                    afterText = after.text,
                                    afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                )
                            },
                        ) { cur -> MathPaletteEditor.jumpNextSlot(cur) }
                    },
                    onSwitchToSystemKeyboard = onSwitchToSystemKeyboard,
                    onReviewDraft = {
                        if (currentValue.text.isNotEmpty() && currentNotice.isEmpty()) {
                            lastSpaceTapMs = 0L
                            showDraftReview = true
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

            fun insertMathKey(key: MathKey) {
                applyTransform(
                    recordUndo = true,
                    eventFactory = { before, after ->
                        val bCaret = before.selection.min.coerceIn(0, before.text.length)
                        val aCaret = after.selection.min.coerceIn(0, after.text.length)
                        NiroBoardEvent.MathKeyInserted(
                            key = key,
                            beforeText = before.text,
                            beforeCaret = bCaret,
                            afterText = after.text,
                            afterCaret = aCaret,
                        )
                    },
                ) { cur -> MathPaletteEditor.insertKey(cur, key) }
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
                        // Band 1: Mode/delimiter toggle + windowed cursor draft (or error notice) + Gboard fallback
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = topHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                                        ).clickable(
                                            enabled = !isBusy,
                                            interactionSource = modeInteraction,
                                            indication = null,
                                            role = Role.Button,
                                        ) {
                                            applyTransform(
                                                recordUndo = true,
                                                eventFactory = { _, after ->
                                                    NiroBoardEvent.DelimToggled(
                                                        after.text,
                                                        after.selection.min.coerceIn(0, after.text.length),
                                                    )
                                                },
                                            ) { cur -> MathPaletteEditor.toggleMathDelimiters(cur) }
                                        }.semantics {
                                            contentDescription = toggleDesc
                                            stateDescription = modeStateDesc
                                        }.padding(horizontal = if (metrics.compactChrome) 6.dp else 8.dp),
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
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                rawDensity = density,
                                modifier = Modifier.weight(1f),
                            )
                            GboardFallbackButton(
                                sizeDp = paletteMetrics.band1HeightDp,
                                onClick = onSwitchToSystemKeyboard,
                            )
                        }

                        // Band 2 (Fixed height): Category stepper OR compact picker pill + scaled MathCanvas preview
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
                        if (activeLatex != null && !showCategoryPicker) {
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
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                    LaunchedEffect(previewState?.first, previewScrollState.maxValue) {
                                        if (previewState != null) {
                                            previewScrollState.scrollTo(previewScrollState.maxValue)
                                        }
                                    }
                                    val shown = previewState
                                    if (shown != null) {
                                        val maxHeightPx =
                                            with(density) { (maxHeight - 2.dp).toPx().coerceAtLeast(1f) }
                                        val stale = shown.first != activeLatex
                                        Box(Modifier.alpha(if (stale) 0.5f else 1f)) {
                                            ScaledMathCanvas(
                                                drawable = shown.second,
                                                source = shown.first,
                                                maxHeightPx = maxHeightPx,
                                            )
                                        }
                                    }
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
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

                        // Band 3: 2x4 Category Picker OR Complete-Row Symbol Grid (zero partial row peek)
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showCategoryPicker) {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(paletteMetrics.gridHeightDp)
                                            .padding(horizontal = gridHorizontal),
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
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
                                                                haptics.performHapticFeedback(
                                                                    HapticFeedbackType.TextHandleMove,
                                                                )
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
                                }
                            } else {
                                LazyColumn(
                                    state = gridState,
                                    modifier =
                                        Modifier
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
                                                    onLongTap = key.secondary?.let { sec -> { insertMathKey(sec) } },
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
                                onAction = {
                                    applyTransform(
                                        recordUndo = false,
                                        eventFactory = { _, after ->
                                            NiroBoardEvent.CaretMoved(
                                                after.text,
                                                after.selection.min.coerceIn(0, after.text.length),
                                            )
                                        },
                                    ) { cur -> MathPaletteEditor.moveCaret(cur, -1) }
                                },
                            )
                            RepeatableUtilityKey(
                                symbol = "→",
                                desc = rightLabel,
                                tag = "niroboard_right",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                onAction = {
                                    applyTransform(
                                        recordUndo = false,
                                        eventFactory = { _, after ->
                                            NiroBoardEvent.CaretMoved(
                                                after.text,
                                                after.selection.min.coerceIn(0, after.text.length),
                                            )
                                        },
                                    ) { cur -> MathPaletteEditor.moveCaret(cur, 1) }
                                },
                            )
                            UtilityKey(
                                symbol = "⇥",
                                desc = nextLabel,
                                tag = "niroboard_next_slot",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    applyTransform(
                                        recordUndo = false,
                                        eventFactory = { before, after ->
                                            NiroBoardEvent.SlotJumped(
                                                beforeText = before.text,
                                                beforeCaret = before.selection.min.coerceIn(0, before.text.length),
                                                afterText = after.text,
                                                afterCaret = after.selection.min.coerceIn(0, after.text.length),
                                            )
                                        },
                                    ) { cur -> MathPaletteEditor.jumpNextSlot(cur) }
                                },
                            )
                            RepeatableUtilityKey(
                                symbol = "⌫",
                                desc = delLabel,
                                tag = "niroboard_backspace",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                onAction = { performBackspace(recordUndo = true) },
                                onRepeatStep = ::backspaceRepeatStep,
                            )
                            UtilityKey(
                                symbol = "↶",
                                desc = undoLabel,
                                tag = "niroboard_undo",
                                heightDp = paletteMetrics.utilityHeightDp,
                                enabled = undoStack.canUndo && !isBusy,
                                modifier = Modifier.weight(1f),
                                onClick = ::performUndo,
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
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }.semantics { contentDescription = abcDesc }
                                        .padding(horizontal = paletteMetrics.actionHorizontalPaddingDp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.chat_math_abc),
                                    style = centeredTextStyle(12.sp, FontWeight.Bold, Color.White),
                                    maxLines = 1,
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
                        compact = metrics.compactChrome,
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

@Composable
private fun DraftReviewOverlay(
    watchMetrics: WatchMetrics,
    paletteMetrics: MathPaletteMetrics,
    draftText: String,
    notice: String,
    canSend: Boolean,
    isEditing: Boolean,
    isBusy: Boolean,
    onDismissNotice: () -> Unit,
    onEdit: () -> Unit,
    onClear: () -> Unit,
    onSend: () -> Unit,
) {
    val listState = rememberLazyListState()
    BindSimpleRotaryScroll(listState)
    val measurer = rememberTextMeasurer()
    val blocks =
        remember(draftText) {
            ResponseParser.parse(draftText, allowIncompleteDisplayMath = false)
        }
    val editLabel = stringResource(R.string.chat_math_review_edit)
    val clearLabel = stringResource(R.string.chat_math_review_clear)
    val sendLabel = stringResource(if (isEditing) R.string.chat_math_edit_resend_short else R.string.chat_send)
    val sendDesc = stringResource(if (isEditing) R.string.chat_edit_resend else R.string.chat_send)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("niroboard_review"),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = paletteMetrics.topInsetDp, bottom = paletteMetrics.bottomInsetDp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.chat_math_review_title),
                style = centeredTextStyle(12.sp, FontWeight.Bold, Color(0xFFD0D8E2)),
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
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
            LazyColumn(
                state = listState,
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
            KeycapDensity {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = paletteMetrics.utilityHorizontalDp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val clearInteraction = remember { MutableInteractionSource() }
                    val clearPressed by clearInteraction.collectIsPressedAsState()
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_review_clear")
                                .weight(1f)
                                .height(paletteMetrics.utilityHeightDp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (clearPressed && !isBusy) Color(0xFF3A1B1D) else KeyBgChrome)
                                .border(
                                    1.dp,
                                    if (clearPressed && !isBusy) Color(0xFFFF8A80) else KeyBorderChrome,
                                    RoundedCornerShape(999.dp),
                                ).clickable(
                                    enabled = !isBusy && draftText.isNotEmpty(),
                                    interactionSource = clearInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onClear,
                                ).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = clearLabel,
                            style =
                                centeredTextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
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
        WatchScrollIndicator(state = listState, isRound = watchMetrics.isRound)
    }
}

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
    punctuationLayer: Boolean,
    effectiveShift: ShiftMode,
    lockedShift: Boolean,
    canUndo: Boolean,
    canSend: Boolean,
    isEditing: Boolean,
    isBusy: Boolean,
    onLetterPress: (Char) -> Unit,
    onRawPress: (String) -> Unit,
    onMathSecondaryPress: (MathKey) -> Unit,
    onSpacePress: () -> Unit,
    onToggleShift: (lock: Boolean) -> Unit,
    onMoveCaret: (Int) -> Unit,
    onJumpNextSlot: () -> Unit,
    onBackspace: () -> Unit,
    onRepeatBackspaceStep: (repeatIndex: Int) -> Long,
    onUndo: () -> Unit,
    onTogglePunctuation: () -> Unit,
    onToggleMath: () -> Unit,
    onOpenMathPage: () -> Unit,
    onOpenMathPicker: () -> Unit,
    onSwitchToSystemKeyboard: () -> Unit,
    onReviewDraft: () -> Unit,
    onDismissNotice: () -> Unit,
    onSend: () -> Unit,
) {
    val leftLabel = stringResource(R.string.chat_math_cursor_left)
    val rightLabel = stringResource(R.string.chat_math_cursor_right)
    val delLabel = stringResource(R.string.chat_math_backspace)
    val undoLabel = stringResource(R.string.chat_math_undo)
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

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootCoords.origin = coords.positionInRoot()
                    rootCoords.size = coords.size
                },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = metrics.topInsetDp, bottom = metrics.bottomInsetDp),
            verticalArrangement = Arrangement.spacedBy(metrics.rowGapDp),
        ) {
            // Band 1: Wide draft preview (or in-place error notice) + system Gboard fallback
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
                GboardFallbackButton(
                    sizeDp = metrics.band1HeightDp,
                    onClick = onSwitchToSystemKeyboard,
                )
            }

            // Band 2: Compact 5-pill utility strip (←, →, ↶, ?12/ABC, $/TeX)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.utilityHorizontalDp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RepeatableUtilityKey(
                    symbol = "←",
                    desc = leftLabel,
                    tag = "niroboard_left",
                    heightDp = metrics.utilityHeightDp,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onAction = { onMoveCaret(-1) },
                )
                RepeatableUtilityKey(
                    symbol = "→",
                    desc = rightLabel,
                    tag = "niroboard_right",
                    heightDp = metrics.utilityHeightDp,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onAction = { onMoveCaret(1) },
                )
                UtilityKey(
                    symbol = "↶",
                    desc = undoLabel,
                    tag = "niroboard_undo",
                    heightDp = metrics.utilityHeightDp,
                    enabled = canUndo,
                    modifier = Modifier.weight(1f),
                    onClick = onUndo,
                )
                if (inMathMode && !punctuationLayer) {
                    val slotInteraction = remember { MutableInteractionSource() }
                    val slotPressed by slotInteraction.collectIsPressedAsState()
                    val slotShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                    val nextLabel = stringResource(R.string.chat_math_next_slot)
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_next_slot")
                                .weight(1f)
                                .height(metrics.utilityHeightDp)
                                .padding(1.dp)
                                .clip(slotShape)
                                .background(if (slotPressed) KeyBgPressed else Color(0xFF0E3A34))
                                .border(
                                    1.dp,
                                    if (slotPressed) KeyBorderPressed else Color(0xFF2D7F6F),
                                    slotShape,
                                ).clickable(
                                    enabled = !isBusy,
                                    interactionSource = slotInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onJumpNextSlot,
                                ).semantics { contentDescription = nextLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "⇥",
                            style = centeredTextStyle(12.sp, FontWeight.Bold, Color(0xFF7EE6CC)),
                            maxLines = 1,
                            modifier = Modifier.offset(y = (-1.5).dp),
                        )
                    }
                } else {
                    val punctInteraction = remember { MutableInteractionSource() }
                    val punctPressed by punctInteraction.collectIsPressedAsState()
                    val punctShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_punct")
                                .weight(1f)
                                .height(metrics.utilityHeightDp)
                                .padding(1.dp)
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
                                    fontSize = if (metrics.compact) 8.5.sp else 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (punctuationLayer) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
                                ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
                val alphaModeInteraction = remember { MutableInteractionSource() }
                val alphaModePressed by alphaModeInteraction.collectIsPressedAsState()
                val alphaModeShape = RoundedCornerShape(metrics.utilityHeightDp / 2)
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_mode")
                            .weight(1f)
                            .height(metrics.utilityHeightDp)
                            .padding(1.dp)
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
                            ).clickable(
                                enabled = !isBusy,
                                interactionSource = alphaModeInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onToggleMath,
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
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (inMathMode) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
                            ),
                        maxLines = 1,
                    )
                }
            }

            AlphabetKeyGridSection(
                metrics = metrics,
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
                onTogglePunctuation = onTogglePunctuation,
            )

            // Bottom Chord Action Row: Σ | Space | Send / Edit & resend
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
                val spaceInteraction = remember { MutableInteractionSource() }
                val spacePressed by spaceInteraction.collectIsPressedAsState()
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_alpha_space")
                            .weight(1f)
                            .widthIn(min = metrics.spaceMinWidthDp)
                            .height(metrics.actionHeightDp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (spacePressed && !isBusy) KeyBgPressed else KeyBgNormal)
                            .border(
                                1.dp,
                                if (spacePressed && !isBusy) KeyBorderPressed else KeyBorderNormal,
                                RoundedCornerShape(999.dp),
                            ).clickable(
                                enabled = !isBusy,
                                interactionSource = spaceInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onSpacePress,
                            ).semantics { contentDescription = spaceLabel },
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
                            .padding(horizontal = 8.dp),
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

@Composable
private fun AlphabetKeyGridSection(
    metrics: AlphabetBoardMetrics,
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
    onRawPress: (String) -> Unit,
    onMathSecondaryPress: (MathKey) -> Unit,
    onToggleShift: (lock: Boolean) -> Unit,
    onBackspace: () -> Unit,
    onRepeatBackspaceStep: (repeatIndex: Int) -> Long,
    onTogglePunctuation: () -> Unit,
) {
    val currentOnLetter by rememberUpdatedState(onLetterPress)
    val currentOnRaw by rememberUpdatedState(onRawPress)
    val currentOnMathSec by rememberUpdatedState(onMathSecondaryPress)
    val currentOnPreview by rememberUpdatedState(onPreviewChange)
    val currentOnToggleShift by rememberUpdatedState(onToggleShift)
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnRepeatBackspace by rememberUpdatedState(onRepeatBackspaceStep)
    val currentOnTogglePunct by rememberUpdatedState(onTogglePunctuation)

    if (punctuationLayer) {
        // Punctuation Row 1: 1..0
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.row1HorizontalDp),
        ) {
            for (key in NiroBoardController.punctRow1) {
                val sec = key.secondary
                PunctKeyButton(
                    key = key,
                    heightDp = metrics.keyHeightDp,
                    compact = metrics.compact,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onPreviewChange = { currentOnPreview(it) },
                    onTap = { currentOnRaw(key.insert) },
                    onLongTap = { sec?.let(currentOnRaw) },
                )
            }
        }
        // Punctuation Row 2: . , ? ! * | - + /
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.row2HorizontalDp),
        ) {
            for (key in NiroBoardController.punctRow2) {
                val sec = key.secondary
                PunctKeyButton(
                    key = key,
                    heightDp = metrics.keyHeightDp,
                    compact = metrics.compact,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onPreviewChange = { currentOnPreview(it) },
                    onTap = { currentOnRaw(key.insert) },
                    onLongTap = { sec?.let(currentOnRaw) },
                )
            }
        }
        // Punctuation Row 3: ABC | ( ) : ; @ # = | ⌫
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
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
                )
            }
            for (key in NiroBoardController.punctRow3) {
                val sec = key.secondary
                PunctKeyButton(
                    key = key,
                    heightDp = metrics.keyHeightDp,
                    compact = metrics.compact,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onPreviewChange = { currentOnPreview(it) },
                    onTap = { currentOnRaw(key.insert) },
                    onLongTap = { sec?.let(currentOnRaw) },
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
                onAction = { currentOnBackspace() },
                onRepeatStep = { currentOnRepeatBackspace(it) },
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(metrics.rowGapDp)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.row1HorizontalDp),
            ) {
                for (key in NiroBoardController.qwertyRow1) {
                    AlphabetLetterKey(
                        key = key,
                        effectiveShift = effectiveShift,
                        inMathMode = inMathMode,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onPreviewChange = { currentOnPreview(it) },
                        onTap = { currentOnLetter(key.char) },
                        onLongTap = {
                            val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
                            if (mathSec != null) {
                                currentOnMathSec(mathSec)
                            } else {
                                key.secondary?.let(currentOnRaw)
                            }
                        },
                    )
                }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.row2HorizontalDp),
            ) {
                for (key in NiroBoardController.qwertyRow2) {
                    AlphabetLetterKey(
                        key = key,
                        effectiveShift = effectiveShift,
                        inMathMode = inMathMode,
                        heightDp = metrics.keyHeightDp,
                        compact = metrics.compact,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onPreviewChange = { currentOnPreview(it) },
                        onTap = { currentOnLetter(key.char) },
                        onLongTap = {
                            val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
                            if (mathSec != null) {
                                currentOnMathSec(mathSec)
                            } else {
                                key.secondary?.let(currentOnRaw)
                            }
                        },
                    )
                }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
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
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        onPreviewChange = { currentOnPreview(it) },
                        onTap = { currentOnLetter(key.char) },
                        onLongTap = {
                            val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
                            if (mathSec != null) {
                                currentOnMathSec(mathSec)
                            } else {
                                key.secondary?.let(currentOnRaw)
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
                    onAction = { currentOnBackspace() },
                    onRepeatStep = { currentOnRepeatBackspace(it) },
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
                    }.padding(horizontal = 5.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val cueReserveDp = if (canReview) 10.dp else 0.dp
            val innerWidthPx = with(density) { (maxWidth - 10.dp - cueReserveDp).toPx().coerceAtLeast(1f) }
            val fontScale = density.fontScale
            val charWidthPx =
                remember(textMeasurer, monoStyle, fontScale, density.density) {
                    maxOf(
                        textMeasurer.measure("M", monoStyle).size.width,
                        textMeasurer.measure("…", monoStyle).size.width,
                    ).toFloat().coerceAtLeast(1f)
                }
            val dynamicMaxChars = (innerWidthPx / charWidthPx).toInt().coerceAtLeast(3)
            val previewWin =
                remember(text, caret, dynamicMaxChars) {
                    MathPaletteEditor.windowedPreviewParts(text, caret, dynamicMaxChars)
                }
            val draftAnnotated =
                remember(previewWin) {
                    annotatedDraftPreview(previewWin)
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
                    val hasOverflow = previewWin.prefixEllipsis || previewWin.suffixEllipsis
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
    onLongTap: (() -> Unit)? = null,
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
    val shape = RoundedCornerShape(cornerRadiusDp)
    Box(
        modifier =
            modifier
                .testTag(tag)
                .height(heightDp)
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
                                currentLongTap?.invoke()
                                true
                            }
                        }
                    }
                }.pointerInput(enabled, allowScrollPassthrough) {
                    if (!enabled) return@pointerInput
                    val slopPx = with(density) { 18.dp.toPx() }
                    val scrollTouchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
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
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                if (change == null) break
                                if (allowScrollPassthrough && change.isConsumed) break
                                lastEventTimeMs = change.uptimeMillis
                                if (hasSecondary &&
                                    !secondaryTriggered &&
                                    (lastEventTimeMs - down.uptimeMillis) >= holdThresholdMs
                                ) {
                                    secondaryTriggered = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                    if (!allowScrollPassthrough || !change.isConsumed) {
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
                                    currentLongTap?.invoke()
                                } else {
                                    currentTap()
                                }
                            }
                        }
                    }
                }.padding(outerPaddingDp)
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
            modifier = Modifier.padding(top = if (secondaryHint != null) 2.dp else 0.dp),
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
private fun AlphabetLetterKey(
    key: AlphabetKey,
    effectiveShift: ShiftMode,
    inMathMode: Boolean,
    heightDp: Dp,
    compact: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPreviewChange: (PressedKeyPreview?) -> Unit,
    onTap: () -> Unit,
    onLongTap: () -> Unit,
) {
    val shown = NiroBoardController.applyShift(key.char, effectiveShift).toString()
    val fontScale = LocalDensity.current.fontScale
    val mathSec = if (inMathMode) NiroBoardController.mathSecondaryFor(key.char) else null
    val effectiveSecondary = mathSec?.label ?: key.secondary
    val secondaryActionDesc =
        effectiveSecondary?.let { stringResource(R.string.chat_math_key_secondary_action, it) }
    val secondaryHint = effectiveSecondary?.takeUnless { compact && fontScale > 1.2f }
    val hintColor = if (mathSec != null) Color(0xCC7EE6CC) else Color(0xFF9BA5AE)
    TouchPreviewKeySurface(
        tag = "niroboard_alpha_${key.id}",
        primaryLabel = shown,
        secondaryHint = secondaryHint,
        secondaryHintColor = hintColor,
        secondaryActionDesc = secondaryActionDesc,
        fontSize = if (compact || fontScale > 1.15f) 11.5.sp else 13.sp,
        heightDp = heightDp,
        enabled = enabled,
        modifier = modifier,
        onPreviewChange = onPreviewChange,
        onTap = onTap,
        onLongTap = if (effectiveSecondary != null) onLongTap else null,
    )
}

@Composable
private fun PunctKeyButton(
    key: PunctKey,
    heightDp: Dp,
    compact: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPreviewChange: (PressedKeyPreview?) -> Unit,
    onTap: () -> Unit,
    onLongTap: () -> Unit,
) {
    val secondaryActionDesc =
        key.secondary?.let { stringResource(R.string.chat_math_key_secondary_action, it) }
    TouchPreviewKeySurface(
        tag = "niroboard_alpha_${key.id}",
        primaryLabel = key.label,
        secondaryHint = key.secondary,
        secondaryActionDesc = secondaryActionDesc,
        fontSize = if (compact) 11.5.sp else 13.sp,
        heightDp = heightDp,
        enabled = enabled,
        modifier = modifier,
        onPreviewChange = onPreviewChange,
        onTap = onTap,
        onLongTap = if (key.secondary != null) onLongTap else null,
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
        "←", "→", "⇥" -> (-1.5).dp
        else -> 0.dp
    }

@Composable
private fun UtilityKey(
    symbol: String,
    desc: String,
    tag: String,
    heightDp: Dp,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Dp = heightDp / 2,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlighted = pressed && enabled
    val shape = RoundedCornerShape(cornerRadiusDp)
    Box(
        modifier =
            modifier
                .testTag(tag)
                .height(heightDp)
                .alpha(if (enabled) 1f else 0.35f)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = desc }
                .padding(1.dp)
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

@Composable
private fun RepeatableUtilityKey(
    symbol: String,
    desc: String,
    tag: String,
    heightDp: Dp,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Dp = heightDp / 2,
    enabled: Boolean = true,
    onAction: () -> Unit,
    onRepeatStep: ((repeatIndex: Int) -> Long)? = null,
) {
    val currentAction by rememberUpdatedState(onAction)
    val currentRepeatStep by rememberUpdatedState(onRepeatStep)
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
                    if (!enabled) {
                        disabled()
                    } else {
                        onClick {
                            currentAction()
                            true
                        }
                    }
                }.pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            try {
                                val releasedEarly = withTimeoutOrNull(360L) { tryAwaitRelease() }
                                if (releasedEarly != null) {
                                    if (releasedEarly && currentEnabled) currentAction()
                                    return@detectTapGestures
                                }
                                var repeatIndex = 0
                                while (currentEnabled) {
                                    val delayMs =
                                        currentRepeatStep?.invoke(repeatIndex) ?: run {
                                            currentAction()
                                            65L
                                        }
                                    repeatIndex++
                                    val released = withTimeoutOrNull(delayMs) { tryAwaitRelease() }
                                    if (released != null) break
                                }
                            } finally {
                                pressed = false
                            }
                        },
                    )
                }.padding(1.dp)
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

private fun annotatedDraftPreview(win: PreviewWindow): AnnotatedString =
    buildAnnotatedString {
        if (win.prefixEllipsis) {
            withStyle(SpanStyle(color = Color(0xFF7D8794))) { append("…") }
        }
        append(win.beforeCaret)
        withStyle(SpanStyle(color = Color(0xFF7EE6CC), fontWeight = FontWeight.Bold)) { append("|") }
        append(win.afterCaret)
        if (win.suffixEllipsis) {
            withStyle(SpanStyle(color = Color(0xFF7D8794))) { append("…") }
        }
    }
