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
}
