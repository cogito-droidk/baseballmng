package com.example.baseballscoresheet.ui.message

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.MessageAudience
import com.example.baseballscoresheet.data.PracticeMatchContactSettings
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.OpponentTeamField
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.icons.outlined.CalendarToday
import com.example.baseballscoresheet.ui.icons.outlined.ExpandLess
import com.example.baseballscoresheet.ui.icons.outlined.ExpandMore
import com.example.baseballscoresheet.ui.icons.outlined.RestartAlt
import com.example.baseballscoresheet.ui.icons.outlined.Save

@Composable
internal fun PracticeMatchBasicInfoSection(
    selectedAudience: MessageAudience,
    opponentName: String,
    onOpponentNameChange: (String) -> Unit,
    opponentCandidates: List<Team>,
    date: String,
    onDateChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    startTime: String,
    onStartTimeChange: (String) -> Unit,
    arrivalTime: String,
    onArrivalTimeChange: (String) -> Unit,
    gameCount: String,
    onGameCountChange: (String) -> Unit,
    meetingTime: String,
    onMeetingTimeChange: (String) -> Unit,
    meetingPlace: String,
    onMeetingPlaceChange: (String) -> Unit,
    venueName: String,
    onVenueNameChange: (String) -> Unit,
    venueMemo: String,
    onVenueMemoChange: (String) -> Unit,
    locationOptions: List<String>,
    onSelectSavedLocation: (String) -> Unit,
    onSaveVenueMemo: () -> Unit
) {
    var showVenueDropdown by remember { mutableStateOf(false) }

    SectionLabel(title = "試合・連絡の基本情報")
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            OpponentTeamField(
                value = opponentName,
                teams = opponentCandidates,
                onValueChange = onOpponentNameChange,
                onSelectTeam = { team -> onOpponentNameChange(team.name) },
                label = "相手チーム名"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = date,
                    onValueChange = onDateChange,
                    label = { Text("試合日") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(onClick = onOpenDatePicker) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = "カレンダーから選択"
                            )
                        }
                    },
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = startTime,
                    onValueChange = onStartTimeChange,
                    label = { Text("試合開始") },
                    placeholder = { Text("10:00") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedAudience == MessageAudience.OPPONENT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    OutlinedTextField(
                        value = arrivalTime,
                        onValueChange = onArrivalTimeChange,
                        label = { Text("到着予定") },
                        placeholder = { Text("09:00") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gameCount,
                        onValueChange = onGameCountChange,
                        label = { Text("試合数") },
                        placeholder = { Text("2試合") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    OutlinedTextField(
                        value = meetingTime,
                        onValueChange = onMeetingTimeChange,
                        label = { Text("集合時間") },
                        placeholder = { Text("08:15") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = meetingPlace,
                        onValueChange = onMeetingPlaceChange,
                        label = { Text("集合場所") },
                        placeholder = { Text("〇〇小正門") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = venueName,
                    onValueChange = onVenueNameChange,
                    label = { Text("球場・会場名") },
                    placeholder = { Text("入力または登録済み球場を選択") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = if (locationOptions.isNotEmpty()) {
                        {
                            IconButton(onClick = { showVenueDropdown = !showVenueDropdown }) {
                                Icon(
                                    imageVector = if (showVenueDropdown) {
                                        Icons.Outlined.KeyboardArrowUp
                                    } else {
                                        Icons.Outlined.KeyboardArrowDown
                                    },
                                    contentDescription = "登録済み球場から選択"
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showVenueDropdown && locationOptions.isNotEmpty(),
                    onDismissRequest = { showVenueDropdown = false }
                ) {
                    locationOptions.forEach { loc ->
                        DropdownMenuItem(
                            text = { Text(loc) },
                            onClick = {
                                onSelectSavedLocation(loc)
                                showVenueDropdown = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = venueMemo,
                onValueChange = onVenueMemoChange,
                label = { Text("住所・駐車場メモ") },
                placeholder = { Text("例：〇〇公園 第2駐車場（各チーム5台まで）") },
                shape = RoundedCornerShape(12.dp),
                trailingIcon = if (venueName.isNotBlank() && venueMemo.isNotBlank()) {
                    {
                        IconButton(onClick = onSaveVenueMemo) {
                            Icon(
                                imageVector = Icons.Outlined.Save,
                                contentDescription = "この球場のメモを保存"
                            )
                        }
                    }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun PracticeMatchDetailsAccordionSection(
    selectedAudience: MessageAudience,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    contactSettings: PracticeMatchContactSettings,
    candidateDatesText: String,
    onCandidateDatesChange: (String) -> Unit,
    ballRule: String,
    onBallRuleChange: (String) -> Unit,
    umpireRule: String,
    onUmpireRuleChange: (String) -> Unit,
    uniformNote: String,
    onUniformNoteChange: (String) -> Unit,
    belongingsNote: String,
    onBelongingsNoteChange: (String) -> Unit,
    dispatchSummary: String,
    onDispatchSummaryChange: (String) -> Unit,
    attendanceSummary: String,
    onAttendanceSummaryChange: (String) -> Unit,
    extraNote: String,
    onExtraNoteChange: (String) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "詳細条件・出欠・配車メモ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (selectedAudience == MessageAudience.OPPONENT) {
                            "候補日・試合球・審判・出欠・補足"
                        } else {
                            "ユニフォーム・持ち物・出欠・配車・連絡事項"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) {
                        Icons.Outlined.ExpandLess
                    } else {
                        Icons.Outlined.ExpandMore
                    },
                    contentDescription = if (expanded) "閉じる" else "開く"
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = AppSpacing.md,
                            end = AppSpacing.md,
                            bottom = AppSpacing.md
                        ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (selectedAudience == MessageAudience.OPPONENT) {
                        OutlinedTextField(
                            value = candidateDatesText,
                            onValueChange = onCandidateDatesChange,
                            label = { Text("候補日・時間帯メモ（任意）") },
                            placeholder = { Text("例：5/10(日)午前 または 5/17(日)午後") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = ballRule,
                            onValueChange = onBallRuleChange,
                            label = { Text("試合球（空欄時は定番ルールを使用）") },
                            placeholder = { Text(contactSettings.defaultBallRule) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = umpireRule,
                            onValueChange = onUmpireRuleChange,
                            label = { Text("審判（空欄時は定番ルールを使用）") },
                            placeholder = { Text(contactSettings.defaultUmpireRule) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = uniformNote,
                            onValueChange = onUniformNoteChange,
                            label = { Text("ユニフォーム（空欄時は定番を使用）") },
                            placeholder = { Text(contactSettings.defaultUniformNote) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = belongingsNote,
                            onValueChange = onBelongingsNoteChange,
                            label = { Text("持ち物（空欄時は定番を使用）") },
                            placeholder = { Text(contactSettings.defaultBelongingsNote) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = dispatchSummary,
                            onValueChange = onDispatchSummaryChange,
                            label = { Text("配車メモ") },
                            placeholder = { Text("上の「自動差し込み」から配車計画を取り込めます") },
                            minLines = 3,
                            maxLines = 8,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = attendanceSummary,
                        onValueChange = onAttendanceSummaryChange,
                        label = { Text("出欠状況メモ") },
                        placeholder = { Text("例：選手12名・指導者4名") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = extraNote,
                        onValueChange = onExtraNoteChange,
                        label = { Text("補足・連絡事項") },
                        placeholder = { Text("雨天時の連絡時間など") },
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
internal fun PracticeMatchPreviewSection(
    previewText: String,
    isManuallyEdited: Boolean,
    onPreviewTextChange: (String) -> Unit,
    onRegenerate: () -> Unit
) {
    SectionLabel(
        title = "メッセージプレビュー（直接編集可）",
        trailing = if (isManuallyEdited) {
            {
                TextButton(onClick = onRegenerate) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("再生成", maxLines = 1, softWrap = false)
                }
            }
        } else null
    )

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (isManuallyEdited) {
                NeutralTag(text = "手動編集済み", accent = true)
            }
            OutlinedTextField(
                value = previewText,
                onValueChange = onPreviewTextChange,
                minLines = 8,
                maxLines = 18,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
