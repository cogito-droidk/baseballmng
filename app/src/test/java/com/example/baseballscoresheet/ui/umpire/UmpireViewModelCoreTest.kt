package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.data.PitcherStateSerializable
import com.example.baseballscoresheet.ui.components.stepClampedValue
import com.example.baseballscoresheet.data.UmpireSavedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UmpireViewModelCoreTest {

    @Test
    fun teamLabelsAndDefaultHomeTeam_resolveFallbacksAndAbbreviations() {
        val vm = UmpireViewModel()
        assertEquals("自チーム", vm.effectiveHomeTeamName())
        assertEquals("相手チーム", vm.effectiveVisitorTeamName())
        assertEquals("自", vm.effectiveHomeShortLabel())
        assertEquals("相", vm.effectiveVisitorShortLabel())

        vm.applyDefaultHomeTeam("東京グリーンズ", "東京G")
        assertEquals("東京グリーンズ", vm.homeTeamName)
        assertEquals("東京グリーンズ", vm.effectiveHomeTeamName())
        assertEquals("東京G", vm.effectiveHomeShortLabel())

        // ユーザーが手動で別のチーム名に変更したら既定略称ではなく先頭3文字を使う
        vm.homeTeamName = "横浜スターズ"
        assertEquals("横浜ス", vm.effectiveHomeShortLabel())

        // 既に homeTeamName が入力済みなら applyDefaultHomeTeam は上書きしない
        vm.applyDefaultHomeTeam("大阪タイガース", "大阪T")
        assertEquals("横浜スターズ", vm.homeTeamName)

        vm.visitorTeamName = "  千葉ロッテズ  "
        assertEquals("千葉ロ", vm.effectiveVisitorShortLabel())
    }

    @Test
    fun battingAndPitchingSide_matchesInningHalfAndFirstBattingFlag() {
        val vm = UmpireViewModel()

        // ビジター先攻 (デフォルト)
        vm.isHomeBattingFirst = false
        vm.isTopInning = true
        assertTrue(vm.isVisitorBatting)
        assertTrue(vm.isHomePitching)
        assertFalse(vm.isVisitorPitching)

        vm.isTopInning = false
        assertFalse(vm.isVisitorBatting)
        assertFalse(vm.isHomePitching)
        assertTrue(vm.isVisitorPitching)

        // ホーム先攻
        vm.isHomeBattingFirst = true
        vm.isTopInning = true
        assertFalse(vm.isVisitorBatting)
        assertTrue(vm.isVisitorPitching)
        assertFalse(vm.isHomePitching)

        vm.isTopInning = false
        assertTrue(vm.isVisitorBatting)
        assertTrue(vm.isHomePitching)
        assertFalse(vm.isVisitorPitching)
    }

    @Test
    fun incrementPitchCount_triggersWarningsOnlyAtExactLimits() {
        val vm = UmpireViewModel()
        vm.pitchLimit1 = 3
        vm.pitchLimit2 = 5

        assertNull(vm.incrementPitchCount()) // 1
        assertNull(vm.incrementPitchCount()) // 2
        assertEquals(3, vm.incrementPitchCount()) // 3 == limit1
        assertNull(vm.incrementPitchCount()) // 4
        assertEquals(5, vm.incrementPitchCount()) // 5 == limit2
        assertNull(vm.incrementPitchCount()) // 6
        assertEquals(6, vm.homePitchCount)
        assertEquals(0, vm.visitorPitchCount)
    }

    @Test
    fun handleOut_withoutIncrementPitch_preservesPitchCountBatterAndCountUntilThirdOut() {
        val vm = UmpireViewModel()
        vm.strikes = 1
        vm.balls = 2
        vm.batterNumber = 4

        val warn1 = vm.handleOut(incrementPitch = false)
        assertNull(warn1)
        assertEquals(1, vm.outs)
        assertEquals(0, vm.homePitchCount)
        assertEquals(4, vm.batterNumber)
        assertEquals(1, vm.strikes)
        assertEquals(2, vm.balls)

        vm.handleOut(incrementPitch = false)
        assertEquals(2, vm.outs)
        assertEquals(4, vm.batterNumber)

        // 3アウト目では攻守交代してカウント・打者番号リセット
        vm.handleOut(incrementPitch = false)
        assertEquals(0, vm.outs)
        assertEquals(0, vm.strikes)
        assertEquals(0, vm.balls)
        assertEquals(1, vm.batterNumber)
        assertFalse(vm.isTopInning)
        assertEquals(0, vm.homePitchCount)
    }

    @Test
    fun pitcherSwitchingAndUniformNumbers_manageListsAndUndoProperly() {
        val vm = UmpireViewModel()

        // 0番目で prev を押しても何もしない
        vm.selectPrevHomePitcher()
        vm.selectPrevVisitorPitcher()
        assertEquals(0, vm.homeCurrentPitcherIndex)
        assertEquals(0, vm.visitorCurrentPitcherIndex)

        vm.updateHomePitcherUniformNumber(0, "18")
        vm.updateHomePitcherUniformNumber(99, "99") // 範囲外は無視
        vm.homePitchCount = 25

        vm.selectNextHomePitcher()
        assertEquals(1, vm.homeCurrentPitcherIndex)
        assertEquals(2, vm.homePitchers.size)
        vm.updateHomePitcherUniformNumber(1, "11")
        assertEquals("11", vm.currentHomePitcher.uniformNumber)
        assertEquals(0, vm.homePitchCount)

        vm.selectPrevHomePitcher()
        assertEquals(0, vm.homeCurrentPitcherIndex)
        assertEquals("18", vm.currentHomePitcher.uniformNumber)
        assertEquals(25, vm.homePitchCount)

        // ビジター側も同様
        vm.updateVisitorPitcherUniformNumber(0, "1")
        vm.selectNextVisitorPitcher()
        assertEquals(1, vm.visitorCurrentPitcherIndex)
        assertEquals(2, vm.visitorPitchers.size)
        vm.undo()
        assertEquals(0, vm.visitorCurrentPitcherIndex)
        assertEquals(1, vm.visitorPitchers.size)
    }

    @Test
    fun historyCap_keepsAtMost100Snapshots() {
        val vm = UmpireViewModel()
        for (i in 1..105) {
            vm.saveHistory()
            vm.batterNumber = i
        }
        assertEquals(105, vm.batterNumber)

        repeat(100) { vm.undo() }
        // 105回保存 -> 最古5回分(1..5保存前)が破棄され、6回目のsaveHistory時の値(batterNumber=5)に戻る
        assertEquals(5, vm.batterNumber)

        // これ以上 undo しても変化しない
        vm.undo()
        assertEquals(5, vm.batterNumber)
    }

    @Test
    fun hasGameProgress_detectsEveryProgressCondition() {
        assertFalse(UmpireViewModel().hasGameProgress())
        assertTrue(UmpireViewModel().apply { strikes = 1 }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { balls = 1 }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { outs = 1 }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { inning = 2 }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { isTopInning = false }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { homePitchCount = 1 }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { visitorPitchCount = 1 }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { adjustCurrentInningScore(1) }.hasGameProgress())
        assertTrue(UmpireViewModel().apply { addQuickMemo(tag = "メモ") }.hasGameProgress())
    }

    @Test
    fun umpireSavedState_isInitialState_checksAllConditions() {
        val initial = UmpireViewModel().exportSavedState()
        assertTrue(initial.isInitialState())

        assertFalse(initial.copy(strikes = 1).isInitialState())
        assertFalse(initial.copy(balls = 1).isInitialState())
        assertFalse(initial.copy(outs = 1).isInitialState())
        assertFalse(initial.copy(inning = 2).isInitialState())
        assertFalse(initial.copy(isTopInning = false).isInitialState())
        assertFalse(initial.copy(visitorPitchers = listOf(PitcherStateSerializable("1", 1))).isInitialState())
        assertFalse(initial.copy(homePitchers = listOf(PitcherStateSerializable("1", 1))).isInitialState())
        assertFalse(initial.copy(visitorInningScores = listOf(1)).isInitialState())
        assertFalse(initial.copy(homeInningScores = listOf(1)).isInitialState())
        assertFalse(initial.copy(startTimeHour = 9).isInitialState())
    }

    @Test
    fun exportGameHistory_andFormatHistoryDate_produceExpectedOutput() {
        val vm = UmpireViewModel()
        vm.applyDefaultHomeTeam("グリーンズ", "GR")
        vm.inning = 5
        vm.adjustCurrentInningScore(2)

        val history = vm.exportGameHistory(
            title = "  練習試合  ",
            memo = "  ナイスゲーム  ",
            id = 1_700_000_000_000L
        )
        assertEquals("練習試合", history.title)
        assertEquals("ナイスゲーム", history.memo)
        assertEquals("グリーンズ", history.homeTeamName)
        assertEquals("相手チーム", history.visitorTeamName)
        assertEquals(2, history.visitorInningScores[4])

        val formatted = formatHistoryDate(1_700_000_000_000L)
        assertTrue(Regex("""\d{4}/\d{2}/\d{2} \d{2}:\d{2}""").matches(formatted))
    }

    @Test
    fun computeUmpireRemainingMinutes_futureStartTimeDoesNotWrapNegative() {
        val remaining = computeUmpireRemainingMinutes(
            startHour = 10,
            startMinute = 0,
            currentHour = 9,
            currentMinute = 0,
            durationMinutes = 90
        )
        assertTrue("Expected positive remaining time for future start, got $remaining", remaining > 0)
        assertEquals(150, remaining)
    }

    @Test
    fun stepClampedValue_preventsOverflowAndClampsOutOfRange() {
        assertEquals(Int.MAX_VALUE, stepClampedValue(Int.MAX_VALUE - 1, 5, 0, Int.MAX_VALUE))
        assertEquals(Int.MIN_VALUE, stepClampedValue(Int.MIN_VALUE + 1, -5, Int.MIN_VALUE, 0))
        assertEquals(10, stepClampedValue(5, 1, 10, 20))
    }

    @Test
    fun pitchLimitDefaults_andIncrementNotifiesOnceWithGeCheck() {
        val vm = UmpireViewModel()
        assertEquals(com.example.baseballscoresheet.data.TournamentRuleConfig.DEFAULT_PITCH_LIMIT_WARNING, vm.pitchLimit1)
        assertEquals(com.example.baseballscoresheet.data.TournamentRuleConfig.DEFAULT_PITCH_LIMIT_MAX, vm.pitchLimit2)

        vm.pitchLimit1 = 5
        vm.pitchLimit2 = 10
        vm.homePitchCount = 6 // 既に5超過でも >= で一度通知される（初期状態は表・後攻守備）
        assertEquals(7, vm.incrementPitchCount())
        assertEquals(null, vm.incrementPitchCount()) // 再通知されない
        assertEquals(null, vm.incrementPitchCount()) // 9
        assertEquals(10, vm.incrementPitchCount()) // 上限到達
        assertEquals(null, vm.incrementPitchCount()) // 再通知されない
    }

    @Test
    fun adjustCurrentInningScore_noOpBeyond15DoesNotSaveHistory_andRestoreStateClamps() {
        val vm = UmpireViewModel()
        vm.inning = 18
        vm.adjustCurrentInningScore(-1) // 0のままなので履歴を積まない
        vm.undo() // 例外が出ず変化しないこと
        assertEquals(0, vm.currentHalfInningScore())

        val invalid = vm.exportSavedState().copy(
            strikes = 9,
            balls = -3,
            outs = 5,
            batterNumber = 0,
            inning = 0,
            pitchLimit1 = 999,
            maxInnings = 99,
            durationMinutes = 5
        )
        vm.announced10Min = true
        vm.announced5Min = true
        vm.announcedEnd = true
        vm.restoreState(invalid)
        assertEquals(2, vm.strikes)
        assertEquals(0, vm.balls)
        assertEquals(2, vm.outs)
        assertEquals(1, vm.batterNumber)
        assertEquals(1, vm.inning)
        assertEquals(com.example.baseballscoresheet.data.TournamentRuleConfig.MAX_PITCH_LIMIT, vm.pitchLimit1)
        assertEquals(com.example.baseballscoresheet.data.TournamentRuleConfig.MAX_INNINGS, vm.maxInnings)
        assertEquals(com.example.baseballscoresheet.data.TournamentRuleConfig.MIN_DURATION_MINUTES, vm.durationMinutes)
        assertFalse(vm.announced10Min)
        assertFalse(vm.announced5Min)
        assertFalse(vm.announcedEnd)
    }

    @Test
    fun restoreState_preMarksPitchersAlreadyAtOrAboveLimitAsNotified() {
        val vm = UmpireViewModel()
        val saved = vm.exportSavedState().copy(
            pitchLimit1 = 50,
            pitchLimit2 = 70,
            homePitchers = listOf(PitcherStateSerializable("1", 72))
        )
        vm.restoreState(saved)
        // 既に上限70超過済みなので、次の1球で再通知されない
        assertEquals(null, vm.incrementPitchCount())
    }
}
