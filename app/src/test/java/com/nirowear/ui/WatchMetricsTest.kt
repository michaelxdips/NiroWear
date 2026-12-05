package com.nirowear.ui

import com.nirowear.chat.computeAlphabetBoardMetrics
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
            val band3Width = dFloat - p.gridHorizontalDp.value * 2f
            val band3Chord = chordWidthDp(dFloat, band3Y)
            assertTrue("Band 3 grid width ($band3Width) > chord ($band3Chord) on ${d}dp", band3Width <= band3Chord)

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
            assertTrue(
                "F46: actionMaxWidthDp (${p.actionMaxWidthDp.value}) > chord ($band6Chord) on ${d}dp",
                p.actionMaxWidthDp.value <= band6Chord,
            )

            // Band 2 hosts both category controls and scaled preview at fixed height, so >= 2 grid rows
            // always fit even with preview active (F5, F25).
            val fixedHeight =
                p.topInsetDp.value +
                    p.bottomInsetDp.value +
                    p.band1HeightDp.value +
                    p.band2HeightDp.value +
                    p.utilityHeightDp.value +
                    p.actionHeightDp.value +
                    p.bandGapDp.value * 4f
            val remainingForGrid = dFloat - fixedHeight
            val twoRowsNeeded = p.keyHeightDp.value * 2f
            assertTrue(
                "F25: 2 grid rows ($twoRowsNeeded) do not fit remaining $remainingForGrid dp with preview on ${d}dp",
                remainingForGrid >= twoRowsNeeded,
            )

            // #160: Alphabet QWERTY page fits all bands, 3 letter rows, and chord-safe action row.
            val a = computeAlphabetBoardMetrics(metrics)
            val alphaTopWidth = dFloat - a.topHorizontalDp.value * 2f
            val alphaTopChord = chordWidthDp(dFloat, a.topInsetDp.value)
            assertTrue("Alpha band 1 ($alphaTopWidth) > chord ($alphaTopChord) on ${d}dp", alphaTopWidth <= alphaTopChord)

            val utilityY = a.topInsetDp.value + a.band1HeightDp.value + a.rowGapDp.value
            val utilityWidth = dFloat - a.utilityHorizontalDp.value * 2f
            val utilityChord = chordWidthDp(dFloat, utilityY)
            assertTrue("Alpha utility ($utilityWidth) > chord ($utilityChord) on ${d}dp", utilityWidth <= utilityChord)

            val row1Y = utilityY + a.utilityHeightDp.value + a.rowGapDp.value
            val row1Width = dFloat - a.row1HorizontalDp.value * 2f
            val row1Chord = chordWidthDp(dFloat, row1Y)
            assertTrue("Alpha row 1 ($row1Width) > chord ($row1Chord) on ${d}dp", row1Width <= row1Chord)

            val row2Y = row1Y + a.keyHeightDp.value + a.rowGapDp.value
            val row2Width = dFloat - a.row2HorizontalDp.value * 2f
            val row2Chord = chordWidthDp(dFloat, row2Y)
            assertTrue("Alpha row 2 ($row2Width) > chord ($row2Chord) on ${d}dp", row2Width <= row2Chord)

            val row3YFromBottom = a.bottomInsetDp.value + a.actionHeightDp.value + a.rowGapDp.value
            val row3Width = dFloat - a.row3HorizontalDp.value * 2f
            val row3Chord = chordWidthDp(dFloat, row3YFromBottom)
            assertTrue("Alpha row 3 ($row3Width) > chord ($row3Chord) on ${d}dp", row3Width <= row3Chord)

            val alphaBottomChord = chordWidthDp(dFloat, a.bottomInsetDp.value)
            val alphaActionMin = a.sigmaWidthDp.value + a.spaceMinWidthDp.value + a.sendMinWidthDp.value + a.actionGapDp.value * 2f
            val alphaActionWithMaxSend =
                a.sigmaWidthDp.value + a.spaceMinWidthDp.value + a.sendMaxWidthDp.value + a.actionGapDp.value * 2f
            assertTrue("Alpha action min ($alphaActionMin) > chord ($alphaBottomChord) on ${d}dp", alphaActionMin <= alphaBottomChord)
            assertTrue(
                "Edit-mode Send must leave at least spaceMinWidthDp on ${d}dp",
                alphaActionWithMaxSend <= a.actionMaxWidthDp.value + 0.01f,
            )
            assertTrue("Alpha action max (${a.actionMaxWidthDp.value}) > chord ($alphaBottomChord) on ${d}dp", a.actionMaxWidthDp.value <= alphaBottomChord)

            val alphaTotalHeight =
                a.topInsetDp.value +
                    a.band1HeightDp.value +
                    a.utilityHeightDp.value +
                    a.keyHeightDp.value * 3f +
                    a.actionHeightDp.value +
                    a.bottomInsetDp.value +
                    a.rowGapDp.value * 5f
            assertTrue("Alpha total height ($alphaTotalHeight) > ${d}dp", alphaTotalHeight <= dFloat)
        }

        val squareMetrics = computeWatchMetrics(widthDp = 180, heightDp = 201, isRound = false)
        val square = computeMathPaletteMetrics(squareMetrics)
        assertEquals(8f, square.topHorizontalDp.value, 0.01f)
        assertEquals(8f, square.gridHorizontalDp.value, 0.01f)
        assertEquals(25f, square.keyHeightDp.value, 0.01f)
        val squareAlpha = computeAlphabetBoardMetrics(squareMetrics)
        assertEquals(26f, squareAlpha.keyHeightDp.value, 0.01f)
    }
}
