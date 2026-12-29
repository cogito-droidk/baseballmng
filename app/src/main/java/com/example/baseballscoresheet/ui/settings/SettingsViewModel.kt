package com.example.baseballscoresheet.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.AppThemeColor
import com.example.baseballscoresheet.data.BackupCategory
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.ThemeMode
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class BackupDataSummary(
    val teamCount: Int = 0,
    val playerCount: Int = 0,
    val coachCount: Int = 0,
    val practicePlanCount: Int = 0,
    val drillNoteCount: Int = 0,
    val gameCount: Int = 0,
    val lineupPlanCount: Int = 0,
    val attendanceRecordCount: Int = 0,
    val vehicleCount: Int = 0,
    val dispatchPlanCount: Int = 0
)

class SettingsViewModel(private val repository: DataRepository) : ViewModel() {

    private val masterUpdateMutex = Mutex()

    val appSettings: StateFlow<AppSettings> = repository.appSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val currentSummary: StateFlow<BackupDataSummary> = combine(
        combine(repository.teams, repository.players, repository.coaches) { t, p, c ->
            Triple(t.size, p.size, c.size)
        },
        combine(
            repository.practicePlans,
            repository.drillNotes,
            repository.games,
            repository.lineupPlans,
            repository.attendanceRecords
        ) { pp, dn, g, lp, ar ->
            listOf(pp.size, dn.size, g.size, lp.size, ar.size)
        },
        combine(repository.vehicles, repository.dispatchPlans) { v, dp ->
            v.size to dp.size
        }
    ) { teamPart, otherPart, dispatchPart ->
        BackupDataSummary(
            teamCount = teamPart.first,
            playerCount = teamPart.second,
            coachCount = teamPart.third,
            practicePlanCount = otherPart[0],
            drillNoteCount = otherPart[1],
            gameCount = otherPart[2],
            lineupPlanCount = otherPart[3],
            attendanceRecordCount = otherPart[4],
            vehicleCount = dispatchPart.first,
            dispatchPlanCount = dispatchPart.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackupDataSummary())

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(mode)
        }
    }

    fun updateThemeColor(color: AppThemeColor) {
        viewModelScope.launch {
            repository.updateThemeColor(color)
        }
    }

    fun updateUseRefinedUi(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUseRefinedUi(enabled)
        }
    }

    fun updateAutoCheckAppUpdate(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoCheckAppUpdate(enabled)
        }
    }

    fun updateDefaultSheetInnings(innings: Int) {
        viewModelScope.launch {
            repository.updateDefaultSheetInnings(innings)
        }
    }

    fun updateScoreInputMode(mode: com.example.baseballscoresheet.data.ScoreInputMode) {
        viewModelScope.launch {
            repository.updateScoreInputMode(mode)
        }
    }

    fun updateScorebookSymbols(symbols: ScorebookSymbols) {
        viewModelScope.launch {
            repository.updateScorebookSymbols(symbols)
        }
    }

    fun resetScorebookSymbols() {
        viewModelScope.launch {
            repository.resetScorebookSymbols()
        }
    }

    fun addSavedLocation(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val updated = (repository.appSettings.value.savedLocations + trimmed).distinct()
                repository.updateSavedLocations(updated)
            }
        }
    }

    fun renameSavedLocation(oldName: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed == oldName) return
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val updated = repository.appSettings.value.savedLocations
                    .map { if (it == oldName) trimmed else it }
                    .distinct()
                repository.updateSavedLocations(updated)
            }
        }
    }

    fun removeSavedLocation(name: String) {
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val updated = repository.appSettings.value.savedLocations.filterNot { it == name }
                repository.updateSavedLocations(updated)
            }
        }
    }

    fun addSavedTournament(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val updated = (repository.appSettings.value.savedTournaments + trimmed).distinct()
                repository.updateSavedTournaments(updated)
            }
        }
    }

    fun renameSavedTournament(oldName: String, newName: String) {
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val current = repository.appSettings.value
                val updated = TournamentRuleLogic.renameTournament(current, oldName, newName)
                if (updated != current) {
                    repository.saveTournamentMaster(updated.savedTournaments, updated.tournamentRules)
                }
            }
        }
    }

    fun removeSavedTournament(name: String) {
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val current = repository.appSettings.value
                val updated = TournamentRuleLogic.removeTournament(current, name)
                if (updated != current) {
                    repository.saveTournamentMaster(updated.savedTournaments, updated.tournamentRules)
                }
            }
        }
    }

    fun saveTournamentRule(rule: TournamentRuleConfig, oldTournamentName: String? = null) {
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val current = repository.appSettings.value
                val updated = TournamentRuleLogic.upsertTournamentRule(current, rule, oldTournamentName)
                if (updated != current) {
                    repository.saveTournamentMaster(updated.savedTournaments, updated.tournamentRules)
                }
            }
        }
    }

    fun clearTournamentRule(tournamentName: String) {
        viewModelScope.launch {
            masterUpdateMutex.withLock {
                val current = repository.appSettings.value
                val updated = TournamentRuleLogic.clearTournamentRule(current, tournamentName)
                if (updated != current) {
                    repository.updateTournamentRules(updated.tournamentRules)
                }
            }
        }
    }

    suspend fun exportAllData(): String {
        return repository.exportAllData()
    }

    suspend fun exportSelectedData(categories: Set<BackupCategory>): String {
        return repository.exportSelectedData(categories)
    }

    fun parseBackupData(jsonString: String): AppBackupData? {
        return repository.parseBackupData(jsonString)
    }

    suspend fun importAllData(backup: AppBackupData): Boolean {
        return repository.importAllData(backup)
    }

    suspend fun importSelectedData(backup: AppBackupData, categories: Set<BackupCategory>): Boolean {
        return repository.importSelectedData(backup, categories)
    }

    class Factory(private val repository: DataRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository) as T
        }
    }
}
