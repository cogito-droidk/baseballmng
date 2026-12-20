package com.example.baseballscoresheet.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.ui.PositionUtils
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class LineupValidationResult(
    val missingPositions: List<String>,
    val missingOrders: List<Int>
) {
    val isDraft: Boolean get() = missingPositions.isNotEmpty() || missingOrders.isNotEmpty()
}

/**
 * スタメン検討シミュレーター画面のバリデーション・永続化・データ購読を集約する ViewModel。
 */
class LineupSimulatorViewModel(
    private val repository: DataRepository
) : ViewModel() {

    val teams = repository.teams
    val players = repository.players
    val lineups = repository.lineups
    val lineupPlans = repository.lineupPlans
    val seasonPlayers = repository.seasonPlayers
    val teamDivisions = repository.teamDivisions
    val appSettings = repository.appSettings
    val presets = repository.presets
    val attendanceRecords = repository.attendanceRecords

    fun validateStarters(
        lineups: List<GameLineup>,
        isTeeBall: Boolean,
        isTossBall: Boolean,
        useDH: Boolean
    ): LineupValidationResult {
        val starters = lineups.filter { it.isStarter }
        val maxBattingOrder = if (isTeeBall || isTossBall) 10 else 9
        val requiredPositions = when {
            isTeeBall -> PositionUtils.teeBallPositions
            isTossBall -> PositionUtils.tossBallPositions
            else -> PositionUtils.standardPositions
        }
        val missingPositions = requiredPositions.filter { pos -> starters.none { it.position == pos } }
        val missingOrders = (1..maxBattingOrder).filter { o -> starters.none { it.battingOrder == o } }
        return LineupValidationResult(
            missingPositions = missingPositions,
            missingOrders = missingOrders
        )
    }

    suspend fun saveSimulatorLineup(
        lineups: List<GameLineup>,
        subSteps: List<SubStep>,
        currentPlan: LineupPlan?,
        isTeeBall: Boolean,
        isTossBall: Boolean,
        useDH: Boolean,
        plannedInnings: Int,
        divisionId: Long?
    ): LineupValidationResult {
        val validation = validateStarters(
            lineups = lineups,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            useDH = useDH
        )
        repository.insertLineups(lineups)
        val jsonNotes = Json.encodeToString(subSteps)
        currentPlan?.let { plan ->
            repository.insertLineupPlan(
                plan.copy(
                    subNotes = jsonNotes,
                    isTeeBall = isTeeBall,
                    isTossBall = isTossBall,
                    plannedInnings = plannedInnings,
                    divisionId = divisionId
                )
            )
        }
        return validation
    }

    suspend fun updatePlanTitle(plan: LineupPlan, newTitle: String) {
        repository.insertLineupPlan(plan.copy(title = newTitle.trim()))
    }

    companion object {
        fun provideFactory(repository: DataRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LineupSimulatorViewModel(repository) as T
                }
            }
    }
}
