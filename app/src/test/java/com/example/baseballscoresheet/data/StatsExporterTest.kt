package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsExporterTest {

    private fun sampleSnapshot(): TeamStatsSnapshot {
        val team = Team(1L, "ベボマネ少年団", "ベボ", isMyTeam = true)
        val batter = BatterStats(
            playerId = 10L,
            playerName = "山田 太郎",
            uniformNumber = 4,
            games = 5,
            pa = 15,
            ab = 12,
            hits = 5,
            singles = 4,
            doubles = 1,
            walks = 2,
            hbp = 1,
            strikeouts = 2,
            runs = 4,
            rbi = 3,
            stolenBases = 3
        )
        val pitcher = PitcherStats(
            playerId = 11L,
            playerName = "佐藤 次郎",
            uniformNumber = 1,
            games = 3,
            outsRecorded = 18,
            pitchCount = 95,
            hitsAllowed = 4,
            runsAllowed = 2,
            earnedRuns = 2,
            strikeouts = 8,
            walks = 3,
            hbp = 1,
            baseInnings = 5
        )
        return TeamStatsSnapshot(
            myTeam = team,
            filteredGameCount = 5,
            record = TeamRecordSummary(games = 5, wins = 3, losses = 1, draws = 1, runsScored = 22, runsAllowed = 14),
            teamBatting = batter.copy(playerId = -1L, playerName = team.name),
            teamPitching = pitcher.copy(playerId = -1L, playerName = team.name),
            batters = listOf(batter),
            pitchers = listOf(pitcher)
        )
    }

    @Test
    fun exportBattingCsv_containsBomHeaderAndPlayerRow() {
        val csv = StatsExporter.exportBattingCsv(sampleSnapshot())
        assertTrue(csv.startsWith("\uFEFF背番号,選手名,試合数"))
        assertTrue(csv.contains("4,山田 太郎,5,15,12,5"))
    }

    @Test
    fun exportPitchingCsv_containsPitchCountAndInnings() {
        val csv = StatsExporter.exportPitchingCsv(sampleSnapshot())
        assertTrue(csv.startsWith("\uFEFF背番号,選手名,登板,投球回,投球数"))
        assertTrue(csv.contains("1,佐藤 次郎,3,6.0,95"))
    }

    @Test
    fun exportShareText_containsTeamRecordAndTopBatter() {
        val text = StatsExporter.exportShareText(sampleSnapshot(), "今年度")
        assertTrue(text.contains("ベボマネ少年団 成績まとめ（今年度）"))
        assertTrue(text.contains("3勝 1敗 1分"))
        assertTrue(text.contains("山田 太郎"))
    }

    @Test
    fun export_anonymizesNamesAndAppendsCustomMetrics() {
        val custom = listOf(
            CustomStatsMetric(
                id = 1L,
                name = "四死球率",
                target = CustomMetricTarget.BATTER,
                formula = "(BB + HBP) / PA",
                format = CustomMetricFormat.PERCENT1
            )
        )
        val csv = StatsExporter.exportBattingCsv(sampleSnapshot(), anonymizeNames = true, customMetrics = custom)
        assertFalse(csv.contains("山田 太郎"))
        assertTrue(csv.contains("4,#4,5,15,12,5"))
        assertTrue(csv.contains("四死球率"))
        assertTrue(csv.contains("20.0%"))

        val text = StatsExporter.exportShareText(sampleSnapshot(), "今年度", anonymizeNames = true)
        assertFalse(text.contains("山田 太郎"))
        assertFalse(text.contains("ベボマネ少年団"))
        assertTrue(text.contains("自チーム 成績まとめ（今年度）"))
        assertTrue(text.contains("#4:"))
    }

    @Test
    fun exportBattingCsv_includesSacHitsAndSacFliesAndRoundTripsWithImporter() {
        val base = sampleSnapshot()
        val batter = base.batters.first().copy(sacHits = 2, sacFlies = 1, pa = 18)
        val snapshot = base.copy(
            batters = listOf(batter),
            teamBatting = batter.copy(playerId = -1L, playerName = "ベボマネ少年団")
        )
        val csv = StatsExporter.exportBattingCsv(snapshot)
        assertTrue(csv.contains(",犠打,犠飛"))

        val players = listOf(Player(10L, 1L, "山田 太郎", "やまだ", 4, "右投右打"))
        val parsed = CsvStatsImporter.parse(csv, CsvImportMode.BATTING, players)
        assertEquals(1, parsed.matchedCount)
        val line = parsed.batterRows.first().line
        assertEquals(2, line.sacHits)
        assertEquals(1, line.sacFlies)
    }

    @Test
    fun exportShareText_usesSameSnapshotBattersIndexForAnonymizedLabelAsBattingCsv() {
        val base = sampleSnapshot()
        // 打率は2人目(index 1)が高い状態にして、ランキング順ではなく snapshot.batters 基準の番号を使うことを検証
        val lowerNoNum = BatterStats(
            playerId = 20L,
            playerName = "無背番号 一郎",
            uniformNumber = Player.UNIFORM_NUMBER_NONE,
            games = 3,
            pa = 10,
            ab = 10,
            hits = 1,
            singles = 1
        )
        val higherNoNum = BatterStats(
            playerId = 21L,
            playerName = "無背番号 二郎",
            uniformNumber = Player.UNIFORM_NUMBER_NONE,
            games = 3,
            pa = 10,
            ab = 10,
            hits = 6,
            singles = 6
        )
        val snapshot = base.copy(batters = listOf(lowerNoNum, higherNoNum))

        val csv = StatsExporter.exportBattingCsv(snapshot, anonymizeNames = true)
        val shareText = StatsExporter.exportShareText(snapshot, "今年度", anonymizeNames = true)

        assertTrue(csv.contains(",選手1,3,10,10,1"))
        assertTrue(csv.contains(",選手2,3,10,10,6"))
        assertFalse(shareText.contains("無背番号"))
        assertTrue(shareText.contains("1. 選手2:"))
        assertTrue(shareText.contains("2. 選手1:"))
    }

    @Test
    fun csvEscape_neutralizesFormulaInjectionAfterLeadingWhitespace() {
        assertEquals("' =1+1", StatsExporter.csvEscape(" =1+1"))
        assertEquals("'　+SUM(A1:A2)", StatsExporter.csvEscape("　+SUM(A1:A2)"))
        assertEquals("\"'\n=cmd\"", StatsExporter.csvEscape("\n=cmd"))
        assertEquals("'=1+1", StatsExporter.csvEscape("=1+1"))
        assertEquals("' -1", StatsExporter.csvEscape(" -1"))
        assertEquals("'@cmd", StatsExporter.csvEscape("@cmd"))
        assertEquals("'\tfoo", StatsExporter.csvEscape("\tfoo"))
    }

    @Test
    fun exportPitchingCsv_usesAccurateBbHbpAndEraBasisHeaders() {
        val snapshot = sampleSnapshot()
        val snapEarned = snapshot.copy(
            teamPitching = snapshot.teamPitching.copy(baseInnings = 7, eraRunBasis = EraRunBasis.EARNED_RUNS)
        )
        val csvEarned = StatsExporter.exportPitchingCsv(snapEarned)
        val headerEarned = csvEarned.lines().first()
        assertTrue(headerEarned.contains("防御率(7回換算・自責)"))
        assertTrue(headerEarned.contains("与四死球率(7回換算)"))
        assertFalse(headerEarned.contains("BB/7"))

        val snapRuns = snapshot.copy(
            teamPitching = snapshot.teamPitching.copy(baseInnings = 5, eraRunBasis = EraRunBasis.RUNS_ALLOWED)
        )
        val csvRuns = StatsExporter.exportPitchingCsv(snapRuns)
        val headerRuns = csvRuns.lines().first()
        assertTrue(headerRuns.contains("防御率(5回換算・失点)"))
        assertTrue(headerRuns.contains("与四死球率(5回換算)"))
    }

    @Test
    fun exportShareText_respectsQualifiedBattersFilter() {
        val snapshot = sampleSnapshot()
        val bHighLowPa = BatterStats(playerId = 10L, playerName = "代打マン", uniformNumber = 20, pa = 1, ab = 1, hits = 1, singles = 1)
        val bQualified = BatterStats(playerId = 11L, playerName = "規定マン", uniformNumber = 5, pa = 10, ab = 10, hits = 4, singles = 4)
        val snap = snapshot.copy(batters = listOf(bHighLowPa, bQualified))

        val text = StatsExporter.exportShareText(
            snapshot = snap,
            periodLabel = "全期間",
            qualifiedBatters = listOf(bQualified)
        )
        assertTrue(text.contains("1. 規定マン:"))
        assertFalse(text.contains("代打マン"))
    }

    @Test
    fun exportTeamSummaryCsv_andDispatchAllExportKinds() {
        val snapshot = sampleSnapshot()
        val summaryCsv = StatsExporter.export(
            kind = StatsExportKind.TEAM_SUMMARY_CSV,
            snapshot = snapshot,
            periodLabel = "2026年度"
        )
        assertTrue(summaryCsv.startsWith("\uFEFF項目,値"))
        assertTrue(summaryCsv.contains("チーム名,ベボマネ少年団"))
        assertTrue(summaryCsv.contains("対象期間,2026年度"))
        assertTrue(summaryCsv.contains("試合数,5"))

        val anonymizedSummary = StatsExporter.exportTeamSummaryCsv(
            snapshot = snapshot.copy(myTeam = null),
            periodLabel = "全期間",
            anonymizeNames = true
        )
        assertTrue(anonymizedSummary.contains("チーム名,自チーム"))

        // export() ディスパッチ全4種が非空を返す
        for (kind in StatsExportKind.entries) {
            val out = StatsExporter.export(kind, snapshot, "今年度")
            assertTrue("kind=$kind should produce output", out.isNotBlank())
        }
    }

    @Test
    fun exportPitchingCsv_andShareTextEdgeCases() {
        val base = sampleSnapshot()
        val noNumPitcher = base.pitchers.first().copy(
            playerId = 99L,
            playerName = "無背番号投手",
            uniformNumber = Player.UNIFORM_NUMBER_NONE,
            pitchCount = 0
        )
        val snap = base.copy(
            myTeam = null,
            record = TeamRecordSummary(games = 2, wins = 0, losses = 2, draws = 0, runsScored = 1, runsAllowed = 5),
            teamPitching = noNumPitcher,
            pitchers = listOf(noNumPitcher),
            batters = listOf(BatterStats(playerId = 1L, playerName = "打席なし", uniformNumber = 10, pa = 0, ab = 0))
        )
        val pitcherCustom = listOf(
            CustomStatsMetric(
                id = 2L,
                name = "奪三振/回",
                target = CustomMetricTarget.PITCHER,
                formula = "SO / IP",
                format = CustomMetricFormat.DECIMAL2
            )
        )
        val pitCsv = StatsExporter.exportPitchingCsv(snap, anonymizeNames = true, customMetrics = pitcherCustom)
        assertFalse(pitCsv.contains("無背番号投手"))
        assertTrue(pitCsv.contains(",選手1,"))
        assertTrue(pitCsv.contains("奪三振/回"))

        val shareText = StatsExporter.exportShareText(snap, "春季", anonymizeNames = false)
        assertTrue(shareText.contains("自チーム 成績まとめ（春季）"))
        assertTrue(shareText.contains("得失点差 -4"))
        assertFalse(shareText.contains("総球数"))
        assertFalse(shareText.contains("■ 打率トップ"))
    }

    @Test
    fun statsFormatter_handlesBoundaryAndNonFiniteValues() {
        assertEquals(".000", StatsFormatter.rate3(0.0))
        assertEquals(".333", StatsFormatter.rate3(0.3333))
        assertEquals("1.000", StatsFormatter.rate3(1.0))
        assertEquals("1.250", StatsFormatter.rate3(1.25))
        assertEquals("-", StatsFormatter.rate3(null))
        assertEquals("-", StatsFormatter.rate3(Double.NaN))
        assertEquals("-", StatsFormatter.rate3(Double.POSITIVE_INFINITY))

        assertEquals("0.00", StatsFormatter.decimal2(0.0))
        assertEquals("-", StatsFormatter.decimal2(null))
        assertEquals("-", StatsFormatter.decimal2(Double.NEGATIVE_INFINITY))

        assertEquals("5.5", StatsFormatter.decimal1(5.54))
        assertEquals("-", StatsFormatter.decimal1(null))
        assertEquals("-", StatsFormatter.decimal1(Double.NaN))

        assertEquals("100.0%", StatsFormatter.percent1(1.0))
        assertEquals("0.0%", StatsFormatter.percent1(0.0))
        assertEquals("-", StatsFormatter.percent1(null))
        assertEquals("-", StatsFormatter.percent1(Double.POSITIVE_INFINITY))
    }

    @Test
    fun csvEscape_skipsUnicodeFormatCharsBeforeFormulaPrefix() {
        assertEquals("'\u200C=SUM(A1)", StatsExporter.csvEscape("\u200C=SUM(A1)"))
        assertEquals("'\u200D+1+1", StatsExporter.csvEscape("\u200D+1+1"))
        assertEquals("'\u2060@cmd", StatsExporter.csvEscape("\u2060@cmd"))
    }
}
