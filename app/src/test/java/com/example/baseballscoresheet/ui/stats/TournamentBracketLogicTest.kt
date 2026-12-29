package com.example.baseballscoresheet.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TournamentBracketLogicTest {

    private fun makeTeams(count: Int): List<BoardTeam> =
        (1..count).map { i ->
            BoardTeam(id = "t$i", name = "チーム$i", shortName = "T$i", isMyTeam = i == 1)
        }

    @Test
    fun buildInitialBracketMatches_supports4_8_16Sizes() {
        listOf(4 to 3, 8 to 7, 16 to 15).forEach { (size, expectedMatchCount) ->
            val teams = makeTeams(size)
            val matches = TournamentBracketLogic.buildInitialBracketMatches(teams, size)
            assertEquals("Total matches mismatch for size $size", expectedMatchCount, matches.size)
            assertEquals(size / 2, matches.count { it.round == 1 })
            assertEquals(1, matches.count { it.round == TournamentBracketLogic.totalRounds(size) })
        }
    }

    @Test
    fun seedBye_advancesAutomaticallyToNextRound() {
        val teams = makeTeams(3) // 4チーム山で1枠が空き→シード不戦勝
        val initial = TournamentBracketLogic.buildInitialBracketMatches(
            teams = teams,
            bracketSize = 4,
            seedTeamIds = listOf("t1")
        )
        val board = TournamentBracketLogic.propagateBracketResults(
            TournamentBoard(
                id = "b4",
                title = "4チーム杯",
                tournamentName = "",
                type = TournamentBoardType.BRACKET,
                bracketSize = 4,
                teams = teams,
                seedTeamIds = listOf("t1"),
                matches = initial
            )
        )
        val r1s0 = board.matches.first { it.round == 1 && it.slotIndex == 0 }
        assertTrue(r1s0.isSeedBye)
        assertEquals("t1", r1s0.winnerTeamId())

        val finalMatch = board.matches.first { it.round == 2 && it.slotIndex == 0 }
        assertEquals("t1", finalMatch.teamAId)
    }

    @Test
    fun updateAndReset_propagatesWinnerAndClearsDownstreamOnChange() {
        val teams = makeTeams(4)
        val initial = TournamentBracketLogic.buildInitialBracketMatches(teams, 4)
        var board = TournamentBracketLogic.propagateBracketResults(
            TournamentBoard(
                id = "b4_prop",
                title = "準決勝テスト",
                tournamentName = "",
                type = TournamentBoardType.BRACKET,
                bracketSize = 4,
                teams = teams,
                matches = initial
            )
        )

        val sf0 = board.matches.first { it.round == 1 && it.slotIndex == 0 }
        val sf1 = board.matches.first { it.round == 1 && it.slotIndex == 1 }

        // 準決勝2試合を入力 -> 決勝へ自動進出
        board = TournamentBracketLogic.updateMatchAndPropagate(
            board,
            sf0.copy(scoreA = 5, scoreB = 2, status = BoardMatchStatus.FINAL)
        )
        board = TournamentBracketLogic.updateMatchAndPropagate(
            board,
            sf1.copy(scoreA = 1, scoreB = 4, status = BoardMatchStatus.FINAL)
        )
        val finalAfterSf = board.matches.first { it.round == 2 && it.slotIndex == 0 }
        val sf0Winner = sf0.teamAId
        val sf1Winner = sf1.teamBId
        assertEquals(sf0Winner, finalAfterSf.teamAId)
        assertEquals(sf1Winner, finalAfterSf.teamBId)

        // 決勝スコアを登録
        board = TournamentBracketLogic.updateMatchAndPropagate(
            board,
            finalAfterSf.copy(scoreA = 3, scoreB = 1, status = BoardMatchStatus.FINAL)
        )
        assertEquals(BoardMatchStatus.FINAL, board.matches.first { it.round == 2 }.status)

        // 途中結果（準決勝0）を逆転修正 -> 決勝のスコアが自動クリアされる
        board = TournamentBracketLogic.updateMatchAndPropagate(
            board,
            sf0.copy(scoreA = 0, scoreB = 6, status = BoardMatchStatus.FINAL)
        )
        val finalAfterFlip = board.matches.first { it.round == 2 && it.slotIndex == 0 }
        assertEquals(sf0.teamBId, finalAfterFlip.teamAId)
        assertEquals(BoardMatchStatus.UNPLAYED, finalAfterFlip.status)
        assertNull(finalAfterFlip.scoreA)
        assertNull(finalAfterFlip.scoreB)
    }

    @Test
    fun buildInitialBracketMatches_overflowSeedsAreNotDropped() {
        val teams = (1..4).map { BoardTeam(id = "t$it", name = "T$it", shortName = "T$it") }
        val matches = TournamentBracketLogic.buildInitialBracketMatches(
            teams = teams,
            bracketSize = 4,
            seedTeamIds = listOf("t1", "t2", "t3") // 4チーム山組の1回戦は2試合なので t3 が余剰シード
        )
        val placedIds = matches.filter { it.round == 1 }
            .flatMap { listOfNotNull(it.teamAId, it.teamBId) }
            .toSet()
        assertEquals(setOf("t1", "t2", "t3", "t4"), placedIds)
    }

    @Test
    fun normalizeBracketSize_supports2To64Teams() {
        assertEquals(2, TournamentBracketLogic.normalizeBracketSize(2))
        assertEquals(1, TournamentBracketLogic.totalRounds(2))
        assertEquals(32, TournamentBracketLogic.normalizeBracketSize(17))
        assertEquals(5, TournamentBracketLogic.totalRounds(32))
        assertEquals(64, TournamentBracketLogic.normalizeBracketSize(33))
        assertEquals(6, TournamentBracketLogic.totalRounds(64))

        val twoTeams = listOf(
            BoardTeam(id = "a", name = "A", shortName = "A"),
            BoardTeam(id = "b", name = "B", shortName = "B")
        )
        assertEquals(1, TournamentBracketLogic.buildInitialBracketMatches(twoTeams, bracketSize = 2).size)
    }

    @Test
    fun buildInitialBracketMatches_autoExpandsBracketSizeWhenTeamsExceedRequestedSize() {
        val teams = (1..6).map { BoardTeam(id = "t$it", name = "T$it", shortName = "T$it") }
        val matches = TournamentBracketLogic.buildInitialBracketMatches(teams, bracketSize = 4)
        // 4 -> 8 に自動拡張され、1回戦4試合＋準決勝2試合＋決勝1試合 = 7試合
        assertEquals(7, matches.size)
        val assignedIds = matches.filter { it.round == 1 }.flatMap { listOfNotNull(it.teamAId, it.teamBId) }.toSet()
        assertEquals(teams.map { it.id }.toSet(), assignedIds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildInitialBracketMatches_rejectsMoreThan64Teams() {
        val teams = (1..65).map { BoardTeam(id = "t$it", name = "T$it", shortName = "T$it") }
        TournamentBracketLogic.buildInitialBracketMatches(teams, bracketSize = 64)
    }

    @Test
    fun buildInitialBracketMatches_pairsTeamsInListOrder() {
        val teams = makeTeams(4)
        val matches = TournamentBracketLogic.buildInitialBracketMatches(teams, bracketSize = 4)
        val r1 = matches.filter { it.round == 1 }.sortedBy { it.slotIndex }
        assertEquals("t1", r1[0].teamAId)
        assertEquals("t2", r1[0].teamBId)
        assertEquals("t3", r1[1].teamAId)
        assertEquals("t4", r1[1].teamBId)

        val threeTeams = makeTeams(3)
        val withTailSeed = TournamentBracketLogic.buildInitialBracketMatches(
            teams = threeTeams,
            bracketSize = 4,
            seedTeamIds = listOf("t3")
        ).filter { it.round == 1 }.sortedBy { it.slotIndex }
        assertEquals("t1", withTailSeed[0].teamAId)
        assertEquals("t2", withTailSeed[0].teamBId)
        assertEquals("t3", withTailSeed[1].teamAId)
        assertTrue(withTailSeed[1].isSeedBye)
    }

    @Test
    fun buildInitialBracketMatches_fuzzNoGhostMatchesAndAllTeamsReachFinal() {
        val rng = kotlin.random.Random(20261228L)
        var patternCount = 0
        for (teamCount in 2..16) {
            val teams = makeTeams(teamCount)
            val sizes = listOf(4, 8, 16).filter { it >= teamCount }
            for (bracketSize in sizes) {
                repeat(6) {
                    patternCount++
                    val maxSeed = (teamCount / 2).coerceAtLeast(1)
                    val seedCount = rng.nextInt(0, maxSeed + 1)
                    val seeds = teams.shuffled(rng).take(seedCount).map { it.id }
                    val matches = TournamentBracketLogic.buildInitialBracketMatches(
                        teams = teams,
                        bracketSize = bracketSize,
                        seedTeamIds = seeds
                    )
                    val r1 = matches.filter { it.round == 1 }
                    // null vs null のゴースト試合は常に0件
                    val ghostMatches = r1.count { it.teamAId == null && it.teamBId == null }
                    assertEquals(
                        "Ghost match found for teams=$teamCount size=$bracketSize seeds=$seeds",
                        0,
                        ghostMatches
                    )
                    // 全参加チームがちょうど1回ずつ1回戦に配置されている
                    val placed = r1.flatMap { listOfNotNull(it.teamAId, it.teamBId) }
                    assertEquals(teams.map { it.id }.toSet(), placed.toSet())
                    assertEquals(teamCount, placed.size)

                    // ランダムに勝者を決めて決勝まで伝播し、必ず優勝者が確定する
                    val effectiveBracketSize = r1.size * 2
                    var board = TournamentBracketLogic.propagateBracketResults(
                        TournamentBoard(
                            id = "fuzz_${teamCount}_${bracketSize}_$patternCount",
                            title = "Fuzz",
                            tournamentName = "",
                            type = TournamentBoardType.BRACKET,
                            bracketSize = effectiveBracketSize,
                            teams = teams,
                            seedTeamIds = seeds,
                            matches = matches
                        )
                    )
                    val maxRound = TournamentBracketLogic.totalRounds(effectiveBracketSize)
                    for (round in 1..maxRound) {
                        val roundMatches = board.matches.filter { it.round == round }.sortedBy { it.slotIndex }
                        roundMatches.forEach { m ->
                            if (!m.isSeedBye) {
                                assertTrue(
                                    "Round $round slot ${m.slotIndex} missing participant for teams=$teamCount size=$bracketSize",
                                    m.teamAId != null && m.teamBId != null
                                )
                                board = TournamentBracketLogic.updateMatchAndPropagate(
                                    board,
                                    m.copy(
                                        scoreA = 3,
                                        scoreB = 1,
                                        status = BoardMatchStatus.FINAL
                                    )
                                )
                            }
                        }
                    }
                    val finalMatch = board.matches.first { it.round == maxRound }
                    assertTrue(finalMatch.winnerTeamId() != null)
                }
            }
        }
        assertTrue(patternCount >= 100)
    }

    @Test
    fun fuzz_2to32TeamsWithEffectiveBracketSize_neverProducesGhostMatches() {
        val rng = java.util.Random(2026L)
        val requestedSizes = listOf(4, 8, 16, 32)
        var verified = 0
        for (teamCount in 2..32) {
            for (reqSize in requestedSizes) {
                val effectiveSize = TournamentBracketLogic.effectiveBracketSize(teamCount, reqSize)
                val teams = (1..teamCount).map { idx ->
                    BoardTeam(id = "t$idx", name = "チーム$idx", shortName = "T$idx", isMyTeam = idx == 1)
                }
                val maxSeeds = ((effectiveSize - teamCount).coerceAtLeast(0)).coerceAtMost(effectiveSize / 2)
                val seedIds = if (maxSeeds > 0) {
                    teams.shuffled(rng).take(rng.nextInt(maxSeeds + 1)).map { it.id }
                } else {
                    emptyList()
                }
                val initialMatches = TournamentBracketLogic.buildInitialBracketMatches(
                    teams = teams,
                    bracketSize = effectiveSize,
                    seedTeamIds = seedIds
                )
                val rawBoard = TournamentBoard(
                    id = "fuzz_${teamCount}_$reqSize",
                    title = "fuzz",
                    tournamentName = "",
                    type = TournamentBoardType.BRACKET,
                    pointRule = PointRule.WIN3_DRAW1_LOSS0,
                    bracketSize = effectiveSize,
                    teams = teams,
                    seedTeamIds = seedIds,
                    matches = initialMatches,
                    updatedAt = 0L
                )
                val propagated = TournamentBracketLogic.propagateBracketResults(rawBoard)
                val maxRound = TournamentBracketLogic.totalRounds(effectiveSize)
                val r1 = propagated.matches.filter { it.round == 1 }
                r1.forEach { m ->
                    assertTrue(
                        "1回戦ゴースト試合 (null vs null) 検出: teams=$teamCount req=$reqSize eff=$effectiveSize slot=${m.slotIndex}",
                        m.teamAId != null || m.teamBId != null
                    )
                }
                var simBoard = propagated
                for (round in 1..maxRound) {
                    val roundMatches = simBoard.matches.filter { it.round == round }.sortedBy { it.slotIndex }
                    roundMatches.forEach { m ->
                        if (!m.isSeedBye) {
                            assertTrue(
                                "Round $round slot ${m.slotIndex} missing participant for teams=$teamCount req=$reqSize eff=$effectiveSize",
                                m.teamAId != null && m.teamBId != null
                            )
                            simBoard = TournamentBracketLogic.updateMatchAndPropagate(
                                simBoard,
                                m.copy(scoreA = 2, scoreB = 1, status = BoardMatchStatus.FINAL)
                            )
                        }
                    }
                }
                assertTrue(simBoard.matches.first { it.round == maxRound }.winnerTeamId() != null)
                verified++
            }
        }
        assertTrue(verified == 31 * 4)
    }

    @Test
    fun buildInitialBracketMatches_returnsEmptyForEmptyTeams() {
        assertTrue(TournamentBracketLogic.buildInitialBracketMatches(emptyList(), bracketSize = 4).isEmpty())
    }

    @Test
    fun boardMatchResult_checksIsPlayedAndSeedWinnerAndLinkedTeamIdPriority() {
        val finalNullScore = BoardMatchResult(
            id = "m1", teamAId = "a", teamBId = "b",
            scoreA = null, scoreB = null, status = BoardMatchStatus.FINAL
        )
        assertTrue(!finalNullScore.isPlayed)

        val forfeitLottery = BoardMatchResult(
            id = "m2", teamAId = "a", teamBId = "b",
            scoreA = 3, scoreB = 3, status = BoardMatchStatus.FORFEIT_B
        )
        assertTrue(forfeitLottery.isPlayed)
        assertEquals("b", forfeitLottery.winnerTeamId())

        val seedWithBoth = BoardMatchResult(
            id = "m3", teamAId = "a", teamBId = "b",
            scoreA = null, scoreB = null, status = BoardMatchStatus.UNPLAYED, isSeedBye = true
        )
        assertEquals(null, seedWithBoth.winnerTeamId())

        // linkedTeamId がある場合は同名でも別IDを誤マッチしない
        val my = BoardTeam(id = "my", name = "自チーム", shortName = "自", isMyTeam = true)
        val opp = BoardTeam(id = "o", name = "イーグルス", shortName = "イ", linkedTeamId = 10L)
        val candidates = listOf(
            BoardGameCandidate(gameId = 1L, date = "2026-05-01", tournamentName = "杯", opponentTeamId = 99L, opponentName = "イーグルス", myScore = 5, opponentScore = 1),
            BoardGameCandidate(gameId = 2L, date = "2026-05-02", tournamentName = "杯", opponentTeamId = 10L, opponentName = "別表記", myScore = 3, opponentScore = 3, endReason = "抽選勝ち")
        )
        val matched = TournamentBoardHelpers.matchCandidatesForPair("杯", my, opp, candidates)
        assertEquals(listOf(2L), matched.map { it.gameId })
        assertEquals(BoardMatchStatus.FORFEIT_A, TournamentBoardHelpers.resolveBoardMatchStatusForCandidate(matched.single(), aIsMyTeam = true))
    }
}
