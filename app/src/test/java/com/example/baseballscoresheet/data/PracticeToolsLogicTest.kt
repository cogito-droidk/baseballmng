package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeToolsLogicTest {

    @Test
    fun calculatePitchSpeedKmh_computesExpectedSpeeds() {
        // 16.0m in 0.6s -> 96.0 km/h
        val kmh16 = PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 600_000_000L)
        assertNotNull(kmh16)
        assertEquals(96.0, kmh16 ?: 0.0, 0.01)

        // 18.44m in 0.5s -> 132.768 km/h
        val kmh18 = PracticeToolsLogic.calculatePitchSpeedKmh(18.44, 500_000_000L)
        assertNotNull(kmh18)
        assertEquals(132.768, kmh18 ?: 0.0, 0.01)
    }

    @Test
    fun calculatePitchSpeedKmh_rejectsInvalidInputs() {
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(0.0, 500_000_000L))
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(-14.0, 500_000_000L))
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 0L))
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 10_000_000L)) // too short
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 15_000_000_000L)) // too long
    }

    @Test
    fun calculateBaseRunningMetrics_computesDistanceAndSpeed() {
        val m = PracticeToolsLogic.calculateBaseRunningMetrics(
            baseLengthMeters = 23.0,
            baseCount = 1,
            elapsedMillis = 4000L
        )
        assertNotNull(m)
        assertEquals(23.0, m?.distanceMeters ?: 0.0, 0.001)
        assertEquals(5.75, m?.speedMps ?: 0.0, 0.001)
        assertEquals(20.7, m?.speedKmh ?: 0.0, 0.001)

        val lap = PracticeToolsLogic.calculateBaseRunningMetrics(
            baseLengthMeters = 21.0,
            baseCount = 4,
            elapsedMillis = 16000L
        )
        assertNotNull(lap)
        assertEquals(84.0, lap?.distanceMeters ?: 0.0, 0.001)
        assertEquals(5.25, lap?.speedMps ?: 0.0, 0.001)
    }

    @Test
    fun findPersonalBests_andRunningAbilityBonus() {
        val speedRecords = listOf(
            SpeedGunRecord(id = 1, playerId = 10L, speedKmh = 82.0),
            SpeedGunRecord(id = 2, playerId = 10L, speedKmh = 91.5),
            SpeedGunRecord(id = 3, playerId = 20L, speedKmh = 99.0)
        )
        assertEquals(91.5, PracticeToolsLogic.findSpeedGunPersonalBest(speedRecords, 10L)?.speedKmh ?: 0.0, 0.01)
        assertNull(PracticeToolsLogic.findSpeedGunPersonalBest(speedRecords, 99L))

        val runRecords = listOf(
            BaseRunningRecord(id = 1, playerId = 10L, baseLengthMeters = 23.0, baseCount = 1, elapsedMillis = 4200L, speedMps = 5.476),
            BaseRunningRecord(id = 2, playerId = 10L, baseLengthMeters = 23.0, baseCount = 1, elapsedMillis = 3900L, speedMps = 5.897),
            BaseRunningRecord(id = 3, playerId = 10L, baseLengthMeters = 23.0, baseCount = 2, elapsedMillis = 7800L, speedMps = 5.897)
        )
        assertEquals(3900L, PracticeToolsLogic.findBaseRunningPersonalBest(runRecords, 10L, 23.0, 1)?.elapsedMillis)

        // Bonus only applies when player is enabled
        assertEquals(0, PracticeToolsLogic.computeRunningAbilityBonus(runRecords, emptySet(), 10L))
        val bonus = PracticeToolsLogic.computeRunningAbilityBonus(runRecords, setOf(10L), 10L)
        assertTrue(bonus in 1..10)
    }

    @Test
    fun decibelLevels_coverAllEightRangesAndClippingDetection() {
        assertEquals(8, PracticeToolsLogic.decibelLevels.size)
        assertEquals("図書館・ささやき声", PracticeToolsLogic.resolveDecibelLevel(40).metaphor)
        assertEquals("セミの声・元気なあいさつ", PracticeToolsLogic.resolveDecibelLevel(72).metaphor)
        assertEquals("甲子園アルプス満員レベル！", PracticeToolsLogic.resolveDecibelLevel(95).metaphor)

        val quiet = ShortArray(100) { 0 }
        val quietReading = PracticeToolsLogic.calculateApproxDecibel(quiet, quiet.size)
        assertFalse(quietReading.isClipping)
        assertEquals(30, quietReading.db)

        val clipped = ShortArray(100) { 32000 }
        val clippedReading = PracticeToolsLogic.calculateApproxDecibel(clipped, clipped.size)
        assertTrue(clippedReading.isClipping)
        assertTrue(clippedReading.db >= 90)
    }

    @Test
    fun parseCustomDistanceMeters_validatesBounds() {
        assertEquals(15.5, PracticeToolsLogic.parseCustomDistanceMeters("15.5") ?: 0.0, 0.001)
        assertNull(PracticeToolsLogic.parseCustomDistanceMeters("0.5"))
        assertNull(PracticeToolsLogic.parseCustomDistanceMeters("abc"))
        assertNull(PracticeToolsLogic.parseCustomDistanceMeters("100"))
    }
}
