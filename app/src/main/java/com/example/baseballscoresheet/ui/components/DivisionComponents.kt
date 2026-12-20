package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * 部門・クラス一覧の共通フィルタバー。
 * 部門が1件も登録されていない場合は何も描画しない。
 */
@Composable
fun DivisionFilterBar(
    divisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    onDivisionSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    allLabel: String = "すべて"
) {
    if (divisions.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = selectedDivisionId == null,
            onClick = { onDivisionSelected(null) },
            label = { Text(allLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            modifier = Modifier.height(30.dp)
        )
        divisions.forEach { division ->
            FilterChip(
                selected = selectedDivisionId == division.id,
                onClick = { onDivisionSelected(division.id) },
                label = { Text(division.name, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                modifier = Modifier.height(30.dp)
            )
        }
    }
}

/**
 * 試合・オーダー案などの単一部門選択チップ行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DivisionSingleSelectRow(
    divisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    noneLabel: String = "全体・未設定"
) {
    if (divisions.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        FilterChip(
            selected = selectedDivisionId == null,
            onClick = { onSelect(null) },
            label = { Text(noneLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
        )
        divisions.forEach { division ->
            FilterChip(
                selected = selectedDivisionId == division.id,
                onClick = { onSelect(division.id) },
                label = { Text(division.name, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
            )
        }
    }
}

/**
 * 選手所属・練習計画の対象部門などの複数部門選択チップ行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DivisionMultiSelectRow(
    divisions: List<TeamDivision>,
    selectedDivisionIds: List<Long>,
    onToggle: (Long) -> Unit,
    modifier: Modifier = Modifier,
    showAllClearOption: Boolean = false,
    allClearLabel: String = "チーム全体",
    onClearAll: (() -> Unit)? = null
) {
    if (divisions.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        if (showAllClearOption && onClearAll != null) {
            FilterChip(
                selected = selectedDivisionIds.isEmpty(),
                onClick = onClearAll,
                label = { Text(allClearLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
            )
        }
        divisions.forEach { division ->
            val selected = division.id in selectedDivisionIds
            FilterChip(
                selected = selected,
                onClick = { onToggle(division.id) },
                label = { Text(division.name, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
            )
        }
    }
}

/**
 * カード内に表示する部門・クラスのニュートラルタグ（DESIGN.md 準拠）。
 * 他の NeutralTag と高さ・余白・文字スタイルを完全に揃える。
 */
@Composable
fun DivisionTagBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    if (label.isBlank()) return
    NeutralTag(
        text = label,
        modifier = modifier
    )
}

/**
 * 自チームの部門・クラス（Aチーム/Bチーム、高学年/低学年 等）を管理するダイアログ。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DivisionManageDialog(
    divisions: List<TeamDivision>,
    onAddDivision: (name: String, shortName: String) -> Unit,
    onUpdateDivision: (TeamDivision) -> Unit,
    onDeleteDivision: (Long) -> Unit,
    onApplyPreset: (List<Pair<String, String>>) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newShortName by remember { mutableStateOf("") }
    var editingDivision by remember { mutableStateOf<TeamDivision?>(null) }
    var editName by remember { mutableStateOf("") }
    var editShortName by remember { mutableStateOf("") }
    var deletingDivision by remember { mutableStateOf<TeamDivision?>(null) }

    AppFormBottomSheet(
        title = "部門・クラス管理",
        subtitle = "Aチーム・Bチームや高学年・低学年などを登録すると、選手・試合・成績・練習を一括管理＆絞り込みできます（選手は複数所属できます）。",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 定番プリセット一括追加
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "定番セットから追加",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    SeasonLogic.PRESET_DIVISION_SETS.forEach { (label, items) ->
                        OutlinedButton(
                            onClick = { onApplyPreset(items) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = AppSpacing.md,
                                vertical = AppSpacing.xs
                            )
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 新規追加フォーム
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = "部門を追加",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("部門名") },
                        placeholder = { Text("例: Aチーム") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = newShortName,
                        onValueChange = { newShortName = it },
                        label = { Text("短縮名") },
                        placeholder = { Text("例: A") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddDivision(trimmed, newShortName.trim())
                            newName = ""
                            newShortName = ""
                        }
                    },
                    enabled = newName.trim().isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(AppSpacing.xs))
                    Text("追加する")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 登録済み一覧
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "登録済みの部門（${divisions.size}件）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (divisions.isEmpty()) {
                    Text(
                        text = "まだ部門が登録されていません。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = AppSpacing.sm)
                    )
                } else {
                    divisions.forEach { div ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = div.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (div.shortName.isNotBlank() && div.shortName != div.name) {
                                        Text(
                                            text = "短縮名: ${div.shortName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingDivision = div
                                        editName = div.name
                                        editShortName = div.shortName
                                    }
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "編集",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { deletingDivision = div }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "削除",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 編集ダイアログ
    editingDivision?.let { target ->
        AppFormBottomSheet(
            title = "部門名を編集",
            onDismiss = { editingDivision = null },
            confirmText = "保存",
            confirmEnabled = editName.trim().isNotEmpty(),
            onConfirm = {
                val trimmed = editName.trim()
                if (trimmed.isNotEmpty()) {
                    onUpdateDivision(target.copy(name = trimmed, shortName = editShortName.trim()))
                    editingDivision = null
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("部門名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editShortName,
                    onValueChange = { editShortName = it },
                    label = { Text("短縮名（任意）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // 削除確認ダイアログ
    deletingDivision?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDivision = null },
            title = { Text("部門を削除しますか？") },
            text = {
                Text("「${target.name}」を削除します。選手・試合・練習データ自体は消えず、この部門タグのみ解除されます。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDivision(target.id)
                        deletingDivision = null
                    }
                ) {
                    Text("削除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDivision = null }) {
                    Text("キャンセル")
                }
            }
        )
    }
}
