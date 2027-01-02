package com.example.baseballscoresheet.ui.setup

import androidx.compose.runtime.mutableStateListOf
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonPlayer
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

        // 範囲外・同一位置は無視され、空き枠から埋まっている枠への移動も機能する
        moveSimulatorLineupItem(from = -1, to = 1, maxBattingOrder = 9, simulatorLineups = lineups)
        moveSimulatorLineupItem(from = 0, to = 0, maxBattingOrder = 9, simulatorLineups = lineups)
        moveSimulatorLineupItem(from = 2, to = 0, maxBattingOrder = 9, simulatorLineups = lineups)
        assertEquals(3, lineups.first { it.playerId == 3L }.battingOrder)
    }

    @Test
    fun resolveSimulatorTeamPlayers_appliesSeasonOverridesActiveFallbackAndDivisionFilter() {
        val players = listOf(
            Player(1L, 1L, "現役A", "", 1, "右投右打", isActive = true, divisionIds = listOf(10L)),
            Player(2L, 1L, "卒団だが起用中", "", 2, "右投右打", isActive = false, divisionIds = listOf(20L)),
            Player(3L, 1L, "卒団未使用", "", 3, "右投右打", isActive = false, divisionIds = listOf(10L)),
            Player(4L, 2L, "他チーム", "", 4, "右投右打", isActive = true, divisionIds = listOf(10L))
        )
        val seasonPlayers = listOf(
            SeasonPlayer(seasonId = 50L, playerId = 1L, uniformNumber = 99, defaultPosition = "ショート", isActive = true, divisionIds = listOf(10L))
        )
        val usedLineups = listOf(
            GameLineup(100L, 2L, 1L, 1, "ピッチャー", isStarter = true)
        )

        val resolved = resolveSimulatorTeamPlayers(
            allPlayers = players,
            selectedTeamId = 1L,
            planSeasonId = 50L,
            allSeasonPlayers = seasonPlayers,
            simulatorLineups = usedLineups,
            selectedDivisionFilterId = 10L
        )
        assertEquals(listOf(1L, 2L), resolved.map { it.id })
        assertEquals(99, resolved.first { it.id == 1L }.defaultUniformNumber)
        assertEquals("ショート", resolved.first { it.id == 1L }.defaultPosition)

        // 全員 isActive=false かつラインナップ未使用の場合は resolved 全体へフォールバックする
        val allInactive = listOf(
            Player(10L, 1L, "非現役1", "", 10, "右投右打", isActive = false),
            Player(11L, 1L, "非現役2", "", 11, "右投右打", isActive = false)
        )
        val fallback = resolveSimulatorTeamPlayers(
            allPlayers = allInactive,
            selectedTeamId = 1L,
            planSeasonId = null,
            allSeasonPlayers = emptyList(),
            simulatorLineups = emptyList(),
            selectedDivisionFilterId = null
        )
        assertEquals(listOf(10L, 11L), fallback.map { it.id })
    }

    @Test
    fun resolveSimulatorTeamPlayers_synthesizesGuestPlayersEvenWithDivisionFilter() {
        val players = listOf(
            Player(1L, 1L, "現役A", "", 1, "右投右打", isActive = true, divisionIds = listOf(10L)),
            Player(2L, 1L, "別部門B", "", 2, "右投右打", isActive = true, divisionIds = listOf(20L))
        )
        val guestLineup = GameLineup(
            gameId = 100L,
            playerId = -1100L,
            teamId = 1L,
            battingOrder = 0,
            position = "ライト",
            isStarter = true,
            isDefenseOnly = true,
            guestDisplayName = "助っ人A"
        )
        val resolved = resolveSimulatorTeamPlayers(
            allPlayers = players,
            selectedTeamId = 1L,
            planSeasonId = null,
            allSeasonPlayers = emptyList(),
            simulatorLineups = listOf(guestLineup),
            selectedDivisionFilterId = 10L
        )
        assertEquals(listOf(1L, -1100L), resolved.map { it.id })
        val guest = resolved.first { it.id == -1100L }
        assertEquals("助っ人A", guest.name)
        assertEquals("ライト", guest.defaultPosition)
        assertEquals(true, guest.isTemporary)
        assertEquals(true, guest.isActive)
    }

    @Test
    fun syncSimulatorLineupsFromDb_detectsDhAndAppendsNewTeamPlayersAsBench() {
        val players = samplePlayers(4)
        val savedDb = listOf(
            GameLineup(100L, 1L, 1L, 0, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 1, "ＤＨ", isStarter = true)
        )
        val list = mutableStateListOf<GameLineup>()
        var dhDetected = false
        syncSimulatorLineupsFromDb(
            tid = 1L,
            simGameId = 100L,
            allLineups = savedDb,
            allPlayers = players,
            positions = PositionUtils.standardPositions,
            simulatorLineups = list,
            onUseDhDetected = { dhDetected = it }
        )

        assertTrue(dhDetected)
        assertEquals(4, list.size)
        assertEquals("控え", list.first { it.playerId == 3L }.position)
        assertFalse(list.first { it.playerId == 4L }.isStarter)
    }

    @Test
    fun applyUseDhChange_togglesPitcherOrderAndRemovesDh() {
        val lineups = mutableStateListOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 2, "キャッチャー", isStarter = true),
            GameLineup(100L, 3L, 1L, 3, "ファースト", isStarter = true)
        )

        applyUseDhChange(checked = true, simulatorLineups = lineups)
        assertEquals(0, lineups.first { it.playerId == 1L }.battingOrder)

        lineups.add(GameLineup(100L, 4L, 1L, 1, "ＤＨ", isStarter = true))
        applyUseDhChange(checked = false, simulatorLineups = lineups)

        val dh = lineups.first { it.playerId == 4L }
        assertFalse(dh.isStarter)
        assertEquals("控え", dh.position)
        assertEquals(0, dh.battingOrder)
        assertEquals(1, lineups.first { it.playerId == 1L }.battingOrder)
    }

    @Test
    fun applyPositionSelectionState_handlesBenchRestSwapsDhPitcherAndInningMode() {
        val lineups = mutableStateListOf(
            GameLineup(100L, 1L, 1L, 0, "ピッチャー", isStarter = true),
            GameLineup(100L, 2L, 1L, 1, "キャッチャー", isStarter = true),
            GameLineup(100L, 3L, 1L, 2, "ファースト", isStarter = true),
            GameLineup(100L, 4L, 1L, 0, "控え", isStarter = false)
        )

        // 存在しない選手は NOT_FOUND
        assertEquals(
            PositionSelectionOutcome.NOT_FOUND,
            applyPositionSelectionState("レフト", 999L, true, lineups, lineups.toList()) {}
        )

        // スタメン同士の守備交換（非DH投手）: 打順維持・守備交換
        val swapFielders = applyPositionSelectionState("ファースト", 2L, true, lineups, lineups.toList()) {}
        assertEquals(PositionSelectionOutcome.SWAPPED, swapFielders)
        assertEquals("ファースト", lineups.first { it.playerId == 2L }.position)
        assertEquals(1, lineups.first { it.playerId == 2L }.battingOrder)
        assertEquals("キャッチャー", lineups.first { it.playerId == 3L }.position)
        assertEquals(2, lineups.first { it.playerId == 3L }.battingOrder)

        // DH投手(order=0)と野手(order=1)の守備交換: 打順も入れ替わる
        val swapDhPitcher = applyPositionSelectionState("ピッチャー", 2L, true, lineups, lineups.toList()) {}
        assertEquals(PositionSelectionOutcome.SWAPPED, swapDhPitcher)
        assertEquals("ピッチャー", lineups.first { it.playerId == 2L }.position)
        assertEquals(0, lineups.first { it.playerId == 2L }.battingOrder)
        assertEquals("ファースト", lineups.first { it.playerId == 1L }.position)
        assertEquals(1, lineups.first { it.playerId == 1L }.battingOrder)

        // 控え選手を既存ポジションに割り当てるとスタメン交代
        val subIn = applyPositionSelectionState("キャッチャー", 4L, true, lineups, lineups.toList()) {}
        assertEquals(PositionSelectionOutcome.SWAPPED, subIn)
        assertTrue(lineups.first { it.playerId == 4L }.isStarter)
        assertEquals(2, lineups.first { it.playerId == 4L }.battingOrder)
        assertFalse(lineups.first { it.playerId == 3L }.isStarter)
        assertEquals("控え", lineups.first { it.playerId == 3L }.position)

        // 休み設定
        val restOutcome = applyPositionSelectionState("休み", 4L, true, lineups, lineups.toList()) {}
        assertEquals(PositionSelectionOutcome.UPDATED, restOutcome)
        assertEquals("休み", lineups.first { it.playerId == 4L }.position)
        assertFalse(lineups.first { it.playerId == 4L }.isStarter)

        // イニング編集モード（非スターターモード）は onCommitInningEdit を呼ぶ
        var committed: List<GameLineup>? = null
        val inningOutcome = applyPositionSelectionState(
            pos = "控え",
            targetPlayerId = 1L,
            isStarterMode = false,
            simulatorLineups = lineups,
            effectiveLineupsForPreview = lineups.toList(),
            onCommitInningEdit = { committed = it }
        )
        assertEquals(PositionSelectionOutcome.UPDATED, inningOutcome)
        val committedList = committed ?: error("committed should not be null")
        assertFalse(committedList.first { it.playerId == 1L }.isStarter)
        assertEquals("控え", committedList.first { it.playerId == 1L }.position)
    }

    @Test
    fun commitSimulatorInningEdit_and_computeChangedPlayerIdsInInning_trackInningDiffs() {
        val players = samplePlayers(10)
        val starters = (1..9).map { i ->
            GameLineup(100L, i.toLong(), 1L, i, PositionUtils.standardPositions[i - 1], isStarter = true)
        } + GameLineup(100L, 10L, 1L, 0, "控え", isStarter = false)
        val subSteps = mutableStateListOf<SubStep>()

        // スタメンモードでは何もしない
        commitSimulatorInningEdit(
            selectedInningForPreview = "スタメン",
            nextLineups = starters,
            simulatorLineups = starters,
            subSteps = subSteps,
            teamPlayers = players,
            simGameId = 100L,
            teamId = 1L,
            isTeeBall = false,
            isTossBall = false,
            maxBattingOrder = 9,
            useDH = false
        )
        assertTrue(subSteps.isEmpty())
        assertTrue(
            computeChangedPlayerIdsInInning(
                isStarterMode = true,
                selectedInningForPreview = "スタメン",
                simulatorLineups = starters,
                subSteps = subSteps,
                effectiveLineupsForPreview = starters,
                teamPlayers = players,
                simGameId = 100L,
                teamId = 1L,
                isTeeBall = false,
                isTossBall = false
            ).isEmpty()
        )

        // 3回表に 1番投手(id=1) を控え(id=10) と交代
        val next3rd = starters.map {
            when (it.playerId) {
                1L -> it.copy(isStarter = false, battingOrder = 0, position = "控え")
                10L -> it.copy(isStarter = true, battingOrder = 1, position = "ピッチャー")
                else -> it
            }
        }
        commitSimulatorInningEdit(
            selectedInningForPreview = "3回表",
            nextLineups = next3rd,
            simulatorLineups = starters,
            subSteps = subSteps,
            teamPlayers = players,
            simGameId = 100L,
            teamId = 1L,
            isTeeBall = false,
            isTossBall = false,
            maxBattingOrder = 9,
            useDH = false
        )
        assertTrue(subSteps.any { it.inning == "3回表" })

        val changed = computeChangedPlayerIdsInInning(
            isStarterMode = false,
            selectedInningForPreview = "3回表",
            simulatorLineups = starters,
            subSteps = subSteps,
            effectiveLineupsForPreview = next3rd,
            teamPlayers = players,
            simGameId = 100L,
            teamId = 1L,
            isTeeBall = false,
            isTossBall = false
        )
        assertEquals(setOf(10L), changed)

        // removePlayerFromStarter の非スターターモードでもコールバックが呼ばれる
        var removedList: List<GameLineup>? = null
        val removed = removePlayerFromStarter(
            playerId = 2L,
            isStarterMode = false,
            simulatorLineups = mutableStateListOf<GameLineup>().apply { addAll(starters) },
            effectiveLineupsForPreview = next3rd,
            onCommitInningEdit = { removedList = it }
        )
        assertTrue(removed)
        assertFalse((removedList ?: error("removedList")).first { it.playerId == 2L }.isStarter)
        assertFalse(
            removePlayerFromStarter(
                playerId = 999L,
                isStarterMode = true,
                simulatorLineups = mutableStateListOf<GameLineup>().apply { addAll(starters) },
                effectiveLineupsForPreview = starters,
                onCommitInningEdit = {}
            )
        )
    }

    @Test
    fun resolveSimulatorTeamPlayers_excludesNewSeasonPlayersAndRespectsDivisionForBench() {
        val p2026 = Player(id = 1L, teamId = 10L, name = "既存", kana = "", defaultUniformNumber = 1, throwBat = "右投右打", defaultPosition = "投手", isActive = true, divisionIds = listOf(100L))
        val p2027New = Player(id = 2L, teamId = 10L, name = "新入団", kana = "", defaultUniformNumber = 2, throwBat = "右投右打", defaultPosition = "捕手", isActive = true, divisionIds = listOf(100L))
        val pOtherDiv = Player(id = 3L, teamId = 10L, name = "他部門", kana = "", defaultUniformNumber = 3, throwBat = "右投右打", defaultPosition = "一塁", isActive = true, divisionIds = listOf(200L))

        val sp2026 = listOf(
            SeasonPlayer(seasonId = 2026L, playerId = 1L, uniformNumber = 10, isActive = true, divisionIds = listOf(100L)),
            SeasonPlayer(seasonId = 2026L, playerId = 3L, uniformNumber = 30, isActive = true, divisionIds = listOf(200L))
        )
        val benchLineups = listOf(
            GameLineup(gameId = 99L, playerId = 1L, teamId = 10L, battingOrder = 1, position = "ピッチャー", isStarter = true),
            GameLineup(gameId = 99L, playerId = 3L, teamId = 10L, battingOrder = 0, position = "控え", isStarter = false)
        )

        val resolved = resolveSimulatorTeamPlayers(
            allPlayers = listOf(p2026, p2027New, pOtherDiv),
            selectedTeamId = 10L,
            planSeasonId = 2026L,
            allSeasonPlayers = sp2026,
            simulatorLineups = benchLineups,
            selectedDivisionFilterId = 100L
        )
        assertEquals(listOf(1L), resolved.map { it.id })
        assertEquals(10, resolved.first().defaultUniformNumber)
    }
}
