package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.icons.outlined.ZoomIn
import java.util.Locale

/**
 * リーグ星取表（2軸固定総当たりマトリクス・拡大表示・チーム別切替）＋自動順位表＋PNG 書き出し。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeagueStandingView(
    board: TournamentBoard,
    standings: List<LeagueStandingRow>,
    onMatchClick: (BoardMatchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val teams = board.teams
    var viewMode by rememberSaveable(board.id) { mutableIntStateOf(0) } // 0=星取り表, 1=チーム別
    var selectedTeamId by rememberSaveable(board.id) {
        mutableStateOf(teams.firstOrNull { it.isMyTeam }?.id ?: teams.firstOrNull()?.id)
    }
    var highlightedRowId by remember(board.id) { mutableStateOf<String?>(null) }
    var highlightedColId by remember(board.id) { mutableStateOf<String?>(null) }
    var showFullscreenMatrix by remember(board.id) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 1. 総当たりマトリクス / チーム別対戦リスト
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = viewMode == 0,
                            onClick = { viewMode = 0 },
                            label = { Text("星取り表", maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = viewMode == 1,
                            onClick = { viewMode = 1 },
                            label = { Text("チーム別", maxLines = 1, softWrap = false) }
                        )
                    }
                    if (viewMode == 0) {
                        TextButton(onClick = { showFullscreenMatrix = true }) {
                            Icon(
                                imageVector = Icons.Outlined.ZoomIn,
                                contentDescription = "拡大表示",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("拡大", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (viewMode == 0) {
                    Text(
                        text = "マスをタップして結果入力（選択行・列をハイライト）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FrozenLeagueMatrix(
                        board = board,
                        highlightedRowId = highlightedRowId,
                        highlightedColId = highlightedColId,
                        maxBodyHeight = 320.dp,
                        onCellClick = { rowId, colId, match ->
                            highlightedRowId = rowId
                            highlightedColId = colId
                            onMatchClick(match)
                        },
                        onHeaderClick = { rowId, colId ->
                            highlightedRowId = rowId
                            highlightedColId = colId
                        }
                    )
                } else {
                    val activeTeam = teams.firstOrNull { it.id == selectedTeamId } ?: teams.firstOrNull()
                    if (activeTeam != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            teams.forEach { team ->
                                FilterChip(
                                    selected = team.id == activeTeam.id,
                                    onClick = { selectedTeamId = team.id },
                                    label = {
                                        Text(
                                            text = if (team.isMyTeam) "${team.shortName}(自)" else team.shortName,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                        val opponents = teams.filter { it.id != activeTeam.id }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            opponents.forEach { opp ->
                                val match = LeagueStandingCalculator.findMatchForPair(board, activeTeam.id, opp.id)
                                val cell = resolveMatrixCell(
                                    match = match,
                                    rowTeamId = activeTeam.id,
                                    isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                                )
                                Surface(
                                    onClick = { if (match != null) onMatchClick(match) },
                                    enabled = match != null,
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "vs ${opp.name}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (match?.isPlayed == true) "タップして修正" else "未対戦・タップして結果入力",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (match?.isPlayed == true) cell.bgColor else MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = if (match?.isPlayed == true) {
                                                    "${cell.symbol} ${cell.scoreText}".trim()
                                                } else {
                                                    "入力"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (match?.isPlayed == true) cell.fgColor else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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

        // 2. 自動順位表
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "順位表（${board.pointRule.label}）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("順位", modifier = Modifier.width(34.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("チーム", modifier = Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("勝-敗-分", modifier = Modifier.width(56.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("勝率", modifier = Modifier.width(44.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    Text("得失", modifier = Modifier.width(40.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    Text("勝点", modifier = Modifier.width(36.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                }
                HorizontalDivider()
                standings.forEach { row ->
                    Surface(
                        color = if (row.team.isMyTeam) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        } else {
                            Color.Transparent
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${row.rank}",
                                modifier = Modifier.width(34.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = row.team.name,
                                modifier = Modifier.weight(1f),
                                fontSize = 12.sp,
                                fontWeight = if (row.team.isMyTeam) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${row.wins}-${row.losses}-${row.draws}",
                                modifier = Modifier.width(56.dp),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = String.format(Locale.US, "%.3f", row.winRate),
                                modifier = Modifier.width(44.dp),
                                fontSize = 11.sp,
                                textAlign = TextAlign.End
                            )
                            Text(
                                text = if (row.runDiff > 0) "+${row.runDiff}" else "${row.runDiff}",
                                modifier = Modifier.width(40.dp),
                                fontSize = 11.sp,
                                textAlign = TextAlign.End
                            )
                            Text(
                                text = "${row.points}",
                                modifier = Modifier.width(36.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullscreenMatrix) {
        Dialog(
            onDismissRequest = { showFullscreenMatrix = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = "${board.title} 星取表",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { showFullscreenMatrix = false }) {
                                Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(AppSpacing.md)
                ) {
                    FrozenLeagueMatrix(
                        board = board,
                        highlightedRowId = highlightedRowId,
                        highlightedColId = highlightedColId,
                        maxBodyHeight = null,
                        onCellClick = { rowId, colId, match ->
                            highlightedRowId = rowId
                            highlightedColId = colId
                            onMatchClick(match)
                        },
                        onHeaderClick = { rowId, colId ->
                            highlightedRowId = rowId
                            highlightedColId = colId
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FrozenLeagueMatrix(
    board: TournamentBoard,
    highlightedRowId: String?,
    highlightedColId: String?,
    maxBodyHeight: androidx.compose.ui.unit.Dp?,
    onCellClick: (rowId: String, colId: String, match: BoardMatchResult) -> Unit,
    onHeaderClick: (rowId: String?, colId: String?) -> Unit
) {
    val teams = board.teams
    val cellWidth = 58.dp
    val headerWidth = 68.dp
    val rowHeight = 46.dp
    val headerHeight = 34.dp

    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    val crosshairBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)

    Column(modifier = Modifier.fillMaxWidth()) {
        // 固定ヘッダ行（左上コーナー固定 ＋ 上列ヘッダ横追従）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(headerWidth)
                    .height(headerHeight)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                contentAlignment = Alignment.Center
            ) {
                Text("チーム", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.horizontalScroll(horizontalScrollState),
                verticalAlignment = Alignment.CenterVertically
            ) {
                teams.forEach { colTeam ->
                    val isColHighlighted = colTeam.id == highlightedColId
                    Box(
                        modifier = Modifier
                            .width(cellWidth)
                            .height(headerHeight)
                            .background(
                                if (isColHighlighted) crosshairBg else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                            .clickable { onHeaderClick(null, colTeam.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = colTeam.shortName,
                            fontSize = 11.sp,
                            fontWeight = if (isColHighlighted) FontWeight.ExtraBold else FontWeight.Bold,
                            color = if (isColHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 本体エリア（左チーム名列縦追従 ＋ セル2軸追従）
        val bodyModifier = if (maxBodyHeight != null) {
            Modifier
                .heightIn(max = maxBodyHeight)
                .verticalScroll(verticalScrollState)
        } else {
            Modifier.verticalScroll(verticalScrollState)
        }

        Row(modifier = bodyModifier) {
            // 左端固定チーム名列
            Column {
                teams.forEach { rowTeam ->
                    val isRowHighlighted = rowTeam.id == highlightedRowId
                    Box(
                        modifier = Modifier
                            .width(headerWidth)
                            .height(rowHeight)
                            .background(
                                when {
                                    isRowHighlighted -> crosshairBg
                                    rowTeam.isMyTeam -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.surface
                                }
                            )
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                            .clickable { onHeaderClick(rowTeam.id, null) }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = rowTeam.shortName,
                            fontSize = 11.sp,
                            fontWeight = if (rowTeam.isMyTeam || isRowHighlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isRowHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 右側セルマトリクス（横スクロール共有）
            Column(modifier = Modifier.horizontalScroll(horizontalScrollState)) {
                teams.forEach { rowTeam ->
                    val isRowHighlighted = rowTeam.id == highlightedRowId
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        teams.forEach { colTeam ->
                            val isColHighlighted = colTeam.id == highlightedColId
                            if (rowTeam.id == colTeam.id) {
                                Box(
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .height(rowHeight)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("―", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                }
                            } else {
                                val match = LeagueStandingCalculator.findMatchForPair(board, rowTeam.id, colTeam.id)
                                val cell = resolveMatrixCell(
                                    match = match,
                                    rowTeamId = rowTeam.id,
                                    isDark = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                                )
                                val bg = when {
                                    cell.bgColor != Color.Transparent -> cell.bgColor
                                    isRowHighlighted || isColHighlighted -> crosshairBg
                                    else -> Color.Transparent
                                }
                                Box(
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .height(rowHeight)
                                        .background(bg)
                                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                        .clickable(enabled = match != null) {
                                            if (match != null) {
                                                onCellClick(rowTeam.id, colTeam.id, match)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = cell.symbol,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = cell.fgColor
                                        )
                                        if (cell.scoreText.isNotEmpty()) {
                                            Text(
                                                text = cell.scoreText,
                                                fontSize = 10.sp,
                                                color = cell.fgColor,
                                                maxLines = 1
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
    }
}


private data class MatrixCellDisplay(
    val symbol: String,
    val scoreText: String,
    val bgColor: Color,
    val fgColor: Color
)

private fun resolveMatrixCell(
    match: BoardMatchResult?,
    rowTeamId: String,
    isDark: Boolean = false
): MatrixCellDisplay {
    val unplayedFg = if (isDark) Color(0xFF94A3B8) else Color(0xFF6B7280)
    val winBg = if (isDark) Color(0xFF143522) else Color(0xFFDCFCE7)
    val winFg = if (isDark) Color(0xFF86EFAC) else Color(0xFF166534)
    val lossBg = if (isDark) Color(0xFF3D161A) else Color(0xFFFEE2E2)
    val lossFg = if (isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
    val drawBg = if (isDark) Color(0xFF3B280A) else Color(0xFFFEF3C7)
    val drawFg = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
    if (match == null || !match.isPlayed) {
        return MatrixCellDisplay("・", "", Color.Transparent, unplayedFg)
    }
    val rowIsA = match.teamAId == rowTeamId
    return when (match.status) {
        BoardMatchStatus.UNPLAYED -> MatrixCellDisplay("・", "", Color.Transparent, unplayedFg)
        BoardMatchStatus.FORFEIT_A -> if (rowIsA) {
            MatrixCellDisplay("○", "不戦勝", winBg, winFg)
        } else {
            MatrixCellDisplay("●", "不戦敗", lossBg, lossFg)
        }
        BoardMatchStatus.FORFEIT_B -> if (!rowIsA) {
            MatrixCellDisplay("○", "不戦勝", winBg, winFg)
        } else {
            MatrixCellDisplay("●", "不戦敗", lossBg, lossFg)
        }
        BoardMatchStatus.FINAL -> {
            val myScore = if (rowIsA) match.scoreA ?: 0 else match.scoreB ?: 0
            val oppScore = if (rowIsA) match.scoreB ?: 0 else match.scoreA ?: 0
            when {
                myScore > oppScore -> MatrixCellDisplay("○", "$myScore-$oppScore", winBg, winFg)
                myScore < oppScore -> MatrixCellDisplay("●", "$myScore-$oppScore", lossBg, lossFg)
                else -> MatrixCellDisplay("△", "$myScore-$oppScore", drawBg, drawFg)
            }
        }
    }
}

/**
 * リーグ星取表＋順位表を PNG 画像として書き出して共有する。
 */
object LeagueBoardImageExporter {
    private const val MAX_BITMAP_DIM = 8192
    private const val MAX_BITMAP_PIXELS = 8_000_000L

    internal fun computeSafeBitmapScale(rawWidth: Int, rawHeight: Int): Float {
        if (rawWidth <= 0 || rawHeight <= 0) return 1f
        val dimScale = minOf(MAX_BITMAP_DIM.toFloat() / rawWidth, MAX_BITMAP_DIM.toFloat() / rawHeight, 1f)
        val totalPixels = rawWidth.toLong() * rawHeight.toLong()
        val pixelScale = if (totalPixels > MAX_BITMAP_PIXELS) {
            kotlin.math.sqrt(MAX_BITMAP_PIXELS.toDouble() / totalPixels.toDouble()).toFloat()
        } else 1f
        return minOf(dimScale, pixelScale).coerceIn(0.01f, 1f)
    }

    fun renderBitmap(
        board: TournamentBoard,
        standings: List<LeagueStandingRow>
    ): Bitmap? {
        val teamCount = board.teams.size.coerceAtLeast(1)
        val cellW = 104
        val headerW = 140
        val rowH = 64
        val margin = 44
        val headerH = 140
        val footerH = 88
        val width = (margin * 2 + headerW + cellW * teamCount).coerceAtLeast(960)
        val matrixHeight = 48 + rowH * teamCount
        val standingHeight = 76 + standings.size * 48
        val height = headerH + margin + matrixHeight + 36 + standingHeight + margin + footerH

        val scale = computeSafeBitmapScale(width, height)
        val bmpW = (width * scale).toInt().coerceAtLeast(1)
        val bmpH = (height * scale).toInt().coerceAtLeast(1)
        val bitmap = try {
            Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            val fallbackW = (bmpW / 2).coerceAtLeast(1)
            val fallbackH = (bmpH / 2).coerceAtLeast(1)
            runCatching { Bitmap.createBitmap(fallbackW, fallbackH, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        }
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width.toFloat() / width.toFloat(), bitmap.height.toFloat() / height.toFloat())
        canvas.drawColor(0xFFF4F6F4.toInt())

        val subtitle = buildString {
            append("リーグ星取表（${board.pointRule.label}）")
            if (board.tournamentName.isNotBlank()) append(" ・ ${board.tournamentName}")
            append(" ・ ${board.teams.size}チーム")
        }
        StatsImageExporter.drawExportHeader(canvas, width, board.title, subtitle)

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1D5DB.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF111827.toInt()
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }

        val left = margin.toFloat()
        val cardRight = (width - margin).toFloat()
        val cardTop = (headerH + 24).toFloat()
        val cardBottom = (height - footerH - 16).toFloat()
        canvas.drawRoundRect(left - 16f, cardTop, cardRight + 16f, cardBottom, 20f, 20f, cardBgPaint)
        canvas.drawRoundRect(left - 16f, cardTop, cardRight + 16f, cardBottom, 20f, 20f, borderPaint)

        var y = cardTop + 28f

        // マトリクスヘッダ
        fillPaint.color = 0xFFE8F5E9.toInt()
        canvas.drawRect(left, y, left + headerW + cellW * teamCount, y + 48f, fillPaint)
        canvas.drawRect(left, y, left + headerW, y + 48f, borderPaint)
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("チーム", left + headerW / 2f, y + 31f, textPaint)
        board.teams.forEachIndexed { idx, team ->
            val x = left + headerW + idx * cellW
            canvas.drawRect(x, y, x + cellW, y + 48f, borderPaint)
            canvas.drawText(team.shortName, x + cellW / 2f, y + 31f, textPaint)
        }
        y += 48f

        // 各行
        board.teams.forEach { rowTeam ->
            fillPaint.color = if (rowTeam.isMyTeam) 0xFFE8F5E9.toInt() else AndroidColor.WHITE
            canvas.drawRect(left, y, left + headerW, y + rowH, fillPaint)
            canvas.drawRect(left, y, left + headerW, y + rowH, borderPaint)
            textPaint.color = 0xFF111827.toInt()
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, if (rowTeam.isMyTeam) Typeface.BOLD else Typeface.NORMAL)
            canvas.drawText(rowTeam.shortName, left + headerW / 2f, y + rowH / 2f + 7f, textPaint)

            board.teams.forEachIndexed { idx, colTeam ->
                val x = left + headerW + idx * cellW
                if (rowTeam.id == colTeam.id) {
                    fillPaint.color = 0xFFE5E7EB.toInt()
                    canvas.drawRect(x, y, x + cellW, y + rowH, fillPaint)
                    canvas.drawRect(x, y, x + cellW, y + rowH, borderPaint)
                    textPaint.color = 0xFF6B7280.toInt()
                    canvas.drawText("―", x + cellW / 2f, y + rowH / 2f + 7f, textPaint)
                } else {
                    val match = LeagueStandingCalculator.findMatchForPair(board, rowTeam.id, colTeam.id)
                    val cell = resolveMatrixCell(match, rowTeam.id, isDark = false)
                    fillPaint.color = when (cell.symbol) {
                        "○" -> 0xFFDCFCE7.toInt()
                        "●" -> 0xFFFEE2E2.toInt()
                        "△" -> 0xFFFEF3C7.toInt()
                        else -> AndroidColor.WHITE
                    }
                    canvas.drawRect(x, y, x + cellW, y + rowH, fillPaint)
                    canvas.drawRect(x, y, x + cellW, y + rowH, borderPaint)
                    textPaint.color = 0xFF111827.toInt()
                    canvas.drawText(cell.symbol, x + cellW / 2f, y + 26f, textPaint)
                    if (cell.scoreText.isNotEmpty()) {
                        canvas.drawText(cell.scoreText, x + cellW / 2f, y + 50f, textPaint)
                    }
                }
            }
            y += rowH
        }

        // 順位表
        y += 38f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = 0xFF1B5E20.toInt()
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 24f
        canvas.drawText("順位表", left, y, textPaint)
        y += 34f
        textPaint.color = 0xFF111827.toInt()
        textPaint.textSize = 20f
        standings.forEach { row ->
            val line = String.format(
                Locale.US,
                "%d位  %s  (%d勝%d敗%d分)  勝率%.3f  得失%+d  勝点%d",
                row.rank,
                row.team.name,
                row.wins,
                row.losses,
                row.draws,
                row.winRate,
                row.runDiff,
                row.points
            )
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, if (row.team.isMyTeam) Typeface.BOLD else Typeface.NORMAL)
            canvas.drawText(ellipsizeLine(line, textPaint, cardRight - left), left, y, textPaint)
            y += 44f
        }

        StatsImageExporter.drawExportFooter(canvas, width, height, summaryText = subtitle)
        return bitmap
    }

    private fun ellipsizeLine(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
