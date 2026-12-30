package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.LineupPlan
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.attendance.AttendancePickerDialog
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.toPositionShort

@Composable
internal fun LineupSimulatorDialogHost(
    currentPlan: LineupPlan?,
    teams: List<Team>,
    selectedTeamId: Long?,
    teamDivisions: List<TeamDivision>,
    teamAttendanceRecords: List<AttendanceRecord>,
    selectedAttendanceRecord: AttendanceRecord?,
    showAttendancePickerDialog: Boolean,
    onSelectAttendanceRecord: (Long) -> Unit,
    onClearAttendanceRecord: () -> Unit,
    onDismissAttendancePicker: () -> Unit,
    showEditTitleDialog: Boolean,
    editingTitleText: String,
    onEditingTitleTextChange: (String) -> Unit,
    onConfirmEditTitle: (LineupPlan) -> Unit,
    onDismissEditTitle: () -> Unit,
    showShareDialog: Boolean,
    selectedInningForPreview: String,
    effectiveLineupsForPreview: List<GameLineup>,
    teamPlayers: List<Player>,
    subSteps: SnapshotStateList<SubStep>,
    useDH: Boolean,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    onDismissShare: () -> Unit,
    inningToClearConfirm: String?,
    onConfirmClearInning: (String) -> Unit,
    onDismissClearInning: () -> Unit,
    showAddSubStepDialog: Boolean,
    positions: List<String>,
    simulatorLineups: SnapshotStateList<GameLineup>,
    onDismissAddSubStep: () -> Unit,
    activeIndexForPositionSelect: Int?,
    maxInnings: Int = 9,
    onCommitInningEdit: (List<GameLineup>) -> Unit,
    onDismissPositionSelect: () -> Unit,
    showClearAllStartersDialog: Boolean,
    onConfirmClearAllStarters: () -> Unit,
    onDismissClearAllStarters: () -> Unit
) {
    val context = LocalContext.current

    if (showAttendancePickerDialog) {
        AttendancePickerDialog(
            title = "出欠を参照",
            records = teamAttendanceRecords,
            targetDate = currentPlan?.date,
            divisions = teamDivisions,
            selectedRecordId = selectedAttendanceRecord?.id,
            onSelect = { record -> onSelectAttendanceRecord(record.id) },
            onClearSelection = onClearAttendanceRecord,
            onDismiss = onDismissAttendancePicker
        )
    }

    if (showEditTitleDialog && currentPlan != null) {
        EditPlanTitleDialog(
            titleText = editingTitleText,
            onTitleTextChange = onEditingTitleTextChange,
            onConfirm = { onConfirmEditTitle(currentPlan) },
            onDismiss = onDismissEditTitle
        )
    }

    if (showShareDialog) {
        val selectedTeam = teams.find { it.id == selectedTeamId }
        LineupShareDialog(
            teamName = selectedTeam?.name ?: currentPlan?.title ?: "",
            planTitle = currentPlan?.title ?: "",
            planDate = currentPlan?.date ?: "",
            inningLabel = selectedInningForPreview,
            lineups = effectiveLineupsForPreview,
            teamPlayers = teamPlayers,
            subSteps = subSteps.toList(),
            useDH = useDH,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            onDismiss = onDismissShare
        )
    }

    inningToClearConfirm?.let { targetInn ->
        ClearInningConfirmDialog(
            targetInning = targetInn,
            onConfirm = {
                onConfirmClearInning(targetInn)
                AppToast.show("${targetInn}の交代予定をリセットしました")
            },
            onDismiss = onDismissClearInning
        )
    }

    if (showAddSubStepDialog) {
        QuickAddSubStepDialog(
            isTeeBall = isTeeBall,
            positions = positions,
            simulatorLineups = simulatorLineups.toList(),
            subSteps = subSteps.toList(),
            teamPlayers = teamPlayers,
            onAddSubStep = { subSteps.add(it) },
            onDismiss = onDismissAddSubStep,
            maxInnings = maxInnings
        )
    }

    activeIndexForPositionSelect?.let { activeIdx ->
        val activeOrder = activeIdx + 1
        val isStarterMode = selectedInningForPreview == "スタメン"
        val sourceList = if (isStarterMode) simulatorLineups.toList() else effectiveLineupsForPreview
        val targetLineup = sourceList.find { it.isStarter && it.battingOrder == activeOrder }
        if (targetLineup != null) {
            PositionSelectDialog(
                isStarterMode = isStarterMode,
                selectedInningForPreview = selectedInningForPreview,
                isTeeBall = isTeeBall,
                isTossBall = isTossBall,
                useDH = useDH,
                positions = positions,
                onSelectPosition = { pos ->
                    applyPositionSelection(
                        context = context,
                        pos = pos,
                        targetPlayerId = targetLineup.playerId,
                        isStarterMode = isStarterMode,
                        selectedInningForPreview = selectedInningForPreview,
                        simulatorLineups = simulatorLineups,
                        effectiveLineupsForPreview = effectiveLineupsForPreview,
                        onCommitInningEdit = onCommitInningEdit
                    )
                    onDismissPositionSelect()
                },
                onDismiss = onDismissPositionSelect
            )
        }
    }

    if (showClearAllStartersDialog) {
        ClearAllStartersConfirmDialog(
            onConfirm = onConfirmClearAllStarters,
            onDismiss = onDismissClearAllStarters
        )
    }
}

@Composable
internal fun EditPlanTitleDialog(
    titleText: String,
    onTitleTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "プラン名の変更",
        onDismiss = onDismiss,
        confirmText = "変更",
        onConfirm = onConfirm
    ) {
        OutlinedTextField(
            shape = AppInputFieldShape,
            value = titleText,
            onValueChange = onTitleTextChange,
            label = { Text("タイトル") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun ClearInningConfirmDialog(
    targetInning: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${targetInning}の交代予定をリセット") },
        text = { Text("${targetInning}に登録されている交代・守備変更をすべて取り消しますか？") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("リセット", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}

@Composable
internal fun PositionSelectDialog(
    isStarterMode: Boolean,
    selectedInningForPreview: String,
    isTeeBall: Boolean,
    isTossBall: Boolean,
    useDH: Boolean,
    positions: List<String>,
    onSelectPosition: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val benchOptions = if (isStarterMode) listOf("未設定", "控え", "休み") else listOf("未設定", "控え")
    val selectablePositions = when {
        isTeeBall -> PositionUtils.teeBallPositions + benchOptions
        isTossBall -> PositionUtils.tossBallPositions + benchOptions
        useDH -> (positions - "ピッチャー") + "ＤＨ" + benchOptions
        else -> positions + benchOptions
    }
    AppFormBottomSheet(
        title = if (isStarterMode) "守備位置の選択" else "${selectedInningForPreview}の守備位置を選択",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            selectablePositions.forEach { pos ->
                FlatSectionCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectPosition(pos) }
                ) {
                    Text(
                        text = when (pos) {
                            "未設定" -> "未設定（守備位置のみ空ける）"
                            "控え" -> "控えに戻す（スタメンから外す）"
                            "休み" -> "休み（欠席・スタメンから外す）"
                            else -> PositionUtils.toJapanese[pos] ?: pos
                        },
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
internal fun ClearAllStartersConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("スタメンをすべて未設定にしますか？") },
        text = { Text("現在配置されているスタメン全員を控えに戻し、全枠を未設定状態にします（休みの設定は維持されます）。") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("全員未設定にする", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickAddSubStepDialog(
    isTeeBall: Boolean,
    positions: List<String>,
    simulatorLineups: List<GameLineup>,
    subSteps: List<SubStep>,
    teamPlayers: List<Player>,
    onAddSubStep: (SubStep) -> Unit,
    onDismiss: () -> Unit,
    maxInnings: Int = 9
) {
    var selectedInning by remember { mutableStateOf("1") }
    var subModeIndex by remember(isTeeBall) { mutableIntStateOf(if (isTeeBall) 1 else 0) } // 0: 投手交代, 1: 守備入れ替え, 2: 控え投入, 3: 詳細指定

    fun positionOf(player: Player, inningStr: String): String =
        getPositionAtInning(player, inningStr, simulatorLineups, subSteps)

    val currentPitcher = remember(selectedInning, simulatorLineups, subSteps.size) {
        teamPlayers.find { p -> positionOf(p, selectedInning) == "投" }
    }
    var newPitcherId by remember { mutableStateOf<Long?>(null) }
    var formerPitcherDestination by remember { mutableStateOf("控え") }

    val selectedRotationPlayerIds = remember { mutableStateListOf<Long>() }

    var selectedPlayerIdForSub by remember { mutableStateOf<Long?>(null) }
    var selectedNewPosition by remember { mutableStateOf(if (isTeeBall) "キャッチャー" else "ピッチャー") }

    val occupyingPlayer = remember(selectedPlayerIdForSub, selectedNewPosition, selectedInning, simulatorLineups, subSteps.size) {
        if (selectedPlayerIdForSub == null || selectedNewPosition == "控え" || selectedNewPosition == "休み") {
            null
        } else {
            val targetPosShort = selectedNewPosition.toPositionShort()
            teamPlayers.find { p ->
                p.id != selectedPlayerIdForSub && positionOf(p, selectedInning) == targetPosShort
            }
        }
    }
    var swapOccupyingPlayer by remember { mutableStateOf(false) }
    LaunchedEffect(occupyingPlayer) { swapOccupyingPlayer = occupyingPlayer != null }

    AppFormBottomSheet(
        title = "交代・作戦のクイック登録",
        onDismiss = onDismiss,
        confirmText = "交代を追加",
        confirmEnabled = when (subModeIndex) {
            0 -> newPitcherId != null
            1 -> selectedRotationPlayerIds.size >= 2
            2 -> selectedPlayerIdForSub != null && selectedRotationPlayerIds.isNotEmpty()
            else -> selectedPlayerIdForSub != null
        },
        onConfirm = {
            val createdStep = buildQuickAddSubStep(
                subModeIndex = subModeIndex,
                selectedInning = selectedInning,
                teamPlayers = teamPlayers,
                currentPitcher = currentPitcher,
                newPitcherId = newPitcherId,
                formerPitcherDestination = formerPitcherDestination,
                selectedRotationPlayerIds = selectedRotationPlayerIds.toList(),
                selectedPlayerIdForSub = selectedPlayerIdForSub,
                selectedNewPosition = selectedNewPosition,
                occupyingPlayer = occupyingPlayer,
                swapOccupyingPlayer = swapOccupyingPlayer,
                getPosition = { p -> positionOf(p, selectedInning) }
            )
            if (createdStep != null) {
                onAddSubStep(createdStep)
            }
            onDismiss()
        },
        scrollable = false
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "タイミング (回):",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (inn in 1..maxInnings.coerceIn(1, 15)) {
                    FilterChip(
                        selected = selectedInning == inn.toString(),
                        onClick = {
                            selectedInning = inn.toString()
                            swapOccupyingPlayer = false
                            selectedRotationPlayerIds.clear()
                        },
                        label = { Text("${inn}回", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            ScrollableTabRow(
                selectedTabIndex = if (isTeeBall && subModeIndex > 0) subModeIndex - 1 else subModeIndex,
                edgePadding = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
            ) {
                if (!isTeeBall) {
                    Tab(selected = subModeIndex == 0, onClick = { subModeIndex = 0 }, text = { Text("投手交代", style = MaterialTheme.typography.labelSmall) })
                }
                Tab(selected = subModeIndex == 1, onClick = { subModeIndex = 1 }, text = { Text("守備ローテ", style = MaterialTheme.typography.labelSmall) })
                Tab(selected = subModeIndex == 2, onClick = { subModeIndex = 2 }, text = { Text("控え投入", style = MaterialTheme.typography.labelSmall) })
                Tab(selected = subModeIndex == 3, onClick = { subModeIndex = 3 }, text = { Text("詳細指定", style = MaterialTheme.typography.labelSmall) })
            }

            HorizontalDivider()

            when (subModeIndex) {
                0 -> PitcherChangeModeContent(
                    currentPitcher = currentPitcher,
                    positions = positions,
                    formerPitcherDestination = formerPitcherDestination,
                    onSelectDestination = { formerPitcherDestination = it },
                    teamPlayers = teamPlayers,
                    newPitcherId = newPitcherId,
                    onSelectNewPitcher = { newPitcherId = it },
                    getPosition = { p -> positionOf(p, selectedInning) }
                )
                1 -> FieldRotationModeContent(
                    teamPlayers = teamPlayers,
                    selectedRotationPlayerIds = selectedRotationPlayerIds,
                    onTogglePlayer = { pid ->
                        if (pid in selectedRotationPlayerIds) {
                            selectedRotationPlayerIds.remove(pid)
                        } else {
                            selectedRotationPlayerIds.add(pid)
                        }
                    },
                    getPosition = { p -> positionOf(p, selectedInning) }
                )
                2 -> BenchSubModeContent(
                    teamPlayers = teamPlayers,
                    selectedSubPlayerId = selectedPlayerIdForSub,
                    selectedOutPlayerId = selectedRotationPlayerIds.firstOrNull(),
                    onSelectSubPlayer = { selectedPlayerIdForSub = it },
                    onSelectOutPlayer = { pid ->
                        selectedRotationPlayerIds.clear()
                        selectedRotationPlayerIds.add(pid)
                    },
                    getPosition = { p -> positionOf(p, selectedInning) }
                )
                3 -> CustomSubModeContent(
                    teamPlayers = teamPlayers,
                    positions = positions,
                    selectedPlayerId = selectedPlayerIdForSub,
                    selectedNewPosition = selectedNewPosition,
                    onSelectPlayer = { selectedPlayerIdForSub = it },
                    onSelectPosition = { selectedNewPosition = it },
                    getPosition = { p -> positionOf(p, selectedInning) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PitcherChangeModeContent(
    currentPitcher: Player?,
    positions: List<String>,
    formerPitcherDestination: String,
    onSelectDestination: (String) -> Unit,
    teamPlayers: List<Player>,
    newPitcherId: Long?,
    onSelectNewPitcher: (Long) -> Unit,
    getPosition: (Player) -> String
) {
    Text(
        text = "降板前投手: ${currentPitcher?.name ?: "不明"} (投)",
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFD32F2F)
    )
    Text("前投手の移動先:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val destOptions = listOf("控え") + positions.filter { it != "ピッチャー" }
        destOptions.forEach { pos ->
            FilterChip(
                selected = formerPitcherDestination == pos,
                onClick = { onSelectDestination(pos) },
                label = { Text(pos.toPositionShort(), fontSize = 10.sp) },
                modifier = Modifier.height(28.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text("救援（新投手）を選択:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val candidateRelievers = teamPlayers.filter { p -> p.id != currentPitcher?.id }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .verticalScroll(rememberScrollState())
    ) {
        candidateRelievers.forEach { p ->
            val curPos = getPosition(p)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectNewPitcher(p.id) }
                    .background(if (newPitcherId == p.id) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(p.nameWithUniform, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("現在: $curPos", fontSize = 11.sp, color = Color.Gray)
            }
        }
    }
}

@Composable
private fun FieldRotationModeContent(
    teamPlayers: List<Player>,
    selectedRotationPlayerIds: List<Long>,
    onTogglePlayer: (Long) -> Unit,
    getPosition: (Player) -> String
) {
    Text("守備を循環変更する選手を順番にタップ (2名以上):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    Text("※ ①の選手が②の守備へ、②の選手が③の守備へ...と巡回します", fontSize = 10.sp, color = Color.Gray)

    val starterPlayers = teamPlayers.filter { p ->
        val pos = getPosition(p)
        pos != "控" && pos != "休"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .verticalScroll(rememberScrollState())
    ) {
        starterPlayers.forEach { p ->
            val curPos = getPosition(p)
            val selectedIdx = selectedRotationPlayerIds.indexOf(p.id)
            val isSelected = selectedIdx != -1

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onTogglePlayer(p.id) }
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${p.name} ($curPos)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (isSelected) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(20.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("${selectedIdx + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BenchSubModeContent(
    teamPlayers: List<Player>,
    selectedSubPlayerId: Long?,
    selectedOutPlayerId: Long?,
    onSelectSubPlayer: (Long) -> Unit,
    onSelectOutPlayer: (Long) -> Unit,
    getPosition: (Player) -> String
) {
    Text("投入する控え選手を選択:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val benchPlayers = teamPlayers.filter { p -> getPosition(p) == "控" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(70.dp)
            .verticalScroll(rememberScrollState())
    ) {
        benchPlayers.forEach { p ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSubPlayer(p.id) }
                    .background(if (selectedSubPlayerId == p.id) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(p.nameWithUniform, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("控え", fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
    Text("交代で退くスタメン選手:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val starters = teamPlayers.filter { p ->
        val pos = getPosition(p)
        pos != "控" && pos != "休"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(70.dp)
            .verticalScroll(rememberScrollState())
    ) {
        starters.forEach { p ->
            val pos = getPosition(p)
            val isSelectedOut = selectedOutPlayerId == p.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectOutPlayer(p.id) }
                    .background(if (isSelectedOut) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${p.name} ($pos)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("スタメン", fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomSubModeContent(
    teamPlayers: List<Player>,
    positions: List<String>,
    selectedPlayerId: Long?,
    selectedNewPosition: String,
    onSelectPlayer: (Long) -> Unit,
    onSelectPosition: (String) -> Unit,
    getPosition: (Player) -> String
) {
    Text("対象選手を選択:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .verticalScroll(rememberScrollState())
    ) {
        teamPlayers.forEach { p ->
            val curPos = getPosition(p)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPlayer(p.id) }
                    .background(if (selectedPlayerId == p.id) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(p.nameWithUniform, fontSize = 11.sp)
                Text("現在: $curPos", fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
    Text("変更後の守備:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        val allPosOptions = positions + "ＤＨ" + "控え" + "休み"
        allPosOptions.forEach { pos ->
            FilterChip(
                selected = selectedNewPosition == pos,
                onClick = { onSelectPosition(pos) },
                label = { Text(pos.toPositionShort(), fontSize = 10.sp) },
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

private fun getPositionAtInning(
    player: Player,
    inningStr: String,
    simulatorLineups: List<GameLineup>,
    subSteps: List<SubStep>
): String {
    val startLineup = simulatorLineups.find { it.playerId == player.id }
    var currentPos = startLineup?.position?.toPositionShort() ?: "控"
    val targetInning = inningStr.filter { it.isDigit() }.toIntOrNull() ?: 1
    val pastSteps = subSteps.filter { step ->
        val stepInning = step.inning.filter { it.isDigit() }.toIntOrNull() ?: 1
        stepInning < targetInning
    }.sortedBy { it.id }

    for (step in pastSteps) {
        val assignments = LineupSubstitutionLogic.parseSubStepAssignments(step.description)
        for (assign in assignments) {
            if (assign.playerName == player.name) {
                currentPos = assign.toPos
            }
        }
    }
    return currentPos
}

internal fun buildQuickAddSubStep(
    subModeIndex: Int,
    selectedInning: String,
    teamPlayers: List<Player>,
    currentPitcher: Player?,
    newPitcherId: Long?,
    formerPitcherDestination: String,
    selectedRotationPlayerIds: List<Long>,
    selectedPlayerIdForSub: Long?,
    selectedNewPosition: String,
    occupyingPlayer: Player?,
    swapOccupyingPlayer: Boolean,
    getPosition: (Player) -> String
): SubStep? {
    val stepId = System.currentTimeMillis()
    val inningLabel = "${selectedInning}回"
    return when (subModeIndex) {
        0 -> {
            val newP = teamPlayers.find { it.id == newPitcherId } ?: return null
            val newPPos = getPosition(newP)
            val oldP = currentPitcher
            val formerDestShort = formerPitcherDestination.toPositionShort()

            val desc = if (oldP != null) {
                if (formerDestShort == "控" || formerDestShort == "休") {
                    "投手交代: ${oldP.name} (投→控) ➡ ${newP.name} ($newPPos→投)"
                } else {
                    val formerPosPlayer = teamPlayers.find { p ->
                        p.id != oldP.id && p.id != newP.id && getPosition(p) == formerDestShort
                    }
                    if (formerPosPlayer != null) {
                        "投手交代: ${oldP.name} (投→$formerDestShort) ➡ ${newP.name} ($newPPos→投) ➡ ${formerPosPlayer.name} ($formerDestShort→控)"
                    } else {
                        "投手交代: ${oldP.name} (投→$formerDestShort) ➡ ${newP.name} ($newPPos→投)"
                    }
                }
            } else {
                "投手交代: ${newP.name} ($newPPos→投)"
            }
            SubStep(
                id = stepId,
                inning = inningLabel,
                description = desc,
                playerId = newP.id,
                outPlayerId = oldP?.id,
                inPlayerId = newP.id
            )
        }
        1 -> {
            val selectedPlayers = selectedRotationPlayerIds.mapNotNull { pid -> teamPlayers.find { it.id == pid } }
            if (selectedPlayers.size < 2) return null
            val positionsAtInn = selectedPlayers.map { getPosition(it) }
            val descParts = selectedPlayers.mapIndexed { idx, p ->
                val fromPos = positionsAtInn[idx]
                val toPos = positionsAtInn[(idx + 1) % selectedPlayers.size]
                "${p.name} ($fromPos→$toPos)"
            }
            val desc = if (selectedPlayers.size == 2) {
                "守備変更: ${descParts[0]} ↔ ${descParts[1]}"
            } else {
                "守備ローテーション: " + descParts.joinToString(" ➡ ")
            }
            SubStep(id = stepId, inning = inningLabel, description = desc)
        }
        2 -> {
            val subP = teamPlayers.find { it.id == selectedPlayerIdForSub } ?: return null
            val outP = teamPlayers.find { it.id == selectedRotationPlayerIds.firstOrNull() } ?: return null
            val outPos = getPosition(outP)
            SubStep(
                id = stepId,
                inning = inningLabel,
                description = "交代: ${outP.name} ($outPos→控) ➡ ${subP.name} (控→$outPos)",
                playerId = subP.id,
                outPlayerId = outP.id,
                inPlayerId = subP.id
            )
        }
        3 -> {
            val p = teamPlayers.find { it.id == selectedPlayerIdForSub } ?: return null
            val currentPos = getPosition(p)
            val newPosShort = selectedNewPosition.toPositionShort()
            val desc = if (swapOccupyingPlayer && occupyingPlayer != null) {
                val occCurrentPos = getPosition(occupyingPlayer)
                "守備変更: ${p.name} ($currentPos→$newPosShort) ↔ ${occupyingPlayer.name} ($occCurrentPos→$currentPos)"
            } else {
                "${p.name}: $currentPos → $newPosShort"
            }
            SubStep(
                id = stepId,
                inning = inningLabel,
                description = desc,
                playerId = p.id,
                outPlayerId = if (swapOccupyingPlayer && occupyingPlayer != null) p.id else null,
                inPlayerId = if (swapOccupyingPlayer && occupyingPlayer != null) occupyingPlayer.id else null
            )
        }
        else -> null
    }
}
