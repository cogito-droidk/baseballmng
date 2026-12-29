package com.example.baseballscoresheet.ui.setup

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 期待得点シミュレーション v2 の結果共有 PNG 画像レンダラー。
 * 深い緑ヘッダー・条件サマリ・得点確率分布・積み上げバー・打順一覧・ブランドフッターを描画する。
 */
object LineupExpectedRunsImageExporter {
    private const val COLOR_HEADER_BG = 0xFF1B5E20.toInt()
    private const val COLOR_PAGE_BG = 0xFFF4F6F4.toInt()
    private const val COLOR_BORDER = 0xFFD1D5DB.toInt()
    private const val COLOR_TEXT_PRIMARY = 0xFF111827.toInt()
    private const val COLOR_TEXT_MUTED = 0xFF4B5563.toInt()
    private const val COLOR_ZERO = 0xFF9CA3AF.toInt()
    private const val COLOR_ONE_TWO = 0xFF60A5FA.toInt()
    private const val COLOR_THREE_FIVE = 0xFF2E7D32.toInt()
    private const val COLOR_SIX_PLUS = 0xFFF59E0B.toInt()

    fun renderBitmap(
        ruleLabel: String,
        innings: Int,
        rules: SimulationRules,
        profiles: List<BatterRunProfile>,
        result: ExpectedRunsResult,
        baseline: ExpectedRunsResult? = null,
        lockedSlotIndices: Set<Int> = emptySet(),
        exportDateText: String = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date())
    ): Bitmap? {
        val width = 1080
        val headerH = 148
        val footerH = 88
        val orderRowsH = (profiles.size.coerceAtLeast(1)) * 54
        val height = (headerH + 420 + orderRowsH + footerH).coerceAtLeast(980)

        val bitmap = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, height) ?: return null
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_PAGE_BG)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_HEADER_BG }
        canvas.drawRect(0f, 0f, width.toFloat(), headerH.toFloat(), headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8F5E9.toInt()
            textSize = 24f
        }
        val changeText = buildList {
            rules.runsPerInningLimit?.let { add("${it}点交代") }
            if (rules.batterAroundChangeEnabled) add("打者一巡交代")
        }.ifEmpty { listOf("交代上限なし") }.joinToString("・")
        val subtitle = "$ruleLabel ｜ ${innings}回想定 ｜ $changeText ｜ ${result.simulations}試合試算"
        canvas.drawText("期待得点シミュレーション結果", 48f, 66f, titlePaint)
        canvas.drawText(ellipsize(subtitle, subPaint, width - 96f), 48f, 112f, subPaint)

        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_PRIMARY
            textSize = 24f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_PRIMARY
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = 20f
        }

        // サマリカード
        val cardTop = (headerH + 28).toFloat()
        val cardBottom = (height - footerH - 20).toFloat()
        canvas.drawRoundRect(36f, cardTop, width - 36f, cardBottom, 20f, 20f, cardBg)
        canvas.drawRoundRect(36f, cardTop, width - 36f, cardBottom, 20f, 20f, borderPaint)

        val avgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_BG
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var y = cardTop + 48f
        canvas.drawText("期待得点（平均）", 68f, y, mutedPaint)
        y += 74f
        canvas.drawText("${LineupExpectedRunsSimulator.formatRuns(result.averageRuns)} 点 / 試合", 68f, y, avgPaint)
        if (baseline != null && baseline.matchesCondition(innings, rules)) {
            val diff = result.averageRuns - baseline.averageRuns
            val diffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (diff >= -0.005) COLOR_HEADER_BG else 0xFFC62828.toInt()
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val diffText = "基準案A比: ${LineupExpectedRunsSimulator.formatDiff(diff)}"
            val diffW = diffPaint.measureText(diffText)
            canvas.drawText(diffText, (width - 68f) - diffW, y - 10f, diffPaint)
        }

        // 確率 KPI
        y += 46f
        val kpis = listOf(
            "1点以上" to LineupExpectedRunsSimulator.formatPercent(result.onePlusRate),
            "3点以上" to LineupExpectedRunsSimulator.formatPercent(result.threePlusRate),
            "6点以上" to LineupExpectedRunsSimulator.formatPercent(result.sixPlusRate)
        )
        kpis.forEachIndexed { idx, (label, value) ->
            val x = 68f + idx * 320f
            canvas.drawText("$label: $value", x, y, boldPaint)
        }

        // 積み上げバー
        y += 30f
        val barLeft = 68f
        val barRight = width - 68f
        val barW = barRight - barLeft
        val barTop = y
        val barH = 38f
        val dist = result.distribution
        val segments = listOf(
            dist.zero to COLOR_ZERO,
            dist.oneToTwo to COLOR_ONE_TWO,
            dist.threeToFive to COLOR_THREE_FIVE,
            dist.sixPlus to COLOR_SIX_PLUS
        )
        var cursorX = barLeft
        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        segments.forEach { (ratio, color) ->
            val safeRatio = if (ratio.isFinite()) ratio.coerceIn(0.0, 1.0) else 0.0
            val w = (barW * safeRatio.toFloat()).coerceAtLeast(0f)
            if (w > 0f && cursorX < barRight) {
                val segRight = (cursorX + w).coerceAtMost(barRight)
                segPaint.color = color
                canvas.drawRect(cursorX, barTop, segRight, barTop + barH, segPaint)
                cursorX = segRight
            }
        }
        canvas.drawRect(barLeft, barTop, barRight, barTop + barH, borderPaint)

        y += barH + 34f
        val legend = "0点 ${LineupExpectedRunsSimulator.formatPercent(dist.zero)}   " +
            "1-2点 ${LineupExpectedRunsSimulator.formatPercent(dist.oneToTwo)}   " +
            "3-5点 ${LineupExpectedRunsSimulator.formatPercent(dist.threeToFive)}   " +
            "6点+ ${LineupExpectedRunsSimulator.formatPercent(dist.sixPlus)}"
        canvas.drawText(legend, barLeft, y, mutedPaint)

        // 打順一覧
        y += 50f
        canvas.drawText("打順（[固定]=固定枠）", barLeft, y, boldPaint)
        y += 14f
        canvas.drawLine(barLeft, y, barRight, y, borderPaint)
        y += 34f
        profiles.forEachIndexed { idx, p ->
            val lockMark = if (idx in lockedSlotIndices) " [固定]" else ""
            val contrib = result.slotContributions.getOrNull(idx)
                ?.let { "${LineupExpectedRunsSimulator.formatRuns(it)}点" }
                ?: "-"
            val nameMaxW = 640f - barLeft - 24f
            val nameText = ellipsize("${idx + 1}番  ${p.playerName}$lockMark", bodyPaint, nameMaxW)
            canvas.drawText(nameText, barLeft, y, bodyPaint)
            canvas.drawText(
                "出塁率 ${LineupExpectedRunsSimulator.formatPercent(p.obpEstimate)}   貢献 $contrib",
                640f,
                y,
                mutedPaint
            )
            y += 48f
        }

        // フッター
        val footerLineY = (height - footerH).toFloat()
        canvas.drawLine(36f, footerLineY, width - 36f, footerLineY, borderPaint)
        canvas.drawText("ベボマネ（少年野球スコア管理）", 48f, footerLineY + 50f, mutedPaint)
        val dateText = "出力日: $exportDateText"
        val dateW = mutedPaint.measureText(dateText)
        canvas.drawText(dateText, width - 48f - dateW, footerLineY + 50f, mutedPaint)

        return bitmap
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
}
