package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTrendCalculatorTest {

    private val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
    private val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
    private val batter1 = Player(10L, 1L, "山田 太郎", "やまだ", 10, "右投右打")
    private val pitcher1 = Player(11L, 1L, "佐藤 次郎", "さとう", 1, "右投右打")

    private val defaultFilter = StatsFilterConfig(
        period = StatsPeriodFilter.ALL,
        baseInnings = 5
    )

    private fun createBatterGame(
        id: Long,
        date: String,
        pa: Int,
        singles: Int = 0,
        doubles: Int = 0,
        walks: Int = 0
    ): Game = Game(
        id = id,
        date = date,
        homeTeamId = myTeam.id,
        visitorTeamId = oppTeam.id,
        location = "",
        memo = "",
        isFinished = true,
        manualStats = ManualGameStats(
            myTeamScore = 3,
            opponentScore = 2,
            batterLines = listOf(
                ManualBatterLine(
                    playerId = batter1.id,
                    gamesPlayed = 1,
                    pa = pa,
                    walks = walks,
                    singles = singles,
                    doubles = doubles
                )
            )
        )
    )

    private fun createPitcherGame(
        id: Long,
        date: String,
        outsRecorded: Int,
        hitsAllowed: Int,
        runsAllowed: Int,
        walks: Int = 0
    ): Game = Game(
        id = id,
        date = date,
        homeTeamId = myTeam.id,
        visitorTeamId = oppTeam.id,
        location = "",
        memo = "",
        isFinished = true,
        manualStats = ManualGameStats(
            myTeamScore = 4,
            opponentScore = runsAllowed,
            pitcherLines = listOf(
                ManualPitcherLine(
                    playerId = pitcher1.id,
                    gamesPitched = 1,
                    outsRecorded = outsRecorded,
                    hitsAllowed = hitsAllowed,
                    runsAllowed = runsAllowed,
                    walks = walks
                )
            )
        )
    )

    @Test
    fun calculate_batterTrendUp_detectsUpwardAvgAndOps() {
        // 序盤5試合: 各3打数0安打 (15打数0安打)
        // 直近5試合: 各3打数2安打 (15打数10安打 -> .667)
        // 通算: 30打数10安打 (.333), 直近5試合: .667 -> delta = +0.333 (UP)
        val games = listOf(
            createBatterGame(1L, "2026-04-01", pa = 3, singles = 0),
            createBatterGame(2L, "2026-04-02", pa = 3, singles = 0),
            createBatterGame(3L, "2026-04-03", pa = 3, singles = 0),
            createBatterGame(4L, "2026-04-04", pa = 3, singles = 0),
            createBatterGame(5L, "2026-04-05", pa = 3, singles = 0),
            createBatterGame(6L, "2026-04-06", pa = 3, singles = 2),
            createBatterGame(7L, "2026-04-07", pa = 3, singles = 2),
            createBatterGame(8L, "2026-04-08", pa = 3, singles = 2),
            createBatterGame(9L, "2026-04-09", pa = 3, singles = 2),
            createBatterGame(10L, "2026-04-10", pa = 3, singles = 2)
        )

        val snapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = games,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 5
        )

        val summary = snapshot.batterTrends[batter1.id]
        assertNotNull(summary)
        val avgTrend = summary?.avgTrend
        assertNotNull(avgTrend)
        assertEquals(TrendDirection.UP, avgTrend?.direction)
        assertEquals(".333", avgTrend?.baselineDisplay)
        assertEquals(".667", avgTrend?.recentDisplay)
        assertEquals(TrendDirection.UP, summary?.opsTrend?.direction)
        assertEquals(TrendDirection.UP, summary?.obpTrend?.direction)
        assertEquals(TrendDirection.UP, summary?.primaryTrend?.direction)
    }

    @Test
    fun calculate_batterTrendDown_detectsDownwardAvg() {
        // 序盤5試合: 各3打数2安打 (15打数10安打)
        // 直近5試合: 各3打数0安打 (15打数0安打 -> .000)
        // 通算: 30打数10安打 (.333), 直近5試合: .000 -> delta = -0.333 (DOWN)
        val games = listOf(
            createBatterGame(1L, "2026-04-01", pa = 3, singles = 2),
            createBatterGame(2L, "2026-04-02", pa = 3, singles = 2),
            createBatterGame(3L, "2026-04-03", pa = 3, singles = 2),
            createBatterGame(4L, "2026-04-04", pa = 3, singles = 2),
            createBatterGame(5L, "2026-04-05", pa = 3, singles = 2),
            createBatterGame(6L, "2026-04-06", pa = 3, singles = 0),
            createBatterGame(7L, "2026-04-07", pa = 3, singles = 0),
            createBatterGame(8L, "2026-04-08", pa = 3, singles = 0),
            createBatterGame(9L, "2026-04-09", pa = 3, singles = 0),
            createBatterGame(10L, "2026-04-10", pa = 3, singles = 0)
        )

        val snapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = games,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 5
        )

        val summary = snapshot.batterTrends[batter1.id]
        assertNotNull(summary)
        assertEquals(TrendDirection.DOWN, summary?.avgTrend?.direction)
        assertEquals(TrendDirection.DOWN, summary?.primaryTrend?.direction)
    }

    @Test
    fun calculate_batterTrendFlat_staysFlatWithinThreshold() {
        // 全6試合で毎回3打数1安打 (.333) -> delta = 0.0 (FLAT)
        val games = (1L..6L).map { id ->
            createBatterGame(id, "2026-04-0$id", pa = 3, singles = 1)
        }

        val snapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = games,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )

        val summary = snapshot.batterTrends[batter1.id]
        assertNotNull(summary)
        assertEquals(TrendDirection.FLAT, summary?.avgTrend?.direction)
        assertEquals(TrendDirection.FLAT, summary?.opsTrend?.direction)
        assertEquals(TrendDirection.FLAT, summary?.obpTrend?.direction)
        assertEquals(TrendDirection.FLAT, summary?.primaryTrend?.direction)
    }

    @Test
    fun calculate_batterInsufficientSample_isExcluded() {
        // ケース1: ベースライン打数 < 5 (計4打数)
        val lowBaselineGames = listOf(
            createBatterGame(1L, "2026-04-01", pa = 2, singles = 1),
            createBatterGame(2L, "2026-04-02", pa = 2, singles = 2)
        )
        val lowBaselineSnapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = lowBaselineGames,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )
        assertNull(lowBaselineSnapshot.batterTrends[batter1.id])

        // ケース2: ベースライン打数 >= 5 だが 直近3試合の打数 < 3 (直近3試合は計2打数)
        val lowRecentGames = listOf(
            createBatterGame(1L, "2026-04-01", pa = 5, singles = 2),
            createBatterGame(2L, "2026-04-02", pa = 1, singles = 1),
            createBatterGame(3L, "2026-04-03", pa = 1, singles = 1),
            createBatterGame(4L, "2026-04-04", pa = 1, walks = 1) // ab = 0
        )
        val lowRecentSnapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = lowRecentGames,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )
        assertNull(lowRecentSnapshot.batterTrends[batter1.id])
    }

    @Test
    fun calculate_pitcherTrendUp_whenEraAndWhipImprove() {
        // 序盤3試合: 各3回(9アウト) 6失点 6安打 (通算9回 18失点)
        // 直近3試合: 各3回(9アウト) 0失点 1安打 (直近9回 0失点 -> 5回換算ERA 0.00)
        // 通算18回 18失点 -> ERA 5.00, 直近ERA 0.00 -> delta = -5.00 (UP)
        val games = listOf(
            createPitcherGame(1L, "2026-04-01", outsRecorded = 9, hitsAllowed = 6, runsAllowed = 6),
            createPitcherGame(2L, "2026-04-02", outsRecorded = 9, hitsAllowed = 6, runsAllowed = 6),
            createPitcherGame(3L, "2026-04-03", outsRecorded = 9, hitsAllowed = 6, runsAllowed = 6),
            createPitcherGame(4L, "2026-04-04", outsRecorded = 9, hitsAllowed = 1, runsAllowed = 0),
            createPitcherGame(5L, "2026-04-05", outsRecorded = 9, hitsAllowed = 1, runsAllowed = 0),
            createPitcherGame(6L, "2026-04-06", outsRecorded = 9, hitsAllowed = 1, runsAllowed = 0)
        )

        val snapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = games,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )

        val summary = snapshot.pitcherTrends[pitcher1.id]
        assertNotNull(summary)
        assertEquals(TrendDirection.UP, summary?.eraTrend?.direction)
        assertEquals("5.00", summary?.eraTrend?.baselineDisplay)
        assertEquals("0.00", summary?.eraTrend?.recentDisplay)
        assertEquals(TrendDirection.UP, summary?.whipTrend?.direction)
        assertEquals(TrendDirection.UP, summary?.primaryTrend?.direction)
    }

    @Test
    fun calculate_pitcherTrendDown_whenEraAndWhipWorsen() {
        // 序盤3試合: 各3回 0失点 1安打
        // 直近3試合: 各3回 6失点 6安打 -> 直近ERA 10.00, 通算ERA 5.00 -> delta = +5.00 (DOWN)
        val games = listOf(
            createPitcherGame(1L, "2026-04-01", outsRecorded = 9, hitsAllowed = 1, runsAllowed = 0),
            createPitcherGame(2L, "2026-04-02", outsRecorded = 9, hitsAllowed = 1, runsAllowed = 0),
            createPitcherGame(3L, "2026-04-03", outsRecorded = 9, hitsAllowed = 1, runsAllowed = 0),
            createPitcherGame(4L, "2026-04-04", outsRecorded = 9, hitsAllowed = 6, runsAllowed = 6),
            createPitcherGame(5L, "2026-04-05", outsRecorded = 9, hitsAllowed = 6, runsAllowed = 6),
            createPitcherGame(6L, "2026-04-06", outsRecorded = 9, hitsAllowed = 6, runsAllowed = 6)
        )

        val snapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = games,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )

        val summary = snapshot.pitcherTrends[pitcher1.id]
        assertNotNull(summary)
        assertEquals(TrendDirection.DOWN, summary?.eraTrend?.direction)
        assertEquals(TrendDirection.DOWN, summary?.whipTrend?.direction)
        assertEquals(TrendDirection.DOWN, summary?.primaryTrend?.direction)
    }

    @Test
    fun calculate_pitcherInsufficientSample_isExcluded() {
        // ケース1: ベースラインアウト数 < 9 (計6アウト)
        val lowBaselineGames = listOf(
            createPitcherGame(1L, "2026-04-01", outsRecorded = 3, hitsAllowed = 1, runsAllowed = 0),
            createPitcherGame(2L, "2026-04-02", outsRecorded = 3, hitsAllowed = 1, runsAllowed = 0)
        )
        val lowBaselineSnapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = lowBaselineGames,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )
        assertNull(lowBaselineSnapshot.pitcherTrends[pitcher1.id])

        // ケース2: ベースラインアウト数 >= 9 だが 直近3試合のアウト数 < 3 (直近計2アウト)
        val lowRecentGames = listOf(
            createPitcherGame(1L, "2026-04-01", outsRecorded = 9, hitsAllowed = 2, runsAllowed = 1),
            createPitcherGame(2L, "2026-04-02", outsRecorded = 1, hitsAllowed = 0, runsAllowed = 0),
            createPitcherGame(3L, "2026-04-03", outsRecorded = 1, hitsAllowed = 0, runsAllowed = 0),
            createPitcherGame(4L, "2026-04-04", outsRecorded = 0, hitsAllowed = 0, runsAllowed = 0)
        )
        val lowRecentSnapshot = StatsTrendCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = lowRecentGames,
            pitchRecords = emptyList(),
            filter = defaultFilter,
            recentWindowGames = 3
        )
        assertNull(lowRecentSnapshot.pitcherTrends[pitcher1.id])
    }

    @Test
    fun resolvePositiveCondition_hasNoNegativeStatesAndClassifiesCorrectly() {
        // ポジティブ限定（普通・好調・絶好調のみ）であることを保証
        assertEquals(
            listOf(
                PositiveConditionState.NORMAL,
                PositiveConditionState.GOOD,
                PositiveConditionState.RED_HOT
            ),
            PositiveConditionState.entries
        )
        assertTrue(PositiveConditionState.entries.none { it.label.contains("不調") })
        assertFalse(PositiveConditionState.NORMAL.emoji.isNotEmpty())

        // 1. 下降トレンドでも NORMAL を返す（ネガティブ状態を出さない）
        val downAvg = MetricTrend("打率", TrendDirection.DOWN, 0.350, 0.150, -0.200, ".350", ".150", 5, 15)
        val downBatter = BatterTrendSummary(10L, 5, downAvg, null, null, downAvg)
        val downEra = MetricTrend("防御率", TrendDirection.DOWN, 2.00, 6.00, 4.00, "2.00", "6.00", 5, 15)
        val downPitcher = PitcherTrendSummary(11L, 5, downEra, null, downEra)
        assertEquals(
            PositiveConditionState.NORMAL,
            StatsTrendCalculator.resolvePositiveCondition(downBatter, downPitcher)
        )
        assertEquals(
            PositiveConditionState.NORMAL,
            StatsTrendCalculator.resolvePositiveCondition(null, null)
        )

        // 2. 好調: 打率UP (delta = +0.050, recent = 0.300 < 0.400) -> GOOD
        val goodAvg = MetricTrend("打率", TrendDirection.UP, 0.250, 0.300, 0.050, ".250", ".300", 5, 15)
        val goodBatter = BatterTrendSummary(10L, 5, goodAvg, null, null, goodAvg)
        assertEquals(
            PositiveConditionState.GOOD,
            StatsTrendCalculator.resolvePositiveCondition(goodBatter, null)
        )

        // 3. 好調: 防御率UP (baseline 4.00 -> recent 2.50, 改善1.50 < 2.00) -> GOOD
        val goodEra = MetricTrend("防御率", TrendDirection.UP, 4.00, 2.50, -1.50, "4.00", "2.50", 5, 15)
        val goodPitcher = PitcherTrendSummary(11L, 5, goodEra, null, goodEra)
        assertEquals(
            PositiveConditionState.GOOD,
            StatsTrendCalculator.resolvePositiveCondition(null, goodPitcher)
        )

        // 4. 絶好調: 打率 delta >= 0.080
        val hotAvgDelta = MetricTrend("打率", TrendDirection.UP, 0.220, 0.300, 0.080, ".220", ".300", 5, 15)
        assertEquals(
            PositiveConditionState.RED_HOT,
            StatsTrendCalculator.resolvePositiveCondition(
                BatterTrendSummary(10L, 5, hotAvgDelta, null, null, hotAvgDelta),
                null
            )
        )

        // 5. 絶好調: OPS delta >= 0.180
        val flatAvg = MetricTrend("打率", TrendDirection.FLAT, 0.280, 0.300, 0.020, ".280", ".300", 5, 15)
        val hotOps = MetricTrend("OPS", TrendDirection.UP, 0.700, 0.880, 0.180, ".700", ".880", 5, 15)
        assertEquals(
            PositiveConditionState.RED_HOT,
            StatsTrendCalculator.resolvePositiveCondition(
                BatterTrendSummary(10L, 5, flatAvg, hotOps, null, hotOps),
                null
            )
        )

        // 6. 絶好調: 打率 UP かつ 直近打率 >= 0.400
        val hotRecentAvg = MetricTrend("打率", TrendDirection.UP, 0.350, 0.400, 0.050, ".350", ".400", 5, 15)
        assertEquals(
            PositiveConditionState.RED_HOT,
            StatsTrendCalculator.resolvePositiveCondition(
                BatterTrendSummary(10L, 5, hotRecentAvg, null, null, hotRecentAvg),
                null
            )
        )

        // 7. 絶好調: 防御率 (baseline - recent) >= 2.00
        val hotEra = MetricTrend("防御率", TrendDirection.UP, 4.50, 2.50, -2.00, "4.50", "2.50", 5, 15)
        assertEquals(
            PositiveConditionState.RED_HOT,
            StatsTrendCalculator.resolvePositiveCondition(
                null,
                PitcherTrendSummary(11L, 5, hotEra, null, hotEra)
            )
        )
    }
}
