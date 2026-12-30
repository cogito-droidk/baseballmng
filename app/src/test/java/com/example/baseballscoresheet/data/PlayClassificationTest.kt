package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayClassificationTest {

    private fun baseRecord(
        eventType: String? = PitchRecord.EVENT_AT_BAT,
        pitchResult: String = "インプレイ",
        playResultType: String? = null,
        playResultDetail: String? = null,
        pitchNumberInAtBat: Int = 1,
        isPitchCounted: Boolean = true,
        isOverCountContinue: Boolean = false,
        outsRecorded: Int? = null,
        runsScored: Int = 0,
        isEarnedRun: Boolean = true,
        memo: String = "",
        batterId: Long = 10L,
        runnerMovements: List<RunnerMovement> = emptyList()
    ): PitchRecord = PitchRecord(
        id = 1L,
        gameId = 1L,
        inning = 1,
        isTop = true,
        batterId = batterId,
        pitcherId = 20L,
        pitchNumberInAtBat = pitchNumberInAtBat,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        runsScored = runsScored,
        outsRecorded = outsRecorded,
        isEarnedRun = isEarnedRun,
        isPitchCounted = isPitchCounted,
        isOverCountContinue = isOverCountContinue,
        memo = memo,
        eventType = eventType,
        runnerMovements = runnerMovements
    )

    @Test
    fun isPlateAppearance_excludesNonAtBatEventsAndRequiresPlayResultOrStrikeout() {
        assertFalse(PlayClassification.isPlateAppearance(baseRecord(eventType = PitchRecord.EVENT_RUNNER, playResultType = "その他")))
        assertFalse(PlayClassification.isPlateAppearance(baseRecord(eventType = PitchRecord.EVENT_SUBSTITUTION, playResultType = "その他")))
        assertFalse(PlayClassification.isPlateAppearance(baseRecord(eventType = PitchRecord.EVENT_INNING_CHANGE, playResultType = "その他")))

        for (nonAtBat in listOf("走塁イベント", "選手交代", "チェンジ", "牽制")) {
            assertFalse(
                "pitchResult=$nonAtBat should not be PA",
                PlayClassification.isPlateAppearance(baseRecord(eventType = null, pitchResult = nonAtBat, playResultType = "その他"))
            )
        }

        // 途中投球（playResultType / detail なし）は打席完了ではない
        assertFalse(PlayClassification.isPlateAppearance(baseRecord(eventType = PitchRecord.EVENT_PITCH, pitchResult = "ストライク")))

        // playResultType があれば PA
        assertTrue(PlayClassification.isPlateAppearance(baseRecord(playResultType = "安打", playResultDetail = "単打")))

        // playResultType が欠落していても三振 detail なら PA
        for (k in PlayClassification.STRIKEOUT_DETAILS) {
            assertTrue(
                "strikeout detail=$k should be PA",
                PlayClassification.isPlateAppearance(baseRecord(playResultType = null, playResultDetail = k))
            )
        }
    }

    @Test
    fun isCountedPitch_handlesFlagsNonCountedEventsAndRunnerEvents() {
        assertFalse(PlayClassification.isCountedPitch(baseRecord(isPitchCounted = false)))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = PitchRecord.EVENT_INNING_CHANGE)))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = PitchRecord.EVENT_SUBSTITUTION)))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = null, pitchResult = "選手交代")))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = null, pitchResult = "チェンジ")))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = null, pitchResult = "牽制")))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(playResultType = "四死球", playResultDetail = "申告敬遠")))

        // 走塁イベントは pitchNumberInAtBat > 0 の場合のみ投球数にカウント
        assertTrue(PlayClassification.isCountedPitch(baseRecord(eventType = PitchRecord.EVENT_RUNNER, pitchNumberInAtBat = 2)))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = PitchRecord.EVENT_RUNNER, pitchNumberInAtBat = 0)))
        assertTrue(PlayClassification.isCountedPitch(baseRecord(eventType = null, pitchResult = "走塁イベント", pitchNumberInAtBat = 1)))
        assertFalse(PlayClassification.isCountedPitch(baseRecord(eventType = null, pitchResult = "走塁イベント", pitchNumberInAtBat = 0)))

        // 通常投球・敬遠（申告でない）はカウントされる
        assertTrue(PlayClassification.isCountedPitch(baseRecord(eventType = PitchRecord.EVENT_PITCH, pitchResult = "ボール")))
        assertTrue(PlayClassification.isCountedPitch(baseRecord(playResultType = "四死球", playResultDetail = "敬遠")))
    }

    @Test
    fun effectivePlayResultType_normalizesAllKnownDetailsAndFallsBack() {
        for (d in PlayClassification.HIT_DETAILS) {
            assertEquals("安打", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "誤分類", playResultDetail = d)))
        }
        for (d in PlayClassification.WALK_AND_HBP_DETAILS) {
            assertEquals("四死球", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "安打", playResultDetail = d)))
        }
        assertEquals("エラー", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "安打", playResultDetail = "エラー")))
        assertEquals("野選", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "安打", playResultDetail = "野選")))
        assertEquals("その他", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "アウト", playResultDetail = "振り逃げ(セーフ)")))
        assertEquals("その他", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "アウト", playResultDetail = "振り逃げ")))
        for (d in PlayClassification.INTERFERENCE_DETAILS) {
            assertEquals("その他", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "安打", playResultDetail = d)))
        }
        for (d in PlayClassification.SACRIFICE_DETAILS) {
            assertEquals("アウト", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "安打", playResultDetail = d)))
        }
        for (d in PlayClassification.STRIKEOUT_OUT_DETAILS) {
            assertEquals("アウト", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "その他", playResultDetail = d)))
        }
        // 未知の detail や null の場合は playResultType にフォールバック
        assertEquals("アウト", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "アウト", playResultDetail = "ゴロ")))
        assertEquals("安打", PlayClassification.effectivePlayResultType(baseRecord(playResultType = "安打", playResultDetail = null)))
        assertNull(PlayClassification.effectivePlayResultType(baseRecord(playResultType = null, playResultDetail = null)))
    }

    @Test
    fun inferCountFinishDetail_handlesCountThresholdsAndGuards() {
        val ballPitch = baseRecord(eventType = PitchRecord.EVENT_PITCH, pitchResult = "ボール")
        val strikePitch = baseRecord(eventType = PitchRecord.EVENT_PITCH, pitchResult = "ストライク")

        assertEquals("四球", PlayClassification.inferCountFinishDetail(ballPitch, ballsBefore = 3, strikesBefore = 1))
        assertNull(PlayClassification.inferCountFinishDetail(ballPitch, ballsBefore = 2, strikesBefore = 2))
        assertEquals("空振り三振", PlayClassification.inferCountFinishDetail(strikePitch, ballsBefore = 1, strikesBefore = 2))
        assertNull(PlayClassification.inferCountFinishDetail(strikePitch, ballsBefore = 3, strikesBefore = 1))

        // オーバーカウント継続フラグが立っていれば推定しない
        assertNull(PlayClassification.inferCountFinishDetail(ballPitch.copy(isOverCountContinue = true), ballsBefore = 3, strikesBefore = 0))
        // 既にメタデータがあれば推定しない
        assertNull(PlayClassification.inferCountFinishDetail(ballPitch.copy(playResultDetail = "敬遠"), ballsBefore = 3, strikesBefore = 0))
        assertNull(PlayClassification.inferCountFinishDetail(ballPitch.copy(playResultType = "四死球"), ballsBefore = 3, strikesBefore = 0))
        // 非投球イベントやインプレイは推定しない
        assertNull(PlayClassification.inferCountFinishDetail(baseRecord(eventType = PitchRecord.EVENT_AT_BAT, pitchResult = "ボール"), 3, 2))
        assertNull(PlayClassification.inferCountFinishDetail(baseRecord(eventType = null, pitchResult = "インプレイ"), 3, 2))
        assertNull(PlayClassification.inferCountFinishDetail(baseRecord(eventType = null, pitchResult = "牽制"), 3, 2))
        // 旧データ（eventType == null かつ通常投球結果）は推定対象
        assertEquals("四球", PlayClassification.inferCountFinishDetail(baseRecord(eventType = null, pitchResult = "ボール"), 3, 0))
    }

    @Test
    fun computeOutsRecorded_followsPriorityAndClampsNegative() {
        // 優先1: 明示 outsRecorded（負数は 0 にクランプ）
        assertEquals(2, PlayClassification.computeOutsRecorded(baseRecord(outsRecorded = 2, playResultDetail = "単打")))
        assertEquals(0, PlayClassification.computeOutsRecorded(baseRecord(outsRecorded = -1, playResultDetail = "併殺打")))

        // 優先2: runnerMovements の isOut カウント
        val movements = listOf(
            RunnerMovement(playerId = 1L, fromBase = 1, toBase = 2, isOut = true),
            RunnerMovement(playerId = 2L, fromBase = 0, toBase = 1, isOut = false),
            RunnerMovement(playerId = 3L, fromBase = 2, toBase = 3, isOut = true)
        )
        assertEquals(2, PlayClassification.computeOutsRecorded(baseRecord(outsRecorded = null, runnerMovements = movements, playResultType = "アウト")))

        // 優先3: detail / type からの推定
        assertEquals(3, PlayClassification.computeOutsRecorded(baseRecord(playResultDetail = "三重殺")))
        assertEquals(2, PlayClassification.computeOutsRecorded(baseRecord(playResultDetail = "併殺打")))
        assertEquals(1, PlayClassification.computeOutsRecorded(baseRecord(playResultType = "アウト")))
        assertEquals(1, PlayClassification.computeOutsRecorded(baseRecord(playResultDetail = "空振り三振")))
        assertEquals(1, PlayClassification.computeOutsRecorded(baseRecord(playResultDetail = "犠飛")))
        assertEquals(0, PlayClassification.computeOutsRecorded(baseRecord(playResultDetail = "振り逃げ(セーフ)")))
        assertEquals(0, PlayClassification.computeOutsRecorded(baseRecord(playResultDetail = "単打")))
    }

    @Test
    fun isWildPitchAndPassedBall_detectDetailMemoAndMovementCauses() {
        assertTrue(PlayClassification.isWildPitchRecord(baseRecord(playResultDetail = "暴投")))
        assertTrue(PlayClassification.isWildPitchRecord(baseRecord(memo = "四球（暴投進塁）")))
        assertTrue(
            PlayClassification.isWildPitchRecord(
                baseRecord(runnerMovements = listOf(RunnerMovement(1L, 1, 2, cause = "WP")))
            )
        )
        assertTrue(PlayClassification.isWildPitchRecord(baseRecord(playResultDetail = "振り逃げ(セーフ)", memo = "暴投による振り逃げ")))
        assertTrue(PlayClassification.isWildPitchRecord(baseRecord(playResultDetail = "振り逃げ(アウト)", memo = "WP")))
        assertFalse(PlayClassification.isWildPitchRecord(baseRecord(playResultDetail = "振り逃げ(セーフ)", memo = "捕逸")))
        assertFalse(PlayClassification.isWildPitchRecord(baseRecord(playResultDetail = "単打")))

        assertTrue(PlayClassification.isPassedBallRecord(baseRecord(playResultDetail = "捕逸")))
        assertTrue(PlayClassification.isPassedBallRecord(baseRecord(memo = "捕逸進塁")))
        assertTrue(
            PlayClassification.isPassedBallRecord(
                baseRecord(runnerMovements = listOf(RunnerMovement(1L, 2, 3, cause = "PB")))
            )
        )
        assertFalse(PlayClassification.isPassedBallRecord(baseRecord(playResultDetail = "暴投")))
    }

    @Test
    fun computeEarnedRuns_handlesErrorUnearnedRunnersAndRunCap() {
        assertEquals(0, PlayClassification.computeEarnedRuns(baseRecord(runsScored = 0)))
        assertEquals(0, PlayClassification.computeEarnedRuns(baseRecord(runsScored = 2, isEarnedRun = false)))
        assertEquals(0, PlayClassification.computeEarnedRuns(baseRecord(runsScored = 1, playResultType = "エラー")))
        assertEquals(0, PlayClassification.computeEarnedRuns(baseRecord(runsScored = 1, playResultDetail = "エラー")))

        // runnerMovements あり: 通常の本塁生還のみカウントし、scoredByError・unearnedRunnerIds・アウト・runsScored上限を考慮
        val movements = listOf(
            RunnerMovement(playerId = 1L, fromBase = 3, toBase = 4, isOut = false, scoredByError = false),
            RunnerMovement(playerId = 2L, fromBase = 2, toBase = 4, isOut = false, scoredByError = true),
            RunnerMovement(playerId = 3L, fromBase = 1, toBase = 4, isOut = false, scoredByError = false),
            RunnerMovement(playerId = 4L, fromBase = 1, toBase = 4, isOut = true, scoredByError = false)
        )
        assertEquals(
            1,
            PlayClassification.computeEarnedRuns(
                baseRecord(runsScored = 3, runnerMovements = movements),
                unearnedRunnerIds = setOf(3L)
            )
        )
        // runsScored より多い生還 movement があっても runsScored でキャップ
        assertEquals(
            1,
            PlayClassification.computeEarnedRuns(
                baseRecord(runsScored = 1, runnerMovements = movements),
                unearnedRunnerIds = emptySet()
            )
        )

        // runnerMovements なし: batterId が unearnedRunnerIds に含まれるかで判定
        assertEquals(2, PlayClassification.computeEarnedRuns(baseRecord(batterId = 10L, runsScored = 2), unearnedRunnerIds = setOf(99L)))
        assertEquals(0, PlayClassification.computeEarnedRuns(baseRecord(batterId = 10L, runsScored = 2), unearnedRunnerIds = setOf(10L)))
    }

    @Test
    fun isHitAndHelperPredicates_classifyCorrectly() {
        // 安打判定: 非PAは false、旧データ誤分類（playResultType="安打" でも detail が四死球/エラー/野選/妨害/犠打飛/三振）は false
        assertFalse(PlayClassification.isHit(baseRecord(eventType = PitchRecord.EVENT_RUNNER, playResultType = "安打", playResultDetail = "単打")))
        assertTrue(PlayClassification.isHit(baseRecord(playResultType = "その他", playResultDetail = "二塁打")))
        assertTrue(PlayClassification.isHit(baseRecord(playResultType = "安打", playResultDetail = null)))
        for (nonHit in listOf("四球", "死球", "エラー", "野選", "打撃妨害", "犠打", "犠飛", "空振り三振")) {
            assertFalse(
                "detail=$nonHit should not be hit",
                PlayClassification.isHit(baseRecord(playResultType = "安打", playResultDetail = nonHit))
            )
        }

        assertTrue(PlayClassification.isWalk(baseRecord(playResultDetail = "申告敬遠")))
        assertFalse(PlayClassification.isWalk(baseRecord(playResultDetail = "死球")))
        assertTrue(PlayClassification.isHbp(baseRecord(playResultDetail = "死球")))
        assertTrue(PlayClassification.isWalkOrHbp(baseRecord(playResultDetail = "死球")))
        assertTrue(PlayClassification.isWalkOrHbp(baseRecord(playResultDetail = "四球")))
        assertTrue(PlayClassification.isStrikeout(baseRecord(playResultDetail = "スリーバント失敗")))
        assertTrue(PlayClassification.isInterference(baseRecord(playResultDetail = "走塁妨害")))
        assertTrue(PlayClassification.isSacHit(baseRecord(playResultDetail = "送りバント")))
        assertTrue(PlayClassification.isSacFly(baseRecord(playResultDetail = "犠飛")))
        assertTrue(PlayClassification.isSacrifice(baseRecord(playResultDetail = "犠打")))
        assertTrue(PlayClassification.isSacrifice(baseRecord(playResultDetail = "犠飛")))
    }

    @Test
    fun isStolenBaseMovement_checksOutFlagEventDetailsAndCause() {
        val stealRecord = baseRecord(playResultDetail = "盗塁")
        val normalRecord = baseRecord(playResultDetail = "単打")

        // アウトは常に false
        assertFalse(PlayClassification.isStolenBaseMovement(stealRecord, RunnerMovement(1L, 1, 2, isOut = true, cause = "S")))
        // 盗塁イベント + 1..3塁からの進塁
        assertTrue(PlayClassification.isStolenBaseMovement(stealRecord, RunnerMovement(1L, 1, 2, isOut = false)))
        assertFalse(PlayClassification.isStolenBaseMovement(stealRecord, RunnerMovement(1L, 0, 1, isOut = false)))
        assertFalse(PlayClassification.isStolenBaseMovement(stealRecord, RunnerMovement(1L, 2, 2, isOut = false)))
        // cause による判定（S / S+... / DS）
        assertTrue(PlayClassification.isStolenBaseMovement(normalRecord, RunnerMovement(1L, 1, 2, isOut = false, cause = "S")))
        assertTrue(PlayClassification.isStolenBaseMovement(normalRecord, RunnerMovement(1L, 1, 3, isOut = false, cause = "S+E2")))
        assertTrue(PlayClassification.isStolenBaseMovement(normalRecord, RunnerMovement(1L, 2, 3, isOut = false, cause = "DS")))
        assertFalse(PlayClassification.isStolenBaseMovement(normalRecord, RunnerMovement(1L, 1, 2, isOut = false, cause = "WP")))
    }

    @Test
    fun catcherInterference_isNonRbiPlay_evenWithBasesLoaded() {
        assertEquals(
            0,
            PlayClassification.computeStandardRbi(
                isRunnerEvent = false,
                playResultType = "その他",
                playResultDetail = "打撃妨害",
                runsScored = 1
            )
        )
    }
}
