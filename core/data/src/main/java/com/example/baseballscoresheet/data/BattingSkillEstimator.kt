package com.example.baseballscoresheet.data

/**
 * 下位打線・控え基準の事前確率 P_基準。
 * 0〜3打席の新入部員・控え選手がチーム主力平均に引き上げられて過大評価されないよう使用する。
 */
data class LowerOrderPrior(
    val avg: Double,
    val slg: Double,
    val iso: Double,
    val obp: Double,
    val bbRate: Double,
    val kRate: Double,
    val stealRate: Double,
    val rispAvg: Double,
    val singleRate: Double,
    val doubleRate: Double,
    val tripleRate: Double,
    val homeRunRate: Double,
    val walkRate: Double,
    val lowerOrderWeightedPa: Double = 0.0,
    val sourceLabel: String = "学童基準"
) {
    companion object {
        val DEFAULT = LowerOrderPrior(
            avg = 0.200,
            slg = 0.250,
            iso = 0.050,
            obp = 0.280,
            bbRate = 0.080,
            kRate = 0.250,
            stealRate = 0.120,
            rispAvg = 0.200,
            singleRate = 0.140,
            doubleRate = 0.025,
            tripleRate = 0.005,
            homeRunRate = 0.005,
            walkRate = 0.090,
            lowerOrderWeightedPa = 0.0,
            sourceLabel = "学童基準"
        )
    }
}

/**
 * 実打撃集計（表示用）と時間減衰ウェイト付き加重集計（実力推定用）。
 */
data class WeightedBatterCounts(
    val playerId: Long,
    val rawPa: Int = 0,
    val rawAb: Int = 0,
    val rawSingles: Int = 0,
    val rawDoubles: Int = 0,
    val rawTriples: Int = 0,
    val rawHomeRuns: Int = 0,
    val rawWalksAndHbp: Int = 0,
    val rawStrikeouts: Int = 0,
    val rawStolenBases: Int = 0,
    val weightedPa: Double = rawPa.toDouble(),
    val weightedAb: Double = rawAb.toDouble(),
    val weightedSingles: Double = rawSingles.toDouble(),
    val weightedDoubles: Double = rawDoubles.toDouble(),
    val weightedTriples: Double = rawTriples.toDouble(),
    val weightedHomeRuns: Double = rawHomeRuns.toDouble(),
    val weightedWalksAndHbp: Double = rawWalksAndHbp.toDouble(),
    val weightedStrikeouts: Double = rawStrikeouts.toDouble(),
    val weightedStolenBases: Double = rawStolenBases.toDouble(),
    val weightedRispAb: Double = 0.0,
    val weightedRispHits: Double = 0.0,
    val lowerOrderWeightedPa: Double = 0.0,
    val lowerOrderWeightedAb: Double = 0.0,
    val lowerOrderWeightedSingles: Double = 0.0,
    val lowerOrderWeightedDoubles: Double = 0.0,
    val lowerOrderWeightedTriples: Double = 0.0,
    val lowerOrderWeightedHomeRuns: Double = 0.0,
    val lowerOrderWeightedWalksAndHbp: Double = 0.0,
    val lowerOrderWeightedStrikeouts: Double = 0.0,
    val lowerOrderWeightedStolenBases: Double = 0.0,
    val lowerOrderWeightedRispAb: Double = 0.0,
    val lowerOrderWeightedRispHits: Double = 0.0,
    val weightedObpDenom: Double = weightedAb + weightedWalksAndHbp,
    val lowerOrderWeightedObpDenom: Double = lowerOrderWeightedAb + lowerOrderWeightedWalksAndHbp
) {
    val weightedHits: Double
        get() = weightedSingles + weightedDoubles + weightedTriples + weightedHomeRuns

    val weightedTotalBases: Double
        get() = weightedSingles + weightedDoubles * 2.0 + weightedTriples * 3.0 + weightedHomeRuns * 4.0

    val weightedReachCount: Double
        get() = weightedSingles + weightedWalksAndHbp

    val weightedOps: Double
        get() {
            val obp = if (weightedObpDenom > 0.0) (weightedHits + weightedWalksAndHbp) / weightedObpDenom else 0.0
            val slg = if (weightedAb > 0.0) weightedTotalBases / weightedAb else 0.0
            return obp + slg
        }
}

/**
 * モンテカルロ期待得点シミュレーションおよび選手能力評価（6軸レーダーチャート）専用の
 * 共通「実力推定レイヤー」。
 *
 * 個人成績一覧・通算戦績・試合ハイライト等の「生データ（StatsCalculator）」には一切影響を与えない。
 */
object BattingSkillEstimator {
    const val WEIGHT_RECENT_1_TO_10 = 1.0
    const val WEIGHT_RECENT_11_TO_20 = 0.7
    const val WEIGHT_OLDER = 0.4
    const val MIN_LOWER_ORDER_WEIGHTED_PA = 10.0

    const val LOW_SAMPLE_PA_THRESHOLD = 5
    const val LOW_SAMPLE_IP_THRESHOLD = 3.0

    // モンテカルロ用イベント別ダミー打席数 M
    const val M_SIM_ON_BASE = 10.0
    const val M_SIM_EXTRA_BASE = 25.0
    const val M_SIM_STEAL = 10.0

    // 能力評価（レーダーチャート）用ダミー試行数 M
    const val M_ABILITY_CONTACT = 12.0
    const val M_ABILITY_POWER = 25.0
    const val M_ABILITY_EYE = 12.0
    const val M_ABILITY_SPEED = 8.0
    const val M_ABILITY_RISP = 18.0

    /**
     * 共通ベイズ平滑化関数。
     * P_補正 = (加重発生回数 + M * P_基準) / (加重試行回数 + M)
     */
    fun smoothRate(
        weightedSuccesses: Double,
        weightedTrials: Double,
        dummyTrials: Double,
        priorRate: Double,
        maxValue: Double = 1.0
    ): Double {
        val safeMax = if (maxValue.isFinite()) maxValue.coerceAtLeast(0.0) else 1.0
        val safeTrials = if (weightedTrials.isFinite()) weightedTrials.coerceAtLeast(0.0) else 0.0
        val safeDummy = if (dummyTrials.isFinite()) dummyTrials.coerceAtLeast(0.0) else 0.0
        val safePrior = if (priorRate.isFinite()) priorRate.coerceIn(0.0, safeMax) else 0.0
        val denom = safeTrials + safeDummy
        if (denom <= 0.0) return safePrior
        val safeSuccess = if (weightedSuccesses.isFinite()) weightedSuccesses.coerceAtLeast(0.0) else 0.0
        return ((safeSuccess + safeDummy * safePrior) / denom).coerceIn(0.0, safeMax)
    }

    /**
     * 試合一覧とプレー記録・手動成績（Game.manualStats）から時間減衰付き加重集計を算出する。
     */
    fun aggregateFromRecords(
        pitchRecords: List<PitchRecord>,
        games: List<Game>,
        teamId: Long? = null,
        useTimeDecay: Boolean = true
    ): Map<Long, WeightedBatterCounts> {
        val gameMap = games.associateBy { it.id }
        val relevantGameIds = collectRelevantGameIds(pitchRecords, games, gameMap, teamId)
        val gameWeightById = buildGameWeights(games, relevantGameIds, useTimeDecay)
        val mutable = mutableMapOf<Long, MutableAcc>()

        val gameIdsWithPitchRecords = mutableSetOf<Long>()
        for (record in pitchRecords) {
            val game = gameMap[record.gameId]
            if (game != null && !game.isFinished) continue
            gameIdsWithPitchRecords.add(record.gameId)
            val weight = gameWeightById[record.gameId] ?: WEIGHT_RECENT_1_TO_10
            accumulatePitchRecord(record, gameMap, teamId, mutable, weight)
        }

        for (game in games) {
            if (game.isFinished && game.id !in gameIdsWithPitchRecords) {
                val manual = game.manualStats
                val matchesTeam = teamId == null || game.homeTeamId == teamId || game.visitorTeamId == teamId
                if (manual != null && matchesTeam) {
                    val weight = gameWeightById[game.id] ?: WEIGHT_RECENT_1_TO_10
                    accumulateManualLines(manual.batterLines, mutable, weight)
                }
            }
        }

        return mutable.mapValues { (_, acc) -> acc.toImmutable() }
    }

    /**
     * 下位打線基準 P_基準 を算出する。
     * 1. battingOrder >= 7 の加重打席数が 10.0 以上なら下位打線の加重平均
     * 2. 不足時はチーム内 OPS 下位半分の選手群の加重平均
     * 3. チーム全体が 0 打席の場合は学童基準定数（LowerOrderPrior.DEFAULT）
     */
    fun computeLowerOrderPrior(
        countsMap: Map<Long, WeightedBatterCounts>,
        teamPlayerIds: Set<Long>? = null
    ): LowerOrderPrior {
        val target = (if (teamPlayerIds != null) {
            countsMap.filterKeys { it in teamPlayerIds }.values
        } else {
            countsMap.values
        }).toList()

        val lowerPa = target.sumOf { it.lowerOrderWeightedPa }
        if (lowerPa >= MIN_LOWER_ORDER_WEIGHTED_PA) {
            return buildPriorFromGroup(
                pa = lowerPa,
                ab = target.sumOf { it.lowerOrderWeightedAb },
                obpDenom = target.sumOf { it.lowerOrderWeightedObpDenom },
                singles = target.sumOf { it.lowerOrderWeightedSingles },
                doubles = target.sumOf { it.lowerOrderWeightedDoubles },
                triples = target.sumOf { it.lowerOrderWeightedTriples },
                homeRuns = target.sumOf { it.lowerOrderWeightedHomeRuns },
                walks = target.sumOf { it.lowerOrderWeightedWalksAndHbp },
                strikeouts = target.sumOf { it.lowerOrderWeightedStrikeouts },
                stolenBases = target.sumOf { it.lowerOrderWeightedStolenBases },
                rispAb = target.sumOf { it.lowerOrderWeightedRispAb },
                rispHits = target.sumOf { it.lowerOrderWeightedRispHits },
                lowerOrderWeightedPa = lowerPa,
                sourceLabel = "下位打線基準"
            )
        }

        val withPa = target.filter { it.weightedPa > 0.0 }
        if (withPa.isEmpty()) return LowerOrderPrior.DEFAULT

        val bottomCount = ((withPa.size + 1) / 2).coerceAtLeast(1)
        val bottomHalf = withPa.sortedBy { it.weightedOps }.take(bottomCount)
        return buildPriorFromGroup(
            pa = bottomHalf.sumOf { it.weightedPa },
            ab = bottomHalf.sumOf { it.weightedAb },
            obpDenom = bottomHalf.sumOf { it.weightedObpDenom },
            singles = bottomHalf.sumOf { it.weightedSingles },
            doubles = bottomHalf.sumOf { it.weightedDoubles },
            triples = bottomHalf.sumOf { it.weightedTriples },
            homeRuns = bottomHalf.sumOf { it.weightedHomeRuns },
            walks = bottomHalf.sumOf { it.weightedWalksAndHbp },
            strikeouts = bottomHalf.sumOf { it.weightedStrikeouts },
            stolenBases = bottomHalf.sumOf { it.weightedStolenBases },
            rispAb = bottomHalf.sumOf { it.weightedRispAb },
            rispHits = bottomHalf.sumOf { it.weightedRispHits },
            lowerOrderWeightedPa = lowerPa,
            sourceLabel = "下位基準(OPS下位半分)"
        )
    }

    private fun buildPriorFromGroup(
        pa: Double,
        ab: Double,
        obpDenom: Double = ab,
        singles: Double,
        doubles: Double,
        triples: Double,
        homeRuns: Double,
        walks: Double,
        strikeouts: Double,
        stolenBases: Double,
        rispAb: Double,
        rispHits: Double,
        lowerOrderWeightedPa: Double,
        sourceLabel: String
    ): LowerOrderPrior {
        val safePa = pa.coerceAtLeast(1e-6)
        val hits = singles + doubles + triples + homeRuns
        val tb = singles + doubles * 2.0 + triples * 3.0 + homeRuns * 4.0
        val avg = if (ab > 0.0) (hits / ab).coerceIn(0.0, 1.0) else 0.0
        val slg = if (ab > 0.0) (tb / ab).coerceIn(0.0, 4.0) else 0.0
        val iso = (slg - avg).coerceAtLeast(0.0)
        val obp = if (obpDenom > 0.0) ((hits + walks) / obpDenom).coerceIn(0.0, 1.0) else 0.0
        val bbRate = (walks / safePa).coerceIn(0.0, 1.0)
        val kRate = (strikeouts / safePa).coerceIn(0.0, 1.0)
        val reach = singles + walks
        val stealRate = if (reach > 0.0) (stolenBases / reach).coerceIn(0.0, 0.45) else LowerOrderPrior.DEFAULT.stealRate
        val rispAvg = if (rispAb > 0.0) (rispHits / rispAb).coerceIn(0.0, 1.0) else avg
        return LowerOrderPrior(
            avg = avg,
            slg = slg.coerceIn(0.0, 4.0),
            iso = iso.coerceIn(0.0, 3.0),
            obp = obp,
            bbRate = bbRate,
            kRate = kRate,
            stealRate = stealRate,
            rispAvg = rispAvg,
            singleRate = (singles / safePa).coerceIn(0.0, 1.0),
            doubleRate = (doubles / safePa).coerceIn(0.0, 1.0),
            tripleRate = (triples / safePa).coerceIn(0.0, 1.0),
            homeRunRate = (homeRuns / safePa).coerceIn(0.0, 1.0),
            walkRate = bbRate,
            lowerOrderWeightedPa = lowerOrderWeightedPa,
            sourceLabel = sourceLabel
        )
    }

    private fun collectRelevantGameIds(
        pitchRecords: List<PitchRecord>,
        games: List<Game>,
        gameMap: Map<Long, Game>,
        teamId: Long?
    ): Set<Long> = buildSet {
        for (g in games) {
            val matchesTeam = teamId == null || g.homeTeamId == teamId || g.visitorTeamId == teamId
            if (g.isFinished && matchesTeam && g.manualStats != null) add(g.id)
        }
        for (r in pitchRecords) {
            val g = gameMap[r.gameId]
            val matchesTeam = teamId == null || (g != null && (if (r.isTop) g.visitorTeamId else g.homeTeamId) == teamId)
            val isOffensive = PlayClassification.isPlateAppearance(r) ||
                r.runnerMovements.isNotEmpty() ||
                r.playResultDetail in PlayClassification.STEAL_EVENT_DETAILS
            val isFinishedGame = g != null && g.isFinished
            if (isFinishedGame && matchesTeam && isOffensive) add(r.gameId)
        }
    }

    private fun buildGameWeights(
        games: List<Game>,
        relevantGameIds: Set<Long>,
        useTimeDecay: Boolean
    ): Map<Long, Double> {
        val sortedIds = games
            .filter { it.id in relevantGameIds }
            .sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })
            .map { it.id }
        val result = mutableMapOf<Long, Double>()
        sortedIds.forEachIndexed { idx, gid ->
            result[gid] = if (!useTimeDecay) {
                WEIGHT_RECENT_1_TO_10
            } else {
                when {
                    idx < 10 -> WEIGHT_RECENT_1_TO_10
                    idx < 20 -> WEIGHT_RECENT_11_TO_20
                    else -> WEIGHT_OLDER
                }
            }
        }
        return result
    }

    private fun accumulatePitchRecord(
        record: PitchRecord,
        gameMap: Map<Long, Game>,
        teamId: Long?,
        mutable: MutableMap<Long, MutableAcc>,
        weight: Double
    ) {
        if (teamId != null) {
            val game = gameMap[record.gameId] ?: return
            val attackingTeamId = if (record.isTop) game.visitorTeamId else game.homeTeamId
            if (attackingTeamId != teamId) return
        }
        val isLower = (record.battingOrder ?: 0) >= 7
        accumulateSteals(record, mutable, weight, isLower)

        if (!PlayClassification.isPlateAppearance(record)) return
        val batterId = record.batterId
        if (batterId == 0L || batterId == -1L) return

        val acc = mutable.getOrPut(batterId) { MutableAcc(batterId) }
        val isAb = !PlayClassification.isWalkOrHbp(record) &&
            !PlayClassification.isInterference(record) &&
            !PlayClassification.isSacrifice(record)
        val isHit = PlayClassification.isHit(record)
        val isRisp = record.runnerStatusBefore.getOrNull(1) == '1' || record.runnerStatusBefore.getOrNull(2) == '1'
        val detail = record.playResultDetail

        val isObpDenom = isAb || PlayClassification.isWalkOrHbp(record) || PlayClassification.isSacFly(record)
        acc.addPa(weight, isAb, isLower, isObpDenom)
        if (isAb && isRisp) {
            acc.weightedRispAb += weight
            if (isLower) acc.lowerOrderWeightedRispAb += weight
            if (isHit) {
                acc.weightedRispHits += weight
                if (isLower) acc.lowerOrderWeightedRispHits += weight
            }
        }

        when {
            isHit -> acc.addHit(detail, weight, isLower)
            detail in PlayClassification.WALK_AND_HBP_DETAILS -> acc.addWalk(weight, isLower)
            detail in PlayClassification.STRIKEOUT_DETAILS -> acc.addStrikeout(weight, isLower)
        }
    }

    private fun accumulateSteals(
        record: PitchRecord,
        mutable: MutableMap<Long, MutableAcc>,
        weight: Double,
        isLower: Boolean
    ) {
        if (record.runnerMovements.isNotEmpty()) {
            for (mv in record.runnerMovements) {
                val isSb = mv.playerId != 0L && mv.playerId != -1L && !mv.isOut && (
                    mv.cause in PlayClassification.STEAL_EVENT_DETAILS ||
                        mv.cause.contains("盗塁") ||
                        mv.cause == "SB"
                    )
                if (isSb) {
                    val acc = mutable.getOrPut(mv.playerId) { MutableAcc(mv.playerId) }
                    acc.addSb(weight, isLower)
                }
            }
        } else if (record.playResultDetail in PlayClassification.STEAL_EVENT_DETAILS && record.batterId != 0L && record.batterId != -1L) {
            mutable.getOrPut(record.batterId) { MutableAcc(record.batterId) }.addSb(weight, isLower)
        }
    }

    private fun accumulateManualLines(
        lines: List<ManualBatterLine>,
        mutable: MutableMap<Long, MutableAcc>,
        weight: Double
    ) {
        for (line in lines) {
            val effectivePa = maxOf(line.pa, line.minimumRequiredPa)
            val validLinePlayer = line.playerId != 0L && line.playerId != -1L
            if (validLinePlayer && (effectivePa > 0 || line.stolenBases > 0)) {
                val acc = mutable.getOrPut(line.playerId) { MutableAcc(line.playerId) }
                val s = line.singles.coerceAtLeast(0)
                val d = line.doubles.coerceAtLeast(0)
                val t = line.triples.coerceAtLeast(0)
                val hr = line.homeRuns.coerceAtLeast(0)
                val bb = line.walks.coerceAtLeast(0) + line.hbp.coerceAtLeast(0)
                val so = line.strikeouts.coerceAtLeast(0)
                val sb = line.stolenBases.coerceAtLeast(0)
                val sf = line.sacFlies.coerceAtLeast(0)
                val ab = (effectivePa - bb - line.sacHits.coerceAtLeast(0) - sf).coerceAtLeast(0)
                acc.rawPa += effectivePa
                acc.rawAb += ab
                acc.rawSingles += s
                acc.rawDoubles += d
                acc.rawTriples += t
                acc.rawHomeRuns += hr
                acc.rawWalksAndHbp += bb
                acc.rawStrikeouts += so
                acc.rawStolenBases += sb
                acc.weightedPa += effectivePa * weight
                acc.weightedAb += ab * weight
                acc.weightedObpDenom += (ab + bb + sf) * weight
                acc.weightedSingles += s * weight
                acc.weightedDoubles += d * weight
                acc.weightedTriples += t * weight
                acc.weightedHomeRuns += hr * weight
                acc.weightedWalksAndHbp += bb * weight
                acc.weightedStrikeouts += so * weight
                acc.weightedStolenBases += sb * weight
            }
        }
    }

    private class MutableAcc(val playerId: Long) {
        var rawPa: Int = 0
        var rawAb: Int = 0
        var rawSingles: Int = 0
        var rawDoubles: Int = 0
        var rawTriples: Int = 0
        var rawHomeRuns: Int = 0
        var rawWalksAndHbp: Int = 0
        var rawStrikeouts: Int = 0
        var rawStolenBases: Int = 0
        var weightedPa: Double = 0.0
        var weightedAb: Double = 0.0
        var weightedSingles: Double = 0.0
        var weightedDoubles: Double = 0.0
        var weightedTriples: Double = 0.0
        var weightedHomeRuns: Double = 0.0
        var weightedWalksAndHbp: Double = 0.0
        var weightedStrikeouts: Double = 0.0
        var weightedStolenBases: Double = 0.0
        var weightedRispAb: Double = 0.0
        var weightedRispHits: Double = 0.0
        var lowerOrderWeightedPa: Double = 0.0
        var lowerOrderWeightedAb: Double = 0.0
        var lowerOrderWeightedSingles: Double = 0.0
        var lowerOrderWeightedDoubles: Double = 0.0
        var lowerOrderWeightedTriples: Double = 0.0
        var lowerOrderWeightedHomeRuns: Double = 0.0
        var lowerOrderWeightedWalksAndHbp: Double = 0.0
        var lowerOrderWeightedStrikeouts: Double = 0.0
        var lowerOrderWeightedStolenBases: Double = 0.0
        var lowerOrderWeightedRispAb: Double = 0.0
        var lowerOrderWeightedRispHits: Double = 0.0
        var weightedObpDenom: Double = 0.0
        var lowerOrderWeightedObpDenom: Double = 0.0

        fun addPa(weight: Double, isAb: Boolean, isLower: Boolean, isObpDenom: Boolean = isAb) {
            rawPa++
            weightedPa += weight
            if (isLower) lowerOrderWeightedPa += weight
            if (isAb) {
                rawAb++
                weightedAb += weight
                if (isLower) lowerOrderWeightedAb += weight
            }
            if (isObpDenom) {
                weightedObpDenom += weight
                if (isLower) lowerOrderWeightedObpDenom += weight
            }
        }

        fun addHit(detail: String?, weight: Double, isLower: Boolean) {
            when (detail) {
                "本塁打", "ランニング本塁打" -> {
                    rawHomeRuns++
                    weightedHomeRuns += weight
                    if (isLower) lowerOrderWeightedHomeRuns += weight
                }
                "三塁打" -> {
                    rawTriples++
                    weightedTriples += weight
                    if (isLower) lowerOrderWeightedTriples += weight
                }
                "二塁打", "エンタイトル二塁打" -> {
                    rawDoubles++
                    weightedDoubles += weight
                    if (isLower) lowerOrderWeightedDoubles += weight
                }
                else -> {
                    rawSingles++
                    weightedSingles += weight
                    if (isLower) lowerOrderWeightedSingles += weight
                }
            }
        }

        fun addWalk(weight: Double, isLower: Boolean) {
            rawWalksAndHbp++
            weightedWalksAndHbp += weight
            if (isLower) lowerOrderWeightedWalksAndHbp += weight
        }

        fun addStrikeout(weight: Double, isLower: Boolean) {
            rawStrikeouts++
            weightedStrikeouts += weight
            if (isLower) lowerOrderWeightedStrikeouts += weight
        }

        fun addSb(weight: Double, isLower: Boolean) {
            rawStolenBases++
            weightedStolenBases += weight
            if (isLower) lowerOrderWeightedStolenBases += weight
        }

        fun toImmutable(): WeightedBatterCounts = WeightedBatterCounts(
            playerId = playerId,
            rawPa = rawPa,
            rawAb = rawAb,
            rawSingles = rawSingles,
            rawDoubles = rawDoubles,
            rawTriples = rawTriples,
            rawHomeRuns = rawHomeRuns,
            rawWalksAndHbp = rawWalksAndHbp,
            rawStrikeouts = rawStrikeouts,
            rawStolenBases = rawStolenBases,
            weightedPa = weightedPa,
            weightedAb = weightedAb,
            weightedSingles = weightedSingles,
            weightedDoubles = weightedDoubles,
            weightedTriples = weightedTriples,
            weightedHomeRuns = weightedHomeRuns,
            weightedWalksAndHbp = weightedWalksAndHbp,
            weightedStrikeouts = weightedStrikeouts,
            weightedStolenBases = weightedStolenBases,
            weightedRispAb = weightedRispAb,
            weightedRispHits = weightedRispHits,
            lowerOrderWeightedPa = lowerOrderWeightedPa,
            lowerOrderWeightedAb = lowerOrderWeightedAb,
            lowerOrderWeightedSingles = lowerOrderWeightedSingles,
            lowerOrderWeightedDoubles = lowerOrderWeightedDoubles,
            lowerOrderWeightedTriples = lowerOrderWeightedTriples,
            lowerOrderWeightedHomeRuns = lowerOrderWeightedHomeRuns,
            lowerOrderWeightedWalksAndHbp = lowerOrderWeightedWalksAndHbp,
            lowerOrderWeightedStrikeouts = lowerOrderWeightedStrikeouts,
            lowerOrderWeightedStolenBases = lowerOrderWeightedStolenBases,
            lowerOrderWeightedRispAb = lowerOrderWeightedRispAb,
            lowerOrderWeightedRispHits = lowerOrderWeightedRispHits,
            weightedObpDenom = weightedObpDenom,
            lowerOrderWeightedObpDenom = lowerOrderWeightedObpDenom
        )
    }
}
