package com.example.baseballscoresheet.ui.setup

import androidx.compose.runtime.mutableStateListOf
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.PositionUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineupSimulatorActionsTest {

    private fun samplePlayers(count: Int = 11): List<Player> {
        val defaultPositions = PositionUtils.standardPositions
        return (1..count).map { idx ->
            Player(
                id = idx.toLong(),
                teamId = 1L,
                name = "選手$idx",
                kana = "せんしゅ$idx",
                defaultUniformNumber = idx,
                throwBat = "右投右打",
                defaultPosition = defaultPositions.getOrElse(idx - 1) { "控え" }
            )
        }
    }

    @Test
    fun syncSimulatorLineupsFromDb_autoAssignsOnlyWhenDbIsEmpty() {
        val players = samplePlayers(10)
        val initialList = mutableStateListOf<GameLineup>()

        syncSimulatorLineupsFromDb(
            tid = 1L,
            simGameId = 100L,
            allLineups = emptyList(),
            allPlayers = players,
            positions = PositionUtils.standardPositions,
            simulatorLineups = initialList,
            onUseDhDetected = {}
        )
        assertEquals(9, initialList.count { it.isStarter })

        val savedAllBench = players.map { p ->
            GameLineup(
                gameId = 100L,
                playerId = p.id,
                teamId = 1L,
                battingOrder = 0,
                position = "控え",
                isStarter = false
            )
        }
        val reloadedList = mutableStateListOf<GameLineup>()
        syncSimulatorLineupsFromDb(
            tid = 1L,
            simGameId = 100L,
            allLineups = savedAllBench,
            allPlayers = players,
            positions = PositionUtils.standardPositions,
            simulatorLineups = reloadedList,
            onUseDhDetected = {}
        )
        assertEquals(0, reloadedList.count { it.isStarter })
    }

    @Test
    fun removePlayerFromStarter_and_clearAllStarters_preserveRestAndUnsetStarters() {
        val lineups = mutableStateListOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 2, "キャッチャー", isStarter = true),
            GameLineup(100L, 3L, 1L, 0, "休み", isStarter = false),
            GameLineup(100L, 4L, 1L, 0, "控え", isStarter = false)
        )

        val removed = removePlayerFromStarter(
            playerId = 1L,
            isStarterMode = true,
            simulatorLineups = lineups,
            effectiveLineupsForPreview = lineups.toList(),
            onCommitInningEdit = {}
        )
        assertTrue(removed)
        val player1 = lineups.first { it.playerId == 1L }
        assertFalse(player1.isStarter)
        assertEquals(0, player1.battingOrder)
        assertEquals("控え", player1.position)
        assertTrue(lineups.first { it.playerId == 2L }.isStarter)

        clearAllStarters(lineups)
        assertEquals(0, lineups.count { it.isStarter })
        assertTrue(lineups.filter { it.playerId != 3L }.all { it.position == "控え" && it.battingOrder == 0 })
        assertEquals("休み", lineups.first { it.playerId == 3L }.position)
    }

    @Test
    fun applyPositionSelectionState_allowsUnsetWhileKeepingBattingOrder() {
        val lineups = mutableStateListOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 2, "キャッチャー", isStarter = true)
        )

        val outcome = applyPositionSelectionState(
            pos = "未設定",
            targetPlayerId = 1L,
            isStarterMode = true,
            simulatorLineups = lineups,
            effectiveLineupsForPreview = lineups.toList(),
            onCommitInningEdit = {}
        )
        assertEquals(PositionSelectionOutcome.UPDATED, outcome)
        val updated = lineups.first { it.playerId == 1L }
        assertTrue(updated.isStarter)
        assertEquals(1, updated.battingOrder)
        assertEquals("未設定", updated.position)
    }

    @Test
    fun moveSimulatorLineupItem_preservesEmptySlotsWhenSwapping() {
        val lineups = mutableStateListOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", isStarter = true),
            // 2番は未設定（空き枠）
            GameLineup(100L, 3L, 1L, 3, "ファースト", isStarter = true)
        )

        // 3番(index 2)を空き枠の2番(index 1)へ移動
        moveSimulatorLineupItem(from = 2, to = 1, maxBattingOrder = 9, simulatorLineups = lineups)
        assertEquals(1, lineups.first { it.playerId == 1L }.battingOrder)
        assertEquals(2, lineups.first { it.playerId == 3L }.battingOrder)
        assertNull(lineups.find { it.battingOrder == 3 })

        // 1番(index 0)と2番(index 1)を入れ替え
        moveSimulatorLineupItem(from = 0, to = 1, maxBattingOrder = 9, simulatorLineups = lineups)
        assertEquals(2, lineups.first { it.playerId == 1L }.battingOrder)
        assertEquals(1, lineups.first { it.playerId == 3L }.battingOrder)
    }
}
