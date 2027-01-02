package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.LineupPlan
import org.junit.Assert.assertEquals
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

    @Test
    fun importCandidates_neverFallbackToOtherTeamWhenTargetTeamSpecified() {
        val g1 = Game(
            id = 1L,
            homeTeamId = 10L,
            visitorTeamId = 20L,
            date = "2026-05-01",
            location = "",
            memo = "",
            isFinished = true
        )
        val g2 = Game(
            id = 2L,
            homeTeamId = 10L,
            visitorTeamId = 30L,
            date = "2026-05-02",
            location = "",
            memo = "",
            isFinished = true
        )
        assertEquals(emptyList<Game>(), GameSetupLineupImportHelper.filterPastGameCandidates(listOf(g1, g2), 99L))
        assertEquals(listOf(2L), GameSetupLineupImportHelper.filterPastGameCandidates(listOf(g1, g2), 30L).map { it.id })
        assertEquals(listOf(2L, 1L), GameSetupLineupImportHelper.filterPastGameCandidates(listOf(g1, g2), null).map { it.id })

        val p1 = LineupPlan(id = 1L, teamId = 10L, date = "2026-05-01", title = "A", createdAt = 1L)
        val p2 = LineupPlan(id = 2L, teamId = 20L, date = "2026-05-02", title = "B", createdAt = 2L)
        assertEquals(emptyList<LineupPlan>(), GameSetupLineupImportHelper.filterLineupPlanCandidates(listOf(p1, p2), 99L))
        assertEquals(listOf(2L), GameSetupLineupImportHelper.filterLineupPlanCandidates(listOf(p1, p2), 20L).map { it.id })
    }

    @Test
    fun buildImportedLineups_preservesDhStartingPitcherAndDefenseOnly() {
        val source = listOf(
            lineup(1L, 1, "センター", isStarter = true),
            lineup(2L, 2, "ＤＨ", isStarter = true),
            lineup(10L, 0, "ピッチャー", isStarter = true),
            GameLineup(
                gameId = 1L,
                teamId = 10L,
                playerId = 11L,
                battingOrder = 0,
                position = "レフト",
                isStarter = true,
                isDefenseOnly = true
            ),
            lineup(12L, 0, "ファースト", isStarter = false)
        )

        val imported = GameSetupLineupImportHelper.buildImportedLineups(
            sourceLineups = source,
            targetPlanId = 99L,
            targetTeamId = 10L
        )
        val dhPitcher = imported.first { it.playerId == 10L }
        assertTrue(dhPitcher.isStarter)
        assertEquals(0, dhPitcher.battingOrder)
        assertEquals("ピッチャー", dhPitcher.position)
        assertEquals(99L, dhPitcher.gameId)

        val defenseOnly = imported.first { it.playerId == 11L }
        assertTrue(defenseOnly.isDefenseOnly)
        assertEquals("レフト", defenseOnly.position)

        val bench = imported.first { it.playerId == 12L }
        assertEquals(false, bench.isStarter)
        assertEquals("控え", bench.position)
    }
}
