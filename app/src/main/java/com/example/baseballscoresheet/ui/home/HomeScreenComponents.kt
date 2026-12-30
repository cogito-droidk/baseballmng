package com.example.baseballscoresheet.ui.home

import android.content.Intent
import android.net.Uri
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Assignment
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.MenuBook
import com.example.baseballscoresheet.ui.icons.outlined.BarChart
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.DirectionsCar
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Close
import com.example.baseballscoresheet.ui.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import com.example.baseballscoresheet.ui.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.example.baseballscoresheet.*
import com.example.baseballscoresheet.R
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.AppWindowWidthClass
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.ResponsiveWindowPolicy
import com.example.baseballscoresheet.ui.components.SectionLabel

@Composable
internal fun AppUpdateBannerCard(
    updateInfo: AppUpdateInfo,
    onOpenClick: () -> Unit,
    onDismissClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.md, top = AppSpacing.xs, bottom = AppSpacing.xs, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = "新しいバージョンがあります（v${updateInfo.latestVersion}）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onOpenClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "更新",
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onDismissClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "アップデート通知を閉じる",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun WhatsNewDialog(
    versionName: String,
    notes: List<String>,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "v$versionName アップデート完了",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "今回の更新内容",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                notes.forEach { note ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun InitialSetupGuideCard(
    onRegisterTeamClick: () -> Unit,
    onRestoreBackupClick: () -> Unit,
    onDismiss: () -> Unit
) {
    FlatSectionCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "はじめに",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "ガイドを閉じる",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = "まずは自チーム名と選手を登録すると、スコア記録・出欠・スタメン検討がすぐ使えます。他端末からデータを引き継ぐ場合はバックアップ復元をご利用ください。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Button(
                    onClick = onRegisterTeamClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("自チーム・選手を登録する")
                }
                OutlinedButton(
                    onClick = onRestoreBackupClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text("アプリ設定からバックアップ復元")
                }
            }
        }
    }
}

@Composable
internal fun PrimaryFeatureCard(
    title: String,
    metricText: String,
    statusTag: String?,
    icon: ImageVector,
    contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.lg,
    spacious: Boolean = false,
    onClick: () -> Unit
) {
    val refined = LocalRefinedUi.current
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (refined) Modifier.heightIn(min = if (spacious) 78.dp else 48.dp) else Modifier),
        shape = RoundedCornerShape(if (refined) 16.dp else 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        if (refined) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (spacious) 14.dp else AppSpacing.md)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (spacious) 28.dp else 24.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (spacious) 4.dp else 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = title,
                            style = if (spacious) {
                                MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (statusTag != null && spacious) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.42f)
                                )
                            ) {
                                Text(
                                    text = statusTag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.sm,
                                        vertical = 3.dp
                                    )
                                )
                            }
                        }
                    }
                    Text(
                        text = metricText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (statusTag != null && !spacious) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)
                        )
                    ) {
                        Text(
                            text = statusTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(
                                horizontal = AppSpacing.sm,
                                vertical = 2.dp
                            )
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(if (spacious) 22.dp else 20.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    if (statusTag != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)
                            )
                        ) {
                            Text(
                                text = statusTag,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(
                                    horizontal = AppSpacing.sm,
                                    vertical = AppSpacing.xs
                                )
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = metricText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun RefinedTeamStatsCard(
    periodLabel: String,
    recordText: String,
    avgText: String,
    eraText: String,
    contentPadding: androidx.compose.ui.unit.Dp,
    spacious: Boolean = false,
    onClick: () -> Unit
) {
    val dividerHeight = if (spacious) 34.dp else 26.dp
    val numericBaseSize = if (spacious) 22.sp else 17.sp
    val recordBaseSize = if (spacious) 19.sp else 15.sp
    FlatSectionCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = contentPadding),
            verticalArrangement = Arrangement.spacedBy(if (spacious) 10.dp else AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(if (spacious) 18.dp else 16.dp)
                )
                Text(
                    text = "チーム・個人成績",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                NeutralTag(text = periodLabel, accent = true)
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (spacious) 2.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatCell(
                    label = "戦績",
                    value = recordText,
                    baseFontSize = recordBaseSize,
                    minFontSize = 11.sp,
                    emphasizeDigits = true,
                    modifier = Modifier.weight(1.25f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(dividerHeight)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                StatCell(
                    label = "打率",
                    value = avgText,
                    baseFontSize = numericBaseSize,
                    minFontSize = 13.sp,
                    modifier = Modifier.weight(0.88f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(dividerHeight)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                StatCell(
                    label = "防御率",
                    value = eraText,
                    baseFontSize = numericBaseSize,
                    minFontSize = 13.sp,
                    modifier = Modifier.weight(0.88f)
                )
            }
        }
    }
}

@Composable
internal fun StatCell(
    label: String,
    value: String,
    baseFontSize: TextUnit = 15.sp,
    minFontSize: TextUnit = 11.sp,
    emphasizeDigits: Boolean = false,
    modifier: Modifier = Modifier
) {
    var fontSize by remember(value, baseFontSize) { mutableStateOf(baseFontSize) }
    val displayText = remember(value, fontSize, emphasizeDigits) {
        if (!emphasizeDigits) {
            null
        } else {
            val unitSize = (fontSize.value * 0.62f).coerceAtLeast(9f).sp
            buildAnnotatedString {
                value.forEach { ch ->
                    if (ch.isDigit() || ch == '.') {
                        append(ch)
                    } else {
                        withStyle(
                            SpanStyle(
                                fontSize = unitSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        ) {
                            append(ch)
                        }
                    }
                }
            }
        }
    }
    Column(
        modifier = modifier.padding(horizontal = AppSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        val valueStyle = MaterialTheme.typography.titleLarge.copy(
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.15f).sp,
            fontFeatureSettings = "tnum"
        )
        if (displayText != null) {
            Text(
                text = displayText,
                style = valueStyle,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && fontSize.value > minFontSize.value) {
                        fontSize = (fontSize.value - 1f).coerceAtLeast(minFontSize.value).sp
                    }
                }
            )
        } else {
            Text(
                text = value,
                style = valueStyle,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && fontSize.value > minFontSize.value) {
                        fontSize = (fontSize.value - 1f).coerceAtLeast(minFontSize.value).sp
                    }
                }
            )
        }
    }
}

@Composable
internal fun RefinedPrepGridCard(
    summary: HomeSummary,
    contentPadding: androidx.compose.ui.unit.Dp,
    spacious: Boolean = false,
    stackVertical: Boolean,
    onItemClick: (NavKey) -> Unit
) {
    val items = listOf(
        Triple(
            "出欠管理",
            summary.latestAttendanceDate?.let { "最新 $it" } ?: "練習・試合の出欠",
            Icons.AutoMirrored.Outlined.FactCheck to (AttendanceList as NavKey)
        ),
        Triple(
            "練習メニュー",
            summary.latestPracticeDate?.let { "最新 $it" } ?: "タイムテーブル作成",
            Icons.Outlined.CalendarToday to (PracticePlanList as NavKey)
        ),
        Triple(
            "スタメン検討",
            "打順・守備プラン",
            Icons.AutoMirrored.Outlined.Assignment to (LineupPlanList as NavKey)
        ),
        Triple(
            "配車設定",
            summary.latestDispatchDate?.let { "最新 $it" } ?: "車両・配車表共有",
            Icons.Outlined.DirectionsCar to (DispatchPlanList as NavKey)
        ),
        Triple(
            "練習ドリルノート",
            if (summary.drillNoteCount > 0) "登録済み ${summary.drillNoteCount}件" else "メモ・動画ストック",
            Icons.AutoMirrored.Outlined.MenuBook to (DrillNoteList as NavKey)
        ),
        Triple(
            "野球ルール図解",
            "ルール・連係・審判",
            Icons.Outlined.SportsBaseball to (RuleGuide as NavKey)
        )
    )
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        if (stackVertical) {
            items.forEachIndexed { idx, (title, sub, pair) ->
                RefinedPrepCell(
                    title = title,
                    subMetric = sub,
                    icon = pair.first,
                    verticalPadding = contentPadding,
                    spacious = spacious,
                    onClick = { onItemClick(pair.second) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (idx < items.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        } else {
            val rows = items.chunked(2)
            rows.forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEachIndexed { colIdx, (title, sub, pair) ->
                        RefinedPrepCell(
                            title = title,
                            subMetric = sub,
                            icon = pair.first,
                            verticalPadding = contentPadding,
                            spacious = spacious,
                            onClick = { onItemClick(pair.second) },
                            modifier = Modifier.weight(1f)
                        )
                        if (colIdx == 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                    }
                }
                if (rowIdx < rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
internal fun RefinedPrepCell(
    title: String,
    subMetric: String,
    icon: ImageVector,
    verticalPadding: androidx.compose.ui.unit.Dp,
    spacious: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = if (spacious) 66.dp else 48.dp)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (spacious) 14.dp else AppSpacing.md,
                vertical = verticalPadding
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (spacious) 10.dp else AppSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (spacious) 20.dp else 16.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (spacious) 2.dp else 1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (spacious) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subMetric,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SecondaryActionCard(
    title: String,
    subtitle: String,
    statusTag: String?,
    icon: ImageVector,
    highlightSubtitle: Boolean = false,
    contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.lg,
    spaciousIcon: Boolean = false,
    onClick: () -> Unit
) {
    val refined = LocalRefinedUi.current
    FlatSectionCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (refined) Modifier.heightIn(min = if (spaciousIcon) 62.dp else 48.dp) else Modifier)
                .padding(horizontal = AppSpacing.lg, vertical = contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (refined && !spaciousIcon) 18.dp else 22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (refined) 1.dp else 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = title,
                        style = if (highlightSubtitle) {
                            MaterialTheme.typography.labelLarge
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        fontWeight = FontWeight.Medium,
                        color = if (highlightSubtitle) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = if (refined) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (statusTag != null) {
                        NeutralTag(text = statusTag, accent = true)
                    }
                }
                val baseSubtitleStyle = if (highlightSubtitle) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodySmall
                }
                Text(
                    text = subtitle,
                    style = if (refined) {
                        baseSubtitleStyle.copy(fontFeatureSettings = "tnum")
                    } else {
                        baseSubtitleStyle
                    },
                    fontWeight = if (highlightSubtitle) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (highlightSubtitle) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = if (refined) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (refined) 18.dp else 20.dp)
            )
        }
    }
}

@Composable
internal fun CompactToolCard(
    title: String,
    subMetric: String,
    icon: ImageVector,
    contentPadding: androidx.compose.ui.unit.Dp = AppSpacing.md,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FlatSectionCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subMetric,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val PreviewSampleSummary = HomeSummary(
    teamName = "グリーンズ少年野球団",
    playerCount = 14,
    coachCount = 3,
    totalGames = 12,
    activeGameCount = 1,
    latestGameDate = "2026-11-28",
    umpireInProgressLabel = "3回表 進行中",
    statsPeriodLabel = "今年度",
    statsRecordText = "15勝14敗2分",
    statsAvgText = ".255",
    statsEraText = "8.26",
    practicePlanCount = 8,
    latestPracticeDate = "2026-12-06",
    lineupPlanCount = 4,
    drillNoteCount = 15
)

@Preview(showBackground = true)
@Composable
private fun HomeScreenLightPreview() {
    BaseballScoreSheetTheme(darkTheme = false) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenDarkPreview() {
    BaseballScoreSheetTheme(darkTheme = true) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenFirstLaunchPreview() {
    BaseballScoreSheetTheme(darkTheme = false) {
        HomeScreenContent(summary = HomeSummary(), onItemClick = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomeScreenRefinedStandardPreview() {
    BaseballScoreSheetTheme(darkTheme = true, useRefinedUi = true) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}

@Preview(showBackground = true, widthDp = 360, fontScale = 1.15f)
@Composable
private fun HomeScreenRefinedCompactPreview() {
    BaseballScoreSheetTheme(darkTheme = false, useRefinedUi = true) {
        HomeScreenContent(summary = PreviewSampleSummary, onItemClick = {})
    }
}
