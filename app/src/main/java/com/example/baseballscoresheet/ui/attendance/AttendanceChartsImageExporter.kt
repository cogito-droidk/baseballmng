package com.example.baseballscoresheet.ui.attendance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.baseballscoresheet.data.AttendanceStatsLogic
import com.example.baseballscoresheet.data.StatsExporter
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils

/**
 * 出欠グラフ（サマリー・出席推移・個人別出席率）を PNG 画像として描画・共有するエクスポーター。
 * 選手・指導者の切替、イベント別・月別粒度、個人情報マスク（背番号表記）に対応。
 */
object AttendanceChartsImageExporter {

    private const val IMAGE_WIDTH = 1080
    private const val HEADER_HEIGHT = 140f
    private const val PAD = 40f
    private const val INNER_PAD = 24f
    private const val MAX_TREND_BARS = 12

    private const val COLOR_BG = 0xFFFFFFFF.toInt()
    private const val COLOR_HEADER_BG = 0xFF1B5E20.toInt()
    private const val COLOR_SURFACE = 0xFFF5F7F5.toInt()
    private const val COLOR_BORDER = 0xFFDADFD9.toInt()
    private const val COLOR_TEXT = 0xFF1A1C1A.toInt()
    private const val COLOR_TEXT_SUB = 0xFF5A615A.toInt()
    private const val COLOR_PRESENT = 0xFF1B5E20.toInt()
    private const val COLOR_ABSENT = 0xFFC62828.toInt()
    private const val COLOR_UNDECIDED = 0xFFCFD8DC.toInt()

    internal fun resolveMemberDisplayName(
        stat: AttendanceStatsLogic.MemberAttendanceStat,
        uniformNumber: Int?,
        fallbackIndex: Int,
        forCoach: Boolean,
        anonymizeNames: Boolean
    ): String {
        return if (anonymizeNames) {
            if (!forCoach) {
                StatsExporter.resolvePlayerLabel(
                    playerName = stat.name,
                    uniformNumber = uniformNumber ?: -1,
                    fallbackIndex = fallbackIndex,
                    anonymizeNames = true
                )
            } else {
                if (uniformNumber != null && uniformNumber >= 0) "#$uniformNumber" else "指導者${fallbackIndex + 1}"
            }
        } else {
            stat.name
        }
    }

    internal fun selectTrendPointsForImage(
        points: List<AttendanceStatsLogic.AttendanceTrendPoint>,
        maxBars: Int = MAX_TREND_BARS
    ): List<AttendanceStatsLogic.AttendanceTrendPoint> {
        if (maxBars <= 0) return emptyList()
        return if (points.size <= maxBars) points else points.takeLast(maxBars)
    }

    internal fun computeImageHeight(
        trendCount: Int,
        memberCount: Int,
        includeMemberList: Boolean
    ): Int {
        val summaryCardH = 190
        val trendCardH = if (trendCount > 0) 360 else 150
        val memberCardH = if (includeMemberList) {
            88 + memberCount.coerceAtLeast(1) * 74 + 24
        } else {
            0
        }
        val gaps = if (includeMemberList) 128 else 96
        return (HEADER_HEIGHT.toInt() + summaryCardH + trendCardH + memberCardH + gaps).coerceAtLeast(640)
    }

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
        overview: AttendanceStatsLogic.AttendanceOverview,
        trendPoints: List<AttendanceStatsLogic.AttendanceTrendPoint>,
        memberStats: List<AttendanceStatsLogic.MemberAttendanceStat>,
        uniformNumberMap: Map<Long, Int>,
        forCoach: Boolean,
        granularityLabel: String,
        includeMemberList: Boolean,
        anonymizeNames: Boolean
    ): Bitmap {
        val displayPoints = selectTrendPointsForImage(trendPoints)
        val height = computeImageHeight(
            trendCount = displayPoints.size,
            memberCount = memberStats.size,
            includeMemberList = includeMemberList
        )
        val scale = computeSafeBitmapScale(IMAGE_WIDTH, height)
        val bmpW = (IMAGE_WIDTH * scale).toInt().coerceAtLeast(1)
        val bmpH = (height * scale).toInt().coerceAtLeast(1)
        val bmp = try {
            Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            val fb = (scale * 0.5f).coerceAtLeast(0.15f)
            runCatching {
                Bitmap.createBitmap((IMAGE_WIDTH * fb).toInt().coerceAtLeast(1), (height * fb).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            }.getOrNull() ?: throw OutOfMemoryError("出欠レポート画像のメモリ確保に失敗しました")
        }
        val canvas = Canvas(bmp)
        canvas.save()
        canvas.scale(bmp.width.toFloat() / IMAGE_WIDTH.toFloat(), bmp.height.toFloat() / height.toFloat())
        canvas.drawColor(COLOR_BG)

        val targetLabel = if (forCoach) "指導者" else "選手"
        val subtitle = buildString {
            append("対象イベント: ${overview.eventCount}件 ・ $granularityLabel")
            if (trendPoints.size > displayPoints.size) {
                append("（直近${displayPoints.size}件）")
            }
            if (anonymizeNames) append(" ・ 個人情報非表示")
        }
        var y = drawHeader(canvas, "$targetLabel 出欠レポート", subtitle)
        y += 28f

        y = drawOverviewCard(canvas, y, overview, forCoach)
        y += 24f

        y = drawTrendCard(canvas, y, displayPoints, granularityLabel)

        if (includeMemberList) {
            y += 24f
            drawMembersCard(
                canvas = canvas,
                startY = y,
                targetLabel = targetLabel,
                memberStats = memberStats,
                uniformNumberMap = uniformNumberMap,
                forCoach = forCoach,
                anonymizeNames = anonymizeNames
            )
        }

        canvas.restore()
        return bmp
    }

    fun buildFileName(forCoach: Boolean): String {
        val suffix = if (forCoach) "coaches" else "players"
        return ShareFormatUtils.buildExportFileName(
            prefix = "attendance_$suffix",
            timestamp = System.currentTimeMillis().toString(),
            extension = "png"
        )
    }

    fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        forCoach: Boolean
    ): Boolean {
        val targetLabel = if (forCoach) "指導者" else "選手"
        return ShareFileHelper.shareBitmap(
            context = context,
            bitmap = bitmap,
            fileName = buildFileName(forCoach),
            chooserTitle = "${targetLabel}の出欠グラフを共有",
            cacheSubDir = "shared_attendance"
        )
    }

    fun shareImage(
        context: Context,
        overview: AttendanceStatsLogic.AttendanceOverview,
        trendPoints: List<AttendanceStatsLogic.AttendanceTrendPoint>,
        memberStats: List<AttendanceStatsLogic.MemberAttendanceStat>,
        uniformNumberMap: Map<Long, Int>,
        forCoach: Boolean,
        granularityLabel: String,
        includeMemberList: Boolean,
        anonymizeNames: Boolean
    ): Boolean {
        val bitmap = renderBitmap(
            overview = overview,
            trendPoints = trendPoints,
            memberStats = memberStats,
            uniformNumberMap = uniformNumberMap,
            forCoach = forCoach,
            granularityLabel = granularityLabel,
            includeMemberList = includeMemberList,
            anonymizeNames = anonymizeNames
        )
        return try {
            shareBitmap(context = context, bitmap = bitmap, forCoach = forCoach)
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawHeader(canvas: Canvas, title: String, subtitle: String): Float {
        val bg = Paint().apply { color = COLOR_HEADER_BG }
        canvas.drawRect(0f, 0f, IMAGE_WIDTH.toFloat(), HEADER_HEIGHT, bg)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE0EDE0.toInt()
            textSize = 23f
        }
        canvas.drawText(title, PAD, 66f, titlePaint)
        canvas.drawText(subtitle, PAD, 108f, subPaint)
        return HEADER_HEIGHT
    }

    private fun drawCardContainer(canvas: Canvas, startY: Float, cardH: Float) {
        val rect = RectF(PAD, startY, IMAGE_WIDTH - PAD, startY + cardH)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SURFACE }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, 16f, 16f, fillPaint)
        canvas.drawRoundRect(rect, 16f, 16f, strokePaint)
    }

    private fun drawOverviewCard(
        canvas: Canvas,
        startY: Float,
        overview: AttendanceStatsLogic.AttendanceOverview,
        forCoach: Boolean
    ): Float {
        val cardH = 190f
        drawCardContainer(canvas, startY, cardH)

        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_BG
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("出席率サマリー（未定を除く）", PAD + INNER_PAD, startY + 42f, secPaint)

        val colW = (IMAGE_WIDTH - PAD * 2 - INNER_PAD * 2) / 3f
        val metrics = listOf(
            Triple("対象イベント", "${overview.eventCount}件", "合計回数"),
            Triple(
                "選手平均出席率",
                AttendanceStatsLogic.formatRatePercent(overview.playerAverageRate),
                "参加 ${overview.totalPlayerPresent} / 欠席 ${overview.totalPlayerAbsent}"
            ),
            Triple(
                "指導者平均出席率",
                AttendanceStatsLogic.formatRatePercent(overview.coachAverageRate),
                "未定を除く集計"
            )
        )

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 21f
            textAlign = Paint.Align.CENTER
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }

        metrics.forEachIndexed { idx, (label, value, sub) ->
            val cx = PAD + INNER_PAD + colW * idx + colW / 2f
            val isHighlighted = (idx == 1 && !forCoach) || (idx == 2 && forCoach)
            valPaint.color = if (isHighlighted) COLOR_PRESENT else COLOR_TEXT
            canvas.drawText(label, cx, startY + 86f, labelPaint)
            canvas.drawText(value, cx, startY + 134f, valPaint)
            canvas.drawText(sub, cx, startY + 166f, subPaint)
        }
        return startY + cardH
    }

    private fun drawTrendCard(
        canvas: Canvas,
        startY: Float,
        points: List<AttendanceStatsLogic.AttendanceTrendPoint>,
        granularityLabel: String
    ): Float {
        val cardH = if (points.isNotEmpty()) 360f else 150f
        drawCardContainer(canvas, startY, cardH)

        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_BG
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("出席推移（$granularityLabel）", PAD + INNER_PAD, startY + 42f, secPaint)

        // 凡例
        val legendItems = listOf(
            COLOR_PRESENT to "参加",
            COLOR_ABSENT to "欠席",
            COLOR_UNDECIDED to "未定"
        )
        val legTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 20f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        var lx = IMAGE_WIDTH - PAD - INNER_PAD - 240f
        val ly = startY + 35f
        legendItems.forEach { (col, text) ->
            dotPaint.color = col
            canvas.drawCircle(lx, ly - 6f, 7f, dotPaint)
            canvas.drawText(text, lx + 14f, ly, legTextPaint)
            lx += 82f
        }

        if (points.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 24f
            }
            canvas.drawText("表示できる推移データがありません", PAD + INNER_PAD, startY + 104f, emptyPaint)
            return startY + cardH
        }

        val maxTotal = points.maxOfOrNull { it.presentCount + it.absentCount + it.undecidedCount }
            ?.coerceAtLeast(1) ?: 1

        val chartLeft = PAD + INNER_PAD
        val chartRight = IMAGE_WIDTH - PAD - INNER_PAD
        val chartTop = startY + 92f
        val chartBottom = startY + 296f
        val chartH = chartBottom - chartTop
        val chartW = chartRight - chartLeft

        val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            strokeWidth = 2f
        }
        canvas.drawLine(chartLeft, chartBottom, chartRight, chartBottom, baselinePaint)

        val slotW = chartW / points.size.coerceAtLeast(1)
        val barW = (slotW * 0.56f).coerceIn(22f, 56f)

        val ratePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 19f
            textAlign = Paint.Align.CENTER
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        points.forEachIndexed { idx, pt ->
            val cx = chartLeft + slotW * idx + slotW / 2f
            val left = cx - barW / 2f
            val right = cx + barW / 2f

            val rateText = AttendanceStatsLogic.formatRatePercent(pt.rate)
            canvas.drawText(rateText, cx, chartTop - 12f, ratePaint)

            val total = pt.presentCount + pt.absentCount + pt.undecidedCount
            if (total > 0) {
                var curBottom = chartBottom
                val segments = listOf(
                    pt.presentCount to COLOR_PRESENT,
                    pt.absentCount to COLOR_ABSENT,
                    pt.undecidedCount to COLOR_UNDECIDED
                )
                segments.forEach { (count, col) ->
                    if (count > 0) {
                        val segH = (count.toFloat() / maxTotal) * chartH
                        val top = (curBottom - segH).coerceAtLeast(chartTop)
                        barPaint.color = col
                        canvas.drawRect(left, top, right, curBottom, barPaint)
                        curBottom = top
                    }
                }
            }

            val axisLabel = ShareFormatUtils.truncateWithEllipsis(pt.label, 7)
            canvas.drawText(axisLabel, cx, chartBottom + 32f, axisPaint)
        }

        return startY + cardH
    }

    private fun drawMembersCard(
        canvas: Canvas,
        startY: Float,
        targetLabel: String,
        memberStats: List<AttendanceStatsLogic.MemberAttendanceStat>,
        uniformNumberMap: Map<Long, Int>,
        forCoach: Boolean,
        anonymizeNames: Boolean
    ): Float {
        val rowH = 74f
        val cardH = 88f + memberStats.size.coerceAtLeast(1) * rowH + 24f
        drawCardContainer(canvas, startY, cardH)

        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_BG
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("${targetLabel}別 出席率（${memberStats.size}名）", PAD + INNER_PAD, startY + 42f, secPaint)

        var y = startY + 72f
        if (memberStats.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 24f
            }
            canvas.drawText("対象の${targetLabel}データがありません", PAD + INNER_PAD, y + 32f, emptyPaint)
            return startY + cardH
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            strokeWidth = 1.5f
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 19f
        }
        val ratePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRESENT
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val barLeft = PAD + INNER_PAD
        val barRight = IMAGE_WIDTH - PAD - INNER_PAD
        val barTotalW = barRight - barLeft

        memberStats.forEachIndexed { idx, stat ->
            if (idx > 0) {
                canvas.drawLine(barLeft, y, barRight, y, linePaint)
            }
            val displayName = resolveMemberDisplayName(
                stat = stat,
                uniformNumber = uniformNumberMap[stat.id],
                fallbackIndex = idx,
                forCoach = forCoach,
                anonymizeNames = anonymizeNames
            )
            val fittedNamePaint = Paint(namePaint).apply {
                val maxNameW = 280f
                val minSize = textSize * 0.65f
                while (textSize > minSize && measureText(displayName) > maxNameW) {
                    textSize -= 1f
                }
            }
            canvas.drawText(displayName, barLeft, y + 32f, fittedNamePaint)

            val detailText = buildString {
                if (!anonymizeNames && stat.subLabel.isNotBlank()) {
                    append("${stat.subLabel} ・ ")
                }
                append("参加${stat.presentCount} 欠席${stat.absentCount} 未定${stat.undecidedCount}")
            }
            val maxDetailW = (barRight - 108f) - (barLeft + 290f)
            val safeDetail = when {
                maxDetailW <= 0f -> ""
                subPaint.measureText(detailText) > maxDetailW -> {
                    var end = detailText.length
                    while (end > 1 && subPaint.measureText(detailText.substring(0, end) + "…") > maxDetailW) {
                        end--
                    }
                    if (end > 1 && Character.isHighSurrogate(detailText[end - 1])) {
                        end--
                    }
                    detailText.substring(0, maxOf(1, end)) + "…"
                }
                else -> detailText
            }
            canvas.drawText(safeDetail, barLeft + 290f, y + 32f, subPaint)

            canvas.drawText(AttendanceStatsLogic.formatRatePercent(stat.rate), barRight, y + 32f, ratePaint)

            // ミニ積み上げバー
            val barTop = y + 46f
            val barBottom = barTop + 10f
            val total = stat.presentCount + stat.absentCount + stat.undecidedCount
            if (total > 0) {
                var curX = barLeft
                val segments = listOf(
                    stat.presentCount to COLOR_PRESENT,
                    stat.absentCount to COLOR_ABSENT,
                    stat.undecidedCount to COLOR_UNDECIDED
                )
                segments.forEach { (count, col) ->
                    if (count > 0) {
                        val w = (count.toFloat() / total) * barTotalW
                        segPaint.color = col
                        canvas.drawRect(curX, barTop, curX + w, barBottom, segPaint)
                        curX += w
                    }
                }
            } else {
                segPaint.color = COLOR_UNDECIDED
                canvas.drawRect(barLeft, barTop, barRight, barBottom, segPaint)
            }

            y += rowH
        }

        return startY + cardH
    }
}
