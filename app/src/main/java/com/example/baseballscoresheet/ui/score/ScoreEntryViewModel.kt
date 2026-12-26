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
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TournamentRuleConfig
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

class ScoreEntryViewModel(
    private val repository: DataRepository,
    private val gameId: Long
) : ViewModel() {

    companion object {
        const val MAX_UNDO_STEPS = 20
    }

    private data class UndoEntry(
        val record: PitchRecord,
        val previousRecord: PitchRecord? = null,
        val companionRecord: PitchRecord? = null,
        val lineupsBefore: List<GameLineup>? = null,
        val lineupsAfter: List<GameLineup>? = null,
        val addedSubstitutions: List<GameSubstitution> = emptyList(),
        val normalizedBefore: List<PitchRecord> = emptyList(),
        val normalizedAfter: List<PitchRecord> = emptyList()
    )

    private var lastRecordTimestamp = 0L
    private val _undoStack = MutableStateFlow<List<UndoEntry>>(emptyList())
    private val _redoStack = MutableStateFlow<List<UndoEntry>>(emptyList())
    private var hasUserActionOccurred = false
    private val _undoRemaining = MutableStateFlow(
        repository.pitchRecords.value.count { it.gameId == gameId }.coerceAtMost(MAX_UNDO_STEPS)
    )

    init {
        viewModelScope.launch {
            val game = repository.games.value.find { it.id == gameId }
            if (game != null && !game.isFinished && (game.endTime.isNotBlank() || game.endReason.isNotBlank())) {
                repository.insertGame(game.copy(endTime = "", endReason = ""))
            }
        }
    }

    private fun clearRedoStack() {
        if (_redoStack.value.isNotEmpty()) {
            _redoStack.value = emptyList()
        }
    }

    private val recordMutex = Mutex()

    private suspend fun insertPitchRecordAndClearRedo(
        record: PitchRecord,
        companionRecord: PitchRecord? = null,
        lineupsBefore: List<GameLineup>? = null,
        lineupsAfter: List<GameLineup>? = null,
        addedSubstitutions: List<GameSubstitution> = emptyList()
    ) = recordMutex.withLock {
        insertPitchRecordAndClearRedoUnlocked(
            record = record,
            companionRecord = companionRecord,
            lineupsBefore = lineupsBefore,
            lineupsAfter = lineupsAfter,
            addedSubstitutions = addedSubstitutions
        )
    }

    private suspend fun insertPitchRecordAndClearRedoUnlocked(
        record: PitchRecord,
        companionRecord: PitchRecord? = null,
        lineupsBefore: List<GameLineup>? = null,
        lineupsAfter: List<GameLineup>? = null,
        addedSubstitutions: List<GameSubstitution> = emptyList()
    ) {
        hasUserActionOccurred = true
        clearRedoStack()
        val entry = UndoEntry(
            record = record,
            companionRecord = companionRecord,
            lineupsBefore = lineupsBefore,
            lineupsAfter = lineupsAfter,
            addedSubstitutions = addedSubstitutions
        )
        var isUpdateExisting = false
        _undoStack.update { stack ->
            val existingIdx = stack.indexOfLast { it.record.id == record.id }
            if (existingIdx >= 0) {
                isUpdateExisting = true
                stack.toMutableList().apply {
                    this[existingIdx] = this[existingIdx].copy(record = record)
                }
            } else {
                (stack + entry).takeLast(MAX_UNDO_STEPS)
            }
        }
        if (!isUpdateExisting) {
            _undoRemaining.update { (it + 1).coerceAtMost(MAX_UNDO_STEPS) }
        }
        if (companionRecord != null) {
            repository.insertPitchRecord(companionRecord)
        }
        repository.insertPitchRecord(record)
    }

    private suspend fun recordEditAndClearRedo(
        before: PitchRecord,
        after: PitchRecord
    ) = recordMutex.withLock {
        val currentGameRecords = repository.pitchRecords.value.filter { it.gameId == gameId }
        val replacedRecords = currentGameRecords.map { if (it.id == after.id) after else it }
        val normalizedChanged = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = replacedRecords,
            inning = after.inning,
            isTop = after.isTop,
            editedRecordId = after.id
        )
        val finalAfter = normalizedChanged.find { it.id == after.id } ?: after
        val normalizedAfter = normalizedChanged.filter { it.id != after.id }
        val normalizedBefore = normalizedAfter.mapNotNull { changed ->
            currentGameRecords.find { it.id == changed.id }
        }
        hasUserActionOccurred = true
        clearRedoStack()
        val entry = UndoEntry(
            record = finalAfter,
            previousRecord = before,
            normalizedBefore = normalizedBefore,
            normalizedAfter = normalizedAfter
        )
        _undoStack.update { (it + entry).takeLast(MAX_UNDO_STEPS) }
        _undoRemaining.update { (it + 1).coerceAtMost(MAX_UNDO_STEPS) }
        repository.insertPitchRecord(finalAfter)
        normalizedAfter.forEach { repository.insertPitchRecord(it) }
    }

    @Synchronized
    private fun nextUniqueId(): Long {
        val now = System.currentTimeMillis()
        lastRecordTimestamp = if (now > lastRecordTimestamp) now else lastRecordTimestamp + 1
        return lastRecordTimestamp
    }

    private fun buildUiStateSnapshot(
        games: List<Game>,
        teams: List<Team>,
        allPlayers: List<Player>,
        allLineups: List<GameLineup>,
        allSubstitutions: List<GameSubstitution>,
        allPitchRecords: List<PitchRecord>,
        presets: List<GamePreset>,
        undoStack: List<UndoEntry>,
        redoStack: List<UndoEntry>,
        undoRemaining: Int
    ): ScoreEntryUiState {
        val game = games.find { it.id == gameId }
            ?: return ScoreEntryUiState(isLoading = false, game = null, presets = presets)

        val gameLineups = allLineups.filter { it.gameId == gameId }
        val gameSubstitutions = allSubstitutions.filter { it.gameId == gameId }
        val gameRecords = allPitchRecords.filter { it.gameId == gameId }.sortedBy { it.id }

        val effectiveUndoRemaining = if (!hasUserActionOccurred && undoRemaining == 0 && gameRecords.isNotEmpty()) {
            val seeded = gameRecords.size.coerceAtMost(MAX_UNDO_STEPS)
            _undoRemaining.value = seeded
            seeded
        } else {
            undoRemaining
        }

        val live = GameStateReducer.reduceGameState(game, gameLineups, gameRecords)

        val visitorOrder = GameStateReducer.getTeamOrder(gameLineups, game.visitorTeamId)
        val homeOrder = GameStateReducer.getTeamOrder(gameLineups, game.homeTeamId)

        val activeOrder = if (live.isTop) visitorOrder else homeOrder
        val activeIndex = if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex
        val currentBatterLineup = activeOrder.getOrNull(activeIndex)
        val currentBatter = allPlayers.find { it.id == currentBatterLineup?.playerId }

        val nextIndex = if (activeOrder.isNotEmpty()) (activeIndex + 1) % activeOrder.size else 0
        val nextBatterLineup = activeOrder.getOrNull(nextIndex)
        val nextBatter = allPlayers.find { it.id == nextBatterLineup?.playerId }

        val defenseTeamId = if (live.isTop) game.homeTeamId else game.visitorTeamId
        val defenseOrder = if (live.isTop) homeOrder else visitorOrder
        val currentPitcherLineup = gameLineups.find { it.teamId == defenseTeamId && it.position == "ピッチャー" }
            ?: defenseOrder.find { it.position == "ピッチャー" }
            ?: defenseOrder.firstOrNull()
        val currentPitcher = allPlayers.find { it.id == currentPitcherLineup?.playerId }

        val canFallbackUndo = undoStack.isEmpty() &&
            gameRecords.lastOrNull()?.let { last ->
                last.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                    last.pitchResult != "選手交代" &&
                    redoStack.none { it.previousRecord == null && it.record.id == last.id }
            } == true

        return ScoreEntryUiState(
            isLoading = false,
            game = game,
            visitorTeam = teams.find { it.id == game.visitorTeamId },
            homeTeam = teams.find { it.id == game.homeTeamId },
            allPlayers = allPlayers,
            lineups = gameLineups,
            substitutions = gameSubstitutions,
            pitchRecords = gameRecords,
            presets = presets,
            liveState = live,
            visitorOrder = visitorOrder,
            homeOrder = homeOrder,
            currentBatterLineup = currentBatterLineup,
            currentBatter = currentBatter,
            nextBatter = nextBatter,
            currentPitcherLineup = currentPitcherLineup,
            currentPitcher = currentPitcher,
            runner1Player = allPlayers.find { it.id == live.runner1 },
            runner2Player = allPlayers.find { it.id == live.runner2 },
            runner3Player = allPlayers.find { it.id == live.runner3 },
            canUndo = gameRecords.isNotEmpty() && effectiveUndoRemaining > 0 && (undoStack.isNotEmpty() || canFallbackUndo),
            canRedo = redoStack.isNotEmpty()
        )
    }

    /**
     * recordMutex.withLock 内で常に最新の repository 状態から同期的に計算するスナップショット。
     * ボタン連打時に uiState.value の反映遅れによるレースコンディションを防止する。
     */
    private fun currentSnapshot(): ScoreEntryUiState = buildUiStateSnapshot(
        games = repository.games.value,
        teams = repository.teams.value,
        allPlayers = repository.players.value,
        allLineups = repository.lineups.value,
        allSubstitutions = repository.substitutions.value,
        allPitchRecords = repository.pitchRecords.value,
        presets = repository.presets.value,
        undoStack = _undoStack.value,
        redoStack = _redoStack.value,
        undoRemaining = _undoRemaining.value
    )

    val uiState: StateFlow<ScoreEntryUiState> = combine(
        repository.games,
        repository.teams,
        repository.players,
        repository.lineups,
        repository.substitutions,
        repository.pitchRecords,
        repository.presets,
        _undoStack,
        _redoStack,
        _undoRemaining
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val games = values[0] as List<Game>
        @Suppress("UNCHECKED_CAST")
        val teams = values[1] as List<Team>
        @Suppress("UNCHECKED_CAST")
        val allPlayers = values[2] as List<Player>
        @Suppress("UNCHECKED_CAST")
        val allLineups = values[3] as List<GameLineup>
        @Suppress("UNCHECKED_CAST")
        val allSubstitutions = values[4] as List<GameSubstitution>
        @Suppress("UNCHECKED_CAST")
        val allPitchRecords = values[5] as List<PitchRecord>
        @Suppress("UNCHECKED_CAST")
        val presets = values[6] as List<GamePreset>
        @Suppress("UNCHECKED_CAST")
        val undoStack = values[7] as List<UndoEntry>
        @Suppress("UNCHECKED_CAST")
        val redoStack = values[8] as List<UndoEntry>
        val undoRemaining = values[9] as Int

        buildUiStateSnapshot(
            games = games,
            teams = teams,
            allPlayers = allPlayers,
            allLineups = allLineups,
            allSubstitutions = allSubstitutions,
            allPitchRecords = allPitchRecords,
            presets = presets,
            undoStack = undoStack,
            redoStack = redoStack,
            undoRemaining = undoRemaining
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScoreEntryUiState(isLoading = true)
    )

    /**
     * 1球投球の記録（ボール・ストライク・ファウル・三振確定）
     */
    fun recordPitch(
        pitchResult: String,
        pitchSubType: String? = null,
        strikeoutDetail: String? = null
    ) {
        viewModelScope.launch {
            recordMutex.withLock {
                recordPitchUnlocked(pitchResult, pitchSubType, strikeoutDetail)
            }
        }
    }

    private suspend fun recordPitchUnlocked(
        pitchResult: String,
        pitchSubType: String? = null,
        strikeoutDetail: String? = null
    ) {
        val state = currentSnapshot()
        val live = state.liveState
        val isDroppedThirdStrike = strikeoutDetail in setOf("振り逃げ(セーフ)", "振り逃げ(アウト)")
        if (isDroppedThirdStrike && (live.strikes < 2 || (live.outs < 2 && live.runner1 != null))) {
            return
        }
        val batterId = state.currentBatter?.id ?: -1L
        val pitcherId = state.currentPitcher?.id ?: -1L
        val orderNum = state.currentBattingOrderNumber

        val statusBefore = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
        val movements = mutableListOf<RunnerMovement>()
        var runs = 0
        var rbi = 0
        var playResultType: String? = null
        var playResultDetail: String? = strikeoutDetail

        var a1 = live.runner1 != null
        var a2 = live.runner2 != null
        var a3 = live.runner3 != null

        if (pitchResult == "ボール" && live.balls >= 3) {
            playResultType = "四死球"
            playResultDetail = "四球"
            // フォース押し出し
            movements.add(RunnerMovement(batterId, fromBase = 0, toBase = 1, cause = "BB"))
            if (live.runner1 != null) {
                movements.add(RunnerMovement(live.runner1, fromBase = 1, toBase = 2, cause = "$orderNum"))
                if (live.runner2 != null) {
                    movements.add(RunnerMovement(live.runner2, fromBase = 2, toBase = 3, cause = "$orderNum"))
                    if (live.runner3 != null) {
                        movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 4, cause = "$orderNum"))
                        runs = 1
                        rbi = 1
                    }
                } else if (live.runner3 != null) {
                    movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 3))
                }
            } else {
                if (live.runner2 != null) movements.add(RunnerMovement(live.runner2, fromBase = 2, toBase = 2))
                if (live.runner3 != null) movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 3))
            }
            a1 = movements.any { !it.isOut && it.toBase == 1 }
            a2 = movements.any { !it.isOut && it.toBase == 2 }
            a3 = movements.any { !it.isOut && it.toBase == 3 }
        } else if (pitchResult == "ストライク" && (
                live.strikes >= 2 ||
                    (strikeoutDetail != null && !isDroppedThirdStrike)
                )
        ) {
            val detail = strikeoutDetail ?: "空振り三振"
            playResultDetail = detail
            val isSafe = detail == "振り逃げ(セーフ)"
            playResultType = if (isSafe) "その他" else "アウト"
            if (isSafe) {
                movements.add(
                    RunnerMovement(
                        batterId,
                        fromBase = 0,
                        toBase = 1,
                        cause = ScorebookConfig.symbols.droppedThirdStrike
                    )
                )
                if (live.runner1 != null) {
                    movements.add(RunnerMovement(live.runner1, fromBase = 1, toBase = 2, cause = "$orderNum"))
                    if (live.runner2 != null) {
                        movements.add(RunnerMovement(live.runner2, fromBase = 2, toBase = 3, cause = "$orderNum"))
                        if (live.runner3 != null) {
                            movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 4, cause = "$orderNum"))
                            runs = 1
                        }
                    } else if (live.runner3 != null) {
                        movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 3))
                    }
                } else {
                    if (live.runner2 != null) movements.add(RunnerMovement(live.runner2, fromBase = 2, toBase = 2))
                    if (live.runner3 != null) movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 3))
                }
            } else {
                movements.add(RunnerMovement(batterId, fromBase = 0, toBase = 0, isOut = true, outCount = live.outs + 1, cause = "K"))
                if (live.runner1 != null) movements.add(RunnerMovement(live.runner1, fromBase = 1, toBase = 1))
                if (live.runner2 != null) movements.add(RunnerMovement(live.runner2, fromBase = 2, toBase = 2))
                if (live.runner3 != null) movements.add(RunnerMovement(live.runner3, fromBase = 3, toBase = 3))
            }
            a1 = movements.any { !it.isOut && it.toBase == 1 }
            a2 = movements.any { !it.isOut && it.toBase == 2 }
            a3 = movements.any { !it.isOut && it.toBase == 3 }
        }

        val resolvedSubType = pitchSubType ?: when (playResultDetail) {
            "見逃し三振" -> PitchRecord.PITCH_SUB_CALLED
            "空振り三振", "振り逃げ(セーフ)", "振り逃げ(アウト)" -> PitchRecord.PITCH_SUB_SWING
            else -> null
        }

        val record = PitchRecord(
            id = nextUniqueId(),
            gameId = gameId,
            inning = live.inning,
            isTop = live.isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = live.currentAtBatPitchCount + 1,
            pitchResult = pitchResult,
            playResultType = playResultType,
            playResultDetail = playResultDetail,
            outsBefore = live.outs,
            rbi = rbi,
            runsScored = runs,
            runnerStatusBefore = statusBefore,
            runnerStatusAfter = runnerBits(a1, a2, a3),
            eventType = PitchRecord.EVENT_PITCH,
            battingOrder = orderNum,
            pitchSubType = resolvedSubType,
            runnerMovements = movements,
            isPitchCounted = true,
            isEarnedRun = true
        )

        insertPitchRecordAndClearRedoUnlocked(record)
    }

    /**
     * 審判のカウント間違いにより 3ストライク（4S目以降）または 4ボール（5B目以降）でも打席が続行された1球を記録する。
     */
    fun recordOverCountContinuePitch(pitchResult: String, pitchSubType: String? = null) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val live = state.liveState
                val isAllowed = when (pitchResult) {
                    "ボール" -> live.balls >= 3
                    "ストライク" -> live.strikes >= 2
                    else -> false
                }
                if (!isAllowed) return@withLock

                val batterId = state.currentBatter?.id ?: -1L
                val pitcherId = state.currentPitcher?.id ?: -1L
                val orderNum = state.currentBattingOrderNumber
                val status = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)

                val record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = batterId,
                    pitcherId = pitcherId,
                    pitchNumberInAtBat = live.currentAtBatPitchCount + 1,
                    pitchResult = pitchResult,
                    playResultType = null,
                    playResultDetail = null,
                    outsBefore = live.outs,
                    rbi = 0,
                    runsScored = 0,
                    runnerStatusBefore = status,
                    runnerStatusAfter = status,
                    eventType = PitchRecord.EVENT_PITCH,
                    battingOrder = orderNum,
                    pitchSubType = pitchSubType,
                    runnerMovements = emptyList(),
                    isPitchCounted = true,
                    memo = "審判カウント誤り（続行）",
                    isOverCountContinue = true
                )

                insertPitchRecordAndClearRedoUnlocked(record)
            }
        }
    }

    /**
     * フリック即確定用：四球または死球をフォース押し出し自動計算で即記録する
     */
    fun recordQuickWalkOrHbp(detail: String) {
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
    fun recordQuickIntentionalWalk() = recordQuickWalkOrHbp("申告敬遠")

    /**
     * 少年野球クイック記録：エンタイトル二塁打（打者2塁＋全走者2ベース自動進塁）
     */
    fun recordQuickGroundRuleDouble() {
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
    fun recordQuickInfieldFly() {
        viewModelScope.launch {
            recordMutex.withLock {
                val live = currentSnapshot().liveState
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
    fun recordQuickCatcherInterference() {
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
    fun recordQuickDroppedThirdStrike(isSafe: Boolean) {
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
    fun recordQuickAppealOut(base: Int) {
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

    /**
     * 打撃結果の確定記録（ボトムシートからの構造化入力）
     */
    fun recordPlayResult(input: PlayResultInput) {
        viewModelScope.launch {
            recordMutex.withLock {
                recordPlayResultUnlocked(input)
            }
        }
    }

    private suspend fun recordPlayResultUnlocked(input: PlayResultInput) {
        val state = currentSnapshot()
        val live = state.liveState
        val batterId = state.currentBatter?.id ?: -1L
        val pitcherId = state.currentPitcher?.id ?: -1L
        val orderNum = state.currentBattingOrderNumber

        val statusBefore = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
        val symbols = ScorebookConfig.symbols
        val movements = mutableListOf<RunnerMovement>()
        var runningOuts = live.outs
        var runs = 0

        // 既存走者（3塁 -> 2塁 -> 1塁 の順で記録）
        fun addExistingRunner(playerId: Long?, fromBase: Int, dest: Int?) {
            if (playerId == null) return
            val target = dest ?: fromBase
            if (target == 0) {
                runningOuts++
                val outCause = when {
                    input.runnerOutIsInterference -> {
                        val interferenceFielder = extractFielderNumbers(input.runnerOutSequence).firstOrNull()
                            ?: input.selectedFielders.firstOrNull()
                        if (interferenceFielder != null) "${symbols.illegalPlay}-$interferenceFielder" else symbols.illegalPlay
                    }
                    !input.runnerOutSequence.isNullOrBlank() ->
                        formatRunnerOutCause(input.runnerOutSequence, input.isForceOut, symbols)
                    input.isForceOut -> symbols.forceOut
                    input.detail == "三重殺" -> symbols.triplePlay
                    input.detail == "併殺打" -> symbols.doublePlay
                    else -> "$orderNum"
                }
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = 0,
                        isOut = true,
                        outCount = runningOuts,
                        cause = outCause
                    )
                )
            } else {
                if (target == 4) runs++
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = target,
                        isOut = false,
                        cause = if (target > fromBase) "$orderNum" else "",
                        scoredByError = target == 4 && fromBase in input.scoredByErrorBases
                    )
                )
            }
        }

        addExistingRunner(live.runner3, 3, input.runner3Dest)
        addExistingRunner(live.runner2, 2, input.runner2Dest)
        addExistingRunner(live.runner1, 1, input.runner1Dest)

        // 打者自身
        if (input.batterDest == 0) {
            runningOuts++
            movements.add(
                RunnerMovement(
                    playerId = batterId,
                    fromBase = 0,
                    toBase = 0,
                    isOut = true,
                    outCount = runningOuts,
                    cause = if (input.category == PlayCategory.HIT && (!input.runnerOutSequence.isNullOrBlank() || input.isForceOut)) {
                        formatRunnerOutCause(input.runnerOutSequence, input.isForceOut, symbols)
                    } else {
                        input.detail
                    }
                )
            )
        } else {
            if (input.batterDest == 4) runs++
            val batterCause = if (input.category == PlayCategory.HIT && input.errorFielder != null) {
                "${input.detail}+E${input.errorFielder}"
            } else {
                input.detail
            }
            movements.add(
                RunnerMovement(
                    playerId = batterId,
                    fromBase = 0,
                    toBase = input.batterDest,
                    isOut = false,
                    cause = batterCause,
                    scoredByError = input.batterDest == 4 && 0 in input.scoredByErrorBases
                )
            )
        }

        val a1 = movements.any { !it.isOut && it.toBase == 1 }
        val a2 = movements.any { !it.isOut && it.toBase == 2 }
        val a3 = movements.any { !it.isOut && it.toBase == 3 }

        // ヒット後に打者が次塁を狙って走塁死（batterDest==0）した場合も打席結果は安打として保持する
        val isSafe = input.batterDest > 0 || input.category == PlayCategory.HIT
        val normalizedType = GameStateReducer.normalizePlayResultType(input.detail, isSafe)
        val firstFielder = input.selectedFielders.firstOrNull()
        val sequence = formatPlaySequenceWithDeflections(
            selectedFielders = input.selectedFielders,
            deflectedBoundaryIndices = input.deflectedBoundaryIndices,
            baseCoverSuffix = input.baseCoverSuffix
        )
        val errorFielder = when {
            input.detail == "打撃妨害" -> input.errorFielder ?: firstFielder ?: 2
            normalizedType == "エラー" -> input.errorFielder ?: firstFielder
            else -> input.errorFielder
        }

        val pitchResultLabel = when (input.detail) {
            "四球", "死球", "敬遠", "申告敬遠" -> "ボール"
            "空振り三振", "見逃し三振", "三振", "スリーバント失敗", "振り逃げ(セーフ)", "振り逃げ(アウト)" -> "ストライク"
            else -> "インプレイ"
        }

        val record = PitchRecord(
            id = nextUniqueId(),
            gameId = gameId,
            inning = live.inning,
            isTop = live.isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = live.currentAtBatPitchCount + 1,
            pitchResult = pitchResultLabel,
            playResultType = normalizedType,
            playResultDetail = input.detail,
            fielderInvolved = firstFielder,
            outsBefore = live.outs,
            rbi = input.rbi,
            runsScored = runs,
            runnerStatusBefore = statusBefore,
            runnerStatusAfter = runnerBits(a1, a2, a3),
            playSequence = sequence,
            runnerOutSequence = input.runnerOutSequence?.takeIf { it.isNotBlank() },
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = orderNum,
            pitchSubType = when (input.detail) {
                "見逃し三振" -> PitchRecord.PITCH_SUB_CALLED
                "空振り三振", "振り逃げ(セーフ)", "振り逃げ(アウト)" -> PitchRecord.PITCH_SUB_SWING
                "スリーバント失敗" -> PitchRecord.PITCH_SUB_BUNT_FOUL
                else -> null
            },
            runnerMovements = movements,
            isPitchCounted = input.countAsPitch,
            errorFielder = errorFielder,
            secondaryErrorFielder = input.secondaryErrorFielder?.takeIf { it in 1..9 },
            battedBallType = input.battedBallType,
            hitLocation = input.hitLocation,
            isBuntHit = input.isBuntHit,
            isEarnedRun = resolvePlayResultIsEarnedRun(normalizedType, input, movements),
            isPending = input.isPending,
            memo = input.memo.trim()
        )

        insertPitchRecordAndClearRedoUnlocked(record)
    }

    /**
     * 記録済みプレイの送球経路・コメント・保留状態・走塁種別・打撃結果をあとから修正して上書き保存する
     */
    fun updatePitchRecordDetails(
        record: PitchRecord,
        selectedFielders: List<Int>,
        memo: String,
        isPending: Boolean,
        newRunnerEventDetail: String? = null,
        newPlayResultDetail: String? = null
    ) {
        val updated = applyPlayRecordEdit(
            record = record,
            selectedFielders = selectedFielders,
            memo = memo,
            isPending = isPending,
            newRunnerEventDetail = newRunnerEventDetail,
            newPlayResultDetail = newPlayResultDetail
        )
        viewModelScope.launch {
            recordEditAndClearRedo(before = record, after = updated)
        }
    }

    /**
     * 走塁・盗塁・暴投・牽制死等の記録
     */
    fun recordRunnerEvent(input: RunnerEventInput) {
        viewModelScope.launch {
            recordMutex.withLock {
                recordRunnerEventUnlocked(input)
            }
        }
    }

    private suspend fun recordRunnerEventUnlocked(input: RunnerEventInput) {
        val state = currentSnapshot()
        val live = state.liveState
        val pitcherId = state.currentPitcher?.id ?: -1L
        val statusBefore = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)

        val symbols = ScorebookConfig.symbols
        val normalizedEventName = when {
            input.eventName == "盗塁" && input.errorFielder != null -> "盗塁+送球エラー"
            input.eventName == "挟殺" && input.isRundownErrorSafe -> "挟殺エラー"
            input.eventName == "挟殺" -> "挟殺死"
            else -> input.eventName
        }
        val resolvedErrorFielder = if (normalizedEventName == "挟殺エラー") {
            input.errorFielder ?: extractFielderNumbers(input.playSequence).lastOrNull()
        } else {
            input.errorFielder
        }

        val resolvedSecondaryErrorFielder = input.secondaryErrorFielder?.takeIf {
            it in 1..9 && normalizedEventName in setOf("盗塁+送球エラー", "送球エラー進塁", "けん制悪送球")
        }

        val advanceCauseCode = resolveRunnerEventCauseCode(
            eventName = normalizedEventName,
            errorFielder = resolvedErrorFielder,
            playSequence = input.playSequence,
            isOut = false,
            isForceOut = input.isForceOut,
            symbols = symbols,
            secondaryErrorFielder = resolvedSecondaryErrorFielder
        )
        val outCauseCode = resolveRunnerEventCauseCode(
            eventName = normalizedEventName,
            errorFielder = resolvedErrorFielder,
            playSequence = input.playSequence,
            isOut = true,
            isForceOut = input.isForceOut,
            symbols = symbols,
            secondaryErrorFielder = resolvedSecondaryErrorFielder
        )

        val movements = mutableListOf<RunnerMovement>()
        var runningOuts = live.outs
        var runs = 0

        fun addRunner(playerId: Long?, fromBase: Int, dest: Int?) {
            if (playerId == null) return
            val target = dest ?: fromBase
            if (target == 0) {
                runningOuts++
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = 0,
                        isOut = true,
                        outCount = runningOuts,
                        cause = outCauseCode
                    )
                )
            } else {
                if (target == 4) runs++
                val isTargetRundownStay = normalizedEventName == "挟殺エラー" && playerId == input.targetPlayerId && target >= fromBase
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = target,
                        isOut = false,
                        cause = if (target > fromBase || isTargetRundownStay) advanceCauseCode else ""
                    )
                )
            }
        }

        addRunner(live.runner3, 3, input.runner3Dest)
        addRunner(live.runner2, 2, input.runner2Dest)
        addRunner(live.runner1, 1, input.runner1Dest)

        val a1 = movements.any { !it.isOut && it.toBase == 1 }
        val a2 = movements.any { !it.isOut && it.toBase == 2 }
        val a3 = movements.any { !it.isOut && it.toBase == 3 }
        val hasOut = movements.any { it.isOut }

        val isAccompanyingBallBlocked = input.accompanyingPitch == "ボール" && live.balls >= 3
        val isAccompanyingStrikeBlocked = input.accompanyingPitch == "ストライク" && live.strikes >= 2
        val attachedPitch = when {
            input.accompanyingPitch == "ボール" && !isAccompanyingBallBlocked -> "ボール"
            input.accompanyingPitch == "ストライク" && !isAccompanyingStrikeBlocked -> "ストライク"
            else -> null
        }
        val hasAccompanyingPitch = attachedPitch != null
        val pitchRec = if (attachedPitch != null) {
            PitchRecord(
                id = nextUniqueId(),
                gameId = gameId,
                inning = live.inning,
                isTop = live.isTop,
                batterId = state.currentBatter?.id ?: -1L,
                pitcherId = pitcherId,
                pitchNumberInAtBat = live.currentAtBatPitchCount + 1,
                pitchResult = attachedPitch,
                outsBefore = live.outs,
                rbi = 0,
                runsScored = 0,
                runnerStatusBefore = statusBefore,
                runnerStatusAfter = statusBefore,
                eventType = PitchRecord.EVENT_PITCH,
                battingOrder = state.currentBattingOrderNumber,
                isPitchCounted = true
            )
        } else null

        val countPitchDirectly = !hasAccompanyingPitch && input.addPitchCount
        val firstSeqFielder = extractFielderNumbers(input.playSequence).firstOrNull()
        val record = PitchRecord(
            id = nextUniqueId(),
            gameId = gameId,
            inning = live.inning,
            isTop = live.isTop,
            batterId = input.targetPlayerId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = if (countPitchDirectly) live.currentAtBatPitchCount + 1 else 0,
            pitchResult = "走塁イベント",
            playResultType = if (hasOut) "アウト" else "その他",
            playResultDetail = normalizedEventName,
            fielderInvolved = resolvedErrorFielder ?: firstSeqFielder,
            outsBefore = live.outs,
            rbi = 0,
            runsScored = runs,
            runnerStatusBefore = statusBefore,
            runnerStatusAfter = runnerBits(a1, a2, a3),
            playSequence = input.playSequence?.takeIf { it.isNotBlank() },
            runnerOutSequence = if (hasOut) input.playSequence?.takeIf { it.isNotBlank() } else null,
            eventType = PitchRecord.EVENT_RUNNER,
            battingOrder = input.battingOrderOverride ?: state.currentBattingOrderNumber,
            runnerMovements = movements,
            isPitchCounted = countPitchDirectly,
            errorFielder = resolvedErrorFielder,
            secondaryErrorFielder = resolvedSecondaryErrorFielder,
            isEarnedRun = if (normalizedEventName in setOf("送球エラー進塁", "けん制悪送球", "盗塁+送球エラー", "挟殺エラー", "捕逸")) {
                false
            } else {
                input.isEarnedRun
            },
            isPending = input.isPending,
            memo = buildString {
                val userMemo = input.memo.trim()
                if (resolvedErrorFielder != null && resolvedSecondaryErrorFielder != null) {
                    val chainTag = "E${resolvedErrorFielder}→E${resolvedSecondaryErrorFielder}"
                    append(if (userMemo.isEmpty()) chainTag else "$userMemo ($chainTag)")
                } else {
                    append(userMemo)
                }
            }
        )

        insertPitchRecordAndClearRedoUnlocked(record = record, companionRecord = pitchRec)
    }

    /**
     * 牽制球（セーフ・走者移動なし・投球数非カウント）を記録する
     */
    fun recordPickoffAttempt(base: Int) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val live = state.liveState
                val targetRunnerId = when (base) {
                    1 -> live.runner1
                    2 -> live.runner2
                    3 -> live.runner3
                    else -> null
                } ?: return@withLock

                val pitcherId = state.currentPitcher?.id ?: -1L
                val statusBits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
                val movements = buildList {
                    live.runner3?.let { add(RunnerMovement(it, fromBase = 3, toBase = 3, isOut = false, cause = if (base == 3) "ケ" else "")) }
                    live.runner2?.let { add(RunnerMovement(it, fromBase = 2, toBase = 2, isOut = false, cause = if (base == 2) "ケ" else "")) }
                    live.runner1?.let { add(RunnerMovement(it, fromBase = 1, toBase = 1, isOut = false, cause = if (base == 1) "ケ" else "")) }
                }

                val record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = targetRunnerId,
                    pitcherId = pitcherId,
                    pitchNumberInAtBat = 0,
                    pitchResult = "牽制",
                    playResultType = "その他",
                    playResultDetail = "${base}塁牽制",
                    outsBefore = live.outs,
                    rbi = 0,
                    runsScored = 0,
                    runnerStatusBefore = statusBits,
                    runnerStatusAfter = statusBits,
                    eventType = PitchRecord.EVENT_RUNNER,
                    battingOrder = state.currentBattingOrderNumber,
                    runnerMovements = movements,
                    isPitchCounted = false
                )

                insertPitchRecordAndClearRedoUnlocked(record)
            }
        }
    }

    /**
     * 手動攻守交代（5点チェンジ・特別ルール）
     */
    fun recordManualChange() {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val live = state.liveState
                val nextIsTop = !live.isTop
                val nextInning = if (live.isTop) live.inning else live.inning + 1

                val record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = nextInning,
                    isTop = nextIsTop,
                    batterId = state.currentBatter?.id ?: -1L,
                    pitcherId = state.currentPitcher?.id ?: -1L,
                    pitchNumberInAtBat = 0,
                    pitchResult = "チェンジ",
                    playResultType = "その他",
                    playResultDetail = "攻守交代",
                    runnerStatusBefore = "000",
                    runnerStatusAfter = "000",
                    runsScored = 0,
                    outsBefore = live.outs,
                    eventType = PitchRecord.EVENT_INNING_CHANGE,
                    isPitchCounted = false
                )

                insertPitchRecordAndClearRedoUnlocked(record)
            }
        }
    }

    /**
     * タイブレーク開始（継続打順で直前の打者を塁上に配置し、必要に応じ1アウトを設定）
     */
    fun startTieBreaker(mode: TieBreakerMode) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                val live = state.liveState
                // イニング先頭（0死・走者なし）以外での既存走者・アウト上書きを防止
                if (live.outs != 0 || live.runner1 != null || live.runner2 != null || live.runner3 != null) {
                    return@withLock
                }
                val attackTeamId = if (live.isTop) game.visitorTeamId else game.homeTeamId
                val activeOrder = GameStateReducer.getTeamOrder(state.lineups, attackTeamId)
                if (activeOrder.isEmpty()) return@withLock

                val orderSize = activeOrder.size
                val curIdx = (if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex)
                    .coerceIn(0, activeOrder.lastIndex)
                fun prevPlayerId(offset: Int): Long {
                    val idx = ((curIdx - offset) % orderSize + orderSize) % orderSize
                    return activeOrder[idx].playerId
                }

                val movements = when (mode) {
                    TieBreakerMode.NO_OUT_FIRST_SECOND -> buildList {
                        if (orderSize >= 2) {
                            add(RunnerMovement(playerId = prevPlayerId(2), fromBase = 0, toBase = 2, isOut = false, cause = "TB"))
                        }
                        add(RunnerMovement(playerId = prevPlayerId(1), fromBase = 0, toBase = 1, isOut = false, cause = "TB"))
                    }
                    TieBreakerMode.ONE_OUT_BASES_LOADED -> buildList {
                        if (orderSize >= 3) {
                            add(RunnerMovement(playerId = prevPlayerId(3), fromBase = 0, toBase = 3, isOut = false, cause = "TB"))
                        }
                        if (orderSize >= 2) {
                            add(RunnerMovement(playerId = prevPlayerId(2), fromBase = 0, toBase = 2, isOut = false, cause = "TB"))
                        }
                        add(RunnerMovement(playerId = prevPlayerId(1), fromBase = 0, toBase = 1, isOut = false, cause = "TB"))
                    }
                }
                val a1 = movements.any { it.toBase == 1 }
                val a2 = movements.any { it.toBase == 2 }
                val a3 = movements.any { it.toBase == 3 }
                val record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = state.currentBatter?.id ?: -1L,
                    pitcherId = state.currentPitcher?.id ?: -1L,
                    pitchNumberInAtBat = 0,
                    pitchResult = "走塁イベント",
                    playResultType = "その他",
                    playResultDetail = "タイブレーク配置",
                    outsBefore = live.outs,
                    outsRecorded = 0,
                    rbi = 0,
                    runsScored = 0,
                    runnerStatusBefore = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null),
                    runnerStatusAfter = runnerBits(a1, a2, a3),
                    eventType = PitchRecord.EVENT_RUNNER,
                    battingOrder = state.currentBattingOrderNumber,
                    runnerMovements = movements,
                    isPitchCounted = false,
                    isEarnedRun = false,
                    memo = mode.memoLabel
                )

                insertPitchRecordAndClearRedoUnlocked(record)
            }
        }
    }

    /**
     * 1プレイ戻す（Undo）
     */
    fun undoLastRecord() {
        viewModelScope.launch {
            recordMutex.withLock {
                if (_undoRemaining.value <= 0) return@withLock
                val topEditEntry = _undoStack.value.lastOrNull()?.takeIf { it.previousRecord != null }
                if (topEditEntry != null) {
                    var poppedEdit: UndoEntry? = null
                    _undoStack.update { stack ->
                        val lastEntry = stack.lastOrNull()
                        if (lastEntry != null && lastEntry.previousRecord != null) {
                            poppedEdit = lastEntry
                            stack.dropLast(1)
                        } else {
                            stack
                        }
                    }
                    val editEntry = poppedEdit ?: return@withLock
                    val beforeRecord = editEntry.previousRecord ?: return@withLock
                    hasUserActionOccurred = true
                    _undoRemaining.update { (it - 1).coerceAtLeast(0) }
                    _redoStack.update { (it + editEntry).takeLast(MAX_UNDO_STEPS) }
                    repository.insertPitchRecord(beforeRecord)
                    editEntry.normalizedBefore.forEach { repository.insertPitchRecord(it) }
                    return@withLock
                }

                var poppedEntry: UndoEntry? = null
                _undoStack.update { stack ->
                    val lastEntry = stack.lastOrNull()
                    if (lastEntry != null && lastEntry.previousRecord == null) {
                        poppedEntry = lastEntry
                        stack.dropLast(1)
                    } else {
                        stack
                    }
                }
                val entry = poppedEntry ?: run {
                    val last = repository.pitchRecords.value
                        .filter { it.gameId == gameId }
                        .maxByOrNull { it.id } ?: return@withLock
                    if (last.eventType == PitchRecord.EVENT_SUBSTITUTION || last.pitchResult == "選手交代") {
                        return@withLock
                    }
                    val alreadyUndone = _redoStack.value.any {
                        it.previousRecord == null && it.record.id == last.id
                    }
                    if (alreadyUndone) return@withLock
                    UndoEntry(record = last)
                }
                hasUserActionOccurred = true
                _undoRemaining.update { (it - 1).coerceAtLeast(0) }
                _redoStack.update { (it + entry).takeLast(MAX_UNDO_STEPS) }
                repository.deletePitchRecord(entry.record.id)
                if (entry.companionRecord != null) {
                    repository.deletePitchRecord(entry.companionRecord.id)
                }
                if (entry.lineupsBefore != null) {
                    repository.insertLineups(entry.lineupsBefore)
                }
                if (entry.addedSubstitutions.isNotEmpty()) {
                    repository.deleteSubstitutions(entry.addedSubstitutions.map { it.id })
                }
            }
        }
    }

    /**
     * 戻したプレイを1つやり直す（Redo）
     */
    fun redoLastRecord() {
        viewModelScope.launch {
            recordMutex.withLock {
                var entryToRestore: UndoEntry? = null
                _redoStack.update { stack ->
                    if (stack.isEmpty()) {
                        stack
                    } else {
                        entryToRestore = stack.last()
                        stack.dropLast(1)
                    }
                }
                val restored = entryToRestore ?: return@withLock
                hasUserActionOccurred = true
                _undoStack.update { (it + restored).takeLast(MAX_UNDO_STEPS) }
                _undoRemaining.update { (it + 1).coerceAtMost(MAX_UNDO_STEPS) }
                if (restored.previousRecord != null) {
                    repository.insertPitchRecord(restored.record)
                    restored.normalizedAfter.forEach { repository.insertPitchRecord(it) }
                    return@withLock
                }
                if (restored.lineupsAfter != null) {
                    repository.insertLineups(restored.lineupsAfter)
                }
                if (restored.addedSubstitutions.isNotEmpty()) {
                    repository.insertSubstitutions(restored.addedSubstitutions)
                }
                if (restored.companionRecord != null) {
                    repository.insertPitchRecord(restored.companionRecord)
                }
                repository.insertPitchRecord(restored.record)
            }
        }
    }

    /**
     * 投手交代（スタメン内入れ替え／ベンチからのリリーフ両対応）
     */
    fun substitutePitcher(candidatePlayerId: Long) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                val defenseTeamId = if (state.liveState.isTop) game.homeTeamId else game.visitorTeamId
                val lineups = state.lineups
                val currentPitcherLineup = lineups.find { it.teamId == defenseTeamId && it.position == "ピッチャー" }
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
                    val mapped = lineups.map { l ->
                        when {
                            l.playerId == currentPitcherLineup?.playerId && l.teamId == defenseTeamId ->
                                l.copy(battingOrder = 0, position = "控え")
                            l.playerId == candidatePlayerId && l.teamId == defenseTeamId ->
                                l.copy(battingOrder = newOrder, position = "ピッチャー")
                            else -> l
                        }
                    }
                    if (candidateLineup == null) {
                        mapped + GameLineup(gameId, candidatePlayerId, defenseTeamId, newOrder, "ピッチャー", false)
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
    fun substituteBatter(benchPlayerId: Long) {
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
    fun substituteRunner(baseNumber: Int, benchPlayerId: Long) {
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
    fun quickEditPlayer(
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
                repository.insertPlayer(updatedPlayer)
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
                    }
                }
            }
        }
    }

    /**
     * 試合中・一覧からチームの登録選手（名前・背番号）を直接修正する
     */
    fun updateTeamPlayer(player: Player, newName: String, newUniformNumber: Int) {
        val trimmed = newName.trim().ifBlank { player.name }
        viewModelScope.launch {
            recordMutex.withLock {
                repository.insertPlayer(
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
    fun addBenchPlayerForTeam(teamId: Long, name: String, uniformNumber: Int, isTemporaryTeam: Boolean) {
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
    fun addPlayerAndSubstitute(
        teamId: Long,
        name: String,
        uniformNumber: Int,
        substituteRole: String, // "PITCHER", "BATTER", "RUNNER_1", "RUNNER_2", "RUNNER_3", "BENCH_ONLY"
        isTemporaryTeam: Boolean = true
    ) {
        val state = uiState.value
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

        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                repository.insertPlayer(newPlayer)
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
                val live = state.liveState
                val bits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
                when {
                    substituteRole == "PITCHER" -> {
                        val curPitcher = baseLineups.find { it.teamId == teamId && it.position == "ピッチャー" }
                        val newOrder = curPitcher?.battingOrder ?: 0
                        val updated = baseLineups.map { l ->
                            when {
                                l.playerId == curPitcher?.playerId && l.teamId == teamId ->
                                    l.copy(battingOrder = 0, position = "控え")
                                l.playerId == newPlayerId && l.teamId == teamId ->
                                    l.copy(battingOrder = newOrder, position = "ピッチャー")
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

    /**
     * 試合開始・終了予定時刻を更新する
     */
    fun updateGameTime(startTime: String, scheduledEndTime: String) {
        viewModelScope.launch {
            recordMutex.withLock {
                val latestGame = repository.games.value.find { it.id == gameId }
                    ?: uiState.value.game
                    ?: return@withLock
                repository.insertGame(
                    latestGame.copy(
                        startTime = startTime,
                        scheduledEndTime = scheduledEndTime
                    )
                )
            }
        }
    }

    /**
     * 試合ローカルルール（規定イニング・制限時間・得点交代・打者一巡・球数制限）を永続化する。
     * durationMinutes が変更され startTime が設定済みの場合は scheduledEndTime も同一更新で再計算する。
     */
    fun updateLocalRules(
        maxInnings: Int? = null,
        durationMinutes: Int? = null,
        changeRule5RunsEnabled: Boolean? = null,
        changeRuleRunsLimit: Int? = null,
        clearChangeRuleRunsLimit: Boolean = false,
        batterAroundChangeEnabled: Boolean? = null,
        pitchLimitWarning: Int? = null,
        pitchLimitMax: Int? = null,
        scheduledEndTime: String? = null
    ) {
        viewModelScope.launch {
            recordMutex.withLock {
                val latestGame = repository.games.value.find { it.id == gameId }
                    ?: uiState.value.game
                    ?: return@withLock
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
                repository.insertGame(
                    latestGame.copy(
                        maxInnings = maxInnings ?: latestGame.maxInnings,
                        durationMinutes = nextDuration,
                        changeRule5RunsEnabled = nextRunsLimit == 5,
                        changeRuleRunsLimit = nextRunsLimit,
                        batterAroundChangeEnabled = batterAroundChangeEnabled ?: latestGame.batterAroundChangeEnabled,
                        pitchLimitWarning = pitchLimitWarning ?: latestGame.pitchLimitWarning,
                        pitchLimitMax = pitchLimitMax ?: latestGame.pitchLimitMax,
                        scheduledEndTime = resolvedScheduledEndTime
                    )
                )
            }
        }
    }

    /**
     * 打席途中のファウルフライ落球エラーを記録する（打席・走者は継続し、守備側チーム失策数 E に +1 加算）。
     */
    fun recordFoulFlyDropError(errorFielder: Int, memo: String = "") {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val live = state.liveState
                val pitcherId = state.currentPitcher?.id ?: -1L
                val batterId = state.currentBatter?.id ?: -1L
                val statusBits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
                val validFielder = errorFielder.takeIf { it in 1..9 } ?: 2
                val record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = batterId,
                    pitcherId = pitcherId,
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
                insertPitchRecordAndClearRedoUnlocked(record)
            }
        }
    }

    /**
     * 試合終了を確定する（実際の終了時刻が未設定または再開後の再終了時は現在時刻を記録）
     */
    fun finishGame(endReason: String = "", onFinished: () -> Unit) {
        val game = repository.games.value.find { it.id == gameId } ?: uiState.value.game ?: return
        val resolvedEndTime = if (game.isFinished && game.endTime.isNotBlank()) {
            game.endTime
        } else {
            val cal = java.util.Calendar.getInstance()
            val nowMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            ScoreStatsUtils.formatClockTime(nowMinutes)
        }
        viewModelScope.launch {
            repository.insertGame(
                game.copy(
                    isFinished = true,
                    endReason = endReason.trim(),
                    endTime = resolvedEndTime
                )
            )
            onFinished()
        }
    }

    private fun runnerBits(r1: Boolean, r2: Boolean, r3: Boolean): String {
        return "${if (r1) '1' else '0'}${if (r2) '1' else '0'}${if (r3) '1' else '0'}"
    }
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
