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

    /**
     * ドリルノートのカテゴリ名を練習計画・分析側のカテゴリ名へ正規化する。
     * （例: 「打撃」→「攻撃」、「全体・アップ」→「全体」、「バッテリー」→「パート」）
     */
    fun normalizeDrillCategoryToPractice(drillCategory: String): String {
        val trimmed = drillCategory.trim()
        return when (trimmed) {
            "" -> "全体"
            "打撃" -> "攻撃"
            "守備" -> "守備"
            "走塁" -> "走塁"
            "バッテリー" -> "パート"
            "全体・アップ", "サイン・戦術", "ルール・基礎" -> "全体"
            else -> trimmed
        }
    }

    /**
     * ドリルノートの要点リストと説明文を練習メニューのメモ欄向けに整形する。
     * 要点が空のときに「・」だけのゴミ文字が混入しないようにする。
     */
    fun formatDrillNotesForPractice(keyPoints: List<String>, description: String): String {
        val pointsText = keyPoints
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n") { "・$it" }
        val descText = description.trim()
        return listOf(pointsText, descText)
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    /**
     * ドリルノートを LINE 等で共有するためのプレーンテキストを生成する。
     */
    fun buildDrillNoteShareText(note: DrillNote): String {
        val sb = StringBuilder()
        sb.appendLine("【練習ドリル】${note.title}")
        val meta = listOfNotNull(
            note.category.trim().takeIf { it.isNotEmpty() },
            note.targetLevel.trim().takeIf { it.isNotEmpty() },
            note.estimatedMinutes.takeIf { it > 0 }?.let { "目安 ${it}分" }
        ).joinToString(" / ")
        if (meta.isNotEmpty()) {
            sb.appendLine(meta)
        }
        val cleanedPoints = note.keyPoints.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanedPoints.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("■ 合言葉・ポイント")
            cleanedPoints.forEach { sb.appendLine("・$it") }
        }
        if (note.description.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("■ 手順・内容")
            sb.appendLine(note.description.trim())
        }
        val cleanedUrl = note.videoUrl.trim()
        if (cleanedUrl.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("■ 参考動画")
            sb.appendLine(cleanedUrl)
        }
        return sb.toString().trimEnd()
    }
}
