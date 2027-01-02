package com.example.baseballscoresheet.ui.detail

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.score.ScoreSheetModel
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils

/**
 * スコアシート上部ヘッダー・投手成績表・スコアボードの描画ヘルパー。
 */
internal object ScoreSheetHeaderDrawer {

    internal fun drawVisitorTopHeader(
        canvas: Canvas,
        model: ScoreSheetModel,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        textPaint: Paint,
        boldPaint: Paint,
        borderPaint: Paint,
        thinBorderPaint: Paint,
        headerFillPaint: Paint
    ) {
        val leftBoxW = if (model.opponentPitchers.isNotEmpty()) width * 0.30f else maxOf(290f, width * 0.36f).coerceAtMost(width * 0.45f)
        val midBoxW = if (model.opponentPitchers.isNotEmpty()) width * 0.22f else maxOf(256f, width * 0.32f).coerceAtMost(width - leftBoxW - 60f).coerceAtLeast(100f)
        val rightBoxW = if (model.opponentPitchers.isNotEmpty()) width * 0.21f else (width - leftBoxW - midBoxW).coerceAtLeast(60f)
        val pitcherBoxW = if (model.opponentPitchers.isNotEmpty()) (width - leftBoxW - midBoxW - rightBoxW).coerceAtLeast(120f) else 0f

        val xMid = left + leftBoxW
        val xRight = xMid + midBoxW
        val xPitcher = xRight + rightBoxW
        val bottom = top + height

        canvas.drawRect(left, top, left + width, bottom, borderPaint)
        canvas.drawLine(xMid, top, xMid, bottom, borderPaint)
        canvas.drawLine(xRight, top, xRight, bottom, borderPaint)
        if (pitcherBoxW > 0f) {
            canvas.drawLine(xPitcher, top, xPitcher, bottom, borderPaint)
        }

        // 左枠：年月日・大会・時間・球場・天候
        val row1H = 22f
        val row2H = 22f
        val leftColSplit = left + leftBoxW * 0.52f
        val leftSubW = (leftColSplit - left - 10f).coerceAtLeast(40f)
        val rightSubW = (xMid - leftColSplit - 10f).coerceAtLeast(40f)
        canvas.drawLine(left, top + row1H, xMid, top + row1H, thinBorderPaint)
        canvas.drawLine(left, top + row1H + row2H, xMid, top + row1H + row2H, thinBorderPaint)
        canvas.drawLine(leftColSplit, top + row1H, leftColSplit, bottom, thinBorderPaint)

        textPaint.textSize = 7.4f
        textPaint.color = ScoreSheetRenderer.COLOR_TEXT_SUB
        boldPaint.textSize = 8.4f
        boldPaint.color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("年月日: ${model.game.date}", boldPaint, leftBoxW - 12f), left + 6f, top + 14.5f, boldPaint)

        textPaint.textSize = 7.6f
        textPaint.color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        val timeText = buildString {
            append("開始: ${model.game.startTime.ifBlank { "  :  " }}")
            if (model.game.endTime.isNotBlank()) append(" ～ ${model.game.endTime}")
        }
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText(timeText, textPaint, leftSubW), left + 6f, top + row1H + 14.5f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("球場: ${model.game.location}", textPaint, rightSubW), leftColSplit + 6f, top + row1H + 14.5f, textPaint)

        val tournamentAndMemo = listOf(model.game.tournamentName, model.game.memo)
            .filter { it.isNotBlank() }
            .joinToString(" / ")
        val memoText = if (tournamentAndMemo.isNotBlank()) "大会: $tournamentAndMemo" else "大会 / 回戦:"
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText(memoText, textPaint, leftSubW), left + 6f, top + row1H + row2H + 14.5f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("天候: ${model.game.weather}", textPaint, rightSubW), leftColSplit + 6f, top + row1H + row2H + 14.5f, textPaint)

        // 中央枠：対戦カード
        canvas.drawRect(xMid, top, xRight, top + 16f, headerFillPaint)
        canvas.drawLine(xMid, top + 16f, xRight, top + 16f, thinBorderPaint)
        boldPaint.textSize = 7.6f
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "対戦カード（先攻ページ）", xMid, midBoxW, top + 11.5f, boldPaint)

        boldPaint.textSize = 10.5f
        val vsText = "${model.visitorTeamName}  対  ${model.homeTeamName}"
        ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, vsText, xMid, midBoxW, top + 40f, midBoxW - 8f, boldPaint)

        textPaint.textSize = 7.4f
        textPaint.color = ScoreSheetRenderer.COLOR_TEXT_SUB
        val scoreLine = "現在スコア  ${model.visitorTeamAbbr} ${model.visitorTeamStats.runs} - ${model.homeTeamStats.runs} ${model.homeTeamAbbr}"
        ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, scoreLine, xMid, midBoxW, top + 58f, midBoxW - 8f, textPaint)

        // 右枠：審判・監督・記録者
        val halfW = rightBoxW / 2f
        canvas.drawLine(xRight + halfW, top, xRight + halfW, bottom, thinBorderPaint)
        val rightEnd = if (pitcherBoxW > 0f) xPitcher else left + width
        canvas.drawLine(xRight, top + 22f, rightEnd, top + 22f, thinBorderPaint)
        canvas.drawLine(xRight, top + 44f, rightEnd, top + 44f, thinBorderPaint)

        textPaint.textSize = 7.0f
        textPaint.color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("球審: ${model.game.plateUmpire}", textPaint, halfW - 8f), xRight + 5f, top + 14f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("線審: ${model.game.lineUmpire}", textPaint, halfW - 8f), xRight + halfW + 5f, top + 14f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("塁審: ${model.game.baseUmpires}", textPaint, halfW - 8f), xRight + 5f, top + 36f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("監督: ${model.game.managerName}", textPaint, halfW - 8f), xRight + halfW + 5f, top + 36f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("放送: ${model.game.announcerName}", textPaint, halfW - 8f), xRight + 5f, top + 58f, textPaint)
        canvas.drawText(ScoreSheetDrawPrimitives.truncateText("記録: ${model.game.scorerName}", textPaint, halfW - 8f), xRight + halfW + 5f, top + 58f, textPaint)

        // Q13: 先攻ページにも相手投手成績欄を描画（単体PNG共有で完結させる）
        if (pitcherBoxW > 0f) {
            drawCompactPitcherTable(
                canvas = canvas,
                model = model,
                left = xPitcher,
                top = top,
                width = pitcherBoxW,
                height = height,
                textPaint = textPaint,
                boldPaint = boldPaint,
                borderPaint = borderPaint,
                thinBorderPaint = thinBorderPaint,
                headerFillPaint = headerFillPaint
            )
        }
    }

    /**
     * 後攻ページ（右ページ相当）上部ヘッダー：イニングスコアボード＋投手成績表
     */
    internal fun drawHomeTopHeader(
        canvas: Canvas,
        model: ScoreSheetModel,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        textPaint: Paint,
        boldPaint: Paint,
        borderPaint: Paint,
        thinBorderPaint: Paint,
        headerFillPaint: Paint
    ) {
        val sbWidth = (width * 0.51f).coerceAtLeast(414f).coerceAtMost((width - 120f).coerceAtLeast(200f))
        val gap = 8f
        val pitcherLeft = left + sbWidth + gap
        val pitcherWidth = (width - sbWidth - gap).coerceAtLeast(80f)

        drawScoreboard(
            canvas = canvas,
            model = model,
            left = left,
            top = top + 2f,
            width = sbWidth,
            textPaint = textPaint,
            boldPaint = boldPaint,
            borderPaint = borderPaint,
            headerFillPaint = headerFillPaint
        )

        drawCompactPitcherTable(
            canvas = canvas,
            model = model,
            left = pitcherLeft,
            top = top,
            width = pitcherWidth,
            height = height,
            textPaint = textPaint,
            boldPaint = boldPaint,
            borderPaint = borderPaint,
            thinBorderPaint = thinBorderPaint,
            headerFillPaint = headerFillPaint
        )
    }

    internal fun drawCompactPitcherTable(
        canvas: Canvas,
        model: ScoreSheetModel,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        textPaint: Paint,
        boldPaint: Paint,
        borderPaint: Paint,
        thinBorderPaint: Paint,
        headerFillPaint: Paint
    ) {
        val headerH = 15f
        canvas.drawRect(left, top, left + width, top + headerH, headerFillPaint)
        canvas.drawRect(left, top, left + width, top + height, borderPaint)
        canvas.drawLine(left, top + headerH, left + width, top + headerH, borderPaint)

        val headers = listOf("投手", "回", "球", "安", "振", "四死", "暴", "ボ", "失", "自")
        val nameW = minOf(104f, width * 0.35f)
        val statW = ((width - nameW) / (headers.size - 1)).coerceAtLeast(4f)
        val colWidths = listOf(nameW) + List(headers.size - 1) { statW }

        var curX = left
        boldPaint.textSize = 6.8f
        boldPaint.color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        headers.forEachIndexed { idx, label ->
            val cw = colWidths[idx]
            if (idx > 0) canvas.drawLine(curX, top, curX, top + height, thinBorderPaint)
            if (idx == 0) canvas.drawText(label, curX + 4f, top + 10.5f, boldPaint)
            else ScoreSheetDrawPrimitives.drawCenteredText(canvas, label, curX, cw, top + 10.5f, boldPaint)
            curX += cw
        }

        val pitchers = model.opponentPitchers
        val rowCount = maxOf(3, pitchers.size)
        val pRowH = (height - headerH) / rowCount
        val rowFontSize = minOf(6.8f, pRowH * 0.72f).coerceAtLeast(4.5f)
        val pitcherRowPaint = Paint(textPaint).apply {
            textSize = rowFontSize
            color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        }

        for (pIdx in 0 until rowCount) {
            val ry = top + headerH + pIdx * pRowH
            if (pIdx > 0) canvas.drawLine(left, ry, left + width, ry, thinBorderPaint)
            val entry = pitchers.getOrNull(pIdx) ?: continue
            val (player, stat) = entry
            val baseY = ry + pRowH * 0.74f
            val nameText = if (player.hasUniformNumber) {
                "${player.name}(${player.uniformNumberDisplay})"
            } else {
                player.name
            }
            val vals = listOf(
                nameText,
                stat.inningsPitchedDisplay,
                "${stat.pitchCount}",
                "${stat.hitsAllowed}",
                "${stat.strikeouts}",
                "${stat.walksAllowed + stat.hbpAllowed}",
                "${stat.wildPitches}",
                "${stat.balks}",
                "${stat.runsAllowed}",
                "${stat.earnedRuns}"
            )
            var x = left
            vals.forEachIndexed { cIdx, v ->
                val cw = colWidths[cIdx]
                if (cIdx == 0) ScoreSheetDrawPrimitives.drawFittedLeftText(canvas, v, x + 3f, baseY, nameW - 6f, pitcherRowPaint)
                else ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, v, x, cw, baseY, maxOf(4f, cw - 2f), pitcherRowPaint)
                x += cw
            }
        }
    }

    internal fun drawScoreboard(
        canvas: Canvas,
        model: ScoreSheetModel,
        left: Float,
        top: Float,
        width: Float,
        textPaint: Paint,
        boldPaint: Paint,
        borderPaint: Paint,
        headerFillPaint: Paint
    ) {
        val teamW = 68f
        val rheColW = 24f
        val rheTotalW = rheColW * 3 // R, H, E
        val inningsCount = maxOf(7, model.maxInning)
        val innW = (width - teamW - rheTotalW) / inningsCount
        val rowH = 18f

        // ヘッダー背景
        canvas.drawRect(left, top, left + width, top + rowH, headerFillPaint)
        // 外枠
        canvas.drawRect(left, top, left + width, top + rowH * 3, borderPaint)
        canvas.drawLine(left, top + rowH, left + width, top + rowH, borderPaint)
        canvas.drawLine(left, top + rowH * 2, left + width, top + rowH * 2, borderPaint)

        // 縦線
        canvas.drawLine(left + teamW, top, left + teamW, top + rowH * 3, borderPaint)
        for (i in 1..inningsCount) {
            val x = left + teamW + i * innW
            canvas.drawLine(x, top, x, top + rowH * 3, borderPaint)
        }
        val rheLeft = left + teamW + inningsCount * innW
        canvas.drawLine(rheLeft + rheColW, top, rheLeft + rheColW, top + rowH * 3, borderPaint)
        canvas.drawLine(rheLeft + rheColW * 2, top, rheLeft + rheColW * 2, top + rowH * 3, borderPaint)

        // ヘッダーテキスト
        boldPaint.textSize = 8f
        boldPaint.color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "チーム", left, teamW, top + 12.5f, boldPaint)
        for (i in 0 until inningsCount) {
            ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${i + 1}", left + teamW + i * innW, innW, top + 12.5f, maxOf(4f, innW - 1.5f), boldPaint)
        }
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "計", rheLeft, rheColW, top + 12.5f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "安", rheLeft + rheColW, rheColW, top + 12.5f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "失", rheLeft + rheColW * 2, rheColW, top + 12.5f, boldPaint)

        // 先攻行
        val vY = top + rowH + 12.5f
        boldPaint.textSize = 8f
        ScoreSheetDrawPrimitives.drawFittedLeftText(canvas, model.visitorTeamAbbr, left + 4f, vY, teamW - 6f, boldPaint)
        textPaint.textSize = 8.2f
        textPaint.color = ScoreSheetRenderer.COLOR_TEXT_MAIN
        for (i in 0 until inningsCount) {
            val inn = i + 1
            val txt = com.example.baseballscoresheet.ui.score.GameStateReducer.resolveScoreboardCellText(
                inning = inn,
                isTopTeam = true,
                currentInning = model.currentInning,
                currentIsTop = model.currentIsTop,
                isGameFinished = model.game.isFinished,
                score = model.visitorInningScores.getOrNull(i),
                hasTeamBattedInInning = inn in model.visitorBattedInnings,
                visitorTotalRuns = model.visitorTeamStats.runs,
                homeTotalRuns = model.homeTeamStats.runs,
                emptyPlaceholder = ""
            )
            ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, txt, left + teamW + i * innW, innW, vY, maxOf(4f, innW - 1.5f), textPaint)
        }
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "${model.visitorTeamStats.runs}", rheLeft, rheColW, vY, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "${model.visitorTeamStats.hits}", rheLeft + rheColW, rheColW, vY, textPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "${model.visitorTeamStats.errors}", rheLeft + rheColW * 2, rheColW, vY, textPaint)

        // 後攻行
        val hY = top + rowH * 2 + 12.5f
        ScoreSheetDrawPrimitives.drawFittedLeftText(canvas, model.homeTeamAbbr, left + 4f, hY, teamW - 6f, boldPaint)
        for (i in 0 until inningsCount) {
            val inn = i + 1
            val txt = com.example.baseballscoresheet.ui.score.GameStateReducer.resolveScoreboardCellText(
                inning = inn,
                isTopTeam = false,
                currentInning = model.currentInning,
                currentIsTop = model.currentIsTop,
                isGameFinished = model.game.isFinished,
                score = model.homeInningScores.getOrNull(i),
                hasTeamBattedInInning = inn in model.homeBattedInnings,
                visitorTotalRuns = model.visitorTeamStats.runs,
                homeTotalRuns = model.homeTeamStats.runs,
                emptyPlaceholder = ""
            )
            ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, txt, left + teamW + i * innW, innW, hY, maxOf(4f, innW - 1.5f), textPaint)
        }
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "${model.homeTeamStats.runs}", rheLeft, rheColW, hY, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "${model.homeTeamStats.hits}", rheLeft + rheColW, rheColW, hY, textPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "${model.homeTeamStats.errors}", rheLeft + rheColW * 2, rheColW, hY, textPaint)
    }

}
