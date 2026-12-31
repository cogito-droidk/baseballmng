package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.ScorebookConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameStateReducerTest {

    private val visitorTeam = Team(1L, "ビジター", "ビジ")
    private val homeTeam = Team(2L, "ホーム", "ホー", isMyTeam = true)

    private fun createGame(isTeeBall: Boolean = false) = Game(
        id = 100L,
        date = "2026-12-03",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "テスト試合",
        isTeeBall = isTeeBall
    )

    private fun createPlayers(teamId: Long, count: Int, idOffset: Long): List<Player> {
        return (1..count).map { i ->
            Player(
                id = idOffset + i,
                teamId = teamId,
                name = "選手$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }
    }

    private fun createLineups(gameId: Long, teamId: Long, players: List<Player>): List<GameLineup> {
        val positions = listOf(
            "ピッチャー", "キャッチャー", "ファースト", "セカンド",
            "サード", "ショート", "レフト", "センター", "ライト", "中セン"
        )
        return players.mapIndexed { idx, p ->
            GameLineup(
                gameId = gameId,
                playerId = p.id,
                teamId = teamId,
                battingOrder = idx + 1,
                position = positions.getOrElse(idx) { "控え" },
                isStarter = true
            )
        }
    }

    @Test
    fun singleWithRunnerOnFirst_updatesRunnersAndScoreSheetWithoutOverwriteBug() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        // 1番：単打で1塁へ
        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1, cause = "単打"))
        )
        // 2番：単打で1塁へ、1番走者は2塁へ
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, runnerStatusBefore = "100", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 2, cause = "2"),
                RunnerMovement(vPlayers[1].id, 0, 1, cause = "単打")
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(r1, r2))
        assertEquals(vPlayers[1].id, live.runner1)
        assertEquals(vPlayers[0].id, live.runner2)
        assertNull(live.runner3)
        assertEquals(2, live.visitorTeamStats.hits)
        assertEquals(2, live.visitorBatterIndex) // 次は3番

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(r1, r2)
        )
        val cell1 = sheet.cells[Pair(0, 1)]!!
        val cell2 = sheet.cells[Pair(0, 2)]!!
        assertEquals("8", cell1.dest1Cause)
        assertEquals("(2)", cell1.dest2Cause) // 1番走者が2番打者により2塁進塁
        assertEquals("7", cell2.dest1Cause)
        assertNull(cell2.dest2Cause) // 2番打者自身は1塁止まり（旧上書きバグ再発なし）
    }

    @Test
    fun stolenBase_doesNotShiftBattingOrderAndRecordsCauseOnSheet() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 9, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
        )
        // 1番走者が盗塁で2塁へ
        val steal = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁",
            runnerStatusBefore = "100", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 2, cause = "S"))
        )
        // 2番打者が遊ゴロ（6-3）
        val r2 = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
            fielderInvolved = 6, playSequence = "6-3",
            runnerStatusBefore = "010", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 2, 2), // 2塁残留
                RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(r1, steal, r2))
        assertEquals(1, live.outs)
        assertNull(live.runner1)
        assertEquals(vPlayers[0].id, live.runner2) // 残留が維持される！
        assertEquals(2, live.visitorBatterIndex) // 盗塁でズレず次は3番
        assertEquals(1, live.visitorTeamStats.stolenBases)
        // 投球数加算OFFの盗塁は投手投球数に含まれない（r1とr2の2球のみ）
        assertEquals(2, live.pitcherStatsMap[pitcherId]?.pitchCount)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(r1, steal, r2)
        )
        assertEquals("(2)S", sheet.cells[Pair(0, 1)]?.dest2Cause)
        assertEquals("6-3", sheet.cells[Pair(0, 2)]?.outText)
        assertEquals(1, sheet.cells[Pair(0, 2)]?.outCount)
    }

    @Test
    fun errorPlay_countsAsDefenseErrorNotHitAndRescuesLegacyBugData() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        // 旧バグ形式：playResultType = "安打" になっていたが detail = "エラー"
        val legacyError = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "エラー",
            fielderInvolved = 6, runnerStatusBefore = "000", runnerStatusAfter = "100"
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(legacyError))
        assertEquals(0, live.visitorTeamStats.hits)
        assertEquals(1, live.visitorTeamStats.atBats)
        assertEquals(1, live.homeTeamStats.errors) // 守備側（後攻）に失策1
        assertEquals(0, live.pitcherStatsMap[pitcherId]?.hitsAllowed)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(legacyError)
        )
        val cell = sheet.cells[Pair(0, 1)]!!
        assertEquals("6E", cell.dest1Cause)
        assertFalse(cell.dest1IsHit)
        assertFalse(cell.isEarnedRun)
    }

    @Test
    fun pinchRunnerSubstitution_persistsAcrossSubsequentPitches() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 10, 1000L) // 10人目は控え
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers.take(9)) +
            listOf(GameLineup(game.id, vPlayers[9].id, visitorTeam.id, 0, "控え", false)) +
            createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val hit = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
        )
        val pinchRun = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultType = "その他", playResultDetail = "代走",
            runnerStatusBefore = "100", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
            subBase = 1, subNewPlayerId = vPlayers[9].id
        )
        val nextPitch = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "ボール", runnerStatusBefore = "100", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 2
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(hit, pinchRun, nextPitch))
        assertEquals(vPlayers[9].id, live.runner1) // 次の1球を投げても代走が維持される！
        assertEquals(1, live.balls)
    }

    @Test
    fun doublePlay_addsTwoOutsAndTriggersInningChangeWithLob() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        // 1番単打 -> 2番三振(1死) -> 3番併殺打 6-4-3 (3死チェンジ)
        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
        )
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 3,
            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
            outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 1),
                RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
            )
        )
        val r3 = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
            playSequence = "6-4-3", outsBefore = 1, runnerStatusBefore = "100", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 0, isOut = true, outCount = 2, cause = "DP"),
                RunnerMovement(vPlayers[2].id, 0, 0, isOut = true, outCount = 3, cause = "併殺打")
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(r1, r2, r3))
        assertEquals(1, live.inning)
        assertFalse(live.isTop) // 1回裏へチェンジ
        assertEquals(0, live.outs)
        assertEquals(1, live.visitorTeamStats.doublePlays)
        assertEquals(3, live.pitcherStatsMap[pitcherId]?.outsRecorded)
        assertEquals("1.0", live.pitcherStatsMap[pitcherId]?.inningsPitchedDisplay)
    }

    @Test
    fun teeBallTenBatters_rendersTenRowsInScoreSheet() {
        val game = createGame(isTeeBall = true)
        val vPlayers = createPlayers(visitorTeam.id, 10, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 10, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = emptyList()
        )
        assertEquals(10, sheet.rows.size)
        assertEquals(10, sheet.rows.last().battingOrder)
        assertTrue(sheet.rows.last().players.isNotEmpty())
    }

    @Test
    fun scoreboardCellText_followsBaseballInningTimingAndXMark() {
        // 1回表進行中（0-0）：先攻1回=0、後攻1回は未攻撃のため "-" / ""
        assertEquals(
            "0",
            GameStateReducer.resolveScoreboardCellText(1, true, 1, true, false, 0, true, 0, 0, "-")
        )
        assertEquals(
            "-",
            GameStateReducer.resolveScoreboardCellText(1, false, 1, true, false, 0, false, 0, 0, "-")
        )
        assertEquals(
            "",
            GameStateReducer.resolveScoreboardCellText(1, false, 1, true, false, 0, false, 0, 0, "")
        )

        // 1回表0点で終了 → 1回裏進行中：先攻1回が "-" に戻らず "0" のまま残ること！
        assertEquals(
            "0",
            GameStateReducer.resolveScoreboardCellText(1, true, 1, false, false, 0, true, 0, 0, "-")
        )
        assertEquals(
            "0",
            GameStateReducer.resolveScoreboardCellText(1, false, 1, false, false, 0, false, 0, 0, "-")
        )

        // 7回表終了後、後攻リード（1-3）で裏未実施のまま試合終了 → 後攻7回は "X"
        assertEquals(
            "X",
            GameStateReducer.resolveScoreboardCellText(7, false, 7, false, true, 0, false, 1, 3, "-")
        )
    }

    @Test
    fun errorBattedBallType_rendersFlyAndThrowErrorOnScoreSheet() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        // 1番：センターフライ落球エラー
        val flyErr = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 8, errorFielder = 8, battedBallType = "フライ",
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
        )
        // 2番：遊撃手送球エラー (6-3)
        val throwErr = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 6, errorFielder = 6, playSequence = "6-3", battedBallType = "送球",
            runnerStatusBefore = "100", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 2),
                RunnerMovement(vPlayers[1].id, 0, 1)
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(flyErr, throwErr)
        )
        assertEquals("⌒8E", sheet.cells[Pair(0, 1)]?.dest1Cause)
        assertEquals("6E-3", sheet.cells[Pair(0, 2)]?.dest1Cause)
        assertEquals(2, sheet.homeTeamStats.errors)
    }

    @Test
    fun wasedaCellMetadata_tracksPitchCountInningEndPitcherChangeAndCustomSymbols() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcher1 = hPlayers[0].id
        val pitcher2 = hPlayers[1].id

        val records = listOf(
            // 1番：ファウル -> 内野安打(遊撃6)
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcher1, pitchNumberInAtBat = 1,
                pitchResult = "ファウル", runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcher1, pitchNumberInAtBat = 2,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 6, battedBallType = "ゴロ",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2番：空振り三振（1死）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcher1, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 1),
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
                )
            ),
            // 3番：投手交代 -> 併殺打（2・3死でイニング終了）
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcher2, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                playSequence = "6-4-3", outsBefore = 1, runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 0, isOut = true, outCount = 2),
                    RunnerMovement(vPlayers[2].id, 0, 0, isOut = true, outCount = 3)
                )
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val cell1 = sheet.cells[Pair(0, 1)]!!
        assertEquals(listOf("△"), cell1.pitchSymbols)
        assertEquals(2, cell1.cumulativePitchCount)
        assertTrue(cell1.isInfieldHit)
        assertEquals(1, cell1.hitBases)
        assertEquals("6", cell1.dest1Cause)
        assertTrue(cell1.isDoublePlayPart)

        val cell2 = sheet.cells[Pair(0, 2)]!!
        assertEquals("SO", cell2.outText)
        assertEquals(1, cell2.outCount)
        assertEquals(3, cell2.cumulativePitchCount)

        val cell3 = sheet.cells[Pair(0, 3)]!!
        assertEquals("P #2", cell3.pitcherChangeLabel)
        assertEquals("6-4-3 DP", cell3.outText)
        assertTrue(cell3.isInningEnd)
        assertTrue(cell3.isDoublePlayPart)
        assertEquals(4, cell3.cumulativePitchCount)
    }

    @Test
    fun officialSheetStats_computesTotalBasesInningColumnStatsAndInningsOverride() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：二塁打（塁打2）
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 2))
            ),
            // 2番：暴投で2塁→3塁
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "走塁", playResultDetail = "暴投",
                runnerStatusBefore = "010", runnerStatusAfter = "001",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2, isPitchCounted = false,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 2, 3, cause = "WP"))
            ),
            // 2番：犠飛で1点（自責点1・犠飛1）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "犠飛",
                fielderInvolved = 9, rbi = 1, runsScored = 1,
                runnerStatusBefore = "001", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4),
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
                )
            )
        )

        val sheet12 = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records,
            overrideInnings = 12
        )

        assertEquals(12, sheet12.maxInning)
        assertEquals(12, sheet12.maxColumn)
        assertEquals(2, sheet12.rows[0].stats.totalBases)
        assertEquals(1, sheet12.rows[1].stats.sacrificeFlies)

        val col0 = sheet12.inningColumnStats[0]
        assertTrue(col0 != null)
        assertEquals(1, col0?.hits)
        assertEquals(1, col0?.runs)
        assertEquals(1, col0?.cumulativeRuns)
        assertEquals(2, col0?.pitches)
        assertEquals(2, col0?.cumulativePitches)

        val pStat = sheet12.opponentPitchers.first().second
        assertEquals(1, pStat.wildPitches)
        assertEquals(1, pStat.earnedRuns)
    }

    @Test
    fun detailedPlayTypes_buntPitchBuntHitHitLocationAndInterference() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：バント空振り -> バントファウル -> バントヒット(三塁5・前)
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_SWING,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 2,
                pitchResult = "ファウル", pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 5, isBuntHit = true, hitLocation = PitchRecord.HIT_LOC_FRONT,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2番：ボールデッド進塁
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "走塁", playResultDetail = "ボールデッド",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2, isPitchCounted = false,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 2))
            ),
            // 2番：スリーバント失敗（1死）
            PitchRecord(
                id = 5L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "ファウル", playResultType = "アウト", playResultDetail = "スリーバント失敗",
                runnerStatusBefore = "010", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 2, 2),
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
                )
            ),
            // 3番：打撃妨害（捕手2）
            PitchRecord(
                id = 6L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "打撃妨害",
                fielderInvolved = 2, runnerStatusBefore = "010", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 2, 2),
                    RunnerMovement(vPlayers[2].id, 0, 1)
                )
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val c1 = sheet.cells[Pair(0, 1)]!!
        assertEquals(listOf("◎", "◬"), c1.pitchSymbols)
        assertEquals("BH5", c1.dest1Cause)
        assertTrue(c1.isInfieldHit)
        assertEquals(PitchRecord.HIT_LOC_FRONT, c1.hitLocation)
        assertEquals("BD", c1.dest2Cause)

        val c2 = sheet.cells[Pair(0, 2)]!!
        assertEquals("◆K", c2.outText)

        val c3 = sheet.cells[Pair(0, 3)]!!
        assertEquals("2IF", c3.dest1Cause)
    }

    @Test
    fun pickoffAttempt_doesNotCountPitchOrMoveRunner_andAddsPickoffSymbolToScoreSheet() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：単打で1塁へ
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2番打席中に1塁へ牽制（セーフ・投球数非カウント）
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "牽制", playResultType = "その他", playResultDetail = "1塁牽制",
                runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 1, isOut = false, cause = "ケ")),
                isPitchCounted = false
            ),
            // 2番：1球目ボール -> 2球目単打
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "ボール", runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 2,
                isPitchCounted = true
            ),
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 2,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 7, runnerStatusBefore = "100", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 2),
                    RunnerMovement(vPlayers[1].id, 0, 1)
                ),
                isPitchCounted = true
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        // 投球数は1番(1) + 2番ボール(1) + 2番単打(1) = 3球（牽制は含まない）
        assertEquals(3, live.pitcherStatsMap[pitcherId]?.pitchCount)
        assertEquals(vPlayers[1].id, live.runner1)
        assertEquals(vPlayers[0].id, live.runner2)
        assertEquals(0, live.outs)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        val c2 = sheet.cells[Pair(0, 2)]!!
        assertEquals(listOf("ケ", "●"), c2.pitchSymbols)
        assertEquals(3, c2.cumulativePitchCount)
    }

    @Test
    fun droppedThirdStrikeSafe_basesLoaded_forcesRunAndAdvancesAllRunners() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1〜3番で満塁を作成
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "100", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 2),
                    RunnerMovement(vPlayers[1].id, 0, 1)
                )
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "110", runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 2, 3),
                    RunnerMovement(vPlayers[1].id, 1, 2),
                    RunnerMovement(vPlayers[2].id, 0, 1)
                )
            ),
            // 4番・5番三振で2アウト満塁
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[3].id, pitcherId = pitcherId, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                runnerStatusBefore = "111", runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 3),
                    RunnerMovement(vPlayers[1].id, 2, 2),
                    RunnerMovement(vPlayers[2].id, 1, 1),
                    RunnerMovement(vPlayers[3].id, 0, 0, isOut = true, outCount = 1)
                )
            ),
            PitchRecord(
                id = 5L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[4].id, pitcherId = pitcherId, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                runnerStatusBefore = "111", runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 5,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 3),
                    RunnerMovement(vPlayers[1].id, 2, 2),
                    RunnerMovement(vPlayers[2].id, 1, 1),
                    RunnerMovement(vPlayers[4].id, 0, 0, isOut = true, outCount = 2)
                )
            ),
            // 6番：2死満塁で振り逃げ(セーフ) → 押し出し1点・全走者進塁
            PitchRecord(
                id = 6L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[5].id, pitcherId = pitcherId, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                runsScored = 1, rbi = 0, outsBefore = 2,
                runnerStatusBefore = "111", runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 6,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[5].id, 0, 1, cause = "K振"),
                    RunnerMovement(vPlayers[2].id, 1, 2, cause = "6"),
                    RunnerMovement(vPlayers[1].id, 2, 3, cause = "6"),
                    RunnerMovement(vPlayers[0].id, 3, 4, cause = "6")
                )
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        assertEquals(1, live.visitorTotalRuns)
        assertEquals(2, live.outs)
        assertEquals(vPlayers[5].id, live.runner1)
        assertEquals(vPlayers[2].id, live.runner2)
        assertEquals(vPlayers[1].id, live.runner3)
        assertEquals(1, live.batterStatsMap[vPlayers[0].id]?.runs)
        assertEquals(1, live.batterStatsMap[vPlayers[5].id]?.strikeouts)
    }

    @Test
    fun doubleStealAndStealWithError_countsStolenBasesForEachAdvancingRunner() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "100", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 2),
                    RunnerMovement(vPlayers[1].id, 0, 1)
                )
            ),
            // 重盗：2塁→3塁、1塁→2塁（2人とも盗塁成功）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "重盗",
                runnerStatusBefore = "110", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 2, 3, cause = "S"),
                    RunnerMovement(vPlayers[1].id, 1, 2, cause = "S")
                )
            ),
            // 盗塁+送球エラー：3塁→本塁
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁+送球エラー",
                runsScored = 1, errorFielder = 2,
                runnerStatusBefore = "011", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4, cause = "S+E2"),
                    RunnerMovement(vPlayers[1].id, 2, 2)
                )
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        assertEquals(3, live.visitorTeamStats.stolenBases)
        assertEquals(2, live.batterStatsMap[vPlayers[0].id]?.stolenBases)
        assertEquals(1, live.batterStatsMap[vPlayers[1].id]?.stolenBases)
        assertEquals(1, live.visitorTotalRuns)
    }

    @Test
    fun wasedaNotationTier1And2_formatsCatchErrorFieldersChoiceFoulFlyTagUpAndGapHit() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：左中間三塁打 (7・8)
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "三塁打",
                fielderInvolved = 7, playSequence = "7-8", battedBallType = "フライ",
                runnerStatusBefore = "000", runnerStatusAfter = "001",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 3))
            ),
            // 2番：犠飛でタッチアップ生還（丸囲み ②）
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "犠飛",
                fielderInvolved = 8, runsScored = 1, rbi = 1,
                runnerStatusBefore = "001", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4, cause = "2"),
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
                )
            ),
            // 3番：送球後の捕球エラー（一塁手キャッチミス 6-3E）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                fielderInvolved = 6, errorFielder = 3, playSequence = "6-3", battedBallType = "捕球",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(vPlayers[2].id, 0, 1))
            ),
            // 4番：野選 (1-4 -> 1FC4)
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[3].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "野選", playResultDetail = "野選",
                fielderInvolved = 1, playSequence = "1-4",
                runnerStatusBefore = "100", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[2].id, 1, 2),
                    RunnerMovement(vPlayers[3].id, 0, 1)
                )
            ),
            // 5番：ファウルフライ (⌒3F)
            PitchRecord(
                id = 5L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[4].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ファウルフライ",
                fielderInvolved = 3,
                runnerStatusBefore = "110", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 5,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[2].id, 2, 2),
                    RunnerMovement(vPlayers[3].id, 1, 1),
                    RunnerMovement(vPlayers[4].id, 0, 0, isOut = true, outCount = 2)
                )
            ),
            // 6番：ランニング本塁打 (RH8)
            PitchRecord(
                id = 6L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[5].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "ランニング本塁打",
                fielderInvolved = 8, runsScored = 3, rbi = 3,
                runnerStatusBefore = "110", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 6,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[2].id, 2, 4),
                    RunnerMovement(vPlayers[3].id, 1, 4),
                    RunnerMovement(vPlayers[5].id, 0, 4)
                )
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        assertEquals("⌒7・8", sheet.cells[Pair(0, 1)]?.dest1Cause)
        assertEquals("②", sheet.cells[Pair(0, 1)]?.destHCause)
        assertEquals("6-3E", sheet.cells[Pair(0, 3)]?.dest1Cause)
        assertEquals("1FC4", sheet.cells[Pair(0, 4)]?.dest1Cause)
        assertEquals("⌒3F", sheet.cells[Pair(0, 5)]?.outText)
        assertEquals("RH8", sheet.cells[Pair(0, 6)]?.dest1Cause)
        assertTrue(sheet.cells[Pair(0, 6)]?.isRunningHomeRun == true)
    }

    @Test
    fun wasedaNotation_buntFailDelayedStealBaseCoverAndAdvanceArrow() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：単打で1塁へ
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 7, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2番打席中にディレードスチールで2塁へ
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ディレードスチール",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 2, cause = "DS"))
            ),
            // 2番：バント失敗（投→三封殺・打者1塁残り ◆1-5）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "バント失敗",
                fielderInvolved = 1, playSequence = "1-5",
                runnerStatusBefore = "010", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 2, 3, isOut = true, outCount = 1, cause = "1-5"),
                    RunnerMovement(vPlayers[1].id, 0, 1)
                )
            ),
            // 3番：ベースカバー付きゴロ（3-1A）
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                fielderInvolved = 3, playSequence = "3-1A",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[1].id, 1, 2),
                    RunnerMovement(vPlayers[2].id, 0, 0, isOut = true, outCount = 2)
                )
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        assertEquals(1, live.visitorTeamStats.stolenBases)
        assertEquals(1, live.batterStatsMap[vPlayers[0].id]?.stolenBases)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        assertEquals("(2)DS", sheet.cells[Pair(0, 1)]?.dest2Cause)
        assertTrue(sheet.cells[Pair(0, 1)]?.isDoubleStealPart == false)
        assertEquals("◆1-5", sheet.cells[Pair(0, 2)]?.dest1Cause)
        assertEquals("3-1A", sheet.cells[Pair(0, 3)]?.outText)

        // 同一小部屋の連結矢印
        assertEquals("(4)S→(5)", GameStateReducer.appendAdvanceCause("(4)S", "(5)"))
        assertEquals("(4)S", GameStateReducer.appendAdvanceCause("(4)S", "(4)S"))
    }

    @Test
    fun threeBuntFailureFlick_drawsBuntFoulPitchSymbolAndCountsStrikeout() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", pitchSubType = PitchRecord.PITCH_SUB_CALLED,
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", pitchSubType = PitchRecord.PITCH_SUB_SWING,
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            // 2ストライク時ファウル上フリック（スリーバント失敗）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL,
                playResultType = "アウト", playResultDetail = "スリーバント失敗",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            // PlayResultBottomSheet経由（EVENT_AT_BAT）でのスリーバント失敗
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "スリーバント失敗",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                runnerMovements = listOf(RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 2))
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        assertEquals(2, live.outs)
        assertEquals(1, live.batterStatsMap[vPlayers[0].id]?.strikeouts)
        assertEquals(1, live.batterStatsMap[vPlayers[1].id]?.strikeouts)
        assertEquals(2, live.pitcherStatsMap[pitcherId]?.strikeouts)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        assertEquals(listOf("○", "×", "◬"), sheet.cells[Pair(0, 1)]?.pitchSymbols)
        assertEquals("◆K", sheet.cells[Pair(0, 1)]?.outText)
        assertEquals("◆K", sheet.cells[Pair(0, 2)]?.outText)
    }

    @Test
    fun runnerEventCauses_prefixBatterOrderWithLegacyFallbackAndSkipDoubleStealBkBd() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：単打で1塁
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2番打席中（battingOrder=2 あり）：盗塁 S -> (2)S
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 2, cause = "S"))
            ),
            // 2番打席中（過去データ互換 battingOrder=null, simulatedBatterIndex=1 -> 2番扱い）：暴投 WP -> (2)WP
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "暴投",
                eventType = PitchRecord.EVENT_RUNNER, battingOrder = null,
                runnerStatusBefore = "010", runnerStatusAfter = "001",
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 2, 3, cause = "WP"))
            ),
            // 2番：単打で1塁（1・3塁、3塁走者は捕逸で生還しないよう維持して次で生還確認）
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerStatusBefore = "001", runnerStatusAfter = "101",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 3),
                    RunnerMovement(vPlayers[1].id, 0, 1)
                )
            ),
            // 3番打席中：ボーク BK -> (3)BK
            PitchRecord(
                id = 5L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ボーク",
                runsScored = 1, eventType = PitchRecord.EVENT_RUNNER, battingOrder = 3,
                runnerStatusBefore = "101", runnerStatusAfter = "010",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4, cause = "BK"),
                    RunnerMovement(vPlayers[1].id, 1, 2, cause = "BK")
                )
            ),
            // 3番打席中：盗塁+送球エラー S+E2 -> (3)S+E2
            PitchRecord(
                id = 6L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁+送球エラー",
                errorFielder = 2, eventType = PitchRecord.EVENT_RUNNER, battingOrder = 3,
                runnerStatusBefore = "010", runnerStatusAfter = "001",
                runnerMovements = listOf(RunnerMovement(vPlayers[1].id, 2, 3, cause = "S+E2"))
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        val c1 = sheet.cells[Pair(0, 1)]!!
        assertEquals("(2)S", c1.dest2Cause)
        assertEquals("(2)WP", c1.dest3Cause)
        assertEquals("BK", c1.destHCause)

        val c2 = sheet.cells[Pair(0, 2)]!!
        assertEquals("BK", c2.dest2Cause)
        assertEquals("(3)S+E2", c2.dest3Cause)
    }

    @Test
    fun hitWithBatterOutOnExtraBase_drawsRedHitLineAndDeadEndOutHook() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：単打で2塁を狙ってアウト (9-4)
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 9, battedBallType = "ライナー", runnerOutSequence = "9-4",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 0, 0, isOut = true, outCount = 1, cause = "9-4")
                )
            ),
            // 2番：二塁打で3塁を狙ってアウト (8-5)
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                fielderInvolved = 8, battedBallType = "フライ", runnerOutSequence = "8-5",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 2, cause = "8-5")
                )
            ),
            // 3番：ランニング本塁打（フライ打球弧つき）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "ランニング本塁打",
                fielderInvolved = 8, battedBallType = "フライ", runsScored = 1, rbi = 1,
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                runnerMovements = listOf(RunnerMovement(vPlayers[2].id, 0, 4))
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val c1 = sheet.cells[Pair(0, 1)]!!
        assertTrue(c1.dest1IsHit)
        assertEquals("¯9", c1.dest1Cause)
        assertTrue(c1.isOut)
        assertEquals(2, c1.outOnBase)
        assertEquals("9-4 T.O", c1.dest2Cause)
        assertEquals("9-4 T.O", c1.outText)

        val c2 = sheet.cells[Pair(0, 2)]!!
        assertTrue(c2.dest1IsHit)
        assertTrue(c2.dest2IsHit)
        assertEquals("⌒8", c2.dest1Cause)
        assertTrue(c2.isOut)
        assertEquals(3, c2.outOnBase)
        assertEquals("8-5 T.O", c2.dest3Cause)

        val c3 = sheet.cells[Pair(0, 3)]!!
        assertEquals("RH⌒8", c3.dest1Cause)
        assertTrue(c3.isRunningHomeRun)
    }

    @Test
    fun unearnedRuns_andInningErrorsCount_areSeparatedCorrectly() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = listOf(
            // 1番：四球で出塁（本来エラー絡み等で非自責指定されたケース）
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 4,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                isEarnedRun = false, eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2番：単打（非自責指定）で1塁走者を3塁へ
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 9, isEarnedRun = false, eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                runnerStatusBefore = "100", runnerStatusAfter = "101",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 1, 3),
                    RunnerMovement(vPlayers[1].id, 0, 1)
                )
            ),
            // 捕逸で3塁走者が生還（自動的に非自責 ○）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "捕逸",
                runsScored = 1, eventType = PitchRecord.EVENT_RUNNER, battingOrder = 3,
                runnerStatusBefore = "101", runnerStatusAfter = "010",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4, cause = "PB"),
                    RunnerMovement(vPlayers[1].id, 1, 2, cause = "PB")
                )
            ),
            // 3番：エラー出塁（これだけが失策カウント対象）
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                errorFielder = 6, eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerStatusBefore = "010", runnerStatusAfter = "110",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[1].id, 2, 2),
                    RunnerMovement(vPlayers[2].id, 0, 1)
                )
            ),
            // 4番：野選で2塁走者が生還（非自責指定）
            PitchRecord(
                id = 5L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[3].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "野選", playResultDetail = "野選",
                fielderInvolved = 1, playSequence = "1-2", runsScored = 1, isEarnedRun = false,
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 4,
                runnerStatusBefore = "110", runnerStatusAfter = "110",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[1].id, 2, 4),
                    RunnerMovement(vPlayers[2].id, 1, 2),
                    RunnerMovement(vPlayers[3].id, 0, 1)
                )
            )
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

        val c1 = sheet.cells[Pair(0, 1)]!!
        assertTrue(c1.scored)
        assertFalse(c1.isEarnedRun)

        val c2 = sheet.cells[Pair(0, 2)]!!
        assertTrue(c2.scored)
        assertFalse(c2.isEarnedRun)

        val c3 = sheet.cells[Pair(0, 3)]!!
        assertTrue(c3.dest1IsError)
        assertFalse(c3.isEarnedRun)

        val c4 = sheet.cells[Pair(0, 4)]!!
        assertFalse(c4.dest1IsError)
        assertFalse(c4.isEarnedRun)

        // イニング失策数は「エラー」出塁の1件のみ（非自責点の四球・野選を誤カウントしない）
        assertEquals(1, sheet.inningColumnStats[0]?.errors)
    }

    @Test
    fun tier3Notations_forceOut_rundown_overrun_deflection_andTriplePlay() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        try {
            ScorebookConfig.apply(
                AppSettings(
                    scorebookSymbols = ScorebookSymbols(
                        forceOut = "FO!",
                        triplePlay = "TP!",
                        touchOut = "TO!",
                        error = "E!"
                    )
                )
            )

            // 1回表：1番はじき内野安打(1・4-3) -> 挟殺エラー(6.2.5.1.4-5E! 帰塁) -> オーバーラン死(-6 TO!)
            //         2番野選(1・4FC3) + 1塁走者フォースアウト(6-4 FO!) -> 3番はじきゴロ(1・4-3)
            val inning1Records = listOf(
                PitchRecord(
                    id = 1L, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                    fielderInvolved = 1, battedBallType = "ゴロ", playSequence = "1・4-3",
                    eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                    runnerStatusBefore = "000", runnerStatusAfter = "100",
                    runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
                ),
                PitchRecord(
                    id = 2L, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                    pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "挟殺エラー",
                    errorFielder = 5, playSequence = "6.2.5.1.4-5", isEarnedRun = false,
                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
                    runnerStatusBefore = "100", runnerStatusAfter = "100",
                    runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 1, isOut = false, cause = "6.2.5.1.4-5E!"))
                ),
                PitchRecord(
                    id = 3L, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 0,
                    pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "オーバーラン死",
                    fielderInvolved = 6, playSequence = "-6",
                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2,
                    runnerStatusBefore = "100", runnerStatusAfter = "000",
                    runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 0, isOut = true, outCount = 1, cause = "-6 TO!"))
                ),
                PitchRecord(
                    id = 4L, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "野選", playResultDetail = "野選",
                    fielderInvolved = 1, playSequence = "1・4-3",
                    eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
                    runnerStatusBefore = "000", runnerStatusAfter = "100",
                    runnerMovements = listOf(RunnerMovement(vPlayers[1].id, 0, 1))
                ),
                PitchRecord(
                    id = 5L, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                    fielderInvolved = 1, playSequence = "1・4-3",
                    eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                    runnerStatusBefore = "100", runnerStatusAfter = "100",
                    runnerMovements = listOf(
                        RunnerMovement(vPlayers[1].id, 1, 0, isOut = true, outCount = 2, cause = "6-4 FO!"),
                        RunnerMovement(vPlayers[2].id, 0, 1)
                    )
                ),
                PitchRecord(
                    id = 6L, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[3].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "挟殺死",
                    fielderInvolved = 6, playSequence = "6.2.5.1.4-5",
                    eventType = PitchRecord.EVENT_RUNNER, battingOrder = 4,
                    runnerStatusBefore = "100", runnerStatusAfter = "000",
                    runnerMovements = listOf(
                        RunnerMovement(vPlayers[2].id, 1, 0, isOut = true, outCount = 3, cause = "6.2.5.1.4-5 TO!")
                    )
                )
            )

            // 2回表：無死1,2塁から三重殺 (5-4-3 TP!)
            val inning2Records = listOf(
                PitchRecord(
                    id = 7L, gameId = game.id, inning = 2, isTop = true,
                    batterId = vPlayers[3].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                    fielderInvolved = 8, eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 4,
                    runnerStatusBefore = "000", runnerStatusAfter = "100",
                    runnerMovements = listOf(RunnerMovement(vPlayers[3].id, 0, 1))
                ),
                PitchRecord(
                    id = 8L, gameId = game.id, inning = 2, isTop = true,
                    batterId = vPlayers[4].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                    fielderInvolved = 1, errorFielder = 1, battedBallType = "送球", playSequence = "1・4-3",
                    eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 5,
                    runnerStatusBefore = "100", runnerStatusAfter = "110",
                    runnerMovements = listOf(
                        RunnerMovement(vPlayers[3].id, 1, 2),
                        RunnerMovement(vPlayers[4].id, 0, 1)
                    )
                ),
                PitchRecord(
                    id = 9L, gameId = game.id, inning = 2, isTop = true,
                    batterId = vPlayers[5].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                    fielderInvolved = 5, playSequence = "5-4-3", outsRecorded = 3,
                    eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 6,
                    runnerStatusBefore = "110", runnerStatusAfter = "000",
                    runnerMovements = listOf(
                        RunnerMovement(vPlayers[3].id, 2, 0, isOut = true, outCount = 1, cause = "5-4 FO!"),
                        RunnerMovement(vPlayers[4].id, 1, 0, isOut = true, outCount = 2, cause = "TP!"),
                        RunnerMovement(vPlayers[5].id, 0, 0, isOut = true, outCount = 3, cause = "三重殺")
                    )
                )
            )

            val allRecords = inning1Records + inning2Records
            val live = GameStateReducer.reduceGameState(game, lineups, allRecords)
            assertEquals(2, live.inning)
            assertFalse(live.isTop)
            assertEquals(0, live.visitorTeamStats.doublePlays)

            val sheet = GameStateReducer.buildScoreSheetModel(
                isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
                lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = allRecords
            )
            assertEquals("FO!", sheet.symbols.forceOut)
            assertEquals("TP!", sheet.symbols.triplePlay)

            val c1 = sheet.cells[Pair(0, 1)]!!
            assertTrue(c1.isInfieldHit)
            assertEquals("1・4-3→(2)6.2.5.1.4-5E!", c1.dest1Cause)
            assertEquals("(2)-6 TO!", c1.dest2Cause)
            assertTrue(c1.isOut)

            val c2 = sheet.cells[Pair(0, 2)]!!
            assertEquals("1・4FC3", c2.dest1Cause)
            assertEquals("6-4 FO!", c2.dest2Cause)
            assertTrue(c2.isOut)

            val c3 = sheet.cells[Pair(0, 3)]!!
            assertEquals("(4)6.2.5.1.4-5 TO!", c3.dest2Cause)
            assertTrue(c3.isInningEnd)

            val c5 = sheet.cells[Pair(1, 5)]!!
            assertEquals("1・4E!-3", c5.dest1Cause)

            val tp4 = sheet.cells[Pair(1, 4)]!!
            val tp5 = sheet.cells[Pair(1, 5)]!!
            val tp6 = sheet.cells[Pair(1, 6)]!!
            assertTrue(tp4.isTriplePlayPart)
            assertTrue(tp5.isTriplePlayPart)
            assertTrue(tp6.isTriplePlayPart)
            assertEquals("5-4 FO!", tp4.outText)
            assertEquals("TP!", tp5.outText)
            assertEquals("5-4-3 TP!", tp6.outText)
            assertTrue(tp6.isInningEnd)
        } finally {
            ScorebookConfig.resetToDefault()
        }
    }

    @Test
    fun hitWithExtraError_countsEarnedRunPerRunnerUsingScoredByError() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        // 1番：二塁打で2塁
        val r1 = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
            fielderInvolved = 8, runnerStatusBefore = "000", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 2, cause = "二塁打"))
        )
        // 2番：単打で1・3塁
        val r2 = PitchRecord(
            id = 2L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 9, runnerStatusBefore = "010", runnerStatusAfter = "101",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 2, 3, cause = "2"),
                RunnerMovement(vPlayers[1].id, 0, 1, cause = "単打")
            )
        )
        // 3番：安打＋中堅手エラー（E8）で3塁走者は通常生還（自責）、1塁走者はエラー生還（非自責）
        val r3 = PitchRecord(
            id = 3L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[2].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, errorFielder = 8, runsScored = 2, rbi = 1,
            runnerStatusBefore = "101", runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
            isEarnedRun = true,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 3, 4, cause = "3", scoredByError = false),
                RunnerMovement(vPlayers[1].id, 1, 4, cause = "3", scoredByError = true),
                RunnerMovement(vPlayers[2].id, 0, 2, cause = "単打+E8")
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(r1, r2, r3))
        val pStats = live.pitcherStatsMap[pitcherId]!!
        assertEquals(2, pStats.runsAllowed)
        assertEquals(1, pStats.earnedRuns) // 3塁走者の1点のみ自責点
        assertEquals(1, live.homeTeamStats.errors)

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = listOf(r1, r2, r3)
        )
        val cell1 = sheet.cells[Pair(0, 1)]!!
        val cell2 = sheet.cells[Pair(0, 2)]!!
        assertTrue(cell1.scored)
        assertTrue(cell1.isEarnedRun)  // 通常生還 -> 自責（●）
        assertTrue(cell2.scored)
        assertFalse(cell2.isEarnedRun) // エラー生還 -> 非自責（○）
    }

    @Test
    fun pureErrorAndLegacyRecordWithoutMovements_computeEarnedRunsProperly() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        // 純粋なエラーによる1得点 -> 自責点0
        val pureError = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[0].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 6, errorFielder = 6, runsScored = 1, isEarnedRun = false,
            runnerStatusBefore = "001", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1
        )
        // 旧データ（runnerMovements 空）の別イニング走者なし本塁打＋isEarnedRun=true -> 自責点1
        val legacyHit = PitchRecord(
            id = 2L, gameId = game.id, inning = 2, isTop = true,
            batterId = vPlayers[1].id, pitcherId = pitcherId, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            fielderInvolved = 7, runsScored = 1, isEarnedRun = true,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = emptyList()
        )

        val live = GameStateReducer.reduceGameState(game, lineups, listOf(pureError, legacyHit))
        val pStats = live.pitcherStatsMap[pitcherId]!!
        assertEquals(2, pStats.runsAllowed)
        assertEquals(1, pStats.earnedRuns)
    }

    private data class SheetFixture(
        val game: Game,
        val vPlayers: List<Player>,
        val hPlayers: List<Player>,
        val lineups: List<GameLineup>
    )

    private fun fixture(): SheetFixture {
        val game = createGame()
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        return SheetFixture(game, v, h, createLineups(game.id, visitorTeam.id, v) + createLineups(game.id, homeTeam.id, h))
    }

    private fun SheetFixture.sheet(records: List<PitchRecord>, isTop: Boolean = true) =
        GameStateReducer.buildScoreSheetModel(
            isTop = isTop, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )

    private fun SheetFixture.atBat(
        id: Long, order: Int, detail: String, type: String, moves: List<RunnerMovement>,
        rbi: Int = 0, before: String = "000", after: String = "000", extra: (PitchRecord) -> PitchRecord = { it }
    ) = extra(
        PitchRecord(
            id = id, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[order - 1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = type, playResultDetail = detail,
            runnerStatusBefore = before, runnerStatusAfter = after,
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = order, rbi = rbi,
            runnerMovements = moves
        )
    )

    @Test
    fun runnerOut_prefixesBattingOrderOnCaughtStealing() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val cs = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "盗塁死",
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(f.vPlayers[0].id, 1, 2, isOut = true, cause = "CS 2-6"))
        )
        assertEquals("(1)CS 2-6", f.sheet(listOf(r1, cs)).cells[Pair(0, 1)]?.dest2Cause)
    }

    @Test
    fun appealOut_usesApSymbolInsteadOfStolenBase() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val ap = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "離塁アウト",
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(f.vPlayers[0].id, 1, 2, isOut = true))
        )
        assertEquals("(1)AP", f.sheet(listOf(r1, ap)).cells[Pair(0, 1)]?.dest2Cause)
    }

    @Test
    fun entitledDouble_marksBallDeadOnSecondBase() {
        val f = fixture()
        val r = f.atBat(1, 1, "エンタイトル二塁打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 2)), after = "010")
        assertEquals("BD", f.sheet(listOf(r)).cells[Pair(0, 1)]?.dest2Cause)
    }

    @Test
    fun multiBaseAdvance_usesPassThroughArrowsAndCauseOnlyOnFinalBase() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val r2 = f.atBat(
            2, 2, "二塁打", "安打",
            listOf(RunnerMovement(f.vPlayers[0].id, 1, 3), RunnerMovement(f.vPlayers[1].id, 0, 2)),
            before = "100", after = "011"
        )
        val cell = f.sheet(listOf(r1, r2)).cells[Pair(0, 1)]!!
        assertEquals("←", cell.dest2Cause)
        assertEquals("(2)", cell.dest3Cause)
    }

    @Test
    fun batterErrorAdvance_usesArrowForPassedBases() {
        val f = fixture()
        val r = f.atBat(
            1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 3)), after = "001",
            extra = { it.copy(errorFielder = 8, fielderInvolved = 7) }
        )
        val cell = f.sheet(listOf(r)).cells[Pair(0, 1)]!!
        assertEquals("←", cell.dest2Cause)
        assertEquals("E8", cell.dest3Cause)
        assertTrue(cell.dest1IsHit)
        assertFalse(cell.dest3IsHit)
    }

    @Test
    fun rbiScore_usesCircledOrderOnHomeForNonFlyPlay() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "三塁打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 3)), after = "001")
        val r2 = f.atBat(
            2, 2, "単打", "安打",
            listOf(RunnerMovement(f.vPlayers[0].id, 3, 4), RunnerMovement(f.vPlayers[1].id, 0, 1)),
            rbi = 1, before = "001", after = "100", extra = { it.copy(runsScored = 1) }
        )
        assertEquals("\u2461", f.sheet(listOf(r1, r2)).cells[Pair(0, 1)]?.destHCause)
    }

    @Test
    fun interference_isNotCountedAsWalkOrAtBat() {
        val f = fixture()
        val r = f.atBat(1, 1, "打撃妨害", "その他", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val sheet = f.sheet(listOf(r))
        assertTrue(sheet.cells[Pair(0, 1)]!!.dest1IsWalk)
        assertEquals(0, sheet.inningColumnStats[0]?.walks)
        assertEquals(0, GameStateReducer.reduceGameState(f.game, f.lineups, listOf(r)).visitorTeamStats.atBats)
    }

    @Test
    fun walk_isCountedInInningColumnWalks() {
        val f = fixture()
        val r = f.atBat(1, 1, "四球", "四死球", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        assertEquals(1, f.sheet(listOf(r)).inningColumnStats[0]?.walks)
    }

    @Test
    fun defensiveStats_aggregatePutOutsAssistsAndErrorsByBattingOrder() {
        val f = fixture()
        // 先攻の攻撃中、後攻チーム（守備側）：遊ゴロ 6-3、三塁手の失策
        val groundOut = f.atBat(
            1, 1, "ゴロ", "アウト", listOf(RunnerMovement(f.vPlayers[0].id, 0, 0, isOut = true, outCount = 1)),
            extra = { it.copy(fielderInvolved = 6, playSequence = "6-3") }
        )
        val error = f.atBat(
            2, 2, "エラー", "エラー", listOf(RunnerMovement(f.vPlayers[1].id, 0, 1)), after = "100",
            extra = { it.copy(fielderInvolved = 5, errorFielder = 5) }
        )
        val rows = f.sheet(listOf(groundOut, error), isTop = false).rows
        assertEquals(1, rows[5].assists)      // 遊撃手(6番目の打順)
        assertEquals(1, rows[2].putOuts)      // 一塁手(3番目の打順)
        assertEquals(1, rows[4].fieldingErrors) // 三塁手
    }

    @Test
    fun buildScoreSheetModel_inningColumnErrorsIncludesHitErrorAndRunnerError() {
        val f = fixture()
        val hitError = f.atBat(
            1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 2)), after = "010",
            extra = { it.copy(fielderInvolved = 8, errorFielder = 8) }
        )
        val runnerError = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁+送球エラー",
            errorFielder = 2, eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false, battingOrder = 2,
            runnerStatusBefore = "010", runnerStatusAfter = "001",
            runnerMovements = listOf(RunnerMovement(f.vPlayers[0].id, 2, 3))
        )
        val sheet = f.sheet(listOf(hitError, runnerError))
        assertEquals(2, sheet.inningColumnStats[0]?.errors)
    }

    @Test
    fun buildScoreSheetModel_batAroundSecondColumnAddsDeltaPitchesWithoutDoubleCounting() {
        val f = fixture()
        val firstNine = (1..9).map { order ->
            f.atBat(
                order.toLong(), order, "単打", "安打",
                listOf(RunnerMovement(f.vPlayers[order - 1].id, 0, 1)),
                before = "000", after = "100",
                extra = { it.copy(pitchNumberInAtBat = 1, isPitchCounted = true) }
            )
        }
        val extraBall = PitchRecord(
            id = 10L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "ボール", eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true,
            battingOrder = 1, runnerStatusBefore = "100", runnerStatusAfter = "100"
        )
        val tenthAtBat = f.atBat(
            11L, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)),
            before = "100", after = "100",
            extra = { it.copy(pitchNumberInAtBat = 2, isPitchCounted = true) }
        )
        val sheet = f.sheet(firstNine + extraBall + tenthAtBat)
        assertEquals(9, sheet.inningColumnStats[0]?.pitches)
        assertEquals(9, sheet.inningColumnStats[0]?.cumulativePitches)
        assertEquals(2, sheet.inningColumnStats[1]?.pitches)
        assertEquals(11, sheet.inningColumnStats[1]?.cumulativePitches)
    }

    @Test
    fun computeFieldingByOrder_droppedThirdStrikeUsesSequence() {
        val f = fixture()
        val dtsOut = f.atBat(
            1, 1, "振り逃げ(アウト)", "アウト",
            listOf(RunnerMovement(f.vPlayers[0].id, 0, 0, isOut = true, outCount = 1)),
            extra = { it.copy(pitchResult = "ストライク", playSequence = "2-3") }
        )
        val rows = f.sheet(listOf(dtsOut), isTop = false).rows
        assertEquals(0, rows[1].putOuts) // 捕手(2番)は刺殺ではなく補殺
        assertEquals(1, rows[1].assists)
        assertEquals(1, rows[2].putOuts) // 一塁手(3番)に刺殺
    }

    @Test
    fun computeFieldingByOrder_hitWithBatterThrownOutCountsFielding() {
        val f = fixture()
        val hitOut = f.atBat(
            1, 1, "単打", "安打",
            listOf(RunnerMovement(f.vPlayers[0].id, 0, 2, isOut = true, outCount = 1)),
            extra = { it.copy(fielderInvolved = 9, playSequence = "9-4") }
        )
        val rows = f.sheet(listOf(hitOut), isTop = false).rows
        assertEquals(1, rows[8].assists) // 右翼手(9番)
        assertEquals(1, rows[3].putOuts) // 二塁手(4番)
    }

    @Test
    fun computeFieldingByOrder_fieldersChoiceFallbackToPlaySequence() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val fc = f.atBat(
            2, 2, "野選", "野選",
            listOf(
                RunnerMovement(f.vPlayers[0].id, 1, 2, isOut = true, outCount = 1),
                RunnerMovement(f.vPlayers[1].id, 0, 1, isOut = false)
            ),
            before = "100", after = "100",
            extra = { it.copy(playSequence = "6-4", runnerOutSequence = null) }
        )
        val rows = f.sheet(listOf(r1, fc), isTop = false).rows
        assertEquals(1, rows[5].assists) // 遊撃手(6番)
        assertEquals(1, rows[3].putOuts) // 二塁手(4番)
    }

    @Test
    fun batterGameStats_obpExcludesSacBuntAndIncludesSacFly() {
        val stats = BatterGameStats(
            playerId = 1L,
            plateAppearances = 5,
            atBats = 1,
            hits = 1,
            walks = 1,
            sacrificeBunts = 1,
            sacrificeFlies = 1
        )
        assertEquals(".667", stats.onBasePercentage)
    }

    @Test
    fun buildScoreSheetModel_runningHomeRunDoesNotConsumeExtraRunForBatter() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val r2 = f.atBat(2, 2, "二塁打", "安打", listOf(RunnerMovement(f.vPlayers[1].id, 0, 2)), before = "100", after = "110")
        val r3 = f.atBat(
            3, 3, "ランニング本塁打", "安打", emptyList(),
            before = "110", after = "000",
            extra = { it.copy(runsScored = 2) }
        )
        val sheet = f.sheet(listOf(r1, r2, r3))
        assertTrue(sheet.cells[Pair(0, 2)]!!.scored)  // 2塁走者生還
        assertFalse(sheet.cells[Pair(0, 1)]!!.scored) // 1塁走者は生還しない（残り1点のみ）
    }

    @Test
    fun buildScoreSheetModel_legacyRunnerOutIncludesInterference() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val interference = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "守備妨害",
            eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false, battingOrder = 1,
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            runnerMovements = emptyList()
        )
        val sheet = f.sheet(listOf(r1, interference))
        assertTrue(sheet.cells[Pair(0, 1)]!!.isOut)
    }

    @Test
    fun foulFlyDropError_incrementsStrikesUpToTwoAndAtBatPitchCount() {
        val f = fixture()
        val foulErr1 = PitchRecord(
            id = 1L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "ファウル", playResultType = "エラー", playResultDetail = "ファウル落球エラー",
            fielderInvolved = 2, errorFielder = 2, eventType = PitchRecord.EVENT_RUNNER,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            battingOrder = 1, isPitchCounted = true, isEarnedRun = false
        )
        val foulErr2 = foulErr1.copy(id = 2L, pitchNumberInAtBat = 2)
        val foulErr3 = foulErr1.copy(id = 3L, pitchNumberInAtBat = 3)

        val live1 = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(foulErr1))
        assertEquals(1, live1.strikes)
        assertEquals(1, live1.currentAtBatPitchCount)

        val live3 = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(foulErr1, foulErr2, foulErr3))
        assertEquals(2, live3.strikes)
        assertEquals(3, live3.currentAtBatPitchCount)
        assertEquals(3, live3.homeTeamStats.errors)
        val pStats = live3.pitcherStatsMap[f.hPlayers[0].id]!!
        assertEquals(3, pStats.pitchCount)
        assertEquals(pStats.pitchCount, pStats.balls + pStats.strikes)
    }

    @Test
    fun runnerEventWithDirectPitchCount_preservesPitchCountBallsStrikesInvariant() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val runnerEvent = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁",
            eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2, isPitchCounted = true,
            runnerStatusBefore = "100", runnerStatusAfter = "010",
            runnerMovements = listOf(RunnerMovement(f.vPlayers[0].id, 1, 2, cause = "S"))
        )
        val live = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(r1, runnerEvent))
        val pStats = live.pitcherStatsMap[f.hPlayers[0].id]!!
        assertEquals(2, pStats.pitchCount)
        assertEquals(0, pStats.balls)
        assertEquals(1, pStats.strikes)
    }

    @Test
    fun manualInningChange_creditsIndividualRunnerLeftOnBase() {
        val f = fixture()
        val r1 = f.atBat(1, 1, "単打", "安打", listOf(RunnerMovement(f.vPlayers[0].id, 0, 1)), after = "100")
        val r2 = f.atBat(
            2, 2, "単打", "安打",
            listOf(RunnerMovement(f.vPlayers[0].id, 1, 2), RunnerMovement(f.vPlayers[1].id, 0, 1)),
            before = "100", after = "110"
        )
        val manualChange = PitchRecord(
            id = 3L, gameId = f.game.id, inning = 1, isTop = false,
            batterId = f.vPlayers[2].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "チェンジ", playResultType = "その他", playResultDetail = "攻守交代",
            runnerStatusBefore = "110", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_INNING_CHANGE, isPitchCounted = false
        )
        val live = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(r1, r2, manualChange))
        assertEquals(2, live.visitorTeamStats.leftOnBase)
        assertEquals(1, live.batterStatsMap[f.vPlayers[0].id]?.leftOnBase)
        assertEquals(1, live.batterStatsMap[f.vPlayers[1].id]?.leftOnBase)
        assertEquals(0, live.batterStatsMap[f.vPlayers[2].id]?.leftOnBase ?: 0)
    }

    @Test
    fun tiebreakPlacedRunners_areExcludedFromPitcherEarnedRuns() {
        val f = fixture()
        val tbPlace = PitchRecord(
            id = 1L, gameId = f.game.id, inning = 8, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "タイブレーク配置",
            eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
            runnerStatusBefore = "000", runnerStatusAfter = "110",
            runnerMovements = listOf(
                RunnerMovement(f.vPlayers[0].id, 0, 1),
                RunnerMovement(f.vPlayers[1].id, 0, 2)
            )
        )
        val hr = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 8, isTop = true,
            batterId = f.vPlayers[2].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3, isPitchCounted = true,
            runsScored = 3, rbi = 3, isEarnedRun = true,
            runnerStatusBefore = "110", runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(f.vPlayers[1].id, 2, 4),
                RunnerMovement(f.vPlayers[0].id, 1, 4),
                RunnerMovement(f.vPlayers[2].id, 0, 4)
            )
        )
        val live = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(tbPlace, hr))
        val pStats = live.pitcherStatsMap[f.hPlayers[0].id]!!
        assertEquals(3, pStats.runsAllowed)
        assertEquals(1, pStats.earnedRuns)
    }

    @Test
    fun runnerMovementsScore_countsIndividualRunsOnlyOnce() {
        val f = fixture()
        val hr = PitchRecord(
            id = 1L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1, isPitchCounted = true,
            runsScored = 1, rbi = 1, isEarnedRun = true,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            runnerMovements = listOf(RunnerMovement(f.vPlayers[0].id, 0, 4))
        )
        val live = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(hr))
        assertEquals(1, live.batterStatsMap[f.vPlayers[0].id]!!.runs)
        assertEquals(1, live.visitorTeamStats.runs)
    }

    @Test
    fun hbpIsSeparatedFromWalks_andErrorRunnerIsUnearnedWhenScoring() {
        val f = fixture()
        val hbp = PitchRecord(
            id = 1L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[0].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "死球", playResultType = "四死球", playResultDetail = "死球",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1, isPitchCounted = true,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(f.vPlayers[0].id, 0, 1))
        )
        val errorReach = PitchRecord(
            id = 2L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[1].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2, isPitchCounted = true,
            errorFielder = 6,
            runnerStatusBefore = "100", runnerStatusAfter = "110",
            runnerMovements = listOf(
                RunnerMovement(f.vPlayers[0].id, 1, 2),
                RunnerMovement(f.vPlayers[1].id, 0, 1, cause = "E")
            )
        )
        val hr = PitchRecord(
            id = 3L, gameId = f.game.id, inning = 1, isTop = true,
            batterId = f.vPlayers[2].id, pitcherId = f.hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3, isPitchCounted = true,
            runsScored = 3, rbi = 3, isEarnedRun = true,
            runnerStatusBefore = "110", runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(f.vPlayers[0].id, 2, 4),
                RunnerMovement(f.vPlayers[1].id, 1, 4),
                RunnerMovement(f.vPlayers[2].id, 0, 4)
            )
        )
        val live = GameStateReducer.reduceGameState(f.game, f.lineups, listOf(hbp, errorReach, hr))
        val hbpBatter = live.batterStatsMap[f.vPlayers[0].id]!!
        assertEquals(0, hbpBatter.walks)
        assertEquals(1, hbpBatter.hbp)
        val pStats = live.pitcherStatsMap[f.hPlayers[0].id]!!
        assertEquals(0, pStats.walksAllowed)
        assertEquals(1, pStats.hbpAllowed)
        assertEquals(3, pStats.runsAllowed)
        assertEquals(2, pStats.earnedRuns) // エラー出塁の vPlayers[1] のみ非自責
    }

    @Test
    fun overCountContinue_fiveBallWalkAndFourStrikeout_trackCountsAndResetAfterAtBat() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val batter1 = vPlayers[0].id
        val batter2 = vPlayers[1].id
        val pitcherId = hPlayers[0].id

        // 1番打者: 3ボール → 4球目(続行ボール) → 5球目(四球確定)
        val walkRecords = listOf(
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 2, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 3, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 4L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 4, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1, isOverCountContinue = true, memo = "審判カウント誤り（続行）")
        )
        assertFalse(GameStateReducer.isAtBatFinishedRecord(walkRecords.last(), ballsBefore = 3, strikesBefore = 0))
        val midWalk = GameStateReducer.reduceGameState(game, lineups, walkRecords)
        assertEquals(3, midWalk.balls)
        assertEquals(0, midWalk.strikes)
        assertEquals(1, midWalk.overCountPitchesInAtBat)
        assertEquals(0, midWalk.visitorTeamStats.walks)
        assertEquals(4, midWalk.pitcherStatsMap[pitcherId]?.pitchCount)
        assertEquals(4, midWalk.pitcherStatsMap[pitcherId]?.balls)

        val walkFinish = PitchRecord(
            id = 5L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId,
            pitchNumberInAtBat = 5, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
            runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(batter1, 0, 1, cause = "BB"))
        )
        val afterWalk = GameStateReducer.reduceGameState(game, lineups, walkRecords + walkFinish)
        assertEquals(0, afterWalk.overCountPitchesInAtBat)
        assertEquals(1, afterWalk.batterStatsMap[batter1]?.plateAppearances)
        assertEquals(1, afterWalk.batterStatsMap[batter1]?.walks)
        assertEquals(5, afterWalk.pitcherStatsMap[pitcherId]?.pitchCount)
        assertEquals(5, afterWalk.pitcherStatsMap[pitcherId]?.balls)

        // 2番打者: 2ストライク → 3球目(続行ストライク) → 4球目(三振確定)
        val soRecords = listOf(
            PitchRecord(id = 6L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 1, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            PitchRecord(id = 7L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 2, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            PitchRecord(id = 8L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 3, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2, isOverCountContinue = true, memo = "審判カウント誤り（続行）")
        )
        assertFalse(GameStateReducer.isAtBatFinishedRecord(soRecords.last(), ballsBefore = 0, strikesBefore = 2))
        val midSo = GameStateReducer.reduceGameState(game, lineups, walkRecords + walkFinish + soRecords)
        assertEquals(2, midSo.strikes)
        assertEquals(1, midSo.overCountPitchesInAtBat)
        assertEquals(0, midSo.visitorTeamStats.strikeouts)

        val soFinish = PitchRecord(
            id = 9L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId,
            pitchNumberInAtBat = 4, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
            runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2,
            pitchSubType = PitchRecord.PITCH_SUB_SWING,
            runnerMovements = listOf(RunnerMovement(batter2, 0, 0, isOut = true, outCount = 1, cause = "K"))
        )
        val afterSo = GameStateReducer.reduceGameState(game, lineups, walkRecords + walkFinish + soRecords + soFinish)
        assertEquals(0, afterSo.overCountPitchesInAtBat)
        assertEquals(1, afterSo.batterStatsMap[batter2]?.plateAppearances)
        assertEquals(1, afterSo.batterStatsMap[batter2]?.strikeouts)
        assertEquals(9, afterSo.pitcherStatsMap[pitcherId]?.pitchCount)
        assertEquals(5, afterSo.pitcherStatsMap[pitcherId]?.balls)
        assertEquals(4, afterSo.pitcherStatsMap[pitcherId]?.strikes)
        assertEquals(1, afterSo.outs)
    }

    @Test
    fun reduceGameState_fourOutsInSameHalfInning_clampsPitcherOutsRecordedToThreeLikeStatsCalculator() {
        val game = createGame().copy(isFinished = true)
        val vPlayers = createPlayers(visitorTeam.id, 9, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val records = (0..3).map { idx ->
            PitchRecord(
                id = idx + 1L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = vPlayers[idx].id,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "アウト",
                playResultDetail = "ゴロ",
                outsBefore = idx.coerceAtMost(2),
                outsRecorded = 1,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = idx + 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[idx].id, 0, 0, isOut = true, outCount = idx + 1))
            )
        }

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val snapshot = com.example.baseballscoresheet.data.StatsCalculator.calculate(
            teams = listOf(visitorTeam, homeTeam),
            players = vPlayers + hPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = com.example.baseballscoresheet.data.StatsFilterConfig(
                period = com.example.baseballscoresheet.data.StatsPeriodFilter.ALL
            )
        )
        assertEquals(3, live.pitcherStatsMap[pitcherId]?.outsRecorded)
        assertEquals(3, snapshot.pitchers.find { it.playerId == pitcherId }?.outsRecorded)
    }

    @Test
    fun reduceGameState_skipsNeutralizedAfterThirdOut_addsRunnerEventRuns_andIgnoresPinchRunnerOnEmptyBase() {
        val game = Game(id = 910L, date = "2026-09-20", visitorTeamId = 1L, homeTeamId = 2L, location = "G", memo = "")
        val visitorTeam = Team(id = 1L, name = "先攻", abbreviation = "先", isMyTeam = true)
        val homeTeam = Team(id = 2L, name = "後攻", abbreviation = "後", isMyTeam = false)
        val vPlayers = (1..9).map { Player(id = 100L + it, teamId = 1L, name = "V$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打") }
        val hPlayers = (1..9).map { Player(id = 200L + it, teamId = 2L, name = "H$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打") }
        val lineups = vPlayers.mapIndexed { i, p -> GameLineup(game.id, p.id, 1L, i + 1, "センター", true) } +
            hPlayers.mapIndexed { i, p -> GameLineup(game.id, p.id, 2L, i + 1, "ピッチャー", true) }

        val records = listOf(
            // 1番単打
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1))
            ),
            // 2塁は空なので代走配置されないこと
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代走", subBase = 2, subNewPlayerId = vPlayers[8].id,
                runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            ),
            // EVENT_RUNNER で1番が生還 → 個人得点 +1
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultDetail = "暴投",
                runsScored = 1, outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 4, cause = "WP"))
            ),
            // 3アウト後に無効化されたレコードはスキップされる
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = null, playResultDetail = null,
                outsBefore = 3, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
                runnerMovements = emptyList()
            )
        )
        val live = GameStateReducer.reduceGameState(game, lineups, records)
        assertNull(live.runner2)
        assertEquals(1, live.batterStatsMap[vPlayers[0].id]?.runs)
        assertEquals(0, live.batterStatsMap[vPlayers[2].id]?.plateAppearances ?: 0)
    }

    @Test
    fun reduceGameState_tiebreakWithTwoOutsBefore_preservesTwoOuts() {
        val game = Game(id = 911L, date = "2026-09-21", visitorTeamId = 1L, homeTeamId = 2L, location = "G", memo = "")
        val vPlayers = (1..9).map { Player(id = 100L + it, teamId = 1L, name = "V$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打") }
        val hPlayers = (1..9).map { Player(id = 200L + it, teamId = 2L, name = "H$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打") }
        val lineups = vPlayers.mapIndexed { i, p -> GameLineup(game.id, p.id, 1L, i + 1, "センター", true) } +
            hPlayers.mapIndexed { i, p -> GameLineup(game.id, p.id, 2L, i + 1, "ピッチャー", true) }
        val tiebreak = PitchRecord(
            id = 1L, gameId = game.id, inning = 8, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "走塁", playResultDetail = "タイブレーク配置",
            outsBefore = 2, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[7].id, 0, 1),
                RunnerMovement(vPlayers[6].id, 0, 2)
            )
        )
        val live = GameStateReducer.reduceGameState(game, lineups, listOf(tiebreak))
        assertEquals(2, live.outs)
    }
}
