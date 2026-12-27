package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * シード固定のランダム試合シミュレーター（100試合分）で、
 * GameStateReducer / ScoreStatsUtils / StatsCalculator の3者一致および野球の保存則を網羅的に検証するテスト。
 */
class RandomizedGameConsistencyTest {

    companion object {
        private const val SEED = 20261220L
        private const val BASE_GAME_COUNT = 150
    }

    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    private data class SimulatedGame(
        val gameIndex: Int,
        val game: Game,
        val visitorTeam: Team,
        val homeTeam: Team,
        val visitorPlayers: List<Player>,
        val homePlayers: List<Player>,
        val lineups: List<GameLineup>,
        val records: List<PitchRecord>,
        val myIsHome: Boolean
    )

    @Test
    fun hundredRandomizedGames_preserveThreeWayConsistencyAndBaseballInvariants() {
        val fuzzScale = (System.getProperty("fuzzScale")?.toIntOrNull() ?: 1).coerceIn(1, 10)
        val gameCount = BASE_GAME_COUNT * fuzzScale
        val rng = Random(SEED)
        var totalRecordsSimulated = 0
        var sawExtraInnings = false
        var sawTiebreak = false
        var sawDoubleError = false
        var sawOverCount = false
        var sawLottery = false

        for (gameIndex in 0 until gameCount) {
            val sim = simulateGame(rng, gameIndex)
            totalRecordsSimulated += sim.records.size
            if ((sim.records.maxOfOrNull { it.inning } ?: 0) >= 8) sawExtraInnings = true
            if (sim.records.any { it.playResultDetail == "タイブレーク配置" }) sawTiebreak = true
            if (sim.records.any { it.errorFielder != null && it.secondaryErrorFielder != null }) sawDoubleError = true
            if (sim.records.any { it.isOverCountContinue }) sawOverCount = true
            if (sim.game.endReason in setOf("抽選勝ち", "抽選負け")) sawLottery = true
            assertGameConsistencyAndInvariants(sim)
        }

        assertTrue("${gameCount}試合で十分なレコード数が生成されていること", totalRecordsSimulated > 3000 * fuzzScale)
        assertTrue("延長8回以上の試合が含まれること", sawExtraInnings)
        assertTrue("タイブレークが含まれること", sawTiebreak)
        assertTrue("1プレー2失策(secondaryErrorFielder)が含まれること", sawDoubleError)
        assertTrue("超過カウント(isOverCountContinue)が含まれること", sawOverCount)
        assertTrue("抽選決着試合が含まれること", sawLottery)
    }

    private fun simulateGame(rng: Random, gameIndex: Int): SimulatedGame {
        val myIsHome = rng.nextBoolean()
        val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = !myIsHome)
        val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = myIsHome)

        val visitorPlayers = (1..11).map { i ->
            Player(
                id = 1000L + gameIndex * 100L + i,
                teamId = visitorTeam.id,
                name = "先攻$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }
        val homePlayers = (1..11).map { i ->
            Player(
                id = 2000L + gameIndex * 100L + i,
                teamId = homeTeam.id,
                name = "後攻$i",
                kana = "",
                defaultUniformNumber = i,
                throwBat = "右投右打"
            )
        }

        val game = Game(
            id = 10000L + gameIndex,
            date = "2026-08-${(gameIndex % 28 + 1).toString().padStart(2, '0')}",
            homeTeamId = homeTeam.id,
            visitorTeamId = visitorTeam.id,
            location = "市民球場",
            memo = "ランダム検証#$gameIndex",
            isFinished = true
        )

        val lineups = visitorPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, visitorTeam.id, idx + 1, positions[idx], isStarter = true)
        } + homePlayers.take(9).mapIndexed { idx, p ->
            GameLineup(game.id, p.id, homeTeam.id, idx + 1, positions[idx], isStarter = true)
        }

        val visitorOrder = visitorPlayers.take(9).map { it.id }.toLongArray()
        val homeOrder = homePlayers.take(9).map { it.id }.toLongArray()
        var visitorOrderIdx = 0
        var homeOrderIdx = 0

        var visitorPitcher = visitorPlayers[0].id
        var homePitcher = homePlayers[0].id
        var visitorPitcherSwitched = false
        var homePitcherSwitched = false
        var visitorPinchRunnerUsed = false
        var homePinchRunnerUsed = false
        val visitorSubPitcher = visitorPlayers[9].id
        val homeSubPitcher = homePlayers[9].id
        val visitorPinchRunner = visitorPlayers[10].id
        val homePinchRunner = homePlayers[10].id

        val records = mutableListOf<PitchRecord>()
        var nextId = 1L
        val isExtraInningsGame = gameIndex % 5 == 0
        val totalInnings = if (isExtraInningsGame) rng.nextInt(7, 14) else rng.nextInt(3, 7) // 延長7..13回 or 通常3..6回
        val isLotteryGame = gameIndex % 15 == 0
        val isOverCountGame = gameIndex % 10 == 0
        var injectedOverCount = false

        fun bits(r1: Long?, r2: Long?, r3: Long?): String =
            "${if (r1 != null) 1 else 0}${if (r2 != null) 1 else 0}${if (r3 != null) 1 else 0}"

        for (inning in 1..totalInnings) {
            for (isTop in listOf(true, false)) {
                val offenseOrder = if (isTop) visitorOrder else homeOrder
                var outs = 0
                var r1: Long? = null
                var r2: Long? = null
                var r3: Long? = null
                var halfInningEndedByManualChange = false
                var battersInInning = 0

                // タイブレーク（延長8回以降、無死1・2塁スタート）
                if (isExtraInningsGame && inning >= 8) {
                    val orderIdx = if (isTop) visitorOrderIdx else homeOrderIdx
                    val tbR1 = offenseOrder[(orderIdx + 8) % 9]
                    val tbR2 = offenseOrder[(orderIdx + 7) % 9]
                    r1 = tbR1
                    r2 = tbR2
                    records.add(
                        PitchRecord(
                            id = nextId++,
                            gameId = game.id,
                            inning = inning,
                            isTop = isTop,
                            batterId = tbR1,
                            pitcherId = if (isTop) homePitcher else visitorPitcher,
                            pitchNumberInAtBat = 0,
                            pitchResult = "走塁イベント",
                            playResultType = "その他",
                            playResultDetail = "タイブレーク配置",
                            outsBefore = 0,
                            outsRecorded = 0,
                            runnerStatusBefore = "000",
                            runnerStatusAfter = "110",
                            eventType = PitchRecord.EVENT_RUNNER,
                            battingOrder = orderIdx + 1,
                            runnerMovements = listOf(
                                RunnerMovement(tbR2, 0, 2, cause = "TB"),
                                RunnerMovement(tbR1, 0, 1, cause = "TB")
                            ),
                            isPitchCounted = false
                        )
                    )
                }

                while (outs < 3 && !halfInningEndedByManualChange && battersInInning < 15) {
                    battersInInning++
                    val orderIdx = if (isTop) visitorOrderIdx else homeOrderIdx
                    val orderNum = orderIdx + 1
                    val batterId = offenseOrder[orderIdx]
                    var currentPitcher = if (isTop) homePitcher else visitorPitcher

                    var balls = 0
                    var strikes = 0
                    var pitchNum = 0
                    var atBatFinished = false

                    while (!atBatFinished && outs < 3) {
                        val beforeBits = bits(r1, r2, r3)

                        if (isOverCountGame && !injectedOverCount) {
                            injectedOverCount = true
                            repeat(4) { idx ->
                                pitchNum++
                                records.add(
                                    PitchRecord(
                                        id = nextId++,
                                        gameId = game.id,
                                        inning = inning,
                                        isTop = isTop,
                                        batterId = batterId,
                                        pitcherId = currentPitcher,
                                        pitchNumberInAtBat = pitchNum,
                                        pitchResult = "ボール",
                                        outsBefore = outs,
                                        runnerStatusBefore = beforeBits,
                                        runnerStatusAfter = beforeBits,
                                        eventType = PitchRecord.EVENT_PITCH,
                                        battingOrder = orderNum,
                                        isPitchCounted = true,
                                        isOverCountContinue = idx == 3
                                    )
                                )
                            }
                            balls = 3
                            continue
                        }

                        // 打席途中の選手交代（投手交代 or 代走）
                        val subRoll = rng.nextInt(100)
                        if (subRoll < 4) {
                            val canSwitchPitcher = if (isTop) !homePitcherSwitched else !visitorPitcherSwitched
                            if (canSwitchPitcher && inning >= 2) {
                                val newPitcher = if (isTop) homeSubPitcher else visitorSubPitcher
                                if (isTop) {
                                    homePitcher = newPitcher
                                    homePitcherSwitched = true
                                } else {
                                    visitorPitcher = newPitcher
                                    visitorPitcherSwitched = true
                                }
                                currentPitcher = newPitcher
                                records.add(
                                    PitchRecord(
                                        id = nextId++,
                                        gameId = game.id,
                                        inning = inning,
                                        isTop = isTop,
                                        batterId = batterId,
                                        pitcherId = currentPitcher,
                                        pitchNumberInAtBat = 0,
                                        pitchResult = "選手交代",
                                        playResultType = "その他",
                                        playResultDetail = "投手交代",
                                        outsBefore = outs,
                                        runnerStatusBefore = beforeBits,
                                        runnerStatusAfter = beforeBits,
                                        eventType = PitchRecord.EVENT_SUBSTITUTION,
                                        battingOrder = orderNum,
                                        isPitchCounted = false
                                    )
                                )
                                continue
                            }
                        } else if (subRoll < 8 && (r1 != null || r2 != null || r3 != null)) {
                            val canPinchRun = if (isTop) !visitorPinchRunnerUsed else !homePinchRunnerUsed
                            if (canPinchRun) {
                                val subRunnerId = if (isTop) visitorPinchRunner else homePinchRunner
                                val targetBase = when {
                                    r2 != null -> 2
                                    r1 != null -> 1
                                    else -> 3
                                }
                                val oldRunnerId = when (targetBase) {
                                    1 -> r1
                                    2 -> r2
                                    else -> r3
                                }
                                if (oldRunnerId != null && oldRunnerId != subRunnerId) {
                                    when (targetBase) {
                                        1 -> r1 = subRunnerId
                                        2 -> r2 = subRunnerId
                                        3 -> r3 = subRunnerId
                                    }
                                    val idxInOrder = offenseOrder.indexOf(oldRunnerId)
                                    if (idxInOrder >= 0) offenseOrder[idxInOrder] = subRunnerId
                                    if (isTop) visitorPinchRunnerUsed = true else homePinchRunnerUsed = true
                                    records.add(
                                        PitchRecord(
                                            id = nextId++,
                                            gameId = game.id,
                                            inning = inning,
                                            isTop = isTop,
                                            batterId = batterId,
                                            pitcherId = currentPitcher,
                                            pitchNumberInAtBat = 0,
                                            pitchResult = "選手交代",
                                            playResultType = "その他",
                                            playResultDetail = "代走",
                                            outsBefore = outs,
                                            runnerStatusBefore = beforeBits,
                                            runnerStatusAfter = beforeBits,
                                            eventType = PitchRecord.EVENT_SUBSTITUTION,
                                            battingOrder = orderNum,
                                            isPitchCounted = false,
                                            subBase = targetBase,
                                            subNewPlayerId = subRunnerId
                                        )
                                    )
                                    continue
                                }
                            }
                        }

                        // 牽制球（走者あり時）
                        if ((r1 != null || r2 != null || r3 != null) && rng.nextInt(100) < 6) {
                            records.add(
                                PitchRecord(
                                    id = nextId++,
                                    gameId = game.id,
                                    inning = inning,
                                    isTop = isTop,
                                    batterId = batterId,
                                    pitcherId = currentPitcher,
                                    pitchNumberInAtBat = 0,
                                    pitchResult = "牽制",
                                    playResultType = "その他",
                                    playResultDetail = "牽制",
                                    outsBefore = outs,
                                    runnerStatusBefore = beforeBits,
                                    runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_RUNNER,
                                    battingOrder = orderNum,
                                    isPitchCounted = false
                                )
                            )
                            continue
                        }

                        // 走塁イベント（走者あり時）
                        if ((r1 != null || r2 != null || r3 != null) && rng.nextInt(100) < 18) {
                            val runnerAction = rng.nextInt(9)
                            val useAccompanyingPitch = rng.nextBoolean() && (balls < 3 || strikes < 2)
                            var accompanyingPitchAdded = false
                            if (useAccompanyingPitch && runnerAction !in listOf(5, 7, 8)) { // ボーク・牽制死・離塁アウト以外で随伴投球あり
                                val pitchKind = when {
                                    balls < 3 && strikes < 2 -> if (rng.nextBoolean()) "ボール" else "ストライク"
                                    balls < 3 -> "ボール"
                                    else -> "ストライク"
                                }
                                pitchNum++
                                if (pitchKind == "ボール") balls++ else strikes++
                                accompanyingPitchAdded = true
                                records.add(
                                    PitchRecord(
                                        id = nextId++,
                                        gameId = game.id,
                                        inning = inning,
                                        isTop = isTop,
                                        batterId = batterId,
                                        pitcherId = currentPitcher,
                                        pitchNumberInAtBat = pitchNum,
                                        pitchResult = pitchKind,
                                        outsBefore = outs,
                                        runnerStatusBefore = beforeBits,
                                        runnerStatusAfter = beforeBits,
                                        eventType = PitchRecord.EVENT_PITCH,
                                        battingOrder = orderNum,
                                        isPitchCounted = true
                                    )
                                )
                            }

                            val movements = mutableListOf<RunnerMovement>()
                            var runs = 0
                            var newOuts = 0
                            var detail = "盗塁"
                            var playType = "その他"
                            var errorFielder: Int? = null
                            var isEarned = true
                            var countDirectly = false

                            when (runnerAction) {
                                0 -> { // 盗塁
                                    detail = "盗塁"
                                    when {
                                        r2 != null && r3 == null -> {
                                            movements.add(RunnerMovement(r2, 2, 3, cause = "S"))
                                            r3 = r2; r2 = null
                                        }
                                        r1 != null && r2 == null -> {
                                            movements.add(RunnerMovement(r1, 1, 2, cause = "S"))
                                            r2 = r1; r1 = null
                                        }
                                        r3 != null -> {
                                            movements.add(RunnerMovement(r3, 3, 4, cause = "S"))
                                            r3 = null; runs = 1
                                        }
                                    }
                                }
                                1 -> { // 重盗
                                    detail = "重盗"
                                    when {
                                        r1 != null && r2 != null && r3 == null -> {
                                            movements.add(RunnerMovement(r2, 2, 3, cause = "S"))
                                            movements.add(RunnerMovement(r1, 1, 2, cause = "S"))
                                            r3 = r2; r2 = r1; r1 = null
                                        }
                                        r1 != null && r3 != null && r2 == null -> {
                                            movements.add(RunnerMovement(r3, 3, 4, cause = "S"))
                                            movements.add(RunnerMovement(r1, 1, 2, cause = "S"))
                                            r3 = null; r2 = r1; r1 = null; runs = 1
                                        }
                                        r1 != null && r2 == null -> {
                                            detail = "盗塁"
                                            movements.add(RunnerMovement(r1, 1, 2, cause = "S"))
                                            r2 = r1; r1 = null
                                        }
                                    }
                                }
                                2 -> { // 盗塁+送球エラー
                                    detail = "盗塁+送球エラー"
                                    errorFielder = 2
                                    isEarned = false
                                    when {
                                        r1 != null && r2 == null && r3 == null -> {
                                            movements.add(RunnerMovement(r1, 1, 3, cause = "S+E2"))
                                            r3 = r1; r1 = null
                                        }
                                        r2 != null && r3 == null -> {
                                            movements.add(RunnerMovement(r2, 2, 4, cause = "S+E2", scoredByError = true))
                                            r2 = null; runs = 1
                                        }
                                    }
                                }
                                3 -> { // 暴投
                                    detail = "暴投"
                                    countDirectly = !accompanyingPitchAdded && rng.nextBoolean()
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "WP")); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 3, cause = "WP")); r3 = r2; r2 = null }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "WP")); r2 = r1; r1 = null }
                                }
                                4 -> { // 捕逸
                                    detail = "捕逸"
                                    isEarned = false
                                    countDirectly = !accompanyingPitchAdded && rng.nextBoolean()
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "PB", scoredByError = true)); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 3, cause = "PB")); r3 = r2; r2 = null }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "PB")); r2 = r1; r1 = null }
                                }
                                5 -> { // ボーク
                                    detail = "ボーク"
                                    if (r3 != null) { movements.add(RunnerMovement(r3, 3, 4, cause = "BK")); r3 = null; runs++ }
                                    if (r2 != null) { movements.add(RunnerMovement(r2, 2, 3, cause = "BK")); r3 = r2; r2 = null }
                                    if (r1 != null) { movements.add(RunnerMovement(r1, 1, 2, cause = "BK")); r2 = r1; r1 = null }
                                }
                                6 -> { // 盗塁死
                                    detail = "盗塁死"
                                    playType = "アウト"
                                    newOuts = 1
                                    when {
                                        r1 != null -> { movements.add(RunnerMovement(r1, 1, 0, isOut = true, outCount = outs + 1, cause = "CS")); r1 = null }
                                        r2 != null -> { movements.add(RunnerMovement(r2, 2, 0, isOut = true, outCount = outs + 1, cause = "CS")); r2 = null }
                                        r3 != null -> { movements.add(RunnerMovement(r3, 3, 0, isOut = true, outCount = outs + 1, cause = "CS")); r3 = null }
                                    }
                                }
                                7 -> { // 牽制死
                                    detail = "牽制死"
                                    playType = "アウト"
                                    newOuts = 1
                                    when {
                                        r1 != null -> { movements.add(RunnerMovement(r1, 1, 0, isOut = true, outCount = outs + 1, cause = "PO")); r1 = null }
                                        r2 != null -> { movements.add(RunnerMovement(r2, 2, 0, isOut = true, outCount = outs + 1, cause = "PO")); r2 = null }
                                        r3 != null -> { movements.add(RunnerMovement(r3, 3, 0, isOut = true, outCount = outs + 1, cause = "PO")); r3 = null }
                                    }
                                }
                                else -> { // 離塁アウト
                                    detail = "離塁アウト"
                                    playType = "アウト"
                                    newOuts = 1
                                    when {
                                        r1 != null -> { movements.add(RunnerMovement(r1, 1, 0, isOut = true, outCount = outs + 1, cause = "AP")); r1 = null }
                                        r2 != null -> { movements.add(RunnerMovement(r2, 2, 0, isOut = true, outCount = outs + 1, cause = "AP")); r2 = null }
                                        r3 != null -> { movements.add(RunnerMovement(r3, 3, 0, isOut = true, outCount = outs + 1, cause = "AP")); r3 = null }
                                    }
                                }
                            }

                            if (movements.isNotEmpty()) {
                                val runnerPitchNum = if (countDirectly) ++pitchNum else 0
                                val afterBits = bits(r1, r2, r3)
                                records.add(
                                    PitchRecord(
                                        id = nextId++,
                                        gameId = game.id,
                                        inning = inning,
                                        isTop = isTop,
                                        batterId = movements.first().playerId,
                                        pitcherId = currentPitcher,
                                        pitchNumberInAtBat = runnerPitchNum,
                                        pitchResult = "走塁イベント",
                                        playResultType = playType,
                                        playResultDetail = detail,
                                        fielderInvolved = errorFielder,
                                        outsBefore = outs,
                                        rbi = 0,
                                        runsScored = runs,
                                        runnerStatusBefore = beforeBits,
                                        runnerStatusAfter = afterBits,
                                        eventType = PitchRecord.EVENT_RUNNER,
                                        battingOrder = orderNum,
                                        runnerMovements = movements,
                                        isPitchCounted = countDirectly,
                                        errorFielder = errorFielder,
                                        isEarnedRun = isEarned
                                    )
                                )
                                outs += newOuts
                                continue
                            }
                        }

                        // カウント進行投球（ボール・ストライク・ファウル）か打席確定かを選択
                        val pitchRoll = rng.nextInt(100)
                        if (pitchRoll < 22 && balls < 3) {
                            balls++
                            pitchNum++
                            records.add(
                                PitchRecord(
                                    id = nextId++,
                                    gameId = game.id,
                                    inning = inning,
                                    isTop = isTop,
                                    batterId = batterId,
                                    pitcherId = currentPitcher,
                                    pitchNumberInAtBat = pitchNum,
                                    pitchResult = "ボール",
                                    outsBefore = outs,
                                    runnerStatusBefore = beforeBits,
                                    runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_PITCH,
                                    battingOrder = orderNum,
                                    isPitchCounted = true
                                )
                            )
                            continue
                        } else if (pitchRoll < 44 && strikes < 2) {
                            strikes++
                            pitchNum++
                            records.add(
                                PitchRecord(
                                    id = nextId++,
                                    gameId = game.id,
                                    inning = inning,
                                    isTop = isTop,
                                    batterId = batterId,
                                    pitcherId = currentPitcher,
                                    pitchNumberInAtBat = pitchNum,
                                    pitchResult = "ストライク",
                                    outsBefore = outs,
                                    runnerStatusBefore = beforeBits,
                                    runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_PITCH,
                                    battingOrder = orderNum,
                                    isPitchCounted = true
                                )
                            )
                            continue
                        } else if (pitchRoll < 56) {
                            if (strikes < 2) strikes++
                            pitchNum++
                            records.add(
                                PitchRecord(
                                    id = nextId++,
                                    gameId = game.id,
                                    inning = inning,
                                    isTop = isTop,
                                    batterId = batterId,
                                    pitcherId = currentPitcher,
                                    pitchNumberInAtBat = pitchNum,
                                    pitchResult = "ファウル",
                                    outsBefore = outs,
                                    runnerStatusBefore = beforeBits,
                                    runnerStatusAfter = beforeBits,
                                    eventType = PitchRecord.EVENT_PITCH,
                                    battingOrder = orderNum,
                                    isPitchCounted = true
                                )
                            )
                            continue
                        }

                        // === 打席確定 ===
                        val outcomeRoll = rng.nextInt(100)
                        val movements = mutableListOf<RunnerMovement>()
                        var runs = 0
                        var rbi = 0
                        var newOuts = 0
                        var pitchResultLabel = "インプレイ"
                        var playType: String
                        var playDetail: String
                        var fielder: Int? = null
                        var errorFielder: Int? = null
                        var secondaryErrorFielder: Int? = null
                        var isPitchCounted = true
                        var isEarned = true
                        var eventType = PitchRecord.EVENT_AT_BAT

                        fun forceAdvanceToFirst(cause: String, isErrorScore: Boolean = false) {
                            if (r1 != null && r2 != null && r3 != null) {
                                movements.add(RunnerMovement(r3!!, 3, 4, cause = cause, scoredByError = isErrorScore))
                                runs++
                                r3 = null
                            }
                            if (r1 != null && r2 != null) {
                                movements.add(RunnerMovement(r2!!, 2, 3, cause = cause))
                                r3 = r2; r2 = null
                            }
                            if (r1 != null) {
                                movements.add(RunnerMovement(r1!!, 1, 2, cause = cause))
                                r2 = r1; r1 = null
                            }
                            movements.add(RunnerMovement(batterId, 0, 1, cause = cause))
                            r1 = batterId
                        }

                        when {
                            // 安打 (28%)
                            outcomeRoll < 28 -> {
                                playType = "安打"
                                val hitRoll = rng.nextInt(100)
                                when {
                                    hitRoll < 55 -> {
                                        playDetail = "単打"
                                        fielder = listOf(7, 8, 9, 4, 6).random(rng)
                                        if (r3 != null) { movements.add(RunnerMovement(r3!!, 3, 4, cause = "単打")); r3 = null; runs++ }
                                        if (r2 != null) {
                                            if (rng.nextBoolean()) {
                                                movements.add(RunnerMovement(r2!!, 2, 4, cause = "単打")); r2 = null; runs++
                                            } else {
                                                movements.add(RunnerMovement(r2!!, 2, 3, cause = "単打")); r3 = r2; r2 = null
                                            }
                                        }
                                        if (r1 != null) { movements.add(RunnerMovement(r1!!, 1, 2, cause = "単打")); r2 = r1; r1 = null }
                                        movements.add(RunnerMovement(batterId, 0, 1, cause = "単打"))
                                        r1 = batterId
                                    }
                                    hitRoll < 75 -> {
                                        playDetail = if (rng.nextInt(4) == 0) "エンタイトル二塁打" else "二塁打"
                                        fielder = listOf(7, 8, 9).random(rng)
                                        if (r3 != null) { movements.add(RunnerMovement(r3!!, 3, 4, cause = playDetail)); r3 = null; runs++ }
                                        if (r2 != null) { movements.add(RunnerMovement(r2!!, 2, 4, cause = playDetail)); r2 = null; runs++ }
                                        if (r1 != null) { movements.add(RunnerMovement(r1!!, 1, 3, cause = playDetail)); r3 = r1; r1 = null }
                                        movements.add(RunnerMovement(batterId, 0, 2, cause = playDetail))
                                        r2 = batterId
                                    }
                                    hitRoll < 86 -> {
                                        playDetail = "三塁打"
                                        fielder = listOf(8, 9).random(rng)
                                        if (r3 != null) { movements.add(RunnerMovement(r3!!, 3, 4, cause = "三塁打")); r3 = null; runs++ }
                                        if (r2 != null) { movements.add(RunnerMovement(r2!!, 2, 4, cause = "三塁打")); r2 = null; runs++ }
                                        if (r1 != null) { movements.add(RunnerMovement(r1!!, 1, 4, cause = "三塁打")); r1 = null; runs++ }
                                        movements.add(RunnerMovement(batterId, 0, 3, cause = "三塁打"))
                                        r3 = batterId
                                    }
                                    else -> {
                                        playDetail = if (rng.nextInt(3) == 0) "ランニング本塁打" else "本塁打"
                                        fielder = listOf(7, 8, 9).random(rng)
                                        if (r3 != null) { movements.add(RunnerMovement(r3!!, 3, 4, cause = "HR")); r3 = null; runs++ }
                                        if (r2 != null) { movements.add(RunnerMovement(r2!!, 2, 4, cause = "HR")); r2 = null; runs++ }
                                        if (r1 != null) { movements.add(RunnerMovement(r1!!, 1, 4, cause = "HR")); r1 = null; runs++ }
                                        movements.add(RunnerMovement(batterId, 0, 4, cause = "HR"))
                                        runs++
                                    }
                                }
                                rbi = runs
                            }

                            // 四死球 (16%)
                            outcomeRoll < 44 -> {
                                playType = "四死球"
                                pitchResultLabel = "ボール"
                                when (rng.nextInt(4)) {
                                    0 -> {
                                        playDetail = "四球"
                                        eventType = PitchRecord.EVENT_PITCH
                                    }
                                    1 -> playDetail = "死球"
                                    2 -> playDetail = "敬遠"
                                    else -> {
                                        playDetail = "申告敬遠"
                                        isPitchCounted = false
                                    }
                                }
                                forceAdvanceToFirst(if (playDetail == "死球") "DB" else "B")
                                rbi = runs
                            }

                            // 三振系 (20%)
                            outcomeRoll < 64 -> {
                                pitchResultLabel = "ストライク"
                                when (rng.nextInt(5)) {
                                    0 -> {
                                        playType = "アウト"; playDetail = "空振り三振"; newOuts = 1
                                        eventType = PitchRecord.EVENT_PITCH
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                                    }
                                    1 -> {
                                        playType = "アウト"; playDetail = "見逃し三振"; newOuts = 1
                                        eventType = PitchRecord.EVENT_PITCH
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                                    }
                                    2 -> {
                                        playType = "アウト"; playDetail = "スリーバント失敗"; newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                                    }
                                    3 -> {
                                        playType = "アウト"; playDetail = "振り逃げ(アウト)"; newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                                    }
                                    else -> {
                                        if (r1 == null || outs == 2) {
                                            playType = "その他"; playDetail = "振り逃げ(セーフ)"
                                            forceAdvanceToFirst("K")
                                        } else {
                                            playType = "アウト"; playDetail = "空振り三振"; newOuts = 1
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "K"))
                                        }
                                    }
                                }
                            }

                            // その他打撃 (36%)
                            else -> {
                                when (rng.nextInt(12)) {
                                    0 -> { // ゴロ
                                        playType = "アウト"; playDetail = "ゴロ"; fielder = listOf(1, 3, 4, 5, 6).random(rng); newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "$fielder-3"))
                                    }
                                    1 -> { // フライ
                                        playType = "アウト"; playDetail = "フライ"; fielder = listOf(7, 8, 9, 4, 6).random(rng); newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "$fielder"))
                                    }
                                    2 -> { // ライナー
                                        playType = "アウト"; playDetail = "ライナー"; fielder = listOf(3, 4, 5, 6, 7, 8, 9).random(rng); newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "$fielder"))
                                    }
                                    3 -> { // インフィールドフライ
                                        playType = "アウト"
                                        playDetail = if (outs < 2 && r1 != null && r2 != null) "インフィールドフライ" else "フライ"
                                        fielder = 6; newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "IF"))
                                    }
                                    4 -> { // 併殺打
                                        if (outs <= 1 && r1 != null) {
                                            playType = "アウト"; playDetail = "併殺打"; fielder = 6; newOuts = 2
                                            movements.add(RunnerMovement(r1!!, 1, 0, isOut = true, outCount = outs + 1, cause = "6-4"))
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 2, cause = "4-3"))
                                            r1 = null
                                        } else {
                                            playType = "アウト"; playDetail = "ゴロ"; fielder = 6; newOuts = 1
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "6-3"))
                                        }
                                    }
                                    5 -> { // エラー（確率で1プレー2失策）
                                        playType = "エラー"; playDetail = "エラー"
                                        fielder = listOf(4, 5, 6, 3).random(rng)
                                        errorFielder = fielder
                                        if (rng.nextInt(100) < 35) {
                                            secondaryErrorFielder = listOf(2, 3, 4, 8).random(rng)
                                        }
                                        isEarned = false
                                        if (r3 != null) { movements.add(RunnerMovement(r3!!, 3, 4, cause = "E$fielder", scoredByError = true)); r3 = null; runs++ }
                                        if (r2 != null) { movements.add(RunnerMovement(r2!!, 2, 3, cause = "E$fielder")); r3 = r2; r2 = null }
                                        if (r1 != null) { movements.add(RunnerMovement(r1!!, 1, 2, cause = "E$fielder")); r2 = r1; r1 = null }
                                        movements.add(RunnerMovement(batterId, 0, 1, cause = "E$fielder"))
                                        r1 = batterId
                                    }
                                    6 -> { // 野選
                                        if (r1 != null) {
                                            playType = "野選"; playDetail = "野選"; fielder = 5; newOuts = 1
                                            movements.add(RunnerMovement(r1!!, 1, 0, isOut = true, outCount = outs + 1, cause = "FC"))
                                            movements.add(RunnerMovement(batterId, 0, 1, cause = "FC"))
                                            r1 = batterId
                                        } else {
                                            playType = "アウト"; playDetail = "ゴロ"; fielder = 5; newOuts = 1
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "5-3"))
                                        }
                                    }
                                    7 -> { // 犠打
                                        if (outs < 2 && (r1 != null || r2 != null) && r3 == null) {
                                            playType = "アウト"; playDetail = "犠打"; fielder = 1; newOuts = 1
                                            if (r2 != null) { movements.add(RunnerMovement(r2!!, 2, 3, cause = "犠打")); r3 = r2; r2 = null }
                                            if (r1 != null) { movements.add(RunnerMovement(r1!!, 1, 2, cause = "犠打")); r2 = r1; r1 = null }
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "犠打"))
                                        } else {
                                            playType = "アウト"; playDetail = "ゴロ"; fielder = 1; newOuts = 1
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "1-3"))
                                        }
                                    }
                                    8 -> { // 犠飛
                                        if (outs < 2 && r3 != null) {
                                            playType = "アウト"; playDetail = "犠飛"; fielder = 8; newOuts = 1
                                            movements.add(RunnerMovement(r3!!, 3, 4, cause = "犠飛"))
                                            r3 = null; runs = 1; rbi = 1
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "犠飛"))
                                        } else {
                                            playType = "アウト"; playDetail = "フライ"; fielder = 8; newOuts = 1
                                            movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "8"))
                                        }
                                    }
                                    9 -> { // 打撃妨害
                                        playType = "その他"; playDetail = "打撃妨害"
                                        fielder = 2; errorFielder = 2; isEarned = false
                                        forceAdvanceToFirst("E2", isErrorScore = true)
                                    }
                                    10 -> { // 走塁妨害
                                        playType = "その他"; playDetail = "走塁妨害"
                                        forceAdvanceToFirst("OB")
                                    }
                                    else -> { // 守備妨害
                                        playType = "アウト"; playDetail = "守備妨害"; newOuts = 1
                                        movements.add(RunnerMovement(batterId, 0, 0, isOut = true, outCount = outs + 1, cause = "INT"))
                                    }
                                }
                            }
                        }

                        if (isPitchCounted) pitchNum++
                        val afterBits = bits(r1, r2, r3)
                        records.add(
                            PitchRecord(
                                id = nextId++,
                                gameId = game.id,
                                inning = inning,
                                isTop = isTop,
                                batterId = batterId,
                                pitcherId = currentPitcher,
                                pitchNumberInAtBat = if (isPitchCounted) pitchNum else 0,
                                pitchResult = pitchResultLabel,
                                playResultType = playType,
                                playResultDetail = playDetail,
                                fielderInvolved = fielder,
                                outsBefore = outs,
                                rbi = rbi,
                                runsScored = runs,
                                runnerStatusBefore = beforeBits,
                                runnerStatusAfter = afterBits,
                                eventType = eventType,
                                battingOrder = orderNum,
                                runnerMovements = movements,
                                isPitchCounted = isPitchCounted,
                                errorFielder = errorFielder,
                                secondaryErrorFielder = secondaryErrorFielder,
                                isEarnedRun = isEarned
                            )
                        )
                        outs += newOuts
                        atBatFinished = true
                    }

                    // 打席が完了した場合のみ打順を進める
                    if (atBatFinished) {
                        if (isTop) visitorOrderIdx = (visitorOrderIdx + 1) % 9
                        else homeOrderIdx = (homeOrderIdx + 1) % 9
                    }

                    // 稀に手動チェンジ（5点チェンジ等の特別ルール想定）
                    if (outs < 3 && battersInInning >= 6 && rng.nextInt(100) < 5) {
                        halfInningEndedByManualChange = true
                    }
                }

                // イニング交代イベント（手動チェンジ時、または確率で3アウト後にも記録）
                if (halfInningEndedByManualChange || rng.nextInt(100) < 25) {
                    val nextIsTop = !isTop
                    val nextInning = if (isTop) inning else inning + 1
                    records.add(
                        PitchRecord(
                            id = nextId++,
                            gameId = game.id,
                            inning = nextInning,
                            isTop = nextIsTop,
                            batterId = -1L,
                            pitcherId = if (isTop) homePitcher else visitorPitcher,
                            pitchNumberInAtBat = 0,
                            pitchResult = "チェンジ",
                            playResultType = "その他",
                            playResultDetail = "攻守交代",
                            outsBefore = outs,
                            runnerStatusBefore = "000",
                            runnerStatusAfter = "000",
                            eventType = PitchRecord.EVENT_INNING_CHANGE,
                            isPitchCounted = false
                        )
                    )
                }
            }
        }

        val finalGame = if (isLotteryGame) {
            game.copy(endReason = if (gameIndex % 2 == 0) "抽選勝ち" else "抽選負け")
        } else {
            game
        }

        return SimulatedGame(
            gameIndex = gameIndex,
            game = finalGame,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            visitorPlayers = visitorPlayers,
            homePlayers = homePlayers,
            lineups = lineups,
            records = records,
            myIsHome = myIsHome
        )
    }

    private fun assertGameConsistencyAndInvariants(sim: SimulatedGame) {
        val ctx = "[seed=$SEED, gameIndex=${sim.gameIndex}, myIsHome=${sim.myIsHome}]"
        val allPlayers = sim.visitorPlayers + sim.homePlayers

        // 1. GameStateReducer.reduceGameState & buildScoreSheetModel が例外を投げない
        val live = GameStateReducer.reduceGameState(sim.game, sim.lineups, sim.records)
        val sheetTop = GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = sim.game,
            visitorTeam = sim.visitorTeam,
            homeTeam = sim.homeTeam,
            lineups = sim.lineups,
            allPlayers = allPlayers,
            pitchRecords = sim.records
        )
        val sheetBottom = GameStateReducer.buildScoreSheetModel(
            isTop = false,
            game = sim.game,
            visitorTeam = sim.visitorTeam,
            homeTeam = sim.homeTeam,
            lineups = sim.lineups,
            allPlayers = allPlayers,
            pitchRecords = sim.records
        )

        // 2. StatsCalculator（自チーム対象）
        val snapshot = StatsCalculator.calculate(
            teams = listOf(sim.homeTeam, sim.visitorTeam),
            players = allPlayers,
            games = listOf(sim.game),
            pitchRecords = sim.records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val calcBatters = snapshot.batters.associateBy { it.playerId }
        val calcPitchers = snapshot.pitchers.associateBy { it.playerId }

        val myPlayers = if (sim.myIsHome) sim.homePlayers else sim.visitorPlayers
        val myAttackIsTop = !sim.myIsHome
        val myDefenseIsTop = sim.myIsHome // 自チーム守備 = 相手攻撃のisTop

        // === 3者一致: 自チーム打者 ===
        for (player in myPlayers) {
            val pid = player.id
            val rB = live.batterStatsMap[pid]
            val cB = calcBatters[pid]
            val uB = ScoreStatsUtils.calculateBatterStats(sim.records, batterId = pid, isTop = myAttackIsTop)

            val rPa = rB?.plateAppearances ?: 0
            val cPa = cB?.pa ?: 0
            assertEquals("$ctx Batter($pid) PA: Reducer vs StatsCalculator", rPa, cPa)
            assertEquals("$ctx Batter($pid) PA: Reducer vs ScoreStatsUtils", rPa, uB.pa)

            val rAb = rB?.atBats ?: 0
            val cAb = cB?.ab ?: 0
            assertEquals("$ctx Batter($pid) AB: Reducer vs StatsCalculator", rAb, cAb)
            assertEquals("$ctx Batter($pid) AB: Reducer vs ScoreStatsUtils", rAb, uB.ab)

            val rH = rB?.hits ?: 0
            val cH = cB?.hits ?: 0
            assertEquals("$ctx Batter($pid) H: Reducer vs StatsCalculator", rH, cH)
            assertEquals("$ctx Batter($pid) H: Reducer vs ScoreStatsUtils", rH, uB.hits)

            val rBb = (rB?.walks ?: 0) + (rB?.hbp ?: 0)
            val cBb = cB?.bbAndHbp ?: 0
            assertEquals("$ctx Batter($pid) BB+HBP: Reducer vs StatsCalculator", rBb, cBb)
            assertEquals("$ctx Batter($pid) BB+HBP: Reducer vs ScoreStatsUtils", rBb, uB.walks)

            val rK = rB?.strikeouts ?: 0
            val cK = cB?.strikeouts ?: 0
            assertEquals("$ctx Batter($pid) SO: Reducer vs StatsCalculator", rK, cK)
            assertEquals("$ctx Batter($pid) SO: Reducer vs ScoreStatsUtils", rK, uB.strikeouts)

            val rRbi = rB?.rbi ?: 0
            val cRbi = cB?.rbi ?: 0
            assertEquals("$ctx Batter($pid) RBI: Reducer vs StatsCalculator", rRbi, cRbi)
            assertEquals("$ctx Batter($pid) RBI: Reducer vs ScoreStatsUtils", rRbi, uB.rbi)

            val rRuns = rB?.runs ?: 0
            val cRuns = cB?.runs ?: 0
            assertEquals("$ctx Batter($pid) R: Reducer vs StatsCalculator", rRuns, cRuns)

            // 打席保存則（StatsCalculator）: PA == AB + walks + hbp + sacHits + sacFlies + interferences
            if (cB != null) {
                val interferences = sim.records.count {
                    it.isTop == myAttackIsTop &&
                        it.batterId == pid &&
                        PlayClassification.isPlateAppearance(it) &&
                        PlayClassification.isInterference(it)
                }
                assertEquals(
                    "$ctx Batter($pid) PA conservation",
                    cB.pa,
                    cB.ab + cB.walks + cB.hbp + cB.sacHits + cB.sacFlies + interferences
                )
            }
        }

        // === 3者一致: 自チーム投手 ===
        val myPitcherIds = sim.records
            .filter {
                it.isTop == myDefenseIsTop &&
                    it.pitcherId in myPlayers.map { p -> p.id }.toSet() &&
                    it.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                    it.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                    it.pitchResult != "チェンジ" &&
                    it.pitchResult != "選手交代"
            }
            .map { it.pitcherId }
            .distinct()

        for (pid in myPitcherIds) {
            val rP = live.pitcherStatsMap[pid]
            val cP = calcPitchers[pid]
            val uP = ScoreStatsUtils.calculatePitcherStats(sim.records, pitcherId = pid, isTop = myDefenseIsTop)

            assertEquals("$ctx Pitcher($pid) pitchCount: Reducer vs StatsCalculator", rP?.pitchCount ?: 0, cP?.pitchCount ?: 0)
            assertEquals("$ctx Pitcher($pid) pitchCount: Reducer vs ScoreStatsUtils", rP?.pitchCount ?: 0, uP.totalPitches)

            assertEquals("$ctx Pitcher($pid) outsRecorded: Reducer vs StatsCalculator", rP?.outsRecorded ?: 0, cP?.outsRecorded ?: 0)
            assertEquals("$ctx Pitcher($pid) outsRecorded: Reducer vs ScoreStatsUtils", rP?.outsRecorded ?: 0, uP.outsRecorded)

            assertEquals("$ctx Pitcher($pid) hitsAllowed: Reducer vs StatsCalculator", rP?.hitsAllowed ?: 0, cP?.hitsAllowed ?: 0)
            assertEquals("$ctx Pitcher($pid) hitsAllowed: Reducer vs ScoreStatsUtils", rP?.hitsAllowed ?: 0, uP.hitsAllowed)

            val rBbAllowed = (rP?.walksAllowed ?: 0) + (rP?.hbpAllowed ?: 0)
            assertEquals("$ctx Pitcher($pid) walksAllowed: Reducer vs StatsCalculator", rBbAllowed, cP?.bbAndHbp ?: 0)
            assertEquals("$ctx Pitcher($pid) walksAllowed: Reducer vs ScoreStatsUtils", rBbAllowed, uP.walksAndHbpAllowed)

            assertEquals("$ctx Pitcher($pid) strikeouts: Reducer vs StatsCalculator", rP?.strikeouts ?: 0, cP?.strikeouts ?: 0)
            assertEquals("$ctx Pitcher($pid) strikeouts: Reducer vs ScoreStatsUtils", rP?.strikeouts ?: 0, uP.strikeouts)

            assertEquals("$ctx Pitcher($pid) runsAllowed: Reducer vs StatsCalculator", rP?.runsAllowed ?: 0, cP?.runsAllowed ?: 0)
            assertEquals("$ctx Pitcher($pid) runsAllowed: Reducer vs ScoreStatsUtils", rP?.runsAllowed ?: 0, uP.runsAllowed)
        }

        // === 両チームに対する野球の保存則 ===
        val visitorIds = sim.visitorPlayers.map { it.id }.toSet()
        val homeIds = sim.homePlayers.map { it.id }.toSet()
        val vBatters = live.batterStatsMap.filterKeys { it in visitorIds }.values
        val hBatters = live.batterStatsMap.filterKeys { it in homeIds }.values
        val vPitchers = live.pitcherStatsMap.filterKeys { it in visitorIds }.values
        val hPitchers = live.pitcherStatsMap.filterKeys { it in homeIds }.values

        // 得点保存則: イニング別合計得点 == 個人得点合計 == 相手投手失点合計 == シート下部合計
        assertEquals("$ctx [表] イニング合計得点 == 個人得点合計", live.visitorInningScores.sum(), vBatters.sumOf { it.runs })
        assertEquals("$ctx [表] イニング合計得点 == 相手投手失点合計", live.visitorInningScores.sum(), hPitchers.sumOf { it.runsAllowed })
        assertEquals("$ctx [表] イニング合計得点 == シート下部得点合計", live.visitorInningScores.sum(), sheetTop.inningColumnStats.values.sumOf { it.runs })

        assertEquals("$ctx [裏] イニング合計得点 == 個人得点合計", live.homeInningScores.sum(), hBatters.sumOf { it.runs })
        assertEquals("$ctx [裏] イニング合計得点 == 相手投手失点合計", live.homeInningScores.sum(), vPitchers.sumOf { it.runsAllowed })
        assertEquals("$ctx [裏] イニング合計得点 == シート下部得点合計", live.homeInningScores.sum(), sheetBottom.inningColumnStats.values.sumOf { it.runs })

        // 投球数保存則: イニング別投球数合計 == 投手投球数合計
        assertEquals("$ctx [表] イニング投球数合計 == 投手投球数合計", sheetTop.inningColumnStats.values.sumOf { it.pitches }, hPitchers.sumOf { it.pitchCount })
        assertEquals("$ctx [裏] イニング投球数合計 == 投手投球数合計", sheetBottom.inningColumnStats.values.sumOf { it.pitches }, vPitchers.sumOf { it.pitchCount })

        // 全打者に対する打席保存則（GameStateReducer）
        for ((pid, bStats) in live.batterStatsMap) {
            val interferences = sim.records.count {
                it.batterId == pid &&
                    PlayClassification.isPlateAppearance(it) &&
                    PlayClassification.isInterference(it)
            }
            assertEquals(
                "$ctx [Reducer] Batter($pid) PA conservation",
                bStats.plateAppearances,
                bStats.atBats + bStats.walks + bStats.hbp + bStats.sacrifices + interferences
            )
        }
    }
}
