package com.example.baseballscoresheet.data

/**
 * 2動画比較・同期ロック・前回からの変化判定に関する純粋ロジック。
 */
object FormCheckCompareLogic {
    /**
     * ワンタップ自動合わせ用の基準フレーム時刻を返す。
     * - 打撃: インパクト（体の軸 `batting_axis`）
     * - 投球: 着地トップ（着地時のトップ完成 `pitching_top_complete`）
     */
    fun resolveAutoAlignKeyFrameMs(diagnosis: FormCheckDiagnosis): Long {
        val targetKey = when (diagnosis.mode) {
            FormCheckMode.BATTING -> "batting_axis"
            FormCheckMode.PITCHING -> "pitching_top_complete"
        }
        return diagnosis.items.firstOrNull { it.key == targetKey }?.keyFrameMs
            ?: diagnosis.focusItem.keyFrameMs
    }

    /** 左右再生位置の差（オフセット）を計算する。 */
    fun computeSyncOffsetMs(leftPosMs: Long, rightPosMs: Long): Long = leftPosMs - rightPosMs

    /**
     * 同期ロック中の目標位置（左動画基準）から、左右両方を安全な範囲にクランプした
     * `(leftMs, rightMs)` を計算する。
     */
    fun computeSyncedPositions(
        targetLeftMs: Long,
        offsetMs: Long,
        leftDurationMs: Long,
        rightDurationMs: Long
    ): Pair<Long, Long> {
        val safeLeftDur = leftDurationMs.coerceAtLeast(1L)
        val safeRightDur = rightDurationMs.coerceAtLeast(1L)
        val clampedLeft = targetLeftMs.coerceIn(0L, safeLeftDur)
        val clampedRight = (clampedLeft - offsetMs).coerceIn(0L, safeRightDur)
        return clampedLeft to clampedRight
    }

    /**
     * 前回評価と今回評価から、小学生向けの短いポジティブ変化バッジ文言を返す。
     * 悪化・停滞に対しては責める表示を出さず null を返す。
     */
    fun resolveImprovementBadge(
        previous: FormCheckRating?,
        current: FormCheckRating
    ): String? = when {
        previous == FormCheckRating.FOCUS && current == FormCheckRating.GOOD -> "改善！"
        previous == FormCheckRating.OK && current == FormCheckRating.GOOD -> "UP!"
        previous == FormCheckRating.FOCUS && current == FormCheckRating.OK -> "前進！"
        else -> null
    }

    /**
     * `AspectRatioFrameLayout.RESIZE_MODE_FIT` と一致する映像描画矩形を算出する。
     * 黒帯（レターボックス／ピラーボックス）を除いた実際の映像表示領域を返す。
     */
    fun computeVideoFitRect(
        canvasWidth: Float,
        canvasHeight: Float,
        videoAspectRatio: Float?
    ): VideoFitRect {
        if (canvasWidth <= 0f || canvasHeight <= 0f) {
            return VideoFitRect(0f, 0f, 0f, 0f)
        }
        val canvasAspect = canvasWidth / canvasHeight
        val vAspect = videoAspectRatio?.takeIf { it > 0.01f } ?: canvasAspect
        return if (vAspect > canvasAspect) {
            // 上下に黒帯（レターボックス）
            val drawWidth = canvasWidth
            val drawHeight = canvasWidth / vAspect
            VideoFitRect(
                offsetX = 0f,
                offsetY = (canvasHeight - drawHeight) / 2f,
                drawWidth = drawWidth,
                drawHeight = drawHeight
            )
        } else {
            // 左右に黒帯（ピラーボックス）
            val drawHeight = canvasHeight
            val drawWidth = canvasHeight * vAspect
            VideoFitRect(
                offsetX = (canvasWidth - drawWidth) / 2f,
                offsetY = 0f,
                drawWidth = drawWidth,
                drawHeight = drawHeight
            )
        }
    }
}

/** `RESIZE_MODE_FIT` で描画される映像領域の矩形座標。 */
data class VideoFitRect(
    val offsetX: Float,
    val offsetY: Float,
    val drawWidth: Float,
    val drawHeight: Float
)
