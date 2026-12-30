package com.example.baseballscoresheet.data

import java.util.Locale

/**
 * 「打順の化学反応」言語化（なぜこの並びが強いのか解説）（#117）の純粋ロジック。
 */
data class LineupComboPlayerProfile(
    val order: Int,
    val name: String,
    val obp: Double,
    val slg: Double,
    val bbRate: Double,
    val contactRate: Double,
    val stealThreat: Double // 0.0..1.0
)

data class LineupComboExplanation(
    val fromOrder: Int,
    val fromName: String,
    val toOrder: Int,
    val toName: String,
    val synergyScore: Double, // 表示用の期待得点寄与目安（+0.05..+0.35等）
    val headline: String,
    val reason: String
)

object LineupChemistryExplainer {
    private const val HIGH_OBP = 0.38
    private const val HIGH_BB = 0.14
    private const val HIGH_STEAL = 0.35
    private const val HIGH_SLG = 0.50
    private const val HIGH_CONTACT = 0.78

    /**
     * 打順の前後2人の組み合わせから化学反応を分析し、効果の高い上位コンボの日本語解説を返す。
     */
    fun explainTopCombos(
        lineup: List<LineupComboPlayerProfile>,
        maxResults: Int = 3
    ): List<LineupComboExplanation> {
        val ordered = lineup.sortedBy { it.order }
        if (ordered.size < 2) return emptyList()

        val combos = mutableListOf<LineupComboExplanation>()
        for (i in 0 until ordered.lastIndex) {
            val a = ordered[i]
            val b = ordered[i + 1]
            buildCombo(a, b)?.let { combos.add(it) }
        }
        return combos
            .sortedByDescending { it.synergyScore }
            .take(maxResults.coerceAtLeast(0))
    }

    private fun buildCombo(
        a: LineupComboPlayerProfile,
        b: LineupComboPlayerProfile
    ): LineupComboExplanation? {
        val aOnBaseStrong = a.obp >= HIGH_OBP || a.bbRate >= HIGH_BB
        val aSpeedStrong = a.stealThreat >= HIGH_STEAL
        val bPowerStrong = b.slg >= HIGH_SLG
        val bContactStrong = b.contactRate >= HIGH_CONTACT

        return when {
            aOnBaseStrong && bPowerStrong -> {
                val bonus = ((a.obp - 0.30).coerceAtLeast(0.0) + (b.slg - 0.38).coerceAtLeast(0.0)) * 0.55 + 0.08
                LineupComboExplanation(
                    fromOrder = a.order,
                    fromName = a.name,
                    toOrder = b.order,
                    toName = b.name,
                    synergyScore = bonus.coerceIn(0.05, 0.40),
                    headline = "${a.order}番 ${a.name} → ${b.order}番 ${b.name}",
                    reason = "${a.name}さんは出塁力が高く、後ろの${b.name}さんの長打がそのまま複数得点につながりやすい並びです。"
                )
            }

            aSpeedStrong && bContactStrong -> {
                val bonus = a.stealThreat * 0.25 + (b.contactRate - 0.65).coerceAtLeast(0.0) * 0.4 + 0.06
                LineupComboExplanation(
                    fromOrder = a.order,
                    fromName = a.name,
                    toOrder = b.order,
                    toName = b.name,
                    synergyScore = bonus.coerceIn(0.05, 0.35),
                    headline = "${a.order}番 ${a.name} → ${b.order}番 ${b.name}",
                    reason = "${a.name}さんは四球・盗塁で好機を作りやすく、${b.name}さんは転がして進塁させられるため得点圏が増えます。"
                )
            }

            aOnBaseStrong && bContactStrong -> {
                val bonus = ((a.obp - 0.28).coerceAtLeast(0.0) + (b.contactRate - 0.65).coerceAtLeast(0.0)) * 0.45 + 0.04
                LineupComboExplanation(
                    fromOrder = a.order,
                    fromName = a.name,
                    toOrder = b.order,
                    toName = b.name,
                    synergyScore = bonus.coerceIn(0.04, 0.30),
                    headline = "${a.order}番 ${a.name} → ${b.order}番 ${b.name}",
                    reason = "出塁できる${a.name}さんを、ミート力の高い${b.name}さんが途切れさせず繋ぐため、ビッグイニングの起点になります。"
                )
            }

            else -> null
        }
    }

    fun formatDelta(delta: Double): String =
        String.format(Locale.US, "+%.2f点", delta)
}
