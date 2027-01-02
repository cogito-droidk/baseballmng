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
import com.example.baseballscoresheet.data.insertPlayerWithCurrentSeason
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
 * 投手交代（スタメン内入れ替え／ベンチからのリリーフ両対応）
 */
internal fun ScoreEntryViewModel.substitutePitcherImpl(candidatePlayerId: Long) {
    viewModelScope.launch {
        recordMutex.withLock {
            val state = currentSnapshot()
            val game = state.game ?: return@withLock
            val defenseTeamId = if (state.liveState.isTop) game.homeTeamId else game.visitorTeamId
            val lineups = state.lineups
            val currentPitcherLineup = lineups.find { it.teamId == defenseTeamId && it.position == "ピッチャー" }
            if (candidatePlayerId == currentPitcherLineup?.playerId) return@withLock
            val candidateLineup = lineups.find { it.teamId == defenseTeamId && it.playerId == candidatePlayerId }

            val updated = if (candidateLineup != null && candidateLineup.battingOrder > 0) {
                val oldPos = candidateLineup.position
                lineups.map { l ->
                    when {
                        l.playerId == currentPitcherLineup?.playerId && l.teamId == defenseTeamId ->
                            l.copy(position = oldPos)
                        l.playerId == candidatePlayerId && l.teamId == defenseTeamId ->
                            l.copy(position = "ピッチャー")
                        else -> l
                    }
                }
            } else {
                val newOrder = currentPitcherLineup?.battingOrder ?: 0
                val inheritedDefenseOnly = currentPitcherLineup?.isDefenseOnly ?: false
                val mapped = lineups.map { l ->
                    when {
                        l.playerId == currentPitcherLineup?.playerId && l.teamId == defenseTeamId ->
                            l.copy(battingOrder = 0, position = "控え", isDefenseOnly = false)
                        l.playerId == candidatePlayerId && l.teamId == defenseTeamId ->
                            l.copy(battingOrder = newOrder, position = "ピッチャー", isDefenseOnly = inheritedDefenseOnly)
                        else -> l
                    }
                }
                if (candidateLineup == null) {
                    mapped + GameLineup(
                        gameId = gameId,
                        playerId = candidatePlayerId,
                        teamId = defenseTeamId,
                        battingOrder = newOrder,
                        position = "ピッチャー",
                        isStarter = false,
                        isDefenseOnly = inheritedDefenseOnly
                    )
                } else mapped
            }
            repository.insertLineups(updated)
            val isFieldSwap = candidateLineup != null && candidateLineup.battingOrder > 0
            val addedSubs = buildPitcherSubstitutions(
                gameId = gameId,
                inning = state.liveState.inning,
                isTop = state.liveState.isTop,
                defenseTeamId = defenseTeamId,
                currentPitcherLineup = currentPitcherLineup,
                candidatePlayerId = candidatePlayerId,
                candidateLineup = candidateLineup,
                nextId = ::nextUniqueId
            )
            repository.insertSubstitutions(addedSubs)
            val live = state.liveState
            val bits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
            insertPitchRecordAndClearRedoUnlocked(
                record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = currentPitcherLineup?.playerId ?: -1L,
                    pitcherId = candidatePlayerId,
                    pitchNumberInAtBat = 0,
                    pitchResult = "選手交代",
                    playResultType = "その他",
                    playResultDetail = "投手交代",
                    outsBefore = live.outs,
                    runnerStatusBefore = bits,
                    runnerStatusAfter = bits,
                    eventType = PitchRecord.EVENT_SUBSTITUTION,
                    battingOrder = currentPitcherLineup?.battingOrder,
                    isPitchCounted = false,
                    subNewPlayerId = candidatePlayerId,
                    memo = if (isFieldSwap) "${candidateLineup.position.toPositionShort()}→投" else ""
                ),
                lineupsBefore = lineups,
                lineupsAfter = updated,
                addedSubstitutions = addedSubs
            )
        }
    }
}

/**
 * 代打起用
 */
internal fun ScoreEntryViewModel.substituteBatterImpl(benchPlayerId: Long) {
    viewModelScope.launch {
        recordMutex.withLock {
            val state = currentSnapshot()
            val game = state.game ?: return@withLock
            val attackTeamId = if (state.liveState.isTop) game.visitorTeamId else game.homeTeamId
            val currentBatterLineup = state.currentBatterLineup ?: return@withLock
            val lineups = state.lineups
            val existingBench = lineups.find { it.teamId == attackTeamId && it.playerId == benchPlayerId }
            if (existingBench != null && existingBench.battingOrder > 0) return@withLock

            val mapped = lineups.map { l ->
                when {
                    l.playerId == currentBatterLineup.playerId && l.teamId == attackTeamId ->
                        l.copy(battingOrder = 0, position = "控え")
                    l.playerId == benchPlayerId && l.teamId == attackTeamId ->
                        l.copy(battingOrder = currentBatterLineup.battingOrder, position = currentBatterLineup.position)
                    else -> l
                }
            }
            val finalLineups = if (existingBench == null) {
                mapped + GameLineup(gameId, benchPlayerId, attackTeamId, currentBatterLineup.battingOrder, currentBatterLineup.position, false)
            } else mapped
            repository.insertLineups(finalLineups)
            val sub = GameSubstitution(
                id = nextUniqueId(),
                gameId = gameId,
                inning = state.liveState.inning,
                isTop = state.liveState.isTop,
                teamId = attackTeamId,
                battingOrder = currentBatterLineup.battingOrder,
                outPlayerId = currentBatterLineup.playerId,
                inPlayerId = benchPlayerId,
                type = "代打",
                oldPosition = currentBatterLineup.position,
                newPosition = currentBatterLineup.position
            )
            repository.insertSubstitution(sub)
            val live = state.liveState
            val bits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
            insertPitchRecordAndClearRedoUnlocked(
                record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = currentBatterLineup.playerId,
                    pitcherId = state.currentPitcher?.id ?: -1L,
                    pitchNumberInAtBat = 0,
                    pitchResult = "選手交代",
                    playResultType = "その他",
                    playResultDetail = "代打",
                    outsBefore = live.outs,
                    runnerStatusBefore = bits,
                    runnerStatusAfter = bits,
                    eventType = PitchRecord.EVENT_SUBSTITUTION,
                    battingOrder = currentBatterLineup.battingOrder,
                    isPitchCounted = false,
                    subNewPlayerId = benchPlayerId
                ),
                lineupsBefore = lineups,
                lineupsAfter = finalLineups,
                addedSubstitutions = listOf(sub)
            )
        }
    }
}

/**
 * 代走起用（ラインナップ更新＋代走イベントを永続化しリプレイでも維持！）
 */
internal fun ScoreEntryViewModel.substituteRunnerImpl(baseNumber: Int, benchPlayerId: Long) {
    viewModelScope.launch {
        recordMutex.withLock {
            val state = currentSnapshot()
            val game = state.game ?: return@withLock
            val live = state.liveState
            val attackTeamId = if (live.isTop) game.visitorTeamId else game.homeTeamId
            val currentRunnerId = when (baseNumber) {
                1 -> live.runner1
                2 -> live.runner2
                3 -> live.runner3
                else -> null
            } ?: return@withLock

            val lineups = state.lineups
            val originalLineup = lineups.find { it.teamId == attackTeamId && it.playerId == currentRunnerId }
            val existingBench = lineups.find { it.teamId == attackTeamId && it.playerId == benchPlayerId }
            if (existingBench != null && existingBench.battingOrder > 0) return@withLock

            val mapped = lineups.map { l ->
                when {
                    l.playerId == currentRunnerId && l.teamId == attackTeamId ->
                        l.copy(battingOrder = 0, position = "控え")
                    l.playerId == benchPlayerId && l.teamId == attackTeamId ->
                        l.copy(
                            battingOrder = originalLineup?.battingOrder ?: 0,
                            position = originalLineup?.position ?: "控え"
                        )
                    else -> l
                }
            }
            val finalLineups = if (existingBench == null) {
                mapped + GameLineup(
                    gameId = gameId,
                    playerId = benchPlayerId,
                    teamId = attackTeamId,
                    battingOrder = originalLineup?.battingOrder ?: 0,
                    position = originalLineup?.position ?: "控え",
                    isStarter = false
                )
            } else mapped
            repository.insertLineups(finalLineups)
            val sub = GameSubstitution(
                id = nextUniqueId(),
                gameId = gameId,
                inning = live.inning,
                isTop = live.isTop,
                teamId = attackTeamId,
                battingOrder = originalLineup?.battingOrder ?: 0,
                outPlayerId = currentRunnerId,
                inPlayerId = benchPlayerId,
                type = "代走",
                oldPosition = originalLineup?.position ?: "",
                newPosition = originalLineup?.position ?: ""
            )
            repository.insertSubstitution(sub)

            val bits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
            val subRecord = PitchRecord(
                id = nextUniqueId(),
                gameId = gameId,
                inning = live.inning,
                isTop = live.isTop,
                batterId = currentRunnerId,
                pitcherId = state.currentPitcher?.id ?: -1L,
                pitchNumberInAtBat = 0,
                pitchResult = "選手交代",
                playResultType = "その他",
                playResultDetail = "代走",
                outsBefore = live.outs,
                runnerStatusBefore = bits,
                runnerStatusAfter = bits,
                eventType = PitchRecord.EVENT_SUBSTITUTION,
                battingOrder = originalLineup?.battingOrder,
                isPitchCounted = false,
                subBase = baseNumber,
                subNewPlayerId = benchPlayerId
            )
            insertPitchRecordAndClearRedoUnlocked(
                record = subRecord,
                lineupsBefore = lineups,
                lineupsAfter = finalLineups,
                addedSubstitutions = listOf(sub)
            )
        }
    }
}

/**
 * 試合中のオンザフライ選手情報編集（仮メンバーに名前・背番号・守備位置をその場で追記）
 */
internal fun ScoreEntryViewModel.quickEditPlayerImpl(
    player: Player,
    newName: String,
    newUniformNumber: Int,
    newPosition: String? = null
) {
    val trimmedName = newName.trim().ifBlank { player.name }
    val updatedPlayer = player.copy(
        name = trimmedName,
        defaultUniformNumber = newUniformNumber
    )
    viewModelScope.launch {
        recordMutex.withLock {
            repository.insertPlayerWithCurrentSeason(updatedPlayer)
            val currentLineups = repository.lineups.value.filter { it.gameId == gameId }
            val targetLineup = currentLineups.find { it.playerId == player.id }
            if (targetLineup != null) {
                val oldPosition = targetLineup.position
                val positionChanged = newPosition != null && oldPosition != newPosition
                val uniformChanged = targetLineup.uniformNumber != newUniformNumber
                if (positionChanged || uniformChanged) {
                    val existingHolder = if (positionChanged) {
                        currentLineups.find {
                            it.teamId == targetLineup.teamId &&
                                it.playerId != player.id &&
                                it.battingOrder > 0 &&
                                it.position == newPosition
                        }
                    } else null
                    val updatedLineups = currentLineups.map { l ->
                        when {
                            l.playerId == player.id && l.teamId == targetLineup.teamId ->
                                l.copy(
                                    position = if (positionChanged) newPosition ?: l.position else l.position,
                                    uniformNumber = newUniformNumber
                                )
                            existingHolder != null && l.playerId == existingHolder.playerId && l.teamId == targetLineup.teamId ->
                                l.copy(position = oldPosition)
                            else -> l
                        }
                    }
                    repository.insertLineups(updatedLineups)
                    if (positionChanged && newPosition != null) {
                        val live = currentSnapshot().liveState
                        val sub = GameSubstitution(
                            id = nextUniqueId(),
                            gameId = gameId,
                            inning = live.inning,
                            isTop = live.isTop,
                            teamId = targetLineup.teamId,
                            battingOrder = targetLineup.battingOrder,
                            outPlayerId = existingHolder?.playerId ?: player.id,
                            inPlayerId = player.id,
                            type = "守備変更",
                            oldPosition = oldPosition,
                            newPosition = newPosition
                        )
                        repository.insertSubstitution(sub)
                        val bits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
                        insertPitchRecordAndClearRedoUnlocked(
                            record = PitchRecord(
                                id = nextUniqueId(),
                                gameId = gameId,
                                inning = live.inning,
                                isTop = live.isTop,
                                batterId = player.id,
                                pitcherId = currentSnapshot().currentPitcher?.id ?: -1L,
                                pitchNumberInAtBat = 0,
                                pitchResult = "選手交代",
                                playResultType = "その他",
                                playResultDetail = "守備変更",
                                outsBefore = live.outs,
                                runnerStatusBefore = bits,
                                runnerStatusAfter = bits,
                                eventType = PitchRecord.EVENT_SUBSTITUTION,
                                battingOrder = targetLineup.battingOrder.takeIf { it > 0 },
                                isPitchCounted = false,
                                subNewPlayerId = existingHolder?.playerId,
                                memo = "${oldPosition.toPositionShort()}→${newPosition.toPositionShort()}"
                            ),
                            lineupsBefore = currentLineups,
                            lineupsAfter = updatedLineups,
                            addedSubstitutions = listOf(sub)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 試合中・一覧からチームの登録選手（名前・背番号）を直接修正する
 */
internal fun ScoreEntryViewModel.updateTeamPlayerImpl(player: Player, newName: String, newUniformNumber: Int) {
    val trimmed = newName.trim().ifBlank { player.name }
    viewModelScope.launch {
        recordMutex.withLock {
            repository.insertPlayerWithCurrentSeason(
                player.copy(
                    name = trimmed,
                    defaultUniformNumber = newUniformNumber
                )
            )
            val currentLineups = repository.lineups.value.filter { it.gameId == gameId }
            if (currentLineups.any { it.playerId == player.id && it.uniformNumber != newUniformNumber }) {
                val updatedLineups = currentLineups.map { l ->
                    if (l.playerId == player.id) l.copy(uniformNumber = newUniformNumber) else l
                }
                repository.insertLineups(updatedLineups)
            }
        }
    }
}

/**
 * 試合中に指定チームへ控え選手を追加する（相手チーム・自チーム両対応）
 */
internal fun ScoreEntryViewModel.addBenchPlayerForTeamImpl(teamId: Long, name: String, uniformNumber: Int, isTemporaryTeam: Boolean) {
    addPlayerAndSubstitute(
        teamId = teamId,
        name = name,
        uniformNumber = uniformNumber,
        substituteRole = "BENCH_ONLY",
        isTemporaryTeam = isTemporaryTeam
    )
}

/**
 * 試合中に新しい控え選手を追加し、必要に応じて即座に投手交代・代打・代走として起用する
 * （相手チームの控え選手登録・交代にも対応）
 */
@Suppress("CyclomaticComplexMethod")
internal fun ScoreEntryViewModel.addPlayerAndSubstituteImpl(
    teamId: Long,
    name: String,
    uniformNumber: Int,
    substituteRole: String, // "PITCHER", "BATTER", "RUNNER_1", "RUNNER_2", "RUNNER_3", "BENCH_ONLY"
    isTemporaryTeam: Boolean = true
) {
    viewModelScope.launch {
        recordMutex.withLock {
            val state = currentSnapshot()
            val existingCount = state.allPlayers.count { it.teamId == teamId }
            val resolvedName = name.trim().ifBlank { "控え#${existingCount + 1}" }
            val newPlayerId = nextUniqueId()
            val newPlayer = Player(
                id = newPlayerId,
                teamId = teamId,
                name = resolvedName,
                kana = "",
                defaultUniformNumber = uniformNumber,
                throwBat = "右投右打",
                defaultPosition = "控え",
                isTemporary = isTemporaryTeam
            )
            val live = state.liveState
            when {
                substituteRole == "BATTER" -> {
                    val curBatter = state.currentBatterLineup
                    if (curBatter == null || curBatter.teamId != teamId) return@withLock
                }
                substituteRole.startsWith("RUNNER_") -> {
                    val baseNum = substituteRole.removePrefix("RUNNER_").toIntOrNull()
                    val curRunnerId = when (baseNum) {
                        1 -> live.runner1
                        2 -> live.runner2
                        3 -> live.runner3
                        else -> null
                    } ?: return@withLock
                    val orig = state.lineups.find { it.teamId == teamId && it.playerId == curRunnerId }
                    if (orig == null) return@withLock
                }
            }
            repository.insertPlayerWithCurrentSeason(newPlayer)
            val baseLineups = state.lineups + GameLineup(
                gameId = gameId,
                playerId = newPlayerId,
                teamId = teamId,
                battingOrder = 0,
                position = "控え",
                isStarter = false,
                uniformNumber = uniformNumber
            )
            repository.insertLineups(baseLineups)

            val lineupsBefore = state.lineups
            val bits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
            when {
                substituteRole == "PITCHER" -> {
                    val curPitcher = baseLineups.find { it.teamId == teamId && it.position == "ピッチャー" }
                    val newOrder = curPitcher?.battingOrder ?: 0
                    val inheritedDefenseOnly = curPitcher?.isDefenseOnly == true
                    val updated = baseLineups.map { l ->
                        when {
                            l.playerId == curPitcher?.playerId && l.teamId == teamId ->
                                l.copy(battingOrder = 0, position = "控え", isDefenseOnly = false)
                            l.playerId == newPlayerId && l.teamId == teamId ->
                                l.copy(battingOrder = newOrder, position = "ピッチャー", isDefenseOnly = inheritedDefenseOnly)
                            else -> l
                        }
                    }
                    repository.insertLineups(updated)
                    val sub = GameSubstitution(
                        id = nextUniqueId(),
                        gameId = gameId,
                        inning = live.inning,
                        isTop = live.isTop,
                        teamId = teamId,
                        battingOrder = newOrder,
                        outPlayerId = curPitcher?.playerId ?: -1L,
                        inPlayerId = newPlayerId,
                        type = "投手交代",
                        oldPosition = "ピッチャー",
                        newPosition = "ピッチャー"
                    )
                    repository.insertSubstitution(sub)
                    insertPitchRecordAndClearRedoUnlocked(
                        record = PitchRecord(
                            id = nextUniqueId(),
                            gameId = gameId,
                            inning = live.inning,
                            isTop = live.isTop,
                            batterId = curPitcher?.playerId ?: -1L,
                            pitcherId = newPlayerId,
                            pitchNumberInAtBat = 0,
                            pitchResult = "選手交代",
                            playResultType = "その他",
                            playResultDetail = "投手交代",
                            outsBefore = live.outs,
                            runnerStatusBefore = bits,
                            runnerStatusAfter = bits,
                            eventType = PitchRecord.EVENT_SUBSTITUTION,
                            battingOrder = newOrder.takeIf { it > 0 },
                            isPitchCounted = false,
                            subNewPlayerId = newPlayerId
                        ),
                        lineupsBefore = lineupsBefore,
                        lineupsAfter = updated,
                        addedSubstitutions = listOf(sub)
                    )
                }
                substituteRole == "BATTER" -> {
                    val curBatter = state.currentBatterLineup
                    if (curBatter != null && curBatter.teamId == teamId) {
                        val updated = baseLineups.map { l ->
                            when {
                                l.playerId == curBatter.playerId && l.teamId == teamId ->
                                    l.copy(battingOrder = 0, position = "控え")
                                l.playerId == newPlayerId && l.teamId == teamId ->
                                    l.copy(battingOrder = curBatter.battingOrder, position = curBatter.position)
                                else -> l
                            }
                        }
                        repository.insertLineups(updated)
                        val sub = GameSubstitution(
                            id = nextUniqueId(),
                            gameId = gameId,
                            inning = live.inning,
                            isTop = live.isTop,
                            teamId = teamId,
                            battingOrder = curBatter.battingOrder,
                            outPlayerId = curBatter.playerId,
                            inPlayerId = newPlayerId,
                            type = "代打",
                            oldPosition = curBatter.position,
                            newPosition = curBatter.position
                        )
                        repository.insertSubstitution(sub)
                        insertPitchRecordAndClearRedoUnlocked(
                            record = PitchRecord(
                                id = nextUniqueId(),
                                gameId = gameId,
                                inning = live.inning,
                                isTop = live.isTop,
                                batterId = curBatter.playerId,
                                pitcherId = state.currentPitcher?.id ?: -1L,
                                pitchNumberInAtBat = 0,
                                pitchResult = "選手交代",
                                playResultType = "その他",
                                playResultDetail = "代打",
                                outsBefore = live.outs,
                                runnerStatusBefore = bits,
                                runnerStatusAfter = bits,
                                eventType = PitchRecord.EVENT_SUBSTITUTION,
                                battingOrder = curBatter.battingOrder,
                                isPitchCounted = false,
                                subNewPlayerId = newPlayerId
                            ),
                            lineupsBefore = lineupsBefore,
                            lineupsAfter = updated,
                            addedSubstitutions = listOf(sub)
                        )
                    }
                }
                substituteRole.startsWith("RUNNER_") -> {
                    val baseNum = substituteRole.removePrefix("RUNNER_").toIntOrNull()
                    val curRunnerId = when (baseNum) {
                        1 -> live.runner1
                        2 -> live.runner2
                        3 -> live.runner3
                        else -> null
                    }
                    if (baseNum != null && curRunnerId != null) {
                        val origLineup = baseLineups.find { it.teamId == teamId && it.playerId == curRunnerId }
                        val updated = baseLineups.map { l ->
                            when {
                                l.playerId == curRunnerId && l.teamId == teamId ->
                                    l.copy(battingOrder = 0, position = "控え")
                                l.playerId == newPlayerId && l.teamId == teamId ->
                                    l.copy(
                                        battingOrder = origLineup?.battingOrder ?: 0,
                                        position = origLineup?.position ?: "控え"
                                    )
                                else -> l
                            }
                        }
                        repository.insertLineups(updated)
                        val sub = GameSubstitution(
                            id = nextUniqueId(),
                            gameId = gameId,
                            inning = live.inning,
                            isTop = live.isTop,
                            teamId = teamId,
                            battingOrder = origLineup?.battingOrder ?: 0,
                            outPlayerId = curRunnerId,
                            inPlayerId = newPlayerId,
                            type = "代走",
                            oldPosition = origLineup?.position ?: "",
                            newPosition = origLineup?.position ?: ""
                        )
                        repository.insertSubstitution(sub)
                        insertPitchRecordAndClearRedoUnlocked(
                            record = PitchRecord(
                                id = nextUniqueId(),
                                gameId = gameId,
                                inning = live.inning,
                                isTop = live.isTop,
                                batterId = curRunnerId,
                                pitcherId = state.currentPitcher?.id ?: -1L,
                                pitchNumberInAtBat = 0,
                                pitchResult = "選手交代",
                                playResultType = "その他",
                                playResultDetail = "代走",
                                outsBefore = live.outs,
                                runnerStatusBefore = bits,
                                runnerStatusAfter = bits,
                                eventType = PitchRecord.EVENT_SUBSTITUTION,
                                battingOrder = origLineup?.battingOrder,
                                isPitchCounted = false,
                                subBase = baseNum,
                                subNewPlayerId = newPlayerId
                            ),
                            lineupsBefore = lineupsBefore,
                            lineupsAfter = updated,
                            addedSubstitutions = listOf(sub)
                        )
                    }
                }
            }
        }
    }
}
