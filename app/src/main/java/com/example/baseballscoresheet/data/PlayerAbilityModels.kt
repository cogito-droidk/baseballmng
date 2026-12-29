package com.example.baseballscoresheet.data

import kotlin.math.roundToInt

/**
 * 野球ゲーム風の能力ランク（S〜E）。
 */
enum class AbilityGrade(val label: String, val minScore: Int) {
    S("S", 90),
    A("A", 78),
    B("B", 66),
    C("C", 52),
    D("D", 38),
    E("E", 0);

    companion object {
        fun fromScore(score: Int): AbilityGrade {
            return entries.firstOrNull { score >= it.minScore } ?: E
        }
    }
}

/**
 * 6角形レーダーチャート用の選手能力パラメータ（各軸 0..99）。
 */
data class PlayerRadarParams(
    val contact: Int,
    val power: Int,
    val speed: Int,
    val eye: Int,
    val defense: Int,
    val pitchingOrContribution: Int,
    val isPitcherAxis: Boolean,
    val isLowSample: Boolean = false,
    val samplePlateAppearances: Int = 0
) {
    val overallScore: Int
        get() = ((contact + power + speed + eye + defense + pitchingOrContribution) / 6.0)
            .roundToInt()
            .coerceIn(0, 99)

    val overallGrade: AbilityGrade
        get() = AbilityGrade.fromScore(overallScore)

    val axisLabels: List<String>
        get() = listOf(
            "ミート",
            "パワー",
            "走力",
            "選球眼",
            "守備",
            if (isPitcherAxis) "投手力" else "貢献度"
        )

    val axisValues: List<Int>
        get() = listOf(
            contact.coerceIn(0, 99),
            power.coerceIn(0, 99),
            speed.coerceIn(0, 99),
            eye.coerceIn(0, 99),
            defense.coerceIn(0, 99),
            pitchingOrContribution.coerceIn(0, 99)
        )

    val axisGrades: List<AbilityGrade>
        get() = axisValues.map { AbilityGrade.fromScore(it) }
}

/**
 * 特殊能力バッジの5カテゴリ。
 */
enum class SpecialBadgeCategory(val label: String) {
    BATTING("打撃"),
    RUNNING_SMALL_BALL("走塁・小技"),
    PITCHING("投手"),
    DEFENSE_BATTERY("守備・バッテリー"),
    EFFORT_MILESTONE("努力・成長・記念")
}

/**
 * 特殊能力バッジのティア（銅・銀・金）。
 */
enum class BadgeTier(val label: String, val rank: Int) {
    BRONZE("銅", 1),
    SILVER("銀", 2),
    GOLD("金", 3)
}

/**
 * 選手能力および特殊能力バッジ評価のための集計済み入力データ。
 */
data class PlayerAbilityInput(
    val player: Player,
    val batterStats: BatterStats? = null,
    val pitcherStats: PitcherStats? = null,
    val gamesPlayed: Int = 0,
    val multiHitGames: Int = 0,
    val threeHitGames: Int = 0,
    val maxHitStreak: Int = 0,
    val basesLoadedHits: Int = 0,
    val twoOutHits: Int = 0,
    val leadoffHits: Int = 0,
    val goAheadOrTieHits: Int = 0,
    val walkOffHits: Int = 0,
    val pinchHits: Int = 0,
    val infieldHits: Int = 0,
    val pullHits: Int = 0,
    val oppositeHits: Int = 0,
    val centerHits: Int = 0,
    val completeGames: Int = 0,
    val shutouts: Int = 0,
    val scorelessStarts: Int = 0,
    val scorelessReliefGames: Int = 0,
    val saveLikeGames: Int = 0,
    val pinchEscapeCount: Int = 0,
    val positionsPlayed: Set<String> = emptySet(),
    val infieldGames: Int = 0,
    val outfieldGames: Int = 0,
    val defensiveErrors: Int = 0,
    val errorlessGames: Int = 0,
    val maxErrorlessStreak: Int = 0,
    val assists: Int = 0,
    val outfieldAssists: Int = 0,
    val doublePlays: Int = 0,
    val catcherGames: Int = 0,
    val caughtStealingAssists: Int = 0,
    val catcherPassedBalls: Int = 0,
    val attendanceCount: Int = 0,
    val attendanceTotalEvents: Int = 0,
    val attendanceRate: Double = 0.0,
    val isRisingTrend: Boolean = false,
    val seasonGamesTotal: Int = 0,
    val baseInnings: Int = 7,
    val weightedCounts: WeightedBatterCounts? = null,
    val lowerOrderPrior: LowerOrderPrior? = null,
    val runningAbilityBonus: Int = 0
) {
    val extraBaseHits: Int
        get() = (batterStats?.doubles ?: 0) +
            (batterStats?.triples ?: 0) +
            (batterStats?.homeRuns ?: 0)
}

/**
 * 特殊能力バッジの宣言的定義。
 */
data class SpecialBadgeDefinition(
    val id: String,
    val name: String,
    val category: SpecialBadgeCategory,
    val tier: BadgeTier,
    val description: String,
    val conditionSummary: String,
    val targetValue: Double,
    val unit: String,
    val lowerIsBetter: Boolean = false,
    val isNegative: Boolean = false,
    val improvementAdvice: String = "",
    val minSampleEvaluator: ((PlayerAbilityInput) -> Boolean)? = null,
    val evaluator: (PlayerAbilityInput) -> Double
)

/**
 * 評価済みの特殊能力バッジ。
 */
data class EvaluatedSpecialBadge(
    val definition: SpecialBadgeDefinition,
    val isUnlocked: Boolean,
    val currentValue: Double,
    val progressRatio: Float,
    val nextHint: String?
)

/**
 * 選手の能力プロフィール（レーダー値・全評価バッジ・獲得済み・次目標ヒント・任意表示の課題能力）。
 */
data class PlayerAbilityProfile(
    val player: Player,
    val radar: PlayerRadarParams,
    val badges: List<EvaluatedSpecialBadge>,
    val unlockedBadges: List<EvaluatedSpecialBadge>,
    val nextGoalHints: List<EvaluatedSpecialBadge>,
    val negativeBadges: List<EvaluatedSpecialBadge> = emptyList(),
    val unlockedNegativeBadges: List<EvaluatedSpecialBadge> = emptyList()
)
