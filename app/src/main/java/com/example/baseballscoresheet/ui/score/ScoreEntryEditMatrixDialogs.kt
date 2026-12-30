package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper

internal fun formatRecordSummary(
    record: PitchRecord,
    allPlayers: List<Player>,
    includeInning: Boolean
): String {
    val prefix = if (includeInning) "[${record.inning}${if (record.isTop) "表" else "裏"}] " else ""
    val batterName = allPlayers.find { it.id == record.batterId }?.name ?: "打者"
    val runsSuffix = if (record.runsScored > 0) " (+${record.runsScored}点)" else ""
    val seqSuffix = record.playSequence?.let { " ($it)" } ?: ""
    val ballTypeSuffix = record.battedBallType?.let { "[$it]" } ?: ""

    return when (GameStateReducer.resolveEventType(record)) {
        PitchRecord.EVENT_INNING_CHANGE -> "${prefix}攻守交代"
        PitchRecord.EVENT_SUBSTITUTION -> "$prefix${formatSubstitutionSummary(record, allPlayers)}"
        PitchRecord.EVENT_RUNNER -> "${prefix}$batterName：${record.playResultDetail ?: "走塁"}$runsSuffix"
        PitchRecord.EVENT_AT_BAT -> "${prefix}$batterName：${record.playResultDetail ?: "打撃"}$ballTypeSuffix$seqSuffix$runsSuffix"
        else -> {
            val subLabel = when (record.pitchSubType) {
                PitchRecord.PITCH_SUB_SWING -> "(空振)"
                PitchRecord.PITCH_SUB_CALLED -> "(見逃)"
                else -> ""
            }
            val detail = record.playResultDetail?.let { " → $it" } ?: ""
            "${prefix}$batterName (${record.pitchNumberInAtBat}球目)：${record.pitchResult}$subLabel$detail$runsSuffix"
        }
    }
}

/**
 * 横軸：回数、縦軸：打順（表・裏切替付き）で記録をタップ選択して修正できるマトリクスUI
 */
@Composable
internal fun ScoreEditMatrixSection(
    state: ScoreEntryUiState,
    isTop: Boolean,
    onIsTopChanged: (Boolean) -> Unit,
    onSelectCellRecords: (List<PitchRecord>) -> Unit
) {
    val visitorLabel = state.visitorTeam?.abbreviation?.ifBlank { state.visitorTeam.name } ?: "先攻"
    val homeLabel = state.homeTeam?.abbreviation?.ifBlank { state.homeTeam.name } ?: "後攻"
    val orderList = if (isTop) state.visitorOrder else state.homeOrder
    val playerMap = remember(state.allPlayers) { state.allPlayers.associateBy { it.id } }

    // 対象側（表 or 裏）の打席完了・走塁イベントを (inning, battingOrder) ごとに集約
    val sideRecords = remember(state.pitchRecords, isTop, orderList) {
        val playerToOrder = orderList.associate { it.playerId to it.battingOrder }
        state.pitchRecords
            .filter { rec ->
                rec.isTop == isTop &&
                    GameStateReducer.resolveEventType(rec) !in setOf(
                        PitchRecord.EVENT_INNING_CHANGE,
                        PitchRecord.EVENT_SUBSTITUTION
                    ) &&
                    (!rec.playResultDetail.isNullOrBlank() || !rec.playResultType.isNullOrBlank())
            }
            .mapNotNull { rec ->
                val order = rec.battingOrder?.takeIf { it > 0 } ?: playerToOrder[rec.batterId]
                if (order != null && order > 0) Triple(rec.inning, order, rec) else null
            }
    }

    val cellMap = remember(sideRecords) {
        sideRecords.groupBy({ it.first to it.second }, { it.third })
    }
    val maxInning = remember(state.liveState.inning, sideRecords) {
        maxOf(1, state.liveState.inning, sideRecords.maxOfOrNull { it.first } ?: 1)
    }
    val maxOrder = remember(orderList, sideRecords) {
        maxOf(9, orderList.maxOfOrNull { it.battingOrder } ?: 9, sideRecords.maxOfOrNull { it.second } ?: 9)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = isTop,
                onClick = { onIsTopChanged(true) },
                label = { Text("表（$visitorLabel）") }
            )
            FilterChip(
                selected = !isTop,
                onClick = { onIsTopChanged(false) },
                label = { Text("裏（$homeLabel）") }
            )
        }

        // 色分け凡例（野球ゲーム風カラー統一）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "安打" to AtBatBadgeCategory.HIT,
                "四死球・犠打飛" to AtBatBadgeCategory.WALK,
                "エラー・野選" to AtBatBadgeCategory.OTHER,
                "アウト" to AtBatBadgeCategory.OUT
            ).forEach { (label, cat) ->
                val (bg, fg) = resolvePowerProBadgeColors(cat)
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        val hScroll = rememberScrollState()
        val orderColWidth = 92.dp
        val inningColWidth = 60.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .horizontalScroll(hScroll)
        ) {
            // ヘッダー行（打順 | 1回 | 2回 | ...）
            Row(
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(orderColWidth)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "打順",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                for (inn in 1..maxInning) {
                    Box(
                        modifier = Modifier
                            .width(inningColWidth)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${inn}回",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 打順ごとの行
            for (order in 1..maxOrder) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val lineup = orderList.find { it.battingOrder == order }
                val playerName = lineup?.let { playerMap[it.playerId]?.name } ?: ""
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(orderColWidth)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = if (playerName.isNotBlank()) "$order. $playerName" else "${order}番",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    for (inn in 1..maxInning) {
                        val records = cellMap[inn to order].orEmpty()
                        val hasPending = records.any { it.isPending }
                        val latestRecord = records.lastOrNull()
                        val cellLabel = latestRecord?.let { formatMatrixCellLabel(it) } ?: ""
                        val isClickable = records.isNotEmpty()
                        val (cellBg, cellFg) = if (latestRecord != null) {
                            resolvePowerProBadgeColors(resolveMatrixCellCategory(latestRecord))
                        } else {
                            Color.Transparent to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .width(inningColWidth)
                                .height(40.dp)
                                .border(
                                    width = if (hasPending) 1.5.dp else 0.5.dp,
                                    color = if (hasPending) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                                .background(cellBg)
                                .then(
                                    if (isClickable) Modifier.clickable { onSelectCellRecords(records) }
                                    else Modifier
                                )
                                .padding(horizontal = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (cellLabel.isNotBlank()) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = cellLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cellFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (records.size > 1) {
                                        Text(
                                            text = "+${records.size - 1}",
                                            fontSize = 9.sp,
                                            color = cellFg.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "-",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 野球ゲーム風打席結果カラー（打者カードバッジ・マトリクス表で共通使用）
 * - 安打: ピンク / 四死球・犠打・犠飛・打撃妨害: 黄色 / エラー・野選・他出塁: 灰色 / アウト・凡退: 薄青灰
 */
@Composable
internal fun resolvePowerProBadgeColors(category: AtBatBadgeCategory): Pair<Color, Color> {
    val isDark = isSystemInDarkTheme()
    return when (category) {
        AtBatBadgeCategory.HIT -> if (isDark) {
            Color(0xFF831843).copy(alpha = 0.55f) to Color(0xFFFBCFE8)
        } else {
            Color(0xFFFCE7F3) to Color(0xFFBE185D)
        }
        AtBatBadgeCategory.WALK -> if (isDark) {
            Color(0xFF713F12).copy(alpha = 0.55f) to Color(0xFFFEF08A)
        } else {
            Color(0xFFFEF9C3) to Color(0xFFA16207)
        }
        AtBatBadgeCategory.OTHER -> if (isDark) {
            Color(0xFF4B5563).copy(alpha = 0.65f) to Color(0xFFE5E7EB)
        } else {
            Color(0xFFE5E7EB) to Color(0xFF374151)
        }
        AtBatBadgeCategory.OUT -> if (isDark) {
            Color(0xFF1E3A5F).copy(alpha = 0.45f) to Color(0xFFCBD5E1)
        } else {
            Color(0xFFEFF6FF) to Color(0xFF475569)
        }
    }
}

internal fun resolveMatrixCellCategory(record: PitchRecord): AtBatBadgeCategory {
    val detail = record.playResultDetail.orEmpty()
    if (detail in setOf("犠打", "送りバント", "犠飛", "打撃妨害", "走塁妨害")) return AtBatBadgeCategory.WALK
    return when (GameStateReducer.effectivePlayResultType(record)) {
        "安打" -> AtBatBadgeCategory.HIT
        "四死球" -> AtBatBadgeCategory.WALK
        "アウト" -> AtBatBadgeCategory.OUT
        else -> AtBatBadgeCategory.OTHER
    }
}

internal fun formatMatrixCellLabel(record: PitchRecord): String {
    ScoreStatsUtils.formatAtBatBadge(record)?.let { return it.label }
    val detail = record.playResultDetail.orEmpty()
    return detail.take(4).ifBlank { record.playResultType?.take(3) ?: "済" }
}

/**
 * 記録済みプレイの打撃結果・送球経路・コメント・保留状態を後から修正するダイアログ
 */
@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
internal fun EditPlayRecordDialog(
    record: PitchRecord,
    summaryText: String,
    onDismiss: () -> Unit,
    onSave: (
        selectedFielders: List<Int>,
        memo: String,
        isPending: Boolean,
        newRunnerEventDetail: String?,
        newPlayResultDetail: String?
    ) -> Unit = { _, _, _, _, _ -> },
    onSaveWithDetails: ((
        selectedFielders: List<Int>,
        memo: String,
        isPending: Boolean,
        newRunnerEventDetail: String?,
        newPlayResultDetail: String?,
        battedBallType: String?,
        hitLocation: String?
    ) -> Unit)? = null,
    onBattedBallChanged: ((battedBallType: String?, hitLocation: String?) -> Unit)? = null,
    maxFielders: Int = 9
) {
    val initialFielders = remember(record.id, record.playSequence, record.fielderInvolved, maxFielders) {
        val parsed = extractFielderNumbers(record.playSequence, maxFielders = maxFielders)
        if (parsed.isNotEmpty()) parsed else listOfNotNull(record.fielderInvolved?.takeIf { it in 1..maxFielders })
    }
    val selectedFielders = remember(record.id) { mutableStateListOf<Int>().apply { addAll(initialFielders) } }
    val isFieldersUnchanged = selectedFielders.toList() == initialFielders
    val preservedPlaySequence = record.playSequence?.takeIf {
        isFieldersUnchanged && it.isNotBlank() && it != initialFielders.joinToString("-")
    }
    var memoText by remember(record.id) { mutableStateOf(record.memo) }
    var isPending by remember(record.id) { mutableStateOf(record.isPending) }
    var selectedBattedBallType by remember(record.id) { mutableStateOf(record.battedBallType) }
    var selectedHitLocation by remember(record.id) { mutableStateOf(record.hitLocation) }
    var editScopeMode by remember(record.id) { mutableIntStateOf(0) } // 0=アウト数不変, 1=アウト数変化
    var outDeltaConfirmed by remember(record.id) { mutableStateOf(false) }

    val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER || record.pitchResult == "走塁イベント"
    val isAtBatEditable = !isRunnerEvent &&
        record.eventType != PitchRecord.EVENT_INNING_CHANGE &&
        record.eventType != PitchRecord.EVENT_SUBSTITUTION &&
        !record.playResultDetail.isNullOrBlank()
    val hasRunnerOut = record.runnerMovements.any { it.isOut } || record.playResultType == "アウト"
    var runnerIsOutMode by remember(record.id) { mutableStateOf(hasRunnerOut) }
    var runnerEventDetail by remember(record.id) { mutableStateOf(record.playResultDetail.orEmpty()) }
    var playResultDetail by remember(record.id) { mutableStateOf(record.playResultDetail.orEmpty()) }
    val initialOutCount = remember(record.id, record.playResultDetail) {
        PitchRecordEditHelper.estimateOutCountForDetail(record.playResultDetail.orEmpty())
    }
    val newOutCount = remember(playResultDetail) {
        PitchRecordEditHelper.estimateOutCountForDetail(playResultDetail)
    }
    val outDelta = if (isAtBatEditable) newOutCount - initialOutCount else 0
    LaunchedEffect(outDelta) {
        if (outDelta == 0) outDeltaConfirmed = false
    }

    val editableRunnerChoices = remember(isRunnerEvent, runnerIsOutMode, record.id) {
        if (!isRunnerEvent) {
            emptyList()
        } else {
            val base = if (runnerIsOutMode) {
                PitchRecordEditHelper.editableRunnerOutDetails
            } else {
                PitchRecordEditHelper.editableRunnerAdvanceDetails
            }
            val current = record.playResultDetail.orEmpty()
            if (current.isNotBlank() && current !in base) listOf(current) + base else base
        }
    }
    val editablePlayChoices = remember(record.id, editScopeMode, initialOutCount, isAtBatEditable) {
        val base = PitchRecordEditHelper.editableResultDetails.map { it.first }
        val current = record.playResultDetail.orEmpty()
        val all = if (isAtBatEditable && current.isNotBlank() && current !in base) listOf(current) + base else base
        all.filter { choice ->
            val sameOuts = PitchRecordEditHelper.estimateOutCountForDetail(choice) == initialOutCount
            if (editScopeMode == 0) sameOuts else !sameOuts
        }.ifEmpty { all }
    }

    val quickRoutes = remember {
        listOf(
            "6-3" to listOf(6, 3),
            "4-3" to listOf(4, 3),
            "5-3" to listOf(5, 3),
            "1-3" to listOf(1, 3),
            "6-4-3" to listOf(6, 4, 3),
            "4-6-3" to listOf(4, 6, 3)
        )
    }

    AppFormBottomSheet(
        title = "スコア内容修正",
        onDismiss = onDismiss,
        confirmText = if (isPending) "更新する" else "確認済みで保存",
        confirmEnabled = outDelta == 0 || outDeltaConfirmed,
        onConfirm = {
            val runnerDetail = if (isRunnerEvent) runnerEventDetail.takeIf { it.isNotBlank() } else null
            val playDetail = if (isAtBatEditable) playResultDetail.takeIf { it.isNotBlank() && it != record.playResultDetail } else null
            if (onSaveWithDetails != null) {
                onSaveWithDetails(
                    selectedFielders.toList(),
                    memoText,
                    isPending,
                    runnerDetail,
                    playDetail,
                    if (isAtBatEditable) selectedBattedBallType else record.battedBallType,
                    if (isAtBatEditable) selectedHitLocation else record.hitLocation
                )
            } else {
                if (isAtBatEditable) {
                    onBattedBallChanged?.invoke(selectedBattedBallType, selectedHitLocation)
                }
                onSave(
                    selectedFielders.toList(),
                    memoText,
                    isPending,
                    runnerDetail,
                    playDetail
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(10.dp)
                )
            }

            if (isAtBatEditable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = editScopeMode == 0,
                        onClick = { editScopeMode = 0 },
                        label = {
                            Text(
                                "アウト数不変",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = if (editScopeMode == 0) "打撃結果の変更（安打⇔エラー・野選など）" else "打撃結果の変更（ヒット⇔アウト・併殺打など）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    editablePlayChoices.forEach { choice ->
                        FilterChip(
                            selected = playResultDetail == choice,
                            onClick = { playResultDetail = choice },
                            label = { Text(choice, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (outDelta != 0) {
                    com.example.baseballscoresheet.ui.detail.OutDeltaGuardCard(
                        outDelta = outDelta,
                        confirmed = outDeltaConfirmed,
                        onConfirmedChange = { outDeltaConfirmed = it }
                    )
                }
                com.example.baseballscoresheet.ui.detail.BattedBallQualityAndLocationEditor(
                    battedBallType = selectedBattedBallType,
                    onBattedBallTypeChange = { selectedBattedBallType = if (selectedBattedBallType == it) null else it },
                    hitLocation = selectedHitLocation,
                    onHitLocationChange = { code ->
                        selectedHitLocation = if (selectedHitLocation == code) null else code
                    }
                )
            }

            if (isRunnerEvent && editableRunnerChoices.isNotEmpty()) {
                Text(
                    text = "走塁イベント種別（盗塁⇔盗塁死・暴投/捕逸など）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !runnerIsOutMode,
                        onClick = {
                            if (runnerIsOutMode) {
                                runnerIsOutMode = false
                                val advanceChoices = PitchRecordEditHelper.editableRunnerAdvanceDetails
                                if (runnerEventDetail !in advanceChoices) {
                                    runnerEventDetail = if (runnerEventDetail == "盗塁死") "盗塁" else advanceChoices.first()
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
                                if (runnerEventDetail !in outChoices) {
                                    runnerEventDetail = if (runnerEventDetail == "盗塁") "盗塁死" else outChoices.first()
                                }
                            }
                        },
                        label = { Text("アウト系", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    editableRunnerChoices.forEach { choice ->
                        FilterChip(
                            selected = runnerEventDetail == choice,
                            onClick = { runnerEventDetail = choice },
                            label = { Text(choice, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            FieldDirectionPicker(
                selectedFielders = selectedFielders,
                onFielderTapped = { num ->
                    if (selectedFielders.lastOrNull() != num) {
                        selectedFielders.add(num)
                    }
                },
                onUndoFielder = { selectedFielders.removeLastOrNull() },
                onClearFielders = { selectedFielders.clear() },
                allowChaining = true,
                quickSuggestions = quickRoutes,
                onSuggestionSelected = { route ->
                    selectedFielders.clear()
                    selectedFielders.addAll(route)
                },
                onChainDragged = { chain ->
                    selectedFielders.clear()
                    selectedFielders.addAll(chain)
                },
                maxFielders = maxFielders,
                showOutfieldGapButtons = isAtBatEditable,
                hitLocation = if (isAtBatEditable) selectedHitLocation else null,
                onGapTapped = { gap ->
                    selectedFielders.clear()
                    selectedFielders.addAll(gap)
                    selectedHitLocation = "GAP"
                },
                helperHint = if (preservedPlaySequence != null) {
                    "未変更のため元の表記（$preservedPlaySequence）を保持します"
                } else {
                    "送球経路・失策野手・打球方向をタップ／なぞって修正（任意）"
                }
            )

            OutlinedTextField(
                value = memoText,
                onValueChange = { memoText = it },
                label = { Text("コメント・メモ") },
                placeholder = { Text("例：サードから一塁へ送球アウト確認済み") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "要確認（保留）のままにする",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "OFFにすると確認済みとして保留を解除します",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isPending,
                    onCheckedChange = { isPending = it }
                )
            }
        }
    }
}
