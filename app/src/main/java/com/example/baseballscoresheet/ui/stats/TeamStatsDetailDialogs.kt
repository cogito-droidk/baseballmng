package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.GameOutcome
import com.example.baseballscoresheet.data.OpponentRecordSummary
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.NeutralTag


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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeutralTag(
                                text = m.outcome.shortLabel,
                                accent = m.outcome == GameOutcome.WIN
                            )
                            Text(
                                text = m.date,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = "${m.myScore} - ${m.opponentScore}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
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
    onDismiss: () -> Unit
) {
    val badge = if (batter.uniformNumber >= 0) "#${batter.uniformNumber} " else ""
    AppFormBottomSheet(
        title = "$badge${batter.playerName}（打撃詳細）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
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

@Composable
internal fun PitcherDetailDialog(
    pitcher: PitcherStats,
    customMetrics: List<CustomStatsMetric>,
    onDismiss: () -> Unit
) {
    val badge = if (pitcher.uniformNumber >= 0) "#${pitcher.uniformNumber} " else ""
    AppFormBottomSheet(
        title = "$badge${pitcher.playerName}（投球詳細）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            DetailLine("登板 / 投球回", "${pitcher.games}試合 / ${pitcher.inningsDisplay}回")
            DetailLine(
                "投球数（合計 / 1試合 / 1回）",
                if (pitcher.pitchCount > 0) {
                    "${pitcher.pitchCount}球 / ${StatsFormatter.decimal1(pitcher.pitchesPerGame)} / ${StatsFormatter.decimal1(pitcher.pitchesPerInning)}"
                } else {
                    "-"
                }
            )
            DetailLine("防御率（${pitcher.baseInnings}回換算）", StatsFormatter.decimal2(pitcher.era))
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
