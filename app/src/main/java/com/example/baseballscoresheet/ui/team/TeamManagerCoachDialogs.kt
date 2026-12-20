package com.example.baseballscoresheet.ui.team

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

internal data class CoachFormInput(
    val name: String,
    val role: String,
    val label: String,
    val isActive: Boolean,
    val excludeFromPractice: Boolean
)

private val coachRoleOptions = listOf(
    "代表", "監督", "外部コーチ", "背番号コーチ", "ヘッドコーチ", "助監督",
    "打撃コーチ", "守備走塁コーチ", "投手コーチ", "バッテリーコーチ",
    "父母コーチ", "コーチ", "顧問", "マネージャー"
)
private val coachLabelPresets = listOf(
    "6年父", "5年父", "4年父", "3年父", "2年父", "1年父",
    "6年", "5年", "4年", "3年", "2年", "1年", "OB", "外部"
)

@Composable
internal fun CoachEditDialog(
    editingCoach: Coach?,
    onConfirm: (CoachFormInput) -> Unit,
    onDismiss: () -> Unit
) {
    var coachName by remember { mutableStateOf(editingCoach?.name ?: "") }
    var coachRole by remember { mutableStateOf(editingCoach?.role ?: "コーチ") }
    var coachLabel by remember { mutableStateOf(editingCoach?.label ?: "") }
    var coachIsActive by remember { mutableStateOf(editingCoach?.isActive ?: true) }
    var coachExcludeFromPractice by remember {
        mutableStateOf(editingCoach?.excludeFromDefaultPractice ?: false)
    }

    AppFormBottomSheet(
        title = if (editingCoach != null) "指導者情報の編集" else "指導者・コーチの追加",
        onDismiss = onDismiss,
        confirmText = if (editingCoach != null) "変更" else "追加",
        confirmEnabled = coachName.isNotBlank(),
        onConfirm = {
            if (coachName.isNotBlank()) {
                onConfirm(
                    CoachFormInput(
                        name = coachName,
                        role = coachRole,
                        label = coachLabel,
                        isActive = coachIsActive,
                        excludeFromPractice = coachExcludeFromPractice
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = coachName,
            onValueChange = { coachName = it },
            label = { Text("氏名 (例: 山田 一郎)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Text("役職・担当", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(AppSpacing.xs))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            coachRoleOptions.forEach { role ->
                FilterChip(
                    selected = coachRole == role,
                    onClick = { coachRole = role },
                    label = {
                        Text(
                            text = role,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(AppSpacing.sm))
        OutlinedTextField(
            value = coachRole,
            onValueChange = { coachRole = it },
            label = { Text("役職を直接入力 (自由入力)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Text("ラベル・続柄（任意・並び順にも反映）", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            coachLabelPresets.forEach { preset ->
                FilterChip(
                    selected = coachLabel == preset,
                    onClick = {
                        coachLabel = if (coachLabel == preset) "" else preset
                    },
                    label = {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        OutlinedTextField(
            value = coachLabel,
            onValueChange = { coachLabel = it },
            label = { Text("ラベルを直接入力 (例: 4年父, 6年母, OB)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    coachIsActive = !coachIsActive
                    if (!coachIsActive) coachExcludeFromPractice = true
                }
                .padding(vertical = AppSpacing.xs)
        ) {
            Checkbox(
                checked = coachIsActive,
                onCheckedChange = { checked ->
                    coachIsActive = checked
                    if (!checked) coachExcludeFromPractice = true
                }
            )
            Column {
                Text(
                    text = "この年度でチームに在籍中",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "OFFにすると移行済・不在扱いとなり、練習既定から外れます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (coachIsActive) 1f else 0.5f)
                .clickable(enabled = coachIsActive) {
                    coachExcludeFromPractice = !coachExcludeFromPractice
                }
                .padding(vertical = AppSpacing.xs)
        ) {
            Checkbox(
                checked = coachExcludeFromPractice || !coachIsActive,
                enabled = coachIsActive,
                onCheckedChange = { coachExcludeFromPractice = it }
            )
            Column {
                Text(
                    text = "練習メニューの既定参加から除外",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "スポット参加の指導者向け（練習画面で必要時のみ追加）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun CoachDeleteDialog(
    coach: Coach,
    selectedSeason: TeamSeason?,
    onRemoveFromSeason: (TeamSeason) -> Unit,
    onRequestPermanentDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${coach.name} の除外・削除") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                if (selectedSeason != null && coach.isActive) {
                    Text(
                        text = "「${selectedSeason.name}から外す」を選ぶと、この年度では移行済・不在扱いになります。他年度の名簿はそのまま残ります。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text(
                        text = "指導者データを完全に削除すると、すべての年度の名簿から消去されます。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (selectedSeason != null) {
                    TextButton(
                        onClick = onRequestPermanentDelete,
                        contentPadding = PaddingValues(horizontal = 0.dp)
                    ) {
                        Text(
                            text = "全年度から完全に削除する...",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (selectedSeason != null && coach.isActive) {
                TextButton(onClick = { onRemoveFromSeason(selectedSeason) }) {
                    Text("${selectedSeason.name}から外す", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(onClick = onRequestPermanentDelete) {
                    Text("完全削除へ", color = MaterialTheme.colorScheme.error)
                }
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
internal fun CoachPermanentDeleteDialog(
    coach: Coach,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${coach.name} を全年度から完全削除") },
        text = {
            Text("${coach.name} (${coach.role}) の指導者データ本体を削除します。すべての年度の名簿から消去されます。本当によろしいですか？")
        },
        confirmButton = {
            TextButton(onClick = onConfirmDelete) {
                Text("完全に削除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}
