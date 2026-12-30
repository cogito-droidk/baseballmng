package com.example.baseballscoresheet.ui.detail

internal data class FittedTextScale(
    val fontScale: Float,
    val scaleX: Float
)

internal data class FirstBaseRoomLayout(
    val cx: Float,
    val maxWidth: Float,
    val baselineY: Float
)

internal data class InfieldHitArchLayout(
    val ctrlX: Float,
    val ctrlY: Float,
    val apexX: Float,
    val apexY: Float,
    val textCenterX: Float,
    val textCenterY: Float,
    val maxTextWidth: Float,
    val maxTextSize: Float
)

internal sealed class CornerTextSegment {
    data class Plain(val text: String) : CornerTextSegment()
    data class CircledNumber(val number: Int) : CornerTextSegment()
}

/**
 * スコアシート各小部屋のレイアウト計算（Android Graphics 非依存の純粋ロジック）
 */
internal object ScoreSheetLayoutHelper {

    /** Unicode 丸囲み数字（①〜⑳）を 1..20 の整数へ変換する。該当しない場合は null */
    fun decodeCircledNumber(ch: Char): Int? {
        return if (ch in '\u2460'..'\u2473') {
            (ch.code - '\u2460'.code) + 1
        } else {
            null
        }
    }

    /** 小部屋テキストを通常文字列と丸囲み数字（①〜⑳）のセグメントへ分解する */
    fun tokenizeCornerText(text: String): List<CornerTextSegment> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<CornerTextSegment>()
        val buf = StringBuilder()
        for (ch in text) {
            val num = decodeCircledNumber(ch)
            if (num != null) {
                if (buf.isNotEmpty()) {
                    result.add(CornerTextSegment.Plain(buf.toString()))
                    buf.setLength(0)
                }
                result.add(CornerTextSegment.CircledNumber(num))
            } else {
                buf.append(ch)
            }
        }
        if (buf.isNotEmpty()) {
            result.add(CornerTextSegment.Plain(buf.toString()))
        }
        return result
    }

    fun computePlaySymbolDisplayText(
        rawText: String,
        droppedThirdStrikeSymbol: String = "振K"
    ): String {
        if (droppedThirdStrikeSymbol.isNotEmpty() && rawText.startsWith(droppedThirdStrikeSymbol)) {
            return "K" + rawText.removePrefix(droppedThirdStrikeSymbol)
        }
        return rawText.filterNot { it == '⌒' || it == '¯' || it == 'ˇ' }
    }

    /**
     * DP / TP / DS の対象行インデックス一覧を連続ブロックへ分割する。
     * 9番→1番など打順ラップ時に無関係な中間の行（2〜8番等）を縦断しないよう、
     * 隣接していない行インデックスは別ブロックとして分離する。
     */
    fun splitContiguousRowGroups(rowIndices: List<Int>): List<IntRange> {
        val sorted = rowIndices.distinct().sorted()
        if (sorted.isEmpty()) return emptyList()
        val result = mutableListOf<IntRange>()
        var start = sorted.first()
        var prev = start
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            if (current == prev + 1) {
                prev = current
            } else {
                result.add(start..prev)
                start = current
                prev = current
            }
        }
        result.add(start..prev)
        return result
    }

    /**
     * 同一イニング列内で複数の中括弧（TP / DP / DS 等）が重ならないよう X 座標をずらす。
     */
    fun computeBraceX(cellRightX: Float, slotIndex: Int): Float {
        return cellRightX - 3.2f - slotIndex.coerceAtLeast(0) * 7.5f
    }

    /**
     * 安打 OVER ドットの Y 座標を計算する。
     * フライ弧（⌒）・ライナー横棒（¯）・ゴロ抜け（ˇ）と重ならないよう上へ逃がす。
     */
    fun computeOverDotY(rawText: String, baselineY: Float, textSize: Float): Float {
        val hasTopMark = rawText.any { it == '⌒' || it == '¯' || it == 'ˇ' }
        return if (hasTopMark) {
            baselineY - textSize * 1.38f - 1.2f
        } else {
            baselineY - textSize - 1.0f
        }
    }

    /** 線ヒット（レフト線7・三塁線5）はドットを左、ライト線9・一塁線3は右へ描き分ける（10番「中セン」は中央扱い） */
    fun isLeftLineHit(symbolText: String): Boolean {
        val numbers = Regex("""\d+""").findAll(symbolText).mapNotNull { it.value.toIntOrNull() }.toList()
        val first = numbers.firstOrNull() ?: return false
        return first == 5 || first == 7
    }

    fun computeFittedTextScale(
        measuredWidth: Float,
        maxWidth: Float,
        minFontScale: Float = 0.55f,
        minScaleX: Float = 0.72f
    ): FittedTextScale {
        if (measuredWidth <= maxWidth || maxWidth <= 0f) {
            return FittedTextScale(fontScale = 1f, scaleX = 1f)
        }
        val ratio = maxWidth / measuredWidth
        return if (ratio >= minFontScale) {
            FittedTextScale(fontScale = ratio, scaleX = 1f)
        } else {
            val remainingRatio = ratio / minFontScale
            FittedTextScale(
                fontScale = minFontScale,
                scaleX = remainingRatio.coerceIn(minScaleX, 1f)
            )
        }
    }

    fun computeFirstBaseRoomLayout(
        midX: Float,
        rightEdgeX: Float,
        bottomRoomBaseline: Float,
        isInningEnd: Boolean
    ): FirstBaseRoomLayout {
        val leftEdge = midX + 1.5f
        val rightMargin = if (isInningEnd) 6.2f else 1.5f
        val rightEdge = (rightEdgeX - rightMargin).coerceAtLeast(leftEdge + 4f)
        val maxWidth = (rightEdge - leftEdge).coerceAtLeast(4f)
        val cx = (leftEdge + rightEdge) / 2f
        val baselineY = if (isInningEnd) bottomRoomBaseline - 1.2f else bottomRoomBaseline
        return FirstBaseRoomLayout(cx = cx, maxWidth = maxWidth, baselineY = baselineY)
    }

    /**
     * 内野安打アーチ（2次ベジェ曲線）の制御点・頂点・内側テキスト配置を算出する。
     */
    fun computeInfieldHitArchLayout(
        midX: Float,
        midY: Float,
        rightX: Float,
        bottomY: Float,
        cellRightX: Float,
        cellBottomY: Float,
        isInningEnd: Boolean,
        targetCenterX: Float? = null,
        targetCenterY: Float? = null,
        targetHalfWidth: Float = 0f,
        targetHalfHeight: Float = 0f
    ): InfieldHitArchLayout {
        val dx = rightX - midX
        val dy = bottomY - midY
        val archMidX = (midX + rightX) / 2f
        val archMidY = (midY + bottomY) / 2f
        val margin = if (isInningEnd) 4.2f else 1.2f
        val maxCtrlX = 2f * (cellRightX - margin) - archMidX
        val maxCtrlY = 2f * (cellBottomY - margin) - archMidY
        var ctrlX = (midX + dx * 3.4f).coerceAtMost(maxCtrlX)
        var ctrlY = (midY + dy * 3.4f).coerceAtMost(maxCtrlY)

        if (targetCenterX != null && targetCenterY != null) {
            val pad = 1.6f
            val baseCtrlDx = (ctrlX - archMidX).coerceAtLeast(1f)
            val baseCtrlDy = (ctrlY - archMidY).coerceAtLeast(1f)
            val baseU = baseCtrlDx + baseCtrlDy
            val chordSpan = (dx + dy).coerceAtLeast(1f)
            val corners = listOf(
                (targetCenterX + targetHalfWidth + pad) to (targetCenterY + targetHalfHeight + pad),
                (targetCenterX + targetHalfWidth + pad) to (targetCenterY - targetHalfHeight * 0.5f),
                (targetCenterX - targetHalfWidth * 0.5f) to (targetCenterY + targetHalfHeight + pad)
            )
            var requiredScale = 1f
            for ((px, py) in corners) {
                val rx = px - archMidX
                val ry = py - archMidY
                val uPoint = rx + ry
                if (uPoint <= 0f) continue
                val vNorm = ((rx - ry) / chordSpan).coerceIn(-0.85f, 0.85f)
                val factor = 0.5f * (1f - vNorm * vNorm)
                if (factor > 0.05f) {
                    val neededU = uPoint / factor
                    requiredScale = maxOf(requiredScale, neededU / baseU)
                }
            }
            if (requiredScale > 1f) {
                ctrlX = (archMidX + baseCtrlDx * requiredScale).coerceAtMost(maxCtrlX)
                ctrlY = (archMidY + baseCtrlDy * requiredScale).coerceAtMost(maxCtrlY)
            }
        }

        val apexX = 0.25f * midX + 0.5f * ctrlX + 0.25f * rightX
        val apexY = 0.25f * bottomY + 0.5f * ctrlY + 0.25f * midY
        val textCenterX = archMidX + (apexX - archMidX) * 0.43f
        val textCenterY = archMidY + (apexY - archMidY) * 0.43f
        val chordLen = kotlin.math.hypot(dx, dy)
        val archDepth = kotlin.math.hypot(apexX - archMidX, apexY - archMidY)
        val maxTextWidth = maxOf(4f, minOf(chordLen * 0.65f, archDepth * 1.05f))
        val maxTextSize = maxOf(4f, minOf(chordLen * 0.52f, archDepth * 0.65f))
        return InfieldHitArchLayout(
            ctrlX = ctrlX,
            ctrlY = ctrlY,
            apexX = apexX,
            apexY = apexY,
            textCenterX = textCenterX,
            textCenterY = textCenterY,
            maxTextWidth = maxTextWidth,
            maxTextSize = maxTextSize
        )
    }

    const val MIN_INNING_CELL_WIDTH = 36f
    private const val STANDARD_INNINGS_AREA_WIDTH = 456f
    private const val PAGE_MARGIN_X = 18f
    private const val LEFT_FIXED_WIDTH = 162f
    private const val RIGHT_STATS_WIDTH = 188f

    /**
     * イニング列数に応じたページ幅（pt）を算出する。
     * 12列までは標準A4横幅(842pt)を維持し、延長12回超・打者一巡超では最小列幅(36pt)を保証して幅を拡張する。
     */
    fun computePageWidth(maxColumn: Int, basePageWidth: Int = ScoreSheetRenderer.PAGE_WIDTH): Float {
        val cols = maxOf(1, maxColumn)
        val requiredInningsW = maxOf(STANDARD_INNINGS_AREA_WIDTH, cols * MIN_INNING_CELL_WIDTH)
        val needed = PAGE_MARGIN_X * 2f + LEFT_FIXED_WIDTH + RIGHT_STATS_WIDTH + requiredInningsW
        return maxOf(basePageWidth.toFloat(), needed)
    }

    /**
     * イニング列1マスあたりの幅を算出する（常に正の値を保証）。
     */
    fun computeInningCellWidth(maxColumn: Int, pageWidth: Float): Float {
        val cols = maxOf(1, maxColumn)
        val contentWidth = (pageWidth - PAGE_MARGIN_X * 2f).coerceAtLeast(LEFT_FIXED_WIDTH + RIGHT_STATS_WIDTH + MIN_INNING_CELL_WIDTH)
        val inningsAreaW = (contentWidth - LEFT_FIXED_WIDTH - RIGHT_STATS_WIDTH).coerceAtLeast(MIN_INNING_CELL_WIDTH)
        return inningsAreaW / cols
    }

    data class PitchSymbolGridSpec(
        val columns: Int,
        val rowsPerColumn: Int,
        val rowPitch: Float,
        val textSize: Float,
        val maxVisible: Int = Int.MAX_VALUE
    )

    /**
     * 1打席の投球・牽制記号数に応じて 1〜4列および縮小フォントサイズを決定する（全員打ち・多投球対応）。
     */
    fun computePitchSymbolGrid(
        symbolCount: Int,
        availH: Float,
        colWidth: Float = Float.MAX_VALUE
    ): PitchSymbolGridSpec {
        val safeH = availH.coerceAtLeast(6f)
        val count = symbolCount.coerceAtLeast(1)
        val maxSingleCol = maxOf(1, (safeH / 5.6f).toInt())
        if (count <= maxSingleCol) {
            val maxByWidth = if (colWidth.isFinite()) (colWidth * 0.92f).coerceAtLeast(2.4f) else 5.6f
            return PitchSymbolGridSpec(
                columns = 1,
                rowsPerColumn = maxSingleCol,
                rowPitch = 5.6f,
                textSize = minOf(5.6f, maxByWidth),
                maxVisible = count
            )
        }
        val rawColumns = when {
            count <= maxSingleCol * 2 -> 2
            count <= maxSingleCol * 3 -> 3
            else -> 4
        }
        val maxColsByWidth = if (colWidth.isFinite()) (colWidth / 3.5f).toInt().coerceIn(1, 4) else 4
        val columns = minOf(rawColumns, maxColsByWidth)
        val colStep = if (colWidth.isFinite()) colWidth / columns else 5.0f
        val rowsPerCol = maxOf(1, (count + columns - 1) / columns)
        val rowPitch = minOf(5.4f, safeH / rowsPerCol).coerceAtLeast(3.5f)
        val maxRowsFit = maxOf(1, (safeH / rowPitch).toInt())
        val effectiveRows = minOf(rowsPerCol, maxRowsFit)
        val maxVisible = effectiveRows * columns
        val maxByHeight = minOf(5.0f, rowPitch * 0.92f)
        val maxByWidth = colStep * 0.92f
        // Q14: 記号が colStep 内に収まる範囲で可読性を確保し、超過分は +N 表示へ退避
        val textSize = minOf(maxByHeight, maxByWidth).coerceIn(minOf(2.4f, maxByWidth), maxByHeight)
        return PitchSymbolGridSpec(
            columns = columns,
            rowsPerColumn = effectiveRows,
            rowPitch = rowPitch,
            textSize = textSize,
            maxVisible = maxVisible
        )
    }

    /**
     * 全員打ち（10人以上打線）では 11番先発と1番交代枠(11)が衝突しないよう "1-1" 形式で表記する。
     * 9人以下の通常打線は従来の早稲田式表記（1/11/21 ... 9/19/29）を維持する。
     */
    fun formatSlotOrderLabel(battingOrder: Int, slot: Int, rowCount: Int): String {
        return if (rowCount > 9) {
            if (slot == 0) "$battingOrder" else "$battingOrder-$slot"
        } else {
            "${battingOrder + slot * 10}"
        }
    }

    /**
     * 交代枠数および1行の高さ（基準 46f）に応じた左列テキストの縮小率を算出する。
     */
    fun computeSlotScale(slotCount: Int, rowH: Float): Float {
        val safeSlots = maxOf(1, slotCount)
        return minOf(3f / safeSlots, rowH / 46f).coerceIn(0.55f, 1f)
    }

    /**
     * 外側ループで代走・守備交代の赤縦波線を描画すべきか判定する。
     * 既にセル側が交代境界または battingSubLabel を持つ場合、および同一イニング後半列に
     * 交代境界／代打ラベルがある打者一巡ケースでは二重・誤描画を防ぐため false を返す。
     */
    fun shouldDrawFallbackSubWave(
        isFirstColOfInn: Boolean,
        hasOrderSubInInn: Boolean,
        cellIsSubBoundary: Boolean,
        cellHasBattingSubLabel: Boolean,
        hasLaterSubInSameInn: Boolean
    ): Boolean {
        return isFirstColOfInn &&
            hasOrderSubInInn &&
            !cellIsSubBoundary &&
            !cellHasBattingSubLabel &&
            !hasLaterSubInSameInn
    }

    fun computeTopRoomBaseline(
        topRoomBaseline: Float,
        midY: Float,
        hasTopLabel: Boolean,
        minBaselineY: Float? = null
    ): Float {
        if (!hasTopLabel) return topRoomBaseline
        val proposed = minBaselineY?.let { maxOf(topRoomBaseline + 3.4f, it) } ?: (topRoomBaseline + 3.4f)
        return minOf(proposed, midY - 1.2f)
    }

    /**
     * GPUテクスチャ上限・OOM防止のため、width/height が maxDimensionPx を超えない実効スケールを算出する。
     */
    fun computeEffectiveBitmapScale(
        pageWidthPt: Float,
        pageHeightPt: Float,
        requestedScale: Float,
        maxDimensionPx: Int = 4096
    ): Float {
        val safeW = pageWidthPt.coerceAtLeast(1f)
        val safeH = pageHeightPt.coerceAtLeast(1f)
        val safeMax = maxDimensionPx.coerceAtLeast(1).toFloat()
        val maxScale = minOf(safeMax / safeW, safeMax / safeH)
        return requestedScale.coerceAtLeast(0.1f).coerceAtMost(maxScale)
    }
}
