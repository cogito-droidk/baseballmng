package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitStatsCalculatorTest {

    private fun pa(
        id: Long,
        gameId: Long = 1L,
        inning: Int = 1,
        isTop: Boolean = true,
        batterId: Long = 10L,
        outsBefore: Int = 0,
        runnersBefore: String = "000",
        type: String = "安打",
        detail: String = "単打",
        runsScored: Int = 0
    ) = PitchRecord(
        id = id,
        gameId = gameId,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = 99L,
        pitchNumberInAtBat = 1,
        pitchResult = "インプレイ",
        playResultType = type,
        playResultDetail = detail,
        outsBefore = outsBefore,
        runsScored = runsScored,
        runnerStatusBefore = runnersBefore,
        runnerStatusAfter = "100",
        eventType = PitchRecord.EVENT_AT_BAT
    )

    @Test
    fun zeroAtBats_formatsAsHyphenWithoutDivisionByZero() {
        val summary = calculateBattingSplits(
            listOf(pa(1, runnersBefore = "000", type = "四死球", detail = "四球"))
        )
        assertEquals(1, summary.basesEmpty.pa)
        assertEquals(0, summary.basesEmpty.ab)
        assertNull(summary.basesEmpty.avg)
        assertEquals("-", summary.basesEmpty.avgText)
        assertEquals("1.000", summary.basesEmpty.obpText)
        assertEquals("-", summary.risp.avgText)
        assertEquals("-", summary.risp.obpText)
    }

    @Test
    fun battingSplits_classifiesRispBasesAndOuts() {
        val records = listOf(
            pa(1, outsBefore = 0, runnersBefore = "000", type = "安打", detail = "単打"),
            pa(2, outsBefore = 1, runnersBefore = "010", type = "安打", detail = "二塁打"),
            pa(3, outsBefore = 2, runnersBefore = "111", type = "アウト", detail = "ゴロ")
        )
        val summary = calculateBattingSplits(records)
        assertEquals(2, summary.risp.ab)
        assertEquals(1, summary.risp.hits)
        assertEquals(".500", summary.risp.avgText)
        assertEquals(1, summary.basesEmpty.hits)
        assertEquals(2, summary.runnersOn.ab)
        assertEquals(1, summary.basesLoaded.ab)
        assertEquals(0, summary.basesLoaded.hits)
        assertEquals(1, summary.zeroOuts.hits)
        assertEquals(1, summary.oneOut.hits)
        assertEquals(0, summary.twoOuts.hits)
    }

    @Test
    fun teamTacticalSplits_computesInningsTwoOutRateLeadoffAndHomeVisitorWinRate() {
        val games = listOf(
            Game(1L, "2026-04-01", homeTeamId = 2L, visitorTeamId = 1L, location = "", memo = ""),
            Game(2L, "2026-04-02", homeTeamId = 1L, visitorTeamId = 2L, location = "", memo = "")
        )
        val records = listOf(
            // Game 1 (my team = 1L is visitor/top): 1st inning leadoff single -> scores 2 runs (1 with 2 outs)
            pa(1, gameId = 1L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "単打", runsScored = 0),
            pa(2, gameId = 1L, inning = 1, isTop = true, outsBefore = 1, type = "安打", detail = "二塁打", runsScored = 1),
            pa(3, gameId = 1L, inning = 1, isTop = true, outsBefore = 2, type = "安打", detail = "単打", runsScored = 1),
            // Opponent scores 1 run in 1st bottom -> my team wins as visitor
            pa(4, gameId = 1L, inning = 1, isTop = false, outsBefore = 0, type = "安打", detail = "本塁打", runsScored = 1),
            // Game 2 (my team = 1L is home/bottom): loses 0-2
            pa(5, gameId = 2L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "本塁打", runsScored = 2),
            pa(6, gameId = 2L, inning = 1, isTop = false, outsBefore = 0, type = "アウト", detail = "三振", runsScored = 0)
        )
        val tactical = calculateTeamTacticalSplits(games, records, myTeamId = 1L)
        assertEquals(2, tactical.totalRunsScored)
        assertEquals(1, tactical.twoOutRuns)
        assertEquals(50, tactical.twoOutRunRatePercent)
        assertEquals(1, tactical.leadoffReachedInnings)
        assertEquals(1, tactical.leadoffScoredInnings)
        assertEquals(100, tactical.leadoffScoreRatePercent)
        assertEquals(1, tactical.inningSplits.size)
        assertEquals(2, tactical.inningSplits[0].runsScored)
        assertEquals(3, tactical.inningSplits[0].runsAllowed)
        assertEquals(100, tactical.visitorWinRatePercent)
        assertEquals(0, tactical.homeWinRatePercent)
    }

    @Test
    fun calculateBattingSplits_excludesEmptyAndShortRunnerStatusFromRunnersOn() {
        val records = listOf(
            pa(1, gameId = 1L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "単打", runnersBefore = ""),
            pa(2, gameId = 1L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "単打", runnersBefore = "00"),
            pa(3, gameId = 1L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "単打", runnersBefore = "100")
        )
        val splits = calculateBattingSplits(records)
        assertEquals(1, splits.runnersOn.pa)
        assertEquals(0, splits.basesEmpty.pa)
    }

    @Test
    fun calculateTeamTacticalSplits_excludesIntrasquadGames() {
        val intrasquad = Game(
            id = 50L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 1L,
            location = "G", memo = "", isFinished = true
        )
        val rec = pa(1, gameId = 50L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "本塁打", runsScored = 3)
        val tactical = calculateTeamTacticalSplits(listOf(intrasquad), listOf(rec), myTeamId = 1L)
        assertEquals(0, tactical.totalRunsScored)
        assertEquals(0, tactical.visitorGames)
        assertEquals(0, tactical.homeGames)
    }

    @Test
    fun calculateTeamTacticalSplits_excludesDrawsFromWinRateAndRecognizesDroppedThirdStrike() {
        val winGame = Game(id = 10L, date = "2026-05-01", homeTeamId = 2L, visitorTeamId = 1L, location = "G", memo = "", isFinished = true)
        val drawGame = Game(id = 11L, date = "2026-05-02", homeTeamId = 2L, visitorTeamId = 1L, location = "G", memo = "", isFinished = true)
        val records = listOf(
            pa(1, gameId = 10L, inning = 1, isTop = true, outsBefore = 0, type = "その他", detail = "振り逃げ", runsScored = 1),
            pa(2, gameId = 10L, inning = 1, isTop = false, outsBefore = 0, type = "アウト", detail = "三振", runsScored = 0),
            pa(3, gameId = 11L, inning = 1, isTop = true, outsBefore = 0, type = "安打", detail = "本塁打", runsScored = 2),
            pa(4, gameId = 11L, inning = 1, isTop = false, outsBefore = 0, type = "安打", detail = "本塁打", runsScored = 2)
        )
        val tactical = calculateTeamTacticalSplits(listOf(winGame, drawGame), records, myTeamId = 1L)
        // 1勝1分 -> 引分除外で勝率 100%
        assertEquals(2, tactical.visitorGames)
        assertEquals(1, tactical.visitorWins)
        assertEquals(100, tactical.visitorWinRatePercent)
        // 振り逃げ先頭出塁もカウントされる
        assertEquals(2, tactical.leadoffReachedInnings)
        assertEquals(2, tactical.leadoffScoredInnings)
    }
}
