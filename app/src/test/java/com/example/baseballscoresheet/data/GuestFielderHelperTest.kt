package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestFielderHelperTest {

    private fun sampleLineups(): List<GameLineup> {
        val batters = (1..7).map { order ->
            GameLineup(
                gameId = 1L,
                playerId = order.toLong(),
                teamId = 10L,
                battingOrder = order,
                position = "内野",
                isStarter = true
            )
        }
        val guest = GameLineup(
            gameId = 1L,
            playerId = 100L,
            teamId = 10L,
            battingOrder = 0,
            position = "ライト",
            isStarter = true,
            isDefenseOnly = true,
            guestDisplayName = "母（助っ人）"
        )
        return batters + guest
    }

    @Test
    fun nextBattingOrder_loopsSevenPlayerLineupSkippingDefenseOnly() {
        val lineups = sampleLineups()
        assertEquals(7, GuestFielderHelper.activeBattingLineup(lineups, 10L).size)
        assertEquals(1, GuestFielderHelper.defenseOnlyEntries(lineups, 10L).size)
        assertEquals(2, GuestFielderHelper.nextBattingOrder(1, lineups, 10L))
        assertEquals(1, GuestFielderHelper.nextBattingOrder(7, lineups, 10L))
        assertTrue(GuestFielderHelper.canAddGuestFielder(lineups, 10L))
    }

    @Test
    fun canConvertToDefenseOnly_guardsAlreadyBattedPlayers() {
        val lineups = sampleLineups()
        val p6 = lineups.first { it.playerId == 6L }
        val p7 = lineups.first { it.playerId == 7L }
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 6L, pitcherId = 99L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )
        assertFalse(GuestFielderHelper.canConvertToDefenseOnly(p6, records))
        assertTrue(GuestFielderHelper.canConvertToDefenseOnly(p7, records))
        val converted = GuestFielderHelper.convertToDefenseOnly(p7, "コーチ（助っ人）")
        assertTrue(converted.isDefenseOnly)
        assertEquals(0, converted.battingOrder)
        assertTrue(GuestFielderHelper.isExcludedFromBattingStats(converted))
    }

    @Test
    fun canAddGuestFielder_supportsTenPlayerMode_andExcludesPickoff() {
        val nineBatters = (1..9).map { order ->
            GameLineup(gameId = 1L, playerId = order.toLong(), teamId = 10L, battingOrder = order, position = "内野", isStarter = true)
        }
        assertFalse(GuestFielderHelper.canAddGuestFielder(nineBatters, 10L, isTeeBall = false))
        assertTrue(GuestFielderHelper.canAddGuestFielder(nineBatters, 10L, isTeeBall = true))

        val p9 = nineBatters.last()
        val pickoffOnly = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = p9.playerId, pitcherId = 99L, pitchNumberInAtBat = 0,
                pitchResult = "牽制", runnerStatusBefore = "100", runnerStatusAfter = "100"
            )
        )
        assertTrue(GuestFielderHelper.canConvertToDefenseOnly(p9, pickoffOnly))
    }
}
