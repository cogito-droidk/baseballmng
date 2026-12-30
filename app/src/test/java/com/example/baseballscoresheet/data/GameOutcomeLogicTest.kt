package com.example.baseballscoresheet.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOutcomeLogicTest {

    @Test
    fun lotteryPredicates_matchTrimmedReasons() {
        assertTrue(GameOutcomeLogic.isLotteryWin("抽選勝ち"))
        assertTrue(GameOutcomeLogic.isLotteryWin(" 抽選勝ち "))
        assertFalse(GameOutcomeLogic.isLotteryWin("抽選負け"))

        assertTrue(GameOutcomeLogic.isLotteryLoss("抽選負け"))
        assertFalse(GameOutcomeLogic.isLotteryLoss("引き分け"))

        assertTrue(GameOutcomeLogic.isLottery("抽選勝ち"))
        assertTrue(GameOutcomeLogic.isLottery("抽選負け"))
        assertFalse(GameOutcomeLogic.isLottery("サヨナラ"))
    }
}
