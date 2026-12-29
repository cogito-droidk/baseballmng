package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.BattingOrderStat
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.InningTrendPoint
import com.example.baseballscoresheet.data.MonthlyScorePoint
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PositionErrorStat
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
    filteredGames: List<Game> = emptyList(),
    filteredPitchRecords: List<PitchRecord> = emptyList(),
    myTeamPlayers: List<Player> = emptyList(),
    chartFilterKey: String = "",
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
                                fraction = (value / maxVal).toFloat().let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f },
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

        // 6. 守備・失策マップ
        if (snapshot.defenseErrorsByPosition.isNotEmpty()) {
            DefenseErrorMapCard(stats = snapshot.defenseErrorsByPosition)
        }

        // 7. イニング別 得失点 ＆ 球数カーブ
        if (snapshot.inningTrends.isNotEmpty()) {
            InningTrendsCard(points = snapshot.inningTrends)
        }

        // 8. 打順別（1〜9番）生産性
        if (snapshot.battingOrderStats.isNotEmpty()) {
            BattingOrderProductivityCard(stats = snapshot.battingOrderStats)
        }

        // 9. 打球方向スプレーチャート（#38）
        if (filteredPitchRecords.isNotEmpty()) {
            val myTeamId = snapshot.myTeam?.id
            val gameMap = remember(filteredGames) { filteredGames.associateBy { it.id } }
            val myAttackRecords = remember(filteredPitchRecords, gameMap, myTeamId) {
                if (myTeamId == null) {
                    filteredPitchRecords
                } else {
                    filteredPitchRecords.filter { rec ->
                        val g = gameMap[rec.gameId] ?: return@filter false
                        if (rec.isTop) g.visitorTeamId == myTeamId else g.homeTeamId == myTeamId
                    }
                }
            }
            SprayChartSection(
                records = myAttackRecords,
                players = myTeamPlayers,
                filterKey = chartFilterKey
            )

            // 10. 状況別スプリット成績（#40）
            SplitStatsSection(
                games = filteredGames,
                records = filteredPitchRecords,
                myAttackRecords = myAttackRecords,
                players = myTeamPlayers,
                myTeamId = myTeamId
            )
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
            val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0.02f, 1f) else 0.02f
            Box(
                modifier = Modifier
                    .fillMaxWidth(safeFraction)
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

@Composable
private fun DefenseErrorMapCard(stats: List<PositionErrorStat>) {
    val defaultPos = remember(stats) {
        stats.maxByOrNull { it.totalErrors }?.takeIf { it.totalErrors > 0 }?.position ?: 6
    }
    var selectedPos by rememberSaveable(defaultPos) { mutableIntStateOf(defaultPos) }
    val posNames = remember {
        mapOf(
            1 to ("投" to "投手"),
            2 to ("捕" to "捕手"),
            3 to ("一" to "一塁"),
            4 to ("二" to "二塁"),
            5 to ("三" to "三塁"),
            6 to ("遊" to "遊撃"),
            7 to ("左" to "左翼"),
            8 to ("中" to "中堅"),
            9 to ("右" to "右翼"),
            10 to ("中セ" to "中セン")
        )
    }
    val posCoords = remember {
        mapOf(
            1 to Offset(0.50f, 0.62f),
            2 to Offset(0.50f, 0.88f),
            3 to Offset(0.77f, 0.58f),
            4 to Offset(0.65f, 0.42f),
            5 to Offset(0.23f, 0.58f),
            6 to Offset(0.35f, 0.42f),
            7 to Offset(0.18f, 0.22f),
            8 to Offset(0.50f, 0.14f),
            9 to Offset(0.82f, 0.22f),
            10 to Offset(0.50f, 0.30f)
        )
    }
    val statByPos = remember(stats) { stats.associateBy { it.position } }
    val selectedStat = statByPos[selectedPos] ?: stats.first()

    SectionLabel(title = "守備・失策マップ")
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(232.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF103416))
                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            ) {
                val boxW = maxWidth
                val boxH = maxHeight
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val widthPx = size.width
                    val heightPx = size.height
                    val cx = widthPx * 0.5f
                    val homeY = heightPx * 0.88f
                    val moundY = heightPx * 0.62f
                    val firstX = widthPx * 0.74f
                    val firstY = heightPx * 0.58f
                    val thirdX = widthPx * 0.26f
                    val thirdY = heightPx * 0.58f
                    val secondX = widthPx * 0.5f
                    val secondY = heightPx * 0.36f

                    val home = Offset(cx, homeY)
                    val first = Offset(firstX, firstY)
                    val second = Offset(secondX, secondY)
                    val third = Offset(thirdX, thirdY)
                    val mound = Offset(cx, moundY)

                    val grassLight = Color(0xFF236B2E)
                    val grassDark = Color(0xFF1C5A26)
                    val dirtColor = Color(0xFFB87B4B)
                    val dirtTrackColor = Color(0xFF8C5A34)
                    val moundDirtColor = Color(0xFFC48858)

                    // 1. 外野ウォーニングトラック
                    val fenceEdgeY = heightPx * 0.36f
                    val fenceCtrlY = -heightPx * 0.22f
                    val trackOffset = heightPx * 0.065f
                    val warningTrackPath = Path().apply {
                        moveTo(-widthPx * 0.15f, heightPx * 1.05f)
                        lineTo(-widthPx * 0.15f, fenceEdgeY)
                        quadraticTo(widthPx * 0.5f, fenceCtrlY, widthPx * 1.15f, fenceEdgeY)
                        lineTo(widthPx * 1.15f, heightPx * 1.05f)
                        close()
                    }
                    drawPath(warningTrackPath, color = dirtTrackColor)

                    // 2. 外野フェンス内側の芝エリアに天然芝ストライプをクリップ描画
                    val outfieldGrassPath = Path().apply {
                        moveTo(-widthPx * 0.15f, heightPx * 1.05f)
                        lineTo(-widthPx * 0.15f, fenceEdgeY + trackOffset)
                        quadraticTo(
                            widthPx * 0.5f,
                            fenceCtrlY + trackOffset * 1.35f,
                            widthPx * 1.15f,
                            fenceEdgeY + trackOffset
                        )
                        lineTo(widthPx * 1.15f, heightPx * 1.05f)
                        close()
                    }
                    clipPath(outfieldGrassPath) {
                        val stripeCount = 12
                        val stripeWidth = widthPx / stripeCount
                        for (i in 0 until stripeCount) {
                            drawRect(
                                color = if (i % 2 == 0) grassLight else grassDark,
                                topLeft = Offset(i * stripeWidth, 0f),
                                size = Size(stripeWidth + 1f, heightPx)
                            )
                        }
                    }

                    // 外野フェンス白線アーチ
                    val fenceArcPath = Path().apply {
                        moveTo(-widthPx * 0.15f, fenceEdgeY)
                        quadraticTo(widthPx * 0.5f, fenceCtrlY, widthPx * 1.15f, fenceEdgeY)
                    }
                    drawPath(
                        fenceArcPath,
                        color = Color.White.copy(alpha = 0.55f),
                        style = Stroke(width = 2.8f)
                    )

                    // 3. 内野アンツーカー（扇形の土）
                    val dirtSidePad = widthPx * 0.045f
                    val dirtCtrlXPad = widthPx * 0.075f
                    val dirtTopCtrlY = second.y - heightPx * 0.08f
                    val infieldDirtPath = Path().apply {
                        moveTo(home.x, home.y + heightPx * 0.03f)
                        lineTo(first.x + dirtSidePad, first.y + heightPx * 0.025f)
                        cubicTo(
                            first.x + dirtCtrlXPad, dirtTopCtrlY,
                            third.x - dirtCtrlXPad, dirtTopCtrlY,
                            third.x - dirtSidePad, third.y + heightPx * 0.025f
                        )
                        close()
                    }
                    drawPath(infieldDirtPath, color = dirtColor)

                    // 4. 内野芝生ダイヤモンド
                    val infieldInset = 0.76f
                    val centerInfield = Offset(cx, moundY)
                    fun lerpInfield(p: Offset): Offset = Offset(
                        centerInfield.x + (p.x - centerInfield.x) * infieldInset,
                        centerInfield.y + (p.y - centerInfield.y) * infieldInset
                    )
                    val innerGrassPath = Path().apply {
                        val hIn = lerpInfield(home)
                        val fIn = lerpInfield(first)
                        val sIn = lerpInfield(second)
                        val tIn = lerpInfield(third)
                        moveTo(hIn.x, hIn.y)
                        lineTo(fIn.x, fIn.y)
                        lineTo(sIn.x, sIn.y)
                        lineTo(tIn.x, tIn.y)
                        close()
                    }
                    drawPath(innerGrassPath, color = grassLight)

                    // マウンド＆各ベース周囲の土サークル
                    drawCircle(color = moundDirtColor, radius = widthPx * 0.062f, center = mound)
                    drawCircle(color = dirtColor, radius = widthPx * 0.072f, center = home)
                    drawCircle(color = dirtColor, radius = widthPx * 0.036f, center = first)
                    drawCircle(color = dirtColor, radius = widthPx * 0.036f, center = second)
                    drawCircle(color = dirtColor, radius = widthPx * 0.036f, center = third)

                    // 5. ファウルライン
                    val foulLength = 2.4f
                    val rightFoulEnd = Offset(
                        home.x + (first.x - home.x) * foulLength,
                        home.y + (first.y - home.y) * foulLength
                    )
                    val leftFoulEnd = Offset(
                        home.x + (third.x - home.x) * foulLength,
                        home.y + (third.y - home.y) * foulLength
                    )
                    drawLine(Color.White.copy(alpha = 0.85f), home, rightFoulEnd, strokeWidth = 2.6f)
                    drawLine(Color.White.copy(alpha = 0.85f), home, leftFoulEnd, strokeWidth = 2.6f)

                    // 6. ダイヤモンドベースライン
                    val diamondPath = Path().apply {
                        moveTo(home.x, home.y)
                        lineTo(first.x, first.y)
                        lineTo(second.x, second.y)
                        lineTo(third.x, third.y)
                        close()
                    }
                    drawPath(diamondPath, color = Color.White.copy(alpha = 0.78f), style = Stroke(width = 2f))

                    // ピッチャープレート
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(mound.x - 6f, mound.y - 2f),
                        size = Size(12f, 4f)
                    )

                    // 各ベース
                    val baseSize = 7.5f
                    fun drawSquareBase(center: Offset) {
                        val p = Path().apply {
                            moveTo(center.x, center.y - baseSize)
                            lineTo(center.x + baseSize, center.y)
                            lineTo(center.x, center.y + baseSize)
                            lineTo(center.x - baseSize, center.y)
                            close()
                        }
                        drawPath(p, color = Color.White)
                        drawPath(p, color = Color.Gray, style = Stroke(width = 1f))
                    }
                    drawSquareBase(first)
                    drawSquareBase(second)
                    drawSquareBase(third)

                    // ホームベース（五角形）
                    val homePlate = Path().apply {
                        moveTo(home.x, home.y - 6f)
                        lineTo(home.x + 6f, home.y)
                        lineTo(home.x + 6f, home.y + 6f)
                        lineTo(home.x - 6f, home.y + 6f)
                        lineTo(home.x - 6f, home.y)
                        close()
                    }
                    drawPath(homePlate, color = Color.White)
                }

                val badgeSize = 36.dp
                val displayedPositions = stats.map { it.position }.filter { it in posCoords.keys }.ifEmpty { (1..9).toList() }
                displayedPositions.forEach { pos ->
                    val coord = posCoords[pos] ?: return@forEach
                    val st = statByPos[pos] ?: PositionErrorStat(pos, 0, 0, 0, 0)
                    val bgColor = when {
                        st.totalErrors == 0 -> Color(0xFF16A34A)
                        st.totalErrors <= 2 -> Color(0xFFF59E0B)
                        else -> Color(0xFFE53935)
                    }
                    val isSelected = selectedPos == pos
                    val shortLabel = posNames[pos]?.first ?: pos.toString()
                    Box(
                        modifier = Modifier
                            .offset(
                                x = boxW * coord.x - badgeSize / 2,
                                y = boxH * coord.y - badgeSize / 2
                            )
                            .size(badgeSize)
                            .clip(CircleShape)
                            .background(bgColor)
                            .then(
                                if (isSelected) {
                                    Modifier.border(2.5.dp, Color(0xFFFACC15), CircleShape)
                                } else {
                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                }
                            )
                            .clickable { selectedPos = pos },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = shortLabel,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 11.sp
                            )
                            Text(
                                text = "${st.totalErrors}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 11.sp
                            )
                        }
                    }
                }
            }

            val fullName = posNames[selectedStat.position]?.second ?: ""
            Text(
                text = "${selectedStat.position}. $fullName：計${selectedStat.totalErrors}失策（失点絡み${selectedStat.runImpactErrors}）｜送球${selectedStat.throwingErrors} / 捕球${selectedStat.fieldingErrors}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val totalErr = stats.sumOf { it.totalErrors }
            val runImpErr = stats.sumOf { it.runImpactErrors }
            val maxPosStat = stats.maxByOrNull { it.totalErrors }?.takeIf { it.totalErrors > 0 }
            val maxPosText = maxPosStat?.let { "${it.position}.${posNames[it.position]?.first ?: ""}" } ?: "-"

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                MiniStatSummaryBox("総失策", "${totalErr}個", Modifier.weight(1f))
                MiniStatSummaryBox("失点に直結", "${runImpErr}個", Modifier.weight(1f))
                MiniStatSummaryBox("最多位置", maxPosText, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MiniStatSummaryBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(vertical = AppSpacing.xs, horizontal = AppSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun InningTrendsCard(points: List<InningTrendPoint>) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val scoredColor = Color(0xFF16A34A)
    val allowedColor = Color(0xFFE53935)
    val pitchColor = Color(0xFFF59E0B)
    val walkColor = Color(0xFF2563EB)
    val baselineColor = MaterialTheme.colorScheme.outlineVariant

    SectionLabel(title = "イニング別 得失点 ＆ 球数カーブ")
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                FilterChip(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    label = { Text("得失点＋累計球数") }
                )
                FilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    label = { Text("与四死球＋失点") }
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                if (mode == 0) {
                    ChartLegendDot(scoredColor, "平均得点")
                    ChartLegendDot(allowedColor, "平均失点")
                    ChartLegendDot(pitchColor, "平均累計球数 (目安70球)")
                } else {
                    ChartLegendDot(walkColor, "平均与四死球")
                    ChartLegendDot(allowedColor, "平均失点")
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            ) {
                val count = points.size.coerceAtLeast(1)
                val groupW = size.width / count
                val barW = (groupW * 0.28f).coerceIn(6.dp.toPx(), 18.dp.toPx())
                val gap = 3.dp.toPx()
                val chartH = size.height - 8.dp.toPx()
                val topPad = 8.dp.toPx()
                val usableH = (chartH - topPad).coerceAtLeast(1f)

                drawLine(
                    color = baselineColor,
                    start = Offset(0f, chartH),
                    end = Offset(size.width, chartH),
                    strokeWidth = 1.dp.toPx()
                )

                if (mode == 0) {
                    val maxRun = points.maxOf { maxOf(it.avgRunsScored, it.avgRunsAllowed) }.coerceAtLeast(1.0)
                    val maxPitch = maxOf(points.maxOf { it.avgCumulativePitches }, 80.0)
                    val ref70Y = chartH - (70.0 / maxPitch).toFloat().coerceIn(0f, 1f) * usableH
                    drawLine(
                        color = pitchColor.copy(alpha = 0.65f),
                        start = Offset(0f, ref70Y),
                        end = Offset(size.width, ref70Y),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    val linePath = Path()
                    val dotCenters = mutableListOf<Offset>()
                    points.forEachIndexed { idx, pt ->
                        val cx = groupW * idx + groupW / 2f
                        val rfH = (pt.avgRunsScored / maxRun).toFloat() * usableH
                        val raH = (pt.avgRunsAllowed / maxRun).toFloat() * usableH
                        if (rfH > 0f) {
                            drawRoundRect(
                                color = scoredColor,
                                topLeft = Offset(cx - barW - gap / 2f, chartH - rfH),
                                size = Size(barW, rfH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                        if (raH > 0f) {
                            drawRoundRect(
                                color = allowedColor,
                                topLeft = Offset(cx + gap / 2f, chartH - raH),
                                size = Size(barW, raH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                        val py = chartH - (pt.avgCumulativePitches / maxPitch).toFloat().coerceIn(0f, 1f) * usableH
                        val ptOffset = Offset(cx, py)
                        dotCenters.add(ptOffset)
                        if (idx == 0) linePath.moveTo(ptOffset.x, ptOffset.y) else linePath.lineTo(ptOffset.x, ptOffset.y)
                    }
                    drawPath(path = linePath, color = pitchColor, style = Stroke(width = 2.dp.toPx()))
                    dotCenters.forEach { c ->
                        drawCircle(color = pitchColor, radius = 3.5.dp.toPx(), center = c)
                    }
                } else {
                    val maxVal = points.maxOf { maxOf(it.avgWalksAllowed, it.avgRunsAllowed) }.coerceAtLeast(1.0)
                    points.forEachIndexed { idx, pt ->
                        val cx = groupW * idx + groupW / 2f
                        val bbH = (pt.avgWalksAllowed / maxVal).toFloat() * usableH
                        val raH = (pt.avgRunsAllowed / maxVal).toFloat() * usableH
                        if (bbH > 0f) {
                            drawRoundRect(
                                color = walkColor,
                                topLeft = Offset(cx - barW - gap / 2f, chartH - bbH),
                                size = Size(barW, bbH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                        if (raH > 0f) {
                            drawRoundRect(
                                color = allowedColor,
                                topLeft = Offset(cx + gap / 2f, chartH - raH),
                                size = Size(barW, raH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                points.forEach { pt ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${pt.inning}回",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (mode == 0) {
                                "${pt.avgCumulativePitches.toInt()}球"
                            } else {
                                StatsFormatter.decimal1(pt.avgWalksAllowed)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BattingOrderProductivityCard(stats: List<BattingOrderStat>) {
    var sortCol by rememberSaveable { mutableStateOf("order") }
    var sortAsc by rememberSaveable { mutableStateOf(true) }

    val sorted = remember(stats, sortCol, sortAsc) {
        fun compareNullableDouble(a: Double?, b: Double?, asc: Boolean): Int {
            val aInvalid = a == null || a.isNaN() || a.isInfinite()
            val bInvalid = b == null || b.isNaN() || b.isInfinite()
            if (aInvalid && bInvalid) return 0
            if (aInvalid) return 1 // null / NaN / ±Infinity は昇順・降順とも常に末尾
            if (bInvalid) return -1
            return if (asc) a.compareTo(b) else b.compareTo(a)
        }
        val comparator: Comparator<BattingOrderStat> = when (sortCol) {
            "avg" -> Comparator<BattingOrderStat> { a, b -> compareNullableDouble(a.avg, b.avg, sortAsc) }
                .thenBy { it.battingOrder }
            "obp" -> Comparator<BattingOrderStat> { a, b -> compareNullableDouble(a.obp, b.obp, sortAsc) }
                .thenBy { it.battingOrder }
            "bb" -> {
                val base = compareBy<BattingOrderStat> { it.walksAndHbp }.thenBy { it.battingOrder }
                if (sortAsc) base else base.reversed()
            }
            "rbi" -> {
                val base = compareBy<BattingOrderStat> { it.rbi }.thenBy { it.battingOrder }
                if (sortAsc) base else base.reversed()
            }
            else -> {
                val base = compareBy<BattingOrderStat> { it.battingOrder }
                if (sortAsc) base else base.reversed()
            }
        }
        stats.sortedWith(comparator)
    }

    fun onHeaderClick(col: String) {
        if (sortCol == col) {
            sortAsc = !sortAsc
        } else {
            sortCol = col
            sortAsc = (col == "order")
        }
    }

    SectionLabel(title = "打順別（1〜9番）生産性")
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OrderSortHeader("打順", "order", sortCol, sortAsc, Modifier.width(42.dp)) { onHeaderClick("order") }
                OrderSortHeader("打率", "avg", sortCol, sortAsc, Modifier.width(56.dp)) { onHeaderClick("avg") }
                OrderSortHeader("出塁率", "obp", sortCol, sortAsc, Modifier.weight(1f)) { onHeaderClick("obp") }
                OrderSortHeader("四死球", "bb", sortCol, sortAsc, Modifier.width(48.dp)) { onHeaderClick("bb") }
                OrderSortHeader("打点", "rbi", sortCol, sortAsc, Modifier.width(40.dp)) { onHeaderClick("rbi") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            sorted.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${row.battingOrder}番",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(42.dp)
                    )
                    Text(
                        text = StatsFormatter.rate3(row.avg),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(56.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = StatsFormatter.rate3(row.obp),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.width(42.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            val obpVal = (row.obp ?: 0.0).toFloat().coerceIn(0f, 1f)
                            if (obpVal > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(obpVal)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${row.walksAndHbp}",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(48.dp)
                    )
                    Text(
                        text = "${row.rbi}",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(40.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderSortHeader(
    label: String,
    colKey: String,
    activeCol: String,
    asc: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val active = activeCol == colKey
    val arrow = if (active) (if (asc) "▲" else "▼") else ""
    Text(
        text = "$label$arrow",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    )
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
                ),
                defenseErrorsByPosition = (1..9).map { pos ->
                    PositionErrorStat(
                        position = pos,
                        totalErrors = if (pos == 6) 3 else if (pos == 4) 1 else 0,
                        throwingErrors = if (pos == 6) 2 else 0,
                        fieldingErrors = if (pos == 6) 1 else if (pos == 4) 1 else 0,
                        runImpactErrors = if (pos == 6) 1 else 0
                    )
                },
                inningTrends = listOf(
                    InningTrendPoint(1, 8, 1.1, 0.4, 16.0, 0.5),
                    InningTrendPoint(2, 8, 0.8, 0.6, 33.0, 0.8),
                    InningTrendPoint(3, 8, 1.4, 0.9, 52.0, 1.0),
                    InningTrendPoint(4, 7, 1.0, 1.1, 71.0, 1.2)
                ),
                battingOrderStats = (1..9).map { bo ->
                    BattingOrderStat(bo, pa = 20, ab = 16, hits = 5 + (bo % 3), walksAndHbp = 3, sacFlies = 1, rbi = 4, runs = 5)
                }
            )
        )
    }
}
