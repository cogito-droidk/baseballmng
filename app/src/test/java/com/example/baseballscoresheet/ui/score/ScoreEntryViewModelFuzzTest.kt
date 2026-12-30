package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

/**
 * 実際の入力経路である ScoreEntryViewModel の公開メソッドのみを用いて
 * 30試合（各3〜5イニング）を進行させる E2E ファズテスト。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScoreEntryViewModelFuzzTest {

    companion object {
        private const val SEED = 20261221L
        private const val BASE_GAME_COUNT = 50
    }

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun thirtyRandomizedGamesViaViewModel_preserveInvariantsAndThreeWayConsistency() = runTest(testDispatcher) {
        val fuzzScale = (System.getProperty("fuzzScale")?.toIntOrNull() ?: 1).coerceIn(1, 10)
        val gameCount = BASE_GAME_COUNT * fuzzScale
        val rng = Random(SEED)
        var totalOpsExecuted = 0
        var sawOverCount = false
        var sawTiebreak = false
        var sawIntentionalWalk = false

        for (gameIndex in 0 until gameCount) {
            val myIsHome = rng.nextBoolean()
            val targetInnings = rng.nextInt(3, 6) // 3〜5イニング
            val setup = createSeededGame(gameIndex = gameIndex, myIsHome = myIsHome)
            val vm = ScoreEntryViewModel(setup.repo, gameId = setup.game.id)
            val collectJob = backgroundScope.launch(testDispatcher) {
                vm.uiState.collect()
            }

            var steps = 0
            val maxSteps = 600
            while (vm.uiState.value.liveState.inning <= targetInnings && steps < maxSteps) {
                steps++
                totalOpsExecuted++
                performRandomValidAction(
                    vm = vm,
                    rng = rng,
                    visitorSubPitcherId = setup.visitorPlayers[9].id,
                    homeSubPitcherId = setup.homePlayers[9].id
                )
                assertLiveStateInvariants(vm.uiState.value.liveState, gameIndex, steps)
            }

            val finalState = vm.uiState.value
            val records = finalState.pitchRecords
            val lineups = finalState.lineups
            assertTrue("[seed=$SEED, gameIndex=$gameIndex] レコードが生成されていること", records.isNotEmpty())
            if (records.any { it.isOverCountContinue }) sawOverCount = true
            if (records.any { it.playResultDetail == "タイブレーク配置" }) sawTiebreak = true
            if (records.any { it.playResultDetail == "申告敬遠" }) sawIntentionalWalk = true

            assertPostGameConsistency(
                gameIndex = gameIndex,
                myIsHome = myIsHome,
                game = setup.game,
                visitorTeam = setup.visitorTeam,
                homeTeam = setup.homeTeam,
                visitorPlayers = setup.visitorPlayers,
                homePlayers = setup.homePlayers,
                lineups = lineups,
                records = records
            )

            collectJob.cancel()
        }

        assertTrue("${gameCount}試合で十分な操作が実行されていること", totalOpsExecuted > 1500 * fuzzScale)
        assertTrue("超過カウント(recordOverCountContinuePitch)が含まれること", sawOverCount)
        assertTrue("タイブレーク(startTieBreaker)が含まれること", sawTiebreak)
        assertTrue("申告敬遠(recordQuickIntentionalWalk)が含まれること", sawIntentionalWalk)
    }

    private fun performRandomValidAction(
        vm: ScoreEntryViewModel,
        rng: Random,
        visitorSubPitcherId: Long,
        homeSubPitcherId: Long
    ) {
        val state = vm.uiState.value
        val live = state.liveState
        val r1 = live.runner1
        val r2 = live.runner2
        val r3 = live.runner3
        val hasRunners = r1 != null || r2 != null || r3 != null

        // 0. タイブレーク開始（2回以降イニング先頭・0死走者なし時）
        val isHalfInningStart = state.pitchRecords.none {
            it.inning == live.inning && it.isTop == live.isTop &&
                (PlayClassification.isPlateAppearance(it) || it.playResultDetail == "タイブレーク配置")
        }
        if (live.inning >= 2 && live.outs == 0 && !hasRunners && isHalfInningStart && rng.nextInt(100) < 10) {
            vm.startTieBreaker(TieBreakerMode.NO_OUT_FIRST_SECOND)
            return
        }

        // 0.5 超過カウント続行（3ボール or 2ストライク時）
        if ((live.balls == 3 || live.strikes == 2) && rng.nextInt(100) < 6) {
            val pitchType = if (live.balls == 3) "ボール" else "ストライク"
            vm.recordOverCountContinuePitch(pitchType)
            return
        }

        // 1. Undo / Redo（一定確率で1〜2回Undoし、Redoで戻すか上書き記録へ進む）
        if (state.canUndo && state.pitchRecords.size >= 2 && rng.nextInt(100) < 7) {
            val undoCount = if (rng.nextBoolean()) 1 else 2
            var actualUndos = 0
            repeat(undoCount) {
                if (vm.uiState.value.canUndo) {
                    vm.undoLastRecord()
                    actualUndos++
                }
            }
            if (actualUndos > 0 && rng.nextBoolean()) {
                repeat(actualUndos) {
                    if (vm.uiState.value.canRedo) {
                        vm.redoLastRecord()
                    }
                }
            }
            return
        }

        // 2. 過去プレー修正（直近の打撃/走塁レコードに対して整合性を保つ事後修正）
        val lastRec = state.lastRecord
        if (lastRec != null &&
            (lastRec.eventType == PitchRecord.EVENT_AT_BAT || lastRec.eventType == PitchRecord.EVENT_RUNNER) &&
            rng.nextInt(100) < 6
        ) {
            val newDetail = when (lastRec.playResultDetail) {
                "ゴロ" -> "ライナー"
                "ライナー" -> "フライ"
                "フライ" -> "ゴロ"
                else -> null
            }
            val newRunnerDetail = when (lastRec.playResultDetail) {
                "暴投" -> "捕逸"
                "捕逸" -> "暴投"
                else -> null
            }
            vm.updatePitchRecordDetails(
                record = lastRec,
                selectedFielders = listOf(listOf(4, 5, 6, 8).random(rng)),
                memo = "fuzz修正",
                isPending = rng.nextBoolean(),
                newRunnerEventDetail = newRunnerDetail,
                newPlayResultDetail = newDetail
            )
            return
        }

        // 3. 投手交代（2回以降、控え投手がまだ現在の投手でなければ一定確率で交代）
        if (live.inning >= 2 && rng.nextInt(100) < 3) {
            val candidateId = if (live.isTop) homeSubPitcherId else visitorSubPitcherId
            if (state.currentPitcher?.id != candidateId) {
                vm.substitutePitcher(candidateId)
                return
            }
        }

        // 4. 走塁イベント（走者あり時）
        if (hasRunners && rng.nextInt(100) < 18) {
            val input = buildRandomRunnerEventInput(live, rng)
            if (input != null) {
                vm.recordRunnerEvent(input)
                return
            }
        }

        // 5. クイック記録
        val quickRoll = rng.nextInt(100)
        if (quickRoll < 12) {
            when (rng.nextInt(6)) {
                0 -> {
                    vm.recordQuickIntentionalWalk()
                    return
                }
                1 -> {
                    vm.recordQuickGroundRuleDouble()
                    return
                }
                2 -> {
                    if (live.outs < 2 && r1 != null && r2 != null) {
                        vm.recordQuickInfieldFly()
                        return
                    }
                }
                3 -> {
                    vm.recordQuickCatcherInterference()
                    return
                }
                4 -> {
                    if (live.strikes == 2 && (r1 == null || live.outs == 2)) {
                        vm.recordQuickDroppedThirdStrike(isSafe = rng.nextBoolean())
                        return
                    }
                }
                else -> {
                    val occupiedBases = listOfNotNull(
                        if (r1 != null) 1 else null,
                        if (r2 != null) 2 else null,
                        if (r3 != null) 3 else null
                    )
                    if (occupiedBases.isNotEmpty()) {
                        vm.recordQuickAppealOut(occupiedBases.random(rng))
                        return
                    }
                }
            }
        }

        // 6. 通常投球（ボール / ストライク / ファウル）
        val pitchRoll = rng.nextInt(100)
        if (pitchRoll < 48) {
            val pitchType = when (rng.nextInt(3)) {
                0 -> "ボール"
                1 -> "ストライク"
                else -> "ファウル"
            }
            vm.recordPitch(pitchType)
            return
        }

        // 7. 打撃結果（recordPlayResult）
        vm.recordPlayResult(buildRandomPlayResultInput(live, rng))
    }

    private fun buildRandomRunnerEventInput(live: LiveGameState, rng: Random): RunnerEventInput? {
        val r1 = live.runner1
        val r2 = live.runner2
        val r3 = live.runner3
        val accPitch: String? = when {
            rng.nextBoolean() -> null
            live.balls < 3 && live.strikes < 2 -> if (rng.nextBoolean()) "ボール" else "ストライク"
            live.balls < 3 -> "ボール"
            live.strikes < 2 -> "ストライク"
            else -> null
        }

        return when (rng.nextInt(7)) {
            0 -> { // 盗塁
                when {
                    r2 != null && r3 == null -> RunnerEventInput(
                        eventName = "盗塁", targetPlayerId = r2,
                        runner1Dest = if (r1 != null) 1 else null, runner2Dest = 3,
                        accompanyingPitch = accPitch
                    )
                    r1 != null && r2 == null -> RunnerEventInput(
                        eventName = "盗塁", targetPlayerId = r1,
                        runner1Dest = 2, runner3Dest = if (r3 != null) 3 else null,
                        accompanyingPitch = accPitch
                    )
                    r3 != null -> RunnerEventInput(
                        eventName = "盗塁", targetPlayerId = r3,
                        runner1Dest = if (r1 != null) 1 else null, runner2Dest = if (r2 != null) 2 else null, runner3Dest = 4,
                        accompanyingPitch = accPitch
                    )
                    else -> null
                }
            }
            1 -> { // 重盗
                when {
                    r1 != null && r2 != null && r3 == null -> RunnerEventInput(
                        eventName = "重盗", targetPlayerId = r2,
                        runner1Dest = 2, runner2Dest = 3,
                        accompanyingPitch = accPitch
                    )
                    r1 != null && r3 != null && r2 == null -> RunnerEventInput(
                        eventName = "重盗", targetPlayerId = r3,
                        runner1Dest = 2, runner3Dest = 4,
                        accompanyingPitch = accPitch
                    )
                    else -> null
                }
            }
            2 -> { // 盗塁+送球エラー
                when {
                    r1 != null && r2 == null && r3 == null -> RunnerEventInput(
                        eventName = "盗塁+送球エラー", targetPlayerId = r1,
                        runner1Dest = 3, errorFielder = 2, accompanyingPitch = accPitch
                    )
                    r2 != null && r3 == null -> RunnerEventInput(
                        eventName = "盗塁+送球エラー", targetPlayerId = r2,
                        runner1Dest = if (r1 != null) 1 else null, runner2Dest = 4,
                        errorFielder = 2, accompanyingPitch = accPitch
                    )
                    else -> null
                }
            }
            3 -> { // 暴投
                val target = r3 ?: r2 ?: r1 ?: return null
                RunnerEventInput(
                    eventName = "暴投", targetPlayerId = target,
                    runner1Dest = if (r1 != null) 2 else null,
                    runner2Dest = if (r2 != null) 3 else null,
                    runner3Dest = if (r3 != null) 4 else null,
                    addPitchCount = accPitch == null && rng.nextBoolean(),
                    accompanyingPitch = accPitch
                )
            }
            4 -> { // 捕逸
                val target = r3 ?: r2 ?: r1 ?: return null
                RunnerEventInput(
                    eventName = "捕逸", targetPlayerId = target,
                    runner1Dest = if (r1 != null) 2 else null,
                    runner2Dest = if (r2 != null) 3 else null,
                    runner3Dest = if (r3 != null) 4 else null,
                    addPitchCount = accPitch == null && rng.nextBoolean(),
                    accompanyingPitch = accPitch
                )
            }
            5 -> { // 盗塁死
                when {
                    r1 != null -> RunnerEventInput(
                        eventName = "盗塁死", targetPlayerId = r1,
                        runner1Dest = 0,
                        runner2Dest = if (r2 != null) 2 else null,
                        runner3Dest = if (r3 != null) 3 else null,
                        playSequence = "2-6", accompanyingPitch = accPitch
                    )
                    r2 != null -> RunnerEventInput(
                        eventName = "盗塁死", targetPlayerId = r2,
                        runner2Dest = 0, runner3Dest = if (r3 != null) 3 else null,
                        playSequence = "2-5", accompanyingPitch = accPitch
                    )
                    else -> null
                }
            }
            else -> { // 牽制死
                when {
                    r1 != null -> RunnerEventInput(
                        eventName = "牽制死", targetPlayerId = r1,
                        runner1Dest = 0,
                        runner2Dest = if (r2 != null) 2 else null,
                        runner3Dest = if (r3 != null) 3 else null,
                        playSequence = "1-3"
                    )
                    r2 != null -> RunnerEventInput(
                        eventName = "牽制死", targetPlayerId = r2,
                        runner2Dest = 0, runner3Dest = if (r3 != null) 3 else null,
                        playSequence = "1-6"
                    )
                    r3 != null -> RunnerEventInput(
                        eventName = "牽制死", targetPlayerId = r3,
                        runner3Dest = 0, playSequence = "1-5"
                    )
                    else -> null
                }
            }
        }
    }

    private fun buildRandomPlayResultInput(live: LiveGameState, rng: Random): PlayResultInput {
        val hasR1 = live.runner1 != null
        val hasR2 = live.runner2 != null
        val hasR3 = live.runner3 != null

        fun forceAdvance(category: PlayCategory, detail: String, fielders: List<Int>, errorFielder: Int? = null, isEarned: Boolean = true): PlayResultInput {
            val r1D = if (hasR1) 2 else null
            val r2D = if (hasR2) (if (hasR1) 3 else 2) else null
            val r3D = if (hasR3) (if (hasR1 && hasR2) 4 else 3) else null
            val scored = if (r3D == 4) 1 else 0
            return PlayResultInput(
                category = category,
                detail = detail,
                selectedFielders = fielders,
                batterDest = 1,
                runner1Dest = r1D,
                runner2Dest = r2D,
                runner3Dest = r3D,
                rbi = if (detail == "打撃妨害" || detail == "走塁妨害") 0 else scored,
                errorFielder = errorFielder,
                isEarnedRun = isEarned
            )
        }

        return when (rng.nextInt(15)) {
            0, 1 -> { // 単打
                val r3D = if (hasR3) 4 else null
                val r2D = if (hasR2) (if (rng.nextBoolean()) 4 else 3) else null
                val r1D = if (hasR1) 2 else null
                val rbi = (if (r3D == 4) 1 else 0) + (if (r2D == 4) 1 else 0)
                PlayResultInput(
                    category = PlayCategory.HIT, detail = "単打",
                    selectedFielders = listOf(listOf(7, 8, 9, 4, 6).random(rng)),
                    batterDest = 1, runner1Dest = r1D, runner2Dest = r2D, runner3Dest = r3D, rbi = rbi
                )
            }
            2 -> { // 二塁打
                val r3D = if (hasR3) 4 else null
                val r2D = if (hasR2) 4 else null
                val r1D = if (hasR1) 3 else null
                val rbi = (if (r3D == 4) 1 else 0) + (if (r2D == 4) 1 else 0)
                PlayResultInput(
                    category = PlayCategory.HIT, detail = "二塁打",
                    selectedFielders = listOf(listOf(7, 8, 9).random(rng)),
                    batterDest = 2, runner1Dest = r1D, runner2Dest = r2D, runner3Dest = r3D, rbi = rbi
                )
            }
            3 -> { // 三塁打
                val r3D = if (hasR3) 4 else null
                val r2D = if (hasR2) 4 else null
                val r1D = if (hasR1) 4 else null
                val rbi = (if (r3D == 4) 1 else 0) + (if (r2D == 4) 1 else 0) + (if (r1D == 4) 1 else 0)
                PlayResultInput(
                    category = PlayCategory.HIT, detail = "三塁打",
                    selectedFielders = listOf(listOf(8, 9).random(rng)),
                    batterDest = 3, runner1Dest = r1D, runner2Dest = r2D, runner3Dest = r3D, rbi = rbi
                )
            }
            4 -> { // 本塁打
                val rbi = 1 + (if (hasR1) 1 else 0) + (if (hasR2) 1 else 0) + (if (hasR3) 1 else 0)
                PlayResultInput(
                    category = PlayCategory.HIT, detail = "本塁打",
                    selectedFielders = listOf(listOf(7, 8, 9).random(rng)),
                    batterDest = 4,
                    runner1Dest = if (hasR1) 4 else null,
                    runner2Dest = if (hasR2) 4 else null,
                    runner3Dest = if (hasR3) 4 else null,
                    rbi = rbi
                )
            }
            5 -> { // ヒット後走塁死（走者なし時に単打で二塁狙いアウト）
                if (!hasR1 && !hasR2 && !hasR3) {
                    PlayResultInput(
                        category = PlayCategory.HIT, detail = "単打",
                        selectedFielders = listOf(9),
                        batterDest = 0, runnerOutSequence = "9-4"
                    )
                } else {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "ゴロ",
                        selectedFielders = listOf(6, 3), batterDest = 0,
                        runner1Dest = if (hasR1) 1 else null,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null
                    )
                }
            }
            6 -> { // ゴロ
                PlayResultInput(
                    category = PlayCategory.OUT, detail = "ゴロ",
                    selectedFielders = listOf(listOf(1, 4, 5, 6).random(rng), 3),
                    batterDest = 0,
                    runner1Dest = if (hasR1) 1 else null,
                    runner2Dest = if (hasR2) 2 else null,
                    runner3Dest = if (hasR3) 3 else null
                )
            }
            7 -> { // フライ
                PlayResultInput(
                    category = PlayCategory.OUT, detail = "フライ",
                    selectedFielders = listOf(listOf(7, 8, 9, 4, 6).random(rng)),
                    batterDest = 0,
                    runner1Dest = if (hasR1) 1 else null,
                    runner2Dest = if (hasR2) 2 else null,
                    runner3Dest = if (hasR3) 3 else null
                )
            }
            8 -> { // ライナー
                PlayResultInput(
                    category = PlayCategory.OUT, detail = "ライナー",
                    selectedFielders = listOf(listOf(3, 4, 5, 6, 7, 8, 9).random(rng)),
                    batterDest = 0,
                    runner1Dest = if (hasR1) 1 else null,
                    runner2Dest = if (hasR2) 2 else null,
                    runner3Dest = if (hasR3) 3 else null
                )
            }
            9 -> { // 併殺打（0〜1アウトかつ1塁走者あり時）
                if (live.outs <= 1 && hasR1) {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "併殺打",
                        selectedFielders = listOf(6, 4, 3),
                        batterDest = 0,
                        runner1Dest = 0,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null,
                        isForceOut = true
                    )
                } else {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "ゴロ",
                        selectedFielders = listOf(6, 3), batterDest = 0,
                        runner1Dest = if (hasR1) 1 else null,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null
                    )
                }
            }
            10 -> { // エラー
                val f = listOf(3, 4, 5, 6).random(rng)
                PlayResultInput(
                    category = PlayCategory.WALK_OTHER, detail = "エラー",
                    selectedFielders = listOf(f),
                    batterDest = 1,
                    runner1Dest = if (hasR1) 2 else null,
                    runner2Dest = if (hasR2) 3 else null,
                    runner3Dest = if (hasR3) 4 else null,
                    errorFielder = f,
                    isEarnedRun = false,
                    scoredByErrorBases = if (hasR3) setOf(3) else emptySet()
                )
            }
            11 -> { // 野選（1塁走者あり時）
                if (hasR1) {
                    PlayResultInput(
                        category = PlayCategory.WALK_OTHER, detail = "野選",
                        selectedFielders = listOf(5, 4),
                        batterDest = 1,
                        runner1Dest = 0,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null,
                        isForceOut = true
                    )
                } else {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "ゴロ",
                        selectedFielders = listOf(5, 3), batterDest = 0,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null
                    )
                }
            }
            12 -> { // 犠打（0〜1アウト、1or2塁、3塁空き時）
                if (live.outs < 2 && (hasR1 || hasR2) && !hasR3) {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "犠打",
                        selectedFielders = listOf(1, 3),
                        batterDest = 0,
                        runner1Dest = if (hasR1) 2 else null,
                        runner2Dest = if (hasR2) 3 else null
                    )
                } else {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "ゴロ",
                        selectedFielders = listOf(1, 3), batterDest = 0,
                        runner1Dest = if (hasR1) 1 else null,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null
                    )
                }
            }
            13 -> { // 犠飛（0〜1アウト、3塁走者あり時）
                if (live.outs < 2 && hasR3) {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "犠飛",
                        selectedFielders = listOf(8),
                        batterDest = 0,
                        runner1Dest = if (hasR1) 1 else null,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = 4,
                        rbi = 1
                    )
                } else {
                    PlayResultInput(
                        category = PlayCategory.OUT, detail = "フライ",
                        selectedFielders = listOf(8), batterDest = 0,
                        runner1Dest = if (hasR1) 1 else null,
                        runner2Dest = if (hasR2) 2 else null,
                        runner3Dest = if (hasR3) 3 else null
                    )
                }
            }
            else -> { // 打撃妨害 or 走塁妨害
                if (rng.nextBoolean()) {
                    forceAdvance(PlayCategory.WALK_OTHER, "打撃妨害", emptyList(), errorFielder = 2, isEarned = false)
                } else {
                    forceAdvance(PlayCategory.WALK_OTHER, "走塁妨害", emptyList())
                }
            }
        }
    }

    private fun assertLiveStateInvariants(live: LiveGameState, gameIndex: Int, step: Int) {
        val ctx = "[seed=$SEED, gameIndex=$gameIndex, step=$step]"
        assertTrue("$ctx outs must be in 0..2 but was ${live.outs}", live.outs in 0..2)
        assertTrue("$ctx balls must be in 0..3 but was ${live.balls}", live.balls in 0..3)
        assertTrue("$ctx strikes must be in 0..2 but was ${live.strikes}", live.strikes in 0..2)
        val runners = listOfNotNull(live.runner1, live.runner2, live.runner3)
        assertEquals("$ctx duplicate runner IDs on bases: $runners", runners.size, runners.toSet().size)
    }

    private fun assertPostGameConsistency(
        gameIndex: Int,
        myIsHome: Boolean,
        game: Game,
        visitorTeam: Team,
        homeTeam: Team,
        visitorPlayers: List<Player>,
        homePlayers: List<Player>,
        lineups: List<GameLineup>,
        records: List<PitchRecord>
    ) {
        val ctx = "[seed=$SEED, gameIndex=$gameIndex, myIsHome=$myIsHome]"
        val allPlayers = visitorPlayers + homePlayers

        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val sheetTop = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )
        val sheetBottom = GameStateReducer.buildScoreSheetModel(
            isTop = false, game = game, visitorTeam = visitorTeam, homeTeam = homeTeam,
            lineups = lineups, allPlayers = allPlayers, pitchRecords = records
        )

        val snapshot = StatsCalculator.calculate(
            teams = listOf(homeTeam, visitorTeam),
            players = allPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val calcBatters = snapshot.batters.associateBy { it.playerId }
        val calcPitchers = snapshot.pitchers.associateBy { it.playerId }

        val myPlayers = if (myIsHome) homePlayers else visitorPlayers
        val myAttackIsTop = !myIsHome
        val myDefenseIsTop = myIsHome

        // 3者一致: 自チーム打者
        for (player in myPlayers) {
            val pid = player.id
            val rB = live.batterStatsMap[pid]
            val cB = calcBatters[pid]
            val uB = ScoreStatsUtils.calculateBatterStats(records, batterId = pid, isTop = myAttackIsTop)

            assertEquals("$ctx Batter($pid) PA (Reducer vs Calc)", rB?.plateAppearances ?: 0, cB?.pa ?: 0)
            assertEquals("$ctx Batter($pid) PA (Reducer vs Utils)", rB?.plateAppearances ?: 0, uB.pa)

            assertEquals("$ctx Batter($pid) AB (Reducer vs Calc)", rB?.atBats ?: 0, cB?.ab ?: 0)
            assertEquals("$ctx Batter($pid) AB (Reducer vs Utils)", rB?.atBats ?: 0, uB.ab)

            assertEquals("$ctx Batter($pid) H (Reducer vs Calc)", rB?.hits ?: 0, cB?.hits ?: 0)
            assertEquals("$ctx Batter($pid) H (Reducer vs Utils)", rB?.hits ?: 0, uB.hits)

            assertEquals("$ctx Batter($pid) BB+HBP (Reducer vs Calc)", rB?.walks ?: 0, cB?.bbAndHbp ?: 0)
            assertEquals("$ctx Batter($pid) BB+HBP (Reducer vs Utils)", rB?.walks ?: 0, uB.walks)

            assertEquals("$ctx Batter($pid) SO (Reducer vs Calc)", rB?.strikeouts ?: 0, cB?.strikeouts ?: 0)
            assertEquals("$ctx Batter($pid) SO (Reducer vs Utils)", rB?.strikeouts ?: 0, uB.strikeouts)

            assertEquals("$ctx Batter($pid) RBI (Reducer vs Calc)", rB?.rbi ?: 0, cB?.rbi ?: 0)
            assertEquals("$ctx Batter($pid) RBI (Reducer vs Utils)", rB?.rbi ?: 0, uB.rbi)

            assertEquals("$ctx Batter($pid) R (Reducer vs Calc)", rB?.runs ?: 0, cB?.runs ?: 0)

            if (cB != null) {
                val interferences = records.count {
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

        // 3者一致: 自チーム投手
        val myPlayerIds = myPlayers.map { it.id }.toSet()
        val myPitcherIds = records
            .filter {
                it.isTop == myDefenseIsTop &&
                    it.pitcherId in myPlayerIds &&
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
            val uP = ScoreStatsUtils.calculatePitcherStats(records, pitcherId = pid, isTop = myDefenseIsTop)

            assertEquals("$ctx Pitcher($pid) pitchCount (Reducer vs Calc)", rP?.pitchCount ?: 0, cP?.pitchCount ?: 0)
            assertEquals("$ctx Pitcher($pid) pitchCount (Reducer vs Utils)", rP?.pitchCount ?: 0, uP.totalPitches)

            assertEquals("$ctx Pitcher($pid) outs (Reducer vs Calc)", rP?.outsRecorded ?: 0, cP?.outsRecorded ?: 0)
            assertEquals("$ctx Pitcher($pid) outs (Reducer vs Utils)", rP?.outsRecorded ?: 0, uP.outsRecorded)

            assertEquals("$ctx Pitcher($pid) hitsAllowed (Reducer vs Calc)", rP?.hitsAllowed ?: 0, cP?.hitsAllowed ?: 0)
            assertEquals("$ctx Pitcher($pid) hitsAllowed (Reducer vs Utils)", rP?.hitsAllowed ?: 0, uP.hitsAllowed)

            assertEquals("$ctx Pitcher($pid) walksAllowed (Reducer vs Calc)", rP?.walksAllowed ?: 0, cP?.bbAndHbp ?: 0)
            assertEquals("$ctx Pitcher($pid) walksAllowed (Reducer vs Utils)", rP?.walksAllowed ?: 0, uP.walksAndHbpAllowed)

            assertEquals("$ctx Pitcher($pid) strikeouts (Reducer vs Calc)", rP?.strikeouts ?: 0, cP?.strikeouts ?: 0)
            assertEquals("$ctx Pitcher($pid) strikeouts (Reducer vs Utils)", rP?.strikeouts ?: 0, uP.strikeouts)

            assertEquals("$ctx Pitcher($pid) runsAllowed (Reducer vs Calc)", rP?.runsAllowed ?: 0, cP?.runsAllowed ?: 0)
            assertEquals("$ctx Pitcher($pid) runsAllowed (Reducer vs Utils)", rP?.runsAllowed ?: 0, uP.runsAllowed)

            assertEquals("$ctx Pitcher($pid) earnedRuns (Reducer vs Calc)", rP?.earnedRuns ?: 0, cP?.earnedRuns ?: 0)
            assertEquals("$ctx Pitcher($pid) earnedRuns (Reducer vs Utils)", rP?.earnedRuns ?: 0, uP.earnedRuns)
            val er = rP?.earnedRuns ?: 0
            val ra = rP?.runsAllowed ?: 0
            assertTrue("$ctx Pitcher($pid) 0 <= ER($er) <= RA($ra)", er in 0..ra)
            assertTrue("$ctx Pitcher($pid) outsRecorded >= 0", (rP?.outsRecorded ?: 0) >= 0)
        }

        // 野球の保存則
        val visitorIds = visitorPlayers.map { it.id }.toSet()
        val homeIds = homePlayers.map { it.id }.toSet()
        val vBatters = live.batterStatsMap.filterKeys { it in visitorIds }.values
        val hBatters = live.batterStatsMap.filterKeys { it in homeIds }.values
        val vPitchers = live.pitcherStatsMap.filterKeys { it in visitorIds }.values
        val hPitchers = live.pitcherStatsMap.filterKeys { it in homeIds }.values

        assertEquals("$ctx [表] チーム得点 == イニング合計", live.visitorTotalRuns, live.visitorInningScores.sum())
        assertEquals("$ctx [表] チーム得点 == 個人得点合計", live.visitorTotalRuns, vBatters.sumOf { it.runs })
        assertEquals("$ctx [表] チーム得点 == 相手投手失点合計", live.visitorTotalRuns, hPitchers.sumOf { it.runsAllowed })
        assertEquals("$ctx [表] チーム得点 == シート下部得点合計", live.visitorTotalRuns, sheetTop.inningColumnStats.values.sumOf { it.runs })
        assertEquals("$ctx [表] チーム得点 == シートcell.scored合計", live.visitorTotalRuns, sheetTop.cells.values.count { it.scored })

        assertEquals("$ctx [裏] チーム得点 == イニング合計", live.homeTotalRuns, live.homeInningScores.sum())
        assertEquals("$ctx [裏] チーム得点 == 個人得点合計", live.homeTotalRuns, hBatters.sumOf { it.runs })
        assertEquals("$ctx [裏] チーム得点 == 相手投手失点合計", live.homeTotalRuns, vPitchers.sumOf { it.runsAllowed })
        assertEquals("$ctx [裏] チーム得点 == シート下部得点合計", live.homeTotalRuns, sheetBottom.inningColumnStats.values.sumOf { it.runs })
        assertEquals("$ctx [裏] チーム得点 == シートcell.scored合計", live.homeTotalRuns, sheetBottom.cells.values.count { it.scored })

        assertEquals("$ctx [表] イニング投球数合計 == 投手投球数合計", sheetTop.inningColumnStats.values.sumOf { it.pitches }, hPitchers.sumOf { it.pitchCount })
        assertEquals("$ctx [裏] イニング投球数合計 == 投手投球数合計", sheetBottom.inningColumnStats.values.sumOf { it.pitches }, vPitchers.sumOf { it.pitchCount })

        val topTotalOuts = records.filter { it.isTop && !PlayClassification.isNeutralizedAfterThirdOut(it) }.sumOf { it.outsRecorded ?: 0 }
        val bottomTotalOuts = records.filter { !it.isTop && !PlayClassification.isNeutralizedAfterThirdOut(it) }.sumOf { it.outsRecorded ?: 0 }
        assertEquals("$ctx [表] 相手投手アウト合計 == 表総アウト数", topTotalOuts, hPitchers.sumOf { it.outsRecorded })
        assertEquals("$ctx [裏] 相手投手アウト合計 == 裏総アウト数", bottomTotalOuts, vPitchers.sumOf { it.outsRecorded })

        assertEquals("$ctx [表] シート安打合計 == 個人安打合計", vBatters.sumOf { it.hits }, sheetTop.rows.sumOf { row -> row.stats.hits })
        assertEquals("$ctx [裏] シート安打合計 == 個人安打合計", hBatters.sumOf { it.hits }, sheetBottom.rows.sumOf { row -> row.stats.hits })
        assertEquals("$ctx [表] シート四死球合計 == 個人四死球合計", vBatters.sumOf { it.walks }, sheetTop.rows.sumOf { row -> row.stats.walks + row.stats.hbp })
        assertEquals("$ctx [裏] シート四死球合計 == 個人四死球合計", hBatters.sumOf { it.walks }, sheetBottom.rows.sumOf { row -> row.stats.walks + row.stats.hbp })
        assertEquals("$ctx [表] シート残塁合計 == チーム残塁", live.visitorTeamStats.leftOnBase, sheetTop.rows.sumOf { it.stats.leftOnBase })
        assertEquals("$ctx [裏] シート残塁合計 == チーム残塁", live.homeTeamStats.leftOnBase, sheetBottom.rows.sumOf { it.stats.leftOnBase })

        for ((pid, bStats) in live.batterStatsMap) {
            val interferences = records.count {
                it.batterId == pid &&
                    PlayClassification.isPlateAppearance(it) &&
                    PlayClassification.isInterference(it)
            }
            assertEquals(
                "$ctx [Reducer] Batter($pid) PA conservation",
                bStats.plateAppearances,
                bStats.atBats + bStats.walks + bStats.sacrifices + interferences
            )
        }
    }

    private data class SeededGameSetup(
        val repo: FakeFuzzRepository,
        val game: Game,
        val visitorTeam: Team,
        val homeTeam: Team,
        val visitorPlayers: List<Player>,
        val homePlayers: List<Player>
    )

    private fun createSeededGame(gameIndex: Int, myIsHome: Boolean): SeededGameSetup {
        val visitor = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = !myIsHome)
        val home = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = myIsHome)
        val positions = listOf(
            "ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード",
            "ショート", "レフト", "センター", "ライト"
        )
        val visitorPlayers = (1..10).map { idx ->
            Player(
                id = 1000L + gameIndex * 100L + idx,
                teamId = visitor.id,
                name = "先攻$idx",
                kana = "",
                defaultUniformNumber = idx,
                throwBat = "右投右打"
            )
        }
        val homePlayers = (1..10).map { idx ->
            Player(
                id = 2000L + gameIndex * 100L + idx,
                teamId = home.id,
                name = "後攻$idx",
                kana = "",
                defaultUniformNumber = idx,
                throwBat = "右投右打"
            )
        }
        val game = Game(
            id = 50000L + gameIndex,
            date = "2026-08-${(gameIndex % 28 + 1).toString().padStart(2, '0')}",
            homeTeamId = home.id,
            visitorTeamId = visitor.id,
            location = "市民球場",
            memo = "E2Eファズ#$gameIndex",
            isFinished = true
        )
        val lineups = visitorPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(gameId = game.id, playerId = p.id, teamId = visitor.id, battingOrder = idx + 1, position = positions[idx], isStarter = true)
        } + homePlayers.take(9).mapIndexed { idx, p ->
            GameLineup(gameId = game.id, playerId = p.id, teamId = home.id, battingOrder = idx + 1, position = positions[idx], isStarter = true)
        }
        val repo = FakeFuzzRepository(
            initialTeams = listOf(visitor, home),
            initialPlayers = visitorPlayers + homePlayers,
            initialGames = listOf(game),
            initialLineups = lineups
        )
        return SeededGameSetup(repo, game, visitor, home, visitorPlayers, homePlayers)
    }

    private class FakeFuzzRepository(
        initialTeams: List<Team>,
        initialPlayers: List<Player>,
        initialGames: List<Game>,
        initialLineups: List<GameLineup>
    ) : DataRepository {
        private val _teams = MutableStateFlow(initialTeams)
        private val _players = MutableStateFlow(initialPlayers)
        private val _games = MutableStateFlow(initialGames)
        private val _lineups = MutableStateFlow(initialLineups)
        private val _substitutions = MutableStateFlow<List<GameSubstitution>>(emptyList())
        private val _pitchRecords = MutableStateFlow<List<PitchRecord>>(emptyList())
        private val _lineupPlans = MutableStateFlow<List<LineupPlan>>(emptyList())
        private val _presets = MutableStateFlow<List<GamePreset>>(emptyList())
        private val _coaches = MutableStateFlow<List<Coach>>(emptyList())
        private val _practicePlans = MutableStateFlow<List<PracticePlan>>(emptyList())
        private val _practicePresets = MutableStateFlow<List<PracticePreset>>(emptyList())
        private val _rotationStationTemplates = MutableStateFlow<List<RotationStationTemplate>>(emptyList())
        private val _drillNotes = MutableStateFlow<List<DrillNote>>(emptyList())
        private val _umpireState = MutableStateFlow<UmpireSavedState?>(null)
        private val _umpireHistories = MutableStateFlow<List<UmpireGameHistory>>(emptyList())
        private val _appSettings = MutableStateFlow(AppSettings())

        override val teams: StateFlow<List<Team>> = _teams
        override val players: StateFlow<List<Player>> = _players
        override val games: StateFlow<List<Game>> = _games
        override val lineups: StateFlow<List<GameLineup>> = _lineups
        override val substitutions: StateFlow<List<GameSubstitution>> = _substitutions
        override val pitchRecords: StateFlow<List<PitchRecord>> = _pitchRecords
        override val lineupPlans: StateFlow<List<LineupPlan>> = _lineupPlans
        override val presets: StateFlow<List<GamePreset>> = _presets
        override val coaches: StateFlow<List<Coach>> = _coaches
        override val practicePlans: StateFlow<List<PracticePlan>> = _practicePlans
        override val practicePresets: StateFlow<List<PracticePreset>> = _practicePresets
        override val rotationStationTemplates: StateFlow<List<RotationStationTemplate>> = _rotationStationTemplates
        override val drillNotes: StateFlow<List<DrillNote>> = _drillNotes
        override val umpireState: StateFlow<UmpireSavedState?> = _umpireState
        override val umpireHistories: StateFlow<List<UmpireGameHistory>> = _umpireHistories
        override val appSettings: StateFlow<AppSettings> = _appSettings

        override suspend fun insertPitchRecord(record: PitchRecord) {
            _pitchRecords.value = _pitchRecords.value.filterNot { it.id == record.id } + record
        }

        override suspend fun deleteLastPitchRecord(gameId: Long) {
            val last = _pitchRecords.value.filter { it.gameId == gameId }.maxByOrNull { it.id } ?: return
            _pitchRecords.value = _pitchRecords.value.filterNot { it.id == last.id }
        }

        override suspend fun deletePitchRecord(recordId: Long) {
            _pitchRecords.value = _pitchRecords.value.filterNot { it.id == recordId }
        }

        override suspend fun clearPitchRecordsForGame(gameId: Long) {
            _pitchRecords.value = _pitchRecords.value.filterNot { it.gameId == gameId }
        }

        override suspend fun insertTeam(team: Team) {}
        override suspend fun deleteTeam(teamId: Long) {}
        override suspend fun insertPlayer(player: Player) {
            _players.value = _players.value.filterNot { it.id == player.id } + player
        }
        override suspend fun deletePlayer(playerId: Long) {}
        override suspend fun insertGame(game: Game) {
            _games.value = _games.value.filterNot { it.id == game.id } + game
        }
        override suspend fun deleteGame(gameId: Long) {}
        override suspend fun insertLineups(lineups: List<GameLineup>) { _lineups.value = lineups }
        override suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>) {
            _lineups.value = _lineups.value.filterNot { it.gameId == gameId && it.teamId == teamId } + teamLineups
        }
        override suspend fun insertSubstitution(substitution: GameSubstitution) {
            _substitutions.value = _substitutions.value.filterNot { it.id == substitution.id } + substitution
        }
        override suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) {
            val ids = substitutions.map { it.id }.toSet()
            _substitutions.value = _substitutions.value.filterNot { it.id in ids } + substitutions
        }
        override suspend fun deleteSubstitutions(substitutionIds: List<Long>) {
            val ids = substitutionIds.toSet()
            _substitutions.value = _substitutions.value.filterNot { it.id in ids }
        }
        override suspend fun insertLineupPlan(plan: LineupPlan) {}
        override suspend fun deleteLineupPlan(planId: Long) {}
        override suspend fun setMyTeam(teamId: Long) {}
        override fun exportGameData(gameId: Long): String? = null
        override suspend fun importGameData(jsonString: String): Boolean = false
        override suspend fun insertPreset(preset: GamePreset) {}
        override suspend fun deletePreset(presetId: Long) {}
        override suspend fun insertCoach(coach: Coach) {}
        override suspend fun deleteCoach(coachId: Long) {}
        override suspend fun insertPracticePlan(plan: PracticePlan) {}
        override suspend fun deletePracticePlan(planId: Long) {}
        override suspend fun insertPracticePreset(preset: PracticePreset) {}
        override suspend fun deletePracticePreset(presetId: Long) {}
        override suspend fun resetPracticePresetsToDefault() {}
        override suspend fun insertRotationStationTemplate(template: RotationStationTemplate) {}
        override suspend fun deleteRotationStationTemplate(templateId: Long) {}
        override suspend fun resetRotationStationTemplatesToDefault() {}
        override suspend fun insertDrillNote(note: DrillNote): Boolean = true
        override suspend fun deleteDrillNote(noteId: Long) {}
        override suspend fun toggleDrillFavorite(noteId: Long) {}
        override suspend fun saveUmpireState(state: UmpireSavedState) {}
        override suspend fun clearUmpireState() {}
        override suspend fun getUmpireState(): UmpireSavedState? = null
        override suspend fun insertUmpireHistory(history: UmpireGameHistory) {}
        override suspend fun deleteUmpireHistory(historyId: Long) {}
        override suspend fun updateThemeMode(mode: ThemeMode) {}
        override suspend fun updateDefaultSheetInnings(innings: Int) {}
        override suspend fun updateScorebookSymbols(symbols: ScorebookSymbols) {}
        override suspend fun resetScorebookSymbols() {}
        override suspend fun exportAllData(): String = "{}"
        override fun parseBackupData(jsonString: String): AppBackupData? = null
        override suspend fun importAllData(backup: AppBackupData): Boolean = false
    }
}
