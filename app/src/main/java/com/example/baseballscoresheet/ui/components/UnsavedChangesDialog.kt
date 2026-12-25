package com.example.baseballscoresheet.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * 編集・設定画面で未保存の変更がある状態で戻ろうとした際に表示する共通確認ダイアログ。
 * [onSaveAndExit] を渡すと「保存して戻る / 破棄して戻る / キャンセル」の3択、
 * null の場合は「破棄して戻る / キャンセル」の2択になる。
 */
@Composable
fun UnsavedChangesDialog(
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
    onSaveAndExit: (() -> Unit)? = null,
    title: String = "変更を破棄しますか？",
    message: String = if (onSaveAndExit != null) {
        "保存されていない変更があります。保存して戻りますか？"
    } else {
        "保存されていない変更は失われます。"
    }
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            if (onSaveAndExit != null) {
                TextButton(onClick = onSaveAndExit) {
                    Text("保存して戻る")
                }
            } else {
                TextButton(onClick = onDiscard) {
                    Text("破棄する", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            if (onSaveAndExit != null) {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = onDiscard) {
                        Text("破棄して戻る", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("キャンセル")
                    }
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("キャンセル")
                }
            }
        }
    )
}
