package com.example.baseballscoresheet.ui.attendance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.FactCheck
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DivisionTagBadge
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag

/**
 * 練習メニュー編集・スタメン検討・将来の配車機能から共通利用できる出欠レコード選択ダイアログ。
 * 対象日（同日）のレコードを最優先で表示し、1タップで選択できる。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AttendancePickerDialog(
    title: String,
    records: List<AttendanceRecord>,
    targetDate: String?,
    divisions: List<TeamDivision>,
    selectedRecordId: Long? = null,
    onSelect: (AttendanceRecord) -> Unit,
    onClearSelection: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sortedRecords = remember(records, targetDate) {
        AttendanceLogic.sortRecordsForPicker(records, targetDate)
    }
    val normalizedTargetDate = targetDate?.trim().orEmpty()

    AppFormBottomSheet(
        title = title,
        onDismiss = onDismiss,
        dismissText = "閉じる",
        scrollable = false
    ) {
        if (sortedRecords.isEmpty()) {
            EmptyStateView(
                icon = Icons.AutoMirrored.Outlined.FactCheck,
                title = "出欠レコードがありません",
                description = "ホーム画面の「出欠管理」から作成すると、ここから1タップで取り込めます。"
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                items(sortedRecords, key = { it.id }) { record ->
                    val isSameDate = normalizedTargetDate.isNotEmpty() && record.date == normalizedTargetDate
                    val isSelected = selectedRecordId != null && selectedRecordId == record.id
                    val playerSummary = AttendanceLogic.summarizePlayers(record)
                    val coachSummary = AttendanceLogic.summarizeCoaches(record)
                    val divisionNames = SeasonLogic.resolveDivisionNames(
                        divisionIds = record.divisionIds,
                        divisions = divisions,
                        useShortName = true
                    )

                    FlatSectionCard(
                        onClick = { onSelect(record) },
                        borderColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = record.date,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                    if (isSameDate) {
                                        NeutralTag(text = "同日", accent = true)
                                    }
                                    if (isSelected) {
                                        NeutralTag(
                                            text = "参照中",
                                            dotColor = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            Text(
                                text = record.title.ifBlank { "無題のイベント" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (divisionNames.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    divisionNames.forEach { name ->
                                        DivisionTagBadge(label = name)
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                NeutralTag(
                                    text = "参加 ${playerSummary.presentCount}",
                                    dotColor = MaterialTheme.colorScheme.primary
                                )
                                NeutralTag(
                                    text = "欠席 ${playerSummary.absentCount}",
                                    dotColor = MaterialTheme.colorScheme.error
                                )
                                if (coachSummary.presentCount > 0) {
                                    NeutralTag(text = "指導者 ${coachSummary.presentCount}名")
                                }
                                if (record.guestPlayerNames.isNotEmpty()) {
                                    NeutralTag(text = "体験 ${record.guestPlayerNames.size}名")
                                }
                            }
                        }
                    }
                }
            }
        }
        if (onClearSelection != null && selectedRecordId != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onClearSelection) {
                    Text("参照を解除", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
