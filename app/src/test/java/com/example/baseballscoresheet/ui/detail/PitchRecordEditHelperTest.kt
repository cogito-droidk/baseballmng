package com.example.baseballscoresheet.ui.detail

import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.ui.score.applyPlayRecordEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PitchRecordEditHelperTest {

    private fun sampleRecord(
        pitchResult: String = "インプレイ",
        eventType: String? = PitchRecord.EVENT_AT_BAT,
        playResultType: String? = "安打",
        playResultDetail: String? = "単打"
    ) = PitchRecord(
        id = 100L,
        gameId = 1L,
        inning = 2,
        isTop = true,
        batterId = 10L,
        pitcherId = 20L,
        pitchNumberInAtBat = 3,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = 6,
        rbi = 1,
        runsScored = 1,
        runnerStatusBefore = "010",
        runnerStatusAfter = "100",
        eventType = eventType
    )

    @Test
    fun isEditablePlayRecordFiltersOutPlainPitchesAndInningChanges() {
        val plainPitch = sampleRecord(
            pitchResult = "ボール",
            eventType = PitchRecord.EVENT_PITCH,
            playResultType = null,
            playResultDetail = null
        )
        val inningChange = sampleRecord(
            pitchResult = "チェンジ",
            eventType = PitchRecord.EVENT_INNING_CHANGE,
            playResultType = null,
            playResultDetail = null
        )
        val atBat = sampleRecord()
        val runnerEvent = sampleRecord(
            pitchResult = "走塁イベント",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "その他",
            playResultDetail = "盗塁"
        )

        assertFalse(PitchRecordEditHelper.isEditablePlayRecord(plainPitch))
        assertFalse(PitchRecordEditHelper.isEditablePlayRecord(inningChange))
        assertTrue(PitchRecordEditHelper.isEditablePlayRecord(atBat))
        assertTrue(PitchRecordEditHelper.isEditablePlayRecord(runnerEvent))
    }

    @Test
    fun applyPlayResultEditSwitchesHitToErrorAndUpdatesErrorFielder() {
        val original = sampleRecord()
        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = original,
            newDetail = "エラー",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 1,
            isEarnedRun = false,
            batterId = 11L,
            pitcherId = 21L
        )

        assertEquals("エラー", updated.playResultType)
        assertEquals("エラー", updated.playResultDetail)
        assertEquals(6, updated.fielderInvolved)
        assertEquals(6, updated.errorFielder)
        assertEquals(0, updated.rbi)
        assertEquals(1, updated.runsScored)
        assertFalse(updated.isEarnedRun)
        assertEquals(11L, updated.batterId)
        assertEquals(21L, updated.pitcherId)
    }

    @Test
    fun applyPlayResultEditClearsErrorFielderWhenChangedBackToHit() {
        val errorRecord = sampleRecord(playResultType = "エラー", playResultDetail = "エラー").copy(errorFielder = 5)
        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = errorRecord,
            newDetail = "二塁打",
            fielderInvolved = 7,
            rbi = 2,
            runsScored = 2,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )

        assertEquals("安打", updated.playResultType)
        assertEquals("二塁打", updated.playResultDetail)
        assertNull(updated.errorFielder)
        assertEquals(7, updated.fielderInvolved)
        assertEquals(2, updated.rbi)
        assertTrue(updated.isEarnedRun)
    }

    @Test
    fun resolvePlayResultType_matchesAllEditableResultDetails() {
        PitchRecordEditHelper.editableResultDetails.forEach { (detail, expectedType) ->
            assertEquals("Failed for detail=$detail", expectedType, PitchRecordEditHelper.resolvePlayResultType(detail))
        }
    }

    @Test
    fun resolvePlayResultType_handlesObstructionAndDropThirdStrikeAndRunnerEvents() {
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("守備妨害"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("走塁妨害"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("打撃妨害"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("ディレードスチール"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("振り逃げ(セーフ)"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("振り逃げ(アウト)"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("振り逃げ"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("反則打球"))
        assertEquals("安打", PitchRecordEditHelper.resolvePlayResultType("ランニング本塁打"))
        assertEquals("四死球", PitchRecordEditHelper.resolvePlayResultType("敬遠"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("牽制死"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("盗塁死"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("走塁死"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("ボーク"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("バント失敗"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("スリーバント失敗"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("ファウルフライ"))
    }

    @Test
    fun resolvePlayResultType_handlesAllRunnerEditableDetails() {
        PitchRecordEditHelper.editableRunnerOutDetails.forEach { detail ->
            assertEquals("Failed for runnerOut=$detail", "アウト", PitchRecordEditHelper.resolvePlayResultType(detail))
        }
        PitchRecordEditHelper.editableRunnerAdvanceDetails.forEach { detail ->
            assertEquals("Failed for runnerAdvance=$detail", "その他", PitchRecordEditHelper.resolvePlayResultType(detail))
        }
    }

    @Test
    fun applyPlayRecordEdit_syncsRunnerEventPlayResultType() {
        val runnerRecord = sampleRecord(
            pitchResult = "走塁イベント",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "その他",
            playResultDetail = "暴投"
        ).copy(
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 1, toBase = 2, isOut = false, cause = "WP"))
        )

        val changedToDelayedSteal = applyPlayRecordEdit(
            record = runnerRecord,
            selectedFielders = emptyList(),
            memo = "",
            isPending = false,
            newRunnerEventDetail = "ディレードスチール"
        )
        assertEquals("その他", changedToDelayedSteal.playResultType)
        assertEquals("ディレードスチール", changedToDelayedSteal.playResultDetail)
        assertEquals("DS", changedToDelayedSteal.runnerMovements.first().cause)

        val outRunnerRecord = runnerRecord.copy(
            playResultType = "アウト",
            playResultDetail = "走塁死",
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 1, toBase = 2, isOut = true, cause = "T.O"))
        )
        val changedToInterference = applyPlayRecordEdit(
            record = outRunnerRecord,
            selectedFielders = listOf(6),
            memo = "妨害",
            isPending = false,
            newRunnerEventDetail = "守備妨害"
        )
        assertEquals("アウト", changedToInterference.playResultType)
        assertEquals("守備妨害", changedToInterference.playResultDetail)
        assertEquals("IP-6", changedToInterference.runnerMovements.first().cause)
    }

    @Test
    fun resolvePlayResultType_supportsTier3Additions() {
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("三重殺"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("挟殺死"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("オーバーラン死"))
        assertEquals("その他", PitchRecordEditHelper.resolvePlayResultType("挟殺エラー"))
    }

    @Test
    fun editableRunnerOutDetails_includesLeavingBaseOut() {
        assertTrue(PitchRecordEditHelper.editableRunnerOutDetails.contains("離塁アウト"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("離塁アウト"))
    }

    @Test
    fun applyPlayResultEdit_singleToGroundout_syncsMovementsAndRunnerStatusAfter() {
        val hitRecord = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            runnerStatusBefore = "010",
            runnerStatusAfter = "101",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 3, isOut = false)
            )
        )

        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = hitRecord,
            newDetail = "ゴロ",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )

        assertEquals("アウト", updated.playResultType)
        assertEquals("ゴロ", updated.playResultDetail)
        val batterMove = updated.runnerMovements.first { it.fromBase == 0 }
        assertEquals(0, batterMove.toBase)
        assertTrue(batterMove.isOut)
        assertEquals("001", updated.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_groundoutToSingle_syncsMovementsAndRunnerStatusAfter() {
        val outRecord = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            runnerStatusBefore = "000",
            runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 0, isOut = true, outCount = 1)
            )
        )

        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = outRecord,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )

        assertEquals("安打", updated.playResultType)
        val batterMove = updated.runnerMovements.first { it.fromBase == 0 }
        assertEquals(1, batterMove.toBase)
        assertFalse(batterMove.isOut)
        assertNull(batterMove.outCount)
        assertEquals("100", updated.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_errorToSingle_clearsCauseAndErrorFielder() {
        val errorRecord = sampleRecord(
            playResultType = "エラー",
            playResultDetail = "エラー"
        ).copy(
            errorFielder = 6,
            isEarnedRun = false,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false, cause = "E")
            )
        )

        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = errorRecord,
            newDetail = "単打",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )

        assertEquals("安打", updated.playResultType)
        assertNull(updated.errorFielder)
        assertEquals("", updated.runnerMovements.first { it.fromBase == 0 }.cause)
        assertEquals("100", updated.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_hitWithAdditionalError_preservesErrorFielderWhenStillHit() {
        val hitPlusError = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            errorFielder = 9,
            rbi = 0,
            runsScored = 1,
            isEarnedRun = false,
            runnerStatusBefore = "010",
            runnerStatusAfter = "100",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 4, isOut = false, scoredByError = true)
            )
        )

        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = hitPlusError,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )

        assertEquals("安打", updated.playResultType)
        assertEquals(9, updated.errorFielder)
        assertEquals(1, updated.rbi)
        assertFalse(updated.runnerMovements.first { it.toBase == 4 }.scoredByError)
    }

    @Test
    fun applyPlayResultEdit_batterIdAndEarnedRun_syncRunnerMovements() {
        val record = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            isEarnedRun = true,
            runnerStatusBefore = "010",
            runnerStatusAfter = "100",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 4, isOut = false, scoredByError = false)
            )
        )

        val updated = PitchRecordEditHelper.applyPlayResultEdit(
            record = record,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = false,
            batterId = 99L,
            pitcherId = 20L
        )

        assertEquals(99L, updated.runnerMovements.first { it.fromBase == 0 }.playerId)
        assertTrue(updated.runnerMovements.first { it.toBase == 4 && !it.isOut }.scoredByError)
    }

    @Test
    fun applyPlayResultEdit_legacyEmptyMovementsAndSafeExtraBase_preserved() {
        val legacyRecord = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            runnerStatusAfter = "110",
            runnerMovements = emptyList()
        )
        val updatedLegacy = PitchRecordEditHelper.applyPlayResultEdit(
            record = legacyRecord,
            newDetail = "ゴロ",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("110", updatedLegacy.runnerStatusAfter)

        val doubleWithExtraBase = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            runnerStatusAfter = "001",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 3, isOut = false)
            )
        )
        val updatedExtraBase = PitchRecordEditHelper.applyPlayResultEdit(
            record = doubleWithExtraBase,
            newDetail = "二塁打",
            fielderInvolved = 7,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(3, updatedExtraBase.runnerMovements.first().toBase)
        assertEquals("001", updatedExtraBase.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_onBaseToOut_setsOutCountForSingleAndDoublePlay() {
        val hitRecord = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            outsBefore = 1,
            runnerStatusAfter = "100",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false, outCount = null)
            )
        )
        val editedOut = PitchRecordEditHelper.applyPlayResultEdit(
            record = hitRecord,
            newDetail = "ゴロ",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val batterMv = editedOut.runnerMovements.first { it.fromBase == 0 }
        assertTrue(batterMv.isOut)
        assertEquals(2, batterMv.outCount)

        val fcRecord = sampleRecord(
            playResultType = "野選",
            playResultDetail = "野選"
        ).copy(
            outsBefore = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "100",
            runnerMovements = listOf(
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 0, isOut = true, outCount = 1),
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false, outCount = null)
            )
        )
        val editedDp = PitchRecordEditHelper.applyPlayResultEdit(
            record = fcRecord,
            newDetail = "併殺打",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val dpBatterMv = editedDp.runnerMovements.first { it.fromBase == 0 }
        assertTrue(dpBatterMv.isOut)
        assertEquals(2, dpBatterMv.outCount)
    }

    @Test
    fun applyPlayResultEdit_toCatcherInterference_setsErrorFielderToCatcher() {
        val record = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "フライ"
        ).copy(
            errorFielder = null,
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 0, isOut = true, outCount = 1)
            )
        )
        val edited = PitchRecordEditHelper.applyPlayResultEdit(
            record = record,
            newDetail = "打撃妨害",
            fielderInvolved = 2,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = false,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("打撃妨害", edited.playResultDetail)
        assertEquals(2, edited.errorFielder)
    }

    @Test
    fun resolvePlayResultType_doesNotMisclassifyNonHitDetailContainingHitKanji() {
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("打球当たり"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("打者走塁死"))
        assertEquals("アウト", PitchRecordEditHelper.resolvePlayResultType("打順誤り"))
        assertEquals("安打", PitchRecordEditHelper.resolvePlayResultType("単打"))
        assertEquals("安打", PitchRecordEditHelper.resolvePlayResultType("内野安打"))
        assertEquals("安打", PitchRecordEditHelper.resolvePlayResultType("タイムリー"))
    }

    @Test
    fun applyPlayResultEdit_recalculatesOutsRecordedAndDowngradesExtraBaseHitToBase() {
        val outRecord = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            outsBefore = 1,
            outsRecorded = 1,
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 0, isOut = true, outCount = 2)
            )
        )
        val toError = PitchRecordEditHelper.applyPlayResultEdit(
            record = outRecord,
            newDetail = "エラー",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = false,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(0, toError.outsRecorded)
        assertEquals("100", toError.runnerStatusAfter)

        val hrRecord = sampleRecord(
            playResultType = "安打",
            playResultDetail = "本塁打"
        ).copy(
            outsBefore = 0,
            outsRecorded = 0,
            runsScored = 1,
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 4, isOut = false)
            ),
            runnerStatusAfter = "000"
        )
        val downgradedToSingle = PitchRecordEditHelper.applyPlayResultEdit(
            record = hrRecord,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(1, downgradedToSingle.runnerMovements.first().toBase)
        assertEquals("100", downgradedToSingle.runnerStatusAfter)
        assertEquals(0, downgradedToSingle.outsRecorded)

        val downgradedToDouble = PitchRecordEditHelper.applyPlayResultEdit(
            record = hrRecord,
            newDetail = "二塁打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(2, downgradedToDouble.runnerMovements.first().toBase)
        assertEquals("010", downgradedToDouble.runnerStatusAfter)

        val legacySafe = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(outsBefore = 1, outsRecorded = 0, runnerMovements = emptyList())
        val legacyToOut = PitchRecordEditHelper.applyPlayResultEdit(
            record = legacySafe,
            newDetail = "ゴロ",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = false,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(1, legacyToOut.outsRecorded)
    }
}
