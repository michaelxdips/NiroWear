package com.nirowear.renderer

import android.graphics.drawable.Drawable

/** Library boundary. Null preserves readable source for unsupported/partial input. */
interface MathRenderer {
    suspend fun render(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int = 0,
    ): Drawable?

    /**
     * An already-typeset result for this source and size, or null.
     *
     * The reader shows the raw LaTeX while [render] is in flight, so without a synchronous hit every
     * scroll-out/scroll-in re-typeset each formula and flashed its source for a frame. Default null
     * keeps the seam honest for any renderer that has no cache.
     */
    fun cached(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int = 0,
    ): Drawable? = null

    /**
     * Returns `true` when [render] has already attempted this key and cached a deterministic Miss
     * (so scroll-back items do not relaunch background layout coroutines only to get `null` again).
     */
    fun isCachedMiss(
        source: String,
        textSizePx: Float,
        maxWidthPx: Int = 0,
    ): Boolean = false
}
