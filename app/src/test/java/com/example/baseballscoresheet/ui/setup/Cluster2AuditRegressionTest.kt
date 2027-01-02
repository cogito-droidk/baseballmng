package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.umpire.UmpireViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cluster 2（試合準備・オーダーシミュレーター・審判モード）監査の回帰テスト。
 */
class Cluster2AuditRegressionTest {

    // 2. LineupSubstitutionLogic: 空き枠投入の打順保持・playerId優先・不正イニングスキップ
    @Test
    fun lineupSubstitutionLogic_preservesOrderUsesPlayerIdAndSkipsInvalidInning() {
        val players = listOf(
            Player(1L, 1L, "山田太郎", "", 1, "右投右打"),
            Player(2L, 1L, "同姓同名", "", 2, "右投右打"),
            Player(3L, 1L, "同姓同名", "", 3, "右投右打")
        )
        val starters = listOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", true),
            GameLineup(100L, 2L, 1L, 0, "控え", false),
            GameLineup(100L, 3L, 1L, 0, "控え", false)
        )
        val steps = listOf(
            // playerId=3L を指定し、打順5番を保持
            SubStep(
                id = 10L,
                inning = "2回",
                description = "同姓同名: 控 → 捕 (5番)",
                targetBattingOrder = 5,
                playerId = 3L
            ),
            // 不正イニングのステップはスキップされる
            SubStep(
                id = 11L,
                inning = "不明イニング",
                description = "山田太郎: 投 → 控"
            )
        )
        val eff = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = starters,
            subSteps = steps,
            targetInning = "2回",
            teamPlayers = players,
            simGameId = 100L,
            teamId = 1L,
            isTeeBall = false,
            isTossBall = false
        )
        val p1 = eff.first { it.playerId == 1L }
        val p2 = eff.first { it.playerId == 2L }
        val p3 = eff.first { it.playerId == 3L }
        assertTrue("不正イニングの交代は無視されるべき", p1.isStarter)
        assertFalse(p2.isStarter)
        assertTrue(p3.isStarter)
        assertEquals(5, p3.battingOrder)
    }

    // 5. UmpireViewModel: resetAll() 後の undo() で quickMemos が復元される
    @Test
    fun umpireViewModel_undoAfterResetAll_restoresQuickMemos() {
        val vm = UmpireViewModel()
        vm.addQuickMemo(tag = "好プレー", note = "メモテスト")
        assertEquals(1, vm.quickMemos.size)

        vm.resetAll()
        assertTrue(vm.quickMemos.isEmpty())

        vm.undo()
        assertEquals(1, vm.quickMemos.size)
        assertEquals("メモテスト", vm.quickMemos.first().note)
    }

    // --- Round 2 回帰テスト (Cluster 2: #9, #11) ---

    // R2-#9. LineupSimulatorActions: 控え↔DH投手の入れ替えで昇格＋降格としてフラグ整合性を保つ
    @Test
    fun applyPositionSelectionState_benchToDhPitcher_promotesAndDemotes() {
        val lineups = androidx.compose.runtime.mutableStateListOf(
            GameLineup(1L, 10L, 1L, 0, "ピッチャー", true),
            GameLineup(1L, 20L, 1L, 0, "控え", false)
        )
        val outcome = applyPositionSelectionState(
            pos = "ピッチャー",
            targetPlayerId = 20L,
            isStarterMode = true,
            simulatorLineups = lineups,
            effectiveLineupsForPreview = lineups.toList(),
            onCommitInningEdit = {}
        )
        assertEquals(PositionSelectionOutcome.SWAPPED, outcome)
        val p10 = lineups.first { it.playerId == 10L }
        val p20 = lineups.first { it.playerId == 20L }
        assertFalse(p10.isStarter)
        assertEquals("控え", p10.position)
        assertEquals(0, p10.battingOrder)
        assertTrue(p20.isStarter)
        assertEquals("ピッチャー", p20.position)
        assertEquals(0, p20.battingOrder)
    }

    // R2-#11. LineupSubstitutionLogic: 複数割当を含む SubStep で step.playerId が全員に流用されない
    @Test
    fun lineupSubstitutionLogic_doesNotReuseStepPlayerIdForMultipleAssignments() {
        val players = listOf(
            Player(1L, 1L, "山田太郎", "", 1, "右投右打"),
            Player(2L, 1L, "佐藤次郎", "", 2, "右投右打"),
            Player(3L, 1L, "鈴木三郎", "", 3, "右投右打")
        )
        val starters = listOf(
            GameLineup(100L, 1L, 1L, 1, "ピッチャー", true),
            GameLineup(100L, 2L, 1L, 2, "キャッチャー", true),
            GameLineup(100L, 3L, 1L, 0, "控え", false)
        )
        val steps = listOf(
            SubStep(
                id = 1L,
                inning = "2回",
                description = "山田太郎 (投→捕) ↔ 佐藤次郎 (捕→投)",
                playerId = 3L // 複数割当では流用されてはいけない
            )
        )
        val eff = LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = starters,
            subSteps = steps,
            targetInning = "2回",
            teamPlayers = players,
            simGameId = 100L,
            teamId = 1L,
            isTeeBall = false,
            isTossBall = false
        )
        assertEquals("キャッチャー", eff.first { it.playerId == 1L }.position)
        assertEquals("ピッチャー", eff.first { it.playerId == 2L }.position)
        assertFalse(eff.first { it.playerId == 3L }.isStarter)
    }
}
