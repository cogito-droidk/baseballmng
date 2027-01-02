package com.example.baseballscoresheet.ui.score

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class FastTranscribeUiState(
    val isLoading: Boolean = true,
    val game: Game? = null,
    val visitorTeam: Team? = null,
    val homeTeam: Team? = null,
    val allPlayers: List<Player> = emptyList(),
    val lineups: List<GameLineup> = emptyList(),
    val substitutions: List<GameSubstitution> = emptyList(),
    val pitchRecords: List<PitchRecord> = emptyList(),
    val liveState: LiveGameState = LiveGameState(),
    val visitorOrder: List<GameLineup> = emptyList(),
    val homeOrder: List<GameLineup> = emptyList(),
    val currentBatter: Player? = null,
    val currentBattingOrderNumber: Int = 1,
    val currentPitcher: Player? = null,
    val lastAtBatRecord: PitchRecord? = null,
    val lastLogSummary: String = "",
    val canUndo: Boolean = false
) {
    val activeOrder: List<GameLineup>
        get() = if (liveState.isTop) visitorOrder else homeOrder

    val activeTeamId: Long
        get() = game?.let { if (liveState.isTop) it.visitorTeamId else it.homeTeamId } ?: -1L

    val defenseTeamId: Long
        get() = game?.let { if (liveState.isTop) it.homeTeamId else it.visitorTeamId } ?: -1L
}

class FastTranscribeViewModel(
    private val repository: DataRepository,
    private val gameId: Long
) : ViewModel() {

    private var lastId = 0L
    private val recordMutex = Mutex()
    private val _undoStack = MutableStateFlow<List<FastTranscribeUndoEntry>>(emptyList())
    private val _lastLog = MutableStateFlow("")

    init {
        viewModelScope.launch {
            val game = repository.games.value.find { it.id == gameId } ?: return@launch
            val hasStaleEndMeta = game.endTime.isNotBlank() || game.endReason.isNotBlank()
            if (!game.isFinished && hasStaleEndMeta) {
                repository.insertGame(game.copy(endTime = "", endReason = ""))
            }
        }
    }

    @Synchronized
    private fun nextUniqueId(): Long {
        val now = System.currentTimeMillis()
        val maxPitchId = repository.pitchRecords.value.maxOfOrNull { it.id } ?: 0L
        val maxSubId = repository.substitutions.value.maxOfOrNull { it.id } ?: 0L
        val floor = maxOf(lastId, now, maxPitchId, maxSubId)
        lastId = floor + 1L
        return lastId
    }

    val uiState: StateFlow<FastTranscribeUiState> = combine(
        repository.games,
        repository.teams,
        repository.players,
        repository.lineups,
        repository.substitutions,
        repository.pitchRecords,
        _undoStack,
        _lastLog
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val games = values[0] as List<Game>
        @Suppress("UNCHECKED_CAST")
        val teams = values[1] as List<Team>
        @Suppress("UNCHECKED_CAST")
        val players = values[2] as List<Player>
        @Suppress("UNCHECKED_CAST")
        val allLineups = values[3] as List<GameLineup>
        @Suppress("UNCHECKED_CAST")
        val allSubs = values[4] as List<GameSubstitution>
        @Suppress("UNCHECKED_CAST")
        val allRecords = values[5] as List<PitchRecord>
        @Suppress("UNCHECKED_CAST")
        val undoStack = values[6] as List<FastTranscribeUndoEntry>
        val lastLog = values[7] as String

        val game = games.find { it.id == gameId }
            ?: return@combine FastTranscribeUiState(isLoading = false, game = null)

        buildSnapshot(
            game = game,
            teams = teams,
            players = players,
            allLineups = allLineups,
            allSubs = allSubs,
            allRecords = allRecords,
            undoStack = undoStack,
            lastLog = lastLog
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FastTranscribeUiState(isLoading = true)
    )

    private fun buildSnapshot(
        game: Game,
        teams: List<Team>,
        players: List<Player>,
        allLineups: List<GameLineup>,
        allSubs: List<GameSubstitution>,
        allRecords: List<PitchRecord>,
        undoStack: List<FastTranscribeUndoEntry>,
        lastLog: String
    ): FastTranscribeUiState {
        val gameLineups = allLineups.filter { it.gameId == gameId }
        val gameSubs = allSubs.filter { it.gameId == gameId }
        val gameRecords = allRecords.filter { it.gameId == gameId }.sortedBy { it.id }

        val live = GameStateReducer.reduceGameState(game, gameLineups, gameRecords)
        val visitorOrder = GameStateReducer.getTeamOrder(gameLineups, game.visitorTeamId)
        val homeOrder = GameStateReducer.getTeamOrder(gameLineups, game.homeTeamId)

        fun resolvePlayerOrGuest(playerId: Long?, lineupHint: GameLineup? = null): Player? {
            if (playerId == null || playerId == 0L || playerId == -1L) return null
            players.find { it.id == playerId }?.let { return it }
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
        val batterLineup = activeOrder.getOrNull(activeIndex)
        val currentBatter = resolvePlayerOrGuest(batterLineup?.playerId, batterLineup)
        val orderNum = batterLineup?.battingOrder ?: (activeIndex + 1)

        val defenseTeamId = if (live.isTop) game.homeTeamId else game.visitorTeamId
        val defenseOrder = if (live.isTop) homeOrder else visitorOrder
        val pitcherLineup = gameLineups.find { it.teamId == defenseTeamId && it.position == "ピッチャー" }
            ?: defenseOrder.find { it.position == "ピッチャー" }
            ?: defenseOrder.firstOrNull()
        val currentPitcher = resolvePlayerOrGuest(pitcherLineup?.playerId, pitcherLineup)

        val lastRealRecord = gameRecords.lastOrNull {
            it.playResultDetail != FastTranscribeEngine.PITCH_SUPPLEMENT_DETAIL
        }
        val lastAtBat = lastRealRecord?.takeIf {
            GameStateReducer.resolveEventType(it) == PitchRecord.EVENT_AT_BAT
        }

        val computedLog = lastLog.ifBlank {
            lastRealRecord?.let { formatRecordSummary(it, players, includeInning = true) }.orEmpty()
        }

        return FastTranscribeUiState(
            isLoading = false,
            game = game,
            visitorTeam = teams.find { it.id == game.visitorTeamId },
            homeTeam = teams.find { it.id == game.homeTeamId },
            allPlayers = players,
            lineups = gameLineups,
            substitutions = gameSubs,
            pitchRecords = gameRecords,
            liveState = live,
            visitorOrder = visitorOrder,
            homeOrder = homeOrder,
            currentBatter = currentBatter,
            currentBattingOrderNumber = orderNum,
            currentPitcher = currentPitcher,
            lastAtBatRecord = lastAtBat,
            lastLogSummary = computedLog,
            canUndo = undoStack.isNotEmpty() || gameRecords.isNotEmpty()
        )
    }

    private fun currentSnapshot(): FastTranscribeUiState {
        val game = repository.games.value.find { it.id == gameId }
            ?: return FastTranscribeUiState(isLoading = false, game = null)
        return buildSnapshot(
            game = game,
            teams = repository.teams.value,
            players = repository.players.value,
            allLineups = repository.lineups.value,
            allSubs = repository.substitutions.value,
            allRecords = repository.pitchRecords.value,
            undoStack = _undoStack.value,
            lastLog = _lastLog.value
        )
    }

    fun recordAtBat(
        kind: FastTranscribeAtBatKind,
        direction: FastTranscribeDirection?
    ) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                if (game.isFinished) return@withLock
                val batterId = state.currentBatter?.id ?: -1L
                val pitcherId = state.currentPitcher?.id ?: -1L
                val rec = FastTranscribeEngine.buildAtBatRecord(
                    id = nextUniqueId(),
                    gameId = game.id,
                    liveState = state.liveState,
                    batterId = batterId,
                    pitcherId = pitcherId,
                    battingOrder = state.currentBattingOrderNumber,
                    kind = kind,
                    direction = direction,
                    countAsPitch = false
                )
                repository.insertPitchRecord(rec)
                _undoStack.update { (it + FastTranscribeUndoEntry(insertedRecords = listOf(rec))).takeLast(30) }
                _lastLog.value = formatRecordSummary(rec, state.allPlayers, includeInning = true)
            }
        }
    }

    fun recordRunnerEvent(
        eventKind: FastTranscribeRunnerEventKind,
        targetBase: Int?
    ) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                if (game.isFinished) return@withLock
                val pitcherId = state.currentPitcher?.id ?: -1L
                val rec = FastTranscribeEngine.buildRunnerEventRecord(
                    id = nextUniqueId(),
                    gameId = game.id,
                    liveState = state.liveState,
                    pitcherId = pitcherId,
                    currentBattingOrder = state.currentBattingOrderNumber,
                    eventKind = eventKind,
                    targetBase = targetBase
                ) ?: return@withLock
                repository.insertPitchRecord(rec)
                _undoStack.update { (it + FastTranscribeUndoEntry(insertedRecords = listOf(rec))).takeLast(30) }
                _lastLog.value = formatRecordSummary(rec, state.allPlayers, includeInning = true)
            }
        }
    }

    fun adjustPreviousAtBat(adjustKind: FastTranscribeAdvanceAdjustKind) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                if (state.game?.isFinished == true) return@withLock
                val prev = state.lastAtBatRecord ?: return@withLock
                val updated = FastTranscribeEngine.adjustPreviousAtBatRecord(prev, adjustKind) ?: return@withLock
                val replaced = state.pitchRecords.map { if (it.id == updated.id) updated else it }
                val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
                    allRecords = replaced,
                    inning = updated.inning,
                    isTop = updated.isTop,
                    editedRecordId = updated.id
                )
                val normalizedAfter = normalized.filter { it.id != updated.id }
                val normalizedBefore = normalizedAfter.mapNotNull { changed ->
                    state.pitchRecords.find { it.id == changed.id }
                }
                repository.insertPitchRecord(updated)
                normalizedAfter.forEach { repository.insertPitchRecord(it) }
                _undoStack.update {
                    (it + FastTranscribeUndoEntry(
                        previousRecord = prev,
                        updatedRecord = updated,
                        normalizedBefore = normalizedBefore
                    )).takeLast(30)
                }
                _lastLog.value = "${adjustKind.label}: ${formatRecordSummary(updated, state.allPlayers, includeInning = true)}"
            }
        }
    }

    fun applySubstitution(
        subType: FastTranscribeSubstitutionType,
        teamId: Long,
        outPlayerId: Long,
        inPlayerId: Long,
        newPosition: String? = null,
        subBase: Int? = null,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            var applied = false
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                if (game.isFinished) return@withLock
                val beforeLineups = state.lineups
                val result = FastTranscribeEngine.buildSubstitution(
                    recordId = nextUniqueId(),
                    subId = nextUniqueId(),
                    game = game,
                    lineups = beforeLineups,
                    liveState = state.liveState,
                    subType = subType,
                    teamId = teamId,
                    outPlayerId = outPlayerId,
                    inPlayerId = inPlayerId,
                    newPosition = newPosition,
                    subBase = subBase,
                    currentPitcherId = state.currentPitcher?.id ?: outPlayerId
                ) ?: return@withLock

                repository.insertTeamLineups(
                    gameId = game.id,
                    teamId = teamId,
                    teamLineups = result.updatedLineups.filter { it.teamId == teamId }
                )
                repository.insertSubstitution(result.substitution)
                repository.insertPitchRecord(result.record)
                _undoStack.update {
                    (it + FastTranscribeUndoEntry(
                        insertedRecords = listOf(result.record),
                        lineupsBefore = beforeLineups,
                        lineupsAfter = result.updatedLineups,
                        addedSubstitution = result.substitution
                    )).takeLast(30)
                }
                _lastLog.value = formatRecordSummary(result.record, state.allPlayers, includeInning = true)
                applied = true
            }
            onResult(applied)
        }
    }

    fun applyPitchSupplement(
        mode: FastTranscribePitchSupplementMode,
        pitcherId: Long,
        inning: Int,
        isTop: Boolean,
        targetPitchCount: Int,
        onResult: (Int) -> Unit = {}
    ) {
        if (mode == FastTranscribePitchSupplementMode.OMIT || !GameStateReducer.isValidPlayerId(pitcherId)) {
            onResult(0)
            return
        }
        viewModelScope.launch {
            var addedCount = 0
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                if (game.isFinished) return@withLock
                val existingCounted = state.pitchRecords.count { rec ->
                    rec.pitcherId == pitcherId &&
                        PlayClassification.isCountedPitch(rec) &&
                        (mode == FastTranscribePitchSupplementMode.GAME_TOTAL || (rec.inning == inning && rec.isTop == isTop))
                }
                val startId = nextUniqueId()
                val supplements = FastTranscribeEngine.buildPitchSupplementRecords(
                    startId = startId,
                    gameId = game.id,
                    inning = inning,
                    isTop = isTop,
                    pitcherId = pitcherId,
                    targetPitchCount = targetPitchCount,
                    existingCountedPitches = existingCounted
                )
                if (supplements.isEmpty()) return@withLock
                lastId = maxOf(lastId, supplements.maxOf { it.id })
                supplements.forEach { repository.insertPitchRecord(it) }
                _undoStack.update {
                    (it + FastTranscribeUndoEntry(insertedRecords = supplements)).takeLast(30)
                }
                addedCount = supplements.size
                _lastLog.value = "投球数補完: +${supplements.size}球（計 ${existingCounted + supplements.size}球）"
            }
            onResult(addedCount)
        }
    }

    fun recordManualChange(onBlocked: (String) -> Unit = {}) {
        viewModelScope.launch {
            var blockedMessage: String? = null
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                if (game.isFinished) return@withLock
                val nextInning = if (state.liveState.isTop) state.liveState.inning else state.liveState.inning + 1
                if (nextInning > 30) {
                    blockedMessage = "記録可能な上限（30回）に達しています"
                    return@withLock
                }
                val rec = FastTranscribeEngine.buildManualChangeRecord(
                    id = nextUniqueId(),
                    gameId = game.id,
                    liveState = state.liveState,
                    batterId = state.currentBatter?.id ?: -1L,
                    pitcherId = state.currentPitcher?.id ?: -1L
                )
                repository.insertPitchRecord(rec)
                _undoStack.update { (it + FastTranscribeUndoEntry(insertedRecords = listOf(rec))).takeLast(30) }
                _lastLog.value = "強制チェンジ（${nextInning}回${if (rec.isTop) "表" else "裏"}へ）"
            }
            blockedMessage?.let(onBlocked)
        }
    }

    fun applyTieBreaker(
        mode: FastTranscribeTieBreakerMode,
        onApplied: () -> Unit = {},
        onBlocked: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            var applied = false
            var blockedMessage: String? = null
            recordMutex.withLock {
                val state = currentSnapshot()
                val game = state.game ?: return@withLock
                if (game.isFinished) {
                    blockedMessage = "終了済みの試合には配置できません"
                    return@withLock
                }
                if (state.liveState.outs != 0) {
                    blockedMessage = "タイブレーク配置は無死のときのみ適用できます"
                    return@withLock
                }
                val hasExistingRunner = state.liveState.runner1 != null ||
                    state.liveState.runner2 != null ||
                    state.liveState.runner3 != null
                if (hasExistingRunner) {
                    blockedMessage = "走者がいるためタイブレーク配置できません"
                    return@withLock
                }
                val alreadyAppliedInHalf = state.pitchRecords.any { rec ->
                    rec.inning == state.liveState.inning &&
                        rec.isTop == state.liveState.isTop &&
                        PlayClassification.isTieBreakerRecord(rec)
                }
                if (alreadyAppliedInHalf) {
                    blockedMessage = "この回はすでにタイブレーク配置済みです"
                    return@withLock
                }
                val order = state.activeOrder
                if (order.size < mode.runnerBases.size) {
                    blockedMessage = "タイブレーク配置に必要な打順人数が不足しています"
                    return@withLock
                }
                val currentIdx = if (state.liveState.isTop) {
                    state.liveState.visitorBatterIndex
                } else {
                    state.liveState.homeBatterIndex
                }
                val usedPlayerIds = mutableSetOf<Long>()
                val runnerMap = linkedMapOf<Int, Long>()
                mode.runnerBases.sorted().forEachIndexed { offset, base ->
                    val prevIdx = ((currentIdx - 1 - offset) % order.size + order.size) % order.size
                    val candidateId = order[prevIdx].playerId
                    if (GameStateReducer.isValidPlayerId(candidateId) && usedPlayerIds.add(candidateId)) {
                        runnerMap[base] = candidateId
                    }
                }
                if (runnerMap.size != mode.runnerBases.size) {
                    blockedMessage = "同一走者が重複するためタイブレーク配置できません"
                    return@withLock
                }
                val rec = FastTranscribeEngine.buildTieBreakerRecord(
                    id = nextUniqueId(),
                    gameId = game.id,
                    liveState = state.liveState,
                    pitcherId = state.currentPitcher?.id ?: -1L,
                    currentBattingOrder = state.currentBattingOrderNumber,
                    mode = mode,
                    runnerPlayerIds = runnerMap
                )
                repository.insertPitchRecord(rec)
                _undoStack.update { (it + FastTranscribeUndoEntry(insertedRecords = listOf(rec))).takeLast(30) }
                _lastLog.value = "タイブレーク配置（${mode.label}）"
                applied = true
            }
            if (applied) {
                onApplied()
            } else {
                blockedMessage?.let(onBlocked)
            }
        }
    }

    fun deletePitchRecord(record: PitchRecord) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                if (state.game?.isFinished == true) return@withLock
                if (GameStateReducer.resolveEventType(record) == PitchRecord.EVENT_SUBSTITUTION) {
                    _lastLog.value = "交代記録は履歴削除できません（Undoまたは交代メニューから修正してください）"
                    return@withLock
                }
                val siblingPitches = findPrecedingUnfinishedPitches(
                    allRecords = repository.pitchRecords.value.filter { it.gameId == gameId },
                    target = record
                )
                repository.deletePitchRecord(record.id)
                siblingPitches.forEach { repository.deletePitchRecord(it.id) }
                val deletedIds = (siblingPitches.map { it.id } + record.id).toSet()
                val remaining = repository.pitchRecords.value.filter { it.gameId == gameId && it.id !in deletedIds }
                val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
                    allRecords = remaining,
                    inning = record.inning,
                    isTop = record.isTop
                )
                normalized.forEach { repository.insertPitchRecord(it) }
                _undoStack.value = emptyList()
                _lastLog.value = "記録を削除しました"
            }
        }
    }

    fun updatePitchRecordDetails(
        record: PitchRecord,
        selectedFielders: List<Int>,
        memo: String,
        isPending: Boolean,
        newRunnerEventDetail: String? = null,
        newPlayResultDetail: String? = null
    ) {
        viewModelScope.launch {
            recordMutex.withLock {
                val state = currentSnapshot()
                if (state.game?.isFinished == true) return@withLock
                val updated = applyPlayRecordEdit(
                    record = record,
                    selectedFielders = selectedFielders,
                    memo = memo,
                    isPending = isPending,
                    newRunnerEventDetail = newRunnerEventDetail,
                    newPlayResultDetail = newPlayResultDetail,
                    maxFielders = PlayClassification.maxFieldersFor(
                        isTeeBall = state.game?.isTeeBall == true,
                        isTossBall = state.game?.isTossBall == true
                    )
                )
                val currentRecords = repository.pitchRecords.value.filter { it.gameId == gameId }
                val replaced = currentRecords.map { if (it.id == updated.id) updated else it }
                val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
                    allRecords = replaced,
                    inning = updated.inning,
                    isTop = updated.isTop,
                    editedRecordId = updated.id
                )
                val finalAfter = normalized.find { it.id == updated.id } ?: updated
                repository.insertPitchRecord(finalAfter)
                normalized.filter { it.id != finalAfter.id }.forEach { repository.insertPitchRecord(it) }
                val isStructuralChange = record.playResultDetail != finalAfter.playResultDetail ||
                    record.outsRecorded != finalAfter.outsRecorded ||
                    record.runsScored != finalAfter.runsScored
                if (isStructuralChange) {
                    _undoStack.value = emptyList()
                }
                _lastLog.value = "修正保存: ${formatRecordSummary(finalAfter, state.allPlayers, includeInning = true)}"
            }
        }
    }

    fun undo(onResult: (String) -> Unit = {}) {
        viewModelScope.launch {
            var message = "取り消せる操作がありません"
            recordMutex.withLock {
                val state = currentSnapshot()
                if (state.game?.isFinished == true) return@withLock
                val entry = _undoStack.value.lastOrNull()
                if (entry == null) {
                    val lastRecord = state.pitchRecords.lastOrNull()
                    if (lastRecord != null) {
                        when {
                            GameStateReducer.resolveEventType(lastRecord) == PitchRecord.EVENT_SUBSTITUTION -> {
                                message = "再入場後の交代記録は取り消せません（交代メニューから再修正してください）"
                                _lastLog.value = message
                            }
                            lastRecord.playResultDetail == FastTranscribeEngine.PITCH_SUPPLEMENT_DETAIL -> {
                                val toDelete = state.pitchRecords.takeLastWhile { rec ->
                                    rec.playResultDetail == FastTranscribeEngine.PITCH_SUPPLEMENT_DETAIL &&
                                        rec.pitcherId == lastRecord.pitcherId &&
                                        rec.inning == lastRecord.inning &&
                                        rec.isTop == lastRecord.isTop
                                }
                                toDelete.forEach { repository.deletePitchRecord(it.id) }
                                message = "投球数補完（${toDelete.size}球）を取り消しました"
                                _lastLog.value = message
                            }
                            else -> {
                                val siblingPitches = findPrecedingUnfinishedPitches(state.pitchRecords, lastRecord)
                                repository.deletePitchRecord(lastRecord.id)
                                siblingPitches.forEach { repository.deletePitchRecord(it.id) }
                                val deletedIds = (siblingPitches.map { it.id } + lastRecord.id).toSet()
                                val remaining = state.pitchRecords.filter { it.id !in deletedIds }
                                val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
                                    allRecords = remaining,
                                    inning = lastRecord.inning,
                                    isTop = lastRecord.isTop
                                )
                                normalized.forEach { repository.insertPitchRecord(it) }
                                message = "直前の操作を取り消しました"
                                _lastLog.value = message
                            }
                        }
                    }
                    onResult(message)
                    return@withLock
                }
                _undoStack.update { it.dropLast(1) }

                entry.previousRecord?.let { prev ->
                    repository.insertPitchRecord(prev)
                }
                entry.normalizedBefore.forEach { prev ->
                    repository.insertPitchRecord(prev)
                }
                entry.insertedRecords.forEach { rec ->
                    repository.deletePitchRecord(rec.id)
                }
                entry.addedSubstitution?.let { sub ->
                    repository.deleteSubstitutions(listOf(sub.id))
                }
                entry.lineupsBefore?.let { prevLineups ->
                    val game = state.game
                    if (game != null) {
                        repository.insertTeamLineups(
                            gameId = game.id,
                            teamId = game.visitorTeamId,
                            teamLineups = prevLineups.filter { it.teamId == game.visitorTeamId }
                        )
                        repository.insertTeamLineups(
                            gameId = game.id,
                            teamId = game.homeTeamId,
                            teamLineups = prevLineups.filter { it.teamId == game.homeTeamId }
                        )
                    }
                }
                message = "直前の操作を取り消しました"
                _lastLog.value = message
            }
            onResult(message)
        }
    }

    @Volatile
    private var isFinishingGame = false

    fun finishGame(
        endReason: String = "",
        onFinished: (Long) -> Unit,
        onBlocked: () -> Unit = {}
    ) {
        if (isFinishingGame) {
            onBlocked()
            return
        }
        viewModelScope.launch {
            var finishedId: Long? = null
            var didAcquireFinish = false
            try {
                recordMutex.withLock {
                    if (isFinishingGame) return@withLock
                    val game = repository.games.value.find { it.id == gameId } ?: return@withLock
                    if (game.isFinished) return@withLock
                    isFinishingGame = true
                    didAcquireFinish = true
                    val resolvedEndTime = game.endTime.ifBlank {
                        val cal = java.util.Calendar.getInstance()
                        String.format(
                            java.util.Locale.US,
                            "%02d:%02d",
                            cal.get(java.util.Calendar.HOUR_OF_DAY),
                            cal.get(java.util.Calendar.MINUTE)
                        )
                    }
                    repository.insertGame(
                        game.copy(
                            isFinished = true,
                            endReason = endReason.trim(),
                            endTime = resolvedEndTime
                        )
                    )
                    finishedId = game.id
                }
            } finally {
                if (didAcquireFinish) {
                    isFinishingGame = false
                }
                if (finishedId == null) {
                    onBlocked()
                }
            }
            finishedId?.let(onFinished)
        }
    }

    private fun findPrecedingUnfinishedPitches(
        allRecords: List<PitchRecord>,
        target: PitchRecord
    ): List<PitchRecord> {
        if (GameStateReducer.resolveEventType(target) != PitchRecord.EVENT_AT_BAT) return emptyList()
        val sorted = allRecords.sortedBy { it.id }
        val idx = sorted.indexOfFirst { it.id == target.id }
        if (idx <= 0) return emptyList()
        val collected = mutableListOf<PitchRecord>()
        var i = idx - 1
        var scanning = true
        while (i >= 0 && scanning) {
            val prev = sorted[i]
            val prevType = GameStateReducer.resolveEventType(prev)
            val sameHalf = prev.inning == target.inning && prev.isTop == target.isTop
            val sameAtBat = prev.batterId == target.batterId &&
                prevType == PitchRecord.EVENT_PITCH &&
                prev.playResultDetail == null
            when {
                !sameHalf -> scanning = false
                prevType == PitchRecord.EVENT_RUNNER -> Unit
                sameAtBat -> collected.add(prev)
                else -> scanning = false
            }
            i--
        }
        return collected
    }

    class Factory(
        private val repository: DataRepository,
        private val gameId: Long
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FastTranscribeViewModel(repository, gameId) as T
        }
    }
}
