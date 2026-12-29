package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MercyRuleLogicTest {
    private val rules = MercyRulePresets.GAKUDO_3_10_4_7

    @Test
    fun evaluateMercyRule_returnsNullWhenUnsetOrFinalInning() {
        assertNull(TournamentRuleLogic.evaluateMercyRule(3, true, 0, 12, 0, false, 6, emptyList()))
        assertNull(TournamentRuleLogic.evaluateMercyRule(6, true, 0, 12, 0, false, 6, rules))
    }

    @Test
    fun evaluateMercyRule_leadingAndTrailingApproaching() {
        val lead = TournamentRuleLogic.evaluateMercyRule(
            inning = 2, isTop = false, outs = 1,
            visitorScore = 1, homeScore = 9, myTeamIsHome = true,
            maxInnings = 6, mercyRules = rules
        )
        assertNotNull(lead)
        assertEquals(MercyRuleState.LEADING_APPROACHING, lead?.state)
        assertEquals(2, lead?.runsNeeded)
        assertEquals(3, lead?.targetInning)

        val pinch = TournamentRuleLogic.evaluateMercyRule(
            inning = 3, isTop = true, outs = 1,
            visitorScore = 9, homeScore = 1, myTeamIsHome = true,
            maxInnings = 6, mercyRules = rules
        )
        assertEquals(MercyRuleState.TRAILING_DANGER, pinch?.state)
        assertEquals(2, pinch?.runsNeeded)
    }

    @Test
    fun evaluateMercyRule_handlesPendingTopEndAndWalkOffCalled() {
        val pending = TournamentRuleLogic.evaluateMercyRule(
            inning = 3, isTop = true, outs = 2,
            visitorScore = 11, homeScore = 1, myTeamIsHome = false,
            maxInnings = 6, mercyRules = rules
        )
        assertEquals(MercyRuleState.PENDING_HALF_END, pending?.state)

        val walkOff = TournamentRuleLogic.evaluateMercyRule(
            inning = 3, isTop = false, outs = 1,
            visitorScore = 1, homeScore = 11, myTeamIsHome = true,
            maxInnings = 6, mercyRules = rules
        )
        assertEquals(MercyRuleState.CALLED, walkOff?.state)

        val topHomeAheadEnded = TournamentRuleLogic.evaluateMercyRule(
            inning = 4, isTop = true, outs = 3,
            visitorScore = 2, homeScore = 9, myTeamIsHome = true,
            maxInnings = 6, mercyRules = rules
        )
        assertEquals(MercyRuleState.CALLED, topHomeAheadEnded?.state)
    }

    @Test
    fun formatRuleSummary_includesMercyRule() {
        val summary = TournamentRuleLogic.formatRuleSummary(
            TournamentRuleConfig(maxInnings = 6, mercyRules = rules)
        )
        assertTrue(summary.contains("コールド:3回10差/4回7差"))
    }
}
