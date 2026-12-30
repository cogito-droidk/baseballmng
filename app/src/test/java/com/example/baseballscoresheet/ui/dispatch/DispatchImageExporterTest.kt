package com.example.baseballscoresheet.ui.dispatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DispatchImageExporterTest {

    @Test
    fun computeSafeBitmapScale_returnsOneForNonPositiveOrWithinLimitDimensions() {
        assertEquals(1f, DispatchImageExporter.computeSafeBitmapScale(0, 1000), 1e-6f)
        assertEquals(1f, DispatchImageExporter.computeSafeBitmapScale(1080, 0), 1e-6f)
        assertEquals(1f, DispatchImageExporter.computeSafeBitmapScale(-100, 1000), 1e-6f)
        assertEquals(1f, DispatchImageExporter.computeSafeBitmapScale(1080, 2000), 1e-6f)
    }

    @Test
    fun computeSafeBitmapScale_scalesDownWhenExceedingMaxPixels() {
        // 1080 * 10000 = 10,800,000 > 8,000,000 -> pixelScale かつ dimScale の小さい方
        val scale = DispatchImageExporter.computeSafeBitmapScale(1080, 10000)
        assertTrue(scale < 1f)
        assertTrue(scale >= 0.2f)
        val scaledW = (1080 * scale).toLong()
        val scaledH = (10000 * scale).toLong()
        assertTrue(scaledW * scaledH <= 8_000_000L)
        assertTrue(scaledH <= 8192L)
    }

    @Test
    fun computeSafeBitmapScale_scalesDownWhenSingleDimensionExceeds8192() {
        // 100 * 16384 = 1,638,400 pixels (< 8M) だが高さが 8192 超 -> dimScale = 0.5
        val scale = DispatchImageExporter.computeSafeBitmapScale(100, 16384)
        assertEquals(0.5f, scale, 1e-4f)
    }

    @Test
    fun computeSafeBitmapScale_clampsAtMinimumPointZeroOne() {
        val scale = DispatchImageExporter.computeSafeBitmapScale(10000, 100000)
        assertEquals(0.08192f, scale, 1e-4f)
        val extreme = DispatchImageExporter.computeSafeBitmapScale(10000, 1_000_000)
        assertEquals(0.01f, extreme, 1e-6f)
    }
}
