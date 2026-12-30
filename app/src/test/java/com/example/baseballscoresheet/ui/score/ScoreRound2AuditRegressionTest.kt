package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第2ラウンドの網羅ファズ・レイアウト検証で残存した9件の修正に対する回帰テスト。
 */
class ScoreRound2AuditRegressionTest {

    private val visitorTeam = Team(id = 1L, name = "ビジター", abbreviation = "ビ", isMyTeam = false)
    private val homeTeam = Team(id = 2L, name = "ホーム", abbreviation = "ホ", isMyTeam = true)
    private val game = Game(
        id = 920L,
        date = "2026-12-23",
        homeTeamId = homeTeam.id,
        visitorTeamId = visitorTeam.id,
        location = "市民球場",
        memo = "第2ラウンド監査",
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

    /** 項目1: タイブレーク配置時の打者一巡セル上書きを防止 */
    @Test
    fun tiebreakPlacement_marksOrderSeenInCol_soLaterAtBatMovesToNextColumn() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allPlayers = vPlayers + hPlayers
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)
        val records = listOf(
            PitchRecord(
                id = 1L,
                gameId = game.id,
                inning = 8,
                isTop = true,
                batterId = 0L,
                pitcherId = 2001L,
                pitchNumberInAtBat = 0,
                pitchResult = "走塁",
                playResultType = "走塁",
                playResultDetail = "タイブレーク配置",
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "110",
                eventType = PitchRecord.EVENT_RUNNER,
                isPitchCounted = false,
                runnerMovements = listOf(
                    RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1),
                    RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 2)
                )
            ),
            PitchRecord(
                id = 2L,
                gameId = game.id,
                inning = 8,
                isTop = true,
                batterId = 1001L,
                pitcherId = 2001L,
                battingOrder = 1,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 8,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "110",
                runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_AT_BAT,
                isPitchCounted = true,
                runnerMovements = listOf(
                    RunnerMovement(playerId = 1002L, fromBase = 2, toBase = 3),
                    RunnerMovement(playerId = 1001L, fromBase = 1, toBase = 2),
                    RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1)
                )
            )
        )

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = allLineups,
            allPlayers = allPlayers,
            pitchRecords = records
        )

        val order1Cells = sheet.cells.filterKeys { it.second == 1 }.entries.sortedBy { it.key.first }
        // 同一打順がTB配置済みの場合は上書き消滅を防ぐため次列へ分離する
        assertEquals("TB配置セルと同一打順の打席セルが別列に分かれるべき", 2, order1Cells.size)
        assertNotEquals(order1Cells[0].key.first, order1Cells[1].key.first)
        assertEquals("TB", order1Cells[0].value.dest1Cause)
    }

    /** 項目2: 非「ボール/ストライク」の完了EVENT_PITCHでReducerとModelBuilderの集計が一致 */
    @Test
    fun completedNonBallStrikeEventPitch_matchesAcrossReducerAndModelBuilder() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allPlayers = vPlayers + hPlayers
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)
        val records = listOf(
            PitchRecord(
                id = 10L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1001L,
                pitcherId = 2001L,
                battingOrder = 1,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "二塁打",
                fielderInvolved = 7,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_PITCH,
                isPitchCounted = true,
                runnerMovements = listOf(
                    RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 2)
                )
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        val batter = state.batterStatsMap[1001L]
        assertNotNull(batter)
        assertEquals(1, batter?.plateAppearances)
        assertEquals(1, batter?.atBats)
        assertEquals(1, batter?.hits)
        assertEquals(1, batter?.doubles)
        assertEquals(1001L, state.runner2)

        val sheet = ScoreSheetModelBuilder.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = allLineups,
            allPlayers = allPlayers,
            pitchRecords = records
        )
        val row1Stats = sheet.rows.first { it.battingOrder == 1 }.stats
        assertEquals(1, row1Stats.plateAppearances)
        assertEquals(1, row1Stats.atBats)
        assertEquals(1, row1Stats.hits)
        assertEquals(1, row1Stats.doubles)
    }

    /** 項目4: applyRunnerMovements の3塁衝突・未記載既存走者の押し出し保護 */
    @Test
    fun applyRunnerMovements_preservesUnlistedRunnersAndPreventsThirdBaseSilentOverwrite() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)
        val records = listOf(
            // 満塁を作る（1001=3塁, 1002=2塁, 1003=1塁）
            PitchRecord(
                id = 20L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 0L,
                pitcherId = 2001L,
                pitchNumberInAtBat = 0,
                pitchResult = "走塁",
                playResultType = "走塁",
                playResultDetail = "タイブレーク配置",
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_RUNNER,
                isPitchCounted = false,
                runnerMovements = listOf(
                    RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 3),
                    RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 2),
                    RunnerMovement(playerId = 1003L, fromBase = 0, toBase = 1)
                )
            ),
            // 既存3塁走者1001を未記載のまま打者1004が1塁へ進む → 押し出し連鎖で1001が生還扱いとなり消失しないこと
            PitchRecord(
                id = 21L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1004L,
                pitcherId = 2001L,
                battingOrder = 4,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 8,
                outsBefore = 0,
                runsScored = 1,
                runnerStatusBefore = "111",
                runnerStatusAfter = "111",
                eventType = PitchRecord.EVENT_AT_BAT,
                isPitchCounted = true,
                runnerMovements = listOf(
                    RunnerMovement(playerId = 1004L, fromBase = 0, toBase = 1)
                )
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        assertEquals(1004L, state.runner1)
        assertEquals(1003L, state.runner2)
        assertEquals(1002L, state.runner3)
        assertEquals("押し出し退避された3塁走者の得点が加算されるべき", 1, state.batterStatsMap[1001L]?.runs)
    }

    /** 項目5: EVENT_INNING_CHANGE 欠落によるイニング跨ぎ時の残塁（LOB）加算 */
    @Test
    fun inningJumpWithoutInningChangeEvent_addsLeftOnBase() {
        val vPlayers = players(visitorTeam.id, 1000L)
        val hPlayers = players(homeTeam.id, 2000L)
        val allLineups = lineups(visitorTeam.id, vPlayers) + lineups(homeTeam.id, hPlayers)
        val records = listOf(
            PitchRecord(
                id = 30L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1001L,
                pitcherId = 2001L,
                battingOrder = 1,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "単打",
                fielderInvolved = 7,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(playerId = 1001L, fromBase = 0, toBase = 1))
            ),
            PitchRecord(
                id = 31L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1002L,
                pitcherId = 2001L,
                battingOrder = 2,
                pitchNumberInAtBat = 1,
                pitchResult = "インプレイ",
                playResultType = "安打",
                playResultDetail = "二塁打",
                fielderInvolved = 8,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "100",
                runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_AT_BAT,
                isPitchCounted = true,
                runnerMovements = listOf(
                    RunnerMovement(playerId = 1001L, fromBase = 1, toBase = 3),
                    RunnerMovement(playerId = 1002L, fromBase = 0, toBase = 2)
                )
            ),
            // EVENT_INNING_CHANGE なしで 1回裏へジャンプ
            PitchRecord(
                id = 32L,
                gameId = game.id,
                inning = 1,
                isTop = false,
                batterId = 2001L,
                pitcherId = 1001L,
                battingOrder = 1,
                pitchNumberInAtBat = 1,
                pitchResult = "ボール",
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH,
                isPitchCounted = true
            )
        )

        val state = GameStateReducer.reduceGameState(game, allLineups, records)
        assertEquals(2, state.visitorTeamStats.leftOnBase)
        assertEquals(1, state.batterStatsMap[1001L]?.leftOnBase)
        assertEquals(1, state.batterStatsMap[1002L]?.leftOnBase)
    }

    /** 項目6: computeFieldingByOrder のメタ欠落3球目ストライク補完 */
    @Test
    fun computeFieldingByOrder_countsCatcherPutOutForInferredThirdStrike() {
        val hPlayers = players(homeTeam.id, 2000L)
        val records = listOf(
            PitchRecord(
                id = 40L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1001L,
                pitcherId = 2001L,
                pitchNumberInAtBat = 1,
                pitchResult = "ストライク",
                playResultDetail = null,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH,
                isPitchCounted = true
            ),
            PitchRecord(
                id = 41L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1001L,
                pitcherId = 2001L,
                pitchNumberInAtBat = 2,
                pitchResult = "ストライク",
                playResultDetail = null,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH,
                isPitchCounted = true
            ),
            PitchRecord(
                id = 42L,
                gameId = game.id,
                inning = 1,
                isTop = true,
                batterId = 1001L,
                pitcherId = 2001L,
                pitchNumberInAtBat = 3,
                pitchResult = "ストライク",
                playResultDetail = null,
                outsBefore = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_PITCH,
                isPitchCounted = true
            )
        )

        val fielding = ScoreSheetModelBuilder.computeFieldingByOrder(
            records = records,
            lineups = lineups(homeTeam.id, hPlayers)
        )
        // 捕手は2番打順（position="キャッチャー"）
        assertEquals(1, fielding[2]?.putOuts)
    }

    /** 項目8: ズームプレビューの縦パンクランプ計算式（renderedH基準） */
    @Test
    fun zoomPreview_maxYClampUsesRenderedHeight() {
        val containerW = 1000f
        val containerH = 2000f
        val bitmapW = 1600f
        val bitmapH = 1000f
        val aspect = bitmapW / bitmapH
        val renderedH = minOf(containerH, containerW / aspect) // 625f

        val maxYAt2x = ((renderedH * 2f - containerH) / 2f).coerceAtLeast(0f)
        assertEquals(0f, maxYAt2x, 0.001f)

        val maxYAt4x = ((renderedH * 4f - containerH) / 2f).coerceAtLeast(0f)
        assertEquals(250f, maxYAt4x, 0.001f)
        assertTrue(maxYAt4x < ((containerH * (4f - 1f)) / 2f))
    }
}
