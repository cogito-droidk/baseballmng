package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * トーナメント山組描画 UI（横スクロール対応・各試合枠タップで結果入力）。
 */
@Composable
fun TournamentBracketView(
    board: TournamentBoard,
    onMatchClick: (BoardMatchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val rounds = TournamentBracketLogic.roundsOf(board)
    val maxRound = rounds.size

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = "トーナメント表（${board.bracketSize}チーム・枠タップで結果入力）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rounds.forEachIndexed { roundIdx, matches ->
                        val roundNumber = roundIdx + 1
                        Column(
                            modifier = Modifier.width(156.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = TournamentBracketLogic.roundLabel(roundNumber, maxRound),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }

                            matches.forEach { match ->
                                BracketMatchCard(
                                    board = board,
                                    match = match,
                                    onClick = { onMatchClick(match) }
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
private fun BracketMatchCard(
    board: TournamentBoard,
    match: BoardMatchResult,
    onClick: () -> Unit
) {
    val teamA = board.teamById(match.teamAId)
    val teamB = board.teamById(match.teamBId)
    val winnerId = match.winnerTeamId()
    val canEdit = !match.isSeedBye && teamA != null && teamB != null

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (winnerId != null) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canEdit, onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            BracketTeamRow(
                name = teamA?.shortName ?: if (match.isSeedBye) "（シード）" else "未定",
                isMyTeam = teamA?.isMyTeam == true,
                isWinner = winnerId != null && winnerId == match.teamAId,
                scoreText = when {
                    match.isSeedBye && teamA != null -> "シード"
                    match.status == BoardMatchStatus.FORFEIT_A -> "不戦勝"
                    match.status == BoardMatchStatus.FINAL -> "${match.scoreA ?: "-"}"
                    else -> ""
                }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
            BracketTeamRow(
                name = teamB?.shortName ?: if (match.isSeedBye) "（シード）" else "未定",
                isMyTeam = teamB?.isMyTeam == true,
                isWinner = winnerId != null && winnerId == match.teamBId,
                scoreText = when {
                    match.isSeedBye && teamB != null -> "シード"
                    match.status == BoardMatchStatus.FORFEIT_B -> "不戦勝"
                    match.status == BoardMatchStatus.FINAL -> "${match.scoreB ?: "-"}"
                    else -> ""
                }
            )
        }
    }
}

@Composable
private fun BracketTeamRow(
    name: String,
    isMyTeam: Boolean,
    isWinner: Boolean,
    scoreText: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            fontSize = 12.sp,
            fontWeight = if (isWinner || isMyTeam) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (isWinner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (scoreText.isNotEmpty()) {
            Text(
                text = scoreText,
                fontSize = 11.sp,
                fontWeight = if (isWinner) FontWeight.ExtraBold else FontWeight.Normal,
                color = if (isWinner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * トーナメント表を PNG 画像として書き出して共有する。
 */
object TournamentBracketImageExporter {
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

    fun renderBitmap(board: TournamentBoard): Bitmap? {
        val rounds = TournamentBracketLogic.roundsOf(board)
        val maxRound = rounds.size.coerceAtLeast(1)
        val firstRoundCount = rounds.firstOrNull()?.size ?: 2
        val margin = 44
        val headerH = 140
        val footerH = 88
        val colWidth = 260
        val colGap = 56
        val cardH = 92
        val cardGap = 24
        val width = (margin * 2 + maxRound * colWidth + (maxRound - 1) * colGap).coerceAtLeast(920)
        val height = headerH + 64 + firstRoundCount * (cardH + cardGap) + margin + footerH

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
            append("トーナメント表（${board.bracketSize}チーム）")
            if (board.tournamentName.isNotBlank()) append(" ・ ${board.tournamentName}")
            append(" ・ 参加${board.teams.size}チーム")
        }
        StatsImageExporter.drawExportHeader(canvas, width, board.title, subtitle)

        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAFAFA.toInt() }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1B5E20.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1D5DB.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val winnerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1B5E20.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF111827.toInt()
            textSize = 20f
        }
        val winnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1B5E20.toInt()
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val panelLeft = 24f
        val panelTop = (headerH + 20).toFloat()
        val panelRight = (width - 24).toFloat()
        val panelBottom = (height - footerH - 16).toFloat()
        canvas.drawRoundRect(panelLeft, panelTop, panelRight, panelBottom, 20f, 20f, panelPaint)
        canvas.drawRoundRect(panelLeft, panelTop, panelRight, panelBottom, 20f, 20f, borderPaint)

        val topBase = panelTop + 56f
        val fullAreaH = (firstRoundCount * (cardH + cardGap)).toFloat()

        rounds.forEachIndexed { rIdx, matches ->
            val x = (margin + rIdx * (colWidth + colGap)).toFloat()
            canvas.drawText(
                TournamentBracketLogic.roundLabel(rIdx + 1, maxRound),
                x,
                topBase - 14f,
                labelPaint
            )
            val step = fullAreaH / matches.size.coerceAtLeast(1)
            matches.forEachIndexed { mIdx, m ->
                val y = topBase + mIdx * step + (step - cardH) / 2f
                val winnerId = m.winnerTeamId()
                canvas.drawRoundRect(x, y, x + colWidth, y + cardH, 12f, 12f, cardPaint)
                canvas.drawRoundRect(
                    x,
                    y,
                    x + colWidth,
                    y + cardH,
                    12f,
                    12f,
                    if (winnerId != null) winnerBorderPaint else borderPaint
                )
                canvas.drawLine(x, y + cardH / 2f, x + colWidth, y + cardH / 2f, borderPaint)

                val aName = board.teamById(m.teamAId)?.shortName ?: if (m.isSeedBye) "（シード）" else "未定"
                val bName = board.teamById(m.teamBId)?.shortName ?: if (m.isSeedBye) "（シード）" else "未定"
                val aScore = when (m.status) {
                    BoardMatchStatus.FINAL -> " ${m.scoreA ?: "-"}"
                    BoardMatchStatus.FORFEIT_A -> if (m.scoreA != null) " ${m.scoreA}(抽選)" else " 不戦勝"
                    BoardMatchStatus.FORFEIT_B -> if (m.scoreA != null) " ${m.scoreA}" else ""
                    BoardMatchStatus.UNPLAYED -> ""
                }
                val bScore = when (m.status) {
                    BoardMatchStatus.FINAL -> " ${m.scoreB ?: "-"}"
                    BoardMatchStatus.FORFEIT_B -> if (m.scoreB != null) " ${m.scoreB}(抽選)" else " 不戦勝"
                    BoardMatchStatus.FORFEIT_A -> if (m.scoreB != null) " ${m.scoreB}" else ""
                    BoardMatchStatus.UNPLAYED -> ""
                }
                val aPaint = if (winnerId != null && winnerId == m.teamAId) winnerPaint else textPaint
                val bPaint = if (winnerId != null && winnerId == m.teamBId) winnerPaint else textPaint
                fun drawNameAndScore(name: String, score: String, baselineY: Float, basePaint: Paint) {
                    val innerRight = x + colWidth - 14f
                    val innerLeft = x + 14f
                    val scoreW = if (score.isNotEmpty()) basePaint.measureText(score) else 0f
                    if (score.isNotEmpty()) {
                        val sp = Paint(basePaint).apply { textAlign = Paint.Align.RIGHT }
                        canvas.drawText(score, innerRight, baselineY, sp)
                    }
                    val availW = (innerRight - innerLeft - scoreW - if (scoreW > 0f) 6f else 0f).coerceAtLeast(10f)
                    val np = Paint(basePaint)
                    val minSize = np.textSize * 0.7f
                    while (np.textSize > minSize && np.measureText(name) > availW) {
                        np.textSize -= 0.5f
                    }
                    canvas.drawText(ellipsizeText(name, np, availW), innerLeft, baselineY, np)
                }
                drawNameAndScore(aName, aScore.trim(), y + 32f, aPaint)
                drawNameAndScore(bName, bScore.trim(), y + 72f, bPaint)
            }
        }

        StatsImageExporter.drawExportFooter(canvas, width, height, summaryText = subtitle)
        return bitmap
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
