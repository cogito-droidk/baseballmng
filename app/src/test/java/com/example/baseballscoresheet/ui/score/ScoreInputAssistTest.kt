package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.PitchRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreInputAssistTest {

    private fun tap(current: List<Int>, num: Int, auto: Boolean = false) = applyFielderTapToRoute(
        current = current,
        tappedFielder = num,
        allowChaining = true,
        isHit = false,
        autoCompleteGroundOut = true,
        autoAppendedFirstBase = auto
    )

    @Test
    fun groundOut_infielderPresetsFirstBase_andFirstBaseStaysSolo() {
        listOf(1, 2, 4, 5, 6).forEach { assertEquals(listOf(it, 3), tap(emptyList(), it).first) }
        assertEquals(listOf(3), tap(emptyList(), 3).first)
        // 外野手は自動補完しない
        assertEquals(listOf(7), tap(emptyList(), 7).first)
    }

    @Test
    fun groundOut_routeCanBeOverwritten() {
        val (r1, a1) = tap(emptyList(), 6)
        assertEquals(listOf(6, 4), tap(r1, 4, a1).first)
    }

    @Test
    fun autoErrorFielder_throwIsFirst_catchIsLast() {
        assertEquals(6, ScoreInputAssist.autoErrorFielder("送球", listOf(6, 3)))
        assertEquals(3, ScoreInputAssist.autoErrorFielder("捕球", listOf(6, 3)))
        assertNull(ScoreInputAssist.autoErrorFielder("送球", emptyList()))
    }

    @Test
    fun hitErrorExpand_onlySingleToSecondOrMore() {
        assertTrue(ScoreInputAssist.shouldExpandHitError("単打", 2))
        assertTrue(ScoreInputAssist.shouldExpandHitError("単打", 3))
        assertFalse(ScoreInputAssist.shouldExpandHitError("単打", 1))
        assertFalse(ScoreInputAssist.shouldExpandHitError("二塁打", 2))
        assertFalse(ScoreInputAssist.shouldExpandHitError("三塁打", 3))
    }

    @Test
    fun runnerOutSequence_presetsBattedFielderFirst_withoutOverwriting() {
        assertEquals(listOf(7), ScoreInputAssist.presetRunnerOutSequence(emptyList(), listOf(7)))
        assertEquals(listOf(7, 2), ScoreInputAssist.presetRunnerOutSequence(listOf(7, 2), listOf(8)))
        assertEquals(emptyList<Int>(), ScoreInputAssist.presetRunnerOutSequence(emptyList(), emptyList()))
    }

    private fun record(id: Long, type: String, result: String?, order: Int, inning: Int = 1) = PitchRecord(
        id = id, gameId = 1, inning = inning, isTop = true, batterId = 1, pitcherId = 1,
        pitchNumberInAtBat = 1, pitchResult = "x", playResultType = result,
        outsBefore = 0, rbi = 0, runsScored = 0, runnerStatusBefore = "000", runnerStatusAfter = "000",
        eventType = type, battingOrder = order
    )

    @Test
    fun previousAtBatOrder_afterStrikeout_returnsPreviousBatter() {
        val records = listOf(
            record(1, PitchRecord.EVENT_PITCH, "三振", 3),
            record(2, PitchRecord.EVENT_RUNNER, "アウト", 3)
        )
        assertEquals(3, ScoreInputAssist.previousAtBatOrder(records, 1, true, 0))
        assertNull(ScoreInputAssist.previousAtBatOrder(records, 1, true, 1))
        assertNull(ScoreInputAssist.previousAtBatOrder(records, 2, true, 0))
    }

    @Test
    fun previousAtBatOrder_midAtBatPitch_returnsNull() {
        val records = listOf(record(1, PitchRecord.EVENT_PITCH, null, 4))
        assertNull(ScoreInputAssist.previousAtBatOrder(records, 1, true, 0))
    }

    @Test
    fun resolveRunnerBattingOrder_togglesBetweenPreviousAndCurrent() {
        assertEquals(3, ScoreInputAssist.resolveRunnerBattingOrder(true, 3))
        assertNull(ScoreInputAssist.resolveRunnerBattingOrder(false, 3))
    }

    @Test
    fun hitErrorExpand_expandsForDoubleToThirdAndTripleToHome() {
        assertTrue(ScoreInputAssist.shouldExpandHitError("二塁打", 3))
        assertTrue(ScoreInputAssist.shouldExpandHitError("二塁打", 4))
        assertTrue(ScoreInputAssist.shouldExpandHitError("三塁打", 4))
        assertFalse(ScoreInputAssist.shouldExpandHitError("二塁打", 2))
        assertFalse(ScoreInputAssist.shouldExpandHitError("三塁打", 3))
    }

    @Test
    fun previousAtBatOrder_ignoresSubstitutionAndLegacyRunnerEvents() {
        val withSub = listOf(
            record(1, PitchRecord.EVENT_PITCH, "アウト", 3),
            record(2, PitchRecord.EVENT_SUBSTITUTION, null, 4)
        )
        assertEquals(3, ScoreInputAssist.previousAtBatOrder(withSub, 1, true, 0))

        val withLegacyRunner = listOf(
            record(1, PitchRecord.EVENT_PITCH, "アウト", 5),
            record(2, PitchRecord.EVENT_PITCH, "その他", 6).copy(pitchResult = "走塁イベント")
        )
        assertEquals(5, ScoreInputAssist.previousAtBatOrder(withLegacyRunner, 1, true, 0))

        val withLegacySub = listOf(
            record(1, PitchRecord.EVENT_PITCH, "安打", 7),
            record(2, PitchRecord.EVENT_PITCH, null, 8).copy(pitchResult = "選手交代")
        )
        assertEquals(7, ScoreInputAssist.previousAtBatOrder(withLegacySub, 1, true, 0))
    }

    @Test
    fun autoLinkedRunnerOutSequence_linksFirstTwoFieldersForTargetDetailsIncludingFieldersChoice() {
        listOf("併殺打", "三重殺", "ゴロ", "犠打", "バント失敗", "野選").forEach { detail ->
            assertEquals(
                "detail=$detail should link first 2 fielders",
                listOf(6, 4),
                ScoreInputAssist.autoLinkedRunnerOutSequence(detail, listOf(6, 4, 3))
            )
            assertEquals(
                "detail=$detail with 2 fielders should link both",
                listOf(1, 4),
                ScoreInputAssist.autoLinkedRunnerOutSequence(detail, listOf(1, 4))
            )
            assertNull(
                "detail=$detail with 1 fielder should not auto-link",
                ScoreInputAssist.autoLinkedRunnerOutSequence(detail, listOf(6))
            )
            assertNull(
                "detail=$detail with empty fielders should not auto-link",
                ScoreInputAssist.autoLinkedRunnerOutSequence(detail, emptyList())
            )
        }
        listOf("フライ", "ライナー", "犠飛", "ファウルフライ", "単打", "四球").forEach { detail ->
            assertNull(
                "detail=$detail should not auto-link",
                ScoreInputAssist.autoLinkedRunnerOutSequence(detail, listOf(7, 2))
            )
        }
    }

    @Test
    fun prioritizeExtraErrorFielders_placesGapAndSelectedFieldersFirstWithoutDuplicates() {
        val leftCenter = ScoreInputAssist.prioritizeExtraErrorFielders(listOf(7, 8))
        assertEquals(listOf(7, 8, 1, 2, 3, 4, 5, 6, 9), leftCenter)

        val rightCenter = ScoreInputAssist.prioritizeExtraErrorFielders(listOf(8, 9))
        assertEquals(listOf(8, 9, 1, 2, 3, 4, 5, 6, 7), rightCenter)

        val withDupAndInvalid = ScoreInputAssist.prioritizeExtraErrorFielders(listOf(7, 7, 0, 10, 8))
        assertEquals(listOf(7, 8, 1, 2, 3, 4, 5, 6, 9), withDupAndInvalid)

        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9), ScoreInputAssist.prioritizeExtraErrorFielders(emptyList()))
        assertEquals(
            listOf(10, 1, 2, 3, 4, 5, 6, 7, 8, 9),
            ScoreInputAssist.prioritizeExtraErrorFielders(listOf(10), maxFielders = 10)
        )
    }

    @Test
    fun shouldDefaultUsePreviousBatter_switchesByRunnerEventContext() {
        assertFalse(shouldDefaultUsePreviousBatter(RunnerEventContext.GENERAL, 3))
        assertFalse(shouldDefaultUsePreviousBatter(RunnerEventContext.GENERAL, null))
        assertFalse(shouldDefaultUsePreviousBatter(RunnerEventContext.AFTER_BATTED_PLAY, 3))
        assertFalse(shouldDefaultUsePreviousBatter(RunnerEventContext.AFTER_BATTED_PLAY, null))
        assertTrue(shouldDefaultUsePreviousBatter(RunnerEventContext.AFTER_WALK_OR_DTS, 4))
        assertTrue(shouldDefaultUsePreviousBatter(RunnerEventContext.PICKOFF, 5))
    }
}
