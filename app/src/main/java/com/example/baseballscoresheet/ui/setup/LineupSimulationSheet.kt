package com.example.baseballscoresheet.ui.setup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.UiAnimationHelper

/**
 * 打順の期待得点シミュレーター（#41）ボトムシート。
 * - A/B 打順比較（基準(A)を保存し、現在の打順案(B)との期待得点差・得点分布を比較）
 * - 選手ごとの手動プリセット（自動 / 俊足型 / バランス型 / 長打型）切替
 * - 期待得点・A/B差分・得点分布バーの滑らかなアニメーション（アニメ無効時は即時反映）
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
    onSelectInnings: ((Int) -> Unit)? = null
) {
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

    AppFormBottomSheet(
        title = "期待得点シミュレーター",
        subtitle = "${innings}回想定・過去成績をもとに同じ条件で比較",
        onDismiss = onDismiss,
        confirmText = "再試算",
        onConfirm = onRerun,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            // 使い方1行ガイド
            Text(
                text = "① いまの打順を「案A」に保存 → ② 打順を入れ替えて比較（通算${LineupExpectedRunsSimulator.MIN_PA_FOR_PLAYER_PROFILE}打席以上は実成績、未満はチーム平均で試算）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // イニング数切替（少年野球の4〜7回想定）
            if (onSelectInnings != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "回数:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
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

            // 試算精度切替
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "精度:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    listOf(
                        LineupExpectedRunsSimulator.DEFAULT_SIMULATIONS to "標準 (3,000試合)",
                        LineupExpectedRunsSimulator.HIGH_SIMULATIONS to "じっくり (5,000試合)"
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
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("再試算", fontSize = 12.sp)
                }
            }

            // メイン結果カード（期待得点 & A/B比較）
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
                    if (isRunning) {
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
                                Text(
                                    text = "現在の打順 (案B) 期待得点",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = LineupExpectedRunsSimulator.formatRuns(animatedAvg.toDouble()),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = " 点 / ${result.innings}回",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${result.simulations}試合・${result.elapsedMillis}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // A/B 比較結果表示
                        if (comparison != null) {
                            val diff = animatedDiff.toDouble()
                            val diffColor = when {
                                diff > 0.01 -> Color(0xFF2E7D32)
                                diff < -0.01 -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "A/B 打順比較",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${LineupExpectedRunsSimulator.formatRunsShort(comparison.baseline.averageRuns)}点 → ${LineupExpectedRunsSimulator.formatRunsShort(comparison.candidate.averageRuns)}点",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "(${LineupExpectedRunsSimulator.formatDiff(diff)})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = diffColor
                                        )
                                    }
                                }
                            }
                        }

                        // A/B 保存・解除ボタン
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = onSaveBaseline,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("現在の打順を基準(A)として保存", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            if (baseline != null) {
                                OutlinedButton(
                                    onClick = onClearBaseline,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("基準をクリア", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            // 得点分布バー
            if (result != null && profiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (baseline != null) "得点分布（上: 案B / 下: 基準A）" else "得点分布（1試合あたり）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    DistributionBarRow(
                        label = "0点",
                        ratio = result.distribution.zero,
                        baselineRatio = baseline?.distribution?.zero,
                        color = MaterialTheme.colorScheme.outline,
                        animEnabled = animEnabled
                    )
                    DistributionBarRow(
                        label = "1〜2点",
                        ratio = result.distribution.oneToTwo,
                        baselineRatio = baseline?.distribution?.oneToTwo,
                        color = MaterialTheme.colorScheme.secondary,
                        animEnabled = animEnabled
                    )
                    DistributionBarRow(
                        label = "3〜5点",
                        ratio = result.distribution.threeToFive,
                        baselineRatio = baseline?.distribution?.threeToFive,
                        color = MaterialTheme.colorScheme.primary,
                        animEnabled = animEnabled
                    )
                    DistributionBarRow(
                        label = "6点以上",
                        ratio = result.distribution.sixPlus,
                        baselineRatio = baseline?.distribution?.sixPlus,
                        color = Color(0xFF2E7D32),
                        animEnabled = animEnabled
                    )
                }
            }

            HorizontalDivider()

            // 打順別の選手プロファイル＆プリセット手動割り当て
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "打順別データ・タイプ設定",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "※ 通算${LineupExpectedRunsSimulator.MIN_PA_FOR_PLAYER_PROFILE}打席未満はチーム平均を自動適用します",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (presetOverrides.isNotEmpty()) {
                    TextButton(
                        onClick = onResetPresets,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("すべて自動", fontSize = 11.sp)
                    }
                }
            }

            if (profiles.isEmpty()) {
                Text(
                    text = "スタメン選手が未登録です。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profiles.forEachIndexed { idx, profile ->
                        BatterProfilePresetRow(
                            order = idx + 1,
                            profile = profile,
                            selectedPreset = presetOverrides[profile.playerId],
                            onSelectPreset = { onPresetChange(profile.playerId, it) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DistributionBarRow(
    label: String,
    ratio: Double,
    baselineRatio: Double?,
    color: Color,
    animEnabled: Boolean
) {
    val animRatio by animateFloatAsState(
        targetValue = ratio.toFloat().coerceIn(0f, 1f),
        animationSpec = UiAnimationHelper.standardTween(
            if (animEnabled) UiAnimationHelper.DURATION_SIMULATOR_MS else 0
        ),
        label = "distBar_$label"
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.width(52.dp),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animRatio)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp))
                        .background(color)
                )
            }
            Text(
                text = LineupExpectedRunsSimulator.formatPercent(ratio),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(36.dp),
                maxLines = 1
            )
        }
        if (baselineRatio != null) {
            val baseF = baselineRatio.toFloat().coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Spacer(modifier = Modifier.width(52.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(baseF)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(color.copy(alpha = 0.42f))
                    )
                }
                Text(
                    text = LineupExpectedRunsSimulator.formatPercent(baselineRatio),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(36.dp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BatterProfilePresetRow(
    order: Int,
    profile: BatterRunProfile,
    selectedPreset: BatterProfilePreset?,
    onSelectPreset: (BatterProfilePreset?) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${order}番 ${profile.playerName}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = when (profile.source) {
                        BatterProfileSource.PLAYER_STATS -> MaterialTheme.colorScheme.primaryContainer
                        BatterProfileSource.TEAM_AVERAGE -> MaterialTheme.colorScheme.secondaryContainer
                        BatterProfileSource.PRESET -> MaterialTheme.colorScheme.tertiaryContainer
                    },
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (profile.source == BatterProfileSource.PLAYER_STATS) {
                            "${profile.source.label}(${profile.plateAppearances}打席)"
                        } else if (profile.source == BatterProfileSource.PRESET && profile.preset != null) {
                            profile.preset.label
                        } else {
                            "${profile.source.label}(${profile.plateAppearances}打席)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedPreset == null,
                    onClick = { onSelectPreset(null) },
                    label = { Text("自動", fontSize = 11.sp) },
                    modifier = Modifier.height(28.dp)
                )
                BatterProfilePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label, fontSize = 11.sp) },
                        modifier = Modifier.height(28.dp)
                    )
                }
            }
        }
    }
}
