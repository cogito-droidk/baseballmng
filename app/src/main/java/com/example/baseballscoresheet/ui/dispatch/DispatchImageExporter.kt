package com.example.baseballscoresheet.ui.dispatch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.example.baseballscoresheet.data.Coach
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.ParkingType
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.VehicleAssignment
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import kotlin.math.ceil

/**
 * 配車計画を洗練されたモダンな車モチーフカード表の PNG 画像として生成・共有するエクスポーター。
 * ※ 要件によりチーム名・定員数は表示しない。
 */
object DispatchImageExporter {

    private const val COLOR_CANVAS_BG = 0xFFF3F6F3.toInt()
    private const val COLOR_CARD_BG = 0xFFFFFFFF.toInt()
    private const val COLOR_CARD_SHADOW = 0x140F1E11.toInt()
    private const val COLOR_CARD_BORDER = 0xFFDCE4DD.toInt()
    private const val COLOR_DIVIDER = 0xFFECF0EC.toInt()

    private const val COLOR_PRIMARY = 0xFF1B5E20.toInt()
    private const val COLOR_PRIMARY_SOFT = 0xFFE8F3E9.toInt()
    private const val COLOR_TEXT_MAIN = 0xFF161D17.toInt()
    private const val COLOR_TEXT_SUB = 0xFF5A665C.toInt()
    private const val COLOR_TEXT_MUTED = 0xFF839085.toInt()

    private const val COLOR_DOT_PLAYER = 0xFF1B5E20.toInt()
    private const val COLOR_DOT_COACH = 0xFF2C5282.toInt()
    private const val COLOR_DOT_GUEST = 0xFF718096.toInt()

    private const val COLOR_PILL_PLAYER_BG = 0xFFF0F4F0.toInt()
    private const val COLOR_PILL_PLAYER_TEXT = 0xFF3A4A3D.toInt()
    private const val COLOR_PILL_COACH_BG = 0xFFEBF4FF.toInt()
    private const val COLOR_PILL_COACH_TEXT = 0xFF2B4C7E.toInt()
    private const val COLOR_PILL_GUEST_BG = 0xFFF2F4F7.toInt()
    private const val COLOR_PILL_GUEST_TEXT = 0xFF4A5568.toInt()

    private const val COLOR_TAG_LUGGAGE_BG = 0xFFFEF3C7.toInt()
    private const val COLOR_TAG_LUGGAGE_TEXT = 0xFF92400E.toInt()
    private const val COLOR_TAG_VENUE_BG = 0xFFE6F4EA.toInt()
    private const val COLOR_TAG_VENUE_TEXT = 0xFF1B5E20.toInt()
    private const val COLOR_TAG_COIN_BG = 0xFFE8F0FE.toInt()
    private const val COLOR_TAG_COIN_TEXT = 0xFF1A56DB.toInt()

    private const val COLOR_TIRE = 0xFF2A332C.toInt()

    private enum class RiderKind { PLAYER, COACH, GUEST }
    private data class RiderRow(val name: String, val tag: String, val kind: RiderKind)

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
        plan: DispatchPlan,
        playersById: Map<Long, Player>,
        coachesById: Map<Long, Coach> = emptyMap()
    ): Bitmap {
        val width = 1080
        val margin = 40f
        val gap = 24f

        val columns = if (plan.assignments.size <= 1) 1 else 2
        val cardWidth = (width - margin * 2f - gap * (columns - 1)) / columns

        // ヘッダーカード高さ計算（チーム名は表示しない）
        val metaItems = buildMetaItems(plan)
        val noteLines = if (plan.note.isNotBlank()) wrapLines(plan.note.trim(), 42) else emptyList()
        val headerHeight = 132f +
            (if (metaItems.isNotEmpty()) 16f + metaItems.size * 38f else 0f) +
            (if (noteLines.isNotEmpty()) 14f + noteLines.size * 30f else 0f) +
            24f

        // 各車カードの行リストと高さ計算
        val carRowsList = plan.assignments.map { a -> buildRiderRows(a, playersById, coachesById) }
        val rowHeight = 50f

        fun calcCardHeight(assignment: VehicleAssignment, rows: List<RiderRow>): Float {
            val topArea = 104f
            val badgeArea = if (assignment.hasLuggage || assignment.parkingType != ParkingType.NONE) 42f else 0f
            val memoArea = if (assignment.parkingMemo.isNotBlank()) 32f else 0f
            val tableArea = maxOf(1, rows.size) * rowHeight + 18f
            val bottomPadding = 24f
            return topArea + badgeArea + memoArea + tableArea + bottomPadding
        }

        val rowPairs = plan.assignments.indices.chunked(columns)
        val rowHeights = rowPairs.map { indices ->
            indices.maxOf { idx -> calcCardHeight(plan.assignments[idx], carRowsList[idx]) } + 16f
        }

        val carsSectionHeight = if (rowHeights.isEmpty()) {
            140f
        } else {
            rowHeights.sum() + (rowHeights.size - 1) * gap
        }

        // 自力（現地集合）メンバー（選手 + コーチ）
        val selfRows = buildSelfArrivalRows(plan, playersById, coachesById)
        val selfPerRow = 3
        val selfSectionHeight = if (selfRows.isEmpty()) {
            0f
        } else {
            val lines = ceil(selfRows.size / selfPerRow.toFloat()).toInt().coerceAtLeast(1)
            24f + 76f + lines * 50f + 22f
        }

        val footerHeight = 44f
        val totalHeight = (margin + headerHeight + gap + carsSectionHeight + selfSectionHeight + footerHeight + margin)
            .toInt()
            .coerceAtLeast(560)

        val scale = computeSafeBitmapScale(width, totalHeight)
        val bmpW = (width * scale).toInt().coerceAtLeast(1)
        val bmpH = (totalHeight * scale).toInt().coerceAtLeast(1)
        val bmp = try {
            Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            val fb = (scale * 0.5f).coerceAtLeast(0.15f)
            runCatching {
                Bitmap.createBitmap((width * fb).toInt().coerceAtLeast(1), (totalHeight * fb).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            }.getOrNull() ?: throw OutOfMemoryError("配車表画像のメモリ確保に失敗しました")
        }
        val canvas = Canvas(bmp)
        canvas.save()
        canvas.scale(bmp.width.toFloat() / width.toFloat(), bmp.height.toFloat() / totalHeight.toFloat())
        canvas.drawColor(COLOR_CANVAS_BG)

        // 1. ヘッダーカード描画
        var currentY = margin
        drawHeaderCard(
            canvas = canvas,
            left = margin,
            top = currentY,
            cardWidth = width - margin * 2f,
            cardHeight = headerHeight,
            plan = plan,
            metaItems = metaItems,
            noteLines = noteLines
        )
        currentY += headerHeight + gap

        // 2. 配車カード描画
        if (plan.assignments.isEmpty()) {
            val emptyRect = RectF(margin, currentY, width - margin, currentY + 120f)
            drawRoundedCardSurface(canvas, emptyRect, 20f)
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 26f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("配車がまだ登録されていません", width / 2f, currentY + 70f, emptyPaint)
            currentY += 140f
        } else {
            rowPairs.forEachIndexed { rowIdx, indices ->
                val cardH = rowHeights[rowIdx] - 16f
                indices.forEachIndexed { colIdx, assignIdx ->
                    val left = margin + colIdx * (cardWidth + gap)
                    drawModernCarCard(
                        canvas = canvas,
                        left = left,
                        top = currentY,
                        cardWidth = cardWidth,
                        cardHeight = cardH,
                        index = assignIdx,
                        assignment = plan.assignments[assignIdx],
                        rows = carRowsList[assignIdx],
                        rowHeight = rowHeight
                    )
                }
                currentY += rowHeights[rowIdx] + gap
            }
        }

        // 3. 自力（現地集合）カード描画
        if (selfRows.isNotEmpty()) {
            currentY += 4f
            drawSelfArrivalCard(
                canvas = canvas,
                left = margin,
                top = currentY,
                cardWidth = width - margin * 2f,
                rows = selfRows,
                perRow = selfPerRow
            )
        }

        // 4. さりげないフッター
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = 19f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("ベボマネ", width - margin, totalHeight - 24f, footerPaint)
        canvas.restore()

        return bmp
    }

    private fun buildMetaItems(plan: DispatchPlan): List<Pair<String, String>> {
        return buildList {
            if (plan.destination.isNotBlank()) {
                add("行き先" to plan.destination.trim())
            }
            val meeting = listOf(plan.meetingTime, plan.meetingPlace)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("  /  ")
            if (meeting.isNotEmpty()) {
                add("集合" to meeting)
            }
        }
    }

    private fun buildRiderRows(
        assignment: VehicleAssignment,
        playersById: Map<Long, Player>,
        coachesById: Map<Long, Coach>
    ): List<RiderRow> {
        return buildList {
            assignment.playerIds.forEach { pid ->
                val p = playersById[pid]
                if (p != null) {
                    add(RiderRow(name = p.name, tag = p.grade, kind = RiderKind.PLAYER))
                }
            }
            assignment.coachIds.forEach { cid ->
                val c = coachesById[cid]
                if (c != null) {
                    add(RiderRow(name = c.name, tag = c.role.ifBlank { "コーチ" }, kind = RiderKind.COACH))
                }
            }
            assignment.guestRiders.forEach { guest ->
                val trimmed = guest.trim()
                if (trimmed.isNotEmpty()) {
                    add(RiderRow(name = trimmed, tag = "同乗", kind = RiderKind.GUEST))
                }
            }
        }
    }

    private fun buildSelfArrivalRows(
        plan: DispatchPlan,
        playersById: Map<Long, Player>,
        coachesById: Map<Long, Coach>
    ): List<RiderRow> {
        return buildList {
            plan.selfArrivalPlayerIds.forEach { pid ->
                val p = playersById[pid]
                if (p != null) {
                    add(RiderRow(name = p.name, tag = p.grade, kind = RiderKind.PLAYER))
                }
            }
            plan.selfArrivalCoachIds.forEach { cid ->
                val c = coachesById[cid]
                if (c != null) {
                    add(RiderRow(name = c.name, tag = c.role.ifBlank { "コーチ" }, kind = RiderKind.COACH))
                }
            }
        }
    }

    private fun drawRoundedCardSurface(canvas: Canvas, rect: RectF, radius: Float) {
        val shadowRect = RectF(rect.left, rect.top + 4f, rect.right, rect.bottom + 4f)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CARD_SHADOW }
        canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CARD_BG }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_CARD_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
    }

    private fun drawHeaderCard(
        canvas: Canvas,
        left: Float,
        top: Float,
        cardWidth: Float,
        cardHeight: Float,
        plan: DispatchPlan,
        metaItems: List<Pair<String, String>>,
        noteLines: List<String>
    ) {
        val rect = RectF(left, top, left + cardWidth, top + cardHeight)
        drawRoundedCardSurface(canvas, rect, 22f)

        // 左端の細く上品なグラウンドグリーンアクセントバー
        val accentRect = RectF(left + 16f, top + 22f, left + 24f, top + cardHeight - 22f)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY }
        canvas.drawRoundRect(accentRect, 4f, 4f, accentPaint)

        val contentLeft = left + 44f
        val contentWidth = cardWidth - 72f

        // 上段：配車表ピル + 日程
        val pillEnd = drawPill(
            canvas = canvas,
            x = contentLeft,
            top = top + 24f,
            text = "配車表",
            bgColor = COLOR_PRIMARY,
            textColor = Color.WHITE,
            textSize = 20f,
            padH = 16f,
            height = 34f
        )
        if (plan.date.isNotBlank()) {
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(plan.date, pillEnd + 16f, top + 50f, datePaint)
        }

        // メインタイトル
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MAIN
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleText = plan.title.ifBlank { "配車のお知らせ" }
        canvas.drawText(ellipsize(titleText, titlePaint, contentWidth), contentLeft, top + 108f, titlePaint)

        var y = top + 132f

        // メタ情報（行き先・集合）
        if (metaItems.isNotEmpty()) {
            y += 12f
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 21f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_MAIN
                textSize = 23f
            }
            metaItems.forEach { (label, value) ->
                canvas.drawText(label, contentLeft, y + 22f, labelPaint)
                canvas.drawText(
                    ellipsize(value, valuePaint, contentWidth - 96f),
                    contentLeft + 92f,
                    y + 22f,
                    valuePaint
                )
                y += 38f
            }
        }

        // 連絡メモ
        if (noteLines.isNotEmpty()) {
            y += 10f
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 21f
            }
            noteLines.forEach { line ->
                canvas.drawText(ellipsize(line, notePaint, contentWidth), contentLeft, y + 20f, notePaint)
                y += 30f
            }
        }
    }

    private fun drawModernCarCard(
        canvas: Canvas,
        left: Float,
        top: Float,
        cardWidth: Float,
        cardHeight: Float,
        index: Int,
        assignment: VehicleAssignment,
        rows: List<RiderRow>,
        rowHeight: Float
    ) {
        val bodyRect = RectF(left, top, left + cardWidth, top + cardHeight)
        drawRoundedCardSurface(canvas, bodyRect, 22f)

        // 上部の控えめなアクセントライン（カードの角丸内に収める）
        val topBarRect = RectF(left + 20f, top, left + cardWidth - 20f, top + 6f)
        val topBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY }
        canvas.drawRoundRect(topBarRect, 3f, 3f, topBarPaint)

        // 左上に洗練されたミニバン風フラットアイコンを描画
        drawCleanCarIcon(canvas, left + 22f, top + 24f)

        // 車名 + 運転手
        val textLeft = left + 90f
        val textMaxW = cardWidth - 112f
        val carNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MAIN
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val carTitle = "${index + 1}. ${assignment.vehicleName.ifBlank { "配車${index + 1}" }}"
        canvas.drawText(ellipsize(carTitle, carNamePaint, textMaxW), textLeft, top + 52f, carNamePaint)

        val driverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 21f
        }
        val driverStr = if (assignment.driverName.isNotBlank()) "運転: ${assignment.driverName}" else "運転: 未定"
        canvas.drawText(ellipsize(driverStr, driverPaint, textMaxW), textLeft, top + 84f, driverPaint)

        var y = top + 104f

        // バッジ行（荷物あり・駐車区分）※定員は非表示
        if (assignment.hasLuggage || assignment.parkingType != ParkingType.NONE) {
            var bx = left + 22f
            if (assignment.hasLuggage) {
                bx = drawPill(
                    canvas = canvas,
                    x = bx,
                    top = y,
                    text = "荷物あり",
                    bgColor = COLOR_TAG_LUGGAGE_BG,
                    textColor = COLOR_TAG_LUGGAGE_TEXT,
                    textSize = 18f,
                    padH = 14f,
                    height = 30f
                ) + 10f
            }
            if (assignment.parkingType != ParkingType.NONE) {
                val (bg, fg) = if (assignment.parkingType == ParkingType.VENUE) {
                    COLOR_TAG_VENUE_BG to COLOR_TAG_VENUE_TEXT
                } else {
                    COLOR_TAG_COIN_BG to COLOR_TAG_COIN_TEXT
                }
                drawPill(
                    canvas = canvas,
                    x = bx,
                    top = y,
                    text = assignment.parkingType.label,
                    bgColor = bg,
                    textColor = fg,
                    textSize = 18f,
                    padH = 14f,
                    height = 30f
                )
            }
            y += 42f
        }

        if (assignment.parkingMemo.isNotBlank()) {
            val memoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 19f
            }
            canvas.drawText(
                ellipsize("駐車メモ: ${assignment.parkingMemo.trim()}", memoPaint, cardWidth - 44f),
                left + 22f,
                y + 18f,
                memoPaint
            )
            y += 32f
        }

        // 同乗者表
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_DIVIDER
            strokeWidth = 2f
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MAIN
            textSize = 23f
        }

        if (rows.isEmpty()) {
            canvas.drawLine(left + 20f, y, left + cardWidth - 20f, y, dividerPaint)
            val nonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_MUTED
                textSize = 21f
            }
            canvas.drawText("同乗者なし", left + 24f, y + 34f, nonePaint)
        } else {
            rows.forEachIndexed { rIdx, row ->
                val rowTop = y + rIdx * rowHeight
                canvas.drawLine(left + 20f, rowTop, left + cardWidth - 20f, rowTop, dividerPaint)

                // 種別ドット
                val dotColor = when (row.kind) {
                    RiderKind.PLAYER -> COLOR_DOT_PLAYER
                    RiderKind.COACH -> COLOR_DOT_COACH
                    RiderKind.GUEST -> COLOR_DOT_GUEST
                }
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotColor }
                canvas.drawCircle(left + 32f, rowTop + rowHeight / 2f, 4.5f, dotPaint)

                // 右側ミニピル（学年 / 役職 / 同乗）
                var tagReservedWidth = 24f
                if (row.tag.isNotBlank()) {
                    val (pillBg, pillFg) = when (row.kind) {
                        RiderKind.PLAYER -> COLOR_PILL_PLAYER_BG to COLOR_PILL_PLAYER_TEXT
                        RiderKind.COACH -> COLOR_PILL_COACH_BG to COLOR_PILL_COACH_TEXT
                        RiderKind.GUEST -> COLOR_PILL_GUEST_BG to COLOR_PILL_GUEST_TEXT
                    }
                    val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 18f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val maxTagTextW = (cardWidth * 0.34f - 22f).coerceAtLeast(48f)
                    val displayTag = ellipsize(row.tag, measurePaint, maxTagTextW)
                    val pillW = measurePaint.measureText(displayTag) + 22f
                    val pillX = left + cardWidth - 22f - pillW
                    drawPill(
                        canvas = canvas,
                        x = pillX,
                        top = rowTop + (rowHeight - 28f) / 2f,
                        text = displayTag,
                        bgColor = pillBg,
                        textColor = pillFg,
                        textSize = 18f,
                        padH = 11f,
                        height = 28f
                    )
                    tagReservedWidth = pillW + 34f
                }

                // 名前
                val maxNameW = cardWidth - 48f - tagReservedWidth
                canvas.drawText(
                    ellipsize(row.name, namePaint, maxNameW),
                    left + 48f,
                    rowTop + 33f,
                    namePaint
                )
            }
        }

        // 下部のさりげないタイヤアクセント（主張しすぎない洗練シルエット）
        val tirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TIRE }
        val tireW = 54f
        val tireH = 10f
        val tireY = top + cardHeight - 1f
        val leftTire = RectF(left + cardWidth * 0.16f, tireY, left + cardWidth * 0.16f + tireW, tireY + tireH)
        val rightTire = RectF(left + cardWidth * 0.84f - tireW, tireY, left + cardWidth * 0.84f, tireY + tireH)
        canvas.drawRoundRect(leftTire, 5f, 5f, tirePaint)
        canvas.drawRoundRect(rightTire, 5f, 5f, tirePaint)
    }

    /** カード左上に配置するミニマル＆フラットな車アイコン（54x54px 相当） */
    private fun drawCleanCarIcon(canvas: Canvas, x: Float, y: Float) {
        val bgRect = RectF(x, y, x + 54f, y + 54f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY_SOFT }
        canvas.drawRoundRect(bgRect, 14f, 14f, bgPaint)

        val carPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            style = Paint.Style.FILL
        }
        // 滑らかな車体シルエット
        val path = Path().apply {
            moveTo(x + 11f, y + 34f)
            lineTo(x + 11f, y + 26f)
            lineTo(x + 16f, y + 17f)
            lineTo(x + 38f, y + 17f)
            lineTo(x + 43f, y + 26f)
            lineTo(x + 43f, y + 34f)
            close()
        }
        canvas.drawPath(path, carPaint)

        // フロントガラス抜き
        val winRect = RectF(x + 17f, y + 20f, x + 37f, y + 26f)
        val winPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY_SOFT }
        canvas.drawRoundRect(winRect, 2f, 2f, winPaint)

        // タイヤ2つ
        canvas.drawCircle(x + 18f, y + 35.5f, 4.2f, carPaint)
        canvas.drawCircle(x + 36f, y + 35.5f, 4.2f, carPaint)
        val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(x + 18f, y + 35.5f, 1.8f, hubPaint)
        canvas.drawCircle(x + 36f, y + 35.5f, 1.8f, hubPaint)
    }

    private fun drawSelfArrivalCard(
        canvas: Canvas,
        left: Float,
        top: Float,
        cardWidth: Float,
        rows: List<RiderRow>,
        perRow: Int
    ) {
        val lines = rows.chunked(perRow)
        val height = 72f + lines.size * 50f + 16f
        val rect = RectF(left, top, left + cardWidth, top + height)
        drawRoundedCardSurface(canvas, rect, 22f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("自力（現地集合・${rows.size}名）", left + 24f, top + 46f, titlePaint)

        val cellGap = 12f
        val cellWidth = (cardWidth - 48f - cellGap * (perRow - 1)) / perRow
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MAIN
            textSize = 21f
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 17f
            textAlign = Paint.Align.RIGHT
        }

        lines.forEachIndexed { lineIdx, rowItems ->
            val rowTop = top + 68f + lineIdx * 50f
            rowItems.forEachIndexed { cIdx, item ->
                val cx = left + 24f + cIdx * (cellWidth + cellGap)
                val chipRect = RectF(cx, rowTop, cx + cellWidth, rowTop + 40f)
                val chipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (item.kind == RiderKind.COACH) COLOR_PILL_COACH_BG else COLOR_PILL_PLAYER_BG
                }
                canvas.drawRoundRect(chipRect, 10f, 10f, chipBg)

                val tagW = if (item.tag.isNotBlank()) tagPaint.measureText(item.tag) + 12f else 0f
                canvas.drawText(
                    ellipsize(item.name, namePaint, cellWidth - 24f - tagW),
                    cx + 12f,
                    rowTop + 27f,
                    namePaint
                )
                if (item.tag.isNotBlank()) {
                    canvas.drawText(item.tag, cx + cellWidth - 12f, rowTop + 26f, tagPaint)
                }
            }
        }
    }

    private fun drawPill(
        canvas: Canvas,
        x: Float,
        top: Float,
        text: String,
        bgColor: Int,
        textColor: Int,
        textSize: Float,
        padH: Float,
        height: Float
    ): Float {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val w = textPaint.measureText(text) + padH * 2f
        val rect = RectF(x, top, x + w, top + height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(rect, height / 2f, height / 2f, bgPaint)
        val fm = textPaint.fontMetrics
        val baseline = top + height / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, x + padH, baseline, textPaint)
        return x + w
    }

    private fun wrapLines(text: String, maxCharsPerLine: Int): List<String> {
        if (maxCharsPerLine <= 0) return emptyList()
        val result = mutableListOf<String>()
        text.lines().forEach { rawLine ->
            var remaining = rawLine.trim()
            while (remaining.length > maxCharsPerLine) {
                var cut = maxCharsPerLine
                if (cut > 1 && Character.isHighSurrogate(remaining[cut - 1])) {
                    cut--
                }
                result.add(remaining.substring(0, cut))
                remaining = remaining.substring(cut)
            }
            if (remaining.isNotEmpty()) result.add(remaining)
        }
        return result.take(3)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        if (end > 1 && Character.isHighSurrogate(text[end - 1])) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    fun shareBitmap(context: Context, bitmap: Bitmap, title: String): Boolean {
        val fileName = ShareFormatUtils.buildExportFileName(
            prefix = ShareFormatUtils.sanitizeFileName(title, fallback = "dispatch", maxLength = 32),
            timestamp = System.currentTimeMillis().toString(),
            extension = "png"
        )
        return ShareFileHelper.shareBitmap(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = "配車表画像を共有",
            cacheSubDir = "shared_dispatch"
        )
    }
}
