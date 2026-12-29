package com.example.baseballscoresheet.ui.stats

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.outlined.ArrowDownward
import com.example.baseballscoresheet.ui.icons.outlined.ArrowUpward
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomMetricFormat
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameResultBrief
import com.example.baseballscoresheet.data.OpponentRecordSummary
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsExportKind
import com.example.baseballscoresheet.data.StatsExporter
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamRecordSummary
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.GameOutcomeBadge
import com.example.baseballscoresheet.ui.components.GameOutcomeBadgeLogic
import com.example.baseballscoresheet.ui.components.SectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


@Composable
internal fun TeamSummaryTab(
    snapshot: TeamStatsSnapshot,
    baseInnings: Int,
    eraRunBasis: EraRunBasis,
    hiddenSummaryKeys: Set<String> = emptySet(),
    onOpenGame: ((gameId: Long, isManual: Boolean) -> Unit)? = null,
    onSelectOpponent: (OpponentRecordSummary) -> Unit = {}
) {
    val rec = snapshot.record
    val bat = snapshot.teamBatting
    val pit = snapshot.teamPitching
    val showRecord = "record" !in hiddenSummaryKeys
    val showRecent = "recent" !in hiddenSummaryKeys
    val showOpponents = "opponents" !in hiddenSummaryKeys
    val showBatting = "batting" !in hiddenSummaryKeys
    val showPitching = "pitching" !in hiddenSummaryKeys
    var isOpponentsExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 勝敗・得失点サマリー
        if (showRecord) {
            SectionLabel(title = "チーム戦績")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "${rec.wins}勝 ${rec.losses}敗 ${rec.draws}分",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "全${rec.games}試合 ・ 勝率 ${StatsFormatter.rate3(rec.winPct)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val diffSign = if (rec.runDiff > 0) "+" else ""
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "得点 ${rec.runsScored} / 失点 ${rec.runsAllowed}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "得失点差 $diffSign${rec.runDiff}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (showRecent && rec.recentGames.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text(
                                text = "直近の試合",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            rec.recentGames.forEach { g ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (onOpenGame != null && g.gameId > 0L) {
                                                Modifier.clickable { onOpenGame(g.gameId, g.isManual) }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        GameOutcomeBadge(
                                            badgeType = GameOutcomeBadgeLogic.fromOutcome(g.outcome),
                                            compact = true
                                        )
                                        Text(
                                            text = "${g.date} vs ${g.opponentName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    Text(
                                        text = "${g.myScore} - ${g.opponentScore}",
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
        }

        // チーム打撃成績
        if (showBatting) {
            SectionLabel(title = "チーム打撃成績（${snapshot.batters.size}名合計）")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    MetricPairRow("チーム打率", StatsFormatter.rate3(bat.avg), "打席 / 打数", "${bat.pa} / ${bat.ab}")
                    MetricPairRow("チーム出塁率", StatsFormatter.rate3(bat.obp), "安打", "${bat.hits}（本${bat.homeRuns}）")
                    MetricPairRow("チーム長打率", StatsFormatter.rate3(bat.slg), "OPS", StatsFormatter.rate3(bat.ops))
                    MetricPairRow("チーム三振率", StatsFormatter.rate3(bat.kRate), "三振", "${bat.strikeouts}")
                    MetricPairRow("チームBB/K", StatsFormatter.decimal2(bat.bbPerK), "四球 / 死球", "${bat.walks} / ${bat.hbp}")
                    MetricPairRow("チームPA/K", StatsFormatter.decimal1(bat.paPerK), "BABIP", StatsFormatter.rate3(bat.babip))
                    val avgRuns = if (rec.games > 0) rec.runsScored.toDouble() / rec.games else null
                    val avgSb = if (rec.games > 0) bat.stolenBases.toDouble() / rec.games else null
                    MetricPairRow(
                        "1試合平均得点",
                        StatsFormatter.decimal2(avgRuns),
                        "得点 / 打点",
                        "${bat.runs} / ${bat.rbi}"
                    )
                    MetricPairRow(
                        "1試合平均盗塁",
                        StatsFormatter.decimal2(avgSb),
                        "盗塁合計",
                        "${bat.stolenBases}"
                    )
                }
            }
        }

        // チーム投球成績
        if (showPitching) {
            SectionLabel(title = "チーム投球成績（${snapshot.pitchers.size}名合計・${baseInnings}回換算）")
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    MetricPairRow(
                        "防御率（${eraRunBasis.label}）",
                        StatsFormatter.decimal2(pit.era),
                        "投球回",
                        pit.inningsDisplay
                    )
                    MetricPairRow("WHIP", StatsFormatter.decimal2(pit.whip), "被安打", "${pit.hitsAllowed}")
                    MetricPairRow("奪三振率", StatsFormatter.decimal2(pit.kPerBase), "奪三振", "${pit.strikeouts}")
                    MetricPairRow("与四球率", StatsFormatter.decimal2(pit.bbPerBase), "与四球 / 与死球", "${pit.walks} / ${pit.hbp}")
                    MetricPairRow("BB/$baseInnings（与四死球率）", StatsFormatter.decimal1(pit.bbHbpPerBase), "失点 / 自責", "${pit.runsAllowed} / ${pit.earnedRuns}")
                    MetricPairRow("K/BB", StatsFormatter.decimal2(pit.kPerBb), "奪三振アウト率", StatsFormatter.percent1(pit.kOutRate))
                    MetricPairRow(
                        "総投球数",
                        if (pit.pitchCount > 0) "${pit.pitchCount}球" else "-",
                        "1回平均球数",
                        StatsFormatter.decimal1(pit.pitchesPerInning)
                    )
                }
            }
        }

        // 対戦チーム別成績一覧（一番下に配置・折りたたみ対応）
        if (showOpponents && snapshot.opponentRecords.isNotEmpty()) {
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isOpponentsExpanded = !isOpponentsExpanded }
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "対戦チーム別成績（${snapshot.opponentRecords.size}チーム）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isOpponentsExpanded) "タップして折りたたむ" else "タップして相手別の勝敗・得失点を表示",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Text(
                                text = if (isOpponentsExpanded) "閉じる" else "開く",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (isOpponentsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (isOpponentsExpanded) "対戦チーム別成績を閉じる" else "対戦チーム別成績を開く",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (isOpponentsExpanded) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "対戦チーム",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "勝-敗-分",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(68.dp)
                                )
                                Text(
                                    text = "勝率",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(46.dp)
                                )
                                Text(
                                    text = "得/失",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(56.dp)
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            snapshot.opponentRecords.forEachIndexed { idx, opp ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectOpponent(opp) }
                                        .padding(vertical = AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opp.opponentName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${opp.games}試合",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${opp.wins}-${opp.losses}-${opp.draws}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(68.dp)
                                    )
                                    Text(
                                        text = StatsFormatter.rate3(opp.winPct),
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(46.dp)
                                    )
                                    Text(
                                        text = "${opp.runsScored}/${opp.runsAllowed}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(56.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MetricPairRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = leftValue,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = rightValue,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private data class BatterColSpec(
    val header: String,
    val width: Dp,
    val sortKey: BatterSortKey?,
    val customMetric: CustomStatsMetric? = null,
    val value: (BatterStats) -> String
)

@Composable
internal fun BatterListTab(
    batters: List<BatterStats>,
    totalBatterCount: Int = batters.size,
    teamGames: Int = 0,
    qualification: BatterQualificationFilter = BatterQualificationFilter(),
    qualifiedPaFactor: Double = com.example.baseballscoresheet.data.AppSettings.DEFAULT_QUALIFIED_PA_FACTOR,
    onQualificationChanged: (BatterQualificationFilter) -> Unit = {},
    onOpenCustomQualification: () -> Unit = {},
    customMetrics: List<CustomStatsMetric>,
    hiddenColumnKeys: Set<String> = emptySet(),
    sortKey: BatterSortKey,
    sortDesc: Boolean,
    onSortClick: (BatterSortKey) -> Unit,
    onOpenCustomMetrics: () -> Unit,
    batterTrends: Map<Long, com.example.baseballscoresheet.data.BatterTrendSummary> = emptyMap(),
    showTrendBadges: Boolean = true,
    trendRecentGames: Int = com.example.baseballscoresheet.data.StatsTrendCalculator.DEFAULT_RECENT_WINDOW_GAMES,
    onToggleTrendBadges: (Boolean) -> Unit = {},
    onSelectTrendWindow: (Int) -> Unit = {},
    onSelectPlayer: (BatterStats) -> Unit
) {
    var preset by rememberSaveable { mutableStateOf(BatterColumnPreset.BASIC) }
    var customSortMetricId by rememberSaveable { mutableStateOf<Long?>(null) }
    var customSortDesc by rememberSaveable { mutableStateOf(true) }
    val hScroll = rememberScrollState()

    val displayedBatters = remember(batters, customMetrics, customSortMetricId, customSortDesc) {
        val activeCustom = customSortMetricId?.let { id -> customMetrics.firstOrNull { it.id == id } }
        if (activeCustom == null) {
            batters
        } else {
            batters.sortedWith { a, b ->
                val va = CustomMetricEvaluator.evaluateBatter(activeCustom.formula, a)
                val vb = CustomMetricEvaluator.evaluateBatter(activeCustom.formula, b)
                val aInvalid = va == null || !va.isFinite()
                val bInvalid = vb == null || !vb.isFinite()
                when {
                    aInvalid && bInvalid -> 0
                    aInvalid -> 1
                    bInvalid -> -1
                    else -> if (customSortDesc) vb.compareTo(va) else va.compareTo(vb)
                }
            }
        }
    }

    val columns = remember(preset, customMetrics, hiddenColumnKeys) {
        val baseCols = when (preset) {
            BatterColumnPreset.BASIC -> listOf(
                BatterColSpec("試合", 48.dp, BatterSortKey.GAMES) { "${it.games}" },
                BatterColSpec("打席", 48.dp, BatterSortKey.PA) { "${it.pa}" },
                BatterColSpec("打数", 48.dp, BatterSortKey.AB) { "${it.ab}" },
                BatterColSpec("安打", 48.dp, BatterSortKey.HITS) { "${it.hits}" },
                BatterColSpec("打率", 60.dp, BatterSortKey.AVG) { StatsFormatter.rate3(it.avg) },
                BatterColSpec("出塁", 60.dp, BatterSortKey.OBP) { StatsFormatter.rate3(it.obp) },
                BatterColSpec("長打", 60.dp, BatterSortKey.SLG) { StatsFormatter.rate3(it.slg) },
                BatterColSpec("OPS", 62.dp, BatterSortKey.OPS) { StatsFormatter.rate3(it.ops) },
                BatterColSpec("得点", 48.dp, BatterSortKey.RUNS) { "${it.runs}" },
                BatterColSpec("打点", 48.dp, BatterSortKey.RBI) { "${it.rbi}" },
                BatterColSpec("盗塁", 48.dp, BatterSortKey.SB) { "${it.stolenBases}" }
            )
            BatterColumnPreset.DISCIPLINE -> listOf(
                BatterColSpec("ISO", 60.dp, BatterSortKey.ISO) { StatsFormatter.rate3(it.iso) },
                BatterColSpec("BABIP", 62.dp, BatterSortKey.BABIP) { StatsFormatter.rate3(it.babip) },
                BatterColSpec("三振率", 62.dp, BatterSortKey.K_RATE) { StatsFormatter.rate3(it.kRate) },
                BatterColSpec("四球", 48.dp, BatterSortKey.WALKS) { "${it.walks}" },
                BatterColSpec("死球", 48.dp, BatterSortKey.HBP) { "${it.hbp}" },
                BatterColSpec("四死球", 56.dp, BatterSortKey.BB_HBP) { "${it.bbAndHbp}" },
                BatterColSpec("三振", 48.dp, BatterSortKey.SO) { "${it.strikeouts}" },
                BatterColSpec("BB/K", 58.dp, BatterSortKey.BB_PER_K) { StatsFormatter.decimal2(it.bbPerK) },
                BatterColSpec("PA/K", 58.dp, BatterSortKey.PA_PER_K) { StatsFormatter.decimal1(it.paPerK) },
                BatterColSpec("RP/G", 58.dp, BatterSortKey.RP_G) { StatsFormatter.decimal1(it.rpPerGame) },
                BatterColSpec("RP/PA", 62.dp, BatterSortKey.RP_PA) { StatsFormatter.rate3(it.rpPerPa) }
            )
            BatterColumnPreset.ADVANCED -> listOf(
                BatterColSpec("得点圏", 62.dp, BatterSortKey.RISP_AVG) { StatsFormatter.rate3(it.rispAvg) },
                BatterColSpec("球/打席", 62.dp, BatterSortKey.P_PA) { StatsFormatter.decimal2(it.pitchesPerPa) },
                BatterColSpec("初球打", 62.dp, null) { StatsFormatter.rate3(it.firstPitchAvg) },
                BatterColSpec("2S打率", 62.dp, null) { StatsFormatter.rate3(it.twoStrikeAvg) },
                BatterColSpec("ゴロ%", 62.dp, null) { StatsFormatter.percent1(it.groundBallRate) },
                BatterColSpec("フライ%", 64.dp, null) { StatsFormatter.percent1(it.flyBallRate) },
                BatterColSpec("ライナー%", 68.dp, null) { StatsFormatter.percent1(it.lineDriveRate) },
                BatterColSpec("左/中/右", 76.dp, null) {
                    if (it.totalDirections > 0) "${it.leftDirection}/${it.centerDirection}/${it.rightDirection}" else "-"
                }
            )
        }
        val combined = if (preset == BatterColumnPreset.BASIC && customMetrics.isNotEmpty()) {
            baseCols + customMetrics.map { m ->
                BatterColSpec(m.name.take(8), 68.dp, null, customMetric = m) { b ->
                    CustomMetricEvaluator.formatValue(CustomMetricEvaluator.evaluateBatter(m.formula, b), m.format)
                }
            }
        } else {
            baseCols
        }
        val filtered = combined.filter { it.header !in hiddenColumnKeys }
        filtered.ifEmpty { combined.take(1) }
    }

    val qualifiedMinPa = BatterQualificationFilter.qualifiedMinPa(teamGames, qualifiedPaFactor)
    val customChipLabel = if (qualification.mode == BatterQualificationFilter.Mode.CUSTOM) {
        qualification.activeLabel(teamGames, qualifiedPaFactor) ?: "条件指定"
    } else {
        "条件指定"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BatterColumnPreset.entries.forEach { p ->
                FilterChip(
                    selected = preset == p,
                    onClick = { preset = p },
                    label = { Text(p.label) }
                )
            }
            AssistChip(
                onClick = onOpenCustomMetrics,
                label = { Text(if (customMetrics.isEmpty()) "＋指標" else "指標(${customMetrics.size})") }
            )
        }

        // 打撃 足切り絞り込みバー
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = qualification.mode == BatterQualificationFilter.Mode.ALL,
                onClick = { onQualificationChanged(BatterQualificationFilter(mode = BatterQualificationFilter.Mode.ALL)) },
                label = { Text("全員", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                modifier = Modifier.heightIn(min = 32.dp)
            )
            if (teamGames > 0) {
                FilterChip(
                    selected = qualification.mode == BatterQualificationFilter.Mode.QUALIFIED,
                    onClick = {
                        onQualificationChanged(BatterQualificationFilter(mode = BatterQualificationFilter.Mode.QUALIFIED))
                    },
                    label = {
                        Text(
                            "規定(${qualifiedMinPa}打席〜)",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.heightIn(min = 32.dp)
                )
            }
            FilterChip(
                selected = qualification.mode == BatterQualificationFilter.Mode.CUSTOM,
                onClick = onOpenCustomQualification,
                label = { Text(customChipLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                modifier = Modifier.heightIn(min = 32.dp)
            )
            if (qualification.isActive && totalBatterCount > 0) {
                Text(
                    text = "${batters.size}/${totalBatterCount}名",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = AppSpacing.xs)
                )
            }
        }

        TrendToggleBar(
            enabled = showTrendBadges,
            recentWindowGames = trendRecentGames,
            onToggleEnabled = onToggleTrendBadges,
            onSelectWindow = onSelectTrendWindow,
            modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.xs)
        )

        if (batters.isEmpty() && totalBatterCount > 0) {
            EmptyStateView(
                icon = Icons.Outlined.BarChart,
                title = "条件を満たす選手がいません",
                description = "足切り条件を緩和または解除すると一覧に表示されます。",
                action = {
                    OutlinedButton(
                        onClick = { onQualificationChanged(BatterQualificationFilter()) }
                    ) {
                        Text("条件を解除")
                    }
                }
            )
        } else if (batters.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.BarChart,
                title = "打撃成績がありません",
                description = "スコア記録または簡易登録から打撃データを追加すると一覧に表示されます。"
            )
        } else {
            // ヘッダー行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(vertical = AppSpacing.sm)
            ) {
                Text(
                    text = "選手",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .width(116.dp)
                        .padding(start = AppSpacing.lg, end = AppSpacing.sm)
                )
                Row(modifier = Modifier.horizontalScroll(hScroll)) {
                    columns.forEach { col ->
                        val isCustomSorted = col.customMetric != null && col.customMetric.id == customSortMetricId
                        val isStdSorted = customSortMetricId == null && col.sortKey != null && col.sortKey == sortKey
                        val isSorted = isCustomSorted || isStdSorted
                        val currentDesc = if (isCustomSorted) customSortDesc else sortDesc
                        Row(
                            modifier = Modifier
                                .width(col.width)
                                .then(
                                    when {
                                        col.sortKey != null -> Modifier.clickable {
                                            customSortMetricId = null
                                            onSortClick(col.sortKey)
                                        }
                                        col.customMetric != null -> Modifier.clickable {
                                            val m = col.customMetric
                                            if (customSortMetricId == m.id) {
                                                customSortDesc = !customSortDesc
                                            } else {
                                                customSortMetricId = m.id
                                                customSortDesc = m.higherIsBetter
                                            }
                                        }
                                        else -> Modifier
                                    }
                                )
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = col.header,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSorted) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSorted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                            if (isSorted) {
                                Icon(
                                    imageVector = if (currentDesc) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.lg))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(displayedBatters, key = { it.playerId }) { b ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPlayer(b) }
                            .padding(vertical = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badge = if (b.uniformNumber >= 0) "#${b.uniformNumber} " else ""
                        val primaryDirection = batterTrends[b.playerId]?.primaryTrend?.direction
                        Row(
                            modifier = Modifier
                                .width(116.dp)
                                .padding(start = AppSpacing.lg, end = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$badge${b.playerName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showTrendBadges && primaryDirection != null) {
                                TrendBadge(direction = primaryDirection, compact = true)
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(hScroll)) {
                            columns.forEach { col ->
                                Text(
                                    text = col.value(b),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .width(col.width)
                                        .padding(horizontal = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.lg))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

private data class PitcherColSpec(
    val header: String,
    val width: Dp,
    val sortKey: PitcherSortKey?,
    val customMetric: CustomStatsMetric? = null,
    val value: (PitcherStats) -> String
)

@Composable
internal fun PitcherListTab(
    pitchers: List<PitcherStats>,
    totalPitcherCount: Int = pitchers.size,
    teamGames: Int = 0,
    qualification: PitcherQualificationFilter = PitcherQualificationFilter(),
    qualifiedInningsFactor: Double = com.example.baseballscoresheet.data.AppSettings.DEFAULT_QUALIFIED_INNINGS_FACTOR,
    onQualificationChanged: (PitcherQualificationFilter) -> Unit = {},
    onOpenCustomQualification: () -> Unit = {},
    customMetrics: List<CustomStatsMetric>,
    hiddenColumnKeys: Set<String> = emptySet(),
    baseInnings: Int,
    sortKey: PitcherSortKey,
    sortDesc: Boolean,
    onSortClick: (PitcherSortKey) -> Unit,
    onOpenCustomMetrics: () -> Unit,
    pitcherTrends: Map<Long, com.example.baseballscoresheet.data.PitcherTrendSummary> = emptyMap(),
    showTrendBadges: Boolean = true,
    trendRecentGames: Int = com.example.baseballscoresheet.data.StatsTrendCalculator.DEFAULT_RECENT_WINDOW_GAMES,
    onToggleTrendBadges: (Boolean) -> Unit = {},
    onSelectTrendWindow: (Int) -> Unit = {},
    onSelectPlayer: (PitcherStats) -> Unit
) {
    var preset by rememberSaveable { mutableStateOf(PitcherColumnPreset.BASIC) }
    var customSortMetricId by rememberSaveable { mutableStateOf<Long?>(null) }
    var customSortDesc by rememberSaveable { mutableStateOf(true) }
    val hScroll = rememberScrollState()

    val displayedPitchers = remember(pitchers, customMetrics, customSortMetricId, customSortDesc) {
        val activeCustom = customSortMetricId?.let { id -> customMetrics.firstOrNull { it.id == id } }
        if (activeCustom == null) {
            pitchers
        } else {
            pitchers.sortedWith { a, b ->
                val va = CustomMetricEvaluator.evaluatePitcher(activeCustom.formula, a)
                val vb = CustomMetricEvaluator.evaluatePitcher(activeCustom.formula, b)
                val aInvalid = va == null || !va.isFinite()
                val bInvalid = vb == null || !vb.isFinite()
                when {
                    aInvalid && bInvalid -> 0
                    aInvalid -> 1
                    bInvalid -> -1
                    else -> if (customSortDesc) vb.compareTo(va) else va.compareTo(vb)
                }
            }
        }
    }

    val columns = remember(preset, baseInnings, customMetrics, hiddenColumnKeys) {
        val baseCols = when (preset) {
            PitcherColumnPreset.BASIC -> listOf(
                PitcherColSpec("登板", 48.dp, PitcherSortKey.GAMES) { "${it.games}" },
                PitcherColSpec("投球回", 56.dp, PitcherSortKey.IP) { it.inningsDisplay },
                PitcherColSpec("球数", 52.dp, PitcherSortKey.PITCHES) { if (it.pitchCount > 0) "${it.pitchCount}" else "-" },
                PitcherColSpec("防御率", 60.dp, PitcherSortKey.ERA) { StatsFormatter.decimal2(it.era) },
                PitcherColSpec("WHIP", 56.dp, PitcherSortKey.WHIP) { StatsFormatter.decimal2(it.whip) },
                PitcherColSpec("失点", 48.dp, PitcherSortKey.RUNS) { "${it.runsAllowed}" },
                PitcherColSpec("被安", 48.dp, PitcherSortKey.HITS) { "${it.hitsAllowed}" },
                PitcherColSpec("奪三振", 54.dp, PitcherSortKey.SO) { "${it.strikeouts}" },
                PitcherColSpec("与四球", 54.dp, PitcherSortKey.WALKS) { "${it.walks}" },
                PitcherColSpec("与死球", 54.dp, PitcherSortKey.HBP) { "${it.hbp}" }
            )
            PitcherColumnPreset.CONTROL -> listOf(
                PitcherColSpec("奪三振率", 64.dp, PitcherSortKey.K_PER_BASE) { StatsFormatter.decimal2(it.kPerBase) },
                PitcherColSpec("与四球率", 64.dp, PitcherSortKey.BB_PER_BASE) { StatsFormatter.decimal2(it.bbPerBase) },
                PitcherColSpec("BB/$baseInnings", 56.dp, PitcherSortKey.BB_HBP_PER_BASE) { StatsFormatter.decimal1(it.bbHbpPerBase) },
                PitcherColSpec("K/BB", 56.dp, PitcherSortKey.K_BB) { StatsFormatter.decimal2(it.kPerBb) },
                PitcherColSpec("K-BB%", 64.dp, PitcherSortKey.K_MINUS_BB) { StatsFormatter.percent1(it.kMinusBbPct) },
                PitcherColSpec("OPW", 54.dp, PitcherSortKey.OPW) { StatsFormatter.decimal1(it.opw) },
                PitcherColSpec("Kアウト%", 68.dp, PitcherSortKey.K_OUT_RATE) { StatsFormatter.percent1(it.kOutRate) },
                PitcherColSpec("球/回", 56.dp, PitcherSortKey.P_IP) { StatsFormatter.decimal1(it.pitchesPerInning) }
            )
            PitcherColumnPreset.ADVANCED -> listOf(
                PitcherColSpec("S%", 60.dp, PitcherSortKey.STRIKE_RATE) { StatsFormatter.percent1(it.strikeRate) },
                PitcherColSpec("初球S%", 64.dp, null) { StatsFormatter.percent1(it.firstPitchStrikeRate) },
                PitcherColSpec("球/打者", 62.dp, null) { StatsFormatter.decimal2(it.pitchesPerBatter) },
                PitcherColSpec("GO/AO", 60.dp, null) { StatsFormatter.decimal2(it.goAoRatio) },
                PitcherColSpec("球/試合", 62.dp, null) { StatsFormatter.decimal1(it.pitchesPerGame) },
                PitcherColSpec("自責点", 56.dp, null) { "${it.earnedRuns}" }
            )
        }
        val combined = if (preset == PitcherColumnPreset.BASIC && customMetrics.isNotEmpty()) {
            baseCols + customMetrics.map { m ->
                PitcherColSpec(m.name.take(8), 68.dp, null, customMetric = m) { p ->
                    CustomMetricEvaluator.formatValue(CustomMetricEvaluator.evaluatePitcher(m.formula, p), m.format)
                }
            }
        } else {
            baseCols
        }
        val filtered = combined.filter { it.header !in hiddenColumnKeys }
        filtered.ifEmpty { combined.take(1) }
    }

    val qualifiedInningsLabel = PitcherQualificationFilter.formatOutsAsInnings(
        PitcherQualificationFilter.qualifiedMinOuts(teamGames, qualifiedInningsFactor)
    )
    val customChipLabel = if (qualification.mode == PitcherQualificationFilter.Mode.CUSTOM) {
        qualification.activeLabel(teamGames, qualifiedInningsFactor) ?: "条件指定"
    } else {
        "条件指定"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PitcherColumnPreset.entries.forEach { p ->
                FilterChip(
                    selected = preset == p,
                    onClick = { preset = p },
                    label = { Text(p.label) }
                )
            }
            AssistChip(
                onClick = onOpenCustomMetrics,
                label = { Text(if (customMetrics.isEmpty()) "＋指標" else "指標(${customMetrics.size})") }
            )
        }

        // 投球 足切り絞り込みバー
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = qualification.mode == PitcherQualificationFilter.Mode.ALL,
                onClick = { onQualificationChanged(PitcherQualificationFilter(mode = PitcherQualificationFilter.Mode.ALL)) },
                label = { Text("全員", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                modifier = Modifier.heightIn(min = 32.dp)
            )
            if (teamGames > 0) {
                FilterChip(
                    selected = qualification.mode == PitcherQualificationFilter.Mode.QUALIFIED,
                    onClick = {
                        onQualificationChanged(PitcherQualificationFilter(mode = PitcherQualificationFilter.Mode.QUALIFIED))
                    },
                    label = {
                        Text(
                            "規定(${qualifiedInningsLabel}回〜)",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.heightIn(min = 32.dp)
                )
            }
            FilterChip(
                selected = qualification.mode == PitcherQualificationFilter.Mode.CUSTOM,
                onClick = onOpenCustomQualification,
                label = { Text(customChipLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                modifier = Modifier.heightIn(min = 32.dp)
            )
            if (qualification.isActive && totalPitcherCount > 0) {
                Text(
                    text = "${pitchers.size}/${totalPitcherCount}名",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = AppSpacing.xs)
                )
            }
        }

        TrendToggleBar(
            enabled = showTrendBadges,
            recentWindowGames = trendRecentGames,
            onToggleEnabled = onToggleTrendBadges,
            onSelectWindow = onSelectTrendWindow,
            modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.xs)
        )

        if (pitchers.isEmpty() && totalPitcherCount > 0) {
            EmptyStateView(
                icon = Icons.Outlined.BarChart,
                title = "条件を満たす選手がいません",
                description = "足切り条件を緩和または解除すると一覧に表示されます。",
                action = {
                    OutlinedButton(
                        onClick = { onQualificationChanged(PitcherQualificationFilter()) }
                    ) {
                        Text("条件を解除")
                    }
                }
            )
        } else if (pitchers.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.BarChart,
                title = "投球成績がありません",
                description = "スコア記録または簡易登録から投球データを追加すると一覧に表示されます。"
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(vertical = AppSpacing.sm)
            ) {
                Text(
                    text = "投手",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .width(116.dp)
                        .padding(start = AppSpacing.lg, end = AppSpacing.sm)
                )
                Row(modifier = Modifier.horizontalScroll(hScroll)) {
                    columns.forEach { col ->
                        val isCustomSorted = col.customMetric != null && col.customMetric.id == customSortMetricId
                        val isStdSorted = customSortMetricId == null && col.sortKey != null && col.sortKey == sortKey
                        val isSorted = isCustomSorted || isStdSorted
                        val currentDesc = if (isCustomSorted) customSortDesc else sortDesc
                        Row(
                            modifier = Modifier
                                .width(col.width)
                                .then(
                                    when {
                                        col.sortKey != null -> Modifier.clickable {
                                            customSortMetricId = null
                                            onSortClick(col.sortKey)
                                        }
                                        col.customMetric != null -> Modifier.clickable {
                                            val m = col.customMetric
                                            if (customSortMetricId == m.id) {
                                                customSortDesc = !customSortDesc
                                            } else {
                                                customSortMetricId = m.id
                                                customSortDesc = m.higherIsBetter
                                            }
                                        }
                                        else -> Modifier
                                    }
                                )
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = col.header,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSorted) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSorted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                            if (isSorted) {
                                Icon(
                                    imageVector = if (currentDesc) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.lg))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(displayedPitchers, key = { it.playerId }) { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPlayer(p) }
                            .padding(vertical = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badge = if (p.uniformNumber >= 0) "#${p.uniformNumber} " else ""
                        val primaryDirection = pitcherTrends[p.playerId]?.primaryTrend?.direction
                        Row(
                            modifier = Modifier
                                .width(116.dp)
                                .padding(start = AppSpacing.lg, end = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$badge${p.playerName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showTrendBadges && primaryDirection != null) {
                                TrendBadge(direction = primaryDirection, compact = true)
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(hScroll)) {
                            columns.forEach { col ->
                                Text(
                                    text = col.value(p),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .width(col.width)
                                        .padding(horizontal = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.lg))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

