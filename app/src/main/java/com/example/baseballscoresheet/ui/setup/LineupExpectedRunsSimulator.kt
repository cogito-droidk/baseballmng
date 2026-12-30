package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.BattingSkillEstimator
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.LowerOrderPrior
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.WeightedBatterCounts
import java.util.Locale
import kotlin.random.Random

/**
 * 打席データ不足時や試算比較時に手動割り当てできる簡易打者タイプ。
 */
enum class BatterProfilePreset(
    val label: String,
    val shortLabel: String,
    val singleRate: Double,
    val doubleRate: Double,
    val tripleRate: Double,
    val homeRunRate: Double,
    val walkRate: Double,
    val stealRate: Double
) {
    SPEED(
        label = "俊足型",
        shortLabel = "俊足",
        singleRate = 0.27,
        doubleRate = 0.04,
        tripleRate = 0.025,
        homeRunRate = 0.005,
        walkRate = 0.13,
        stealRate = 0.22
    ),
    BALANCED(
        label = "バランス型",
        shortLabel = "標準",
        singleRate = 0.21,
        doubleRate = 0.055,
        tripleRate = 0.015,
        homeRunRate = 0.015,
        walkRate = 0.11,
        stealRate = 0.08
    ),
    POWER(
        label = "長打型",
        shortLabel = "長打",
        singleRate = 0.14,
        doubleRate = 0.09,
        tripleRate = 0.02,
        homeRunRate = 0.055,
        walkRate = 0.12,
        stealRate = 0.02
    )
}

enum class BatterProfileSource(val label: String) {
    PLAYER_STATS("実成績"),
    TEAM_AVERAGE("チーム平均"),
    PRESET("プリセット")
}

/**
 * シミュレーション用の1打者あたりの打席結果確率プロファイル。
 */
data class BatterRunProfile(
    val playerId: Long,
    val playerName: String,
    val plateAppearances: Int,
    val singleRate: Double,
    val doubleRate: Double,
    val tripleRate: Double,
    val homeRunRate: Double,
    val walkRate: Double,
    val stealRate: Double,
    val source: BatterProfileSource,
    val preset: BatterProfilePreset? = null
) {
    val outRate: Double
        get() = (1.0 - (singleRate + doubleRate + tripleRate + homeRunRate + walkRate)).coerceAtLeast(0.0)

    val obpEstimate: Double
        get() = (singleRate + doubleRate + tripleRate + homeRunRate + walkRate).coerceIn(0.0, 1.0)

    val slgEstimate: Double
        get() {
            val out = outRate
            val abProb = (1.0 - walkRate).coerceAtLeast(0.01)
            val tb = singleRate + doubleRate * 2.0 + tripleRate * 3.0 + homeRunRate * 4.0
            return if (out >= 0.0) (tb / abProb).coerceIn(0.0, 4.0) else 0.0
        }
}

/**
 * 選手1名分の生打撃集計（PlayClassification 単一ソースで算出）。
 */
data class RawBatterCounts(
    val playerId: Long,
    val pa: Int = 0,
    val singles: Int = 0,
    val doubles: Int = 0,
    val triples: Int = 0,
    val homeRuns: Int = 0,
    val walksAndHbp: Int = 0,
    val stolenBases: Int = 0,
    val weightedPa: Double = pa.toDouble(),
    val weightedSingles: Double = singles.toDouble(),
    val weightedDoubles: Double = doubles.toDouble(),
    val weightedTriples: Double = triples.toDouble(),
    val weightedHomeRuns: Double = homeRuns.toDouble(),
    val weightedWalksAndHbp: Double = walksAndHbp.toDouble(),
    val weightedStolenBases: Double = stolenBases.toDouble(),
    val lowerOrderWeightedPa: Double = 0.0,
    val lowerOrderWeightedSingles: Double = 0.0,
    val lowerOrderWeightedDoubles: Double = 0.0,
    val lowerOrderWeightedTriples: Double = 0.0,
    val lowerOrderWeightedHomeRuns: Double = 0.0,
    val lowerOrderWeightedWalksAndHbp: Double = 0.0,
    val lowerOrderWeightedStolenBases: Double = 0.0,
    val ab: Int = (pa - walksAndHbp).coerceAtLeast(0),
    val weightedAb: Double = (weightedPa - weightedWalksAndHbp).coerceAtLeast(0.0),
    val lowerOrderWeightedAb: Double = (lowerOrderWeightedPa - lowerOrderWeightedWalksAndHbp).coerceAtLeast(0.0)
)

/**
 * 1試合あたりの得点分布（比率 0.0..1.0）。
 */
data class ExpectedRunsDistribution(
    val zero: Double,
    val oneToTwo: Double,
    val threeToFive: Double,
    val sixPlus: Double
)

/**
 * 1イニングの交代ルール設定（大会ルールプリセット連動・手動上書き可）。
 */
data class SimulationRules(
    val runsPerInningLimit: Int? = null,
    val batterAroundChangeEnabled: Boolean = false
)

/**
 * 期待得点シミュレーションの集計結果。
 */
data class ExpectedRunsResult(
    val averageRuns: Double,
    val simulations: Int,
    val innings: Int,
    val distribution: ExpectedRunsDistribution,
    val elapsedMillis: Long,
    val seed: Long,
    val runsPerInningLimit: Int? = null,
    val batterAroundChangeEnabled: Boolean = false,
    val slotContributions: List<Double> = emptyList()
) {
    val onePlusRate: Double get() = (distribution.oneToTwo + distribution.threeToFive + distribution.sixPlus).coerceIn(0.0, 1.0)
    val threePlusRate: Double get() = (distribution.threeToFive + distribution.sixPlus).coerceIn(0.0, 1.0)
    val sixPlusRate: Double get() = distribution.sixPlus.coerceIn(0.0, 1.0)

    fun matchesCondition(
        targetInnings: Int,
        targetRules: SimulationRules
    ): Boolean = innings == targetInnings &&
        runsPerInningLimit == targetRules.runsPerInningLimit &&
        batterAroundChangeEnabled == targetRules.batterAroundChangeEnabled
}

/**
 * 基準(A)と現在案(B)の比較サマリ。
 */
data class ExpectedRunsComparison(
    val baseline: ExpectedRunsResult,
    val candidate: ExpectedRunsResult
) {
    val diffRuns: Double get() = candidate.averageRuns - baseline.averageRuns
    val conditionsMatch: Boolean
        get() = baseline.innings == candidate.innings &&
            baseline.runsPerInningLimit == candidate.runsPerInningLimit &&
            baseline.batterAroundChangeEnabled == candidate.batterAroundChangeEnabled
}

/**
 * ベスト3自動探索でランク付けされた打順候補。
 */
data class RankedLineupCandidate(
    val rank: Int,
    val playerIds: List<Long>,
    val averageRuns: Double,
    val diffFromCurrent: Double,
    val result: ExpectedRunsResult,
    val reason: String
)

/**
 * オフライン純粋計算のモンテカルロ簡易打順期待得点シミュレーター。
 * - 固定シード（デフォルト 42L）により再現性と A/B 比較の安定性を確保。
 * - 打席結果の分類は [PlayClassification] を単一ソースとして参照。
 * - ビットマスクによる塁上表現で 3,000〜5,000 試合試算を 1 秒以内に完了させる。
 */
object LineupExpectedRunsSimulator {
    const val DEFAULT_SIMULATIONS = 10_000
    const val HIGH_SIMULATIONS = 20_000
    const val DEFAULT_INNINGS = 5
    const val DEFAULT_SEED = 42L
    const val MAX_PA_PER_INNING = 60
    const val MIN_PA_FOR_PLAYER_PROFILE = 3
    const val WEIGHT_RECENT_1_TO_10 = BattingSkillEstimator.WEIGHT_RECENT_1_TO_10
    const val WEIGHT_RECENT_11_TO_20 = BattingSkillEstimator.WEIGHT_RECENT_11_TO_20
    const val WEIGHT_OLDER = BattingSkillEstimator.WEIGHT_OLDER
    const val M_ON_BASE = BattingSkillEstimator.M_SIM_ON_BASE
    const val M_EXTRA_BASE = BattingSkillEstimator.M_SIM_EXTRA_BASE
    const val M_STEAL = BattingSkillEstimator.M_SIM_STEAL
    const val MIN_LOWER_ORDER_WEIGHTED_PA = BattingSkillEstimator.MIN_LOWER_ORDER_WEIGHTED_PA

    /**
     * 過去試合の [PitchRecord] 一覧および CSV/手動試合（`Game.manualStats`）から、
     * 共通 [BattingSkillEstimator] を用いて時間減衰付き打撃集計を抽出する。
     */
    fun extractBatterCountsFromRecords(
        pitchRecords: List<PitchRecord>,
        games: List<Game>,
        teamId: Long? = null
    ): Map<Long, RawBatterCounts> {
        return BattingSkillEstimator.aggregateFromRecords(
            pitchRecords = pitchRecords,
            games = games,
            teamId = teamId,
            useTimeDecay = true
        ).mapValues { (_, w) -> w.toRawBatterCounts() }
    }

    /**
     * [BatterStats] から [RawBatterCounts] へ変換する補助関数。
     */
    fun fromBatterStats(stats: List<BatterStats>): Map<Long, RawBatterCounts> {
        return stats.associate { s ->
            s.playerId to RawBatterCounts(
                playerId = s.playerId,
                pa = s.pa,
                singles = s.singles,
                doubles = s.doubles,
                triples = s.triples,
                homeRuns = s.homeRuns,
                walksAndHbp = s.bbAndHbp,
                stolenBases = s.stolenBases
            )
        }
    }

    /**
     * ベイズ平滑化で使用する基準確率 P_基準（下位打線・控え基準）を [BattingSkillEstimator] で算出する。
     */
    fun buildTeamAverageProfile(
        countsMap: Map<Long, RawBatterCounts>,
        teamPlayerIds: Set<Long>? = null
    ): BatterRunProfile {
        val weightedMap = countsMap.mapValues { (_, c) -> c.toWeightedBatterCounts() }
        val prior = BattingSkillEstimator.computeLowerOrderPrior(weightedMap, teamPlayerIds)
        val scopedCounts = if (teamPlayerIds != null) {
            countsMap.filterKeys { it in teamPlayerIds }.values
        } else {
            countsMap.values
        }
        val hasAnyPa = scopedCounts.any { it.weightedPa > 0.0 }
        val paLabelCount = if (prior.lowerOrderWeightedPa >= MIN_LOWER_ORDER_WEIGHTED_PA) {
            prior.lowerOrderWeightedPa.toInt()
        } else if (hasAnyPa) {
            scopedCounts.sumOf { it.pa }
        } else {
            0
        }
        return normalizeProfile(
            BatterRunProfile(
                playerId = -1L,
                playerName = prior.sourceLabel,
                plateAppearances = paLabelCount,
                singleRate = prior.singleRate,
                doubleRate = prior.doubleRate,
                tripleRate = prior.tripleRate,
                homeRunRate = prior.homeRunRate,
                walkRate = prior.walkRate,
                stealRate = prior.stealRate,
                source = BatterProfileSource.TEAM_AVERAGE
            )
        )
    }

    /**
     * 個別選手のシミュレーション用プロファイルを [BattingSkillEstimator.smoothRate] で解決する。
     * 手動プリセット未指定時は 0 打席を含め全選手に連続的なベイズ平滑化を適用する。
     */
    fun resolveBatterProfile(
        playerId: Long,
        playerName: String,
        counts: RawBatterCounts?,
        teamAverage: BatterRunProfile,
        presetOverride: BatterProfilePreset? = null,
        minPa: Int = MIN_PA_FOR_PLAYER_PROFILE
    ): BatterRunProfile {
        if (presetOverride != null) {
            return presetProfile(
                playerId = playerId,
                playerName = playerName,
                plateAppearances = counts?.pa ?: 0,
                preset = presetOverride,
                source = BatterProfileSource.PRESET
            )
        }
        val prior = normalizeProfile(teamAverage)
        val wPa = counts?.weightedPa ?: 0.0
        val wS = counts?.weightedSingles ?: 0.0
        val wD = counts?.weightedDoubles ?: 0.0
        val wT = counts?.weightedTriples ?: 0.0
        val wHr = counts?.weightedHomeRuns ?: 0.0
        val wBb = counts?.weightedWalksAndHbp ?: 0.0
        val wSb = counts?.weightedStolenBases ?: 0.0
        val wReach = wS + wBb

        val smoothedSingle = BattingSkillEstimator.smoothRate(wS, wPa, M_ON_BASE, prior.singleRate)
        val smoothedWalk = BattingSkillEstimator.smoothRate(wBb, wPa, M_ON_BASE, prior.walkRate)
        val smoothedDouble = BattingSkillEstimator.smoothRate(wD, wPa, M_EXTRA_BASE, prior.doubleRate)
        val smoothedTriple = BattingSkillEstimator.smoothRate(wT, wPa, M_EXTRA_BASE, prior.tripleRate)
        val smoothedHr = BattingSkillEstimator.smoothRate(wHr, wPa, M_EXTRA_BASE, prior.homeRunRate)
        val smoothedSteal = BattingSkillEstimator.smoothRate(wSb, wReach, M_STEAL, prior.stealRate)
            .coerceIn(0.0, 0.45)

        val rawPa = counts?.pa ?: 0
        return normalizeProfile(
            BatterRunProfile(
                playerId = playerId,
                playerName = playerName,
                plateAppearances = rawPa,
                singleRate = smoothedSingle,
                doubleRate = smoothedDouble,
                tripleRate = smoothedTriple,
                homeRunRate = smoothedHr,
                walkRate = smoothedWalk,
                stealRate = smoothedSteal,
                source = if (rawPa >= minPa) BatterProfileSource.PLAYER_STATS else BatterProfileSource.TEAM_AVERAGE,
                preset = null
            )
        )
    }

    private fun WeightedBatterCounts.toRawBatterCounts(): RawBatterCounts = RawBatterCounts(
        playerId = playerId,
        pa = rawPa,
        singles = rawSingles,
        doubles = rawDoubles,
        triples = rawTriples,
        homeRuns = rawHomeRuns,
        walksAndHbp = rawWalksAndHbp,
        stolenBases = rawStolenBases,
        weightedPa = weightedPa,
        weightedSingles = weightedSingles,
        weightedDoubles = weightedDoubles,
        weightedTriples = weightedTriples,
        weightedHomeRuns = weightedHomeRuns,
        weightedWalksAndHbp = weightedWalksAndHbp,
        weightedStolenBases = weightedStolenBases,
        lowerOrderWeightedPa = lowerOrderWeightedPa,
        lowerOrderWeightedSingles = lowerOrderWeightedSingles,
        lowerOrderWeightedDoubles = lowerOrderWeightedDoubles,
        lowerOrderWeightedTriples = lowerOrderWeightedTriples,
        lowerOrderWeightedHomeRuns = lowerOrderWeightedHomeRuns,
        lowerOrderWeightedWalksAndHbp = lowerOrderWeightedWalksAndHbp,
        lowerOrderWeightedStolenBases = lowerOrderWeightedStolenBases,
        ab = rawAb,
        weightedAb = weightedAb,
        lowerOrderWeightedAb = lowerOrderWeightedAb
    )

    private fun RawBatterCounts.toWeightedBatterCounts(): WeightedBatterCounts = WeightedBatterCounts(
        playerId = playerId,
        rawPa = pa,
        rawAb = ab,
        rawSingles = singles,
        rawDoubles = doubles,
        rawTriples = triples,
        rawHomeRuns = homeRuns,
        rawWalksAndHbp = walksAndHbp,
        rawStolenBases = stolenBases,
        weightedPa = weightedPa,
        weightedAb = weightedAb,
        weightedSingles = weightedSingles,
        weightedDoubles = weightedDoubles,
        weightedTriples = weightedTriples,
        weightedHomeRuns = weightedHomeRuns,
        weightedWalksAndHbp = weightedWalksAndHbp,
        weightedStolenBases = weightedStolenBases,
        lowerOrderWeightedPa = lowerOrderWeightedPa,
        lowerOrderWeightedAb = lowerOrderWeightedAb,
        lowerOrderWeightedSingles = lowerOrderWeightedSingles,
        lowerOrderWeightedDoubles = lowerOrderWeightedDoubles,
        lowerOrderWeightedTriples = lowerOrderWeightedTriples,
        lowerOrderWeightedHomeRuns = lowerOrderWeightedHomeRuns,
        lowerOrderWeightedWalksAndHbp = lowerOrderWeightedWalksAndHbp,
        lowerOrderWeightedStolenBases = lowerOrderWeightedStolenBases
    )

    fun presetProfile(
        playerId: Long,
        playerName: String,
        plateAppearances: Int,
        preset: BatterProfilePreset,
        source: BatterProfileSource = BatterProfileSource.PRESET
    ): BatterRunProfile {
        return BatterRunProfile(
            playerId = playerId,
            playerName = playerName,
            plateAppearances = plateAppearances,
            singleRate = preset.singleRate,
            doubleRate = preset.doubleRate,
            tripleRate = preset.tripleRate,
            homeRunRate = preset.homeRunRate,
            walkRate = preset.walkRate,
            stealRate = preset.stealRate,
            source = source,
            preset = preset
        )
    }

    /**
     * 固定シードを用いた高速モンテカルロ期待得点シミュレーション。
     * 塁上状態はビットマスクで保持する（1塁=1, 2塁=2, 3塁=4）。
     */
    fun simulate(
        battingOrder: List<BatterRunProfile>,
        innings: Int = DEFAULT_INNINGS,
        simulations: Int = DEFAULT_SIMULATIONS,
        seed: Long = DEFAULT_SEED,
        rules: SimulationRules = SimulationRules()
    ): ExpectedRunsResult {
        val startNanos = System.nanoTime()
        val safeInnings = innings.coerceIn(1, 12)
        val safeSimulations = simulations.coerceIn(100, 20000)

        if (battingOrder.isEmpty()) {
            return ExpectedRunsResult(
                averageRuns = 0.0,
                simulations = safeSimulations,
                innings = safeInnings,
                distribution = ExpectedRunsDistribution(1.0, 0.0, 0.0, 0.0),
                elapsedMillis = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L),
                seed = seed,
                runsPerInningLimit = rules.runsPerInningLimit,
                batterAroundChangeEnabled = rules.batterAroundChangeEnabled,
                slotContributions = emptyList()
            )
        }

        val size = battingOrder.size
        val cSingle = DoubleArray(size)
        val cDouble = DoubleArray(size)
        val cTriple = DoubleArray(size)
        val cHomeRun = DoubleArray(size)
        val cWalk = DoubleArray(size)
        val stealRates = DoubleArray(size)
        for (i in 0 until size) {
            val p = normalizeProfile(battingOrder[i])
            val s = p.singleRate
            val d = s + p.doubleRate
            val t = d + p.tripleRate
            val hr = t + p.homeRunRate
            val w = hr + p.walkRate
            cSingle[i] = s
            cDouble[i] = d
            cTriple[i] = t
            cHomeRun[i] = hr
            cWalk[i] = w.coerceAtMost(1.0)
            stealRates[i] = p.stealRate.coerceIn(0.0, 0.45)
        }

        val random = Random(seed)
        var totalRuns = 0L
        var distZero = 0
        var distOneToTwo = 0
        var distThreeToFive = 0
        var distSixPlus = 0
        val slotRuns = LongArray(size)

        val state = SimArrays(cSingle, cDouble, cTriple, cHomeRun, cWalk, stealRates, size)
        for (sim in 0 until safeSimulations) {
            val gameRuns = simulateGame(state, safeInnings, random, rules, slotRuns)
            totalRuns += gameRuns
            when {
                gameRuns == 0 -> distZero++
                gameRuns <= 2 -> distOneToTwo++
                gameRuns <= 5 -> distThreeToFive++
                else -> distSixPlus++
            }
        }

        val denom = safeSimulations.toDouble()
        val elapsedMillis = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)
        return ExpectedRunsResult(
            averageRuns = totalRuns.toDouble() / denom,
            simulations = safeSimulations,
            innings = safeInnings,
            distribution = ExpectedRunsDistribution(
                zero = distZero / denom,
                oneToTwo = distOneToTwo / denom,
                threeToFive = distThreeToFive / denom,
                sixPlus = distSixPlus / denom
            ),
            elapsedMillis = elapsedMillis,
            seed = seed,
            runsPerInningLimit = rules.runsPerInningLimit,
            batterAroundChangeEnabled = rules.batterAroundChangeEnabled,
            slotContributions = slotRuns.map { it.toDouble() / denom }
        )
    }

    /**
     * 現在のスタメン候補から様々な打順パターンを2段階試算し、期待得点の上位3つを返す。
     * - [lockedSlotIndices] に含まれるスロットは固定し、残り枠のみを並び替えて探索する。
     */
    fun findBestLineups(
        battingOrder: List<BatterRunProfile>,
        innings: Int = DEFAULT_INNINGS,
        candidateCount: Int = 200,
        evalSimulations: Int = 2_000,
        finalSimulations: Int = DEFAULT_SIMULATIONS,
        seed: Long = DEFAULT_SEED,
        rules: SimulationRules = SimulationRules(),
        lockedSlotIndices: Set<Int> = emptySet(),
        onProgress: (phase: String, current: Int, total: Int) -> Unit = { _, _, _ -> }
    ): List<RankedLineupCandidate> {
        if (battingOrder.size < 2) return emptyList()
        val validLocks = lockedSlotIndices.filter { it in battingOrder.indices }.toSet()
        val unlockedIndices = battingOrder.indices.filter { it !in validLocks }
        val safeCandidates = candidateCount.coerceIn(10, 1_000)
        val safeEval = evalSimulations.coerceIn(100, 5_000)
        val safeFinal = finalSimulations.coerceIn(safeEval, 20_000)
        val targetCandidateCount = cappedFactorial(unlockedIndices.size, safeCandidates)

        val currentResult = simulate(
            battingOrder = battingOrder,
            innings = innings,
            simulations = safeFinal,
            seed = seed,
            rules = rules
        )
        val baselineAvg = currentResult.averageRuns

        if (unlockedIndices.size < 2) {
            return listOf(
                RankedLineupCandidate(
                    rank = 1,
                    playerIds = battingOrder.map { it.playerId },
                    averageRuns = currentResult.averageRuns,
                    diffFromCurrent = 0.0,
                    result = currentResult,
                    reason = "固定枠が多いため現在の打順をそのまま評価しました"
                )
            )
        }

        val rng = Random(seed xor 0x5A5A5A5AL)
        val seen = linkedSetOf<List<String>>()
        val candidateOrders = mutableListOf<List<BatterRunProfile>>()

        fun applyWithLocks(unlockedPerm: List<BatterRunProfile>): List<BatterRunProfile> {
            val out = battingOrder.toMutableList()
            unlockedIndices.forEachIndexed { pos, slotIdx ->
                out[slotIdx] = unlockedPerm[pos]
            }
            return out
        }

        fun addCandidate(order: List<BatterRunProfile>) {
            val key = order.map { "${it.playerId}:${it.singleRate}:${it.doubleRate}:${it.homeRunRate}:${it.walkRate}" }
            if (seen.add(key)) {
                candidateOrders.add(order)
            }
        }

        val unlockedPool = unlockedIndices.map { battingOrder[it] }

        // 1. 現在打順＋セオリー系ヒューリスティック候補（固定枠は保持）
        addCandidate(battingOrder)
        addCandidate(applyWithLocks(unlockedPool.sortedByDescending { it.singleRate + it.doubleRate + it.tripleRate + it.homeRunRate + it.walkRate }))
        addCandidate(applyWithLocks(unlockedPool.sortedByDescending { it.doubleRate * 2.0 + it.tripleRate * 3.0 + it.homeRunRate * 4.0 + it.singleRate }))
        val byObpIdx = unlockedPool.indices.sortedByDescending { idx ->
            val p = unlockedPool[idx]
            p.singleRate + p.doubleRate + p.tripleRate + p.homeRunRate + p.walkRate + p.stealRate * 0.2
        }
        if (byObpIdx.size >= 4) {
            val top2Idx = byObpIdx.take(2)
            val top2Set = top2Idx.toSet()
            val byPowerIdx = unlockedPool.indices
                .filter { it !in top2Set }
                .sortedByDescending { idx ->
                    val p = unlockedPool[idx]
                    p.homeRunRate * 4.0 + p.tripleRate * 3.0 + p.doubleRate * 2.0
                }
            val middleIdx = byPowerIdx.take(3)
            val usedSet = top2Set + middleIdx.toSet()
            val restIdx = unlockedPool.indices.filter { it !in usedSet }
            val reordered = (top2Idx + middleIdx + restIdx).map { unlockedPool[it] }
            addCandidate(applyWithLocks(reordered))
        }

        // 2. ランダムシャッフル＋局所スワップで多様性を確保（固定枠は動かさない）
        var attempts = 0
        val maxAttempts = targetCandidateCount * 4
        while (candidateOrders.size < targetCandidateCount && attempts < maxAttempts) {
            attempts++
            val nextOrder = if (attempts % 3 == 0 && candidateOrders.size >= 2) {
                val base = candidateOrders[rng.nextInt(candidateOrders.size)].toMutableList()
                val i = unlockedIndices[rng.nextInt(unlockedIndices.size)]
                val j = unlockedIndices[rng.nextInt(unlockedIndices.size)]
                if (i != j) {
                    val tmp = base[i]
                    base[i] = base[j]
                    base[j] = tmp
                }
                base
            } else {
                applyWithLocks(unlockedPool.shuffled(rng))
            }
            addCandidate(nextOrder)
        }

        // 第1段階: スクリーニング評価
        val totalScreen = candidateOrders.size
        val screenPhase = "${totalScreen}通りをスクリーニング中..."
        val screenedAll = candidateOrders.mapIndexed { idx, order ->
            onProgress(screenPhase, idx + 1, totalScreen)
            order to simulate(order, innings = innings, simulations = safeEval, seed = seed, rules = rules).averageRuns
        }
        val currentKey = battingOrder.map { it.playerId }
        val topScreened = screenedAll.sortedByDescending { it.second }.take(12)
        val screened = if (topScreened.any { (order, _) -> order.map { it.playerId } == currentKey }) {
            topScreened
        } else {
            val currentEntry = screenedAll.firstOrNull { (order, _) -> order.map { it.playerId } == currentKey }
            if (currentEntry != null) topScreened.dropLast(1) + currentEntry else topScreened
        }

        // 第2段階: 上位12案を精密再評価
        val totalFinal = screened.size
        val finalPhase = "上位${totalFinal}案を精密評価中..."
        val finalRanked = screened.mapIndexed { idx, (order, _) ->
            onProgress(finalPhase, idx + 1, totalFinal)
            val res = simulate(order, innings = innings, simulations = safeFinal, seed = seed, rules = rules)
            order to res
        }.sortedByDescending { it.second.averageRuns }.take(3)

        return finalRanked.mapIndexed { idx, (order, res) ->
            RankedLineupCandidate(
                rank = idx + 1,
                playerIds = order.map { it.playerId },
                averageRuns = res.averageRuns,
                diffFromCurrent = res.averageRuns - baselineAvg,
                result = res,
                reason = buildCandidateReason(idx, order)
            )
        }
    }

    private fun buildCandidateReason(rankIdx: Int, order: List<BatterRunProfile>): String {
        val topObp = order.take(2).maxOfOrNull { it.singleRate + it.doubleRate + it.tripleRate + it.homeRunRate + it.walkRate } ?: 0.0
        val midSlugging = if (order.size >= 4) {
            order.subList(2, minOf(5, order.size)).maxOfOrNull { it.homeRunRate * 3.0 + it.tripleRate * 2.0 + it.doubleRate } ?: 0.0
        } else {
            0.0
        }
        return when {
            rankIdx == 0 && topObp >= 0.35 -> "出塁率の高い上位から中軸へつなぎ、得点力を最大化"
            midSlugging >= 0.15 -> "中軸に長打力のある選手を並べた一撃重視の並び"
            else -> "現在のメンバーで得点期待値が高い上位組み合わせ"
        }
    }

    private class SimArrays(
        val cSingle: DoubleArray,
        val cDouble: DoubleArray,
        val cTriple: DoubleArray,
        val cHomeRun: DoubleArray,
        val cWalk: DoubleArray,
        val stealRates: DoubleArray,
        val size: Int
    )

    private fun simulateGame(
        state: SimArrays,
        innings: Int,
        random: Random,
        rules: SimulationRules,
        slotRuns: LongArray
    ): Int {
        var gameRuns = 0
        var batterIdx = 0
        val inningState = InningSimState()
        for (inn in 0 until innings) {
            batterIdx = simulateHalfInning(state, batterIdx, random, inningState, rules, slotRuns)
            gameRuns += inningState.runs
        }
        return gameRuns
    }

    private class InningSimState(
        var runs: Int = 0,
        var outs: Int = 0,
        var bases: Int = 0,
        var base1BatterIdx: Int = -1,
        var base1StealAttempted: Boolean = false
    ) {
        fun reset() {
            runs = 0
            outs = 0
            bases = 0
            base1BatterIdx = -1
            base1StealAttempted = false
        }
    }

    private fun simulateHalfInning(
        state: SimArrays,
        startBatterIdx: Int,
        random: Random,
        inning: InningSimState,
        rules: SimulationRules,
        slotRuns: LongArray
    ): Int {
        inning.reset()
        var batterIdx = startBatterIdx
        var paCount = 0
        val runLimit = rules.runsPerInningLimit?.takeIf { it > 0 }
        while (inning.outs < 3 && paCount < MAX_PA_PER_INNING) {
            val hitRunLimit = runLimit != null && inning.runs >= runLimit
            val hitBatterAround = rules.batterAroundChangeEnabled && paCount >= state.size
            if (hitRunLimit || hitBatterAround) break
            attemptStealIfEligible(state, random, inning)
            if (inning.outs < 3) {
                val runsBeforePa = inning.runs
                resolvePlateAppearance(state, batterIdx, random, inning)
                var scoredThisPa = inning.runs - runsBeforePa
                if (runLimit != null && inning.runs > runLimit) {
                    val overflow = inning.runs - runLimit
                    inning.runs = runLimit
                    scoredThisPa = (scoredThisPa - overflow).coerceAtLeast(0)
                }
                if (scoredThisPa > 0) {
                    slotRuns[batterIdx] += scoredThisPa
                }
                paCount++
                batterIdx++
                if (batterIdx >= state.size) batterIdx = 0
            }
        }
        return batterIdx
    }

    private fun attemptStealIfEligible(
        state: SimArrays,
        random: Random,
        inning: InningSimState
    ) {
        val canSteal = (inning.bases and 0b001) != 0 &&
            (inning.bases and 0b010) == 0 &&
            inning.base1BatterIdx >= 0 &&
            !inning.base1StealAttempted
        if (!canSteal) return
        val sRate = state.stealRates[inning.base1BatterIdx]
        if (sRate <= 0.0) return
        inning.base1StealAttempted = true
        if (random.nextDouble() >= sRate) return
        if (random.nextDouble() < 0.72) {
            inning.bases = (inning.bases and 0b110) or 0b010
            inning.base1BatterIdx = -1
            inning.base1StealAttempted = false
        } else {
            inning.bases = inning.bases and 0b110
            inning.base1BatterIdx = -1
            inning.base1StealAttempted = false
            inning.outs++
        }
    }

    private fun resolvePlateAppearance(
        state: SimArrays,
        batterIdx: Int,
        random: Random,
        inning: InningSimState
    ) {
        val r = random.nextDouble()
        when {
            r < state.cSingle[batterIdx] -> applySingle(batterIdx, random, inning)
            r < state.cDouble[batterIdx] -> applyDouble(random, inning)
            r < state.cTriple[batterIdx] -> {
                inning.runs += Integer.bitCount(inning.bases)
                inning.bases = 0b100
                inning.base1BatterIdx = -1
            }
            r < state.cHomeRun[batterIdx] -> {
                inning.runs += Integer.bitCount(inning.bases) + 1
                inning.bases = 0
                inning.base1BatterIdx = -1
            }
            r < state.cWalk[batterIdx] -> applyWalk(batterIdx, inning)
            else -> applyOut(random, inning)
        }
    }

    private fun applySingle(batterIdx: Int, random: Random, inning: InningSimState) {
        if ((inning.bases and 0b100) != 0) inning.runs++
        if ((inning.bases and 0b010) != 0) inning.runs++
        val hasFirst = (inning.bases and 0b001) != 0
        inning.bases = when {
            hasFirst && random.nextDouble() < 0.25 -> 0b101
            hasFirst -> 0b011
            else -> 0b001
        }
        inning.base1BatterIdx = batterIdx
        inning.base1StealAttempted = false
    }

    private fun applyDouble(random: Random, inning: InningSimState) {
        if ((inning.bases and 0b100) != 0) inning.runs++
        if ((inning.bases and 0b010) != 0) inning.runs++
        var nextBases = 0b010
        if ((inning.bases and 0b001) != 0) {
            if (random.nextDouble() < 0.45) inning.runs++ else nextBases = 0b110
        }
        inning.bases = nextBases
        inning.base1BatterIdx = -1
        inning.base1StealAttempted = false
    }

    private fun applyWalk(batterIdx: Int, inning: InningSimState) {
        if ((inning.bases and 0b001) == 0) {
            inning.bases = inning.bases or 0b001
        } else if ((inning.bases and 0b010) == 0) {
            inning.bases = inning.bases or 0b011
        } else {
            if ((inning.bases and 0b100) != 0) inning.runs++
            inning.bases = 0b111
        }
        inning.base1BatterIdx = batterIdx
        inning.base1StealAttempted = false
    }

    private fun applyOut(random: Random, inning: InningSimState) {
        if (inning.outs < 2 && (inning.bases and 0b100) != 0 && random.nextDouble() < 0.22) {
            inning.runs++
            inning.bases = inning.bases and 0b011
        }
        inning.outs++
    }

    private fun normalizeProfile(profile: BatterRunProfile): BatterRunProfile {
        fun sanitize(v: Double): Double = if (v.isFinite()) v.coerceAtLeast(0.0) else 0.0
        val s = sanitize(profile.singleRate)
        val d = sanitize(profile.doubleRate)
        val t = sanitize(profile.tripleRate)
        val hr = sanitize(profile.homeRunRate)
        val w = sanitize(profile.walkRate)
        val safeSteal = if (profile.stealRate.isFinite()) profile.stealRate.coerceIn(0.0, 0.45) else 0.0
        val sum = s + d + t + hr + w
        return if (sum <= 1.0) {
            profile.copy(
                singleRate = s,
                doubleRate = d,
                tripleRate = t,
                homeRunRate = hr,
                walkRate = w,
                stealRate = safeSteal
            )
        } else {
            val scale = 1.0 / sum
            profile.copy(
                singleRate = s * scale,
                doubleRate = d * scale,
                tripleRate = t * scale,
                homeRunRate = hr * scale,
                walkRate = w * scale,
                stealRate = safeSteal
            )
        }
    }

    fun formatRuns(runs: Double): String =
        String.format(Locale.US, "%.2f", if (runs.isFinite()) runs else 0.0)

    fun formatRunsShort(runs: Double): String =
        String.format(Locale.US, "%.1f", if (runs.isFinite()) runs else 0.0)

    fun formatDiff(diff: Double): String {
        val safeDiff = if (diff.isFinite()) diff else 0.0
        val rounded = java.math.BigDecimal.valueOf(safeDiff)
            .setScale(2, java.math.RoundingMode.HALF_UP)
        val cmp = rounded.compareTo(java.math.BigDecimal.ZERO)
        return when {
            cmp == 0 -> "±0.00点"
            cmp > 0 -> "+${rounded.toPlainString()}点"
            else -> "${rounded.toPlainString()}点"
        }
    }

    fun formatPercent(ratio: Double): String {
        val safeRatio = if (ratio.isFinite()) ratio else 0.0
        return "${String.format(Locale.US, "%.0f", (safeRatio * 100.0).coerceIn(0.0, 100.0))}%"
    }

    private fun cappedFactorial(n: Int, cap: Int): Int {
        if (n <= 1) return 1
        var acc = 1L
        val limit = cap.toLong()
        for (k in 2..n) {
            acc *= k.toLong()
            if (acc >= limit) return cap
        }
        return acc.toInt()
    }
}
