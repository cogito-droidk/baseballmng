package com.example.baseballscoresheet.ui.team

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonCoach
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.ui.components.DivisionManageDialog
import kotlinx.coroutines.launch

@Stable
internal class TeamManagerDialogState {
    var showTeamDialog by mutableStateOf(false)
    var showDivisionManageDialog by mutableStateOf(false)
    var showSeasonManageDialog by mutableStateOf(false)
    var showCreateSeasonDialog by mutableStateOf(false)
    var seasonToEdit by mutableStateOf<TeamSeason?>(null)
    var seasonToDelete by mutableStateOf<TeamSeason?>(null)
    var showBulkGradeDialog by mutableStateOf(false)
    var showBulkDivisionDialog by mutableStateOf(false)

    var showOpponentDialog by mutableStateOf(false)
    var editingOpponent by mutableStateOf<Team?>(null)
    var opponentToDelete by mutableStateOf<Team?>(null)

    var showPlayerDialog by mutableStateOf(false)
    var editingPlayer by mutableStateOf<Player?>(null)
    var playerToDelete by mutableStateOf<Player?>(null)
    var playerToPermanentDelete by mutableStateOf<Player?>(null)

    var showCoachDialog by mutableStateOf(false)
    var editingCoach by mutableStateOf<Coach?>(null)
    var coachToDelete by mutableStateOf<Coach?>(null)
    var coachToPermanentDelete by mutableStateOf<Coach?>(null)
}

@Composable
internal fun rememberTeamManagerDialogState(): TeamManagerDialogState =
    remember { TeamManagerDialogState() }

@Composable
internal fun TeamManagerMemberDialogsHost(
    dialogState: TeamManagerDialogState,
    viewModel: TeamManagerViewModel,
    teamId: Long,
    selectedSeason: TeamSeason?,
    allPlayers: List<Player>,
    allCoaches: List<Coach>,
    teamDivisions: List<TeamDivision>,
    selectedDivisionFilterId: Long?
) {
    val scope = rememberCoroutineScope()

    if (dialogState.showPlayerDialog) {
        var isSubmittingPlayer by remember(dialogState.editingPlayer?.id) { mutableStateOf(false) }
        PlayerEditDialog(
            editingPlayer = dialogState.editingPlayer,
            teamDivisions = teamDivisions,
            initialDivisionFilterId = selectedDivisionFilterId,
            onConfirm = { input ->
                if (isSubmittingPlayer) return@PlayerEditDialog
                isSubmittingPlayer = true
                scope.launch {
                    try {
                    val finalPos = if (input.positions.isEmpty()) "" else input.positions.joinToString(",")
                    val finalId = dialogState.editingPlayer?.id ?: System.currentTimeMillis()
                    val parsedUniform = if (input.uniformNumberText.isBlank()) {
                        Player.UNIFORM_NUMBER_NONE
                    } else {
                        input.uniformNumberText.toIntOrNull() ?: Player.UNIFORM_NUMBER_NONE
                    }
                    val effectiveExclude = if (!input.isActive) true else input.excludeFromPractice
                    val isEditingCurrentOrNoSeason = selectedSeason == null || selectedSeason.isCurrent
                    val baseMaster = allPlayers.find { it.id == finalId }
                    val updatedMaster = if (baseMaster != null && !isEditingCurrentOrNoSeason) {
                        // 過去年度編集時はプロフィール項目のみ本体を更新し、現在年度の背番号・学年等は壊さない
                        baseMaster.copy(
                            name = input.name.trim(),
                            kana = input.kana.trim(),
                            throwBat = input.throwBat
                        )
                    } else {
                        Player(
                            id = finalId,
                            teamId = teamId,
                            name = input.name.trim(),
                            kana = input.kana.trim(),
                            defaultUniformNumber = parsedUniform,
                            throwBat = input.throwBat,
                            defaultPosition = finalPos,
                            grade = input.grade,
                            excludeFromDefaultPractice = effectiveExclude,
                            isActive = input.isActive,
                            divisionIds = input.divisionIds
                        )
                    }
                    viewModel.insertPlayer(updatedMaster)
                    selectedSeason?.let { season ->
                        viewModel.upsertSeasonPlayer(
                            SeasonPlayer(
                                seasonId = season.id,
                                playerId = finalId,
                                uniformNumber = parsedUniform,
                                grade = input.grade,
                                defaultPosition = finalPos,
                                isActive = input.isActive,
                                excludeFromDefaultPractice = effectiveExclude,
                                divisionIds = input.divisionIds
                            )
                        )
                    }
                    dialogState.showPlayerDialog = false
                    dialogState.editingPlayer = null
                    } finally {
                        isSubmittingPlayer = false
                    }
                }
            },
            onDismiss = {
                dialogState.showPlayerDialog = false
                dialogState.editingPlayer = null
            }
        )
    }

    dialogState.playerToDelete?.let { player ->
        PlayerDeleteDialog(
            player = player,
            selectedSeason = selectedSeason,
            onRemoveFromSeason = { season ->
                scope.launch { viewModel.removePlayerFromSeason(season.id, player.id) }
                dialogState.playerToDelete = null
            },
            onRequestPermanentDelete = {
                dialogState.playerToPermanentDelete = player
                dialogState.playerToDelete = null
            },
            onDismiss = { dialogState.playerToDelete = null }
        )
    }

    dialogState.playerToPermanentDelete?.let { player ->
        PlayerPermanentDeleteDialog(
            player = player,
            onConfirmDelete = {
                scope.launch { viewModel.deletePlayer(player.id) }
                dialogState.playerToPermanentDelete = null
            },
            onDismiss = { dialogState.playerToPermanentDelete = null }
        )
    }

    if (dialogState.showCoachDialog) {
        var isSubmittingCoach by remember(dialogState.editingCoach?.id) { mutableStateOf(false) }
        CoachEditDialog(
            editingCoach = dialogState.editingCoach,
            onConfirm = { input ->
                if (isSubmittingCoach) return@CoachEditDialog
                isSubmittingCoach = true
                scope.launch {
                    try {
                    val finalId = dialogState.editingCoach?.id ?: System.currentTimeMillis()
                    val normalizedLabel = SeasonLogic.normalizeCoachLabel(input.label.trim())
                    val finalRole = input.role.trim().ifBlank { "コーチ" }
                    val effectiveExclude = if (!input.isActive) true else input.excludeFromPractice
                    val isEditingCurrentOrNoSeason = selectedSeason == null || selectedSeason.isCurrent
                    val baseMaster = allCoaches.find { it.id == finalId }
                    val updatedMaster = if (baseMaster != null && !isEditingCurrentOrNoSeason) {
                        baseMaster.copy(name = input.name.trim())
                    } else {
                        Coach(
                            id = finalId,
                            teamId = teamId,
                            name = input.name.trim(),
                            role = finalRole,
                            label = normalizedLabel,
                            isActive = input.isActive,
                            excludeFromDefaultPractice = effectiveExclude
                        )
                    }
                    viewModel.insertCoach(updatedMaster)
                    selectedSeason?.let { season ->
                        viewModel.upsertSeasonCoach(
                            SeasonCoach(
                                seasonId = season.id,
                                coachId = finalId,
                                role = finalRole,
                                label = normalizedLabel,
                                isActive = input.isActive,
                                excludeFromDefaultPractice = effectiveExclude
                            )
                        )
                    }
                    dialogState.showCoachDialog = false
                    dialogState.editingCoach = null
                    } finally {
                        isSubmittingCoach = false
                    }
                }
            },
            onDismiss = {
                dialogState.showCoachDialog = false
                dialogState.editingCoach = null
            }
        )
    }

    dialogState.coachToDelete?.let { coach ->
        CoachDeleteDialog(
            coach = coach,
            selectedSeason = selectedSeason,
            onRemoveFromSeason = { season ->
                scope.launch { viewModel.removeCoachFromSeason(season.id, coach.id) }
                dialogState.coachToDelete = null
            },
            onRequestPermanentDelete = {
                dialogState.coachToPermanentDelete = coach
                dialogState.coachToDelete = null
            },
            onDismiss = { dialogState.coachToDelete = null }
        )
    }

    dialogState.coachToPermanentDelete?.let { coach ->
        CoachPermanentDeleteDialog(
            coach = coach,
            onConfirmDelete = {
                scope.launch { viewModel.deleteCoach(coach.id) }
                dialogState.coachToPermanentDelete = null
            },
            onDismiss = { dialogState.coachToPermanentDelete = null }
        )
    }
}

@Composable
internal fun TeamManagerTeamAndSeasonDialogsHost(
    dialogState: TeamManagerDialogState,
    viewModel: TeamManagerViewModel,
    teamId: Long,
    myTeam: Team?,
    teamDivisions: List<TeamDivision>,
    teamSeasons: List<TeamSeason>,
    selectedSeason: TeamSeason?,
    currentSeason: TeamSeason?,
    allSeasonPlayers: List<SeasonPlayer>,
    allSeasonCoaches: List<SeasonCoach>,
    players: List<Player>,
    coaches: List<Coach>,
    bulkSelectedPlayerIds: Set<Long>,
    onSelectSeason: (Long) -> Unit,
    onClearDivisionSelection: () -> Unit
) {
    val scope = rememberCoroutineScope()

    if (dialogState.showTeamDialog) {
        TeamEditDialog(
            initialName = myTeam?.name ?: "",
            initialAbbr = myTeam?.abbreviation ?: "",
            onConfirm = { name, abbr ->
                scope.launch {
                    val updatedTeam = Team(
                        id = teamId,
                        name = name,
                        abbreviation = if (abbr.isBlank()) name.take(3) else abbr,
                        isMyTeam = true
                    )
                    viewModel.insertTeam(updatedTeam)
                    dialogState.showTeamDialog = false
                }
            },
            onDismiss = { dialogState.showTeamDialog = false }
        )
    }

    if (dialogState.showDivisionManageDialog) {
        DivisionManageDialog(
            divisions = teamDivisions,
            onAddDivision = { name, shortName ->
                scope.launch {
                    viewModel.insertTeamDivision(
                        TeamDivision(
                            id = 0L,
                            teamId = teamId,
                            name = name,
                            shortName = shortName
                        )
                    )
                }
            },
            onUpdateDivision = { updated ->
                scope.launch { viewModel.updateTeamDivision(updated) }
            },
            onDeleteDivision = { divId ->
                scope.launch { viewModel.deleteTeamDivision(divId) }
            },
            onApplyPreset = { presetItems ->
                scope.launch {
                    val existingNames = teamDivisions.map { it.name.trim() }.toSet()
                    var order = (teamDivisions.maxOfOrNull { it.sortOrder } ?: 0) + 1
                    presetItems.forEach { (name, shortName) ->
                        if (name !in existingNames) {
                            viewModel.insertTeamDivision(
                                TeamDivision(
                                    id = 0L,
                                    teamId = teamId,
                                    name = name,
                                    shortName = shortName,
                                    sortOrder = order++
                                )
                            )
                        }
                    }
                }
            },
            onDismiss = { dialogState.showDivisionManageDialog = false }
        )
    }

    if (dialogState.showOpponentDialog) {
        OpponentTeamEditDialog(
            editingOpponent = dialogState.editingOpponent,
            onConfirm = { trimmedName, trimmedAbbr ->
                scope.launch {
                    val finalId = dialogState.editingOpponent?.id ?: System.currentTimeMillis()
                    viewModel.insertTeam(
                        Team(
                            id = finalId,
                            name = trimmedName,
                            abbreviation = trimmedAbbr,
                            isMyTeam = false
                        )
                    )
                    dialogState.showOpponentDialog = false
                    dialogState.editingOpponent = null
                }
            },
            onDismiss = {
                dialogState.showOpponentDialog = false
                dialogState.editingOpponent = null
            }
        )
    }

    dialogState.opponentToDelete?.let { opponent ->
        OpponentTeamDeleteDialog(
            opponent = opponent,
            onConfirmDelete = {
                scope.launch { viewModel.deleteTeam(opponent.id) }
                dialogState.opponentToDelete = null
            },
            onDismiss = { dialogState.opponentToDelete = null }
        )
    }

    if (dialogState.showSeasonManageDialog) {
        SeasonManageDialog(
            teamSeasons = teamSeasons,
            allSeasonPlayers = allSeasonPlayers,
            allSeasonCoaches = allSeasonCoaches,
            onSetCurrentSeason = { season ->
                scope.launch {
                    viewModel.setCurrentSeason(teamId, season.id)
                    onSelectSeason(season.id)
                }
            },
            onEditSeasonClick = { season ->
                dialogState.showSeasonManageDialog = false
                dialogState.seasonToEdit = season
            },
            onDeleteSeasonClick = { dialogState.seasonToDelete = it },
            onCreateNewSeasonClick = {
                dialogState.showSeasonManageDialog = false
                dialogState.showCreateSeasonDialog = true
            },
            onDismiss = { dialogState.showSeasonManageDialog = false }
        )
    }

    if (dialogState.showCreateSeasonDialog) {
        CreateSeasonDialog(
            teamSeasons = teamSeasons,
            defaultCopyFromSeasonId = selectedSeason?.id ?: currentSeason?.id,
            onConfirm = { input ->
                scope.launch {
                    val created = viewModel.createSeason(
                        teamId = teamId,
                        name = input.name,
                        fiscalYear = input.fiscalYear,
                        copyFromSeasonId = input.copyFromSeasonId,
                        advanceGrades = input.advanceGrades,
                        deactivateGraduated = input.deactivateGraduated,
                        resetUniformNumbers = input.resetUniformNumbers,
                        setAsCurrent = input.setAsCurrent,
                        startYearMonth = input.startYearMonth,
                        endYearMonth = input.endYearMonth
                    )
                    onSelectSeason(created.id)
                    dialogState.showCreateSeasonDialog = false
                }
            },
            onDismiss = { dialogState.showCreateSeasonDialog = false }
        )
    }

    dialogState.seasonToEdit?.let { season ->
        SeasonEditDialog(
            season = season,
            onConfirm = { updated ->
                scope.launch { viewModel.updateSeason(updated) }
                dialogState.seasonToEdit = null
            },
            onDismiss = { dialogState.seasonToEdit = null }
        )
    }

    dialogState.seasonToDelete?.let { season ->
        SeasonDeleteDialog(
            season = season,
            onConfirmDelete = {
                scope.launch { viewModel.deleteSeason(season.id) }
                dialogState.seasonToDelete = null
            },
            onDismiss = { dialogState.seasonToDelete = null }
        )
    }

    if (dialogState.showBulkGradeDialog && selectedSeason != null) {
        BulkGradeStatusDialog(
            selectedSeason = selectedSeason,
            players = players,
            coaches = coaches,
            onConfirm = { input ->
                scope.launch {
                    viewModel.bulkUpdateGradeStatus(
                        seasonId = selectedSeason.id,
                        targetGrade = input.targetGrade,
                        includePlayers = input.includePlayers,
                        includeCoaches = input.includeCoaches,
                        setActive = input.setActive,
                        setExcludeFromDefaultPractice = input.setExcludeFromDefaultPractice
                    )
                    dialogState.showBulkGradeDialog = false
                }
            },
            onDismiss = { dialogState.showBulkGradeDialog = false }
        )
    }

    if (dialogState.showBulkDivisionDialog && bulkSelectedPlayerIds.isNotEmpty()) {
        BulkDivisionDialog(
            selectedPlayerCount = bulkSelectedPlayerIds.size,
            teamDivisions = teamDivisions,
            onConfirm = { targetDivisions, mode ->
                val targetPlayers = bulkSelectedPlayerIds
                scope.launch {
                    viewModel.bulkUpdatePlayerDivisions(
                        seasonId = selectedSeason?.id,
                        playerIds = targetPlayers,
                        divisionIds = targetDivisions,
                        mode = mode
                    )
                    dialogState.showBulkDivisionDialog = false
                    onClearDivisionSelection()
                }
            },
            onDismiss = { dialogState.showBulkDivisionDialog = false }
        )
    }
}
