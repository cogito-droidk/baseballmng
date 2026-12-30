@file:Suppress("MatchingDeclarationName")
package com.example.baseballscoresheet.ui.score

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.detail.ScorebookConfig
import com.example.baseballscoresheet.ui.toPositionShort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


/**
 * フリック即確定用：四球または死球をフォース押し出し自動計算で即記録する
 */
internal fun ScoreEntryViewModel.recordQuickWalkOrHbpImpl(detail: String) {
    viewModelScope.launch {
        recordMutex.withLock {
            val live = currentSnapshot().liveState
            val hasR1 = live.runner1 != null
            val hasR2 = live.runner2 != null
            val hasR3 = live.runner3 != null
            val forcedRun = hasR1 && hasR2 && hasR3

            recordPlayResultUnlocked(
                PlayResultInput(
                    category = PlayCategory.WALK_OTHER,
                    detail = detail,
                    selectedFielders = emptyList(),
                    batterDest = 1,
                    runner1Dest = if (hasR1) 2 else null,
                    runner2Dest = if (hasR2) (if (hasR1) 3 else 2) else null,
                    runner3Dest = if (hasR3) (if (hasR1 && hasR2) 4 else 3) else null,
                    rbi = if (forcedRun) 1 else 0,
                    countAsPitch = detail != "申告敬遠"
                )
            )
        }
    }
}

/**
 * 少年野球クイック記録：申告敬遠（投球数0・フォース押し出し自動計算）
 */
internal fun ScoreEntryViewModel.recordQuickIntentionalWalkImpl() = recordQuickWalkOrHbp("申告敬遠")

/**
 * 少年野球クイック記録：エンタイトル二塁打（打者2塁＋全走者2ベース自動進塁）
 */
internal fun ScoreEntryViewModel.recordQuickGroundRuleDoubleImpl() {
    viewModelScope.launch {
        recordMutex.withLock {
            val live = currentSnapshot().liveState
            val hasR1 = live.runner1 != null
            val hasR2 = live.runner2 != null
            val hasR3 = live.runner3 != null
            val rbiCount = (if (hasR2) 1 else 0) + (if (hasR3) 1 else 0)

            recordPlayResultUnlocked(
                PlayResultInput(
                    category = PlayCategory.HIT,
                    detail = "エンタイトル二塁打",
                    selectedFielders = emptyList(),
                    batterDest = 2,
                    runner1Dest = if (hasR1) 3 else null,
                    runner2Dest = if (hasR2) 4 else null,
                    runner3Dest = if (hasR3) 4 else null,
                    rbi = rbiCount,
                    countAsPitch = true
                )
            )
        }
    }
}

/**
 * 少年野球クイック記録：インフィールドフライ（打者アウト・走者保持）
 */
internal fun ScoreEntryViewModel.recordQuickInfieldFlyImpl() {
    viewModelScope.launch {
        recordMutex.withLock {
            val live = currentSnapshot().liveState
            if (live.outs >= 2 || live.runner1 == null || live.runner2 == null) return@withLock
            recordPlayResultUnlocked(
                PlayResultInput(
                    category = PlayCategory.OUT,
                    detail = "インフィールドフライ",
                    selectedFielders = emptyList(),
                    batterDest = 0,
                    runner1Dest = if (live.runner1 != null) 1 else null,
                    runner2Dest = if (live.runner2 != null) 2 else null,
                    runner3Dest = if (live.runner3 != null) 3 else null,
                    rbi = 0,
                    countAsPitch = true
                )
            )
        }
    }
}

/**
 * 少年野球クイック記録：打撃妨害（捕手ミット接触等・打者1塁・フォース進塁）
 */
internal fun ScoreEntryViewModel.recordQuickCatcherInterferenceImpl() {
    viewModelScope.launch {
        recordMutex.withLock {
            val live = currentSnapshot().liveState
            val hasR1 = live.runner1 != null
            val hasR2 = live.runner2 != null
            val hasR3 = live.runner3 != null
            val forcedRun = hasR1 && hasR2 && hasR3

            recordPlayResultUnlocked(
                PlayResultInput(
                    category = PlayCategory.WALK_OTHER,
                    detail = "打撃妨害",
                    selectedFielders = listOf(2),
                    batterDest = 1,
                    runner1Dest = if (hasR1) 2 else null,
                    runner2Dest = if (hasR2) (if (hasR1) 3 else 2) else null,
                    runner3Dest = if (hasR3) (if (hasR1 && hasR2) 4 else 3) else null,
                    rbi = if (forcedRun) 1 else 0,
                    countAsPitch = true
                )
            )
        }
    }
}

/**
 * 少年野球クイック記録：振り逃げ（セーフ / アウト）
 */
internal fun ScoreEntryViewModel.recordQuickDroppedThirdStrikeImpl(isSafe: Boolean) {
    viewModelScope.launch {
        recordMutex.withLock {
            val live = currentSnapshot().liveState
            if (live.strikes < 2 || (live.outs < 2 && live.runner1 != null)) return@withLock
            val detail = if (isSafe) "振り逃げ(セーフ)" else "振り逃げ(アウト)"
            recordPitchUnlocked("ストライク", pitchSubType = PitchRecord.PITCH_SUB_SWING, strikeoutDetail = detail)
        }
    }
}

/**
 * 少年野球クイック記録：離塁・アピールアウト（指定塁の走者をアウト記録）
 */
internal fun ScoreEntryViewModel.recordQuickAppealOutImpl(base: Int) {
    viewModelScope.launch {
        recordMutex.withLock {
            val live = currentSnapshot().liveState
            val targetPlayerId = when (base) {
                1 -> live.runner1
                2 -> live.runner2
                3 -> live.runner3
                else -> null
            } ?: return@withLock

            recordRunnerEventUnlocked(
                RunnerEventInput(
                    eventName = "離塁アウト",
                    targetPlayerId = targetPlayerId,
                    runner1Dest = when {
                        live.runner1 == null -> null
                        base == 1 -> 0
                        else -> 1
                    },
                    runner2Dest = when {
                        live.runner2 == null -> null
                        base == 2 -> 0
                        else -> 2
                    },
                    runner3Dest = when {
                        live.runner3 == null -> null
                        base == 3 -> 0
                        else -> 3
                    },
                    addPitchCount = false
                )
            )
        }
    }
}
