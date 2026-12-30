package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameFlowAnalyzerTest {

    @Test
    fun calculateWinProbability_scalesWithRemainingInningsAndRe24() {
        val earlyTie = GameFlowAnalyzer.calculateWinProbability(
            inning = 1, isTop = true, outs = 0, runnerStatus = "000",
            myScore = 0, oppScore = 0, myTeamIsHome = true, maxInnings = 6
        )
        val lateLead = GameFlowAnalyzer.calculateWinProbability(
            inning = 6, isTop = true, outs = 2, runnerStatus = "000",
            myScore = 3, oppScore = 1, myTeamIsHome = true, maxInnings = 6
        )
        val loadedThreat = GameFlowAnalyzer.calculateWinProbability(
            inning = 5, isTop = true, outs = 0, runnerStatus = "111",
            myScore = 2, oppScore = 2, myTeamIsHome = true, maxInnings = 6
        )
        assertTrue(earlyTie < 0.5) // 表の攻撃中は相手の期待得点分だけやや不利
        assertTrue("Expected lateLead > 0.75, got $lateLead", lateLead > 0.75)
        assertTrue("Expected loadedThreat < 0.35, got $loadedThreat", loadedThreat < 0.35)
    }

    @Test
    fun analyze_identifiesShadowMvpOnBigDefensiveEscapeAndLocksFinalOutcome() {
        val game = Game(
            id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L,
            location = "A球場", memo = "", isFinished = true, maxInnings = 5
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 2, isTop = true,
                batterId = 10L, pitcherId = 1L, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "空振り三振",
                outsBefore = 2, outsRecorded = 1, runsScored = 0,
                runnerStatusBefore = "111", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 1L, inning = 5, isTop = false,
                batterId = 2L, pitcherId = 20L, pitchNumberInAtBat = 2,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 1, outsRecorded = 0, runsScored = 1,
                runnerStatusBefore = "010", runnerStatusAfter = "100"
            )
        )
        val summary = GameFlowAnalyzer.analyze(game, records, myTeamId = 1L)
        assertEquals(2, summary.points.size)
        assertEquals(1.0, summary.points.last().winProbability, 0.001)
        assertNotNull(summary.shadowMvpPlay)
        assertTrue((summary.shadowMvpPlay?.wpaDelta ?: 0.0) > 0.1)
    }

    @Test
    fun analyze_excludesPickoffSubInningAndSupplementRecords() {
        val game = Game(
            id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L,
            location = "A球場", memo = "", isFinished = false, maxInnings = 5
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 1L, pitchNumberInAtBat = 0,
                pitchResult = "牽制", runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 1L, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", eventType = PitchRecord.EVENT_SUBSTITUTION,
                runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 3L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 1L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0, runsScored = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )
        val summary = GameFlowAnalyzer.analyze(game, records, myTeamId = 1L)
        assertEquals(1, summary.points.size)
        assertEquals(3L, summary.points.first().recordId)
    }

    @Test
    fun analyze_preservesScoringRunnerEventAndUpdatesScores() {
        val game = Game(
            id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L,
            location = "A球場", memo = "", isFinished = false, maxInnings = 5
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 3, isTop = false,
                batterId = 2L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", eventType = PitchRecord.EVENT_RUNNER,
                playResultDetail = "暴投", outsBefore = 1, outsRecorded = 0, runsScored = 1,
                runnerStatusBefore = "001", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 1L, inning = 3, isTop = false,
                batterId = 2L, pitcherId = 20L, pitchNumberInAtBat = 4,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                outsBefore = 1, outsRecorded = 0, runsScored = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )
        val summary = GameFlowAnalyzer.analyze(game, records, myTeamId = 1L)
        assertEquals(2, summary.points.size)
        assertEquals(1, summary.points[0].myScore)
        assertEquals(0, summary.points[0].oppScore)
        assertEquals(1, summary.points[1].myScore)
        assertTrue(summary.points[1].winProbability > 0.5)
    }

    @Test
    fun analyze_includesScoringAndOutPickoffEvents() {
        val game = Game(
            id = 1L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L,
            location = "A球場", memo = "", isFinished = false, maxInnings = 5
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 2, isTop = false,
                batterId = 2L, pitcherId = 20L, pitchNumberInAtBat = 0,
                pitchResult = "牽制", eventType = PitchRecord.EVENT_RUNNER,
                playResultDetail = "けん制悪送球", outsBefore = 1, outsRecorded = 0, runsScored = 1,
                runnerStatusBefore = "001", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 1L, inning = 2, isTop = false,
                batterId = 3L, pitcherId = 20L, pitchNumberInAtBat = 0,
                pitchResult = "牽制", eventType = PitchRecord.EVENT_RUNNER,
                playResultDetail = "牽制死", outsBefore = 1, outsRecorded = 1, runsScored = 0,
                runnerStatusBefore = "100", runnerStatusAfter = "000"
            )
        )
        val summary = GameFlowAnalyzer.analyze(game, records, myTeamId = 1L)
        assertEquals(2, summary.points.size)
        assertEquals(1, summary.points[0].myScore)
    }
}
