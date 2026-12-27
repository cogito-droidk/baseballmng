package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.PitchRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PitcherConditionAnalyzerTest {

    private fun pitch(
        id: Long,
        inning: Int = 1,
        isTop: Boolean = true,
        pitcherId: Long = 100L,
        pitchNumber: Int = 1,
        result: String = "ストライク",
        playType: String? = null,
        detail: String? = null,
        isCounted: Boolean = true
    ) = PitchRecord(
        id = id,
        gameId = 1L,
        inning = inning,
        isTop = isTop,
        batterId = 10L,
        pitcherId = pitcherId,
        pitchNumberInAtBat = pitchNumber,
        pitchResult = result,
        playResultType = playType,
        playResultDetail = detail,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        eventType = PitchRecord.EVENT_PITCH,
        isPitchCounted = isCounted
    )

    @Test
    fun zeroPitches_returnsNullRatesAndNullSummary() {
        val snap = analyzePitcherCondition(emptyList(), pitcherId = 100L, pitcherName = "鈴木")
        assertEquals(0, snap.totalPitches)
        assertNull(snap.strikeRatePercent)
        assertNull(snap.firstPitchStrikeRatePercent)
        assertTrue(snap.recentPitches.isEmpty())
        assertFalse(snap.hasConsecutiveWalks)
        assertNull(formatInningChangeSummary(emptyList(), 1, true, 100L, "鈴木"))
    }

    @Test
    fun underAndOverTenPitches_capsRecentListAtTenAndComputesRates() {
        val under = listOf(
            pitch(1, pitchNumber = 1, result = "ストライク"),
            pitch(2, pitchNumber = 2, result = "ボール"),
            pitch(3, pitchNumber = 1, result = "ファウル")
        )
        val snapUnder = analyzePitcherCondition(under, 100L, "鈴木")
        assertEquals(3, snapUnder.totalPitches)
        assertEquals(67, snapUnder.strikeRatePercent)
        assertEquals(100, snapUnder.firstPitchStrikeRatePercent)
        assertEquals(listOf(true, false, true), snapUnder.recentPitches)

        val over = (1L..12L).map { idx ->
            pitch(idx, pitchNumber = if (idx % 3L == 1L) 1 else 2, result = if (idx <= 2L) "ボール" else "ストライク")
        }
        val snapOver = analyzePitcherCondition(over, 100L, "鈴木")
        assertEquals(12, snapOver.totalPitches)
        assertEquals(10, snapOver.recentPitches.size)
        assertTrue(snapOver.recentPitches.all { it })
    }

    @Test
    fun consecutiveWalks_detectedAcrossAdjacentPlateAppearances() {
        val records = listOf(
            pitch(1, pitchNumber = 4, result = "ボール", playType = "四死球", detail = "四球"),
            pitch(2, pitchNumber = 1, result = "ボール"),
            pitch(3, pitchNumber = 4, result = "ボール", playType = "四死球", detail = "死球")
        )
        val snap = analyzePitcherCondition(records, 100L, "鈴木")
        assertEquals(1, snap.walks)
        assertEquals(1, snap.hbp)
        assertTrue(snap.hasConsecutiveWalks)
    }

    @Test
    fun byInning_andSummaryString_matchExpectedFormat() {
        val records = listOf(
            pitch(1, inning = 1, isTop = true, pitchNumber = 1, result = "ストライク"),
            pitch(2, inning = 3, isTop = true, pitchNumber = 1, result = "ボール"),
            pitch(3, inning = 3, isTop = true, pitchNumber = 2, result = "ストライク"),
            pitch(4, inning = 3, isTop = true, pitchNumber = 4, result = "ボール", playType = "四死球", detail = "四球")
        )
        val snap = analyzePitcherCondition(records, 100L, "鈴木")
        assertEquals(2, snap.byInning.size)
        assertEquals("1回表", snap.byInning[0].inningLabel)
        assertEquals(1, snap.byInning[0].pitches)
        assertEquals("3回表", snap.byInning[1].inningLabel)
        assertEquals(3, snap.byInning[1].pitches)
        assertEquals(1, snap.byInning[1].walksOrHbp)

        assertEquals(
            "3回表 鈴木: この回 3球 / S率 33% / 四球 1",
            formatInningChangeSummary(records, inning = 3, isTop = true, pitcherId = 100L, pitcherName = "鈴木")
        )
    }
}
