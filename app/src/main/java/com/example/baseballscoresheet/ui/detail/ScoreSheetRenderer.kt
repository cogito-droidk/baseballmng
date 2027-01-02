package com.example.baseballscoresheet.ui.detail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.score.ScoreSheetCell
import com.example.baseballscoresheet.ui.score.ScoreSheetModel
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils

/**
 * 早稲田式公式スコアシートおよびチーム成績別表の Canvas 描画エンジン
 * PDF・PNG保存・画面内プレビュー・試合中リアルタイム確認で完全に共通利用する。
 */
object ScoreSheetRenderer {

    const val PAGE_WIDTH = 842
    const val PAGE_HEIGHT = 595

    internal val COLOR_HEADER_BG = Color.rgb(235, 240, 245)
    internal val COLOR_TOTAL_BG = Color.rgb(245, 247, 250)
    internal val COLOR_GRID_DARK = Color.rgb(55, 65, 81)
    internal val COLOR_GRID_LIGHT = Color.rgb(180, 190, 200)
    internal val COLOR_HIT_RED = Color.rgb(200, 30, 30)
    internal val COLOR_WALK_BLUE = Color.rgb(29, 78, 216)
    internal val COLOR_TEXT_MAIN = Color.rgb(17, 24, 39)
    internal val COLOR_TEXT_SUB = Color.rgb(75, 85, 99)

    /**
     * Bitmap にスコアシートを描画して返す（プレビュー・画像保存用）
     * maxDimensionPx で GPU テクスチャ上限超過・OOM を防止する（プレビュー既定: 4096、PNG保存時: 8192）。
     */
    fun renderToBitmap(
        model: ScoreSheetModel,
        scale: Float = 1.5f,
        substitutions: List<GameSubstitution> = emptyList(),
        allPlayers: List<Player> = emptyList(),
        maxDimensionPx: Int = 4096
    ): Bitmap? {
        val pageWidthPt = ScoreSheetLayoutHelper.computePageWidth(model.maxColumn, PAGE_WIDTH)
        val effectiveScale = ScoreSheetLayoutHelper.computeEffectiveBitmapScale(
            pageWidthPt = pageWidthPt,
            pageHeightPt = PAGE_HEIGHT.toFloat(),
            requestedScale = scale,
            maxDimensionPx = maxDimensionPx
        )
        val w = (pageWidthPt * effectiveScale).toInt().coerceIn(1, maxDimensionPx.coerceAtLeast(1))
        val h = (PAGE_HEIGHT * effectiveScale).toInt().coerceIn(1, maxDimensionPx.coerceAtLeast(1))
        val bitmap = com.example.baseballscoresheet.ui.components.safeCreateBitmap(w, h, maxDimensionPx = maxDimensionPx)
            ?: return null
        val canvas = Canvas(bitmap)
        canvas.scale(effectiveScale, effectiveScale)
        drawScoreSheet(canvas, model, substitutions, allPlayers, pageWidthPt)
        return bitmap
    }

    /**
     * A4横（842×595pt、延長12回超は動的幅拡張）の Canvas に重なりゼロでスコアシートを描画
     */
    fun drawScoreSheet(
        canvas: Canvas,
        model: ScoreSheetModel,
        substitutions: List<GameSubstitution> = emptyList(),
        allPlayers: List<Player> = emptyList(),
        pageWidthOverride: Float? = null
    ) {
        canvas.drawColor(Color.WHITE)

        val textPaint = Paint().apply {
            isAntiAlias = true
            color = COLOR_TEXT_MAIN
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val boldPaint = Paint(textPaint).apply {
            isFakeBoldText = true
        }
        val borderPaint = Paint().apply {
            isAntiAlias = true
            color = COLOR_GRID_DARK
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val thinBorderPaint = Paint().apply {
            isAntiAlias = true
            color = COLOR_GRID_LIGHT
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        val headerFillPaint = Paint().apply {
            color = COLOR_HEADER_BG
            style = Paint.Style.FILL
        }
        val totalFillPaint = Paint().apply {
            color = COLOR_TOTAL_BG
            style = Paint.Style.FILL
        }

        val marginX = 18f
        val effectivePageWidth = pageWidthOverride ?: ScoreSheetLayoutHelper.computePageWidth(model.maxColumn, PAGE_WIDTH).toFloat()
        val contentRight = effectivePageWidth - marginX
        val contentWidth = contentRight - marginX

        // =====================================================================
        // 1. 実物用紙準拠の上部ヘッダー（先攻＝左ページ形式、後攻＝右ページ形式） y = 12..78
        // =====================================================================
        if (model.isTop) {
            ScoreSheetHeaderDrawer.drawVisitorTopHeader(
                canvas = canvas,
                model = model,
                left = marginX,
                top = 12f,
                width = contentWidth,
                height = 66f,
                textPaint = textPaint,
                boldPaint = boldPaint,
                borderPaint = borderPaint,
                thinBorderPaint = thinBorderPaint,
                headerFillPaint = headerFillPaint
            )
        } else {
            ScoreSheetHeaderDrawer.drawHomeTopHeader(
                canvas = canvas,
                model = model,
                left = marginX,
                top = 12f,
                width = contentWidth,
                height = 66f,
                textPaint = textPaint,
                boldPaint = boldPaint,
                borderPaint = borderPaint,
                thinBorderPaint = thinBorderPaint,
                headerFillPaint = headerFillPaint
            )
        }

        // =====================================================================
        // 2. 実物用紙準拠メインテーブル（左:守備/シート/背番/選手名/打順、中央:イニング、右:打撃13項目） y = 84..520
        // =====================================================================
        val gridTop = 84f
        val headerH = 22f
        val bodyBottom = 520f
        val summaryRow1H = 18f // 安・四・失
        val summaryRow2H = 20f // 得点（当回/累計）
        val summaryRow3H = 20f // 投球数（当回/累計）
        val gridBottom = bodyBottom + summaryRow1H + summaryRow2H + summaryRow3H // 578f
        val rowsAreaH = bodyBottom - gridTop - headerH // 414f

        val rowCount = maxOf(1, model.rows.size)
        val rowH = rowsAreaH / rowCount

        // 左列幅構成（計 162f）: 刺(12) + 補(12) + 失(12) + シート(22) + 背番(20) + 選手名(64) + 打順(20)
        val colDefW = 12f
        val colDefTotalW = colDefW * 3 // 36f
        val colPosW = 22f
        val colNumW = 20f
        val colNameW = 64f
        val colOrderW = 20f
        val leftFixedW = colDefTotalW + colPosW + colNumW + colNameW + colOrderW // 162f

        val xDefStart = marginX
        val xPosStart = xDefStart + colDefTotalW
        val xNumStart = xPosStart + colPosW
        val xNameStart = xNumStart + colNumW
        val xOrderStart = xNameStart + colNameW
        val inningsLeft = marginX + leftFixedW // 180f

        // 右列：個人打撃成績 13 項目（計 188f）
        val statHeaders = listOf("打席", "打数", "得点", "安打", "本塁", "塁打", "打点", "盗塁", "犠打", "犠飛", "四死", "三振", "残塁")
        val statColCount = statHeaders.size
        val rightStatsW = 188f
        val statColW = rightStatsW / statColCount

        val inningsAreaW = contentWidth - leftFixedW - rightStatsW // 456f
        val maxCol = maxOf(1, model.maxColumn)
        val cellW = inningsAreaW / maxCol
        val statsLeft = inningsLeft + inningsAreaW // 636f

        // グリッドヘッダー背景
        canvas.drawRect(marginX, gridTop, contentRight, gridTop + headerH, headerFillPaint)
        boldPaint.color = COLOR_TEXT_MAIN

        // 左列ヘッダー
        boldPaint.textSize = 6.2f
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "刺", xDefStart, colDefW, gridTop + 14f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "補", xDefStart + colDefW, colDefW, gridTop + 14f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "失", xDefStart + colDefW * 2, colDefW, gridTop + 14f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "シート", xPosStart, colPosW, gridTop + 14f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "背番", xNumStart, colNumW, gridTop + 14f, boldPaint)
        val sideHeading = if (model.isTop) "先攻" else "後攻"
        boldPaint.textSize = 8.2f
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, sideHeading, xNameStart, colNameW, gridTop + 14.5f, boldPaint)
        boldPaint.textSize = 6.5f
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "打順", xOrderStart, colOrderW, gridTop + 14f, boldPaint)

        // イニング番号ヘッダー
        boldPaint.textSize = 9.5f
        for (col in 0 until maxCol) {
            val inn = model.colToInning[col] ?: (col + 1)
            val cx = inningsLeft + col * cellW
            ScoreSheetDrawPrimitives.drawCenteredText(canvas, "$inn", cx, cellW, gridTop + 15f, boldPaint)
        }

        // 右端 13 項目ヘッダー（2行縦表記でコンパクトに収める）
        boldPaint.textSize = 6.0f
        statHeaders.forEachIndexed { idx, label ->
            val sx = statsLeft + idx * statColW
            if (label.length == 2) {
                ScoreSheetDrawPrimitives.drawCenteredText(canvas, label.substring(0, 1), sx, statColW, gridTop + 9.5f, boldPaint)
                ScoreSheetDrawPrimitives.drawCenteredText(canvas, label.substring(1, 2), sx, statColW, gridTop + 18.5f, boldPaint)
            } else {
                ScoreSheetDrawPrimitives.drawCenteredText(canvas, label, sx, statColW, gridTop + 14f, boldPaint)
            }
        }

        // 該当攻撃チームの交代履歴
        val attackTeamId = if (model.isTop) model.game.visitorTeamId else model.game.homeTeamId
        val teamSubs = substitutions.filter { it.teamId == attackTeamId }.sortedBy { it.id }
        val playerById = allPlayers.associateBy { it.id }
        val dashedSubLinePaint = Paint(thinBorderPaint).apply {
            pathEffect = DashPathEffect(floatArrayOf(2f, 2f), 0f)
        }

        // 各打順行の描画
        for (rowIdx in 0 until rowCount) {
            val row = model.rows.getOrNull(rowIdx) ?: continue
            val y = gridTop + headerH + rowIdx * rowH

            // 交代履歴も含めてこの打順の選手リスト（isStarter を優先して slot 0 へ配置）
            val orderSubs = if (row.battingOrder > 0) teamSubs.filter { it.battingOrder == row.battingOrder } else emptyList()
            val mergedIds = mutableListOf<Long>()
            row.players.filter { it.isStarter }.forEach { rp ->
                if (rp.playerId != 0L && rp.playerId != -1L && rp.playerId !in mergedIds) mergedIds.add(rp.playerId)
            }
            orderSubs.forEach { s ->
                if (s.outPlayerId != 0L && s.outPlayerId != -1L && s.outPlayerId !in mergedIds) mergedIds.add(s.outPlayerId)
                if (s.inPlayerId != 0L && s.inPlayerId != -1L && s.inPlayerId !in mergedIds) mergedIds.add(s.inPlayerId)
            }
            row.players.forEach { rp ->
                if (rp.playerId != 0L && rp.playerId != -1L && rp.playerId !in mergedIds) mergedIds.add(rp.playerId)
            }

            // 実物用紙の3段枠（1/11/21 ... 9/19/29）を基本とし、4人目以降の交代時や全員打ち時は動的縮小描画
            val slotCount = maxOf(3, mergedIds.size)
            val slotH = rowH / slotCount
            val slotScale = ScoreSheetLayoutHelper.computeSlotScale(slotCount, rowH)
            for (slot in 0 until slotCount) {
                val slotY = y + slot * slotH
                if (slot > 0) {
                    canvas.drawLine(xPosStart, slotY, inningsLeft, slotY, dashedSubLinePaint)
                }
                val orderLabel = if (row.battingOrder == 0) {
                    if (slot == 0) "守" else ""
                } else {
                    ScoreSheetLayoutHelper.formatSlotOrderLabel(row.battingOrder, slot, rowCount)
                }
                val ordPaint = Paint(if (slot == 0) boldPaint else textPaint).apply {
                    textSize = (if (slot == 0) 7.6f else 6.0f) * slotScale
                    color = if (slot == 0) COLOR_TEXT_MAIN else COLOR_TEXT_SUB
                }
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, orderLabel, xOrderStart, colOrderW, slotY + slotH * 0.75f, colOrderW - 2f, ordPaint)

                val pId = mergedIds.getOrNull(slot)
                if (pId != null) {
                    val rp = row.players.find { it.playerId == pId }
                    val playerObj = playerById[pId]
                    val pName = rp?.name ?: playerObj?.name ?: "-"
                    val pNum = rp?.uniformNumberDisplay ?: playerObj?.uniformNumberDisplay ?: "-"
                    val posHist = ScoreStatsUtils.formatPositionHistory(rp?.positionShort, teamSubs, pId)
                    val pPos = if (posHist != "-") posHist else (rp?.positionShort ?: "-")

                    val baseline = slotY + slotH * 0.76f
                    val namePaint = Paint(textPaint).apply {
                        textSize = (if (slot == 0) 7.4f else 6.4f) * slotScale
                        color = COLOR_TEXT_MAIN
                    }
                    ScoreSheetDrawPrimitives.drawFittedLeftText(canvas, pName, xNameStart + 2f, baseline, colNameW - 4f, namePaint)
                    ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, pNum, xNumStart, colNumW, baseline, colNumW - 2f, namePaint)
                    val posPaint = Paint(namePaint).apply {
                        textSize = (if (pPos.length >= 3) 5.8f else 6.8f) * slotScale
                    }
                    ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, pPos, xPosStart, colPosW, baseline, colPosW - 2f, posPaint)
                }
            }

            // 左端：個人守備成績（刺・補・失）
            val defPaint = Paint(textPaint).apply { textSize = 7.0f; color = COLOR_TEXT_MAIN }
            val defBaseline = y + rowH / 2f + 2.6f
            listOf(row.putOuts, row.assists, row.fieldingErrors).forEachIndexed { idx, v ->
                if (v > 0) ScoreSheetDrawPrimitives.drawCenteredText(canvas, "$v", xDefStart + colDefW * idx, colDefW, defBaseline, defPaint)
            }

            // 中央：各イニングセル
            for (col in 0 until maxCol) {
                val cellX = inningsLeft + col * cellW
                val cell = model.cells[Pair(col, row.battingOrder)]
                drawAtBatCell(canvas, cellX, y, cellW, rowH, cell, borderPaint, thinBorderPaint, model.symbols.droppedThirdStrike)

                // この打順・イニングで代打・代走・守備交代があれば縦波線を描画（二重描画・打者一巡時の誤描画を回避）
                val inn = model.colToInning[col] ?: (col + 1)
                val isFirstColOfInn = (0 until col).none { (model.colToInning[it] ?: (it + 1)) == inn }
                val sameInnOrderSubs = orderSubs.filter { it.inning == inn }
                val hasLaterSubInSameInn = sameInnOrderSubs.size <= 1 && (col + 1 until maxCol).any { otherCol ->
                    (model.colToInning[otherCol] ?: (otherCol + 1)) == inn &&
                        model.cells[Pair(otherCol, row.battingOrder)]?.let { c ->
                            c.isSubstitutionBoundary || !c.battingSubLabel.isNullOrBlank()
                        } == true
                }
                if (ScoreSheetLayoutHelper.shouldDrawFallbackSubWave(
                        isFirstColOfInn = isFirstColOfInn,
                        hasOrderSubInInn = sameInnOrderSubs.isNotEmpty(),
                        cellIsSubBoundary = cell?.isSubstitutionBoundary == true,
                        cellHasBattingSubLabel = !cell?.battingSubLabel.isNullOrBlank(),
                        hasLaterSubInSameInn = hasLaterSubInSameInn
                    )
                ) {
                    ScoreSheetDrawPrimitives.drawWavyLine(
                        canvas = canvas,
                        startX = cellX + 1.5f,
                        startY = y + 1f,
                        endX = cellX + 1.5f,
                        endY = y + rowH - 1f,
                        color = COLOR_HIT_RED,
                        amplitude = 1.2f,
                        wavelength = 4.5f
                    )
                }
            }

            // 右端：個人打撃成績 13 項目
            val st = row.stats
            val statValues = listOf(
                st.plateAppearances,
                st.atBats,
                st.runs,
                st.hits,
                st.homeRuns,
                st.totalBases,
                st.rbi,
                st.stolenBases,
                st.sacrificeBunts,
                st.sacrificeFlies,
                st.walks + st.hbp,
                st.strikeouts,
                st.leftOnBase
            )
            val statBaseline = y + rowH / 2f + 2.8f
            statValues.forEachIndexed { idx, value ->
                val isHitCol = idx == 3 && value > 0
                val p = Paint(if (isHitCol) boldPaint else textPaint).apply {
                    textSize = 7.2f
                    color = if (isHitCol) COLOR_HIT_RED else if (value == 0) COLOR_TEXT_SUB else COLOR_TEXT_MAIN
                }
                ScoreSheetDrawPrimitives.drawFittedCenteredText(
                    canvas = canvas,
                    text = if (st.plateAppearances > 0 || value > 0) "$value" else "",
                    left = statsLeft + idx * statColW,
                    width = statColW,
                    baselineY = statBaseline,
                    maxWidth = maxOf(4f, statColW - 1.5f),
                    paint = p
                )
            }

            // 行の横線
            canvas.drawLine(marginX, y, contentRight, y, borderPaint)
        }

        // 併殺（DP）・三重殺（TP）・重盗（DS）のセル間中括弧 } 描画
        val gridBodyTop = gridTop + headerH
        val orderToRowIdx = model.rows.mapIndexed { idx, r -> r.battingOrder to idx }.toMap()
        val tpTotalCountByGroup = model.cells.values
            .filter { it.isTriplePlayPart && it.doublePlayGroupId != null }
            .groupingBy { it.doublePlayGroupId }
            .eachCount()
        val dpTotalCountByGroup = model.cells.values
            .filter { it.isDoublePlayPart && !it.isTriplePlayPart && it.doublePlayGroupId != null }
            .groupingBy { it.doublePlayGroupId }
            .eachCount()
        val dsTotalCountByGroup = model.cells.values
            .filter { it.isDoubleStealPart && it.doubleStealGroupId != null }
            .groupingBy { it.doubleStealGroupId }
            .eachCount()

        for (col in 0 until maxCol) {
            val cellRightX = inningsLeft + (col + 1) * cellW
            val groupDraws = mutableListOf<Triple<List<Int>, String, Int>>()

            // TP（イベントIDごとに分割）
            model.cells.entries
                .filter { (k, c) -> k.first == col && c.isTriplePlayPart }
                .groupBy { (_, c) -> c.doublePlayGroupId }
                .entries
                .sortedBy { it.key ?: Int.MAX_VALUE }
                .forEach { (gid, entries) ->
                    val indices = entries.mapNotNull { (k, _) -> orderToRowIdx[k.second] }
                    val allowSingleCol = gid != null && (tpTotalCountByGroup[gid] ?: 0) >= 2
                    if (indices.size >= 2 || (indices.isNotEmpty() && allowSingleCol)) {
                        groupDraws.add(Triple(indices, model.symbols.triplePlay, COLOR_TEXT_MAIN))
                    }
                }

            // DP（イベントIDごとに分割）
            model.cells.entries
                .filter { (k, c) -> k.first == col && c.isDoublePlayPart && !c.isTriplePlayPart }
                .groupBy { (_, c) -> c.doublePlayGroupId }
                .entries
                .sortedBy { it.key ?: Int.MAX_VALUE }
                .forEach { (gid, entries) ->
                    val indices = entries.mapNotNull { (k, _) -> orderToRowIdx[k.second] }
                    val allowSingleCol = gid != null && (dpTotalCountByGroup[gid] ?: 0) >= 2
                    if (indices.size >= 2 || (indices.isNotEmpty() && allowSingleCol)) {
                        groupDraws.add(Triple(indices, model.symbols.doublePlay, COLOR_TEXT_MAIN))
                    }
                }

            // DS（イベントIDごとに分割し、同列別イベントの誤結合を防止）
            model.cells.entries
                .filter { (k, c) -> k.first == col && c.isDoubleStealPart }
                .groupBy { (_, c) -> c.doubleStealGroupId }
                .entries
                .sortedBy { it.key ?: Int.MAX_VALUE }
                .forEach { (gid, entries) ->
                    val indices = entries.mapNotNull { (k, _) -> orderToRowIdx[k.second] }
                    val allowSingleCol = gid != null && (dsTotalCountByGroup[gid] ?: 0) >= 2
                    if (indices.size >= 2 || (indices.isNotEmpty() && allowSingleCol)) {
                        groupDraws.add(Triple(indices, model.symbols.doubleSteal, COLOR_WALK_BLUE))
                    }
                }

            var braceSlot = 0
            for ((indices, label, color) in groupDraws) {
                val braceX = ScoreSheetLayoutHelper.computeBraceX(cellRightX, braceSlot)
                braceSlot++
                val blocks = ScoreSheetLayoutHelper.splitContiguousRowGroups(indices)
                for (block in blocks) {
                    val isSingleRow = block.first == block.last
                    val cellTopY = gridBodyTop + block.first * rowH
                    val topY = cellTopY + rowH * 0.2f
                    val botY = gridBodyTop + block.last * rowH + rowH * 0.8f
                    ScoreSheetDrawPrimitives.drawCellGroupBrace(
                        canvas = canvas,
                        braceX = braceX,
                        topY = topY,
                        bottomY = botY,
                        label = label,
                        color = color,
                        isSingleRow = isSingleRow,
                        cellTopY = cellTopY,
                        rowH = rowH,
                        braceSlot = braceSlot - 1
                    )
                }
            }
        }

        // =====================================================================
        // 3. 下部集計エリア（実物用紙準拠：安/四/失・得点(当回/累計)・投球数(当回/累計)） y = 520..578
        // =====================================================================
        val row1Y = bodyBottom
        val row2Y = row1Y + summaryRow1H
        val row3Y = row2Y + summaryRow2H

        canvas.drawRect(marginX, row1Y, contentRight, gridBottom, totalFillPaint)
        canvas.drawLine(marginX, row1Y, contentRight, row1Y, borderPaint)
        // 右端13列のチーム合計ブロックに不要な横罫線が貫通しないよう statsLeft で止める
        canvas.drawLine(marginX, row2Y, statsLeft, row2Y, borderPaint)
        canvas.drawLine(marginX, row3Y, statsLeft, row3Y, borderPaint)

        // 左見出し
        boldPaint.textSize = 7.2f
        boldPaint.color = COLOR_TEXT_MAIN
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "合計  安 / 四 / 失", marginX, leftFixedW, row1Y + 12f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "得点（当回 / 累計）", marginX, leftFixedW, row2Y + 13f, boldPaint)
        ScoreSheetDrawPrimitives.drawCenteredText(canvas, "投球数（当回 / 累計）", marginX, leftFixedW, row3Y + 13f, boldPaint)

        // 各イニング列の集計値
        val subColLabelPaint = Paint(textPaint).apply {
            textSize = 5.2f
            color = COLOR_TEXT_SUB
        }
        val valPaint = Paint(boldPaint).apply {
            textSize = 6.8f
            color = COLOR_TEXT_MAIN
        }
        for (col in 0 until maxCol) {
            val cx = inningsLeft + col * cellW
            val cs = model.inningColumnStats[col]

            // 行1: 安 / 四 / 失（3分割）
            val subW = cellW / 3f
            canvas.drawLine(cx + subW, row1Y, cx + subW, row2Y, thinBorderPaint)
            canvas.drawLine(cx + subW * 2, row1Y, cx + subW * 2, row2Y, thinBorderPaint)
            ScoreSheetDrawPrimitives.drawCenteredText(canvas, "安", cx, subW, row1Y + 6.5f, subColLabelPaint)
            ScoreSheetDrawPrimitives.drawCenteredText(canvas, "四", cx + subW, subW, row1Y + 6.5f, subColLabelPaint)
            ScoreSheetDrawPrimitives.drawCenteredText(canvas, "失", cx + subW * 2, subW, row1Y + 6.5f, subColLabelPaint)
            if (cs != null) {
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.hits}", cx, subW, row1Y + 15.5f, maxOf(4f, subW - 1.5f), valPaint)
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.walks}", cx + subW, subW, row1Y + 15.5f, maxOf(4f, subW - 1.5f), valPaint)
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.errors}", cx + subW * 2, subW, row1Y + 15.5f, maxOf(4f, subW - 1.5f), valPaint)
            }

            // 行2: 得点（斜め区切りで 当回 / 累計）
            canvas.drawLine(cx + cellW * 0.62f, row2Y + 2f, cx + cellW * 0.38f, row3Y - 2f, thinBorderPaint)
            if (cs != null) {
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.runs}", cx, cellW * 0.48f, row2Y + 10.5f, maxOf(4f, cellW * 0.44f), valPaint)
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.cumulativeRuns}", cx + cellW * 0.48f, cellW * 0.52f, row2Y + 17f, maxOf(4f, cellW * 0.48f), valPaint)
            }

            // 行3: 投球数（斜め区切りで 当回 / 累計）
            canvas.drawLine(cx + cellW * 0.62f, row3Y + 2f, cx + cellW * 0.38f, gridBottom - 2f, thinBorderPaint)
            if (cs != null && (cs.pitches > 0 || cs.cumulativePitches > 0)) {
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.pitches}", cx, cellW * 0.46f, row3Y + 10.5f, maxOf(4f, cellW * 0.42f), valPaint)
                ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "${cs.cumulativePitches}", cx + cellW * 0.46f, cellW * 0.54f, row3Y + 17f, maxOf(4f, cellW * 0.50f), valPaint)
            }
        }

        // 右端 13 項目のチーム合計（row1〜row3 の中央に表示）
        val totalPa = model.rows.sumOf { it.stats.plateAppearances }
        val totalAb = model.rows.sumOf { it.stats.atBats }
        val totalRuns = model.rows.sumOf { it.stats.runs }
        val totalHits = model.rows.sumOf { it.stats.hits }
        val totalHr = model.rows.sumOf { it.stats.homeRuns }
        val totalTb = model.rows.sumOf { it.stats.totalBases }
        val totalRbi = model.rows.sumOf { it.stats.rbi }
        val totalSb = model.rows.sumOf { it.stats.stolenBases }
        val totalSacB = model.rows.sumOf { it.stats.sacrificeBunts }
        val totalSacF = model.rows.sumOf { it.stats.sacrificeFlies }
        val totalWalks = model.rows.sumOf { it.stats.walks + it.stats.hbp }
        val totalSo = model.rows.sumOf { it.stats.strikeouts }
        val totalLob = model.rows.sumOf { it.stats.leftOnBase }
        val teamTotals13 = listOf(
            totalPa, totalAb, totalRuns, totalHits, totalHr, totalTb,
            totalRbi, totalSb, totalSacB, totalSacF, totalWalks, totalSo, totalLob
        )
        boldPaint.textSize = 7.4f
        boldPaint.color = COLOR_TEXT_MAIN
        teamTotals13.forEachIndexed { idx, value ->
            ScoreSheetDrawPrimitives.drawFittedCenteredText(canvas, "$value", statsLeft + idx * statColW, statColW, row2Y + 13f, maxOf(4f, statColW - 1.5f), boldPaint)
        }

        // グリッド外枠・主要縦線
        canvas.drawRect(marginX, gridTop, contentRight, gridBottom, borderPaint)
        canvas.drawLine(xDefStart + colDefW, gridTop, xDefStart + colDefW, bodyBottom, thinBorderPaint)
        canvas.drawLine(xDefStart + colDefW * 2, gridTop, xDefStart + colDefW * 2, bodyBottom, thinBorderPaint)
        canvas.drawLine(xPosStart, gridTop, xPosStart, bodyBottom, borderPaint)
        canvas.drawLine(xNumStart, gridTop, xNumStart, bodyBottom, thinBorderPaint)
        canvas.drawLine(xNameStart, gridTop, xNameStart, bodyBottom, borderPaint)
        canvas.drawLine(xOrderStart, gridTop, xOrderStart, bodyBottom, borderPaint)
        canvas.drawLine(inningsLeft, gridTop, inningsLeft, gridBottom, borderPaint)
        for (col in 1 until maxCol) {
            val x = inningsLeft + col * cellW
            canvas.drawLine(x, gridTop, x, gridBottom, borderPaint)
        }
        canvas.drawLine(statsLeft, gridTop, statsLeft, gridBottom, borderPaint)
        for (idx in 1 until statColCount) {
            val x = statsLeft + idx * statColW
            canvas.drawLine(x, gridTop, x, gridBottom, thinBorderPaint)
        }
    }

    /**
     * 先攻ページ（左ページ相当）上部ヘッダー：試合情報・対戦カード・審判/記録者欄
     */
    private fun drawAtBatCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        cell: ScoreSheetCell?,
        borderPaint: Paint,
        thinBorderPaint: Paint,
        droppedThirdStrikeSymbol: String = "振K"
    ) {
        // ボールカウント欄（左側）
        val bcW = minOf(12f, w * 0.24f)
        canvas.drawLine(x + bcW, y, x + bcW, y + h, thinBorderPaint)

        // 攻撃側交代（代打・代走）の縦波線＋PH/PRラベル
        val battingSubText = cell?.battingSubLabel?.takeIf { it.isNotBlank() }
        val defenseChangeText = listOfNotNull(
            cell?.pitcherChangeLabel?.takeIf { it.isNotBlank() },
            cell?.defenseChangeLabel?.takeIf { it.isNotBlank() }
        ).joinToString(" / ").takeIf { it.isNotBlank() }
        val hasBattingSub = battingSubText != null
        val hasDefenseChange = defenseChangeText != null

        val hasSubWave = cell?.isSubstitutionBoundary == true || hasBattingSub
        val topLabelScale = if (h < 24f) 0.78f else 1f
        val topSubBaselineY = y + (if (h < 24f) 4.4f else 5.6f)
        var topLabelBottomY = y

        if (hasSubWave) {
            ScoreSheetDrawPrimitives.drawWavyLine(
                canvas = canvas,
                startX = x + 1.5f,
                startY = y + 1f,
                endX = x + 1.5f,
                endY = y + h - 1f,
                color = COLOR_HIT_RED,
                amplitude = 1.2f,
                wavelength = 4.5f
            )
            battingSubText?.let { subLabel ->
                val subPaint = Paint().apply {
                    isAntiAlias = true
                    color = COLOR_HIT_RED
                    textSize = 4.3f * topLabelScale
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.LEFT
                }
                val availDiaW = maxOf(10f, w - bcW - 3f)
                val maxSubW = if (hasDefenseChange) maxOf(8f, availDiaW * 0.42f) else availDiaW
                canvas.drawText(ScoreSheetDrawPrimitives.truncateText(subLabel, subPaint, maxSubW), x + bcW + 1.5f, topSubBaselineY, subPaint)
                topLabelBottomY = maxOf(topLabelBottomY, topSubBaselineY + 1.2f)
            }
        }

        // 守備側交代（投手交代・守備交代）の横波線＋ラベル（保留?バッジ時は右端を手前で止める）
        defenseChangeText?.let { label ->
            val pendingBadgeReservedW = if (cell?.isPending == true) 6.5f else 0f
            ScoreSheetDrawPrimitives.drawWavyLine(
                canvas = canvas,
                startX = x + 1f,
                startY = y + 1.5f,
                endX = x + w - 1f - pendingBadgeReservedW,
                endY = y + 1.5f,
                color = COLOR_WALK_BLUE,
                amplitude = 1.1f,
                wavelength = 4.5f
            )
            val pLabelPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_WALK_BLUE
                textSize = 4.4f * topLabelScale
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val availDiaW = maxOf(10f, w - bcW - 3f - pendingBadgeReservedW)
            val maxLabelW = if (hasBattingSub) maxOf(8f, availDiaW * 0.54f) else maxOf(8f, w - bcW - 6f - pendingBadgeReservedW)
            val defBaselineY = y + (if (h < 24f) 4.6f else 5.8f)
            canvas.drawText(
                ScoreSheetDrawPrimitives.truncateText(label, pLabelPaint, maxLabelW),
                x + w - 2f - pendingBadgeReservedW,
                defBaselineY,
                pLabelPaint
            )
            topLabelBottomY = maxOf(topLabelBottomY, defBaselineY + 1.2f)
        }

        // ダイヤモンドの基準サイズ（四分割された各小部屋にゆとりを持たせる）
        val diaAreaW = w - bcW
        val midX = x + bcW + diaAreaW / 2f
        val midY = y + h / 2f
        val minDiaRadius = if (h < 30f) 4.0f else 5.5f
        val d = minOf(diaAreaW * 0.24f, h * 0.26f).coerceIn(minDiaRadius, 10.5f)

        val leftX = midX - d
        val rightX = midX + d
        val topY = midY - d
        val bottomY = midY + d

        // 実物用紙に準じた点線ガイド（ダイヤモンド ＋ 各頂点から外枠へ延びる四分割点線、ダイヤモンド内部には引かない）
        val guidePaint = Paint(thinBorderPaint).apply {
            color = Color.rgb(195, 202, 210)
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(2f, 2f), 0f)
        }
        val guidePath = Path().apply {
            moveTo(midX, bottomY)
            lineTo(rightX, midY)
            lineTo(midX, topY)
            lineTo(leftX, midY)
            close()
        }
        canvas.drawPath(guidePath, guidePaint)
        // 四分割の点線（ダイヤモンド各頂点からセル外枠まで）
        canvas.drawLine(midX, y, midX, topY, guidePaint)
        canvas.drawLine(midX, bottomY, midX, y + h, guidePaint)
        canvas.drawLine(x + bcW, midY, leftX, midY, guidePaint)
        canvas.drawLine(rightX, midY, x + w, midY, guidePaint)

        if (cell == null) return

        // 1. 投球履歴記号（赤波線時は左側余白を確保し、最大4列折返し＋はみ出し時は +N 表示）
        val bcLeftPad = if (hasSubWave) 3.2f else 0f
        val bcLeftX = x + bcLeftPad
        val usableBcW = (bcW - bcLeftPad).coerceAtLeast(4f)
        val reserveBottom = if (cell.cumulativePitchCount != null) 6.5f else 1.5f
        val topOffset = if (hasDefenseChange) 3.2f else 1.5f
        if (cell.pitchSymbols.isNotEmpty()) {
            val availH = maxOf(6f, h - reserveBottom - topOffset - 0.5f)
            val grid = ScoreSheetLayoutHelper.computePitchSymbolGrid(cell.pitchSymbols.size, availH, colWidth = usableBcW)
            val symPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_TEXT_MAIN
                textSize = grid.textSize
                textAlign = Paint.Align.CENTER
            }
            val totalCount = cell.pitchSymbols.size
            val showOverflow = totalCount > grid.maxVisible && grid.maxVisible >= 1
            val drawCount = if (showOverflow) grid.maxVisible else totalCount
            val colStep = usableBcW / grid.columns
            canvas.save()
            canvas.clipRect(bcLeftX + 0.3f, y + topOffset, x + bcW - 0.3f, y + h - reserveBottom + 0.5f)
            for (idx in 0 until drawCount) {
                val isOverflowSlot = showOverflow && idx == drawCount - 1
                val displaySym = if (isOverflowSlot) "+${totalCount - (drawCount - 1)}" else cell.pitchSymbols[idx]
                val colIdx = (idx / grid.rowsPerColumn).coerceAtMost(grid.columns - 1)
                val rowIdx = idx % grid.rowsPerColumn
                val px = bcLeftX + colStep * (colIdx + 0.5f)
                val py = y + topOffset + grid.textSize + rowIdx * grid.rowPitch
                if (py <= y + h - reserveBottom + 0.5f) {
                    if (isOverflowSlot) {
                        symPaint.textAlign = Paint.Align.LEFT
                        ScoreSheetDrawPrimitives.drawFittedCenteredText(
                            canvas, displaySym,
                            bcLeftX + colStep * colIdx, colStep, py,
                            maxOf(2f, colStep - 0.4f), symPaint
                        )
                        symPaint.textAlign = Paint.Align.CENTER
                    } else {
                        ScoreSheetDrawPrimitives.drawFittedCenteredText(
                            canvas, displaySym,
                            bcLeftX + colStep * colIdx, colStep, py,
                            maxOf(2f, colStep - 0.4f), symPaint
                        )
                    }
                }
            }
            canvas.restore()
        }
        cell.cumulativePitchCount?.let { pc ->
            val pcPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_GRID_DARK
                textSize = 4.6f
                textAlign = Paint.Align.LEFT
            }
            ScoreSheetDrawPrimitives.drawFittedCenteredText(
                canvas = canvas,
                text = "$pc",
                left = bcLeftX,
                width = usableBcW,
                baselineY = y + h - 1.5f,
                maxWidth = maxOf(3f, usableBcW - 0.6f),
                paint = pcPaint
            )
        }

        // 2. 進塁辺の描画（安打は赤太線・四死球は青線・走塁死は行き止まり線）
        val hitLinePaint = Paint().apply {
            isAntiAlias = true
            color = COLOR_HIT_RED
            style = Paint.Style.STROKE
            strokeWidth = 1.9f
        }
        val walkLinePaint = Paint().apply {
            isAntiAlias = true
            color = COLOR_WALK_BLUE
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val normalLinePaint = Paint().apply {
            isAntiAlias = true
            color = COLOR_TEXT_MAIN
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }

        if (cell.dest1Cause != null && cell.dest1Cause != "TB") {
            val p = when {
                cell.dest1IsHit -> hitLinePaint
                cell.dest1IsWalk -> walkLinePaint
                else -> normalLinePaint
            }
            canvas.drawLine(midX, bottomY, rightX, midY, p)
        }
        if (cell.dest2Cause != null && cell.dest2Cause != "TB" && cell.outOnBase != 2) {
            canvas.drawLine(rightX, midY, midX, topY, if (cell.dest2IsHit) hitLinePaint else normalLinePaint)
        }
        if (cell.dest3Cause != null && cell.dest3Cause != "TB" && cell.outOnBase != 3) {
            canvas.drawLine(midX, topY, leftX, midY, if (cell.dest3IsHit) hitLinePaint else normalLinePaint)
        }
        if (cell.destHCause != null && cell.outOnBase != 4) {
            canvas.drawLine(leftX, midY, midX, bottomY, if (cell.destHIsHit) hitLinePaint else normalLinePaint)
        }
        // 本塁打（ランニングHRを除く）は早稲田式の二重ひし形を描画
        if (cell.hitBases == 4 && !cell.isRunningHomeRun) {
            val innerD = d * 0.68f
            val innerHrPath = Path().apply {
                moveTo(midX, midY + innerD)
                lineTo(midX + innerD, midY)
                lineTo(midX, midY - innerD)
                lineTo(midX - innerD, midY)
                close()
            }
            val innerHrPaint = Paint(hitLinePaint).apply { strokeWidth = 1.1f }
            canvas.drawPath(innerHrPath, innerHrPaint)
        }

        // 走塁死の行き止まり線（牽制死は帰塁元の塁へ記入するため次塁方向の線を引かない）
        val isPickoffOut = cell.outText?.contains(ScorebookConfig.symbols.pickoff) == true
        if (!isPickoffOut) {
            when (cell.outOnBase) {
                2 -> ScoreSheetDrawPrimitives.drawDeadEndEdge(canvas, rightX, midY, midX, topY, normalLinePaint)
                3 -> ScoreSheetDrawPrimitives.drawDeadEndEdge(canvas, midX, topY, leftX, midY, normalLinePaint)
                4 -> ScoreSheetDrawPrimitives.drawDeadEndEdge(canvas, leftX, midY, midX, bottomY, normalLinePaint)
            }
        }

        // 3. 四分割された各小部屋のテキスト（右下: 1塁・打撃結果、右上: 2塁、左上: 3塁、左下: 本塁）
        // 外枠の端に寄りすぎず、ダイヤモンドとも重ならない各小部屋の中央寄りに配置する
        val cornerPaint = Paint().apply {
            isAntiAlias = true
            textSize = minOf(6.6f, h * 0.20f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val roomXFactor = if (h < 30f) 0.30f else 0.27f
        val rightRoomCx = midX + diaAreaW * roomXFactor
        val leftRoomCx = midX - diaAreaW * roomXFactor
        val topRoomBaseline = midY - h * 0.25f + cornerPaint.textSize * 0.35f
        val bottomRoomBaseline = midY + h * 0.29f + cornerPaint.textSize * 0.35f
        val minTopRoomBaseline = if (topLabelBottomY > y) topLabelBottomY + cornerPaint.textSize * 0.85f else null

        // 1塁 (右下小部屋): 出塁原因、または打者アウト時のアウト内容
        val bottomRightText = cell.dest1Cause ?: if (cell.isOut && cell.outOnBase == null) cell.outText else null
        bottomRightText?.let { text ->
            cornerPaint.color = when {
                text == "TB" -> COLOR_TEXT_SUB
                cell.dest1IsHit -> COLOR_HIT_RED
                cell.dest1IsWalk -> COLOR_WALK_BLUE
                else -> COLOR_TEXT_MAIN
            }
            val isInfieldHitStyle = cell.isInfieldHit && cell.dest1IsHit
            val dotReserveW = when {
                cell.dest1IsHit && cell.hitLocation == "GAP" -> 5.0f
                cell.dest1IsHit && cell.hitLocation == "LINE" -> 3.0f
                else -> 0f
            }
            val originalTextSize = cornerPaint.textSize
            val originalScaleX = cornerPaint.textScaleX
            val displayBaseText = ScoreSheetLayoutHelper.computePlaySymbolDisplayText(text, droppedThirdStrikeSymbol)
            val infieldArch = if (isInfieldHitStyle) {
                ScoreSheetLayoutHelper.computeInfieldHitArchLayout(
                    midX = midX,
                    midY = midY,
                    rightX = rightX,
                    bottomY = bottomY,
                    cellRightX = x + w,
                    cellBottomY = y + h,
                    isInningEnd = cell.isInningEnd
                )
            } else {
                null
            }
            val cx: Float
            val ty: Float
            val availFirstW: Float
            if (infieldArch != null) {
                val baseSize = minOf(originalTextSize, infieldArch.maxTextSize)
                cornerPaint.textSize = baseSize
                availFirstW = (infieldArch.maxTextWidth - dotReserveW).coerceAtLeast(4f)
                val measuredWidth = cornerPaint.measureText(displayBaseText)
                val fitted = ScoreSheetLayoutHelper.computeFittedTextScale(
                    measuredWidth = measuredWidth,
                    maxWidth = availFirstW,
                    minFontScale = 0.45f,
                    minScaleX = 0.65f
                )
                cornerPaint.textSize = baseSize * fitted.fontScale
                cornerPaint.textScaleX = originalScaleX * fitted.scaleX
                cx = infieldArch.textCenterX
                val hasTrajectoryMark = text.any { it == '⌒' || it == '¯' || it == 'ˇ' }
                ty = infieldArch.textCenterY + cornerPaint.textSize * (if (hasTrajectoryMark) 0.45f else 0.35f)
            } else {
                val firstLayout = ScoreSheetLayoutHelper.computeFirstBaseRoomLayout(
                    midX = midX,
                    rightEdgeX = x + w,
                    bottomRoomBaseline = bottomRoomBaseline,
                    isInningEnd = cell.isInningEnd
                )
                availFirstW = (firstLayout.maxWidth - dotReserveW).coerceAtLeast(4f)
                cx = firstLayout.cx
                ty = firstLayout.baselineY
                val measuredWidth = cornerPaint.measureText(displayBaseText)
                val fitted = ScoreSheetLayoutHelper.computeFittedTextScale(
                    measuredWidth = measuredWidth,
                    maxWidth = availFirstW,
                    minFontScale = 0.45f,
                    minScaleX = 0.65f
                )
                cornerPaint.textSize = originalTextSize * fitted.fontScale
                cornerPaint.textScaleX = originalScaleX * fitted.scaleX
            }
            val safeDrawText = if (cornerPaint.measureText(displayBaseText) > availFirstW) {
                val trajectoryPrefix = text.firstOrNull()?.takeIf { it == '⌒' || it == '¯' || it == 'ˇ' }?.toString().orEmpty()
                val body = if (trajectoryPrefix.isNotEmpty()) displayBaseText.removePrefix(trajectoryPrefix) else displayBaseText
                val prefixW = if (trajectoryPrefix.isNotEmpty()) cornerPaint.measureText(trajectoryPrefix) else 0f
                val truncatedBody = ScoreSheetDrawPrimitives.truncateText(body, cornerPaint, (availFirstW - prefixW).coerceAtLeast(4f))
                trajectoryPrefix + truncatedBody
            } else {
                text
            }

            canvas.save()
            canvas.clipRect(midX + 0.5f, midY, x + w, y + h)
            val displayText = ScoreSheetDrawPrimitives.drawPlaySymbolText(canvas, safeDrawText, cx, ty, cornerPaint, droppedThirdStrikeSymbol)
            // 安打の落下位置ドット（上=オーバー / 下=前 / 横=線上）
            if (cell.dest1IsHit && cell.hitLocation != null) {
                val tw = cornerPaint.measureText(displayText)
                val dotP = Paint().apply {
                    isAntiAlias = true
                    color = COLOR_HIT_RED
                    style = Paint.Style.FILL
                }
                when (cell.hitLocation) {
                    "OVER" -> canvas.drawCircle(
                        cx,
                        ScoreSheetLayoutHelper.computeOverDotY(text, ty, cornerPaint.textSize),
                        1.0f,
                        dotP
                    )
                    "FRONT" -> canvas.drawCircle(cx, ty + 1.4f, 1.0f, dotP)
                    "LINE" -> {
                        val dotX = if (ScoreSheetLayoutHelper.isLeftLineHit(text)) cx - tw / 2f - 1.4f else cx + tw / 2f + 1.4f
                        canvas.drawCircle(dotX, ty - cornerPaint.textSize * 0.35f, 1.0f, dotP)
                    }
                    "GAP" -> {
                        if (!displayText.contains("・")) {
                            val dotY = ty - cornerPaint.textSize * 0.35f
                            canvas.drawCircle(cx - tw / 2f - 1.2f, dotY, 0.9f, dotP)
                            canvas.drawCircle(cx + tw / 2f + 1.2f, dotY, 0.9f, dotP)
                        }
                    }
                }
            }
            canvas.restore()
            // 内野安打: 1塁赤斜線の両端から右下へゆったり膨らむアーチ（clipRect外で描画して端切れを防止）
            if (infieldArch != null) {
                val archPath = Path().apply {
                    moveTo(midX, bottomY)
                    quadTo(infieldArch.ctrlX, infieldArch.ctrlY, rightX, midY)
                }
                val archPaint = Paint(hitLinePaint).apply {
                    strokeWidth = 1.1f
                    strokeCap = Paint.Cap.ROUND
                    style = Paint.Style.STROKE
                }
                canvas.drawPath(archPath, archPaint)
            }
            cornerPaint.textSize = originalTextSize
            cornerPaint.textScaleX = originalScaleX
        }
        val cornerMaxW = maxOf(6f, (diaAreaW / 2f) - 2.4f)
        // 2塁 (右上小部屋)
        cell.dest2Cause?.takeIf { it.isNotBlank() }?.let { cause ->
            cornerPaint.color = when {
                cause == "TB" -> COLOR_TEXT_SUB
                cell.dest2IsHit -> COLOR_HIT_RED
                else -> COLOR_TEXT_MAIN
            }
            val ty = ScoreSheetLayoutHelper.computeTopRoomBaseline(
                topRoomBaseline = topRoomBaseline,
                midY = midY,
                hasTopLabel = hasDefenseChange || cell.isPending,
                minBaselineY = minTopRoomBaseline
            )
            ScoreSheetDrawPrimitives.drawFittedCornerText(canvas, cause, rightRoomCx, ty, cornerMaxW, cornerPaint)
        }
        // 3塁 (左上小部屋)
        cell.dest3Cause?.takeIf { it.isNotBlank() }?.let { cause ->
            cornerPaint.color = when {
                cause == "TB" -> COLOR_TEXT_SUB
                cell.dest3IsHit -> COLOR_HIT_RED
                else -> COLOR_TEXT_MAIN
            }
            val ty = ScoreSheetLayoutHelper.computeTopRoomBaseline(
                topRoomBaseline = topRoomBaseline,
                midY = midY,
                hasTopLabel = hasBattingSub,
                minBaselineY = minTopRoomBaseline
            )
            ScoreSheetDrawPrimitives.drawFittedCornerText(canvas, cause, leftRoomCx, ty, cornerMaxW, cornerPaint)
        }
        // 本塁 (左下小部屋)
        cell.destHCause?.takeIf { it.isNotBlank() }?.let { cause ->
            cornerPaint.color = if (cell.destHIsHit) COLOR_HIT_RED else COLOR_TEXT_MAIN
            ScoreSheetDrawPrimitives.drawFittedCornerText(canvas, cause, leftRoomCx, bottomRoomBaseline, cornerMaxW, cornerPaint)
        }

        // 4. ダイヤモンド中央（異常データ時もコメント通り得点優先で安全描画）
        if (cell.scored) {
            val dotRadius = minOf(3.8f, d * 0.38f)
            val dotPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_HIT_RED
                style = if (cell.isEarnedRun) Paint.Style.FILL else Paint.Style.STROKE
                strokeWidth = 1.4f
            }
            canvas.drawCircle(midX, midY, dotRadius, dotPaint)
        } else if (cell.isOut) {
            val roman = when (cell.outCount) {
                1 -> "Ⅰ"
                2 -> "Ⅱ"
                3 -> "Ⅲ"
                else -> "×"
            }
            val countPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_HIT_RED
                textSize = minOf(8.5f, diaAreaW * 0.28f, h * 0.28f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(roman, midX, midY + countPaint.textSize * 0.35f, countPaint)
        } else if (cell.isLeftOnBase) {
            val lobPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_TEXT_MAIN
                textSize = minOf(9f, h * 0.28f)
                typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("ℓ", midX, midY + 3f, lobPaint)
        }

        // 5. イニング終了（3アウト目）の右下角 二重斜線 //（セル外枠内に収める）
        if (cell.isInningEnd) {
            val changePaint = Paint(borderPaint).apply {
                color = COLOR_TEXT_MAIN
                strokeWidth = 1.2f
            }
            canvas.drawLine(x + w - 6.0f, y + h - 0.3f, x + w - 0.3f, y + h - 6.0f, changePaint)
            canvas.drawLine(x + w - 3.0f, y + h - 0.3f, x + w - 0.3f, y + h - 3.0f, changePaint)
        }

        // 6. あとで確認（保留）マーク（右上角 ? バッジ）
        if (cell.isPending) {
            val pendingPaint = Paint().apply {
                isAntiAlias = true
                color = COLOR_WALK_BLUE
                textSize = if (hasDefenseChange) minOf(5.8f, h * 0.18f) else minOf(6.8f, h * 0.21f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val topYBadge = y + (if (hasDefenseChange) 1.6f else 0.8f) + pendingPaint.textSize
            canvas.drawText("?", x + w - 1.5f, topYBadge, pendingPaint)
        }
    }

}
