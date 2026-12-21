package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.data.UmpireSavedState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UmpireViewModelSimpleScoreTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun savedState_legacyJsonWithoutSimpleScoreMode_defaultsToFalse() {
        val legacyJson = """
            {
              "strikes": 1,
              "balls": 2,
              "outs": 1,
              "batterNumber": 3,
              "isTopInning": true,
              "isHomeBattingFirst": false,
              "visitorPitchers": [{"uniformNumber": "1", "pitchCount": 12}],
              "visitorCurrentPitcherIndex": 0,
              "homePitchers": [{"uniformNumber": "18", "pitchCount": 20}],
              "homeCurrentPitcherIndex": 0,
              "visitorInningScores": [1, 0, 0],
              "homeInningScores": [0, 2, 0],
              "inning": 3,
              "isVibrationEnabled": true,
              "changeRuleText": "",
              "isMuted": true,
              "pitchLimit1": 50,
              "pitchLimit2": 70,
              "maxInnings": 7,
              "durationMinutes": 90,
              "startTimeHour": 9,
              "startTimeMinute": 30,
              "isLocked": false,
              "history": []
            }
        """.trimIndent()

        val decoded = json.decodeFromString(UmpireSavedState.serializer(), legacyJson)
        assertFalse(decoded.isSimpleScoreMode)

        val vm = UmpireViewModel()
        vm.restoreState(decoded)
        assertFalse(vm.isSimpleScoreMode)
        assertEquals(3, vm.inning)
        assertEquals(9, vm.startTimeHour)
        assertEquals(30, vm.startTimeMinute)
    }

    @Test
    fun exportAndRestore_preservesSimpleScoreMode() {
        val vm = UmpireViewModel()
        vm.isSimpleScoreMode = true
        vm.homeTeamName = "グリーンズ"
        vm.visitorTeamName = "ブルーソックス"
        vm.inning = 4
        vm.isTopInning = false
        vm.startTimeHour = 10
        vm.startTimeMinute = 15
        vm.durationMinutes = 80

        val saved = vm.exportSavedState()
        assertTrue(saved.isSimpleScoreMode)

        val encoded = json.encodeToString(UmpireSavedState.serializer(), saved)
        val decoded = json.decodeFromString(UmpireSavedState.serializer(), encoded)
        assertTrue(decoded.isSimpleScoreMode)

        val restored = UmpireViewModel()
        restored.restoreState(decoded)
        assertTrue(restored.isSimpleScoreMode)
        assertEquals("グリーンズ", restored.homeTeamName)
        assertEquals("ブルーソックス", restored.visitorTeamName)
        assertEquals(4, restored.inning)
        assertFalse(restored.isTopInning)
        assertEquals(10, restored.startTimeHour)
        assertEquals(15, restored.startTimeMinute)
        assertEquals(80, restored.durationMinutes)
    }

    @Test
    fun simpleScoreOperations_incrementDecrementAdvanceAndUndo() {
        val vm = UmpireViewModel()
        vm.isSimpleScoreMode = true

        // 1回表（デフォルトは相手チームが先攻）
        assertEquals(0, vm.currentHalfInningScore())
        vm.adjustCurrentInningScore(-1) // 0未満にならない
        assertEquals(0, vm.currentHalfInningScore())

        vm.adjustCurrentInningScore(1)
        vm.adjustCurrentInningScore(1)
        assertEquals(2, vm.currentHalfInningScore())
        assertEquals(2, vm.visitorScore)
        assertEquals(0, vm.homeScore)

        vm.adjustCurrentInningScore(-1)
        assertEquals(1, vm.currentHalfInningScore())
        assertEquals(1, vm.visitorScore)

        // 1回表 -> 1回裏
        vm.strikes = 2
        vm.balls = 3
        vm.outs = 1
        vm.advanceHalfInning()
        assertEquals(1, vm.inning)
        assertFalse(vm.isTopInning)
        assertEquals(1, vm.maxInningReached)
        assertFalse(vm.maxIsTopReached)
        assertEquals(0, vm.strikes)
        assertEquals(0, vm.balls)
        assertEquals(0, vm.outs)

        // 1回裏（自チーム攻撃）
        vm.adjustCurrentInningScore(1)
        assertEquals(1, vm.homeScore)
        assertEquals(1, vm.currentHalfInningScore())

        // 1回裏 -> 2回表
        vm.advanceHalfInning()
        assertEquals(2, vm.inning)
        assertTrue(vm.isTopInning)
        assertEquals(2, vm.maxInningReached)
        assertTrue(vm.maxIsTopReached)

        // Undo で 1回裏に戻る
        vm.undo()
        assertEquals(1, vm.inning)
        assertFalse(vm.isTopInning)

        // 15イニング超え（延長16回）の自動拡張
        vm.inning = 16
        vm.isTopInning = true
        vm.adjustCurrentInningScore(1)
        assertEquals(1, vm.currentHalfInningScore())
        assertEquals(2, vm.visitorScore)
    }

    @Test
    fun toggleSimpleScoreMode_preservesInningTeamNamesScoresAndTimer() {
        val vm = UmpireViewModel()
        vm.homeTeamName = "タイガース"
        vm.visitorTeamName = "ライオンズ"
        vm.isHomeBattingFirst = true
        vm.inning = 3
        vm.isTopInning = true
        vm.startTimeHour = 13
        vm.startTimeMinute = 0
        vm.durationMinutes = 70
        vm.adjustCurrentInningScore(1)
        vm.adjustCurrentInningScore(1)

        // 通常 -> 簡易スコア
        vm.isSimpleScoreMode = true
        assertEquals(3, vm.inning)
        assertTrue(vm.isTopInning)
        assertEquals("タイガース", vm.homeTeamName)
        assertEquals("ライオンズ", vm.visitorTeamName)
        assertEquals(2, vm.homeScore)
        assertEquals(13, vm.startTimeHour)
        assertEquals(0, vm.startTimeMinute)
        assertEquals(70, vm.durationMinutes)

        // 簡易スコアで1回進めて得点追加 -> 通常へ戻す
        vm.advanceHalfInning()
        vm.adjustCurrentInningScore(1)
        vm.isSimpleScoreMode = false

        assertEquals(3, vm.inning)
        assertFalse(vm.isTopInning)
        assertEquals("タイガース", vm.homeTeamName)
        assertEquals("ライオンズ", vm.visitorTeamName)
        assertEquals(2, vm.homeScore)
        assertEquals(1, vm.visitorScore)
        assertEquals(13, vm.startTimeHour)
        assertEquals(0, vm.startTimeMinute)
        assertEquals(70, vm.durationMinutes)

        // 全リセットしても簡易スコアモード選択は維持される
        vm.isSimpleScoreMode = true
        vm.resetAll()
        assertTrue(vm.isSimpleScoreMode)
        assertEquals(1, vm.inning)
        assertEquals(0, vm.homeScore)
        assertEquals(0, vm.visitorScore)
    }

    @Test
    fun batterCount_countsPerHalfInningPastNineAndResetsOnInningChange() {
        val vm = UmpireViewModel()
        assertEquals(1, vm.batterNumber)
        assertTrue(vm.isTopInning)

        // 1回表：9人目を超えて10, 11人目までカウントが継続すること
        repeat(10) {
            vm.handleNextBatter()
        }
        assertEquals(11, vm.batterNumber)
        assertTrue(vm.isTopInning)

        // アウト1、アウト2では同イニング内でカウントが進む
        vm.handleOut()
        assertEquals(1, vm.outs)
        assertEquals(12, vm.batterNumber)
        vm.handleOut()
        assertEquals(2, vm.outs)
        assertEquals(13, vm.batterNumber)

        // 3アウトチェンジで表->裏へ切り替わると打者人数は1にリセットされる
        vm.handleOut()
        assertEquals(0, vm.outs)
        assertFalse(vm.isTopInning)
        assertEquals(1, vm.inning)
        assertEquals(1, vm.batterNumber)

        // チェンジ直後の Undo で1回表の13人目・2アウトに戻る
        vm.undo()
        assertTrue(vm.isTopInning)
        assertEquals(2, vm.outs)
        assertEquals(13, vm.batterNumber)

        // 再び3アウトで1回裏に入り、4人目まで進めた状態で手動攻守交代すると2回表・1人目へリセット
        vm.handleOut()
        repeat(3) { vm.handleNextBatter() }
        assertEquals(4, vm.batterNumber)
        assertFalse(vm.isTopInning)

        vm.advanceHalfInning()
        assertTrue(vm.isTopInning)
        assertEquals(2, vm.inning)
        assertEquals(1, vm.batterNumber)
    }

    @Test
    fun exportAndRestore_preservesBatterCountAboveNine() {
        val vm = UmpireViewModel()
        repeat(11) { vm.handleNextBatter() }
        assertEquals(12, vm.batterNumber)

        val saved = vm.exportSavedState()
        val encoded = json.encodeToString(UmpireSavedState.serializer(), saved)
        val decoded = json.decodeFromString(UmpireSavedState.serializer(), encoded)

        val restored = UmpireViewModel()
        restored.restoreState(decoded)
        assertEquals(12, restored.batterNumber)
    }

    @Test
    fun handleOut_thirdOutOfBottomAdvancesToNextTopWithTopMaxReached() {
        val vm = UmpireViewModel()
        repeat(3) { vm.handleOut() } // 1回表 -> 1回裏
        assertFalse(vm.isTopInning)
        assertEquals(1, vm.inning)

        repeat(3) { vm.handleOut() } // 1回裏 -> 2回表
        assertTrue(vm.isTopInning)
        assertEquals(2, vm.inning)
        assertEquals(2, vm.maxInningReached)
        assertTrue(vm.maxIsTopReached)
    }

    @Test
    fun restoreState_emptyPitcherListsFallbackAndAllowPitchCounting() {
        val vm = UmpireViewModel()
        val emptyState = vm.exportSavedState().copy(
            visitorPitchers = emptyList(),
            visitorCurrentPitcherIndex = 5,
            homePitchers = emptyList(),
            homeCurrentPitcherIndex = -1
        )
        vm.restoreState(emptyState)
        assertEquals(1, vm.visitorPitchers.size)
        assertEquals(0, vm.visitorCurrentPitcherIndex)
        assertEquals(1, vm.homePitchers.size)
        assertEquals(0, vm.homeCurrentPitcherIndex)

        vm.incrementPitchCount()
        assertEquals(1, vm.homePitchers.first().pitchCount)
    }
}
