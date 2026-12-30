package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.MercyRuleCondition
import com.example.baseballscoresheet.data.MercyRulePresets
import com.example.baseballscoresheet.theme.AppSpacing

private const val MAX_MERCY_RULE_CONDITIONS = 5

/**
 * 点差コールド規定の共通エディタ（#129）。
 * プリセットのワンタップ選択に加え、任意の回・任意の点差で複数条件を追加・削除できる。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MercyRulesEditorSection(
    mercyRules: List<MercyRuleCondition>,
    onChange: (List<MercyRuleCondition>) -> Unit,
    modifier: Modifier = Modifier,
    maxInnings: Int = 12
) {
    val maxMercyInning = (maxInnings - 1).coerceAtLeast(1)
    val usedInnings = mercyRules.map { it.inning }.toSet()
    val canAddMore = mercyRules.size < MAX_MERCY_RULE_CONDITIONS && usedInnings.size < maxMercyInning
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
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
                selected = mercyRules.isEmpty(),
                onClick = { onChange(emptyList()) },
                label = { Text("なし", maxLines = 1, softWrap = false) }
            )
            MercyRulePresets.ALL.forEach { (presetLabel, presetRules) ->
                FilterChip(
                    selected = mercyRules == presetRules,
                    onClick = { onChange(presetRules.sortedBy { it.inning }) },
                    label = { Text(presetLabel, maxLines = 1, softWrap = false) }
                )
            }
        }

        if (mercyRules.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                mercyRules.forEachIndexed { index, condition ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.sm, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "条件 ${index + 1}：${condition.inning}回 ${condition.runDiff}点差",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    NumberStepperRow(
                                        valueText = "${condition.inning}回",
                                        onDecrement = {
                                            val otherInnings = mercyRules.filterIndexed { i, _ -> i != index }.map { it.inning }.toSet()
                                            val next = (condition.inning - 1 downTo 1).firstOrNull { it !in otherInnings }
                                            if (next != null) {
                                                onChange(
                                                    mercyRules.toMutableList().apply {
                                                        set(index, condition.copy(inning = next))
                                                    }.sortedBy { it.inning }
                                                )
                                            }
                                        },
                                        onIncrement = {
                                            val otherInnings = mercyRules.filterIndexed { i, _ -> i != index }.map { it.inning }.toSet()
                                            val next = (condition.inning + 1..maxMercyInning).firstOrNull { it !in otherInnings }
                                            if (next != null) {
                                                onChange(
                                                    mercyRules.toMutableList().apply {
                                                        set(index, condition.copy(inning = next))
                                                    }.sortedBy { it.inning }
                                                )
                                            }
                                        }
                                    )
                                    NumberStepperRow(
                                        valueText = "${condition.runDiff}点差",
                                        onDecrement = {
                                            val next = (condition.runDiff - 1).coerceAtLeast(1)
                                            onChange(
                                                mercyRules.toMutableList().apply {
                                                    set(index, condition.copy(runDiff = next))
                                                }.sortedBy { it.inning }
                                            )
                                        },
                                        onIncrement = {
                                            val next = (condition.runDiff + 1).coerceAtMost(30)
                                            onChange(
                                                mercyRules.toMutableList().apply {
                                                    set(index, condition.copy(runDiff = next))
                                                }.sortedBy { it.inning }
                                            )
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onChange(mercyRules.filterIndexed { i, _ -> i != index }.sortedBy { it.inning })
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "条件${index + 1}を削除",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                val baseStart = (mercyRules.maxOfOrNull { it.inning } ?: 2) + 1
                val nextInning = (baseStart..maxMercyInning).firstOrNull { it !in usedInnings }
                    ?: (1..maxMercyInning).firstOrNull { it !in usedInnings }
                    ?: return@OutlinedButton
                val nextRunDiff = (mercyRules.minOfOrNull { it.runDiff } ?: 10).let {
                    if (mercyRules.isEmpty()) 10 else (it - 3).coerceAtLeast(1)
                }
                onChange((mercyRules + MercyRuleCondition(inning = nextInning, runDiff = nextRunDiff)).sortedBy { it.inning })
            },
            enabled = canAddMore,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.padding(end = 4.dp)
            )
            Text("カスタム条件を追加", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
