package com.nirowear.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nirowear.BindSimpleRotaryScroll
import com.nirowear.R
import com.nirowear.ui.WatchScrollIndicator
import com.nirowear.ui.rememberWatchMetrics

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
    val haptics = LocalHapticFeedback.current
    var category by rememberSaveable { mutableStateOf(MathCategory.KEYPAD) }
    val gridState = rememberLazyListState()
    BindSimpleRotaryScroll(gridState)

    val rows =
        remember(category) {
            MathPalette.keysByCategory[category].orEmpty().chunked(3)
        }
    val draftPreview =
        remember(value.text, value.selection) {
            val caret = value.selection.end.coerceIn(0, value.text.length)
            value.text.take(caret) + "|" + value.text.substring(caret)
        }

    fun applyEdit(next: TextFieldValue) {
        if (next != value) {
            undoStack.push(value)
            onValueChange(next)
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = metrics.composerHorizontalDp,
                        vertical = metrics.composerVerticalDp,
                    ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 34.dp)
                        .border(1.dp, Color(0xFF283440), RoundedCornerShape(8.dp))
                        .background(Color(0xFF161B22), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = draftPreview,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(MathCategory.entries) { cat ->
                    val selected = cat == category
                    val label = stringResource(cat.labelRes)
                    if (selected) {
                        Button(
                            onClick = {},
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        ) {
                            Text(label, fontSize = 11.sp, maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { category = cat },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        ) {
                            Text(label, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
            LazyColumn(
                state = gridState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    val leftLabel = stringResource(R.string.chat_math_cursor_left)
                    val rightLabel = stringResource(R.string.chat_math_cursor_right)
                    val nextLabel = stringResource(R.string.chat_math_next_slot)
                    val delLabel = stringResource(R.string.chat_math_backspace)
                    val undoLabel = stringResource(R.string.chat_math_undo)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                onValueChange(MathPaletteEditor.moveCaret(value, -1))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier =
                                Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                    contentDescription =
                                        leftLabel
                                },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("←", fontSize = 13.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                onValueChange(MathPaletteEditor.moveCaret(value, 1))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier =
                                Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                    contentDescription =
                                        rightLabel
                                },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("→", fontSize = 13.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                onValueChange(MathPaletteEditor.jumpNextSlot(value))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier =
                                Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                    contentDescription =
                                        nextLabel
                                },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("⇥", fontSize = 13.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = { applyEdit(MathPaletteEditor.backspace(value)) },
                            modifier =
                                Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                    contentDescription =
                                        delLabel
                                },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("⌫", fontSize = 13.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                undoStack.pop()?.let { restored ->
                                    onValueChange(restored)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            enabled = undoStack.canUndo,
                            modifier =
                                Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                    contentDescription =
                                        undoLabel
                                },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("↶", fontSize = 13.sp, maxLines = 1) }
                    }
                }
                items(rows) { rowKeys ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (key in rowKeys) {
                            val desc = stringResource(key.descriptionRes)
                            OutlinedButton(
                                onClick = { applyEdit(MathPaletteEditor.insertKey(value, key)) },
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .semantics { contentDescription = desc },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    key.label,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - rowKeys.size) {
                            Box(Modifier.weight(1f))
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val abcDesc = stringResource(R.string.chat_math_abc_desc)
                OutlinedButton(
                    onClick = onBackToKeyboard,
                    modifier =
                        Modifier
                            .widthIn(min = 52.dp)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = abcDesc },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                ) {
                    Text(
                        stringResource(R.string.chat_math_abc),
                        fontSize = 12.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Button(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                ) {
                    Text(
                        stringResource(if (isEditing) R.string.chat_edit_resend else R.string.chat_send),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        WatchScrollIndicator(state = gridState, isRound = metrics.isRound)
    }
}
