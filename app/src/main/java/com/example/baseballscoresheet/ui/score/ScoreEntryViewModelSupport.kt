package com.example.baseballscoresheet.ui.score

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.TournamentRuleConfig

internal fun buildFoulFlyDropErrorRecord(
    id: Long,
    gameId: Long,
    state: ScoreEntryUiState,
    errorFielder: Int,
    statusBits: String,
    memo: String
): PitchRecord {
    val live = state.liveState
    val validFielder = errorFielder.takeIf { it in 1..9 } ?: 2
    return PitchRecord(
        id = id,
        gameId = gameId,
        inning = live.inning,
        isTop = live.isTop,
        batterId = state.currentBatter?.id ?: -1L,
        pitcherId = state.currentPitcher?.id ?: -1L,
        pitchNumberInAtBat = live.currentAtBatPitchCount + 1,
        pitchResult = "ファウル",
        playResultType = "エラー",
        playResultDetail = "ファウル落球エラー",
        fielderInvolved = validFielder,
        outsBefore = live.outs,
        rbi = 0,
        runsScored = 0,
        runnerStatusBefore = statusBits,
        runnerStatusAfter = statusBits,
        eventType = PitchRecord.EVENT_RUNNER,
        battingOrder = state.currentBattingOrderNumber,
        runnerMovements = emptyList(),
        isPitchCounted = true,
        errorFielder = validFielder,
        isEarnedRun = false,
        memo = memo.trim()
    )
}

internal suspend fun executeRetroactiveSubstitution(
    repository: DataRepository,
    request: RetroactiveSubstitutionRequest
): RetroactiveApplyResult {
    val result = RetroactiveSubstitutionEngine.applySubstitution(
        request = request,
        allPitchRecords = repository.pitchRecords.value,
        allSubstitutions = repository.substitutions.value,
        allLineups = repository.lineups.value
    )
    if (result.affectedRecordIds.isNotEmpty()) {
        repository.replaceGamePitchAndSubs(
            gameId = request.gameId,
            pitchRecords = result.updatedRecords,
            substitutions = result.updatedSubstitutions
        )
        // 次の公式交代に衝突せず、かつ最新の守備プレーまで及んでいる場合のみ現在ラインナップを追従させる
        if (result.reachesLatestDefensePlay && result.insertedSubstitution != null) {
            val posName = result.insertedSubstitution.newPosition
            val updatedLineups = swapLineupPositionIfPresent(
                lineups = result.snapshot.lineupsBefore,
                teamId = request.defenseTeamId,
                oldPlayerId = request.oldPlayerId,
                newPlayerId = request.newPlayerId,
                position = posName
            )
            if (updatedLineups != result.snapshot.lineupsBefore) {
                repository.insertLineups(updatedLineups)
            }
        }
    }
    return result
}

internal fun swapLineupPositionIfPresent(
    lineups: List<com.example.baseballscoresheet.data.GameLineup>,
    teamId: Long,
    oldPlayerId: Long,
    newPlayerId: Long,
    position: String
): List<com.example.baseballscoresheet.data.GameLineup> {
    val oldLineup = lineups.firstOrNull { it.teamId == teamId && it.playerId == oldPlayerId }
    val newLineup = lineups.firstOrNull { it.teamId == teamId && it.playerId == newPlayerId }
    if (oldLineup == null || newLineup == null || oldLineup.idEquals(newLineup)) return lineups
    val oldPos = oldLineup.position.ifBlank { position }
    val newPos = newLineup.position
    return lineups.map { l ->
        when {
            l.teamId == teamId && l.playerId == oldPlayerId -> l.copy(position = if (newPos == "控え" || newPos.isBlank()) "控え" else newPos)
            l.teamId == teamId && l.playerId == newPlayerId -> l.copy(position = oldPos)
            else -> l
        }
    }
}

private fun com.example.baseballscoresheet.data.GameLineup.idEquals(
    other: com.example.baseballscoresheet.data.GameLineup
): Boolean = gameId == other.gameId && teamId == other.teamId && playerId == other.playerId

internal suspend fun restoreRetroactiveSnapshot(
    repository: DataRepository,
    snapshot: RetroactiveSnapshot
) {
    repository.replaceGamePitchAndSubs(
        gameId = snapshot.gameId,
        pitchRecords = snapshot.pitchRecordsBefore,
        substitutions = snapshot.substitutionsBefore
    )
    if (snapshot.lineupsBefore.isNotEmpty()) {
        repository.insertLineups(snapshot.lineupsBefore)
    }
}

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
