package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class GrowthGhostCalculatorTest {

    @Test
    fun computeCutoffDate_handlesAllPeriods() {
        val ref = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 15, 0, 0, 0)
        }
        assertEquals("2026-07-15", GrowthGhostCalculator.computeCutoffDate(GrowthGhostPeriod.THREE_MONTHS_AGO, ref))
        assertEquals("2026-04-15", GrowthGhostCalculator.computeCutoffDate(GrowthGhostPeriod.SIX_MONTHS_AGO, ref))
        assertEquals("2026-01-01", GrowthGhostCalculator.computeCutoffDate(GrowthGhostPeriod.YEAR_START, ref))
    }

    @Test
    fun compare_computesPositiveDeltasAndSummaryText() {
        val past = PlayerRadarParams(45, 40, 50, 42, 48, 44, isPitcherAxis = false)
        val curr = PlayerRadarParams(54, 47, 50, 45, 54, 44, isPitcherAxis = false)
        val comp = GrowthGhostCalculator.compare(GrowthGhostPeriod.THREE_MONTHS_AGO, curr, past, "2026-07-15")
        assertTrue(comp.hasData)
        assertEquals(9, comp.contactDelta)
        assertEquals(7, comp.powerDelta)
        assertEquals(6, comp.defenseDelta)
        val text = comp.summaryText(isPitcherAxis = false)
        assertTrue(text.contains("ミート +9"))

        val noData = GrowthGhostCalculator.compare(GrowthGhostPeriod.NONE, curr, null, "")
        assertFalse(noData.hasData)
    }
}
