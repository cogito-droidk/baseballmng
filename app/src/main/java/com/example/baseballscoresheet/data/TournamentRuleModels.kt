package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

/**
 * 大会・試合の球種／人数フォーマット。
 * GameSetupScreen の formatType (0: 通常9人, 1: Tボール10人, 2: トスボール10人) に対応する。
 */
@Serializable
enum class TournamentBallFormat(
    val label: String,
    val shortLabel: String,
    val formatType: Int
) {
    STANDARD("通常（9人制）", "通常(9人)", 0),
    TEE_BALL("Tボール（10人制）", "Tボール", 1),
    TOSS_BALL("トスボール（10人制）", "トスボール", 2);

    val isTeeBall: Boolean get() = this == TEE_BALL
    val isTossBall: Boolean get() = this == TOSS_BALL

    companion object {
        fun fromFormatType(formatType: Int): TournamentBallFormat = when (formatType) {
            1 -> TEE_BALL
            2 -> TOSS_BALL
            else -> STANDARD
        }
    }
}

/**
 * 大会・試合の打順ルール（通常 / DH制 / 全員打ち）。
 */
@Serializable
enum class TournamentBattingOrderRule(
    val label: String,
    val shortLabel: String
) {
    STANDARD("通常（DHなし）", "通常"),
    DH("DH制（指名打者）", "DH制"),
    ALL_BAT("全員打ち", "全員打ち")
}

/**
 * 大会・試合のタイブレーク既定方式。
 */
@Serializable
enum class TournamentTieBreakerDefault(
    val label: String,
    val shortLabel: String
) {
    NONE("なし（引き分け・抽選）", "TBなし"),
    NO_OUT_FIRST_SECOND("無死一・二塁（標準）", "無死一・二塁"),
    ONE_OUT_BASES_LOADED("一死満塁", "一死満塁")
}

/**
 * 点差コールド規定の1段階（例: 3回終了時に10点差以上）。
 */
@Serializable
data class MercyRuleCondition(
    val inning: Int,
    val runDiff: Int
)

/**
 * 学童・少年野球で頻出のコールド規定プリセット。
 */
object MercyRulePresets {
    val GAKUDO_3_10_4_7 = listOf(MercyRuleCondition(3, 10), MercyRuleCondition(4, 7))
    val GAKUDO_3_10_5_7 = listOf(MercyRuleCondition(3, 10), MercyRuleCondition(5, 7))
    val STANDARD_5_7 = listOf(MercyRuleCondition(5, 7))

    val ALL: List<Pair<String, List<MercyRuleCondition>>> = listOf(
        "3回10点差・4回7点差" to GAKUDO_3_10_4_7,
        "3回10点差・5回7点差" to GAKUDO_3_10_5_7,
        "5回7点差" to STANDARD_5_7
    )
}

/**
 * 大会マスタに紐づく標準ルール一式。
 * すべてのプロパティにデフォルト値を持ち、過去バージョンの JSON との後方互換性を維持する。
 */
@Serializable
data class TournamentRuleConfig(
    val tournamentName: String = "",
    val maxInnings: Int = DEFAULT_MAX_INNINGS,
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
    val noNewInningMinutes: Int? = null,
    val pitchLimitWarning: Int = DEFAULT_PITCH_LIMIT_WARNING,
    val pitchLimitMax: Int = DEFAULT_PITCH_LIMIT_MAX,
    val changeRule5RunsEnabled: Boolean = false,
    val changeRuleRunsLimit: Int? = null,
    val batterAroundChangeEnabled: Boolean = false,
    val battingOrderRule: TournamentBattingOrderRule = TournamentBattingOrderRule.STANDARD,
    val ballFormat: TournamentBallFormat = TournamentBallFormat.STANDARD,
    val tieBreakerDefault: TournamentTieBreakerDefault = TournamentTieBreakerDefault.NONE,
    val mercyRules: List<MercyRuleCondition> = emptyList()
) {
    val effectiveChangeRuleRunsLimit: Int?
        get() = changeRuleRunsLimit?.takeIf { it > 0 } ?: if (changeRule5RunsEnabled) 5 else null

    companion object {
        const val DEFAULT_MAX_INNINGS = 7
        const val DEFAULT_DURATION_MINUTES = 90
        const val DEFAULT_PITCH_LIMIT_WARNING = 60
        const val DEFAULT_PITCH_LIMIT_MAX = 70
        const val MIN_INNINGS = 1
        const val MAX_INNINGS = 15
        const val MIN_DURATION_MINUTES = 10
        const val MAX_DURATION_MINUTES = 300
        const val MIN_NO_NEW_INNING_MINUTES = 5
        const val MAX_PITCH_LIMIT = 200
        const val MAX_CHANGE_RULE_RUNS = 20
    }
}

/**
 * 大会ルール作成用の定番プリセット定義。
 */
data class TournamentRulePreset(
    val id: String,
    val displayName: String,
    val defaultTournamentName: String,
    val description: String,
    val rule: TournamentRuleConfig
)

/**
 * 少年野球〜中学・オープン戦でよく使われる定番大会ルールプリセット集。
 */
object TournamentRulePresets {
    val ALL: List<TournamentRulePreset> = listOf(
        TournamentRulePreset(
            id = "all_japan_gakudo",
            displayName = "全日本学童標準（6回・70球）",
            defaultTournamentName = "全日本学童大会",
            description = "6回・90分（新イニング80分）・球数60/70・無死一二塁TB",
            rule = TournamentRuleConfig(
                tournamentName = "全日本学童大会",
                maxInnings = 6,
                durationMinutes = 90,
                noNewInningMinutes = 80,
                pitchLimitWarning = 60,
                pitchLimitMax = 70,
                changeRule5RunsEnabled = false,
                changeRuleRunsLimit = null,
                battingOrderRule = TournamentBattingOrderRule.STANDARD,
                ballFormat = TournamentBallFormat.STANDARD,
                tieBreakerDefault = TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND
            )
        ),
        TournamentRulePreset(
            id = "lower_grade_5runs",
            displayName = "低学年ルール（5回・5点チェンジ）",
            defaultTournamentName = "低学年大会",
            description = "5回・60分（新イニング50分）・球数40/50・5点交代・全員打ち",
            rule = TournamentRuleConfig(
                tournamentName = "低学年大会",
                maxInnings = 5,
                durationMinutes = 60,
                noNewInningMinutes = 50,
                pitchLimitWarning = 40,
                pitchLimitMax = 50,
                changeRule5RunsEnabled = true,
                changeRuleRunsLimit = 5,
                battingOrderRule = TournamentBattingOrderRule.ALL_BAT,
                ballFormat = TournamentBallFormat.STANDARD,
                tieBreakerDefault = TournamentTieBreakerDefault.ONE_OUT_BASES_LOADED
            )
        ),
        TournamentRulePreset(
            id = "junior_high_standard",
            displayName = "中学野球標準（7回・80球）",
            defaultTournamentName = "中学大会",
            description = "7回・100分（新イニング90分）・球数70/80・無死一二塁TB",
            rule = TournamentRuleConfig(
                tournamentName = "中学大会",
                maxInnings = 7,
                durationMinutes = 100,
                noNewInningMinutes = 90,
                pitchLimitWarning = 70,
                pitchLimitMax = 80,
                changeRule5RunsEnabled = false,
                changeRuleRunsLimit = null,
                battingOrderRule = TournamentBattingOrderRule.STANDARD,
                ballFormat = TournamentBallFormat.STANDARD,
                tieBreakerDefault = TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND
            )
        ),
        TournamentRulePreset(
            id = "tee_ball_tournament",
            displayName = "Tボール大会（5回・全員打ち）",
            defaultTournamentName = "Tボール大会",
            description = "5回・50分・Tボール10人制・5点交代・全員打ち",
            rule = TournamentRuleConfig(
                tournamentName = "Tボール大会",
                maxInnings = 5,
                durationMinutes = 50,
                noNewInningMinutes = null,
                pitchLimitWarning = 0,
                pitchLimitMax = 0,
                changeRule5RunsEnabled = true,
                changeRuleRunsLimit = 5,
                battingOrderRule = TournamentBattingOrderRule.ALL_BAT,
                ballFormat = TournamentBallFormat.TEE_BALL,
                tieBreakerDefault = TournamentTieBreakerDefault.NONE
            )
        ),
        TournamentRulePreset(
            id = "toss_ball_tournament",
            displayName = "トスボール大会（5回・全員打ち）",
            defaultTournamentName = "トスボール大会",
            description = "5回・50分・トスボール10人制・5点交代・全員打ち",
            rule = TournamentRuleConfig(
                tournamentName = "トスボール大会",
                maxInnings = 5,
                durationMinutes = 50,
                noNewInningMinutes = null,
                pitchLimitWarning = 0,
                pitchLimitMax = 0,
                changeRule5RunsEnabled = true,
                changeRuleRunsLimit = 5,
                battingOrderRule = TournamentBattingOrderRule.ALL_BAT,
                ballFormat = TournamentBallFormat.TOSS_BALL,
                tieBreakerDefault = TournamentTieBreakerDefault.NONE
            )
        ),
        TournamentRulePreset(
            id = "practice_match_dh",
            displayName = "練習試合（7回・DH制）",
            defaultTournamentName = "練習試合",
            description = "7回・90分・球数60/70・DH制・タイブレークなし",
            rule = TournamentRuleConfig(
                tournamentName = "練習試合",
                maxInnings = 7,
                durationMinutes = 90,
                noNewInningMinutes = null,
                pitchLimitWarning = 60,
                pitchLimitMax = 70,
                changeRule5RunsEnabled = false,
                battingOrderRule = TournamentBattingOrderRule.DH,
                ballFormat = TournamentBallFormat.STANDARD,
                tieBreakerDefault = TournamentTieBreakerDefault.NONE
            )
        )
    )

    fun findById(id: String): TournamentRulePreset? = ALL.find { it.id == id }
}
