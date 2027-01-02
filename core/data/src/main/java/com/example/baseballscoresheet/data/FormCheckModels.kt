package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable

/** フォームチェックの種目モード。 */
@Serializable
enum class FormCheckMode(val label: String) {
    BATTING("打撃"),
    PITCHING("投球")
}

/** 各チェック項目の評価（点数や偏差値は使わず、行動に繋がる3段階）。 */
@Serializable
enum class FormCheckRating(val badge: String) {
    GOOD("◎ できている"),
    OK("○ まずまず"),
    FOCUS("💡 意識")
}

/** 2D 正規化座標の関節点（0f..1f）。 */
@Serializable
data class PosePoint(
    val x: Float,
    val y: Float,
    val visibility: Float = 1f
)

/** 1フレーム分の主要関節スナップショット（軽量保存用）。 */
@Serializable
data class PoseFrame(
    val timeMs: Long,
    val landmarks: Map<Int, PosePoint>
)

/** フォームチェック1項目の診断結果。 */
@Serializable
data class FormCheckItemResult(
    val key: String,
    val title: String,
    val rating: FormCheckRating,
    val summary: String,
    val coachingCue: String,
    val keyFrameMs: Long,
    val priority: Int
)

/** フォームチェック全体の診断結果。 */
@Serializable
data class FormCheckDiagnosis(
    val mode: FormCheckMode,
    val focusItem: FormCheckItemResult,
    val items: List<FormCheckItemResult>
)

/** 保存済みのフォームチェック解析履歴（選手×モードごとに最新5件保持）。 */
@Serializable
data class FormCheckRecord(
    val id: Long,
    val playerId: Long?,
    val mode: FormCheckMode,
    val videoUri: String,
    val durationMs: Long,
    val measuredAt: Long,
    val frames: List<PoseFrame>,
    val diagnosis: FormCheckDiagnosis,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 0L,
    val peakActionMs: Long? = null
)

/** MediaPipe Pose Landmarker で保存・描画対象とする主要関節インデックス。 */
object FormCheckLandmarks {
    const val NOSE = 0
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_ELBOW = 13
    const val RIGHT_ELBOW = 14
    const val LEFT_WRIST = 15
    const val RIGHT_WRIST = 16
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25
    const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27
    const val RIGHT_ANKLE = 28

    val KEY_INDICES: Set<Int> = setOf(
        NOSE,
        LEFT_SHOULDER, RIGHT_SHOULDER,
        LEFT_ELBOW, RIGHT_ELBOW,
        LEFT_WRIST, RIGHT_WRIST,
        LEFT_HIP, RIGHT_HIP,
        LEFT_KNEE, RIGHT_KNEE,
        LEFT_ANKLE, RIGHT_ANKLE
    )
}
