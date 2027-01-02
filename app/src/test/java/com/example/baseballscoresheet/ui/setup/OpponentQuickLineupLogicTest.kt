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
        assertEquals(9, rows.size)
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
}
