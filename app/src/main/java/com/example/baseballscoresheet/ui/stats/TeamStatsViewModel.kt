package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CsvImportMode
import com.example.baseballscoresheet.data.CsvParseResult
import com.example.baseballscoresheet.data.CsvStatsImporter
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomMetricFormat
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerAbilityCalculator
import com.example.baseballscoresheet.data.PlayerAbilityProfile
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.StatsTrendCalculator
import com.example.baseballscoresheet.data.StatsTrendSnapshot
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamGrowthQuestCalculator
import com.example.baseballscoresheet.data.TeamGrowthSummary
import com.example.baseballscoresheet.data.TeamPowerRadar
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.data.TrendDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BatterSortKey(val label: String) {
    GAMES("試合"),
    PA("打席"),
    AB("打数"),
    HITS("安打"),
    AVG("打率"),
    OBP("出塁率"),
    SLG("長打率"),
    OPS("OPS"),
    ISO("ISO"),
    BABIP("BABIP"),
    K_RATE("三振率"),
    BB_PER_K("BB/K"),
    PA_PER_K("PA/K"),
    RUNS("得点"),
    RBI("打点"),
    SB("盗塁"),
    BB_HBP("四死球"),
    WALKS("四球"),
    HBP("死球"),
    SO("三振"),
    RP_G("RP/G"),
    RP_PA("RP/PA"),
    RISP_AVG("得点圏"),
    P_PA("球/打席")
}

data class BatterQualificationFilter(
    val mode: Mode = Mode.ALL,
    val minGames: Int = 0,
    val minPa: Int = 0
) {
    enum class Mode { ALL, QUALIFIED, CUSTOM }

    fun matches(
        batter: BatterStats,
        teamGames: Int,
        factor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR
    ): Boolean = when (mode) {
        Mode.ALL -> true
        Mode.QUALIFIED -> batter.pa >= qualifiedMinPa(teamGames, factor)
        Mode.CUSTOM -> batter.games >= minGames.coerceAtLeast(0) &&
            batter.pa >= minPa.coerceAtLeast(0)
    }

    fun activeLabel(
        teamGames: Int,
        factor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR
    ): String? = when (mode) {
        Mode.ALL -> null
        Mode.QUALIFIED -> "規定(${qualifiedMinPa(teamGames, factor)}打席〜)"
        Mode.CUSTOM -> {
            val parts = buildList {
                if (minGames > 0) add("${minGames}試合")
                if (minPa > 0) add("${minPa}打席")
            }
            if (parts.isEmpty()) null else "${parts.joinToString("・")}〜"
        }
    }

    val isActive: Boolean
        get() = when (mode) {
            Mode.ALL -> false
            Mode.QUALIFIED -> true
            Mode.CUSTOM -> minGames > 0 || minPa > 0
        }

    fun qualifiedMinPa(
        teamGames: Int,
        factor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR
    ): Int = Companion.qualifiedMinPa(teamGames, factor)

    companion object {
        fun qualifiedMinPa(
            teamGames: Int,
            factor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR
        ): Int = if (teamGames <= 0 || !factor.isFinite() || factor <= 0.0) {
            0
        } else {
            kotlin.math.ceil(teamGames * factor).toInt().coerceAtLeast(1)
        }
    }
}

data class PitcherQualificationFilter(
    val mode: Mode = Mode.ALL,
    val minGames: Int = 0,
    val minInnings: Int = 0
) {
    enum class Mode { ALL, QUALIFIED, CUSTOM }

    fun matches(
        pitcher: PitcherStats,
        teamGames: Int,
        factor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR
    ): Boolean = when (mode) {
        Mode.ALL -> true
        Mode.QUALIFIED -> pitcher.outsRecorded >= qualifiedMinOuts(teamGames, factor)
        Mode.CUSTOM -> pitcher.games >= minGames.coerceAtLeast(0) &&
            pitcher.outsRecorded >= minInnings.coerceAtLeast(0) * 3
    }

    fun activeLabel(
        teamGames: Int,
        factor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR
    ): String? = when (mode) {
        Mode.ALL -> null
        Mode.QUALIFIED -> "規定(${formatOutsAsInnings(qualifiedMinOuts(teamGames, factor))}回〜)"
        Mode.CUSTOM -> {
            val parts = buildList {
                if (minGames > 0) add("${minGames}登板")
                if (minInnings > 0) add("${minInnings}回")
            }
            if (parts.isEmpty()) null else "${parts.joinToString("・")}〜"
        }
    }

    val isActive: Boolean
        get() = when (mode) {
            Mode.ALL -> false
            Mode.QUALIFIED -> true
            Mode.CUSTOM -> minGames > 0 || minInnings > 0
        }

    fun qualifiedMinOuts(
        teamGames: Int,
        factor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR
    ): Int = Companion.qualifiedMinOuts(teamGames, factor)

    companion object {
        fun qualifiedMinOuts(
            teamGames: Int,
            factor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR
        ): Int = if (teamGames <= 0 || !factor.isFinite() || factor <= 0.0) {
            0
        } else {
            kotlin.math.round(teamGames * factor * 3.0).toInt().coerceAtLeast(1)
        }

        fun formatOutsAsInnings(outs: Int): String {
            val safe = outs.coerceAtLeast(0)
            val full = safe / 3
            val rem = safe % 3
            return if (rem == 0) "$full" else "$full.$rem"
        }
    }
}

enum class PitcherSortKey(val label: String) {
    IP("投球回"),
    GAMES("登板"),
    PITCHES("投球数"),
    ERA("防御率"),
    WHIP("WHIP"),
    K_PER_BASE("奪三振率"),
    BB_PER_BASE("与四球率"),
    BB_HBP_PER_BASE("四死球率"),
    SO("奪三振"),
    RUNS("失点"),
    HITS("被安打"),
    WALKS("与四球"),
    HBP("与死球"),
    K_BB("K/BB"),
    K_MINUS_BB("K-BB%"),
    OPW("OPW"),
    K_OUT_RATE("三振アウト率"),
    P_IP("球/回"),
    STRIKE_RATE("S%")
}

data class TeamStatsUiState(
    val isLoading: Boolean = true,
    val filter: StatsFilterConfig = StatsFilterConfig(),
    val snapshot: TeamStatsSnapshot = TeamStatsSnapshot(
        myTeam = null,
        filteredGameCount = 0,
        record = com.example.baseballscoresheet.data.TeamRecordSummary(),
        teamBatting = BatterStats(-1L, "", Player.UNIFORM_NUMBER_NONE),
        teamPitching = PitcherStats(-1L, "", Player.UNIFORM_NUMBER_NONE),
        batters = emptyList(),
        pitchers = emptyList()
    ),
    val batterQualification: BatterQualificationFilter = BatterQualificationFilter(),
    val pitcherQualification: PitcherQualificationFilter = PitcherQualificationFilter(),
    val filteredBatters: List<BatterStats> = emptyList(),
    val filteredPitchers: List<PitcherStats> = emptyList(),
    val batterSortKey: BatterSortKey = BatterSortKey.PA,
    val batterSortDesc: Boolean = true,
    val pitcherSortKey: PitcherSortKey = PitcherSortKey.IP,
    val pitcherSortDesc: Boolean = true,
    val myPlayers: List<Player> = emptyList(),
    val myTeamDivisions: List<TeamDivision> = emptyList(),
    val myTeamSeasons: List<TeamSeason> = emptyList(),
    val seasonPlayers: List<SeasonPlayer> = emptyList(),
    val opponentTeams: List<Team> = emptyList(),
    val availableTournaments: List<String> = emptyList(),
    val availableLocations: List<String> = emptyList(),
    val manualGames: List<Game> = emptyList(),
    val customMetrics: List<CustomStatsMetric> = emptyList(),
    val defaultPeriod: StatsPeriodFilter = StatsPeriodFilter.THIS_FISCAL_YEAR,
    val defaultPeriodLabel: String = StatsPeriodFilter.THIS_FISCAL_YEAR.label,
    val hiddenSummaryKeys: Set<String> = emptySet(),
    val hiddenBattingKeys: Set<String> = emptySet(),
    val hiddenPitchingKeys: Set<String> = emptySet(),
    val qualifiedPaFactor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR,
    val qualifiedInningsFactor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR,
    val trendSnapshot: StatsTrendSnapshot = StatsTrendSnapshot.empty(),
    val showTrendBadges: Boolean = true,
    val trendRecentGames: Int = StatsTrendCalculator.DEFAULT_RECENT_WINDOW_GAMES,
    val playerAbilityProfiles: Map<Long, PlayerAbilityProfile> = emptyMap(),
    val teamGrowthSummary: TeamGrowthSummary = TeamGrowthSummary(
        teamTitle = "",
        teamTitleDescription = "",
        currentPower = TeamPowerRadar(0, 0, 0, 0, 0),
        growthTimeline = emptyList(),
        milestones = emptyList(),
        quests = emptyList()
    )
)

enum class CsvDuplicateMergePolicy(val label: String) {
    SKIP_EXISTING("既存を維持"),
    SUM("既存と合算"),
    OVERWRITE("上書き")
}

class TeamStatsViewModel(
    private val repository: DataRepository,
    private val scope: CoroutineScope
) {
    private val filterFlow = MutableStateFlow(StatsFilterConfig())
    private val sortFlow = MutableStateFlow(SortState())
    private val batterQualificationFlow = MutableStateFlow(BatterQualificationFilter())
    private val pitcherQualificationFlow = MutableStateFlow(PitcherQualificationFilter())
    private val trendConfigFlow = MutableStateFlow(
        TrendConfig(
            showBadges = true,
            recentWindowGames = StatsTrendCalculator.DEFAULT_RECENT_WINDOW_GAMES
        )
    )

    init {
        scope.launch {
            val settings = repository.appSettings.first()
            val savedPeriod = StatsPeriodFilter.fromKey(settings.defaultStatsPeriod)
            filterFlow.update {
                it.copy(
                    period = savedPeriod,
                    customStartDate = settings.defaultStatsCustomStart,
                    customEndDate = settings.defaultStatsCustomEnd
                )
            }
        }
    }

    private data class SortState(
        val batterKey: BatterSortKey = BatterSortKey.PA,
        val batterDesc: Boolean = true,
        val pitcherKey: PitcherSortKey = PitcherSortKey.IP,
        val pitcherDesc: Boolean = true
    )

    private data class TrendConfig(
        val showBadges: Boolean = true,
        val recentWindowGames: Int = StatsTrendCalculator.DEFAULT_RECENT_WINDOW_GAMES
    )

    private data class AuxiliaryData(
        val divisions: List<TeamDivision>,
        val seasons: List<TeamSeason>,
        val seasonPlayers: List<SeasonPlayer>,
        val lineups: List<GameLineup>,
        val substitutions: List<GameSubstitution>,
        val attendanceRecords: List<AttendanceRecord>
    )

    val uiState: StateFlow<TeamStatsUiState> = combine(
        combine(
            repository.teams,
            repository.players,
            repository.games,
            repository.pitchRecords,
            repository.appSettings
        ) { teams, players, games, records, settings ->
            RawData(
                teams = teams,
                players = players,
                games = games,
                records = records,
                defaultStatsPeriodKey = settings.defaultStatsPeriod,
                customMetrics = settings.customStatsMetrics,
                hiddenSummaryKeys = settings.statsHiddenSummaryKeys.toSet(),
                hiddenBattingKeys = settings.statsHiddenBattingKeys.toSet(),
                hiddenPitchingKeys = settings.statsHiddenPitchingKeys.toSet(),
                savedLocations = settings.savedLocations,
                savedTournaments = settings.savedTournaments,
                qualifiedPaFactor = AppSettings.clampQualificationFactor(settings.statsQualifiedPaFactor),
                qualifiedInningsFactor = AppSettings.clampQualificationFactor(settings.statsQualifiedInningsFactor),
                customTeamQuestTargets = settings.customTeamQuestTargets
            )
        },
        combine(
            combine(
                repository.teamDivisions,
                repository.teamSeasons,
                repository.seasonPlayers
            ) { divisions, seasons, seasonPlayers ->
                Triple(divisions, seasons, seasonPlayers)
            },
            combine(
                repository.lineups,
                repository.substitutions,
                repository.attendanceRecords
            ) { lineups, substitutions, attendanceRecords ->
                Triple(lineups, substitutions, attendanceRecords)
            }
        ) { (divisions, seasons, seasonPlayers), (lineups, substitutions, attendanceRecords) ->
            AuxiliaryData(
                divisions = divisions,
                seasons = seasons,
                seasonPlayers = seasonPlayers,
                lineups = lineups,
                substitutions = substitutions,
                attendanceRecords = attendanceRecords
            )
        },
        filterFlow,
        sortFlow,
        combine(
            batterQualificationFlow,
            pitcherQualificationFlow,
            trendConfigFlow
        ) { bq, pq, tc -> Triple(bq, pq, tc) }
    ) { raw, aux, filter, sort, (batterQual, pitcherQual, trendConfig) ->
        val allDivisions = aux.divisions
        val allSeasons = aux.seasons
        val allSeasonPlayers = aux.seasonPlayers
        val myTeamId = raw.teams.firstOrNull { it.isMyTeam }?.id
        val myTeamSeasons = if (myTeamId != null) {
            allSeasons
                .filter { it.teamId == myTeamId }
                .sortedByDescending { it.fiscalYear ?: Int.MIN_VALUE }
        } else {
            emptyList()
        }
        val currentSeason = SeasonLogic.resolveCurrentSeason(allSeasons, myTeamId)
        val snap = StatsCalculator.calculate(
            teams = raw.teams,
            players = raw.players,
            games = raw.games,
            pitchRecords = raw.records,
            filter = filter,
            currentSeason = currentSeason
        )
        val trendSnap = StatsTrendCalculator.calculate(
            teams = raw.teams,
            players = raw.players,
            games = raw.games,
            pitchRecords = raw.records,
            filter = filter,
            recentWindowGames = trendConfig.recentWindowGames,
            currentSeason = currentSeason
        )
        val risingPlayerIds = buildSet {
            trendSnap.batterTrends.forEach { (id, summary) ->
                if (summary.primaryTrend?.direction == TrendDirection.UP) add(id)
            }
            trendSnap.pitcherTrends.forEach { (id, summary) ->
                if (summary.primaryTrend?.direction == TrendDirection.UP) add(id)
            }
        }
        val abilityProfiles = PlayerAbilityCalculator.calculateAll(
            teams = raw.teams,
            players = raw.players,
            games = raw.games,
            pitchRecords = raw.records,
            lineups = aux.lineups,
            substitutions = aux.substitutions,
            attendanceRecords = aux.attendanceRecords,
            filter = filter,
            snapshot = snap,
            risingPlayerIds = risingPlayerIds,
            currentSeason = currentSeason
        )
        val growthSummary = TeamGrowthQuestCalculator.calculate(
            teams = raw.teams,
            players = raw.players,
            games = raw.games,
            pitchRecords = raw.records,
            filter = filter,
            snapshot = snap,
            customQuestTargets = raw.customTeamQuestTargets,
            currentSeason = currentSeason
        )
        val sortedBatters = sortBatters(snap.batters, sort.batterKey, sort.batterDesc)
        val sortedPitchers = sortPitchers(snap.pitchers, sort.pitcherKey, sort.pitcherDesc)
        val filteredBatters = sortedBatters.filter { batterQual.matches(it, snap.filteredGameCount, raw.qualifiedPaFactor) }
        val filteredPitchers = sortedPitchers.filter { pitcherQual.matches(it, snap.filteredGameCount, raw.qualifiedInningsFactor) }
        val myPlayers = if (myTeamId != null) {
            raw.players.filter { it.teamId == myTeamId && !it.isTemporary }
                .sortedWith(compareBy<Player> { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE }.thenBy { it.name })
        } else {
            emptyList()
        }
        val myTeamDivisions = if (myTeamId != null) {
            allDivisions
                .filter { it.teamId == myTeamId && it.isActive }
                .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
        } else {
            emptyList()
        }
        val opponents = raw.teams.filter { it.isSelectableOpponent }.sortedBy { it.name }
        val myGames = if (myTeamId != null) {
            raw.games.filter { it.homeTeamId == myTeamId || it.visitorTeamId == myTeamId }
        } else {
            emptyList()
        }
        val availableTournaments = (raw.savedTournaments.map { it.trim() } + myGames.map { it.tournamentName.trim() })
            .filter { it.isNotBlank() }
            .distinct()
        val availableLocations = (raw.savedLocations.map { it.trim() } + myGames.map { it.location.trim() })
            .filter { it.isNotBlank() }
            .distinct()
        val manualGames = myGames
            .filter { !it.isScoreSheetGame }
            .sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })
        val defaultPeriod = StatsPeriodFilter.fromKey(raw.defaultStatsPeriodKey)

        TeamStatsUiState(
            isLoading = false,
            filter = filter,
            snapshot = snap.copy(
                batters = sortedBatters,
                pitchers = sortedPitchers
            ),
            batterQualification = batterQual,
            pitcherQualification = pitcherQual,
            filteredBatters = filteredBatters,
            filteredPitchers = filteredPitchers,
            batterSortKey = sort.batterKey,
            batterSortDesc = sort.batterDesc,
            pitcherSortKey = sort.pitcherKey,
            pitcherSortDesc = sort.pitcherDesc,
            myPlayers = myPlayers,
            myTeamDivisions = myTeamDivisions,
            myTeamSeasons = myTeamSeasons,
            seasonPlayers = allSeasonPlayers,
            opponentTeams = opponents,
            availableTournaments = availableTournaments,
            availableLocations = availableLocations,
            manualGames = manualGames,
            customMetrics = raw.customMetrics,
            defaultPeriod = defaultPeriod,
            defaultPeriodLabel = defaultPeriod.label,
            hiddenSummaryKeys = raw.hiddenSummaryKeys,
            hiddenBattingKeys = raw.hiddenBattingKeys,
            hiddenPitchingKeys = raw.hiddenPitchingKeys,
            qualifiedPaFactor = raw.qualifiedPaFactor,
            qualifiedInningsFactor = raw.qualifiedInningsFactor,
            trendSnapshot = trendSnap,
            showTrendBadges = trendConfig.showBadges,
            trendRecentGames = trendConfig.recentWindowGames,
            playerAbilityProfiles = abilityProfiles,
            teamGrowthSummary = growthSummary
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TeamStatsUiState()
    )

    private data class RawData(
        val teams: List<Team>,
        val players: List<Player>,
        val games: List<Game>,
        val records: List<com.example.baseballscoresheet.data.PitchRecord>,
        val defaultStatsPeriodKey: String,
        val customMetrics: List<CustomStatsMetric>,
        val hiddenSummaryKeys: Set<String>,
        val hiddenBattingKeys: Set<String>,
        val hiddenPitchingKeys: Set<String>,
        val savedLocations: List<String>,
        val savedTournaments: List<String>,
        val qualifiedPaFactor: Double,
        val qualifiedInningsFactor: Double,
        val customTeamQuestTargets: Map<String, Int>
    )

    fun setShowTrendBadges(enabled: Boolean) {
        trendConfigFlow.update { it.copy(showBadges = enabled) }
    }

    fun setTrendRecentGames(windowGames: Int) {
        val safeWindow = windowGames.coerceIn(2, 15)
        trendConfigFlow.update { it.copy(recentWindowGames = safeWindow) }
    }

    fun updateCustomTeamQuestTargets(targets: Map<String, Int>) {
        scope.launch {
            repository.updateCustomTeamQuestTargets(targets)
        }
    }

    fun setPeriod(period: StatsPeriodFilter) {
        filterFlow.update { it.copy(period = period) }
    }

    fun setCustomDateRange(startDate: String, endDate: String) {
        filterFlow.update {
            it.copy(
                period = StatsPeriodFilter.CUSTOM,
                customStartDate = startDate.trim(),
                customEndDate = endDate.trim()
            )
        }
    }

    fun setGameType(gameType: StatsGameTypeFilter) {
        filterFlow.update { it.copy(gameType = gameType) }
    }

    fun setBaseInnings(innings: Int) {
        filterFlow.update { it.copy(baseInnings = innings) }
    }

    fun setEraRunBasis(basis: EraRunBasis) {
        filterFlow.update { it.copy(eraRunBasis = basis) }
    }

    fun setTournament(tournamentName: String) {
        filterFlow.update { it.copy(tournamentName = tournamentName.trim()) }
    }

    fun setDivision(divisionId: Long?) {
        filterFlow.update { it.copy(divisionId = divisionId) }
    }

    fun setRecentGamesLimit(limit: Int?) {
        filterFlow.update { it.copy(recentGamesLimit = limit?.takeIf { n -> n > 0 }) }
    }

    fun setBatterQualification(filter: BatterQualificationFilter) {
        val normalized = if (filter.mode == BatterQualificationFilter.Mode.CUSTOM) {
            val safeGames = filter.minGames.coerceAtLeast(0)
            val safePa = filter.minPa.coerceAtLeast(0)
            if (safeGames == 0 && safePa == 0) {
                BatterQualificationFilter(mode = BatterQualificationFilter.Mode.ALL)
            } else {
                filter.copy(minGames = safeGames, minPa = safePa)
            }
        } else {
            filter
        }
        batterQualificationFlow.value = normalized
    }

    fun setPitcherQualification(filter: PitcherQualificationFilter) {
        val normalized = if (filter.mode == PitcherQualificationFilter.Mode.CUSTOM) {
            val safeGames = filter.minGames.coerceAtLeast(0)
            val safeInnings = filter.minInnings.coerceAtLeast(0)
            if (safeGames == 0 && safeInnings == 0) {
                PitcherQualificationFilter(mode = PitcherQualificationFilter.Mode.ALL)
            } else {
                filter.copy(minGames = safeGames, minInnings = safeInnings)
            }
        } else {
            filter
        }
        pitcherQualificationFlow.value = normalized
    }

    fun updateDisplaySettings(
        hiddenSummaryKeys: Set<String>,
        hiddenBattingKeys: Set<String>,
        hiddenPitchingKeys: Set<String>
    ) {
        scope.launch {
            repository.updateStatsDisplaySettings(
                hiddenSummaryKeys = hiddenSummaryKeys.toList(),
                hiddenBattingKeys = hiddenBattingKeys.toList(),
                hiddenPitchingKeys = hiddenPitchingKeys.toList()
            )
        }
    }

    fun deleteManualGame(gameId: Long) {
        scope.launch {
            repository.deleteGame(gameId)
        }
    }

    fun deleteManualGames(gameIds: Set<Long>) {
        if (gameIds.isEmpty()) return
        scope.launch {
            gameIds.forEach { id ->
                repository.deleteGame(id)
            }
        }
    }

    fun updateManualGamesDivision(gameIds: Set<Long>, divisionId: Long?) {
        if (gameIds.isEmpty()) return
        scope.launch {
            val existingGames = repository.games.first()
            existingGames
                .filter { it.id in gameIds && !it.isScoreSheetGame }
                .forEach { game ->
                    if (game.divisionId != divisionId) {
                        repository.insertGame(game.copy(divisionId = divisionId))
                    }
                }
        }
    }

    private val customMetricsMutex = kotlinx.coroutines.sync.Mutex()

    fun upsertCustomMetric(
        existingId: Long?,
        name: String,
        target: CustomMetricTarget,
        formula: String,
        format: CustomMetricFormat,
        higherIsBetter: Boolean
    ): String? {
        val trimmedFormula = formula.trim()
        val validationError = CustomMetricEvaluator.validate(trimmedFormula, target)
        if (validationError != null) return validationError
        val metric = CustomStatsMetric(
            id = existingId ?: System.currentTimeMillis(),
            name = name.trim(),
            target = target,
            formula = trimmedFormula,
            format = format,
            higherIsBetter = higherIsBetter
        )
        scope.launch {
            customMetricsMutex.lock()
            try {
                val current = repository.appSettings.first().customStatsMetrics
                val updated = if (existingId != null && current.any { it.id == existingId }) {
                    current.map { if (it.id == existingId) metric else it }
                } else {
                    current + metric
                }
                repository.updateCustomStatsMetrics(updated)
            } finally {
                customMetricsMutex.unlock()
            }
        }
        return null
    }

    fun deleteCustomMetric(metricId: Long) {
        scope.launch {
            customMetricsMutex.lock()
            try {
                val current = repository.appSettings.first().customStatsMetrics
                repository.updateCustomStatsMetrics(current.filter { it.id != metricId })
            } finally {
                customMetricsMutex.unlock()
            }
        }
    }

    fun saveCurrentPeriodAsDefault() {
        val current = filterFlow.value
        saveDefaultPeriod(current.period, current.customStartDate, current.customEndDate)
    }

    fun saveDefaultPeriod(
        period: StatsPeriodFilter,
        customStart: String = "",
        customEnd: String = ""
    ) {
        scope.launch {
            repository.updateDefaultStatsPeriod(
                periodKey = period.name,
                customStart = customStart,
                customEnd = customEnd
            )
        }
    }

    fun updateQualificationFactors(paFactor: Double, inningsFactor: Double) {
        scope.launch {
            repository.updateStatsQualificationFactors(
                paFactor = AppSettings.clampQualificationFactor(paFactor),
                inningsFactor = AppSettings.clampQualificationFactor(inningsFactor)
            )
        }
    }

    fun toggleBatterSort(key: BatterSortKey) {
        sortFlow.update { current ->
            if (current.batterKey == key) {
                current.copy(batterDesc = !current.batterDesc)
            } else {
                current.copy(batterKey = key, batterDesc = true)
            }
        }
    }

    fun togglePitcherSort(key: PitcherSortKey) {
        sortFlow.update { current ->
            if (current.pitcherKey == key) {
                current.copy(pitcherDesc = !current.pitcherDesc)
            } else {
                val defaultDesc = key != PitcherSortKey.ERA && key != PitcherSortKey.WHIP &&
                    key != PitcherSortKey.BB_PER_BASE && key != PitcherSortKey.BB_HBP_PER_BASE
                current.copy(pitcherKey = key, pitcherDesc = defaultDesc)
            }
        }
    }

    suspend fun saveManualGame(
        date: String,
        opponentTeamId: Long?,
        newOpponentName: String,
        myTeamScore: Int,
        opponentScore: Int,
        gameType: StatsGameTypeFilter,
        tournamentName: String = "",
        location: String = "",
        memo: String,
        batterLines: List<ManualBatterLine>,
        pitcherLines: List<ManualPitcherLine>,
        divisionId: Long? = null,
        newOpponentAbbr: String = "",
        endReason: String = "",
        editGameId: Long? = null
    ): Boolean = saveManualGameToRepository(
        repository = repository,
        myTeam = uiState.value.snapshot.myTeam,
        date = date,
        opponentTeamId = opponentTeamId,
        newOpponentName = newOpponentName,
        myTeamScore = myTeamScore,
        opponentScore = opponentScore,
        gameType = gameType,
        tournamentName = tournamentName,
        location = location,
        memo = memo,
        batterLines = batterLines,
        pitcherLines = pitcherLines,
        divisionId = divisionId,
        newOpponentAbbr = newOpponentAbbr,
        endReason = endReason,
        editGameId = editGameId
    )

    fun parseCsv(
        rawText: String,
        mode: CsvImportMode,
        fiscalYear: Int? = null
    ): CsvParseResult {
        val state = uiState.value
        val playersForParse = CsvStatsImporter.applySeasonSnapshot(
            players = state.myPlayers,
            seasons = state.myTeamSeasons,
            seasonPlayers = state.seasonPlayers,
            fiscalYear = fiscalYear
        )
        return CsvStatsImporter.parse(rawText, mode, playersForParse)
    }

    suspend fun saveImportedCsv(
        date: String,
        label: String,
        gameCount: Int,
        wins: Int?,
        losses: Int?,
        draws: Int?,
        myTeamScore: Int,
        opponentScore: Int,
        parseResult: CsvParseResult,
        divisionId: Long? = null
    ): Boolean {
        val myTeam = uiState.value.snapshot.myTeam ?: return false
        val matchedBatters = aggregateDuplicateBatterLines(
            parseResult.batterRows
                .filter { it.matchedPlayer != null }
                .map { it.line }
        )
        val matchedPitchers = aggregateDuplicatePitcherLines(
            parseResult.pitcherRows
                .filter { it.matchedPlayer != null }
                .map { it.line }
        )
        if (matchedBatters.isEmpty() && matchedPitchers.isEmpty()) return false

        val existingTeamsForId = repository.teams.first()
        val existingGamesForId = repository.games.first()
        val nowId = maxOf(
            existingTeamsForId.maxOfOrNull { it.id } ?: 0L,
            existingGamesForId.maxOfOrNull { it.id } ?: 0L,
            System.currentTimeMillis()
        )
        val existingImportOpponent = existingTeamsForId.firstOrNull { !it.isMyTeam && it.name == "CSV取り込み" }
        val opponentId = if (existingImportOpponent != null) {
            existingImportOpponent.id
        } else {
            val team = Team(
                id = nowId + 1L,
                name = "CSV取り込み",
                abbreviation = "CSV",
                isMyTeam = false,
                isHiddenFromPicker = true
            )
            repository.insertTeam(team)
            team.id
        }

        val game = Game(
            id = nowId + 2L,
            date = date.trim(),
            homeTeamId = myTeam.id,
            visitorTeamId = opponentId,
            location = "",
            memo = label.trim().ifEmpty { "CSV取り込み (${parseResult.mode.label})" },
            isFinished = true,
            divisionId = divisionId,
            manualStats = ManualGameStats(
                myTeamScore = myTeamScore.coerceAtLeast(0),
                opponentScore = opponentScore.coerceAtLeast(0),
                batterLines = matchedBatters,
                pitcherLines = matchedPitchers,
                sourceLabel = "csv_import",
                gameCountOverride = gameCount.coerceAtLeast(0),
                winsOverride = wins?.coerceAtLeast(0),
                lossesOverride = losses?.coerceAtLeast(0),
                drawsOverride = draws?.coerceAtLeast(0)
            )
        )
        repository.insertGame(game)
        return true
    }

    /**
     * 複数試合対応の CSV / TSV インポート保存処理。
     * 同じ「日付＋対戦相手」（部門が指定されている場合は部門整合も考慮）の既存手動試合があればマージ更新し、無ければ新規試合として保存する。
     * 戻り値は保存・更新した試合数。
     */
    suspend fun saveImportedCsvGames(
        fallbackDate: String,
        fallbackOpponentName: String,
        fallbackTournamentName: String,
        parseResult: CsvParseResult,
        fallbackDivisionId: Long? = null,
        duplicatePolicy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING
    ): Int {
        val myTeam = uiState.value.snapshot.myTeam
            ?: repository.teams.first().let { teams -> teams.find { it.isMyTeam } ?: teams.firstOrNull() }
            ?: return 0
        val myDivisions = uiState.value.myTeamDivisions
        val existingTeams = repository.teams.first().toMutableList()
        val existingGames = repository.games.first().toMutableList()
        var seqId = maxOf(
            existingTeams.maxOfOrNull { it.id } ?: 0L,
            existingGames.maxOfOrNull { it.id } ?: 0L,
            System.currentTimeMillis()
        )

        suspend fun resolveOpponentId(rawName: String): Long {
            val name = rawName.trim().ifEmpty { "対戦相手" }
            existingTeams.firstOrNull { !it.isMyTeam && it.name == name }?.let { return it.id }
            val newTeam = Team(
                id = ++seqId,
                name = name,
                abbreviation = name.take(3),
                isMyTeam = false
            )
            repository.insertTeam(newTeam)
            existingTeams.add(newTeam)
            return newTeam.id
        }

        fun findMatchingManualGames(
            date: String,
            opponentId: Long,
            targetDivisionId: Long?,
            excludeGameIds: Set<Long> = emptySet()
        ): List<Game> =
            existingGames
                .filter { g ->
                    g.id !in excludeGameIds &&
                        !g.isScoreSheetGame &&
                        g.date == date &&
                        ((g.homeTeamId == myTeam.id && g.visitorTeamId == opponentId) ||
                            (g.visitorTeamId == myTeam.id && g.homeTeamId == opponentId)) &&
                        g.divisionId == targetDivisionId
                }
                .sortedBy { it.id }

        fun findMatchingManualGame(
            date: String,
            opponentId: Long,
            targetDivisionId: Long?,
            excludeGameIds: Set<Long> = emptySet()
        ): Game? = findMatchingManualGames(date, opponentId, targetDivisionId, excludeGameIds).firstOrNull()

        val normalizedFallbackDate = SeasonLogic.normalizeDateOrNull(fallbackDate) ?: fallbackDate.trim()

        var savedGamesCount = 0

        when (parseResult.mode) {
            CsvImportMode.GAME_RESULTS -> {
                val validRows = parseResult.gameResultRows.filter { it.isValid }
                val importedLocations = mutableListOf<String>()
                val importedTournaments = mutableListOf<String>()
                val processedGameIds = mutableSetOf<Long>()
                for (row in validRows) {
                    val oppId = resolveOpponentId(row.opponentName)
                    val resolvedHomeId = if (row.isHome) myTeam.id else oppId
                    val resolvedVisitorId = if (row.isHome) oppId else myTeam.id
                    val resolvedDivisionId = CsvStatsImporter.resolveDivisionId(
                        rawDivisionName = row.divisionName,
                        divisions = myDivisions,
                        fallbackDivisionId = fallbackDivisionId
                    )
                    val existingScoreSheet = if (duplicatePolicy == CsvDuplicateMergePolicy.SKIP_EXISTING) {
                        existingGames.firstOrNull { g ->
                            val matchesHome = g.homeTeamId == myTeam.id && g.visitorTeamId == oppId
                            val matchesAway = g.visitorTeamId == myTeam.id && g.homeTeamId == oppId
                            val matchesMeta = g.isScoreSheetGame && g.date == row.date && g.divisionId == resolvedDivisionId
                            g.id !in processedGameIds && matchesMeta && (matchesHome || matchesAway)
                        }
                    } else {
                        null
                    }
                    val existing = if (existingScoreSheet == null) {
                        findMatchingManualGame(
                            date = row.date,
                            opponentId = oppId,
                            targetDivisionId = resolvedDivisionId,
                            excludeGameIds = processedGameIds
                        )
                    } else {
                        null
                    }
                    val skipGame = existingScoreSheet ?: existing.takeIf { duplicatePolicy == CsvDuplicateMergePolicy.SKIP_EXISTING }
                    if (skipGame != null) {
                        processedGameIds.add(skipGame.id)
                        continue
                    }
                    val updatedGame = if (existing != null) {
                        val prevStats = existing.manualStats ?: ManualGameStats()
                        existing.copy(
                            homeTeamId = resolvedHomeId,
                            visitorTeamId = resolvedVisitorId,
                            location = row.location.ifBlank { existing.location },
                            tournamentName = row.tournamentName.ifBlank { existing.tournamentName },
                            memo = row.memo.ifBlank { existing.memo },
                            isTeeBall = if (parseResult.hasGameTypeColumn) row.gameType == StatsGameTypeFilter.TEE_BALL else existing.isTeeBall,
                            isTossBall = if (parseResult.hasGameTypeColumn) row.gameType == StatsGameTypeFilter.TOSS_BALL else existing.isTossBall,
                            divisionId = resolvedDivisionId ?: existing.divisionId,
                            manualStats = prevStats.copy(
                                myTeamScore = row.myTeamScore,
                                opponentScore = row.opponentScore,
                                gameCountOverride = 1,
                                winsOverride = null,
                                lossesOverride = null,
                                drawsOverride = null
                            )
                        )
                    } else {
                        Game(
                            id = ++seqId,
                            date = row.date,
                            homeTeamId = resolvedHomeId,
                            visitorTeamId = resolvedVisitorId,
                            location = row.location,
                            memo = row.memo,
                            tournamentName = row.tournamentName,
                            isFinished = true,
                            isTeeBall = row.gameType == StatsGameTypeFilter.TEE_BALL,
                            isTossBall = row.gameType == StatsGameTypeFilter.TOSS_BALL,
                            divisionId = resolvedDivisionId,
                            manualStats = ManualGameStats(
                                myTeamScore = row.myTeamScore,
                                opponentScore = row.opponentScore,
                                sourceLabel = "csv_import",
                                gameCountOverride = 1
                            )
                        )
                    }
                    repository.insertGame(updatedGame)
                    existingGames.removeAll { it.id == updatedGame.id }
                    existingGames.add(updatedGame)
                    processedGameIds.add(updatedGame.id)
                    if (row.location.isNotBlank()) importedLocations.add(row.location)
                    if (row.tournamentName.isNotBlank()) importedTournaments.add(row.tournamentName)
                    savedGamesCount++
                }
                if (importedLocations.isNotEmpty() || importedTournaments.isNotEmpty()) {
                    val currentSettings = repository.appSettings.first()
                    if (importedLocations.isNotEmpty()) {
                        val mergedLocations = (currentSettings.savedLocations + importedLocations).distinct()
                        if (mergedLocations.size != currentSettings.savedLocations.size) {
                            repository.updateSavedLocations(mergedLocations)
                        }
                    }
                    if (importedTournaments.isNotEmpty()) {
                        val mergedTournaments = (currentSettings.savedTournaments + importedTournaments).distinct()
                        if (mergedTournaments.size != currentSettings.savedTournaments.size) {
                            repository.updateSavedTournaments(mergedTournaments)
                        }
                    }
                }
            }

            CsvImportMode.BATTING -> {
                val matched = parseResult.batterRows.filter { it.matchedPlayer != null && it.errorReason == null }
                val grouped = matched.groupBy { row ->
                    val rawDate = row.date.ifBlank { normalizedFallbackDate }
                    val d = SeasonLogic.normalizeDateOrNull(rawDate) ?: rawDate
                    val o = row.opponentName.ifBlank { fallbackOpponentName.trim().ifEmpty { "対戦相手" } }
                    val divId = CsvStatsImporter.resolveDivisionId(
                        rawDivisionName = row.divisionName,
                        divisions = myDivisions,
                        fallbackDivisionId = fallbackDivisionId
                    )
                    Triple(d, o, divId)
                }
                for ((key, rows) in grouped) {
                    val (gameDate, oppName, resolvedDivisionId) = key
                    val validDate = SeasonLogic.normalizeDateOrNull(gameDate) ?: continue
                    val tournament = rows.firstOrNull { it.tournamentName.isNotBlank() }?.tournamentName
                        ?: fallbackTournamentName.trim()
                    val oppId = resolveOpponentId(oppName)
                    val matchingGames = findMatchingManualGames(validDate, oppId, resolvedDivisionId)
                    val maxOccurrences = rows.groupingBy { it.line.playerId }.eachCount().values.maxOrNull() ?: 1
                    if (matchingGames.size >= 2 && maxOccurrences >= 2) {
                        // 同日ダブルヘッダーの既存試合が複数ある場合、選手の出現順に各試合へ振り分ける
                        val perGameRows = MutableList(matchingGames.size) { mutableListOf<ManualBatterLine>() }
                        val seenCounts = mutableMapOf<Long, Int>()
                        for (row in rows) {
                            val idx = (seenCounts[row.line.playerId] ?: 0).coerceAtMost(matchingGames.lastIndex)
                            seenCounts[row.line.playerId] = idx + 1
                            perGameRows[idx].add(row.line)
                        }
                        for (i in matchingGames.indices) {
                            if (perGameRows[i].isEmpty()) continue
                            val targetGame = matchingGames[i]
                            val lines = aggregateDuplicateBatterLines(perGameRows[i])
                            val prevStats = targetGame.manualStats ?: ManualGameStats()
                            val mergedBatters = mergeBatterLines(prevStats.batterLines, lines, duplicatePolicy)
                            val updatedGame = targetGame.copy(
                                tournamentName = tournament.ifBlank { targetGame.tournamentName },
                                divisionId = resolvedDivisionId ?: targetGame.divisionId,
                                manualStats = prevStats.copy(batterLines = mergedBatters)
                            )
                            if (updatedGame != targetGame) {
                                repository.insertGame(updatedGame)
                                existingGames.removeAll { it.id == updatedGame.id }
                                existingGames.add(updatedGame)
                                savedGamesCount++
                            }
                        }
                    } else {
                        val lines = aggregateDuplicateBatterLines(rows.map { it.line })
                        val existing = matchingGames.firstOrNull()
                        val updatedGame = if (existing != null) {
                            val prevStats = existing.manualStats ?: ManualGameStats()
                            val mergedBatters = mergeBatterLines(prevStats.batterLines, lines, duplicatePolicy)
                            existing.copy(
                                tournamentName = tournament.ifBlank { existing.tournamentName },
                                divisionId = resolvedDivisionId ?: existing.divisionId,
                                manualStats = prevStats.copy(batterLines = mergedBatters)
                            )
                        } else {
                            Game(
                                id = ++seqId,
                                date = validDate,
                                homeTeamId = myTeam.id,
                                visitorTeamId = oppId,
                                location = "",
                                memo = "CSV取り込み (個人打撃)",
                                tournamentName = tournament,
                                isFinished = true,
                                divisionId = resolvedDivisionId,
                                manualStats = ManualGameStats(
                                    batterLines = lines,
                                    sourceLabel = "csv_import",
                                    gameCountOverride = 0
                                )
                            )
                        }
                        if (existing == null || updatedGame != existing) {
                            repository.insertGame(updatedGame)
                            existingGames.removeAll { it.id == updatedGame.id }
                            existingGames.add(updatedGame)
                            savedGamesCount++
                        }
                    }
                }
            }

            CsvImportMode.PITCHING -> {
                val matched = parseResult.pitcherRows.filter { it.matchedPlayer != null && it.errorReason == null }
                val grouped = matched.groupBy { row ->
                    val rawDate = row.date.ifBlank { normalizedFallbackDate }
                    val d = SeasonLogic.normalizeDateOrNull(rawDate) ?: rawDate
                    val o = row.opponentName.ifBlank { fallbackOpponentName.trim().ifEmpty { "対戦相手" } }
                    val divId = CsvStatsImporter.resolveDivisionId(
                        rawDivisionName = row.divisionName,
                        divisions = myDivisions,
                        fallbackDivisionId = fallbackDivisionId
                    )
                    Triple(d, o, divId)
                }
                for ((key, rows) in grouped) {
                    val (gameDate, oppName, resolvedDivisionId) = key
                    val validDate = SeasonLogic.normalizeDateOrNull(gameDate) ?: continue
                    val tournament = rows.firstOrNull { it.tournamentName.isNotBlank() }?.tournamentName
                        ?: fallbackTournamentName.trim()
                    val oppId = resolveOpponentId(oppName)
                    val matchingGames = findMatchingManualGames(validDate, oppId, resolvedDivisionId)
                    val maxOccurrences = rows.groupingBy { it.line.playerId }.eachCount().values.maxOrNull() ?: 1
                    if (matchingGames.size >= 2 && maxOccurrences >= 2) {
                        val perGameRows = MutableList(matchingGames.size) { mutableListOf<ManualPitcherLine>() }
                        val seenCounts = mutableMapOf<Long, Int>()
                        for (row in rows) {
                            val idx = (seenCounts[row.line.playerId] ?: 0).coerceAtMost(matchingGames.lastIndex)
                            seenCounts[row.line.playerId] = idx + 1
                            perGameRows[idx].add(row.line)
                        }
                        for (i in matchingGames.indices) {
                            if (perGameRows[i].isEmpty()) continue
                            val targetGame = matchingGames[i]
                            val lines = aggregateDuplicatePitcherLines(perGameRows[i])
                            val prevStats = targetGame.manualStats ?: ManualGameStats()
                            val mergedPitchers = mergePitcherLines(prevStats.pitcherLines, lines, duplicatePolicy)
                            val updatedGame = targetGame.copy(
                                tournamentName = tournament.ifBlank { targetGame.tournamentName },
                                divisionId = resolvedDivisionId ?: targetGame.divisionId,
                                manualStats = prevStats.copy(pitcherLines = mergedPitchers)
                            )
                            if (updatedGame != targetGame) {
                                repository.insertGame(updatedGame)
                                existingGames.removeAll { it.id == updatedGame.id }
                                existingGames.add(updatedGame)
                                savedGamesCount++
                            }
                        }
                    } else {
                        val lines = aggregateDuplicatePitcherLines(rows.map { it.line })
                        val existing = matchingGames.firstOrNull()
                        val updatedGame = if (existing != null) {
                            val prevStats = existing.manualStats ?: ManualGameStats()
                            val mergedPitchers = mergePitcherLines(prevStats.pitcherLines, lines, duplicatePolicy)
                            existing.copy(
                                tournamentName = tournament.ifBlank { existing.tournamentName },
                                divisionId = resolvedDivisionId ?: existing.divisionId,
                                manualStats = prevStats.copy(pitcherLines = mergedPitchers)
                            )
                        } else {
                            Game(
                                id = ++seqId,
                                date = validDate,
                                homeTeamId = myTeam.id,
                                visitorTeamId = oppId,
                                location = "",
                                memo = "CSV取り込み (個人投球)",
                                tournamentName = tournament,
                                isFinished = true,
                                divisionId = resolvedDivisionId,
                                manualStats = ManualGameStats(
                                    pitcherLines = lines,
                                    sourceLabel = "csv_import",
                                    gameCountOverride = 0
                                )
                            )
                        }
                        if (existing == null || updatedGame != existing) {
                            repository.insertGame(updatedGame)
                            existingGames.removeAll { it.id == updatedGame.id }
                            existingGames.add(updatedGame)
                            savedGamesCount++
                        }
                    }
                }
            }
        }
        return savedGamesCount
    }

    private fun aggregateDuplicateBatterLines(lines: List<ManualBatterLine>): List<ManualBatterLine> {
        val grouped = LinkedHashMap<Long, ManualBatterLine>()
        for (line in lines) {
            val prev = grouped[line.playerId]
            grouped[line.playerId] = if (prev == null) {
                line
            } else {
                prev.copy(
                    gamesPlayed = prev.gamesPlayed + line.gamesPlayed,
                    pa = prev.pa + line.pa,
                    walks = prev.walks + line.walks,
                    hbp = prev.hbp + line.hbp,
                    singles = prev.singles + line.singles,
                    doubles = prev.doubles + line.doubles,
                    triples = prev.triples + line.triples,
                    homeRuns = prev.homeRuns + line.homeRuns,
                    strikeouts = prev.strikeouts + line.strikeouts,
                    rbi = prev.rbi + line.rbi,
                    runs = prev.runs + line.runs,
                    stolenBases = prev.stolenBases + line.stolenBases,
                    sacHits = prev.sacHits + line.sacHits,
                    sacFlies = prev.sacFlies + line.sacFlies
                )
            }
        }
        return grouped.values.toList()
    }

    private fun aggregateDuplicatePitcherLines(lines: List<ManualPitcherLine>): List<ManualPitcherLine> {
        val grouped = LinkedHashMap<Long, ManualPitcherLine>()
        for (line in lines) {
            val prev = grouped[line.playerId]
            grouped[line.playerId] = if (prev == null) {
                line
            } else {
                val prevEr = prev.earnedRuns
                val lineEr = line.earnedRuns
                val mergedEr = when {
                    prevEr != null && lineEr != null -> prevEr + lineEr
                    prevEr != null -> prevEr + line.runsAllowed
                    lineEr != null -> prev.runsAllowed + lineEr
                    else -> null
                }
                prev.copy(
                    gamesPitched = prev.gamesPitched + line.gamesPitched,
                    outsRecorded = prev.outsRecorded + line.outsRecorded,
                    pitchCount = prev.pitchCount + line.pitchCount,
                    hitsAllowed = prev.hitsAllowed + line.hitsAllowed,
                    runsAllowed = prev.runsAllowed + line.runsAllowed,
                    earnedRuns = mergedEr,
                    strikeouts = prev.strikeouts + line.strikeouts,
                    walks = prev.walks + line.walks,
                    hbp = prev.hbp + line.hbp
                )
            }
        }
        return grouped.values.toList()
    }

    internal fun mergeBatterLines(
        existing: List<ManualBatterLine>,
        incoming: List<ManualBatterLine>,
        policy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING
    ): List<ManualBatterLine> {
        return when (policy) {
            CsvDuplicateMergePolicy.SKIP_EXISTING -> {
                val existingIds = existing.map { it.playerId }.toSet()
                existing + incoming.filter { it.playerId !in existingIds }
            }
            CsvDuplicateMergePolicy.SUM -> aggregateDuplicateBatterLines(existing + incoming)
            CsvDuplicateMergePolicy.OVERWRITE -> {
                val incomingIds = incoming.map { it.playerId }.toSet()
                existing.filter { it.playerId !in incomingIds } + incoming
            }
        }
    }

    internal fun mergePitcherLines(
        existing: List<ManualPitcherLine>,
        incoming: List<ManualPitcherLine>,
        policy: CsvDuplicateMergePolicy = CsvDuplicateMergePolicy.SKIP_EXISTING
    ): List<ManualPitcherLine> {
        return when (policy) {
            CsvDuplicateMergePolicy.SKIP_EXISTING -> {
                val existingIds = existing.map { it.playerId }.toSet()
                existing + incoming.filter { it.playerId !in existingIds }
            }
            CsvDuplicateMergePolicy.SUM -> aggregateDuplicatePitcherLines(existing + incoming)
            CsvDuplicateMergePolicy.OVERWRITE -> {
                val incomingIds = incoming.map { it.playerId }.toSet()
                existing.filter { it.playerId !in incomingIds } + incoming
            }
        }
    }

    private fun sortBatters(
        list: List<BatterStats>,
        key: BatterSortKey,
        desc: Boolean
    ): List<BatterStats> {
        val comparator = Comparator<BatterStats> { a, b ->
            val va = batterMetric(a, key)
            val vb = batterMetric(b, key)
            compareNullableDouble(va, vb, desc)
        }
        return list.sortedWith(comparator.thenByDescending { it.pa })
    }

    private fun sortPitchers(
        list: List<PitcherStats>,
        key: PitcherSortKey,
        desc: Boolean
    ): List<PitcherStats> {
        val comparator = Comparator<PitcherStats> { a, b ->
            val va = pitcherMetric(a, key)
            val vb = pitcherMetric(b, key)
            compareNullableDouble(va, vb, desc)
        }
        return list.sortedWith(comparator.thenByDescending { it.outsRecorded })
    }

    private fun compareNullableDouble(a: Double?, b: Double?, desc: Boolean): Int {
        val aInvalid = a == null || !a.isFinite()
        val bInvalid = b == null || !b.isFinite()
        if (aInvalid && bInvalid) return 0
        if (aInvalid) return 1 // null / NaN / ±Infinity は常に末尾
        if (bInvalid) return -1
        return if (desc) b.compareTo(a) else a.compareTo(b)
    }

    private fun batterMetric(s: BatterStats, key: BatterSortKey): Double? = when (key) {
        BatterSortKey.GAMES -> s.games.toDouble()
        BatterSortKey.PA -> s.pa.toDouble()
        BatterSortKey.AB -> s.ab.toDouble()
        BatterSortKey.HITS -> s.hits.toDouble()
        BatterSortKey.AVG -> s.avg
        BatterSortKey.OBP -> s.obp
        BatterSortKey.SLG -> s.slg
        BatterSortKey.OPS -> s.ops
        BatterSortKey.ISO -> s.iso
        BatterSortKey.BABIP -> s.babip
        BatterSortKey.K_RATE -> s.kRate
        BatterSortKey.BB_PER_K -> s.bbPerK
        BatterSortKey.PA_PER_K -> s.paPerK
        BatterSortKey.RUNS -> s.runs.toDouble()
        BatterSortKey.RBI -> s.rbi.toDouble()
        BatterSortKey.SB -> s.stolenBases.toDouble()
        BatterSortKey.BB_HBP -> s.bbAndHbp.toDouble()
        BatterSortKey.WALKS -> s.walks.toDouble()
        BatterSortKey.HBP -> s.hbp.toDouble()
        BatterSortKey.SO -> s.strikeouts.toDouble()
        BatterSortKey.RP_G -> s.rpPerGame
        BatterSortKey.RP_PA -> s.rpPerPa
        BatterSortKey.RISP_AVG -> s.rispAvg
        BatterSortKey.P_PA -> s.pitchesPerPa
    }

    private fun pitcherMetric(s: PitcherStats, key: PitcherSortKey): Double? = when (key) {
        PitcherSortKey.IP -> s.outsRecorded.toDouble()
        PitcherSortKey.GAMES -> s.games.toDouble()
        PitcherSortKey.PITCHES -> s.pitchCount.toDouble()
        PitcherSortKey.ERA -> s.era
        PitcherSortKey.WHIP -> s.whip
        PitcherSortKey.K_PER_BASE -> s.kPerBase
        PitcherSortKey.BB_PER_BASE -> s.bbPerBase
        PitcherSortKey.BB_HBP_PER_BASE -> s.bbHbpPerBase
        PitcherSortKey.SO -> s.strikeouts.toDouble()
        PitcherSortKey.RUNS -> s.runsAllowed.toDouble()
        PitcherSortKey.HITS -> s.hitsAllowed.toDouble()
        PitcherSortKey.WALKS -> s.walks.toDouble()
        PitcherSortKey.HBP -> s.hbp.toDouble()
        PitcherSortKey.K_BB -> s.kPerBb
        PitcherSortKey.K_MINUS_BB -> s.kMinusBbPct
        PitcherSortKey.OPW -> s.opw
        PitcherSortKey.K_OUT_RATE -> s.kOutRate
        PitcherSortKey.P_IP -> s.pitchesPerInning
        PitcherSortKey.STRIKE_RATE -> s.strikeRate
    }
}
