package com.example.baseballscoresheet.ui.attendance

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Add
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.*
import com.example.baseballscoresheet.util.InputSizeLimitExceededException
import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AttendanceListScreen(
    repository: DataRepository,
    onNavigateToEdit: (recordId: Long, teamId: Long, isCopy: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val players by repository.players.collectAsState()
    val coaches by repository.coaches.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()
    val seasonPlayers by repository.seasonPlayers.collectAsState()
    val seasonCoaches by repository.seasonCoaches.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allRecords by repository.attendanceRecords.collectAsState()
    val allImportAliases by repository.attendanceImportAliases.collectAsState()

    val myTeam = remember(teams) { teams.find { it.isMyTeam } ?: teams.firstOrNull() }
    val activeTeamId = myTeam?.id ?: 1L
    val teamImportAliases = remember(allImportAliases, activeTeamId) {
        allImportAliases.filter { it.teamId == activeTeamId }
    }

    val mySeasons = remember(teamSeasons, activeTeamId) {
        teamSeasons.filter { it.teamId == activeTeamId }.sortedForFilter()
    }
    val currentSeasonId = remember(mySeasons) {
        mySeasons.find { it.isCurrent }?.id ?: mySeasons.firstOrNull()?.id
    }
    var selectedSeasonId by rememberSaveable { mutableStateOf(currentSeasonId) }
    var seasonFilterInitialized by rememberSaveable { mutableStateOf(currentSeasonId != null) }
    LaunchedEffect(currentSeasonId) {
        if (!seasonFilterInitialized && currentSeasonId != null) {
            selectedSeasonId = currentSeasonId
            seasonFilterInitialized = true
        }
    }

    val teamDivisions = remember(allDivisions, activeTeamId) {
        allDivisions
            .filter { it.teamId == activeTeamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }

    val selectedSeason = remember(mySeasons, selectedSeasonId) {
        mySeasons.firstOrNull { it.id == selectedSeasonId }
    }

    val filteredRecords = remember(
        allRecords, activeTeamId, selectedSeasonId, currentSeasonId, selectedSeason, selectedDivisionId
    ) {
        val teamRecords = allRecords.filter { it.teamId == activeTeamId }
        val bySeason = teamRecords.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeasonId,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
        SeasonLogic.filterAttendanceRecordsByDivision(bySeason, selectedDivisionId)
            .sortedWith(
                compareByDescending<AttendanceRecord> { it.date }
                    .thenByDescending { it.updatedAt }
                    .thenByDescending { it.id }
            )
    }

    val chartRecords = remember(
        allRecords, activeTeamId, selectedSeasonId, currentSeasonId, selectedSeason, selectedDivisionId
    ) {
        val teamRecords = allRecords.filter { it.teamId == activeTeamId }
        val bySeason = teamRecords.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeasonId,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
        SeasonLogic.filterAttendanceRecordsByDivision(
            records = bySeason,
            divisionId = selectedDivisionId,
            includeTeamWide = true
        ).sortedWith(
            compareByDescending<AttendanceRecord> { it.date }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )
    }

    val activeSeasonId = selectedSeasonId ?: currentSeasonId
    val seasonRecords = remember(allRecords, activeTeamId, selectedSeasonId, currentSeasonId, selectedSeason) {
        allRecords.filter { it.teamId == activeTeamId }.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeasonId,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
    }

    val eligiblePlayersForActiveSeason = remember(players, seasonPlayers, activeTeamId, activeSeasonId) {
        AttendanceLogic.resolveEligiblePlayers(
            players = players,
            seasonPlayers = seasonPlayers,
            teamId = activeTeamId,
            seasonId = activeSeasonId,
            divisionIds = emptyList()
        )
    }
    val eligibleCoachesForActiveSeason = remember(coaches, seasonCoaches, activeTeamId, activeSeasonId) {
        AttendanceLogic.resolveEligibleCoaches(
            coaches = coaches,
            seasonCoaches = seasonCoaches,
            teamId = activeTeamId,
            seasonId = activeSeasonId
        )
    }

    var recordToDelete by remember { mutableStateOf<AttendanceRecord?>(null) }
    var pendingCsvBytes by remember { mutableStateOf<ByteArray?>(null) }
    var forceTransposed by remember { mutableStateOf<Boolean?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val parseResult = remember(
        pendingCsvBytes,
        forceTransposed,
        eligiblePlayersForActiveSeason,
        eligibleCoachesForActiveSeason,
        seasonRecords,
        teamImportAliases,
        mySeasons,
        activeSeasonId
    ) {
        val bytes = pendingCsvBytes ?: return@remember null
        val targetSeasonYear = mySeasons.find { it.id == activeSeasonId }?.fiscalYear
            ?: Calendar.getInstance().get(Calendar.YEAR)
        ChouseisanCsvImporter.parseCsv(
            bytes = bytes,
            defaultYear = targetSeasonYear,
            eligiblePlayers = eligiblePlayersForActiveSeason,
            eligibleCoaches = eligibleCoachesForActiveSeason,
            existingRecords = seasonRecords,
            savedAliases = teamImportAliases,
            forceTransposed = forceTransposed
        )
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        SecurityUtils.readBytesWithLimit(stream, ChouseisanCsvImporter.MAX_CSV_BYTES)
                    }
                }
                if (bytes == null || bytes.isEmpty()) {
                    Toast.makeText(context, "CSVファイルを読み込めませんでした", Toast.LENGTH_SHORT).show()
                } else {
                    forceTransposed = null
                    pendingCsvBytes = bytes
                }
            } catch (_: InputSizeLimitExceededException) {
                Toast.makeText(context, "ファイルサイズが上限（5MB）を超えています", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "CSVファイルの読み込みに失敗しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AttendanceListContent(
        records = filteredRecords,
        chartRecords = chartRecords,
        seasons = mySeasons,
        selectedSeasonId = selectedSeasonId,
        onSeasonSelected = { selectedSeasonId = it },
        divisions = teamDivisions,
        selectedDivisionId = selectedDivisionId,
        onDivisionSelected = { selectedDivisionId = it },
        selectedTab = selectedTab,
        onTabSelected = { selectedTab = it },
        players = players,
        coaches = coaches,
        seasonPlayers = seasonPlayers,
        seasonCoaches = seasonCoaches,
        fallbackSeasonId = activeSeasonId,
        summaryResolver = { record ->
            val eligiblePlayers = AttendanceLogic.resolveEligiblePlayers(
                players = players,
                seasonPlayers = seasonPlayers,
                teamId = record.teamId,
                seasonId = record.seasonId ?: currentSeasonId,
                divisionIds = record.divisionIds
            )
            val eligibleCoaches = AttendanceLogic.resolveEligibleCoaches(
                coaches = coaches,
                seasonCoaches = seasonCoaches,
                teamId = record.teamId,
                seasonId = record.seasonId ?: currentSeasonId
            )
            AttendanceLogic.summarizePlayers(record, eligiblePlayers) to
                AttendanceLogic.summarizeCoaches(record, eligibleCoaches)
        },
        onOpenCsvImport = {
            csvImportLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel"))
        },
        onAddNew = { onNavigateToEdit(0L, activeTeamId, false) },
        onEdit = { record -> onNavigateToEdit(record.id, record.teamId, false) },
        onDuplicate = { record -> onNavigateToEdit(record.id, record.teamId, true) },
        onRequestDelete = { record -> recordToDelete = record },
        onBack = onBack,
        modifier = modifier
    )

    if (parseResult != null) {
        ChouseisanImportDialog(
            parseResult = parseResult,
            players = eligiblePlayersForActiveSeason,
            coaches = eligibleCoachesForActiveSeason,
            seasons = mySeasons,
            initialSeasonId = activeSeasonId,
            divisions = teamDivisions,
            initialDivisionId = selectedDivisionId,
            onToggleOrientation = {
                forceTransposed = !parseResult.isTransposed
            },
            onConfirmImport = { selectedIndices, memberMappings, importSeasonId, importDivisionIds ->
                val importSeason = mySeasons.firstOrNull { it.id == importSeasonId }
                val targetRecords = allRecords.filter { it.teamId == activeTeamId }.filterBySeason(
                    selectedSeasonId = importSeasonId,
                    currentSeasonId = currentSeasonId,
                    selectedSeason = importSeason,
                    dateSelector = { it.date },
                    seasonIdSelector = { it.seasonId }
                )
                val recordsToSave = ChouseisanCsvImporter.buildRecordsToSave(
                    parseResult = parseResult,
                    selectedEventIndices = selectedIndices,
                    memberMappings = memberMappings,
                    teamId = activeTeamId,
                    seasonId = importSeasonId,
                    divisionIds = importDivisionIds,
                    existingRecords = targetRecords
                )
                val aliasesToSave = ChouseisanCsvImporter.buildAliasesToSave(
                    parseResult = parseResult,
                    memberMappings = memberMappings,
                    teamId = activeTeamId
                )
                pendingCsvBytes = null
                forceTransposed = null
                if (recordsToSave.isNotEmpty()) {
                    scope.launch {
                        try {
                            recordsToSave.forEach { rec ->
                                repository.insertAttendanceRecord(rec)
                            }
                            if (aliasesToSave.isNotEmpty()) {
                                repository.upsertAttendanceImportAliases(aliasesToSave)
                            }
                            Toast.makeText(
                                context,
                                "${recordsToSave.size}件の出欠を取り込みました",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (_: Exception) {
                            Toast.makeText(context, "出欠の保存に失敗しました", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = {
                pendingCsvBytes = null
                forceTransposed = null
            }
        )
    }

    recordToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text("出欠レコードを削除") },
            text = {
                val label = target.title.ifBlank { target.date }
                Text("「$label」（${target.date}）を削除しますか？\nこの操作は取り消せません。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.deleteAttendanceRecord(target.id)
                            Toast.makeText(context, "出欠レコードを削除しました", Toast.LENGTH_SHORT).show()
                        }
                        recordToDelete = null
                    }
                ) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AttendanceListContent(
    records: List<AttendanceRecord>,
    chartRecords: List<AttendanceRecord> = records,
    seasons: List<TeamSeason>,
    selectedSeasonId: Long?,
    onSeasonSelected: (Long?) -> Unit,
    divisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    onDivisionSelected: (Long?) -> Unit,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    players: List<Player>,
    coaches: List<Coach>,
    seasonPlayers: List<SeasonPlayer>,
    seasonCoaches: List<SeasonCoach>,
    fallbackSeasonId: Long?,
    summaryResolver: (AttendanceRecord) -> Pair<AttendanceLogic.AttendanceSummary, AttendanceLogic.AttendanceSummary>,
    onOpenCsvImport: () -> Unit,
    onAddNew: () -> Unit,
    onEdit: (AttendanceRecord) -> Unit,
    onDuplicate: (AttendanceRecord) -> Unit,
    onRequestDelete: (AttendanceRecord) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val groupedRecords = remember(records) {
        records.groupByYearMonthDesc { it.date }
    }
    var showChartsShareDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != 1) {
            showChartsShareDialog = false
        }
    }
    val expandedMonths = remember {
        mutableStateMapOf<String, Boolean>().apply {
            groupedRecords.firstOrNull()?.key?.let { put(it, true) }
        }
    }
    LaunchedEffect(groupedRecords, selectedSeasonId) {
        val latestKey = groupedRecords.firstOrNull()?.key
        if (latestKey != null && groupedRecords.none { expandedMonths[it.key] == true }) {
            expandedMonths[latestKey] = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "出欠管理",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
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
                    if (selectedTab == 1 && chartRecords.isNotEmpty()) {
                        IconButton(onClick = { showChartsShareDialog = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "出欠グラフを共有"
                            )
                        }
                    }
                    IconButton(onClick = onOpenCsvImport) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = "CSVインポート"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = onAddNew,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null
                        )
                    },
                    text = { Text("出欠を作成") }
                )
            }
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
            SeasonFilterBar(
                seasons = seasons,
                selectedSeasonId = selectedSeasonId,
                onSeasonSelected = onSeasonSelected
            )
            DivisionFilterBar(
                divisions = divisions,
                selectedDivisionId = selectedDivisionId,
                onDivisionSelected = onDivisionSelected
            )

            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { onTabSelected(0) },
                    text = { Text("一覧", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { onTabSelected(1) },
                    text = { Text("グラフ", maxLines = 1) }
                )
            }

            if (selectedTab == 1) {
                AttendanceChartsTab(
                    records = chartRecords,
                    players = players,
                    coaches = coaches,
                    seasonPlayers = seasonPlayers,
                    seasonCoaches = seasonCoaches,
                    fallbackSeasonId = fallbackSeasonId,
                    selectedDivisionId = selectedDivisionId,
                    showShareDialog = showChartsShareDialog,
                    onDismissShareDialog = { showChartsShareDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else if (records.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        title = "出欠レコードがありません",
                        description = "練習や試合ごとの出欠を登録すると、練習メニューやスタメン検討から1タップで参照できます。"
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        top = AppSpacing.sm,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    groupedRecords.forEach { section ->
                        val isExpanded = expandedMonths[section.key] == true
                        item(key = "header_${section.key}", contentType = "month_header") {
                            YearMonthSectionHeader(
                                label = section.label,
                                count = section.items.size,
                                expanded = isExpanded,
                                onToggle = { expandedMonths[section.key] = !isExpanded }
                            )
                        }
                        if (isExpanded) {
                            items(section.items, key = { it.id }, contentType = { "attendance_card" }) { record ->
                                val (playerSummary, coachSummary) = summaryResolver(record)
                                val divisionNames = SeasonLogic.resolveDivisionNames(
                                    divisionIds = record.divisionIds,
                                    divisions = divisions,
                                    useShortName = true
                                )
                                AttendanceRecordCard(
                                    record = record,
                                    playerSummary = playerSummary,
                                    coachSummary = coachSummary,
                                    divisionNames = divisionNames,
                                    onClick = { onEdit(record) },
                                    onDuplicate = { onDuplicate(record) },
                                    onDelete = { onRequestDelete(record) }
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceRecordCard(
    record: AttendanceRecord,
    playerSummary: AttendanceLogic.AttendanceSummary,
    coachSummary: AttendanceLogic.AttendanceSummary,
    divisionNames: List<String>,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    FlatSectionCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = record.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = record.title.ifBlank { "無題のイベント" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "複製",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "削除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                divisionNames.forEach { name ->
                    DivisionTagBadge(label = name)
                }
                NeutralTag(
                    text = "参加 ${playerSummary.presentCount}",
                    dotColor = MaterialTheme.colorScheme.primary
                )
                NeutralTag(
                    text = "欠席 ${playerSummary.absentCount}",
                    dotColor = MaterialTheme.colorScheme.error
                )
                NeutralTag(
                    text = "未定 ${playerSummary.undecidedCount}",
                    dotColor = MaterialTheme.colorScheme.outline
                )
                if (coachSummary.totalCount > 0) {
                    NeutralTag(
                        text = "指導者 ${coachSummary.presentCount}名"
                    )
                }
                if (record.guestPlayerNames.isNotEmpty()) {
                    NeutralTag(
                        text = "体験 ${record.guestPlayerNames.size}名"
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AttendanceListContentPreview() {
    BaseballScoreSheetTheme {
        val sampleRecords = listOf(
            AttendanceRecord(
                id = 1L,
                teamId = 1L,
                date = "2026-05-10",
                title = "午前練習",
                playerStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.PRESENT,
                    3L to AttendanceStatus.ABSENT,
                    4L to AttendanceStatus.UNDECIDED
                ),
                coachStatuses = mapOf(1L to AttendanceStatus.PRESENT),
                guestPlayerNames = listOf("体験 太郎")
            ),
            AttendanceRecord(
                id = 2L,
                teamId = 1L,
                date = "2026-05-10",
                title = "市民大会 1回戦",
                divisionIds = listOf(10L),
                playerStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.ABSENT
                )
            )
        )
        AttendanceListContent(
            records = sampleRecords,
            seasons = listOf(TeamSeason(1L, 1L, "2026年度", 2026, isCurrent = true)),
            selectedSeasonId = 1L,
            onSeasonSelected = {},
            divisions = listOf(TeamDivision(10L, 1L, "Aチーム", "A")),
            selectedDivisionId = null,
            onDivisionSelected = {},
            selectedTab = 0,
            onTabSelected = {},
            players = emptyList(),
            coaches = emptyList(),
            seasonPlayers = emptyList(),
            seasonCoaches = emptyList(),
            fallbackSeasonId = 1L,
            summaryResolver = { rec ->
                AttendanceLogic.summarizePlayers(rec) to AttendanceLogic.summarizeCoaches(rec)
            },
            onOpenCsvImport = {},
            onAddNew = {},
            onEdit = {},
            onDuplicate = {},
            onRequestDelete = {},
            onBack = {}
        )
    }
}
