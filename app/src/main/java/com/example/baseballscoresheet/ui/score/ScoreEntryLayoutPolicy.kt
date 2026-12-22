package com.example.baseballscoresheet.ui.score

/**
 * スコア入力画面（ScoreEntryScreen）のレイアウトモード。
 *
 * 標準のスマホ縦画面では既存の 1 画面完結縦4段レイアウト（[PORTRAIT_FIT]）を維持し、
 * 横画面（幅が十分あり横長）および低身長な縦画面でのみ安全にレイアウトを切り替える。
 */
enum class ScoreEntryLayoutMode {
    /** 標準のスマホ縦画面・タブレット縦画面（既存レイアウトをそのまま維持） */
    PORTRAIT_FIT,
    /** 高さが不足する縦画面向けの縦スクロールフォールバック */
    PORTRAIT_SCROLL_FALLBACK,
    /** 横画面向けの左右 2 ペインレイアウト */
    LANDSCAPE_TWO_PANE
}

object ScoreEntryLayoutPolicy {
    const val LANDSCAPE_MIN_WIDTH_DP = 600
    const val PORTRAIT_MIN_FIT_HEIGHT_DP = 640
    const val COMPACT_PORTRAIT_MAX_HEIGHT_DP = 780

    fun isCompactPortrait(
        maxHeightDp: Int,
        fontScale: Float = 1.0f
    ): Boolean = maxHeightDp < COMPACT_PORTRAIT_MAX_HEIGHT_DP || fontScale > 1.05f

    fun resolveLayoutMode(
        maxWidthDp: Int,
        maxHeightDp: Int,
        fontScale: Float = 1.0f
    ): ScoreEntryLayoutMode {
        val effectiveScale = fontScale.coerceAtLeast(1.0f)
        val requiredFitHeightDp = if (effectiveScale > 1.05f) {
            (640f * effectiveScale).toInt()
        } else {
            PORTRAIT_MIN_FIT_HEIGHT_DP
        }
        return when {
            maxWidthDp >= LANDSCAPE_MIN_WIDTH_DP && maxWidthDp > maxHeightDp ->
                ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE
            maxHeightDp < requiredFitHeightDp ->
                ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK
            else ->
                ScoreEntryLayoutMode.PORTRAIT_FIT
        }
    }
}
