package com.example.baseballscoresheet.domain

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.ScoreSheetLayoutHelper
import com.example.baseballscoresheet.ui.detail.ScoreSheetRenderer
import com.example.baseballscoresheet.ui.score.FieldingSummary
import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealGameEdgeCaseRegressionTest {

    private val visitorTeam = Team(id = 1L, name = "架空ブルーウェーブ", abbreviation = "青波", isMyTeam = true)
    private val homeTeam = Team(id = 2L, name = "架空レッドホークス", abbreviation = "赤鷹", isMyTeam = false)

    private fun createGame(endReason: String = "", isFinished: Boolean = false): Game = Game(
        id = 100L,
        date = "2026-08-15",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "架空中央グラウンド",
        memo = "回帰テスト用試合",
        isFinished = isFinished,
        endReason = endReason
    )

    private fun createStandardPlayers(teamId: Long, idOffset: Long, prefix: String, count: Int = 9): List<Player> =
        (1..count).map { idx ->
            Player(
                id = idOffset + idx,
                teamId = teamId,
                name = "${prefix}選手$idx",
                kana = "かくう$idx",
                defaultUniformNumber = idx,
                throwBat = "右投右打",
                defaultPosition = POSITION_NAMES[(idx - 1) % POSITION_NAMES.size]
            )
        }

    private fun createStandardLineups(gameId: Long, teamId: Long, players: List<Player>): List<GameLineup> =
        players.mapIndexed { idx, p ->
            GameLineup(
                gameId = gameId,
                playerId = p.id,
                teamId = teamId,
                battingOrder = idx + 1,
                position = POSITION_NAMES[idx % POSITION_NAMES.size],
                isStarter = true,
                uniformNumber = p.defaultUniformNumber
            )
        }

    private fun buildFixture(): TestFixture {
        val game = createGame()
        val visitorPlayers = createStandardPlayers(visitorTeam.id, 100L, "青波")
        val homePlayers = createStandardPlayers(homeTeam.id, 200L, "赤鷹")
        val lineups = createStandardLineups(game.id, visitorTeam.id, visitorPlayers) +
            createStandardLineups(game.id, homeTeam.id, homePlayers)
        return TestFixture(game, visitorPlayers, homePlayers, lineups, visitorPlayers + homePlayers)
    }

    @Test
    fun computeFieldingByOrder_secondLinerDoublePlay4To6AndUnassistedPitcherLiner1() {
        val fixture = buildFixture()
        val homeLineups = GameStateReducer.getTeamOrder(fixture.lineups, homeTeam.id)
        val pitcherId = fixture.homePlayers[0].id
        val batter1 = fixture.visitorPlayers[0].id
        val batter2 = fixture.visitorPlayers[1].id
        val batter3 = fixture.visitorPlayers[2].id
        val batter4 = fixture.visitorPlayers[3].id

        val dp46 = PitchRecord(
            id = 1L,
            gameId = fixture.game.id,
            inning = 1,
            isTop = true,
            batterId = batter2,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "併殺打",
            fielderInvolved = 4,
            playSequence = "4-6",
            outsBefore = 0,
            outsRecorded = 2,
            runnerStatusBefore = "100",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 2,
            battedBallType = "ライナー",
            runnerMovements = listOf(
                RunnerMovement(playerId = batter1, fromBase = 1, toBase = 0, isOut = true, outCount = 2, cause = "DP"),
                RunnerMovement(playerId = batter2, fromBase = 0, toBase = 0, isOut = true, outCount = 1, cause = "¯4")
            )
        )

        val unassistedPitcherDp = PitchRecord(
            id = 2L,
            gameId = fixture.game.id,
            inning = 2,
            isTop = true,
            batterId = batter4,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "併殺打",
            fielderInvolved = 1,
            playSequence = "1",
            outsBefore = 0,
            outsRecorded = 2,
            runnerStatusBefore = "010",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 4,
            battedBallType = "ライナー",
            runnerMovements = listOf(
                RunnerMovement(playerId = batter3, fromBase = 2, toBase = 0, isOut = true, outCount = 2, cause = "DP"),
                RunnerMovement(playerId = batter4, fromBase = 0, toBase = 0, isOut = true, outCount = 1, cause = "¯1")
            )
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(listOf(dp46, unassistedPitcherDp), homeLineups)

        // 4番（セカンド）: PO+1, A+1 / 6番（ショート）: PO+1, A+0 / 1番（ピッチャー）: PO+2, A+0
        assertEquals(FieldingSummary(putOuts = 1, assists = 1, errors = 0), fielding[4])
        assertEquals(FieldingSummary(putOuts = 1, assists = 0, errors = 0), fielding[6])
        assertEquals(FieldingSummary(putOuts = 2, assists = 0, errors = 0), fielding[1])
    }

    @Test
    fun wildPitchCombos_walkWithWp_strikeoutWithWpScore_andDroppedThirdStrikeWpScore() {
        val fixture = buildFixture()
        val pitcherId = fixture.homePlayers[0].id
        val r1 = fixture.visitorPlayers[0].id
        val r2 = fixture.visitorPlayers[1].id
        val r3 = fixture.visitorPlayers[2].id
        val r4 = fixture.visitorPlayers[3].id

        val records = listOf(
            // 1番打者: 単打で出塁
            PitchRecord(
                id = 1L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = r1,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 8,
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(r1, fromBase = 0, toBase = 1))
            ),
            // 2番打者: 四球＋同時暴投で1塁走者r1が3塁まで進塁
            PitchRecord(
                id = 2L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = r2,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 4,
                pitchResult = "ボール",
                playResultType = "四死球",
                playResultDetail = "四球",
                runnerStatusBefore = "100",
                runnerStatusAfter = "101",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 2,
                memo = "暴投進塁",
                runnerMovements = listOf(
                    RunnerMovement(r1, fromBase = 1, toBase = 3, cause = "WP"),
                    RunnerMovement(r2, fromBase = 0, toBase = 1, cause = "B")
                )
            ),
            // 3番打者: 空振り三振＋同時暴投で3塁走者r1が生還、r2が2塁進塁
            PitchRecord(
                id = 3L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = r3,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 3,
                pitchResult = "ストライク",
                playResultType = "アウト",
                playResultDetail = "空振り三振",
                outsBefore = 0,
                outsRecorded = 1,
                runsScored = 1,
                runnerStatusBefore = "101",
                runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 3,
                memo = "暴投進塁",
                runnerMovements = listOf(
                    RunnerMovement(r1, fromBase = 3, toBase = 4, cause = "WP"),
                    RunnerMovement(r2, fromBase = 1, toBase = 2, cause = "WP"),
                    RunnerMovement(r3, fromBase = 0, toBase = 0, isOut = true, outCount = 1, cause = "SO")
                )
            ),
            // 4番打者: 暴投振り逃げ(セーフ)で2塁走者r2が生還
            PitchRecord(
                id = 4L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = r4,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 3,
                pitchResult = "ストライク",
                playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)",
                outsBefore = 1,
                outsRecorded = 0,
                runsScored = 1,
                runnerStatusBefore = "010",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 4,
                memo = "暴投",
                runnerMovements = listOf(
                    RunnerMovement(r2, fromBase = 2, toBase = 4, cause = "WP"),
                    RunnerMovement(r4, fromBase = 0, toBase = 1, cause = "WP")
                )
            )
        )

        val live = GameStateReducer.reduceGameState(fixture.game, fixture.lineups, records)
        val pStats = live.pitcherStatsMap[pitcherId]
        assertNotNull(pStats)
        assertEquals(3, pStats?.wildPitches)
        assertEquals(2, live.visitorTotalRuns)
        assertEquals(r4, live.runner1)
        assertNull(live.runner2)
        assertNull(live.runner3)
        assertEquals(1, live.outs)
    }

    @Test
    fun compoundErrorPlays_fieldersChoiceE4_droppedThirdStrikeBadThrow_andSacBuntBadThrow() {
        val fixture = buildFixture()
        val pitcherId = fixture.homePlayers[0].id
        val b1 = fixture.visitorPlayers[0].id
        val b2 = fixture.visitorPlayers[1].id
        val b3 = fixture.visitorPlayers[2].id
        val b4 = fixture.visitorPlayers[3].id

        val records = listOf(
            // 1番: 単打で出塁
            PitchRecord(
                id = 1L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = b1,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 7,
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(b1, fromBase = 0, toBase = 1))
            ),
            // 2番: 野選＋E4複合エラー（b1が3塁、b2が2塁へ進塁）
            PitchRecord(
                id = 2L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = b2,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "野選",
                playResultDetail = "野選",
                fielderInvolved = 4,
                errorFielder = 4,
                playSequence = "4-6",
                runnerStatusBefore = "100",
                runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 2,
                isEarnedRun = false,
                runnerMovements = listOf(
                    RunnerMovement(b1, fromBase = 1, toBase = 3, cause = "E4"),
                    RunnerMovement(b2, fromBase = 0, toBase = 2, cause = "FC+E4")
                )
            ),
            // 3番: 振り逃げ＋捕手悪送球（E2）
            PitchRecord(
                id = 3L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = b3,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 3,
                pitchResult = "ストライク",
                playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)",
                errorFielder = 2,
                runsScored = 1,
                runnerStatusBefore = "011",
                runnerStatusAfter = "101",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 3,
                isEarnedRun = false,
                runnerMovements = listOf(
                    RunnerMovement(b1, fromBase = 3, toBase = 4, cause = "E2", scoredByError = true),
                    RunnerMovement(b2, fromBase = 2, toBase = 3, cause = "E2"),
                    RunnerMovement(b3, fromBase = 0, toBase = 1, cause = "E2")
                )
            ),
            // 4番: 犠打＋悪送球（E5）
            PitchRecord(
                id = 4L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = b4,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "エラー",
                playResultDetail = "犠打",
                fielderInvolved = 5,
                errorFielder = 5,
                playSequence = "5-3",
                runsScored = 1,
                runnerStatusBefore = "101",
                runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 4,
                isEarnedRun = false,
                runnerMovements = listOf(
                    RunnerMovement(b2, fromBase = 3, toBase = 4, cause = "E5", scoredByError = true),
                    RunnerMovement(b3, fromBase = 1, toBase = 2, cause = "E5"),
                    RunnerMovement(b4, fromBase = 0, toBase = 1, cause = "E5")
                )
            )
        )

        val live = GameStateReducer.reduceGameState(fixture.game, fixture.lineups, records)
        assertEquals(3, live.homeTeamStats.errors)
        assertEquals(2, live.visitorTotalRuns)
        assertEquals(b4, live.runner1)
        assertEquals(b3, live.runner2)
        assertNull(live.runner3)

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = fixture.game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = fixture.lineups,
            allPlayers = fixture.allPlayers,
            pitchRecords = records
        )
        assertEquals(3, sheet.inningColumnStats[0]?.errors)
    }

    @Test
    fun doubleErrorInSinglePlay_sameFielderE8AndDistinctFieldersE4E9_countsTwoErrorsEverywhere() {
        val fixture = buildFixture()
        val pitcherId = fixture.homePlayers[0].id
        val b1 = fixture.visitorPlayers[0].id
        val b2 = fixture.visitorPlayers[1].id

        val records = listOf(
            // 同一野手による連続失策 E8+E8
            PitchRecord(
                id = 1L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = b1,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "エラー",
                playResultDetail = "エラー",
                fielderInvolved = 8,
                errorFielder = 8,
                secondaryErrorFielder = 8,
                runnerStatusBefore = "000",
                runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                isEarnedRun = false,
                runnerMovements = listOf(RunnerMovement(b1, fromBase = 0, toBase = 2, cause = "E8+E8"))
            ),
            // 別野手による連続失策 E4+E9
            PitchRecord(
                id = 2L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = b2,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "エラー",
                playResultDetail = "エラー",
                fielderInvolved = 4,
                errorFielder = 4,
                secondaryErrorFielder = 9,
                runnerStatusBefore = "010",
                runnerStatusAfter = "101",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 2,
                isEarnedRun = false,
                runnerMovements = listOf(
                    RunnerMovement(b1, fromBase = 2, toBase = 3, cause = "E9"),
                    RunnerMovement(b2, fromBase = 0, toBase = 1, cause = "E4")
                )
            )
        )

        val live = GameStateReducer.reduceGameState(fixture.game, fixture.lineups, records)
        assertEquals(4, live.homeTeamStats.errors)

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = fixture.game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = fixture.lineups,
            allPlayers = fixture.allPlayers,
            pitchRecords = records
        )
        assertEquals(4, sheet.inningColumnStats[0]?.errors)

        val homeLineups = GameStateReducer.getTeamOrder(fixture.lineups, homeTeam.id)
        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(records, homeLineups)
        assertEquals(2, fielding[8]?.errors)
        assertEquals(1, fielding[4]?.errors)
        assertEquals(1, fielding[9]?.errors)
    }

    @Test
    fun twoOutBasesLoadedDroppedThirdStrikeSafe_isUnearnedRunZeroEarned() {
        val fixture = buildFixture()
        val pitcherId = fixture.homePlayers[0].id
        val r1 = fixture.visitorPlayers[0].id
        val r2 = fixture.visitorPlayers[1].id
        val r3 = fixture.visitorPlayers[2].id
        val batter = fixture.visitorPlayers[3].id

        val record = PitchRecord(
            id = 10L,
            gameId = fixture.game.id,
            inning = 1,
            isTop = true,
            batterId = batter,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 3,
            pitchResult = "ストライク",
            playResultType = "その他",
            playResultDetail = "振り逃げ(セーフ)",
            outsBefore = 2,
            outsRecorded = 0,
            runsScored = 1,
            runnerStatusBefore = "111",
            runnerStatusAfter = "111",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 4,
            isEarnedRun = false,
            runnerMovements = listOf(
                RunnerMovement(r3, fromBase = 3, toBase = 4, cause = "PB", scoredByError = true),
                RunnerMovement(r2, fromBase = 2, toBase = 3, cause = "PB"),
                RunnerMovement(r1, fromBase = 1, toBase = 2, cause = "PB"),
                RunnerMovement(batter, fromBase = 0, toBase = 1, cause = "PB")
            )
        )

        assertEquals(0, PlayClassification.computeEarnedRuns(record))
        val live = GameStateReducer.reduceGameState(fixture.game, fixture.lineups, listOf(record))
        val pStats = live.pitcherStatsMap[pitcherId]
        assertNotNull(pStats)
        assertEquals(1, pStats?.runsAllowed)
        assertEquals(0, pStats?.earnedRuns)
    }

    @Test
    fun midAtBatFoulDropError_addsErrorAndKeepsAtBatContinuing() {
        val fixture = buildFixture()
        val pitcherId = fixture.homePlayers[0].id
        val batter = fixture.visitorPlayers[0].id

        val foulDrop = PitchRecord(
            id = 1L,
            gameId = fixture.game.id,
            inning = 1,
            isTop = true,
            batterId = batter,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 2,
            pitchResult = "ファウル",
            playResultType = "エラー",
            playResultDetail = "ファウル落球エラー",
            fielderInvolved = 3,
            outsBefore = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER,
            battingOrder = 1,
            runnerMovements = emptyList(),
            isPitchCounted = true,
            errorFielder = 3,
            isEarnedRun = false
        )

        val live = GameStateReducer.reduceGameState(fixture.game, fixture.lineups, listOf(foulDrop))
        assertEquals(1, live.homeTeamStats.errors)
        assertEquals(0, live.outs)
        assertEquals(0, live.visitorBatterIndex)
        assertEquals(0, live.batterStatsMap[batter]?.plateAppearances ?: 0)
        assertEquals(1, live.pitcherStatsMap[pitcherId]?.pitchCount)

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = fixture.game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = fixture.lineups,
            allPlayers = fixture.allPlayers,
            pitchRecords = listOf(foulDrop)
        )
        assertEquals(1, sheet.inningColumnStats[0]?.errors)
    }

    @Test
    fun hitWithRunnerInterference_showsIP4AndIP5InScoreSheetCells() {
        val fixture = buildFixture()
        val pitcherId = fixture.homePlayers[0].id
        val r1 = fixture.visitorPlayers[0].id
        val r2 = fixture.visitorPlayers[1].id
        val batter1 = fixture.visitorPlayers[2].id
        val batter2 = fixture.visitorPlayers[3].id

        val records = listOf(
            PitchRecord(
                id = 1L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = r1,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 8,
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(r1, fromBase = 0, toBase = 1))
            ),
            PitchRecord(
                id = 2L,
                gameId = fixture.game.id,
                inning = 1,
                isTop = true,
                batterId = batter1,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 4,
                outsBefore = 0,
                outsRecorded = 1,
                runnerStatusBefore = "100",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 3,
                runnerMovements = listOf(
                    RunnerMovement(r1, fromBase = 1, toBase = 0, isOut = true, outCount = 1, cause = "IP4"),
                    RunnerMovement(batter1, fromBase = 0, toBase = 1)
                )
            ),
            PitchRecord(
                id = 3L,
                gameId = fixture.game.id,
                inning = 2,
                isTop = true,
                batterId = r2,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "二塁打",
                fielderInvolved = 7,
                runnerStatusBefore = "000",
                runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(r2, fromBase = 0, toBase = 2))
            ),
            PitchRecord(
                id = 4L,
                gameId = fixture.game.id,
                inning = 2,
                isTop = true,
                batterId = batter2,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 5,
                outsBefore = 0,
                outsRecorded = 1,
                runnerStatusBefore = "010",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(r2, fromBase = 2, toBase = 0, isOut = true, outCount = 1, cause = "IP5"),
                    RunnerMovement(batter2, fromBase = 0, toBase = 1)
                )
            )
        )

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = fixture.game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = fixture.lineups,
            allPlayers = fixture.allPlayers,
            pitchRecords = records
        )

        val r1Cell = sheet.cells[Pair(0, 1)]
        val r2Cell = sheet.cells[Pair(1, 2)]
        assertNotNull(r1Cell)
        assertNotNull(r2Cell)
        assertEquals("IP4", r1Cell?.outText)
        assertEquals("IP4", r1Cell?.dest2Cause)
        assertEquals("IP5", r2Cell?.outText)
        assertEquals("IP5", r2Cell?.dest3Cause)
    }

    @Test
    fun extremeGameStress_15Innings_tiebreak_6Pitchers_13BattersInInning_6Pickoffs_longThrowChain() {
        val visitorPlayers = createStandardPlayers(visitorTeam.id, 100L, "青波", count = 9)
        val homePlayers = createStandardPlayers(homeTeam.id, 200L, "赤鷹", count = 12)
        val game = createGame(isFinished = true)
        val lineups = createStandardLineups(game.id, visitorTeam.id, visitorPlayers) +
            createStandardLineups(game.id, homeTeam.id, homePlayers.take(9))
        val allPlayers = visitorPlayers + homePlayers

        val records = mutableListOf<PitchRecord>()
        var nextId = 1L
        var orderIdx = 0
        val pitcherIds = listOf(
            homePlayers[0].id,
            homePlayers[1].id,
            homePlayers[9].id,
            homePlayers[10].id,
            homePlayers[11].id,
            homePlayers[5].id
        )

        // 1〜14回: 各回6投手継投しながら3アウト完了（延長・タイブレーク想定）
        for (inn in 1..14) {
            val pitcherId = pitcherIds[(inn - 1) % pitcherIds.size]
            if (inn == 10) {
                // タイブレーク想定: 6連続牽制イベント
                val batter = visitorPlayers[orderIdx % 9]
                repeat(6) { k ->
                    records.add(
                        PitchRecord(
                            id = nextId++,
                            gameId = game.id,
                            inning = inn,
                            isTop = true,
                            batterId = batter.id,
                            pitcherId = pitcherId,
                            pitchNumberInAtBat = k + 1,
                            pitchResult = "牽制",
                            eventType = PitchRecord.EVENT_RUNNER,
                            battingOrder = (orderIdx % 9) + 1,
                            runnerStatusBefore = "110",
                            runnerStatusAfter = "110",
                            isPitchCounted = false
                        )
                    )
                }
            }
            for (out in 0 until 3) {
                val batter = visitorPlayers[orderIdx % 9]
                val isLongChain = inn == 12 && out == 1
                records.add(
                    PitchRecord(
                        id = nextId++,
                        gameId = game.id,
                        inning = inn,
                        isTop = true,
                        batterId = batter.id,
                        pitcherId = pitcherId,
                        pitchNumberInAtBat = 1,
                        pitchResult = "インプレイ",
                        playResultType = "アウト",
                        playResultDetail = if (isLongChain) "挟殺死" else "ゴロ",
                        playSequence = if (isLongChain) "2-6-5-4-1-4" else "6-3",
                        fielderInvolved = if (isLongChain) 2 else 6,
                        outsBefore = out,
                        outsRecorded = 1,
                        runnerStatusBefore = if (inn >= 10) "110" else "000",
                        runnerStatusAfter = if (inn >= 10) "110" else "000",
                        eventType = PitchRecord.EVENT_AT_BAT,
                        battingOrder = (orderIdx % 9) + 1
                    )
                )
                orderIdx++
            }
        }

        // 15回: 打者一巡超（13打者連続: 10連続単打＋3アウト）
        val closerPitcher = pitcherIds.last()
        var currentR1: Long? = null
        var currentR2: Long? = null
        var currentR3: Long? = null
        for (i in 0 until 10) {
            val batter = visitorPlayers[orderIdx % 9]
            val moves = mutableListOf<RunnerMovement>()
            val runs = if (currentR3 != null) 1 else 0
            if (currentR3 != null) moves.add(RunnerMovement(currentR3, fromBase = 3, toBase = 4))
            if (currentR2 != null) moves.add(RunnerMovement(currentR2, fromBase = 2, toBase = 3))
            if (currentR1 != null) moves.add(RunnerMovement(currentR1, fromBase = 1, toBase = 2))
            moves.add(RunnerMovement(batter.id, fromBase = 0, toBase = 1))
            records.add(
                PitchRecord(
                    id = nextId++,
                    gameId = game.id,
                    inning = 15,
                    isTop = true,
                    batterId = batter.id,
                    pitcherId = closerPitcher,
                    pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ",
                    playResultType = "安打",
                    playResultDetail = "単打",
                    fielderInvolved = 8,
                    runsScored = runs,
                    rbi = runs,
                    runnerStatusBefore = "000",
                    runnerStatusAfter = "100",
                    eventType = PitchRecord.EVENT_AT_BAT,
                    battingOrder = (orderIdx % 9) + 1,
                    runnerMovements = moves
                )
            )
            currentR3 = currentR2
            currentR2 = currentR1
            currentR1 = batter.id
            orderIdx++
        }
        for (out in 0 until 3) {
            val batter = visitorPlayers[orderIdx % 9]
            records.add(
                PitchRecord(
                    id = nextId++,
                    gameId = game.id,
                    inning = 15,
                    isTop = true,
                    batterId = batter.id,
                    pitcherId = closerPitcher,
                    pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ",
                    playResultType = "アウト",
                    playResultDetail = "フライ",
                    fielderInvolved = 8,
                    outsBefore = out,
                    outsRecorded = 1,
                    runnerStatusBefore = "111",
                    runnerStatusAfter = "111",
                    eventType = PitchRecord.EVENT_AT_BAT,
                    battingOrder = (orderIdx % 9) + 1,
                    runnerMovements = listOf(RunnerMovement(batter.id, fromBase = 0, toBase = 0, isOut = true, outCount = out + 1))
                )
            )
            orderIdx++
        }

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        assertTrue(live.inning >= 15)
        assertEquals(7, live.visitorTotalRuns)
        assertEquals(6, live.pitcherStatsMap.size)

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = allPlayers,
            pitchRecords = records
        )
        assertTrue(sheet.maxInning >= 15)
        assertTrue(sheet.maxColumn >= 16)
        assertEquals(6, sheet.opponentPitchers.size)

        // レイアウト拡張・最小列幅・3列折返し・縮小スケールが破綻しないこと
        val expandedPageWidth = ScoreSheetLayoutHelper.computePageWidth(sheet.maxColumn)
        assertTrue(expandedPageWidth > ScoreSheetRenderer.PAGE_WIDTH.toFloat())
        val cellWidth = ScoreSheetLayoutHelper.computeInningCellWidth(sheet.maxColumn, expandedPageWidth)
        assertTrue(cellWidth >= ScoreSheetLayoutHelper.MIN_INNING_CELL_WIDTH - 0.01f)

        val gridSpec = ScoreSheetLayoutHelper.computePitchSymbolGrid(symbolCount = 15, availH = 24f)
        assertEquals(3, gridSpec.columns)
        assertTrue(gridSpec.rowPitch >= 2.8f)
        assertTrue(gridSpec.textSize >= 3.0f)

        val longLabelScale = ScoreSheetLayoutHelper.computeFittedTextScale(measuredWidth = 120f, maxWidth = 24f)
        assertEquals(0.55f, longLabelScale.fontScale, 0.001f)
        assertEquals(0.72f, longLabelScale.scaleX, 0.001f)
    }

    @Test
    fun gameEndReason_serializationAndLegacyBackwardCompatibility() {
        val json = Json { ignoreUnknownKeys = true }
        val reasons = listOf("", "点差コールド", "引き分け", "抽選勝ち")

        for (reason in reasons) {
            val original = createGame(endReason = reason, isFinished = true)
            val encoded = json.encodeToString(original)
            val decoded = json.decodeFromString<Game>(encoded)
            assertEquals(reason, decoded.endReason)
            assertTrue(decoded.isFinished)
        }

        // 旧JSON（endReason フィールド欠損）からの後方互換デコード
        val legacyJson = """
            {
              "id": 99,
              "date": "2024-05-01",
              "homeTeamId": 2,
              "visitorTeamId": 1,
              "location": "架空球場",
              "memo": "旧データ",
              "isFinished": true
            }
        """.trimIndent()
        val legacyDecoded = json.decodeFromString<Game>(legacyJson)
        assertEquals("", legacyDecoded.endReason)
        assertFalse(legacyDecoded.isTeeBall)
    }

    private data class TestFixture(
        val game: Game,
        val visitorPlayers: List<Player>,
        val homePlayers: List<Player>,
        val lineups: List<GameLineup>,
        val allPlayers: List<Player>
    )

    companion object {
        private val POSITION_NAMES = listOf(
            "ピッチャー",
            "キャッチャー",
            "ファースト",
            "セカンド",
            "サード",
            "ショート",
            "レフト",
            "センター",
            "ライト"
        )
    }
}
