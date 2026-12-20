package com.example.baseballscoresheet.ui.dispatch

import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.AttendanceStatus
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.DriverCandidate
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.TeamVehicle
import com.example.baseballscoresheet.data.VehicleAssignment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DispatchPlanEditViewModelTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun createRepo(): DefaultDataRepository {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder("dispatch_vm"),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        return repo
    }

    @Test
    fun initForNewAndCopyPlan_setsExpectedDefaults() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val existing = DispatchPlan(
            id = 500L,
            teamId = myTeamId,
            date = "2026-05-01",
            title = "市民大会遠征",
            destination = "市民球場",
            assignments = listOf(VehicleAssignment(vehicleId = 1L, vehicleName = "田中車", playerIds = listOf(101L)))
        )
        repo.insertDispatchPlan(existing)

        val newVm = DispatchPlanEditViewModel(repo, planId = 0L, isCopy = false, todayStr = "2026-06-01")
        assertEquals("2026-06-01", newVm.uiState.value.date)
        assertEquals("", newVm.uiState.value.title)

        val copyVm = DispatchPlanEditViewModel(repo, planId = 500L, isCopy = true, todayStr = "2026-06-01")
        assertEquals("2026-06-01", copyVm.uiState.value.date)
        assertEquals("市民大会遠征 (コピー)", copyVm.uiState.value.title)
        assertEquals(1, copyVm.uiState.value.assignments.size)
        assertEquals(0L, copyVm.buildCurrentPlan(myTeamId).id)
    }

    @Test
    fun togglePlayerAndCoachInTarget_movesExclusivelyBetweenCarsAndSelfArrival() = runBlocking {
        val repo = createRepo()
        val vm = DispatchPlanEditViewModel(repo, planId = 0L, isCopy = false, todayStr = "2026-06-01")
        vm.addTempVehicle("1号車", "田中")
        vm.addTempVehicle("2号車", "佐藤")

        // 1号車へ割当
        vm.togglePlayerInTarget(101L, 0)
        assertEquals(listOf(101L), vm.uiState.value.assignments[0].playerIds)

        // 2号車へ移動 → 1号車から自動で外れる
        vm.togglePlayerInTarget(101L, 1)
        assertTrue(vm.uiState.value.assignments[0].playerIds.isEmpty())
        assertEquals(listOf(101L), vm.uiState.value.assignments[1].playerIds)

        // 自力枠(-1)へ移動 → 2号車から外れる
        vm.togglePlayerInTarget(101L, -1)
        assertTrue(vm.uiState.value.assignments[1].playerIds.isEmpty())
        assertEquals(listOf(101L), vm.uiState.value.selfArrivalPlayerIds)

        // コーチも同様
        vm.toggleCoachInTarget(1L, 0)
        assertEquals(listOf(1L), vm.uiState.value.assignments[0].coachIds)
        vm.toggleCoachInTarget(1L, -1)
        assertTrue(vm.uiState.value.assignments[0].coachIds.isEmpty())
        assertEquals(listOf(1L), vm.uiState.value.selfArrivalCoachIds)
    }

    @Test
    fun applyAttendanceRecord_filtersParticipantsAndPrioritizesVehicles() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val vm = DispatchPlanEditViewModel(repo, planId = 0L, isCopy = false, todayStr = "2026-06-01")
        vm.addTempVehicle("1号車", "田中")
        vm.togglePlayerInTarget(101L, 0)
        vm.togglePlayerInTarget(102L, 0)

        val coach = Coach(id = 1L, teamId = myTeamId, name = "山田 監督")
        val vehicle = TeamVehicle(
            id = 10L,
            teamId = myTeamId,
            name = "山田車",
            driverCandidates = listOf(DriverCandidate(coachId = 1L, name = "山田 監督"))
        )
        val record = AttendanceRecord(
            id = 1L,
            teamId = myTeamId,
            date = "2026-06-01",
            playerStatuses = mapOf(101L to AttendanceStatus.PRESENT, 102L to AttendanceStatus.ABSENT),
            coachStatuses = mapOf(1L to AttendanceStatus.PRESENT)
        )

        val summary = vm.applyAttendanceRecord(
            record = record,
            eligibleVehicles = listOf(vehicle),
            coachesById = mapOf(1L to coach)
        )
        assertEquals(1, summary.playerCount)
        assertEquals(1, summary.coachCount)
        assertEquals(1, summary.priorityVehicleCount)
        // 欠席の102Lは割当から除外される
        assertEquals(listOf(101L), vm.uiState.value.assignments[0].playerIds)
        assertTrue(10L in vm.uiState.value.priorityVehicleIds)
    }

    @Test
    fun savePlan_persistsToRepository() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val vm = DispatchPlanEditViewModel(repo, planId = 0L, isCopy = false, todayStr = "2026-06-01")
        vm.updateTitle("  遠征配車  ")
        vm.updateDestination("  河川敷  ")
        vm.addTempVehicle("臨時車A", "佐藤")

        vm.savePlan(myTeamId)

        val saved = repo.dispatchPlans.value.firstOrNull { it.title == "遠征配車" }
        assertFalse(saved == null)
        assertEquals("河川敷", saved!!.destination)
        assertEquals(1, saved.assignments.size)
    }
}
