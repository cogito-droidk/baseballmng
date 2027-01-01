package com.example.baseballscoresheet.ui.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PracticeItem
import com.example.baseballscoresheet.data.PracticeItemType
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * タイムテーブル編集（Step 2）最上部に表示する1行コンパクトサマリーバー。
 * タップで Step 1（基本・参加）へ戻る。
 */
@Composable
internal fun PracticeStep2SummaryBar(
    date: String,
    startTime: String,
    endTime: String,
    location: String,
    playerCount: Int,
    coachCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeText = if (startTime.isNotBlank() && endTime.isNotBlank()) "$startTime〜$endTime" else startTime.ifBlank { "時間未定" }
    val summary = buildString {
        append(date.ifBlank { "日付未定" })
        append(" ・ ")
        append(timeText)
        if (location.isNotBlank()) {
            append(" ・ ")
            append(location)
        }
        append(" ・ 選手${playerCount}名/指導者${coachCount}名")
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "基本情報を編集",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * 総時間に対するメニュー配分バー（使用分数 / 総分数・残り / 超過）。
 */
@Composable
internal fun PracticeDurationAllocationBar(
    usedMinutes: Int,
    totalMinutes: Int?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            if (totalMinutes != null && totalMinutes > 0) {
                val diff = totalMinutes - usedMinutes
                val isOver = diff < 0
                val progress = (usedMinutes.toFloat() / totalMinutes.toFloat()).coerceIn(0f, 1f)
                val statusColor = when {
                    isOver -> MaterialTheme.colorScheme.error
                    diff == 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val diffLabel = when {
                    isOver -> "▲ 超過 ${-diff}分"
                    diff == 0 -> "ぴったり配分"
                    else -> "残り ${diff}分"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "時間配分 ${usedMinutes}分 / ${totalMinutes}分",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = diffLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else {
                Text(
                    text = "合計メニュー時間：${usedMinutes}分（終了時刻を設定すると残り時間を表示します）",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun PracticeTimetableHeader(
    totalCount: Int,
    morningCount: Int,
    afternoonCount: Int,
    hasBothPeriods: Boolean,
    effectivePeriodFilter: Int,
    onSelectPeriodFilter: (Int) -> Unit,
    onShareClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "タイムテーブル (${totalCount}項目)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            FilledTonalButton(
                onClick = onShareClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("画像共有", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (hasBothPeriods) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple(1, "午前の部", morningCount),
                    Triple(2, "午後の部", afternoonCount),
                    Triple(0, "すべて", totalCount)
                ).forEach { (filterId, label, count) ->
                    val isSelected = effectivePeriodFilter == filterId
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectPeriodFilter(filterId) },
                        label = {
                            Text(
                                text = "$label ($count)",
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PracticeTimetableEmptyCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "メニューがありません。上のプリセットまたは追加ボタンからメニューを作成してください。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}

internal fun LazyListScope.practiceTimetableItems(
    items: MutableList<PracticeItem>,
    itemTimes: List<Pair<String, String>>,
    itemPeriods: List<PracticeSessionPeriod>,
    effectivePeriodFilter: Int,
    isDark: Boolean,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String>,
    playerAttendances: Map<Long, String>,
    onEditItem: (PracticeItem) -> Unit,
    onDuplicateItem: (index: Int, item: PracticeItem) -> Unit
) {
    if (items.isEmpty()) {
        item { PracticeTimetableEmptyCard() }
        return
    }
    val indexedItems = items.mapIndexed { idx, item -> idx to item }.filter { (idx, _) ->
        val p = itemPeriods.getOrElse(idx) { PracticeSessionPeriod.MORNING }
        when (effectivePeriodFilter) {
            1 -> p == PracticeSessionPeriod.MORNING || p == PracticeSessionPeriod.LUNCH
            2 -> p == PracticeSessionPeriod.AFTERNOON
            else -> true
        }
    }
    items(indexedItems, key = { (_, item) -> item.id }) { (index, item) ->
        val (itemStart, itemEnd) = itemTimes.getOrElse(index) { "" to "" }
        val period = itemPeriods.getOrElse(index) { PracticeSessionPeriod.MORNING }
        val prevPeriod = if (index > 0) itemPeriods.getOrNull(index - 1) else null
        val showPeriodHeader = effectivePeriodFilter == 0 && period != PracticeSessionPeriod.LUNCH && period != prevPeriod
        val isBreak = isBreakCategory(item.category) && item.type == PracticeItemType.GENERAL

        val onDuplicate: () -> Unit = {
            val currentIdx = items.indexOfFirst { it.id == item.id }
            if (currentIdx in items.indices) {
                onDuplicateItem(currentIdx, item)
            }
        }
        val onEdit: () -> Unit = { onEditItem(item) }
        val onMoveUp: () -> Unit = {
            val currentIdx = items.indexOfFirst { it.id == item.id }
            if (currentIdx > 0) {
                val temp = items[currentIdx]
                items[currentIdx] = items[currentIdx - 1]
                items[currentIdx - 1] = temp
            }
        }
        val onMoveDown: () -> Unit = {
            val currentIdx = items.indexOfFirst { it.id == item.id }
            if (currentIdx in 0 until items.lastIndex) {
                val temp = items[currentIdx]
                items[currentIdx] = items[currentIdx + 1]
                items[currentIdx + 1] = temp
            }
        }
        val onDelete: () -> Unit = {
            val currentIdx = items.indexOfFirst { it.id == item.id }
            if (currentIdx in items.indices) {
                items.removeAt(currentIdx)
            }
        }

        if (showPeriodHeader) {
            PracticePeriodSectionBanner(period = period, isDark = isDark)
        }

        if (isBreak) {
            PracticeBreakItemCard(
                item = item,
                itemStart = itemStart,
                itemEnd = itemEnd,
                isDark = isDark,
                canMoveUp = index > 0,
                canMoveDown = index < items.size - 1,
                onEdit = onEdit,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onDuplicate = onDuplicate,
                onDelete = onDelete
            )
        } else {
            PracticeMenuItemCard(
                item = item,
                itemStart = itemStart,
                itemEnd = itemEnd,
                isDark = isDark,
                allPlayers = allPlayers,
                coachAttendances = coachAttendances,
                playerAttendances = playerAttendances,
                canMoveUp = index > 0,
                canMoveDown = index < items.size - 1,
                onEdit = onEdit,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onDuplicate = onDuplicate,
                onDelete = onDelete
            )
        }
    }
}

@Composable
internal fun PracticePeriodSectionBanner(
    period: PracticeSessionPeriod,
    isDark: Boolean
) {
    val (periodLabel, periodBg, periodFg) = when (period) {
        PracticeSessionPeriod.MORNING -> Triple(
            "午前の部",
            if (isDark) Color(0xFF0C4A6E).copy(alpha = 0.5f) else Color(0xFFE0F2FE),
            if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
        )
        PracticeSessionPeriod.AFTERNOON -> Triple(
            "午後の部",
            if (isDark) Color(0xFF7C2D12).copy(alpha = 0.5f) else Color(0xFFFFEDD5),
            if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C)
        )
        PracticeSessionPeriod.LUNCH -> Triple("", Color.Transparent, Color.Transparent)
    }
    if (periodLabel.isNotEmpty()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            shape = RoundedCornerShape(8.dp),
            color = periodBg
        ) {
            Text(
                text = periodLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = periodFg,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
internal fun PracticeBreakItemCard(
    item: PracticeItem,
    itemStart: String,
    itemEnd: String,
    isDark: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 1.dp)
            .clickable { onEdit() },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color(0xFFF3F4F6)
        ),
        border = BorderStroke(1.dp, if (isDark) MaterialTheme.colorScheme.outlineVariant else Color(0xFFE5E7EB))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = if (isDark) MaterialTheme.colorScheme.surface else Color(0xFFE2E8F0),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "$itemStart ~ $itemEnd",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF475569),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${item.title} (${item.durationMinutes}分)",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF334155),
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "上へ", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "下へ", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onDuplicate,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "コピー", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
internal fun PracticeMenuItemCard(
    item: PracticeItem,
    itemStart: String,
    itemEnd: String,
    isDark: Boolean,
    allPlayers: List<Player>,
    coachAttendances: Map<String, String>,
    playerAttendances: Map<Long, String>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val isRotation = item.type == PracticeItemType.ROTATION
    val isTwoTeam = item.type == PracticeItemType.TWO_TEAM

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clickable { onEdit() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isRotation -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f)
                isTwoTeam -> if (isDark) Color(0xFF431407).copy(alpha = 0.45f) else Color(0xFFFFF7ED)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            1.dp,
            when {
                isRotation -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                isTwoTeam -> Color(0xFFFB923C).copy(alpha = 0.6f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = when {
                            isRotation -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                            isTwoTeam -> Color(0xFFEA580C).copy(alpha = 0.15f)
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        },
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "$itemStart ~ $itemEnd",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isRotation -> MaterialTheme.colorScheme.tertiary
                                isTwoTeam -> Color(0xFFEA580C)
                                else -> MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))

                    // カテゴリバッジ（複数カテゴリ対応）
                    val parsedCats = parsePracticeCategories(item.category)
                    if (parsedCats.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isDarkCat = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                            parsedCats.forEach { cat ->
                                Surface(
                                    color = if (isDarkCat) {
                                        when (cat) {
                                            "守備" -> Color(0xFF0C2D48)
                                            "攻撃" -> Color(0xFF4C0F1D)
                                            "走塁" -> Color(0xFF143522)
                                            "パート" -> Color(0xFF1E1B4B)
                                            "試合" -> Color(0xFF3B280A)
                                            "休憩" -> Color(0xFF252E38)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    } else {
                                        when (cat) {
                                            "守備" -> Color(0xFFE0F2FE)
                                            "攻撃" -> Color(0xFFFFE4E6)
                                            "走塁" -> Color(0xFFDCFCE7)
                                            "パート" -> Color(0xFFE0E7FF)
                                            "試合" -> Color(0xFFFEF3C7)
                                            "休憩" -> Color(0xFFF3F4F6)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    },
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = when (cat) {
                                            "守備" -> "守備"
                                            "攻撃" -> "攻撃"
                                            "走塁" -> "走塁"
                                            "パート" -> "パート"
                                            "試合" -> "試合"
                                            "休憩" -> "休憩"
                                            else -> cat
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDarkCat) {
                                            when (cat) {
                                                "守備" -> Color(0xFF7DD3FC)
                                                "攻撃" -> Color(0xFFFDA4AF)
                                                "走塁" -> Color(0xFF86EFAC)
                                                "パート" -> Color(0xFFA5B4FC)
                                                "試合" -> Color(0xFFFCD34D)
                                                "休憩" -> Color(0xFFCBD5E1)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        } else {
                                            when (cat) {
                                                "守備" -> Color(0xFF0369A1)
                                                "攻撃" -> Color(0xFFBE123C)
                                                "走塁" -> Color(0xFF15803D)
                                                "パート" -> Color(0xFF3730A3)
                                                "試合" -> Color(0xFFB45309)
                                                "休憩" -> Color(0xFF4B5563)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    val restStr = if (isRotation && item.restBetweenRoundsMinutes > 0) " (+給水${item.restBetweenRoundsMinutes}分)" else ""
                    Text(
                        text = if (isRotation) "${item.durationMinutes}分$restStr × ${item.rounds}セット" else "${item.durationMinutes}分",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "上へ", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "下へ", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "コピー", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = when {
                    isRotation -> "[ローテ] ${item.title}"
                    isTwoTeam -> "[2班分け] ${item.title}"
                    else -> item.title
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (isRotation) {
                Spacer(modifier = Modifier.height(6.dp))
                RotationCompactSummary(
                    item = item,
                    allPlayers = allPlayers
                )
            } else if (isTwoTeam) {
                Spacer(modifier = Modifier.height(6.dp))
                TwoTeamGroupSummary(
                    item = item,
                    allPlayers = allPlayers,
                    coachAttendances = coachAttendances,
                    playerAttendances = playerAttendances,
                    useDarkTheme = isDark
                )
            } else {
                val details = listOfNotNull(
                    if (item.coachName.isNotBlank()) "担当: ${item.coachName}" else null,
                    if (item.location.isNotBlank()) "場所: ${item.location}" else null,
                    if (item.notes.isNotBlank()) item.notes else null
                )
                if (details.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = details.joinToString("  |  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
