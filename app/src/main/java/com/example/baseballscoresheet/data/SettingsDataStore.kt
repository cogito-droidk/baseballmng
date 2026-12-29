package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.detail.ScorebookConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class SettingsDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val appSettingsFile = store.file("app_settings.json")

    private val _appSettings = MutableStateFlow(AppSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    fun loadAll() {
        val loaded = store.readObject<AppSettings>(appSettingsFile) ?: AppSettings()
        _appSettings.value = loaded
        ScorebookConfig.apply(loaded)
    }

    suspend fun updateThemeMode(mode: ThemeMode) = updateAndSave { it.copy(themeMode = mode) }

    suspend fun updateThemeColor(color: AppThemeColor) = updateAndSave { it.copy(themeColor = color) }

    suspend fun updateUseRefinedUi(enabled: Boolean) = updateAndSave { it.copy(useRefinedUi = enabled) }

    suspend fun updateAutoCheckAppUpdate(enabled: Boolean) = updateAndSave {
        it.copy(autoCheckAppUpdate = enabled)
    }

    suspend fun updateAutoBackupSettings(
        enabled: Boolean,
        treeUri: String,
        folderLabel: String
    ) = updateAndSave {
        it.copy(
            autoBackupEnabled = enabled,
            autoBackupTreeUri = treeUri.trim(),
            autoBackupFolderLabel = folderLabel.trim(),
            autoBackupLastError = if (!enabled) "" else it.autoBackupLastError
        )
    }

    suspend fun dismissAutoBackupPrompt() = updateAndSave {
        it.copy(autoBackupPromptDismissed = true)
    }

    suspend fun recordAutoBackupResult(
        lastSyncedAt: Long? = null,
        lastError: String = ""
    ) = updateAndSave {
        it.copy(
            autoBackupLastSyncedAt = lastSyncedAt ?: it.autoBackupLastSyncedAt,
            autoBackupLastError = lastError
        )
    }

    suspend fun updateUmpireVoiceSettings(
        voiceName: String,
        style: UmpireVoiceStyle
    ) = updateAndSave {
        it.copy(
            umpireVoiceName = voiceName.trim(),
            umpireVoiceStyle = style
        )
    }

    suspend fun updateDefaultStatsPeriod(
        periodKey: String,
        customStart: String,
        customEnd: String
    ) = updateAndSave {
        it.copy(
            defaultStatsPeriod = periodKey,
            defaultStatsCustomStart = customStart.trim(),
            defaultStatsCustomEnd = customEnd.trim()
        )
    }

    suspend fun updateCustomStatsMetrics(metrics: List<CustomStatsMetric>) =
        updateAndSave { it.copy(customStatsMetrics = metrics.take(CustomMetricEvaluator.MAX_CUSTOM_METRICS)) }

    suspend fun updateStatsDisplaySettings(
        hiddenSummaryKeys: List<String>,
        hiddenBattingKeys: List<String>,
        hiddenPitchingKeys: List<String>
    ) = updateAndSave {
        it.copy(
            statsHiddenSummaryKeys = hiddenSummaryKeys.distinct(),
            statsHiddenBattingKeys = hiddenBattingKeys.distinct(),
            statsHiddenPitchingKeys = hiddenPitchingKeys.distinct()
        )
    }

    suspend fun updateStatsQualificationFactors(
        paFactor: Double,
        inningsFactor: Double
    ) = updateAndSave {
        it.copy(
            statsQualifiedPaFactor = AppSettings.clampQualificationFactor(paFactor),
            statsQualifiedInningsFactor = AppSettings.clampQualificationFactor(inningsFactor)
        )
    }

    suspend fun updatePracticeAnalyticsExclusions(
        excludedMenus: List<String>,
        excludedCategories: List<String>
    ) = updateAndSave {
        it.copy(
            practiceAnalyticsExcludedMenus = excludedMenus.map { s -> s.trim() }.filter { s -> s.isNotBlank() }.distinct(),
            practiceAnalyticsExcludedCategories = excludedCategories.map { s -> s.trim() }.filter { s -> s.isNotBlank() }.distinct()
        )
    }

    suspend fun updateSavedLocations(locations: List<String>) = updateAndSave {
        val normalized = locations.map { s -> s.trim() }.filter { s -> s.isNotBlank() }.distinct()
        it.copy(savedLocations = normalized)
    }

    suspend fun updateSavedTournaments(tournaments: List<String>) = updateAndSave {
        val normalized = tournaments.map { s -> s.trim() }.filter { s -> s.isNotBlank() }.distinct()
        it.copy(savedTournaments = normalized)
    }

    suspend fun updateCustomTeamQuestTargets(targets: Map<String, Int>) = updateAndSave {
        val sanitized = targets
            .mapKeys { (k, _) -> k.trim() }
            .filter { (k, v) -> k.isNotEmpty() && v > 0 }
        it.copy(customTeamQuestTargets = sanitized)
    }

    suspend fun updateTournamentRules(rules: List<TournamentRuleConfig>) = updateAndSave {
        val normalized = rules
            .map { r -> TournamentRuleLogic.sanitize(r) }
            .filter { r -> r.tournamentName.isNotEmpty() }
            .distinctBy { r -> r.tournamentName }
        it.copy(tournamentRules = normalized)
    }

    suspend fun saveTournamentMaster(
        tournaments: List<String>,
        rules: List<TournamentRuleConfig>
    ) = updateAndSave {
        val normalizedTournaments = tournaments
            .map { s -> s.trim() }
            .filter { s -> s.isNotBlank() }
            .distinct()
        val normalizedRules = rules
            .map { r -> TournamentRuleLogic.sanitize(r) }
            .filter { r -> r.tournamentName.isNotEmpty() }
            .distinctBy { r -> r.tournamentName }
        it.copy(
            savedTournaments = normalizedTournaments,
            tournamentRules = normalizedRules
        )
    }

    suspend fun updateDefaultSheetInnings(innings: Int) = updateAndSave(applyScorebookConfig = true) {
        it.copy(defaultSheetInnings = innings.coerceIn(1, 15))
    }

    suspend fun updateScoreInputMode(mode: ScoreInputMode) = updateAndSave {
        it.copy(scoreInputMode = mode)
    }

    suspend fun updateScoreAssistSettings(
        vibrationEnabled: Boolean,
        volumeKeyEnabled: Boolean
    ) = updateAndSave {
        it.copy(
            scoreVibrationEnabled = vibrationEnabled,
            scoreVolumeKeyEnabled = volumeKeyEnabled
        )
    }

    suspend fun updateScorebookSymbols(symbols: ScorebookSymbols) = updateAndSave(applyScorebookConfig = true) {
        it.copy(scorebookSymbols = symbols)
    }

    suspend fun resetScorebookSymbols() = updateAndSave(applyScorebookConfig = true) {
        it.copy(scorebookSymbols = ScorebookSymbols())
    }

    suspend fun replaceFromBackup(settings: AppSettings): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _appSettings.value
            val merged = settings.copy(
                autoBackupEnabled = current.autoBackupEnabled,
                autoBackupTreeUri = current.autoBackupTreeUri,
                autoBackupFolderLabel = current.autoBackupFolderLabel,
                autoBackupLastSyncedAt = current.autoBackupLastSyncedAt,
                autoBackupLastError = current.autoBackupLastError,
                autoBackupPromptDismissed = current.autoBackupPromptDismissed
            )
            val ok = store.writeObject(appSettingsFile, merged)
            if (ok) {
                _appSettings.value = merged
                ScorebookConfig.apply(merged)
            }
            ok
        }
    }

    private suspend fun updateAndSave(
        applyScorebookConfig: Boolean = false,
        transform: (AppSettings) -> AppSettings
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = transform(_appSettings.value)
            _appSettings.value = updated
            store.writeObject(appSettingsFile, updated)
            if (applyScorebookConfig) {
                ScorebookConfig.apply(updated)
            }
        }
    }
}
