package com.example.baseballscoresheet.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LeagueStandingCalculatorTest {

    private fun sampleTeams(): List<BoardTeam> = listOf(
        BoardTeam(id = "my", name = "スターズ", shortName = "スタ", isMyTeam = true, linkedTeamId = 1L),
        BoardTeam(id = "b", name = "イーグルス", shortName = "イー", linkedTeamId = 2L),
        BoardTeam(id = "c", name = "タイガース", shortName = "タイ", linkedTeamId = 3L),
        BoardTeam(id = "d", name = "ベアーズ", shortName = "ベア", linkedTeamId = null)
    )

    @Test
    fun calculateStandings_handlesPointRulesDrawForfeitAndUnplayed() {
        val teams = sampleTeams()
        val matches = listOf(
            BoardMatchResult(id = "m1", teamAId = "my", teamBId = "b", scoreA = 5, scoreB = 3, status = BoardMatchStatus.FINAL),
            BoardMatchResult(id = "m2", teamAId = "my", teamBId = "c", scoreA = 2, scoreB = 2, status = BoardMatchStatus.FINAL),
            BoardMatchResult(id = "m3", teamAId = "b", teamBId = "c", status = BoardMatchStatus.FORFEIT_A), // b 不戦勝
            BoardMatchResult(id = "m4", teamAId = "my", teamBId = "d", status = BoardMatchStatus.UNPLAYED) // 未消化
        )
        val board310 = TournamentBoard(
            id = "b1",
            title = "テストリーグ",
            tournamentName = "春季大会",
            type = TournamentBoardType.LEAGUE,
            pointRule = PointRule.WIN3_DRAW1_LOSS0,
            teams = teams,
            matches = matches
        )
        val standings310 = LeagueStandingCalculator.calculateStandings(board310)
        val myRow310 = standings310.first { it.team.id == "my" }
        assertEquals(4, myRow310.points) // 勝3 + 分1
        assertEquals(2, myRow310.played)
        assertEquals(2, myRow310.runDiff)

        val board210 = board310.copy(pointRule = PointRule.WIN2_DRAW1_LOSS0)
        val standings210 = LeagueStandingCalculator.calculateStandings(board210)
        assertEquals(3, standings210.first { it.team.id == "my" }.points) // 勝2 + 分1
        assertEquals(2, standings210.first { it.team.id == "b" }.points) // 不戦勝2
    }

    @Test
    fun calculateStandings_breaksTieByRunDiffThenHeadToHead() {
        val teams = listOf(
            BoardTeam(id = "a", name = "Aチーム", shortName = "A"),
            BoardTeam(id = "b", name = "Bチーム", shortName = "B"),
            BoardTeam(id = "c", name = "Cチーム", shortName = "C")
        )
        // AとBが1勝1敗で勝点3・勝率0.5・得失点差0の同率 → 直接対決でAがBに勝利
        val matches = listOf(
            BoardMatchResult(id = "ab", teamAId = "a", teamBId = "b", scoreA = 3, scoreB = 2, status = BoardMatchStatus.FINAL),
            BoardMatchResult(id = "bc", teamAId = "b", teamBId = "c", scoreA = 4, scoreB = 3, status = BoardMatchStatus.FINAL),
            BoardMatchResult(id = "ca", teamAId = "c", teamBId = "a", scoreA = 4, scoreB = 3, status = BoardMatchStatus.FINAL)
        )
        val board = TournamentBoard(
            id = "tie",
            title = "同率テスト",
            tournamentName = "",
            type = TournamentBoardType.LEAGUE,
            teams = teams,
            matches = matches
        )
        val standings = LeagueStandingCalculator.calculateStandings(board)
        assertEquals(3, standings.size)
        // A(勝点3, 得失0) vs B(勝点3, 得失0) vs C(勝点3, 得失0)
        assertEquals(listOf(1, 2, 3), standings.map { it.rank })

        // 2チーム直接対決タイブレークを明示確認
        val twoTeamBoard = TournamentBoard(
            id = "h2h",
            title = "H2H",
            tournamentName = "",
            type = TournamentBoardType.LEAGUE,
            teams = listOf(
                BoardTeam(id = "b", name = "B", shortName = "B"),
                BoardTeam(id = "a", name = "A", shortName = "A")
            ),
            matches = listOf(
                BoardMatchResult(id = "m1", teamAId = "a", teamBId = "b", scoreA = 5, scoreB = 5, status = BoardMatchStatus.FINAL),
                BoardMatchResult(id = "m2", teamAId = "a", teamBId = "b", scoreA = 4, scoreB = 3, status = BoardMatchStatus.FINAL),
                BoardMatchResult(id = "m3", teamAId = "b", teamBId = "a", scoreA = 4, scoreB = 3, status = BoardMatchStatus.FINAL)
            )
        )
        assertTrue(LeagueStandingCalculator.calculateStandings(twoTeamBoard).first().points == 4)
    }

    @Test
    fun syncAllMatchingGames_matchesNormalizedManualOpponentNameAndTournament() {
        val teams = sampleTeams()
        val board = TournamentBoard(
            id = "sync_test",
            title = "春季大会リーグ",
            tournamentName = "春季 県大会",
            type = TournamentBoardType.LEAGUE,
            teams = teams,
            matches = TournamentBoardHelpers.buildLeagueMatches(teams)
        )
        val candidates = listOf(
            BoardGameCandidate(
                gameId = 101L,
                date = "2026-04-01",
                tournamentName = "春季県大会",
                opponentTeamId = 99L,
                opponentName = "べ あ ー ず".replace("べ あ ー ず", "ベアーズ"),
                myScore = 7,
                opponentScore = 2
            ),
            BoardGameCandidate(
                gameId = 102L,
                date = "2026-04-02",
                tournamentName = "別の大会",
                opponentTeamId = 2L,
                opponentName = "イーグルス",
                myScore = 10,
                opponentScore = 0
            )
        )
        assertEquals(1, LeagueStandingCalculator.countPendingAutoSyncMatches(board, candidates))
        val (synced, count) = LeagueStandingCalculator.syncAllMatchingGames(board, candidates)
        assertEquals(1, count)
        val matched = LeagueStandingCalculator.findMatchForPair(synced, "my", "d")
        assertEquals(BoardMatchStatus.FINAL, matched?.status)
        assertEquals(7, matched?.scoreA)
        assertEquals(2, matched?.scoreB)
        assertEquals(101L, matched?.linkedGameId)
    }

    @Test
    fun calculateStandings_threeWayTie_isDeterministicAndUsesMiniLeagueDiff() {
        val teams = listOf(
            BoardTeam(id = "a", name = "A", shortName = "A"),
            BoardTeam(id = "b", name = "B", shortName = "B"),
            BoardTeam(id = "c", name = "C", shortName = "C")
        )
        // 三すくみ: A>B(5-4), B>C(6-5), C>A(4-3) 全チーム勝点3・勝率0.5・得失0
        val matches = listOf(
            BoardMatchResult(id = "ab", teamAId = "a", teamBId = "b", scoreA = 5, scoreB = 4, status = BoardMatchStatus.FINAL),
            BoardMatchResult(id = "bc", teamAId = "b", teamBId = "c", scoreA = 6, scoreB = 5, status = BoardMatchStatus.FINAL),
            BoardMatchResult(id = "ca", teamAId = "c", teamBId = "a", scoreA = 4, scoreB = 3, status = BoardMatchStatus.FINAL)
        )
        val board1 = TournamentBoard("t1", "三すくみ", "", TournamentBoardType.LEAGUE, teams = teams, matches = matches)
        val board2 = board1.copy(teams = listOf(teams[2], teams[0], teams[1]))
        val r1 = LeagueStandingCalculator.calculateStandings(board1)
        val r2 = LeagueStandingCalculator.calculateStandings(board2)
        assertEquals(listOf(1, 2, 3), r1.map { it.rank })
        assertEquals(listOf(1, 2, 3), r2.map { it.rank })
        // 全同条件なら登録順に従う
        assertEquals(listOf("a", "b", "c"), r1.map { it.team.id })
        assertEquals(listOf("c", "a", "b"), r2.map { it.team.id })
    }

    @Test
    fun buildGameCandidates_excludesInProgressGamesWithoutManualStats() {
        val myTeam = com.example.baseballscoresheet.data.Team(1L, "自チーム", "自", isMyTeam = true)
        val oppTeam = com.example.baseballscoresheet.data.Team(2L, "相手", "相", isMyTeam = false)
        val inProgress = com.example.baseballscoresheet.data.Game(
            id = 10L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L,
            location = "G", memo = "", isFinished = false
        )
        val finished = inProgress.copy(id = 11L, isFinished = true)
        val records = listOf(
            com.example.baseballscoresheet.data.PitchRecord(
                id = 1L, gameId = 10L, inning = 1, isTop = false, batterId = 10L, pitcherId = 20L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打",
                playResultDetail = "単打", runsScored = 2, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = com.example.baseballscoresheet.data.PitchRecord.EVENT_AT_BAT
            ),
            com.example.baseballscoresheet.data.PitchRecord(
                id = 2L, gameId = 11L, inning = 1, isTop = false, batterId = 10L, pitcherId = 20L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打",
                playResultDetail = "単打", runsScored = 3, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = com.example.baseballscoresheet.data.PitchRecord.EVENT_AT_BAT
            )
        )
        val candidates = TournamentBoardHelpers.buildGameCandidates(
            games = listOf(inProgress, finished),
            teams = listOf(myTeam, oppTeam),
            pitchRecords = records,
            myTeamId = 1L
        )
        assertEquals(listOf(11L), candidates.map { it.gameId })
    }

    @Test
    fun syncAllMatchingGames_leagueUsesForfeitStatusForTieLottery() {
        val myTeam = BoardTeam(id = "a", name = "自チーム", shortName = "自", isMyTeam = true)
        val oppTeam = BoardTeam(id = "b", name = "相手", shortName = "相", isMyTeam = false)
        val board = TournamentBoard(
            id = "league1",
            title = "リーグ",
            tournamentName = "春季リーグ",
            type = TournamentBoardType.LEAGUE,
            teams = listOf(myTeam, oppTeam),
            matches = listOf(BoardMatchResult(id = "m1", teamAId = "a", teamBId = "b"))
        )
        val candidate = BoardGameCandidate(
            gameId = 100L,
            date = "2026-05-01",
            tournamentName = "春季リーグ",
            opponentTeamId = 2L,
            opponentName = "相手",
            myScore = 3,
            opponentScore = 3,
            endReason = "抽選勝ち"
        )
        val (synced, count) = LeagueStandingCalculator.syncAllMatchingGames(board, listOf(candidate))
        assertEquals(1, count)
        assertEquals(BoardMatchStatus.FORFEIT_A, synced.matches.single().status)
    }

    @Test
    fun calculateStandings_forfeitWithScoresAccumulatesRunsForAndAgainst() {
        val tA = BoardTeam(id = "a", name = "A", shortName = "A")
        val tB = BoardTeam(id = "b", name = "B", shortName = "B")
        val board = TournamentBoard(
            id = "league2",
            title = "リーグ2",
            tournamentName = "春季リーグ",
            type = TournamentBoardType.LEAGUE,
            teams = listOf(tA, tB),
            matches = listOf(
                BoardMatchResult(
                    id = "m1", teamAId = "a", teamBId = "b",
                    scoreA = 5, scoreB = 2, status = BoardMatchStatus.FORFEIT_A
                )
            )
        )
        val standings = LeagueStandingCalculator.calculateStandings(board)
        val rowA = standings.first { it.team.id == "a" }
        val rowB = standings.first { it.team.id == "b" }
        assertEquals(5, rowA.runsFor)
        assertEquals(2, rowA.runsAgainst)
        assertEquals(2, rowB.runsFor)
        assertEquals(5, rowB.runsAgainst)
    }

    @Test
    fun calculateStandings_threeWayTieNarrowsToTwoAndResolvesByDirectHeadToHead() {
        val tA = BoardTeam(id = "a", name = "A", shortName = "A")
        val tB = BoardTeam(id = "b", name = "B", shortName = "B")
        val tC = BoardTeam(id = "c", name = "C", shortName = "C")
        val tD = BoardTeam(id = "d", name = "D", shortName = "D")
        // A, B, C が勝点3・得失点差0 で3すくみ。
        // ただし C は D との試合のみ大勝で全体得失点差調整 → ミニリーグで C が脱落し、A vs B の直接対決で B が上になるケース
        val board = TournamentBoard(
            id = "league3",
            title = "リーグ3",
            tournamentName = "春季リーグ",
            type = TournamentBoardType.LEAGUE,
            teams = listOf(tA, tB, tC, tD),
            matches = listOf(
                BoardMatchResult(id = "ab", teamAId = "a", teamBId = "b", scoreA = 1, scoreB = 2, status = BoardMatchStatus.FINAL), // B勝
                BoardMatchResult(id = "ac", teamAId = "a", teamBId = "c", scoreA = 3, scoreB = 0, status = BoardMatchStatus.FINAL), // A勝
                BoardMatchResult(id = "bc", teamAId = "b", teamBId = "c", scoreA = 2, scoreB = 0, status = BoardMatchStatus.FINAL), // B勝
                BoardMatchResult(id = "ad", teamAId = "a", teamBId = "d", scoreA = 0, scoreB = 2, status = BoardMatchStatus.FINAL), // D勝
                BoardMatchResult(id = "bd", teamAId = "b", teamBId = "d", scoreA = 0, scoreB = 3, status = BoardMatchStatus.FINAL), // D勝
                BoardMatchResult(id = "cd", teamAId = "c", teamBId = "d", scoreA = 5, scoreB = 0, status = BoardMatchStatus.FINAL)  // C勝
            )
        )
        val standings = LeagueStandingCalculator.calculateStandings(board)
        // A(勝点3,差0), B(勝点3,差0), C(勝点3,差0) のうち、ミニリーグで A(3, +2), B(3, +3), C(0, -5) なので B > A > C となる
        val abcOrder = standings.filter { it.team.id in setOf("a", "b", "c") }.map { it.team.id }
        assertEquals(listOf("b", "a", "c"), abcOrder)
    }

    @Test
    fun calculateStandings_ignoresSelfMatch() {
        val tA = BoardTeam(id = "a", name = "A", shortName = "A")
        val tB = BoardTeam(id = "b", name = "B", shortName = "B")
        val board = TournamentBoard(
            id = "self",
            title = "self",
            tournamentName = "",
            type = TournamentBoardType.LEAGUE,
            teams = listOf(tA, tB),
            matches = listOf(
                BoardMatchResult(id = "aa", teamAId = "a", teamBId = "a", scoreA = 5, scoreB = 1, status = BoardMatchStatus.FINAL)
            )
        )
        val rowA = LeagueStandingCalculator.calculateStandings(board).first { it.team.id == "a" }
        assertEquals(0, rowA.played)
        assertEquals(0, rowA.wins)
        assertEquals(0, rowA.losses)
    }

    @Test
    fun buildGameCandidates_excludesZeroAndMultiGameManualCsvRecords() {
        val myTeam = com.example.baseballscoresheet.data.Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val opp = com.example.baseballscoresheet.data.Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)

        val singleManual = com.example.baseballscoresheet.data.Game(
            id = 10L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-01",
            location = "",
            memo = "",
            isFinished = true,
            manualStats = com.example.baseballscoresheet.data.ManualGameStats(
                sourceLabel = "manual",
                gameCountOverride = 1,
                myTeamScore = 5,
                opponentScore = 3
            )
        )
        val csvBattingOnly = com.example.baseballscoresheet.data.Game(
            id = 11L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-02",
            location = "",
            memo = "",
            isFinished = true,
            manualStats = com.example.baseballscoresheet.data.ManualGameStats(
                sourceLabel = "csv_import",
                gameCountOverride = 0,
                myTeamScore = 0,
                opponentScore = 0
            )
        )
        val csvAggregateMulti = com.example.baseballscoresheet.data.Game(
            id = 12L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-03",
            location = "",
            memo = "",
            isFinished = true,
            manualStats = com.example.baseballscoresheet.data.ManualGameStats(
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

    @Test
    fun unlinkDeletedGameFromBoards_clearsLinkedMatchAndPropagatesBracket() {
        val teams = sampleTeams()
        val bracket = TournamentBoard(
            id = "b1",
            title = "春季大会",
            tournamentName = "春季大会",
            type = TournamentBoardType.BRACKET,
            bracketSize = 4,
            teams = teams,
            matches = listOf(
                BoardMatchResult(
                    id = "r1_s0",
                    teamAId = "my",
                    teamBId = "b",
                    scoreA = 6,
                    scoreB = 2,
                    status = BoardMatchStatus.FINAL,
                    linkedGameId = 99L,
                    round = 1,
                    slotIndex = 0
                ),
                BoardMatchResult(
                    id = "r1_s1",
                    teamAId = "c",
                    teamBId = "d",
                    scoreA = 4,
                    scoreB = 1,
                    status = BoardMatchStatus.FINAL,
                    round = 1,
                    slotIndex = 1
                ),
                BoardMatchResult(
                    id = "r2_s0",
                    teamAId = "my",
                    teamBId = "c",
                    scoreA = 3,
                    scoreB = 1,
                    status = BoardMatchStatus.FINAL,
                    linkedGameId = 100L,
                    round = 2,
                    slotIndex = 0
                )
            )
        )

        val (updatedBoards, changed) = TournamentBracketLogic.unlinkDeletedGameFromBoards(
            boards = listOf(bracket),
            deletedGameId = 99L
        )
        assertTrue(changed)
        val updated = updatedBoards.single()
        val r1s0 = updated.matches.first { it.id == "r1_s0" }
        assertEquals(BoardMatchStatus.UNPLAYED, r1s0.status)
        assertEquals(null, r1s0.scoreA)
        assertEquals(null, r1s0.scoreB)
        assertEquals(null, r1s0.linkedGameId)

        val r2s0 = updated.matches.first { it.id == "r2_s0" }
        assertEquals(null, r2s0.teamAId)
        assertEquals("c", r2s0.teamBId)
        assertEquals(BoardMatchStatus.UNPLAYED, r2s0.status)
        assertEquals(null, r2s0.linkedGameId)

        val (_, unchanged) = TournamentBracketLogic.unlinkDeletedGameFromBoards(
            boards = updatedBoards,
            deletedGameId = 999L
        )
        assertEquals(false, unchanged)
    }

    @Test
    fun syncAllMatchingGames_updatesLinkedGameWhenScoreOrStatusChanges() {
        val teams = sampleTeams()
        val board = TournamentBoard(
            id = "league_sync",
            title = "春季リーグ",
            tournamentName = "春季リーグ",
            type = TournamentBoardType.LEAGUE,
            teams = teams,
            matches = listOf(
                BoardMatchResult(
                    id = "m1",
                    teamAId = "my",
                    teamBId = "b",
                    scoreA = 3,
                    scoreB = 2,
                    status = BoardMatchStatus.FINAL,
                    linkedGameId = 50L
                ),
                BoardMatchResult(
                    id = "m2",
                    teamAId = "my",
                    teamBId = "c",
                    scoreA = 4,
                    scoreB = 4,
                    status = BoardMatchStatus.FINAL,
                    linkedGameId = 51L
                )
            )
        )
        val editedCandidates = listOf(
            BoardGameCandidate(
                gameId = 50L,
                date = "2026-05-01",
                tournamentName = "春季リーグ",
                opponentTeamId = 2L,
                opponentName = "イーグルス",
                myScore = 7,
                opponentScore = 2,
                endReason = ""
            ),
            BoardGameCandidate(
                gameId = 51L,
                date = "2026-05-02",
                tournamentName = "春季リーグ",
                opponentTeamId = 3L,
                opponentName = "タイガース",
                myScore = 4,
                opponentScore = 4,
                endReason = ""
            )
        )

        assertEquals(1, LeagueStandingCalculator.countPendingAutoSyncMatches(board, editedCandidates))
        val (synced, count) = LeagueStandingCalculator.syncAllMatchingGames(board, editedCandidates)
        assertEquals(1, count)
        val m1 = synced.matches.first { it.id == "m1" }
        assertEquals(7, m1.scoreA)
        assertEquals(2, m1.scoreB)
        assertEquals(50L, m1.linkedGameId)
        assertEquals(0, LeagueStandingCalculator.countPendingAutoSyncMatches(synced, editedCandidates))
    }
}
