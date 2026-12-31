package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.BattingSkillEstimator
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitchingResponsibilityTracker
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerAbilityCalculator
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.StatsCalculator
import com.example.baseballscoresheet.data.StatsFilterConfig
import com.example.baseballscoresheet.data.StatsPeriodFilter
import com.example.baseballscoresheet.data.Team
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r28 Phase 1（P0×1件・P1×7件）のピンポイント回帰テスト。
 */
class R28Phase1RegressionTest {

    @Test
    fun pitchingTracker_foulDropErrorRunnerEvent_doesNotDoubleCountVirtualOuts() {
        val tracker = PitchingResponsibilityTracker()
        val foulDrop = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true,
            batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
            pitchResult = "走塁イベント", playResultType = "エラー", playResultDetail = "ファウル落球エラー",
            runnerStatusBefore = "000", runnerStatusAfter = "000",
            eventType = PitchRecord.EVENT_RUNNER
        )
        tracker.processPlay(foulDrop)
        assertEquals("EVENT_RUNNER時点ではvirtualOutsを増やさない", 0, tracker.virtualOuts)

        val single = PitchRecord(
            id = 2L, gameId = 1L, inning = 1, isTop = true,
            batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 2,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(10L, 0, 1, isOut = false))
        )
        tracker.processPlay(single)
        assertEquals("延命出塁時にvirtualOutsは1回だけ+1される", 1, tracker.virtualOuts)
    }

    @Test
    fun pitchingTracker_compoundPlayErrorAdvance_marksRunnerUnearnedForFollowingSingle() {
        val tracker = PitchingResponsibilityTracker()
        // 打者単打＋1塁走者が送球エラー(E9)で3塁まで進塁
        val hitWithErr = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true,
            batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            runnerStatusBefore = "100", runnerStatusAfter = "101",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(10L, 1, 3, isOut = false, cause = "E9"),
                RunnerMovement(11L, 0, 1, isOut = false)
            )
        )
        tracker.processPlay(hitWithErr)

        // 後続単打で走者10が生還 → 複合プレー内E進塁済みのため非自責
        val nextSingle = PitchRecord(
            id = 2L, gameId = 1L, inning = 1, isTop = true,
            batterId = 12L, pitcherId = 20L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            runsScored = 1, rbi = 1,
            runnerStatusBefore = "101", runnerStatusAfter = "110",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(10L, 3, 4, isOut = false),
                RunnerMovement(11L, 1, 2, isOut = false),
                RunnerMovement(12L, 0, 1, isOut = false)
            )
        )
        val res = tracker.processPlay(nextSingle)
        assertEquals(1, res.runAttributions.sumOf { it.runsAllowed })
        assertEquals(0, res.runAttributions.sumOf { it.earnedRuns })
    }

    @Test
    fun scoreStatsUtils_pinchRunnerSub_doesNotSwitchCurrentBatterKey() {
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_PITCH
            ),
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 2,
                pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_PITCH
            ),
            PitchRecord(
                id = 3L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 0,
                pitchResult = "選手交代", playResultType = "その他", playResultDetail = "代走",
                subBase = null, subNewPlayerId = 99L,
                runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_SUBSTITUTION
            ),
            PitchRecord(
                id = 4L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 3,
                pitchResult = "ストライク", runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_PITCH
            )
        )
        val normalized = ScoreStatsUtils.normalizeRecordsWithInferredFinishes(records)
        assertEquals("空振り三振", normalized.last().playResultDetail)
    }

    @Test
    fun battingSkillEstimator_countsS_SPlus_andDS_asStolenBases() {
        val game = Game(id = 1L, date = "2026-08-01", homeTeamId = 2L, visitorTeamId = 1L, location = "G", memo = "", isFinished = true)
        val records = listOf("S", "S+E2", "DS").mapIndexed { idx, cause ->
            PitchRecord(
                id = idx + 1L, gameId = game.id, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "走塁進塁",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(10L, 1, 2, isOut = false, cause = cause))
            )
        }
        val map = BattingSkillEstimator.aggregateFromRecords(
            pitchRecords = records,
            games = listOf(game),
            teamId = 1L,
            useTimeDecay = false
        )
        assertEquals(3.0, map[10L]?.weightedStolenBases ?: 0.0, 0.001)
    }

    @Test
    fun fastTranscribeAdjust_excludesErrorScoredRunnerFromRbi() {
        val baseRec = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true,
            batterId = 11L, pitcherId = 20L, battingOrder = 2,
            pitchNumberInAtBat = 1, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, outsBefore = 0, outsRecorded = 0, runsScored = 0, rbi = 0,
            runnerStatusBefore = "001", runnerStatusAfter = "101",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(
                RunnerMovement(10L, 3, 3, isOut = false),
                RunnerMovement(11L, 0, 1, isOut = false)
            )
        )
        val adjusted = FastTranscribeEngine.adjustPreviousAtBatRecord(
            record = baseRec,
            adjustKind = FastTranscribeAdvanceAdjustKind.ERROR_EXTRA_BASE
        )
        assertEquals(1, adjusted?.runsScored)
        assertEquals(0, adjusted?.rbi)
    }

    @Test
    fun playerAbilityCalculator_saveLikeGame_awardedOnlyToLastDefensivePitcher() {
        val myTeam = Team(id = 1L, name = "自", abbreviation = "自", isMyTeam = true)
        val oppTeam = Team(id = 2L, name = "敵", abbreviation = "敵", isMyTeam = false)
        val starter = Player(id = 1L, teamId = 1L, name = "先発", kana = "", defaultUniformNumber = 1, throwBat = "右投右打")
        val reliever1 = Player(id = 2L, teamId = 1L, name = "中継ぎ", kana = "", defaultUniformNumber = 2, throwBat = "右投右打")
        val closer = Player(id = 3L, teamId = 1L, name = "抑え", kana = "", defaultUniformNumber = 3, throwBat = "右投右打")
        val game = Game(id = 1L, date = "2026-08-01", homeTeamId = 1L, visitorTeamId = 2L, location = "G", memo = "", isFinished = true)

        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 49L, pitcherId = starter.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(49L, 0, 1, isOut = true))
            ),
            // 1回裏: 自チーム1点（勝利）
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = false,
                batterId = 1L, pitcherId = 99L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                runsScored = 1, rbi = 1, outsBefore = 0, outsRecorded = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(1L, 0, 4, isOut = false))
            ),
            // 2回表: 最終回。reliever1が1アウト、closerが2アウトで無失点締め
            PitchRecord(
                id = 3L, gameId = 1L, inning = 2, isTop = true,
                batterId = 50L, pitcherId = reliever1.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(50L, 0, 1, isOut = true))
            ),
            PitchRecord(
                id = 4L, gameId = 1L, inning = 2, isTop = true,
                batterId = 51L, pitcherId = closer.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 1, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(51L, 0, 1, isOut = true))
            ),
            PitchRecord(
                id = 5L, gameId = 1L, inning = 2, isTop = true,
                batterId = 52L, pitcherId = closer.id, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 2, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(52L, 0, 1, isOut = true))
            )
        )

        val filter = StatsFilterConfig(period = StatsPeriodFilter.ALL)
        val snapshot = StatsCalculator.calculate(
            teams = listOf(myTeam, oppTeam),
            players = listOf(starter, reliever1, closer),
            games = listOf(game),
            pitchRecords = records,
            filter = filter
        )
        val profiles = PlayerAbilityCalculator.calculateAll(
            teams = listOf(myTeam, oppTeam),
            players = listOf(starter, reliever1, closer),
            games = listOf(game),
            pitchRecords = records,
            lineups = emptyList(),
            substitutions = emptyList(),
            attendanceRecords = emptyList(),
            filter = filter,
            snapshot = snapshot
        )
        val relieverCloserVal = profiles[reliever1.id]?.badges?.firstOrNull { it.definition.id == "pit_closer" }?.currentValue ?: 0.0
        val closerCloserVal = profiles[closer.id]?.badges?.firstOrNull { it.definition.id == "pit_closer" }?.currentValue ?: 0.0
        assertEquals("途中降板の中継ぎには守護神カウントを加算しない", 0.0, relieverCloserVal, 0.001)
        assertEquals("最終登板の抑え1名にのみ守護神カウントを加算する", 1.0, closerCloserVal, 0.001)
    }

    @Test
    fun pitchingTracker_foulDropError_outThenCleanHrIsEarned_hitThenTwoOutsHrIsUnearned() {
        // ① ファウル落球エラー後に同打者アウト → 後続クリーンHRは自責1
        val t1 = PitchingResponsibilityTracker()
        t1.processPlay(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "エラー", playResultDetail = "ファウル落球エラー",
                runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_RUNNER
            )
        )
        t1.processPlay(
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 2,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(10L, 0, 1, isOut = true))
            )
        )
        val hr1 = t1.processPlay(
            PitchRecord(
                id = 3L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                runsScored = 1, rbi = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(11L, 0, 4, isOut = false))
            )
        )
        assertEquals(1, hr1.runAttributions.sumOf { it.earnedRuns })

        // ② ファウル落球エラー後に同打者安打 → 後続2アウト → 次打者HRは非自責(ER=0)
        val t2 = PitchingResponsibilityTracker()
        t2.processPlay(
            PitchRecord(
                id = 11L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "エラー", playResultDetail = "ファウル落球エラー",
                runnerStatusBefore = "000", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_RUNNER
            )
        )
        t2.processPlay(
            PitchRecord(
                id = 12L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 2,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                runnerStatusBefore = "000", runnerStatusAfter = "100", eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(10L, 0, 1, isOut = false))
            )
        )
        t2.processPlay(
            PitchRecord(
                id = 13L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsRecorded = 1, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(11L, 0, 1, isOut = true))
            )
        )
        t2.processPlay(
            PitchRecord(
                id = 14L, gameId = 1L, inning = 1, isTop = true,
                batterId = 12L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsRecorded = 1, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(12L, 0, 1, isOut = true))
            )
        )
        val hr2 = t2.processPlay(
            PitchRecord(
                id = 15L, gameId = 1L, inning = 1, isTop = true,
                batterId = 13L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                runsScored = 2, rbi = 2, runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(10L, 1, 4, isOut = false),
                    RunnerMovement(13L, 0, 4, isOut = false)
                )
            )
        )
        assertEquals(2, hr2.runAttributions.sumOf { it.runsAllowed })
        assertEquals(0, hr2.runAttributions.sumOf { it.earnedRuns })
    }

    @Test
    fun pitchingTracker_errorAdvanceBase_sacFlyUnearned_tripleFromSecondEarned() {
        // 1→3塁エラー進塁 → 犠飛生還は非自責
        val t1 = PitchingResponsibilityTracker()
        t1.processPlay(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "送球エラー進塁",
                runnerStatusBefore = "100", runnerStatusAfter = "001", eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(10L, 1, 3, isOut = false, cause = "E2"))
            )
        )
        val sacFly = t1.processPlay(
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "犠飛",
                outsRecorded = 1, runsScored = 1, rbi = 1,
                runnerStatusBefore = "001", runnerStatusAfter = "000", eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(10L, 3, 4, isOut = false),
                    RunnerMovement(11L, 0, 1, isOut = true)
                )
            )
        )
        assertEquals(0, sacFly.runAttributions.sumOf { it.earnedRuns })

        // 1→2塁エラー進塁 → クリーンな三塁打生還は自責
        val t2 = PitchingResponsibilityTracker()
        t2.processPlay(
            PitchRecord(
                id = 11L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "送球エラー進塁",
                runnerStatusBefore = "100", runnerStatusAfter = "010", eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(10L, 1, 2, isOut = false, cause = "E2"))
            )
        )
        val triple = t2.processPlay(
            PitchRecord(
                id = 12L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "三塁打",
                runsScored = 1, rbi = 1,
                runnerStatusBefore = "010", runnerStatusAfter = "001", eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(10L, 2, 4, isOut = false),
                    RunnerMovement(11L, 0, 3, isOut = false)
                )
            )
        )
        assertEquals(1, triple.runAttributions.sumOf { it.earnedRuns })
    }

    @Test
    fun pitchRecordEditHelper_multiOutSyncUsesForceRunners_andHitEditKeepsPlaySequence() {
        val synced = com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper.applyMultiOutRunnerSync(
            movements = listOf(
                RunnerMovement(playerId = 10L, fromBase = 3, toBase = 3, isOut = false),
                RunnerMovement(playerId = 11L, fromBase = 1, toBase = 2, isOut = false),
                RunnerMovement(playerId = 12L, fromBase = 0, toBase = 1, isOut = true, outCount = 1)
            ),
            outsBefore = 0,
            newDetail = "併殺打"
        )
        val r1 = synced.first { it.playerId == 11L }
        val r3 = synced.first { it.playerId == 10L }
        assertEquals(true, r1.isOut)
        assertEquals(0, r1.toBase)
        assertEquals(false, r3.isOut)

        val single = PitchRecord(
            id = 1L, gameId = 1L, inning = 1, isTop = true,
            batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
            pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
            fielderInvolved = 7, playSequence = "7", runnerStatusBefore = "000", runnerStatusAfter = "100",
            eventType = PitchRecord.EVENT_AT_BAT,
            runnerMovements = listOf(RunnerMovement(10L, 0, 1, isOut = false))
        )
        val edited = com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper.applyPlayResultEditWithValidation(
            record = single,
            newDetail = "二塁打",
            fielderInvolved = 7,
            rbi = 0,
            runsScored = 0,
            isEarnedRun = true,
            batterId = 10L,
            pitcherId = 20L
        )
        assertEquals("7", edited.record.playSequence)
    }

    @Test
    fun gameStateReducer_runnerEventDoesNotCountAsBall() {
        val game = Game(id = 1L, date = "2026-08-01", homeTeamId = 2L, visitorTeamId = 1L, location = "G", memo = "")
        val records = listOf(
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 20L, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁",
                runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(10L, 1, 2, isOut = false, cause = "S"))
            )
        )
        val live = GameStateReducer.reduceGameState(game, emptyList(), records)
        val pStat = live.pitcherStatsMap[20L]
        assertEquals(1, pStat?.pitchCount)
        assertEquals(0, pStat?.balls)
    }

    @Test
    fun playClassification_nonRbiDetailsIncludesInterference() {
        assertTrue("打撃妨害" in PlayClassification.NON_RBI_DETAILS)
        assertTrue("併殺打" in PlayClassification.NON_RBI_DETAILS)
        assertTrue("三重殺" in PlayClassification.NON_RBI_DETAILS)
    }

    @Test
    fun scoreSheetRunnerEvent_doesNotSplitColWhenDifferentOrderInSameInning() {
        val visitor = Team(id = 1L, name = "先攻", abbreviation = "先", isMyTeam = true)
        val home = Team(id = 2L, name = "後攻", abbreviation = "後", isMyTeam = false)
        val game = Game(id = 1L, date = "2026-08-01", homeTeamId = 2L, visitorTeamId = 1L, location = "G", memo = "")
        val vPlayers = (1..9).map { Player(it.toLong(), 1L, "先$it", "", it, "右投右打") }
        val hPlayers = (1..9).map { Player(100L + it, 2L, "後$it", "", it, "右投右打") }
        val lineups = vPlayers.mapIndexed { i, p ->
            GameLineup(1L, p.id, 1L, i + 1, "センター", isStarter = true, uniformNumber = i + 1)
        } + hPlayers.mapIndexed { i, p ->
            GameLineup(1L, p.id, 2L, i + 1, "ピッチャー", isStarter = true, uniformNumber = i + 1)
        }
        val records = listOf(
            // 1番打者が単打で出塁
            PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1L, pitcherId = 101L, battingOrder = 1, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(1L, 0, 1, isOut = false))
            ),
            // 2番打者の打席中に1番走者が盗塁（battingOrder=1 のまま記録されたケースでも誤って打者一巡扱いしない）
            PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1L, pitcherId = 101L, battingOrder = 1, pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "100", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true,
                runnerMovements = listOf(RunnerMovement(1L, 1, 2, isOut = false, cause = "S"))
            )
        )
        val sheet = GameStateReducer.buildScoreSheetModel(
            isTop = true, game = game, visitorTeam = visitor, homeTeam = home,
            lineups = lineups, allPlayers = vPlayers + hPlayers, pitchRecords = records
        )
        assertEquals(1, sheet.colToInning.count { it.value == 1 })
        assertEquals(1, sheet.colToInning[0])
    }
}
