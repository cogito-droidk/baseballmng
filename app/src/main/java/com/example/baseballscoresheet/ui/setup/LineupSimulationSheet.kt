package com.example.baseballscoresheet.ui.setup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.StrikeAmber
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.UiAnimationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 打順の期待得点シミュレーター（3タブ構成：サマリー・比較 / ベスト3提案 / 選手データ）。
 * - 基準(A)と現在案(B)の A/B 比較
 * - スタメンメンバー固定でのベスト3打順自動探索＆ワンタップ適用（守備位置は維持）
 * - チーム平均基準値・通算3打席メーター・選手別6指標（単打/二塁/三塁/本塁/四死球/盗塁率）の可視化
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LineupSimulationSheet(
    innings: Int,
    simulations: Int,
    profiles: List<BatterRunProfile>,
    presetOverrides: Map<Long, BatterProfilePreset>,
    result: ExpectedRunsResult?,
    baseline: ExpectedRunsResult?,
    isRunning: Boolean,
    onSelectSimulations: (Int) -> Unit,
    onSaveBaseline: () -> Unit,
    onClearBaseline: () -> Unit,
    onPresetChange: (Long, BatterProfilePreset?) -> Unit,
    onResetPresets: () -> Unit,
    onRerun: () -> Unit,
    onDismiss: () -> Unit,
    onSelectInnings: ((Int) -> Unit)? = null,
    teamAverage: BatterRunProfile? = null,
    onApplyOrder: ((List<Long>) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=サマリー, 1=ベスト3, 2=選手データ
    var searchCandidateCount by rememberSaveable { mutableIntStateOf(120) }
    var isSearchingBest3 by remember { mutableStateOf(false) }
    var best3Results by remember(profiles, innings) { mutableStateOf<List<RankedLineupCandidate>>(emptyList()) }

    val animEnabled = UiAnimationHelper.areAnimatorsEnabled()
    val targetAvg = (result?.averageRuns ?: 0.0).toFloat()
    val animatedAvg by animateFloatAsState(
        targetValue = targetAvg,
        animationSpec = UiAnimationHelper.standardTween(
            if (animEnabled) UiAnimationHelper.DURATION_SIMULATOR_MS else 0
        ),
        label = "simAvgRuns"
    )
    val comparison = if (baseline != null && result != null) {
        ExpectedRunsComparison(baseline = baseline, candidate = result)
    } else null
    val targetDiff = (comparison?.diffRuns ?: 0.0).toFloat()
    val animatedDiff by animateFloatAsState(
        targetValue = targetDiff,
        animationSpec = UiAnimationHelper.standardTween(
            if (animEnabled) UiAnimationHelper.DURATION_SIMULATOR_MS else 0
        ),
        label = "simDiffRuns"
    )

    val realCount = remember(profiles) { profiles.count { it.source == BatterProfileSource.PLAYER_STATS } }
    val avgCount = remember(profiles) { profiles.count { it.source == BatterProfileSource.TEAM_AVERAGE } }
    val presetCount = remember(profiles) { profiles.count { it.source == BatterProfileSource.PRESET } }

    val summaryScrollState = rememberScrollState()
    val best3ScrollState = rememberScrollState()
    val playersScrollState = rememberScrollState()

    AppFormBottomSheet(
        title = "期待得点シミュレーター",
        subtitle = "${innings}回想定・過去成績をもとに同じ条件で比較",
        onDismiss = onDismiss,
        confirmText = "再試算",
        onConfirm = onRerun,
        dismissText = "閉じる",
        scrollable = false
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("サマリー", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("ベスト3提案", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("選手(${profiles.size})", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                )
            }

            val activeScrollState = when (selectedTab) {
                0 -> summaryScrollState
                1 -> best3ScrollState
                else -> playersScrollState
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .verticalScroll(activeScrollState)
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                when (selectedTab) {
                    0 -> SummaryComparisonTab(
                        innings = innings,
                        simulations = simulations,
                        profiles = profiles,
                        result = result,
                        comparison = comparison,
                        animatedAvg = animatedAvg,
                        animatedDiff = animatedDiff,
                        isRunning = isRunning,
                        realCount = realCount,
                        avgCount = avgCount,
                        presetCount = presetCount,
                        onSelectInnings = onSelectInnings,
                        onSelectSimulations = onSelectSimulations,
                        onSaveBaseline = onSaveBaseline,
                        onClearBaseline = onClearBaseline,
                        onRerun = onRerun,
                        onGoToBest3 = { selectedTab = 1 }
                    )

                    1 -> BestThreeOrdersTab(
                        profiles = profiles,
                        innings = innings,
                        candidateCount = searchCandidateCount,
                        isSearching = isSearchingBest3,
                        results = best3Results,
                        onSelectCandidateCount = { searchCandidateCount = it },
                        onRunSearch = {
                            if (profiles.size < 2 || isSearchingBest3) return@BestThreeOrdersTab
                            isSearchingBest3 = true
                            scope.launch {
                                val ranked = withContext(Dispatchers.Default) {
                                    LineupExpectedRunsSimulator.findBestLineups(
                                        battingOrder = profiles,
                                        innings = innings,
                                        candidateCount = searchCandidateCount,
                                        evalSimulations = 400,
                                        finalSimulations = simulations,
                                        seed = LineupExpectedRunsSimulator.DEFAULT_SEED
                                    )
                                }
                                best3Results = ranked
                                isSearchingBest3 = false
                            }
                        },
                        onApplyOrder = onApplyOrder
                    )

                    else -> PlayerProfilesDataTab(
                        profiles = profiles,
                        teamAverage = teamAverage,
                        presetOverrides = presetOverrides,
                        onPresetChange = onPresetChange,
                        onResetPresets = onResetPresets
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryComparisonTab(
    innings: Int,
    simulations: Int,
    profiles: List<BatterRunProfile>,
    result: ExpectedRunsResult?,
    comparison: ExpectedRunsComparison?,
    animatedAvg: Float,
    animatedDiff: Float,
    isRunning: Boolean,
    realCount: Int,
    avgCount: Int,
    presetCount: Int,
    onSelectInnings: ((Int) -> Unit)?,
    onSelectSimulations: (Int) -> Unit,
    onSaveBaseline: () -> Unit,
    onClearBaseline: () -> Unit,
    onRerun: () -> Unit,
    onGoToBest3: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "①「ベスト3提案」でおすすめ打順を自動探索できます。\n② 手動で比べる場合は今の打順を「案A」に保存して入れ替えます。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }

    if (onSelectInnings != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("回数:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            listOf(4, 5, 6, 7).forEach { inn ->
                FilterChip(
                    selected = innings == inn,
                    onClick = { onSelectInnings(inn) },
                    label = { Text("${inn}回", fontSize = 11.sp) },
                    modifier = Modifier.height(30.dp)
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("精度:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            listOf(
                LineupExpectedRunsSimulator.DEFAULT_SIMULATIONS to "標準 (3,000)",
                LineupExpectedRunsSimulator.HIGH_SIMULATIONS to "じっくり (5,000)"
            ).forEach { (count, label) ->
                FilterChip(
                    selected = simulations == count,
                    onClick = { onSelectSimulations(count) },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                    modifier = Modifier.height(30.dp)
                )
            }
        }
        TextButton(
            onClick = onRerun,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp)
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text("再試算", fontSize = 12.sp)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (result == null && isRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("試算中…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (result == null || profiles.isEmpty()) {
                Text(
                    text = "打順（スタメン）に選手を配置すると期待得点を試算できます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "現在の打順 平均得点",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = LineupExpectedRunsSimulator.formatRuns(animatedAvg.toDouble()),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = " 点 / 試合",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }
                    if (comparison != null) {
                        val diffPositive = animatedDiff >= 0f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (diffPositive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            )
                        ) {
                            Text(
                                text = "案A比 ${LineupExpectedRunsSimulator.formatDiff(animatedDiff.toDouble())}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (diffPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "※ 実成績 ${realCount}名・チーム平均 ${avgCount}名・プリセット ${presetCount}名（通算${LineupExpectedRunsSimulator.MIN_PA_FOR_PLAYER_PROFILE}打席基準）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DistributionBarRow("0点", result.distribution.zero, comparison?.baseline?.distribution?.zero, muted = true)
                    DistributionBarRow("1〜2点", result.distribution.oneToTwo, comparison?.baseline?.distribution?.oneToTwo)
                    DistributionBarRow("3〜5点", result.distribution.threeToFive, comparison?.baseline?.distribution?.threeToFive)
                    DistributionBarRow("6点以上", result.distribution.sixPlus, comparison?.baseline?.distribution?.sixPlus)
                }

                if (comparison != null) {
                    Text(
                        text = "打順の入れ替えでは ±0.1〜0.5点 程度の差が目安です",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (comparison != null) {
            OutlinedButton(
                onClick = onClearBaseline,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("案Aクリア", maxLines = 1)
            }
        } else {
            OutlinedButton(
                onClick = onSaveBaseline,
                enabled = result != null && !isRunning,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("案Aとして保存", maxLines = 1)
            }
        }
        Button(
            onClick = onGoToBest3,
            enabled = profiles.size >= 2,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text("ベスト3を探す →", maxLines = 1)
        }
    }
}

@Composable
private fun DistributionBarRow(
    label: String,
    ratio: Double,
    baselineRatio: Double?,
    muted: Boolean = false
) {
    val barColor = if (muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.width(48.dp)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio.toFloat().coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(99.dp))
                        .background(barColor)
                )
            }
            Text(
                text = LineupExpectedRunsSimulator.formatPercent(ratio),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                modifier = Modifier.width(34.dp)
            )
        }
        if (baselineRatio != null) {
            Text(
                text = "案A: ${LineupExpectedRunsSimulator.formatPercent(baselineRatio)}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 56.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BestThreeOrdersTab(
    profiles: List<BatterRunProfile>,
    innings: Int,
    candidateCount: Int,
    isSearching: Boolean,
    results: List<RankedLineupCandidate>,
    onSelectCandidateCount: (Int) -> Unit,
    onRunSearch: () -> Unit,
    onApplyOrder: ((List<Long>) -> Unit)?
) {
    val profileById = remember(profiles) { profiles.associateBy { it.playerId } }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "いまスタメンにいる${profiles.size}人そのままで、打順の並びを複数パターン試算して${innings}回想定の期待得点が高い上位3つを表示します（適用時は守備位置は固定されます）。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("探索パターン:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        listOf(120 to "標準 (120通り)", 300 to "じっくり (300通り)").forEach { (count, label) ->
            FilterChip(
                selected = candidateCount == count,
                onClick = { onSelectCandidateCount(count) },
                label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                modifier = Modifier.height(30.dp)
            )
        }
    }

    Button(
        onClick = onRunSearch,
        enabled = profiles.size >= 2 && !isSearching,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (isSearching) "ベスト3を探索中…" else "ベスト3を自動探索する")
    }

    if (isSearching) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    if (results.isEmpty() && !isSearching) {
        Text(
            text = "「ベスト3を自動探索する」を押すとおすすめ打順が表示されます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = AppSpacing.sm)
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            results.forEach { cand ->
                val isFirst = cand.rank == 1
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isFirst) 1.5.dp else 1.dp,
                        color = if (isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "${cand.rank}位",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isFirst) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "${LineupExpectedRunsSimulator.formatRuns(cand.averageRuns)}点",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "(${LineupExpectedRunsSimulator.formatDiff(cand.diffFromCurrent)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cand.diffFromCurrent >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                            if (onApplyOrder != null) {
                                OutlinedButton(
                                    onClick = { onApplyOrder(cand.playerIds) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("この打順を適用", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            cand.playerIds.forEachIndexed { idx, pid ->
                                val shortName = profileById[pid]?.playerName
                                    ?.split(Regex("[\\s　]+"))
                                    ?.firstOrNull()
                                    ?.take(4) ?: "選手"
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "${idx + 1}.$shortName",
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = cand.reason,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerProfilesDataTab(
    profiles: List<BatterRunProfile>,
    teamAverage: BatterRunProfile?,
    presetOverrides: Map<Long, BatterProfilePreset>,
    onPresetChange: (Long, BatterProfilePreset?) -> Unit,
    onResetPresets: () -> Unit
) {
    val threshold = LineupExpectedRunsSimulator.MIN_PA_FOR_PLAYER_PROFILE

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "基準：通算${threshold}打席以上で本人の実成績を使用します。\n${threshold}打席未満の選手はチーム平均値を自動補完します（手動プリセットで上書きも可）。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }

    if (teamAverage != null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "チーム平均値（補完の基準）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "合計 ${teamAverage.plateAppearances}打席",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SixRateGridRow(profile = teamAverage, highlightAverage = false)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusDotBadge("実成績(${threshold}〜)", MaterialTheme.colorScheme.primary)
            StatusDotBadge("チーム平均", StrikeAmber)
            StatusDotBadge("プリセット", MaterialTheme.colorScheme.tertiary)
        }
        if (presetOverrides.isNotEmpty()) {
            TextButton(
                onClick = onResetPresets,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("自動へ戻す", fontSize = 11.sp)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        profiles.forEachIndexed { idx, p ->
            val currentPreset = presetOverrides[p.playerId]
            val useAvg = p.source == BatterProfileSource.TEAM_AVERAGE
            val statusColor = when (p.source) {
                BatterProfileSource.PLAYER_STATS -> MaterialTheme.colorScheme.primary
                BatterProfileSource.TEAM_AVERAGE -> StrikeAmber
                BatterProfileSource.PRESET -> MaterialTheme.colorScheme.tertiary
            }
            val statusText = when (p.source) {
                BatterProfileSource.PLAYER_STATS -> "実成績"
                BatterProfileSource.TEAM_AVERAGE -> "チーム平均"
                BatterProfileSource.PRESET -> p.preset?.shortLabel ?: "プリセット"
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}番 ${p.playerName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusDotBadge(statusText, statusColor)
                    }

                    // 3打席ドットメーター
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(threshold) { dotIdx ->
                            val filled = dotIdx < p.plateAppearances
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            filled && p.plateAppearances >= threshold -> MaterialTheme.colorScheme.primary
                                            filled -> StrikeAmber
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        val paText = if (p.plateAppearances >= threshold) {
                            "通算 ${p.plateAppearances}打席"
                        } else {
                            "通算 ${p.plateAppearances} / ${threshold}打席（あと${threshold - p.plateAppearances}打席で実成績）"
                        }
                        Text(
                            text = paText,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SixRateGridRow(profile = p, highlightAverage = useAvg)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PresetMiniChip("自動", selected = currentPreset == null, modifier = Modifier.weight(1f)) {
                            onPresetChange(p.playerId, null)
                        }
                        PresetMiniChip("俊足", selected = currentPreset == BatterProfilePreset.SPEED, modifier = Modifier.weight(1f)) {
                            onPresetChange(p.playerId, BatterProfilePreset.SPEED)
                        }
                        PresetMiniChip("バランス", selected = currentPreset == BatterProfilePreset.BALANCED, modifier = Modifier.weight(1f)) {
                            onPresetChange(p.playerId, BatterProfilePreset.BALANCED)
                        }
                        PresetMiniChip("長打", selected = currentPreset == BatterProfilePreset.POWER, modifier = Modifier.weight(1f)) {
                            onPresetChange(p.playerId, BatterProfilePreset.POWER)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SixRateGridRow(
    profile: BatterRunProfile,
    highlightAverage: Boolean
) {
    val bgColor = if (highlightAverage) StrikeAmber.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow
    val borderColor = if (highlightAverage) StrikeAmber.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
    val items = listOf(
        "単打" to profile.singleRate,
        "二塁" to profile.doubleRate,
        "三塁" to profile.tripleRate,
        "本塁" to profile.homeRunRate,
        "四死球" to profile.walkRate,
        "盗塁" to profile.stealRate
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { (label, rate) ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = bgColor,
                border = BorderStroke(0.5.dp, borderColor),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = label,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = LineupExpectedRunsSimulator.formatPercent(rate),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusDotBadge(
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = "● $label",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun PresetMiniChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }
}
