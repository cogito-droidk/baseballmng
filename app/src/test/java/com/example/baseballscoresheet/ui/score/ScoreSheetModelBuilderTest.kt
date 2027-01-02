package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ScoreSheetModelBuilder の監査修正（PH境界・タイブレーク非自責/残塁・ファウル落球エラー球数・
 * 通常本塁打方向・リエントリー二重計上防止・重盗グループID分離）のリグレッションテスト。
 */
class ScoreSheetModelBuilderTest {

    private val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)
    private val game = Game(
        id = 900L,
        date = "2026-10-01",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "ScoreSheet監査",
        isFinished = true
    )

    private fun teamPlayers(teamId: Long, offset: Long, count: Int = 10): List<Player> =
        (1..count).map { i ->
            Player(
                id = offset + i,
                teamId = teamId,
                name = "選手${teamId}_$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }

    private fun starterLineups(teamId: Long, players: List<Player>): List<GameLineup> {
        val pos = listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        return players.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, teamId, idx + 1, pos[idx], isStarter = true)
        }
    }

    private fun atBat(
        id: Long,
        inning: Int,
        battingOrder: Int,
        batterId: Long,
        pitcherId: Long = 2001L,
        playResultType: String,
        playResultDetail: String,
        fielderInvolved: Int? = null,
        battedBallType: String? = null,
        runsScored: Int = 0,
        rbi: Int = 0,
        runnerMovements: List<RunnerMovement> = emptyList(),
        isTop: Boolean = true
    ) = PitchRecord(
        id = id,
        gameId = game.id,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = pitcherId,
        pitchNumberInAtBat = 1,
        pitchResult = "インプレイ",
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = fielderInvolved,
        battedBallType = battedBallType,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        runsScored = runsScored,
        rbi = rbi,
        battingOrder = battingOrder,
        eventType = PitchRecord.EVENT_AT_BAT,
        isPitchCounted = true,
        runnerMovements = runnerMovements
    )

    // 1a. 代打選手が3打席立った場合、初回のみ isSubstitutionBoundary == true / battingSubLabel == "PH"、2打席目以降は false / null
    @Test
    fun pinchHitter_threeAtBats_onlyFirstHasBoundaryAndLabel() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 10)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val starter = vPlayers[0]
        val ph = vPlayers[9]

        val records = listOf(
            // 1回表: 先発が打席完了
            atBat(1L, 1, 1, starter.id, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 6),
            // 2回表: 代打交代 → 初回PH打席
            PitchRecord(
                id = 2L, gameId = game.id, inning = 2, isTop = true,
                batterId = starter.id, pitcherId = 2001L, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代打",
                subNewPlayerId = ph.id, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            atBat(3L, 2, 1, ph.id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 7),
            // 3回表: 同じ代打選手の2打席目
            atBat(4L, 3, 1, ph.id, playResultType = "アウト", playResultDetail = "フライ", fielderInvolved = 8),
            // 4回表: 同じ代打選手の3打席目
            atBat(5L, 4, 1, ph.id, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 9)
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val order1Cells = model.cells.values
            .filter { it.battingOrder == 1 }
            .sortedBy { it.column }
        assertEquals(4, order1Cells.size)

        // 0: 先発
        assertFalse(order1Cells[0].isSubstitutionBoundary)
        assertNull(order1Cells[0].battingSubLabel)
        // 1: PH初回
        assertTrue(order1Cells[1].isSubstitutionBoundary)
        assertEquals("PH", order1Cells[1].battingSubLabel)
        // 2: PH2打席目
        assertFalse(order1Cells[2].isSubstitutionBoundary)
        assertNull(order1Cells[2].battingSubLabel)
        // 3: PH3打席目
        assertFalse(order1Cells[3].isSubstitutionBoundary)
        assertNull(order1Cells[3].battingSubLabel)
    }

    // 1b. 先発が1度も打席に立たずに代打が出た場合でも、初回に PH が付くこと
    @Test
    fun pinchHitter_whenStarterNeverBatted_firstAtBatHasPhLabel() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 10)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val starter = vPlayers[0]
        val ph = vPlayers[9]

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = starter.id, pitcherId = 2001L, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代打",
                subNewPlayerId = ph.id, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            atBat(2L, 1, 1, ph.id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8),
            atBat(3L, 2, 1, ph.id, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 4)
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val order1Cells = model.cells.values
            .filter { it.battingOrder == 1 }
            .sortedBy { it.column }
        assertEquals(2, order1Cells.size)
        assertTrue(order1Cells[0].isSubstitutionBoundary)
        assertEquals("PH", order1Cells[0].battingSubLabel)
        assertFalse(order1Cells[1].isSubstitutionBoundary)
        assertNull(order1Cells[1].battingSubLabel)
    }

    // 2. タイブレーク配置走者が後続単打で生還した場合は scored == true && isEarnedRun == false、
    //    未打席タイブレーク走者が残塁になった場合は該当打順の leftOnBase >= 1
    @Test
    fun tiebreakRunners_scoredIsUnearned_andUnbattedLobIsCounted() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)

        val tb2ndRunner = vPlayers[7] // 8番打者（未打席で2塁配置 → 単打で生還）
        val tb1stRunner = vPlayers[8] // 9番打者（未打席で1塁配置 → そのまま残塁）
        val batter1 = vPlayers[0]

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 8, isTop = true,
                batterId = batter1.id, pitcherId = 2001L, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultDetail = "タイブレーク配置",
                runnerStatusBefore = "000", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerMovements = listOf(
                    RunnerMovement(playerId = tb2ndRunner.id, fromBase = 0, toBase = 2),
                    RunnerMovement(playerId = tb1stRunner.id, fromBase = 0, toBase = 1)
                )
            ),
            atBat(
                id = 2L, inning = 8, battingOrder = 1, batterId = batter1.id,
                playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8,
                runsScored = 1, rbi = 1,
                runnerMovements = listOf(
                    RunnerMovement(playerId = tb2ndRunner.id, fromBase = 2, toBase = 4, cause = "(1)"),
                    RunnerMovement(playerId = tb1stRunner.id, fromBase = 1, toBase = 2, cause = "(1)"),
                    RunnerMovement(playerId = batter1.id, fromBase = 0, toBase = 1)
                )
            )
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val scoredTbCell = model.cells[7 to 8]
        assertNotNull(scoredTbCell)
        assertTrue(scoredTbCell!!.scored)
        assertFalse(scoredTbCell.isEarnedRun)

        val lobTbCell = model.cells[7 to 9]
        assertNotNull(lobTbCell)
        assertTrue(lobTbCell!!.isLeftOnBase)
        assertFalse(lobTbCell.isEarnedRun)

        val order9Row = model.rows.first { it.battingOrder == 9 }
        assertEquals(0, order9Row.stats.plateAppearances)
        assertTrue(order9Row.stats.leftOnBase >= 1)
    }

    // 3. ファウル落球エラー後に三振した場合、pitchSymbols.size と打席投球数・cumulativePitchCount が一致すること
    @Test
    fun foulDropError_thenStrikeout_pitchSymbolsMatchCumulativePitchCount() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val batter = vPlayers[0]

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = batter.id, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = batter.id, pitcherId = 2001L, pitchNumberInAtBat = 2,
                pitchResult = "ファウル", playResultDetail = "ファウル落球エラー",
                errorFielder = 3, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = batter.id, pitcherId = 2001L, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = batter.id, pitcherId = 2001L, pitchNumberInAtBat = 4,
                pitchResult = "ストライク", playResultDetail = "空振り三振", battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            )
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val cell = model.cells[0 to 1]
        assertNotNull(cell)
        assertEquals(4, cell!!.pitchSymbols.size)
        assertEquals(4, cell.cumulativePitchCount)
    }

    // 4. 通常本塁打（レフト方向 fielderInvolved = 7）で dest1Cause に方向（7）が含まれること
    @Test
    fun regularHomeRun_includesDirectionInDest1Cause() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val batter = vPlayers[0]

        val records = listOf(
            atBat(
                id = 1L, inning = 1, battingOrder = 1, batterId = batter.id,
                playResultType = "安打", playResultDetail = "本塁打",
                fielderInvolved = 7, battedBallType = "フライ",
                runsScored = 1, rbi = 1
            )
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val cell = model.cells[0 to 1]
        assertNotNull(cell)
        assertEquals(4, cell!!.hitBases)
        assertFalse(cell.isRunningHomeRun)
        assertTrue(
            "Expected dest1Cause to contain '7', but was '${cell.dest1Cause}'",
            cell.dest1Cause?.contains("7") == true
        )
    }

    // 5. リエントリーで別打順に出た選手がいても、右端チーム合計が二重計上されないこと
    @Test
    fun reentryInDifferentOrder_doesNotDoubleCountTeamTotals() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val reusedPlayer = vPlayers[0]

        val records = listOf(
            atBat(1L, 1, 1, reusedPlayer.id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 7),
            // 同一選手がリエントリー等で5番打順にも出場してヒットを打ったケース
            atBat(2L, 2, 5, reusedPlayer.id, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 9)
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        assertEquals(model.visitorTeamStats.atBats, model.rows.sumOf { it.stats.atBats })
        assertEquals(model.visitorTeamStats.hits, model.rows.sumOf { it.stats.hits })
        assertEquals(2, model.rows.sumOf { it.stats.plateAppearances })
        assertEquals(2, model.rows.sumOf { it.stats.hits })
        assertEquals(1, model.rows.first { it.battingOrder == 1 }.stats.hits)
        assertEquals(1, model.rows.first { it.battingOrder == 5 }.stats.hits)
    }

    // 6. 同列で別々の重盗（1・2番と3・4番）が発生した場合、doubleStealGroupId が異なる値になり誤結合しないこと
    @Test
    fun multipleDoubleStealsInSameColumn_haveDistinctGroupIds() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)

        val p1 = vPlayers[0]
        val p2 = vPlayers[1]
        val p3 = vPlayers[2]
        val p4 = vPlayers[3]

        val records = listOf(
            // 1番・2番が出塁
            atBat(1L, 1, 1, p1.id, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 8,
                runnerMovements = listOf(RunnerMovement(p1.id, 0, 2))),
            atBat(2L, 1, 2, p2.id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 7,
                runnerMovements = listOf(RunnerMovement(p2.id, 0, 1))),
            // 1つ目の重盗（1番: 2->3, 2番: 1->2）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = p3.id, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultDetail = "重盗", battingOrder = 3,
                runnerStatusBefore = "110", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerMovements = listOf(
                    RunnerMovement(p1.id, 2, 3, cause = "DS"),
                    RunnerMovement(p2.id, 1, 2, cause = "DS")
                )
            ),
            // 1番・2番が生還後、3番・4番が出塁
            atBat(4L, 1, 3, p3.id, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 9,
                runsScored = 2, rbi = 2,
                runnerMovements = listOf(
                    RunnerMovement(p1.id, 3, 4, cause = "(3)"),
                    RunnerMovement(p2.id, 2, 4, cause = "(3)"),
                    RunnerMovement(p3.id, 0, 2)
                )),
            atBat(5L, 1, 4, p4.id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8,
                runnerMovements = listOf(RunnerMovement(p4.id, 0, 1))),
            // 2つ目の重盗（3番: 2->3, 4番: 1->2）
            PitchRecord(
                id = 6L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[4].id, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultDetail = "重盗", battingOrder = 5,
                runnerStatusBefore = "110", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerMovements = listOf(
                    RunnerMovement(p3.id, 2, 3, cause = "DS"),
                    RunnerMovement(p4.id, 1, 2, cause = "DS")
                )
            )
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val c1 = model.cells[0 to 1]!!
        val c2 = model.cells[0 to 2]!!
        val c3 = model.cells[0 to 3]!!
        val c4 = model.cells[0 to 4]!!

        assertTrue(c1.isDoubleStealPart && c2.isDoubleStealPart)
        assertTrue(c3.isDoubleStealPart && c4.isDoubleStealPart)
        assertNotNull(c1.doubleStealGroupId)
        assertNotNull(c3.doubleStealGroupId)
        assertEquals(c1.doubleStealGroupId, c2.doubleStealGroupId)
        assertEquals(c3.doubleStealGroupId, c4.doubleStealGroupId)
        assertNotEquals(c1.doubleStealGroupId, c3.doubleStealGroupId)
    }

    @Test
    fun overCountContinue_keepsAllPitchSymbolsForFiveBallWalkAndFourStrikeout() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L)
        val hPlayers = teamPlayers(homeTeam.id, 2000L)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val p1 = vPlayers[0].id
        val p2 = vPlayers[1].id
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番: 5ボール四球
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = p1, pitcherId = pitcherId, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = true, batterId = p1, pitcherId = pitcherId, pitchNumberInAtBat = 2, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = true, batterId = p1, pitcherId = pitcherId, pitchNumberInAtBat = 3, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 4L, gameId = game.id, inning = 1, isTop = true, batterId = p1, pitcherId = pitcherId, pitchNumberInAtBat = 4, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1, isOverCountContinue = true),
            PitchRecord(id = 5L, gameId = game.id, inning = 1, isTop = true, batterId = p1, pitcherId = pitcherId, pitchNumberInAtBat = 5, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球", runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1, runnerMovements = listOf(RunnerMovement(p1, 0, 1, cause = "BB"))),
            // 2番: 4ストライク三振
            PitchRecord(id = 6L, gameId = game.id, inning = 1, isTop = true, batterId = p2, pitcherId = pitcherId, pitchNumberInAtBat = 1, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            PitchRecord(id = 7L, gameId = game.id, inning = 1, isTop = true, batterId = p2, pitcherId = pitcherId, pitchNumberInAtBat = 2, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            PitchRecord(id = 8L, gameId = game.id, inning = 1, isTop = true, batterId = p2, pitcherId = pitcherId, pitchNumberInAtBat = 3, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2, isOverCountContinue = true),
            PitchRecord(id = 9L, gameId = game.id, inning = 1, isTop = true, batterId = p2, pitcherId = pitcherId, pitchNumberInAtBat = 4, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2, pitchSubType = PitchRecord.PITCH_SUB_SWING, runnerMovements = listOf(RunnerMovement(p2, 0, 0, isOut = true, outCount = 1, cause = "K")))
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val c1 = model.cells[0 to 1]!!
        val c2 = model.cells[0 to 2]!!
        assertEquals(5, c1.pitchSymbols.size)
        assertEquals(4, c2.pitchSymbols.size)
        assertTrue(c1.dest1IsWalk)
        assertTrue(c2.isOut)
    }

    @Test
    fun intentionalWalkEventPitch_doesNotAddBallSymbol() {
        val game = Game(id = 99L, date = "2026-09-20", homeTeamId = 2L, visitorTeamId = 1L, location = "G", memo = "")
        val visitorTeam = Team(id = 1L, name = "先攻", abbreviation = "先", isMyTeam = true)
        val homeTeam = Team(id = 2L, name = "後攻", abbreviation = "後", isMyTeam = false)
        val p1 = Player(id = 11L, teamId = 1L, name = "打者1", kana = "", defaultUniformNumber = 1, throwBat = "右右")
        val pitcher = Player(id = 21L, teamId = 2L, name = "投手1", kana = "", defaultUniformNumber = 1, throwBat = "右右")
        val lineups = listOf(
            GameLineup(gameId = game.id, teamId = 1L, playerId = p1.id, battingOrder = 1, position = "センター", isStarter = true),
            GameLineup(gameId = game.id, teamId = 2L, playerId = pitcher.id, battingOrder = 1, position = "ピッチャー", isStarter = true)
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = p1.id, pitcherId = pitcher.id,
                pitchNumberInAtBat = 1, pitchResult = "ボール", playResultType = "四死球",
                playResultDetail = "申告敬遠", runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1, isPitchCounted = false
            )
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = listOf(p1, pitcher), pitchRecords = records
        )
        val cell = model.cells[0 to 1]!!
        assertTrue(cell.pitchSymbols.isEmpty())
    }

    @Test
    fun computeFieldingByOrder_supportsPositionTenInTossBall() {
        val homeLineups = listOf(
            GameLineup(gameId = game.id, teamId = homeTeam.id, playerId = 2010L, battingOrder = 10, position = "中セン", isStarter = true)
        )
        val outAtTen = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
            fielderInvolved = 10, playSequence = "10", runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(1001L, 0, 0, isOut = true, outCount = 1))
        )
        val fieldingRegular = ScoreSheetModelBuilder.computeFieldingByOrder(
            records = listOf(outAtTen),
            lineups = homeLineups,
            isTossBall = false
        )
        val fieldingToss = ScoreSheetModelBuilder.computeFieldingByOrder(
            records = listOf(outAtTen),
            lineups = homeLineups,
            isTossBall = true
        )
        assertEquals(0, fieldingRegular[10]?.putOuts ?: 0)
        assertEquals(1, fieldingToss[10]?.putOuts ?: 0)
    }

    @Test
    fun computeFieldingByOrder_prefersLongerCenterFieldTokenOverTen() {
        val homeLineups = listOf(
            GameLineup(gameId = game.id, teamId = homeTeam.id, playerId = 2007L, battingOrder = 7, position = "レフト", isStarter = true),
            GameLineup(gameId = game.id, teamId = homeTeam.id, playerId = 2008L, battingOrder = 8, position = "センター", isStarter = true)
        )
        val subRecord = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = 2007L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "選手交代", playResultDetail = "守備変更",
            memo = "レフト→中堅手交代",
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_SUBSTITUTION
        )
        val outAtCenter = PitchRecord(
            id = 2L, gameId = game.id, inning = 2, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
            fielderInvolved = 8, playSequence = "8", runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(1001L, 0, 0, isOut = true, outCount = 1))
        )
        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(
            records = listOf(subRecord, outAtCenter),
            lineups = homeLineups,
            isTossBall = true
        )
        assertEquals(1, fielding[7]?.putOuts ?: 0)
    }

    @Test
    fun computeFieldingByOrder_doesNotMisreadCaptainAsCatcherToken() {
        val homeLineups = listOf(
            GameLineup(gameId = game.id, teamId = homeTeam.id, playerId = 2002L, battingOrder = 2, position = "キャッチャー", isStarter = true),
            GameLineup(gameId = game.id, teamId = homeTeam.id, playerId = 2003L, battingOrder = 3, position = "ファースト", isStarter = true)
        )
        val subRecord = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = 2003L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "選手交代", playResultDetail = "守備変更",
            memo = "CAPTAIN→3",
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_SUBSTITUTION
        )
        val outAtThree = PitchRecord(
            id = 2L, gameId = game.id, inning = 2, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            fielderInvolved = 3, playSequence = "3", runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(1001L, 0, 0, isOut = true, outCount = 1))
        )
        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(
            records = listOf(subRecord, outAtThree),
            lineups = homeLineups
        )
        assertEquals(1, fielding[3]?.putOuts ?: 0)
        assertEquals(0, fielding[2]?.putOuts ?: 0)
    }

    @Test
    fun legacyRunnerOut_countsPutoutAndAssist_inFieldingByOrder() {
        val game = Game(
            id = 99L, date = "2026-06-01", homeTeamId = 2L, visitorTeamId = 1L,
            location = "A", memo = ""
        )
        val homeLineups = listOf(
            GameLineup(game.id, 2002L, 2L, 2, "キャッチャー", true),
            GameLineup(game.id, 2006L, 2L, 6, "ショート", true)
        )
        val legacyCaughtStealing = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "盗塁死",
            playSequence = "2-6", outsBefore = 0, outsRecorded = 1,
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = emptyList()
        )
        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(
            records = listOf(legacyCaughtStealing),
            lineups = homeLineups
        )
        assertEquals(1, fielding[2]?.assists ?: 0)
        assertEquals(1, fielding[6]?.putOuts ?: 0)
    }

    @Test
    fun buildScoreSheetModel_separatesWalksAndHbpStats() {
        val game = Game(
            id = 100L, date = "2026-06-01", homeTeamId = 2L, visitorTeamId = 1L,
            location = "A", memo = ""
        )
        val vTeam = Team(1L, "先攻", "先", true)
        val hTeam = Team(2L, "後攻", "後", false)
        val lineups = listOf(
            GameLineup(game.id, 1001L, 1L, 1, "センター", true),
            GameLineup(game.id, 1002L, 1L, 2, "ショート", true),
            GameLineup(game.id, 2001L, 2L, 1, "ピッチャー", true)
        )
        val players = listOf(
            Player(1001L, 1L, "打1", "", 1, "右投右打", "センター"),
            Player(1002L, 1L, "打2", "", 2, "右投右打", "ショート"),
            Player(2001L, 2L, "投1", "", 1, "右投右打", "ピッチャー")
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 4,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = 1002L, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "死球",
                runnerStatusBefore = "100", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2
            )
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam, homeTeam = hTeam,
            lineups = lineups, allPlayers = players, pitchRecords = records
        )
        assertEquals(1, model.rows[0].stats.walks)
        assertEquals(0, model.rows[0].stats.hbp)
        assertEquals(0, model.rows[1].stats.walks)
        assertEquals(1, model.rows[1].stats.hbp)
    }

    @Test
    fun secondInningCleanHomeRun_afterFirstInningThreeOuts_isEarnedRun() {
        val game = Game(
            id = 101L, date = "2026-06-01", homeTeamId = 2L, visitorTeamId = 1L,
            location = "A", memo = ""
        )
        val vTeam = Team(1L, "先攻", "先", true)
        val hTeam = Team(2L, "後攻", "後", false)
        val lineups = listOf(
            GameLineup(game.id, 1001L, 1L, 1, "センター", true),
            GameLineup(game.id, 2001L, 2L, 1, "ピッチャー", true)
        )
        val players = listOf(
            Player(1001L, 1L, "打1", "", 1, "右投右打", "センター"),
            Player(2001L, 2L, "投1", "", 1, "右投右打", "ピッチャー")
        )
        val records = listOf(
            // 1回表 3アウト（三重殺で仮想アウト3にする）
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                outsBefore = 0, outsRecorded = 3,
                runnerStatusBefore = "110", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(
                    RunnerMovement(1001L, 0, 0, isOut = true, outCount = 1),
                    RunnerMovement(1002L, 1, 0, isOut = true, outCount = 2),
                    RunnerMovement(1003L, 2, 0, isOut = true, outCount = 3)
                )
            ),
            // 2回表 クリーンな本塁打 → 自責点（isEarnedRun = true）
            PitchRecord(
                id = 2L, gameId = game.id, inning = 2, isTop = true,
                batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(1001L, 0, 4, isOut = false))
            )
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam, homeTeam = hTeam,
            lineups = lineups, allPlayers = players, pitchRecords = records
        )
        val hrCell = model.cells.values.first { it.inning == 2 && it.battingOrder == 1 }
        assertTrue(hrCell.scored)
        assertTrue(hrCell.isEarnedRun)
    }

    @Test
    fun resolveDefensePositionNumber_mapsChukenToEight() {
        assertEquals(8, ScoreSheetFieldingBuilder.resolveDefensePositionNumber("中堅"))
        assertEquals(10, ScoreSheetFieldingBuilder.resolveDefensePositionNumber("中セン"))
    }

    @Test
    fun neutralizedAfterThirdOut_isExcludedFromScoreSheetCells() {
        val game = Game(
            id = 102L, date = "2026-06-02", homeTeamId = 2L, visitorTeamId = 1L,
            location = "A", memo = ""
        )
        val vTeam = Team(1L, "先攻", "先", true)
        val hTeam = Team(2L, "後攻", "後", false)
        val lineups = listOf(
            GameLineup(game.id, 1001L, 1L, 1, "センター", true),
            GameLineup(game.id, 1002L, 1L, 2, "レフト", true),
            GameLineup(game.id, 2001L, 2L, 1, "ピッチャー", true)
        )
        val players = listOf(
            Player(1001L, 1L, "打1", "", 1, "右投右打", "センター"),
            Player(1002L, 1L, "打2", "", 2, "右投右打", "レフト"),
            Player(2001L, 2L, "投1", "", 1, "右投右打", "ピッチャー")
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                outsBefore = 0, outsRecorded = 3,
                runnerStatusBefore = "110", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1
            ),
            // 3アウト後に無効化されたレコード（playResultType/Detail=null, outsBefore=3, outsRecorded=0）
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = 1002L, pitcherId = 2001L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", playResultType = null, playResultDetail = null,
                outsBefore = 3, outsRecorded = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                isPitchCounted = true,
                runnerMovements = emptyList()
            )
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam, homeTeam = hTeam,
            lineups = lineups, allPlayers = players, pitchRecords = records
        )
        val cellForNeutralized = model.cells.values.firstOrNull { it.inning == 1 && it.battingOrder == 2 }
        assertTrue(cellForNeutralized == null || cellForNeutralized.pitchSymbols.isEmpty())
    }

    @Test
    fun mixedEarnedAndUnearnedInSamePlay_setsPerRunnerFlag() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val records = listOf(
            // 1番: 二塁打（自責走者）
            atBat(1L, 1, 1, vPlayers[0].id, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 7,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 2))),
            // 2番: 単打（自責走者）
            atBat(2L, 1, 2, vPlayers[1].id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 2, 3), RunnerMovement(vPlayers[1].id, 0, 1))),
            // 3番: 二塁打で2得点（1番はPB非自責、2番は正規自責）
            atBat(3L, 1, 3, vPlayers[2].id, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 9,
                runsScored = 2, rbi = 1,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4, cause = "PB"),
                    RunnerMovement(vPlayers[1].id, 1, 4, cause = "3"),
                    RunnerMovement(vPlayers[2].id, 0, 2)
                ))
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        val c1 = model.cells.values.first { it.battingOrder == 1 }
        val c2 = model.cells.values.first { it.battingOrder == 2 }
        assertTrue(c1.scored)
        assertFalse(c1.isEarnedRun)
        assertTrue(c2.scored)
        assertTrue(c2.isEarnedRun)
    }

    @Test
    fun unsortedRecords_fieldingBuilderUsesSortedOrder() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 10)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val outRec = PitchRecord(
            id = 20L, gameId = game.id, inning = 2, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            fielderInvolved = 6, outsRecorded = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1
        )
        val subRec = PitchRecord(
            id = 10L, gameId = game.id, inning = 1, isTop = true,
            batterId = hPlayers[5].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultDetail = "守備変更",
            subNewPlayerId = hPlayers[5].id, memo = "サード→ショート",
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_SUBSTITUTION
        )
        // あえて逆順（id=20 -> id=10）で渡す
        val res = ScoreSheetFieldingBuilder.computeFieldingByOrder(
            records = listOf(outRec, subRec), lineups = lineups, defenseAttackIsTop = true
        )
        assertEquals(1, res[6]?.assists ?: 0)
        assertEquals(1, res[3]?.putOuts ?: 0)
    }

    @Test
    fun atBatFinalPitchSymbol_addedForWalkAndStrikeout_skippedForIntentionalWalk() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 4,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "申告敬遠",
                runnerStatusBefore = "100", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "見逃し三振",
                runnerStatusBefore = "110", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3
            )
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        val bbCell = model.cells.values.first { it.battingOrder == 1 }
        val ibbCell = model.cells.values.first { it.battingOrder == 2 }
        val kCell = model.cells.values.first { it.battingOrder == 3 }
        assertTrue(bbCell.pitchSymbols.isNotEmpty())
        assertTrue(ibbCell.pitchSymbols.isEmpty())
        assertTrue(kCell.pitchSymbols.isNotEmpty())
    }

    @Test
    fun batterResultNotation_coversQ3Q4LegacyAndInterference() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val records = listOf(
            // Q3: 振り逃げ(アウト) playSequence 未入力 → 反転Kのみ
            atBat(1L, 1, 1, vPlayers[0].id, playResultType = "アウト", playResultDetail = "振り逃げ(アウト)"),
            // Q4: 一塁ゴロ fielderInvolved=3 → "3A"
            atBat(2L, 1, 2, vPlayers[1].id, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 3),
            // ファウルフライ両方未指定 → "⌒飛F"
            atBat(3L, 1, 3, vPlayers[2].id, playResultType = "アウト", playResultDetail = "ファウルフライ"),
            // 打撃妨害 未指定 → "2IF"
            atBat(4L, 2, 4, vPlayers[3].id, playResultType = "妨害", playResultDetail = "打撃妨害"),
            // 旧データ "送りバント" → ◇ 付き
            atBat(5L, 2, 5, vPlayers[4].id, playResultType = "アウト", playResultDetail = "送りバント", fielderInvolved = 1)
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        assertEquals(com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols.droppedThirdStrike,
            model.cells.values.first { it.battingOrder == 1 }.outText)
        assertEquals("3A", model.cells.values.first { it.battingOrder == 2 }.outText)
        assertEquals("⌒飛F", model.cells.values.first { it.battingOrder == 3 }.outText)
        assertEquals("2${com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols.interference}",
            model.cells.values.first { it.battingOrder == 4 }.dest1Cause)
        assertTrue(model.cells.values.first { it.battingOrder == 5 }.outText?.startsWith(
            com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols.sacrificeBunt
        ) == true)
    }

    @Test
    fun tieBreakerAndPickoffAndDoubleStealAndPrefix_followQ7Q8() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val tbRec = PitchRecord(
            id = 1L, gameId = game.id, inning = 8, isTop = true,
            batterId = 0L, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultDetail = "タイブレーク配置",
            runnerStatusBefore = "000", runnerStatusAfter = "011",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[7].id, 0, 2, isTieBreakerRunner = true, cause = "TB"),
                RunnerMovement(vPlayers[8].id, 0, 3, isTieBreakerRunner = true, cause = "TB")
            )
        )
        val firstBatter = atBat(2L, 8, 1, vPlayers[0].id, playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1)))
        val pickoffRec = PitchRecord(
            id = 3L, gameId = game.id, inning = 8, isTop = true,
            batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultDetail = "牽制死",
            outsRecorded = 1, runnerStatusBefore = "111", runnerStatusAfter = "101",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
            runnerMovements = listOf(RunnerMovement(vPlayers[7].id, 2, 0, isOut = true, outCount = 1))
        )
        val dsRec = PitchRecord(
            id = 4L, gameId = game.id, inning = 8, isTop = true,
            batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultDetail = "重盗",
            outsRecorded = 1, runnerStatusBefore = "101", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 2, isOut = false),
                RunnerMovement(vPlayers[8].id, 3, 4, isOut = true, outCount = 2)
            )
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers,
            pitchRecords = listOf(tbRec, firstBatter, pickoffRec, dsRec)
        )
        // タイブレーク配置で同列分割されない（8回1打席目と同じ列）
        val tbCell = model.cells.values.first { it.inning == 8 && it.dest2Cause?.startsWith("TB") == true }
        val firstCell = model.cells.values.first { it.inning == 8 && it.battingOrder == 1 }
        assertEquals(tbCell.column, firstCell.column)
        // Q7: 2塁牽制死は outOnBase == 2
        val pickoffOutCell = model.cells.values.first { it.isOut && it.outCount == 1 }
        assertEquals(2, pickoffOutCell.outOnBase)
        // 重盗複合プレーでアウト走者にも isDoubleStealPart が付く
        val dsOutCell = model.cells.values.first { it.isOut && it.outCount == 2 }
        assertTrue(dsOutCell.isDoubleStealPart)
        assertNotNull(dsOutCell.doubleStealGroupId)
        // 旧データ "挟殺(アウト)" が "進" 落ちしない
        assertEquals(com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols.touchOut,
            ScoreSheetModelBuilder.resolveRunnerEventBaseCode("挟殺(アウト)", com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols))
    }

    @Test
    fun pitchSymbolGrid_enforcesMinimumReadableTextSize() {
        val spec = com.example.baseballscoresheet.ui.detail.ScoreSheetLayoutHelper.computePitchSymbolGrid(
            symbolCount = 16, availH = 20f, colWidth = 10f
        )
        assertTrue(spec.textSize >= 3.5f)
    }

    @Test
    fun reentryAndDefenseOnly_followQ10() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 10)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val defenseOnly = Player(1099L, visitorTeam.id, "守専", "", 99, "右投右打")
        val lineups = starterLineups(visitorTeam.id, vPlayers) +
            listOf(GameLineup(game.id, defenseOnly.id, visitorTeam.id, 0, "レフト", isStarter = false, isDefenseOnly = true)) +
            starterLineups(homeTeam.id, hPlayers)
        val records = listOf(
            atBat(1L, 1, 1, vPlayers[0].id, playResultType = "安打", playResultDetail = "単打"),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 2, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代打",
                subNewPlayerId = vPlayers[9].id, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            ),
            atBat(3L, 2, 1, vPlayers[9].id, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 4),
            atBat(4L, 3, 1, vPlayers[0].id, playResultType = "アウト", playResultDetail = "フライ", fielderInvolved = 8)
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers + defenseOnly, pitchRecords = records
        )
        val order1Ids = model.rows.first { it.battingOrder == 1 }.players.map { it.playerId }
        // 末尾の currentLineups 再付与を許容しつつ、A→B→A の履歴順が保持されることを確認
        assertEquals(listOf(vPlayers[0].id, vPlayers[9].id, vPlayers[0].id), order1Ids.take(3))
        val defRow = model.rows.firstOrNull { it.battingOrder == 0 }
        assertNotNull(defRow)
        assertEquals(defenseOnly.id, defRow?.players?.firstOrNull()?.playerId)
    }

    @Test
    fun errorWithSecondaryError_appendsBothAndAvoidsDuplicateEOnSecondBase() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val rec = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            battedBallType = "ゴロ", fielderInvolved = 6, errorFielder = 6, secondaryErrorFielder = 3,
            runnerStatusBefore = "000", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 2, cause = "E"))
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(rec)
        )
        val c1 = model.cells.values.first { it.battingOrder == 1 }
        val errSym = com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols.error
        assertTrue(c1.dest1Cause?.contains("6$errSym+$errSym" + "3") == true)
        assertEquals("${errSym}3", c1.dest2Cause)
    }

    @Test
    fun walkWithThrowingError_setsErrorCauseOnSecondBase() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val rec = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 4,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
            errorFielder = 2,
            runnerStatusBefore = "000", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 2))
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(rec)
        )
        val c1 = model.cells.values.first { it.battingOrder == 1 }
        assertEquals("${com.example.baseballscoresheet.ui.detail.ScorebookConfig.symbols.error}2", c1.dest2Cause)
    }

    @Test
    fun singleWithRunnerOutAtThird_keepsSecondBaseSafeAndSetsOutOnBaseThree() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val rec = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, outsRecorded = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 3, isOut = true, outCount = 1, cause = "T.O(3)"))
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(rec)
        )
        val c1 = model.cells.values.first { it.battingOrder == 1 }
        assertTrue(c1.isOut)
        assertEquals(3, c1.outOnBase)
        assertEquals(ScoreSheetModelBuilder.PASS_THROUGH_2ND, c1.dest2Cause)
    }

    @Test
    fun runnerEventCauseStartingWithNonOrderParens_getsOrderPrefix() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val lineups = starterLineups(visitorTeam.id, vPlayers) + starterLineups(homeTeam.id, hPlayers)
        val hit = atBat(1L, 1, 1, vPlayers[0].id, playResultType = "安打", playResultDetail = "単打",
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 3)))
        val outRec = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultDetail = "走塁死",
            outsRecorded = 1, runnerStatusBefore = "001", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 3, 4, isOut = true, outCount = 1, cause = "(本)T.O"))
        )
        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam(), homeTeam = hTeam(),
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(hit, outRec)
        )
        val c1 = model.cells.values.first { it.battingOrder == 1 }
        assertEquals("(2)(本)T.O", c1.outText)
    }

    @Test
    fun defenseOnlyFieldingByPlayerId_matchesPutOuts() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val defOnly = Player(2099L, homeTeam.id, "守専外", "", 99, "右投右打")
        val defenseLineups = starterLineups(homeTeam.id, hPlayers).filterNot { it.position == "レフト" } +
            listOf(GameLineup(game.id, defOnly.id, homeTeam.id, 0, "レフト", isStarter = true, isDefenseOnly = true))
        val rec = atBat(1L, 1, 1, vPlayers[0].id, playResultType = "アウト", playResultDetail = "フライ", fielderInvolved = 7)
        val byPlayer = ScoreSheetFieldingBuilder.computeFieldingByPlayerId(
            records = listOf(rec), lineups = defenseLineups, defenseAttackIsTop = true
        )
        assertEquals(1, byPlayer[defOnly.id]?.putOuts ?: 0)
    }

    @Test
    fun negativeIdGuests_trackedIndividuallyInReducerAndFielding() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val guest1Id = -1001L
        val guest2Id = -1002L
        val vLineups = starterLineups(visitorTeam.id, vPlayers).dropLast(2) + listOf(
            GameLineup(game.id, guest1Id, visitorTeam.id, 8, "センター", isStarter = true, guestDisplayName = "助っ人A"),
            GameLineup(game.id, guest2Id, visitorTeam.id, 9, "ライト", isStarter = true, guestDisplayName = "助っ人B")
        )
        val hLineups = starterLineups(homeTeam.id, hPlayers).filterNot { it.position == "レフト" } + listOf(
            GameLineup(game.id, guest1Id, homeTeam.id, 0, "レフト", isStarter = true, isDefenseOnly = true, guestDisplayName = "守備助")
        )
        val records = listOf(
            atBat(1L, 1, 8, guest1Id, playResultType = "安打", playResultDetail = "単打"),
            atBat(2L, 1, 9, guest2Id, playResultType = "アウト", playResultDetail = "フライ", fielderInvolved = 7)
        )
        val live = GameStateReducer.reduceGameState(game, vLineups + starterLineups(homeTeam.id, hPlayers), records)
        assertEquals(1, live.batterStatsMap[guest1Id]?.hits)
        assertEquals(1, live.batterStatsMap[guest2Id]?.atBats)

        val fieldingByPlayer = ScoreSheetFieldingBuilder.computeFieldingByPlayerId(
            records = listOf(records[1]), lineups = hLineups, defenseAttackIsTop = true
        )
        assertEquals(1, fieldingByPlayer[guest1Id]?.putOuts ?: 0)
    }

    @Test
    fun negativeIdGuestPitcher_synthesizedInOpponentPitchersAndChangeLabel() {
        val vPlayers = teamPlayers(visitorTeam.id, 1000L, 9)
        val hPlayers = teamPlayers(homeTeam.id, 2000L, 9)
        val guestPitcherId = -1005L
        val vLineups = starterLineups(visitorTeam.id, vPlayers)
        val hLineups = starterLineups(homeTeam.id, hPlayers) + listOf(
            GameLineup(
                gameId = game.id,
                playerId = guestPitcherId,
                teamId = homeTeam.id,
                battingOrder = 0,
                position = "ピッチャー",
                isStarter = false,
                uniformNumber = 99,
                guestDisplayName = "助っ人投手"
            )
        )
        val records = listOf(
            atBat(1L, 1, 1, vPlayers[0].id, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 6)
                .copy(pitcherId = hPlayers[0].id),
            atBat(2L, 1, 2, vPlayers[1].id, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8)
                .copy(pitcherId = guestPitcherId)
        )

        val model = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = vLineups + hLineups,
            allPlayers = vPlayers + hPlayers,
            pitchRecords = records
        )

        val guestPitcherEntry = model.opponentPitchers.find { it.first.id == guestPitcherId }
        assertNotNull(guestPitcherEntry)
        assertEquals("助っ人投手", guestPitcherEntry?.first?.name)
        assertEquals(99, guestPitcherEntry?.first?.defaultUniformNumber)

        val changedCell = model.cells[0 to 2]
        assertNotNull(changedCell)
        assertTrue(changedCell?.pitcherChangeLabel.orEmpty().contains("#99"))
    }

    private fun vTeam() = visitorTeam
    private fun hTeam() = homeTeam
}
