package com.example.baseballscoresheet.ui.score

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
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
    val validFielder = errorFielder.takeIf {
        it in PlayClassification.validFielderRange(
            isTeeBall = state.game?.isTeeBall == true,
            isTossBall = state.game?.isTossBall == true
        )
    } ?: 2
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

internal data class ScoreUndoEntry(
    val record: PitchRecord,
    val previousRecord: PitchRecord? = null,
    val companionRecord: PitchRecord? = null,
    val lineupsBefore: List<com.example.baseballscoresheet.data.GameLineup>? = null,
    val lineupsAfter: List<com.example.baseballscoresheet.data.GameLineup>? = null,
    val addedSubstitutions: List<com.example.baseballscoresheet.data.GameSubstitution> = emptyList(),
    val normalizedBefore: List<PitchRecord> = emptyList(),
    val normalizedAfter: List<PitchRecord> = emptyList(),
    val retroactiveSnapshot: RetroactiveSnapshot? = null,
    val retroactiveAfterSnapshot: RetroactiveSnapshot? = null
)

internal data class RetroactiveExecutionOutcome(
    val result: RetroactiveApplyResult,
    val marker: PitchRecord?,
    val afterSnapshot: RetroactiveSnapshot?
)

internal suspend fun executeRetroactiveSubstitutionWithAfterSnapshot(
    repository: DataRepository,
    request: RetroactiveSubstitutionRequest
): RetroactiveExecutionOutcome {
    val result = executeRetroactiveSubstitution(repository, request)
    val marker = result.updatedRecords.lastOrNull() ?: result.snapshot.pitchRecordsBefore.lastOrNull()
    val afterSnapshot = if (result.affectedRecordIds.isNotEmpty() && marker != null) {
        RetroactiveSnapshot(
            gameId = request.gameId,
            pitchRecordsBefore = result.updatedRecords,
            substitutionsBefore = result.updatedSubstitutions,
            lineupsBefore = repository.lineups.value.filter { it.gameId == request.gameId }
        )
    } else {
        null
    }
    return RetroactiveExecutionOutcome(
        result = result,
        marker = marker,
        afterSnapshot = afterSnapshot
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
        ?: return lineups
    if (oldPlayerId == newPlayerId) return lineups
    if (oldLineup.battingOrder <= 0 && oldLineup.position != position) return lineups
    val newLineup = lineups.firstOrNull { it.teamId == teamId && it.playerId == newPlayerId }
    val oldPos = oldLineup.position.ifBlank { position }
    return if (newLineup != null && newLineup.battingOrder > 0) {
        val newPos = newLineup.position
        lineups.map { l ->
            when {
                l.teamId == teamId && l.playerId == oldPlayerId -> l.copy(position = newPos)
                l.teamId == teamId && l.playerId == newPlayerId -> l.copy(position = oldPos)
                else -> l
            }
        }
    } else {
        val updated = lineups.map { l ->
            when {
                l.teamId == teamId && l.playerId == oldPlayerId ->
                    l.copy(battingOrder = 0, position = "控え")
                l.teamId == teamId && l.playerId == newPlayerId ->
                    l.copy(battingOrder = oldLineup.battingOrder, position = oldPos)
                else -> l
            }
        }
        if (newLineup == null) {
            updated + com.example.baseballscoresheet.data.GameLineup(
                gameId = oldLineup.gameId,
                playerId = newPlayerId,
                teamId = teamId,
                battingOrder = oldLineup.battingOrder,
                position = oldPos,
                isStarter = false
            )
        } else {
            updated
        }
    }
}

internal fun applyRetroactiveSubstitutionOutcome(
    outcome: RetroactiveExecutionOutcome,
    currentUndoStack: List<ScoreUndoEntry>,
    maxUndoSteps: Int
): List<ScoreUndoEntry>? {
    val marker = outcome.marker ?: return null
    val afterSnapshot = outcome.afterSnapshot ?: return null
    if (outcome.result.affectedRecordIds.isEmpty()) return null
    return (currentUndoStack + ScoreUndoEntry(
        record = marker,
        retroactiveSnapshot = outcome.result.snapshot,
        retroactiveAfterSnapshot = afterSnapshot
    )).takeLast(maxUndoSteps)
}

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
        val game = repository.games.value.find { it.id == snapshot.gameId }
        if (game != null) {
            repository.insertTeamLineups(
                gameId = game.id,
                teamId = game.visitorTeamId,
                teamLineups = snapshot.lineupsBefore.filter { it.teamId == game.visitorTeamId }
            )
            repository.insertTeamLineups(
                gameId = game.id,
                teamId = game.homeTeamId,
                teamLineups = snapshot.lineupsBefore.filter { it.teamId == game.homeTeamId }
            )
        } else {
            repository.insertLineups(snapshot.lineupsBefore)
        }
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
