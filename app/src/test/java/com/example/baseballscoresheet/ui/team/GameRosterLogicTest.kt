package com.example.baseballscoresheet.ui.team

import com.example.baseballscoresheet.data.BadgeTier
import com.example.baseballscoresheet.data.EvaluatedSpecialBadge
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PositiveConditionState
import com.example.baseballscoresheet.data.SpecialBadgeCategory
import com.example.baseballscoresheet.data.SpecialBadgeDefinition
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TeamSeason
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRosterLogicTest {

    private val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
    private val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)

    private val divisionA = TeamDivision(id = 100L, teamId = 1L, name = "Aチーム", shortName = "A", sortOrder = 1)
    private val divisionB = TeamDivision(id = 200L, teamId = 1L, name = "Bチーム", shortName = "B", sortOrder = 2)

    private val season2026 = TeamSeason(
        id = 10L,
        teamId = 1L,
        name = "2026年度",
        fiscalYear = 2026,
        startYearMonth = "2026-04",
        endYearMonth = "2027-03",
        isCurrent = true
    )

    private val player1 = Player(
        id = 11L,
        teamId = 1L,
        name = "山田 太郎",
        kana = "やまだ たろう",
        defaultUniformNumber = 1,
        throwBat = "右投右打",
        defaultPosition = "ピッチャー,ショート",
        grade = "6年",
        divisionIds = listOf(100L)
    )

    private val playerNoStats = Player(
        id = 12L,
        teamId = 1L,
        name = "鈴木 一郎",
        kana = "すずき いちろう",
        defaultUniformNumber = 25,
        throwBat = "右投左打",
        defaultPosition = "レフト",
        grade = "4年",
        divisionIds = listOf(200L)
    )

    private fun refDate2026Aug(): Calendar = Calendar.getInstance().apply {
        set(2026, Calendar.AUGUST, 15, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun manualBatterGame(
        id: Long,
        date: String,
        playerId: Long,
        pa: Int,
        singles: Int = 0,
        doubles: Int = 0,
        homeRuns: Int = 0,
        walks: Int = 0,
        divisionId: Long? = null
    ): Game = Game(
        id = id,
        date = date,
        homeTeamId = myTeam.id,
        visitorTeamId = oppTeam.id,
        location = "",
        memo = "",
        isFinished = true,
        divisionId = divisionId,
        manualStats = ManualGameStats(
            myTeamScore = 5,
            opponentScore = 2,
            batterLines = listOf(
                ManualBatterLine(
                    playerId = playerId,
                    gamesPlayed = 1,
                    pa = pa,
                    walks = walks,
                    singles = singles,
                    doubles = doubles,
                    homeRuns = homeRuns
                )
            )
        )
    )

    @Test
    fun selectedSeasonVsAllTimeScopeFiltersGamesProperly() {
        val oldGame = manualBatterGame(
            id = 1L,
            date = "2025-07-01",
            playerId = player1.id,
            pa = 5,
            singles = 2,
            doubles = 1,
            homeRuns = 2
        )
        val currentGame = manualBatterGame(
            id = 2L,
            date = "2026-06-10",
            playerId = player1.id,
            pa = 4,
            singles = 0
        )

        val seasonCards = GameRosterLogic.buildRosterCards(
            players = listOf(player1),
            allTeamPlayers = listOf(player1),
            teams = listOf(myTeam, oppTeam),
            games = listOf(oldGame, currentGame),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA, divisionB),
            selectedSeason = season2026,
            selectedDivisionId = null,
            scope = RosterStatsScope.SELECTED_SEASON,
            referenceDate = refDate2026Aug()
        )

        val allTimeCards = GameRosterLogic.buildRosterCards(
            players = listOf(player1),
            allTeamPlayers = listOf(player1),
            teams = listOf(myTeam, oppTeam),
            games = listOf(oldGame, currentGame),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA, divisionB),
            selectedSeason = season2026,
            selectedDivisionId = null,
            scope = RosterStatsScope.ALL_TIME,
            referenceDate = refDate2026Aug()
        )

        assertEquals(1, seasonCards.size)
        assertEquals(1, allTimeCards.size)
        assertTrue(
            "通算の方が2025年の長打・安打を含みパワーが高くなるはず",
            allTimeCards.first().profile.radar.power > seasonCards.first().profile.radar.power
        )
        assertEquals(listOf("A"), seasonCards.first().divisionLabels)
    }

    @Test
    fun divisionFilterAffectsAbilityCalculation() {
        val divAGame = manualBatterGame(
            id = 1L,
            date = "2026-05-01",
            playerId = player1.id,
            pa = 5,
            singles = 3,
            homeRuns = 2,
            divisionId = divisionA.id
        )
        val divBGame = manualBatterGame(
            id = 2L,
            date = "2026-05-02",
            playerId = player1.id,
            pa = 5,
            singles = 0,
            divisionId = divisionB.id
        )

        val cardsDivA = GameRosterLogic.buildRosterCards(
            players = listOf(player1),
            allTeamPlayers = listOf(player1),
            teams = listOf(myTeam, oppTeam),
            games = listOf(divAGame, divBGame),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA, divisionB),
            selectedSeason = season2026,
            selectedDivisionId = divisionA.id,
            scope = RosterStatsScope.SELECTED_SEASON,
            referenceDate = refDate2026Aug()
        )

        val cardsDivB = GameRosterLogic.buildRosterCards(
            players = listOf(player1),
            allTeamPlayers = listOf(player1),
            teams = listOf(myTeam, oppTeam),
            games = listOf(divAGame, divBGame),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA, divisionB),
            selectedSeason = season2026,
            selectedDivisionId = divisionB.id,
            scope = RosterStatsScope.SELECTED_SEASON,
            referenceDate = refDate2026Aug()
        )

        assertTrue(
            "部門Aフィルタ時は高打撃成績が反映されミートが高くなるはず",
            cardsDivA.first().profile.radar.contact > cardsDivB.first().profile.radar.contact
        )
    }

    @Test
    fun conditionRemainsNonNegativeEvenWhenRecentPerformanceDrops() {
        // 序盤は好調、直近5試合は無安打（下降トレンド）
        val games = buildList {
            for (i in 1..6) {
                add(
                    manualBatterGame(
                        id = i.toLong(),
                        date = "2026-04-%02d".format(java.util.Locale.US, i),
                        playerId = player1.id,
                        pa = 4,
                        singles = 3,
                        doubles = 1
                    )
                )
            }
            for (i in 7..11) {
                add(
                    manualBatterGame(
                        id = i.toLong(),
                        date = "2026-05-%02d".format(java.util.Locale.US, i),
                        playerId = player1.id,
                        pa = 4,
                        singles = 0
                    )
                )
            }
        }

        val cards = GameRosterLogic.buildRosterCards(
            players = listOf(player1),
            allTeamPlayers = listOf(player1),
            teams = listOf(myTeam, oppTeam),
            games = games,
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA),
            selectedSeason = season2026,
            selectedDivisionId = null,
            scope = RosterStatsScope.ALL_TIME,
            referenceDate = refDate2026Aug()
        )

        assertEquals(PositiveConditionState.NORMAL, cards.first().condition)
    }

    @Test
    fun conditionBecomesRedHotOnStrongRecentSurge() {
        // 序盤は低打率、直近5試合で急上昇
        val games = buildList {
            for (i in 1..6) {
                add(
                    manualBatterGame(
                        id = i.toLong(),
                        date = "2026-04-%02d".format(java.util.Locale.US, i),
                        playerId = player1.id,
                        pa = 4,
                        singles = 0
                    )
                )
            }
            for (i in 7..11) {
                add(
                    manualBatterGame(
                        id = i.toLong(),
                        date = "2026-05-%02d".format(java.util.Locale.US, i),
                        playerId = player1.id,
                        pa = 4,
                        singles = 2,
                        doubles = 1
                    )
                )
            }
        }

        val cards = GameRosterLogic.buildRosterCards(
            players = listOf(player1),
            allTeamPlayers = listOf(player1),
            teams = listOf(myTeam, oppTeam),
            games = games,
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA),
            selectedSeason = season2026,
            selectedDivisionId = null,
            scope = RosterStatsScope.ALL_TIME,
            referenceDate = refDate2026Aug()
        )

        assertEquals(PositiveConditionState.RED_HOT, cards.first().condition)
    }

    @Test
    fun selectFeaturedBadgesPrioritizesGoldSilverBronzeAndLimitsToThree() {
        fun dummyBadge(id: String, name: String, tier: BadgeTier, unlocked: Boolean = true): EvaluatedSpecialBadge {
            val def = SpecialBadgeDefinition(
                id = id,
                name = name,
                category = SpecialBadgeCategory.BATTING,
                tier = tier,
                description = "",
                conditionSummary = "",
                targetValue = 1.0,
                unit = "",
                evaluator = { 1.0 }
            )
            return EvaluatedSpecialBadge(
                definition = def,
                isUnlocked = unlocked,
                currentValue = 1.0,
                progressRatio = if (unlocked) 1f else 0.5f,
                nextHint = null
            )
        }

        val badges = listOf(
            dummyBadge("b1", "銅バッジ1", BadgeTier.BRONZE),
            dummyBadge("s1", "銀バッジ1", BadgeTier.SILVER),
            dummyBadge("g1", "金バッジ1", BadgeTier.GOLD),
            dummyBadge("g2", "金バッジ2", BadgeTier.GOLD, unlocked = false),
            dummyBadge("s2", "銀バッジ2", BadgeTier.SILVER),
            dummyBadge("b2", "銅バッジ2", BadgeTier.BRONZE)
        )

        val featured = GameRosterLogic.selectFeaturedBadges(badges)

        assertEquals(3, featured.size)
        assertEquals(BadgeTier.GOLD, featured[0].definition.tier)
        assertEquals(BadgeTier.SILVER, featured[1].definition.tier)
        assertEquals(BadgeTier.SILVER, featured[2].definition.tier)
        assertTrue(featured.all { it.isUnlocked })
    }

    @Test
    fun playerWithZeroStatsBuildsFallbackCardWithoutCrashing() {
        val cards = GameRosterLogic.buildRosterCards(
            players = listOf(playerNoStats),
            allTeamPlayers = emptyList(),
            teams = emptyList(),
            games = emptyList(),
            pitchRecords = emptyList(),
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            teamDivisions = listOf(divisionA, divisionB),
            selectedSeason = season2026,
            selectedDivisionId = null,
            scope = RosterStatsScope.SELECTED_SEASON,
            referenceDate = refDate2026Aug()
        )

        assertEquals(1, cards.size)
        val card = cards.first()
        assertEquals(playerNoStats.id, card.player.id)
        assertNotNull(card.profile)
        assertTrue(card.profile.radar.overallScore in 0..99)
        assertEquals(PositiveConditionState.NORMAL, card.condition)
        assertEquals(listOf("B"), card.divisionLabels)
    }
}
