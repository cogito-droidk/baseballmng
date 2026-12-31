package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.MercyRuleCondition
import com.example.baseballscoresheet.data.MercyRuleState
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TournamentRuleLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Tier 2-A: 学童・特殊ルール＆エッジケースの4経路完全一致 差分ファズテスト。
 *
 * 以下の特殊条件をシードごとにランダムに組み合わせた模擬試合（表裏両方）を生成し、
 * GameStateReducer / StatsCalculator / ScoreStatsUtils / ScoreSheetModelBuilder の
 * 4経路完全一致および不変条件を検証する。
 */
class YouthSpecialRulesDifferentialFuzzTest {

    private companion object {
        const val SEED_START = 1
        const val SEED_END = 300
        const val VISITOR_TEAM_ID = 2L
        const val HOME_TEAM_ID = 1L
        const val VISITOR_GUEST_BATTER_ID = -1001L
        const val VISITOR_GUEST_PITCHER_ID = -1002L
        const val HOME_GUEST_BATTER_ID = -2001L
        const val HOME_GUEST_PITCHER_ID = -2002L

        val LINEUP_SIZES = listOf(7, 8, 9, 10, 12)
        val FIELD_POSITIONS = listOf(
            "ピッチャー", "キャッチャー", "ファースト", "セカンド",
            "サード", "ショート", "レフト", "センター", "ライト"
        )
    }

    private data class TeamRoster(
        val team: Team,
        val regularPlayers: List<Player>,
        val guestBatter: Player,
        val guestPitcher: Player,
        val defenseOnlyStarter: Player?,
        val defenseOnlyRelief: Player?,
        val lineups: List<GameLineup>,
        val battingOrderIds: MutableList<Long>,
        var activePitcherId: Long,
        var usedRelief: Boolean = false
    ) {
        val allPlayers: List<Player>
            get() = buildList {
                addAll(regularPlayers)
                add(guestBatter)
                add(guestPitcher)
                defenseOnlyStarter?.let { add(it) }
                defenseOnlyRelief?.let { add(it) }
            }
    }

    private data class HalfInningState(
        var outs: Int = 0,
        var r1: Long? = null,
        var r2: Long? = null,
        var r3: Long? = null
    ) {
        fun statusString(): String = buildString {
            append(if (r1 != null) '1' else '0')
            append(if (r2 != null) '1' else '0')
            append(if (r3 != null) '1' else '0')
        }

        fun assertNoDuplicateRunners(context: String) {
            val active = listOfNotNull(r1, r2, r3)
            assertEquals("$context: duplicate runner on bases: $active", active.size, active.toSet().size)
        }
    }

    @Test
    fun fuzzYouthSpecialRules_fourWayExactMatch() {
        for (seed in SEED_START..SEED_END) {
            val ctx = "seed=$seed"
            runSingleGame(seed, ctx)
        }
    }

    private fun runSingleGame(seed: Int, ctx: String) {
        val rng = Random(seed)
        val myTeamIsHome = rng.nextBoolean()
        val maxInnings = rng.nextInt(4, 7) // 4..6回（延長TBも発生しやすい）
        val mercyRules = if (rng.nextBoolean()) {
            listOf(
                MercyRuleCondition(inning = (maxInnings - 2).coerceAtLeast(3), runDiff = 7),
                MercyRuleCondition(inning = (maxInnings - 1).coerceAtLeast(4), runDiff = 5)
            )
        } else {
            emptyList()
        }

        val visitorTeam = Team(
            id = VISITOR_TEAM_ID,
            name = "ビジター",
            abbreviation = "ビ",
            isMyTeam = !myTeamIsHome
        )
        val homeTeam = Team(
            id = HOME_TEAM_ID,
            name = "ホーム",
            abbreviation = "ホ",
            isMyTeam = myTeamIsHome
        )
        val game = Game(
            id = 5000L + seed,
            date = "2026-07-01",
            homeTeamId = homeTeam.id,
            visitorTeamId = visitorTeam.id,
            location = "テスト球場",
            memo = "Tier2A fuzz $ctx",
            isFinished = true,
            maxInnings = maxInnings
        )

        val visitorSize = LINEUP_SIZES[rng.nextInt(LINEUP_SIZES.size)]
        val homeSize = LINEUP_SIZES[rng.nextInt(LINEUP_SIZES.size)]
        val visitorRoster = buildRoster(
            gameId = game.id,
            team = visitorTeam,
            idOffset = 1000L,
            orderSize = visitorSize,
            useDefenseOnlyPitcher = rng.nextBoolean(),
            useGuestBatter = rng.nextBoolean(),
            guestBatterId = VISITOR_GUEST_BATTER_ID,
            guestPitcherId = VISITOR_GUEST_PITCHER_ID,
            rng = rng
        )
        val homeRoster = buildRoster(
            gameId = game.id,
            team = homeTeam,
            idOffset = 2000L,
            orderSize = homeSize,
            useDefenseOnlyPitcher = rng.nextBoolean(),
            useGuestBatter = rng.nextBoolean(),
            guestBatterId = HOME_GUEST_BATTER_ID,
            guestPitcherId = HOME_GUEST_PITCHER_ID,
            rng = rng
        )

        val allLineups = visitorRoster.lineups + homeRoster.lineups
        val allPlayers = visitorRoster.allPlayers + homeRoster.allPlayers
        val records = mutableListOf<PitchRecord>()
        var nextId = 1L
        var visitorScore = 0
        var homeScore = 0
        var visitorBatterIdx = 0
        var homeBatterIdx = 0
        var gameEndedByMercy = false

        val batAroundInning = rng.nextInt(1, maxInnings)
        val batAroundIsTop = rng.nextBoolean()
        val tbPreset1 = if (rng.nextBoolean()) {
            TieBreakerPreset.NO_OUT_FIRST_SECOND
        } else {
            TieBreakerPreset.ONE_OUT_BASES_LOADED
        }
        val tbPreset2 = if (rng.nextBoolean()) {
            TieBreakerPreset.NO_OUT_FIRST_SECOND
        } else {
            TieBreakerPreset.ONE_OUT_BASES_LOADED
        }
        val totalInningsToPlay = maxInnings + 2 // 2イニング連続タイブレークを必ず検証

        fun nextRecordId(): Long = nextId++

        for (inning in 1..totalInningsToPlay) {
            if (gameEndedByMercy) break
            val isTbInning = inning > maxInnings
            val tbPreset = if (inning == maxInnings + 1) tbPreset1 else tbPreset2

            for (isTop in listOf(true, false)) {
                val offense = if (isTop) visitorRoster else homeRoster
                val defense = if (isTop) homeRoster else visitorRoster
                val halfCtx = "$ctx inn=$inning ${if (isTop) "T" else "B"}"
                val state = HalfInningState()
                val orderSize = offense.battingOrderIds.size
                val isTargetBatAround = !isTbInning && inning == batAroundInning && isTop == batAroundIsTop

                var batterIdx = if (isTop) visitorBatterIdx else homeBatterIdx
                var halfRuns = 0

                // タイブレーク走者配置（2イニング連続）
                if (isTbInning) {
                    val activeOrder = offense.lineups.filter { it.battingOrder > 0 }.sortedBy { it.battingOrder }
                    val movements = TieBreakerGuideLogic.buildRunnerMovements(
                        preset = tbPreset,
                        activeOrder = activeOrder,
                        currentBatterIndex = batterIdx % orderSize
                    ).map { mv ->
                        // 打順に負IDゲストが含まれている場合は playerId を同期
                        val mappedId = offense.battingOrderIds.getOrNull(
                            activeOrder.indexOfFirst { it.playerId == mv.playerId }.coerceAtLeast(0)
                        ) ?: mv.playerId
                        mv.copy(playerId = mappedId)
                    }
                    val tbBatterId = offense.battingOrderIds[batterIdx % orderSize]
                    val tbRecord = TieBreakerGuideLogic.buildTieBreakerPitchRecord(
                        id = nextRecordId(),
                        gameId = game.id,
                        inning = inning,
                        isTop = isTop,
                        batterId = tbBatterId,
                        pitcherId = defense.activePitcherId,
                        battingOrderNumber = (batterIdx % orderSize) + 1,
                        preset = tbPreset,
                        movements = movements
                    )
                    records.add(tbRecord)
                    movements.forEach { mv ->
                        when (mv.toBase) {
                            1 -> state.r1 = mv.playerId
                            2 -> state.r2 = mv.playerId
                            3 -> state.r3 = mv.playerId
                        }
                    }
                    state.outs = tbPreset.initialOuts
                    state.assertNoDuplicateRunners("$halfCtx after TB")
                }

                // 守備側の負IDゲストリリーフ or 守備のみリリーフへの途中交代
                if (!defense.usedRelief && (inning == 2 || isTbInning) && rng.nextInt(100) < 70) {
                    val newPitcher = if (rng.nextBoolean() && defense.defenseOnlyRelief != null) {
                        defense.defenseOnlyRelief.id
                    } else {
                        defense.guestPitcher.id
                    }
                    val oldPitcher = defense.activePitcherId
                    if (newPitcher != oldPitcher) {
                        records.add(
                            PitchRecord(
                                id = nextRecordId(),
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = offense.battingOrderIds[batterIdx % orderSize],
                                pitcherId = oldPitcher,
                                pitchNumberInAtBat = 0,
                                pitchResult = "選手交代",
                                playResultDetail = "投手交代",
                                outsBefore = state.outs,
                                runnerStatusBefore = state.statusString(),
                                runnerStatusAfter = state.statusString(),
                                eventType = PitchRecord.EVENT_SUBSTITUTION,
                                isPitchCounted = false,
                                subNewPlayerId = newPitcher,
                                memo = if (defense.defenseOnlyRelief?.id == newPitcher) "守備のみ投手交代" else "ゲスト投手交代"
                            )
                        )
                        defense.activePitcherId = newPitcher
                        defense.usedRelief = true
                    }
                }

                // イニング内の打席ループ
                var paInHalf = 0
                val maxPa = if (isTargetBatAround) 14 else 9
                var forcedFoulDropDone = false
                var forcedDtsDone = false
                var forcedHeAdvDone = false
                var forcedTwoOutErrDone = false
                var forcedPitcherChangeMidInning = false

                while (state.outs < 3 && paInHalf < maxPa) {
                    val orderPos = (batterIdx % orderSize) + 1
                    val batterId = offense.battingOrderIds[batterIdx % orderSize]
                    val beforeStatus = state.statusString()
                    val currentPitcherId = defense.activePitcherId

                    // 打者一巡2打席目途中の走塁イベント（盗塁 or 暴投）
                    if (isTargetBatAround && paInHalf == orderSize && (state.r1 != null || state.r2 != null)) {
                        val runnerId = state.r2 ?: state.r1
                        val fromB = if (state.r2 != null) 2 else 1
                        if (runnerId != null && (fromB == 1 && state.r2 == null || fromB == 2 && state.r3 == null)) {
                            val toB = fromB + 1
                            val isSteal = rng.nextBoolean()
                            records.add(
                                PitchRecord(
                                    id = nextRecordId(),
                                    gameId = game.id,
                                    inning = inning,
                                    isTop = isTop,
                                    batterId = batterId,
                                    pitcherId = currentPitcherId,
                                    pitchNumberInAtBat = 1,
                                    pitchResult = "走塁イベント",
                                    playResultType = "その他",
                                    playResultDetail = if (isSteal) "盗塁" else "暴投",
                                    outsBefore = state.outs,
                                    runnerStatusBefore = beforeStatus,
                                    runnerStatusAfter = updateBases(state, listOf(RunnerMovement(runnerId, fromB, toB, cause = if (isSteal) "S" else "WP"))).statusString(),
                                    eventType = PitchRecord.EVENT_RUNNER,
                                    battingOrder = orderPos,
                                    isPitchCounted = true,
                                    runnerMovements = listOf(RunnerMovement(runnerId, fromB, toB, cause = if (isSteal) "S" else "WP"))
                                )
                            )
                            applyMoveToState(state, listOf(RunnerMovement(runnerId, fromB, toB, cause = if (isSteal) "S" else "WP")))
                            state.assertNoDuplicateRunners("$halfCtx mid-bat-around runner event")
                        }
                    }

                    // 責任走者を残したイニング途中投手交代
                    if (!forcedPitcherChangeMidInning && !defense.usedRelief &&
                        (state.r1 != null || state.r2 != null || state.r3 != null) &&
                        paInHalf >= 1 && rng.nextInt(100) < 40
                    ) {
                        val newPitcher = if (defense.defenseOnlyRelief != null && rng.nextBoolean()) {
                            defense.defenseOnlyRelief.id
                        } else {
                            defense.guestPitcher.id
                        }
                        if (newPitcher != defense.activePitcherId) {
                            records.add(
                                PitchRecord(
                                    id = nextRecordId(),
                                    gameId = game.id,
                                    inning = inning,
                                    isTop = isTop,
                                    batterId = batterId,
                                    pitcherId = defense.activePitcherId,
                                    pitchNumberInAtBat = 0,
                                    pitchResult = "選手交代",
                                    playResultDetail = "投手交代",
                                    outsBefore = state.outs,
                                    runnerStatusBefore = state.statusString(),
                                    runnerStatusAfter = state.statusString(),
                                    eventType = PitchRecord.EVENT_SUBSTITUTION,
                                    isPitchCounted = false,
                                    subNewPlayerId = newPitcher
                                )
                            )
                            defense.activePitcherId = newPitcher
                            defense.usedRelief = true
                            forcedPitcherChangeMidInning = true
                        }
                    }

                    val pitcherForAtBat = defense.activePitcherId

                    // OBR 9.16 エッジケース: ファウル落球エラー -> 続く打席でアウトまたは安打
                    if (!forcedFoulDropDone && rng.nextInt(100) < 18) {
                        forcedFoulDropDone = true
                        records.add(
                            PitchRecord(
                                id = nextRecordId(),
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = pitcherForAtBat,
                                pitchNumberInAtBat = 1,
                                pitchResult = "ファウル",
                                playResultType = "エラー",
                                playResultDetail = "ファウル落球エラー",
                                errorFielder = 3,
                                outsBefore = state.outs,
                                runnerStatusBefore = state.statusString(),
                                runnerStatusAfter = state.statusString(),
                                eventType = PitchRecord.EVENT_RUNNER,
                                battingOrder = orderPos,
                                isPitchCounted = true
                            )
                        )
                        val surviveHit = rng.nextBoolean()
                        val rec = if (surviveHit) {
                            buildHitRecord(
                                nextId = ::nextRecordId,
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = pitcherForAtBat,
                                orderPos = orderPos,
                                state = state,
                                detail = "単打",
                                pitchNumber = 2,
                                fielder = 8,
                                addThrowError = false
                            )
                        } else {
                            buildOutRecord(
                                nextId = ::nextRecordId,
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = pitcherForAtBat,
                                orderPos = orderPos,
                                state = state,
                                detail = "ゴロ",
                                pitchNumber = 2,
                                fielder = 6
                            )
                        }
                        records.add(rec)
                        halfRuns += rec.runsScored
                        applyMoveToState(state, rec.runnerMovements)
                        state.outs += PlayClassification.computeOutsRecorded(rec)
                        batterIdx++
                        paInHalf++
                        state.assertNoDuplicateRunners("$halfCtx after foul drop")
                        continue
                    }

                    // OBR 9.16 エッジケース: 振り逃げ(セーフ) 暴投由来(自責対象) / 捕逸由来(非自責)
                    if (!forcedDtsDone && state.r1 == null && rng.nextInt(100) < 16) {
                        forcedDtsDone = true
                        val isPassedBall = rng.nextBoolean()
                        val cause = if (isPassedBall) "K+PB" else "K+WP"
                        val memo = if (isPassedBall) "振り逃げ(捕逸)" else "振り逃げ(暴投)"
                        records.add(
                            PitchRecord(
                                id = nextRecordId(),
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = pitcherForAtBat,
                                pitchNumberInAtBat = 1,
                                pitchResult = "ストライク",
                                outsBefore = state.outs,
                                runnerStatusBefore = state.statusString(),
                                runnerStatusAfter = state.statusString(),
                                eventType = PitchRecord.EVENT_PITCH,
                                battingOrder = orderPos,
                                isPitchCounted = true
                            )
                        )
                        records.add(
                            PitchRecord(
                                id = nextRecordId(),
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = pitcherForAtBat,
                                pitchNumberInAtBat = 2,
                                pitchResult = "ストライク",
                                outsBefore = state.outs,
                                runnerStatusBefore = state.statusString(),
                                runnerStatusAfter = state.statusString(),
                                eventType = PitchRecord.EVENT_PITCH,
                                battingOrder = orderPos,
                                isPitchCounted = true
                            )
                        )
                        val moves = mutableListOf<RunnerMovement>()
                        var scored = 0
                        state.r3?.let {
                            moves.add(RunnerMovement(it, 3, 4, cause = if (isPassedBall) "PB" else "WP"))
                            scored++
                        }
                        state.r2?.let {
                            moves.add(RunnerMovement(it, 2, 3, cause = if (isPassedBall) "PB" else "WP"))
                        }
                        moves.add(RunnerMovement(batterId, 0, 1, cause = cause))
                        val afterState = updateBases(state, moves)
                        val rec = PitchRecord(
                            id = nextRecordId(),
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            batterId = batterId,
                            pitcherId = pitcherForAtBat,
                            pitchNumberInAtBat = 3,
                            pitchResult = "ストライク",
                            playResultType = "その他",
                            playResultDetail = "振り逃げ(セーフ)",
                            outsBefore = state.outs,
                            outsRecorded = 0,
                            rbi = 0,
                            runsScored = scored,
                            runnerStatusBefore = state.statusString(),
                            runnerStatusAfter = afterState.statusString(),
                            eventType = PitchRecord.EVENT_PITCH,
                            battingOrder = orderPos,
                            isPitchCounted = true,
                            runnerMovements = moves,
                            memo = memo
                        )
                        records.add(rec)
                        halfRuns += scored
                        applyMoveToState(state, moves)
                        batterIdx++
                        paInHalf++
                        state.assertNoDuplicateRunners("$halfCtx after DTS")
                        continue
                    }

                    // OBR 9.16 エッジケース: 2アウトからの打者エラー出塁 -> 後続連打・本塁打
                    if (!forcedTwoOutErrDone && state.outs == 2 && rng.nextInt(100) < 35) {
                        forcedTwoOutErrDone = true
                        val errRec = buildBatterErrorRecord(
                            nextId = ::nextRecordId,
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            batterId = batterId,
                            pitcherId = pitcherForAtBat,
                            orderPos = orderPos,
                            state = state
                        )
                        records.add(errRec)
                        halfRuns += errRec.runsScored
                        applyMoveToState(state, errRec.runnerMovements)
                        batterIdx++
                        paInHalf++
                        state.assertNoDuplicateRunners("$halfCtx after 2-out error")
                        continue
                    }

                    // OBR 9.16 エッジケース: 安打＋送球エラー進塁 (H+E)
                    if (!forcedHeAdvDone && state.r1 != null && rng.nextInt(100) < 25) {
                        forcedHeAdvDone = true
                        val heRec = buildHitRecord(
                            nextId = ::nextRecordId,
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            batterId = batterId,
                            pitcherId = pitcherForAtBat,
                            orderPos = orderPos,
                            state = state,
                            detail = "単打",
                            pitchNumber = 1,
                            fielder = 8,
                            addThrowError = true
                        )
                        records.add(heRec)
                        halfRuns += heRec.runsScored
                        applyMoveToState(state, heRec.runnerMovements)
                        batterIdx++
                        paInHalf++
                        state.assertNoDuplicateRunners("$halfCtx after H+E")
                        continue
                    }

                    // 打者一巡対象イニングでは最初の10打席はアウトになりにくくして確実に一巡させる
                    val roll = if (isTargetBatAround && paInHalf < 10) {
                        rng.nextInt(55)
                    } else {
                        rng.nextInt(100)
                    }

                    val rec: PitchRecord = when {
                        roll < 20 -> buildHitRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, "単打", 1, rng.nextInt(7, 10), false)
                        roll < 30 -> buildHitRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, "二塁打", 1, rng.nextInt(7, 10), false)
                        roll < 36 -> buildHitRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, "三塁打", 1, rng.nextInt(7, 10), false)
                        roll < 42 -> buildHitRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, "本塁打", 1, 8, false)
                        roll < 52 -> buildWalkRecords(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, records)
                        roll < 58 && state.outs < 2 && state.r3 != null -> {
                            // 犠飛（H+E後の非自責生還判定もここで踏まれる）
                            buildSacFlyRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state)
                        }
                        roll < 64 && state.outs < 2 && state.r1 != null -> {
                            buildSacBuntRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state)
                        }
                        roll < 74 -> buildStrikeoutRecords(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, records, rng.nextBoolean())
                        roll < 82 -> buildBatterErrorRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state)
                        else -> buildOutRecord(::nextRecordId, game.id, inning, isTop, batterId, pitcherForAtBat, orderPos, state, if (rng.nextBoolean()) "ゴロ" else "フライ", 1, rng.nextInt(3, 10))
                    }

                    records.add(rec)
                    halfRuns += rec.runsScored
                    applyMoveToState(state, rec.runnerMovements)
                    state.outs += PlayClassification.computeOutsRecorded(rec)
                    batterIdx++
                    paInHalf++
                    assertTrue("$halfCtx outs must be 0..3 but was ${state.outs}", state.outs in 0..3)
                    state.assertNoDuplicateRunners(halfCtx)

                    // サヨナラコールド即時判定（裏の攻撃中）
                    if (!isTop && inning < maxInnings && mercyRules.isNotEmpty()) {
                        val eval = TournamentRuleLogic.evaluateMercyRule(
                            inning = inning,
                            isTop = false,
                            outs = state.outs,
                            visitorScore = visitorScore,
                            homeScore = homeScore + halfRuns,
                            myTeamIsHome = myTeamIsHome,
                            maxInnings = maxInnings,
                            mercyRules = mercyRules
                        )
                        if (eval?.state == MercyRuleState.CALLED) {
                            gameEndedByMercy = true
                            break
                        }
                    }
                }

                if (isTop) {
                    visitorScore += halfRuns
                    visitorBatterIdx = batterIdx
                } else {
                    homeScore += halfRuns
                    homeBatterIdx = batterIdx
                }

                // 3アウトまたは打席上限到達でチェンジ
                records.add(
                    PitchRecord(
                        id = nextRecordId(),
                        gameId = game.id,
                        inning = inning,
                        isTop = isTop,
                        batterId = offense.battingOrderIds[batterIdx % orderSize],
                        pitcherId = defense.activePitcherId,
                        pitchNumberInAtBat = 0,
                        pitchResult = "チェンジ",
                        outsBefore = state.outs,
                        runnerStatusBefore = state.statusString(),
                        runnerStatusAfter = "000",
                        eventType = PitchRecord.EVENT_INNING_CHANGE,
                        isPitchCounted = false
                    )
                )

                // 表終了時コールド判定
                if (isTop && inning < maxInnings && mercyRules.isNotEmpty()) {
                    val eval = TournamentRuleLogic.evaluateMercyRule(
                        inning = inning,
                        isTop = true,
                        outs = 3,
                        visitorScore = visitorScore,
                        homeScore = homeScore,
                        myTeamIsHome = myTeamIsHome,
                        maxInnings = maxInnings,
                        mercyRules = mercyRules
                    )
                    if (eval?.state == MercyRuleState.CALLED) {
                        gameEndedByMercy = true
                        break
                    }
                }
            }
        }

        // ===== 4経路完全一致＆不変条件アサーション =====
        val liveState = GameStateReducer.reduceGameState(game, allLineups, records)
        val snapshot = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val calcBatters = snapshot.batters.associateBy { it.playerId }
        val calcPitchers = snapshot.pitchers.associateBy { it.playerId }

        val topSheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = allLineups, allPlayers = allPlayers, pitchRecords = records
        )
        val botSheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = false, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = allLineups, allPlayers = allPlayers, pitchRecords = records
        )

        // 1. チーム得点・イニング別得点・安打・四死球・三振・打点・盗塁・残塁・失策
        assertEquals("$ctx visitor total runs", visitorScore, liveState.visitorTotalRuns)
        assertEquals("$ctx home total runs", homeScore, liveState.homeTotalRuns)
        assertEquals("$ctx sheet visitor runs", liveState.visitorTotalRuns, topSheet.visitorTeamStats.runs)
        assertEquals("$ctx sheet home runs", liveState.homeTotalRuns, botSheet.homeTeamStats.runs)
        assertEquals("$ctx sheet visitor inningScores", liveState.visitorInningScores, topSheet.visitorInningScores)
        assertEquals("$ctx sheet home inningScores", liveState.homeInningScores, botSheet.homeInningScores)
        assertEquals("$ctx sheet visitor hits", liveState.visitorTeamStats.hits, topSheet.visitorTeamStats.hits)
        assertEquals("$ctx sheet home hits", liveState.homeTeamStats.hits, botSheet.homeTeamStats.hits)
        assertEquals("$ctx sheet visitor walks", liveState.visitorTeamStats.walks, topSheet.visitorTeamStats.walks)
        assertEquals("$ctx sheet home walks", liveState.homeTeamStats.walks, botSheet.homeTeamStats.walks)
        assertEquals("$ctx sheet visitor strikeouts", liveState.visitorTeamStats.strikeouts, topSheet.visitorTeamStats.strikeouts)
        assertEquals("$ctx sheet home strikeouts", liveState.homeTeamStats.strikeouts, botSheet.homeTeamStats.strikeouts)
        assertEquals("$ctx sheet visitor rbi", liveState.visitorTeamStats.rbi, topSheet.visitorTeamStats.rbi)
        assertEquals("$ctx sheet home rbi", liveState.homeTeamStats.rbi, botSheet.homeTeamStats.rbi)
        assertEquals("$ctx sheet visitor stolenBases", liveState.visitorTeamStats.stolenBases, topSheet.visitorTeamStats.stolenBases)
        assertEquals("$ctx sheet home stolenBases", liveState.homeTeamStats.stolenBases, botSheet.homeTeamStats.stolenBases)
        assertEquals("$ctx sheet visitor leftOnBase", liveState.visitorTeamStats.leftOnBase, topSheet.visitorTeamStats.leftOnBase)
        assertEquals("$ctx sheet home leftOnBase", liveState.homeTeamStats.leftOnBase, botSheet.homeTeamStats.leftOnBase)
        assertEquals("$ctx sheet visitor errors", liveState.visitorTeamStats.errors, topSheet.visitorTeamStats.errors)
        assertEquals("$ctx sheet home errors", liveState.homeTeamStats.errors, botSheet.homeTeamStats.errors)

        val myTeamBox = if (myTeamIsHome) liveState.homeTeamStats else liveState.visitorTeamStats
        val myBatting = snapshot.teamBatting
        assertEquals("$ctx myTeam AB (Reducer vs Calc)", myTeamBox.atBats, myBatting.ab)
        assertEquals("$ctx myTeam H (Reducer vs Calc)", myTeamBox.hits, myBatting.hits)
        assertEquals("$ctx myTeam BB+HBP (Reducer vs Calc)", myTeamBox.walks, myBatting.bbAndHbp)
        assertEquals("$ctx myTeam K (Reducer vs Calc)", myTeamBox.strikeouts, myBatting.strikeouts)
        assertEquals("$ctx myTeam R (Reducer vs Calc)", myTeamBox.runs, myBatting.runs)
        assertEquals("$ctx myTeam RBI (Reducer vs Calc)", myTeamBox.rbi, myBatting.rbi)
        assertEquals("$ctx myTeam SB (Reducer vs Calc)", myTeamBox.stolenBases, myBatting.stolenBases)

        // 2. 打者別（登録選手は4経路、負IDゲストは Reducer vs ScoreStatsUtils）
        val myRoster = if (myTeamIsHome) homeRoster else visitorRoster
        val myAttackIsTop = !myTeamIsHome
        for (pid in myRoster.battingOrderIds.distinct()) {
            val rB = liveState.batterStatsMap[pid]
            val uB = ScoreStatsUtils.calculateBatterStats(records, batterId = pid, isTop = myAttackIsTop)
            assertEquals("$ctx batter $pid PA (Reducer vs Utils)", rB?.plateAppearances ?: 0, uB.pa)
            assertEquals("$ctx batter $pid AB (Reducer vs Utils)", rB?.atBats ?: 0, uB.ab)
            assertEquals("$ctx batter $pid H (Reducer vs Utils)", rB?.hits ?: 0, uB.hits)
            assertEquals("$ctx batter $pid BB+HBP (Reducer vs Utils)", (rB?.walks ?: 0) + (rB?.hbp ?: 0), uB.walks)
            assertEquals("$ctx batter $pid K (Reducer vs Utils)", rB?.strikeouts ?: 0, uB.strikeouts)
            assertEquals("$ctx batter $pid RBI (Reducer vs Utils)", rB?.rbi ?: 0, uB.rbi)
            if (pid > 0L) {
                val cB = calcBatters[pid]
                assertEquals("$ctx batter $pid PA (Reducer vs Calc)", rB?.plateAppearances ?: 0, cB?.pa ?: 0)
                assertEquals("$ctx batter $pid AB (Reducer vs Calc)", rB?.atBats ?: 0, cB?.ab ?: 0)
                assertEquals("$ctx batter $pid H (Reducer vs Calc)", rB?.hits ?: 0, cB?.hits ?: 0)
                assertEquals("$ctx batter $pid BB+HBP (Reducer vs Calc)", (rB?.walks ?: 0) + (rB?.hbp ?: 0), cB?.bbAndHbp ?: 0)
                assertEquals("$ctx batter $pid K (Reducer vs Calc)", rB?.strikeouts ?: 0, cB?.strikeouts ?: 0)
                assertEquals("$ctx batter $pid RBI (Reducer vs Calc)", rB?.rbi ?: 0, cB?.rbi ?: 0)
                assertEquals("$ctx batter $pid R (Reducer vs Calc)", rB?.runs ?: 0, cB?.runs ?: 0)
                assertEquals("$ctx batter $pid SB (Reducer vs Calc)", rB?.stolenBases ?: 0, cB?.stolenBases ?: 0)
            }
        }

        // 3. 投手別（先発・リリーフ・守備のみ・負IDゲスト投手）
        val oppAttackIsTop = myTeamIsHome
        val allPitcherIds = records.map { it.pitcherId }.filter { it != 0L && it != -1L }.distinct()
        val myPitcherIds = allPitcherIds.filter { pid ->
            myRoster.allPlayers.any { it.id == pid }
        }
        for (pid in allPitcherIds) {
            val isMyPitcher = pid in myPitcherIds
            val attackTopForPitcher = if (isMyPitcher) oppAttackIsTop else !oppAttackIsTop
            val rP = liveState.pitcherStatsMap[pid] ?: PitcherGameStats(pid)
            val uP = ScoreStatsUtils.calculatePitcherStats(records, pitcherId = pid, isTop = attackTopForPitcher)

            // 負値禁止 & 0 <= ER <= RA
            assertTrue("$ctx pitcher $pid pitchCount >= 0", rP.pitchCount >= 0)
            assertTrue("$ctx pitcher $pid outsRecorded >= 0", rP.outsRecorded >= 0)
            assertTrue("$ctx pitcher $pid runsAllowed >= 0", rP.runsAllowed >= 0)
            assertTrue("$ctx pitcher $pid earnedRuns in 0..runsAllowed", rP.earnedRuns in 0..rP.runsAllowed)

            assertEquals("$ctx pitcher $pid pitchCount (Reducer vs Utils)", rP.pitchCount, uP.totalPitches)
            assertEquals("$ctx pitcher $pid strikes (Reducer vs Utils)", rP.strikes, uP.strikes)
            assertEquals("$ctx pitcher $pid balls (Reducer vs Utils)", rP.balls, uP.balls)
            assertEquals("$ctx pitcher $pid outs (Reducer vs Utils)", rP.outsRecorded, uP.outsRecorded)
            assertEquals("$ctx pitcher $pid runsAllowed (Reducer vs Utils)", rP.runsAllowed, uP.runsAllowed)
            assertEquals("$ctx pitcher $pid earnedRuns (Reducer vs Utils)", rP.earnedRuns, uP.earnedRuns)

            if (isMyPitcher && pid > 0L) {
                val cP = calcPitchers[pid]
                assertEquals("$ctx pitcher $pid pitchCount (Reducer vs Calc)", rP.pitchCount, cP?.pitchCount ?: 0)
                assertEquals("$ctx pitcher $pid strikes (Reducer vs Calc)", rP.strikes, cP?.strikePitches ?: 0)
                assertEquals("$ctx pitcher $pid outs (Reducer vs Calc)", rP.outsRecorded, cP?.outsRecorded ?: 0)
                assertEquals("$ctx pitcher $pid runsAllowed (Reducer vs Calc)", rP.runsAllowed, cP?.runsAllowed ?: 0)
                assertEquals("$ctx pitcher $pid earnedRuns (Reducer vs Calc)", rP.earnedRuns, cP?.earnedRuns ?: 0)
            }
        }

        // 4. 不変条件: outs in 0..2, スコアシート列数妥当性
        assertTrue("$ctx liveState.outs must be in 0..2", liveState.outs in 0..2)
        assertTrue("$ctx topSheet maxColumn >= 1", topSheet.maxColumn >= 1)
        assertTrue("$ctx botSheet maxColumn >= 1", botSheet.maxColumn >= 1)
        assertFalse("$ctx topSheet rows non-empty", topSheet.rows.isEmpty())
        assertFalse("$ctx botSheet rows non-empty", botSheet.rows.isEmpty())
        assertTrue("$ctx topSheet inningColumnStats non-empty", topSheet.inningColumnStats.isNotEmpty())
        assertTrue("$ctx botSheet inningColumnStats non-empty", botSheet.inningColumnStats.isNotEmpty())
    }

    private fun buildRoster(
        gameId: Long,
        team: Team,
        idOffset: Long,
        orderSize: Int,
        useDefenseOnlyPitcher: Boolean,
        useGuestBatter: Boolean,
        guestBatterId: Long,
        guestPitcherId: Long,
        rng: Random
    ): TeamRoster {
        val regulars = (1..orderSize).map { i ->
            Player(
                id = idOffset + i,
                teamId = team.id,
                name = "${team.abbreviation}選手$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }
        val guestBatter = Player(
            id = guestBatterId,
            teamId = team.id,
            name = "${team.abbreviation}助打",
            kana = "",
            defaultUniformNumber = 0,
            throwBat = "右投右打",
            isTemporary = true
        )
        val guestPitcher = Player(
            id = guestPitcherId,
            teamId = team.id,
            name = "${team.abbreviation}助投",
            kana = "",
            defaultUniformNumber = 0,
            throwBat = "右投右打",
            isTemporary = true
        )
        val defOnlyStarter = if (useDefenseOnlyPitcher) {
            Player(
                id = idOffset + 50L,
                teamId = team.id,
                name = "${team.abbreviation}守投1",
                kana = "",
                defaultUniformNumber = 18,
                throwBat = "右投右打"
            )
        } else null
        val defOnlyRelief = if (useDefenseOnlyPitcher) {
            Player(
                id = idOffset + 51L,
                teamId = team.id,
                name = "${team.abbreviation}守投2",
                kana = "",
                defaultUniformNumber = 19,
                throwBat = "左投左打"
            )
        } else null

        val lineups = mutableListOf<GameLineup>()
        val orderIds = mutableListOf<Long>()
        val guestSlot = if (useGuestBatter) rng.nextInt(orderSize) else -1
        regulars.forEachIndexed { idx, p ->
            val pid = if (idx == guestSlot) guestBatter.id else p.id
            val pos = when {
                idx < 9 -> if (useDefenseOnlyPitcher && idx == 0) "DH" else FIELD_POSITIONS[idx]
                else -> "DH"
            }
            lineups.add(
                GameLineup(
                    gameId = gameId,
                    playerId = pid,
                    teamId = team.id,
                    battingOrder = idx + 1,
                    position = pos,
                    isStarter = true,
                    isDefenseOnly = false
                )
            )
            orderIds.add(pid)
        }
        if (defOnlyStarter != null) {
            lineups.add(
                GameLineup(
                    gameId = gameId,
                    playerId = defOnlyStarter.id,
                    teamId = team.id,
                    battingOrder = 0,
                    position = "ピッチャー",
                    isStarter = true,
                    isDefenseOnly = true
                )
            )
        }
        val activePitcher = defOnlyStarter?.id ?: regulars[0].id
        return TeamRoster(
            team = team,
            regularPlayers = regulars,
            guestBatter = guestBatter,
            guestPitcher = guestPitcher,
            defenseOnlyStarter = defOnlyStarter,
            defenseOnlyRelief = defOnlyRelief,
            lineups = lineups,
            battingOrderIds = orderIds,
            activePitcherId = activePitcher
        )
    }

    private fun buildHitRecord(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState,
        detail: String,
        pitchNumber: Int,
        fielder: Int,
        addThrowError: Boolean
    ): PitchRecord {
        val advance = when (detail) {
            "単打" -> 1
            "二塁打" -> 2
            "三塁打" -> 3
            "本塁打" -> 4
            else -> 1
        }
        val moves = mutableListOf<RunnerMovement>()
        var scored = 0
        var rbi = 0
        var thirdOccupied = false
        listOf(3 to state.r3, 2 to state.r2, 1 to state.r1).forEach { (fromB, rid) ->
            if (rid != null) {
                val baseTo = (fromB + advance).coerceAtMost(4)
                val extraErr = addThrowError && fromB == 1 && baseTo == 2 && !thirdOccupied
                val toB = if (extraErr) 3 else baseTo
                if (toB == 3) thirdOccupied = true
                val cause = if (extraErr) "H+E" else detail
                moves.add(RunnerMovement(rid, fromB, toB, cause = cause, scoredByError = false))
                if (toB == 4) {
                    scored++
                    rbi++
                }
            }
        }
        val batterTo = advance.coerceAtMost(4)
        moves.add(RunnerMovement(batterId, 0, batterTo, cause = detail))
        if (batterTo == 4) {
            scored++
            rbi++
        }
        val after = updateBases(state, moves)
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = pitchNumber,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = detail,
            fielderInvolved = fielder,
            outsBefore = state.outs,
            outsRecorded = 0,
            rbi = rbi,
            runsScored = scored,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = after.statusString(),
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = moves,
            errorFielder = if (addThrowError && moves.any { it.cause == "H+E" }) 8 else null
        )
    }

    private fun buildWalkRecords(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState,
        records: MutableList<PitchRecord>
    ): PitchRecord {
        for (p in 1..3) {
            records.add(
                PitchRecord(
                    id = nextId(),
                    gameId = gameId,
                    inning = inning,
                    isTop = isTop,
                    batterId = batterId,
                    pitcherId = pitcherId,
                    pitchNumberInAtBat = p,
                    pitchResult = "ボール",
                    outsBefore = state.outs,
                    runnerStatusBefore = state.statusString(),
                    runnerStatusAfter = state.statusString(),
                    eventType = PitchRecord.EVENT_PITCH,
                    battingOrder = orderPos,
                    isPitchCounted = true
                )
            )
        }
        val moves = mutableListOf<RunnerMovement>()
        var scored = 0
        var rbi = 0
        val force2 = state.r1 != null
        val force3 = force2 && state.r2 != null
        if (force3 && state.r3 != null) {
            moves.add(RunnerMovement(state.r3 ?: 0L, 3, 4, cause = "B"))
            scored++
            rbi++
        }
        if (force2 && state.r2 != null) {
            moves.add(RunnerMovement(state.r2 ?: 0L, 2, 3, cause = "B"))
        }
        if (state.r1 != null) {
            moves.add(RunnerMovement(state.r1 ?: 0L, 1, 2, cause = "B"))
        }
        moves.add(RunnerMovement(batterId, 0, 1, cause = "B"))
        val after = updateBases(state, moves)
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 4,
            pitchResult = "ボール",
            playResultType = "四死球",
            playResultDetail = "四球",
            outsBefore = state.outs,
            outsRecorded = 0,
            rbi = rbi,
            runsScored = scored,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = after.statusString(),
            eventType = PitchRecord.EVENT_PITCH,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = moves
        )
    }

    private fun buildStrikeoutRecords(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState,
        records: MutableList<PitchRecord>,
        swinging: Boolean
    ): PitchRecord {
        for (p in 1..2) {
            records.add(
                PitchRecord(
                    id = nextId(),
                    gameId = gameId,
                    inning = inning,
                    isTop = isTop,
                    batterId = batterId,
                    pitcherId = pitcherId,
                    pitchNumberInAtBat = p,
                    pitchResult = "ストライク",
                    outsBefore = state.outs,
                    runnerStatusBefore = state.statusString(),
                    runnerStatusAfter = state.statusString(),
                    eventType = PitchRecord.EVENT_PITCH,
                    battingOrder = orderPos,
                    isPitchCounted = true
                )
            )
        }
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 3,
            pitchResult = "ストライク",
            playResultType = "アウト",
            playResultDetail = if (swinging) "空振り三振" else "見逃し三振",
            outsBefore = state.outs,
            outsRecorded = 1,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = state.statusString(),
            eventType = PitchRecord.EVENT_PITCH,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = listOf(RunnerMovement(batterId, 0, 0, isOut = true, outCount = state.outs + 1, cause = "K"))
        )
    }

    private fun buildSacFlyRecord(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState
    ): PitchRecord {
        val r3Id = state.r3
        val moves = mutableListOf<RunnerMovement>()
        if (r3Id != null) {
            moves.add(RunnerMovement(r3Id, 3, 4, cause = "犠飛"))
        }
        moves.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = state.outs + 1, cause = "犠飛"))
        val after = updateBases(state, moves)
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "犠飛",
            fielderInvolved = 8,
            outsBefore = state.outs,
            outsRecorded = 1,
            rbi = if (r3Id != null) 1 else 0,
            runsScored = if (r3Id != null) 1 else 0,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = after.statusString(),
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = moves
        )
    }

    private fun buildSacBuntRecord(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState
    ): PitchRecord {
        val moves = mutableListOf<RunnerMovement>()
        var scored = 0
        listOf(3 to state.r3, 2 to state.r2, 1 to state.r1).forEach { (fromB, rid) ->
            if (rid != null) {
                val toB = (fromB + 1).coerceAtMost(4)
                moves.add(RunnerMovement(rid, fromB, toB, cause = "犠打"))
                if (toB == 4) scored++
            }
        }
        moves.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = state.outs + 1, cause = "犠打"))
        val after = updateBases(state, moves)
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "犠打",
            fielderInvolved = 1,
            outsBefore = state.outs,
            outsRecorded = 1,
            rbi = scored,
            runsScored = scored,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = after.statusString(),
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = moves
        )
    }

    private fun buildBatterErrorRecord(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState
    ): PitchRecord {
        val moves = mutableListOf<RunnerMovement>()
        var scored = 0
        listOf(3 to state.r3, 2 to state.r2, 1 to state.r1).forEach { (fromB, rid) ->
            if (rid != null) {
                val toB = (fromB + 1).coerceAtMost(4)
                moves.add(RunnerMovement(rid, fromB, toB, cause = "E", scoredByError = true))
                if (toB == 4) scored++
            }
        }
        moves.add(RunnerMovement(batterId, 0, 1, cause = "E", scoredByError = true))
        val after = updateBases(state, moves)
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "エラー",
            playResultDetail = "エラー",
            fielderInvolved = 6,
            errorFielder = 6,
            outsBefore = state.outs,
            outsRecorded = 0,
            rbi = 0,
            runsScored = scored,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = after.statusString(),
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = moves,
            isEarnedRun = false
        )
    }

    private fun buildOutRecord(
        nextId: () -> Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        batterId: Long,
        pitcherId: Long,
        orderPos: Int,
        state: HalfInningState,
        detail: String,
        pitchNumber: Int,
        fielder: Int
    ): PitchRecord {
        return PitchRecord(
            id = nextId(),
            gameId = gameId,
            inning = inning,
            isTop = isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = pitchNumber,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = detail,
            fielderInvolved = fielder,
            outsBefore = state.outs,
            outsRecorded = 1,
            runnerStatusBefore = state.statusString(),
            runnerStatusAfter = state.statusString(),
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = orderPos,
            isPitchCounted = true,
            runnerMovements = listOf(RunnerMovement(batterId, 0, 0, isOut = true, outCount = state.outs + 1, cause = detail))
        )
    }

    private fun updateBases(state: HalfInningState, moves: List<RunnerMovement>): HalfInningState {
        val copy = state.copy()
        applyMoveToState(copy, moves)
        return copy
    }

    private fun applyMoveToState(state: HalfInningState, moves: List<RunnerMovement>) {
        var n1 = state.r1
        var n2 = state.r2
        var n3 = state.r3
        for (mv in moves) {
            when (mv.fromBase) {
                1 -> if (n1 == mv.playerId) n1 = null
                2 -> if (n2 == mv.playerId) n2 = null
                3 -> if (n3 == mv.playerId) n3 = null
            }
        }
        for (mv in moves) {
            if (!mv.isOut && mv.toBase in 1..3) {
                when (mv.toBase) {
                    1 -> n1 = mv.playerId
                    2 -> n2 = mv.playerId
                    3 -> n3 = mv.playerId
                }
            }
        }
        state.r1 = n1
        state.r2 = n2
        state.r3 = n3
    }
}
