package com.example.baseballscoresheet.ui.dispatch

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.attendance.AttendancePickerDialog
import com.example.baseballscoresheet.ui.components.*
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DispatchPlanEditScreen(
    repository: DataRepository,
    planId: Long,
    teamId: Long,
    isCopy: Boolean,
    onNavigateToVehicleManager: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val allCoaches by repository.coaches.collectAsState()
    val allSeasons by repository.teamSeasons.collectAsState()
    val allSeasonPlayers by repository.seasonPlayers.collectAsState()
    val allSeasonCoaches by repository.seasonCoaches.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allVehicles by repository.vehicles.collectAsState()
    val allSeasonVehicles by repository.seasonVehicles.collectAsState()
    val allPlans by repository.dispatchPlans.collectAsState()
    val allAttendanceRecords by repository.attendanceRecords.collectAsState()
    val allGames by repository.games.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    val locationSuggestions = remember(appSettings.savedLocations, allPlans, allGames) {
        (appSettings.savedLocations.map { it.trim() } +
            allPlans.map { it.destination.trim() } +
            allGames.map { it.location.trim() })
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val myTeam = remember(teams, teamId) {
        teams.find { it.id == teamId } ?: teams.find { it.isMyTeam } ?: teams.firstOrNull()
    }
    val activeTeamId = myTeam?.id ?: 1L

    val teamSeasons = remember(allSeasons, activeTeamId) {
        allSeasons.filter { it.teamId == activeTeamId }.sortedForFilter()
    }
    val defaultSeasonId = remember(teamSeasons) {
        teamSeasons.find { it.isCurrent }?.id ?: teamSeasons.firstOrNull()?.id
    }
    val teamDivisions = remember(allDivisions, activeTeamId) {
        allDivisions
            .filter { it.teamId == activeTeamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    val teamAttendanceRecords = remember(allAttendanceRecords, activeTeamId) {
        allAttendanceRecords.filter { it.teamId == activeTeamId }
    }

    val existingPlan = remember(allPlans, planId) {
        if (planId == 0L) null else allPlans.find { it.id == planId }
    }

    val viewModel: DispatchPlanEditViewModel = viewModel(
        key = "dispatch_edit_${planId}_$isCopy",
        factory = DispatchPlanEditViewModel.provideFactory(
            repository = repository,
            planId = planId,
            isCopy = isCopy
        )
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(existingPlan, defaultSeasonId) {
        viewModel.syncFromExistingPlanIfNeeded(existingPlan, defaultSeasonId)
    }

    val date = uiState.date
    val title = uiState.title
    val selectedSeasonId = uiState.selectedSeasonId
    val selectedDivisionId = uiState.selectedDivisionId
    val destination = uiState.destination
    val meetingTime = uiState.meetingTime
    val meetingPlace = uiState.meetingPlace
    val note = uiState.note
    val assignments = uiState.assignments
    val selfArrivalPlayerIds = uiState.selfArrivalPlayerIds
    val selfArrivalCoachIds = uiState.selfArrivalCoachIds
    val participatingPlayerIds = uiState.participatingPlayerIds
    val participatingCoachIds = uiState.participatingCoachIds
    val priorityVehicleIds = uiState.priorityVehicleIds

    val eligiblePlayers = remember(
        allPlayers, allSeasonPlayers, activeTeamId, selectedSeasonId, selectedDivisionId
    ) {
        AttendanceLogic.resolveEligiblePlayers(
            players = allPlayers,
            seasonPlayers = allSeasonPlayers,
            teamId = activeTeamId,
            seasonId = selectedSeasonId,
            divisionIds = selectedDivisionId?.let { listOf(it) } ?: emptyList()
        )
    }
    val playersById = remember(allPlayers, allSeasonPlayers, activeTeamId, selectedSeasonId) {
        val spMap = if (selectedSeasonId != null) {
            allSeasonPlayers.filter { it.seasonId == selectedSeasonId }.associateBy { it.playerId }
        } else {
            emptyMap()
        }
        allPlayers
            .filter { it.teamId == activeTeamId && !it.isTemporary }
            .associate { p -> p.id to p.withSeason(spMap[p.id]) }
    }
    val eligibleCoaches = remember(allCoaches, allSeasonCoaches, activeTeamId, selectedSeasonId) {
        AttendanceLogic.resolveEligibleCoaches(
            coaches = allCoaches,
            seasonCoaches = allSeasonCoaches,
            teamId = activeTeamId,
            seasonId = selectedSeasonId
        )
    }
    val coachesById = remember(allCoaches, allSeasonCoaches, activeTeamId, selectedSeasonId) {
        val scMap = if (selectedSeasonId != null) {
            allSeasonCoaches.filter { it.seasonId == selectedSeasonId }.associateBy { it.coachId }
        } else {
            emptyMap()
        }
        allCoaches
            .filter { it.teamId == activeTeamId }
            .associate { c -> c.id to c.withSeason(scMap[c.id]) }
    }
    val eligibleVehicles = remember(
        allVehicles, allSeasonVehicles, activeTeamId, selectedSeasonId, selectedDivisionId
    ) {
        DispatchLogic.resolveEligibleVehicles(
            vehicles = allVehicles,
            seasonVehicles = allSeasonVehicles,
            teamId = activeTeamId,
            seasonId = selectedSeasonId,
            divisionId = selectedDivisionId
        )
    }
    val vehiclesById = remember(eligibleVehicles, allVehicles, activeTeamId) {
        val base = allVehicles.filter { it.teamId == activeTeamId }.associateBy { it.id }.toMutableMap()
        eligibleVehicles.forEach { base[it.id] = it }
        base
    }

    val effectiveParticipatingIds: List<Long> = remember(
        participatingPlayerIds, eligiblePlayers, assignments, selfArrivalPlayerIds
    ) {
        val explicit = participatingPlayerIds
        val base = if (explicit != null) {
            eligiblePlayers.map { it.id }.filter { it in explicit }
        } else {
            eligiblePlayers.map { it.id }
        }
        val placed = assignments.flatMap { it.playerIds } + selfArrivalPlayerIds
        (base + placed).distinct()
    }
    val effectiveParticipatingCoachIds: List<Long> = remember(
        participatingCoachIds, eligibleCoaches, assignments, selfArrivalCoachIds
    ) {
        val explicit = participatingCoachIds
        val base = if (explicit != null) {
            eligibleCoaches.map { it.id }.filter { it in explicit }
        } else {
            eligibleCoaches.map { it.id }
        }
        val placed = assignments.flatMap { it.coachIds } + selfArrivalCoachIds
        (base + placed).distinct()
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showAttendancePicker by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showAddVehicleDialog by remember { mutableStateOf(false) }
    var showAddTempVehicleDialog by remember { mutableStateOf(false) }
    var showParticipantsDialog by remember { mutableStateOf(false) }
    var isBasicExpanded by remember(planId, isCopy) { mutableStateOf(planId == 0L || isCopy) }

    if (showDatePicker) {
        CalendarDatePickerDialog(
            initialDate = date,
            onDateSelected = { viewModel.updateDate(it) },
            onDismiss = { showDatePicker = false }
        )
    }

    fun openTimePicker() {
        val parts = meetingTime.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 7
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 30
        TimePickerDialog(
            context,
            { _, h, m -> viewModel.updateMeetingTime(String.format(Locale.US, "%02d:%02d", h, m)) },
            hour,
            minute,
            true
        ).show()
    }

    val hasUnsavedChanges = remember(uiState) { viewModel.hasUnsavedChanges(uiState) }
    val handleBack: () -> Unit = {
        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
    }
    BackHandler(enabled = hasUnsavedChanges) {
        showDiscardDialog = true
    }

    var isSaving by remember { mutableStateOf(false) }

    fun saveAndExit() {
        if (isSaving) return
        isSaving = true
        scope.launch {
            try {
                viewModel.savePlan(activeTeamId)
                Toast.makeText(context, "配車計画を保存しました", Toast.LENGTH_SHORT).show()
                onBack()
            } finally {
                isSaving = false
            }
        }
    }

    val assignedPlayerIdSet = remember(assignments) {
        assignments.flatMap { it.playerIds }.toSet()
    }
    val unassignedPlayerIds = remember(effectiveParticipatingIds, assignedPlayerIdSet, selfArrivalPlayerIds) {
        val selfSet = selfArrivalPlayerIds.toSet()
        effectiveParticipatingIds.filter { it !in assignedPlayerIdSet && it !in selfSet }
    }
    val assignedCoachIdSet = remember(assignments) {
        assignments.flatMap { it.coachIds }.toSet()
    }

    var guestAddCarIndex by remember { mutableStateOf<Int?>(null) }
    var driverEditCarIndex by remember { mutableStateOf<Int?>(null) }

    // 2タブ切替（0: 基本・車両, 1: 乗車割当）
    var activeTabIndex by rememberSaveable(planId) { mutableIntStateOf(0) }
    // 乗車割当タブでフォーカス中の対象（0..assignments.lastIndex = 各車, -1 = 自力枠）
    var selectedTargetIndex by rememberSaveable(planId) { mutableIntStateOf(0) }
    // 「他車（または自力）に割当済みを隠す」トグル（既定ON）
    var hideOtherAssigned by rememberSaveable(planId) { mutableStateOf(true) }

    LaunchedEffect(assignments.size) {
        if (selectedTargetIndex >= assignments.size) {
            selectedTargetIndex = if (assignments.isNotEmpty()) assignments.lastIndex else -1
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (planId == 0L || isCopy) "配車を作成" else "配車を編集",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    IconButton(onClick = { showShareDialog = true }) {
                        Icon(Icons.Outlined.Share, contentDescription = "配車表を共有")
                    }
                    TextButton(onClick = ::saveAndExit, enabled = !isSaving) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            PrimaryTabRow(selectedTabIndex = activeTabIndex) {
                Tab(
                    selected = activeTabIndex == 0,
                    onClick = { activeTabIndex = 0 },
                    text = {
                        Text(
                            text = "基本・車両 (${assignments.size}台)",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                )
                Tab(
                    selected = activeTabIndex == 1,
                    onClick = {
                        activeTabIndex = 1
                        if (selectedTargetIndex < 0 && assignments.isNotEmpty()) {
                            selectedTargetIndex = 0
                        }
                    },
                    text = {
                        val suffix = if (unassignedPlayerIds.isNotEmpty()) " (未${unassignedPlayerIds.size})" else " (完了)"
                        Text(
                            text = "乗車割当$suffix",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                )
            }

            if (activeTabIndex == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
            // ── 1. 基本情報カード（新規時は展開、既存編集時はコンパクトサマリーに折りたたみ） ──
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isBasicExpanded = !isBasicExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "基本情報（日程・行き先・集合）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isBasicExpanded) {
                                val headLine = buildString {
                                    append(date)
                                    if (title.isNotBlank()) append(" ・ ${title.trim()}")
                                }
                                Text(
                                    text = headLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subParts = listOfNotNull(
                                    destination.takeIf { it.isNotBlank() }?.let { "行き先: $it" },
                                    listOf(meetingTime, meetingPlace)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" ")
                                        .takeIf { it.isNotBlank() }
                                        ?.let { "集合: $it" }
                                )
                                if (subParts.isNotEmpty()) {
                                    Text(
                                        text = subParts.joinToString(" ・ "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = if (isBasicExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (isBasicExpanded) "基本情報を閉じる" else "基本情報を開く",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isBasicExpanded) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    Text("日付", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(date, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = title,
                                onValueChange = viewModel::updateTitle,
                                label = { Text("イベント名") },
                                placeholder = { Text("例: 市民大会 1回戦") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.4f)
                            )
                        }

                        com.example.baseballscoresheet.ui.components.LocationNameField(
                            value = destination,
                            onValueChange = viewModel::updateDestination,
                            suggestions = locationSuggestions,
                            label = "行き先・球場",
                            placeholder = "例: 中央小学校、市民球場"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = ::openTimePicker,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    Text("集合時間", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = meetingTime.ifBlank { "未設定" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = meetingPlace,
                                onValueChange = viewModel::updateMeetingPlace,
                                label = { Text("集合場所") },
                                placeholder = { Text("例: 小学校正門") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.5f)
                            )
                        }

                        OutlinedTextField(
                            value = note,
                            onValueChange = viewModel::updateNote,
                            label = { Text("連絡メモ（任意）") },
                            placeholder = { Text("例: 駐車券あり・ユニフォーム集合") },
                            shape = RoundedCornerShape(12.dp),
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (teamSeasons.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text("対象年度", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    teamSeasons.forEach { season ->
                                        FilterChip(
                                            selected = selectedSeasonId == season.id,
                                            onClick = { viewModel.updateSelectedSeasonId(season.id) },
                                            label = {
                                                Text(
                                                    text = if (season.isCurrent) "${season.name}（今年度）" else season.name,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (teamDivisions.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text("対象部門", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                DivisionSingleSelectRow(
                                    divisions = teamDivisions,
                                    selectedDivisionId = selectedDivisionId,
                                    onSelect = viewModel::updateSelectedDivisionId,
                                    noneLabel = "チーム全体"
                                )
                            }
                        }
                    }
                }
            }

            // ── 2. 出欠連動・当日参加選手バー ──
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "当日参加選手（${effectiveParticipatingIds.size}名）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showParticipantsDialog = true }) {
                            Text("参加選手を調整")
                        }
                    }
                    OutlinedButton(
                        onClick = { showAttendancePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.FactCheck,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("出欠から取り込む")
                    }
                    if (priorityVehicleIds.isNotEmpty()) {
                        Text(
                            text = "出欠の出席コーチに紐づく車両 ${priorityVehicleIds.size}台を「車両を追加」で優先表示します",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // ── 3. 配車する車セクション ──
            SectionLabel(
                title = "配車車両（${assignments.size}台）",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        OutlinedButton(
                            onClick = { showAddVehicleDialog = true },
                            contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                            modifier = Modifier.heightIn(min = 34.dp)
                        ) {
                            Icon(Icons.Outlined.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text("車両を追加", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { showAddTempVehicleDialog = true },
                            contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                            modifier = Modifier.heightIn(min = 34.dp)
                        ) {
                            Text("+ 臨時車", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }
                }
            )

            if (assignments.isEmpty()) {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = "配車する車がまだ選択されていません。「車両を追加」から選ぶと、その車の子どもが自動配置されます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (eligibleVehicles.isEmpty()) {
                            TextButton(onClick = onNavigateToVehicleManager) {
                                Text("車両マスタを登録する")
                            }
                        }
                    }
                }
            } else {
                assignments.forEachIndexed { carIndex, assignment ->
                    val vehicle = assignment.vehicleId?.let { vehiclesById[it] }
                    val capacity = DispatchLogic.effectiveCapacity(assignment, vehicle)
                    val riderCount = DispatchLogic.currentRiderCount(assignment)
                    val isOver = riderCount > capacity
                    val canLuggage = vehicle?.canCarryLuggage ?: true
                    val driverCandidates = vehicle?.let {
                        DispatchLogic.resolveDriverCandidateNames(it, coachesById)
                    }.orEmpty()

                    FlatSectionCard(
                        borderColor = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            // ヘッダー行
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${carIndex + 1}. ${assignment.vehicleName.ifBlank { "配車${carIndex + 1}" }}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    NeutralTag(
                                        text = "乗車 $riderCount / 目安 $capacity",
                                        dotColor = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.removeAssignment(carIndex) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "この車を外す",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // 運転手行
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { driverEditCarIndex = carIndex },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "運転手: ${assignment.driverName.ifBlank { "未設定（タップで入力）" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (assignment.driverName.isBlank()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "運転手を編集",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (driverCandidates.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    driverCandidates.forEach { candName ->
                                        FilterChip(
                                            selected = assignment.driverName == candName,
                                            onClick = {
                                                viewModel.updateAssignment(carIndex) { it.copy(driverName = candName) }
                                            },
                                            label = { Text(candName, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.height(28.dp)
                                        )
                                    }
                                }
                            }

                            // 荷物スイッチ＋駐車区分（2段構成でチップ折り返しを防止）
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                if (canLuggage) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        Text("荷物あり", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = assignment.hasLuggage,
                                            onCheckedChange = { checked ->
                                                viewModel.updateAssignment(carIndex) { it.copy(hasLuggage = checked) }
                                            }
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "荷物不可",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    ParkingType.entries.forEach { pType ->
                                        FilterChip(
                                            selected = assignment.parkingType == pType,
                                            onClick = {
                                                viewModel.updateAssignment(carIndex) { it.copy(parkingType = pType) }
                                            },
                                            label = {
                                                Text(
                                                    text = pType.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            modifier = Modifier.height(28.dp)
                                        )
                                    }
                                }
                            }

                            if (assignment.parkingType != ParkingType.NONE) {
                                OutlinedTextField(
                                    value = assignment.parkingMemo,
                                    onValueChange = { memo ->
                                        viewModel.updateAssignment(carIndex) { it.copy(parkingMemo = memo) }
                                    },
                                    label = { Text("駐車メモ（任意）") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }
            } else {
                // ── タブ1: 乗車割当（練習ローテーションの班分けと同型：車切替チップ＋1タップ乗せ降ろし） ──
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    // 1. 自動振り分けバー
                    if (assignments.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val remaining = viewModel.applyAutoAssign(
                                        mode = DispatchLogic.AutoAssignMode.GRADE_BALANCED_RANDOM,
                                        participatingPlayerIds = effectiveParticipatingIds,
                                        playersById = playersById,
                                        vehiclesById = vehiclesById
                                    )
                                    val msg = if (remaining == 0) {
                                        "学年均等ランダムで振り分けました"
                                    } else {
                                        "振り分けました（目安枠不足のため未割当 ${remaining}名）"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                enabled = unassignedPlayerIds.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                            ) {
                                Text("学年均等", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val remaining = viewModel.applyAutoAssign(
                                        mode = DispatchLogic.AutoAssignMode.SAME_GRADE_GROUPED_RANDOM,
                                        participatingPlayerIds = effectiveParticipatingIds,
                                        playersById = playersById,
                                        vehiclesById = vehiclesById
                                    )
                                    val msg = if (remaining == 0) {
                                        "同学年かためるランダムで振り分けました"
                                    } else {
                                        "振り分けました（目安枠不足のため未割当 ${remaining}名）"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                enabled = unassignedPlayerIds.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                            ) {
                                Text("同学年固め", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            TextButton(
                                onClick = {
                                    viewModel.resetNonFamilyAssignments(vehiclesById)
                                    Toast.makeText(context, "家族以外の割当をリセットしました", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm)
                            ) {
                                Text("リセット", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // 2. 横並び車・自力切替チップ
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        assignments.forEachIndexed { idx, a ->
                            val v = a.vehicleId?.let { vehiclesById[it] }
                            val cap = DispatchLogic.effectiveCapacity(a, v)
                            val cur = DispatchLogic.currentRiderCount(a)
                            val isSelected = selectedTargetIndex == idx
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedTargetIndex = idx },
                                label = {
                                    Text(
                                        text = "${idx + 1}.${a.vehicleName} ($cur/$cap)",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                        FilterChip(
                            selected = selectedTargetIndex == -1,
                            onClick = { selectedTargetIndex = -1 },
                            label = {
                                Text(
                                    text = "自力 (${selfArrivalPlayerIds.size + selfArrivalCoachIds.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }

                    // 3. 選択中の車（または自力枠）の現在メンバーカード
                    val activeAssignment = if (selectedTargetIndex in assignments.indices) assignments[selectedTargetIndex] else null
                    if (activeAssignment != null) {
                        val v = activeAssignment.vehicleId?.let { vehiclesById[it] }
                        val cap = DispatchLogic.effectiveCapacity(activeAssignment, v)
                        val cur = DispatchLogic.currentRiderCount(activeAssignment)
                        val isOver = cur > cap
                        FlatSectionCard(
                            borderColor = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${selectedTargetIndex + 1}. ${activeAssignment.vehicleName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "運転: ${activeAssignment.driverName.ifBlank { "未設定" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (activeAssignment.hasLuggage) {
                                            NeutralTag(text = "荷物あり")
                                        }
                                        NeutralTag(
                                            text = "乗車 $cur / 目安 $cap",
                                            dotColor = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    activeAssignment.playerIds.forEach { pid ->
                                        val p = playersById[pid]
                                        val isFamily = v != null && pid in v.familyPlayerIds
                                        val label = buildString {
                                            append(p?.name ?: "選手#$pid")
                                            p?.grade?.takeIf { it.isNotBlank() }?.let { append("($it)") }
                                            if (isFamily) append("・家族")
                                        }
                                        InputChip(
                                            selected = true,
                                            onClick = { viewModel.togglePlayerInTarget(pid, selectedTargetIndex) },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                            trailingIcon = {
                                                Icon(Icons.Outlined.Close, contentDescription = "降ろす", modifier = Modifier.size(14.dp))
                                            }
                                        )
                                    }
                                    activeAssignment.coachIds.forEach { cid ->
                                        val c = coachesById[cid]
                                        val role = c?.role?.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                                        InputChip(
                                            selected = true,
                                            onClick = { viewModel.toggleCoachInTarget(cid, selectedTargetIndex) },
                                            label = { Text("${c?.name ?: "コーチ#$cid"}$role", style = MaterialTheme.typography.labelSmall) },
                                            trailingIcon = {
                                                Icon(Icons.Outlined.Close, contentDescription = "降ろす", modifier = Modifier.size(14.dp))
                                            }
                                        )
                                    }
                                    activeAssignment.guestRiders.forEachIndexed { gIdx, guest ->
                                        InputChip(
                                            selected = false,
                                            onClick = { viewModel.removeGuestRider(selectedTargetIndex, gIdx) },
                                            label = { Text("$guest（同乗）", style = MaterialTheme.typography.labelSmall) },
                                            trailingIcon = {
                                                Icon(Icons.Outlined.Close, contentDescription = "削除", modifier = Modifier.size(14.dp))
                                            }
                                        )
                                    }
                                    AssistChip(
                                        onClick = { guestAddCarIndex = selectedTargetIndex },
                                        label = { Text("+ 同乗者", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    } else {
                        // 自力（現地集合）枠カード
                        FlatSectionCard(
                            borderColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Text(
                                    text = "自力（現地集合・${selfArrivalPlayerIds.size + selfArrivalCoachIds.size}名）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (selfArrivalPlayerIds.isEmpty() && selfArrivalCoachIds.isEmpty()) {
                                    Text(
                                        text = "下から選手・コーチをタップすると自力（現地集合）に追加されます。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        selfArrivalPlayerIds.forEach { pid ->
                                            val p = playersById[pid]
                                            val grade = p?.grade?.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                                            InputChip(
                                                selected = true,
                                                onClick = { viewModel.togglePlayerInTarget(pid, -1) },
                                                label = { Text("${p?.name ?: "選手#$pid"}$grade", style = MaterialTheme.typography.labelSmall) },
                                                trailingIcon = {
                                                    Icon(Icons.Outlined.Close, contentDescription = "解除", modifier = Modifier.size(14.dp))
                                                }
                                            )
                                        }
                                        selfArrivalCoachIds.forEach { cid ->
                                            val c = coachesById[cid]
                                            val role = c?.role?.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                                            InputChip(
                                                selected = true,
                                                onClick = { viewModel.toggleCoachInTarget(cid, -1) },
                                                label = { Text("${c?.name ?: "コーチ#$cid"}$role", style = MaterialTheme.typography.labelSmall) },
                                                trailingIcon = {
                                                    Icon(Icons.Outlined.Close, contentDescription = "解除", modifier = Modifier.size(14.dp))
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. 1タップ乗せ／降ろし候補（選手＋コーチ）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "タップで割当（未割当 ${unassignedPlayerIds.size}名）",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilterChip(
                            selected = hideOtherAssigned,
                            onClick = { hideOtherAssigned = !hideOtherAssigned },
                            label = { Text("他車割当済を隠す", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(28.dp)
                        )
                    }

                    val targetNameLabel = if (activeAssignment != null) activeAssignment.vehicleName else "自力"
                    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            Text(
                                text = "選手（タップで「$targetNameLabel」へ乗せ／降ろし）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val visiblePlayerCandidates = remember(
                                effectiveParticipatingIds,
                                selectedTargetIndex,
                                selfArrivalPlayerIds,
                                activeAssignment,
                                assignedPlayerIdSet,
                                hideOtherAssigned
                            ) {
                                effectiveParticipatingIds.filter { pid ->
                                    val inCurrent = if (selectedTargetIndex == -1) {
                                        pid in selfArrivalPlayerIds
                                    } else {
                                        activeAssignment != null && pid in activeAssignment.playerIds
                                    }
                                    val inOther = !inCurrent && (pid in assignedPlayerIdSet || pid in selfArrivalPlayerIds)
                                    !hideOtherAssigned || !inOther
                                }
                            }
                            if (visiblePlayerCandidates.isEmpty()) {
                                Text(
                                    text = "表示対象の未割当選手はいません",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    visiblePlayerCandidates.forEach { pid ->
                                        val p = playersById[pid]
                                        val inCurrent = if (selectedTargetIndex == -1) {
                                            pid in selfArrivalPlayerIds
                                        } else {
                                            activeAssignment != null && pid in activeAssignment.playerIds
                                        }
                                        val otherPlace = if (!inCurrent) {
                                            if (pid in selfArrivalPlayerIds) {
                                                "自力"
                                            } else {
                                                assignments.firstOrNull { pid in it.playerIds }?.vehicleName
                                            }
                                        } else null
                                        val label = buildString {
                                            append(p?.name ?: "選手#$pid")
                                            p?.grade?.takeIf { it.isNotBlank() }?.let { append("($it)") }
                                            if (otherPlace != null) append(" [$otherPlace]")
                                        }
                                        FilterChip(
                                            selected = inCurrent,
                                            onClick = { viewModel.togglePlayerInTarget(pid, selectedTargetIndex) },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            if (eligibleCoaches.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = "参加コーチ（運転手として乗る場合は未割当のままでOK）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val visibleCoachCandidates = remember(
                                    effectiveParticipatingCoachIds,
                                    selectedTargetIndex,
                                    selfArrivalCoachIds,
                                    activeAssignment,
                                    assignedCoachIdSet,
                                    hideOtherAssigned
                                ) {
                                    effectiveParticipatingCoachIds.filter { cid ->
                                        val inCurrent = if (selectedTargetIndex == -1) {
                                            cid in selfArrivalCoachIds
                                        } else {
                                            activeAssignment != null && cid in activeAssignment.coachIds
                                        }
                                        val inOther = !inCurrent && (cid in assignedCoachIdSet || cid in selfArrivalCoachIds)
                                        !hideOtherAssigned || !inOther
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    visibleCoachCandidates.forEach { cid ->
                                        val c = coachesById[cid]
                                        val inCurrent = if (selectedTargetIndex == -1) {
                                            cid in selfArrivalCoachIds
                                        } else {
                                            activeAssignment != null && cid in activeAssignment.coachIds
                                        }
                                        val otherPlace = if (!inCurrent) {
                                            if (cid in selfArrivalCoachIds) {
                                                "自力"
                                            } else {
                                                assignments.firstOrNull { cid in it.coachIds }?.vehicleName
                                            }
                                        } else null
                                        val label = buildString {
                                            append(c?.name ?: "コーチ#$cid")
                                            c?.role?.takeIf { it.isNotBlank() }?.let { append("($it)") }
                                            if (otherPlace != null) append(" [$otherPlace]")
                                        }
                                        FilterChip(
                                            selected = inCurrent,
                                            onClick = { viewModel.toggleCoachInTarget(cid, selectedTargetIndex) },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }
            }
            }
        }
    }

    // ── 登録車両追加ダイアログ（当日配車候補を優先表示） ──
    if (showAddVehicleDialog) {
        val addedVehicleIds = remember(assignments) { assignments.mapNotNull { it.vehicleId }.toSet() }
        AddRegisteredVehicleDialog(
            eligibleVehicles = eligibleVehicles,
            addedVehicleIds = addedVehicleIds,
            priorityVehicleIds = priorityVehicleIds,
            coachesById = coachesById,
            playersById = playersById,
            onSelectVehicle = { vehicle ->
                viewModel.addRegisteredVehicle(vehicle, coachesById, effectiveParticipatingIds)
                showAddVehicleDialog = false
            },
            onNavigateToVehicleManager = onNavigateToVehicleManager,
            onDismiss = { showAddVehicleDialog = false }
        )
    }

    // ── 臨時車追加ダイアログ ──
    if (showAddTempVehicleDialog) {
        AddTempVehicleDialog(
            onAdd = { name, driver ->
                viewModel.addTempVehicle(name, driver)
                showAddTempVehicleDialog = false
            },
            onDismiss = { showAddTempVehicleDialog = false }
        )
    }

    // ── 同乗者（フリーテキスト）追加ダイアログ ──
    guestAddCarIndex?.let { carIdx ->
        AddGuestRiderDialog(
            onAdd = { guest ->
                viewModel.addGuestRider(carIdx, guest)
                guestAddCarIndex = null
            },
            onDismiss = { guestAddCarIndex = null }
        )
    }

    // ── 運転手自由入力ダイアログ ──
    driverEditCarIndex?.let { carIdx ->
        val current = assignments.getOrNull(carIdx)
        if (current != null) {
            EditDriverNameDialog(
                assignment = current,
                onSave = { driver ->
                    viewModel.updateDriverName(carIdx, driver)
                    driverEditCarIndex = null
                },
                onDismiss = { driverEditCarIndex = null }
            )
        }
    }

    // ── 参加選手調整ダイアログ ──
    if (showParticipantsDialog) {
        SelectDispatchParticipantsDialog(
            eligiblePlayers = eligiblePlayers,
            initialSelectedIds = effectiveParticipatingIds.toSet(),
            onConfirm = { workingSet ->
                viewModel.applyParticipatingPlayers(workingSet)
                showParticipantsDialog = false
            },
            onDismiss = { showParticipantsDialog = false }
        )
    }

    // ── 出欠から取り込むダイアログ ──
    if (showAttendancePicker) {
        AttendancePickerDialog(
            title = "出欠から取り込む",
            records = teamAttendanceRecords,
            targetDate = date,
            divisions = teamDivisions,
            onSelect = { record ->
                val result = viewModel.applyAttendanceRecord(
                    record = record,
                    eligibleVehicles = eligibleVehicles,
                    coachesById = coachesById
                )
                showAttendancePicker = false
                Toast.makeText(
                    context,
                    "出欠を反映しました（選手 ${result.playerCount}名・コーチ ${result.coachCount}名・候補車両 ${result.priorityVehicleCount}台）",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showAttendancePicker = false }
        )
    }

    // ── 共有ダイアログ（画像＋テキスト、チーム名・定員非表示） ──
    if (showShareDialog) {
        DispatchShareDialog(
            plan = viewModel.buildCurrentPlan(activeTeamId),
            playersById = playersById,
            coachesById = coachesById,
            onDismiss = { showShareDialog = false }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("変更を破棄しますか？") },
            text = { Text("保存されていない変更は失われます。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    }
                ) {
                    Text("破棄する", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DispatchPlanEditPreviewPlaceholder() {
    BaseballScoreSheetTheme {
        Surface {
            Text(
                text = "DispatchPlanEditScreen",
                modifier = Modifier.padding(AppSpacing.lg)
            )
        }
    }
}
