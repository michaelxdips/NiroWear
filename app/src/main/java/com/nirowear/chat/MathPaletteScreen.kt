package com.nirowear.chat

import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.nirowear.BindSimpleRotaryScroll
import com.nirowear.R
import com.nirowear.renderer.NativeMathRenderer
import com.nirowear.ui.WatchMetrics
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.chordWidthDp
import com.nirowear.ui.rememberWatchMetrics
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.math.roundToInt

@Immutable
internal data class MathPaletteMetrics(
    val topInsetDp: Dp,
    val bottomInsetDp: Dp,
    val bandGapDp: Dp,
    val band1HeightDp: Dp,
    val band2HeightDp: Dp,
    val previewHeightDp: Dp,
    val keyHeightDp: Dp,
    val utilityHeightDp: Dp,
    val actionHeightDp: Dp,
    val topHorizontalDp: Dp,
    val catHorizontalDp: Dp,
    val gridHorizontalDp: Dp,
    val utilityHorizontalDp: Dp,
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
    val topInsetDp = if (isRound) (if (compact) 14 else 18).dp else (if (compact) 6 else 8).dp
    val bottomInsetDp = if (isRound) (if (compact) 18 else 22).dp else (if (compact) 6 else 8).dp
    val bandGapDp = if (compact) 2.dp else 3.dp
    val band1HeightDp = if (compact) 22.dp else 26.dp
    // Band 2 hosts either the category bar OR the compact category pill + scaled formula preview,
    // so height never shifts when entering or leaving math (F5) and 2+ grid rows fit (F25).
    val band2HeightDp = if (compact) 26.dp else 30.dp
    val previewHeightDp = band2HeightDp
    val keyHeightDp = if (compact) 25.dp else 31.dp
    val utilityHeightDp = if (compact) 24.dp else 28.dp
    val actionHeightDp = if (compact) 26.dp else 30.dp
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
            utilityHeightDp = utilityHeightDp,
            actionHeightDp = actionHeightDp,
            topHorizontalDp = 8.dp,
            catHorizontalDp = 8.dp,
            gridHorizontalDp = 8.dp,
            utilityHorizontalDp = 8.dp,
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
    val bottomChord = chordWidthDp(d, bottomInsetDp.value)

    return MathPaletteMetrics(
        topInsetDp = topInsetDp,
        bottomInsetDp = bottomInsetDp,
        bandGapDp = bandGapDp,
        band1HeightDp = band1HeightDp,
        band2HeightDp = band2HeightDp,
        previewHeightDp = previewHeightDp,
        keyHeightDp = keyHeightDp,
        utilityHeightDp = utilityHeightDp,
        actionHeightDp = actionHeightDp,
        topHorizontalDp = bandInset(topInsetDp.value, safety = 2f, minInset = 12f),
        catHorizontalDp = bandInset(band2Y, safety = 2f, minInset = 12f),
        gridHorizontalDp = if (compact) 12.dp else 16.dp,
        utilityHorizontalDp =
            bandInset(
                bottomInsetDp.value + actionHeightDp.value + bandGapDp.value,
                safety = 2f,
                minInset = 12f,
            ),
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
    val keyHeightDp = if (compact) 26.dp else 32.dp
    val actionHeightDp = if (compact) 24.dp else 30.dp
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

private class ShiftHolder(
    var mode: ShiftMode = ShiftMode.OFF,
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
    var shiftMode by remember { mutableStateOf(ShiftMode.OFF) }
    val shiftHolder = remember { ShiftHolder(ShiftMode.OFF) }
    val gridState = rememberLazyListState()
    BindSimpleRotaryScroll(gridState)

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
    BackHandler(showCategoryPicker) { showCategoryPicker = false }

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
        val (before, after) = onTransformField(recordUndo, transform) ?: return
        if (currentNotice.isNotEmpty()) onDismissNotice()
        if (after != before) {
            if (eventFactory != null) {
                onPageStateChange(NiroBoardController.reducePage(currentPageState, eventFactory(before, after)))
            }
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
        if (pageState.page is NiroBoardPage.Alphabet) {
            val effectiveShift = NiroBoardController.effectiveShiftForDisplay(shiftMode, value.text, caret)
            AlphabetBoardView(
                metrics = alphabetMetrics,
                draftText = value.text,
                draftCaret = caret,
                notice = notice,
                inMathMode = inMathMode,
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
                onToggleShift = { lock ->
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
                onBackspace = {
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
                    ) { cur -> MathPaletteEditor.backspace(cur) }
                },
                onUndo = ::performUndo,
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
                onSwitchToSystemKeyboard = onSwitchToSystemKeyboard,
                onDismissNotice = onDismissNotice,
                onSend = onSend,
            )
            return@Box
        }

        // Math Symbols Page
        val topInset = paletteMetrics.topInsetDp
        val bottomInset = paletteMetrics.bottomInsetDp
        val topHorizontal = paletteMetrics.topHorizontalDp
        val catHorizontal = paletteMetrics.catHorizontalDp
        val gridHorizontal = paletteMetrics.gridHorizontalDp
        val utilityHorizontal = paletteMetrics.utilityHorizontalDp

        val columns =
            if (activeMathCategory == MathCategory.STRUCTURES || activeMathCategory == MathCategory.FUNCTIONS) {
                3
            } else {
                4
            }
        val rows =
            remember(activeMathCategory, columns) {
                MathPalette.keysByCategory[activeMathCategory].orEmpty().chunked(columns)
            }
        val previewScrollState = rememberScrollState()

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = topInset, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(paletteMetrics.bandGapDp),
        ) {
            // Band 1: Mode/delimiter toggle + windowed cursor draft (or inline error notice) + Gboard fallback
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
                        if (inMathMode) R.string.chat_math_mode_tex_state else R.string.chat_math_mode_sym_state,
                    )
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_mode")
                            .height(paletteMetrics.band1HeightDp)
                            .clip(RoundedCornerShape(paletteMetrics.band1HeightDp / 2))
                            .background(if (inMathMode) Color(0xFF0E3A34) else Color(0xFF141A21))
                            .border(
                                1.dp,
                                if (inMathMode) Color(0xFF7EE6CC) else Color(0xFF2C3947),
                                RoundedCornerShape(paletteMetrics.band1HeightDp / 2),
                            ).clickable(enabled = !isBusy, role = Role.Button) {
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
                                if (inMathMode) R.string.chat_math_mode_tex else R.string.chat_math_mode_sym,
                            ),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (inMathMode) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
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
                    modifier = Modifier.weight(1f),
                )
                GboardFallbackButton(
                    sizeDp = paletteMetrics.band1HeightDp,
                    onClick = onSwitchToSystemKeyboard,
                )
            }

            // Band 2 (Fixed height): Either category stepper OR compact picker pill + scaled MathCanvas preview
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
            if (activeLatex != null && !showCategoryPicker) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = catHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_cat_pick")
                                .widthIn(max = if (metrics.compactChrome) 64.dp else 76.dp)
                                .height(paletteMetrics.band2HeightDp)
                                .clip(RoundedCornerShape(paletteMetrics.band2HeightDp / 2))
                                .background(Color(0xFF14272B))
                                .border(1.dp, Color(0xFF2D7F6F), RoundedCornerShape(paletteMetrics.band2HeightDp / 2))
                                .clickable(role = Role.Button) {
                                    showCategoryPicker = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }.semantics {
                                    contentDescription = "$pickDesc, $catName"
                                    stateDescription = pickerStateDesc
                                }.padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$catName ▾",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7EE6CC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                        val shown = previewState
                        if (shown != null) {
                            val maxHeightPx = with(density) { (maxHeight - 2.dp).toPx().coerceAtLeast(1f) }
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
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_cat_prev")
                                .size(paletteMetrics.band2HeightDp)
                                .clip(CircleShape)
                                .background(Color(0xFF141A21))
                                .border(1.dp, Color(0xFF2C3947), CircleShape)
                                .clickable(role = Role.Button) { stepCategory(-1) }
                                .semantics { contentDescription = prevDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "‹",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD0D8E2),
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_cat_pick")
                                .weight(1f)
                                .height(paletteMetrics.band2HeightDp)
                                .clip(RoundedCornerShape(paletteMetrics.band2HeightDp / 2))
                                .background(if (showCategoryPicker) Color(0xFF7EE6CC) else Color(0xFF14272B))
                                .border(1.dp, Color(0xFF2D7F6F), RoundedCornerShape(paletteMetrics.band2HeightDp / 2))
                                .clickable(role = Role.Button) {
                                    showCategoryPicker = !showCategoryPicker
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }.semantics {
                                    contentDescription = "$pickDesc, $catName"
                                    stateDescription = pickerStateDesc
                                }.padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val indicator = if (showCategoryPicker) "▴" else "▾"
                        Text(
                            text = "$catName $indicator",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (showCategoryPicker) Color(0xFF081412) else Color(0xFF7EE6CC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .testTag("niroboard_cat_next")
                                .size(paletteMetrics.band2HeightDp)
                                .clip(CircleShape)
                                .background(Color(0xFF141A21))
                                .border(1.dp, Color(0xFF2C3947), CircleShape)
                                .clickable(role = Role.Button) { stepCategory(1) }
                                .semantics { contentDescription = nextDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "›",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD0D8E2),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Band 3: Either 2x4 Category Picker OR 2-complete-rows Symbol Grid (zero dead touch gaps)
            if (showCategoryPicker) {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = gridHorizontal),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    for (catRow in MathCategory.entries.chunked(4)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (cat in catRow) {
                                val selected = cat == activeMathCategory
                                val label = stringResource(cat.labelRes)
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_cat_${cat.name.lowercase()}")
                                            .weight(1f)
                                            .height(paletteMetrics.keyHeightDp)
                                            .selectable(selected = selected, role = Role.Tab) {
                                                onPageStateChange(
                                                    NiroBoardController.reducePage(
                                                        currentPageState,
                                                        NiroBoardEvent.SelectCategory(cat),
                                                    ),
                                                )
                                                showCategoryPicker = false
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }.padding(1.5.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) Color(0xFF7EE6CC) else Color(0xFF161E27))
                                            .border(
                                                1.dp,
                                                if (selected) Color(0xFF7EE6CC) else Color(0xFF2B3948),
                                                RoundedCornerShape(10.dp),
                                            ).padding(horizontal = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color(0xFF081412) else Color.White,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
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
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = gridHorizontal),
                ) {
                    items(rows) { rowKeys ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (key in rowKeys) {
                                val desc = stringResource(key.descriptionRes)
                                Box(
                                    modifier =
                                        Modifier
                                            .testTag("niroboard_key_${key.id}")
                                            .weight(1f)
                                            .height(paletteMetrics.keyHeightDp)
                                            .clickable(enabled = !isBusy, role = Role.Button) {
                                                applyTransform(
                                                    recordUndo = true,
                                                    eventFactory = { before, after ->
                                                        val bCaret =
                                                            before.selection.min.coerceIn(
                                                                0,
                                                                before.text.length,
                                                            )
                                                        val aCaret =
                                                            after.selection.min.coerceIn(
                                                                0,
                                                                after.text.length,
                                                            )
                                                        NiroBoardEvent.MathKeyInserted(
                                                            key = key,
                                                            beforeText = before.text,
                                                            beforeCaret = bCaret,
                                                            afterText = after.text,
                                                            afterCaret = aCaret,
                                                        )
                                                    },
                                                ) { cur -> MathPaletteEditor.insertKey(cur, key) }
                                            }.semantics { contentDescription = desc }
                                            .padding(1.5.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF161E27))
                                            .border(1.dp, Color(0xFF2B3948), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = key.label,
                                        fontSize = if (key.label.length <= 2) 14.sp else 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            repeat(columns - rowKeys.size) {
                                Spacer(Modifier.weight(1f))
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
                    onAction = {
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
                        ) { cur -> MathPaletteEditor.backspace(cur) }
                    },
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
                Box(
                    modifier =
                        Modifier
                            .testTag("niroboard_abc")
                            .widthIn(min = paletteMetrics.abcMinWidthDp)
                            .height(paletteMetrics.actionHeightDp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF141A21))
                            .border(1.dp, Color(0xFF2C3947), RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button) {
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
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
                            .padding(horizontal = paletteMetrics.actionHorizontalPaddingDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(if (isEditing) R.string.chat_edit_resend else R.string.chat_send),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (canSend) Color(0xFF081412) else Color(0xFF7D8794),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (!showCategoryPicker) {
            WatchScrollIndicator(state = gridState, isRound = metrics.isRound)
        }
    }
}

@Composable
private fun AlphabetBoardView(
    metrics: AlphabetBoardMetrics,
    draftText: String,
    draftCaret: Int,
    notice: String,
    inMathMode: Boolean,
    effectiveShift: ShiftMode,
    lockedShift: Boolean,
    canUndo: Boolean,
    canSend: Boolean,
    isEditing: Boolean,
    isBusy: Boolean,
    onLetterPress: (Char) -> Unit,
    onRawPress: (String) -> Unit,
    onToggleShift: (lock: Boolean) -> Unit,
    onMoveCaret: (Int) -> Unit,
    onBackspace: () -> Unit,
    onUndo: () -> Unit,
    onToggleMath: () -> Unit,
    onOpenMathPage: () -> Unit,
    onSwitchToSystemKeyboard: () -> Unit,
    onDismissNotice: () -> Unit,
    onSend: () -> Unit,
) {
    val leftLabel = stringResource(R.string.chat_math_cursor_left)
    val rightLabel = stringResource(R.string.chat_math_cursor_right)
    val delLabel = stringResource(R.string.chat_math_backspace)
    val undoLabel = stringResource(R.string.chat_math_undo)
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
                modifier = Modifier.weight(1f),
            )
            GboardFallbackButton(
                sizeDp = metrics.band1HeightDp,
                onClick = onSwitchToSystemKeyboard,
            )
        }

        // Band 2: Compact utility strip (←, →, ↶, $/TeX mode toggle)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.utilityHorizontalDp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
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
            Box(
                modifier =
                    Modifier
                        .testTag("niroboard_mode")
                        .weight(1f)
                        .height(metrics.utilityHeightDp)
                        .clip(RoundedCornerShape(metrics.utilityHeightDp / 2))
                        .background(if (inMathMode) Color(0xFF0E3A34) else Color(0xFF11171F))
                        .border(
                            1.dp,
                            if (inMathMode) Color(0xFF7EE6CC) else Color(0xFF263240),
                            RoundedCornerShape(metrics.utilityHeightDp / 2),
                        ).clickable(enabled = !isBusy, role = Role.Button, onClick = onToggleMath)
                        .semantics {
                            contentDescription = toggleDesc
                            stateDescription = modeStateDesc
                        },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (inMathMode) "TeX" else "$",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (inMathMode) Color(0xFF7EE6CC) else Color(0xFFD0D8E2),
                    maxLines = 1,
                )
            }
        }

        // QWERTY Row 1 (q..p with 1..0 long press)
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
                    heightDp = metrics.keyHeightDp,
                    compact = metrics.compact,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onTap = { onLetterPress(key.char) },
                    onLongTap = { key.secondary?.let(onRawPress) },
                )
            }
        }

        // QWERTY Row 2 (a..l with symbols long press)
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
                    heightDp = metrics.keyHeightDp,
                    compact = metrics.compact,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onTap = { onLetterPress(key.char) },
                    onLongTap = { key.secondary?.let(onRawPress) },
                )
            }
        }

        // QWERTY Row 3 (Shift + z..m + Backspace)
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
                onTap = { onToggleShift(false) },
                onLongTap = { onToggleShift(true) },
            )
            for (key in NiroBoardController.qwertyRow3) {
                AlphabetLetterKey(
                    key = key,
                    effectiveShift = effectiveShift,
                    heightDp = metrics.keyHeightDp,
                    compact = metrics.compact,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                    onTap = { onLetterPress(key.char) },
                    onLongTap = { key.secondary?.let(onRawPress) },
                )
            }
            RepeatableUtilityKey(
                symbol = "⌫",
                desc = delLabel,
                tag = "niroboard_backspace",
                heightDp = metrics.keyHeightDp,
                enabled = !isBusy,
                modifier = Modifier.weight(1.25f),
                onAction = onBackspace,
            )
        }

        // Bottom Chord Action Row: Σ | Space | Send / Edit & resend
        Row(
            modifier =
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = metrics.actionMaxWidthDp),
            horizontalArrangement = Arrangement.spacedBy(metrics.actionGapDp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .testTag("niroboard_sigma")
                        .width(metrics.sigmaWidthDp)
                        .height(metrics.actionHeightDp)
                        .clip(CircleShape)
                        .background(Color(0xFF141A21))
                        .border(1.dp, Color(0xFF2D7F6F), CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenMathPage)
                        .semantics { contentDescription = sigmaLabel },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Σ",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7EE6CC),
                    maxLines = 1,
                )
            }
            Box(
                modifier =
                    Modifier
                        .testTag("niroboard_alpha_space")
                        .weight(1f)
                        .widthIn(min = metrics.spaceMinWidthDp)
                        .height(metrics.actionHeightDp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF161E27))
                        .border(1.dp, Color(0xFF2B3948), RoundedCornerShape(999.dp))
                        .clickable(enabled = !isBusy, role = Role.Button) { onRawPress(" ") }
                        .semantics { contentDescription = spaceLabel },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "␣",
                    fontSize = 12.sp,
                    color = Color(0xFFD0D8E2),
                    maxLines = 1,
                )
            }
            Box(
                modifier =
                    Modifier
                        .testTag("niroboard_send")
                        .widthIn(min = metrics.sendMinWidthDp, max = metrics.sendMaxWidthDp)
                        .height(metrics.actionHeightDp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (canSend) Color(0xFF7EE6CC) else Color(0xFF1E242B))
                        .clickable(enabled = canSend, role = Role.Button, onClick = onSend)
                        .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(if (isEditing) R.string.chat_edit_resend else R.string.chat_send),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (canSend) Color(0xFF081412) else Color(0xFF7D8794),
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
    modifier: Modifier = Modifier,
) {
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
        return
    }
    val draftLabel = stringResource(R.string.chat_math_draft_preview)
    BoxWithConstraints(
        modifier =
            modifier
                .testTag("niroboard_draft")
                .height(heightDp)
                .border(1.dp, Color(0xFF2B3847), RoundedCornerShape(10.dp))
                .background(Color(0xFF151B22), RoundedCornerShape(10.dp))
                .semantics { contentDescription = draftLabel }
                .padding(horizontal = 5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val innerWidthPx = with(density) { (maxWidth - 10.dp).toPx().coerceAtLeast(1f) }
        val fontScale = density.fontScale
        val charWidthPx =
            remember(textMeasurer, monoStyle, fontScale, density.density) {
                maxOf(
                    textMeasurer.measure("M", monoStyle).size.width,
                    textMeasurer.measure("…", monoStyle).size.width,
                ).toFloat().coerceAtLeast(1f)
            }
        val dynamicMaxChars = (innerWidthPx / charWidthPx).toInt().coerceAtLeast(3)
        val draftAnnotated =
            remember(text, caret, dynamicMaxChars) {
                annotatedDraftPreview(text, caret, dynamicMaxChars)
            }
        Text(
            text = draftAnnotated,
            style = monoStyle,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlphabetLetterKey(
    key: AlphabetKey,
    effectiveShift: ShiftMode,
    heightDp: Dp,
    compact: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongTap: () -> Unit,
) {
    val shown = NiroBoardController.applyShift(key.char, effectiveShift).toString()
    val fontScale = LocalDensity.current.fontScale
    val secondaryActionDesc =
        key.secondary?.let { stringResource(R.string.chat_math_key_secondary_action, it) }
    val secondaryHint = key.secondary?.takeUnless { compact && fontScale > 1.2f }
    Box(
        modifier =
            modifier
                .testTag("niroboard_alpha_${key.id}")
                .height(heightDp)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onTap,
                    onLongClick = if (key.secondary != null) onLongTap else null,
                    onLongClickLabel = secondaryActionDesc,
                ).semantics { contentDescription = shown }
                .padding(1.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF161E27))
                .border(1.dp, Color(0xFF283442), RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = shown,
            fontSize = if (compact || fontScale > 1.15f) 11.5.sp else 13.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
        )
        if (secondaryHint != null) {
            Text(
                text = secondaryHint,
                fontSize = 7.sp,
                color = Color(0xFF7D8794),
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 2.dp, top = 0.5.dp),
            )
        }
    }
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
    Box(
        modifier =
            modifier
                .testTag("niroboard_alpha_shift")
                .height(heightDp)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onTap,
                    onLongClick = onLongTap,
                    onLongClickLabel = longClickLabel,
                ).semantics {
                    contentDescription = desc
                    stateDescription = stateDesc
                }.padding(1.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (active) Color(0xFF0E3A34) else Color(0xFF11171F))
                .border(
                    1.dp,
                    when {
                        locked -> Color(0xFF7EE6CC)
                        active -> Color(0xFF2D7F6F)
                        else -> Color(0xFF263240)
                    },
                    RoundedCornerShape(7.dp),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (locked) "⇪" else "⇧",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) Color(0xFF7EE6CC) else Color.White,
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
    Box(
        modifier =
            Modifier
                .testTag("niroboard_gboard")
                .size(sizeDp)
                .clip(CircleShape)
                .background(Color(0xFF141A21))
                .border(1.dp, Color(0xFF2C3947), CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⌨",
            fontSize = 11.sp,
            color = Color(0xFFD0D8E2),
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

@Composable
private fun UtilityKey(
    symbol: String,
    desc: String,
    tag: String,
    heightDp: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val radius = heightDp / 2
    Box(
        modifier =
            modifier
                .testTag(tag)
                .height(heightDp)
                .alpha(if (enabled) 1f else 0.35f)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = desc }
                .padding(1.dp)
                .clip(RoundedCornerShape(radius))
                .background(Color(0xFF11171F))
                .border(1.dp, Color(0xFF263240), RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            fontSize = 13.sp,
            color = Color.White,
            maxLines = 1,
            textAlign = TextAlign.Center,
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
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    val currentAction by rememberUpdatedState(onAction)
    val currentEnabled by rememberUpdatedState(enabled)
    val radius = heightDp / 2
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
                            val releasedEarly = withTimeoutOrNull(360L) { tryAwaitRelease() }
                            if (releasedEarly != null) {
                                if (releasedEarly && currentEnabled) currentAction()
                                return@detectTapGestures
                            }
                            while (currentEnabled) {
                                currentAction()
                                val released = withTimeoutOrNull(65L) { tryAwaitRelease() }
                                if (released != null) break
                            }
                        },
                    )
                }.padding(1.dp)
                .clip(RoundedCornerShape(radius))
                .background(Color(0xFF11171F))
                .border(1.dp, Color(0xFF263240), RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            fontSize = 13.sp,
            color = Color.White,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

private fun annotatedDraftPreview(
    text: String,
    caret: Int,
    maxChars: Int,
): AnnotatedString {
    val win = MathPaletteEditor.windowedPreviewParts(text, caret, maxChars)
    return buildAnnotatedString {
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
}
