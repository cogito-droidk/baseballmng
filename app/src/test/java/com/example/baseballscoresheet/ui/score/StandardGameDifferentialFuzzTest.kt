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
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * スタンダード9人野球（6〜7回・表裏両方）の4経路完全一致 差分ファズテスト。
 *
 * 4経路:
 * 1. GameStateReducer.reduceGameState (LiveGameState)
 * 2. StatsCalculator.calculate (シーズン/通算集計)
 * 3. ScoreStatsUtils.calculatePitcherStats / calculateBatterStats (クイック集計)
 * 4. GameStateReducer.buildScoreSheetModel (早稲田式スコアシート)
 */
class StandardGameDifferentialFuzzTest {

    private val visitor = Team(id = 1L, name = "先攻クラブ", abbreviation = "先", isMyTeam = false)
    private val home = Team(id = 2L, name = "後攻クラブ", abbreviation = "後", isMyTeam = true)
    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
        "ショート", "レフト", "センター", "ライト"
    )

    private fun makePlayers(teamId: Long, baseId: Long, prefix: String): List<Player> =
        (1..12).map { idx ->
            Player(
                id = baseId + idx,
                teamId = teamId,
                name = "$prefix$idx",
                kana = "",
                defaultUniformNumber = idx,
                throwBat = "右投右打",
                defaultPosition = if (idx <= 9) positions[idx - 1] else "控え"
            )
        }

    private fun makeLineups(gameId: Long, teamId: Long, ps: List<Player>): List<GameLineup> =
        ps.mapIndexed { idx, p ->
            GameLineup(
                gameId = gameId,
                playerId = p.id,
                teamId = teamId,
                battingOrder = if (idx < 9) idx + 1 else 0,
                position = if (idx < 9) positions[idx] else "控え",
                isStarter = idx < 9,
                uniformNumber = idx + 1
            )
        }

    @Test
    fun standard9PlayerGames_fourPathsStayStrictlyConsistent_seeds1To500() {
        for (seed in 1..500) {
            runDifferentialGame(seed.toLong())
        }
    }

    private fun runDifferentialGame(seed: Long) {
        val rng = Random(seed)
        val totalInnings = if (rng.nextBoolean()) 6 else 7
        val vPs = makePlayers(visitor.id, 100L, "先")
        val hPs = makePlayers(home.id, 200L, "後")
        val allPs = vPs + hPs
        val gameBase = Game(
            id = 1000L + seed,
            date = "2026-10-01",
            homeTeamId = home.id,
            visitorTeamId = visitor.id,
            location = "市民球場",
            memo = ""
        )
        val lineups = makeLineups(gameBase.id, visitor.id, vPs) + makeLineups(gameBase.id, home.id, hPs)

        val records = mutableListOf<PitchRecord>()
        val redoStack = mutableListOf<PitchRecord>()
        var nextId = 1L

        val vOrder = vPs.take(9).map { it.id }.toMutableList()
        val hOrder = hPs.take(9).map { it.id }.toMutableList()
        val vBench = vPs.drop(9).map { it.id }.toMutableList()
        val hBench = hPs.drop(9).map { it.id }.toMutableList()
        var vPitcherId = vPs[0].id
        var hPitcherId = hPs[0].id
        var vIdx = 0
        var hIdx = 0
        var vRuns = 0
        var hRuns = 0
        var isWalkOff = false
        var expectedTopCols = 0
        var expectedBotCols = 0

        for (inning in 1..totalInnings) {
            for (isTop in listOf(true, false)) {
                if (isWalkOff) break
                // 最終回裏で既にホームがリードしていればスキップ
                if (inning == totalInnings && !isTop && hRuns > vRuns) break

                val offOrder = if (isTop) vOrder else hOrder
                val offBench = if (isTop) vBench else hBench
                val defOrder = if (isTop) hOrder else vOrder
                val defBench = if (isTop) hBench else vBench
                var defPitcherId = if (isTop) hPitcherId else vPitcherId

                val bases = arrayOfNulls<Long>(4)
                var outs = 0
                var balls = 0
                var strikes = 0
                var pitchNum = 0
                val halfStartCols = 1
                var battersInHalf = 0
                val ordersSeen = mutableSetOf<Int>()

                while (outs < 3 && !isWalkOff) {
                    val curIdx = if (isTop) vIdx else hIdx
                    val orderNum = (curIdx % 9) + 1
                    var batterId = offOrder[curIdx % 9]
                    val beforeBits = bits(bases)

                    // ときどき交代イベント（代打・代走・投手交代・守備入替）
                    val subRoll = rng.nextInt(100)
                    if (subRoll < 3 && offBench.isNotEmpty()) {
                        // 代打
                        val newId = offBench.removeAt(0)
                        val oldId = batterId
                        offOrder[curIdx % 9] = newId
                        batterId = newId
                        records.add(
                            PitchRecord(
                                id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                batterId = oldId, pitcherId = defPitcherId, battingOrder = orderNum,
                                pitchNumberInAtBat = 0, pitchResult = "選手交代",
                                playResultType = "その他", playResultDetail = "代打",
                                outsBefore = outs, outsRecorded = 0,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
                                subNewPlayerId = newId
                            )
                        )
                    } else if (subRoll in 3..5 && bases[1] != null && offBench.isNotEmpty()) {
                        // 代走
                        val newId = offBench.removeAt(0)
                        val oldId = bases[1] ?: continue
                        bases[1] = newId
                        records.add(
                            PitchRecord(
                                id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                batterId = oldId, pitcherId = defPitcherId, battingOrder = orderNum,
                                pitchNumberInAtBat = 0, pitchResult = "選手交代",
                                playResultType = "その他", playResultDetail = "代走",
                                outsBefore = outs, outsRecorded = 0,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
                                subBase = 1, subNewPlayerId = newId
                            )
                        )
                    } else if (subRoll in 6..7 && defBench.isNotEmpty()) {
                        // ベンチからの投手交代
                        val newP = defBench.removeAt(0)
                        records.add(
                            PitchRecord(
                                id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                batterId = defPitcherId, pitcherId = newP, battingOrder = 1,
                                pitchNumberInAtBat = 0, pitchResult = "選手交代",
                                playResultType = "その他", playResultDetail = "投手交代",
                                outsBefore = outs, outsRecorded = 0,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
                                subNewPlayerId = newP
                            )
                        )
                        defPitcherId = newP
                        if (isTop) hPitcherId = newP else vPitcherId = newP
                    } else if (subRoll == 8 && defOrder.size >= 4) {
                        // 野手からの投手交代（守備入替）
                        val fielderIdx = 1 + rng.nextInt(defOrder.size - 1)
                        val newP = defOrder[fielderIdx]
                        if (newP != defPitcherId) {
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                    batterId = defPitcherId, pitcherId = newP, battingOrder = fielderIdx + 1,
                                    pitchNumberInAtBat = 0, pitchResult = "選手交代",
                                    playResultType = "その他", playResultDetail = "投手交代",
                                    outsBefore = outs, outsRecorded = 0,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
                                    subNewPlayerId = newP
                                )
                            )
                            defPitcherId = newP
                            if (isTop) hPitcherId = newP else vPitcherId = newP
                        }
                    }

                    // ときどきボール/ストライク/2Sファウル（単独投球）
                    if (balls < 3 && rng.nextInt(100) < 18) {
                        pitchNum++
                        balls++
                        records.add(
                            PitchRecord(
                                id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                batterId = batterId, pitcherId = defPitcherId, battingOrder = orderNum,
                                pitchNumberInAtBat = pitchNum, pitchResult = "ボール",
                                outsBefore = outs, outsRecorded = 0,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
                            )
                        )
                        continue
                    }
                    if (rng.nextInt(100) < 18) {
                        val isFoul = strikes == 2 && rng.nextBoolean()
                        if (strikes < 2 || isFoul) {
                            pitchNum++
                            if (!isFoul) strikes++
                            records.add(
                                PitchRecord(
                                    id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                    batterId = batterId, pitcherId = defPitcherId, battingOrder = orderNum,
                                    pitchNumberInAtBat = pitchNum,
                                    pitchResult = if (isFoul) "ファウル" else "ストライク",
                                    outsBefore = outs, outsRecorded = 0,
                                    runnerStatusBefore = beforeBits, runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
                                )
                            )
                            continue
                        }
                    }

                    // 走塁イベント（走者がいるとき）
                    val hasRunner = bases[1] != null || bases[2] != null || bases[3] != null
                    if (hasRunner && rng.nextInt(100) < 16) {
                        val rRoll = rng.nextInt(10)
                        val mvs = mutableListOf<RunnerMovement>()
                        var eventName = "暴投"
                        var isOutEvent = false
                        var runsNow = 0
                        var counted = false
                        var pitchResult = "走塁イベント"
                        when {
                            rRoll < 2 && bases[1] != null && bases[2] == null -> {
                                eventName = if (rRoll == 0) "盗塁" else "ディレードスチール"
                                val r = bases[1] ?: break
                                bases[2] = r; bases[1] = null
                                mvs.add(RunnerMovement(r, 1, 2, false, cause = if (rRoll == 0) "S" else "DS"))
                                counted = rng.nextBoolean() && balls < 3 && strikes < 2
                            }
                            rRoll == 2 && bases[1] != null && bases[2] != null && bases[3] == null -> {
                                eventName = "重盗"
                                val r2 = bases[2] ?: break
                                val r1 = bases[1] ?: break
                                bases[3] = r2; bases[2] = r1; bases[1] = null
                                mvs.add(RunnerMovement(r2, 2, 3, false, cause = "DS"))
                                mvs.add(RunnerMovement(r1, 1, 2, false, cause = "S"))
                            }
                            rRoll == 3 && bases[1] != null -> {
                                eventName = "盗塁死"
                                isOutEvent = true
                                val r = bases[1] ?: break
                                bases[1] = null
                                outs++
                                mvs.add(RunnerMovement(r, 1, 2, true, cause = "CS", outCount = outs))
                            }
                            rRoll == 4 && bases[1] != null -> {
                                eventName = "牽制死"
                                pitchResult = "牽制"
                                isOutEvent = true
                                val r = bases[1] ?: break
                                bases[1] = null
                                outs++
                                mvs.add(RunnerMovement(r, 1, 1, true, cause = "PO", outCount = outs))
                            }
                            rRoll in 5..7 -> {
                                eventName = when (rRoll) {
                                    5 -> "暴投"
                                    6 -> "捕逸"
                                    else -> "ボーク"
                                }
                                val cause = when (rRoll) {
                                    5 -> "WP"
                                    6 -> "PB"
                                    else -> "BK"
                                }
                                for (b in 3 downTo 1) {
                                    val r = bases[b] ?: continue
                                    bases[b] = null
                                    if (b == 3) {
                                        runsNow++
                                        mvs.add(RunnerMovement(r, 3, 4, false, cause = cause))
                                    } else {
                                        bases[b + 1] = r
                                        mvs.add(RunnerMovement(r, b, b + 1, false, cause = cause))
                                    }
                                }
                            }
                            else -> continue
                        }
                        if (mvs.isNotEmpty()) {
                            if (counted) pitchNum++
                            val rec = PitchRecord(
                                id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                                batterId = batterId, pitcherId = defPitcherId, battingOrder = orderNum,
                                pitchNumberInAtBat = if (counted) pitchNum else 0,
                                pitchResult = pitchResult,
                                playResultType = if (isOutEvent) "アウト" else "その他",
                                playResultDetail = eventName,
                                outsBefore = if (isOutEvent) outs - 1 else outs,
                                outsRecorded = if (isOutEvent) 1 else 0,
                                runsScored = runsNow, rbi = 0,
                                runnerStatusBefore = beforeBits, runnerStatusAfter = bits(bases),
                                eventType = PitchRecord.EVENT_RUNNER,
                                isPitchCounted = counted,
                                isEarnedRun = eventName !in PlayClassification.RUNNER_UNEARNED_ADVANCE_DETAILS,
                                runnerMovements = mvs
                            )
                            records.add(rec)
                            if (isTop) vRuns += runsNow else hRuns += runsNow
                            if (inning == totalInnings && !isTop && hRuns > vRuns) {
                                isWalkOff = true
                            }
                            continue
                        }
                    }

                    // 打席結果
                    val mvs = mutableListOf<RunnerMovement>()
                    var pRes = "インプレイ"
                    var pType = "アウト"
                    var pDetail = "フライ"
                    var outsRec = 0
                    var runsNow = 0
                    var rbi = 0
                    var fielder: Int? = null
                    var errFielder: Int? = null
                    var seq: String? = null
                    var isCounted = true
                    var isEarned = true
                    pitchNum++

                    val roll = rng.nextInt(100)
                    when {
                        roll < 15 -> { // 単打
                            pType = "安打"; pDetail = "単打"; fielder = 7 + rng.nextInt(3); seq = "$fielder"
                            runsNow = advanceAll(bases, 1, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 22 -> { // 二塁打
                            pType = "安打"; pDetail = "二塁打"; fielder = 7 + rng.nextInt(3); seq = "$fielder"
                            runsNow = advanceAll(bases, 2, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 25 -> { // 三塁打
                            pType = "安打"; pDetail = "三塁打"; fielder = 8 + rng.nextInt(2); seq = "$fielder"
                            runsNow = advanceAll(bases, 3, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 29 -> { // 本塁打
                            pType = "安打"; pDetail = "本塁打"; fielder = 7 + rng.nextInt(3)
                            runsNow = advanceAll(bases, 4, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 36 -> { // 四球（押し出し含む）
                            pRes = "ボール"; pType = "四死球"; pDetail = "四球"
                            runsNow = advanceForce(bases, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 39 -> { // 申告敬遠
                            pRes = "ボール"; pType = "四死球"; pDetail = "申告敬遠"; isCounted = false; pitchNum--
                            runsNow = advanceForce(bases, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 42 -> { // 死球
                            pRes = "ボール"; pType = "四死球"; pDetail = "死球"
                            runsNow = advanceForce(bases, batterId, mvs)
                            rbi = runsNow
                        }
                        roll < 48 -> { // 空振り三振
                            pRes = "ストライク"; pType = "アウト"; pDetail = "空振り三振"; outsRec = 1
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        roll < 52 -> { // 見逃し三振
                            pRes = "ストライク"; pType = "アウト"; pDetail = "見逃し三振"; outsRec = 1
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        roll < 54 -> { // スリーバント失敗
                            pRes = "ファウル"; pType = "アウト"; pDetail = "スリーバント失敗"; outsRec = 1
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        roll < 59 && outs < 2 && bases[1] != null -> { // 併殺打
                            pType = "アウト"; pDetail = "併殺打"; fielder = 6; seq = "6-4-3"; outsRec = 2
                            val r1 = bases[1] ?: break
                            bases[1] = null
                            mvs.add(RunnerMovement(r1, 1, 0, true, outCount = outs + 1))
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 2))
                        }
                        roll < 64 && outs < 2 && (bases[1] != null || bases[2] != null) -> { // 犠打
                            pType = "アウト"; pDetail = "犠打"; fielder = 1; seq = "1-3"; outsRec = 1
                            for (b in 2 downTo 1) {
                                val r = bases[b] ?: continue
                                bases[b] = null
                                if (bases[b + 1] == null) {
                                    bases[b + 1] = r
                                    mvs.add(RunnerMovement(r, b, b + 1, false))
                                }
                            }
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        roll < 69 && outs < 2 && bases[3] != null -> { // 犠飛
                            pType = "アウト"; pDetail = "犠飛"; fielder = 8; outsRec = 1
                            val r3 = bases[3] ?: break
                            bases[3] = null
                            runsNow = 1; rbi = 1
                            mvs.add(RunnerMovement(r3, 3, 4, false))
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        roll < 74 && bases[1] != null -> { // 野選
                            pType = "野選"; pDetail = "野選"; fielder = 6; seq = "6-4"; outsRec = 1
                            val r1 = bases[1] ?: break
                            bases[1] = batterId
                            mvs.add(RunnerMovement(r1, 1, 0, true, outCount = outs + 1))
                            mvs.add(RunnerMovement(batterId, 0, 1, false))
                        }
                        roll < 79 -> { // エラー
                            pType = "エラー"; pDetail = "エラー"; errFielder = 5; isEarned = false
                            runsNow = advanceAll(bases, 1, batterId, mvs, scoredByError = true)
                            rbi = 0
                        }
                        roll < 86 -> { // ゴロ
                            pType = "アウト"; pDetail = "ゴロ"; fielder = 6; seq = "6-3"; outsRec = 1
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        roll < 93 -> { // ライナー
                            pType = "アウト"; pDetail = "ライナー"; fielder = 4; outsRec = 1
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                        else -> { // フライ
                            pType = "アウト"; pDetail = "フライ"; fielder = 7 + rng.nextInt(3); outsRec = 1
                            mvs.add(RunnerMovement(batterId, 0, 1, true, outCount = outs + 1))
                        }
                    }

                    val rec = PitchRecord(
                        id = nextId++, gameId = gameBase.id, inning = inning, isTop = isTop,
                        batterId = batterId, pitcherId = defPitcherId, battingOrder = orderNum,
                        pitchNumberInAtBat = if (isCounted) pitchNum else 0,
                        pitchResult = pRes, playResultType = pType, playResultDetail = pDetail,
                        outsBefore = outs, outsRecorded = outsRec,
                        runsScored = runsNow, rbi = rbi,
                        runnerStatusBefore = beforeBits, runnerStatusAfter = bits(bases),
                        eventType = PitchRecord.EVENT_AT_BAT,
                        fielderInvolved = fielder, errorFielder = errFielder,
                        playSequence = seq, isPitchCounted = isCounted, isEarnedRun = isEarned,
                        runnerMovements = mvs
                    )
                    records.add(rec)

                    // ときどき Undo/Redo（末尾を取り消してやり直し）
                    if (rng.nextInt(100) < 4) {
                        val undone = records.removeAt(records.lastIndex)
                        redoStack.add(undone)
                        records.add(redoStack.removeAt(redoStack.lastIndex))
                    }

                    // ときどき過去プレー編集（単打→二塁打は走者状況一致のため単打のまま playSequence 保持を検証）
                    if (pDetail == "単打" && seq != null && rng.nextInt(100) < 8) {
                        val edited = PitchRecordEditHelper.applyPlayResultEditWithValidation(
                            record = records.last(),
                            newDetail = "単打",
                            fielderInvolved = fielder,
                            rbi = rbi,
                            runsScored = runsNow,
                            isEarnedRun = true,
                            batterId = batterId,
                            pitcherId = defPitcherId
                        )
                        assertEquals("単打編集で playSequence 保持 seed=$seed", seq, edited.record.playSequence)
                        records[records.lastIndex] = edited.record
                    }

                    // 不変条件: 同一走者IDの複数塁重複なし & outs 妥当
                    val activeRunners = listOfNotNull(bases[1], bases[2], bases[3])
                    assertEquals("塁上走者重複なし seed=$seed", activeRunners.size, activeRunners.distinct().size)

                    outs += outsRec
                    if (isTop) vRuns += runsNow else hRuns += runsNow
                    if (isTop) vIdx++ else hIdx++
                    if (orderNum in ordersSeen) {
                        ordersSeen.clear()
                    }
                    ordersSeen.add(orderNum)
                    battersInHalf++
                    balls = 0; strikes = 0; pitchNum = 0

                    if (inning == totalInnings && !isTop && hRuns > vRuns) {
                        isWalkOff = true
                    }
                }
                if (battersInHalf > 0) {
                    val colsThisHalf = 1 + ((battersInHalf - 1) / 9)
                    if (isTop) expectedTopCols += colsThisHalf else expectedBotCols += colsThisHalf
                }
                // ハーフイニング内の最終 outs は 0..3（サヨナラ時は 0..2）
                assertTrue("outs 妥当 seed=$seed outs=$outs", outs in 0..3)
                if (isWalkOff) assertTrue("サヨナラ時 outs in 0..2 seed=$seed", outs in 0..2)
                // 未使用変数警告回避
                assertTrue(halfStartCols >= 1)
            }
        }

        // 試合終了〜再開〜再終了の一貫性（終了状態でアサート）
        val finishedGame = gameBase.copy(isFinished = true, endReason = if (isWalkOff) "サヨナラ" else "試合終了")
        val live = GameStateReducer.reduceGameState(finishedGame, lineups, records)
        val liveReopened = GameStateReducer.reduceGameState(gameBase.copy(isFinished = false), lineups, records)
        assertEquals("終了/再開で得点一致 seed=$seed", live.visitorTotalRuns, liveReopened.visitorTotalRuns)
        assertEquals("終了/再開で得点一致(後) seed=$seed", live.homeTotalRuns, liveReopened.homeTotalRuns)

        val topSheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = finishedGame, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPs, pitchRecords = records
        )
        val botSheet = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = finishedGame, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = allPs, pitchRecords = records
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(home, visitor), players = allPs, games = listOf(finishedGame),
            pitchRecords = records, filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        // チーム得点・イニング別得点・イニング列数
        assertEquals("先攻イニング列数 seed=$seed", expectedTopCols, topSheet.inningColumnStats.size)
        assertEquals("後攻イニング列数 seed=$seed", expectedBotCols, botSheet.inningColumnStats.size)
        assertEquals("先攻得点 Live vs Sheet seed=$seed", live.visitorTotalRuns, topSheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals("後攻得点 Live vs Sheet seed=$seed", live.homeTotalRuns, botSheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals("先攻得点 Live vs expected seed=$seed", vRuns, live.visitorTotalRuns)
        assertEquals("後攻得点 Live vs expected seed=$seed", hRuns, live.homeTotalRuns)
        assertEquals("先攻イニング別得点 seed=$seed", live.visitorInningScores.sum(), live.visitorTotalRuns)
        assertEquals("後攻イニング別得点 seed=$seed", live.homeInningScores.sum(), live.homeTotalRuns)

        // 安打・四死球・失策・残塁（Live vs Sheet）
        assertEquals("先攻安打 seed=$seed", live.visitorTeamStats.hits, topSheet.rows.sumOf { it.stats.hits })
        assertEquals("後攻安打 seed=$seed", live.homeTeamStats.hits, botSheet.rows.sumOf { it.stats.hits })
        assertEquals("先攻四死球 seed=$seed", live.visitorTeamStats.walks, topSheet.rows.sumOf { it.stats.walks + it.stats.hbp })
        assertEquals("後攻四死球 seed=$seed", live.homeTeamStats.walks, botSheet.rows.sumOf { it.stats.walks + it.stats.hbp })
        assertEquals("先攻三振 seed=$seed", live.visitorTeamStats.strikeouts, topSheet.rows.sumOf { it.stats.strikeouts })
        assertEquals("後攻三振 seed=$seed", live.homeTeamStats.strikeouts, botSheet.rows.sumOf { it.stats.strikeouts })
        assertEquals("先攻打点 seed=$seed", live.visitorTeamStats.rbi, topSheet.rows.sumOf { it.stats.rbi })
        assertEquals("後攻打点 seed=$seed", live.homeTeamStats.rbi, botSheet.rows.sumOf { it.stats.rbi })
        assertEquals("先攻盗塁 seed=$seed", live.visitorTeamStats.stolenBases, topSheet.rows.sumOf { it.stats.stolenBases })
        assertEquals("後攻盗塁 seed=$seed", live.homeTeamStats.stolenBases, botSheet.rows.sumOf { it.stats.stolenBases })
        assertEquals("先攻残塁 seed=$seed", live.visitorTeamStats.leftOnBase, topSheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals("後攻残塁 seed=$seed", live.homeTeamStats.leftOnBase, botSheet.rows.sumOf { it.stats.leftOnBase })
        assertEquals("後攻失策 Live vs TopSheet seed=$seed", live.homeTeamStats.errors, topSheet.inningColumnStats.values.sumOf { it.errors })
        assertEquals("先攻失策 Live vs BotSheet seed=$seed", live.visitorTeamStats.errors, botSheet.inningColumnStats.values.sumOf { it.errors })

        // 負値なし & 投手成績4経路厳密一致
        assertTrue("先攻得点>=0", live.visitorTotalRuns >= 0)
        assertTrue("後攻得点>=0", live.homeTotalRuns >= 0)
        for ((pid, lp) in live.pitcherStatsMap) {
            val isHomePitcher = hPs.any { it.id == pid }
            val up = ScoreStatsUtils.calculatePitcherStats(records, pid, isTop = isHomePitcher)
            assertTrue("負値なし pid=$pid seed=$seed", lp.pitchCount >= 0 && lp.outsRecorded >= 0 && lp.runsAllowed >= 0 && lp.earnedRuns >= 0)
            assertEquals("失点 Live vs Utils pid=$pid seed=$seed", lp.runsAllowed, up.runsAllowed)
            assertEquals("自責 Live vs Utils pid=$pid seed=$seed", lp.earnedRuns, up.earnedRuns)
            assertEquals("アウト Live vs Utils pid=$pid seed=$seed", lp.outsRecorded, up.outsRecorded)
            assertEquals("投球数 Live vs Utils pid=$pid seed=$seed", lp.pitchCount, up.totalPitches)
            assertEquals("S数 Live vs Utils pid=$pid seed=$seed", lp.strikes, up.strikes)
            assertEquals("B数 Live vs Utils pid=$pid seed=$seed", lp.balls, up.balls)
            if (isHomePitcher) {
                val sp = snap.pitchers.firstOrNull { it.playerId == pid }
                assertEquals("失点 Live vs Stats pid=$pid seed=$seed", lp.runsAllowed, sp?.runsAllowed ?: 0)
                assertEquals("自責 Live vs Stats pid=$pid seed=$seed", lp.earnedRuns, sp?.earnedRuns ?: 0)
                assertEquals("アウト Live vs Stats pid=$pid seed=$seed", lp.outsRecorded, sp?.outsRecorded ?: 0)
                assertEquals("投球数 Live vs Stats pid=$pid seed=$seed", lp.pitchCount, sp?.pitchCount ?: 0)
                assertEquals("S数 Live vs Stats pid=$pid seed=$seed", lp.strikes, sp?.strikePitches ?: 0)
                assertEquals("安打 Live vs Stats pid=$pid seed=$seed", lp.hitsAllowed, sp?.hitsAllowed ?: 0)
                assertEquals("三振 Live vs Stats pid=$pid seed=$seed", lp.strikeouts, sp?.strikeouts ?: 0)
            }
        }
    }

    private fun advanceAll(
        bases: Array<Long?>,
        steps: Int,
        batterId: Long,
        mvs: MutableList<RunnerMovement>,
        scoredByError: Boolean = false
    ): Int {
        var runs = 0
        for (b in 3 downTo 1) {
            val r = bases[b] ?: continue
            bases[b] = null
            val dest = b + steps
            if (dest >= 4) {
                runs++
                mvs.add(RunnerMovement(r, b, 4, false, scoredByError = scoredByError))
            } else {
                bases[dest] = r
                mvs.add(RunnerMovement(r, b, dest, false))
            }
        }
        if (steps >= 4) {
            runs++
            mvs.add(RunnerMovement(batterId, 0, 4, false, scoredByError = scoredByError))
        } else {
            bases[steps] = batterId
            mvs.add(RunnerMovement(batterId, 0, steps, false))
        }
        return runs
    }

    private fun advanceForce(
        bases: Array<Long?>,
        batterId: Long,
        mvs: MutableList<RunnerMovement>
    ): Int {
        var runs = 0
        if (bases[1] != null) {
            if (bases[2] != null) {
                if (bases[3] != null) {
                    val r3 = bases[3] ?: return 0
                    bases[3] = null
                    runs++
                    mvs.add(RunnerMovement(r3, 3, 4, false))
                }
                val r2 = bases[2] ?: return runs
                bases[2] = null
                bases[3] = r2
                mvs.add(RunnerMovement(r2, 2, 3, false))
            }
            val r1 = bases[1] ?: return runs
            bases[1] = null
            bases[2] = r1
            mvs.add(RunnerMovement(r1, 1, 2, false))
        }
        bases[1] = batterId
        mvs.add(RunnerMovement(batterId, 0, 1, false))
        return runs
    }

    private fun bits(bases: Array<Long?>): String =
        "${if (bases[1] != null) "1" else "0"}${if (bases[2] != null) "1" else "0"}${if (bases[3] != null) "1" else "0"}"
}
