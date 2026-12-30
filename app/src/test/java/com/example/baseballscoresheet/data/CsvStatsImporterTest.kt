package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvStatsImporterTest {

    private val players = listOf(
        Player(10L, 1L, "山田 太郎", "やまだ", 4, "右投右打"),
        Player(11L, 1L, "佐藤 次郎", "さとう", 10, "右投右打")
    )

    @Test
    fun parseBattingCsv_matchesByUniformNumberAndComputesAtBats() {
        val csv = """
            背番号,試合数,打席数,安打,四球,死球,三振,得点,打点,盗塁
            4,31,83,30,18,3,7,29,15,40
            99,5,10,2,1,0,3,1,1,0
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, players)
        assertEquals(2, result.totalCount)
        assertEquals(1, result.matchedCount)

        val matchedRow = result.batterRows[0]
        assertNotNull(matchedRow.matchedPlayer)
        assertEquals(10L, matchedRow.line.playerId)
        assertEquals(83, matchedRow.line.pa)
        assertEquals(62, matchedRow.line.ab) // 83 - 18 - 3
        assertEquals(30, matchedRow.line.hits)
        assertEquals(40, matchedRow.line.stolenBases)

        assertNull(result.batterRows[1].matchedPlayer)
    }

    @Test
    fun parsePitchingTsv_parsesInningsAndPitchCount() {
        val tsv = "背番号\t試合数\t投球回\t投球数\t被安打\t失点\t奪三振\t与四球\t与死球\n" +
            "10\t31\t52.2\t750\t33\t78\t100\t48\t10"

        val result = CsvStatsImporter.parse(tsv, CsvImportMode.PITCHING, players)
        assertEquals(1, result.matchedCount)
        val line = result.pitcherRows.first().line
        assertEquals(11L, line.playerId)
        assertEquals(158, line.outsRecorded) // 52 * 3 + 2
        assertEquals(750, line.pitchCount)
        assertEquals(100, line.strikeouts)
        assertEquals(48, line.walks)
        assertEquals(10, line.hbp)
    }

    @Test
    fun parseGameResultsCsv_parsesMultipleGamesAndNormalizesDates() {
        val csv = """
            日付,大会名,対戦相手,得点,失点,試合形式,メモ
            2026/4/12,春季大会,東小ベアーズ,6,3,通常,1回戦
            2026-04-19,春季大会,南ファイターズ,4,4,Tボール,引き分け
            不正な日付,,西イーグルス,2,1,通常,エラー行
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, players)
        assertEquals(3, result.totalCount)
        assertEquals(2, result.matchedCount)

        val g1 = result.gameResultRows[0]
        assertEquals("2026-04-12", g1.date)
        assertEquals("春季大会", g1.tournamentName)
        assertEquals("東小ベアーズ", g1.opponentName)
        assertEquals(6, g1.myTeamScore)
        assertEquals(3, g1.opponentScore)
        assertEquals(StatsGameTypeFilter.REGULAR, g1.gameType)

        val g2 = result.gameResultRows[1]
        assertEquals(StatsGameTypeFilter.TEE_BALL, g2.gameType)
        assertEquals(false, result.gameResultRows[2].isValid)
    }

    @Test
    fun parseBattingCsv_supportsMultiGameColumns() {
        val csv = """
            日付,対戦相手,大会名,背番号,打席,安打,四球,三振,得点,打点,盗塁
            2026/4/12,東小ベアーズ,春季大会,4,4,2,1,0,2,1,2
            2026/4/19,南ファイターズ,春季大会,4,3,1,0,1,0,0,1
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, players)
        assertEquals(2, result.matchedCount)
        assertEquals(true, result.hasDateColumn)
        assertEquals(true, result.hasOpponentColumn)
        assertEquals(2, result.distinctGameCount("2026-04-01", "相手"))
        assertEquals("2026-04-12", result.batterRows[0].date)
        assertEquals("東小ベアーズ", result.batterRows[0].opponentName)
        assertEquals("春季大会", result.batterRows[0].tournamentName)
    }

    @Test
    fun parseGameResultsCsv_supportsNotionExportFormatWithLocationHomeAwayAndVideo() {
        val csv = """
            試合名,試合日,試合カテゴリ,相手,ホーム/アウェイ,球場,自チーム得点,相手得点,結果,選手記録登録,選手記録登録済,試合動画
            20261129秋季リーグ,2026/11/29,公式戦,東小ベアーズ,ホーム,第一小学校,4,4,引分け,,Yes,https://youtu.be/example001
            20261003練習試合,2026/10/03,練習試合,南ファイターズ,アウェイ,第二中学校,10,16,負,,Yes,https://youtu.be/example002
            20260224練習試合1,2026/02/22,練習試合,西イーグルス,ホーム,第一小学校,4,9,負,,Yes,https://youtu.be/example003
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, players)
        assertEquals(3, result.totalCount)
        assertEquals(3, result.matchedCount)

        val g1 = result.gameResultRows[0]
        assertEquals("2026-11-29", g1.date)
        assertEquals("秋季リーグ", g1.tournamentName)
        assertEquals("東小ベアーズ", g1.opponentName)
        assertEquals("第一小学校", g1.location)
        assertEquals(true, g1.isHome)
        assertEquals(4, g1.myTeamScore)
        assertEquals(4, g1.opponentScore)
        assertEquals("公式戦 / https://youtu.be/example001", g1.memo)

        val g2 = result.gameResultRows[1]
        assertEquals("2026-10-03", g2.date)
        assertEquals("練習試合", g2.tournamentName)
        assertEquals("南ファイターズ", g2.opponentName)
        assertEquals("第二中学校", g2.location)
        assertEquals(false, g2.isHome)
        assertEquals(10, g2.myTeamScore)
        assertEquals(16, g2.opponentScore)
        assertEquals("https://youtu.be/example002", g2.memo)

        val g3 = result.gameResultRows[2]
        assertEquals("2026-02-22", g3.date)
        assertEquals("練習試合", g3.tournamentName)
        assertEquals("西イーグルス", g3.opponentName)
        assertEquals("第一小学校", g3.location)
        assertEquals(true, g3.isHome)
    }

    @Test
    fun parseGameResultsAndBatting_parsesDivisionColumnAndCountsDistinctGamesByDivision() {
        val gameCsv = """
            日付,部門,対戦相手,得点,失点
            2026-05-01,Aチーム,東小ベアーズ,5,2
            2026-05-01,Bチーム,東小ベアーズ,3,4
        """.trimIndent()

        val gameResult = CsvStatsImporter.parse(gameCsv, CsvImportMode.GAME_RESULTS, players)
        assertEquals(true, gameResult.hasDivisionColumn)
        assertEquals(true, "部門" in gameResult.recognizedColumns)
        assertEquals("Aチーム", gameResult.gameResultRows[0].divisionName)
        assertEquals("Bチーム", gameResult.gameResultRows[1].divisionName)

        val battingCsv = """
            日付,部門,対戦相手,背番号,打席,安打
            2026-05-01,Aチーム,東小ベアーズ,4,3,2
            2026-05-01,Bチーム,東小ベアーズ,10,2,1
        """.trimIndent()

        val batResult = CsvStatsImporter.parse(battingCsv, CsvImportMode.BATTING, players)
        assertEquals(true, batResult.hasDivisionColumn)
        assertEquals("Aチーム", batResult.batterRows[0].divisionName)
        assertEquals("Bチーム", batResult.batterRows[1].divisionName)
        assertEquals(2, batResult.distinctGameCount("2026-04-01", "相手"))
    }

    @Test
    fun resolveDivisionId_matchesFullNameShortNameAndFallback() {
        val divisions = listOf(
            TeamDivision(id = 100L, teamId = 1L, name = "Aチーム", shortName = "A"),
            TeamDivision(id = 200L, teamId = 1L, name = "Bチーム", shortName = "B")
        )

        assertEquals(100L, CsvStatsImporter.resolveDivisionId("Aチーム", divisions, fallbackDivisionId = 200L))
        assertEquals(100L, CsvStatsImporter.resolveDivisionId(" a ", divisions, fallbackDivisionId = 200L))
        assertEquals(200L, CsvStatsImporter.resolveDivisionId("", divisions, fallbackDivisionId = 200L))
        assertEquals(200L, CsvStatsImporter.resolveDivisionId("未登録部門", divisions, fallbackDivisionId = 200L))
        assertNull(CsvStatsImporter.resolveDivisionId("", divisions, fallbackDivisionId = null))
    }

    @Test
    fun applySeasonSnapshot_matchesPastSeasonUniformNumber() {
        val seasons = listOf(
            TeamSeason(id = 1L, teamId = 1L, name = "2025年度", fiscalYear = 2025, isCurrent = false),
            TeamSeason(id = 2L, teamId = 1L, name = "2026年度", fiscalYear = 2026, isCurrent = true)
        )
        // 2025年度では山田は背番号15だった（現在は背番号4）
        val seasonPlayers = listOf(
            SeasonPlayer(seasonId = 1L, playerId = 10L, uniformNumber = 15)
        )

        val players2025 = CsvStatsImporter.applySeasonSnapshot(
            players = players,
            seasons = seasons,
            seasonPlayers = seasonPlayers,
            fiscalYear = 2025
        )

        val csv = """
            背番号,打席,安打
            15,4,2
        """.trimIndent()

        val result = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, players2025)
        assertEquals(1, result.matchedCount)
        assertEquals(10L, result.batterRows.first().line.playerId)
    }

    @Test
    fun defaultDateForFiscalYear_usesTodayForCurrentYearAndAprilFirstForOtherYears() {
        assertEquals(
            "2026-12-07",
            CsvStatsImporter.defaultDateForFiscalYear(2026, 2026, "2026-12-07")
        )
        assertEquals(
            "2025-04-01",
            CsvStatsImporter.defaultDateForFiscalYear(2025, 2026, "2026-12-07")
        )
    }

    @Test
    fun findColumn_doesNotFalseMatchShortAsciiAliasesOrRateColumns() {
        // 短い ASCII エイリアス (er, bb, ip 等) が number / player / era / bb/k / whip に誤マッチしない
        val pitchCsv = """
            number,player,era,whip,bb/k,投球回
            10,佐藤 次郎,2.50,1.10,1.5,3.0
        """.trimIndent()
        val pitchResult = CsvStatsImporter.parse(pitchCsv, CsvImportMode.PITCHING, players)
        val pLine = pitchResult.pitcherRows.first().line
        assertEquals(0, pLine.earnedRuns ?: 0)
        assertEquals(null, pLine.earnedRuns)
        assertEquals(0, pLine.walks)
        assertEquals(9, pLine.outsRecorded)

        // 日本語エイリアスで率・比率・得点圏系ヘッダ列に誤マッチしない
        val batCsv = """
            背番号,打席,安打,得点圏打率,三振率,与四球率
            4,4,2,.500,.250,.100
        """.trimIndent()
        val batResult = CsvStatsImporter.parse(batCsv, CsvImportMode.BATTING, players)
        val bLine = batResult.batterRows.first().line
        assertEquals(0, bLine.runs)
        assertEquals(0, bLine.strikeouts)
        assertEquals(0, bLine.walks)
    }

    @Test
    fun parseBattingCsv_blankSinglesCellFallsBackToHitsMinusExtraBaseHits() {
        val csv = """
            背番号,打席,安打,単打,二塁打,三塁打,本塁打
            4,4,3,,1,0,1
            10,3,2,1,1,0,0
        """.trimIndent()
        val result = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, players)
        val row1 = result.batterRows[0].line
        // 単打空欄なので 3 - (1 + 0 + 1) = 1
        assertEquals(1, row1.singles)
        assertEquals(3, row1.hits)

        val row2 = result.batterRows[1].line
        // 単打明示ありなので 1 をそのまま使う
        assertEquals(1, row2.singles)
    }

    @Test
    fun matchPlayer_stripsLeadingApostropheAndSupportsAnonymizedHashName() {
        val csv = """
            背番号,選手名,打席,安打
            '4,#4,4,2
        """.trimIndent()
        val result = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, players)
        assertEquals(1, result.batterRows.size)
        assertEquals(players.first { it.defaultUniformNumber == 4 }.id, result.batterRows.first().matchedPlayer?.id)
    }

    @Test
    fun parseInningsToOutsOrNull_handlesFullWidthDigitsAndDot() {
        assertEquals(7, CsvStatsImporter.parseInningsToOutsOrNull("２．１"))
        assertEquals(6, CsvStatsImporter.parseInningsToOutsOrNull("2.0"))
        assertEquals(6, CsvStatsImporter.parseInningsToOutsOrNull("'2.0"))
    }

    @Test
    fun parse_supportsQuotedNewlinesAndRejectsNegativeScoresAndInvalidDates() {
        val csv = "日付,対戦相手,得点,失点,メモ\n" +
            "2026-04-12,東小ベアーズ,5,2,\"1行目\n2行目\"\n" +
            "2026-04-19,西小ファイターズ,-1,3,負スコア\n" +
            "2026-02-31,南クラブ,4,1,存在しない日付"
        val result = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, players)
        assertEquals(3, result.gameResultRows.size)

        assertTrue(result.gameResultRows[0].isValid)
        assertEquals("1行目\n2行目", result.gameResultRows[0].memo)

        assertFalse(result.gameResultRows[1].isValid)
        assertTrue(result.gameResultRows[1].errorReason?.contains("0以上") == true)

        assertFalse(result.gameResultRows[2].isValid)
        assertTrue(result.gameResultRows[2].errorReason?.contains("日付") == true)
    }

    @Test
    fun parseInningsToOuts_supportsDecimalThirdsAndMixedFractions() {
        assertEquals(6, CsvStatsImporter.parseInningsToOuts("2"))
        assertEquals(7, CsvStatsImporter.parseInningsToOuts("2.1"))
        assertEquals(8, CsvStatsImporter.parseInningsToOuts("2.2"))
        assertEquals(7, CsvStatsImporter.parseInningsToOuts("2.33"))
        assertEquals(8, CsvStatsImporter.parseInningsToOuts("2.66"))
        assertEquals(8, CsvStatsImporter.parseInningsToOuts("2.67"))
        assertEquals(7, CsvStatsImporter.parseInningsToOuts("2 1/3"))
        assertEquals(8, CsvStatsImporter.parseInningsToOuts("2 2/3"))
        assertEquals(1, CsvStatsImporter.parseInningsToOuts("1/3"))
        assertEquals(2, CsvStatsImporter.parseInningsToOuts("2/3"))
    }

    @Test
    fun normalizeDate_rejectsNonExistentCalendarDates() {
        assertEquals("2024-02-29", CsvStatsImporter.normalizeDate("2024-02-29"))
        assertNull(CsvStatsImporter.normalizeDate("2026-02-29"))
        assertNull(CsvStatsImporter.normalizeDate("2026-02-31"))
        assertNull(CsvStatsImporter.normalizeDate("2026-04-31"))
    }

    @Test
    fun parseInningsToOutsOrNull_rejectsOverflow() {
        assertNull(CsvStatsImporter.parseInningsToOutsOrNull("1000000000"))
    }

    @Test
    fun parse_quoteInsideUnquotedFieldDoesNotSwallowFollowingRows() {
        val csv = """
            背番号,選手名,打席,安打
            1,田中"太郎,3,1
            2,佐藤次郎,4,2
        """.trimIndent()
        val parsed = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, emptyList())
        assertEquals(2, parsed.batterRows.size)
        assertEquals(1, parsed.batterRows[0].line.hits)
        assertEquals(2, parsed.batterRows[1].line.hits)
    }

    @Test
    fun parseGameResults_handlesCommaScoresRejectsUnknownIsHomeAndPreservesLineNumbers() {
        val csv = """
            日付,対戦相手,得点,失点,ホーム/アウェイ

            2026-04-12,東小,"1,0",3,不明
            2026-04-19,南小,5,2,ホーム
        """.trimIndent()
        val parsed = CsvStatsImporter.parse(csv, CsvImportMode.GAME_RESULTS, emptyList())
        assertEquals(2, parsed.gameResultRows.size)
        // 空行を挟んでも元CSVの行番号を保持（ヘッダー=1, 空行=2, 1件目=3, 2件目=4）
        assertEquals(3, parsed.gameResultRows[0].rowIndex)
        assertEquals(10, parsed.gameResultRows[0].myTeamScore)
        assertTrue(parsed.gameResultRows[0].errorReason?.contains("ホーム/アウェイ") == true)
        assertEquals(4, parsed.gameResultRows[1].rowIndex)
        assertEquals(null, parsed.gameResultRows[1].errorReason)
    }

    @Test
    fun parseBatting_warnsWhenSinglesAndHitsColumnsBothPresent() {
        val csv = """
            背番号,選手名,打席,安打,単打
            1,田中,3,2,1
        """.trimIndent()
        val parsed = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, emptyList())
        assertTrue(parsed.warnings.any { it.contains("単打") && it.contains("安打") })
    }

    @Test
    fun parseBattingAndPitching_readsGamesColumnAndNormalizesFullWidthAndApostrophe() {
        val battingCsv = """
            背番号,選手名,試合数,打席,安打
            1,田中,３,'４,２
        """.trimIndent()
        val parsedBat = CsvStatsImporter.parse(battingCsv, CsvImportMode.BATTING, emptyList())
        assertEquals(3, parsedBat.batterRows.single().line.gamesPlayed)
        assertEquals(4, parsedBat.batterRows.single().line.pa)
        assertEquals(2, parsedBat.batterRows.single().line.hits)

        val pitchingCsv = """
            背番号,選手名,登板,投球回,投球数
            1,田中,'２,3,'４５
        """.trimIndent()
        val parsedPit = CsvStatsImporter.parse(pitchingCsv, CsvImportMode.PITCHING, emptyList())
        assertEquals(2, parsedPit.pitcherRows.single().line.gamesPitched)
        assertEquals(45, parsedPit.pitcherRows.single().line.pitchCount)
    }
}
