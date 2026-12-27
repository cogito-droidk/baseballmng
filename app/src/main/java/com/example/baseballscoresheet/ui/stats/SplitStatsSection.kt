package com.example.baseballscoresheet.ui.stats

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils

/**
 * 統計画面（グラフタブ）に表示する状況別スプリット成績セクション。
 * グラフタブでは初期折りたたみのアコーディオンカードとして表示する（1A: 案1）。
 * 個人分析は打撃成績タブの個人詳細ダイアログから直接開く（1B: 案B）。
 */
@Composable
fun SplitStatsSection(
    games: List<Game>,
    records: List<PitchRecord>,
    myAttackRecords: List<PitchRecord>,
    players: List<Player>,
    myTeamId: Long?,
    modifier: Modifier = Modifier,
    initialPlayerId: Long? = null,
    initiallyExpanded: Boolean = false,
    showAccordionHeader: Boolean = true,
    battingOnly: Boolean = false
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(showAccordionHeader, initiallyExpanded) {
        mutableStateOf(if (showAccordionHeader) initiallyExpanded else true)
    }
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0=チーム打撃, 1=チーム戦術

    val battingSplits = remember(myAttackRecords, initialPlayerId) {
        calculateBattingSplits(myAttackRecords, playerId = initialPlayerId)
    }
    val tacticalSplits = remember(games, records, myTeamId) {
        calculateTeamTacticalSplits(games, records, myTeamId)
    }

    val targetName = remember(initialPlayerId, players) {
        initialPlayerId?.let { id -> players.find { it.id == id }?.name } ?: "チーム全体"
    }
    val summaryHint = remember(battingSplits, tacticalSplits) {
        val twoOut = tacticalSplits.twoOutRunRatePercent?.let { "$it%" } ?: "-"
        "得点圏 ${battingSplits.risp.avgText} / 2死得点 $twoOut"
    }

    FlatSectionCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showAccordionHeader) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "状況別スプリット成績",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = summaryHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (expanded) "閉じる ▴" else "開く ▾",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.md,
                            end = AppSpacing.md,
                            bottom = AppSpacing.md,
                            top = if (showAccordionHeader) 0.dp else AppSpacing.md
                        ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!battingOnly) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = mode == 0,
                                    onClick = { mode = 0 },
                                    label = { Text("チーム打撃") }
                                )
                                FilterChip(
                                    selected = mode == 1,
                                    onClick = { mode = 1 },
                                    label = { Text("チーム戦術") }
                                )
                            }
                        } else {
                            Text(
                                text = "$targetName の状況別打撃",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = {
                                val effectiveTeamMode = !battingOnly && mode == 1
                                val bitmap = renderSplitStatsBitmap(
                                    title = "状況別スプリット成績",
                                    subtitle = if (!effectiveTeamMode) "打撃：$targetName" else "チーム戦術",
                                    battingSplits = battingSplits,
                                    tactical = tacticalSplits,
                                    isTeamMode = effectiveTeamMode
                                )
                                val shared = try {
                                    ShareFileHelper.shareBitmap(
                                        context = context,
                                        bitmap = bitmap,
                                        fileName = ShareFormatUtils.buildExportFileName(
                                            prefix = "split_stats",
                                            timestamp = System.currentTimeMillis().toString(),
                                            extension = "png"
                                        ),
                                        chooserTitle = "スプリット成績を共有",
                                        cacheSubDir = "shared_stats"
                                    )
                                } finally {
                                    bitmap.recycle()
                                }
                                if (!shared) {
                                    Toast.makeText(context, "画像の共有に失敗しました", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Text("PNG共有", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (battingOnly || mode == 0) {
                        if (!battingOnly && initialPlayerId == null) {
                            Text(
                                text = "※ 個人別のスプリット成績は「打撃成績」タブの各選手詳細から見られます",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "走者状況別",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        battingSplits.runnerRows.forEach { row ->
                            BattingSplitBarRow(row = row)
                        }

                        Text(
                            text = "アウトカウント別",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        battingSplits.outRows.forEach { row ->
                            BattingSplitBarRow(row = row)
                        }
                    } else {
                        TacticalSummaryCard(tactical = tacticalSplits)
                        if (tacticalSplits.inningSplits.isNotEmpty()) {
                            Text(
                                text = "イニング別 得失点",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            InningSplitBarChart(points = tacticalSplits.inningSplits)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BattingSplitBarRow(
    row: BattingSplitRow,
    animationProgress: Float = 1f
) {
    val barColor = MaterialTheme.colorScheme.primary
    val oneShot = com.example.baseballscoresheet.ui.components.rememberOneShotProgress(
        playKey = "split_bar_${row.label}",
        durationMillis = com.example.baseballscoresheet.ui.components.UiAnimationHelper.DURATION_SPLIT_CHART_MS
    )
    val fraction = ((row.avg ?: 0.0).coerceIn(0.0, 1.0).toFloat() * oneShot * animationProgress.coerceIn(0f, 1f))
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "打率 ${row.avgText}  出塁率 ${row.obpText}  (${row.hits}/${row.ab})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun TacticalSummaryCard(tactical: TeamTacticalSplit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TacticalMetricTile(
                label = "2死得点割合",
                value = tactical.twoOutRunRatePercent?.let { "$it%" } ?: "-",
                sub = "${tactical.twoOutRuns}/${tactical.totalRunsScored}点",
                modifier = Modifier.weight(1f)
            )
            TacticalMetricTile(
                label = "先頭出塁得点率",
                value = tactical.leadoffScoreRatePercent?.let { "$it%" } ?: "-",
                sub = "${tactical.leadoffScoredInnings}/${tactical.leadoffReachedInnings}回",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TacticalMetricTile(
                label = "先攻 勝率",
                value = tactical.visitorWinRatePercent?.let { "$it%" } ?: "-",
                sub = "${tactical.visitorWins}勝/${tactical.visitorGames}試合",
                modifier = Modifier.weight(1f)
            )
            TacticalMetricTile(
                label = "後攻 勝率",
                value = tactical.homeWinRatePercent?.let { "$it%" } ?: "-",
                sub = "${tactical.homeWins}勝/${tactical.homeGames}試合",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TacticalMetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InningSplitBarChart(
    points: List<InningSplitPoint>,
    animationProgress: Float = 1f
) {
    val maxRuns = points.maxOfOrNull { maxOf(it.runsScored, it.runsAllowed) }?.coerceAtLeast(1) ?: 1
    val oneShot = com.example.baseballscoresheet.ui.components.rememberOneShotProgress(
        playKey = "split_inning_chart",
        durationMillis = com.example.baseballscoresheet.ui.components.UiAnimationHelper.DURATION_SPLIT_CHART_MS
    ) * animationProgress.coerceIn(0f, 1f)
    val scoreColor = MaterialTheme.colorScheme.primary
    val allowColor = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        points.forEach { pt ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${pt.inning}回",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(34.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SplitDualBar((pt.runsScored.toFloat() / maxRuns) * oneShot, scoreColor)
                    SplitDualBar((pt.runsAllowed.toFloat() / maxRuns) * oneShot, allowColor)
                }
                Text(
                    text = "得${pt.runsScored}/失${pt.runsAllowed}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(62.dp)
                )
            }
        }
    }
}

@Composable
private fun SplitDualBar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}
