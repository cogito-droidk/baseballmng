package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.data.TeamCoopQuest
import com.example.baseballscoresheet.data.TeamGrowthPeriodPoint
import com.example.baseballscoresheet.data.TeamGrowthSummary
import com.example.baseballscoresheet.data.TeamPowerRadar
import com.example.baseballscoresheet.data.TeamTimelineMilestone
import com.example.baseballscoresheet.data.TimelineMilestoneKind
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.SectionLabel
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val QuestClearBg = Color(0xFFFEF3C7)
private val QuestClearFg = Color(0xFFB45309)
private val QuestClearBorder = Color(0xFFF59E0B)

/**
 * 野球ゲーム風「チーム成長年表＆協力クエスト（シーズンミッション）」タブ。
 */
@Composable
fun TeamGrowthQuestTab(
    summary: TeamGrowthSummary,
    onSaveCustomQuestTargets: (Map<String, Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showQuestEditSheet by rememberSaveable { mutableStateOf(false) }
    var isTimelineExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item(key = "team_power_section") {
            SectionLabel(title = "チーム戦力＆称号")
            TeamPowerRadarCard(summary.teamTitle, summary.teamTitleDescription, summary.currentPower)
        }

        item(key = "growth_timeline_chart") {
            SectionLabel(title = "勝率・戦力推移グラフ")
            TeamGrowthLineChartCard(points = summary.growthTimeline)
        }

        item(key = "coop_quests_section") {
            val completedCount = summary.quests.count { it.isCompleted }
            SectionLabel(
                title = "協力クエスト（達成 $completedCount/${summary.quests.size}）",
                trailing = {
                    TextButton(
                        onClick = { showQuestEditSheet = true },
                        contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp)
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text("目標を編集", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
            CoopQuestListCard(quests = summary.quests)
        }

        item(key = "milestones_accordion") {
            val latestMilestone = summary.milestones.firstOrNull()
            val collapsedSubtitle = if (latestMilestone != null) {
                "最新: ${latestMilestone.date} ${latestMilestone.title}"
            } else {
                "タップしてこれまでの記録を表示"
            }
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isTimelineExpanded = !isTimelineExpanded }
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "チーム成長年表（${summary.milestones.size}件）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isTimelineExpanded) "タップして折りたたむ" else collapsedSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Text(
                                text = if (isTimelineExpanded) "閉じる" else "開く",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (isTimelineExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (isTimelineExpanded) "チーム成長年表を閉じる" else "チーム成長年表を開く",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (isTimelineExpanded && summary.milestones.isEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "初勝利や連勝記録、選手の初ヒットなどの記念記録がここに自動で刻まれます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppSpacing.lg)
                        )
                    }
                }
            }
        }

        if (isTimelineExpanded && summary.milestones.isNotEmpty()) {
            itemsIndexed(summary.milestones, key = { _, item -> item.id }) { index, milestone ->
                TimelineMilestoneRow(
                    milestone = milestone,
                    isFirst = index == 0,
                    isLast = index == summary.milestones.lastIndex
                )
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(AppSpacing.xl)) }
    }

    if (showQuestEditSheet) {
        QuestTargetEditSheet(
            quests = summary.quests,
            onDismiss = { showQuestEditSheet = false },
            onSave = { updated ->
                onSaveCustomQuestTargets(updated)
                showQuestEditSheet = false
            }
        )
    }
}

@Composable
private fun TeamPowerRadarCard(
    teamTitle: String,
    teamTitleDescription: String,
    power: TeamPowerRadar
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelTextColor = MaterialTheme.colorScheme.onSurface

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = teamTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = teamTitleDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    AbilityGradeBadge(grade = power.overallGrade)
                    Text(
                        text = "OVR ${power.overallScore}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            val isDarkQuest = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
            Canvas(modifier = Modifier.fillMaxWidth().height(232.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f + 6.dp.toPx()
                val radius = min(size.width, size.height) * 0.34f
                val axisCount = 5
                val labels = power.axisLabels
                val values = power.axisValues
                val grades = power.axisGrades

                fun vertex(i: Int, r: Float): Offset {
                    val rad = (-90.0 + i * 72.0) * PI / 180.0
                    return Offset(cx + (radius * r * cos(rad)).toFloat(), cy + (radius * r * sin(rad)).toFloat())
                }

                for (lv in listOf(0.2f, 0.4f, 0.6f, 0.8f, 1.0f)) {
                    val path = Path().apply {
                        for (i in 0 until axisCount) {
                            val pt = vertex(i, lv)
                            if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                        }
                        close()
                    }
                    drawPath(path, gridColor, style = Stroke(if (lv == 1.0f) 1.5.dp.toPx() else 1.dp.toPx()))
                }
                for (i in 0 until axisCount) {
                    drawLine(axisColor, Offset(cx, cy), vertex(i, 1.0f), strokeWidth = 1.dp.toPx())
                }

                val dataPoints = (0 until axisCount).map { i -> vertex(i, (values[i] / 99f).coerceIn(0.05f, 1.0f)) }
                val dataPath = Path().apply {
                    dataPoints.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
                    close()
                }
                drawPath(dataPath, primaryColor.copy(alpha = 0.24f))
                drawPath(dataPath, primaryColor, style = Stroke(2.5.dp.toPx()))
                dataPoints.forEach { pt ->
                    drawCircle(primaryColor, 4.dp.toPx(), pt)
                    drawCircle(Color.White, 2.dp.toPx(), pt)
                }

                val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = labelTextColor.toArgb()
                    textSize = 11.5.dp.toPx()
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 10.5.dp.toPx()
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val labelRadius = radius + 24.dp.toPx()
                for (i in 0 until axisCount) {
                    val rad = (-90.0 + i * 72.0) * PI / 180.0
                    val lx = cx + (labelRadius * cos(rad)).toFloat()
                    val ly = cy + (labelRadius * sin(rad)).toFloat()
                    val y = when (i) {
                        0 -> ly - 4.dp.toPx()
                        2, 3 -> ly + 8.dp.toPx()
                        else -> ly + 2.dp.toPx()
                    }
                    drawContext.canvas.nativeCanvas.drawText(labels[i], lx, y, labelPaint)
                    valuePaint.color = abilityGradeColor(grades[i], isDark = isDarkQuest).toArgb()
                    drawContext.canvas.nativeCanvas.drawText("${grades[i].label} ${values[i]}", lx, y + 13.dp.toPx(), valuePaint)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                val labels = power.axisLabels
                val values = power.axisValues
                val grades = power.axisGrades
                for (i in labels.indices) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = labels[i],
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(36.dp)
                        )
                        LinearProgressIndicator(
                            progress = { (values[i] / 99f).coerceIn(0f, 1f) },
                            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = abilityGradeColor(grades[i], isDark = isDarkQuest),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        AbilityGradeBadge(grade = grades[i], compact = true)
                        Text(
                            text = String.format(Locale.US, "%2d", values[i]),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamGrowthLineChartCard(points: List<TeamGrowthPeriodPoint>) {
    val powerColor = MaterialTheme.colorScheme.primary
    val winPctColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (points.isEmpty()) {
                Text(
                    text = "試合記録が登録されると月別の総合力・勝率の推移が表示されます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendItem(powerColor, "総合力 (0-99)")
                ChartLegendItem(winPctColor, "累積勝率 (%)")
            }

            Canvas(modifier = Modifier.fillMaxWidth().height(172.dp)) {
                val leftPad = 28.dp.toPx()
                val rightPad = 12.dp.toPx()
                val topPad = 12.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor.toArgb(); textSize = 9.5.dp.toPx(); textAlign = Paint.Align.RIGHT
                }
                val xLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor.toArgb(); textSize = 9.5.dp.toPx(); textAlign = Paint.Align.CENTER
                }
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                for (gv in listOf(0, 25, 50, 75, 100)) {
                    val y = topPad + chartH * (1f - gv / 100f)
                    drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + chartW, y), 1.dp.toPx(), pathEffect = if (gv == 0) null else dash)
                    drawContext.canvas.nativeCanvas.drawText(gv.toString(), leftPad - 6.dp.toPx(), y + 3.dp.toPx(), axisPaint)
                }

                fun xFor(idx: Int): Float = if (points.size == 1) leftPad + chartW / 2f else leftPad + chartW * idx / (points.size - 1)
                fun yFor(v: Float): Float = topPad + chartH * (1f - (v / 100f).coerceIn(0f, 1f))

                val powerOffsets = points.mapIndexed { idx, pt -> Offset(xFor(idx), yFor(pt.power.overallScore.toFloat())) }
                if (powerOffsets.size >= 2) {
                    val path = Path().apply {
                        powerOffsets.forEachIndexed { idx, o -> if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
                    }
                    drawPath(path, powerColor, style = Stroke(2.5.dp.toPx()))
                }

                val winOffsets = points.mapIndexedNotNull { idx, pt ->
                    pt.winPct?.let { Offset(xFor(idx), yFor((it * 100.0).toFloat())) }
                }
                if (winOffsets.size >= 2) {
                    val path = Path().apply {
                        winOffsets.forEachIndexed { idx, o -> if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
                    }
                    drawPath(path, winPctColor, style = Stroke(2.dp.toPx()))
                }

                winOffsets.forEach { drawCircle(winPctColor, 3.5.dp.toPx(), it) }
                powerOffsets.forEach {
                    drawCircle(powerColor, 4.dp.toPx(), it)
                    drawCircle(Color.White, 2.dp.toPx(), it)
                }

                val step = when {
                    points.size <= 6 -> 1
                    points.size <= 12 -> 2
                    else -> 3
                }
                points.forEachIndexed { idx, pt ->
                    if (idx % step == 0 || idx == points.lastIndex) {
                        drawContext.canvas.nativeCanvas.drawText(pt.periodLabel, xFor(idx), size.height - 6.dp.toPx(), xLabelPaint)
                    }
                }
            }

            val latest = points.last()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "最新(${latest.periodLabel}) 累計${latest.games}試合 ${latest.wins}勝${latest.losses}敗" +
                        if (latest.draws > 0) "${latest.draws}分" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    text = "勝率 ${StatsFormatter.rate3(latest.winPct)} / OVR ${latest.power.overallScore}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CoopQuestListCard(quests: List<TeamCoopQuest>) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            quests.forEachIndexed { index, quest ->
                CoopQuestItem(quest)
                if (index < quests.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = AppSpacing.lg)
                    )
                }
            }
        }
    }
}

@Composable
private fun CoopQuestItem(quest: TeamCoopQuest) {
    val barColor = if (quest.isCompleted) QuestClearBorder else MaterialTheme.colorScheme.primary
    val questProgress = com.example.baseballscoresheet.ui.components.rememberOneShotProgress(
        playKey = "quest_${quest.id}",
        durationMillis = com.example.baseballscoresheet.ui.components.UiAnimationHelper.DURATION_QUEST_BAR_MS
    )
    val badgeScale = 0.85f + 0.15f * questProgress
    Column(
        modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Text(
                    text = quest.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (quest.isCustomTarget) NeutralTag(text = "カスタム")
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            if (quest.isCompleted) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = QuestClearBg,
                    border = BorderStroke(1.dp, QuestClearBorder),
                    modifier = Modifier.graphicsLayer {
                        scaleX = badgeScale
                        scaleY = badgeScale
                    }
                ) {
                    Text(
                        text = "🏆 CLEAR!",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = QuestClearFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 2.dp)
                    )
                }
            } else {
                Text(
                    text = String.format(Locale.US, "%d%%", (quest.progressRatio * 100f).toInt()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Text(quest.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(
            progress = { (quest.progressRatio * questProgress).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${quest.currentValue} / ${quest.targetValue} ${quest.unit}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (quest.isCompleted) "ミッション達成！" else "あと ${quest.remaining}${quest.unit}",
                style = MaterialTheme.typography.labelSmall,
                color = if (quest.isCompleted) QuestClearFg else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimelineMilestoneRow(milestone: TeamTimelineMilestone, isFirst: Boolean, isLast: Boolean) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.width(2.dp).height(8.dp).background(if (isFirst) Color.Transparent else lineColor))
            Surface(
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = milestone.badgeEmoji, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (!isLast) Box(modifier = Modifier.width(2.dp).height(36.dp).background(lineColor))
        }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        FlatSectionCard(modifier = Modifier.weight(1f).padding(bottom = AppSpacing.xs)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(milestone.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NeutralTag(text = milestoneKindLabel(milestone.kind))
                }
                Text(
                    text = milestone.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (milestone.subtitle.isNotBlank()) {
                    Text(
                        text = milestone.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun milestoneKindLabel(kind: TimelineMilestoneKind): String = when (kind) {
    TimelineMilestoneKind.FIRST_WIN -> "初勝利"
    TimelineMilestoneKind.WIN_STREAK -> "連勝"
    TimelineMilestoneKind.TOURNAMENT_HIGHLIGHT -> "大会"
    TimelineMilestoneKind.FIRST_HR -> "初本塁打"
    TimelineMilestoneKind.FIRST_HIT -> "初ヒット"
    TimelineMilestoneKind.TEAM_MILESTONE -> "節目の試合"
}

@Composable
private fun QuestTargetEditSheet(
    quests: List<TeamCoopQuest>,
    onDismiss: () -> Unit,
    onSave: (Map<String, Int>) -> Unit
) {
    val inputMap = remember(quests) {
        mutableStateMapOf<String, String>().apply {
            quests.forEach { put(it.id, it.targetValue.toString()) }
        }
    }
    val allValid = quests.all { q ->
        val parsed = inputMap[q.id]?.trim()?.toIntOrNull()
        parsed != null && parsed > 0
    }

    AppFormBottomSheet(
        title = "協力クエストの目標を編集",
        subtitle = "チームのレベルに合わせて目標数値を自由にカスタマイズできます",
        onDismiss = onDismiss,
        confirmText = "保存",
        confirmEnabled = allValid,
        onConfirm = {
            val result = mutableMapOf<String, Int>()
            for (q in quests) {
                val parsed = inputMap[q.id]?.trim()?.toIntOrNull()
                if (parsed != null && parsed > 0 && parsed != q.defaultTargetValue) {
                    result[q.id] = parsed
                }
            }
            onSave(result)
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            quests.forEach { quest ->
                val text = inputMap[quest.id] ?: quest.targetValue.toString()
                val parsed = text.trim().toIntOrNull()
                val isError = parsed == null || parsed <= 0
                OutlinedTextField(
                    shape = AppInputFieldShape,
                    value = text,
                    onValueChange = { raw -> inputMap[quest.id] = raw.filter { it.isDigit() }.take(5) },
                    label = { Text("${quest.title}（${quest.unit}）") },
                    supportingText = {
                        Text(
                            if (isError) "1以上の数値を入力してください"
                            else "既定値: ${quest.defaultTargetValue}${quest.unit} / 現在: ${quest.currentValue}${quest.unit}"
                        )
                    },
                    isError = isError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedButton(
                onClick = { quests.forEach { q -> inputMap[q.id] = q.defaultTargetValue.toString() } },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text("すべての目標を既定値にリセット")
            }
        }
    }
}
