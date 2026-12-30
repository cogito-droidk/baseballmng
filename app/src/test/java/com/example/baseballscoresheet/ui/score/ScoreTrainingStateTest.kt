package com.example.baseballscoresheet.ui.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreTrainingStateTest {

    @Test
    fun recordSandboxPitch_thirdStrike_triggersStrikeoutInsteadOfStuckAtTwo() {
        val state = ScoreTrainingState()
        val drill = state.uiState.value.currentDrill
        if (drill != null) {
            state.recordSandboxPitch("ストライク")
            state.recordSandboxPitch("ストライク")
            val beforeThird = state.uiState.value.gameState
            if (!state.uiState.value.isCompleted) {
                assertEquals(2, beforeThird.strikes)
                state.recordSandboxPitch("ストライク")
                assertTrue(
                    state.uiState.value.isCompleted || state.uiState.value.gameState.strikes == 0
                )
            }
        }
    }
}
