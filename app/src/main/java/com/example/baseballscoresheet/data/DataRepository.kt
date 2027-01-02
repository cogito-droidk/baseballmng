package com.example.baseballscoresheet.data

import android.content.Context
import com.example.baseballscoresheet.ui.practicetools.FormCheckVideoStorage
import com.example.baseballscoresheet.ui.stats.TournamentBoard
import com.example.baseballscoresheet.ui.stats.TournamentBracketLogic
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

private val DefaultPracticeToolsDataFlow: StateFlow<PracticeToolsData> = MutableStateFlow(PracticeToolsData())

interface DataRepository {
    val teams: StateFlow<List<Team>>
    val players: StateFlow<List<Player>>
    val games: StateFlow<List<Game>>
    val lineups: StateFlow<List<GameLineup>>
    val pitchRecords: StateFlow<List<PitchRecord>>
    val substitutions: StateFlow<List<GameSubstitution>>
    val lineupPlans: StateFlow<List<LineupPlan>>

    suspend fun insertTeam(team: Team)
    suspend fun deleteTeam(teamId: Long)
    suspend fun insertPlayer(player: Player)
    suspend fun deletePlayer(playerId: Long)
    suspend fun insertGame(game: Game)
    suspend fun deleteGame(gameId: Long)
    suspend fun insertLineups(lineups: List<GameLineup>)
    suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>)
    suspend fun insertPlanLineups(planId: Long, lineups: List<GameLineup>) {
        insertLineups(lineups.map { it.copy(gameId = planId) })
    }
    suspend fun insertTeamPlanLineups(planId: Long, teamId: Long, teamLineups: List<GameLineup>) {
        insertTeamLineups(planId, teamId, teamLineups.map { it.copy(gameId = planId, teamId = teamId) })
    }
    suspend fun insertPitchRecord(record: PitchRecord)
    suspend fun insertSubstitution(substitution: GameSubstitution)
    suspend fun insertSubstitutions(substitutions: List<GameSubstitution>)
    suspend fun deleteSubstitutions(substitutionIds: List<Long>)
    suspend fun replaceGamePitchAndSubs(
        gameId: Long,
        pitchRecords: List<PitchRecord>,
        substitutions: List<GameSubstitution>
    ) {
        clearPitchRecordsForGame(gameId)
        pitchRecords.forEach { insertPitchRecord(it) }
        deleteSubstitutions(this.substitutions.value.filter { it.gameId == gameId }.map { it.id })
        insertSubstitutions(substitutions)
    }
    suspend fun deleteLastPitchRecord(gameId: Long) // Undo用
    suspend fun deletePitchRecord(recordId: Long) // 任意の記録を削除（事後修正用）
    suspend fun clearPitchRecordsForGame(gameId: Long)
    suspend fun insertLineupPlan(plan: LineupPlan)
    suspend fun deleteLineupPlan(planId: Long)
    suspend fun setMyTeam(teamId: Long)

    fun exportGameData(gameId: Long): String?
    suspend fun importGameData(jsonString: String): Boolean
    suspend fun importGameData(
        jsonString: String,
        targetMyTeamId: Long? = null,
        attachToMyTeam: Boolean = true
    ): Boolean = importGameData(jsonString)

    val presets: StateFlow<List<GamePreset>>
    suspend fun insertPreset(preset: GamePreset)
    suspend fun deletePreset(presetId: Long)

    val coaches: StateFlow<List<Coach>>
    suspend fun insertCoach(coach: Coach)
    suspend fun deleteCoach(coachId: Long)

    val teamSeasons: StateFlow<List<TeamSeason>> get() = MutableStateFlow(emptyList())
    val seasonPlayers: StateFlow<List<SeasonPlayer>> get() = MutableStateFlow(emptyList())
    val seasonCoaches: StateFlow<List<SeasonCoach>> get() = MutableStateFlow(emptyList())
    val teamDivisions: StateFlow<List<TeamDivision>> get() = MutableStateFlow(emptyList())
    suspend fun insertTeamDivision(division: TeamDivision): Long = division.id
    suspend fun updateTeamDivision(division: TeamDivision) {}
    suspend fun deleteTeamDivision(divisionId: Long) {}
    suspend fun createSeason(
        teamId: Long,
        name: String,
        fiscalYear: Int? = null,
        copyFromSeasonId: Long? = null,
        advanceGrades: Boolean = true,
        deactivateGraduated: Boolean = true,
        resetUniformNumbers: Boolean = false,
        setAsCurrent: Boolean = true,
        startYearMonth: String? = null,
        endYearMonth: String? = null
    ): TeamSeason = TeamSeason(
        id = 0L,
        teamId = teamId,
        name = name,
        fiscalYear = fiscalYear,
        startYearMonth = startYearMonth,
        endYearMonth = endYearMonth,
        isCurrent = setAsCurrent
    )
    suspend fun updateSeason(season: TeamSeason) {}
    suspend fun setCurrentSeason(teamId: Long, seasonId: Long) {}
    suspend fun deleteSeason(seasonId: Long) {}
    suspend fun upsertSeasonPlayer(seasonPlayer: SeasonPlayer) {}
    suspend fun upsertSeasonCoach(seasonCoach: SeasonCoach) {}
    suspend fun removePlayerFromSeason(seasonId: Long, playerId: Long) {}
    suspend fun removeCoachFromSeason(seasonId: Long, coachId: Long) {}
    suspend fun bulkUpdateGradeStatus(
        seasonId: Long,
        targetGrade: String,
        includePlayers: Boolean = true,
        includeCoaches: Boolean = true,
        setActive: Boolean? = null,
        setExcludeFromDefaultPractice: Boolean? = null
    ) {}
    suspend fun bulkUpdatePlayerDivisions(
        seasonId: Long?,
        playerIds: Set<Long>,
        divisionIds: List<Long>,
        mode: BulkDivisionMode
    ) {}

    val practicePlans: StateFlow<List<PracticePlan>>
    suspend fun insertPracticePlan(plan: PracticePlan)
    suspend fun deletePracticePlan(planId: Long)

    val attendanceRecords: StateFlow<List<AttendanceRecord>> get() = MutableStateFlow(emptyList())
    suspend fun insertAttendanceRecord(record: AttendanceRecord) {}
    suspend fun deleteAttendanceRecord(recordId: Long) {}
    suspend fun duplicateAttendanceRecord(recordId: Long, newDate: String): AttendanceRecord? = null
    val attendanceImportAliases: StateFlow<List<AttendanceImportAlias>> get() = MutableStateFlow(emptyList())
    suspend fun upsertAttendanceImportAliases(aliases: List<AttendanceImportAlias>) {}

    val vehicles: StateFlow<List<TeamVehicle>> get() = MutableStateFlow(emptyList())
    val seasonVehicles: StateFlow<List<SeasonVehicle>> get() = MutableStateFlow(emptyList())
    val dispatchPlans: StateFlow<List<DispatchPlan>> get() = MutableStateFlow(emptyList())
    suspend fun insertVehicle(vehicle: TeamVehicle): Long = vehicle.id
    suspend fun insertVehicle(vehicle: TeamVehicle, syncCurrentSeason: Boolean): Long = insertVehicle(vehicle)
    suspend fun deleteVehicle(vehicleId: Long) {}
    suspend fun upsertSeasonVehicle(seasonVehicle: SeasonVehicle) {}
    suspend fun insertDispatchPlan(plan: DispatchPlan) {}
    suspend fun deleteDispatchPlan(planId: Long) {}

    val practicePresets: StateFlow<List<PracticePreset>>
    suspend fun insertPracticePreset(preset: PracticePreset)
    suspend fun deletePracticePreset(presetId: Long)
    suspend fun resetPracticePresetsToDefault()

    val rotationStationTemplates: StateFlow<List<RotationStationTemplate>>
    suspend fun insertRotationStationTemplate(template: RotationStationTemplate)
    suspend fun deleteRotationStationTemplate(templateId: Long)
    suspend fun resetRotationStationTemplatesToDefault()

    val drillNotes: StateFlow<List<DrillNote>>
    suspend fun insertDrillNote(note: DrillNote): Boolean
    suspend fun deleteDrillNote(noteId: Long)
    suspend fun toggleDrillFavorite(noteId: Long)

    val umpireState: StateFlow<UmpireSavedState?>
    suspend fun saveUmpireState(state: UmpireSavedState)
    suspend fun clearUmpireState()
    suspend fun getUmpireState(): UmpireSavedState?

    val umpireHistories: StateFlow<List<UmpireGameHistory>>
    suspend fun insertUmpireHistory(history: UmpireGameHistory)
    suspend fun deleteUmpireHistory(historyId: Long)

    val practiceToolsData: StateFlow<PracticeToolsData>
        get() = DefaultPracticeToolsDataFlow
    suspend fun saveSpeedGunSession(
        playerId: Long,
        distanceMeters: Double,
        sessionSpeedsKmh: List<Double>,
        measuredAt: Long = System.currentTimeMillis(),
        isRubberBall: Boolean = true
    ): Boolean = false
    suspend fun updateSpeedGunPersonalBest(
        playerId: Long,
        distanceMeters: Double,
        newPbMaxKmh: Double,
        clearPreviousPb: Boolean = false
    ): Boolean = false
    suspend fun saveBaseRunningSession(
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int,
        sessionMillis: List<Long>,
        measuredAt: Long = System.currentTimeMillis()
    ): Boolean = false
    suspend fun deleteSpeedGunSummary(playerId: Long, distanceMeters: Double): Boolean = false
    suspend fun deleteBaseRunningSummary(playerId: Long, baseLengthMeters: Double, baseCount: Int): Boolean = false
    suspend fun updatePracticeToolsSettings(settings: PracticeToolsSettings): Boolean = false
    suspend fun saveFormCheckRecord(record: FormCheckRecord): Boolean = false
    suspend fun deleteFormCheckRecord(recordId: Long): Boolean = false

    val appSettings: StateFlow<AppSettings>
    suspend fun updateThemeMode(mode: ThemeMode)
    suspend fun updateThemeColor(color: AppThemeColor) {}
    suspend fun updateUseRefinedUi(enabled: Boolean) {}
    suspend fun updateAutoCheckAppUpdate(enabled: Boolean) {}
    suspend fun updateDefaultSheetInnings(innings: Int)
    suspend fun updateScoreInputMode(mode: ScoreInputMode) {}
    suspend fun updateScoreAssistSettings(vibrationEnabled: Boolean, volumeKeyEnabled: Boolean) {}
    suspend fun updateScorebookSymbols(symbols: ScorebookSymbols)
    suspend fun resetScorebookSymbols()
    suspend fun updateDefaultStatsPeriod(
        periodKey: String,
        customStart: String = "",
        customEnd: String = ""
    ) {}
    suspend fun updateCustomStatsMetrics(metrics: List<CustomStatsMetric>) {}
    suspend fun updateStatsDisplaySettings(
        hiddenSummaryKeys: List<String>,
        hiddenBattingKeys: List<String>,
        hiddenPitchingKeys: List<String>
    ) {}
    suspend fun updateStatsQualificationFactors(
        paFactor: Double,
        inningsFactor: Double
    ) {}
    suspend fun updatePracticeAnalyticsExclusions(
        excludedMenus: List<String>,
        excludedCategories: List<String>
    ) {}
    suspend fun updateUmpireVoiceSettings(
        voiceName: String,
        style: UmpireVoiceStyle
    ) {}
    suspend fun updateSavedLocations(locations: List<String>) {}
    suspend fun updateSavedTournaments(tournaments: List<String>) {}
    suspend fun updateCustomTeamQuestTargets(targets: Map<String, Int>) {}
    suspend fun updateTournamentRules(rules: List<TournamentRuleConfig>) {}
    suspend fun saveTournamentMaster(
        tournaments: List<String>,
        rules: List<TournamentRuleConfig>
    ) {
        updateSavedTournaments(tournaments)
        updateTournamentRules(rules)
    }

    suspend fun updateAutoBackupSettings(
        enabled: Boolean,
        treeUri: String,
        folderLabel: String
    ) {}
    suspend fun recordAutoBackupResult(
        lastSyncedAt: Long? = null,
        lastError: String = ""
    ) {}
    suspend fun dismissAutoBackupPrompt() {}

    suspend fun exportAllData(): String
    suspend fun exportSelectedData(categories: Set<BackupCategory>): String = exportAllData()
    fun parseBackupData(jsonString: String): AppBackupData?
    suspend fun importAllData(backup: AppBackupData): Boolean
    suspend fun importSelectedData(backup: AppBackupData, categories: Set<BackupCategory>): Boolean =
        importAllData(backup)
}

/**
 * 選手をマスタへ保存し、自チームの非一時選手であれば現在の年度名簿（SeasonPlayer）にも同期する。
 * 試合中・試合一覧からの背番号変更や控え追加が年度切替・再同期で巻き戻るのを防ぐ。
 */
suspend fun DataRepository.insertPlayerWithCurrentSeason(player: Player) {
    insertPlayer(player)
    if (player.isTemporary) return
    val isMyTeam = teams.value.any { it.id == player.teamId && it.isMyTeam }
    if (!isMyTeam) return
    val currentSeason = teamSeasons.value.firstOrNull { it.teamId == player.teamId && it.isCurrent } ?: return
    val existingSp = seasonPlayers.value.firstOrNull {
        it.seasonId == currentSeason.id && it.playerId == player.id
    }
    val synced = existingSp?.copy(
        uniformNumber = player.defaultUniformNumber,
        isActive = player.isActive
    ) ?: SeasonPlayer(
        seasonId = currentSeason.id,
        playerId = player.id,
        uniformNumber = player.defaultUniformNumber,
        grade = player.grade,
        isActive = player.isActive,
        divisionIds = player.divisionIds
    )
    upsertSeasonPlayer(synced)
}

interface PracticeMigrationStore {
    fun getVersion(): Int
    fun setVersion(version: Int)
}

internal class SharedPrefsPracticeMigrationStore(
    private val context: Context
) : PracticeMigrationStore {
    override fun getVersion(): Int {
        val prefs = context.getSharedPreferences("practice_defaults_migration", Context.MODE_PRIVATE)
        return prefs.getInt("defaults_version", 1)
    }

    override fun setVersion(version: Int) {
        val prefs = context.getSharedPreferences("practice_defaults_migration", Context.MODE_PRIVATE)
        prefs.edit().putInt("defaults_version", version).apply()
    }
}

internal class InMemoryPracticeMigrationStore(
    private var version: Int = 1
) : PracticeMigrationStore {
    override fun getVersion(): Int = version
    override fun setVersion(version: Int) {
        this.version = version
    }
}

/**
 * 各ドメイン専用ストアを束ねる DataRepository のファサード実装。
 * 呼び出し元との後方互換性を維持しつつ、ドメイン別に責務を分離する。
 */
class DefaultDataRepository(
    private val baseDir: File,
    migrationStore: PracticeMigrationStore = InMemoryPracticeMigrationStore(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val tournamentBoardLoader: () -> List<TournamentBoard> = { emptyList() },
    private val tournamentBoardSaver: (List<TournamentBoard>) -> Boolean = { true }
) : DataRepository {

    constructor(context: Context) : this(
        baseDir = context.filesDir,
        migrationStore = SharedPrefsPracticeMigrationStore(context),
        ioDispatcher = Dispatchers.IO,
        tournamentBoardLoader = BackupCoordinator.defaultTournamentBoardLoader(context),
        tournamentBoardSaver = BackupCoordinator.defaultTournamentBoardSaver(context)
    )

    private val fileStore = JsonFileStore(baseDir)
    private val dispatchStore = DispatchDataStore(fileStore, ioDispatcher)
    private val teamStore = TeamDataStore(fileStore, dispatchStore, ioDispatcher)
    private val gameStore = GameDataStore(fileStore, ioDispatcher)
    private val practiceStore = PracticeDataStore(fileStore, migrationStore, ioDispatcher)
    private val attendanceStore = AttendanceDataStore(fileStore, ioDispatcher)
    private val umpireStore = UmpireDataStore(fileStore, ioDispatcher)
    private val practiceToolsStore = PracticeToolsDataStore(fileStore, ioDispatcher)
    private val settingsStore = SettingsDataStore(fileStore, ioDispatcher)
    internal val backupCoordinator = BackupCoordinator(
        teamStore = teamStore,
        gameStore = gameStore,
        practiceStore = practiceStore,
        attendanceStore = attendanceStore,
        dispatchStore = dispatchStore,
        umpireStore = umpireStore,
        settingsStore = settingsStore,
        ioDispatcher = ioDispatcher,
        tournamentBoardLoader = tournamentBoardLoader,
        tournamentBoardSaver = tournamentBoardSaver,
        practiceToolsStore = practiceToolsStore
    )
    val autoBackupManager = AutoBackupManager(
        settingsStore = settingsStore,
        exportBackupJson = { exportAllData() },
        ioDispatcher = ioDispatcher
    )

    override val teams: StateFlow<List<Team>> get() = teamStore.teams
    override val players: StateFlow<List<Player>> get() = teamStore.players
    override val coaches: StateFlow<List<Coach>> get() = teamStore.coaches
    override val teamSeasons: StateFlow<List<TeamSeason>> get() = teamStore.teamSeasons
    override val seasonPlayers: StateFlow<List<SeasonPlayer>> get() = teamStore.seasonPlayers
    override val seasonCoaches: StateFlow<List<SeasonCoach>> get() = teamStore.seasonCoaches
    override val teamDivisions: StateFlow<List<TeamDivision>> get() = teamStore.teamDivisions

    override val games: StateFlow<List<Game>> get() = gameStore.games
    override val lineups: StateFlow<List<GameLineup>> get() = gameStore.lineups
    override val pitchRecords: StateFlow<List<PitchRecord>> get() = gameStore.pitchRecords
    override val substitutions: StateFlow<List<GameSubstitution>> get() = gameStore.substitutions
    override val lineupPlans: StateFlow<List<LineupPlan>> get() = gameStore.lineupPlans
    override val presets: StateFlow<List<GamePreset>> get() = gameStore.presets

    override val practicePlans: StateFlow<List<PracticePlan>> get() = practiceStore.practicePlans
    override val practicePresets: StateFlow<List<PracticePreset>> get() = practiceStore.practicePresets
    override val rotationStationTemplates: StateFlow<List<RotationStationTemplate>> get() = practiceStore.rotationStationTemplates
    override val drillNotes: StateFlow<List<DrillNote>> get() = practiceStore.drillNotes

    override val attendanceRecords: StateFlow<List<AttendanceRecord>> get() = attendanceStore.attendanceRecords
    override val attendanceImportAliases: StateFlow<List<AttendanceImportAlias>> get() = attendanceStore.attendanceImportAliases

    override val vehicles: StateFlow<List<TeamVehicle>> get() = dispatchStore.vehicles
    override val seasonVehicles: StateFlow<List<SeasonVehicle>> get() = dispatchStore.seasonVehicles
    override val dispatchPlans: StateFlow<List<DispatchPlan>> get() = dispatchStore.dispatchPlans

    override val umpireState: StateFlow<UmpireSavedState?> get() = umpireStore.umpireState
    override val umpireHistories: StateFlow<List<UmpireGameHistory>> get() = umpireStore.umpireHistories
    override val practiceToolsData: StateFlow<PracticeToolsData> get() = practiceToolsStore.data

    override val appSettings: StateFlow<AppSettings> get() = settingsStore.appSettings

    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + ioDispatcher)
    private val initJob: Job

    init {
        initJob = scope.launch {
            loadAllDataParallel()
            teamStore.insertMockDataIfEmpty()
            teamStore.ensureMyTeam()
            gameStore.insertDefaultPresetsIfEmpty()
            teamStore.insertDefaultCoachesIfEmpty()
            teamStore.ensureDefaultSeasonForMyTeam()
            practiceStore.ensureDefaultsAndMigrations()
        }
    }

    suspend fun awaitInitialized() {
        initJob.join()
    }

    private suspend inline fun <T> afterInit(crossinline block: suspend () -> T): T {
        awaitInitialized()
        return block()
    }


    private suspend inline fun afterInitUnit(crossinline block: suspend () -> Any?) {
        awaitInitialized()
        block()
    }
    private suspend fun loadAllDataParallel() = withContext(ioDispatcher) {
        coroutineScope {
            listOf(
                async { teamStore.loadAll() },
                async { gameStore.loadAll() },
                async { practiceStore.loadAll() },
                async { attendanceStore.loadAll() },
                async { dispatchStore.loadAll() },
                async { umpireStore.loadAll() },
                async { practiceToolsStore.loadAll() },
                async { settingsStore.loadAll() }
            ).awaitAll()
        }
    }

    // --- チーム・選手・コーチ・シーズン・部門 ---
    override suspend fun insertTeam(team: Team) = afterInitUnit { teamStore.insertTeam(team) }
    private val importGameMutex = kotlinx.coroutines.sync.Mutex()

    override suspend fun deleteTeam(teamId: Long) = afterInit {
        // 試合レコードから参照されているチームは孤立参照防止のため削除をブロック
        val isReferencedByGame = gameStore.games.value.any {
            it.homeTeamId == teamId || it.visitorTeamId == teamId
        }
        if (isReferencedByGame) return@afterInit
        // チーム削除前に紐づく計画・出欠の孤立参照をクリーンアップ
        val orphanPlanIds = gameStore.lineupPlans.value.filter { it.teamId == teamId }.map { it.id }
        orphanPlanIds.forEach { gameStore.deleteLineupPlan(it) }
        val orphanPracticeIds = practiceStore.practicePlans.value.filter { it.teamId == teamId }.map { it.id }
        orphanPracticeIds.forEach { practiceStore.deletePracticePlan(it) }
        val orphanAttendanceIds = attendanceStore.attendanceRecords.value
            .filter { it.teamId == teamId }
            .map { it.id }
        orphanAttendanceIds.forEach { recordId ->
            attendanceStore.deleteAttendanceRecord(recordId)
        }
        val teamPlayerIds = teamStore.players.value.filter { it.teamId == teamId }.map { it.id }
        teamPlayerIds.forEach { playerId ->
            practiceToolsStore.deleteSummariesForPlayer(playerId)
        }
        if (teamPlayerIds.isNotEmpty()) {
            FormCheckVideoStorage.cleanupOrphanedVideos(baseDir, practiceToolsStore.data.value.formCheckRecords)
        }
        teamStore.deleteTeam(teamId)
    }
    override suspend fun insertPlayer(player: Player) = afterInitUnit { teamStore.insertPlayer(player) }
    override suspend fun deletePlayer(playerId: Long) = afterInitUnit {
        teamStore.deletePlayer(playerId)
        practiceToolsStore.deleteSummariesForPlayer(playerId)
        FormCheckVideoStorage.cleanupOrphanedVideos(baseDir, practiceToolsStore.data.value.formCheckRecords)
    }
    override suspend fun setMyTeam(teamId: Long) = afterInitUnit { teamStore.setMyTeam(teamId) }
    override suspend fun insertCoach(coach: Coach) = afterInitUnit { teamStore.insertCoach(coach) }
    override suspend fun deleteCoach(coachId: Long) = afterInitUnit {
        teamStore.deleteCoach(coachId)
        dispatchStore.removeCoachReference(coachId)
    }
    override suspend fun insertTeamDivision(division: TeamDivision): Long = afterInit { teamStore.insertTeamDivision(division) }
    override suspend fun updateTeamDivision(division: TeamDivision) = afterInitUnit { teamStore.updateTeamDivision(division) }

    override suspend fun deleteTeamDivision(divisionId: Long) = afterInitUnit {
        withContext(ioDispatcher) {
            teamStore.removeDivisionFromRoster(divisionId)
            gameStore.removeDivisionReference(divisionId)
            practiceStore.removeDivisionReference(divisionId)
            attendanceStore.removeDivisionReference(divisionId)
            dispatchStore.removeDivisionReference(divisionId)
        }
    }

    override suspend fun createSeason(
        teamId: Long,
        name: String,
        fiscalYear: Int?,
        copyFromSeasonId: Long?,
        advanceGrades: Boolean,
        deactivateGraduated: Boolean,
        resetUniformNumbers: Boolean,
        setAsCurrent: Boolean,
        startYearMonth: String?,
        endYearMonth: String?
    ): TeamSeason = afterInit {
        teamStore.createSeason(
            teamId = teamId,
            name = name,
            fiscalYear = fiscalYear,
            copyFromSeasonId = copyFromSeasonId,
            advanceGrades = advanceGrades,
            deactivateGraduated = deactivateGraduated,
            resetUniformNumbers = resetUniformNumbers,
            setAsCurrent = setAsCurrent,
            startYearMonth = startYearMonth,
            endYearMonth = endYearMonth
        )
    }

    override suspend fun updateSeason(season: TeamSeason) = afterInit { teamStore.updateSeason(season) }
    override suspend fun setCurrentSeason(teamId: Long, seasonId: Long) = afterInit { teamStore.setCurrentSeason(teamId, seasonId) }
    override suspend fun deleteSeason(seasonId: Long) = afterInit {
        withContext(ioDispatcher) {
            if (teamStore.deleteSeason(seasonId)) {
                gameStore.removeSeasonReference(seasonId)
                practiceStore.removeSeasonReference(seasonId)
                attendanceStore.removeSeasonReference(seasonId)
                dispatchStore.removeSeasonReference(seasonId)
            }
        }
    }
    override suspend fun upsertSeasonPlayer(seasonPlayer: SeasonPlayer) = afterInit { teamStore.upsertSeasonPlayer(seasonPlayer) }
    override suspend fun upsertSeasonCoach(seasonCoach: SeasonCoach) = afterInit { teamStore.upsertSeasonCoach(seasonCoach) }
    override suspend fun removePlayerFromSeason(seasonId: Long, playerId: Long) =
        afterInit { teamStore.removePlayerFromSeason(seasonId, playerId) }
    override suspend fun removeCoachFromSeason(seasonId: Long, coachId: Long) =
        afterInit { teamStore.removeCoachFromSeason(seasonId, coachId) }

    override suspend fun bulkUpdateGradeStatus(
        seasonId: Long,
        targetGrade: String,
        includePlayers: Boolean,
        includeCoaches: Boolean,
        setActive: Boolean?,
        setExcludeFromDefaultPractice: Boolean?
    ) = afterInit {
        teamStore.bulkUpdateGradeStatus(
            seasonId = seasonId,
            targetGrade = targetGrade,
            includePlayers = includePlayers,
            includeCoaches = includeCoaches,
            setActive = setActive,
            setExcludeFromDefaultPractice = setExcludeFromDefaultPractice
        )
    }

    override suspend fun bulkUpdatePlayerDivisions(
        seasonId: Long?,
        playerIds: Set<Long>,
        divisionIds: List<Long>,
        mode: BulkDivisionMode
    ) = afterInit {
        teamStore.bulkUpdatePlayerDivisions(
            seasonId = seasonId,
            playerIds = playerIds,
            divisionIds = divisionIds,
            mode = mode
        )
    }

    // --- 試合・スコア・ラインナップ・プリセット ---
    override suspend fun insertGame(game: Game) = afterInitUnit { gameStore.insertGame(game, currentMyTeamSeasonId = teamStore::currentMyTeamSeasonId) }
    override suspend fun deleteGame(gameId: Long) = afterInit {
        gameStore.deleteGame(gameId)
        if (gameStore.games.value.none { it.id == gameId }) {
            withContext(ioDispatcher) {
                val boards = tournamentBoardLoader()
                val (updatedBoards, changed) = TournamentBracketLogic.unlinkDeletedGameFromBoards(boards, gameId)
                if (changed) {
                    tournamentBoardSaver(updatedBoards)
                }
            }
        }
    }

    override suspend fun insertLineups(lineups: List<GameLineup>) = afterInitUnit {
        gameStore.insertLineups(lineups, { teamStore.players.value }, { teamStore.seasonPlayers.value })
    }

    override suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>) = afterInitUnit {
        gameStore.insertTeamLineups(gameId, teamId, teamLineups, { teamStore.players.value }, { teamStore.seasonPlayers.value })
    }

    override suspend fun insertPlanLineups(planId: Long, lineups: List<GameLineup>) = afterInitUnit {
        gameStore.insertPlanLineups(planId, lineups, { teamStore.players.value }, { teamStore.seasonPlayers.value })
    }

    override suspend fun insertTeamPlanLineups(planId: Long, teamId: Long, teamLineups: List<GameLineup>) = afterInitUnit {
        gameStore.insertTeamPlanLineups(planId, teamId, teamLineups, { teamStore.players.value }, { teamStore.seasonPlayers.value })
    }

    override suspend fun insertPitchRecord(record: PitchRecord) = afterInitUnit { gameStore.insertPitchRecord(record) }
    override suspend fun insertSubstitution(substitution: GameSubstitution) = afterInitUnit { gameStore.insertSubstitution(substitution) }
    override suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) = afterInitUnit { gameStore.insertSubstitutions(substitutions) }
    override suspend fun deleteSubstitutions(substitutionIds: List<Long>) = afterInit { gameStore.deleteSubstitutions(substitutionIds) }
    override suspend fun replaceGamePitchAndSubs(
        gameId: Long,
        pitchRecords: List<PitchRecord>,
        substitutions: List<GameSubstitution>
    ) = afterInitUnit {
        gameStore.replaceGamePitchAndSubs(gameId, pitchRecords, substitutions)
    }
    override suspend fun deleteLastPitchRecord(gameId: Long) = afterInit { gameStore.deleteLastPitchRecord(gameId) }
    override suspend fun deletePitchRecord(recordId: Long) = afterInit { gameStore.deletePitchRecord(recordId) }
    override suspend fun clearPitchRecordsForGame(gameId: Long) = afterInit { gameStore.clearPitchRecordsForGame(gameId) }
    override suspend fun insertLineupPlan(plan: LineupPlan) = afterInitUnit {
        gameStore.insertLineupPlan(plan, teamStore::currentMyTeamSeasonId)
    }
    override suspend fun deleteLineupPlan(planId: Long) = afterInit { gameStore.deleteLineupPlan(planId) }
    override suspend fun insertPreset(preset: GamePreset) = afterInitUnit { gameStore.insertPreset(preset) }
    override suspend fun deletePreset(presetId: Long) = afterInit { gameStore.deletePreset(presetId) }

    override fun exportGameData(gameId: Long): String? {
        val game = gameStore.games.value.find { it.id == gameId } ?: return null
        val gameLineups = gameStore.lineups.value.filter { it.gameId == gameId }
        val gamePitchRecords = gameStore.pitchRecords.value.filter { it.gameId == gameId }
        val gameSubstitutions = gameStore.substitutions.value.filter { it.gameId == gameId }

        val homeTeam = teamStore.teams.value.find { it.id == game.homeTeamId }
            ?: Team(game.homeTeamId, "ホームチーム", "ホーム")
        val visitorTeam = teamStore.teams.value.find { it.id == game.visitorTeamId }
            ?: Team(game.visitorTeamId, "ビジターチーム", "ビジター")

        val homePlayers = teamStore.players.value.filter { it.teamId == game.homeTeamId }
        val visitorPlayers = teamStore.players.value.filter { it.teamId == game.visitorTeamId }

        val exportData = GameExportData(
            game = game,
            homeTeam = homeTeam,
            visitorTeam = visitorTeam,
            homePlayers = homePlayers,
            visitorPlayers = visitorPlayers,
            lineups = gameLineups,
            pitchRecords = gamePitchRecords,
            substitutions = gameSubstitutions
        )

        return try {
            fileStore.exportJson.encodeToString(exportData)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun importGameData(jsonString: String): Boolean =
        importGameData(jsonString, targetMyTeamId = null, attachToMyTeam = true)

    override suspend fun importGameData(
        jsonString: String,
        targetMyTeamId: Long?,
        attachToMyTeam: Boolean
    ): Boolean = afterInit {
        withContext(ioDispatcher) {
            importGameMutex.withLock {
            val insertedTeamIds = mutableListOf<Long>()
            val insertedPlayerIds = mutableListOf<Long>()
            var createdGameId: Long? = null
            try {
                val data = fileStore.exportJson.decodeFromString<GameExportData>(jsonString)
                val targetGameId = data.game.id

                // 既存チーム・既存選手・既存試合を絶対に上書きしない。
                // 自チーム紐付け対象（isMyTeam）は既存ローカル自チームへマップし、それ以外は新規採番で isMyTeam = false として追加する。
                val localTeams = teamStore.teams.value
                val localMyTeams = localTeams.filter { it.isMyTeam }
                val existingTeamIds = localTeams.map { it.id }.toSet()
                val incomingTeams = listOf(data.homeTeam, data.visitorTeam).distinctBy { it.id }
                val usedTeamIds = existingTeamIds.toMutableSet()
                val mappedMyTeamIds = mutableSetOf<Long>()
                var nextTeamId = maxOf(existingTeamIds.maxOrNull() ?: 0L, incomingTeams.maxOfOrNull { it.id } ?: 0L)
                val teamIdMap = mutableMapOf<Long, Long>()
                val newTeams = mutableListOf<Team>()
                for (incomingTeam in incomingTeams) {
                    val matchedMyTeamId = if (attachToMyTeam && incomingTeam.isMyTeam) {
                        resolveMatchedLocalMyTeamId(
                            incomingTeam = incomingTeam,
                            localMyTeams = localMyTeams,
                            targetMyTeamId = targetMyTeamId,
                            alreadyMappedIds = mappedMyTeamIds
                        )
                    } else {
                        null
                    }
                    if (matchedMyTeamId != null) {
                        teamIdMap[incomingTeam.id] = matchedMyTeamId
                        mappedMyTeamIds.add(matchedMyTeamId)
                    } else {
                        val assignedId = allocateUniqueId(incomingTeam.id, usedTeamIds, nextTeamId) { nextTeamId = it }
                        teamIdMap[incomingTeam.id] = assignedId
                        newTeams.add(incomingTeam.copy(id = assignedId, isMyTeam = false))
                    }
                }
                val remappedHomeTeamId = teamIdMap[data.game.homeTeamId] ?: return@withLock false
                val remappedVisitorTeamId = teamIdMap[data.game.visitorTeamId] ?: return@withLock false
                if (newTeams.isNotEmpty()) {
                    teamStore.insertTeamsBatch(newTeams)
                    insertedTeamIds.addAll(newTeams.map { it.id })
                }

                val localPlayers = teamStore.players.value
                val existingPlayerIds = localPlayers.map { it.id }.toSet()
                val incomingPlayers = (data.homePlayers + data.visitorPlayers).distinctBy { it.id }
                val usedPlayerIds = existingPlayerIds.toMutableSet()
                val mappedLocalPlayerIds = mutableSetOf<Long>()
                var nextPlayerId = maxOf(existingPlayerIds.maxOrNull() ?: 0L, incomingPlayers.maxOfOrNull { it.id } ?: 0L)
                val playerIdMap = mutableMapOf<Long, Long>()
                val newPlayers = mutableListOf<Player>()
                for (incomingPlayer in incomingPlayers) {
                    val mappedTeamId = teamIdMap[incomingPlayer.teamId] ?: continue
                    val matchedPlayerId = if (mappedTeamId in mappedMyTeamIds) {
                        val teamExistingPlayers = localPlayers.filter { it.teamId == mappedTeamId }
                        resolveMatchedLocalPlayerId(
                            incomingPlayer = incomingPlayer,
                            localTeamPlayers = teamExistingPlayers,
                            alreadyMappedIds = mappedLocalPlayerIds
                        )
                    } else {
                        null
                    }
                    if (matchedPlayerId != null) {
                        playerIdMap[incomingPlayer.id] = matchedPlayerId
                        mappedLocalPlayerIds.add(matchedPlayerId)
                    } else {
                        val assignedId = allocateUniqueId(incomingPlayer.id, usedPlayerIds, nextPlayerId) { nextPlayerId = it }
                        playerIdMap[incomingPlayer.id] = assignedId
                        newPlayers.add(incomingPlayer.copy(id = assignedId, teamId = mappedTeamId))
                    }
                }
                if (newPlayers.isNotEmpty()) {
                    teamStore.insertPlayersBatch(newPlayers)
                    insertedPlayerIds.addAll(newPlayers.map { it.id })
                }

                val existingGameIds = (gameStore.games.value.map { it.id } + gameStore.lineupPlans.value.map { it.id }).toSet()
                val newGameId = if (targetGameId in existingGameIds) {
                    maxOf(existingGameIds.maxOrNull() ?: 0L, targetGameId) + 1L
                } else {
                    targetGameId
                }
                val remappedManualStats = data.game.manualStats?.let { ms ->
                    ms.copy(
                        batterLines = ms.batterLines.mapNotNull { line ->
                            playerIdMap[line.playerId]?.let { line.copy(playerId = it) }
                        },
                        pitcherLines = ms.pitcherLines.mapNotNull { line ->
                            playerIdMap[line.playerId]?.let { line.copy(playerId = it) }
                        }
                    )
                }
                val remappedGame = data.game.copy(
                    id = newGameId,
                    homeTeamId = remappedHomeTeamId,
                    visitorTeamId = remappedVisitorTeamId,
                    seasonId = null,
                    divisionId = null,
                    manualStats = remappedManualStats
                )

                // 対象試合IDに一致するデータのみ抽出し、FK をすべて張り替えてから保存（未マップ生IDはスキップ）
                val scopedLineups = data.lineups
                    .filter { it.gameId == targetGameId }
                    .mapNotNull { lineup ->
                        val mappedTeamId = teamIdMap[lineup.teamId] ?: return@mapNotNull null
                        val mappedPlayerId = if (lineup.playerId < 0L) {
                            lineup.playerId
                        } else {
                            playerIdMap[lineup.playerId] ?: return@mapNotNull null
                        }
                        lineup.copy(
                            gameId = newGameId,
                            teamId = mappedTeamId,
                            playerId = mappedPlayerId
                        )
                    }
                val existingPitchIds = gameStore.pitchRecords.value.map { it.id }.toSet()
                val rawPitchRecords = data.pitchRecords.filter { it.gameId == targetGameId }
                val usedPitchIds = existingPitchIds.toMutableSet()
                var nextPitchId = maxOf(existingPitchIds.maxOrNull() ?: 0L, rawPitchRecords.maxOfOrNull { it.id } ?: 0L)
                val scopedPitchRecords = rawPitchRecords.map { rec ->
                    val assignedId = if (rec.id in usedPitchIds) {
                        nextPitchId += 1L
                        while (nextPitchId in usedPitchIds) nextPitchId++
                        nextPitchId
                    } else {
                        rec.id
                    }
                    usedPitchIds.add(assignedId)
                    rec.copy(
                        id = assignedId,
                        gameId = newGameId,
                        batterId = if (rec.batterId > 0L) (playerIdMap[rec.batterId] ?: 0L) else rec.batterId,
                        pitcherId = if (rec.pitcherId > 0L) (playerIdMap[rec.pitcherId] ?: 0L) else rec.pitcherId,
                        subNewPlayerId = rec.subNewPlayerId?.let { if (it > 0L) playerIdMap[it] else it },
                        runnerMovements = rec.runnerMovements.mapNotNull { mv ->
                            if (mv.playerId > 0L) {
                                playerIdMap[mv.playerId]?.let { mv.copy(playerId = it) }
                            } else {
                                mv
                            }
                        }
                    )
                }
                val existingSubIds = gameStore.substitutions.value.map { it.id }.toSet()
                val rawSubstitutions = data.substitutions.filter { it.gameId == targetGameId }
                val usedSubIds = existingSubIds.toMutableSet()
                var nextSubId = maxOf(existingSubIds.maxOrNull() ?: 0L, rawSubstitutions.maxOfOrNull { it.id } ?: 0L)
                val scopedSubstitutions = rawSubstitutions.mapNotNull { sub ->
                    val mappedTeamId = teamIdMap[sub.teamId] ?: return@mapNotNull null
                    val mappedOutId = if (sub.outPlayerId > 0L) (playerIdMap[sub.outPlayerId] ?: return@mapNotNull null) else sub.outPlayerId
                    val mappedInId = if (sub.inPlayerId > 0L) (playerIdMap[sub.inPlayerId] ?: return@mapNotNull null) else sub.inPlayerId
                    val assignedId = if (sub.id in usedSubIds) {
                        nextSubId += 1L
                        while (nextSubId in usedSubIds) nextSubId++
                        nextSubId
                    } else {
                        sub.id
                    }
                    usedSubIds.add(assignedId)
                    sub.copy(
                        id = assignedId,
                        gameId = newGameId,
                        teamId = mappedTeamId,
                        outPlayerId = mappedOutId,
                        inPlayerId = mappedInId
                    )
                }

                gameStore.insertGame(remappedGame, assignCurrentSeasonIfMissing = false, currentMyTeamSeasonId = teamStore::currentMyTeamSeasonId)
                createdGameId = newGameId
                if (scopedLineups.isNotEmpty()) {
                    gameStore.insertLineups(scopedLineups, { teamStore.players.value }, { teamStore.seasonPlayers.value })
                }
                gameStore.replaceGamePitchAndSubs(
                    gameId = newGameId,
                    pitchRecords = scopedPitchRecords,
                    substitutions = scopedSubstitutions
                )
                true
            } catch (ce: kotlinx.coroutines.CancellationException) {
                createdGameId?.let { gid -> runCatching { gameStore.deleteGame(gid) } }
                insertedPlayerIds.forEach { pid -> runCatching { teamStore.deletePlayer(pid) } }
                insertedTeamIds.forEach { tid -> runCatching { teamStore.deleteTeam(tid) } }
                throw ce
            } catch (_: Exception) {
                createdGameId?.let { gid -> runCatching { gameStore.deleteGame(gid) } }
                insertedPlayerIds.forEach { pid -> runCatching { teamStore.deletePlayer(pid) } }
                insertedTeamIds.forEach { tid -> runCatching { teamStore.deleteTeam(tid) } }
                false
            }
            }
        }
    }

    // --- 練習・ドリル ---
    override suspend fun insertPracticePlan(plan: PracticePlan) = afterInitUnit {
        practiceStore.insertPracticePlan(plan, teamStore::currentMyTeamSeasonId)
    }
    override suspend fun deletePracticePlan(planId: Long) = afterInit { practiceStore.deletePracticePlan(planId) }
    override suspend fun insertPracticePreset(preset: PracticePreset) = afterInitUnit { practiceStore.insertPracticePreset(preset) }
    override suspend fun deletePracticePreset(presetId: Long) = afterInit { practiceStore.deletePracticePreset(presetId) }
    override suspend fun resetPracticePresetsToDefault() = afterInit { practiceStore.resetPracticePresetsToDefault() }
    override suspend fun insertRotationStationTemplate(template: RotationStationTemplate) = afterInitUnit {
        practiceStore.insertRotationStationTemplate(template)
    }
    override suspend fun deleteRotationStationTemplate(templateId: Long) = afterInit {
        practiceStore.deleteRotationStationTemplate(templateId)
    }
    override suspend fun resetRotationStationTemplatesToDefault() = afterInit {
        practiceStore.resetRotationStationTemplatesToDefault()
    }
    override suspend fun insertDrillNote(note: DrillNote): Boolean = afterInit { practiceStore.insertDrillNote(note) }
    override suspend fun deleteDrillNote(noteId: Long) = afterInit { practiceStore.deleteDrillNote(noteId) }
    override suspend fun toggleDrillFavorite(noteId: Long) = afterInitUnit { practiceStore.toggleDrillFavorite(noteId) }

    // --- 出欠 ---
    override suspend fun insertAttendanceRecord(record: AttendanceRecord) = afterInitUnit {
        attendanceStore.insertAttendanceRecord(record, teamStore::currentMyTeamSeasonId)
    }
    override suspend fun deleteAttendanceRecord(recordId: Long) = afterInit { attendanceStore.deleteAttendanceRecord(recordId) }
    override suspend fun duplicateAttendanceRecord(recordId: Long, newDate: String): AttendanceRecord? = afterInit {
        attendanceStore.duplicateAttendanceRecord(recordId, newDate)
    }
    override suspend fun upsertAttendanceImportAliases(aliases: List<AttendanceImportAlias>) = afterInitUnit {
        attendanceStore.upsertAttendanceImportAliases(aliases)
    }

    // --- 配車・車両 ---
    override suspend fun insertVehicle(vehicle: TeamVehicle): Long = afterInit {
        dispatchStore.insertVehicle(vehicle, teamStore::currentSeasonIdForTeam, syncCurrentSeason = true)
    }
    override suspend fun insertVehicle(vehicle: TeamVehicle, syncCurrentSeason: Boolean): Long = afterInit {
        dispatchStore.insertVehicle(vehicle, teamStore::currentSeasonIdForTeam, syncCurrentSeason = syncCurrentSeason)
    }
    override suspend fun deleteVehicle(vehicleId: Long) = afterInitUnit { dispatchStore.deleteVehicle(vehicleId) }
    override suspend fun upsertSeasonVehicle(seasonVehicle: SeasonVehicle) = afterInitUnit {
        dispatchStore.upsertSeasonVehicle(seasonVehicle, teamStore::isCurrentSeason)
    }
    override suspend fun insertDispatchPlan(plan: DispatchPlan) = afterInitUnit {
        dispatchStore.insertDispatchPlan(plan, teamStore::currentMyTeamSeasonId)
    }
    override suspend fun deleteDispatchPlan(planId: Long) = afterInit { dispatchStore.deleteDispatchPlan(planId) }

    // --- 審判 ---
    override suspend fun saveUmpireState(state: UmpireSavedState) = afterInitUnit { umpireStore.saveUmpireState(state) }
    override suspend fun clearUmpireState() = afterInitUnit { umpireStore.clearUmpireState() }
    override suspend fun getUmpireState(): UmpireSavedState? = afterInit { umpireStore.getUmpireState() }
    override suspend fun insertUmpireHistory(history: UmpireGameHistory) = afterInitUnit { umpireStore.insertUmpireHistory(history) }
    override suspend fun deleteUmpireHistory(historyId: Long) = afterInitUnit { umpireStore.deleteUmpireHistory(historyId) }

    // --- 練習ツール（#123・#124 サマリー上書き保存） ---
    override suspend fun saveSpeedGunSession(
        playerId: Long,
        distanceMeters: Double,
        sessionSpeedsKmh: List<Double>,
        measuredAt: Long,
        isRubberBall: Boolean
    ): Boolean = afterInit {
        practiceToolsStore.saveSpeedGunSession(playerId, distanceMeters, sessionSpeedsKmh, measuredAt, isRubberBall)
    }
    override suspend fun updateSpeedGunPersonalBest(
        playerId: Long,
        distanceMeters: Double,
        newPbMaxKmh: Double,
        clearPreviousPb: Boolean
    ): Boolean = afterInit {
        practiceToolsStore.updateSpeedGunPersonalBest(playerId, distanceMeters, newPbMaxKmh, clearPreviousPb)
    }
    override suspend fun saveBaseRunningSession(
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int,
        sessionMillis: List<Long>,
        measuredAt: Long
    ): Boolean = afterInit {
        practiceToolsStore.saveBaseRunningSession(playerId, baseLengthMeters, baseCount, sessionMillis, measuredAt)
    }
    override suspend fun deleteSpeedGunSummary(playerId: Long, distanceMeters: Double): Boolean = afterInit {
        practiceToolsStore.deleteSpeedGunSummary(playerId, distanceMeters)
    }
    override suspend fun deleteBaseRunningSummary(
        playerId: Long,
        baseLengthMeters: Double,
        baseCount: Int
    ): Boolean = afterInit {
        practiceToolsStore.deleteBaseRunningSummary(playerId, baseLengthMeters, baseCount)
    }
    override suspend fun updatePracticeToolsSettings(settings: PracticeToolsSettings): Boolean = afterInit {
        practiceToolsStore.updateSettings(settings)
    }
    override suspend fun saveFormCheckRecord(record: FormCheckRecord): Boolean = afterInit {
        practiceToolsStore.saveFormCheckRecord(record)
    }
    override suspend fun deleteFormCheckRecord(recordId: Long): Boolean = afterInit {
        practiceToolsStore.deleteFormCheckRecord(recordId)
    }

    // --- アプリ設定 ---
    override suspend fun updateThemeMode(mode: ThemeMode) = afterInit { settingsStore.updateThemeMode(mode) }
    override suspend fun updateThemeColor(color: AppThemeColor) = afterInit { settingsStore.updateThemeColor(color) }
    override suspend fun updateUseRefinedUi(enabled: Boolean) = afterInit {
        settingsStore.updateUseRefinedUi(enabled)
    }
    override suspend fun updateAutoCheckAppUpdate(enabled: Boolean) = afterInit {
        settingsStore.updateAutoCheckAppUpdate(enabled)
    }
    override suspend fun updateUmpireVoiceSettings(voiceName: String, style: UmpireVoiceStyle) = afterInit {
        settingsStore.updateUmpireVoiceSettings(voiceName, style)
    }
    override suspend fun updateDefaultStatsPeriod(periodKey: String, customStart: String, customEnd: String) = afterInit {
        settingsStore.updateDefaultStatsPeriod(periodKey, customStart, customEnd)
    }
    override suspend fun updateCustomStatsMetrics(metrics: List<CustomStatsMetric>) = afterInit {
        settingsStore.updateCustomStatsMetrics(metrics)
    }
    override suspend fun updateStatsDisplaySettings(
        hiddenSummaryKeys: List<String>,
        hiddenBattingKeys: List<String>,
        hiddenPitchingKeys: List<String>
    ) = afterInit {
        settingsStore.updateStatsDisplaySettings(hiddenSummaryKeys, hiddenBattingKeys, hiddenPitchingKeys)
    }
    override suspend fun updateStatsQualificationFactors(
        paFactor: Double,
        inningsFactor: Double
    ) = afterInit {
        settingsStore.updateStatsQualificationFactors(paFactor, inningsFactor)
    }
    override suspend fun updatePracticeAnalyticsExclusions(
        excludedMenus: List<String>,
        excludedCategories: List<String>
    ) = afterInit {
        settingsStore.updatePracticeAnalyticsExclusions(excludedMenus, excludedCategories)
    }
    override suspend fun updateSavedLocations(locations: List<String>) = afterInit { settingsStore.updateSavedLocations(locations) }
    override suspend fun updateSavedTournaments(tournaments: List<String>) = afterInit { settingsStore.updateSavedTournaments(tournaments) }
    override suspend fun updateCustomTeamQuestTargets(targets: Map<String, Int>) = afterInit {
        settingsStore.updateCustomTeamQuestTargets(targets)
    }
    override suspend fun updateTournamentRules(rules: List<TournamentRuleConfig>) = afterInit {
        settingsStore.updateTournamentRules(rules)
    }
    override suspend fun saveTournamentMaster(
        tournaments: List<String>,
        rules: List<TournamentRuleConfig>
    ) = afterInit {
        settingsStore.saveTournamentMaster(tournaments, rules)
    }
    override suspend fun updateDefaultSheetInnings(innings: Int) = afterInit { settingsStore.updateDefaultSheetInnings(innings) }
    override suspend fun updateScoreInputMode(mode: ScoreInputMode) = afterInit { settingsStore.updateScoreInputMode(mode) }
    override suspend fun updateScoreAssistSettings(vibrationEnabled: Boolean, volumeKeyEnabled: Boolean) = afterInit {
        settingsStore.updateScoreAssistSettings(vibrationEnabled, volumeKeyEnabled)
    }
    override suspend fun updateScorebookSymbols(symbols: ScorebookSymbols) = afterInit { settingsStore.updateScorebookSymbols(symbols) }
    override suspend fun resetScorebookSymbols() = afterInit { settingsStore.resetScorebookSymbols() }

    // --- バックアップ・リストア ---
    override suspend fun updateAutoBackupSettings(
        enabled: Boolean,
        treeUri: String,
        folderLabel: String
    ) = afterInit {
        settingsStore.updateAutoBackupSettings(enabled, treeUri, folderLabel)
    }
    override suspend fun dismissAutoBackupPrompt() = afterInit {
        settingsStore.dismissAutoBackupPrompt()
    }
    override suspend fun recordAutoBackupResult(
        lastSyncedAt: Long?,
        lastError: String
    ) = afterInit {
        settingsStore.recordAutoBackupResult(lastSyncedAt, lastError)
    }
    override suspend fun exportAllData(): String = exportSelectedData(BackupCategory.entries.toSet())
    override suspend fun exportSelectedData(categories: Set<BackupCategory>): String = afterInit {
        backupCoordinator.exportSelectedData(categories)
    }
    override fun parseBackupData(jsonString: String): AppBackupData? = BackupCodec.decode(jsonString)
    override suspend fun importAllData(backup: AppBackupData): Boolean = afterInit {
        backupCoordinator.importAllData(backup)
    }
    override suspend fun importSelectedData(backup: AppBackupData, categories: Set<BackupCategory>): Boolean = afterInit {
        backupCoordinator.importAllData(backup, selectedCategories = categories)
    }

    private fun allocateUniqueId(
        preferredId: Long,
        usedIds: MutableSet<Long>,
        currentMaxId: Long,
        onMaxUpdated: (Long) -> Unit
    ): Long {
        val assignedId = if (preferredId in usedIds) {
            var candidate = currentMaxId + 1L
            while (candidate in usedIds) candidate++
            onMaxUpdated(candidate)
            candidate
        } else {
            preferredId
        }
        usedIds.add(assignedId)
        return assignedId
    }

    private fun normalizeEntityName(raw: String): String =
        raw.replace('\u3000', ' ')
            .trim()
            .replace(MULTI_SPACE_REGEX, " ")

    private fun resolveMatchedLocalMyTeamId(
        incomingTeam: Team,
        localMyTeams: List<Team>,
        targetMyTeamId: Long?,
        alreadyMappedIds: Set<Long>
    ): Long? {
        val candidates = localMyTeams.filter { it.id !in alreadyMappedIds }
        if (targetMyTeamId != null) {
            return candidates.firstOrNull { it.id == targetMyTeamId }?.id
        }
        val normalizedIncoming = normalizeEntityName(incomingTeam.name)
        if (normalizedIncoming.isEmpty()) return null
        val nameMatches = candidates.filter { normalizeEntityName(it.name) == normalizedIncoming }
        return nameMatches.singleOrNull()?.id
    }

    private fun resolveMatchedLocalPlayerId(
        incomingPlayer: Player,
        localTeamPlayers: List<Player>,
        alreadyMappedIds: Set<Long>
    ): Long? {
        val normalizedIncoming = normalizeEntityName(incomingPlayer.name)
        if (normalizedIncoming.isEmpty()) return null
        val nameMatches = localTeamPlayers.filter {
            it.id !in alreadyMappedIds && normalizeEntityName(it.name) == normalizedIncoming
        }
        if (nameMatches.isEmpty()) return null
        val hasUniform = incomingPlayer.defaultUniformNumber != Player.UNIFORM_NUMBER_NONE &&
            incomingPlayer.defaultUniformNumber >= 0
        if (hasUniform) {
            val exactMatches = nameMatches.filter {
                it.defaultUniformNumber == incomingPlayer.defaultUniformNumber
            }
            if (exactMatches.size == 1) return exactMatches.single().id
        }
        return nameMatches.singleOrNull()?.id
    }

    private companion object {
        val MULTI_SPACE_REGEX = Regex("""\s+""")
    }
}
