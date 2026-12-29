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

    @Test
    fun validateStarters_checksDhTeeBallTossBallAndDuplicates() = runBlocking {
        val repo = createRepo()
        val vm = LineupSimulatorViewModel(repo)

        // DH制: 1〜9番 + 投手(打順0) で完備
        val dhLineups = listOf(
            GameLineup(100L, 1L, 1L, 0, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 1, "キャッチャー", isStarter = true),
            GameLineup(100L, 3L, 1L, 2, "ファースト", isStarter = true),
            GameLineup(100L, 4L, 1L, 3, "セカンド", isStarter = true),
            GameLineup(100L, 5L, 1L, 4, "サード", isStarter = true),
            GameLineup(100L, 6L, 1L, 5, "ショート", isStarter = true),
            GameLineup(100L, 7L, 1L, 6, "レフト", isStarter = true),
            GameLineup(100L, 8L, 1L, 7, "センター", isStarter = true),
            GameLineup(100L, 9L, 1L, 8, "ライト", isStarter = true),
            GameLineup(100L, 10L, 1L, 9, "ＤＨ", isStarter = true)
        )
        val dhOk = vm.validateStarters(dhLineups, isTeeBall = false, isTossBall = false, useDH = true)
        assertFalse(dhOk.isDraft)

        // ティーボール: 10人・teeBallPositions
        val teeLineups = PositionUtils.teeBallPositions.mapIndexed { idx, pos ->
            GameLineup(100L, 200L + idx, 1L, idx + 1, pos, isStarter = true)
        }
        assertFalse(vm.validateStarters(teeLineups, isTeeBall = true, isTossBall = false, useDH = false).isDraft)

        // トスベース: 10人・tossBallPositions
        val tossLineups = PositionUtils.tossBallPositions.mapIndexed { idx, pos ->
            GameLineup(100L, 300L + idx, 1L, idx + 1, pos, isStarter = true)
        }
        assertFalse(vm.validateStarters(tossLineups, isTeeBall = false, isTossBall = true, useDH = false).isDraft)

        // 重複打順・重複守備位置・重複選手ID（「未設定」は重複扱いしない）
        val duplicated = listOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", isStarter = true),
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 2, "未設定", isStarter = true),
            GameLineup(100L, 3L, 1L, 3, "未設定", isStarter = true)
        )
        val dupResult = vm.validateStarters(duplicated, isTeeBall = false, isTossBall = false, useDH = false)
        assertTrue(dupResult.isDraft)
        assertEquals(listOf(1), dupResult.duplicateOrders)
        assertEquals(listOf("ピッチャー"), dupResult.duplicatePositions)
        assertEquals(listOf(1L), dupResult.duplicatePlayerIds)
    }

    @Test
    fun saveSimulatorLineup_persistsSubStepsAndHandlesNullCurrentPlan() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val vm = LineupSimulatorViewModel(repo)

        val steps = listOf(SubStep(id = 1L, inning = "3回表", description = "1番: 選手A→選手B(ピッチャー)"))
        val plan = LineupPlan(id = 9001L, teamId = myTeamId, date = "2026-07-11", title = "案", createdAt = 2000L)
        repo.insertLineupPlan(plan)

        val lineups = listOf(
            GameLineup(gameId = 9001L, playerId = 101L, teamId = myTeamId, battingOrder = 1, position = "ピッチャー", isStarter = true)
        )
        vm.saveSimulatorLineup(
            lineups = lineups,
            subSteps = steps,
            currentPlan = plan,
            isTeeBall = true,
            isTossBall = false,
            useDH = false,
            plannedInnings = 5,
            divisionId = 77L
        )
        val savedPlan = repo.lineupPlans.value.first { it.id == 9001L }
        assertTrue(savedPlan.isTeeBall)
        assertEquals(5, savedPlan.plannedInnings)
        assertEquals(77L, savedPlan.divisionId)
        assertTrue(savedPlan.subNotes.contains("3回表"))

        // currentPlan == null でも gameId フォールバックでラインナップ保存される
        val orphanLineups = listOf(
            GameLineup(gameId = 9002L, playerId = 102L, teamId = myTeamId, battingOrder = 1, position = "キャッチャー", isStarter = true)
        )
        vm.saveSimulatorLineup(
            lineups = orphanLineups,
            subSteps = emptyList(),
            currentPlan = null,
            isTeeBall = false,
            isTossBall = false,
            useDH = false,
            plannedInnings = 7,
            divisionId = null
        )
        assertEquals(1, repo.lineups.value.count { it.gameId == 9002L })
    }

    @Test
    fun saveSimulatorLineup_persistsUseDhFlag() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val vm = LineupSimulatorViewModel(repo)

        val plan = LineupPlan(id = 9100L, teamId = myTeamId, date = "2026-07-12", title = "DH案", createdAt = 3000L)
        repo.insertLineupPlan(plan)

        vm.saveSimulatorLineup(
            lineups = emptyList(),
            subSteps = emptyList(),
            currentPlan = plan,
            isTeeBall = false,
            isTossBall = false,
            useDH = true,
            plannedInnings = 7,
            divisionId = null
        )
        assertTrue(repo.lineupPlans.value.first { it.id == 9100L }.useDH)
    }

    @Test
    fun battingOrderModeLabelAndMaxFielders_coverStandardTenAndAllBat() {
        assertEquals("標準", LineupSimulatorViewModel.resolveBattingOrderModeLabel(9, isTeeBall = false, isTossBall = false))
        assertEquals("10人打ち(EP)", LineupSimulatorViewModel.resolveBattingOrderModeLabel(10, isTeeBall = false, isTossBall = false))
        assertEquals("全員打ち", LineupSimulatorViewModel.resolveBattingOrderModeLabel(12, isTeeBall = false, isTossBall = false))
        assertEquals("10人守備", LineupSimulatorViewModel.resolveBattingOrderModeLabel(10, isTeeBall = true, isTossBall = false))
        assertEquals("全員打ち", LineupSimulatorViewModel.resolveBattingOrderModeLabel(11, isTeeBall = false, isTossBall = true))
        assertEquals(9, LineupSimulatorViewModel.maxFieldersFor(isTeeBall = false, isTossBall = false))
        assertEquals(10, LineupSimulatorViewModel.maxFieldersFor(isTeeBall = true, isTossBall = false))
    }
}
