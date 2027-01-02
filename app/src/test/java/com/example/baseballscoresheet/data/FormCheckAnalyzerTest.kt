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
    fun referencePoses_fitToPlayer_appliesHipCenterHeightSpanAndFacingFlip() {
        val playerFrame = PoseFrame(
            timeMs = 500L,
            landmarks = mapOf(
                FormCheckLandmarks.NOSE to PosePoint(0.50f, 0.20f),
                FormCheckLandmarks.LEFT_HIP to PosePoint(0.45f, 0.50f),
                FormCheckLandmarks.RIGHT_HIP to PosePoint(0.55f, 0.50f),
                FormCheckLandmarks.LEFT_ANKLE to PosePoint(0.40f, 0.80f),
                FormCheckLandmarks.RIGHT_ANKLE to PosePoint(0.60f, 0.80f)
            )
        )
        // hipCenter=(0.50, 0.50), heightSpan=0.80-0.20=0.60
        val ref = mapOf(
            FormCheckLandmarks.NOSE to PosePoint(0.10f, -0.50f)
        )
        val fittedRight = FormCheckReferencePoses.fitReferencePoseToPlayer(ref, playerFrame, facingRight = true)
        val noseRight = fittedRight.landmarks[FormCheckLandmarks.NOSE]
        assertEquals(0.56f, noseRight?.x ?: -1f, 0.001f)
        assertEquals(0.20f, noseRight?.y ?: -1f, 0.001f)

        val fittedLeft = FormCheckReferencePoses.fitReferencePoseToPlayer(ref, playerFrame, facingRight = false)
        val noseLeft = fittedLeft.landmarks[FormCheckLandmarks.NOSE]
        assertEquals(0.44f, noseLeft?.x ?: -1f, 0.001f)
        assertEquals(0.20f, noseLeft?.y ?: -1f, 0.001f)
    }

    @Test
    fun referencePoses_interpolate_returnsAllKeyLandmarksForBattingAndPitching() {
        for (mode in FormCheckMode.entries) {
            for (progress in listOf(0f, 0.5f, 1f)) {
                val pose = FormCheckReferencePoses.interpolateReferencePose(mode, progress)
                assertEquals(
                    "Missing landmarks for $mode at $progress",
                    FormCheckLandmarks.KEY_INDICES,
                    pose.keys
                )
            }
        }
    }

    @Test
    fun referencePoses_estimateVideoHeightSpan_retainsStandingSpanDespiteBentFrames() {
        val standingFrames = (0 until 6).map { i ->
            PoseFrame(
                timeMs = i * 33L,
                landmarks = mapOf(
                    FormCheckLandmarks.NOSE to PosePoint(0.50f, 0.18f),
                    FormCheckLandmarks.LEFT_ANKLE to PosePoint(0.45f, 0.88f),
                    FormCheckLandmarks.RIGHT_ANKLE to PosePoint(0.55f, 0.88f)
                )
            )
        }
        val bentOverFrames = (6 until 10).map { i ->
            PoseFrame(
                timeMs = i * 33L,
                landmarks = mapOf(
                    FormCheckLandmarks.NOSE to PosePoint(0.62f, 0.48f),
                    FormCheckLandmarks.LEFT_ANKLE to PosePoint(0.45f, 0.88f),
                    FormCheckLandmarks.RIGHT_ANKLE to PosePoint(0.55f, 0.88f)
                )
            )
        }
        val allFrames = standingFrames + bentOverFrames
        val estimated = FormCheckReferencePoses.estimateVideoHeightSpan(allFrames)
        assertEquals(0.70f, estimated, 0.01f)

        // videoHeightSpan を渡したときは前傾フレームでも立ち姿スパンを維持する
        val fitted = FormCheckReferencePoses.fitReferencePoseToPlayer(
            reference = mapOf(FormCheckLandmarks.NOSE to PosePoint(0f, -0.50f)),
            playerFrame = PoseFrame(
                timeMs = 300L,
                landmarks = mapOf(
                    FormCheckLandmarks.NOSE to PosePoint(0.62f, 0.48f),
                    FormCheckLandmarks.LEFT_HIP to PosePoint(0.50f, 0.60f),
                    FormCheckLandmarks.RIGHT_HIP to PosePoint(0.50f, 0.60f),
                    FormCheckLandmarks.LEFT_ANKLE to PosePoint(0.45f, 0.88f),
                    FormCheckLandmarks.RIGHT_ANKLE to PosePoint(0.55f, 0.88f)
                )
            ),
            facingRight = true,
            videoHeightSpan = estimated
        )
        // hipY(0.60) + (-0.50 * 0.70) = 0.25
        assertEquals(0.25f, fitted.landmarks[FormCheckLandmarks.NOSE]?.y ?: -1f, 0.01f)

        // 空フレーム時はデフォルト値を返す
        assertEquals(0.65f, FormCheckReferencePoses.estimateVideoHeightSpan(emptyList()), 0.01f)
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
