package com.example.baseballscoresheet.ui.setup

import android.graphics.Bitmap
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRulePresets
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.StrikeAmber
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.UiAnimationHelper
import com.example.baseballscoresheet.ui.icons.outlined.DragHandle
import com.example.baseballscoresheet.ui.share.BitmapSharePreviewDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SimRulePresetOption(
    val key: String,
    val label: String,
    val innings: Int,
    val rules: SimulationRules
)

/**
 * 期待得点シミュレーター v2 ボトムシート（3タブ構成・固定高さ）。
 * - タブ1「打順調整」: 大会ルール連動／手動上書き・期待得点＆確率分布・ドラッグ入替＆🔒固定
 * - タブ2「打順貢献度」: スロット別得点貢献度＋コンパクト選手別6指標＆打者タイプ切替
 * - タブ3「ベスト3提案」: 固定枠と大会ルールを反映した自動探索＆ワンタップ適用
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LineupSimulationSheet(
    innings: Int,
    simulations: Int,
    profiles: List<BatterRunProfile>,
    presetOverrides: Map<Long, BatterProfilePreset>,
    result: ExpectedRunsResult?,
    baseline: ExpectedRunsResult?,
    isRunning: Boolean,
    onSelectSimulations: (Int) -> Unit,
    onSaveBaseline: () -> Unit,
    onClearBaseline: () -> Unit,
    onPresetChange: (Long, BatterProfilePreset?) -> Unit,
    onResetPresets: () -> Unit,
    onRerun: () -> Unit,
    onDismiss: () -> Unit,
    onSelectInnings: ((Int) -> Unit)? = null,
    simulationRules: SimulationRules = SimulationRules(),
    onSelectSimulationRules: ((SimulationRules) -> Unit)? = null,
    savedTournamentRules: List<TournamentRuleConfig> = emptyList(),
    lockedSlotIndices: Set<Int> = emptySet(),
    onToggleLockSlot: ((Int) -> Unit)? = null,
    teamAverage: BatterRunProfile? = null,
    onApplyOrder: ((List<Long>) -> Unit)? = null,
    onReorderOrder: ((List<Long>) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchCandidateCount by rememberSaveable { mutableIntStateOf(200) }
    var isSearchingBest3 by remember { mutableStateOf(false) }
    val searchProgressFlow = remember { MutableStateFlow<String?>(null) }
    val searchProgressText by searchProgressFlow.collectAsState()
    var best3Results by remember { mutableStateOf<List<RankedLineupCandidate>>(emptyList()) }
    var best3Job by remember { mutableStateOf<Job?>(null) }
    val best3RequestId = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    var sharePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val presetOptions = remember(savedTournamentRules) {
        val saved = savedTournamentRules.map { r ->
            SimRulePresetOption(
                key = "saved_${r.tournamentName}",
                label = r.tournamentName,
                innings = r.maxInnings.coerceIn(1, 12),
                rules = SimulationRules(
                    runsPerInningLimit = r.effectiveChangeRuleRunsLimit,
                    batterAroundChangeEnabled = r.batterAroundChangeEnabled
                )
            )
        }
        val builtins = TournamentRulePresets.ALL.map { p ->
            SimRulePresetOption(
                key = "builtin_${p.id}",
                label = p.displayName,
                innings = p.rule.maxInnings.coerceIn(1, 12),
                rules = SimulationRules(
                    runsPerInningLimit = p.rule.effectiveChangeRuleRunsLimit,
                    batterAroundChangeEnabled = p.rule.batterAroundChangeEnabled
                )
            )
        }
        saved + builtins
    }

    var selectedPresetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val matchedPreset = remember(presetOptions, selectedPresetKey, innings, simulationRules) {
        val explicitMatch = selectedPresetKey?.let { key ->
            presetOptions.firstOrNull { it.key == key && it.innings == innings && it.rules == simulationRules }
        }
        explicitMatch ?: presetOptions.firstOrNull { it.innings == innings && it.rules == simulationRules }
    }
    val activeRuleLabel = matchedPreset?.label ?: "カスタム"

    // 条件（ルール・固定枠・選手顔ぶれ）変更時のみベスト3探索をキャンセル・クリアする（打順適用時の比較維持のため順序変化は無視）
    val playerIdSet = remember(profiles) { profiles.map { it.playerId }.toSet() }
    LaunchedEffect(innings, simulationRules, lockedSlotIndices, playerIdSet, simulations) {
        if (best3Job?.isActive == true) {
            best3RequestId.incrementAndGet()
            best3Job?.cancel()
            best3Job = null
            isSearchingBest3 = false
            searchProgressFlow.value = null
        }
        best3Results = emptyList()
    }
    DisposableEffect(Unit) {
        onDispose {
            best3Job?.cancel()
            best3Job = null
        }
    }

    val animEnabled = remember { UiAnimationHelper.areAnimatorsEnabled() }
    val targetAvg = (result?.averageRuns ?: 0.0).toFloat()
    val animatedAvg by animateFloatAsState(
        targetValue = targetAvg,
        animationSpec = UiAnimationHelper.standardTween(
            if (animEnabled) UiAnimationHelper.DURATION_SIMULATOR_MS else 0
        ),
        label = "simAvgRuns"
    )
    // Bug 10: 基準案Aと現在条件が一致する場合のみ差分比較を信頼する
    val rawComparison = if (baseline != null && result != null) {
        ExpectedRunsComparison(baseline = baseline, candidate = result)
    } else {
        null
    }
    val targetDiff = if (rawComparison?.conditionsMatch == true) rawComparison.diffRuns.toFloat() else 0f
    val animatedDiff by animateFloatAsState(
        targetValue = targetDiff,
        animationSpec = UiAnimationHelper.standardTween(
            if (animEnabled) UiAnimationHelper.DURATION_SIMULATOR_MS else 0
        ),
        label = "simDiffRuns"
    )

    val summaryScrollState = rememberScrollState()
    val contribScrollState = rememberScrollState()
    val best3ScrollState = rememberScrollState()

    val ruleSummary = remember(innings, simulationRules) {
        val parts = buildList {
            add("${innings}回想定")
            simulationRules.runsPerInningLimit?.let { add("${it}点交代") }
            if (simulationRules.batterAroundChangeEnabled) add("打者一巡交代")
        }
        parts.joinToString("・")
    }

    AppFormBottomSheet(
        title = "期待得点シミュレーター",
        subtitle = "$activeRuleLabel（$ruleSummary）",
        onDismiss = onDismiss,
        confirmText = "再試算",
        onConfirm = onRerun,
        dismissText = "閉じる",
        scrollable = false
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("打順調整", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("打順貢献度", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("ベスト3提案", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                )
            }

            val activeScrollState = when (selectedTab) {
                0 -> summaryScrollState
                1 -> contribScrollState
                else -> best3ScrollState
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .verticalScroll(activeScrollState)
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                when (selectedTab) {
                    0 -> LineupOrderAdjustTab(
                        innings = innings,
                        simulations = simulations,
                        simulationRules = simulationRules,
                        presetOptions = presetOptions,
                        matchedPresetKey = matchedPreset?.key,
                        activeRuleLabel = activeRuleLabel,
                        profiles = profiles,
                        lockedSlotIndices = lockedSlotIndices,
                        result = result,
                        comparison = rawComparison,
                        animatedAvg = animatedAvg,
                        animatedDiff = animatedDiff,
                        isRunning = isRunning,
                        onSelectPreset = { preset ->
                            selectedPresetKey = preset.key
                            onSelectInnings?.invoke(preset.innings)
                            onSelectSimulationRules?.invoke(preset.rules)
                        },
                        onSelectInnings = onSelectInnings?.let { cb ->
                            { nextInnings ->
                                selectedPresetKey = null
                                cb(nextInnings)
                            }
                        },
                        onSelectSimulationRules = onSelectSimulationRules?.let { cb ->
                            { nextRules ->
                                selectedPresetKey = null
                                cb(nextRules)
                            }
                        },
                        onSelectSimulations = onSelectSimulations,
                        onToggleLockSlot = onToggleLockSlot,
                        onReorderOrder = onReorderOrder ?: onApplyOrder,
                        onSaveBaseline = onSaveBaseline,
                        onClearBaseline = onClearBaseline,
                        onRerun = onRerun,
                        onSharePng = {
                            result?.let { res ->
                                scope.launch {
                                    val rendered = withContext(Dispatchers.Default) {
                                        LineupExpectedRunsImageExporter.renderBitmap(
                                            ruleLabel = activeRuleLabel,
                                            innings = innings,
                                            rules = simulationRules,
                                            profiles = profiles,
                                            result = res,
                                            baseline = baseline,
                                            lockedSlotIndices = lockedSlotIndices
                                        )
                                    }
                                    if (rendered == null) {
                                        AppToast.show("画像生成に失敗しました（メモリ不足）")
                                    } else {
                                        sharePreviewBitmap = rendered
                                    }
                                }
                            }
                        }
                    )

                    1 -> SlotContributionAndPlayersTab(
                        profiles = profiles,
                        result = result,
                        teamAverage = teamAverage,
                        presetOverrides = presetOverrides,
                        onPresetChange = onPresetChange,
                        onResetPresets = onResetPresets
                    )

                    else -> BestThreeOrdersTab(
                        profiles = profiles,
                        innings = innings,
                        rules = simulationRules,
                        lockedSlotIndices = lockedSlotIndices,
                        candidateCount = searchCandidateCount,
                        isSearching = isSearchingBest3,
                        progressText = searchProgressText,
                        results = best3Results,
                        onSelectCandidateCount = { searchCandidateCount = it },
                        onRunSearch = {
                            if (profiles.size < 2) return@BestThreeOrdersTab
                            best3Job?.cancel()
                            val myRequestId = best3RequestId.incrementAndGet()
                            isSearchingBest3 = true
                            searchProgressFlow.value = "${searchCandidateCount}通りをスクリーニング準備中..."
                            best3Job = scope.launch {
                                try {
                                    val ranked = withContext(Dispatchers.Default) {
                                        LineupExpectedRunsSimulator.findBestLineups(
                                            battingOrder = profiles,
                                            innings = innings,
                                            candidateCount = searchCandidateCount,
                                            evalSimulations = 2_000,
                                            finalSimulations = simulations,
                                            seed = LineupExpectedRunsSimulator.DEFAULT_SEED,
                                            rules = simulationRules,
                                            lockedSlotIndices = lockedSlotIndices,
                                            onProgress = { phase, current, total ->
                                                ensureActive()
                                                val shouldEmit = current == 1 || current == total || current % 20 == 0
                                                if (shouldEmit && best3RequestId.get() == myRequestId) {
                                                    searchProgressFlow.value = "$phase ($current/$total)"
                                                }
                                            }
                                        )
                                    }
                                    if (best3RequestId.get() == myRequestId) {
                                        best3Results = ranked
                                    }
                                } catch (_: CancellationException) {
                                    // 条件変更または画面終了に伴うキャンセルは無視
                                } finally {
                                    if (best3RequestId.get() == myRequestId) {
                                        isSearchingBest3 = false
                                        searchProgressFlow.value = null
                                    }
                                }
                            }
                        },
                        onApplyOrder = onApplyOrder
                    )
                }
            }
        }
    }

    sharePreviewBitmap?.let { bmp ->
        BitmapSharePreviewDialog(
            title = "期待得点シミュレーション共有",
            subtitle = "$activeRuleLabel（$ruleSummary）",
            bitmap = bmp,
            filePrefix = "lineup_expected_runs",
            chooserTitle = "期待得点シミュレーション結果を共有",
            onDismiss = { sharePreviewBitmap = null }
        )
    }
}

@Composable
private fun LineupOrderAdjustTab(
    innings: Int,
    simulations: Int,
    simulationRules: SimulationRules,
    presetOptions: List<SimRulePresetOption>,
    matchedPresetKey: String?,
    activeRuleLabel: String,
    profiles: List<BatterRunProfile>,
    lockedSlotIndices: Set<Int>,
    result: ExpectedRunsResult?,
    comparison: ExpectedRunsComparison?,
    animatedAvg: Float,
    animatedDiff: Float,
    isRunning: Boolean,
    onSelectPreset: (SimRulePresetOption) -> Unit,
    onSelectInnings: ((Int) -> Unit)?,
    onSelectSimulationRules: ((SimulationRules) -> Unit)?,
    onSelectSimulations: (Int) -> Unit,
    onToggleLockSlot: ((Int) -> Unit)?,
    onReorderOrder: ((List<Long>) -> Unit)?,
    onSaveBaseline: () -> Unit,
    onClearBaseline: () -> Unit,
    onRerun: () -> Unit,
    onSharePng: () -> Unit
) {
    // 大会ルールプリセット横スクロールチップ
    if (onSelectInnings != null || onSelectSimulationRules != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("大会ルール:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (matchedPresetKey == null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = activeRuleLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (matchedPresetKey == null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presetOptions.forEach { preset ->
                    FilterChip(
                        selected = matchedPresetKey == preset.key,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label, fontSize = 11.sp, maxLines = 1) },
                        modifier = Modifier.height(30.dp)
                    )
                }
            }
        }
    }

    // イニング数 & 交代ルール手動上書き（固定チップ廃止・ステッパー2行構成）
    if (onSelectInnings != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "試合回数",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
            com.example.baseballscoresheet.ui.components.NumberStepperRow(
                valueText = "${innings}回",
                onDecrement = { onSelectInnings((innings - 1).coerceIn(1, 12)) },
                onIncrement = { onSelectInnings((innings + 1).coerceIn(1, 12)) },
                canDecrement = innings > 1,
                canIncrement = innings < 12,
                decrementDescription = "試合回数を減らす",
                incrementDescription = "試合回数を増やす",
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (onSelectSimulationRules != null) {
        val currentLimit = simulationRules.runsPerInningLimit
        val isRunLimitEnabled = currentLimit != null && currentLimit > 0
        val isBatterAround = simulationRules.batterAroundChangeEnabled
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = isRunLimitEnabled,
                onClick = {
                    val nextLimit = if (isRunLimitEnabled) null else 5
                    onSelectSimulationRules(simulationRules.copy(runsPerInningLimit = nextLimit))
                },
                label = { Text("得点交代", fontSize = 11.sp, maxLines = 1) },
                modifier = Modifier.height(28.dp)
            )
            if (isRunLimitEnabled) {
                val safeLimit = currentLimit.coerceIn(1, 15)
                com.example.baseballscoresheet.ui.components.NumberStepperRow(
                    valueText = "${safeLimit}点",
                    onDecrement = {
                        onSelectSimulationRules(
                            simulationRules.copy(runsPerInningLimit = (safeLimit - 1).coerceIn(1, 15))
                        )
                    },
                    onIncrement = {
                        onSelectSimulationRules(
                            simulationRules.copy(runsPerInningLimit = (safeLimit + 1).coerceIn(1, 15))
                        )
                    },
                    canDecrement = safeLimit > 1,
                    canIncrement = safeLimit < 15,
                    decrementDescription = "得点交代の上限を減らす",
                    incrementDescription = "得点交代の上限を増やす"
                )
            }
            FilterChip(
                selected = isBatterAround,
                onClick = {
                    onSelectSimulationRules(simulationRules.copy(batterAroundChangeEnabled = !isBatterAround))
                },
                label = { Text("打者一巡", fontSize = 11.sp, maxLines = 1) },
                modifier = Modifier.height(28.dp)
            )
        }
    }

    // 精度 & 再試算
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                LineupExpectedRunsSimulator.DEFAULT_SIMULATIONS to "標準 (10,000)",
                LineupExpectedRunsSimulator.HIGH_SIMULATIONS to "高精度 (20,000)"
            ).forEach { (count, label) ->
                FilterChip(
                    selected = simulations == count,
                    onClick = { onSelectSimulations(count) },
                    label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onSharePng,
                enabled = result != null,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(Icons.Outlined.Share, contentDescription = "結果PNG共有", modifier = Modifier.size(18.dp))
            }
            TextButton(
                onClick = onRerun,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(2.dp))
                Text("再試算", fontSize = 11.sp)
            }
        }
    }

    // 結果カード（再計算時も高さを崩さずスピナーのみ表示）
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (result == null && isRunning) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("試算中…", style = MaterialTheme.typography.bodySmall)
                }
            } else if (result == null || profiles.isEmpty()) {
                Text(
                    text = "打順（スタメン）に選手を配置すると期待得点を試算できます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "期待得点（平均）",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (isRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = LineupExpectedRunsSimulator.formatRuns(animatedAvg.toDouble()),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = " 点/試合",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                    if (comparison != null) {
                        if (comparison.conditionsMatch) {
                            val diffPositive = animatedDiff >= 0f
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (diffPositive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                )
                            ) {
                                Text(
                                    text = "案A比 ${LineupExpectedRunsSimulator.formatDiff(animatedDiff.toDouble())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (diffPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = StrikeAmber.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, StrikeAmber.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = "条件不一致（案A再保存を推奨）",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // 1+/3+/6+ 確率チップ
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProbabilityPill("1点以上", result.onePlusRate, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    ProbabilityPill("3点以上", result.threePlusRate, Color(0xFF2E7D32), Modifier.weight(1f))
                    ProbabilityPill("6点以上", result.sixPlusRate, StrikeAmber, Modifier.weight(1f))
                }

                // 積み上げバー
                StackedDistributionBar(result.distribution)

                // 打順の化学反応（言語化）（#117）
                val chemistryCombos = remember(profiles) {
                    val comboProfiles = profiles.mapIndexed { idx, p ->
                        val slgEst = p.singleRate + p.doubleRate * 2.0 + p.tripleRate * 3.0 + p.homeRunRate * 4.0
                        val contactEst = (1.0 - (p.outRate * 0.45)).coerceIn(0.4, 0.95)
                        com.example.baseballscoresheet.data.LineupComboPlayerProfile(
                            order = idx + 1,
                            name = p.playerName,
                            obp = p.obpEstimate,
                            slg = slgEst,
                            bbRate = p.walkRate,
                            contactRate = contactEst,
                            stealThreat = (p.stealRate * 1.6).coerceIn(0.0, 1.0)
                        )
                    }
                    com.example.baseballscoresheet.data.LineupChemistryExplainer.explainTopCombos(comboProfiles)
                }
                LineupChemistrySection(combos = chemistryCombos)
            }
        }
    }

    // 基準案Aボタン
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (comparison != null) {
            OutlinedButton(onClick = onClearBaseline, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                Text("案Aクリア", maxLines = 1, fontSize = 12.sp)
            }
        }
        Button(
            onClick = onSaveBaseline,
            enabled = result != null && !isRunning,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(if (comparison == null) "基準(案A)に保存" else "案Aを更新", maxLines = 1, fontSize = 12.sp)
        }
    }

    // ドラッグ並び替え + 🔒固定枠付き打順リスト
    if (profiles.isNotEmpty()) {
        HorizontalDivider()
        Text(
            text = "打順（⋮⋮ドラッグで入替・🔒でベスト3探索時に固定）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DraggableLockedLineupList(
            profiles = profiles,
            lockedSlotIndices = lockedSlotIndices,
            onToggleLockSlot = onToggleLockSlot,
            onReorderOrder = onReorderOrder
        )
    }
}

@Composable
private fun ProbabilityPill(
    label: String,
    ratio: Double,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                LineupExpectedRunsSimulator.formatPercent(ratio),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StackedDistributionBar(dist: ExpectedRunsDistribution) {
    val zeroColor = Color(0xFF9CA3AF)
    val oneTwoColor = Color(0xFF60A5FA)
    val threeFiveColor = Color(0xFF2E7D32)
    val sixPlusColor = StrikeAmber
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (dist.zero > 0.001) Box(Modifier.weight(dist.zero.toFloat()).fillMaxHeight().background(zeroColor))
            if (dist.oneToTwo > 0.001) Box(Modifier.weight(dist.oneToTwo.toFloat()).fillMaxHeight().background(oneTwoColor))
            if (dist.threeToFive > 0.001) Box(Modifier.weight(dist.threeToFive.toFloat()).fillMaxHeight().background(threeFiveColor))
            if (dist.sixPlus > 0.001) Box(Modifier.weight(dist.sixPlus.toFloat()).fillMaxHeight().background(sixPlusColor))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0点 ${LineupExpectedRunsSimulator.formatPercent(dist.zero)}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("1-2点 ${LineupExpectedRunsSimulator.formatPercent(dist.oneToTwo)}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("3-5点 ${LineupExpectedRunsSimulator.formatPercent(dist.threeToFive)}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("6点+ ${LineupExpectedRunsSimulator.formatPercent(dist.sixPlus)}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DraggableLockedLineupList(
    profiles: List<BatterRunProfile>,
    lockedSlotIndices: Set<Int>,
    onToggleLockSlot: ((Int) -> Unit)?,
    onReorderOrder: ((List<Long>) -> Unit)?
) {
    var localProfiles by remember { mutableStateOf(profiles) }
    var draggedSlot by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(44f) }
    val latestReorder = rememberUpdatedState(onReorderOrder)
    val latestExternalProfiles = rememberUpdatedState(profiles)

    LaunchedEffect(profiles) {
        if (draggedSlot == null) {
            localProfiles = profiles
        }
    }

    fun swapLocalSlots(fromIdx: Int, toIdx: Int) {
        if (fromIdx !in localProfiles.indices || toIdx !in localProfiles.indices || fromIdx == toIdx) return
        val next = localProfiles.toMutableList()
        val moved = next.removeAt(fromIdx)
        next.add(toIdx, moved)
        localProfiles = next
    }

    fun commitLocalOrderIfChanged() {
        val currentIds = localProfiles.map { it.playerId }
        val externalIds = latestExternalProfiles.value.map { it.playerId }
        if (currentIds != externalIds) {
            latestReorder.value?.invoke(currentIds)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (slotIdx in 0 until localProfiles.size) {
            val p = localProfiles[slotIdx]
            val isDragging = draggedSlot == slotIdx
            val isLocked = slotIdx in lockedSlotIndices
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isDragging) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = if (isDragging) 2.dp else 1.dp,
                    color = when {
                        isDragging -> MaterialTheme.colorScheme.primary
                        isLocked -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 10f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            translationY = dragOffsetY
                            scaleX = 1.02f
                            scaleY = 1.02f
                            shadowElevation = 14f
                        }
                    }
                    .onSizeChanged { if (it.height > 0) rowHeightPx = it.height.toFloat() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onReorderOrder != null) {
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = 28.dp)
                                .pointerInput(localProfiles.size) {
                                    var currentIdx = slotIdx
                                    try {
                                        detectDragGestures(
                                            onDragStart = {
                                                currentIdx = slotIdx
                                                draggedSlot = currentIdx
                                                dragOffsetY = 0f
                                            },
                                            onDragEnd = {
                                                commitLocalOrderIfChanged()
                                                draggedSlot = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                localProfiles = latestExternalProfiles.value
                                                draggedSlot = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val stepPx = (rowHeightPx + 6f).coerceAtLeast(48f)
                                                val threshold = stepPx * 0.55f
                                                val size = localProfiles.size
                                                while (dragOffsetY > threshold && currentIdx < size - 1) {
                                                    swapLocalSlots(currentIdx, currentIdx + 1)
                                                    currentIdx += 1
                                                    draggedSlot = currentIdx
                                                    dragOffsetY -= stepPx
                                                }
                                                while (dragOffsetY < -threshold && currentIdx > 0) {
                                                    swapLocalSlots(currentIdx, currentIdx - 1)
                                                    currentIdx -= 1
                                                    draggedSlot = currentIdx
                                                    dragOffsetY += stepPx
                                                }
                                            }
                                        )
                                    } finally {
                                        if (draggedSlot == currentIdx) {
                                            draggedSlot = null
                                            dragOffsetY = 0f
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DragHandle,
                                contentDescription = "ドラッグで打順入替",
                                modifier = Modifier.size(18.dp),
                                tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${slotIdx + 1}番",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(28.dp)
                    )
                    Text(
                        text = p.playerName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "出塁${LineupExpectedRunsSimulator.formatPercent(p.obpEstimate)}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onToggleLockSlot != null) {
                        IconButton(
                            onClick = { onToggleLockSlot(slotIdx) },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = if (isLocked) "固定解除" else "この打順を固定",
                                modifier = Modifier.size(16.dp),
                                tint = if (isLocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotContributionAndPlayersTab(
    profiles: List<BatterRunProfile>,
    result: ExpectedRunsResult?,
    teamAverage: BatterRunProfile?,
    presetOverrides: Map<Long, BatterProfilePreset>,
    onPresetChange: (Long, BatterProfilePreset?) -> Unit,
    onResetPresets: () -> Unit
) {
    if (result != null && result.slotContributions.isNotEmpty()) {
        val maxContrib = result.slotContributions.maxOrNull()?.coerceAtLeast(0.1) ?: 1.0
        Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("打順ごとの平均得点貢献", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                profiles.forEachIndexed { idx, p ->
                    val contrib = result.slotContributions.getOrNull(idx) ?: 0.0
                    val ratio = (contrib / maxContrib).toFloat().coerceIn(0.02f, 1f)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${idx + 1}番", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                        Text(p.playerName, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(ratio)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            "${LineupExpectedRunsSimulator.formatRuns(contrib)}点",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(42.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }

    if (teamAverage != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = StrikeAmber.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, StrikeAmber.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("基準確率（下位打線・控え基準 / ベイズ補正）", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                SixRateGridRow(profile = teamAverage, highlightAverage = false)
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("選手別6指標（自動 / タイプ指定）", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        if (presetOverrides.isNotEmpty()) {
            TextButton(onClick = onResetPresets, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(24.dp)) {
                Text("自動へ戻す", fontSize = 10.sp)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        profiles.forEachIndexed { idx, p ->
            val currentPreset = presetOverrides[p.playerId]
            val useAvg = p.source == BatterProfileSource.TEAM_AVERAGE
            val statusColor = when (p.source) {
                BatterProfileSource.PLAYER_STATS -> MaterialTheme.colorScheme.primary
                BatterProfileSource.TEAM_AVERAGE -> StrikeAmber
                BatterProfileSource.PRESET -> MaterialTheme.colorScheme.tertiary
            }
            val statusText = when (p.source) {
                BatterProfileSource.PLAYER_STATS -> "実成績"
                BatterProfileSource.TEAM_AVERAGE -> "チーム平均"
                BatterProfileSource.PRESET -> p.preset?.shortLabel ?: "プリセット"
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${idx + 1}番 ${p.playerName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusDotBadge(statusText, statusColor)
                    }
                    SixRateGridRow(profile = p, highlightAverage = useAvg)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        PresetMiniChip("自動", selected = currentPreset == null, modifier = Modifier.weight(1f)) { onPresetChange(p.playerId, null) }
                        PresetMiniChip("俊足", selected = currentPreset == BatterProfilePreset.SPEED, modifier = Modifier.weight(1f)) { onPresetChange(p.playerId, BatterProfilePreset.SPEED) }
                        PresetMiniChip("バランス", selected = currentPreset == BatterProfilePreset.BALANCED, modifier = Modifier.weight(1f)) { onPresetChange(p.playerId, BatterProfilePreset.BALANCED) }
                        PresetMiniChip("長打", selected = currentPreset == BatterProfilePreset.POWER, modifier = Modifier.weight(1f)) { onPresetChange(p.playerId, BatterProfilePreset.POWER) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BestThreeOrdersTab(
    profiles: List<BatterRunProfile>,
    innings: Int,
    rules: SimulationRules,
    lockedSlotIndices: Set<Int>,
    candidateCount: Int,
    isSearching: Boolean,
    progressText: String?,
    results: List<RankedLineupCandidate>,
    onSelectCandidateCount: (Int) -> Unit,
    onRunSearch: () -> Unit,
    onApplyOrder: ((List<Long>) -> Unit)?
) {
    val playerNameById = remember(profiles) { profiles.associate { it.playerId to it.playerName } }
    val ruleDesc = buildList {
        add("${innings}回")
        rules.runsPerInningLimit?.let { add("${it}点交代") }
        if (rules.batterAroundChangeEnabled) add("打者一巡")
        if (lockedSlotIndices.isNotEmpty()) add("固定${lockedSlotIndices.size}枠")
    }.joinToString("・")

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "条件（$ruleDesc）を反映し、固定した打順は動かさず残り枠でベスト3を探索します。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("候補数:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        listOf(200 to "200通り", 300 to "300通り", 500 to "500通り", 1_000 to "1000通り").forEach { (count, label) ->
            FilterChip(
                selected = candidateCount == count,
                onClick = { onSelectCandidateCount(count) },
                enabled = !isSearching,
                label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                modifier = Modifier.height(28.dp)
            )
        }
    }

    Button(
        onClick = onRunSearch,
        enabled = profiles.size >= 2 && !isSearching,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isSearching) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(progressText ?: "探索中…", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
        } else {
            Text(if (results.isEmpty()) "ベスト3打順を探索" else "条件で再探索")
        }
    }

    results.forEach { cand ->
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                width = if (cand.rank == 1) 1.5.dp else 1.dp,
                color = if (cand.rank == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${cand.rank}位  ${LineupExpectedRunsSimulator.formatRuns(cand.averageRuns)}点/試合",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (cand.rank == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "現在比 ${LineupExpectedRunsSimulator.formatDiff(cand.diffFromCurrent)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (cand.diffFromCurrent >= -0.005) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = cand.playerIds.mapIndexed { idx, pid ->
                        val lock = if (idx in lockedSlotIndices) "🔒" else ""
                        "${idx + 1}$lock.${playerNameById[pid] ?: "?"}"
                    }.joinToString(" → "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(cand.reason, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (onApplyOrder != null) {
                    OutlinedButton(
                        onClick = { onApplyOrder(cand.playerIds) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp).align(Alignment.End)
                    ) {
                        Text("この打順を適用", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SixRateGridRow(
    profile: BatterRunProfile,
    highlightAverage: Boolean
) {
    val bgColor = if (highlightAverage) StrikeAmber.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow
    val borderColor = if (highlightAverage) StrikeAmber.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
    val items = listOf(
        "単打" to profile.singleRate,
        "二塁" to profile.doubleRate,
        "三塁" to profile.tripleRate,
        "本塁" to profile.homeRunRate,
        "四死球" to profile.walkRate,
        "盗塁" to profile.stealRate
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        items.forEach { (label, rate) ->
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = bgColor,
                border = BorderStroke(0.5.dp, borderColor),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(vertical = 2.dp, horizontal = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = label, fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(
                        text = LineupExpectedRunsSimulator.formatPercent(rate),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusDotBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = "● $label",
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun PresetMiniChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(5.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 2.dp)
        )
    }
}
