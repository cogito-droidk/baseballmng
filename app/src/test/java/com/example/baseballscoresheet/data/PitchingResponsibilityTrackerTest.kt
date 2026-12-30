package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PitchingResponsibilityTrackerTest {

    @Test
    fun errorReachWithForceOut_incrementsVirtualOutsSoFollowingHomeRunIsUnearned() {
        val tracker = PitchingResponsibilityTracker()
        // 1死1塁
        tracker.processPlay(
            record = PitchRecord(
                id = 1L, gameId = 1L, inning = 1, isTop = true,
                batterId = 1L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsBefore = 0, outsRecorded = 1, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(1L, 0, 0, isOut = true, outCount = 1))
            ),
            runnersAfter = Triple(null, null, null)
        )
        tracker.processPlay(
            record = PitchRecord(
                id = 2L, gameId = 1L, inning = 1, isTop = true,
                batterId = 2L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 1, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(2L, 0, 1))
            ),
            runnersAfter = Triple(2L, null, null)
        )
        // 1死1塁から打者がエラー出塁＋1塁走者が二塁フォースアウト（実アウト2・仮想アウト3）
        tracker.processPlay(
            record = PitchRecord(
                id = 3L, gameId = 1L, inning = 1, isTop = true,
                batterId = 3L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                outsBefore = 1, outsRecorded = 1, runnerStatusBefore = "100", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(2L, 1, 0, isOut = true, outCount = 2),
                    RunnerMovement(3L, 0, 1, isOut = false, cause = "E")
                )
            ),
            runnersAfter = Triple(3L, null, null)
        )
        // 仮想3アウト後の本塁打は2点とも非自責
        val hrResult = tracker.processPlay(
            record = PitchRecord(
                id = 4L, gameId = 1L, inning = 1, isTop = true,
                batterId = 4L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 2, outsRecorded = 0, runsScored = 2,
                runnerStatusBefore = "100", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(3L, 1, 4),
                    RunnerMovement(4L, 0, 4)
                )
            ),
            runnersAfter = Triple(null, null, null)
        )
        assertEquals(2, hrResult.runAttributions.sumOf { it.runsAllowed })
        assertEquals(0, hrResult.runAttributions.sumOf { it.earnedRuns })
    }

    @Test
    fun tieBreaker_preservesTwoOutsWhenOutsBeforeIsTwo() {
        val tracker = PitchingResponsibilityTracker()
        tracker.processPlay(
            record = PitchRecord(
                id = 10L, gameId = 1L, inning = 8, isTop = true,
                batterId = 0L, pitcherId = 100L, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultDetail = "タイブレーク配置",
                outsBefore = 2, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(
                    RunnerMovement(10L, 0, 2, isTieBreakerRunner = true, cause = "TB"),
                    RunnerMovement(11L, 0, 3, isTieBreakerRunner = true, cause = "TB")
                )
            ),
            runnersAfter = Triple(null, 10L, 11L)
        )
        // 2死から1アウト記録すればイニング終了（outsAdded = 1）
        val outRes = tracker.processPlay(
            record = PitchRecord(
                id = 11L, gameId = 1L, inning = 8, isTop = true,
                batterId = 12L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 2, outsRecorded = 1, runnerStatusBefore = "011", runnerStatusAfter = "011",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(12L, 0, 0, isOut = true, outCount = 3))
            ),
            runnersAfter = Triple(null, 10L, 11L)
        )
        assertEquals(1, outRes.outsAdded)
    }

    @Test
    fun passedBallDirectScore_isUnearned() {
        val tracker = PitchingResponsibilityTracker()
        val res = tracker.processPlay(
            record = PitchRecord(
                id = 20L, gameId = 1L, inning = 1, isTop = true,
                batterId = 12L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "ボール", playResultDetail = "その他進塁",
                outsBefore = 0, outsRecorded = 0, runsScored = 1,
                runnerStatusBefore = "001", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER,
                memo = "捕逸で生還",
                runnerMovements = listOf(RunnerMovement(9L, 3, 4, isOut = false, cause = "PB"))
            ),
            runnersAfter = Triple(null, null, null)
        )
        assertEquals(1, res.runAttributions.sumOf { it.runsAllowed })
        assertEquals(0, res.runAttributions.sumOf { it.earnedRuns })
    }

    @Test
    fun mixedPlay_pbRunnerIsUnearned_whileCleanRunnerRemainsEarned() {
        val tracker = PitchingResponsibilityTracker()
        // 走者10と11を通常出塁させる
        tracker.processPlay(
            record = PitchRecord(
                id = 30L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(10L, 0, 2, isOut = false))
            ),
            runnersAfter = Triple(null, 10L, null)
        )
        tracker.processPlay(
            record = PitchRecord(
                id = 31L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "010", runnerStatusAfter = "101",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(10L, 2, 3, isOut = false),
                    RunnerMovement(11L, 0, 1, isOut = false)
                )
            ),
            runnersAfter = Triple(11L, null, 10L)
        )
        // 走者10はPBで非自責生還、走者11は正規生還 → runs=2, earned=1
        val mixed = tracker.processPlay(
            record = PitchRecord(
                id = 32L, gameId = 1L, inning = 1, isTop = true,
                batterId = 12L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                outsBefore = 0, outsRecorded = 0, runsScored = 2, rbi = 1,
                runnerStatusBefore = "101", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(10L, 3, 4, isOut = false, cause = "PB"),
                    RunnerMovement(11L, 1, 4, isOut = false, cause = "3"),
                    RunnerMovement(12L, 0, 2, isOut = false)
                )
            ),
            runnersAfter = Triple(null, 12L, null)
        )
        assertEquals(2, mixed.runAttributions.sumOf { it.runsAllowed })
        assertEquals(1, mixed.runAttributions.sumOf { it.earnedRuns })
    }

    @Test
    fun batterErrorReach_keepsCleanExistingRunnerEarned() {
        val tracker = PitchingResponsibilityTracker()
        // 3塁にクリーンな走者10を出塁させる
        tracker.processPlay(
            record = PitchRecord(
                id = 40L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "三塁打",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "001",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(10L, 0, 3))
            ),
            runnersAfter = Triple(null, null, 10L)
        )
        // 打者がエラー出塁した同一プレーで、既存クリーン走者10が scoredByError=false で生還 → 自責点1
        val errPlay = tracker.processPlay(
            record = PitchRecord(
                id = 41L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "エラー",
                outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 0,
                runnerStatusBefore = "001", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT, isEarnedRun = true,
                runnerMovements = listOf(
                    RunnerMovement(10L, 3, 4, isOut = false, scoredByError = false),
                    RunnerMovement(11L, 0, 1, isOut = false, cause = "E")
                )
            ),
            runnersAfter = Triple(11L, null, null)
        )
        assertEquals(1, errPlay.runAttributions.sumOf { it.runsAllowed })
        assertEquals(1, errPlay.runAttributions.sumOf { it.earnedRuns })
        assertEquals(true, errPlay.scoredRunnerEarnedMap[10L])
    }

    @Test
    fun negativeIdGuestRunner_inheritsPitcherAndUnearnedOnPinchRunner() {
        val tracker = PitchingResponsibilityTracker()
        val guestId = -1001L
        val prGuestId = -1002L
        tracker.processPlay(
            record = PitchRecord(
                id = 50L, gameId = 1L, inning = 8, isTop = true,
                batterId = 0L, pitcherId = -2001L, pitchNumberInAtBat = 0,
                pitchResult = "走塁イベント", playResultDetail = "タイブレーク配置",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_RUNNER,
                runnerMovements = listOf(RunnerMovement(guestId, 0, 2, isTieBreakerRunner = true, cause = "TB"))
            ),
            runnersAfter = Triple(null, guestId, null)
        )
        tracker.onPinchRunner(base = 2, newRunnerId = prGuestId, fallbackReplacedId = guestId)
        val res = tracker.processPlay(
            record = PitchRecord(
                id = 51L, gameId = 1L, inning = 8, isTop = true,
                batterId = 10L, pitcherId = -2001L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打",
                outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
                runnerStatusBefore = "010", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(prGuestId, 2, 4, isOut = false),
                    RunnerMovement(10L, 0, 1, isOut = false)
                )
            ),
            runnersAfter = Triple(10L, null, null)
        )
        assertEquals(1, res.runAttributions.sumOf { it.runsAllowed })
        assertEquals(0, res.runAttributions.sumOf { it.earnedRuns })
        assertEquals(false, res.scoredRunnerEarnedMap[prGuestId])
    }

    @Test
    fun onPinchHitter_transfersFoulDropErrorBatterId() {
        val tracker = PitchingResponsibilityTracker()
        tracker.processPlay(
            record = PitchRecord(
                id = 60L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "ファウル", playResultType = "その他", playResultDetail = "ファウル落球エラー",
                outsBefore = 0, outsRecorded = 0, runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER
            )
        )
        // 正しい引数順 (oldBatterId, newBatterId)
        tracker.onPinchHitter(oldBatterId = 10L, newBatterId = 20L)
        tracker.processPlay(
            record = PitchRecord(
                id = 61L, gameId = 1L, inning = 1, isTop = true,
                batterId = 20L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "本塁打",
                outsBefore = 0, outsRecorded = 0, runsScored = 1, rbi = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(20L, 0, 4, isOut = false))
            )
        ).let { res ->
            assertEquals(1, res.runAttributions.sumOf { it.runsAllowed })
            assertEquals(0, res.runAttributions.sumOf { it.earnedRuns })
        }
    }

    @Test
    fun twoOutsBatterError_makesExistingRunnerScoreUnearned() {
        val tracker = PitchingResponsibilityTracker()
        // 1人目アウト、2人目アウト、3人目ヒットで2塁走者
        tracker.processPlay(
            record = PitchRecord(
                id = 70L, gameId = 1L, inning = 1, isTop = true,
                batterId = 10L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "ゴロ",
                outsBefore = 0, outsRecorded = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(10L, 0, 1, isOut = true))
            ),
            runnersAfter = Triple(null, null, null)
        )
        tracker.processPlay(
            record = PitchRecord(
                id = 71L, gameId = 1L, inning = 1, isTop = true,
                batterId = 11L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "フライ",
                outsBefore = 1, outsRecorded = 1,
                runnerStatusBefore = "000", runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(11L, 0, 1, isOut = true))
            ),
            runnersAfter = Triple(null, null, null)
        )
        tracker.processPlay(
            record = PitchRecord(
                id = 72L, gameId = 1L, inning = 1, isTop = true,
                batterId = 12L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "二塁打",
                outsBefore = 2, outsRecorded = 0,
                runnerStatusBefore = "000", runnerStatusAfter = "010",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(RunnerMovement(12L, 0, 2, isOut = false))
            ),
            runnersAfter = Triple(null, 12L, null)
        )
        // 2アウト時の打者エラー出塁で既存2塁走者が生還 → 非自責点
        val res = tracker.processPlay(
            record = PitchRecord(
                id = 73L, gameId = 1L, inning = 1, isTop = true,
                batterId = 13L, pitcherId = 100L, pitchNumberInAtBat = 1,
                pitchResult = "インプレイ", playResultType = "エラー", playResultDetail = "ゴロ",
                errorFielder = 6, outsBefore = 2, outsRecorded = 0, runsScored = 1,
                runnerStatusBefore = "010", runnerStatusAfter = "100",
                eventType = PitchRecord.EVENT_AT_BAT,
                runnerMovements = listOf(
                    RunnerMovement(12L, 2, 4, isOut = false),
                    RunnerMovement(13L, 0, 1, isOut = false)
                )
            ),
            runnersAfter = Triple(13L, null, null)
        )
        assertEquals(1, res.runAttributions.sumOf { it.runsAllowed })
        assertEquals(0, res.runAttributions.sumOf { it.earnedRuns })
        assertEquals(false, res.scoredRunnerEarnedMap[12L])
    }
}
