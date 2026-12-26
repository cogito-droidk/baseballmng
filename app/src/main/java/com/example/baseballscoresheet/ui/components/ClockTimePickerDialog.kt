package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
import java.util.Locale

private val hourMinuteRegex = Regex("""^(\d{1,2}):(\d{1,2})$""")

/**
 * "HH:mm" / "H:mm" 形式の時刻文字列を (hour, minute) にパースする。不正時は null。
 */
internal fun parseHourMinuteOrNull(timeStr: String?): Pair<Int, Int>? {
    val trimmed = timeStr?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val match = hourMinuteRegex.matchEntire(trimmed) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour to minute
}

/**
 * 時・分を "HH:mm" 形式へ整形する（Locale.US 明示）。
 */
internal fun formatHourMinute(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

/**
 * 初期時刻文字列を (hour, minute) に解決する。未入力・不正時はデフォルト時刻を返す。
 */
internal fun resolveInitialHourMinute(
    initialTime: String,
    defaultHour: Int = 9,
    defaultMinute: Int = 0
): Pair<Int, Int> {
    parseHourMinuteOrNull(initialTime)?.let { return it }
    return defaultHour.coerceIn(0, 23) to defaultMinute.coerceIn(0, 59)
}

/**
 * 24時間制時計盤（TimePicker）とキーボード入力（TimeInput）を切替可能な Material 3 共通時刻ダイアログ。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockTimePickerDialog(
    initialTime: String,
    onTimeSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "時刻を選択",
    defaultHour: Int = 9,
    defaultMinute: Int = 0
) {
    val (initHour, initMinute) = remember(initialTime, defaultHour, defaultMinute) {
        resolveInitialHourMinute(initialTime, defaultHour, defaultMinute)
    }
    val state = rememberTimePickerState(
        initialHour = initHour,
        initialMinute = initMinute,
        is24Hour = true
    )
    var isTextInputMode by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { isTextInputMode = !isTextInputMode }) {
                    Icon(
                        imageVector = if (isTextInputMode) {
                            Icons.Outlined.Schedule
                        } else {
                            Icons.Outlined.Edit
                        },
                        contentDescription = if (isTextInputMode) {
                            "時計盤に切替"
                        } else {
                            "キーボード入力に切替"
                        }
                    )
                }
            }
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (isTextInputMode) {
                    TimeInput(state = state)
                } else {
                    TimePicker(state = state)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onTimeSelected(formatHourMinute(state.hour, state.minute))
                    onDismiss()
                }
            ) {
                Text("選択")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}
