package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 野球スコア整合性（6つの不変条件）を GameStateReducer.reduceGameState と buildScoreSheetModel に対して検証するテスト。
 *
 * 1. 得点保存則: スコアボード合計得点 == 各イニング得点の和 == 個人打撃 runs の和 == 相手投手 runsAllowed の和
 * 2. 安打保存則: チーム安打 == 各イニング下部 hits の和 == 個人打撃 hits の和 == 相手投手 hitsAllowed の和
 * 3. 四死球保存則: チーム walks == 各イニング下部 walks の和 == 個人打撃 walks の和 == 相手投手 walksAllowed の和
 * 4. 失策保存則: 守備チーム errors == 攻撃側イニング下部 errors の和 == 個人守備 fieldingErrors の和
 * 5. 投球数保存則: 相手投手 pitchCount の和 == イニング下部 pitches の和（打者一巡・走塁アウト終了イニング含む）
 * 6. 打席保存則: 全打者 PA == AB + walks + sacrifices + 妨害数
 */
class ScorebookInvariantTest {

    private val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)

    private val game = Game(
        id = 900L,
        date = "2026-07-01",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "不変条件テスト",
        isFinished = true
    )

    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    private fun createPlayers(teamId: Long, count: Int, idOffset: Long): List<Player> =
        (1..count).map { i ->
            Player(
                id = idOffset + i,
                teamId = teamId,
                name = "選手${teamId}_$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }

    private fun createLineups(teamId: Long, players: List<Player>): List<GameLineup> =
        players.take(9).mapIndexed { idx, p ->
            GameLineup(
                gameId = game.id,
                playerId = p.id,
                teamId = teamId,
                battingOrder = idx + 1,
                position = positions[idx],
                isStarter = true
            )
        }

    private fun rec(
        id: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        pitchNum: Int,
        pitchResult: String,
        playResultType: String? = null,
        playResultDetail: String? = null,
        fielderInvolved: Int? = null,
        outsBefore: Int = 0,
        rbi: Int = 0,
        runsScored: Int = 0,
        before: String = "000",
        after: String = "000",
        eventType: String? = null,
        battingOrder: Int? = null,
        movements: List<RunnerMovement> = emptyList(),
        isPitchCounted: Boolean = true,
        subBase: Int? = null,
        subNewPlayerId: Long? = null,
        errorFielder: Int? = null,
        isEarnedRun: Boolean = true,
        playSequence: String? = null
    ) = PitchRecord(
        id = id,
        gameId = game.id,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = pitcherId,
        pitchNumberInAtBat = pitchNum,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = fielderInvolved,
        outsBefore = outsBefore,
        rbi = rbi,
        runsScored = runsScored,
        runnerStatusBefore = before,
        runnerStatusAfter = after,
        playSequence = playSequence,
        eventType = eventType,
        battingOrder = battingOrder,
        runnerMovements = movements,
        isPitchCounted = isPitchCounted,
        subBase = subBase,
        subNewPlayerId = subNewPlayerId,
        errorFielder = errorFielder,
        isEarnedRun = isEarnedRun
    )

    private fun assertAllInvariants(
        scenarioName: String,
        visitorPlayers: List<Player>,
        homePlayers: List<Player>,
        lineups: List<GameLineup>,
        records: List<PitchRecord>
    ) {
        val allPlayers = visitorPlayers + homePlayers
        val visitorIds = visitorPlayers.map { it.id }.toSet()
        val homeIds = homePlayers.map { it.id }.toSet()

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val sheetTop = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        val sheetBottom = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )

        val visitorBatters = live.batterStatsMap.filterKeys { it in visitorIds }.values
        val homeBatters = live.batterStatsMap.filterKeys { it in homeIds }.values
        val visitorPitchers = live.pitcherStatsMap.filterKeys { it in visitorIds }.values
        val homePitchers = live.pitcherStatsMap.filterKeys { it in homeIds }.values

        // 1. 得点保存則
        val vRunsByInning = live.visitorInningScores.sum()
        val vRunsByBatters = visitorBatters.sumOf { it.runs }
        val vRunsByOppPitchers = homePitchers.sumOf { it.runsAllowed }
        val vRunsBySheetCols = sheetTop.inningColumnStats.values.sumOf { it.runs }
        assertEquals("[$scenarioName][表] 得点保存則: 合計 == イニング和", live.visitorTotalRuns, vRunsByInning)
        assertEquals("[$scenarioName][表] 得点保存則: 合計 == 個人打撃runs和", live.visitorTotalRuns, vRunsByBatters)
        assertEquals("[$scenarioName][表] 得点保存則: 合計 == 相手投手runsAllowed和", live.visitorTotalRuns, vRunsByOppPitchers)
        assertEquals("[$scenarioName][表] 得点保存則: 合計 == シート下部runs和", live.visitorTotalRuns, vRunsBySheetCols)

        val hRunsByInning = live.homeInningScores.sum()
        val hRunsByBatters = homeBatters.sumOf { it.runs }
        val hRunsByOppPitchers = visitorPitchers.sumOf { it.runsAllowed }
        val hRunsBySheetCols = sheetBottom.inningColumnStats.values.sumOf { it.runs }
        assertEquals("[$scenarioName][裏] 得点保存則: 合計 == イニング和", live.homeTotalRuns, hRunsByInning)
        assertEquals("[$scenarioName][裏] 得点保存則: 合計 == 個人打撃runs和", live.homeTotalRuns, hRunsByBatters)
        assertEquals("[$scenarioName][裏] 得点保存則: 合計 == 相手投手runsAllowed和", live.homeTotalRuns, hRunsByOppPitchers)
        assertEquals("[$scenarioName][裏] 得点保存則: 合計 == シート下部runs和", live.homeTotalRuns, hRunsBySheetCols)

        // 2. 安打保存則
        assertEquals("[$scenarioName][表] 安打保存則: チーム == イニング下部hits和", live.visitorTeamStats.hits, sheetTop.inningColumnStats.values.sumOf { it.hits })
        assertEquals("[$scenarioName][表] 安打保存則: チーム == 個人打撃hits和", live.visitorTeamStats.hits, visitorBatters.sumOf { it.hits })
        assertEquals("[$scenarioName][表] 安打保存則: チーム == 相手投手hitsAllowed和", live.visitorTeamStats.hits, homePitchers.sumOf { it.hitsAllowed })

        assertEquals("[$scenarioName][裏] 安打保存則: チーム == イニング下部hits和", live.homeTeamStats.hits, sheetBottom.inningColumnStats.values.sumOf { it.hits })
        assertEquals("[$scenarioName][裏] 安打保存則: チーム == 個人打撃hits和", live.homeTeamStats.hits, homeBatters.sumOf { it.hits })
        assertEquals("[$scenarioName][裏] 安打保存則: チーム == 相手投手hitsAllowed和", live.homeTeamStats.hits, visitorPitchers.sumOf { it.hitsAllowed })

        // 3. 四死球保存則
        assertEquals("[$scenarioName][表] 四死球保存則: チーム == イニング下部walks和", live.visitorTeamStats.walks, sheetTop.inningColumnStats.values.sumOf { it.walks })
        assertEquals("[$scenarioName][表] 四死球保存則: チーム == 個人打撃walks+hbp和", live.visitorTeamStats.walks, visitorBatters.sumOf { it.walks + it.hbp })
        assertEquals("[$scenarioName][表] 四死球保存則: チーム == 相手投手walksAllowed+hbpAllowed和", live.visitorTeamStats.walks, homePitchers.sumOf { it.walksAllowed + it.hbpAllowed })

        assertEquals("[$scenarioName][裏] 四死球保存則: チーム == イニング下部walks和", live.homeTeamStats.walks, sheetBottom.inningColumnStats.values.sumOf { it.walks })
        assertEquals("[$scenarioName][裏] 四死球保存則: チーム == 個人打撃walks+hbp和", live.homeTeamStats.walks, homeBatters.sumOf { it.walks + it.hbp })
        assertEquals("[$scenarioName][裏] 四死球保存則: チーム == 相手投手walksAllowed+hbpAllowed和", live.homeTeamStats.walks, visitorPitchers.sumOf { it.walksAllowed + it.hbpAllowed })

        // 4. 失策保存則
        assertEquals("[$scenarioName][表攻撃/後攻守備] 失策保存則: 守備チームerrors == 攻撃側イニング下部errors和", live.homeTeamStats.errors, sheetTop.inningColumnStats.values.sumOf { it.errors })
        assertEquals("[$scenarioName][表攻撃/後攻守備] 失策保存則: 守備チームerrors == 個人守備fieldingErrors和", live.homeTeamStats.errors, sheetBottom.rows.sumOf { it.fieldingErrors })

        assertEquals("[$scenarioName][裏攻撃/先攻守備] 失策保存則: 守備チームerrors == 攻撃側イニング下部errors和", live.visitorTeamStats.errors, sheetBottom.inningColumnStats.values.sumOf { it.errors })
        assertEquals("[$scenarioName][裏攻撃/先攻守備] 失策保存則: 守備チームerrors == 個人守備fieldingErrors和", live.visitorTeamStats.errors, sheetTop.rows.sumOf { it.fieldingErrors })

        // 5. 投球数保存則
        assertEquals("[$scenarioName][表] 投球数保存則: 相手投手pitchCount和 == イニング下部pitches和", homePitchers.sumOf { it.pitchCount }, sheetTop.inningColumnStats.values.sumOf { it.pitches })
        assertEquals("[$scenarioName][裏] 投球数保存則: 相手投手pitchCount和 == イニング下部pitches和", visitorPitchers.sumOf { it.pitchCount }, sheetBottom.inningColumnStats.values.sumOf { it.pitches })

        // 6. 打席保存則: 全打者 PA == AB + walks + sacrifices + 妨害数
        for ((playerId, stats) in live.batterStatsMap) {
            val interferences = records.count {
                it.batterId == playerId &&
                    PlayClassification.isPlateAppearance(it) &&
                    PlayClassification.isInterference(it)
            }
            assertEquals(
                "[$scenarioName] 打席保存則: player=$playerId PA == AB + walks + hbp + sacrifices + interferences",
                stats.plateAppearances,
                stats.atBats + stats.walks + stats.hbp + stats.sacrifices + interferences
            )
        }
    }

    @Test
    fun scenario1_normalInnings_preserveAllInvariants() {
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(visitorTeam.id, v) + createLineups(homeTeam.id, h)
        val vp = v[0].id
        val hp = h[0].id
        var id = 1L

        val records = listOf(
            // 1回表: 単打 → 犠打 → 二塁打(1点) → 四球 → 三振 → ゴロ
            rec(id++, 1, true, v[0].id, hp, 1, "インプレイ", "安打", "単打", 8, 0, 0, 0, "000", "100", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(v[0].id, 0, 1, cause = "単打"))),
            rec(id++, 1, true, v[1].id, hp, 1, "インプレイ", "アウト", "犠打", 1, 0, 0, 0, "100", "010", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(v[0].id, 1, 2, cause = "犠打"), RunnerMovement(v[1].id, 0, 0, isOut = true, outCount = 1, cause = "犠打"))),
            rec(id++, 1, true, v[2].id, hp, 1, "ストライク", outsBefore = 1, before = "010", after = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 3),
            rec(id++, 1, true, v[2].id, hp, 2, "インプレイ", "安打", "二塁打", 7, 1, 1, 1, "010", "010", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(v[0].id, 2, 4, cause = "二塁打"), RunnerMovement(v[2].id, 0, 2, cause = "二塁打"))),
            rec(id++, 1, true, v[3].id, hp, 1, "ボール", outsBefore = 1, before = "010", after = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4),
            rec(id++, 1, true, v[3].id, hp, 2, "ボール", outsBefore = 1, before = "010", after = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4),
            rec(id++, 1, true, v[3].id, hp, 3, "ボール", outsBefore = 1, before = "010", after = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4),
            rec(id++, 1, true, v[3].id, hp, 4, "ボール", "四死球", "四球", outsBefore = 1, before = "010", after = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4, movements = listOf(RunnerMovement(v[3].id, 0, 1, cause = "B"))),
            rec(id++, 1, true, v[4].id, hp, 1, "ストライク", outsBefore = 1, before = "110", after = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 5),
            rec(id++, 1, true, v[4].id, hp, 2, "ファウル", outsBefore = 1, before = "110", after = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 5),
            rec(id++, 1, true, v[4].id, hp, 3, "ストライク", "アウト", "空振り三振", outsBefore = 1, before = "110", after = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 5, movements = listOf(RunnerMovement(v[4].id, 0, 0, isOut = true, outCount = 2, cause = "K"))),
            rec(id++, 1, true, v[5].id, hp, 1, "インプレイ", "アウト", "ゴロ", 6, 2, 0, 0, "110", "000", PitchRecord.EVENT_AT_BAT, 6, listOf(RunnerMovement(v[5].id, 0, 0, isOut = true, outCount = 3, cause = "6-3")), playSequence = "6-3"),

            // 1回裏: 死球 → 本塁打(2点) → 犠飛用に三塁打＋犠飛(1点) → フライ → ゴロ
            rec(id++, 1, false, h[0].id, vp, 1, "ボール", "四死球", "死球", outsBefore = 0, before = "000", after = "100", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1, movements = listOf(RunnerMovement(h[0].id, 0, 1, cause = "DB"))),
            rec(id++, 1, false, h[1].id, vp, 1, "インプレイ", "安打", "本塁打", 8, 0, 2, 2, "100", "000", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(h[0].id, 1, 4, cause = "HR"), RunnerMovement(h[1].id, 0, 4, cause = "HR"))),
            rec(id++, 1, false, h[2].id, vp, 1, "インプレイ", "安打", "三塁打", 9, 0, 0, 0, "000", "001", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(h[2].id, 0, 3, cause = "三塁打"))),
            rec(id++, 1, false, h[3].id, vp, 1, "インプレイ", "アウト", "犠飛", 8, 0, 1, 1, "001", "000", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(h[2].id, 3, 4, cause = "犠飛"), RunnerMovement(h[3].id, 0, 0, isOut = true, outCount = 1, cause = "犠飛"))),
            rec(id++, 1, false, h[4].id, vp, 1, "インプレイ", "アウト", "フライ", 7, 1, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 5, listOf(RunnerMovement(h[4].id, 0, 0, isOut = true, outCount = 2, cause = "7"))),
            rec(id++, 1, false, h[5].id, vp, 1, "インプレイ", "アウト", "ゴロ", 4, 2, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 6, listOf(RunnerMovement(h[5].id, 0, 0, isOut = true, outCount = 3, cause = "4-3")), playSequence = "4-3")
        )

        assertAllInvariants("通常イニング", v, h, lineups, records)
    }

    @Test
    fun scenario2_battingAroundBigInningAndRunnerOutEnding_preserveAllInvariants() {
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(visitorTeam.id, v) + createLineups(homeTeam.id, h)
        val vp = v[0].id
        val hp = h[0].id
        var id = 1L

        val records = mutableListOf<PitchRecord>()

        // 1回表: 打者一巡ビッグイニング（1番〜9番＋1番・2番の計11打席）
        // 1番〜3番: 3連続単打で満塁
        records += rec(id++, 1, true, v[0].id, hp, 1, "インプレイ", "安打", "単打", 8, 0, 0, 0, "000", "100", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(v[0].id, 0, 1, cause = "単打")))
        records += rec(id++, 1, true, v[1].id, hp, 1, "インプレイ", "安打", "単打", 7, 0, 0, 0, "100", "110", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(v[0].id, 1, 2), RunnerMovement(v[1].id, 0, 1, cause = "単打")))
        records += rec(id++, 1, true, v[2].id, hp, 1, "インプレイ", "安打", "単打", 9, 0, 0, 0, "110", "111", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(v[0].id, 2, 3), RunnerMovement(v[1].id, 1, 2), RunnerMovement(v[2].id, 0, 1, cause = "単打")))
        // 4番: 押し出し四球（1点）
        records += rec(id++, 1, true, v[3].id, hp, 1, "ボール", outsBefore = 0, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        records += rec(id++, 1, true, v[3].id, hp, 2, "ボール", outsBefore = 0, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        records += rec(id++, 1, true, v[3].id, hp, 3, "ボール", outsBefore = 0, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        records += rec(id++, 1, true, v[3].id, hp, 4, "ボール", "四死球", "四球", outsBefore = 0, rbi = 1, runsScored = 1, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4, movements = listOf(RunnerMovement(v[0].id, 3, 4), RunnerMovement(v[1].id, 2, 3), RunnerMovement(v[2].id, 1, 2), RunnerMovement(v[3].id, 0, 1, cause = "B")))
        // 5番: 満塁本塁打（4点）
        records += rec(id++, 1, true, v[4].id, hp, 1, "インプレイ", "安打", "本塁打", 8, 0, 4, 4, "111", "000", PitchRecord.EVENT_AT_BAT, 5, listOf(RunnerMovement(v[1].id, 3, 4), RunnerMovement(v[2].id, 2, 4), RunnerMovement(v[3].id, 1, 4), RunnerMovement(v[4].id, 0, 4, cause = "HR")))
        // 6番: ゴロ（1アウト）
        records += rec(id++, 1, true, v[5].id, hp, 1, "インプレイ", "アウト", "ゴロ", 6, 0, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 6, listOf(RunnerMovement(v[5].id, 0, 0, isOut = true, outCount = 1)), playSequence = "6-3")
        // 7番: 二塁打
        records += rec(id++, 1, true, v[6].id, hp, 1, "インプレイ", "安打", "二塁打", 7, 1, 0, 0, "000", "010", PitchRecord.EVENT_AT_BAT, 7, listOf(RunnerMovement(v[6].id, 0, 2)))
        // 8番: 死球
        records += rec(id++, 1, true, v[7].id, hp, 1, "ボール", "四死球", "死球", outsBefore = 1, before = "010", after = "110", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 8, movements = listOf(RunnerMovement(v[7].id, 0, 1)))
        // 9番: フライ（2アウト）
        records += rec(id++, 1, true, v[8].id, hp, 1, "インプレイ", "アウト", "フライ", 9, 1, 0, 0, "110", "110", PitchRecord.EVENT_AT_BAT, 9, listOf(RunnerMovement(v[8].id, 0, 0, isOut = true, outCount = 2)))
        // 1番（打者一巡・2列目突入）: 単打（v[6]生還、1点）
        records += rec(id++, 1, true, v[0].id, hp, 1, "ストライク", outsBefore = 2, before = "110", after = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1)
        records += rec(id++, 1, true, v[0].id, hp, 2, "インプレイ", "安打", "単打", 8, 2, 1, 1, "110", "110", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(v[6].id, 2, 4), RunnerMovement(v[7].id, 1, 2), RunnerMovement(v[0].id, 0, 1)))
        // 2番（2列目）: 1球ボールの後、1塁走者v[0]が盗塁死で3アウト終了！（打席途中でイニング終了）
        records += rec(id++, 1, true, v[1].id, hp, 1, "ボール", outsBefore = 2, before = "110", after = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2)
        records += rec(id++, 1, true, v[1].id, hp, 2, "走塁イベント", "アウト", "盗塁死", outsBefore = 2, before = "110", after = "010", eventType = PitchRecord.EVENT_RUNNER, battingOrder = 2, movements = listOf(RunnerMovement(v[0].id, 1, 2, isOut = true, outCount = 3, cause = "CS")), isPitchCounted = true, playSequence = "2-6")

        // 1回裏: 走塁アウト終了（1番単打 → 2番ゴロ → 3番フライ → 4番打席中に2球投げて盗塁死で3アウト）
        records += rec(id++, 1, false, h[0].id, vp, 1, "インプレイ", "安打", "単打", 8, 0, 0, 0, "000", "100", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(h[0].id, 0, 1)))
        records += rec(id++, 1, false, h[1].id, vp, 1, "インプレイ", "アウト", "ゴロ", 5, 0, 0, 0, "100", "100", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(h[1].id, 0, 0, isOut = true, outCount = 1)), playSequence = "5-3")
        records += rec(id++, 1, false, h[2].id, vp, 1, "インプレイ", "アウト", "フライ", 7, 1, 0, 0, "100", "100", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(h[2].id, 0, 0, isOut = true, outCount = 2)))
        records += rec(id++, 1, false, h[3].id, vp, 1, "ストライク", outsBefore = 2, before = "100", after = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        records += rec(id++, 1, false, h[3].id, vp, 2, "走塁イベント", "アウト", "盗塁死", outsBefore = 2, before = "100", after = "000", eventType = PitchRecord.EVENT_RUNNER, battingOrder = 4, movements = listOf(RunnerMovement(h[0].id, 1, 2, isOut = true, outCount = 3, cause = "CS")), isPitchCounted = true, playSequence = "2-4")

        assertAllInvariants("打者一巡ビッグイニング＋走塁アウト終了", v, h, lineups, records)
    }

    @Test
    fun scenario3_substitutionsAndPositionChanges_preserveAllInvariants() {
        val v = createPlayers(visitorTeam.id, 11, 1000L) // 10=代打/代走, 11=リリーフ投手
        val h = createPlayers(homeTeam.id, 11, 2000L) // 10=代打/代走, 11=リリーフ投手
        // 守備変更後・交代後のラインナップも想定（先発9人 + 控え2人）
        val lineups = createLineups(visitorTeam.id, v) + createLineups(homeTeam.id, h)
        val vp1 = v[0].id
        val vp2 = v[10].id
        val hp1 = h[0].id
        val hp2 = h[10].id
        var id = 1L

        val records = listOf(
            // 1回表: 1番単打 → 代走(v[9]) → 投手交代(hp1→hp2) → 守備変更 → 2番エラー(遊撃手6)でv[9]生還 → 代打(v[10])が2ラン本塁打 → 3アウト
            rec(id++, 1, true, v[0].id, hp1, 1, "インプレイ", "安打", "単打", 9, 0, 0, 0, "000", "100", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(v[0].id, 0, 1))),
            rec(id++, 1, true, v[1].id, hp1, 0, "選手交代", playResultDetail = "代走", outsBefore = 0, before = "100", after = "100", eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 1, isPitchCounted = false, subBase = 1, subNewPlayerId = v[9].id),
            rec(id++, 1, true, v[1].id, hp2, 0, "選手交代", playResultDetail = "投手交代", outsBefore = 0, before = "100", after = "100", eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false),
            rec(id++, 1, true, v[1].id, hp2, 0, "選手交代", playResultDetail = "守備変更", outsBefore = 0, before = "100", after = "100", eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false),
            rec(id++, 1, true, v[1].id, hp2, 1, "インプレイ", "エラー", "エラー", 6, 0, 0, 1, "100", "100", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(v[9].id, 1, 4, scoredByError = true), RunnerMovement(v[1].id, 0, 1)), errorFielder = 6, isEarnedRun = false),
            rec(id++, 1, true, v[10].id, hp2, 0, "選手交代", playResultDetail = "代打", outsBefore = 0, before = "100", after = "100", eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 3, isPitchCounted = false, subNewPlayerId = v[10].id),
            rec(id++, 1, true, v[10].id, hp2, 1, "インプレイ", "安打", "本塁打", 7, 0, 2, 2, "100", "000", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(v[1].id, 1, 4), RunnerMovement(v[10].id, 0, 4))),
            rec(id++, 1, true, v[3].id, hp2, 1, "インプレイ", "アウト", "フライ", 8, 0, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(v[3].id, 0, 0, isOut = true, outCount = 1))),
            rec(id++, 1, true, v[4].id, hp2, 1, "インプレイ", "アウト", "ゴロ", 4, 1, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 5, listOf(RunnerMovement(v[4].id, 0, 0, isOut = true, outCount = 2)), playSequence = "4-3"),
            rec(id++, 1, true, v[5].id, hp2, 1, "インプレイ", "アウト", "ゴロ", 5, 2, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 6, listOf(RunnerMovement(v[5].id, 0, 0, isOut = true, outCount = 3)), playSequence = "5-3"),

            // 1回裏: 代打(h[9])単打 → 投手交代(vp1→vp2) → 2番ゴロ → 3番ゴロ → 4番フライ
            rec(id++, 1, false, h[9].id, vp1, 0, "選手交代", playResultDetail = "代打", outsBefore = 0, before = "000", after = "000", eventType = PitchRecord.EVENT_SUBSTITUTION, battingOrder = 1, isPitchCounted = false, subNewPlayerId = h[9].id),
            rec(id++, 1, false, h[9].id, vp1, 1, "インプレイ", "安打", "単打", 8, 0, 0, 0, "000", "100", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(h[9].id, 0, 1))),
            rec(id++, 1, false, h[1].id, vp2, 0, "選手交代", playResultDetail = "投手交代", outsBefore = 0, before = "100", after = "100", eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false),
            rec(id++, 1, false, h[1].id, vp2, 1, "インプレイ", "アウト", "ゴロ", 6, 0, 0, 0, "100", "100", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(h[1].id, 0, 0, isOut = true, outCount = 1)), playSequence = "6-3"),
            rec(id++, 1, false, h[2].id, vp2, 1, "インプレイ", "アウト", "ゴロ", 4, 1, 0, 0, "100", "100", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(h[2].id, 0, 0, isOut = true, outCount = 2)), playSequence = "4-3"),
            rec(id++, 1, false, h[3].id, vp2, 1, "インプレイ", "アウト", "フライ", 9, 2, 0, 0, "100", "000", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(h[3].id, 0, 0, isOut = true, outCount = 3)))
        )

        assertAllInvariants("代打・代走・投手交代・守備変更", v, h, lineups, records)
    }

    @Test
    fun scenario4_complexPlays_hitPlusError_stealPlusError_uncaughtK_fc_pickoff_preserveAllInvariants() {
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(visitorTeam.id, v) + createLineups(homeTeam.id, h)
        val vp = v[0].id
        val hp = h[0].id
        var id = 1L

        val records = listOf(
            // 1回表:
            // 1番: 単打＋右翼手追加エラー(errorFielder=9)で2塁へ進塁
            rec(id++, 1, true, v[0].id, hp, 1, "インプレイ", "安打", "単打", 9, 0, 0, 0, "000", "010", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(v[0].id, 0, 2, cause = "単打+E9")), errorFielder = 9),
            // 牽制（投球数外）
            rec(id++, 1, true, v[1].id, hp, 1, "牽制", outsBefore = 0, before = "010", after = "010", eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true),
            // 盗塁+送球エラー(errorFielder=2)でv[0]が2塁→本塁生還（非自責）
            rec(id++, 1, true, v[1].id, hp, 1, "走塁イベント", "その他", "盗塁+送球エラー", outsBefore = 0, runsScored = 1, before = "010", after = "000", eventType = PitchRecord.EVENT_RUNNER, movements = listOf(RunnerMovement(v[0].id, 2, 4, cause = "S+E2", scoredByError = true)), isPitchCounted = true, errorFielder = 2, isEarnedRun = false),
            // 2番: 振り逃げ(セーフ)
            rec(id++, 1, true, v[1].id, hp, 1, "ストライク", outsBefore = 0, before = "000", after = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            rec(id++, 1, true, v[1].id, hp, 2, "ストライク", outsBefore = 0, before = "000", after = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            rec(id++, 1, true, v[1].id, hp, 3, "ストライク", "その他", "振り逃げ(セーフ)", outsBefore = 0, before = "000", after = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2, movements = listOf(RunnerMovement(v[1].id, 0, 1, cause = "K"))),
            // 3番: 打撃妨害
            rec(id++, 1, true, v[2].id, hp, 1, "インプレイ", "その他", "打撃妨害", outsBefore = 0, before = "100", after = "110", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3, movements = listOf(RunnerMovement(v[1].id, 1, 2), RunnerMovement(v[2].id, 0, 1))),
            // 4番: 野選（2塁走者v[1]が3塁封殺・1アウト）
            rec(id++, 1, true, v[3].id, hp, 1, "インプレイ", "野選", "野選", 5, 0, 0, 0, "110", "110", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(v[1].id, 2, 3, isOut = true, outCount = 1), RunnerMovement(v[2].id, 1, 2), RunnerMovement(v[3].id, 0, 1)), playSequence = "5"),
            // 5番: 申告敬遠（満塁、投球数0）
            rec(id++, 1, true, v[4].id, hp, 0, "ボール", "四死球", "申告敬遠", outsBefore = 1, before = "110", after = "111", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 5, movements = listOf(RunnerMovement(v[2].id, 2, 3), RunnerMovement(v[3].id, 1, 2), RunnerMovement(v[4].id, 0, 1)), isPitchCounted = true),
            // 6番: 振り逃げ(アウト)（2アウト）
            rec(id++, 1, true, v[5].id, hp, 1, "ストライク", outsBefore = 1, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 6),
            rec(id++, 1, true, v[5].id, hp, 2, "ストライク", outsBefore = 1, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 6),
            rec(id++, 1, true, v[5].id, hp, 3, "ストライク", "アウト", "振り逃げ(アウト)", outsBefore = 1, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 6, movements = listOf(RunnerMovement(v[5].id, 0, 0, isOut = true, outCount = 2))),
            // 7番: 三振（3アウト）
            rec(id++, 1, true, v[6].id, hp, 1, "ストライク", outsBefore = 2, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 7),
            rec(id++, 1, true, v[6].id, hp, 2, "ストライク", outsBefore = 2, before = "111", after = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 7),
            rec(id++, 1, true, v[6].id, hp, 3, "ストライク", "アウト", "見逃し三振", outsBefore = 2, before = "111", after = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 7, movements = listOf(RunnerMovement(v[6].id, 0, 0, isOut = true, outCount = 3))),

            // 1回裏: 走塁妨害 → 単打＋エラー(errorFielder=7)で生還 → 牽制死(1アウト) → ゴロ(2アウト) → フライ(3アウト)
            rec(id++, 1, false, h[0].id, vp, 1, "インプレイ", "その他", "走塁妨害", outsBefore = 0, before = "000", after = "100", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1, movements = listOf(RunnerMovement(h[0].id, 0, 1))),
            rec(id++, 1, false, h[1].id, vp, 1, "インプレイ", "安打", "単打", 7, 0, 1, 1, "100", "010", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(h[0].id, 1, 4, scoredByError = true), RunnerMovement(h[1].id, 0, 2)), errorFielder = 7),
            rec(id++, 1, false, h[2].id, vp, 0, "走塁イベント", "アウト", "牽制死", outsBefore = 0, before = "010", after = "000", eventType = PitchRecord.EVENT_RUNNER, movements = listOf(RunnerMovement(h[1].id, 2, 2, isOut = true, outCount = 1)), isPitchCounted = false, playSequence = "1-6"),
            rec(id++, 1, false, h[2].id, vp, 1, "インプレイ", "アウト", "ゴロ", 6, 1, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(h[2].id, 0, 0, isOut = true, outCount = 2)), playSequence = "6-3"),
            rec(id++, 1, false, h[3].id, vp, 1, "インプレイ", "アウト", "フライ", 8, 2, 0, 0, "000", "000", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(h[3].id, 0, 0, isOut = true, outCount = 3)))
        )

        assertAllInvariants("複合プレー(安打+E/盗塁+E/振り逃げ/野選/牽制/妨害/申告敬遠)", v, h, lineups, records)
    }

    @Test
    fun scenario5_intentionalWalkAlone_andStealWithPitchAlone_preservePitchCountInvariant() {
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(visitorTeam.id, v) + createLineups(homeTeam.id, h)
        val hp = h[0].id
        var id = 1L

        val records = listOf(
            // 1回表: 申告敬遠のみ（投球数0）＋三者凡退（3球）→ 合計3球
            rec(id++, 1, true, v[0].id, hp, 0, "ボール", "四死球", "申告敬遠", outsBefore = 0, before = "000", after = "100", eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1, movements = listOf(RunnerMovement(v[0].id, 0, 1)), isPitchCounted = true),
            rec(id++, 1, true, v[1].id, hp, 1, "インプレイ", "アウト", "ゴロ", 6, 0, 0, 0, "100", "100", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(v[1].id, 0, 0, isOut = true, outCount = 1)), playSequence = "6-3"),
            rec(id++, 1, true, v[2].id, hp, 1, "インプレイ", "アウト", "フライ", 8, 1, 0, 0, "100", "100", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(v[2].id, 0, 0, isOut = true, outCount = 2))),
            rec(id++, 1, true, v[3].id, hp, 1, "インプレイ", "アウト", "ゴロ", 4, 2, 0, 0, "100", "000", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(v[3].id, 0, 0, isOut = true, outCount = 3)), playSequence = "4-3"),

            // 2回表: 単打(1球) → 盗塁+送球エラー(投球あり1球) → 三者凡退(3球) → 合計5球
            rec(id++, 2, true, v[4].id, hp, 1, "インプレイ", "安打", "単打", 9, 0, 0, 0, "000", "100", PitchRecord.EVENT_AT_BAT, 5, listOf(RunnerMovement(v[4].id, 0, 1))),
            rec(id++, 2, true, v[5].id, hp, 1, "走塁イベント", "その他", "盗塁+送球エラー", outsBefore = 0, before = "100", after = "001", eventType = PitchRecord.EVENT_RUNNER, movements = listOf(RunnerMovement(v[4].id, 1, 3, cause = "S+E2")), isPitchCounted = true, errorFielder = 2),
            rec(id++, 2, true, v[5].id, hp, 2, "インプレイ", "アウト", "フライ", 7, 0, 0, 0, "001", "001", PitchRecord.EVENT_AT_BAT, 6, listOf(RunnerMovement(v[5].id, 0, 0, isOut = true, outCount = 1))),
            rec(id++, 2, true, v[6].id, hp, 1, "インプレイ", "アウト", "ゴロ", 5, 1, 0, 0, "001", "001", PitchRecord.EVENT_AT_BAT, 7, listOf(RunnerMovement(v[6].id, 0, 0, isOut = true, outCount = 2)), playSequence = "5-3"),
            rec(id++, 2, true, v[7].id, hp, 1, "インプレイ", "アウト", "ゴロ", 6, 2, 0, 0, "001", "000", PitchRecord.EVENT_AT_BAT, 8, listOf(RunnerMovement(v[7].id, 0, 0, isOut = true, outCount = 3)), playSequence = "6-3")
        )

        assertAllInvariants("申告敬遠単独・投球伴う盗塁+送球エラー単独", v, h, lineups, records)
    }

    @Test
    fun partialRunnerMovements_preservesUntouchedExistingRunnerOnBase() {
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        val lineups = createLineups(visitorTeam.id, v) + createLineups(homeTeam.id, h)
        val hp = h[0].id
        var id = 1L

        val records = listOf(
            // 1番打者: 二塁打で2塁へ
            rec(id++, 1, true, v[0].id, hp, 1, "インプレイ", "安打", "二塁打", 8, 0, 0, 0, "000", "010", PitchRecord.EVENT_AT_BAT, 1, listOf(RunnerMovement(v[0].id, 0, 2, cause = "二塁打"))),
            // 2番打者: 単打で1・2塁（v[0]=2塁, v[1]=1塁）
            rec(id++, 1, true, v[1].id, hp, 1, "インプレイ", "安打", "単打", 7, 0, 0, 0, "010", "110", PitchRecord.EVENT_AT_BAT, 2, listOf(RunnerMovement(v[1].id, 0, 1, cause = "単打"))),
            // 部分的 runnerMovements: 2塁走者(v[0])のみ2塁→3塁へ進塁（1塁走者v[1]の記載なし）
            rec(id++, 1, true, v[2].id, hp, 1, "走塁イベント", "その他", "盗塁", outsBefore = 0, before = "110", after = "101", eventType = PitchRecord.EVENT_RUNNER, battingOrder = 3, movements = listOf(RunnerMovement(v[0].id, 2, 3, cause = "S")), isPitchCounted = true),
            // 3〜5番アウトでイニング終了（v[0]は3塁残塁、v[1]は1塁残塁のはず）
            rec(id++, 1, true, v[2].id, hp, 2, "インプレイ", "アウト", "フライ", 8, 0, 0, 0, "101", "101", PitchRecord.EVENT_AT_BAT, 3, listOf(RunnerMovement(v[2].id, 0, 0, isOut = true, outCount = 1))),
            rec(id++, 1, true, v[3].id, hp, 1, "インプレイ", "アウト", "フライ", 9, 1, 0, 0, "101", "101", PitchRecord.EVENT_AT_BAT, 4, listOf(RunnerMovement(v[3].id, 0, 0, isOut = true, outCount = 2))),
            rec(id++, 1, true, v[4].id, hp, 1, "インプレイ", "アウト", "フライ", 7, 2, 0, 0, "101", "000", PitchRecord.EVENT_AT_BAT, 5, listOf(RunnerMovement(v[4].id, 0, 0, isOut = true, outCount = 3)))
        )

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = v + h,
            pitchRecords = records
        )

        val runner1Cell = sheet.cells[0 to 2]
        val runner3Cell = sheet.cells[0 to 1]
        assertEquals(true, runner1Cell?.isLeftOnBase)
        assertEquals(true, runner3Cell?.isLeftOnBase)
        assertEquals(1, sheet.rows.first { it.battingOrder == 2 }.stats.leftOnBase)
        assertEquals(1, sheet.rows.first { it.battingOrder == 1 }.stats.leftOnBase)
    }

    @Test
    fun twoFielderDoublePlay_countsTwoPutOutsAndOneAssist() {
        val v = createPlayers(visitorTeam.id, 9, 1000L)
        val h = createPlayers(homeTeam.id, 9, 2000L)
        val homeLineups = createLineups(homeTeam.id, h) // 3番=ファースト(打順3), 6番=ショート(打順6)

        val dpRecord = rec(
            id = 1L,
            inning = 1,
            isTop = true,
            batterId = v[1].id,
            pitcherId = h[0].id,
            pitchNum = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "併殺打",
            fielderInvolved = 3,
            outsBefore = 0,
            before = "100",
            after = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = 2,
            movements = listOf(
                RunnerMovement(v[0].id, 1, 2, isOut = true, outCount = 1),
                RunnerMovement(v[1].id, 0, 0, isOut = true, outCount = 2)
            ),
            playSequence = "3-6"
        )

        val fieldingByOrder = ScoreSheetModelBuilder.computeFieldingByOrder(listOf(dpRecord), homeLineups)
        val firstBase = fieldingByOrder[3]
        val shortStop = fieldingByOrder[6]

        assertEquals(1, firstBase?.putOuts)
        assertEquals(1, firstBase?.assists)
        assertEquals(1, shortStop?.putOuts)
        assertEquals(0, shortStop?.assists)
        assertEquals(2, fieldingByOrder.values.sumOf { it.putOuts })
    }
}
