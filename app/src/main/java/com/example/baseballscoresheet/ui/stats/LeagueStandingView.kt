package com.example.baseballscoresheet.ui.stats

import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import java.util.Locale

/**
 * リーグ星取表（総当たりマトリクス）＋自動順位表＋PNG 書き出し。
 */
@Composable
fun LeagueStandingView(
    board: TournamentBoard,
    standings: List<LeagueStandingRow>,
    onMatchClick: (BoardMatchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val teams = board.teams
    val cellWidth = 62.dp
    val headerWidth = 68.dp
    val rowHeight = 46.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 1. 総当たりマトリクス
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
                    text = "星取表（マスをタップして結果入力）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Column {
                        // ヘッダ行
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(headerWidth)
                                    .height(32.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("チーム", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            teams.forEach { colTeam ->
                                Box(
                                    modifier = Modifier
                                        .width(cellWidth)
                                        .height(32.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = colTeam.shortName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 各チーム行
                        teams.forEach { rowTeam ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .width(headerWidth)
                                        .height(rowHeight)
                                        .background(
                                            if (rowTeam.isMyTeam) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = rowTeam.shortName,
                                        fontSize = 11.sp,
                                        fontWeight = if (rowTeam.isMyTeam) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                teams.forEach { colTeam ->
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
                                        val cell = resolveMatrixCell(match, rowTeam.id)
                                        Box(
                                            modifier = Modifier
                                                .width(cellWidth)
                                                .height(rowHeight)
                                                .background(cell.bgColor)
                                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                                .clickable(enabled = match != null) {
                                                    if (match != null) onMatchClick(match)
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
}

private data class MatrixCellDisplay(
    val symbol: String,
    val scoreText: String,
    val bgColor: Color,
    val fgColor: Color
)

private fun resolveMatrixCell(match: BoardMatchResult?, rowTeamId: String): MatrixCellDisplay {
    if (match == null || !match.isPlayed) {
        return MatrixCellDisplay("・", "", Color.Transparent, Color(0xFF6B7280))
    }
    val rowIsA = match.teamAId == rowTeamId
    return when (match.status) {
        BoardMatchStatus.UNPLAYED -> MatrixCellDisplay("・", "", Color.Transparent, Color(0xFF6B7280))
        BoardMatchStatus.FORFEIT_A -> if (rowIsA) {
            MatrixCellDisplay("○", "不戦勝", Color(0xFFDCFCE7), Color(0xFF166534))
        } else {
            MatrixCellDisplay("●", "不戦敗", Color(0xFFFEE2E2), Color(0xFF991B1B))
        }
        BoardMatchStatus.FORFEIT_B -> if (!rowIsA) {
            MatrixCellDisplay("○", "不戦勝", Color(0xFFDCFCE7), Color(0xFF166534))
        } else {
            MatrixCellDisplay("●", "不戦敗", Color(0xFFFEE2E2), Color(0xFF991B1B))
        }
        BoardMatchStatus.FINAL -> {
            val myScore = if (rowIsA) match.scoreA ?: 0 else match.scoreB ?: 0
            val oppScore = if (rowIsA) match.scoreB ?: 0 else match.scoreA ?: 0
            when {
                myScore > oppScore -> MatrixCellDisplay("○", "$myScore-$oppScore", Color(0xFFDCFCE7), Color(0xFF166534))
                myScore < oppScore -> MatrixCellDisplay("●", "$myScore-$oppScore", Color(0xFFFEE2E2), Color(0xFF991B1B))
                else -> MatrixCellDisplay("△", "$myScore-$oppScore", Color(0xFFFEF3C7), Color(0xFF92400E))
            }
        }
    }
}

/**
 * リーグ星取表＋順位表を PNG 画像として書き出して共有する。
 */
object LeagueBoardImageExporter {
    fun shareBoardPng(
        context: Context,
        board: TournamentBoard,
        standings: List<LeagueStandingRow>
    ): Boolean {
        val bitmap = renderBitmap(board, standings)
        val fileName = ShareFormatUtils.buildExportFileName(
            prefix = "league_standing",
            timestamp = System.currentTimeMillis().toString(),
            extension = "png"
        )
        return ShareFileHelper.shareBitmap(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = "${board.title} 星取表を共有",
            cacheSubDir = "shared_stats"
        )
    }

    private fun renderBitmap(
        board: TournamentBoard,
        standings: List<LeagueStandingRow>
    ): Bitmap {
        val teamCount = board.teams.size.coerceAtLeast(1)
        val cellW = 104
        val headerW = 140
        val rowH = 64
        val margin = 40
        val width = (margin * 2 + headerW + cellW * teamCount).coerceAtLeast(900)
        val matrixHeight = 48 + rowH * teamCount
        val standingHeight = 80 + standings.size * 48
        val height = margin * 2 + 96 + matrixHeight + 40 + standingHeight

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(AndroidColor.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1B5E20.toInt()
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF4B5563.toInt()
            textSize = 22f
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1D5DB.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF111827.toInt()
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }

        var y = margin + 40f
        canvas.drawText(board.title, margin.toFloat(), y, titlePaint)
        y += 32f
        canvas.drawText("形式: リーグ星取表（${board.pointRule.label}）", margin.toFloat(), y, subPaint)
        y += 28f

        // マトリクスヘッダ
        val left = margin.toFloat()
        fillPaint.color = 0xFFF3F4F6.toInt()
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
                    val cell = resolveMatrixCell(match, rowTeam.id)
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
        y += 40f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 24f
        canvas.drawText("順位表", left, y, textPaint)
        y += 32f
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
            canvas.drawText(line, left, y, textPaint)
            y += 44f
        }

        return bitmap
    }
}
