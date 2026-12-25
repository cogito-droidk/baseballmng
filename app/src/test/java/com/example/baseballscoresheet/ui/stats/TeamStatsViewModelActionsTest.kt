package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.CustomMetricFormat
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TeamStatsViewModelActionsTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private suspend fun setupRepoAndVm(dirName: String): Triple<DefaultDataRepository, TeamStatsViewModel, CoroutineScope> {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder(dirName),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TeamStatsViewModel(repo, scope)
        vm.uiState.first { it.snapshot.myTeam != null }
        vm.setPeriod(StatsPeriodFilter.ALL)
        vm.uiState.first { it.filter.period == StatsPeriodFilter.ALL }
        return Triple(repo, vm, scope)
    }

    @Test
    fun customMetric_upsertValidatesCreatesUpdatesAndDeletes() = runBlocking {
        val (_, vm, scope) = setupRepoAndVm("stats_actions_metric")
        try {
            // 不正な式はエラーを返し保存しない
            val invalidErr = vm.upsertCustomMetric(
                existingId = null,
                name = "不正指標",
                target = CustomMetricTarget.BATTER,
                formula = "UNKNOWN_VAR + 1",
                format = CustomMetricFormat.RATE3,
                higherIsBetter = true
            )
            assertNotNull(invalidErr)
            assertTrue(vm.uiState.value.customMetrics.isEmpty())

            // 新規作成
            val createErr = vm.upsertCustomMetric(
                existingId = null,
                name = "  安打+四球  ",
                target = CustomMetricTarget.BATTER,
                formula = " H + BB ",
                format = CustomMetricFormat.INTEGER,
                higherIsBetter = true
            )
            assertNull(createErr)
            val createdState = vm.uiState.first { it.customMetrics.size == 1 }
            val created = createdState.customMetrics.first()
            assertEquals("安打+四球", created.name)
            assertEquals("H + BB", created.formula)

            // 既存IDの更新（重複しない）
            val updateErr = vm.upsertCustomMetric(
                existingId = created.id,
                name = "出塁数",
                target = CustomMetricTarget.BATTER,
                formula = "H + BB + HBP",
                format = CustomMetricFormat.INTEGER,
                higherIsBetter = true
            )
            assertNull(updateErr)
            val updatedState = vm.uiState.first { it.customMetrics.firstOrNull()?.name == "出塁数" }
            assertEquals(1, updatedState.customMetrics.size)
            assertEquals("H + BB + HBP", updatedState.customMetrics.first().formula)

            // 削除
            vm.deleteCustomMetric(created.id)
            val deletedState = vm.uiState.first { it.customMetrics.isEmpty() }
            assertTrue(deletedState.customMetrics.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun updateManualGamesDivision_updatesOnlyManualGamesAndDeletesBatch() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("stats_actions_games")
        try {
            val myTeamId = vm.uiState.value.snapshot.myTeam?.id ?: error("myTeam is null")
            val opp = Team(id = 700L, name = "相手X", abbreviation = "相X", isMyTeam = false)
            repo.insertTeam(opp)
            val divId = repo.insertTeamDivision(TeamDivision(id = 0L, teamId = myTeamId, name = "Aチーム"))

            val manualGame = Game(
                id = 701L,
                date = "2026-06-01",
                homeTeamId = myTeamId,
                visitorTeamId = opp.id,
                location = "",
                memo = "",
                isFinished = true,
                manualStats = ManualGameStats(myTeamScore = 5, opponentScore = 2)
            )
            val scoreSheetGame = Game(
                id = 702L,
                date = "2026-06-02",
                homeTeamId = myTeamId,
                visitorTeamId = opp.id,
                location = "",
                memo = "",
                isFinished = true,
                manualStats = null
            )
            repo.insertGame(manualGame)
            repo.insertGame(scoreSheetGame)

            // 空集合は no-op
            vm.updateManualGamesDivision(emptySet(), divId)
            vm.deleteManualGames(emptySet())

            // マニュアル試合のみ部門変更され、スコアシート試合は変更されない
            vm.updateManualGamesDivision(setOf(701L, 702L), divId)
            val gamesAfterDiv = repo.games.first { games ->
                games.firstOrNull { it.id == 701L }?.divisionId == divId
            }
            assertEquals(divId, gamesAfterDiv.first { it.id == 701L }.divisionId)
            assertNull(gamesAfterDiv.first { it.id == 702L }.divisionId)

            // 単体削除 & 一括削除
            vm.deleteManualGame(701L)
            val afterSingleDelete = repo.games.first { games -> games.none { it.id == 701L } }
            assertFalse(afterSingleDelete.any { it.id == 701L })
            vm.deleteManualGames(setOf(702L))
            val afterBatchDelete = repo.games.first { games -> games.none { it.id == 702L } }
            assertFalse(afterBatchDelete.any { it.id == 702L })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun filterSettersAndDisplaySettings_updateUiStateAndPersistDefaults() = runBlocking {
        val (repo, vm, scope) = setupRepoAndVm("stats_actions_filters")
        try {
            vm.setCustomDateRange("2026-04-01", "2026-06-30")
            vm.setGameType(StatsGameTypeFilter.TEE_BALL)
            vm.setTournament("春季大会")
            vm.setDivision(42L)

            val filter = vm.uiState.first {
                it.filter.period == StatsPeriodFilter.CUSTOM &&
                    it.filter.divisionId == 42L
            }.filter
            assertEquals("2026-04-01", filter.customStartDate)
            assertEquals("2026-06-30", filter.customEndDate)
            assertEquals(StatsGameTypeFilter.TEE_BALL, filter.gameType)
            assertEquals("春季大会", filter.tournamentName)
            assertEquals(42L, filter.divisionId)

            // 現在の期間をデフォルト保存
            vm.saveCurrentPeriodAsDefault()
            val savedSettings = repo.appSettings.first {
                it.defaultStatsPeriod == StatsPeriodFilter.CUSTOM.name
            }
            assertEquals(StatsPeriodFilter.CUSTOM.name, savedSettings.defaultStatsPeriod)
            assertEquals("2026-04-01", savedSettings.defaultStatsCustomStart)
            assertEquals("2026-06-30", savedSettings.defaultStatsCustomEnd)

            // 表示設定の更新
            vm.updateDisplaySettings(
                hiddenSummaryKeys = setOf("RUN_DIFF"),
                hiddenBattingKeys = setOf("OPS"),
                hiddenPitchingKeys = setOf("WHIP")
            )
            val updatedSettings = repo.appSettings.first {
                it.statsHiddenSummaryKeys == listOf("RUN_DIFF")
            }
            assertEquals(listOf("RUN_DIFF"), updatedSettings.statsHiddenSummaryKeys)
            assertEquals(listOf("OPS"), updatedSettings.statsHiddenBattingKeys)
            assertEquals(listOf("WHIP"), updatedSettings.statsHiddenPitchingKeys)
        } finally {
            scope.cancel()
        }
    }
}
