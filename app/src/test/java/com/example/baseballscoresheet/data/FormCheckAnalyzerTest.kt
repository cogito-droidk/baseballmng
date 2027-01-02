package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormCheckAnalyzerTest {

    @Test
    fun analyze_batting_returnsSixItems() {
        val frames = buildSampleFrames(count = 10)
        val diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, frames)

        assertEquals(FormCheckMode.BATTING, diagnosis.mode)
        assertEquals(6, diagnosis.items.size)
        assertEquals(
            setOf(
                "batting_head",
                "batting_top",
                "batting_axis",
                "batting_stride",
                "batting_sequence",
                "batting_follow"
            ),
            diagnosis.items.map { it.key }.toSet()
        )
    }

    @Test
    fun analyze_pitching_returnsSixItems() {
        val frames = buildSampleFrames(count = 10)
        val diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, frames)

        assertEquals(FormCheckMode.PITCHING, diagnosis.mode)
        assertEquals(6, diagnosis.items.size)
        assertEquals(
            setOf(
                "pitching_elbow",
                "pitching_top_complete",
                "pitching_stride",
                "pitching_glove_pull",
                "pitching_front_knee",
                "pitching_balance"
            ),
            diagnosis.items.map { it.key }.toSet()
        )
    }

    @Test
    fun analyze_pitching_prioritizesElbowHeightWhenMultipleFocusItemsExist() {
        // 右投げ想定: 肘を肩より大きく下げ、踏み出し幅も狭く、グラブ手も離して複数項目を FOCUS にする
        val frames = (0 until 10).map { i ->
            val t = i * 100L
            val wristY = 0.25f + (i % 4) * 0.12f
            val landmarks = mapOf(
                FormCheckLandmarks.NOSE to PosePoint(0.50f, 0.15f + (i % 2) * 0.18f),
                FormCheckLandmarks.LEFT_SHOULDER to PosePoint(0.45f, 0.28f),
                FormCheckLandmarks.RIGHT_SHOULDER to PosePoint(0.55f, 0.28f),
                // 右肘を大きく下げる（shoulder.y=0.28, elbow.y=0.44 -> 肘下がり）
                FormCheckLandmarks.RIGHT_ELBOW to PosePoint(0.60f, 0.44f),
                FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.64f, wristY + 0.15f),
                // グラブ側肘を肩から大きく離す
                FormCheckLandmarks.LEFT_ELBOW to PosePoint(0.20f, 0.45f),
                FormCheckLandmarks.LEFT_WRIST to PosePoint(0.18f, 0.42f),
                FormCheckLandmarks.LEFT_HIP to PosePoint(0.46f, 0.52f),
                FormCheckLandmarks.RIGHT_HIP to PosePoint(0.54f, 0.52f),
                // 前膝を大きく曲げる
                FormCheckLandmarks.LEFT_KNEE to PosePoint(0.40f, 0.68f),
                FormCheckLandmarks.RIGHT_KNEE to PosePoint(0.55f, 0.70f),
                // 狭い踏み出し幅
                FormCheckLandmarks.LEFT_ANKLE to PosePoint(0.47f, 0.85f),
                FormCheckLandmarks.RIGHT_ANKLE to PosePoint(0.53f, 0.85f)
            )
            PoseFrame(timeMs = t, landmarks = landmarks)
        }

        val diagnosis = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, frames)
        val focusKeys = diagnosis.items.filter { it.rating == FormCheckRating.FOCUS }.map { it.key }.toSet()

        assertTrue("Expected elbow height to be FOCUS, got: $focusKeys", "pitching_elbow" in focusKeys)
        assertTrue("Expected multiple FOCUS items, got: $focusKeys", focusKeys.size >= 2)
        assertEquals("pitching_elbow", diagnosis.focusItem.key)
        assertEquals("トップの肘の高さ", diagnosis.focusItem.title)
    }

    @Test
    fun analyze_emptyFramesAndMissingLandmarks_returnsFallbackWithoutCrash() {
        val emptyBatting = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, emptyList())
        assertEquals(6, emptyBatting.items.size)

        val emptyPitching = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, emptyList())
        assertEquals(6, emptyPitching.items.size)

        val sparseFrames = listOf(
            PoseFrame(timeMs = 0L, landmarks = emptyMap()),
            PoseFrame(timeMs = 100L, landmarks = mapOf(FormCheckLandmarks.NOSE to PosePoint(0.5f, 0.2f)))
        )
        val sparseBatting = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, sparseFrames)
        assertEquals(6, sparseBatting.items.size)

        val sparsePitching = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, sparseFrames)
        assertEquals(6, sparsePitching.items.size)
    }

    @Test
    fun selectFocusItem_allGoodOrOk_returnsPraiseSummary() {
        val items = listOf(
            FormCheckItemResult("a", "頭のブレ（目線の安定）", FormCheckRating.GOOD, "ok", "cue", 100L, 90),
            FormCheckItemResult("b", "ステップ幅（土台の安定）", FormCheckRating.OK, "ok", "cue", 200L, 70)
        )
        val focus = FormCheckAnalyzer.selectFocusItem(FormCheckMode.BATTING, items)
        assertEquals("all_good_summary", focus.key)
        assertEquals(FormCheckRating.GOOD, focus.rating)
    }

    @Test
    fun upsertRecord_keepsLatestFivePerPlayerAndMode() {
        val diag = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, emptyList())
        var list = emptyList<FormCheckRecord>()
        for (i in 1..7) {
            val rec = FormCheckRecord(
                id = i.toLong(),
                playerId = 10L,
                mode = FormCheckMode.BATTING,
                videoUri = "content://video/$i",
                durationMs = 3000L,
                measuredAt = i * 1000L,
                frames = emptyList(),
                diagnosis = diag
            )
            list = FormCheckAnalyzer.upsertRecord(list, rec)
        }
        assertEquals(5, list.size)
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), list.map { it.id })
    }

    @Test
    fun upsertRecord_samePlayerBattingAndPitching_keptSeparately() {
        val battingDiag = FormCheckAnalyzer.analyze(FormCheckMode.BATTING, emptyList())
        val pitchingDiag = FormCheckAnalyzer.analyze(FormCheckMode.PITCHING, emptyList())
        var list = emptyList<FormCheckRecord>()
        for (i in 1..5) {
            list = FormCheckAnalyzer.upsertRecord(
                list,
                FormCheckRecord(
                    id = i.toLong(),
                    playerId = 10L,
                    mode = FormCheckMode.BATTING,
                    videoUri = "content://batting/$i",
                    durationMs = 3000L,
                    measuredAt = i * 1000L,
                    frames = emptyList(),
                    diagnosis = battingDiag
                )
            )
            list = FormCheckAnalyzer.upsertRecord(
                list,
                FormCheckRecord(
                    id = (100 + i).toLong(),
                    playerId = 10L,
                    mode = FormCheckMode.PITCHING,
                    videoUri = "content://pitching/$i",
                    durationMs = 3000L,
                    measuredAt = i * 1000L + 500L,
                    frames = emptyList(),
                    diagnosis = pitchingDiag
                )
            )
        }
        assertEquals(10, list.size)
        assertEquals(5, list.count { it.mode == FormCheckMode.BATTING })
        assertEquals(5, list.count { it.mode == FormCheckMode.PITCHING })
    }

    @Test
    fun compareLogic_syncOffsetAndClamping() {
        val offset = FormCheckCompareLogic.computeSyncOffsetMs(leftPosMs = 1500L, rightPosMs = 1000L)
        assertEquals(500L, offset)

        val (left1, right1) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = 2000L,
            offsetMs = offset,
            leftDurationMs = 4000L,
            rightDurationMs = 4000L
        )
        assertEquals(2000L, left1)
        assertEquals(1500L, right1)

        // 下限・上限クランプ
        val (leftLow, rightLow) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = 200L,
            offsetMs = 500L,
            leftDurationMs = 4000L,
            rightDurationMs = 4000L
        )
        assertEquals(200L, leftLow)
        assertEquals(0L, rightLow)

        val (leftHigh, rightHigh) = FormCheckCompareLogic.computeSyncedPositions(
            targetLeftMs = 5000L,
            offsetMs = -1000L,
            leftDurationMs = 3000L,
            rightDurationMs = 3500L
        )
        assertEquals(3000L, leftHigh)
        assertEquals(3500L, rightHigh)
    }

    @Test
    fun compareLogic_autoAlignKeyFrameAndImprovementBadge() {
        val battingItems = listOf(
            FormCheckItemResult("batting_head", "頭", FormCheckRating.GOOD, "", "", 100L, 90),
            FormCheckItemResult("batting_axis", "軸", FormCheckRating.OK, "", "", 1234L, 85)
        )
        val battingDiag = FormCheckDiagnosis(FormCheckMode.BATTING, battingItems.first(), battingItems)
        assertEquals(1234L, FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(battingDiag))

        val pitchingItems = listOf(
            FormCheckItemResult("pitching_elbow", "肘", FormCheckRating.FOCUS, "", "", 800L, 100),
            FormCheckItemResult("pitching_top_complete", "トップ", FormCheckRating.OK, "", "", 650L, 90)
        )
        val pitchingDiag = FormCheckDiagnosis(FormCheckMode.PITCHING, pitchingItems.first(), pitchingItems)
        assertEquals(650L, FormCheckCompareLogic.resolveAutoAlignKeyFrameMs(pitchingDiag))

        assertEquals("改善！", FormCheckCompareLogic.resolveImprovementBadge(FormCheckRating.FOCUS, FormCheckRating.GOOD))
        assertEquals("UP!", FormCheckCompareLogic.resolveImprovementBadge(FormCheckRating.OK, FormCheckRating.GOOD))
        assertEquals("前進！", FormCheckCompareLogic.resolveImprovementBadge(FormCheckRating.FOCUS, FormCheckRating.OK))
        assertEquals(null, FormCheckCompareLogic.resolveImprovementBadge(FormCheckRating.GOOD, FormCheckRating.FOCUS))
        assertEquals(null, FormCheckCompareLogic.resolveImprovementBadge(FormCheckRating.GOOD, FormCheckRating.GOOD))
        assertEquals(null, FormCheckCompareLogic.resolveImprovementBadge(null, FormCheckRating.GOOD))
    }

    @Test
    fun compareLogic_computeVideoFitRect_letterboxAndPillarbox() {
        // 横長 16:9 動画を縦長 9:10 枠（180 x 200）に収めた場合 -> 上下に黒帯
        val letterbox = FormCheckCompareLogic.computeVideoFitRect(
            canvasWidth = 180f,
            canvasHeight = 200f,
            videoAspectRatio = 16f / 9f
        )
        assertEquals(0f, letterbox.offsetX, 0.01f)
        assertEquals(180f, letterbox.drawWidth, 0.01f)
        assertEquals(101.25f, letterbox.drawHeight, 0.01f)
        assertEquals(49.375f, letterbox.offsetY, 0.01f)

        // 縦長 9:16 動画を横長 16:9 枠（320 x 180）に収めた場合 -> 左右に黒帯
        val pillarbox = FormCheckCompareLogic.computeVideoFitRect(
            canvasWidth = 320f,
            canvasHeight = 180f,
            videoAspectRatio = 9f / 16f
        )
        assertEquals(0f, pillarbox.offsetY, 0.01f)
        assertEquals(180f, pillarbox.drawHeight, 0.01f)
        assertEquals(101.25f, pillarbox.drawWidth, 0.01f)
        assertEquals(109.375f, pillarbox.offsetX, 0.01f)

        // アスペクト比未取得（null）時は Canvas 全体
        val fallback = FormCheckCompareLogic.computeVideoFitRect(
            canvasWidth = 320f,
            canvasHeight = 180f,
            videoAspectRatio = null
        )
        assertEquals(0f, fallback.offsetX, 0.01f)
        assertEquals(0f, fallback.offsetY, 0.01f)
        assertEquals(320f, fallback.drawWidth, 0.01f)
        assertEquals(180f, fallback.drawHeight, 0.01f)
    }

    @Test
    fun trailLogic_computeAutoTrimWindow_shortVideoNotTrimmed() {
        val window = FormCheckTrailLogic.computeAutoTrimWindow(
            coarseFrames = emptyList(),
            totalDurationMs = 6_000L,
            mode = FormCheckMode.PITCHING
        )
        assertEquals(0L, window.startMs)
        assertEquals(6_000L, window.endMs)
        assertEquals(null, window.peakMs)
        assertEquals(false, window.isTrimmed)
    }

    @Test
    fun trailLogic_computeAutoTrimWindow_pitchingAndBattingWindowsAndClamping() {
        // 20秒動画、10,000ms に手首移動速度ピークを配置
        val coarseFrames = listOf(
            PoseFrame(9_500L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.20f, 0.50f))),
            PoseFrame(9_750L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.22f, 0.50f))),
            PoseFrame(10_000L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.82f, 0.25f))),
            PoseFrame(10_250L, mapOf(FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.83f, 0.26f)))
        )

        val pitching = FormCheckTrailLogic.computeAutoTrimWindow(coarseFrames, 20_000L, FormCheckMode.PITCHING)
        assertEquals(true, pitching.isTrimmed)
        assertEquals(10_000L, pitching.peakMs)
        assertEquals(7_500L, pitching.startMs)
        assertEquals(11_500L, pitching.endMs)

        val batting = FormCheckTrailLogic.computeAutoTrimWindow(coarseFrames, 20_000L, FormCheckMode.BATTING)
        assertEquals(true, batting.isTrimmed)
        assertEquals(10_000L, batting.peakMs)
        assertEquals(8_000L, batting.startMs)
        assertEquals(11_500L, batting.endMs)

        // 先頭付近のピークは 0ms でクランプ
        val earlyFrames = listOf(
            PoseFrame(200L, mapOf(FormCheckLandmarks.LEFT_WRIST to PosePoint(0.2f, 0.5f))),
            PoseFrame(500L, mapOf(FormCheckLandmarks.LEFT_WRIST to PosePoint(0.8f, 0.2f)))
        )
        val clampedLow = FormCheckTrailLogic.computeAutoTrimWindow(earlyFrames, 12_000L, FormCheckMode.PITCHING)
        assertEquals(0L, clampedLow.startMs)
        assertEquals(2_000L, clampedLow.endMs)

        // 末尾付近のピークは totalDurationMs でクランプ
        val lateFrames = listOf(
            PoseFrame(11_500L, mapOf(FormCheckLandmarks.LEFT_WRIST to PosePoint(0.2f, 0.5f))),
            PoseFrame(11_800L, mapOf(FormCheckLandmarks.LEFT_WRIST to PosePoint(0.8f, 0.2f)))
        )
        val clampedHigh = FormCheckTrailLogic.computeAutoTrimWindow(lateFrames, 12_000L, FormCheckMode.BATTING)
        assertEquals(9_800L, clampedHigh.startMs)
        assertEquals(12_000L, clampedHigh.endMs)
    }

    @Test
    fun trailLogic_buildWristTrailPoints_selectsDominantWristAndFiltersWindow() {
        val frames = listOf(
            PoseFrame(
                timeMs = 100L,
                landmarks = mapOf(
                    FormCheckLandmarks.LEFT_WRIST to PosePoint(0.10f, 0.50f),
                    FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.50f, 0.50f)
                )
            ),
            PoseFrame(
                timeMs = 500L,
                landmarks = mapOf(
                    FormCheckLandmarks.LEFT_WRIST to PosePoint(0.40f, 0.30f),
                    FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.51f, 0.50f)
                )
            ),
            PoseFrame(
                timeMs = 800L,
                landmarks = mapOf(
                    FormCheckLandmarks.LEFT_WRIST to PosePoint(0.70f, 0.20f),
                    FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.52f, 0.50f)
                )
            ),
            PoseFrame(
                timeMs = 1_100L,
                landmarks = mapOf(
                    FormCheckLandmarks.LEFT_WRIST to PosePoint(0.90f, 0.25f),
                    FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.53f, 0.50f)
                )
            )
        )

        val trail = FormCheckTrailLogic.buildWristTrailPoints(frames, currentTimeMs = 1_100L, windowMs = 600L)
        // windowMs=600 -> 500..1100 の3点、移動量の大きい左腕（LEFT_WRIST）が選ばれる
        assertEquals(3, trail.size)
        assertEquals(0.40f, trail[0].x, 0.001f)
        assertEquals(0.0f, trail[0].ageFraction, 0.001f)
        assertEquals(0.70f, trail[1].x, 0.001f)
        assertEquals(0.5f, trail[1].ageFraction, 0.001f)
        assertEquals(0.90f, trail[2].x, 0.001f)
        assertEquals(1.0f, trail[2].ageFraction, 0.001f)
    }

    @Test
    fun loopLogic_resolveDefaultLoopRange_pitchingBattingAndClamping() {
        val pitchingItem = FormCheckItemResult(
            key = "pitching_top_complete",
            title = "着地時のトップ完成",
            rating = FormCheckRating.OK,
            summary = "ok",
            coachingCue = "cue",
            keyFrameMs = 2_000L,
            priority = 2
        )
        val pitchingDiag = FormCheckDiagnosis(
            mode = FormCheckMode.PITCHING,
            focusItem = pitchingItem,
            items = listOf(pitchingItem)
        )
        val pRange = FormCheckCompareLogic.resolveDefaultLoopRange(pitchingDiag, durationMs = 5_000L)
        assertEquals(1_300L, pRange.startMs)
        assertEquals(2_600L, pRange.endMs)

        val battingItem = pitchingItem.copy(key = "batting_axis", keyFrameMs = 2_000L)
        val battingDiag = FormCheckDiagnosis(
            mode = FormCheckMode.BATTING,
            focusItem = battingItem,
            items = listOf(battingItem)
        )
        val bRange = FormCheckCompareLogic.resolveDefaultLoopRange(battingDiag, durationMs = 5_000L)
        assertEquals(1_400L, bRange.startMs)
        assertEquals(2_500L, bRange.endMs)

        // 先頭クランプ
        val earlyDiag = FormCheckDiagnosis(
            mode = FormCheckMode.PITCHING,
            focusItem = pitchingItem.copy(keyFrameMs = 100L),
            items = listOf(pitchingItem.copy(keyFrameMs = 100L))
        )
        val earlyRange = FormCheckCompareLogic.resolveDefaultLoopRange(earlyDiag, durationMs = 2_000L)
        assertEquals(0L, earlyRange.startMs)
        assertEquals(700L, earlyRange.endMs)

        // 末尾クランプ（最小300ms確保）
        val lateDiag = FormCheckDiagnosis(
            mode = FormCheckMode.BATTING,
            focusItem = battingItem.copy(keyFrameMs = 1_950L),
            items = listOf(battingItem.copy(keyFrameMs = 1_950L))
        )
        val lateRange = FormCheckCompareLogic.resolveDefaultLoopRange(lateDiag, durationMs = 2_000L)
        assertEquals(1_350L, lateRange.startMs)
        assertEquals(2_000L, lateRange.endMs)
    }

    @Test
    fun loopLogic_updateLoopStartAndEnd_autoAdjustsWhenInverted() {
        val initial = FormCheckLoopRange(startMs = 1_000L, endMs = 2_000L)

        // A >= B - 200ms のとき B を +500ms へ自動調整
        val movedStart = FormCheckCompareLogic.updateLoopStart(initial, newStartMs = 1_900L, durationMs = 5_000L)
        assertEquals(1_900L, movedStart.startMs)
        assertEquals(2_400L, movedStart.endMs)

        // 末尾張り付き時は A を手前に戻す
        val endClamped = FormCheckCompareLogic.updateLoopStart(initial, newStartMs = 4_950L, durationMs = 5_000L)
        assertEquals(4_800L, endClamped.startMs)
        assertEquals(5_000L, endClamped.endMs)

        // B <= A + 200ms のとき A を -500ms へ自動調整
        val movedEnd = FormCheckCompareLogic.updateLoopEnd(initial, newEndMs = 1_100L, durationMs = 5_000L)
        assertEquals(600L, movedEnd.startMs)
        assertEquals(1_100L, movedEnd.endMs)

        // 先頭張り付き時は B を後ろへ押し出す
        val startClamped = FormCheckCompareLogic.updateLoopEnd(initial, newEndMs = 50L, durationMs = 5_000L)
        assertEquals(0L, startClamped.startMs)
        assertEquals(200L, startClamped.endMs)
    }

    private fun buildSampleFrames(count: Int): List<PoseFrame> =
        (0 until count).map { i ->
            val t = i * 67L
            val stride = 0.08f + (i / count.toFloat()) * 0.25f
            PoseFrame(
                timeMs = t,
                landmarks = mapOf(
                    FormCheckLandmarks.NOSE to PosePoint(0.50f, 0.16f),
                    FormCheckLandmarks.LEFT_SHOULDER to PosePoint(0.45f, 0.28f),
                    FormCheckLandmarks.RIGHT_SHOULDER to PosePoint(0.55f, 0.28f),
                    FormCheckLandmarks.LEFT_ELBOW to PosePoint(0.42f, 0.27f),
                    FormCheckLandmarks.RIGHT_ELBOW to PosePoint(0.58f, 0.26f),
                    FormCheckLandmarks.LEFT_WRIST to PosePoint(0.40f, 0.24f),
                    FormCheckLandmarks.RIGHT_WRIST to PosePoint(0.60f, 0.22f),
                    FormCheckLandmarks.LEFT_HIP to PosePoint(0.46f, 0.52f),
                    FormCheckLandmarks.RIGHT_HIP to PosePoint(0.54f, 0.52f),
                    FormCheckLandmarks.LEFT_KNEE to PosePoint(0.46f - stride * 0.4f, 0.69f),
                    FormCheckLandmarks.RIGHT_KNEE to PosePoint(0.54f + stride * 0.4f, 0.69f),
                    FormCheckLandmarks.LEFT_ANKLE to PosePoint(0.46f - stride * 0.6f, 0.86f),
                    FormCheckLandmarks.RIGHT_ANKLE to PosePoint(0.54f + stride * 0.6f, 0.86f)
                )
            )
        }
}
