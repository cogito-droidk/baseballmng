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

    /**
     * 着地（投球）またはインパクト（打撃）を基準にした既定の A-B ループ区間を返す。
     */
    fun resolveDefaultLoopRange(
        diagnosis: FormCheckDiagnosis,
        durationMs: Long
    ): FormCheckLoopRange {
        val safeDur = durationMs.coerceAtLeast(1L)
        val anchorMs = resolveAutoAlignKeyFrameMs(diagnosis).coerceIn(0L, safeDur)
        val (beforeMs, afterMs) = when (diagnosis.mode) {
            FormCheckMode.PITCHING -> 700L to 600L
            FormCheckMode.BATTING -> 600L to 500L
        }
        var startMs = (anchorMs - beforeMs).coerceIn(0L, safeDur)
        var endMs = (anchorMs + afterMs).coerceIn(0L, safeDur)
        if (endMs - startMs < 300L) {
            val minSpan = 300L.coerceAtMost(safeDur)
            endMs = (startMs + minSpan).coerceAtMost(safeDur)
            startMs = (endMs - minSpan).coerceAtLeast(0L)
        }
        return FormCheckLoopRange(startMs = startMs, endMs = endMs)
    }

    /**
     * A点（開始時刻）を更新し、B点との最小間隔が保たれるよう安全に自動補正する。
     */
    fun updateLoopStart(
        current: FormCheckLoopRange,
        newStartMs: Long,
        durationMs: Long
    ): FormCheckLoopRange {
        val safeDur = durationMs.coerceAtLeast(1L)
        var startMs = newStartMs.coerceIn(0L, safeDur)
        var endMs = current.endMs.coerceIn(0L, safeDur)
        if (startMs >= endMs - 200L) {
            endMs = (startMs + 500L).coerceAtMost(safeDur)
            if (endMs - startMs < 200L) {
                startMs = (endMs - 200L).coerceAtLeast(0L)
            }
        }
        return FormCheckLoopRange(startMs = startMs, endMs = endMs)
    }

    /**
     * B点（終了時刻）を更新し、A点との最小間隔が保たれるよう安全に自動補正する。
     */
    fun updateLoopEnd(
        current: FormCheckLoopRange,
        newEndMs: Long,
        durationMs: Long
    ): FormCheckLoopRange {
        val safeDur = durationMs.coerceAtLeast(1L)
        var startMs = current.startMs.coerceIn(0L, safeDur)
        var endMs = newEndMs.coerceIn(0L, safeDur)
        if (endMs <= startMs + 200L) {
            startMs = (endMs - 500L).coerceAtLeast(0L)
            if (endMs - startMs < 200L) {
                endMs = (startMs + 200L).coerceAtMost(safeDur)
            }
        }
        return FormCheckLoopRange(startMs = startMs, endMs = endMs)
    }
}

/** `RESIZE_MODE_FIT` で描画される映像領域の矩形座標。 */
data class VideoFitRect(
    val offsetX: Float,
    val offsetY: Float,
    val drawWidth: Float,
    val drawHeight: Float
)

/** A-B 区間ループ再生の開始・終了時刻（ミリ秒）。 */
data class FormCheckLoopRange(
    val startMs: Long,
    val endMs: Long
)

