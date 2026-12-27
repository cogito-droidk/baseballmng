package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * フェーズC（公認野球規則 9.16 準拠の責任投手・自責点判定 3エンジン統一 ＋ GameStateReducer Medium 2件）
 * の網羅回帰テスト。
 */
class PitchingResponsibilityPhaseCRegressionTest {

    private val myTeam = Team(id = 1L, name = "自チーム", abbreviation = "自", isMyTeam = true)
    private val oppTeam = Team(id = 2L, name = "相手チーム", abbreviation = "相", isMyTeam = false)

    private val myPlayers = (1..9).map { i ->
        Player(100L + i, myTeam.id, "自選手$i", "", i, "右投右打")
    }
    private val oppPlayers = (1..10).map { i ->
        Player(200L + i, oppTeam.id, "相選手$i", "", i, "右投右打")
    }
    private val positions = listOf(
        "ピッチャー", "キャッチャー", "ファースト", "セカンド",
        "サード", "ショート", "レフト", "センター", "ライト"
    )

    private val pitcherA = myPlayers[0].id // 101L
    private val pitcherB = myPlayers[1].id // 102L

    private fun newGame(id: Long = 100L) = Game(
        id = id,
        date = "2026-07-01",
        homeTeamId = myTeam.id,
        visitorTeamId = oppTeam.id,
        location = "市民球場",
        memo = "",
        isFinished = true
    )

    private fun lineupsFor(gameId: Long): List<GameLineup> =
        myPlayers.mapIndexed { idx, p ->
            GameLineup(gameId, p.id, myTeam.id, idx + 1, positions[idx], isStarter = true)
        } + oppPlayers.take(9).mapIndexed { idx, p ->
            GameLineup(gameId, p.id, oppTeam.id, idx + 1, positions[idx], isStarter = true)
        }

    private fun rec(
        id: Long,
        gameId: Long = 100L,
        inning: Int = 1,
        isTop: Boolean = true,
        batterId: Long,
        pitcherId: Long,
        pitchNumberInAtBat: Int = 1,
        pitchResult: String,
        playResultType: String? = null,
        playResultDetail: String? = null,
        errorFielder: Int? = null,
        outsBefore: Int = 0,
        rbi: Int = 0,
        runsScored: Int = 0,
        isEarnedRun: Boolean = true,
        runnerStatusBefore: String = "000",
        runnerStatusAfter: String = "000",
        eventType: String? = PitchRecord.EVENT_AT_BAT,
        battingOrder: Int? = null,
        subBase: Int? = null,
        subNewPlayerId: Long? = null,
        isPitchCounted: Boolean = true,
        memo: String = "",
        runnerMovements: List<RunnerMovement> = emptyList()
    ) = PitchRecord(
        id = id,
        gameId = gameId,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = pitcherId,
        pitchNumberInAtBat = pitchNumberInAtBat,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        errorFielder = errorFielder,
        outsBefore = outsBefore,
        rbi = rbi,
        runsScored = runsScored,
        isEarnedRun = isEarnedRun,
        runnerStatusBefore = runnerStatusBefore,
        runnerStatusAfter = runnerStatusAfter,
        eventType = eventType,
        battingOrder = battingOrder,
        subBase = subBase,
        subNewPlayerId = subNewPlayerId,
        isPitchCounted = isPitchCounted,
        memo = memo,
        runnerMovements = runnerMovements
    )

    /**
     * StatsCalculator / GameStateReducer / ScoreStatsUtils の3エンジンすべてで
     * 指定投手の失点・自責点が期待値と完全一致することを検証する。
     */
    private fun assertThreeEnginesMatch(
        game: Game,
        records: List<PitchRecord>,
        expectedByPitcher: Map<Long, Pair<Int, Int>> // pitcherId -> (runsAllowed, earnedRuns)
    ) {
        val lineups = lineupsFor(game.id)
        val live = GameStateReducer.reduceGameState(game, lineups, records)
        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = myPlayers + oppPlayers,
            games = listOf(game),
            pitchRecords = records,
            filter = StatsFilterConfig(period = StatsPeriodFilter.ALL),
            referenceDate = Calendar.getInstance().apply { set(2026, 6, 15, 12, 0, 0) }
        )

        for ((pid, expected) in expectedByPitcher) {
            val (expR, expEr) = expected
            val rStats = live.pitcherStatsMap[pid]
            val cStats = snapshot.pitchers.firstOrNull { it.playerId == pid }
            val uStats = ScoreStatsUtils.calculatePitcherStats(records, pitcherId = pid, isTop = true)

            assertEquals("GameStateReducer R mismatch for pitcher $pid", expR, rStats?.runsAllowed ?: 0)
            assertEquals("GameStateReducer ER mismatch for pitcher $pid", expEr, rStats?.earnedRuns ?: 0)

            assertEquals("StatsCalculator R mismatch for pitcher $pid", expR, cStats?.runsAllowed ?: 0)
            assertEquals("StatsCalculator ER mismatch for pitcher $pid", expEr, cStats?.earnedRuns ?: 0)

            assertEquals("ScoreStatsUtils R mismatch for pitcher $pid", expR, uStats.runsAllowed)
            assertEquals("ScoreStatsUtils ER mismatch for pitcher $pid", expEr, uStats.earnedRuns)
        }
    }

    // 1. 投手交代時の責任走者（投手Aが出塁させた走者が投手Bで生還 -> AにR=1/ER=1, BはR=0/ER=0）
    @Test
    fun inheritedRunner_attributedToPreviousPitcher_acrossAllThreeEngines() {
        val g = newGame(101L)
        val records = listOf(
            rec(
                id = 1L, gameId = g.id, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                runnerStatusAfter = "010", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 2, isOut = false))
            ),
            rec(
                id = 2L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherB,
                pitchNumberInAtBat = 0, pitchResult = "選手交代", playResultDetail = "投手交代",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            rec(
                id = 3L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "010", runnerStatusAfter = "100",
                battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[0].id, 2, 4, isOut = false),
                    RunnerMovement(oppPlayers[1].id, 0, 1, isOut = false)
                )
            )
        )

        assertThreeEnginesMatch(
            game = g,
            records = records,
            expectedByPitcher = mapOf(
                pitcherA to (1 to 1),
                pitcherB to (0 to 0)
            )
        )
    }

    // 2. 代走継承（投手Aの走者に代走 -> 投手Bで生還 -> AにR=1/ER=1）
    @Test
    fun pinchRunnerInheritance_attributedToPreviousPitcher_acrossAllThreeEngines() {
        val g = newGame(102L)
        val pinchRunner = oppPlayers[9] // 210L
        val records = listOf(
            rec(
                id = 1L, gameId = g.id, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球",
                runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 1, isOut = false))
            ),
            rec(
                id = 2L, gameId = g.id, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchNumberInAtBat = 0, pitchResult = "選手交代", playResultDetail = "代走",
                eventType = PitchRecord.EVENT_SUBSTITUTION, subBase = 1, subNewPlayerId = pinchRunner.id,
                isPitchCounted = false
            ),
            rec(
                id = 3L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherB,
                pitchNumberInAtBat = 0, pitchResult = "選手交代", playResultDetail = "投手交代",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            rec(
                id = 4L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "100", runnerStatusAfter = "010",
                battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(pinchRunner.id, 1, 4, isOut = false),
                    RunnerMovement(oppPlayers[1].id, 0, 2, isOut = false)
                )
            )
        )

        assertThreeEnginesMatch(
            game = g,
            records = records,
            expectedByPitcher = mapOf(
                pitcherA to (1 to 1),
                pitcherB to (0 to 0)
            )
        )
    }

    // 3. 野選継承（投手Aの走者が野選アウトで打者が残塁 -> 投手Bで生還 -> AにR=1/ER=1）
    @Test
    fun fieldersChoiceInheritance_attributedToPreviousPitcher_acrossAllThreeEngines() {
        val g = newGame(103L)
        val records = listOf(
            rec(
                id = 1L, gameId = g.id, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 1, isOut = false))
            ),
            rec(
                id = 2L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherB,
                pitchNumberInAtBat = 0, pitchResult = "選手交代", playResultDetail = "投手交代",
                eventType = PitchRecord.EVENT_SUBSTITUTION, isPitchCounted = false
            ),
            // 投手Bが野選で投手Aの走者(opp0)を封殺し、打者(opp1)が一塁に残る -> opp1の責任投手はAへ継承
            rec(
                id = 3L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "野選", playResultDetail = "野選",
                runnerStatusBefore = "100", runnerStatusAfter = "100", battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[0].id, 1, 2, isOut = true, outCount = 1),
                    RunnerMovement(oppPlayers[1].id, 0, 1, isOut = false)
                )
            ),
            // 次打者の二塁打で opp1 が生還 -> 投手Aに R=1/ER=1, 投手Bは R=0/ER=0
            rec(
                id = 4L, gameId = g.id, batterId = oppPlayers[2].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                outsBefore = 1, runsScored = 1, rbi = 1,
                runnerStatusBefore = "100", runnerStatusAfter = "010", battingOrder = 3,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[1].id, 1, 4, isOut = false),
                    RunnerMovement(oppPlayers[2].id, 0, 2, isOut = false)
                )
            )
        )

        assertThreeEnginesMatch(
            game = g,
            records = records,
            expectedByPitcher = mapOf(
                pitcherA to (1 to 1),
                pitcherB to (0 to 0)
            )
        )
    }

    // 4. 2死エラーでイニング延命後の次打者本塁打 -> すべて非自責（ER=0）
    @Test
    fun twoOutErrorExtension_subsequentHomeRunIsAllUnearned_acrossAllThreeEngines() {
        val g = newGame(104L)
        val records = listOf(
            rec(
                id = 1L, gameId = g.id, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振",
                outsBefore = 0, battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 0, isOut = true, outCount = 1))
            ),
            rec(
                id = 2L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsBefore = 1, battingOrder = 2,
                runnerMovements = listOf(RunnerMovement(oppPlayers[1].id, 0, 0, isOut = true, outCount = 2))
            ),
            rec(
                id = 3L, gameId = g.id, batterId = oppPlayers[2].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                errorFielder = 6, outsBefore = 2, runnerStatusAfter = "100", battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(oppPlayers[2].id, 0, 1, isOut = false, cause = "E"))
            ),
            rec(
                id = 4L, gameId = g.id, batterId = oppPlayers[3].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 2, runsScored = 2, rbi = 2, isEarnedRun = true,
                runnerStatusBefore = "100", runnerStatusAfter = "000", battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[2].id, 1, 4, isOut = false),
                    RunnerMovement(oppPlayers[3].id, 0, 4, isOut = false)
                )
            )
        )

        assertThreeEnginesMatch(
            game = g,
            records = records,
            expectedByPitcher = mapOf(pitcherA to (2 to 0))
        )
    }

    // 5. 捕逸・送球エラー進塁後の走者生還 -> 非自責（ER=0）
    @Test
    fun passedBallAndThrowingErrorAdvance_subsequentScoreIsUnearned_acrossAllThreeEngines() {
        val g = newGame(105L)
        val records = listOf(
            // 1回表: 単打出塁 -> 捕逸で二塁進塁 -> 単打生還（非自責）
            rec(
                id = 1L, gameId = g.id, inning = 1, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 1, isOut = false))
            ),
            rec(
                id = 2L, gameId = g.id, inning = 1, batterId = oppPlayers[1].id, pitcherId = pitcherA,
                pitchNumberInAtBat = 1, pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "捕逸",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 1, 2, isOut = false, cause = "PB"))
            ),
            rec(
                id = 3L, gameId = g.id, inning = 1, batterId = oppPlayers[1].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "010", runnerStatusAfter = "100",
                battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[0].id, 2, 4, isOut = false),
                    RunnerMovement(oppPlayers[1].id, 0, 1, isOut = false)
                )
            ),
            // 2回表: 単打出塁 -> 送球エラー進塁で二塁進塁 -> 単打生還（非自責）
            rec(
                id = 4L, gameId = g.id, inning = 2, batterId = oppPlayers[2].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusAfter = "100", battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(oppPlayers[2].id, 0, 1, isOut = false))
            ),
            rec(
                id = 5L, gameId = g.id, inning = 2, batterId = oppPlayers[3].id, pitcherId = pitcherB,
                pitchNumberInAtBat = 0, pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "送球エラー進塁",
                errorFielder = 2, runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false,
                runnerMovements = listOf(RunnerMovement(oppPlayers[2].id, 1, 2, isOut = false, cause = "E2"))
            ),
            rec(
                id = 6L, gameId = g.id, inning = 2, batterId = oppPlayers[3].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "010", runnerStatusAfter = "100",
                battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[2].id, 2, 4, isOut = false),
                    RunnerMovement(oppPlayers[3].id, 0, 1, isOut = false)
                )
            )
        )

        assertThreeEnginesMatch(
            game = g,
            records = records,
            expectedByPitcher = mapOf(
                pitcherA to (1 to 0),
                pitcherB to (1 to 0)
            )
        )
    }

    // 6. 暴投由来/通常の振り逃げ(セーフ)生還 -> 自責(ER=1)、捕逸由来の振り逃げ(セーフ)生還 -> 非自責(ER=0)
    @Test
    fun droppedThirdStrikeSafe_wildPitchEarnedVsPassedBallUnearned_acrossAllThreeEngines() {
        val g = newGame(106L)
        val records = listOf(
            // 1回表: 暴投由来の振り逃げ(セーフ)で出塁 -> 次打者二塁打で生還 -> 自責1
            rec(
                id = 1L, gameId = g.id, inning = 1, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchNumberInAtBat = 3, pitchResult = "ストライク", playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)", isEarnedRun = true, memo = "暴投",
                runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 1, isOut = false, cause = "K WP"))
            ),
            rec(
                id = 2L, gameId = g.id, inning = 1, batterId = oppPlayers[1].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "100", runnerStatusAfter = "010",
                battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[0].id, 1, 4, isOut = false),
                    RunnerMovement(oppPlayers[1].id, 0, 2, isOut = false)
                )
            ),
            // 2回表: 捕逸由来の振り逃げ(セーフ)で出塁 -> 次打者二塁打で生還 -> 非自責0
            rec(
                id = 3L, gameId = g.id, inning = 2, batterId = oppPlayers[2].id, pitcherId = pitcherB,
                pitchNumberInAtBat = 3, pitchResult = "ストライク", playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)", isEarnedRun = false, memo = "捕逸",
                runnerStatusAfter = "100", battingOrder = 3,
                runnerMovements = listOf(RunnerMovement(oppPlayers[2].id, 0, 1, isOut = false, cause = "K PB"))
            ),
            rec(
                id = 4L, gameId = g.id, inning = 2, batterId = oppPlayers[3].id, pitcherId = pitcherB,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "100", runnerStatusAfter = "010",
                battingOrder = 4,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[2].id, 1, 4, isOut = false),
                    RunnerMovement(oppPlayers[3].id, 0, 2, isOut = false)
                )
            )
        )

        assertThreeEnginesMatch(
            game = g,
            records = records,
            expectedByPitcher = mapOf(
                pitcherA to (1 to 1),
                pitcherB to (1 to 0)
            )
        )
    }

    // 7. GameStateReducer の EVENT_PITCH + "ファウル" 打席完了（スリーバント失敗）と非 EVENT_RUNNER 内盗塁ムーブメント加算
    @Test
    fun gameStateReducer_foulAtBatFinishAndNonRunnerEventStolenBase() {
        val g = newGame(107L)
        val lineups = lineupsFor(g.id)
        val records = listOf(
            // 1番打者: 単打で出塁
            rec(
                id = 1L, gameId = g.id, batterId = oppPlayers[0].id, pitcherId = pitcherA,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusAfter = "100", battingOrder = 1,
                runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 1, isOut = false))
            ),
            // 2番打者: EVENT_PITCH + "ファウル" でスリーバント失敗確定 & 同時に一塁走者(opp0)が盗塁進塁
            rec(
                id = 2L, gameId = g.id, batterId = oppPlayers[1].id, pitcherId = pitcherA,
                pitchNumberInAtBat = 3, pitchResult = "ファウル",
                playResultType = "アウト", playResultDetail = "スリーバント失敗",
                outsBefore = 0, runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_PITCH, battingOrder = 2,
                runnerMovements = listOf(
                    RunnerMovement(oppPlayers[0].id, 1, 2, isOut = false, cause = "S"),
                    RunnerMovement(oppPlayers[1].id, 0, 0, isOut = true, outCount = 1)
                )
            )
        )

        val live = GameStateReducer.reduceGameState(g, lineups, records)
        // スリーバント失敗がスキップされず打席完了・1アウト・次打者(3番)へ進行していること
        assertEquals(1, live.outs)
        assertEquals(2, live.visitorBatterIndex) // 0-indexed: 3番打者
        val batter2Stats = live.batterStatsMap[oppPlayers[1].id]
        assertNotNull(batter2Stats)
        assertEquals(1, batter2Stats?.plateAppearances)
        assertEquals(1, batter2Stats?.strikeouts)

        // 非 EVENT_RUNNER 内の盗塁ムーブメントも個人・チーム盗塁数へ加算されること
        assertEquals(1, live.batterStatsMap[oppPlayers[0].id]?.stolenBases)
        assertEquals(1, live.visitorTeamStats.stolenBases)
    }

    @Test
    fun onPinchRunner_earnedRunAndHomeRunAfterUnearnedAdvance() {
        val tracker = PitchingResponsibilityTracker()
        tracker.startHalfInning()
        // 1番打者が単打出塁（自責）→ 捕逸で二塁進塁（unearnedAdvance）→ 2番本塁打で生還
        val single = rec(
            id = 1L, gameId = 200L, inning = 1, batterId = oppPlayers[0].id, pitcherId = pitcherA,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 0, 1, isOut = false))
        )
        tracker.processPlay(single, "安打", "単打", true, listOf(oppPlayers[0].id, null, null), emptyList())

        val pb = rec(
            id = 2L, gameId = 200L, inning = 1, batterId = oppPlayers[1].id, pitcherId = pitcherA,
            pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "捕逸",
            eventType = PitchRecord.EVENT_RUNNER,
            runnerStatusBefore = "100", runnerStatusAfter = "010",
            runnerMovements = listOf(RunnerMovement(oppPlayers[0].id, 1, 2, isOut = false, cause = "PB"))
        )
        tracker.processPlay(pb, "その他", "捕逸", false, listOf(null, oppPlayers[0].id, null), emptyList())

        // 代走（自責状態の引き継ぎ）
        tracker.onPinchRunner(base = 2, newRunnerId = oppPlayers[2].id, fallbackReplacedId = oppPlayers[0].id)

        // 本塁打では unearnedAdvanceRunnerIds のみでは非自責化しない
        val hr = rec(
            id = 3L, gameId = 200L, inning = 1, batterId = oppPlayers[1].id, pitcherId = pitcherA,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
            runsScored = 2, rbi = 2, isEarnedRun = true,
            runnerStatusBefore = "010", runnerStatusAfter = "000",
            runnerMovements = listOf(
                RunnerMovement(oppPlayers[2].id, 2, 4, isOut = false),
                RunnerMovement(oppPlayers[1].id, 0, 4, isOut = false)
            )
        )
        val res = tracker.processPlay(hr, "安打", "本塁打", true, listOf(null, null, null), emptyList())
        assertEquals(2, res.runAttributions.sumOf { it.earnedRuns })
    }
}
