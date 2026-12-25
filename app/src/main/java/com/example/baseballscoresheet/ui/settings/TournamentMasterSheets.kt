package com.example.baseballscoresheet.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.TournamentBallFormat
import com.example.baseballscoresheet.data.TournamentBattingOrderRule
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.data.TournamentRulePreset
import com.example.baseballscoresheet.data.TournamentRulePresets
import com.example.baseballscoresheet.data.TournamentTieBreakerDefault
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.NeutralTag

private data class TournamentRuleEditTarget(
    val originalName: String?,
    val initialRule: TournamentRuleConfig,
    val hasExistingRule: Boolean
)

/**
 * 大会マスタ（大会名＋紐づく標準ルール一式）の一覧・追加・編集・削除を管理するボトムシート。
 */
@Composable
internal fun TournamentMasterManageSheet(
    tournaments: List<String>,
    rules: List<TournamentRuleConfig>,
    onDismiss: () -> Unit,
    onAddTournamentName: (String) -> Unit,
    onRenameTournament: (oldName: String, newName: String) -> Unit,
    onRemoveTournament: (String) -> Unit,
    onSaveTournamentRule: (rule: TournamentRuleConfig, oldTournamentName: String?) -> Unit,
    onClearTournamentRule: (String) -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var renamingItem by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf<TournamentRuleEditTarget?>(null) }

    fun submitQuickAdd() {
        val trimmed = inputText.trim()
        if (trimmed.isNotEmpty()) {
            onAddTournamentName(trimmed)
            inputText = ""
            Toast.makeText(context, "「$trimmed」を追加しました", Toast.LENGTH_SHORT).show()
        }
    }

    AppFormBottomSheet(
        title = "大会マスタの管理 (${tournaments.size}件)",
        subtitle = "大会ごとにルール一式を保存しておくと、試合作成時に大会名を選ぶだけで自動反映されます。",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 名前だけ素早く追加
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("例: 春季大会、市民リーグ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitQuickAdd() }),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = { submitQuickAdd() },
                    enabled = inputText.isNotBlank()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "大会名を追加")
                }
            }

            // 定番プリセットからルール付き大会を作成
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "定番プリセットから大会ルールを作成",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    TournamentRulePresets.ALL.forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val initial = TournamentRuleLogic.createRuleFromPreset(
                                    preset = preset,
                                    tournamentName = inputText.trim().ifEmpty { preset.defaultTournamentName }
                                )
                                editTarget = TournamentRuleEditTarget(
                                    originalName = null,
                                    initialRule = initial,
                                    hasExistingRule = false
                                )
                            },
                            label = {
                                Text(
                                    text = preset.displayName,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (tournaments.isEmpty()) {
                Text(
                    text = "登録済みの大会はありません。上の入力欄または定番プリセットから追加してください。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = AppSpacing.sm)
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    tournaments.forEach { name ->
                        val matchedRule = TournamentRuleLogic.findRuleForTournament(rules, name)
                        val isRenaming = renamingItem == name
                        TournamentMasterRow(
                            name = name,
                            rule = matchedRule,
                            isRenaming = isRenaming,
                            renameText = renameText,
                            onRenameTextChange = { renameText = it },
                            onStartRename = {
                                renamingItem = name
                                renameText = name
                            },
                            onConfirmRename = {
                                val trimmed = renameText.trim()
                                if (trimmed.isNotEmpty() && trimmed != name) {
                                    onRenameTournament(name, trimmed)
                                }
                                renamingItem = null
                            },
                            onCancelRename = { renamingItem = null },
                            onEditRule = {
                                editTarget = TournamentRuleEditTarget(
                                    originalName = name,
                                    initialRule = matchedRule ?: TournamentRuleConfig(tournamentName = name),
                                    hasExistingRule = matchedRule != null
                                )
                            },
                            onRemove = { onRemoveTournament(name) }
                        )
                    }
                }
            }
        }
    }

    editTarget?.let { target ->
        TournamentRuleEditSheet(
            target = target,
            onDismiss = { editTarget = null },
            onSave = { savedRule ->
                onSaveTournamentRule(savedRule, target.originalName)
                editTarget = null
                inputText = ""
                Toast.makeText(
                    context,
                    "「${savedRule.tournamentName}」の大会ルールを保存しました",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onClearRule = if (target.hasExistingRule && target.originalName != null) {
                {
                    onClearTournamentRule(target.originalName)
                    editTarget = null
                    Toast.makeText(
                        context,
                        "「${target.originalName}」のルール設定を解除しました",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun TournamentMasterRow(
    name: String,
    rule: TournamentRuleConfig?,
    isRenaming: Boolean,
    renameText: String,
    onRenameTextChange: (String) -> Unit,
    onStartRename: () -> Unit,
    onConfirmRename: () -> Unit,
    onCancelRename: () -> Unit,
    onEditRule: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isRenaming) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = onRenameTextChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirmRename() }),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onConfirmRename,
                    enabled = renameText.isNotBlank()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "保存",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onCancelRename) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "キャンセル"
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (rule != null) {
                        NeutralTag(text = "ルール設定済", accent = true)
                    } else {
                        NeutralTag(text = "ルール未設定")
                    }
                }

                if (rule != null) {
                    Text(
                        text = TournamentRuleLogic.formatRuleSummary(rule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onEditRule) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(if (rule != null) "ルール編集" else "ルール設定")
                    }
                    IconButton(
                        onClick = onStartRename,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "${name}の名前を変更",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "${name}を削除",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 1つの大会に紐づく標準ルール一式を編集するボトムシート。
 */
@Composable
private fun TournamentRuleEditSheet(
    target: TournamentRuleEditTarget,
    onDismiss: () -> Unit,
    onSave: (TournamentRuleConfig) -> Unit,
    onClearRule: (() -> Unit)? = null
) {
    var tournamentName by remember(target) { mutableStateOf(target.initialRule.tournamentName) }
    var maxInnings by remember(target) { mutableIntStateOf(target.initialRule.maxInnings) }
    var durationMinutes by remember(target) { mutableIntStateOf(target.initialRule.durationMinutes) }
    var noNewInningEnabled by remember(target) { mutableStateOf(target.initialRule.noNewInningMinutes != null) }
    var noNewInningMinutes by remember(target) {
        mutableIntStateOf(
            target.initialRule.noNewInningMinutes
                ?: (target.initialRule.durationMinutes - 10).coerceAtLeast(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES)
        )
    }
    var pitchLimitWarning by remember(target) { mutableIntStateOf(target.initialRule.pitchLimitWarning) }
    var pitchLimitMax by remember(target) { mutableIntStateOf(target.initialRule.pitchLimitMax) }
    var changeRule5RunsEnabled by remember(target) { mutableStateOf(target.initialRule.changeRule5RunsEnabled) }
    var battingOrderRule by remember(target) { mutableStateOf(target.initialRule.battingOrderRule) }
    var ballFormat by remember(target) { mutableStateOf(target.initialRule.ballFormat) }
    var tieBreakerDefault by remember(target) { mutableStateOf(target.initialRule.tieBreakerDefault) }

    fun applyPreset(preset: TournamentRulePreset) {
        val rule = preset.rule
        if (tournamentName.isBlank()) {
            tournamentName = preset.defaultTournamentName
        }
        maxInnings = rule.maxInnings
        durationMinutes = rule.durationMinutes
        noNewInningEnabled = rule.noNewInningMinutes != null
        noNewInningMinutes = rule.noNewInningMinutes
            ?: (rule.durationMinutes - 10).coerceAtLeast(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES)
        pitchLimitWarning = rule.pitchLimitWarning
        pitchLimitMax = rule.pitchLimitMax
        changeRule5RunsEnabled = rule.changeRule5RunsEnabled
        battingOrderRule = rule.battingOrderRule
        ballFormat = rule.ballFormat
        tieBreakerDefault = rule.tieBreakerDefault
    }

    val draftConfig = TournamentRuleLogic.sanitize(
        TournamentRuleConfig(
            tournamentName = tournamentName,
            maxInnings = maxInnings,
            durationMinutes = durationMinutes,
            noNewInningMinutes = if (noNewInningEnabled) noNewInningMinutes else null,
            pitchLimitWarning = pitchLimitWarning,
            pitchLimitMax = pitchLimitMax,
            changeRule5RunsEnabled = changeRule5RunsEnabled,
            battingOrderRule = battingOrderRule,
            ballFormat = ballFormat,
            tieBreakerDefault = tieBreakerDefault
        )
    )

    AppFormBottomSheet(
        title = if (target.originalName == null) "大会ルールの新規作成" else "大会ルール設定",
        subtitle = TournamentRuleLogic.formatRuleSummary(draftConfig),
        onDismiss = onDismiss,
        confirmText = "保存",
        confirmEnabled = tournamentName.isNotBlank(),
        onConfirm = { onSave(draftConfig) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 定番プリセットから一括入力
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "定番プリセットを適用",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    TournamentRulePresets.ALL.forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = { applyPreset(preset) },
                            label = { Text(preset.displayName, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tournamentName,
                onValueChange = { tournamentName = it },
                label = { Text("大会名") },
                placeholder = { Text("例: 春季大会、全日本学童予選") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // 試合形式（通常 / Tボール / トスボール）
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "試合形式",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    TournamentBallFormat.entries.forEach { format ->
                        FilterChip(
                            selected = ballFormat == format,
                            onClick = { ballFormat = format },
                            label = { Text(format.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            // 打順ルール（通常 / DH制 / 全員打ち）
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "打順ルール",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    TournamentBattingOrderRule.entries.forEach { orderRule ->
                        FilterChip(
                            selected = battingOrderRule == orderRule,
                            onClick = { battingOrderRule = orderRule },
                            label = { Text(orderRule.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 規定イニング数
            RuleStepperRow(
                label = "規定イニング数",
                valueText = "${maxInnings}回",
                onDecrement = {
                    if (maxInnings > TournamentRuleConfig.MIN_INNINGS) maxInnings -= 1
                },
                onIncrement = {
                    if (maxInnings < TournamentRuleConfig.MAX_INNINGS) maxInnings += 1
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                listOf(5, 6, 7, 9).forEach { innings ->
                    FilterChip(
                        selected = maxInnings == innings,
                        onClick = { maxInnings = innings },
                        label = { Text("${innings}回", maxLines = 1, softWrap = false) }
                    )
                }
            }

            // 試合制限時間
            RuleStepperRow(
                label = "試合制限時間",
                valueText = "${durationMinutes}分",
                onDecrement = {
                    durationMinutes = (durationMinutes - 10).coerceAtLeast(TournamentRuleConfig.MIN_DURATION_MINUTES)
                    if (noNewInningMinutes > durationMinutes) {
                        noNewInningMinutes = durationMinutes
                    }
                },
                onIncrement = {
                    durationMinutes = (durationMinutes + 10).coerceAtMost(TournamentRuleConfig.MAX_DURATION_MINUTES)
                }
            )

            // 新イニング突入不可ライン（任意）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "新イニング突入不可ライン",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "指定経過分以降は新しいイニングに入らない",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = noNewInningEnabled,
                    onCheckedChange = { enabled ->
                        noNewInningEnabled = enabled
                        if (enabled && noNewInningMinutes > durationMinutes) {
                            noNewInningMinutes = (durationMinutes - 10)
                                .coerceAtLeast(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES)
                        }
                    }
                )
            }
            if (noNewInningEnabled) {
                RuleStepperRow(
                    label = "突入不可ライン（経過分）",
                    valueText = "${noNewInningMinutes}分",
                    onDecrement = {
                        noNewInningMinutes = (noNewInningMinutes - 5)
                            .coerceAtLeast(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES)
                    },
                    onIncrement = {
                        noNewInningMinutes = (noNewInningMinutes + 5).coerceAtMost(durationMinutes)
                    }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 投手球数制限
            RuleStepperRow(
                label = "投手 警告球数（0でなし）",
                valueText = if (pitchLimitWarning > 0) "${pitchLimitWarning}球" else "なし",
                onDecrement = { pitchLimitWarning = (pitchLimitWarning - 5).coerceAtLeast(0) },
                onIncrement = {
                    val next = (pitchLimitWarning + 5).coerceAtMost(TournamentRuleConfig.MAX_PITCH_LIMIT)
                    pitchLimitWarning = next
                    if (pitchLimitMax in 1 until next) {
                        pitchLimitMax = next
                    }
                }
            )
            RuleStepperRow(
                label = "投手 上限球数（0でなし）",
                valueText = if (pitchLimitMax > 0) "${pitchLimitMax}球" else "なし",
                onDecrement = {
                    pitchLimitMax = (pitchLimitMax - 5).coerceAtLeast(0)
                    if (pitchLimitMax in 1 until pitchLimitWarning) {
                        pitchLimitWarning = pitchLimitMax
                    }
                },
                onIncrement = {
                    pitchLimitMax = (pitchLimitMax + 5).coerceAtMost(TournamentRuleConfig.MAX_PITCH_LIMIT)
                }
            )

            // 5点交代ルール
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "5点交代ルール",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "1イニング5得点で自動攻守交代を促す",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = changeRule5RunsEnabled,
                    onCheckedChange = { changeRule5RunsEnabled = it }
                )
            }

            // タイブレーク方式のデフォルト
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = "タイブレーク既定方式",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    TournamentTieBreakerDefault.entries.forEach { tb ->
                        FilterChip(
                            selected = tieBreakerDefault == tb,
                            onClick = { tieBreakerDefault = tb },
                            label = { Text(tb.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            if (onClearRule != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = onClearRule,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "この大会のルール紐づけを解除",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            OutlinedButton(
                onClick = onDecrement,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("−")
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = AppSpacing.xs)
            )
            OutlinedButton(
                onClick = onIncrement,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("＋")
            }
        }
    }
}
