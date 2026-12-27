package com.example.baseballscoresheet.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class TeamDataStore(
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
            _coaches.value = defaults
            store.writeList(coachesFile, defaults)
        }
    }

    suspend fun ensureMyTeam() = withContext(ioDispatcher) {
        mutex.withLock {
            val currentTeams = _teams.value
            if (currentTeams.none { it.isMyTeam }) {
                if (currentTeams.isNotEmpty()) {
                    setMyTeamLocked(currentTeams.first().id)
                } else {
                    val defaultTeam = Team(1L, "マイチーム", "マイチーム", isMyTeam = true)
                    insertTeamLocked(defaultTeam)
                }
            }
        }
    }

    private fun insertTeamLocked(team: Team) {
        val current = _teams.value.filter { it.id != team.id } + team
        _teams.value = current
        store.writeList(teamsFile, current)
    }

    suspend fun insertTeam(team: Team) = withContext(ioDispatcher) {
        mutex.withLock {
            insertTeamLocked(team)
        }
    }

    private fun insertTeamsBatchLocked(teams: List<Team>) {
        if (teams.isEmpty()) return
        val ids = teams.map { it.id }.toSet()
        val current = _teams.value.filter { it.id !in ids } + teams
        _teams.value = current
        store.writeList(teamsFile, current)
    }

    suspend fun insertTeamsBatch(teams: List<Team>) = withContext(ioDispatcher) {
        if (teams.isEmpty()) return@withContext
        mutex.withLock {
            insertTeamsBatchLocked(teams)
        }
    }

    suspend fun deleteTeam(teamId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val deletedWasMyTeam = _teams.value.any { it.id == teamId && it.isMyTeam }
            val current = _teams.value.filter { it.id != teamId }
            _teams.value = current
            store.writeList(teamsFile, current)

            // 紐づく選手を削除
            val removedPlayerIds = _players.value.filter { it.teamId == teamId }.map { it.id }.toSet()
            val currentPlayers = _players.value.filter { it.teamId != teamId }
            if (currentPlayers.size != _players.value.size) {
                _players.value = currentPlayers
                store.writeList(playersFile, currentPlayers)
            }

            // 紐づく指導者を削除
            val removedCoachIds = _coaches.value.filter { it.teamId == teamId }.map { it.id }.toSet()
            val currentCoaches = _coaches.value.filter { it.teamId != teamId }
            if (currentCoaches.size != _coaches.value.size) {
                _coaches.value = currentCoaches
                store.writeList(coachesFile, currentCoaches)
            }

            // 紐づく年度を削除
            val removedSeasonIds = _teamSeasons.value.filter { it.teamId == teamId }.map { it.id }.toSet()
            val currentSeasons = _teamSeasons.value.filter { it.teamId != teamId }
            if (currentSeasons.size != _teamSeasons.value.size) {
                _teamSeasons.value = currentSeasons
                store.writeList(teamSeasonsFile, currentSeasons)
            }

            // 紐づく年度別選手を削除
            val currentSeasonPlayers = _seasonPlayers.value.filter {
                it.seasonId !in removedSeasonIds && it.playerId !in removedPlayerIds
            }
            if (currentSeasonPlayers.size != _seasonPlayers.value.size) {
                _seasonPlayers.value = currentSeasonPlayers
                store.writeList(seasonPlayersFile, currentSeasonPlayers)
            }

            // 紐づく年度別指導者を削除
            val currentSeasonCoaches = _seasonCoaches.value.filter {
                it.seasonId !in removedSeasonIds && it.coachId !in removedCoachIds
            }
            if (currentSeasonCoaches.size != _seasonCoaches.value.size) {
                _seasonCoaches.value = currentSeasonCoaches
                store.writeList(seasonCoachesFile, currentSeasonCoaches)
            }

            // 紐づく部門を削除
            val currentDivisions = _teamDivisions.value.filter { it.teamId != teamId }
            if (currentDivisions.size != _teamDivisions.value.size) {
                _teamDivisions.value = currentDivisions
                store.writeList(teamDivisionsFile, currentDivisions)
            }

            // 紐づく配車データ（車両・年度別車両・配車計画）をカスケード削除
            dispatchStore.deleteByTeam(teamId)

            // 自チーム削除時は不在状態を防ぐ
            if (deletedWasMyTeam || _teams.value.none { it.isMyTeam }) {
                if (_teams.value.isNotEmpty()) {
                    setMyTeamLocked(_teams.value.first().id)
                } else {
                    val nextTeamId = ((_teams.value.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(teamId)) + 1L
                    val defaultTeam = Team(nextTeamId, "マイチーム", "マイチーム", isMyTeam = true)
                    insertTeamLocked(defaultTeam)
                }
            }
        }
    }

    suspend fun insertPlayer(player: Player) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _players.value.filter { it.id != player.id } + player
            _players.value = current
            store.writeList(playersFile, current)
        }
    }

    private fun insertPlayersBatchLocked(players: List<Player>) {
        if (players.isEmpty()) return
        val ids = players.map { it.id }.toSet()
        val current = _players.value.filter { it.id !in ids } + players
        _players.value = current
        store.writeList(playersFile, current)
    }

    suspend fun insertPlayersBatch(players: List<Player>) = withContext(ioDispatcher) {
        if (players.isEmpty()) return@withContext
        mutex.withLock {
            insertPlayersBatchLocked(players)
        }
    }

    suspend fun deletePlayer(playerId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _players.value.filter { it.id != playerId }
            _players.value = current
            store.writeList(playersFile, current)

            val currentSeasonPlayers = _seasonPlayers.value.filter { it.playerId != playerId }
            if (currentSeasonPlayers.size != _seasonPlayers.value.size) {
                _seasonPlayers.value = currentSeasonPlayers
                store.writeList(seasonPlayersFile, currentSeasonPlayers)
            }
            dispatchStore.removePlayerReference(playerId)
        }
    }

    private fun setMyTeamLocked(teamId: Long) {
        val current = _teams.value.map { it.copy(isMyTeam = it.id == teamId) }
        _teams.value = current
        store.writeList(teamsFile, current)
    }

    suspend fun setMyTeam(teamId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            setMyTeamLocked(teamId)
        }
    }

    suspend fun insertCoach(coach: Coach) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _coaches.value.filter { it.id != coach.id } + coach
            _coaches.value = current
            store.writeList(coachesFile, current)
        }
    }

    suspend fun deleteCoach(coachId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _coaches.value.filter { it.id != coachId }
            _coaches.value = current
            store.writeList(coachesFile, current)

            val currentSeasonCoaches = _seasonCoaches.value.filter { it.coachId != coachId }
            if (currentSeasonCoaches.size != _seasonCoaches.value.size) {
                _seasonCoaches.value = currentSeasonCoaches
                store.writeList(seasonCoachesFile, currentSeasonCoaches)
            }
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
                    id = System.currentTimeMillis(),
                    teamId = teamId,
                    name = SeasonLogic.defaultSeasonName(fy),
                    fiscalYear = fy,
                    isCurrent = true
                )
                val updatedSeasons = _teamSeasons.value + defaultSeason
                _teamSeasons.value = updatedSeasons
                store.writeList(teamSeasonsFile, updatedSeasons)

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
                _seasonPlayers.value = updatedSeasonPlayers
                store.writeList(seasonPlayersFile, updatedSeasonPlayers)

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
                _seasonCoaches.value = updatedSeasonCoaches
                store.writeList(seasonCoachesFile, updatedSeasonCoaches)

                dispatchStore.seedVehiclesForSeason(teamId, defaultSeason.id)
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
            _players.value = updatedPlayers
            store.writeList(playersFile, updatedPlayers)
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
            _coaches.value = updatedCoaches
            store.writeList(coachesFile, updatedCoaches)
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
            val newId = (System.currentTimeMillis()).coerceAtLeast((_teamSeasons.value.maxOfOrNull { it.id } ?: 0L) + 1L)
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
            _teamSeasons.value = updatedSeasons
            store.writeList(teamSeasonsFile, updatedSeasons)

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
                _seasonPlayers.value = allSp
                store.writeList(seasonPlayersFile, allSp)

                val sourceCoaches = _seasonCoaches.value.filter { it.seasonId == copyFromSeasonId }
                val copiedCoaches = SeasonLogic.buildCopiedSeasonCoaches(
                    newSeasonId = newId,
                    sourceCoaches = sourceCoaches,
                    advanceGrades = advanceGrades,
                    deactivateGraduated = deactivateGraduated
                )
                val allSc = _seasonCoaches.value + copiedCoaches
                _seasonCoaches.value = allSc
                store.writeList(seasonCoachesFile, allSc)

                dispatchStore.copyVehiclesForSeason(
                    sourceSeasonId = copyFromSeasonId,
                    newSeasonId = newId,
                    newSeasonPlayers = copiedPlayers,
                    deactivateGraduated = deactivateGraduated
                )
            }

            if (setAsCurrent) {
                syncSeasonToMasterFiles(teamId, newId)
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
            _teamSeasons.value = updated
            store.writeList(teamSeasonsFile, updated)
            if (season.isCurrent) {
                syncSeasonToMasterFiles(season.teamId, season.id)
            }
        }
    }

    private suspend fun setCurrentSeasonLocked(teamId: Long, seasonId: Long) {
        val updated = _teamSeasons.value.map { s ->
            if (s.teamId == teamId) s.copy(isCurrent = s.id == seasonId) else s
        }
        _teamSeasons.value = updated
        store.writeList(teamSeasonsFile, updated)
        syncSeasonToMasterFiles(teamId, seasonId)
    }

    suspend fun setCurrentSeason(teamId: Long, seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            setCurrentSeasonLocked(teamId, seasonId)
        }
    }

    suspend fun deleteSeason(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val target = _teamSeasons.value.find { it.id == seasonId } ?: return@withLock
            val sameTeamSeasons = _teamSeasons.value.filter { it.teamId == target.teamId && it.id != seasonId }
            if (sameTeamSeasons.isEmpty()) return@withLock // 最後の1年度は削除不可

            val remaining = _teamSeasons.value.filter { it.id != seasonId }
            val nextCurrentId = if (target.isCurrent) {
                (sameTeamSeasons.maxByOrNull { it.fiscalYear ?: Int.MIN_VALUE } ?: sameTeamSeasons.first()).id
            } else null
            val updatedSeasons = remaining.map { s ->
                if (nextCurrentId != null && s.id == nextCurrentId) s.copy(isCurrent = true) else s
            }
            _teamSeasons.value = updatedSeasons
            store.writeList(teamSeasonsFile, updatedSeasons)

            val remainingSp = _seasonPlayers.value.filter { it.seasonId != seasonId }
            _seasonPlayers.value = remainingSp
            store.writeList(seasonPlayersFile, remainingSp)

            val remainingSc = _seasonCoaches.value.filter { it.seasonId != seasonId }
            _seasonCoaches.value = remainingSc
            store.writeList(seasonCoachesFile, remainingSc)

            dispatchStore.deleteSeasonVehicles(seasonId)

            if (nextCurrentId != null) {
                syncSeasonToMasterFiles(target.teamId, nextCurrentId)
            }
        }
    }

    suspend fun insertTeamDivision(division: TeamDivision): Long = withContext(ioDispatcher) {
        mutex.withLock {
            val newId = if (division.id > 0L) {
                division.id
            } else {
                System.currentTimeMillis().coerceAtLeast((_teamDivisions.value.maxOfOrNull { it.id } ?: 0L) + 1L)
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
            _teamDivisions.value = updated
            store.writeList(teamDivisionsFile, updated)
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
            _teamDivisions.value = updated
            store.writeList(teamDivisionsFile, updated)
        }
    }

    suspend fun removeDivisionFromRoster(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val remaining = _teamDivisions.value.filterNot { it.id == divisionId }
            _teamDivisions.value = remaining
            store.writeList(teamDivisionsFile, remaining)

            var playersChanged = false
            val updatedPlayers = _players.value.map { p ->
                if (divisionId in p.divisionIds) {
                    playersChanged = true
                    p.copy(divisionIds = p.divisionIds.filterNot { it == divisionId })
                } else p
            }
            if (playersChanged) {
                _players.value = updatedPlayers
                store.writeList(playersFile, updatedPlayers)
            }

            var spChanged = false
            val updatedSp = _seasonPlayers.value.map { sp ->
                if (divisionId in sp.divisionIds) {
                    spChanged = true
                    sp.copy(divisionIds = sp.divisionIds.filterNot { it == divisionId })
                } else sp
            }
            if (spChanged) {
                _seasonPlayers.value = updatedSp
                store.writeList(seasonPlayersFile, updatedSp)
            }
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
        _seasonPlayers.value = current
        store.writeList(seasonPlayersFile, current)

        val season = _teamSeasons.value.find { it.id == normalized.seasonId }
        if (season?.isCurrent == true) {
            val updatedPlayers = _players.value.map { p ->
                if (p.id == normalized.playerId) p.withSeason(normalized) else p
            }
            _players.value = updatedPlayers
            store.writeList(playersFile, updatedPlayers)
        }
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
        _seasonCoaches.value = current
        store.writeList(seasonCoachesFile, current)

        val season = _teamSeasons.value.find { it.id == normalized.seasonId }
        if (season?.isCurrent == true) {
            val updatedCoaches = _coaches.value.map { c ->
                if (c.id == normalized.coachId) c.withSeason(normalized) else c
            }
            _coaches.value = updatedCoaches
            store.writeList(coachesFile, updatedCoaches)
        }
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
                _seasonPlayers.value = updatedSp
                store.writeList(seasonPlayersFile, updatedSp)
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
                _seasonCoaches.value = updatedSc
                store.writeList(seasonCoachesFile, updatedSc)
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
                _players.value = updatedPlayers
                store.writeList(playersFile, updatedPlayers)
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
            _seasonPlayers.value = mergedSp
            store.writeList(seasonPlayersFile, mergedSp)

            if (season.isCurrent) {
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
}
