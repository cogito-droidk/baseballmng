package com.example.baseballscoresheet.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.ui.PositionUtils

/**
 * イニング × 選手の守備・出場マトリクス表
 */
@Composable
fun InningSubstitutionMatrixCard(
    inningLabels: List<String>,
    rows: List<PlayerInningRow>,
    onSelectInningToEdit: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hScrollState = rememberScrollState()
    val nameColWidth = 104.dp
    val inningColWidth = 40.dp
    val countColWidth = 42.dp

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "イニング別 守備・出場表",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "回タップで編集",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 凡例
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "前イニングから変更",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "未出場",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ヘッダー行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "選手",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(nameColWidth)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScrollState),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    inningLabels.forEach { inning ->
                        Surface(
                            onClick = { onSelectInningToEdit(inning) },
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.width(inningColWidth)
                        ) {
                            Text(
                                text = inning,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "出場",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(countColWidth)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            if (rows.isEmpty()) {
                Text(
                    text = "表示対象の選手がいません",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 選手列（打順または控＋名前）
                            Row(
                                modifier = Modifier.width(nameColWidth),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val badgeText = when {
                                    row.initialBattingOrder > 0 -> "${row.initialBattingOrder}"
                                    row.isDhPitcher -> "投"
                                    row.isResting -> "休"
                                    else -> "控"
                                }
                                val badgeBg = when {
                                    row.initialBattingOrder > 0 || row.isDhPitcher ->
                                        MaterialTheme.colorScheme.primaryContainer
                                    else ->
                                        MaterialTheme.colorScheme.surfaceVariant
                                }
                                val badgeFg = when {
                                    row.initialBattingOrder > 0 || row.isDhPitcher ->
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    else ->
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeFg
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = row.player.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (row.initialBattingOrder > 0) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // イニングセル列
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(hScrollState),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                row.cells.forEach { cell ->
                                    val isDarkMatrix = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                                    val cellBg = if (cell.isStarter) {
                                        val base = PositionUtils.getPositionColor(cell.positionFull)
                                        if (isDarkMatrix) {
                                            androidx.compose.ui.graphics.lerp(base, Color(0xFF0F172A), if (cell.isChangedFromPrev) 0.55f else 0.70f)
                                        } else {
                                            if (cell.isChangedFromPrev) base else base.copy(alpha = 0.55f)
                                        }
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(
                                            alpha = if (cell.isChangedFromPrev) 0.9f else 0.4f
                                        )
                                    }
                                    val cellTextColor = if (cell.isStarter) {
                                        if (isDarkMatrix) Color(0xFFF1F5F9) else Color(0xFF0F172A)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    val borderMod = if (cell.isChangedFromPrev) {
                                        Modifier.border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                    } else {
                                        Modifier
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(inningColWidth)
                                            .height(26.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(cellBg)
                                            .then(borderMod)
                                            .clickable { onSelectInningToEdit(cell.inningLabel) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = cell.positionShort,
                                            fontSize = 10.sp,
                                            fontWeight = if (cell.isChangedFromPrev || cell.isStarter) FontWeight.Bold else FontWeight.Normal,
                                            color = cellTextColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            // 出場イニング数バッジ
                            val isUnplayed = row.activeInningCount == 0 && !row.isResting
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isUnplayed) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.width(countColWidth)
                            ) {
                                Text(
                                    text = "${row.activeInningCount}回",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUnplayed) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 交代タイムラインの各ステップカード（ポジション色付きバッジで視覚化）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubstitutionTimelineStepCard(
    step: SubStep,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val assignments = LineupSubstitutionLogic.parseSubStepAssignments(step.description)
    val isPitcherSub = step.description.contains("投手")
    val isPositionSwap = step.description.contains("守備変更") || step.description.contains("守備ローテーション")
    val iconStr = when {
        isPitcherSub -> "投"
        isPositionSwap -> "守"
        else -> "交"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = iconStr, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))

            if (assignments.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    assignments.forEach { assign ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = assign.playerName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                PositionMiniBadge(posShort = assign.fromPos)
                                Text(
                                    text = "→",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                PositionMiniBadge(posShort = assign.toPos)
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = step.description,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "削除",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PositionMiniBadge(posShort: String) {
    val isDarkBadge = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
    val isBench = posShort == "控" || posShort == "休"
    val bg = if (isBench) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    } else {
        val base = PositionUtils.getPositionColor(posShort)
        if (isDarkBadge) androidx.compose.ui.graphics.lerp(base, Color(0xFF0F172A), 0.55f) else base
    }
    val fg = when {
        isBench -> MaterialTheme.colorScheme.onSurfaceVariant
        isDarkBadge -> Color(0xFFF1F5F9)
        else -> Color(0xFF0F172A)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = posShort,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

/**
 * 交代タイムラインのイニング見出し行
 */
@Composable
fun SubstitutionInningHeader(
    inning: String,
    onEditInning: () -> Unit,
    onClearInning: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = inning.filter { it.isDigit() }.ifEmpty { inning },
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${inning}の交代予定",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onEditInning,
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("守備図で編集", fontSize = 11.sp)
                }
                IconButton(
                    onClick = onClearInning,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "${inning}をクリア",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
