package com.example.baseballscoresheet.ui.detail

import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.ScorebookSymbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreSheetRendererLayoutTest {

    @Test
    fun computePlaySymbolDisplayText_stripsSpecialMarkersProperly() {
        assertEquals("K2 T.O", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("振K2 T.O"))
        assertEquals("K", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("振K"))
        assertEquals("RH7・8", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("RHˇ7・8"))
        assertEquals("8", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("⌒8"))
        assertEquals("6", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("¯6"))
        assertEquals("6E-3", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("6E-3"))
    }

    @Test
    fun computeFittedTextScale_scalesFontThenScaleXAndClamps() {
        val fits = ScoreSheetLayoutHelper.computeFittedTextScale(measuredWidth = 10f, maxWidth = 12f)
        assertEquals(1f, fits.fontScale, 0.001f)
        assertEquals(1f, fits.scaleX, 0.001f)

        val fontOnly = ScoreSheetLayoutHelper.computeFittedTextScale(measuredWidth = 20f, maxWidth = 14f)
        assertEquals(0.7f, fontOnly.fontScale, 0.001f)
        assertEquals(1f, fontOnly.scaleX, 0.001f)

        val fontAndScaleX = ScoreSheetLayoutHelper.computeFittedTextScale(measuredWidth = 25f, maxWidth = 11f)
        assertEquals(0.55f, fontAndScaleX.fontScale, 0.001f)
        assertEquals(0.8f, fontAndScaleX.scaleX, 0.001f)

        val clamped = ScoreSheetLayoutHelper.computeFittedTextScale(measuredWidth = 100f, maxWidth = 10f)
        assertEquals(0.55f, clamped.fontScale, 0.001f)
        assertEquals(0.72f, clamped.scaleX, 0.001f)
    }

    @Test
    fun computeFirstBaseRoomLayout_reservesExtraSpaceForInningEndSlash() {
        val normal = ScoreSheetLayoutHelper.computeFirstBaseRoomLayout(
            midX = 30f,
            rightEdgeX = 50f,
            bottomRoomBaseline = 40f,
            isInningEnd = false
        )
        val inningEnd = ScoreSheetLayoutHelper.computeFirstBaseRoomLayout(
            midX = 30f,
            rightEdgeX = 50f,
            bottomRoomBaseline = 40f,
            isInningEnd = true
        )

        assertTrue(inningEnd.maxWidth < normal.maxWidth)
        assertTrue(inningEnd.cx < normal.cx)
        assertTrue(inningEnd.baselineY < normal.baselineY)
        assertTrue(inningEnd.maxWidth >= 4f)
    }

    @Test
    fun computeTopRoomBaseline_offsetsOnlyWhenTopLabelExistsAndStaysAboveMidY() {
        val normal = ScoreSheetLayoutHelper.computeTopRoomBaseline(
            topRoomBaseline = 10f,
            midY = 20f,
            hasTopLabel = false
        )
        val shifted = ScoreSheetLayoutHelper.computeTopRoomBaseline(
            topRoomBaseline = 10f,
            midY = 20f,
            hasTopLabel = true
        )
        val clamped = ScoreSheetLayoutHelper.computeTopRoomBaseline(
            topRoomBaseline = 18f,
            midY = 20f,
            hasTopLabel = true
        )

        assertEquals(10f, normal, 0.001f)
        assertEquals(13.4f, shifted, 0.001f)
        assertEquals(18.8f, clamped, 0.001f)
    }

    @Test
    fun isLeftLineHit_distinguishesLeftAndRightLines() {
        assertTrue(ScoreSheetLayoutHelper.isLeftLineHit("7"))
        assertTrue(ScoreSheetLayoutHelper.isLeftLineHit("¯5"))
        assertTrue(!ScoreSheetLayoutHelper.isLeftLineHit("9"))
        assertTrue(!ScoreSheetLayoutHelper.isLeftLineHit("3"))
        assertTrue(!ScoreSheetLayoutHelper.isLeftLineHit("RH"))
    }

    @Test
    fun computeFittedTextScale_longTeamNameShrinksWithinFrame() {
        val fitted = ScoreSheetLayoutHelper.computeFittedTextScale(measuredWidth = 150f, maxWidth = 100f)
        assertTrue(fitted.fontScale < 1f)
    }

    @Test
    fun splitContiguousRowGroups_handlesContiguousWrapAndMixedGroups() {
        assertEquals(listOf(2..3), ScoreSheetLayoutHelper.splitContiguousRowGroups(listOf(2, 3)))
        assertEquals(listOf(0..0, 8..8), ScoreSheetLayoutHelper.splitContiguousRowGroups(listOf(0, 8)))
        assertEquals(listOf(0..1, 8..8), ScoreSheetLayoutHelper.splitContiguousRowGroups(listOf(0, 1, 8)))
    }

    @Test
    fun computeBraceX_separatesSlot0AndSlot1() {
        val slot0X = ScoreSheetLayoutHelper.computeBraceX(cellRightX = 100f, slotIndex = 0)
        val slot1X = ScoreSheetLayoutHelper.computeBraceX(cellRightX = 100f, slotIndex = 1)
        assertTrue(slot0X != slot1X)
        assertTrue(slot1X < slot0X)
    }

    @Test
    fun computeOverDotY_shiftsUpWhenFlyArcPresent() {
        val normalY = ScoreSheetLayoutHelper.computeOverDotY(rawText = "8", baselineY = 40f, textSize = 10f)
        val flyArcY = ScoreSheetLayoutHelper.computeOverDotY(rawText = "⌒8", baselineY = 40f, textSize = 10f)
        assertTrue(flyArcY < normalY)
    }

    @Test
    fun computePlaySymbolDisplayText_usesCustomDroppedThirdStrikeSymbol() {
        assertEquals(
            "K2-3",
            ScoreSheetLayoutHelper.computePlaySymbolDisplayText(
                rawText = "振り逃げ2-3",
                droppedThirdStrikeSymbol = "振り逃げ"
            )
        )
        assertEquals(
            "K",
            ScoreSheetLayoutHelper.computePlaySymbolDisplayText(
                rawText = "D3",
                droppedThirdStrikeSymbol = "D3"
            )
        )
    }

    @Test
    fun decodeCircledNumber_handlesRange1To20AndNonCircledChars() {
        assertEquals(1, ScoreSheetLayoutHelper.decodeCircledNumber('①'))
        assertEquals(9, ScoreSheetLayoutHelper.decodeCircledNumber('⑨'))
        assertEquals(10, ScoreSheetLayoutHelper.decodeCircledNumber('⑩'))
        assertEquals(20, ScoreSheetLayoutHelper.decodeCircledNumber('⑳'))
        assertEquals(null, ScoreSheetLayoutHelper.decodeCircledNumber('1'))
        assertEquals(null, ScoreSheetLayoutHelper.decodeCircledNumber('('))
    }

    @Test
    fun tokenizeCornerText_splitsPlainAndCircledNumbers() {
        assertEquals(
            listOf(CornerTextSegment.CircledNumber(4)),
            ScoreSheetLayoutHelper.tokenizeCornerText("④")
        )
        assertEquals(
            listOf(
                CornerTextSegment.Plain("S→"),
                CornerTextSegment.CircledNumber(3)
            ),
            ScoreSheetLayoutHelper.tokenizeCornerText("S→③")
        )
        assertEquals(
            listOf(
                CornerTextSegment.CircledNumber(1),
                CornerTextSegment.Plain("→"),
                CornerTextSegment.CircledNumber(12)
            ),
            ScoreSheetLayoutHelper.tokenizeCornerText("①→⑫")
        )
        assertEquals(
            listOf(CornerTextSegment.Plain("(4)S")),
            ScoreSheetLayoutHelper.tokenizeCornerText("(4)S")
        )
    }

    @Test
    fun formatSlotOrderLabel_avoidsCollisionForMoreThanNineBatters() {
        // 9人打線は従来の早稲田式表記を維持
        assertEquals("1", ScoreSheetLayoutHelper.formatSlotOrderLabel(1, 0, rowCount = 9))
        assertEquals("11", ScoreSheetLayoutHelper.formatSlotOrderLabel(1, 1, rowCount = 9))
        assertEquals("21", ScoreSheetLayoutHelper.formatSlotOrderLabel(1, 2, rowCount = 9))

        // 10〜14人打線は slot>=1 を "打順-交代番号" 形式で衝突回避
        assertEquals("1", ScoreSheetLayoutHelper.formatSlotOrderLabel(1, 0, rowCount = 12))
        assertEquals("1-1", ScoreSheetLayoutHelper.formatSlotOrderLabel(1, 1, rowCount = 12))
        assertEquals("11", ScoreSheetLayoutHelper.formatSlotOrderLabel(11, 0, rowCount = 12))
        assertEquals("11-2", ScoreSheetLayoutHelper.formatSlotOrderLabel(11, 2, rowCount = 12))
    }

    @Test
    fun computeSlotScale_scalesDownWithRowHeightAndSlotCount() {
        assertEquals(1f, ScoreSheetLayoutHelper.computeSlotScale(slotCount = 3, rowH = 46f), 0.001f)
        val fourteenRowScale = ScoreSheetLayoutHelper.computeSlotScale(slotCount = 3, rowH = 414f / 14f)
        assertTrue(fourteenRowScale < 0.70f && fourteenRowScale >= 0.55f)
        assertEquals(0.55f, ScoreSheetLayoutHelper.computeSlotScale(slotCount = 6, rowH = 20f), 0.001f)
    }

    @Test
    fun shouldDrawFallbackSubWave_suppressesDuplicateAndLaterInningSub() {
        assertTrue(
            ScoreSheetLayoutHelper.shouldDrawFallbackSubWave(
                isFirstColOfInn = true,
                hasOrderSubInInn = true,
                cellIsSubBoundary = false,
                cellHasBattingSubLabel = false,
                hasLaterSubInSameInn = false
            )
        )
        assertFalse(
            ScoreSheetLayoutHelper.shouldDrawFallbackSubWave(
                isFirstColOfInn = true,
                hasOrderSubInInn = true,
                cellIsSubBoundary = false,
                cellHasBattingSubLabel = true,
                hasLaterSubInSameInn = false
            )
        )
        assertFalse(
            ScoreSheetLayoutHelper.shouldDrawFallbackSubWave(
                isFirstColOfInn = true,
                hasOrderSubInInn = true,
                cellIsSubBoundary = false,
                cellHasBattingSubLabel = false,
                hasLaterSubInSameInn = true
            )
        )
    }

    @Test
    fun computePitchSymbolGrid_clampsTextSizeByNarrowColumnWidth() {
        val wide = ScoreSheetLayoutHelper.computePitchSymbolGrid(symbolCount = 15, availH = 38f, colWidth = 12f)
        val narrow = ScoreSheetLayoutHelper.computePitchSymbolGrid(symbolCount = 15, availH = 38f, colWidth = 8.4f)
        assertTrue(narrow.columns >= 2)
        // Q14: 可読性下限 3.5f を優先しつつ狭幅時はクランプされる
        assertTrue(narrow.textSize <= maxOf(3.5f, (8.4f / narrow.columns) * 0.92f) + 0.001f)
        assertTrue(narrow.textSize >= 3.5f)
        assertTrue(narrow.textSize <= wide.textSize)
    }

    @Test
    fun computePlaySymbolDisplayText_stripsMultipleTrajectoryMarkers() {
        assertEquals("6 3", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("⌒6 ¯3"))
        assertEquals("7→8", ScoreSheetLayoutHelper.computePlaySymbolDisplayText("⌒7→ˇ8"))
    }

    @Test
    fun computePitchSymbolGrid_supportsFourColumnsAndTracksMaxVisible() {
        val grid = ScoreSheetLayoutHelper.computePitchSymbolGrid(symbolCount = 24, availH = 12f, colWidth = 8.8f)
        assertEquals(4, grid.columns)
        assertTrue(grid.rowPitch >= 2.0f)
        assertTrue(grid.maxVisible >= 4)
        assertTrue(grid.maxVisible <= 24)
    }

    @Test
    fun computeTopRoomBaseline_respectsMinBaselineYAndClampsBelowMidY() {
        val pushed = ScoreSheetLayoutHelper.computeTopRoomBaseline(
            topRoomBaseline = 10f,
            midY = 30f,
            hasTopLabel = true,
            minBaselineY = 18f
        )
        assertEquals(18f, pushed, 0.001f)

        val clamped = ScoreSheetLayoutHelper.computeTopRoomBaseline(
            topRoomBaseline = 10f,
            midY = 16f,
            hasTopLabel = true,
            minBaselineY = 22f
        )
        assertEquals(14.8f, clamped, 0.001f)
    }

    @Test
    fun computeEffectiveBitmapScale_clampsToMaxDimensionPx() {
        val normalScale = ScoreSheetLayoutHelper.computeEffectiveBitmapScale(
            pageWidthPt = 842f,
            pageHeightPt = 595f,
            requestedScale = 2.0f,
            maxDimensionPx = 4096
        )
        assertEquals(2.0f, normalScale, 0.001f)

        val clampedPreview = ScoreSheetLayoutHelper.computeEffectiveBitmapScale(
            pageWidthPt = 2500f,
            pageHeightPt = 595f,
            requestedScale = 2.2f,
            maxDimensionPx = 4096
        )
        assertTrue(2500f * clampedPreview <= 4096.01f)

        val clampedPng = ScoreSheetLayoutHelper.computeEffectiveBitmapScale(
            pageWidthPt = 5000f,
            pageHeightPt = 595f,
            requestedScale = 2.2f,
            maxDimensionPx = 8192
        )
        assertTrue(5000f * clampedPng <= 8192.01f)
    }

    @Test
    fun computeInfieldHitArchLayout_keepsTextInsideArchAndWithinCell() {
        data class Case(
            val name: String,
            val midX: Float,
            val midY: Float,
            val rightX: Float,
            val bottomY: Float,
            val cellRightX: Float,
            val cellBottomY: Float,
            val isInningEnd: Boolean
        )

        val cases = listOf(
            Case(
                name = "standard",
                midX = 20f, midY = 23f, rightX = 31f, bottomY = 34f,
                cellRightX = 40f, cellBottomY = 46f, isInningEnd = false
            ),
            Case(
                name = "wide",
                midX = 30f, midY = 23f, rightX = 42f, bottomY = 34f,
                cellRightX = 60f, cellBottomY = 46f, isInningEnd = false
            ),
            Case(
                name = "compact",
                midX = 16f, midY = 14f, rightX = 23f, bottomY = 21f,
                cellRightX = 32f, cellBottomY = 28f, isInningEnd = false
            ),
            Case(
                name = "inningEnd",
                midX = 20f, midY = 23f, rightX = 31f, bottomY = 34f,
                cellRightX = 40f, cellBottomY = 46f, isInningEnd = true
            )
        )

        for (c in cases) {
            val arch = ScoreSheetLayoutHelper.computeInfieldHitArchLayout(
                midX = c.midX,
                midY = c.midY,
                rightX = c.rightX,
                bottomY = c.bottomY,
                cellRightX = c.cellRightX,
                cellBottomY = c.cellBottomY,
                isInningEnd = c.isInningEnd
            )
            val archMidX = (c.midX + c.rightX) / 2f
            val archMidY = (c.midY + c.bottomY) / 2f

            assertTrue("${c.name}: textCenterX must be inside arch (archMidX < x < apexX)", archMidX < arch.textCenterX && arch.textCenterX < arch.apexX)
            assertTrue("${c.name}: textCenterY must be inside arch (archMidY < y < apexY)", archMidY < arch.textCenterY && arch.textCenterY < arch.apexY)
            assertTrue("${c.name}: apexX must stay within cellRightX", arch.apexX <= c.cellRightX)
            assertTrue("${c.name}: apexY must stay within cellBottomY", arch.apexY <= c.cellBottomY)
            assertTrue("${c.name}: maxTextWidth >= 4f", arch.maxTextWidth >= 4f)
            assertTrue("${c.name}: maxTextSize >= 4f", arch.maxTextSize >= 4f)
        }
    }

    @Test
    fun computeInfieldHitArchLayout_expandsArchToEncloseTargetNumberInWideCell() {
        val midX = 60f
        val midY = 23f
        val d = 10.5f
        val rightX = midX + d
        val bottomY = midY + d
        val cellRightX = 110f
        val cellBottomY = 46f

        val baseArch = ScoreSheetLayoutHelper.computeInfieldHitArchLayout(
            midX = midX,
            midY = midY,
            rightX = rightX,
            bottomY = bottomY,
            cellRightX = cellRightX,
            cellBottomY = cellBottomY,
            isInningEnd = false
        )
        val firstLayout = ScoreSheetLayoutHelper.computeFirstBaseRoomLayout(
            midX = midX,
            rightEdgeX = cellRightX,
            bottomRoomBaseline = midY + 14f,
            isInningEnd = false
        )
        val targetX = firstLayout.cx
        val targetY = firstLayout.baselineY - 2.3f
        val halfW = 2.6f
        val halfH = 3.2f

        val expandedArch = ScoreSheetLayoutHelper.computeInfieldHitArchLayout(
            midX = midX,
            midY = midY,
            rightX = rightX,
            bottomY = bottomY,
            cellRightX = cellRightX,
            cellBottomY = cellBottomY,
            isInningEnd = false,
            targetCenterX = targetX,
            targetCenterY = targetY,
            targetHalfWidth = halfW,
            targetHalfHeight = halfH
        )

        assertTrue("expanded arch should widen beyond base arch", expandedArch.apexX > baseArch.apexX)
        assertTrue("expanded arch should enclose right edge of number", expandedArch.apexX > targetX + halfW)
        assertTrue("expanded arch must stay within cellRightX", expandedArch.apexX <= cellRightX)
        assertTrue("expanded arch must stay within cellBottomY", expandedArch.apexY <= cellBottomY)
    }

    @Test
    fun computeInfieldHitArchLayout_bezierCurveNeverEntersDigitBoundingBoxAcrossInnings() {
        val colsList = listOf(5, 7, 9, 12)
        val heights = listOf(45.6f, 34.2f)
        val inningEndFlags = listOf(false, true)

        for (cols in colsList) {
            val cellW = 456f / cols
            val bcW = minOf(8.8f, cellW * 0.24f)
            val diaAreaW = cellW - bcW
            for (h in heights) {
                val midX = bcW + diaAreaW / 2f
                val midY = h / 2f
                val minDiaRadius = if (h < 30f) 4.0f else 5.5f
                val d = minOf(diaAreaW * 0.24f, h * 0.26f).coerceIn(minDiaRadius, 10.5f)
                val rightX = midX + d
                val bottomY = midY + d
                for (isInningEnd in inningEndFlags) {
                    val arch = ScoreSheetLayoutHelper.computeInfieldHitArchLayout(
                        midX = midX,
                        midY = midY,
                        rightX = rightX,
                        bottomY = bottomY,
                        cellRightX = cellW,
                        cellBottomY = h,
                        isInningEnd = isInningEnd
                    )
                    val textSize = minOf(6.6f, h * 0.20f, arch.maxTextSize)
                    val halfW = textSize * 0.28f
                    val halfH = textSize * 0.35f
                    val left = arch.textCenterX - halfW
                    val right = arch.textCenterX + halfW
                    val top = arch.textCenterY - halfH
                    val bottom = arch.textCenterY + halfH

                    for (step in 0..100) {
                        val t = step / 100f
                        val omt = 1f - t
                        val bx = omt * omt * midX + 2f * omt * t * arch.ctrlX + t * t * rightX
                        val by = omt * omt * bottomY + 2f * omt * t * arch.ctrlY + t * t * midY
                        val insideBox = bx in left..right && by in top..bottom
                        assertFalse(
                            "cols=$cols h=$h isInningEnd=$isInningEnd t=$t: curve ($bx,$by) entered box [$left..$right, $top..$bottom]",
                            insideBox
                        )
                    }
                }
            }
        }
    }

    @Test
    fun computePageWidthAndInningCellWidth_preserveStandardUpTo12AndExpandBeyond() {
        val standard1 = ScoreSheetLayoutHelper.computePageWidth(maxColumn = 1)
        val standard9 = ScoreSheetLayoutHelper.computePageWidth(maxColumn = 9)
        val standard12 = ScoreSheetLayoutHelper.computePageWidth(maxColumn = 12)
        assertEquals(ScoreSheetRenderer.PAGE_WIDTH.toFloat(), standard1, 0.01f)
        assertEquals(ScoreSheetRenderer.PAGE_WIDTH.toFloat(), standard9, 0.01f)
        assertEquals(ScoreSheetRenderer.PAGE_WIDTH.toFloat(), standard12, 0.01f)

        // 0以下でもクラッシュせず標準幅・正のセル幅を返す
        val zeroWidth = ScoreSheetLayoutHelper.computePageWidth(maxColumn = 0)
        assertEquals(ScoreSheetRenderer.PAGE_WIDTH.toFloat(), zeroWidth, 0.01f)
        assertTrue(ScoreSheetLayoutHelper.computeInningCellWidth(maxColumn = 0, pageWidth = zeroWidth) > 0f)

        // 13列以上（延長・打者一巡）では最小列幅36ptを確保してページ幅を拡張する
        val expanded15 = ScoreSheetLayoutHelper.computePageWidth(maxColumn = 15)
        assertTrue("15 columns should expand page width beyond 842pt", expanded15 > ScoreSheetRenderer.PAGE_WIDTH.toFloat())
        val cellW15 = ScoreSheetLayoutHelper.computeInningCellWidth(maxColumn = 15, pageWidth = expanded15)
        assertEquals(ScoreSheetLayoutHelper.MIN_INNING_CELL_WIDTH, cellW15, 0.01f)
    }

    @Test
    fun scorebookConfig_applyAndResetToDefault_roundTripsCustomSymbols() {
        val defaultSymbols = ScorebookSymbols()
        val customSymbols = ScorebookSymbols(
            strikeoutSwinging = "K-SW",
            walk = "BB",
            stolenBase = "SB"
        )
        try {
            ScorebookConfig.apply(AppSettings(defaultSheetInnings = 99, scorebookSymbols = customSymbols))
            assertEquals(15, ScorebookConfig.defaultSheetInnings)
            assertEquals("K-SW", ScorebookConfig.symbols.strikeoutSwinging)
            assertEquals("BB", ScorebookConfig.walkSymbol)
            assertEquals("SB", ScorebookConfig.symbols.stolenBase)

            ScorebookConfig.apply(AppSettings(defaultSheetInnings = 0))
            assertEquals(1, ScorebookConfig.defaultSheetInnings)

            ScorebookConfig.resetToDefault()
            assertEquals(AppSettings.DEFAULT_SHEET_INNINGS, ScorebookConfig.defaultSheetInnings)
            assertEquals(defaultSymbols, ScorebookConfig.symbols)
        } finally {
            ScorebookConfig.resetToDefault()
        }
    }

    @Test
    fun computePitchSymbolGrid_capsColumnsToPreventHorizontalOverlap() {
        val narrow = ScoreSheetLayoutHelper.computePitchSymbolGrid(symbolCount = 24, availH = 12f, colWidth = 6.0f)
        assertTrue(narrow.columns <= 2)
        assertTrue(6.0f / narrow.columns >= 2.2f)
    }
}
