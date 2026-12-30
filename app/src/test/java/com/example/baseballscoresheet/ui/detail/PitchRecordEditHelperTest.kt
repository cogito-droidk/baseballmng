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

    @Test
    fun applyPlayResultEdit_clearsSecondaryErrorFielderWhenEditedToNonError() {
        val errorRecord = sampleRecord(
            playResultType = "エラー",
            playResultDetail = "エラー"
        ).copy(
            errorFielder = 6,
            secondaryErrorFielder = 3,
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false, cause = "E"))
        )
        val editedToSingle = PitchRecordEditHelper.applyPlayResultEdit(
            record = errorRecord,
            newDetail = "単打",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertNull(editedToSingle.errorFielder)
        assertNull(editedToSingle.secondaryErrorFielder)

        val runnerErrorRecord = sampleRecord(
            pitchResult = "走塁イベント",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "その他",
            playResultDetail = "盗塁+送球エラー"
        ).copy(
            secondaryErrorFielder = 4,
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 1, toBase = 3, isOut = false))
        )
        val editedToSteal = PitchRecordEditHelper.applyPlayResultEdit(
            record = runnerErrorRecord,
            newDetail = "盗塁",
            fielderInvolved = 2,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertNull(editedToSteal.secondaryErrorFielder)
    }

    @Test
    fun applyPlayResultEdit_syncsManualRunsScoredIncreaseAndDecreaseWithMovements() {
        val singleWithRunners = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            runsScored = 0,
            runnerStatusBefore = "110",
            runnerStatusAfter = "111",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 2, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 3, isOut = false)
            )
        )
        val increased = PitchRecordEditHelper.applyPlayResultEdit(
            record = singleWithRunners,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(1, increased.runsScored)
        assertEquals(1, increased.runnerMovements.count { !it.isOut && it.toBase == 4 })
        assertEquals(4, increased.runnerMovements.first { it.playerId == 12L }.toBase)

        val decreased = PitchRecordEditHelper.applyPlayResultEdit(
            record = increased,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(0, decreased.runsScored)
        assertEquals(0, decreased.runnerMovements.count { !it.isOut && it.toBase == 4 })
        assertEquals(3, decreased.runnerMovements.first { it.playerId == 12L }.toBase)
    }

    @Test
    fun applyPlayResultEdit_downgradesExistingRunnersWhenHomeRunEditedDown() {
        val hrRecord = sampleRecord(
            playResultType = "安打",
            playResultDetail = "本塁打"
        ).copy(
            runsScored = 2,
            rbi = 2,
            runnerStatusBefore = "100",
            runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 4, isOut = false),
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 4, isOut = false)
            )
        )
        val downgradedToSingle = PitchRecordEditHelper.applyPlayResultEdit(
            record = hrRecord,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 2, // 編集前の値のまま渡されても再計算される
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(0, downgradedToSingle.runsScored)
        assertEquals(1, downgradedToSingle.runnerMovements.first { it.fromBase == 0 }.toBase)
        assertEquals(2, downgradedToSingle.runnerMovements.first { it.fromBase == 1 }.toBase)
        assertEquals("110", downgradedToSingle.runnerStatusAfter)

        val downgradedToOut = PitchRecordEditHelper.applyPlayResultEdit(
            record = hrRecord,
            newDetail = "フライ",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 2,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(0, downgradedToOut.runsScored)
        assertTrue(downgradedToOut.runnerMovements.first { it.fromBase == 0 }.isOut)
        assertEquals(1, downgradedToOut.runnerMovements.first { it.fromBase == 1 }.toBase)
        assertEquals("100", downgradedToOut.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_doubleAndTriplePlay_syncOutsRecordedWithCap() {
        val groundoutWithRunners = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            outsBefore = 0,
            outsRecorded = 1,
            runnerStatusBefore = "110",
            runnerStatusAfter = "011",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 0, isOut = true, outCount = 1),
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 2, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 3, isOut = false)
            )
        )
        val dp = PitchRecordEditHelper.applyPlayResultEdit(
            record = groundoutWithRunners,
            newDetail = "併殺打",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(2, dp.outsRecorded)
        assertEquals(2, dp.runnerMovements.count { it.isOut })

        val tp = PitchRecordEditHelper.applyPlayResultEdit(
            record = groundoutWithRunners,
            newDetail = "三重殺",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(3, tp.outsRecorded)
        assertEquals(3, tp.runnerMovements.count { it.isOut })

        // 2アウトからの三重殺編集でも上限は 3 - outsBefore = 1
        val cappedTp = PitchRecordEditHelper.applyPlayResultEdit(
            record = groundoutWithRunners.copy(outsBefore = 2),
            newDetail = "三重殺",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(1, cappedTp.outsRecorded)
    }

    @Test
    fun normalizeHalfInningAfterEdit_recomputesOutsStatusAndRemapsBatterId() {
        val r1 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 1L,
            batterId = 99L, // 10L -> 99L に変更済み想定
            outsBefore = 0,
            outsRecorded = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 99L, fromBase = 0, toBase = 1, isOut = false))
        )
        val r2 = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            id = 2L,
            batterId = 11L,
            outsBefore = 1, // 編集前の誤った値
            outsRecorded = 1,
            runnerStatusBefore = "000", // 編集前の誤った値
            runnerStatusAfter = "010",
            runnerMovements = listOf(
                RunnerMovement(playerId = 11L, fromBase = 0, toBase = 0, isOut = true, outCount = 1),
                RunnerMovement(playerId = 10L, fromBase = 1, toBase = 2, isOut = false) // 旧打者IDが残っている
            )
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r1, r2),
            inning = 2,
            isTop = true,
            oldBatterId = 10L,
            newBatterId = 99L,
            editedRecordId = 1L
        )
        val updatedR2 = normalized.first { it.id == 2L }
        assertEquals(0, updatedR2.outsBefore)
        assertEquals("100", updatedR2.runnerStatusBefore)
        assertEquals(99L, updatedR2.runnerMovements.first { it.fromBase == 1 }.playerId)
    }

    @Test
    fun syncAtBatRunnerState_handlesInfieldAndBuntHitsAsFirstBaseSafe() {
        val outRecord = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            runnerStatusBefore = "000",
            runnerStatusAfter = "000",
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 0, toBase = 0, isOut = true, outCount = 1))
        )
        val infieldHit = PitchRecordEditHelper.applyPlayResultEdit(
            record = outRecord,
            newDetail = "内野安打",
            fielderInvolved = 6,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val buntHit = PitchRecordEditHelper.applyPlayResultEdit(
            record = outRecord,
            newDetail = "バント安打",
            fielderInvolved = 5,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(1, infieldHit.runnerMovements.first { it.fromBase == 0 }.toBase)
        assertFalse(infieldHit.runnerMovements.first { it.fromBase == 0 }.isOut)
        assertEquals("100", infieldHit.runnerStatusAfter)

        assertEquals(1, buntHit.runnerMovements.first { it.fromBase == 0 }.toBase)
        assertFalse(buntHit.runnerMovements.first { it.fromBase == 0 }.isOut)
        assertEquals("100", buntHit.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_avoidsDuplicateThirdBaseOnHrDowngradeAndRunReduction() {
        val hrLoaded = sampleRecord(
            playResultType = "安打",
            playResultDetail = "本塁打"
        ).copy(
            runsScored = 3,
            rbi = 3,
            runnerStatusBefore = "011",
            runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 4, isOut = false),
                RunnerMovement(playerId = 11L, fromBase = 2, toBase = 4, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 3, toBase = 4, isOut = false)
            )
        )
        val downgraded = PitchRecordEditHelper.applyPlayResultEdit(
            record = hrLoaded,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 3,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val occupiedAfterDowngrade = downgraded.runnerMovements.filter { !it.isOut && it.toBase in 1..3 }.map { it.toBase }
        assertEquals(occupiedAfterDowngrade.size, occupiedAfterDowngrade.toSet().size)

        val reduced = PitchRecordEditHelper.applyPlayResultEdit(
            record = hrLoaded,
            newDetail = "本塁打",
            fielderInvolved = 8,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val occupiedAfterReduce = reduced.runnerMovements.filter { !it.isOut && it.toBase in 1..3 }.map { it.toBase }
        assertEquals(1, reduced.runsScored)
        assertEquals(occupiedAfterReduce.size, occupiedAfterReduce.toSet().size)
    }

    @Test
    fun normalizeHalfInningAfterEdit_removesGhostRunnersMissingFromPreviousStatus() {
        val r2AfterDelete = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 2L,
            batterId = 11L,
            outsBefore = 0,
            outsRecorded = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "110",
            runnerMovements = listOf(
                RunnerMovement(playerId = 11L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 99L, fromBase = 1, toBase = 2, isOut = false) // 削除で1塁に存在しない幽霊走者
            )
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r2AfterDelete),
            inning = 2,
            isTop = true
        )
        val updated = normalized.first { it.id == 2L }
        assertEquals(1, updated.runnerMovements.size)
        assertEquals(11L, updated.runnerMovements.first().playerId)
        assertEquals("100", updated.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_grandSlamReducedToZeroRuns_returnsErrorAndKeepsOriginal() {
        val grandSlam = sampleRecord(
            playResultType = "安打",
            playResultDetail = "本塁打"
        ).copy(
            runsScored = 4,
            rbi = 4,
            runnerStatusBefore = "111",
            runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 4, isOut = false),
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 4, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 4, isOut = false),
                RunnerMovement(playerId = 13L, fromBase = 3, toBase = 4, isOut = false)
            )
        )
        val outcome = PitchRecordEditHelper.applyPlayResultEditWithValidation(
            record = grandSlam,
            newDetail = "本塁打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("塁がすべて埋まっているため得点を減らせません", outcome.errorMessage)
        assertEquals(grandSlam, outcome.record)
    }

    @Test
    fun applyPlayResultEdit_walkWithForcedRunnersToStrikeout_syncsPitchMetaRunnersStatsAndNextOutsBefore() {
        val walkLoaded = sampleRecord(
            pitchResult = "ボール",
            eventType = PitchRecord.EVENT_PITCH,
            playResultType = "四死球",
            playResultDetail = "四球"
        ).copy(
            id = 10L,
            outsBefore = 1,
            outsRecorded = 0,
            runsScored = 1,
            rbi = 1,
            runnerStatusBefore = "111",
            runnerStatusAfter = "111",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 2, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 2, toBase = 3, isOut = false),
                RunnerMovement(playerId = 13L, fromBase = 3, toBase = 4, isOut = false)
            )
        )
        val nextRecord = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            id = 11L,
            batterId = 14L,
            outsBefore = 1,
            outsRecorded = 1,
            runnerStatusBefore = "111",
            runnerStatusAfter = "111",
            runnerMovements = listOf(
                RunnerMovement(playerId = 14L, fromBase = 0, toBase = 0, isOut = true, outCount = 2)
            )
        )

        val swinging = PitchRecordEditHelper.applyPlayResultEdit(
            record = walkLoaded,
            newDetail = "空振り三振",
            fielderInvolved = 2,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("ストライク", swinging.pitchResult)
        assertEquals(PitchRecord.PITCH_SUB_SWING, swinging.pitchSubType)
        assertEquals("アウト", swinging.playResultType)
        assertEquals(1, swinging.outsRecorded)
        assertEquals(0, swinging.runsScored)
        assertEquals(0, swinging.rbi)
        assertEquals("111", swinging.runnerStatusAfter)
        assertTrue(swinging.runnerMovements.first { it.fromBase == 0 }.isOut)
        assertEquals(1, swinging.runnerMovements.first { it.fromBase == 1 }.toBase)
        assertEquals(2, swinging.runnerMovements.first { it.fromBase == 2 }.toBase)
        assertEquals(3, swinging.runnerMovements.first { it.fromBase == 3 }.toBase)

        val called = PitchRecordEditHelper.applyPlayResultEdit(
            record = walkLoaded,
            newDetail = "見逃し三振",
            fielderInvolved = 2,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("ストライク", called.pitchResult)
        assertEquals(PitchRecord.PITCH_SUB_CALLED, called.pitchSubType)
        assertEquals(1, called.outsRecorded)
        assertEquals(0, called.runsScored)
        assertEquals(0, called.rbi)

        val priorOutAndLoaded = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            id = 9L,
            batterId = 9L,
            outsBefore = 0,
            outsRecorded = 1,
            runsScored = 0,
            rbi = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = "111",
            runnerMovements = emptyList()
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(priorOutAndLoaded, swinging, nextRecord),
            inning = 2,
            isTop = true,
            editedRecordId = swinging.id
        )
        val updatedNext = normalized.first { it.id == nextRecord.id }
        assertEquals(2, updatedNext.outsBefore)
    }

    @Test
    fun resolvePitchMetaForDetail_normalizesDoubleToWalkAndWalkToGenericStrikeout() {
        val doubleRecord = sampleRecord(
            pitchResult = "インプレイ",
            eventType = PitchRecord.EVENT_AT_BAT,
            playResultType = "安打",
            playResultDetail = "二塁打"
        )
        val toWalk = PitchRecordEditHelper.applyPlayResultEdit(
            record = doubleRecord,
            newDetail = "四球",
            fielderInvolved = null,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(PitchRecord.EVENT_PITCH, toWalk.eventType)
        assertEquals("ボール", toWalk.pitchResult)
        assertNull(toWalk.pitchSubType)

        val toGenericK = PitchRecordEditHelper.applyPlayResultEdit(
            record = toWalk,
            newDetail = "三振",
            fielderInvolved = 2,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("ストライク", toGenericK.pitchResult)
        assertEquals(PitchRecord.PITCH_SUB_SWING, toGenericK.pitchSubType)
    }

    @Test
    fun applyPlayResultEdit_foulFlyDropErrorPreservesErrorFielder() {
        val foulDrop = sampleRecord(
            pitchResult = "ファウル",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "エラー",
            playResultDetail = "ファウル落球エラー"
        ).copy(
            fielderInvolved = 3,
            errorFielder = 3,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = false
        )
        val edited = PitchRecordEditHelper.applyPlayResultEdit(
            record = foulDrop,
            newDetail = "ファウル落球エラー",
            fielderInvolved = 3,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = false,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals(3, edited.errorFielder)
        assertEquals("ファウル落球エラー", edited.playResultDetail)
    }

    @Test
    fun normalizeHalfInningAfterEdit_middlePitchDoesNotWarpToStaleStatusAfterTripleToWalk() {
        val r1Walk = sampleRecord(
            playResultType = "四死球",
            playResultDetail = "四球"
        ).copy(
            id = 1L,
            batterId = 10L,
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false))
        )
        val r2MiddlePitch = sampleRecord(
            pitchResult = "ボール",
            eventType = PitchRecord.EVENT_PITCH,
            playResultType = null,
            playResultDetail = null
        ).copy(
            id = 2L,
            batterId = 11L,
            runnerStatusBefore = "001", // 三塁打当時の古い値
            runnerStatusAfter = "001",  // 三塁打当時の古い値
            runnerMovements = emptyList()
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r1Walk, r2MiddlePitch),
            inning = 2,
            isTop = true,
            editedRecordId = 1L
        )
        val updatedPitch = normalized.first { it.id == 2L }
        assertEquals("100", updatedPitch.runnerStatusBefore)
        assertEquals("100", updatedPitch.runnerStatusAfter)
    }

    @Test
    fun normalizeHalfInningAfterEdit_prunesDownstreamMoveWhenBaseOccupiedByDifferentPlayer() {
        val r1 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 1L,
            batterId = 20L, // 上流編集で 10L -> 20L に変わった想定
            runnerStatusBefore = "000",
            runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 20L, fromBase = 0, toBase = 1, isOut = false))
        )
        val r2 = sampleRecord(
            pitchResult = "走塁イベント",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "その他",
            playResultDetail = "盗塁"
        ).copy(
            id = 2L,
            batterId = 10L,
            runnerStatusBefore = "100",
            runnerStatusAfter = "010",
            runnerMovements = listOf(RunnerMovement(playerId = 10L, fromBase = 1, toBase = 2, isOut = false, cause = "S"))
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r1, r2),
            inning = 2,
            isTop = true,
            editedRecordId = 1L
        )
        val updatedR2 = normalized.first { it.id == 2L }
        assertTrue(updatedR2.runnerMovements.isEmpty())
        assertEquals("100", updatedR2.runnerStatusAfter)
        assertEquals("その他進塁", updatedR2.playResultDetail)
    }

    @Test
    fun normalizeHalfInningAfterEdit_pushesOccupiedRunnerAndMatchesReducerAndSheet() {
        val r1 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 1L, inning = 1, isTop = true, batterId = 1001L, battingOrder = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1, isOut = false))
        )
        val r2 = sampleRecord(
            playResultType = "その他",
            playResultDetail = "振り逃げ(セーフ)"
        ).copy(
            id = 2L, inning = 1, isTop = true, batterId = 1002L, battingOrder = 2,
            runnerStatusBefore = "100", runnerStatusAfter = "100",
            outsRecorded = 0,
            runnerMovements = listOf(RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 1, isOut = false, cause = "K"))
        )
        val r3Change = sampleRecord(
            pitchResult = "チェンジ",
            eventType = PitchRecord.EVENT_INNING_CHANGE,
            playResultType = "その他",
            playResultDetail = "攻守交代"
        ).copy(
            id = 3L, inning = 1, isTop = false, batterId = 0L, pitcherId = 0L,
            runnerStatusBefore = "110", runnerStatusAfter = "000",
            runnerMovements = emptyList()
        )
        val normalizedMap = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r1, r2),
            inning = 1,
            isTop = true,
            editedRecordId = 2L
        ).associateBy { it.id }
        val finalRecords = listOf(r1, r2).map { normalizedMap[it.id] ?: it } + r3Change
        val updatedR2 = finalRecords.first { it.id == 2L }
        assertEquals("110", updatedR2.runnerStatusAfter)
        assertTrue(updatedR2.runnerMovements.any { it.playerId == 1001L && it.fromBase == 1 && it.toBase == 2 })

        val vTeam = com.example.baseballscoresheet.data.Team(id = 1L, name = "V", abbreviation = "V", isMyTeam = true)
        val hTeam = com.example.baseballscoresheet.data.Team(id = 2L, name = "H", abbreviation = "H", isMyTeam = false)
        val vPlayers = (1..9).map {
            com.example.baseballscoresheet.data.Player(id = 1000L + it, teamId = 1L, name = "V$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打")
        }
        val hPlayers = (1..9).map {
            com.example.baseballscoresheet.data.Player(id = 2000L + it, teamId = 2L, name = "H$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打")
        }
        val game = com.example.baseballscoresheet.data.Game(
            id = 1L, date = "2026-10-01", homeTeamId = 2L, visitorTeamId = 1L, location = "", memo = "", isFinished = true
        )
        val lineups = vPlayers.mapIndexed { idx, p ->
            com.example.baseballscoresheet.data.GameLineup(1L, p.id, 1L, idx + 1, "セカンド", true)
        } + hPlayers.mapIndexed { idx, p ->
            com.example.baseballscoresheet.data.GameLineup(1L, p.id, 2L, idx + 1, "ピッチャー", true)
        }
        val live = com.example.baseballscoresheet.ui.score.GameStateReducer.reduceGameState(game, lineups, finalRecords)
        val sheet = com.example.baseballscoresheet.ui.score.GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam, homeTeam = hTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = finalRecords
        )
        assertEquals(live.visitorTotalRuns, sheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals(live.visitorTeamStats.leftOnBase, sheet.rows.sumOf { it.stats.leftOnBase })
    }

    @Test
    fun applyPlayResultEdit_runnerOutAndAdvanceBidirectionalToggle_syncsIsOutOutCountAndCause() {
        val pickoffOut = sampleRecord(
            pitchResult = "走塁イベント",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "アウト",
            playResultDetail = "牽制死"
        ).copy(
            outsBefore = 1,
            outsRecorded = 1,
            runnerStatusBefore = "100",
            runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 1, toBase = 1, isOut = true, outCount = 2, cause = "PO")
            )
        )

        val editedToSteal = PitchRecordEditHelper.applyPlayResultEdit(
            record = pickoffOut,
            newDetail = "盗塁",
            fielderInvolved = null,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val stealMv = editedToSteal.runnerMovements.single()
        assertFalse(stealMv.isOut)
        assertNull(stealMv.outCount)
        assertEquals(2, stealMv.toBase)
        assertEquals(0, editedToSteal.outsRecorded)
        assertEquals("010", editedToSteal.runnerStatusAfter)

        val revertedToPickoff = PitchRecordEditHelper.applyPlayResultEdit(
            record = editedToSteal,
            newDetail = "牽制死",
            fielderInvolved = null,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        val outMv = revertedToPickoff.runnerMovements.single()
        assertTrue(outMv.isOut)
        assertEquals(2, outMv.outCount)
        assertEquals(1, revertedToPickoff.outsRecorded)
        assertEquals("000", revertedToPickoff.runnerStatusAfter)
    }

    @Test
    fun applyPlayResultEdit_runnerEventPreservesStationaryRunnerOnOtherBase() {
        val stealWithRunnerOnThird = sampleRecord(
            pitchResult = "走塁イベント",
            eventType = PitchRecord.EVENT_RUNNER,
            playResultType = "その他",
            playResultDetail = "盗塁"
        ).copy(
            outsBefore = 1,
            outsRecorded = 0,
            runnerStatusBefore = "101", // 1塁と3塁に走者
            runnerStatusAfter = "011",
            runnerMovements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 1, toBase = 2, isOut = false, cause = "S")
            )
        )
        val edited = PitchRecordEditHelper.applyPlayResultEdit(
            record = stealWithRunnerOnThird,
            newDetail = "暴投",
            fielderInvolved = null,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("011", edited.runnerStatusAfter)
    }

    @Test
    fun normalizeHalfInningAfterEdit_neutralizesPlaysAfterThirdOutInSameHalfInning() {
        val out1 = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            id = 1L, inning = 1, isTop = true, batterId = 1001L, battingOrder = 1,
            outsBefore = 0, outsRecorded = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            runnerMovements = listOf(RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 0, isOut = true, outCount = 1))
        )
        val out2 = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "フライ"
        ).copy(
            id = 2L, inning = 1, isTop = true, batterId = 1002L, battingOrder = 2,
            outsBefore = 1, outsRecorded = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            runnerMovements = listOf(RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 0, isOut = true, outCount = 2))
        )
        val single = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 3L, inning = 1, isTop = true, batterId = 1003L, battingOrder = 3,
            outsBefore = 2, outsRecorded = 0,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 1003L, fromBase = 0, toBase = 1, isOut = false))
        )
        val thirdOut = sampleRecord(
            playResultType = "アウト",
            playResultDetail = "ゴロ"
        ).copy(
            id = 4L, inning = 1, isTop = true, batterId = 1004L, battingOrder = 4,
            outsBefore = 2, outsRecorded = 1,
            runnerStatusBefore = "100", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 1004L, fromBase = 0, toBase = 0, isOut = true, outCount = 3))
        )
        val trailingHit = sampleRecord(
            playResultType = "安打",
            playResultDetail = "本塁打"
        ).copy(
            id = 5L, inning = 1, isTop = true, batterId = 1005L, battingOrder = 5,
            outsBefore = 2, outsRecorded = 0, runsScored = 2, rbi = 2,
            runnerStatusBefore = "100", runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(playerId = 1003L, fromBase = 1, toBase = 4, isOut = false),
                RunnerMovement(playerId = 1005L, fromBase = 0, toBase = 4, isOut = false)
            )
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(out1, out2, single, thirdOut, trailingHit),
            inning = 1,
            isTop = true,
            editedRecordId = 4L
        )
        val updatedTrailing = normalized.first { it.id == 5L }
        assertEquals(3, updatedTrailing.outsBefore)
        assertEquals(0, updatedTrailing.outsRecorded)
        assertEquals(0, updatedTrailing.runsScored)
        assertEquals(0, updatedTrailing.rbi)
        assertTrue(updatedTrailing.runnerMovements.isEmpty())
        assertEquals("100", updatedTrailing.runnerStatusBefore)
        assertEquals("100", updatedTrailing.runnerStatusAfter)
    }

    @Test
    fun normalizeHalfInningAfterEdit_pushOnDouble_hasNoDuplicatePlayerIdsOrDuplicateBases() {
        val r1 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 1L, inning = 1, isTop = true, batterId = 101L, battingOrder = 1,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 101L, fromBase = 0, toBase = 1, isOut = false))
        )
        val r2 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "二塁打"
        ).copy(
            id = 2L, inning = 1, isTop = true, batterId = 102L, battingOrder = 2,
            runnerStatusBefore = "100", runnerStatusAfter = "010",
            runnerMovements = listOf(
                RunnerMovement(playerId = 102L, fromBase = 0, toBase = 2, isOut = false),
                RunnerMovement(playerId = 101L, fromBase = 1, toBase = 2, isOut = false) // 衝突して押し出しになる
            )
        )
        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r1, r2),
            inning = 1,
            isTop = true,
            editedRecordId = 2L
        )
        val updatedR2 = normalized.first { it.id == 2L }
        val playerIds = updatedR2.runnerMovements.map { it.playerId }
        val occupiedBases = updatedR2.runnerMovements.filter { !it.isOut && it.toBase in 1..3 }.map { it.toBase }
        assertEquals(playerIds.size, playerIds.toSet().size)
        assertEquals(occupiedBases.size, occupiedBases.toSet().size)
        assertEquals("011", updatedR2.runnerStatusAfter)
    }

    @Test
    fun normalizeHalfInningAfterEdit_prunesOrphanHomeRunScore_andMatchesAllThreeEngines() {
        val r1 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 1L, inning = 1, isTop = true, batterId = 1001L, battingOrder = 1,
            runsScored = 0, rbi = 0,
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1, isOut = false))
        )
        val r2 = sampleRecord(
            playResultType = "安打",
            playResultDetail = "単打"
        ).copy(
            id = 2L, inning = 1, isTop = true, batterId = 1002L, battingOrder = 2,
            runsScored = 1, rbi = 1, // 孤立 toBase==4 のせいで水増しされていた値
            runnerStatusBefore = "100", runnerStatusAfter = "110",
            runnerMovements = listOf(
                RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 1001L, fromBase = 1, toBase = 2, isOut = false),
                RunnerMovement(playerId = 9999L, fromBase = 3, toBase = 4, isOut = false) // 存在しない3塁走者の孤立生還
            )
        )
        val r3Change = sampleRecord(
            pitchResult = "チェンジ",
            eventType = PitchRecord.EVENT_INNING_CHANGE,
            playResultType = "その他",
            playResultDetail = "攻守交代"
        ).copy(
            id = 3L, inning = 1, isTop = false, batterId = 0L, pitcherId = 0L,
            runnerStatusBefore = "110", runnerStatusAfter = "000",
            runnerMovements = emptyList()
        )
        val normalizedMap = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
            allRecords = listOf(r1, r2),
            inning = 1,
            isTop = true,
            editedRecordId = 1L
        ).associateBy { it.id }
        val finalRecords = listOf(r1, r2).map { normalizedMap[it.id] ?: it } + r3Change
        val updatedR2 = finalRecords.first { it.id == 2L }
        assertEquals(0, updatedR2.runsScored)
        assertEquals(0, updatedR2.rbi)
        assertEquals("110", updatedR2.runnerStatusAfter)

        val vTeam = com.example.baseballscoresheet.data.Team(id = 1L, name = "V", abbreviation = "V", isMyTeam = true)
        val hTeam = com.example.baseballscoresheet.data.Team(id = 2L, name = "H", abbreviation = "H", isMyTeam = false)
        val vPlayers = (1..9).map {
            com.example.baseballscoresheet.data.Player(id = 1000L + it, teamId = 1L, name = "V$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打")
        }
        val hPlayers = (1..9).map {
            com.example.baseballscoresheet.data.Player(id = 2000L + it, teamId = 2L, name = "H$it", kana = "", defaultUniformNumber = it, throwBat = "右投右打")
        }
        val game = com.example.baseballscoresheet.data.Game(
            id = 1L, date = "2026-10-01", homeTeamId = 2L, visitorTeamId = 1L, location = "", memo = "", isFinished = true
        )
        val lineups = vPlayers.mapIndexed { idx, p ->
            com.example.baseballscoresheet.data.GameLineup(1L, p.id, 1L, idx + 1, "セカンド", true)
        } + hPlayers.mapIndexed { idx, p ->
            com.example.baseballscoresheet.data.GameLineup(1L, p.id, 2L, idx + 1, "ピッチャー", true)
        }
        val live = com.example.baseballscoresheet.ui.score.GameStateReducer.reduceGameState(game, lineups, finalRecords)
        val sheet = com.example.baseballscoresheet.ui.score.GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = vTeam, homeTeam = hTeam,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = finalRecords
        )
        val stats = com.example.baseballscoresheet.data.StatsCalculator.calculate(
            teams = listOf(vTeam, hTeam),
            players = vPlayers + hPlayers,
            games = listOf(game),
            pitchRecords = finalRecords,
            filter = com.example.baseballscoresheet.data.StatsFilterConfig(
                period = com.example.baseballscoresheet.data.StatsPeriodFilter.ALL
            )
        )
        assertEquals(0, live.visitorTotalRuns)
        assertEquals(0, sheet.inningColumnStats.values.sumOf { it.runs })
        assertEquals(0, stats.record.runsScored)
        assertEquals(2, live.visitorTeamStats.leftOnBase)
        assertEquals(2, sheet.rows.sumOf { it.stats.leftOnBase })
    }

    @Test
    fun normalizeHalfInningAfterEditWithImpact_reportsNeutralizedCountWhenOutsReachThree() {
        val r1 = sampleRecord(playResultType = "アウト", playResultDetail = "ゴロ")
            .copy(id = 1L, outsBefore = 0, outsRecorded = 1)
        val r2 = sampleRecord(playResultType = "アウト", playResultDetail = "併殺打")
            .copy(id = 2L, outsBefore = 1, outsRecorded = 2)
        val r3 = sampleRecord(playResultType = "安打", playResultDetail = "本塁打")
            .copy(id = 3L, outsBefore = 2, outsRecorded = 0, runsScored = 2, rbi = 2)
        val impact = PitchRecordEditHelper.normalizeHalfInningAfterEditWithImpact(
            allRecords = listOf(r1, r2, r3),
            inning = 2,
            isTop = true,
            editedRecordId = 2L
        )
        assertEquals(1, impact.neutralizedCount)
        val neutralizedR3 = impact.changedRecords.first { it.id == 3L }
        assertEquals(0, neutralizedR3.runsScored)
        assertEquals(0, neutralizedR3.rbi)
        assertEquals(3, neutralizedR3.outsBefore)
    }

    @Test
    fun formatFielderShort_supportsPositionTen() {
        assertEquals("中セ", PitchRecordEditHelper.formatFielderShort(10))
        assertEquals("中", PitchRecordEditHelper.formatFielderShort(8))
        assertEquals("", PitchRecordEditHelper.formatFielderShort(11))
    }

    @Test
    fun applyPlayResultEditWithValidation_recomputesEarnedRunAndKeepsHomeRunRunnersScored() {
        val errorRun = sampleRecord(playResultType = "エラー", playResultDetail = "エラー")
            .copy(
                runsScored = 1,
                isEarnedRun = false,
                runnerStatusBefore = "001",
                runnerStatusAfter = "100",
                runnerMovements = listOf(
                    RunnerMovement(playerId = 10L, fromBase = 0, toBase = 1, isOut = false, cause = "E"),
                    RunnerMovement(playerId = 12L, fromBase = 3, toBase = 4, isOut = false, scoredByError = true)
                )
            )
        val toSingle = PitchRecordEditHelper.applyPlayResultEditWithValidation(
            record = errorRun,
            newDetail = "単打",
            fielderInvolved = 7,
            rbi = 1,
            runsScored = 1,
            isEarnedRun = false,
            batterId = 10L,
            pitcherId = 20L
        ).record
        assertTrue(toSingle.isEarnedRun)
        assertFalse(toSingle.runnerMovements.first { it.playerId == 12L }.scoredByError)

        val singleToHr = PitchRecordEditHelper.applyPlayResultEditWithValidation(
            record = toSingle,
            newDetail = "本塁打",
            fielderInvolved = 8,
            rbi = 2,
            runsScored = 1,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        ).record
        assertTrue(singleToHr.runnerMovements.all { it.toBase == 4 && !it.isOut })
        assertEquals(2, singleToHr.runsScored)
    }

    @Test
    fun normalizeHalfInningAfterEditWithImpact_stopsBatterRemapAfterBattedAround() {
        val r1 = sampleRecord(playResultType = "安打", playResultDetail = "単打")
            .copy(id = 1L, batterId = 100L, runnerMovements = listOf(RunnerMovement(100L, 0, 1)))
        val r2 = sampleRecord(playResultType = "安打", playResultDetail = "単打")
            .copy(id = 2L, batterId = 10L, runnerMovements = listOf(RunnerMovement(10L, 0, 1)))
        val impact = PitchRecordEditHelper.normalizeHalfInningAfterEditWithImpact(
            allRecords = listOf(r1, r2),
            inning = 1,
            isTop = true,
            oldBatterId = 10L,
            newBatterId = 100L,
            editedRecordId = 1L
        )
        val r2After = impact.changedRecords.firstOrNull { it.id == 2L }
        assertTrue(r2After == null || r2After.runnerMovements.first().playerId == 10L)
    }
}
