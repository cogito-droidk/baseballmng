package com.example.baseballscoresheet.ui.detail

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.score.TeamBoxStats
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold

/**
 * 他画面（LineupShareDialog / PracticeShareDialog / UmpireShareDialog）と統一設計の共有ダイアログ
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScoreSheetShareDialog(
    subtitle: String,
    visitorLabel: String,
    homeLabel: String,
    previewIsTop: Boolean,
    onPreviewSideChange: (Boolean) -> Unit,
    previewBitmap: ImageBitmap?,
    onShareImage: () -> Unit,
    onSaveImage: () -> Unit,
    onSharePdf: () -> Unit,
    onShareText: () -> Unit,
    onCopyText: () -> Unit,
    onOpenHighlightShare: () -> Unit,
    onZoomPreview: () -> Unit,
    onDismiss: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }

    ShareFullScreenDialogScaffold(
        title = "スコアシート共有",
        subtitle = subtitle,
        onDismiss = onDismiss,
        actions = {
            Button(
                onClick = onShareImage,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("画像を共有")
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "その他出力")
                }
                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("試合ハイライト・LINE速報を作成") },
                        onClick = { showMoreMenu = false; onOpenHighlightShare() }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("テキストで共有（LINE等）") },
                        onClick = { showMoreMenu = false; onShareText() }
                    )
                    DropdownMenuItem(
                        text = { Text("試合結果テキストをコピー") },
                        onClick = { showMoreMenu = false; onCopyText() }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("A4 PDFで共有（先攻・後攻）") },
                        onClick = { showMoreMenu = false; onSharePdf() }
                    )
                    DropdownMenuItem(
                        text = { Text("表示中シートを端末に保存 (PNG)") },
                        onClick = { showMoreMenu = false; onSaveImage() }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = previewIsTop,
                    onClick = { onPreviewSideChange(true) },
                    modifier = Modifier.weight(1f),
                    label = { Text("先攻 ($visitorLabel)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                FilterChip(
                    selected = !previewIsTop,
                    onClick = { onPreviewSideChange(false) },
                    modifier = Modifier.weight(1f),
                    label = { Text("後攻 ($homeLabel)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }

            FlatSectionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        previewBitmap?.let { it.width.coerceAtLeast(1).toFloat() / it.height.coerceAtLeast(1).toFloat() }
                            ?: (ScoreSheetRenderer.PAGE_WIDTH.toFloat() / ScoreSheetRenderer.PAGE_HEIGHT.toFloat())
                    ),
                onClick = onZoomPreview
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
                            contentDescription = "スコアシート共有プレビュー",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }
            }

            Text(
                text = "プレビューをタップでピンチ拡大 ／ 右上メニューからPDF・テキスト出力もできます",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

internal fun createTeamComparisonBitmap(
    game: Game,
    visitorName: String,
    homeName: String,
    visitorStats: TeamBoxStats,
    homeStats: TeamBoxStats,
    totalVisitor: Int,
    totalHome: Int
): Bitmap? {
    val width = 1080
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
    val rowH = 54
    val height = 250 + rows.size * rowH + 60
    val bitmap = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, height) ?: return null
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)

    val titlePaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 36f
        isFakeBoldText = true
    }
    val subPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(71, 85, 105)
        textSize = 22f
    }
    val headerBgPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(226, 232, 240) }
    val headerPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(30, 41, 59)
        textSize = 22f
        isFakeBoldText = true
    }
    val cellPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 24f
    }
    val valPaint = android.graphics.Paint(cellPaint).apply {
        isFakeBoldText = true
        textAlign = android.graphics.Paint.Align.CENTER
    }
    val linePaint = android.graphics.Paint().apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        strokeWidth = 1.5f
    }

    var y = 64f
    canvas.drawText("チーム別成績表", 44f, y, titlePaint)
    y += 38f
    val endReasonSuffix = if (game.endReason.isNotBlank()) "（${game.endReason}）" else ""
    val matchupText = "${game.date}  $visitorName $totalVisitor - $totalHome $homeName$endReasonSuffix"
    val fittedSubPaint = android.graphics.Paint(subPaint).apply {
        val maxW = width - 88f
        val minSize = textSize * 0.6f
        while (textSize > minSize && measureText(matchupText) > maxW) {
            textSize -= 1f
        }
    }
    canvas.drawText(matchupText, 44f, y, fittedSubPaint)
    y += 36f

    canvas.drawRect(44f, y, width - 44f, y + 48f, headerBgPaint)
    val hY = y + 32f
    canvas.drawText("項目", 64f, hY, headerPaint)
    headerPaint.textAlign = android.graphics.Paint.Align.CENTER
    val colMaxW = 236f
    val vHeaderPaint = android.graphics.Paint(headerPaint).apply {
        val minSize = textSize * 0.6f
        while (textSize > minSize && measureText(visitorName.take(10)) > colMaxW) textSize -= 1f
    }
    val hHeaderPaint = android.graphics.Paint(headerPaint).apply {
        val minSize = textSize * 0.6f
        while (textSize > minSize && measureText(homeName.take(10)) > colMaxW) textSize -= 1f
    }
    canvas.drawText(visitorName.take(10), 610f, hY, vHeaderPaint)
    canvas.drawText(homeName.take(10), 870f, hY, hHeaderPaint)
    headerPaint.textAlign = android.graphics.Paint.Align.LEFT
    y += 48f

    rows.forEach { (label, vVal, hVal) ->
        val textY = y + 36f
        canvas.drawText(label, 64f, textY, cellPaint)
        canvas.drawText(vVal, 610f, textY, valPaint)
        canvas.drawText(hVal, 870f, textY, valPaint)
        y += rowH
        canvas.drawLine(44f, y, width - 44f, y, linePaint)
    }
    return bitmap
}

/**
 * 1チーム分の打撃成績＋投手成績を1枚の画像にまとめて描画する
 */
internal fun createTeamStatsSummaryBitmap(
    game: Game,
    teamName: String,
    sideLabel: String,
    visitorName: String,
    homeName: String,
    totalVisitor: Int,
    totalHome: Int,
    battingRows: List<com.example.baseballscoresheet.ui.score.ScoreSheetRow>,
    teamBattingTotal: TeamBoxStats,
    pitchers: List<Pair<Player, com.example.baseballscoresheet.ui.score.PitcherGameStats>>
): Bitmap? {
    val width = 1080
    val battingRowH = 44
    val pitchingRowH = 46
    val pitcherRowCount = maxOf(1, pitchers.size)
    val height = maxOf(
        760,
        210 + (battingRows.size + 1) * battingRowH + 150 + pitcherRowCount * pitchingRowH + 100
    ).coerceAtMost(8192)
    val bitmap = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, height) ?: return null
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)

    val titlePaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 36f
        isFakeBoldText = true
    }
    val sectionPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(30, 58, 138)
        textSize = 26f
        isFakeBoldText = true
    }
    val subPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(71, 85, 105)
        textSize = 22f
    }
    val headerBgPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(226, 232, 240) }
    val totalBgPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(241, 245, 249) }
    val headerPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(30, 41, 59)
        textSize = 20f
        isFakeBoldText = true
    }
    val cellPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 21f
    }
    val linePaint = android.graphics.Paint().apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        strokeWidth = 1.5f
    }

    fun fitText(text: String, paint: android.graphics.Paint, maxW: Float): String {
        if (text.isEmpty() || maxW <= 0f || paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxW) {
            end--
        }
        return text.substring(0, maxOf(1, end)) + "…"
    }
    val maxHeaderTextW = (width - 80f).coerceAtLeast(100f)

    var y = 62f
    canvas.drawText(fitText("$teamName 試合成績（$sideLabel）", titlePaint, maxHeaderTextW), 40f, y, titlePaint)
    y += 38f
    val matchLine = buildString {
        append(game.date)
        if (game.location.isNotBlank()) append("  ${game.location}")
        append("  |  $visitorName $totalVisitor - $totalHome $homeName")
        if (game.endReason.isNotBlank()) append("（${game.endReason}）")
    }
    canvas.drawText(fitText(matchLine, subPaint, maxHeaderTextW), 40f, y, subPaint)
    y += 46f

    // ── セクション1: 打撃成績 ──
    canvas.drawText("■ 打撃成績", 40f, y, sectionPaint)
    y += 14f
    canvas.drawRect(40f, y, width - 40f, y + 38f, headerBgPaint)
    val bHeaderY = y + 26f
    canvas.drawText("打", 52f, bHeaderY, headerPaint)
    canvas.drawText("選手名", 100f, bHeaderY, headerPaint)
    canvas.drawText("打数", 410f, bHeaderY, headerPaint)
    canvas.drawText("安打", 495f, bHeaderY, headerPaint)
    canvas.drawText("打点", 580f, bHeaderY, headerPaint)
    canvas.drawText("得点", 665f, bHeaderY, headerPaint)
    canvas.drawText("四死", 750f, bHeaderY, headerPaint)
    canvas.drawText("三振", 835f, bHeaderY, headerPaint)
    canvas.drawText("打率", 935f, bHeaderY, headerPaint)
    y += 38f

    battingRows.forEach { row ->
        val name = row.players.joinToString(" / ") { it.name }.ifBlank { "-" }
        val st = row.stats
        val textY = y + 30f
        canvas.drawText("${row.battingOrder}", 56f, textY, cellPaint)
        canvas.drawText(name.take(12), 100f, textY, cellPaint)
        canvas.drawText("${st.atBats}", 422f, textY, cellPaint)
        canvas.drawText("${st.hits}", 507f, textY, cellPaint)
        canvas.drawText("${st.rbi}", 592f, textY, cellPaint)
        canvas.drawText("${st.runs}", 677f, textY, cellPaint)
        canvas.drawText("${st.walks + st.hbp}", 762f, textY, cellPaint)
        canvas.drawText("${st.strikeouts}", 847f, textY, cellPaint)
        canvas.drawText(st.battingAverage, 930f, textY, cellPaint.apply { isFakeBoldText = true })
        cellPaint.isFakeBoldText = false
        y += battingRowH
        canvas.drawLine(40f, y, width - 40f, y, linePaint)
    }

    // 打撃 チーム合計行
    canvas.drawRect(40f, y, width - 40f, y + battingRowH, totalBgPaint)
    val totY = y + 30f
    val teamAvg = com.example.baseballscoresheet.data.StatsFormatter.rate3(
        if (teamBattingTotal.atBats > 0) teamBattingTotal.hits.toDouble() / teamBattingTotal.atBats else null
    )
    cellPaint.isFakeBoldText = true
    canvas.drawText("計", 52f, totY, cellPaint)
    canvas.drawText("チーム合計", 100f, totY, cellPaint)
    canvas.drawText("${teamBattingTotal.atBats}", 422f, totY, cellPaint)
    canvas.drawText("${teamBattingTotal.hits}", 507f, totY, cellPaint)
    canvas.drawText("${teamBattingTotal.rbi}", 592f, totY, cellPaint)
    canvas.drawText("${teamBattingTotal.runs}", 677f, totY, cellPaint)
    canvas.drawText("${teamBattingTotal.walks}", 762f, totY, cellPaint)
    canvas.drawText("${teamBattingTotal.strikeouts}", 847f, totY, cellPaint)
    canvas.drawText(teamAvg, 930f, totY, cellPaint)
    cellPaint.isFakeBoldText = false
    y += battingRowH + 46f

    // ── セクション2: 投手成績 ──
    canvas.drawText("■ 投手成績", 40f, y, sectionPaint)
    y += 14f
    canvas.drawRect(40f, y, width - 40f, y + 38f, headerBgPaint)
    val pHeaderY = y + 26f
    canvas.drawText("投手名", 56f, pHeaderY, headerPaint)
    canvas.drawText("投球回", 380f, pHeaderY, headerPaint)
    canvas.drawText("投球数", 495f, pHeaderY, headerPaint)
    canvas.drawText("被安打", 615f, pHeaderY, headerPaint)
    canvas.drawText("与四死", 730f, pHeaderY, headerPaint)
    canvas.drawText("奪三振", 845f, pHeaderY, headerPaint)
    canvas.drawText("失点", 965f, pHeaderY, headerPaint)
    y += 38f

    if (pitchers.isEmpty()) {
        canvas.drawText("登板記録なし", 56f, y + 32f, subPaint)
    } else {
        pitchers.forEach { (pitcher, st) ->
            val textY = y + 32f
            canvas.drawText(pitcher.name.take(12), 56f, textY, cellPaint)
            canvas.drawText(st.inningsPitchedDisplay, 392f, textY, cellPaint)
            canvas.drawText("${st.pitchCount} 球", 500f, textY, cellPaint)
            canvas.drawText("${st.hitsAllowed}", 635f, textY, cellPaint)
            canvas.drawText("${st.walksAllowed + st.hbpAllowed}", 750f, textY, cellPaint)
            canvas.drawText("${st.strikeouts}", 865f, textY, cellPaint)
            canvas.drawText("${st.runsAllowed}", 978f, textY, cellPaint.apply { isFakeBoldText = true })
            cellPaint.isFakeBoldText = false
            y += pitchingRowH
            canvas.drawLine(40f, y, width - 40f, y, linePaint)
        }
    }

    return bitmap
}
