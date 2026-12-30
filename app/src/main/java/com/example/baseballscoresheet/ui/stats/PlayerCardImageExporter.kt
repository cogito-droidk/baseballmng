package com.example.baseballscoresheet.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.example.baseballscoresheet.data.AbilityGrade
import com.example.baseballscoresheet.data.BadgeTier
import com.example.baseballscoresheet.data.EvaluatedSpecialBadge
import com.example.baseballscoresheet.data.PlayerAbilityProfile
import com.example.baseballscoresheet.data.PlayerRadarParams
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 野球ゲーム風の選手能力カードを PNG 画像として描画・共有・保存するエクスポーター。
 */
object PlayerCardImageExporter {

    private const val COLOR_BG = 0xFFF5F7F5.toInt()
    private const val COLOR_CARD = 0xFFFFFFFF.toInt()
    private const val COLOR_HEADER_BG = 0xFF1B5E20.toInt()
    private const val COLOR_HEADER_ACCENT = 0xFFFBC02D.toInt()
    private const val COLOR_BORDER = 0xFFDADFD9.toInt()
    private const val COLOR_TEXT = 0xFF1A1C1A.toInt()
    private const val COLOR_TEXT_SUB = 0xFF5A615A.toInt()
    private const val COLOR_RADAR_FILL = 0x3D1B5E20
    private const val COLOR_RADAR_STROKE = 0xFF1B5E20.toInt()
    private const val COLOR_RADAR_GRID = 0xFFCBD5E1.toInt()

    fun renderPlayerCardBitmap(
        profile: PlayerAbilityProfile,
        teamName: String,
        periodLabel: String,
        conditionLabel: String? = null
    ): Bitmap? {
        val width = 1080
        val pad = 40f
        val badgesToShow = profile.unlockedBadges.take(24)
        val badgeRows = measureBadgeRows(badgesToShow, maxWidth = width - pad * 2f - 48f)
        val badgeSectionHeight = 110f + (badgeRows.size.coerceAtLeast(1) * 56f) + 32f
        val totalHeight = (240f + 560f + badgeSectionHeight + 110f).toInt().coerceAtLeast(1080)

        val bmp = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, totalHeight) ?: return null
        val canvas = Canvas(bmp)
        canvas.drawColor(COLOR_BG)

        var y = drawHeader(canvas, width, profile, teamName, periodLabel, conditionLabel)
        y += 28f
        y = drawRadarSection(canvas, width, pad, y, profile.radar)
        y += 24f
        y = drawBadgesSection(canvas, width, pad, y, profile, badgeRows, badgesToShow.size)
        drawFooter(canvas, width, y + 36f)

        return bmp
    }

    fun sharePlayerCardBitmap(
        context: Context,
        profile: PlayerAbilityProfile,
        bitmap: Bitmap
    ): Boolean {
        val fileName = ShareFormatUtils.buildExportFileName(
            prefix = "player_card",
            title = profile.player.name,
            timestamp = System.currentTimeMillis().toString(),
            extension = "png"
        )
        return ShareFileHelper.shareBitmap(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = "${profile.player.name} 選手能力カード",
            cacheSubDir = "shared_stats"
        )
    }

    suspend fun savePlayerCardToGallery(
        context: Context,
        profile: PlayerAbilityProfile,
        bitmap: Bitmap
    ): ShareFileHelper.GallerySaveOutcome {
        val fileName = ShareFormatUtils.buildExportFileName(
            prefix = "player_card",
            title = profile.player.name,
            timestamp = System.currentTimeMillis().toString(),
            extension = "png"
        )
        return ShareFileHelper.saveBitmapToGalleryOrShareFallback(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = "${profile.player.name} 選手能力カード"
        )
    }

    private fun drawHeader(
        canvas: Canvas,
        width: Int,
        profile: PlayerAbilityProfile,
        teamName: String,
        periodLabel: String,
        conditionLabel: String?
    ): Float {
        val headerHeight = 220f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_HEADER_BG }
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, bgPaint)

        // ゴールドの下線アクセント
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_HEADER_ACCENT }
        canvas.drawRect(0f, headerHeight - 8f, width.toFloat(), headerHeight, accentPaint)

        val player = profile.player
        val safeTeam = teamName.ifBlank { "自チーム" }
        val metaLine = buildString {
            append(safeTeam)
            append(" ・ ")
            append(periodLabel)
            if (!conditionLabel.isNullOrBlank()) {
                append(" ・ ")
                append(conditionLabel)
            }
        }

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFDCEFD8.toInt()
            textSize = 26f
        }
        canvas.drawText(ellipsizeText(metaLine, subPaint, width - 88f), 44f, 52f, subPaint)

        // 背番号バッジ
        val uniformBox = RectF(44f, 78f, 148f, 182f)
        val uniformBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_HEADER_ACCENT }
        canvas.drawRoundRect(uniformBox, 18f, 18f, uniformBg)

        val uniformText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1A1C1A.toInt()
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            player.uniformBadgeText("-"),
            uniformBox.centerX(),
            uniformBox.centerY() + 16f,
            uniformText
        )

        // 右側に OVR & 総合ランク
        val ovrBox = RectF(width - 220f, 74f, width - 44f, 186f)
        val maxTextWidth = (ovrBox.left - 24f) - 172f

        // 選手名と属性（右側の OVR ボックスと重ならないよう幅制限＋省略）
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(ellipsizeText(player.name, namePaint, maxTextWidth), 172f, 130f, namePaint)

        val attrParts = buildList {
            if (player.throwBat.isNotBlank()) add(player.throwBat)
            if (player.grade.isNotBlank()) add(player.grade)
        }.joinToString(" / ")

        val attrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8F5E9.toInt()
            textSize = 28f
        }
        canvas.drawText(ellipsizeText(attrParts, attrPaint, maxTextWidth), 172f, 174f, attrPaint)

        val ovrBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
        canvas.drawRoundRect(ovrBox, 18f, 18f, ovrBg)

        val ovrLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFDCEFD8.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("OVR ${profile.radar.overallScore}", ovrBox.centerX(), ovrBox.top + 38f, ovrLabelPaint)

        val gradePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gradeColorInt(profile.radar.overallGrade)
            textSize = 58f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(profile.radar.overallGrade.label, ovrBox.centerX(), ovrBox.bottom - 18f, gradePaint)

        return headerHeight
    }

    private fun drawRadarSection(
        canvas: Canvas,
        width: Int,
        pad: Float,
        topY: Float,
        radar: PlayerRadarParams
    ): Float {
        val cardHeight = 520f
        val cardRect = RectF(pad, topY, width - pad, topY + cardHeight)
        drawCardFrame(canvas, cardRect)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("6軸能力パラメータ", cardRect.left + 28f, cardRect.top + 50f, titlePaint)

        // 左側: 6角形レーダーチャート
        val cx = cardRect.left + 255f
        val cy = cardRect.top + 290f
        val radius = 155f
        val labels = radar.axisLabels
        val values = radar.axisValues
        val grades = radar.axisGrades

        fun pt(idx: Int, ratio: Float): Pair<Float, Float> {
            val angle = (-90.0 + idx * 60.0) * PI / 180.0
            return (cx + (radius * ratio * cos(angle)).toFloat()) to
                (cy + (radius * ratio * sin(angle)).toFloat())
        }

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_RADAR_GRID
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        for (lv in listOf(0.2f, 0.4f, 0.6f, 0.8f, 1.0f)) {
            val path = Path()
            for (i in 0 until 6) {
                val (px, py) = pt(i, lv)
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            canvas.drawPath(path, gridPaint)
        }
        for (i in 0 until 6) {
            val (px, py) = pt(i, 1.0f)
            canvas.drawLine(cx, cy, px, py, gridPaint)
        }

        val dataPath = Path()
        val dataPts = mutableListOf<Pair<Float, Float>>()
        for (i in 0 until 6) {
            val r = (values[i] / 99f).coerceIn(0.05f, 1.0f)
            val p = pt(i, r)
            dataPts.add(p)
            if (i == 0) dataPath.moveTo(p.first, p.second) else dataPath.lineTo(p.first, p.second)
        }
        dataPath.close()

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_RADAR_FILL
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_RADAR_STROKE
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        canvas.drawPath(dataPath, fillPaint)
        canvas.drawPath(dataPath, strokePaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_RADAR_STROKE }
        for ((px, py) in dataPts) {
            canvas.drawCircle(px, py, 7f, dotPaint)
        }

        val axisLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        for (i in 0 until 6) {
            val angle = (-90.0 + i * 60.0) * PI / 180.0
            val lx = cx + ((radius + 44f) * cos(angle)).toFloat()
            val ly = cy + ((radius + 44f) * sin(angle)).toFloat() + 8f
            canvas.drawText(labels[i], lx, ly, axisLabelPaint)
        }

        // 右側: 6軸のバーと数値・ランク
        val barLeft = cardRect.left + 520f
        val barRight = cardRect.right - 32f
        val barWidth = barRight - barLeft
        val rowStartY = cardRect.top + 100f
        val rowStep = 66f

        val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE2E8F0.toInt() }
        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        for (i in 0 until 6) {
            val ry = rowStartY + i * rowStep
            val gColor = gradeColorInt(grades[i])
            canvas.drawText(labels[i], barLeft, ry, keyPaint)
            valPaint.color = gColor
            canvas.drawText("${grades[i].label}  ${values[i]}", barRight, ry, valPaint)

            val trackRect = RectF(barLeft, ry + 12f, barRight, ry + 26f)
            canvas.drawRoundRect(trackRect, 7f, 7f, trackPaint)
            val filledRight = barLeft + (barWidth * (values[i] / 99f).coerceIn(0f, 1f))
            progressPaint.color = gColor
            canvas.drawRoundRect(RectF(barLeft, ry + 12f, filledRight, ry + 26f), 7f, 7f, progressPaint)
        }

        return cardRect.bottom
    }

    private fun drawBadgesSection(
        canvas: Canvas,
        width: Int,
        pad: Float,
        topY: Float,
        profile: PlayerAbilityProfile,
        badgeRows: List<List<EvaluatedSpecialBadge>>,
        shownCount: Int
    ): Float {
        val innerPad = 28f
        val rowCount = badgeRows.size.coerceAtLeast(1)
        val cardHeight = 100f + rowCount * 56f + 28f
        val cardRect = RectF(pad, topY, width - pad, topY + cardHeight)
        drawCardFrame(canvas, cardRect)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("獲得した特殊能力", cardRect.left + innerPad, cardRect.top + 50f, titlePaint)

        val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 26f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            "${profile.unlockedBadges.size}個",
            cardRect.right - innerPad,
            cardRect.top + 50f,
            countPaint
        )

        if (badgeRows.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 26f
            }
            canvas.drawText(
                "まだ獲得した特殊能力はありません。試合を重ねてバッジを集めよう！",
                cardRect.left + innerPad,
                cardRect.top + 110f,
                emptyPaint
            )
            return cardRect.bottom
        }

        val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val chipBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        var cy = cardRect.top + 82f
        for (row in badgeRows) {
            var cx = cardRect.left + innerPad
            for (badge in row) {
                val label = badge.definition.name
                val textW = chipTextPaint.measureText(label)
                val chipW = textW + 34f
                val chipH = 44f
                val rect = RectF(cx, cy, cx + chipW, cy + chipH)

                val (bgCol, fgCol, borderCol) = tierColorsInt(badge.definition.tier)
                chipBgPaint.color = bgCol
                chipBorderPaint.color = borderCol
                chipTextPaint.color = fgCol

                canvas.drawRoundRect(rect, 12f, 12f, chipBgPaint)
                canvas.drawRoundRect(rect, 12f, 12f, chipBorderPaint)
                canvas.drawText(label, cx + 17f, cy + 30f, chipTextPaint)

                cx += chipW + 12f
            }
            cy += 56f
        }

        val remaining = profile.unlockedBadges.size - shownCount
        if (remaining > 0) {
            val morePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SUB
                textSize = 22f
            }
            canvas.drawText("ほか +${remaining} 個の特殊能力を獲得", cardRect.left + innerPad, cardRect.bottom - 14f, morePaint)
        }

        return cardRect.bottom
    }

    private fun drawCardFrame(canvas: Canvas, rect: RectF) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CARD }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, 20f, 20f, fill)
        canvas.drawRoundRect(rect, 20f, 20f, border)
    }

    private fun drawFooter(canvas: Canvas, width: Int, y: Float) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("ベボマネ 選手能力カード", width / 2f, y, footerPaint)
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (text.isEmpty() || maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val ellipsisWidth = paint.measureText(ellipsis)
        if (ellipsisWidth >= maxWidth) return ellipsis
        var end = text.length
        while (end > 0 && paint.measureText(text, 0, end) + ellipsisWidth > maxWidth) {
            end--
        }
        return if (end > 0) text.substring(0, end) + ellipsis else ellipsis
    }

    private fun measureBadgeRows(
        badges: List<EvaluatedSpecialBadge>,
        maxWidth: Float
    ): List<List<EvaluatedSpecialBadge>> {
        if (badges.isEmpty()) return emptyList()
        val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rows = mutableListOf<MutableList<EvaluatedSpecialBadge>>()
        var currentRow = mutableListOf<EvaluatedSpecialBadge>()
        var currentX = 0f

        for (badge in badges) {
            val chipW = measurePaint.measureText(badge.definition.name) + 34f
            if (currentRow.isNotEmpty() && currentX + chipW > maxWidth) {
                rows.add(currentRow)
                currentRow = mutableListOf()
                currentX = 0f
            }
            currentRow.add(badge)
            currentX += chipW + 12f
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }
        return rows
    }

    private fun gradeColorInt(grade: AbilityGrade): Int = when (grade) {
        AbilityGrade.S -> 0xFFD97706.toInt()
        AbilityGrade.A -> 0xFFDC2626.toInt()
        AbilityGrade.B -> 0xFFEA580C.toInt()
        AbilityGrade.C -> 0xFF2563EB.toInt()
        AbilityGrade.D -> 0xFF16A34A.toInt()
        AbilityGrade.E -> 0xFF64748B.toInt()
    }

    private fun tierColorsInt(tier: BadgeTier): Triple<Int, Int, Int> = when (tier) {
        BadgeTier.GOLD -> Triple(0xFFFEF3C7.toInt(), 0xFF92400E.toInt(), 0xFFF59E0B.toInt())
        BadgeTier.SILVER -> Triple(0xFFE0F2FE.toInt(), 0xFF075985.toInt(), 0xFF38BDF8.toInt())
        BadgeTier.BRONZE -> Triple(0xFFF3E8FF.toInt(), 0xFF6B21A8.toInt(), 0xFFC084FC.toInt())
    }
}
