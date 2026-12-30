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
            val updated = (_vehicles.value.filterNot { it.id == newId } + normalized)
                .sortedWith(compareBy<TeamVehicle> { it.name }.thenBy { it.id })
            _vehicles.value = updated
            store.writeList(vehiclesFile, updated)

            if (syncCurrentSeason) {
                val currentSeasonId = currentSeasonIdForTeam(normalized.teamId)
                if (currentSeasonId != null) {
                    val sv = SeasonVehicle(
                        seasonId = currentSeasonId,
                        vehicleId = newId,
                        isActive = normalized.isActive,
                        divisionIds = normalized.divisionIds
                    )
                    val updatedSv = _seasonVehicles.value.filterNot {
                        it.seasonId == currentSeasonId && it.vehicleId == newId
                    } + sv
                    _seasonVehicles.value = updatedSv
                    store.writeList(seasonVehiclesFile, updatedSv)
                }
            }
            newId
        }
    }

    suspend fun deleteVehicle(vehicleId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remaining = _vehicles.value.filterNot { it.id == vehicleId }
            if (remaining.size != _vehicles.value.size) {
                _vehicles.value = remaining
                store.writeList(vehiclesFile, remaining)
            }

            val remainingSv = _seasonVehicles.value.filterNot { it.vehicleId == vehicleId }
            if (remainingSv.size != _seasonVehicles.value.size) {
                _seasonVehicles.value = remainingSv
                store.writeList(seasonVehiclesFile, remainingSv)
            }

            // 既存配車計画の vehicleId 参照もクリアして孤立を防ぐ
            val updatedPlans = _dispatchPlans.value.map { plan ->
                val newAssignments = plan.assignments.map { a ->
                    if (a.vehicleId == vehicleId) a.copy(vehicleId = null) else a
                }
                if (newAssignments != plan.assignments) plan.copy(assignments = newAssignments) else plan
            }
            if (updatedPlans != _dispatchPlans.value) {
                _dispatchPlans.value = updatedPlans
                store.writeList(dispatchPlansFile, updatedPlans)
            }
        }
    }

    suspend fun deleteByTeam(teamId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val removedVehicleIds = _vehicles.value.filter { it.teamId == teamId }.map { it.id }.toSet()
            val remainingVehicles = _vehicles.value.filterNot { it.teamId == teamId }
            if (remainingVehicles.size != _vehicles.value.size) {
                _vehicles.value = remainingVehicles
                store.writeList(vehiclesFile, remainingVehicles)
            }
            val remainingSv = _seasonVehicles.value.filterNot { it.vehicleId in removedVehicleIds }
            if (remainingSv.size != _seasonVehicles.value.size) {
                _seasonVehicles.value = remainingSv
                store.writeList(seasonVehiclesFile, remainingSv)
            }
            val remainingPlans = _dispatchPlans.value.filterNot { it.teamId == teamId }
            if (remainingPlans.size != _dispatchPlans.value.size) {
                _dispatchPlans.value = remainingPlans
                store.writeList(dispatchPlansFile, remainingPlans)
            }
        }
    }

    suspend fun removePlayerReference(playerId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val updatedVehicles = _vehicles.value.map { v ->
                if (playerId in v.familyPlayerIds) v.copy(familyPlayerIds = v.familyPlayerIds.filterNot { it == playerId }) else v
            }
            if (updatedVehicles != _vehicles.value) {
                _vehicles.value = updatedVehicles
                store.writeList(vehiclesFile, updatedVehicles)
            }
            val updatedPlans = _dispatchPlans.value.map { plan ->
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
            if (updatedPlans != _dispatchPlans.value) {
                _dispatchPlans.value = updatedPlans
                store.writeList(dispatchPlansFile, updatedPlans)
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
            val updated = _seasonVehicles.value.filterNot {
                it.seasonId == normalized.seasonId && it.vehicleId == normalized.vehicleId
            } + normalized
            _seasonVehicles.value = updated
            store.writeList(seasonVehiclesFile, updated)

            if (isCurrentSeason(normalized.seasonId)) {
                val updatedVehicles = _vehicles.value.map { v ->
                    if (v.id == normalized.vehicleId) v.withSeason(normalized) else v
                }
                _vehicles.value = updatedVehicles
                store.writeList(vehiclesFile, updatedVehicles)
            }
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
            _dispatchPlans.value = sorted
            store.writeList(dispatchPlansFile, sorted)
        }
    }

    suspend fun deleteDispatchPlan(planId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remaining = _dispatchPlans.value.filterNot { it.id == planId }
            if (remaining.size == _dispatchPlans.value.size) return@withLock
            _dispatchPlans.value = remaining
            store.writeList(dispatchPlansFile, remaining)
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
            _seasonVehicles.value = updated
            store.writeList(seasonVehiclesFile, updated)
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
                _vehicles.value = updatedVehicles
                store.writeList(vehiclesFile, updatedVehicles)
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
            _seasonVehicles.value = allSv
            store.writeList(seasonVehiclesFile, allSv)
        }
    }

    suspend fun deleteSeasonVehicles(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remainingSv = _seasonVehicles.value.filter { it.seasonId != seasonId }
            _seasonVehicles.value = remainingSv
            store.writeList(seasonVehiclesFile, remainingSv)
        }
    }

    suspend fun removeDivisionReference(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var vehiclesChanged = false
            val updatedVehicles = _vehicles.value.map { v ->
                if (divisionId in v.divisionIds) {
                    vehiclesChanged = true
                    v.copy(divisionIds = v.divisionIds.filterNot { it == divisionId })
                } else v
            }
            if (vehiclesChanged) {
                _vehicles.value = updatedVehicles
                store.writeList(vehiclesFile, updatedVehicles)
            }

            var svChanged = false
            val updatedSv = _seasonVehicles.value.map { sv ->
                if (divisionId in sv.divisionIds) {
                    svChanged = true
                    sv.copy(divisionIds = sv.divisionIds.filterNot { it == divisionId })
                } else sv
            }
            if (svChanged) {
                _seasonVehicles.value = updatedSv
                store.writeList(seasonVehiclesFile, updatedSv)
            }

            var dispatchChanged = false
            val updatedDispatchPlans = _dispatchPlans.value.map { dp ->
                if (dp.divisionId == divisionId) {
                    dispatchChanged = true
                    dp.copy(divisionId = null)
                } else dp
            }
            if (dispatchChanged) {
                _dispatchPlans.value = updatedDispatchPlans
                store.writeList(dispatchPlansFile, updatedDispatchPlans)
            }
        }
    }

    suspend fun removeSeasonReference(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remainingSv = _seasonVehicles.value.filter { it.seasonId != seasonId }
            if (remainingSv.size != _seasonVehicles.value.size && store.writeList(seasonVehiclesFile, remainingSv)) {
                _seasonVehicles.value = remainingSv
            }

            var dispatchChanged = false
            val updatedDispatchPlans = _dispatchPlans.value.map { dp ->
                if (dp.seasonId == seasonId) {
                    dispatchChanged = true
                    dp.copy(seasonId = null)
                } else dp
            }
            if (dispatchChanged && store.writeList(dispatchPlansFile, updatedDispatchPlans)) {
                _dispatchPlans.value = updatedDispatchPlans
            }
        }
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
