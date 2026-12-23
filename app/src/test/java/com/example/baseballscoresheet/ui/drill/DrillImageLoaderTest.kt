package com.example.baseballscoresheet.ui.drill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillImageLoaderTest {
    @Test
    fun tallImage_isDownsampled() {
        assertTrue(DrillImageLoader.calculateInSampleSize(200, 12000, 1024, 1024) > 1)
    }

    @Test
    fun wideImage_isDownsampled() {
        assertTrue(DrillImageLoader.calculateInSampleSize(12000, 200, 1024, 1024) > 1)
    }

    @Test
    fun smallImage_isNotDownsampled() {
        assertEquals(1, DrillImageLoader.calculateInSampleSize(500, 500, 1024, 1024))
    }

    @Test
    fun exifOrientationToDegrees_mapsStandardOrientations() {
        assertEquals(0, DrillImageLoader.exifOrientationToDegrees(android.media.ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90, DrillImageLoader.exifOrientationToDegrees(android.media.ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, DrillImageLoader.exifOrientationToDegrees(android.media.ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, DrillImageLoader.exifOrientationToDegrees(android.media.ExifInterface.ORIENTATION_ROTATE_270))
    }
}
