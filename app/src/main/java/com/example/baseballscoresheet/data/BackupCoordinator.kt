package com.example.baseballscoresheet.data

import android.content.Context
import com.example.baseballscoresheet.ui.stats.TournamentBoard
import com.example.baseballscoresheet.ui.stats.TournamentBoardStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun encode(data: AppBackupData): String = json.encodeToString(data)

    fun decode(jsonString: String): AppBackupData? {
        return try {
            val trimmed = jsonString.removePrefix("\uFEFF").trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
            val root = json.parseToJsonElement(trimmed) as? JsonObject ?: return null
            val versionElement = root["formatVersion"] as? JsonPrimitive ?: return null
            if (versionElement.isString) return null
            val version = versionElement.intOrNull ?: return null
            if (version !in 1..AppBackupData.CURRENT_FORMAT_VERSION) return null
            val parsed = json.decodeFromJsonElement<AppBackupData>(root)
            if (parsed.formatVersion !in 1..AppBackupData.CURRENT_FORMAT_VERSION) return null
            parsed
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

internal class BackupCoordinator(
    private val teamStore: TeamDataStore,
    private val gameStore: GameDataStore,
    private val practiceStore: PracticeDataStore,
    private val attendanceStore: AttendanceDataStore,
    private val dispatchStore: DispatchDataStore,
    private val umpireStore: UmpireDataStore,
    private val settingsStore: SettingsDataStore,
    private val ioDispatcher: CoroutineDispatcher,
    private val tournamentBoardLoader: () -> List<TournamentBoard> = { emptyList() },
    private val tournamentBoardSaver: (List<TournamentBoard>) -> Boolean = { true },
    private val practiceToolsStore: PracticeToolsDataStore? = null
) {
    companion object {
        fun defaultTournamentBoardLoader(context: Context): () -> List<TournamentBoard> =
            { TournamentBoardStore.loadBoards(context) }

        fun defaultTournamentBoardSaver(context: Context): (List<TournamentBoard>) -> Boolean =
            { boards -> TournamentBoardStore.replaceFromBackup(context, boards) }
    }
    @Volatile
    var lastImportError: String? = null
        private set

    private val ioMutex = Mutex()

    private data class FullStoreSnapshot(
        val teams: List<Team>,
        val players: List<Player>,
        val coaches: List<Coach>,
        val teamSeasons: List<TeamSeason>,
        val seasonPlayers: List<SeasonPlayer>,
        val seasonCoaches: List<SeasonCoach>,
        val teamDivisions: List<TeamDivision>,
        val games: List<Game>,
        val lineups: List<GameLineup>,
        val planLineups: List<GameLineup>,
        val pitchRecords: List<PitchRecord>,
        val substitutions: List<GameSubstitution>,
        val lineupPlans: List<LineupPlan>,
        val presets: List<GamePreset>,
        val practicePlans: List<PracticePlan>,
        val practicePresets: List<PracticePreset>,
        val rotationStationTemplates: List<RotationStationTemplate>,
        val drillNotes: List<DrillNote>,
        val umpireState: UmpireSavedState?,
        val umpireHistories: List<UmpireGameHistory>,
        val attendanceRecords: List<AttendanceRecord>,
        val attendanceImportAliases: List<AttendanceImportAlias>,
        val vehicles: List<TeamVehicle>,
        val seasonVehicles: List<SeasonVehicle>,
        val dispatchPlans: List<DispatchPlan>,
        val tournamentBoards: List<TournamentBoard>,
        val practiceToolsData: PracticeToolsData?,
        val appSettings: AppSettings
    )

    private fun captureSnapshot(): FullStoreSnapshot = FullStoreSnapshot(
        teams = teamStore.teams.value,
        players = teamStore.players.value,
        coaches = teamStore.coaches.value,
        teamSeasons = teamStore.teamSeasons.value,
        seasonPlayers = teamStore.seasonPlayers.value,
        seasonCoaches = teamStore.seasonCoaches.value,
        teamDivisions = teamStore.teamDivisions.value,
        games = gameStore.games.value,
        lineups = gameStore.gameLineups.value,
        planLineups = gameStore.planLineups.value,
        pitchRecords = gameStore.pitchRecords.value,
        substitutions = gameStore.substitutions.value,
        lineupPlans = gameStore.lineupPlans.value,
        presets = gameStore.presets.value,
        practicePlans = practiceStore.practicePlans.value,
        practicePresets = practiceStore.practicePresets.value,
        rotationStationTemplates = practiceStore.rotationStationTemplates.value,
        drillNotes = practiceStore.drillNotes.value,
        umpireState = umpireStore.umpireState.value,
        umpireHistories = umpireStore.umpireHistories.value,
        attendanceRecords = attendanceStore.attendanceRecords.value,
        attendanceImportAliases = attendanceStore.attendanceImportAliases.value,
        vehicles = dispatchStore.vehicles.value,
        seasonVehicles = dispatchStore.seasonVehicles.value,
        dispatchPlans = dispatchStore.dispatchPlans.value,
        tournamentBoards = tournamentBoardLoader(),
        practiceToolsData = practiceToolsStore?.data?.value,
        appSettings = settingsStore.appSettings.value
    )

    private suspend fun restoreSnapshot(snapshot: FullStoreSnapshot): List<String> {
        val failed = mutableListOf<String>()
        suspend fun attempt(name: String, block: suspend () -> Boolean) {
            val ok = runCatching { block() }.getOrDefault(false)
            if (!ok) failed.add(name)
        }
        attempt("teamStore") {
            teamStore.replaceRosterFromBackup(
                teams = snapshot.teams,
                players = snapshot.players,
                coaches = snapshot.coaches,
                teamSeasons = snapshot.teamSeasons,
                seasonPlayers = snapshot.seasonPlayers,
                seasonCoaches = snapshot.seasonCoaches,
                teamDivisions = snapshot.teamDivisions
            )
        }
        attempt("gameStore") {
            gameStore.replaceGamesFromBackup(
                games = snapshot.games,
                pitchRecords = snapshot.pitchRecords,
                substitutions = snapshot.substitutions,
                presets = snapshot.presets
            )
        }
        attempt("lineupPlans") { gameStore.replaceLineupPlansFromBackup(snapshot.lineupPlans) }
        attempt("lineups") { gameStore.replaceLineupsFromBackup(snapshot.lineups) }
        attempt("planLineups") { gameStore.replacePlanLineupsFromBackup(snapshot.planLineups) }
        attempt("practiceStore") {
            practiceStore.replacePracticeFromBackup(
                practicePlans = snapshot.practicePlans,
                practicePresets = snapshot.practicePresets,
                rotationStationTemplates = snapshot.rotationStationTemplates
            )
        }
        attempt("drillNotes") { practiceStore.replaceDrillNotesFromBackup(snapshot.drillNotes) }
        attempt("umpireStore") {
            umpireStore.replaceFromBackup(
                state = snapshot.umpireState,
                histories = snapshot.umpireHistories
            )
        }
        attempt("attendanceStore") {
            attendanceStore.replaceFromBackup(
                records = snapshot.attendanceRecords,
                aliases = snapshot.attendanceImportAliases
            )
        }
        attempt("dispatchStore") {
            dispatchStore.replaceFromBackup(
                vehicles = snapshot.vehicles,
                seasonVehicles = snapshot.seasonVehicles,
                dispatchPlans = snapshot.dispatchPlans
            )
        }
        attempt("TournamentBoardStore") { tournamentBoardSaver(snapshot.tournamentBoards) }
        if (practiceToolsStore != null && snapshot.practiceToolsData != null) {
            attempt("practiceToolsStore") { practiceToolsStore.replaceFromBackup(snapshot.practiceToolsData) }
        }
        attempt("settingsStore") { settingsStore.replaceFromBackup(snapshot.appSettings) }
        return failed
    }

    suspend fun exportSelectedData(categories: Set<BackupCategory>): String = withContext(ioDispatcher) {
        ioMutex.withLock {
        val includeAll = categories.size >= BackupCategory.entries.size
        val includeRoster = BackupCategory.TEAM_ROSTER in categories
        val includeAttendance = BackupCategory.ATTENDANCE in categories
        val includeDispatch = BackupCategory.DISPATCH in categories
        val includePractice = BackupCategory.PRACTICE in categories
        val includeDrillNotes = BackupCategory.DRILL_NOTES in categories
        val includeLineupPlans = BackupCategory.LINEUP_PLANS in categories
        val includeGames = BackupCategory.GAMES_AND_STATS in categories
        val includeUmpire = BackupCategory.UMPIRE in categories
        val includeSettings = BackupCategory.SETTINGS in categories

        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = System.currentTimeMillis(),
            includedCategories = if (includeAll) null else categories.map { it.name }.sorted(),
            appSettings = if (includeSettings) settingsStore.appSettings.value else AppSettings(),
            teams = if (includeRoster) teamStore.teams.value else emptyList(),
            players = if (includeRoster) teamStore.players.value else emptyList(),
            coaches = if (includeRoster) teamStore.coaches.value else emptyList(),
            games = if (includeGames) gameStore.games.value else emptyList(),
            lineups = if (includeGames) gameStore.gameLineups.value else emptyList(),
            planLineups = if (includeLineupPlans) gameStore.planLineups.value else emptyList(),
            pitchRecords = if (includeGames) gameStore.pitchRecords.value else emptyList(),
            substitutions = if (includeGames) gameStore.substitutions.value else emptyList(),
            lineupPlans = if (includeLineupPlans) gameStore.lineupPlans.value else emptyList(),
            presets = if (includeGames) gameStore.presets.value else emptyList(),
            practicePlans = if (includePractice) practiceStore.practicePlans.value else emptyList(),
            practicePresets = if (includePractice) practiceStore.practicePresets.value else emptyList(),
            rotationStationTemplates = if (includePractice) practiceStore.rotationStationTemplates.value else emptyList(),
            drillNotes = if (includeDrillNotes) practiceStore.drillNotes.value else emptyList(),
            umpireState = if (includeUmpire) umpireStore.umpireState.value else null,
            umpireHistories = if (includeUmpire) umpireStore.umpireHistories.value else emptyList(),
            teamSeasons = if (includeRoster) teamStore.teamSeasons.value else emptyList(),
            seasonPlayers = if (includeRoster) teamStore.seasonPlayers.value else emptyList(),
            seasonCoaches = if (includeRoster) teamStore.seasonCoaches.value else emptyList(),
            teamDivisions = if (includeRoster) teamStore.teamDivisions.value else emptyList(),
            attendanceRecords = if (includeAttendance) attendanceStore.attendanceRecords.value else emptyList(),
            attendanceImportAliases = if (includeAttendance) attendanceStore.attendanceImportAliases.value else emptyList(),
            teamVehicles = if (includeDispatch) dispatchStore.vehicles.value else emptyList(),
            seasonVehicles = if (includeDispatch) dispatchStore.seasonVehicles.value else emptyList(),
            dispatchPlans = if (includeDispatch) dispatchStore.dispatchPlans.value else emptyList(),
            tournamentBoards = if (includeGames) tournamentBoardLoader() else emptyList(),
            practiceToolsData = if (includePractice) practiceToolsStore?.data?.value else null
        )
        BackupCodec.encode(backup)
        }
    }

    suspend fun importAllData(
        backup: AppBackupData,
        selectedCategories: Set<BackupCategory>? = null,
        onBeforeFinalize: (() -> Unit)? = null
    ): Boolean = withContext(ioDispatcher) {
        ioMutex.withLock {
        if (backup.formatVersion !in 1..AppBackupData.CURRENT_FORMAT_VERSION) {
            lastImportError = "未対応のバックアップ形式バージョンです (${backup.formatVersion})"
            return@withLock false
        }
        val availableCats = backup.resolvedCategories()
        val cats = if (selectedCategories != null) {
            availableCats.intersect(selectedCategories)
        } else {
            availableCats
        }
        if (cats.isEmpty()) {
            lastImportError = "復元対象のカテゴリが選択されていません"
            return@withLock false
        }
        lastImportError = null
        val snapshot = captureSnapshot()
        fun failWithRollback(reason: String, rollbackFailures: List<String> = emptyList()): Boolean {
            lastImportError = if (rollbackFailures.isEmpty()) {
                reason
            } else {
                "$reason（ロールバック失敗: ${rollbackFailures.joinToString(", ")}）"
            }
            return false
        }
        try {
            val includeRoster = BackupCategory.TEAM_ROSTER in cats
            val includeAttendance = BackupCategory.ATTENDANCE in cats
            val includeDispatch = BackupCategory.DISPATCH in cats
            val includePractice = BackupCategory.PRACTICE in cats
            val includeDrillNotes = BackupCategory.DRILL_NOTES in cats
            val includeLineupPlans = BackupCategory.LINEUP_PLANS in cats
            val includeGames = BackupCategory.GAMES_AND_STATS in cats
            val includeUmpire = BackupCategory.UMPIRE in cats
            val includeSettings = BackupCategory.SETTINGS in cats

            val cleanTeams = backup.teams.distinctBy { it.id }
            val cleanPlayers = backup.players.distinctBy { it.id }
            val cleanCoaches = backup.coaches.distinctBy { it.id }
            val cleanTeamSeasons = backup.teamSeasons.distinctBy { it.id }
            val cleanTeamDivisions = backup.teamDivisions.distinctBy { it.id }
            val cleanGames = backup.games.distinctBy { it.id }
            val backupGameIds = cleanGames.map { it.id }.toSet()
            val cleanPitchRecords = backup.pitchRecords
                .distinctBy { it.id }
                .filter { it.gameId in backupGameIds }
            val cleanSubstitutions = backup.substitutions
                .distinctBy { it.id }
                .filter { it.gameId in backupGameIds }
            val cleanPresets = backup.presets.distinctBy { it.id }
            val cleanLineupPlans = backup.lineupPlans.distinctBy { it.id }
            val cleanPracticePlans = backup.practicePlans.distinctBy { it.id }
            val cleanPracticePresets = backup.practicePresets.distinctBy { it.id }
            val cleanRotationTemplates = backup.rotationStationTemplates.distinctBy { it.id }
            val cleanDrillNotes = backup.drillNotes.distinctBy { it.id }
            val cleanUmpireHistories = backup.umpireHistories.distinctBy { it.id }
            val cleanAttendanceRecords = backup.attendanceRecords.distinctBy { it.id }
            val cleanTeamVehicles = backup.teamVehicles.distinctBy { it.id }
            val cleanDispatchPlans = backup.dispatchPlans.distinctBy { it.id }
            val cleanTournamentBoards = backup.tournamentBoards?.distinctBy { it.id }

            val cleanSeasonPlayers = backup.seasonPlayers.distinctBy { it.seasonId to it.playerId }
            val cleanSeasonCoaches = backup.seasonCoaches.distinctBy { it.seasonId to it.coachId }
            if (includeRoster) {
                val ok = teamStore.replaceRosterFromBackup(
                    teams = cleanTeams,
                    players = cleanPlayers,
                    coaches = cleanCoaches,
                    teamSeasons = cleanTeamSeasons,
                    seasonPlayers = cleanSeasonPlayers,
                    seasonCoaches = cleanSeasonCoaches,
                    teamDivisions = cleanTeamDivisions
                )
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("チーム・名簿データの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeGames) {
                val ok = gameStore.replaceGamesFromBackup(
                    games = cleanGames,
                    pitchRecords = cleanPitchRecords,
                    substitutions = cleanSubstitutions,
                    presets = cleanPresets
                )
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("試合データの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeLineupPlans) {
                val ok = gameStore.replaceLineupPlansFromBackup(cleanLineupPlans)
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("オーダー計画の書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeGames) {
                val importedGameLineups = backup.lineups
                    .filter { it.gameId in backupGameIds }
                    .distinctBy { Triple(it.gameId, it.teamId, it.playerId) }
                val ok = gameStore.replaceLineupsFromBackup(importedGameLineups)
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("試合オーダーの書き込みに失敗しました", rollbackFailures)
                }
                if (cleanTournamentBoards != null) {
                    val okBoards = tournamentBoardSaver(cleanTournamentBoards)
                    if (!okBoards) {
                        val rollbackFailures = restoreSnapshot(snapshot)
                        return@withLock failWithRollback("大会表データの書き込みに失敗しました", rollbackFailures)
                    }
                }
            }

            if (includeLineupPlans) {
                val backupPlanIds = cleanLineupPlans.map { it.id }.toSet()
                val rawPlanLineups = backup.planLineups
                    ?: run {
                        val collidingIds = backupPlanIds.intersect(backupGameIds)
                        if (collidingIds.isNotEmpty()) {
                            runCatching {
                                android.util.Log.w(
                                    "BackupCoordinator",
                                    "Legacy backup has colliding LineupPlan/Game IDs: $collidingIds"
                                )
                            }
                        }
                        backup.lineups.filter { it.gameId in backupPlanIds && it.gameId !in backupGameIds }
                    }
                val importedPlanLineups = rawPlanLineups
                    .filter { it.gameId in backupPlanIds }
                    .distinctBy { Triple(it.gameId, it.teamId, it.playerId) }
                val okPlan = gameStore.replacePlanLineupsFromBackup(importedPlanLineups)
                if (!okPlan) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("オーダー計画ラインアップの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includePractice) {
                val ok = practiceStore.replacePracticeFromBackup(
                    practicePlans = cleanPracticePlans,
                    practicePresets = cleanPracticePresets,
                    rotationStationTemplates = cleanRotationTemplates
                )
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("練習メニューの書き込みに失敗しました", rollbackFailures)
                }
                val importedTools = backup.practiceToolsData
                if (importedTools != null && practiceToolsStore != null) {
                    val sanitizedTools = importedTools.copy(
                        speedGunRecords = dedupeLegacyByNonZeroId(importedTools.speedGunRecords) { it.id },
                        baseRunningRecords = dedupeLegacyByNonZeroId(importedTools.baseRunningRecords) { it.id },
                        speedGunSummaries = PracticeToolsLogic.mergeSpeedGunSummaries(importedTools.speedGunSummaries),
                        baseRunningSummaries = PracticeToolsLogic.mergeBaseRunningSummaries(importedTools.baseRunningSummaries)
                    )
                    val okTools = practiceToolsStore.replaceFromBackup(sanitizedTools)
                    if (!okTools) {
                        val rollbackFailures = restoreSnapshot(snapshot)
                        return@withLock failWithRollback("練習ツール記録の書き込みに失敗しました", rollbackFailures)
                    }
                }
            }

            if (includeDrillNotes) {
                val ok = practiceStore.replaceDrillNotesFromBackup(cleanDrillNotes)
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("練習ドリルノートの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeUmpire) {
                val ok = umpireStore.replaceFromBackup(
                    state = backup.umpireState,
                    histories = cleanUmpireHistories
                )
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("審判モードデータの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeAttendance) {
                val cleanAliases = backup.attendanceImportAliases
                    .distinctBy { it.teamId to it.normalizedSourceName }
                val ok = attendanceStore.replaceFromBackup(
                    records = cleanAttendanceRecords,
                    aliases = cleanAliases
                )
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("出欠データの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeDispatch) {
                val cleanSeasonVehicles = backup.seasonVehicles
                    .distinctBy { it.seasonId to it.vehicleId }
                val ok = dispatchStore.replaceFromBackup(
                    vehicles = cleanTeamVehicles,
                    seasonVehicles = cleanSeasonVehicles,
                    dispatchPlans = cleanDispatchPlans
                )
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("配車データの書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeSettings) {
                val ok = settingsStore.replaceFromBackup(backup.appSettings)
                if (!ok) {
                    val rollbackFailures = restoreSnapshot(snapshot)
                    return@withLock failWithRollback("アプリ設定の書き込みに失敗しました", rollbackFailures)
                }
            }

            if (includeRoster) {
                teamStore.ensureMyTeam()
                teamStore.ensureDefaultSeasonForMyTeam()
            }

            onBeforeFinalize?.invoke()
            true
        } catch (e: Exception) {
            handleImportFailure(snapshot, e)
        }
        }
    }

    private suspend fun handleImportFailure(snapshot: FullStoreSnapshot, e: Exception): Boolean {
        val rollbackFailures = restoreSnapshot(snapshot)
        if (e is kotlinx.coroutines.CancellationException) {
            throw e
        }
        val reason = e.message ?: "バックアップ復元に失敗しました"
        lastImportError = if (rollbackFailures.isEmpty()) {
            reason
        } else {
            "$reason（ロールバック失敗: ${rollbackFailures.joinToString(", ")}）"
        }
        return false
    }

    private fun <T> dedupeLegacyByNonZeroId(items: List<T>, idSelector: (T) -> Long): List<T> {
        val seenIds = mutableSetOf<Long>()
        return items.filter { item ->
            val id = idSelector(item)
            if (id == 0L) true else seenIds.add(id)
        }
    }
}
