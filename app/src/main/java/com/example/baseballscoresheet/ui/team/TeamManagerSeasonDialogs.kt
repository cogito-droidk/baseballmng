package com.example.baseballscoresheet.ui.team

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.BulkDivisionMode
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonCoach
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DivisionMultiSelectRow
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

internal data class CreateSeasonInput(
    val name: String,
    val fiscalYear: Int?,
    val startYearMonth: String? = null,
    val endYearMonth: String? = null,
    val copyFromSeasonId: Long?,
    val advanceGrades: Boolean,
    val deactivateGraduated: Boolean,
    val resetUniformNumbers: Boolean,
    val setAsCurrent: Boolean
)

internal data class BulkGradeInput(
    val targetGrade: String,
    val includePlayers: Boolean,
    val includeCoaches: Boolean,
    val setActive: Boolean?,
    val setExcludeFromDefaultPractice: Boolean
)

private val bulkGradeOptions = listOf(
    "6年", "5年", "4年", "3年", "2年", "1年", Player.GRADE_PRE_ENROLLED
)

@Composable
internal fun TeamEditDialog(
    initialName: String,
    initialAbbr: String,
    onConfirm: (name: String, abbr: String) -> Unit,
    onDismiss: () -> Unit
) {
    var teamName by remember { mutableStateOf(initialName) }
    var teamAbbr by remember { mutableStateOf(initialAbbr) }

    AppFormBottomSheet(
        title = "自チーム情報の編集",
        onDismiss = onDismiss,
        confirmText = "更新",
        confirmEnabled = teamName.isNotBlank(),
        onConfirm = {
            if (teamName.isNotBlank()) {
                onConfirm(teamName, teamAbbr)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            OutlinedTextField(
                value = teamName,
                onValueChange = { teamName = it },
                label = { Text("チーム名 (例: 桜ヶ丘ファイターズ)") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = teamAbbr,
                onValueChange = { teamAbbr = it },
                label = { Text("略称 (例: 桜丘)") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun OpponentTeamEditDialog(
    editingOpponent: Team?,
    onConfirm: (name: String, abbr: String) -> Unit,
    onDismiss: () -> Unit
) {
    var opponentName by remember { mutableStateOf(editingOpponent?.name ?: "") }
    var opponentAbbr by remember { mutableStateOf(editingOpponent?.abbreviation ?: "") }

    AppFormBottomSheet(
        title = if (editingOpponent != null) "相手チームの編集" else "相手チームの登録",
        onDismiss = onDismiss,
        confirmText = if (editingOpponent != null) "保存" else "登録",
        confirmEnabled = opponentName.isNotBlank(),
        onConfirm = {
            val trimmedName = opponentName.trim()
            if (trimmedName.isNotEmpty()) {
                val trimmedAbbr = opponentAbbr.trim().ifEmpty { trimmedName.take(3) }
                onConfirm(trimmedName, trimmedAbbr)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            OutlinedTextField(
                value = opponentName,
                onValueChange = { opponentName = it },
                label = { Text("チーム名 (例: 東町タイガース)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = opponentAbbr,
                onValueChange = { opponentAbbr = it },
                label = { Text("短縮名・略称 (例: 東町)") },
                supportingText = { Text("スコアボード等に表示されます（未入力時は先頭3文字）") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun OpponentTeamDeleteDialog(
    opponent: Team,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${opponent.name} の削除") },
        text = {
            Text("${opponent.name} を相手チーム一覧から削除します。\n過去の試合記録のチーム表示には影響する場合があります。本当によろしいですか？")
        },
        confirmButton = {
            TextButton(onClick = onConfirmDelete) {
                Text("削除", color = MaterialTheme.colorScheme.error)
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
internal fun SeasonManageDialog(
    teamSeasons: List<TeamSeason>,
    allSeasonPlayers: List<SeasonPlayer>,
    allSeasonCoaches: List<SeasonCoach>,
    onSetCurrentSeason: (TeamSeason) -> Unit,
    onEditSeasonClick: (TeamSeason) -> Unit,
    onDeleteSeasonClick: (TeamSeason) -> Unit,
    onCreateNewSeasonClick: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "年度の管理",
        subtitle = "「現在」に設定した年度が、試合設定・スタメン・練習メニュー作成時の既定名簿になります。",
        onDismiss = onDismiss,
        confirmText = "新年度を作成",
        onConfirm = onCreateNewSeasonClick,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            teamSeasons.forEach { season ->
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Text(
                                    text = season.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (season.isCurrent) {
                                    NeutralTag(text = "現在", dotColor = MaterialTheme.colorScheme.primary)
                                }
                            }
                            SeasonLogic.formatPeriodLabel(season)?.let { periodLabel ->
                                Text(
                                    text = "期間: $periodLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            val activeP = allSeasonPlayers.count { it.seasonId == season.id && it.isActive }
                            val activeC = allSeasonCoaches.count { it.seasonId == season.id && it.isActive }
                            Text(
                                text = "在籍: 選手 ${activeP}名 / 指導者 ${activeC}名",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!season.isCurrent) {
                                TextButton(onClick = { onSetCurrentSeason(season) }) {
                                    Text("現在に設定", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            IconButton(onClick = { onEditSeasonClick(season) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "年度を編集",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (teamSeasons.size > 1) {
                                IconButton(onClick = { onDeleteSeasonClick(season) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "年度を削除",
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
}

@Composable
private fun SeasonPeriodFields(
    startYearMonth: String,
    endYearMonth: String,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit
) {
    val periodError = SeasonLogic.validateSeasonPeriod(startYearMonth, endYearMonth)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(
            text = "対象期間（任意・空欄なら西暦年度の4月〜翌3月）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedTextField(
                value = startYearMonth,
                onValueChange = { input ->
                    onStartChange(input.filter { it.isDigit() || it == '-' || it == '/' }.take(7))
                },
                label = { Text("開始年月") },
                placeholder = { Text("2026-04") },
                singleLine = true,
                trailingIcon = if (startYearMonth.isNotEmpty()) {
                    {
                        IconButton(onClick = { onStartChange("") }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "開始年月をクリア")
                        }
                    }
                } else null,
                isError = periodError != null && startYearMonth.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = endYearMonth,
                onValueChange = { input ->
                    onEndChange(input.filter { it.isDigit() || it == '-' || it == '/' }.take(7))
                },
                label = { Text("終了年月") },
                placeholder = { Text("2027-03") },
                singleLine = true,
                trailingIcon = if (endYearMonth.isNotEmpty()) {
                    {
                        IconButton(onClick = { onEndChange("") }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "終了年月をクリア")
                        }
                    }
                } else null,
                isError = periodError != null && endYearMonth.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }
        if (periodError != null) {
            Text(
                text = periodError,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
internal fun SeasonEditDialog(
    season: TeamSeason,
    onConfirm: (TeamSeason) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(season.id) { mutableStateOf(season.name) }
    var fiscalYearText by remember(season.id) { mutableStateOf(season.fiscalYear?.toString().orEmpty()) }
    var startYearMonth by remember(season.id) { mutableStateOf(season.startYearMonth.orEmpty()) }
    var endYearMonth by remember(season.id) { mutableStateOf(season.endYearMonth.orEmpty()) }
    val periodError = SeasonLogic.validateSeasonPeriod(startYearMonth, endYearMonth)

    AppFormBottomSheet(
        title = "年度の編集",
        onDismiss = onDismiss,
        confirmText = "保存",
        confirmEnabled = name.isNotBlank() && periodError == null,
        onConfirm = {
            onConfirm(
                season.copy(
                    name = name.trim(),
                    fiscalYear = fiscalYearText.toIntOrNull(),
                    startYearMonth = SeasonLogic.normalizeYearMonthOrNull(startYearMonth),
                    endYearMonth = SeasonLogic.normalizeYearMonthOrNull(endYearMonth)
                )
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("年度名 (例: 2026年度)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = fiscalYearText,
                onValueChange = { input ->
                    fiscalYearText = input.filter { it.isDigit() }.take(4)
                },
                label = { Text("西暦年度（任意・例: 2026）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            SeasonPeriodFields(
                startYearMonth = startYearMonth,
                endYearMonth = endYearMonth,
                onStartChange = { startYearMonth = it },
                onEndChange = { endYearMonth = it }
            )
        }
    }
}

@Composable
internal fun CreateSeasonDialog(
    teamSeasons: List<TeamSeason>,
    defaultCopyFromSeasonId: Long?,
    onConfirm: (CreateSeasonInput) -> Unit,
    onDismiss: () -> Unit
) {
    val nextFy = remember(teamSeasons) {
        (teamSeasons.mapNotNull { it.fiscalYear }.maxOrNull() ?: SeasonLogic.currentFiscalYear()) + 1
    }
    var newSeasonName by remember { mutableStateOf(SeasonLogic.defaultSeasonName(nextFy)) }
    var newSeasonFiscalYear by remember { mutableStateOf(nextFy.toString()) }
    var startYearMonth by remember { mutableStateOf("") }
    var endYearMonth by remember { mutableStateOf("") }
    var copyFromSeasonId by remember { mutableStateOf(defaultCopyFromSeasonId) }
    var copyAdvanceGrades by remember { mutableStateOf(true) }
    var copyDeactivateGraduated by remember { mutableStateOf(true) }
    var copyResetUniforms by remember { mutableStateOf(false) }
    var setNewSeasonCurrent by remember { mutableStateOf(false) }
    val periodError = SeasonLogic.validateSeasonPeriod(startYearMonth, endYearMonth)

    AppFormBottomSheet(
        title = "新しい年度を作成",
        onDismiss = onDismiss,
        confirmText = "作成",
        confirmEnabled = newSeasonName.isNotBlank() && periodError == null,
        onConfirm = {
            onConfirm(
                CreateSeasonInput(
                    name = newSeasonName.trim(),
                    fiscalYear = newSeasonFiscalYear.toIntOrNull(),
                    startYearMonth = SeasonLogic.normalizeYearMonthOrNull(startYearMonth),
                    endYearMonth = SeasonLogic.normalizeYearMonthOrNull(endYearMonth),
                    copyFromSeasonId = copyFromSeasonId,
                    advanceGrades = copyAdvanceGrades,
                    deactivateGraduated = copyDeactivateGraduated,
                    resetUniformNumbers = copyResetUniforms,
                    setAsCurrent = setNewSeasonCurrent
                )
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            OutlinedTextField(
                value = newSeasonName,
                onValueChange = { newSeasonName = it },
                label = { Text("年度名 (例: 2027年度)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newSeasonFiscalYear,
                onValueChange = { input ->
                    newSeasonFiscalYear = input.filter { it.isDigit() }.take(4)
                },
                label = { Text("西暦年度（任意・例: 2027）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            SeasonPeriodFields(
                startYearMonth = startYearMonth,
                endYearMonth = endYearMonth,
                onStartChange = { startYearMonth = it },
                onEndChange = { endYearMonth = it }
            )

            if (teamSeasons.isNotEmpty()) {
                Text("メンバー引き継ぎ元", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(
                        selected = copyFromSeasonId == null,
                        onClick = { copyFromSeasonId = null },
                        label = { Text("引き継がない", style = MaterialTheme.typography.labelMedium) }
                    )
                    teamSeasons.forEach { s ->
                        FilterChip(
                            selected = copyFromSeasonId == s.id,
                            onClick = { copyFromSeasonId = s.id },
                            label = { Text(s.name, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            if (copyFromSeasonId != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { copyAdvanceGrades = !copyAdvanceGrades }
                ) {
                    Checkbox(checked = copyAdvanceGrades, onCheckedChange = { copyAdvanceGrades = it })
                    Text("学年とコーチの学年ラベルを1つ繰り上げる", style = MaterialTheme.typography.bodySmall)
                }
                if (copyAdvanceGrades) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { copyDeactivateGraduated = !copyDeactivateGraduated }
                    ) {
                        Checkbox(
                            checked = copyDeactivateGraduated,
                            onCheckedChange = { copyDeactivateGraduated = it }
                        )
                        Text("6年生・6年コーチは移行済（非在籍）にする", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { copyResetUniforms = !copyResetUniforms }
                ) {
                    Checkbox(checked = copyResetUniforms, onCheckedChange = { copyResetUniforms = it })
                    Text("背番号をリセットする（空欄から再設定）", style = MaterialTheme.typography.bodySmall)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { setNewSeasonCurrent = !setNewSeasonCurrent }
            ) {
                Checkbox(checked = setNewSeasonCurrent, onCheckedChange = { setNewSeasonCurrent = it })
                Text("作成後すぐに「現在の年度」に設定する", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun SeasonDeleteDialog(
    season: TeamSeason,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${season.name} の削除") },
        text = {
            Text("${season.name} の年度別名簿を削除します（選手・コーチ本体や過去の試合記録は残ります）。よろしいですか？")
        },
        confirmButton = {
            TextButton(onClick = onConfirmDelete) {
                Text("削除", color = MaterialTheme.colorScheme.error)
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
internal fun BulkGradeStatusDialog(
    selectedSeason: TeamSeason,
    players: List<Player>,
    coaches: List<Coach>,
    onConfirm: (BulkGradeInput) -> Unit,
    onDismiss: () -> Unit
) {
    var bulkTargetGrade by remember { mutableStateOf("4年") }
    var bulkIncludePlayers by remember { mutableStateOf(true) }
    var bulkIncludeCoaches by remember { mutableStateOf(true) }
    var bulkActionMode by remember { mutableIntStateOf(0) } // 0: 移行済(在籍OFF), 1: 練習既定のみOFF, 2: 在籍&練習既定ONに戻す

    val matchedPlayersCount = players.count { it.grade.trim() == bulkTargetGrade }
    val matchedCoachesCount = coaches.count { SeasonLogic.coachMatchesGrade(it.label, bulkTargetGrade) }

    AppFormBottomSheet(
        title = "学年で一括切替（${selectedSeason.name}）",
        subtitle = "年度途中の上位チーム移行などで、対象学年の選手・コーチをまとめて切り替えられます。",
        onDismiss = onDismiss,
        confirmText = "一括適用",
        confirmEnabled = (bulkIncludePlayers && matchedPlayersCount > 0) ||
            (bulkIncludeCoaches && matchedCoachesCount > 0),
        onConfirm = {
            val (setActive, setExclude) = when (bulkActionMode) {
                0 -> false to true
                1 -> null to true
                else -> true to false
            }
            onConfirm(
                BulkGradeInput(
                    targetGrade = bulkTargetGrade,
                    includePlayers = bulkIncludePlayers,
                    includeCoaches = bulkIncludeCoaches,
                    setActive = setActive,
                    setExcludeFromDefaultPractice = setExclude
                )
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Text("対象学年", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                bulkGradeOptions.forEach { g ->
                    FilterChip(
                        selected = bulkTargetGrade == g,
                        onClick = { bulkTargetGrade = g },
                        label = { Text(g, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            Text("対象メンバー", style = MaterialTheme.typography.labelMedium)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { bulkIncludePlayers = !bulkIncludePlayers }
            ) {
                Checkbox(checked = bulkIncludePlayers, onCheckedChange = { bulkIncludePlayers = it })
                Text("${bulkTargetGrade}の選手（${matchedPlayersCount}名）", style = MaterialTheme.typography.bodySmall)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { bulkIncludeCoaches = !bulkIncludeCoaches }
            ) {
                Checkbox(checked = bulkIncludeCoaches, onCheckedChange = { bulkIncludeCoaches = it })
                Text("${bulkTargetGrade}ラベルの指導者（${matchedCoachesCount}名）", style = MaterialTheme.typography.bodySmall)
            }

            Text("変更内容", style = MaterialTheme.typography.labelMedium)
            listOf(
                0 to "移行済にする（スタメン・練習既定から外す）",
                1 to "練習メニューの既定参加のみ外す（在籍は維持）",
                2 to "在籍中・練習既定ONに戻す"
            ).forEach { (mode, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { bulkActionMode = mode }
                ) {
                    RadioButton(selected = bulkActionMode == mode, onClick = { bulkActionMode = mode })
                    Text(label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
internal fun BulkDivisionDialog(
    selectedPlayerCount: Int,
    teamDivisions: List<TeamDivision>,
    onConfirm: (divisionIds: List<Long>, mode: BulkDivisionMode) -> Unit,
    onDismiss: () -> Unit
) {
    var bulkDivisionMode by remember { mutableStateOf(BulkDivisionMode.ADD) }
    val bulkSelectedDivisionIds = remember { mutableStateListOf<Long>() }

    val modeDescription = when (bulkDivisionMode) {
        BulkDivisionMode.ADD -> "選択した部門を、対象選手の現在の所属部門に追加します。"
        BulkDivisionMode.REPLACE -> "対象選手の所属部門を、選択した部門だけに置き換えます（未選択のまま適用すると全解除されます）。"
        BulkDivisionMode.REMOVE -> "選択した部門を、対象選手の所属部門から外します。"
    }
    val canApply = bulkDivisionMode == BulkDivisionMode.REPLACE || bulkSelectedDivisionIds.isNotEmpty()

    AppFormBottomSheet(
        title = "部門バッジを一括設定（${selectedPlayerCount}名）",
        onDismiss = onDismiss,
        confirmText = "適用する",
        confirmEnabled = canApply,
        onConfirm = {
            onConfirm(bulkSelectedDivisionIds.toList(), bulkDivisionMode)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text("適用方法", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    listOf(
                        BulkDivisionMode.ADD to "追加",
                        BulkDivisionMode.REPLACE to "上書き",
                        BulkDivisionMode.REMOVE to "解除"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = bulkDivisionMode == mode,
                            onClick = { bulkDivisionMode = mode },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                Text(
                    text = modeDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text("対象部門（複数選択可）", style = MaterialTheme.typography.labelMedium)
                DivisionMultiSelectRow(
                    divisions = teamDivisions,
                    selectedDivisionIds = bulkSelectedDivisionIds.toList(),
                    onToggle = { divId ->
                        if (divId in bulkSelectedDivisionIds) {
                            bulkSelectedDivisionIds.remove(divId)
                        } else {
                            bulkSelectedDivisionIds.add(divId)
                        }
                    }
                )
            }
        }
    }
}
