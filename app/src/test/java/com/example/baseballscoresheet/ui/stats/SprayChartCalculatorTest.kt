package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SprayChartCalculatorTest {

    private fun battedPlay(
        id: Long,
        batterId: Long = 10L,
        fielder: Int? = 7,
        type: String = "安打",
        detail: String = "単打",
        hitLocation: String? = null
    ) = PitchRecord(
        id = id,
        gameId = 1L,
        inning = 1,
        isTop = true,
        batterId = batterId,
        pitcherId = 99L,
        pitchNumberInAtBat = 2,
        pitchResult = "インプレイ",
        playResultType = type,
        playResultDetail = detail,
        fielderInvolved = fielder,
        runnerStatusBefore = "000",
        runnerStatusAfter = "100",
        eventType = PitchRecord.EVENT_AT_BAT,
        hitLocation = hitLocation
    )

    @Test
    fun emptyRecords_returnsZeroCountsAndNullHitRate() {
        val data = calculateSprayChart(emptyList())
        assertEquals(0, data.totalCount)
        assertEquals(0, data.hitCount)
        assertNull(data.totalHitRatePercent)
        assertTrue(data.points.isEmpty())
    }

    @Test
    fun threeZones_andHitsOnlyFilter_andNormalizedBounds() {
        val records = listOf(
            battedPlay(1, fielder = 7, type = "安打", detail = "単打"),
            battedPlay(2, fielder = 8, type = "アウト", detail = "フライ"),
            battedPlay(3, fielder = 9, type = "安打", detail = "二塁打"),
            battedPlay(4, fielder = 6, type = "アウト", detail = "ゴロ")
        )
        val all = calculateSprayChart(records)
        assertEquals(4, all.totalCount)
        assertEquals(2, all.hitCount)
        assertEquals(50, all.totalHitRatePercent)
        assertEquals(2, all.left.count)
        assertEquals(50, all.left.sharePercent)
        assertEquals(1, all.center.count)
        assertEquals(1, all.right.count)

        assertTrue(all.points.all { it.x in 0f..1f && it.y in 0f..1f })

        val hitsOnly = calculateSprayChart(records, hitsOnly = true)
        assertEquals(2, hitsOnly.totalCount)
        assertEquals(100, hitsOnly.totalHitRatePercent)

        val secondRun = calculateSprayChart(records)
        assertEquals(all.points, secondRun.points)
    }

    @Test
    fun filterScoreGamesForStats_appliesTournamentAndRecentLimit() {
        val games = listOf(
            Game(1L, "2026-04-01", 1L, 2L, "", "", isFinished = true, tournamentName = "春季大会"),
            Game(2L, "2026-04-10", 1L, 2L, "", "", isFinished = true, tournamentName = "春季大会"),
            Game(3L, "2026-04-15", 1L, 2L, "", "", isFinished = true, tournamentName = "夏大会"),
            Game(4L, "2026-04-20", 1L, 2L, "", "", isFinished = false, tournamentName = "春季大会")
        )
        val filtered = filterScoreGamesForStats(
            games = games,
            myTeamId = 1L,
            filter = StatsFilterConfig(
                period = StatsPeriodFilter.ALL,
                tournamentName = "春季大会",
                recentGamesLimit = 1
            )
        )
        assertEquals(listOf(2L), filtered.map { it.id })
    }

    @Test
    fun calculateSprayChart_treatsUnknownHitDetailAsSingleAndSupportsSlashDates() {
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "内野安打",
                fielderInvolved = 6, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT
            )
        )
        val chart = calculateSprayChart(records)
        assertEquals(1, chart.hitCount)
        assertEquals(SprayBallResult.SINGLE, chart.points.single().result)

        val games = listOf(
            Game(1L, "2026/05/01", 1L, 2L, "", "", isFinished = true),
            Game(2L, "2026/07/01", 1L, 2L, "", "", isFinished = true)
        )
        val filtered = filterScoreGamesForStats(
            games = games,
            myTeamId = 1L,
            filter = StatsFilterConfig(
                period = StatsPeriodFilter.CUSTOM,
                customStartDate = "2026-04-01",
                customEndDate = "2026-05-31"
            )
        )
        assertEquals(listOf(1L), filtered.map { it.id })
    }

    @Test
    fun calculateSprayChart_includesFielderTenOnlyForTeeOrTossBall() {
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 10, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT
            )
        )
        assertEquals(0, calculateSprayChart(records).totalCount)
        assertEquals(1, calculateSprayChart(records, isTossBall = true).totalCount)
        val teeChart = calculateSprayChart(records, isTeeBall = true)
        assertEquals(1, teeChart.totalCount)
        // 外野（8番センター）と同じ外野距離でプロットされること
        val centerRec = records.single().copy(fielderInvolved = 8)
        val centerPoint = calculateSprayChart(listOf(centerRec)).points.single()
        val tenPoint = teeChart.points.single()
        assertEquals(centerPoint.y, tenPoint.y, 0.001f)
    }
}
