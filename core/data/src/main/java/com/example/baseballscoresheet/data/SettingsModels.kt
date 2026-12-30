package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class AppThemeColor(val label: String) {
    GREEN("グラウンドグリーン"),
    NAVY("ネイビーブルー"),
    CRIMSON("クリムゾンレッド"),
    ROYAL_BLUE("ロイヤルブルー"),
    AMBER("アンバーオレンジ"),
    SLATE("スレートグレー")
}

@Serializable
enum class UmpireVoiceStyle(val label: String, val description: String) {
    ENERGETIC("熱血・はっきり", "低めで力強く、コールごとに抑揚をつけた発声"),
    CALM("落ち着き・標準", "聞き取りやすい標準的なトーン"),
    FAST("テンポ重視", "試合進行に合わせて少し速めに発声")
}

@Serializable
data class ScorebookSymbols(
    // 投球記号
    val ball: String = "●",
    val calledStrike: String = "○",
    val swingingStrike: String = "×",
    val foul: String = "△",
    val buntSwingStrike: String = "◎",
    val buntFoul: String = "◬",

    // 打撃結果・三振・四死球
    val strikeoutSwinging: String = "SO",
    val strikeoutLooking: String = "K",
    val droppedThirdStrike: String = "振K",
    val threeBuntStrikeout: String = "◆K",
    val walk: String = "B",
    val intentionalWalk: String = "B'",
    val hitByPitch: String = "DB",
    val sacrificeBunt: String = "◇",
    val sacrificeBuntFail: String = "◆",
    val sacrificeFly: String = "◇",
    val singleHit: String = "／",
    val doubleHit: String = "＝",
    val tripleHit: String = "≡",
    val homeRun: String = "HR",
    val runningHomeRun: String = "RH",
    val buntHit: String = "BH",
    val texasHit: String = "T",

    // 走塁・守備・特殊プレイ
    val stolenBase: String = "S",
    val caughtStealing: String = "CS",
    val doubleSteal: String = "DS",
    val wildPitch: String = "WP",
    val passedBall: String = "PB",
    val balk: String = "BK",
    val ballDead: String = "BD",
    val pickoff: String = "ケ",
    val touchOut: String = "T.O",
    val forceOut: String = "F.O",
    val doublePlay: String = "DP",
    val triplePlay: String = "TP",
    val fieldersChoice: String = "FC",
    val error: String = "E",
    val interference: String = "IF",
    val illegalPlay: String = "IP",
    val obstruction: String = "OB",

    // 交代
    val pinchHitter: String = "PH",
    val pinchRunner: String = "PR",
    val pitcherChange: String = "P"
)

@Serializable
enum class CustomMetricTarget(val label: String) {
    BATTER("打撃"),
    PITCHER("投球")
}

@Serializable
enum class CustomMetricFormat(val label: String) {
    RATE3(".000"),
    DECIMAL2("0.00"),
    DECIMAL1("0.0"),
    PERCENT1("0.0%"),
    INTEGER("整数")
}

@Serializable
data class CustomStatsMetric(
    val id: Long,
    val name: String,
    val target: CustomMetricTarget,
    val formula: String,
    val format: CustomMetricFormat = CustomMetricFormat.DECIMAL2,
    val higherIsBetter: Boolean = true
)

@Serializable
enum class ScoreInputMode(val label: String, val description: String) {
    SIMPLE("かんたん", "打球方向を任意スキップし、最小タップで素早く記録"),
    STANDARD("標準", "打球種別を常時表示し、詳細オプションは折りたたみ"),
    DETAIL("詳細", "打球種別・落下位置・バント安打・はじき・カバーを最初から展開")
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeColor: AppThemeColor = AppThemeColor.GREEN,
    val useRefinedUi: Boolean = false,
    val defaultSheetInnings: Int = DEFAULT_SHEET_INNINGS,
    val scorebookSymbols: ScorebookSymbols = ScorebookSymbols(),
    val defaultStatsPeriod: String = "THIS_FISCAL_YEAR",
    val defaultStatsCustomStart: String = "",
    val defaultStatsCustomEnd: String = "",
    val customStatsMetrics: List<CustomStatsMetric> = emptyList(),
    val statsHiddenSummaryKeys: List<String> = emptyList(),
    val statsHiddenBattingKeys: List<String> = emptyList(),
    val statsHiddenPitchingKeys: List<String> = emptyList(),
    val practiceAnalyticsExcludedMenus: List<String> = emptyList(),
    val practiceAnalyticsExcludedCategories: List<String> = listOf("休憩"),
    val umpireVoiceName: String = "",
    val umpireVoiceStyle: UmpireVoiceStyle = UmpireVoiceStyle.ENERGETIC,
    val savedLocations: List<String> = emptyList(),
    val savedTournaments: List<String> = emptyList(),
    val tournamentRules: List<TournamentRuleConfig> = emptyList(),
    val statsQualifiedPaFactor: Double = DEFAULT_QUALIFIED_PA_FACTOR,
    val statsQualifiedInningsFactor: Double = DEFAULT_QUALIFIED_INNINGS_FACTOR,
    val autoCheckAppUpdate: Boolean = true,
    val scoreInputMode: ScoreInputMode = ScoreInputMode.STANDARD,
    val scoreVibrationEnabled: Boolean = true,
    val scoreVolumeKeyEnabled: Boolean = false,
    val customTeamQuestTargets: Map<String, Int> = emptyMap(),
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String = "",
    val autoBackupFolderLabel: String = "",
    val autoBackupLastSyncedAt: Long = 0L,
    val autoBackupLastError: String = "",
    val autoBackupPromptDismissed: Boolean = false
) {
    companion object {
        const val DEFAULT_SHEET_INNINGS = 7
        val SHEET_INNING_OPTIONS = listOf(5, 6, 7, 9, 12)
        const val DEFAULT_QUALIFIED_PA_FACTOR = 1.0
        const val DEFAULT_QUALIFIED_INNINGS_FACTOR = 1.0
        const val MIN_QUALIFIED_FACTOR = 0.1
        const val MAX_QUALIFIED_FACTOR = 5.0

        fun clampQualificationFactor(value: Double): Double =
            if (value.isNaN() || value.isInfinite()) {
                DEFAULT_QUALIFIED_PA_FACTOR
            } else {
                value.coerceIn(MIN_QUALIFIED_FACTOR, MAX_QUALIFIED_FACTOR)
            }
    }
}
