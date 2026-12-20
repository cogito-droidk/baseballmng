package com.example.baseballscoresheet.ui.attendance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.AttendanceStatsLogic
import com.example.baseballscoresheet.data.AttendanceStatus
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonCoach
import com.example.baseballscoresheet.data.SeasonPlayer
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.icons.outlined.BarChart

private enum class AttendanceTrendGranularity(val label: String) {
    EVENT("イベント別"),
    MONTHLY("月別")
}

private enum class AttendanceTargetGroup(val label: String) {
    PLAYERS("選手"),
    COACHES("指導者")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceChartsTab(
    records: List<AttendanceRecord>,
    players: List<Player>,
    coaches: List<Coach>,
    seasonPlayers: List<SeasonPlayer>,
    seasonCoaches: List<SeasonCoach>,
    fallbackSeasonId: Long?,
    selectedDivisionId: Long? = null,
    modifier: Modifier = Modifier,
    showShareDialog: Boolean = false,
    onDismissShareDialog: () -> Unit = {}
) {
    var targetGroup by rememberSaveable { mutableStateOf(AttendanceTargetGroup.PLAYERS) }
    var granularity by rememberSaveable { mutableStateOf(AttendanceTrendGranularity.EVENT) }
    var sortOrder by rememberSaveable { mutableStateOf(AttendanceStatsLogic.MemberSortOrder.RATE_DESC) }

    if (records.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateView(
                icon = Icons.Outlined.BarChart,
                title = "グラフ表示する出欠データがありません",
                description = "出欠を作成するか、調整さんCSVを取り込むと出席率や推移グラフが表示されます。"
            )
        }
        return
    }

    val overview = remember(
        records, players, coaches, seasonPlayers, seasonCoaches, fallbackSeasonId, selectedDivisionId
    ) {
        AttendanceStatsLogic.buildOverview(
            records = records,
            players = players,
            coaches = coaches,
            seasonPlayers = seasonPlayers,
            seasonCoaches = seasonCoaches,
            fallbackSeasonId = fallbackSeasonId,
            selectedDivisionId = selectedDivisionId
        )
    }

    val forCoach = targetGroup == AttendanceTargetGroup.COACHES
    val trendPoints = remember(
        records, players, coaches, seasonPlayers, seasonCoaches, fallbackSeasonId, selectedDivisionId, granularity, forCoach
    ) {
        when (granularity) {
            AttendanceTrendGranularity.EVENT -> AttendanceStatsLogic.buildEventTrend(
                records = records,
                players = players,
                coaches = coaches,
                seasonPlayers = seasonPlayers,
                seasonCoaches = seasonCoaches,
                fallbackSeasonId = fallbackSeasonId,
                forCoach = forCoach,
                selectedDivisionId = selectedDivisionId
            )
            AttendanceTrendGranularity.MONTHLY -> AttendanceStatsLogic.buildMonthlyTrend(
                records = records,
                players = players,
                coaches = coaches,
                seasonPlayers = seasonPlayers,
                seasonCoaches = seasonCoaches,
                fallbackSeasonId = fallbackSeasonId,
                forCoach = forCoach,
                selectedDivisionId = selectedDivisionId
            )
        }
    }

    val memberStats = remember(
        records, players, coaches, seasonPlayers, seasonCoaches, fallbackSeasonId, selectedDivisionId, forCoach, sortOrder
    ) {
        if (forCoach) {
            AttendanceStatsLogic.buildCoachStats(
                records = records,
                coaches = coaches,
                seasonCoaches = seasonCoaches,
                fallbackSeasonId = fallbackSeasonId,
                sortOrder = sortOrder
            )
        } else {
            AttendanceStatsLogic.buildPlayerStats(
                records = records,
                players = players,
                seasonPlayers = seasonPlayers,
                fallbackSeasonId = fallbackSeasonId,
                sortOrder = sortOrder,
                selectedDivisionId = selectedDivisionId
            )
        }
    }

    val presentColor = MaterialTheme.colorScheme.primary
    val absentColor = MaterialTheme.colorScheme.error
    val undecidedColor = MaterialTheme.colorScheme.outlineVariant

    val uniformNumberMap = remember(players, seasonPlayers, fallbackSeasonId, forCoach) {
        if (forCoach) {
            emptyMap()
        } else {
            val base = players.associate { it.id to it.defaultUniformNumber }.toMutableMap()
            val seasonTarget = if (fallbackSeasonId != null) {
                seasonPlayers.filter { it.seasonId == fallbackSeasonId }
            } else {
                seasonPlayers
            }
            seasonTarget.forEach { sp ->
                if (sp.uniformNumber >= 0) {
                    base[sp.playerId] = sp.uniformNumber
                }
            }
            base
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 対象切替（選手 / 指導者）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AttendanceTargetGroup.entries.forEach { group ->
                FilterChip(
                    selected = targetGroup == group,
                    onClick = { targetGroup = group },
                    label = { Text(group.label, maxLines = 1) },
                    modifier = Modifier.height(32.dp)
                )
            }
        }

        // 1. サマリーカード
        SectionLabel(title = "出席率サマリー（未定を除く）")
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.lg),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OverviewMetricColumn(
                    label = "対象イベント",
                    value = "${overview.eventCount}件",
                    subText = "合計回数",
                    modifier = Modifier.weight(1f)
                )
                OverviewMetricColumn(
                    label = "選手平均出席率",
                    value = AttendanceStatsLogic.formatRatePercent(overview.playerAverageRate),
                    subText = "参加 ${overview.totalPlayerPresent} / 欠席 ${overview.totalPlayerAbsent}",
                    highlight = targetGroup == AttendanceTargetGroup.PLAYERS,
                    modifier = Modifier.weight(1f)
                )
                OverviewMetricColumn(
                    label = "指導者平均出席率",
                    value = AttendanceStatsLogic.formatRatePercent(overview.coachAverageRate),
                    subText = "未定を除く集計",
                    highlight = targetGroup == AttendanceTargetGroup.COACHES,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. 出席推移グラフ
        SectionLabel(title = "出席推移")
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        AttendanceTrendGranularity.entries.forEach { mode ->
                            FilterChip(
                                selected = granularity == mode,
                                onClick = { granularity = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                modifier = Modifier.height(30.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        AttendanceLegendDot(presentColor, "参加")
                        AttendanceLegendDot(absentColor, "欠席")
                        AttendanceLegendDot(undecidedColor, "未定")
                    }
                }

                if (trendPoints.isEmpty()) {
                    Text(
                        text = "表示できる推移データがありません",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    AttendanceStackedBarChart(
                        points = trendPoints,
                        presentColor = presentColor,
                        absentColor = absentColor,
                        undecidedColor = undecidedColor,
                        baselineColor = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }

        // 3. 個人別出席率一覧
        SectionLabel(title = "${targetGroup.label}別 出席率（${memberStats.size}名）")
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    AttendanceStatsLogic.MemberSortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = sortOrder == order,
                            onClick = { sortOrder = order },
                            label = { Text(order.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }

                if (memberStats.isEmpty()) {
                    Text(
                        text = "対象の${targetGroup.label}データがありません",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    memberStats.forEachIndexed { idx, stat ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        MemberAttendanceBarRow(
                            stat = stat,
                            presentColor = presentColor,
                            absentColor = absentColor,
                            undecidedColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(AppSpacing.lg))
    }

    if (showShareDialog) {
        AttendanceChartsShareDialog(
            overview = overview,
            trendPoints = trendPoints,
            memberStats = memberStats,
            uniformNumberMap = uniformNumberMap,
            forCoach = forCoach,
            granularityLabel = granularity.label,
            onDismiss = onDismissShareDialog
        )
    }
}

@Composable
private fun OverviewMetricColumn(
    label: String,
    value: String,
    subText: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = subText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AttendanceStackedBarChart(
    points: List<AttendanceStatsLogic.AttendanceTrendPoint>,
    presentColor: Color,
    absentColor: Color,
    undecidedColor: Color,
    baselineColor: Color
) {
    val maxTotal = points.maxOfOrNull {
        it.presentCount + it.absentCount + it.undecidedCount
    }?.coerceAtLeast(1) ?: 1

    val needsScroll = points.size > 6
    val itemWidthDp = 56.dp

    Row(
        modifier = if (needsScroll) {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxWidth()
        }
    ) {
        points.forEach { pt ->
            val columnModifier = if (needsScroll) {
                Modifier.width(itemWidthDp)
            } else {
                Modifier.weight(1f)
            }
            Column(
                modifier = columnModifier.padding(horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = AttendanceStatsLogic.formatRatePercent(pt.rate),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                ) {
                    val chartHeight = size.height - 2.dp.toPx()
                    val barWidth = (size.width * 0.45f).coerceIn(10.dp.toPx(), 24.dp.toPx())
                    val left = (size.width - barWidth) / 2f

                    drawLine(
                        color = baselineColor,
                        start = Offset(0f, chartHeight),
                        end = Offset(size.width, chartHeight),
                        strokeWidth = 1.dp.toPx()
                    )

                    val usableHeight = chartHeight - 4.dp.toPx()
                    val presentH = (pt.presentCount.toFloat() / maxTotal) * usableHeight
                    val absentH = (pt.absentCount.toFloat() / maxTotal) * usableHeight
                    val undecidedH = (pt.undecidedCount.toFloat() / maxTotal) * usableHeight

                    var currentBottom = chartHeight
                    if (presentH > 0f) {
                        drawRoundRect(
                            color = presentColor,
                            topLeft = Offset(left, currentBottom - presentH),
                            size = Size(barWidth, presentH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        currentBottom -= presentH
                    }
                    if (absentH > 0f) {
                        drawRoundRect(
                            color = absentColor,
                            topLeft = Offset(left, currentBottom - absentH),
                            size = Size(barWidth, absentH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                        currentBottom -= absentH
                    }
                    if (undecidedH > 0f) {
                        drawRoundRect(
                            color = undecidedColor,
                            topLeft = Offset(left, currentBottom - undecidedH),
                            size = Size(barWidth, undecidedH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                }
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${pt.presentCount}/${pt.presentCount + pt.absentCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MemberAttendanceBarRow(
    stat: AttendanceStatsLogic.MemberAttendanceStat,
    presentColor: Color,
    absentColor: Color,
    undecidedColor: Color
) {
    val total = (stat.presentCount + stat.absentCount + stat.undecidedCount).coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stat.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (stat.subLabel.isNotBlank()) {
                    Text(
                        text = stat.subLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.sm))
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "参${stat.presentCount} 欠${stat.absentCount} 未${stat.undecidedCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = AttendanceStatsLogic.formatRatePercent(stat.rate),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (stat.rate != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(undecidedColor)
        ) {
            if (stat.presentCount > 0) {
                Box(
                    modifier = Modifier
                        .weight(stat.presentCount.toFloat() / total)
                        .fillMaxHeight()
                        .background(presentColor)
                )
            }
            if (stat.absentCount > 0) {
                Box(
                    modifier = Modifier
                        .weight(stat.absentCount.toFloat() / total)
                        .fillMaxHeight()
                        .background(absentColor)
                )
            }
            if (stat.undecidedCount > 0) {
                Box(
                    modifier = Modifier
                        .weight(stat.undecidedCount.toFloat() / total)
                        .fillMaxHeight()
                        .background(undecidedColor)
                )
            }
        }
    }
}

@Composable
private fun AttendanceLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AttendanceChartsTabPreview() {
    BaseballScoreSheetTheme {
        val samplePlayers = listOf(
            Player(1L, 1L, "山田 太郎", "やまだ たろう", 10, "右投右打", grade = "6年"),
            Player(2L, 1L, "佐藤 次郎", "さとう じろう", 1, "右投左打", grade = "5年"),
            Player(3L, 1L, "鈴木 三郎", "すずき さぶろう", 2, "左投左打", grade = "6年")
        )
        val sampleCoaches = listOf(
            Coach(1L, 1L, "高橋 監督", role = "監督")
        )
        val sampleRecords = listOf(
            AttendanceRecord(
                id = 1L,
                teamId = 1L,
                date = "2026-11-28",
                title = "午前練習",
                playerStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.ABSENT,
                    3L to AttendanceStatus.PRESENT
                ),
                coachStatuses = mapOf(1L to AttendanceStatus.PRESENT)
            ),
            AttendanceRecord(
                id = 2L,
                teamId = 1L,
                date = "2026-11-29",
                title = "練習試合",
                playerStatuses = mapOf(
                    1L to AttendanceStatus.PRESENT,
                    2L to AttendanceStatus.PRESENT,
                    3L to AttendanceStatus.UNDECIDED
                ),
                coachStatuses = mapOf(1L to AttendanceStatus.ABSENT)
            )
        )
        AttendanceChartsTab(
            records = sampleRecords,
            players = samplePlayers,
            coaches = sampleCoaches,
            seasonPlayers = emptyList(),
            seasonCoaches = emptyList(),
            fallbackSeasonId = null
        )
    }
}
