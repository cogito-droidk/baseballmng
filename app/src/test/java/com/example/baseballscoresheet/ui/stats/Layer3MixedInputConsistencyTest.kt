package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Test

class Layer3MixedInputConsistencyTest {

    @Test
    fun buildGameCandidates_excludesZeroAndMultiGameManualCsvRecords() {
        val myTeam = Team(id = 1L, name = "自チーム", shortName = "自", isMyTeam = true)
        val opp = Team(id = 2L, name = "相手チーム", shortName = "相", isMyTeam = false)

        val singleManual = Game(
            id = 10L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-01",
            isFinished = true,
            manualStats = ManualGameStats(
                sourceLabel = "manual",
                gameCountOverride = 1,
                myTeamScore = 5,
                opponentScore = 3
            )
        )
        val csvBattingOnly = Game(
            id = 11L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-02",
            isFinished = true,
            manualStats = ManualGameStats(
                sourceLabel = "csv_import",
                gameCountOverride = 0,
                myTeamScore = 0,
                opponentScore = 0
            )
        )
        val csvAggregateMulti = Game(
            id = 12L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-03",
            isFinished = true,
            manualStats = ManualGameStats(
                sourceLabel = "csv_import",
                gameCountOverride = 5,
                myTeamScore = 25,
                opponentScore = 15
            )
        )

        val candidates = TournamentBoardHelpers.buildGameCandidates(
            games = listOf(singleManual, csvBattingOnly, csvAggregateMulti),
            pitchRecords = emptyList(),
            teams = listOf(myTeam, opp),
            myTeamId = 1L
        )
        assertEquals(listOf(10L), candidates.map { it.gameId })
        assertEquals(5, candidates.first().myScore)
        assertEquals(3, candidates.first().opponentScore)
    }
}
