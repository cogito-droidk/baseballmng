@file:Suppress("MatchingDeclarationName")
package com.example.baseballscoresheet.ui.detail

import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.PlayerDisplayFormatter
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.EmptyStateView
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.score.FieldDirectionPicker
import com.example.baseballscoresheet.ui.score.resolveRunnerEventCauseCode

@Composable
fun PlayHistoryEditTab(
    pitchRecords: List<PitchRecord>,
    allPlayers: List<Player>,
    visitorName: String,
    homeName: String,
    isGameFinished: Boolean,
    onResumeGameClick: () -> Unit,
    onUpdateRecord: (PitchRecord) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    modifier: Modifier = Modifier,
    maxFielders: Int = 9
) {
    val editableRecords = remember(pitchRecords) {
        pitchRecords.filter { PitchRecordEditHelper.isEditablePlayRecord(it) }
    }
    var editingRecord by remember { mutableStateOf<PitchRecord?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        // 上部案内＋記録再開アクションカード
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "記録の修正・見直し",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "各プレイをタップすると結果・打点・自責点・担当選手を修正できます。変更は全成績に即時反映されます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isGameFinished) {
                    OutlinedButton(
                        onClick = onResumeGameClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Outlined.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text("試合終了を解除してスコア入力画面に戻る")
                    }
                }
            }
        }

        if (editableRecords.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.History,
                title = "確定したプレイ履歴がありません",
                description = "スコア入力画面で打席や走塁を記録すると、ここに一覧表示されます。"
            )
        } else {
            val grouped = remember(editableRecords) {
                editableRecords.groupBy { it.inning to it.isTop }
            }
            grouped.forEach { (inningPair, records) ->
                val (inning, isTop) = inningPair
                val teamLabel = if (isTop) visitorName else homeName
                Text(
                    text = "${inning}回${if (isTop) "表" else "裏"}（$teamLabel）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = AppSpacing.xs)
                )

                records.forEach { record ->
                    val batterName = allPlayers.find { it.id == record.batterId }?.name ?: "不明"
                    val pitcherName = allPlayers.find { it.id == record.pitcherId }?.name ?: "不明"
                    val fielderText = PitchRecordEditHelper.formatFielderShort(record.fielderInvolved)
                    val detailLabel = buildString {
                        if (fielderText.isNotEmpty()) append(fielderText)
                        append(record.playResultDetail ?: record.pitchResult)
                    }

                    FlatSectionCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingRecord = record }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                                ) {
                                    Text(
                                        text = batterName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    NeutralTag(text = detailLabel)
                                    if (record.rbi > 0) {
                                        NeutralTag(text = "打点${record.rbi}")
                                    }
                                    if (!record.isEarnedRun) {
                                        NeutralTag(text = "非自責")
                                    }
                                }
                                Text(
                                    text = "投手: $pitcherName" +
                                        (if (record.runsScored > 0) " / 得点 ${record.runsScored}" else "") +
                                        (if (!record.playSequence.isNullOrBlank()) " / ${record.playSequence}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "修正",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    editingRecord?.let { target ->
        PitchRecordEditDialog(
            record = target,
            allPlayers = allPlayers,
            onDismiss = { editingRecord = null },
            onSave = { updated ->
                onUpdateRecord(updated)
                editingRecord = null
            },
            onDelete = { id ->
                onDeleteRecord(id)
                editingRecord = null
            },
            maxFielders = maxFielders
        )
    }
}

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
fun PitchRecordEditDialog(
    record: PitchRecord,
    allPlayers: List<Player>,
    onDismiss: () -> Unit,
    onSave: (PitchRecord) -> Unit,
    onDelete: (Long) -> Unit,
    maxFielders: Int = 9
) {
    var selectedDetail by remember(record.id) { mutableStateOf(record.playResultDetail ?: record.pitchResult) }
    var selectedFielder by remember(record.id) { mutableStateOf(record.fielderInvolved) }
    var selectedBattedBallType by remember(record.id) { mutableStateOf(record.battedBallType) }
    var selectedHitLocation by remember(record.id) { mutableStateOf(record.hitLocation) }
    var rbi by remember(record.id) { mutableIntStateOf(record.rbi) }
    var runsScored by remember(record.id) { mutableIntStateOf(record.runsScored) }
    var isEarnedRun by remember(record.id) { mutableStateOf(record.isEarnedRun) }
    var batterId by remember(record.id) { mutableLongStateOf(record.batterId) }
    var pitcherId by remember(record.id) { mutableLongStateOf(record.pitcherId) }
    var editScopeMode by remember(record.id) { mutableIntStateOf(0) } // 0=アウト数不変, 1=アウト数変化
    var outDeltaConfirmed by remember(record.id) { mutableStateOf(false) }

    val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント"
    val hasRunnerOut = record.runnerMovements.any { it.isOut } || record.playResultType == "アウト"
    var runnerIsOutMode by remember(record.id) { mutableStateOf(hasRunnerOut) }
    val initialOutCount = remember(record.id, record.playResultDetail) {
        PitchRecordEditHelper.estimateOutCountForDetail(record.playResultDetail ?: record.pitchResult)
    }
    val newOutCount = remember(selectedDetail) {
        PitchRecordEditHelper.estimateOutCountForDetail(selectedDetail)
    }
    val outDelta = newOutCount - initialOutCount
    LaunchedEffect(outDelta) {
        if (outDelta == 0) outDeltaConfirmed = false
    }

    val allDetailChoices = remember(record.id, isRunnerEvent, runnerIsOutMode) {
        val base = if (isRunnerEvent) {
            if (runnerIsOutMode) PitchRecordEditHelper.editableRunnerOutDetails else PitchRecordEditHelper.editableRunnerAdvanceDetails
        } else {
            PitchRecordEditHelper.editableResultDetails.map { it.first }
        }
        if (selectedDetail.isNotBlank() && selectedDetail !in base) listOf(selectedDetail) + base else base
    }
    val filteredDetailChoices = remember(allDetailChoices, editScopeMode, initialOutCount, isRunnerEvent) {
        if (isRunnerEvent) {
            allDetailChoices
        } else {
            allDetailChoices.filter { choice ->
                val sameOuts = PitchRecordEditHelper.estimateOutCountForDetail(choice) == initialOutCount
                if (editScopeMode == 0) sameOuts else !sameOuts
            }.ifEmpty { allDetailChoices }
        }
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val batterTeamId = remember(allPlayers, record.batterId) {
        allPlayers.find { it.id == record.batterId }?.teamId
    }
    val pitcherTeamId = remember(allPlayers, record.pitcherId) {
        allPlayers.find { it.id == record.pitcherId }?.teamId
    }
    val batterCandidates = remember(allPlayers, batterTeamId) {
        if (batterTeamId != null) allPlayers.filter { it.teamId == batterTeamId } else allPlayers
    }
    val pitcherCandidates = remember(allPlayers, pitcherTeamId) {
        if (pitcherTeamId != null) allPlayers.filter { it.teamId == pitcherTeamId } else allPlayers
    }
    var batterMenuExpanded by remember { mutableStateOf(false) }
    var pitcherMenuExpanded by remember { mutableStateOf(false) }

    val confirmAllowed = outDelta == 0 || outDeltaConfirmed
    AppFormBottomSheet(
        title = "${record.inning}回${if (record.isTop) "表" else "裏"} の記録を修正",
        onDismiss = onDismiss,
        confirmText = "保存して再計算",
        confirmEnabled = confirmAllowed,
        onConfirm = {
            val outcome = PitchRecordEditHelper.applyPlayResultEditWithValidation(
                record = record,
                newDetail = selectedDetail,
                fielderInvolved = selectedFielder,
                rbi = rbi,
                runsScored = runsScored,
                isEarnedRun = isEarnedRun,
                batterId = batterId,
                pitcherId = pitcherId
            )
            val err = outcome.errorMessage
            if (err != null) {
                AppToast.show(err)
            } else {
                val finalRecord = outcome.record.copy(
                    battedBallType = if (!isRunnerEvent) selectedBattedBallType else record.battedBallType,
                    hitLocation = if (!isRunnerEvent) selectedHitLocation else record.hitLocation
                )
                onSave(finalRecord)
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            if (!isRunnerEvent) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(
                        selected = editScopeMode == 0,
                        onClick = { editScopeMode = 0 },
                        label = {
                            Text(
                                "アウト数不変",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = editScopeMode == 1,
                        onClick = { editScopeMode = 1 },
                        label = {
                            Text(
                                "アウト数変更",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    FilterChip(
                        selected = !runnerIsOutMode,
                        onClick = {
                            if (runnerIsOutMode) {
                                runnerIsOutMode = false
                                val advanceChoices = PitchRecordEditHelper.editableRunnerAdvanceDetails
                                if (selectedDetail !in advanceChoices) {
                                    selectedDetail = if (selectedDetail == "盗塁死") "盗塁" else advanceChoices.first()
                                }
                            }
                        },
                        label = { Text("進塁系", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = runnerIsOutMode,
                        onClick = {
                            if (!runnerIsOutMode) {
                                runnerIsOutMode = true
                                val outChoices = PitchRecordEditHelper.editableRunnerOutDetails
                                if (selectedDetail !in outChoices) {
                                    selectedDetail = if (selectedDetail == "盗塁") "盗塁死" else outChoices.first()
                                }
                            }
                        },
                        label = { Text("アウト系", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 打撃結果の選択
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Text(
                    text = if (!isRunnerEvent && editScopeMode == 0) {
                        "結果（安打⇔エラー・野選など）"
                    } else if (!isRunnerEvent) {
                        "結果（ヒット⇔アウト・併殺打など）"
                    } else {
                        "結果"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    filteredDetailChoices.forEach { detail ->
                        FilterChip(
                            selected = selectedDetail == detail,
                            onClick = {
                            selectedDetail = detail
                            if (!isRunnerEvent) {
                                val nextType = PitchRecordEditHelper.resolvePlayResultType(detail)
                                isEarnedRun = PlayClassification.resolveAtBatIsEarnedRun(
                                    playResultType = nextType,
                                    playResultDetail = detail,
                                    memo = record.memo,
                                    movementCauses = record.runnerMovements.map { it.cause },
                                    defaultValue = if (nextType == "エラー" || detail == "打撃妨害") false else true
                                )
                                if (detail == "本塁打" || detail == "ランニング本塁打") {
                                    val runnerCount = record.runnerMovements.count { it.fromBase > 0 && !it.isOut }
                                    runsScored = maxOf(runsScored, runnerCount + 1)
                                }
                            }
                        },
                            label = { Text(detail) }
                        )
                    }
                }
            }

            if (outDelta != 0) {
                OutDeltaGuardCard(
                    outDelta = outDelta,
                    confirmed = outDeltaConfirmed,
                    onConfirmedChange = { outDeltaConfirmed = it }
                )
            }

            // 打球方向・関与野手（打撃結果登録と同一のフィールド図UI）
            val selectedFieldersList = remember(selectedFielder, maxFielders) {
                listOfNotNull(selectedFielder?.takeIf { it in 1..maxFielders })
            }
            FieldDirectionPicker(
                selectedFielders = selectedFieldersList,
                onFielderTapped = { num -> selectedFielder = num },
                onUndoFielder = { selectedFielder = null },
                onClearFielders = { selectedFielder = null },
                allowChaining = false,
                showOutfieldGapButtons = !isRunnerEvent,
                hitLocation = if (!isRunnerEvent) selectedHitLocation else null,
                onGapTapped = { gap ->
                    selectedFielder = gap.firstOrNull()
                    selectedHitLocation = "GAP"
                },
                helperHint = if (isRunnerEvent) {
                    "関与野手をタップ（省略可）"
                } else {
                    "打球方向をタップ（左中間・右中間も1タップ可）"
                },
                maxFielders = maxFielders
            )

            // 打球質・落下位置（打撃記録のみ・打撃結果登録と同一コード）
            if (!isRunnerEvent) {
                BattedBallQualityAndLocationEditor(
                    battedBallType = selectedBattedBallType,
                    onBattedBallTypeChange = { selectedBattedBallType = if (selectedBattedBallType == it) null else it },
                    hitLocation = selectedHitLocation,
                    onHitLocationChange = { code ->
                        selectedHitLocation = if (selectedHitLocation == code) null else code
                    }
                )
            }

            // 打点・得点ステッパー（360dp・1.15x でも 48.dp タップ領域を確保するため縦積み）
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("打点 (RBI)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NumberStepperRow(
                        value = rbi,
                        onValueChange = { rbi = it },
                        min = 0,
                        max = 4,
                        decrementDescription = "打点を減らす",
                        incrementDescription = "打点を増やす"
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("得点", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NumberStepperRow(
                        value = runsScored,
                        onValueChange = { runsScored = it },
                        min = 0,
                        max = 4,
                        decrementDescription = "得点を減らす",
                        incrementDescription = "得点を増やす"
                    )
                }
            }

            // 自責点スイッチ
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自責点として記録", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "OFFにすると投手の自責点（防御率）から除外されます",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isEarnedRun,
                    onCheckedChange = { isEarnedRun = it }
                )
            }

            // 担当打者・投手変更
            if (batterCandidates.isNotEmpty()) {
                Box {
                    OutlinedButton(
                        onClick = { batterMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val name = batterCandidates.find { it.id == batterId }?.name ?: "不明"
                        Text("打者: $name", modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = batterMenuExpanded,
                        onDismissRequest = { batterMenuExpanded = false }
                    ) {
                        batterCandidates.forEach { player ->
                            DropdownMenuItem(
                                text = { Text(PlayerDisplayFormatter.formatWithNumber(player)) },
                                onClick = {
                                    batterId = player.id
                                    batterMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            if (pitcherCandidates.isNotEmpty()) {
                Box {
                    OutlinedButton(
                        onClick = { pitcherMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val name = pitcherCandidates.find { it.id == pitcherId }?.name ?: "不明"
                        Text("投手: $name", modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = pitcherMenuExpanded,
                        onDismissRequest = { pitcherMenuExpanded = false }
                    ) {
                        pitcherCandidates.forEach { player ->
                            DropdownMenuItem(
                                text = { Text(PlayerDisplayFormatter.formatWithNumber(player)) },
                                onClick = {
                                    pitcherId = player.id
                                    pitcherMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            TextButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.align(Alignment.Start)
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text("このプレイ記録を削除", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showDeleteConfirm) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "プレイ記録を削除しますか？",
                message = "この記録を削除すると、試合のスコア・打撃成績・投手成績が自動で再計算されます。"
            ),
            onConfirm = {
                showDeleteConfirm = false
                onDelete(record.id)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

/** アウト数が増減する修正時の警告カード＋必須確認チェック。 */
@Composable
fun OutDeltaGuardCard(
    outDelta: Int,
    confirmed: Boolean,
    onConfirmedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val deltaText = if (outDelta > 0) "+${outDelta} 増えます" else "${outDelta} 減ります"
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "アウト数が $deltaText。この回の走者状態と後続記録が再計算されます。",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onConfirmedChange(!confirmed) }
            ) {
                Checkbox(
                    checked = confirmed,
                    onCheckedChange = onConfirmedChange
                )
                Text(
                    text = "影響を確認して保存する",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

/** 打球質チップ＋落下位置チップ（打撃結果登録と同一コード体系）。 */
@Composable
fun BattedBallQualityAndLocationEditor(
    battedBallType: String?,
    onBattedBallTypeChange: (String) -> Unit,
    hitLocation: String?,
    onHitLocationChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hitLocationOptions = remember {
        listOf(
            "FRONT" to "前方",
            "OVER" to "頭上",
            "LINE" to "線上",
            "GAP" to "中間",
            "TEXAS" to "テキサス"
        )
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Text(
            text = "打球種別",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            PitchRecordEditHelper.battedBallTypeOptions.forEach { type ->
                FilterChip(
                    selected = battedBallType == type,
                    onClick = { onBattedBallTypeChange(type) },
                    label = { Text(type) }
                )
            }
        }
        Text(
            text = "落下位置（任意・打撃結果登録と共通）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            hitLocationOptions.forEach { (code, label) ->
                FilterChip(
                    selected = hitLocation == code,
                    onClick = { onHitLocationChange(code) },
                    label = { Text(label) }
                )
            }
        }
    }
}
