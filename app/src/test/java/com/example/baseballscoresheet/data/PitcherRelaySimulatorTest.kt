package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PitcherRelaySimulatorTest {

    @Test
    fun simulate_buildsPlanAAndPlanBRespectingCatcherExclusion() {
        val candidates = listOf(
            PitcherRelayCandidate(1L, "Aくん", avgPitchesPerInning = 16.0),
            PitcherRelayCandidate(2L, "Bくん", avgPitchesPerInning = 17.0),
            PitcherRelayCandidate(3L, "Cくん", avgPitchesPerInning = 18.0),
            PitcherRelayCandidate(4L, "捕手Dくん", avgPitchesPerInning = 15.0, isAssignedCatcher = true)
        )
        val sim = PitcherRelaySimulator.simulate(
            candidates = candidates,
            totalInnings = 5,
            dailyLimit = 60,
            weeklyLimit = 180,
            forbidPitcherCatcherSameGame = true
        )
        assertTrue(sim.planA.isComplete)
        assertTrue(sim.planA.warnings.any { it.contains("捕手Dくん") })
        assertFalse(sim.planA.segments.any { it.playerId == 4L })
        assertEquals(1, sim.planB.segments.first().endInning) // 初回26球超過想定で1回降板
    }

    @Test
    fun simulate_warnsWhenLastPitcherExceedsWeeklyLimit() {
        val candidates = listOf(
            PitcherRelayCandidate(1L, "最後の投手", avgPitchesPerInning = 20.0, weeklyPitchesUsed = 170)
        )
        val sim = PitcherRelaySimulator.simulate(
            candidates = candidates,
            totalInnings = 1,
            dailyLimit = 60,
            weeklyLimit = 180,
            forbidPitcherCatcherSameGame = true
        )
        val segWarn = sim.planA.segments.firstOrNull()?.warning
        assertTrue("Expected weekly limit warning, got $segWarn", segWarn?.contains("週次") == true)
    }
}
