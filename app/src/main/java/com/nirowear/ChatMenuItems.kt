package com.nirowear

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.nirowear.chat.buildReaderOutline
import com.nirowear.data.ReaderTextSize
import com.nirowear.data.StoredMessage
import com.nirowear.data.VoiceLanguagePref
import com.nirowear.renderer.ContentBlock

/**
 * Lazy list items for the Reader "Jump to..." outline overlay (Top, Turns, H1-H3 headings).
 */
internal fun LazyListScope.jumpMenuItems(
    historyBlocks: List<Pair<Long, ContentBlock>>,
    messageById: Map<Long, StoredMessage>,
    youLabel: String,
    answerLabel: String,
    onBack: () -> Unit,
    onJumpToBlock: (Int) -> Unit,
) {
    val outline =
        buildReaderOutline(
            historyBlocks = historyBlocks,
            messageById = messageById,
            youLabel = youLabel,
            answerLabel = answerLabel,
        )
    item {
        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_back),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    item {
        OutlinedButton(
            onClick = { onJumpToBlock(0) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_jump_top),
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    items(outline.turns, key = { "jump-turn-${it.messageId}" }) { turn ->
        OutlinedButton(
            onClick = { onJumpToBlock(turn.blockIndex) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.chat_jump_turn, turn.turnNumber, turn.label),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (turn.preview.isNotEmpty()) {
                    Text(
                        turn.preview,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    if (outline.headings.isNotEmpty()) {
        item {
            Text(
                stringResource(R.string.chat_jump_outline),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
            )
        }
        items(outline.headings, key = { "jump-h-${it.blockIndex}" }) { heading ->
            OutlinedButton(
                onClick = { onJumpToBlock(heading.blockIndex) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    heading.title,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = ((heading.level - 1) * 6).dp),
                )
            }
        }
    }
}

/**
 * Lazy list items for the Reader in-chat Menu drawer.
 */
internal fun LazyListScope.sectionMenuItems(
    notice: String,
    generating: Boolean,
    unsaved: Boolean,
    hasProfiles: Boolean,
    renderLab: Boolean,
    hasHistoryBlocks: Boolean,
    textSize: ReaderTextSize,
    voiceLanguagePref: VoiceLanguagePref,
    mathKeyboardEnabled: Boolean,
    onOpenProviders: (openModelPicker: Boolean) -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onOpenJumpMenu: () -> Unit,
    onCycleTextSize: () -> Unit,
    onCycleVoiceLanguage: () -> Unit,
    onToggleMathKeyboard: () -> Unit,
    onOpenRenderLabSection: (String) -> Unit,
    onStreamFixture: () -> Unit,
) {
    if (notice.isNotEmpty()) {
        item {
            Text(
                notice,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("menu_notice").fillMaxWidth(),
            )
        }
    }
    item {
        Button(
            enabled = !generating,
            onClick = { onOpenProviders(false) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_menu_providers),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    if (hasProfiles) {
        item {
            OutlinedButton(
                enabled = !generating,
                onClick = { onOpenProviders(true) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.chat_menu_switch_model),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    item {
        Button(
            onClick = onOpenHistory,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_history),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    item {
        Button(
            enabled = !generating && !unsaved,
            onClick = onNewChat,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_new_chat),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    if (!renderLab && hasHistoryBlocks) {
        item {
            OutlinedButton(
                onClick = onOpenJumpMenu,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.chat_jump_to),
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    item {
        val sizeName =
            stringResource(
                when (textSize) {
                    ReaderTextSize.COMPACT -> R.string.chat_text_size_compact
                    ReaderTextSize.STANDARD -> R.string.chat_text_size_standard
                    ReaderTextSize.LARGE -> R.string.chat_text_size_large
                },
            )
        OutlinedButton(
            onClick = onCycleTextSize,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_text_size, sizeName),
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    item {
        val voiceLangName =
            stringResource(
                when (voiceLanguagePref) {
                    VoiceLanguagePref.AUTO -> R.string.chat_voice_lang_auto
                    VoiceLanguagePref.ENGLISH -> R.string.chat_voice_lang_english
                    VoiceLanguagePref.INDONESIAN -> R.string.chat_voice_lang_indonesian
                    VoiceLanguagePref.SYSTEM -> R.string.chat_voice_lang_system
                },
            )
        OutlinedButton(
            onClick = onCycleVoiceLanguage,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_menu_voice_language, voiceLangName),
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    item {
        val mathStatus =
            stringResource(
                if (mathKeyboardEnabled) {
                    R.string.chat_math_on
                } else {
                    R.string.chat_math_off
                },
            )
        OutlinedButton(
            onClick = onToggleMathKeyboard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(R.string.chat_menu_math_keyboard, mathStatus),
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    if (BuildConfig.DEBUG) {
        items(
            listOf("Full fixture", "Unicode", "Math", "Code", "Table", "Partial syntax"),
        ) { name ->
            Button(
                onClick = { onOpenRenderLabSection(name) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(name)
            }
        }
        item {
            Button(
                onClick = onStreamFixture,
                enabled = !generating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Stream fixture")
            }
        }
    }
}
