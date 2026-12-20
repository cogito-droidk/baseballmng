package com.example.baseballscoresheet.ui.team

import com.example.baseballscoresheet.data.BulkDivisionMode
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonCoach
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TeamManagerViewModelTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun createRepo(): DefaultDataRepository {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder("team_vm"),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        return repo
    }

    @Test
    fun teamPlayerCoachCrud_persistsAndSyncsWithSeason() = runBlocking {
        val repo = createRepo()
        val vm = TeamManagerViewModel(repo)
        val myTeamId = vm.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = vm.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }.id

        val opponent = Team(id = 400L, name = "対戦相手", abbreviation = "相手")
        vm.saveTeam(opponent)
        assertTrue(vm.teams.value.any { it.id == 400L })
        vm.deleteTeam(400L)
        assertFalse(vm.teams.value.any { it.id == 400L })

        val player = Player(
            id = 4001L, teamId = myTeamId, name = "新入 選手", kana = "しんにゅう",
            defaultUniformNumber = 22, throwBat = "右投右打", grade = "4年"
        )
        vm.savePlayer(
            player = player,
            seasonPlayer = SeasonPlayer(seasonId = currentSeasonId, playerId = 4001L, uniformNumber = 22, grade = "4年")
        )
        assertTrue(vm.players.value.any { it.id == 4001L })
        assertTrue(vm.seasonPlayers.value.any { it.playerId == 4001L && it.seasonId == currentSeasonId })

        vm.deletePlayer(4001L)
        assertFalse(vm.players.value.any { it.id == 4001L })

        val coach = Coach(id = 4002L, teamId = myTeamId, name = "新コーチ", role = "コーチ", label = "4年父")
        vm.saveCoach(
            coach = coach,
            seasonCoach = SeasonCoach(seasonId = currentSeasonId, coachId = 4002L, role = "コーチ", label = "4年父")
        )
        assertTrue(vm.coaches.value.any { it.id == 4002L })
        vm.deleteCoach(4002L)
        assertFalse(vm.coaches.value.any { it.id == 4002L })
    }

    @Test
    fun divisionAndBulkUpdate_updatesPlayersAndCleansUpOnDelete() = runBlocking {
        val repo = createRepo()
        val vm = TeamManagerViewModel(repo)
        val myTeamId = vm.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = vm.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }.id

        val divId = vm.insertTeamDivision(TeamDivision(id = 0L, teamId = myTeamId, name = "Aチーム"))
        val targetIds = vm.players.value.filter { it.teamId == myTeamId }.take(2).map { it.id }.toSet()

        vm.bulkUpdatePlayerDivisions(
            seasonId = currentSeasonId,
            playerIds = targetIds,
            divisionIds = listOf(divId),
            mode = BulkDivisionMode.ADD
        )
        targetIds.forEach { pid ->
            assertTrue(divId in vm.players.value.first { it.id == pid }.divisionIds)
        }

        vm.deleteTeamDivision(divId)
        assertFalse(vm.teamDivisions.value.any { it.id == divId })
        targetIds.forEach { pid ->
            assertFalse(divId in vm.players.value.first { it.id == pid }.divisionIds)
        }
    }

    @Test
    fun seasonCreateSwitchAndDelete_worksProperly() = runBlocking {
        val repo = createRepo()
        val vm = TeamManagerViewModel(repo)
        val myTeamId = vm.teams.value.first { it.isMyTeam }.id
        val baseSeason = vm.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }

        val created = vm.createSeason(
            teamId = myTeamId,
            name = "2027年度",
            fiscalYear = 2027,
            copyFromSeasonId = baseSeason.id,
            advanceGrades = true,
            deactivateGraduated = true,
            resetUniformNumbers = false,
            setAsCurrent = true
        )
        assertEquals(created.id, vm.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }.id)

        vm.setCurrentSeason(myTeamId, baseSeason.id)
        assertEquals(baseSeason.id, vm.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }.id)

        vm.deleteSeason(created.id)
        assertFalse(vm.teamSeasons.value.any { it.id == created.id })
    }

    @Test
    fun updateSeason_updatesNameFiscalYearAndPeriodFields() = runBlocking {
        val repo = createRepo()
        val vm = TeamManagerViewModel(repo)
        val myTeamId = vm.teams.value.first { it.isMyTeam }.id
        val baseSeason = vm.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }

        val updated = baseSeason.copy(
            name = "2026年秋〜2027年春シーズン",
            fiscalYear = 2027,
            startYearMonth = "2026-09",
            endYearMonth = "2027-02"
        )
        vm.updateSeason(updated)

        val saved = vm.teamSeasons.value.first { it.id == baseSeason.id }
        assertEquals("2026年秋〜2027年春シーズン", saved.name)
        assertEquals(2027, saved.fiscalYear)
        assertEquals("2026-09", saved.startYearMonth)
        assertEquals("2027-02", saved.endYearMonth)
    }
}
