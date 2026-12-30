package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class GameDataStore(
    private val store: JsonFileStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val gamesFile = store.file("games.json")
    private val lineupsFile = store.file("lineups.json")
    private val planLineupsFile = store.file("plan_lineups.json")
    private val pitchRecordsFile = store.file("pitch_records.json")
    private val substitutionsFile = store.file("substitutions.json")
    private val lineupPlansFile = store.file("lineup_plans.json")
    private val presetsFile = store.file("presets.json")

    private val _games = MutableStateFlow<List<Game>>(emptyList())
    val games: StateFlow<List<Game>> = _games.asStateFlow()

    private val _gameLineups = MutableStateFlow<List<GameLineup>>(emptyList())
    val gameLineups: StateFlow<List<GameLineup>> = _gameLineups.asStateFlow()

    private val _lineups = MutableStateFlow<List<GameLineup>>(emptyList())
    val lineups: StateFlow<List<GameLineup>> = _lineups.asStateFlow()

    private val _planLineups = MutableStateFlow<List<GameLineup>>(emptyList())
    val planLineups: StateFlow<List<GameLineup>> = _planLineups.asStateFlow()

    private fun refreshCombinedLineupsLocked() {
        val gameIds = _games.value.map { it.id }.toSet()
        val nonConflictingPlans = _planLineups.value.filter { it.gameId !in gameIds }
        _lineups.value = _gameLineups.value + nonConflictingPlans
    }

    private val _pitchRecords = MutableStateFlow<List<PitchRecord>>(emptyList())
    val pitchRecords: StateFlow<List<PitchRecord>> = _pitchRecords.asStateFlow()

    private val _substitutions = MutableStateFlow<List<GameSubstitution>>(emptyList())
    val substitutions: StateFlow<List<GameSubstitution>> = _substitutions.asStateFlow()

    private val _lineupPlans = MutableStateFlow<List<LineupPlan>>(emptyList())
    val lineupPlans: StateFlow<List<LineupPlan>> = _lineupPlans.asStateFlow()

    private val _presets = MutableStateFlow<List<GamePreset>>(emptyList())
    val presets: StateFlow<List<GamePreset>> = _presets.asStateFlow()

    fun loadAll() {
        _games.value = store.readList(gamesFile)
        _lineupPlans.value = store.readList(lineupPlansFile)
        val rawLineups: List<GameLineup> = store.readList(lineupsFile)
        val loadedPlanLineups: List<GameLineup> = store.readList(planLineupsFile)
        val gameIds = _games.value.map { it.id }.toSet()
        val planIds = _lineupPlans.value.map { it.id }.toSet()
        val legacyPlanLineups = rawLineups.filter { it.gameId in planIds && it.gameId !in gameIds }
        val migratedPlanLineups = (loadedPlanLineups + legacyPlanLineups)
            .distinctBy { Triple(it.gameId, it.teamId, it.playerId) }
        val gameLineups = rawLineups.filter { it.gameId in gameIds || it.gameId !in planIds }
        _gameLineups.value = gameLineups
        _planLineups.value = migratedPlanLineups
        refreshCombinedLineupsLocked()
        _pitchRecords.value = store.readList(pitchRecordsFile)
        _substitutions.value = store.readList(substitutionsFile)
        _presets.value = store.readList(presetsFile)
    }

    suspend fun insertDefaultPresetsIfEmpty() = withContext(ioDispatcher) {
        mutex.withLock {
            if (_presets.value.isNotEmpty()) return@withLock
            val defaults = listOf(
                GamePreset(1L, "小学生 (低学年)", 60, 40, 50, 5, "3アウト (または5点交代)", true),
                GamePreset(2L, "小学生 (高学年)", 70, 60, 70, 6, "3アウト", true),
                GamePreset(3L, "中学生", 90, 70, 80, 7, "3アウト", true),
                GamePreset(4L, "一般", 90, 90, 100, 9, "3アウト", true)
            )
            store.commitList(presetsFile, _presets, defaults)
        }
    }

    suspend fun insertGame(
        game: Game,
        assignCurrentSeasonIfMissing: Boolean = true,
        currentMyTeamSeasonId: () -> Long?
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _games.value.find { it.id == game.id }
            val resolvedGame = if (assignCurrentSeasonIfMissing && existing == null && game.seasonId == null) {
                game.copy(seasonId = currentMyTeamSeasonId())
            } else {
                game
            }
            val current = _games.value.filter { it.id != resolvedGame.id } + resolvedGame
            if (store.writeList(gamesFile, current)) {
                _games.value = current
            }
        }
    }

    suspend fun deleteGame(gameId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevGames = _games.value
            val prevLineups = _gameLineups.value
            val prevRecords = _pitchRecords.value
            val prevSubs = _substitutions.value

            val currentGames = prevGames.filter { it.id != gameId }
            val currentLineups = prevLineups.filter { it.gameId != gameId }
            val currentRecords = prevRecords.filter { it.gameId != gameId }
            val currentSubs = prevSubs.filter { it.gameId != gameId }

            val lineupsChanged = currentLineups.size != prevLineups.size
            val recordsChanged = currentRecords.size != prevRecords.size
            val subsChanged = currentSubs.size != prevSubs.size

            val rollbacks = mutableListOf<() -> Unit>()
            var ok = store.writeList(gamesFile, currentGames)
            if (ok) rollbacks.add { store.writeList(gamesFile, prevGames) }
            if (ok && lineupsChanged) {
                ok = store.writeList(lineupsFile, currentLineups)
                if (ok) rollbacks.add { store.writeList(lineupsFile, prevLineups) }
            }
            if (ok && recordsChanged) {
                ok = store.writeList(pitchRecordsFile, currentRecords)
                if (ok) rollbacks.add { store.writeList(pitchRecordsFile, prevRecords) }
            }
            if (ok && subsChanged) {
                ok = store.writeList(substitutionsFile, currentSubs)
            }

            if (ok) {
                _games.value = currentGames
                if (lineupsChanged) {
                    _gameLineups.value = currentLineups
                    refreshCombinedLineupsLocked()
                }
                if (recordsChanged) _pitchRecords.value = currentRecords
                if (subsChanged) _substitutions.value = currentSubs
            } else {
                rollbacks.asReversed().forEach { it() }
            }
        }
    }

    suspend fun insertLineups(
        lineups: List<GameLineup>,
        players: () -> List<Player>,
        seasonPlayers: () -> List<SeasonPlayer>
    ) = withContext(ioDispatcher) {
        if (lineups.isEmpty()) return@withContext
        mutex.withLock {
            val gameId = lineups.first().gameId
            val snapshotted = attachUniformSnapshots(gameId, lineups, players(), seasonPlayers())
            val current = _gameLineups.value.filter { it.gameId != gameId } + snapshotted
            if (store.commitList(lineupsFile, _gameLineups, current)) {
                refreshCombinedLineupsLocked()
            }
        }
    }

    suspend fun insertTeamLineups(
        gameId: Long,
        teamId: Long,
        teamLineups: List<GameLineup>,
        players: () -> List<Player>,
        seasonPlayers: () -> List<SeasonPlayer>
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val snapshotted = attachUniformSnapshots(gameId, teamLineups, players(), seasonPlayers())
            val current = _gameLineups.value.filterNot { it.gameId == gameId && it.teamId == teamId } + snapshotted
            if (store.commitList(lineupsFile, _gameLineups, current)) {
                refreshCombinedLineupsLocked()
            }
        }
    }

    suspend fun insertPlanLineups(
        planId: Long,
        lineups: List<GameLineup>,
        players: () -> List<Player>,
        seasonPlayers: () -> List<SeasonPlayer>
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val normalized = lineups.map { if (it.gameId == planId) it else it.copy(gameId = planId) }
            val snapshotted = attachUniformSnapshots(planId, normalized, players(), seasonPlayers())
            val current = _planLineups.value.filter { it.gameId != planId } + snapshotted
            if (store.commitList(planLineupsFile, _planLineups, current)) {
                refreshCombinedLineupsLocked()
            }
        }
    }

    suspend fun insertTeamPlanLineups(
        planId: Long,
        teamId: Long,
        teamLineups: List<GameLineup>,
        players: () -> List<Player>,
        seasonPlayers: () -> List<SeasonPlayer>
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val normalized = teamLineups.map { if (it.gameId == planId) it else it.copy(gameId = planId) }
            val snapshotted = attachUniformSnapshots(planId, normalized, players(), seasonPlayers())
            val current = _planLineups.value.filterNot { it.gameId == planId && it.teamId == teamId } + snapshotted
            if (store.commitList(planLineupsFile, _planLineups, current)) {
                refreshCombinedLineupsLocked()
            }
        }
    }

    suspend fun insertPitchRecord(record: PitchRecord) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _pitchRecords.value.filter { it.id != record.id } + record
            store.commitList(pitchRecordsFile, _pitchRecords, current)
        }
    }

    suspend fun insertSubstitution(substitution: GameSubstitution) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _substitutions.value.filter { it.id != substitution.id } + substitution
            store.commitList(substitutionsFile, _substitutions, current)
        }
    }

    suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) = withContext(ioDispatcher) {
        if (substitutions.isEmpty()) return@withContext
        mutex.withLock {
            val ids = substitutions.map { it.id }.toSet()
            val current = _substitutions.value.filter { it.id !in ids } + substitutions
            store.commitList(substitutionsFile, _substitutions, current)
        }
    }

    suspend fun deleteSubstitutions(substitutionIds: List<Long>) = withContext(ioDispatcher) {
        if (substitutionIds.isEmpty()) return@withContext
        mutex.withLock {
            val ids = substitutionIds.toSet()
            val current = _substitutions.value.filter { it.id !in ids }
            if (current.size == _substitutions.value.size) return@withLock
            store.commitList(substitutionsFile, _substitutions, current)
        }
    }

    suspend fun deleteLastPitchRecord(gameId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val gameRecords = _pitchRecords.value.filter { it.gameId == gameId }
            val lastRecord = gameRecords.maxByOrNull { it.id } ?: return@withLock
            val current = _pitchRecords.value.filter { it.id != lastRecord.id }
            store.commitList(pitchRecordsFile, _pitchRecords, current)
        }
    }

    suspend fun deletePitchRecord(recordId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _pitchRecords.value.filter { it.id != recordId }
            if (current.size == _pitchRecords.value.size) return@withLock
            store.commitList(pitchRecordsFile, _pitchRecords, current)
        }
    }

    suspend fun clearPitchRecordsForGame(gameId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _pitchRecords.value.filter { it.gameId != gameId }
            if (current.size == _pitchRecords.value.size) return@withLock
            store.commitList(pitchRecordsFile, _pitchRecords, current)
        }
    }

    suspend fun insertLineupPlan(
        plan: LineupPlan,
        currentMyTeamSeasonId: () -> Long?
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _lineupPlans.value.find { it.id == plan.id }
            val resolvedPlan = if (existing == null && plan.seasonId == null) {
                plan.copy(seasonId = currentMyTeamSeasonId())
            } else {
                plan
            }
            val current = _lineupPlans.value.filter { it.id != resolvedPlan.id } + resolvedPlan
            val sorted = current.sortedByDescending { it.createdAt }
            store.commitList(lineupPlansFile, _lineupPlans, sorted)
        }
    }

    suspend fun deleteLineupPlan(planId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevPlans = _lineupPlans.value
            val prevPlanLineups = _planLineups.value
            val current = prevPlans.filter { it.id != planId }
            val updatedPlanLineups = prevPlanLineups.filter { it.gameId != planId }
            val lineupsChanged = updatedPlanLineups.size != prevPlanLineups.size

            val okPlans = store.writeList(lineupPlansFile, current)
            if (!okPlans) return@withLock
            if (lineupsChanged && !store.writeList(planLineupsFile, updatedPlanLineups)) {
                store.writeList(lineupPlansFile, prevPlans)
                return@withLock
            }
            _lineupPlans.value = current
            if (lineupsChanged) {
                _planLineups.value = updatedPlanLineups
                refreshCombinedLineupsLocked()
            }
        }
    }

    suspend fun insertPreset(preset: GamePreset) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _presets.value.filter { it.id != preset.id } + preset
            store.commitList(presetsFile, _presets, current)
        }
    }

    suspend fun deletePreset(presetId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _presets.value.filter { it.id != presetId }
            if (current.size == _presets.value.size) return@withLock
            store.commitList(presetsFile, _presets, current)
        }
    }

    suspend fun replaceGamePitchAndSubs(
        gameId: Long,
        pitchRecords: List<PitchRecord>,
        substitutions: List<GameSubstitution>
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevRecords = _pitchRecords.value
            val currentRecords = prevRecords.filter { it.gameId != gameId } + pitchRecords
            val currentSubs = _substitutions.value.filter { it.gameId != gameId } + substitutions
            if (!store.writeList(pitchRecordsFile, currentRecords)) return@withLock
            if (!store.writeList(substitutionsFile, currentSubs)) {
                store.writeList(pitchRecordsFile, prevRecords)
                return@withLock
            }
            _pitchRecords.value = currentRecords
            _substitutions.value = currentSubs
        }
    }

    suspend fun removeDivisionReference(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevGames = _games.value
            val prevPlans = _lineupPlans.value
            val updatedGames = prevGames.map { g -> if (g.divisionId == divisionId) g.copy(divisionId = null) else g }
            val updatedPlans = prevPlans.map { lp -> if (lp.divisionId == divisionId) lp.copy(divisionId = null) else lp }
            val gamesChanged = updatedGames != prevGames
            val plansChanged = updatedPlans != prevPlans
            if (gamesChanged && !store.writeList(gamesFile, updatedGames)) return@withLock
            if (plansChanged && !store.writeList(lineupPlansFile, updatedPlans)) {
                if (gamesChanged) store.writeList(gamesFile, prevGames)
                return@withLock
            }
            if (gamesChanged) _games.value = updatedGames
            if (plansChanged) _lineupPlans.value = updatedPlans
        }
    }

    suspend fun removeSeasonReference(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevGames = _games.value
            val prevPlans = _lineupPlans.value
            val updatedGames = prevGames.map { g -> if (g.seasonId == seasonId) g.copy(seasonId = null) else g }
            val updatedPlans = prevPlans.map { lp -> if (lp.seasonId == seasonId) lp.copy(seasonId = null) else lp }
            val gamesChanged = updatedGames != prevGames
            val plansChanged = updatedPlans != prevPlans
            if (gamesChanged && !store.writeList(gamesFile, updatedGames)) return@withLock
            if (plansChanged && !store.writeList(lineupPlansFile, updatedPlans)) {
                if (gamesChanged) store.writeList(gamesFile, prevGames)
                return@withLock
            }
            if (gamesChanged) _games.value = updatedGames
            if (plansChanged) _lineupPlans.value = updatedPlans
        }
    }

    suspend fun replaceGamesFromBackup(
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        substitutions: List<GameSubstitution>,
        presets: List<GamePreset>
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prevGames = _games.value
            val prevPitches = _pitchRecords.value
            val prevSubs = _substitutions.value
            val prevPresets = _presets.value
            val ok = store.writeList(gamesFile, games) &&
                store.writeList(pitchRecordsFile, pitchRecords) &&
                store.writeList(substitutionsFile, substitutions) &&
                store.writeList(presetsFile, presets)
            if (ok) {
                _games.value = games
                _pitchRecords.value = pitchRecords
                _substitutions.value = substitutions
                _presets.value = presets
            } else {
                store.writeList(gamesFile, prevGames)
                store.writeList(pitchRecordsFile, prevPitches)
                store.writeList(substitutionsFile, prevSubs)
                store.writeList(presetsFile, prevPresets)
            }
            ok
        }
    }

    suspend fun replaceLineupPlansFromBackup(lineupPlans: List<LineupPlan>): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val sorted = lineupPlans.sortedByDescending { it.createdAt }
            val ok = store.writeList(lineupPlansFile, sorted)
            if (ok) {
                _lineupPlans.value = sorted
            }
            ok
        }
    }

    suspend fun replaceLineupsFromBackup(lineups: List<GameLineup>): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val ok = store.writeList(lineupsFile, lineups)
            if (ok) {
                _gameLineups.value = lineups
                refreshCombinedLineupsLocked()
            }
            ok
        }
    }

    suspend fun replacePlanLineupsFromBackup(planLineups: List<GameLineup>): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val ok = store.writeList(planLineupsFile, planLineups)
            if (ok) {
                _planLineups.value = planLineups
                refreshCombinedLineupsLocked()
            }
            ok
        }
    }

    private fun attachUniformSnapshots(
        gameId: Long,
        lineups: List<GameLineup>,
        players: List<Player>,
        seasonPlayers: List<SeasonPlayer>
    ): List<GameLineup> {
        if (lineups.isEmpty()) return lineups
        val gameSeasonId = _games.value.find { it.id == gameId }?.seasonId
            ?: _lineupPlans.value.find { it.id == gameId }?.seasonId
        val spMap = if (gameSeasonId != null) {
            seasonPlayers.filter { it.seasonId == gameSeasonId }.associateBy { it.playerId }
        } else {
            emptyMap()
        }
        val playerMap = players.associateBy { it.id }
        return lineups.map { lineup ->
            if (lineup.uniformNumber != null) {
                lineup
            } else {
                val resolvedNum = SeasonLogic.resolveLineupUniformNumber(
                    lineup = null,
                    player = playerMap[lineup.playerId],
                    seasonPlayer = spMap[lineup.playerId]
                )
                lineup.copy(uniformNumber = resolvedNum)
            }
        }
    }
}
