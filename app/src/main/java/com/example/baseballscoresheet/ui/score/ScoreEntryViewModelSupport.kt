package com.example.baseballscoresheet.ui.score

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.TournamentRuleConfig

/**
 * 試合ローカルルール（規定イニング・制限時間・得点交代・打者一巡・球数制限）の更新を適用した Game を返す純粋ヘルパー。
 */
internal fun applyLocalRulesToGame(
    latestGame: Game,
    maxInnings: Int? = null,
    durationMinutes: Int? = null,
    changeRule5RunsEnabled: Boolean? = null,
    changeRuleRunsLimit: Int? = null,
    clearChangeRuleRunsLimit: Boolean = false,
    batterAroundChangeEnabled: Boolean? = null,
    pitchLimitWarning: Int? = null,
    pitchLimitMax: Int? = null,
    scheduledEndTime: String? = null
): Game {
    val nextDuration = durationMinutes ?: latestGame.durationMinutes
    val resolvedScheduledEndTime = when {
        scheduledEndTime != null -> scheduledEndTime
        durationMinutes != null && latestGame.startTime.isNotBlank() ->
            ScoreStatsUtils.calculateEndTime(latestGame.startTime, nextDuration)
                ?: latestGame.scheduledEndTime
        else -> latestGame.scheduledEndTime
    }
    val nextRunsLimit = when {
        clearChangeRuleRunsLimit -> null
        changeRuleRunsLimit != null -> changeRuleRunsLimit
            .takeIf { it > 0 }
            ?.coerceIn(1, TournamentRuleConfig.MAX_CHANGE_RULE_RUNS)
        changeRule5RunsEnabled != null -> if (changeRule5RunsEnabled) 5 else null
        else -> latestGame.effectiveChangeRuleRunsLimit
    }
    return latestGame.copy(
        maxInnings = maxInnings ?: latestGame.maxInnings,
        durationMinutes = nextDuration,
        changeRule5RunsEnabled = nextRunsLimit == 5,
        changeRuleRunsLimit = nextRunsLimit,
        batterAroundChangeEnabled = batterAroundChangeEnabled ?: latestGame.batterAroundChangeEnabled,
        pitchLimitWarning = pitchLimitWarning ?: latestGame.pitchLimitWarning,
        pitchLimitMax = pitchLimitMax ?: latestGame.pitchLimitMax,
        scheduledEndTime = resolvedScheduledEndTime
    )
}

enum class TieBreakerMode(
    val label: String,
    val memoLabel: String,
    val description: String
) {
    NO_OUT_FIRST_SECOND(
        label = "無死一・二塁（標準）",
        memoLabel = "無死一・二塁",
        description = "高校・中学・学童の標準タイブレーク。継続打順で直前の2打者を二塁・一塁に配置します。"
    ),
    ONE_OUT_BASES_LOADED(
        label = "一死満塁",
        memoLabel = "一死満塁",
        description = "学童・ローカルルール向け。継続打順で直前の3打者を三塁・二塁・一塁に配置し、1アウトにします。"
    )
}

class ScoreEntryViewModelFactory(
    private val repository: DataRepository,
    private val gameId: Long
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ScoreEntryViewModel::class.java)) {
            return ScoreEntryViewModel(repository, gameId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
