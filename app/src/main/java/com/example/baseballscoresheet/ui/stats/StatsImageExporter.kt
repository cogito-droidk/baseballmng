package com.example.baseballscoresheet.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CustomMetricEvaluator
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.StatsExporter
import com.example.baseballscoresheet.data.StatsFormatter
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFormatUtils

enum class StatsImageKind(val label: String, val fileSuffix: String) {
    TEAM_SUMMARY("チーム成績サマリー画像", "team_summary"),
    BATTING_TABLE("個人打撃成績表 画像", "batting_table"),
    PITCHING_TABLE("個人投球成績表 画像", "pitching_table")
}

/**
 * 成績スナップショットを PNG 画像として描画・共有するエクスポーター。
 * 期間フィルタ結果・カスタム指標・個人情報マスク（匿名化）に対応。
 */
object StatsImageExporter {

    private const val COLOR_BG = 0xFFFFFFFF.toInt()
    private const val COLOR_HEADER_BG = 0xFF1B5E20.toInt()
    private const val COLOR_SURFACE = 0xFFF5F7F5.toInt()
    private const val COLOR_BORDER = 0xFFDADFD9.toInt()
    private const val COLOR_TEXT = 0xFF1A1C1A.toInt()
    private const val COLOR_TEXT_SUB = 0xFF5A615A.toInt()
    private const val COLOR_ROW_ALT = 0xFFF8FAF8.toInt()

    fun renderBitmap(
        kind: StatsImageKind,
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean,
        customMetrics: List<CustomStatsMetric>,
        qualifiedBatters: List<BatterStats> = snapshot.batters,
        qualifiedPitchers: List<PitcherStats> = snapshot.pitchers
    ): Bitmap? {
        return when (kind) {
            StatsImageKind.TEAM_SUMMARY -> renderTeamSummaryBitmap(
                snapshot = snapshot,
                periodLabel = periodLabel,
                anonymizeNames = anonymizeNames,
                qualifiedBatters = qualifiedBatters
            )
            StatsImageKind.BATTING_TABLE -> renderBattingTableBitmap(
                snapshot = snapshot,
                periodLabel = periodLabel,
                anonymizeNames = anonymizeNames,
                customMetrics = customMetrics,
                batters = qualifiedBatters
            )
            StatsImageKind.PITCHING_TABLE -> renderPitchingTableBitmap(
                snapshot = snapshot,
                periodLabel = periodLabel,
                anonymizeNames = anonymizeNames,
                customMetrics = customMetrics,
                pitchers = qualifiedPitchers
            )
        }
    }

    fun shareBitmap(
        context: Context,
        kind: StatsImageKind,
        bitmap: Bitmap
    ): Boolean {
        val fileName = ShareFormatUtils.buildExportFileName(
            prefix = "stats_${kind.fileSuffix}",
            timestamp = System.currentTimeMillis().toString(),
            extension = "png"
        )
        return ShareFileHelper.shareBitmap(
            context = context,
            bitmap = bitmap,
            fileName = fileName,
            chooserTitle = kind.label,
            cacheSubDir = "shared_stats"
        )
    }

    fun shareImage(
        context: Context,
        kind: StatsImageKind,
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean,
        customMetrics: List<CustomStatsMetric>,
        qualifiedBatters: List<BatterStats> = snapshot.batters,
        qualifiedPitchers: List<PitcherStats> = snapshot.pitchers
    ): Boolean {
        val bitmap = renderBitmap(kind, snapshot, periodLabel, anonymizeNames, customMetrics, qualifiedBatters, qualifiedPitchers)
            ?: return false
        return try {
            shareBitmap(context, kind, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderTeamSummaryBitmap(
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean,
        qualifiedBatters: List<BatterStats> = snapshot.batters
    ): Bitmap? {
        val width = 1080
        val topBatters = qualifiedBatters.filter { it.ab > 0 }.sortedByDescending { it.avg ?: -1.0 }.take(5)
        val height = 1020 + if (topBatters.isNotEmpty()) (80 + topBatters.size * 52) else 0
        val bmp = com.example.baseballscoresheet.ui.components.safeCreateBitmap(width, height) ?: return null
        val canvas = Canvas(bmp)
        canvas.drawColor(COLOR_BG)

        val teamLabel = if (anonymizeNames) "自チーム" else (snapshot.myTeam?.name ?: "自チーム")
        val sub = buildString {
            append("対象期間: $periodLabel")
            if (anonymizeNames) append(" ・ 個人情報非表示")
        }
        var y = drawHeader(canvas, width, "$teamLabel チーム成績", sub)
        y += 32f

        val rec = snapshot.record
        val bat = snapshot.teamBatting
        val pit = snapshot.teamPitching

        // チーム戦績カード
        y = drawSectionCard(
            canvas, width, y, "チーム戦績",
            listOf(
                "勝敗" to "${rec.wins}勝 ${rec.losses}敗 ${rec.draws}分（${rec.games}試合）",
                "勝率" to StatsFormatter.rate3(rec.winPct),
                "得点 / 失点" to "${rec.runsScored} / ${rec.runsAllowed}（差 ${if (rec.runDiff > 0) "+" else ""}${rec.runDiff}）"
            )
        )
        y += 24f

        // チーム打撃カード
        y = drawSectionCard(
            canvas, width, y, "チーム打撃（${snapshot.batters.size}名）",
            listOf(
                "打率 / 出塁率 / 長打率" to "${StatsFormatter.rate3(bat.avg)} / ${StatsFormatter.rate3(bat.obp)} / ${StatsFormatter.rate3(bat.slg)}",
                "OPS / 三振率 / BB/K" to "${StatsFormatter.rate3(bat.ops)} / ${StatsFormatter.rate3(bat.kRate)} / ${StatsFormatter.decimal2(bat.bbPerK)}",
                "安打 / 本塁打 / 盗塁" to "${bat.hits}（本${bat.homeRuns}） / 盗塁 ${bat.stolenBases}",
                "四死球 / 三振 / 得点" to "${bat.bbAndHbp} / ${bat.strikeouts} / ${bat.runs}"
            )
        )
        y += 24f

        // チーム投球カード
        val eraBasisShort = if (pit.eraRunBasis == EraRunBasis.EARNED_RUNS) "自責" else "失点"
        y = drawSectionCard(
            canvas, width, y, "チーム投球（${snapshot.pitchers.size}名・${pit.baseInnings}回換算・$eraBasisShort）",
            buildTeamPitchingSummaryRows(pit)
        )

        if (topBatters.isNotEmpty()) {
            y += 24f
            val rows = topBatters.mapIndexed { idx, b ->
                val idxInSnapshot = snapshot.batters.indexOfFirst { it.playerId == b.playerId }
                val fallbackIdx = if (idxInSnapshot >= 0) idxInSnapshot else idx
                val name = StatsExporter.resolvePlayerLabel(b.playerName, b.uniformNumber, fallbackIdx, anonymizeNames)
                "${idx + 1}. $name" to "打率 ${StatsFormatter.rate3(b.avg)}（${b.hits}/${b.ab}・OPS ${StatsFormatter.rate3(b.ops)}）"
            }
            drawSectionCard(canvas, width, y, "打率トップ5", rows)
        }
        return bmp
    }

    private fun renderBattingTableBitmap(
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean,
        customMetrics: List<CustomStatsMetric>,
        batters: List<BatterStats> = snapshot.batters
    ): Bitmap {
        val customCols = customMetrics.filter { it.target == CustomMetricTarget.BATTER }
        val headers = mutableListOf("選手", "打席", "打数", "安打", "打率", "出塁", "OPS", "四死", "三振", "得点", "打点", "盗塁")
        customCols.forEach { headers.add(it.name.take(6)) }

        val rows = batters.mapIndexed { idx, b ->
            val name = if (anonymizeNames) {
                val idxInSnapshot = snapshot.batters.indexOfFirst { it.playerId == b.playerId }
                val fallbackIdx = if (idxInSnapshot >= 0) idxInSnapshot else idx
                StatsExporter.resolvePlayerLabel(b.playerName, b.uniformNumber, fallbackIdx, true)
            } else {
                val badge = if (b.uniformNumber >= 0) "#${b.uniformNumber} " else ""
                "$badge${b.playerName}"
            }
            val vals = mutableListOf(
                name,
                b.pa.toString(),
                b.ab.toString(),
                b.hits.toString(),
                StatsFormatter.rate3(b.avg),
                StatsFormatter.rate3(b.obp),
                StatsFormatter.rate3(b.ops),
                b.bbAndHbp.toString(),
                b.strikeouts.toString(),
                b.runs.toString(),
                b.rbi.toString(),
                b.stolenBases.toString()
            )
            customCols.forEach { m ->
                vals.add(CustomMetricEvaluator.formatValue(CustomMetricEvaluator.evaluateBatter(m.formula, b), m.format))
            }
            vals
        }

        val teamLabel = if (anonymizeNames) "自チーム" else (snapshot.myTeam?.name ?: "自チーム")
        val sub = "対象期間: $periodLabel" + if (anonymizeNames) " ・ 個人情報非表示" else ""
        return renderTableBitmap("$teamLabel 個人打撃成績", sub, headers, rows)
    }

    internal fun buildTeamPitchingSummaryRows(pit: PitcherStats): List<Pair<String, String>> {
        val runsRow = if (pit.eraRunBasis == EraRunBasis.EARNED_RUNS) {
            "被安打 / 自責点 / 与四死球" to "${pit.hitsAllowed} / 自責 ${pit.earnedRuns}（失点 ${pit.runsAllowed}） / ${pit.bbAndHbp}"
        } else {
            "被安打 / 失点 / 与四死球" to "${pit.hitsAllowed} / ${pit.runsAllowed} / ${pit.bbAndHbp}"
        }
        return listOf(
            "防御率 / WHIP" to "${StatsFormatter.decimal2(pit.era)} / ${StatsFormatter.decimal2(pit.whip)}",
            "投球回 / 奪三振 / K/BB" to "${pit.inningsDisplay} / ${pit.strikeouts} / ${StatsFormatter.decimal2(pit.kPerBb)}",
            runsRow
        )
    }

    internal fun buildPitchingTableData(
        snapshot: TeamStatsSnapshot,
        anonymizeNames: Boolean,
        customMetrics: List<CustomStatsMetric>,
        pitchers: List<PitcherStats> = snapshot.pitchers
    ): Pair<List<String>, List<List<String>>> {
        val customCols = customMetrics.filter { it.target == CustomMetricTarget.PITCHER }
        val isEarnedBasis = snapshot.teamPitching.eraRunBasis == EraRunBasis.EARNED_RUNS
        val runsHeader = if (isEarnedBasis) "自責" else "失点"
        val headers = mutableListOf("選手", "登板", "回", "球数", "防御率", "WHIP", "被安", runsHeader, "奪三", "四死", "K/BB")
        customCols.forEach { headers.add(it.name.take(6)) }

        val rows = pitchers.mapIndexed { idx, p ->
            val name = if (anonymizeNames) {
                val idxInSnapshot = snapshot.pitchers.indexOfFirst { it.playerId == p.playerId }
                val fallbackIdx = if (idxInSnapshot >= 0) idxInSnapshot else idx
                StatsExporter.resolvePlayerLabel(p.playerName, p.uniformNumber, fallbackIdx, true)
            } else {
                val badge = if (p.uniformNumber >= 0) "#${p.uniformNumber} " else ""
                "$badge${p.playerName}"
            }
            val runsValue = if (isEarnedBasis) p.earnedRuns.toString() else p.runsAllowed.toString()
            val vals = mutableListOf(
                name,
                p.games.toString(),
                p.inningsDisplay,
                p.pitchCount.toString(),
                StatsFormatter.decimal2(p.era),
                StatsFormatter.decimal2(p.whip),
                p.hitsAllowed.toString(),
                runsValue,
                p.strikeouts.toString(),
                p.bbAndHbp.toString(),
                StatsFormatter.decimal2(p.kPerBb)
            )
            customCols.forEach { m ->
                vals.add(CustomMetricEvaluator.formatValue(CustomMetricEvaluator.evaluatePitcher(m.formula, p), m.format))
            }
            vals
        }
        return headers to rows
    }

    private fun renderPitchingTableBitmap(
        snapshot: TeamStatsSnapshot,
        periodLabel: String,
        anonymizeNames: Boolean,
        customMetrics: List<CustomStatsMetric>,
        pitchers: List<PitcherStats> = snapshot.pitchers
    ): Bitmap {
        val (headers, rows) = buildPitchingTableData(snapshot, anonymizeNames, customMetrics, pitchers)

        val teamLabel = if (anonymizeNames) "自チーム" else (snapshot.myTeam?.name ?: "自チーム")
        val eraBasisShort = if (snapshot.teamPitching.eraRunBasis == EraRunBasis.EARNED_RUNS) "自責" else "失点"
        val sub = "対象期間: $periodLabel（${snapshot.teamPitching.baseInnings}回換算・$eraBasisShort）" +
            if (anonymizeNames) " ・ 個人情報非表示" else ""
        return renderTableBitmap("$teamLabel 個人投球成績", sub, headers, rows)
    }

    private const val MAX_BITMAP_DIM = 8192
    private const val MAX_BITMAP_PIXELS = 8_000_000L // ARGB_8888 で約 32MB 上限

    internal fun computeSafeBitmapScale(rawWidth: Int, rawHeight: Int): Float {
        if (rawWidth <= 0 || rawHeight <= 0) return 1f
        val dimScale = minOf(
            MAX_BITMAP_DIM.toFloat() / rawWidth.toFloat(),
            MAX_BITMAP_DIM.toFloat() / rawHeight.toFloat(),
            1f
        )
        val totalPixels = rawWidth.toLong() * rawHeight.toLong()
        val pixelScale = if (totalPixels > MAX_BITMAP_PIXELS) {
            kotlin.math.sqrt(MAX_BITMAP_PIXELS.toDouble() / totalPixels.toDouble()).toFloat()
        } else {
            1f
        }
        return minOf(dimScale, pixelScale).coerceIn(0.01f, 1f)
    }

    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        paint: Paint
    ) {
        if (text.isEmpty() || maxWidth <= 0f) return
        val origSize = paint.textSize
        val measured = paint.measureText(text)
        if (measured > maxWidth) {
            val minSize = origSize * 0.62f
            val scaledSize = (origSize * (maxWidth / measured)).coerceAtLeast(minSize)
            paint.textSize = scaledSize
        }
        val finalText = if (paint.measureText(text) > maxWidth) {
            var end = text.length
            while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
                end--
            }
            text.substring(0, maxOf(1, end)) + "…"
        } else {
            text
        }
        canvas.drawText(finalText, x, y, paint)
        paint.textSize = origSize
    }

    private fun renderTableBitmap(
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ): Bitmap {
        val nameColW = 220f
        val dataColW = 96f
        val pad = 36f
        val logicalWidth = (pad * 2 + nameColW + (headers.size - 1) * dataColW).toInt().coerceAtLeast(1080)
        val headerH = 140f
        val tableHeaderH = 54f
        val rowH = 50f
        val logicalHeight = (headerH + 32f + tableHeaderH + rows.size.coerceAtLeast(1) * rowH + 48f).toInt()
        val scale = computeSafeBitmapScale(logicalWidth, logicalHeight)
        val bmpWidth = (logicalWidth * scale).toInt().coerceAtLeast(1)
        val bmpHeight = (logicalHeight * scale).toInt().coerceAtLeast(1)

        val bmp = try {
            Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            val fallbackScale = (scale * 0.5f).coerceAtLeast(0.15f)
            runCatching {
                Bitmap.createBitmap(
                    (logicalWidth * fallbackScale).toInt().coerceAtLeast(1),
                    (logicalHeight * fallbackScale).toInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
            }.getOrNull() ?: throw OutOfMemoryError("成績表画像のメモリ確保に失敗しました")
        }
        val canvas = Canvas(bmp)
        canvas.save()
        canvas.scale(bmp.width.toFloat() / logicalWidth.toFloat(), bmp.height.toFloat() / logicalHeight.toFloat())
        canvas.drawColor(COLOR_BG)

        var y = drawHeader(canvas, logicalWidth, title, subtitle)
        y += 24f

        val bgPaint = Paint().apply { color = COLOR_SURFACE }
        val altPaint = Paint().apply { color = COLOR_ROW_ALT }
        val linePaint = Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 2f
        }
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 25f
        }

        // テーブルヘッダー
        canvas.drawRect(pad, y, logicalWidth - pad, y + tableHeaderH, bgPaint)
        headers.forEachIndexed { colIdx, label ->
            val x = if (colIdx == 0) pad + 14f else pad + nameColW + (colIdx - 1) * dataColW + dataColW - 10f
            val maxW = if (colIdx == 0) nameColW - 24f else dataColW - 14f
            thPaint.textAlign = if (colIdx == 0) Paint.Align.LEFT else Paint.Align.RIGHT
            drawFittedText(canvas, label, x, y + 36f, maxW, thPaint)
        }
        y += tableHeaderH
        canvas.drawLine(pad, y, logicalWidth - pad, y, linePaint)

        if (rows.isEmpty()) {
            tdPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("対象データがありません", pad + 14f, y + 34f, tdPaint)
        } else {
            rows.forEachIndexed { rowIdx, row ->
                if (rowIdx % 2 == 1) {
                    canvas.drawRect(pad, y, logicalWidth - pad, y + rowH, altPaint)
                }
                row.forEachIndexed { colIdx, cell ->
                    val x = if (colIdx == 0) pad + 14f else pad + nameColW + (colIdx - 1) * dataColW + dataColW - 10f
                    val maxW = if (colIdx == 0) nameColW - 24f else dataColW - 14f
                    tdPaint.textAlign = if (colIdx == 0) Paint.Align.LEFT else Paint.Align.RIGHT
                    val display = if (colIdx == 0) ShareFormatUtils.truncateWithEllipsis(cell, 10) else cell
                    drawFittedText(canvas, display, x, y + 34f, maxW, tdPaint)
                }
                y += rowH
                canvas.drawLine(pad, y, logicalWidth - pad, y, linePaint)
            }
        }
        canvas.restore()
        return bmp
    }

    private fun drawHeader(canvas: Canvas, width: Int, title: String, subtitle: String): Float =
        drawExportHeader(canvas, width, title, subtitle)

    internal fun drawExportHeader(canvas: Canvas, width: Int, title: String, subtitle: String): Float {
        val headerH = 140f
        val bg = Paint().apply { color = COLOR_HEADER_BG }
        canvas.drawRect(0f, 0f, width.toFloat(), headerH, bg)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE0EDE0.toInt()
            textSize = 24f
        }
        drawFittedText(canvas, title, 40f, 68f, (width - 80f).coerceAtLeast(100f), titlePaint)
        drawFittedText(canvas, subtitle, 40f, 110f, (width - 80f).coerceAtLeast(100f), subPaint)
        return headerH
    }

    internal fun drawExportFooter(
        canvas: Canvas,
        width: Int,
        height: Int,
        summaryText: String? = null,
        exportDateText: String = java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US).format(java.util.Date())
    ) {
        val linePaint = Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 2f
        }
        val footerTop = height - 64f
        canvas.drawLine(40f, footerTop, width - 40f, footerTop, linePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 22f
            textAlign = Paint.Align.LEFT
        }
        if (!summaryText.isNullOrBlank()) {
            drawFittedText(canvas, summaryText, 40f, height - 24f, width * 0.62f, subPaint)
        }

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("出力日: $exportDateText ・ ベボマネ", width - 40f, height - 24f, brandPaint)
    }

    private fun drawSectionCard(
        canvas: Canvas,
        width: Int,
        startY: Float,
        sectionTitle: String,
        rows: List<Pair<String, String>>
    ): Float {
        val pad = 40f
        val innerPad = 24f
        val rowH = 46f
        val cardH = 56f + rows.size * rowH + innerPad
        val rect = RectF(pad, startY, width - pad, startY + cardH)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SURFACE }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, 16f, 16f, fillPaint)
        canvas.drawRoundRect(rect, 16f, 16f, strokePaint)

        val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_HEADER_BG
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SUB
            textSize = 24f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val maxContentW = width - (pad + innerPad) * 2f
        val rowHeights = rows.map { (k, v) ->
            if (keyPaint.measureText(k) + valPaint.measureText(v) + 24f > maxContentW) rowH * 1.55f else rowH
        }
        val totalCardH = 56f + rowHeights.sum() + innerPad
        val fittedRect = RectF(pad, startY, width - pad, startY + totalCardH)
        canvas.drawRoundRect(fittedRect, 16f, 16f, fillPaint)
        canvas.drawRoundRect(fittedRect, 16f, 16f, strokePaint)

        var y = startY + 42f
        canvas.drawText(sectionTitle, pad + innerPad, y, secPaint)
        y += 14f

        rows.forEachIndexed { idx, (k, v) ->
            val h = rowHeights[idx]
            if (h > rowH) {
                // 2段レイアウト（上段：項目／選手名フル幅、下段右寄せ：数値）
                val kp = Paint(keyPaint)
                while (kp.textSize > 16f && kp.measureText(k) > maxContentW) kp.textSize -= 1f
                canvas.drawText(k, pad + innerPad, y + rowH * 0.65f, kp)
                val vp = Paint(valPaint)
                while (vp.textSize > 16f && vp.measureText(v) > maxContentW) vp.textSize -= 1f
                canvas.drawText(v, width - pad - innerPad, y + h - 10f, vp)
            } else {
                canvas.drawText(k, pad + innerPad, y + h - 10f, keyPaint)
                canvas.drawText(v, width - pad - innerPad, y + h - 10f, valPaint)
            }
            y += h
        }
        return startY + totalCardH
    }
}
