package com.nirowear.ui

import androidx.compose.ui.unit.Density
import com.nirowear.chat.computeAlphabetBoardMetrics
import com.nirowear.chat.computeMathPaletteMetrics
import com.nirowear.data.ReaderTextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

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

            val band3TopY = band2Y + p.band2HeightDp.value + p.bandGapDp.value
            val band3Width = dFloat - p.gridHorizontalDp.value * 2f
            val band3TopChord = chordWidthDp(dFloat, band3TopY)
            assertTrue("Band 3 top width ($band3Width) > chord ($band3TopChord) on ${d}dp", band3Width <= band3TopChord)

            val band5YFromBottom = p.bottomInsetDp.value + p.actionHeightDp.value + p.bandGapDp.value
            val band3BottomYFromBottom = band5YFromBottom + p.utilityHeightDp.value + p.bandGapDp.value
            val band3BottomChord = chordWidthDp(dFloat, band3BottomYFromBottom)
            assertTrue(
                "Band 3 bottom width ($band3Width) > chord ($band3BottomChord) on ${d}dp",
                band3Width <= band3BottomChord,
            )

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

            assertTrue(
                "catPillMaxWidthDp (${p.catPillMaxWidthDp.value}) out of 58..82 dp on ${d}dp",
                p.catPillMaxWidthDp.value in 58f..82f,
            )

            // Band 2 hosts both category controls and scaled preview at fixed height, while Band 3
            // fits only complete grid rows (3 on >=225 dp, 2 on compact <225 dp) with zero peek.
            val fixedHeight =
                p.topInsetDp.value +
                    p.bottomInsetDp.value +
                    p.band1HeightDp.value +
                    p.band2HeightDp.value +
                    p.utilityHeightDp.value +
                    p.actionHeightDp.value +
                    p.bandGapDp.value * 4f
            val remainingForGrid = dFloat - fixedHeight
            val expectedRows = if (d >= 225) 3 else 2
            assertEquals("visibleGridRows mismatch on ${d}dp", expectedRows, p.visibleGridRows)
            assertEquals("gridHeightDp mismatch on ${d}dp", p.keyHeightDp.value * p.visibleGridRows, p.gridHeightDp.value, 0.01f)
            assertTrue(
                "F25: ${p.visibleGridRows} grid rows (${p.gridHeightDp.value}) exceed remaining $remainingForGrid dp on ${d}dp",
                remainingForGrid >= p.gridHeightDp.value,
            )

            // #160: Alphabet QWERTY page fits all bands, 3 adaptive letter rows, and chord-safe action row.
            val a = computeAlphabetBoardMetrics(metrics)
            assertTrue(
                "Alpha keyHeightDp (${a.keyHeightDp.value}) out of 26..35 dp on ${d}dp",
                a.keyHeightDp.value in 26f..35f,
            )
            if (d == 192) assertEquals(26f, a.keyHeightDp.value, 0.01f)
            if (d == 233) assertTrue("233 dp Watch 2 alpha key < 32 dp", a.keyHeightDp.value >= 32f)
            if (d == 256) assertEquals(35f, a.keyHeightDp.value, 0.01f)
            val alphaTopWidth = dFloat - a.topHorizontalDp.value * 2f
            val alphaTopChord = chordWidthDp(dFloat, a.topInsetDp.value)
            assertTrue("Alpha band 1 ($alphaTopWidth) > chord ($alphaTopChord) on ${d}dp", alphaTopWidth <= alphaTopChord)

            val utilityY = a.topInsetDp.value + a.band1HeightDp.value + a.rowGapDp.value
            val utilityWidth = dFloat - a.utilityHorizontalDp.value * 2f
            val utilityChord = chordWidthDp(dFloat, utilityY)
            assertTrue("Alpha utility ($utilityWidth) > chord ($utilityChord) on ${d}dp", utilityWidth <= utilityChord)
            val utilityPillWidth = (utilityWidth - 8f) / 5f
            assertTrue(
                "5-pill Alpha utility pill ($utilityPillWidth dp) < 28 dp on ${d}dp",
                utilityPillWidth >= 28f,
            )
            if (d == 233) {
                assertTrue("Watch 2 Alpha utility pill ($utilityPillWidth dp) < 34 dp", utilityPillWidth >= 34f)
            }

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
        assertEquals(3, square.visibleGridRows)
        assertEquals(29f, square.keyHeightDp.value, 0.01f)
        assertEquals(87f, square.gridHeightDp.value, 0.01f)
        assertEquals(59f, square.catPillMaxWidthDp.value, 0.01f)
        val squareAlpha = computeAlphabetBoardMetrics(squareMetrics)
        assertEquals(35f, squareAlpha.keyHeightDp.value, 0.01f)
    }

    @Test
    fun scrollThumbSupportsSingleTallItemAndReportsNullWhenNonScrollable() {
        assertNull(
            computeScrollThumb(
                firstIndex = 0,
                visibleCount = 1,
                totalCount = 1,
                firstOffsetPx = 0,
                firstSizePx = 300,
                viewportPx = 400,
                canScrollForward = false,
                canScrollBackward = false,
            ),
        )

        val topThumb =
            computeScrollThumb(
                firstIndex = 0,
                visibleCount = 1,
                totalCount = 1,
                firstOffsetPx = 0,
                firstSizePx = 1000,
                viewportPx = 400,
                canScrollForward = true,
                canScrollBackward = false,
            )
        assertNotNull(topThumb)
        assertEquals(0f, topThumb!!.first, 0.001f)
        assertEquals(0.4f, topThumb.second, 0.001f)

        val midThumb =
            computeScrollThumb(
                firstIndex = 0,
                visibleCount = 1,
                totalCount = 1,
                firstOffsetPx = 300,
                firstSizePx = 1000,
                viewportPx = 400,
                canScrollForward = true,
                canScrollBackward = true,
            )
        assertNotNull(midThumb)
        assertEquals(0.3f, midThumb!!.first, 0.001f)
        assertEquals(0.4f, midThumb.second, 0.001f)
    }

    @Test
    fun alphabetAndMathPaletteFit180DpRound233Dp240DpSquareAndHighFontScale() {
        // 1. Round 180 dp (small/low-density 384x384 class): 5-band height <= 180 dp, keyHeight >= 22 dp.
        val round180 = computeWatchMetrics(widthDp = 180, heightDp = 180, isRound = true)
        assertTrue(round180.compactChrome)
        val alpha180 = computeAlphabetBoardMetrics(round180)
        assertTrue(
            "180 dp alpha keyHeightDp (${alpha180.keyHeightDp.value}) < 22 dp",
            alpha180.keyHeightDp.value >= 22f,
        )
        val alpha180Total =
            alpha180.topInsetDp.value +
                alpha180.band1HeightDp.value +
                alpha180.utilityHeightDp.value +
                alpha180.keyHeightDp.value * 3f +
                alpha180.actionHeightDp.value +
                alpha180.bottomInsetDp.value +
                alpha180.rowGapDp.value * 5f
        assertTrue("180 dp alpha total height ($alpha180Total) > 180 dp", alpha180Total <= 180f)

        val alpha180TopChord = chordWidthDp(180f, alpha180.topInsetDp.value)
        assertTrue(180f - alpha180.topHorizontalDp.value * 2f <= alpha180TopChord)
        val alpha180UtilY = alpha180.topInsetDp.value + alpha180.band1HeightDp.value + alpha180.rowGapDp.value
        assertTrue(180f - alpha180.utilityHorizontalDp.value * 2f <= chordWidthDp(180f, alpha180UtilY))
        val alpha180Row1Y = alpha180UtilY + alpha180.utilityHeightDp.value + alpha180.rowGapDp.value
        assertTrue(180f - alpha180.row1HorizontalDp.value * 2f <= chordWidthDp(180f, alpha180Row1Y))
        val alpha180Row2Y = alpha180Row1Y + alpha180.keyHeightDp.value + alpha180.rowGapDp.value
        assertTrue(180f - alpha180.row2HorizontalDp.value * 2f <= chordWidthDp(180f, alpha180Row2Y))
        val alpha180Row3FromBottom =
            alpha180.bottomInsetDp.value + alpha180.actionHeightDp.value + alpha180.rowGapDp.value
        assertTrue(180f - alpha180.row3HorizontalDp.value * 2f <= chordWidthDp(180f, alpha180Row3FromBottom))
        val alpha180BottomChord = chordWidthDp(180f, alpha180.bottomInsetDp.value)
        assertTrue(alpha180.actionMaxWidthDp.value <= alpha180BottomChord)
        val alpha180ActionMin =
            alpha180.sigmaWidthDp.value +
                alpha180.spaceMinWidthDp.value +
                alpha180.sendMinWidthDp.value +
                alpha180.actionGapDp.value * 2f
        assertTrue(alpha180ActionMin <= alpha180BottomChord)

        val math180 = computeMathPaletteMetrics(round180)
        assertEquals(2, math180.visibleGridRows)
        assertTrue(math180.keyHeightDp.value >= 24f)
        val math180Total =
            math180.topInsetDp.value +
                math180.band1HeightDp.value +
                math180.band2HeightDp.value +
                math180.gridHeightDp.value +
                math180.utilityHeightDp.value +
                math180.actionHeightDp.value +
                math180.bottomInsetDp.value +
                math180.bandGapDp.value * 4f
        assertTrue("180 dp math total height ($math180Total) > 180 dp", math180Total <= 180f)
        assertTrue(180f - math180.topHorizontalDp.value * 2f <= chordWidthDp(180f, math180.topInsetDp.value))
        assertTrue(math180.actionMaxWidthDp.value <= chordWidthDp(180f, math180.bottomInsetDp.value))

        // 2. Round 233 dp (466x466 @ 320 dpi, Xiaomi Watch 2) & Round 240 dp (480x480 @ 320 dpi)
        val dp466At320 = (466f / (320f / 160f)).roundToInt()
        val dp480At320 = (480f / (320f / 160f)).roundToInt()
        assertEquals(233, dp466At320)
        assertEquals(240, dp480At320)
        for (d in listOf(dp466At320, dp480At320)) {
            val m = computeWatchMetrics(widthDp = d, heightDp = d, isRound = true)
            assertFalse(m.compactChrome)
            val a = computeAlphabetBoardMetrics(m)
            val p = computeMathPaletteMetrics(m)
            assertEquals(3, p.visibleGridRows)
            assertTrue(a.keyHeightDp.value >= 32f)
            val aTotal =
                a.topInsetDp.value +
                    a.band1HeightDp.value +
                    a.utilityHeightDp.value +
                    a.keyHeightDp.value * 3f +
                    a.actionHeightDp.value +
                    a.bottomInsetDp.value +
                    a.rowGapDp.value * 5f
            val pTotal =
                p.topInsetDp.value +
                    p.band1HeightDp.value +
                    p.band2HeightDp.value +
                    p.gridHeightDp.value +
                    p.utilityHeightDp.value +
                    p.actionHeightDp.value +
                    p.bottomInsetDp.value +
                    p.bandGapDp.value * 4f
            assertTrue("Alpha total ($aTotal) > ${d}dp", aTotal <= d.toFloat())
            assertTrue("Math total ($pTotal) > ${d}dp", pTotal <= d.toFloat())
        }

        // 3. Square watches (227x227 and 180x180)
        for ((w, h, expectedMathRows) in listOf(Triple(227, 227, 3), Triple(180, 180, 2))) {
            val sq = computeWatchMetrics(widthDp = w, heightDp = h, isRound = false)
            assertFalse(sq.isRound)
            val a = computeAlphabetBoardMetrics(sq)
            val p = computeMathPaletteMetrics(sq)
            assertEquals(expectedMathRows, p.visibleGridRows)
            assertTrue(a.keyHeightDp.value >= 22f)
            assertTrue(p.keyHeightDp.value >= 24f)
            assertTrue(a.actionMaxWidthDp.value <= w.toFloat())
            assertTrue(p.actionMaxWidthDp.value <= w.toFloat())
            val aTotal =
                a.topInsetDp.value +
                    a.band1HeightDp.value +
                    a.utilityHeightDp.value +
                    a.keyHeightDp.value * 3f +
                    a.actionHeightDp.value +
                    a.bottomInsetDp.value +
                    a.rowGapDp.value * 5f
            val pTotal =
                p.topInsetDp.value +
                    p.band1HeightDp.value +
                    p.band2HeightDp.value +
                    p.gridHeightDp.value +
                    p.utilityHeightDp.value +
                    p.actionHeightDp.value +
                    p.bottomInsetDp.value +
                    p.bandGapDp.value * 4f
            assertTrue("Square ${w}x$h alpha total ($aTotal) > $h", aTotal <= h.toFloat())
            assertTrue("Square ${w}x$h math total ($pTotal) > $h", pTotal <= h.toFloat())
        }

        // 4. High fontScale = 1.5f: dp board layout geometry remains bounded while keycap fontScale is capped.
        val largeFontDensity = Density(density = 2.0f, fontScale = 1.5f)
        assertEquals(1.15f, largeFontDensity.fontScale.coerceAtMost(1.15f), 0.0001f)
        assertEquals(1.15f, ReaderTextSize.LARGE.scale, 0.0001f)
        val dpUnderHighFontScale = (384f / largeFontDensity.density).roundToInt()
        assertEquals(192, dpUnderHighFontScale)
        val metricsHighFont =
            computeWatchMetrics(widthDp = dpUnderHighFontScale, heightDp = dpUnderHighFontScale, isRound = true)
        val alphaHighFont = computeAlphabetBoardMetrics(metricsHighFont)
        val mathHighFont = computeMathPaletteMetrics(metricsHighFont)
        assertTrue(alphaHighFont.keyHeightDp.value >= 26f)
        assertEquals(2, mathHighFont.visibleGridRows)
    }
}
