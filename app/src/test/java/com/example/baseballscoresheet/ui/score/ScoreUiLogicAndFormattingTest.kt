package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreUiLogicAndFormattingTest {

    private val players = listOf(
        Player(1L, 10L, "山田太郎", "", 1, "右投右打", "ショート"),
        Player(2L, 10L, "佐藤花子", "", 2, "右投左打", "センター"),
        Player(3L, 10L, "仮選手A", "", 3, "右投右打", "控え", isTemporary = true),
        Player(4L, 10L, "他試合仮選手", "", 4, "右投右打", "控え", isTemporary = true),
        Player(5L, 20L, "相手投手", "", 18, "右投右打", "ピッチャー")
    )

    private fun baseRecord(
        id: Long = 1L,
        inning: Int = 2,
        isTop: Boolean = true,
        batterId: Long = 1L,
        eventType: String = PitchRecord.EVENT_AT_BAT,
        pitchResult: String = "インプレイ",
        pitchSubType: String? = null,
        playResultType: String? = "安打",
        playResultDetail: String? = "単打",
        battedBallType: String? = null,
        playSequence: String? = null,
        runsScored: Int = 0,
        battingOrder: Int? = 1,
        subNewPlayerId: Long? = null,
        memo: String = ""
    ) = PitchRecord(
        id = id,
        gameId = 100L,
        inning = inning,
        isTop = isTop,
        batterId = batterId,
        pitcherId = 5L,
        pitchNumberInAtBat = 3,
        pitchResult = pitchResult,
        pitchSubType = pitchSubType,
        playResultType = playResultType,
        playResultDetail = playResultDetail,
        battedBallType = battedBallType,
        playSequence = playSequence,
        runsScored = runsScored,
        runnerStatusBefore = "000",
        runnerStatusAfter = "000",
        eventType = eventType,
        battingOrder = battingOrder,
        subNewPlayerId = subNewPlayerId,
        memo = memo
    )

    @Test
    fun formatRecordSummary_formatsAllEventTypesWithAndWithoutInning() {
        val inningChange = baseRecord(
            eventType = PitchRecord.EVENT_INNING_CHANGE,
            pitchResult = "チェンジ",
            playResultType = "その他",
            playResultDetail = "攻守交代"
        )
        assertEquals("[2表] 攻守交代", formatRecordSummary(inningChange, players, includeInning = true))
        assertEquals("攻守交代", formatRecordSummary(inningChange, players, includeInning = false))

        val sub = baseRecord(
            eventType = PitchRecord.EVENT_SUBSTITUTION,
            pitchResult = "選手交代",
            playResultType = "その他",
            playResultDetail = "代打",
            batterId = 1L,
            subNewPlayerId = 2L,
            battingOrder = 3
        )
        assertEquals("[2表] 代打：(3番) 山田太郎→佐藤花子", formatRecordSummary(sub, players, includeInning = true))

        val runner = baseRecord(
            isTop = false,
            eventType = PitchRecord.EVENT_RUNNER,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "盗塁",
            runsScored = 1
        )
        assertEquals("[2裏] 山田太郎：盗塁 (+1点)", formatRecordSummary(runner, players, includeInning = true))

        val atBat = baseRecord(
            eventType = PitchRecord.EVENT_AT_BAT,
            playResultDetail = "ゴロ",
            battedBallType = "ゴロ",
            playSequence = "6-3",
            runsScored = 1
        )
        assertEquals("山田太郎：ゴロ[ゴロ] (6-3) (+1点)", formatRecordSummary(atBat, players, includeInning = false))

        val pitchSwing = baseRecord(
            eventType = PitchRecord.EVENT_PITCH,
            pitchResult = "ストライク",
            pitchSubType = PitchRecord.PITCH_SUB_SWING,
            playResultType = null,
            playResultDetail = null
        )
        assertEquals("山田太郎 (3球目)：ストライク(空振)", formatRecordSummary(pitchSwing, players, includeInning = false))

        val pitchCalledStrikeout = baseRecord(
            batterId = 999L,
            eventType = PitchRecord.EVENT_PITCH,
            pitchResult = "ストライク",
            pitchSubType = PitchRecord.PITCH_SUB_CALLED,
            playResultType = "アウト",
            playResultDetail = "見逃し三振"
        )
        assertEquals("打者 (3球目)：ストライク(見逃) → 見逃し三振", formatRecordSummary(pitchCalledStrikeout, players, includeInning = false))
    }

    @Test
    fun formatSubstitutionSummary_handlesDefenseChangeArrowsAndFallbacks() {
        val defenseChange = baseRecord(
            eventType = PitchRecord.EVENT_SUBSTITUTION,
            playResultDetail = "守備変更",
            batterId = 1L,
            subNewPlayerId = 1L,
            memo = "遊→二"
        )
        assertEquals("守備変更：山田太郎 [遊→二]", formatSubstitutionSummary(defenseChange, players))

        val samePlayer = baseRecord(
            eventType = PitchRecord.EVENT_SUBSTITUTION,
            playResultDetail = "守備交代",
            batterId = 1L,
            subNewPlayerId = 1L,
            battingOrder = 4
        )
        assertEquals("守備交代：(4番) 山田太郎", formatSubstitutionSummary(samePlayer, players))

        val onlyIn = baseRecord(
            eventType = PitchRecord.EVENT_SUBSTITUTION,
            playResultDetail = "投手交代",
            batterId = 999L,
            subNewPlayerId = 2L,
            battingOrder = null
        )
        assertEquals("投手交代：佐藤花子", formatSubstitutionSummary(onlyIn, players))

        val customDetail = baseRecord(
            eventType = PitchRecord.EVENT_SUBSTITUTION,
            playResultDetail = "特別交代",
            batterId = 1L,
            subNewPlayerId = 2L,
            memo = "延長"
        )
        assertEquals("特別交代：山田太郎→佐藤花子 [延長]", formatSubstitutionSummary(customDetail, players))
    }

    @Test
    fun matrixCellHelpers_resolveCategoryAndLabel() {
        val sacBunt = baseRecord(playResultType = "アウト", playResultDetail = "犠打")
        assertEquals(AtBatBadgeCategory.WALK, resolveMatrixCellCategory(sacBunt))

        val hit = baseRecord(playResultType = "安打", playResultDetail = "単打")
        assertEquals(AtBatBadgeCategory.HIT, resolveMatrixCellCategory(hit))
        assertTrue(formatMatrixCellLabel(hit).isNotBlank())

        val out = baseRecord(playResultType = "アウト", playResultDetail = "ゴロ")
        assertEquals(AtBatBadgeCategory.OUT, resolveMatrixCellCategory(out))

        // その他カテゴリとフォールバックラベル
        val otherDetail = baseRecord(playResultType = "その他", playResultDetail = "あいうえおか")
        assertEquals(AtBatBadgeCategory.OTHER, resolveMatrixCellCategory(otherDetail))
        assertEquals("あいうえおか", formatMatrixCellLabel(otherDetail))

        val runnerFallback = baseRecord(
            eventType = PitchRecord.EVENT_RUNNER,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "盗塁+送球エラー"
        )
        assertEquals("盗塁+送", formatMatrixCellLabel(runnerFallback))

        val fallbackTypeOnly = baseRecord(
            eventType = PitchRecord.EVENT_RUNNER,
            pitchResult = "走塁イベント",
            playResultType = "四死球",
            playResultDetail = ""
        )
        assertEquals("四死球", formatMatrixCellLabel(fallbackTypeOnly))

        val fallbackEmpty = baseRecord(
            eventType = PitchRecord.EVENT_RUNNER,
            pitchResult = "走塁イベント",
            playResultType = null,
            playResultDetail = ""
        )
        assertEquals("済", formatMatrixCellLabel(fallbackEmpty))
    }

    @Test
    fun playButtonLayoutHelpers_labelsAndInfieldFlyBoundary() {
        assertEquals("ダブルスチール", runnerEventDisplayLabel("重盗"))
        assertEquals("暴投（WP）", runnerEventDisplayLabel("暴投"))
        assertEquals("捕逸（PB）", runnerEventDisplayLabel("捕逸"))
        assertEquals("盗塁", runnerEventDisplayLabel("盗塁"))

        // インフィールドフライ: 0〜1死 かつ 1・2塁（満塁含む）のみ true
        assertTrue(isInfieldFlyAvailable(outs = 0, r1 = true, r2 = true, r3 = false))
        assertTrue(isInfieldFlyAvailable(outs = 1, r1 = true, r2 = true, r3 = true))
        assertFalse(isInfieldFlyAvailable(outs = 2, r1 = true, r2 = true, r3 = true))
        assertFalse(isInfieldFlyAvailable(outs = 0, r1 = true, r2 = false, r3 = true))
        assertFalse(isInfieldFlyAvailable(outs = 0, r1 = false, r2 = true, r3 = true))
        assertFalse(isInfieldFlyAvailable(outs = 0, r1 = true, r2 = false, r3 = false))
    }

    @Test
    fun routeHelpers_detectDuplicatesAndApplyTapsAcrossModes() {
        assertFalse(hasConsecutiveDuplicateFielder(emptyList()))
        assertFalse(hasConsecutiveDuplicateFielder(listOf(6, 4, 3)))
        assertFalse(hasConsecutiveDuplicateFielder(listOf(1, 3, 6, 3)))
        assertTrue(hasConsecutiveDuplicateFielder(listOf(6, 6, 3)))

        // allowChaining = false は常に単一置換
        assertEquals(listOf(8) to false, applyFielderTapToRoute(listOf(7), 8, false, false, false, false))

        // isHit = true は最大2野手（野手間）、3人目タップでリセット、連続同一は無視
        assertEquals(listOf(7, 8) to false, applyFielderTapToRoute(listOf(7), 8, true, true, false, false))
        assertEquals(listOf(7) to false, applyFielderTapToRoute(listOf(7), 7, true, true, false, false))
        assertEquals(listOf(9) to false, applyFielderTapToRoute(listOf(7, 8), 9, true, true, false, false))

        // autoCompleteGroundOut: 一塁手(3)は自動補完せず単一、自動補完後の3再タップで自動補完フラグ解除
        assertEquals(listOf(3) to false, applyFielderTapToRoute(emptyList(), 3, true, false, true, false))
        assertEquals(listOf(6, 3) to true, applyFielderTapToRoute(emptyList(), 6, true, false, true, false))
        assertEquals(listOf(6, 3) to false, applyFielderTapToRoute(listOf(6, 3), 3, true, false, true, true))
        assertEquals(listOf(6, 4) to false, applyFielderTapToRoute(listOf(6, 3), 4, true, false, true, true))
    }

    @Test
    fun scoreEntryHelpers_overtakeOutsThirdOutRunAndContextHelpers() {
        // 追い越し判定: 同時本塁生還(4,4)やアウト(0)は許容、前位より先へ進んだ場合のみ true
        assertFalse(hasRunnerOvertake(batterDest = 1, runner1Dest = 2, runner2Dest = 3, runner3Dest = 4))
        assertFalse(hasRunnerOvertake(batterDest = 4, runner1Dest = 4, runner2Dest = 0, runner3Dest = 4))
        assertTrue(hasRunnerOvertake(batterDest = 2, runner1Dest = 1, runner2Dest = null, runner3Dest = null))
        assertTrue(hasRunnerOvertake(batterDest = 1, runner1Dest = 3, runner2Dest = 2, runner3Dest = null))

        // 新規アウト数と3アウト超過判定
        assertEquals(
            2,
            countNewOutsInPlay(
                batterDest = 0,
                hasRunner1 = true,
                runner1Dest = 0,
                hasRunner2 = true,
                runner2Dest = 3,
                hasRunner3 = false,
                runner3Dest = null
            )
        )
        assertFalse(isOutsExceeded(outsBefore = 1, newOuts = 2))
        assertTrue(isOutsExceeded(outsBefore = 2, newOuts = 2))

        // 第3アウト無効得点: 2死で打者ゴロアウト＋3塁走者生還 → 無効(true)
        assertTrue(
            hasInvalidThirdOutRun(
                outsBefore = 2,
                batterDest = 0,
                hasRunner1 = false,
                runner1Dest = null,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "ゴロ"
            )
        )
        // 2死でフォースアウトによる第3アウト＋生還 → 無効(true)
        assertTrue(
            hasInvalidThirdOutRun(
                outsBefore = 2,
                batterDest = 1,
                hasRunner1 = true,
                runner1Dest = 0,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = true,
                detail = "単打"
            )
        )
        // 2死で非フォース（タイミングプレー: 単打で1塁走者が3塁タッチアウト、3塁走者生還）→ 有効(false)
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 2,
                batterDest = 1,
                hasRunner1 = true,
                runner1Dest = 0,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "単打"
            )
        )
        // 第3アウトにならない場合は false
        assertFalse(
            hasInvalidThirdOutRun(
                outsBefore = 1,
                batterDest = 0,
                hasRunner1 = false,
                runner1Dest = null,
                hasRunner2 = false,
                runner2Dest = null,
                hasRunner3 = true,
                runner3Dest = 4,
                isForceOut = false,
                detail = "ゴロ"
            )
        )

        // 文脈・初期選択・野手番号抽出
        assertEquals(RunnerEventContext.AFTER_WALK_OR_DTS, resolveRunnerEventContextForPlay("四球"))
        assertEquals(RunnerEventContext.AFTER_WALK_OR_DTS, resolveRunnerEventContextForPlay("振り逃げ(セーフ)"))
        assertEquals(RunnerEventContext.AFTER_BATTED_PLAY, resolveRunnerEventContextForPlay("単打"))

        assertEquals("送球間進塁", defaultRunnerEventForContext(RunnerEventContext.AFTER_BATTED_PLAY))
        assertEquals("牽制死", defaultRunnerEventForContext(RunnerEventContext.PICKOFF))
        assertEquals("暴投", defaultRunnerEventForContext(RunnerEventContext.GENERAL, preferredEvent = "暴投"))
        assertEquals("牽制死", defaultRunnerEventForContext(RunnerEventContext.PICKOFF, preferredEvent = "盗塁"))

        assertEquals(listOf(1, 4, 3), extractFielderNumbers("1・4-3"))
        assertEquals(listOf(6, 2, 5, 1, 4, 5), extractFielderNumbers("6.2.5.1.4-5 T.O"))
        assertEquals(listOf(3, 1), extractFielderNumbers("3-1A"))
        assertTrue(extractFielderNumbers(null).isEmpty())
    }

    @Test
    fun scoreEntryUiState_gameRosterPitchersAndNullGameBuild() {
        val game = Game(id = 100L, date = "2026-12-20", visitorTeamId = 10L, homeTeamId = 20L, location = "", memo = "")
        val lineups = listOf(
            GameLineup(100L, 1L, 10L, 1, "ショート", isStarter = true, uniformNumber = 1),
            GameLineup(100L, 3L, 10L, 0, "控え", isStarter = false, uniformNumber = 3),
            GameLineup(100L, 5L, 20L, 1, "ピッチャー", isStarter = true, uniformNumber = 18)
        )
        val state = ScoreEntryUiState(
            game = game,
            allPlayers = players,
            lineups = lineups,
            visitorOrder = lineups.filter { it.teamId == 10L && it.battingOrder > 0 },
            homeOrder = lineups.filter { it.teamId == 20L && it.battingOrder > 0 },
            pitchRecords = listOf(baseRecord(id = 10L), baseRecord(id = 25L), baseRecord(id = 15L))
        )

        // 他試合の一時選手(id=4)は除外され、自試合ラインナップに含まれる一時選手(id=3)は含まれる
        assertEquals(listOf(1L, 2L, 3L), state.gameRosterForTeam(10L).map { it.id })
        assertEquals(5L, state.homeCurrentPitcher?.id)
        assertNull(state.visitorCurrentPitcher)
        assertEquals(25L, state.lastRecord?.id)

        // game == null のときは buildScoreSheet も null
        assertNull(ScoreEntryUiState(game = null).buildScoreSheet(isTop = true))
    }
}
