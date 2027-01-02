package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.DeleteConfirmFormatter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.safeLaunch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.HelpOutline
import com.example.baseballscoresheet.ui.icons.outlined.AddChart
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import com.example.baseballscoresheet.ui.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomMetricFormat
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameOutcome
import com.example.baseballscoresheet.data.GameResultBrief
import com.example.baseballscoresheet.data.OpponentRecordSummary
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsExportKind
import com.example.baseballscoresheet.data.StatsExporter
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamRecordSummary
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.SectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class BatterColumnPreset(val label: String) {
    BASIC("基本"),
    DISCIPLINE("選球・貢献"),
    ADVANCED("スコア詳細")
}

internal enum class PitcherColumnPreset(val label: String) {
    BASIC("基本"),
    CONTROL("制球・支配"),
    ADVANCED("スコア詳細")
}

@Composable
fun TeamStatsScreen(
    repository: DataRepository,
    onNavigateToManualEntry: () -> Unit,
    onNavigateToManualEdit: (Long) -> Unit = {},
    onNavigateToGameDetail: (Long) -> Unit = {},
    onNavigateToImport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val viewModel = remember(repository) { TeamStatsViewModel(repository, scope) }
    val uiState by viewModel.uiState.collectAsState()
    val allGames by repository.games.collectAsState()
    val allTeams by repository.teams.collectAsState()
    val allPitchRecords by repository.pitchRecords.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    val practiceToolsData by repository.practiceToolsData.collectAsState()
    val myTeamId = uiState.snapshot.myTeam?.id
    val currentSeason = remember(uiState.myTeamSeasons, myTeamId) {
        com.example.baseballscoresheet.data.SeasonLogic.resolveCurrentSeason(uiState.myTeamSeasons, myTeamId)
    }
    val filteredScoreGames = remember(allGames, myTeamId, uiState.filter, currentSeason) {
        filterScoreGamesForStats(
            games = allGames,
            myTeamId = myTeamId,
            filter = uiState.filter,
            currentSeason = currentSeason
        )
    }
    val filteredScoreGameIds = remember(filteredScoreGames) {
        filteredScoreGames.map { it.id }.toSet()
    }
    val filteredScoreRecords = remember(allPitchRecords, filteredScoreGameIds) {
        allPitchRecords.filter { it.gameId in filteredScoreGameIds }
    }
    val chartFilterKey = remember(uiState.filter) {
        "${uiState.filter.period.name}_${uiState.filter.customStartDate}_${uiState.filter.customEndDate}_${uiState.filter.tournamentName}_${uiState.filter.divisionId}_${uiState.filter.recentGamesLimit}_${uiState.filter.gameType.name}"
    }

    TeamStatsScreenContent(
        uiState = uiState,
        filteredScoreGames = filteredScoreGames,
        filteredScoreRecords = filteredScoreRecords,
        allTeamsForBoard = allTeams,
        allGamesForBoard = allGames,
        allPitchRecordsForBoard = allPitchRecords,
        savedTournamentsForBoard = appSettings.savedTournaments,
        chartFilterKey = chartFilterKey,
        onPeriodSelected = viewModel::setPeriod,
        onCustomDateApplied = viewModel::setCustomDateRange,
        onRecentGamesLimitSelected = viewModel::setRecentGamesLimit,
        onTournamentSelected = viewModel::setTournament,
        onDivisionSelected = viewModel::setDivision,
        onGameTypeSelected = viewModel::setGameType,
        onBaseInningsSelected = viewModel::setBaseInnings,
        onEraRunBasisSelected = viewModel::setEraRunBasis,
        onBatterQualificationChanged = viewModel::setBatterQualification,
        onPitcherQualificationChanged = viewModel::setPitcherQualification,
        onSaveDefaultPeriod = { period, start, end ->
            viewModel.saveDefaultPeriod(period, start, end)
        },
        onUpdateDisplaySettings = viewModel::updateDisplaySettings,
        onUpdateQualificationFactors = viewModel::updateQualificationFactors,
        onBatterSortClick = viewModel::toggleBatterSort,
        onPitcherSortClick = viewModel::togglePitcherSort,
        onToggleTrendBadges = viewModel::setShowTrendBadges,
        onSelectTrendWindow = viewModel::setTrendRecentGames,
        onSaveCustomQuestTargets = viewModel::updateCustomTeamQuestTargets,
        onDeleteManualGame = viewModel::deleteManualGame,
        onDeleteManualGames = viewModel::deleteManualGames,
        onUpdateManualGamesDivision = viewModel::updateManualGamesDivision,
        onSaveCustomMetric = viewModel::upsertCustomMetric,
        onDeleteCustomMetric = viewModel::deleteCustomMetric,
        onNavigateToManualEntry = onNavigateToManualEntry,
        onNavigateToManualEdit = onNavigateToManualEdit,
        onNavigateToGameDetail = onNavigateToGameDetail,
        onNavigateToImport = onNavigateToImport,
        pastRadarResolverForPlayer = { pid, ghostPeriod ->
            com.example.baseballscoresheet.data.GrowthGhostCalculator.calculatePastRadar(
                playerId = pid,
                period = ghostPeriod,
                teams = allTeams,
                players = repository.players.value,
                games = allGames,
                pitchRecords = allPitchRecords,
                lineups = repository.lineups.value,
                substitutions = repository.substitutions.value,
                attendanceRecords = repository.attendanceRecords.value,
                baseFilter = uiState.filter,
                currentSeason = currentSeason
            )
        },
        speedGunSummaries = practiceToolsData.speedGunSummaries,
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TeamStatsScreenContent(
    uiState: TeamStatsUiState,
    filteredScoreGames: List<Game> = emptyList(),
    filteredScoreRecords: List<com.example.baseballscoresheet.data.PitchRecord> = emptyList(),
    allTeamsForBoard: List<Team> = emptyList(),
    allGamesForBoard: List<Game> = emptyList(),
    allPitchRecordsForBoard: List<com.example.baseballscoresheet.data.PitchRecord> = emptyList(),
    savedTournamentsForBoard: List<String> = emptyList(),
    pastRadarResolverForPlayer: ((Long, com.example.baseballscoresheet.data.GrowthGhostPeriod) -> com.example.baseballscoresheet.data.PlayerRadarParams?)? = null,
    speedGunSummaries: List<com.example.baseballscoresheet.data.SpeedGunSummary> = emptyList(),
    chartFilterKey: String = "",
    onPeriodSelected: (StatsPeriodFilter) -> Unit,
    onCustomDateApplied: (String, String) -> Unit,
    onRecentGamesLimitSelected: (Int?) -> Unit = {},
    onTournamentSelected: (String) -> Unit,
    onDivisionSelected: (Long?) -> Unit = {},
    onGameTypeSelected: (StatsGameTypeFilter) -> Unit,
    onBaseInningsSelected: (Int) -> Unit,
    onEraRunBasisSelected: (EraRunBasis) -> Unit,
    onBatterQualificationChanged: (BatterQualificationFilter) -> Unit = {},
    onPitcherQualificationChanged: (PitcherQualificationFilter) -> Unit = {},
    onSaveDefaultPeriod: (StatsPeriodFilter, String, String) -> Unit,
    onUpdateDisplaySettings: (Set<String>, Set<String>, Set<String>) -> Unit,
    onUpdateQualificationFactors: (Double, Double) -> Unit = { _, _ -> },
    onBatterSortClick: (BatterSortKey) -> Unit,
    onPitcherSortClick: (PitcherSortKey) -> Unit,
    onToggleTrendBadges: (Boolean) -> Unit = {},
    onSelectTrendWindow: (Int) -> Unit = {},
    onSaveCustomQuestTargets: (Map<String, Int>) -> Unit = {},
    onDeleteManualGame: (Long) -> Unit,
    onDeleteManualGames: (Set<Long>) -> Unit = {},
    onUpdateManualGamesDivision: (Set<Long>, Long?) -> Unit = { _, _ -> },
    onSaveCustomMetric: (
        existingId: Long?,
        name: String,
        target: CustomMetricTarget,
        formula: String,
        format: CustomMetricFormat,
        higherIsBetter: Boolean
    ) -> Unit,
    onDeleteCustomMetric: (Long) -> Unit,
    onNavigateToManualEntry: () -> Unit,
    onNavigateToManualEdit: (Long) -> Unit = {},
    onNavigateToGameDetail: (Long) -> Unit = {},
    onNavigateToImport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var isFilterExpanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showCustomPeriodDialog by remember { mutableStateOf(false) }
    var showRecentGamesDialog by remember { mutableStateOf(false) }
    var showBatterQualificationDialog by remember { mutableStateOf(false) }
    var showPitcherQualificationDialog by remember { mutableStateOf(false) }
    var showManualGamesDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDisplayCustomizeDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showGlossaryDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var previewImageKind by remember { mutableStateOf<StatsImageKind?>(null) }
    var showCustomMetricsDialog by remember { mutableStateOf(false) }
    var customMetricsInitialTarget by remember { mutableStateOf(CustomMetricTarget.BATTER) }
    var anonymizeExport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var pendingCsvTempPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedBatterDetail by remember { mutableStateOf<BatterStats?>(null) }
    var selectedPitcherDetail by remember { mutableStateOf<PitcherStats?>(null) }
    var selectedAbilityPlayerId by remember { mutableStateOf<Long?>(null) }
    var selectedOpponentDetail by remember { mutableStateOf<OpponentRecordSummary?>(null) }
    var manualGameToDelete by remember { mutableStateOf<Game?>(null) }

    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val tempPath = pendingCsvTempPath
        pendingCsvTempPath = null
        if (uri == null) {
            if (!tempPath.isNullOrBlank()) {
                runCatching { java.io.File(tempPath).delete() }
            }
            return@rememberLauncherForActivityResult
        }
        if (tempPath.isNullOrBlank()) {
            AppToast.error("CSVデータが見つかりませんでした。もう一度お試しください")
            return@rememberLauncherForActivityResult
        }
        uiScope.launch {
            val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val tempFile = java.io.File(tempPath)
                try {
                    if (!tempFile.exists()) return@withContext Result.failure<Unit>(IllegalStateException("一時ファイルが見つかりません"))
                    val out = context.contentResolver.openOutputStream(uri, "wt")
                        ?: return@withContext Result.failure<Unit>(IllegalStateException("出力ストリームを開けませんでした"))
                    out.use { stream ->
                        tempFile.inputStream().use { input -> input.copyTo(stream) }
                    }
                    Result.success(Unit)
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
            if (saved.isSuccess) {
                AppToast.show("CSVファイルを保存しました")
            } else {
                AppToast.show("保存に失敗しました: ${saved.exceptionOrNull()?.message ?: "不明なエラー"}")
            }
        }
    }

    val snapshot = uiState.snapshot
    val basePeriodLabel = if (uiState.filter.period == StatsPeriodFilter.CUSTOM &&
        (uiState.filter.customStartDate.isNotBlank() || uiState.filter.customEndDate.isNotBlank())
    ) {
        "${uiState.filter.customStartDate.ifBlank { "..." }}〜${uiState.filter.customEndDate.ifBlank { "..." }}"
    } else {
        uiState.filter.period.label
    }
    val recentLimit = uiState.filter.recentGamesLimit
    val activePeriodLabel = if (recentLimit != null) {
        "${basePeriodLabel}（直近${recentLimit}試合）"
    } else {
        basePeriodLabel
    }
    val activeDivisionLabel = uiState.filter.divisionId?.let { id ->
        uiState.myTeamDivisions.find { it.id == id }?.name
    }
    val activeExportConditionLabel = buildList {
        add(activePeriodLabel)
        if (!activeDivisionLabel.isNullOrBlank()) add(activeDivisionLabel)
        if (uiState.filter.tournamentName.isNotBlank()) add(uiState.filter.tournamentName)
        if (uiState.filter.gameType != StatsGameTypeFilter.ALL) add(uiState.filter.gameType.label)
    }.joinToString(" ・ ")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "成績",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val teamLabel = snapshot.myTeam?.name ?: "自チーム未設定"
                        val activeDivLabel = uiState.filter.divisionId?.let { id ->
                            uiState.myTeamDivisions.find { it.id == id }?.name
                        }
                        val subTitle = buildString {
                            append(teamLabel)
                            if (!activeDivLabel.isNullOrBlank()) append(" [$activeDivLabel]")
                            append(" ・ ${snapshot.filteredGameCount}試合")
                        }
                        Text(
                            text = subTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToManualEntry) {
                        Icon(
                            imageVector = Icons.Outlined.AddChart,
                            contentDescription = "成績を追加（簡易登録・CSV）"
                        )
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "集計条件設定"
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "その他メニュー"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("成績エクスポート") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showExportDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("指標ガイド") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showGlossaryDialog = true
                                }
                            )
                        }
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                listOf("チーム", "打撃", "投球", "グラフ", "成長", "大会表").forEachIndexed { index, label ->
                    val isSelected = selectedTab == index
                    Tab(
                        selected = isSelected,
                        onClick = { selectedTab = index }
                    ) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .padding(horizontal = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }
            }

            // 1行コンパクト絞込サマリーバー（タップで詳細フィルターシートを開く）
            val activeDivLabel = uiState.filter.divisionId?.let { id ->
                uiState.myTeamDivisions.find { it.id == id }?.name
            }
            val filterSummaryText = remember(
                basePeriodLabel,
                activeDivLabel,
                uiState.myTeamDivisions.isNotEmpty(),
                uiState.filter.gameType,
                recentLimit,
                uiState.filter.tournamentName
            ) {
                buildList {
                    add(basePeriodLabel)
                    add(activeDivLabel ?: if (uiState.myTeamDivisions.isNotEmpty()) "全体" else "全選手")
                    add(if (recentLimit != null) "直近${recentLimit}試合" else "全試合")
                    if (uiState.filter.gameType != StatsGameTypeFilter.ALL) add(uiState.filter.gameType.label)
                    if (uiState.filter.tournamentName.isNotBlank()) add(uiState.filter.tournamentName)
                }.joinToString(" ・ ")
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isFilterExpanded = true }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = filterSummaryText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "絞込",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "絞り込みを開く",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            if (isFilterExpanded) {
                AppFormBottomSheet(
                    title = "成績フィルター",
                    headerIcon = Icons.Outlined.Tune,
                    onDismiss = { isFilterExpanded = false },
                    dismissText = "閉じる"
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        if (uiState.myTeamDivisions.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text(
                                    text = "部門・クラス",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                DivisionFilterBar(
                                    divisions = uiState.myTeamDivisions,
                                    selectedDivisionId = uiState.filter.divisionId,
                                    onDivisionSelected = onDivisionSelected,
                                    allLabel = "チーム全体"
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text(
                                text = "期間・年度",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatsPeriodFilter.entries.forEach { period ->
                                    val selected = uiState.filter.period == period
                                    val label = if (period == StatsPeriodFilter.CUSTOM && selected &&
                                        (uiState.filter.customStartDate.isNotBlank() || uiState.filter.customEndDate.isNotBlank())
                                    ) {
                                        "${uiState.filter.customStartDate.ifBlank { "..." }}〜${uiState.filter.customEndDate.ifBlank { "..." }}"
                                    } else {
                                        period.label
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (period == StatsPeriodFilter.CUSTOM) {
                                                isFilterExpanded = false
                                                showCustomPeriodDialog = true
                                            } else {
                                                onPeriodSelected(period)
                                            }
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                                        leadingIcon = if (period == StatsPeriodFilter.CUSTOM) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Outlined.DateRange,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        } else {
                                            null
                                        }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text(
                                text = "試合種別",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                StatsGameTypeFilter.entries.forEach { gt ->
                                    FilterChip(
                                        selected = uiState.filter.gameType == gt,
                                        onClick = { onGameTypeSelected(gt) },
                                        label = { Text(gt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text(
                                text = "対象試合数",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val presetLimits = listOf(3, 5, 10)
                                val isCustomLimit = recentLimit != null && recentLimit !in presetLimits
                                FilterChip(
                                    selected = recentLimit == null,
                                    onClick = { onRecentGamesLimitSelected(null) },
                                    label = { Text("全試合", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                )
                                presetLimits.forEach { n ->
                                    FilterChip(
                                        selected = recentLimit == n,
                                        onClick = { onRecentGamesLimitSelected(n) },
                                        label = { Text("直近${n}試合", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                    )
                                }
                                FilterChip(
                                    selected = isCustomLimit,
                                    onClick = {
                                        isFilterExpanded = false
                                        showRecentGamesDialog = true
                                    },
                                    label = {
                                        Text(
                                            text = if (isCustomLimit) "直近${recentLimit}試合" else "試合数指定",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }

                        if (uiState.availableTournaments.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text(
                                    text = "大会",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = uiState.filter.tournamentName.isBlank(),
                                        onClick = { onTournamentSelected("") },
                                        label = { Text("全大会", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                    )
                                    uiState.availableTournaments.forEach { tName ->
                                        FilterChip(
                                            selected = uiState.filter.tournamentName == tName,
                                            onClick = {
                                                onTournamentSelected(if (uiState.filter.tournamentName == tName) "" else tName)
                                            },
                                            label = { Text(tName, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "換算規定イニング: ${uiState.filter.baseInnings}回",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    onDivisionSelected(null)
                                    onPeriodSelected(StatsPeriodFilter.ALL)
                                    onRecentGamesLimitSelected(null)
                                    onTournamentSelected("")
                                    onGameTypeSelected(StatsGameTypeFilter.ALL)
                                }
                            ) {
                                Text("条件をリセット")
                            }
                        }
                    }
                }
            }

            if (selectedTab == 5) {
                val activeSeasonForBoard = uiState.myTeamSeasons.firstOrNull { it.isCurrent }
                    ?: uiState.myTeamSeasons.firstOrNull()
                val selectedSeasonIdForBoard = if (uiState.filter.period == StatsPeriodFilter.THIS_FISCAL_YEAR) {
                    activeSeasonForBoard?.id
                } else {
                    null
                }
                TournamentBoardTab(
                    myTeam = snapshot.myTeam,
                    allTeams = allTeamsForBoard,
                    allGames = allGamesForBoard,
                    allPitchRecords = allPitchRecordsForBoard,
                    savedTournaments = savedTournamentsForBoard,
                    seasons = uiState.myTeamSeasons,
                    selectedSeasonId = selectedSeasonIdForBoard,
                    selectedTournamentFilter = uiState.filter.tournamentName,
                    selectedTeamIdFilter = snapshot.myTeam?.id
                )
            } else if (snapshot.myTeam == null) {
                EmptyStateView(
                    icon = Icons.Outlined.BarChart,
                    title = "自チームが設定されていません",
                    description = "チーム管理画面で自チーム（マイチーム）を設定すると成績が集計されます。"
                )
            } else if (snapshot.filteredGameCount == 0 && snapshot.batters.isEmpty() && snapshot.pitchers.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.BarChart,
                    title = "対象期間の成績データがありません",
                    description = "試合スコアを記録するか、簡易登録・CSVインポートから成績を追加してください。",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            OutlinedButton(onClick = onNavigateToManualEntry) {
                                Text("簡易試合登録")
                            }
                            OutlinedButton(onClick = onNavigateToImport) {
                                Text("CSV取り込み")
                            }
                        }
                    }
                )
            } else {
                when (selectedTab) {
                    0 -> TeamSummaryTab(
                        snapshot = snapshot,
                        baseInnings = uiState.filter.baseInnings,
                        eraRunBasis = uiState.filter.eraRunBasis,
                        hiddenSummaryKeys = uiState.hiddenSummaryKeys,
                        onOpenGame = { gameId, isManual ->
                            if (isManual) onNavigateToManualEdit(gameId) else onNavigateToGameDetail(gameId)
                        },
                        onSelectOpponent = { selectedOpponentDetail = it }
                    )
                    1 -> BatterListTab(
                        batters = uiState.filteredBatters,
                        totalBatterCount = snapshot.batters.size,
                        teamGames = snapshot.filteredGameCount,
                        qualification = uiState.batterQualification,
                        qualifiedPaFactor = uiState.qualifiedPaFactor,
                        onQualificationChanged = onBatterQualificationChanged,
                        onOpenCustomQualification = { showBatterQualificationDialog = true },
                        customMetrics = uiState.customMetrics.filter { it.target == CustomMetricTarget.BATTER },
                        hiddenColumnKeys = uiState.hiddenBattingKeys,
                        sortKey = uiState.batterSortKey,
                        sortDesc = uiState.batterSortDesc,
                        onSortClick = onBatterSortClick,
                        onOpenCustomMetrics = {
                            customMetricsInitialTarget = CustomMetricTarget.BATTER
                            showCustomMetricsDialog = true
                        },
                        batterTrends = uiState.trendSnapshot.batterTrends,
                        showTrendBadges = uiState.showTrendBadges,
                        trendRecentGames = uiState.trendRecentGames,
                        onToggleTrendBadges = onToggleTrendBadges,
                        onSelectTrendWindow = onSelectTrendWindow,
                        onSelectPlayer = { selectedBatterDetail = it }
                    )
                    2 -> PitcherListTab(
                        pitchers = uiState.filteredPitchers,
                        totalPitcherCount = snapshot.pitchers.size,
                        teamGames = snapshot.filteredGameCount,
                        qualification = uiState.pitcherQualification,
                        qualifiedInningsFactor = uiState.qualifiedInningsFactor,
                        onQualificationChanged = onPitcherQualificationChanged,
                        onOpenCustomQualification = { showPitcherQualificationDialog = true },
                        customMetrics = uiState.customMetrics.filter { it.target == CustomMetricTarget.PITCHER },
                        hiddenColumnKeys = uiState.hiddenPitchingKeys,
                        baseInnings = uiState.filter.baseInnings,
                        sortKey = uiState.pitcherSortKey,
                        sortDesc = uiState.pitcherSortDesc,
                        onSortClick = onPitcherSortClick,
                        onOpenCustomMetrics = {
                            customMetricsInitialTarget = CustomMetricTarget.PITCHER
                            showCustomMetricsDialog = true
                        },
                        pitcherTrends = uiState.trendSnapshot.pitcherTrends,
                        showTrendBadges = uiState.showTrendBadges,
                        trendRecentGames = uiState.trendRecentGames,
                        onToggleTrendBadges = onToggleTrendBadges,
                        onSelectTrendWindow = onSelectTrendWindow,
                        onSelectPlayer = { selectedPitcherDetail = it }
                    )
                    3 -> StatsChartsTab(
                        snapshot = snapshot,
                        filteredBatters = uiState.filteredBatters,
                        batterQualificationLabel = uiState.batterQualification.activeLabel(
                            snapshot.filteredGameCount,
                            uiState.qualifiedPaFactor
                        ),
                        filteredPitchers = uiState.filteredPitchers,
                        pitcherQualificationLabel = uiState.pitcherQualification.activeLabel(
                            snapshot.filteredGameCount,
                            uiState.qualifiedInningsFactor
                        ),
                        filteredGames = filteredScoreGames,
                        filteredPitchRecords = filteredScoreRecords,
                        myTeamPlayers = uiState.myPlayers,
                        chartFilterKey = chartFilterKey
                    )
                    4 -> TeamGrowthQuestTab(
                        summary = uiState.teamGrowthSummary,
                        onSaveCustomQuestTargets = onSaveCustomQuestTargets
                    )
                }
            }
        }
    }

    if (showCustomPeriodDialog) {
        CustomPeriodDialog(
            initialStart = uiState.filter.customStartDate,
            initialEnd = uiState.filter.customEndDate,
            onDismiss = { showCustomPeriodDialog = false },
            onApply = { s, e ->
                onCustomDateApplied(s, e)
                showCustomPeriodDialog = false
            }
        )
    }

    if (showRecentGamesDialog) {
        RecentGamesLimitDialog(
            initialLimit = uiState.filter.recentGamesLimit,
            onApply = { limit ->
                onRecentGamesLimitSelected(limit)
                showRecentGamesDialog = false
            },
            onDismiss = { showRecentGamesDialog = false }
        )
    }

    if (showBatterQualificationDialog) {
        BatterQualificationDialog(
            initialFilter = uiState.batterQualification,
            teamGames = snapshot.filteredGameCount,
            qualifiedPaFactor = uiState.qualifiedPaFactor,
            onApply = { filter ->
                onBatterQualificationChanged(filter)
                showBatterQualificationDialog = false
            },
            onDismiss = { showBatterQualificationDialog = false }
        )
    }

    if (showPitcherQualificationDialog) {
        PitcherQualificationDialog(
            initialFilter = uiState.pitcherQualification,
            teamGames = snapshot.filteredGameCount,
            qualifiedInningsFactor = uiState.qualifiedInningsFactor,
            onApply = { filter ->
                onPitcherQualificationChanged(filter)
                showPitcherQualificationDialog = false
            },
            onDismiss = { showPitcherQualificationDialog = false }
        )
    }

    if (showSettingsDialog) {
        StatsSettingsDialog(
            filter = uiState.filter,
            defaultPeriod = uiState.defaultPeriod,
            activePeriodLabel = basePeriodLabel,
            customMetricCount = uiState.customMetrics.size,
            hiddenCount = uiState.hiddenSummaryKeys.size + uiState.hiddenBattingKeys.size + uiState.hiddenPitchingKeys.size,
            manualGameCount = uiState.manualGames.size,
            qualifiedPaFactor = uiState.qualifiedPaFactor,
            qualifiedInningsFactor = uiState.qualifiedInningsFactor,
            onQualificationFactorsChanged = onUpdateQualificationFactors,
            onGameTypeSelected = onGameTypeSelected,
            onBaseInningsSelected = onBaseInningsSelected,
            onEraRunBasisSelected = onEraRunBasisSelected,
            onSelectDefaultPeriod = { period ->
                if (period == StatsPeriodFilter.CUSTOM) {
                    onSaveDefaultPeriod(period, uiState.filter.customStartDate, uiState.filter.customEndDate)
                    AppToast.show("初期表示期間を「$basePeriodLabel」に変更しました")
                } else {
                    onSaveDefaultPeriod(period, "", "")
                    AppToast.show("初期表示期間を「${period.label}」に変更しました")
                }
            },
            onOpenDisplayCustomize = {
                showSettingsDialog = false
                showDisplayCustomizeDialog = true
            },
            onOpenCustomMetrics = {
                showSettingsDialog = false
                customMetricsInitialTarget = if (selectedTab == 2) CustomMetricTarget.PITCHER else CustomMetricTarget.BATTER
                showCustomMetricsDialog = true
            },
            onOpenManualGames = {
                showSettingsDialog = false
                showManualGamesDialog = true
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showManualGamesDialog) {
        ManualGamesManageDialog(
            manualGames = uiState.manualGames,
            myTeamDivisions = uiState.myTeamDivisions,
            onRequestSingleDelete = { manualGameToDelete = it },
            onBulkDelete = { ids ->
                onDeleteManualGames(ids)
                AppToast.show("${ids.size}件の成績データを削除しました")
            },
            onUpdateDivision = { ids, divisionId ->
                onUpdateManualGamesDivision(ids, divisionId)
                val divLabel = SeasonLogic.resolveDivisionName(divisionId, uiState.myTeamDivisions) ?: "全体・未設定"
                AppToast.show("${ids.size}件の部門を「$divLabel」に変更しました")
            },
            onEditGame = { game ->
                showManualGamesDialog = false
                uiScope.launch {
                    delay(180L)
                    onNavigateToManualEdit(game.id)
                }
            },
            onDismiss = { showManualGamesDialog = false }
        )
    }

    if (showDisplayCustomizeDialog) {
        StatsDisplayCustomizeDialog(
            hiddenSummaryKeys = uiState.hiddenSummaryKeys,
            hiddenBattingKeys = uiState.hiddenBattingKeys,
            hiddenPitchingKeys = uiState.hiddenPitchingKeys,
            onSave = { hSum, hBat, hPit ->
                onUpdateDisplaySettings(hSum, hBat, hPit)
                showDisplayCustomizeDialog = false
                AppToast.show("表示項目の設定を保存しました")
            },
            onDismiss = { showDisplayCustomizeDialog = false }
        )
    }

    if (showCustomMetricsDialog) {
        CustomMetricsManageDialog(
            metrics = uiState.customMetrics,
            initialTarget = customMetricsInitialTarget,
            onSaveMetric = onSaveCustomMetric,
            onDeleteMetric = onDeleteCustomMetric,
            onDismiss = { showCustomMetricsDialog = false }
        )
    }

    if (showExportDialog) {
        StatsExportDialog(
            periodLabel = activeExportConditionLabel,
            anonymizeNames = anonymizeExport,
            onAnonymizeChanged = { anonymizeExport = it },
            onShareImage = { imgKind ->
                showExportDialog = false
                previewImageKind = imgKind
            },
            onSaveCsv = { kind ->
                val csvText = StatsExporter.export(
                    kind = kind,
                    snapshot = snapshot,
                    periodLabel = activeExportConditionLabel,
                    anonymizeNames = anonymizeExport,
                    customMetrics = uiState.customMetrics,
                    qualifiedBatters = uiState.filteredBatters,
                    qualifiedPitchers = uiState.filteredPitchers
                )
                val tempPath = runCatching {
                    val dir = java.io.File(context.cacheDir, "shared/pending_csv").apply { mkdirs() }
                    val file = java.io.File(dir, "stats_${System.currentTimeMillis()}.csv")
                    file.writeText(csvText, Charsets.UTF_8)
                    file.absolutePath
                }.getOrNull()
                if (tempPath == null) {
                    AppToast.error("一時CSVファイルの作成に失敗しました")
                } else {
                    pendingCsvTempPath = tempPath
                    createCsvLauncher.safeLaunch("baseball_stats_${kind.fileSuffix}.csv", context)
                }
                showExportDialog = false
            },
            onShareText = { kind ->
                val text = StatsExporter.export(
                    kind = kind,
                    snapshot = snapshot,
                    periodLabel = activeExportConditionLabel,
                    anonymizeNames = anonymizeExport,
                    customMetrics = uiState.customMetrics,
                    qualifiedBatters = uiState.filteredBatters,
                    qualifiedPitchers = uiState.filteredPitchers
                )
                com.example.baseballscoresheet.ui.share.ShareFileHelper.sharePlainText(context, text, kind.label)
                showExportDialog = false
            },
            onCopyText = { kind ->
                val text = StatsExporter.export(
                    kind = kind,
                    snapshot = snapshot,
                    periodLabel = activeExportConditionLabel,
                    anonymizeNames = anonymizeExport,
                    customMetrics = uiState.customMetrics,
                    qualifiedBatters = uiState.filteredBatters,
                    qualifiedPitchers = uiState.filteredPitchers
                )
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText(kind.label, text))
                AppToast.show("${kind.label}をコピーしました")
                showExportDialog = false
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showGlossaryDialog) {
        val glossaryInitialTab = when (selectedTab) {
            1 -> 0 // 打撃
            2 -> 1 // 投球
            else -> 2 // チーム・共通
        }
        StatsGlossaryDialog(
            initialTab = glossaryInitialTab,
            onDismiss = { showGlossaryDialog = false }
        )
    }

    previewImageKind?.let { initialKind ->
        StatsImagePreviewDialog(
            initialKind = initialKind,
            snapshot = snapshot,
            periodLabel = activeExportConditionLabel,
            anonymizeNames = anonymizeExport,
            onAnonymizeChanged = { anonymizeExport = it },
            customMetrics = uiState.customMetrics,
            qualifiedBatters = uiState.filteredBatters,
            qualifiedPitchers = uiState.filteredPitchers,
            onDismiss = { previewImageKind = null }
        )
    }

    selectedOpponentDetail?.let { opponent ->
        OpponentRecordDetailDialog(
            opponent = opponent,
            onDismiss = { selectedOpponentDetail = null }
        )
    }

    selectedBatterDetail?.let { batter ->
        val profile = uiState.playerAbilityProfiles[batter.playerId]
        val myTeamId = uiState.snapshot.myTeam?.id
        val gameMap = remember(filteredScoreGames) { filteredScoreGames.associateBy { it.id } }
        val myAttackScoreRecords = remember(filteredScoreRecords, gameMap, myTeamId) {
            if (myTeamId == null) {
                filteredScoreRecords
            } else {
                filteredScoreRecords.filter { rec ->
                    val g = gameMap[rec.gameId] ?: return@filter false
                    if (rec.isTop) g.visitorTeamId == myTeamId else g.homeTeamId == myTeamId
                }
            }
        }
        BatterDetailDialog(
            batter = batter,
            customMetrics = uiState.customMetrics.filter { it.target == CustomMetricTarget.BATTER },
            trendSummary = uiState.trendSnapshot.batterTrends[batter.playerId],
            abilityProfile = profile,
            onOpenAbilityCard = if (profile != null) {
                {
                    selectedBatterDetail = null
                    selectedAbilityPlayerId = batter.playerId
                }
            } else {
                null
            },
            myAttackRecords = myAttackScoreRecords,
            players = uiState.myPlayers,
            filterKey = chartFilterKey,
            onDismiss = { selectedBatterDetail = null }
        )
    }

    selectedPitcherDetail?.let { pitcher ->
        val profile = uiState.playerAbilityProfiles[pitcher.playerId]
        PitcherDetailDialog(
            pitcher = pitcher,
            customMetrics = uiState.customMetrics.filter { it.target == CustomMetricTarget.PITCHER },
            trendSummary = uiState.trendSnapshot.pitcherTrends[pitcher.playerId],
            abilityProfile = profile,
            onOpenAbilityCard = if (profile != null) {
                {
                    selectedPitcherDetail = null
                    selectedAbilityPlayerId = pitcher.playerId
                }
            } else {
                null
            },
            onDismiss = { selectedPitcherDetail = null }
        )
    }

    selectedAbilityPlayerId?.let { playerId ->
        val profile = uiState.playerAbilityProfiles[playerId]
        if (profile != null) {
            val condition = com.example.baseballscoresheet.data.StatsTrendCalculator.resolvePositiveCondition(
                batterTrend = uiState.trendSnapshot.batterTrends[playerId],
                pitcherTrend = uiState.trendSnapshot.pitcherTrends[playerId]
            )
            val conditionLabel = if (condition != com.example.baseballscoresheet.data.PositiveConditionState.NORMAL) {
                "${condition.emoji} ${condition.label}".trim()
            } else {
                null
            }
            PlayerAbilitySheet(
                profile = profile,
                conditionLabel = conditionLabel,
                periodLabel = activeExportConditionLabel,
                teamName = snapshot.myTeam?.name.orEmpty(),
                pastRadarResolver = pastRadarResolverForPlayer?.let { resolver ->
                    { ghostPeriod -> resolver(profile.player.id, ghostPeriod) }
                },
                speedGunSummaries = speedGunSummaries,
                onDismiss = { selectedAbilityPlayerId = null }
            )
        }
    }

    manualGameToDelete?.let { target ->
        DeleteConfirmDialog(
            content = DeleteConfirmFormatter.forManualGame(
                date = target.date,
                memo = target.memo,
                sourceLabel = target.manualStats?.sourceLabel
            ),
            onConfirm = {
                onDeleteManualGame(target.id)
                manualGameToDelete = null
                AppToast.show("成績データを削除しました")
            },
            onDismiss = { manualGameToDelete = null }
        )
    }
}


@Preview(showBackground = true)
@Composable
private fun TeamStatsScreenPreview() {
    val myTeam = Team(1L, "ベボマネ少年団", "ベボ", isMyTeam = true)
    val sampleBatter = BatterStats(
        playerId = 1L,
        playerName = "山田 太郎",
        uniformNumber = 10,
        games = 12,
        pa = 36,
        ab = 28,
        hits = 11,
        singles = 8,
        doubles = 2,
        homeRuns = 1,
        walks = 7,
        hbp = 1,
        strikeouts = 4,
        runs = 10,
        rbi = 8,
        stolenBases = 9
    )
    val samplePitcher = PitcherStats(
        playerId = 1L,
        playerName = "山田 太郎",
        uniformNumber = 10,
        games = 6,
        outsRecorded = 45,
        pitchCount = 240,
        hitsAllowed = 10,
        runsAllowed = 8,
        earnedRuns = 6,
        strikeouts = 21,
        walks = 7,
        hbp = 2
    )
    BaseballScoreSheetTheme {
        TeamStatsScreenContent(
            uiState = TeamStatsUiState(
                isLoading = false,
                snapshot = TeamStatsSnapshot(
                    myTeam = myTeam,
                    filteredGameCount = 12,
                    record = TeamRecordSummary(
                        games = 12,
                        wins = 8,
                        losses = 3,
                        draws = 1,
                        runsScored = 64,
                        runsAllowed = 41,
                        recentGames = listOf(
                            GameResultBrief(1L, "2026-05-10", "東小ベアーズ", 6, 3, GameOutcome.WIN, false)
                        )
                    ),
                    teamBatting = sampleBatter.copy(playerId = -1L, playerName = myTeam.name),
                    teamPitching = samplePitcher.copy(playerId = -1L, playerName = myTeam.name),
                    batters = listOf(sampleBatter),
                    pitchers = listOf(samplePitcher)
                ),
                filteredBatters = listOf(sampleBatter),
                filteredPitchers = listOf(samplePitcher),
                myPlayers = listOf(Player(1L, 1L, "山田 太郎", "やまだ", 10, "右投右打"))
            ),
            onPeriodSelected = {},
            onCustomDateApplied = { _, _ -> },
            onTournamentSelected = {},
            onGameTypeSelected = {},
            onBaseInningsSelected = {},
            onEraRunBasisSelected = {},
            onSaveDefaultPeriod = { _, _, _ -> },
            onUpdateDisplaySettings = { _, _, _ -> },
            onBatterSortClick = {},
            onPitcherSortClick = {},
            onDeleteManualGame = {},
            onSaveCustomMetric = { _, _, _, _, _, _ -> },
            onDeleteCustomMetric = {},
            onNavigateToManualEntry = {},
            onNavigateToImport = {},
            onBack = {}
        )
    }
}
