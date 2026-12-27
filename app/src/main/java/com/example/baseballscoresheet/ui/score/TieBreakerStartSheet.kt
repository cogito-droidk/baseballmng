package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.TournamentTieBreakerDefault
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

/**
 * 規定イニング終了・同点時の案内およびタイブレーク開始（走者自動配置）ボトムシート（#51）。
 * - 「試合終了（引き分け・抽選）」／「通常延長」／「タイブレーク開始」を選択可能
 * - 無死一・二塁／一死満塁／任意打順開始のプリセット切替
 * - 大会マスタの既定設定がある場合は初期選択に自動反映
 * - 自動配置される走者のプレビュー表示
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TieBreakerStartSheet(
    inning: Int,
    isTop: Boolean,
    visitorAbbr: String,
    homeAbbr: String,
    visitorRuns: Int,
    homeRuns: Int,
    tournamentDefault: TournamentTieBreakerDefault,
    activeOrder: List<GameLineup>,
    players: List<Player>,
    currentBatterIndex: Int,
    isRegulationTiePrompt: Boolean,
    onStartTieBreaker: (preset: TieBreakerPreset, customStartBatterIndex: Int?, customInitialOuts: Int?) -> Unit,
    onContinueNormalExtra: () -> Unit,
    onFinishGame: () -> Unit,
    onDismiss: () -> Unit
) {
    val initialPreset = remember(tournamentDefault) {
        TieBreakerGuideLogic.defaultPresetForTournament(tournamentDefault)
    }
    var selectedPreset by remember(initialPreset) { mutableStateOf(initialPreset) }
    var customStartIdx by remember(currentBatterIndex, activeOrder.size) {
        mutableIntStateOf(currentBatterIndex.coerceIn(0, (activeOrder.size - 1).coerceAtLeast(0)))
    }
    var customInitialOuts by remember { mutableIntStateOf(0) }

    val effectiveStartIdx = if (selectedPreset == TieBreakerPreset.CUSTOM_ORDER) {
        customStartIdx
    } else {
        currentBatterIndex
    }
    val effectiveBases = selectedPreset.runnerBases
    val placements = remember(activeOrder, effectiveStartIdx, effectiveBases) {
        TieBreakerGuideLogic.computePlacements(activeOrder, effectiveStartIdx, effectiveBases)
    }
    val playerMap = remember(players) { players.associateBy { it.id } }

    val halfLabel = if (isTop) "表" else "裏"
    val title = if (isRegulationTiePrompt) {
        "規定イニング終了・同点"
    } else {
        "タイブレーク開始（走者配置）"
    }
    val subtitle = if (isRegulationTiePrompt) {
        "$visitorAbbr $visitorRuns - $homeRuns $homeAbbr（${inning}回${halfLabel}へ）"
    } else {
        "${inning}回${halfLabel}の自動配置走者を確認してください"
    }

    AppFormBottomSheet(
        title = title,
        subtitle = subtitle,
        onDismiss = if (isRegulationTiePrompt) onContinueNormalExtra else onDismiss,
        confirmText = "タイブレーク開始",
        onConfirm = {
            onStartTieBreaker(
                selectedPreset,
                if (selectedPreset == TieBreakerPreset.CUSTOM_ORDER) customStartIdx else null,
                if (selectedPreset == TieBreakerPreset.CUSTOM_ORDER) customInitialOuts else null
            )
        },
        dismissText = if (isRegulationTiePrompt) "通常延長で続ける" else "キャンセル"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            if (isRegulationTiePrompt) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "延長戦の進め方を選んでください",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onFinishGame,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(
                                text = "試合終了（引分・抽選）",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (tournamentDefault != TournamentTieBreakerDefault.NONE) {
                Text(
                    text = "大会ルール既定: ${tournamentDefault.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            // 方式プリセット選択
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "開始方式を選択",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                TieBreakerPreset.entries.forEach { preset ->
                    val isSelected = selectedPreset == preset
                    Card(
                        onClick = { selectedPreset = preset },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            }
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 任意打順開始時の調整コントロール
            if (selectedPreset == TieBreakerPreset.CUSTOM_ORDER && activeOrder.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "開始打順を選択",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeOrder.forEachIndexed { idx, lp ->
                            val pName = playerMap[lp.playerId]?.name ?: "選手"
                            val orderNum = if (lp.battingOrder > 0) lp.battingOrder else idx + 1
                            FilterChip(
                                selected = customStartIdx == idx,
                                onClick = { customStartIdx = idx },
                                label = { Text("${orderNum}番 $pName", fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.height(30.dp)
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("アウト数:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        FilterChip(
                            selected = customInitialOuts == 0,
                            onClick = { customInitialOuts = 0 },
                            label = { Text("無死", fontSize = 11.sp) },
                            modifier = Modifier.height(28.dp)
                        )
                        FilterChip(
                            selected = customInitialOuts == 1,
                            onClick = { customInitialOuts = 1 },
                            label = { Text("一死", fontSize = 11.sp) },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }
            }

            // 自動配置走者プレビュー
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "自動配置される走者（投手の非自責点として記録）",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (placements.isEmpty()) {
                        Text(
                            text = "打順データが不足しています",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            placements.forEach { placement ->
                                val baseLabel = when (placement.base) {
                                    1 -> "1塁"
                                    2 -> "2塁"
                                    3 -> "3塁"
                                    else -> "${placement.base}塁"
                                }
                                val name = playerMap[placement.playerId]?.name ?: "選手"
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "$baseLabel: ${placement.battingOrder}番 $name",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isRegulationTiePrompt) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onContinueNormalExtra,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("通常延長", fontSize = 12.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onStartTieBreaker(
                                selectedPreset,
                                if (selectedPreset == TieBreakerPreset.CUSTOM_ORDER) customStartIdx else null,
                                if (selectedPreset == TieBreakerPreset.CUSTOM_ORDER) customInitialOuts else null
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("TB開始", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
