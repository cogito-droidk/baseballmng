package com.example.baseballscoresheet.ui.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.AbilityGrade
import com.example.baseballscoresheet.data.BadgeTier
import com.example.baseballscoresheet.data.EvaluatedSpecialBadge
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PositiveConditionState
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.ui.PositionCategory
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.getMultiColorBrush
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import com.example.baseballscoresheet.ui.stats.AbilityGradeBadge
import com.example.baseballscoresheet.ui.toPositionShortMulti

/**
 * 選手一覧のゲーム風2列ロスターグリッド＆ポジティブ調子マーク表示セクション。
 */
@Composable
fun GameRosterContent(
    items: List<GameRosterCardItem>,
    scope: RosterStatsScope,
    onScopeSelected: (RosterStatsScope) -> Unit,
    onCardClick: (GameRosterCardItem) -> Unit,
    onEditPlayerClick: (Player) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // 上部バー: 選択年度 / 通算切替チップと件数表示
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RosterStatsScope.entries.forEach { option ->
                    FilterChip(
                        selected = scope == option,
                        onClick = { onScopeSelected(option) },
                        label = {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            Text(
                text = "${items.size}名",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }

        if (items.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.Groups,
                title = "表示する選手がいません",
                description = "フィルタ条件を変更するか、選手を登録してください。"
            )
        } else {
            val rows = remember(items) { items.chunked(2) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppSpacing.sm,
                    end = AppSpacing.sm,
                    top = AppSpacing.xs,
                    bottom = 80.dp
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                items(
                    items = rows,
                    key = { row -> row.joinToString("_") { it.player.id.toString() } }
                ) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        rowItems.forEach { item ->
                            GameRosterPlayerCard(
                                item = item,
                                onCardClick = { onCardClick(item) },
                                onEditClick = { onEditPlayerClick(item.player) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameRosterPlayerCard(
    item: GameRosterCardItem,
    onCardClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = item.player
    val radar = item.profile.radar
    val isDark = LocalIsDarkTheme.current
    val accentBrush = remember(player.defaultPosition) { player.getMultiColorBrush() }
    val posShort = remember(player.defaultPosition) { player.defaultPosition.toPositionShortMulti() }
    val primaryCategory = remember(player.defaultPosition) {
        val raw = player.defaultPosition.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val primary = PositionUtils.sortPositions(raw).firstOrNull().orEmpty()
        PositionUtils.getPositionCategory(primary)
    }

    val containerColor = if (player.isActive) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Card(
        modifier = modifier.clickable(onClick = onCardClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 上辺ポジション色アクセントライン
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(accentBrush)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // ヘッダー: 背番号・氏名・右上編集アイコン
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = player.uniformNumberDisplay,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (player.isActive) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (player.isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 右上の控えめな編集アイコンボタン
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onEditClick)
                            .semantics { contentDescription = "${player.name}を編集" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "選手を編集",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // 属性行: 学年・主ポジション・ポジティブ調子マーク
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (player.grade.isNotBlank()) {
                        CompactMetaPill(
                            text = player.grade,
                            bgColor = MaterialTheme.colorScheme.primaryContainer,
                            fgColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (posShort.isNotBlank() && posShort != "—") {
                        CompactMetaPill(
                            text = posShort,
                            bgColor = if (primaryCategory == PositionCategory.OTHER) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                primaryCategory.bgColor(isDark)
                            },
                            fgColor = if (primaryCategory == PositionCategory.OTHER) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                primaryCategory.textColor(isDark)
                            }
                        )
                    }
                    if (item.condition != PositiveConditionState.NORMAL) {
                        PositiveConditionChip(condition = item.condition)
                    }
                }

                // OVRスコア＆ランクバッジ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OVR ${radar.overallScore}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    AbilityGradeBadge(
                        grade = radar.overallGrade,
                        compact = true
                    )
                }

                // 簡易パラメータバー（ミート・パワー・走力・守備の4本）
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    CompactAbilityBarRow(label = "ミート", value = radar.contact)
                    CompactAbilityBarRow(label = "パワー", value = radar.power)
                    CompactAbilityBarRow(label = "走力", value = radar.speed)
                    CompactAbilityBarRow(label = "守備", value = radar.defense)
                }

                // 代表的な特殊能力バッジ（最大3件、金・銀・銅色分けチップ）
                if (item.featuredBadges.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item.featuredBadges.forEach { badge ->
                            CompactSpecialBadgeChip(badge = badge)
                        }
                    }
                } else {
                    Text(
                        text = "特能なし",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMetaPill(
    text: String,
    bgColor: Color,
    fgColor: Color
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bgColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

/**
 * ポジティブ限定「調子マーク」チップ。
 * RED_HOT -> 🔥絶好調、GOOD -> ✨好調、NORMAL は描画しない。
 */
@Composable
private fun PositiveConditionChip(
    condition: PositiveConditionState
) {
    val (bg, fg, border, text) = when (condition) {
        PositiveConditionState.RED_HOT -> ConditionChipStyle(
            bg = Color(0xFFFFEDD5),
            fg = Color(0xFFC2410C),
            border = Color(0xFFFB923C),
            text = "${condition.emoji}${condition.label}"
        )
        PositiveConditionState.GOOD -> ConditionChipStyle(
            bg = Color(0xFFFEF9C3),
            fg = Color(0xFF854D0E),
            border = Color(0xFFEAB308),
            text = "${condition.emoji}${condition.label}"
        )
        PositiveConditionState.NORMAL -> return
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

private data class ConditionChipStyle(
    val bg: Color,
    val fg: Color,
    val border: Color,
    val text: String
)

@Composable
private fun CompactAbilityBarRow(
    label: String,
    value: Int
) {
    val clamped = value.coerceIn(0, 99)
    val barColor = rosterGradeColor(AbilityGrade.fromScore(clamped))
    val animProgress = com.example.baseballscoresheet.ui.components.rememberOneShotProgress(
        playKey = "roster_gauge_$label",
        durationMillis = com.example.baseballscoresheet.ui.components.UiAnimationHelper.DURATION_ROSTER_GAUGE_MS
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(34.dp)
        )
        LinearProgressIndicator(
            progress = { (clamped / 99f) * animProgress },
            modifier = Modifier
                .weight(1f)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
        Text(
            text = clamped.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(18.dp)
        )
    }
}

@Composable
private fun CompactSpecialBadgeChip(
    badge: EvaluatedSpecialBadge
) {
    val (bg, fg, border) = rosterTierColors(badge.definition.tier)
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = badge.definition.name,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

private fun rosterGradeColor(grade: AbilityGrade): Color = when (grade) {
    AbilityGrade.S -> Color(0xFFD97706)
    AbilityGrade.A -> Color(0xFFDC2626)
    AbilityGrade.B -> Color(0xFFEA580C)
    AbilityGrade.C -> Color(0xFF2563EB)
    AbilityGrade.D -> Color(0xFF16A34A)
    AbilityGrade.E -> Color(0xFF64748B)
}

private fun rosterTierColors(tier: BadgeTier): Triple<Color, Color, Color> = when (tier) {
    BadgeTier.GOLD -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), Color(0xFFF59E0B))
    BadgeTier.SILVER -> Triple(Color(0xFFE0F2FE), Color(0xFF075985), Color(0xFF38BDF8))
    BadgeTier.BRONZE -> Triple(Color(0xFFF3E8FF), Color(0xFF6B21A8), Color(0xFFC084FC))
}
