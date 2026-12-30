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
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 極端な模擬試合シナリオ4本（ボーク/振り逃げ/妨害/打者一巡/タイブレーク/遡及編集）。
 * GameStateReducer・StatsCalculator・ScoreStatsUtils・ScoreSheetModelBuilder 間の整合を検証する。
 */
class ExtremeMockGameWalkthroughTest {

    private val visitor = Team(id = 1L, name = "先攻チーム", abbreviation = "先", isMyTeam = false)
    private val home = Team(id = 2L, name = "後攻チーム", abbreviation = "後", isMyTeam = true)
    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
        "ショート", "レフト", "センター", "ライト"
    )

    private fun standardPlayers(teamId: Long, idBase: Long, prefix: String): List<Player> =
        (1..10).map { idx ->
            Player(
                id = idBase + idx,
                teamId = teamId,
                name = "$prefix$idx",
                kana = "",
                defaultUniformNumber = idx,
                throwBat = "右投右打",
                defaultPosition = if (idx <= 9) positions[idx - 1] else "控え"
            )
        }

    private fun standardLineups(gameId: Long, teamId: Long, players: List<Player>): List<GameLineup> =
        players.mapIndexed { idx, p ->
            GameLineup(
                gameId = gameId,
                playerId = p.id,
                teamId = teamId,
                battingOrder = if (idx < 9) idx + 1 else 0,
                position = if (idx < 9) positions[idx] else "控え",
                isStarter = idx < 9,
                uniformNumber = p.defaultUniformNumber
            )
        }

    // 模擬試合1: ボーク・振り逃げ＋暴投・打席途中盗塁死3アウト・牽制死・打撃妨害満塁・スクイズ本塁憤死
    @Test
    fun scenario1_balkDroppedThirdStrikeInterferenceAndSqueezeOut() {
        val vPlayers = standardPlayers(visitor.id, 100L, "先")
        val hPlayers = standardPlayers(home.id, 200L, "後")
        val allPlayers = vPlayers + hPlayers
        val game = Game(id = 1L, date = "2026-08-01", homeTeamId = home.id, visitorTeamId = visitor.id, location = "G", memo = "", isFinished = true)
        val lineups = standardLineups(game.id, visitor.id, vPlayers) + standardLineups(game.id, home.id, hPlayers)
        val records = mutableListOf<PitchRecord>()
        var nextId = 1L

        // 1表: 四球 → ボークで2塁 → 振り逃げ(セーフ)で1・3塁 → 打撃妨害で満塁 → 牽制死(1死) → スクイズ本塁憤死(2死) → 盗塁死(3死)
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, battingOrder = 1,
                pitchNumberInAtBat = 1, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1, isOut = false))
            )
        )
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, battingOrder = 2,
                pitchNumberInAtBat = 1, pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ボーク",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 1, 2, isOut = false, cause = "BK"))
            )
        )
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, battingOrder = 2,
                pitchNumberInAtBat = 1, pitchResult = "空振り", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "010", runnerStatusAfter = "101",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 2, 3, isOut = false, cause = "WP"),
                    RunnerMovement(vPlayers[1].id, 0, 1, isOut = false)
                )
            )
        )
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[2].id, pitcherId = hPlayers[0].id, battingOrder = 3,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "打撃妨害",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "101", runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[1].id, 1, 2, isOut = false),
                    RunnerMovement(vPlayers[2].id, 0, 1, isOut = false)
                )
            )
        )
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[3].id, pitcherId = hPlayers[0].id, battingOrder = 4,
                pitchNumberInAtBat = 1, pitchResult = "牽制", playResultType = "アウト", playResultDetail = "牽制死",
                outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "111", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_RUNNER, runnerOutSequence = "1-3",
                runnerMovements = listOf(RunnerMovement(vPlayers[2].id, 1, 1, isOut = true, cause = "PO"))
            )
        )
        // スクイズ本塁憤死（2死）
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[3].id, pitcherId = hPlayers[0].id, battingOrder = 4,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "野選",
                outsBefore = 1, outsRecorded = 1, runnerStatusBefore = "011", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_AT_BAT, playSequence = "1-2",
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[0].id, 3, 4, isOut = true),
                    RunnerMovement(vPlayers[1].id, 2, 2, isOut = false),
                    RunnerMovement(vPlayers[3].id, 0, 1, isOut = false)
                )
            )
        )
        // 5番打席途中に2塁盗塁死で3アウト → 2回表は5番(vPlayers[4])が先頭0-0
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[4].id, pitcherId = hPlayers[0].id, battingOrder = 5,
                pitchNumberInAtBat = 1, pitchResult = "ボール",
                outsBefore = 2, outsRecorded = 0, runnerStatusBefore = "110", runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_PITCH
            )
        )
        records.add(
            PitchRecord(
                id = nextId, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[4].id, pitcherId = hPlayers[0].id, battingOrder = 5,
                pitchNumberInAtBat = 2, pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "盗塁死",
                outsBefore = 2, outsRecorded = 1, runnerStatusBefore = "110", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_RUNNER, runnerOutSequence = "2-4",
                runnerMovements = listOf(RunnerMovement(vPlayers[1].id, 2, 3, isOut = true, cause = "CS"))
            )
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        assertEquals(3, live.pitcherStatsMap[hPlayers[0].id]?.outsRecorded)
        assertEquals(1, live.visitorTeamStats.leftOnBase)
        assertEquals(1, sheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals(0, live.balls)
        assertEquals(0, live.strikes)
        val snap1 = StatsCalculator.calculate(
            teams = listOf(home, visitor),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p1Live = live.pitcherStatsMap[hPlayers[0].id]
        val p1Snap = snap1.pitchers.firstOrNull { it.playerId == hPlayers[0].id }
        assertEquals(p1Live?.runsAllowed ?: 0, p1Snap?.runsAllowed ?: 0)
        assertEquals(p1Live?.earnedRuns ?: 0, p1Snap?.earnedRuns ?: 0)
        assertEquals(p1Live?.outsRecorded ?: 0, p1Snap?.outsRecorded ?: 0)
        assertEquals(live.visitorTeamStats.hits, sheet.rows.sumOf { it.stats.hits })
    }

    // 模擬試合2: 1イニング12打席の打者一巡（2打席目途中に走者イベント含む）＋守備のみ投手交代＋負IDゲスト
    @Test
    fun scenario2_twelveBattersInOneInningWithRunnerEventAndDefenseOnlyPitcherSub() {
        val vPlayers = standardPlayers(visitor.id, 100L, "先")
        val guestPitcherId = -2001L
        val hPlayers = standardPlayers(home.id, 200L, "後")
        val allPlayers = vPlayers + hPlayers
        val game = Game(id = 2L, date = "2026-08-02", homeTeamId = home.id, visitorTeamId = visitor.id, location = "G", memo = "", isFinished = true)
        val lineups = standardLineups(game.id, visitor.id, vPlayers) +
            standardLineups(game.id, home.id, hPlayers).map {
                if (it.position == "ピッチャー") it.copy(battingOrder = 0, isDefenseOnly = true) else it
            } + GameLineup(game.id, guestPitcherId, home.id, 0, "控え", false, 88, isDefenseOnly = true, guestDisplayName = "助っ人P")

        val records = mutableListOf<PitchRecord>()
        var nextId = 1L
        // 1〜9番まで連続単打、2巡目の10打席目（1番打者）前に走者イベント（暴投）を入れる
        repeat(9) { i ->
            val r = PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[i].id, pitcherId = hPlayers[0].id, battingOrder = i + 1,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0, runsScored = if (i >= 3) 1 else 0, rbi = if (i >= 3) 1 else 0,
                runnerStatusBefore = if (i == 0) "000" else if (i == 1) "100" else if (i == 2) "110" else "111",
                runnerStatusAfter = if (i == 0) "100" else if (i == 1) "110" else "111",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = buildList {
                    if (i >= 3) add(RunnerMovement(vPlayers[i - 3].id, 3, 4, isOut = false))
                    if (i >= 2) add(RunnerMovement(vPlayers[i - 2].id, 2, 3, isOut = false))
                    if (i >= 1) add(RunnerMovement(vPlayers[i - 1].id, 1, 2, isOut = false))
                    add(RunnerMovement(vPlayers[i].id, 0, 1, isOut = false))
                }
            )
            records.add(r)
        }
        // 2巡目の1番打者前に暴投（生還1）
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, battingOrder = 1,
                pitchNumberInAtBat = 1, pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "暴投",
                outsBefore = 0, outsRecorded = 0, runsScored = 1,
                runnerStatusBefore = "111", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[6].id, 3, 4, isOut = false, cause = "WP"),
                    RunnerMovement(vPlayers[7].id, 2, 3, isOut = false, cause = "WP"),
                    RunnerMovement(vPlayers[8].id, 1, 2, isOut = false, cause = "WP")
                )
            )
        )
        // 負IDゲスト投手へ交代（10〜12打席目を3アウトで締める）
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, battingOrder = 1,
                pitchNumberInAtBat = 0, pitchResult = "選手交代", playResultType = "その他", playResultDetail = "投手交代",
                subNewPlayerId = guestPitcherId, outsBefore = 0, outsRecorded = 0,
                runnerStatusBefore = "011", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            )
        )
        repeat(3) { k ->
            records.add(
                PitchRecord(
                    id = nextId++, gameId = game.id, inning = 1, isTop = true,
                    batterId = vPlayers[k].id, pitcherId = guestPitcherId, battingOrder = k + 1,
                    pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                    fielderInvolved = 8, outsBefore = k, outsRecorded = 1,
                    runnerStatusBefore = "011", runnerStatusAfter = "011",
                    eventType = PitchRecord.EVENT_AT_BAT,
                    runnerMovements = listOf(RunnerMovement(vPlayers[k].id, 0, 1, isOut = true))
                )
            )
        }

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        assertEquals(7, live.visitorTotalRuns)
        assertEquals(7, sheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals(2, sheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals(3, live.pitcherStatsMap[guestPitcherId]?.outsRecorded)
        assertEquals(2, sheet.inningColumnStats.size) // 1巡目列と2巡目列に正しく分かれること
        assertEquals(live.visitorTeamStats.hits, sheet.rows.sumOf { it.stats.hits })
        val snap2 = StatsCalculator.calculate(
            teams = listOf(home, visitor),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val starterSnap2 = snap2.pitchers.firstOrNull { it.playerId == hPlayers[0].id }
        assertEquals(live.pitcherStatsMap[hPlayers[0].id]?.runsAllowed ?: 0, starterSnap2?.runsAllowed ?: 0)
        assertEquals(live.pitcherStatsMap[hPlayers[0].id]?.earnedRuns ?: 0, starterSnap2?.earnedRuns ?: 0)
        assertEquals(live.pitcherStatsMap[hPlayers[0].id]?.outsRecorded ?: 0, starterSnap2?.outsRecorded ?: 0)
    }

    // 模擬試合3: 延長タイブレーク（無死1・2塁）→ 送りバントエラー → 満塁サヨナラ（非自責点確認）
    @Test
    fun scenario3_extraInningTieBreakerWalkOff_keepsTieBreakerRunnersUnearned() {
        val vPlayers = standardPlayers(visitor.id, 100L, "先")
        val hPlayers = standardPlayers(home.id, 200L, "後")
        val allPlayers = vPlayers + hPlayers
        val game = Game(id = 3L, date = "2026-08-03", homeTeamId = home.id, visitorTeamId = visitor.id, location = "G", memo = "", isFinished = true)
        val lineups = standardLineups(game.id, visitor.id, vPlayers) + standardLineups(game.id, home.id, hPlayers)

        val liveBase = GameStateReducer.reduceGameState(game, lineups, emptyList()).copy(inning = 8, isTop = false)
        val tbRec = FastTranscribeEngine.buildTieBreakerRecord(
            id = 1L, gameId = game.id, liveState = liveBase, pitcherId = vPlayers[0].id,
            currentBattingOrder = 1, mode = FastTranscribeTieBreakerMode.NO_OUT_12,
            runnerPlayerIds = mapOf(1 to hPlayers[8].id, 2 to hPlayers[7].id)
        )
        val buntErr = PitchRecord(
            id = 2L, gameId = game.id, inning = 8, isTop = false,
            batterId = hPlayers[0].id, pitcherId = vPlayers[0].id, battingOrder = 1,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            errorFielder = 5, outsBefore = 0, outsRecorded = 0,
            runnerStatusBefore = "110", runnerStatusAfter = "111",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(hPlayers[7].id, 2, 3, isOut = false),
                RunnerMovement(hPlayers[8].id, 1, 2, isOut = false),
                RunnerMovement(hPlayers[0].id, 0, 1, isOut = false)
            )
        )
        val walkOffHit = PitchRecord(
            id = 3L, gameId = game.id, inning = 8, isTop = false,
            batterId = hPlayers[1].id, pitcherId = vPlayers[0].id, battingOrder = 2,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
            runnerStatusBefore = "111", runnerStatusAfter = "111",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(hPlayers[7].id, 3, 4, isOut = false),
                RunnerMovement(hPlayers[8].id, 2, 3, isOut = false),
                RunnerMovement(hPlayers[0].id, 1, 2, isOut = false),
                RunnerMovement(hPlayers[1].id, 0, 1, isOut = false)
            )
        )
        val records = listOf(tbRec, buntErr, walkOffHit)
        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        assertEquals(1, live.homeTotalRuns)
        assertEquals(0, live.pitcherStatsMap[vPlayers[0].id]?.earnedRuns)
        assertEquals(3, live.homeTeamStats.leftOnBase)
        assertEquals(3, sheet.rows.sumOf { it.stats.leftOnBase })
    }

    // 模擬試合4: 過去プレイを安打→アウトへ遡及編集し、後続の正規化と試合終了後の集計一致を検証
    @Test
    fun scenario4_retroactiveEditHitToOut_normalizesTrailingRecordsAndMatchesStats() {
        val vPlayers = standardPlayers(visitor.id, 100L, "先")
        val hPlayers = standardPlayers(home.id, 200L, "後")
        val allPlayers = vPlayers + hPlayers
        val game = Game(id = 4L, date = "2026-08-04", homeTeamId = home.id, visitorTeamId = visitor.id, location = "G", memo = "", isFinished = true)
        val lineups = standardLineups(game.id, visitor.id, vPlayers) + standardLineups(game.id, home.id, hPlayers)

        val out1 = PitchRecord(
            id = 10L, gameId = game.id, inning = 3, isTop = true,
            batterId = vPlayers[8].id, pitcherId = hPlayers[0].id, battingOrder = 9,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
            fielderInvolved = 8, outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(vPlayers[8].id, 0, 1, isOut = true))
        )
        val out2 = PitchRecord(
            id = 11L, gameId = game.id, inning = 3, isTop = true,
            batterId = vPlayers[9].id, pitcherId = hPlayers[0].id, battingOrder = 1,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
            fielderInvolved = 7, outsBefore = 1, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(vPlayers[9].id, 0, 1, isOut = true))
        )
        val rec1 = PitchRecord(
            id = 12L, gameId = game.id, inning = 3, isTop = true,
            batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, battingOrder = 1,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            outsBefore = 2, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(vPlayers[0].id, 0, 1, isOut = false))
        )
        val rec2 = PitchRecord(
            id = 13L, gameId = game.id, inning = 3, isTop = true,
            batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, battingOrder = 2,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            outsBefore = 2, outsRecorded = 0, runsScored = 2, rbi = 2,
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(vPlayers[0].id, 1, 4, isOut = false),
                RunnerMovement(vPlayers[1].id, 0, 4, isOut = false)
            )
        )

        val editedRes = PitchRecordEditHelper.applyPlayResultEditWithValidation(
            record = rec1,
            newDetail = "ゴロ",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = rec1.batterId,
            pitcherId = rec1.pitcherId
        )
        assertTrue(editedRes.errorMessage == null)
        val edited1 = editedRes.record
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEditWithImpact(
            allRecords = listOf(out1, out2, edited1, rec2),
            inning = 3,
            isTop = true,
            editedRecordId = edited1.id
        )
        val changedById = normalized.changedRecords.associateBy { it.id }
        val finalRecords = listOf(out1, out2, edited1, rec2).map { changedById[it.id] ?: it }
        val live = GameStateReducer.reduceGameState(game, lineups, finalRecords)
        val snapshot = StatsCalculator.calculate(
            teams = listOf(home, visitor),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = finalRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(0, live.visitorTotalRuns)
        assertEquals(3, live.pitcherStatsMap[hPlayers[0].id]?.outsRecorded)
        assertEquals(live.visitorTotalRuns, snapshot.pitchers.firstOrNull { it.playerId == hPlayers[0].id }?.runsAllowed ?: 0)
        assertEquals(live.pitcherStatsMap[hPlayers[0].id]?.earnedRuns ?: 0, snapshot.pitchers.firstOrNull { it.playerId == hPlayers[0].id }?.earnedRuns ?: 0)
        assertEquals(live.pitcherStatsMap[hPlayers[0].id]?.outsRecorded ?: 0, snapshot.pitchers.firstOrNull { it.playerId == hPlayers[0].id }?.outsRecorded ?: 0)
    }

    // 模擬試合5: 2イニング連続タイブレーク（8回・9回）＋非自責点の厳密維持
    @Test
    fun scenario5_consecutiveTieBreakerInnings_keepsAllTieBreakerRunsUnearned() {
        val vPlayers = standardPlayers(visitor.id, 100L, "先")
        val hPlayers = standardPlayers(home.id, 200L, "後")
        val allPlayers = vPlayers + hPlayers
        val game = Game(id = 5L, date = "2026-08-05", homeTeamId = home.id, visitorTeamId = visitor.id, location = "G", memo = "", isFinished = true)
        val lineups = standardLineups(game.id, visitor.id, vPlayers) + standardLineups(game.id, home.id, hPlayers)
        val records = mutableListOf<PitchRecord>()
        var nextId = 1L

        // 8回表: タイブレーク無死1・2塁 → 単打で1点（非自責） → 3者連続アウト
        val live8T = GameStateReducer.reduceGameState(game, lineups, records).copy(inning = 8, isTop = true)
        records.add(
            FastTranscribeEngine.buildTieBreakerRecord(
                id = nextId++, gameId = game.id, liveState = live8T, pitcherId = hPlayers[0].id,
                currentBattingOrder = 1, mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                runnerPlayerIds = mapOf(1 to vPlayers[8].id, 2 to vPlayers[7].id)
            )
        )
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 8, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, battingOrder = 1,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 7, outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
                runnerStatusBefore = "110", runnerStatusAfter = "110", eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[7].id, 2, 4, isOut = false),
                    RunnerMovement(vPlayers[8].id, 1, 2, isOut = false),
                    RunnerMovement(vPlayers[0].id, 0, 1, isOut = false)
                )
            )
        )
        repeat(3) { k ->
            records.add(
                PitchRecord(
                    id = nextId++, gameId = game.id, inning = 8, isTop = true,
                    batterId = vPlayers[k + 1].id, pitcherId = hPlayers[0].id, battingOrder = k + 2,
                    pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                    fielderInvolved = 8, outsBefore = k, outsRecorded = 1,
                    runnerStatusBefore = "110", runnerStatusAfter = "110", eventType = PitchRecord.EVENT_AT_BAT,
                    runnerMovements = listOf(RunnerMovement(vPlayers[k + 1].id, 0, 1, isOut = true))
                )
            )
        }

        // 9回表: 再びタイブレーク無死1・2塁 → 単打で1点（非自責） → 3アウト
        val live9T = GameStateReducer.reduceGameState(game, lineups, records).copy(inning = 9, isTop = true)
        records.add(
            FastTranscribeEngine.buildTieBreakerRecord(
                id = nextId++, gameId = game.id, liveState = live9T, pitcherId = hPlayers[0].id,
                currentBattingOrder = 5, mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                runnerPlayerIds = mapOf(1 to vPlayers[3].id, 2 to vPlayers[2].id)
            )
        )
        records.add(
            PitchRecord(
                id = nextId++, gameId = game.id, inning = 9, isTop = true,
                batterId = vPlayers[4].id, pitcherId = hPlayers[0].id, battingOrder = 5,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 9, outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
                runnerStatusBefore = "110", runnerStatusAfter = "110", eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(vPlayers[2].id, 2, 4, isOut = false),
                    RunnerMovement(vPlayers[3].id, 1, 2, isOut = false),
                    RunnerMovement(vPlayers[4].id, 0, 1, isOut = false)
                )
            )
        )
        repeat(3) { k ->
            records.add(
                PitchRecord(
                    id = nextId++, gameId = game.id, inning = 9, isTop = true,
                    batterId = vPlayers[k + 5].id, pitcherId = hPlayers[0].id, battingOrder = k + 6,
                    pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                    fielderInvolved = 7, outsBefore = k, outsRecorded = 1,
                    runnerStatusBefore = "110", runnerStatusAfter = "110", eventType = PitchRecord.EVENT_AT_BAT,
                    runnerMovements = listOf(RunnerMovement(vPlayers[k + 5].id, 0, 1, isOut = true))
                )
            )
        }

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val snap = StatsCalculator.calculate(
            teams = listOf(home, visitor),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val pLive = live.pitcherStatsMap[hPlayers[0].id]
        val pSnap = snap.pitchers.firstOrNull { it.playerId == hPlayers[0].id }
        assertEquals(2, live.visitorTotalRuns)
        assertEquals(0, pLive?.earnedRuns ?: -1)
        assertEquals(2, pLive?.runsAllowed ?: 0)
        assertEquals(6, pLive?.outsRecorded ?: 0)
        assertEquals(pLive?.runsAllowed ?: 0, pSnap?.runsAllowed ?: 0)
        assertEquals(pLive?.earnedRuns ?: 0, pSnap?.earnedRuns ?: 0)
        assertEquals(pLive?.outsRecorded ?: 0, pSnap?.outsRecorded ?: 0)
    }
}
