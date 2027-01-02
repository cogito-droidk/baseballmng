package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedGunVideoLogicTest {

    @Test
    fun calculateVideoPitchSpeed_validInputs_returnsSpeedAndOneFrameBounds() {
        // 16.0m / 0.83s * 3.6 = 69.397... km/h
        val result = SpeedGunVideoLogic.calculateVideoPitchSpeed(
            distanceMeters = 16.0,
            releaseMs = 600L,
            catchMs = 1430L,
            frameStepMs = 33L
        )
        assertNotNull(result)
        val nonNull = requireNotNull(result)
        assertEquals(830L, nonNull.elapsedMs)
        assertEquals(69.397, nonNull.speedKmh, 0.01)

        // +1コマ (863ms): 16.0 / 0.863 * 3.6 = 66.743... km/h
        val slowBound = requireNotNull(nonNull.slowBoundKmh)
        assertEquals(66.743, slowBound, 0.01)

        // -1コマ (797ms): 16.0 / 0.797 * 3.6 = 72.271... km/h
        val fastBound = requireNotNull(nonNull.fastBoundKmh)
        assertEquals(72.271, fastBound, 0.01)

        assertTrue(slowBound < nonNull.speedKmh)
        assertTrue(nonNull.speedKmh < fastBound)
    }

    @Test
    fun calculateVideoPitchSpeed_nullOrReversedTimes_returnsNull() {
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, null, 1000L))
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, 500L, null))
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, null, null))
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, 1000L, 1000L))
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, 1200L, 1000L))
    }

    @Test
    fun calculateVideoPitchSpeed_invalidDistanceOrOutOfRange_returnsNull() {
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(0.0, 500L, 1000L))
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(-16.0, 500L, 1000L))
        // 2.5s超
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, 0L, 2600L))
        // 25km/h未満 (16.0m / 2.4s * 3.6 = 24.0km/h)
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, 0L, 2400L))
        // 170km/h超 (16.0m / 0.30s * 3.6 = 192.0km/h)
        assertNull(SpeedGunVideoLogic.calculateVideoPitchSpeed(16.0, 0L, 300L))
    }

    @Test
    fun calculateVideoPitchSpeed_boundaryFastBoundOutOfRange_keepsMainSpeedWithNullBound() {
        // 16.0m / 0.350s * 3.6 = 164.57 km/h (valid)
        // -33ms -> 0.317s -> 181.7 km/h (> 170, null)
        // +33ms -> 0.383s -> 150.39 km/h (valid)
        val result = SpeedGunVideoLogic.calculateVideoPitchSpeed(
            distanceMeters = 16.0,
            releaseMs = 100L,
            catchMs = 450L,
            frameStepMs = 33L
        )
        val nonNull = requireNotNull(result)
        assertEquals(164.57, nonNull.speedKmh, 0.05)
        assertNotNull(nonNull.slowBoundKmh)
        assertNull(nonNull.fastBoundKmh)
    }

    @Test
    fun estimateCatchHintMs_clampsWithinDuration() {
        assertEquals(1100L, SpeedGunVideoLogic.estimateCatchHintMs(releaseMs = 600L, durationMs = 2000L))
        assertEquals(2000L, SpeedGunVideoLogic.estimateCatchHintMs(releaseMs = 1800L, durationMs = 2000L))
        assertEquals(1L, SpeedGunVideoLogic.estimateCatchHintMs(releaseMs = 0L, durationMs = 0L))
        assertEquals(0L, SpeedGunVideoLogic.estimateCatchHintMs(releaseMs = -1000L, durationMs = 2000L, offsetMs = 100L))
    }
}
