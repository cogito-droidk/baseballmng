package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(data: AppBackupData): String = json.encodeToString(data)

    fun decode(jsonString: String): AppBackupData? {
        return try {
            val trimmed = jsonString.removePrefix("\uFEFF").trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
            val parsed = json.decodeFromString<AppBackupData>(trimmed)
            if (parsed.formatVersion !in 1..AppBackupData.CURRENT_FORMAT_VERSION) return null
            parsed
        } catch (e: Exception) {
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
    private val ioDispatcher: CoroutineDispatcher
) {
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
        lineups = gameStore.lineups.value,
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
        appSettings = settingsStore.appSettings.value
    )

    private suspend fun restoreSnapshot(snapshot: FullStoreSnapshot) {
        runCatching {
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
        runCatching {
            gameStore.replaceGamesFromBackup(
                games = snapshot.games,
                pitchRecords = snapshot.pitchRecords,
                substitutions = snapshot.substitutions,
                presets = snapshot.presets
            )
        }
        runCatching { gameStore.replaceLineupPlansFromBackup(snapshot.lineupPlans) }
        runCatching { gameStore.replaceLineupsFromBackup(snapshot.lineups) }
        runCatching {
            practiceStore.replacePracticeFromBackup(
                practicePlans = snapshot.practicePlans,
                practicePresets = snapshot.practicePresets,
                rotationStationTemplates = snapshot.rotationStationTemplates
            )
        }
        runCatching { practiceStore.replaceDrillNotesFromBackup(snapshot.drillNotes) }
        runCatching {
            umpireStore.replaceFromBackup(
                state = snapshot.umpireState,
                histories = snapshot.umpireHistories
            )
        }
        runCatching {
            attendanceStore.replaceFromBackup(
                records = snapshot.attendanceRecords,
                aliases = snapshot.attendanceImportAliases
            )
        }
        runCatching {
            dispatchStore.replaceFromBackup(
                vehicles = snapshot.vehicles,
                seasonVehicles = snapshot.seasonVehicles,
                dispatchPlans = snapshot.dispatchPlans
            )
        }
        runCatching { settingsStore.replaceFromBackup(snapshot.appSettings) }
    }

    suspend fun exportSelectedData(categories: Set<BackupCategory>): String = withContext(ioDispatcher) {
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

        val exportedLineups = when {
            includeGames && includeLineupPlans -> gameStore.lineups.value
            includeGames -> {
                val gameIds = gameStore.games.value.map { it.id }.toSet()
                gameStore.lineups.value.filter { it.gameId in gameIds }
            }
            includeLineupPlans -> {
                val planIds = gameStore.lineupPlans.value.map { it.id }.toSet()
                gameStore.lineups.value.filter { it.gameId in planIds }
            }
            else -> emptyList()
        }

        val backup = AppBackupData(
            formatVersion = AppBackupData.CURRENT_FORMAT_VERSION,
            exportedAt = System.currentTimeMillis(),
            includedCategories = if (includeAll) null else categories.map { it.name }.sorted(),
            appSettings = if (includeSettings) settingsStore.appSettings.value else AppSettings(),
            teams = if (includeRoster) teamStore.teams.value else emptyList(),
            players = if (includeRoster) teamStore.players.value else emptyList(),
            coaches = if (includeRoster) teamStore.coaches.value else emptyList(),
            games = if (includeGames) gameStore.games.value else emptyList(),
            lineups = exportedLineups,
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
            dispatchPlans = if (includeDispatch) dispatchStore.dispatchPlans.value else emptyList()
        )
        BackupCodec.encode(backup)
    }

    suspend fun importAllData(
        backup: AppBackupData,
        onBeforeFinalize: (() -> Unit)? = null
    ): Boolean = withContext(ioDispatcher) {
        if (backup.formatVersion !in 1..AppBackupData.CURRENT_FORMAT_VERSION) {
            return@withContext false
        }
        val snapshot = captureSnapshot()
        try {
            val cats = backup.resolvedCategories()
            val includeRoster = BackupCategory.TEAM_ROSTER in cats
            val includeAttendance = BackupCategory.ATTENDANCE in cats
            val includeDispatch = BackupCategory.DISPATCH in cats
            val includePractice = BackupCategory.PRACTICE in cats
            val includeDrillNotes = BackupCategory.DRILL_NOTES in cats
            val includeLineupPlans = BackupCategory.LINEUP_PLANS in cats
            val includeGames = BackupCategory.GAMES_AND_STATS in cats
            val includeUmpire = BackupCategory.UMPIRE in cats
            val includeSettings = BackupCategory.SETTINGS in cats

            val existingGameIds = gameStore.games.value.map { it.id }.toSet()
            val existingPlanIds = gameStore.lineupPlans.value.map { it.id }.toSet()

            if (includeRoster) {
                teamStore.replaceRosterFromBackup(
                    teams = backup.teams,
                    players = backup.players,
                    coaches = backup.coaches,
                    teamSeasons = backup.teamSeasons,
                    seasonPlayers = backup.seasonPlayers,
                    seasonCoaches = backup.seasonCoaches,
                    teamDivisions = backup.teamDivisions
                )
            }

            if (includeGames) {
                gameStore.replaceGamesFromBackup(
                    games = backup.games,
                    pitchRecords = backup.pitchRecords,
                    substitutions = backup.substitutions,
                    presets = backup.presets
                )
            }

            if (includeLineupPlans) {
                gameStore.replaceLineupPlansFromBackup(backup.lineupPlans)
            }

            if (includeGames || includeLineupPlans) {
                val mergedLineups = when {
                    includeGames && includeLineupPlans -> backup.lineups
                    includeGames -> {
                        val backupGameIds = backup.games.map { it.id }.toSet()
                        val importedGameLineups = backup.lineups.filter { it.gameId in backupGameIds }
                        val preservedPlanLineups = gameStore.lineups.value.filter {
                            it.gameId in existingPlanIds && it.gameId !in backupGameIds
                        }
                        preservedPlanLineups + importedGameLineups
                    }
                    else -> {
                        val backupPlanIds = backup.lineupPlans.map { it.id }.toSet()
                        val importedPlanLineups = backup.lineups.filter { it.gameId in backupPlanIds }
                        val preservedGameLineups = gameStore.lineups.value.filter {
                            it.gameId in existingGameIds && it.gameId !in backupPlanIds
                        }
                        preservedGameLineups + importedPlanLineups
                    }
                }
                gameStore.replaceLineupsFromBackup(mergedLineups)
            }

            if (includePractice) {
                practiceStore.replacePracticeFromBackup(
                    practicePlans = backup.practicePlans,
                    practicePresets = backup.practicePresets,
                    rotationStationTemplates = backup.rotationStationTemplates
                )
            }

            if (includeDrillNotes) {
                practiceStore.replaceDrillNotesFromBackup(backup.drillNotes)
            }

            if (includeUmpire) {
                umpireStore.replaceFromBackup(
                    state = backup.umpireState,
                    histories = backup.umpireHistories
                )
            }

            if (includeAttendance) {
                attendanceStore.replaceFromBackup(
                    records = backup.attendanceRecords,
                    aliases = backup.attendanceImportAliases
                )
            }

            if (includeDispatch) {
                dispatchStore.replaceFromBackup(
                    vehicles = backup.teamVehicles,
                    seasonVehicles = backup.seasonVehicles,
                    dispatchPlans = backup.dispatchPlans
                )
            }

            if (includeSettings) {
                settingsStore.replaceFromBackup(backup.appSettings)
            }

            onBeforeFinalize?.invoke()

            if (includeRoster) {
                teamStore.ensureMyTeam()
                teamStore.ensureDefaultSeasonForMyTeam()
            }
            true
        } catch (_: Exception) {
            restoreSnapshot(snapshot)
            false
        }
    }
}
