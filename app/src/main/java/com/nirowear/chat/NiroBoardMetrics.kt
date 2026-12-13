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

internal object NiroBoardHaptics {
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

internal val KeyBgNormal = Color(0xFF161E27)
internal val KeyBgUtility = Color(0xFF11171F)
internal val KeyBgChrome = Color(0xFF141A21)
internal val KeyBgPressed = Color(0xFF223344)
internal val KeyBorderNormal = Color(0xFF2B3948)
internal val KeyBorderAlpha = Color(0xFF283442)
internal val KeyBorderUtility = Color(0xFF263240)
internal val KeyBorderChrome = Color(0xFF2C3947)
internal val KeyBorderPressed = Color(0xFF7EE6CC)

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
    val minKeyHeight =
        when {
            ultraCompact -> 20
            compact -> 23
            else -> 26
        }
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

internal fun centeredTextStyle(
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
internal fun KeycapDensity(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val capped =
        remember(base.density, base.fontScale) {
            Density(density = base.density, fontScale = base.fontScale.coerceAtMost(1.15f))
        }
    CompositionLocalProvider(LocalDensity provides capped, content = content)
}

internal data class PressedKeyPreview(
    val boundsInRoot: Rect,
    val primary: String,
    val secondary: String?,
    val showingSecondary: Boolean,
)

internal data class MathPreviewState(
    val spanStart: Int,
    val latex: String,
    val drawable: Drawable,
)

internal class ShiftHolder(
    var mode: ShiftMode = ShiftMode.OFF,
)

internal class BoundsHolder(
    var rect: Rect = Rect.Zero,
)

internal class CoordHolder(
    var origin: Offset = Offset.Zero,
    var size: IntSize = IntSize.Zero,
)

internal class FloatHolder(
    var value: Float = 0f,
)

internal fun opticalYOffsetDp(symbol: String): Dp =
    when (symbol) {
        "←", "→", "⇤", "⇥" -> (-1.5).dp
        "↵" -> (-1).dp
        else -> 0.dp
    }
