package com.example.baseballscoresheet.testutil

import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DrillNote
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.data.PracticePreset
import com.example.baseballscoresheet.data.RotationStationTemplate
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * JVM ユニットテスト用の共通インメモリ [DataRepository] 実装。
 * 必要に応じてサブクラスで特定メソッドのみオーバーライドして利用する。
 */
open class TestFakeDataRepository(
    initialTeams: List<Team> = emptyList(),
    initialPlayers: List<Player> = emptyList(),
    initialGames: List<Game> = emptyList(),
    initialLineups: List<GameLineup> = emptyList(),
    initialRecords: List<PitchRecord> = emptyList(),
    initialSubstitutions: List<GameSubstitution> = emptyList(),
    initialAppSettings: AppSettings = AppSettings()
) : DataRepository {
    protected val _teams = MutableStateFlow(initialTeams)
    protected val _players = MutableStateFlow(initialPlayers)
    protected val _games = MutableStateFlow(initialGames)
    protected val _lineups = MutableStateFlow(initialLineups)
    protected val _pitchRecords = MutableStateFlow(initialRecords)
    protected val _substitutions = MutableStateFlow(initialSubstitutions)
    protected val _lineupPlans = MutableStateFlow<List<LineupPlan>>(emptyList())
    protected val _presets = MutableStateFlow<List<GamePreset>>(emptyList())
    protected val _coaches = MutableStateFlow<List<Coach>>(emptyList())
    protected val _practicePlans = MutableStateFlow<List<PracticePlan>>(emptyList())
    protected val _practicePresets = MutableStateFlow<List<PracticePreset>>(emptyList())
    protected val _rotationStationTemplates = MutableStateFlow<List<RotationStationTemplate>>(emptyList())
    protected val _drillNotes = MutableStateFlow<List<DrillNote>>(emptyList())
    protected val _umpireState = MutableStateFlow<UmpireSavedState?>(null)
    protected val _umpireHistories = MutableStateFlow<List<UmpireGameHistory>>(emptyList())
    protected val _appSettings = MutableStateFlow(initialAppSettings)

    override val teams: StateFlow<List<Team>> = _teams
    override val players: StateFlow<List<Player>> = _players
    override val games: StateFlow<List<Game>> = _games
    override val lineups: StateFlow<List<GameLineup>> = _lineups
    override val pitchRecords: StateFlow<List<PitchRecord>> = _pitchRecords
    override val substitutions: StateFlow<List<GameSubstitution>> = _substitutions
    override val lineupPlans: StateFlow<List<LineupPlan>> = _lineupPlans
    override val presets: StateFlow<List<GamePreset>> = _presets
    override val coaches: StateFlow<List<Coach>> = _coaches
    override val practicePlans: StateFlow<List<PracticePlan>> = _practicePlans
    override val practicePresets: StateFlow<List<PracticePreset>> = _practicePresets
    override val rotationStationTemplates: StateFlow<List<RotationStationTemplate>> = _rotationStationTemplates
    override val drillNotes: StateFlow<List<DrillNote>> = _drillNotes
    override val umpireState: StateFlow<UmpireSavedState?> = _umpireState
    override val umpireHistories: StateFlow<List<UmpireGameHistory>> = _umpireHistories
    override val appSettings: StateFlow<AppSettings> = _appSettings

    override suspend fun insertPitchRecord(record: PitchRecord) {
        _pitchRecords.value = _pitchRecords.value.filterNot { it.id == record.id } + record
    }

    override suspend fun deleteLastPitchRecord(gameId: Long) {
        val last = _pitchRecords.value.filter { it.gameId == gameId }.maxByOrNull { it.id } ?: return
        _pitchRecords.value = _pitchRecords.value.filterNot { it.id == last.id }
    }

    override suspend fun deletePitchRecord(recordId: Long) {
        _pitchRecords.value = _pitchRecords.value.filterNot { it.id == recordId }
    }

    override suspend fun clearPitchRecordsForGame(gameId: Long) {
        _pitchRecords.value = _pitchRecords.value.filterNot { it.gameId == gameId }
    }

    override suspend fun insertTeam(team: Team) {}
    override suspend fun deleteTeam(teamId: Long) {}

    override suspend fun insertPlayer(player: Player) {
        _players.value = _players.value.filterNot { it.id == player.id } + player
    }

    override suspend fun deletePlayer(playerId: Long) {}

    override suspend fun insertGame(game: Game) {
        _games.value = _games.value.filterNot { it.id == game.id } + game
    }

    override suspend fun deleteGame(gameId: Long) {}

    override suspend fun insertLineups(lineups: List<GameLineup>) {
        _lineups.value = lineups
    }

    override suspend fun insertTeamLineups(gameId: Long, teamId: Long, teamLineups: List<GameLineup>) {
        _lineups.value = _lineups.value.filterNot { it.gameId == gameId && it.teamId == teamId } + teamLineups
    }

    override suspend fun insertSubstitution(substitution: GameSubstitution) {
        _substitutions.value = _substitutions.value.filterNot { it.id == substitution.id } + substitution
    }

    override suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) {
        val ids = substitutions.map { it.id }.toSet()
        _substitutions.value = _substitutions.value.filterNot { it.id in ids } + substitutions
    }

    override suspend fun deleteSubstitutions(substitutionIds: List<Long>) {
        val ids = substitutionIds.toSet()
        _substitutions.value = _substitutions.value.filterNot { it.id in ids }
    }

    override suspend fun insertLineupPlan(plan: LineupPlan) {}
    override suspend fun deleteLineupPlan(planId: Long) {}
    override suspend fun setMyTeam(teamId: Long) {}
    override fun exportGameData(gameId: Long): String? = null
    override suspend fun importGameData(jsonString: String): Boolean = false
    override suspend fun insertPreset(preset: GamePreset) {}
    override suspend fun deletePreset(presetId: Long) {}
    override suspend fun insertCoach(coach: Coach) {}
    override suspend fun deleteCoach(coachId: Long) {}
    override suspend fun insertPracticePlan(plan: PracticePlan) {}
    override suspend fun deletePracticePlan(planId: Long) {}
    override suspend fun insertPracticePreset(preset: PracticePreset) {}
    override suspend fun deletePracticePreset(presetId: Long) {}
    override suspend fun resetPracticePresetsToDefault() {}
    override suspend fun insertRotationStationTemplate(template: RotationStationTemplate) {}
    override suspend fun deleteRotationStationTemplate(templateId: Long) {}
    override suspend fun resetRotationStationTemplatesToDefault() {}
    override suspend fun insertDrillNote(note: DrillNote): Boolean = true
    override suspend fun deleteDrillNote(noteId: Long) {}
    override suspend fun toggleDrillFavorite(noteId: Long) {}
    override suspend fun saveUmpireState(state: UmpireSavedState) {}
    override suspend fun clearUmpireState() {}
    override suspend fun getUmpireState(): UmpireSavedState? = null
    override suspend fun insertUmpireHistory(history: UmpireGameHistory) {}
    override suspend fun deleteUmpireHistory(historyId: Long) {}
    override suspend fun updateThemeMode(mode: ThemeMode) {}
    override suspend fun updateDefaultSheetInnings(innings: Int) {}
    override suspend fun updateScorebookSymbols(symbols: ScorebookSymbols) {}
    override suspend fun resetScorebookSymbols() {}
    override suspend fun exportAllData(): String = "{}"
    override fun parseBackupData(jsonString: String): AppBackupData? = null
    override suspend fun importAllData(backup: AppBackupData): Boolean = false
}
