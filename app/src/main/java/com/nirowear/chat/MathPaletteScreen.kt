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
            metrics.heightDp >= (if (hasEditTruncateWarning) 225 else 205)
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
                        moveCaretStep(delta, fromContinuousGesture = true, wordJump = false)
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
                        MathPalette.canonicalMruId(key.id)?.let(onRecordMru)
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
                        val showBand1Voice = onVoiceInput != null && metrics.widthDp > 219
                        val band1Horizontal =
                            if (showBand1Voice) {
                                (topHorizontal - 5.dp).coerceAtLeast(22.dp)
                            } else {
                                topHorizontal
                            }
                        val band1IconSize =
                            if (showBand1Voice) {
                                (paletteMetrics.band1HeightDp - 2.dp).coerceAtLeast(22.dp)
                            } else {
                                paletteMetrics.band1HeightDp
                            }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = band1Horizontal),
                            horizontalArrangement = Arrangement.spacedBy(if (showBand1Voice) 2.5.dp else 4.dp),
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
                                            hapticFeedbackEnabled = false,
                                            role = Role.Button,
                                            onClick = ::toggleMathModeTap,
                                            onLongClick = ::toggleMathModeLongPress,
                                        ).semantics {
                                            contentDescription = toggleDesc
                                            stateDescription = modeStateDesc
                                        }.padding(
                                            horizontal =
                                                when {
                                                    showBand1Voice -> 4.dp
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
                            if (showBand1Voice) {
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
                                            hapticFeedbackEnabled = false,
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
                                if (activeEnv == null) {
                                    Text(
                                        text = "↵",
                                        style = centeredTextStyle(7.sp, FontWeight.Bold, Color(0xCC7EE6CC)),
                                        maxLines = 1,
                                        modifier =
                                            Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 1.dp, end = 4.dp),
                                    )
                                }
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
