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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DivisionMultiSelectRow

internal data class PlayerFormInput(
    val name: String,
    val kana: String,
    val uniformNumberText: String,
    val grade: String,
    val isActive: Boolean,
    val excludeFromPractice: Boolean,
    val throwBat: String,
    val positions: List<String>,
    val divisionIds: List<Long>
)

private val playerGradeOptions = listOf(
    "6年", "5年", "4年", "3年", "2年", "1年",
    Player.GRADE_PRE_ENROLLED, "一般", "未設定"
)
private val playerThrowBatOptions = listOf("右投右打", "右投左打", "左投左打", "左投右打")

@Composable
internal fun PlayerEditDialog(
    editingPlayer: Player?,
    teamDivisions: List<TeamDivision>,
    initialDivisionFilterId: Long?,
    onConfirm: (PlayerFormInput) -> Unit,
    onDismiss: () -> Unit
) {
    var playerName by remember { mutableStateOf(editingPlayer?.name ?: "") }
    var playerKana by remember { mutableStateOf(editingPlayer?.kana ?: "") }
    var playerNum by remember {
        mutableStateOf(
            if (editingPlayer != null && editingPlayer.hasUniformNumber) {
                editingPlayer.defaultUniformNumber.toString()
            } else {
                ""
            }
        )
    }
    var playerGrade by remember { mutableStateOf(editingPlayer?.grade?.ifBlank { "6年" } ?: "6年") }
    var playerIsActive by remember { mutableStateOf(editingPlayer?.isActive ?: true) }
    var playerExcludeFromPractice by remember {
        mutableStateOf(editingPlayer?.excludeFromDefaultPractice ?: false)
    }
    var throwBat by remember { mutableStateOf(editingPlayer?.throwBat ?: "右投右打") }
    val selectedPositions = remember {
        mutableStateListOf<String>().apply {
            val pos = editingPlayer?.defaultPosition.orEmpty()
            if (pos.isNotBlank()) addAll(pos.split(","))
        }
    }
    val selectedDivisionIds = remember {
        mutableStateListOf<Long>().apply {
            if (editingPlayer != null) {
                addAll(editingPlayer.divisionIds)
            } else {
                initialDivisionFilterId?.let { add(it) }
            }
        }
    }
    val positionsList = PositionUtils.selectionList

    AppFormBottomSheet(
        title = if (editingPlayer != null) "選手情報の変更" else "選手登録",
        onDismiss = onDismiss,
        confirmText = if (editingPlayer != null) "変更" else "追加",
        confirmEnabled = playerName.isNotBlank(),
        onConfirm = {
            if (playerName.isNotBlank()) {
                onConfirm(
                    PlayerFormInput(
                        name = playerName,
                        kana = playerKana,
                        uniformNumberText = playerNum,
                        grade = playerGrade,
                        isActive = playerIsActive,
                        excludeFromPractice = playerExcludeFromPractice,
                        throwBat = throwBat,
                        positions = selectedPositions.toList(),
                        divisionIds = selectedDivisionIds.distinct()
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = playerName,
            onValueChange = { playerName = it },
            label = { Text("選手名 (例: 山田 太郎)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        OutlinedTextField(
            value = playerKana,
            onValueChange = { playerKana = it },
            label = { Text("ふりがな (例: やまだ たろう)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        OutlinedTextField(
            value = playerNum,
            onValueChange = { input ->
                playerNum = input.filter { it.isDigit() }
            },
            label = { Text("背番号 (空欄で背番号なし)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(AppSpacing.md))

        Text("学年", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            playerGradeOptions.forEach { g ->
                FilterChip(
                    selected = playerGrade == g,
                    onClick = {
                        playerGrade = g
                        if (g == Player.GRADE_PRE_ENROLLED) {
                            playerExcludeFromPractice = true
                        } else if (editingPlayer == null) {
                            playerExcludeFromPractice = false
                        }
                    },
                    label = {
                        Text(
                            text = g,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    playerIsActive = !playerIsActive
                    if (!playerIsActive) playerExcludeFromPractice = true
                }
                .padding(vertical = AppSpacing.xs)
        ) {
            Checkbox(
                checked = playerIsActive,
                onCheckedChange = { checked ->
                    playerIsActive = checked
                    if (!checked) playerExcludeFromPractice = true
                }
            )
            Column {
                Text(
                    text = "この年度でチームに在籍中",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "OFFにすると移行済・卒団扱いとなり、今後のスタメン・練習既定から外れます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (playerIsActive) 1f else 0.5f)
                .clickable(enabled = playerIsActive) {
                    playerExcludeFromPractice = !playerExcludeFromPractice
                }
                .padding(vertical = AppSpacing.xs)
        ) {
            Checkbox(
                checked = playerExcludeFromPractice || !playerIsActive,
                enabled = playerIsActive,
                onCheckedChange = { playerExcludeFromPractice = it }
            )
            Column {
                Text(
                    text = "練習メニューの既定参加から除外",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "未入団・スポット参加メンバー向け（練習画面で必要時のみ展開して選択）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.md))

        Text("得意ポジション (複数選択可)", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Column {
            positionsList.chunked(3).forEach { rowList ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    rowList.forEach { pos ->
                        FilterChip(
                            selected = selectedPositions.contains(pos),
                            onClick = {
                                if (selectedPositions.contains(pos)) {
                                    selectedPositions.remove(pos)
                                } else {
                                    selectedPositions.add(pos)
                                }
                            },
                            label = {
                                Text(
                                    text = PositionUtils.toJapanese[pos] ?: pos,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowList.size < 3) {
                        Spacer(modifier = Modifier.weight((3 - rowList.size).toFloat()))
                    }
                }
            }
        }

        if (teamDivisions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Text("所属部門・クラス（複数選択可）", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            DivisionMultiSelectRow(
                divisions = teamDivisions,
                selectedDivisionIds = selectedDivisionIds.toList(),
                onToggle = { divId ->
                    if (divId in selectedDivisionIds) {
                        selectedDivisionIds.remove(divId)
                    } else {
                        selectedDivisionIds.add(divId)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(AppSpacing.md))
        Text("利き腕・打席", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Column {
            playerThrowBatOptions.chunked(2).forEach { rowList ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    rowList.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { throwBat = option }
                                .padding(vertical = AppSpacing.xs)
                        ) {
                            RadioButton(
                                selected = (throwBat == option),
                                onClick = { throwBat = option }
                            )
                            Text(text = option, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerDeleteDialog(
    player: Player,
    selectedSeason: TeamSeason?,
    onRemoveFromSeason: (TeamSeason) -> Unit,
    onRequestPermanentDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${player.name} の除外・削除") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                if (selectedSeason != null && player.isActive) {
                    Text(
                        text = "「${selectedSeason.name}から外す」を選ぶと、この年度の名簿から移行済になります。他年度の名簿や過去の試合成績はそのまま残ります。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text(
                        text = "選手データを完全に削除すると、すべての年度の名簿から消去されます。",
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
            if (selectedSeason != null && player.isActive) {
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
internal fun PlayerPermanentDeleteDialog(
    player: Player,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${player.name} を全年度から完全削除") },
        text = {
            Text("${player.name} の選手データ本体を削除します。すべての年度の名簿から消え、過去試合の表示にも影響します。本当によろしいですか？")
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
