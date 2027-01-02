package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import com.example.baseballscoresheet.ui.icons.outlined.Save
import com.example.baseballscoresheet.ui.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppEditScreenScaffold
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DateInputField
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.LocationNameField
import com.example.baseballscoresheet.ui.components.OpponentTeamField
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.components.StepWizardFooter
import com.example.baseballscoresheet.ui.components.StepWizardItem
import com.example.baseballscoresheet.ui.components.StepWizardTabBar
import com.example.baseballscoresheet.ui.components.TournamentNameField
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

@Composable
fun ManualGameEntryScreen(
    repository: DataRepository,
    editGameId: Long = 0L,
    onSaved: () -> Unit,
    onNavigateToImport: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val loader = remember(repository) { ManualGameEntryLoader(repository) }
    var entryData by remember(repository, editGameId) { mutableStateOf(ManualGameEntryData(isLoading = true)) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(loader, editGameId) {
        entryData = loader.load(editGameId)
    }

    ManualGameEntryContent(
        myTeamId = entryData.myTeam?.id,
        myTeamName = entryData.myTeam?.name ?: "自チーム",
        myPlayers = entryData.myPlayers,
        myTeamDivisions = entryData.myTeamDivisions,
        opponentTeams = entryData.opponentTeams,
        allTeams = entryData.allTeams,
        availableTournaments = entryData.availableTournaments,
        availableLocations = entryData.availableLocations,
        editGameId = editGameId,
        editingGame = entryData.editingGame,
        isLoading = entryData.isLoading,
        isSaving = isSaving,
        onSave = { date, oppId, newOppName, newOppAbbr, myScore, oppScore, gameType, endReason, tournamentName, location, memo, batters, pitchers, divisionId ->
            if (isSaving) return@ManualGameEntryContent
            isSaving = true
            scope.launch {
                try {
                    val ok = loader.save(
                        myTeam = entryData.myTeam,
                        date = date,
                        opponentTeamId = oppId,
                        newOpponentName = newOppName,
                        myTeamScore = myScore,
                        opponentScore = oppScore,
                        gameType = gameType,
                        tournamentName = tournamentName,
                        location = location,
                        memo = memo,
                        batterLines = batters,
                        pitcherLines = pitchers,
                        divisionId = divisionId,
                        newOpponentAbbr = newOppAbbr,
                        endReason = endReason,
                        editGameId = entryData.editingGame?.id
                    )
                    if (ok) {
                        onSaved()
                    } else {
                        com.example.baseballscoresheet.ui.components.AppToast.show("保存に失敗しました。入力内容を確認して再度お試しください")
                    }
                } finally {
                    isSaving = false
                }
            }
        },
        onNavigateToImport = onNavigateToImport,
        onBack = onBack,
        modifier = modifier
    )
}

@Composable
private fun ManualGameEntryContent(
    myTeamId: Long? = null,
    myTeamName: String,
    myPlayers: List<Player>,
    myTeamDivisions: List<TeamDivision> = emptyList(),
    opponentTeams: List<Team>,
    allTeams: List<Team> = opponentTeams,
    availableTournaments: List<String> = emptyList(),
    availableLocations: List<String> = emptyList(),
    editGameId: Long = 0L,
    editingGame: Game? = null,
    isLoading: Boolean = false,
    isSaving: Boolean = false,
    onSave: (
        date: String,
        opponentTeamId: Long?,
        newOpponentName: String,
        newOpponentAbbr: String,
        myTeamScore: Int,
        opponentScore: Int,
        gameType: StatsGameTypeFilter,
        endReason: String,
        tournamentName: String,
        location: String,
        memo: String,
        batters: List<ManualBatterLine>,
        pitchers: List<ManualPitcherLine>,
        divisionId: Long?
    ) -> Unit,
    onNavigateToImport: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayStr = remember { computeTodayDateString() }

    val editingGameId = editingGame?.id
    var date by remember(editingGameId) { mutableStateOf(todayStr) }
    var selectedOpponentId by remember(editingGameId) { mutableStateOf<Long?>(null) }
    var newOpponentName by remember(editingGameId) { mutableStateOf("") }
    var newOpponentAbbr by remember(editingGameId) { mutableStateOf("") }
    var myScoreStr by remember(editingGameId) { mutableStateOf("0") }
    var oppScoreStr by remember(editingGameId) { mutableStateOf("0") }
    var gameType by remember(editingGameId) { mutableStateOf(StatsGameTypeFilter.REGULAR) }
    var endReason by remember(editingGameId) { mutableStateOf("") }
    var selectedDivisionId by remember(editingGameId) { mutableStateOf<Long?>(null) }
    var tournamentName by remember(editingGameId) { mutableStateOf("") }
    var location by remember(editingGameId) { mutableStateOf("") }
    var memo by remember(editingGameId) { mutableStateOf("") }

    val batterDrafts = remember(editingGameId) { mutableStateListOf<BatterDraft>() }
    val pitcherDrafts = remember(editingGameId) { mutableStateListOf<PitcherDraft>() }
    var pickerMode by remember(editingGameId) { mutableStateOf<String?>(null) } // "batter" / "pitcher"

    var optionalDetailsExpanded by remember(editingGameId) { mutableStateOf(false) }
    var initializedGameId by remember(editingGameId) { mutableStateOf<Long?>(null) }
    var linesInitializedGameId by remember(editingGameId) { mutableStateOf<Long?>(null) }
    val editingManualStats = editingGame?.manualStats
    val initialEditBatterIds = editingManualStats?.batterLines?.distinctBy { it.playerId }?.map { it.playerId }
    val initialEditPitcherIds = editingManualStats?.pitcherLines?.distinctBy { it.playerId }?.map { it.playerId }

    LaunchedEffect(editingGameId, allTeams, myTeamId) {
        val game = editingGame ?: return@LaunchedEffect
        if (initializedGameId == game.id) return@LaunchedEffect
        val loaded = buildEditingGameHeader(game, myTeamId, allTeams, todayStr)
        date = loaded.date
        selectedOpponentId = loaded.selectedOpponentId
        newOpponentName = loaded.newOpponentName
        newOpponentAbbr = loaded.newOpponentAbbr
        myScoreStr = loaded.myScoreStr
        oppScoreStr = loaded.oppScoreStr
        gameType = loaded.gameType
        endReason = loaded.endReason
        selectedDivisionId = loaded.selectedDivisionId
        tournamentName = loaded.tournamentName
        location = loaded.location
        memo = loaded.memo
        if (tournamentName.isNotBlank() || location.isNotBlank() || memo.isNotBlank()) optionalDetailsExpanded = true
        initializedGameId = game.id
    }

    LaunchedEffect(editingGameId, myPlayers, isLoading) {
        val game = editingGame ?: return@LaunchedEffect
        if (linesInitializedGameId == game.id || isLoading) return@LaunchedEffect
        val (loadedBatters, loadedPitchers) = loadManualGameDrafts(game, myPlayers, allTeams)
        batterDrafts.clear()
        batterDrafts.addAll(loadedBatters)
        pitcherDrafts.clear()
        pitcherDrafts.addAll(loadedPitchers)
        linesInitializedGameId = game.id
    }

    val isEditMode = editGameId > 0L || editingGame != null
    val isEditTargetMissing = !isLoading && editGameId > 0L && editingGame == null
    val isEditReady = when {
        isLoading -> false
        isEditTargetMissing -> false
        editingGame != null -> initializedGameId == editingGameId && linesInitializedGameId == editingGameId
        else -> true
    }
    val showLoading = isEditMode && !isEditReady && !isEditTargetMissing

    val currentHeader = ManualGameHeaderInput(
        date, selectedOpponentId, newOpponentName, newOpponentAbbr,
        myScoreStr, oppScoreStr, gameType, endReason,
        selectedDivisionId, tournamentName, location, memo
    )
    val hasUnsavedChanges = if (isEditMode && !isEditReady) {
        false
    } else if (editingGame != null) {
        hasEditingGameUnsavedChanges(
            game = editingGame, myTeamId = myTeamId, allTeams = allTeams, input = currentHeader,
            linesInitialized = linesInitializedGameId == editingGame.id,
            batterDrafts = batterDrafts, pitcherDrafts = pitcherDrafts,
            initialEditBatterIds = initialEditBatterIds, initialEditPitcherIds = initialEditPitcherIds
        )
    } else {
        hasNewGameUnsavedChanges(todayStr, currentHeader, batterDrafts.isNotEmpty(), pitcherDrafts.isNotEmpty())
    }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var dateError by remember { mutableStateOf<String?>(null) }
    var batterValidationIssues by remember { mutableStateOf<List<ManualBatterValidationIssue>>(emptyList()) }
    var pitcherValidationIssues by remember { mutableStateOf<List<ManualPitcherValidationIssue>>(emptyList()) }

    val performSave: (String, List<ManualBatterLine>, List<ManualPitcherLine>) -> Unit =
        { normalizedDate, batterLines, pitcherLines ->
            onSave(
                normalizedDate, selectedOpponentId, newOpponentName, newOpponentAbbr,
                (myScoreStr.toIntOrNull() ?: 0).coerceIn(0, MAX_MANUAL_SCORE),
                (oppScoreStr.toIntOrNull() ?: 0).coerceIn(0, MAX_MANUAL_SCORE),
                gameType, endReason, tournamentName, location, memo,
                batterLines, pitcherLines, selectedDivisionId
            )
        }

    val continueSaveAfterBatterCheck: (String, List<ManualBatterLine>) -> Unit = { normalizedDate, batterLines ->
        val pitcherLines = pitcherDrafts.map { it.toLine() }
        val pitcherNames = pitcherDrafts.associate { it.player.id to it.player.nameWithUniform }
        val pIssues = validateManualPitcherLines(pitcherLines, pitcherNames)
        if (pIssues.isNotEmpty()) pitcherValidationIssues = pIssues
        else performSave(normalizedDate, batterLines, pitcherLines)
    }

    val triggerSave: () -> Unit = {
        if (isEditReady && !isSaving) {
            val normalizedDate = SeasonLogic.normalizeDateOrNull(date)
            if (normalizedDate == null) {
                dateError = "試合日は YYYY-MM-DD 形式で正しい日付を入力してください"
            } else {
                dateError = null
                date = normalizedDate
                val batterLines = batterDrafts.map { it.toLine() }
                val playerNames = batterDrafts.associate { it.player.id to it.player.nameWithUniform }
                val issues = validateManualBatterLines(batterLines, playerNames)
                if (issues.isNotEmpty()) batterValidationIssues = issues
                else continueSaveAfterBatterCheck(normalizedDate, batterLines)
            }
        }
    }

    AppEditScreenScaffold(
        title = if (isEditMode) "簡易試合・成績の編集" else "簡易試合・成績登録",
        isLoading = showLoading,
        hasUnsavedChanges = hasUnsavedChanges,
        onBack = onBack,
        onRequestDiscard = { showDiscardDialog = true },
        actions = {
            TextButton(onClick = triggerSave, enabled = !isSaving && isEditReady && !isEditTargetMissing) {
                Text("保存", fontWeight = FontWeight.SemiBold)
            }
        },
        modifier = modifier
    ) {
        if (isEditTargetMissing) {
            Box(
                modifier = Modifier.fillMaxSize().padding(AppSpacing.lg),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Text(
                        text = "編集対象の試合データが見つかりませんでした",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = onBack) {
                        Text("前の画面に戻る")
                    }
                }
            }
        } else {
        ManualGameEntryList(
            myTeamName = myTeamName, myTeamDivisions = myTeamDivisions, opponentTeams = opponentTeams,
            availableTournaments = availableTournaments, availableLocations = availableLocations,
            input = currentHeader, dateError = dateError, optionalDetailsExpanded = optionalDetailsExpanded,
            batterDrafts = batterDrafts, pitcherDrafts = pitcherDrafts, isSaving = isSaving, isEditReady = isEditReady,
            isEditMode = isEditMode,
            onNavigateToImport = onNavigateToImport,
            onDateChange = { date = it; if (dateError != null) dateError = null },
            onDivisionSelect = { selectedDivisionId = it },
            onOpponentNameChange = { next ->
                if (selectedOpponentId != null) newOpponentAbbr = ""
                selectedOpponentId = null
                newOpponentName = next
            },
            onOpponentSelect = { team ->
                selectedOpponentId = team.id
                newOpponentName = team.name
                newOpponentAbbr = team.abbreviation
            },
            onOpponentAbbrChange = { newOpponentAbbr = it },
            onMyScoreChange = { myScoreStr = it.filter(Char::isDigit).take(MAX_MANUAL_SCORE_DIGITS) },
            onOppScoreChange = { oppScoreStr = it.filter(Char::isDigit).take(MAX_MANUAL_SCORE_DIGITS) },
            onGameTypeSelect = { gameType = it },
            onEndReasonSelect = { endReason = it },
            onToggleOptionalDetails = { optionalDetailsExpanded = !optionalDetailsExpanded },
            onTournamentNameChange = { tournamentName = it },
            onLocationChange = { location = it },
            onMemoChange = { memo = it },
            onOpenPicker = { pickerMode = it },
            onSubmit = triggerSave
        )
        }
    }

    ManualGameEntryDialogs(
        pickerMode = pickerMode, myPlayers = myPlayers, myTeamDivisions = myTeamDivisions,
        selectedDivisionId = selectedDivisionId, batterDrafts = batterDrafts, pitcherDrafts = pitcherDrafts,
        date = date, batterValidationIssues = batterValidationIssues, pitcherValidationIssues = pitcherValidationIssues,
        showDiscardDialog = showDiscardDialog,
        onPickerDismiss = { pickerMode = null },
        onBatterIssuesDismiss = { batterValidationIssues = emptyList() },
        onPitcherIssuesDismiss = { pitcherValidationIssues = emptyList() },
        onDateError = { dateError = it },
        onContinueAfterBatterCheck = continueSaveAfterBatterCheck,
        onPerformSave = performSave,
        onDiscardDismiss = { showDiscardDialog = false },
        onDiscardConfirm = { showDiscardDialog = false; onBack() }
    )
}

@Composable
private fun ManualGameEntryList(
    myTeamName: String,
    myTeamDivisions: List<TeamDivision>,
    opponentTeams: List<Team>,
    availableTournaments: List<String>,
    availableLocations: List<String>,
    input: ManualGameHeaderInput,
    dateError: String?,
    optionalDetailsExpanded: Boolean,
    batterDrafts: MutableList<BatterDraft>,
    pitcherDrafts: MutableList<PitcherDraft>,
    isSaving: Boolean,
    isEditReady: Boolean,
    isEditMode: Boolean,
    onNavigateToImport: () -> Unit,
    onDateChange: (String) -> Unit,
    onDivisionSelect: (Long?) -> Unit,
    onOpponentNameChange: (String) -> Unit,
    onOpponentSelect: (Team) -> Unit,
    onOpponentAbbrChange: (String) -> Unit,
    onMyScoreChange: (String) -> Unit,
    onOppScoreChange: (String) -> Unit,
    onGameTypeSelect: (StatsGameTypeFilter) -> Unit,
    onEndReasonSelect: (String) -> Unit,
    onToggleOptionalDetails: () -> Unit,
    onTournamentNameChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onMemoChange: (String) -> Unit,
    onOpenPicker: (String) -> Unit,
    onSubmit: () -> Unit
) {
    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    val batterTotals = remember(batterDrafts.toList()) {
        val lines = batterDrafts.map { it.toLine() }
        val totalPa = lines.sumOf { it.pa }
        val totalHits = lines.sumOf { it.singles + it.doubles + it.triples + it.homeRuns }
        val totalRuns = lines.sumOf { it.runs }
        val totalRbi = lines.sumOf { it.rbi }
        val totalWalks = lines.sumOf { it.walks + it.hbp }
        Triple(totalPa, totalHits, Triple(totalRuns, totalRbi, totalWalks))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StepWizardTabBar(
            steps = listOf(
                StepWizardItem(label = "試合情報", hasError = dateError != null),
                StepWizardItem(
                    label = "打撃成績",
                    badgeText = batterDrafts.size.takeIf { it > 0 }?.let { "${it}名" }
                ),
                StepWizardItem(
                    label = "投球・保存",
                    badgeText = pitcherDrafts.size.takeIf { it > 0 }?.let { "${it}名" }
                )
            ),
            currentStep = currentStep,
            onStepSelected = { currentStep = it }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            when (currentStep) {
                0 -> {
                    if (!isEditMode) {
                        item(key = "csv_import_banner") {
                            ManualGameCsvImportBanner(onClick = onNavigateToImport)
                        }
                    }
                    item(key = "basic_info_header") {
                        SectionLabel(title = "試合結果（これだけでも登録可能）")
                    }
                    item(key = "basic_info_card") {
                        ManualGameBasicInfoCard(
                            myTeamName = myTeamName, myTeamDivisions = myTeamDivisions, opponentTeams = opponentTeams,
                            availableTournaments = availableTournaments, availableLocations = availableLocations,
                            input = input, dateError = dateError, optionalDetailsExpanded = optionalDetailsExpanded,
                            onDateChange = onDateChange,
                            onDivisionSelect = onDivisionSelect,
                            onOpponentNameChange = onOpponentNameChange,
                            onOpponentSelect = onOpponentSelect,
                            onOpponentAbbrChange = onOpponentAbbrChange,
                            onMyScoreChange = onMyScoreChange,
                            onOppScoreChange = onOppScoreChange,
                            onGameTypeSelect = onGameTypeSelect,
                            onEndReasonSelect = onEndReasonSelect,
                            onToggleOptionalDetails = onToggleOptionalDetails,
                            onTournamentNameChange = onTournamentNameChange,
                            onLocationChange = onLocationChange,
                            onMemoChange = onMemoChange
                        )
                    }
                }
                1 -> {
                    item(key = "batter_team_summary") {
                        val (totalPa, totalHits, triple) = batterTotals
                        val (totalRuns, totalRbi, totalBb) = triple
                        FlatSectionCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Text(
                                    text = "チーム合計（打者 ${batterDrafts.size}名）",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "打席 $totalPa / 安打 $totalHits / 四死球 $totalBb / 得点 $totalRuns / 打点 $totalRbi",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    item(key = "batters_header") {
                        SectionLabel(
                            title = "個人打撃成績（任意・打数は自動算出）",
                            trailing = {
                                OutlinedButton(onClick = { onOpenPicker("batter") }) {
                                    Icon(Icons.Outlined.Add, contentDescription = null)
                                    Spacer(Modifier.width(AppSpacing.xs))
                                    Text("選手を追加")
                                }
                            }
                        )
                    }
                    if (batterDrafts.isEmpty()) {
                        item(key = "batters_empty") {
                            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "「選手を追加」から打撃成績を入力できます。未入力のまま登録することも可能です。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(AppSpacing.md)
                                )
                            }
                        }
                    }
                    items(items = batterDrafts, key = { draft -> "batter_${draft.player.id}" }) { draft ->
                        val playerId = draft.player.id
                        ManualBatterCard(
                            draft = draft,
                            onUpdate = { updated ->
                                val targetIdx = batterDrafts.indexOfFirst { it.player.id == playerId }
                                if (targetIdx >= 0) batterDrafts[targetIdx] = updated
                            },
                            onRemove = {
                                val targetIdx = batterDrafts.indexOfFirst { it.player.id == playerId }
                                if (targetIdx >= 0) batterDrafts.removeAt(targetIdx)
                            }
                        )
                    }
                }
                else -> {
                    item(key = "pitchers_header") {
                        SectionLabel(
                            title = "個人投球成績（任意・投球数含む）",
                            trailing = {
                                OutlinedButton(onClick = { onOpenPicker("pitcher") }) {
                                    Icon(Icons.Outlined.Add, contentDescription = null)
                                    Spacer(Modifier.width(AppSpacing.xs))
                                    Text("投手を追加")
                                }
                            }
                        )
                    }
                    if (pitcherDrafts.isEmpty()) {
                        item(key = "pitchers_empty") {
                            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "「投手を追加」から投球成績を入力できます。未入力のまま登録することも可能です。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(AppSpacing.md)
                                )
                            }
                        }
                    }
                    items(items = pitcherDrafts, key = { draft -> "pitcher_${draft.player.id}" }) { draft ->
                        val playerId = draft.player.id
                        ManualPitcherCard(
                            draft = draft,
                            onUpdate = { updated ->
                                val targetIdx = pitcherDrafts.indexOfFirst { it.player.id == playerId }
                                if (targetIdx >= 0) pitcherDrafts[targetIdx] = updated
                            },
                            onRemove = {
                                val targetIdx = pitcherDrafts.indexOfFirst { it.player.id == playerId }
                                if (targetIdx >= 0) pitcherDrafts.removeAt(targetIdx)
                            }
                        )
                    }
                    item(key = "submit_summary") {
                        FlatSectionCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Text(
                                    text = "登録内容の確認",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${input.date} vs ${input.newOpponentName.ifBlank { "相手未設定" }}（${input.myScoreStr.ifBlank { "0" }} - ${input.oppScoreStr.ifBlank { "0" }}）",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "打撃 ${batterDrafts.size}名 / 投球 ${pitcherDrafts.size}名（保存時に打席数・自責点の整合性を自動チェックします）",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        when (currentStep) {
            0 -> StepWizardFooter(
                secondaryActionText = "この内容で登録する",
                secondaryEnabled = !isSaving && isEditReady,
                onSecondaryAction = onSubmit,
                primaryActionText = "次へ：打撃成績",
                primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                onPrimaryAction = { currentStep = 1 },
                applyNavigationBarsPadding = false
            )
            1 -> StepWizardFooter(
                secondaryActionText = "戻る",
                secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onSecondaryAction = { currentStep = 0 },
                primaryActionText = "次へ：投球・保存",
                primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                onPrimaryAction = { currentStep = 2 },
                applyNavigationBarsPadding = false
            )
            else -> StepWizardFooter(
                secondaryActionText = "戻る",
                secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onSecondaryAction = { currentStep = 1 },
                primaryActionText = "この内容で登録する",
                primaryLeadingIcon = Icons.Outlined.Save,
                primaryEnabled = isEditReady,
                isPrimaryLoading = isSaving,
                onPrimaryAction = onSubmit,
                applyNavigationBarsPadding = false
            )
        }
    }
}

@Composable
private fun ManualGameCsvImportBanner(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Outlined.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CSVファイルからまとめて取り込む",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "複数試合や過去データを一括インポート",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ManualGameEntryDialogs(
    pickerMode: String?,
    myPlayers: List<Player>,
    myTeamDivisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    batterDrafts: MutableList<BatterDraft>,
    pitcherDrafts: MutableList<PitcherDraft>,
    date: String,
    batterValidationIssues: List<ManualBatterValidationIssue>,
    pitcherValidationIssues: List<ManualPitcherValidationIssue>,
    showDiscardDialog: Boolean,
    onPickerDismiss: () -> Unit,
    onBatterIssuesDismiss: () -> Unit,
    onPitcherIssuesDismiss: () -> Unit,
    onDateError: (String) -> Unit,
    onContinueAfterBatterCheck: (String, List<ManualBatterLine>) -> Unit,
    onPerformSave: (String, List<ManualBatterLine>, List<ManualPitcherLine>) -> Unit,
    onDiscardDismiss: () -> Unit,
    onDiscardConfirm: () -> Unit
) {
    pickerMode?.let { mode ->
        val existingIds = if (mode == "batter") {
            batterDrafts.map { it.player.id }.toSet()
        } else {
            pitcherDrafts.map { it.player.id }.toSet()
        }
        ManualPlayerPickerSheet(
            mode = mode,
            myPlayers = myPlayers,
            existingIds = existingIds,
            selectedDivisionId = selectedDivisionId,
            myTeamDivisions = myTeamDivisions,
            onSelectPlayer = { p ->
                if (mode == "batter") batterDrafts.add(BatterDraft(player = p))
                else pitcherDrafts.add(PitcherDraft(player = p))
                onPickerDismiss()
            },
            onDismiss = onPickerDismiss
        )
    }

    if (batterValidationIssues.isNotEmpty()) {
        ManualBatterValidationDialog(
            issues = batterValidationIssues,
            onAutoCorrectAndSave = {
                val corrected = autoCorrectManualBatterLines(batterDrafts.map { it.toLine() })
                for (i in batterDrafts.indices) {
                    val line = corrected[i]
                    if (line.pa != (batterDrafts[i].pa.toIntOrNull() ?: 0)) {
                        batterDrafts[i] = batterDrafts[i].copy(pa = line.pa.toString())
                    }
                }
                onBatterIssuesDismiss()
                val normalizedDate = SeasonLogic.normalizeDateOrNull(date)
                if (normalizedDate != null) onContinueAfterBatterCheck(normalizedDate, corrected)
                else onDateError("試合日は YYYY-MM-DD 形式で正しい日付を入力してください")
            },
            onDismiss = onBatterIssuesDismiss
        )
    }

    if (pitcherValidationIssues.isNotEmpty()) {
        ManualPitcherValidationDialog(
            issues = pitcherValidationIssues,
            onAutoCorrectAndSave = {
                val correctedPitchers = autoCorrectManualPitcherLines(pitcherDrafts.map { it.toLine() })
                for (i in pitcherDrafts.indices) {
                    val line = correctedPitchers[i]
                    val currentEr = pitcherDrafts[i].earnedRuns.trim().toIntOrNull()?.coerceAtLeast(0)
                    if (line.earnedRuns != currentEr) {
                        pitcherDrafts[i] = pitcherDrafts[i].copy(earnedRuns = line.earnedRuns?.toString() ?: "")
                    }
                }
                onPitcherIssuesDismiss()
                val normalizedDate = SeasonLogic.normalizeDateOrNull(date)
                if (normalizedDate != null) onPerformSave(normalizedDate, batterDrafts.map { it.toLine() }, correctedPitchers)
                else onDateError("試合日は YYYY-MM-DD 形式で正しい日付を入力してください")
            },
            onDismiss = onPitcherIssuesDismiss
        )
    }

    if (showDiscardDialog) {
        UnsavedChangesDialog(
            onDiscard = onDiscardConfirm,
            onDismiss = onDiscardDismiss
        )
    }
}

private data class ManualGameHeaderInput(
    val date: String,
    val selectedOpponentId: Long?,
    val newOpponentName: String,
    val newOpponentAbbr: String,
    val myScoreStr: String,
    val oppScoreStr: String,
    val gameType: StatsGameTypeFilter,
    val endReason: String,
    val selectedDivisionId: Long?,
    val tournamentName: String,
    val location: String,
    val memo: String
)

private fun computeTodayDateString(): String {
    val cal = Calendar.getInstance()
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
}

private fun buildEditingGameHeader(
    game: Game,
    myTeamId: Long?,
    allTeams: List<Team>,
    defaultDate: String = ""
): ManualGameHeaderInput {
    val oppTeam = resolveOpponentTeam(game, myTeamId, allTeams)
    val ms = game.manualStats
    return ManualGameHeaderInput(
        date = if (defaultDate.isNotEmpty()) game.date.ifBlank { defaultDate } else game.date,
        selectedOpponentId = oppTeam?.id,
        newOpponentName = oppTeam?.name ?: "",
        newOpponentAbbr = oppTeam?.abbreviation ?: "",
        myScoreStr = (ms?.myTeamScore ?: 0).toString(),
        oppScoreStr = (ms?.opponentScore ?: 0).toString(),
        gameType = resolveGameType(game),
        endReason = game.endReason,
        selectedDivisionId = game.divisionId,
        tournamentName = game.tournamentName,
        location = game.location,
        memo = game.memo
    )
}

private fun resolveGameType(game: Game): StatsGameTypeFilter = when {
    game.isTeeBall -> StatsGameTypeFilter.TEE_BALL
    game.isTossBall -> StatsGameTypeFilter.TOSS_BALL
    else -> StatsGameTypeFilter.REGULAR
}

private fun resolveOpponentTeam(game: Game, myTeamId: Long?, allTeams: List<Team>): Team? {
    val oppId = if (myTeamId != null && game.visitorTeamId == myTeamId) game.homeTeamId else game.visitorTeamId
    return allTeams.firstOrNull { it.id == oppId }
}

private fun loadManualGameDrafts(
    game: Game,
    myPlayers: List<Player>,
    allTeams: List<Team>
): Pair<List<BatterDraft>, List<PitcherDraft>> {
    val playerById = myPlayers.associateBy { it.id }
    val fallbackTeamId = allTeams.firstOrNull { it.isMyTeam }?.id ?: game.homeTeamId
    fun resolveOrPlaceholder(playerId: Long): Player =
        playerById[playerId] ?: Player(
            id = playerId,
            teamId = fallbackTeamId,
            name = "退団/不明選手 (#$playerId)",
            kana = "",
            defaultUniformNumber = 0,
            throwBat = ""
        )
    val ms = game.manualStats
    val batters = ms?.batterLines?.distinctBy { it.playerId }?.map { line ->
        BatterDraft(
            player = resolveOrPlaceholder(line.playerId),
            gamesPlayed = line.gamesPlayed.coerceAtLeast(1),
            pa = line.pa.takeIf { it > 0 }?.toString() ?: "",
            walks = line.walks.takeIf { it > 0 }?.toString() ?: "",
            hbp = line.hbp.takeIf { it > 0 }?.toString() ?: "",
            singles = line.singles.takeIf { it > 0 }?.toString() ?: "",
            doubles = line.doubles.takeIf { it > 0 }?.toString() ?: "",
            triples = line.triples.takeIf { it > 0 }?.toString() ?: "",
            homeRuns = line.homeRuns.takeIf { it > 0 }?.toString() ?: "",
            strikeouts = line.strikeouts.takeIf { it > 0 }?.toString() ?: "",
            runs = line.runs.takeIf { it > 0 }?.toString() ?: "",
            rbi = line.rbi.takeIf { it > 0 }?.toString() ?: "",
            stolenBases = line.stolenBases.takeIf { it > 0 }?.toString() ?: "",
            sacHits = line.sacHits.takeIf { it > 0 }?.toString() ?: "",
            sacFlies = line.sacFlies.takeIf { it > 0 }?.toString() ?: "",
            showSacFields = line.sacHits > 0 || line.sacFlies > 0
        )
    }.orEmpty()
    val pitchers = ms?.pitcherLines?.distinctBy { it.playerId }?.map { line ->
        val whole = line.outsRecorded / 3
        val partial = line.outsRecorded % 3
        PitcherDraft(
            player = resolveOrPlaceholder(line.playerId),
            gamesPitched = line.gamesPitched.coerceAtLeast(1),
            wholeInnings = whole.takeIf { it > 0 }?.toString() ?: "",
            partialOuts = partial,
            pitchCount = line.pitchCount.takeIf { it > 0 }?.toString() ?: "",
            hitsAllowed = line.hitsAllowed.takeIf { it > 0 }?.toString() ?: "",
            runsAllowed = line.runsAllowed.takeIf { it > 0 }?.toString() ?: "",
            earnedRuns = line.earnedRuns?.toString() ?: "",
            strikeouts = line.strikeouts.takeIf { it > 0 }?.toString() ?: "",
            walks = line.walks.takeIf { it > 0 }?.toString() ?: "",
            hbp = line.hbp.takeIf { it > 0 }?.toString() ?: ""
        )
    }.orEmpty()
    return batters to pitchers
}

private fun hasEditingGameUnsavedChanges(
    game: Game,
    myTeamId: Long?,
    allTeams: List<Team>,
    input: ManualGameHeaderInput,
    linesInitialized: Boolean,
    batterDrafts: List<BatterDraft>,
    pitcherDrafts: List<PitcherDraft>,
    initialEditBatterIds: List<Long>?,
    initialEditPitcherIds: List<Long>?
): Boolean {
    val ms = game.manualStats
    val expected = buildEditingGameHeader(game, myTeamId, allTeams)
    if (input != expected) return true
    if (!linesInitialized) return false
    if (batterDrafts.map { it.player.id } != (initialEditBatterIds ?: emptyList<Long>())) return true
    if (pitcherDrafts.map { it.player.id } != (initialEditPitcherIds ?: emptyList<Long>())) return true
    if (batterDrafts.zip(ms?.batterLines?.distinctBy { it.playerId }.orEmpty()).any { (d, l) -> hasManualBatterDraftChanged(d, l) }) return true
    return pitcherDrafts.zip(ms?.pitcherLines?.distinctBy { it.playerId }.orEmpty()).any { (d, l) -> hasManualPitcherDraftChanged(d, l) }
}

private fun hasManualBatterDraftChanged(d: BatterDraft, l: ManualBatterLine): Boolean {
    if ((d.pa.toIntOrNull() ?: 0) != l.pa) return true
    if ((d.walks.toIntOrNull() ?: 0) != l.walks) return true
    if ((d.hbp.toIntOrNull() ?: 0) != l.hbp) return true
    if ((d.singles.toIntOrNull() ?: 0) != l.singles) return true
    if ((d.doubles.toIntOrNull() ?: 0) != l.doubles) return true
    if ((d.triples.toIntOrNull() ?: 0) != l.triples) return true
    if ((d.homeRuns.toIntOrNull() ?: 0) != l.homeRuns) return true
    if ((d.strikeouts.toIntOrNull() ?: 0) != l.strikeouts) return true
    if ((d.runs.toIntOrNull() ?: 0) != l.runs) return true
    if ((d.rbi.toIntOrNull() ?: 0) != l.rbi) return true
    if ((d.stolenBases.toIntOrNull() ?: 0) != l.stolenBases) return true
    if ((d.sacHits.toIntOrNull() ?: 0) != l.sacHits) return true
    return (d.sacFlies.toIntOrNull() ?: 0) != l.sacFlies
}

private fun hasManualPitcherDraftChanged(d: PitcherDraft, l: ManualPitcherLine): Boolean {
    if (((d.wholeInnings.toIntOrNull() ?: 0) * 3 + d.partialOuts) != l.outsRecorded) return true
    if ((d.pitchCount.toIntOrNull() ?: 0) != l.pitchCount) return true
    if ((d.hitsAllowed.toIntOrNull() ?: 0) != l.hitsAllowed) return true
    if ((d.runsAllowed.toIntOrNull() ?: 0) != l.runsAllowed) return true
    if (d.earnedRuns.trim().toIntOrNull()?.coerceAtLeast(0) != l.earnedRuns) return true
    if ((d.strikeouts.toIntOrNull() ?: 0) != l.strikeouts) return true
    if ((d.walks.toIntOrNull() ?: 0) != l.walks) return true
    return (d.hbp.toIntOrNull() ?: 0) != l.hbp
}

private fun hasNewGameUnsavedChanges(
    todayStr: String,
    input: ManualGameHeaderInput,
    hasBatters: Boolean,
    hasPitchers: Boolean
): Boolean {
    val defaultHeader = ManualGameHeaderInput(
        date = todayStr,
        selectedOpponentId = null,
        newOpponentName = "",
        newOpponentAbbr = "",
        myScoreStr = "0",
        oppScoreStr = "0",
        gameType = StatsGameTypeFilter.REGULAR,
        endReason = "",
        selectedDivisionId = null,
        tournamentName = "",
        location = "",
        memo = ""
    )
    return input != defaultHeader || hasBatters || hasPitchers
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualGameBasicInfoCard(
    myTeamName: String,
    myTeamDivisions: List<TeamDivision>,
    opponentTeams: List<Team>,
    availableTournaments: List<String>,
    availableLocations: List<String>,
    input: ManualGameHeaderInput,
    dateError: String?,
    optionalDetailsExpanded: Boolean,
    onDateChange: (String) -> Unit,
    onDivisionSelect: (Long?) -> Unit,
    onOpponentNameChange: (String) -> Unit,
    onOpponentSelect: (Team) -> Unit,
    onOpponentAbbrChange: (String) -> Unit,
    onMyScoreChange: (String) -> Unit,
    onOppScoreChange: (String) -> Unit,
    onGameTypeSelect: (StatsGameTypeFilter) -> Unit,
    onEndReasonSelect: (String) -> Unit,
    onToggleOptionalDetails: () -> Unit,
    onTournamentNameChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onMemoChange: (String) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            DateInputField(
                value = input.date,
                onValueChange = onDateChange,
                label = "試合日",
                isError = dateError != null,
                errorMessage = dateError,
                modifier = Modifier.fillMaxWidth()
            )

            if (myTeamDivisions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = "部門・クラス",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DivisionSingleSelectRow(
                        divisions = myTeamDivisions,
                        selectedDivisionId = input.selectedDivisionId,
                        onSelect = onDivisionSelect
                    )
                }
            }

            OpponentTeamField(
                value = input.newOpponentName,
                teams = opponentTeams,
                onValueChange = onOpponentNameChange,
                onSelectTeam = onOpponentSelect,
                label = "対戦相手チーム名",
                placeholder = "入力または登録済みチームを選択"
            )
            OutlinedTextField(
                value = input.newOpponentAbbr,
                onValueChange = onOpponentAbbrChange,
                label = { Text("短縮名・略称（任意・例: 東町）") },
                placeholder = { Text("未入力時は先頭3文字") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                OutlinedTextField(
                    value = input.myScoreStr,
                    onValueChange = onMyScoreChange,
                    label = { Text("$myTeamName 得点") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = input.oppScoreStr,
                    onValueChange = onOppScoreChange,
                    label = { Text("相手得点") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                listOf(
                    StatsGameTypeFilter.REGULAR to "通常(9人)",
                    StatsGameTypeFilter.TEE_BALL to "Tボール(10人)",
                    StatsGameTypeFilter.TOSS_BALL to "トスボール(10人)"
                ).forEach { (gt, label) ->
                    FilterChip(
                        selected = input.gameType == gt,
                        onClick = { onGameTypeSelect(gt) },
                        label = { Text(label) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "終了種別",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Game.END_REASON_OPTIONS.forEach { (value, label) ->
                        FilterChip(
                            selected = input.endReason == value,
                            onClick = { onEndReasonSelect(value) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            ManualOptionalDetailsSection(
                tournamentName = input.tournamentName,
                location = input.location,
                memo = input.memo,
                availableTournaments = availableTournaments,
                availableLocations = availableLocations,
                expanded = optionalDetailsExpanded,
                onToggleExpanded = onToggleOptionalDetails,
                onTournamentNameChange = onTournamentNameChange,
                onLocationChange = onLocationChange,
                onMemoChange = onMemoChange
            )
        }
    }
}

@Composable
private fun ManualOptionalDetailsSection(
    tournamentName: String,
    location: String,
    memo: String,
    availableTournaments: List<String>,
    availableLocations: List<String>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onTournamentNameChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onMemoChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpanded)
            .padding(vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "大会名・球場・メモ（任意）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!expanded) {
                val summary = listOf(tournamentName, location, memo)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ・ ")
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
        Icon(
            imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
            contentDescription = if (expanded) "閉じる" else "開く",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (expanded) {
        TournamentNameField(
            value = tournamentName,
            onValueChange = onTournamentNameChange,
            suggestions = availableTournaments,
            label = "大会名（任意）",
            placeholder = "例: 春季大会、練習試合"
        )

        LocationNameField(
            value = location,
            onValueChange = onLocationChange,
            suggestions = availableLocations,
            label = "球場・場所（任意）",
            placeholder = "例: 中央小学校、市民球場"
        )

        OutlinedTextField(
            value = memo,
            onValueChange = onMemoChange,
            label = { Text("メモ（任意）") },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualPlayerPickerSheet(
    mode: String,
    myPlayers: List<Player>,
    existingIds: Set<Long>,
    selectedDivisionId: Long?,
    myTeamDivisions: List<TeamDivision>,
    onSelectPlayer: (Player) -> Unit,
    onDismiss: () -> Unit
) {
    var showAllPlayersInPicker by remember(mode, selectedDivisionId) { mutableStateOf(false) }
    val baseCandidates = myPlayers.filter { it.id !in existingIds }
    val candidates = if (selectedDivisionId != null && !showAllPlayersInPicker) {
        SeasonLogic.filterPlayersByDivision(baseCandidates, selectedDivisionId)
    } else {
        baseCandidates
    }

    AppFormBottomSheet(
        title = if (mode == "batter") "打者を選択" else "投手を選択",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            if (selectedDivisionId != null) {
                val divName = SeasonLogic.resolveDivisionName(selectedDivisionId, myTeamDivisions) ?: ""
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showAllPlayersInPicker) "全選手を表示中" else "部門「$divName」で絞り込み中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showAllPlayersInPicker = !showAllPlayersInPicker }) {
                        Text(if (showAllPlayersInPicker) "部門のみ" else "全員表示")
                    }
                }
            }
            if (candidates.isEmpty()) {
                Text(
                    text = "追加できる自チーム選手がいません。",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                candidates.forEach { p ->
                    TextButton(
                        onClick = { onSelectPlayer(p) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = p.nameWithUniform,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun ManualBatterValidationDialog(
    issues: List<ManualBatterValidationIssue>,
    onAutoCorrectAndSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("打席数の確認") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text("以下の選手で打席数が安打・四死球・犠打・犠飛の合計を下回っています。")
                issues.forEach { issue ->
                    Text(
                        text = "・${issue.playerName}: 打席 ${issue.currentPa}（最低 ${issue.requiredPa}）",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAutoCorrectAndSave) {
                Text("打席数を自動補正して保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("修正する")
            }
        }
    )
}

@Composable
private fun ManualPitcherValidationDialog(
    issues: List<ManualPitcherValidationIssue>,
    onAutoCorrectAndSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("投球成績の確認") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text("以下の投手で自責点が失点を上回っています。")
                issues.forEach { issue ->
                    Text(
                        text = "・${issue.playerName}: 自責点 ${issue.earnedRuns}（失点 ${issue.runsAllowed}）",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAutoCorrectAndSave) {
                Text("自責点を失点に合わせて保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("修正する")
            }
        }
    )
}

internal const val MAX_MANUAL_SCORE = 999
internal const val MAX_MANUAL_SCORE_DIGITS = 3

internal data class ManualBatterValidationIssue(
    val playerId: Long,
    val playerName: String,
    val currentPa: Int,
    val requiredPa: Long
)

private fun computeRequiredPaLong(line: ManualBatterLine): Long =
    line.walks.toLong() + line.hbp.toLong() + line.sacHits.toLong() +
        line.sacFlies.toLong() + line.hits.toLong() + line.strikeouts.toLong()

internal fun validateManualBatterLines(
    lines: List<ManualBatterLine>,
    playerNames: Map<Long, String> = emptyMap()
): List<ManualBatterValidationIssue> = lines.mapNotNull { line ->
    val requiredPa = computeRequiredPaLong(line)
    if (line.pa.toLong() < requiredPa) {
        ManualBatterValidationIssue(
            playerId = line.playerId,
            playerName = playerNames[line.playerId] ?: "選手#${line.playerId}",
            currentPa = line.pa,
            requiredPa = requiredPa
        )
    } else {
        null
    }
}

internal fun autoCorrectManualBatterLines(
    lines: List<ManualBatterLine>
): List<ManualBatterLine> = lines.map { line ->
    val requiredPa = computeRequiredPaLong(line)
    if (line.pa.toLong() < requiredPa) {
        line.copy(pa = requiredPa.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    } else {
        line
    }
}

internal data class ManualPitcherValidationIssue(
    val playerId: Long,
    val playerName: String,
    val runsAllowed: Int,
    val earnedRuns: Int
)

internal fun validateManualPitcherLines(
    lines: List<ManualPitcherLine>,
    playerNames: Map<Long, String> = emptyMap()
): List<ManualPitcherValidationIssue> = lines.mapNotNull { line ->
    val er = line.earnedRuns
    if (er != null && er > line.runsAllowed) {
        ManualPitcherValidationIssue(
            playerId = line.playerId,
            playerName = playerNames[line.playerId] ?: "選手#${line.playerId}",
            runsAllowed = line.runsAllowed,
            earnedRuns = er
        )
    } else {
        null
    }
}

internal fun autoCorrectManualPitcherLines(
    lines: List<ManualPitcherLine>
): List<ManualPitcherLine> = lines.map { line ->
    val er = line.earnedRuns
    if (er != null && er > line.runsAllowed) line.copy(earnedRuns = line.runsAllowed) else line
}

@Preview(showBackground = true)
@Composable
private fun ManualGameEntryPreview() {
    BaseballScoreSheetTheme {
        ManualGameEntryContent(
            myTeamName = "ベボマネ少年団",
            myPlayers = listOf(Player(1L, 1L, "山田 太郎", "やまだ", 10, "右投右打")),
            opponentTeams = listOf(Team(2L, "東小ベアーズ", "東小")),
            availableTournaments = listOf("春季大会", "練習試合"),
            availableLocations = listOf("中央小学校", "市民球場"),
            onSave = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onBack = {}
        )
    }
}
