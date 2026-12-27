package com.example.baseballscoresheet.ui.score

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.theme.BallGreen
import com.example.baseballscoresheet.theme.StrikeAmber
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import kotlinx.coroutines.delay

/**
 * 攻守交代時に画面上部へオーバーレイ表示するフローティングバナー。
 * 1行目: 回全体のサマリー / 2行目以降: 投手別1行ずつ。
 * 6秒で自動消去し、×で即閉じ、本体タップで詳細シートを開ける。
 */
@Composable
fun InningChangeSummaryOverlayBanner(
    data: InningChangeBannerData?,
    onTapDetail: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(data) {
        if (data != null) {
            delay(6000L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = data != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        data?.let { banner ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clickable {
                        onDismiss()
                        onTapDetail()
                    }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = banner.headerText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    banner.pitcherLines.forEach { line ->
                        Text(
                            text = line.lineText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "タップで詳細シートを表示",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * 試合中に投球数ゲージをタップして開く投手コンディション分析シート。
 */
@Composable
fun PitcherConditionBottomSheet(
    records: List<PitchRecord>,
    pitcherId: Long,
    pitcherName: String,
    pitchLimitMax: Int,
    onDismiss: () -> Unit
) {
    val snapshot = remember(records, pitcherId, pitcherName) {
        analyzePitcherCondition(records, pitcherId, pitcherName)
    }

    AppFormBottomSheet(
        title = "投手コンディション：$pitcherName",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (snapshot.hasConsecutiveWalks) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "連続四死球あり — リズム・球数の確認をおすすめします",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionMetricCard(
                    label = "総球数",
                    value = if (pitchLimitMax > 0) "${snapshot.totalPitches}/$pitchLimitMax" else "${snapshot.totalPitches}",
                    modifier = Modifier.weight(1f)
                )
                ConditionMetricCard(
                    label = "通算S率",
                    value = snapshot.strikeRatePercent?.let { "$it%" } ?: "-",
                    modifier = Modifier.weight(1f)
                )
                ConditionMetricCard(
                    label = "初球S率",
                    value = snapshot.firstPitchStrikeRatePercent?.let { "$it%" } ?: "-",
                    modifier = Modifier.weight(1f)
                )
                ConditionMetricCard(
                    label = "四死球",
                    value = "${snapshot.walks + snapshot.hbp}",
                    modifier = Modifier.weight(1f)
                )
            }

            StrikeBallRatioBar(
                strikes = snapshot.totalStrikes,
                balls = snapshot.totalBalls
            )

            RecentTenPitchesRow(recentPitches = snapshot.recentPitches)

            if (snapshot.byInning.isNotEmpty()) {
                Text(
                    text = "イニング別球数",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                snapshot.byInning.forEach { inningStat ->
                    InningPitchRow(stat = inningStat)
                }
            } else {
                Text(
                    text = "まだ投球記録がありません",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ConditionMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StrikeBallRatioBar(strikes: Int, balls: Int) {
    val total = (strikes + balls)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ストライク $strikes",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = StrikeAmber
            )
            Text(
                text = "ボール $balls",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = BallGreen
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (total > 0) {
                if (strikes > 0) {
                    Box(
                        modifier = Modifier
                            .weight(strikes.toFloat() / total)
                            .fillMaxHeight()
                            .background(StrikeAmber)
                    )
                }
                if (balls > 0) {
                    Box(
                        modifier = Modifier
                            .weight(balls.toFloat() / total)
                            .fillMaxHeight()
                            .background(BallGreen)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentTenPitchesRow(recentPitches: List<Boolean>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "直近10球（左が古い・右が最新）",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
        if (recentPitches.isEmpty()) {
            Text(
                text = "まだ投球がありません",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                recentPitches.forEach { isStrike ->
                    val dotColor = if (isStrike) StrikeAmber else BallGreen
                    val label = if (isStrike) "S" else "B"
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InningPitchRow(stat: InningPitchCount) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.inningLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${stat.pitches}球  /  S率 ${stat.strikeRatePercent?.let { "$it%" } ?: "-"}  /  四死 ${stat.walksOrHbp}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
