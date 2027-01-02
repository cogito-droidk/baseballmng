package com.example.baseballscoresheet.data

import kotlin.math.abs

/** 打撃・投球のお手本フォームのキーフェーズ定義（各4フェーズ）。 */
enum class FormCheckPhase(val label: String) {
    BATTING_TOP("トップ"),
    BATTING_STEP("ステップ"),
    BATTING_IMPACT("インパクト"),
    BATTING_FOLLOW("振り切り"),
    PITCHING_TOP("トップ"),
    PITCHING_LANDING("着地トップ"),
    PITCHING_RELEASE("リリース"),
    PITCHING_FOLLOW("投げ終わり")
}

/**
 * お手本フォームの骨格データ（腰中点 = (0, 0)、身長スパン = 1.0、右向き基準）と
 * 子どもの体格・位置・向きへの自動フィット／アニメーション補間ロジック。
 */
object FormCheckReferencePoses {
    private const val MIN_VISIBILITY = 0.25f
    private const val MIN_HEIGHT_SPAN = 0.08f
    private const val DEFAULT_HEIGHT_SPAN = 0.65f

    private val BATTING_PHASES = listOf(
        FormCheckPhase.BATTING_TOP,
        FormCheckPhase.BATTING_STEP,
        FormCheckPhase.BATTING_IMPACT,
        FormCheckPhase.BATTING_FOLLOW
    )

    private val PITCHING_PHASES = listOf(
        FormCheckPhase.PITCHING_TOP,
        FormCheckPhase.PITCHING_LANDING,
        FormCheckPhase.PITCHING_RELEASE,
        FormCheckPhase.PITCHING_FOLLOW
    )

    /** 指定モードのお手本4フェーズを時系列順で返す。 */
    fun phasesFor(mode: FormCheckMode): List<FormCheckPhase> = when (mode) {
        FormCheckMode.BATTING -> BATTING_PHASES
        FormCheckMode.PITCHING -> PITCHING_PHASES
    }

    /** 診断項目キーから対応するお手本フェーズを返す。 */
    fun phaseForItemKey(mode: FormCheckMode, itemKey: String): FormCheckPhase = when (mode) {
        FormCheckMode.BATTING -> when (itemKey) {
            "batting_top" -> FormCheckPhase.BATTING_TOP
            "batting_stride" -> FormCheckPhase.BATTING_STEP
            "batting_axis", "batting_sequence", "batting_head" -> FormCheckPhase.BATTING_IMPACT
            "batting_follow" -> FormCheckPhase.BATTING_FOLLOW
            else -> FormCheckPhase.BATTING_IMPACT
        }

        FormCheckMode.PITCHING -> when (itemKey) {
            "pitching_elbow" -> FormCheckPhase.PITCHING_TOP
            "pitching_top_complete", "pitching_stride" -> FormCheckPhase.PITCHING_LANDING
            "pitching_glove_pull", "pitching_front_knee" -> FormCheckPhase.PITCHING_RELEASE
            "pitching_balance" -> FormCheckPhase.PITCHING_FOLLOW
            else -> FormCheckPhase.PITCHING_TOP
        }
    }

    /** 指定フェーズのお手本ローカル座標（腰中点=(0,0), 身長=1.0, 右向き基準）を返す。 */
    fun referencePoints(phase: FormCheckPhase): Map<Int, PosePoint> = when (phase) {
        FormCheckPhase.BATTING_TOP -> BATTING_TOP_POSE
        FormCheckPhase.BATTING_STEP -> BATTING_STEP_POSE
        FormCheckPhase.BATTING_IMPACT -> BATTING_IMPACT_POSE
        FormCheckPhase.BATTING_FOLLOW -> BATTING_FOLLOW_POSE
        FormCheckPhase.PITCHING_TOP -> PITCHING_TOP_POSE
        FormCheckPhase.PITCHING_LANDING -> PITCHING_LANDING_POSE
        FormCheckPhase.PITCHING_RELEASE -> PITCHING_RELEASE_POSE
        FormCheckPhase.PITCHING_FOLLOW -> PITCHING_FOLLOW_POSE
    }

    /** アニメーション進捗（0f..1f）に対応する現在のフェーズを返す。 */
    fun phaseAtProgress(mode: FormCheckMode, progress: Float): FormCheckPhase {
        val phases = phasesFor(mode)
        val clamped = progress.coerceIn(0f, 1f)
        val index = (clamped * (phases.size - 1)).toInt().coerceIn(0, phases.lastIndex)
        return phases[index]
    }

    /**
     * 4フェーズ間を `progress`（0f..1f）に応じて滑らかに線形補間する。
     */
    fun interpolateReferencePose(mode: FormCheckMode, progress: Float): Map<Int, PosePoint> {
        val phases = phasesFor(mode)
        val clamped = progress.coerceIn(0f, 1f)
        val scaled = clamped * (phases.size - 1)
        val fromIdx = scaled.toInt().coerceIn(0, phases.lastIndex)
        val toIdx = (fromIdx + 1).coerceAtMost(phases.lastIndex)
        val t = (scaled - fromIdx).coerceIn(0f, 1f)
        val fromPose = referencePoints(phases[fromIdx])
        val toPose = referencePoints(phases[toIdx])
        return FormCheckLandmarks.KEY_INDICES.associateWith { idx ->
            val a = fromPose[idx] ?: PosePoint(0f, 0f)
            val b = toPose[idx] ?: a
            PosePoint(
                x = a.x + (b.x - a.x) * t,
                y = a.y + (b.y - a.y) * t,
                visibility = 1f
            )
        }
    }

    /**
     * 動画全体から立ち姿の身長スパンを算出する（全フレームの上位90%点）。
     * 投げ終わり等の前傾姿勢でお手本が縮むのを防ぐために使用する。
     */
    fun estimateVideoHeightSpan(frames: List<PoseFrame>): Float {
        if (frames.isEmpty()) return DEFAULT_HEIGHT_SPAN
        val spans = frames.mapNotNull { resolveHeightSpan(it) }.sorted()
        if (spans.isEmpty()) return DEFAULT_HEIGHT_SPAN
        val idx = ((spans.size - 1) * 0.9f).toInt().coerceIn(0, spans.lastIndex)
        return spans[idx]
    }

    /**
     * お手本ローカル座標を、子どもの腰中点・身長スパン・左右向きに合わせて
     * `0f..1f` の `PoseFrame` へ変換する。
     */
    fun fitReferencePoseToPlayer(
        reference: Map<Int, PosePoint>,
        playerFrame: PoseFrame,
        facingRight: Boolean,
        videoHeightSpan: Float? = null
    ): PoseFrame {
        val hipCenter = resolveHipCenter(playerFrame) ?: PosePoint(0.5f, 0.52f)
        val heightSpan = videoHeightSpan?.takeIf { it >= MIN_HEIGHT_SPAN }
            ?: resolveHeightSpan(playerFrame)
            ?: DEFAULT_HEIGHT_SPAN
        val dirX = if (facingRight) 1f else -1f

        val transformed = reference.mapValues { (_, pt) ->
            PosePoint(
                x = (hipCenter.x + pt.x * dirX * heightSpan).coerceIn(0f, 1f),
                y = (hipCenter.y + pt.y * heightSpan).coerceIn(0f, 1f),
                visibility = 1f
            )
        }
        return PoseFrame(timeMs = playerFrame.timeMs, landmarks = transformed)
    }

    /**
     * 動画フレーム列の進行方向（手首・前足・鼻の移動量）から
     * 右向き（`true`）/ 左向き（`false`）を自動推定する。
     */
    fun estimateFacingRight(frames: List<PoseFrame>, mode: FormCheckMode): Boolean {
        if (frames.size < 2) return true
        val sorted = frames.sortedBy { it.timeMs }
        val first = sorted.first()
        val last = sorted.last()

        val wristDelta = averageX(last, FormCheckLandmarks.LEFT_WRIST, FormCheckLandmarks.RIGHT_WRIST)
            ?.let { endX ->
                averageX(first, FormCheckLandmarks.LEFT_WRIST, FormCheckLandmarks.RIGHT_WRIST)
                    ?.let { startX -> endX - startX }
            }
        val ankleDelta = averageX(last, FormCheckLandmarks.LEFT_ANKLE, FormCheckLandmarks.RIGHT_ANKLE)
            ?.let { endX ->
                averageX(first, FormCheckLandmarks.LEFT_ANKLE, FormCheckLandmarks.RIGHT_ANKLE)
                    ?.let { startX -> endX - startX }
            }
        val noseDelta = last.point(FormCheckLandmarks.NOSE)?.x?.let { endX ->
            first.point(FormCheckLandmarks.NOSE)?.x?.let { startX -> endX - startX }
        }

        val primary = when (mode) {
            FormCheckMode.BATTING -> wristDelta ?: ankleDelta ?: noseDelta ?: 0f
            FormCheckMode.PITCHING -> ankleDelta ?: noseDelta ?: wristDelta ?: 0f
        }
        return if (abs(primary) > 0.01f) {
            primary >= 0f
        } else {
            val fallback = noseDelta ?: wristDelta ?: ankleDelta ?: 0f
            fallback >= 0f
        }
    }

    private fun resolveHipCenter(frame: PoseFrame): PosePoint? {
        val hipMid = frame.midpoint(FormCheckLandmarks.LEFT_HIP, FormCheckLandmarks.RIGHT_HIP)
        if (hipMid != null) return hipMid
        val shoulderMid = frame.midpoint(FormCheckLandmarks.LEFT_SHOULDER, FormCheckLandmarks.RIGHT_SHOULDER)
        val ankleMid = frame.midpoint(FormCheckLandmarks.LEFT_ANKLE, FormCheckLandmarks.RIGHT_ANKLE)
        return when {
            shoulderMid != null && ankleMid != null -> PosePoint(
                x = (shoulderMid.x + ankleMid.x) / 2f,
                y = shoulderMid.y + (ankleMid.y - shoulderMid.y) * 0.38f
            )
            shoulderMid != null -> PosePoint(shoulderMid.x, shoulderMid.y + 0.22f)
            else -> null
        }
    }

    private fun resolveHeightSpan(frame: PoseFrame): Float? {
        val ankleMid = frame.midpoint(FormCheckLandmarks.LEFT_ANKLE, FormCheckLandmarks.RIGHT_ANKLE)
            ?: return null
        val nose = frame.point(FormCheckLandmarks.NOSE)
        if (nose != null) {
            val span = ankleMid.y - nose.y
            if (span >= MIN_HEIGHT_SPAN) return span
        }
        val shoulderMid = frame.midpoint(FormCheckLandmarks.LEFT_SHOULDER, FormCheckLandmarks.RIGHT_SHOULDER)
        if (shoulderMid != null) {
            val raw = ankleMid.y - shoulderMid.y
            val estimated = raw * 1.25f
            if (estimated >= MIN_HEIGHT_SPAN) return estimated
        }
        return null
    }

    private fun averageX(frame: PoseFrame, a: Int, b: Int): Float? {
        val xs = listOfNotNull(frame.point(a)?.x, frame.point(b)?.x)
        return if (xs.isNotEmpty()) xs.average().toFloat() else null
    }

    private fun PoseFrame.point(index: Int): PosePoint? =
        landmarks[index]?.takeIf { it.visibility >= MIN_VISIBILITY }

    private fun PoseFrame.midpoint(a: Int, b: Int): PosePoint? {
        val pa = point(a)
        val pb = point(b)
        return when {
            pa != null && pb != null -> PosePoint((pa.x + pb.x) / 2f, (pa.y + pb.y) / 2f)
            pa != null -> pa
            pb != null -> pb
            else -> null
        }
    }

    private fun poseOf(
        nose: Pair<Float, Float>,
        lShoulder: Pair<Float, Float>,
        rShoulder: Pair<Float, Float>,
        lElbow: Pair<Float, Float>,
        rElbow: Pair<Float, Float>,
        lWrist: Pair<Float, Float>,
        rWrist: Pair<Float, Float>,
        lHip: Pair<Float, Float>,
        rHip: Pair<Float, Float>,
        lKnee: Pair<Float, Float>,
        rKnee: Pair<Float, Float>,
        lAnkle: Pair<Float, Float>,
        rAnkle: Pair<Float, Float>
    ): Map<Int, PosePoint> = mapOf(
        FormCheckLandmarks.NOSE to PosePoint(nose.first, nose.second),
        FormCheckLandmarks.LEFT_SHOULDER to PosePoint(lShoulder.first, lShoulder.second),
        FormCheckLandmarks.RIGHT_SHOULDER to PosePoint(rShoulder.first, rShoulder.second),
        FormCheckLandmarks.LEFT_ELBOW to PosePoint(lElbow.first, lElbow.second),
        FormCheckLandmarks.RIGHT_ELBOW to PosePoint(rElbow.first, rElbow.second),
        FormCheckLandmarks.LEFT_WRIST to PosePoint(lWrist.first, lWrist.second),
        FormCheckLandmarks.RIGHT_WRIST to PosePoint(rWrist.first, rWrist.second),
        FormCheckLandmarks.LEFT_HIP to PosePoint(lHip.first, lHip.second),
        FormCheckLandmarks.RIGHT_HIP to PosePoint(rHip.first, rHip.second),
        FormCheckLandmarks.LEFT_KNEE to PosePoint(lKnee.first, lKnee.second),
        FormCheckLandmarks.RIGHT_KNEE to PosePoint(rKnee.first, rKnee.second),
        FormCheckLandmarks.LEFT_ANKLE to PosePoint(lAnkle.first, lAnkle.second),
        FormCheckLandmarks.RIGHT_ANKLE to PosePoint(rAnkle.first, rAnkle.second)
    )

    // --- 打撃4フェーズ（腰中点=(0,0), 身長=1.0, 右向き基準） ---

    private val BATTING_TOP_POSE = poseOf(
        nose = 0.02f to -0.52f,
        lShoulder = 0.06f to -0.34f,
        rShoulder = -0.06f to -0.34f,
        lElbow = -0.04f to -0.24f,
        rElbow = -0.18f to -0.30f,
        lWrist = -0.11f to -0.35f,
        rWrist = -0.14f to -0.37f,
        lHip = 0.05f to 0.0f,
        rHip = -0.05f to 0.0f,
        lKnee = 0.14f to 0.25f,
        rKnee = -0.14f to 0.26f,
        lAnkle = 0.19f to 0.48f,
        rAnkle = -0.20f to 0.48f
    )

    // ステップ着地：足幅 身長比 約52%（-0.26..+0.26）、頭は中央
    private val BATTING_STEP_POSE = poseOf(
        nose = 0.02f to -0.51f,
        lShoulder = 0.07f to -0.33f,
        rShoulder = -0.07f to -0.33f,
        lElbow = -0.03f to -0.23f,
        rElbow = -0.20f to -0.29f,
        lWrist = -0.12f to -0.35f,
        rWrist = -0.15f to -0.37f,
        lHip = 0.06f to 0.0f,
        rHip = -0.06f to 0.0f,
        lKnee = 0.21f to 0.25f,
        rKnee = -0.18f to 0.25f,
        lAnkle = 0.26f to 0.49f,
        rAnkle = -0.26f to 0.49f
    )

    // インパクト：体軸まっすぐ、腰が先に回転
    private val BATTING_IMPACT_POSE = poseOf(
        nose = 0.03f to -0.50f,
        lShoulder = 0.03f to -0.32f,
        rShoulder = -0.03f to -0.32f,
        lElbow = 0.14f to -0.21f,
        rElbow = 0.05f to -0.19f,
        lWrist = 0.24f to -0.16f,
        rWrist = 0.20f to -0.15f,
        lHip = 0.01f to 0.0f,
        rHip = -0.01f to 0.0f,
        lKnee = 0.23f to 0.25f,
        rKnee = -0.17f to 0.25f,
        lAnkle = 0.26f to 0.50f,
        rAnkle = -0.26f to 0.50f
    )

    // 振り切り：腕が前に大きく伸びて高いフォロー
    private val BATTING_FOLLOW_POSE = poseOf(
        nose = 0.02f to -0.50f,
        lShoulder = -0.04f to -0.33f,
        rShoulder = 0.04f to -0.33f,
        lElbow = 0.14f to -0.40f,
        rElbow = 0.18f to -0.36f,
        lWrist = 0.24f to -0.47f,
        rWrist = 0.28f to -0.43f,
        lHip = -0.02f to 0.0f,
        rHip = 0.02f to 0.0f,
        lKnee = 0.22f to 0.25f,
        rKnee = -0.14f to 0.25f,
        lAnkle = 0.26f to 0.50f,
        rAnkle = -0.26f to 0.50f
    )

    // --- 投球4フェーズ（オーソドックスなオーバーハンド、右投げ・右向き基準） ---

    // トップ：投球肘（右）が肩ライン以上、グラブ手（左）は前
    private val PITCHING_TOP_POSE = poseOf(
        nose = 0.02f to -0.52f,
        lShoulder = 0.08f to -0.34f,
        rShoulder = -0.08f to -0.34f,
        lElbow = 0.22f to -0.28f,
        rElbow = -0.22f to -0.36f,
        lWrist = 0.34f to -0.26f,
        rWrist = -0.26f to -0.49f,
        lHip = 0.05f to 0.0f,
        rHip = -0.05f to 0.0f,
        lKnee = 0.18f to 0.14f,
        rKnee = -0.09f to 0.25f,
        lAnkle = 0.16f to 0.35f,
        rAnkle = -0.14f to 0.48f
    )

    // 前足着地：踏み出し幅 身長比 約72%（-0.36..+0.36）、着地時点でトップ完成
    private val PITCHING_LANDING_POSE = poseOf(
        nose = 0.03f to -0.48f,
        lShoulder = 0.10f to -0.30f,
        rShoulder = -0.08f to -0.31f,
        lElbow = 0.24f to -0.24f,
        rElbow = -0.22f to -0.35f,
        lWrist = 0.36f to -0.20f,
        rWrist = -0.26f to -0.48f,
        lHip = 0.06f to 0.0f,
        rHip = -0.06f to 0.0f,
        lKnee = 0.27f to 0.25f,
        rKnee = -0.20f to 0.24f,
        lAnkle = 0.36f to 0.52f,
        rAnkle = -0.36f to 0.52f
    )

    // リリース：前膝（左）が伸びて壁を作り、グラブ肘（左）が体幹に引き込まれる
    private val PITCHING_RELEASE_POSE = poseOf(
        nose = 0.10f to -0.46f,
        lShoulder = 0.06f to -0.30f,
        rShoulder = 0.11f to -0.32f,
        lElbow = -0.02f to -0.21f,
        rElbow = 0.18f to -0.42f,
        lWrist = 0.01f to -0.14f,
        rWrist = 0.27f to -0.52f,
        lHip = 0.02f to 0.0f,
        rHip = -0.02f to 0.0f,
        lKnee = 0.25f to 0.25f,
        rKnee = -0.22f to 0.24f,
        lAnkle = 0.36f to 0.54f,
        rAnkle = -0.36f to 0.54f
    )

    // 投げ終わり：バランスよくフィニッシュ
    private val PITCHING_FOLLOW_POSE = poseOf(
        nose = 0.14f to -0.43f,
        lShoulder = 0.02f to -0.28f,
        rShoulder = 0.14f to -0.27f,
        lElbow = -0.10f to -0.18f,
        rElbow = 0.10f to -0.10f,
        lWrist = -0.14f to -0.10f,
        rWrist = -0.04f to 0.02f,
        lHip = 0.02f to 0.0f,
        rHip = -0.02f to 0.0f,
        lKnee = 0.24f to 0.26f,
        rKnee = -0.18f to 0.18f,
        lAnkle = 0.34f to 0.57f,
        rAnkle = -0.30f to 0.38f
    )
}
