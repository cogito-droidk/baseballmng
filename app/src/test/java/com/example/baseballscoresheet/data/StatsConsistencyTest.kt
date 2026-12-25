package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GameStateReducer / ScoreStatsUtils / StatsCalculator の3つの集計器が、
 * 全プレー種別を含む1試合分の PitchRecord 列に対して完全に一致した成績を算出することを保証するテスト。
 */
class StatsConsistencyTest {

    private val visitorTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
    private val homeTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)

    private val game = Game(
        id = 500L,
        date = "2026-06-15",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "一貫性テスト試合",
        isFinished = true
    )

    private val myPlayers = (1..10).map { i ->
        Player(
            id = 100L + i,
            teamId = homeTeam.id,
            name = "自選手$i",
            kana = "",
            defaultUniformNumber = i,
            throwBat = "右投右打"
        )
    }

    private val oppPlayers = (1..10).map { i ->
        Player(
            id = 200L + i,
            teamId = visitorTeam.id,
            name = "相選手$i",
            kana = "",
            defaultUniformNumber = i,
            throwBat = "右投右打"
        )
    }

    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    private val lineups: List<GameLineup> =
        myPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, homeTeam.id, idx + 1, positions[idx], isStarter = true)
        } + oppPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, visitorTeam.id, idx + 1, positions[idx], isStarter = true)
        }

    /**
     * 指定サイド（isTop）の攻撃イニング群として、全プレー種別を網羅する PitchRecord 列を生成する。
     * - 単打・二塁打・本塁打
     * - 四球・敬遠・申告敬遠・死球
     * - 三振（空振り三振・見逃し三振）・振り逃げ(セーフ)・振り逃げ(アウト)・スリーバント失敗
     * - 打撃妨害・走塁妨害
     * - 犠打・犠飛
     * - 野選・エラー（非自責生還＋通常エラー生還）
     * - 盗塁・ディレードスチール・牽制
     * - 選手交代（代走・投手交代）・チェンジ
     */
    private fun buildFullPlayTypeRecords(
        startId: Long,
        isTop: Boolean,
        batters: List<Player>,
        pitcher1: Long,
        pitcher2: Long
    ): List<PitchRecord> {
        val list = mutableListOf<PitchRecord>()
        var nextId = startId
        fun add(
            inning: Int,
            batterId: Long,
            pitcherId: Long,
            pitchNumberInAtBat: Int,
            pitchResult: String,
            playResultType: String? = null,
            playResultDetail: String? = null,
            fielderInvolved: Int? = null,
            outsBefore: Int = 0,
            rbi: Int = 0,
            runsScored: Int = 0,
            runnerBefore: String = "000",
            runnerAfter: String = "000",
            eventType: String? = null,
            battingOrder: Int? = null,
            runnerMovements: List<RunnerMovement> = emptyList(),
            isPitchCounted: Boolean = true,
            subBase: Int? = null,
            subNewPlayerId: Long? = null,
            errorFielder: Int? = null,
            isEarnedRun: Boolean = true
        ) {
            list.add(
                PitchRecord(
                    id = nextId++,
                    gameId = game.id,
                    inning = inning,
                    isTop = isTop,
                    batterId = batterId,
                    pitcherId = pitcherId,
                    pitchNumberInAtBat = pitchNumberInAtBat,
                    pitchResult = pitchResult,
                    playResultType = playResultType,
                    playResultDetail = playResultDetail,
                    fielderInvolved = fielderInvolved,
                    outsBefore = outsBefore,
                    rbi = rbi,
                    runsScored = runsScored,
                    runnerStatusBefore = runnerBefore,
                    runnerStatusAfter = runnerAfter,
                    eventType = eventType,
                    battingOrder = battingOrder,
                    runnerMovements = runnerMovements,
                    isPitchCounted = isPitchCounted,
                    subBase = subBase,
                    subNewPlayerId = subNewPlayerId,
                    errorFielder = errorFielder,
                    isEarnedRun = isEarnedRun
                )
            )
        }

        val b1 = batters[0].id
        val b2 = batters[1].id
        val b3 = batters[2].id
        val b4 = batters[3].id
        val b5 = batters[4].id
        val b6 = batters[5].id
        val b7 = batters[6].id
        val b8 = batters[7].id
        val b9 = batters[8].id
        val bSub = batters[9].id // 代走・控え選手

        // ===== 1回: 単打、牽制、盗塁、犠打、二塁打(自責1)、四球、振り逃げ(アウト)、空振り三振 =====
        // 1番: 単打
        add(
            inning = 1, batterId = b1, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 8, outsBefore = 0, runnerBefore = "000", runnerAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(b1, 0, 1, cause = "単打"))
        )
        // 牽制（投球数カウント外・PA外）
        add(
            inning = 1, batterId = b2, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "牽制", outsBefore = 0, runnerBefore = "100", runnerAfter = "100",
            eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true
        )
        // 盗塁（1塁→2塁、投球あり）
        add(
            inning = 1, batterId = b2, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁",
            outsBefore = 0, runnerBefore = "100", runnerAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(b1, 1, 2, cause = "S")),
            isPitchCounted = true
        )
        // 2番: 犠打（b1が3塁へ、b2アウト）
        add(
            inning = 1, batterId = b2, pitcherId = pitcher1, pitchNumberInAtBat = 2,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "犠打",
            fielderInvolved = 1, outsBefore = 0, runnerBefore = "010", runnerAfter = "001",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(b1, 2, 3, cause = "犠打"),
                RunnerMovement(b2, 0, 0, isOut = true, outCount = 1, cause = "犠打")
            )
        )
        // 3番: 二塁打（b1生還、自責点1、打点1）
        add(
            inning = 1, batterId = b3, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
            fielderInvolved = 7, outsBefore = 1, rbi = 1, runsScored = 1,
            runnerBefore = "001", runnerAfter = "010",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 3,
            runnerMovements = listOf(
                RunnerMovement(b1, 3, 4, cause = "二塁打"),
                RunnerMovement(b3, 0, 2, cause = "二塁打")
            )
        )
        // 4番: 四球（4球で確定）
        add(1, b4, pitcher1, 1, "ボール", outsBefore = 1, runnerBefore = "010", runnerAfter = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        add(1, b4, pitcher1, 2, "ボール", outsBefore = 1, runnerBefore = "010", runnerAfter = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        add(1, b4, pitcher1, 3, "ボール", outsBefore = 1, runnerBefore = "010", runnerAfter = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        add(
            inning = 1, batterId = b4, pitcherId = pitcher1, pitchNumberInAtBat = 4,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
            outsBefore = 1, runnerBefore = "010", runnerAfter = "110",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 4,
            runnerMovements = listOf(RunnerMovement(b4, 0, 1, cause = "B"))
        )
        // 5番: 振り逃げ(アウト)（2アウト）
        add(1, b5, pitcher1, 1, "ストライク", outsBefore = 1, runnerBefore = "110", runnerAfter = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 5)
        add(1, b5, pitcher1, 2, "ファウル", outsBefore = 1, runnerBefore = "110", runnerAfter = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 5)
        add(
            inning = 1, batterId = b5, pitcherId = pitcher1, pitchNumberInAtBat = 3,
            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "振り逃げ(アウト)",
            outsBefore = 1, runnerBefore = "110", runnerAfter = "110",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 5,
            runnerMovements = listOf(RunnerMovement(b5, 0, 0, isOut = true, outCount = 2, cause = "K"))
        )
        // 6番: 空振り三振（3アウトチェンジ）
        add(1, b6, pitcher1, 1, "ストライク", outsBefore = 2, runnerBefore = "110", runnerAfter = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 6)
        add(1, b6, pitcher1, 2, "ストライク", outsBefore = 2, runnerBefore = "110", runnerAfter = "110", eventType = PitchRecord.EVENT_PITCH, battingOrder = 6)
        add(
            inning = 1, batterId = b6, pitcherId = pitcher1, pitchNumberInAtBat = 3,
            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
            outsBefore = 2, runnerBefore = "110", runnerAfter = "110",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 6,
            runnerMovements = listOf(RunnerMovement(b6, 0, 0, isOut = true, outCount = 3, cause = "K"))
        )

        // ===== 2回: 死球、ディレードスチール、代走(交代)、敬遠、申告敬遠、犠飛(自責1)、エラー(非自責1)、振り逃げ(セーフ)、スリーバント失敗、チェンジ =====
        // 7番: 死球
        add(
            inning = 2, batterId = b7, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "死球",
            outsBefore = 0, runnerBefore = "000", runnerAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 7,
            runnerMovements = listOf(RunnerMovement(b7, 0, 1, cause = "DB"))
        )
        // ディレードスチール（b7が2塁へ、投球数カウント外: pitchNumberInAtBat=0）
        add(
            inning = 2, batterId = b8, pitcherId = pitcher1, pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ディレードスチール",
            outsBefore = 0, runnerBefore = "100", runnerAfter = "010",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(RunnerMovement(b7, 1, 2, cause = "DS")),
            isPitchCounted = true
        )
        // 選手交代（代走: 2塁のb7 → bSub）
        add(
            inning = 2, batterId = b8, pitcherId = pitcher1, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultDetail = "代走",
            outsBefore = 0, runnerBefore = "010", runnerAfter = "010",
            eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
            subBase = 2, subNewPlayerId = bSub
        )
        // 8番: 敬遠（4球目）
        add(2, b8, pitcher1, 1, "ボール", outsBefore = 0, runnerBefore = "010", runnerAfter = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 8)
        add(2, b8, pitcher1, 2, "ボール", outsBefore = 0, runnerBefore = "010", runnerAfter = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 8)
        add(2, b8, pitcher1, 3, "ボール", outsBefore = 0, runnerBefore = "010", runnerAfter = "010", eventType = PitchRecord.EVENT_PITCH, battingOrder = 8)
        add(
            inning = 2, batterId = b8, pitcherId = pitcher1, pitchNumberInAtBat = 4,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "敬遠",
            outsBefore = 0, runnerBefore = "010", runnerAfter = "110",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 8,
            runnerMovements = listOf(RunnerMovement(b8, 0, 1, cause = "IBB"))
        )
        // 9番: 申告敬遠（投球数0、満塁に）
        add(
            inning = 2, batterId = b9, pitcherId = pitcher1, pitchNumberInAtBat = 0,
            pitchResult = "ボール", playResultType = "四死球", playResultDetail = "申告敬遠",
            outsBefore = 0, runnerBefore = "110", runnerAfter = "111",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 9,
            runnerMovements = listOf(
                RunnerMovement(bSub, 2, 3, cause = "IBB"),
                RunnerMovement(b8, 1, 2, cause = "IBB"),
                RunnerMovement(b9, 0, 1, cause = "IBB")
            ),
            isPitchCounted = true // PlayClassification.isCountedPitch が申告敬遠を除外することを確認
        )
        // 1番: 犠飛（bSub生還・自責1、b1アウト）
        add(
            inning = 2, batterId = b1, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "犠飛",
            fielderInvolved = 8, outsBefore = 0, rbi = 1, runsScored = 1,
            runnerBefore = "111", runnerAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 1,
            runnerMovements = listOf(
                RunnerMovement(bSub, 3, 4, cause = "犠飛"),
                RunnerMovement(b1, 0, 0, isOut = true, outCount = 1, cause = "犠飛")
            )
        )
        // 2番: エラー（b8生還・非自責、b9は3塁、b2は1塁）
        add(
            inning = 2, batterId = b2, pitcherId = pitcher1, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
            fielderInvolved = 6, errorFielder = 6, outsBefore = 1, rbi = 0, runsScored = 1,
            runnerBefore = "110", runnerAfter = "101",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 2,
            runnerMovements = listOf(
                RunnerMovement(b8, 2, 4, cause = "E6", scoredByError = true),
                RunnerMovement(b9, 1, 3, cause = "E6"),
                RunnerMovement(b2, 0, 1, cause = "E6")
            ),
            isEarnedRun = false
        )
        // 3番: 振り逃げ(セーフ)（2塁b2進塁、b3は1塁、アウト増えず、三振は加算）
        add(2, b3, pitcher1, 1, "ストライク", outsBefore = 1, runnerBefore = "101", runnerAfter = "101", eventType = PitchRecord.EVENT_PITCH, battingOrder = 3)
        add(2, b3, pitcher1, 2, "ストライク", outsBefore = 1, runnerBefore = "101", runnerAfter = "101", eventType = PitchRecord.EVENT_PITCH, battingOrder = 3)
        add(
            inning = 2, batterId = b3, pitcherId = pitcher1, pitchNumberInAtBat = 3,
            pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
            outsBefore = 1, runnerBefore = "101", runnerAfter = "111",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 3,
            runnerMovements = listOf(
                RunnerMovement(b2, 1, 2, cause = "WP"),
                RunnerMovement(b3, 0, 1, cause = "K")
            )
        )
        // 4番: スリーバント失敗（三振＋アウト）
        add(2, b4, pitcher1, 1, "ストライク", outsBefore = 1, runnerBefore = "111", runnerAfter = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        add(2, b4, pitcher1, 2, "ストライク", outsBefore = 1, runnerBefore = "111", runnerAfter = "111", eventType = PitchRecord.EVENT_PITCH, battingOrder = 4)
        add(
            inning = 2, batterId = b4, pitcherId = pitcher1, pitchNumberInAtBat = 3,
            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "スリーバント失敗",
            outsBefore = 1, runnerBefore = "111", runnerAfter = "111",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 4,
            runnerMovements = listOf(RunnerMovement(b4, 0, 0, isOut = true, outCount = 2, cause = "K"))
        )
        // 手動チェンジ（例: 特別ルールでイニング終了）
        add(
            inning = 3, batterId = 0L, pitcherId = pitcher1, pitchNumberInAtBat = 0,
            pitchResult = "チェンジ", outsBefore = 2, runnerBefore = "111", runnerAfter = "000",
            eventType = PitchRecord.EVENT_INNING_CHANGE, isPitchCounted = false
        )

        // ===== 3回: 投手交代(pitcher2)、打撃妨害、走塁妨害、野選(1アウト)、本塁打(3ラン・うち1人エラー生還テスト用に自責2+非自責1)、見逃し三振、ゴロ =====
        // 選手交代（投手交代: pitcher1 → pitcher2）
        add(
            inning = 3, batterId = b5, pitcherId = pitcher2, pitchNumberInAtBat = 0,
            pitchResult = "選手交代", playResultDetail = "投手交代",
            outsBefore = 0, runnerBefore = "000", runnerAfter = "000",
            eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
        )
        // 5番: 打撃妨害（PA+1, AB+0）
        add(
            inning = 3, batterId = b5, pitcherId = pitcher2, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "打撃妨害",
            outsBefore = 0, runnerBefore = "000", runnerAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 5,
            runnerMovements = listOf(RunnerMovement(b5, 0, 1, cause = "INT"))
        )
        // 6番: 走塁妨害（PA+1, AB+0）
        add(
            inning = 3, batterId = b6, pitcherId = pitcher2, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "走塁妨害",
            outsBefore = 0, runnerBefore = "100", runnerAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 6,
            runnerMovements = listOf(
                RunnerMovement(b5, 1, 2, cause = "OBS"),
                RunnerMovement(b6, 0, 1, cause = "OBS")
            )
        )
        // 7番: 野選（b5が3塁封殺、b6は2塁、b7は1塁）
        add(
            inning = 3, batterId = b7, pitcherId = pitcher2, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "野選", playResultDetail = "野選",
            fielderInvolved = 5, outsBefore = 0, runnerBefore = "110", runnerAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 7,
            runnerMovements = listOf(
                RunnerMovement(b5, 2, 3, isOut = true, outCount = 1, cause = "FC"),
                RunnerMovement(b6, 1, 2, cause = "FC"),
                RunnerMovement(b7, 0, 1, cause = "FC")
            )
        )
        // 8番: 本塁打（3ラン、うち b6 は scoredByError=true として自責2/失点3の境界も検証）
        add(
            inning = 3, batterId = b8, pitcherId = pitcher2, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            fielderInvolved = 8, outsBefore = 1, rbi = 3, runsScored = 3,
            runnerBefore = "110", runnerAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT, battingOrder = 8,
            runnerMovements = listOf(
                RunnerMovement(b6, 2, 4, cause = "HR", scoredByError = true),
                RunnerMovement(b7, 1, 4, cause = "HR"),
                RunnerMovement(b8, 0, 4, cause = "HR")
            ),
            isEarnedRun = true
        )
        // 9番: 見逃し三振（2アウト）
        add(3, b9, pitcher2, 1, "ストライク", outsBefore = 1, runnerBefore = "000", runnerAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 9)
        add(3, b9, pitcher2, 2, "ストライク", outsBefore = 1, runnerBefore = "000", runnerAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 9)
        add(
            inning = 3, batterId = b9, pitcherId = pitcher2, pitchNumberInAtBat = 3,
            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "見逃し三振",
            outsBefore = 1, runnerBefore = "000", runnerAfter = "000",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 9,
            runnerMovements = listOf(RunnerMovement(b9, 0, 0, isOut = true, outCount = 2, cause = "K"))
        )
        // 1番: 三振（表記揺れ "三振" も確認、3アウト）
        add(
            inning = 3, batterId = b1, pitcherId = pitcher2, pitchNumberInAtBat = 1,
            pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "三振",
            outsBefore = 2, runnerBefore = "000", runnerAfter = "000",
            eventType = PitchRecord.EVENT_PITCH, battingOrder = 1,
            runnerMovements = listOf(RunnerMovement(b1, 0, 0, isOut = true, outCount = 3, cause = "K"))
        )

        return list
    }

    @Test
    fun allThreeAggregators_matchCompletelyAcrossAllPlayTypes() {
        val myPitcher1 = myPlayers[0].id
        val myPitcher2 = myPlayers[9].id
        val oppPitcher1 = oppPlayers[0].id
        val oppPitcher2 = oppPlayers[9].id

        // 表（相手攻撃＝自チーム投手登板）と裏（自チーム攻撃＝自チーム打者出場）を1試合分として並べる
        val topRecords = buildFullPlayTypeRecords(
            startId = 1L,
            isTop = true,
            batters = oppPlayers,
            pitcher1 = myPitcher1,
            pitcher2 = myPitcher2
        )
        val bottomRecords = buildFullPlayTypeRecords(
            startId = 1000L,
            isTop = false,
            batters = myPlayers,
            pitcher1 = oppPitcher1,
            pitcher2 = oppPitcher2
        )
        val allRecords = topRecords + bottomRecords

        // 1. GameStateReducer
        val liveState = GameStateReducer.reduceGameState(game, lineups, allRecords)

        // 2. StatsCalculator
        val snapshot = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = myPlayers + oppPlayers,
            games = listOf(game),
            pitchRecords = allRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val calcBatters = snapshot.batters.associateBy { it.playerId }
        val calcPitchers = snapshot.pitchers.associateBy { it.playerId }

        // --- 打者ごとの完全一致検証（自チーム全10選手: 1..9番 + 代走控え）---
        for (player in myPlayers) {
            val pid = player.id
            val reducerB = liveState.batterStatsMap[pid]
            val calcB = calcBatters[pid]
            val utilsB = ScoreStatsUtils.calculateBatterStats(allRecords, batterId = pid, isTop = false)

            // PA / AB / H / BB(四死球合算) / K / RBI: 3者完全一致
            val rPa = reducerB?.plateAppearances ?: 0
            val cPa = calcB?.pa ?: 0
            assertEquals("PA mismatch for player $pid (Reducer vs StatsCalculator)", rPa, cPa)
            assertEquals("PA mismatch for player $pid (Reducer vs ScoreStatsUtils)", rPa, utilsB.pa)

            val rAb = reducerB?.atBats ?: 0
            val cAb = calcB?.ab ?: 0
            assertEquals("AB mismatch for player $pid (Reducer vs StatsCalculator)", rAb, cAb)
            assertEquals("AB mismatch for player $pid (Reducer vs ScoreStatsUtils)", rAb, utilsB.ab)

            val rHits = reducerB?.hits ?: 0
            val cHits = calcB?.hits ?: 0
            assertEquals("H mismatch for player $pid (Reducer vs StatsCalculator)", rHits, cHits)
            assertEquals("H mismatch for player $pid (Reducer vs ScoreStatsUtils)", rHits, utilsB.hits)

            val rBb = (reducerB?.walks ?: 0) + (reducerB?.hbp ?: 0)
            val cBb = calcB?.bbAndHbp ?: 0
            assertEquals("BB mismatch for player $pid (Reducer vs StatsCalculator)", rBb, cBb)
            assertEquals("BB mismatch for player $pid (Reducer vs ScoreStatsUtils)", rBb, utilsB.walks)

            val rK = reducerB?.strikeouts ?: 0
            val cK = calcB?.strikeouts ?: 0
            assertEquals("K mismatch for player $pid (Reducer vs StatsCalculator)", rK, cK)
            assertEquals("K mismatch for player $pid (Reducer vs ScoreStatsUtils)", rK, utilsB.strikeouts)

            val rRbi = reducerB?.rbi ?: 0
            val cRbi = calcB?.rbi ?: 0
            assertEquals("RBI mismatch for player $pid (Reducer vs StatsCalculator)", rRbi, cRbi)
            assertEquals("RBI mismatch for player $pid (Reducer vs ScoreStatsUtils)", rRbi, utilsB.rbi)

            // R / SB: GameStateReducer vs StatsCalculator 完全一致
            val rRuns = reducerB?.runs ?: 0
            val cRuns = calcB?.runs ?: 0
            assertEquals("R mismatch for player $pid (Reducer vs StatsCalculator)", rRuns, cRuns)

            val rSb = reducerB?.stolenBases ?: 0
            val cSb = calcB?.stolenBases ?: 0
            assertEquals("SB mismatch for player $pid (Reducer vs StatsCalculator)", rSb, cSb)
        }

        // チーム打撃合計の検算（空でないことも保証）
        val teamBatting = snapshot.teamBatting
        assertEquals(liveState.homeTeamStats.atBats, teamBatting.ab)
        assertEquals(liveState.homeTeamStats.hits, teamBatting.hits)
        assertEquals(liveState.homeTeamStats.walks, teamBatting.bbAndHbp)
        assertEquals(liveState.homeTeamStats.strikeouts, teamBatting.strikeouts)
        assertEquals(liveState.homeTeamStats.runs, teamBatting.runs)
        assertEquals(liveState.homeTeamStats.rbi, teamBatting.rbi)
        assertEquals(liveState.homeTeamStats.stolenBases, teamBatting.stolenBases)
        assertTrue("PA should be > 0", teamBatting.pa > 0)
        assertEquals(2, teamBatting.stolenBases) // 盗塁 + ディレードスチール
        assertEquals(6, teamBatting.runs) // 二塁打(1) + 犠飛(1) + エラー(1) + 本塁打(3)

        // --- 投手ごとの完全一致検証（自チーム先発 myPitcher1・リリーフ myPitcher2）---
        for (pitcherId in listOf(myPitcher1, myPitcher2)) {
            val reducerP = liveState.pitcherStatsMap[pitcherId]!!
            val calcP = calcPitchers[pitcherId]!!
            val utilsP = ScoreStatsUtils.calculatePitcherStats(allRecords, pitcherId = pitcherId, isTop = true)

            // 投球数: 3者完全一致（申告敬遠・牽制・交代・チェンジ・投球なしDSは除外）
            assertEquals("PitchCount mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerP.pitchCount, calcP.pitchCount)
            assertEquals("PitchCount mismatch for pitcher $pitcherId (Reducer vs ScoreStatsUtils)", reducerP.pitchCount, utilsP.totalPitches)

            // 奪アウト: 3者完全一致
            assertEquals("OutsRecorded mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerP.outsRecorded, calcP.outsRecorded)
            assertEquals("OutsRecorded mismatch for pitcher $pitcherId (Reducer vs ScoreStatsUtils)", reducerP.outsRecorded, utilsP.outsRecorded)

            // 被安打・与四死球・奪三振・失点: 3者完全一致
            assertEquals("HitsAllowed mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerP.hitsAllowed, calcP.hitsAllowed)
            assertEquals("HitsAllowed mismatch for pitcher $pitcherId (Reducer vs ScoreStatsUtils)", reducerP.hitsAllowed, utilsP.hitsAllowed)

            val reducerBbHbpAllowed = reducerP.walksAllowed + reducerP.hbpAllowed
            assertEquals("WalksAllowed mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerBbHbpAllowed, calcP.bbAndHbp)
            assertEquals("WalksAllowed mismatch for pitcher $pitcherId (Reducer vs ScoreStatsUtils)", reducerBbHbpAllowed, utilsP.walksAllowed)

            assertEquals("Strikeouts mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerP.strikeouts, calcP.strikeouts)
            assertEquals("Strikeouts mismatch for pitcher $pitcherId (Reducer vs ScoreStatsUtils)", reducerP.strikeouts, utilsP.strikeouts)

            assertEquals("RunsAllowed mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerP.runsAllowed, calcP.runsAllowed)
            assertEquals("RunsAllowed mismatch for pitcher $pitcherId (Reducer vs ScoreStatsUtils)", reducerP.runsAllowed, utilsP.runsAllowed)

            // 自責点: GameStateReducer vs StatsCalculator vs PlayClassification 直接合算の完全一致
            val expectedEarnedRuns = topRecords
                .filter { it.pitcherId == pitcherId }
                .sumOf { PlayClassification.computeEarnedRuns(it) }
            assertEquals("EarnedRuns mismatch for pitcher $pitcherId (Reducer vs StatsCalculator)", reducerP.earnedRuns, calcP.earnedRuns)
            assertEquals("EarnedRuns mismatch for pitcher $pitcherId (Reducer vs PlayClassification)", reducerP.earnedRuns, expectedEarnedRuns)
        }

        // 先発・リリーフそれぞれの自責点期待値を明示確認
        // myPitcher1: 二塁打(自責1) + 犠飛(自責1) + エラー(非自責1) = 失点3・自責2
        assertEquals(3, calcPitchers[myPitcher1]!!.runsAllowed)
        assertEquals(2, calcPitchers[myPitcher1]!!.earnedRuns)
        // myPitcher2: 本塁打3ラン(うち1人はscoredByError=true) = 失点3・自責2
        assertEquals(3, calcPitchers[myPitcher2]!!.runsAllowed)
        assertEquals(2, calcPitchers[myPitcher2]!!.earnedRuns)
    }

    @Test
    fun overCountContinue_matchesBetweenGameStateReducerAndStatsCalculator() {
        val pitcherId = myPlayers[0].id
        val batter1 = oppPlayers[0].id
        val batter2 = oppPlayers[1].id

        val records = listOf(
            // 5B四球
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 2, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 3, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            PitchRecord(id = 4L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 4, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1, isOverCountContinue = true),
            PitchRecord(id = 5L, gameId = game.id, inning = 1, isTop = true, batterId = batter1, pitcherId = pitcherId, pitchNumberInAtBat = 5, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 1),
            // 4S三振
            PitchRecord(id = 6L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 1, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            PitchRecord(id = 7L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 2, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2),
            PitchRecord(id = 8L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 3, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2, isOverCountContinue = true),
            PitchRecord(id = 9L, gameId = game.id, inning = 1, isTop = true, batterId = batter2, pitcherId = pitcherId, pitchNumberInAtBat = 4, pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH, battingOrder = 2)
        )

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val reducerP = live.pitcherStatsMap[pitcherId]!!
        val snapshot = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = myPlayers + oppPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val calcP = snapshot.pitchers.first { it.playerId == pitcherId }

        assertEquals(9, reducerP.pitchCount)
        assertEquals(reducerP.pitchCount, calcP.pitchCount)
        assertEquals(4, reducerP.strikes)
        assertEquals(reducerP.strikes, calcP.strikePitches)
        assertEquals(1, reducerP.walksAllowed)
        assertEquals(reducerP.walksAllowed, calcP.bbAndHbp)
        assertEquals(1, reducerP.strikeouts)
        assertEquals(reducerP.strikeouts, calcP.strikeouts)
        assertEquals(0, live.overCountPitchesInAtBat)
    }
}
