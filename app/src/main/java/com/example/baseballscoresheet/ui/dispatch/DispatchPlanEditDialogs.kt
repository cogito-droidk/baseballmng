package com.example.baseballscoresheet.ui.dispatch

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DispatchLogic
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.TeamVehicle
import com.example.baseballscoresheet.data.VehicleAssignment
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddRegisteredVehicleDialog(
    eligibleVehicles: List<TeamVehicle>,
    addedVehicleIds: Set<Long>,
    priorityVehicleIds: Set<Long>,
    coachesById: Map<Long, Coach>,
    playersById: Map<Long, Player>,
    onSelectVehicle: (TeamVehicle) -> Unit,
    onNavigateToVehicleManager: () -> Unit,
    onDismiss: () -> Unit
) {
    val sortedCandidates = remember(eligibleVehicles, addedVehicleIds, priorityVehicleIds) {
        eligibleVehicles
            .filter { it.id !in addedVehicleIds }
            .sortedWith(
                compareByDescending<TeamVehicle> { it.id in priorityVehicleIds }
                    .thenBy { it.name }
            )
    }

    AppFormBottomSheet(
        title = "配車する車両を選択",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        if (sortedCandidates.isEmpty()) {
            Text(
                text = if (eligibleVehicles.isEmpty()) {
                    "登録された車両がありません。車両マスタ管理から登録してください。"
                } else {
                    "登録済みの有効車両はすべて追加されています。"
                },
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                sortedCandidates.forEach { vehicle ->
                    val isPriority = vehicle.id in priorityVehicleIds
                    val drivers = DispatchLogic.resolveDriverCandidateNames(vehicle, coachesById)
                    val familyNames = vehicle.familyPlayerIds.mapNotNull { playersById[it]?.name }
                    FlatSectionCard(
                        onClick = { onSelectVehicle(vehicle) },
                        borderColor = if (isPriority) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(vehicle.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (isPriority) {
                                    NeutralTag(text = "当日候補", accent = true)
                                }
                            }
                            if (drivers.isNotEmpty()) {
                                Text(
                                    "運転候補: ${drivers.joinToString(" / ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (familyNames.isNotEmpty()) {
                                Text(
                                    "自動配置: ${familyNames.joinToString("、")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = {
                    onDismiss()
                    onNavigateToVehicleManager()
                }
            ) {
                Text("車両マスタ管理")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTempVehicleDialog(
    onAdd: (name: String, driver: String, overrideCapacity: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var tempName by remember { mutableStateOf("") }
    var tempDriver by remember { mutableStateOf("") }
    var overrideCapacity by remember { mutableStateOf<Int?>(null) }
    val defaultCapacity = 4
    val displayCapacity = overrideCapacity ?: defaultCapacity

    AppFormBottomSheet(
        title = "臨時車を追加",
        onDismiss = onDismiss,
        confirmText = "追加",
        onConfirm = { onAdd(tempName, tempDriver, overrideCapacity) },
        confirmEnabled = tempName.isNotBlank(),
        dismissText = "キャンセル"
    ) {
        OutlinedTextField(
            value = tempName,
            onValueChange = { tempName = it },
            label = { Text("車名（例: 臨時車1 / 鈴木車）", style = MaterialTheme.typography.bodyMedium) },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = tempDriver,
            onValueChange = { tempDriver = it },
            label = { Text("運転手名（任意）", style = MaterialTheme.typography.bodyMedium) },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("乗車定員（1〜8名）", style = MaterialTheme.typography.labelMedium)
                    if (overrideCapacity != null) {
                        Text(
                            text = "手動変更",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (overrideCapacity != null) {
                    TextButton(onClick = { overrideCapacity = null }) {
                        Text("戻す")
                    }
                }
            }
            com.example.baseballscoresheet.ui.components.NumberStepperRow(
                valueText = "${displayCapacity}名",
                onDecrement = {
                    val next = (displayCapacity - 1).coerceIn(
                        com.example.baseballscoresheet.data.DispatchLogic.MIN_TEMP_CAPACITY,
                        com.example.baseballscoresheet.data.DispatchLogic.MAX_TEMP_CAPACITY
                    )
                    overrideCapacity = if (next == defaultCapacity) null else next
                },
                onIncrement = {
                    val next = (displayCapacity + 1).coerceIn(
                        com.example.baseballscoresheet.data.DispatchLogic.MIN_TEMP_CAPACITY,
                        com.example.baseballscoresheet.data.DispatchLogic.MAX_TEMP_CAPACITY
                    )
                    overrideCapacity = if (next == defaultCapacity) null else next
                },
                canDecrement = displayCapacity > com.example.baseballscoresheet.data.DispatchLogic.MIN_TEMP_CAPACITY,
                canIncrement = displayCapacity < com.example.baseballscoresheet.data.DispatchLogic.MAX_TEMP_CAPACITY,
                decrementDescription = "定員を減らす",
                incrementDescription = "定員を増やす"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddGuestRiderDialog(
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var guestText by remember { mutableStateOf("") }

    AppFormBottomSheet(
        title = "同乗者を追加",
        onDismiss = onDismiss,
        confirmText = "追加",
        onConfirm = { onAdd(guestText) },
        confirmEnabled = guestText.isNotBlank(),
        dismissText = "キャンセル"
    ) {
        OutlinedTextField(
            value = guestText,
            onValueChange = { guestText = it },
            label = { Text("同乗者名（例: 田中母 / 弟）", style = MaterialTheme.typography.bodyMedium) },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditDriverNameDialog(
    assignment: VehicleAssignment,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var driverText by remember(assignment) { mutableStateOf(assignment.driverName) }

    AppFormBottomSheet(
        title = "${assignment.vehicleName} の運転手",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = { onSave(driverText) },
        dismissText = "キャンセル"
    ) {
        OutlinedTextField(
            value = driverText,
            onValueChange = { driverText = it },
            label = { Text("運転手名", style = MaterialTheme.typography.bodyMedium) },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SelectDispatchParticipantsDialog(
    eligiblePlayers: List<Player>,
    initialSelectedIds: Set<Long>,
    onConfirm: (Set<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var workingSet by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }

    AppFormBottomSheet(
        title = "当日参加選手を選択",
        onDismiss = onDismiss,
        confirmText = "反映",
        onConfirm = { onConfirm(workingSet) },
        dismissText = "キャンセル"
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            eligiblePlayers.forEach { p ->
                val selected = p.id in workingSet
                FilterChip(
                    selected = selected,
                    onClick = {
                        workingSet = if (selected) workingSet - p.id else workingSet + p.id
                    },
                    label = {
                        val grade = p.grade.takeIf { it.isNotBlank() }?.let { "($it)" }.orEmpty()
                        Text("${p.name}$grade", style = MaterialTheme.typography.labelSmall)
                    }
                )
            }
        }
    }
}
