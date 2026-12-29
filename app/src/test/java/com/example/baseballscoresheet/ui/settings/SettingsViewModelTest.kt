package com.example.baseballscoresheet.ui.settings

import com.example.baseballscoresheet.data.AppThemeColor
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.BackupCategory
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DefaultDataRepository
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.InMemoryPracticeMigrationStore
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.ScoreInputMode
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.TeamVehicle
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.TournamentBallFormat
import com.example.baseballscoresheet.data.TournamentBattingOrderRule
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.data.TournamentTieBreakerDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun createRepo(dirName: String): DefaultDataRepository {
        val repo = DefaultDataRepository(
            baseDir = tempFolder.newFolder(dirName),
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo.awaitInitialized()
        return repo
    }

    @Test
    fun currentSummary_reflectsRepositoryCountsReactively() = runBlocking {
        val repo = createRepo("settings_summary")
        val vm = SettingsViewModel(repo)
        val collector = launch(testDispatcher) { vm.currentSummary.collect {} }
        try {
            val myTeamId = repo.teams.first().first { it.isMyTeam }.id
            val initial = vm.currentSummary.first { it.teamCount > 0 }

            repo.insertPlayer(Player(9901L, myTeamId, "テスト 選手", "てすと", 99, "右投右打"))
            repo.insertCoach(Coach(9902L, myTeamId, "テスト コーチ"))
            repo.insertPracticePlan(PracticePlan(9903L, myTeamId, "2026-06-01", "通常練習"))
            repo.insertDrillNote(DrillNote(id = 9904L, title = "キャッチボール", category = "守備", description = "基本"))
            repo.insertGame(Game(id = 9905L, date = "2026-06-01", homeTeamId = myTeamId, visitorTeamId = 2L, location = "", memo = ""))
            repo.insertLineupPlan(LineupPlan(id = 9906L, teamId = myTeamId, date = "2026-06-01", title = "オーダー案", createdAt = 1000L))
            repo.insertAttendanceRecord(AttendanceRecord(id = 9907L, teamId = myTeamId, date = "2026-06-01"))
            repo.insertVehicle(TeamVehicle(id = 9908L, teamId = myTeamId, name = "テスト車"))
            repo.insertDispatchPlan(DispatchPlan(id = 9909L, teamId = myTeamId, date = "2026-06-01", title = "遠征"))

            val updated = vm.currentSummary.first { it.dispatchPlanCount == initial.dispatchPlanCount + 1 }
            assertEquals(initial.teamCount, updated.teamCount)
            assertEquals(initial.playerCount + 1, updated.playerCount)
            assertEquals(initial.coachCount + 1, updated.coachCount)
            assertEquals(initial.practicePlanCount + 1, updated.practicePlanCount)
            assertEquals(initial.drillNoteCount + 1, updated.drillNoteCount)
            assertEquals(initial.gameCount + 1, updated.gameCount)
            assertEquals(initial.lineupPlanCount + 1, updated.lineupPlanCount)
            assertEquals(initial.attendanceRecordCount + 1, updated.attendanceRecordCount)
            assertEquals(initial.vehicleCount + 1, updated.vehicleCount)
            assertEquals(initial.dispatchPlanCount + 1, updated.dispatchPlanCount)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun savedLocations_addRenameRemoveHandlesTrimBlankAndDeduplication() = runBlocking {
        val repo = createRepo("settings_locations")
        val vm = SettingsViewModel(repo)
        val collector = launch(testDispatcher) { vm.appSettings.collect {} }
        try {
            vm.addSavedLocation("   ")
            assertTrue(vm.appSettings.value.savedLocations.isEmpty())

            vm.addSavedLocation("  市民球場  ")
            vm.appSettings.first { it.savedLocations == listOf("市民球場") }

            vm.addSavedLocation("河川敷グラウンド")
            vm.appSettings.first { it.savedLocations == listOf("市民球場", "河川敷グラウンド") }

            vm.addSavedLocation("市民球場") // 重複は無視
            assertEquals(listOf("市民球場", "河川敷グラウンド"), vm.appSettings.value.savedLocations)

            // 空文字・同名へのリネームは無視
            vm.renameSavedLocation("市民球場", "   ")
            vm.renameSavedLocation("市民球場", "市民球場")
            assertEquals(listOf("市民球場", "河川敷グラウンド"), vm.appSettings.value.savedLocations)

            // 通常リネーム
            vm.renameSavedLocation("市民球場", "  中央公園球場  ")
            vm.appSettings.first { it.savedLocations == listOf("中央公園球場", "河川敷グラウンド") }

            // 既存名へのリネームは重複統合される
            vm.renameSavedLocation("中央公園球場", "河川敷グラウンド")
            vm.appSettings.first { it.savedLocations == listOf("河川敷グラウンド") }

            // 削除
            vm.removeSavedLocation("河川敷グラウンド")
            vm.appSettings.first { it.savedLocations.isEmpty() }
            assertTrue(vm.appSettings.value.savedLocations.isEmpty())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun savedTournaments_addRenameRemoveHandlesTrimBlankAndDeduplication() = runBlocking {
        val repo = createRepo("settings_tournaments")
        val vm = SettingsViewModel(repo)
        val collector = launch(testDispatcher) { vm.appSettings.collect {} }
        try {
            vm.addSavedTournament("")
            assertTrue(vm.appSettings.value.savedTournaments.isEmpty())

            vm.addSavedTournament(" 春季大会 ")
            vm.appSettings.first { it.savedTournaments == listOf("春季大会") }

            vm.addSavedTournament("秋季大会")
            vm.appSettings.first { it.savedTournaments == listOf("春季大会", "秋季大会") }

            vm.addSavedTournament("春季大会")
            assertEquals(listOf("春季大会", "秋季大会"), vm.appSettings.value.savedTournaments)

            vm.renameSavedTournament("春季大会", "  ")
            vm.renameSavedTournament("春季大会", "春季大会")
            assertEquals(listOf("春季大会", "秋季大会"), vm.appSettings.value.savedTournaments)

            vm.renameSavedTournament("春季大会", " 市長杯 ")
            vm.appSettings.first { it.savedTournaments == listOf("市長杯", "秋季大会") }

            vm.renameSavedTournament("市長杯", "秋季大会")
            vm.appSettings.first { it.savedTournaments == listOf("秋季大会") }

            vm.removeSavedTournament("秋季大会")
            vm.appSettings.first { it.savedTournaments.isEmpty() }
            assertTrue(vm.appSettings.value.savedTournaments.isEmpty())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun tournamentRules_saveRenameClearAndRemoveStaySynchronizedWithMasterList() = runBlocking {
        val repo = createRepo("settings_tournament_rules")
        val vm = SettingsViewModel(repo)
        val collector = launch(testDispatcher) { vm.appSettings.collect {} }
        try {
            val rule = TournamentRuleConfig(
                tournamentName = "全日本学童予選",
                maxInnings = 6,
                durationMinutes = 90,
                noNewInningMinutes = 80,
                pitchLimitWarning = 60,
                pitchLimitMax = 70,
                changeRule5RunsEnabled = false,
                battingOrderRule = TournamentBattingOrderRule.STANDARD,
                ballFormat = TournamentBallFormat.STANDARD,
                tieBreakerDefault = TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND
            )
            vm.saveTournamentRule(rule)
            val saved = vm.appSettings.first { it.tournamentRules.size == 1 }
            assertEquals(listOf("全日本学童予選"), saved.savedTournaments)
            assertEquals(6, saved.tournamentRules.first().maxInnings)
            assertEquals(80, saved.tournamentRules.first().noNewInningMinutes)

            // 大会名変更時に紐づくルールも追従する
            vm.renameSavedTournament("全日本学童予選", "春季学童大会")
            val renamed = vm.appSettings.first { it.savedTournaments == listOf("春季学童大会") }
            val renamedRule = TournamentRuleLogic.findRuleForTournament(renamed.tournamentRules, "春季学童大会")
            assertNotNull(renamedRule)
            assertEquals(70, renamedRule?.pitchLimitMax)

            // ルール設定のみ解除すると大会名は残る
            vm.clearTournamentRule("春季学童大会")
            val cleared = vm.appSettings.first { it.tournamentRules.isEmpty() }
            assertEquals(listOf("春季学童大会"), cleared.savedTournaments)

            // 再度ルール登録してから大会を削除するとルールも連動削除される
            vm.saveTournamentRule(rule.copy(tournamentName = "春季学童大会"))
            vm.appSettings.first { it.tournamentRules.size == 1 }
            vm.removeSavedTournament("春季学童大会")
            val removed = vm.appSettings.first { it.savedTournaments.isEmpty() }
            assertTrue(removed.tournamentRules.isEmpty())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun settingsUpdates_persistThemeInningsInputModeAndSymbols() = runBlocking {
        val repo = createRepo("settings_updates")
        val vm = SettingsViewModel(repo)
        val collector = launch(testDispatcher) { vm.appSettings.collect {} }
        try {
            vm.updateThemeMode(ThemeMode.DARK)
            vm.appSettings.first { it.themeMode == ThemeMode.DARK }

            vm.updateThemeColor(AppThemeColor.NAVY)
            vm.appSettings.first { it.themeColor == AppThemeColor.NAVY }

            vm.updateAutoCheckAppUpdate(false)
            vm.appSettings.first { !it.autoCheckAppUpdate }

            vm.updateDefaultSheetInnings(5)
            vm.appSettings.first { it.defaultSheetInnings == 5 }

            vm.updateScoreInputMode(ScoreInputMode.SIMPLE)
            vm.appSettings.first { it.scoreInputMode == ScoreInputMode.SIMPLE }

            val customSymbols = ScorebookSymbols(ball = "○", calledStrike = "×")
            vm.updateScorebookSymbols(customSymbols)
            val settings = vm.appSettings.first { it.scorebookSymbols == customSymbols }

            assertEquals(ThemeMode.DARK, settings.themeMode)
            assertEquals(AppThemeColor.NAVY, settings.themeColor)
            assertFalse(settings.autoCheckAppUpdate)
            assertEquals(5, settings.defaultSheetInnings)
            assertEquals(ScoreInputMode.SIMPLE, settings.scoreInputMode)
            assertEquals("○", settings.scorebookSymbols.ball)
            assertEquals("×", settings.scorebookSymbols.calledStrike)

            vm.resetScorebookSymbols()
            val resetSettings = vm.appSettings.first { it.scorebookSymbols == ScorebookSymbols() }
            assertEquals(ScorebookSymbols(), resetSettings.scorebookSymbols)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun useRefinedUi_defaultsToFalseAndPersistsOnOffToggle() = runBlocking {
        val dir = tempFolder.newFolder("settings_refined_ui")
        val repo1 = DefaultDataRepository(
            baseDir = dir,
            migrationStore = InMemoryPracticeMigrationStore(version = 4)
        )
        repo1.awaitInitialized()
        assertFalse(repo1.appSettings.value.useRefinedUi)

        // ViewModel 経由のトグルが StateFlow に反映されることを確認
        val vm = SettingsViewModel(repo1)
        val collector = launch(testDispatcher) { vm.appSettings.collect {} }
        try {
            vm.updateUseRefinedUi(true)
            val enabled = vm.appSettings.first { it.useRefinedUi }
            assertTrue(enabled.useRefinedUi)

            // updateAndSave は _appSettings 更新後に writeObject するため、再読込テストは suspend 完了を待つ
            repo1.updateUseRefinedUi(true)
            val repo2 = DefaultDataRepository(
                baseDir = dir,
                migrationStore = InMemoryPracticeMigrationStore(version = 4)
            )
            repo2.awaitInitialized()
            assertTrue(repo2.appSettings.value.useRefinedUi)

            repo2.updateUseRefinedUi(false)
            val repo3 = DefaultDataRepository(
                baseDir = dir,
                migrationStore = InMemoryPracticeMigrationStore(version = 4)
            )
            repo3.awaitInitialized()
            assertFalse(repo3.appSettings.value.useRefinedUi)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun backupExportParseAndImport_roundTripsAndRejectsInvalidJson() = runBlocking {
        val repo = createRepo("settings_backup")
        val vm = SettingsViewModel.Factory(repo).create(SettingsViewModel::class.java)

        val allJson = vm.exportAllData()
        val parsedAll = vm.parseBackupData(allJson)
        assertNotNull(parsedAll)
        assertTrue(parsedAll?.teams?.isNotEmpty() == true)

        val selectedJson = vm.exportSelectedData(setOf(BackupCategory.SETTINGS))
        val parsedSelected = vm.parseBackupData(selectedJson)
        assertNotNull(parsedSelected)
        assertTrue(parsedSelected?.teams?.isEmpty() == true)

        assertNull(vm.parseBackupData("not-valid-json"))

        val imported = parsedAll?.let { vm.importAllData(it) } ?: false
        assertTrue(imported)
    }

    @Test
    fun rapidConsecutiveMasterUpdates_doNotLoseEntries() = runBlocking {
        val repo = createRepo("settings_mutex_rapid")
        val vm = SettingsViewModel(repo)
        val collector = launch(testDispatcher) { vm.appSettings.collect {} }
        try {
            vm.addSavedLocation("第1球場")
            vm.addSavedLocation("第2球場")
            vm.addSavedLocation("第3球場")
            val updated = vm.appSettings.first {
                it.savedLocations.containsAll(listOf("第1球場", "第2球場", "第3球場"))
            }
            assertEquals(listOf("第1球場", "第2球場", "第3球場"), updated.savedLocations)

            vm.addSavedTournament("春季大会")
            vm.addSavedTournament("夏季大会")
            val updatedTournaments = vm.appSettings.first {
                it.savedTournaments.containsAll(listOf("春季大会", "夏季大会"))
            }
            assertEquals(listOf("春季大会", "夏季大会"), updatedTournaments.savedTournaments)
        } finally {
            collector.cancel()
        }
    }
}
