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

class ScoreEntryViewModel(
    internal val repository: DataRepository,
    internal val gameId: Long
) : ViewModel() {

    companion object {
        const val MAX_UNDO_STEPS = 20
    }

    private var lastRecordTimestamp = 0L
    private val _undoStack = MutableStateFlow<List<ScoreUndoEntry>>(emptyList())
    private val _redoStack = MutableStateFlow<List<ScoreUndoEntry>>(emptyList())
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

    internal val recordMutex = Mutex()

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

    internal suspend fun insertPitchRecordAndClearRedoUnlocked(
        record: PitchRecord,
        companionRecord: PitchRecord? = null,
        lineupsBefore: List<GameLineup>? = null,
        lineupsAfter: List<GameLineup>? = null,
        addedSubstitutions: List<GameSubstitution> = emptyList()
    ) {
        hasUserActionOccurred = true
        clearRedoStack()
        val entry = ScoreUndoEntry(
            record = record,
            companionRecord = companionRecord,
            lineupsBefore = lineupsBefore,
            lineupsAfter = lineupsAfter,
            addedSubstitutions = addedSubstitutions
        )
        var isUpdateExisting = false
        _undoStack.update { stack ->
            val existingIdx = stack.indexOfLast { it.record.id == record.id }
            if (existingIdx >= 0 && existingIdx == stack.lastIndex) {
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
        recordEditAndClearRedoUnlocked(before = before, after = after)
    }

    private suspend fun recordEditAndClearRedoUnlocked(
        before: PitchRecord,
        after: PitchRecord
    ) {
        val currentGameRecords = repository.pitchRecords.value.filter { it.gameId == gameId }
        val replacedRecords = currentGameRecords.map { if (it.id == after.id) after else it }
        val impact = PitchRecordEditHelper.normalizeHalfInningAfterEditWithImpact(
            allRecords = replacedRecords,
            inning = after.inning,
            isTop = after.isTop,
            editedRecordId = after.id
        )
        val normalizedChanged = impact.changedRecords
        if (impact.neutralizedCount > 0) {
            AppToast.show("3アウト到達後の後続${impact.neutralizedCount}件を無効化しました")
        }
        val finalAfter = normalizedChanged.find { it.id == after.id } ?: after
        val normalizedAfter = normalizedChanged.filter { it.id != after.id }
        val normalizedBefore = normalizedAfter.mapNotNull { changed ->
            currentGameRecords.find { it.id == changed.id }
        }
        hasUserActionOccurred = true
        clearRedoStack()
        val entry = ScoreUndoEntry(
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
    internal fun nextUniqueId(): Long {
        val now = System.currentTimeMillis()
        val maxExisting = maxOf(
            repository.pitchRecords.value.maxOfOrNull { it.id } ?: 0L,
            repository.substitutions.value.maxOfOrNull { it.id } ?: 0L
        )
        val base = maxOf(now, maxExisting + 1L)
        lastRecordTimestamp = if (base > lastRecordTimestamp) base else lastRecordTimestamp + 1L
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
        undoStack: List<ScoreUndoEntry>,
        redoStack: List<ScoreUndoEntry>,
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

        fun resolvePlayerOrGuest(playerId: Long?, lineupHint: GameLineup? = null): Player? {
            if (playerId == null || playerId == 0L || playerId == -1L) return null
            allPlayers.find { it.id == playerId }?.let { return it }
            val lu = lineupHint?.takeIf { it.playerId == playerId } ?: gameLineups.find { it.playerId == playerId }
            return if (lu != null && (lu.playerId < 0L || lu.guestDisplayName.isNotBlank())) {
                Player(
                    id = lu.playerId,
                    teamId = lu.teamId,
                    name = lu.guestDisplayName.takeIf { it.isNotBlank() } ?: "助っ人",
                    kana = "",
                    defaultUniformNumber = lu.uniformNumber ?: Player.UNIFORM_NUMBER_NONE,
                    throwBat = "右投右打",
                    defaultPosition = lu.position,
                    isActive = true,
                    isTemporary = true
                )
            } else {
                null
            }
        }
        val activeOrder = if (live.isTop) visitorOrder else homeOrder
        val activeIndex = if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex
        val currentBatterLineup = activeOrder.getOrNull(activeIndex)
        val currentBatter = resolvePlayerOrGuest(currentBatterLineup?.playerId, currentBatterLineup)

        val nextIndex = if (activeOrder.isNotEmpty()) (activeIndex + 1) % activeOrder.size else 0
        val nextBatterLineup = activeOrder.getOrNull(nextIndex)
        val nextBatter = resolvePlayerOrGuest(nextBatterLineup?.playerId, nextBatterLineup)

        val defenseTeamId = if (live.isTop) game.homeTeamId else game.visitorTeamId
        val defenseOrder = if (live.isTop) homeOrder else visitorOrder
        val currentPitcherLineup = gameLineups.find { it.teamId == defenseTeamId && it.position == "ピッチャー" }
            ?: defenseOrder.find { it.position == "ピッチャー" }
            ?: defenseOrder.firstOrNull()
        val currentPitcher = resolvePlayerOrGuest(currentPitcherLineup?.playerId, currentPitcherLineup)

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
            runner1Player = resolvePlayerOrGuest(live.runner1),
            runner2Player = resolvePlayerOrGuest(live.runner2),
            runner3Player = resolvePlayerOrGuest(live.runner3),
            canUndo = gameRecords.isNotEmpty() && effectiveUndoRemaining > 0 && (undoStack.isNotEmpty() || canFallbackUndo),
            canRedo = redoStack.isNotEmpty()
        )
    }

    /**
     * recordMutex.withLock 内で常に最新の repository 状態から同期的に計算するスナップショット。
     * ボタン連打時に uiState.value の反映遅れによるレースコンディションを防止する。
     */
    internal fun currentSnapshot(): ScoreEntryUiState = buildUiStateSnapshot(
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
        val undoStack = values[7] as List<ScoreUndoEntry>
        @Suppress("UNCHECKED_CAST")
        val redoStack = values[8] as List<ScoreUndoEntry>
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

    @Suppress("CyclomaticComplexMethod")
    internal suspend fun recordPitchUnlocked(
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
        val batterId = state.currentBatter?.id ?: state.currentBatterLineup?.playerId ?: -1L
        val pitcherId = state.currentPitcher?.id ?: state.currentPitcherLineup?.playerId ?: -1L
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
            isEarnedRun = PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = playResultType,
                playResultDetail = playResultDetail,
                movementCauses = movements.map { it.cause },
                defaultValue = true
            )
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

                val batterId = state.currentBatter?.id ?: state.currentBatterLineup?.playerId ?: -1L
                val pitcherId = state.currentPitcher?.id ?: state.currentPitcherLineup?.playerId ?: -1L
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

    fun recordQuickWalkOrHbp(detail: String) = recordQuickWalkOrHbpImpl(detail)
    fun recordQuickIntentionalWalk() = recordQuickWalkOrHbpImpl("申告敬遠")
    fun recordQuickGroundRuleDouble() = recordQuickGroundRuleDoubleImpl()
    fun recordQuickInfieldFly() = recordQuickInfieldFlyImpl()
    fun recordQuickCatcherInterference() = recordQuickCatcherInterferenceImpl()
    fun recordQuickDroppedThirdStrike(isSafe: Boolean) = recordQuickDroppedThirdStrikeImpl(isSafe)
    fun recordQuickAppealOut(base: Int) = recordQuickAppealOutImpl(base)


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

    @Suppress("CyclomaticComplexMethod")
    internal suspend fun recordPlayResultUnlocked(input: PlayResultInput) {
        val state = currentSnapshot()
        val live = state.liveState
        val hasR1 = live.runner1 != null
        val hasR2 = live.runner2 != null
        val hasR3 = live.runner3 != null
        if (hasRunnerOvertake(
                batterDest = input.batterDest,
                runner1Dest = input.runner1Dest,
                runner2Dest = input.runner2Dest,
                runner3Dest = input.runner3Dest,
                hasRunner1 = hasR1,
                hasRunner2 = hasR2,
                hasRunner3 = hasR3
            )
        ) {
            AppToast.show("走者の追い越しになるため記録できません")
            return
        }
        val newOutsInPlay = countNewOutsInPlay(
            batterDest = input.batterDest,
            hasRunner1 = hasR1,
            runner1Dest = input.runner1Dest,
            hasRunner2 = hasR2,
            runner2Dest = input.runner2Dest,
            hasRunner3 = hasR3,
            runner3Dest = input.runner3Dest
        )
        if (isOutsExceeded(live.outs, newOutsInPlay)) {
            AppToast.show("アウト数が3を超えるため記録できません")
            return
        }
        if (hasInvalidThirdOutRun(
                outsBefore = live.outs,
                batterDest = input.batterDest,
                hasRunner1 = hasR1,
                runner1Dest = input.runner1Dest,
                hasRunner2 = hasR2,
                runner2Dest = input.runner2Dest,
                hasRunner3 = hasR3,
                runner3Dest = input.runner3Dest,
                isForceOut = input.isForceOut,
                detail = input.detail
            )
        ) {
            AppToast.show("第3アウトのフォース／打者アウト時の得点は記録できません")
            return
        }
        val batterId = state.currentBatter?.id ?: state.currentBatterLineup?.playerId ?: -1L
        val pitcherId = state.currentPitcher?.id ?: state.currentPitcherLineup?.playerId ?: -1L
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
            secondaryErrorFielder = input.secondaryErrorFielder?.takeIf {
                it in PlayClassification.validFielderRange(
                    isTeeBall = state.game?.isTeeBall == true,
                    isTossBall = state.game?.isTossBall == true
                )
            },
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
     * 記録済みプレイの保留フラグ（isPending）のみを解除する専用メソッド
     */
    fun clearPendingFlag(record: PitchRecord) {
        viewModelScope.launch {
            recordMutex.withLock {
                val latest = repository.pitchRecords.value
                    .find { it.gameId == gameId && it.id == record.id } ?: return@withLock
                if (!latest.isPending) return@withLock
                recordEditAndClearRedoUnlocked(before = latest, after = latest.copy(isPending = false))
            }
        }
    }

    /**
     * 記録済みプレイの送球経路・コメント・保留状態・走塁種別・打撃結果・打球情報をあとから修正して上書き保存する
     */
    fun updatePitchRecordDetails(
        record: PitchRecord,
        selectedFielders: List<Int>,
        memo: String,
        isPending: Boolean,
        newRunnerEventDetail: String? = null,
        newPlayResultDetail: String? = null,
        battedBallType: String? = null,
        hitLocation: String? = null,
        updateBattedBall: Boolean = false
    ) {
        viewModelScope.launch {
            recordMutex.withLock {
                val latest = repository.pitchRecords.value
                    .find { it.gameId == gameId && it.id == record.id } ?: record
                val game = repository.games.value.find { it.id == gameId }
                val updated = applyPlayRecordEdit(
                    record = latest,
                    selectedFielders = selectedFielders,
                    memo = memo,
                    isPending = isPending,
                    newRunnerEventDetail = newRunnerEventDetail,
                    newPlayResultDetail = newPlayResultDetail,
                    maxFielders = PlayClassification.maxFieldersFor(
                        isTeeBall = game?.isTeeBall == true,
                        isTossBall = game?.isTossBall == true
                    ),
                    battedBallType = if (updateBattedBall) battedBallType else latest.battedBallType,
                    hitLocation = if (updateBattedBall) hitLocation else latest.hitLocation
                )
                recordEditAndClearRedoUnlocked(before = latest, after = updated)
            }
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

    @Suppress("CyclomaticComplexMethod")
    internal suspend fun recordRunnerEventUnlocked(input: RunnerEventInput) {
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
            it in PlayClassification.validFielderRange(
                isTeeBall = state.game?.isTeeBall == true,
                isTossBall = state.game?.isTossBall == true
            ) && normalizedEventName in setOf("盗塁+送球エラー", "送球エラー進塁", "けん制悪送球")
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
        if (isAccompanyingBallBlocked || isAccompanyingStrikeBlocked) {
            com.example.baseballscoresheet.ui.components.AppToast.info("フルカウント上限のため同時投球は記録しませんでした（打席結果から入力してください）")
        }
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
                batterId = state.currentBatter?.id ?: state.currentBatterLineup?.playerId ?: -1L,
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

        val isAccompanyingPitchBlocked = isAccompanyingBallBlocked || isAccompanyingStrikeBlocked
        val countPitchDirectly = !hasAccompanyingPitch && !isAccompanyingPitchBlocked && input.addPitchCount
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
            isEarnedRun = if (normalizedEventName in PlayClassification.RUNNER_UNEARNED_ADVANCE_DETAILS) {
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
                if (nextInning > 30) {
                    AppToast.show("記録可能な上限（30回）に達しています")
                    return@withLock
                }

                val record = PitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = nextInning,
                    isTop = nextIsTop,
                    batterId = state.currentBatter?.id ?: state.currentBatterLineup?.playerId ?: -1L,
                    pitcherId = state.currentPitcher?.id ?: state.currentPitcherLineup?.playerId ?: -1L,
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
        val preset = when (mode) {
            TieBreakerMode.NO_OUT_FIRST_SECOND -> TieBreakerPreset.NO_OUT_FIRST_SECOND
            TieBreakerMode.ONE_OUT_BASES_LOADED -> TieBreakerPreset.ONE_OUT_BASES_LOADED
        }
        startTieBreakerPreset(preset = preset)
    }

    /**
     * タイブレーク開始（プリセットおよび任意打順開始に対応）。
     * 自動配置走者には `isTieBreakerRunner = true` と `cause = "TB"` を付与し、投手の非自責点として管理する。
     */
    fun startTieBreakerPreset(
        preset: TieBreakerPreset,
        customStartBatterIndex: Int? = null,
        customInitialOuts: Int? = null
    ) {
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

                val curIdx = (if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex)
                    .coerceIn(0, activeOrder.lastIndex)
                val effectiveStartIdx = if (preset == TieBreakerPreset.CUSTOM_ORDER && customStartBatterIndex != null) {
                    customStartBatterIndex.coerceIn(0, activeOrder.lastIndex)
                } else {
                    curIdx
                }
                val startLineup = activeOrder[effectiveStartIdx]
                val movements = TieBreakerGuideLogic.buildRunnerMovements(
                    preset = preset,
                    activeOrder = activeOrder,
                    currentBatterIndex = curIdx,
                    customStartBatterIndex = customStartBatterIndex
                )
                val initialOuts = if (preset == TieBreakerPreset.CUSTOM_ORDER && customInitialOuts != null) {
                    customInitialOuts.coerceIn(0, 1)
                } else {
                    preset.initialOuts
                }
                val record = TieBreakerGuideLogic.buildTieBreakerPitchRecord(
                    id = nextUniqueId(),
                    gameId = gameId,
                    inning = live.inning,
                    isTop = live.isTop,
                    batterId = if (preset == TieBreakerPreset.CUSTOM_ORDER) {
                        startLineup.playerId
                    } else {
                        state.currentBatter?.id ?: state.currentBatterLineup?.playerId ?: -1L
                    },
                    pitcherId = state.currentPitcher?.id ?: state.currentPitcherLineup?.playerId ?: -1L,
                    battingOrderNumber = if (preset == TieBreakerPreset.CUSTOM_ORDER) {
                        effectiveStartIdx + 1
                    } else {
                        state.currentBattingOrderNumber
                    },
                    preset = preset,
                    movements = movements,
                    initialOuts = initialOuts,
                    runnerStatusBefore = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
                )

                insertPitchRecordAndClearRedoUnlocked(record)
            }
        }
    }

    fun applyRetroactiveSubstitution(
        request: RetroactiveSubstitutionRequest,
        onComplete: (RetroactiveApplyResult) -> Unit = {}
    ) = viewModelScope.launch {
        recordMutex.withLock {
            val outcome = executeRetroactiveSubstitutionWithAfterSnapshot(repository, request)
            val nextUndo = applyRetroactiveSubstitutionOutcome(outcome, _undoStack.value, MAX_UNDO_STEPS)
            if (nextUndo != null) {
                hasUserActionOccurred = true
                clearRedoStack()
                _undoRemaining.update { (it + 1).coerceAtMost(MAX_UNDO_STEPS) }
                _undoStack.value = nextUndo
            }
            onComplete(outcome.result)
        }
    }

    /** 直前のUndo対象が遡及交代スナップショットかどうかを返す。 */
    fun isTopUndoRetroactive(): Boolean = _undoStack.value.lastOrNull()?.retroactiveSnapshot != null

    /**
     * 1プレイ戻す（Undo）
     */
    fun undoLastRecord() {
        viewModelScope.launch {
            recordMutex.withLock {
                if (_undoRemaining.value <= 0) return@withLock
                val topRetro = _undoStack.value.lastOrNull()?.takeIf { it.retroactiveSnapshot != null }
                val retro = topRetro?.retroactiveSnapshot
                if (topRetro != null && retro != null) {
                    _undoStack.update { it.dropLast(1) }
                    hasUserActionOccurred = true
                    _undoRemaining.update { (it - 1).coerceAtLeast(0) }
                    _redoStack.update { (it + topRetro).takeLast(MAX_UNDO_STEPS) }
                    val restoredCount = retro.pitchRecordsBefore.size
                    val firstRec = retro.pitchRecordsBefore.minWithOrNull(compareBy({ it.inning }, { if (it.isTop) 0 else 1 }, { it.id }))
                    val lastRec = retro.pitchRecordsBefore.maxWithOrNull(compareBy({ it.inning }, { if (it.isTop) 0 else 1 }, { it.id }))
                    restoreRetroactiveSnapshot(repository, retro)
                    val scopeLabel = if (firstRec != null && lastRec != null) {
                        val s = "${firstRec.inning}回${if (firstRec.isTop) "表" else "裏"}"
                        val e = "${lastRec.inning}回${if (lastRec.isTop) "表" else "裏"}"
                        if (s == e) "$s・${restoredCount}件を復元" else "${s}〜${e}・${restoredCount}件を復元"
                    } else {
                        "${restoredCount}件を復元"
                    }
                    com.example.baseballscoresheet.ui.components.AppToast.info("遡及交代を元に戻しました（$scopeLabel）")
                    return@withLock
                }

                val topEditEntry = _undoStack.value.lastOrNull()?.takeIf { it.previousRecord != null }
                if (topEditEntry != null) {
                    var poppedEdit: ScoreUndoEntry? = null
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
                    com.example.baseballscoresheet.ui.components.AppToast.info("編集を元に戻しました")
                    return@withLock
                }

                var poppedEntry: ScoreUndoEntry? = null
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
                    ScoreUndoEntry(record = last)
                }
                hasUserActionOccurred = true
                _undoRemaining.update { (it - 1).coerceAtLeast(0) }
                _redoStack.update { (it + entry).takeLast(MAX_UNDO_STEPS) }
                repository.deletePitchRecord(entry.record.id)
                if (entry.companionRecord != null) {
                    repository.deletePitchRecord(entry.companionRecord.id)
                }
                if (entry.lineupsBefore != null) {
                    val game = repository.games.value.find { it.id == gameId }
                    if (game != null) {
                        repository.insertTeamLineups(
                            gameId = game.id,
                            teamId = game.visitorTeamId,
                            teamLineups = entry.lineupsBefore.filter { it.teamId == game.visitorTeamId }
                        )
                        repository.insertTeamLineups(
                            gameId = game.id,
                            teamId = game.homeTeamId,
                            teamLineups = entry.lineupsBefore.filter { it.teamId == game.homeTeamId }
                        )
                    } else {
                        repository.insertLineups(entry.lineupsBefore)
                    }
                }
                if (entry.addedSubstitutions.isNotEmpty()) {
                    repository.deleteSubstitutions(entry.addedSubstitutions.map { it.id })
                }
                com.example.baseballscoresheet.ui.components.AppToast.info("直前の記録を元に戻しました")
            }
        }
    }

    /**
     * 戻したプレイを1つやり直す（Redo）
     */
    fun redoLastRecord() {
        viewModelScope.launch {
            recordMutex.withLock {
                var entryToRestore: ScoreUndoEntry? = null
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
                val retroAfter = restored.retroactiveAfterSnapshot
                if (retroAfter != null) {
                    restoreRetroactiveSnapshot(repository, retroAfter)
                    return@withLock
                }
                if (restored.previousRecord != null) {
                    repository.insertPitchRecord(restored.record)
                    restored.normalizedAfter.forEach { repository.insertPitchRecord(it) }
                    return@withLock
                }
                if (restored.lineupsAfter != null) {
                    val game = repository.games.value.find { it.id == gameId }
                    if (game != null) {
                        repository.insertTeamLineups(
                            gameId = game.id,
                            teamId = game.visitorTeamId,
                            teamLineups = restored.lineupsAfter.filter { it.teamId == game.visitorTeamId }
                        )
                        repository.insertTeamLineups(
                            gameId = game.id,
                            teamId = game.homeTeamId,
                            teamLineups = restored.lineupsAfter.filter { it.teamId == game.homeTeamId }
                        )
                    } else {
                        repository.insertLineups(restored.lineupsAfter)
                    }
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

    fun substitutePitcher(candidatePlayerId: Long) = substitutePitcherImpl(candidatePlayerId)
    fun substituteBatter(benchPlayerId: Long) = substituteBatterImpl(benchPlayerId)
    fun substituteRunner(baseNumber: Int, benchPlayerId: Long) = substituteRunnerImpl(baseNumber, benchPlayerId)
    fun quickEditPlayer(player: Player, newName: String, newUniformNumber: Int, newPosition: String? = null) =
        quickEditPlayerImpl(player, newName, newUniformNumber, newPosition)
    fun updateTeamPlayer(player: Player, newName: String, newUniformNumber: Int) =
        updateTeamPlayerImpl(player, newName, newUniformNumber)
    fun addBenchPlayerForTeam(teamId: Long, name: String, uniformNumber: Int, isTemporaryTeam: Boolean) =
        addBenchPlayerForTeamImpl(teamId, name, uniformNumber, isTemporaryTeam)
    fun addPlayerAndSubstitute(
        teamId: Long,
        name: String,
        uniformNumber: Int,
        substituteRole: String,
        isTemporaryTeam: Boolean = true
    ) = addPlayerAndSubstituteImpl(teamId, name, uniformNumber, substituteRole, isTemporaryTeam)


    /**
     * 試合開始・終了予定時刻を更新する
     */
    fun updateGameTime(startTime: String, scheduledEndTime: String) = viewModelScope.launch {
        recordMutex.withLock {
            val latestGame = repository.games.value.find { it.id == gameId } ?: uiState.value.game ?: return@withLock
            repository.insertGame(latestGame.copy(startTime = startTime, scheduledEndTime = scheduledEndTime))
        }
    }

    /**
     * 試合ローカルルール（規定イニング・制限時間・得点交代・打者一巡・球数制限）を永続化する。
     * durationMinutes が変更され startTime が設定済みの場合は scheduledEndTime も同一更新で再計算する。
     */
    fun updateLocalRules(
        maxInnings: Int? = null, durationMinutes: Int? = null,
        changeRule5RunsEnabled: Boolean? = null, changeRuleRunsLimit: Int? = null,
        clearChangeRuleRunsLimit: Boolean = false, batterAroundChangeEnabled: Boolean? = null,
        pitchLimitWarning: Int? = null, pitchLimitMax: Int? = null, scheduledEndTime: String? = null
    ) = viewModelScope.launch {
        recordMutex.withLock {
            val latestGame = repository.games.value.find { it.id == gameId } ?: uiState.value.game ?: return@withLock
            repository.insertGame(
                applyLocalRulesToGame(
                    latestGame, maxInnings, durationMinutes, changeRule5RunsEnabled,
                    changeRuleRunsLimit, clearChangeRuleRunsLimit, batterAroundChangeEnabled,
                    pitchLimitWarning, pitchLimitMax, scheduledEndTime
                )
            )
        }
    }

    /** 打席途中のファウルフライ落球エラーを記録する（守備側チーム失策数 E に +1 加算）。 */
    fun recordFoulFlyDropError(errorFielder: Int, memo: String = "") = viewModelScope.launch {
        recordMutex.withLock {
            val state = currentSnapshot()
            val live = state.liveState
            val statusBits = runnerBits(live.runner1 != null, live.runner2 != null, live.runner3 != null)
            val record = buildFoulFlyDropErrorRecord(nextUniqueId(), gameId, state, errorFielder, statusBits, memo)
            insertPitchRecordAndClearRedoUnlocked(record)
        }
    }

    private var isFinishingGame = false

    /** 試合終了を確定する（実際の終了時刻が未設定または再開後の再終了時は現在時刻を記録）。 */
    fun finishGame(endReason: String = "", onFinished: () -> Unit) = viewModelScope.launch {
        var didAcquireFinish = false
        try {
            recordMutex.withLock {
                if (isFinishingGame) return@withLock
                val game = repository.games.value.find { it.id == gameId } ?: uiState.value.game ?: return@withLock
                if (game.isFinished) return@withLock
                isFinishingGame = true
                didAcquireFinish = true
                val resolvedEndTime = if (game.endTime.isNotBlank()) {
                    game.endTime
                } else {
                    val cal = java.util.Calendar.getInstance()
                    val nowMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
                    ScoreStatsUtils.formatClockTime(nowMinutes)
                }
                repository.insertGame(game.copy(isFinished = true, endReason = endReason.trim(), endTime = resolvedEndTime))
                onFinished()
            }
        } finally {
            if (didAcquireFinish) {
                isFinishingGame = false
            }
        }
    }

    internal fun runnerBits(r1: Boolean, r2: Boolean, r3: Boolean): String =
        "${if (r1) '1' else '0'}${if (r2) '1' else '0'}${if (r3) '1' else '0'}"
}
