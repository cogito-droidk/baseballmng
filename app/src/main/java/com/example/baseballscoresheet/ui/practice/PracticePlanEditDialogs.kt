package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
import com.example.baseballscoresheet.ui.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.ui.attendance.AttendancePickerDialog
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.ClockTimePickerDialog
import com.example.baseballscoresheet.ui.components.DivisionMultiSelectRow
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * 途中参加・早退 出欠時間設定ダイアログ
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceEditDialog(
    targetName: String,
    isCoach: Boolean,
    initialNote: String,
    onDismiss: () -> Unit,
    onConfirm: (note: String) -> Unit,
    onRemoveFromParticipation: () -> Unit
) {
    var note by remember { mutableStateOf(initialNote) }
    var pickingTimeTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    AppFormBottomSheet(
        title = "$targetName の参加時間設定",
        subtitle = "途中参加や早退がある場合は設定してください。",
        onDismiss = onDismiss,
        confirmText = "設定",
        onConfirm = { onConfirm(note.trim()) },
        dismissText = "閉じる"
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // クイック設定ボタン
            Text(
                "ワンタップ選択:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = note.isBlank(),
                    onClick = { note = "" },
                    label = { Text("終日参加 (通常)", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = note == "10:00〜",
                    onClick = { note = "10:00〜" },
                    label = { Text("10:00〜 (途中参加)", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = note == "〜11:30",
                    onClick = { note = "〜11:30" },
                    label = { Text("〜11:30 (早退)", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = note == "午後から",
                    onClick = { note = "午後から" },
                    label = { Text("午後から (途中参加)", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = note == "午前のみ",
                    onClick = { note = "午前のみ" },
                    label = { Text("午前のみ (早退)", style = MaterialTheme.typography.labelSmall) }
                )
            }

            // 時計から時間指定
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { pickingTimeTarget = "" to "〜" },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("開始時刻〜", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { pickingTimeTarget = "〜" to "早退" },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("〜終了時刻", style = MaterialTheme.typography.labelSmall)
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("参加時間・メモ (例: 10:00〜, 〜11:30早退)") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("空欄で「終日参加」") }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onRemoveFromParticipation,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("不参加にする")
                }
            }
        }
    }

    pickingTimeTarget?.let { (prefix, suffix) ->
        val cal = remember { Calendar.getInstance() }
        ClockTimePickerDialog(
            initialTime = "",
            defaultHour = cal.get(Calendar.HOUR_OF_DAY),
            defaultMinute = cal.get(Calendar.MINUTE),
            title = if (prefix.isEmpty()) "開始時刻を選択" else "終了時刻を選択",
            onTimeSelected = { timeStr ->
                note = "$prefix$timeStr$suffix"
            },
            onDismiss = { pickingTimeTarget = null }
        )
    }
}

/**
 * 統一された参加者選択コンポーネント
 */
@Composable
fun ParticipationSection(
    title: String,
    totalCount: Int,
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onAddCustom: (() -> Unit)? = null,
    addCustomButtonText: String = "+ 追加",
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "$selectedCount / $totalCount 名",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSelectAll, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                    Text("全選択", fontSize = 11.sp)
                }
                TextButton(onClick = onClearAll, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                    Text("全解除", fontSize = 11.sp)
                }
                if (onAddCustom != null) {
                    TextButton(onClick = onAddCustom, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(addCustomButtonText, fontSize = 11.sp)
                    }
                }
            }
        }

        content()
    }
}

private fun parseTimeToCalendar(timeStr: String): Calendar {
    val cal = Calendar.getInstance()
    val parts = timeStr.split(":")
    if (parts.size >= 2) {
        val h = parts[0].toIntOrNull() ?: 9
        val m = parts[1].toIntOrNull() ?: 0
        cal.set(Calendar.HOUR_OF_DAY, h)
        cal.set(Calendar.MINUTE, m)
        cal.set(Calendar.SECOND, 0)
    } else {
        cal.set(Calendar.HOUR_OF_DAY, 9)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
    }
    return cal
}

private fun formatCalTime(cal: Calendar): String {
    val h = cal.get(Calendar.HOUR_OF_DAY)
    val m = cal.get(Calendar.MINUTE)
    return String.format(Locale.JAPAN, "%02d:%02d", h, m)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectDrillNoteDialog(
    drillNotes: List<DrillNote>,
    onDismiss: () -> Unit,
    onSelect: (DrillNote) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("すべて") }
    val categories = com.example.baseballscoresheet.data.PracticeCategories.DRILL_PICKER_FILTERS

    val filtered = remember(drillNotes, selectedCategory) {
        if (selectedCategory == "すべて") drillNotes else drillNotes.filter { it.category == selectedCategory }
    }

    AppFormBottomSheet(
        title = "指導・ドリルノートから追加",
        onDismiss = onDismiss,
        dismissText = "閉じる",
        scrollable = false
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // カテゴリ選択
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories, key = { it }) { cat ->
                        val isSelected = selectedCategory == cat
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "該当するドリルメモがありません",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { drill ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(drill) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = drill.category,
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (drill.estimatedMinutes > 0) {
                                        Text(
                                            "${drill.estimatedMinutes}分",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    drill.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (drill.keyPoints.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "ポイント: ${drill.keyPoints.first()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 2班(チーム)分けメニュー作成・編集ダイアログ（紅白戦・練習試合用）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TwoTeamEditDialog(
    initialItem: PracticeItem?,
    availableCoaches: List<String>,
    availablePlayers: List<Player>,
    allTeamPlayers: List<Player>,
    guestPlayerNames: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (PracticeItem) -> Unit
) {
    val context = LocalContext.current
    val targetPlayers = remember(availablePlayers, allTeamPlayers) {
        (if (availablePlayers.isNotEmpty()) availablePlayers else allTeamPlayers).sortedByGradeAndNumber()
    }

    var title by remember { mutableStateOf(initialItem?.title ?: "紅白戦・2班分け") }
    var category by remember { mutableStateOf(initialItem?.category ?: "試合") }
    var durationMinutes by remember { mutableStateOf(initialItem?.durationMinutes?.toString() ?: "60") }
    var location by remember { mutableStateOf(initialItem?.location ?: "") }
    var notes by remember { mutableStateOf(initialItem?.notes ?: "") }

    val stations = remember {
        mutableStateListOf<RotationStation>().apply {
            if (initialItem != null && initialItem.stations.size >= 2) {
                addAll(initialItem.stations.take(2))
            } else {
                val c0 = availableCoaches.getOrNull(0)
                val c1 = availableCoaches.getOrNull(1)
                add(RotationStation(UUID.randomUUID().toString(), "Aチーム（紅組）", coachName = c0 ?: "", coachNames = listOfNotNull(c0)))
                add(RotationStation(UUID.randomUUID().toString(), "Bチーム（白組）", coachName = c1 ?: "", coachNames = listOfNotNull(c1)))
            }
        }
    }

    val groups = remember {
        mutableStateListOf<RotationGroup>().apply {
            if (initialItem != null && initialItem.groups.size >= 2) {
                addAll(initialItem.groups.take(2))
            } else {
                val half = (targetPlayers.size + 1) / 2
                val guestHalf = (guestPlayerNames.size + 1) / 2
                add(RotationGroup("Aチーム", targetPlayers.take(half).map { it.id }, guestPlayerNames.take(guestHalf)))
                add(RotationGroup("Bチーム", targetPlayers.drop(half).map { it.id }, guestPlayerNames.drop(guestHalf)))
            }
        }
    }

    var refreshKey by remember { mutableIntStateOf(0) }
    var strengthBalanceSeed by remember { mutableLongStateOf(0L) }
    var lastPowerDiff by remember { mutableStateOf<Double?>(null) }

    val balanceEntries = remember(targetPlayers) {
        com.example.baseballscoresheet.data.TeamBalancerLogic.buildEntries(
            players = targetPlayers,
            abilityProfiles = emptyMap()
        )
    }

    fun shuffleByStrength() {
        if (targetPlayers.isEmpty() && guestPlayerNames.isEmpty()) {
            AppToast.show("対象の選手がいません")
            return
        }
        val nextSeed = strengthBalanceSeed + 1L
        strengthBalanceSeed = nextSeed
        val result = com.example.baseballscoresheet.data.TeamBalancerLogic.balanceTeams(
            players = balanceEntries,
            seed = System.currentTimeMillis() + nextSeed * 31L,
            balanceBattery = true
        )
        val shuffledGuests = guestPlayerNames.shuffled(kotlin.random.Random(nextSeed))
        val guestHalf = (shuffledGuests.size + 1) / 2
        groups[0] = groups[0].copy(
            playerIds = result.redTeam.map { it.playerId },
            customPlayerNames = shuffledGuests.take(guestHalf)
        )
        groups[1] = groups[1].copy(
            playerIds = result.whiteTeam.map { it.playerId },
            customPlayerNames = shuffledGuests.drop(guestHalf)
        )
        lastPowerDiff = result.powerDiff
        refreshKey++
        AppToast.show("戦力均等に2チーム分けしました")
    }

    fun shuffleByGrade() {
        if (targetPlayers.isEmpty() && guestPlayerNames.isEmpty()) {
            AppToast.show("対象の選手がいません")
            return
        }
        val distributed = distributePlayersAndGuestsToGroups(
            players = targetPlayers,
            guestNames = guestPlayerNames,
            groupCount = 2,
            byGrade = true
        )
        groups[0] = groups[0].copy(playerIds = distributed[0].playerIds, customPlayerNames = distributed[0].customPlayerNames)
        groups[1] = groups[1].copy(playerIds = distributed[1].playerIds, customPlayerNames = distributed[1].customPlayerNames)
        lastPowerDiff = null
        refreshKey++
        AppToast.show("学年均等に2チーム分けしました")
    }

    fun shuffleRandomly() {
        if (targetPlayers.isEmpty() && guestPlayerNames.isEmpty()) {
            AppToast.show("対象の選手がいません")
            return
        }
        val distributed = distributePlayersAndGuestsToGroups(
            players = targetPlayers,
            guestNames = guestPlayerNames,
            groupCount = 2,
            byGrade = false
        )
        groups[0] = groups[0].copy(playerIds = distributed[0].playerIds, customPlayerNames = distributed[0].customPlayerNames)
        groups[1] = groups[1].copy(playerIds = distributed[1].playerIds, customPlayerNames = distributed[1].customPlayerNames)
        lastPowerDiff = null
        refreshKey++
        AppToast.show("ランダムに2チーム分けしました")
    }

    val categoryOptions = com.example.baseballscoresheet.data.PracticeCategories.TWO_GROUP_CATEGORIES

    AppFormBottomSheet(
        title = if (initialItem != null) "2班(チーム)分けメニューの編集" else "2班(チーム)分けメニューの作成",
        onDismiss = onDismiss,
        confirmText = if (initialItem != null) "更新" else "決定",
        onConfirm = {
            val finalItem = PracticeItem(
                id = initialItem?.id ?: UUID.randomUUID().toString(),
                type = PracticeItemType.TWO_TEAM,
                title = title.trim().ifBlank { "2班分けメニュー" },
                category = category,
                durationMinutes = (durationMinutes.toIntOrNull() ?: 60).coerceIn(1, 600),
                rounds = 1,
                location = location.trim(),
                notes = notes.trim(),
                stations = stations.toList(),
                groups = groups.toList()
            )
            onConfirm(finalItem)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("メニュー名 (例: 紅白戦、練習試合)") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("カテゴリ（複数選択可）", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categoryOptions.forEach { cat ->
                        CompactSelectChip(
                            selected = hasPracticeCategory(category, cat),
                            onClick = { category = togglePracticeCategory(category, cat) }
                        ) {
                            Text(cat, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = durationMinutes,
                    onValueChange = { durationMinutes = it.filter(Char::isDigit).take(3) },
                    label = { Text("時間 (分)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("場所 (例: メイングラウンド)") },
                    shape = AppInputFieldShape,
                    singleLine = true,
                    modifier = Modifier.weight(1.4f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ルール・備考 (例: 5回制、特別ルール等)") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "自動チーム分け（${targetPlayers.size + guestPlayerNames.size}名）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    lastPowerDiff?.let { diff ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "戦力差 %.1f", diff),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { shuffleByStrength() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "戦力均等",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    FilledTonalButton(
                        onClick = { shuffleByGrade() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "学年均等",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = { shuffleRandomly() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "ランダム",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            val isTwoTeamDark = LocalIsDarkTheme.current
            key(refreshKey) {
                for (tIdx in 0..1) {
                    val st = stations[tIdx]
                    val grp = groups[tIdx]
                    val teamColor = if (isTwoTeamDark) {
                        if (tIdx == 0) Color(0xFFFCA5A5) else Color(0xFF93C5FD)
                    } else {
                        if (tIdx == 0) Color(0xFFDC2626) else Color(0xFF2563EB)
                    }
                    val teamBg = if (isTwoTeamDark) {
                        if (tIdx == 0) Color(0xFF450A0A).copy(alpha = 0.5f) else Color(0xFF172554).copy(alpha = 0.5f)
                    } else {
                        if (tIdx == 0) Color(0xFFFEF2F2) else Color(0xFFEFF6FF)
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = teamBg),
                        border = BorderStroke(1.dp, teamColor.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (tIdx == 0) "チーム1" else "チーム2",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = teamColor
                                )
                                Text(
                                    text = "${grp.playerIds.size + grp.customPlayerNames.size}名",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = teamColor
                                )
                            }

                            OutlinedTextField(
                                value = grp.groupName,
                                onValueChange = { newName ->
                                    groups[tIdx] = grp.copy(groupName = newName)
                                    stations[tIdx] = st.copy(title = newName)
                                },
                                label = { Text("チーム・班名 (例: 紅組、Aチーム)") },
                                shape = AppInputFieldShape,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = st.description,
                                onValueChange = { newDesc ->
                                    stations[tIdx] = st.copy(description = newDesc)
                                },
                                label = { Text("補足・役割メモ (任意)") },
                                shape = AppInputFieldShape,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // 担当コーチ（不参加になった既割当コーチも解除可能）
                            val selectedCoaches = st.getEffectiveCoachNames()
                            val coachOptions = resolveCoachOptions(availableCoaches, selectedCoaches)
                            val otherTeamCoaches = stations[1 - tIdx].getEffectiveCoachNames()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("担当コーチ:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    coachOptions.forEach { opt ->
                                        val cName = opt.name
                                        val isSelected = opt.isSelected
                                        val inOther = otherTeamCoaches.contains(cName)
                                        CompactSelectChip(
                                            selected = isSelected,
                                            enabled = !inOther || isSelected,
                                            selectedContainerColor = if (opt.isParticipating) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                                            selectedBorderColor = if (opt.isParticipating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                            onClick = {
                                                val newList = if (isSelected) selectedCoaches.filter { it != cName } else selectedCoaches + cName
                                                stations[tIdx] = st.copy(
                                                    coachNames = newList,
                                                    coachName = newList.joinToString("・")
                                                )
                                            }
                                        ) {
                                            Text(
                                                text = if (!opt.isParticipating) "$cName (不参加・タップで解除)" else cName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (!opt.isParticipating) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // 選手（学年・背番号順＋体験生）
                            val otherGroup = groups[1 - tIdx]
                            Text("所属選手 (学年・背番号順):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                targetPlayers.forEach { player ->
                                    val isInThis = grp.playerIds.contains(player.id)
                                    val isInOther = otherGroup.playerIds.contains(player.id)
                                    CompactSelectChip(
                                        selected = isInThis,
                                        enabled = !isInOther || isInThis,
                                        onClick = {
                                            groups[tIdx] = grp.copy(
                                                playerIds = if (isInThis) grp.playerIds.filter { it != player.id } else grp.playerIds + player.id
                                            )
                                            refreshKey++
                                        }
                                    ) {
                                        if (player.grade.isNotBlank()) {
                                            GradeIconBadge(
                                                grade = player.grade,
                                                sizeDp = 14,
                                                alpha = if (isInOther && !isInThis) 0.38f else 1f
                                            )
                                        }
                                        val numPrefix = if (player.hasUniformNumber) "${player.uniformNumberTag} " else ""
                                        if (isInOther && !isInThis) {
                                            Text("$numPrefix${player.name} (${otherGroup.groupName})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                                        } else {
                                            Text("$numPrefix${player.name}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            // 体験生がいる場合は通常選手とは別行で目立たせて表示
                            val allGuestOptions = (guestPlayerNames + grp.customPlayerNames).distinct()
                            if (allGuestOptions.isNotEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (isTwoTeamDark) Color(0xFF78350F).copy(alpha = 0.35f) else Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "体験生:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isTwoTeamDark) Color(0xFFFEF3C7) else Color(0xFF92400E)
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            allGuestOptions.forEach { gName ->
                                                val isInThis = grp.customPlayerNames.contains(gName)
                                                val isInOther = otherGroup.customPlayerNames.contains(gName)
                                                CompactSelectChip(
                                                    selected = isInThis,
                                                    enabled = !isInOther || isInThis,
                                                    selectedContainerColor = if (isTwoTeamDark) Color(0xFF92400E) else Color(0xFFFDE68A),
                                                    selectedBorderColor = Color(0xFFD97706),
                                                    onClick = {
                                                        groups[tIdx] = grp.copy(
                                                            customPlayerNames = if (isInThis) grp.customPlayerNames.filter { it != gName } else grp.customPlayerNames + gName
                                                        )
                                                        refreshKey++
                                                    }
                                                ) {
                                                    if (isInOther && !isInThis) {
                                                        Text("体験:$gName (${otherGroup.groupName})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                                                    } else {
                                                        Text(
                                                            text = "体験:$gName",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isTwoTeamDark) Color(0xFFFEF3C7) else Color(0xFF92400E)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 定番メニュー（プリセット）の追加・編集・削除ダイアログ
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetManagerDialog(
    presets: List<PracticePreset>,
    onSavePreset: (PracticePreset) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    var editingPreset by remember { mutableStateOf<PracticePreset?>(null) }
    var showEditForm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf("すべて") }

    var formTitle by remember { mutableStateOf("") }
    var formLabel by remember { mutableStateOf("") }
    var formDuration by remember { mutableStateOf("15") }
    var formCategory by remember { mutableStateOf("全体") }
    var formType by remember { mutableStateOf(PracticeItemType.GENERAL) }
    var formRounds by remember { mutableStateOf("4") }
    var formRest by remember { mutableStateOf("2") }
    var formNotes by remember { mutableStateOf("") }

    fun openForm(preset: PracticePreset?) {
        editingPreset = preset
        formTitle = preset?.title ?: ""
        formLabel = preset?.displayLabel ?: ""
        formDuration = (preset?.durationMinutes ?: 15).toString()
        formCategory = preset?.category ?: if (selectedFilter in PRACTICE_CATEGORY_OPTIONS) selectedFilter else "全体"
        formType = preset?.type ?: if (selectedFilter == "ローテ") PracticeItemType.ROTATION else PracticeItemType.GENERAL
        formRounds = (preset?.rounds ?: 3).toString()
        formRest = (preset?.restBetweenRoundsMinutes ?: 2).toString()
        formNotes = preset?.notes ?: ""
        showEditForm = true
    }

    val filteredPresets = remember(presets, selectedFilter) {
        presets.filter { matchesPracticePresetFilter(it, selectedFilter) }
    }

    AppFormBottomSheet(
        title = "定番メニューの編集",
        onDismiss = onDismiss,
        dismissText = "閉じる",
        scrollable = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // カテゴリフィルタ
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items(PRACTICE_PRESET_FILTER_OPTIONS) { filter ->
                    CompactSelectChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter }
                    ) {
                        Text(
                            text = filter,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selectedFilter == filter) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { openForm(null) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新規定番メニューを追加", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { showResetConfirm = true }) {
                    Text("初期に戻す", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (filteredPresets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "該当する定番メニューがありません",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items(filteredPresets, key = { it.id }) { preset ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openForm(preset) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.displayLabel.ifBlank { preset.title },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val typeStr = when (preset.type) {
                                        PracticeItemType.GENERAL -> "通常"
                                        PracticeItemType.ROTATION -> "ローテ(${preset.rounds}箇所)"
                                        PracticeItemType.TWO_TEAM -> "2班分け"
                                    }
                                    Text(
                                        text = "${preset.category} / $typeStr / ${preset.durationMinutes}分",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (preset.notes.isNotBlank()) {
                                        Text(
                                            text = preset.notes,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onDeletePreset(preset.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("定番メニューを初期状態に戻しますか？") },
            text = { Text("現在の定番メニュー一覧は初期データ一式に置き換わります。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDefault()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("初期に戻す")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("キャンセル")
                }
            }
        )
    }

    if (showEditForm) {
        val categoryOptions = PRACTICE_CATEGORY_OPTIONS
        AppFormBottomSheet(
            title = if (editingPreset != null) "定番メニューを編集" else "定番メニューを追加",
            onDismiss = { showEditForm = false },
            confirmText = "保存",
            confirmEnabled = formTitle.isNotBlank(),
            onConfirm = {
                if (formTitle.isNotBlank()) {
                    val newPreset = PracticePreset(
                        id = editingPreset?.id ?: System.currentTimeMillis(),
                        title = formTitle.trim(),
                        displayLabel = formLabel.trim(),
                        durationMinutes = (formDuration.toIntOrNull() ?: 15).coerceIn(1, 600),
                        category = formCategory,
                        type = formType,
                        rounds = if (formType == PracticeItemType.ROTATION) (formRounds.toIntOrNull() ?: 3).coerceIn(2, 6) else 1,
                        restBetweenRoundsMinutes = if (formType == PracticeItemType.ROTATION) (formRest.toIntOrNull() ?: 0).coerceIn(0, 60) else 0,
                        notes = formNotes.trim()
                    )
                    onSavePreset(newPreset)
                    showEditForm = false
                }
            }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = formTitle,
                    onValueChange = { formTitle = it },
                    label = { Text("練習タイトル (例: ロングティー)") },
                    shape = AppInputFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formLabel,
                    onValueChange = { formLabel = it },
                    label = { Text("ボタン表示名 (省略時はタイトル+時間)") },
                    shape = AppInputFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("種別", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        PracticeItemType.GENERAL to "通常",
                        PracticeItemType.ROTATION to "ローテ",
                        PracticeItemType.TWO_TEAM to "2班分け"
                    ).forEach { (t, lbl) ->
                        CompactSelectChip(
                            selected = formType == t,
                            onClick = { formType = t }
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text("カテゴリ（複数選択可）", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categoryOptions.forEach { cat ->
                        CompactSelectChip(
                            selected = hasPracticeCategory(formCategory, cat),
                            onClick = { formCategory = togglePracticeCategory(formCategory, cat) }
                        ) {
                            Text(cat, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                OutlinedTextField(
                    value = formDuration,
                    onValueChange = { formDuration = it.filter(Char::isDigit).take(3) },
                    label = { Text(if (formType == PracticeItemType.ROTATION) "1セット時間 (分)" else "所要時間 (分)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = AppInputFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                if (formType == PracticeItemType.ROTATION) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = formRounds,
                            onValueChange = { formRounds = it.filter(Char::isDigit).take(2) },
                            label = { Text("箇所・セット数") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = AppInputFieldShape,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = formRest,
                            onValueChange = { formRest = it.filter(Char::isDigit).take(3) },
                            label = { Text("給水休憩 (分)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = AppInputFieldShape,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = formNotes,
                    onValueChange = { formNotes = it },
                    label = { Text("内容・狙いメモ (任意)") },
                    shape = AppInputFieldShape,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

