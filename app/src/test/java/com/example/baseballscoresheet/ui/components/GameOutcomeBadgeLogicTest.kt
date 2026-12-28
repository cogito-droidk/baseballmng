package com.example.baseballscoresheet.ui.components

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameOutcome
import com.example.baseballscoresheet.data.ManualGameStats
import com.example.baseballscoresheet.data.PitchRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOutcomeBadgeLogicTest {

    private fun sampleGame(
        id: Long = 1L,
        homeTeamId: Long = 10L,
        visitorTeamId: Long = 20L,
        isFinished: Boolean = true,
        endReason: String = "",
        manualStats: ManualGameStats? = null
    ): Game = Game(
        id = id,
        date = "2026-05-10",
        homeTeamId = homeTeamId,
        visitorTeamId = visitorTeamId,
        location = "河川敷グラウンド",
        memo = "",
        isFinished = isFinished,
        endReason = endReason,
        manualStats = manualStats
    )

    private fun runRecord(
        id: Long,
        gameId: Long = 1L,
        isTop: Boolean,
        runsScored: Int
    ): PitchRecord = PitchRecord(
        id = id,
        gameId = gameId,
        inning = 1,
        isTop = isTop,
        batterId = 100L,
        pitcherId = 200L,
        pitchNumberInAtBat = 1,
        pitchResult = "インプレイ",
        runsScored = runsScored,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000"
    )

    @Test
    fun fromOutcome_mapsAllOutcomesToExpectedBadges() {
        assertEquals(GameResultBadgeType.WIN, GameOutcomeBadgeLogic.fromOutcome(GameOutcome.WIN))
        assertEquals(GameResultBadgeType.LOSS, GameOutcomeBadgeLogic.fromOutcome(GameOutcome.LOSS))
        assertEquals(GameResultBadgeType.DRAW, GameOutcomeBadgeLogic.fromOutcome(GameOutcome.DRAW))

        assertEquals("○勝", GameResultBadgeType.WIN.displayText)
        assertEquals("×負", GameResultBadgeType.LOSS.displayText)
        assertEquals("△分", GameResultBadgeType.DRAW.displayText)
        assertEquals("進行中", GameResultBadgeType.IN_PROGRESS.displayText)
        assertEquals("終了", GameResultBadgeType.FINISHED_NEUTRAL.displayText)
    }

    @Test
    fun resolveOutcome_handlesScoresAndLotteryEndReasons() {
        assertEquals(GameResultBadgeType.WIN, GameOutcomeBadgeLogic.resolveOutcome(5, 2))
        assertEquals(GameResultBadgeType.LOSS, GameOutcomeBadgeLogic.resolveOutcome(1, 4))
        assertEquals(GameResultBadgeType.DRAW, GameOutcomeBadgeLogic.resolveOutcome(3, 3))
        assertEquals(GameResultBadgeType.WIN, GameOutcomeBadgeLogic.resolveOutcome(3, 3, "抽選勝ち"))
        assertEquals(GameResultBadgeType.LOSS, GameOutcomeBadgeLogic.resolveOutcome(3, 3, "抽選負け"))
        // スコア差がある場合は抽選理由よりスコアを優先
        assertEquals(GameResultBadgeType.WIN, GameOutcomeBadgeLogic.resolveOutcome(4, 3, "抽選負け"))
        assertEquals(GameResultBadgeType.LOSS, GameOutcomeBadgeLogic.resolveOutcome(2, 3, "抽選勝ち"))
    }

    @Test
    fun resolveForGame_inProgressGameReturnsInProgressEvenWithScoreDiff() {
        val game = sampleGame(homeTeamId = 10L, visitorTeamId = 20L, isFinished = false)
        val records = listOf(
            runRecord(1L, isTop = false, runsScored = 3),
            runRecord(2L, isTop = true, runsScored = 1)
        )

        val summary = GameOutcomeBadgeLogic.resolveForGame(game, records, myTeamId = 10L)
        assertEquals(GameResultBadgeType.IN_PROGRESS, summary.badgeType)
        assertEquals(1, summary.visitorScore)
        assertEquals(3, summary.homeScore)
        assertEquals(3, summary.myTeamScore)
        assertEquals(1, summary.opponentScore)
        assertEquals("1 - 3", GameOutcomeBadgeLogic.formatScoreText(summary))
    }

    @Test
    fun resolveForGame_flipsPerspectiveBetweenHomeAndVisitorMyTeam() {
        val game = sampleGame(homeTeamId = 10L, visitorTeamId = 20L, isFinished = true)
        val records = listOf(
            runRecord(1L, isTop = true, runsScored = 5),   // visitor
            runRecord(2L, isTop = false, runsScored = 2)   // home
        )

        // 自チームがホーム(10L): 2-5で負け
        val homePerspective = GameOutcomeBadgeLogic.resolveForGame(game, records, myTeamId = 10L)
        assertEquals(GameResultBadgeType.LOSS, homePerspective.badgeType)
        assertEquals(2, homePerspective.myTeamScore)
        assertEquals(5, homePerspective.opponentScore)

        // 自チームがビジター(20L): 5-2で勝ち
        val visitorPerspective = GameOutcomeBadgeLogic.resolveForGame(game, records, myTeamId = 20L)
        assertEquals(GameResultBadgeType.WIN, visitorPerspective.badgeType)
        assertEquals(5, visitorPerspective.myTeamScore)
        assertEquals(2, visitorPerspective.opponentScore)
    }

    @Test
    fun resolveForGame_returnsFinishedNeutralWhenMyTeamNotParticipating() {
        val game = sampleGame(homeTeamId = 10L, visitorTeamId = 20L, isFinished = true)
        val records = listOf(runRecord(1L, isTop = true, runsScored = 4))

        val neutralNull = GameOutcomeBadgeLogic.resolveForGame(game, records, myTeamId = null)
        assertEquals(GameResultBadgeType.FINISHED_NEUTRAL, neutralNull.badgeType)
        assertNull(neutralNull.myTeamScore)
        assertNull(neutralNull.opponentScore)

        val neutralOther = GameOutcomeBadgeLogic.resolveForGame(game, records, myTeamId = 99L)
        assertEquals(GameResultBadgeType.FINISHED_NEUTRAL, neutralOther.badgeType)
        assertEquals(4, neutralOther.visitorScore)
        assertEquals(0, neutralOther.homeScore)
    }

    @Test
    fun resolveForGame_returnsFinishedNeutralForIntrasquadGame() {
        val game = sampleGame(homeTeamId = 10L, visitorTeamId = 10L, isFinished = true)
        val records = listOf(runRecord(1L, isTop = true, runsScored = 3))
        val summary = GameOutcomeBadgeLogic.resolveForGame(game, records, myTeamId = 10L)
        assertEquals(GameResultBadgeType.FINISHED_NEUTRAL, summary.badgeType)
        assertNull(summary.myTeamScore)
        assertNull(summary.opponentScore)
        assertEquals(3, summary.visitorScore)
        assertEquals(0, summary.homeScore)
    }

    @Test
    fun resolveForGame_handlesManualStatsAndOverrides() {
        val manualWin = sampleGame(
            homeTeamId = 10L,
            visitorTeamId = 20L,
            isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 7, opponentScore = 2)
        )
        val winSummary = GameOutcomeBadgeLogic.resolveForGame(manualWin, emptyList(), myTeamId = 10L)
        assertEquals(GameResultBadgeType.WIN, winSummary.badgeType)
        assertEquals(2, winSummary.visitorScore)
        assertEquals(7, winSummary.homeScore)

        val manualOverrideLoss = sampleGame(
            homeTeamId = 10L,
            visitorTeamId = 20L,
            isFinished = true,
            manualStats = ManualGameStats(myTeamScore = 3, opponentScore = 3, lossesOverride = 1)
        )
        val overrideSummary = GameOutcomeBadgeLogic.resolveForGame(manualOverrideLoss, emptyList(), myTeamId = 10L)
        assertEquals(GameResultBadgeType.LOSS, overrideSummary.badgeType)
    }

    @Test
    fun buildGameScoreSummaries_isolatesRecordsPerGameAndIgnoresNegativeRuns() {
        val g1 = sampleGame(id = 1L, homeTeamId = 10L, visitorTeamId = 20L, isFinished = true)
        val g2 = sampleGame(id = 2L, homeTeamId = 20L, visitorTeamId = 10L, isFinished = true, endReason = "抽選勝ち")
        val records = listOf(
            runRecord(1L, gameId = 1L, isTop = false, runsScored = 3),
            runRecord(2L, gameId = 1L, isTop = true, runsScored = -2), // 異常な負値は無視
            runRecord(3L, gameId = 2L, isTop = true, runsScored = 2),
            runRecord(4L, gameId = 2L, isTop = false, runsScored = 2)
        )

        val summaries = GameOutcomeBadgeLogic.buildGameScoreSummaries(
            games = listOf(g1, g2),
            pitchRecords = records,
            myTeamId = 10L
        )
        assertEquals(2, summaries.size)
        assertEquals(GameResultBadgeType.WIN, summaries[1L]?.badgeType)
        assertEquals("0 - 3", GameOutcomeBadgeLogic.formatScoreText(summaries.getValue(1L)))
        assertEquals(GameResultBadgeType.WIN, summaries[2L]?.badgeType)
        assertEquals("2 - 2", GameOutcomeBadgeLogic.formatScoreText(summaries.getValue(2L)))
    }

    @Test
    fun semanticPalettes_meetWcagAaContrastInBothLightAndDarkThemes() {
        val semanticTypes = listOf(
            GameResultBadgeType.WIN,
            GameResultBadgeType.LOSS,
            GameResultBadgeType.DRAW,
            GameResultBadgeType.IN_PROGRESS
        )
        for (isDark in listOf(false, true)) {
            for (type in semanticTypes) {
                val palette = requireNotNull(GameOutcomeBadgeLogic.resolveSemanticPalette(type, isDark)) {
                    "Palette should exist for $type (isDark=$isDark)"
                }
                val ratio = GameOutcomeBadgeLogic.contrastRatio(
                    foreground = palette.contentColor,
                    background = palette.containerColor
                )
                assertTrue(
                    "Contrast ratio for $type (isDark=$isDark) must be >= 4.5, was $ratio",
                    ratio >= 4.5
                )
            }
        }
        assertNull(GameOutcomeBadgeLogic.resolveSemanticPalette(GameResultBadgeType.FINISHED_NEUTRAL, false))
        assertNull(GameOutcomeBadgeLogic.resolveSemanticPalette(GameResultBadgeType.FINISHED_NEUTRAL, true))
    }
}
