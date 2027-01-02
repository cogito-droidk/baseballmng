package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 全画面 Dialog の共通ラッパー。
 * 別 Window で描画される全画面 Dialog 内に AppToastHost を最前面配置することで、
 * Dialog 内から呼び出した AppToast が親 Activity ウィンドウ裏に隠れるのを防ぐ。
 */
@Composable
fun AppFullScreenDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            AppToastHost(modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}
