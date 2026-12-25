package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.setup.LineupOcrParser
import com.example.baseballscoresheet.ui.setup.OcrTextBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirtyCsvAndOcrResilienceTest {

    private val fictionalPlayers = listOf(
        Player(id = 1L, teamId = 10L, name = "青空 太郎", kana = "あおぞら たろう", defaultUniformNumber = 1, throwBat = "右投右打"),
        Player(id = 2L, teamId = 10L, name = "森田 次郎", kana = "もりた じろう", defaultUniformNumber = 2, throwBat = "左投左打"),
        Player(id = 3L, teamId = 10L, name = "星野 三郎", kana = "ほしの さぶろう", defaultUniformNumber = 3, throwBat = "右投左打")
    )

    @Test
    fun csvImporter_handlesUtf8BomAndGarbledTextWithoutCrashing() {
        val bomCsv = "\uFEFF日付,対戦相手,得点,失点,メモ\n" +
            "2026-05-01,架空ホークス,5,2,通常試合\n" +
            "2026-05-02,文字化けチーム,3,4,?\uFFFD\n"

        val result = CsvStatsImporter.parse(bomCsv, CsvImportMode.GAME_RESULTS, fictionalPlayers)
        assertEquals(2, result.totalCount)
        assertEquals(2, result.matchedCount)
        assertEquals("2026-05-01", result.gameResultRows[0].date)
        assertEquals("架空ホークス", result.gameResultRows[0].opponentName)
        assertTrue(result.gameResultRows[1].isValid)
    }

    @Test
    fun csvImporter_handlesMissingColumnsAndExtraCommasSafely() {
        val csv = """
            日付,対戦相手,得点,失点
            2026-06-01,架空イーグルス
            2026-06-02,架空ライオンズ,7,1,余分1,余分2,余分3
            2026-06-03,,4,4
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, fictionalPlayers)
        assertEquals(3, result.totalCount)
        assertFalse(result.gameResultRows[0].isValid)
        assertTrue(result.gameResultRows[1].isValid)
        assertEquals(7, result.gameResultRows[1].myTeamScore)
        assertEquals(1, result.gameResultRows[1].opponentScore)
        assertFalse(result.gameResultRows[2].isValid)
        assertTrue(result.warnings.isNotEmpty())
    }

    @Test
    fun csvImporter_handlesQuotedFieldsWithEmbeddedNewlinesAndCommas() {
        val csv = "日付,対戦相手,得点,失点,メモ\n" +
            "2026-07-01,\"架空,タイガース\",8,3,\"初回に先制\n延長なし\"\n"

        val result = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, fictionalPlayers)
        assertTrue(result.totalCount >= 1)
        val first = result.gameResultRows.first()
        assertEquals("2026-07-01", first.date)
        assertEquals("架空,タイガース", first.opponentName)
        assertEquals(8, first.myTeamScore)
        assertEquals(3, first.opponentScore)
    }

    @Test
    fun csvImporter_handlesOnlyBlankLinesAndEmptyInput() {
        val blanks = "\n\r\n   \n\t\n\n"
        val res1 = CsvStatsImporter.parse(blanks, CsvImportMode.GAME_RESULTS, fictionalPlayers)
        val res2 = CsvStatsImporter.parse("", CsvImportMode.BATTING, fictionalPlayers)
        val res3 = CsvStatsImporter.parse("日付,対戦相手,得点,失点\n\n   \n", CsvImportMode.GAME_RESULTS, fictionalPlayers)

        assertEquals(0, res1.totalCount)
        assertTrue(res1.warnings.isNotEmpty())
        assertEquals(0, res2.totalCount)
        assertTrue(res2.warnings.isNotEmpty())
        assertEquals(0, res3.totalCount)
        assertTrue(res3.warnings.isNotEmpty())
    }

    @Test
    fun csvImporter_clampsNegativeScoresAndRejectsNonNumericScores() {
        val csv = """
            日付,対戦相手,得点,失点
            2026-07-10,架空ベアーズ,-5,-2
            2026-07-11,架空ウルフズ,abc,3
            2026-07-12,架空フォックス,4,N/A
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, fictionalPlayers)
        assertEquals(3, result.totalCount)
        assertEquals(0, result.gameResultRows[0].myTeamScore)
        assertEquals(0, result.gameResultRows[0].opponentScore)
        assertFalse(result.gameResultRows[1].isValid)
        assertFalse(result.gameResultRows[2].isValid)
    }

    @Test
    fun csvImporter_handlesExtremelyLongPlayerNameAndDuplicatePlayerNames() {
        val longName = "あ".repeat(250)
        val dupPlayers = listOf(
            Player(id = 11L, teamId = 10L, name = "重複 太郎", kana = "ちょうふく たろう", defaultUniformNumber = 10, throwBat = "右投右打"),
            Player(id = 12L, teamId = 10L, name = "重複 太郎", kana = "ちょうふく たろう", defaultUniformNumber = 20, throwBat = "右投右打")
        )
        val battingCsv = buildString {
            appendLine("背番号,選手名,打席,安打,二塁打,三塁打,本塁打")
            appendLine("99,$longName,4,2,0,0,0")
            appendLine(",重複 太郎,3,1,0,0,0")
            appendLine("20,重複 太郎,4,2,1,0,0")
        }

        val result = CsvStatsImporter.parse(battingCsv, CsvImportMode.BATTING, dupPlayers)
        assertEquals(3, result.totalCount)
        assertNull(result.batterRows[0].matchedPlayer)
        assertTrue(result.batterRows[0].rawLabel.length > 200)
        assertEquals(11L, result.batterRows[1].matchedPlayer?.id)
        assertEquals(12L, result.batterRows[2].matchedPlayer?.id)
        assertEquals(2, result.matchedCount)
    }

    @Test
    fun csvImporter_pitchingInvalidInningsAndNonNumericValuesDoNotCrash() {
        val csv = """
            背番号,選手名,投球回,投球数,被安打,失点,自責点,奪三振,与四球,与死球
            1,青空 太郎,abc,xyz,-1,2,NaN,3,1,0
            2,森田 次郎,3.9,50,4,1,1,5,0,0
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.PITCHING, fictionalPlayers)
        assertEquals(2, result.totalCount)
        assertEquals(0, result.matchedCount) // 両行とも投球回不正で errorReason != null のため有効件数 0
        assertEquals(0, result.pitcherRows[0].line.outsRecorded)
        assertEquals(0, result.pitcherRows[0].line.pitchCount)
        assertEquals(0, result.pitcherRows[1].line.outsRecorded)
        assertTrue(result.pitcherRows[1].errorReason != null)
        assertEquals(50, result.pitcherRows[1].line.pitchCount)
    }

    @Test
    fun lineupOcrParser_handlesEmptyGarbledAndExtremelyLongInputsSafely() {
        val emptyRes = LineupOcrParser.parse(emptyList())
        assertEquals(0, emptyRes.detectedTableRowCount)
        assertFalse(emptyRes.isCountMatched)

        val longName = "架".repeat(220)
        val noisyBoxes = listOf(
            OcrTextBox("打順", 10f, 10f, 50f, 30f),
            OcrTextBox("守備", 60f, 10f, 100f, 30f),
            OcrTextBox("氏名", 110f, 10f, 220f, 30f),
            OcrTextBox("背番号", 230f, 10f, 280f, 30f),
            OcrTextBox("1", 10f, 40f, 50f, 60f),
            OcrTextBox("投", 60f, 40f, 100f, 60f),
            OcrTextBox(longName, 110f, 40f, 220f, 60f),
            OcrTextBox("1", 230f, 40f, 280f, 60f),
            OcrTextBox("2", 10f, 70f, 50f, 90f),
            OcrTextBox("", 60f, 70f, 100f, 90f),
            OcrTextBox("重複 太郎", 110f, 70f, 220f, 90f),
            OcrTextBox("-9", 230f, 70f, 280f, 90f),
            OcrTextBox("3", 10f, 100f, 50f, 120f),
            OcrTextBox("遊", 60f, 100f, 100f, 120f),
            OcrTextBox("重複 太郎", 110f, 100f, 220f, 120f),
            OcrTextBox("abc", 230f, 100f, 280f, 120f)
        )

        val result = LineupOcrParser.parse(noisyBoxes, expectedStarterCount = 9)
        assertNotNull(result)
        assertEquals(3, result.detectedTableRowCount)
        assertEquals(longName, result.rows[0].name)
        assertEquals("ピッチャー", result.rows[0].position)
        assertNull(result.rows[1].uniformNumber)
        assertNull(result.rows[2].uniformNumber)
        assertFalse(result.isCountMatched)
    }
}
