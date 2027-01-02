package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FormCheckCompareLogic] および [FormCheckTrailLogic] の境界値・異常系単体テスト。
 */
class FormCheckCompareAndTrailLogicTest {

    // --- FormCheckCompareLogic ---

    @Test
    fun resolveAutoAlignKeyFrameMs_missingTargetKey_fallsBackToFocusItem() {
        val focus = FormCheckItemResult(
            key = "batting_head",
            title = "頭のブレ",
            rating = FormCheckRating.FOCUS,
            summary = "summary",
            coachingCue = "cue",
            keyFrameMs = 777L,
            priority = 1
        )
        val battingDiag = FormCheckDiagnosis(
            mode = FormCheckMode.BATTING,
            focusItem = focus,
            items = listOf(focus)
        )
        assertEquals(777L, FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(battingDiag))

        val pitchingFocus = focus.copy(key = "pitching_elbow", keyFrameMs = 999L)
        val pitchingDiag = FormCheckDiagnosis(
            mode = FormCheckMode.PITCHING,
            focusItem = pitchingFocus,
            items = emptyList()
        )
        assertEquals(999L, FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(pitchingDiag))
    }

    @Test
    fun computeSyncedPositions_zeroNegativeDurationAndExtremeOffset_clampsSafely() {
        val (l0, r0) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = -500L,
            offsetMs = 0L,
            leftDurationMs = 0L,
            rightDurationMs = -100L
        )
        assertEquals(0L, l0)
        assertEquals(0L, r0)

        val (lHigh, rHigh) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = 10_000L,
            offsetMs = -1_000_000L,
            leftDurationMs = 0L,
            rightDurationMs = -50L
        )
        assertEquals(1L, lHigh)
        assertEquals(1L, rHigh)

        val (lLow, rLow) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = 500L,
            offsetMs = 1_000_000L,
            leftDurationMs = 2_000L,
            rightDurationMs = 2_000L
        )
        assertEquals(500L, lLow)
        assertEquals(0L, rLow)
    }

    @Test
    fun computeVideoFitRect_invalidCanvasOrAspectRatio_returnsSafeRect() {
        val zeroCanvas = FormCheckCompareLogic.computeVideoFitRect(0f, 100f, 16f / 9f)
        assertEquals(VideoFitRect(0f, 0f, 0f, 0f), zeroCanvas)

        val negativeCanvas = FormCheckCompareLogic.computeVideoFitRect(100f, -50f, 16f / 9f)
        assertEquals(VideoFitRect(0f, 0f, 0f, 0f), negativeCanvas)

        val tinyAspect = FormCheckCompareLogic.computeVideoFitRect(320f, 180f, 0.005f)
        assertEquals(0f, tinyAspect.offsetX, 0.001f)
        assertEquals(0f, tinyAspect.offsetY, 0.001f)
        assertEquals(320f, tinyAspect.drawWidth, 0.001f)
        assertEquals(180f, tinyAspect.drawHeight, 0.001f)

        val negativeAspect = FormCheckCompareLogic.computeVideoFitRect(320f, 180f, -1.5f)
        assertEquals(320f, negativeAspect.drawWidth, 0.001f)
        assertEquals(180f, negativeAspect.drawHeight, 0.001f)
    }

    @Test
    fun resolveDefaultLoopRange_veryShortDurationAndOutOfBoundsAnchor_clampsSafely() {
        val item = FormCheckItemResult("batting_axis", "軸", FormCheckRating.OK, "", "", 5_000L, 1)
        val diag = FormCheckDiagnosis(FormCheckMode.BATTING, item, listOf(item))

        val zeroDur = FormCheckCompareLogic.resolveDefaultLoopRange(diag, durationMs = 0L)
        assertEquals(0L, zeroDur.startMs)
        assertEquals(1L, zeroDur.endMs)

        val shortDur = FormCheckCompareLogic.resolveDefaultLoopRange(diag, durationMs = 200L)
        assertEquals(0L, shortDur.startMs)
        assertEquals(200L, shortDur.endMs)

        val negAnchorDiag = diag.copy(
            focusItem = item.copy(keyFrameMs = -500L),
            items = listOf(item.copy(keyFrameMs = -500L))
        )
        val negAnchorRange = FormCheckCompareLogic.resolveDefaultLoopRange(negAnchorDiag, durationMs = 400L)
        assertEquals(0L, negAnchorRange.startMs)
        assertEquals(400L, negAnchorRange.endMs)
    }

    @Test
    fun updateLoopStartAndEnd_invertedInitialRangeAndShortDuration_staysValid() {
        val inverted = FormCheckLoopRange(startMs = 3_000L, endMs = 1_000L)

        val afterStart = FormCheckCompareLogic.updateLoopStart(inverted, newStartMs = 2_000L, durationMs = 4_000L)
        assertTrue(afterStart.startMs < afterStart.endMs)
        assertEquals(2_000L, afterStart.startMs)
        assertEquals(2_500L, afterStart.endMs)

        val afterEnd = FormCheckCompareLogic.updateLoopEnd(inverted, newEndMs = 1_500L, durationMs = 4_000L)
        assertTrue(afterEnd.startMs < afterEnd.endMs)
        assertEquals(1_000L, afterEnd.startMs)
        assertEquals(1_500L, afterEnd.endMs)

        val tinyStart = FormCheckCompareLogic.updateLoopStart(
            current = FormCheckLoopRange(50L, 100L),
            newStartMs = -20L,
            durationMs = 150L
        )
        assertEquals(0L, tinyStart.startMs)
        assertEquals(150L, tinyStart.endMs)

        val zeroEnd = FormCheckCompareLogic.updateLoopEnd(
            current = FormCheckLoopRange(0L, 0L),
            newEndMs = 500L,
            durationMs = 0L
        )
        assertEquals(0L, zeroEnd.startMs)
        assertEquals(1L, zeroEnd.endMs)
    }

    // --- FormCheckTrailLogic ---

    @Test
    fun clipBoundsAndAutoTrimmed_handleBoundaryAndInvalidValues() {
        val baseDiag = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, emptyList())
        val zeroDur = FormCheckRecord(
            id = 1L,
            playerId = null,
            mode = FormCheckMode.BATTING,
            videoUri = "",
            durationMs = 0L,
            measuredAt = 0L,
            frames = emptyList(),
            diagnosis = baseDiag,
            clipStartMs = -100L,
            clipEndMs = 0L
        )
        assertEquals(0L, FormCheckTrailLogic.effectiveClipStartMs(zeroDur))
        assertEquals(1L, FormCheckTrailLogic.effectiveClipEndMs(zeroDur))
        assertFalse(FormCheckTrailLogic.isAutoTrimmed(zeroDur))

        val endBeforeStart = zeroDur.copy(durationMs = 5_000L, clipStartMs = 3_000L, clipEndMs = 2_000L)
        assertEquals(3_000L, FormCheckTrailLogic.effectiveClipStartMs(endBeforeStart))
        assertEquals(5_000L, FormCheckTrailLogic.effectiveClipEndMs(endBeforeStart))
        assertTrue(FormCheckTrailLogic.isAutoTrimmed(endBeforeStart))

        val fullEnd = zeroDur.copy(durationMs = 5_000L, clipStartMs = 0L, clipEndMs = 5_000L)
        assertFalse(FormCheckTrailLogic.isAutoTrimmed(fullEnd))

        val overEnd = zeroDur.copy(durationMs = 5_000L, clipStartMs = 9_000L, clipEndMs = 12_000L)
        assertEquals(5_000L, FormCheckTrailLogic.effectiveClipStartMs(overEnd))
        assertEquals(5_000L, FormCheckTrailLogic.effectiveClipEndMs(overEnd))
    }

    @Test
    fun computeAutoTrimWindow_emptySingleFrameAndLowVisibility_fallbacksSafely() {
        val negativeDur = FormCheckTrailLogic.computeAutoTrimWindow(emptyList(), -1_000L, FormCheckMode.PITCHING)
        assertEquals(AutoTrimWindow(startMs = 0L, endMs = 0L, peakMs = null, isTrimmed = false), negativeDur)

        val emptyLong = FormCheckTrailLogic.computeAutoTrimWindow(emptyList(), 10_000L, FormCheckMode.PITCHING)
        assertEquals(AutoTrimWindow(startMs = 0L, endMs = 4_000L, peakMs = null, isTrimmed = true), emptyLong)

        val emptyBatting = FormCheckTrailLogic.computeAutoTrimWindow(emptyList(), 6_001L, FormCheckMode.BATTING)
        assertEquals(AutoTrimWindow(startMs = 0L, endMs = 3_500L, peakMs = null, isTrimmed = true), emptyBatting)

        val singleFrame = listOf(
            PoseFrame(2_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.5f, 0.5f, visibility = 1f)))
        )
        val singleRes = FormCheckTrailLogic.computeAutoTrimWindow(singleFrame, 10_000L, FormCheckMode.BATTING)
        assertNull(singleRes.peakMs)
        assertTrue(singleRes.isTrimmed)
        assertEquals(0L, singleRes.startMs)
        assertEquals(3_500L, singleRes.endMs)

        val lowVisibility = listOf(
            PoseFrame(1_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.1f, 0.1f, visibility = 0.24f))),
            PoseFrame(1_500L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.9f, 0.9f, visibility = 0.24f)))
        )
        val lowVisRes = FormCheckTrailLogic.computeAutoTrimWindow(lowVisibility, 10_000L, FormCheckMode.PITCHING)
        assertNull(lowVisRes.peakMs)
        assertEquals(0L, lowVisRes.startMs)
        assertEquals(4_000L, lowVisRes.endMs)
    }

    @Test
    fun computeAutoTrimWindow_unsortedDuplicateAndExtremeTimeGap_doesNotCrash() {
        val frames = listOf(
            PoseFrame(30_000L, mapOf(FormCheckLandmarks.LEFT_WRIST to PosePoint(0.8f, 0.2f))),
            PoseFrame(0L, mapOf(FormCheckLandmarks.LEFT_WRIST to PosePoint(0.2f, 0.8f))),
            // 同一タイムスタンプ（dtMs == 0L を 1L へ補正）
            PoseFrame(5_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.1f, 0.5f))),
            PoseFrame(5_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.9f, 0.5f)))
        )
        val res = FormCheckTrailLogic.computeAutoTrimWindow(frames, 40_000L, FormCheckMode.BATTING)
        assertTrue(res.isTrimmed)
        assertEquals(5_000L, res.peakMs)
        assertEquals(3_000L, res.startMs)
        assertEquals(6_500L, res.endMs)
    }

    @Test
    fun buildWristTrailPoints_emptySingleInvalidWindowAndVisibilityFiltering() {
        assertTrue(FormCheckTrailLogic.buildWristTrailPoints(emptyList(), currentTimeMs = 1_000L).isEmpty())

        val single = listOf(
            PoseFrame(1_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.5f, 0.4f)))
        )
        assertTrue(FormCheckTrailLogic.buildWristTrailPoints(single, currentTimeMs = 1_000L, windowMs = 0L).isEmpty())
        assertTrue(FormCheckTrailLogic.buildWristTrailPoints(single, currentTimeMs = 1_000L, windowMs = -500L).isEmpty())

        val singleResult = FormCheckTrailLogic.buildWristTrailPoints(single, currentTimeMs = 1_000L, windowMs = 600L)
        assertEquals(1, singleResult.size)
        assertEquals(1.0f, singleResult.first().ageFraction, 0.001f)

        // 欠損・低信頼度・時間外・未ソートの混在
        val mixed = listOf(
            PoseFrame(1_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.8f, 0.3f, visibility = 0.9f))),
            PoseFrame(700L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.5f, 0.3f, visibility = 0.1f))),
            PoseFrame(600L, emptyMap()),
            PoseFrame(400L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.2f, 0.3f, visibility = 0.8f))),
            PoseFrame(50_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.9f, 0.9f, visibility = 1.0f)))
        )
        val filtered = FormCheckTrailLogic.buildWristTrailPoints(mixed, currentTimeMs = 1_000L, windowMs = 600L)
        assertEquals(2, filtered.size)
        assertEquals(0.2f, filtered[0].x, 0.001f)
        assertEquals(0.0f, filtered[0].ageFraction, 0.001f)
        assertEquals(0.8f, filtered[1].x, 0.001f)
        assertEquals(1.0f, filtered[1].ageFraction, 0.001f)
    }
}
