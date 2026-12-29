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
    val missingOrders: List<Int>,
    val duplicateOrders: List<Int> = emptyList(),
    val duplicatePositions: List<String> = emptyList(),
    val duplicatePlayerIds: List<Long> = emptyList()
) {
    val isDraft: Boolean
        get() = missingPositions.isNotEmpty() ||
            missingOrders.isNotEmpty() ||
            duplicateOrders.isNotEmpty() ||
            duplicatePositions.isNotEmpty() ||
            duplicatePlayerIds.isNotEmpty()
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
    val games = repository.games
    val pitchRecords = repository.pitchRecords

    fun validateStarters(
        lineups: List<GameLineup>,
        isTeeBall: Boolean,
        isTossBall: Boolean,
        useDH: Boolean,
        customMaxBattingOrder: Int? = null
    ): LineupValidationResult {
        val starters = lineups.filter { it.isStarter }
        val minOrder = minBattingOrder(isTeeBall, isTossBall)
        val maxBattingOrder = (customMaxBattingOrder ?: minOrder).coerceIn(minOrder, MAX_BATTING_ORDER)
        val requiredPositions = when {
            isTeeBall -> PositionUtils.teeBallPositions
            isTossBall -> PositionUtils.tossBallPositions
            useDH -> PositionUtils.standardPositions + "ＤＨ"
            else -> PositionUtils.standardPositions
        }
        val missingPositions = requiredPositions.filter { pos -> starters.none { it.position == pos } }
        val missingOrders = (1..maxBattingOrder).filter { o -> starters.none { it.battingOrder == o } }
        val duplicateOrders = starters
            .map { it.battingOrder }
            .filter { it > 0 }
            .groupingBy { it }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        val duplicatePositions = starters
            .map { it.position }
            .filter { it.isNotBlank() && it != "未設定" }
            .groupingBy { it }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        val duplicatePlayerIds = starters
            .map { it.playerId }
            .groupingBy { it }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        return LineupValidationResult(
            missingPositions = missingPositions,
            missingOrders = missingOrders,
            duplicateOrders = duplicateOrders,
            duplicatePositions = duplicatePositions,
            duplicatePlayerIds = duplicatePlayerIds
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
        val planId = currentPlan?.id ?: lineups.firstOrNull()?.gameId
        if (planId != null) {
            repository.insertPlanLineups(planId, lineups)
        }
        val simJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val jsonNotes = simJson.encodeToString(subSteps)
        currentPlan?.let { plan ->
            repository.insertLineupPlan(
                plan.copy(
                    subNotes = jsonNotes,
                    isTeeBall = isTeeBall,
                    isTossBall = isTossBall,
                    useDH = useDH,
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
        const val MIN_BATTING_ORDER_STANDARD = 9
        const val MIN_BATTING_ORDER_TEN = 10
        const val MAX_BATTING_ORDER = 15

        fun minBattingOrder(isTeeBall: Boolean, isTossBall: Boolean): Int =
            if (isTeeBall || isTossBall) MIN_BATTING_ORDER_TEN else MIN_BATTING_ORDER_STANDARD

        fun maxFieldersFor(isTeeBall: Boolean, isTossBall: Boolean): Int =
            if (isTeeBall || isTossBall) 10 else 9

        fun resolveBattingOrderModeLabel(
            orderCount: Int,
            isTeeBall: Boolean,
            isTossBall: Boolean
        ): String = when {
            isTeeBall || isTossBall -> if (orderCount <= 10) "10人守備" else "全員打ち"
            orderCount <= 9 -> "標準"
            orderCount == 10 -> "10人打ち(EP)"
            else -> "全員打ち"
        }

        fun provideFactory(repository: DataRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LineupSimulatorViewModel(repository) as T
                }
            }
    }
}
