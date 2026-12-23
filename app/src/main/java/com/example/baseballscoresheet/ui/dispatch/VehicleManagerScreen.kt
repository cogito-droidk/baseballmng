package com.example.baseballscoresheet.ui.dispatch

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.Remove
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
fun VehicleManagerScreen(
    repository: DataRepository,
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
    val allVehicles by repository.vehicles.collectAsState()
    val allSeasonVehicles by repository.seasonVehicles.collectAsState()

    val myTeam = remember(teams) { teams.find { it.isMyTeam } ?: teams.firstOrNull() }
    val activeTeamId = myTeam?.id ?: 1L

    val mySeasons = remember(teamSeasons, activeTeamId) {
        teamSeasons.filter { it.teamId == activeTeamId }.sortedForFilter()
    }
    val currentSeasonId = remember(mySeasons) {
        mySeasons.find { it.isCurrent }?.id ?: mySeasons.firstOrNull()?.id
    }
    var selectedSeasonId by rememberSaveable(currentSeasonId) { mutableStateOf(currentSeasonId) }
    val effectiveSeasonId = selectedSeasonId ?: currentSeasonId

    val teamDivisions = remember(allDivisions, activeTeamId) {
        allDivisions
            .filter { it.teamId == activeTeamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showInactive by remember { mutableStateOf(false) }

    val seasonPlayersResolved = remember(players, seasonPlayers, activeTeamId, effectiveSeasonId) {
        AttendanceLogic.resolveEligiblePlayers(
            players = players,
            seasonPlayers = seasonPlayers,
            teamId = activeTeamId,
            seasonId = effectiveSeasonId
        )
    }
    val allTeamPlayersById = remember(players, seasonPlayers, activeTeamId, effectiveSeasonId) {
        val spMap = if (effectiveSeasonId != null) {
            seasonPlayers.filter { it.seasonId == effectiveSeasonId }.associateBy { it.playerId }
        } else {
            emptyMap()
        }
        players
            .filter { it.teamId == activeTeamId && !it.isTemporary }
            .associate { p -> p.id to p.withSeason(spMap[p.id]) }
    }
    val seasonCoachesResolved = remember(coaches, seasonCoaches, activeTeamId, effectiveSeasonId) {
        AttendanceLogic.resolveEligibleCoaches(
            coaches = coaches,
            seasonCoaches = seasonCoaches,
            teamId = activeTeamId,
            seasonId = effectiveSeasonId
        )
    }
    val coachesById = remember(coaches, activeTeamId) {
        coaches.filter { it.teamId == activeTeamId }.associateBy { it.id }
    }

    val resolvedVehicles = remember(
        allVehicles, allSeasonVehicles, activeTeamId, effectiveSeasonId, selectedDivisionId, showInactive
    ) {
        val svMap = if (effectiveSeasonId != null) {
            allSeasonVehicles.filter { it.seasonId == effectiveSeasonId }.associateBy { it.vehicleId }
        } else {
            emptyMap()
        }
        allVehicles
            .filter { it.teamId == activeTeamId }
            .map { v -> v.withSeason(svMap[v.id]) }
            .filter { showInactive || it.isActive }
            .filter { v ->
                selectedDivisionId == null || selectedDivisionId in v.divisionIds
            }
            .sortedWith(compareByDescending<TeamVehicle> { it.isActive }.thenBy { it.name }.thenBy { it.id })
    }

    var editingVehicle by remember { mutableStateOf<TeamVehicle?>(null) }
    var isAddingNew by remember { mutableStateOf(false) }
    var vehicleToDelete by remember { mutableStateOf<TeamVehicle?>(null) }
    var showCopyFromSeasonDialog by remember { mutableStateOf(false) }

    VehicleManagerContent(
        vehicles = resolvedVehicles,
        seasons = mySeasons,
        selectedSeasonId = selectedSeasonId,
        onSeasonSelected = { selectedSeasonId = it },
        divisions = teamDivisions,
        selectedDivisionId = selectedDivisionId,
        onDivisionSelected = { selectedDivisionId = it },
        showInactive = showInactive,
        onToggleShowInactive = { showInactive = !showInactive },
        coachesById = coachesById,
        playersById = allTeamPlayersById,
        onAddNew = {
            editingVehicle = null
            isAddingNew = true
        },
        onEdit = { v ->
            editingVehicle = v
            isAddingNew = false
        },
        onToggleActive = { v, active ->
            scope.launch {
                val sid = effectiveSeasonId
                if (sid != null) {
                    repository.upsertSeasonVehicle(
                        SeasonVehicle(
                            seasonId = sid,
                            vehicleId = v.id,
                            isActive = active,
                            divisionIds = v.divisionIds
                        )
                    )
                } else {
                    repository.insertVehicle(v.copy(isActive = active))
                }
            }
        },
        onRequestDelete = { vehicleToDelete = it },
        canCopyFromOtherSeason = mySeasons.size > 1 && effectiveSeasonId != null,
        onRequestCopyFromSeason = { showCopyFromSeasonDialog = true },
        onBack = onBack,
        modifier = modifier
    )

    if (showCopyFromSeasonDialog && effectiveSeasonId != null) {
        val otherSeasons = mySeasons.filter { it.id != effectiveSeasonId }
        var deactivateGraduated by remember { mutableStateOf(true) }
        AppFormBottomSheet(
            title = "別年度から車両をコピー",
            onDismiss = { showCopyFromSeasonDialog = false },
            dismissText = "閉じる"
        ) {
            Text(
                text = "コピー元の年度を選ぶと、有効な車両を現在の年度へ取り込みます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("卒団済みのみの家庭車は自動で非有効にする", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Switch(checked = deactivateGraduated, onCheckedChange = { deactivateGraduated = it })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            otherSeasons.forEach { sourceSeason ->
                val sourceCount = allSeasonVehicles.count { it.seasonId == sourceSeason.id && it.isActive }
                FlatSectionCard(
                    onClick = {
                        scope.launch {
                            val srcSv = allSeasonVehicles.filter { it.seasonId == sourceSeason.id }
                            val vehiclesById = allVehicles.associateBy { it.id }
                            val targetSp = seasonPlayers.filter { it.seasonId == effectiveSeasonId }
                            val copied = SeasonLogic.buildCopiedSeasonVehicles(
                                newSeasonId = effectiveSeasonId,
                                sourceVehicles = srcSv,
                                vehiclesById = vehiclesById,
                                newSeasonPlayers = targetSp,
                                deactivateGraduated = deactivateGraduated
                            )
                            copied.forEach { sv ->
                                repository.upsertSeasonVehicle(sv)
                            }
                            val activeCount = copied.count { it.isActive }
                            Toast.makeText(
                                context,
                                "${sourceSeason.name}から ${copied.size}台を取り込みました（有効 ${activeCount}台）",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        showCopyFromSeasonDialog = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sourceSeason.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("有効 ${sourceCount}台", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (isAddingNew || editingVehicle != null) {
        VehicleEditDialog(
            initialVehicle = editingVehicle,
            teamId = activeTeamId,
            eligiblePlayers = seasonPlayersResolved,
            eligibleCoaches = seasonCoachesResolved,
            coachesById = coachesById,
            divisions = teamDivisions,
            onSave = { saved ->
                scope.launch {
                    val sid = effectiveSeasonId
                    val isEditingNonCurrentSeason = editingVehicle != null && sid != null && currentSeasonId != null && sid != currentSeasonId
                    val vehicleToPersist = if (isEditingNonCurrentSeason) {
                        val globalVehicle = allVehicles.firstOrNull { it.id == saved.id }
                        if (globalVehicle != null) {
                            saved.copy(
                                isActive = globalVehicle.isActive,
                                divisionIds = globalVehicle.divisionIds
                            )
                        } else {
                            saved
                        }
                    } else {
                        saved
                    }
                    val savedId = repository.insertVehicle(
                        vehicle = vehicleToPersist,
                        syncCurrentSeason = !isEditingNonCurrentSeason
                    )
                    if (sid != null) {
                        repository.upsertSeasonVehicle(
                            SeasonVehicle(
                                seasonId = sid,
                                vehicleId = savedId,
                                isActive = saved.isActive,
                                divisionIds = saved.divisionIds
                            )
                        )
                    }
                    Toast.makeText(context, "車両を保存しました", Toast.LENGTH_SHORT).show()
                }
                isAddingNew = false
                editingVehicle = null
            },
            onDismiss = {
                isAddingNew = false
                editingVehicle = null
            }
        )
    }

    vehicleToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { vehicleToDelete = null },
            title = { Text("車両を削除") },
            text = { Text("「${target.name}」を車両マスタから削除しますか？\n（作成済みの配車計画の記録は残ります）") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.deleteVehicle(target.id)
                            Toast.makeText(context, "車両を削除しました", Toast.LENGTH_SHORT).show()
                        }
                        vehicleToDelete = null
                    }
                ) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { vehicleToDelete = null }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VehicleManagerContent(
    vehicles: List<TeamVehicle>,
    seasons: List<TeamSeason>,
    selectedSeasonId: Long?,
    onSeasonSelected: (Long?) -> Unit,
    divisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    onDivisionSelected: (Long?) -> Unit,
    showInactive: Boolean,
    onToggleShowInactive: () -> Unit,
    coachesById: Map<Long, Coach>,
    playersById: Map<Long, Player>,
    onAddNew: () -> Unit,
    onEdit: (TeamVehicle) -> Unit,
    onToggleActive: (TeamVehicle, Boolean) -> Unit,
    onRequestDelete: (TeamVehicle) -> Unit,
    canCopyFromOtherSeason: Boolean = false,
    onRequestCopyFromSeason: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "車両マスタ管理",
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
                    if (canCopyFromOtherSeason) {
                        TextButton(onClick = onRequestCopyFromSeason) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text("別年度からコピー", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddNew,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("車両を登録") }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "登録車両 ${vehicles.size}台",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = showInactive,
                    onClick = onToggleShowInactive,
                    label = { Text("非有効（卒団等）も表示", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.height(30.dp)
                )
            }

            if (vehicles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateView(
                        icon = Icons.Outlined.DirectionsCar,
                        title = "登録された車両がありません",
                        description = "家庭単位で車両・ドライバー候補・子どもを登録すると、配車作成時にワンタップで自動配置できます。"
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
                    items(vehicles, key = { it.id }) { vehicle ->
                        val driverNames = DispatchLogic.resolveDriverCandidateNames(vehicle, coachesById)
                        val familyNames = vehicle.familyPlayerIds.mapNotNull { playersById[it]?.name }
                        val divisionNames = SeasonLogic.resolveDivisionNames(
                            divisionIds = vehicle.divisionIds,
                            divisions = divisions,
                            useShortName = true
                        )
                        FlatSectionCard(
                            onClick = { onEdit(vehicle) },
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
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DirectionsCar,
                                            contentDescription = null,
                                            tint = if (vehicle.isActive) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = vehicle.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (vehicle.isActive) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = vehicle.isActive,
                                            onCheckedChange = { onToggleActive(vehicle, it) }
                                        )
                                        IconButton(onClick = { onRequestDelete(vehicle) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = "削除",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                if (driverNames.isNotEmpty()) {
                                    Text(
                                        text = "運転候補: ${driverNames.joinToString(" / ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (familyNames.isNotEmpty()) {
                                    Text(
                                        text = "同乗の子ども: ${familyNames.joinToString("、")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    NeutralTag(text = "通常 ${vehicle.normalCapacity}名")
                                    if (vehicle.canCarryLuggage) {
                                        NeutralTag(
                                            text = "荷物OK（${vehicle.luggageCapacity}名）",
                                            dotColor = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        NeutralTag(text = "荷物NG")
                                    }
                                    if (!vehicle.isActive) {
                                        NeutralTag(
                                            text = "非有効",
                                            dotColor = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                    divisionNames.forEach { DivisionTagBadge(label = it) }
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun VehicleEditDialog(
    initialVehicle: TeamVehicle?,
    teamId: Long,
    eligiblePlayers: List<Player>,
    eligibleCoaches: List<Coach>,
    coachesById: Map<Long, Coach>,
    divisions: List<TeamDivision>,
    onSave: (TeamVehicle) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialVehicle?.name.orEmpty()) }
    var normalCapacity by remember { mutableIntStateOf(initialVehicle?.normalCapacity ?: 4) }
    var canCarryLuggage by remember { mutableStateOf(initialVehicle?.canCarryLuggage ?: false) }
    var luggageCapacity by remember { mutableIntStateOf(initialVehicle?.luggageCapacity ?: 2) }
    var isActive by remember { mutableStateOf(initialVehicle?.isActive ?: true) }
    val driverCandidates = remember {
        mutableStateListOf<DriverCandidate>().apply {
            if (initialVehicle != null) addAll(initialVehicle.driverCandidates)
        }
    }
    val familyPlayerIds = remember {
        mutableStateListOf<Long>().apply {
            if (initialVehicle != null) addAll(initialVehicle.familyPlayerIds)
        }
    }
    val divisionIds = remember {
        mutableStateListOf<Long>().apply {
            if (initialVehicle != null) addAll(initialVehicle.divisionIds)
        }
    }
    var freeDriverInput by remember { mutableStateOf("") }

    AppFormBottomSheet(
        title = if (initialVehicle == null) "車両を登録" else "車両を編集",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            onSave(
                TeamVehicle(
                    id = initialVehicle?.id ?: 0L,
                    teamId = teamId,
                    name = name.trim(),
                    driverCandidates = driverCandidates.toList(),
                    normalCapacity = normalCapacity,
                    canCarryLuggage = canCarryLuggage,
                    luggageCapacity = luggageCapacity,
                    familyPlayerIds = familyPlayerIds.distinct(),
                    isActive = isActive,
                    divisionIds = divisionIds.distinct().sorted()
                )
            )
        },
        confirmEnabled = name.isNotBlank(),
        dismissText = "キャンセル"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("車両名（例: 田中車）", style = MaterialTheme.typography.bodyMedium) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // 乗車可能人数（編集時・自動振り分け目安用）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("通常乗車目安（運転手除く）", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (normalCapacity > 0) normalCapacity-- },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = "減らす")
                    }
                    Text(
                        text = "${normalCapacity}名",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = AppSpacing.sm)
                    )
                    IconButton(
                        onClick = { if (normalCapacity < 15) normalCapacity++ },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "増やす")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("チーム荷物の積載 OK", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = canCarryLuggage,
                    onCheckedChange = { canCarryLuggage = it }
                )
            }

            if (canCarryLuggage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("荷物あり時の乗車目安", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (luggageCapacity > 0) luggageCapacity-- },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Outlined.Remove, contentDescription = "減らす")
                        }
                        Text(
                            text = "${luggageCapacity}名",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = AppSpacing.sm)
                        )
                        IconButton(
                            onClick = { if (luggageCapacity < 15) luggageCapacity++ },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "増やす")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ドライバー候補
            Text(
                text = "ドライバー候補（複数可）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (driverCandidates.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    driverCandidates.forEachIndexed { idx, cand ->
                        val label = DispatchLogic.resolveDriverCandidateName(cand, coachesById)
                            .ifEmpty { cand.name }
                        InputChip(
                            selected = false,
                            onClick = { driverCandidates.removeAt(idx) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "削除",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }
            }
            if (eligibleCoaches.isNotEmpty()) {
                Text(
                    text = "登録コーチから追加",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    eligibleCoaches.forEach { coach ->
                        val selected = driverCandidates.any { it.coachId == coach.id }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected) {
                                    driverCandidates.removeAll { it.coachId == coach.id }
                                } else {
                                    driverCandidates.add(
                                        DriverCandidate(coachId = coach.id, name = coach.name)
                                    )
                                }
                            },
                            label = { Text(coach.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = freeDriverInput,
                    onValueChange = { freeDriverInput = it },
                    label = { Text("自由入力（例: 田中母）", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val trimmed = freeDriverInput.trim()
                        if (trimmed.isNotEmpty() && driverCandidates.none { it.coachId == null && it.name == trimmed }) {
                            driverCandidates.add(DriverCandidate(coachId = null, name = trimmed))
                            freeDriverInput = ""
                        }
                    },
                    enabled = freeDriverInput.isNotBlank()
                ) {
                    Text("追加")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 自分の子ども（自動配置対象）
            Text(
                text = "同乗する自分の子ども（配車選択時に自動配置）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (eligiblePlayers.isEmpty()) {
                Text(
                    text = "対象年度に在籍する選手がいません",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    eligiblePlayers.forEach { player ->
                        val selected = player.id in familyPlayerIds
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected) familyPlayerIds.remove(player.id)
                                else familyPlayerIds.add(player.id)
                            },
                            label = {
                                val grade = player.grade.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                                Text("${player.name}$grade", style = MaterialTheme.typography.labelSmall)
                            }
                        )
                    }
                }
            }

            if (divisions.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "対象部門（未選択＝チーム全体）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DivisionMultiSelectRow(
                    divisions = divisions,
                    selectedDivisionIds = divisionIds.toList(),
                    onToggle = { id ->
                        if (id in divisionIds) divisionIds.remove(id) else divisionIds.add(id)
                    },
                    showAllClearOption = true,
                    allClearLabel = "チーム全体",
                    onClearAll = { divisionIds.clear() }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("この年度で有効にする", style = MaterialTheme.typography.bodySmall)
                Switch(checked = isActive, onCheckedChange = { isActive = it })
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VehicleManagerContentPreview() {
    BaseballScoreSheetTheme {
        VehicleManagerContent(
            vehicles = listOf(
                TeamVehicle(
                    id = 1L,
                    teamId = 1L,
                    name = "田中車",
                    driverCandidates = listOf(DriverCandidate(1L, "田中コーチ"), DriverCandidate(null, "田中母")),
                    normalCapacity = 4,
                    canCarryLuggage = true,
                    luggageCapacity = 2,
                    familyPlayerIds = listOf(10L)
                )
            ),
            seasons = listOf(TeamSeason(1L, 1L, "2026年度", 2026, isCurrent = true)),
            selectedSeasonId = 1L,
            onSeasonSelected = {},
            divisions = listOf(TeamDivision(1L, 1L, "Aチーム", "A")),
            selectedDivisionId = null,
            onDivisionSelected = {},
            showInactive = false,
            onToggleShowInactive = {},
            coachesById = mapOf(1L to Coach(1L, 1L, "田中コーチ")),
            playersById = mapOf(10L to Player(10L, 1L, "田中 太郎", "たなか", 1, "右投右打", "投手", "6年")),
            onAddNew = {},
            onEdit = {},
            onToggleActive = { _, _ -> },
            onRequestDelete = {},
            onBack = {}
        )
    }
}
