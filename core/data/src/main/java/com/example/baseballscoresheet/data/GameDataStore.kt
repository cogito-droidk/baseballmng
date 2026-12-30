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
            _presets.value = defaults
            store.writeList(presetsFile, defaults)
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
            val currentGames = _games.value.filter { it.id != gameId }
            _games.value = currentGames
            store.writeList(gamesFile, currentGames)

            val currentGameLineups = _gameLineups.value.filter { it.gameId != gameId }
            if (currentGameLineups.size != _gameLineups.value.size) {
                _gameLineups.value = currentGameLineups
                store.writeList(lineupsFile, currentGameLineups)
                refreshCombinedLineupsLocked()
            }

            val currentRecords = _pitchRecords.value.filter { it.gameId != gameId }
            if (currentRecords.size != _pitchRecords.value.size) {
                _pitchRecords.value = currentRecords
                store.writeList(pitchRecordsFile, currentRecords)
            }

            val currentSubs = _substitutions.value.filter { it.gameId != gameId }
            if (currentSubs.size != _substitutions.value.size) {
                _substitutions.value = currentSubs
                store.writeList(substitutionsFile, currentSubs)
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
            _gameLineups.value = current
            store.writeList(lineupsFile, current)
            refreshCombinedLineupsLocked()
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
            _gameLineups.value = current
            store.writeList(lineupsFile, current)
            refreshCombinedLineupsLocked()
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
            _planLineups.value = current
            store.writeList(planLineupsFile, current)
            refreshCombinedLineupsLocked()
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
            _planLineups.value = current
            store.writeList(planLineupsFile, current)
            refreshCombinedLineupsLocked()
        }
    }

    suspend fun insertPitchRecord(record: PitchRecord) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _pitchRecords.value.filter { it.id != record.id } + record
            _pitchRecords.value = current
            store.writeList(pitchRecordsFile, current)
        }
    }

    suspend fun insertSubstitution(substitution: GameSubstitution) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _substitutions.value.filter { it.id != substitution.id } + substitution
            _substitutions.value = current
            store.writeList(substitutionsFile, current)
        }
    }

    suspend fun insertSubstitutions(substitutions: List<GameSubstitution>) = withContext(ioDispatcher) {
        if (substitutions.isEmpty()) return@withContext
        mutex.withLock {
            val ids = substitutions.map { it.id }.toSet()
            val current = _substitutions.value.filter { it.id !in ids } + substitutions
            _substitutions.value = current
            store.writeList(substitutionsFile, current)
        }
    }

    suspend fun deleteSubstitutions(substitutionIds: List<Long>) = withContext(ioDispatcher) {
        if (substitutionIds.isEmpty()) return@withContext
        mutex.withLock {
            val ids = substitutionIds.toSet()
            val current = _substitutions.value.filter { it.id !in ids }
            if (current.size == _substitutions.value.size) return@withLock
            _substitutions.value = current
            store.writeList(substitutionsFile, current)
        }
    }

    suspend fun deleteLastPitchRecord(gameId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val gameRecords = _pitchRecords.value.filter { it.gameId == gameId }
            val lastRecord = gameRecords.maxByOrNull { it.id } ?: return@withLock
            val current = _pitchRecords.value.filter { it.id != lastRecord.id }
            _pitchRecords.value = current
            store.writeList(pitchRecordsFile, current)
        }
    }

    suspend fun deletePitchRecord(recordId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _pitchRecords.value.filter { it.id != recordId }
            if (current.size == _pitchRecords.value.size) return@withLock
            _pitchRecords.value = current
            store.writeList(pitchRecordsFile, current)
        }
    }

    suspend fun clearPitchRecordsForGame(gameId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _pitchRecords.value.filter { it.gameId != gameId }
            if (current.size == _pitchRecords.value.size) return@withLock
            _pitchRecords.value = current
            store.writeList(pitchRecordsFile, current)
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
            _lineupPlans.value = sorted
            store.writeList(lineupPlansFile, sorted)
        }
    }

    suspend fun deleteLineupPlan(planId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _lineupPlans.value.filter { it.id != planId }
            _lineupPlans.value = current
            store.writeList(lineupPlansFile, current)

            val updatedPlans = _planLineups.value.filter { it.gameId != planId }
            if (updatedPlans.size != _planLineups.value.size) {
                _planLineups.value = updatedPlans
                store.writeList(planLineupsFile, updatedPlans)
                refreshCombinedLineupsLocked()
            }
        }
    }

    suspend fun insertPreset(preset: GamePreset) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _presets.value.filter { it.id != preset.id } + preset
            _presets.value = current
            store.writeList(presetsFile, current)
        }
    }

    suspend fun deletePreset(presetId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _presets.value.filter { it.id != presetId }
            if (current.size == _presets.value.size) return@withLock
            _presets.value = current
            store.writeList(presetsFile, current)
        }
    }

    suspend fun replaceGamePitchAndSubs(
        gameId: Long,
        pitchRecords: List<PitchRecord>,
        substitutions: List<GameSubstitution>
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val currentRecords = _pitchRecords.value.filter { it.gameId != gameId } + pitchRecords
            _pitchRecords.value = currentRecords
            store.writeList(pitchRecordsFile, currentRecords)

            val currentSubs = _substitutions.value.filter { it.gameId != gameId } + substitutions
            _substitutions.value = currentSubs
            store.writeList(substitutionsFile, currentSubs)
        }
    }

    suspend fun removeDivisionReference(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var gamesChanged = false
            val updatedGames = _games.value.map { g ->
                if (g.divisionId == divisionId) {
                    gamesChanged = true
                    g.copy(divisionId = null)
                } else g
            }
            if (gamesChanged) {
                _games.value = updatedGames
                store.writeList(gamesFile, updatedGames)
            }

            var lineupPlansChanged = false
            val updatedLineupPlans = _lineupPlans.value.map { lp ->
                if (lp.divisionId == divisionId) {
                    lineupPlansChanged = true
                    lp.copy(divisionId = null)
                } else lp
            }
            if (lineupPlansChanged) {
                _lineupPlans.value = updatedLineupPlans
                store.writeList(lineupPlansFile, updatedLineupPlans)
            }
        }
    }

    suspend fun removeSeasonReference(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var gamesChanged = false
            val updatedGames = _games.value.map { g ->
                if (g.seasonId == seasonId) {
                    gamesChanged = true
                    g.copy(seasonId = null)
                } else g
            }
            if (gamesChanged && store.writeList(gamesFile, updatedGames)) {
                _games.value = updatedGames
            }

            var lineupPlansChanged = false
            val updatedLineupPlans = _lineupPlans.value.map { lp ->
                if (lp.seasonId == seasonId) {
                    lineupPlansChanged = true
                    lp.copy(seasonId = null)
                } else lp
            }
            if (lineupPlansChanged && store.writeList(lineupPlansFile, updatedLineupPlans)) {
                _lineupPlans.value = updatedLineupPlans
            }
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
