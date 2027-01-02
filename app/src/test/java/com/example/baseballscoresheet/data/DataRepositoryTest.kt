package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.detail.ScorebookConfig
import kotlinx.coroutines.async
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

class DataRepositoryTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        ScorebookConfig.resetToDefault()
    }

    private suspend fun createRepo(
        dirName: String = "repo",
        migrationStore: PracticeMigrationStore = InMemoryPracticeMigrationStore(version = 4)
    ): DefaultDataRepository {
        val dir = tempFolder.newFolder(dirName)
        val repo = DefaultDataRepository(baseDir = dir, migrationStore = migrationStore)
        repo.awaitInitialized()
        return repo
    }

    @Test
    fun initialSetup_seedsDefaultTeamPlayersCoachesPresetsSeasonAndDrills() = runBlocking {
        val repo = createRepo()

        assertTrue(repo.teams.value.any { it.isMyTeam })
        assertTrue(repo.players.value.isNotEmpty())
        assertTrue(repo.coaches.value.isNotEmpty())
        assertTrue(repo.presets.value.isNotEmpty())
        assertTrue(repo.teamSeasons.value.any { it.isCurrent })
        assertTrue(repo.practicePresets.value.isNotEmpty())
        assertTrue(repo.rotationStationTemplates.value.isNotEmpty())
        assertTrue(repo.drillNotes.value.isNotEmpty())
    }

    @Test
    fun teamAndPlayerCrud_cascadesDeleteAndSetMyTeam() = runBlocking {
        val repo = createRepo()

        val opponent = Team(id = 200L, name = "相手クラブ", abbreviation = "相手", isMyTeam = false)
        repo.insertTeam(opponent)
        assertTrue(repo.teams.value.any { it.id == 200L })

        val player = Player(
            id = 2001L,
            teamId = 200L,
            name = "テスト 選手",
            kana = "てすと せんしゅ",
            defaultUniformNumber = 18,
            throwBat = "右投右打",
            grade = "6年"
        )
        repo.insertPlayer(player)
        assertTrue(repo.players.value.any { it.id == 2001L })

        repo.setMyTeam(200L)
        assertEquals(200L, repo.teams.value.first { it.isMyTeam }.id)
        assertEquals(1, repo.teams.value.count { it.isMyTeam })

        // 選手削除で seasonPlayers も連動削除されること
        val currentSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id
        repo.upsertSeasonPlayer(SeasonPlayer(seasonId = currentSeasonId, playerId = 2001L, uniformNumber = 18))
        assertTrue(repo.seasonPlayers.value.any { it.playerId == 2001L })
        repo.deletePlayer(2001L)
        assertFalse(repo.players.value.any { it.id == 2001L })
        assertFalse(repo.seasonPlayers.value.any { it.playerId == 2001L })

        // チーム削除で紐づく選手もカスケード削除されること
        repo.insertPlayer(player.copy(id = 2002L))
        repo.deleteTeam(200L)
        assertFalse(repo.teams.value.any { it.id == 200L })
        assertFalse(repo.players.value.any { it.teamId == 200L })
    }

    @Test
    fun coachAndSeasonCrud_syncsCurrentSeasonAndCreatesCopiedSeason() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val initialSeason = repo.teamSeasons.value.first { it.teamId == myTeamId && it.isCurrent }

        val coach = Coach(id = 900L, teamId = myTeamId, name = "新規 コーチ", role = "コーチ", label = "5年父")
        repo.insertCoach(coach)
        repo.upsertSeasonCoach(
            SeasonCoach(seasonId = initialSeason.id, coachId = 900L, role = "ヘッドコーチ", label = "5年父")
        )
        assertEquals("ヘッドコーチ", repo.coaches.value.first { it.id == 900L }.role)

        // 最後の1年度は削除不可
        repo.deleteSeason(initialSeason.id)
        assertEquals(1, repo.teamSeasons.value.count { it.teamId == myTeamId })

        // 新年度作成（コピー・現在年度切替）
        val nextSeason = repo.createSeason(
            teamId = myTeamId,
            name = "2027年度",
            fiscalYear = 2027,
            copyFromSeasonId = initialSeason.id,
            advanceGrades = true,
            deactivateGraduated = true,
            resetUniformNumbers = false,
            setAsCurrent = true
        )
        assertTrue(repo.teamSeasons.value.first { it.id == nextSeason.id }.isCurrent)
        assertFalse(repo.teamSeasons.value.first { it.id == initialSeason.id }.isCurrent)
        assertTrue(repo.seasonPlayers.value.any { it.seasonId == nextSeason.id })

        // 2年度以上あれば削除可能で、残り年度が current に戻る
        repo.deleteSeason(nextSeason.id)
        assertFalse(repo.teamSeasons.value.any { it.id == nextSeason.id })
        assertTrue(repo.teamSeasons.value.first { it.id == initialSeason.id }.isCurrent)

        // コーチ削除で seasonCoaches も連動削除
        repo.deleteCoach(900L)
        assertFalse(repo.coaches.value.any { it.id == 900L })
        assertFalse(repo.seasonCoaches.value.any { it.coachId == 900L })
    }

    @Test
    fun teamDivisionDelete_cleansUpAcrossAllDomains() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id

        val divId = repo.insertTeamDivision(
            TeamDivision(id = 0L, teamId = myTeamId, name = "  Aチーム  ", shortName = " A ")
        )
        assertEquals("Aチーム", repo.teamDivisions.value.first { it.id == divId }.name)
        assertEquals("A", repo.teamDivisions.value.first { it.id == divId }.shortName)

        // 各ドメインに divId を紐づける
        val player = repo.players.value.first()
        repo.insertPlayer(player.copy(divisionIds = listOf(divId)))
        repo.upsertSeasonPlayer(
            SeasonPlayer(seasonId = currentSeasonId, playerId = player.id, divisionIds = listOf(divId))
        )
        repo.insertGame(
            Game(
                id = 500L, date = "2026-05-01", homeTeamId = myTeamId, visitorTeamId = 2L,
                location = "球場", memo = "", divisionId = divId
            )
        )
        repo.insertLineupPlan(
            LineupPlan(
                id = 600L, teamId = myTeamId, date = "2026-05-01",
                title = "オーダー案", createdAt = 1000L, divisionId = divId
            )
        )
        repo.insertPracticePlan(
            PracticePlan(
                id = 700L, teamId = myTeamId, date = "2026-05-02",
                title = "午前練習", divisionIds = listOf(divId)
            )
        )
        repo.insertAttendanceRecord(
            AttendanceRecord(
                id = 800L, teamId = myTeamId, date = "2026-05-02",
                title = "出欠", divisionIds = listOf(divId)
            )
        )
        val vehicleId = repo.insertVehicle(
            TeamVehicle(id = 0L, teamId = myTeamId, name = "テスト車", divisionIds = listOf(divId))
        )
        repo.insertDispatchPlan(
            DispatchPlan(
                id = 900L, teamId = myTeamId, date = "2026-05-02",
                title = "配車", divisionId = divId
            )
        )

        // 部門削除 → 全ドメインから除去されること
        repo.deleteTeamDivision(divId)

        assertFalse(repo.teamDivisions.value.any { it.id == divId })
        assertFalse(divId in repo.players.value.first { it.id == player.id }.divisionIds)
        assertFalse(divId in repo.seasonPlayers.value.first { it.playerId == player.id && it.seasonId == currentSeasonId }.divisionIds)
        assertNull(repo.games.value.first { it.id == 500L }.divisionId)
        assertNull(repo.lineupPlans.value.first { it.id == 600L }.divisionId)
        assertFalse(divId in repo.practicePlans.value.first { it.id == 700L }.divisionIds)
        assertFalse(divId in repo.attendanceRecords.value.first { it.id == 800L }.divisionIds)
        assertFalse(divId in repo.vehicles.value.first { it.id == vehicleId }.divisionIds)
        assertFalse(divId in repo.seasonVehicles.value.first { it.vehicleId == vehicleId }.divisionIds)
        assertNull(repo.dispatchPlans.value.first { it.id == 900L }.divisionId)
    }

    @Test
    fun gameLineupPitchAndSubstitutionCrud_snapshotsUniformAndCascadesDelete() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id
        val player = repo.players.value.first { it.teamId == myTeamId }

        val game = Game(
            id = 1000L,
            date = "2026-06-01",
            homeTeamId = myTeamId,
            visitorTeamId = 999L,
            location = "市民球場",
            memo = "公式戦"
        )
        repo.insertGame(game)
        assertEquals(currentSeasonId, repo.games.value.first { it.id == 1000L }.seasonId)

        // 背番号未指定のラインナップを挿入するとスナップショットが自動付与されること
        repo.insertLineups(
            listOf(
                GameLineup(
                    gameId = 1000L,
                    playerId = player.id,
                    teamId = myTeamId,
                    battingOrder = 1,
                    position = "ピッチャー",
                    isStarter = true,
                    uniformNumber = null
                )
            )
        )
        val savedLineup = repo.lineups.value.first { it.gameId == 1000L && it.playerId == player.id }
        assertEquals(player.defaultUniformNumber, savedLineup.uniformNumber)

        // 投球記録・Undo・削除
        val pitch1 = PitchRecord(
            id = 1L, gameId = 1000L, inning = 1, isTop = true,
            batterId = player.id, pitcherId = player.id, pitchNumberInAtBat = 1,
            pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"
        )
        val pitch2 = pitch1.copy(id = 2L, pitchNumberInAtBat = 2, pitchResult = "ストライク")
        repo.insertPitchRecord(pitch1)
        repo.insertPitchRecord(pitch2)
        assertEquals(2, repo.pitchRecords.value.count { it.gameId == 1000L })

        repo.deleteLastPitchRecord(1000L)
        assertEquals(listOf(1L), repo.pitchRecords.value.filter { it.gameId == 1000L }.map { it.id })

        // 交代記録
        repo.insertSubstitutions(
            listOf(
                GameSubstitution(
                    id = 10L, gameId = 1000L, inning = 3, isTop = false,
                    teamId = myTeamId, battingOrder = 1, outPlayerId = player.id, inPlayerId = player.id,
                    type = "代打"
                )
            )
        )
        assertEquals(1, repo.substitutions.value.count { it.gameId == 1000L })

        // 試合削除で lineup / pitchRecords / substitutions がカスケード削除されること
        repo.deleteGame(1000L)
        assertFalse(repo.games.value.any { it.id == 1000L })
        assertTrue(repo.lineups.value.none { it.gameId == 1000L })
        assertTrue(repo.pitchRecords.value.none { it.gameId == 1000L })
        assertTrue(repo.substitutions.value.none { it.gameId == 1000L })
    }

    @Test
    fun exportAndImportGameData_roundTripsGameWithTeamsAndPlayers() = runBlocking {
        val sourceRepo = createRepo("source_game")
        val myTeamId = sourceRepo.teams.value.first { it.isMyTeam }.id
        val visitorTeam = Team(id = 300L, name = "ビジターズ", abbreviation = "ビジ")
        sourceRepo.insertTeam(visitorTeam)
        val visitorPlayer = Player(
            id = 3001L, teamId = 300L, name = "相手 太郎", kana = "あいて たろう",
            defaultUniformNumber = 7, throwBat = "右投右打"
        )
        sourceRepo.insertPlayer(visitorPlayer)

        val game = Game(
            id = 5555L, date = "2026-07-01", homeTeamId = myTeamId, visitorTeamId = 300L,
            location = "河川敷", memo = "練習試合"
        )
        sourceRepo.insertGame(game)
        sourceRepo.insertLineups(
            listOf(
                GameLineup(5555L, visitorPlayer.id, 300L, 1, "センター", true, 7)
            )
        )
        sourceRepo.insertPitchRecord(
            PitchRecord(
                id = 50L, gameId = 5555L, inning = 1, isTop = true,
                batterId = visitorPlayer.id, pitcherId = 101L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )

        val exportedJson = sourceRepo.exportGameData(5555L)
        assertNotNull(exportedJson)

        val targetRepo = createRepo("target_game")
        assertTrue(targetRepo.importGameData(exportedJson!!))
        assertTrue(targetRepo.teams.value.any { it.id == 300L })
        assertTrue(targetRepo.players.value.any { it.id == 3001L })
        assertTrue(targetRepo.games.value.any { it.id == 5555L })
        assertEquals(1, targetRepo.lineups.value.count { it.gameId == 5555L })
        assertEquals(1, targetRepo.pitchRecords.value.count { it.gameId == 5555L })
    }

    @Test
    fun lineupPlanAndPresetCrud_worksAndDeletesLinkedLineups() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val player = repo.players.value.first { it.teamId == myTeamId }

        val plan = LineupPlan(
            id = 7777L, teamId = myTeamId, date = "2026-08-01", title = "大会スタメン", createdAt = 12345L
        )
        repo.insertLineupPlan(plan)
        repo.insertPlanLineups(7777L, listOf(GameLineup(7777L, player.id, myTeamId, 1, "ショート", true)))
        assertEquals(1, repo.lineups.value.count { it.gameId == 7777L })

        repo.deleteLineupPlan(7777L)
        assertFalse(repo.lineupPlans.value.any { it.id == 7777L })
        assertTrue(repo.lineups.value.none { it.gameId == 7777L })

        val preset = GamePreset(id = 88L, name = "カスタムルール", durationMinutes = 80, pitchLimit1 = 50, pitchLimit2 = 60)
        repo.insertPreset(preset)
        assertTrue(repo.presets.value.any { it.id == 88L })
        repo.deletePreset(88L)
        assertFalse(repo.presets.value.any { it.id == 88L })
    }

    @Test
    fun practiceAndDrillNoteCrud_togglesFavoriteAndPersists() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id

        val plan = PracticePlan(id = 400L, teamId = myTeamId, date = "2026-09-01", title = "午後練習")
        repo.insertPracticePlan(plan)
        assertTrue(repo.practicePlans.value.any { it.id == 400L })
        repo.deletePracticePlan(400L)
        assertFalse(repo.practicePlans.value.any { it.id == 400L })

        val note = DrillNote(id = 9999L, title = "ゴロ捕球ドリル", isFavorite = false, createdAt = 9999999999999L)
        repo.insertDrillNote(note)
        assertFalse(repo.drillNotes.value.first { it.id == 9999L }.isFavorite)

        repo.toggleDrillFavorite(9999L)
        assertTrue(repo.drillNotes.value.first { it.id == 9999L }.isFavorite)

        repo.deleteDrillNote(9999L)
        assertFalse(repo.drillNotes.value.any { it.id == 9999L })
    }

    @Test
    fun attendanceCrudAndDuplicate_sortsAndCopiesProperly() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id

        repo.insertAttendanceRecord(
            AttendanceRecord(
                id = 5000L,
                teamId = myTeamId,
                date = "2026-10-01",
                title = "  市民大会  ",
                guestPlayerNames = listOf(" 体験A ", "", "体験A")
            )
        )
        val saved = repo.attendanceRecords.value.first { it.id == 5000L }
        assertEquals("市民大会", saved.title)
        assertEquals(listOf("体験A"), saved.guestPlayerNames)

        val duplicated = repo.duplicateAttendanceRecord(5000L, "2026-10-08")
        assertNotNull(duplicated)
        assertEquals("2026-10-08", duplicated!!.date)
        assertEquals("市民大会 (コピー)", duplicated.title)

        repo.deleteAttendanceRecord(5000L)
        assertFalse(repo.attendanceRecords.value.any { it.id == 5000L })
    }

    @Test
    fun vehicleAndDispatchPlanCrud_syncsSeasonVehicleAndDeletes() = runBlocking {
        val repo = createRepo()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id

        val vehicleId = repo.insertVehicle(
            TeamVehicle(id = 0L, teamId = myTeamId, name = "  田中車  ", normalCapacity = 99, luggageCapacity = -5)
        )
        val savedVehicle = repo.vehicles.value.first { it.id == vehicleId }
        assertEquals("田中車", savedVehicle.name)
        assertEquals(20, savedVehicle.normalCapacity)
        assertEquals(0, savedVehicle.luggageCapacity)
        assertTrue(repo.seasonVehicles.value.any { it.seasonId == currentSeasonId && it.vehicleId == vehicleId })

        repo.upsertSeasonVehicle(SeasonVehicle(seasonId = currentSeasonId, vehicleId = vehicleId, isActive = false))
        assertFalse(repo.vehicles.value.first { it.id == vehicleId }.isActive)

        repo.insertDispatchPlan(
            DispatchPlan(id = 6000L, teamId = myTeamId, date = "2026-10-10", title = "  遠征配車  ")
        )
        assertEquals("遠征配車", repo.dispatchPlans.value.first { it.id == 6000L }.title)

        repo.deleteDispatchPlan(6000L)
        assertFalse(repo.dispatchPlans.value.any { it.id == 6000L })

        repo.deleteVehicle(vehicleId)
        assertFalse(repo.vehicles.value.any { it.id == vehicleId })
        assertFalse(repo.seasonVehicles.value.any { it.vehicleId == vehicleId })
    }

    @Test
    fun umpireStateAndHistoryCrud_persistsAndClears() = runBlocking {
        val repo = createRepo()
        val state = UmpireSavedState(
            strikes = 2, balls = 3, outs = 1, batterNumber = 4,
            isTopInning = true, isHomeBattingFirst = false,
            visitorPitchers = emptyList(), visitorCurrentPitcherIndex = 0,
            homePitchers = emptyList(), homeCurrentPitcherIndex = 0,
            visitorInningScores = listOf(1), homeInningScores = listOf(0),
            inning = 2, isVibrationEnabled = true, changeRuleText = "3アウト",
            isMuted = false, pitchLimit1 = 60, pitchLimit2 = 70, maxInnings = 7,
            durationMinutes = 90, startTimeHour = 9, startTimeMinute = 0,
            isLocked = false, history = emptyList()
        )
        repo.saveUmpireState(state)
        assertEquals(state, repo.umpireState.value)
        assertEquals(state, repo.getUmpireState())

        repo.clearUmpireState()
        assertNull(repo.umpireState.value)
        assertNull(repo.getUmpireState())

        val history = UmpireGameHistory(id = 11L, recordedAt = 1000L, title = "練習試合")
        repo.insertUmpireHistory(history)
        assertEquals(1, repo.umpireHistories.value.size)
        repo.deleteUmpireHistory(11L)
        assertTrue(repo.umpireHistories.value.isEmpty())
    }

    @Test
    fun appSettingsUpdates_clampsNormalizesAndAppliesScorebookConfig() = runBlocking {
        val repo = createRepo()

        repo.updateThemeMode(ThemeMode.DARK)
        repo.updateThemeColor(AppThemeColor.NAVY)
        repo.updateDefaultSheetInnings(99)
        repo.updateSavedLocations(listOf(" 市民球場 ", "", "市民球場", "河川敷"))
        repo.updateSavedTournaments(listOf(" 春季大会 ", "春季大会"))

        val settings = repo.appSettings.value
        assertEquals(ThemeMode.DARK, settings.themeMode)
        assertEquals(AppThemeColor.NAVY, settings.themeColor)
        assertEquals(15, settings.defaultSheetInnings)
        assertEquals(15, ScorebookConfig.defaultSheetInnings)
        assertEquals(listOf("市民球場", "河川敷"), settings.savedLocations)
        assertEquals(listOf("春季大会"), settings.savedTournaments)

        val customSymbols = ScorebookSymbols(ball = "B")
        repo.updateScorebookSymbols(customSymbols)
        assertEquals("B", ScorebookConfig.ballSymbol)

        repo.resetScorebookSymbols()
        assertEquals("●", ScorebookConfig.ballSymbol)
    }

    @Test
    fun persistenceAcrossRestart_reloadsAllDomainsFromDisk() = runBlocking {
        val dir = tempFolder.newFolder("restart_repo")
        val migrationStore = InMemoryPracticeMigrationStore(version = 4)

        val repo1 = DefaultDataRepository(baseDir = dir, migrationStore = migrationStore)
        repo1.awaitInitialized()
        val myTeamId = repo1.teams.value.first { it.isMyTeam }.id

        repo1.insertTeam(Team(id = 888L, name = "永続化テスト", abbreviation = "永続"))
        repo1.insertGame(Game(id = 8881L, date = "2026-11-01", homeTeamId = myTeamId, visitorTeamId = 888L, location = "球場", memo = "確認"))
        repo1.insertPracticePlan(PracticePlan(id = 8882L, teamId = myTeamId, date = "2026-11-02", title = "永続練習"))
        repo1.insertAttendanceRecord(AttendanceRecord(id = 8883L, teamId = myTeamId, date = "2026-11-02", title = "永続出欠"))
        repo1.insertDispatchPlan(DispatchPlan(id = 8884L, teamId = myTeamId, date = "2026-11-02", title = "永続配車"))
        repo1.updateThemeMode(ThemeMode.LIGHT)

        // 別インスタンスで同じディレクトリから読み込み
        val repo2 = DefaultDataRepository(baseDir = dir, migrationStore = migrationStore)
        repo2.awaitInitialized()

        assertTrue(repo2.teams.value.any { it.id == 888L })
        assertTrue(repo2.games.value.any { it.id == 8881L })
        assertTrue(repo2.practicePlans.value.any { it.id == 8882L })
        assertTrue(repo2.attendanceRecords.value.any { it.id == 8883L })
        assertTrue(repo2.dispatchPlans.value.any { it.id == 8884L })
        assertEquals(ThemeMode.LIGHT, repo2.appSettings.value.themeMode)
    }

    @Test
    fun backupExportAndImportAll_roundTripsAndRejectsInvalidJson() = runBlocking {
        val sourceRepo = createRepo("backup_src")
        val myTeamId = sourceRepo.teams.value.first { it.isMyTeam }.id

        sourceRepo.insertGame(Game(id = 9100L, date = "2026-12-01", homeTeamId = myTeamId, visitorTeamId = 2L, location = "A球場", memo = "メモ"))
        sourceRepo.insertPracticePlan(PracticePlan(id = 9200L, teamId = myTeamId, date = "2026-12-02", title = "バックアップ練習"))
        sourceRepo.updateThemeMode(ThemeMode.DARK)

        val backupJson = sourceRepo.exportAllData()
        val parsed = sourceRepo.parseBackupData(backupJson)
        assertNotNull(parsed)
        assertNull(sourceRepo.parseBackupData("invalid json"))
        assertNull(sourceRepo.parseBackupData(""))

        val targetRepo = createRepo("backup_dst")
        assertTrue(targetRepo.importAllData(parsed!!))
        assertTrue(targetRepo.games.value.any { it.id == 9100L })
        assertTrue(targetRepo.practicePlans.value.any { it.id == 9200L })
        assertEquals(ThemeMode.DARK, targetRepo.appSettings.value.themeMode)
    }

    @Test
    fun partialBackupExportAndImport_preservesUnselectedCategories() = runBlocking {
        val sourceRepo = createRepo("partial_src")
        val srcTeamId = sourceRepo.teams.value.first { it.isMyTeam }.id
        sourceRepo.insertPracticePlan(PracticePlan(id = 9500L, teamId = srcTeamId, date = "2026-12-05", title = "移行練習"))
        sourceRepo.updateThemeColor(AppThemeColor.CRIMSON)

        val partialJson = sourceRepo.exportSelectedData(
            setOf(BackupCategory.PRACTICE, BackupCategory.SETTINGS)
        )
        val parsed = sourceRepo.parseBackupData(partialJson)
        assertNotNull(parsed)
        assertTrue(parsed!!.isPartialBackup)

        val targetRepo = createRepo("partial_dst")
        val dstTeamId = targetRepo.teams.value.first { it.isMyTeam }.id
        targetRepo.insertGame(Game(id = 9600L, date = "2026-12-06", homeTeamId = dstTeamId, visitorTeamId = 2L, location = "維持球場", memo = ""))

        assertTrue(targetRepo.importAllData(parsed))
        // 選択カテゴリは反映される
        assertTrue(targetRepo.practicePlans.value.any { it.id == 9500L })
        assertEquals(AppThemeColor.CRIMSON, targetRepo.appSettings.value.themeColor)
        // 未選択カテゴリ（試合）は保護される
        assertTrue(targetRepo.games.value.any { it.id == 9600L })
    }

    @Test
    fun concurrentInserts_doNotLoseUpdates() = runBlocking {
        val repo = createRepo("concurrent")
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        kotlinx.coroutines.coroutineScope {
            (1..30).map { n ->
                this.async(kotlinx.coroutines.Dispatchers.Default) {
                    repo.insertGame(Game(id = 5000L + n, date = "2026-07-01", homeTeamId = myTeamId, visitorTeamId = 2L, location = "G$n", memo = ""))
                    repo.insertPitchRecord(
                        PitchRecord(
                            id = 7000L + n, gameId = 5000L + n, inning = 1, isTop = true,
                            batterId = 1L, pitcherId = 1L, pitchNumberInAtBat = 1,
                            pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"
                        )
                    )
                }
            }.forEach { it.await() }
        }
        assertEquals(30, repo.games.value.count { it.id in 5001L..5030L })
        assertEquals(30, repo.pitchRecords.value.count { it.id in 7001L..7030L })
    }

    @Test
    fun corruptedJson_isQuarantinedAndNotOverwritten() = runBlocking {
        val dir = tempFolder.newFolder("corrupt")
        java.io.File(dir, "games.json").writeText("{ broken json ][")
        val repo = DefaultDataRepository(baseDir = dir, migrationStore = InMemoryPracticeMigrationStore(version = 4))
        repo.awaitInitialized()
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        repo.insertGame(Game(id = 1L, date = "2026-07-01", homeTeamId = myTeamId, visitorTeamId = 2L, location = "A", memo = ""))
        val quarantined = dir.listFiles().orEmpty().filter { it.name.startsWith("games.json.corrupted.") }
        assertEquals(1, quarantined.size)
        assertEquals("{ broken json ][", quarantined.first().readText())
    }

    @Test
    fun importAllData_rollsBackOnFailure() = runBlocking {
        val source = createRepo("rb_src")
        val srcTeam = source.teams.value.first { it.isMyTeam }.id
        source.insertGame(Game(id = 8001L, date = "2026-08-01", homeTeamId = srcTeam, visitorTeamId = 2L, location = "S", memo = ""))
        val backup = source.parseBackupData(source.exportAllData())!!

        val target = createRepo("rb_dst")
        val tgtTeam = target.teams.value.first { it.isMyTeam }.id
        target.insertGame(Game(id = 8002L, date = "2026-08-02", homeTeamId = tgtTeam, visitorTeamId = 2L, location = "T", memo = ""))

        val ok = target.backupCoordinator.importAllData(backup, onBeforeFinalize = { throw IllegalStateException("boom") })
        assertFalse(ok)
        assertTrue(target.games.value.any { it.id == 8002L })
        assertFalse(target.games.value.any { it.id == 8001L })
    }

    @Test
    fun importSelectiveData_filtersLineupsByCategoryAndAvoidsDuplicateGameIds() = runBlocking {
        val source = createRepo("sel_lineup_src")
        val srcTeam = source.teams.value.first { it.isMyTeam }.id
        source.insertGame(Game(id = 7001L, date = "2026-08-01", homeTeamId = srcTeam, visitorTeamId = 2L, location = "S", memo = ""))
        source.insertLineupPlan(LineupPlan(id = 7101L, teamId = srcTeam, title = "バックアップ案", date = "2026-08-01", createdAt = 1L))
        source.insertLineups(
            listOf(GameLineup(gameId = 7001L, playerId = 1L, teamId = srcTeam, battingOrder = 1, position = "ピッチャー", isStarter = true))
        )
        source.insertPlanLineups(
            7101L,
            listOf(GameLineup(gameId = 7101L, playerId = 2L, teamId = srcTeam, battingOrder = 1, position = "キャッチャー", isStarter = true))
        )
        val backup = source.parseBackupData(source.exportAllData())!!

        // 1) GAMES_AND_STATS のみインポート: backup の lineupPlans 用 lineup(7101L) は混入せず、既存の plan lineup(7201L) が保持されること
        val targetGamesOnly = createRepo("sel_lineup_games")
        val tgtTeam1 = targetGamesOnly.teams.value.first { it.isMyTeam }.id
        targetGamesOnly.insertLineupPlan(LineupPlan(id = 7201L, teamId = tgtTeam1, title = "既存案", date = "2026-08-02", createdAt = 2L))
        targetGamesOnly.insertPlanLineups(
            7201L,
            listOf(GameLineup(gameId = 7201L, playerId = 3L, teamId = tgtTeam1, battingOrder = 1, position = "ファースト", isStarter = true))
        )

        assertTrue(targetGamesOnly.importAllData(backup.copy(includedCategories = listOf(BackupCategory.GAMES_AND_STATS.name))))
        val gameOnlyLineupIds = targetGamesOnly.lineups.value.map { it.gameId }
        assertTrue(7001L in gameOnlyLineupIds)
        assertTrue(7201L in gameOnlyLineupIds)
        assertFalse(7101L in gameOnlyLineupIds)

        // 2) LINEUP_PLANS のみインポート: backup の game 用 lineup(7001L) は混入せず、既存の game lineup(7301L) が保持されること
        val targetPlansOnly = createRepo("sel_lineup_plans")
        val tgtTeam2 = targetPlansOnly.teams.value.first { it.isMyTeam }.id
        targetPlansOnly.insertGame(Game(id = 7301L, date = "2026-08-05", homeTeamId = tgtTeam2, visitorTeamId = 2L, location = "T", memo = ""))
        targetPlansOnly.insertLineups(
            listOf(GameLineup(gameId = 7301L, playerId = 4L, teamId = tgtTeam2, battingOrder = 1, position = "セカンド", isStarter = true))
        )

        assertTrue(targetPlansOnly.importAllData(backup.copy(includedCategories = listOf(BackupCategory.LINEUP_PLANS.name))))
        val planOnlyLineupIds = targetPlansOnly.lineups.value.map { it.gameId }
        assertTrue(7101L in planOnlyLineupIds)
        assertTrue(7301L in planOnlyLineupIds)
        assertFalse(7001L in planOnlyLineupIds)
    }

    @Test
    fun deleteTeam_cascadesCoachesSeasonsSeasonLinksAndDivisionsWithoutAffectingOtherTeams() = runBlocking {
        val repo = createRepo("delete_team_cascade")
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val otherSeasonId = repo.teamSeasons.value.first { it.teamId == myTeamId }.id
        val otherPlayerId = repo.players.value.first { it.teamId == myTeamId }.id
        val otherCoachId = repo.coaches.value.first { it.teamId == myTeamId }.id
        val otherDivisionId = repo.insertTeamDivision(
            TeamDivision(id = 0L, teamId = myTeamId, name = "既存チーム部門")
        )

        val targetTeamId = 777L
        repo.insertTeam(Team(id = targetTeamId, name = "削除対象チーム", abbreviation = "削除"))
        val targetPlayerId = 7771L
        repo.insertPlayer(
            Player(
                id = targetPlayerId,
                teamId = targetTeamId,
                name = "削除 太郎",
                kana = "さくじょ たろう",
                defaultUniformNumber = 1,
                throwBat = "右投右打",
                grade = "5年"
            )
        )
        val targetCoachId = 7772L
        repo.insertCoach(
            Coach(id = targetCoachId, teamId = targetTeamId, name = "削除 コーチ", role = "監督", label = "5年父")
        )
        val targetSeason = repo.createSeason(
            teamId = targetTeamId,
            name = "2026年度",
            fiscalYear = 2026,
            copyFromSeasonId = null,
            advanceGrades = false,
            deactivateGraduated = false,
            resetUniformNumbers = false,
            setAsCurrent = true
        )
        repo.upsertSeasonPlayer(
            SeasonPlayer(seasonId = targetSeason.id, playerId = targetPlayerId, uniformNumber = 1, grade = "5年")
        )
        repo.upsertSeasonCoach(
            SeasonCoach(seasonId = targetSeason.id, coachId = targetCoachId, role = "監督", label = "5年父")
        )
        val targetDivisionId = repo.insertTeamDivision(
            TeamDivision(id = 0L, teamId = targetTeamId, name = "削除部門")
        )

        assertTrue(repo.players.value.any { it.id == targetPlayerId })
        assertTrue(repo.coaches.value.any { it.id == targetCoachId })
        assertTrue(repo.teamSeasons.value.any { it.id == targetSeason.id })
        assertTrue(repo.seasonPlayers.value.any { it.seasonId == targetSeason.id && it.playerId == targetPlayerId })
        assertTrue(repo.seasonCoaches.value.any { it.seasonId == targetSeason.id && it.coachId == targetCoachId })
        assertTrue(repo.teamDivisions.value.any { it.id == targetDivisionId })

        repo.deleteTeam(targetTeamId)

        assertFalse(repo.teams.value.any { it.id == targetTeamId })
        assertFalse(repo.players.value.any { it.teamId == targetTeamId || it.id == targetPlayerId })
        assertFalse(repo.coaches.value.any { it.teamId == targetTeamId || it.id == targetCoachId })
        assertFalse(repo.teamSeasons.value.any { it.teamId == targetTeamId || it.id == targetSeason.id })
        assertFalse(repo.seasonPlayers.value.any { it.seasonId == targetSeason.id || it.playerId == targetPlayerId })
        assertFalse(repo.seasonCoaches.value.any { it.seasonId == targetSeason.id || it.coachId == targetCoachId })
        assertFalse(repo.teamDivisions.value.any { it.teamId == targetTeamId || it.id == targetDivisionId })

        // 他チームのデータは保持されていること
        assertTrue(repo.teams.value.any { it.id == myTeamId })
        assertTrue(repo.players.value.any { it.id == otherPlayerId })
        assertTrue(repo.coaches.value.any { it.id == otherCoachId })
        assertTrue(repo.teamSeasons.value.any { it.id == otherSeasonId })
        assertTrue(repo.teamDivisions.value.any { it.id == otherDivisionId })
    }

    @Test
    fun backupExportAndImport_roundTripsAttendanceImportAliases() = runBlocking {
        val sourceRepo = createRepo("alias_backup_src")
        val myTeamId = sourceRepo.teams.value.first { it.isMyTeam }.id
        val aliases = listOf(
            AttendanceImportAlias(
                teamId = myTeamId,
                normalizedSourceName = "たろうの母",
                targetType = AttendanceImportAliasTargetType.PLAYER,
                targetId = 101L,
                guestName = "",
                updatedAt = 1700000100000L
            ),
            AttendanceImportAlias(
                teamId = myTeamId,
                normalizedSourceName = "体験いちろう",
                targetType = AttendanceImportAliasTargetType.GUEST,
                targetId = null,
                guestName = "体験 一郎",
                updatedAt = 1700000101000L
            )
        )
        sourceRepo.upsertAttendanceImportAliases(aliases)
        val savedAliases = sourceRepo.attendanceImportAliases.value.sortedBy { it.normalizedSourceName }
        assertEquals(
            aliases.map { it.normalizedSourceName to it.targetId }.sortedBy { it.first },
            savedAliases.map { it.normalizedSourceName to it.targetId }
        )

        val backupJson = sourceRepo.exportAllData()
        val parsed = sourceRepo.parseBackupData(backupJson)
        assertNotNull(parsed)
        val nonNullParsed = parsed ?: return@runBlocking

        val targetRepo = createRepo("alias_backup_dst")
        assertTrue(targetRepo.importAllData(nonNullParsed))
        assertEquals(
            savedAliases,
            targetRepo.attendanceImportAliases.value.sortedBy { it.normalizedSourceName }
        )
    }

    @Test
    fun importGameData_remapsCollidingPitchAndSubIdsAndClearsForeignSeasonAndDivision() = runBlocking {
        val repo = createRepo("import_game_remap")
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val localSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id
        val player = repo.players.value.first { it.teamId == myTeamId }

        val existingGame = Game(
            id = 100L, date = "2026-06-01", homeTeamId = myTeamId, visitorTeamId = 2L,
            location = "A", memo = ""
        )
        repo.insertGame(existingGame)
        repo.insertPitchRecord(
            PitchRecord(
                id = 50L, gameId = 100L, inning = 1, isTop = true,
                batterId = player.id, pitcherId = player.id, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
        )
        repo.insertSubstitutions(
            listOf(
                GameSubstitution(
                    id = 60L, gameId = 100L, inning = 2, isTop = true,
                    teamId = myTeamId, battingOrder = 1, outPlayerId = player.id, inPlayerId = player.id,
                    type = "代打"
                )
            )
        )

        val incomingData = GameExportData(
            game = Game(
                id = 100L, date = "2026-06-02", homeTeamId = 900L, visitorTeamId = 901L,
                location = "B", memo = "", seasonId = 9999L, divisionId = 8888L
            ),
            homeTeam = Team(id = 900L, name = "外部ホーム", abbreviation = "外H", isMyTeam = true),
            visitorTeam = Team(id = 901L, name = "外部ビジター", abbreviation = "外V", isMyTeam = false),
            homePlayers = listOf(Player(id = 801L, teamId = 900L, name = "外部打者", kana = "", defaultUniformNumber = 1, throwBat = "")),
            visitorPlayers = listOf(Player(id = 802L, teamId = 901L, name = "外部投手", kana = "", defaultUniformNumber = 18, throwBat = "")),
            lineups = emptyList(),
            pitchRecords = listOf(
                PitchRecord(
                    id = 50L, gameId = 100L, inning = 1, isTop = true,
                    batterId = 801L, pitcherId = 802L, pitchNumberInAtBat = 1,
                    pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"
                )
            ),
            substitutions = listOf(
                GameSubstitution(
                    id = 60L, gameId = 100L, inning = 2, isTop = true,
                    teamId = 900L, battingOrder = 1, outPlayerId = 801L, inPlayerId = 801L,
                    type = "代打"
                )
            )
        )

        val incomingJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
            .encodeToString(GameExportData.serializer(), incomingData)
        assertTrue(repo.importGameData(incomingJson))

        val importedGame = repo.games.value.first { it.date == "2026-06-02" }
        // 外部試合インポート時は自チームの現在 seasonId を誤付与しない
        assertNull(importedGame.seasonId)
        assertNull(importedGame.divisionId)

        val allPitchIds = repo.pitchRecords.value.map { it.id }
        assertEquals(allPitchIds.size, allPitchIds.toSet().size)
        val importedPitch = repo.pitchRecords.value.first { it.gameId == importedGame.id }
        assertTrue(importedPitch.id != 50L)

        val allSubIds = repo.substitutions.value.map { it.id }
        assertEquals(allSubIds.size, allSubIds.toSet().size)
        val importedSub = repo.substitutions.value.first { it.gameId == importedGame.id }
        assertTrue(importedSub.id != 60L)
    }

    @Test
    fun insertVehicle_withSyncCurrentSeasonFalse_doesNotOverwriteCurrentSeasonVehicle() = runBlocking {
        val repo = createRepo("vehicle_non_current_season")
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id
        val vId = repo.insertVehicle(TeamVehicle(id = 0L, teamId = myTeamId, name = "共用車", isActive = true))
        assertTrue(repo.seasonVehicles.value.first { it.seasonId == currentSeasonId && it.vehicleId == vId }.isActive)

        // 非現在年度の編集を想定し syncCurrentSeason = false で保存しても現在年度側は変わらない
        repo.insertVehicle(
            TeamVehicle(id = vId, teamId = myTeamId, name = "共用車(名前更新)", isActive = false),
            syncCurrentSeason = false
        )
        assertTrue(repo.seasonVehicles.value.first { it.seasonId == currentSeasonId && it.vehicleId == vId }.isActive)
        assertEquals("共用車(名前更新)", repo.vehicles.value.first { it.id == vId }.name)
    }

    @Test
    fun importAllData_emptyPlanLineupsDoesNotLeakGameLineups() = runBlocking {
        val repo = createRepo("backup_empty_plan_lineups")
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val game = Game(id = 10L, date = "2026-06-01", homeTeamId = myTeamId, visitorTeamId = 2L, location = "", memo = "")
        val plan = LineupPlan(id = 10L, teamId = myTeamId, date = "2026-06-01", title = "同名IDプラン", createdAt = 1000L)
        val gameLineup = GameLineup(gameId = 10L, playerId = 101L, teamId = myTeamId, battingOrder = 1, position = "ピッチャー", isStarter = true)
        val backup = AppBackupData(
            includedCategories = listOf(BackupCategory.GAMES_AND_STATS.name, BackupCategory.LINEUP_PLANS.name),
            games = listOf(game),
            lineups = listOf(gameLineup),
            lineupPlans = listOf(plan),
            planLineups = emptyList() // 明示的な空リスト
        )
        assertTrue(repo.importAllData(backup))
        val reExported = repo.parseBackupData(repo.exportAllData())
        assertNotNull(reExported)
        assertTrue(reExported!!.planLineups.orEmpty().isEmpty())
    }

    @Test
    fun seedAndCopyVehiclesForSeason_doNotDuplicateEntriesWhenCalledTwice() = runBlocking {
        val repo = createRepo("dispatch_no_dup_seed")
        val myTeamId = repo.teams.value.first { it.isMyTeam }.id
        val currentSeasonId = repo.teamSeasons.value.first { it.isCurrent }.id
        val vId = repo.insertVehicle(TeamVehicle(id = 0L, teamId = myTeamId, name = "号車1", isActive = true))

        val dir = java.io.File.createTempFile("dispatch_dup_", "").apply { delete(); mkdirs() }
        try {
            val fileStore = JsonFileStore(dir)
            val dispatchStore = DispatchDataStore(fileStore, kotlinx.coroutines.Dispatchers.Unconfined)
            dispatchStore.insertVehicle(
                vehicle = TeamVehicle(id = vId, teamId = myTeamId, name = "号車1", isActive = true),
                currentSeasonIdForTeam = { currentSeasonId }
            )
            dispatchStore.seedVehiclesForSeason(myTeamId, currentSeasonId)
            dispatchStore.seedVehiclesForSeason(myTeamId, currentSeasonId)
            assertEquals(1, dispatchStore.seasonVehicles.value.count { it.seasonId == currentSeasonId && it.vehicleId == vId })

            val nextSeasonId = currentSeasonId + 1L
            dispatchStore.copyVehiclesForSeason(currentSeasonId, nextSeasonId, emptyList(), deactivateGraduated = false)
            dispatchStore.copyVehiclesForSeason(currentSeasonId, nextSeasonId, emptyList(), deactivateGraduated = false)
            assertEquals(1, dispatchStore.seasonVehicles.value.count { it.seasonId == nextSeasonId && it.vehicleId == vId })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun importGameData_linksMatchingMyTeamAndPlayers_andIncludesInStatsCalculator() = runBlocking {
        val repo = createRepo("import_myteam_link")
        val myTeam = repo.teams.value.first { it.isMyTeam }
        val localP1 = Player(
            id = 10L, teamId = myTeam.id, name = "山田　太郎", kana = "やまだ たろう",
            defaultUniformNumber = 1, throwBat = "右投右打"
        )
        val localP2 = Player(
            id = 11L, teamId = myTeam.id, name = "鈴木 一郎", kana = "すずき いちろう",
            defaultUniformNumber = 51, throwBat = "右投左打"
        )
        repo.insertPlayer(localP1)
        repo.insertPlayer(localP2)

        val extMyTeam = Team(
            id = 900L, name = "  ${myTeam.name.replace(" ", "　")}  ", abbreviation = "外自", isMyTeam = true
        )
        val extOppTeam = Team(id = 901L, name = "外部相手", abbreviation = "外相", isMyTeam = false)
        // 氏名+背番号一致 → localP1 (10L) へマップ
        val extP1 = Player(id = 8001L, teamId = 900L, name = "山田 太郎", kana = "別かな", defaultUniformNumber = 1, throwBat = "左投左打")
        // 氏名のみ一意一致（背番号違い）→ localP2 (11L) へマップ
        val extP2 = Player(id = 8002L, teamId = 900L, name = "鈴木　一郎", kana = "", defaultUniformNumber = 9, throwBat = "右投右打")
        // 未登録選手 → 新規追加
        val extP3 = Player(id = 8003L, teamId = 900L, name = "佐藤 新規", kana = "", defaultUniformNumber = 7, throwBat = "右投右打")
        val extOppP1 = Player(id = 8101L, teamId = 901L, name = "相手 投手", kana = "", defaultUniformNumber = 18, throwBat = "右投右打")

        val game = Game(
            id = 7777L, date = "2026-08-01", homeTeamId = 900L, visitorTeamId = 901L,
            location = "市民球場", memo = "遠征試合", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 3, opponentScore = 1)
        )
        val exportData = GameExportData(
            game = game,
            homeTeam = extMyTeam,
            visitorTeam = extOppTeam,
            homePlayers = listOf(extP1, extP2, extP3),
            visitorPlayers = listOf(extOppP1),
            lineups = listOf(
                GameLineup(7777L, extP1.id, 900L, 1, "ショート", true, 1),
                GameLineup(7777L, extP2.id, 900L, 2, "センター", true, 9),
                GameLineup(7777L, extP3.id, 900L, 3, "ライト", true, 7)
            ),
            pitchRecords = listOf(
                PitchRecord(
                    id = 500L, gameId = 7777L, inning = 1, isTop = false,
                    batterId = extP1.id, pitcherId = extOppP1.id, pitchNumberInAtBat = 1,
                    pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                    runnerStatusBefore = "000", runnerStatusAfter = "100"
                )
            )
        )
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .encodeToString(GameExportData.serializer(), exportData)
        val teamCountBefore = repo.teams.value.size

        assertTrue(repo.importGameData(json))

        // 自チームは複製されず、相手チーム1件だけ増える
        assertEquals(teamCountBefore + 1, repo.teams.value.size)
        val importedGame = repo.games.value.first { it.id == 7777L }
        assertEquals(myTeam.id, importedGame.homeTeamId)

        // 既存選手は上書きされず、未登録の佐藤のみ追加
        assertEquals("やまだ たろう", repo.players.value.first { it.id == localP1.id }.kana)
        assertEquals(51, repo.players.value.first { it.id == localP2.id }.defaultUniformNumber)
        assertTrue(repo.players.value.any { it.teamId == myTeam.id && it.name == "佐藤 新規" })
        assertEquals(localP1.id, repo.pitchRecords.value.first { it.gameId == 7777L }.batterId)

        // StatsCalculator の集計対象に含まれること
        val snapshot = StatsCalculator.calculate(
            teams = repo.teams.value,
            players = repo.players.value,
            games = repo.games.value,
            pitchRecords = repo.pitchRecords.value,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(1, snapshot.record.games)
        assertEquals(1, snapshot.batters.first { it.playerId == localP1.id }.hits)
    }

    @Test
    fun importGameData_unmatchedTeamsRemainNonMyTeam_andRollbackProtectsExistingMyTeam() = runBlocking {
        val repo = createRepo("import_unmatched_and_rollback")
        val myTeam = repo.teams.value.first { it.isMyTeam }
        val localPlayer = Player(
            id = 20L, teamId = myTeam.id, name = "既存 選手", kana = "",
            defaultUniformNumber = 10, throwBat = "右投右打"
        )
        repo.insertPlayer(localPlayer)

        // 1) 自チーム名が一致しない試合は両方 isMyTeam = false で取り込まれる
        val otherExport = GameExportData(
            game = Game(id = 8888L, date = "2026-08-02", homeTeamId = 950L, visitorTeamId = 951L, location = "", memo = ""),
            homeTeam = Team(id = 950L, name = "別チームA", abbreviation = "別A", isMyTeam = true),
            visitorTeam = Team(id = 951L, name = "別チームB", abbreviation = "別B", isMyTeam = false),
            homePlayers = emptyList(),
            visitorPlayers = emptyList(),
            lineups = emptyList(),
            pitchRecords = emptyList()
        )
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .encodeToString(GameExportData.serializer(), otherExport)
        assertTrue(repo.importGameData(json))
        assertFalse(repo.teams.value.first { it.id == 950L }.isMyTeam)
        assertFalse(repo.teams.value.first { it.id == 951L }.isMyTeam)

        // 2) targetMyTeamId 指定で紐付けたあと、game.homeTeamId が不正で中断しても既存自チーム・既存選手は残る
        val brokenExport = GameExportData(
            game = Game(id = 9999L, date = "2026-08-03", homeTeamId = 999999L, visitorTeamId = 961L, location = "", memo = ""),
            homeTeam = Team(id = 960L, name = "別名自チーム", abbreviation = "別自", isMyTeam = true),
            visitorTeam = Team(id = 961L, name = "相手Z", abbreviation = "相Z", isMyTeam = false),
            homePlayers = listOf(Player(id = 9601L, teamId = 960L, name = "既存 選手", kana = "", defaultUniformNumber = 10, throwBat = "右投右打")),
            visitorPlayers = emptyList(),
            lineups = emptyList(),
            pitchRecords = emptyList()
        )
        val brokenJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .encodeToString(GameExportData.serializer(), brokenExport)
        assertFalse(repo.importGameData(brokenJson, targetMyTeamId = myTeam.id, attachToMyTeam = true))
        assertTrue(repo.teams.value.any { it.id == myTeam.id && it.isMyTeam })
        assertTrue(repo.players.value.any { it.id == localPlayer.id && it.teamId == myTeam.id })
    }

    @Test
    fun ensureMyTeam_andDeleteTeam_preferNonHiddenTeam() = kotlinx.coroutines.runBlocking {
        val baseDir = tempFolder.newFolder("team_hidden_test")
        val repo = DefaultDataRepository(baseDir)
        repo.awaitInitialized()

        repo.insertTeam(Team(id = 50L, name = "CSV取り込み", abbreviation = "CSV", isMyTeam = false, isHiddenFromPicker = true))
        repo.insertTeam(Team(id = 60L, name = "実チームB", abbreviation = "B", isMyTeam = false, isHiddenFromPicker = false))

        val initialMy = repo.teams.value.first { it.isMyTeam }
        repo.deleteTeam(initialMy.id)

        val nextMy = repo.teams.value.first { it.isMyTeam }
        assertFalse(nextMy.isHiddenFromPicker)
        assertTrue(nextMy.id != 50L)
    }

    @Test
    fun deleteCoach_removesCoachFromDispatchPlans() = kotlinx.coroutines.runBlocking {
        val baseDir = tempFolder.newFolder("dispatch_coach_delete")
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
                VehicleAssignment(vehicleId = 1L, vehicleName = "車A", coachIds = listOf(77L, 88L))
            ),
            selfArrivalCoachIds = listOf(77L, 99L)
        )
        repo.insertDispatchPlan(plan)

        repo.deleteCoach(77L)

        val updated = repo.dispatchPlans.value.first { it.id == 501L }
        assertEquals(listOf(88L), updated.assignments.first().coachIds)
        assertEquals(listOf(99L), updated.selfArrivalCoachIds)
    }

    @Test
    fun insertPlayerWithCurrentSeason_syncsUniformAndNewPlayerForMyTeamOnly() = kotlinx.coroutines.runBlocking {
        val baseDir = tempFolder.newFolder("season_player_sync_helper")
        val repo = DefaultDataRepository(baseDir)
        repo.awaitInitialized()
        val myTeam = repo.teams.value.first { it.isMyTeam }
        val season = repo.teamSeasons.value.first { it.teamId == myTeam.id && it.isCurrent }

        // 新規自チーム正規選手は SeasonPlayer も自動作成される
        val newPlayer = Player(
            id = 801L,
            teamId = myTeam.id,
            name = "新規控え",
            kana = "",
            defaultUniformNumber = 15,
            throwBat = "右投右打",
            defaultPosition = "控え",
            isActive = true,
            isTemporary = false
        )
        repo.insertPlayerWithCurrentSeason(newPlayer)
        val createdSp = repo.seasonPlayers.value.firstOrNull { it.seasonId == season.id && it.playerId == 801L }
        assertNotNull(createdSp)
        assertEquals(15, createdSp?.uniformNumber)
        assertTrue(createdSp?.isActive == true)

        // 背番号変更も現在の SeasonPlayer に同期される
        repo.insertPlayerWithCurrentSeason(newPlayer.copy(defaultUniformNumber = 7))
        val updatedSp = repo.seasonPlayers.value.firstOrNull { it.seasonId == season.id && it.playerId == 801L }
        assertEquals(7, updatedSp?.uniformNumber)

        // 一時選手は SeasonPlayer へ同期しない
        repo.insertPlayerWithCurrentSeason(
            newPlayer.copy(id = 802L, isTemporary = true)
        )
        assertNull(repo.seasonPlayers.value.firstOrNull { it.seasonId == season.id && it.playerId == 802L })
    }

    @Test
    fun statefulSeasonRosterAndDeletionCascadeFuzz_keepsNoOrphansOrCrashes() = kotlinx.coroutines.runBlocking {
        val baseDir = tempFolder.newFolder("stateful_roster_fuzz")
        val repo = DefaultDataRepository(baseDir)
        repo.awaitInitialized()
        val myTeam = repo.teams.value.first { it.isMyTeam }
        val rng = java.util.Random(20270102L)

        var nextId = 5000L
        val createdPlayerIds = mutableListOf<Long>()
        val createdCoachIds = mutableListOf<Long>()
        val createdDivisionIds = mutableListOf<Long>()

        repeat(60) { step ->
            when (rng.nextInt(7)) {
                0 -> {
                    val pid = nextId++
                    repo.insertPlayerWithCurrentSeason(
                        Player(
                            id = pid,
                            teamId = myTeam.id,
                            name = "Fuzz選手$step",
                            kana = "",
                            defaultUniformNumber = rng.nextInt(100),
                            throwBat = "右投右打",
                            defaultPosition = "内野手",
                            grade = "${(step % 6) + 1}年",
                            isActive = true
                        )
                    )
                    createdPlayerIds.add(pid)
                }
                1 -> {
                    val cid = nextId++
                    repo.insertCoach(Coach(id = cid, teamId = myTeam.id, name = "Fuzzコーチ$step"))
                    createdCoachIds.add(cid)
                }
                2 -> {
                    val divId = repo.insertTeamDivision(
                        TeamDivision(id = 0L, teamId = myTeam.id, name = "部門$step", sortOrder = step)
                    )
                    createdDivisionIds.add(divId)
                }
                3 -> {
                    val pids = createdPlayerIds.take(2)
                    val cids = createdCoachIds.take(1)
                    repo.insertDispatchPlan(
                        DispatchPlan(
                            id = nextId++,
                            teamId = myTeam.id,
                            date = "2027-04-${String.format(java.util.Locale.US, "%02d", (step % 28) + 1)}",
                            title = "配車$step",
                            destination = "球場",
                            assignments = listOf(
                                VehicleAssignment(vehicleId = 0L, vehicleName = "車$step", playerIds = pids, coachIds = cids)
                            ),
                            selfArrivalPlayerIds = pids.take(1),
                            selfArrivalCoachIds = cids
                        )
                    )
                }
                4 -> if (createdPlayerIds.isNotEmpty()) {
                    val removed = createdPlayerIds.removeAt(rng.nextInt(createdPlayerIds.size))
                    repo.deletePlayer(removed)
                }
                5 -> if (createdCoachIds.isNotEmpty()) {
                    val removed = createdCoachIds.removeAt(rng.nextInt(createdCoachIds.size))
                    repo.deleteCoach(removed)
                }
                6 -> if (createdDivisionIds.isNotEmpty()) {
                    val removed = createdDivisionIds.removeAt(rng.nextInt(createdDivisionIds.size))
                    repo.deleteTeamDivision(removed)
                }
            }

            // 不変条件検証: 削除済み選手・コーチが SeasonPlayer / DispatchPlan に残らないこと
            val livePlayerIds = repo.players.value.map { it.id }.toSet()
            val liveCoachIds = repo.coaches.value.map { it.id }.toSet()
            val liveDivIds = repo.teamDivisions.value.map { it.id }.toSet()
            assertTrue(repo.seasonPlayers.value.all { it.playerId in livePlayerIds })
            assertTrue(repo.dispatchPlans.value.all { plan ->
                plan.assignments.all { a -> a.playerIds.all { it in livePlayerIds } && a.coachIds.all { it in liveCoachIds } } &&
                    plan.selfArrivalPlayerIds.all { it in livePlayerIds } &&
                    plan.selfArrivalCoachIds.all { it in liveCoachIds } &&
                    (plan.divisionId == null || plan.divisionId in liveDivIds)
            })
            assertTrue(repo.teams.value.count { it.isMyTeam } == 1)
        }
    }
}
