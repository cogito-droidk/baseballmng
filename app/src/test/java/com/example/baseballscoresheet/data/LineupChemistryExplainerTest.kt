package com.example.baseballscoresheet.data

import org.junit.Assert.assertTrue
import org.junit.Test

class LineupChemistryExplainerTest {

    @Test
    fun explainTopCombos_generatesJapaneseSynergyReasons() {
        val lineup = listOf(
            LineupComboPlayerProfile(1, "佐藤", obp = 0.45, slg = 0.40, bbRate = 0.18, contactRate = 0.80, stealThreat = 0.6),
            LineupComboPlayerProfile(2, "田中", obp = 0.35, slg = 0.38, bbRate = 0.08, contactRate = 0.85, stealThreat = 0.2),
            LineupComboPlayerProfile(3, "高橋", obp = 0.42, slg = 0.48, bbRate = 0.15, contactRate = 0.75, stealThreat = 0.2),
            LineupComboPlayerProfile(4, "伊藤", obp = 0.40, slg = 0.72, bbRate = 0.10, contactRate = 0.72, stealThreat = 0.1)
        )
        val combos = LineupChemistryExplainer.explainTopCombos(lineup, maxResults = 3)
        assertTrue(combos.isNotEmpty())
        assertTrue(combos.any { it.headline.contains("3番 高橋 → 4番 伊藤") })
        assertTrue(combos.any { it.headline.contains("1番 佐藤 → 2番 田中") })
        assertTrue(LineupChemistryExplainer.formatDelta(combos.first().synergyScore).startsWith("+"))
    }
}
