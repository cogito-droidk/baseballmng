package com.example.baseballscoresheet.data

/**
 * 成績トレンドの方向（通算ベースラインと直近N試合の比較）。
 */
enum class TrendDirection {
    UP,
    FLAT,
    DOWN
}

/**
 * 単一指標（打率・OPS・出塁率・防御率・WHIP等）のトレンド比較結果。
 */
data class MetricTrend(
    val metricLabel: String,
    val direction: TrendDirection,
    val baselineValue: Double,
    val recentValue: Double,
    val delta: Double,
    val baselineDisplay: String,
    val recentDisplay: String,
    val recentGameCount: Int,
    val sampleSize: Int
)

/**
 * 打者1名分の直近トレンドサマリー。
 */
data class BatterTrendSummary(
    val playerId: Long,
    val recentWindowGames: Int,
    val avgTrend: MetricTrend?,
    val opsTrend: MetricTrend?,
    val obpTrend: MetricTrend?,
    val primaryTrend: MetricTrend?
) {
    val allTrends: List<MetricTrend>
        get() = listOfNotNull(avgTrend, opsTrend, obpTrend)
}

/**
 * 投手1名分の直近トレンドサマリー。
 */
data class PitcherTrendSummary(
    val playerId: Long,
    val recentWindowGames: Int,
    val eraTrend: MetricTrend?,
    val whipTrend: MetricTrend?,
    val primaryTrend: MetricTrend?
) {
    val allTrends: List<MetricTrend>
        get() = listOfNotNull(eraTrend, whipTrend)
}

/**
 * チーム全体の個人成績トレンドスナップショット。
 */
data class StatsTrendSnapshot(
    val recentWindowGames: Int,
    val batterTrends: Map<Long, BatterTrendSummary>,
    val pitcherTrends: Map<Long, PitcherTrendSummary>
) {
    companion object {
        fun empty(recentWindowGames: Int = StatsTrendCalculator.DEFAULT_RECENT_WINDOW_GAMES): StatsTrendSnapshot =
            StatsTrendSnapshot(
                recentWindowGames = recentWindowGames,
                batterTrends = emptyMap(),
                pitcherTrends = emptyMap()
            )
    }
}

/**
 * 少年野球向けのポジティブ限定調子マーク状態（不調・絶不調は持たない）。
 */
enum class PositiveConditionState(
    val label: String,
    val emoji: String
) {
    NORMAL("普通", ""),
    GOOD("好調", "✨"),
    RED_HOT("絶好調", "🔥")
}
