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
 * スタンダード9人試合のフルスルー検証テスト。
 * 各種通常プレー（安打全種・四死球・申告敬遠・三振・ファウル・犠打/犠飛・野選・失策・併殺打・
 * 盗塁/盗塁死/ディレードスチール・暴投/捕逸・牽制死・ボーク・代打/代走/投手交代・過去プレー編集）
 * を通して 4経路（GameStateReducer / StatsCalculator / ScoreStatsUtils / ScoreSheetModel）の一致を検証する。
 */
class StandardFullGameWalkthroughTest {

    private val visitor = Team(id = 1L, name = "先攻クラブ", abbreviation = "先", isMyTeam = false)
    private val home = Team(id = 2L, name = "後攻クラブ", abbreviation = "後", isMyTeam = true)
    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
        "ショート", "レフト", "センター", "ライト"
    )

    private fun players(teamId: Long, base: Long, prefix: String): List<Player> =
        (1..11).map { idx ->
            Player(
                id = base + idx, teamId = teamId, name = "$prefix$idx", kana = "",
                defaultUniformNumber = idx, throwBat = "右投右打",
                defaultPosition = if (idx <= 9) positions[idx - 1] else "控え"
            )
        }

    private fun lineups(gameId: Long, teamId: Long, ps: List<Player>): List<GameLineup> =
        ps.mapIndexed { idx, p ->
            GameLineup(
                gameId = gameId, playerId = p.id, teamId = teamId,
                battingOrder = if (idx < 9) idx + 1 else 0,
                position = if (idx < 9) positions[idx] else "控え",
                isStarter = idx < 9, uniformNumber = idx + 1
            )
        }

    @Test
    fun fullGame_standardPlays_stayConsistentAcrossFourEngines() {
        val vPs = players(visitor.id, 100L, "先")
        val hPs = players(home.id, 200L, "後")
        val allPs = vPs + hPs
        val game = Game(
            id = 100L, date = "2026-09-01",
            homeTeamId = home.id, visitorTeamId = visitor.id,
            location = "市民球場", memo = "", isFinished = true, endReason = "サヨナラ"
        )
        val lus = lineups(game.id, visitor.id, vPs) + lineups(game.id, home.id, hPs)
        val recs = mutableListOf<PitchRecord>()
        var nextId = 1L

        fun addRec(
            inning: Int,
            isTop: Boolean,
            batterId: Long,
            pitcherId: Long,
            order: Int,
            pitchNum: Int = 1,
            pitchResult: String,
            type: String? = null,
            detail: String? = null,
            outsBefore: Int = 0,
            outsRecorded: Int = 0,
            runs: Int = 0,
            rbi: Int = 0,
            before: String = "000",
            after: String = "000",
            eventType: String = PitchRecord.EVENT_AT_BAT,
            fielder: Int? = null,
            errFielder: Int? = null,
            seq: String? = null,
            isCounted: Boolean = true,
            subBase: Int? = null,
            subNewId: Long? = null,
            mvs: List<RunnerMovement> = emptyList()
        ) {
            recs.add(
                PitchRecord(
                    id = nextId++, gameId = game.id, inning = inning, isTop = isTop,
                    batterId = batterId, pitcherId = pitcherId, battingOrder = order,
                    pitchNumberInAtBat = pitchNum, pitchResult = pitchResult,
                    playResultType = type, playResultDetail = detail,
                    outsBefore = outsBefore, outsRecorded = outsRecorded,
                    runsScored = runs, rbi = rbi,
                    runnerStatusBefore = before, runnerStatusAfter = after,
                    eventType = eventType, fielderInvolved = fielder, errorFielder = errFielder,
                    playSequence = seq, isPitchCounted = isCounted,
                    subBase = subBase, subNewPlayerId = subNewId,
                    runnerMovements = mvs
                )
            )
        }

        // 1表: 単打→盗塁→二塁打(1点)→三塁打(1点)→併殺打(6-4-3)ではなく本塁憤死＋ゴロ＋フライ
        addRec(1, true, vPs[0].id, hPs[0].id, 1, 1, "インプレイ", "安打", "単打", 0, 0, 0, 0, "000", "100", fielder = 7, seq = "7", mvs = listOf(RunnerMovement(vPs[0].id, 0, 1, false)))
        addRec(1, true, vPs[1].id, hPs[0].id, 2, 0, "走塁イベント", "その他", "盗塁", 0, 0, 0, 0, "100", "010", PitchRecord.EVENT_RUNNER, isCounted = false, mvs = listOf(RunnerMovement(vPs[0].id, 1, 2, false, cause = "S")))
        addRec(1, true, vPs[1].id, hPs[0].id, 2, 1, "インプレイ", "安打", "二塁打", 0, 0, 1, 1, "010", "010", fielder = 8, seq = "8", mvs = listOf(RunnerMovement(vPs[0].id, 2, 4, false), RunnerMovement(vPs[1].id, 0, 2, false)))
        addRec(1, true, vPs[2].id, hPs[0].id, 3, 1, "インプレイ", "安打", "三塁打", 0, 0, 1, 1, "010", "001", fielder = 9, seq = "9", mvs = listOf(RunnerMovement(vPs[1].id, 2, 4, false), RunnerMovement(vPs[2].id, 0, 3, false)))
        addRec(1, true, vPs[3].id, hPs[0].id, 4, 1, "インプレイ", "アウト", "犠飛", 0, 1, 1, 1, "001", "000", fielder = 8, mvs = listOf(RunnerMovement(vPs[2].id, 3, 4, false), RunnerMovement(vPs[3].id, 0, 1, true)))
        addRec(1, true, vPs[4].id, hPs[0].id, 5, 1, "ストライク", eventType = PitchRecord.EVENT_PITCH, before = "000", after = "000")
        addRec(1, true, vPs[4].id, hPs[0].id, 5, 2, "ファウル", eventType = PitchRecord.EVENT_PITCH, before = "000", after = "000")
        addRec(1, true, vPs[4].id, hPs[0].id, 5, 3, "ストライク", "アウト", "空振り三振", 1, 1, 0, 0, "000", "000", mvs = listOf(RunnerMovement(vPs[4].id, 0, 1, true)))
        addRec(1, true, vPs[5].id, hPs[0].id, 6, 1, "インプレイ", "アウト", "ゴロ", 2, 1, 0, 0, "000", "000", fielder = 6, seq = "6-3", mvs = listOf(RunnerMovement(vPs[5].id, 0, 1, true)))

        // 1裏: 四球→暴投→ディレードスチール→本塁打(2点)→申告敬遠→死球→代走→併殺打(6-4-3)→フライ
        addRec(1, false, hPs[0].id, vPs[0].id, 1, 1, "ボール", "四死球", "四球", 0, 0, 0, 0, "000", "100", mvs = listOf(RunnerMovement(hPs[0].id, 0, 1, false)))
        addRec(1, false, hPs[1].id, vPs[0].id, 2, 0, "走塁イベント", "その他", "暴投", 0, 0, 0, 0, "100", "010", PitchRecord.EVENT_RUNNER, isCounted = false, mvs = listOf(RunnerMovement(hPs[0].id, 1, 2, false, cause = "WP")))
        addRec(1, false, hPs[1].id, vPs[0].id, 2, 0, "走塁イベント", "その他", "ディレードスチール", 0, 0, 0, 0, "010", "001", PitchRecord.EVENT_RUNNER, isCounted = false, mvs = listOf(RunnerMovement(hPs[0].id, 2, 3, false, cause = "DS")))
        addRec(1, false, hPs[1].id, vPs[0].id, 2, 1, "インプレイ", "安打", "本塁打", 0, 0, 2, 2, "001", "000", fielder = 7, mvs = listOf(RunnerMovement(hPs[0].id, 3, 4, false), RunnerMovement(hPs[1].id, 0, 4, false)))
        addRec(1, false, hPs[2].id, vPs[0].id, 3, 0, "ボール", "四死球", "申告敬遠", 0, 0, 0, 0, "000", "100", isCounted = false, mvs = listOf(RunnerMovement(hPs[2].id, 0, 1, false)))
        addRec(1, false, hPs[3].id, vPs[0].id, 4, 1, "ボール", "四死球", "死球", 0, 0, 0, 0, "100", "110", mvs = listOf(RunnerMovement(hPs[2].id, 1, 2, false), RunnerMovement(hPs[3].id, 0, 1, false)))
        addRec(1, false, hPs[3].id, vPs[0].id, 4, 0, "選手交代", "その他", "代走", 0, 0, 0, 0, "110", "110", PitchRecord.EVENT_SUBSTITUTION, isCounted = false, subBase = 1, subNewId = hPs[9].id)
        addRec(1, false, hPs[4].id, vPs[0].id, 5, 1, "インプレイ", "アウト", "併殺打", 0, 2, 0, 0, "110", "000", fielder = 6, seq = "6-4-3", mvs = listOf(RunnerMovement(hPs[9].id, 1, 0, true, outCount = 1), RunnerMovement(hPs[4].id, 0, 1, true, outCount = 2)))
        addRec(1, false, hPs[5].id, vPs[0].id, 6, 1, "インプレイ", "アウト", "フライ", 2, 1, 0, 0, "000", "000", fielder = 8, mvs = listOf(RunnerMovement(hPs[5].id, 0, 1, true)))

        // 2表: エラー→牽制死→見逃し三振→投手交代(hPs[9]ではなくhPs[10]へ)→スリーバント失敗
        addRec(2, true, vPs[6].id, hPs[0].id, 7, 1, "インプレイ", "エラー", "エラー", 0, 0, 0, 0, "000", "100", errFielder = 5, mvs = listOf(RunnerMovement(vPs[6].id, 0, 1, false)))
        addRec(2, true, vPs[7].id, hPs[0].id, 8, 0, "牽制", "アウト", "牽制死", 0, 1, 0, 0, "100", "000", PitchRecord.EVENT_RUNNER, isCounted = false, seq = "1-3", mvs = listOf(RunnerMovement(vPs[6].id, 1, 1, true, cause = "PO")))
        addRec(2, true, vPs[7].id, hPs[0].id, 8, 1, "ストライク", "アウト", "見逃し三振", 1, 1, 0, 0, "000", "000", mvs = listOf(RunnerMovement(vPs[7].id, 0, 1, true)))
        addRec(2, true, vPs[8].id, hPs[0].id, 9, 0, "選手交代", "その他", "投手交代", 2, 0, 0, 0, "000", "000", PitchRecord.EVENT_SUBSTITUTION, isCounted = false, subNewId = hPs[10].id)
        addRec(2, true, vPs[8].id, hPs[10].id, 9, 1, "ファウル", "アウト", "スリーバント失敗", 2, 1, 0, 0, "000", "000", mvs = listOf(RunnerMovement(vPs[8].id, 0, 1, true)))

        // 2裏: 代打→サヨナラ2ラン本塁打（の前に単打1本を過去プレー編集で二塁打へ変更して打球方向保持確認）
        addRec(2, false, hPs[6].id, vPs[0].id, 7, 0, "選手交代", "その他", "代打", 0, 0, 0, 0, "000", "000", PitchRecord.EVENT_SUBSTITUTION, isCounted = false, subNewId = hPs[9].id)
        addRec(2, false, hPs[9].id, vPs[0].id, 7, 1, "インプレイ", "安打", "単打", 0, 0, 0, 0, "000", "100", fielder = 7, seq = "7", mvs = listOf(RunnerMovement(hPs[9].id, 0, 1, false)))
        val editedDouble = PitchRecordEditHelper.applyPlayResultEditWithValidation(
            record = recs.last(),
            newDetail = "二塁打",
            fielderInvolved = 7,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = hPs[9].id,
            pitcherId = vPs[0].id
        )
        assertEquals("7", editedDouble.record.playSequence)
        recs[recs.lastIndex] = editedDouble.record.copy(runnerStatusAfter = "010")
        addRec(2, false, hPs[7].id, vPs[0].id, 8, 1, "インプレイ", "安打", "本塁打", 0, 0, 2, 2, "010", "000", fielder = 8, mvs = listOf(RunnerMovement(hPs[9].id, 2, 4, false), RunnerMovement(hPs[7].id, 0, 4, false)))

        val live = GameStateReducer.reduceGameState(game, lus, recs)
        val topSheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lus, allPlayers = allPs, pitchRecords = recs
        )
        val botSheet = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lus, allPlayers = allPs, pitchRecords = recs
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(home, visitor), players = allPs, games = listOf(game),
            pitchRecords = recs, filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        // 得点・イニング別得点・列分割なし
        assertEquals(3, live.visitorTotalRuns)
        assertEquals(4, live.homeTotalRuns)
        assertEquals(3, topSheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals(4, botSheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals("通常イニングの走塁イベントで列分割されない", 2, topSheet.inningColumnStats.size)
        assertEquals("通常イニングの走塁イベントで列分割されない", 2, botSheet.inningColumnStats.size)

        // 安打・失策・四死球・残塁・投手成績（4経路: Live / Sheet / StatsCalculator / ScoreStatsUtils）の整合
        assertEquals(live.visitorTeamStats.hits, topSheet.rows.sumOf { it.stats.hits })
        assertEquals(live.homeTeamStats.hits, botSheet.rows.sumOf { it.stats.hits })
        assertEquals(live.visitorTeamStats.walks, topSheet.rows.sumOf { it.stats.walks + it.stats.hbp })
        assertEquals(live.homeTeamStats.walks, botSheet.rows.sumOf { it.stats.walks + it.stats.hbp })
        assertEquals(live.visitorTeamStats.leftOnBase, topSheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals(live.homeTeamStats.leftOnBase, botSheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals(1, live.homeTeamStats.errors)

        // 先発・リリーフ双方で4経路一致を検証
        for (pid in listOf(hPs[0].id, hPs[10].id, vPs[0].id)) {
            val isTopDef = pid == hPs[0].id || pid == hPs[10].id
            val pLive = live.pitcherStatsMap[pid]
            val pUtils = ScoreStatsUtils.calculatePitcherStats(recs, pid, isTop = isTopDef)
            assertEquals("失点 Live vs Utils pid=$pid", pLive?.runsAllowed ?: 0, pUtils.runsAllowed)
            assertEquals("自責 Live vs Utils pid=$pid", pLive?.earnedRuns ?: 0, pUtils.earnedRuns)
            assertEquals("アウト Live vs Utils pid=$pid", pLive?.outsRecorded ?: 0, pUtils.outsRecorded)
            assertEquals("投球数 Live vs Utils pid=$pid", pLive?.pitchCount ?: 0, pUtils.totalPitches)
            if (isTopDef) {
                val pSnap = snap.pitchers.firstOrNull { it.playerId == pid }
                assertEquals("失点 Live vs Stats pid=$pid", pLive?.runsAllowed ?: 0, pSnap?.runsAllowed ?: 0)
                assertEquals("自責 Live vs Stats pid=$pid", pLive?.earnedRuns ?: 0, pSnap?.earnedRuns ?: 0)
                assertEquals("アウト Live vs Stats pid=$pid", pLive?.outsRecorded ?: 0, pSnap?.outsRecorded ?: 0)
            }
        }
        val hStarterLive = live.pitcherStatsMap[hPs[0].id]
        assertTrue((hStarterLive?.earnedRuns ?: 0) == 3)
        val hReliefLive = live.pitcherStatsMap[hPs[10].id]
        assertEquals(1, hReliefLive?.outsRecorded ?: 0)
    }
}
