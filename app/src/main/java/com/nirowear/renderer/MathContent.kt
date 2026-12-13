package com.nirowear.renderer

import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.wear.compose.material3.Text
import com.nirowear.R

/**
 * The renderer the app draws with.
 *
 * Typed as [MathRenderer] on purpose: ARCHITECTURE.md requires the UI not to bind to one math
 * library, and this is that seam. The interface previously had one implementation, no type
 * reference, and a direct call to the singleton — so the abstraction was decorative.
 */
private val mathRenderer: MathRenderer = NativeMathRenderer

@Composable
fun rememberMath(
    source: String,
    complete: Boolean = true,
    fontSize: TextUnit = 18.sp,
    maxWidthPx: Int = 0,
): Drawable? {
    val px = with(LocalDensity.current) { fontSize.toPx() }
    // Seed synchronously on cache hit (avoiding a raw LaTeX flash and skipping coroutine launch),
    // and retain the rendered Drawable in state so LRU cache eviction never flashes raw LaTeX.
    var drawable by remember(source, complete, px, maxWidthPx) {
        mutableStateOf(if (complete) mathRenderer.cached(source, px, maxWidthPx) else null)
    }
    val cachedMiss = complete && drawable == null && mathRenderer.isCachedMiss(source, px, maxWidthPx)
    if (complete && drawable == null && !cachedMiss) {
        LaunchedEffect(source, px, maxWidthPx) {
            drawable = mathRenderer.render(source, px, maxWidthPx)
        }
    }
    return drawable
}

@Composable
fun rememberMathList(
    content: List<InlineContent>,
    fontSize: TextUnit = 18.sp,
    maxWidthPx: Int = 0,
): List<Drawable?> {
    val px = with(LocalDensity.current) { fontSize.toPx() }
    var resolved by remember(content, px, maxWidthPx) {
        mutableStateOf(
            content.map { if (it.math) mathRenderer.cached(it.text, px, maxWidthPx) else null },
        )
    }
    LaunchedEffect(content, px, maxWidthPx) {
        if (content.indices.none {
                content[it].math &&
                    resolved[it] == null &&
                    !mathRenderer.isCachedMiss(content[it].text, px, maxWidthPx)
            }
        ) {
            return@LaunchedEffect
        }
        val next = resolved.toMutableList()
        var changed = false
        for (i in content.indices) {
            if (content[i].math &&
                next[i] == null &&
                !mathRenderer.isCachedMiss(content[i].text, px, maxWidthPx)
            ) {
                val rendered = mathRenderer.render(content[i].text, px, maxWidthPx)
                if (rendered != null) {
                    next[i] = rendered
                    changed = true
                }
            }
        }
        if (changed) {
            resolved = next.toList()
        }
    }
    return resolved
}

@Composable
fun MathContent(
    source: String,
    complete: Boolean,
    depth: Int = 0,
    preResolvedDrawable: Drawable? = null,
    fontSize: TextUnit = 18.sp,
    contentMaxWidthPx: Int = 0,
) {
    val depthPadDp = (depth.coerceIn(0, 4) * 16).dp
    val density = LocalDensity.current
    if (contentMaxWidthPx > 0) {
        val depthPadPx = with(density) { depthPadDp.roundToPx() }
        val maxWidthPx = (contentMaxWidthPx - depthPadPx).coerceAtLeast(0)
        Box(Modifier.fillMaxWidth().padding(start = depthPadDp)) {
            MathContentInner(
                source = source,
                complete = complete,
                preResolvedDrawable = preResolvedDrawable,
                fontSize = fontSize,
                maxWidthPx = maxWidthPx,
            )
        }
    } else {
        // A display inside a list item keeps the item's indentation. The bullet itself is gone — the
        // formula is extracted before the list is parsed — but a flush-left formula under an indented
        // paragraph reads as a different document.
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(start = depthPadDp),
        ) {
            val maxWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth.coerceAtLeast(0) else 0
            MathContentInner(
                source = source,
                complete = complete,
                preResolvedDrawable = preResolvedDrawable,
                fontSize = fontSize,
                maxWidthPx = maxWidthPx,
            )
        }
    }
}

@Composable
private fun MathContentInner(
    source: String,
    complete: Boolean,
    preResolvedDrawable: Drawable?,
    fontSize: TextUnit,
    maxWidthPx: Int,
) {
    val horizontalPadPx = with(LocalDensity.current) { 16.dp.roundToPx() }
    val renderMaxWidthPx = if (maxWidthPx > horizontalPadPx) maxWidthPx - horizontalPadPx else maxWidthPx
    val needsWidthRefinement =
        preResolvedDrawable == null ||
            (renderMaxWidthPx > 0 && preResolvedDrawable.intrinsicWidth > renderMaxWidthPx)
    val computed =
        rememberMath(
            source = source,
            complete = complete && needsWidthRefinement,
            fontSize = fontSize,
            maxWidthPx = renderMaxWidthPx,
        )
    val drawable = computed ?: preResolvedDrawable
    if (drawable == null) {
        Text(
            text = source,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = Color(0xFFD0D7E2),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        val scroll = rememberScrollState()
        val needsPan =
            (renderMaxWidthPx > 0 && drawable.intrinsicWidth > renderMaxWidthPx) ||
                scroll.canScrollForward ||
                scroll.canScrollBackward
        var inspectOpen by remember { mutableStateOf(false) }
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (needsPan) Modifier.horizontalPanCues(scroll) else Modifier)
                .padding(start = 4.dp, end = 6.dp, bottom = if (needsPan) 6.dp else 0.dp)
                .horizontalScroll(scroll),
        ) {
            Box(
                Modifier
                    .padding(end = 6.dp)
                    .then(
                        if (source.isNotBlank()) {
                            Modifier.clickable { inspectOpen = true }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                MathCanvas(drawable, source)
            }
        }
        if (inspectOpen && source.isNotBlank()) {
            MathInspectDialog(
                source = source,
                baseFontSize = fontSize,
                onDismiss = { inspectOpen = false },
            )
        }
    }
}

@Composable
private fun MathInspectDialog(
    source: String,
    baseFontSize: TextUnit,
    onDismiss: () -> Unit,
) {
    val zoomLevels = remember { listOf(0.8f, 1.0f, 1.25f) }
    val zoomLabels = remember { listOf("80%", "100%", "125%") }
    var zoomIndex by remember { mutableIntStateOf(1) }
    val zoomedFontSize = (baseFontSize.value * zoomLevels[zoomIndex]).sp
    val zoomedDrawable =
        rememberMath(
            source = source,
            complete = true,
            fontSize = zoomedFontSize,
            maxWidthPx = 0,
        )
    var lastDrawable by remember(source) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(source, zoomedDrawable) {
        if (zoomedDrawable != null) {
            lastDrawable = zoomedDrawable
        }
    }
    val displayDrawable = zoomedDrawable ?: lastDrawable
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val chipShape = RoundedCornerShape(18.dp)
    val resources = LocalResources.current
    val zoomDesc = resources.getString(R.string.renderer_math_zoom_description, zoomLabels[zoomIndex])
    val closeDesc = resources.getString(R.string.renderer_close_description)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(onBack = onDismiss)
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(top = 18.dp, bottom = 16.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .clip(chipShape)
                            .background(Color(0xFF1A222D))
                            .border(1.dp, Color(0xFF334155), chipShape)
                            .semantics {
                                role = Role.Button
                                contentDescription = zoomDesc
                            }.clickable { zoomIndex = (zoomIndex + 1) % zoomLevels.size }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = zoomLabels[zoomIndex],
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFA8C7FA),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .clip(chipShape)
                            .background(Color(0xFF1A222D))
                            .border(1.dp, Color(0xFF334155), chipShape)
                            .semantics {
                                role = Role.Button
                                contentDescription = closeDesc
                            }.clickable(onClick = onDismiss)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "✕",
                        fontSize = 14.sp,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .systemGestureExclusion()
                        .horizontalScroll(hScroll)
                        .verticalScroll(vScroll)
                        .padding(horizontal = 32.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (displayDrawable != null) {
                    MathCanvas(displayDrawable, source)
                } else {
                    Text(
                        text = source,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        color = Color(0xFFD0D7E2),
                    )
                }
            }
        }
    }
}

@Composable
fun MathCanvas(
    drawable: Drawable,
    source: String,
) {
    val density = LocalDensity.current
    val description = LocalResources.current.getString(R.string.renderer_math_description, source)
    Canvas(
        Modifier
            .size(
                with(density) { drawable.intrinsicWidth.toDp() },
                with(density) { drawable.intrinsicHeight.toDp() },
            ).semantics { contentDescription = description },
    ) {
        drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
        drawable.draw(drawContext.canvas.nativeCanvas)
    }
}
