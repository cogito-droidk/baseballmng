package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import java.util.Calendar
import java.util.Locale

internal const val MIN_PICKER_YEAR = 1900
internal const val MAX_PICKER_YEAR = 2999

/**
 * 初期年月文字列を (year, month) に解決する。未入力・不正時は現在年月（Calendar基準）を返す。
 */
internal fun resolveInitialYearMonth(
    initialYearMonth: String,
    nowCalendar: Calendar = Calendar.getInstance()
): Pair<Int, Int> {
    SeasonLogic.parseYearMonthOrNull(initialYearMonth)?.let { return it }
    val year = nowCalendar.get(Calendar.YEAR).coerceIn(MIN_PICKER_YEAR, MAX_PICKER_YEAR)
    val month = nowCalendar.get(Calendar.MONTH) + 1
    return year to month
}

/**
 * 年と月を "YYYY-MM" 形式に整形する（Locale.US 明示）。
 */
internal fun formatYearMonth(year: Int, month: Int): String =
    String.format(
        Locale.US,
        "%04d-%02d",
        year.coerceIn(MIN_PICKER_YEAR, MAX_PICKER_YEAR),
        month.coerceIn(1, 12)
    )

/**
 * 年月入力文字列のバリデーション・正規化（SeasonLogic.normalizeYearMonthOrNull を単一ソースとして使用）。
 */
internal fun normalizeYearMonthForPicker(raw: String): String? =
    SeasonLogic.normalizeYearMonthOrNull(raw)

/**
 * 年月（YYYY-MM）を選択する Material 3 共通ダイアログ。
 * 「年切替（◀ / ▶）＋1〜12月グリッド選択」と「キーボード手入力（YYYY-MM）」を切替可能。
 */
@Composable
fun YearMonthPickerDialog(
    initialYearMonth: String,
    onYearMonthSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "年月を選択"
) {
    val (initYear, initMonth) = remember(initialYearMonth) {
        resolveInitialYearMonth(initialYearMonth)
    }
    var selectedYear by remember(initialYearMonth) { mutableIntStateOf(initYear) }
    var selectedMonth by remember(initialYearMonth) { mutableIntStateOf(initMonth) }
    var isTextInputMode by remember { mutableStateOf(false) }
    var textInput by remember(initialYearMonth) {
        mutableStateOf(
            normalizeYearMonthForPicker(initialYearMonth) ?: formatYearMonth(initYear, initMonth)
        )
    }
    val textInputError = remember(textInput, isTextInputMode) {
        if (!isTextInputMode) {
            null
        } else if (normalizeYearMonthForPicker(textInput) == null) {
            "YYYY-MM 形式で入力してください（例: 2026-04）"
        } else {
            null
        }
    }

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
                IconButton(
                    onClick = {
                        if (!isTextInputMode) {
                            textInput = formatYearMonth(selectedYear, selectedMonth)
                            isTextInputMode = true
                        } else {
                            SeasonLogic.parseYearMonthOrNull(textInput)?.let { (y, m) ->
                                selectedYear = y
                                selectedMonth = m
                            }
                            isTextInputMode = false
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isTextInputMode) {
                            Icons.Outlined.CalendarToday
                        } else {
                            Icons.Outlined.Edit
                        },
                        contentDescription = if (isTextInputMode) {
                            "カレンダー選択に切替"
                        } else {
                            "キーボード入力に切替"
                        }
                    )
                }
            }
        },
        text = {
            if (isTextInputMode) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        shape = AppInputFieldShape,
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("年月（YYYY-MM）") },
                        placeholder = { Text("例: 2026-04") },
                        singleLine = true,
                        isError = textInputError != null,
                        supportingText = textInputError?.let { msg -> { Text(msg) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { if (selectedYear > MIN_PICKER_YEAR) selectedYear-- },
                            enabled = selectedYear > MIN_PICKER_YEAR
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "前年"
                            )
                        }
                        Text(
                            text = "${selectedYear}年",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { if (selectedYear < MAX_PICKER_YEAR) selectedYear++ },
                            enabled = selectedYear < MAX_PICKER_YEAR
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = "翌年"
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    for (row in 0 until 3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (col in 0 until 4) {
                                val month = row * 4 + col + 1
                                val isSelected = month == selectedMonth
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedMonth = month },
                                    label = {
                                        Text(
                                            text = "${month}月",
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val resolved = if (isTextInputMode) {
                        normalizeYearMonthForPicker(textInput)
                    } else {
                        formatYearMonth(selectedYear, selectedMonth)
                    }
                    if (resolved != null) {
                        onYearMonthSelected(resolved)
                        onDismiss()
                    }
                },
                enabled = !isTextInputMode || textInputError == null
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
