package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.BatterTrendSummary
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.OpponentRecordSummary
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.PitcherTrendSummary
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerAbilityProfile
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.GameOutcomeBadge
import com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic


@Composable
internal fun OpponentRecordDetailDialog(
    opponent: OpponentRecordSummary,
    onDismiss: () -> Unit
) {
    val diffSign = if (opponent.runDiff > 0) "+" else ""
    AppFormBottomSheet(
        title = "vs ${opponent.opponentName}",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            DetailLine("対戦成績", "${opponent.wins}勝 ${opponent.losses}敗 ${opponent.draws}分（${opponent.games}試合）")
            DetailLine("勝率", StatsFormatter.rate3(opponent.winPct))
            DetailLine("得点 / 失点", "${opponent.runsScored} / ${opponent.runsAllowed}（差 $diffSign${opponent.runDiff}）")
            if (opponent.matchResults.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "対戦履歴",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                opponent.matchResults.forEach { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            GameOutcomeBadge(
                                badgeType = GameOutcomeBadgeLogic.fromOutcome(m.outcome),
                                compact = true
                            )
                            Text(
                                text = m.date,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text = "${m.myScore} - ${m.opponentScore}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BatterDetailDialog(
    batter: BatterStats,
    customMetrics: List<CustomStatsMetric>,
    trendSummary: BatterTrendSummary? = null,
    abilityProfile: PlayerAbilityProfile? = null,
    onOpenAbilityCard: (() -> Unit)? = null,
    myAttackRecords: List<PitchRecord> = emptyList(),
    players: List<Player> = emptyList(),
    filterKey: String = "",
    onDismiss: () -> Unit
) {
    val badge = if (batter.uniformNumber >= 0) "#${batter.uniformNumber} " else ""
    var selectedTab by rememberSaveable(batter.playerId) { mutableIntStateOf(0) } // 0=基本, 1=打球方向, 2=スプリット
    val showAnalysisTabs = myAttackRecords.any { it.batterId == batter.playerId }
    AppFormBottomSheet(
        title = "$badge${batter.playerName}（打撃詳細）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            if (showAnalysisTabs) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("基本成績") }
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("打球方向") }
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text("スプリット") }
                    )
                }
            }
            if (showAnalysisTabs && selectedTab == 1) {
                SprayChartSection(
                    records = myAttackRecords,
                    players = players,
                    filterKey = filterKey,
                    initialPlayerId = batter.playerId,
                    initiallyExpanded = true,
                    showAccordionHeader = false
                )
            } else if (showAnalysisTabs && selectedTab == 2) {
                SplitStatsSection(
                    games = emptyList(),
                    records = emptyList(),
                    myAttackRecords = myAttackRecords,
                    players = players,
                    myTeamId = null,
                    initialPlayerId = batter.playerId,
                    initiallyExpanded = true,
                    showAccordionHeader = false,
                    battingOnly = true
                )
            } else {
            if (abilityProfile != null && onOpenAbilityCard != null) {
                OutlinedButton(
                    onClick = onOpenAbilityCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "能力チャート・特能カードを見る（OVR ${abilityProfile.radar.overallScore} / 特能${abilityProfile.unlockedBadges.size}個）",
                        maxLines = 1
                    )
                }
            }
            if (trendSummary != null && trendSummary.allTrends.isNotEmpty()) {
                TrendComparisonCard(
                    title = "直近${trendSummary.recentWindowGames}試合のトレンド比較",
                    trends = trendSummary.allTrends,
                    recentWindowGames = trendSummary.recentWindowGames
                )
            }
            DetailLine("試合 / 打席 / 打数", "${batter.games}試合 / ${batter.pa}打席 / ${batter.ab}打数")
            DetailLine("安打内訳", "計${batter.hits}（単${batter.singles} 二${batter.doubles} 三${batter.triples} 本${batter.homeRuns}）")
            DetailLine("打率 / 出塁率 / 長打率", "${StatsFormatter.rate3(batter.avg)} / ${StatsFormatter.rate3(batter.obp)} / ${StatsFormatter.rate3(batter.slg)}")
            DetailLine("OPS / ISO / BABIP", "${StatsFormatter.rate3(batter.ops)} / ${StatsFormatter.rate3(batter.iso)} / ${StatsFormatter.rate3(batter.babip)}")
            DetailLine("四球 / 死球 / 三振", "${batter.walks} / ${batter.hbp} / ${batter.strikeouts}")
            DetailLine("BB/K / PA/K / 三振率", "${StatsFormatter.decimal2(batter.bbPerK)} / ${StatsFormatter.decimal1(batter.paPerK)} / ${StatsFormatter.rate3(batter.kRate)}")
            DetailLine("得点 / 打点 / 盗塁", "${batter.runs} / ${batter.rbi} / ${batter.stolenBases}")
            DetailLine("RP/G / RP/PA", "${StatsFormatter.decimal1(batter.rpPerGame)} / ${StatsFormatter.rate3(batter.rpPerPa)}")
            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            DetailLine("得点圏打率 (RISP)", "${StatsFormatter.rate3(batter.rispAvg)}（${batter.rispHits}/${batter.rispAb}）")
            DetailLine("1打席平均球数 (P/PA)", StatsFormatter.decimal2(batter.pitchesPerPa))
            DetailLine("初球 / 2ストライク打率", "${StatsFormatter.rate3(batter.firstPitchAvg)} / ${StatsFormatter.rate3(batter.twoStrikeAvg)}")
            DetailLine(
                "打球傾向（ゴ/フ/ラ）",
                if (batter.totalBattedBalls > 0) {
                    "${StatsFormatter.percent1(batter.groundBallRate)} / ${StatsFormatter.percent1(batter.flyBallRate)} / ${StatsFormatter.percent1(batter.lineDriveRate)}"
                } else {
                    "-"
                }
            )
            val kBreakdownTotal = batter.swingingStrikeouts + batter.calledStrikeouts
            val hitQualityTotal = batter.hitOverCount + batter.hitGapCount + batter.hitFrontCount + batter.buntHitCount
            if (kBreakdownTotal > 0 || hitQualityTotal > 0 || batter.recentGames.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
            if (kBreakdownTotal > 0) {
                val swingPct = kotlin.math.round(batter.swingingStrikeouts * 100.0 / kBreakdownTotal).toInt()
                val calledPct = 100 - swingPct
                DetailLine(
                    "三振内訳（空振り / 見逃し）",
                    "${batter.swingingStrikeouts} ($swingPct%) / ${batter.calledStrikeouts} ($calledPct%)"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    if (batter.swingingStrikeouts > 0) {
                        Box(
                            modifier = Modifier
                                .weight(batter.swingingStrikeouts.toFloat() / kBreakdownTotal)
                                .fillMaxHeight()
                                .background(Color(0xFF2563EB))
                        )
                    }
                    if (batter.calledStrikeouts > 0) {
                        Box(
                            modifier = Modifier
                                .weight(batter.calledStrikeouts.toFloat() / kBreakdownTotal)
                                .fillMaxHeight()
                                .background(Color(0xFFF59E0B))
                        )
                    }
                }
            }
            if (hitQualityTotal > 0) {
                Text(
                    text = "安打の質",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    listOf(
                        "頭越え" to batter.hitOverCount,
                        "間抜き" to batter.hitGapCount,
                        "野手前" to batter.hitFrontCount,
                        "バント安打" to batter.buntHitCount
                    ).forEach { (label, count) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            if (batter.recentGames.isNotEmpty()) {
                Text(
                    text = "直近${batter.recentGames.size}試合の打撃推移",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    batter.recentGames.takeLast(5).forEach { g ->
                        val dateLabel = if (g.date.length >= 10) {
                            "${g.date.substring(5, 7)}/${g.date.substring(8, 10)}"
                        } else {
                            g.date
                        }
                        val cardBg = if (g.hits > 0) {
                            Color(0xFF16A34A).copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(cardBg)
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = "${g.hits}-${g.ab}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (g.hits > 0) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            if (customMetrics.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                customMetrics.forEach { m ->
                    val v = CustomMetricEvaluator.evaluateBatter(m.formula, batter)
                    DetailLine(m.name, CustomMetricEvaluator.formatValue(v, m.format))
                }
            }
            }
        }
    }
}

@Composable
internal fun PitcherDetailDialog(
    pitcher: PitcherStats,
    customMetrics: List<CustomStatsMetric>,
    trendSummary: PitcherTrendSummary? = null,
    abilityProfile: PlayerAbilityProfile? = null,
    onOpenAbilityCard: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val badge = if (pitcher.uniformNumber >= 0) "#${pitcher.uniformNumber} " else ""
    AppFormBottomSheet(
        title = "$badge${pitcher.playerName}（投球詳細）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            if (abilityProfile != null && onOpenAbilityCard != null) {
                OutlinedButton(
                    onClick = onOpenAbilityCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "能力チャート・特能カードを見る（OVR ${abilityProfile.radar.overallScore} / 特能${abilityProfile.unlockedBadges.size}個）",
                        maxLines = 1
                    )
                }
            }
            if (trendSummary != null && trendSummary.allTrends.isNotEmpty()) {
                TrendComparisonCard(
                    title = "直近${trendSummary.recentWindowGames}試合のトレンド比較",
                    trends = trendSummary.allTrends,
                    recentWindowGames = trendSummary.recentWindowGames
                )
            }
            DetailLine("登板 / 投球回", "${pitcher.games}試合 / ${pitcher.inningsDisplay}回")
            DetailLine(
                "投球数（合計 / 1試合 / 1回）",
                if (pitcher.pitchCount > 0) {
                    "${pitcher.pitchCount}球 / ${StatsFormatter.decimal1(pitcher.pitchesPerGame)} / ${StatsFormatter.decimal1(pitcher.pitchesPerInning)}"
                } else {
                    "-"
                }
            )
            DetailLine("防御率（${pitcher.baseInnings}回換算・${pitcher.eraRunBasis.label}）", StatsFormatter.decimal2(pitcher.era))
            DetailLine("WHIP / 奪三振率 / 与四球率", "${StatsFormatter.decimal2(pitcher.whip)} / ${StatsFormatter.decimal2(pitcher.kPerBase)} / ${StatsFormatter.decimal2(pitcher.bbPerBase)}")
            DetailLine("被安打 / 失点 / 自責点", "${pitcher.hitsAllowed} / ${pitcher.runsAllowed} / ${pitcher.earnedRuns}")
            DetailLine("奪三振 / 与四球 / 与死球", "${pitcher.strikeouts} / ${pitcher.walks} / ${pitcher.hbp}")
            DetailLine("K/BB / K-BB% / OPW", "${StatsFormatter.decimal2(pitcher.kPerBb)} / ${StatsFormatter.percent1(pitcher.kMinusBbPct)} / ${StatsFormatter.decimal1(pitcher.opw)}")
            DetailLine("奪三振アウト率 / BB/${pitcher.baseInnings}", "${StatsFormatter.percent1(pitcher.kOutRate)} / ${StatsFormatter.decimal1(pitcher.bbHbpPerBase)}")
            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            DetailLine("ストライク率 / 初球S%", "${StatsFormatter.percent1(pitcher.strikeRate)} / ${StatsFormatter.percent1(pitcher.firstPitchStrikeRate)}")
            DetailLine("1打者平均球数 / GO/AO", "${StatsFormatter.decimal2(pitcher.pitchesPerBatter)} / ${StatsFormatter.decimal2(pitcher.goAoRatio)}")
            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppSpacing.xs),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            DetailLine("直近7日間の累計球数", "${pitcher.last7DaysPitches} / 140球目安")
            val loadColor = when {
                pitcher.last7DaysPitches < 70 -> Color(0xFF16A34A)
                pitcher.last7DaysPitches <= 110 -> Color(0xFFF59E0B)
                else -> Color(0xFFE53935)
            }
            val loadFraction = (pitcher.last7DaysPitches / 140f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (loadFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(loadFraction)
                            .fillMaxHeight()
                            .background(loadColor)
                    )
                }
            }
            if (pitcher.lastAppearanceDate != null) {
                DetailLine(
                    "前回登板",
                    "${pitcher.lastAppearanceDate}（${pitcher.lastAppearancePitches}球）"
                )
            }
            DetailLine("暴投 (WP) / 捕逸 (PB)", "${pitcher.wildPitches} / ${pitcher.passedBalls}")
            if (customMetrics.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = AppSpacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                customMetrics.forEach { m ->
                    val v = CustomMetricEvaluator.evaluatePitcher(m.formula, pitcher)
                    DetailLine(m.name, CustomMetricEvaluator.formatValue(v, m.format))
                }
            }
        }
    }
}

@Composable
internal fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
