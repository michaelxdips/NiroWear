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
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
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
import androidx.compose.ui.unit.DpSize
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
internal fun AlphabetBoardView(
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
                                        hapticFeedbackEnabled = false,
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
                            if (activeEnv == null) {
                                Text(
                                    text = "↵",
                                    style = centeredTextStyle(7.sp, FontWeight.Bold, Color(0xCC7EE6CC)),
                                    maxLines = 1,
                                    modifier =
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 1.dp, end = 3.dp),
                                )
                            }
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
                                    hapticFeedbackEnabled = false,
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
                                hapticFeedbackEnabled = false,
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

internal class GridKeyEntry(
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

    val baseViewConfig = LocalViewConfiguration.current
    val gridViewConfig =
        remember(baseViewConfig) {
            object : ViewConfiguration by baseViewConfig {
                override val minimumTouchTargetSize: DpSize
                    get() = DpSize.Zero
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides gridViewConfig) {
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
}
