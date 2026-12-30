package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScoreEntryHistoryAndEditHost(
    state: ScoreEntryUiState,
    vm: ScoreEntryViewModel,
    dialogState: ScoreEntryDialogHostState
) {
    val context = LocalContext.current
    val live = state.liveState
    var historyMatrixIsTop by rememberSaveable { mutableStateOf(true) }
    var matrixCellRecordsToPick by remember { mutableStateOf<List<PitchRecord>>(emptyList()) }
    var editingPlayRecord by remember { mutableStateOf<PitchRecord?>(null) }

    if (dialogState.showPendingCheckSheet) {
        PendingPlayCheckBottomSheet(
            records = state.pitchRecords,
            allPlayers = state.allPlayers,
            onSelectRecord = { rec ->
                dialogState.showPendingCheckSheet = false
                editingPlayRecord = rec
            },
            onClearPending = { rec ->
                vm.clearPendingFlag(rec)
                AppToast.show("保留（?）を解除しました")
            },
            onDismiss = { dialogState.showPendingCheckSheet = false },
            onFinishGame = {
                dialogState.showPendingCheckSheet = false
                dialogState.showFinishGameConfirm = true
            }
        )
    }

    if (dialogState.showHistorySheet) {
        LaunchedEffect(dialogState.showHistorySheet) {
            historyMatrixIsTop = live.isTop
        }
        val historySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
        ModalBottomSheet(
            onDismissRequest = { dialogState.showHistorySheet = false },
            sheetState = historySheetState,
            shape = if (refined) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else androidx.compose.material3.BottomSheetDefaults.ExpandedShape,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Box(modifier = Modifier.navigationBarsPadding()) {
            ScoreEntryHistorySheetContent(
                state = state,
                historyViewMode = dialogState.historyViewMode,
                historyFilterMode = dialogState.historyFilterMode,
                historyMatrixIsTop = historyMatrixIsTop,
                onViewModeChange = { dialogState.historyViewMode = it },
                onFilterModeChange = { dialogState.historyFilterMode = it },
                onMatrixIsTopChange = { historyMatrixIsTop = it },
                onEditRecord = { editingPlayRecord = it },
                onSelectMultipleRecords = { matrixCellRecordsToPick = it }
            )
            }
        }
    }

    if (matrixCellRecordsToPick.isNotEmpty()) {
        AppFormBottomSheet(
            title = "修正する記録を選択",
            onDismiss = { matrixCellRecordsToPick = emptyList() },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                matrixCellRecordsToPick.forEach { rec ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingPlayRecord = rec
                                matrixCellRecordsToPick = emptyList()
                            }
                    ) {
                        Text(
                            text = formatRecordSummary(rec, state.allPlayers, includeInning = true),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    editingPlayRecord?.let { targetRecord ->
        EditPlayRecordDialog(
            record = targetRecord,
            maxFielders = com.example.baseballscoresheet.data.PlayClassification.maxFieldersFor(
                isTeeBall = state.game?.isTeeBall == true,
                isTossBall = state.game?.isTossBall == true
            ),
            summaryText = formatRecordSummary(targetRecord, state.allPlayers, includeInning = true),
            onDismiss = { editingPlayRecord = null },
            onSaveWithDetails = { fielders, newMemo, stillPending, newRunnerDetail, newPlayDetail, newBattedBallType, newHitLocation ->
                vm.updatePitchRecordDetails(
                    record = targetRecord,
                    selectedFielders = fielders,
                    memo = newMemo,
                    isPending = stillPending,
                    newRunnerEventDetail = newRunnerDetail,
                    newPlayResultDetail = newPlayDetail,
                    battedBallType = newBattedBallType,
                    hitLocation = newHitLocation,
                    updateBattedBall = true
                )
                editingPlayRecord = null
                AppToast.show(if (stillPending) "プレイ内容を更新しました（要確認のまま）" else "プレイ内容を更新しました")
            }
        )
    }
}

@Composable
private fun ScoreEntryHistorySheetContent(
    state: ScoreEntryUiState,
    historyViewMode: Int,
    historyFilterMode: Int,
    historyMatrixIsTop: Boolean,
    onViewModeChange: (Int) -> Unit,
    onFilterModeChange: (Int) -> Unit,
    onMatrixIsTopChange: (Boolean) -> Unit,
    onEditRecord: (PitchRecord) -> Unit,
    onSelectMultipleRecords: (List<PitchRecord>) -> Unit
) {
    val live = state.liveState
    val pendingCount = state.pendingRecords.size
    val resultOnlyRecords = remember(state.pitchRecords) {
        state.pitchRecords.filter { rec ->
            val evType = GameStateReducer.resolveEventType(rec)
            when (evType) {
                PitchRecord.EVENT_AT_BAT, PitchRecord.EVENT_RUNNER -> true
                PitchRecord.EVENT_SUBSTITUTION -> rec.playResultDetail != "投手交代"
                PitchRecord.EVENT_PITCH -> !rec.playResultDetail.isNullOrBlank()
                else -> false
            }
        }
    }
    var displayLimit by remember(historyFilterMode) { mutableStateOf(80) }
    val filteredAllRecords = remember(state.pitchRecords, resultOnlyRecords, historyFilterMode) {
        val base = when (historyFilterMode) {
            0 -> resultOnlyRecords
            2 -> state.pendingRecords
            else -> state.pitchRecords
        }
        base.sortedByDescending { it.id }
    }
    val displayedRecords = remember(filteredAllRecords, displayLimit) {
        filteredAllRecords.take(displayLimit)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "スコア内容修正（${live.inning}回${if (live.isTop) "表" else "裏"}・全${state.pitchRecords.size}件）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "マトリクスのセル、または履歴行をタップすると打撃結果・送球経路を修正できます",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = historyViewMode == 0,
                onClick = { onViewModeChange(0) },
                label = { Text("マトリクス") }
            )
            FilterChip(
                selected = historyViewMode == 1,
                onClick = { onViewModeChange(1) },
                label = {
                    Text(if (pendingCount > 0) "試合記録履歴 (要確認$pendingCount)" else "試合記録履歴")
                }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        if (historyViewMode == 0) {
            ScoreEditMatrixSection(
                state = state,
                isTop = historyMatrixIsTop,
                onIsTopChanged = onMatrixIsTopChange,
                onSelectCellRecords = { records ->
                    if (records.size == 1) {
                        onEditRecord(records.first())
                    } else if (records.size > 1) {
                        onSelectMultipleRecords(records)
                    }
                }
            )
        } else {
            ScoreEntryHistoryListSection(
                state = state,
                historyFilterMode = historyFilterMode,
                resultOnlyCount = resultOnlyRecords.size,
                pendingCount = pendingCount,
                displayedRecords = displayedRecords,
                onFilterModeChange = onFilterModeChange,
                onEditRecord = onEditRecord
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "全${filteredAllRecords.size}件中 ${displayedRecords.size}件を表示",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (filteredAllRecords.size > displayedRecords.size) {
                    TextButton(onClick = { displayLimit += 80 }) {
                        Text("さらに80件表示", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ScoreEntryHistoryListSection(
    state: ScoreEntryUiState,
    historyFilterMode: Int,
    resultOnlyCount: Int,
    pendingCount: Int,
    displayedRecords: List<PitchRecord>,
    onFilterModeChange: (Int) -> Unit,
    onEditRecord: (PitchRecord) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = historyFilterMode == 0,
            onClick = { onFilterModeChange(0) },
            label = { Text("結果のみ ($resultOnlyCount)") }
        )
        FilterChip(
            selected = historyFilterMode == 1,
            onClick = { onFilterModeChange(1) },
            label = { Text("全投球 (${state.pitchRecords.size})") }
        )
        FilterChip(
            selected = historyFilterMode == 2,
            onClick = { onFilterModeChange(2) },
            label = { Text("要確認 ($pendingCount)") }
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    if (displayedRecords.isEmpty()) {
        Text(
            text = if (historyFilterMode == 2) "要確認（保留中）のプレイはありません" else "まだ記録がありません",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        return
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "回/結果",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(74.dp)
            )
            Text(
                text = "打者",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "球",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(30.dp)
            )
            Text(
                text = "内容",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.3f)
            )
        }
    }
    Surface(
        shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            displayedRecords.forEachIndexed { idx, record ->
                ScoreEntryHistoryRow(
                    record = record,
                    state = state,
                    onEditRecord = onEditRecord
                )
                if (idx < displayedRecords.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Suppress("CyclomaticComplexMethod")
@Composable
private fun ScoreEntryHistoryRow(
    record: PitchRecord,
    state: ScoreEntryUiState,
    onEditRecord: (PitchRecord) -> Unit
) {
    val evType = GameStateReducer.resolveEventType(record)
    val badge = ScoreStatsUtils.formatPlayLogBadge(record)
    val inningLabel = "${record.inning}${if (record.isTop) "表" else "裏"}"
    val batterName = state.allPlayers.find { it.id == record.batterId }?.name ?: "-"
    val orderPrefix = record.battingOrder?.takeIf { it > 0 }?.let { "${it}番 " } ?: ""
    val pitchText = if (record.pitchNumberInAtBat > 0) "${record.pitchNumberInAtBat}" else "-"
    val isEditable = evType != PitchRecord.EVENT_INNING_CHANGE && evType != PitchRecord.EVENT_SUBSTITUTION
    val contentText = when (evType) {
        PitchRecord.EVENT_INNING_CHANGE -> "攻守交代"
        PitchRecord.EVENT_SUBSTITUTION -> formatSubstitutionSummary(record, state.allPlayers)
        PitchRecord.EVENT_RUNNER -> {
            val runs = if (record.runsScored > 0) " +${record.runsScored}点" else ""
            "${record.playResultDetail ?: "走塁"}$runs"
        }
        PitchRecord.EVENT_AT_BAT -> {
            val seq = record.playSequence?.let { " ($it)" } ?: ""
            val runs = if (record.runsScored > 0) " +${record.runsScored}点" else ""
            "${record.playResultDetail ?: "打撃"}$seq$runs"
        }
        else -> {
            val sub = when (record.pitchSubType) {
                PitchRecord.PITCH_SUB_SWING -> "(空振)"
                PitchRecord.PITCH_SUB_CALLED -> "(見逃)"
                else -> ""
            }
            val detail = record.playResultDetail?.let { "→$it" } ?: ""
            "${record.pitchResult}$sub$detail"
        }
    }

    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        if (refined && record.isPending) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(com.example.baseballscoresheet.theme.PitchWarningOrange)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .background(
                    if (record.isPending) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                    else Color.Transparent
                )
                .then(if (isEditable) Modifier.clickable { onEditRecord(record) } else Modifier)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            if (evType == PitchRecord.EVENT_SUBSTITUTION || evType == PitchRecord.EVENT_INNING_CHANGE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = inningLabel,
                        style = if (refined) {
                            MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontSize = 10.sp)
                        } else {
                            MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(26.dp)
                    )
                    if (badge != null) {
                        val (bgColor, fgColor) = resolvePowerProBadgeColors(badge.category)
                        Surface(shape = RoundedCornerShape(4.dp), color = bgColor) {
                            Text(
                                text = badge.label,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = fgColor,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = contentText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "閲覧のみ",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.width(74.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = inningLabel,
                            style = if (refined) {
                                MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontSize = 10.sp)
                            } else {
                                MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(24.dp)
                        )
                        if (badge != null) {
                            val (bgColor, fgColor) = resolvePowerProBadgeColors(badge.category)
                            Surface(shape = RoundedCornerShape(4.dp), color = bgColor) {
                                Text(
                                    text = badge.label,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fgColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        } else {
                            Text(
                                text = record.pitchResult.take(2),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "$orderPrefix$batterName",
                        style = if (refined) {
                            MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontSize = 11.sp)
                        } else {
                            MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = pitchText,
                        style = if (refined) {
                            MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontSize = 11.sp)
                        } else {
                            MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(30.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1.3f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = contentText,
                            fontSize = 11.sp,
                            fontWeight = if (record.isPending) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isEditable) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "編集可能",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(13.dp)
                            )
                        }
                        if (record.isPending) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiary,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                Text(
                                    text = if (refined) "?" else "要",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (record.memo.isNotBlank() && evType != PitchRecord.EVENT_SUBSTITUTION) {
                Text(
                    text = "メモ: ${record.memo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}
