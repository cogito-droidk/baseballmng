package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.ui.components.NumberStepperRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.GameSetupRuleState
import com.example.baseballscoresheet.data.TournamentBattingOrderRule
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.data.TournamentTieBreakerDefault
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.NeutralTag

/**
 * 試合作成画面（GameSetupScreen）で適用中の試合ルールサマリー表示と個別微調整を提供する折りたたみセクション。
 */
@Composable
internal fun GameSetupRulesSection(
    ruleState: GameSetupRuleState,
    appliedTournamentRuleName: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRuleStateChange: (GameSetupRuleState) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = "試合ルール（個別微調整可）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!appliedTournamentRuleName.isNullOrBlank()) {
                            NeutralTag(text = "大会ルール自動反映", accent = true)
                        }
                    }
                    Text(
                        text = TournamentRuleLogic.formatRuleSummary(ruleState),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = if (expanded) "ルール設定を閉じる" else "ルール設定を開く",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // 規定イニング数
                SetupRuleStepperRow(
                    label = "規定イニング数",
                    valueText = "${ruleState.maxInnings}回",
                    onDecrement = {
                        val next = (ruleState.maxInnings - 1).coerceAtLeast(TournamentRuleConfig.MIN_INNINGS)
                        onRuleStateChange(ruleState.copy(maxInnings = next))
                    },
                    onIncrement = {
                        val next = (ruleState.maxInnings + 1).coerceAtMost(TournamentRuleConfig.MAX_INNINGS)
                        onRuleStateChange(ruleState.copy(maxInnings = next))
                    }
                )

                // 試合制限時間
                SetupRuleStepperRow(
                    label = "試合制限時間",
                    valueText = "${ruleState.durationMinutes}分",
                    onDecrement = {
                        val nextDuration = (ruleState.durationMinutes - 5)
                            .coerceAtLeast(TournamentRuleConfig.MIN_DURATION_MINUTES)
                        val adjustedNoNew = ruleState.noNewInningMinutes?.coerceAtMost(nextDuration)
                        onRuleStateChange(
                            ruleState.copy(
                                durationMinutes = nextDuration,
                                noNewInningMinutes = adjustedNoNew
                            )
                        )
                    },
                    onIncrement = {
                        val nextDuration = (ruleState.durationMinutes + 5)
                            .coerceAtMost(TournamentRuleConfig.MAX_DURATION_MINUTES)
                        onRuleStateChange(ruleState.copy(durationMinutes = nextDuration))
                    }
                )

                // 新イニング突入不可ライン
                val noNewInning = ruleState.noNewInningMinutes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "新イニング突入不可ライン",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = noNewInning != null,
                        onCheckedChange = { enabled ->
                            val value = if (enabled) {
                                (ruleState.durationMinutes - 10)
                                    .coerceAtLeast(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES)
                            } else {
                                null
                            }
                            onRuleStateChange(ruleState.copy(noNewInningMinutes = value))
                        }
                    )
                }
                if (noNewInning != null) {
                    SetupRuleStepperRow(
                        label = "突入不可ライン（経過分）",
                        valueText = "${noNewInning}分",
                        onDecrement = {
                            val next = (noNewInning - 5)
                                .coerceAtLeast(TournamentRuleConfig.MIN_NO_NEW_INNING_MINUTES)
                            onRuleStateChange(ruleState.copy(noNewInningMinutes = next))
                        },
                        onIncrement = {
                            val next = (noNewInning + 5).coerceAtMost(ruleState.durationMinutes)
                            onRuleStateChange(ruleState.copy(noNewInningMinutes = next))
                        }
                    )
                }

                // 投手球数制限
                SetupRuleStepperRow(
                    label = "投手 警告球数（0でなし）",
                    valueText = if (ruleState.pitchLimitWarning > 0) "${ruleState.pitchLimitWarning}球" else "なし",
                    onDecrement = {
                        val next = (ruleState.pitchLimitWarning - 5).coerceAtLeast(0)
                        onRuleStateChange(ruleState.copy(pitchLimitWarning = next))
                    },
                    onIncrement = {
                        val next = (ruleState.pitchLimitWarning + 5)
                            .coerceAtMost(TournamentRuleConfig.MAX_PITCH_LIMIT)
                        val adjustedMax = if (ruleState.pitchLimitMax in 1 until next) next else ruleState.pitchLimitMax
                        onRuleStateChange(
                            ruleState.copy(
                                pitchLimitWarning = next,
                                pitchLimitMax = adjustedMax
                            )
                        )
                    }
                )
                SetupRuleStepperRow(
                    label = "投手 上限球数（0でなし）",
                    valueText = if (ruleState.pitchLimitMax > 0) "${ruleState.pitchLimitMax}球" else "なし",
                    onDecrement = {
                        val nextMax = (ruleState.pitchLimitMax - 5).coerceAtLeast(0)
                        val adjustedWarning = when {
                            nextMax == 0 -> 0
                            nextMax < ruleState.pitchLimitWarning -> nextMax
                            else -> ruleState.pitchLimitWarning
                        }
                        onRuleStateChange(
                            ruleState.copy(
                                pitchLimitWarning = adjustedWarning,
                                pitchLimitMax = nextMax
                            )
                        )
                    },
                    onIncrement = {
                        val nextMax = (ruleState.pitchLimitMax + 5)
                            .coerceAtMost(TournamentRuleConfig.MAX_PITCH_LIMIT)
                        onRuleStateChange(ruleState.copy(pitchLimitMax = nextMax))
                    }
                )

                // 得点交代ルール（0でなし）
                val currentRunsLimit = ruleState.effectiveChangeRuleRunsLimit ?: 0
                SetupRuleStepperRow(
                    label = "得点交代ルール（0でなし）",
                    valueText = if (currentRunsLimit > 0) "${currentRunsLimit}点交代" else "なし",
                    onDecrement = {
                        val next = (currentRunsLimit - 1).coerceAtLeast(0)
                        onRuleStateChange(
                            ruleState.copy(
                                changeRuleRunsLimit = next.takeIf { it > 0 },
                                changeRule5RunsEnabled = next == 5
                            )
                        )
                    },
                    onIncrement = {
                        val next = (currentRunsLimit + 1).coerceAtMost(TournamentRuleConfig.MAX_CHANGE_RULE_RUNS)
                        onRuleStateChange(
                            ruleState.copy(
                                changeRuleRunsLimit = next,
                                changeRule5RunsEnabled = next == 5
                            )
                        )
                    }
                )

                // 打者一巡で攻守交代
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "打者一巡で攻守交代",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = ruleState.batterAroundChangeEnabled,
                        onCheckedChange = {
                            onRuleStateChange(ruleState.copy(batterAroundChangeEnabled = it))
                        }
                    )
                }

                // 打順ルール（通常 / DH制 / 全員打ち）
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = "打順ルール",
                        style = MaterialTheme.typography.labelSmall,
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
                                selected = ruleState.battingOrderRule == orderRule,
                                onClick = {
                                    onRuleStateChange(ruleState.copy(battingOrderRule = orderRule))
                                },
                                label = { Text(orderRule.shortLabel, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                // タイブレーク既定方式
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = "タイブレーク既定方式",
                        style = MaterialTheme.typography.labelSmall,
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
                                selected = ruleState.tieBreakerDefault == tb,
                                onClick = {
                                    onRuleStateChange(ruleState.copy(tieBreakerDefault = tb))
                                },
                                label = { Text(tb.shortLabel, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Text(
                        text = "点差コールド規定",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        FilterChip(
                            selected = ruleState.mercyRules.isEmpty(),
                            onClick = { onRuleStateChange(ruleState.copy(mercyRules = emptyList())) },
                            label = { Text("なし", maxLines = 1, softWrap = false) }
                        )
                        com.example.baseballscoresheet.data.MercyRulePresets.ALL.forEach { (presetLabel, presetRules) ->
                            FilterChip(
                                selected = ruleState.mercyRules == presetRules,
                                onClick = { onRuleStateChange(ruleState.copy(mercyRules = presetRules)) },
                                label = { Text(presetLabel, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupRuleStepperRow(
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
        NumberStepperRow(
            valueText = valueText,
            onDecrement = onDecrement,
            onIncrement = onIncrement
        )
    }
}
