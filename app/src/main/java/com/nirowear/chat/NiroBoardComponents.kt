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
internal fun KeyPreviewPopupOverlay(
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
internal fun DraftPreviewBox(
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
internal fun TouchPreviewKeySurface(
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
internal fun AlphabetLetterKey(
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
internal fun PunctKeyButton(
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
    val punctDesc =
        if (key.id == "p_enter") {
            stringResource(R.string.chat_math_enter)
        } else {
            key.label
        }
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
                    contentDescription = punctDesc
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
internal fun ShiftKeyButton(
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
                    hapticFeedbackEnabled = false,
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
internal fun VoiceInputButton(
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
internal fun EditTruncateBanner(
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
internal fun GboardFallbackButton(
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
internal fun ScaledMathCanvas(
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UndoRedoUtilityKey(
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
                    hapticFeedbackEnabled = false,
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
internal fun LatexMacroAutocompleteRow(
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
internal fun EnvActionChip(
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
internal fun ScrubbableSpacebarKey(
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
    val bracketPath = remember { Path() }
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
                    val oobSlopPx = with(density) { 18.dp.toPx() }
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
                                            primary = "␣",
                                            secondary = "↵",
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
                                val pos = change.position
                                if (mode != SpaceGestureMode.SCRUBBING &&
                                    (
                                        pos.x < -oobSlopPx ||
                                            pos.x > size.width + oobSlopPx ||
                                            pos.y < -oobSlopPx ||
                                            pos.y > size.height + oobSlopPx
                                    )
                                ) {
                                    break
                                }
                                val dxTotal = pos.x - down.position.x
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
                                                primary = "␣",
                                                secondary = "↵",
                                                showingSecondary = true,
                                            ),
                                        )
                                    }
                                } else if (mode == SpaceGestureMode.SCRUBBING) {
                                    change.consume()
                                    scrubAccumPx += (pos.x - lastX)
                                    while (abs(scrubAccumPx) >= stepPx) {
                                        val dir = if (scrubAccumPx > 0f) 1 else -1
                                        currentScrub(dir)
                                        scrubAccumPx -= dir * stepPx
                                    }
                                }
                                lastX = pos.x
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
        Text(
            text = "↵",
            style = centeredTextStyle(7.5.sp, FontWeight.Medium, Color(0x999BA5AE)),
            maxLines = 1,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 6.dp),
        )
        Canvas(
            modifier =
                Modifier
                    .width(18.dp)
                    .height(6.dp),
        ) {
            val stroke = 1.6.dp.toPx()
            val halfStroke = stroke * 0.5f
            bracketPath.reset()
            bracketPath.moveTo(halfStroke, 0f)
            bracketPath.lineTo(halfStroke, size.height - halfStroke)
            bracketPath.lineTo(size.width - halfStroke, size.height - halfStroke)
            bracketPath.lineTo(size.width - halfStroke, 0f)
            drawPath(
                path = bracketPath,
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
internal fun RepeatableUtilityKey(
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
