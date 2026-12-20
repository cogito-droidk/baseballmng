package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.ui.PositionUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LineupSimulatorViewModelTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun createRepo(): DefaultDataRepository {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder("lineup_vm"),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        return repo
    }

    @Test
    fun validateStarters_detectsCompleteAndDraftLineups() = runBlocking {
        val repo = createRepo()
        val vm = LineupSimulatorViewModel(repo)

        val complete = PositionUtils.standardPositions.mapIndexed { idx, pos ->
            GameLineup(
                gameId = 100L,
                playerId = 101L + idx,
                teamId = 1L,
                battingOrder = idx + 1,
                position = pos,
                isStarter = true
            )
        }
        val okResult = vm.validateStarters(complete, isTeeBall = false, isTossBall = false, useDH = false)
        assertFalse(okResult.isDraft)

        val draftResult = vm.validateStarters(complete.dropLast(1), isTeeBall = false, isTossBall = false, useDH = false)
        assertTrue(draftResult.isDraft)
        assertEquals(listOf(9), draftResult.missingOrders)
    }

    @Test
    fun saveSimulatorLineupAndUpdateTitle_persistsToRepository() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val vm = LineupSimulatorViewModel(repo)

        val plan = LineupPlan(id = 8000L, teamId = myTeamId, date = "2026-07-10", title = "初期タイトル", createdAt = 1000L)
        repo.insertLineupPlan(plan)

        val lineups = listOf(
            GameLineup(gameId = 8000L, playerId = 101L, teamId = myTeamId, battingOrder = 1, position = "ピッチャー", isStarter = true)
        )
        val validation = vm.saveSimulatorLineup(
            lineups = lineups,
            subSteps = emptyList(),
            currentPlan = plan,
            isTeeBall = false,
            isTossBall = false,
            useDH = false,
            plannedInnings = 6,
            divisionId = null
        )
        assertTrue(validation.isDraft)
        assertEquals(1, repo.lineups.value.count { it.gameId == 8000L })
        assertEquals(6, repo.lineupPlans.value.first { it.id == 8000L }.plannedInnings)

        vm.updatePlanTitle(repo.lineupPlans.value.first { it.id == 8000L }, "  決勝戦オーダー  ")
        assertEquals("決勝戦オーダー", repo.lineupPlans.value.first { it.id == 8000L }.title)
    }
}
