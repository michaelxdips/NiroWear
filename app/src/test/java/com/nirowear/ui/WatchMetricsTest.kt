package com.nirowear.ui

import com.nirowear.chat.computeMathPaletteMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchMetricsTest {
    private val roundDiameters = listOf(192, 208, 225, 233, 240, 256)

    @Test
    fun headerAndFooterFitInsideCircularChordAcrossAllRoundWatchSizes() {
        for (d in roundDiameters) {
            val m = computeWatchMetrics(widthDp = d, heightDp = d, isRound = true)
            assertTrue("isRound must hold for $d", m.isRound)
            assertTrue("headerHeight >= 48dp for $d", m.headerHeightDp.value >= 48f)

            val headerTextMax = m.headerMaxWidthDp.value - 24f
            val headerChord = chordWidthDp(d.toFloat(), m.headerInnerTopDp.value)
            assertTrue(
                "Header text ($headerTextMax dp) exceeds chord ($headerChord dp) on ${d}dp dial",
                headerTextMax <= headerChord,
            )

            val twoChord = chordWidthDp(d.toFloat(), m.footerBottomTwoIconsDp.value)
            assertTrue(
                "2-icon footer (102dp) exceeds chord ($twoChord dp) at bottom=${m.footerBottomTwoIconsDp} on ${d}dp",
                102f <= twoChord,
            )

            val threeChord = chordWidthDp(d.toFloat(), m.footerBottomThreeIconsDp.value)
            assertTrue(
                "3-icon footer (156dp) exceeds chord ($threeChord dp) at bottom=${m.footerBottomThreeIconsDp} on ${d}dp",
                156f <= threeChord,
            )
        }
    }

    @Test
    fun reference466PxDialMaximizesReadingWidthAndSavesBottomSpace() {
        val m = computeWatchMetrics(widthDp = 233, heightDp = 233, isRound = true)
        assertFalse(m.compactChrome)
        assertEquals(14f, m.readerHorizontalDp.value, 0.01f)
        assertEquals(48f, m.headerHeightDp.value, 0.01f)
        assertEquals(16f, m.footerBottomTwoIconsDp.value, 0.01f)
        assertEquals(35f, m.footerBottomThreeIconsDp.value, 0.01f)
    }

    @Test
    fun squareWatchesUseTightMarginsInsteadOfCircularPadding() {
        val square = computeWatchMetrics(widthDp = 180, heightDp = 201, isRound = false)
        assertFalse(square.isRound)
        assertTrue(square.compactChrome)
        assertEquals(10f, square.readerHorizontalDp.value, 0.01f)
        assertEquals(8f, square.footerBottomTwoIconsDp.value, 0.01f)
        assertEquals(8f, square.footerBottomThreeIconsDp.value, 0.01f)
        assertEquals(12f, square.qrHorizontalPaddingDp.value, 0.01f)
    }

    @Test
    fun scrollThumbHiddenWhenAllItemsFitAndBoundedWhenScrollable() {
        assertEquals(null, computeScrollThumb(0, visibleCount = 0, totalCount = 5))
        assertEquals(null, computeScrollThumb(0, visibleCount = 5, totalCount = 5))
        assertEquals(null, computeScrollThumb(0, visibleCount = 6, totalCount = 4))

        val top = computeScrollThumb(firstIndex = 0, visibleCount = 4, totalCount = 20)!!
        assertEquals(0f, top.first, 0.001f)
        assertEquals(0.20f, top.second, 0.001f)

        val bottom = computeScrollThumb(firstIndex = 16, visibleCount = 4, totalCount = 20)!!
        assertEquals(1f, bottom.first + bottom.second, 0.001f)

        val huge = computeScrollThumb(firstIndex = 500, visibleCount = 2, totalCount = 1000)!!
        assertEquals(0.14f, huge.second, 0.001f)
    }

    @Test
    fun mathPaletteFitsChordsAndGridRowsAcrossAllRoundAndSquareWatches() {
        for (d in roundDiameters) {
            val metrics = computeWatchMetrics(widthDp = d, heightDp = d, isRound = true)
            val p = computeMathPaletteMetrics(metrics)
            val dFloat = d.toFloat()

            val band1Width = dFloat - p.topHorizontalDp.value * 2f
            val band1Chord = chordWidthDp(dFloat, p.topInsetDp.value)
            assertTrue("Band 1 width ($band1Width) > chord ($band1Chord) on ${d}dp", band1Width <= band1Chord)

            val band2Y = p.topInsetDp.value + p.band1HeightDp.value + p.bandGapDp.value
            val band2Width = dFloat - p.catHorizontalDp.value * 2f
            val band2Chord = chordWidthDp(dFloat, band2Y)
            assertTrue("Band 2 width ($band2Width) > chord ($band2Chord) on ${d}dp", band2Width <= band2Chord)

            val band3Y = band2Y + p.band2HeightDp.value + p.bandGapDp.value
            val band3Width = dFloat - p.previewHorizontalDp.value * 2f
            val band3Chord = chordWidthDp(dFloat, band3Y)
            assertTrue("Band 3 width ($band3Width) > chord ($band3Chord) on ${d}dp", band3Width <= band3Chord)

            val band5YFromBottom = p.bottomInsetDp.value + p.actionHeightDp.value + p.bandGapDp.value
            val band5Width = dFloat - p.utilityHorizontalDp.value * 2f
            val band5Chord = chordWidthDp(dFloat, band5YFromBottom)
            assertTrue("Band 5 width ($band5Width) > chord ($band5Chord) on ${d}dp", band5Width <= band5Chord)

            val actionMinWidth = p.abcMinWidthDp.value + p.actionGapDp.value + p.sendMinWidthDp.value
            val band6Chord = chordWidthDp(dFloat, p.bottomInsetDp.value)
            assertTrue(
                "Band 6 min width ($actionMinWidth) > chord ($band6Chord) on ${d}dp",
                actionMinWidth <= band6Chord,
            )

            val fixedWithoutPreview =
                p.topInsetDp.value +
                    p.bottomInsetDp.value +
                    p.band1HeightDp.value +
                    p.band2HeightDp.value +
                    p.utilityHeightDp.value +
                    p.actionHeightDp.value +
                    p.bandGapDp.value * 4f
            val remainingWithoutPreview = dFloat - fixedWithoutPreview
            val twoRowsNeeded = p.keyHeightDp.value * 2f + 4f
            assertTrue(
                "2 grid rows ($twoRowsNeeded) do not fit remaining $remainingWithoutPreview dp on ${d}dp",
                remainingWithoutPreview >= twoRowsNeeded,
            )

            val remainingWithPreview = remainingWithoutPreview - p.previewHeightDp.value - p.bandGapDp.value
            assertTrue(
                "1 grid row (${p.keyHeightDp.value}) does not fit remaining $remainingWithPreview dp with preview on ${d}dp",
                remainingWithPreview >= p.keyHeightDp.value,
            )
        }

        val square = computeMathPaletteMetrics(computeWatchMetrics(widthDp = 180, heightDp = 201, isRound = false))
        assertEquals(8f, square.topHorizontalDp.value, 0.01f)
        assertEquals(8f, square.gridHorizontalDp.value, 0.01f)
        assertEquals(26f, square.keyHeightDp.value, 0.01f)
    }
}
