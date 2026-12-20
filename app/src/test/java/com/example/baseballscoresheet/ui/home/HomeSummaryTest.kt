package com.example.baseballscoresheet.ui.home

import com.example.baseballscoresheet.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSummaryTest {

    @Test
    fun buildHomeSummary_aggregatesCountsAndLatestDates() {
        val teams = listOf(
            Team(id = 1L, name = "グリーンズ", abbreviation = "GRN", isMyTeam = true),
            Team(id = 2L, name = "対戦チーム", abbreviation = "OPP", isMyTeam = false)
        )
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "田中", kana = "たなか", defaultUniformNumber = 1, throwBat = "右投右打"),
            Player(id = 2L, teamId = 1L, name = "佐藤", kana = "さとう", defaultUniformNumber = 2, throwBat = "右投左打"),
            Player(id = 3L, teamId = 1L, name = "仮選手", kana = "かり", defaultUniformNumber = 99, throwBat = "右投右打", isTemporary = true),
            Player(id = 4L, teamId = 2L, name = "相手選手", kana = "あいて", defaultUniformNumber = 10, throwBat = "右投右打")
        )
        val coaches = listOf(
            Coach(id = 1L, teamId = 1L, name = "監督A", role = "監督"),
            Coach(id = 2L, teamId = 2L, name = "相手監督", role = "監督")
        )
        val games = listOf(
            Game(id = 1L, date = "2026-11-10", homeTeamId = 1L, visitorTeamId = 2L, location = "", memo = "", isFinished = true),
            Game(id = 2L, date = "2026-11-28", homeTeamId = 1L, visitorTeamId = 2L, location = "", memo = "", isFinished = false)
        )
        val practicePlans = listOf(
            PracticePlan(id = 1L, teamId = 1L, date = "2026-11-20", title = "午前練習"),
            PracticePlan(id = 2L, teamId = 1L, date = "2026-12-06", title = "1日練習")
        )
        val lineupPlans = listOf(
            LineupPlan(id = 1L, teamId = 1L, date = "2026-11-28", title = "A案", createdAt = 1L)
        )
        val drillNotes = listOf(
            DrillNote(id = 1L, title = "トスバッティング"),
            DrillNote(id = 2L, title = "シートノック")
        )

        val summary = buildHomeSummary(
            teams = teams,
            players = players,
            coaches = coaches,
            games = games,
            umpireState = null,
            practicePlans = practicePlans,
            lineupPlans = lineupPlans,
            drillNotes = drillNotes
        )

        assertEquals("グリーンズ", summary.teamName)
        assertEquals(2, summary.playerCount)
        assertEquals(1, summary.coachCount)
        assertEquals(2, summary.totalGames)
        assertEquals(1, summary.activeGameCount)
        assertEquals("2026-11-28", summary.latestGameDate)
        assertNull(summary.umpireInProgressLabel)
        assertEquals(2, summary.practicePlanCount)
        assertEquals("2026-12-06", summary.latestPracticeDate)
        assertEquals(1, summary.lineupPlanCount)
        assertEquals(2, summary.drillNoteCount)
    }

    @Test
    fun buildHomeSummary_showsUmpireProgressOnlyWhenActive() {
        val initialUmpire = UmpireSavedState(
            strikes = 0, balls = 0, outs = 0, batterNumber = 1,
            isTopInning = true, isHomeBattingFirst = false,
            visitorPitchers = emptyList(), visitorCurrentPitcherIndex = 0,
            homePitchers = emptyList(), homeCurrentPitcherIndex = 0,
            visitorInningScores = listOf(0), homeInningScores = listOf(0),
            inning = 1, isVibrationEnabled = true, changeRuleText = "",
            isMuted = false, pitchLimit1 = 50, pitchLimit2 = 70,
            maxInnings = 7, durationMinutes = 90,
            startTimeHour = null, startTimeMinute = null, isLocked = false,
            history = emptyList()
        )

        val idleSummary = buildHomeSummary(
            emptyList(), emptyList(), emptyList(), emptyList(),
            initialUmpire, emptyList(), emptyList(), emptyList()
        )
        assertNull(idleSummary.umpireInProgressLabel)

        val activeSummary = buildHomeSummary(
            emptyList(), emptyList(), emptyList(), emptyList(),
            initialUmpire.copy(inning = 3, isTopInning = false),
            emptyList(), emptyList(), emptyList()
        )
        assertEquals("3回裏 進行中", activeSummary.umpireInProgressLabel)
    }

    @Test
    fun buildHomeSummary_excludesManualStatsFromScoreGamesAndShowsIndividualStatsSummary() {
        val teams = listOf(
            Team(id = 1L, name = "グリーンズ", abbreviation = "GRN", isMyTeam = true),
            Team(id = 2L, name = "CSV取り込み", abbreviation = "CSV", isMyTeam = false)
        )
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "田中", kana = "たなか", defaultUniformNumber = 1, throwBat = "右投右打")
        )
        val csvGame = Game(
            id = 100L,
            date = "2026-12-01",
            homeTeamId = 1L,
            visitorTeamId = 2L,
            location = "",
            memo = "Notion通算取り込み",
            isFinished = true,
            manualStats = ManualGameStats(
                batterLines = listOf(
                    ManualBatterLine(playerId = 1L, gamesPlayed = 5, pa = 10, singles = 4)
                ),
                sourceLabel = "csv_import",
                gameCountOverride = 0
            )
        )

        assertFalse(csvGame.isScoreSheetGame)

        val summary = buildHomeSummary(
            teams = teams,
            players = players,
            coaches = emptyList(),
            games = listOf(csvGame),
            umpireState = null,
            practicePlans = emptyList(),
            lineupPlans = emptyList(),
            drillNotes = emptyList(),
            appSettings = AppSettings(defaultStatsPeriod = StatsPeriodFilter.ALL.name)
        )

        // スコア記録件数・最新試合日には含まれない
        assertEquals(0, summary.totalGames)
        assertEquals(0, summary.activeGameCount)
        assertNull(summary.latestGameDate)

        // 個人成績のみ登録されている場合でもチーム成績サマリーが表示される
        val statsText = summary.statsSummaryText
        assertNotNull(statsText)
        assertTrue(statsText!!.contains("打率 .400"))
        assertTrue(statsText.contains("打撃1名"))
    }

    @Test
    fun shouldShowInitialSetupGuide_isTrueOnlyWhenNoPlayersAndNoGames() {
        val emptySummary = buildHomeSummary(
            teams = emptyList(),
            players = emptyList(),
            coaches = emptyList(),
            games = emptyList(),
            umpireState = null,
            practicePlans = emptyList(),
            lineupPlans = emptyList(),
            drillNotes = emptyList()
        )
        assertTrue(emptySummary.shouldShowInitialSetupGuide)

        val withPlayer = emptySummary.copy(playerCount = 1)
        assertFalse(withPlayer.shouldShowInitialSetupGuide)

        val withGame = emptySummary.copy(totalGames = 1)
        assertFalse(withGame.shouldShowInitialSetupGuide)
    }

    @Test
    fun buildHomeSummary_thisFiscalYearMatchesStatsCalculatorWithCurrentSeasonPeriod() {
        val teams = listOf(
            Team(id = 1L, name = "グリーンズ", abbreviation = "GRN", isMyTeam = true),
            Team(id = 2L, name = "対戦チーム", abbreviation = "OPP", isMyTeam = false)
        )
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "田中", kana = "たなか", defaultUniformNumber = 1, throwBat = "右投右打")
        )
        val currentSeason = TeamSeason(
            id = 10L,
            teamId = 1L,
            name = "2026年シーズン",
            fiscalYear = 2026,
            startYearMonth = "2026-01",
            endYearMonth = "2026-12",
            isCurrent = true
        )
        val games = listOf(
            // 従来の4月〜翌3月では除外される2月の試合
            Game(
                id = 1L,
                date = "2026-02-15",
                homeTeamId = 1L,
                visitorTeamId = 2L,
                location = "",
                memo = "",
                isFinished = true,
                manualStats = ManualGameStats(
                    myTeamScore = 5,
                    opponentScore = 2,
                    batterLines = listOf(ManualBatterLine(playerId = 1L, pa = 2, singles = 1))
                )
            ),
            // 終了月 2026-12 の試合
            Game(
                id = 2L,
                date = "2026-12-20",
                homeTeamId = 1L,
                visitorTeamId = 2L,
                location = "",
                memo = "",
                isFinished = true,
                manualStats = ManualGameStats(
                    myTeamScore = 3,
                    opponentScore = 1,
                    batterLines = listOf(ManualBatterLine(playerId = 1L, pa = 2, singles = 1))
                )
            )
        )

        val summary = buildHomeSummary(
            teams = teams,
            players = players,
            coaches = emptyList(),
            games = games,
            umpireState = null,
            practicePlans = emptyList(),
            lineupPlans = emptyList(),
            drillNotes = emptyList(),
            appSettings = AppSettings(defaultStatsPeriod = StatsPeriodFilter.THIS_FISCAL_YEAR.name),
            teamSeasons = listOf(currentSeason)
        )

        val statsText = summary.statsSummaryText
        assertNotNull(statsText)
        assertTrue(statsText.orEmpty().contains("2勝0敗"))
        assertTrue(statsText.orEmpty().contains("打率 .500"))
    }
}
