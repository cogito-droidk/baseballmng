package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.PositionUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpponentQuickLineupLogicTest {

    @Test
    fun fromLineup_whenEmpty_returnsMinRowsOfBlankEntries() {
        val rows = OpponentQuickLineupLogic.fromLineup(emptyList(), emptyList(), minRows = 9)
        assertEquals(9, rows.size)
        assertEquals((1..9).toList(), rows.map { it.battingOrder })
        assertFalse(OpponentQuickLineupLogic.hasAnyInput(rows))
    }

    @Test
    fun fromLineup_reflectsExistingLineupAndOmitsUnsetUniformNumber() {
        val players = listOf(
            Player(id = 10L, teamId = 2L, name = "山田", kana = "", defaultUniformNumber = 7, throwBat = "右投右打"),
            Player(id = 11L, teamId = 2L, name = "佐藤", kana = "", defaultUniformNumber = Player.UNIFORM_NUMBER_NONE, throwBat = "右投右打")
        )
        val lineup = listOf(
            GameLineup(gameId = 100L, playerId = 10L, teamId = 2L, battingOrder = 1, position = "ショート", isStarter = true),
            GameLineup(gameId = 100L, playerId = 11L, teamId = 2L, battingOrder = 2, position = "控え", isStarter = true)
        )
        val rows = OpponentQuickLineupLogic.fromLineup(lineup, players, minRows = 9)
        assertEquals(2, rows.size)
        assertEquals("7", rows[0].uniformNumberText)
        assertEquals("山田", rows[0].name)
        assertEquals("ショート", rows[0].position)
        assertEquals(10L, rows[0].existingPlayerId)

        assertEquals("", rows[1].uniformNumberText)
        assertEquals("佐藤", rows[1].name)
        assertEquals("", rows[1].position)
        assertEquals(11L, rows[1].existingPlayerId)
    }

    @Test
    fun appendRow_incrementsOrderAndCapsAtMaxRows() {
        var rows = OpponentQuickLineupLogic.createEmptyRows(9)
        rows = OpponentQuickLineupLogic.appendRow(rows)
        assertEquals(10, rows.size)
        assertEquals(10, rows.last().battingOrder)

        repeat(OpponentQuickLineupLogic.MAX_ROWS + 5) {
            rows = OpponentQuickLineupLogic.appendRow(rows)
        }
        assertEquals(OpponentQuickLineupLogic.MAX_ROWS, rows.size)
    }

    @Test
    fun sanitizeInputs_filtersNonDigitsAndStripsNewlines() {
        assertEquals("123", OpponentQuickLineupLogic.sanitizeUniformInput("a1b2c34"))
        assertEquals("鈴木太郎", OpponentQuickLineupLogic.sanitizeNameInput("鈴木\n太郎"))
        assertEquals(
            OpponentQuickLineupLogic.MAX_NAME_LENGTH,
            OpponentQuickLineupLogic.sanitizeNameInput("あ".repeat(50)).length
        )
    }

    @Test
    fun placeholderName_prefersAbbreviationThenNameThenFallback() {
        assertEquals("虎#1", OpponentQuickLineupLogic.placeholderName("虎", "タイガース", 1))
        assertEquals("タイガー#2", OpponentQuickLineupLogic.placeholderName("", "タイガース", 2))
        assertEquals("相手#3", OpponentQuickLineupLogic.placeholderName("", "", 3))
    }

    @Test
    fun resolveForSave_partialInputFillsBlankRowsAndPassesLineupValidation() {
        val rows = OpponentQuickLineupLogic.createEmptyRows(9).toMutableList().apply {
            this[0] = QuickOpponentRow(1, uniformNumberText = "18", name = "エース", position = "ピッチャー")
            this[1] = QuickOpponentRow(2, uniformNumberText = "", name = "キャッチャー君", position = "")
        }
        val resolved = OpponentQuickLineupLogic.resolveForSave(
            rows = rows,
            teamId = 50L,
            teamAbbr = "イーグ",
            teamName = "イーグルス",
            planId = 999L,
            existingPlayers = emptyList(),
            defaultPositions = PositionUtils.standardPositions,
            idSeed = 1000L
        )
        assertEquals(9, resolved.lineups.size)
        assertEquals(9, resolved.playersToUpsert.size)
        assertEquals("エース", resolved.playersToUpsert[0].name)
        assertEquals(18, resolved.playersToUpsert[0].defaultUniformNumber)
        assertEquals("ピッチャー", resolved.lineups[0].position)

        // 2番は名前あり・背番号空欄 → UNIFORM_NUMBER_NONE
        assertEquals("キャッチャー君", resolved.playersToUpsert[1].name)
        assertEquals(Player.UNIFORM_NUMBER_NONE, resolved.playersToUpsert[1].defaultUniformNumber)
        assertEquals("キャッチャー", resolved.lineups[1].position)

        // 3番は完全空欄 → 仮選手名・背番号=打順
        assertEquals("イーグ#3", resolved.playersToUpsert[2].name)
        assertEquals(3, resolved.playersToUpsert[2].defaultUniformNumber)

        val validationError = validateStartingLineup(
            teamName = "イーグルス",
            teamLineups = resolved.lineups,
            isTeeBall = false,
            isTossBall = false
        )
        assertNull(validationError)
    }

    @Test
    fun resolveForSave_updatesTemporaryPlayerInPlace_butDoesNotRenameRegisteredPlayer() {
        val tempPlayer = Player(
            id = 201L,
            teamId = 50L,
            name = "相手#1",
            kana = "",
            defaultUniformNumber = 1,
            defaultPosition = "ピッチャー",
            throwBat = "右投右打",
            isTemporary = true
        )
        val regularPlayer = Player(
            id = 202L,
            teamId = 50L,
            name = "登録選手",
            kana = "",
            defaultUniformNumber = 5,
            defaultPosition = "キャッチャー",
            throwBat = "右投右打",
            isTemporary = false
        )
        val rows = listOf(
            QuickOpponentRow(1, uniformNumberText = "10", name = "上書き仮", position = "ピッチャー", existingPlayerId = 201L),
            QuickOpponentRow(2, uniformNumberText = "22", name = "別名選手", position = "キャッチャー", existingPlayerId = 202L)
        )
        val resolved = OpponentQuickLineupLogic.resolveForSave(
            rows = rows,
            teamId = 50L,
            teamAbbr = "相手",
            teamName = "相手チーム",
            planId = 999L,
            existingPlayers = listOf(tempPlayer, regularPlayer),
            defaultPositions = PositionUtils.standardPositions,
            idSeed = 2000L
        )
        assertEquals(201L, resolved.lineups[0].playerId)
        assertEquals("上書き仮", resolved.playersToUpsert.first { it.id == 201L }.name)
        assertEquals(10, resolved.playersToUpsert.first { it.id == 201L }.defaultUniformNumber)

        // 登録選手の名前を変えたので元のID 202L は上書きされない
        assertNotEquals(202L, resolved.lineups[1].playerId)
        assertTrue(resolved.playersToUpsert.none { it.id == 202L })
        assertEquals("別名選手", resolved.playersToUpsert.first { it.id == resolved.lineups[1].playerId }.name)
        assertEquals(22, resolved.playersToUpsert.first { it.id == resolved.lineups[1].playerId }.defaultUniformNumber)
    }

    @Test
    fun appendAndRemoveBenchDefenseOnlyAndExtraStarterRows() {
        var rows = OpponentQuickLineupLogic.createEmptyRows(9)
        rows = OpponentQuickLineupLogic.appendBenchRow(rows)
        rows = OpponentQuickLineupLogic.appendDefenseOnlyRow(rows)
        rows = OpponentQuickLineupLogic.appendRow(rows)

        // グループ順: STARTER(1..10) -> DEFENSE_ONLY -> BENCH
        val starters = rows.filter { it.role == QuickOpponentRole.STARTER }
        assertEquals((1..10).toList(), starters.map { it.battingOrder })
        assertEquals(1, rows.count { it.role == QuickOpponentRole.DEFENSE_ONLY })
        assertEquals(1, rows.count { it.role == QuickOpponentRole.BENCH })
        assertTrue(OpponentQuickLineupLogic.hasAnyInput(rows))

        // 削除可否チェック（スタメンが2行以上あれば全スタメン行が削除可能）
        assertTrue(OpponentQuickLineupLogic.canRemoveRow(rows.first { it.battingOrder == 9 }, starterCount = starters.size))
        assertTrue(OpponentQuickLineupLogic.canRemoveRow(rows.first { it.battingOrder == 10 }, starterCount = starters.size))
        assertTrue(OpponentQuickLineupLogic.canRemoveRow(rows.first { it.role == QuickOpponentRole.DEFENSE_ONLY }, starterCount = starters.size))
        assertTrue(OpponentQuickLineupLogic.canRemoveRow(rows.first { it.role == QuickOpponentRole.BENCH }, starterCount = starters.size))
        assertFalse(OpponentQuickLineupLogic.canRemoveRow(rows.first { it.battingOrder == 1 }, starterCount = 1))

        // 助っ人・控え・10番スタメンを削除
        rows = OpponentQuickLineupLogic.removeRowAt(rows, rows.indexOfFirst { it.role == QuickOpponentRole.DEFENSE_ONLY })
        assertEquals(0, rows.count { it.role == QuickOpponentRole.DEFENSE_ONLY })
        rows = OpponentQuickLineupLogic.removeRowAt(rows, rows.indexOfFirst { it.role == QuickOpponentRole.BENCH })
        assertEquals(0, rows.count { it.role == QuickOpponentRole.BENCH })
        rows = OpponentQuickLineupLogic.removeRowAt(rows, rows.indexOfFirst { it.battingOrder == 10 })
        assertEquals(9, rows.size)

        // 途中のSTARTER削除時は1から振り直す
        val renumbered = OpponentQuickLineupLogic.removeRowAt(rows, 1)
        assertEquals((1..8).toList(), renumbered.map { it.battingOrder })
    }

    @Test
    fun fromLineupAndResolveForSave_roundTripsStartersDefenseOnlyAndBench() {
        val players = listOf(
            Player(1L, 50L, "投手1", "", 1, "右投右打", "ピッチャー", isTemporary = true),
            Player(2L, 50L, "捕手2", "", 2, "右投右打", "キャッチャー", isTemporary = true),
            Player(3L, 50L, "助っ人太郎", "", 99, "右投右打", "ライト", isTemporary = true),
            Player(4L, 50L, "控え花子", "", 15, "右投右打", "控え", isTemporary = true)
        )
        val originalLineup = listOf(
            GameLineup(100L, 1L, 50L, battingOrder = 1, position = "ピッチャー", isStarter = true, isDefenseOnly = false),
            GameLineup(100L, 2L, 50L, battingOrder = 2, position = "キャッチャー", isStarter = true, isDefenseOnly = false),
            GameLineup(100L, 3L, 50L, battingOrder = 0, position = "ライト", isStarter = true, isDefenseOnly = true, guestDisplayName = "助っ人太郎"),
            GameLineup(100L, 4L, 50L, battingOrder = 0, position = "控え", isStarter = false, isDefenseOnly = false)
        )

        val rows = OpponentQuickLineupLogic.fromLineup(originalLineup, players, minRows = 9)
        assertEquals(4, rows.size)
        val defenseRow = rows.single { it.role == QuickOpponentRole.DEFENSE_ONLY }
        assertEquals("助っ人太郎", defenseRow.name)
        assertEquals("99", defenseRow.uniformNumberText)
        assertEquals("ライト", defenseRow.position)

        val benchRow = rows.single { it.role == QuickOpponentRole.BENCH }
        assertEquals("控え花子", benchRow.name)
        assertEquals("15", benchRow.uniformNumberText)
        assertEquals("控え", benchRow.position)

        // 空の控え行・助っ人守備行を追加して保存
        val withExtra = OpponentQuickLineupLogic.appendBenchRow(
            OpponentQuickLineupLogic.appendDefenseOnlyRow(rows)
        )
        val resolved = OpponentQuickLineupLogic.resolveForSave(
            rows = withExtra,
            teamId = 50L,
            teamAbbr = "虎",
            teamName = "タイガース",
            planId = 100L,
            existingPlayers = players,
            defaultPositions = PositionUtils.standardPositions,
            existingBench = listOf(originalLineup.last()), // 重複しないことを確認
            idSeed = 3000L
        )
        assertEquals(6, resolved.lineups.size)
        assertEquals(1, resolved.lineups.count { it.playerId == 4L })

        val defenseLines = resolved.lineups.filter { it.isDefenseOnly }
        assertEquals(2, defenseLines.size)
        assertTrue(defenseLines.all { it.battingOrder == 0 && it.isStarter })
        assertEquals("助っ人太郎", defenseLines[0].guestDisplayName)
        assertEquals("", defenseLines[1].guestDisplayName)

        val benchLines = resolved.lineups.filter { !it.isDefenseOnly && it.battingOrder == 0 }
        assertEquals(2, benchLines.size)
        assertTrue(benchLines.all { it.position == "控え" && !it.isStarter })
        val secondBenchPlayer = resolved.playersToUpsert.first { it.id == benchLines[1].playerId }
        assertEquals("虎控#2", secondBenchPlayer.name)
        assertEquals(Player.UNIFORM_NUMBER_NONE, secondBenchPlayer.defaultUniformNumber)

        val validationError = validateStartingLineup(
            teamName = "タイガース",
            teamLineups = resolved.lineups,
            isTeeBall = false,
            isTossBall = false
        )
        assertNull(validationError)
    }

    @Test
    fun resolveForSave_withoutExistingBench_reflectsDeletedBenchAndDefenseOnly() {
        val players = listOf(
            Player(1L, 50L, "投手1", "", 1, "右投右打", "ピッチャー", isTemporary = true),
            Player(2L, 50L, "捕手2", "", 2, "右投右打", "キャッチャー", isTemporary = true),
            Player(3L, 50L, "助っ人", "", 99, "右投右打", "ライト", isTemporary = true),
            Player(4L, 50L, "控え", "", 15, "右投右打", "控え", isTemporary = true)
        )
        val originalLineup = listOf(
            GameLineup(100L, 1L, 50L, 1, "ピッチャー", true, isDefenseOnly = false),
            GameLineup(100L, 2L, 50L, 2, "キャッチャー", true, isDefenseOnly = false),
            GameLineup(100L, 3L, 50L, 0, "ライト", true, isDefenseOnly = true, guestDisplayName = "助っ人"),
            GameLineup(100L, 4L, 50L, 0, "控え", false, isDefenseOnly = false)
        )
        var rows = OpponentQuickLineupLogic.fromLineup(originalLineup, players, minRows = 9)
        rows = OpponentQuickLineupLogic.removeRowAt(rows, rows.indexOfFirst { it.role == QuickOpponentRole.DEFENSE_ONLY })
        rows = OpponentQuickLineupLogic.removeRowAt(rows, rows.indexOfFirst { it.role == QuickOpponentRole.BENCH })

        val resolved = OpponentQuickLineupLogic.resolveForSave(
            rows = rows,
            teamId = 50L,
            teamAbbr = "虎",
            teamName = "タイガース",
            planId = 100L,
            existingPlayers = players,
            defaultPositions = PositionUtils.standardPositions,
            existingBench = emptyList(),
            idSeed = 4000L
        )
        assertEquals(2, resolved.lineups.size)
        assertTrue(resolved.lineups.none { it.playerId == 3L || it.playerId == 4L })
    }

    @Test
    fun shortLineup_deleteNinthAndRestoreEightStartersPlusOneDefenseOnlyGuest() {
        var rows = OpponentQuickLineupLogic.createEmptyRows(9)
        val initialStarterCount = rows.count { it.role == QuickOpponentRole.STARTER }
        assertTrue(rows.all { OpponentQuickLineupLogic.canRemoveRow(it, initialStarterCount) })

        // 9番を削除して8人打順＋助っ人守備1人にできる
        rows = OpponentQuickLineupLogic.removeRowAt(rows, index = 8)
        assertEquals((1..8).toList(), rows.map { it.battingOrder })
        rows = OpponentQuickLineupLogic.appendDefenseOnlyRow(rows)
        assertEquals(9, rows.size)

        // 保存後に fromLineup(..., minRows = 9) で復元しても9番目が補完されない
        val resolved = OpponentQuickLineupLogic.resolveForSave(
            rows = rows,
            teamId = 50L,
            teamAbbr = "鷹",
            teamName = "ホークス",
            planId = 500L,
            existingPlayers = emptyList(),
            defaultPositions = PositionUtils.standardPositions,
            existingBench = emptyList(),
            idSeed = 5000L
        )
        val restored = OpponentQuickLineupLogic.fromLineup(
            lineup = resolved.lineups,
            allPlayers = resolved.playersToUpsert,
            minRows = 9
        )
        assertEquals(8, restored.count { it.role == QuickOpponentRole.STARTER })
        assertEquals((1..8).toList(), restored.filter { it.role == QuickOpponentRole.STARTER }.map { it.battingOrder })
        assertEquals(1, restored.count { it.role == QuickOpponentRole.DEFENSE_ONLY })

        // スタメンが1人だけの時は削除不可
        val singleStarter = OpponentQuickLineupLogic.createEmptyRows(1)
        assertFalse(OpponentQuickLineupLogic.canRemoveRow(singleStarter.single(), starterCount = 1))
        assertEquals(1, OpponentQuickLineupLogic.removeRowAt(singleStarter, 0).size)
    }
}
