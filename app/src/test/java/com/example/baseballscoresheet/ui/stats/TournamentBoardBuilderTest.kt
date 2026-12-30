package com.example.baseballscoresheet.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class TournamentBoardBuilderTest {

    @Test
    fun mergeLeagueMatches_preservesBothResultsForDuplicateTeamPairs() {
        val t1 = BoardTeam(id = "a", name = "A", shortName = "A", isMyTeam = true)
        val t2 = BoardTeam(id = "b", name = "B", shortName = "B")
        val initial = TournamentBoard(
            id = "board1",
            title = "リーグ",
            tournamentName = "春季大会",
            type = TournamentBoardType.LEAGUE,
            teams = listOf(t1, t2),
            matches = listOf(
                BoardMatchResult(id = "m1", round = 1, slotIndex = 0, teamAId = "a", teamBId = "b", scoreA = 5, scoreB = 1, status = BoardMatchStatus.FINAL),
                BoardMatchResult(id = "m2", round = 1, slotIndex = 1, teamAId = "a", teamBId = "b", scoreA = 2, scoreB = 3, status = BoardMatchStatus.FINAL)
            )
        )
        val fresh = listOf(
            BoardMatchResult(id = "n1", round = 1, slotIndex = 0, teamAId = "a", teamBId = "b"),
            BoardMatchResult(id = "n2", round = 1, slotIndex = 1, teamAId = "a", teamBId = "b")
        )
        val merged = mergeLeagueMatches(initial, initial, fresh)
        assertEquals(5, merged.matches[0].scoreA)
        assertEquals(1, merged.matches[0].scoreB)
        assertEquals(2, merged.matches[1].scoreA)
        assertEquals(3, merged.matches[1].scoreB)
    }
}
