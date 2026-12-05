package com.nirowear.renderer

import android.graphics.Color
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ru.noties.jlatexmath.JLatexMathDrawable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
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
    private const val MATH_RENDER_TIMEOUT_MS = 1_500L

    /**
     * Last results, most recently used last. JLaTeXMath holds vector `TeXIcon` trees (no Bitmap
     * allocation), so 64 covers multi-paragraph math answers without scroll eviction thrash, while
     * caching negative results avoids re-running failed parses on every scroll-in.
     */
    private const val CACHE_ENTRIES = 64
    private const val PREVIEW_CACHE_ENTRIES = 16

    // Bitmap bounds. Width alone is NOT the risk: a wide formula is exactly what the contract wants
    // panned rather than shrunk, so a bound below what a real 200-term fraction typesets at 18 sp
    // turned "pan it" into "refuse it" and dropped the answer back to raw LaTeX (measured: a 100-term
    // \frac needs >4096 px and lost its pan action). Width stays generous; HEIGHT and TOTAL PIXELS
    // are the actual allocation bound (~12 MB at 4 bpp), which is what no watch will happily hold.
    private const val MAX_WIDTH = 16_384
    private const val MAX_HEIGHT = 1024
    private const val MAX_PIXELS = 3_000_000L

    /** The last rung of the math contract ("modest scaling") — never smaller than this. */
    private const val MIN_SCALE = 0.5f

    internal sealed interface Outcome<out T> {
        data class Hit<T>(
            val value: T,
        ) : Outcome<T>

        data object Failed : Outcome<Nothing>

        data object TimedOut : Outcome<Nothing>
    }

    internal fun shouldCacheMiss(outcome: Outcome<*>): Boolean = outcome === Outcome.Failed

    private sealed interface CacheEntry {
        data class Hit(
            val drawable: Drawable,
        ) : CacheEntry

        data object Miss : CacheEntry
    }

    private fun newLruCache(capacity: Int): MutableMap<Pair<String, Float>, CacheEntry> =
        object : LinkedHashMap<Pair<String, Float>, CacheEntry>(capacity, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, Float>, CacheEntry>) =
                size > capacity
        }

    private val cache = newLruCache(CACHE_ENTRIES)
    private val previewCache = newLruCache(PREVIEW_CACHE_ENTRIES)

    override fun cached(
        source: String,
        textSizePx: Float,
    ): Drawable? = synchronized(cache) { (cache[source to textSizePx] as? CacheEntry.Hit)?.drawable }

    private fun cachedEntry(
        targetCache: MutableMap<Pair<String, Float>, CacheEntry>,
        source: String,
        textSizePx: Float,
    ): CacheEntry? = synchronized(targetCache) { targetCache[source to textSizePx] }

    override suspend fun render(
        source: String,
        textSizePx: Float,
    ): Drawable? = renderWithCache(cache, source, textSizePx)

    /**
     * Renders a NiroBoard live-preview formula using a separate LRU cache so keystrokes never
     * evict reader formulas from the main 64-entry cache.
     */
    suspend fun renderPreview(
        source: String,
        textSizePx: Float,
    ): Drawable? = renderWithCache(previewCache, source, textSizePx)

    private suspend fun renderWithCache(
        targetCache: MutableMap<Pair<String, Float>, CacheEntry>,
        source: String,
        textSizePx: Float,
    ): Drawable? =
        withContext(Dispatchers.Default) {
            cachedEntry(targetCache, source, textSizePx)?.let { entry ->
                return@withContext (entry as? CacheEntry.Hit)?.drawable
            }
            if (!NativeMathGuard.isSafe(source)) {
                rememberMiss(targetCache, source, textSizePx)
                return@withContext null
            }

            mutex.withLock {
                cachedEntry(targetCache, source, textSizePx)?.let { entry ->
                    return@withLock (entry as? CacheEntry.Hit)?.drawable
                }
                val first =
                    when (val outcome = layoutBounded(source, textSizePx)) {
                        is Outcome.Hit -> {
                            outcome.value
                        }

                        Outcome.Failed -> {
                            rememberMiss(targetCache, source, textSizePx)
                            return@withLock null
                        }

                        Outcome.TimedOut -> {
                            // Never cache a transient timeout (e.g., cold font load) as a permanent miss.
                            return@withLock null
                        }
                    }
                if (fits(first)) return@withLock remember(targetCache, source, textSizePx, first)
                if (first.intrinsicWidth <= 0 || first.intrinsicHeight <= 0) {
                    rememberMiss(targetCache, source, textSizePx)
                    return@withLock null
                }
                // Scale down within MIN_SCALE before falling back to source text for tall/wide formulas.
                // JLaTeXMath adds ~10 px of fixed unscaled insets (padding(4) * 2 + rounding), so keep
                // 12 px of headroom in target bounds or ratios near MIN_SCALE overshoot fits().
                val contentW = (first.intrinsicWidth - 10f).coerceAtLeast(1f)
                val contentH = (first.intrinsicHeight - 10f).coerceAtLeast(1f)
                val ratio =
                    minOf(
                        (MAX_WIDTH - 12f) / contentW,
                        (MAX_HEIGHT - 12f) / contentH,
                        sqrt(
                            (MAX_PIXELS - 12f * (contentW + contentH)).coerceAtLeast(1f) /
                                (contentW * contentH),
                        ),
                    )
                if (ratio < MIN_SCALE) {
                    rememberMiss(targetCache, source, textSizePx)
                    return@withLock null
                }
                val scaledSize = textSizePx * ratio.coerceIn(MIN_SCALE, 1f)
                if (scaledSize >= textSizePx) {
                    rememberMiss(targetCache, source, textSizePx)
                    return@withLock null
                }
                when (val scaledOutcome = layoutBounded(source, scaledSize)) {
                    is Outcome.Hit -> {
                        if (fits(scaledOutcome.value)) {
                            remember(targetCache, source, textSizePx, scaledOutcome.value)
                        } else {
                            rememberMiss(targetCache, source, textSizePx)
                            null
                        }
                    }

                    Outcome.Failed -> {
                        rememberMiss(targetCache, source, textSizePx)
                        null
                    }

                    Outcome.TimedOut -> {
                        null
                    }
                }
            }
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
    ): Outcome<Drawable> = executeLayoutWithTimeout(MATH_RENDER_TIMEOUT_MS) { layout(source, textSizePx) }

    /** One typeset attempt. Exceptions are the library's; they mean "no rendering", not "crash". */
    private fun layout(
        source: String,
        textSizePx: Float,
    ): Drawable? =
        try {
            JLatexMathDrawable
                .builder(source)
                .textSize(textSizePx)
                .color(Color.WHITE)
                .padding(4)
                .build()
        } catch (_: RuntimeException) {
            null
        } catch (_: StackOverflowError) {
            // A pathological formula must degrade to source text, not take the app down.
            null
        } catch (_: OutOfMemoryError) {
            // Bounds are checked AFTER layout, so the allocation happens first: a formula that lays
            // out inside the new, watch-sized bounds can still ask for a bitmap the watch cannot give.
            // An Error escaping `produceState` kills the process, which is far worse than showing the
            // source text.
            null
        }

    private fun fits(drawable: Drawable): Boolean {
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        return width in 1..MAX_WIDTH &&
            height in 1..MAX_HEIGHT &&
            width.toLong() * height <= MAX_PIXELS
    }

    private fun remember(
        targetCache: MutableMap<Pair<String, Float>, CacheEntry>,
        source: String,
        textSizePx: Float,
        drawable: Drawable,
    ): Drawable {
        synchronized(targetCache) { targetCache[source to textSizePx] = CacheEntry.Hit(drawable) }
        return drawable
    }

    private fun rememberMiss(
        targetCache: MutableMap<Pair<String, Float>, CacheEntry>,
        source: String,
        textSizePx: Float,
    ) {
        synchronized(targetCache) { targetCache[source to textSizePx] = CacheEntry.Miss }
    }
}
