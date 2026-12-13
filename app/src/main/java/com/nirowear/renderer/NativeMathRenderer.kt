package com.nirowear.renderer

import android.graphics.Color
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ru.noties.jlatexmath.JLatexMathDrawable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Native LaTeX typesetting via JLaTeXMath.
 *
 * Licensing: JLaTeXMath is GPL v2-or-later **with an independent-module linking exception**
 * ("permission to link this library with independent modules to produce an executable, regardless
 * of the license terms of these independent modules, and to copy and distribute the resulting
 * executable under terms of your choice"). That exception is what makes it usable from this
 * MIT-licensed application. The GPL text, the exception, the bundled-font notices and the
 * corresponding-source offer ship in `assets/legal/` and are surfaced in-app.
 *
 * Safety: assistant output is untrusted, so admission is decided by [NativeMathGuard] before the
 * parser sees anything, and the result is bounds-checked. A refused formula falls back to readable
 * source text rather than rendering blank.
 */
object NativeMathRenderer : MathRenderer {
    private val mutex = Mutex() // JLaTeXMath maintains shared parser/font state.

    private fun newLayoutExecutor(): ExecutorService =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "nirowear-math-layout").apply { isDaemon = true }
        }

    @Volatile
    private var layoutExecutor: ExecutorService = newLayoutExecutor()
    private const val COLD_MATH_RENDER_TIMEOUT_MS = 6_000L
    private const val MATH_RENDER_TIMEOUT_MS = 3_000L

    @Volatile
    private var initializedFontLoad = false

    /**
     * Last results, most recently used last. JLaTeXMath holds vector `TeXIcon` trees (no Bitmap
     * allocation), so 256 covers multi-formula automata/math answers without scroll eviction thrash,
     * while caching deterministic failures avoids re-running failed parses on every scroll-in.
     */
    private const val CACHE_ENTRIES = 256
    private const val PREVIEW_CACHE_ENTRIES = 24

    // Vector bounds: JLatexMathDrawable replays vector TeXIcon drawing directly without allocating
    // a backing Bitmap. Keep generous bounds so tall multi-row cases/align/matrices remain drawable.
    private const val MAX_WIDTH = 16_384
    private const val MAX_HEIGHT = 4_096
    private const val MAX_PIXELS = 12_000_000L

    /** The last rung of the math contract ("modest scaling") — never smaller than this. */
    private const val MIN_SCALE = 0.5f

    internal sealed interface Outcome<out T> {
        data class Hit<T>(
            val value: T,
        ) : Outcome<T>

        data object Failed : Outcome<Nothing>

        data object TransientError : Outcome<Nothing>

        data object TimedOut : Outcome<Nothing>
    }

    internal fun shouldCacheMiss(outcome: Outcome<*>): Boolean = outcome === Outcome.Failed

    private data class MathCacheKey(
        val source: String,
        val textSizePx: Float,
        val quantizedMaxWidthPx: Int,
    )

    private fun quantizeMaxWidth(maxWidthPx: Int): Int =
        if (maxWidthPx <= 0) 0 else ((maxWidthPx / 16) * 16).coerceAtLeast(16)

    private sealed interface CacheEntry {
        data class Hit(
            val drawable: Drawable,
        ) : CacheEntry

        data object Miss : CacheEntry
    }

    private fun newLruCache(capacity: Int): MutableMap<MathCacheKey, CacheEntry> =
        object : LinkedHashMap<MathCacheKey, CacheEntry>(capacity, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MathCacheKey, CacheEntry>) = size > capacity
        }

    private val cache = newLruCache(CACHE_ENTRIES)
    private val previewCache = newLruCache(PREVIEW_CACHE_ENTRIES)

    override fun cached(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int,
    ): Drawable? {
        val key = MathCacheKey(source, textSizePx, quantizeMaxWidth(maxWidthPx))
        return synchronized(cache) { (cache[key] as? CacheEntry.Hit)?.drawable }
    }

    override fun isCachedMiss(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int,
    ): Boolean {
        val key = MathCacheKey(source, textSizePx, quantizeMaxWidth(maxWidthPx))
        return synchronized(cache) { cache[key] === CacheEntry.Miss }
    }

    private fun cachedEntry(
        targetCache: MutableMap<MathCacheKey, CacheEntry>,
        key: MathCacheKey,
    ): CacheEntry? = synchronized(targetCache) { targetCache[key] }

    override suspend fun render(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int,
    ): Drawable? = renderWithCache(cache, source, textSizePx, maxWidthPx)

    /**
     * Renders a NiroBoard live-preview formula using a separate LRU cache so keystrokes never
     * evict reader formulas from the main cache.
     */
    suspend fun renderPreview(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int = 0,
    ): Drawable? = renderWithCache(previewCache, source, textSizePx, maxWidthPx)

    private sealed interface LayoutOutcome {
        data class Ok(
            val drawable: Drawable,
        ) : LayoutOutcome

        data object ParseFailure : LayoutOutcome

        data object TransientOom : LayoutOutcome
    }

    private suspend fun renderWithCache(
        targetCache: MutableMap<MathCacheKey, CacheEntry>,
        source: String,
        textSizePx: Float,
        maxWidthPx: Int,
    ): Drawable? =
        withContext(Dispatchers.Default) {
            val qWidth = quantizeMaxWidth(maxWidthPx)
            val key = MathCacheKey(source, textSizePx, qWidth)
            cachedEntry(targetCache, key)?.let { entry ->
                return@withContext (entry as? CacheEntry.Hit)?.drawable
            }
            if (!NativeMathGuard.isSafe(source)) {
                rememberMiss(targetCache, key)
                return@withContext null
            }

            repeat(2) { attempt ->
                currentCoroutineContext().ensureActive()
                val outcomeResult =
                    mutex.withLock {
                        cachedEntry(targetCache, key)?.let { entry ->
                            return@withLock Outcome.Hit((entry as? CacheEntry.Hit)?.drawable)
                        }
                        // Never allow external coroutine cancellation while JLaTeXMath owns the single
                        // worker thread: unlocking early caused the next caller to queue behind an
                        // uninterruptible render, hit false timeouts, and swap a 2nd concurrent thread
                        // onto JLaTeXMath's non-thread-safe static font/macro maps.
                        withContext(NonCancellable) {
                            layoutToFitLocked(targetCache, key, source, textSizePx, qWidth)
                        }
                    }
                when (outcomeResult) {
                    is Outcome.Hit -> {
                        return@withContext outcomeResult.value
                    }

                    Outcome.Failed -> {
                        return@withContext null
                    }

                    Outcome.TransientError -> {
                        return@withContext null
                    }

                    Outcome.TimedOut -> {
                        if (attempt == 0) delay(150L)
                    }
                }
            }
            null
        }

    private suspend fun tryMathLineBreak(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int,
        naturalWidth: Int,
    ): Drawable? {
        if (maxWidthPx <= 0 || naturalWidth <= maxWidthPx) return null
        val maxColsEstimate = (maxWidthPx / (textSizePx * 0.55f)).toInt().coerceIn(14, 48)
        val wrappedSource = MathLineBreaker.wrapTopLevelEquation(source, maxColsEstimate) ?: return null
        val wrappedOutcome = layoutBounded(wrappedSource, textSizePx)
        val wrapped = (wrappedOutcome as? Outcome.Hit)?.value ?: return null
        if (!fits(wrapped)) return null
        if (wrapped.intrinsicWidth >= naturalWidth * 0.92f) return null
        return wrapped
    }

    private suspend fun layoutToFitLocked(
        targetCache: MutableMap<MathCacheKey, CacheEntry>,
        key: MathCacheKey,
        source: String,
        textSizePx: Float,
        maxWidthPx: Int,
    ): Outcome<Drawable?> {
        val first =
            when (val outcome = layoutBounded(source, textSizePx)) {
                is Outcome.Hit -> {
                    outcome.value
                }

                Outcome.Failed -> {
                    rememberMiss(targetCache, key)
                    return Outcome.Failed
                }

                Outcome.TransientError -> {
                    return Outcome.TransientError
                }

                Outcome.TimedOut -> {
                    return Outcome.TimedOut
                }
            }
        if (fits(first)) {
            val broken = tryMathLineBreak(source, textSizePx, maxWidthPx, first.intrinsicWidth)
            return Outcome.Hit(remember(targetCache, key, broken ?: first))
        }
        if (first.intrinsicWidth <= 0 || first.intrinsicHeight <= 0) {
            rememberMiss(targetCache, key)
            return Outcome.Failed
        }
        val brokenHuge = tryMathLineBreak(source, textSizePx, maxWidthPx, first.intrinsicWidth)
        if (brokenHuge != null) {
            return Outcome.Hit(remember(targetCache, key, brokenHuge))
        }
        // JLaTeXMath adds Insets(4,4,4,4) + (int)(0.18f * size) on all 4 sides (~2*4 + 0.36*size).
        val inset = 2f * (4f + 0.18f * textSizePx) + 4f
        val contentW = (first.intrinsicWidth - inset).coerceAtLeast(1f)
        val contentH = (first.intrinsicHeight - inset).coerceAtLeast(1f)
        val ratio =
            minOf(
                (MAX_WIDTH - inset) / contentW,
                (MAX_HEIGHT - inset) / contentH,
                sqrt(
                    (MAX_PIXELS - inset * (contentW + contentH)).coerceAtLeast(1f) /
                        (contentW * contentH),
                ),
            )
        if (ratio < MIN_SCALE) {
            rememberMiss(targetCache, key)
            return Outcome.Failed
        }
        var scaledSize = textSizePx * ratio.coerceIn(MIN_SCALE, 1f)
        if (scaledSize >= textSizePx) {
            rememberMiss(targetCache, key)
            return Outcome.Failed
        }
        repeat(2) { step ->
            when (val scaledOutcome = layoutBounded(source, scaledSize)) {
                is Outcome.Hit -> {
                    if (fits(scaledOutcome.value)) {
                        return Outcome.Hit(remember(targetCache, key, scaledOutcome.value))
                    }
                    if (step == 0) {
                        val nextSize = (scaledSize * 0.92f).coerceAtLeast(textSizePx * MIN_SCALE)
                        if (nextSize < scaledSize) {
                            scaledSize = nextSize
                            return@repeat
                        }
                    }
                    rememberMiss(targetCache, key)
                    return Outcome.Failed
                }

                Outcome.Failed -> {
                    rememberMiss(targetCache, key)
                    return Outcome.Failed
                }

                Outcome.TransientError -> {
                    return Outcome.TransientError
                }

                Outcome.TimedOut -> {
                    return Outcome.TimedOut
                }
            }
        }
        rememberMiss(targetCache, key)
        return Outcome.Failed
    }

    internal suspend fun <T : Any> executeLayoutWithTimeout(
        timeoutMs: Long = MATH_RENDER_TIMEOUT_MS,
        layouter: () -> T?,
    ): Outcome<T> {
        val executor = layoutExecutor
        val outcome: Outcome<T> =
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Outcome<T>> { cont ->
                    val future =
                        try {
                            executor.submit {
                                val result =
                                    try {
                                        layouter()
                                    } catch (_: OutOfMemoryError) {
                                        if (cont.isActive) cont.resume(Outcome.TransientError)
                                        return@submit
                                    } catch (_: Throwable) {
                                        null
                                    }
                                if (cont.isActive) {
                                    cont.resume(
                                        if (result != null) {
                                            Outcome.Hit(result)
                                        } else {
                                            Outcome.Failed
                                        },
                                    )
                                }
                            }
                        } catch (_: RejectedExecutionException) {
                            if (cont.isActive) cont.resume(Outcome.TransientError)
                            null
                        } catch (_: Throwable) {
                            if (cont.isActive) cont.resume(Outcome.Failed)
                            null
                        }
                    if (future != null) {
                        cont.invokeOnCancellation { future.cancel(true) }
                    }
                }
            } ?: Outcome.TimedOut
        if (outcome === Outcome.TimedOut && layoutExecutor === executor) {
            // A wedged JLaTeXMath parse never checks Thread.isInterrupted(); swap to a fresh thread so
            // subsequent formulas do not queue behind it. Parse failures must NOT churn the executor.
            layoutExecutor = newLayoutExecutor()
            executor.shutdownNow()
        }
        return outcome
    }

    internal fun currentExecutorIdentity(): ExecutorService = layoutExecutor

    private suspend fun layoutBounded(
        source: String,
        textSizePx: Float,
    ): Outcome<Drawable> {
        val timeout = if (initializedFontLoad) MATH_RENDER_TIMEOUT_MS else COLD_MATH_RENDER_TIMEOUT_MS
        val rawOutcome =
            executeLayoutWithTimeout(timeout) {
                when (val r = layoutAttempt(source, textSizePx)) {
                    is LayoutOutcome.Ok -> {
                        initializedFontLoad = true
                        r
                    }

                    else -> {
                        r
                    }
                }
            }
        return when (rawOutcome) {
            is Outcome.Hit -> {
                when (val inner = rawOutcome.value) {
                    is LayoutOutcome.Ok -> Outcome.Hit(inner.drawable)
                    LayoutOutcome.ParseFailure -> Outcome.Failed
                    LayoutOutcome.TransientOom -> Outcome.TransientError
                }
            }

            Outcome.Failed -> {
                Outcome.Failed
            }

            Outcome.TransientError -> {
                Outcome.TransientError
            }

            Outcome.TimedOut -> {
                Outcome.TimedOut
            }
        }
    }

    /** One typeset attempt. Exceptions are the library's; they mean "no rendering", not "crash". */
    private fun layoutAttempt(
        source: String,
        textSizePx: Float,
    ): LayoutOutcome =
        try {
            val normalized = normalizeLatexForJLatexMath(source)
            val drawable =
                JLatexMathDrawable
                    .builder(normalized)
                    .textSize(textSizePx)
                    .color(Color.WHITE)
                    .padding(4)
                    .build()
            LayoutOutcome.Ok(drawable)
        } catch (_: RuntimeException) {
            LayoutOutcome.ParseFailure
        } catch (_: StackOverflowError) {
            LayoutOutcome.ParseFailure
        } catch (_: OutOfMemoryError) {
            LayoutOutcome.TransientOom
        }

    private fun fits(drawable: Drawable): Boolean {
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        return width in 1..MAX_WIDTH &&
            height in 1..MAX_HEIGHT &&
            width.toLong() * height <= MAX_PIXELS
    }

    private fun remember(
        targetCache: MutableMap<MathCacheKey, CacheEntry>,
        key: MathCacheKey,
        drawable: Drawable,
    ): Drawable {
        synchronized(targetCache) { targetCache[key] = CacheEntry.Hit(drawable) }
        return drawable
    }

    private fun rememberMiss(
        targetCache: MutableMap<MathCacheKey, CacheEntry>,
        key: MathCacheKey,
    ) {
        synchronized(targetCache) { targetCache[key] = CacheEntry.Miss }
    }
}

/**
 * Pure-Kotlin, JVM-testable math-aware equation line breaker.
 *
 * Splits wide single-line top-level equations at depth-0 relations, arrows, binary `+`/`-`, or
 * commas outside `{...}`, `\left...\right`, and `\begin{...}...\end{...}`, producing a valid
 * `\begin{aligned}...\end{aligned}` block capped at 5 lines.
 */
internal object MathLineBreaker {
    private const val MAX_LINES = 5

    private enum class BreakKind {
        STRONG,
        WEAK_OP,
        COMMA,
    }

    private data class BreakPoint(
        val start: Int,
        val end: Int,
        val kind: BreakKind,
        val breakBefore: Boolean,
    )

    private val SKIP_ENV_NAMES =
        setOf(
            "aligned",
            "aligned*",
            "align",
            "align*",
            "alignat",
            "alignat*",
            "alignedat",
            "alignedat*",
            "cases",
            "cases*",
            "dcases",
            "dcases*",
            "rcases",
            "rcases*",
            "drcases",
            "drcases*",
            "matrix",
            "matrix*",
            "pmatrix",
            "pmatrix*",
            "bmatrix",
            "bmatrix*",
            "Bmatrix",
            "Bmatrix*",
            "vmatrix",
            "vmatrix*",
            "Vmatrix",
            "Vmatrix*",
            "smallmatrix",
            "psmallmatrix",
            "bsmallmatrix",
            "Bsmallmatrix",
            "vsmallmatrix",
            "Vsmallmatrix",
            "gather",
            "gather*",
            "gathered",
            "gathered*",
            "array",
            "tabular",
            "split",
            "multline",
            "multline*",
            "flalign",
            "flalign*",
            "eqnarray",
            "eqnarray*",
            "equation",
            "equation*",
            "subequations",
            "subarray",
        )

    private val STRONG_CMD_BREAKS =
        setOf(
            "iff",
            "Longleftrightarrow",
            "implies",
            "Longrightarrow",
            "Longleftarrow",
            "impliedby",
            "Rightarrow",
            "Leftarrow",
            "Leftrightarrow",
            "leftrightarrow",
            "longrightarrow",
            "longleftarrow",
            "rightarrow",
            "leftarrow",
            "to",
            "mapsto",
            "leq",
            "geq",
            "neq",
            "approx",
            "equiv",
            "simeq",
            "cong",
            "sim",
            "propto",
            "le",
            "ge",
            "ne",
            "subset",
            "subseteq",
            "supset",
            "supseteq",
            "in",
            "notin",
            "coloneqq",
            "eqqcolon",
            "coloneq",
            "eqcolon",
            "defeq",
        )

    private val WEAK_CMD_BREAKS =
        setOf(
            "pm",
            "mp",
            "oplus",
            "otimes",
            "cup",
            "cap",
            "setminus",
        )

    private val OPT_ARG_CMDS =
        setOf(
            "sqrt",
            "xrightarrow",
            "xleftarrow",
            "xRightarrow",
            "xLeftarrow",
            "xhookrightarrow",
            "xmapsto",
            "xleftrightarrow",
        )

    private val ZERO_WIDTH_CMDS =
        setOf(
            "left",
            "right",
            "not",
            "big",
            "Big",
            "bigg",
            "Bigg",
            "bigm",
            "Bigm",
            "biggm",
            "Biggm",
            "bigl",
            "bigr",
            "Bigl",
            "Bigr",
            "mathrm",
            "mathbf",
            "mathit",
            "mathcal",
            "mathbb",
            "mathsf",
            "mathtt",
            "boldsymbol",
            "bm",
            "pmb",
            "mathbfit",
            "symbf",
            "operatorname",
            "text",
            "textbf",
            "textit",
            "textrm",
            "textsf",
            "texttt",
            "mbox",
            "frac",
            "dfrac",
            "tfrac",
            "sqrt",
            "overline",
            "underline",
            "hat",
            "bar",
            "vec",
            "tilde",
            "dot",
            "ddot",
            "overset",
            "underset",
            "stackrel",
        )

    private val WIDE_RELATION_CMDS =
        setOf(
            "iff",
            "Longleftrightarrow",
            "implies",
            "Longrightarrow",
            "Longleftarrow",
            "longrightarrow",
            "longleftarrow",
        )

    private val MEDIUM_OPERATOR_CMDS =
        setOf(
            "Rightarrow",
            "Leftarrow",
            "Leftrightarrow",
            "rightarrow",
            "leftarrow",
            "to",
            "mapsto",
            "leq",
            "geq",
            "neq",
            "approx",
            "equiv",
            "le",
            "ge",
            "ne",
            "times",
            "cdot",
            "pm",
            "mp",
            "oplus",
            "otimes",
        )

    private val BEGIN_ENV_PATTERN = Regex("\\\\begin\\{\\s*([a-zA-Z]+\\*?)\\s*\\}")

    fun wrapTopLevelEquation(
        source: String,
        maxColsEstimate: Int = 24,
    ): String? {
        val trimmed = source.trim()
        if (trimmed.isEmpty() || maxColsEstimate < 8) return null
        if (containsUnescapedLineBreak(trimmed)) return null
        if (containsSkipEnvironment(trimmed)) return null
        if (estimateVisualCols(trimmed) <= maxColsEstimate) return null

        val scan = scanBreakPoints(trimmed)
        if (scan.hasTopLevelAmpersand || scan.breaks.isEmpty()) return null

        val lines = splitSegments(trimmed, scan.breaks, maxColsEstimate)
        if (lines.size < 2) return null

        return formatAligned(lines, maxColsEstimate)
    }

    private fun containsUnescapedLineBreak(s: String): Boolean {
        var i = 0
        while (i < s.length - 1) {
            if (s[i] == '\\') {
                if (s[i + 1] == '\\') return true
                i += 2
                continue
            }
            i++
        }
        return false
    }

    private fun containsSkipEnvironment(s: String): Boolean {
        if (!s.contains("\\begin{")) return false
        return BEGIN_ENV_PATTERN.findAll(s).any { it.groupValues[1] in SKIP_ENV_NAMES }
    }

    internal fun estimateVisualCols(s: String): Int {
        var cols = 0f
        var i = 0
        val n = s.length
        while (i < n) {
            val ch = s[i]
            when {
                ch == '{' || ch == '}' || ch == '^' || ch == '_' -> {
                    i++
                }

                ch.isWhitespace() -> {
                    cols += 0.4f
                    i++
                }

                ch == '\\' && i + 1 < n -> {
                    if (s[i + 1] in 'a'..'z' || s[i + 1] in 'A'..'Z') {
                        var end = i + 2
                        while (end < n && (s[end] in 'a'..'z' || s[end] in 'A'..'Z')) end++
                        val cmd = s.substring(i + 1, end)
                        cols +=
                            when {
                                cmd in ZERO_WIDTH_CMDS -> 0f
                                cmd == "quad" -> 2f
                                cmd == "qquad" -> 4f
                                cmd in WIDE_RELATION_CMDS -> 3f
                                cmd in MEDIUM_OPERATOR_CMDS -> 2f
                                else -> 1.2f
                            }
                        i = end
                    } else {
                        val nextSym = s[i + 1]
                        val isThinSpace = nextSym == ',' || nextSym == ';' || nextSym == ':' || nextSym == '!'
                        cols += if (isThinSpace) 0.3f else 1f
                        i += 2
                    }
                }

                else -> {
                    cols += 1f
                    i++
                }
            }
        }
        return cols.roundToInt()
    }

    private data class ScanResult(
        val breaks: List<BreakPoint>,
        val hasTopLevelAmpersand: Boolean,
    )

    private fun consumeLeftRightDelimiter(
        s: String,
        start: Int,
    ): Int {
        var i = start
        val n = s.length
        while (i < n && s[i].isWhitespace()) i++
        if (i >= n) return n
        if (s[i] == '\\' && i + 1 < n) {
            if (s[i + 1] in 'a'..'z' || s[i + 1] in 'A'..'Z') {
                var end = i + 2
                while (end < n && (s[end] in 'a'..'z' || s[end] in 'A'..'Z')) end++
                return end
            }
            return i + 2
        }
        return i + 1
    }

    private fun scanBreakPoints(s: String): ScanResult {
        val breaks = mutableListOf<BreakPoint>()
        var hasTopLevelAmpersand = false
        var braceDepth = 0
        var leftRightDepth = 0
        var parenDepth = 0
        var envDepth = 0
        var expectingTerm = true
        var pendingNotIdx = -1
        var i = 0
        val n = s.length

        while (i < n) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < n) {
                if (s[i + 1] !in 'a'..'z' && s[i + 1] !in 'A'..'Z') {
                    // Escaped symbol like \{, \}, \&, \,
                    pendingNotIdx = -1
                    if (s[i + 1] !in charArrayOf(',', ';', ':', '!')) {
                        expectingTerm = false
                    }
                    i += 2
                    continue
                }
                var end = i + 2
                while (end < n && (s[end] in 'a'..'z' || s[end] in 'A'..'Z')) end++
                val cmd = s.substring(i + 1, end)
                when (cmd) {
                    "left" -> {
                        pendingNotIdx = -1
                        leftRightDepth++
                        expectingTerm = true
                        i = consumeLeftRightDelimiter(s, end)
                        continue
                    }

                    "right" -> {
                        pendingNotIdx = -1
                        leftRightDepth = (leftRightDepth - 1).coerceAtLeast(0)
                        expectingTerm = false
                        i = consumeLeftRightDelimiter(s, end)
                        continue
                    }

                    "begin" -> {
                        pendingNotIdx = -1
                        envDepth++
                        var ws = end
                        while (ws < n && s[ws].isWhitespace()) ws++
                        if (ws < n && s[ws] == '{') {
                            val close = findMatchingBrace(s, ws)
                            if (close >= 0) {
                                i = close + 1
                                expectingTerm = false
                                continue
                            }
                        }
                        i = end
                        continue
                    }

                    "end" -> {
                        pendingNotIdx = -1
                        envDepth = (envDepth - 1).coerceAtLeast(0)
                        var ws = end
                        while (ws < n && s[ws].isWhitespace()) ws++
                        if (ws < n && s[ws] == '{') {
                            val close = findMatchingBrace(s, ws)
                            if (close >= 0) {
                                i = close + 1
                                expectingTerm = false
                                continue
                            }
                        }
                        i = end
                        continue
                    }
                }

                val atTopLevel = braceDepth == 0 && leftRightDepth == 0 && parenDepth == 0 && envDepth == 0
                if (cmd == "not") {
                    pendingNotIdx = if (atTopLevel) i else -1
                    expectingTerm = true
                    i = end
                    continue
                }
                if (cmd in STRONG_CMD_BREAKS) {
                    if (atTopLevel) {
                        val breakStart = if (pendingNotIdx >= 0) pendingNotIdx else i
                        breaks += BreakPoint(breakStart, end, BreakKind.STRONG, breakBefore = true)
                    }
                    pendingNotIdx = -1
                    expectingTerm = true
                } else if (cmd in WEAK_CMD_BREAKS) {
                    pendingNotIdx = -1
                    if (atTopLevel && !expectingTerm) {
                        breaks += BreakPoint(i, end, BreakKind.WEAK_OP, breakBefore = true)
                    }
                    expectingTerm = true
                } else {
                    pendingNotIdx = -1
                    if (cmd !in setOf("quad", "qquad", "hspace", "vspace", "big", "Big", "bigg", "Bigg")) {
                        expectingTerm = false
                    }
                }

                if (cmd in OPT_ARG_CMDS) {
                    var ws = end
                    while (ws < n && s[ws].isWhitespace()) ws++
                    if (ws < n && s[ws] == '[') {
                        val closeBracket = findMatchingBracket(s, ws)
                        if (closeBracket >= 0) {
                            i = closeBracket + 1
                            continue
                        }
                    }
                }
                i = end
                continue
            }

            val atTopLevel = braceDepth == 0 && leftRightDepth == 0 && parenDepth == 0 && envDepth == 0
            when (ch) {
                '{' -> {
                    pendingNotIdx = -1
                    braceDepth++
                    expectingTerm = true
                }

                '}' -> {
                    pendingNotIdx = -1
                    braceDepth = (braceDepth - 1).coerceAtLeast(0)
                    expectingTerm = false
                }

                '&' -> {
                    pendingNotIdx = -1
                    if (braceDepth == 0 && leftRightDepth == 0 && envDepth == 0) {
                        hasTopLevelAmpersand = true
                    }
                    expectingTerm = true
                }

                '(', '[' -> {
                    pendingNotIdx = -1
                    parenDepth++
                    expectingTerm = true
                }

                ')', ']' -> {
                    pendingNotIdx = -1
                    parenDepth = (parenDepth - 1).coerceAtLeast(0)
                    expectingTerm = false
                }

                '^', '_' -> {
                    pendingNotIdx = -1
                    expectingTerm = true
                }

                ':' -> {
                    pendingNotIdx = -1
                    if (i + 1 < n && s[i + 1] == '=') {
                        if (atTopLevel) {
                            breaks += BreakPoint(i, i + 2, BreakKind.STRONG, breakBefore = true)
                        }
                        expectingTerm = true
                        i += 2
                        continue
                    }
                    expectingTerm = true
                }

                '=' -> {
                    if (i + 1 < n && s[i + 1] == ':') {
                        pendingNotIdx = -1
                        if (atTopLevel) {
                            breaks += BreakPoint(i, i + 2, BreakKind.STRONG, breakBefore = true)
                        }
                        expectingTerm = true
                        i += 2
                        continue
                    }
                    if (atTopLevel) {
                        val breakStart = if (pendingNotIdx >= 0) pendingNotIdx else i
                        breaks += BreakPoint(breakStart, i + 1, BreakKind.STRONG, breakBefore = true)
                    }
                    pendingNotIdx = -1
                    expectingTerm = true
                }

                '<', '>' -> {
                    val tokenEnd = if (i + 1 < n && s[i + 1] == '=') i + 2 else i + 1
                    if (atTopLevel) {
                        val breakStart = if (pendingNotIdx >= 0) pendingNotIdx else i
                        breaks += BreakPoint(breakStart, tokenEnd, BreakKind.STRONG, breakBefore = true)
                    }
                    pendingNotIdx = -1
                    expectingTerm = true
                    i = tokenEnd
                    continue
                }

                '≤', '≥', '≠', '≈', '→', '⇒', '⇔', '≡', '∈', '∉', '⊂', '⊃', '⊆', '⊇' -> {
                    if (atTopLevel) {
                        val breakStart = if (pendingNotIdx >= 0) pendingNotIdx else i
                        breaks += BreakPoint(breakStart, i + 1, BreakKind.STRONG, breakBefore = true)
                    }
                    pendingNotIdx = -1
                    expectingTerm = true
                }

                '+', '-', '±', '−' -> {
                    pendingNotIdx = -1
                    if (atTopLevel && !expectingTerm) {
                        breaks += BreakPoint(i, i + 1, BreakKind.WEAK_OP, breakBefore = true)
                    }
                    expectingTerm = true
                }

                '*', '/' -> {
                    pendingNotIdx = -1
                    val isCommentOrDouble = ch == '/' && i + 1 < n && s[i + 1] == '/'
                    if (!isCommentOrDouble && atTopLevel && !expectingTerm) {
                        breaks += BreakPoint(i, i + 1, BreakKind.WEAK_OP, breakBefore = true)
                    }
                    expectingTerm = true
                }

                ',' -> {
                    pendingNotIdx = -1
                    if (atTopLevel) {
                        breaks += BreakPoint(i, i + 1, BreakKind.COMMA, breakBefore = false)
                    }
                    expectingTerm = true
                }

                else -> {
                    if (!ch.isWhitespace()) {
                        pendingNotIdx = -1
                        expectingTerm = false
                    }
                }
            }
            i++
        }
        return ScanResult(breaks, hasTopLevelAmpersand)
    }

    private fun findMatchingBracket(
        s: String,
        openIdx: Int,
    ): Int {
        var braceDepth = 0
        var bracketDepth = 0
        var i = openIdx
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                i += 2
                continue
            }
            when (c) {
                '{' -> {
                    braceDepth++
                }

                '}' -> {
                    braceDepth = (braceDepth - 1).coerceAtLeast(0)
                }

                '[' -> {
                    if (braceDepth == 0) bracketDepth++
                }

                ']' -> {
                    if (braceDepth == 0) {
                        bracketDepth--
                        if (bracketDepth == 0) return i
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun splitSegments(
        s: String,
        breaks: List<BreakPoint>,
        maxColsEstimate: Int,
    ): List<String> {
        val lines = mutableListOf<String>()
        var cursor = 0
        val minStrongCols = (maxColsEstimate * 0.35f).toInt().coerceAtLeast(3)

        while (lines.size < MAX_LINES - 1) {
            val remaining = s.substring(cursor).trim()
            if (remaining.isEmpty() || estimateVisualCols(remaining) <= maxColsEstimate) break

            var bestStrong: BreakPoint? = null
            var bestFitting: BreakPoint? = null
            var firstValid: BreakPoint? = null

            for (bp in breaks) {
                val cut = if (bp.breakBefore) bp.start else bp.end
                if (cut <= cursor) continue
                val seg = s.substring(cursor, cut).trim()
                val tail = s.substring(cut).trim()
                if (seg.isEmpty() || tail.isEmpty()) continue
                if (firstValid == null && estimateVisualCols(tail) >= 2) {
                    firstValid = bp
                }
                val segCols = estimateVisualCols(seg)
                if (segCols <= maxColsEstimate) {
                    if (bp.kind == BreakKind.STRONG && segCols >= minStrongCols) {
                        bestStrong = bp
                    }
                    if (segCols >= 3 || bp.kind == BreakKind.STRONG) {
                        bestFitting = bp
                    }
                } else {
                    break
                }
            }

            val chosen = bestStrong ?: bestFitting ?: firstValid ?: break
            val cut = if (chosen.breakBefore) chosen.start else chosen.end
            val seg = s.substring(cursor, cut).trim()
            if (seg.isEmpty()) break
            lines += seg
            cursor = cut
            while (cursor < s.length && s[cursor].isWhitespace()) cursor++
        }

        val last = s.substring(cursor).trim()
        if (last.isNotEmpty()) lines += last
        return lines
    }

    private fun startsWithStrongRelation(segment: String): Boolean {
        val t = segment.trimStart()
        if (t.isEmpty()) return false
        if (t[0] in charArrayOf('=', '<', '>', '≤', '≥', '≠', '≈', '→', '⇒', '⇔', '≡', '∈', '∉', '⊂', '⊃', '⊆', '⊇') ||
            t.startsWith(":=")
        ) {
            return true
        }
        if (t[0] == '\\' && t.length > 1 && (t[1] in 'a'..'z' || t[1] in 'A'..'Z')) {
            var end = 2
            while (end < t.length && (t[end] in 'a'..'z' || t[end] in 'A'..'Z')) end++
            val cmd = t.substring(1, end)
            if (cmd == "not") return startsWithStrongRelation(t.substring(end))
            return cmd in STRONG_CMD_BREAKS
        }
        return false
    }

    private fun findFirstDepth0RelationIndex(segment: String): Int {
        val scan = scanBreakPoints(segment)
        return scan.breaks.firstOrNull { it.kind == BreakKind.STRONG }?.start ?: -1
    }

    private fun formatAligned(
        lines: List<String>,
        maxColsEstimate: Int,
    ): String {
        val rows = mutableListOf<String>()
        val relIdx = findFirstDepth0RelationIndex(lines[0])
        val maxLhsCols = (maxColsEstimate * 0.4f).toInt()

        if (relIdx > 0) {
            val lhs = lines[0].substring(0, relIdx).trim()
            val rhs = lines[0].substring(relIdx).trim()
            if (lhs.isNotEmpty() && estimateVisualCols(lhs) <= maxLhsCols) {
                rows += "$lhs &$rhs"
                for (i in 1 until lines.size) {
                    val line = lines[i]
                    rows += if (startsWithStrongRelation(line)) "&$line" else "&\\quad $line"
                }
            } else {
                rows += "&${lines[0]}"
                for (i in 1 until lines.size) {
                    val line = lines[i]
                    rows += if (startsWithStrongRelation(line)) "&$line" else "&\\quad $line"
                }
            }
        } else {
            rows += "&${lines[0]}"
            for (i in 1 until lines.size) {
                val line = lines[i]
                rows += if (startsWithStrongRelation(line)) "&$line" else "&\\quad $line"
            }
        }

        return "\\begin{aligned}${rows.joinToString(" \\\\ ")}\\end{aligned}"
    }
}

private val ENV_STAR_MAP =
    mapOf(
        "align*" to "align",
        "aligned*" to "aligned",
        "gather*" to "gather",
        "gathered*" to "gathered",
        "multline*" to "multline",
        "flalign*" to "flalign",
        "eqnarray*" to "eqnarray",
        "equation" to "gathered",
        "equation*" to "gathered",
        "subequations" to "gathered",
        "dcases" to "cases",
        "dcases*" to "cases",
        "cases*" to "cases",
        "subarray" to "array",
        "matrix*" to "matrix",
        "pmatrix*" to "pmatrix",
        "bmatrix*" to "bmatrix",
        "Bmatrix*" to "Bmatrix",
        "vmatrix*" to "vmatrix",
        "Vmatrix*" to "Vmatrix",
    )

private val SMALL_MATRIX_DELIMS =
    mapOf(
        "psmallmatrix" to ("(" to ")"),
        "bsmallmatrix" to ("[" to "]"),
        "Bsmallmatrix" to ("\\{" to "\\}"),
        "vsmallmatrix" to ("|" to "|"),
        "Vsmallmatrix" to ("\\|" to "\\|"),
    )

private val ALIGNAT_BEGIN_PATTERN = Regex("\\\\begin\\{\\s*(alignat|alignedat)\\*?\\s*\\}\\s*\\{[^{}]*\\}")
private val ALIGNAT_END_PATTERN = Regex("\\\\end\\{\\s*(alignat|alignedat)\\*?\\s*\\}")
private val RCASES_BEGIN_PATTERN = Regex("\\\\begin\\{\\s*(?:d?rcases)\\*?\\s*\\}")
private val RCASES_END_PATTERN = Regex("\\\\end\\{\\s*(?:d?rcases)\\*?\\s*\\}")
private val ENV_TAG_PATTERN = Regex("\\\\(begin|end)\\{\\s*([a-zA-Z]+\\*?)\\s*\\}")
private val ENV_OPT_POS_PATTERN =
    Regex(
        "(\\\\begin\\{(?:array|tabular|aligned|gathered|align|gather|matrix|pmatrix|bmatrix|Bmatrix|vmatrix|Vmatrix|smallmatrix)\\})\\s*\\[[tbcrl]\\]",
    )
private val ARRAY_COLSPEC_PATTERN = Regex("(\\\\begin\\{\\s*(?:array|tabular)\\s*\\})\\s*\\{")
private val LINEBREAK_ARG_PATTERN =
    Regex(
        "\\\\\\\\\\*?(?:\\s*\\[\\s*-?(?:\\d+(?:\\.\\d*)?|\\.\\d+)\\s*(?:pt|pc|bp|mm|cm|in|em|ex|px|sp|mu)\\s*\\])?",
    )
private val EMPTY_LINES_PATTERN = Regex("\\n[ \\t]*\\n+")
private val OP_STAR_PATTERN = Regex("\\\\operatorname\\s*\\*\\s*\\{")
private val COLOR_CMD_PATTERN = Regex("\\\\color(?![a-zA-Z])\\s*\\{[^{}]*\\}\\s*")
private val TEXTCOLOR_CMD_PATTERN = Regex("\\\\textcolor(?![a-zA-Z])(?:\\s*\\[[^\\]]*\\])?\\s*\\{")
private val CANCELTO_PATTERN = Regex("\\\\cancelto(?![a-zA-Z])")
private val TAG_START_PATTERN = Regex("\\\\tag\\s*\\*?\\s*\\{")

private val TEXT_CMD_NAMES =
    setOf("text", "textrm", "textbf", "textit", "textsf", "texttt", "mbox", "intertext")

private val SIMPLE_MACRO_MAP: HashMap<String, String> =
    hashMapOf(
        "bm" to "\\boldsymbol",
        "pmb" to "\\boldsymbol",
        "mathbfit" to "\\boldsymbol",
        "symbf" to "\\boldsymbol",
        "coloneqq" to ":=",
        "coloneq" to ":=",
        "eqqcolon" to "=:",
        "eqcolon" to "=:",
        "defeq" to "\\stackrel{\\mathrm{def}}{=}",
        "lvert" to "\\vert",
        "rvert" to "\\vert",
        "bigm" to "\\big",
        "Bigm" to "\\Big",
        "biggm" to "\\bigg",
        "Biggm" to "\\Bigg",
        "cancel" to "\\st",
        "bcancel" to "\\st",
        "xcancel" to "\\st",
        "sout" to "\\st",
        "toprule" to "\\hline",
        "midrule" to "\\hline",
        "bottomrule" to "\\hline",
        "hdashline" to "\\hline",
        "nonumber" to "",
        "notag" to "",
        "qedhere" to "",
        "allowbreak" to "",
        "space" to "\\ ",
        "enspace" to "\\ ",
        "enskip" to "\\ ",
        "hfill" to "\\quad",
        "medskip" to "\\quad",
        "smallskip" to "\\;",
        "bigskip" to "\\qquad",
        "linebreak" to "\\\\",
        "newline" to "\\\\",
        "par" to "\\\\",
        "textup" to "\\text",
        "textnormal" to "\\text",
        "hbox" to "\\text",
        "vbox" to "\\text",
        "emph" to "\\textit",
        "framebox" to "\\fbox",
        "textbackslash" to "\\backslash",
        "textasciitilde" to "\\sim",
        "textasciicircum" to "\\hat{\\ }",
        "textless" to "<",
        "textgreater" to ">",
        "textbar" to "|",
        "textquotedbl" to "''",
        "xRightarrow" to "\\xrightarrow",
        "xhookrightarrow" to "\\xrightarrow",
        "xmapsto" to "\\xrightarrow",
        "xLeftarrow" to "\\xleftarrow",
        "xleftrightarrow" to "\\leftrightarrow",
        "xlongequal" to "=",
        "argmax" to "\\mathop{\\mathrm{arg\\,max}}\\limits",
        "argmin" to "\\mathop{\\mathrm{arg\\,min}}\\limits",
        "lcm" to "\\operatorname{lcm}",
        "sgn" to "\\mathrm{sgn}",
        "tr" to "\\mathrm{tr}",
        "rank" to "\\mathrm{rank}",
        "span" to "\\mathrm{span}",
        "diag" to "\\mathrm{diag}",
        "Var" to "\\mathrm{Var}",
        "Cov" to "\\mathrm{Cov}",
        "dotsm" to "\\cdots",
        "overbracket" to "\\overbrack",
        "underbracket" to "\\underbrack",
        "qed" to "\\square",
        "QED" to "\\square",
        "adots" to "\\iddots",
        "xor" to "\\oplus",
        "shortintertext" to "\\intertext",
    )

private val MKERN_ARG_PATTERN = Regex("\\s*-?(?:\\d+(?:\\.\\d*)?|\\.\\d+)\\s*mu(?![a-zA-Z])")
private val MAKEBOX_OPT_PATTERN = Regex("(?:\\s*\\[[^\\]]*\\])*")

private fun rewriteSimpleMacros(source: String): String {
    if (!source.contains('\\')) return source
    val sb = StringBuilder(source.length)
    var i = 0
    val n = source.length
    var changed = false

    while (i < n) {
        val ch = source[i]
        if (ch != '\\' || i + 1 >= n) {
            sb.append(ch)
            i++
            continue
        }
        val next = source[i + 1]
        if (next !in 'a'..'z' && next !in 'A'..'Z') {
            sb.append('\\').append(next)
            i += 2
            continue
        }
        var end = i + 2
        while (end < n && (source[end] in 'a'..'z' || source[end] in 'A'..'Z')) end++
        val cmd = source.substring(i + 1, end)

        val simple = SIMPLE_MACRO_MAP[cmd]
        if (simple != null) {
            sb.append(simple)
            i = end
            changed = true
            continue
        }

        when (cmd) {
            "cline" -> {
                if (end < n && source[end] == '{') {
                    val close = findMatchingBrace(source, end)
                    if (close >= 0) {
                        sb.append("\\hline")
                        i = close + 1
                        changed = true
                        continue
                    }
                }
            }

            "label" -> {
                if (end < n && source[end] == '{') {
                    val close = findMatchingBrace(source, end)
                    if (close >= 0) {
                        i = close + 1
                        changed = true
                        continue
                    }
                }
            }

            "eqref", "ref" -> {
                if (end < n && source[end] == '{') {
                    val close = findMatchingBrace(source, end)
                    if (close >= 0) {
                        val inner = source.substring(end + 1, close)
                        if (cmd == "eqref") {
                            sb.append("(\\text{").append(inner).append("})")
                        } else {
                            sb.append("\\text{").append(inner).append('}')
                        }
                        i = close + 1
                        changed = true
                        continue
                    }
                }
            }

            "hspace" -> {
                if (end < n && source[end] == '{') {
                    val close = findMatchingBrace(source, end)
                    if (close >= 0 && source.substring(end + 1, close).trim() == "\\fill") {
                        sb.append("\\quad")
                        i = close + 1
                        changed = true
                        continue
                    }
                }
                var star = end
                while (star < n && source[star].isWhitespace()) star++
                if (star < n && source[star] == '*') {
                    var afterStar = star + 1
                    while (afterStar < n && source[afterStar].isWhitespace()) afterStar++
                    if (afterStar < n && (source[afterStar] == '{' || source[afterStar] == '[')) {
                        sb.append("\\hspace")
                        i = afterStar
                        changed = true
                        continue
                    }
                }
            }

            "vspace" -> {
                var star = end
                while (star < n && source[star].isWhitespace()) star++
                if (star < n && source[star] == '*') {
                    var afterStar = star + 1
                    while (afterStar < n && source[afterStar].isWhitespace()) afterStar++
                    if (afterStar < n && (source[afterStar] == '{' || source[afterStar] == '[')) {
                        sb.append("\\vspace")
                        i = afterStar
                        changed = true
                        continue
                    }
                }
            }

            "mkern", "mskip" -> {
                val m = MKERN_ARG_PATTERN.matchAt(source, end)
                if (m != null) {
                    sb.append("\\,")
                    i = m.range.last + 1
                    changed = true
                    continue
                }
            }

            "makebox" -> {
                val m = MAKEBOX_OPT_PATTERN.matchAt(source, end)
                sb.append("\\text")
                i = if (m != null && m.range.last >= end) m.range.last + 1 else end
                changed = true
                continue
            }

            "dv", "pdv" -> {
                var ws1 = end
                while (ws1 < n && source[ws1].isWhitespace()) ws1++
                if (ws1 < n && source[ws1] == '{') {
                    val close1 = findMatchingBrace(source, ws1)
                    if (close1 >= 0) {
                        val arg1 = source.substring(ws1 + 1, close1)
                        var ws2 = close1 + 1
                        while (ws2 < n && source[ws2].isWhitespace()) ws2++
                        if (ws2 < n && source[ws2] == '{') {
                            val close2 = findMatchingBrace(source, ws2)
                            if (close2 >= 0) {
                                val arg2 = source.substring(ws2 + 1, close2)
                                if (cmd == "dv") {
                                    sb
                                        .append("\\frac{d")
                                        .append(arg1)
                                        .append("}{d")
                                        .append(arg2)
                                        .append('}')
                                } else {
                                    sb
                                        .append("\\frac{\\partial ")
                                        .append(arg1)
                                        .append("}{\\partial ")
                                        .append(arg2)
                                        .append('}')
                                }
                                i = close2 + 1
                                changed = true
                                continue
                            }
                        } else {
                            if (cmd == "dv") {
                                sb.append("\\frac{d}{d").append(arg1).append('}')
                            } else {
                                sb.append("\\frac{\\partial}{\\partial ").append(arg1).append('}')
                            }
                            i = close1 + 1
                            changed = true
                            continue
                        }
                    }
                }
            }
        }

        sb.append(source, i, end)
        i = end
    }

    return if (changed) sb.toString() else source
}

private val GREEK_TEXT_REPLACEMENTS: Map<Char, String> =
    mapOf(
        'α' to "$\\alpha$",
        'β' to "$\\beta$",
        'γ' to "$\\gamma$",
        'δ' to "$\\delta$",
        'ε' to "$\\varepsilon$",
        'ϵ' to "$\\epsilon$",
        'ζ' to "$\\zeta$",
        'η' to "$\\eta$",
        'θ' to "$\\theta$",
        'ϑ' to "$\\vartheta$",
        'ι' to "$\\iota$",
        'κ' to "$\\kappa$",
        'ϰ' to "$\\kappa$",
        'λ' to "$\\lambda$",
        'μ' to "$\\mu$",
        'ν' to "$\\nu$",
        'ξ' to "$\\xi$",
        'ο' to "o",
        'π' to "$\\pi$",
        'ϖ' to "$\\varpi$",
        'ρ' to "$\\rho$",
        'ϱ' to "$\\varrho$",
        'ς' to "$\\varsigma$",
        'σ' to "$\\sigma$",
        'τ' to "$\\tau$",
        'υ' to "$\\upsilon$",
        'φ' to "$\\varphi$",
        'ϕ' to "$\\phi$",
        'χ' to "$\\chi$",
        'ψ' to "$\\psi$",
        'ω' to "$\\omega$",
        'Α' to "A",
        'Β' to "B",
        'Γ' to "$\\Gamma$",
        'Δ' to "$\\Delta$",
        'Ε' to "E",
        'Ζ' to "Z",
        'Η' to "H",
        'Θ' to "$\\Theta$",
        'Ι' to "I",
        'Κ' to "K",
        'Λ' to "$\\Lambda$",
        'Μ' to "M",
        'Ν' to "N",
        'Ξ' to "$\\Xi$",
        'Ο' to "O",
        'Π' to "$\\Pi$",
        'Ρ' to "P",
        'Σ' to "$\\Sigma$",
        'Τ' to "T",
        'Υ' to "$\\Upsilon$",
        'Φ' to "$\\Phi$",
        'Χ' to "X",
        'Ψ' to "$\\Psi$",
        'Ω' to "$\\Omega$",
    )

private fun superscriptChar(ch: Char): Char? =
    when (ch) {
        '⁰' -> '0'
        '¹' -> '1'
        '²' -> '2'
        '³' -> '3'
        '⁴' -> '4'
        '⁵' -> '5'
        '⁶' -> '6'
        '⁷' -> '7'
        '⁸' -> '8'
        '⁹' -> '9'
        '⁺' -> '+'
        '⁻' -> '-'
        'ⁿ' -> 'n'
        'ⁱ' -> 'i'
        else -> null
    }

private fun subscriptChar(ch: Char): Char? =
    when (ch) {
        '₀' -> '0'
        '₁' -> '1'
        '₂' -> '2'
        '₃' -> '3'
        '₄' -> '4'
        '₅' -> '5'
        '₆' -> '6'
        '₇' -> '7'
        '₈' -> '8'
        '₉' -> '9'
        '₊' -> '+'
        '₋' -> '-'
        'ᵢ' -> 'i'
        'ⱼ' -> 'j'
        'ₖ' -> 'k'
        'ₙ' -> 'n'
        'ₓ' -> 'x'
        else -> null
    }

private fun needsUnicodeNormalization(ch: Char): Boolean =
    ch == '\u200B' ||
        ch == '\u2032' ||
        ch == '\u2033' ||
        ch == '\u2AAF' ||
        ch == '\u2266' ||
        ch == '\u2267' ||
        ch == '\u226B' ||
        ch == '\u220B' ||
        ch == '\u2022' ||
        ch == '\u2217' ||
        ch == '\u2206' ||
        ch == '\u2126' ||
        ch == '\u2154' ||
        ch == '\u2009' ||
        ch == '\u202F' ||
        ch == '\u200A' ||
        ch == '\u00D7' ||
        ch == '\u00B1' ||
        ch == '\u00B7' ||
        ch == '\u00B0' ||
        superscriptChar(ch) != null ||
        subscriptChar(ch) != null

private fun normalizeUnicodeSymbols(source: String): String {
    var needsChange = false
    for (ch in source) {
        if (needsUnicodeNormalization(ch)) {
            needsChange = true
            break
        }
    }
    if (!needsChange) return source
    val sb = StringBuilder(source.length + 16)
    var i = 0
    while (i < source.length) {
        val ch = source[i]
        val sup = superscriptChar(ch)
        if (sup != null) {
            sb.append("^{").append(sup)
            i++
            while (i < source.length) {
                val nextSup = superscriptChar(source[i]) ?: break
                sb.append(nextSup)
                i++
            }
            sb.append('}')
            continue
        }
        val sub = subscriptChar(ch)
        if (sub != null) {
            sb.append("_{").append(sub)
            i++
            while (i < source.length) {
                val nextSub = subscriptChar(source[i]) ?: break
                sb.append(nextSub)
                i++
            }
            sb.append('}')
            continue
        }
        when (ch) {
            '\u200B' -> {}

            '\u2032' -> {
                sb.append('\'')
            }

            '\u2033' -> {
                sb.append("''")
            }

            '\u2AAF' -> {
                sb.append("\\preceq ")
            }

            '\u2266' -> {
                sb.append("\\leqq ")
            }

            '\u2267' -> {
                sb.append("\\geqq ")
            }

            '\u226B' -> {
                sb.append("\\gg ")
            }

            '\u220B' -> {
                sb.append("\\ni ")
            }

            '\u2022' -> {
                sb.append("\\bullet ")
            }

            '\u2217' -> {
                sb.append("\\ast ")
            }

            '\u2206' -> {
                sb.append("\\Delta ")
            }

            '\u2126' -> {
                sb.append("\\Omega ")
            }

            '\u2154' -> {
                sb.append("\\frac{2}{3}")
            }

            '\u2009', '\u202F', '\u200A' -> {
                sb.append("\\,")
            }

            '\u00D7' -> {
                sb.append("\\times ")
            }

            '\u00B1' -> {
                sb.append("\\pm ")
            }

            '\u00B7' -> {
                sb.append("\\cdot ")
            }

            '\u00B0' -> {
                sb.append("^\\circ")
            }

            else -> {
                sb.append(ch)
            }
        }
        i++
    }
    return sb.toString()
}

private fun findMatchingBrace(
    s: String,
    openBraceIndex: Int,
): Int {
    if (openBraceIndex !in s.indices || s[openBraceIndex] != '{') return -1
    var depth = 0
    var i = openBraceIndex
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length) {
            val next = s[i + 1]
            if (next == '{' || next == '}' || next == '\\') {
                i += 2
                continue
            }
        }
        if (c == '{') {
            depth++
        } else if (c == '}') {
            depth--
            if (depth == 0) return i
        }
        i++
    }
    return -1
}

private fun sanitizeArrayAndTabularColspecs(source: String): String {
    if (!source.contains("array") && !source.contains("tabular")) return source
    val sb = StringBuilder(source.length)
    var pos = 0
    while (true) {
        val m = ARRAY_COLSPEC_PATTERN.find(source, pos) ?: break
        val braceOpen = m.range.last
        val braceClose = findMatchingBrace(source, braceOpen)
        if (braceClose < 0) break
        sb.append(source, pos, braceOpen + 1)
        val rawSpec = source.substring(braceOpen + 1, braceClose)
        var j = 0
        while (j < rawSpec.length) {
            val ch = rawSpec[j]
            if ((ch == 'p' || ch == 'm' || ch == 'b') &&
                j + 1 < rawSpec.length &&
                rawSpec[j + 1] == '{'
            ) {
                val close = findMatchingBrace(rawSpec, j + 1)
                if (close >= 0) {
                    sb.append('l')
                    j = close + 1
                    continue
                }
            }
            if (ch == 'X' || ch == 'S') {
                sb.append('c')
            } else {
                sb.append(ch)
            }
            j++
        }
        sb.append('}')
        pos = braceClose + 1
    }
    if (pos == 0) return source
    sb.append(source, pos, source.length)
    return sb.toString()
}

private fun sanitizeTextCommandBody(body: String): String {
    val sb = StringBuilder(body.length + 8)
    var i = 0
    var inMath = false
    while (i < body.length) {
        val c = body[i]
        if (c == '\\' && i + 1 < body.length) {
            sb.append(c).append(body[i + 1])
            i += 2
            continue
        }
        if (c == '$') {
            if (inMath) {
                sb.append('$')
                inMath = false
            } else {
                var k = i + 1
                var hasClose = false
                while (k < body.length) {
                    if (body[k] == '\\' && k + 1 < body.length) {
                        k += 2
                        continue
                    }
                    if (body[k] == '$') {
                        hasClose = true
                        break
                    }
                    k++
                }
                if (hasClose) {
                    sb.append('$')
                    inMath = true
                } else {
                    sb.append("\\$")
                }
            }
            i++
            continue
        }
        if (!inMath) {
            when (c) {
                '%', '&', '@', '_', '#' -> {
                    sb.append('\\').append(c)
                }

                else -> {
                    val greek = GREEK_TEXT_REPLACEMENTS[c]
                    if (greek != null) sb.append(greek) else sb.append(c)
                }
            }
        } else {
            sb.append(c)
        }
        i++
    }
    return sb.toString()
}

private fun sanitizeTextCommands(source: String): String {
    if (!source.contains('\\')) return source
    val sb = StringBuilder(source.length + 8)
    var i = 0
    var changed = false
    while (i < source.length) {
        if (source[i] == '\\') {
            var end = i + 1
            while (end < source.length && (source[end] in 'a'..'z' || source[end] in 'A'..'Z')) {
                end++
            }
            val cmd = source.substring(i + 1, end)
            if (cmd in TEXT_CMD_NAMES) {
                var ws = end
                while (ws < source.length && source[ws].isWhitespace()) ws++
                if (ws < source.length && source[ws] == '{') {
                    val close = findMatchingBrace(source, ws)
                    if (close >= 0) {
                        val rawBody = source.substring(ws + 1, close)
                        val cleanBody = sanitizeTextCommandBody(rawBody)
                        if (cleanBody != rawBody) changed = true
                        sb.append(source, i, ws + 1).append(cleanBody).append('}')
                        i = close + 1
                        continue
                    }
                }
            }
            sb.append(source, i, end)
            if (end == i + 1 && end < source.length) {
                sb.append(source[end])
                i = end + 1
            } else {
                i = end
            }
            continue
        }
        sb.append(source[i])
        i++
    }
    return if (changed) sb.toString() else source
}

private fun escapeStrayAtSymbols(source: String): String {
    if (source.indexOf('@') < 0) return source
    val colspecRanges = mutableListOf<IntRange>()
    var searchFrom = 0
    while (true) {
        val m = ARRAY_COLSPEC_PATTERN.find(source, searchFrom) ?: break
        val close = findMatchingBrace(source, m.range.last)
        if (close < 0) break
        colspecRanges += (m.range.last..close)
        searchFrom = close + 1
    }
    val sb = StringBuilder(source.length + 4)
    var changed = false
    var i = 0
    while (i < source.length) {
        val c = source[i]
        if (c == '\\' && i + 1 < source.length) {
            sb.append(c).append(source[i + 1])
            i += 2
            continue
        }
        if (c == '@' && colspecRanges.none { i in it }) {
            sb.append("\\@")
            changed = true
        } else {
            sb.append(c)
        }
        i++
    }
    return if (changed) sb.toString() else source
}

private fun rewriteBalancedTwoArgCommand(
    source: String,
    cmdRegex: Regex,
    transform: (arg1: String, arg2: String) -> String,
): String {
    val sb = StringBuilder(source.length)
    var pos = 0
    var anyRewritten = false
    while (true) {
        val m = cmdRegex.find(source, pos) ?: break
        var ws1 = m.range.last + 1
        while (ws1 < source.length && source[ws1].isWhitespace()) ws1++
        if (ws1 >= source.length || source[ws1] != '{') {
            sb.append(source, pos, m.range.last + 1)
            pos = m.range.last + 1
            continue
        }
        val close1 = findMatchingBrace(source, ws1)
        if (close1 < 0) {
            sb.append(source, pos, ws1 + 1)
            pos = ws1 + 1
            continue
        }
        var ws2 = close1 + 1
        while (ws2 < source.length && source[ws2].isWhitespace()) ws2++
        if (ws2 >= source.length || source[ws2] != '{') {
            sb.append(source, pos, close1 + 1)
            pos = close1 + 1
            continue
        }
        val close2 = findMatchingBrace(source, ws2)
        if (close2 < 0) {
            sb.append(source, pos, ws2 + 1)
            pos = ws2 + 1
            continue
        }
        sb.append(source, pos, m.range.first)
        sb.append(transform(source.substring(ws1 + 1, close1), source.substring(ws2 + 1, close2)))
        pos = close2 + 1
        anyRewritten = true
    }
    if (!anyRewritten) return source
    sb.append(source, pos, source.length)
    return sb.toString()
}

private fun rewriteBalancedSingleArgCommand(
    source: String,
    cmdRegex: Regex,
    transform: (arg: String) -> String,
): String {
    val sb = StringBuilder(source.length)
    var pos = 0
    var anyRewritten = false
    while (true) {
        val m = cmdRegex.find(source, pos) ?: break
        val open = m.range.last
        val close = findMatchingBrace(source, open)
        if (close < 0) {
            sb.append(source, pos, open + 1)
            pos = open + 1
            continue
        }
        sb.append(source, pos, m.range.first)
        sb.append(transform(source.substring(open + 1, close)))
        pos = close + 1
        anyRewritten = true
    }
    if (!anyRewritten) return source
    sb.append(source, pos, source.length)
    return sb.toString()
}

private fun stripColorAndTextColor(source: String): String {
    var out = source
    if (out.contains("\\color")) {
        out = COLOR_CMD_PATTERN.replace(out) { "" }
    }
    if (out.contains("\\textcolor")) {
        val sb = StringBuilder(out.length)
        var pos = 0
        var anyRewritten = false
        while (true) {
            val m = TEXTCOLOR_CMD_PATTERN.find(out, pos) ?: break
            val closeColor = findMatchingBrace(out, m.range.last)
            if (closeColor < 0) {
                sb.append(out, pos, m.range.last + 1)
                pos = m.range.last + 1
                continue
            }
            var ws = closeColor + 1
            while (ws < out.length && out[ws].isWhitespace()) ws++
            if (ws >= out.length || out[ws] != '{') {
                sb.append(out, pos, closeColor + 1)
                pos = closeColor + 1
                continue
            }
            val closeContent = findMatchingBrace(out, ws)
            if (closeContent < 0) {
                sb.append(out, pos, ws + 1)
                pos = ws + 1
                continue
            }
            sb.append(out, pos, m.range.first)
            sb.append('{').append(out, ws + 1, closeContent).append('}')
            pos = closeContent + 1
            anyRewritten = true
        }
        if (anyRewritten) {
            sb.append(out, pos, out.length)
            out = sb.toString()
        }
    }
    return out
}

/**
 * Rewrites common LLM-emitted LaTeX environments, macros, and Unicode math glitches missing or
 * broken in JLaTeXMath 0.2.0 (`align*`, `equation*`, `dcases`, `rcases`, `alignat`, `psmallmatrix`,
 * `matrix*`, `\bm`, `\coloneqq`, `\lvert`, `\cancel`, `\tag`, `\operatorname*`, `\argmax`,
 * Greek/ASCII escapes in `\text{...}`, Unicode primes `′`, negated relations `⪯`/`≦`/`≧`, etc.)
 * into supported JLaTeXMath equivalents while keeping pure inputs unchanged.
 */
internal fun normalizeLatexForJLatexMath(source: String): String {
    var out = normalizeUnicodeSymbols(source)
    if (out.contains('\n')) {
        out = EMPTY_LINES_PATTERN.replace(out) { "\n" }
    }
    if (out.contains("\\begin") || out.contains("\\end")) {
        out = ALIGNAT_BEGIN_PATTERN.replace(out) { m -> "\\begin{${m.groupValues[1].removeSuffix("at")}}" }
        out = ALIGNAT_END_PATTERN.replace(out) { m -> "\\end{${m.groupValues[1].removeSuffix("at")}}" }
        out = RCASES_BEGIN_PATTERN.replace(out) { "\\left.\\begin{array}{l@{\\!}l}" }
        out = RCASES_END_PATTERN.replace(out) { "\\end{array}\\right\\}" }
        out =
            ENV_TAG_PATTERN.replace(out) { m ->
                val cmd = m.groupValues[1]
                val env = m.groupValues[2]
                val small = SMALL_MATRIX_DELIMS[env]
                if (small != null) {
                    if (cmd == "begin") {
                        "\\left${small.first}\\begin{smallmatrix}"
                    } else {
                        "\\end{smallmatrix}\\right${small.second}"
                    }
                } else {
                    val mapped = ENV_STAR_MAP[env] ?: env
                    "\\$cmd{$mapped}"
                }
            }
        out = ENV_OPT_POS_PATTERN.replace(out) { m -> m.groupValues[1] }
        out = sanitizeArrayAndTabularColspecs(out)
    }
    if (!out.contains('\\')) {
        return escapeStrayAtSymbols(out)
    }
    out = LINEBREAK_ARG_PATTERN.replace(out) { "\\\\" }
    if (out.contains("\\operatorname")) {
        out =
            rewriteBalancedSingleArgCommand(out, OP_STAR_PATTERN) { inner ->
                "\\mathop{\\mathrm{$inner}}\\limits"
            }
    }
    if (out.contains("\\cancelto")) {
        out =
            rewriteBalancedTwoArgCommand(out, CANCELTO_PATTERN) { v, body ->
                "\\overset{$v}{\\st{$body}}"
            }
    }
    if (out.contains("\\color") || out.contains("\\textcolor")) {
        out = stripColorAndTextColor(out)
    }
    if (out.contains("\\tag")) {
        out =
            rewriteBalancedSingleArgCommand(out, TAG_START_PATTERN) { label ->
                "\\quad(\\text{$label})"
            }
    }
    out = rewriteSimpleMacros(out)
    out = sanitizeTextCommands(out)
    out = escapeStrayAtSymbols(out)
    return out
}
