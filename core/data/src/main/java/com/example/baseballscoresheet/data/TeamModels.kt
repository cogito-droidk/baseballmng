package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
data class Team(
    val id: Long,
    val name: String,
    val abbreviation: String,
    val isMyTeam: Boolean = false,
    val isHiddenFromPicker: Boolean = false
) {
    /**
     * スコア記録や試合設定の相手チーム候補に表示してよいか。
     * CSV取り込み用の自動生成チームや非表示指定チームは除外する。
     */
    val isSelectableOpponent: Boolean
        get() = !isMyTeam && !isHiddenFromPicker && !(name == "CSV取り込み" && abbreviation == "CSV")
}

@Serializable
data class TeamDivision(
    val id: Long,
    val teamId: Long,
    val name: String, // 例: "Aチーム", "Bチーム", "高学年", "低学年"
    val shortName: String = "", // チップ/バッジ用の短縮名（空なら name を使用）
    val sortOrder: Int = 0,
    val isActive: Boolean = true
) {
    val displayShortName: String
        get() = shortName.trim().ifEmpty { name.trim() }
}

@Serializable
data class TeamSeason(
    val id: Long,
    val teamId: Long,
    val name: String, // 例: "2026年度"
    val fiscalYear: Int? = null, // 例: 2026
    val startYearMonth: String? = null, // 例: "2026-04"（任意・未設定可）
    val endYearMonth: String? = null,   // 例: "2027-03"（任意・未設定可）
    val isCurrent: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class SeasonPlayer(
    val seasonId: Long,
    val playerId: Long,
    val uniformNumber: Int = Player.UNIFORM_NUMBER_NONE,
    val grade: String = "",
    val defaultPosition: String = "控え",
    val isActive: Boolean = true, // チーム在籍中か（false = 移行済・卒団等）
    val excludeFromDefaultPractice: Boolean = false,
    val divisionIds: List<Long> = emptyList() // 所属部門ID（複数所属可）
)

@Serializable
data class SeasonCoach(
    val seasonId: Long,
    val coachId: Long,
    val role: String = "コーチ",
    val label: String = "", // 例: "4年父", "6年母", "OB" 等
    val isActive: Boolean = true, // チーム在籍中か（false = 移行済・不在等）
    val excludeFromDefaultPractice: Boolean = false
)

@Serializable
data class Player(
    val id: Long,
    val teamId: Long,
    val name: String,
    val kana: String,
    val defaultUniformNumber: Int, // UNIFORM_NUMBER_NONE (-1) は背番号なし
    val throwBat: String, // "右投右打", "右投左打", "左投左打", "左投右打"
    val defaultPosition: String = "控え",
    val grade: String = "", // "6年", "5年", "4年", "3年", "2年", "1年", "未入団", "一般" 等
    val excludeFromDefaultPractice: Boolean = false,
    val isTemporary: Boolean = false, // 試合用の仮選手（相手チーム自動生成等）
    val isActive: Boolean = true, // 現在年度での在籍状態（移行済・卒団時はfalse）
    val divisionIds: List<Long> = emptyList() // 現在年度の所属部門ID（複数所属可）
) {
    val hasUniformNumber: Boolean
        get() = defaultUniformNumber >= 0

    val uniformNumberDisplay: String
        get() = if (hasUniformNumber) defaultUniformNumber.toString() else "-"

    val uniformNumberTag: String
        get() = if (hasUniformNumber) "#$defaultUniformNumber" else ""

    val uniformNumberLabel: String
        get() = if (hasUniformNumber) "背番号 $defaultUniformNumber" else "背番号なし"

    val nameWithUniform: String
        get() = if (hasUniformNumber) "$name (#$defaultUniformNumber)" else name

    fun uniformBadgeText(fallback: String = "-"): String =
        if (hasUniformNumber) defaultUniformNumber.toString() else fallback

    companion object {
        const val UNIFORM_NUMBER_NONE = -1
        const val GRADE_PRE_ENROLLED = "未入団"
    }
}

@Serializable
data class Coach(
    val id: Long,
    val teamId: Long,
    val name: String,
    val role: String = "コーチ", // 代表, 監督, 外部コーチ, ヘッドコーチ, 助監督, コーチ 等
    val label: String = "", // 例: "4年父", "6年母", "OB" 等
    val isActive: Boolean = true, // 現在年度での在籍状態（移行済・不在時はfalse）
    val excludeFromDefaultPractice: Boolean = false // 練習メニュー既定参加から除外
)

/**
 * コーチの役職優先度（小さいほど先頭）
 * 代表 -> 監督 -> 外部コーチ -> 背番号コーチ -> ヘッドコーチ -> 助監督 -> コーチ -> その他
 */
fun Coach.roleSortRank(): Int {
    val r = role.trim()
    return when {
        r.contains("代表") -> 0
        r.contains("助監督") -> 5
        r.contains("監督") -> 1
        r.contains("外部") -> 2
        r.contains("背番号") -> 3
        r.contains("ヘッド") -> 4
        r.contains("コーチ") -> 6
        else -> 7
    }
}

/**
 * コーチのラベルに含まれる学年優先度（6年 -> 1年 -> 未入団 -> その他）
 */
fun Coach.labelGradeSortRank(): Int {
    val l = label.trim()
    return when {
        l.contains("6年") || l.contains("６年") -> 0
        l.contains("5年") || l.contains("５年") -> 1
        l.contains("4年") || l.contains("４年") -> 2
        l.contains("3年") || l.contains("３年") -> 3
        l.contains("2年") || l.contains("２年") -> 4
        l.contains("1年") || l.contains("１年") -> 5
        l.contains(Player.GRADE_PRE_ENROLLED) || l.contains("幼稚園") -> 6
        else -> 7
    }
}

fun List<Coach>.sortedByRoleAndLabel(): List<Coach> {
    return sortedWith(
        compareBy<Coach>(
            { it.roleSortRank() },
            { it.labelGradeSortRank() },
            { it.name },
            { it.id }
        )
    )
}

/**
 * 選手の学年優先度（6年 -> 1年 -> 未入団 -> 一般 -> 未設定）
 */
fun Player.gradeSortRank(): Int {
    return when (grade) {
        "6年" -> 0
        "5年" -> 1
        "4年" -> 2
        "3年" -> 3
        "2年" -> 4
        "1年" -> 5
        Player.GRADE_PRE_ENROLLED -> 6
        "一般" -> 7
        else -> 8
    }
}

/**
 * 選手名簿用の標準ソート（背番号ありを昇順 -> 背番号なしを学年・名前順）
 */
fun List<Player>.sortedForRoster(): List<Player> {
    return sortedWith(
        compareBy<Player>(
            { !it.hasUniformNumber },
            { if (it.hasUniformNumber) it.defaultUniformNumber else Int.MAX_VALUE },
            { it.gradeSortRank() },
            { it.name },
            { it.id }
        )
    )
}
