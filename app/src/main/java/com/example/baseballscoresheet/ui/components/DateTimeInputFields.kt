package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.Schedule

/**
 * 開始日・終了日の前後関係を検証する（正常・片側未入力は null、逆転時はエラーメッセージ）。
 */
internal fun validateDateRangeOrder(startDate: String, endDate: String): String? {
    val normStart = SeasonLogic.normalizeDateOrNull(startDate) ?: return null
    val normEnd = SeasonLogic.normalizeDateOrNull(endDate) ?: return null
    return if (normStart > normEnd) {
        "開始日は終了日以前を指定してください"
    } else {
        null
    }
}

/**
 * タップで共通ピッカーを開く読み取り専用フィールド。
 * 通常の OutlinedTextField（[AppInputFieldShape]）ベースで高さ・ラベル・角丸を揃える。
 * compact = true の場合は先頭アイコンを省略し、右端アイコンのみ＋小さめ文字で
 * 360dp 幅の2列配置でも YYYY-MM-DD が見切れないようにする。
 */
@Composable
private fun ReadOnlyPickerField(
    value: String,
    label: String,
    placeholder: String,
    leadingIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorMessage: String? = null,
    onClear: (() -> Unit)? = null,
    compact: Boolean = false
) {
    val showClear = onClear != null && value.isNotBlank() && enabled
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource, enabled) {
        if (!enabled) return@LaunchedEffect
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                onClick()
            }
        }
    }
    val iconSize = if (compact) 16.dp else 18.dp
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        enabled = enabled,
        singleLine = true,
        isError = isError,
        shape = AppInputFieldShape,
        textStyle = if (compact) {
            MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
        } else {
            LocalTextStyle.current
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = if (compact) {
            null
        } else {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize)
                )
            }
        },
        trailingIcon = if (showClear && onClear != null) {
            {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = "${label}をクリア",
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        } else if (compact) {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(iconSize)
                )
            }
        } else {
            null
        },
        supportingText = if (isError && !errorMessage.isNullOrBlank()) {
            { Text(errorMessage) }
        } else {
            null
        },
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .semantics { role = Role.Button }
    )
}

/**
 * 日付（YYYY-MM-DD）入力フィールド。タップで CalendarDatePickerDialog を開く。
 */
@Composable
fun DateInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "日付",
    placeholder: String = "未設定",
    enabled: Boolean = true,
    isError: Boolean = false,
    errorMessage: String? = null,
    onClear: (() -> Unit)? = null,
    compact: Boolean = false
) {
    var showPicker by remember { mutableStateOf(false) }

    ReadOnlyPickerField(
        value = value,
        label = label,
        placeholder = placeholder,
        leadingIcon = Icons.Outlined.CalendarToday,
        onClick = { if (enabled) showPicker = true },
        modifier = modifier,
        enabled = enabled,
        isError = isError,
        errorMessage = errorMessage,
        onClear = onClear,
        compact = compact
    )

    if (showPicker) {
        CalendarDatePickerDialog(
            initialDate = value,
            onDateSelected = { selected ->
                onValueChange(selected)
            },
            onDismiss = { showPicker = false }
        )
    }
}

/**
 * 年月（YYYY-MM）入力フィールド。タップで YearMonthPickerDialog を開く。
 */
@Composable
fun YearMonthInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "年月",
    placeholder: String = "未設定",
    enabled: Boolean = true,
    isError: Boolean = false,
    errorMessage: String? = null,
    onClear: (() -> Unit)? = null,
    compact: Boolean = false,
    dialogTitle: String = "${label}を選択"
) {
    var showPicker by remember { mutableStateOf(false) }

    ReadOnlyPickerField(
        value = value,
        label = label,
        placeholder = placeholder,
        leadingIcon = Icons.Outlined.CalendarToday,
        onClick = { if (enabled) showPicker = true },
        modifier = modifier,
        enabled = enabled,
        isError = isError,
        errorMessage = errorMessage,
        onClear = onClear,
        compact = compact
    )

    if (showPicker) {
        YearMonthPickerDialog(
            initialYearMonth = value,
            onYearMonthSelected = { selected ->
                onValueChange(selected)
            },
            onDismiss = { showPicker = false },
            title = dialogTitle
        )
    }
}

/**
 * 時刻（HH:mm）入力フィールド。タップで ClockTimePickerDialog を開く。
 */
@Composable
fun TimeInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "時刻",
    placeholder: String = "未設定",
    enabled: Boolean = true,
    isError: Boolean = false,
    errorMessage: String? = null,
    onClear: (() -> Unit)? = null,
    compact: Boolean = false,
    dialogTitle: String = "${label}を選択",
    defaultHour: Int = 9,
    defaultMinute: Int = 0
) {
    var showPicker by remember { mutableStateOf(false) }

    ReadOnlyPickerField(
        value = value,
        label = label,
        placeholder = placeholder,
        leadingIcon = Icons.Outlined.Schedule,
        onClick = { if (enabled) showPicker = true },
        modifier = modifier,
        enabled = enabled,
        isError = isError,
        errorMessage = errorMessage,
        onClear = onClear,
        compact = compact
    )

    if (showPicker) {
        ClockTimePickerDialog(
            initialTime = value,
            onTimeSelected = { selected ->
                onValueChange(selected)
            },
            onDismiss = { showPicker = false },
            title = dialogTitle,
            defaultHour = defaultHour,
            defaultMinute = defaultMinute
        )
    }
}

/**
 * 開始日・終了日を選択する共通レンジセレクター。
 * 「開始日 > 終了日」の逆転エラーチェックを内蔵する。
 */
@Composable
fun DateRangeSelector(
    startDate: String,
    endDate: String,
    onStartDateChange: (String) -> Unit,
    onEndDateChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    startLabel: String = "開始日",
    endLabel: String = "終了日",
    enabled: Boolean = true,
    onClearStart: (() -> Unit)? = null,
    onClearEnd: (() -> Unit)? = null,
    externalError: String? = null
) {
    val rangeError = externalError ?: validateDateRangeOrder(startDate, endDate)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DateInputField(
                value = startDate,
                onValueChange = onStartDateChange,
                label = startLabel,
                enabled = enabled,
                isError = rangeError != null,
                onClear = onClearStart,
                compact = true,
                modifier = Modifier.weight(1f)
            )
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "〜",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DateInputField(
                value = endDate,
                onValueChange = onEndDateChange,
                label = endLabel,
                enabled = enabled,
                isError = rangeError != null,
                onClear = onClearEnd,
                compact = true,
                modifier = Modifier.weight(1f)
            )
        }
        if (rangeError != null) {
            Text(
                text = rangeError,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }
}
