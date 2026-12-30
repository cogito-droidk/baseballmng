package com.example.baseballscoresheet.ui.dispatch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DispatchLogic
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.TeamVehicle
import com.example.baseballscoresheet.data.VehicleAssignment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DispatchPlanEditUiState(
    val date: String = "",
    val title: String = "",
    val selectedSeasonId: Long? = null,
    val selectedDivisionId: Long? = null,
    val destination: String = "",
    val meetingTime: String = "",
    val meetingPlace: String = "",
    val note: String = "",
    val assignments: List<VehicleAssignment> = emptyList(),
    val selfArrivalPlayerIds: List<Long> = emptyList(),
    val selfArrivalCoachIds: List<Long> = emptyList(),
    val participatingPlayerIds: Set<Long>? = null,
    val participatingCoachIds: Set<Long>? = null,
    val priorityVehicleIds: Set<Long> = emptySet(),
    val presentCoachIds: Set<Long> = emptySet(),
    val isSyncedFromRepo: Boolean = false
)

data class DispatchAttendanceApplyResult(
    val playerCount: Int,
    val coachCount: Int,
    val priorityVehicleCount: Int
)

/**
 * 配車計画の作成・編集画面の状態管理およびビジネスロジックを担う ViewModel。
 */
class DispatchPlanEditViewModel(
    private val repository: DataRepository,
    private val planId: Long,
    private val isCopy: Boolean,
    private val todayStr: String = DispatchLogic.todayDateString()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        initialStateFrom(
            existingPlan = if (planId == 0L) null else repository.dispatchPlans.value.find { it.id == planId },
            defaultSeasonId = null
        )
    )
    val uiState: StateFlow<DispatchPlanEditUiState> = _uiState.asStateFlow()
    private var baselineState: DispatchPlanEditUiState = _uiState.value

    private fun initialStateFrom(
        existingPlan: DispatchPlan?,
        defaultSeasonId: Long?
    ): DispatchPlanEditUiState {
        return DispatchPlanEditUiState(
            date = when {
                existingPlan == null -> todayStr
                isCopy -> todayStr
                else -> existingPlan.date
            },
            title = when {
                existingPlan == null -> ""
                isCopy -> if (existingPlan.title.isBlank()) "" else "${existingPlan.title} (コピー)"
                else -> existingPlan.title
            },
            selectedSeasonId = existingPlan?.seasonId ?: defaultSeasonId,
            selectedDivisionId = existingPlan?.divisionId,
            destination = existingPlan?.destination.orEmpty(),
            meetingTime = existingPlan?.meetingTime.orEmpty(),
            meetingPlace = existingPlan?.meetingPlace.orEmpty(),
            note = existingPlan?.note.orEmpty(),
            assignments = existingPlan?.assignments.orEmpty(),
            selfArrivalPlayerIds = existingPlan?.selfArrivalPlayerIds.orEmpty(),
            selfArrivalCoachIds = existingPlan?.selfArrivalCoachIds.orEmpty(),
            isSyncedFromRepo = existingPlan != null
        )
    }

    fun syncFromExistingPlanIfNeeded(
        existingPlan: DispatchPlan?,
        defaultSeasonId: Long?
    ) {
        val current = _uiState.value
        if (current.selectedSeasonId == null && defaultSeasonId != null && existingPlan == null) {
            _uiState.update { it.copy(selectedSeasonId = defaultSeasonId) }
            if (baselineState == current) {
                baselineState = _uiState.value
            }
            return
        }
        if (!current.isSyncedFromRepo && existingPlan != null && !hasUnsavedChanges(current)) {
            val synced = initialStateFrom(existingPlan, defaultSeasonId)
            _uiState.value = synced
            baselineState = synced
        }
    }

    fun hasUnsavedChanges(state: DispatchPlanEditUiState = _uiState.value): Boolean {
        return state.copy(isSyncedFromRepo = false, presentCoachIds = emptySet()) !=
            baselineState.copy(isSyncedFromRepo = false, presentCoachIds = emptySet())
    }

    fun updateDate(value: String) = _uiState.update { it.copy(date = value) }
    fun updateTitle(value: String) = _uiState.update { it.copy(title = value) }
    fun updateSelectedSeasonId(value: Long?) = _uiState.update { it.copy(selectedSeasonId = value) }
    fun updateSelectedDivisionId(value: Long?) = _uiState.update { it.copy(selectedDivisionId = value) }
    fun updateDestination(value: String) = _uiState.update { it.copy(destination = value) }
    fun updateMeetingTime(value: String) = _uiState.update { it.copy(meetingTime = value) }
    fun updateMeetingPlace(value: String) = _uiState.update { it.copy(meetingPlace = value) }
    fun updateNote(value: String) = _uiState.update { it.copy(note = value) }

    fun addRegisteredVehicle(
        vehicle: TeamVehicle,
        coachesById: Map<Long, Coach>,
        effectiveParticipatingIds: List<Long>
    ) {
        _uiState.update { state ->
            if (state.assignments.any { it.vehicleId == vehicle.id }) {
                return@update state
            }
            val alreadyPlaced = state.assignments.flatMap { it.playerIds }.toSet() + state.selfArrivalPlayerIds.toSet()
            val newAssign = DispatchLogic.createAssignmentForVehicle(
                vehicle = vehicle,
                coachesById = coachesById,
                participatingPlayerIds = effectiveParticipatingIds.toSet(),
                alreadyPlacedOrSelfIds = alreadyPlaced,
                presentCoachIds = state.presentCoachIds
            )
            state.copy(assignments = state.assignments + newAssign)
        }
    }

    fun addTempVehicle(name: String, driverName: String, overrideCapacity: Int? = null) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        val safeOverride = overrideCapacity?.coerceIn(
            DispatchLogic.MIN_TEMP_CAPACITY,
            DispatchLogic.MAX_TEMP_CAPACITY
        )
        _uiState.update { state ->
            state.copy(
                assignments = state.assignments + VehicleAssignment(
                    vehicleId = null,
                    vehicleName = trimmedName,
                    driverName = driverName.trim(),
                    overrideCapacity = safeOverride
                )
            )
        }
    }

    fun removeAssignment(index: Int) {
        _uiState.update { state ->
            if (index !in state.assignments.indices) return@update state
            state.copy(assignments = state.assignments.filterIndexed { i, _ -> i != index })
        }
    }

    fun updateAssignment(index: Int, transform: (VehicleAssignment) -> VehicleAssignment) {
        _uiState.update { state ->
            if (index !in state.assignments.indices) return@update state
            val updated = state.assignments.toMutableList()
            updated[index] = transform(updated[index])
            state.copy(assignments = updated)
        }
    }

    fun addGuestRider(carIndex: Int, guestName: String) {
        val trimmed = guestName.trim()
        if (trimmed.isEmpty()) return
        updateAssignment(carIndex) { it.copy(guestRiders = it.guestRiders + trimmed) }
    }

    fun removeGuestRider(carIndex: Int, guestIndex: Int) {
        updateAssignment(carIndex) { current ->
            if (guestIndex !in current.guestRiders.indices) current
            else current.copy(guestRiders = current.guestRiders.filterIndexed { i, _ -> i != guestIndex })
        }
    }

    fun updateDriverName(carIndex: Int, driverName: String) {
        updateAssignment(carIndex) { it.copy(driverName = driverName.trim()) }
    }

    fun togglePlayerInTarget(playerId: Long, targetIdx: Int) {
        _uiState.update { state ->
            if (targetIdx == -1) {
                if (playerId in state.selfArrivalPlayerIds) {
                    state.copy(selfArrivalPlayerIds = state.selfArrivalPlayerIds.filterNot { it == playerId })
                } else {
                    val cleanedAssignments = state.assignments.map { a ->
                        if (playerId in a.playerIds) a.copy(playerIds = a.playerIds.filterNot { it == playerId }) else a
                    }
                    state.copy(
                        assignments = cleanedAssignments,
                        selfArrivalPlayerIds = (state.selfArrivalPlayerIds + playerId).distinct()
                    )
                }
            } else if (targetIdx in state.assignments.indices) {
                val current = state.assignments[targetIdx]
                if (playerId in current.playerIds) {
                    val updated = state.assignments.toMutableList()
                    updated[targetIdx] = current.copy(playerIds = current.playerIds.filterNot { it == playerId })
                    state.copy(assignments = updated)
                } else {
                    val updated = state.assignments.mapIndexed { idx, a ->
                        when {
                            idx == targetIdx -> a.copy(playerIds = (a.playerIds + playerId).distinct())
                            playerId in a.playerIds -> a.copy(playerIds = a.playerIds.filterNot { it == playerId })
                            else -> a
                        }
                    }
                    state.copy(
                        assignments = updated,
                        selfArrivalPlayerIds = state.selfArrivalPlayerIds.filterNot { it == playerId }
                    )
                }
            } else {
                state
            }
        }
    }

    fun toggleCoachInTarget(coachId: Long, targetIdx: Int) {
        _uiState.update { state ->
            if (targetIdx == -1) {
                if (coachId in state.selfArrivalCoachIds) {
                    state.copy(selfArrivalCoachIds = state.selfArrivalCoachIds.filterNot { it == coachId })
                } else {
                    val cleanedAssignments = state.assignments.map { a ->
                        if (coachId in a.coachIds) a.copy(coachIds = a.coachIds.filterNot { it == coachId }) else a
                    }
                    state.copy(
                        assignments = cleanedAssignments,
                        selfArrivalCoachIds = (state.selfArrivalCoachIds + coachId).distinct()
                    )
                }
            } else if (targetIdx in state.assignments.indices) {
                val current = state.assignments[targetIdx]
                if (coachId in current.coachIds) {
                    val updated = state.assignments.toMutableList()
                    updated[targetIdx] = current.copy(coachIds = current.coachIds.filterNot { it == coachId })
                    state.copy(assignments = updated)
                } else {
                    val updated = state.assignments.mapIndexed { idx, a ->
                        when {
                            idx == targetIdx -> a.copy(coachIds = (a.coachIds + coachId).distinct())
                            coachId in a.coachIds -> a.copy(coachIds = a.coachIds.filterNot { it == coachId })
                            else -> a
                        }
                    }
                    state.copy(
                        assignments = updated,
                        selfArrivalCoachIds = state.selfArrivalCoachIds.filterNot { it == coachId }
                    )
                }
            } else {
                state
            }
        }
    }

    fun applyAutoAssign(
        mode: DispatchLogic.AutoAssignMode,
        participatingPlayerIds: List<Long>,
        playersById: Map<Long, Player>,
        vehiclesById: Map<Long, TeamVehicle>
    ): Int {
        val state = _uiState.value
        if (state.assignments.isEmpty()) return 0
        val result = DispatchLogic.autoAssignPlayers(
            assignments = state.assignments,
            participatingPlayerIds = participatingPlayerIds,
            selfArrivalPlayerIds = state.selfArrivalPlayerIds,
            playersById = playersById,
            vehiclesById = vehiclesById,
            mode = mode
        )
        _uiState.update {
            it.copy(
                assignments = result.assignments,
                selfArrivalPlayerIds = result.sanitizedSelfArrivalPlayerIds
            )
        }
        return result.unassignedPlayerIds.size
    }

    fun resetNonFamilyAssignments(vehiclesById: Map<Long, TeamVehicle>) {
        _uiState.update { state ->
            state.copy(
                assignments = state.assignments.map { a ->
                    val v = a.vehicleId?.let { vehiclesById[it] }
                    val familySet = v?.familyPlayerIds?.toSet().orEmpty()
                    a.copy(playerIds = a.playerIds.filter { it in familySet })
                }
            )
        }
    }

    fun applyParticipatingPlayers(workingSet: Set<Long>) {
        _uiState.update { state ->
            state.copy(
                participatingPlayerIds = workingSet,
                assignments = state.assignments.map { a ->
                    a.copy(playerIds = a.playerIds.filter { it in workingSet })
                },
                selfArrivalPlayerIds = state.selfArrivalPlayerIds.filter { it in workingSet }
            )
        }
    }

    fun applyAttendanceRecord(
        record: AttendanceRecord,
        eligibleVehicles: List<TeamVehicle>,
        coachesById: Map<Long, Coach>
    ): DispatchAttendanceApplyResult {
        val result = DispatchLogic.resolveFromAttendance(
            record = record,
            eligibleVehicles = eligibleVehicles,
            coachesById = coachesById
        )
        val presentSet = result.participatingPlayerIds.toSet()
        val presentCoachSet = result.participatingCoachIds.toSet()
        _uiState.update { state ->
            state.copy(
                participatingPlayerIds = presentSet,
                participatingCoachIds = presentCoachSet,
                priorityVehicleIds = result.priorityVehicleIds,
                presentCoachIds = presentCoachSet,
                assignments = state.assignments.map { a ->
                    a.copy(
                        playerIds = a.playerIds.filter { it in presentSet },
                        coachIds = a.coachIds.filter { it in presentCoachSet }
                    )
                },
                selfArrivalPlayerIds = state.selfArrivalPlayerIds.filter { it in presentSet },
                selfArrivalCoachIds = state.selfArrivalCoachIds.filter { it in presentCoachSet }
            )
        }
        return DispatchAttendanceApplyResult(
            playerCount = result.participatingPlayerIds.size,
            coachCount = result.participatingCoachIds.size,
            priorityVehicleCount = result.priorityVehicleIds.size
        )
    }

    fun buildCurrentPlan(
        activeTeamId: Long,
        targetId: Long = if (planId == 0L || isCopy) 0L else planId
    ): DispatchPlan {
        val s = _uiState.value
        return DispatchPlan(
            id = targetId,
            teamId = activeTeamId,
            seasonId = s.selectedSeasonId,
            divisionId = s.selectedDivisionId,
            date = s.date.trim().ifEmpty { todayStr },
            title = s.title.trim(),
            destination = s.destination.trim(),
            meetingTime = s.meetingTime.trim(),
            meetingPlace = s.meetingPlace.trim(),
            note = s.note.trim(),
            assignments = s.assignments,
            selfArrivalPlayerIds = s.selfArrivalPlayerIds.distinct(),
            selfArrivalCoachIds = s.selfArrivalCoachIds.distinct(),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun savePlan(activeTeamId: Long): DispatchPlan {
        val plan = buildCurrentPlan(activeTeamId = activeTeamId)
        repository.insertDispatchPlan(plan)
        baselineState = _uiState.value
        return plan
    }

    companion object {
        fun provideFactory(
            repository: DataRepository,
            planId: Long,
            isCopy: Boolean
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DispatchPlanEditViewModel(
                    repository = repository,
                    planId = planId,
                    isCopy = isCopy
                ) as T
            }
        }
    }
}
