package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.data.BatterStats
import com.example.baseballscoresheet.data.CustomMetricFormat
import com.example.baseballscoresheet.data.CustomMetricTarget
import com.example.baseballscoresheet.data.CustomStatsMetric
import com.example.baseballscoresheet.data.EraRunBasis
import com.example.baseballscoresheet.data.PitcherStats
import com.example.baseballscoresheet.data.TeamRecordSummary
import com.example.baseballscoresheet.data.TeamStatsSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsImageExporterTest {

    @Test
    fun buildTeamPitchingSummaryRows_switchesLabelAndValueByEraRunBasis() {
        val runsAllowedPit = PitcherStats(
            playerId = 0L,
            playerName = "チーム合計",
            uniformNumber = -1,
            games = 3,
            outsRecorded = 15, // 5.0回
            hitsAllowed = 8,
            runsAllowed = 5,
            earnedRuns = 2,
            strikeouts = 6,
            walks = 2,
            hbp = 1,
            baseInnings = 5,
            eraRunBasis = EraRunBasis.RUNS_ALLOWED
        )
        val rowsRa = StatsImageExporter.buildTeamPitchingSummaryRows(runsAllowedPit)
        assertEquals(3, rowsRa.size)
        assertEquals("防御率 / WHIP", rowsRa[0].first)
        assertEquals("5.00 / 2.00", rowsRa[0].second)
        assertEquals("投球回 / 奪三振 / K/BB", rowsRa[1].first)
        assertEquals("5.0 / 6 / 3.00", rowsRa[1].second)
        assertEquals("被安打 / 失点 / 与四死球", rowsRa[2].first)
        assertEquals("8 / 5 / 3", rowsRa[2].second)

        val earnedRunsPit = runsAllowedPit.copy(eraRunBasis = EraRunBasis.EARNED_RUNS)
        val rowsEr = StatsImageExporter.buildTeamPitchingSummaryRows(earnedRunsPit)
        assertEquals("2.00 / 2.00", rowsEr[0].second)
        assertEquals("被安打 / 自責点 / 与四死球", rowsEr[2].first)
        assertEquals("8 / 自責 2（失点 5） / 3", rowsEr[2].second)
    }

    @Test
    fun buildPitchingTableData_respectsEraBasisCustomMetricsAndAnonymization() {
        val pitcher1 = PitcherStats(
            playerId = 1L,
            playerName = "山田 太郎",
            uniformNumber = 18,
            games = 2,
            outsRecorded = 9, // 3.0回
            pitchCount = 45,
            hitsAllowed = 2,
            runsAllowed = 3,
            earnedRuns = 1,
            strikeouts = 4,
            walks = 1,
            hbp = 0,
            baseInnings = 5,
            eraRunBasis = EraRunBasis.EARNED_RUNS
        )
        val pitcherNoNum = PitcherStats(
            playerId = 2L,
            playerName = "鈴木 次郎",
            uniformNumber = -1,
            games = 1,
            outsRecorded = 3,
            pitchCount = 15,
            hitsAllowed = 0,
            runsAllowed = 0,
            earnedRuns = 0,
            strikeouts = 2,
            walks = 0,
            hbp = 0,
            baseInnings = 5,
            eraRunBasis = EraRunBasis.EARNED_RUNS
        )
        val snapshot = TeamStatsSnapshot(
            myTeam = null,
            filteredGameCount = 2,
            record = TeamRecordSummary(),
            teamBatting = BatterStats(playerId = 0L, playerName = "チーム合計", uniformNumber = -1),
            teamPitching = pitcher1,
            batters = emptyList(),
            pitchers = listOf(pitcher1, pitcherNoNum)
        )
        val customMetrics = listOf(
            CustomStatsMetric(
                id = 1L,
                name = "打者指標は無視される",
                target = CustomMetricTarget.BATTER,
                formula = "H",
                format = CustomMetricFormat.INTEGER
            ),
            CustomStatsMetric(
                id = 2L,
                name = "奪三振率カスタム長い名前",
                target = CustomMetricTarget.PITCHER,
                formula = "SO",
                format = CustomMetricFormat.INTEGER
            )
        )

        val (headersEarned, rowsEarned) = StatsImageExporter.buildPitchingTableData(
            snapshot = snapshot,
            anonymizeNames = false,
            customMetrics = customMetrics
        )
        assertEquals("自責", headersEarned[7])
        assertEquals("奪三振率カス", headersEarned.last())
        assertEquals(12, headersEarned.size)
        assertEquals("#18 山田 太郎", rowsEarned[0][0])
        assertEquals("1", rowsEarned[0][7]) // earnedRuns
        assertEquals("4", rowsEarned[0][11]) // custom SO
        assertEquals("鈴木 次郎", rowsEarned[1][0]) // uniformNumber < 0 なので # なし

        // 匿名化 & 失点ベース
        val raSnapshot = snapshot.copy(
            teamPitching = pitcher1.copy(eraRunBasis = EraRunBasis.RUNS_ALLOWED)
        )
        val (headersRa, rowsRa) = StatsImageExporter.buildPitchingTableData(
            snapshot = raSnapshot,
            anonymizeNames = true,
            customMetrics = emptyList()
        )
        assertEquals("失点", headersRa[7])
        assertFalse(rowsRa[0][0].contains("山田"))
        assertEquals("3", rowsRa[0][7]) // runsAllowed
    }

    @Test
    fun computeSafeBitmapScale_enforcesDimPixelAndFloorBounds() {
        assertEquals(1f, StatsImageExporter.computeSafeBitmapScale(0, 500), 1e-6f)
        assertEquals(1f, StatsImageExporter.computeSafeBitmapScale(500, -1), 1e-6f)
        assertEquals(1f, StatsImageExporter.computeSafeBitmapScale(1200, 1600), 1e-6f)

        // 幅超過のみ
        assertEquals(0.5f, StatsImageExporter.computeSafeBitmapScale(16384, 200), 1e-4f)

        // 総ピクセル数超過 (4000 * 4000 = 16,000,000 -> sqrt(8M / 16M) = sqrt(0.5))
        val pixelScale = StatsImageExporter.computeSafeBitmapScale(4000, 4000)
        assertEquals(kotlin.math.sqrt(0.5).toFloat(), pixelScale, 1e-4f)

        // 極端なサイズでも 0.01f 下限
        val floorScale = StatsImageExporter.computeSafeBitmapScale(1_000_000, 1_000_000)
        assertEquals(0.01f, floorScale, 1e-6f)
        assertTrue(floorScale >= 0.01f)
    }
}
