package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class StatsCalculatorTest {

    private val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
    private val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)
    private val batter1 = Player(10L, 1L, "山田 太郎", "やまだ", 10, "右投右打")
    private val pitcher1 = Player(11L, 1L, "佐藤 次郎", "さとう", 1, "右投右打")

    @Test
    fun manualBatterLine_computesAtBatsFromPaWalksHbp() {
        val line = ManualBatterLine(
            playerId = 10L,
            pa = 5,
            walks = 1,
            hbp = 1,
            singles = 1,
            doubles = 1
        )
        assertEquals(3, line.ab)
        assertEquals(2, line.hits)
        assertEquals(3, line.totalBases)
    }

    @Test
    fun calculate_manualGamePitching_matchesFiveInningFormulas() {
        // 画像1の検算に近いケース: 投球回 52.2 (158アウト), 失点 78, 奪三振 100, 被安打 33, 与四球 48, 与死球 10
        val game = Game(
            id = 100L,
            date = "2026-05-10",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 5,
                opponentScore = 3,
                pitcherLines = listOf(
                    ManualPitcherLine(
                        playerId = pitcher1.id,
                        gamesPitched = 31,
                        outsRecorded = 158,
                        pitchCount = 790,
                        hitsAllowed = 33,
                        runsAllowed = 78,
                        strikeouts = 100,
                        walks = 48,
                        hbp = 10
                    )
                )
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, baseInnings = 5)
        )

        assertEquals(1, snap.record.wins)
        assertEquals(0, snap.record.losses)
        assertEquals(1, snap.pitchers.size)

        val p = snap.pitchers.first()
        assertEquals("52.2", p.inningsDisplay)
        assertEquals(790, p.pitchCount)
        assertEquals(7.41, p.era!!, 0.02)
        assertEquals(9.49, p.kPerBase!!, 0.02)
        assertEquals(4.56, p.bbPerBase!!, 0.02)
        assertEquals(5.5, p.bbHbpPerBase!!, 0.05)
        assertEquals(0.169, p.kMinusBbPct!!, 0.002)
        assertEquals(2.72, p.opw!!, 0.02)
        assertEquals(0.633, p.kOutRate!!, 0.002)
        assertEquals(15.0, p.pitchesPerInning!!, 0.05)
    }

    @Test
    fun calculate_pitchRecords_computesAdvancedBattingAndPitchingMetrics() {
        val game = Game(
            id = 200L,
            date = "2026-05-15",
            homeTeamId = myTeam.id, // 後攻 (isTop = false が自チーム攻撃)
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )

        val records = listOf(
            // 表（相手攻撃・自チーム投手 pitcher1）: 1球目ストライク、2球目ボール、3球目空振り三振
            PitchRecord(
                id = 1L, gameId = 200L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 200L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2,
                pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 3L, gameId = 200L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            // 裏（自チーム攻撃・打者 batter1）: 得点圏(2塁走者あり)で初球二塁打・1打点・1得点
            PitchRecord(
                id = 4L, gameId = 200L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                fielderInvolved = 7, battedBallType = "ライナー", rbi = 1, runsScored = 1,
                runnerStatusBefore = "010", runnerStatusAfter = "010",
                runnerMovements = listOf(
                    RunnerMovement(playerId = batter1.id, fromBase = 0, toBase = 2)
                )
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(1, snap.record.wins)
        assertEquals(1, snap.record.runsScored)
        assertEquals(0, snap.record.runsAllowed)

        val b = snap.batters.first()
        assertEquals(1, b.pa)
        assertEquals(1, b.ab)
        assertEquals(1, b.doubles)
        assertEquals(1.0, b.rispAvg!!, 0.001)
        assertEquals(1.0, b.firstPitchAvg!!, 0.001)
        assertEquals(1.0, b.pitchesPerPa!!, 0.001)
        assertEquals(1.0, b.lineDriveRate!!, 0.001)
        assertEquals(1, b.leftDirection)

        val p = snap.pitchers.first()
        assertEquals(1, p.outsRecorded)
        assertEquals(3, p.pitchCount)
        assertEquals(1, p.strikeouts)
        assertEquals(2.0 / 3.0, p.strikeRate!!, 0.001)
        assertEquals(1.0, p.firstPitchStrikeRate!!, 0.001)
    }

    @Test
    fun calculate_periodFilter_filtersGamesByMonthAndCustomRange() {
        val gApr = Game(
            id = 1L, date = "2026-04-20", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 4, opponentScore = 2)
        )
        val gMay = Game(
            id = 2L, date = "2026-05-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 1, opponentScore = 5)
        )
        val ref = Calendar.getInstance().apply { set(2026, Calendar.MAY, 20) }

        val thisMonth = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gApr, gMay),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.THIS_MONTH),
            referenceDate = ref
        )
        assertEquals(1, thisMonth.filteredGameCount)
        assertEquals(0, thisMonth.record.wins)
        assertEquals(1, thisMonth.record.losses)

        val lastMonth = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gApr, gMay),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.LAST_MONTH),
            referenceDate = ref
        )
        assertEquals(1, lastMonth.filteredGameCount)
        assertEquals(1, lastMonth.record.wins)

        val custom = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gApr, gMay),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(
                period = StatsPeriodFilter.CUSTOM,
                customStartDate = "2026-04-01",
                customEndDate = "2026-04-30"
            ),
            referenceDate = ref
        )
        assertEquals(1, custom.filteredGameCount)
        assertNotNull(custom.myTeam)
        assertNull(custom.teamBatting.avg)
    }

    @Test
    fun calculate_fiscalYearFilterAndMonthlyScores() {
        val gPrevFy = Game(
            id = 1L, date = "2026-03-25", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 2, opponentScore = 1)
        )
        val gApr = Game(
            id = 2L, date = "2026-04-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 6, opponentScore = 3)
        )
        val gFebNext = Game(
            id = 3L, date = "2027-02-15", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 4, opponentScore = 5)
        )
        // 基準日が 2027年2月20日 → 2026年度 (2026-04-01 〜 2027-03-31)
        val ref = Calendar.getInstance().apply { set(2027, Calendar.FEBRUARY, 20) }

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gPrevFy, gApr, gFebNext),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.THIS_FISCAL_YEAR),
            referenceDate = ref
        )
        assertEquals(2, snap.filteredGameCount)
        assertEquals(2, snap.monthlyScores.size)
        assertEquals("2026-04", snap.monthlyScores[0].yearMonth)
        assertEquals(6, snap.monthlyScores[0].runsScored)
        assertEquals("2027-02", snap.monthlyScores[1].yearMonth)
        assertEquals(5, snap.monthlyScores[1].runsAllowed)
    }

    @Test
    fun tournamentFilter_narrowsGamesToMatchingTournament() {
        val gSpring = Game(
            id = 10L, date = "2026-04-12", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", tournamentName = "春季大会", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 7, opponentScore = 2)
        )
        val gPractice = Game(
            id = 11L, date = "2026-04-19", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", tournamentName = "練習試合", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 1, opponentScore = 5)
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gSpring, gPractice),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(
                period = StatsPeriodFilter.ALL,
                tournamentName = "春季大会"
            )
        )

        assertEquals(1, snap.filteredGameCount)
        assertEquals(1, snap.record.wins)
        assertEquals(0, snap.record.losses)
        assertEquals(7, snap.record.runsScored)
    }

    @Test
    fun team_isSelectableOpponent_excludesMyTeamHiddenAndCsvImport() {
        val normalOpp = Team(id = 2L, name = "東小ベアーズ", abbreviation = "東小", isMyTeam = false)
        val hiddenOpp = Team(id = 3L, name = "手動相手", abbreviation = "手動", isMyTeam = false, isHiddenFromPicker = true)
        val legacyCsv = Team(id = 4L, name = "CSV取り込み", abbreviation = "CSV", isMyTeam = false)

        assertEquals(false, myTeam.isSelectableOpponent)
        assertEquals(true, normalOpp.isSelectableOpponent)
        assertEquals(false, hiddenOpp.isSelectableOpponent)
        assertEquals(false, legacyCsv.isSelectableOpponent)
    }

    @Test
    fun divisionFilter_splitsStatsByTeamDivisionAndAggregatesAllWhenNull() {
        val gDivA = Game(
            id = 20L, date = "2026-05-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true, divisionId = 100L,
            manualStats = ManualGameStats(
                myTeamScore = 8,
                opponentScore = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 3, singles = 2))
            )
        )
        val gDivB = Game(
            id = 21L, date = "2026-05-02", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true, divisionId = 200L,
            manualStats = ManualGameStats(
                myTeamScore = 2,
                opponentScore = 5,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 2, singles = 1))
            )
        )

        val snapAll = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gDivA, gDivB),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, divisionId = null)
        )
        assertEquals(2, snapAll.filteredGameCount)
        assertEquals(1, snapAll.record.wins)
        assertEquals(1, snapAll.record.losses)
        assertEquals(3, snapAll.batters.first().hits)

        val snapA = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gDivA, gDivB),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, divisionId = 100L)
        )
        assertEquals(1, snapA.filteredGameCount)
        assertEquals(1, snapA.record.wins)
        assertEquals(0, snapA.record.losses)
        assertEquals(2, snapA.batters.first().hits)

        val snapB = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gDivA, gDivB),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, divisionId = 200L)
        )
        assertEquals(1, snapB.filteredGameCount)
        assertEquals(0, snapB.record.wins)
        assertEquals(1, snapB.record.losses)
        assertEquals(1, snapB.batters.first().hits)
    }

    @Test
    fun opponentRecords_aggregatesWinsLossesRunsPerOpponentAndSortsByGames() {
        val oppB = Team(id = 3L, name = "西小タイガース", abbreviation = "西小", isMyTeam = false)
        val g1 = Game(
            id = 30L, date = "2026-05-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 5, opponentScore = 2)
        )
        val g2 = Game(
            id = 31L, date = "2026-05-17", homeTeamId = oppTeam.id, visitorTeamId = myTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 3, opponentScore = 3)
        )
        val g3 = Game(
            id = 32L, date = "2026-05-24", homeTeamId = myTeam.id, visitorTeamId = oppB.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 1, opponentScore = 4)
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam, oppB),
            players = listOf(batter1),
            games = listOf(g1, g2, g3),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(2, snap.opponentRecords.size)
        val first = snap.opponentRecords[0]
        assertEquals(oppTeam.name, first.opponentName)
        assertEquals(2, first.games)
        assertEquals(1, first.wins)
        assertEquals(0, first.losses)
        assertEquals(1, first.draws)
        assertEquals(8, first.runsScored)
        assertEquals(5, first.runsAllowed)
        assertEquals(2, first.matchResults.size)

        val second = snap.opponentRecords[1]
        assertEquals(oppB.name, second.opponentName)
        assertEquals(1, second.games)
        assertEquals(0, second.wins)
        assertEquals(1, second.losses)
        assertEquals(-3, second.runDiff)
    }

    @Test
    fun calculate_excludesUnfinishedScoreGames_butIncludesFinishedAndManualGames() {
        val unfinishedGame = Game(
            id = 40L, date = "2026-06-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = false
        )
        val finishedGame = Game(
            id = 41L, date = "2026-06-02", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val manualGame = Game(
            id = 42L, date = "2026-06-03", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = false,
            manualStats = ManualGameStats(myTeamScore = 3, opponentScore = 1)
        )
        val records = listOf(
            PitchRecord(
                id = 100L, gameId = 40L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                rbi = 1, runsScored = 1, runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 101L, gameId = 41L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                rbi = 2, runsScored = 2, runnerStatusBefore = "000", runnerStatusAfter = "010"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(unfinishedGame, finishedGame, manualGame),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(2, snap.filteredGameCount)
        assertEquals(2, snap.record.wins)
        assertEquals(5, snap.record.runsScored)
        assertEquals(1, snap.batters.size)
        assertEquals(1, snap.batters.first().hits)
        assertEquals(1, snap.batters.first().doubles)
    }

    @Test
    fun recentGamesLimit_selectsLatestNGamesByDateAndIdDesc() {
        val gOld = Game(
            id = 10L, date = "2026-05-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 1, opponentScore = 0, gameCountOverride = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 3, singles = 1))
            )
        )
        val gSameDayEarly = Game(
            id = 11L, date = "2026-05-05", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 2, opponentScore = 0, gameCountOverride = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 3, singles = 2))
            )
        )
        val gSameDayLate = Game(
            id = 12L, date = "2026-05-05", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 4, opponentScore = 1, gameCountOverride = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 4, singles = 3))
            )
        )
        val gLatest = Game(
            id = 13L, date = "2026-05-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 6, opponentScore = 2, gameCountOverride = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 4, doubles = 1))
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gOld, gSameDayEarly, gSameDayLate, gLatest),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, recentGamesLimit = 2)
        )

        // 直近2試合は gLatest (id=13, 2026-05-10) と同日 id 降順の gSameDayLate (id=12, 2026-05-05)
        assertEquals(2, snap.filteredGameCount)
        assertEquals(10, snap.record.runsScored)
        assertEquals(3, snap.record.runsAllowed)
        assertEquals(listOf(13L, 12L), snap.record.recentGames.map { it.gameId })
        assertEquals(1, snap.batters.size)
        assertEquals(8, snap.batters.first().pa)
        assertEquals(4, snap.batters.first().hits)
    }

    @Test
    fun recentGamesLimit_excludesBulkImportWithGameCountOverrideGreaterThanOne() {
        val gBulkCsv = Game(
            id = 30L, date = "2026-05-20", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "CSVまとめ", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 25, opponentScore = 10, gameCountOverride = 5,
                sourceLabel = "csv_import",
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 15, singles = 6))
            )
        )
        val gManualSingle = Game(
            id = 21L, date = "2026-05-15", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 5, opponentScore = 2, gameCountOverride = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 3, singles = 1))
            )
        )
        val gScoreSheet = Game(
            id = 20L, date = "2026-05-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val scoreRecords = listOf(
            PitchRecord(
                id = 201L, gameId = 20L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                rbi = 1, runsScored = 1, runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )

        val limited = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gBulkCsv, gManualSingle, gScoreSheet),
            pitchRecords = scoreRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, recentGamesLimit = 2)
        )

        // まとめCSV(id=30, gameCountOverride=5)は除外され、1試合単位の2試合のみが集計される
        assertEquals(2, limited.filteredGameCount)
        assertEquals(6, limited.record.runsScored)
        assertEquals(4, limited.batters.first().pa)
        assertEquals(2, limited.batters.first().hits)

        // recentGamesLimit = null のときはまとめCSVも含まれる
        val unlimited = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gBulkCsv, gManualSingle, gScoreSheet),
            pitchRecords = scoreRecords,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL, recentGamesLimit = null)
        )
        assertEquals(7, unlimited.filteredGameCount)
        assertEquals(19, unlimited.batters.first().pa)
    }

    @Test
    fun calculate_pickoffEvent_doesNotAddPaOrResetAtBatTracking() {
        val runner1 = Player(12L, 1L, "鈴木 一郎", "すずき", 12, "右投左打")
        val game = Game(
            id = 301L,
            date = "2026-06-10",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 301L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 2L, gameId = 301L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 3L, gameId = 301L, inning = 1, isTop = false,
                batterId = runner1.id, pitcherId = 98L, pitchNumberInAtBat = 2,
                pitchResult = "牽制", playResultType = "その他",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 4L, gameId = 301L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "100", runnerStatusAfter = "110",
                runnerMovements = listOf(
                    RunnerMovement(playerId = batter1.id, fromBase = 0, toBase = 1),
                    RunnerMovement(playerId = runner1.id, fromBase = 1, toBase = 2)
                )
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, runner1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val runnerStats = snap.batters.find { it.playerId == runner1.id }
        assertEquals(0, runnerStats?.pa ?: 0)
        assertEquals(0, runnerStats?.ab ?: 0)

        val batterStats = snap.batters.first { it.playerId == batter1.id }
        assertEquals(1, batterStats.pa)
        assertEquals(1, batterStats.ab)
        assertEquals(3, batterStats.trackedPitchesSeen)
        assertEquals(1, batterStats.twoStrikeAb)
        assertEquals(1, batterStats.twoStrikeHits)
    }

    @Test
    fun calculate_intentionalWalk_countsAsWalkForBatterAndPitcher() {
        val game = Game(
            id = 302L,
            date = "2026-06-11",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 302L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "四死球", playResultDetail = "敬遠",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 2L, gameId = 302L, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "四死球", playResultDetail = "申告敬遠",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 3L, gameId = 302L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "四死球", playResultDetail = "敬遠",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 4L, gameId = 302L, inning = 2, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "四死球", playResultDetail = "申告敬遠",
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(2, b.pa)
        assertEquals(0, b.ab)
        assertEquals(2, b.walks)

        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(2, p.walks)
    }

    @Test
    fun calculate_interference_countsAsPaButNotAbOrSituationalAb() {
        val game = Game(
            id = 303L,
            date = "2026-06-12",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            // 1打席目: 得点圏・初球で打撃妨害
            PitchRecord(
                id = 1L, gameId = 303L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "打撃妨害",
                runnerStatusBefore = "010", runnerStatusAfter = "110"
            ),
            // 2打席目: 得点圏・2ストライク後で走塁妨害
            PitchRecord(
                id = 2L, gameId = 303L, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "010", runnerStatusAfter = "010"
            ),
            PitchRecord(
                id = 3L, gameId = 303L, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", runnerStatusBefore = "010", runnerStatusAfter = "010"
            ),
            PitchRecord(
                id = 4L, gameId = 303L, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "走塁妨害",
                runnerStatusBefore = "010", runnerStatusAfter = "110"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(2, b.pa)
        assertEquals(0, b.ab)
        assertEquals(0, b.rispAb)
        assertEquals(0, b.firstPitchAb)
        assertEquals(0, b.twoStrikeAb)
    }

    @Test
    fun calculate_threeBuntFailAndDroppedThirdStrike_countAsStrikeoutAndProperOuts() {
        val game = Game(
            id = 304L,
            date = "2026-06-13",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            // 打者側 (自チーム攻撃)
            PitchRecord(
                id = 1L, gameId = 304L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "ファウル", playResultType = "アウト", playResultDetail = "スリーバント失敗",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 304L, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "振り逃げ(アウト)",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 3L, gameId = 304L, inning = 3, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            // 投手側 (相手攻撃) - 旧データ互換 (runnerMovements 空, outsRecorded = null)
            PitchRecord(
                id = 4L, gameId = 304L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3,
                pitchResult = "ファウル", playResultType = "アウト", playResultDetail = "スリーバント失敗",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 5L, gameId = 304L, inning = 2, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "振り逃げ(アウト)",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 6L, gameId = 304L, inning = 3, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "その他", playResultDetail = "振り逃げ(セーフ)",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(3, b.strikeouts)

        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(3, p.strikeouts)
        assertEquals(2, p.outsRecorded)
    }

    @Test
    fun calculate_delayedSteal_countsAsOneStolenBaseWithoutDuplication() {
        val game = Game(
            id = 305L,
            date = "2026-06-14",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 305L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ディレードスチール",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                runnerMovements = listOf(
                    RunnerMovement(
                        playerId = batter1.id,
                        fromBase = 1,
                        toBase = 2,
                        isOut = false,
                        cause = "DS"
                    )
                )
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(1, b.stolenBases)
    }

    @Test
    fun calculate_runsAllowedAndEarnedRuns_withScoredByErrorAndErrorPlay() {
        val gameHitPlusError = Game(
            id = 306L,
            date = "2026-06-15",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val gameErrorPlay = Game(
            id = 307L,
            date = "2026-06-16",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val recordsHitPlusError = listOf(
            PitchRecord(
                id = 1L, gameId = 306L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                rbi = 1, runsScored = 2, isEarnedRun = true,
                runnerStatusBefore = "011", runnerStatusAfter = "100",
                runnerMovements = listOf(
                    RunnerMovement(playerId = 96L, fromBase = 3, toBase = 4, isOut = false, scoredByError = false),
                    RunnerMovement(playerId = 97L, fromBase = 2, toBase = 4, isOut = false, scoredByError = true),
                    RunnerMovement(playerId = 99L, fromBase = 0, toBase = 1, isOut = false)
                )
            )
        )
        val recordsErrorPlay = listOf(
            PitchRecord(
                id = 2L, gameId = 307L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                runsScored = 1, isEarnedRun = true,
                runnerStatusBefore = "001", runnerStatusAfter = "100",
                runnerMovements = listOf(
                    RunnerMovement(playerId = 96L, fromBase = 3, toBase = 4, isOut = false, cause = "E"),
                    RunnerMovement(playerId = 99L, fromBase = 0, toBase = 1, isOut = false, cause = "E")
                )
            )
        )

        val snap1 = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(gameHitPlusError),
            pitchRecords = recordsHitPlusError,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p1 = snap1.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(2, p1.runsAllowed)
        assertEquals(1, p1.earnedRuns)

        val snap2 = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(gameErrorPlay),
            pitchRecords = recordsErrorPlay,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p2 = snap2.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(1, p2.runsAllowed)
        assertEquals(0, p2.earnedRuns)
    }

    @Test
    fun calculate_runnerEventWithPitchCounted_countsPitchForPitcherAndBatter() {
        val game = Game(
            id = 308L,
            date = "2026-06-17",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            // 投手側 (相手攻撃)
            PitchRecord(
                id = 1L, gameId = 308L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", isPitchCounted = true,
                runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 2L, gameId = 308L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2,
                pitchResult = "走塁イベント", eventType = PitchRecord.EVENT_RUNNER,
                isPitchCounted = true, runnerStatusBefore = "100", runnerStatusAfter = "010"
            ),
            PitchRecord(
                id = 3L, gameId = 308L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsRecorded = 1, isPitchCounted = true,
                runnerStatusBefore = "010", runnerStatusAfter = "010"
            ),
            // 打者側 (自チーム攻撃)
            PitchRecord(
                id = 4L, gameId = 308L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", isPitchCounted = true,
                runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 5L, gameId = 308L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 2,
                pitchResult = "走塁イベント", eventType = PitchRecord.EVENT_RUNNER,
                isPitchCounted = true, runnerStatusBefore = "100", runnerStatusAfter = "010"
            ),
            PitchRecord(
                id = 6L, gameId = 308L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                isPitchCounted = true, runnerStatusBefore = "010", runnerStatusAfter = "110"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(3, p.pitchCount)
        assertEquals(3, p.trackedPitches)

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(3, b.trackedPitchesSeen)
    }

    @Test
    fun calculate_nonBattedBallFielderInvolved_infieldFly_and_triplePlay() {
        val game = Game(
            id = 309L,
            date = "2026-06-18",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            // 四死球・三振・妨害で fielderInvolved = 2
            PitchRecord(
                id = 1L, gameId = 309L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 4,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                fielderInvolved = 2, runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 2L, gameId = 309L, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                fielderInvolved = 2, outsRecorded = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 3L, gameId = 309L, inning = 3, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "打撃妨害",
                fielderInvolved = 2, runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            // インフィールドフライ -> flyBalls
            PitchRecord(
                id = 4L, gameId = 309L, inning = 4, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "インフィールドフライ",
                outsRecorded = 1, runnerStatusBefore = "110", runnerStatusAfter = "110"
            ),
            // 三重殺 (旧データ互換: runnerMovements 空, outsRecorded = null) -> groundBalls == 1
            PitchRecord(
                id = 5L, gameId = 309L, inning = 5, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "110", runnerStatusAfter = "000"
            ),
            // 投手側: 三重殺 (旧データ互換) -> outsRecorded == 3
            PitchRecord(
                id = 6L, gameId = 309L, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "三重殺",
                outsRecorded = null, runnerMovements = emptyList(),
                runnerStatusBefore = "110", runnerStatusAfter = "000"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(0, b.centerDirection)
        assertEquals(1, b.flyBalls)
        assertEquals(1, b.groundBalls)

        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(3, p.outsRecorded)
    }

    @Test
    fun calculate_insideTheParkHomeRunLegacy_infersBatterRunAndHomeRun() {
        val game = Game(
            id = 310L,
            date = "2026-06-19",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 310L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "ランニング本塁打",
                rbi = 1, runsScored = 1,
                runnerMovements = emptyList(),
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(1, b.homeRuns)
        assertEquals(1, b.runs)
    }

    @Test
    fun calculate_thisFiscalYear_usesCurrentSeasonExplicitPeriodIncludingEndMonthAndLegacySeasonId() {
        val currentSeason = TeamSeason(
            id = 20L,
            teamId = myTeam.id,
            name = "2026年シーズン",
            fiscalYear = 2026,
            isCurrent = true,
            startYearMonth = "2026-01",
            endYearMonth = "2026-12"
        )
        fun manualGame(id: Long, date: String, seasonId: Long?) = Game(
            id = id,
            date = date,
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true,
            seasonId = seasonId,
            manualStats = ManualGameStats(
                myTeamScore = 3,
                opponentScore = 1,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 2, singles = 1))
            )
        )

        val games = listOf(
            // 従来の4月〜翌3月では2025年度扱いになる2月の既存試合（seasonId = null）
            manualGame(id = 401L, date = "2026-02-15", seasonId = null),
            // 終了月 2026-12 の試合（旧年度 seasonId 付き）
            manualGame(id = 402L, date = "2026-12-20", seasonId = 10L),
            // スラッシュ区切り日付の終了月試合
            manualGame(id = 403L, date = "2026/12/31", seasonId = null),
            // 範囲外（開始前・終了後）
            manualGame(id = 404L, date = "2025-12-31", seasonId = null),
            manualGame(id = 405L, date = "2027-01-01", seasonId = 20L)
        )
        val refCal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 20) }

        val snapWithExplicit = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = games,
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.THIS_FISCAL_YEAR),
            referenceDate = refCal,
            currentSeason = currentSeason
        )
        assertEquals(3, snapWithExplicit.filteredGameCount)
        assertEquals(6, snapWithExplicit.batters.first { it.playerId == batter1.id }.pa)

        // 開始・終了年月が未設定の場合は従来の4月〜翌3月（2026-04-01〜2027-03-31）にフォールバック
        val seasonWithoutExplicit = currentSeason.copy(startYearMonth = null, endYearMonth = null)
        val snapFallback = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = games,
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.THIS_FISCAL_YEAR),
            referenceDate = refCal,
            currentSeason = seasonWithoutExplicit
        )
        // 2026-12-20, 2026/12/31, 2027-01-01 の3試合がヒットし、2026-02-15 と 2025-12-31 は除外される
        assertEquals(3, snapFallback.filteredGameCount)
        assertEquals(
            setOf(402L, 403L, 405L),
            snapFallback.record.recentGames.map { it.gameId }.toSet()
        )
    }

    @Test
    fun calculate_midAtBatPinchHitter_inheritsTwoStrikeCount() {
        val pinchHitter = Player(15L, 1L, "代打 太郎", "だいだ", 25, "右投左打")
        val game = Game(
            id = 501L,
            date = "2026-07-01",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "",
            memo = "",
            isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 501L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 501L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 3L, gameId = 501L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "代打",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
                subNewPlayerId = pinchHitter.id
            ),
            PitchRecord(
                id = 4L, gameId = 501L, inning = 1, isTop = false,
                batterId = pinchHitter.id, pitcherId = 98L, pitchNumberInAtBat = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(pinchHitter.id, 0, 1))
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pinchHitter, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val phStats = snap.batters.first { it.playerId == pinchHitter.id }
        assertEquals(1, phStats.pa)
        assertEquals(1, phStats.ab)
        assertEquals(1, phStats.hits)
        assertEquals(1, phStats.twoStrikeAb)
        assertEquals(1, phStats.twoStrikeHits)
    }

    @Test
    fun calculate_lotteryWinAndLossEndReasons_countAsWinAndLossOnTieScore() {
        val tieWinGame = Game(
            id = 510L, date = "2026-07-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true, endReason = "抽選勝ち"
        )
        val tieLossGame = Game(
            id = 511L, date = "2026-07-11", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true, endReason = "抽選負け"
        )
        val tieDrawGame = Game(
            id = 512L, date = "2026-07-12", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true, endReason = "引き分け"
        )
        val manualLotteryWin = Game(
            id = 513L, date = "2026-07-13", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true, endReason = "抽選勝ち",
            manualStats = ManualGameStats(myTeamScore = 2, opponentScore = 2)
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 510L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = 511L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 3L, gameId = 512L, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(tieWinGame, tieLossGame, tieDrawGame, manualLotteryWin),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(2, snap.record.wins)
        assertEquals(1, snap.record.losses)
        assertEquals(1, snap.record.draws)
    }

    @Test
    fun firstPitchFoulFlyDropError_countsBattersFacedAndFirstPitchStrike() {
        val game = Game(
            id = 601L, date = "2026-08-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val oppBatterId = 901L
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = oppBatterId, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ファウル", playResultType = "エラー", playResultDetail = "ファウル落球エラー",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true,
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = oppBatterId, pitcherId = pitcher1.id, pitchNumberInAtBat = 2,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(1, p.battersFaced)
        assertEquals(1, p.firstPitchStrikes)
        assertEquals(2, p.pitchCount)
    }

    @Test
    fun tiebreakPlacedRunner_scoringIsUnearnedWhileBatterRunIsEarned() {
        val game = Game(
            id = 602L, date = "2026-08-02", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val tbRunner1 = 911L
        val tbRunner2 = 912L
        val oppBatter = 913L
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 8, isTop = true,
                batterId = tbRunner1, pitcherId = pitcher1.id, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "タイブレーク配置",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerStatusBefore = "000", runnerStatusAfter = "110",
                runnerMovements = listOf(
                    RunnerMovement(tbRunner1, 0, 1),
                    RunnerMovement(tbRunner2, 0, 2)
                )
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 8, isTop = true,
                batterId = oppBatter, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runsScored = 3, rbi = 3, isEarnedRun = true,
                runnerStatusBefore = "110", runnerStatusAfter = "000",
                runnerMovements = listOf(
                    RunnerMovement(tbRunner2, 2, 4),
                    RunnerMovement(tbRunner1, 1, 4),
                    RunnerMovement(oppBatter, 0, 4)
                )
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(3, p.runsAllowed)
        assertEquals(1, p.earnedRuns)
    }

    @Test
    fun statsComputedProperties_clampNegativeOutsAndBabipSafely() {
        val pitcher = PitcherStats(
            playerId = 1L,
            playerName = "投手",
            uniformNumber = 1,
            outsRecorded = -4
        )
        assertEquals("0.0", pitcher.inningsDisplay)

        val batter = BatterStats(
            playerId = 2L,
            playerName = "打者",
            uniformNumber = 2,
            ab = 5,
            hits = 1,
            homeRuns = 2
        )
        assertEquals(0.0, batter.babip!!, 0.0001)
    }

    @Test
    fun zeroPitchIntentionalWalk_countsPitcherBattersFaced() {
        val game = Game(
            id = 603L, date = "2026-08-03", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 921L, pitcherId = pitcher1.id, pitchNumberInAtBat = 0,
                pitchResult = "申告敬遠", playResultType = "四死球", playResultDetail = "申告敬遠",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = false,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(921L, 0, 1))
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(1, p.walks)
        assertEquals(1, p.battersFaced)
        assertEquals(0, p.pitchCount)
    }

    @Test
    fun manualZeroGameCsvLine_doesNotAddTeamRuns_andOneGameOverrideAddsOpponentRecord() {
        val gZero = Game(
            id = 701L, date = "2026-09-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 7, opponentScore = 5, gameCountOverride = 0,
                batterLines = listOf(ManualBatterLine(playerId = batter1.id, pa = 2, singles = 1))
            )
        )
        val gOneOverride = Game(
            id = 702L, date = "2026-09-02", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 4, opponentScore = 2, gameCountOverride = 1,
                winsOverride = 1, lossesOverride = 0, drawsOverride = 0
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gZero, gOneOverride),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(1, snap.record.games)
        assertEquals(4, snap.record.runsScored)
        assertEquals(2, snap.record.runsAllowed)
        assertEquals(1, snap.record.wins)
        assertEquals(1, snap.opponentRecords.size)
        assertEquals(1, snap.opponentRecords.first().games)
        assertEquals(4, snap.opponentRecords.first().runsScored)
        assertEquals(2, snap.opponentRecords.first().runsAllowed)
    }

    @Test
    fun manualGame_overrideNormalization_preventsNegativeAndExcessCounts() {
        val gNorm = Game(
            id = 703L, date = "2026-09-03", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true,
            manualStats = ManualGameStats(
                myTeamScore = 10, opponentScore = 8, gameCountOverride = 2,
                winsOverride = 3, lossesOverride = -1, drawsOverride = 2
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(gNorm),
            pitchRecords = emptyList(),
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        assertEquals(2, snap.record.games)
        assertEquals(2, snap.record.wins)
        assertEquals(0, snap.record.losses)
        assertEquals(0, snap.record.draws)
    }

    @Test
    fun pitcherOutsRecorded_cappedAtThreePerHalfInning() {
        val game = Game(
            id = 704L, date = "2026-09-04", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 901L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                outsBefore = 0, outsRecorded = 2, runnerStatusBefore = "100", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = 902L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                outsBefore = 2, outsRecorded = 2, runnerStatusBefore = "100", runnerStatusAfter = "000"
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(3, p.outsRecorded)
    }

    @Test
    fun zeroPitchHbpAndInterference_countPitcherBattersFaced() {
        val game = Game(
            id = 705L, date = "2026-09-05", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 901L, pitcherId = pitcher1.id, pitchNumberInAtBat = 0,
                pitchResult = "死球", playResultType = "四死球", playResultDetail = "死球",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = false,
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = 902L, pitcherId = pitcher1.id, pitchNumberInAtBat = 0,
                pitchResult = "打撃妨害", playResultType = "その他", playResultDetail = "打撃妨害",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = false,
                runnerStatusBefore = "100", runnerStatusAfter = "110"
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(2, p.battersFaced)
        assertEquals(1, p.hbp)
        assertEquals(0, p.pitchCount)
    }

    @Test
    fun playClassification_effectivePlayResultType_rescuesSacrificeAndInterference() {
        val sacHitRec = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true,
            batterId = 1L, pitcherId = 2L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "その他", playResultDetail = "犠打",
            runnerStatusBefore = "100", runnerStatusAfter = "010"
        )
        val interferenceRec = PitchRecord(
            id = 2L, gameId = 1L, inning = 1, isTop = true,
            batterId = 1L, pitcherId = 2L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "打撃妨害",
            runnerStatusBefore = "000", runnerStatusAfter = "100"
        )
        assertEquals("アウト", PlayClassification.effectivePlayResultType(sacHitRec))
        assertEquals("その他", PlayClassification.effectivePlayResultType(interferenceRec))
    }

    @Test
    fun kMinusBbPct_usesBattersFacedDenominatorAndStaysWithinRange() {
        val p = PitcherStats(
            playerId = 1L,
            playerName = "エース",
            uniformNumber = 18,
            outsRecorded = 3,
            hitsAllowed = 1,
            strikeouts = 3,
            walks = 0,
            hbp = 0,
            battersFaced = 4
        )
        assertEquals(0.75, p.kMinusBbPct!!, 0.0001)

        // battersFaced が 0 の場合は outs + H + BB + HBP を分母にフォールバック
        val pFallback = p.copy(battersFaced = 0)
        assertEquals(0.75, pFallback.kMinusBbPct!!, 0.0001)
    }

    @Test
    fun trackedBattersFaced_excludesZeroPitchIntentionalWalkFromFirstPitchRates() {
        val game = Game(
            id = 801L, date = "2026-10-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 901L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "ゴロ",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000"
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = 902L, pitcherId = pitcher1.id, pitchNumberInAtBat = 0,
                pitchResult = "申告敬遠", playResultType = "四死球", playResultDetail = "申告敬遠",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = false,
                runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(2, p.battersFaced)
        assertEquals(1, p.trackedBattersFaced)
        assertEquals(1.0, p.firstPitchStrikeRate!!, 0.0001)
        assertEquals(1.0, p.pitchesPerBatter!!, 0.0001)
    }

    @Test
    fun batterObp_isClampedAndManualLineFlagsInconsistentPa() {
        val inconsistentLine = ManualBatterLine(playerId = 1L, pa = 2, walks = 1, singles = 2)
        org.junit.Assert.assertFalse(inconsistentLine.isPaConsistent)
        assertEquals(3, inconsistentLine.minimumRequiredPa)

        val stats = BatterStats(
            playerId = 1L,
            playerName = "打者",
            uniformNumber = 1,
            pa = 2,
            ab = 1,
            hits = 2,
            walks = 1
        )
        assertEquals(1.0, stats.obp!!, 0.0001)
    }

    @Test
    fun pinchRunner_inheritsUnearnedFlagFromActualBaseRunnerNotBatterId() {
        val game = Game(
            id = 901L, date = "2026-11-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            // 1塁にエラー出塁の 901L がいる
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 901L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                errorFielder = 6, runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(901L, 0, 1, cause = "E"))
            ),
            // 代走: batterId は別ID(999L)だが、実際に1塁にいるのは 901L
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = 999L, pitcherId = pitcher1.id, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "代走",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false,
                subBase = 1, subNewPlayerId = 902L,
                runnerStatusBefore = "100", runnerStatusAfter = "100"
            ),
            // 2ラン本塁打（902L は非自責、903L は自責）
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = true,
                batterId = 903L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                runsScored = 2, rbi = 2, isEarnedRun = true,
                runnerStatusBefore = "100", runnerStatusAfter = "000",
                runnerMovements = listOf(
                    RunnerMovement(902L, 1, 4),
                    RunnerMovement(903L, 0, 4)
                )
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(2, p.runsAllowed)
        assertEquals(1, p.earnedRuns)
    }

    @Test
    fun defenseErrorsByPosition_classifiesThrowingFieldingRunImpactAndExcludesOpponentDefense() {
        val game = Game(
            id = 910L, date = "2026-07-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        // myTeam is home -> myTeam defense is isTop = true
        val records = listOf(
            // 遊撃(6) 送球エラー + 2塁打者生還(runsScored=1) + 二次エラー捕手(2) 捕球エラー
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "送球エラー",
                battedBallType = "送球", errorFielder = 6, secondaryErrorFielder = 2,
                runsScored = 1, runnerStatusBefore = "010", runnerStatusAfter = "100"
            ),
            // 一塁(3) errorFielder=null, playResultType="エラー", fielderInvolved=3, scoredByError=true (runsScored=0 でも runImpact)
            PitchRecord(
                id = 2L, gameId = game.id, inning = 2, isTop = true,
                batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "ファンブル",
                fielderInvolved = 3, errorFielder = null, runsScored = 0,
                runnerStatusBefore = "001", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(98L, 3, 4, isOut = false, scoredByError = true))
            ),
            // 相手守備回 (isTop = false) のエラーは集計対象外
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                errorFielder = 5, runsScored = 1, runnerStatusBefore = "000", runnerStatusAfter = "100"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(9, snap.defenseErrorsByPosition.size)
        assertEquals((1..9).toList(), snap.defenseErrorsByPosition.map { it.position })

        val ss = snap.defenseErrorsByPosition.first { it.position == 6 }
        assertEquals(1, ss.totalErrors)
        assertEquals(1, ss.throwingErrors)
        assertEquals(0, ss.fieldingErrors)
        assertEquals(1, ss.runImpactErrors)

        val c = snap.defenseErrorsByPosition.first { it.position == 2 }
        assertEquals(1, c.totalErrors)
        assertEquals(1, c.throwingErrors) // battedBallType == "送球" on rec
        assertEquals(1, c.runImpactErrors)

        val fb = snap.defenseErrorsByPosition.first { it.position == 3 }
        assertEquals(1, fb.totalErrors)
        assertEquals(0, fb.throwingErrors)
        assertEquals(1, fb.fieldingErrors)
        assertEquals(1, fb.runImpactErrors)

        val tb = snap.defenseErrorsByPosition.first { it.position == 5 }
        assertEquals(0, tb.totalErrors)
    }

    @Test
    fun inningTrends_averagesAcrossSixInningAndFourInningCalledGames() {
        val g6 = Game(
            id = 920L, date = "2026-07-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val g4 = Game(
            id = 921L, date = "2026-07-11", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            // g6: 1回表(守備) 2球・四球1・失点1、1回裏(攻撃) 得点2
            PitchRecord(id = 1L, gameId = g6.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 2L, gameId = g6.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球", runsScored = 1, runnerStatusBefore = "001", runnerStatusAfter = "100"),
            PitchRecord(id = 3L, gameId = g6.id, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打", runsScored = 2, runnerStatusBefore = "100", runnerStatusAfter = "000"),
            // g6: 6回表(守備) 1球
            PitchRecord(id = 4L, gameId = g6.id, inning = 6, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "三振", runnerStatusBefore = "000", runnerStatusAfter = "000"),

            // g4: 1回表(守備) 4球・失点0、4回裏(攻撃) 得点1
            PitchRecord(id = 5L, gameId = g4.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 6L, gameId = g4.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2, pitchResult = "ファウル", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 7L, gameId = g4.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 8L, gameId = g4.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 4, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 9L, gameId = g4.id, inning = 4, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打", runsScored = 1, runnerStatusBefore = "001", runnerStatusAfter = "100")
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(g6, g4),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(3, snap.inningTrends.size)
        val inn1 = snap.inningTrends.first { it.inning == 1 }
        assertEquals(2, inn1.sampleGames)
        assertEquals(2.0, inn1.avgRunsScored, 0.001)
        assertEquals(0.5, inn1.avgRunsAllowed, 0.001)
        assertEquals(3.0, inn1.avgCumulativePitches, 0.001)
        assertEquals(0.5, inn1.avgWalksAllowed, 0.001)

        val inn4 = snap.inningTrends.first { it.inning == 4 }
        assertEquals(1, inn4.sampleGames)
        assertEquals(1.0, inn4.avgRunsScored, 0.001)
        assertEquals(0.0, inn4.avgCumulativePitches, 0.001)

        val inn6 = snap.inningTrends.first { it.inning == 6 }
        assertEquals(1, inn6.sampleGames)
        assertEquals(3.0, inn6.avgCumulativePitches, 0.001) // g6: 2 pitches in inn1 + 1 pitch in inn6 = 3
    }

    @Test
    fun inningTrends_matchesPitcherStatsForAutoWalkIntentionalWalkAndRunnerEventPitch() {
        val game = Game(
            id = 925L, date = "2026-07-12", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            // 1番: 4球目自動四球（playResultDetail == null のボール4球）＋2球目に走塁イベント中の実投球
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2, pitchResult = "ボール", runnerStatusBefore = "100", runnerStatusAfter = "010", eventType = PitchRecord.EVENT_RUNNER, playResultDetail = "盗塁", isPitchCounted = true),
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3, pitchResult = "ボール", runnerStatusBefore = "010", runnerStatusAfter = "010", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 4L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 4, pitchResult = "ボール", runnerStatusBefore = "010", runnerStatusAfter = "110", eventType = PitchRecord.EVENT_PITCH),
            // 2番: 申告敬遠（isPitchCounted == true でも投球数には含めない・与四死球には含める）
            PitchRecord(id = 5L, gameId = game.id, inning = 1, isTop = true, batterId = 98L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "申告敬遠", runnerStatusBefore = "110", runnerStatusAfter = "111", eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true)
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val pStats = snap.pitchers.first { it.playerId == pitcher1.id }
        val inn1 = snap.inningTrends.first { it.inning == 1 }
        assertEquals(4, pStats.pitchCount)
        assertEquals(2, pStats.bbAndHbp)
        assertEquals(pStats.pitchCount.toDouble(), inn1.avgCumulativePitches, 0.001)
        assertEquals(pStats.bbAndHbp.toDouble(), inn1.avgWalksAllowed, 0.001)
    }

    @Test
    fun inningTrends_splitsAttackAndDefenseDenominatorsWhenBottomOfFinalInningSkipped() {
        // 先攻チームが自チーム（homeTeam = oppTeam）で、後攻勝利により3回裏（自チーム守備）が未実施の試合
        val game = Game(
            id = 926L, date = "2026-07-13", homeTeamId = oppTeam.id, visitorTeamId = myTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            // 1回表(自チーム攻撃): 得点1
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打", runsScored = 1, runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT),
            // 1回裏(自チーム守備): 2球・失点2
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = false, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = false, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打", runsScored = 2, runnerStatusBefore = "100", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT),
            // 3回表(自チーム攻撃のみ): 得点0。3回裏は未実施
            PitchRecord(id = 4L, gameId = game.id, inning = 3, isTop = true, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT)
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val inn1 = snap.inningTrends.first { it.inning == 1 }
        assertEquals(1, inn1.sampleGames)
        assertEquals(1.0, inn1.avgRunsScored, 0.001)
        assertEquals(2.0, inn1.avgRunsAllowed, 0.001)
        assertEquals(2.0, inn1.avgCumulativePitches, 0.001)
        assertEquals(0.0, inn1.avgWalksAllowed, 0.001)

        val inn3 = snap.inningTrends.first { it.inning == 3 }
        assertEquals(1, inn3.sampleGames)
        assertEquals(0.0, inn3.avgRunsScored, 0.001)
        assertEquals(0.0, inn3.avgRunsAllowed, 0.001)
        assertEquals(0.0, inn3.avgCumulativePitches, 0.001)
        assertEquals(0.0, inn3.avgWalksAllowed, 0.001)
    }

    @Test
    fun pitcherStats_countsWildPitchAndPassedBallViaPlayClassification() {
        val game = Game(
            id = 927L, date = "2026-07-14", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            // 1. playResultDetail="暴投"（runnerMovements 空）
            PitchRecord(id = 1L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "走塁イベント", playResultDetail = "暴投", runnerStatusBefore = "100", runnerStatusAfter = "010", eventType = PitchRecord.EVENT_RUNNER),
            // 2. runnerMovements cause="WP+E2"
            PitchRecord(id = 2L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "走塁イベント", playResultDetail = "送球エラー進塁", runnerStatusBefore = "010", runnerStatusAfter = "001", eventType = PitchRecord.EVENT_RUNNER, runnerMovements = listOf(RunnerMovement(99L, 2, 3, cause = "WP+E2"))),
            // 3. memo="暴投進塁"
            PitchRecord(id = 3L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 4, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球", memo = "暴投進塁", runnerStatusBefore = "001", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_PITCH),
            // 4. playResultDetail="捕逸"（runnerMovements 空）
            PitchRecord(id = 4L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "走塁イベント", playResultDetail = "捕逸", runnerStatusBefore = "100", runnerStatusAfter = "010", eventType = PitchRecord.EVENT_RUNNER),
            // 5. memo="捕逸進塁"
            PitchRecord(id = 5L, gameId = game.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振", memo = "捕逸進塁", runnerStatusBefore = "010", runnerStatusAfter = "001", eventType = PitchRecord.EVENT_PITCH)
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val pStats = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(3, pStats.wildPitches)
        assertEquals(2, pStats.passedBalls)
    }

    @Test
    fun pitcherStats_lastAppearanceDateIgnoresFutureGame() {
        val pastGame = Game(
            id = 928L, date = "2026-07-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val futureGame = Game(
            id = 929L, date = "2026-07-20", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(id = 1L, gameId = pastGame.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH),
            PitchRecord(id = 2L, gameId = futureGame.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ボール", runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_PITCH)
        )
        val refCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JULY, 10, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1, pitcher1),
            games = listOf(pastGame, futureGame),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = refCal
        )
        val pStats = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals("2026-07-01", pStats.lastAppearanceDate)
        assertEquals(1, pStats.lastAppearancePitches)
    }

    @Test
    fun battingOrderStats_aggregatesByOrderAndSkipsNullSafely() {
        val game = Game(
            id = 930L, date = "2026-07-15", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, battingOrder = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(batter1.id, 0, 1))
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = false,
                batterId = 12L, pitcherId = 98L, pitchNumberInAtBat = 1, battingOrder = 2,
                pitchResult = "インプレイ", playResultType = "四死球", playResultDetail = "四球",
                runnerStatusBefore = "100", runnerStatusAfter = "110"
            ),
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = false,
                batterId = 13L, pitcherId = 98L, pitchNumberInAtBat = 1, battingOrder = 3,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                rbi = 2, runsScored = 1, runnerStatusBefore = "110", runnerStatusAfter = "010",
                runnerMovements = listOf(RunnerMovement(batter1.id, 1, 4))
            ),
            // battingOrder == null は安全にスキップ
            PitchRecord(
                id = 4L, gameId = game.id, inning = 2, isTop = false,
                batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, battingOrder = null,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                runnerStatusBefore = "000", runnerStatusAfter = "000"
            )
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        assertEquals(9, snap.battingOrderStats.size)
        val first = snap.battingOrderStats[0]
        assertEquals(1, first.battingOrder)
        assertEquals(1, first.pa)
        assertEquals(1, first.ab)
        assertEquals(1, first.hits)
        assertEquals(1, first.runs)
        assertEquals(1.0, first.avg!!, 0.001)

        val second = snap.battingOrderStats[1]
        assertEquals(1, second.pa)
        assertEquals(0, second.ab)
        assertEquals(1, second.walksAndHbp)
        assertEquals(1.0, second.obp!!, 0.001)

        val third = snap.battingOrderStats[2]
        assertEquals(2, third.rbi)
    }

    @Test
    fun batterStats_computesStrikeoutBreakdownHitQualityAndRecentFiveGames() {
        val games = (1..6).map { i ->
            Game(
                id = 940L + i, date = "2026-08-0$i", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
                location = "", memo = "", isFinished = true
            )
        }
        val records = listOf(
            // Game 1: 空振り三振 + 頭越え安打
            PitchRecord(id = 1L, gameId = 941L, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 2L, gameId = 941L, inning = 3, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打", hitLocation = PitchRecord.HIT_LOC_OVER, runnerStatusBefore = "000", runnerStatusAfter = "010"),
            // Game 2: 見逃し三振(PITCH_SUB_CALLED) + 間抜き安打
            PitchRecord(id = 3L, gameId = 942L, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 3, pitchResult = "ストライク", pitchSubType = PitchRecord.PITCH_SUB_CALLED, playResultType = "アウト", playResultDetail = "三振", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 4L, gameId = 942L, inning = 3, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打", hitLocation = PitchRecord.HIT_LOC_GAP, runnerStatusBefore = "000", runnerStatusAfter = "100"),
            // Game 3: 野手前 + バント安打
            PitchRecord(id = 5L, gameId = 943L, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打", hitLocation = PitchRecord.HIT_LOC_FRONT, isBuntHit = true, runnerStatusBefore = "000", runnerStatusAfter = "100"),
            // Game 4..6: 1打数ずつ
            PitchRecord(id = 6L, gameId = 944L, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            PitchRecord(id = 7L, gameId = 945L, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打", runnerStatusBefore = "000", runnerStatusAfter = "100"),
            PitchRecord(id = 8L, gameId = 946L, inning = 1, isTop = false, batterId = batter1.id, pitcherId = 98L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ", runnerStatusBefore = "000", runnerStatusAfter = "000")
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = games,
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )

        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(1, b.swingingStrikeouts)
        assertEquals(1, b.calledStrikeouts)
        assertEquals(1, b.hitOverCount)
        assertEquals(1, b.hitGapCount)
        assertEquals(1, b.hitFrontCount)
        assertEquals(1, b.buntHitCount)
        assertEquals(5, b.recentGames.size)
        assertEquals(listOf(942L, 943L, 944L, 945L, 946L), b.recentGames.map { it.gameId })
    }

    @Test
    fun pitcherStats_computesWpPbLast7DaysPitchesAndLastAppearance() {
        val gOld = Game(id = 950L, date = "2026-09-01", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id, location = "", memo = "", isFinished = true)
        val gWeek1 = Game(id = 951L, date = "2026-09-05", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id, location = "", memo = "", isFinished = true)
        val gLatest = Game(id = 952L, date = "2026-09-10", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id, location = "", memo = "", isFinished = true)
        val ref = Calendar.getInstance().apply { set(2026, Calendar.SEPTEMBER, 10) }

        val records = listOf(
            // gOld (9日前 -> 7日間対象外): 1球
            PitchRecord(id = 1L, gameId = gOld.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1, pitchResult = "ストライク", runnerStatusBefore = "000", runnerStatusAfter = "000"),
            // gWeek1 (5日前 -> 7日間対象): 2球 + WP 1
            PitchRecord(
                id = 2L, gameId = gWeek1.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ボール", runnerStatusBefore = "010", runnerStatusAfter = "001",
                runnerMovements = listOf(RunnerMovement(99L, 2, 3, cause = "WP"))
            ),
            PitchRecord(id = 3L, gameId = gWeek1.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2, pitchResult = "ストライク", runnerStatusBefore = "001", runnerStatusAfter = "001"),
            // gLatest (当日 -> 7日間対象 & 前回登板): 3球 + PB 1
            PitchRecord(
                id = 4L, gameId = gLatest.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 1,
                pitchResult = "ボール", runnerStatusBefore = "100", runnerStatusAfter = "010",
                runnerMovements = listOf(RunnerMovement(99L, 1, 2, cause = "PB"))
            ),
            PitchRecord(id = 5L, gameId = gLatest.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 2, pitchResult = "ストライク", runnerStatusBefore = "010", runnerStatusAfter = "010"),
            PitchRecord(id = 6L, gameId = gLatest.id, inning = 1, isTop = true, batterId = 99L, pitcherId = pitcher1.id, pitchNumberInAtBat = 3, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ", runnerStatusBefore = "010", runnerStatusAfter = "010")
        )

        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(pitcher1),
            games = listOf(gOld, gWeek1, gLatest),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = ref
        )

        val p = snap.pitchers.first { it.playerId == pitcher1.id }
        assertEquals(1, p.wildPitches)
        assertEquals(1, p.passedBalls)
        assertEquals(5, p.last7DaysPitches) // gWeek1(2) + gLatest(3)
        assertEquals("2026-09-10", p.lastAppearanceDate)
        assertEquals(3, p.lastAppearancePitches)
    }

    @Test
    fun inningTrends_includesExtraInningsPastNine() {
        val g = Game(id = 900L, date = "2026-09-15", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id, location = "G", memo = "", isFinished = true)
        val records = listOf(
            PitchRecord(id = 1L, gameId = g.id, inning = 10, isTop = false, batterId = batter1.id, pitcherId = 99L, pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打", runsScored = 2, runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT)
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(g),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val tenth = snap.inningTrends.firstOrNull { it.inning == 10 }
        assertEquals(2.0, tenth?.avgRunsScored ?: -1.0, 0.001)
    }

    @Test
    fun calculate_countsFielderTenAsCenterDirection_andNormalizesNegativeZeroRate3() {
        val g = Game(id = 901L, date = "2026-09-16", homeTeamId = myTeam.id, visitorTeamId = oppTeam.id, location = "G", memo = "", isFinished = true, isTossBall = true)
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = g.id, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 99L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                fielderInvolved = 10, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(g),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(1, b.centerDirection)
        assertEquals(".000", StatsFormatter.rate3(-0.0001))
    }

    @Test
    fun calculate_ignoresNeutralizedRecordsAfterThirdOut() {
        val g = Game(
            id = 902L, date = "2026-09-17",
            homeTeamId = myTeam.id, visitorTeamId = oppTeam.id,
            location = "G", memo = "", isFinished = true
        )
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = g.id, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 99L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
            ),
            // 3アウト後無効化レコード（isPitchCounted=true の過去互換データでも集計から除外）
            PitchRecord(
                id = 2L, gameId = g.id, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 99L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", playResultType = null, playResultDetail = null,
                outsBefore = 3, outsRecorded = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = emptyList()
            ),
            PitchRecord(
                id = 3L, gameId = g.id, inning = 1, isTop = false,
                batterId = batter1.id, pitcherId = 99L, pitchNumberInAtBat = 2,
                pitchResult = "ボール", playResultType = null, playResultDetail = null,
                outsBefore = 3, outsRecorded = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = emptyList()
            )
        )
        val snap = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(batter1),
            games = listOf(g),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        )
        val b = snap.batters.first { it.playerId == batter1.id }
        assertEquals(1, b.pa)
        assertEquals(1, b.ab)
        assertEquals(1, b.trackedPitchesSeen)
        assertEquals(1, b.hits)
    }
}
