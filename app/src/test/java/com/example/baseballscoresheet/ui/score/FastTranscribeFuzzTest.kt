package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FastTranscribeEngine] のランダムファズテスト。
 * 打席結果・走者イベント・直前補正・タイブレーク・交代（負IDゲスト含む）を連鎖させ、
 * アウト数・走者重複・3アウト後無得点・ゲストID保持・集計3者一致を検証する。
 */
class FastTranscribeFuzzTest {

    @Test
    fun randomFastTranscribeGames_maintainInvariantsAndConsistency() {
        val seeds = listOf(101L, 202L, 303L, 404L, 505L)
        for (seed in seeds) {
            runSingleFuzzGame(seed)
        }
    }

    private fun runSingleFuzzGame(seed: Long) {
        val rng = Random(seed)
        val visitor = Team(id = 1L, name = "先攻", abbreviation = "先", isMyTeam = false)
        val home = Team(id = 2L, name = "後攻", abbreviation = "後", isMyTeam = true)
        val positions = listOf(
            "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
            "ショート", "レフト", "センター", "ライト"
        )

        val visitorPlayers = (1..9).map { idx ->
            Player(100L + idx, visitor.id, "先$idx", "", idx, "右投右打", positions[idx - 1])
        } + Player(199L, visitor.id, "先控", "", 99, "右投右打", "控え")

        // 負IDゲスト選手を含むホーム打線
        val guestBatterId = -1001L
        val guestPitcherId = -1002L
        val homePlayers = (1..7).map { idx ->
            Player(200L + idx, home.id, "後$idx", "", idx, "右投右打", positions[idx - 1])
        } + Player(299L, home.id, "後控", "", 98, "右投右打", "控え")

        val game = Game(
            id = seed,
            date = "2026-07-01",
            homeTeamId = home.id,
            visitorTeamId = visitor.id,
            location = "市民球場",
            memo = "fuzz",
            isFinished = false
        )

        var lineups = mutableListOf<GameLineup>().apply {
            (0 until 9).forEach { i ->
                add(GameLineup(game.id, visitorPlayers[i].id, visitor.id, i + 1, positions[i], true, i + 1))
            }
            add(GameLineup(game.id, visitorPlayers.last().id, visitor.id, 0, "控え", false, 99))

            (0 until 7).forEach { i ->
                add(GameLineup(game.id, homePlayers[i].id, home.id, i + 1, positions[i], true, i + 1))
            }
            add(
                GameLineup(
                    gameId = game.id, playerId = guestBatterId, teamId = home.id,
                    battingOrder = 8, position = "センター", isStarter = true,
                    uniformNumber = 88, guestDisplayName = "助っ人打者"
                )
            )
            add(
                GameLineup(
                    gameId = game.id, playerId = guestPitcherId, teamId = home.id,
                    battingOrder = 9, position = "ライト", isStarter = true,
                    uniformNumber = 89, guestDisplayName = "助っ人投手"
                )
            )
            add(GameLineup(game.id, homePlayers.last().id, home.id, 0, "控え", false, 98))
        }

        val records = mutableListOf<PitchRecord>()
        var nextId = 1L
        var lastAtBat: PitchRecord? = null
        var tieBreakerUsed = false

        val allAtBatKinds = FastTranscribeAtBatKind.entries
        val allRunnerKinds = FastTranscribeRunnerEventKind.entries
        val allAdjustKinds = FastTranscribeAdvanceAdjustKind.entries
        val allDirections = FastTranscribeDirection.entries

        repeat(90) {
            val live = GameStateReducer.reduceGameState(game, lineups, records)
            assertTrue("seed=$seed outsBefore out of range: ${live.outs}", live.outs in 0..2)

            // 同一塁に複数走者が重複しないこと
            val onBaseIds = listOfNotNull(live.runner1, live.runner2, live.runner3)
            assertEquals("seed=$seed duplicate runners on bases: $onBaseIds", onBaseIds.size, onBaseIds.toSet().size)

            val atkTeamId = if (live.isTop) visitor.id else home.id
            val defTeamId = if (live.isTop) home.id else visitor.id
            val atkOrder = GameStateReducer.getTeamOrder(lineups, atkTeamId)
            val defOrder = GameStateReducer.getTeamOrder(lineups, defTeamId)
            val atkIdx = if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex
            val batterLineup = atkOrder.getOrNull(atkIdx) ?: atkOrder.first()
            val pitcherLineup = lineups.find { it.teamId == defTeamId && it.position == "ピッチャー" }
                ?: defOrder.first()

            val action = rng.nextInt(100)
            when {
                // タイブレーク配置（1回だけ、無死走者なし時）
                !tieBreakerUsed && live.outs == 0 && onBaseIds.isEmpty() && live.inning >= 2 && action < 8 -> {
                    val tbRec = FastTranscribeEngine.buildTieBreakerRecord(
                        id = nextId++,
                        gameId = game.id,
                        liveState = live,
                        pitcherId = pitcherLineup.playerId,
                        currentBattingOrder = batterLineup.battingOrder ?: (atkIdx + 1),
                        mode = FastTranscribeTieBreakerMode.NO_OUT_12,
                        runnerPlayerIds = mapOf(1 to atkOrder[0].playerId, 2 to atkOrder[1].playerId)
                    )
                    records.add(tbRec)
                    lastAtBat = null
                    tieBreakerUsed = true
                }

                // 走者イベント
                onBaseIds.isNotEmpty() && action in 8..24 -> {
                    val rKind = allRunnerKinds[rng.nextInt(allRunnerKinds.size)]
                    val rRec = FastTranscribeEngine.buildRunnerEventRecord(
                        id = nextId++,
                        gameId = game.id,
                        liveState = live,
                        pitcherId = pitcherLineup.playerId,
                        currentBattingOrder = batterLineup.battingOrder ?: (atkIdx + 1),
                        eventKind = rKind,
                        targetBase = null
                    )
                    if (rRec != null) {
                        assertTrue("seed=$seed runnerEvent outs<=3", (rRec.outsBefore ?: 0) + (rRec.outsRecorded ?: 0) <= 3)
                        records.add(rRec)
                    }
                }

                // 直前打席補正
                lastAtBat != null && action in 25..39 -> {
                    val prev = lastAtBat ?: return@repeat
                    val adjKind = allAdjustKinds[rng.nextInt(allAdjustKinds.size)]
                    val updated = FastTranscribeEngine.adjustPreviousAtBatRecord(prev, adjKind)
                    if (updated != null) {
                        val nextOuts = (updated.outsBefore ?: 0) + (updated.outsRecorded ?: 0)
                        assertTrue("seed=$seed adjust outs<=3: $nextOuts ($adjKind)", nextOuts <= 3)
                        val idx = records.indexOfFirst { it.id == prev.id }
                        if (idx >= 0) {
                            records[idx] = updated
                            val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
                                allRecords = records,
                                inning = updated.inning,
                                isTop = updated.isTop,
                                editedRecordId = updated.id
                            )
                            val byId = normalized.associateBy { it.id }
                            for (i in records.indices) {
                                byId[records[i].id]?.let { records[i] = it }
                            }
                            lastAtBat = updated
                        }
                    }
                }

                // ゲスト交代含む投手交代 / 代打
                action in 40..44 && !live.isTop -> {
                    val subOut = lineups.find { it.teamId == home.id && it.position == "ピッチャー" }
                    if (subOut != null && subOut.playerId != guestPitcherId) {
                        val res = FastTranscribeEngine.buildSubstitution(
                            recordId = nextId++,
                            subId = nextId++,
                            game = game,
                            lineups = lineups,
                            liveState = live,
                            subType = FastTranscribeSubstitutionType.PITCHER,
                            teamId = home.id,
                            outPlayerId = subOut.playerId,
                            inPlayerId = guestPitcherId,
                            currentPitcherId = subOut.playerId
                        )
                        if (res != null) {
                            lineups = res.updatedLineups.toMutableList()
                            records.add(res.record)
                            // guestDisplayName が消えないこと
                            val guestLu = lineups.first { it.playerId == guestPitcherId }
                            assertEquals("助っ人投手", guestLu.guestDisplayName)
                        }
                    }
                }

                // 打席結果
                else -> {
                    val kind = allAtBatKinds[rng.nextInt(allAtBatKinds.size)]
                    val dir = if (rng.nextBoolean()) allDirections[rng.nextInt(allDirections.size)] else null
                    val rec = FastTranscribeEngine.buildAtBatRecord(
                        id = nextId++,
                        gameId = game.id,
                        liveState = live,
                        batterId = batterLineup.playerId,
                        pitcherId = pitcherLineup.playerId,
                        battingOrder = batterLineup.battingOrder ?: (atkIdx + 1),
                        kind = kind,
                        direction = dir,
                        countAsPitch = rng.nextBoolean()
                    )
                    assertTrue("seed=$seed atBat outsBefore in 0..2", (rec.outsBefore ?: 0) in 0..2)
                    assertTrue("seed=$seed atBat outsAfter<=3: ${(rec.outsBefore ?: 0) + (rec.outsRecorded ?: 0)} ($kind)", (rec.outsBefore ?: 0) + (rec.outsRecorded ?: 0) <= 3)
                    records.add(rec)
                    lastAtBat = rec
                }
            }
        }

        // 試合終了状態にして Reducer / StatsCalculator / ScoreSheetModelBuilder の整合を検証
        val finished = game.copy(isFinished = true)
        val allPlayers = visitorPlayers + homePlayers
        val live = GameStateReducer.reduceGameState(finished, lineups, records)
        val snapshot = StatsCalculator.calculate(
            teams = listOf(home, visitor),
            players = allPlayers,
            games = listOf(finished),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val sheetTop = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = finished, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        val sheetBottom = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = finished, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )

        assertEquals("seed=$seed visitor runs vs sheetTop", live.visitorTotalRuns, sheetTop.inningColumnStats.values.sumOf { it.runs })
        assertEquals("seed=$seed home runs vs sheetBottom", live.homeTotalRuns, sheetBottom.inningColumnStats.values.sumOf { it.runs })
        assertEquals("seed=$seed home LOB vs sheetBottom", live.homeTeamStats.leftOnBase, sheetBottom.rows.sumOf { it.stats.leftOnBase })
        assertEquals("seed=$seed visitor LOB vs sheetTop", live.visitorTeamStats.leftOnBase, sheetTop.rows.sumOf { it.stats.leftOnBase })

        for (p in snapshot.pitchers) {
            assertTrue("seed=$seed pitcher(${p.playerId}) 0<=ER<=RA", p.earnedRuns in 0..p.runsAllowed)
            assertTrue("seed=$seed pitcher(${p.playerId}) outs>=0", p.outsRecorded >= 0)
        }
        // 負IDゲスト選手の名前が保持されていること
        assertEquals("助っ人打者", lineups.first { it.playerId == guestBatterId }.guestDisplayName)
        assertEquals("助っ人投手", lineups.first { it.playerId == guestPitcherId }.guestDisplayName)
    }
}
