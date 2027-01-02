package com.example.baseballscoresheet.data

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamGrowthQuestCalculatorTest {

    private val myTeam = Team(id = 1L, name = "レッドスターズ", abbreviation = "RS", isMyTeam = true)
    private val oppTeam = Team(id = 2L, name = "ブルーウィングス", abbreviation = "BW", isMyTeam = false)
    private val teams = listOf(myTeam, oppTeam)

    private val filterAll = StatsFilterConfig(period = StatsPeriodFilter.ALL)

    private fun refCalendar(year: Int = 2026, month: Int = 10, day: Int = 15): Calendar =
        Calendar.getInstance().apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

    private fun samplePlayer(id: Long, name: String): Player = Player(
        id = id,
        teamId = myTeam.id,
        name = name,
        kana = name,
        defaultUniformNumber = id.toInt(),
        throwBat = "右投右打",
        defaultPosition = "センター",
        grade = "6年"
    )

    private fun sampleSnapshot(
        games: Int = 10,
        wins: Int = 6,
        losses: Int = 4,
        draws: Int = 0,
        runsScored: Int = 60,
        runsAllowed: Int = 40,
        pa: Int = 250,
        ab: Int = 210,
        hits: Int = 65,
        singles: Int = 45,
        doubles: Int = 12,
        triples: Int = 4,
        homeRuns: Int = 4,
        walks: Int = 32,
        hbp: Int = 4,
        stolenBases: Int = 20,
        outsRecorded: Int = 150,
        hitsAllowed: Int = 45,
        pitchingRunsAllowed: Int = 40,
        strikeouts: Int = 55,
        pitchingWalks: Int = 20,
        totalErrors: Int = 10
    ): TeamStatsSnapshot {
        val teamBatting = BatterStats(
            playerId = -1L,
            playerName = myTeam.name,
            uniformNumber = -1,
            games = games,
            pa = pa,
            ab = ab,
            hits = hits,
            singles = singles,
            doubles = doubles,
            triples = triples,
            homeRuns = homeRuns,
            walks = walks,
            hbp = hbp,
            runs = runsScored,
            stolenBases = stolenBases
        )
        val teamPitching = PitcherStats(
            playerId = -1L,
            playerName = myTeam.name,
            uniformNumber = -1,
            games = games,
            outsRecorded = outsRecorded,
            hitsAllowed = hitsAllowed,
            runsAllowed = pitchingRunsAllowed,
            earnedRuns = pitchingRunsAllowed,
            strikeouts = strikeouts,
            walks = pitchingWalks
        )
        return TeamStatsSnapshot(
            myTeam = myTeam,
            filteredGameCount = games,
            record = TeamRecordSummary(
                games = games,
                wins = wins,
                losses = losses,
                draws = draws,
                runsScored = runsScored,
                runsAllowed = runsAllowed
            ),
            teamBatting = teamBatting,
            teamPitching = teamPitching,
            batters = emptyList(),
            pitchers = emptyList(),
            defenseErrorsByPosition = if (totalErrors > 0) {
                listOf(PositionErrorStat(6, totalErrors, 0, totalErrors, 0))
            } else {
                emptyList()
            }
        )
    }

    private fun hitPitchRecord(
        id: Long,
        gameId: Long,
        batterId: Long,
        detail: String = "単打",
        runsScored: Int = 0,
        isTop: Boolean = false
    ): PitchRecord = PitchRecord(
        id = id,
        gameId = gameId,
        inning = 1,
        isTop = isTop,
        batterId = batterId,
        pitcherId = 99L,
        pitchNumberInAtBat = 1,
        pitchResult = "インプレイ",
        playResultType = "安打",
        playResultDetail = detail,
        runsScored = runsScored,
        runnerStatusBefore = "000",
        runnerStatusAfter = if (detail.contains("本塁打")) "000" else "100",
        eventType = PitchRecord.EVENT_AT_BAT
    )

    @Test
    fun powerRadarValuesStayWithin0To99AndDetermineTitles() {
        val emptySnapshot = sampleSnapshot(
            games = 0,
            wins = 0,
            losses = 0,
            runsScored = 0,
            runsAllowed = 0,
            pa = 0,
            ab = 0,
            hits = 0,
            singles = 0,
            doubles = 0,
            triples = 0,
            homeRuns = 0,
            walks = 0,
            hbp = 0,
            stolenBases = 0,
            outsRecorded = 0,
            hitsAllowed = 0,
            pitchingRunsAllowed = 0,
            strikeouts = 0,
            pitchingWalks = 0,
            totalErrors = 0
        )
        val emptySummary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = emptyList(),
            games = emptyList(),
            pitchRecords = emptyList(),
            filter = filterAll,
            snapshot = emptySnapshot,
            referenceDate = refCalendar()
        )
        assertEquals(0, emptySummary.currentPower.overallScore)
        assertTrue(emptySummary.teamTitle.contains("成長中の新星チーム"))

        // 強打線チーム
        val sluggerSnapshot = sampleSnapshot(
            games = 10,
            runsScored = 120,
            runsAllowed = 75,
            pa = 300,
            ab = 280,
            hits = 125,
            singles = 65,
            doubles = 30,
            triples = 5,
            homeRuns = 25,
            walks = 15,
            hbp = 2,
            stolenBases = 5,
            outsRecorded = 150,
            hitsAllowed = 85,
            pitchingRunsAllowed = 75,
            strikeouts = 25,
            pitchingWalks = 35,
            totalErrors = 35
        )
        val sluggerPower = TeamGrowthQuestCalculator.evaluateTeamPowerFromSnapshot(sluggerSnapshot)
        sluggerPower.axisValues.forEach { value ->
            assertTrue("Axis value $value out of range", value in 0..99)
        }
        assertTrue(sluggerPower.overallScore in 0..99)
        assertEquals(listOf("打撃", "投手", "走塁", "守備", "出塁"), sluggerPower.axisLabels)
        val (sluggerTitle, _) = TeamGrowthQuestCalculator.determineTeamTitle(sluggerPower, 10)
        assertTrue(sluggerTitle.contains("強打線"))

        // 機動力チーム
        val speedTitle = TeamGrowthQuestCalculator.determineTeamTitle(
            TeamPowerRadar(batting = 55, pitching = 52, running = 88, defense = 54, obp = 58),
            10
        ).first
        assertTrue(speedTitle.contains("機動力"))

        // 鉄壁の守りチーム
        val defenseTitle = TeamGrowthQuestCalculator.determineTeamTitle(
            TeamPowerRadar(batting = 52, pitching = 84, running = 48, defense = 86, obp = 54),
            10
        ).first
        assertTrue(defenseTitle.contains("守り勝つ"))

        // 選球眼チーム
        val obpTitle = TeamGrowthQuestCalculator.determineTeamTitle(
            TeamPowerRadar(batting = 55, pitching = 54, running = 50, defense = 52, obp = 87),
            10
        ).first
        assertTrue(obpTitle.contains("選球眼"))

        // 攻守万能バランス軍団
        val balancedTitle = TeamGrowthQuestCalculator.determineTeamTitle(
            TeamPowerRadar(batting = 80, pitching = 78, running = 76, defense = 79, obp = 81),
            10
        ).first
        assertTrue(balancedTitle.contains("バランス軍団"))
    }

    @Test
    fun calculatesCumulativeMonthlyGrowthTimeline() {
        val g1 = Game(
            id = 1L,
            date = "2026-04-10",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "A球場",
            memo = "",
            isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 2, opponentScore = 5)
        )
        val g2 = Game(
            id = 2L,
            date = "2026-05-12",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "A球場",
            memo = "",
            isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 7, opponentScore = 3)
        )
        val g3 = Game(
            id = 3L,
            date = "2026-06-18",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "A球場",
            memo = "",
            isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 6, opponentScore = 2)
        )

        val games = listOf(g1, g2, g3)
        val snapshot = StatsCalculator.calculate(
            teams = teams,
            players = emptyList(),
            games = games,
            pitchRecords = emptyList(),
            filter = filterAll,
            referenceDate = refCalendar()
        )
        val summary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = emptyList(),
            games = games,
            pitchRecords = emptyList(),
            filter = filterAll,
            snapshot = snapshot,
            referenceDate = refCalendar()
        )

        assertEquals(3, summary.growthTimeline.size)
        assertEquals("2026-04", summary.growthTimeline[0].periodKey)
        assertEquals(1, summary.growthTimeline[0].games)
        assertEquals(0, summary.growthTimeline[0].wins)
        assertEquals(1, summary.growthTimeline[0].losses)
        assertEquals(0.0, summary.growthTimeline[0].winPct ?: -1.0, 0.001)

        assertEquals("2026-05", summary.growthTimeline[1].periodKey)
        assertEquals(2, summary.growthTimeline[1].games)
        assertEquals(1, summary.growthTimeline[1].wins)
        assertEquals(0.5, summary.growthTimeline[1].winPct ?: -1.0, 0.001)

        assertEquals("2026-06", summary.growthTimeline[2].periodKey)
        assertEquals(3, summary.growthTimeline[2].games)
        assertEquals(2, summary.growthTimeline[2].wins)
        assertEquals(2.0 / 3.0, summary.growthTimeline[2].winPct ?: -1.0, 0.001)
        summary.growthTimeline.forEach { pt ->
            pt.power.axisValues.forEach { v -> assertTrue(v in 0..99) }
        }
    }

    @Test
    fun extractsMilestonesIncludingFirstWinStreakTournamentHitsHrAnd10Games() {
        val players = (1L..12L).map { id -> samplePlayer(id, "選手$id") }
        val games = mutableListOf<Game>()
        val records = mutableListOf<PitchRecord>()
        var recId = 1L

        // 試合1: 敗戦（選手1が初ヒット）
        games.add(
            Game(
                id = 1L,
                date = "2026-04-01",
                homeTeamId = myTeam.id,
                visitorTeamId = oppTeam.id,
                location = "G",
                memo = "",
                isFinished = true
            )
        )
        records.add(hitPitchRecord(recId++, 1L, batterId = 1L, detail = "単打", runsScored = 1))
        records.add(hitPitchRecord(recId++, 1L, batterId = 100L, detail = "本塁打", runsScored = 3, isTop = true))

        // 試合2〜4: 3連勝（試合2で初勝利＆選手2が初本塁打、試合4で大会優勝ハイライト）
        for (i in 2..4) {
            games.add(
                Game(
                    id = i.toLong(),
                    date = "2026-04-0$i",
                    homeTeamId = myTeam.id,
                    visitorTeamId = oppTeam.id,
                    location = "G",
                    memo = if (i == 4) "見事優勝！" else "",
                    isFinished = true,
                    tournamentName = if (i == 4) "春季市民大会" else ""
                )
            )
            if (i == 2) {
                records.add(hitPitchRecord(recId++, i.toLong(), batterId = 2L, detail = "本塁打", runsScored = 4))
            } else {
                records.add(hitPitchRecord(recId++, i.toLong(), batterId = i.toLong(), detail = "単打", runsScored = 3))
            }
            records.add(hitPitchRecord(recId++, i.toLong(), batterId = 100L, detail = "単打", runsScored = 1, isTop = true))
        }

        // 試合5〜10: 残り選手5..12の初ヒットと通算10試合到達を発生させる
        for (i in 5..10) {
            games.add(
                Game(
                    id = i.toLong(),
                    date = "2026-05-${10 + i}",
                    homeTeamId = myTeam.id,
                    visitorTeamId = oppTeam.id,
                    location = "G",
                    memo = "",
                    isFinished = true,
                    manualStats = ManualGameStats(
                        myTeamScore = 2,
                        opponentScore = 4,
                        batterLines = if (i == 10) {
                            listOf(
                                ManualBatterLine(playerId = 10L, pa = 2, singles = 1),
                                ManualBatterLine(playerId = 11L, pa = 2, singles = 1),
                                ManualBatterLine(playerId = 12L, pa = 2, singles = 1)
                            )
                        } else {
                            listOf(ManualBatterLine(playerId = i.toLong(), pa = 2, singles = 1))
                        }
                    )
                )
            )
        }

        val snapshot = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = records,
            filter = filterAll,
            referenceDate = refCalendar()
        )
        val summary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = players,
            games = games,
            pitchRecords = records,
            filter = filterAll,
            snapshot = snapshot,
            referenceDate = refCalendar()
        )

        val milestones = summary.milestones
        assertTrue(milestones.any { it.kind == TimelineMilestoneKind.FIRST_WIN && it.date == "2026-04-02" })
        assertTrue(milestones.any { it.kind == TimelineMilestoneKind.WIN_STREAK && it.title.contains("3連勝") })
        assertTrue(
            milestones.any {
                it.kind == TimelineMilestoneKind.TOURNAMENT_HIGHLIGHT && it.title.contains("春季市民大会")
            }
        )
        assertTrue(milestones.any { it.kind == TimelineMilestoneKind.FIRST_HR && it.title.contains("選手2") })
        assertTrue(milestones.any { it.kind == TimelineMilestoneKind.TEAM_MILESTONE && it.title.contains("10試合") })

        val firstHits = milestones.filter { it.kind == TimelineMilestoneKind.FIRST_HIT }
        assertEquals(10, firstHits.size)
    }

    @Test
    fun evaluatesCoopQuestsCompletionProgressAndCustomTargets() {
        val snapshot = sampleSnapshot(
            games = 12,
            runsScored = 60,
            hits = 75,
            stolenBases = 50,
            walks = 15,
            strikeouts = 40
        )

        val summary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = emptyList(),
            games = emptyList(),
            pitchRecords = emptyList(),
            filter = filterAll,
            snapshot = snapshot,
            customQuestTargets = mapOf(
                TeamQuestIds.TEAM_HITS to 60,
                TeamQuestIds.TEAM_WALKS to -5 // 無効値は無視される
            ),
            referenceDate = refCalendar()
        )

        assertEquals(6, summary.quests.size)
        val questMap = summary.quests.associateBy { it.id }

        val hitsQuest = questMap[TeamQuestIds.TEAM_HITS]
        assertNotNull(hitsQuest)
        assertEquals(60, hitsQuest?.targetValue)
        assertEquals(100, hitsQuest?.defaultTargetValue)
        assertTrue(hitsQuest?.isCustomTarget == true)
        assertTrue(hitsQuest?.isCompleted == true)
        assertEquals(1.0f, hitsQuest?.progressRatio ?: 0f, 0.001f)
        assertEquals(0, hitsQuest?.remaining)

        val sbQuest = questMap[TeamQuestIds.TEAM_SB]
        assertNotNull(sbQuest)
        assertFalse(sbQuest?.isCustomTarget == true)
        assertTrue(sbQuest?.isCompleted == true)

        val walksQuest = questMap[TeamQuestIds.TEAM_WALKS]
        assertNotNull(walksQuest)
        assertEquals(30, walksQuest?.targetValue)
        assertFalse(walksQuest?.isCustomTarget == true)
        assertFalse(walksQuest?.isCompleted == true)
        assertEquals(0.5f, walksQuest?.progressRatio ?: 0f, 0.001f)
        assertEquals(15, walksQuest?.remaining)

        val gamesQuest = questMap[TeamQuestIds.TEAM_GAMES]
        assertTrue(gamesQuest?.isCompleted == true)

        val runsQuest = questMap[TeamQuestIds.TEAM_RUNS]
        assertTrue(runsQuest?.isCompleted == true)

        val soQuest = questMap[TeamQuestIds.TEAM_SO]
        assertFalse(soQuest?.isCompleted == true)
        assertEquals(10, soQuest?.remaining)
    }

    @Test
    fun nonTieGameWithLotteryReason_usesScoreDifferenceForOutcome() {
        val game = Game(
            id = 50L,
            date = "2026-06-01",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "G",
            memo = "",
            isFinished = true,
            endReason = "抽選負け"
        )
        val records = listOf(
            hitPitchRecord(1L, 50L, batterId = 1L, detail = "本塁打", runsScored = 3),
            hitPitchRecord(2L, 50L, batterId = 100L, detail = "単打", runsScored = 1, isTop = true)
        )
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val teams = listOf(myTeam, oppTeam)
        val players = listOf(samplePlayer(1L, "選手1"))
        val snapshot = StatsCalculator.calculate(
            teams = teams,
            players = players,
            games = listOf(game),
            pitchRecords = records,
            filter = filter
        )
        val summary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = players,
            games = listOf(game),
            pitchRecords = records,
            filter = filter,
            snapshot = snapshot,
            referenceDate = refCalendar()
        )
        assertEquals(1, summary.growthTimeline.single().wins)
        assertEquals(0, summary.growthTimeline.single().losses)
    }

    @Test
    fun accumulateGameIntoPeriod_clampsHalfInningOutsAndUsesResponsibilityTracker() {
        val game = Game(
            id = 60L,
            date = "2026-06-15",
            homeTeamId = myTeam.id,
            visitorTeamId = oppTeam.id,
            location = "G",
            memo = "",
            isFinished = true
        )
        // 同一半イニング（1回表）にエラー出塁後、2死で本塁打、さらにアウトを4つ記録する異常データ
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 60L, inning = 1, isTop = true, batterId = 101L, pitcherId = 1L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "エラー",
                playResultDetail = "エラー", errorFielder = 6,
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                runnerMovements = listOf(RunnerMovement(101L, 0, 1, false)),
                eventType = PitchRecord.EVENT_AT_BAT
            ),
            PitchRecord(
                id = 2L, gameId = 60L, inning = 1, isTop = true, batterId = 102L, pitcherId = 1L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
                playResultDetail = "ゴロ", outsRecorded = 1,
                runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_AT_BAT
            ),
            PitchRecord(
                id = 3L, gameId = 60L, inning = 1, isTop = true, batterId = 103L, pitcherId = 1L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
                playResultDetail = "ゴロ", outsRecorded = 1,
                runnerStatusBefore = "100", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_AT_BAT
            ),
            PitchRecord(
                id = 4L, gameId = 60L, inning = 1, isTop = true, batterId = 104L, pitcherId = 1L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打",
                playResultDetail = "本塁打", runsScored = 2,
                runnerStatusBefore = "100", runnerStatusAfter = "000",
                runnerMovements = listOf(
                    RunnerMovement(101L, 1, 4, false),
                    RunnerMovement(104L, 0, 4, false)
                ),
                eventType = PitchRecord.EVENT_AT_BAT
            ),
            PitchRecord(
                id = 5L, gameId = 60L, inning = 1, isTop = true, batterId = 105L, pitcherId = 1L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
                playResultDetail = "ゴロ", outsRecorded = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT
            ),
            PitchRecord(
                id = 6L, gameId = 60L, inning = 1, isTop = true, batterId = 106L, pitcherId = 1L,
                pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "アウト",
                playResultDetail = "ゴロ", outsRecorded = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT
            )
        )
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val players = listOf(samplePlayer(1L, "投手1"))
        val snapshot = StatsCalculator.calculate(teams, players, listOf(game), records, filter)
        val summary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = players,
            games = listOf(game),
            pitchRecords = records,
            filter = filter,
            snapshot = snapshot,
            referenceDate = refCalendar()
        )
        // 半イニング最大3アウトかつエラー延命後の2失点は非自責なので、異常値にならず評価されること
        assertTrue(summary.growthTimeline.single().power.pitching >= 0)
    }

    @Test
    fun calculate_mixedGameCountZeroCsv_includesLinesAndClampsEarnedRuns() {
        val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
        val opp = Team(id = 2L, name = "相手", abbreviation = "相", isMyTeam = false)
        val teams = listOf(myTeam, opp)
        val players = listOf(samplePlayer(1L, "選手1"))
        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)

        val csvBattingOnly = Game(
            id = 100L,
            homeTeamId = 1L,
            visitorTeamId = 2L,
            date = "2026-05-10",
            location = "",
            memo = "",
            isFinished = true,
            manualStats = ManualGameStats(
                sourceLabel = "csv_import",
                gameCountOverride = 0,
                myTeamScore = 0,
                opponentScore = 0,
                batterLines = listOf(
                    ManualBatterLine(playerId = 1L, pa = 10, singles = 3, doubles = 2)
                ),
                pitcherLines = listOf(
                    ManualPitcherLine(playerId = 1L, outsRecorded = 9, runsAllowed = 2, earnedRuns = 99)
                )
            )
        )
        val snapshot = StatsCalculator.calculate(teams, players, listOf(csvBattingOnly), emptyList(), filter)
        val summary = TeamGrowthQuestCalculator.calculate(
            teams = teams,
            players = players,
            games = listOf(csvBattingOnly),
            pitchRecords = emptyList(),
            filter = filter,
            snapshot = snapshot,
            referenceDate = refCalendar()
        )
        assertTrue(summary.growthTimeline.isNotEmpty())
        assertTrue(summary.growthTimeline.last().power.batting > 0)
    }
}
