package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import java.util.Locale

/**
 * Issue #54「紙スコアからの後追い高速転記モード」画面。
 * BSO・1球投球数・タイマーは省略し、方向先押し＋打席結果の2タップ高速転記に特化する。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FastTranscribeScreen(
    repository: DataRepository,
    gameId: Long,
    onGameFinished: (Long) -> Unit,
    onBack: () -> Unit,
    onSwitchToScoreEntry: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vm: FastTranscribeViewModel = viewModel(
        key = "fast_transcribe_$gameId",
        factory = FastTranscribeViewModel.Factory(repository, gameId)
    )
    val state by vm.uiState.collectAsState()

    var selectedDirection by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<FastTranscribeDirection?>(null) }
    var selectedRunnerBase by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    var showSubstitutionSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showPitchSupplementSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showTieBreakerSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showFinishConfirmDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isFinishing by remember { mutableStateOf(false) }
    var editingRecordId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    var cellRecordIdsToPick by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }
    var recordPendingDeleteId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    var showGridTop by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    val editingRecord = editingRecordId?.let { id -> state.pitchRecords.find { it.id == id } }
    val cellRecordsToPick = remember(cellRecordIdsToPick, state.pitchRecords) {
        if (cellRecordIdsToPick.isEmpty()) {
            null
        } else {
            val idSet = cellRecordIdsToPick.toSet()
            state.pitchRecords.filter { it.id in idSet }.takeIf { it.isNotEmpty() }
        }
    }
    val recordPendingDelete = recordPendingDeleteId?.let { id -> state.pitchRecords.find { it.id == id } }

    androidx.compose.runtime.LaunchedEffect(state.liveState.isTop) {
        showGridTop = state.liveState.isTop
    }

    val activeBases = remember(state.liveState.runner1, state.liveState.runner2, state.liveState.runner3) {
        FastTranscribeEngine.activeRunnerBases(state.liveState)
    }
    val effectiveRunnerBase = selectedRunnerBase?.takeIf { it in activeBases } ?: activeBases.firstOrNull()
    val contextualKinds = remember(state.liveState.outs, state.liveState.runner1, state.liveState.runner2, state.liveState.runner3) {
        FastTranscribeEngine.availableContextualAtBatKinds(state.liveState)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "高速転記",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { onSwitchToScoreEntry(gameId) },
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        Text("通常", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    IconButton(onClick = { showSubstitutionSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = "交代挿入"
                        )
                    }
                    IconButton(onClick = { showPitchSupplementSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.SportsBaseball,
                            contentDescription = "球数補完"
                        )
                    }
                    IconButton(
                        onClick = { vm.undo { msg -> AppToast.show(msg) } },
                        enabled = state.canUndo
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = "取り消し"
                        )
                    }
                    IconButton(
                        onClick = { showFinishConfirmDialog = true },
                        enabled = !isFinishing
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "試合終了"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            // 1. 上部ミニスコアグリッド（タップで既存過去プレー詳細編集ダイアログ）
            FastTranscribeMiniGridSection(
                state = state,
                isTop = showGridTop,
                onToggleSide = { showGridTop = it },
                onTapCellRecords = { records ->
                    if (records.size > 1) {
                        cellRecordIdsToPick = records.map { it.id }
                    } else {
                        editingRecordId = records.firstOrNull()?.id
                    }
                }
            )

            // 1.5 強制チェンジ・タイブレーク配置ショートカット
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                OutlinedButton(
                    onClick = {
                        vm.recordManualChange { msg -> AppToast.show(msg) }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 34.dp)
                ) {
                    Text("チェンジ（強制交代）", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showTieBreakerSheet = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 34.dp)
                ) {
                    Text("タイブレーク配置", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }

            // 2. 現在状況バー（イニング・アウト・得点・走者ダイヤモンド・直前記録ログ）
            FastTranscribeStatusCard(state = state)

            // 3. 現在の打席中の走塁帯（走者あり時のみ表示・打順維持）
            if (activeBases.isNotEmpty()) {
                FastTranscribeRunnerEventBar(
                    state = state,
                    activeBases = activeBases,
                    selectedBase = effectiveRunnerBase,
                    onSelectBase = { selectedRunnerBase = it },
                    onRecordRunnerEvent = { kind ->
                        vm.recordRunnerEvent(kind, effectiveRunnerBase)
                        AppToast.show("${kind.label}を記録")
                    }
                )
            }

            // 4. 直前打球の例外進塁補正バー（打球入力直後のみ表示）
            state.lastAtBatRecord?.let { lastRec ->
                FastTranscribeAdvanceAdjustBar(
                    lastRecordSummary = formatRecordSummary(lastRec, state.allPlayers, includeInning = false),
                    onAdjust = { adjustKind ->
                        vm.adjustPreviousAtBat(adjustKind)
                        AppToast.show("${adjustKind.label}を反映")
                    }
                )
            }

            // 5. 常設の打球方向チップ（2行・任意・先押し・確定時自動リセット）
            FastTranscribeDirectionPad(
                selectedDirection = selectedDirection,
                includeTenthFielder = state.game?.let { it.isTeeBall || it.isTossBall } == true,
                onSelectDirection = { dir ->
                    selectedDirection = if (selectedDirection == dir) null else dir
                }
            )

            // 6. 2段打席結果ボタン（上段: 定番固定 / 下段: 状況別）
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "打席結果（打順: ${state.currentBattingOrderNumber} ${state.currentBatter?.name ?: "打者"}）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (selectedDirection != null) {
                            NeutralTag(text = "方向: ${selectedDirection?.label}")
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FastTranscribeAtBatKind.primaryOptions.forEach { kind ->
                            val isHit = kind in setOf(
                                FastTranscribeAtBatKind.SINGLE,
                                FastTranscribeAtBatKind.DOUBLE,
                                FastTranscribeAtBatKind.TRIPLE,
                                FastTranscribeAtBatKind.HOME_RUN
                            )
                            if (isHit) {
                                Button(
                                    onClick = {
                                        vm.recordAtBat(kind, selectedDirection)
                                        selectedDirection = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text(kind.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        vm.recordAtBat(kind, selectedDirection)
                                        selectedDirection = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = if (kind == FastTranscribeAtBatKind.ERROR) {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    } else {
                                        ButtonDefaults.filledTonalButtonColors()
                                    },
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text(kind.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (contextualKinds.isNotEmpty()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            contextualKinds.forEach { kind ->
                                OutlinedButton(
                                    onClick = {
                                        vm.recordAtBat(kind, selectedDirection)
                                        selectedDirection = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 38.dp)
                                ) {
                                    Text(kind.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))
        }
    }

    if (showSubstitutionSheet) {
        FastTranscribeSubstitutionSheet(
            state = state,
            onDismiss = { showSubstitutionSheet = false },
            onApply = { subType, teamId, outId, inId, newPos, subBase ->
                vm.applySubstitution(subType, teamId, outId, inId, newPos, subBase) { ok ->
                    if (ok) {
                        AppToast.show("${subType.label}を挿入しました")
                    }
                }
            }
        )
    }

    if (showPitchSupplementSheet) {
        FastTranscribePitchSupplementSheet(
            state = state,
            onDismiss = { showPitchSupplementSheet = false },
            onApply = { mode, pitcherId, inning, isTop, targetPitches ->
                vm.applyPitchSupplement(mode, pitcherId, inning, isTop, targetPitches) { added ->
                    if (added > 0) {
                        AppToast.show("投球数を+${added}球補完しました")
                    }
                }
            }
        )
    }

    if (showFinishConfirmDialog) {
        var selectedEndReason by remember(state.game?.endReason) { mutableStateOf(state.game?.endReason.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showFinishConfirmDialog = false
                isFinishing = false
            },
            title = { Text("試合を終了しますか？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("転記を完了して試合結果画面へ移動します。")
                    Text(
                        text = "終了種別（任意）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.baseballscoresheet.data.Game.END_REASON_OPTIONS.forEach { (value, label) ->
                            FilterChip(
                                selected = selectedEndReason == value,
                                onClick = { selectedEndReason = value },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isFinishing,
                    onClick = {
                        isFinishing = true
                        showFinishConfirmDialog = false
                        vm.finishGame(
                            endReason = selectedEndReason,
                            onFinished = { id ->
                                isFinishing = false
                                AppToast.show("試合を終了しました")
                                onGameFinished(id)
                            },
                            onBlocked = { isFinishing = false }
                        )
                    }
                ) {
                    Text("終了する")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishConfirmDialog = false }) {
                    Text("キャンセル")
                }
            }
        )
    }

    if (showTieBreakerSheet) {
        com.example.baseballscoresheet.ui.components.AppFormBottomSheet(
            title = "タイブレーク配置",
            subtitle = "現在の回・攻撃側にタイブレーク走者を配置します（非自責点）",
            onDismiss = { showTieBreakerSheet = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                FastTranscribeTieBreakerMode.entries.forEach { tbMode ->
                    OutlinedButton(
                        onClick = {
                            showTieBreakerSheet = false
                            vm.applyTieBreaker(
                                mode = tbMode,
                                onApplied = {
                                    AppToast.show("タイブレーク配置（${tbMode.label}）を記録")
                                },
                                onBlocked = { msg ->
                                    AppToast.show(msg)
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tbMode.label)
                    }
                }
            }
        }
    }

    cellRecordsToPick?.let { list ->
        com.example.baseballscoresheet.ui.components.AppFormBottomSheet(
            title = "編集する記録を選択（${list.size}件）",
            onDismiss = { cellRecordIdsToPick = emptyList() }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                list.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable {
                                cellRecordIdsToPick = emptyList()
                                editingRecordId = item.id
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatRecordSummary(item, state.allPlayers, includeInning = true),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            cellRecordIdsToPick = emptyList()
                            recordPendingDeleteId = item.id
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "この記録を削除",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    recordPendingDelete?.let { delTarget ->
        com.example.baseballscoresheet.ui.components.DeleteConfirmDialog(
            content = com.example.baseballscoresheet.ui.components.DeleteConfirmContent(
                title = "この記録を削除しますか？",
                message = formatRecordSummary(delTarget, state.allPlayers, includeInning = true),
                confirmLabel = "削除"
            ),
            onConfirm = {
                vm.deletePitchRecord(delTarget)
                recordPendingDeleteId = null
                AppToast.show("記録を削除しました")
            },
            onDismiss = { recordPendingDeleteId = null }
        )
    }

    editingRecord?.let { rec ->
        EditPlayRecordDialog(
            record = rec,
            summaryText = formatRecordSummary(rec, state.allPlayers, includeInning = true),
            onDismiss = { editingRecordId = null },
            onSave = { fielders, memo, isPending, newRunnerDetail, newPlayDetail ->
                vm.updatePitchRecordDetails(
                    record = rec,
                    selectedFielders = fielders,
                    memo = memo,
                    isPending = isPending,
                    newRunnerEventDetail = newRunnerDetail,
                    newPlayResultDetail = newPlayDetail
                )
                editingRecordId = null
                AppToast.show("記録を更新しました")
            }
        )
    }
}

@Composable
private fun FastTranscribeMiniGridSection(
    state: FastTranscribeUiState,
    isTop: Boolean,
    onToggleSide: (Boolean) -> Unit,
    onTapCellRecords: (List<PitchRecord>) -> Unit
) {
    val visitorLabel = state.visitorTeam?.abbreviation?.ifBlank { state.visitorTeam.name } ?: "先攻"
    val homeLabel = state.homeTeam?.abbreviation?.ifBlank { state.homeTeam.name } ?: "後攻"
    val orderList = if (isTop) state.visitorOrder else state.homeOrder
    val playerById = remember(state.allPlayers) { state.allPlayers.associateBy { it.id } }
    val gridCells = remember(state.pitchRecords, isTop, orderList) {
        FastTranscribeEngine.buildMiniGridCells(state.pitchRecords, isTop, orderList)
    }
    val maxInning = remember(state.liveState.inning, gridCells) {
        maxOf(1, state.liveState.inning, gridCells.keys.maxOfOrNull { it.first } ?: 1)
    }
    val maxOrder = remember(orderList, gridCells) {
        maxOf(9, orderList.maxOfOrNull { it.battingOrder } ?: 9, gridCells.keys.maxOfOrNull { it.second } ?: 9)
    }

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isTop,
                    onClick = { onToggleSide(true) },
                    label = { Text("表 $visitorLabel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                FilterChip(
                    selected = !isTop,
                    onClick = { onToggleSide(false) },
                    label = { Text("裏 $homeLabel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "マスで詳細編集",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.width(64.dp).padding(vertical = 3.dp, horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
                        Text("打順・選手", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    for (inn in 1..maxInning) {
                        Box(modifier = Modifier.width(50.dp).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = String.format(Locale.US, "%d回", inn),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                for (order in 1..maxOrder) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    val orderPlayer = orderList.find { it.battingOrder == order }?.let { playerById[it.playerId] }
                    val shortName = orderPlayer?.name?.take(3).orEmpty()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.width(64.dp).heightIn(min = 40.dp).padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = String.format(Locale.US, "%d %s", order, shortName),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        for (inn in 1..maxInning) {
                            val cell = gridCells[inn to order]
                            val cat = when {
                                cell == null -> null
                                cell.isHit -> AtBatBadgeCategory.HIT
                                cell.isWalkOrSac -> AtBatBadgeCategory.WALK
                                cell.isOut -> AtBatBadgeCategory.OUT
                                else -> AtBatBadgeCategory.OTHER
                            }
                            val (bg, fg) = if (cat != null) {
                                resolvePowerProBadgeColors(cat)
                            } else {
                                Color.Transparent to MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            }
                            val displayLabel = when {
                                cell == null -> "-"
                                cell.records.size > 1 -> "${cell.label}×${cell.records.size}"
                                else -> cell.label
                            }
                            Box(
                                modifier = Modifier
                                    .width(50.dp)
                                    .heightIn(min = 40.dp)
                                    .background(bg)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    .then(
                                        if (cell != null) {
                                            Modifier.clickable { onTapCellRecords(cell.records) }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = displayLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FastTranscribeStatusCard(state: FastTranscribeUiState) {
    val live = state.liveState
    val visitorAbbr = state.visitorTeam?.abbreviation?.ifBlank { state.visitorTeam.name } ?: "先攻"
    val homeAbbr = state.homeTeam?.abbreviation?.ifBlank { state.homeTeam.name } ?: "後攻"

    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            // 走者ダイヤモンド
            MiniRunnerDiamond(
                r1 = live.runner1 != null,
                r2 = live.runner2 != null,
                r3 = live.runner3 != null,
                modifier = Modifier.size(48.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = String.format(Locale.US, "%d回%s", live.inning, if (live.isTop) "表" else "裏"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%s %d - %d %s",
                            visitorAbbr,
                            live.visitorInningScores.sum(),
                            live.homeInningScores.sum(),
                            homeAbbr
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("O", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    repeat(2) { idx ->
                        val active = idx < live.outs
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "投: ${state.currentPitcher?.name ?: "未設定"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.lastLogSummary.isNotBlank()) {
                    Text(
                        text = state.lastLogSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniRunnerDiamond(
    r1: Boolean,
    r2: Boolean,
    r3: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.34f
        val baseSize = size.minDimension * 0.14f

        val top = Offset(cx, cy - radius)
        val right = Offset(cx + radius, cy)
        val bottom = Offset(cx, cy + radius)
        val left = Offset(cx - radius, cy)

        val lines = Path().apply {
            moveTo(top.x, top.y)
            lineTo(right.x, right.y)
            lineTo(bottom.x, bottom.y)
            lineTo(left.x, left.y)
            close()
        }
        drawPath(lines, color = inactiveColor, style = Stroke(width = 2f))

        fun drawBase(center: Offset, occupied: Boolean) {
            val path = Path().apply {
                moveTo(center.x, center.y - baseSize)
                lineTo(center.x + baseSize, center.y)
                lineTo(center.x, center.y + baseSize)
                lineTo(center.x - baseSize, center.y)
                close()
            }
            if (occupied) {
                drawPath(path, color = activeColor)
            } else {
                drawPath(path, color = inactiveColor, style = Stroke(width = 2f))
            }
        }

        drawBase(top, r2)
        drawBase(right, r1)
        drawBase(left, r3)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FastTranscribeRunnerEventBar(
    state: FastTranscribeUiState,
    activeBases: List<Int>,
    selectedBase: Int?,
    onSelectBase: (Int) -> Unit,
    onRecordRunnerEvent: (FastTranscribeRunnerEventKind) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "走塁イベント（打順維持）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (activeBases.size > 1) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeBases.forEach { base ->
                        val pid = when (base) {
                            1 -> state.liveState.runner1
                            2 -> state.liveState.runner2
                            3 -> state.liveState.runner3
                            else -> null
                        }
                        val name = state.allPlayers.find { it.id == pid }?.name ?: ""
                        FilterChip(
                            selected = selectedBase == base,
                            onClick = { onSelectBase(base) },
                            label = {
                                Text(
                                    text = String.format(Locale.US, "%d塁 %s", base, name.take(4)),
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FastTranscribeRunnerEventKind.entries.forEach { kind ->
                    OutlinedButton(
                        onClick = { onRecordRunnerEvent(kind) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 34.dp)
                    ) {
                        Text(kind.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FastTranscribeAdvanceAdjustBar(
    lastRecordSummary: String,
    onAdjust: (FastTranscribeAdvanceAdjustKind) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "直前打球の進塁補正: $lastRecordSummary",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FastTranscribeAdvanceAdjustKind.entries.forEach { kind ->
                    FilledTonalButton(
                        onClick = { onAdjust(kind) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 34.dp)
                    ) {
                        Text(kind.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun FastTranscribeDirectionPad(
    selectedDirection: FastTranscribeDirection?,
    includeTenthFielder: Boolean,
    onSelectDirection: (FastTranscribeDirection) -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "打球方向（任意・先押し）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (selectedDirection != null) {
                    Text(
                        text = "クリア",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onSelectDirection(selectedDirection) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FastTranscribeDirection.infieldOptions.forEach { dir ->
                    val selected = selectedDirection == dir
                    Surface(
                        onClick = { onSelectDirection(dir) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)) {
                            Text(
                                text = dir.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FastTranscribeDirection.outfieldOptionsFor(includeTenthFielder = includeTenthFielder).forEach { dir ->
                    val selected = selectedDirection == dir
                    Surface(
                        onClick = { onSelectDirection(dir) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)) {
                            Text(
                                text = dir.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
