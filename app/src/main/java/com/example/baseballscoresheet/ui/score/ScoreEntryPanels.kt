package com.example.baseballscoresheet.ui.score

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Redo
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.detail.ScoreSheetRenderer
import com.example.baseballscoresheet.ui.toPositionShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)

/**
 * 投球・打撃ボタン群を視覚的にカテゴライズする枠コンポーネント
 */
@Composable
internal fun ActionCategorySection(
    title: String,
    hint: String,
    containerColor: Color,
    isCompact: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val refined = LocalRefinedUi.current
    Surface(
        shape = RoundedCornerShape(if (refined) 12.dp else 14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (refined) 0.7f else 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (isCompact) 7.dp else 8.dp,
                vertical = if (isCompact) 4.dp else 6.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (refined) FontWeight.Bold else FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (trailingAction != null) {
                    trailingAction()
                } else {
                    Text(
                        text = hint,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            content()
        }
    }
}

@Composable
internal fun CompactScoreboardCard(
    visitorName: String,
    homeName: String,
    live: LiveGameState,
    isGameFinished: Boolean
) {
    val refined = LocalRefinedUi.current
    val displayInnings = maxOf(7, live.inning)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (refined) 12.dp else 14.dp),
        colors = CardDefaults.cardColors(containerColor = com.example.baseballscoresheet.theme.ScoreboardBg)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "チーム",
                    modifier = Modifier.width(68.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = com.example.baseballscoresheet.theme.ScoreboardMuted
                )
                Row(modifier = Modifier.weight(1f)) {
                    for (i in 1..displayInnings) {
                        val isCur = i == live.inning
                        Text(
                            text = "$i",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            fontWeight = if (isCur) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isCur) com.example.baseballscoresheet.theme.ScoreboardHighlight else com.example.baseballscoresheet.theme.ScoreboardMuted
                        )
                    }
                }
                Text("R", modifier = Modifier.width(24.dp), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = com.example.baseballscoresheet.theme.ScoreboardAccent)
                Text("H", modifier = Modifier.width(22.dp), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.example.baseballscoresheet.theme.ScoreboardMuted)
                Text("E", modifier = Modifier.width(22.dp), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.example.baseballscoresheet.theme.ScoreboardMuted)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp), color = com.example.baseballscoresheet.theme.ScoreboardDivider)

            ScoreboardTeamRow(
                name = visitorName,
                isTopTeam = true,
                isActive = live.isTop && !isGameFinished,
                live = live,
                isGameFinished = isGameFinished,
                displayInnings = displayInnings,
                scores = live.visitorInningScores,
                battedInnings = live.visitorBattedInnings,
                runs = live.visitorTotalRuns,
                hits = live.visitorTeamStats.hits,
                errors = live.visitorTeamStats.errors
            )
            Spacer(modifier = Modifier.height(2.dp))
            ScoreboardTeamRow(
                name = homeName,
                isTopTeam = false,
                isActive = !live.isTop && !isGameFinished,
                live = live,
                isGameFinished = isGameFinished,
                displayInnings = displayInnings,
                scores = live.homeInningScores,
                battedInnings = live.homeBattedInnings,
                runs = live.homeTotalRuns,
                hits = live.homeTeamStats.hits,
                errors = live.homeTeamStats.errors
            )
        }
    }
}

@Composable
internal fun ScoreboardTeamRow(
    name: String,
    isTopTeam: Boolean,
    isActive: Boolean,
    live: LiveGameState,
    isGameFinished: Boolean,
    displayInnings: Int,
    scores: List<Int>,
    battedInnings: Set<Int>,
    runs: Int,
    hits: Int,
    errors: Int
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = Modifier.width(68.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isActive) {
                Text("▶", color = com.example.baseballscoresheet.theme.ScoreboardHighlight, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = name,
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) Color.White else com.example.baseballscoresheet.theme.ScoreboardText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(modifier = Modifier.weight(1f)) {
            for (i in 1..displayInnings) {
                val isCurCell = isActive && i == live.inning
                val score = scores.getOrNull(i - 1)
                val label = GameStateReducer.resolveScoreboardCellText(
                    inning = i,
                    isTopTeam = isTopTeam,
                    currentInning = live.inning,
                    currentIsTop = live.isTop,
                    isGameFinished = isGameFinished,
                    score = score,
                    hasTeamBattedInInning = i in battedInnings,
                    visitorTotalRuns = live.visitorTotalRuns,
                    homeTotalRuns = live.homeTotalRuns,
                    emptyPlaceholder = "-"
                )
                val isScored = (label.toIntOrNull() ?: 0) > 0
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (isCurCell) Modifier.background(com.example.baseballscoresheet.theme.ScoreboardHighlight.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
                            else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isScored || isCurCell) FontWeight.ExtraBold else FontWeight.Medium,
                        color = when {
                            isCurCell -> com.example.baseballscoresheet.theme.ScoreboardHighlight
                            isScored -> Color.White
                            label == "0" || label == "X" -> com.example.baseballscoresheet.theme.ScoreboardText
                            else -> com.example.baseballscoresheet.theme.ScoreboardMuted
                        }
                    )
                }
            }
        }
        Text("$runs", modifier = Modifier.width(24.dp), textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = com.example.baseballscoresheet.theme.ScoreboardAccent)
        Text("$hits", modifier = Modifier.width(22.dp), textAlign = TextAlign.Center, fontSize = 12.sp, color = Color.White)
        Text("$errors", modifier = Modifier.width(22.dp), textAlign = TextAlign.Center, fontSize = 12.sp, color = com.example.baseballscoresheet.theme.ScoreboardText)
    }
}

@Composable
internal fun MatchupStatusCard(
    state: ScoreEntryUiState,
    topPitcherLabel: String,
    topPitchCount: Int,
    isTopPitcherActive: Boolean,
    bottomPitcherLabel: String,
    bottomPitchCount: Int,
    isBottomPitcherActive: Boolean,
    pitchLimitWarning: Int,
    pitchLimitMax: Int,
    isCompact: Boolean = false,
    onPitcherClick: () -> Unit,
    onPitchLimitClick: () -> Unit,
    onPitchConditionClick: () -> Unit = {},
    onBatterClick: () -> Unit,
    onPinchHitClick: () -> Unit = {}
) {
    val refined = LocalRefinedUi.current
    val live = state.liveState
    val isDark = isSystemInDarkTheme()
    val ballColor = if (isDark) com.example.baseballscoresheet.theme.BallGreenDark else com.example.baseballscoresheet.theme.BallGreen
    val strikeColor = if (isDark) com.example.baseballscoresheet.theme.StrikeAmberDark else com.example.baseballscoresheet.theme.StrikeAmber
    val outColor = if (isDark) com.example.baseballscoresheet.theme.OutRedDark else com.example.baseballscoresheet.theme.OutRed
    val inactiveColor = if (isDark) com.example.baseballscoresheet.theme.BsoInactiveDark else com.example.baseballscoresheet.theme.BsoInactive

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (refined) 12.dp else 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (refined) {
                MaterialTheme.colorScheme.surfaceContainerLowest
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        ),
        border = if (refined) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isCompact) 6.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 4.dp)
        ) {
            // 上段：左（イニング・打者人数・BSOランプ）＋ 右（投球数カードのみ）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
            ) {
                Column(modifier = Modifier.width(80.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${live.inning}回${if (live.isTop) "表" else "裏"}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(start = 1.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = "打者 ${live.currentInningBatterCount}人目",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    BsoLampRow("B", live.balls, 3, ballColor, inactiveColor)
                    BsoLampRow("S", live.strikes, 2, strikeColor, inactiveColor)
                    BsoLampRow("O", live.outs, 2, outColor, inactiveColor)
                    if (live.overCountPitchesInAtBat > 0) {
                        Surface(
                            color = if (isDark) Color(0xFF7C2D12).copy(alpha = 0.7f) else Color(0xFFFFEDD5),
                            border = BorderStroke(
                                1.dp,
                                if (isDark) Color(0xFFFB923C).copy(alpha = 0.8f) else Color(0xFFEA580C)
                            ),
                            shape = RoundedCornerShape(if (refined) 6.dp else 999.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = if (refined) "▲ 超過 +${live.overCountPitchesInAtBat}球" else "超過 +${live.overCountPitchesInAtBat}球",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color(0xFFFDBA74) else Color(0xFF9A3412),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                if (refined) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(64.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }

                val pStats = state.currentPitcherStats
                Surface(
                    shape = RoundedCornerShape(if (refined) 8.dp else 10.dp),
                    color = if (refined) Color.Transparent else MaterialTheme.colorScheme.surface,
                    border = if (refined) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (refined) 4.dp else 8.dp, vertical = if (isCompact) 4.dp else 5.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 2.dp else 3.dp)
                    ) {
                        // ヘッダー行タップ＝ルール・球数制限設定（2行構成・48.dp タップ領域）
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onPitchLimitClick)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (refined) {
                                        Icon(
                                            imageVector = Icons.Outlined.SportsBaseball,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = if (pitchLimitMax > 0) "投球数 (上限$pitchLimitMax)" else "投球数・ルール",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = "設定",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "${pStats?.inningsPitchedDisplay ?: "0.0"}回  四死:${(pStats?.walksAllowed ?: 0) + (pStats?.hbpAllowed ?: 0)}  三振:${pStats?.strikeouts ?: 0}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 投手ゲージ行タップ＝コンディション分析
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onPitchConditionClick)
                                .padding(horizontal = 2.dp, vertical = 1.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isCompact) 2.dp else 3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    TeamPitchGaugeRow(
                                        teamLabel = topPitcherLabel,
                                        pitchCount = topPitchCount,
                                        isPitching = isTopPitcherActive,
                                        pitchLimitWarning = pitchLimitWarning,
                                        pitchLimitMax = pitchLimitMax
                                    )
                                }
                                if (isTopPitcherActive) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "投手編集",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable(onClick = onPitcherClick)
                                            .padding(2.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    TeamPitchGaugeRow(
                                        teamLabel = bottomPitcherLabel,
                                        pitchCount = bottomPitchCount,
                                        isPitching = isBottomPitcherActive,
                                        pitchLimitWarning = pitchLimitWarning,
                                        pitchLimitMax = pitchLimitMax
                                    )
                                }
                                if (isBottomPitcherActive) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "投手編集",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable(onClick = onPitcherClick)
                                            .padding(2.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (refined) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            // 下段①：カード全幅・現在打者カード（2行タイト）
            val currentBatterQuickStats = remember(state.pitchRecords, state.currentBatter?.id, live.isTop) {
                state.currentBatter?.let { ScoreStatsUtils.calculateBatterStats(state.pitchRecords, it.id, isTop = live.isTop) }
            }
            val currentBatterPosShort = state.currentBatterLineup?.position
                ?.takeIf { it.isNotBlank() && it != "控え" }
                ?.toPositionShort()
                .orEmpty()
            Surface(
                shape = RoundedCornerShape(if (refined) 8.dp else 10.dp),
                color = if (refined) Color.Transparent else MaterialTheme.colorScheme.surface,
                border = if (refined) null else BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBatterClick)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (refined) 2.dp else 8.dp, vertical = if (isCompact) 3.dp else 5.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 2.dp else 3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = com.example.baseballscoresheet.theme.ButtonBall
                        ) {
                            Text(
                                text = "${state.currentBattingOrderNumber}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = state.currentBatter?.name ?: "打者",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (state.currentBatter?.hasUniformNumber == true) {
                            Text(
                                text = state.currentBatter.uniformNumberTag,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (currentBatterPosShort.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = currentBatterPosShort,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "打者編集",
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            onClick = onPinchHitClick,
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "代打",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    AtBatResultBadgesRow(
                        stats = currentBatterQuickStats,
                        emptyText = "第1打席",
                        showAbHits = false
                    )
                }
            }

            // 下段②：カード全幅・次打者3人（2行タイト）
            val orderList = state.currentOrderList
            val nextBatters = remember(orderList, state.currentBatterIndex, state.allPlayers) {
                if (orderList.isEmpty()) {
                    emptyList()
                } else {
                    val count = minOf(3, orderList.size)
                    (1..count).mapNotNull { offset ->
                        val idx = (state.currentBatterIndex + offset) % orderList.size
                        val lineup = orderList.getOrNull(idx)
                        val player = lineup?.let { l -> state.allPlayers.find { it.id == l.playerId } }
                        if (lineup != null && player != null) {
                            val orderNum = lineup.battingOrder.takeIf { it > 0 } ?: (idx + 1)
                            orderNum to player
                        } else {
                            null
                        }
                    }
                }
            }
            if (nextBatters.isNotEmpty()) {
                if (refined) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    nextBatters.forEach { (orderNum, nextPlayer) ->
                        val nextStats = remember(state.pitchRecords, nextPlayer.id, live.isTop) {
                            ScoreStatsUtils.calculateBatterStats(state.pitchRecords, nextPlayer.id, isTop = live.isTop)
                        }
                        Surface(
                            shape = RoundedCornerShape(if (refined) 6.dp else 7.dp),
                            color = if (refined) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            border = if (refined) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 5.dp, vertical = if (isCompact) 2.5.dp else 3.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = com.example.baseballscoresheet.theme.ButtonBall.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "$orderNum",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = com.example.baseballscoresheet.theme.ButtonBall,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                                        )
                                    }
                                    Text(
                                        text = nextPlayer.name,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                AtBatResultBadgesRow(
                                    stats = nextStats,
                                    emptyText = "-",
                                    compact = true,
                                    showAbHits = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AtBatResultBadgesRow(
    stats: QuickBatterStats?,
    emptyText: String,
    compact: Boolean = false,
    showAbHits: Boolean = true
) {
    if (stats == null || stats.badges.isEmpty()) {
        Text(
            text = emptyText,
            fontSize = if (compact) 9.sp else 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        return
    }
    val isDark = isSystemInDarkTheme()
    val rbiAccentColor = if (isDark) Color(0xFFFFE066) else Color(0xFFB45309)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (showAbHits) {
            Text(
                text = "${stats.ab}-${stats.hits}",
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        stats.badges.forEach { badge ->
            val (bg, fg) = resolvePowerProBadgeColors(badge.category)
            val rbiText = ScoreStatsUtils.formatRbiCircled(badge.rbi)
            val annotatedLabel = buildAnnotatedString {
                append(badge.label)
                if (rbiText.isNotEmpty()) {
                    withStyle(SpanStyle(color = rbiAccentColor, fontWeight = FontWeight.ExtraBold)) {
                        append(rbiText)
                    }
                }
            }
            Surface(
                color = bg,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = annotatedLabel,
                    fontSize = if (compact) 8.5.sp else 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
internal fun BsoLampRow(
    label: String,
    count: Int,
    max: Int,
    activeColor: Color,
    inactiveColor: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = label,
            fontWeight = FontWeight.ExtraBold,
            color = activeColor,
            fontSize = 13.sp,
            modifier = Modifier.width(16.dp)
        )
        for (i in 1..max) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.5.dp)
                    .size(15.dp)
                    .background(if (count >= i) activeColor else inactiveColor, CircleShape)
            )
        }
    }
}

/**
 * 中央左：大きめライブ・ダイヤモンド（占有ベースを赤く拡大表示し、ベース内に背番号を描画）
 */
@Composable
internal fun LiveFieldDiamondPanel(
    hasRunner1: Boolean,
    hasRunner2: Boolean,
    hasRunner3: Boolean,
    runner1Player: Player?,
    runner2Player: Player?,
    runner3Player: Player?,
    onBaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val hasAnyRunner = hasRunner1 || hasRunner2 || hasRunner3
    val numberPaint = remember {
        AndroidPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textAlign = AndroidPaint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    fun runnerBadgeText(player: Player?, baseNumber: Int): String =
        player?.takeIf { it.hasUniformNumber }?.uniformNumberDisplay ?: baseNumber.toString()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF103416),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .clickable {
                when {
                    hasRunner1 -> onBaseClick(1)
                    hasRunner2 -> onBaseClick(2)
                    hasRunner3 -> onBaseClick(3)
                }
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val topMargin = with(density) { 4.dp.toPx() }
            val bottomHintReserve = if (hasAnyRunner) with(density) { 15.dp.toPx() } else with(density) { 5.dp.toPx() }
            val usableH = (h - topMargin - bottomHintReserve).coerceAtLeast(1f)
            val cx = w / 2f
            val r = minOf(usableH * 0.31f, w * 0.27f)
            val cy = topMargin + usableH * 0.52f
            val baseSizePx = (r * 0.34f).coerceIn(
                with(density) { 6.dp.toPx() },
                with(density) { 10.5.dp.toPx() }
            )

            val first = Offset(cx + r, cy)
            val second = Offset(cx, cy - r)
            val third = Offset(cx - r, cy)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val lineStroke = with(density) { 1.8.dp.toPx() }

                val home = Offset(cx, cy + r)
                val mound = Offset(cx, cy)

                val grassLight = Color(0xFF236B2E)
                val grassDark = Color(0xFF1C5A26)
                val dirtColor = Color(0xFFB87B4B)
                val dirtTrackColor = Color(0xFF8C5A34)
                val moundDirtColor = Color(0xFFC48858)

                // 1. 外野ウォーニングトラック
                val fenceEdgeY = h * 0.42f
                val fenceCtrlY = -h * 0.22f
                val trackOffset = h * 0.065f
                val warningTrackPath = Path().apply {
                    moveTo(-w * 0.15f, h * 1.05f)
                    lineTo(-w * 0.15f, fenceEdgeY)
                    quadraticTo(w * 0.5f, fenceCtrlY, w * 1.15f, fenceEdgeY)
                    lineTo(w * 1.15f, h * 1.05f)
                    close()
                }
                drawPath(warningTrackPath, color = dirtTrackColor)

                // 2. 外野フェンス内側の天然芝ストライプ
                val outfieldGrassPath = Path().apply {
                    moveTo(-w * 0.15f, h * 1.05f)
                    lineTo(-w * 0.15f, fenceEdgeY + trackOffset)
                    quadraticTo(w * 0.5f, fenceCtrlY + trackOffset * 1.35f, w * 1.15f, fenceEdgeY + trackOffset)
                    lineTo(w * 1.15f, h * 1.05f)
                    close()
                }
                clipPath(outfieldGrassPath) {
                    val stripeCount = 12
                    val stripeWidth = w / stripeCount
                    for (i in 0 until stripeCount) {
                        drawRect(
                            color = if (i % 2 == 0) grassLight else grassDark,
                            topLeft = Offset(i * stripeWidth, 0f),
                            size = Size(stripeWidth + 1f, h)
                        )
                    }
                }

                // 外野フェンス白線アーチ
                val fenceArcPath = Path().apply {
                    moveTo(-w * 0.15f, fenceEdgeY)
                    quadraticTo(w * 0.5f, fenceCtrlY, w * 1.15f, fenceEdgeY)
                }
                drawPath(fenceArcPath, color = Color.White.copy(alpha = 0.55f), style = Stroke(width = with(density) { 2.dp.toPx() }))

                // 3. 内野ダートエリア（扇形の土）
                val dirtPath = Path().apply {
                    moveTo(home.x, home.y + r * 0.18f)
                    lineTo(first.x + r * 0.32f, first.y + r * 0.08f)
                    cubicTo(
                        first.x + r * 0.45f, second.y - r * 0.28f,
                        third.x - r * 0.45f, second.y - r * 0.28f,
                        third.x - r * 0.32f, third.y + r * 0.08f
                    )
                    close()
                }
                drawPath(dirtPath, color = dirtColor)

                // 4. 内野芝生ダイヤモンド
                val innerGrass = Path().apply {
                    val gr = r * 0.74f
                    moveTo(cx, cy + gr)
                    lineTo(cx + gr, cy)
                    lineTo(cx, cy - gr)
                    lineTo(cx - gr, cy)
                    close()
                }
                drawPath(innerGrass, color = grassLight)

                // マウンド＆各ベース周囲の土サークル
                drawCircle(color = moundDirtColor, radius = r * 0.24f, center = mound)
                drawCircle(color = dirtColor, radius = r * 0.26f, center = home)
                drawCircle(color = dirtColor, radius = r * 0.16f, center = first)
                drawCircle(color = dirtColor, radius = r * 0.16f, center = second)
                drawCircle(color = dirtColor, radius = r * 0.16f, center = third)

                // 5. ファウルライン
                val foulLen = 2.6f
                drawLine(
                    Color.White.copy(alpha = 0.85f),
                    home,
                    Offset(home.x + (first.x - home.x) * foulLen, home.y + (first.y - home.y) * foulLen),
                    strokeWidth = lineStroke
                )
                drawLine(
                    Color.White.copy(alpha = 0.85f),
                    home,
                    Offset(home.x + (third.x - home.x) * foulLen, home.y + (third.y - home.y) * foulLen),
                    strokeWidth = lineStroke
                )

                // 6. ベースライン
                val lineCol = Color.White.copy(alpha = 0.88f)
                drawLine(lineCol, home, first, strokeWidth = lineStroke)
                drawLine(lineCol, first, second, strokeWidth = lineStroke)
                drawLine(lineCol, second, third, strokeWidth = lineStroke)
                drawLine(lineCol, third, home, strokeWidth = lineStroke)

                // ピッチャープレート
                val plateW = (r * 0.28f).coerceAtLeast(with(density) { 6.dp.toPx() })
                val plateH = (r * 0.09f).coerceAtLeast(with(density) { 2.dp.toPx() })
                drawRect(color = Color.White, topLeft = Offset(mound.x - plateW / 2f, mound.y - plateH / 2f), size = Size(plateW, plateH))

                // 7. 各ベース（走者がいる塁は一回り大きい赤ベース＋白枠＋中央に背番号をfontScale非依存で描画）
                fun drawDiamondBase(center: Offset, occupied: Boolean, label: String?) {
                    val s = if (occupied) baseSizePx * 1.42f else baseSizePx * 0.90f
                    val path = Path().apply {
                        moveTo(center.x, center.y - s)
                        lineTo(center.x + s, center.y)
                        lineTo(center.x, center.y + s)
                        lineTo(center.x - s, center.y)
                        close()
                    }
                    drawPath(
                        path = path,
                        color = if (occupied) com.example.baseballscoresheet.theme.RunnerHighlight else Color.White,
                        style = Fill
                    )
                    drawPath(
                        path = path,
                        color = if (occupied) Color.White else com.example.baseballscoresheet.theme.ScoreboardMuted,
                        style = Stroke(width = with(density) { if (occupied) 1.8.dp.toPx() else 1.1.dp.toPx() })
                    )
                    if (occupied && label != null) {
                        val sizeFactor = when {
                            label.length >= 3 -> 0.62f
                            label.length == 2 -> 0.78f
                            else -> 0.95f
                        }
                        numberPaint.textSize = s * sizeFactor
                        val fm = numberPaint.fontMetrics
                        val baselineY = center.y - (fm.ascent + fm.descent) / 2f
                        drawContext.canvas.nativeCanvas.drawText(label, center.x, baselineY, numberPaint)
                    }
                }

                // 本塁（五角形）＆バッターボックス
                val hs = (r * 0.19f).coerceIn(with(density) { 4.dp.toPx() }, with(density) { 6.dp.toPx() })
                val homePath = Path().apply {
                    moveTo(home.x, home.y + hs * 0.45f)
                    lineTo(home.x + hs, home.y - hs * 0.35f)
                    lineTo(home.x + hs, home.y - hs * 1.15f)
                    lineTo(home.x - hs, home.y - hs * 1.15f)
                    lineTo(home.x - hs, home.y - hs * 0.35f)
                    close()
                }
                drawPath(homePath, color = Color.White, style = Fill)
                val boxW = hs * 0.78f
                val boxH = hs * 1.55f
                val boxOff = hs * 1.38f
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x - boxOff - boxW, home.y - boxH * 0.7f), size = Size(boxW, boxH), style = Stroke(width = with(density) { 1.dp.toPx() }))
                drawRect(color = Color.White.copy(alpha = 0.6f), topLeft = Offset(home.x + boxOff, home.y - boxH * 0.7f), size = Size(boxW, boxH), style = Stroke(width = with(density) { 1.dp.toPx() }))

                drawDiamondBase(first, hasRunner1, if (hasRunner1) runnerBadgeText(runner1Player, 1) else null)
                drawDiamondBase(second, hasRunner2, if (hasRunner2) runnerBadgeText(runner2Player, 2) else null)
                drawDiamondBase(third, hasRunner3, if (hasRunner3) runnerBadgeText(runner3Player, 3) else null)
            }

            // 個別ベースタップ領域（赤ベース座標付近）
            val tapSizeDp = 36.dp
            val tapHalfPx = with(density) { (tapSizeDp / 2).toPx() }
            listOf(
                Triple(1, hasRunner1, first),
                Triple(2, hasRunner2, second),
                Triple(3, hasRunner3, third)
            ).forEach { (base, occupied, pos) ->
                if (occupied) {
                    val xDp = with(density) { (pos.x - tapHalfPx).toDp() }
                    val yDp = with(density) { (pos.y - tapHalfPx).toDp() }
                    Box(
                        modifier = Modifier
                            .offset(x = xDp, y = yDp)
                            .size(tapSizeDp)
                            .clickable { onBaseClick(base) }
                    )
                }
            }

            // 走者あり時のみ下端中央に控えめなタップヒントを表示（半透明ピルで白線との重なりを回避）
            if (hasAnyRunner) {
                Text(
                    text = "タップで走塁",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * サブ操作バー左端：走塁イベント用のフリック対応ボタン（走者なし時は無効化してモード豹変・誤Undoを防止）
 */
@Composable
internal fun ContextualQuickFlickButton(
    hasRunners: Boolean,
    onOpenRunnerEvent: (initialEvent: String?) -> Unit,
    onOpenPickoff: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlickActionButton(
        label = "走塁",
        subHint = if (hasRunners) "→盗 ←DS ↑暴 ↓牽" else "走者なし",
        containerColor = if (hasRunners) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (hasRunners) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        centerPopupLabel = "走塁入力",
        flickLabels = mapOf(
            FlickDirection.RIGHT to "盗塁 (S)",
            FlickDirection.LEFT to "ディレード (DS)",
            FlickDirection.UP to "暴投 (WP)",
            FlickDirection.DOWN to "牽制"
        ),
        enabled = hasRunners,
        onTap = { onOpenRunnerEvent(null) },
        onFlick = { dir ->
            when (dir) {
                FlickDirection.RIGHT -> onOpenRunnerEvent("盗塁")
                FlickDirection.LEFT -> onOpenRunnerEvent("ディレードスチール")
                FlickDirection.UP -> onOpenRunnerEvent("暴投")
                FlickDirection.DOWN -> onOpenPickoff()
                else -> Unit
            }
        },
        modifier = modifier
    )
}

/**
 * 中央右：イニング実況ログカード（直近プレイ複数行表示＋ワンタップ戻す）
 */
@Composable
internal fun InningPlayLogCard(
    inning: Int,
    isTop: Boolean,
    records: List<PitchRecord>,
    allPlayers: List<Player>,
    canUndo: Boolean,
    canRedo: Boolean,
    onOpenFullHistory: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentHalfRecords = remember(records, inning, isTop) {
        records.filter { it.inning == inning && it.isTop == isTop }
            .sortedByDescending { it.id }
            .take(8)
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val refined = LocalRefinedUi.current
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenFullHistory)
                ) {
                    if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "${inning}${if (isTop) "表" else "裏"} 履歴",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = "1つ戻す",
                            modifier = Modifier.size(18.dp),
                            tint = if (canUndo) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            }
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = canRedo,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Redo,
                            contentDescription = "1つやり直す",
                            modifier = Modifier.size(18.dp),
                            tint = if (canRedo) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            }
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(onClick = onOpenFullHistory)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (currentHalfRecords.isEmpty()) {
                    Text(
                        text = "この回のプレイ記録はまだありません。\n下の投球または打撃ボタンから入力してください。",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    currentHalfRecords.forEachIndexed { idx, record ->
                        val logBadge = ScoreStatsUtils.formatPlayLogBadge(record)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            if (logBadge != null) {
                                val (bgColor, fgColor) = resolvePowerProBadgeColors(logBadge.category)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = bgColor,
                                    border = BorderStroke(0.8.dp, fgColor.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = logBadge.label,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fgColor,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = formatRecordSummary(record, allPlayers, includeInning = false),
                                fontSize = 11.sp,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (idx == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (record.runsScored > 0) {
                                Text(
                                    text = "+${record.runsScored}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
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
 * 最上部（スコアボードの上）：試合時間バー（開始〜終了時刻＋残り時間＋経過時間ゲージ、タップで設定）
 */
@Composable
internal fun GameTimeBannerCard(
    startTime: String,
    endTime: String,
    remainingMinutes: Int?,
    durationMinutes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasTimeRange = startTime.isNotBlank() && endTime.isNotBlank()
    val hasStartOnly = startTime.isNotBlank() && endTime.isBlank()
    val timeColor = when {
        !hasTimeRange || remainingMinutes == null -> MaterialTheme.colorScheme.primary
        remainingMinutes <= 10 -> MaterialTheme.colorScheme.error
        remainingMinutes <= 20 -> com.example.baseballscoresheet.theme.PitchWarningOrange
        else -> MaterialTheme.colorScheme.primary
    }
    val timeProgress = if (hasTimeRange && remainingMinutes != null && durationMinutes > 0) {
        val elapsed = (durationMinutes - remainingMinutes).coerceIn(0, durationMinutes)
        elapsed.toFloat() / durationMinutes.toFloat()
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val refined = LocalRefinedUi.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (refined) AppSpacing.xs else AppSpacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "試合時間",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = when {
                            hasTimeRange -> "$startTime 〜 $endTime"
                            hasStartOnly -> "$startTime〜（制限なし）"
                            else -> "未設定（タップで設定）"
                        },
                        style = if (refined) {
                            MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasTimeRange || hasStartOnly) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = when {
                        hasStartOnly -> "制限なし"
                        !hasTimeRange -> "設定"
                        remainingMinutes == null -> "計測中"
                        remainingMinutes > 0 -> "残 ${remainingMinutes}分"
                        else -> "時間終了"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = timeColor,
                    maxLines = 1
                )
            }
            if (timeProgress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(timeProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(timeColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamPitchGaugeRow(
    teamLabel: String,
    pitchCount: Int,
    isPitching: Boolean,
    pitchLimitWarning: Int,
    pitchLimitMax: Int
) {
    val targetGaugeColor = when {
        pitchLimitMax > 0 && pitchCount >= pitchLimitMax -> MaterialTheme.colorScheme.error
        pitchLimitWarning > 0 && pitchCount >= pitchLimitWarning -> com.example.baseballscoresheet.theme.PitchWarningOrange
        else -> MaterialTheme.colorScheme.primary
    }
    val targetProgress = if (pitchLimitMax > 0) {
        (pitchCount.toFloat() / pitchLimitMax.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animEnabled = com.example.baseballscoresheet.ui.components.UiAnimationHelper.areAnimatorsEnabled()
    val animDuration = if (animEnabled) {
        com.example.baseballscoresheet.ui.components.UiAnimationHelper.DURATION_PITCH_GAUGE_MS
    } else {
        0
    }
    val gaugeColor by androidx.compose.animation.animateColorAsState(
        targetValue = targetGaugeColor,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = animDuration),
        label = "pitchGaugeColor"
    )
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = com.example.baseballscoresheet.ui.components.UiAnimationHelper.standardTween(animDuration),
        label = "pitchGaugeProgress"
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = teamLabel,
                fontSize = 12.sp,
                fontWeight = if (isPitching) FontWeight.Bold else FontWeight.Medium,
                color = if (isPitching) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = if (pitchLimitMax > 0) "$pitchCount/$pitchLimitMax" else "${pitchCount}球",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = gaugeColor,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(gaugeColor)
            )
        }
    }
}

