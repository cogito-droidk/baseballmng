package com.example.baseballscoresheet.ui.practicetools

import kotlin.math.PI
import kotlin.math.sin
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

    @Test
    fun lowFrequencyWindNoise_attenuatedByHighPassFilter_doesNotTriggerImpact() = runTest {
        val totalFrames = 16
        val maskFrames = 8
        var frameIndex = 0
        var sampleOffset = 0
        var currentNow = 0L
        var impactCalled = false
        var fallbackCalled = false

        runImpactMonitorLoop(
            buffer = ShortArray(FRAME_SIZE),
            startNanos = 0L,
            sensitivity = SpeedGunSoundSensitivity.MEDIUM,
            isStillActive = { frameIndex < totalFrames },
            readSamples = { buf ->
                currentNow = frameIndex * FRAME_NANOS
                if (frameIndex < maskFrames) {
                    buf.fill(0)
                } else {
                    fillSineWave(buf, freqHz = 50.0, amplitude = 3000.0, sampleOffset = sampleOffset)
                }
                sampleOffset += buf.size
                frameIndex++
                buf.size
            },
            nowNanos = { currentNow },
            onImpactDetected = { impactCalled = true },
            onFallbackError = { fallbackCalled = true }
        )

        assertFalse(fallbackCalled)
        assertFalse(impactCalled)
    }

    @Test
    fun sustainedVoiceNoise_rejectedByTransientDecayCheck_doesNotTriggerImpact() = runTest {
        val totalFrames = 16
        val maskFrames = 8
        var frameIndex = 0
        var sampleOffset = 0
        var currentNow = 0L
        var impactCalled = false
        var fallbackCalled = false

        runImpactMonitorLoop(
            buffer = ShortArray(FRAME_SIZE),
            startNanos = 0L,
            sensitivity = SpeedGunSoundSensitivity.MEDIUM,
            isStillActive = { frameIndex < totalFrames },
            readSamples = { buf ->
                currentNow = frameIndex * FRAME_NANOS
                if (frameIndex < maskFrames) {
                    buf.fill(0)
                } else {
                    fillSineWave(buf, freqHz = 400.0, amplitude = 6000.0, sampleOffset = sampleOffset)
                }
                sampleOffset += buf.size
                frameIndex++
                buf.size
            },
            nowNanos = { currentNow },
            onImpactDetected = { impactCalled = true },
            onFallbackError = { fallbackCalled = true }
        )

        assertFalse(fallbackCalled)
        assertFalse(impactCalled)
    }

    @Test
    fun singleImpactSound_detectedWithFirstRisingFrameTimestamp() = runTest {
        val maskFrames = 8
        val totalFrames = 12
        var frameIndex = 0
        var sampleOffset = 0
        var currentNow = 0L
        var detectedNanos: Long? = null
        var fallbackCalled = false

        runImpactMonitorLoop(
            buffer = ShortArray(FRAME_SIZE),
            startNanos = 0L,
            sensitivity = SpeedGunSoundSensitivity.MEDIUM,
            isStillActive = { frameIndex < totalFrames },
            readSamples = { buf ->
                currentNow = frameIndex * FRAME_NANOS
                when (frameIndex) {
                    maskFrames -> fillSineWave(buf, freqHz = 400.0, amplitude = 5000.0, sampleOffset = sampleOffset)
                    maskFrames + 1 -> fillSineWave(
                        buf,
                        freqHz = 400.0,
                        amplitude = 1000.0,
                        sampleOffset = sampleOffset
                    )
                    else -> buf.fill(0)
                }
                sampleOffset += buf.size
                frameIndex++
                buf.size
            },
            nowNanos = { currentNow },
            onImpactDetected = { detectedNanos = it },
            onFallbackError = { fallbackCalled = true }
        )

        assertFalse(fallbackCalled)
        assertEquals(maskFrames * FRAME_NANOS, detectedNanos)
    }

    @Test
    fun boundarySpanningImpact_updatesPeakAndReturnsFirstFrameTimestamp() = runTest {
        val maskFrames = 8
        val totalFrames = 14
        var frameIndex = 0
        var sampleOffset = 0
        var currentNow = 0L
        var detectedNanos: Long? = null
        var fallbackCalled = false

        runImpactMonitorLoop(
            buffer = ShortArray(FRAME_SIZE),
            startNanos = 0L,
            sensitivity = SpeedGunSoundSensitivity.MEDIUM,
            isStillActive = { frameIndex < totalFrames },
            readSamples = { buf ->
                currentNow = frameIndex * FRAME_NANOS
                when (frameIndex) {
                    maskFrames -> fillSineWave(buf, freqHz = 500.0, amplitude = 3000.0, sampleOffset = sampleOffset)
                    maskFrames + 1 -> fillSineWave(
                        buf,
                        freqHz = 500.0,
                        amplitude = 6000.0,
                        sampleOffset = sampleOffset
                    )
                    maskFrames + 2 -> fillSineWave(
                        buf,
                        freqHz = 500.0,
                        amplitude = 1500.0,
                        sampleOffset = sampleOffset
                    )
                    else -> buf.fill(0)
                }
                sampleOffset += buf.size
                frameIndex++
                buf.size
            },
            nowNanos = { currentNow },
            onImpactDetected = { detectedNanos = it },
            onFallbackError = { fallbackCalled = true }
        )

        assertFalse(fallbackCalled)
        assertEquals(maskFrames * FRAME_NANOS, detectedNanos)
    }

    private fun fillSineWave(
        buffer: ShortArray,
        freqHz: Double,
        amplitude: Double,
        sampleOffset: Int,
        sampleRate: Int = SAMPLE_RATE
    ) {
        for (i in buffer.indices) {
            val phase = 2.0 * PI * freqHz * (sampleOffset + i) / sampleRate
            buffer[i] = (amplitude * sin(phase)).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_SIZE = 512
        const val FRAME_NANOS = 32_000_000L
    }
}
