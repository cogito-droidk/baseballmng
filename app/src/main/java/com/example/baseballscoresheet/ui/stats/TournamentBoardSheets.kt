package com.example.baseballscoresheet.ui.stats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.components.StepWizardFooter
import com.example.baseballscoresheet.ui.components.StepWizardItem
import com.example.baseballscoresheet.ui.components.StepWizardTabBar
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.icons.outlined.DragHandle
import java.util.UUID

private data class BoardDraftSnapshot(
    val boardType: TournamentBoardType,
    val tournamentName: String,
    val title: String,
    val pointRule: PointRule,
    val bracketSize: Int,
    val seasonId: Long?,
    val teamIds: List<String>,
    val seedTeamIds: List<String>,
    val shortNames: Map<String, String>
)

/**
 * 大会表（リーグ星取表／トーナメント表）の新規作成・編集フルスクリーンダイアログ。
 * 本番の対戦相手マスタや大会マスタは一切書き換えない。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TournamentBoardCreateSheet(
    myTeam: Team,
    opponentTeams: List<Team>,
    savedTournaments: List<String>,
    onCreate: (TournamentBoard, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    initialBoard: TournamentBoard? = null,
    seasons: List<TeamSeason> = emptyList(),
    defaultSeasonId: Long? = null
) {
    val isEditing = initialBoard != null
    val initialBoardId = initialBoard?.id
    val initialBoardUpdatedAt = initialBoard?.updatedAt

    var boardType by remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateOf(initialBoard?.type ?: TournamentBoardType.LEAGUE)
    }
    var selectedSeasonId by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt, defaultSeasonId) {
        mutableStateOf(if (initialBoard != null) initialBoard.seasonId else defaultSeasonId)
    }
    var tournamentName by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt) {
        mutableStateOf(initialBoard?.tournamentName ?: "")
    }
    var title by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt) {
        mutableStateOf(initialBoard?.title ?: "")
    }
    var isTitleManuallyEdited by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt) {
        mutableStateOf(initialBoard != null && initialBoard.title.isNotBlank() && initialBoard.title != initialBoard.tournamentName)
    }
    var pointRule by remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateOf(initialBoard?.pointRule ?: PointRule.WIN3_DRAW1_LOSS0)
    }
    var bracketSize by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt) {
        mutableIntStateOf(initialBoard?.bracketSize ?: 8)
    }
    var teamSearchQuery by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt) { mutableStateOf("") }
    var manualTeamName by androidx.compose.runtime.saveable.rememberSaveable(initialBoardId, initialBoardUpdatedAt) { mutableStateOf("") }
    var validationError by remember(initialBoardId, initialBoardUpdatedAt) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(initialBoardId, initialBoardUpdatedAt) { mutableStateOf(false) }

    val selectedMasterOpponentIds = remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateListOf<Long>().apply { addAll(initialMasterOpponentIds(initialBoard)) }
    }
    val manualTeams = remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateListOf<BoardTeam>().apply { addAll(initialManualTeams(initialBoard)) }
    }
    val shortNameOverrides = remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateOf(initialBoard?.teams?.associate { it.id to it.shortName } ?: emptyMap())
    }
    val seedTeamIds = remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateListOf<String>().apply { initialBoard?.seedTeamIds?.let(::addAll) }
    }
    val teamOrderIds = remember(initialBoardId, initialBoardUpdatedAt) {
        mutableStateListOf<String>().apply { initialBoard?.teams?.map { it.id }?.let(::addAll) }
    }

    val myBoardTeam = remember(myTeam) { createMyBoardTeam(myTeam) }

    val assembledTeams = remember(
        myBoardTeam, opponentTeams, selectedMasterOpponentIds.toList(),
        manualTeams.toList(), shortNameOverrides.value, teamOrderIds.toList()
    ) {
        buildAssembledBoardTeams(
            myBoardTeam, opponentTeams, selectedMasterOpponentIds,
            manualTeams, shortNameOverrides.value, teamOrderIds
        )
    }

    val moveTeamToIndex: (String, Int) -> Unit = { teamId, targetIdx ->
        val currentOrder = assembledTeams.map { it.id }.toMutableList()
        val fromIdx = currentOrder.indexOf(teamId)
        if (fromIdx >= 0 && targetIdx in currentOrder.indices && fromIdx != targetIdx) {
            val moved = currentOrder.removeAt(fromIdx)
            currentOrder.add(targetIdx, moved)
            teamOrderIds.clear()
            teamOrderIds.addAll(currentOrder)
        }
    }
    val moveTeam: (String, Int) -> Unit = { teamId, delta ->
        val idx = assembledTeams.indexOfFirst { it.id == teamId }
        if (idx >= 0) moveTeamToIndex(teamId, idx + delta)
    }

    val bracketPreviewMatches = remember(boardType, assembledTeams, bracketSize, seedTeamIds.toList()) {
        if (boardType == TournamentBoardType.BRACKET && assembledTeams.size in 2..bracketSize) {
            val validSeeds = seedTeamIds.filter { id -> assembledTeams.any { it.id == id } }.take(bracketSize / 2)
            TournamentBracketLogic.buildInitialBracketMatches(assembledTeams, bracketSize, validSeeds).filter { it.round == 1 }
        } else {
            emptyList()
        }
    }
    val filteredOpponents = remember(opponentTeams, teamSearchQuery) {
        val q = teamSearchQuery.trim()
        if (q.isEmpty()) opponentTeams else opponentTeams.filter { it.name.contains(q, ignoreCase = true) }
    }

    val currentSnapshot = BoardDraftSnapshot(
        boardType, tournamentName, title, pointRule, bracketSize, selectedSeasonId,
        assembledTeams.map { it.id },
        seedTeamIds.filter { id -> assembledTeams.any { it.id == id } },
        assembledTeams.associate { it.id to it.shortName }
    )
    val initialSnapshot = remember(initialBoardId, initialBoardUpdatedAt) { currentSnapshot }
    var showDiscardConfirm by remember(initialBoardId, initialBoardUpdatedAt) { mutableStateOf(false) }

    val requestDismiss: () -> Unit = {
        if (currentSnapshot != initialSnapshot) showDiscardConfirm = true else onDismiss()
    }
    val showValidationError: (String) -> Unit = { message ->
        validationError = message
        AppToast.error(message)
    }
    val handleSave: () -> Unit = save@{
        if (isSubmitting) return@save
        val saveError = validateBoardBeforeSave(boardType, assembledTeams, bracketSize, seedTeamIds)
        if (saveError != null) {
            showValidationError(saveError)
            return@save
        }
        isSubmitting = true
        onCreate(
            buildBoardToSave(
                initialBoard, tournamentName, title, boardType, pointRule, bracketSize,
                assembledTeams, shortNameOverrides.value, seedTeamIds.toList(), selectedSeasonId
            )
        ) { ok ->
            if (!ok) isSubmitting = false
        }
    }
    val tryAddManualTeam: (String, () -> Unit) -> Unit = { rawName, onSuccess ->
        val trimmed = rawName.trim()
        val error = validateNewManualTeam(trimmed, myTeam, opponentTeams, selectedMasterOpponentIds, manualTeams, boardType)
        if (error != null) {
            showValidationError(error)
        } else {
            manualTeams.add(createManualBoardTeam(trimmed))
            onSuccess()
            validationError = null
        }
    }

    var currentStep by rememberSaveable(initialBoardId, initialBoardUpdatedAt) { mutableIntStateOf(0) }

    com.example.baseballscoresheet.ui.components.AppFullScreenDialog(
        onDismissRequest = requestDismiss,
        dismissOnBackPress = false,
        dismissOnClickOutside = false
    ) {
        BackHandler(enabled = true) { requestDismiss() }
        Scaffold(
            topBar = { BoardCreateTopAppBar(isEditing, requestDismiss, handleSave) },
            bottomBar = {
                when (currentStep) {
                    0 -> StepWizardFooter(
                        secondaryActionText = "キャンセル",
                        onSecondaryAction = requestDismiss,
                        primaryActionText = "次へ：参加チーム",
                        primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                        onPrimaryAction = { currentStep = 1 }
                    )
                    1 -> StepWizardFooter(
                        secondaryActionText = "戻る",
                        secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                        onSecondaryAction = { currentStep = 0 },
                        primaryActionText = "次へ：組合せ確認",
                        primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                        onPrimaryAction = { currentStep = 2 }
                    )
                    else -> StepWizardFooter(
                        secondaryActionText = "戻る",
                        secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                        onSecondaryAction = { currentStep = 1 },
                        primaryActionText = if (isEditing) "保存" else "作成",
                        primaryLeadingIcon = Icons.Outlined.Check,
                        isPrimaryLoading = isSubmitting,
                        onPrimaryAction = handleSave
                    )
                }
            }
        ) { innerPadding ->
            val scrollState = rememberScrollState()
            LaunchedEffect(validationError) { if (validationError != null) scrollState.animateScrollTo(0) }
            LaunchedEffect(currentStep) { scrollState.scrollTo(0) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                StepWizardTabBar(
                    steps = listOf(
                        StepWizardItem(label = "大会・形式"),
                        StepWizardItem(
                            label = "参加チーム",
                            badgeText = "${assembledTeams.size}チーム"
                        ),
                        StepWizardItem(label = "組合せ確認")
                    ),
                    currentStep = currentStep,
                    onStepSelected = { currentStep = it }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    BoardCreateFormBody(
                        currentStep = currentStep,
                        myTeam = myTeam,
                        savedTournaments = savedTournaments,
                        seasons = seasons,
                        isEditing = isEditing,
                        validationError = validationError,
                        onClearValidationError = { validationError = null },
                        boardType = boardType, onBoardTypeChange = { boardType = it; validationError = null },
                        selectedSeasonId = selectedSeasonId, onSeasonChange = { selectedSeasonId = it },
                        tournamentName = tournamentName,
                        onTournamentNameChange = { next -> tournamentName = next; if (!isTitleManuallyEdited) title = next },
                        title = title,
                        onTitleChange = { next -> title = next; isTitleManuallyEdited = next.isNotBlank() },
                        pointRule = pointRule, onPointRuleChange = { pointRule = it },
                        bracketSize = bracketSize, onBracketSizeChange = { bracketSize = it; validationError = null },
                        teamSearchQuery = teamSearchQuery, onTeamSearchQueryChange = { teamSearchQuery = it },
                        filteredOpponents = filteredOpponents,
                        selectedMasterOpponentIds = selectedMasterOpponentIds, manualTeams = manualTeams,
                        manualTeamName = manualTeamName, onManualTeamNameChange = { manualTeamName = it },
                        onAddFromSearch = { query -> tryAddManualTeam(query) { teamSearchQuery = "" } },
                        onAddManual = { tryAddManualTeam(manualTeamName) { manualTeamName = "" } },
                        assembledTeams = assembledTeams, seedTeamIds = seedTeamIds, teamOrderIds = teamOrderIds,
                        shortNameOverrides = shortNameOverrides.value,
                        onShortNameChange = { id, v -> shortNameOverrides.value = shortNameOverrides.value + (id to v.take(4)) },
                        moveTeamToIndex = moveTeamToIndex, moveTeam = moveTeam,
                        bracketPreviewMatches = bracketPreviewMatches
                    )
                }
            }
        }
        if (showDiscardConfirm) {
            UnsavedChangesDialog(onDiscard = { showDiscardConfirm = false; onDismiss() }, onDismiss = { showDiscardConfirm = false })
        }
    }
}

private fun initialMasterOpponentIds(initialBoard: TournamentBoard?): List<Long> =
    initialBoard?.teams
        ?.filter { !it.isMyTeam && it.linkedTeamId != null }
        ?.mapNotNull { it.linkedTeamId }
        .orEmpty()

private fun initialManualTeams(initialBoard: TournamentBoard?): List<BoardTeam> =
    initialBoard?.teams
        ?.filter { !it.isMyTeam && it.linkedTeamId == null }
        .orEmpty()

private fun createMyBoardTeam(myTeam: Team): BoardTeam =
    BoardTeam(
        id = "my_${myTeam.id}",
        name = myTeam.name,
        shortName = myTeam.abbreviation.ifBlank { TournamentBoardHelpers.generateShortName(myTeam.name) },
        isMyTeam = true,
        linkedTeamId = myTeam.id
    )

private fun createManualBoardTeam(trimmedName: String): BoardTeam =
    BoardTeam(
        id = "manual_${UUID.randomUUID().toString().take(8)}",
        name = trimmedName,
        shortName = TournamentBoardHelpers.generateShortName(trimmedName),
        isMyTeam = false
    )

@Suppress("LongParameterList")
@Composable
private fun BoardCreateFormBody(
    currentStep: Int,
    myTeam: Team,
    savedTournaments: List<String>,
    seasons: List<TeamSeason>,
    isEditing: Boolean,
    validationError: String?,
    onClearValidationError: () -> Unit,
    boardType: TournamentBoardType,
    onBoardTypeChange: (TournamentBoardType) -> Unit,
    selectedSeasonId: Long?,
    onSeasonChange: (Long?) -> Unit,
    tournamentName: String,
    onTournamentNameChange: (String) -> Unit,
    title: String,
    onTitleChange: (String) -> Unit,
    pointRule: PointRule,
    onPointRuleChange: (PointRule) -> Unit,
    bracketSize: Int,
    onBracketSizeChange: (Int) -> Unit,
    teamSearchQuery: String,
    onTeamSearchQueryChange: (String) -> Unit,
    filteredOpponents: List<Team>,
    selectedMasterOpponentIds: androidx.compose.runtime.snapshots.SnapshotStateList<Long>,
    manualTeams: androidx.compose.runtime.snapshots.SnapshotStateList<BoardTeam>,
    manualTeamName: String,
    onManualTeamNameChange: (String) -> Unit,
    onAddFromSearch: (String) -> Unit,
    onAddManual: () -> Unit,
    assembledTeams: List<BoardTeam>,
    seedTeamIds: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    teamOrderIds: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    shortNameOverrides: Map<String, String>,
    onShortNameChange: (String, String) -> Unit,
    moveTeamToIndex: (String, Int) -> Unit,
    moveTeam: (String, Int) -> Unit,
    bracketPreviewMatches: List<BoardMatchResult>
) {
    validationError?.let { BoardValidationErrorBanner(it) }
    when (currentStep) {
        0 -> {
            BoardBasicSettingsSection(
                boardType = boardType,
                isEditing = isEditing,
                onBoardTypeChange = onBoardTypeChange,
                seasons = seasons,
                selectedSeasonId = selectedSeasonId,
                onSeasonChange = onSeasonChange,
                savedTournaments = savedTournaments,
                tournamentName = tournamentName,
                onTournamentNameChange = onTournamentNameChange,
                title = title,
                onTitleChange = onTitleChange
            )
            BoardFormatSettingsSection(
                boardType = boardType,
                pointRule = pointRule,
                onPointRuleChange = onPointRuleChange,
                bracketSize = bracketSize,
                assembledTeamCount = assembledTeams.size,
                onBracketSizeChange = onBracketSizeChange
            )
        }
        1 -> {
            BoardTeamSelectionSection(
                myTeam = myTeam,
                assembledTeamCount = assembledTeams.size,
                teamSearchQuery = teamSearchQuery,
                onTeamSearchQueryChange = onTeamSearchQueryChange,
                filteredOpponents = filteredOpponents,
                selectedMasterOpponentIds = selectedMasterOpponentIds,
                onToggleOpponent = { oppId, selected ->
                    if (selected) selectedMasterOpponentIds.remove(oppId) else selectedMasterOpponentIds.add(oppId)
                    onClearValidationError()
                },
                manualTeamName = manualTeamName,
                onManualTeamNameChange = onManualTeamNameChange,
                onAddFromSearch = onAddFromSearch,
                onAddManual = onAddManual
            )
            if (assembledTeams.isNotEmpty()) {
                BoardTeamOrderListSection(
                    boardType = boardType,
                    assembledTeams = assembledTeams,
                    seedTeamIds = seedTeamIds,
                    shortNameOverrides = shortNameOverrides,
                    onShortNameChange = onShortNameChange,
                    moveTeamToIndex = moveTeamToIndex,
                    moveTeam = moveTeam,
                    onRemoveTeam = { team ->
                        if (team.linkedTeamId != null) {
                            selectedMasterOpponentIds.remove(team.linkedTeamId)
                        } else {
                            manualTeams.removeAll { it.id == team.id }
                        }
                        seedTeamIds.remove(team.id)
                        teamOrderIds.remove(team.id)
                        onClearValidationError()
                    }
                )
            }
        }
        else -> {
            if (boardType == TournamentBoardType.BRACKET) {
                if (assembledTeams.isNotEmpty()) {
                    BoardTeamOrderListSection(
                        boardType = boardType,
                        assembledTeams = assembledTeams,
                        seedTeamIds = seedTeamIds,
                        shortNameOverrides = shortNameOverrides,
                        onShortNameChange = onShortNameChange,
                        moveTeamToIndex = moveTeamToIndex,
                        moveTeam = moveTeam,
                        onRemoveTeam = { team ->
                            if (team.linkedTeamId != null) {
                                selectedMasterOpponentIds.remove(team.linkedTeamId)
                            } else {
                                manualTeams.removeAll { it.id == team.id }
                            }
                            seedTeamIds.remove(team.id)
                            teamOrderIds.remove(team.id)
                            onClearValidationError()
                        }
                    )
                }
                BoardBracketPreviewSection(boardType, assembledTeams, bracketSize, seedTeamIds, bracketPreviewMatches)
            } else {
                val n = assembledTeams.size
                val matchCount = if (n >= 2) n * (n - 1) / 2 else 0
                FlatSectionCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = "総当たりリーグ概要",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "タイトル：${title.ifBlank { tournamentName.ifBlank { "未入力" } }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "参加チーム：${n}チーム / 総試合数：${matchCount}試合（勝点ルール：${pointRule.label}）",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (assembledTeams.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            assembledTeams.forEachIndexed { idx, team ->
                                Text(
                                    text = "${idx + 1}. ${team.name}（${team.shortName}）",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

