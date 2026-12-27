package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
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
            return if (out >= 0.0) (tb / abProb).coerceAtLeast(0.0) else 0.0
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
    val stolenBases: Int = 0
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
 * 期待得点シミュレーションの集計結果。
 */
data class ExpectedRunsResult(
    val averageRuns: Double,
    val simulations: Int,
    val innings: Int,
    val distribution: ExpectedRunsDistribution,
    val elapsedMillis: Long,
    val seed: Long
)

/**
 * 基準(A)と現在案(B)の比較サマリ。
 */
data class ExpectedRunsComparison(
    val baseline: ExpectedRunsResult,
    val candidate: ExpectedRunsResult
) {
    val diffRuns: Double get() = candidate.averageRuns - baseline.averageRuns
}

/**
 * オフライン純粋計算のモンテカルロ簡易打順期待得点シミュレーター。
 * - 固定シード（デフォルト 42L）により再現性と A/B 比較の安定性を確保。
 * - 打席結果の分類は [PlayClassification] を単一ソースとして参照。
 * - ビットマスクによる塁上表現で 3,000〜5,000 試合試算を 1 秒以内に完了させる。
 */
object LineupExpectedRunsSimulator {
    const val DEFAULT_SIMULATIONS = 3000
    const val HIGH_SIMULATIONS = 5000
    const val DEFAULT_INNINGS = 6
    const val DEFAULT_SEED = 42L
    const val MIN_PA_FOR_PLAYER_PROFILE = 5

    /**
     * 過去試合の [PitchRecord] 一覧から選手別の打撃集計を抽出する。
     * `teamId` が指定されている場合は自チームの攻撃イベントのみに絞る。
     */
    fun extractBatterCountsFromRecords(
        pitchRecords: List<PitchRecord>,
        games: List<Game>,
        teamId: Long? = null
    ): Map<Long, RawBatterCounts> {
        val gameMap = games.associateBy { it.id }
        val mutable = mutableMapOf<Long, MutableRawCounts>()

        for (record in pitchRecords) {
            if (teamId != null) {
                val game = gameMap[record.gameId] ?: continue
                val attackingTeamId = if (record.isTop) game.visitorTeamId else game.homeTeamId
                if (attackingTeamId != teamId) continue
            }

            // 盗塁集計（走者単位）
            if (record.runnerMovements.isNotEmpty()) {
                for (mv in record.runnerMovements) {
                    if (mv.playerId > 0L && !mv.isOut &&
                        (mv.cause in PlayClassification.STEAL_EVENT_DETAILS || mv.cause.contains("盗塁") || mv.cause == "SB")
                    ) {
                        val acc = mutable.getOrPut(mv.playerId) { MutableRawCounts(mv.playerId) }
                        acc.stolenBases++
                    }
                }
            } else if (record.playResultDetail in PlayClassification.STEAL_EVENT_DETAILS && record.batterId > 0L) {
                val acc = mutable.getOrPut(record.batterId) { MutableRawCounts(record.batterId) }
                acc.stolenBases++
            }

            if (!PlayClassification.isPlateAppearance(record)) continue
            val batterId = record.batterId
            if (batterId <= 0L) continue

            val acc = mutable.getOrPut(batterId) { MutableRawCounts(batterId) }
            acc.pa++

            val detail = record.playResultDetail
            when {
                PlayClassification.isHit(record) -> when (detail) {
                    "本塁打", "ランニング本塁打" -> acc.homeRuns++
                    "三塁打" -> acc.triples++
                    "二塁打", "エンタイトル二塁打" -> acc.doubles++
                    else -> acc.singles++
                }
                detail in PlayClassification.WALK_AND_HBP_DETAILS -> acc.walksAndHbp++
            }
        }

        return mutable.mapValues { (_, acc) ->
            RawBatterCounts(
                playerId = acc.playerId,
                pa = acc.pa,
                singles = acc.singles,
                doubles = acc.doubles,
                triples = acc.triples,
                homeRuns = acc.homeRuns,
                walksAndHbp = acc.walksAndHbp,
                stolenBases = acc.stolenBases
            )
        }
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
     * チーム平均プロファイルを算出する。総打席数が 0 の場合はバランス型プリセットを返す。
     */
    fun buildTeamAverageProfile(
        countsMap: Map<Long, RawBatterCounts>,
        teamPlayerIds: Set<Long>? = null
    ): BatterRunProfile {
        val targetCounts = if (teamPlayerIds != null) {
            countsMap.filterKeys { it in teamPlayerIds }.values
        } else {
            countsMap.values
        }
        val totalPa = targetCounts.sumOf { it.pa }
        if (totalPa <= 0) {
            return presetProfile(
                playerId = -1L,
                playerName = "チーム平均",
                plateAppearances = 0,
                preset = BatterProfilePreset.BALANCED,
                source = BatterProfileSource.TEAM_AVERAGE
            )
        }
        val singles = targetCounts.sumOf { it.singles }
        val doubles = targetCounts.sumOf { it.doubles }
        val triples = targetCounts.sumOf { it.triples }
        val homeRuns = targetCounts.sumOf { it.homeRuns }
        val walks = targetCounts.sumOf { it.walksAndHbp }
        val sb = targetCounts.sumOf { it.stolenBases }
        val reachCount = (singles + walks).coerceAtLeast(1)
        val stealRate = (sb.toDouble() / reachCount).coerceIn(0.0, 0.45)
        return normalizeProfile(
            BatterRunProfile(
                playerId = -1L,
                playerName = "チーム平均",
                plateAppearances = totalPa,
                singleRate = singles.toDouble() / totalPa,
                doubleRate = doubles.toDouble() / totalPa,
                tripleRate = triples.toDouble() / totalPa,
                homeRunRate = homeRuns.toDouble() / totalPa,
                walkRate = walks.toDouble() / totalPa,
                stealRate = stealRate,
                source = BatterProfileSource.TEAM_AVERAGE
            )
        )
    }

    /**
     * 個別選手のシミュレーション用プロファイルを解決する。
     * 優先度: 手動プリセット > 5打席以上の実成績 > チーム平均値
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
        if (counts != null && counts.pa >= minPa) {
            val pa = counts.pa.toDouble()
            val reachCount = (counts.singles + counts.walksAndHbp).coerceAtLeast(1)
            val stealRate = (counts.stolenBases.toDouble() / reachCount).coerceIn(0.0, 0.45)
            return normalizeProfile(
                BatterRunProfile(
                    playerId = playerId,
                    playerName = playerName,
                    plateAppearances = counts.pa,
                    singleRate = counts.singles / pa,
                    doubleRate = counts.doubles / pa,
                    tripleRate = counts.triples / pa,
                    homeRunRate = counts.homeRuns / pa,
                    walkRate = counts.walksAndHbp / pa,
                    stealRate = stealRate,
                    source = BatterProfileSource.PLAYER_STATS
                )
            )
        }
        return teamAverage.copy(
            playerId = playerId,
            playerName = playerName,
            plateAppearances = counts?.pa ?: 0,
            source = BatterProfileSource.TEAM_AVERAGE,
            preset = null
        )
    }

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
        seed: Long = DEFAULT_SEED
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
                seed = seed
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

        for (sim in 0 until safeSimulations) {
            var gameRuns = 0
            var batterIdx = 0
            for (inn in 0 until safeInnings) {
                var outs = 0
                var bases = 0 // bit0=1B, bit1=2B, bit2=3B
                var base1BatterIdx = -1
                while (outs < 3) {
                    // 1塁走者単独かつ2塁が空いている場合に盗塁判定
                    if ((bases and 0b001) != 0 && (bases and 0b010) == 0 && base1BatterIdx >= 0) {
                        val sRate = stealRates[base1BatterIdx]
                        if (sRate > 0.0 && random.nextDouble() < sRate) {
                            if (random.nextDouble() < 0.72) {
                                // 盗塁成功
                                bases = (bases and 0b110) or 0b010
                                base1BatterIdx = -1
                            } else {
                                // 盗塁死
                                bases = bases and 0b110
                                base1BatterIdx = -1
                                outs++
                                if (outs >= 3) break
                            }
                        }
                    }

                    val r = random.nextDouble()
                    when {
                        r < cSingle[batterIdx] -> {
                            // 単打: 2・3塁生還、1塁は通常2塁へ（一定確率で3塁）
                            if ((bases and 0b100) != 0) gameRuns++
                            if ((bases and 0b010) != 0) gameRuns++
                            val firstToThird = (bases and 0b001) != 0 && random.nextDouble() < 0.25
                            bases = if (firstToThird) 0b101 else if ((bases and 0b001) != 0) 0b011 else 0b001
                            base1BatterIdx = batterIdx
                        }
                        r < cDouble[batterIdx] -> {
                            // 二塁打: 2・3塁生還、1塁は高確率で生還
                            if ((bases and 0b100) != 0) gameRuns++
                            if ((bases and 0b010) != 0) gameRuns++
                            var nextBases = 0b010
                            if ((bases and 0b001) != 0) {
                                if (random.nextDouble() < 0.45) gameRuns++ else nextBases = 0b110
                            }
                            bases = nextBases
                            base1BatterIdx = -1
                        }
                        r < cTriple[batterIdx] -> {
                            // 三塁打: 全走者生還
                            gameRuns += Integer.bitCount(bases)
                            bases = 0b100
                            base1BatterIdx = -1
                        }
                        r < cHomeRun[batterIdx] -> {
                            // 本塁打: 全走者+打者生還
                            gameRuns += Integer.bitCount(bases) + 1
                            bases = 0
                            base1BatterIdx = -1
                        }
                        r < cWalk[batterIdx] -> {
                            // 四死球: 押し出し進行
                            if ((bases and 0b001) != 0) {
                                if ((bases and 0b010) != 0) {
                                    if ((bases and 0b100) != 0) gameRuns++
                                    bases = 0b111
                                } else {
                                    bases = (bases or 0b011)
                                }
                            } else {
                                bases = bases or 0b001
                            }
                            base1BatterIdx = batterIdx
                        }
                        else -> {
                            // アウト（2死未満で3塁走者がいる場合はわずかに犠飛/ゴロ生還）
                            if (outs < 2 && (bases and 0b100) != 0 && random.nextDouble() < 0.22) {
                                gameRuns++
                                bases = bases and 0b011
                            }
                            outs++
                        }
                    }

                    batterIdx++
                    if (batterIdx >= size) batterIdx = 0
                }
            }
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
            seed = seed
        )
    }

    private fun normalizeProfile(profile: BatterRunProfile): BatterRunProfile {
        val s = profile.singleRate.coerceAtLeast(0.0)
        val d = profile.doubleRate.coerceAtLeast(0.0)
        val t = profile.tripleRate.coerceAtLeast(0.0)
        val hr = profile.homeRunRate.coerceAtLeast(0.0)
        val w = profile.walkRate.coerceAtLeast(0.0)
        val sum = s + d + t + hr + w
        return if (sum <= 1.0) {
            profile.copy(
                singleRate = s,
                doubleRate = d,
                tripleRate = t,
                homeRunRate = hr,
                walkRate = w,
                stealRate = profile.stealRate.coerceIn(0.0, 0.45)
            )
        } else {
            val scale = 1.0 / sum
            profile.copy(
                singleRate = s * scale,
                doubleRate = d * scale,
                tripleRate = t * scale,
                homeRunRate = hr * scale,
                walkRate = w * scale,
                stealRate = profile.stealRate.coerceIn(0.0, 0.45)
            )
        }
    }

    fun formatRuns(runs: Double): String = String.format(Locale.US, "%.2f", runs)

    fun formatRunsShort(runs: Double): String = String.format(Locale.US, "%.1f", runs)

    fun formatDiff(diff: Double): String {
        val sign = if (diff > 0.005) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", diff)}点"
    }

    fun formatPercent(ratio: Double): String =
        "${String.format(Locale.US, "%.0f", (ratio * 100.0).coerceIn(0.0, 100.0))}%"

    private class MutableRawCounts(
        val playerId: Long,
        var pa: Int = 0,
        var singles: Int = 0,
        var doubles: Int = 0,
        var triples: Int = 0,
        var homeRuns: Int = 0,
        var walksAndHbp: Int = 0,
        var stolenBases: Int = 0
    )
}
