package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitchingResponsibilityTracker
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.TournamentTieBreakerDefault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TieBreakerConsistencyTest {

    private fun buildOrder(size: Int = 9): List<GameLineup> {
        return (1..size).map { order ->
            GameLineup(
                gameId = 1L,
                teamId = 10L,
                playerId = 100L + order,
                battingOrder = order,
                position = "野手",
                isStarter = true
            )
        }
    }

    @Test
    fun noOutFirstSecond_wrapsAroundBattingOrder() {
        val order = buildOrder(9)
        // 1番打者(index 0)から開始 -> 2塁=8番(108), 1塁=9番(109)
        val movements = TieBreakerGuideLogic.buildRunnerMovements(
            preset = TieBreakerPreset.NO_OUT_FIRST_SECOND,
            activeOrder = order,
            currentBatterIndex = 0
        )
        assertEquals(2, movements.size)
        assertEquals(2, movements[0].toBase)
        assertEquals(108L, movements[0].playerId)
        assertEquals(1, movements[1].toBase)
        assertEquals(109L, movements[1].playerId)
        assertTrue(movements.all { it.cause == "TB" && it.isTieBreakerRunner })
    }

    @Test
    fun oneOutBasesLoaded_wrapsAroundBattingOrder() {
        val order = buildOrder(9)
        // 2番打者(index 1)から開始 -> 3塁=8番(108), 2塁=9番(109), 1塁=1番(101)
        val movements = TieBreakerGuideLogic.buildRunnerMovements(
            preset = TieBreakerPreset.ONE_OUT_BASES_LOADED,
            activeOrder = order,
            currentBatterIndex = 1
        )
        assertEquals(3, movements.size)
        assertEquals(listOf(3, 2, 1), movements.map { it.toBase })
        assertEquals(listOf(108L, 109L, 101L), movements.map { it.playerId })
        assertTrue(movements.all { PlayClassification.isTieBreakerRunnerMovement(it) })
    }

    @Test
    fun customOrderStart_placesRunnersBeforeSelectedBatter() {
        val order = buildOrder(9)
        // 現在index 0だが、任意で5番打者(index 4)から開始 -> 2塁=3番(103), 1塁=4番(104)
        val movements = TieBreakerGuideLogic.buildRunnerMovements(
            preset = TieBreakerPreset.CUSTOM_ORDER,
            activeOrder = order,
            currentBatterIndex = 0,
            customStartBatterIndex = 4
        )
        assertEquals(2, movements.size)
        assertEquals(listOf(103L, 104L), movements.map { it.playerId })
    }

    @Test
    fun tournamentDefault_mapsToExpectedPreset() {
        assertEquals(
            TieBreakerPreset.ONE_OUT_BASES_LOADED,
            TieBreakerGuideLogic.defaultPresetForTournament(TournamentTieBreakerDefault.ONE_OUT_BASES_LOADED)
        )
        assertEquals(
            TieBreakerPreset.NO_OUT_FIRST_SECOND,
            TieBreakerGuideLogic.defaultPresetForTournament(TournamentTieBreakerDefault.NO_OUT_FIRST_SECOND)
        )
        assertEquals(
            TieBreakerPreset.NO_OUT_FIRST_SECOND,
            TieBreakerGuideLogic.defaultPresetForTournament(TournamentTieBreakerDefault.NONE)
        )
    }

    @Test
    fun autoPromptRegulationTie_checksInningTieAndProgress() {
        assertTrue(
            TieBreakerGuideLogic.shouldAutoPromptRegulationTie(
                inning = 7,
                isTop = true,
                outs = 0,
                hasAnyRunner = false,
                visitorRuns = 3,
                homeRuns = 3,
                maxInnings = 6,
                alreadyPromptedInnings = emptySet(),
                pitchRecordsInCurrentHalf = emptyList()
            )
        )
        // 同点でない場合は出さない
        assertFalse(
            TieBreakerGuideLogic.shouldAutoPromptRegulationTie(
                inning = 7,
                isTop = true,
                outs = 0,
                hasAnyRunner = false,
                visitorRuns = 4,
                homeRuns = 3,
                maxInnings = 6,
                alreadyPromptedInnings = emptySet(),
                pitchRecordsInCurrentHalf = emptyList()
            )
        )
        // 既に案内済みのイニングは出さない
        assertFalse(
            TieBreakerGuideLogic.shouldAutoPromptRegulationTie(
                inning = 7,
                isTop = true,
                outs = 0,
                hasAnyRunner = false,
                visitorRuns = 3,
                homeRuns = 3,
                maxInnings = 6,
                alreadyPromptedInnings = setOf(7),
                pitchRecordsInCurrentHalf = emptyList()
            )
        )
    }

    @Test
    fun tieBreakerRunnersAreUnearned_whileBatterHomeRunIsEarned() {
        val order = buildOrder(9)
        val movements = TieBreakerGuideLogic.buildRunnerMovements(
            preset = TieBreakerPreset.NO_OUT_FIRST_SECOND,
            activeOrder = order,
            currentBatterIndex = 0
        )
        val tbRecord = TieBreakerGuideLogic.buildTieBreakerPitchRecord(
            id = 1L,
            gameId = 1L,
            inning = 7,
            isTop = true,
            batterId = 101L,
            pitcherId = 900L,
            battingOrderNumber = 1,
            preset = TieBreakerPreset.NO_OUT_FIRST_SECOND,
            movements = movements
        )

        val tracker = PitchingResponsibilityTracker()
        tracker.reset()
        tracker.processPlay(tbRecord)

        // 1番打者(101)が3ラン本塁打: 2塁(108)・1塁(109)は非自責、打者(101)のみ自責
        val hrRecord = PitchRecord(
            id = 2L,
            gameId = 1L,
            inning = 7,
            isTop = true,
            batterId = 101L,
            pitcherId = 900L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "本塁打",
            outsBefore = 0,
            outsRecorded = 0,
            rbi = 3,
            runsScored = 3,
            runnerStatusBefore = "110",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(playerId = 108L, fromBase = 2, toBase = 4, cause = "HR"),
                RunnerMovement(playerId = 109L, fromBase = 1, toBase = 4, cause = "HR"),
                RunnerMovement(playerId = 101L, fromBase = 0, toBase = 4, cause = "HR")
            ),
            isEarnedRun = true
        )
        val result = tracker.processPlay(hrRecord)
        val totalRunsAllowed = result.runAttributions.sumOf { it.runsAllowed }
        val totalEarnedRuns = result.runAttributions.sumOf { it.earnedRuns }

        assertEquals("失点は3点", 3, totalRunsAllowed)
        assertEquals("TB走者2名は非自責、打者1名のみ自責点", 1, totalEarnedRuns)
    }

    @Test
    fun oneOutBasesLoaded_setsTrackerOutsToOne() {
        val order = buildOrder(9)
        val movements = TieBreakerGuideLogic.buildRunnerMovements(
            preset = TieBreakerPreset.ONE_OUT_BASES_LOADED,
            activeOrder = order,
            currentBatterIndex = 0
        )
        val tbRecord = TieBreakerGuideLogic.buildTieBreakerPitchRecord(
            id = 1L,
            gameId = 1L,
            inning = 7,
            isTop = true,
            batterId = 101L,
            pitcherId = 900L,
            battingOrderNumber = 1,
            preset = TieBreakerPreset.ONE_OUT_BASES_LOADED,
            movements = movements
        )
        val tracker = PitchingResponsibilityTracker()
        tracker.reset()
        tracker.processPlay(tbRecord)

        assertEquals(1, tracker.actualOuts)
        assertEquals(1, tracker.virtualOuts)
    }

    @Test
    fun reduceGameState_customOrderTieBreaker_advancesBatterIndexWithoutSelfOnBase() {
        val game = Game(
            id = 1L,
            homeTeamId = 2L,
            visitorTeamId = 1L,
            date = "2026-07-01",
            location = "",
            memo = "",
            isFinished = false
        )
        val lineups = (1..9).map { order ->
            GameLineup(
                gameId = 1L,
                playerId = 100L + order,
                teamId = 1L,
                battingOrder = order,
                position = "控え",
                isStarter = true
            )
        }
        val activeOrder = GameStateReducer.getTeamOrder(lineups, 1L)
        // 4番打者（index 3）から開始 → 3番(103)が1塁、2番(102)が2塁
        val movements = TieBreakerGuideLogic.buildRunnerMovements(
            preset = TieBreakerPreset.CUSTOM_ORDER,
            activeOrder = activeOrder,
            currentBatterIndex = 0,
            customStartBatterIndex = 3
        )
        val tbRecord = TieBreakerGuideLogic.buildTieBreakerPitchRecord(
            id = 10L,
            gameId = 1L,
            inning = 8,
            isTop = true,
            batterId = activeOrder[3].playerId,
            pitcherId = 900L,
            battingOrderNumber = 4,
            preset = TieBreakerPreset.CUSTOM_ORDER,
            movements = movements
        )

        val state = GameStateReducer.reduceGameState(
            game = game,
            lineups = lineups,
            pitchRecords = listOf(tbRecord)
        )
        assertEquals(3, state.visitorBatterIndex)
        assertEquals(103L, state.runner1)
        assertEquals(102L, state.runner2)
        val currentBatterId = activeOrder[state.visitorBatterIndex].playerId
        assertTrue(currentBatterId != state.runner1 && currentBatterId != state.runner2)
    }
}
