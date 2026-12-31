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
        assertEquals(15.5, PracticeToolsLogic.parseCustomDistanceMeters("15,5") ?: 0.0, 0.001)
        assertNull(PracticeToolsLogic.parseCustomDistanceMeters("0.5"))
        assertNull(PracticeToolsLogic.parseCustomDistanceMeters("abc"))
        assertNull(PracticeToolsLogic.parseCustomDistanceMeters("100"))
    }

    @Test
    fun migrateLegacyRecordsIfNeeded_mergesWithExistingSummariesAndClearsLegacyArrays() {
        val data = PracticeToolsData(
            speedGunRecords = listOf(
                SpeedGunRecord(id = 0L, playerId = 10L, distanceMeters = 16.001, speedKmh = 95.0, measuredAt = 50L),
                SpeedGunRecord(id = 0L, playerId = 10L, distanceMeters = 16.004, speedKmh = 88.0, measuredAt = 120L)
            ),
            baseRunningRecords = listOf(
                BaseRunningRecord(
                    id = 0L, playerId = 10L, baseLengthMeters = 23.0, baseCount = 1,
                    elapsedMillis = 3600L, speedMps = 6.39, measuredAt = 50L
                )
            ),
            speedGunSummaries = listOf(
                SpeedGunSummary(
                    playerId = 10L, distanceMeters = 16.0,
                    latestAvgKmh = 82.0, latestMaxKmh = 84.0, latestDate = 100L,
                    pbMaxKmh = 84.0, sampleCount = 3
                )
            ),
            baseRunningSummaries = listOf(
                BaseRunningSummary(
                    playerId = 10L, drillType = "23.00m_x1",
                    baseLengthMeters = 23.0, baseCount = 1,
                    latestAvgMillis = 4000L, latestBestMillis = 3900L, latestBestMps = 5.90,
                    latestDate = 100L, pbBestMillis = 3900L, pbBestMps = 5.90, sampleCount = 2
                )
            )
        )
        val migrated = PracticeToolsLogic.migrateLegacyRecordsIfNeeded(data)
        assertTrue(migrated.speedGunRecords.isEmpty())
        assertTrue(migrated.baseRunningRecords.isEmpty())
        assertEquals(1, migrated.speedGunSummaries.size)
        val sSum = migrated.speedGunSummaries.first()
        assertEquals(120L, sSum.latestDate)
        assertEquals(88.0, sSum.latestMaxKmh, 0.01)
        assertEquals(95.0, sSum.pbMaxKmh, 0.01)

        assertEquals(1, migrated.baseRunningSummaries.size)
        val rSum = migrated.baseRunningSummaries.first()
        assertEquals(100L, rSum.latestDate)
        assertEquals(3900L, rSum.latestBestMillis)
        assertEquals(3600L, rSum.pbBestMillis)
    }

    @Test
    fun mergeSummaries_picksNewestLatestValuesAndBestPb() {
        val mergedSpeed = PracticeToolsLogic.mergeSpeedGunSummaries(
            listOf(
                SpeedGunSummary(10L, 16.0, latestAvgKmh = 90.0, latestMaxKmh = 94.0, latestDate = 10L, pbMaxKmh = 94.0, sampleCount = 3),
                SpeedGunSummary(10L, 16.0, latestAvgKmh = 80.0, latestMaxKmh = 82.0, latestDate = 20L, pbMaxKmh = 82.0, sampleCount = 2)
            )
        )
        assertEquals(1, mergedSpeed.size)
        assertEquals(80.0, mergedSpeed.first().latestAvgKmh, 0.01)
        assertEquals(94.0, mergedSpeed.first().pbMaxKmh, 0.01)

        val mergedRun = PracticeToolsLogic.mergeBaseRunningSummaries(
            listOf(
                BaseRunningSummary(10L, "23.00m_x1", 23.0, 1, 3800L, 3700L, 6.2, 10L, 3700L, 6.2, 2),
                BaseRunningSummary(10L, "23.00m_x1", 23.0, 1, 4100L, 4000L, 5.75, 20L, 4000L, 5.75, 2)
            )
        )
        assertEquals(1, mergedRun.size)
        assertEquals(4100L, mergedRun.first().latestAvgMillis)
        assertEquals(3700L, mergedRun.first().pbBestMillis)
    }

    @Test
    fun estimateInitialPitchSpeedKmh_handlesRubberHardAndInvalidInputs() {
        val rubber16 = requireNotNull(
            PracticeToolsLogic.estimateInitialPitchSpeedKmh(80.0, 16.0, isRubberBall = true)
        )
        val hard16 = requireNotNull(
            PracticeToolsLogic.estimateInitialPitchSpeedKmh(80.0, 16.0, isRubberBall = false)
        )
        // 軟式(k=0.0075)は硬式(k=0.006)より空気抵抗が大きく、推定初速が高くなる
        assertTrue(rubber16 > hard16)
        assertTrue(hard16 > 80.0)
        assertEquals(85.0, rubber16, 0.2)
        assertEquals(83.9, hard16, 0.2)

        assertNull(PracticeToolsLogic.estimateInitialPitchSpeedKmh(0.0, 16.0))
        assertNull(PracticeToolsLogic.estimateInitialPitchSpeedKmh(80.0, 0.0))
        assertNull(PracticeToolsLogic.estimateInitialPitchSpeedKmh(Double.NaN, 16.0))
    }

    @Test
    fun pitchSpeedRangeAndTimeoutGuards_filterUnrealisticValues() {
        // 16m / 0.8s = 72 km/h (valid)
        val valid = PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 800_000_000L)
        assertEquals(72.0, requireNotNull(valid), 0.1)

        // 16m / 2.6s -> over 2.5s timeout -> null
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 2_600_000_000L))

        // 16m / 0.25s = 230.4 km/h -> over 170 km/h -> null
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(16.0, 250_000_000L))

        // 10m / 2.0s = 18 km/h -> below 25 km/h -> null
        assertNull(PracticeToolsLogic.calculatePitchSpeedKmh(10.0, 2_000_000_000L))
    }

    @Test
    fun compensateSoundTravelNanos_appliesOnlyWhenPitcherSide() {
        val raw = 700_000_000L
        val catcherSide = PracticeToolsLogic.compensateSoundTravelNanos(raw, 16.0, isPitcherSide = false)
        assertEquals(raw, catcherSide)

        val pitcherSide = PracticeToolsLogic.compensateSoundTravelNanos(raw, 16.0, isPitcherSide = true)
        val expectedTravel = kotlin.math.round((16.0 / 340.0) * 1_000_000_000.0).toLong()
        assertEquals(raw - expectedTravel, pitcherSide)
    }

    @Test
    fun upsertAndEditPersonalBest_tracksPreviousPbAndUsesMedian() {
        val first = PracticeToolsLogic.upsertSpeedGunSummary(
            existing = emptyList(),
            playerId = 1L,
            distanceMeters = 16.0,
            sessionSpeedsKmh = listOf(78.0, 80.0, 82.0),
            measuredAt = 100L
        )
        assertEquals(80.0, first.first().latestAvgKmh, 0.01)
        assertEquals(82.0, first.first().pbMaxKmh, 0.01)
        assertEquals(0.0, first.first().previousPbMaxKmh, 0.01)

        // 外れ値含む新セッション: 中央値は 81.0、PB は 105.0 に更新され旧 PB 82.0 を退避
        val second = PracticeToolsLogic.upsertSpeedGunSummary(
            existing = first,
            playerId = 1L,
            distanceMeters = 16.0,
            sessionSpeedsKmh = listOf(79.0, 81.0, 105.0),
            measuredAt = 200L
        )
        assertEquals(81.0, second.first().latestAvgKmh, 0.01)
        assertEquals(105.0, second.first().pbMaxKmh, 0.01)
        assertEquals(82.0, second.first().previousPbMaxKmh, 0.01)

        // PB のみ 1つ前の値へ復旧（中央値 81.0 と球数 3 は維持）
        val restored = PracticeToolsLogic.updateSpeedGunPersonalBest(
            existing = second,
            playerId = 1L,
            distanceMeters = 16.0,
            newPbMaxKmh = second.first().previousPbMaxKmh,
            clearPreviousPb = true
        )
        assertEquals(82.0, restored.first().pbMaxKmh, 0.01)
        assertEquals(0.0, restored.first().previousPbMaxKmh, 0.01)
        assertEquals(81.0, restored.first().latestAvgKmh, 0.01)
        assertEquals(3, restored.first().sampleCount)

        // クリア
        val cleared = PracticeToolsLogic.updateSpeedGunPersonalBest(
            existing = restored,
            playerId = 1L,
            distanceMeters = 16.0,
            newPbMaxKmh = 0.0,
            clearPreviousPb = true
        )
        assertEquals(0.0, cleared.first().pbMaxKmh, 0.01)
        assertEquals(81.0, cleared.first().latestAvgKmh, 0.01)
    }

    @Test
    fun decibelLevels_remainsEightStages() {
        assertEquals(8, PracticeToolsLogic.decibelLevels.size)
        assertEquals("〜49dB", PracticeToolsLogic.decibelLevels.first().rangeLabel)
        assertEquals("90dB〜", PracticeToolsLogic.decibelLevels.last().rangeLabel)
    }

    @Test
    fun evaluateSustainedDecibelSamples_filtersShortPeaksAndAllowsGrace() {
        // 0.3s の単発叫びは無効
        val shortSpike = listOf(0L to 88, 150L to 90, 300L to 85, 800L to 40)
        assertFalse(PracticeToolsLogic.evaluateSustainedDecibelSamples(shortSpike).isValid)

        // 0.2s の息継ぎ（<= 0.3s グレース）を挟んだ 0.8s 継続は有効
        val sustainedWithBreath = listOf(
            0L to 75,
            200L to 80,
            400L to 45, // 0.2s breath
            600L to 85,
            800L to 80
        )
        val res = PracticeToolsLogic.evaluateSustainedDecibelSamples(sustainedWithBreath)
        assertTrue(res.isValid)
        assertEquals(80, res.sustainedAvgDb)
        assertEquals(0.8, res.sustainedSeconds, 0.05)
    }

    @Test
    fun mergeSpeedGunSummaries_tracksPreviousPbAndInitialEstimate() {
        val merged = PracticeToolsLogic.mergeSpeedGunSummaries(
            listOf(
                SpeedGunSummary(1L, 16.0, latestAvgKmh = 80.0, latestMaxKmh = 82.0, latestDate = 10L, pbMaxKmh = 82.0, sampleCount = 3, isRubberBall = true),
                SpeedGunSummary(1L, 16.0, latestAvgKmh = 85.0, latestMaxKmh = 90.0, latestDate = 20L, pbMaxKmh = 90.0, sampleCount = 3, isRubberBall = false)
            )
        )
        val s = merged.single()
        assertEquals(90.0, s.pbMaxKmh, 0.01)
        assertEquals(82.0, s.previousPbMaxKmh, 0.01)
        assertFalse(s.isRubberBall)
        assertTrue(s.pbInitialEstKmh > 90.0)

        // 意図的に PB を 0.0 へクリアした単一エントリが latestMaxKmh で復活しないこと
        val clearedOnly = PracticeToolsLogic.mergeSpeedGunSummaries(
            listOf(
                SpeedGunSummary(2L, 16.0, latestAvgKmh = 80.0, latestMaxKmh = 82.0, latestDate = 10L, pbMaxKmh = 0.0, sampleCount = 3)
            )
        )
        assertEquals(0.0, clearedOnly.single().pbMaxKmh, 0.01)
        assertEquals(0.0, clearedOnly.single().pbInitialEstKmh, 0.01)
    }

    @Test
    fun upsertSummaries_keepsUpToThreeRecentSessionsAndMedianInitialEstimate() {
        var speedSummaries = emptyList<SpeedGunSummary>()
        speedSummaries = PracticeToolsLogic.upsertSpeedGunSummary(speedSummaries, 1L, 16.0, listOf(70.0, 72.0, 74.0), 100L)
        speedSummaries = PracticeToolsLogic.upsertSpeedGunSummary(speedSummaries, 1L, 16.0, listOf(75.0, 77.0, 79.0), 200L)
        speedSummaries = PracticeToolsLogic.upsertSpeedGunSummary(speedSummaries, 1L, 16.0, listOf(80.0, 82.0, 84.0), 300L)
        speedSummaries = PracticeToolsLogic.upsertSpeedGunSummary(speedSummaries, 1L, 16.0, listOf(85.0, 87.0, 89.0), 400L)

        val latestSpeed = speedSummaries.single()
        assertEquals(3, latestSpeed.recentSessions.size)
        assertEquals(400L, latestSpeed.recentSessions[0].measuredAt)
        assertEquals(listOf(85.0, 87.0, 89.0), latestSpeed.recentSessions[0].speedsKmh)
        assertEquals(300L, latestSpeed.recentSessions[1].measuredAt)
        assertEquals(200L, latestSpeed.recentSessions[2].measuredAt)
        assertTrue(latestSpeed.latestMedianInitialEstKmh > 87.0)
        assertTrue(latestSpeed.latestInitialEstKmh > latestSpeed.latestMedianInitialEstKmh)
        assertTrue(latestSpeed.recentSessions[0].medianInitialEstKmh > 87.0)
        assertTrue(latestSpeed.recentSessions[0].maxInitialEstKmh > 89.0)

        var runSummaries = emptyList<BaseRunningSummary>()
        runSummaries = PracticeToolsLogic.upsertBaseRunningSummary(runSummaries, 1L, 23.0, 1, listOf(4500L, 4400L), 100L)
        runSummaries = PracticeToolsLogic.upsertBaseRunningSummary(runSummaries, 1L, 23.0, 1, listOf(4300L, 4200L), 200L)
        runSummaries = PracticeToolsLogic.upsertBaseRunningSummary(runSummaries, 1L, 23.0, 1, listOf(4100L, 4000L), 300L)
        runSummaries = PracticeToolsLogic.upsertBaseRunningSummary(runSummaries, 1L, 23.0, 1, listOf(3950L, 3900L), 400L)

        val latestRun = runSummaries.single()
        assertEquals(3, latestRun.recentSessions.size)
        assertEquals(400L, latestRun.recentSessions[0].measuredAt)
        assertEquals(listOf(3950L, 3900L), latestRun.recentSessions[0].timesMillis)
        assertEquals(300L, latestRun.recentSessions[1].measuredAt)
        assertEquals(200L, latestRun.recentSessions[2].measuredAt)
    }
}
