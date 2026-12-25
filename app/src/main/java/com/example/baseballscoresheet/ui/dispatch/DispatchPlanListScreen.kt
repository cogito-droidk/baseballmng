package com.example.baseballscoresheet.ui.dispatch

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DispatchPlanListScreen(
    repository: DataRepository,
    onNavigateToEdit: (planId: Long, teamId: Long, isCopy: Boolean) -> Unit,
    onNavigateToVehicleManager: () -> Unit,
    onNavigateToMessageBuilder: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allPlans by repository.dispatchPlans.collectAsState()
    val allVehicles by repository.vehicles.collectAsState()

    val myTeam = remember(teams) { teams.find { it.isMyTeam } ?: teams.firstOrNull() }
    val activeTeamId = myTeam?.id ?: 1L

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

    val activeVehicleCount = remember(allVehicles, activeTeamId) {
        allVehicles.count { it.teamId == activeTeamId && it.isActive }
    }

    val filteredPlans = remember(
        allPlans, activeTeamId, mySeasons, selectedSeasonId, currentSeasonId, selectedDivisionId
    ) {
        val teamPlans = allPlans.filter { it.teamId == activeTeamId }
        val selectedSeason = mySeasons.firstOrNull { it.id == selectedSeasonId }
        val bySeason = teamPlans.filterBySeason(
            selectedSeasonId = selectedSeasonId,
            currentSeasonId = currentSeasonId,
            selectedSeason = selectedSeason,
            dateSelector = { it.date },
            seasonIdSelector = { it.seasonId }
        )
        SeasonLogic.filterDispatchPlansByDivision(bySeason, selectedDivisionId)
            .sortedWith(
                compareByDescending<DispatchPlan> { it.date }
                    .thenByDescending { it.updatedAt }
                    .thenByDescending { it.id }
            )
    }

    val allPlayers by repository.players.collectAsState()
    val allCoaches by repository.coaches.collectAsState()
    val playersById = remember(allPlayers) { allPlayers.associateBy { it.id } }
    val coachesById = remember(allCoaches) { allCoaches.associateBy { it.id } }

    var planToDelete by remember { mutableStateOf<DispatchPlan?>(null) }
    var planToShare by remember { mutableStateOf<DispatchPlan?>(null) }

    DispatchPlanListContent(
        plans = filteredPlans,
        seasons = mySeasons,
        selectedSeasonId = selectedSeasonId,
        onSeasonSelected = { selectedSeasonId = it },
        divisions = teamDivisions,
        selectedDivisionId = selectedDivisionId,
        onDivisionSelected = { selectedDivisionId = it },
        activeVehicleCount = activeVehicleCount,
        onNavigateToVehicleManager = onNavigateToVehicleManager,
        onNavigateToMessageBuilder = onNavigateToMessageBuilder,
        onAddNew = { onNavigateToEdit(0L, activeTeamId, false) },
        onEdit = { plan -> onNavigateToEdit(plan.id, plan.teamId, false) },
        onShare = { planToShare = it },
        onDuplicate = { plan -> onNavigateToEdit(plan.id, plan.teamId, true) },
        onRequestDelete = { planToDelete = it },
        onBack = onBack,
        modifier = modifier
    )

    planToShare?.let { target ->
        DispatchShareDialog(
            plan = target,
            playersById = playersById,
            coachesById = coachesById,
            onDismiss = { planToShare = null }
        )
    }

    planToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { planToDelete = null },
            title = { Text("配車計画を削除しますか？") },
            text = {
                val label = target.title.ifBlank { target.destination.ifBlank { target.date } }
                Text("「$label」（${target.date}）を削除しますか？\nこの操作は取り消せません。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.deleteDispatchPlan(target.id)
                            Toast.makeText(context, "配車計画を削除しました", Toast.LENGTH_SHORT).show()
                        }
                        planToDelete = null
                    }
                ) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { planToDelete = null }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DispatchPlanListContent(
    plans: List<DispatchPlan>,
    seasons: List<TeamSeason>,
    selectedSeasonId: Long?,
    onSeasonSelected: (Long?) -> Unit,
    divisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    onDivisionSelected: (Long?) -> Unit,
    activeVehicleCount: Int,
    onNavigateToVehicleManager: () -> Unit,
    onNavigateToMessageBuilder: () -> Unit = {},
    onAddNew: () -> Unit,
    onEdit: (DispatchPlan) -> Unit,
    onShare: (DispatchPlan) -> Unit = {},
    onDuplicate: (DispatchPlan) -> Unit,
    onRequestDelete: (DispatchPlan) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val groupedPlans = remember(plans) {
        plans.groupByYearMonthDesc { it.date }
    }
    val expandedMonths = rememberExpandedYearMonths(groupedPlans, selectedSeasonId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "配車設定",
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
                    IconButton(onClick = onNavigateToMessageBuilder) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = "練習試合メッセージ作成"
                        )
                    }
                    TextButton(onClick = onNavigateToVehicleManager) {
                        Icon(
                            imageVector = Icons.Outlined.DirectionsCar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("車両管理 ($activeVehicleCount)")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddNew,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("配車を作成") }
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

            if (plans.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        icon = Icons.Outlined.DirectionsCar,
                        title = "配車計画がありません",
                        description = "まずは右上の「車両管理」から家庭ごとの車を登録し、試合や遠征の配車を作成して共有できます。"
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
                    groupedPlans.forEach { section ->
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
                            items(section.items, key = { it.id }, contentType = { "dispatch_card" }) { plan ->
                                val totalRiders = plan.assignments.sumOf { DispatchLogic.currentRiderCount(it) }
                                val divName = SeasonLogic.resolveDivisionName(plan.divisionId, divisions, useShortName = true)
                                FlatSectionCard(
                                    onClick = { onEdit(plan) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(AppSpacing.lg),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                            ) {
                                                Text(
                                                    text = plan.date,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = plan.title.ifBlank { plan.destination.ifBlank { "無題の配車" } },
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { onShare(plan) }) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Share,
                                                        contentDescription = "共有",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                var showCardMenu by remember { mutableStateOf(false) }
                                                Box {
                                                    IconButton(onClick = { showCardMenu = true }) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.MoreVert,
                                                            contentDescription = "その他の操作",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    DropdownMenu(
                                                        expanded = showCardMenu,
                                                        onDismissRequest = { showCardMenu = false }
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = { Text("複製") },
                                                            leadingIcon = {
                                                                Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                                            },
                                                            onClick = {
                                                                showCardMenu = false
                                                                onDuplicate(plan)
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("削除", color = MaterialTheme.colorScheme.error) },
                                                            leadingIcon = {
                                                                Icon(
                                                                    Icons.Outlined.Delete,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.error
                                                                )
                                                            },
                                                            onClick = {
                                                                showCardMenu = false
                                                                onRequestDelete(plan)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (plan.destination.isNotBlank() || plan.meetingTime.isNotBlank() || plan.meetingPlace.isNotBlank()) {
                                            val meta = listOfNotNull(
                                                plan.destination.takeIf { it.isNotBlank() }?.let { "行き先: $it" },
                                                listOf(plan.meetingTime, plan.meetingPlace)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" ")
                                                    .takeIf { it.isNotBlank() }
                                                    ?.let { "集合: $it" }
                                            ).joinToString(" ・ ")
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                        ) {
                                            NeutralTag(
                                                text = "配車 ${plan.assignments.size}台",
                                                dotColor = MaterialTheme.colorScheme.primary
                                            )
                                            NeutralTag(text = "乗車 ${totalRiders}名")
                                            val selfArrivalCount = plan.selfArrivalPlayerIds.size + plan.selfArrivalCoachIds.size
                                            if (selfArrivalCount > 0) {
                                                NeutralTag(text = "自力 ${selfArrivalCount}名")
                                            }
                                            if (divName != null) {
                                                DivisionTagBadge(label = divName)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DispatchPlanListContentPreview() {
    BaseballScoreSheetTheme {
        DispatchPlanListContent(
            plans = listOf(
                DispatchPlan(
                    id = 1L,
                    teamId = 1L,
                    date = "2026-05-10",
                    title = "市民大会 1回戦",
                    destination = "第一グラウンド",
                    meetingTime = "07:30",
                    meetingPlace = "小学校正門",
                    assignments = listOf(
                        VehicleAssignment(vehicleId = 1L, vehicleName = "田中車", driverName = "田中母", playerIds = listOf(1L, 2L))
                    ),
                    selfArrivalPlayerIds = listOf(3L)
                )
            ),
            seasons = listOf(TeamSeason(1L, 1L, "2026年度", 2026, isCurrent = true)),
            selectedSeasonId = 1L,
            onSeasonSelected = {},
            divisions = listOf(TeamDivision(1L, 1L, "Aチーム", "A")),
            selectedDivisionId = null,
            onDivisionSelected = {},
            activeVehicleCount = 5,
            onNavigateToVehicleManager = {},
            onAddNew = {},
            onEdit = {},
            onDuplicate = {},
            onRequestDelete = {},
            onBack = {}
        )
    }
}
