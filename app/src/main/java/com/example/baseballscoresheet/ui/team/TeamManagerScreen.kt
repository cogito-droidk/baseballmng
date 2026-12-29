package com.example.baseballscoresheet.ui.team

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PositiveConditionState
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.data.gradeSortRank
import com.example.baseballscoresheet.data.labelGradeSortRank
import com.example.baseballscoresheet.data.roleSortRank
import com.example.baseballscoresheet.data.withSeason
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.stats.PlayerAbilitySheet

@Composable
fun TeamManagerScreen(
    repository: DataRepository,
    onItemClick: (NavKey) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val viewModel: TeamManagerViewModel = viewModel(
        factory = TeamManagerViewModel.provideFactory(repository)
    )
    val teams by viewModel.teams.collectAsState()
    val allPlayers by viewModel.players.collectAsState()
    val allCoaches by viewModel.coaches.collectAsState()
    val allSeasons by viewModel.teamSeasons.collectAsState()
    val allSeasonPlayers by viewModel.seasonPlayers.collectAsState()
    val allSeasonCoaches by viewModel.seasonCoaches.collectAsState()
    val allDivisions by viewModel.teamDivisions.collectAsState()
    val allGames by viewModel.games.collectAsState()
    val allPitchRecords by viewModel.pitchRecords.collectAsState()
    val allLineups by viewModel.lineups.collectAsState()
    val allSubstitutions by viewModel.substitutions.collectAsState()
    val allAttendanceRecords by viewModel.attendanceRecords.collectAsState()

    val myTeam = remember(teams) { teams.find { it.isMyTeam } ?: teams.firstOrNull() }
    val teamId = myTeam?.id ?: 1L

    val teamDivisions = remember(allDivisions, teamId) {
        allDivisions
            .filter { it.teamId == teamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionFilterId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(teamDivisions) {
        if (selectedDivisionFilterId != null && teamDivisions.none { it.id == selectedDivisionFilterId }) {
            selectedDivisionFilterId = null
        }
    }

    val teamSeasons = remember(allSeasons, teamId) {
        allSeasons
            .filter { it.teamId == teamId }
            .sortedWith(
                compareByDescending<TeamSeason> { it.fiscalYear ?: Int.MIN_VALUE }
                    .thenByDescending { it.createdAt }
            )
    }
    val currentSeason = remember(teamSeasons) {
        teamSeasons.find { it.isCurrent } ?: teamSeasons.firstOrNull()
    }
    var selectedSeasonId by rememberSaveable { mutableStateOf(currentSeason?.id) }
    LaunchedEffect(currentSeason?.id, teamSeasons) {
        if (selectedSeasonId == null || teamSeasons.none { it.id == selectedSeasonId }) {
            selectedSeasonId = currentSeason?.id
        }
    }
    val selectedSeason = remember(teamSeasons, selectedSeasonId, currentSeason) {
        teamSeasons.find { it.id == selectedSeasonId } ?: currentSeason
    }

    val seasonPlayerMap = remember(allSeasonPlayers, selectedSeason?.id) {
        val sid = selectedSeason?.id ?: return@remember emptyMap()
        allSeasonPlayers.filter { it.seasonId == sid }.associateBy { it.playerId }
    }
    val seasonCoachMap = remember(allSeasonCoaches, selectedSeason?.id) {
        val sid = selectedSeason?.id ?: return@remember emptyMap()
        allSeasonCoaches.filter { it.seasonId == sid }.associateBy { it.coachId }
    }

    val players = remember(allPlayers, teamId, selectedSeason?.id, seasonPlayerMap) {
        val base = allPlayers.filter { it.teamId == teamId && !it.isTemporary }
        val sid = selectedSeason?.id
        val resolved = base.map { p -> SeasonLogic.resolvePlayerForSeason(p, sid, seasonPlayerMap[p.id]) }
        resolved.sortedWith(
            compareBy<Player>(
                { !it.isActive },
                { !it.hasUniformNumber },
                { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE },
                { it.gradeSortRank() },
                { it.name },
                { it.id }
            )
        )
    }
    val coaches = remember(allCoaches, teamId, selectedSeason?.id, seasonCoachMap) {
        val base = allCoaches.filter { it.teamId == teamId }
        val sid = selectedSeason?.id
        val resolved = base.map { c -> SeasonLogic.resolveCoachForSeason(c, sid, seasonCoachMap[c.id]) }
        resolved.sortedWith(
            compareBy<Coach>(
                { !it.isActive },
                { it.roleSortRank() },
                { it.labelGradeSortRank() },
                { it.name },
                { it.id }
            )
        )
    }
    val divisionActivePlayers = remember(players, selectedDivisionFilterId) {
        SeasonLogic.filterPlayersByDivision(players.filter { it.isActive }, selectedDivisionFilterId)
    }
    val gradeCounts = remember(divisionActivePlayers) {
        SeasonLogic.summarizeGradeCounts(divisionActivePlayers)
    }
    var selectedGradeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(gradeCounts) {
        if (selectedGradeFilter != null && gradeCounts.none { it.gradeKey == selectedGradeFilter }) {
            selectedGradeFilter = null
        }
    }
    val activePlayers = remember(divisionActivePlayers, selectedGradeFilter) {
        SeasonLogic.filterPlayersByGrade(divisionActivePlayers, selectedGradeFilter)
    }
    val inactivePlayers = remember(players, selectedDivisionFilterId, selectedGradeFilter) {
        val byDivision = SeasonLogic.filterPlayersByDivision(players.filter { !it.isActive }, selectedDivisionFilterId)
        SeasonLogic.filterPlayersByGrade(byDivision, selectedGradeFilter)
    }
    val activeCoaches = remember(coaches) { coaches.filter { it.isActive } }
    val inactiveCoaches = remember(coaches) { coaches.filter { !it.isActive } }
    var showInactivePlayers by rememberSaveable { mutableStateOf(false) }
    var showInactiveCoaches by rememberSaveable { mutableStateOf(false) }

    val opponentTeams = remember(teams, teamId) {
        teams.filter { !it.isMyTeam && it.id != teamId }.sortedBy { it.name }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0: 選手, 1: 指導者・コーチ, 2: 相手チーム
    var isGameRosterMode by rememberSaveable { mutableStateOf(false) }
    var rosterStatsScope by rememberSaveable { mutableStateOf(RosterStatsScope.SELECTED_SEASON) }
    var selectedAbilityRosterItem by remember { mutableStateOf<GameRosterCardItem?>(null) }
    val dialogState = rememberTeamManagerDialogState()

    val gameRosterItems = remember(
        isGameRosterMode,
        activePlayers,
        allPlayers,
        teams,
        allGames,
        allPitchRecords,
        allLineups,
        allSubstitutions,
        allAttendanceRecords,
        teamDivisions,
        selectedSeason,
        selectedDivisionFilterId,
        rosterStatsScope
    ) {
        if (!isGameRosterMode) {
            emptyList()
        } else {
            GameRosterLogic.buildRosterCards(
                players = activePlayers,
                allTeamPlayers = allPlayers,
                teams = teams,
                games = allGames,
                pitchRecords = allPitchRecords,
                lineups = allLineups,
                substitutions = allSubstitutions,
                attendanceRecords = allAttendanceRecords,
                teamDivisions = teamDivisions,
                selectedSeason = selectedSeason,
                selectedDivisionId = selectedDivisionFilterId,
                scope = rosterStatsScope
            )
        }
    }

    // 部門バッジ一括設定（複数選択モード）
    var isDivisionSelectionMode by remember { mutableStateOf(false) }
    var bulkSelectedPlayerIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val visibleSelectablePlayers = remember(activePlayers, inactivePlayers, showInactivePlayers) {
        if (showInactivePlayers) activePlayers + inactivePlayers else activePlayers
    }
    LaunchedEffect(selectedTab, teamDivisions.isEmpty(), selectedSeason?.id) {
        if (selectedTab != 0 || teamDivisions.isEmpty()) {
            isDivisionSelectionMode = false
            bulkSelectedPlayerIds = emptySet()
        }
    }
    LaunchedEffect(selectedSeason?.id) {
        isDivisionSelectionMode = false
        bulkSelectedPlayerIds = emptySet()
    }
    LaunchedEffect(visibleSelectablePlayers) {
        if (isDivisionSelectionMode && bulkSelectedPlayerIds.isNotEmpty()) {
            val visibleIds = visibleSelectablePlayers.map { it.id }.toSet()
            val filtered = bulkSelectedPlayerIds.intersect(visibleIds)
            if (filtered.size != bulkSelectedPlayerIds.size) {
                bulkSelectedPlayerIds = filtered
            }
        }
    }
    fun togglePlayerSelection(playerId: Long) {
        bulkSelectedPlayerIds = if (playerId in bulkSelectedPlayerIds) {
            bulkSelectedPlayerIds - playerId
        } else {
            bulkSelectedPlayerIds + playerId
        }
    }

    val allVisibleSelected = visibleSelectablePlayers.isNotEmpty() &&
        visibleSelectablePlayers.all { it.id in bulkSelectedPlayerIds }

    Scaffold(
        topBar = {
            TeamManagerTopBar(
                isDivisionSelectionMode = isDivisionSelectionMode,
                selectedPlayerCount = bulkSelectedPlayerIds.size,
                hasVisibleSelectablePlayers = visibleSelectablePlayers.isNotEmpty(),
                allVisibleSelected = allVisibleSelected,
                showBulkDivisionEntry = selectedTab == 0 && teamDivisions.isNotEmpty() && players.isNotEmpty(),
                onExitSelectionMode = {
                    isDivisionSelectionMode = false
                    bulkSelectedPlayerIds = emptySet()
                },
                onToggleSelectAll = {
                    bulkSelectedPlayerIds = if (allVisibleSelected) {
                        emptySet()
                    } else {
                        visibleSelectablePlayers.map { it.id }.toSet()
                    }
                },
                onEnterSelectionMode = {
                    isDivisionSelectionMode = true
                    bulkSelectedPlayerIds = emptySet()
                },
                onBack = onBack
            )
        },
        floatingActionButton = {
            TeamManagerFab(
                isDivisionSelectionMode = isDivisionSelectionMode,
                selectedPlayerCount = bulkSelectedPlayerIds.size,
                selectedTab = selectedTab,
                onOpenBulkDivisionDialog = { dialogState.showBulkDivisionDialog = true },
                onAddPlayerClick = {
                    dialogState.editingPlayer = null
                    dialogState.showPlayerDialog = true
                },
                onAddCoachClick = {
                    dialogState.editingCoach = null
                    dialogState.showCoachDialog = true
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.List,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            TeamHeaderCard(
                myTeam = myTeam,
                teamSeasons = teamSeasons,
                selectedSeason = selectedSeason,
                selectedTab = selectedTab,
                onEditTeamClick = { dialogState.showTeamDialog = true },
                onSelectSeason = { selectedSeasonId = it },
                onBulkGradeClick = { dialogState.showBulkGradeDialog = true },
                onDivisionManageClick = { dialogState.showDivisionManageDialog = true },
                onSeasonManageClick = { dialogState.showSeasonManageDialog = true }
            )

            // タブ切り替え (選手 / 指導者) ※相手チームはスコア記録側で都度入力・候補選択
            TeamManagerTabRow(
                selectedTab = selectedTab,
                activePlayerCount = players.count { it.isActive },
                totalPlayerCount = players.size,
                activeCoachCount = coaches.count { it.isActive },
                totalCoachCount = coaches.size,
                onSelectTab = { selectedTab = it }
            )

            when (selectedTab) {
                0 -> PlayersTabContent(
                    players = players,
                    activePlayers = activePlayers,
                    inactivePlayers = inactivePlayers,
                    gradeCounts = gradeCounts,
                    selectedGradeFilter = selectedGradeFilter,
                    teamDivisions = teamDivisions,
                    selectedDivisionFilterId = selectedDivisionFilterId,
                    isDark = isDark,
                    isDivisionSelectionMode = isDivisionSelectionMode,
                    bulkSelectedPlayerIds = bulkSelectedPlayerIds,
                    showInactivePlayers = showInactivePlayers,
                    isGameRosterMode = isGameRosterMode,
                    onToggleGameRosterMode = { isGameRosterMode = it },
                    gameRosterContent = {
                        GameRosterContent(
                            items = gameRosterItems,
                            scope = rosterStatsScope,
                            onScopeSelected = { rosterStatsScope = it },
                            onCardClick = { item -> selectedAbilityRosterItem = item },
                            onEditPlayerClick = { player ->
                                dialogState.editingPlayer = player
                                dialogState.showPlayerDialog = true
                            }
                        )
                    },
                    onDivisionSelected = { selectedDivisionFilterId = it },
                    onGradeSelected = { gradeKey ->
                        selectedGradeFilter = if (selectedGradeFilter == gradeKey) null else gradeKey
                    },
                    onToggleInactivePlayers = { showInactivePlayers = !showInactivePlayers },
                    onPlayerClick = { player ->
                        if (isDivisionSelectionMode) {
                            togglePlayerSelection(player.id)
                        } else {
                            dialogState.editingPlayer = player
                            dialogState.showPlayerDialog = true
                        }
                    },
                    onPlayerLongClick = if (!isDivisionSelectionMode && teamDivisions.isNotEmpty()) {
                        { player ->
                            isDivisionSelectionMode = true
                            bulkSelectedPlayerIds = setOf(player.id)
                        }
                    } else null,
                    onPlayerDeleteClick = { dialogState.playerToDelete = it }
                )

                1 -> CoachesTabContent(
                    coaches = coaches,
                    activeCoaches = activeCoaches,
                    inactiveCoaches = inactiveCoaches,
                    showInactiveCoaches = showInactiveCoaches,
                    onToggleInactiveCoaches = { showInactiveCoaches = !showInactiveCoaches },
                    onCoachClick = { coach ->
                        dialogState.editingCoach = coach
                        dialogState.showCoachDialog = true
                    },
                    onCoachDeleteClick = { dialogState.coachToDelete = it }
                )

                else -> OpponentTeamsTabContent(
                    opponentTeams = opponentTeams,
                    allPlayers = allPlayers,
                    onOpponentClick = { opponent ->
                        dialogState.editingOpponent = opponent
                        dialogState.showOpponentDialog = true
                    },
                    onOpponentDeleteClick = { dialogState.opponentToDelete = it }
                )
            }
            }
        }

        selectedAbilityRosterItem?.let { item ->
            val conditionLabel = if (item.condition != PositiveConditionState.NORMAL) {
                "${item.condition.emoji} ${item.condition.label}".trim()
            } else {
                null
            }
            val periodLabel = when (rosterStatsScope) {
                RosterStatsScope.SELECTED_SEASON -> selectedSeason?.name ?: "選択年度"
                RosterStatsScope.ALL_TIME -> "通算"
            }
            PlayerAbilitySheet(
                profile = item.profile,
                conditionLabel = conditionLabel,
                periodLabel = periodLabel,
                teamName = myTeam?.name.orEmpty(),
                pastRadarResolver = { ghostPeriod ->
                    com.example.baseballscoresheet.data.GrowthGhostCalculator.calculatePastRadar(
                        playerId = item.profile.player.id,
                        period = ghostPeriod,
                        teams = teams,
                        players = allPlayers,
                        games = allGames,
                        pitchRecords = allPitchRecords,
                        lineups = allLineups,
                        substitutions = allSubstitutions,
                        attendanceRecords = allAttendanceRecords
                    )
                },
                onDismiss = { selectedAbilityRosterItem = null }
            )
        }

        TeamManagerMemberDialogsHost(
            dialogState = dialogState,
            viewModel = viewModel,
            teamId = teamId,
            selectedSeason = selectedSeason,
            allPlayers = allPlayers,
            allCoaches = allCoaches,
            teamDivisions = teamDivisions,
            selectedDivisionFilterId = selectedDivisionFilterId
        )

        TeamManagerTeamAndSeasonDialogsHost(
            dialogState = dialogState,
            viewModel = viewModel,
            teamId = teamId,
            myTeam = myTeam,
            teamDivisions = teamDivisions,
            teamSeasons = teamSeasons,
            selectedSeason = selectedSeason,
            currentSeason = currentSeason,
            allSeasonPlayers = allSeasonPlayers,
            allSeasonCoaches = allSeasonCoaches,
            players = players,
            coaches = coaches,
            bulkSelectedPlayerIds = bulkSelectedPlayerIds,
            onSelectSeason = { selectedSeasonId = it },
            onClearDivisionSelection = {
                isDivisionSelectionMode = false
                bulkSelectedPlayerIds = emptySet()
            }
        )
    }
}
