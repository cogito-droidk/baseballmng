package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualGameEntryValidationTest {

    @Test
    fun validateManualBatterLines_detectsContradictionAndIgnoresValidLines() {
        val valid = ManualBatterLine(
            playerId = 1L,
            pa = 4,
            walks = 1,
            hbp = 0,
            singles = 2,
            sacHits = 1
        ) // 4 >= 1+0+1+0+2 = 4 -> OK
        val invalid = ManualBatterLine(
            playerId = 2L,
            pa = 2,
            walks = 1,
            hbp = 1,
            singles = 1,
            doubles = 1
        ) // required = 1+1+0+0+2 = 4 > 2 -> NG

        val issues = validateManualBatterLines(
            lines = listOf(valid, invalid),
            playerNames = mapOf(1L to "山田", 2L to "佐藤")
        )
        assertEquals(1, issues.size)
        assertEquals(2L, issues[0].playerId)
        assertEquals("佐藤", issues[0].playerName)
        assertEquals(2, issues[0].currentPa)
        assertEquals(4, issues[0].requiredPa.toInt())

        assertTrue(validateManualBatterLines(listOf(valid)).isEmpty())
    }

    @Test
    fun autoCorrectManualBatterLines_raisesOnlyInvalidPa() {
        val valid = ManualBatterLine(playerId = 1L, pa = 5, singles = 2, walks = 1)
        val invalid = ManualBatterLine(playerId = 2L, pa = 1, walks = 1, hbp = 1, homeRuns = 1, sacFlies = 1)

        val corrected = autoCorrectManualBatterLines(listOf(valid, invalid))
        assertEquals(5, corrected[0].pa)
        assertEquals(4, corrected[1].pa) // 1+1+0+1+1 = 4
    }

    @Test
    fun validateAndAutoCorrect_includesStrikeoutsInRequiredPa() {
        val line = ManualBatterLine(playerId = 3L, pa = 4, singles = 2, strikeouts = 3)
        val issues = validateManualBatterLines(listOf(line), mapOf(3L to "鈴木"))
        assertEquals(1, issues.size)
        assertEquals(5, issues[0].requiredPa.toInt())

        val corrected = autoCorrectManualBatterLines(listOf(line))
        assertEquals(5, corrected.single().pa)
    }

    @Test
    fun isValidManualLines_rejectsNegativeAndInconsistentValues() {
        assertEquals(false, isValidManualBatterLine(ManualBatterLine(playerId = 1L, pa = -1)))
        assertEquals(false, isValidManualBatterLine(ManualBatterLine(playerId = 1L, pa = 1, singles = 2)))
        assertEquals(true, isValidManualBatterLine(ManualBatterLine(playerId = 1L, pa = 3, singles = 1, doubles = 1, walks = 1)))
        assertEquals(false, isValidManualPitcherLine(ManualPitcherLine(playerId = 1L, runsAllowed = 1, earnedRuns = 2)))
        assertEquals(false, isValidManualPitcherLine(ManualPitcherLine(playerId = 1L, outsRecorded = -1)))
        assertEquals(true, isValidManualPitcherLine(ManualPitcherLine(playerId = 1L, outsRecorded = 3, runsAllowed = 2, earnedRuns = 1)))
    }

    @Test
    fun validateAndAutoCorrect_usesLongWithoutOverflow() {
        val huge = ManualBatterLine(
            playerId = 9L,
            pa = 10,
            walks = Int.MAX_VALUE,
            hbp = 5
        )
        val issues = validateManualBatterLines(listOf(huge))
        assertEquals(1, issues.size)
        assertEquals(Int.MAX_VALUE.toLong() + 5L, issues.single().requiredPa)

        val corrected = autoCorrectManualBatterLines(listOf(huge))
        assertEquals(Int.MAX_VALUE, corrected.single().pa)
    }
}
