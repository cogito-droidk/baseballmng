package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreEntryLayoutPolicyTest {

    @Test
    fun resolveLayoutMode_standardPortrait_returnsPortraitFit() {
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_FIT,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 800)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_FIT,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 411, maxHeightDp = 891)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_FIT,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 640)
        )
    }

    @Test
    fun resolveLayoutMode_compactHeightPortrait_returnsScrollFallback() {
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 639)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 420)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 599, maxHeightDp = 360)
        )
    }

    @Test
    fun resolveLayoutMode_largeDisplaySizeWithDefaultFontScale_returnsScrollFallback() {
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 580, fontScale = 1.0f)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 620, fontScale = 1.0f)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 320, maxHeightDp = 550, fontScale = 1.0f)
        )
    }

    @Test
    fun resolveLayoutMode_phoneLandscape_returnsTwoPane() {
        assertEquals(
            ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 600, maxHeightDp = 360)
        )
        assertEquals(
            ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 640, maxHeightDp = 360)
        )
        assertEquals(
            ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 800, maxHeightDp = 360)
        )
    }

    @Test
    fun resolveLayoutMode_tabletLandscape_returnsTwoPane() {
        assertEquals(
            ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 1024, maxHeightDp = 600)
        )
        assertEquals(
            ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 1280, maxHeightDp = 800)
        )
    }

    @Test
    fun resolveLayoutMode_tabletPortraitAndSquare_returnsPortraitFit() {
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_FIT,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 800, maxHeightDp = 1200)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_FIT,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 640, maxHeightDp = 640)
        )
    }

    @Test
    fun resolveLayoutMode_largeFontScale_fallsBackToScrollOnStandardPhone() {
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 360, maxHeightDp = 700, fontScale = 1.15f)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 411, maxHeightDp = 780, fontScale = 1.25f)
        )
        assertEquals(
            ScoreEntryLayoutMode.PORTRAIT_FIT,
            ScoreEntryLayoutPolicy.resolveLayoutMode(maxWidthDp = 411, maxHeightDp = 820, fontScale = 1.25f)
        )
    }

    @Test
    fun isCompactPortrait_checksHeightAndFontScaleBoundaries() {
        org.junit.Assert.assertTrue(ScoreEntryLayoutPolicy.isCompactPortrait(maxHeightDp = 779, fontScale = 1.0f))
        org.junit.Assert.assertFalse(ScoreEntryLayoutPolicy.isCompactPortrait(maxHeightDp = 780, fontScale = 1.0f))
        org.junit.Assert.assertFalse(ScoreEntryLayoutPolicy.isCompactPortrait(maxHeightDp = 780, fontScale = 1.05f))
        org.junit.Assert.assertTrue(ScoreEntryLayoutPolicy.isCompactPortrait(maxHeightDp = 780, fontScale = 1.1f))
        org.junit.Assert.assertTrue(ScoreEntryLayoutPolicy.isCompactPortrait(maxHeightDp = 900, fontScale = 1.1f))
    }
}
