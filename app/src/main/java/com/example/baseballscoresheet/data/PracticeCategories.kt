package com.example.baseballscoresheet.data

/**
 * アプリ全体で統一する練習・ドリルカテゴリの並び順定義。
 * 打撃（攻撃）→ 守備 → 走塁 を先頭基準とする。
 */
object PracticeCategories {
    val DRILL_CATEGORIES = listOf(
        "打撃",
        "守備",
        "走塁",
        "バッテリー",
        "サイン・戦術",
        "全体・アップ",
        "ルール・基礎"
    )

    val DRILL_LIST_FILTERS = listOf("すべて", "お気に入り") + DRILL_CATEGORIES

    val DRILL_PICKER_FILTERS = listOf("すべて") + DRILL_CATEGORIES

    val ROTATION_CATEGORIES = listOf(
        "攻撃",
        "守備",
        "走塁",
        "パート",
        "全体"
    )

    val TWO_GROUP_CATEGORIES = listOf(
        "攻撃",
        "守備",
        "走塁",
        "試合",
        "パート",
        "全体"
    )

    val ANALYTICS_EXCLUSION_BASE_CATEGORIES = listOf(
        "攻撃",
        "守備",
        "走塁",
        "試合",
        "全体",
        "休憩"
    )
}
