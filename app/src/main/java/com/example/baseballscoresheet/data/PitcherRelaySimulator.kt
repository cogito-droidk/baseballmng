package com.example.baseballscoresheet.data

import kotlin.math.ceil

/**
 * 投手リレー＆球数制限「自動パズル」シミュレーター（#120）の純粋ロジック。
 */
data class PitcherRelayCandidate(
    val playerId: Long,
    val name: String,
    val avgPitchesPerInning: Double,
    val weeklyPitchesUsed: Int = 0,
    val isAssignedCatcher: Boolean = false
)

data class PitcherRelaySegment(
    val playerId: Long,
    val playerName: String,
    val startInning: Int,
    val endInning: Int,
    val estimatedPitches: Int,
    val remainingDailyPitches: Int,
    val warning: String? = null
) {
    val inningLabel: String
        get() = if (startInning == endInning) "${startInning}回" else "${startInning}〜${endInning}回"
}

data class PitcherRelayPlan(
    val label: String,
    val segments: List<PitcherRelaySegment>,
    val warnings: List<String>,
    val isComplete: Boolean
)

data class PitcherRelaySimulation(
    val planA: PitcherRelayPlan,
    val planB: PitcherRelayPlan
)

object PitcherRelaySimulator {
    const val DEFAULT_AVG_PITCHES_PER_INNING = 17.0

    fun simulate(
        candidates: List<PitcherRelayCandidate>,
        totalInnings: Int,
        dailyLimit: Int,
        weeklyLimit: Int = 180,
        forbidPitcherCatcherSameGame: Boolean = true
    ): PitcherRelaySimulation {
        val safeInnings = totalInnings.coerceIn(1, 15)
        val planA = buildPlan(
            label = "プランA（標準継投）",
            candidates = candidates,
            totalInnings = safeInnings,
            dailyLimit = dailyLimit,
            weeklyLimit = weeklyLimit,
            forbidPitcherCatcherSameGame = forbidPitcherCatcherSameGame,
            firstInningSpike = null
        )
        val planB = buildPlan(
            label = "プランB（初回25球超の想定）",
            candidates = candidates,
            totalInnings = safeInnings,
            dailyLimit = dailyLimit,
            weeklyLimit = weeklyLimit,
            forbidPitcherCatcherSameGame = forbidPitcherCatcherSameGame,
            firstInningSpike = 26
        )
        return PitcherRelaySimulation(planA = planA, planB = planB)
    }

    private fun buildPlan(
        label: String,
        candidates: List<PitcherRelayCandidate>,
        totalInnings: Int,
        dailyLimit: Int,
        weeklyLimit: Int,
        forbidPitcherCatcherSameGame: Boolean,
        firstInningSpike: Int?
    ): PitcherRelayPlan {
        val warnings = mutableListOf<String>()
        val eligible = candidates
            .distinctBy { it.playerId }
            .filter { c ->
                if (forbidPitcherCatcherSameGame && c.isAssignedCatcher) {
                    warnings.add("${c.name}さんは捕手予定のためルール上登板不可")
                    false
                } else {
                    true
                }
            }

        if (eligible.isEmpty()) {
            return PitcherRelayPlan(
                label = label,
                segments = emptyList(),
                warnings = warnings + "登板可能な投手候補がいません",
                isComplete = false
            )
        }

        val usedToday = eligible.associate { it.playerId to 0 }.toMutableMap()
        val segments = mutableListOf<PitcherRelaySegment>()
        var currentInning = 1
        var pitcherIdx = 0

        while (currentInning <= totalInnings && pitcherIdx < eligible.size) {
            val pitcher = eligible[pitcherIdx]
            val avg = if (pitcher.avgPitchesPerInning > 0.0) {
                pitcher.avgPitchesPerInning
            } else {
                DEFAULT_AVG_PITCHES_PER_INNING
            }
            val effectiveDaily = if (dailyLimit > 0) dailyLimit else Int.MAX_VALUE
            val weeklyRemaining = if (weeklyLimit > 0) {
                (weeklyLimit - pitcher.weeklyPitchesUsed).coerceAtLeast(0)
            } else {
                Int.MAX_VALUE
            }
            val maxAllowedToday = minOf(effectiveDaily, weeklyRemaining)

            val startInning = currentInning
            var estPitches = 0
            var endInning = startInning - 1

            var keepPitching = true
            while (currentInning <= totalInnings && keepPitching) {
                val inningPitches = if (currentInning == 1 && firstInningSpike != null) {
                    firstInningSpike
                } else {
                    ceil(avg).toInt()
                }
                val already = usedToday[pitcher.playerId] ?: 0
                val wouldTotal = already + estPitches + inningPitches
                val exceedsWithProgress = wouldTotal > maxAllowedToday && endInning >= startInning
                val exceedsAtStart = wouldTotal > maxAllowedToday &&
                    currentInning == startInning &&
                    pitcherIdx < eligible.lastIndex
                if (exceedsWithProgress || exceedsAtStart) {
                    keepPitching = false
                } else {
                    estPitches += inningPitches
                    endInning = currentInning
                    currentInning++
                    val hitFirstInningSpike = currentInning == 2 &&
                        firstInningSpike != null &&
                        estPitches >= 25
                    val inningsPitchedThisSeg = endInning - startInning + 1
                    val shouldRotate = inningsPitchedThisSeg >= 2 &&
                        eligible.size > 1 &&
                        pitcherIdx < eligible.lastIndex
                    if (hitFirstInningSpike || shouldRotate) {
                        keepPitching = false
                    }
                }
            }

            if (endInning >= startInning) {
                val newUsed = (usedToday[pitcher.playerId] ?: 0) + estPitches
                usedToday[pitcher.playerId] = newUsed
                val remaining = if (dailyLimit > 0) (dailyLimit - newUsed).coerceAtLeast(0) else 0
                val exceedsDaily = dailyLimit > 0 && newUsed > dailyLimit
                val exceedsWeekly = weeklyLimit > 0 && pitcher.weeklyPitchesUsed + newUsed > weeklyLimit
                val segWarn = when {
                    exceedsDaily && exceedsWeekly -> "日次・週次上限超過の見込み"
                    exceedsDaily -> "日次上限超過の見込み"
                    exceedsWeekly -> "週次上限超過の見込み"
                    else -> null
                }
                segments.add(
                    PitcherRelaySegment(
                        playerId = pitcher.playerId,
                        playerName = pitcher.name,
                        startInning = startInning,
                        endInning = endInning,
                        estimatedPitches = estPitches,
                        remainingDailyPitches = remaining,
                        warning = segWarn
                    )
                )
            }
            pitcherIdx++
        }

        val isComplete = currentInning > totalInnings
        if (!isComplete) {
            warnings.add("${currentInning}回以降の投手が不足しています（候補を追加してください）")
        }

        return PitcherRelayPlan(
            label = label,
            segments = segments,
            warnings = warnings,
            isComplete = isComplete
        )
    }
}
