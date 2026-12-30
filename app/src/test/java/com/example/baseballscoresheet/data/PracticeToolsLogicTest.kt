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
    fun findPersonalBests_andSessionSummaryUpsert() {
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

        // 選手未設定（playerId <= 0）は保存されない
        val unset = PracticeToolsLogic.upsertSpeedGunSummary(emptyList(), 0L, 16.0, listOf(80.0, 82.0), 100L)
        assertTrue(unset.isEmpty())

        // 1回目セッション保存
        val first = PracticeToolsLogic.upsertSpeedGunSummary(emptyList(), 10L, 16.0, listOf(80.0, 84.0, 88.0), 100L)
        assertEquals(1, first.size)
        assertEquals(84.0, first.first().latestAvgKmh, 0.01)
        assertEquals(88.0, first.first().latestMaxKmh, 0.01)
        assertEquals(88.0, first.first().pbMaxKmh, 0.01)
        assertEquals(3, first.first().sampleCount)

        // 同一 (playerId, distanceMeters) での2回目保存 -> 行数は増えず pbMaxKmh は維持される
        val second = PracticeToolsLogic.upsertSpeedGunSummary(first, 10L, 16.0, listOf(78.0, 82.0), 200L)
        assertEquals(1, second.size)
        assertEquals(80.0, second.first().latestAvgKmh, 0.01)
        assertEquals(82.0, second.first().latestMaxKmh, 0.01)
        assertEquals(88.0, second.first().pbMaxKmh, 0.01)
        assertEquals(2, second.first().sampleCount)

        // 走塁サマリー upsert（タイムが短いほど自己ベスト更新）
        val run1 = PracticeToolsLogic.upsertBaseRunningSummary(emptyList(), 10L, 23.0, 1, listOf(4200L, 4000L), 100L)
        assertEquals(1, run1.size)
        assertEquals(4100L, run1.first().latestAvgMillis)
        assertEquals(4000L, run1.first().pbBestMillis)
        val run2 = PracticeToolsLogic.upsertBaseRunningSummary(run1, 10L, 23.0, 1, listOf(4300L, 3800L), 200L)
        assertEquals(1, run2.size)
        assertEquals(4050L, run2.first().latestAvgMillis)
        assertEquals(3800L, run2.first().pbBestMillis)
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
