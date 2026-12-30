package com.example.baseballscoresheet.data

/**
 * 試合終了理由・抽選勝敗の判定を統一する純粋ヘルパー。
 */
object GameOutcomeLogic {

    const val REASON_LOTTERY_WIN = "抽選勝ち"
    const val REASON_LOTTERY_LOSS = "抽選負け"
    const val REASON_DRAW = "引き分け"
    const val REASON_WALKOFF = "サヨナラ"
    const val REASON_CALLED_SCORE = "点差コールド"
    const val REASON_CALLED_RAIN = "降雨コールド"
    const val REASON_TIME_UP = "時間切れ"

    fun isLotteryWin(endReason: String): Boolean = endReason.trim() == REASON_LOTTERY_WIN

    fun isLotteryLoss(endReason: String): Boolean = endReason.trim() == REASON_LOTTERY_LOSS

    fun isLottery(endReason: String): Boolean {
        val trimmed = endReason.trim()
        return trimmed == REASON_LOTTERY_WIN || trimmed == REASON_LOTTERY_LOSS
    }
}
