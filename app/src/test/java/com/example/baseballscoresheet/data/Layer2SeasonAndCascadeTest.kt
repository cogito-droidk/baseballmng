package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.practice.filterRegularParticipatingPlayerIds
import com.example.baseballscoresheet.ui.setup.resolveSimulatorTeamPlayers
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Layer2SeasonAndCascadeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resolveEligibleVehicles_excludesNewSeasonVehiclesFromPastSeason() {
        val vOld = TeamVehicle(id = 1L, teamId = 10L, name = "旧車", isActive = true)
        val vNew = TeamVehicle(id = 2L, teamId = 10L, name = "新年度車", isActive = true)
        val sv2026 = listOf(
            SeasonVehicle(seasonId = 2026L, vehicleId = 1L, isActive = true)
        )

        val resolved2026 = DispatchLogic.resolveEligibleVehicles(
            vehicles = listOf(vOld, vNew),
            seasonVehicles = sv2026,
            teamId = 10L,
            seasonId = 2026L
        )
        assertEquals(listOf(1L), resolved2026.map { it.id })

        val resolvedAll = DispatchLogic.resolveEligibleVehicles(
            vehicles = listOf(vOld, vNew),
            seasonVehicles = sv2026,
            teamId = 10L,
            seasonId = null
        )
        assertEquals(listOf(1L, 2L), resolvedAll.map { it.id })
    }

    @Test
    fun resolveSimulatorTeamPlayers_excludesNewSeasonPlayersAndRespectsDivisionForBench() {
        val p2026 = Player(id = 1L, teamId = 10L, name = "既存", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手", isActive = true, divisionIds = listOf(100L))
        val p2027New = Player(id = 2L, teamId = 10L, name = "新入団", kana = "", defaultUniformNumber = 2, throwBat = "右投右打", defaultPosition = "捕手", isActive = true, divisionIds = listOf(100L))
        val pOtherDiv = Player(id = 3L, teamId = 10L, name = "他部門", kana = "", defaultUniformNumber = 3, throwBat = "右投右打", defaultPosition = "一塁", isActive = true, divisionIds = listOf(200L))

        val sp2026 = listOf(
            SeasonPlayer(seasonId = 2026L, playerId = 1L, uniformNumber = 10, isActive = true, divisionIds = listOf(100L)),
            SeasonPlayer(seasonId = 2026L, playerId = 3L, uniformNumber = 30, isActive = true, divisionIds = listOf(200L))
        )
        val benchLineups = listOf(
            GameLineup(gameId = 99L, playerId = 1L, teamId = 10L, battingOrder = 1, position = "ピッチャー", isStarter = true),
            GameLineup(gameId = 99L, playerId = 3L, teamId = 10L, battingOrder = 0, position = "控え", isStarter = false)
        )

        val resolved = resolveSimulatorTeamPlayers(
            allPlayers = listOf(p2026, p2027New, pOtherDiv),
            selectedTeamId = 10L,
            planSeasonId = 2026L,
            allSeasonPlayers = sp2026,
            simulatorLineups = benchLineups,
            selectedDivisionFilterId = 100L
        )
        assertEquals(listOf(1L), resolved.map { it.id })
        assertEquals(10, resolved.first().defaultUniformNumber)
    }

    @Test
    fun filterRegularParticipatingPlayerIds_excludesDeletedOrphanIds() {
        val regular = Player(id = 1L, teamId = 10L, name = "正規", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手", isActive = true)
        val result = filterRegularParticipatingPlayerIds(
            participatingPlayerIds = listOf(1L, 999L),
            allPlayers = listOf(regular)
        )
        assertEquals(listOf(1L), result)
    }

    @Test
    fun ensureMyTeam_andDeleteTeam_preferNonHiddenTeam() = runTest {
        val baseDir: File = tempFolder.newFolder("team_hidden_test")
        val repo = DefaultDataRepository(baseDir)
        repo.awaitInitialized()

        repo.insertTeam(Team(id = 50L, name = "CSV取り込み", shortName = "CSV", isMyTeam = false, isHiddenFromPicker = true))
        repo.insertTeam(Team(id = 60L, name = "実チームB", shortName = "B", isMyTeam = false, isHiddenFromPicker = false))

        val initialMy = repo.teams.value.first { it.isMyTeam }
        repo.deleteTeam(initialMy.id)

        val nextMy = repo.teams.value.first { it.isMyTeam }
        assertFalse(nextMy.isHiddenFromPicker)
        assertTrue(nextMy.id != 50L)
    }

    @Test
    fun deleteCoach_removesCoachFromDispatchPlans() = runTest {
        val baseDir: File = tempFolder.newFolder("dispatch_coach_delete")
        val repo = DefaultDataRepository(baseDir)
        repo.awaitInitialized()
        val myTeam = repo.teams.value.first { it.isMyTeam }

        val coach = Coach(id = 77L, teamId = myTeam.id, name = "削除対象コーチ")
        repo.insertCoach(coach)
        val plan = DispatchPlan(
            id = 501L,
            teamId = myTeam.id,
            date = "2026-05-01",
            title = "テスト配車",
            destination = "グラウンド",
            assignments = listOf(
                VehicleAssignment(id = 1L, coachIds = listOf(77L, 88L))
            ),
            selfArrivalCoachIds = listOf(77L, 99L)
        )
        repo.upsertDispatchPlan(plan)

        repo.deleteCoach(77L)

        val updated = repo.dispatchPlans.value.first { it.id == 501L }
        assertEquals(listOf(88L), updated.assignments.first().coachIds)
        assertEquals(listOf(99L), updated.selfArrivalCoachIds)
    }
}
