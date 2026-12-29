package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * トーナメント山組描画 UI（接続線・🏆優勝枠・シード整理・横スクロール対応）。
 */
@Composable
fun TournamentBracketView(
    board: TournamentBoard,
    onMatchClick: (BoardMatchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val rounds = TournamentBracketLogic.roundsOf(board)
    val maxRound = rounds.size.coerceAtLeast(1)
    val firstRoundCount = rounds.firstOrNull()?.size ?: 1
    val finalMatch = rounds.lastOrNull()?.firstOrNull()
    val championTeam = finalMatch?.winnerTeamId()?.let { board.teamById(it) }

    val colWidth = 148.dp
    val colGap = 28.dp
    val champWidth = 124.dp
    val cardHeight = 62.dp
    val seedCardHeight = 36.dp
    val cardGap = 14.dp
    val labelHeight = 28.dp

    val areaHeight = (cardHeight + cardGap) * firstRoundCount
    val totalWidth = colWidth * maxRound + colGap * maxRound + champWidth
    val totalHeight = labelHeight + areaHeight

    val lineDefaultColor = MaterialTheme.colorScheme.outlineVariant
    val lineWinnerColor = MaterialTheme.colorScheme.primary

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "トーナメント表（参加${board.teams.size}チーム・枠タップで入力）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }

            Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .width(totalWidth)
                        .height(totalHeight)
                ) {
                    // 接続線レイヤー（カード背面）
                    ComposeCanvas(
                        modifier = Modifier
                            .width(totalWidth)
                            .height(totalHeight)
                    ) {
                        val colW = colWidth.toPx()
                        val gapW = colGap.toPx()
                        val lblH = labelHeight.toPx()
                        val fullH = areaHeight.toPx()

                        for (rIdx in 0 until maxRound) {
                            val matches = rounds[rIdx]
                            val curXRight = rIdx * (colW + gapW) + colW
                            val nextXLeft = curXRight + gapW
                            val curStep = fullH / matches.size.coerceAtLeast(1)

                            if (rIdx < maxRound - 1) {
                                val nextMatches = rounds[rIdx + 1]
                                val nextStep = fullH / nextMatches.size.coerceAtLeast(1)
                                matches.forEachIndexed { mIdx, match ->
                                    val startY = lblH + mIdx * curStep + curStep / 2f
                                    val nextMatchIdx = mIdx / 2
                                    val nextCenterY = lblH + nextMatchIdx * nextStep + nextStep / 2f
                                    val endY = if (mIdx % 2 == 0) nextCenterY - 10f else nextCenterY + 10f
                                    val midX = curXRight + gapW / 2f
                                    val isDecided = match.winnerTeamId() != null
                                    val strokeColor = if (isDecided) lineWinnerColor else lineDefaultColor
                                    val strokeW = if (isDecided) 4f else 2.5f
                                    val path = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(curXRight, startY)
                                        lineTo(midX, startY)
                                        lineTo(midX, endY)
                                        lineTo(nextXLeft, endY)
                                    }
                                    drawPath(
                                        path = path,
                                        color = strokeColor,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                    )
                                }
                            } else {
                                // 決勝 -> 優勝枠の直結線
                                val finalY = lblH + fullH / 2f
                                val hasChamp = championTeam != null
                                drawLine(
                                    color = if (hasChamp) lineWinnerColor else lineDefaultColor,
                                    start = Offset(curXRight, finalY),
                                    end = Offset(nextXLeft, finalY),
                                    strokeWidth = if (hasChamp) 5f else 2.5f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }

                    // 各ラウンドのラベルと試合カード
                    rounds.forEachIndexed { rIdx, matches ->
                        val colX = (colWidth + colGap) * rIdx
                        val step = areaHeight / matches.size.coerceAtLeast(1)

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.offset(x = colX, y = 0.dp)
                        ) {
                            Text(
                                text = TournamentBracketLogic.roundLabel(rIdx + 1, maxRound),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }

                        matches.forEachIndexed { mIdx, match ->
                            val isCompactSeed = match.isSeedBye
                            val targetH = if (isCompactSeed) seedCardHeight else cardHeight
                            val cardY = labelHeight + step * mIdx + (step - targetH) / 2f

                            Box(
                                modifier = Modifier
                                    .offset(x = colX, y = cardY)
                                    .width(colWidth)
                                    .height(targetH),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCompactSeed) {
                                    BracketSeedCard(board = board, match = match)
                                } else {
                                    BracketMatchCard(
                                        board = board,
                                        match = match,
                                        onClick = { onMatchClick(match) }
                                    )
                                }
                            }
                        }
                    }

                    // 右端「🏆 優勝」枠
                    val champX = (colWidth + colGap) * maxRound
                    val champCardH = 66.dp
                    val champY = labelHeight + (areaHeight - champCardH) / 2f

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.offset(x = champX, y = 0.dp)
                    ) {
                        Text(
                            text = "🏆 優勝",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (championTeam != null) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (championTeam != null) 2.dp else 1.dp,
                            color = if (championTeam != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .offset(x = champX, y = champY)
                            .width(champWidth)
                            .height(champCardH)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🏆 優勝",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = championTeam?.shortName ?: "未定",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (championTeam != null) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BracketSeedCard(
    board: TournamentBoard,
    match: BoardMatchResult
) {
    val team = board.teamById(match.teamAId) ?: board.teamById(match.teamBId)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = team?.shortName ?: "（空き）",
                fontSize = 12.sp,
                fontWeight = if (team?.isMyTeam == true) FontWeight.ExtraBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "シード",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
            width = if (winnerId != null) 1.5.dp else 1.dp,
            color = if (winnerId != null) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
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
                name = teamA?.shortName ?: "未定",
                isMyTeam = teamA?.isMyTeam == true,
                isWinner = winnerId != null && winnerId == match.teamAId,
                scoreText = when {
                    match.status == BoardMatchStatus.FORFEIT_A -> "不戦勝"
                    match.status == BoardMatchStatus.FINAL -> "${match.scoreA ?: "-"}"
                    else -> ""
                }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
            BracketTeamRow(
                name = teamB?.shortName ?: "未定",
                isMyTeam = teamB?.isMyTeam == true,
                isWinner = winnerId != null && winnerId == match.teamBId,
                scoreText = when {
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
 * トーナメント表を PNG 画像として書き出して共有する（接続線・🏆優勝枠対応）。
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
        val colWidth = 250
        val champWidth = 210
        val colGap = 52
        val cardH = 92
        val cardGap = 24
        val width = (margin * 2 + maxRound * (colWidth + colGap) + champWidth).coerceAtLeast(980)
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
            append("トーナメント表（参加${board.teams.size}チーム）")
            if (board.tournamentName.isNotBlank()) append(" ・ ${board.tournamentName}")
        }
        StatsImageExporter.drawExportHeader(canvas, width, board.title, subtitle)

        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAFAFA.toInt() }
        val champBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8F5E9.toInt() }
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
            strokeWidth = 3f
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
        val championTeam = rounds.lastOrNull()?.firstOrNull()?.winnerTeamId()?.let { board.teamById(it) }

        // 接続線を先に描画
        for (rIdx in 0 until maxRound) {
            val matches = rounds[rIdx]
            val curXRight = (margin + rIdx * (colWidth + colGap) + colWidth).toFloat()
            val nextXLeft = curXRight + colGap
            val curStep = fullAreaH / matches.size.coerceAtLeast(1)
            if (rIdx < maxRound - 1) {
                val nextStep = fullAreaH / rounds[rIdx + 1].size.coerceAtLeast(1)
                matches.forEachIndexed { mIdx, m ->
                    val startY = topBase + mIdx * curStep + curStep / 2f
                    val nextCenterY = topBase + (mIdx / 2) * nextStep + nextStep / 2f
                    val endY = if (mIdx % 2 == 0) nextCenterY - 14f else nextCenterY + 14f
                    val midX = curXRight + colGap / 2f
                    val path = Path().apply {
                        moveTo(curXRight, startY)
                        lineTo(midX, startY)
                        lineTo(midX, endY)
                        lineTo(nextXLeft, endY)
                    }
                    canvas.drawPath(path, if (m.winnerTeamId() != null) winnerBorderPaint else borderPaint)
                }
            } else {
                val finalY = topBase + fullAreaH / 2f
                canvas.drawLine(
                    curXRight,
                    finalY,
                    nextXLeft,
                    finalY,
                    if (championTeam != null) winnerBorderPaint else borderPaint
                )
            }
        }

        // 各ラウンドのカード描画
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
                if (m.isSeedBye) {
                    val seedH = 54f
                    val sy = topBase + mIdx * step + (step - seedH) / 2f
                    val team = board.teamById(m.teamAId) ?: board.teamById(m.teamBId)
                    canvas.drawRoundRect(x, sy, x + colWidth, sy + seedH, 10f, 10f, cardPaint)
                    canvas.drawRoundRect(x, sy, x + colWidth, sy + seedH, 10f, 10f, borderPaint)
                    canvas.drawText(ellipsizeText(team?.shortName ?: "（空き）", textPaint, colWidth - 88f), x + 14f, sy + 34f, textPaint)
                    val tagP = Paint(textPaint).apply {
                        color = 0xFF6B7280.toInt()
                        textSize = 16f
                        textAlign = Paint.Align.RIGHT
                    }
                    canvas.drawText("シード", x + colWidth - 14f, sy + 34f, tagP)
                } else {
                    canvas.drawRoundRect(x, y, x + colWidth, y + cardH, 12f, 12f, cardPaint)
                    canvas.drawRoundRect(
                        x, y, x + colWidth, y + cardH, 12f, 12f,
                        if (winnerId != null) winnerBorderPaint else borderPaint
                    )
                    canvas.drawLine(x, y + cardH / 2f, x + colWidth, y + cardH / 2f, borderPaint)

                    val aName = board.teamById(m.teamAId)?.shortName ?: "未定"
                    val bName = board.teamById(m.teamBId)?.shortName ?: "未定"
                    val aScore = scoreTextFor(m, isA = true)
                    val bScore = scoreTextFor(m, isA = false)
                    val aPaint = if (winnerId != null && winnerId == m.teamAId) winnerPaint else textPaint
                    val bPaint = if (winnerId != null && winnerId == m.teamBId) winnerPaint else textPaint
                    drawNameAndScore(canvas, x, colWidth, aName, aScore, y + 32f, aPaint)
                    drawNameAndScore(canvas, x, colWidth, bName, bScore, y + 72f, bPaint)
                }
            }
        }

        // 優勝ボックス描画
        val champX = (margin + maxRound * (colWidth + colGap)).toFloat()
        val champH = 96f
        val champY = topBase + (fullAreaH - champH) / 2f
        canvas.drawText("🏆 優勝", champX, topBase - 14f, labelPaint)
        canvas.drawRoundRect(champX, champY, champX + champWidth, champY + champH, 14f, 14f, if (championTeam != null) champBgPaint else cardPaint)
        canvas.drawRoundRect(champX, champY, champX + champWidth, champY + champH, 14f, 14f, if (championTeam != null) winnerBorderPaint else borderPaint)
        val champCenterPaint = Paint(if (championTeam != null) winnerPaint else textPaint).apply {
            textAlign = Paint.Align.CENTER
            textSize = 24f
        }
        canvas.drawText(
            ellipsizeText(championTeam?.shortName ?: "未定", champCenterPaint, champWidth - 24f),
            champX + champWidth / 2f,
            champY + 58f,
            champCenterPaint
        )

        StatsImageExporter.drawExportFooter(canvas, width, height, summaryText = subtitle)
        return bitmap
    }

    private fun scoreTextFor(m: BoardMatchResult, isA: Boolean): String = when (m.status) {
        BoardMatchStatus.FINAL -> "${(if (isA) m.scoreA else m.scoreB) ?: "-"}"
        BoardMatchStatus.FORFEIT_A -> if (isA) {
            if (m.scoreA != null) "${m.scoreA}(抽選)" else "不戦勝"
        } else {
            m.scoreB?.toString() ?: ""
        }
        BoardMatchStatus.FORFEIT_B -> if (!isA) {
            if (m.scoreB != null) "${m.scoreB}(抽選)" else "不戦勝"
        } else {
            m.scoreA?.toString() ?: ""
        }
        BoardMatchStatus.UNPLAYED -> ""
    }

    private fun drawNameAndScore(
        canvas: Canvas,
        x: Float,
        colWidth: Int,
        name: String,
        score: String,
        baselineY: Float,
        basePaint: Paint
    ) {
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
