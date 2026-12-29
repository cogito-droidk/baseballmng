package com.example.baseballscoresheet.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.BackupCategory
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BackupRestoreSheet(
    backup: AppBackupData,
    onConfirmRestore: (Set<BackupCategory>) -> Unit,
    onDismiss: () -> Unit
) {
    val exportedDateStr = remember(backup.exportedAt) {
        SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(backup.exportedAt))
    }
    val availableCategories = remember(backup) {
        val resolved = backup.resolvedCategories()
        BackupCategory.entries.filter { it in resolved }
    }
    var selectedCategories by remember(backup) {
        mutableStateOf(availableCategories.toSet())
    }

    AppFormBottomSheet(
        title = "バックアップから復元",
        onDismiss = onDismiss,
        confirmText = "選択項目を上書き復元（${selectedCategories.size}件）",
        confirmEnabled = selectedCategories.isNotEmpty(),
        onConfirm = { onConfirmRestore(selectedCategories) },
        dismissText = "キャンセル"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "チェックを入れた項目のみバックアップ内容で上書き復元されます。チェックを外した項目は現在のデータがそのまま残ります。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = "作成日時: $exportedDateStr",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = listOf(
                    "チーム: ${backup.teams.size}件 / 選手: ${backup.players.size}名 / コーチ: ${backup.coaches.size}名",
                    "シーズン: ${backup.teamSeasons.size}件 / 部門: ${backup.teamDivisions.size}件",
                    "出欠: ${backup.attendanceRecords.size}件 / 車両: ${backup.teamVehicles.size}台 / 配車: ${backup.dispatchPlans.size}件",
                    "練習計画: ${backup.practicePlans.size}件 / ドリルノート: ${backup.drillNotes.size}件",
                    "試合記録: ${backup.games.size}件 / スタメン案: ${backup.lineupPlans.size}件",
                    "審判履歴: ${backup.umpireHistories.size}件 / トーナメント表: ${backup.tournamentBoards?.size ?: 0}件"
                ).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall
            )
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "復元する項目を選択",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row {
                    TextButton(onClick = { selectedCategories = availableCategories.toSet() }) {
                        Text("すべて選択")
                    }
                    TextButton(onClick = { selectedCategories = emptySet() }) {
                        Text("解除")
                    }
                }
            }
            availableCategories.forEach { category ->
                val checked = category in selectedCategories
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedCategories = if (checked) {
                                selectedCategories - category
                            } else {
                                selectedCategories + category
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            selectedCategories = if (isChecked) {
                                selectedCategories + category
                            } else {
                                selectedCategories - category
                            }
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = category.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
