package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeCategoriesTest {

    @Test
    fun normalizeDrillCategoryToPractice_mapsKnownDrillCategories() {
        assertEquals("攻撃", PracticeCategories.normalizeDrillCategoryToPractice("打撃"))
        assertEquals("守備", PracticeCategories.normalizeDrillCategoryToPractice("守備"))
        assertEquals("走塁", PracticeCategories.normalizeDrillCategoryToPractice("走塁"))
        assertEquals("パート", PracticeCategories.normalizeDrillCategoryToPractice("バッテリー"))
        assertEquals("全体", PracticeCategories.normalizeDrillCategoryToPractice("全体・アップ"))
        assertEquals("全体", PracticeCategories.normalizeDrillCategoryToPractice("サイン・戦術"))
        assertEquals("全体", PracticeCategories.normalizeDrillCategoryToPractice("ルール・基礎"))
        assertEquals("全体", PracticeCategories.normalizeDrillCategoryToPractice("   "))
        assertEquals("カスタム", PracticeCategories.normalizeDrillCategoryToPractice(" カスタム "))
    }

    @Test
    fun formatDrillNotesForPractice_avoidsBulletGarbageWhenKeyPointsEmpty() {
        assertEquals(
            "説明文のみ",
            PracticeCategories.formatDrillNotesForPractice(emptyList(), "説明文のみ")
        )
        assertEquals(
            "説明文のみ",
            PracticeCategories.formatDrillNotesForPractice(listOf("", "  "), " 説明文のみ ")
        )
        assertEquals(
            "",
            PracticeCategories.formatDrillNotesForPractice(emptyList(), "   ")
        )
        assertEquals(
            "・肘を上げる\n・軸足で回る\n詳細説明",
            PracticeCategories.formatDrillNotesForPractice(listOf("肘を上げる", "軸足で回る"), "詳細説明")
        )
        assertEquals(
            "・声出し",
            PracticeCategories.formatDrillNotesForPractice(listOf("声出し"), "")
        )
    }
}
