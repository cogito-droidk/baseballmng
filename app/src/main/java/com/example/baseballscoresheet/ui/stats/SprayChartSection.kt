package com.example.baseballscoresheet.ui.stats

import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils

/**
 * 統計画面（グラフタブ）に表示する打球方向スプレーチャートセクション。
 * グラフタブでは初期折りたたみのアコーディオンカードとして表示する（1A: 案1）。
 * 個人分析は打撃成績タブの個人詳細ダイアログから直接開く（1B: 案B）。
 */
@Composable
fun SprayChartSection(
    records: List<PitchRecord>,
    players: List<Player>,
    filterKey: String,
    modifier: Modifier = Modifier,
    initialPlayerId: Long? = null,
    initiallyExpanded: Boolean = false,
    showAccordionHeader: Boolean = true
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(showAccordionHeader, initiallyExpanded) {
        mutableStateOf(if (showAccordionHeader) initiallyExpanded else true)
    }
    var hitsOnly by rememberSaveable { mutableStateOf(false) }
    var replayTrigger by remember { mutableIntStateOf(0) }

    val chartData = remember(records, initialPlayerId, hitsOnly) {
        calculateSprayChart(
            records = records,
            playerId = initialPlayerId,
            hitsOnly = hitsOnly
        )
    }

    val progress = remember { Animatable(1f) }
    LaunchedEffect(expanded, initialPlayerId, filterKey, hitsOnly, replayTrigger, chartData.totalCount) {
        if (!expanded) return@LaunchedEffect
        val animScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        if (animScale == 0f || chartData.totalCount == 0) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
            )
        }
    }

    val targetLabel = remember(initialPlayerId, players) {
        initialPlayerId?.let { id -> players.find { it.id == id }?.name } ?: "チーム全体"
    }
    val summaryHint = remember(chartData) {
        if (chartData.totalCount == 0) {
            "打球データなし"
        } else {
            "左${chartData.left.sharePercent}% / 中${chartData.center.sharePercent}% / 右${chartData.right.sharePercent}%（${chartData.totalCount}球）"
        }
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
                            text = "打球方向スプレーチャート",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$targetLabel ・ $summaryHint",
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !hitsOnly,
                                onClick = { hitsOnly = false },
                                label = { Text("全打球") }
                            )
                            FilterChip(
                                selected = hitsOnly,
                                onClick = { hitsOnly = true },
                                label = { Text("安打のみ") }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { replayTrigger++ }) {
                                Text("再生", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = {
                                    val bitmap = renderSprayChartBitmap(
                                        data = chartData,
                                        title = "打球方向スプレーチャート（$targetLabel）",
                                        subtitle = if (hitsOnly) "安打のみ" else "全打球"
                                    )
                                    val shared = try {
                                        ShareFileHelper.shareBitmap(
                                            context = context,
                                            bitmap = bitmap,
                                            fileName = ShareFormatUtils.buildExportFileName(
                                                prefix = "spray_chart",
                                                timestamp = System.currentTimeMillis().toString(),
                                                extension = "png"
                                            ),
                                            chooserTitle = "スプレーチャートを共有",
                                            cacheSubDir = "shared_stats"
                                        )
                                    } finally {
                                        bitmap.recycle()
                                    }
                                    if (!shared) {
                                        Toast.makeText(context, "画像の共有に失敗しました", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = chartData.totalCount > 0
                            ) {
                                Text("PNG共有", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (initialPlayerId == null) {
                        Text(
                            text = "※ 個人別の打球方向は「打撃成績」タブの各選手詳細から見られます",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (chartData.totalCount == 0) {
                        Text(
                            text = "対象条件の打球方向データがありません",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        SprayChartCanvas(
                            data = chartData,
                            animationProgress = progress.value
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            SprayBallResult.entries.forEach { result ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(sprayResultComposeColor(result))
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = result.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium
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
