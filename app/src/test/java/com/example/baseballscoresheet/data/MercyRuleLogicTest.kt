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

    @Test
    fun evaluateMercyRule_fixesTrailingSignAndKeepsArrivedRuleActive() {
        // 3回表 0-10（後攻視点）: 1点返さないとコールド
        val pendingHome = TournamentRuleLogic.evaluateMercyRule(
            inning = 3, isTop = true, outs = 1,
            visitorScore = 10, homeScore = 0, myTeamIsHome = true,
            maxInnings = 6, mercyRules = rules
        )
        assertEquals(MercyRuleState.PENDING_HALF_END, pendingHome?.state)
        assertTrue("Expected 1点返さないとコールド, got ${pendingHome?.label}", pendingHome?.label?.contains("1点返さないとコールド") == true)

        // 4回以降も 3回10点差ルール（既到来）が引き続き有効（より緩い7点差があれば最小 runDiff を採用）
        val inning4 = TournamentRuleLogic.evaluateMercyRule(
            inning = 4, isTop = true, outs = 1,
            visitorScore = 10, homeScore = 0, myTeamIsHome = true,
            maxInnings = 6, mercyRules = listOf(MercyRuleCondition(3, 10))
        )
        assertEquals(MercyRuleState.PENDING_HALF_END, inning4?.state)

        // 既到来前かつ既に点差 >= targetDiff の場合は「コールド圏内」
        val earlyZone = TournamentRuleLogic.evaluateMercyRule(
            inning = 2, isTop = false, outs = 1,
            visitorScore = 0, homeScore = 12, myTeamIsHome = true,
            maxInnings = 6, mercyRules = rules
        )
        assertTrue(earlyZone?.label?.contains("コールド圏内") == true)
    }

    @Test
    fun gameSetupRuleState_preservesMercyRulesRoundTrip() {
        val cfg = TournamentRuleConfig(maxInnings = 6, mercyRules = rules)
        val state = TournamentRuleLogic.applyTournamentRule(cfg)
        assertEquals(rules, state.mercyRules)
        assertEquals(rules, state.toRuleConfig().mercyRules)
    }
}
