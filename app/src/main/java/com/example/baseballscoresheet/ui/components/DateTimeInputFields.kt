package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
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
 * compact = true の場合は 360dp / 412dp 幅の2列配置でも YYYY-MM-DD が省略されないよう
 * パディングとフォントサイズを最適化する。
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

    if (compact) {
        val borderColor = when {
            isError -> MaterialTheme.colorScheme.error
            !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
            else -> MaterialTheme.colorScheme.outline
        }
        val labelColor = when {
            isError -> MaterialTheme.colorScheme.error
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val valueColor = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            value.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        }
        Column(modifier = modifier) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, borderColor),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .semantics { role = Role.Button }
                    .clickable(enabled = enabled, onClick = onClick)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 8.dp,
                            end = if (showClear) 2.dp else 8.dp,
                            top = 5.dp,
                            bottom = 5.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (isError) {
                            MaterialTheme.colorScheme.error
                        } else if (!enabled) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                            color = labelColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = value.ifBlank { placeholder },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium
                            ),
                            color = valueColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                    if (showClear && onClear != null) {
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = "${label}をクリア",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            if (isError && !errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp)
                )
            }
        }
    } else {
        val interactionSource = remember { MutableInteractionSource() }
        LaunchedEffect(interactionSource, enabled) {
            if (!enabled) return@LaunchedEffect
            interactionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Release) {
                    onClick()
                }
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            isError = isError,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = if (showClear && onClear != null) {
                {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Outlined.Clear,
                            contentDescription = "${label}をクリア",
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
