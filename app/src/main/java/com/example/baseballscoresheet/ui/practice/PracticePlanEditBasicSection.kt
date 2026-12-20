package com.example.baseballscoresheet.ui.practice

import android.app.TimePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.DateRange
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import com.example.baseballscoresheet.ui.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.ui.components.CalendarDatePickerDialog
import com.example.baseballscoresheet.ui.components.DivisionMultiSelectRow
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import java.util.Locale

@Composable
internal fun PracticeBasicSettingsCard(
    isBasicExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    isDark: Boolean,
    date: String,
    onDateChange: (String) -> Unit,
    title: String,
    onTitleChange: (String) -> Unit,
    startTime: String,
    onStartTimeChange: (String) -> Unit,
    endTime: String,
    onEndTimeChange: (String) -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    isCancelled: Boolean,
    onIsCancelledChange: (Boolean) -> Unit,
    suggestedLocations: List<String>,
    teamDivisions: List<TeamDivision>,
    selectedDivisionIds: List<Long>,
    onToggleDivision: (Long) -> Unit,
    onClearAllDivisions: () -> Unit,
    onApplyDivisionPlayers: () -> Unit,
    teamCoaches: List<Coach>,
    defaultPracticeCoaches: List<Coach>,
    optionalPracticeCoaches: List<Coach>,
    showOptionalCoaches: Boolean,
    onToggleOptionalCoaches: () -> Unit,
    participatingCoaches: List<String>,
    coachAttendances: Map<String, String>,
    onSelectAllCoaches: () -> Unit,
    onClearAllCoaches: () -> Unit,
    onAddCustomCoachClick: () -> Unit,
    onCoachChipClick: (coachName: String, isSelected: Boolean, attNote: String?) -> Unit,
    teamPlayers: List<Player>,
    defaultPracticePlayers: List<Player>,
    optionalPracticePlayers: List<Player>,
    showOptionalPlayers: Boolean,
    onToggleOptionalPlayers: () -> Unit,
    participatingPlayerIds: List<Long>,
    playerAttendances: Map<Long, String>,
    guestPlayerNames: List<String>,
    onSelectAllPlayers: () -> Unit,
    onClearAllPlayers: () -> Unit,
    onAddGuestPlayerClick: () -> Unit,
    onPlayerChipClick: (player: Player, isSelected: Boolean, attNote: String?) -> Unit,
    onRemoveGuestPlayer: (String) -> Unit,
    onAttendanceImportClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBasicExpanded) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ヘッダー行（タップで折りたたみ切替）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "基本設定",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!isBasicExpanded) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$date  $title",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isBasicExpanded) "閉じる" else "詳細編集",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (isBasicExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!isBasicExpanded) {
                PracticeBasicCollapsedSummary(
                    isDark = isDark,
                    isCancelled = isCancelled,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    selectedDivisionIds = selectedDivisionIds,
                    teamDivisions = teamDivisions,
                    participatingCoaches = participatingCoaches,
                    teamCoaches = teamCoaches,
                    participatingPlayerIds = participatingPlayerIds,
                    teamPlayers = teamPlayers,
                    defaultPracticePlayers = defaultPracticePlayers,
                    guestPlayerNames = guestPlayerNames,
                    playerAttendances = playerAttendances
                )
            } else {
                PracticeBasicExpandedForm(
                    isDark = isDark,
                    date = date,
                    onDateChange = onDateChange,
                    title = title,
                    onTitleChange = onTitleChange,
                    startTime = startTime,
                    onStartTimeChange = onStartTimeChange,
                    endTime = endTime,
                    onEndTimeChange = onEndTimeChange,
                    location = location,
                    onLocationChange = onLocationChange,
                    notes = notes,
                    onNotesChange = onNotesChange,
                    isCancelled = isCancelled,
                    onIsCancelledChange = onIsCancelledChange,
                    suggestedLocations = suggestedLocations,
                    teamDivisions = teamDivisions,
                    selectedDivisionIds = selectedDivisionIds,
                    onToggleDivision = onToggleDivision,
                    onClearAllDivisions = onClearAllDivisions,
                    onApplyDivisionPlayers = onApplyDivisionPlayers,
                    teamCoaches = teamCoaches,
                    defaultPracticeCoaches = defaultPracticeCoaches,
                    optionalPracticeCoaches = optionalPracticeCoaches,
                    showOptionalCoaches = showOptionalCoaches,
                    onToggleOptionalCoaches = onToggleOptionalCoaches,
                    participatingCoaches = participatingCoaches,
                    coachAttendances = coachAttendances,
                    onSelectAllCoaches = onSelectAllCoaches,
                    onClearAllCoaches = onClearAllCoaches,
                    onAddCustomCoachClick = onAddCustomCoachClick,
                    onCoachChipClick = onCoachChipClick,
                    teamPlayers = teamPlayers,
                    defaultPracticePlayers = defaultPracticePlayers,
                    optionalPracticePlayers = optionalPracticePlayers,
                    showOptionalPlayers = showOptionalPlayers,
                    onToggleOptionalPlayers = onToggleOptionalPlayers,
                    participatingPlayerIds = participatingPlayerIds,
                    playerAttendances = playerAttendances,
                    guestPlayerNames = guestPlayerNames,
                    onSelectAllPlayers = onSelectAllPlayers,
                    onClearAllPlayers = onClearAllPlayers,
                    onAddGuestPlayerClick = onAddGuestPlayerClick,
                    onPlayerChipClick = onPlayerChipClick,
                    onRemoveGuestPlayer = onRemoveGuestPlayer,
                    onAttendanceImportClick = onAttendanceImportClick
                )
            }
        }
    }
}

@Composable
private fun PracticeBasicCollapsedSummary(
    isDark: Boolean,
    isCancelled: Boolean,
    startTime: String,
    endTime: String,
    location: String,
    selectedDivisionIds: List<Long>,
    teamDivisions: List<TeamDivision>,
    participatingCoaches: List<String>,
    teamCoaches: List<Coach>,
    participatingPlayerIds: List<Long>,
    teamPlayers: List<Player>,
    defaultPracticePlayers: List<Player>,
    guestPlayerNames: List<String>,
    playerAttendances: Map<Long, String>
) {
    if (isCancelled) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = "中止（雨天等・集計から除外）",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⏰ $startTime 〜 $endTime", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(location.ifBlank { "グラウンド" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (selectedDivisionIds.isNotEmpty() && teamDivisions.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeasonLogic.resolveDivisionNames(selectedDivisionIds, teamDivisions).forEach { label ->
                DivisionTagBadge(label = label)
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val customCoachCount = participatingCoaches.count { cName -> teamCoaches.none { it.name == cName } }
        val coachTotalCount = teamCoaches.size + customCoachCount
        Text(
            text = "出席指導者: ${participatingCoaches.size}/${coachTotalCount}名",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val regularParticipatingCount = filterRegularParticipatingPlayerIds(participatingPlayerIds, teamPlayers).size
        Text(
            text = "出席選手: ${regularParticipatingCount}/${defaultPracticePlayers.size}名",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    val collapsedTrialSummary = buildTrialAndPreEnrolledSummary(
        participatingPlayerIds = participatingPlayerIds,
        allPlayers = teamPlayers,
        guestPlayerNames = guestPlayerNames,
        playerAttendances = playerAttendances
    )
    if (collapsedTrialSummary != null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = if (isDark) Color(0xFF78350F).copy(alpha = 0.5f) else Color(0xFFFEF3C7),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, Color(0xFFF59E0B))
        ) {
            Text(
                text = collapsedTrialSummary.toBannerText(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) Color(0xFFFEF3C7) else Color(0xFF92400E),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun PracticeBasicExpandedForm(
    isDark: Boolean,
    date: String,
    onDateChange: (String) -> Unit,
    title: String,
    onTitleChange: (String) -> Unit,
    startTime: String,
    onStartTimeChange: (String) -> Unit,
    endTime: String,
    onEndTimeChange: (String) -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    isCancelled: Boolean,
    onIsCancelledChange: (Boolean) -> Unit,
    suggestedLocations: List<String>,
    teamDivisions: List<TeamDivision>,
    selectedDivisionIds: List<Long>,
    onToggleDivision: (Long) -> Unit,
    onClearAllDivisions: () -> Unit,
    onApplyDivisionPlayers: () -> Unit,
    teamCoaches: List<Coach>,
    defaultPracticeCoaches: List<Coach>,
    optionalPracticeCoaches: List<Coach>,
    showOptionalCoaches: Boolean,
    onToggleOptionalCoaches: () -> Unit,
    participatingCoaches: List<String>,
    coachAttendances: Map<String, String>,
    onSelectAllCoaches: () -> Unit,
    onClearAllCoaches: () -> Unit,
    onAddCustomCoachClick: () -> Unit,
    onCoachChipClick: (coachName: String, isSelected: Boolean, attNote: String?) -> Unit,
    teamPlayers: List<Player>,
    defaultPracticePlayers: List<Player>,
    optionalPracticePlayers: List<Player>,
    showOptionalPlayers: Boolean,
    onToggleOptionalPlayers: () -> Unit,
    participatingPlayerIds: List<Long>,
    playerAttendances: Map<Long, String>,
    guestPlayerNames: List<String>,
    onSelectAllPlayers: () -> Unit,
    onClearAllPlayers: () -> Unit,
    onAddGuestPlayerClick: () -> Unit,
    onPlayerChipClick: (player: Player, isSelected: Boolean, attNote: String?) -> Unit,
    onRemoveGuestPlayer: (String) -> Unit,
    onAttendanceImportClick: () -> Unit
) {
    val context = LocalContext.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "雨天等で中止（未実施）",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "ONにすると練習メニュー分布の集計から既定で除外されます",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = isCancelled,
            onCheckedChange = onIsCancelledChange
        )
    }

    if (teamDivisions.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "対象部門・クラス（未選択＝チーム全体／複数選択で合同練習）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            DivisionMultiSelectRow(
                divisions = teamDivisions,
                selectedDivisionIds = selectedDivisionIds,
                onToggle = onToggleDivision,
                showAllClearOption = true,
                allClearLabel = "チーム全体",
                onClearAll = onClearAllDivisions
            )
            OutlinedButton(
                onClick = onApplyDivisionPlayers,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (selectedDivisionIds.isEmpty()) {
                        "チーム全体の在籍選手を出席に反映"
                    } else {
                        "選択中の部門選手を出席に反映"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedCard(
            onClick = { showDatePicker = true },
            modifier = Modifier.weight(1.2f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("日付 (タップ選択)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(date, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("練習タイトル") },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1.8f)
        )
    }

    if (showDatePicker) {
        CalendarDatePickerDialog(
            initialDate = date,
            onDateSelected = onDateChange,
            onDismiss = { showDatePicker = false }
        )
    }

    // 簡単設定チップ
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SuggestionChip(
            onClick = {
                onTitleChange("午前練習")
                onStartTimeChange("09:00")
                onEndTimeChange("12:30")
            },
            label = { Text("午前練習") }
        )
        SuggestionChip(
            onClick = {
                onTitleChange("午後練習")
                onStartTimeChange("13:00")
                onEndTimeChange("17:00")
            },
            label = { Text("午後練習") }
        )
        SuggestionChip(
            onClick = {
                onTitleChange("1日練習")
                onStartTimeChange("09:00")
                onEndTimeChange("17:00")
            },
            label = { Text("1日練習") }
        )
        SuggestionChip(
            onClick = {
                onTitleChange("午後練習試合")
                onStartTimeChange("09:00")
                onEndTimeChange("17:00")
            },
            label = { Text("練習試合あり") }
        )
    }

    // 時間設定（Android標準TimePickerDialog呼び出し）
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedCard(
            onClick = { showPracticeTimePicker(context, startTime, onStartTimeChange) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("開始時刻 (タップ設定)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(startTime, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }

        OutlinedCard(
            onClick = { showPracticeTimePicker(context, endTime, onEndTimeChange) },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("終了時刻 (タップ設定)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(endTime, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }

    // グラウンド名（履歴サジェスト付き）
    Column {
        OutlinedTextField(
            value = location,
            onValueChange = onLocationChange,
            label = { Text("グラウンド・場所") },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (suggestedLocations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("履歴候補: ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(suggestedLocations, key = { it }) { loc ->
                        SuggestionChip(
                            onClick = { onLocationChange(loc) },
                            label = { Text(loc, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

    // 出欠管理から1タップ取り込み（任意）
    OutlinedButton(
        onClick = onAttendanceImportClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.FactCheck,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "出欠から取り込む",
            style = MaterialTheme.typography.labelLarge
        )
    }

    PracticeCoachParticipationSection(
        teamCoaches = teamCoaches,
        defaultPracticeCoaches = defaultPracticeCoaches,
        optionalPracticeCoaches = optionalPracticeCoaches,
        showOptionalCoaches = showOptionalCoaches,
        onToggleOptionalCoaches = onToggleOptionalCoaches,
        participatingCoaches = participatingCoaches,
        coachAttendances = coachAttendances,
        onSelectAll = onSelectAllCoaches,
        onClearAll = onClearAllCoaches,
        onAddCustom = onAddCustomCoachClick,
        onCoachChipClick = onCoachChipClick
    )

    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

    PracticePlayerParticipationSection(
        isDark = isDark,
        teamPlayers = teamPlayers,
        defaultPracticePlayers = defaultPracticePlayers,
        optionalPracticePlayers = optionalPracticePlayers,
        showOptionalPlayers = showOptionalPlayers,
        onToggleOptionalPlayers = onToggleOptionalPlayers,
        participatingPlayerIds = participatingPlayerIds,
        playerAttendances = playerAttendances,
        guestPlayerNames = guestPlayerNames,
        onSelectAll = onSelectAllPlayers,
        onClearAll = onClearAllPlayers,
        onAddGuest = onAddGuestPlayerClick,
        onPlayerChipClick = onPlayerChipClick,
        onRemoveGuest = { guestName ->
            onRemoveGuestPlayer(guestName)
            Toast.makeText(context, "体験生「$guestName」を削除しました", Toast.LENGTH_SHORT).show()
        }
    )

    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

    OutlinedTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = { Text("連絡・注意事項（持ち物・当番・雨天時等）") },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
        minLines = 2
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeCoachParticipationSection(
    teamCoaches: List<Coach>,
    defaultPracticeCoaches: List<Coach>,
    optionalPracticeCoaches: List<Coach>,
    showOptionalCoaches: Boolean,
    onToggleOptionalCoaches: () -> Unit,
    participatingCoaches: List<String>,
    coachAttendances: Map<String, String>,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onAddCustom: () -> Unit,
    onCoachChipClick: (coachName: String, isSelected: Boolean, attNote: String?) -> Unit
) {
    ParticipationSection(
        title = "参加指導者・コーチ",
        totalCount = defaultPracticeCoaches.size,
        selectedCount = participatingCoaches.size,
        onSelectAll = onSelectAll,
        onClearAll = onClearAll,
        onAddCustom = onAddCustom,
        addCustomButtonText = "+ 自由入力で追加"
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            defaultPracticeCoaches.forEach { coach ->
                val isSelected = participatingCoaches.contains(coach.name)
                val attNote = coachAttendances[coach.name]
                CompactSelectChip(
                    selected = isSelected,
                    onClick = { onCoachChipClick(coach.name, isSelected, attNote) }
                ) {
                    val noteBadge = if (!attNote.isNullOrBlank()) " ⏰$attNote" else ""
                    val roleAndLabel = if (coach.label.isNotBlank()) "${coach.role}・${coach.label}" else coach.role
                    Text(
                        text = "${coach.name} ($roleAndLabel)$noteBadge",
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                    if (isSelected && !attNote.isNullOrBlank()) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            participatingCoaches.filter { cName -> teamCoaches.none { it.name == cName } }.forEach { customName ->
                val attNote = coachAttendances[customName]
                CompactSelectChip(
                    selected = true,
                    onClick = { onCoachChipClick(customName, true, attNote) }
                ) {
                    val noteBadge = if (!attNote.isNullOrBlank()) " ⏰$attNote" else ""
                    Text(
                        text = "$customName$noteBadge",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        if (optionalPracticeCoaches.isNotEmpty()) {
            val selectedOptionalCoachCount = optionalPracticeCoaches.count { participatingCoaches.contains(it.name) }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleOptionalCoaches() },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "移行済・既定外指導者 (${selectedOptionalCoachCount}/${optionalPracticeCoaches.size}名)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showOptionalCoaches) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (showOptionalCoaches) "閉じる" else "開く",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showOptionalCoaches) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            optionalPracticeCoaches.forEach { coach ->
                                val isSelected = participatingCoaches.contains(coach.name)
                                val attNote = coachAttendances[coach.name]
                                CompactSelectChip(
                                    selected = isSelected,
                                    onClick = { onCoachChipClick(coach.name, isSelected, attNote) }
                                ) {
                                    val noteBadge = if (!attNote.isNullOrBlank()) " ⏰$attNote" else ""
                                    val roleAndLabel = if (coach.label.isNotBlank()) "${coach.role}・${coach.label}" else coach.role
                                    Text(
                                        text = "${coach.name} ($roleAndLabel)$noteBadge",
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticePlayerParticipationSection(
    isDark: Boolean,
    teamPlayers: List<Player>,
    defaultPracticePlayers: List<Player>,
    optionalPracticePlayers: List<Player>,
    showOptionalPlayers: Boolean,
    onToggleOptionalPlayers: () -> Unit,
    participatingPlayerIds: List<Long>,
    playerAttendances: Map<Long, String>,
    guestPlayerNames: List<String>,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onAddGuest: () -> Unit,
    onPlayerChipClick: (player: Player, isSelected: Boolean, attNote: String?) -> Unit,
    onRemoveGuest: (String) -> Unit
) {
    val regularSelectedCount = filterRegularParticipatingPlayerIds(participatingPlayerIds, teamPlayers).size
    ParticipationSection(
        title = "参加選手",
        totalCount = defaultPracticePlayers.size,
        selectedCount = regularSelectedCount,
        onSelectAll = onSelectAll,
        onClearAll = onClearAll,
        onAddCustom = onAddGuest,
        addCustomButtonText = "+ 体験生を追加"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                defaultPracticePlayers.forEach { player ->
                    val isSelected = participatingPlayerIds.contains(player.id)
                    val attNote = playerAttendances[player.id]
                    CompactSelectChip(
                        selected = isSelected,
                        onClick = { onPlayerChipClick(player, isSelected, attNote) }
                    ) {
                        val noteBadge = if (!attNote.isNullOrBlank()) " ⏰$attNote" else ""
                        if (player.grade.isNotBlank()) {
                            GradeIconBadge(grade = player.grade, sizeDp = 15)
                        }
                        Text(
                            text = "${player.practiceDisplayName()}$noteBadge",
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                        if (isSelected && !attNote.isNullOrBlank()) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // 未入団・既定除外メンバーの折りたたみ選択エリア
            if (optionalPracticePlayers.isNotEmpty()) {
                val selectedOptionalCount = optionalPracticePlayers.count { participatingPlayerIds.contains(it.id) }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleOptionalPlayers() }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "未入団・移行済・スポット参加メンバー (${selectedOptionalCount}/${optionalPracticePlayers.size}名)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showOptionalPlayers) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (showOptionalPlayers) "閉じる" else "開く",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (showOptionalPlayers) {
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                optionalPracticePlayers.forEach { player ->
                                    val isSelected = participatingPlayerIds.contains(player.id)
                                    val attNote = playerAttendances[player.id]
                                    CompactSelectChip(
                                        selected = isSelected,
                                        onClick = { onPlayerChipClick(player, isSelected, attNote) }
                                    ) {
                                        val noteBadge = if (!attNote.isNullOrBlank()) " ⏰$attNote" else ""
                                        val gradePrefix = if (player.grade.isNotBlank()) "[${player.grade}] " else ""
                                        Text(
                                            text = "$gradePrefix${player.practiceDisplayName()}$noteBadge",
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isSelected && !attNote.isNullOrBlank()) {
                                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 体験生がいる場合は選手とは別行の強調ボックスで目立たせて表示
            if (guestPlayerNames.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (isDark) Color(0xFF78350F).copy(alpha = 0.4f) else Color(0xFFFEF3C7),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "体験参加 (${guestPlayerNames.size}名)  ※タップで削除",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) Color(0xFFFEF3C7) else Color(0xFF92400E)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            guestPlayerNames.forEach { guestName ->
                                CompactSelectChip(
                                    selected = true,
                                    selectedContainerColor = if (isDark) Color(0xFF92400E) else Color.White,
                                    selectedBorderColor = Color(0xFFF59E0B),
                                    onClick = { onRemoveGuest(guestName) }
                                ) {
                                    Text(
                                        text = "$guestName ×",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) Color(0xFFFEF3C7) else Color(0xFF92400E)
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

private fun showPracticeTimePicker(
    context: Context,
    initialTime: String,
    onTimeSelected: (String) -> Unit
) {
    val parts = initialTime.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 9
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    TimePickerDialog(context, { _, hourOfDay, minute ->
        onTimeSelected(String.format(Locale.JAPAN, "%02d:%02d", hourOfDay, minute))
    }, h, m, true).show()
}
