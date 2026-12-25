package com.example.baseballscoresheet.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.score.BatterGameStats
import com.example.baseballscoresheet.ui.score.LiveGameState
import com.example.baseballscoresheet.ui.score.PitcherGameStats
import com.example.baseballscoresheet.ui.score.TeamBoxStats

internal data class GameReviewSummary(
    val tags: List<String>,
    val visitorWalksAllowed: Int,
    val homeWalksAllowed: Int,
    val visitorErrors: Int,
    val homeErrors: Int,
    val wildPitches: Int,
    val passedBalls: Int,
    val visitorPitchersText: String,
    val homePitchersText: String,
    val pendingMemos: List<PitchRecord>
)

internal fun buildGameReviewSummary(
    pitchRecords: List<PitchRecord>,
    liveState: LiveGameState,
    visitorShortName: String,
    homeShortName: String,
    visitorPitchers: List<Pair<Player, PitcherGameStats>>,
    homePitchers: List<Pair<Player, PitcherGameStats>>
): GameReviewSummary {
    val totalVisitor = liveState.visitorTotalRuns
    val totalHome = liveState.homeTotalRuns
    var firstScoreLabel: String? = null
    var vRun = 0
    var hRun = 0
    var vLed = false
    var hLed = false
    val inningRuns = mutableMapOf<Pair<Int, Boolean>, Int>()
    var wpCount = 0
    var pbCount = 0

    for (rec in pitchRecords) {
        if (rec.runsScored > 0) {
            if (firstScoreLabel == null) {
                firstScoreLabel = "先制: ${if (rec.isTop) visitorShortName else homeShortName}"
            }
            if (rec.isTop) vRun += rec.runsScored else hRun += rec.runsScored
            if (vRun > hRun) vLed = true else if (hRun > vRun) hLed = true
            val key = rec.inning to rec.isTop
            inningRuns[key] = (inningRuns[key] ?: 0) + rec.runsScored
        }
        if (PlayClassification.isWildPitchRecord(rec)) wpCount++
        if (PlayClassification.isPassedBallRecord(rec)) pbCount++
    }

    val isComeback = (totalVisitor > totalHome && hLed) || (totalHome > totalVisitor && vLed)
    val maxInningEntry = inningRuns.maxByOrNull { it.value }
    val tags = buildList {
        if (firstScoreLabel != null) add(firstScoreLabel)
        if (isComeback) add("逆転勝ち: ${if (totalVisitor > totalHome) visitorShortName else homeShortName}")
        if (maxInningEntry != null && maxInningEntry.value > 0) {
            val inn = maxInningEntry.key.first
            val isTop = maxInningEntry.key.second
            add("最多得点：${inn}回${if (isTop) "表" else "裏"}（${if (isTop) visitorShortName else homeShortName} ${maxInningEntry.value}点）")
        }
    }.take(3)

    fun formatPitchers(entries: List<Pair<Player, PitcherGameStats>>): String {
        val active = entries.filter { it.second.pitchCount > 0 }
        if (active.isEmpty()) return "-"
        return active.joinToString(" → ") { (p, st) ->
            val numPrefix = if (p.defaultUniformNumber >= 0) "#${p.defaultUniformNumber} " else ""
            "$numPrefix${p.name} ${st.pitchCount}球"
        }
    }

    val pendingMemos = pitchRecords
        .filter { rec ->
            rec.isPending || (
                rec.memo.isNotBlank() &&
                    rec.eventType != PitchRecord.EVENT_SUBSTITUTION &&
                    rec.pitchResult != "選手交代" &&
                    rec.eventType != PitchRecord.EVENT_INNING_CHANGE &&
                    rec.pitchResult != "チェンジ" &&
                    rec.playResultDetail != "タイブレーク配置"
                )
        }
        .sortedByDescending { it.isPending }
        .take(5)

    return GameReviewSummary(
        tags = tags,
        // 与四死球は liveState の単一ソースから取得（先攻投手の与四死球 = 後攻攻撃時の四死球）
        visitorWalksAllowed = liveState.homeTeamStats.walks,
        homeWalksAllowed = liveState.visitorTeamStats.walks,
        visitorErrors = liveState.visitorTeamStats.errors,
        homeErrors = liveState.homeTeamStats.errors,
        wildPitches = wpCount,
        passedBalls = pbCount,
        visitorPitchersText = formatPitchers(visitorPitchers),
        homePitchersText = formatPitchers(homePitchers),
        pendingMemos = pendingMemos
    )
}

@Composable
internal fun TeamComparisonStatsTab(
    visitorName: String,
    homeName: String,
    visitorStats: TeamBoxStats,
    homeStats: TeamBoxStats
) {
    Text("チーム成績別表（合計比較）", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(12.dp))

    FlatSectionCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("項目", modifier = Modifier.weight(1.2f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(visitorName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(homeName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            val rows = listOf(
                Triple("得点 (R)", "${visitorStats.runs}", "${homeStats.runs}"),
                Triple("安打 (H)", "${visitorStats.hits}", "${homeStats.hits}"),
                Triple("失策 (E)", "${visitorStats.errors}", "${homeStats.errors}"),
                Triple("打数 (AB)", "${visitorStats.atBats}", "${homeStats.atBats}"),
                Triple("打点 (RBI)", "${visitorStats.rbi}", "${homeStats.rbi}"),
                Triple("四死球 (BB/HBP)", "${visitorStats.walks}", "${homeStats.walks}"),
                Triple("三振 (K)", "${visitorStats.strikeouts}", "${homeStats.strikeouts}"),
                Triple("犠打・犠飛 (SAC)", "${visitorStats.sacrifices}", "${homeStats.sacrifices}"),
                Triple("盗塁 (SB)", "${visitorStats.stolenBases}", "${homeStats.stolenBases}"),
                Triple("残塁 (LOB)", "${visitorStats.leftOnBase}", "${homeStats.leftOnBase}"),
                Triple("併殺打 (DP)", "${visitorStats.doublePlays}", "${homeStats.doublePlays}")
            )

            rows.forEachIndexed { idx, (label, vVal, hVal) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(vVal, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(hVal, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
internal fun BattingStatsTable(
    rows: List<Triple<Int, String, BatterGameStats>>,
    teamTotal: TeamBoxStats
) {
    val hScroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(hScroll)
    ) {
        val minTableW = 344.dp
        Row(
            modifier = Modifier
                .widthIn(min = minTableW)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(8.dp)
        ) {
            Text("打", modifier = Modifier.width(22.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("選手名", modifier = Modifier.width(96.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("打数", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("安打", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("打点", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("得点", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("四死", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("三振", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("打率", modifier = Modifier.width(42.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        rows.forEach { (order, name, st) ->
            Row(
                modifier = Modifier
                    .widthIn(min = minTableW)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$order", modifier = Modifier.width(22.dp), fontSize = 12.sp, maxLines = 1)
                Text(name, modifier = Modifier.width(96.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${st.atBats}", modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                Text("${st.hits}", modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, color = if (st.hits > 0) MaterialTheme.colorScheme.primary else Color.Unspecified, maxLines = 1)
                Text("${st.rbi}", modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                Text("${st.runs}", modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                Text("${st.walks + st.hbp}", modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                Text("${st.strikeouts}", modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                Text(st.battingAverage, modifier = Modifier.width(42.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1)
            }
            HorizontalDivider(
                modifier = Modifier.widthIn(min = minTableW),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        }

        val teamAvg = com.example.baseballscoresheet.data.StatsFormatter.rate3(
            if (teamTotal.atBats > 0) teamTotal.hits.toDouble() / teamTotal.atBats else null
        )
        Row(
            modifier = Modifier
                .widthIn(min = minTableW)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("計", modifier = Modifier.width(22.dp), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text("チーム合計", modifier = Modifier.width(96.dp), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${teamTotal.atBats}", modifier = Modifier.width(30.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text("${teamTotal.hits}", modifier = Modifier.width(30.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text("${teamTotal.rbi}", modifier = Modifier.width(30.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text("${teamTotal.runs}", modifier = Modifier.width(30.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text("${teamTotal.walks}", modifier = Modifier.width(30.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text("${teamTotal.strikeouts}", modifier = Modifier.width(30.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text(teamAvg, modifier = Modifier.width(42.dp), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 1)
        }
    }
}

@Composable
internal fun TeamCombinedExportBar(
    visitorName: String,
    homeName: String,
    selectedIsVisitor: Boolean,
    onSelectSide: (Boolean) -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit
) {
    val selectedTeamName = if (selectedIsVisitor) visitorName else homeName
    FlatSectionCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "チーム別に打撃・投手成績を1枚画像で出力",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedIsVisitor,
                    onClick = { onSelectSide(true) },
                    label = { Text("先攻: $visitorName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !selectedIsVisitor,
                    onClick = { onSelectSide(false) },
                    label = { Text("後攻: $homeName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onShare,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${selectedTeamName.take(8)}を1枚で共有",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onSave,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.55f).heightIn(min = 44.dp)
                ) {
                    Text("保存", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
