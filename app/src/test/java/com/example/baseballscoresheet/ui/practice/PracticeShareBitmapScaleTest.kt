package com.example.baseballscoresheet.ui.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeShareBitmapScaleTest {

    @Test
    fun normalCard_respectsRequestedQualityScale() {
        val scale = computeShareBitmapScale(
            widthPx = 1000f,
            heightPx = 1800f,
            qualityScale = 2.0f
        )
        assertEquals(2.0f, scale, 0.001f)
    }

    @Test
    fun tallCard_preservesHigherScaleThanOld4096Limit() {
        // 従来(4096上限)では 4096/3000 = 1.36x に頭打ちしていた縦長カードでも2.0xを維持
        val scale = computeShareBitmapScale(
            widthPx = 1000f,
            heightPx = 3000f,
            qualityScale = 2.0f
        )
        assertEquals(2.0f, scale, 0.001f)
    }

    @Test
    fun extremelyTallCard_clampsSafelyWithinMaxPixelsAndEdge() {
        val scale = computeShareBitmapScale(
            widthPx = 1200f,
            heightPx = 5000f,
            qualityScale = 3.0f
        )
        assertTrue(scale >= 1.0f)
        assertTrue(5000f * scale <= 6144f + 1f)
        assertTrue((1200f * scale) * (5000f * scale) <= 16_000_000f + 100f)
    }

    @Test
    fun oversizedBaseDimensions_scaleBelowOneWithinLimits() {
        val scale = computeShareBitmapScale(
            widthPx = 2000f,
            heightPx = 12288f,
            qualityScale = 2.0f
        )
        assertTrue(scale < 1.0f)
        assertEquals(0.5f, scale, 0.001f)
        assertTrue(12288f * scale <= 6144f + 1f)
    }

    @Test
    fun nonFiniteInputs_fallbackSafely() {
        assertEquals(1.0f, computeShareBitmapScale(Float.NaN, 1000f, Float.NaN), 0.001f)
        assertEquals(1.0f, computeShareBitmapScale(1000f, 1000f, Float.POSITIVE_INFINITY), 0.001f)
    }
}
