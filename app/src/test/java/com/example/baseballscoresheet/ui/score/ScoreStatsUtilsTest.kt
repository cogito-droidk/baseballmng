package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreStatsUtilsTest {

    private fun sampleRecord(
        id: Long,
        batterId: Long = 101L,
        pitcherId: Long = 201L,
        pitchResult: String = "インプレイ",
        playResultType: String? = null,
        playResultDetail: String? = null,
        fielderInvolved: Int? = null,
        pitchNumberInAtBat: Int = 1,
        runsScored: Int = 0,
        rbi: Int = 0,
        outsRecorded: Int? = null,
        runnerOutSequence: String? = null
    ) = PitchRecord(
        id = id,
        gameId = 1L,
        inning = 1,
        isTop = true,
        batterId = batterId,
        pitcherId = pitcherId,
        pitchNumberInAtBat = pitchNumberInAtBat,
        pitchResult = pitchResult,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        fielderInvolved = fielderInvolved,
        runsScored = runsScored,
        rbi = rbi,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        outsRecorded = outsRecorded,
        runnerOutSequence = runnerOutSequence
    )

    @Test
    fun formatAtBatBadge_formatsPawapuroStyle() {
        val rightSingle = sampleRecord(1L, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 9)
        assertEquals(AtBatBadge("右安", AtBatBadgeCategory.HIT), ScoreStatsUtils.formatAtBatBadge(rightSingle))

        val centerDouble = sampleRecord(2L, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 8)
        assertEquals(AtBatBadge("中2", AtBatBadgeCategory.HIT), ScoreStatsUtils.formatAtBatBadge(centerDouble))

        val shortGroundout = sampleRecord(3L, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 6)
        assertEquals(AtBatBadge("遊ゴ", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatAtBatBadge(shortGroundout))

        val calledStrikeout = sampleRecord(4L, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "見逃し三振")
        assertEquals(AtBatBadge("見三振", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatAtBatBadge(calledStrikeout))

        val walk = sampleRecord(5L, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球")
        assertEquals(AtBatBadge("四球", AtBatBadgeCategory.WALK), ScoreStatsUtils.formatAtBatBadge(walk))

        val runningHr = sampleRecord(6L, playResultType = "安打", playResultDetail = "ランニング本塁打", fielderInvolved = 8)
        assertEquals(AtBatBadge("走本", AtBatBadgeCategory.HIT), ScoreStatsUtils.formatAtBatBadge(runningHr))

        val sacBunt = sampleRecord(7L, playResultType = "アウト", playResultDetail = "犠打", fielderInvolved = 1)
        assertEquals(AtBatBadge("投犠バ", AtBatBadgeCategory.WALK), ScoreStatsUtils.formatAtBatBadge(sacBunt))

        val sacFly = sampleRecord(8L, playResultType = "アウト", playResultDetail = "犠飛", fielderInvolved = 8)
        assertEquals(AtBatBadge("中犠飛", AtBatBadgeCategory.WALK), ScoreStatsUtils.formatAtBatBadge(sacFly))

        val doublePlay = sampleRecord(9L, playResultType = "アウト", playResultDetail = "併殺打", fielderInvolved = 6)
        assertEquals(AtBatBadge("遊併", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatAtBatBadge(doublePlay))

        val catchError = sampleRecord(10L, playResultType = "エラー", playResultDetail = "エラー", fielderInvolved = 6).copy(errorFielder = 3)
        assertEquals(AtBatBadge("一失", AtBatBadgeCategory.OTHER), ScoreStatsUtils.formatAtBatBadge(catchError))
    }

    @Test
    fun formatRbiCircled_and_formatAtBatBadge_rbiPropagation() {
        assertEquals("", ScoreStatsUtils.formatRbiCircled(-1))
        assertEquals("", ScoreStatsUtils.formatRbiCircled(0))
        assertEquals("①", ScoreStatsUtils.formatRbiCircled(1))
        assertEquals("②", ScoreStatsUtils.formatRbiCircled(2))
        assertEquals("③", ScoreStatsUtils.formatRbiCircled(3))
        assertEquals("④", ScoreStatsUtils.formatRbiCircled(4))
        assertEquals("(5)", ScoreStatsUtils.formatRbiCircled(5))

        val rbi0 = sampleRecord(1L, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8, rbi = 0)
        assertEquals(0, ScoreStatsUtils.formatAtBatBadge(rbi0)?.rbi)

        val rbi1 = sampleRecord(2L, playResultType = "アウト", playResultDetail = "犠飛", fielderInvolved = 8, rbi = 1)
        assertEquals(1, ScoreStatsUtils.formatAtBatBadge(rbi1)?.rbi)

        val rbi2 = sampleRecord(3L, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 8, rbi = 2)
        assertEquals(2, ScoreStatsUtils.formatAtBatBadge(rbi2)?.rbi)

        val rbi3 = sampleRecord(4L, playResultType = "安打", playResultDetail = "二塁打", fielderInvolved = 7, rbi = 3)
        assertEquals(3, ScoreStatsUtils.formatAtBatBadge(rbi3)?.rbi)

        val rbi4 = sampleRecord(5L, playResultType = "安打", playResultDetail = "本塁打", fielderInvolved = 7, rbi = 4)
        assertEquals(4, ScoreStatsUtils.formatAtBatBadge(rbi4)?.rbi)
    }

    @Test
    fun calculateBatterStats_countsHitsAtBatsWalksAndStrikeoutsAccurately() {
        val records = listOf(
            sampleRecord(1L, pitchResult = "ボール", pitchNumberInAtBat = 1),
            sampleRecord(2L, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 9, rbi = 1),
            sampleRecord(3L, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 6),
            sampleRecord(4L, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球"),
            sampleRecord(5L, playResultType = "安打", playResultDetail = "エラー", fielderInvolved = 5),
            sampleRecord(6L, pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "盗塁", pitchNumberInAtBat = 0)
        )

        val stats = ScoreStatsUtils.calculateBatterStats(records, batterId = 101L)
        assertEquals(4, stats.pa)
        assertEquals(3, stats.ab) // 単打 + ゴロ + エラー（四球は打数除外）
        assertEquals(1, stats.hits) // エラーは安打に含めない
        assertEquals(1, stats.walks)
        assertEquals(1, stats.rbi)
        assertEquals(listOf("右安", "遊ゴ", "四球", "三失"), stats.badges.map { it.label })
    }

    @Test
    fun calculatePitcherStats_excludesNonPitchRunnerEventsAndTracksInnings() {
        val records = listOf(
            sampleRecord(1L, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振", outsRecorded = 1),
            sampleRecord(2L, pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "牽制死", pitchNumberInAtBat = 0, outsRecorded = 1),
            sampleRecord(3L, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打", fielderInvolved = 9, outsRecorded = 1, runnerOutSequence = "9-5"),
            sampleRecord(4L, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球").copy(inning = 2),
            sampleRecord(5L, pitchResult = "インプレイ", playResultType = "アウト", playResultDetail = "併殺打", outsRecorded = 2).copy(inning = 2)
        )

        val stats = ScoreStatsUtils.calculatePitcherStats(records, pitcherId = 201L)
        assertEquals(4, stats.totalPitches) // 牽制死(pitchNumberInAtBat=0)は投球数に含めない
        assertEquals(1, stats.strikeouts)
        assertEquals(1, stats.walksAllowed)
        assertEquals(1, stats.hitsAllowed)
        assertEquals(5, stats.outsRecorded) // 1 + 1 + 1(ヒット時走者アウト) + 2(併殺打)
        assertEquals("1.2", stats.inningsPitchedDisplay)
    }

    @Test
    fun isPlayDetailEnabled_disablesDoublePlayAndSacrificeWhenInvalid() {
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("併殺打", outs = 0, hasRunners = false))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("併殺打", outs = 2, hasRunners = true))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("併殺打", outs = 1, hasRunners = true))

        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 0, hasRunners = false))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 2, hasRunners = true))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 1, hasRunners = true))

        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("野選", outs = 0, hasRunners = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("野選", outs = 2, hasRunners = true))
    }

    @Test
    fun playerUniformDisplayHelpers_handleUnsetAndZeroProperly() {
        val noNum = Player(1L, 1L, "無番 太郎", "", Player.UNIFORM_NUMBER_NONE, "右投右打")
        assertFalse(noNum.hasUniformNumber)
        assertEquals("-", noNum.uniformNumberDisplay)
        assertEquals("", noNum.uniformNumberTag)
        assertEquals("無番 太郎", noNum.nameWithUniform)

        val zeroNum = Player(2L, 1L, "ゼロ 太郎", "", 0, "右投右打")
        assertTrue(zeroNum.hasUniformNumber)
        assertEquals("0", zeroNum.uniformNumberDisplay)
        assertEquals("#0", zeroNum.uniformNumberTag)
        assertEquals("ゼロ 太郎 (#0)", zeroNum.nameWithUniform)
    }

    @Test
    fun formatPositionHistory_buildsTransitionChain() {
        val subs = listOf(
            GameSubstitution(
                id = 1L, gameId = 1L, inning = 3, isTop = false, teamId = 1L,
                battingOrder = 1, outPlayerId = 101L, inPlayerId = 102L,
                type = "守備交代", oldPosition = "ピッチャー", newPosition = "ファースト"
            )
        )
        assertEquals("投→一", ScoreStatsUtils.formatPositionHistory("ファースト", subs, playerId = 101L))

        val phSubs = listOf(
            GameSubstitution(
                id = 2L, gameId = 1L, inning = 5, isTop = true, teamId = 1L,
                battingOrder = 7, outPlayerId = 107L, inPlayerId = 110L,
                type = "代打", oldPosition = "レフト", newPosition = "レフト"
            )
        )
        assertEquals("PH→左", ScoreStatsUtils.formatPositionHistory("レフト", phSubs, playerId = 110L))
    }

    @Test
    fun formatAtBatBadge_supportsGroundRuleDouble() {
        val grd = sampleRecord(10L, playResultType = "安打", playResultDetail = "エンタイトル二塁打", fielderInvolved = 9)
        assertEquals(AtBatBadge("右2", AtBatBadgeCategory.HIT), ScoreStatsUtils.formatAtBatBadge(grd))
    }

    @Test
    fun isPlayDetailEnabled_checksBaseRunnersForDroppedThirdStrikeAndSacFly() {
        // 振り逃げ: 無死・1死で1塁走者ありは不可、2死または1塁空きなら可
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("振り逃げ(セーフ)", outs = 0, hasRunners = true, hasRunner1 = true, hasRunner2 = false, hasRunner3 = false))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("振り逃げ(アウト)", outs = 1, hasRunners = true, hasRunner1 = true, hasRunner2 = false, hasRunner3 = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("振り逃げ(セーフ)", outs = 2, hasRunners = true, hasRunner1 = true, hasRunner2 = false, hasRunner3 = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("振り逃げ(アウト)", outs = 1, hasRunners = true, hasRunner1 = false, hasRunner2 = true, hasRunner3 = false))

        // 犠飛: 1塁走者のみでは不可、2塁または3塁走者あり(<2死)で可
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 0, hasRunners = true, hasRunner1 = true, hasRunner2 = false, hasRunner3 = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 1, hasRunners = true, hasRunner1 = false, hasRunner2 = true, hasRunner3 = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 0, hasRunners = true, hasRunner1 = false, hasRunner2 = false, hasRunner3 = true))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("犠飛", outs = 2, hasRunners = true, hasRunner1 = false, hasRunner2 = false, hasRunner3 = true))
    }

    @Test
    fun availableRunnerEvents_filtersByContextAndRunnerCount() {
        val afterHit = availableRunnerEvents(RunnerEventContext.AFTER_BATTED_PLAY, runnerCount = 2)
        assertEquals(
            listOf("送球間進塁", "送球エラー進塁", "走塁妨害", "挟殺", "オーバーラン死", "走塁死", "守備妨害", "ボールデッド"),
            afterHit
        )
        assertFalse("けん制悪送球" in afterHit)
        assertFalse("盗塁" in afterHit)
        assertFalse("暴投" in afterHit)

        val afterWalk = availableRunnerEvents(RunnerEventContext.AFTER_WALK_OR_DTS, runnerCount = 2)
        assertTrue("暴投" in afterWalk)
        assertTrue("捕逸" in afterWalk)
        assertFalse("けん制悪送球" in afterWalk)

        val pickoff = availableRunnerEvents(RunnerEventContext.PICKOFF, runnerCount = 1)
        assertEquals(listOf("牽制死", "けん制悪送球", "挟殺", "走塁死"), pickoff)
        assertEquals("牽制死", defaultRunnerEventForContext(RunnerEventContext.PICKOFF))
        assertEquals("けん制悪送球", defaultRunnerEventForContext(RunnerEventContext.PICKOFF, preferredEvent = "けん制悪送球"))

        val generalSingle = availableRunnerEvents(RunnerEventContext.GENERAL, runnerCount = 1)
        assertFalse("重盗" in generalSingle)
        assertFalse("離塁アウト" in generalSingle)
        assertTrue("暴投" in generalSingle)
        assertTrue("捕逸" in generalSingle)
        assertTrue("走塁妨害" in generalSingle)
        assertTrue("守備妨害" in generalSingle)

        val generalMulti = availableRunnerEvents(RunnerEventContext.GENERAL, runnerCount = 2)
        assertTrue("重盗" in generalMulti)
    }

    @Test
    fun shouldAllowFollowUpRunnerEvent_disablesDeadBallAndStopPlays() {
        // 死球・敬遠・本塁打・エンタイトル二塁打・打撃妨害・通常三振は残塁があっても不可
        val deadPlays = listOf("本塁打", "エンタイトル二塁打", "死球", "敬遠", "申告敬遠", "打撃妨害", "見逃し三振", "空振り三振")
        deadPlays.forEach { detail ->
            assertFalse(
                "detail=$detail should disallow follow-up",
                shouldAllowFollowUpRunnerEvent(
                    outsBefore = 0,
                    batterDest = 1,
                    hasRunner1 = true,
                    runner1Dest = 2,
                    hasRunner2 = false,
                    runner2Dest = null,
                    hasRunner3 = false,
                    runner3Dest = null,
                    playDetail = detail
                )
            )
        }
        // 単打・四球・振り逃げ(セーフ)はインプレーなので可
        assertTrue(
            shouldAllowFollowUpRunnerEvent(
                outsBefore = 0, batterDest = 1,
                hasRunner1 = false, runner1Dest = null,
                hasRunner2 = false, runner2Dest = null,
                hasRunner3 = false, runner3Dest = null,
                playDetail = "単打"
            )
        )
        assertTrue(
            shouldAllowFollowUpRunnerEvent(
                outsBefore = 1, batterDest = 1,
                hasRunner1 = false, runner1Dest = null,
                hasRunner2 = false, runner2Dest = null,
                hasRunner3 = false, runner3Dest = null,
                playDetail = "四球"
            )
        )
        assertEquals(RunnerEventContext.AFTER_WALK_OR_DTS, resolveRunnerEventContextForPlay("四球"))
        assertEquals(RunnerEventContext.AFTER_BATTED_PLAY, resolveRunnerEventContextForPlay("単打"))
    }

    @Test
    fun hasRunnerOvertake_detectsInvalidOvertakeAndAllowsValidCases() {
        // 1塁走者→3塁、2塁走者→2塁のまま = 追い越し
        assertTrue(hasRunnerOvertake(batterDest = null, runner1Dest = 3, runner2Dest = 2, runner3Dest = null))
        // 打者→2塁、1塁走者→1塁のまま = 追い越し
        assertTrue(hasRunnerOvertake(batterDest = 2, runner1Dest = 1, runner2Dest = null, runner3Dest = null))
        // 2塁・3塁同時生還 = 正常
        assertFalse(hasRunnerOvertake(batterDest = 2, runner1Dest = null, runner2Dest = 4, runner3Dest = 4))
        // 2塁走者がアウト(0)、1塁走者が3塁 = 正常
        assertFalse(hasRunnerOvertake(batterDest = 1, runner1Dest = 3, runner2Dest = 0, runner3Dest = null))
    }

    @Test
    fun applyPlayRecordEdit_updatesRunnerEventDetailAndMovementCause() {
        val wpRecord = sampleRecord(
            id = 50L,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "暴投"
        ).copy(
            eventType = PitchRecord.EVENT_RUNNER,
            isPending = true,
            runnerMovements = listOf(
                RunnerMovement(playerId = 101L, fromBase = 2, toBase = 3, isOut = false, cause = "WP")
            )
        )
        val edited = applyPlayRecordEdit(
            record = wpRecord,
            selectedFielders = emptyList(),
            memo = "コーチ確認済み",
            isPending = false,
            newRunnerEventDetail = "捕逸"
        )
        assertEquals("捕逸", edited.playResultDetail)
        assertFalse(edited.isPending)
        assertEquals("PB", edited.runnerMovements.first().cause)
    }

    @Test
    fun formatAtBatBadge_supportsBuntFail() {
        val buntFail = sampleRecord(60L, playResultType = "アウト", playResultDetail = "バント失敗", fielderInvolved = 1)
        assertEquals(AtBatBadge("投バ失", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatAtBatBadge(buntFail))
    }

    @Test
    fun extractCurrentAtBatPitchSymbols_extractsOnlyOngoingAtBatPitches() {
        val records = listOf(
            // 前の打席（確定済み）
            sampleRecord(1L, pitchResult = "ボール", playResultType = null, playResultDetail = null),
            sampleRecord(2L, pitchResult = "インプレイ", playResultType = "安打", playResultDetail = "単打"),
            // 現在の打席（進行中）
            sampleRecord(3L, pitchResult = "ボール", playResultType = null, playResultDetail = null),
            sampleRecord(4L, pitchResult = "ストライク", playResultType = null, playResultDetail = null)
                .copy(pitchSubType = PitchRecord.PITCH_SUB_CALLED),
            sampleRecord(5L, pitchResult = "ファウル", playResultType = null, playResultDetail = null)
                .copy(pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL),
            sampleRecord(6L, pitchResult = "ストライク", playResultType = null, playResultDetail = null)
                .copy(pitchSubType = PitchRecord.PITCH_SUB_SWING)
        )
        val symbols = ScoreStatsUtils.extractCurrentAtBatPitchSymbols(records, inning = 1, isTop = true)
        assertEquals(listOf("●", "○", "◬", "×"), symbols)
    }

    @Test
    fun formatPlayLogBadge_distinguishesHitsOutsRunnerEventsAndPlainPitches() {
        val plainBall = sampleRecord(70L, pitchResult = "ボール", playResultType = null, playResultDetail = null)
        assertEquals(null, ScoreStatsUtils.formatPlayLogBadge(plainBall))

        val single = sampleRecord(71L, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 7)
        assertEquals(AtBatBadge("左安", AtBatBadgeCategory.HIT), ScoreStatsUtils.formatPlayLogBadge(single))

        val delayedSteal = sampleRecord(72L, pitchResult = "走塁イベント", playResultType = "その他", playResultDetail = "ディレードスチール")
            .copy(eventType = PitchRecord.EVENT_RUNNER)
        assertEquals(AtBatBadge("DS", AtBatBadgeCategory.WALK), ScoreStatsUtils.formatPlayLogBadge(delayedSteal))

        val caughtStealing = sampleRecord(73L, pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "盗塁死")
            .copy(eventType = PitchRecord.EVENT_RUNNER)
        assertEquals(AtBatBadge("盗死", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatPlayLogBadge(caughtStealing))
    }

    @Test
    fun threeBuntFailure_isIncludedInStrikeoutsAndOuts() {
        assertTrue("スリーバント失敗" in PlayClassification.STRIKEOUT_DETAILS)
        assertTrue("スリーバント失敗" in PlayClassification.STRIKEOUT_OUT_DETAILS)

        val rec = sampleRecord(
            80L,
            pitchResult = "ストライク",
            playResultType = "アウト",
            playResultDetail = "スリーバント失敗"
        ).copy(pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL)

        val bStats = ScoreStatsUtils.calculateBatterStats(listOf(rec), batterId = 101L)
        assertEquals(1, bStats.pa)
        assertEquals(1, bStats.ab)
        assertEquals(1, bStats.strikeouts)

        val pStats = ScoreStatsUtils.calculatePitcherStats(listOf(rec), pitcherId = 201L)
        assertEquals(1, pStats.strikeouts)
        assertEquals(1, pStats.outsRecorded)
    }

    @Test
    fun triplePlay_requiresZeroOutsAndTwoRunners_andAddsThreeOuts() {
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("三重殺", outs = 1, hasRunners = true, hasRunner1 = true, hasRunner2 = true, hasRunner3 = false))
        assertFalse(ScoreStatsUtils.isPlayDetailEnabled("三重殺", outs = 0, hasRunners = true, hasRunner1 = true, hasRunner2 = false, hasRunner3 = false))
        assertTrue(ScoreStatsUtils.isPlayDetailEnabled("三重殺", outs = 0, hasRunners = true, hasRunner1 = true, hasRunner2 = true, hasRunner3 = false))

        val tpRecord = sampleRecord(
            90L,
            playResultType = "アウト",
            playResultDetail = "三重殺",
            fielderInvolved = 5
        )
        assertEquals(3, ScoreStatsUtils.calculateOutsAdded(tpRecord))
        assertEquals(AtBatBadge("三三", AtBatBadgeCategory.OUT), ScoreStatsUtils.formatAtBatBadge(tpRecord))

        val pStats = ScoreStatsUtils.calculatePitcherStats(listOf(tpRecord), pitcherId = 201L)
        assertEquals(3, pStats.outsRecorded)
    }

    @Test
    fun calculateBatterStats_excludesInterferenceFromAtBats() {
        val records = listOf(
            sampleRecord(1, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 6),
            sampleRecord(2, playResultType = "その他", playResultDetail = "打撃妨害"),
            sampleRecord(3, playResultType = "その他", playResultDetail = "走塁妨害")
        )
        val stats = ScoreStatsUtils.calculateBatterStats(records, 101L)
        assertEquals(1, stats.ab)
    }

    @Test
    fun formatPlayLogBadge_matchesBothPickoffRundownWordings() {
        listOf("挟殺死", "挟殺(アウト)").forEach { detail ->
            val r = sampleRecord(1, pitchResult = "走塁イベント", playResultDetail = detail)
                .copy(eventType = PitchRecord.EVENT_RUNNER)
            assertEquals("走死", ScoreStatsUtils.formatPlayLogBadge(r)?.label)
        }
    }

    @Test
    fun isCountedPitch_respectsIsPitchCountedAndNonPitchEvents() {
        assertFalse(ScoreStatsUtils.isCountedPitch(sampleRecord(1, pitchResult = "ボール").copy(isPitchCounted = false)))
        assertFalse(ScoreStatsUtils.isCountedPitch(sampleRecord(2, pitchResult = "チェンジ").copy(eventType = PitchRecord.EVENT_INNING_CHANGE)))
        assertFalse(ScoreStatsUtils.isCountedPitch(sampleRecord(3, pitchResult = "選手交代").copy(eventType = PitchRecord.EVENT_SUBSTITUTION)))
        assertFalse(ScoreStatsUtils.isCountedPitch(sampleRecord(4, pitchResult = "牽制")))
        assertFalse(ScoreStatsUtils.isCountedPitch(sampleRecord(5, pitchResult = "ボール", playResultDetail = "申告敬遠")))
        assertTrue(
            ScoreStatsUtils.isCountedPitch(
                sampleRecord(6, pitchResult = "走塁イベント", pitchNumberInAtBat = 1)
                    .copy(eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true)
            )
        )
        assertFalse(
            ScoreStatsUtils.isCountedPitch(
                sampleRecord(7, pitchResult = "走塁イベント", pitchNumberInAtBat = 1)
                    .copy(eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = false)
            )
        )
        assertFalse(
            ScoreStatsUtils.isCountedPitch(
                sampleRecord(8, pitchResult = "走塁イベント", pitchNumberInAtBat = 0)
                    .copy(eventType = PitchRecord.EVENT_RUNNER, isPitchCounted = true)
            )
        )
        assertTrue(ScoreStatsUtils.isCountedPitch(sampleRecord(9, pitchResult = "ストライク").copy(isPitchCounted = true)))
    }

    @Test
    fun calculateOutsAdded_prioritizesRunnerMovementsOverPlayResult() {
        val hitWithRunnerOut = sampleRecord(
            1, playResultType = "安打", playResultDetail = "単打", outsRecorded = null
        ).copy(
            runnerMovements = listOf(
                RunnerMovement(playerId = 101L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 102L, fromBase = 1, toBase = 2, isOut = true)
            )
        )
        assertEquals(1, ScoreStatsUtils.calculateOutsAdded(hitWithRunnerOut))

        val strikeoutDoublePlay = sampleRecord(
            2, pitchResult = "ストライク", playResultType = "アウト", playResultDetail = "空振り三振", outsRecorded = null
        ).copy(
            runnerMovements = listOf(
                RunnerMovement(playerId = 101L, fromBase = 0, toBase = 0, isOut = true),
                RunnerMovement(playerId = 102L, fromBase = 1, toBase = 2, isOut = true)
            )
        )
        assertEquals(2, ScoreStatsUtils.calculateOutsAdded(strikeoutDoublePlay))

        val fieldersChoiceOut = sampleRecord(
            3, playResultType = "野選", playResultDetail = "野選", outsRecorded = null
        ).copy(
            runnerMovements = listOf(
                RunnerMovement(playerId = 101L, fromBase = 0, toBase = 1, isOut = false),
                RunnerMovement(playerId = 102L, fromBase = 1, toBase = 2, isOut = true)
            )
        )
        assertEquals(1, ScoreStatsUtils.calculateOutsAdded(fieldersChoiceOut))

        val doubleOutRunnerEvent = sampleRecord(
            4, pitchResult = "走塁イベント", playResultType = "アウト", playResultDetail = "挟殺死", outsRecorded = null
        ).copy(
            eventType = PitchRecord.EVENT_RUNNER,
            runnerMovements = listOf(
                RunnerMovement(playerId = 102L, fromBase = 1, toBase = 2, isOut = true),
                RunnerMovement(playerId = 103L, fromBase = 3, toBase = 4, isOut = true)
            )
        )
        assertEquals(2, ScoreStatsUtils.calculateOutsAdded(doubleOutRunnerEvent))
    }

    @Test
    fun calculateBatterStats_obpExcludesSacBuntAndInterferenceAndIncludesSacFly() {
        val records = listOf(
            sampleRecord(1, playResultType = "安打", playResultDetail = "単打", fielderInvolved = 9),
            sampleRecord(2, pitchResult = "ボール", playResultType = "四死球", playResultDetail = "四球"),
            sampleRecord(3, playResultType = "アウト", playResultDetail = "犠飛", fielderInvolved = 8),
            sampleRecord(4, playResultType = "アウト", playResultDetail = "犠打", fielderInvolved = 1),
            sampleRecord(5, playResultType = "その他", playResultDetail = "打撃妨害")
        )
        val stats = ScoreStatsUtils.calculateBatterStats(records, 101L)
        assertEquals(5, stats.pa)
        assertEquals(1, stats.ab)
        assertEquals(1, stats.hits)
        assertEquals(1, stats.walks)
        assertEquals(".667", stats.obpDisplay)
    }

    @Test
    fun calculateRemainingMinutes_handlesMidnightWrapAround() {
        // 23:30 (1410) -> 00:30 (30) は日跨ぎで残り60分
        assertEquals(60, ScoreStatsUtils.calculateRemainingMinutes("00:30", 23 * 60 + 30))
        // 通常の日中（12:00 -> 10:00 終了済み）は0分
        assertEquals(0, ScoreStatsUtils.calculateRemainingMinutes("10:00", 12 * 60))
    }

    @Test
    fun extractFielderNumbers_preservesTenFielderWithoutSplitting() {
        assertEquals(listOf(3, 10), extractFielderNumbers("3-10"))
        assertEquals(listOf(10, 4, 3), extractFielderNumbers("10・4-3"))
        assertEquals(listOf(3), extractFielderNumbers("3-10", maxFielders = 9))
        assertEquals(listOf(6, 10), extractFielderNumbers("6→10"))
    }

    @Test
    fun hasRunnerOvertake_detectsImplicitStayOnBaseWhenDestIsNull() {
        // 2塁走者が暗黙据え置き(dest=null, hasRunner2=true)、1塁走者が3塁へ → 追い越し
        assertTrue(
            hasRunnerOvertake(
                batterDest = null,
                runner1Dest = 3,
                runner2Dest = null,
                runner3Dest = null,
                hasRunner1 = true,
                hasRunner2 = true,
                hasRunner3 = false
            )
        )
        // 1塁走者が暗黙据え置き(dest=null, hasRunner1=true)、打者が2塁へ → 追い越し
        assertTrue(
            hasRunnerOvertake(
                batterDest = 2,
                runner1Dest = null,
                runner2Dest = null,
                runner3Dest = null,
                hasRunner1 = true,
                hasRunner2 = false,
                hasRunner3 = false
            )
        )
        // 2塁に走者がいない(hasRunner2=false)なら1塁走者の3塁進塁は正常
        assertFalse(
            hasRunnerOvertake(
                batterDest = null,
                runner1Dest = 3,
                runner2Dest = null,
                runner3Dest = null,
                hasRunner1 = true,
                hasRunner2 = false,
                hasRunner3 = false
            )
        )
    }

    @Test
    fun resolveAtBatIsEarnedRun_unifiesDroppedThirdStrikeWildPitchAndPassedBall() {
        // 捕逸由来は非自責
        assertFalse(
            PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)",
                memo = "捕逸",
                defaultValue = true
            )
        )
        // 暴投由来は自責
        assertTrue(
            PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)",
                memo = "暴投",
                defaultValue = false
            )
        )
        // 原因未指定は defaultValue を尊重
        assertFalse(
            PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = "その他",
                playResultDetail = "振り逃げ(セーフ)",
                defaultValue = false
            )
        )
        assertTrue(
            PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = "安打",
                playResultDetail = "単打",
                defaultValue = true
            )
        )
        // 小文字 pb / wp も判定対象
        assertFalse(
            PlayClassification.resolveDroppedThirdStrikeIsEarnedRun(
                playResultDetail = "振り逃げ(セーフ)",
                memo = "pb",
                defaultValue = true
            )
        )
        assertTrue(
            PlayClassification.resolveDroppedThirdStrikeIsEarnedRun(
                playResultDetail = "振り逃げ(セーフ)",
                memo = "wp",
                defaultValue = false
            )
        )
    }

    @Test
    fun fielderTenHelpers_preservePositionTenInFormattingAndEdits() {
        assertEquals("-10 T.O", formatOverrunOutSequence(10))
        assertEquals("10・4-3", formatPlaySequenceWithDeflections(listOf(10, 4, 3), setOf(0)))
        val rec = sampleRecord(id = 99L, playResultType = "アウト", playResultDetail = "ゴロ", fielderInvolved = 6)
        val edited = applyPlayRecordEdit(
            record = rec,
            selectedFielders = listOf(10, 3),
            memo = "",
            isPending = false
        )
        assertEquals("10-3", edited.playSequence)
        assertEquals(10, edited.fielderInvolved)
    }

    @Test
    fun formatPlaySequenceWithDeflections_remapsBoundaryIndicesWhenFilteringOutOfRange() {
        // [6, 99, 4, 3] で 99 が除外された場合、6 と 4 の間の境界(0 or 1)が維持されて "6・4-3" になる
        assertEquals(
            "6・4-3",
            formatPlaySequenceWithDeflections(
                selectedFielders = listOf(6, 99, 4, 3),
                deflectedBoundaryIndices = setOf(0)
            )
        )
        assertEquals(
            "6・4-3",
            formatPlaySequenceWithDeflections(
                selectedFielders = listOf(6, 99, 4, 3),
                deflectedBoundaryIndices = setOf(1)
            )
        )
        // 先頭が除外されても残存要素間に誤った中点が付かない
        assertEquals(
            "4-3",
            formatPlaySequenceWithDeflections(
                selectedFielders = listOf(99, 4, 3),
                deflectedBoundaryIndices = setOf(0)
            )
        )
    }
}
