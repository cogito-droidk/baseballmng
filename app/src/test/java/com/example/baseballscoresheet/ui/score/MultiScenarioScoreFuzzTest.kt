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
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 非9人打線（7/8/10/12人）＋負IDゲスト＋守備専任＋投手交代＋走塁イベントを含む
 * 多観点ランダムファズテスト。3エンジン（LiveGameState / ScoreSheetModel / StatsCalculator）の整合を検証する。
 */
class MultiScenarioScoreFuzzTest {

    private val visitor = Team(id = 1L, name = "先攻", abbreviation = "先", isMyTeam = false)
    private val home = Team(id = 2L, name = "後攻", abbreviation = "後", isMyTeam = true)
    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
        "ショート", "レフト", "センター", "ライト"
    )

    @Test
    fun variableLineupSizes_withGuestsAndDefenseOnly_stayConsistentAcrossEngines() {
        val lineupSizes = listOf(7, 8, 10, 12)
        for (size in lineupSizes) {
            for (seed in 0 until 10) {
                runRandomGame(size = size, seed = seed * 31L + size)
            }
        }
    }

    private fun runRandomGame(size: Int, seed: Long) {
        val rng = Random(seed)
        val vPlayers = (1..size).map { idx ->
            val id = if (idx == size && size >= 10) -(1000L + idx) else 100L + idx
            Player(
                id = id, teamId = visitor.id, name = "先$idx", kana = "",
                defaultUniformNumber = idx, throwBat = "右投右打",
                defaultPosition = positions[(idx - 1) % positions.size]
            )
        }
        val hPlayers = (1..size).map { idx ->
            Player(
                id = 200L + idx, teamId = home.id, name = "後$idx", kana = "",
                defaultUniformNumber = idx, throwBat = "右投右打",
                defaultPosition = positions[(idx - 1) % positions.size]
            )
        }
        val guestPitcherId = -2099L
        val allPlayers = vPlayers.filter { it.id > 0L } + hPlayers
        val game = Game(
            id = seed + 1L, date = "2026-08-10",
            homeTeamId = home.id, visitorTeamId = visitor.id,
            location = "G", memo = "", isFinished = true
        )
        val lineups = vPlayers.mapIndexed { idx, p ->
            GameLineup(
                gameId = game.id, playerId = p.id, teamId = visitor.id,
                battingOrder = idx + 1, position = positions[idx % positions.size],
                isStarter = true, uniformNumber = idx + 1,
                guestDisplayName = if (p.id < 0L) "助っ人打者" else ""
            )
        } + hPlayers.mapIndexed { idx, p ->
            GameLineup(
                gameId = game.id, playerId = p.id, teamId = home.id,
                battingOrder = idx + 1, position = positions[idx % positions.size],
                isStarter = true, uniformNumber = idx + 1
            )
        } + GameLineup(
            gameId = game.id, playerId = guestPitcherId, teamId = home.id,
            battingOrder = 0, position = "控え", isStarter = false,
            uniformNumber = 99, isDefenseOnly = true, guestDisplayName = "助っ人投手"
        )

        val records = mutableListOf<PitchRecord>()
        var nextId = 1L
        var orderIdx = 0
        var activePitcherId = hPlayers[0].id
        var switchedPitcher = false

        for (inning in 1..3) {
            var outs = 0
            val bases = arrayOfNulls<Long>(4)
            var guard = 0
            while (outs < 3 && guard < 20) {
                guard++
                if (!switchedPitcher && inning == 2 && outs == 1) {
                    switchedPitcher = true
                    records.add(
                        PitchRecord(
                            id = nextId++, gameId = game.id, inning = inning, isTop = true,
                            batterId = vPlayers[orderIdx % size].id, pitcherId = activePitcherId,
                            battingOrder = (orderIdx % size) + 1, pitchNumberInAtBat = 0,
                            pitchResult = "選手交代", playResultType = "その他", playResultDetail = "投手交代",
                            subNewPlayerId = guestPitcherId, outsBefore = outs, outsRecorded = 0,
                            runnerStatusBefore = bits(bases), runnerStatusAfter = bits(bases),
                            eventType = PitchRecord.EVENT_SUBSTITUTION
                        )
                    )
                    activePitcherId = guestPitcherId
                    continue
                }

                val batter = vPlayers[orderIdx % size]
                val bOrder = (orderIdx % size) + 1
                val beforeBits = bits(bases)
                val roll = rng.nextInt(100)
                if (roll < 35) {
                    // 単打
                    val mvs = mutableListOf<RunnerMovement>()
                    var scored = 0
                    for (b in 3 downTo 1) {
                        val rId = bases[b] ?: continue
                        val dest = (b + 1).coerceAtMost(4)
                        mvs.add(RunnerMovement(rId, b, dest, isOut = false))
                        bases[b] = null
                        if (dest == 4) scored++ else bases[dest] = rId
                    }
                    mvs.add(RunnerMovement(batter.id, 0, 1, isOut = false))
                    bases[1] = batter.id
                    records.add(
                        PitchRecord(
                            id = nextId++, gameId = game.id, inning = inning, isTop = true,
                            batterId = batter.id, pitcherId = activePitcherId, battingOrder = bOrder,
                            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                            fielderInvolved = 7 + rng.nextInt(3), outsBefore = outs, outsRecorded = 0,
                            runsScored = scored, rbi = scored,
                            runnerStatusBefore = beforeBits, runnerStatusAfter = bits(bases),
                            eventType = PitchRecord.EVENT_AT_BAT, runnerMovements = mvs
                        )
                    )
                    orderIdx++
                } else if (roll < 50) {
                    // 四球
                    val mvs = mutableListOf<RunnerMovement>()
                    var scored = 0
                    val b1 = bases[1]
                    val b2 = bases[2]
                    val b3 = bases[3]
                    if (b1 != null && b2 != null && b3 != null) {
                        mvs.add(RunnerMovement(b3, 3, 4, isOut = false))
                        scored = 1
                        bases[3] = null
                    }
                    if (b1 != null && b2 != null) {
                        mvs.add(RunnerMovement(b2, 2, 3, isOut = false))
                        bases[3] = b2
                    }
                    if (b1 != null) {
                        mvs.add(RunnerMovement(b1, 1, 2, isOut = false))
                        bases[2] = b1
                    }
                    mvs.add(RunnerMovement(batter.id, 0, 1, isOut = false))
                    bases[1] = batter.id
                    records.add(
                        PitchRecord(
                            id = nextId++, gameId = game.id, inning = inning, isTop = true,
                            batterId = batter.id, pitcherId = activePitcherId, battingOrder = bOrder,
                            pitchNumberInAtBat = 1, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                            outsBefore = outs, outsRecorded = 0, runsScored = scored, rbi = scored,
                            runnerStatusBefore = beforeBits, runnerStatusAfter = bits(bases),
                            eventType = PitchRecord.EVENT_AT_BAT, runnerMovements = mvs
                        )
                    )
                    orderIdx++
                } else {
                    // フライアウト
                    records.add(
                        PitchRecord(
                            id = nextId++, gameId = game.id, inning = inning, isTop = true,
                            batterId = batter.id, pitcherId = activePitcherId, battingOrder = bOrder,
                            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                            fielderInvolved = 7 + rng.nextInt(3), outsBefore = outs, outsRecorded = 1,
                            runnerStatusBefore = beforeBits, runnerStatusAfter = bits(bases),
                            eventType = PitchRecord.EVENT_AT_BAT,
                            runnerMovements = listOf(RunnerMovement(batter.id, 0, 1, isOut = true))
                        )
                    )
                    outs++
                    orderIdx++
                }
            }
        }

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(home, visitor),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val sheetRuns = sheet.inningColumnStats.values.sumOf { it.runs }
        assertEquals("得点一致 (size=$size, seed=$seed)", live.visitorTotalRuns, sheetRuns)
        assertEquals("安打一致 (size=$size, seed=$seed)", live.visitorTeamStats.hits, sheet.rows.sumOf { it.stats.hits })
        val liveOuts = live.pitcherStatsMap.values.sumOf { it.outsRecorded }
        val liveRosterOuts = live.pitcherStatsMap.filterKeys { it > 0L }.values.sumOf { it.outsRecorded }
        val snapOuts = snap.pitchers.sumOf { it.outsRecorded }
        val utilsOuts = live.pitcherStatsMap.keys.sumOf { pid ->
            ScoreStatsUtils.calculatePitcherStats(records, pid, isTop = true).outsRecorded
        }
        assertEquals("アウト数一致 Live(登録選手) vs Stats (size=$size, seed=$seed)", liveRosterOuts, snapOuts)
        assertEquals("アウト数一致 Live(全投手・負IDゲスト含む) vs Utils (size=$size, seed=$seed)", liveOuts, utilsOuts)
        for (pid in live.pitcherStatsMap.keys) {
            val lp = live.pitcherStatsMap[pid]
            val up = ScoreStatsUtils.calculatePitcherStats(records, pid, isTop = true)
            assertEquals("投手失点一致 Live vs Utils pid=$pid (size=$size, seed=$seed)", lp?.runsAllowed ?: 0, up.runsAllowed)
            assertEquals("投手自責一致 Live vs Utils pid=$pid (size=$size, seed=$seed)", lp?.earnedRuns ?: 0, up.earnedRuns)
            assertEquals("投手アウト一致 Live vs Utils pid=$pid (size=$size, seed=$seed)", lp?.outsRecorded ?: 0, up.outsRecorded)
            assertEquals("投手投球数一致 Live vs Utils pid=$pid (size=$size, seed=$seed)", lp?.pitchCount ?: 0, up.totalPitches)
            if (pid > 0L) {
                val sp = snap.pitchers.firstOrNull { it.playerId == pid }
                assertEquals("投手失点一致 Live vs Stats pid=$pid (size=$size, seed=$seed)", lp?.runsAllowed ?: 0, sp?.runsAllowed ?: 0)
                assertEquals("投手自責一致 Live vs Stats pid=$pid (size=$size, seed=$seed)", lp?.earnedRuns ?: 0, sp?.earnedRuns ?: 0)
                assertEquals("投手アウト一致 Live vs Stats pid=$pid (size=$size, seed=$seed)", lp?.outsRecorded ?: 0, sp?.outsRecorded ?: 0)
            }
        }
        val snapStarter = snap.pitchers.firstOrNull { it.playerId == hPlayers[0].id }
        val liveStarter = live.pitcherStatsMap[hPlayers[0].id]
        assertEquals("先発失点一致 (size=$size, seed=$seed)", liveStarter?.runsAllowed ?: 0, snapStarter?.runsAllowed ?: 0)
        assertEquals("先発自責一致 (size=$size, seed=$seed)", liveStarter?.earnedRuns ?: 0, snapStarter?.earnedRuns ?: 0)
    }

    private fun bits(bases: Array<Long?>): String =
        "${if (bases[1] != null) "1" else "0"}${if (bases[2] != null) "1" else "0"}${if (bases[3] != null) "1" else "0"}"
}
