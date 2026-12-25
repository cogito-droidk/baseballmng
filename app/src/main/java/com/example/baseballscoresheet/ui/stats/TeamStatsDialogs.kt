package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.CalendarDatePickerDialog


@Composable
internal fun CustomPeriodDialog(
    initialStart: String,
    initialEnd: String,
    onDismiss: () -> Unit,
    onApply: (String, String) -> Unit
) {
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }
    var pickingTarget by remember { mutableStateOf<String?>(null) }

    AppFormBottomSheet(
        title = "期間を指定",
        subtitle = "開始日・終了日をカレンダーから選択してください（片方のみの指定もできます）",
        onDismiss = onDismiss,
        confirmText = "適用",
        onConfirm = { onApply(start, end) }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            DateSelectorRow(
                label = "開始日",
                value = start,
                onPick = { pickingTarget = "start" },
                onClear = { start = "" }
            )
            DateSelectorRow(
                label = "終了日",
                value = end,
                onPick = { pickingTarget = "end" },
                onClear = { end = "" }
            )
        }
    }

    when (pickingTarget) {
        "start" -> CalendarDatePickerDialog(
            initialDate = start,
            onDateSelected = { start = it },
            onDismiss = { pickingTarget = null }
        )
        "end" -> CalendarDatePickerDialog(
            initialDate = end,
            onDateSelected = { end = it },
            onDismiss = { pickingTarget = null }
        )
    }
}

@Composable
internal fun DateSelectorRow(
    label: String,
    value: String,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        OutlinedButton(
            onClick = onPick,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = if (value.isNotBlank()) "$label: $value" else "$label を選択",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (value.isNotBlank()) {
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "${label}をクリア"
                )
            }
        }
    }
}

@Composable
internal fun StatsSettingsDialog(
    filter: StatsFilterConfig,
    defaultPeriod: StatsPeriodFilter,
    activePeriodLabel: String,
    customMetricCount: Int,
    hiddenCount: Int,
    manualGameCount: Int,
    qualifiedPaFactor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR,
    qualifiedInningsFactor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR,
    onQualificationFactorsChanged: (Double, Double) -> Unit = { _, _ -> },
    onGameTypeSelected: (StatsGameTypeFilter) -> Unit,
    onBaseInningsSelected: (Int) -> Unit,
    onEraRunBasisSelected: (EraRunBasis) -> Unit,
    onSelectDefaultPeriod: (StatsPeriodFilter) -> Unit,
    onOpenDisplayCustomize: () -> Unit,
    onOpenCustomMetrics: () -> Unit,
    onOpenManualGames: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "集計条件・表示設定",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text("戦績画面を開いたときの初期期間", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "画面を開いた際に最初に自動で選択される期間です（ホーム画面の戦績カードにも反映されます）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    StatsPeriodFilter.entries
                        .filter { it != StatsPeriodFilter.CUSTOM }
                        .forEach { period ->
                            FilterChip(
                                selected = defaultPeriod == period,
                                onClick = { onSelectDefaultPeriod(period) },
                                label = { Text(period.label) }
                            )
                        }
                }
                if (filter.period == StatsPeriodFilter.CUSTOM) {
                    OutlinedButton(
                        onClick = { onSelectDefaultPeriod(StatsPeriodFilter.CUSTOM) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("現在の期間指定（$activePeriodLabel）を初期期間にする")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OutlinedButton(
                onClick = onOpenDisplayCustomize,
                modifier = Modifier.fillMaxWidth()
            ) {
                val suffix = if (hiddenCount > 0) "（非表示 ${hiddenCount}項目）" else "（すべて表示中）"
                Text("表示項目をカスタマイズ$suffix")
            }

            OutlinedButton(
                onClick = onOpenCustomMetrics,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("カスタム成績指標を管理（${customMetricCount}件）")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("試合形式", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                StatsGameTypeFilter.entries.forEach { gt ->
                    FilterChip(
                        selected = filter.gameType == gt,
                        onClick = { onGameTypeSelected(gt) },
                        label = { Text(gt.label) }
                    )
                }
            }

            Text("投球イニング換算", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                listOf(5, 7, 9).forEach { innings ->
                    FilterChip(
                        selected = filter.baseInnings == innings,
                        onClick = { onBaseInningsSelected(innings) },
                        label = { Text("${innings}回") }
                    )
                }
            }

            Text("防御率の算出基準", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                EraRunBasis.entries.forEach { basis ->
                    FilterChip(
                        selected = filter.eraRunBasis == basis,
                        onClick = { onEraRunBasisSelected(basis) },
                        label = { Text(basis.label) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text("規定フィルタの係数", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "「試合数 × 係数」で打撃の規定打席・投球の規定投球回を算出します（0.1〜5.0）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                QualificationFactorInputSection(
                    label = "規定打席係数",
                    currentFactor = qualifiedPaFactor,
                    presets = listOf(0.5, 1.0, 1.5, 2.0, 3.1),
                    onFactorChanged = { newPa ->
                        onQualificationFactorsChanged(newPa, qualifiedInningsFactor)
                    }
                )
                QualificationFactorInputSection(
                    label = "規定投球回係数",
                    currentFactor = qualifiedInningsFactor,
                    presets = listOf(0.5, 1.0, 1.5, 2.0),
                    onFactorChanged = { newInnings ->
                        onQualificationFactorsChanged(qualifiedPaFactor, newInnings)
                    }
                )
            }

            if (manualGameCount > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = onOpenManualGames,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("手動・CSV登録データの管理（${manualGameCount}件）")
                }
            }
        }
    }
}

@Composable
private fun QualificationFactorInputSection(
    label: String,
    currentFactor: Double,
    presets: List<Double>,
    onFactorChanged: (Double) -> Unit
) {
    var inputText by remember(currentFactor) {
        mutableStateOf(formatFactorText(currentFactor))
    }

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            presets.forEach { preset ->
                val isSelected = kotlin.math.abs(currentFactor - preset) < 0.001
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        inputText = formatFactorText(preset)
                        onFactorChanged(preset)
                    },
                    label = { Text(formatFactorText(preset)) }
                )
            }
        }
        OutlinedTextField(
            value = inputText,
            onValueChange = { raw ->
                val filtered = sanitizeDecimalInput(raw)
                inputText = filtered
                val parsed = filtered.toDoubleOrNull()
                if (parsed != null && parsed > 0.0) {
                    val clamped = AppSettings.clampQualificationFactor(parsed)
                    if (kotlin.math.abs(clamped - currentFactor) >= 0.0001) {
                        onFactorChanged(clamped)
                    }
                }
            },
            singleLine = true,
            label = { Text("${label}（任意入力）") },
            suffix = { Text("倍") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun formatFactorText(value: Double): String {
    val rounded = kotlin.math.round(value * 100.0) / 100.0
    return if (rounded == rounded.toInt().toDouble()) {
        String.format(java.util.Locale.US, "%.1f", rounded)
    } else {
        rounded.toString().trimEnd('0').trimEnd('.')
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val sb = StringBuilder()
    var hasDot = false
    for (ch in raw) {
        when {
            ch.isDigit() -> sb.append(ch)
            ch == '.' && !hasDot -> {
                hasDot = true
                sb.append(ch)
            }
        }
    }
    return sb.toString().take(5)
}

@Composable
internal fun StatsDisplayCustomizeDialog(
    hiddenSummaryKeys: Set<String>,
    hiddenBattingKeys: Set<String>,
    hiddenPitchingKeys: Set<String>,
    onSave: (Set<String>, Set<String>, Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var draftSummary by remember(hiddenSummaryKeys) { mutableStateOf(hiddenSummaryKeys) }
    var draftBatting by remember(hiddenBattingKeys) { mutableStateOf(hiddenBattingKeys) }
    var draftPitching by remember(hiddenPitchingKeys) { mutableStateOf(hiddenPitchingKeys) }

    val summaryItems = remember {
        listOf(
            "record" to "チーム戦績（勝敗・得失点）",
            "recent" to "直近の試合一覧",
            "opponents" to "対戦チーム別成績一覧",
            "batting" to "チーム打撃成績サマリー",
            "pitching" to "チーム投球成績サマリー"
        )
    }
    val battingItems = remember {
        listOf("試合", "打席", "打数", "安打", "打率", "出塁", "長打", "OPS", "得点", "打点", "盗塁", "四球", "死球", "三振")
    }
    val pitchingItems = remember {
        listOf("登板", "投球回", "球数", "防御率", "WHIP", "失点", "被安", "奪三振", "与四球", "与死球")
    }

    AppFormBottomSheet(
        title = "表示項目のカスタマイズ",
        subtitle = "チェックを外した項目は一覧から非表示になります。",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = { onSave(draftSummary, draftBatting, draftPitching) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                listOf("サマリー", "打撃表", "投手表").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedSection == idx,
                        onClick = { selectedSection = idx },
                        label = { Text(label) }
                    )
                }
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                when (selectedSection) {
                    0 -> summaryItems.forEach { (key, label) ->
                        val visible = key !in draftSummary
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draftSummary = if (visible) draftSummary + key else draftSummary - key
                                }
                                .padding(vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = { checked ->
                                    draftSummary = if (checked) draftSummary - key else draftSummary + key
                                }
                            )
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    1 -> battingItems.forEach { key ->
                        val visible = key !in draftBatting
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draftBatting = if (visible) draftBatting + key else draftBatting - key
                                }
                                .padding(vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = { checked ->
                                    draftBatting = if (checked) draftBatting - key else draftBatting + key
                                }
                            )
                            Text(key, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    else -> pitchingItems.forEach { key ->
                        val visible = key !in draftPitching
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draftPitching = if (visible) draftPitching + key else draftPitching - key
                                }
                                .padding(vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = { checked ->
                                    draftPitching = if (checked) draftPitching - key else draftPitching + key
                                }
                            )
                            Text(key, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            TextButton(
                onClick = {
                    draftSummary = emptySet()
                    draftBatting = emptySet()
                    draftPitching = emptySet()
                }
            ) {
                Text("すべて表示に戻す")
            }
        }
    }
}

@Composable
internal fun RecentGamesLimitDialog(
    initialLimit: Int?,
    onApply: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var inputText by remember(initialLimit) {
        mutableStateOf(initialLimit?.toString() ?: "")
    }
    val parsedLimit = inputText.toIntOrNull()?.takeIf { it > 0 }
    val presets = listOf(3, 5, 10, 15, 20)

    AppFormBottomSheet(
        title = "直近の試合数を指定",
        subtitle = "対象期間の新しい試合から指定試合数のみ集計します（まとめCSVは除外）",
        onDismiss = onDismiss,
        confirmText = "適用",
        onConfirm = { parsedLimit?.let { onApply(it) } },
        confirmEnabled = parsedLimit != null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEach { n ->
                    FilterChip(
                        selected = parsedLimit == n,
                        onClick = { inputText = n.toString() },
                        label = { Text("${n}試合", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 32.dp)
                    )
                }
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { raw ->
                    inputText = raw.filter { it.isDigit() }.take(3)
                },
                label = { Text("試合数（1以上の整数）") },
                suffix = { Text("試合") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            if (initialLimit != null) {
                TextButton(
                    onClick = { onApply(null) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("制限を解除して全試合を表示")
                }
            }
        }
    }
}

@Composable
internal fun BatterQualificationDialog(
    initialFilter: BatterQualificationFilter,
    teamGames: Int,
    qualifiedPaFactor: Double = AppSettings.DEFAULT_QUALIFIED_PA_FACTOR,
    onApply: (BatterQualificationFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var minGamesText by remember(initialFilter) {
        mutableStateOf(
            if (initialFilter.mode == BatterQualificationFilter.Mode.CUSTOM) {
                initialFilter.minGames.toString()
            } else {
                "0"
            }
        )
    }
    var minPaText by remember(initialFilter) {
        mutableStateOf(
            if (initialFilter.mode == BatterQualificationFilter.Mode.CUSTOM) {
                initialFilter.minPa.toString()
            } else {
                "0"
            }
        )
    }
    val minGames = minGamesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val minPa = minPaText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val qualifiedPa = BatterQualificationFilter.qualifiedMinPa(teamGames, qualifiedPaFactor)

    AppFormBottomSheet(
        title = "打撃成績の絞り込み条件",
        subtitle = if (teamGames > 0) {
            "現在の対象試合数（${teamGames}試合）の規定打席は ${qualifiedPa}打席です"
        } else {
            "最小試合数・最小打席数の両方を満たす選手のみ表示します"
        },
        onDismiss = onDismiss,
        confirmText = "適用",
        onConfirm = {
            onApply(
                BatterQualificationFilter(
                    mode = BatterQualificationFilter.Mode.CUSTOM,
                    minGames = minGames,
                    minPa = minPa
                )
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            QualificationNumberInputSection(
                label = "最小試合数",
                unit = "試合以上",
                presets = listOf(0, 3, 5, 10, 20),
                textValue = minGamesText,
                parsedValue = minGames,
                onTextChange = { minGamesText = it }
            )
            QualificationNumberInputSection(
                label = "最小打席数",
                unit = "打席以上",
                presets = listOf(0, 3, 5, 10, 20),
                textValue = minPaText,
                parsedValue = minPa,
                onTextChange = { minPaText = it }
            )
            Text(
                text = "※ チーム合計の打撃成績には影響せず、個人一覧・率系グラフ・打撃エクスポートに反映されます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun PitcherQualificationDialog(
    initialFilter: PitcherQualificationFilter,
    teamGames: Int,
    qualifiedInningsFactor: Double = AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR,
    onApply: (PitcherQualificationFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var minGamesText by remember(initialFilter) {
        mutableStateOf(
            if (initialFilter.mode == PitcherQualificationFilter.Mode.CUSTOM) {
                initialFilter.minGames.toString()
            } else {
                "0"
            }
        )
    }
    var minInningsText by remember(initialFilter) {
        mutableStateOf(
            if (initialFilter.mode == PitcherQualificationFilter.Mode.CUSTOM) {
                initialFilter.minInnings.toString()
            } else {
                "0"
            }
        )
    }
    val minGames = minGamesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val minInnings = minInningsText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val qualifiedInningsLabel = PitcherQualificationFilter.formatOutsAsInnings(
        PitcherQualificationFilter.qualifiedMinOuts(teamGames, qualifiedInningsFactor)
    )

    AppFormBottomSheet(
        title = "投球成績の絞り込み条件",
        subtitle = if (teamGames > 0) {
            "現在の対象試合数（${teamGames}試合）の規定投球回は ${qualifiedInningsLabel}回です"
        } else {
            "最小登板数・最小投球回の両方を満たす投手のみ表示します"
        },
        onDismiss = onDismiss,
        confirmText = "適用",
        onConfirm = {
            onApply(
                PitcherQualificationFilter(
                    mode = PitcherQualificationFilter.Mode.CUSTOM,
                    minGames = minGames,
                    minInnings = minInnings
                )
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            QualificationNumberInputSection(
                label = "最小登板数",
                unit = "登板以上",
                presets = listOf(0, 3, 5, 10, 20),
                textValue = minGamesText,
                parsedValue = minGames,
                onTextChange = { minGamesText = it }
            )
            QualificationNumberInputSection(
                label = "最小投球回",
                unit = "回以上",
                presets = listOf(0, 3, 5, 10, 20),
                textValue = minInningsText,
                parsedValue = minInnings,
                onTextChange = { minInningsText = it }
            )
            Text(
                text = "※ チーム合計の投球成績には影響せず、個人一覧・投手グラフ・個人投球エクスポートに反映されます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QualificationNumberInputSection(
    label: String,
    unit: String,
    presets: List<Int>,
    textValue: String,
    parsedValue: Int,
    onTextChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { n ->
                FilterChip(
                    selected = parsedValue == n,
                    onClick = { onTextChange(n.toString()) },
                    label = {
                        Text(
                            text = if (n == 0) "指定なし" else "$n",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.heightIn(min = 32.dp)
                )
            }
        }
        OutlinedTextField(
            value = textValue,
            onValueChange = { raw ->
                onTextChange(raw.filter { it.isDigit() }.take(3))
            },
            suffix = { Text(unit) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
