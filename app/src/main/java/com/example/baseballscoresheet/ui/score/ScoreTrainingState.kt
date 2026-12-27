package com.example.baseballscoresheet.ui.score

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 練習モード専用の完全サンドボックス UI 状態。
 * 本番の GameDataStore / DataRepository を一切参照しない。
 */
data class ScoreTrainingUiState(
    val scenario: TrainingScenario,
    val currentPlayIndex: Int = 0,
    val gameState: TrainingGameState = scenario.initialState,
    val lastEvaluation: TrainingEvalResult? = null,
    val completedRecords: List<TrainingCompletedPlayRecord> = emptyList(),
    val isHintVisible: Boolean = false,
    val isCompleted: Boolean = false,
    val lastAttemptWasCorrect: Boolean = false
) {
    val currentPlay: TrainingScenarioPlay?
        get() = if (isCompleted) null else scenario.plays.getOrNull(currentPlayIndex)

    val displayPlayNumber: Int
        get() = (currentPlayIndex + 1).coerceAtMost(scenario.totalPlays)
}

/**
 * 練習モード専用のインメモリ ViewModel。
 * コンストラクタは scenarioId のみを受け取り、本番データストアと物理的に分離されている。
 */
class ScoreTrainingViewModel(
    scenarioId: String
) : ViewModel() {
    private val scenario: TrainingScenario = ScoreTrainingGames.findById(scenarioId)
    private val _uiState = MutableStateFlow(
        ScoreTrainingUiState(
            scenario = scenario,
            gameState = scenario.initialState
        )
    )
    val uiState: StateFlow<ScoreTrainingUiState> = _uiState.asStateFlow()

    fun toggleHint() {
        _uiState.update { it.copy(isHintVisible = !it.isHintVisible) }
    }

    fun showHint() {
        _uiState.update { it.copy(isHintVisible = true) }
    }

    fun recordSandboxPitch(pitchResult: String) {
        _uiState.update { state ->
            if (state.isCompleted) return@update state
            val gs = state.gameState
            val nextState = when (pitchResult) {
                "ボール" -> gs.copy(
                    balls = (gs.balls + 1).coerceAtMost(3),
                    pitcherPitchCount = gs.pitcherPitchCount + 1
                )
                "ストライク" -> gs.copy(
                    strikes = (gs.strikes + 1).coerceAtMost(2),
                    pitcherPitchCount = gs.pitcherPitchCount + 1
                )
                "ファウル" -> gs.copy(
                    strikes = if (gs.strikes < 2) gs.strikes + 1 else 2,
                    pitcherPitchCount = gs.pitcherPitchCount + 1
                )
                else -> gs
            }
            state.copy(gameState = nextState)
        }
    }

    fun submitPlayResult(input: PlayResultInput) {
        val current = _uiState.value
        if (current.isCompleted) return
        val attempt = ScoreTrainingEvaluator.buildAttemptFromPlayResult(input, current.gameState)
        evaluateAndApply(attempt)
    }

    fun submitRunnerEvent(input: RunnerEventInput) {
        val current = _uiState.value
        if (current.isCompleted) return
        val attempt = ScoreTrainingEvaluator.buildAttemptFromRunnerEvent(input, current.gameState)
        evaluateAndApply(attempt)
    }

    fun submitStrikeout(detail: String) {
        val current = _uiState.value
        if (current.isCompleted) return
        val attempt = ScoreTrainingEvaluator.buildAttemptFromStrikeout(detail, current.gameState)
        evaluateAndApply(attempt)
    }

    fun submitSubstitution(type: TrainingSubstitutionType) {
        val current = _uiState.value
        if (current.isCompleted) return
        val attempt = ScoreTrainingEvaluator.buildAttemptFromSubstitution(type, current.gameState)
        evaluateAndApply(attempt)
    }

    fun retryCurrentPlay() {
        _uiState.update { state ->
            val baseState = if (state.currentPlayIndex == 0) {
                state.scenario.initialState
            } else {
                state.scenario.plays[state.currentPlayIndex - 1].stateAfter
            }
            state.copy(
                gameState = baseState,
                lastEvaluation = null,
                lastAttemptWasCorrect = false
            )
        }
    }

    fun revealAnswerAndAdvance() {
        _uiState.update { state ->
            val play = state.currentPlay ?: return@update state
            val record = TrainingCompletedPlayRecord(
                playNumber = play.playNumber,
                resultLabel = play.expected.primaryDetail,
                notation = play.expected.notation,
                explanation = play.expected.explanation,
                revealedByAnswer = true
            )
            advanceToNext(
                state = state,
                play = play,
                record = record,
                eval = TrainingEvalResult(
                    isCorrect = true,
                    diffs = emptyList(),
                    userSummary = "答えを確認",
                    expectedSummary = play.expected.primaryDetail,
                    notation = play.expected.notation,
                    explanation = play.expected.explanation,
                    hint = play.expected.hint
                )
            )
        }
    }

    fun restartScenario() {
        _uiState.value = ScoreTrainingUiState(
            scenario = scenario,
            gameState = scenario.initialState
        )
    }

    private fun evaluateAndApply(attempt: TrainingPlayAttempt) {
        _uiState.update { state ->
            val play = state.currentPlay ?: return@update state
            val eval = ScoreTrainingEvaluator.evaluatePlay(play.expected, attempt)
            if (eval.isCorrect) {
                val record = TrainingCompletedPlayRecord(
                    playNumber = play.playNumber,
                    resultLabel = play.expected.primaryDetail,
                    notation = play.expected.notation,
                    explanation = play.expected.explanation,
                    revealedByAnswer = false
                )
                advanceToNext(state, play, record, eval)
            } else {
                state.copy(
                    lastEvaluation = eval,
                    lastAttemptWasCorrect = false
                )
            }
        }
    }

    private fun advanceToNext(
        state: ScoreTrainingUiState,
        play: TrainingScenarioPlay,
        record: TrainingCompletedPlayRecord,
        eval: TrainingEvalResult
    ): ScoreTrainingUiState {
        val nextIndex = state.currentPlayIndex + 1
        val completed = nextIndex >= state.scenario.totalPlays
        return state.copy(
            currentPlayIndex = if (completed) state.currentPlayIndex else nextIndex,
            gameState = play.stateAfter,
            lastEvaluation = eval,
            lastAttemptWasCorrect = true,
            isHintVisible = false,
            completedRecords = state.completedRecords + record,
            isCompleted = completed
        )
    }
}

class ScoreTrainingViewModelFactory(
    private val scenarioId: String
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ScoreTrainingViewModel(scenarioId) as T
    }
}
