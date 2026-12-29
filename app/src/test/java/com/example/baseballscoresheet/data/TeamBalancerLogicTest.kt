package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamBalancerLogicTest {

    private fun sampleEntries(): List<BalancedPlayerEntry> = listOf(
        BalancedPlayerEntry(1, "選手A", "1", "6年", 6, "投手", 80),
        BalancedPlayerEntry(2, "選手B", "2", "6年", 6, "捕手", 76),
        BalancedPlayerEntry(3, "選手C", "3", "5年", 5, "投手", 70),
        BalancedPlayerEntry(4, "選手D", "4", "5年", 5, "捕手", 66),
        BalancedPlayerEntry(5, "選手E", "5", "4年", 4, "内野", 58),
        BalancedPlayerEntry(6, "選手F", "6", "4年", 4, "内野", 55),
        BalancedPlayerEntry(7, "選手G", "7", "3年", 3, "外野", 48),
        BalancedPlayerEntry(8, "選手H", "8", "3年", 3, "外野", 46),
        BalancedPlayerEntry(9, "選手I", "9", "2年", 2, "外野", 39),
        BalancedPlayerEntry(10, "選手J", "10", "2年", 2, "外野", 36)
    )

    @Test
    fun balanceTeams_splitsEvenlyWithSmallPowerDiff() {
        val entries = sampleEntries()
        val result = TeamBalancerLogic.balanceTeams(entries, seed = 42L, balanceBattery = true)

        assertTrue(result.isBalanced)
        assertEquals(5, result.redTeam.size)
        assertEquals(5, result.whiteTeam.size)
        assertEquals(10, (result.redTeam + result.whiteTeam).map { it.playerId }.toSet().size)
        assertTrue("Expected balanced power diff, got ${result.powerDiff}", result.powerDiff <= 10.0)
    }

    @Test
    fun balanceTeams_handlesOddAndSmallCounts() {
        val odd = sampleEntries().take(7)
        val oddRes = TeamBalancerLogic.balanceTeams(odd, seed = 7L)
        assertEquals(4, oddRes.redTeam.size)
        assertEquals(3, oddRes.whiteTeam.size)

        val single = sampleEntries().take(1)
        val singleRes = TeamBalancerLogic.balanceTeams(single, seed = 1L)
        assertFalse(singleRes.isBalanced)
        assertEquals(1, singleRes.redTeam.size)
        assertTrue(singleRes.whiteTeam.isEmpty())
    }

    @Test
    fun parseGradeRank_extractsNumericGrade() {
        assertEquals(6, TeamBalancerLogic.parseGradeRank("6年"))
        assertEquals(1, TeamBalancerLogic.parseGradeRank("1年"))
        assertEquals(0, TeamBalancerLogic.parseGradeRank("未入団"))
        assertEquals(0, TeamBalancerLogic.parseGradeRank(""))
    }

    @Test
    fun formatShareText_containsBothTeamsAndNames() {
        val result = TeamBalancerLogic.balanceTeams(sampleEntries().take(4), seed = 1L)
        val text = TeamBalancerLogic.formatShareText(result)
        assertTrue(text.contains("紅組"))
        assertTrue(text.contains("白組"))
        assertTrue(text.contains("選手A"))
        assertTrue(text.contains("選手D"))
    }
}
