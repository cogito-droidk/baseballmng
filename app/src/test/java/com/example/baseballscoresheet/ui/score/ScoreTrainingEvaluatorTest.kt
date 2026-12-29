package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScoreTrainingEvaluatorTest {

    @Test
    fun allFiveScenarios_haveExpectedCountsAndPassIdealRoute() {
        val scenarios = ScoreTrainingGames.allScenarios
        assertEquals(5, scenarios.size)
        assertEquals(listOf(6, 7, 6, 7, 8), scenarios.map { it.totalPlays })

        scenarios.forEach { scenario ->
            var state = scenario.initialState
            val vm = ScoreTrainingViewModel(scenario.id)

            scenario.plays.forEach { play ->
                assertFalse("Scenario ${scenario.id} completed too early at play ${play.playNumber}", vm.uiState.value.isCompleted)
                val ideal = ScoreTrainingEvaluator.createIdealAttempt(play.expected)
                val eval = ScoreTrainingEvaluator.evaluatePlay(play.expected, ideal)
                assertTrue(
                    "Scenario ${scenario.id} play ${play.playNumber} failed ideal eval: ${eval.diffs}",
                    eval.isCorrect
                )
                assertTrue(eval.notation.isNotBlank())
                assertTrue(eval.explanation.isNotBlank())
                assertTrue(eval.hint.isNotBlank())

                // 状態遷移のアウト数・得点・走者コードの整合確認
                assertEquals(play.expected.runnersAfterCode, if (play.stateAfter.isTop == state.isTop && play.stateAfter.inning == state.inning) {
                    play.stateAfter.runners.statusCode
                } else {
                    play.expected.runnersAfterCode
                })
                val expectedScoreSum = state.visitorScore + state.homeScore + play.expected.runsDelta
                val actualScoreSum = play.stateAfter.visitorScore + play.stateAfter.homeScore
                assertEquals(
                    "Score delta mismatch in ${scenario.id} play ${play.playNumber}",
                    expectedScoreSum,
                    actualScoreSum
                )

                // ViewModel 側も答えを見て進める導線で全プレー完走できること
                vm.revealAnswerAndAdvance()
                state = play.stateAfter
            }

            assertTrue("Scenario ${scenario.id} did not reach completed state", vm.uiState.value.isCompleted)
            assertEquals(scenario.totalPlays, vm.uiState.value.completedRecords.size)
        }
    }

    @Test
    fun evaluatePlay_detectsDifferentResultOutsRunsAndRunners() {
        val play = ScoreTrainingGames.findById("training_02_advance").plays[2] // タイムリー二塁打 (得点+1, 2塁)
        val wrong = TrainingPlayAttempt(
            kind = TrainingInputKind.AT_BAT,
            resultDetail = "単打",
            outsDelta = 1,
            runsDelta = 0,
            runnersAfterCode = "100",
            fielders = listOf(7),
            displayLabel = "単打"
        )
        val eval = ScoreTrainingEvaluator.evaluatePlay(play.expected, wrong)
        assertFalse(eval.isCorrect)
        assertTrue(eval.diffs.any { it.startsWith("結果種別:") })
        assertTrue(eval.diffs.any { it.startsWith("アウト変化:") })
        assertTrue(eval.diffs.any { it.startsWith("得点変化:") })
        assertTrue(eval.diffs.any { it.startsWith("最終走者:") })
    }

    @Test
    fun evaluatePlay_requiresFieldersOnlyWhenFlagged() {
        // 第4試合プレー1: 6-4-3 併殺打 (requireFielders = true)
        val dpPlay = ScoreTrainingGames.findById("training_04_advanced").plays[0]
        val wrongRoute = ScoreTrainingEvaluator.createIdealAttempt(dpPlay.expected).copy(
            fielders = listOf(4, 6, 3)
        )
        val dpEval = ScoreTrainingEvaluator.evaluatePlay(dpPlay.expected, wrongRoute)
        assertFalse(dpEval.isCorrect)
        assertTrue(dpEval.diffs.any { it.startsWith("守備経路:") })

        // 第1試合プレー4: ライト前単打 (requireFielders = false)
        val singlePlay = ScoreTrainingGames.findById("training_01_basics").plays[3]
        val differentFielder = ScoreTrainingEvaluator.createIdealAttempt(singlePlay.expected).copy(
            fielders = listOf(8)
        )
        val singleEval = ScoreTrainingEvaluator.evaluatePlay(singlePlay.expected, differentFielder)
        assertTrue(singleEval.isCorrect)
    }

    @Test
    fun viewModel_supportsRetryAndRestartInMemory() {
        val vm = ScoreTrainingViewModel("training_01_basics")
        val initial = vm.uiState.value.gameState
        vm.recordSandboxPitch("ボール")
        assertEquals(initial.balls + 1, vm.uiState.value.gameState.balls)

        vm.retryCurrentPlay()
        assertEquals(initial.balls, vm.uiState.value.gameState.balls)

        // 不正解時は進行しない
        vm.submitStrikeout("見逃し三振")
        assertEquals(0, vm.uiState.value.currentPlayIndex)
        assertFalse(vm.uiState.value.lastAttemptWasCorrect)

        // 正解で1つ進む
        vm.submitStrikeout("空振り三振")
        assertEquals(1, vm.uiState.value.currentPlayIndex)
        assertTrue(vm.uiState.value.lastAttemptWasCorrect)

        // リスタートで初期状態へ
        vm.restartScenario()
        assertEquals(0, vm.uiState.value.currentPlayIndex)
        assertTrue(vm.uiState.value.completedRecords.isEmpty())
    }

    @Test
    fun ballOnThreeBalls_submitsWalkAndAdvancesPlay() {
        val vm = ScoreTrainingViewModel("training_01_basics")
        // プレー1: 空振り三振 -> 次は 3-2 四球場面
        vm.submitStrikeout("空振り三振")
        assertEquals(1, vm.uiState.value.currentPlayIndex)
        assertEquals(3, vm.uiState.value.gameState.balls)

        // 3ボールから「ボール」押下で四球として正解・進行
        vm.recordSandboxPitch("ボール")
        assertEquals(2, vm.uiState.value.currentPlayIndex)
        assertTrue(vm.uiState.value.lastAttemptWasCorrect)
    }

    @Test
    fun thirdOut_normalizesLeftOnBaseRunnersToEmpty() {
        val state = TrainingGameState(
            outs = 2,
            runners = TrainingRunnerState(runner2 = "高橋", runner3 = "鈴木")
        )
        val play6 = ScoreTrainingGames.findById("training_01_basics").plays[5] // センターフライ(3アウト)
        val input = PlayResultInput(
            category = PlayCategory.OUT,
            detail = "フライ",
            selectedFielders = listOf(8),
            batterDest = 0,
            runner2Dest = 2,
            runner3Dest = 3
        )
        val attempt = ScoreTrainingEvaluator.buildAttemptFromPlayResult(input, state)
        assertEquals("000", attempt.runnersAfterCode)
        assertTrue(ScoreTrainingEvaluator.evaluatePlay(play6.expected, attempt).isCorrect)
    }

    @Test
    fun scenario2_play6_passedBallHasRunnerOnFirst() {
        val scenario2 = ScoreTrainingGames.findById("training_02_advance")
        val stateBeforePlay6 = scenario2.plays[4].stateAfter
        assertEquals("101", stateBeforePlay6.runners.statusCode)
    }

    @Test
    fun buildAttempt_convertsPlayResultAndRunnerEventAccurately() {
        val state = TrainingGameState(
            outs = 0,
            runners = TrainingRunnerState(runner1 = "佐藤", runner2 = "鈴木")
        )
        val playInput = PlayResultInput(
            category = PlayCategory.HIT,
            detail = "二塁打",
            selectedFielders = listOf(7, 8),
            batterDest = 2,
            runner1Dest = 3,
            runner2Dest = 4
        )
        val atBatAttempt = ScoreTrainingEvaluator.buildAttemptFromPlayResult(playInput, state)
        assertEquals(0, atBatAttempt.outsDelta)
        assertEquals(1, atBatAttempt.runsDelta)
        assertEquals("011", atBatAttempt.runnersAfterCode)
        assertEquals(listOf(7, 8), atBatAttempt.fielders)

        val runnerInput = RunnerEventInput(
            eventName = "挟殺死",
            targetPlayerId = 1L,
            runner1Dest = 1,
            runner2Dest = 0,
            playSequence = "5-2-5"
        )
        val runnerAttempt = ScoreTrainingEvaluator.buildAttemptFromRunnerEvent(runnerInput, state)
        assertEquals(1, runnerAttempt.outsDelta)
        assertEquals(0, runnerAttempt.runsDelta)
        assertEquals("100", runnerAttempt.runnersAfterCode)
        assertEquals(listOf(5, 2, 5), runnerAttempt.fielders)
    }

    @Test
    fun parseFielderSequence_handlesDotDelimitedRundownSequence() {
        assertEquals(listOf(5, 2, 5), ScoreTrainingEvaluator.parseFielderSequence("5.2-5"))
        assertEquals(listOf(1, 3, 6, 3), ScoreTrainingEvaluator.parseFielderSequence("1.3-6.3"))
        assertEquals(listOf(3, 10), ScoreTrainingEvaluator.parseFielderSequence("3-10"))
        assertEquals(emptyList<Int>(), ScoreTrainingEvaluator.parseFielderSequence("  "))
    }

    @Test
    fun trainingSources_neverReferenceProductionDataStores() {
        val scoreDir = File("src/main/java/com/example/baseballscoresheet/ui/score")
        val trainingFiles = listOf(
            "ScoreTrainingModels.kt",
            "ScoreTrainingGames.kt",
            "ScoreTrainingEvaluator.kt",
            "ScoreTrainingState.kt",
            "ScoreTrainingSheet.kt",
            "ScoreTrainingScreen.kt"
        )
        val forbidden = listOf("GameDataStore", "DataRepository", "TeamDataStore", "SettingsDataStore")
        trainingFiles.forEach { fileName ->
            val file = File(scoreDir, fileName)
            assertTrue("Missing training file: $fileName", file.exists())
            val codeWithoutComments = file.readLines()
                .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") || it.trimStart().startsWith("/*") }
                .joinToString("\n")
            forbidden.forEach { token ->
                assertFalse("$fileName must not reference $token", codeWithoutComments.contains(token))
            }
        }
    }
}
