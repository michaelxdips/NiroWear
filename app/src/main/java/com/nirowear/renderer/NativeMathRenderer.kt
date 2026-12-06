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

    private sealed interface LayoutOutcome {
        data class Ok(
            val drawable: Drawable,
        ) : LayoutOutcome

        data object ParseFailure : LayoutOutcome

        data object TransientOom : LayoutOutcome
    }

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

            repeat(2) { attempt ->
                currentCoroutineContext().ensureActive()
                val outcomeResult =
                    mutex.withLock {
                        cachedEntry(targetCache, source, textSizePx)?.let { entry ->
                            return@withLock Outcome.Hit((entry as? CacheEntry.Hit)?.drawable)
                        }
                        // Never allow external coroutine cancellation while JLaTeXMath owns the single
                        // worker thread: unlocking early caused the next caller to queue behind an
                        // uninterruptible render, hit false timeouts, and swap a 2nd concurrent thread
                        // onto JLaTeXMath's non-thread-safe static font/macro maps.
                        withContext(NonCancellable) {
                            layoutToFitLocked(targetCache, source, textSizePx)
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

    private suspend fun layoutToFitLocked(
        targetCache: MutableMap<Pair<String, Float>, CacheEntry>,
        source: String,
        textSizePx: Float,
    ): Outcome<Drawable?> {
        val first =
            when (val outcome = layoutBounded(source, textSizePx)) {
                is Outcome.Hit -> {
                    outcome.value
                }

                Outcome.Failed -> {
                    rememberMiss(targetCache, source, textSizePx)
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
            return Outcome.Hit(remember(targetCache, source, textSizePx, first))
        }
        if (first.intrinsicWidth <= 0 || first.intrinsicHeight <= 0) {
            rememberMiss(targetCache, source, textSizePx)
            return Outcome.Failed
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
            rememberMiss(targetCache, source, textSizePx)
            return Outcome.Failed
        }
        var scaledSize = textSizePx * ratio.coerceIn(MIN_SCALE, 1f)
        if (scaledSize >= textSizePx) {
            rememberMiss(targetCache, source, textSizePx)
            return Outcome.Failed
        }
        repeat(2) { step ->
            when (val scaledOutcome = layoutBounded(source, scaledSize)) {
                is Outcome.Hit -> {
                    if (fits(scaledOutcome.value)) {
                        return Outcome.Hit(remember(targetCache, source, textSizePx, scaledOutcome.value))
                    }
                    if (step == 0) {
                        val nextSize = (scaledSize * 0.92f).coerceAtLeast(textSizePx * MIN_SCALE)
                        if (nextSize < scaledSize) {
                            scaledSize = nextSize
                            return@repeat
                        }
                    }
                    rememberMiss(targetCache, source, textSizePx)
                    return Outcome.Failed
                }

                Outcome.Failed -> {
                    rememberMiss(targetCache, source, textSizePx)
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
        rememberMiss(targetCache, source, textSizePx)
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
private val TEXT_CMD_NAMES = setOf("text", "textrm", "textbf", "textit", "textsf", "texttt", "mbox")

private val SIMPLE_MACRO_REWRITES: List<Pair<Regex, (MatchResult) -> String>> =
    listOf(
        Regex("\\\\bm(?![a-zA-Z])") to { "\\boldsymbol" },
        Regex("\\\\pmb(?![a-zA-Z])") to { "\\boldsymbol" },
        Regex("\\\\mathbfit(?![a-zA-Z])") to { "\\boldsymbol" },
        Regex("\\\\symbf(?![a-zA-Z])") to { "\\boldsymbol" },
        Regex("\\\\coloneqq(?![a-zA-Z])") to { ":=" },
        Regex("\\\\eqqcolon(?![a-zA-Z])") to { "=:" },
        Regex("\\\\defeq(?![a-zA-Z])") to { "\\stackrel{\\mathrm{def}}{=}" },
        Regex("\\\\lvert(?![a-zA-Z])") to { "\\vert" },
        Regex("\\\\rvert(?![a-zA-Z])") to { "\\vert" },
        Regex("\\\\bigm(?![a-zA-Z])") to { "\\big" },
        Regex("\\\\Bigm(?![a-zA-Z])") to { "\\Big" },
        Regex("\\\\biggm(?![a-zA-Z])") to { "\\bigg" },
        Regex("\\\\Biggm(?![a-zA-Z])") to { "\\Bigg" },
        Regex("\\\\(?:cancel|bcancel|xcancel|sout)(?![a-zA-Z])") to { "\\st" },
        Regex("\\\\(?:toprule|midrule|bottomrule|hdashline)(?![a-zA-Z])") to { "\\hline" },
        Regex("\\\\cline\\{[^{}]*\\}") to { "\\hline" },
        Regex("\\\\(?:nonumber|notag)(?![a-zA-Z])") to { "" },
        Regex("\\\\label\\{[^{}]*\\}") to { "" },
        Regex("\\\\qedhere(?![a-zA-Z])") to { "" },
        Regex("\\\\allowbreak(?![a-zA-Z])") to { "" },
        Regex("\\\\eqref\\{([^{}]*)\\}") to { m -> "(\\text{${m.groupValues[1]}})" },
        Regex("\\\\ref\\{([^{}]*)\\}") to { m -> "\\text{${m.groupValues[1]}}" },
        Regex("\\\\hspace\\s*\\*\\s*(?=[{\\[])") to { "\\hspace" },
        Regex("\\\\vspace\\s*\\*\\s*(?=[{\\[])") to { "\\vspace" },
        Regex("\\\\hspace\\{\\s*\\\\fill\\s*\\}") to { "\\quad" },
        Regex("\\\\(?:space|enspace|enskip)(?![a-zA-Z])") to { "\\ " },
        Regex("\\\\(?:hfill|medskip)(?![a-zA-Z])") to { "\\quad" },
        Regex("\\\\smallskip(?![a-zA-Z])") to { "\\;" },
        Regex("\\\\bigskip(?![a-zA-Z])") to { "\\qquad" },
        Regex("\\\\(?:linebreak|newline|par)(?![a-zA-Z])") to { "\\\\" },
        Regex("\\\\(?:mkern|mskip)\\s*-?(?:\\d+(?:\\.\\d*)?|\\.\\d+)\\s*mu(?![a-zA-Z])") to { "\\," },
        Regex("\\\\(?:textup|textnormal|hbox|vbox)(?![a-zA-Z])") to { "\\text" },
        Regex("\\\\emph(?![a-zA-Z])") to { "\\textit" },
        Regex("\\\\framebox(?![a-zA-Z])") to { "\\fbox" },
        Regex("\\\\makebox(?:\\s*\\[[^\\]]*\\])*") to { "\\text" },
        Regex("\\\\textbackslash(?![a-zA-Z])") to { "\\backslash" },
        Regex("\\\\textasciitilde(?![a-zA-Z])") to { "\\sim" },
        Regex("\\\\textasciicircum(?![a-zA-Z])") to { "\\hat{\\ }" },
        Regex("\\\\textless(?![a-zA-Z])") to { "<" },
        Regex("\\\\textgreater(?![a-zA-Z])") to { ">" },
        Regex("\\\\textbar(?![a-zA-Z])") to { "|" },
        Regex("\\\\textquotedbl(?![a-zA-Z])") to { "''" },
        Regex("\\\\(?:xRightarrow|xhookrightarrow|xmapsto)(?![a-zA-Z])") to { "\\xrightarrow" },
        Regex("\\\\xLeftarrow(?![a-zA-Z])") to { "\\xleftarrow" },
        Regex("\\\\argmax(?![a-zA-Z])") to { "\\mathop{\\mathrm{arg\\,max}}\\limits" },
        Regex("\\\\argmin(?![a-zA-Z])") to { "\\mathop{\\mathrm{arg\\,min}}\\limits" },
        Regex("\\\\lcm(?![a-zA-Z])") to { "\\operatorname{lcm}" },
        Regex("\\\\(sgn|tr|rank|span|diag|Var|Cov)(?![a-zA-Z])") to { m -> "\\mathrm{${m.groupValues[1]}}" },
        Regex("\\\\dotsm(?![a-zA-Z])") to { "\\cdots" },
        Regex("\\\\overbracket(?![a-zA-Z])") to { "\\overbrack" },
        Regex("\\\\underbracket(?![a-zA-Z])") to { "\\underbrack" },
        Regex("\\\\(?:qed|QED)(?![a-zA-Z])") to { "\\square" },
        Regex("\\\\adots(?![a-zA-Z])") to { "\\iddots" },
        Regex("\\\\xor(?![a-zA-Z])") to { "\\oplus" },
        Regex("\\\\shortintertext(?![a-zA-Z])") to { "\\intertext" },
    )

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

private fun normalizeUnicodeSymbols(source: String): String {
    var needsChange = false
    for (ch in source) {
        if (ch == '\u200B' ||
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
            ch == 'ⁱ' ||
            ch == 'ᵢ' ||
            ch == 'ⱼ' ||
            ch == 'ₖ' ||
            ch == 'ₙ' ||
            ch == 'ₓ'
        ) {
            needsChange = true
            break
        }
    }
    if (!needsChange) return source
    val sb = StringBuilder(source.length + 16)
    for (ch in source) {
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

            'ⁱ' -> {
                sb.append("^{i}")
            }

            'ᵢ' -> {
                sb.append("_{i}")
            }

            'ⱼ' -> {
                sb.append("_{j}")
            }

            'ₖ' -> {
                sb.append("_{k}")
            }

            'ₙ' -> {
                sb.append("_{n}")
            }

            'ₓ' -> {
                sb.append("_{x}")
            }

            else -> {
                sb.append(ch)
            }
        }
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
                '%', '&', '@' -> {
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
    while (true) {
        val m = cmdRegex.find(source, pos) ?: break
        var ws1 = m.range.last + 1
        while (ws1 < source.length && source[ws1].isWhitespace()) ws1++
        if (ws1 >= source.length || source[ws1] != '{') break
        val close1 = findMatchingBrace(source, ws1)
        if (close1 < 0) break
        var ws2 = close1 + 1
        while (ws2 < source.length && source[ws2].isWhitespace()) ws2++
        if (ws2 >= source.length || source[ws2] != '{') break
        val close2 = findMatchingBrace(source, ws2)
        if (close2 < 0) break
        sb.append(source, pos, m.range.first)
        sb.append(transform(source.substring(ws1 + 1, close1), source.substring(ws2 + 1, close2)))
        pos = close2 + 1
    }
    if (pos == 0) return source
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
    while (true) {
        val m = cmdRegex.find(source, pos) ?: break
        val open = m.range.last
        val close = findMatchingBrace(source, open)
        if (close < 0) break
        sb.append(source, pos, m.range.first)
        sb.append(transform(source.substring(open + 1, close)))
        pos = close + 1
    }
    if (pos == 0) return source
    sb.append(source, pos, source.length)
    return sb.toString()
}

private fun stripColorAndTextColor(source: String): String {
    var out = source
    val colorRegex = Regex("\\\\color(?![a-zA-Z])\\s*\\{[^{}]*\\}\\s*")
    if (out.contains("\\color")) {
        out = colorRegex.replace(out) { "" }
    }
    if (out.contains("\\textcolor")) {
        val textcolorRegex = Regex("\\\\textcolor(?![a-zA-Z])(?:\\s*\\[[^\\]]*\\])?\\s*\\{")
        val sb = StringBuilder(out.length)
        var pos = 0
        while (true) {
            val m = textcolorRegex.find(out, pos) ?: break
            val closeColor = findMatchingBrace(out, m.range.last)
            if (closeColor < 0) break
            var ws = closeColor + 1
            while (ws < out.length && out[ws].isWhitespace()) ws++
            if (ws >= out.length || out[ws] != '{') break
            val closeContent = findMatchingBrace(out, ws)
            if (closeContent < 0) break
            sb.append(out, pos, m.range.first)
            sb.append('{').append(out, ws + 1, closeContent).append('}')
            pos = closeContent + 1
        }
        if (pos > 0) {
            sb.append(out, pos, out.length)
            out = sb.toString()
        }
    }
    return out
}

private val CANCELTO_PATTERN = Regex("\\\\cancelto(?![a-zA-Z])")
private val TAG_START_PATTERN = Regex("\\\\tag\\s*\\*?\\s*\\{")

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
    out = sanitizeTextCommands(out)
    out = escapeStrayAtSymbols(out)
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
    for ((pattern, repl) in SIMPLE_MACRO_REWRITES) {
        if (out.contains('\\')) {
            out = pattern.replace(out, repl)
        }
    }
    return out
}
