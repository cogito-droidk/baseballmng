package com.example.baseballscoresheet.ui.detail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameFlowSummary
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.ScoreHealthReport
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.score.LiveGameState
import com.example.baseballscoresheet.ui.score.PendingPlayBadge
import com.example.baseballscoresheet.ui.score.ScoreSheetModel

@Composable
internal fun GameDetailOverviewTab(
    game: Game,
    visitorTeam: Team?,
    homeTeam: Team?,
    totalVisitor: Int,
    totalHome: Int,
    pendingPlayCount: Int,
    healthReport: ScoreHealthReport,
    gameFlowSummary: GameFlowSummary,
    pitchRecords: List<PitchRecord>,
    liveState: LiveGameState,
    topSheetModel: ScoreSheetModel,
    bottomSheetModel: ScoreSheetModel,
    previewIsTop: Boolean,
    sheetInningsOverride: Int?,
    previewBitmap: ImageBitmap?,
    isExpandedWidth: Boolean,
    onPreviewSideChange: (Boolean) -> Unit,
    onSheetInningsOverrideChange: (Int?) -> Unit,
    onOpenPendingCheckSheet: () -> Unit,
    onOpenMetaEditDialog: () -> Unit,
    onOpenHealthCheckSheet: () -> Unit,
    onOpenZoomDialog: () -> Unit,
    onOpenShareDialog: () -> Unit,
    onOpenHighlightShareSheet: () -> Unit
) {
    val scoreSummary: @Composable () -> Unit = {
        ScoreSummarySection(
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            totalVisitor = totalVisitor,
            totalHome = totalHome,
            pendingPlayCount = pendingPlayCount,
            onOpenPendingCheckSheet = onOpenPendingCheckSheet,
            onOpenMetaEditDialog = onOpenMetaEditDialog
        )
    }
    val previewSection: @Composable () -> Unit = {
        ScoreSheetPreviewSection(
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            previewIsTop = previewIsTop,
            sheetInningsOverride = sheetInningsOverride,
            previewBitmap = previewBitmap,
            onPreviewSideChange = onPreviewSideChange,
            onSheetInningsOverrideChange = onSheetInningsOverrideChange,
            onOpenZoomDialog = onOpenZoomDialog
        )
    }
    val shareSection: @Composable () -> Unit = {
        GameDetailShareButtonsSection(
            onOpenShareDialog = onOpenShareDialog,
            onOpenHighlightShareSheet = onOpenHighlightShareSheet
        )
    }
    val reviewSection: @Composable () -> Unit = {
        GameReviewSummarySection(
            pitchRecords = pitchRecords,
            liveState = liveState,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            topSheetModel = topSheetModel,
            bottomSheetModel = bottomSheetModel
        )
    }

    if (isExpandedWidth) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(0.42f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                scoreSummary()
                Spacer(modifier = Modifier.height(AppSpacing.md))
                ScoreHealthCheckCard(report = healthReport, onOpenSheet = onOpenHealthCheckSheet)
                Spacer(modifier = Modifier.height(AppSpacing.md))
                GameFlowGraphCard(summary = gameFlowSummary)
                Spacer(modifier = Modifier.height(AppSpacing.md))
                reviewSection()
                Spacer(modifier = Modifier.height(16.dp))
                shareSection()
            }
            Column(
                modifier = Modifier.weight(0.58f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                previewSection()
            }
        }
    } else {
        scoreSummary()
        Spacer(modifier = Modifier.height(AppSpacing.md))
        ScoreHealthCheckCard(report = healthReport, onOpenSheet = onOpenHealthCheckSheet)
        Spacer(modifier = Modifier.height(AppSpacing.md))
        GameFlowGraphCard(summary = gameFlowSummary)
        Spacer(modifier = Modifier.height(AppSpacing.md))
        reviewSection()
        Spacer(modifier = Modifier.height(16.dp))
        previewSection()
        Spacer(modifier = Modifier.height(12.dp))
        shareSection()
    }
}

@Composable
private fun ScoreSummarySection(
    game: Game,
    visitorTeam: Team?,
    homeTeam: Team?,
    totalVisitor: Int,
    totalHome: Int,
    pendingPlayCount: Int,
    onOpenPendingCheckSheet: () -> Unit,
    onOpenMetaEditDialog: () -> Unit
) {
    Text(
        text = game.date,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))

    FlatSectionCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        borderColor = MaterialTheme.colorScheme.primary
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScoreSummaryScoreRow(
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                totalVisitor = totalVisitor,
                totalHome = totalHome,
                pendingPlayCount = pendingPlayCount,
                onOpenPendingCheckSheet = onOpenPendingCheckSheet
            )
            if (game.location.isNotEmpty() || game.memo.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                Spacer(modifier = Modifier.height(8.dp))
                ScoreSummaryMetaRow(location = game.location, memo = game.memo)
            }
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(
                onClick = onOpenMetaEditDialog,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("公式シート情報（大会・天候・審判等）を編集", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ScoreSummaryScoreRow(
    game: Game,
    visitorTeam: Team?,
    homeTeam: Team?,
    totalVisitor: Int,
    totalHome: Int,
    pendingPlayCount: Int,
    onOpenPendingCheckSheet: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val vName = visitorTeam?.name ?: "先攻"
        val hName = homeTeam?.name ?: "後攻"
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(
                text = vName,
                style = teamNameStyle(vName),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text("（先攻）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$totalVisitor - $totalHome",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            if (game.endReason.isNotBlank()) {
                Text(
                    text = game.endReason,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            if (pendingPlayCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                PendingPlayBadge(
                    count = pendingPlayCount,
                    onClick = onOpenPendingCheckSheet
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(
                text = hName,
                style = teamNameStyle(hName),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text("（後攻）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun teamNameStyle(name: String) = when {
    name.length <= 6 -> MaterialTheme.typography.titleMedium
    name.length <= 8 -> MaterialTheme.typography.titleSmall
    else -> MaterialTheme.typography.labelLarge
}

@Composable
private fun ScoreSummaryMetaRow(location: String, memo: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (location.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(4.dp))
                Text(location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (memo.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(4.dp))
                Text(memo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ScoreSheetPreviewSection(
    visitorTeam: Team?,
    homeTeam: Team?,
    previewIsTop: Boolean,
    sheetInningsOverride: Int?,
    previewBitmap: ImageBitmap?,
    onPreviewSideChange: (Boolean) -> Unit,
    onSheetInningsOverrideChange: (Int?) -> Unit,
    onOpenZoomDialog: () -> Unit
) {
    Text("公式スコアシート（タップで拡大）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(6.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        FilterChip(
            selected = previewIsTop,
            onClick = { onPreviewSideChange(true) },
            label = { Text("先攻 (${visitorTeam?.abbreviation ?: "先攻"})") },
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        FilterChip(
            selected = !previewIsTop,
            onClick = { onPreviewSideChange(false) },
            label = { Text("後攻 (${homeTeam?.abbreviation ?: "後攻"})") },
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "枠数:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp)
        )
        val options = listOf<Pair<Int?, String>>(
            null to "既定(${ScorebookConfig.defaultSheetInnings}回)",
            7 to "7回",
            9 to "9回",
            12 to "12回"
        )
        options.forEach { (inn, label) ->
            FilterChip(
                selected = sheetInningsOverride == inn,
                onClick = { onSheetInningsOverrideChange(inn) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }

    FlatSectionCard(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(
                previewBitmap?.let { it.width.coerceAtLeast(1).toFloat() / it.height.coerceAtLeast(1).toFloat() }
                    ?: (ScoreSheetRenderer.PAGE_WIDTH.toFloat() / ScoreSheetRenderer.PAGE_HEIGHT.toFloat())
            )
            .padding(vertical = 8.dp),
        onClick = onOpenZoomDialog
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = "スコアシートプレビュー",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun GameDetailShareButtonsSection(
    onOpenShareDialog: () -> Unit,
    onOpenHighlightShareSheet: () -> Unit
) {
    val refined = LocalRefinedUi.current
    val btnShape = RoundedCornerShape(if (refined) 10.dp else 16.dp)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onOpenShareDialog,
            shape = btnShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "スコアシートを共有・保存",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = if (refined) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onOpenHighlightShareSheet,
            shape = btnShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "試合ハイライト・LINE速報を作成",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (refined) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GameReviewSummarySection(
    pitchRecords: List<PitchRecord>,
    liveState: LiveGameState,
    visitorTeam: Team?,
    homeTeam: Team?,
    topSheetModel: ScoreSheetModel,
    bottomSheetModel: ScoreSheetModel
) {
    if (pitchRecords.isEmpty()) return
    val review = remember(
        pitchRecords,
        liveState,
        visitorTeam,
        homeTeam,
        topSheetModel.opponentPitchers,
        bottomSheetModel.opponentPitchers
    ) {
        val vName = visitorTeam?.abbreviation?.ifBlank { visitorTeam.name } ?: "先攻"
        val hName = homeTeam?.abbreviation?.ifBlank { homeTeam.name } ?: "後攻"
        buildGameReviewSummary(
            pitchRecords = pitchRecords,
            liveState = liveState,
            visitorShortName = vName,
            homeShortName = hName,
            visitorPitchers = bottomSheetModel.opponentPitchers,
            homePitchers = topSheetModel.opponentPitchers
        )
    }

    Spacer(modifier = Modifier.height(12.dp))
    FlatSectionCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "試合ふりかえりサマリー",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (review.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    review.tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            ReviewRow("与四死球（先攻 / 後攻）", "${review.visitorWalksAllowed} / ${review.homeWalksAllowed}")
            ReviewRow("失策（先攻 / 後攻）", "${review.visitorErrors} / ${review.homeErrors}")
            ReviewRow("暴投(WP) ・ 捕逸(PB)", "WP ${review.wildPitches} ・ PB ${review.passedBalls}")
            ReviewRow("登板投手（先攻）", review.visitorPitchersText)
            ReviewRow("登板投手（後攻）", review.homePitchersText)

            if (review.pendingMemos.isNotEmpty()) {
                val isDarkMemo = LocalIsDarkTheme.current
                val memoBg = if (isDarkMemo) Color(0xFF3B280A) else Color(0xFFFEF9C3)
                val memoFg = if (isDarkMemo) Color(0xFFFDE68A) else Color(0xFF713F12)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(memoBg, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "保留・メモ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = memoFg
                    )
                    review.pendingMemos.forEach { rec ->
                        Text(
                            text = "${rec.inning}回${if (rec.isTop) "表" else "裏"}: ${rec.memo.ifBlank { "保留プレイ（要確認）" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = memoFg
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
