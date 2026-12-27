package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingPlayCheckTest {

    private fun record(
        id: Long,
        gameId: Long = 1L,
        inning: Int = 1,
        isTop: Boolean = true,
        battingOrder: Int? = 1,
        batterId: Long = 10L,
        isPending: Boolean = true,
        detail: String = "単打"
    ) = PitchRecord(
        id = id,
        gameId = gameId,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = 20L,
        pitchNumberInAtBat = 1,
        pitchResult = "インプレイ",
        playResultType = "安打",
        playResultDetail = detail,
        runnerStatusBefore = "000",
        runnerStatusAfter = "100",
        eventType = PitchRecord.EVENT_AT_BAT,
        battingOrder = battingOrder,
        isPending = isPending
    )

    private val players = listOf(
        Player(id = 10L, teamId = 1L, name = "山田", kana = "やまだ", defaultUniformNumber = 1, throwBat = "右投右打", isTemporary = false),
        Player(id = 11L, teamId = 1L, name = "佐藤", kana = "さとう", defaultUniformNumber = 2, throwBat = "右投右打", isTemporary = false),
        Player(id = 12L, teamId = 1L, name = "田中", kana = "たなか", defaultUniformNumber = 3, throwBat = "右投右打", isTemporary = false)
    )

    @Test
    fun extractPendingPlays_sortsByInningThenHalfThenBattingOrderThenId() {
        val records = listOf(
            record(id = 5, inning = 3, isTop = true, battingOrder = 2, batterId = 11L),
            record(id = 4, inning = 1, isTop = false, battingOrder = 1, batterId = 10L),
            record(id = 3, inning = 1, isTop = true, battingOrder = 5, batterId = 12L),
            record(id = 2, inning = 1, isTop = true, battingOrder = null, batterId = 10L),
            record(id = 1, inning = 1, isTop = true, battingOrder = 2, batterId = 11L),
            record(id = 9, inning = 1, isTop = true, battingOrder = 1, batterId = 10L, isPending = false)
        )

        val result = extractPendingPlays(records, players)
        assertEquals(listOf(1L, 3L, 2L, 4L, 5L), result.map { it.record.id })
        assertEquals("1回表", result[0].inningLabel)
        assertEquals("2番", result[0].battingOrderLabel)
        assertEquals("佐藤", result[0].batterName)
        assertEquals("-", result[2].battingOrderLabel)
        assertEquals("1回裏", result[3].inningLabel)
    }

    @Test
    fun countPendingPlays_andByGame_countOnlyPending() {
        val records = listOf(
            record(id = 1, gameId = 1L, isPending = true),
            record(id = 2, gameId = 1L, isPending = false),
            record(id = 3, gameId = 2L, isPending = true),
            record(id = 4, gameId = 2L, isPending = true)
        )

        assertEquals(3, countPendingPlays(records))
        assertEquals(mapOf(1L to 1, 2L to 2), countPendingPlaysByGame(records))
        assertEquals("? 要確認 2", formatPendingBadgeText(2))
    }

    @Test
    fun finishConfirm_becomesFalseAfterClearingAllPending() {
        val initial = listOf(
            record(id = 1, isPending = true),
            record(id = 2, isPending = false)
        )
        assertTrue(shouldShowFinishPendingConfirm(initial))

        val cleared = initial.map { it.copy(isPending = false) }
        assertFalse(shouldShowFinishPendingConfirm(cleared))
        assertEquals(0, countPendingPlays(cleared))
        assertTrue(extractPendingPlays(cleared, players).isEmpty())
    }
}
