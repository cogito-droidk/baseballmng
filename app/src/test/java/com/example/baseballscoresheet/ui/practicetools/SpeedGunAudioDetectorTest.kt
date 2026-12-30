package com.example.baseballscoresheet.ui.practicetools

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedGunAudioDetectorTest {

    @Test
    fun readReturningNonPositive_stopsLoopAndCallsFallbackError() = runTest {
        var readCount = 0
        var fallbackCalled = false
        var impactCalled = false

        runImpactMonitorLoop(
            buffer = ShortArray(64),
            startNanos = 0L,
            sensitivity = SpeedGunSoundSensitivity.MEDIUM,
            isStillActive = { true },
            readSamples = {
                readCount++
                -1
            },
            nowNanos = { 1_000_000L },
            onImpactDetected = { impactCalled = true },
            onFallbackError = { fallbackCalled = true }
        )

        assertEquals(1, readCount)
        assertTrue(fallbackCalled)
        assertFalse(impactCalled)
    }

    @Test
    fun readReturningZero_stopsLoopAndCallsFallbackError() = runTest {
        var readCount = 0
        var fallbackCalled = false

        runImpactMonitorLoop(
            buffer = ShortArray(64),
            startNanos = 0L,
            sensitivity = SpeedGunSoundSensitivity.MEDIUM,
            isStillActive = { true },
            readSamples = {
                readCount++
                0
            },
            nowNanos = { 1_000_000L },
            onImpactDetected = {},
            onFallbackError = { fallbackCalled = true }
        )

        assertEquals(1, readCount)
        assertTrue(fallbackCalled)
    }
}
