package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ScoreSheetModelBuilder / StatsCalculator / PlayClassification / GameStateReducer の
 * 網羅監査18件（高7・中11）のリグレッションテスト。
 */
class ScoreModelAndStatsAuditTest {

    private val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)
    private val game = Game(
        id = 920L,
        date = "2026-10-03",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "監査18件",
        isFinished = true
    )

    private fun players(teamId: Long, offset: Long, count: Int = 10) = (1..count).map { i ->
        Player(
            id = offset + i,
            teamId = teamId,
            name = "選手${teamId}_$i",
            kana = "",
            defaultUniformNumber = i,
            throwBat = "右投右打"
        )
    }

    private fun lineups(teamId: Long, list: List<Player>): List<GameLineup> {
        val pos = listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        return list.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, teamId, idx + 1, pos[idx], isStarter = true)
        }
    }

    // 1. 三重殺（5-4-3）で合計 PO = 3 が計上されること
    @Test
    fun triplePlay_sequence543_recordsThreePutOuts() {
        val vPlayers = players(visitorTeam.id, 1000L, 9)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val hLineups = lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                playSequence = "5-4-3", battingOrder = 3,
                runnerStatusBefore = "110", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[1].id, 2, 0, isOut = true, outCount = 1),
                    RunnerMovement(vPlayers[0].id, 1, 0, isOut = true, outCount = 2),
                    RunnerMovement(vPlayers[2].id, 0, 0, isOut = true, outCount = 3)
                )
            )
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(records, hLineups)
        assertEquals(3, fielding.values.sumOf { it.putOuts })
    }

    // 2. playSequence 空の併殺打・三重殺でも PO が併殺打=2, 三重殺=3 計上されること
    @Test
    fun emptySequenceDpAndTp_recordsFullPutOuts() {
        val vPlayers = players(visitorTeam.id, 1000L, 9)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val hLineups = lineups(homeTeam.id, hPlayers)

        val dpRec = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
            fielderInvolved = 3, playSequence = null,
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
        )
        val tpRec = PitchRecord(
            id = 2L, gameId = game.id, inning = 2, isTop = true,
            batterId = vPlayers[2].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
            fielderInvolved = 5, playSequence = "",
            runnerStatusBefore = "110", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
        )

        assertEquals(2, ScoreSheetModelBuilder.computeFieldingByOrder(listOf(dpRec), hLineups).values.sumOf { it.putOuts })
        assertEquals(3, ScoreSheetModelBuilder.computeFieldingByOrder(listOf(tpRec), hLineups).values.sumOf { it.putOuts })
    }

    // 3. 走塁アウトで playSequence="" でも runnerOutSequence へフォールバックして PO/A が計上されること
    @Test
    fun runnerOut_blankPlaySequence_fallsBackToRunnerOutSequence() {
        val vPlayers = players(visitorTeam.id, 1000L, 9)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val hLineups = lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "盗塁死",
                playSequence = "", runnerOutSequence = "2-6",
                runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 2, isOut = true, outCount = 1))
            )
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(records, hLineups)
        assertEquals(1, fielding[2]?.assists) // 捕手
        assertEquals(1, fielding[6]?.putOuts) // 遊撃
    }

    // 5. メタ欠落の4球目ボール／3球目ストライクが GameStateReducer / StatsCalculator / ScoreStatsUtils / ScoreSheetModelBuilder で一致
    @Test
    fun metadataLessFourBallsAndThreeStrikes_consistentAcrossAllCalculators() {
        val vPlayers = players(visitorTeam.id, 1000L, 9)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val allPlayers = vPlayers + hPlayers
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)

        val records = listOf(
            // 1番（ホーム攻撃）: メタ欠落の4球目ボール -> 四球
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[0].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 1, pitchResult = "ボール", battingOrder = 1, runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[0].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 2, pitchResult = "ボール", battingOrder = 1, runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[0].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 3, pitchResult = "ボール", battingOrder = 1, runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 4L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[0].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 4, pitchResult = "ボール", battingOrder = 1, runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH),
            // 2番: メタ欠落の3球目ストライク -> 空振り三振
            PitchRecord(id = 5L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[1].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 1, pitchResult = "ストライク", battingOrder = 2, runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 6L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[1].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 2, pitchResult = "ストライク", battingOrder = 2, runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 7L, gameId = game.id, inning = 1, isTop = false, batterId = hPlayers[1].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 3, pitchResult = "ストライク", battingOrder = 2, runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH)
        )

        val reduced = GameStateReducer.reduceGameState(game, allLineups, records)
        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = false, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = allLineups, allPlayers = allPlayers, pitchRecords = records
        )
        val quickBatter1 = ScoreStatsUtils.calculateBatterStats(records, hPlayers[0].id, isTop = false)
        val quickBatter2 = ScoreStatsUtils.calculateBatterStats(records, hPlayers[1].id, isTop = false)
        val calcBatters = StatsCalculator.calculate(
            teams = listOf(visitorTeam, homeTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        ).batters.associateBy { it.playerId }

        assertEquals(1, reduced.batterStatsMap[hPlayers[0].id]?.walks)
        assertEquals(1, quickBatter1.walks)
        assertEquals(1, calcBatters[hPlayers[0].id]?.walks)
        assertEquals(1, sheet.rows.first { it.battingOrder == 1 }.stats.walks)
        assertEquals(sheet.symbols.walk, sheet.cells[0 to 1]?.dest1Cause)

        assertEquals(1, reduced.batterStatsMap[hPlayers[1].id]?.strikeouts)
        assertEquals(1, quickBatter2.strikeouts)
        assertEquals(1, calcBatters[hPlayers[1].id]?.strikeouts)
        assertEquals(1, sheet.rows.first { it.battingOrder == 2 }.stats.strikeouts)
        assertEquals(sheet.symbols.strikeoutSwinging, sheet.cells[0 to 2]?.outText)
    }

    // 6. EVENT_PITCH 三振（振り逃げ等）で RBI が個人・チーム双方に加算されること
    @Test
    fun eventPitchStrikeout_recordsBatterAndTeamRbi() {
        val vPlayers = players(visitorTeam.id, 1000L, 9)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                runsScored = 1, rbi = 1, battingOrder = 1,
                runnerStatusBefore = "111", runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        assertEquals(1, state.batterStatsMap[vPlayers[0].id]?.rbi)
        assertEquals(1, state.visitorTeamStats.rbi)
    }

    // 8. 一塁手単独ゴロ（f == 3）で架空補殺が加算されないこと
    @Test
    fun soloFirstBasemanGroundout_doesNotAddAssist() {
        val vPlayers = players(visitorTeam.id, 1000L, 9)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val hLineups = lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                fielderInvolved = 3, playSequence = null,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
            )
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(records, hLineups)
        assertEquals(1, fielding[3]?.putOuts)
        assertEquals(0, fielding[3]?.assists ?: 0)
    }

    // 12, 14, 15: PH→PRラベル保持、フライタッチアップ時エラー保持、ゴロ送球エラー位置（6E-3）
    @Test
    fun wasedaNotation_preservesPhToPrLabel_flyErrorCause_andGroundErrorPosition() {
        val vPlayers = players(visitorTeam.id, 1000L, 10)
        val hPlayers = players(homeTeam.id, 2000L, 9)
        val allPlayers = vPlayers + hPlayers
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代打",
                subNewPlayerId = vPlayers[9].id, battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[9].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                errorFielder = 6, playSequence = "6-3", battedBallType = "ゴロ", battingOrder = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(vPlayers[9].id, 0, 1))
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[9].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultDetail = "代走",
                subBase = 1, subNewPlayerId = vPlayers[8].id, battingOrder = 1,
                runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            PitchRecord(
                id = 4L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                fielderInvolved = 8, battingOrder = 2,
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[8].id, 1, 2, cause = "E8", scoredByError = true),
                    RunnerMovement(vPlayers[1].id, 0, 0, isOut = true, outCount = 1)
                )
            )
        )

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = allLineups, allPlayers = allPlayers, pitchRecords = records
        )

        val cell = sheet.cells[0 to 1]
        assertTrue(cell?.battingSubLabel == "${sheet.symbols.pinchHitter}→${sheet.symbols.pinchRunner}")
        assertEquals("6${sheet.symbols.error}-3", cell?.dest1Cause)
        assertEquals("E8", cell?.dest2Cause)
    }

    // 5a. PlayClassification.effectivePlayResultType が旧データの誤分類を正規化すること
    @Test
    fun playClassification_effectivePlayResultType_normalizesLegacyMisclassification() {
        val rec = PitchRecord(
            id = 1L, gameId = game.id, inning = 1, isTop = true,
            batterId = 1001L, pitcherId = 2001L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "エラー",
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
        )
        assertEquals("エラー", PlayClassification.effectivePlayResultType(rec))
        assertEquals("エラー", GameStateReducer.effectivePlayResultType(rec))
    }
}
