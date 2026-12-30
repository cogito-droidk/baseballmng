package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.CalendarMonth
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme

data class YearMonthSection<T>(
    val key: String,
    val label: String,
    val items: List<T>
)

private const val UNKNOWN_YEAR_MONTH_KEY = "0000-00"
private val YEAR_MONTH_REGEX = Regex("""(?<!\d)(\d{4})[-/.年](\d{1,2})(?!\d)""")
private val FULL_DATE_SORT_REGEX = Regex("""(?<!\d)(\d{4})[-/.年](\d{1,2})[-/.月](\d{1,2})(?!\d)""")

fun extractYearMonthKey(date: String): String {
    val match = YEAR_MONTH_REGEX.find(date.trim()) ?: return UNKNOWN_YEAR_MONTH_KEY
    val yearInt = match.groupValues[1].toIntOrNull() ?: return UNKNOWN_YEAR_MONTH_KEY
    if (yearInt !in 1900..2999) return UNKNOWN_YEAR_MONTH_KEY
    val monthInt = match.groupValues[2].toIntOrNull() ?: return UNKNOWN_YEAR_MONTH_KEY
    if (monthInt !in 1..12) return UNKNOWN_YEAR_MONTH_KEY
    val year = yearInt.toString().padStart(4, '0')
    val month = monthInt.toString().padStart(2, '0')
    return "$year-$month"
}

private fun normalizedDateSortKey(date: String): String {
    val trimmed = date.trim()
    val match = FULL_DATE_SORT_REGEX.find(trimmed)
    return if (match != null) {
        val y = match.groupValues[1]
        val m = match.groupValues[2].padStart(2, '0')
        val d = match.groupValues[3].padStart(2, '0')
        "$y-$m-$d"
    } else {
        trimmed
    }
}

fun formatYearMonthLabel(key: String): String {
    if (key == UNKNOWN_YEAR_MONTH_KEY) return "日付未設定"
    val parts = key.split("-")
    if (parts.size != 2) return key
    val monthInt = parts[1].toIntOrNull() ?: return key
    return "${parts[0]}年${monthInt}月"
}

fun <T> List<T>.groupByYearMonthDesc(dateSelector: (T) -> String): List<YearMonthSection<T>> {
    if (isEmpty()) return emptyList()
    return this
        .groupBy { extractYearMonthKey(dateSelector(it)) }
        .entries
        .sortedByDescending { it.key }
        .map { (key, list) ->
            YearMonthSection(
                key = key,
                label = formatYearMonthLabel(key),
                items = list.sortedByDescending { normalizedDateSortKey(dateSelector(it)) }
            )
        }
}

/**
 * 年月セクションの展開状態を画面回転・詳細画面からの復帰を跨いで保持する共通ヘルパー。
 * 展開中の月が1つもない場合は先頭（最新月）を自動で開く。
 */
@Composable
fun rememberExpandedYearMonths(
    sections: List<YearMonthSection<*>>,
    resetKey: Any? = null
): SnapshotStateMap<String, Boolean> {
    val saver = listSaver<SnapshotStateMap<String, Boolean>, String>(
        save = { map -> map.filterValues { it }.keys.toList() },
        restore = { keys ->
            mutableStateMapOf<String, Boolean>().apply {
                keys.forEach { put(it, true) }
            }
        }
    )
    val expandedMonths = rememberSaveable(saver = saver) {
        mutableStateMapOf<String, Boolean>().apply {
            sections.firstOrNull()?.key?.let { put(it, true) }
        }
    }
    LaunchedEffect(sections, resetKey) {
        val latestKey = sections.firstOrNull()?.key
        if (latestKey != null && sections.none { expandedMonths[it.key] == true }) {
            expandedMonths[latestKey] = true
        }
    }
    return expandedMonths
}

@Composable
fun YearMonthSectionHeader(
    label: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(12.dp),
        color = if (expanded) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = "${count}件",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "折りたたむ" else "開く",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun YearMonthSectionHeaderPreview() {
    BaseballScoreSheetTheme {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            YearMonthSectionHeader(label = "2026年12月", count = 3, expanded = true, onToggle = {})
            YearMonthSectionHeader(label = "2026年11月", count = 5, expanded = false, onToggle = {})
        }
    }
}
