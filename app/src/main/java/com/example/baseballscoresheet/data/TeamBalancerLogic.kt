package com.example.baseballscoresheet.data

import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

/**
 * 紅白戦・Tボール「戦力均等チーム分け」ガチャ（#121）のモデルおよび純粋ロジック。
 */
data class BalancedPlayerEntry(
    val playerId: Long,
    val name: String,
    val uniformNumberDisplay: String,
    val gradeLabel: String,
    val gradeRank: Int,
    val defaultPosition: String,
    val powerScore: Int
)

data class TeamBalanceResult(
    val redTeam: List<BalancedPlayerEntry>,
    val whiteTeam: List<BalancedPlayerEntry>,
    val redAvgPower: Double,
    val whiteAvgPower: Double,
    val powerDiff: Double,
    val redAvgGrade: Double,
    val whiteAvgGrade: Double,
    val seed: Long
) {
    val isBalanced: Boolean get() = redTeam.isNotEmpty() && whiteTeam.isNotEmpty()
}

object TeamBalancerLogic {
    private const val DEFAULT_POWER_SCORE = 50
    private const val TRIAL_COUNT = 48
    private const val JITTER_RANGE = 16.0
    private const val GRADE_DIFF_WEIGHT = 8.0
    private const val BATTERY_PENALTY = 4.0

    fun parseGradeRank(gradeLabel: String): Int {
        val digit = Regex("""[1-6]""").find(gradeLabel)?.value?.toIntOrNull()
        return digit ?: 0
    }

    fun buildEntries(
        players: List<Player>,
        abilityProfiles: Map<Long, PlayerAbilityProfile>
    ): List<BalancedPlayerEntry> = players
        .map { player ->
            val score = abilityProfiles[player.id]?.radar?.overallScore ?: DEFAULT_POWER_SCORE
            BalancedPlayerEntry(
                playerId = player.id,
                name = player.name,
                uniformNumberDisplay = player.uniformNumberDisplay,
                gradeLabel = player.grade,
                gradeRank = parseGradeRank(player.grade),
                defaultPosition = player.defaultPosition,
                powerScore = score
            )
        }
        .sortedWith(
            compareByDescending<BalancedPlayerEntry> { it.gradeRank }
                .thenByDescending { it.powerScore }
                .thenBy { it.name }
        )

    /**
     * 参加メンバーを紅組・白組の2チームに均等分けする。
     * seed を変えることで「もう一回分ける（引き直し）」が可能。
     */
    fun balanceTeams(
        players: List<BalancedPlayerEntry>,
        seed: Long = System.currentTimeMillis(),
        balanceBattery: Boolean = true
    ): TeamBalanceResult {
        if (players.size < 2) {
            val avgP = players.firstOrNull()?.powerScore?.toDouble() ?: 0.0
            val avgG = players.firstOrNull()?.gradeRank?.toDouble() ?: 0.0
            return TeamBalanceResult(
                redTeam = players,
                whiteTeam = emptyList(),
                redAvgPower = avgP,
                whiteAvgPower = 0.0,
                powerDiff = avgP,
                redAvgGrade = avgG,
                whiteAvgGrade = 0.0,
                seed = seed
            )
        }

        val random = Random(seed)
        val targetRedSize = (players.size + 1) / 2
        val targetWhiteSize = players.size - targetRedSize

        var bestResult: TeamBalanceResult? = null
        var bestPenalty = Double.MAX_VALUE

        repeat(TRIAL_COUNT) {
            val shuffled = players
                .map { entry ->
                    val jitter = (random.nextDouble() - 0.5) * JITTER_RANGE
                    entry to (entry.powerScore + entry.gradeRank * 2.0 + jitter)
                }
                .sortedByDescending { it.second }
                .map { it.first }

            val red = mutableListOf<BalancedPlayerEntry>()
            val white = mutableListOf<BalancedPlayerEntry>()
            var redSum = 0
            var whiteSum = 0

            for (p in shuffled) {
                val canRed = red.size < targetRedSize
                val canWhite = white.size < targetWhiteSize
                val assignToRed = when {
                    !canWhite -> true
                    !canRed -> false
                    else -> redSum <= whiteSum
                }
                if (assignToRed) {
                    red.add(p)
                    redSum += p.powerScore
                } else {
                    white.add(p)
                    whiteSum += p.powerScore
                }
            }

            val redAvgPower = red.map { it.powerScore }.average()
            val whiteAvgPower = white.map { it.powerScore }.average()
            val powerDiff = abs(redAvgPower - whiteAvgPower)
            val redAvgGrade = red.map { it.gradeRank }.average()
            val whiteAvgGrade = white.map { it.gradeRank }.average()
            val gradeDiff = abs(redAvgGrade - whiteAvgGrade)

            val batteryPenalty = if (balanceBattery) {
                val redBattery = red.count { it.defaultPosition == "投手" || it.defaultPosition == "捕手" }
                val whiteBattery = white.count { it.defaultPosition == "投手" || it.defaultPosition == "捕手" }
                abs(redBattery - whiteBattery) * BATTERY_PENALTY
            } else {
                0.0
            }

            val penalty = powerDiff + gradeDiff * GRADE_DIFF_WEIGHT + batteryPenalty + random.nextDouble() * 0.25
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestResult = TeamBalanceResult(
                    redTeam = sortForDisplay(red),
                    whiteTeam = sortForDisplay(white),
                    redAvgPower = redAvgPower,
                    whiteAvgPower = whiteAvgPower,
                    powerDiff = powerDiff,
                    redAvgGrade = redAvgGrade,
                    whiteAvgGrade = whiteAvgGrade,
                    seed = seed
                )
            }
        }

        return bestResult ?: TeamBalanceResult(
            redTeam = players.take(targetRedSize),
            whiteTeam = players.drop(targetRedSize),
            redAvgPower = 0.0,
            whiteAvgPower = 0.0,
            powerDiff = 0.0,
            redAvgGrade = 0.0,
            whiteAvgGrade = 0.0,
            seed = seed
        )
    }

    private fun sortForDisplay(team: List<BalancedPlayerEntry>): List<BalancedPlayerEntry> =
        team.sortedWith(
            compareByDescending<BalancedPlayerEntry> { it.gradeRank }
                .thenByDescending { it.powerScore }
                .thenBy { it.name }
        )

    fun formatShareText(result: TeamBalanceResult, title: String = "紅白戦 チーム分け"): String {
        val sb = StringBuilder()
        sb.appendLine("【$title】")
        sb.appendLine(
            String.format(
                Locale.US,
                "■ 紅組（%d名 / 平均戦力 %.1f）",
                result.redTeam.size,
                result.redAvgPower
            )
        )
        result.redTeam.forEach { p ->
            val grade = p.gradeLabel.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""
            sb.appendLine("・${p.name}$grade")
        }
        sb.appendLine()
        sb.appendLine(
            String.format(
                Locale.US,
                "■ 白組（%d名 / 平均戦力 %.1f）",
                result.whiteTeam.size,
                result.whiteAvgPower
            )
        )
        result.whiteTeam.forEach { p ->
            val grade = p.gradeLabel.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""
            sb.appendLine("・${p.name}$grade")
        }
        return sb.toString().trimEnd()
    }
}
