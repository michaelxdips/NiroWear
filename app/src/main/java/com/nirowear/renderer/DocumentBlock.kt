package com.nirowear.renderer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Text
import com.nirowear.R
import java.util.Locale

// FSI (U+2068) / PDI (U+2069) isolate mixed-direction inline spans.
private const val BIDI_ISOLATE_OPEN = "\u2068"
private const val BIDI_ISOLATE_CLOSE = "\u2069"

/** Indent one list level costs. The parser caps the emitted depth against the same budget. */
private const val LIST_INDENT_DP = 16

/** Deepest list level this renderer indents. Beyond it a watch paragraph is empty. */
private const val MAX_LIST_LEVELS = 4

// A paragraph direction marker keeps the paragraph's own direction even when
// every visible character is hidden inside FSI/PDI isolates.
private fun paragraphDirectionMarker(content: List<InlineContent>): String {
    fun scan(spans: List<InlineContent>): String? {
        for (span in spans) {
            val text = span.text
            var index = 0
            while (index < text.length) {
                val point = text.codePointAt(index)
                val direction = Character.getDirectionality(point)
                if (direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                    direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
                ) {
                    return "\u200F"
                }
                if (direction == Character.DIRECTIONALITY_LEFT_TO_RIGHT) {
                    return "\u200E"
                }
                index += Character.charCount(point)
            }
        }
        return null
    }
    return scan(content.filter { !it.math && !it.code }) ?: scan(content) ?: ""
}

private fun encodeLinkDelims(target: String): String {
    val schemeEnd = target.indexOf("://")
    if (schemeEnd < 0) return target
    val afterScheme = schemeEnd + 3
    val suffixStart =
        listOf(
            target.indexOf('/', afterScheme),
            target.indexOf('?', afterScheme),
            target.indexOf('#', afterScheme),
        ).filter { it >= 0 }.minOrNull() ?: return target
    val prefix = target.take(suffixStart)
    val suffix = target.substring(suffixStart)
    val sb = StringBuilder(target.length)
    sb.append(prefix)
    for (c in suffix) {
        when (c) {
            '[' -> sb.append("%5B")
            ']' -> sb.append("%5D")
            '|' -> sb.append("%7C")
            '^' -> sb.append("%5E")
            '{' -> sb.append("%7B")
            '}' -> sb.append("%7D")
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

/**
 * True when a link target can actually be opened by the system handler.
 *
 * Uses `java.net.URI`, not `android.net.Uri`: this is a pure decision, it has to be unit-testable on
 * the JVM, and the Android stub throws for every URI method there. A target that does not parse is
 * not openable, which is the safe direction — the renderer then does not paint it as tappable.
 */
internal fun linkHostLabel(target: String): String? =
    try {
        val uri = java.net.URI(encodeLinkDelims(target))
        val host = uri.host?.takeIf { it.isNotBlank() }?.lowercase() ?: return null
        if (uri.port != -1) "$host:${uri.port}" else host
    } catch (_: java.net.URISyntaxException) {
        null
    }

internal fun isOpenableLink(target: String): Boolean =
    try {
        val uri = java.net.URI(encodeLinkDelims(target))
        val scheme = uri.scheme
        (scheme.equals("https", ignoreCase = true) || scheme.equals("http", ignoreCase = true)) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null
    } catch (_: java.net.URISyntaxException) {
        false
    }

internal fun openHttpLink(
    context: android.content.Context,
    target: String,
): String? {
    if (!isOpenableLink(target)) return context.getString(R.string.renderer_link_cannot_open)
    val uri = target.toUri()
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        null
    } catch (
        _: ActivityNotFoundException,
    ) {
        context.getString(R.string.renderer_link_no_app)
    } catch (_: SecurityException) {
        context.getString(R.string.renderer_link_cannot_open)
    }
}

/** Maximum link buttons extracted per paragraph; extra links stay inline in text. */
private const val MAX_LINK_ACTIONS = 6

private fun Modifier.quoteAccentBar(): Modifier =
    drawBehind {
        val barWidth = 2.dp.toPx()
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - barWidth else 0f
        drawRect(
            color = Color(0xFF99AABB),
            topLeft = Offset(left, 0f),
            size = Size(barWidth, size.height),
        )
    }.padding(start = 10.dp)

@Composable
fun DocumentBlock(
    block: ContentBlock,
    // ONE measurer per block instead of one per paragraph: every TextMeasurer carries its own
    // 8-entry layout cache, so a 40-paragraph answer used to hold 40 caches of the same text. The
    // default keeps the old single-argument call site working; the reader passes its own.
    measurer: TextMeasurer = rememberTextMeasurer(),
) {
    when (block) {
        is ContentBlock.Paragraph -> {
            RichText(block.content, measurer = measurer)
        }

        is ContentBlock.Heading -> {
            RichText(block.content, heading = block.level, measurer = measurer)
        }

        is ContentBlock.ListEntry -> {
            val depthPadding = (block.depth.coerceIn(0, MAX_LIST_LEVELS) * LIST_INDENT_DP).dp
            val quoteDesc = if (block.quoted) LocalResources.current.getString(R.string.renderer_quote) else null
            Row(
                modifier =
                    Modifier
                        .then(if (block.quoted) Modifier.quoteAccentBar() else Modifier)
                        .padding(start = depthPadding)
                        .semantics(mergeDescendants = true) {
                            if (quoteDesc != null) contentDescription = quoteDesc
                        },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val isTaskChecked = block.marker.endsWith("☑")
                val isTaskUnchecked = block.marker.endsWith("☐")
                Text(
                    block.marker,
                    fontSize = 16.sp,
                    color =
                        when {
                            isTaskChecked -> Color(0xFF81C784)
                            isTaskUnchecked -> Color(0xFF99AABB)
                            else -> Color.Unspecified
                        },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.widthIn(min = 22.dp),
                )
                RichText(block.content, modifier = Modifier.weight(1f), measurer = measurer)
            }
        }

        is ContentBlock.Quote -> {
            val quoteLabel = LocalResources.current.getString(R.string.renderer_quote)
            // Drawn directly via drawBehind instead of Row(IntrinsicSize.Min) + child Box so inline math
            // inside quotes (which uses BoxWithConstraints/SubcomposeLayout) never throws an intrinsics
            // IllegalStateException, while saving two layout nodes and a double measure pass.
            Box(
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) { contentDescription = quoteLabel }
                    .quoteAccentBar(),
            ) {
                RichText(block.content, measurer = measurer)
            }
        }

        is ContentBlock.Code -> {
            val lang = block.language.ifEmpty { null }
            Column {
                CodeHeaderBar(language = lang)
                CodeBlockScrollable(code = block.source, language = lang)
            }
        }

        is ContentBlock.Math -> {
            MathContent(block.source, block.complete, block.depth)
        }

        is ContentBlock.Table -> {
            // A table that still reaches here as ONE block is the small case: the reader expands
            // anything longer than a row into per-row items (RenderUnit.TableRowUnit), so this path
            // only draws a header-only table or a single row. The old 40-row cap and its
            // "N rows withheld" notice are gone with the cap — nothing is withheld any more.
            val resources = LocalResources.current
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (block.rows.isEmpty()) block.headers.forEach { RichText(it, heading = 4, measurer = measurer) }
                block.rows.forEachIndexed { rowIndex, cells ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        cells.forEachIndexed { index, cell ->
                            val label = block.headers.getOrNull(index).orEmpty()
                            if (label.isNotEmpty()) {
                                RichText(
                                    label,
                                    heading = 4,
                                    semanticsHeading = rowIndex == 0,
                                    textColor = Color(0xFFB8C4D4),
                                    measurer = measurer,
                                )
                            }
                            if (cell.isEmpty()) {
                                Text("—", fontSize = 16.sp, color = Color(0xFF7D8794))
                            } else {
                                RichText(cell, measurer = measurer, compactLinks = true)
                            }
                        }
                    }
                    // No rule after the LAST row: a trailing rule read as a table that continued below.
                    if (rowIndex < block.rows.lastIndex) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF5F646C)))
                    }
                }
                if (block.droppedCells > 0) {
                    RichText(
                        listOf(
                            InlineContent(
                                hiddenCellsText(resources, block.droppedCells),
                            ),
                        ),
                        heading = null,
                        measurer = measurer,
                    )
                }
            }
        }

        ContentBlock.Divider -> {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF5F646C)))
        }
    }
}

/** Draws edge fades, slate cue bars, bottom progress bar, and gesture exclusion when [scroll] can pan. */
internal fun Modifier.horizontalPanCues(scroll: ScrollState): Modifier =
    this
        .then(if (scroll.canScrollForward || scroll.canScrollBackward) Modifier.systemGestureExclusion() else Modifier)
        .drawWithCache {
            val cueColor = Color(0xFF99AABB)
            val trackColor = Color(0xFF2B3440)
            val thumbColor = Color(0xFF4DD0E1)
            val barWidth = 2.dp.toPx()
            val trackHeight = 2.dp.toPx()
            val trackInsetX = 6.dp.toPx().coerceAtMost(size.width / 6f)
            val fadeWidth = 18.dp.toPx().coerceAtMost(size.width / 3f)
            val insetY = 6.dp.toPx().coerceAtMost(size.height / 4f)
            val barHeight = (size.height - insetY * 2f).coerceAtLeast(0f)
            if (fadeWidth <= 0f || barHeight <= 0f) {
                return@drawWithCache onDrawWithContent { drawContent() }
            }
            val rightBrush =
                Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                    startX = size.width - fadeWidth,
                    endX = size.width,
                )
            val leftBrush =
                Brush.horizontalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
                    startX = 0f,
                    endX = fadeWidth,
                )
            onDrawWithContent {
                drawContent()
                val isRtl = layoutDirection == LayoutDirection.Rtl
                val hasRightCue = if (isRtl) scroll.canScrollBackward else scroll.canScrollForward
                val hasLeftCue = if (isRtl) scroll.canScrollForward else scroll.canScrollBackward
                if (hasRightCue) {
                    drawRect(
                        brush = rightBrush,
                        topLeft = Offset(size.width - fadeWidth, 0f),
                        size = Size(fadeWidth, size.height),
                    )
                    drawRect(
                        color = cueColor,
                        topLeft = Offset(size.width - barWidth, insetY),
                        size = Size(barWidth, barHeight),
                    )
                }
                if (hasLeftCue) {
                    drawRect(
                        brush = leftBrush,
                        topLeft = Offset.Zero,
                        size = Size(fadeWidth, size.height),
                    )
                    drawRect(
                        color = cueColor,
                        topLeft = Offset(0f, insetY),
                        size = Size(barWidth, barHeight),
                    )
                }
                val maxScroll = scroll.maxValue
                val trackWidth = (size.width - trackInsetX * 2f).coerceAtLeast(0f)
                if (maxScroll > 0 && trackWidth > 0f && size.height > trackHeight * 2f) {
                    val trackY = size.height - trackHeight
                    drawRect(
                        color = trackColor,
                        topLeft = Offset(trackInsetX, trackY),
                        size = Size(trackWidth, trackHeight),
                    )
                    val visibleW = size.width
                    val totalW = (visibleW + maxScroll).coerceAtLeast(1f)
                    val thumbFraction = (visibleW / totalW).coerceIn(0.12f, 1f)
                    val thumbW = (trackWidth * thumbFraction).coerceAtLeast(trackHeight * 2f).coerceAtMost(trackWidth)
                    val progress = (scroll.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
                    val orderedProgress = if (isRtl) 1f - progress else progress
                    val thumbLeft = trackInsetX + (trackWidth - thumbW) * orderedProgress
                    drawRect(
                        color = thumbColor,
                        topLeft = Offset(thumbLeft, trackY),
                        size = Size(thumbW, trackHeight),
                    )
                }
            }
        }

@Composable
private fun CodeHeaderBar(language: String?) {
    if (language == null) return
    Text(
        language,
        fontSize = 12.sp,
        color = Color(0xFFAACCCC),
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    )
}

/** Renders horizontally scrollable code with edge fades and slate cue bars only along directions that can pan. */
@Composable
private fun CodeBlockScrollable(
    code: String,
    language: String? = null,
    topPaddingDp: Dp = 6.dp,
    bottomPaddingDp: Dp = 6.dp,
    shape: Shape = RoundedCornerShape(8.dp),
    scroll: ScrollState = rememberScrollState(),
) {
    val highlighted = remember(code, language) { CodeSyntaxHighlighter.highlight(code, language) }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF10141A))
            .horizontalPanCues(scroll),
    ) {
        Text(
            highlighted,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            // Horizontal scroll per chunk, not per fence: a 5000-line fence would otherwise
            // put one scroll state and one huge measured node back into a single item.
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scroll)
                    .padding(horizontal = 8.dp)
                    .padding(top = topPaddingDp, bottom = bottomPaddingDp),
        )
    }
}

/**
 * Renders one [RenderUnit].
 *
 * The reader composes these instead of whole blocks, so a long code fence or a large table pays its
 * cost one item at a time instead of in a single measuring pass.
 */
@Composable
internal fun RenderUnitView(
    unit: RenderUnit,
    measurer: TextMeasurer = rememberTextMeasurer(),
    codeScrollStates: Map<String, ScrollState> = emptyMap(),
) {
    when (unit) {
        is RenderUnit.Whole -> {
            DocumentBlock(unit.block, measurer)
        }

        is RenderUnit.CodeChunk -> {
            val fallbackScroll = rememberScrollState()
            val sharedScroll = codeScrollStates[unit.blockKey] ?: fallbackScroll
            val chunkShape =
                when {
                    unit.isFirstChunk && unit.isLastChunk -> RoundedCornerShape(8.dp)
                    unit.isFirstChunk -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                    unit.isLastChunk -> RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)
                    else -> RectangleShape
                }
            Column {
                if (unit.isFirstChunk && unit.language != null) {
                    CodeHeaderBar(language = unit.language)
                }
                CodeBlockScrollable(
                    code = unit.text,
                    language = unit.highlightLanguage ?: unit.language,
                    topPaddingDp = if (unit.isFirstChunk) 6.dp else 0.dp,
                    bottomPaddingDp = if (unit.isLastChunk) 6.dp else 0.dp,
                    shape = chunkShape,
                    scroll = sharedScroll,
                )
            }
        }

        is RenderUnit.TableRowUnit -> {
            val cardShape = RoundedCornerShape(10.dp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(Color(0xFF0E1218))
                            .border(1.dp, Color(0xFF232A34), cardShape)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (unit.totalRows > 1) {
                        Text(
                            text = "${unit.rowIndex + 1} / ${unit.totalRows}",
                            fontSize = 10.sp,
                            color = Color(0xFF8E99A8),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    unit.cells.forEachIndexed { index, cell ->
                        val label = unit.headers.getOrNull(index).orEmpty()
                        // Heading semantics only on the first row, so a 100-row table does not become
                        // 100 heading stops for TalkBack.
                        if (label.isNotEmpty()) {
                            RichText(
                                label,
                                heading = 4,
                                semanticsHeading = unit.rowIndex == 0,
                                textColor = Color(0xFFB8C4D4),
                                measurer = measurer,
                            )
                        }
                        if (cell.isEmpty()) {
                            Text("—", fontSize = 16.sp, color = Color(0xFF7D8794))
                        } else {
                            RichText(cell, measurer = measurer, compactLinks = true)
                        }
                    }
                }
                // A rule between rows, never after the last: a trailing rule read as a table that
                // continued below.
                if (!unit.last) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF5F646C)))
                // Cells the parser dropped are announced after the LAST row of the table, which is
                // where the single-item branch used to put it. Only on the final unit, or a 40-row
                // table would repeat the same sentence 40 times.
                if (unit.last && unit.droppedCells > 0) {
                    val resources = LocalResources.current
                    RichText(
                        listOf(
                            InlineContent(
                                hiddenCellsText(resources, unit.droppedCells),
                            ),
                        ),
                        heading = null,
                        measurer = measurer,
                    )
                }
            }
        }
    }
}

private fun headingFontSize(heading: Int?) =
    when (heading) {
        1 -> 20.sp
        2 -> 18.sp
        3 -> 17.sp
        4, 5, 6 -> 15.sp
        else -> 16.sp
    }

@Composable
private fun RichText(
    content: List<InlineContent>,
    modifier: Modifier = Modifier,
    heading: Int? = null,
    semanticsHeading: Boolean = heading != null,
    textColor: Color = Color.White,
    measurer: TextMeasurer = rememberTextMeasurer(),
    compactLinks: Boolean = false,
) {
    val links = remember(content) { content.mapNotNull { it.link }.filter { isOpenableLink(it) }.distinct() }
    val linkActions = links.isNotEmpty()
    if (content.none { it.math }) {
        if (linkActions) {
            Column(modifier) {
                InlineRichText(
                    content,
                    emptyList(),
                    heading,
                    semanticsHeading = semanticsHeading,
                    textColor = textColor,
                )
                if (compactLinks) CompactLinkChips(links) else LinkActions(links)
            }
            return
        }
        InlineRichText(
            content,
            emptyList(),
            heading,
            modifier,
            semanticsHeading = semanticsHeading,
            textColor = textColor,
        )
        return
    }
    val density = LocalDensity.current
    val mathFontSize = if (heading != null) headingFontSize(heading) else 18.sp
    val math = rememberMathList(content, fontSize = mathFontSize)
    val fallbackSize = headingFontSize(heading)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = with(density) { maxWidth.toPx() }
        // ponytail: memoize per (content, maxWidth, drawables); recompute only when spans, width,
        // heading size or a typeset formula arrives.
        //
        // `math` is a KEY, not just a captured value. rememberMath is a produceState that yields null
        // on its first composition, so on the first pass every formula was measured from its raw
        // LaTeX source (never what gets drawn) and that wrong width was cached for the life of the
        // item. A formula wider than the screen stayed inline with no pan affordance, and a narrow one
        // was hoisted onto its own row for nothing. Keying on the drawables recomputes once the real
        // widths exist.
        val wide =
            remember(content, width, heading, math, density) {
                content.indices.filter { index ->
                    content[index].math && (
                        math[index]?.intrinsicWidth?.toFloat()
                            ?: measurer
                                .measure(
                                    content[index].text,
                                    TextStyle(
                                        fontSize = fallbackSize,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight =
                                            if (content[index].bold ||
                                                heading != null
                                            ) {
                                                FontWeight.Bold
                                            } else {
                                                null
                                            },
                                    ),
                                    softWrap = false,
                                    density = density,
                                ).size.width
                                .toFloat()
                    ) >
                        width
                }
            }
        if (wide.isEmpty()) {
            if (linkActions) {
                Column {
                    InlineRichText(content, math, heading, semanticsHeading = semanticsHeading, textColor = textColor)
                    if (compactLinks) CompactLinkChips(links) else LinkActions(links)
                }
            } else {
                InlineRichText(content, math, heading, semanticsHeading = semanticsHeading, textColor = textColor)
            }
        } else {
            Column {
                // ponytail: intact formula pan; upgrade to math-aware wrapping when renderer supports width.
                var start = 0
                wide.forEach { index ->
                    if (start <
                        index
                    ) {
                        InlineRichText(
                            content.subList(start, index),
                            math.subList(start, index),
                            heading,
                            semanticsHeading = semanticsHeading,
                            textColor = textColor,
                        )
                    }
                    MathContent(
                        source = content[index].text,
                        complete = true,
                        preResolvedDrawable = math[index],
                        fontSize = mathFontSize,
                    )
                    start = index + 1
                }
                if (start <
                    content.size
                ) {
                    InlineRichText(
                        content.subList(start, content.size),
                        math.subList(start, content.size),
                        heading,
                        semanticsHeading = semanticsHeading,
                        textColor = textColor,
                    )
                }
                if (linkActions) {
                    if (compactLinks) CompactLinkChips(links) else LinkActions(links)
                }
            }
        }
    }
}

@Composable
private fun CompactLinkChips(links: List<String>) {
    val context = LocalContext.current
    val shown = links.take(MAX_LINK_ACTIONS)
    val chipShape = RoundedCornerShape(14.dp)
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        shown.forEach { link ->
            val label = linkHostLabel(link) ?: link
            Box(
                modifier =
                    Modifier
                        .heightIn(max = 28.dp)
                        .clip(chipShape)
                        .background(Color(0xFF1A2636))
                        .border(1.dp, Color(0xFF3A4F6B), chipShape)
                        .clickable {
                            openHttpLink(context, link)?.let {
                                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                            }
                        }.padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = Color(0xFFA8C7FA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LinkActions(links: List<String>) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val groupLabel = resources.getString(R.string.renderer_links)
    // Same bound as the table: one 48dp full-width Button per distinct link means a paragraph with
    // twenty links stacked ~960dp of buttons into a single lazy item, several screens of scrolling on
    // a 466px display, after the reader had already traversed the same links inline. The remainder is
    // still reachable inside the text itself where the link is inline.
    val shown = links.take(MAX_LINK_ACTIONS)
    // The group used to carry a contentDescription and NOTHING else: TalkBack stopped on a "Links"
    // node that could not be activated, which is a dead stop. It now announces the count and offers
    // a real action — opening the first link — so the stop is actionable instead of decorative.
    // Each button below keeps its own URL as text, so the group label is not a duplicate of them.
    val groupHint =
        if (links.size == 1) {
            groupLabel
        } else {
            "$groupLabel (${links.size})"
        }
    // Localized: the action label is spoken by TalkBack, so it must follow the UI language, and it
    // carries the link count, so it is a plural.
    val actionLabel = resources.getQuantityString(R.plurals.renderer_links_action, links.size, links.size)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = false) {
                    contentDescription = groupHint
                    onClick(label = actionLabel) {
                        openHttpLink(context, shown.first())?.let {
                            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                        }
                        true
                    }
                },
    ) {
        shown.forEach { link ->
            Button(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp),
                // No `contentDescription` and no second `onClick(label)` action: the button's own text
                // is the URL, so the old semantics announced it twice and registered a duplicate
                // action ("Open link <url>") next to the button's real one.
                onClick = {
                    openHttpLink(context, link)?.let {
                        Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                    }
                },
            ) { Text(link, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (links.size > shown.size) {
            Text(
                resources.getQuantityString(
                    R.plurals.renderer_hidden_links,
                    links.size - shown.size,
                    links.size - shown.size,
                ),
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun InlineRichText(
    content: List<InlineContent>,
    math: List<Drawable?>,
    heading: Int?,
    modifier: Modifier = Modifier,
    semanticsHeading: Boolean = heading != null,
    textColor: Color = Color.White,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // Both structures are hoisted out of the composition body: they were rebuilt on EVERY
    // recomposition of the paragraph (scroll, ripple, a sibling changing), which is the one place this
    // renderer allocates per frame. The keys are exactly what they read — the spans, the typeset
    // drawables, the heading level and the density — and `content`/`math` compare structurally
    // (InlineContent is a data class, a Drawable compares by identity), not by re-hashing paragraph
    // text, so an unchanged paragraph hits the cache.
    val inline =
        remember(content, math, density) {
            if (math.isEmpty()) {
                emptyMap()
            } else {
                math
                    .mapIndexedNotNull { index, drawable ->
                        drawable?.let {
                            "math$index" to
                                InlineTextContent(
                                    Placeholder(
                                        with(density) { it.intrinsicWidth.toSp() },
                                        with(density) { it.intrinsicHeight.toSp() },
                                        PlaceholderVerticalAlign.TextCenter,
                                    ),
                                ) { MathCanvas(drawable, content[index].text) }
                        }
                    }.toMap()
            }
        }
    var pendingInlineLink by remember(content) { mutableStateOf<String?>(null) }
    val strikeFlags = remember(content) { content.map { ResponseParser.isStrikethrough(it) } }
    val text =
        remember(content, strikeFlags, math, heading, context) {
            buildAnnotatedString {
                append(paragraphDirectionMarker(content))
                content.forEachIndexed { index, span ->
                    if (math.getOrNull(index) != null) {
                        appendInlineContent("math$index", span.text)
                        return@forEachIndexed
                    }
                    // Paint a link only when it can actually be opened. Relative links, bare domains,
                    // mailto: and javascript: used to render blue and underlined with no click action,
                    // so the reader was told "this is tappable" and nothing happened.
                    val link = span.link?.takeIf { isOpenableLink(it) }
                    val isStrike = strikeFlags.getOrNull(index) == true
                    val decoration =
                        when {
                            link != null && isStrike -> {
                                TextDecoration.combine(
                                    listOf(TextDecoration.Underline, TextDecoration.LineThrough),
                                )
                            }

                            link != null -> {
                                TextDecoration.Underline
                            }

                            isStrike -> {
                                TextDecoration.LineThrough
                            }

                            else -> {
                                null
                            }
                        }
                    val style =
                        SpanStyle(
                            fontWeight = if (span.bold || heading != null) FontWeight.Bold else null,
                            fontStyle = if (span.italic || span.math) FontStyle.Italic else null,
                            fontFamily = if (span.code) FontFamily.Monospace else null,
                            background = if (span.code) Color(0xFF25282D) else Color.Unspecified,
                            color = if (link != null) Color(0xFFA8C7FA) else Color.Unspecified,
                            textDecoration = decoration,
                        )
                    withStyle(style) {
                        if (link != null) {
                            // ponytail: inline links have no guaranteed 48dp target; add
                            // separate accessible actions when they preserve paragraph flow.
                            withLink(
                                LinkAnnotation.Clickable(link) {
                                    pendingInlineLink = link
                                },
                            ) {
                                append(BIDI_ISOLATE_OPEN)
                                append(span.text)
                                append(BIDI_ISOLATE_CLOSE)
                            }
                        } else {
                            append(BIDI_ISOLATE_OPEN)
                            append(span.text)
                            append(BIDI_ISOLATE_CLOSE)
                        }
                    }
                }
            }
        }
    val size = headingFontSize(heading)
    val lineH = (size.value + 6f).sp
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (inline.isNotEmpty()) {
            // Compose foundation text supplies inline native math placeholders.
            androidx.compose.foundation.text.BasicText(
                text,
                modifier =
                    Modifier.fillMaxWidth().semantics {
                        if (semanticsHeading) {
                            heading()
                        }
                    },
                inlineContent = inline,
                style = TextStyle(color = textColor, fontSize = size, lineHeight = lineH),
            )
        } else {
            Text(
                text,
                color = textColor,
                modifier =
                    Modifier.fillMaxWidth().semantics {
                        if (semanticsHeading) {
                            heading()
                        }
                    },
                fontSize = size,
                lineHeight = lineH,
            )
        }
        val confirmUrl = pendingInlineLink
        if (confirmUrl != null) {
            val hostLabel = linkHostLabel(confirmUrl) ?: confirmUrl
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161B22))
                        .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    LocalResources.current.getString(R.string.renderer_open_host_confirm, hostLabel),
                    fontSize = 12.sp,
                    color = Color(0xFFD0D7E2),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding =
                            androidx.compose.foundation.layout
                                .PaddingValues(horizontal = 8.dp),
                        onClick = {
                            pendingInlineLink = null
                            openHttpLink(context, confirmUrl)?.let {
                                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Text(
                            LocalResources.current.getString(R.string.renderer_open_confirm),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    androidx.wear.compose.material3.OutlinedButton(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding =
                            androidx.compose.foundation.layout
                                .PaddingValues(horizontal = 8.dp),
                        onClick = { pendingInlineLink = null },
                    ) {
                        Text(
                            LocalResources.current.getString(R.string.renderer_open_cancel),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The hidden-cell note falls back to English when no translation exists, so the count uses ASCII
 * digits. `getQuantityString` formats with the READER's locale, which produced
 * "٢ more cells were dropped" inside an English sentence on an Arabic watch (#49).
 */
internal fun hiddenCellsText(
    resources: Resources,
    count: Int,
): String =
    String.format(
        Locale.ENGLISH,
        resources.getQuantityText(R.plurals.renderer_hidden_cells, count).toString(),
        count,
    )
