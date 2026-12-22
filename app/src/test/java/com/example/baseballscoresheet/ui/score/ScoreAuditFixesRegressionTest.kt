package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * スコア記録・試合状態エンジン・履歴修正の監査修正（高6・中8）のリグレッションテスト。
 */
class ScoreAuditFixesRegressionTest {

    private val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)
    private val game = Game(
        id = 910L,
        date = "2026-10-02",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "監査14件",
        isFinished = false
    )

    private fun players(teamId: Long, offset: Long) = (1..9).map { i ->
        Player(
            id = offset + i,
            teamId = teamId,
            name = "選手${teamId}_$i",
            kana = "",
            defaultUniformNumber = i,
            throwBat = "右投右打"
        )
    }

    private fun lineups(teamId: Long, list: List<Player>): List<GameLineup> {
        val pos = listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        return list.mapIndexed { idx, p -> GameLineup(game.id, p.id, teamId, idx + 1, pos[idx], isStarter = true) }
    }

    @Test
    fun editHelper_outToSingleWithRunnerOnFirst_pushesRunnerWithoutCollision() {
        val rec = PitchRecord(
            id = 10L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = 1002L,
            pitcherId = 2001L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "アウト",
            playResultDetail = "ゴロ",
            fielderInvolved = 6,
            outsBefore = 0,
            runsScored = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            isPitchCounted = true,
            runnerMovements = listOf(
                RunnerMovement(playerId = 1001L, fromBase = 1, toBase = 1),
                RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 0, isOut = true, outCount = 1)
            )
        )

        val edited = PitchRecordEditHelper.applyPlayResultEdit(
            record = rec,
            newDetail = "単打",
            fielderInvolved = 8,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 1002L,
            pitcherId = 2001L
        )

        val batterMv = edited.runnerMovements.first { it.fromBase == 0 }
        val runner1Mv = edited.runnerMovements.first { it.fromBase == 1 }
        assertEquals(1, batterMv.toBase)
        assertFalse(batterMv.isOut)
        assertEquals(2, runner1Mv.toBase)
        assertEquals("110", edited.runnerStatusAfter)
    }

    @Test
    fun editHelper_singleToHomeRun_advancesAllRunnersAndSyncsRunsScored() {
        val rec = PitchRecord(
            id = 11L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = 1002L,
            pitcherId = 2001L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            fielderInvolved = 7,
            outsBefore = 0,
            runsScored = 0,
            runnerStatusBefore = "100",
            runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT,
            isPitchCounted = true,
            runnerMovements = listOf(
                RunnerMovement(playerId = 1001L, fromBase = 1, toBase = 2),
                RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 1)
            )
        )

        val edited = PitchRecordEditHelper.applyPlayResultEdit(
            record = rec,
            newDetail = "本塁打",
            fielderInvolved = 7,
            rbi = 2,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 1002L,
            pitcherId = 2001L
        )

        assertTrue(edited.runnerMovements.all { !it.isOut && it.toBase == 4 })
        assertEquals(2, edited.runsScored)
        assertEquals("000", edited.runnerStatusAfter)
    }

    @Test
    fun editHelper_runnerEventEarnedRunChanged_syncsScoredByError() {
        val rec = PitchRecord(
            id = 12L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = 1001L,
            pitcherId = 2001L,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "暴投",
            runsScored = 1,
            isEarnedRun = true,
            runnerStatusBefore = "001",
            runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER,
            isPitchCounted = false,
            runnerMovements = listOf(
                RunnerMovement(playerId = 1001L, fromBase = 3, toBase = 4, scoredByError = false)
            )
        )

        val edited = PitchRecordEditHelper.applyPlayResultEdit(
            record = rec,
            newDetail = "捕逸",
            fielderInvolved = null,
            rbi = 0,
            runsScored = 1,
            isEarnedRun = false,
            batterId = 1001L,
            pitcherId = 2001L
        )

        assertFalse(edited.isEarnedRun)
        assertTrue(edited.runnerMovements.first().scoredByError)
    }

    @Test
    fun editHelper_legacyDoublePlayAndTriplePlay_setCorrectOutsRecorded() {
        val rec = PitchRecord(
            id = 13L,
            gameId = game.id,
            inning = 1,
            isTop = true,
            batterId = 1002L,
            pitcherId = 2001L,
            pitchNumberInAtBat = 1,
            pitchResult = "インプレイ",
            playResultType = "安打",
            playResultDetail = "単打",
            runnerStatusBefore = "110",
            runnerStatusAfter = "111",
            eventType = PitchRecord.EVENT_AT_BAT,
            isPitchCounted = true,
            runnerMovements = emptyList()
        )

        val dp = PitchRecordEditHelper.applyPlayResultEdit(
            record = rec, newDetail = "併殺打", fielderInvolved = 6,
            rbi = 0, runsScored = 0, isEarnedRun = true, batterId = 1002L, pitcherId = 2001L
        )
        val tp = PitchRecordEditHelper.applyPlayResultEdit(
            record = rec, newDetail = "三重殺", fielderInvolved = 5,
            rbi = 0, runsScored = 0, isEarnedRun = true, batterId = 1002L, pitcherId = 2001L
        )

        assertEquals(2, dp.outsRecorded)
        assertEquals(3, tp.outsRecorded)
    }

    @Test
    fun reducer_clampsPitcherOutsRecordedToThreePerHalfInning() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsBefore = 0, outsRecorded = 2,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打",
                outsBefore = 2, outsRecorded = 2, // 残り1アウトなのに2と入っている異常値
                runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        assertEquals(3, state.pitcherStatsMap[hPlayers[0].id]?.outsRecorded)
    }

    @Test
    fun reducer_missingInningChangeEvent_resetsStateOnInningOrIsTopChange() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(vPlayers[0].id, fromBase = 0, toBase = 1))
            ),
            PitchRecord(
                id = 2L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[1].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "ボール",
                runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            ),
            // EVENT_INNING_CHANGE なしで 1回裏のストライクが記録されるケース
            PitchRecord(
                id = 3L, gameId = game.id, inning = 1, isTop = false,
                batterId = hPlayers[0].id, pitcherId = vPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "ストライク",
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH, isPitchCounted = true
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        assertEquals(1, state.inning)
        assertFalse(state.isTop)
        assertEquals(0, state.outs)
        assertEquals(0, state.balls)
        assertEquals(1, state.strikes)
        assertEquals(1, state.currentAtBatPitchCount)
        assertNull(state.runner1)
        assertNull(state.runner2)
        assertNull(state.runner3)
    }

    @Test
    fun reducer_applyRunnerMovements_preventsSameBaseOverwrite() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = vPlayers[0].id, pitcherId = hPlayers[0].id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isPitchCounted = true,
                runnerMovements = listOf(
                    // 異常な同塁指定（両方とも toBase = 1）
                    RunnerMovement(playerId = vPlayers[0].id, fromBase = 1, toBase = 1),
                    RunnerMovement(playerId = vPlayers[1].id, fromBase = 0, toBase = 1)
                )
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        assertEquals(vPlayers[1].id, state.runner1)
        assertNotNull(state.runner2)
        assertEquals(vPlayers[0].id, state.runner2)
    }
}
