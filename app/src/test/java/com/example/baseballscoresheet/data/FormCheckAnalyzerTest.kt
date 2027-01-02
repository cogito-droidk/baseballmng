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
