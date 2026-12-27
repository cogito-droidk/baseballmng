package com.example.baseballscoresheet.ui.umpire

import com.example.baseballscoresheet.data.AppBackupData
import com.example.baseballscoresheet.data.BackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UmpireQuickMemoTest {

    @Test
    fun viewModel_addUpdateDeleteAndPersistQuickMemos() {
        val vm = UmpireViewModel()
        vm.inning = 3
        vm.isTopInning = false

        val added = vm.addQuickMemo(
            tag = "好プレー",
            playerId = 10L,
            playerName = "山田 太郎",
            note = "二死からの好走塁",
            nowMillis = 1000L
        )
        assertEquals(1, vm.quickMemos.size)
        assertEquals(3, added.inning)
        assertFalse(added.isTopInning)
        assertTrue(vm.hasGameProgress())

        // タグのみでメモ空でも保存可能
        val tagOnly = vm.addQuickMemo(tag = "声出し", nowMillis = 2000L)
        assertEquals(2, vm.quickMemos.size)
        assertEquals("", tagOnly.note)

        // 更新
        vm.updateQuickMemo(added.copy(tag = "走塁", note = "好スタートで三進"))
        assertEquals("走塁", vm.quickMemos.first().tag)
        assertEquals("好スタートで三進", vm.quickMemos.first().note)

        // 状態保存・復元・履歴エクスポートへ引き継がれる
        val saved = vm.exportSavedState()
        assertEquals(2, saved.quickMemos.size)

        val history = vm.exportGameHistory(title = "春季大会 1回戦")
        assertEquals(2, history.quickMemos.size)

        val restoredVm = UmpireViewModel()
        restoredVm.restoreState(saved)
        assertEquals(2, restoredVm.quickMemos.size)
        assertEquals("山田 太郎", restoredVm.quickMemos.first().playerName)

        // 削除とリセット
        restoredVm.deleteQuickMemo(tagOnly.id)
        assertEquals(1, restoredVm.quickMemos.size)
        restoredVm.resetAll()
        assertTrue(restoredVm.quickMemos.isEmpty())
    }

    @Test
    fun buildUmpireShareText_togglesQuickMemosSection() {
        val vm = UmpireViewModel()
        vm.homeTeamName = "グリーンズ"
        vm.visitorTeamName = "ブルーソックス"
        vm.inning = 4
        vm.isTopInning = true
        vm.addQuickMemo(tag = "好プレー", playerId = 1L, playerName = "佐藤 次郎", note = "ダイビングキャッチ", nowMillis = 1000L)
        val history = vm.exportGameHistory(title = "練習試合")

        val withMemos = buildUmpireShareText(history, includeQuickMemos = true)
        assertTrue(withMemos.contains("振り返りメモ（1件）"))
        assertTrue(withMemos.contains("[4回表][好プレー] 佐藤 次郎：ダイビングキャッチ"))

        val withoutMemos = buildUmpireShareText(history, includeQuickMemos = false)
        assertFalse(withoutMemos.contains("振り返りメモ"))
        assertFalse(withoutMemos.contains("ダイビングキャッチ"))
    }

    @Test
    fun backupCodec_preservesQuickMemosAndSupportsLegacyJson() {
        val vm = UmpireViewModel()
        vm.addQuickMemo(tag = "課題", note = "中継プレー", nowMillis = 1000L)
        val encoded = BackupCodec.encode(
            AppBackupData(
                umpireState = vm.exportSavedState(),
                umpireHistories = listOf(vm.exportGameHistory(title = "テスト試合"))
            )
        )
        val decoded = BackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.umpireState?.quickMemos?.size)
        assertEquals(1, decoded.umpireHistories.first().quickMemos.size)
    }

    @Test
    fun undoAndRestoreUndo_doNotRemoveQuickMemos() {
        val vm = UmpireViewModel()
        vm.handleOut()
        assertEquals(1, vm.outs)

        val memo = vm.addQuickMemo(tag = "好プレー", note = "好送球", nowMillis = 1000L)
        assertEquals(1, vm.quickMemos.size)

        vm.undo()
        assertEquals(0, vm.outs)
        assertEquals(listOf(memo), vm.quickMemos)

        // 保存・復元後の undo でもメモが消えないこと
        vm.handleOut()
        val saved = vm.exportSavedState()
        val restored = UmpireViewModel()
        restored.restoreState(saved)
        restored.undo()
        assertEquals(0, restored.outs)
        assertEquals(listOf(memo), restored.quickMemos)
    }

    @Test
    fun resetAllExportRestoreUndo_restoresQuickMemos() {
        val vm = UmpireViewModel()
        val memo = vm.addQuickMemo(tag = "課題", note = "中継", nowMillis = 2000L)
        vm.resetAll()
        assertTrue(vm.quickMemos.isEmpty())

        val saved = vm.exportSavedState()
        val restored = UmpireViewModel()
        restored.restoreState(saved)
        restored.undo()
        assertEquals(listOf(memo), restored.quickMemos)
    }
}
