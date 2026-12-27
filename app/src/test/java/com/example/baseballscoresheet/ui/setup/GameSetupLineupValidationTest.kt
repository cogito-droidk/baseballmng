package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSetupLineupValidationTest {

    private fun lineup(
        playerId: Long,
        order: Int,
        position: String,
        isStarter: Boolean = order > 0
    ) = GameLineup(
        gameId = 1L,
        teamId = 10L,
        playerId = playerId,
        battingOrder = order,
        position = position,
        isStarter = isStarter
    )

    @Test
    fun validateStartingLineup_rejectsDuplicatePositionsAndDuplicateOrders() {
        val dupPos = listOf(
            lineup(1L, 1, "ピッチャー"),
            lineup(2L, 2, "キャッチャー"),
            lineup(3L, 3, "ショート"),
            lineup(4L, 4, "ショート")
        )
        val posError = validateStartingLineup("テストチーム", dupPos, isTeeBall = false, isTossBall = false)
        assertNotNull(posError)
        assertTrue(posError.orEmpty().contains("守備位置"))

        // isStarter == false でも battingOrder > 0 の選手を含めて打順重複を検出する
        val dupOrder = listOf(
            lineup(1L, 1, "ピッチャー", isStarter = true),
            lineup(2L, 1, "キャッチャー", isStarter = false)
        )
        val orderError = validateStartingLineup("テストチーム", dupOrder, isTeeBall = false, isTossBall = false)
        assertNotNull(orderError)
        assertTrue(orderError.orEmpty().contains("打順"))
    }

    @Test
    fun validateStartingLineup_allowsBenchAndDhAndRequiresBatteryOnlyForStandard() {
        val valid = listOf(
            lineup(1L, 1, "ピッチャー"),
            lineup(2L, 2, "キャッチャー"),
            lineup(3L, 3, "ＤＨ"),
            lineup(4L, 4, "DH"),
            lineup(5L, 0, "控え", isStarter = false),
            lineup(6L, 0, "控え", isStarter = false)
        )
        assertNull(validateStartingLineup("テストチーム", valid, isTeeBall = false, isTossBall = false))

        val missingBattery = listOf(
            lineup(1L, 1, "ショート"),
            lineup(2L, 2, "センター")
        )
        assertNotNull(validateStartingLineup("テストチーム", missingBattery, isTeeBall = false, isTossBall = false))
        assertNull(validateStartingLineup("テストチーム", missingBattery, isTeeBall = true, isTossBall = false))
    }
}
