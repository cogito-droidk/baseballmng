package com.example.baseballscoresheet.ui.share

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareFormatUtilsTest {

    @Test
    fun sanitizeFileName_removesIllegalCharsAndNormalizesSpaces() {
        val result = ShareFormatUtils.sanitizeFileName("  2026/05/01 午前:練習*メニュー?  ")
        assertEquals("2026_05_01_午前_練習_メニュー", result)
    }

    @Test
    fun sanitizeFileName_returnsFallbackWhenBlankOrOnlySymbols() {
        assertEquals("export", ShareFormatUtils.sanitizeFileName("   "))
        assertEquals("plan", ShareFormatUtils.sanitizeFileName("///:::...", fallback = "plan"))
    }

    @Test
    fun sanitizeFileName_respectsMaxLength() {
        val longName = "あ".repeat(80)
        val result = ShareFormatUtils.sanitizeFileName(longName, maxLength = 20)
        assertEquals(20, result.length)
    }

    @Test
    fun buildExportFileName_combinesPrefixTitleTimestampAndExtension() {
        assertEquals(
            "dispatch_2026-05-01_12345.png",
            ShareFormatUtils.buildExportFileName(
                prefix = "dispatch",
                title = "2026-05-01",
                timestamp = "12345",
                extension = ".PNG"
            )
        )
        assertEquals(
            "count_20260501_101500.png",
            ShareFormatUtils.buildExportFileName(
                prefix = "count",
                timestamp = "20260501_101500",
                extension = "png"
            )
        )
    }

    @Test
    fun calculateScaledDimensions_keepsSizeWhenWithinBounds() {
        assertEquals(800 to 600, ShareFormatUtils.calculateScaledDimensions(800, 600, 1200, 1200))
    }

    @Test
    fun calculateScaledDimensions_scalesProportionallyToFitBounds() {
        assertEquals(1000 to 500, ShareFormatUtils.calculateScaledDimensions(2000, 1000, 1000, 1000))
        assertEquals(500 to 1000, ShareFormatUtils.calculateScaledDimensions(1000, 2000, 1000, 1000))
    }

    @Test
    fun calculateScaledDimensions_handlesInvalidInputSafely() {
        assertEquals(0 to 0, ShareFormatUtils.calculateScaledDimensions(0, 100, 1000))
        assertEquals(0 to 0, ShareFormatUtils.calculateScaledDimensions(100, -10, 1000))
    }

    @Test
    fun calculateScaledSizeByFactor_appliesScaleAndClampsToMaxDimension() {
        assertEquals(2000 to 1000, ShareFormatUtils.calculateScaledSizeByFactor(1000, 500, 2.0f, maxDimension = 4096))
        assertEquals(4096 to 2048, ShareFormatUtils.calculateScaledSizeByFactor(2000, 1000, 3.0f, maxDimension = 4096))
    }

    @Test
    fun truncateWithEllipsis_truncatesOnlyWhenExceedingMaxChars() {
        assertEquals("佐藤 一郎", ShareFormatUtils.truncateWithEllipsis("佐藤 一郎", 10))
        assertEquals("あいうえおかきくけこ…", ShareFormatUtils.truncateWithEllipsis("あいうえおかきくけこさ", 10))
        assertEquals("", ShareFormatUtils.truncateWithEllipsis("abc", 0))
    }

    @Test
    fun buildShareTextWithTag_formatsCleanly() {
        assertEquals(
            "大会スタメン\n#BaseballScoreSheet",
            ShareFormatUtils.buildShareTextWithTag(title = "大会スタメン", hashtag = "BaseballScoreSheet")
        )
        assertEquals(
            "試合結果\n3-2で勝利\n#ベボマネ",
            ShareFormatUtils.buildShareTextWithTag(
                title = " 試合結果 ",
                extraBody = " 3-2で勝利 ",
                hashtag = "#ベボマネ"
            )
        )
    }

    @Test
    fun calculateScaledSizeByFactor_returnsZeroForNonFiniteScale() {
        assertEquals(0 to 0, ShareFormatUtils.calculateScaledSizeByFactor(1000, 500, Float.NaN))
        assertEquals(0 to 0, ShareFormatUtils.calculateScaledSizeByFactor(1000, 500, Float.POSITIVE_INFINITY))
    }

    @Test
    fun truncateWithEllipsis_doesNotSplitSurrogatePairs() {
        val text = "⚾🏆練習試合"
        assertEquals("⚾🏆…", ShareFormatUtils.truncateWithEllipsis(text, 2))
        assertEquals(text, ShareFormatUtils.truncateWithEllipsis(text, 6))
    }

    @Test
    fun buildSafeGalleryFileName_preservesPngExtensionForLongNames() {
        val longBase = "a".repeat(80)
        val safe = ShareFileHelper.buildSafeGalleryFileName("$longBase.png")
        assertEquals(true, safe.endsWith(".png"))
        assertEquals(60, safe.length)
        assertEquals("image.png", ShareFileHelper.buildSafeGalleryFileName(".png"))
        assertEquals("image.png", ShareFileHelper.buildSafeGalleryFileName(".p/n"))
        assertEquals("foo.png", ShareFileHelper.buildSafeGalleryFileName("foo.jpg?v=1"))
    }
}
