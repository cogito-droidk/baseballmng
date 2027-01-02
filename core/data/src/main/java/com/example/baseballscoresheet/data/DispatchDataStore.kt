package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DispatchDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val vehiclesFile = store.file("team_vehicles.json")
    private val seasonVehiclesFile = store.file("season_vehicles.json")
    private val dispatchPlansFile = store.file("dispatch_plans.json")

    private val _vehicles = MutableStateFlow<List<TeamVehicle>>(emptyList())
    val vehicles: StateFlow<List<TeamVehicle>> = _vehicles.asStateFlow()

    private val _seasonVehicles = MutableStateFlow<List<SeasonVehicle>>(emptyList())
    val seasonVehicles: StateFlow<List<SeasonVehicle>> = _seasonVehicles.asStateFlow()

    private val _dispatchPlans = MutableStateFlow<List<DispatchPlan>>(emptyList())
    val dispatchPlans: StateFlow<List<DispatchPlan>> = _dispatchPlans.asStateFlow()

    fun loadAll() {
        _vehicles.value = store.readList(vehiclesFile)
        _seasonVehicles.value = store.readList(seasonVehiclesFile)
        _dispatchPlans.value = store.readList(dispatchPlansFile)
    }

    suspend fun insertVehicle(
        vehicle: TeamVehicle,
        currentSeasonIdForTeam: (Long) -> Long?,
        syncCurrentSeason: Boolean = true
    ): Long = withContext(ioDispatcher) {
        mutex.withLock {
            val newId = if (vehicle.id > 0L) {
                vehicle.id
            } else {
                System.currentTimeMillis().coerceAtLeast((_vehicles.value.maxOfOrNull { it.id } ?: 0L) + 1L)
            }
            val normalized = vehicle.copy(
                id = newId,
                name = vehicle.name.trim(),
                normalCapacity = vehicle.normalCapacity.coerceIn(0, 20),
                luggageCapacity = vehicle.luggageCapacity.coerceIn(0, 20),
                familyPlayerIds = vehicle.familyPlayerIds.distinct(),
                divisionIds = vehicle.divisionIds.distinct().sorted()
            )
            val prevVehicles = _vehicles.value
            val prevSv = _seasonVehicles.value
            val updated = (prevVehicles.filterNot { it.id == newId } + normalized)
                .sortedWith(compareBy<TeamVehicle> { it.name }.thenBy { it.id })
            if (!store.writeList(vehiclesFile, updated)) return@withLock newId

            val currentSeasonId = if (syncCurrentSeason) currentSeasonIdForTeam(normalized.teamId) else null
            if (currentSeasonId != null) {
                val sv = SeasonVehicle(
                    seasonId = currentSeasonId,
                    vehicleId = newId,
                    isActive = normalized.isActive,
                    divisionIds = normalized.divisionIds
                )
                val updatedSv = prevSv.filterNot {
                    it.seasonId == currentSeasonId && it.vehicleId == newId
                } + sv
                if (!store.writeList(seasonVehiclesFile, updatedSv)) {
                    store.writeList(vehiclesFile, prevVehicles)
                    return@withLock newId
                }
                _vehicles.value = updated
                _seasonVehicles.value = updatedSv
            } else {
                _vehicles.value = updated
            }
            newId
        }
    }

    suspend fun deleteVehicle(vehicleId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevVehicles = _vehicles.value
            val prevSv = _seasonVehicles.value
            val prevPlans = _dispatchPlans.value

            val remaining = prevVehicles.filterNot { it.id == vehicleId }
            val remainingSv = prevSv.filterNot { it.vehicleId == vehicleId }
            val updatedPlans = prevPlans.map { plan ->
                val newAssignments = plan.assignments.map { a ->
                    if (a.vehicleId == vehicleId) a.copy(vehicleId = null) else a
                }
                if (newAssignments != plan.assignments) plan.copy(assignments = newAssignments) else plan
            }

            commitThreeLists(
                vehicles = remaining.takeIf { it.size != prevVehicles.size },
                seasonVehicles = remainingSv.takeIf { it.size != prevSv.size },
                dispatchPlans = updatedPlans.takeIf { it != prevPlans }
            )
        }
    }

    suspend fun deleteByTeam(teamId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevVehicles = _vehicles.value
            val prevSv = _seasonVehicles.value
            val prevPlans = _dispatchPlans.value

            val removedVehicleIds = prevVehicles.filter { it.teamId == teamId }.map { it.id }.toSet()
            val remainingVehicles = prevVehicles.filterNot { it.teamId == teamId }
            val remainingSv = prevSv.filterNot { it.vehicleId in removedVehicleIds }
            val remainingPlans = prevPlans.filterNot { it.teamId == teamId }

            commitThreeLists(
                vehicles = remainingVehicles.takeIf { it.size != prevVehicles.size },
                seasonVehicles = remainingSv.takeIf { it.size != prevSv.size },
                dispatchPlans = remainingPlans.takeIf { it.size != prevPlans.size }
            )
        }
    }

    suspend fun removePlayerReference(playerId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevVehicles = _vehicles.value
            val prevPlans = _dispatchPlans.value

            val updatedVehicles = prevVehicles.map { v ->
                if (playerId in v.familyPlayerIds) v.copy(familyPlayerIds = v.familyPlayerIds.filterNot { it == playerId }) else v
            }
            val updatedPlans = prevPlans.map { plan ->
                val nextSelf = plan.selfArrivalPlayerIds.filterNot { it == playerId }
                val nextAssignments = plan.assignments.map { a ->
                    if (playerId in a.playerIds) a.copy(playerIds = a.playerIds.filterNot { it == playerId }) else a
                }
                if (nextSelf != plan.selfArrivalPlayerIds || nextAssignments != plan.assignments) {
                    plan.copy(selfArrivalPlayerIds = nextSelf, assignments = nextAssignments)
                } else {
                    plan
                }
            }

            commitThreeLists(
                vehicles = updatedVehicles.takeIf { it != prevVehicles },
                seasonVehicles = null,
                dispatchPlans = updatedPlans.takeIf { it != prevPlans }
            )
        }
    }

    suspend fun removeCoachReference(coachId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevPlans = _dispatchPlans.value
            val updatedPlans = prevPlans.map { plan ->
                val nextSelf = plan.selfArrivalCoachIds.filterNot { it == coachId }
                val nextAssignments = plan.assignments.map { a ->
                    if (coachId in a.coachIds) a.copy(coachIds = a.coachIds.filterNot { it == coachId }) else a
                }
                if (nextSelf != plan.selfArrivalCoachIds || nextAssignments != plan.assignments) {
                    plan.copy(selfArrivalCoachIds = nextSelf, assignments = nextAssignments)
                } else {
                    plan
                }
            }
            if (updatedPlans != prevPlans) {
                store.commitList(dispatchPlansFile, _dispatchPlans, updatedPlans)
            }
        }
    }

    suspend fun upsertSeasonVehicle(
        seasonVehicle: SeasonVehicle,
        isCurrentSeason: (Long) -> Boolean
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val normalized = seasonVehicle.copy(
                divisionIds = seasonVehicle.divisionIds.distinct().sorted()
            )
            val updatedSv = _seasonVehicles.value.filterNot {
                it.seasonId == normalized.seasonId && it.vehicleId == normalized.vehicleId
            } + normalized
            val updatedVehicles = if (isCurrentSeason(normalized.seasonId)) {
                _vehicles.value.map { v -> if (v.id == normalized.vehicleId) v.withSeason(normalized) else v }
            } else null

            commitThreeLists(
                vehicles = updatedVehicles,
                seasonVehicles = updatedSv,
                dispatchPlans = null
            )
        }
    }

    suspend fun insertDispatchPlan(
        plan: DispatchPlan,
        currentMyTeamSeasonId: () -> Long?
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _dispatchPlans.value.find { it.id == plan.id }
            val resolvedId = if (plan.id > 0L) {
                plan.id
            } else {
                System.currentTimeMillis().coerceAtLeast((_dispatchPlans.value.maxOfOrNull { it.id } ?: 0L) + 1L)
            }
            val resolvedPlan = plan.copy(
                id = resolvedId,
                seasonId = if (existing == null && plan.seasonId == null) currentMyTeamSeasonId() else plan.seasonId,
                title = plan.title.trim(),
                destination = plan.destination.trim(),
                meetingTime = plan.meetingTime.trim(),
                meetingPlace = plan.meetingPlace.trim(),
                note = plan.note.trim(),
                selfArrivalPlayerIds = plan.selfArrivalPlayerIds.distinct(),
                updatedAt = System.currentTimeMillis()
            )
            val current = _dispatchPlans.value.filterNot { it.id == resolvedPlan.id } + resolvedPlan
            val sorted = sortPlans(current)
            store.commitList(dispatchPlansFile, _dispatchPlans, sorted)
        }
    }

    suspend fun deleteDispatchPlan(planId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remaining = _dispatchPlans.value.filterNot { it.id == planId }
            if (remaining.size == _dispatchPlans.value.size) return@withLock
            store.commitList(dispatchPlansFile, _dispatchPlans, remaining)
        }
    }

    suspend fun seedVehiclesForSeason(teamId: Long, seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val seeded = _vehicles.value
                .filter { it.teamId == teamId }
                .map { v ->
                    SeasonVehicle(
                        seasonId = seasonId,
                        vehicleId = v.id,
                        isActive = v.isActive,
                        divisionIds = v.divisionIds
                    )
                }
            val seededKeys = seeded.map { it.seasonId to it.vehicleId }.toSet()
            val updated = _seasonVehicles.value.filterNot { (it.seasonId to it.vehicleId) in seededKeys } + seeded
            store.commitList(seasonVehiclesFile, _seasonVehicles, updated)
        }
    }

    suspend fun syncVehiclesForSeason(teamId: Long, seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val svMap = _seasonVehicles.value
                .filter { it.seasonId == seasonId }
                .associateBy { it.vehicleId }
            var changed = false
            val updatedVehicles = _vehicles.value.map { v ->
                if (v.teamId != teamId) {
                    v
                } else {
                    val sv = svMap[v.id]
                    val next = if (sv != null) {
                        v.withSeason(sv)
                    } else {
                        v.copy(isActive = false)
                    }
                    if (next != v) changed = true
                    next
                }
            }
            if (changed) {
                store.commitList(vehiclesFile, _vehicles, updatedVehicles)
            }
        }
    }

    suspend fun copyVehiclesForSeason(
        sourceSeasonId: Long,
        newSeasonId: Long,
        newSeasonPlayers: List<SeasonPlayer>,
        deactivateGraduated: Boolean
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val sourceVehicles = _seasonVehicles.value.filter { it.seasonId == sourceSeasonId }
            val vehiclesById = _vehicles.value.associateBy { it.id }
            val copiedVehicles = SeasonLogic.buildCopiedSeasonVehicles(
                newSeasonId = newSeasonId,
                sourceVehicles = sourceVehicles,
                vehiclesById = vehiclesById,
                newSeasonPlayers = newSeasonPlayers,
                deactivateGraduated = deactivateGraduated
            )
            val copiedKeys = copiedVehicles.map { it.seasonId to it.vehicleId }.toSet()
            val allSv = _seasonVehicles.value.filterNot { (it.seasonId to it.vehicleId) in copiedKeys } + copiedVehicles
            store.commitList(seasonVehiclesFile, _seasonVehicles, allSv)
        }
    }

    suspend fun deleteSeasonVehicles(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remainingSv = _seasonVehicles.value.filter { it.seasonId != seasonId }
            store.commitList(seasonVehiclesFile, _seasonVehicles, remainingSv)
        }
    }

    suspend fun removeDivisionReference(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevVehicles = _vehicles.value
            val prevSv = _seasonVehicles.value
            val prevPlans = _dispatchPlans.value
            val updatedVehicles = prevVehicles.map { v ->
                if (divisionId in v.divisionIds) v.copy(divisionIds = v.divisionIds.filterNot { it == divisionId }) else v
            }
            val updatedSv = prevSv.map { sv ->
                if (divisionId in sv.divisionIds) sv.copy(divisionIds = sv.divisionIds.filterNot { it == divisionId }) else sv
            }
            val updatedPlans = prevPlans.map { dp ->
                if (dp.divisionId == divisionId) dp.copy(divisionId = null) else dp
            }
            commitThreeLists(
                vehicles = updatedVehicles.takeIf { it != prevVehicles },
                seasonVehicles = updatedSv.takeIf { it != prevSv },
                dispatchPlans = updatedPlans.takeIf { it != prevPlans }
            )
        }
    }

    suspend fun removeSeasonReference(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevSv = _seasonVehicles.value
            val prevPlans = _dispatchPlans.value
            val remainingSv = prevSv.filter { it.seasonId != seasonId }
            val updatedPlans = prevPlans.map { dp ->
                if (dp.seasonId == seasonId) dp.copy(seasonId = null) else dp
            }
            commitThreeLists(
                vehicles = null,
                seasonVehicles = remainingSv.takeIf { it.size != prevSv.size },
                dispatchPlans = updatedPlans.takeIf { it != prevPlans }
            )
        }
    }

    private fun commitThreeLists(
        vehicles: List<TeamVehicle>?,
        seasonVehicles: List<SeasonVehicle>?,
        dispatchPlans: List<DispatchPlan>?
    ): Boolean {
        val prevVehicles = _vehicles.value
        val prevSv = _seasonVehicles.value
        val prevPlans = _dispatchPlans.value
        val rollbacks = mutableListOf<() -> Unit>()
        var ok = true
        if (vehicles != null) {
            ok = store.writeList(vehiclesFile, vehicles)
            if (ok) rollbacks.add { store.writeList(vehiclesFile, prevVehicles) }
        }
        if (ok && seasonVehicles != null) {
            ok = store.writeList(seasonVehiclesFile, seasonVehicles)
            if (ok) rollbacks.add { store.writeList(seasonVehiclesFile, prevSv) }
        }
        if (ok && dispatchPlans != null) {
            ok = store.writeList(dispatchPlansFile, dispatchPlans)
        }
        if (ok) {
            if (vehicles != null) _vehicles.value = vehicles
            if (seasonVehicles != null) _seasonVehicles.value = seasonVehicles
            if (dispatchPlans != null) _dispatchPlans.value = dispatchPlans
        } else {
            rollbacks.asReversed().forEach { it() }
        }
        return ok
    }

    suspend fun replaceFromBackup(
        vehicles: List<TeamVehicle>,
        seasonVehicles: List<SeasonVehicle>,
        dispatchPlans: List<DispatchPlan>
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prevVehicles = _vehicles.value
            val prevSeasonVehicles = _seasonVehicles.value
            val prevPlans = _dispatchPlans.value
            val sorted = sortPlans(dispatchPlans)
            val ok = store.writeList(vehiclesFile, vehicles) &&
                store.writeList(seasonVehiclesFile, seasonVehicles) &&
                store.writeList(dispatchPlansFile, sorted)
            if (ok) {
                _vehicles.value = vehicles
                _seasonVehicles.value = seasonVehicles
                _dispatchPlans.value = sorted
            } else {
                store.writeList(vehiclesFile, prevVehicles)
                store.writeList(seasonVehiclesFile, prevSeasonVehicles)
                store.writeList(dispatchPlansFile, prevPlans)
            }
            ok
        }
    }

    private fun sortPlans(plans: List<DispatchPlan>): List<DispatchPlan> {
        return plans.sortedWith(
            compareByDescending<DispatchPlan> { it.date }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )
    }
}
