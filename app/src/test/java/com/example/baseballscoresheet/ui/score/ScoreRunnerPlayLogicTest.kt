package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.ScorebookSymbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreRunnerPlayLogicTest {

    @Test
    fun resolveRunnerEventCauseCode_handlesErrorsAndDeadBall() {
        assertEquals("ケ1E", resolveRunnerEventCauseCode("けん制悪送球", 1, null, false))
        assertEquals("ケ1E-4", resolveRunnerEventCauseCode("けん制悪送球", 1, "4", false))
        assertEquals("S+E2", resolveRunnerEventCauseCode("盗塁+送球エラー", 2, null, false))
        assertEquals("E5", resolveRunnerEventCauseCode("送球エラー進塁", 5, null, false))
        assertEquals("BD", resolveRunnerEventCauseCode("ボールデッド", null, null, false))
        assertEquals("進", resolveRunnerEventCauseCode("送球間進塁", null, null, false))
    }

    @Test
    fun resolveRunnerEventCauseCode_preservesPrefixAndSuffixOnOut() {
        assertEquals("1-3-6-3 T.O", resolveRunnerEventCauseCode("挟殺(アウト)", null, "1-3-6-3", true))
        assertEquals("7-4 T.O", resolveRunnerEventCauseCode("走塁死", null, "7-4", true))
        assertEquals("T.O", resolveRunnerEventCauseCode("走塁死", null, null, true))
        assertEquals("CS 2-6", resolveRunnerEventCauseCode("盗塁死", null, "2-6", true))
        assertEquals("CS", resolveRunnerEventCauseCode("盗塁死", null, null, true))
        assertEquals("ケ1-3 T.O", resolveRunnerEventCauseCode("牽制死", null, "1-3", true))
        assertEquals("ケ T.O", resolveRunnerEventCauseCode("牽制死", null, null, true))
    }

    @Test
    fun resolveRunnerEventCauseCode_formatsObstructionAndInterference() {
        assertEquals("4OB", resolveRunnerEventCauseCode("走塁妨害", 4, null, false))
        assertEquals("4OB", resolveRunnerEventCauseCode("走塁妨害", null, "4", false))
        assertEquals("OB", resolveRunnerEventCauseCode("走塁妨害", null, null, false))
        assertEquals("IP-4", resolveRunnerEventCauseCode("守備妨害", null, "4", true))
        assertEquals("IP", resolveRunnerEventCauseCode("守備妨害", null, null, true))
    }

    @Test
    fun shouldAllowFollowUpRunnerEvent_trueWhenRunnersRemainAndUnderThreeOuts() {
        // 1アウト3塁で振り逃げ(アウト)→打者アウト(2アウト)だが3塁走者が残るので続けて入力可能
        assertTrue(
            shouldAllowFollowUpRunnerEvent(
                outsBefore = 1,
                batterDest = 0,
                hasRunner1 = false, runner1Dest = null,
                hasRunner2 = false, runner2Dest = null,
                hasRunner3 = true, runner3Dest = 3
            )
        )
    }

    @Test
    fun shouldAllowFollowUpRunnerEvent_falseOnThirdOutOrNoRunnersLeft() {
        // 2アウトで打者アウト → 3アウトなので不可
        assertFalse(
            shouldAllowFollowUpRunnerEvent(
                outsBefore = 2,
                batterDest = 0,
                hasRunner1 = true, runner1Dest = 1,
                hasRunner2 = false, runner2Dest = null,
                hasRunner3 = false, runner3Dest = null
            )
        )
        // 本塁打で全員生還 → 塁上に走者なしなので不可
        assertFalse(
            shouldAllowFollowUpRunnerEvent(
                outsBefore = 0,
                batterDest = 4,
                hasRunner1 = true, runner1Dest = 4,
                hasRunner2 = false, runner2Dest = null,
                hasRunner3 = false, runner3Dest = null
            )
        )
    }

    @Test
    fun applyPlayRecordEdit_updatesSequenceMemoAndClearsPending() {
        val original = PitchRecord(
            id = 100L,
            gameId = 1L,
            inning = 2,
            isTop = true,
            batterId = 10L,
            pitcherId = 20L,
            pitchNumberInAtBat = 3,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "ゴロ",
            runnerStatusBefore = "100",
            runnerStatusAfter = "000",
            isPending = true,
            memo = "送球つなぎ不明"
        )

        val edited = applyPlayRecordEdit(
            record = original,
            selectedFielders = listOf(6, 4, 3),
            memo = "  6-4-3 併殺確認済み  ",
            isPending = false
        )

        assertEquals("6-4-3", edited.playSequence)
        assertEquals(6, edited.fielderInvolved)
        assertEquals("6-4-3 併殺確認済み", edited.memo)
        assertFalse(edited.isPending)
    }

    @Test
    fun applyPlayRecordEdit_syncsErrorFielderWhenErrorPlay() {
        val errorRecord = PitchRecord(
            id = 101L,
            gameId = 1L,
            inning = 3,
            isTop = false,
            batterId = 11L,
            pitcherId = 21L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "エラー",
            playResultDetail = "エラー",
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            isPending = true
        )

        val edited = applyPlayRecordEdit(
            record = errorRecord,
            selectedFielders = listOf(5, 3),
            memo = "サード悪送球",
            isPending = false
        )

        assertEquals("5-3", edited.playSequence)
        assertEquals(5, edited.fielderInvolved)
        assertEquals(5, edited.errorFielder)
        assertFalse(edited.isPending)
    }

    @Test
    fun scoreEntryUiState_filtersPendingRecords() {
        val pending = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true, batterId = 1L, pitcherId = 2L,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ",
            runnerStatusBefore = "000", runnerStatusAfter = "000", isPending = true, memo = "要確認"
        )
        val normal = pending.copy(id = 2L, isPending = false, memo = "")
        val uiState = ScoreEntryUiState(pitchRecords = listOf(pending, normal))

        assertEquals(1, uiState.pendingRecords.size)
        assertEquals(1L, uiState.pendingRecords.first().id)
    }

    @Test
    fun formatPlaySequenceWithBaseCover_formatsValidSuffixesAndIgnoresInvalid() {
        assertEquals("3A", formatPlaySequenceWithBaseCover(listOf(3), "A"))
        assertEquals("3-1A", formatPlaySequenceWithBaseCover(listOf(3, 1), "A"))
        assertEquals("6B", formatPlaySequenceWithBaseCover(listOf(6), "b"))
        assertEquals("2-1H", formatPlaySequenceWithBaseCover(listOf(2, 1), "H"))
        assertEquals("6-3", formatPlaySequenceWithBaseCover(listOf(6, 3), null))
        assertEquals("6-3", formatPlaySequenceWithBaseCover(listOf(6, 3), "Z"))
        assertEquals(null, formatPlaySequenceWithBaseCover(emptyList(), "A"))
    }

    @Test
    fun delayedSteal_isAvailableForSingleRunnerAndResolvesToDs() {
        val generalSingle = availableRunnerEvents(RunnerEventContext.GENERAL, runnerCount = 1)
        assertTrue("ディレードスチール" in generalSingle)
        assertEquals("DS", resolveRunnerEventCauseCode("ディレードスチール", null, null, false))
    }

    @Test
    fun tier3Formatters_formatForceOutRundownOverrunAndDeflections() {
        val symbols = ScorebookSymbols(forceOut = "F.O", touchOut = "T.O", error = "E")

        assertEquals("6-4 F.O", formatRunnerOutCause("6-4", isForceOut = true, symbols = symbols))
        assertEquals("6-4 T.O", formatRunnerOutCause("6-4", isForceOut = false, symbols = symbols))
        assertEquals("F.O", formatRunnerOutCause(null, isForceOut = true, symbols = symbols))

        assertEquals(
            "6.2.5.1.4-5 T.O",
            formatRundownSequence(listOf(6, 2, 5, 1, 4, 5), isErrorSafe = false, symbols = symbols)
        )
        assertEquals(
            "6.2.5.1.4-5E",
            formatRundownSequence(listOf(6, 2, 5, 1, 4, 5), isErrorSafe = true, symbols = symbols)
        )
        assertEquals("-6 T.O", formatOverrunOutSequence(6, symbols = symbols))

        assertEquals(
            "1・4-3",
            formatPlaySequenceWithDeflections(listOf(1, 4, 3), deflectedBoundaryIndices = setOf(0))
        )
        assertEquals(
            "1・4-3A",
            formatPlaySequenceWithDeflections(listOf(1, 4, 3), deflectedBoundaryIndices = setOf(0), baseCoverSuffix = "A")
        )
        assertEquals(listOf(1, 4, 3), extractFielderNumbers("1・4-3"))
        assertEquals(listOf(6, 2, 5, 1, 4, 5), extractFielderNumbers("6.2.5.1.4-5"))
        assertEquals(listOf(6), extractFielderNumbers("-6"))
        assertEquals(listOf(3, 1), extractFielderNumbers("3-1A"))

        assertEquals("6.2.5.1.4-5 T.O", resolveRunnerEventCauseCode("挟殺死", null, "6.2.5.1.4-5", isOut = true, symbols = symbols))
        assertEquals("6.2.5.1.4-5E", resolveRunnerEventCauseCode("挟殺エラー", 5, "6.2.5.1.4-5", isOut = false, symbols = symbols))
        assertEquals("-6 T.O", resolveRunnerEventCauseCode("オーバーラン死", null, "-6", isOut = true, symbols = symbols))
        assertEquals("6-4 F.O", resolveRunnerEventCauseCode("走塁死", null, "6-4", isOut = true, isForceOut = true, symbols = symbols))
        assertEquals("ケ3E", resolveRunnerEventCauseCode("けん制悪送球", 3, "3", isOut = false, symbols = symbols))
        assertEquals("ケ1E-3", resolveRunnerEventCauseCode("けん制悪送球", 1, "3", isOut = false, symbols = symbols))
    }

    @Test
    fun defaultAccompanyingPitchForRunnerEvent_suggestsBallOnlyOnWpAndPbUnderThreeBalls() {
        assertEquals("ボール", defaultAccompanyingPitchForRunnerEvent("暴投", RunnerEventContext.GENERAL, 0))
        assertEquals("ボール", defaultAccompanyingPitchForRunnerEvent("暴投", RunnerEventContext.GENERAL, 2))
        assertEquals("ボール", defaultAccompanyingPitchForRunnerEvent("捕逸", RunnerEventContext.GENERAL, 1))
        assertNull(defaultAccompanyingPitchForRunnerEvent("暴投", RunnerEventContext.GENERAL, 3))
        assertNull(defaultAccompanyingPitchForRunnerEvent("捕逸", RunnerEventContext.GENERAL, 3))
        assertNull(defaultAccompanyingPitchForRunnerEvent("盗塁", RunnerEventContext.GENERAL, 0))
        assertNull(defaultAccompanyingPitchForRunnerEvent("盗塁死", RunnerEventContext.GENERAL, 0))
        assertNull(defaultAccompanyingPitchForRunnerEvent("重盗", RunnerEventContext.GENERAL, 0))
        assertNull(defaultAccompanyingPitchForRunnerEvent("暴投", RunnerEventContext.AFTER_BATTED_PLAY, 0))
        assertNull(defaultAccompanyingPitchForRunnerEvent("捕逸", RunnerEventContext.AFTER_BATTED_PLAY, 0))
    }
}
