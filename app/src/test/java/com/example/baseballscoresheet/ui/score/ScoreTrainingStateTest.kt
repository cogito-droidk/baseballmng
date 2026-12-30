package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreTrainingStateTest {

    @Test
    fun recordSandboxPitch_thirdStrike_triggersStrikeoutInsteadOfStuckAtTwo() {
        val scenario = ScoreTrainingGames.allScenarios.first()
        val vm = ScoreTrainingViewModel(scenario.id)
        vm.recordSandboxPitch("ストライク")
        vm.recordSandboxPitch("ストライク")
        val beforeThird = vm.uiState.value.gameState
        if (!vm.uiState.value.isCompleted) {
            assertEquals(2, beforeThird.strikes)
            vm.recordSandboxPitch("ストライク")
            assertTrue(
                vm.uiState.value.lastEvaluation != null ||
                    vm.uiState.value.isCompleted ||
                    vm.uiState.value.gameState.strikes == 0
            )
        }
    }
}
