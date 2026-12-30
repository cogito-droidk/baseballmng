package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreHealthCheckAnalyzerTest {

    private fun sampleGame() = Game(
        id = 1L,
        date = "2026-05-01",
        homeTeamId = 1L,
        visitorTeamId = 2L,
        location = "市民球場",
        memo = "",
        pitchLimitMax = 5
    )

    @Test
    fun analyze_allClearWithSevenPlayerLineupAndGuestFielder() {
        val game = sampleGame()
        val lineups = (1..7).map { order ->
            GameLineup(1L, order.toLong(), 1L, order, "内野", true)
        } + GameLineup(1L, 99L, 1L, 0, "ライト", true, isDefenseOnly = true, guestDisplayName = "母（助っ人）")
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1L, pitcherId = 50L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )
        val report = ScoreHealthCheckAnalyzer.analyze(game, lineups, records)
        assertTrue(report.isAllClear)
        assertEquals(100, report.healthScorePercent)
    }

    @Test
    fun analyze_detectsPendingMarksAndZeroPitchAtBatsAndSupportsDismiss() {
        val game = sampleGame()
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 2, isTop = false,
                batterId = 5L, pitcherId = 50L, pitchNumberInAtBat = 0,
                pitchResult = "インプレイ", playResultType = "?", playResultDetail = "?",
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
        )
        val report = ScoreHealthCheckAnalyzer.analyze(game, emptyList(), records)
        assertFalse(report.isAllClear)
        assertEquals(1, report.criticalCount)
        assertEquals(1, report.warningCount)
        assertEquals(65, report.healthScorePercent)

        val dismissed = ScoreHealthCheckAnalyzer.analyze(
            game, emptyList(), records, dismissedIds = setOf("pending_marks", "zero_pitch_ab")
        )
        assertTrue(dismissed.isAllClear)
    }

    @Test
    fun analyze_detectsIsPendingFlagEvenWithoutQuestionMarkText() {
        val game = sampleGame()
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 2, isTop = false,
                batterId = 5L, pitcherId = 50L, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                isPending = true
            )
        )
        val report = ScoreHealthCheckAnalyzer.analyze(game, emptyList(), records)
        assertFalse(report.isAllClear)
        assertEquals(1, report.criticalCount)
        assertEquals(75, report.healthScorePercent)
    }

    @Test
    fun analyze_detectsZeroPitchInPlayEvenWhenNotPitchCounted() {
        val game = sampleGame()
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 5L, pitcherId = 50L, pitchNumberInAtBat = 0,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                isPitchCounted = false
            )
        )
        val report = ScoreHealthCheckAnalyzer.analyze(game, emptyList(), records)
        assertEquals(1, report.warningCount)
        assertTrue(report.items.any { it.id == "zero_pitch_ab" })
    }
}
