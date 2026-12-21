package com.example.baseballscoresheet.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionUtilsTest {

    @Test
    fun getPositionCategory_mapsPitcherCatcherInfieldOutfieldToPawapuroCategories() {
        assertEquals(PositionCategory.PITCHER, PositionUtils.getPositionCategory("ピッチャー"))
        assertEquals(PositionCategory.PITCHER, PositionUtils.getPositionCategory("投"))
        assertEquals(PositionCategory.PITCHER, PositionUtils.getPositionCategory("投手"))

        assertEquals(PositionCategory.CATCHER, PositionUtils.getPositionCategory("キャッチャー"))
        assertEquals(PositionCategory.CATCHER, PositionUtils.getPositionCategory("捕"))
        assertEquals(PositionCategory.CATCHER, PositionUtils.getPositionCategory("本塁手"))

        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("ファースト"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("セカンド"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("サード"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("ショート"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("第1遊撃手"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("第2遊撃手"))

        assertEquals(PositionCategory.OUTFIELD, PositionUtils.getPositionCategory("レフト"))
        assertEquals(PositionCategory.OUTFIELD, PositionUtils.getPositionCategory("センター"))
        assertEquals(PositionCategory.OUTFIELD, PositionUtils.getPositionCategory("ライト"))
        assertEquals(PositionCategory.OUTFIELD, PositionUtils.getPositionCategory("左中堅手"))
        assertEquals(PositionCategory.OUTFIELD, PositionUtils.getPositionCategory("中セン"))
    }

    @Test
    fun getPositionCategory_mapsNonFieldingRolesToOtherNeutral() {
        assertEquals(PositionCategory.OTHER, PositionUtils.getPositionCategory("DH"))
        assertEquals(PositionCategory.OTHER, PositionUtils.getPositionCategory("ＤＨ"))
        assertEquals(PositionCategory.OTHER, PositionUtils.getPositionCategory("控え"))
        assertEquals(PositionCategory.OTHER, PositionUtils.getPositionCategory("休み"))
        assertEquals(PositionCategory.OTHER.accentColor, PositionUtils.getPositionColor("DH"))
    }

    @Test
    fun getPositionCategoryLabels_returnExpectedJapaneseNames() {
        assertEquals("投手", PositionUtils.getPositionCategoryLabel("ピッチャー"))
        assertEquals("投", PositionUtils.getPositionCategoryShortLabel("ピッチャー"))
        assertEquals("捕手", PositionUtils.getPositionCategoryLabel("キャッチャー"))
        assertEquals("内野", PositionUtils.getPositionCategoryLabel("ショート"))
        assertEquals("外野", PositionUtils.getPositionCategoryLabel("センター"))
    }

    @Test
    fun multiToShortAndJapanese_supportSlashMiddleDotAndCommaDelimiters() {
        assertEquals("投 遊", PositionUtils.multiToShort("ピッチャー/ショート"))
        assertEquals("投 遊", PositionUtils.multiToShort("ピッチャー・ショート"))
        assertEquals("投手 / 遊撃手", PositionUtils.multiToJapanese("ピッチャー、ショート"))
    }

    @Test
    fun getPositionCategory_normalizesLowercaseAndFullWidthCodes() {
        assertEquals(PositionCategory.OUTFIELD, PositionUtils.getPositionCategory("cf"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("ＳＳ"))
        assertEquals(PositionCategory.INFIELD, PositionUtils.getPositionCategory("１ｂ"))
    }
}
