package com.example.baseballscoresheet.ui.detail

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

/**
 * 早稲田式スコアシート描画用の共通 Canvas プリミティブ群（文字フィット・波線・弧・括弧等）。
 */
internal object ScoreSheetDrawPrimitives {

    private val SPECIAL_ARC_CHARS = setOf('⌒', '¯', 'ˇ')

    internal fun drawDeadEndEdge(
        canvas: Canvas,
        sx: Float,
        sy: Float,
        ex: Float,
        ey: Float,
        paint: Paint
    ) {
        val mx = sx + (ex - sx) * 0.58f
        val my = sy + (ey - sy) * 0.58f
        canvas.drawLine(sx, sy, mx, my, paint)
        val dx = ex - sx
        val dy = ey - sy
        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
        val nx = -dy / len * 2.5f
        val ny = dx / len * 2.5f
        canvas.drawLine(mx - nx, my - ny, mx + nx, my + ny, paint)
    }

    internal fun drawWavyLine(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        color: Int,
        amplitude: Float,
        wavelength: Float
    ) {
        val dx = endX - startX
        val dy = endY - startY
        val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist < 2f) return
        val ux = dx / dist
        val uy = dy / dist
        val nx = -uy
        val ny = ux
        val steps = maxOf(4, (dist / (wavelength / 2f)).toInt())
        val path = Path().apply { moveTo(startX, startY) }
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val bx = startX + dx * t
            val by = startY + dy * t
            val sign = if (i % 2 == 1) 1f else -1f
            val offset = if (i == steps) 0f else amplitude * sign
            path.lineTo(bx + nx * offset, by + ny * offset)
        }
        val paint = Paint().apply {
            isAntiAlias = true
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }
        canvas.drawPath(path, paint)
    }

    /**
     * スコアセル内の打撃記号を描画する。
     * フライ（⌒）・ライナー（¯）・ゴロ抜け（ˇ）が含まれる場合は文字として横に並べず、
     * 後続の守備番号等の真上に弧・横棒・下向き弧を描画する。
     */
    internal fun drawPlaySymbolText(
        canvas: Canvas,
        rawText: String,
        cx: Float,
        baselineY: Float,
        paint: Paint,
        droppedThirdStrikeSymbol: String = "振K"
    ): String {
        // 振り逃げ記号（設定記号 droppedThirdStrike と一致する先頭）は早稲田式の左右反転 K で描画
        if (droppedThirdStrikeSymbol.isNotEmpty() && rawText.startsWith(droppedThirdStrikeSymbol)) {
            val suffix = rawText.removePrefix(droppedThirdStrikeSymbol)
            val kWidth = paint.measureText("K")
            val suffixWidth = if (suffix.isNotEmpty()) paint.measureText(suffix) else 0f
            val totalW = kWidth + suffixWidth
            val leftX = cx - totalW / 2f
            val kCenterX = leftX + kWidth / 2f
            canvas.save()
            canvas.scale(-1f, 1f, kCenterX, baselineY)
            canvas.drawText("K", kCenterX, baselineY, paint)
            canvas.restore()
            if (suffix.isNotEmpty()) {
                canvas.drawText(suffix, leftX + kWidth + suffixWidth / 2f, baselineY, paint)
            }
            return "K$suffix"
        }

        val hasMarker = rawText.any { it == '⌒' || it == '¯' || it == 'ˇ' }
        if (!hasMarker) {
            canvas.drawText(rawText, cx, baselineY, paint)
            return rawText
        }

        // 複数軌道記号（例: "⌒6 ¯3" や "⌒7→¯8"）をすべて抽出して描画
        val displayBuf = StringBuilder()
        val spans = mutableListOf<Triple<Char, Int, Int>>() // (marker, startInDisplay, endInDisplay)
        var i = 0
        while (i < rawText.length) {
            val ch = rawText[i]
            if (ch == '⌒' || ch == '¯' || ch == 'ˇ') {
                val startIdx = displayBuf.length
                i++
                while (i < rawText.length && rawText[i] !in SPECIAL_ARC_CHARS) {
                    val segCh = rawText[i]
                    if (segCh == ' ' || segCh == '→') break
                    displayBuf.append(segCh)
                    i++
                }
                val endIdx = displayBuf.length
                if (endIdx > startIdx) {
                    spans.add(Triple(ch, startIdx, endIdx))
                }
            } else {
                displayBuf.append(ch)
                i++
            }
        }
        val displayText = displayBuf.toString()
        canvas.drawText(displayText, cx, baselineY, paint)

        val totalW = paint.measureText(displayText)
        val textLeft = cx - totalW / 2f
        val markPaint = Paint().apply {
            isAntiAlias = true
            color = paint.color
            style = Paint.Style.STROKE
            strokeWidth = maxOf(0.85f, paint.textSize * 0.14f)
            strokeCap = Paint.Cap.ROUND
        }
        for ((marker, startIdx, endIdx) in spans) {
            val prefixW = if (startIdx > 0) paint.measureText(displayText.substring(0, startIdx)) else 0f
            val targetW = paint.measureText(displayText.substring(startIdx, endIdx))
            val targetCenterX = textLeft + prefixW + targetW / 2f
            val halfSpan = maxOf(targetW * 0.58f, paint.textSize * 0.42f)
            when (marker) {
                '⌒' -> {
                    val arcBaseY = baselineY - paint.textSize * 0.86f
                    val arcCtrlY = arcBaseY - paint.textSize * 0.52f
                    val arcPath = Path().apply {
                        moveTo(targetCenterX - halfSpan, arcBaseY)
                        quadTo(targetCenterX, arcCtrlY, targetCenterX + halfSpan, arcBaseY)
                    }
                    canvas.drawPath(arcPath, markPaint)
                }
                '¯' -> {
                    val lineY = baselineY - paint.textSize * 1.02f
                    canvas.drawLine(targetCenterX - halfSpan, lineY, targetCenterX + halfSpan, lineY, markPaint)
                }
                'ˇ' -> {
                    val arcTopY = baselineY - paint.textSize * 1.16f
                    val arcCtrlY = arcTopY + paint.textSize * 0.48f
                    val arcPath = Path().apply {
                        moveTo(targetCenterX - halfSpan, arcTopY)
                        quadTo(targetCenterX, arcCtrlY, targetCenterX + halfSpan, arcTopY)
                    }
                    canvas.drawPath(arcPath, markPaint)
                }
            }
        }
        return displayText
    }

    /**
     * 小部屋内に収まるよう必要に応じてフォントサイズと横幅スケールを縮小して描画する（例: "(4)S→(5)"、打点丸数字 "④" 等）。
     * Unicode 丸数字（①〜⑳）はフォントグリフのままだと潰れて小さく見づらいため、
     * ベクター円＋太字数字でくっきり大きく描画する。
     */
    internal fun drawFittedCornerText(
        canvas: Canvas,
        text: String,
        cx: Float,
        baselineY: Float,
        maxWidth: Float,
        basePaint: Paint
    ) {
        val segments = ScoreSheetLayoutHelper.tokenizeCornerText(text)
        val hasCircled = segments.any { it is CornerTextSegment.CircledNumber }
        if (!hasCircled) {
            val measured = basePaint.measureText(text)
            if (measured <= maxWidth || maxWidth <= 0f) {
                canvas.drawText(text, cx, baselineY, basePaint)
                return
            }
            val originalSize = basePaint.textSize
            val originalScaleX = basePaint.textScaleX
            val fitted = ScoreSheetLayoutHelper.computeFittedTextScale(measured, maxWidth)
            basePaint.textSize = originalSize * fitted.fontScale
            basePaint.textScaleX = originalScaleX * fitted.scaleX
            canvas.drawText(text, cx, baselineY, basePaint)
            basePaint.textSize = originalSize
            basePaint.textScaleX = originalScaleX
            return
        }

        // 単独の丸数字（打点つき生還・タッチアップ進塁など）は一回り大きく中央描画する
        if (segments.size == 1) {
            val single = segments[0] as CornerTextSegment.CircledNumber
            val maxR = if (maxWidth > 0f) maxWidth * 0.44f else basePaint.textSize * 0.72f
            val radius = minOf(basePaint.textSize * 0.72f, maxR)
            val cy = baselineY - basePaint.textSize * 0.35f
            drawCircledNumberBadge(canvas, single.number, cx, cy, radius, basePaint)
            return
        }

        // 複合テキスト（例: "S→④"、"③→④" 等）は通常テキストと丸数字バッジを横並び描画する
        val originalSize = basePaint.textSize
        val originalScaleX = basePaint.textScaleX
        val originalAlign = basePaint.textAlign
        val baseRadius = originalSize * 0.66f
        val badgePad = 0.8f
        val rawTotalWidth = segments.sumOf { seg ->
            when (seg) {
                is CornerTextSegment.Plain -> basePaint.measureText(seg.text).toDouble()
                is CornerTextSegment.CircledNumber -> (baseRadius * 2f + badgePad).toDouble()
            }
        }.toFloat()

        val fitted = if (maxWidth > 0f && rawTotalWidth > maxWidth) {
            ScoreSheetLayoutHelper.computeFittedTextScale(rawTotalWidth, maxWidth)
        } else {
            FittedTextScale(fontScale = 1f, scaleX = 1f)
        }

        basePaint.textSize = originalSize * fitted.fontScale
        basePaint.textScaleX = originalScaleX * fitted.scaleX
        basePaint.textAlign = Paint.Align.LEFT

        val scaledRadius = baseRadius * fitted.fontScale * fitted.scaleX
        val scaledPad = badgePad * fitted.fontScale
        val scaledTotalWidth = segments.sumOf { seg ->
            when (seg) {
                is CornerTextSegment.Plain -> basePaint.measureText(seg.text).toDouble()
                is CornerTextSegment.CircledNumber -> (scaledRadius * 2f + scaledPad).toDouble()
            }
        }.toFloat()

        canvas.save()
        if (maxWidth > 0f) {
            canvas.clipRect(
                cx - maxWidth / 2f - 0.5f,
                baselineY - basePaint.textSize * 1.4f,
                cx + maxWidth / 2f + 0.5f,
                baselineY + basePaint.textSize * 0.4f
            )
        }
        var curX = cx - scaledTotalWidth / 2f
        val cy = baselineY - basePaint.textSize * 0.35f
        for (seg in segments) {
            when (seg) {
                is CornerTextSegment.Plain -> {
                    canvas.drawText(seg.text, curX, baselineY, basePaint)
                    curX += basePaint.measureText(seg.text)
                }
                is CornerTextSegment.CircledNumber -> {
                    val badgeCx = curX + scaledPad / 2f + scaledRadius
                    drawCircledNumberBadge(canvas, seg.number, badgeCx, cy, scaledRadius, basePaint)
                    curX += scaledRadius * 2f + scaledPad
                }
            }
        }
        canvas.restore()
        basePaint.textSize = originalSize
        basePaint.textScaleX = originalScaleX
        basePaint.textAlign = originalAlign
    }

    /**
     * 丸囲み打順番号をベクター円＋太字数字で描画する（Unicode 丸数字の潰れ・小サイズ対策）
     */
    internal fun drawCircledNumberBadge(
        canvas: Canvas,
        number: Int,
        cx: Float,
        cy: Float,
        radius: Float,
        basePaint: Paint
    ) {
        val circlePaint = Paint(basePaint).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(0.85f, radius * 0.19f)
        }
        canvas.drawCircle(cx, cy, radius, circlePaint)

        val isTwoDigits = number >= 10
        val numPaint = Paint(basePaint).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            textSize = if (isTwoDigits) radius * 1.18f else radius * 1.48f
            textScaleX = if (isTwoDigits) 0.85f else 1.0f
        }
        val fm = numPaint.fontMetrics
        val numBaselineY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(number.toString(), cx, numBaselineY, numPaint)
    }

    /**
     * 併殺（DP）・重盗（DS）の複数セルを右端で括る中括弧 } とラベルを描画する
     */
    internal fun drawCellGroupBrace(
        canvas: Canvas,
        braceX: Float,
        topY: Float,
        bottomY: Float,
        label: String,
        color: Int,
        isSingleRow: Boolean = false,
        cellTopY: Float = topY,
        rowH: Float = bottomY - topY,
        braceSlot: Int = 0
    ) {
        if (isSingleRow) {
            val compactPaint = Paint().apply {
                isAntiAlias = true
                this.color = color
                textSize = 4.0f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val labelX = braceX - 1.2f - braceSlot * 9.0f
            val labelY = cellTopY + 5.2f
            val tw = compactPaint.measureText(label)
            val bgPaint = Paint().apply {
                this.color = android.graphics.Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawRect(labelX - tw - 0.8f, labelY - 4.0f, labelX + 0.8f, labelY + 0.8f, bgPaint)
            canvas.drawText(label, labelX, labelY, compactPaint)
            return
        }
        val midY = (topY + bottomY) / 2f
        val bracePaint = Paint().apply {
            isAntiAlias = true
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val path = Path().apply {
            moveTo(braceX - 2.2f, topY)
            lineTo(braceX, topY + 2f)
            lineTo(braceX, midY - 2f)
            lineTo(braceX + 2.0f, midY)
            lineTo(braceX, midY + 2f)
            lineTo(braceX, bottomY - 2f)
            lineTo(braceX - 2.2f, bottomY)
        }
        canvas.drawPath(path, bracePaint)

        val labelPaint = Paint().apply {
            isAntiAlias = true
            this.color = color
            textSize = 4.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(label, braceX - 1.2f, midY + 1.6f, labelPaint)
    }

    /** 枠幅に収まるよう自動縮小して中央描画する（最小サイズ下限を超える場合のみ末尾省略） */
    internal fun drawFittedCenteredText(
        canvas: Canvas,
        text: String,
        left: Float,
        width: Float,
        baselineY: Float,
        maxWidth: Float,
        paint: Paint
    ) {
        withFittedPaint(text, maxWidth, paint) { fittedText ->
            drawCenteredText(canvas, fittedText, left, width, baselineY, paint)
        }
    }

    internal fun drawFittedLeftText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        maxWidth: Float,
        paint: Paint
    ) {
        withFittedPaint(text, maxWidth, paint) { fittedText ->
            canvas.drawText(fittedText, x, baselineY, paint)
        }
    }

    internal fun withFittedPaint(text: String, maxWidth: Float, paint: Paint, draw: (String) -> Unit) {
        val originalSize = paint.textSize
        val originalScaleX = paint.textScaleX
        val fitted = ScoreSheetLayoutHelper.computeFittedTextScale(paint.measureText(text), maxWidth)
        paint.textSize = originalSize * fitted.fontScale
        paint.textScaleX = originalScaleX * fitted.scaleX
        draw(truncateText(text, paint, maxWidth))
        paint.textSize = originalSize
        paint.textScaleX = originalScaleX
    }

    internal fun drawCenteredText(canvas: Canvas, text: String, left: Float, width: Float, baselineY: Float, paint: Paint) {
        val textW = paint.measureText(text)
        canvas.drawText(text, left + (width - textW) / 2f, baselineY, paint)
    }

    internal fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (text.isEmpty() || maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, maxOf(1, end)) + "…"
    }
}
