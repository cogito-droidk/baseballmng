package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerDisplayFormatterTest {

    private fun player(name: String, number: Int) = Player(
        id = 1L,
        teamId = 1L,
        name = name,
        kana = "",
        defaultUniformNumber = number,
        throwBat = "右投右打",
        defaultPosition = "控え"
    )

    @Test
    fun formatWithNumber_hidesUnsetOrNegativeNumbers() {
        assertEquals("#10 山田太郎", PlayerDisplayFormatter.formatWithNumber(player("山田太郎", 10)))
        assertEquals("山田太郎", PlayerDisplayFormatter.formatWithNumber(player("山田太郎", Player.UNIFORM_NUMBER_NONE)))
        assertEquals("山田太郎", PlayerDisplayFormatter.formatWithNumber(player("山田太郎", -1)))
        assertEquals("山田太郎", PlayerDisplayFormatter.formatWithNumber("山田太郎", -1))
        assertEquals("#7 佐藤", PlayerDisplayFormatter.formatWithNumber("佐藤", 7))
    }

    @Test
    fun formatShort_usesNumberOrPrefix() {
        assertEquals("#5", PlayerDisplayFormatter.formatShort(player("鈴木一郎", 5)))
        assertEquals("鈴木一", PlayerDisplayFormatter.formatShort(player("鈴木一郎", Player.UNIFORM_NUMBER_NONE)))
    }
}
