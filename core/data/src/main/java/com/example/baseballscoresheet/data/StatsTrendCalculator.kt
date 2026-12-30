package com.example.baseballscoresheet.data

import java.util.Calendar

/**
 * 個人成績の直近トレンド（通算ベースライン vs 直近N試合）および
 * 少年野球向けポジティブ限定調子マークを算出する純粋ロジック。
 */
object StatsTrendCalculator {

    const val DEFAULT_RECENT_WINDOW_GAMES = 5
    val WINDOW_OPTIONS: List<Int> = listOf(3, 5, 7)

    private const val MIN_BATTER_BASELINE_AB = 5
    private const val MIN_BATTER_RECENT_AB = 3
    private const val MIN_PITCHER_BASELINE_OUTS = 9
    private const val MIN_PITCHER_RECENT_OUTS = 3

    private const val AVG_THRESHOLD = 0.040
    private const val OPS_THRESHOLD = 0.100
    private const val OBP_THRESHOLD = 0.040
    private const val ERA_THRESHOLD = 1.00
    private const val WHIP_THRESHOLD = 0.30

    private const val RED_HOT_AVG_DELTA = 0.080
    private const val RED_HOT_OPS_DELTA = 0.180
    private const val RED_HOT_RECENT_AVG = 0.400
    private const val RED_HOT_ERA_IMPROVEMENT = 2.00

    private const val EPSILON = 1e-9

    fun calculate(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        filter: StatsFilterConfig,
        recentWindowGames: Int = DEFAULT_RECENT_WINDOW_GAMES,
        referenceDate: Calendar = Calendar.getInstance(),
        currentSeason: TeamSeason? = null
    ): StatsTrendSnapshot {
        val window = recentWindowGames.coerceAtLeast(1)
        val baselineFilter = filter.copy(recentGamesLimit = null)
        val recentFilter = filter.copy(recentGamesLimit = window)

        val baselineSnapshot = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = pitchRecords,
            filter = baselineFilter,
            referenceDate = referenceDate,
            currentSeason = currentSeason
        )
        val recentSnapshot = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = pitchRecords,
            filter = recentFilter,
            referenceDate = referenceDate,
            currentSeason = currentSeason
        )

        val recentBattersById = recentSnapshot.batters.associateBy { it.playerId }
        val batterTrends = buildMap {
            baselineSnapshot.batters.forEach { baseline ->
                val recent = recentBattersById[baseline.playerId] ?: return@forEach
                if (baseline.ab < MIN_BATTER_BASELINE_AB || recent.ab < MIN_BATTER_RECENT_AB) {
                    return@forEach
                }

                val avgTrend = buildHigherBetterTrend(
                    metricLabel = "打率",
                    baselineValue = baseline.avg,
                    recentValue = recent.avg,
                    threshold = AVG_THRESHOLD,
                    formatter = StatsFormatter::rate3,
                    recentGameCount = recent.games,
                    sampleSize = recent.ab
                )
                val opsTrend = buildHigherBetterTrend(
                    metricLabel = "OPS",
                    baselineValue = baseline.ops,
                    recentValue = recent.ops,
                    threshold = OPS_THRESHOLD,
                    formatter = StatsFormatter::rate3,
                    recentGameCount = recent.games,
                    sampleSize = recent.ab
                )
                val obpTrend = buildHigherBetterTrend(
                    metricLabel = "出塁率",
                    baselineValue = baseline.obp,
                    recentValue = recent.obp,
                    threshold = OBP_THRESHOLD,
                    formatter = StatsFormatter::rate3,
                    recentGameCount = recent.games,
                    sampleSize = recent.ab
                )

                val primaryTrend = selectPrimaryTrend(listOfNotNull(avgTrend, opsTrend, obpTrend))
                    ?: return@forEach

                put(
                    baseline.playerId,
                    BatterTrendSummary(
                        playerId = baseline.playerId,
                        recentWindowGames = window,
                        avgTrend = avgTrend,
                        opsTrend = opsTrend,
                        obpTrend = obpTrend,
                        primaryTrend = primaryTrend
                    )
                )
            }
        }

        val recentPitchersById = recentSnapshot.pitchers.associateBy { it.playerId }
        val pitcherTrends = buildMap {
            baselineSnapshot.pitchers.forEach { baseline ->
                val recent = recentPitchersById[baseline.playerId] ?: return@forEach
                if (baseline.outsRecorded < MIN_PITCHER_BASELINE_OUTS ||
                    recent.outsRecorded < MIN_PITCHER_RECENT_OUTS
                ) {
                    return@forEach
                }

                val eraScale = filter.baseInnings.coerceAtLeast(1).toDouble() / 7.0
                val eraTrend = buildLowerBetterTrend(
                    metricLabel = "防御率",
                    baselineValue = baseline.era,
                    recentValue = recent.era,
                    threshold = ERA_THRESHOLD * eraScale,
                    formatter = StatsFormatter::decimal2,
                    recentGameCount = recent.games,
                    sampleSize = recent.outsRecorded
                )
                val whipTrend = buildLowerBetterTrend(
                    metricLabel = "WHIP",
                    baselineValue = baseline.whip,
                    recentValue = recent.whip,
                    threshold = WHIP_THRESHOLD,
                    formatter = StatsFormatter::decimal2,
                    recentGameCount = recent.games,
                    sampleSize = recent.outsRecorded
                )

                val primaryTrend = selectPrimaryTrend(listOfNotNull(eraTrend, whipTrend))
                    ?: return@forEach

                put(
                    baseline.playerId,
                    PitcherTrendSummary(
                        playerId = baseline.playerId,
                        recentWindowGames = window,
                        eraTrend = eraTrend,
                        whipTrend = whipTrend,
                        primaryTrend = primaryTrend
                    )
                )
            }
        }

        return StatsTrendSnapshot(
            recentWindowGames = window,
            batterTrends = batterTrends,
            pitcherTrends = pitcherTrends
        )
    }

    /**
     * 少年野球向けポジティブ限定調子マークを判定する。
     * 不調・絶不調などのネガティブ状態は一切返さない。
     */
    fun resolvePositiveCondition(
        batterTrend: BatterTrendSummary?,
        pitcherTrend: PitcherTrendSummary?,
        baseInnings: Int = 7
    ): PositiveConditionState {
        val avgTrend = batterTrend?.avgTrend
        val opsTrend = batterTrend?.opsTrend
        val eraTrend = pitcherTrend?.eraTrend
        val scaledRedHotEraImprovement = RED_HOT_ERA_IMPROVEMENT * (baseInnings.coerceAtLeast(1).toDouble() / 7.0)

        val isRedHot =
            (avgTrend != null && avgTrend.delta + EPSILON >= RED_HOT_AVG_DELTA) ||
                (opsTrend != null && opsTrend.delta + EPSILON >= RED_HOT_OPS_DELTA) ||
                (avgTrend != null &&
                    avgTrend.direction == TrendDirection.UP &&
                    avgTrend.recentValue + EPSILON >= RED_HOT_RECENT_AVG) ||
                (eraTrend != null &&
                    (eraTrend.baselineValue - eraTrend.recentValue) + EPSILON >= scaledRedHotEraImprovement)

        if (isRedHot) return PositiveConditionState.RED_HOT

        val isGood =
            batterTrend?.primaryTrend?.direction == TrendDirection.UP ||
                pitcherTrend?.primaryTrend?.direction == TrendDirection.UP

        return if (isGood) PositiveConditionState.GOOD else PositiveConditionState.NORMAL
    }

    private fun buildHigherBetterTrend(
        metricLabel: String,
        baselineValue: Double?,
        recentValue: Double?,
        threshold: Double,
        formatter: (Double?) -> String,
        recentGameCount: Int,
        sampleSize: Int
    ): MetricTrend? {
        if (baselineValue == null || recentValue == null) return null
        if (!baselineValue.isFinite() || !recentValue.isFinite()) {
            return null
        }

        val delta = recentValue - baselineValue
        val direction = when {
            delta + EPSILON >= threshold -> TrendDirection.UP
            delta - EPSILON <= -threshold -> TrendDirection.DOWN
            else -> TrendDirection.FLAT
        }

        return MetricTrend(
            metricLabel = metricLabel,
            direction = direction,
            baselineValue = baselineValue,
            recentValue = recentValue,
            delta = delta,
            baselineDisplay = formatter(baselineValue),
            recentDisplay = formatter(recentValue),
            recentGameCount = recentGameCount,
            sampleSize = sampleSize
        )
    }

    private fun buildLowerBetterTrend(
        metricLabel: String,
        baselineValue: Double?,
        recentValue: Double?,
        threshold: Double,
        formatter: (Double?) -> String,
        recentGameCount: Int,
        sampleSize: Int
    ): MetricTrend? {
        if (baselineValue == null || recentValue == null) return null
        if (!baselineValue.isFinite() || !recentValue.isFinite()) {
            return null
        }

        val delta = recentValue - baselineValue
        val direction = when {
            delta - EPSILON <= -threshold -> TrendDirection.UP
            delta + EPSILON >= threshold -> TrendDirection.DOWN
            else -> TrendDirection.FLAT
        }

        return MetricTrend(
            metricLabel = metricLabel,
            direction = direction,
            baselineValue = baselineValue,
            recentValue = recentValue,
            delta = delta,
            baselineDisplay = formatter(baselineValue),
            recentDisplay = formatter(recentValue),
            recentGameCount = recentGameCount,
            sampleSize = sampleSize
        )
    }

    private fun selectPrimaryTrend(candidates: List<MetricTrend>): MetricTrend? {
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { it.direction != TrendDirection.FLAT }
            ?: candidates.firstOrNull()
    }
}
