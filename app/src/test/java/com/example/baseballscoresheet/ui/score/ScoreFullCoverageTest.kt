package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreFullCoverageTest {

    private val visitorTeam = Team(1L, "ビジター", "ビジ", isMyTeam = true)
    private val homeTeam = Team(2L, "ホーム", "ホー", isMyTeam = false)

    private fun createGame() = Game(
        id = 200L,
        date = "2026-12-14",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "",
        isFinished = true
    )

    private fun createPlayers(teamId: Long, idOffset: Long): List<Player> {
        return (1..9).map { i ->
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
            "サード", "ショート", "レフト", "センター", "ライト"
        )
        return players.mapIndexed { idx, p ->
            GameLineup(
                gameId = gameId,
                playerId = p.id,
                teamId = teamId,
                battingOrder = idx + 1,
                position = positions[idx],
                isStarter = true
            )
        }
    }

    @Test
    fun allPlayDetails_areRenderedIntoScoreSheetCells() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val hitDetails = listOf("単打", "二塁打", "エンタイトル二塁打", "三塁打", "本塁打", "ランニング本塁打")
        val outDetails = listOf(
            "ゴロ", "フライ", "ファウルフライ", "ライナー", "インフィールドフライ",
            "犠打", "バント失敗", "犠飛", "併殺打", "三重殺",
            "空振り三振", "見逃し三振", "スリーバント失敗", "守備妨害", "反則打球"
        )
        val walkOtherSafeDetails = listOf("四球", "申告敬遠", "敬遠", "死球", "エラー", "野選", "打撃妨害", "振り逃げ(セーフ)", "走塁妨害")
        val walkOtherOutDetails = listOf("振り逃げ(アウト)")

        val allDetails = hitDetails + outDetails + walkOtherSafeDetails + walkOtherOutDetails

        allDetails.forEachIndexed { idx, detail ->
            val isHit = detail in hitDetails
            val isOut = detail in outDetails || detail in walkOtherOutDetails
            val targetBase = when (detail) {
                "本塁打", "ランニング本塁打" -> 4
                "三塁打" -> 3
                "二塁打", "エンタイトル二塁打" -> 2
                else -> if (isOut) 0 else 1
            }
            val batter = vPlayers[0]
            val playType = GameStateReducer.normalizePlayResultType(detail, isSafe = !isOut || isHit)
            val record = PitchRecord(
                id = (idx + 1).toLong(),
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = batter.id,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = when (detail) {
                    "四球" -> "ボール"
                    "空振り三振", "見逃し三振", "スリーバント失敗", "振り逃げ(セーフ)", "振り逃げ(アウト)" -> "ストライク"
                    else -> "インプレイ"
                },
                playResultType = playType,
                playResultDetail = detail,
                fielderInvolved = 6,
                errorFielder = if (detail == "エラー") 6 else null,
                playSequence = if (detail in listOf("ゴロ", "併殺打", "三重殺", "野選", "振り逃げ(アウト)")) "6-3" else "6",
                runnerStatusBefore = "000",
                runnerStatusAfter = when (targetBase) {
                    1 -> "100"
                    2 -> "010"
                    3 -> "001"
                    else -> "000"
                },
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                runnerMovements = listOf(
                    RunnerMovement(
                        playerId = batter.id,
                        fromBase = 0,
                        toBase = targetBase,
                        isOut = targetBase == 0,
                        outCount = if (targetBase == 0) 1 else null,
                        cause = detail
                    )
                )
            )

            val sheet = GameStateReducer.buildScoreSheetModel(
                isTop = true,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                lineups = lineups,
                allPlayers = vPlayers + hPlayers,
                pitchRecords = listOf(record)
            )

            val cell = sheet.cells[0 to 1]
            assertNotNull("Cell should exist for detail=$detail", cell)
            if (isOut) {
                assertTrue("Expected out cell for $detail", cell!!.isOut)
                assertFalse("Expected non-blank outText for $detail", cell.outText.isNullOrBlank())
            } else {
                assertFalse("Expected non-blank dest1Cause for $detail", cell!!.dest1Cause.isNullOrBlank())
                if (isHit) assertTrue("Expected dest1IsHit for $detail", cell.dest1IsHit)
            }
        }
    }

    @Test
    fun walkFieldersChoiceAndSafeDetails_drawAdvanceLinesBeyondFirstBase() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id

        val details = listOf("四球", "野選", "振り逃げ(セーフ)", "打撃妨害", "走塁妨害")
        details.forEachIndexed { idx, detail ->
            val batter = vPlayers[0]
            val record = PitchRecord(
                id = (idx + 1).toLong(),
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = batter.id,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = if (detail == "四球") "ボール" else "インプレイ",
                playResultType = GameStateReducer.normalizePlayResultType(detail, isSafe = true),
                playResultDetail = detail,
                fielderInvolved = 2,
                playSequence = "2",
                runsScored = 1,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                runnerMovements = listOf(
                    RunnerMovement(playerId = batter.id, fromBase = 0, toBase = 4, isOut = false, cause = detail)
                )
            )
            val sheet = GameStateReducer.buildScoreSheetModel(
                isTop = true,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                lineups = lineups,
                allPlayers = vPlayers + hPlayers,
                pitchRecords = listOf(record)
            )
            val cell = sheet.cells[0 to 1]!!
            assertFalse("dest1Cause missing for $detail", cell.dest1Cause.isNullOrBlank())
            assertFalse("dest2Cause missing for $detail", cell.dest2Cause.isNullOrBlank())
            assertFalse("dest3Cause missing for $detail", cell.dest3Cause.isNullOrBlank())
            assertFalse("destHCause missing for $detail", cell.destHCause.isNullOrBlank())
            assertTrue("scored should be true for $detail", cell.scored)
        }
    }

    @Test
    fun outsExceededAndInvalidThirdOutRun_helpersValidateCorrectly() {
        assertEquals(2, countNewOutsInPlay(0, true, 0, false, null, false, null))
        assertTrue(isOutsExceeded(outsBefore = 2, newOuts = 2))
        assertFalse(isOutsExceeded(outsBefore = 2, newOuts = 1))

        // 2アウト・1,3塁からゴロ打者アウト＋3塁走者生還 -> 第3アウト無効得点
        assertTrue(
            hasInvalidThirdOutRun(
                outsBefore = 2,
                batterDest = 0,
                hasRunner1 = true,
                runner1Dest = 2,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "ゴロ"
            )
        )

        // 1アウト・1,3塁から併殺打＋3塁走者生還 -> 第3アウト無効得点
        assertTrue(
            hasInvalidThirdOutRun(
                outsBefore = 1,
                batterDest = 0,
                hasRunner1 = true,
                runner1Dest = 0,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = true,
                detail = "併殺打"
            )
        )

        // 2アウト・満塁でエラー出塁＋3塁走者生還 -> セーフ進塁なので有効
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 2,
                batterDest = 1,
                hasRunner1 = true,
                runner1Dest = 2,
                hasRunner2 = true,
                runner2Dest = 3,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "エラー"
            )
        )

        // 1アウト・1,3塁で犠飛＋3塁走者生還 -> 2アウトなので有効
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 1,
                batterDest = 0,
                hasRunner1 = true,
                runner1Dest = 1,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "犠飛"
            )
        )
    }

    @Test
    fun pendingPlayRecord_setsCellIsPendingAndRemainsIncludedInStats() {
        val game = createGame()
        val vPlayers = createPlayers(visitorTeam.id, 1000L)
        val hPlayers = createPlayers(homeTeam.id, 2000L)
        val lineups = createLineups(game.id, visitorTeam.id, vPlayers) + createLineups(game.id, homeTeam.id, hPlayers)
        val pitcherId = hPlayers[0].id
        val batter1 = vPlayers[0]
        val batter2 = vPlayers[1]

        val pendingSingle = PitchRecord(
            id = 1L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = batter1.id,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(batter1.id, 0, 1, cause = "単打")),
            isPending = true,
            memo = "打球確認"
        )
        val confirmedAtBat = PitchRecord(
            id = 2L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = batter2.id,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "ゴロ",
            fielderInvolved = 6,
            playSequence = "6-3",
            runnerStatusBefore = "100",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(batter1.id, 1, 1, isOut = false, cause = ""),
                RunnerMovement(batter2.id, 0, 0, isOut = true, outCount = 1, cause = "ゴロ")
            ),
            isPending = false
        )
        val pendingSteal = PitchRecord(
            id = 3L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = batter1.id,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "盗塁",
            runnerStatusBefore = "100",
            runnerStatusAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(batter1.id, 1, 2, isOut = false, cause = "S")),
            isPending = true
        )

        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = vPlayers + hPlayers,
            pitchRecords = listOf(pendingSingle, confirmedAtBat, pendingSteal)
        )

        assertTrue(sheet.cells[0 to 1]!!.isPending)
        assertFalse(sheet.cells[0 to 2]!!.isPending)

        // 成績集計には従来通り含まれる
        val stats = StatsCalculator.calculate(
            teams = listOf(visitorTeam, homeTeam),
            players = vPlayers + hPlayers,
            games = listOf(game),
            pitchRecords = listOf(pendingSingle, confirmedAtBat, pendingSteal),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val b1Stats = stats.batters.first { it.playerId == batter1.id }
        assertEquals(1, b1Stats.hits)
        assertEquals(1, b1Stats.stolenBases)
    }
}
