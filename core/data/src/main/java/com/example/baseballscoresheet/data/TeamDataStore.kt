package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class TeamDataStore(
    private val store: JsonFileStore,
    private val dispatchStore: DispatchDataStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val teamsFile = store.file("teams.json")
    private val playersFile = store.file("players.json")
    private val coachesFile = store.file("coaches.json")
    private val teamSeasonsFile = store.file("team_seasons.json")
    private val seasonPlayersFile = store.file("season_players.json")
    private val seasonCoachesFile = store.file("season_coaches.json")
    private val teamDivisionsFile = store.file("team_divisions.json")

    private val _teams = MutableStateFlow<List<Team>>(emptyList())
    val teams: StateFlow<List<Team>> = _teams.asStateFlow()

    private val _players = MutableStateFlow<List<Player>>(emptyList())
    val players: StateFlow<List<Player>> = _players.asStateFlow()

    private val _coaches = MutableStateFlow<List<Coach>>(emptyList())
    val coaches: StateFlow<List<Coach>> = _coaches.asStateFlow()

    private val _teamSeasons = MutableStateFlow<List<TeamSeason>>(emptyList())
    val teamSeasons: StateFlow<List<TeamSeason>> = _teamSeasons.asStateFlow()

    private val _seasonPlayers = MutableStateFlow<List<SeasonPlayer>>(emptyList())
    val seasonPlayers: StateFlow<List<SeasonPlayer>> = _seasonPlayers.asStateFlow()

    private val _seasonCoaches = MutableStateFlow<List<SeasonCoach>>(emptyList())
    val seasonCoaches: StateFlow<List<SeasonCoach>> = _seasonCoaches.asStateFlow()

    private val _teamDivisions = MutableStateFlow<List<TeamDivision>>(emptyList())
    val teamDivisions: StateFlow<List<TeamDivision>> = _teamDivisions.asStateFlow()

    fun loadAll() {
        _teams.value = store.readList(teamsFile)
        _players.value = store.readList(playersFile)
        _coaches.value = store.readList(coachesFile)
        _teamSeasons.value = store.readList(teamSeasonsFile)
        _seasonPlayers.value = store.readList(seasonPlayersFile)
        _seasonCoaches.value = store.readList(seasonCoachesFile)
        _teamDivisions.value = store.readList(teamDivisionsFile)
    }

    fun currentMyTeamSeasonId(): Long? {
        val myTeamId = _teams.value.find { it.isMyTeam }?.id ?: return null
        return _teamSeasons.value.find { it.teamId == myTeamId && it.isCurrent }?.id
    }

    fun currentSeasonIdForTeam(teamId: Long): Long? {
        return _teamSeasons.value.find { it.teamId == teamId && it.isCurrent }?.id
    }

    fun isCurrentSeason(seasonId: Long): Boolean {
        return _teamSeasons.value.find { it.id == seasonId }?.isCurrent == true
    }

    suspend fun insertMockDataIfEmpty() = withContext(ioDispatcher) {
        mutex.withLock {
            if (_teams.value.isNotEmpty()) return@withLock
            val fTeam = Team(1L, "桜ヶ丘ファイターズ", "桜丘", isMyTeam = true)
            val fPlayers = listOf(
                Player(101L, 1L, "佐藤 一郎", "さとう いちろう", 1, "右投左打", "ピッチャー", "6年"),
                Player(102L, 1L, "山田 太郎", "やまだ たろう", 2, "右投右打", "キャッチャー", "6年"),
                Player(103L, 1L, "鈴木 次郎", "すずき じろう", 3, "左投左打", "ファースト", "6年"),
                Player(104L, 1L, "高橋 三郎", "たかはし さぶろう", 4, "右投右打", "セカンド", "5年"),
                Player(105L, 1L, "田中 四郎", "たなか しろう", 5, "右投右打", "サード", "5年"),
                Player(106L, 1L, "伊藤 五郎", "いとう ごろう", 6, "右投右打", "ショート", "5年"),
                Player(107L, 1L, "渡辺 六郎", "わたなべ ろくろう", 7, "右投右打", "レフト", "4年"),
                Player(108L, 1L, "山本 七郎", "やまもと しちろう", 8, "右投右打", "センター", "4年"),
                Player(109L, 1L, "中村 八郎", "なかむら はちろう", 9, "右投右打", "ライト", "4年"),
                Player(110L, 1L, "小林 九郎", "こばやし くろう", 10, "右投右打", "控え", "3年")
            )
            insertTeamsBatchLocked(listOf(fTeam))
            insertPlayersBatchLocked(fPlayers)
        }
    }

    suspend fun insertDefaultCoachesIfEmpty() = withContext(ioDispatcher) {
        mutex.withLock {
            if (_coaches.value.isNotEmpty()) return@withLock
            val defaults = listOf(
                Coach(1L, 1L, "山田 監督", "監督"),
                Coach(2L, 1L, "佐藤 ヘッドコーチ", "ヘッドコーチ"),
                Coach(3L, 1L, "高橋 コーチ", "守備走塁コーチ"),
                Coach(4L, 1L, "田中 コーチ", "打撃コーチ")
            )
            store.commitList(coachesFile, _coaches, defaults)
        }
    }

    suspend fun ensureMyTeam() = withContext(ioDispatcher) {
        mutex.withLock {
            val currentTeams = _teams.value
            if (currentTeams.none { it.isMyTeam }) {
                if (currentTeams.isNotEmpty()) {
                    val fallbackTeam = currentTeams.firstOrNull { !it.isHiddenFromPicker } ?: currentTeams.first()
                    setMyTeamLocked(fallbackTeam.id)
                } else {
                    val defaultTeam = Team(1L, "マイチーム", "マイチーム", isMyTeam = true)
                    insertTeamLocked(defaultTeam)
                }
            }
        }
    }

    private fun insertTeamLocked(team: Team): Boolean {
        val current = _teams.value.filter { it.id != team.id } + team
        return store.commitList(teamsFile, _teams, current)
    }

    suspend fun insertTeam(team: Team) = withContext(ioDispatcher) {
        mutex.withLock {
            insertTeamLocked(team)
        }
    }

    private fun insertTeamsBatchLocked(teams: List<Team>): Boolean {
        if (teams.isEmpty()) return true
        val ids = teams.map { it.id }.toSet()
        val current = _teams.value.filter { it.id !in ids } + teams
        return store.commitList(teamsFile, _teams, current)
    }

    suspend fun insertTeamsBatch(teams: List<Team>) = withContext(ioDispatcher) {
        if (teams.isEmpty()) return@withContext
        mutex.withLock {
            insertTeamsBatchLocked(teams)
        }
    }

    suspend fun deleteTeam(teamId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevTeams = _teams.value
            val prevPlayers = _players.value
            val prevCoaches = _coaches.value
            val prevSeasons = _teamSeasons.value
            val prevSp = _seasonPlayers.value
            val prevSc = _seasonCoaches.value
            val prevDivisions = _teamDivisions.value

            val deletedWasMyTeam = prevTeams.any { it.id == teamId && it.isMyTeam }
            val baseTeams = prevTeams.filter { it.id != teamId }
            val finalTeams = if (deletedWasMyTeam || baseTeams.none { it.isMyTeam }) {
                if (baseTeams.isNotEmpty()) {
                    val nextMyId = (baseTeams.firstOrNull { !it.isHiddenFromPicker } ?: baseTeams.first()).id
                    baseTeams.map { it.copy(isMyTeam = it.id == nextMyId) }
                } else {
                    val nextTeamId = ((baseTeams.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(teamId)) + 1L
                    listOf(Team(nextTeamId, "マイチーム", "マイチーム", isMyTeam = true))
                }
            } else {
                baseTeams
            }

            val removedPlayerIds = prevPlayers.filter { it.teamId == teamId }.map { it.id }.toSet()
            val currentPlayers = prevPlayers.filter { it.teamId != teamId }
            val removedCoachIds = prevCoaches.filter { it.teamId == teamId }.map { it.id }.toSet()
            val currentCoaches = prevCoaches.filter { it.teamId != teamId }
            val removedSeasonIds = prevSeasons.filter { it.teamId == teamId }.map { it.id }.toSet()
            val currentSeasons = prevSeasons.filter { it.teamId != teamId }
            val currentSeasonPlayers = prevSp.filter {
                it.seasonId !in removedSeasonIds && it.playerId !in removedPlayerIds
            }
            val currentSeasonCoaches = prevSc.filter {
                it.seasonId !in removedSeasonIds && it.coachId !in removedCoachIds
            }
            val currentDivisions = prevDivisions.filter { it.teamId != teamId }

            val committed = commitRosterTransaction(
                teams = finalTeams,
                players = currentPlayers.takeIf { it.size != prevPlayers.size },
                coaches = currentCoaches.takeIf { it.size != prevCoaches.size },
                seasons = currentSeasons.takeIf { it.size != prevSeasons.size },
                seasonPlayers = currentSeasonPlayers.takeIf { it.size != prevSp.size },
                seasonCoaches = currentSeasonCoaches.takeIf { it.size != prevSc.size },
                divisions = currentDivisions.takeIf { it.size != prevDivisions.size }
            )
            if (committed) {
                dispatchStore.deleteByTeam(teamId)
            }
        }
    }

    suspend fun insertPlayer(player: Player) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _players.value.filter { it.id != player.id } + player
            store.commitList(playersFile, _players, current)
        }
    }

    private fun insertPlayersBatchLocked(players: List<Player>): Boolean {
        if (players.isEmpty()) return true
        val ids = players.map { it.id }.toSet()
        val current = _players.value.filter { it.id !in ids } + players
        return store.commitList(playersFile, _players, current)
    }

    suspend fun insertPlayersBatch(players: List<Player>) = withContext(ioDispatcher) {
        if (players.isEmpty()) return@withContext
        mutex.withLock {
            insertPlayersBatchLocked(players)
        }
    }

    suspend fun deletePlayer(playerId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevPlayers = _players.value
            val prevSp = _seasonPlayers.value
            val current = prevPlayers.filter { it.id != playerId }
            val currentSeasonPlayers = prevSp.filter { it.playerId != playerId }
            val committed = commitRosterTransaction(
                players = current,
                seasonPlayers = currentSeasonPlayers.takeIf { it.size != prevSp.size }
            )
            if (committed) {
                dispatchStore.removePlayerReference(playerId)
            }
        }
    }

    private fun setMyTeamLocked(teamId: Long): Boolean {
        val current = _teams.value.map { it.copy(isMyTeam = it.id == teamId) }
        return store.commitList(teamsFile, _teams, current)
    }

    suspend fun setMyTeam(teamId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            setMyTeamLocked(teamId)
        }
    }

    suspend fun insertCoach(coach: Coach) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _coaches.value.filter { it.id != coach.id } + coach
            store.commitList(coachesFile, _coaches, current)
        }
    }

    suspend fun deleteCoach(coachId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevCoaches = _coaches.value
            val prevSc = _seasonCoaches.value
            val current = prevCoaches.filter { it.id != coachId }
            val currentSeasonCoaches = prevSc.filter { it.coachId != coachId }
            commitRosterTransaction(
                coaches = current,
                seasonCoaches = currentSeasonCoaches.takeIf { it.size != prevSc.size }
            )
        }
    }

    suspend fun ensureDefaultSeasonForMyTeam() = withContext(ioDispatcher) {
        mutex.withLock {
            val myTeam = _teams.value.find { it.isMyTeam } ?: _teams.value.firstOrNull() ?: return@withLock
            val teamId = myTeam.id
            val existingSeasons = _teamSeasons.value.filter { it.teamId == teamId }
            if (existingSeasons.isEmpty()) {
                val fy = SeasonLogic.currentFiscalYear()
                val defaultSeason = TeamSeason(
                    id = (_teamSeasons.value.maxOfOrNull { it.id } ?: 0L) + 1L,
                    teamId = teamId,
                    name = SeasonLogic.defaultSeasonName(fy),
                    fiscalYear = fy,
                    isCurrent = true
                )
                val updatedSeasons = _teamSeasons.value + defaultSeason
                val seededPlayers = _players.value
                    .filter { it.teamId == teamId && !it.isTemporary }
                    .map { p ->
                        SeasonPlayer(
                            seasonId = defaultSeason.id,
                            playerId = p.id,
                            uniformNumber = p.defaultUniformNumber,
                            grade = p.grade,
                            defaultPosition = p.defaultPosition,
                            isActive = p.isActive,
                            excludeFromDefaultPractice = p.excludeFromDefaultPractice,
                            divisionIds = p.divisionIds
                        )
                    }
                val updatedSeasonPlayers = _seasonPlayers.value + seededPlayers
                val seededCoaches = _coaches.value
                    .filter { it.teamId == teamId }
                    .map { c ->
                        SeasonCoach(
                            seasonId = defaultSeason.id,
                            coachId = c.id,
                            role = c.role,
                            label = c.label,
                            isActive = c.isActive,
                            excludeFromDefaultPractice = c.excludeFromDefaultPractice
                        )
                    }
                val updatedSeasonCoaches = _seasonCoaches.value + seededCoaches

                if (commitRosterTransaction(
                        seasons = updatedSeasons,
                        seasonPlayers = updatedSeasonPlayers,
                        seasonCoaches = updatedSeasonCoaches
                    )
                ) {
                    dispatchStore.seedVehiclesForSeason(teamId, defaultSeason.id)
                }
            } else if (existingSeasons.none { it.isCurrent }) {
                val latest = existingSeasons.maxByOrNull { it.fiscalYear ?: Int.MIN_VALUE } ?: existingSeasons.first()
                setCurrentSeasonLocked(teamId, latest.id)
            }
        }
    }

    private suspend fun syncSeasonToMasterFiles(teamId: Long, seasonId: Long) {
        val spMap = _seasonPlayers.value
            .filter { it.seasonId == seasonId }
            .associateBy { it.playerId }
        var playersChanged = false
        val updatedPlayers = _players.value.map { p ->
            if (p.teamId != teamId || p.isTemporary) {
                p
            } else {
                val sp = spMap[p.id]
                val next = if (sp != null) {
                    p.withSeason(sp)
                } else {
                    p.copy(isActive = false, excludeFromDefaultPractice = true)
                }
                if (next != p) playersChanged = true
                next
            }
        }
        if (playersChanged) {
            store.commitList(playersFile, _players, updatedPlayers)
        }

        val scMap = _seasonCoaches.value
            .filter { it.seasonId == seasonId }
            .associateBy { it.coachId }
        var coachesChanged = false
        val updatedCoaches = _coaches.value.map { c ->
            if (c.teamId != teamId) {
                c
            } else {
                val sc = scMap[c.id]
                val next = if (sc != null) {
                    c.withSeason(sc)
                } else {
                    c.copy(isActive = false, excludeFromDefaultPractice = true)
                }
                if (next != c) coachesChanged = true
                next
            }
        }
        if (coachesChanged) {
            store.commitList(coachesFile, _coaches, updatedCoaches)
        }

        dispatchStore.syncVehiclesForSeason(teamId, seasonId)
    }

    suspend fun createSeason(
        teamId: Long,
        name: String,
        fiscalYear: Int?,
        copyFromSeasonId: Long?,
        advanceGrades: Boolean,
        deactivateGraduated: Boolean,
        resetUniformNumbers: Boolean,
        setAsCurrent: Boolean,
        startYearMonth: String? = null,
        endYearMonth: String? = null
    ): TeamSeason = withContext(ioDispatcher) {
        mutex.withLock {
            val newId = (_teamSeasons.value.maxOfOrNull { it.id } ?: 0L) + 1L
            val newSeason = TeamSeason(
                id = newId,
                teamId = teamId,
                name = name.trim(),
                fiscalYear = fiscalYear,
                startYearMonth = SeasonLogic.normalizeYearMonthOrNull(startYearMonth),
                endYearMonth = SeasonLogic.normalizeYearMonthOrNull(endYearMonth),
                isCurrent = setAsCurrent
            )
            val updatedSeasons = _teamSeasons.value.map { s ->
                if (setAsCurrent && s.teamId == teamId) s.copy(isCurrent = false) else s
            } + newSeason
            if (copyFromSeasonId != null) {
                val sourcePlayers = _seasonPlayers.value.filter { it.seasonId == copyFromSeasonId }
                val copiedPlayers = SeasonLogic.buildCopiedSeasonPlayers(
                    newSeasonId = newId,
                    sourcePlayers = sourcePlayers,
                    advanceGrades = advanceGrades,
                    deactivateGraduated = deactivateGraduated,
                    resetUniformNumbers = resetUniformNumbers
                )
                val allSp = _seasonPlayers.value + copiedPlayers
                val sourceCoaches = _seasonCoaches.value.filter { it.seasonId == copyFromSeasonId }
                val copiedCoaches = SeasonLogic.buildCopiedSeasonCoaches(
                    newSeasonId = newId,
                    sourceCoaches = sourceCoaches,
                    advanceGrades = advanceGrades,
                    deactivateGraduated = deactivateGraduated
                )
                val allSc = _seasonCoaches.value + copiedCoaches
                val committed = commitRosterTransaction(seasons = updatedSeasons, seasonPlayers = allSp, seasonCoaches = allSc)
                if (committed) {
                    dispatchStore.copyVehiclesForSeason(
                        sourceSeasonId = copyFromSeasonId,
                        newSeasonId = newId,
                        newSeasonPlayers = copiedPlayers,
                        deactivateGraduated = deactivateGraduated
                    )
                }
                committed
            } else {
                store.commitList(teamSeasonsFile, _teamSeasons, updatedSeasons)
            }.also { committed ->
                if (setAsCurrent && committed) {
                    syncSeasonToMasterFiles(teamId, newId)
                }
            }
            newSeason
        }
    }

    suspend fun updateSeason(season: TeamSeason) = withContext(ioDispatcher) {
        mutex.withLock {
            val updated = _teamSeasons.value.map { s ->
                when {
                    s.id == season.id -> season
                    season.isCurrent && s.teamId == season.teamId -> s.copy(isCurrent = false)
                    else -> s
                }
            }
            if (store.commitList(teamSeasonsFile, _teamSeasons, updated) && season.isCurrent) {
                syncSeasonToMasterFiles(season.teamId, season.id)
            }
        }
    }

    private suspend fun setCurrentSeasonLocked(teamId: Long, seasonId: Long) {
        val updated = _teamSeasons.value.map { s ->
            if (s.teamId == teamId) s.copy(isCurrent = s.id == seasonId) else s
        }
        if (store.commitList(teamSeasonsFile, _teamSeasons, updated)) {
            syncSeasonToMasterFiles(teamId, seasonId)
        }
    }

    suspend fun setCurrentSeason(teamId: Long, seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            setCurrentSeasonLocked(teamId, seasonId)
        }
    }

    suspend fun deleteSeason(seasonId: Long): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val target = _teamSeasons.value.find { it.id == seasonId } ?: return@withLock false
            val sameTeamSeasons = _teamSeasons.value.filter { it.teamId == target.teamId && it.id != seasonId }
            if (sameTeamSeasons.isEmpty()) return@withLock false // 最後の1年度は削除不可

            val remaining = _teamSeasons.value.filter { it.id != seasonId }
            val nextCurrentId = if (target.isCurrent) {
                (sameTeamSeasons.maxByOrNull { it.fiscalYear ?: Int.MIN_VALUE } ?: sameTeamSeasons.first()).id
            } else null
            val updatedSeasons = remaining.map { s ->
                if (nextCurrentId != null && s.id == nextCurrentId) s.copy(isCurrent = true) else s
            }
            val remainingSp = _seasonPlayers.value.filter { it.seasonId != seasonId }
            val remainingSc = _seasonCoaches.value.filter { it.seasonId != seasonId }
            val committed = commitRosterTransaction(
                seasons = updatedSeasons,
                seasonPlayers = remainingSp,
                seasonCoaches = remainingSc
            )
            if (!committed) return@withLock false

            dispatchStore.deleteSeasonVehicles(seasonId)

            if (nextCurrentId != null) {
                syncSeasonToMasterFiles(target.teamId, nextCurrentId)
            }
            true
        }
    }

    suspend fun insertTeamDivision(division: TeamDivision): Long = withContext(ioDispatcher) {
        mutex.withLock {
            val newId = if (division.id > 0L) {
                division.id
            } else {
                (_teamDivisions.value.maxOfOrNull { it.id } ?: 0L) + 1L
            }
            val nextSortOrder = if (division.sortOrder > 0) {
                division.sortOrder
            } else {
                (_teamDivisions.value.filter { it.teamId == division.teamId }.maxOfOrNull { it.sortOrder } ?: 0) + 1
            }
            val normalized = division.copy(
                id = newId,
                name = division.name.trim(),
                shortName = division.shortName.trim(),
                sortOrder = nextSortOrder
            )
            val updated = (_teamDivisions.value.filterNot { it.id == newId } + normalized)
                .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
            store.commitList(teamDivisionsFile, _teamDivisions, updated)
            newId
        }
    }

    suspend fun updateTeamDivision(division: TeamDivision) = withContext(ioDispatcher) {
        mutex.withLock {
            val normalized = division.copy(
                name = division.name.trim(),
                shortName = division.shortName.trim()
            )
            val updated = _teamDivisions.value
                .map { if (it.id == normalized.id) normalized else it }
                .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
            store.commitList(teamDivisionsFile, _teamDivisions, updated)
        }
    }

    suspend fun removeDivisionFromRoster(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val prevDivisions = _teamDivisions.value
            val prevPlayers = _players.value
            val prevSp = _seasonPlayers.value
            val remaining = prevDivisions.filterNot { it.id == divisionId }
            val updatedPlayers = prevPlayers.map { p ->
                if (divisionId in p.divisionIds) p.copy(divisionIds = p.divisionIds.filterNot { it == divisionId }) else p
            }
            val updatedSp = prevSp.map { sp ->
                if (divisionId in sp.divisionIds) sp.copy(divisionIds = sp.divisionIds.filterNot { it == divisionId }) else sp
            }
            commitRosterTransaction(
                divisions = remaining,
                players = updatedPlayers.takeIf { it != prevPlayers },
                seasonPlayers = updatedSp.takeIf { it != prevSp }
            )
        }
    }

    private fun upsertSeasonPlayerLocked(seasonPlayer: SeasonPlayer) {
        val normalized = if (!seasonPlayer.isActive) {
            seasonPlayer.copy(excludeFromDefaultPractice = true)
        } else {
            seasonPlayer
        }
        val current = _seasonPlayers.value.filterNot {
            it.seasonId == normalized.seasonId && it.playerId == normalized.playerId
        } + normalized
        val season = _teamSeasons.value.find { it.id == normalized.seasonId }
        val updatedPlayers = if (season?.isCurrent == true) {
            _players.value.map { p -> if (p.id == normalized.playerId) p.withSeason(normalized) else p }
        } else null
        commitRosterTransaction(players = updatedPlayers, seasonPlayers = current)
    }

    suspend fun upsertSeasonPlayer(seasonPlayer: SeasonPlayer) = withContext(ioDispatcher) {
        mutex.withLock {
            upsertSeasonPlayerLocked(seasonPlayer)
        }
    }

    private fun upsertSeasonCoachLocked(seasonCoach: SeasonCoach) {
        val normalized = if (!seasonCoach.isActive) {
            seasonCoach.copy(excludeFromDefaultPractice = true)
        } else {
            seasonCoach
        }
        val current = _seasonCoaches.value.filterNot {
            it.seasonId == normalized.seasonId && it.coachId == normalized.coachId
        } + normalized
        val season = _teamSeasons.value.find { it.id == normalized.seasonId }
        val updatedCoaches = if (season?.isCurrent == true) {
            _coaches.value.map { c -> if (c.id == normalized.coachId) c.withSeason(normalized) else c }
        } else null
        commitRosterTransaction(coaches = updatedCoaches, seasonCoaches = current)
    }

    suspend fun upsertSeasonCoach(seasonCoach: SeasonCoach) = withContext(ioDispatcher) {
        mutex.withLock {
            upsertSeasonCoachLocked(seasonCoach)
        }
    }

    suspend fun removePlayerFromSeason(seasonId: Long, playerId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _seasonPlayers.value.find { it.seasonId == seasonId && it.playerId == playerId }
            val master = _players.value.find { it.id == playerId }
            val updatedEntry = if (existing != null) {
                existing.copy(isActive = false, excludeFromDefaultPractice = true)
            } else if (master != null) {
                SeasonPlayer(
                    seasonId = seasonId,
                    playerId = playerId,
                    uniformNumber = master.defaultUniformNumber,
                    grade = master.grade,
                    defaultPosition = master.defaultPosition,
                    isActive = false,
                    excludeFromDefaultPractice = true
                )
            } else {
                return@withLock
            }
            upsertSeasonPlayerLocked(updatedEntry)
        }
    }

    suspend fun removeCoachFromSeason(seasonId: Long, coachId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _seasonCoaches.value.find { it.seasonId == seasonId && it.coachId == coachId }
            val master = _coaches.value.find { it.id == coachId }
            val updatedEntry = if (existing != null) {
                existing.copy(isActive = false, excludeFromDefaultPractice = true)
            } else if (master != null) {
                SeasonCoach(
                    seasonId = seasonId,
                    coachId = coachId,
                    role = master.role,
                    label = master.label,
                    isActive = false,
                    excludeFromDefaultPractice = true
                )
            } else {
                return@withLock
            }
            upsertSeasonCoachLocked(updatedEntry)
        }
    }

    suspend fun bulkUpdateGradeStatus(
        seasonId: Long,
        targetGrade: String,
        includePlayers: Boolean,
        includeCoaches: Boolean,
        setActive: Boolean?,
        setExcludeFromDefaultPractice: Boolean?
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val season = _teamSeasons.value.find { it.id == seasonId } ?: return@withLock
            if (includePlayers) {
                val updatedSp = _seasonPlayers.value.map { sp ->
                    if (sp.seasonId == seasonId && sp.grade.trim() == targetGrade.trim()) {
                        val nextActive = setActive ?: sp.isActive
                        val nextExclude = when {
                            !nextActive -> true
                            setExcludeFromDefaultPractice != null -> setExcludeFromDefaultPractice
                            else -> sp.excludeFromDefaultPractice
                        }
                        sp.copy(isActive = nextActive, excludeFromDefaultPractice = nextExclude)
                    } else {
                        sp
                    }
                }
                if (!store.commitList(seasonPlayersFile, _seasonPlayers, updatedSp)) return@withLock
            }

            if (includeCoaches) {
                val updatedSc = _seasonCoaches.value.map { sc ->
                    if (sc.seasonId == seasonId && SeasonLogic.coachMatchesGrade(sc.label, targetGrade)) {
                        val nextActive = setActive ?: sc.isActive
                        val nextExclude = when {
                            !nextActive -> true
                            setExcludeFromDefaultPractice != null -> setExcludeFromDefaultPractice
                            else -> sc.excludeFromDefaultPractice
                        }
                        sc.copy(isActive = nextActive, excludeFromDefaultPractice = nextExclude)
                    } else {
                        sc
                    }
                }
                if (!store.commitList(seasonCoachesFile, _seasonCoaches, updatedSc)) return@withLock
            }

            if (season.isCurrent) {
                syncSeasonToMasterFiles(season.teamId, season.id)
            }
        }
    }

    suspend fun bulkUpdatePlayerDivisions(
        seasonId: Long?,
        playerIds: Set<Long>,
        divisionIds: List<Long>,
        mode: BulkDivisionMode
    ) = withContext(ioDispatcher) {
        if (playerIds.isEmpty()) return@withContext
        if (mode != BulkDivisionMode.REPLACE && divisionIds.isEmpty()) return@withContext

        mutex.withLock {
            if (seasonId == null) {
                val updatedPlayers = _players.value.map { player ->
                    if (player.id in playerIds) {
                        player.copy(
                            divisionIds = SeasonLogic.applyBulkDivisions(
                                currentDivisionIds = player.divisionIds,
                                targetDivisionIds = divisionIds,
                                mode = mode
                            )
                        )
                    } else {
                        player
                    }
                }
                store.commitList(playersFile, _players, updatedPlayers)
                return@withLock
            }

            val season = _teamSeasons.value.find { it.id == seasonId } ?: return@withLock
            val existingIds = mutableSetOf<Long>()
            val updatedExisting = _seasonPlayers.value.map { sp ->
                if (sp.seasonId == seasonId && sp.playerId in playerIds) {
                    existingIds.add(sp.playerId)
                    sp.copy(
                        divisionIds = SeasonLogic.applyBulkDivisions(
                            currentDivisionIds = sp.divisionIds,
                            targetDivisionIds = divisionIds,
                            mode = mode
                        )
                    )
                } else {
                    sp
                }
            }
            val missingEntries = (playerIds - existingIds).mapNotNull { pid ->
                val master = _players.value.find { it.id == pid } ?: return@mapNotNull null
                SeasonPlayer(
                    seasonId = seasonId,
                    playerId = pid,
                    uniformNumber = master.defaultUniformNumber,
                    grade = master.grade,
                    defaultPosition = master.defaultPosition,
                    isActive = false,
                    excludeFromDefaultPractice = true,
                    divisionIds = SeasonLogic.applyBulkDivisions(
                        currentDivisionIds = master.divisionIds,
                        targetDivisionIds = divisionIds,
                        mode = mode
                    )
                )
            }
            val mergedSp = updatedExisting + missingEntries
            if (store.commitList(seasonPlayersFile, _seasonPlayers, mergedSp) && season.isCurrent) {
                syncSeasonToMasterFiles(season.teamId, season.id)
            }
        }
    }

    suspend fun replaceRosterFromBackup(
        teams: List<Team>,
        players: List<Player>,
        coaches: List<Coach>,
        teamSeasons: List<TeamSeason>,
        seasonPlayers: List<SeasonPlayer>,
        seasonCoaches: List<SeasonCoach>,
        teamDivisions: List<TeamDivision>
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prevTeams = _teams.value
            val prevPlayers = _players.value
            val prevCoaches = _coaches.value
            val prevSeasons = _teamSeasons.value
            val prevSeasonPlayers = _seasonPlayers.value
            val prevSeasonCoaches = _seasonCoaches.value
            val prevDivisions = _teamDivisions.value
            val ok = store.writeList(teamsFile, teams) &&
                store.writeList(playersFile, players) &&
                store.writeList(coachesFile, coaches) &&
                store.writeList(teamSeasonsFile, teamSeasons) &&
                store.writeList(seasonPlayersFile, seasonPlayers) &&
                store.writeList(seasonCoachesFile, seasonCoaches) &&
                store.writeList(teamDivisionsFile, teamDivisions)
            if (ok) {
                _teams.value = teams
                _players.value = players
                _coaches.value = coaches
                _teamSeasons.value = teamSeasons
                _seasonPlayers.value = seasonPlayers
                _seasonCoaches.value = seasonCoaches
                _teamDivisions.value = teamDivisions
            } else {
                store.writeList(teamsFile, prevTeams)
                store.writeList(playersFile, prevPlayers)
                store.writeList(coachesFile, prevCoaches)
                store.writeList(teamSeasonsFile, prevSeasons)
                store.writeList(seasonPlayersFile, prevSeasonPlayers)
                store.writeList(seasonCoachesFile, prevSeasonCoaches)
                store.writeList(teamDivisionsFile, prevDivisions)
            }
            ok
        }
    }

    private fun commitRosterTransaction(
        teams: List<Team>? = null,
        players: List<Player>? = null,
        coaches: List<Coach>? = null,
        seasons: List<TeamSeason>? = null,
        seasonPlayers: List<SeasonPlayer>? = null,
        seasonCoaches: List<SeasonCoach>? = null,
        divisions: List<TeamDivision>? = null
    ): Boolean {
        val prevTeams = _teams.value
        val prevPlayers = _players.value
        val prevCoaches = _coaches.value
        val prevSeasons = _teamSeasons.value
        val prevSp = _seasonPlayers.value
        val prevSc = _seasonCoaches.value
        val prevDivisions = _teamDivisions.value

        val rollbacks = mutableListOf<() -> Unit>()
        var ok = true
        if (teams != null) {
            ok = store.writeList(teamsFile, teams)
            if (ok) rollbacks.add { store.writeList(teamsFile, prevTeams) }
        }
        if (ok && players != null) {
            ok = store.writeList(playersFile, players)
            if (ok) rollbacks.add { store.writeList(playersFile, prevPlayers) }
        }
        if (ok && coaches != null) {
            ok = store.writeList(coachesFile, coaches)
            if (ok) rollbacks.add { store.writeList(coachesFile, prevCoaches) }
        }
        if (ok && seasons != null) {
            ok = store.writeList(teamSeasonsFile, seasons)
            if (ok) rollbacks.add { store.writeList(teamSeasonsFile, prevSeasons) }
        }
        if (ok && seasonPlayers != null) {
            ok = store.writeList(seasonPlayersFile, seasonPlayers)
            if (ok) rollbacks.add { store.writeList(seasonPlayersFile, prevSp) }
        }
        if (ok && seasonCoaches != null) {
            ok = store.writeList(seasonCoachesFile, seasonCoaches)
            if (ok) rollbacks.add { store.writeList(seasonCoachesFile, prevSc) }
        }
        if (ok && divisions != null) {
            ok = store.writeList(teamDivisionsFile, divisions)
        }
        if (ok) {
            if (teams != null) _teams.value = teams
            if (players != null) _players.value = players
            if (coaches != null) _coaches.value = coaches
            if (seasons != null) _teamSeasons.value = seasons
            if (seasonPlayers != null) _seasonPlayers.value = seasonPlayers
            if (seasonCoaches != null) _seasonCoaches.value = seasonCoaches
            if (divisions != null) _teamDivisions.value = divisions
        } else {
            rollbacks.asReversed().forEach { it() }
        }
        return ok
    }
}
