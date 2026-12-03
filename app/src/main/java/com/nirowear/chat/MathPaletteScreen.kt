package com.nirowear.chat

import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.nirowear.BindSimpleRotaryScroll
import com.nirowear.R
import com.nirowear.renderer.MathCanvas
import com.nirowear.renderer.NativeMathRenderer
import com.nirowear.ui.WatchMetrics
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.chordWidthDp
import com.nirowear.ui.rememberWatchMetrics
import kotlin.math.ceil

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
    val previewHorizontalDp: Dp,
    val gridHorizontalDp: Dp,
    val utilityHorizontalDp: Dp,
    val abcMinWidthDp: Dp,
    val sendMinWidthDp: Dp,
    val actionGapDp: Dp,
    val actionHorizontalPaddingDp: Dp,
    val previewFontSp: Float,
    val draftMaxChars: Int,
)

internal fun computeMathPaletteMetrics(metrics: WatchMetrics): MathPaletteMetrics {
    val compact = metrics.compactChrome || metrics.heightDp < 230
    val isRound = metrics.isRound
    val topInsetDp = if (isRound) (if (compact) 14 else 18).dp else (if (compact) 6 else 8).dp
    val bottomInsetDp = if (isRound) (if (compact) 18 else 22).dp else (if (compact) 6 else 8).dp
    val bandGapDp = if (compact) 2.dp else 3.dp
    val band1HeightDp = if (compact) 22.dp else 26.dp
    val band2HeightDp = if (compact) 22.dp else 26.dp
    val previewHeightDp = if (compact) 22.dp else 30.dp
    val keyHeightDp = if (compact) 26.dp else 33.dp
    val utilityHeightDp = if (compact) 24.dp else 28.dp
    val actionHeightDp = if (compact) 24.dp else 30.dp
    val abcMinWidthDp = if (compact) 44.dp else 54.dp
    val sendMinWidthDp = if (compact) 52.dp else 66.dp
    val actionGapDp = if (compact) 4.dp else 6.dp
    val actionHorizontalPaddingDp = if (compact) 10.dp else 12.dp
    val previewFontSp = if (compact) 9.5f else 10.5f
    val draftMaxChars = if (compact) 7 else 9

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
            previewHorizontalDp = 8.dp,
            gridHorizontalDp = 8.dp,
            utilityHorizontalDp = 8.dp,
            abcMinWidthDp = abcMinWidthDp,
            sendMinWidthDp = sendMinWidthDp,
            actionGapDp = actionGapDp,
            actionHorizontalPaddingDp = actionHorizontalPaddingDp,
            previewFontSp = previewFontSp,
            draftMaxChars = draftMaxChars,
        )
    }

    val d = minOf(metrics.widthDp, metrics.heightDp).toFloat()

    fun bandInset(
        yFromEdge: Float,
        safety: Float,
        minInset: Float,
    ): Dp = ceil(((d - chordWidthDp(d, yFromEdge)) * 0.5f + safety).coerceAtLeast(minInset)).toInt().dp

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
        catHorizontalDp =
            bandInset(
                topInsetDp.value + band1HeightDp.value + bandGapDp.value,
                safety = 2f,
                minInset = 12f,
            ),
        previewHorizontalDp =
            bandInset(
                topInsetDp.value + band1HeightDp.value + band2HeightDp.value + bandGapDp.value * 2f,
                safety = 2f,
                minInset = 14f,
            ),
        gridHorizontalDp = if (compact) 12.dp else 16.dp,
        utilityHorizontalDp =
            bandInset(
                bottomInsetDp.value + actionHeightDp.value + bandGapDp.value,
                safety = 2f,
                minInset = 12f,
            ),
        abcMinWidthDp = abcMinWidthDp,
        sendMinWidthDp = sendMinWidthDp,
        actionGapDp = actionGapDp,
        actionHorizontalPaddingDp = actionHorizontalPaddingDp,
        previewFontSp = previewFontSp,
        draftMaxChars = draftMaxChars,
    )
}

@Composable
internal fun MathPaletteScreen(
    value: TextFieldValue,
    canSend: Boolean,
    isEditing: Boolean,
    undoStack: MathUndoStack,
    onValueChange: (TextFieldValue) -> Unit,
    onBackToKeyboard: () -> Unit,
    onSend: () -> Unit,
) {
    val metrics = rememberWatchMetrics()
    val paletteMetrics = remember(metrics) { computeMathPaletteMetrics(metrics) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var category by rememberSaveable { mutableStateOf(MathCategory.KEYPAD) }
    var showCategoryPicker by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyListState()
    BindSimpleRotaryScroll(gridState)

    LaunchedEffect(category) { gridState.scrollToItem(0) }

    val topInset = paletteMetrics.topInsetDp
    val bottomInset = paletteMetrics.bottomInsetDp
    val topHorizontal = paletteMetrics.topHorizontalDp
    val catHorizontal = paletteMetrics.catHorizontalDp
    val gridHorizontal = paletteMetrics.gridHorizontalDp
    val utilityHorizontal = paletteMetrics.utilityHorizontalDp

    val columns = if (category == MathCategory.STRUCTURES || category == MathCategory.FUNCTIONS) 3 else 4
    val rows =
        remember(category, columns) {
            MathPalette.keysByCategory[category].orEmpty().chunked(columns)
        }
    val caret = value.selection.end.coerceIn(0, value.text.length)
    val inMathMode = remember(value.text, caret) { MathPaletteEditor.isInsideMath(value.text, caret) }
    val draftPreview =
        remember(value.text, caret, paletteMetrics.draftMaxChars) {
            MathPaletteEditor.windowedPreview(value.text, caret, maxChars = paletteMetrics.draftMaxChars)
        }
    val activeLatex = remember(value.text, caret) { MathPaletteEditor.activeMathSpan(value.text, caret) }
    val previewPx = with(density) { paletteMetrics.previewFontSp.sp.toPx() }
    var previewDrawable by remember { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(activeLatex, previewPx) {
        previewDrawable =
            if (activeLatex == null) {
                null
            } else {
                NativeMathRenderer.render(activeLatex, previewPx)
            }
    }

    fun applyEdit(next: TextFieldValue) {
        if (next != value) {
            undoStack.push(value)
            onValueChange(next)
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun stepCategory(delta: Int) {
        val all = MathCategory.entries
        val idx = (all.indexOf(category) + delta).mod(all.size)
        category = all[idx]
        showCategoryPicker = false
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = topInset, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(paletteMetrics.bandGapDp),
        ) {
            // Band 1: Mode/delimiter toggle + windowed cursor draft preview
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = topHorizontal),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val toggleDesc = stringResource(R.string.chat_math_toggle_delim)
                Box(
                    modifier =
                        Modifier
                            .height(paletteMetrics.band1HeightDp)
                            .clip(RoundedCornerShape(paletteMetrics.band1HeightDp / 2))
                            .background(if (inMathMode) Color(0xFF0E3A34) else Color(0xFF141A21))
                            .border(
                                1.dp,
                                if (inMathMode) Color(0xFF7EE6CC) else Color(0xFF2C3947),
                                RoundedCornerShape(paletteMetrics.band1HeightDp / 2),
                            ).clickable(role = Role.Button) {
                                applyEdit(MathPaletteEditor.toggleMathDelimiters(value))
                            }.semantics { contentDescription = toggleDesc }
                            .padding(horizontal = if (metrics.compactChrome) 6.dp else 8.dp),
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
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(paletteMetrics.band1HeightDp)
                            .border(1.dp, Color(0xFF2B3847), RoundedCornerShape(10.dp))
                            .background(Color(0xFF151B22), RoundedCornerShape(10.dp))
                            .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = draftPreview,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }

            // Band 2: Chord-safe category stepper + expandable picker pill (no clipped horizontal strip)
            val prevDesc = stringResource(R.string.chat_math_prev_cat)
            val nextDesc = stringResource(R.string.chat_math_next_cat)
            val pickDesc = stringResource(R.string.chat_math_pick_cat)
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
                            .weight(1f)
                            .height(paletteMetrics.band2HeightDp)
                            .clip(RoundedCornerShape(paletteMetrics.band2HeightDp / 2))
                            .background(if (showCategoryPicker) Color(0xFF7EE6CC) else Color(0xFF14272B))
                            .border(1.dp, Color(0xFF2D7F6F), RoundedCornerShape(paletteMetrics.band2HeightDp / 2))
                            .clickable(role = Role.Button) {
                                showCategoryPicker = !showCategoryPicker
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }.semantics { contentDescription = pickDesc }
                            .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${stringResource(category.labelRes)} ${if (showCategoryPicker) "▴" else "▾"}",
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

            // Band 3: Clipped live MathCanvas strip when editing inside valid TeX math
            val rendered = previewDrawable
            if (rendered != null && activeLatex != null && !showCategoryPicker) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = paletteMetrics.previewHorizontalDp)
                            .height(paletteMetrics.previewHeightDp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0E141B))
                            .clipToBounds()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MathCanvas(rendered, activeLatex)
                }
            }

            // Band 4: Either 2x4 Category Picker OR 2-complete-rows Symbol Grid
            if (showCategoryPicker) {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = gridHorizontal),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    for (catRow in MathCategory.entries.chunked(4)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (cat in catRow) {
                                val selected = cat == category
                                val label = stringResource(cat.labelRes)
                                Box(
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .height(paletteMetrics.keyHeightDp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) Color(0xFF7EE6CC) else Color(0xFF161E27))
                                            .border(
                                                1.dp,
                                                if (selected) Color(0xFF7EE6CC) else Color(0xFF2B3948),
                                                RoundedCornerShape(12.dp),
                                            ).clickable(role = Role.Tab) {
                                                category = cat
                                                showCategoryPicker = false
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }.padding(horizontal = 2.dp),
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
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(rows) { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (key in rowKeys) {
                                val desc = stringResource(key.descriptionRes)
                                Box(
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .height(paletteMetrics.keyHeightDp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF161E27))
                                            .border(1.dp, Color(0xFF2B3948), RoundedCornerShape(12.dp))
                                            .clickable(role = Role.Button) {
                                                applyEdit(MathPaletteEditor.insertKey(value, key))
                                            }.semantics { contentDescription = desc }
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

            // Band 5: Pinned soft-pill utility row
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                UtilityKey(
                    symbol = "←",
                    desc = leftLabel,
                    heightDp = paletteMetrics.utilityHeightDp,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onValueChange(MathPaletteEditor.moveCaret(value, -1))
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )
                UtilityKey(
                    symbol = "→",
                    desc = rightLabel,
                    heightDp = paletteMetrics.utilityHeightDp,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onValueChange(MathPaletteEditor.moveCaret(value, 1))
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )
                UtilityKey(
                    symbol = "⇥",
                    desc = nextLabel,
                    heightDp = paletteMetrics.utilityHeightDp,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onValueChange(MathPaletteEditor.jumpNextSlot(value))
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                )
                UtilityKey(
                    symbol = "⌫",
                    desc = delLabel,
                    heightDp = paletteMetrics.utilityHeightDp,
                    modifier = Modifier.weight(1f),
                    onClick = { applyEdit(MathPaletteEditor.backspace(value)) },
                )
                UtilityKey(
                    symbol = "↶",
                    desc = undoLabel,
                    heightDp = paletteMetrics.utilityHeightDp,
                    enabled = undoStack.canUndo,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        undoStack.pop()?.let { restored ->
                            onValueChange(restored)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                )
            }

            // Band 6: Centered ABC / Send pills
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(paletteMetrics.actionGapDp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val abcDesc = stringResource(R.string.chat_math_abc_desc)
                Box(
                    modifier =
                        Modifier
                            .widthIn(min = paletteMetrics.abcMinWidthDp)
                            .height(paletteMetrics.actionHeightDp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF141A21))
                            .border(1.dp, Color(0xFF2C3947), RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button, onClick = onBackToKeyboard)
                            .semantics { contentDescription = abcDesc }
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
private fun UtilityKey(
    symbol: String,
    desc: String,
    heightDp: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val radius = heightDp / 2
    Box(
        modifier =
            modifier
                .height(heightDp)
                .alpha(if (enabled) 1f else 0.35f)
                .clip(RoundedCornerShape(radius))
                .background(Color(0xFF11171F))
                .border(1.dp, Color(0xFF263240), RoundedCornerShape(radius))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = desc },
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
