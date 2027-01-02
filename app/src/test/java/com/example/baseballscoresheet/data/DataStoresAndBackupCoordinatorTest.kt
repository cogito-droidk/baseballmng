package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.detail.ScorebookConfig
import com.example.baseballscoresheet.ui.stats.BoardTeam
import com.example.baseballscoresheet.ui.stats.TournamentBoard
import com.example.baseballscoresheet.ui.stats.TournamentBoardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoresAndBackupCoordinatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        ScorebookConfig.resetToDefault()
    }

    // --- SettingsDataStore ---

    @Test
    fun settingsDataStore_normalizesClampsAndPersistsAcrossReload() = runBlocking {
        val dir = tempFolder.newFolder("settings_store")
        val jsonStore = JsonFileStore(dir)
        val store = SettingsDataStore(jsonStore, Dispatchers.Unconfined)

        store.loadAll()
        assertEquals(AppSettings(), store.appSettings.value)

        store.updateThemeMode(ThemeMode.DARK)
        store.updateThemeColor(AppThemeColor.NAVY)
        store.updateAutoCheckAppUpdate(false)
        store.updateUmpireVoiceSettings("  審判ボイス  ", UmpireVoiceStyle.FAST)
        store.updateDefaultStatsPeriod("CUSTOM", " 2026-04-01 ", " 2026-09-30 ")
        store.updateStatsDisplaySettings(
            hiddenSummaryKeys = listOf("a", "b", "a"),
            hiddenBattingKeys = listOf("x", "x"),
            hiddenPitchingKeys = listOf("p1")
        )
        store.updateStatsQualificationFactors(paFactor = Double.NaN, inningsFactor = 99.0)
        store.updatePracticeAnalyticsExclusions(
            excludedMenus = listOf("  休憩 ", "", "休憩", "片付け"),
            excludedCategories = listOf(" 休憩", "  ")
        )
        store.updateSavedLocations(listOf(" 市民球場 ", "", "市民球場", "第二球場"))
        store.updateSavedTournaments(listOf(" 春季大会 ", "春季大会"))
        store.updateDefaultSheetInnings(99)
        store.updateScoreInputMode(ScoreInputMode.SIMPLE)
        store.updateScorebookSymbols(ScorebookSymbols(walk = "BB"))

        val s = store.appSettings.value
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertEquals(AppThemeColor.NAVY, s.themeColor)
        assertFalse(s.autoCheckAppUpdate)
        assertEquals("審判ボイス", s.umpireVoiceName)
        assertEquals(UmpireVoiceStyle.FAST, s.umpireVoiceStyle)
        assertEquals("2026-04-01", s.defaultStatsCustomStart)
        assertEquals("2026-09-30", s.defaultStatsCustomEnd)
        assertEquals(listOf("a", "b"), s.statsHiddenSummaryKeys)
        assertEquals(listOf("x"), s.statsHiddenBattingKeys)
        assertEquals(AppSettings.DEFAULT_QUALIFIED_PA_FACTOR, s.statsQualifiedPaFactor, 0.0001)
        assertEquals(AppSettings.MAX_QUALIFIED_FACTOR, s.statsQualifiedInningsFactor, 0.0001)
        assertEquals(listOf("休憩", "片付け"), s.practiceAnalyticsExcludedMenus)
        assertEquals(listOf("休憩"), s.practiceAnalyticsExcludedCategories)
        assertEquals(listOf("市民球場", "第二球場"), s.savedLocations)
        assertEquals(listOf("春季大会"), s.savedTournaments)
        assertEquals(15, s.defaultSheetInnings)
        assertEquals(15, ScorebookConfig.defaultSheetInnings)
        assertEquals("BB", ScorebookConfig.walkSymbol)

        store.resetScorebookSymbols()
        assertEquals(ScorebookSymbols(), store.appSettings.value.scorebookSymbols)
        assertEquals("B", ScorebookConfig.walkSymbol)

        // 別インスタンスで再読み込みしても値が維持される
        val reloaded = SettingsDataStore(JsonFileStore(dir), Dispatchers.Unconfined)
        reloaded.loadAll()
        assertEquals(store.appSettings.value, reloaded.appSettings.value)
    }

    // --- UmpireDataStore ---

    @Test
    fun umpireDataStore_savesClearsAndSortsHistories() = runBlocking {
        val dir = tempFolder.newFolder("umpire_store")
        val store = UmpireDataStore(JsonFileStore(dir), Dispatchers.Unconfined)
        store.loadAll()
        assertNull(store.umpireState.value)

        val state = UmpireSavedState(
            strikes = 1,
            balls = 2,
            outs = 1,
            batterNumber = 4,
            isTopInning = false,
            isHomeBattingFirst = false,
            visitorPitchers = listOf(PitcherStateSerializable("1", 30)),
            visitorCurrentPitcherIndex = 0,
            homePitchers = listOf(PitcherStateSerializable("10", 25)),
            homeCurrentPitcherIndex = 0,
            visitorInningScores = listOf(1, 0, 1),
            homeInningScores = listOf(2, 2, 0),
            inning = 3,
            isVibrationEnabled = true,
            changeRuleText = "",
            isMuted = false,
            pitchLimit1 = 60,
            pitchLimit2 = 70,
            maxInnings = 7,
            durationMinutes = 90,
            startTimeHour = 9,
            startTimeMinute = 0,
            isLocked = false,
            history = emptyList()
        )
        store.saveUmpireState(state)
        assertEquals(state, store.umpireState.value)
        assertEquals(state, store.getUmpireState())

        val h1 = UmpireGameHistory(id = 1L, recordedAt = 1000L, title = "第1試合", visitorTeamName = "A", homeTeamName = "B")
        val h2 = UmpireGameHistory(id = 2L, recordedAt = 2000L, title = "第2試合", visitorTeamName = "C", homeTeamName = "D")
        store.insertUmpireHistory(h1)
        store.insertUmpireHistory(h2)
        assertEquals(listOf(2L, 1L), store.umpireHistories.value.map { it.id })

        // 同IDで上書きしても重複しない
        store.insertUmpireHistory(h1.copy(recordedAt = 3000L))
        assertEquals(listOf(1L, 2L), store.umpireHistories.value.map { it.id })

        // 存在しないIDの削除は安全に無視
        store.deleteUmpireHistory(999L)
        assertEquals(2, store.umpireHistories.value.size)

        store.deleteUmpireHistory(1L)
        assertEquals(listOf(2L), store.umpireHistories.value.map { it.id })

        store.clearUmpireState()
        assertNull(store.umpireState.value)
        assertNull(store.getUmpireState())
    }

    // --- AttendanceDataStore ---

    @Test
    fun attendanceDataStore_handlesAutoIdDuplicateDivisionRemovalAndAliases() = runBlocking {
        val dir = tempFolder.newFolder("attendance_store")
        val store = AttendanceDataStore(JsonFileStore(dir), Dispatchers.Unconfined)
        store.loadAll()

        store.insertAttendanceRecord(
            AttendanceRecord(
                id = 0L,
                teamId = 1L,
                date = "2026-05-01",
                title = "  午前練習  ",
                divisionIds = listOf(3L, 1L, 3L),
                guestPlayerNames = listOf(" 体験A ", "", "体験A")
            ),
            currentMyTeamSeasonId = { 10L }
        )
        val saved = store.attendanceRecords.value.single()
        assertTrue(saved.id > 0L)
        assertEquals(10L, saved.seasonId)
        assertEquals("午前練習", saved.title)
        assertEquals(listOf(1L, 3L), saved.divisionIds)
        assertEquals(listOf("体験A"), saved.guestPlayerNames)

        // 存在しないIDの複製は null
        assertNull(store.duplicateAttendanceRecord(99999L, "2026-05-02"))

        // 複製: 空日付なら元の日付を維持
        val duplicated = requireNotNull(store.duplicateAttendanceRecord(saved.id, "  "))
        assertEquals("2026-05-01", duplicated.date)
        assertEquals("午前練習 (コピー)", duplicated.title)

        // 部門参照の削除
        store.removeDivisionReference(1L)
        assertTrue(store.attendanceRecords.value.all { 1L !in it.divisionIds })

        // エイリアスのアップサート（空キーは無視、重複は上書き）
        store.upsertAttendanceImportAliases(emptyList())
        store.upsertAttendanceImportAliases(
            listOf(
                AttendanceImportAlias(1L, " ", AttendanceImportAliasTargetType.PLAYER, 1L),
                AttendanceImportAlias(1L, "たろう", AttendanceImportAliasTargetType.PLAYER, 100L),
                AttendanceImportAlias(1L, "あき", AttendanceImportAliasTargetType.COACH, 200L)
            )
        )
        assertEquals(listOf("あき", "たろう"), store.attendanceImportAliases.value.map { it.normalizedSourceName })

        store.upsertAttendanceImportAliases(
            listOf(AttendanceImportAlias(1L, "たろう", AttendanceImportAliasTargetType.PLAYER, 101L))
        )
        assertEquals(101L, store.attendanceImportAliases.value.first { it.normalizedSourceName == "たろう" }.targetId)
    }

    // --- DispatchDataStore ---

    @Test
    fun dispatchDataStore_clampsCapacitySyncsSeasonsAndCascadesDelete() = runBlocking {
        val dir = tempFolder.newFolder("dispatch_store")
        val store = DispatchDataStore(JsonFileStore(dir), Dispatchers.Unconfined)
        store.loadAll()

        val vehicleId = store.insertVehicle(
            TeamVehicle(
                id = 0L,
                teamId = 1L,
                name = "  山田車  ",
                normalCapacity = 50,
                luggageCapacity = -3,
                familyPlayerIds = listOf(10L, 10L),
                divisionIds = listOf(2L, 1L, 2L)
            ),
            currentSeasonIdForTeam = { 100L },
            syncCurrentSeason = true
        )
        val savedVehicle = store.vehicles.value.single()
        assertEquals(vehicleId, savedVehicle.id)
        assertEquals("山田車", savedVehicle.name)
        assertEquals(20, savedVehicle.normalCapacity)
        assertEquals(0, savedVehicle.luggageCapacity)
        assertEquals(listOf(10L), savedVehicle.familyPlayerIds)
        assertEquals(listOf(1L, 2L), savedVehicle.divisionIds)
        assertEquals(1, store.seasonVehicles.value.size)

        // 過去年度の upsertSeasonVehicle は vehicles 本体へは反映されない
        store.upsertSeasonVehicle(
            SeasonVehicle(seasonId = 99L, vehicleId = vehicleId, isActive = false, divisionIds = emptyList()),
            isCurrentSeason = { it == 100L }
        )
        assertTrue(store.vehicles.value.single().isActive)

        // 現在年度の upsertSeasonVehicle は vehicles 本体へ反映される
        store.upsertSeasonVehicle(
            SeasonVehicle(seasonId = 100L, vehicleId = vehicleId, isActive = false, divisionIds = listOf(5L)),
            isCurrentSeason = { it == 100L }
        )
        assertFalse(store.vehicles.value.single().isActive)
        assertEquals(listOf(5L), store.vehicles.value.single().divisionIds)

        // 車両削除で seasonVehicles もカスケード削除
        store.deleteVehicle(vehicleId)
        assertTrue(store.vehicles.value.isEmpty())
        assertTrue(store.seasonVehicles.value.isEmpty())
    }

    // --- BackupCoordinator ---

    @Test
    fun backupCoordinator_rejectsUnsupportedVersionAndRollsBackOnError() = runBlocking {
        val dir = tempFolder.newFolder("backup_coord")
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val practiceStore = PracticeDataStore(jsonStore, InMemoryPracticeMigrationStore(), io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)
        val umpireStore = UmpireDataStore(jsonStore, io)
        val settingsStore = SettingsDataStore(jsonStore, io)

        val coordinator = BackupCoordinator(
            teamStore = teamStore,
            gameStore = gameStore,
            practiceStore = practiceStore,
            attendanceStore = attendanceStore,
            dispatchStore = dispatchStore,
            umpireStore = umpireStore,
            settingsStore = settingsStore,
            ioDispatcher = io
        )

        teamStore.insertTeam(Team(1L, "オリジナルチーム", "オリ", isMyTeam = true))
        settingsStore.updateThemeMode(ThemeMode.LIGHT)

        // 未対応バージョンは拒否され、既存データを維持
        val futureBackup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION + 1,
            teams = listOf(Team(2L, "未来チーム", "未来", isMyTeam = true))
        )
        assertFalse(coordinator.importAllData(futureBackup))
        assertNotNull(coordinator.lastImportError)
        assertEquals("オリジナルチーム", teamStore.teams.value.single().name)

        // onBeforeFinalize で例外発生時はロールバック
        val failingBackup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            includedCategories = listOf(BackupCategory.TEAM_ROSTER.name, BackupCategory.SETTINGS.name),
            teams = listOf(Team(99L, "破壊チーム", "破", isMyTeam = true)),
            appSettings = AppSettings(themeMode = ThemeMode.DARK)
        )
        val ok = coordinator.importAllData(failingBackup, onBeforeFinalize = {
            throw IllegalStateException("simulated failure")
        })
        assertFalse(ok)
        assertEquals("simulated failure", coordinator.lastImportError)
        assertEquals("オリジナルチーム", teamStore.teams.value.single().name)
        assertEquals(ThemeMode.LIGHT, settingsStore.appSettings.value.themeMode)
    }

    @Test
    fun backupCoordinator_exportsPartialCategoriesAndMigratesLegacyPlanLineups() = runBlocking {
        val dir = tempFolder.newFolder("backup_partial")
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val practiceStore = PracticeDataStore(jsonStore, InMemoryPracticeMigrationStore(), io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)
        val umpireStore = UmpireDataStore(jsonStore, io)
        val settingsStore = SettingsDataStore(jsonStore, io)

        val coordinator = BackupCoordinator(
            teamStore, gameStore, practiceStore, attendanceStore, dispatchStore, umpireStore, settingsStore, io
        )

        teamStore.insertTeam(Team(1L, "自チーム", "自", isMyTeam = true))
        settingsStore.updateThemeMode(ThemeMode.DARK)

        // 部分エクスポート（SETTINGS のみ）
        val partialJson = coordinator.exportSelectedData(setOf(BackupCategory.SETTINGS))
        val decodedPartial = requireNotNull(BackupCodec.decode(partialJson))
        assertTrue(decodedPartial.isPartialBackup)
        assertEquals(listOf(BackupCategory.SETTINGS.name), decodedPartial.includedCategories)
        assertTrue(decodedPartial.teams.isEmpty())
        assertEquals(ThemeMode.DARK, decodedPartial.appSettings.themeMode)

        // 全カテゴリエクスポートは includedCategories == null
        val fullJson = coordinator.exportSelectedData(BackupCategory.entries.toSet())
        val decodedFull = requireNotNull(BackupCodec.decode(fullJson))
        assertFalse(decodedFull.isPartialBackup)
        assertNull(decodedFull.includedCategories)

        // レガシーバックアップ（planLineups == null）で lineups から planLineups を分離復元する
        val legacyBackup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            includedCategories = listOf(BackupCategory.GAMES_AND_STATS.name, BackupCategory.LINEUP_PLANS.name),
            games = listOf(Game(id = 10L, date = "2026-05-01", homeTeamId = 1L, visitorTeamId = 2L, location = "市民球場", memo = "")),
            lineupPlans = listOf(LineupPlan(id = 20L, teamId = 1L, date = "2026-05-01", title = "Aプラン", createdAt = 1000L)),
            lineups = listOf(
                GameLineup(gameId = 10L, teamId = 1L, playerId = 100L, battingOrder = 1, position = "投", isStarter = true),
                GameLineup(gameId = 20L, teamId = 1L, playerId = 101L, battingOrder = 1, position = "捕", isStarter = true)
            ),
            planLineups = null
        )
        assertTrue(coordinator.importAllData(legacyBackup))
        assertEquals(listOf(100L), gameStore.gameLineups.value.map { it.playerId })
        assertEquals(listOf(101L), gameStore.planLineups.value.map { it.playerId })
    }

    @Test
    fun backupCoordinator_roundTripsTournamentBoardsAndHandlesLegacyMissingField() = runBlocking {
        val dir = tempFolder.newFolder("backup_boards")
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val practiceStore = PracticeDataStore(jsonStore, InMemoryPracticeMigrationStore(), io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)
        val umpireStore = UmpireDataStore(jsonStore, io)
        val settingsStore = SettingsDataStore(jsonStore, io)

        var storedBoards: List<TournamentBoard> = listOf(
            TournamentBoard(
                id = "board-1",
                title = "春季リーグ",
                tournamentName = "春季大会",
                type = TournamentBoardType.LEAGUE,
                teams = listOf(
                    BoardTeam(id = "t1", name = "自チーム", shortName = "自", isMyTeam = true),
                    BoardTeam(id = "t2", name = "相手チーム", shortName = "相")
                ),
                updatedAt = 12345L
            )
        )
        val coordinator = BackupCoordinator(
            teamStore = teamStore,
            gameStore = gameStore,
            practiceStore = practiceStore,
            attendanceStore = attendanceStore,
            dispatchStore = dispatchStore,
            umpireStore = umpireStore,
            settingsStore = settingsStore,
            ioDispatcher = io,
            tournamentBoardLoader = { storedBoards },
            tournamentBoardSaver = { next ->
                storedBoards = next
                true
            }
        )

        // export -> clear -> import で完全復元
        val exportedJson = coordinator.exportSelectedData(setOf(BackupCategory.GAMES_AND_STATS))
        val decoded = requireNotNull(BackupCodec.decode(exportedJson))
        assertEquals(1, decoded.tournamentBoards?.size)
        assertEquals("board-1", decoded.tournamentBoards?.single()?.id)

        val expected = storedBoards
        storedBoards = emptyList()
        assertTrue(coordinator.importAllData(decoded))
        assertEquals(expected, storedBoards)

        // 旧バックアップ（tournamentBoards キー欠落 JSON = null）では既存大会表を上書きしない
        val legacyJson = """{"formatVersion":1,"games":[]}"""
        val legacyDecoded = requireNotNull(BackupCodec.decode(legacyJson))
        assertNull(legacyDecoded.tournamentBoards)
        assertTrue(coordinator.importAllData(legacyDecoded, selectedCategories = setOf(BackupCategory.GAMES_AND_STATS)))
        assertEquals(expected, storedBoards)
    }

    @Test
    fun backupCoordinator_settingsRestorePreservesLocalAutoBackupSettings() = runBlocking {
        val dir = tempFolder.newFolder("backup_settings_local")
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val practiceStore = PracticeDataStore(jsonStore, InMemoryPracticeMigrationStore(), io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)
        val umpireStore = UmpireDataStore(jsonStore, io)
        val settingsStore = SettingsDataStore(jsonStore, io)

        settingsStore.updateThemeMode(ThemeMode.LIGHT)
        settingsStore.updateAutoBackupSettings(
            enabled = true,
            treeUri = "content://local-device/tree/backup",
            folderLabel = "端末バックアップ"
        )
        settingsStore.recordAutoBackupResult(lastSyncedAt = 9999L, lastError = "local error")
        settingsStore.dismissAutoBackupPrompt()

        val coordinator = BackupCoordinator(
            teamStore = teamStore,
            gameStore = gameStore,
            practiceStore = practiceStore,
            attendanceStore = attendanceStore,
            dispatchStore = dispatchStore,
            umpireStore = umpireStore,
            settingsStore = settingsStore,
            ioDispatcher = io
        )

        val otherDeviceBackup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            includedCategories = listOf(BackupCategory.SETTINGS.name),
            appSettings = AppSettings(
                themeMode = ThemeMode.DARK,
                autoBackupEnabled = false,
                autoBackupTreeUri = "content://other-device/tree/other",
                autoBackupFolderLabel = "別端末フォルダ",
                autoBackupLastSyncedAt = 1111L,
                autoBackupLastError = "other error",
                autoBackupPromptDismissed = false
            )
        )

        assertTrue(coordinator.importAllData(otherDeviceBackup))
        val restored = settingsStore.appSettings.value
        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertTrue(restored.autoBackupEnabled)
        assertEquals("content://local-device/tree/backup", restored.autoBackupTreeUri)
        assertEquals("端末バックアップ", restored.autoBackupFolderLabel)
        assertEquals(9999L, restored.autoBackupLastSyncedAt)
        assertEquals("local error", restored.autoBackupLastError)
        assertTrue(restored.autoBackupPromptDismissed)
    }

    @Test
    fun backupCoordinator_runsEnsureMyTeamBeforeOnBeforeFinalize() = runBlocking {
        val dir = tempFolder.newFolder("backup_order")
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val dispatchStore = DispatchDataStore(jsonStore, io)
        val teamStore = TeamDataStore(jsonStore, dispatchStore, io)
        val gameStore = GameDataStore(jsonStore, io)
        val practiceStore = PracticeDataStore(jsonStore, InMemoryPracticeMigrationStore(), io)
        val attendanceStore = AttendanceDataStore(jsonStore, io)
        val umpireStore = UmpireDataStore(jsonStore, io)
        val settingsStore = SettingsDataStore(jsonStore, io)
        val coordinator = BackupCoordinator(
            teamStore = teamStore,
            gameStore = gameStore,
            practiceStore = practiceStore,
            attendanceStore = attendanceStore,
            dispatchStore = dispatchStore,
            umpireStore = umpireStore,
            settingsStore = settingsStore,
            ioDispatcher = io
        )
        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            includedCategories = listOf(BackupCategory.TEAM_ROSTER.name),
            teams = listOf(Team(1L, "復旧チーム", "復", isMyTeam = true))
        )
        var seasonExistsBeforeFinalize = false
        val ok = coordinator.importAllData(backup) {
            seasonExistsBeforeFinalize = teamStore.teamSeasons.value.isNotEmpty()
        }
        assertTrue(ok)
        assertTrue(seasonExistsBeforeFinalize)
    }

    @Test
    fun practiceToolsStore_deleteSummariesForPlayer_removesFormCheckRecordsOnlyForTargetPlayer() = runBlocking {
        val dir = tempFolder.newFolder("practice_tools_cleanup")
        val jsonStore = JsonFileStore(dir)
        val io = Dispatchers.Unconfined
        val store = PracticeToolsDataStore(jsonStore, io)
        val diag = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, emptyList())

        val targetRec = FormCheckRecord(
            id = 1L,
            playerId = 10L,
            mode = FormCheckMode.PITCHING,
            videoUri = "file:///local/form_1.mp4",
            durationMs = 3000L,
            measuredAt = 1000L,
            frames = emptyList(),
            diagnosis = diag
        )
        val otherRec = targetRec.copy(id = 2L, playerId = 20L, videoUri = "file:///local/form_2.mp4")
        val unassignedRec = targetRec.copy(id = 3L, playerId = null, videoUri = "file:///local/form_3.mp4")

        assertTrue(store.saveFormCheckRecord(targetRec))
        assertTrue(store.saveFormCheckRecord(otherRec))
        assertTrue(store.saveFormCheckRecord(unassignedRec))
        assertEquals(3, store.data.value.formCheckRecords.size)

        assertTrue(store.deleteSummariesForPlayer(10L))
        assertEquals(listOf(2L, 3L), store.data.value.formCheckRecords.map { it.id }.sorted())

        // 永続化後（再ロード）も削除が維持されること
        val reloaded = PracticeToolsDataStore(jsonStore, io)
        reloaded.loadAll()
        assertEquals(listOf(2L, 3L), reloaded.data.value.formCheckRecords.map { it.id }.sorted())
    }

    @Test
    fun backupCoordinator_roundTripsPracticeToolsDataWithFormCheckRecords() = runBlocking {
        val srcDir = tempFolder.newFolder("backup_tools_src")
        val dstDir = tempFolder.newFolder("backup_tools_dst")
        val io = Dispatchers.Unconfined

        val srcJson = JsonFileStore(srcDir)
        val srcDispatch = DispatchDataStore(srcJson, io)
        val srcTeam = TeamDataStore(srcJson, srcDispatch, io)
        val srcGame = GameDataStore(srcJson, io)
        val srcPractice = PracticeDataStore(srcJson, InMemoryPracticeMigrationStore(), io)
        val srcAttendance = AttendanceDataStore(srcJson, io)
        val srcUmpire = UmpireDataStore(srcJson, io)
        val srcSettings = SettingsDataStore(srcJson, io)
        val srcTools = PracticeToolsDataStore(srcJson, io)

        val frames = listOf(
            PoseFrame(100L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.2f, 0.5f, 0.95f))),
            PoseFrame(400L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.7f, 0.25f, 0.90f)))
        )
        val record = FormCheckRecord(
            id = 5001L,
            playerId = 10L,
            mode = FormCheckMode.BATTING,
            videoUri = "file:///data/user/0/app/files/form_check_videos/form_5001.mp4",
            durationMs = 8_000L,
            measuredAt = 1_750_000_000_000L,
            frames = frames,
            diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, frames),
            clipStartMs = 1_200L,
            clipEndMs = 4_700L,
            peakActionMs = 3_200L
        )
        assertTrue(srcTools.saveFormCheckRecord(record))
        assertTrue(srcTools.saveSpeedGunSession(playerId = 10L, distanceMeters = 16.0, sessionSpeedsKmh = listOf(88.5), measuredAt = 1000L))
        assertTrue(srcTools.updateSettings(PracticeToolsSettings(speedSoundStopEnabled = true)))

        val srcCoordinator = BackupCoordinator(
            teamStore = srcTeam,
            gameStore = srcGame,
            practiceStore = srcPractice,
            attendanceStore = srcAttendance,
            dispatchStore = srcDispatch,
            umpireStore = srcUmpire,
            settingsStore = srcSettings,
            ioDispatcher = io,
            practiceToolsStore = srcTools
        )

        val json = srcCoordinator.exportSelectedData(BackupCategory.entries.toSet())
        val decoded = requireNotNull(BackupCodec.decode(json))

        val dstJson = JsonFileStore(dstDir)
        val dstDispatch = DispatchDataStore(dstJson, io)
        val dstTeam = TeamDataStore(dstJson, dstDispatch, io)
        val dstGame = GameDataStore(dstJson, io)
        val dstPractice = PracticeDataStore(dstJson, InMemoryPracticeMigrationStore(), io)
        val dstAttendance = AttendanceDataStore(dstJson, io)
        val dstUmpire = UmpireDataStore(dstJson, io)
        val dstSettings = SettingsDataStore(dstJson, io)
        val dstTools = PracticeToolsDataStore(dstJson, io)
        val dstCoordinator = BackupCoordinator(
            teamStore = dstTeam,
            gameStore = dstGame,
            practiceStore = dstPractice,
            attendanceStore = dstAttendance,
            dispatchStore = dstDispatch,
            umpireStore = dstUmpire,
            settingsStore = dstSettings,
            ioDispatcher = io,
            practiceToolsStore = dstTools
        )

        assertTrue(dstCoordinator.importAllData(decoded))
        val restored = dstTools.data.value
        assertEquals(listOf(record), restored.formCheckRecords)
        assertEquals(true, restored.settings.speedSoundStopEnabled)
        assertEquals(1, restored.speedGunSummaries.size)
    }
}
