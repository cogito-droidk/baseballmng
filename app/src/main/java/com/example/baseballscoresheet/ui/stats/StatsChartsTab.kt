package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.FilterChip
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
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.MonthlyScorePoint
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamRecordSummary
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.SectionLabel

private enum class BattingChartMetric(val label: String, val isRateMetric: Boolean) {
    AVG("打率", true),
    OPS("OPS", true),
    OBP("出塁率", true),
    HITS("安打", false),
    RBI("打点", false),
    SB("盗塁", false)
}

@Composable
fun StatsChartsTab(
    snapshot: TeamStatsSnapshot,
    filteredBatters: List<BatterStats> = snapshot.batters,
    batterQualificationLabel: String? = null,
    filteredPitchers: List<PitcherStats> = snapshot.pitchers,
    pitcherQualificationLabel: String? = null,
    modifier: Modifier = Modifier
) {
    var battingMetric by rememberSaveable { mutableStateOf(BattingChartMetric.AVG) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 1. 勝敗バランスバー
        val rec = snapshot.record
        if (rec.wins + rec.losses + rec.draws > 0) {
            SectionLabel(title = "勝敗バランス")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    val total = (rec.wins + rec.losses + rec.draws).coerceAtLeast(1)
                    val winColor = MaterialTheme.colorScheme.primary
                    val drawColor = MaterialTheme.colorScheme.outlineVariant
                    val lossColor = MaterialTheme.colorScheme.error

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        if (rec.wins > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(rec.wins.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(winColor)
                            )
                        }
                        if (rec.draws > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(rec.draws.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(drawColor)
                            )
                        }
                        if (rec.losses > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(rec.losses.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(lossColor)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ChartLegendDot(winColor, "勝 ${rec.wins}")
                        ChartLegendDot(drawColor, "分 ${rec.draws}")
                        ChartLegendDot(lossColor, "敗 ${rec.losses}")
                        Text(
                            text = "勝率 ${StatsFormatter.rate3(rec.winPct)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 2. 月別得点・失点 棒グラフ
        if (snapshot.monthlyScores.isNotEmpty()) {
            SectionLabel(title = "月別 得点・失点推移")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    val scoredColor = MaterialTheme.colorScheme.primary
                    val allowedColor = MaterialTheme.colorScheme.error
                    val trackColor = MaterialTheme.colorScheme.outlineVariant

                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
                        ChartLegendDot(scoredColor, "得点")
                        ChartLegendDot(allowedColor, "失点")
                    }

                    MonthlyScoreBarChart(
                        points = snapshot.monthlyScores,
                        scoredColor = scoredColor,
                        allowedColor = allowedColor,
                        baselineColor = trackColor
                    )
                }
            }
        }

        // 3. 個人打撃ランキング横棒グラフ
        if (snapshot.batters.isNotEmpty()) {
            SectionLabel(title = "個人打撃ランキング（上位8名）")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        BattingChartMetric.entries.forEach { m ->
                            FilterChip(
                                selected = battingMetric == m,
                                onClick = { battingMetric = m },
                                label = { Text(m.label) }
                            )
                        }
                    }

                    if (battingMetric.isRateMetric && !batterQualificationLabel.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            NeutralTag(text = "対象: $batterQualificationLabel", accent = true)
                        }
                    }

                    val targetBatters = if (battingMetric.isRateMetric) filteredBatters else snapshot.batters
                    val ranked = remember(targetBatters, battingMetric) {
                        targetBatters
                            .mapNotNull { b ->
                                val raw = when (battingMetric) {
                                    BattingChartMetric.AVG -> b.avg
                                    BattingChartMetric.OPS -> b.ops
                                    BattingChartMetric.OBP -> b.obp
                                    BattingChartMetric.HITS -> b.hits.toDouble().takeIf { it > 0 }
                                    BattingChartMetric.RBI -> b.rbi.toDouble().takeIf { it > 0 }
                                    BattingChartMetric.SB -> b.stolenBases.toDouble().takeIf { it > 0 }
                                } ?: return@mapNotNull null
                                val display = when (battingMetric) {
                                    BattingChartMetric.AVG -> StatsFormatter.rate3(raw)
                                    BattingChartMetric.OPS -> StatsFormatter.rate3(raw)
                                    BattingChartMetric.OBP -> StatsFormatter.rate3(raw)
                                    BattingChartMetric.HITS -> "${b.hits}"
                                    BattingChartMetric.RBI -> "${b.rbi}"
                                    BattingChartMetric.SB -> "${b.stolenBases}"
                                }
                                Triple(b.playerName, raw, display)
                            }
                            .sortedByDescending { it.second }
                            .take(8)
                    }

                    if (ranked.isEmpty()) {
                        Text(
                            text = if (battingMetric.isRateMetric && !batterQualificationLabel.isNullOrBlank()) {
                                "条件を満たす選手がいません"
                            } else {
                                "表示できるデータがありません"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxVal = (ranked.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(0.001)
                        ranked.forEach { (name, value, label) ->
                            HorizontalBarRow(
                                label = name,
                                valueText = label,
                                fraction = (value / maxVal).toFloat().coerceIn(0f, 1f),
                                barColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // 4. 投手 球数負担 ＆ 奪三振/与四死球バランス
        if (filteredPitchers.isNotEmpty()) {
            val chartPitchers = filteredPitchers.sortedWith(
                compareByDescending<PitcherStats> { it.outsRecorded }
                    .thenByDescending { it.strikeouts + it.bbAndHbp }
                    .thenBy { it.playerName }
            )
            val pitchersWithCount = filteredPitchers.filter { it.pitchCount > 0 }.sortedByDescending { it.pitchCount }
            if (pitchersWithCount.isNotEmpty()) {
                SectionLabel(
                    title = if (pitcherQualificationLabel != null) {
                        "投手 投球数負担（$pitcherQualificationLabel）"
                    } else {
                        "投手 投球数負担"
                    }
                )
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        val maxPitches = pitchersWithCount.maxOf { it.pitchCount }.coerceAtLeast(1)
                        pitchersWithCount.take(8).forEach { p ->
                            val sub = "${p.pitchCount}球 (${p.inningsDisplay}回)"
                            HorizontalBarRow(
                                label = p.playerName,
                                valueText = sub,
                                fraction = p.pitchCount.toFloat() / maxPitches,
                                barColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            SectionLabel(
                title = if (pitcherQualificationLabel != null) {
                    "投手 奪三振 vs 与四死球バランス（$pitcherQualificationLabel）"
                } else {
                    "投手 奪三振 vs 与四死球バランス"
                }
            )
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    val kColor = MaterialTheme.colorScheme.primary
                    val bbColor = MaterialTheme.colorScheme.error
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
                        ChartLegendDot(kColor, "奪三振 (K)")
                        ChartLegendDot(bbColor, "与四死球 (BB+HBP)")
                    }
                    chartPitchers.take(8).forEach { p ->
                        val total = (p.strikeouts + p.bbAndHbp).coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = p.playerName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "K ${p.strikeouts} / 四死球 ${p.bbAndHbp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                if (p.strikeouts > 0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(p.strikeouts.toFloat() / total)
                                            .fillMaxHeight()
                                            .background(kColor)
                                    )
                                }
                                if (p.bbAndHbp > 0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(p.bbAndHbp.toFloat() / total)
                                            .fillMaxHeight()
                                            .background(bbColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. チーム打球傾向（スコア記録由来）
        val bat = snapshot.teamBatting
        if (bat.totalBattedBalls > 0 || bat.totalDirections > 0) {
            SectionLabel(title = "チーム打球傾向（スコア記録より）")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    if (bat.totalBattedBalls > 0) {
                        Text("打球種別（計${bat.totalBattedBalls}本）", style = MaterialTheme.typography.labelMedium)
                        val maxB = maxOf(bat.groundBalls, bat.flyBalls, bat.lineDrives).coerceAtLeast(1)
                        HorizontalBarRow(
                            label = "ゴロ",
                            valueText = "${bat.groundBalls} (${StatsFormatter.percent1(bat.groundBallRate)})",
                            fraction = bat.groundBalls.toFloat() / maxB,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                        HorizontalBarRow(
                            label = "フライ",
                            valueText = "${bat.flyBalls} (${StatsFormatter.percent1(bat.flyBallRate)})",
                            fraction = bat.flyBalls.toFloat() / maxB,
                            barColor = MaterialTheme.colorScheme.secondary
                        )
                        HorizontalBarRow(
                            label = "ライナー",
                            valueText = "${bat.lineDrives} (${StatsFormatter.percent1(bat.lineDriveRate)})",
                            fraction = bat.lineDrives.toFloat() / maxB,
                            barColor = MaterialTheme.colorScheme.tertiary
                        )
                    }

                    if (bat.totalDirections > 0) {
                        Text("打球方向（計${bat.totalDirections}本）", style = MaterialTheme.typography.labelMedium)
                        val maxD = maxOf(bat.leftDirection, bat.centerDirection, bat.rightDirection).coerceAtLeast(1)
                        HorizontalBarRow(
                            label = "左方向",
                            valueText = "${bat.leftDirection}",
                            fraction = bat.leftDirection.toFloat() / maxD,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                        HorizontalBarRow(
                            label = "中方向",
                            valueText = "${bat.centerDirection}",
                            fraction = bat.centerDirection.toFloat() / maxD,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                        HorizontalBarRow(
                            label = "右方向",
                            valueText = "${bat.rightDirection}",
                            fraction = bat.rightDirection.toFloat() / maxD,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyScoreBarChart(
    points: List<MonthlyScorePoint>,
    scoredColor: Color,
    allowedColor: Color,
    baselineColor: Color
) {
    val maxRuns = points.maxOf { maxOf(it.runsScored, it.runsAllowed) }.coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val groupCount = points.size.coerceAtLeast(1)
            val groupWidth = size.width / groupCount
            val barWidth = (groupWidth * 0.28f).coerceIn(8.dp.toPx(), 24.dp.toPx())
            val gap = 4.dp.toPx()
            val chartHeight = size.height - 8.dp.toPx()

            drawLine(
                color = baselineColor,
                start = Offset(0f, chartHeight),
                end = Offset(size.width, chartHeight),
                strokeWidth = 1.dp.toPx()
            )

            points.forEachIndexed { idx, pt ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val scoredH = (pt.runsScored.toFloat() / maxRuns) * (chartHeight - 8.dp.toPx())
                val allowedH = (pt.runsAllowed.toFloat() / maxRuns) * (chartHeight - 8.dp.toPx())

                if (scoredH > 0f) {
                    drawRoundRect(
                        color = scoredColor,
                        topLeft = Offset(centerX - barWidth - gap / 2f, chartHeight - scoredH),
                        size = Size(barWidth, scoredH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (allowedH > 0f) {
                    drawRoundRect(
                        color = allowedColor,
                        topLeft = Offset(centerX + gap / 2f, chartHeight - allowedH),
                        size = Size(barWidth, allowedH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                val monthLabel = pt.yearMonth.takeLast(2).trimStart('0') + "月"
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = monthLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "${pt.runsScored}-${pt.runsAllowed}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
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
private fun StatsChartsTabPreview() {
    val team = Team(1L, "ベボマネ少年団", "ベボ", isMyTeam = true)
    val b1 = BatterStats(1L, "山田 太郎", 10, games = 8, pa = 24, ab = 20, hits = 9, singles = 6, doubles = 3, rbi = 7, stolenBases = 6)
    val p1 = PitcherStats(1L, "山田 太郎", 10, games = 5, outsRecorded = 36, pitchCount = 195, strikeouts = 18, walks = 6, hbp = 1)
    BaseballScoreSheetTheme {
        StatsChartsTab(
            snapshot = TeamStatsSnapshot(
                myTeam = team,
                filteredGameCount = 8,
                record = TeamRecordSummary(games = 8, wins = 5, losses = 2, draws = 1, runsScored = 42, runsAllowed = 26),
                teamBatting = b1.copy(playerId = -1L, groundBalls = 10, flyBalls = 6, lineDrives = 4),
                teamPitching = p1.copy(playerId = -1L),
                batters = listOf(b1),
                pitchers = listOf(p1),
                monthlyScores = listOf(
                    MonthlyScorePoint("2026-04", 3, 18, 10),
                    MonthlyScorePoint("2026-05", 5, 24, 16)
                )
            )
        )
    }
}
