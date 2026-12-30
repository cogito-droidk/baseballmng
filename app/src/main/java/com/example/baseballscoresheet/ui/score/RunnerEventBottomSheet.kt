package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.TermHelpIconButton
import com.example.baseballscoresheet.ui.components.TermHelpTab
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.ButtonBall
import com.example.baseballscoresheet.theme.ButtonStrike
import com.example.baseballscoresheet.ui.detail.ScorebookConfig

internal enum class RunnerInputStep {
    EVENT,
    DETAIL
}

internal fun defaultAccompanyingPitchForRunnerEvent(
    eventName: String,
    context: RunnerEventContext,
    currentBalls: Int
): String? {
    if (context != RunnerEventContext.GENERAL) return null
    return if (eventName in listOf("暴投", "捕逸") && currentBalls < 3) {
        "ボール"
    } else {
        null
    }
}

/**
 * 走塁イベント（盗塁・暴投・捕逸・ボーク・けん制悪送球・ボールデッド・送球エラー進塁・牽制死・盗塁死・走塁死）用ボトムシート
 */
private fun defaultRunnerDest(
    base: Int,
    hasRunner: Boolean,
    selectedBase: Int,
    isOutEvent: Boolean,
    isRundownEvent: Boolean,
    isRundownErrorSafe: Boolean,
    isAllAdvance: Boolean
): Int? {
    if (!hasRunner) return null
    return when {
        isOutEvent && selectedBase == base -> 0
        isRundownEvent && isRundownErrorSafe && selectedBase == base -> base
        isAllAdvance || (!isOutEvent && !isRundownEvent && selectedBase == base) -> base + 1
        else -> base
    }
}

private data class RunnerEventValidation(
    val isDuplicated: Boolean,
    val isOvertaken: Boolean,
    val newOutsCount: Int,
    val isOutsExceeded: Boolean,
    val isInvalidThirdOutRun: Boolean
) {
    val isInvalid: Boolean
        get() = isDuplicated || isOvertaken || isOutsExceeded || isInvalidThirdOutRun
}

private fun buildRunnerEventInput(
    selectedEvent: String,
    effectiveEventName: String,
    stealWithError: Boolean,
    targetPlayerId: Long,
    r1Dest: Int?,
    r2Dest: Int?,
    r3Dest: Int?,
    showPitchSection: Boolean,
    accompanyingPitch: String?,
    currentBalls: Int,
    currentStrikes: Int,
    isErrorEvent: Boolean,
    isRundownEvent: Boolean,
    isRundownErrorSafe: Boolean,
    isInterferenceEvent: Boolean,
    isOverrunOutEvent: Boolean,
    errorFielder: Int?,
    secondaryErrorFielder: Int?,
    pickoffErrorTargetFielder: Int?,
    interferenceFielder: Int?,
    outFielders: List<Int>,
    outBaseCoverSuffix: String?,
    hasRunScored: Boolean,
    isEarnedRun: Boolean,
    isPending: Boolean,
    memo: String,
    isForceOut: Boolean,
    usePreviousBatter: Boolean,
    previousBattingOrder: Int?
): RunnerEventInput {
    val resolvedPlaySeq = when {
        effectiveEventName == "けん制悪送球" -> pickoffErrorTargetFielder?.toString()
        isInterferenceEvent -> interferenceFielder?.toString()
        isOverrunOutEvent -> outFielders.firstOrNull()?.let { "-$it" }
        isRundownEvent -> outFielders.takeIf { it.isNotEmpty() }?.let { list ->
            if (list.size == 1) "${list.first()}" else list.dropLast(1).joinToString(".") + "-" + list.last()
        }
        else -> formatPlaySequenceWithBaseCover(outFielders, outBaseCoverSuffix)
    }
    val resolvedEventName = if (selectedEvent == "盗塁" && stealWithError) {
        "盗塁+送球エラー"
    } else {
        selectedEvent
    }
    return RunnerEventInput(
        eventName = resolvedEventName,
        targetPlayerId = targetPlayerId,
        runner1Dest = r1Dest,
        runner2Dest = r2Dest,
        runner3Dest = r3Dest,
        addPitchCount = showPitchSection && accompanyingPitch != null && (
            (accompanyingPitch == "ボール" && currentBalls >= 3) ||
                (accompanyingPitch == "ストライク" && currentStrikes >= 2)
            ),
        accompanyingPitch = if (showPitchSection) accompanyingPitch else null,
        errorFielder = when {
            effectiveEventName == "挟殺エラー" -> outFielders.lastOrNull() ?: errorFielder
            isErrorEvent -> errorFielder
            else -> null
        },
        secondaryErrorFielder = if (isErrorEvent && !isRundownEvent) secondaryErrorFielder else null,
        playSequence = resolvedPlaySeq,
        isEarnedRun = when {
            isErrorEvent || selectedEvent == "捕逸" -> false
            hasRunScored -> isEarnedRun
            else -> true
        },
        isPending = isPending,
        memo = memo.trim(),
        isForceOut = isForceOut,
        isRundownErrorSafe = isRundownEvent && isRundownErrorSafe,
        battingOrderOverride = ScoreInputAssist.resolveRunnerBattingOrder(usePreviousBatter, previousBattingOrder)
    )
}

@Composable
private fun rememberRunnerEventValidation(
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    r1Dest: Int?,
    r2Dest: Int?,
    r3Dest: Int?,
    outs: Int,
    isForceOut: Boolean,
    effectiveEventName: String
): RunnerEventValidation {
    val r1Id = runner1?.id
    val r2Id = runner2?.id
    val r3Id = runner3?.id
    val hasR1 = runner1 != null
    val hasR2 = runner2 != null
    val hasR3 = runner3 != null
    val isDuplicated = remember(r1Dest, r2Dest, r3Dest) {
        val occupied = listOfNotNull(
            r1Dest?.takeIf { it in 1..3 },
            r2Dest?.takeIf { it in 1..3 },
            r3Dest?.takeIf { it in 1..3 }
        )
        occupied.size != occupied.distinct().size
    }
    val isOvertaken = remember(r1Dest, r2Dest, r3Dest, r1Id, r2Id, r3Id) {
        hasRunnerOvertake(
            batterDest = null,
            runner1Dest = r1Dest,
            runner2Dest = r2Dest,
            runner3Dest = r3Dest,
            hasRunner1 = hasR1,
            hasRunner2 = hasR2,
            hasRunner3 = hasR3
        )
    }
    val newOutsCount = remember(r1Dest, r2Dest, r3Dest, r1Id, r2Id, r3Id) {
        countNewOutsInPlay(
            batterDest = null,
            hasRunner1 = hasR1,
            runner1Dest = r1Dest,
            hasRunner2 = hasR2,
            runner2Dest = r2Dest,
            hasRunner3 = hasR3,
            runner3Dest = r3Dest
        )
    }
    val isOutsExceeded = remember(outs, newOutsCount) {
        isOutsExceeded(outs, newOutsCount)
    }
    val isInvalidThirdOutRun = remember(
        outs, r1Dest, r2Dest, r3Dest,
        r1Id, r2Id, r3Id, isForceOut, effectiveEventName
    ) {
        hasInvalidThirdOutRun(
            outsBefore = outs,
            batterDest = null,
            hasRunner1 = hasR1,
            runner1Dest = r1Dest,
            hasRunner2 = hasR2,
            runner2Dest = r2Dest,
            hasRunner3 = hasR3,
            runner3Dest = r3Dest,
            isForceOut = isForceOut || effectiveEventName == "守備妨害",
            detail = effectiveEventName
        )
    }
    return RunnerEventValidation(
        isDuplicated = isDuplicated,
        isOvertaken = isOvertaken,
        newOutsCount = newOutsCount,
        isOutsExceeded = isOutsExceeded,
        isInvalidThirdOutRun = isInvalidThirdOutRun
    )
}

@Composable
private fun RunnerEventSheetHeader(
    sheetTitle: String,
    refined: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "イベント選択へ戻る"
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.xs))
            } else if (refined) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.DirectionsRun,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = sheetTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TermHelpIconButton(initialTab = TermHelpTab.RUNNING)
        TextButton(onClick = onDismiss) { Text("閉じる") }
    }
}

@Composable
private fun RunnerEventBattingOrderSelector(
    previousBattingOrder: Int,
    currentBattingOrder: Int,
    usePreviousBatter: Boolean,
    onUsePreviousBatterChanged: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "スコアシートの記録先（どの打席に紐づけるか）",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "直前の打席の続きで起きた走塁なら「直前の打席」、次の打者の打席中なら「現在の打者」を選んでください",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            FilterChip(
                selected = usePreviousBatter,
                onClick = { onUsePreviousBatterChanged(true) },
                label = { Text("直前の打席（${previousBattingOrder}番）") }
            )
            FilterChip(
                selected = !usePreviousBatter,
                onClick = { onUsePreviousBatterChanged(false) },
                label = { Text("現在の打者（${currentBattingOrder}番）") }
            )
        }
    }
}

@Composable
private fun RunnerEventDetailStep(
    availableRunners: List<Pair<Int, Player>>,
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    context: RunnerEventContext,
    selectedBase: Int,
    selectedEvent: String,
    effectiveEventName: String,
    stealWithError: Boolean,
    isErrorEvent: Boolean,
    isOutEvent: Boolean,
    isRundownEvent: Boolean,
    isOverrunOutEvent: Boolean,
    isInterferenceEvent: Boolean,
    isRundownErrorSafe: Boolean,
    showPitchSection: Boolean,
    hasAnyOutSelected: Boolean,
    hasRunScored: Boolean,
    currentBalls: Int,
    currentStrikes: Int,
    outs: Int,
    maxFielders: Int,
    r1Dest: Int?,
    r2Dest: Int?,
    r3Dest: Int?,
    validation: RunnerEventValidation,
    accompanyingPitch: String?,
    errorFielder: Int?,
    secondaryErrorFielder: Int?,
    showSecondaryErrorPicker: Boolean,
    pickoffErrorTargetFielder: Int?,
    interferenceFielder: Int?,
    outFielders: MutableList<Int>,
    outBaseCoverSuffix: String?,
    isForceOut: Boolean,
    isEarnedRun: Boolean,
    isPending: Boolean,
    memo: String,
    showAdvancedOptions: Boolean,
    onSelectBase: (Int) -> Unit,
    onRequestPinchRunner: () -> Unit,
    onToggleStealWithError: () -> Unit,
    onR1DestSelected: (Int) -> Unit,
    onR2DestSelected: (Int) -> Unit,
    onR3DestSelected: (Int) -> Unit,
    onAccompanyingPitchChanged: (String?) -> Unit,
    onErrorFielderChanged: (Int?) -> Unit,
    onSecondaryErrorFielderChanged: (Int?) -> Unit,
    onToggleSecondaryErrorPicker: () -> Unit,
    onPickoffTargetChanged: (Int?) -> Unit,
    onInterferenceFielderSelected: (Int?) -> Unit,
    onForceOutChanged: (Boolean) -> Unit,
    onRundownErrorSafeChanged: (Boolean) -> Unit,
    onOutBaseCoverSuffixChanged: (String?) -> Unit,
    onToggleAdvancedOptions: () -> Unit,
    onToggleEarnedRun: () -> Unit,
    onTogglePending: () -> Unit,
    onMemoChanged: (String) -> Unit
) {
    if (availableRunners.size > 1 || context == RunnerEventContext.GENERAL) {
        RunnerTargetSelectorRow(
            availableRunners = availableRunners,
            selectedBase = selectedBase,
            context = context,
            onSelectBase = onSelectBase,
            onRequestPinchRunner = onRequestPinchRunner
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
    }

    if (selectedEvent == "盗塁") {
        FilterChip(
            selected = stealWithError,
            onClick = onToggleStealWithError,
            label = {
                Text(
                    text = if (stealWithError) "送球エラーあり (S+E) を記録中" else "送球エラーあり (S+E) を追加",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
    }

    if (selectedEvent == "暴投" || selectedEvent == "捕逸") {
        Text(
            text = if (selectedEvent == "暴投") {
                "目安: 投手の投球が大きく逸れた場合（WP）"
            } else {
                "目安: 捕手が普通に捕れる球を逸らした場合（PB）"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = AppSpacing.xs)
        )
    }

    if (selectedEvent in listOf("重盗", "盗塁", "盗塁死") && availableRunners.size >= 2) {
        Text(
            text = "※ 重盗で1人アウト・1人生還などの複合プレイも、下の各走者行で個別に「アウト」「生還」を選べます",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = AppSpacing.xs)
        )
    }

    RunnerEventDestinationSection(
        runner1 = runner1,
        runner2 = runner2,
        runner3 = runner3,
        r1Dest = r1Dest,
        r2Dest = r2Dest,
        r3Dest = r3Dest,
        outs = outs,
        newOutsCount = validation.newOutsCount,
        isDuplicated = validation.isDuplicated,
        isOvertaken = validation.isOvertaken,
        isOutsExceeded = validation.isOutsExceeded,
        isInvalidThirdOutRun = validation.isInvalidThirdOutRun,
        onR1DestSelected = onR1DestSelected,
        onR2DestSelected = onR2DestSelected,
        onR3DestSelected = onR3DestSelected
    )

    if (showPitchSection) {
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        RunnerEventAccompanyingPitchSection(
            selectedEvent = selectedEvent,
            currentBalls = currentBalls,
            currentStrikes = currentStrikes,
            accompanyingPitch = accompanyingPitch,
            onAccompanyingPitchChanged = onAccompanyingPitchChanged
        )
    }

    if (isErrorEvent && !isRundownEvent) {
        RunnerEventErrorFielderSection(
            effectiveEventName = effectiveEventName,
            maxFielders = maxFielders,
            errorFielder = errorFielder,
            secondaryErrorFielder = secondaryErrorFielder,
            showSecondaryErrorPicker = showSecondaryErrorPicker,
            pickoffErrorTargetFielder = pickoffErrorTargetFielder,
            onErrorFielderChanged = onErrorFielderChanged,
            onSecondaryErrorFielderChanged = onSecondaryErrorFielderChanged,
            onToggleSecondaryErrorPicker = onToggleSecondaryErrorPicker,
            onPickoffTargetChanged = onPickoffTargetChanged
        )
    }

    if (isInterferenceEvent) {
        RunnerEventInterferenceFielderSection(
            selectedEvent = selectedEvent,
            maxFielders = maxFielders,
            interferenceFielder = interferenceFielder,
            onFielderSelected = onInterferenceFielderSelected
        )
    }

    if ((isOutEvent || hasAnyOutSelected || isRundownEvent) && !isInterferenceEvent) {
        RunnerEventOutChainSection(
            selectedEvent = selectedEvent,
            maxFielders = maxFielders,
            outFielders = outFielders,
            outBaseCoverSuffix = outBaseCoverSuffix,
            isForceOut = isForceOut,
            isRundownErrorSafe = isRundownErrorSafe,
            onForceOutChanged = onForceOutChanged,
            onRundownErrorSafeChanged = onRundownErrorSafeChanged,
            onUndo = { outFielders.removeLastOrNull() },
            onClear = {
                outFielders.clear()
                onOutBaseCoverSuffixChanged(null)
            },
            onSelectRoute = { route ->
                outFielders.clear()
                outFielders.addAll(route)
            },
            onAppendFielder = { num ->
                if (isOverrunOutEvent) {
                    outFielders.clear()
                    outFielders.add(num)
                } else if (outFielders.lastOrNull() != num) {
                    outFielders.add(num)
                }
            },
            onBaseCoverSuffixChanged = onOutBaseCoverSuffixChanged
        )
    }

    Spacer(modifier = Modifier.height(AppSpacing.sm))

    val advSummary = buildList {
        accompanyingPitch?.let { add("付随:$it") }
        if (hasRunScored && !isErrorEvent && selectedEvent != "捕逸" && !isEarnedRun) add("非自責点")
        if (isPending) add("保留")
        if (memo.isNotBlank()) add("メモあり")
    }.joinToString(" / ")

    CollapsibleOptionCard(
        title = "詳細オプション（付随投球・送球・メモ）",
        summary = advSummary,
        expanded = showAdvancedOptions,
        onToggle = onToggleAdvancedOptions
    ) {
        if (showPitchSection) {
            RunnerEventAccompanyingPitchSection(
                selectedEvent = selectedEvent,
                currentBalls = currentBalls,
                currentStrikes = currentStrikes,
                accompanyingPitch = accompanyingPitch,
                onAccompanyingPitchChanged = onAccompanyingPitchChanged
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
        }
        if (hasRunScored && !isErrorEvent && selectedEvent != "捕逸") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilterChip(
                    selected = !isEarnedRun,
                    onClick = onToggleEarnedRun,
                    label = { Text("非自責点として記録（○）", style = MaterialTheme.typography.labelMedium) }
                )
                if (!isEarnedRun) {
                    Text(
                        text = "非自責点",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        RunnerEventPendingMemoSection(
            isPending = isPending,
            memo = memo,
            onTogglePending = onTogglePending,
            onMemoChanged = onMemoChanged
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunnerEventBottomSheet(
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    initialSelectedBase: Int? = null,
    context: RunnerEventContext = RunnerEventContext.GENERAL,
    initialEventName: String? = null,
    currentBalls: Int = 0,
    currentStrikes: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (RunnerEventInput) -> Unit,
    onRequestPinchRunner: (Int) -> Unit,
    outs: Int = 0,
    onConfirmAndContinue: ((RunnerEventInput) -> Unit)? = null,
    previousBattingOrder: Int? = null,
    currentBattingOrder: Int = 0,
    maxFielders: Int = 9
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val r1Id = runner1?.id
    val r2Id = runner2?.id
    val r3Id = runner3?.id

    val availableRunners = remember(runner1, runner2, runner3) {
        buildList {
            if (runner1 != null) add(1 to runner1)
            if (runner2 != null) add(2 to runner2)
            if (runner3 != null) add(3 to runner3)
        }
    }
    if (availableRunners.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val eventSections = remember(context, availableRunners.size) {
        buildRunnerEventSections(context, availableRunners.size)
    }

    var selectedBase by remember(r1Id, r2Id, r3Id, initialSelectedBase) {
        mutableIntStateOf(
            initialSelectedBase?.takeIf { b -> availableRunners.any { it.first == b } }
                ?: availableRunners.firstOrNull()?.first ?: 1
        )
    }
    var selectedEvent by remember(r1Id, r2Id, r3Id, context, initialEventName) {
        mutableStateOf(
            defaultRunnerEventForContext(
                context = context,
                preferredEvent = initialEventName,
                runnerCount = availableRunners.size
            )
        )
    }
    var stealWithError by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf(false) }
    var isStealErrorManuallySelected by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf(false) }
    var manuallyEditedDestBases by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf<Set<Int>>(emptySet()) }
    var accompanyingPitch by remember(r1Id, r2Id, r3Id, context) {
        mutableStateOf(defaultAccompanyingPitchForRunnerEvent(selectedEvent, context, currentBalls))
    }
    var errorFielder by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf<Int?>(null) }
    var secondaryErrorFielder by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf<Int?>(null) }
    var showSecondaryErrorPicker by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf(false) }
    var pickoffErrorTargetFielder by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf<Int?>(null) }
    var interferenceFielder by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf<Int?>(null) }
    val outFielders = remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateListOf<Int>() }
    var outBaseCoverSuffix by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf<String?>(null) }
    var isForceOut by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf(false) }
    var isRundownErrorSafe by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf(false) }
    var isEarnedRun by remember(r1Id, r2Id, r3Id, context, initialEventName) { mutableStateOf(true) }
    var usePreviousBatter by remember(previousBattingOrder, context) {
        mutableStateOf(shouldDefaultUsePreviousBatter(context, previousBattingOrder))
    }
    var isPending by remember(r1Id, r2Id, r3Id, context) { mutableStateOf(false) }
    var memo by remember(r1Id, r2Id, r3Id, context) { mutableStateOf("") }
    var currentStep by remember(r1Id, r2Id, r3Id, context) { mutableStateOf(RunnerInputStep.EVENT) }
    var showAdvancedOptions by remember(r1Id, r2Id, r3Id, context) { mutableStateOf(false) }

    var r1Dest by remember(r1Id, r2Id, r3Id) { mutableStateOf(runner1?.let { 1 }) }
    var r2Dest by remember(r1Id, r2Id, r3Id) { mutableStateOf(runner2?.let { 2 }) }
    var r3Dest by remember(r1Id, r2Id, r3Id) { mutableStateOf(runner3?.let { 3 }) }

    val isRundownEvent = selectedEvent == "挟殺"
    val isOverrunOutEvent = selectedEvent == "オーバーラン死"
    val effectiveEventName = when {
        selectedEvent == "盗塁" && stealWithError -> "盗塁+送球エラー"
        isRundownEvent && isRundownErrorSafe -> "挟殺エラー"
        isRundownEvent -> "挟殺死"
        else -> selectedEvent
    }
    val isErrorEvent = effectiveEventName in listOf("けん制悪送球", "盗塁+送球エラー", "送球エラー進塁", "挟殺エラー")
    val isOutEvent = selectedEvent in listOf("盗塁死", "牽制死", "走塁死", "守備妨害", "オーバーラン死", "離塁アウト") ||
        (isRundownEvent && !isRundownErrorSafe)
    val isInterferenceEvent = selectedEvent in listOf("走塁妨害", "守備妨害")
    val showPitchSection = context == RunnerEventContext.GENERAL &&
        selectedEvent in listOf("盗塁", "ディレードスチール", "重盗", "盗塁死", "暴投", "捕逸")

    LaunchedEffect(selectedEvent, context, currentBalls) {
        accompanyingPitch = defaultAccompanyingPitchForRunnerEvent(selectedEvent, context, currentBalls)
    }

    LaunchedEffect(selectedEvent, isRundownErrorSafe, r1Id, r2Id, r3Id) {
        manuallyEditedDestBases = emptySet()
        if (selectedEvent != "盗塁") {
            stealWithError = false
            isStealErrorManuallySelected = false
        }
        if (!isRundownEvent) isRundownErrorSafe = false
        if (selectedEvent != "走塁死") isForceOut = false
        if (!isInterferenceEvent) interferenceFielder = null
        isEarnedRun = !isErrorEvent && selectedEvent != "捕逸"
        errorFielder = when (effectiveEventName) {
            "けん制悪送球" -> 1
            "送球エラー進塁", "挟殺エラー" -> errorFielder
            "盗塁+送球エラー" -> errorFielder ?: 2
            else -> null
        }
        if (!isErrorEvent) {
            secondaryErrorFielder = null
            showSecondaryErrorPicker = false
        }
        if (!isOutEvent && !isRundownEvent) {
            outFielders.clear()
            outBaseCoverSuffix = null
        } else if (isOverrunOutEvent && outFielders.size > 1) {
            val first = outFielders.first()
            outFielders.clear()
            outFielders.add(first)
        }
        val isAllAdvance = selectedEvent in listOf("重盗", "暴投", "捕逸", "ボーク", "ボールデッド", "けん制悪送球", "送球エラー進塁")
        r1Dest = defaultRunnerDest(1, runner1 != null, selectedBase, isOutEvent, isRundownEvent, isRundownErrorSafe, isAllAdvance)
        r2Dest = defaultRunnerDest(2, runner2 != null, selectedBase, isOutEvent, isRundownEvent, isRundownErrorSafe, isAllAdvance)
        r3Dest = defaultRunnerDest(3, runner3 != null, selectedBase, isOutEvent, isRundownEvent, isRundownErrorSafe, isAllAdvance)
    }

    LaunchedEffect(selectedBase) {
        pickoffErrorTargetFielder = if (selectedEvent == "けん制悪送球") {
            when (selectedBase) {
                1 -> 3
                2 -> 4
                3 -> 5
                else -> 3
            }
        } else null
        val isAllAdvance = selectedEvent in listOf("重盗", "暴投", "捕逸", "ボーク", "ボールデッド", "けん制悪送球", "送球エラー進塁")
        if (1 !in manuallyEditedDestBases) {
            r1Dest = defaultRunnerDest(1, runner1 != null, selectedBase, isOutEvent, isRundownEvent, isRundownErrorSafe, isAllAdvance)
        }
        if (2 !in manuallyEditedDestBases) {
            r2Dest = defaultRunnerDest(2, runner2 != null, selectedBase, isOutEvent, isRundownEvent, isRundownErrorSafe, isAllAdvance)
        }
        if (3 !in manuallyEditedDestBases) {
            r3Dest = defaultRunnerDest(3, runner3 != null, selectedBase, isOutEvent, isRundownEvent, isRundownErrorSafe, isAllAdvance)
        }
    }

    val targetRunnerDest = when (selectedBase) {
        1 -> r1Dest
        2 -> r2Dest
        3 -> r3Dest
        else -> null
    }
    LaunchedEffect(selectedEvent, selectedBase, targetRunnerDest) {
        if (selectedEvent == "盗塁" && targetRunnerDest != null && targetRunnerDest > 0) {
            val basesAdvanced = targetRunnerDest - selectedBase
            if (basesAdvanced >= 2) {
                stealWithError = true
                if (errorFielder == null) errorFielder = 2
            } else if (basesAdvanced <= 1 && stealWithError && !isStealErrorManuallySelected) {
                stealWithError = false
                errorFielder = null
            }
        }
    }

    val validation = rememberRunnerEventValidation(
        runner1 = runner1,
        runner2 = runner2,
        runner3 = runner3,
        r1Dest = r1Dest,
        r2Dest = r2Dest,
        r3Dest = r3Dest,
        outs = outs,
        isForceOut = isForceOut,
        effectiveEventName = effectiveEventName
    )
    val hasAnyOutSelected = (runner1 != null && r1Dest == 0) ||
        (runner2 != null && r2Dest == 0) ||
        (runner3 != null && r3Dest == 0)
    val hasRunScored = r1Dest == 4 || r2Dest == 4 || r3Dest == 4
    val sheetTitle = when (context) {
        RunnerEventContext.AFTER_BATTED_PLAY, RunnerEventContext.AFTER_WALK_OR_DTS -> "追加の走塁・送球ミス入力"
        RunnerEventContext.PICKOFF -> "牽制の結果を記録"
        RunnerEventContext.GENERAL -> "走塁・盗塁・送球ミス"
    }
    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = if (refined) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else BottomSheetDefaults.ExpandedShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            RunnerEventSheetHeader(
                sheetTitle = sheetTitle,
                refined = refined,
                showBackButton = availableRunners.isNotEmpty() && currentStep == RunnerInputStep.DETAIL,
                onBack = { currentStep = RunnerInputStep.EVENT },
                onDismiss = onDismiss
            )

            RunnerStepBreadcrumbBar(
                currentStep = currentStep,
                effectiveEventName = effectiveEventName,
                onStepSelected = { currentStep = it }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
            ) {
                when (currentStep) {
                    RunnerInputStep.EVENT -> {
                        RunnerTargetSelectorRow(
                            availableRunners = availableRunners,
                            selectedBase = selectedBase,
                            context = context,
                            onSelectBase = { selectedBase = it },
                            onRequestPinchRunner = {
                                onDismiss()
                                onRequestPinchRunner(selectedBase)
                            }
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        RunnerEventTypeGridSection(
                            sections = eventSections,
                            selectedEvent = if (context == RunnerEventContext.GENERAL) effectiveEventName else selectedEvent,
                            onSelectEvent = { ev ->
                                when (ev) {
                                    "盗塁+送球エラー" -> {
                                        selectedEvent = "盗塁"
                                        stealWithError = true
                                        isStealErrorManuallySelected = true
                                    }
                                    "挟殺エラー" -> { selectedEvent = "挟殺"; isRundownErrorSafe = true }
                                    "挟殺死", "挟殺" -> { selectedEvent = "挟殺"; isRundownErrorSafe = false }
                                    "盗塁" -> {
                                        selectedEvent = ev
                                        stealWithError = false
                                        isStealErrorManuallySelected = false
                                    }
                                    else -> {
                                        selectedEvent = ev
                                        isStealErrorManuallySelected = false
                                    }
                                }
                                currentStep = RunnerInputStep.DETAIL
                            }
                        )
                    }

                    RunnerInputStep.DETAIL -> {
                        RunnerEventDetailStep(
                            availableRunners = availableRunners,
                            runner1 = runner1,
                            runner2 = runner2,
                            runner3 = runner3,
                            context = context,
                            selectedBase = selectedBase,
                            selectedEvent = selectedEvent,
                            effectiveEventName = effectiveEventName,
                            stealWithError = stealWithError,
                            isErrorEvent = isErrorEvent,
                            isOutEvent = isOutEvent,
                            isRundownEvent = isRundownEvent,
                            isOverrunOutEvent = isOverrunOutEvent,
                            isInterferenceEvent = isInterferenceEvent,
                            isRundownErrorSafe = isRundownErrorSafe,
                            showPitchSection = showPitchSection,
                            hasAnyOutSelected = hasAnyOutSelected,
                            hasRunScored = hasRunScored,
                            currentBalls = currentBalls,
                            currentStrikes = currentStrikes,
                            outs = outs,
                            maxFielders = maxFielders,
                            r1Dest = r1Dest,
                            r2Dest = r2Dest,
                            r3Dest = r3Dest,
                            validation = validation,
                            accompanyingPitch = accompanyingPitch,
                            errorFielder = errorFielder,
                            secondaryErrorFielder = secondaryErrorFielder,
                            showSecondaryErrorPicker = showSecondaryErrorPicker,
                            pickoffErrorTargetFielder = pickoffErrorTargetFielder,
                            interferenceFielder = interferenceFielder,
                            outFielders = outFielders,
                            outBaseCoverSuffix = outBaseCoverSuffix,
                            isForceOut = isForceOut,
                            isEarnedRun = isEarnedRun,
                            isPending = isPending,
                            memo = memo,
                            showAdvancedOptions = showAdvancedOptions,
                            onSelectBase = { selectedBase = it },
                            onRequestPinchRunner = {
                                onDismiss()
                                onRequestPinchRunner(selectedBase)
                            },
                            onToggleStealWithError = {
                                val next = !stealWithError
                                stealWithError = next
                                isStealErrorManuallySelected = true
                                errorFielder = if (next) (errorFielder ?: 2) else null
                            },
                            onR1DestSelected = { r1Dest = it; manuallyEditedDestBases = manuallyEditedDestBases + 1 },
                            onR2DestSelected = { r2Dest = it; manuallyEditedDestBases = manuallyEditedDestBases + 2 },
                            onR3DestSelected = { r3Dest = it; manuallyEditedDestBases = manuallyEditedDestBases + 3 },
                            onAccompanyingPitchChanged = { accompanyingPitch = it },
                            onErrorFielderChanged = {
                                errorFielder = it
                                if (it == null) {
                                    secondaryErrorFielder = null
                                    showSecondaryErrorPicker = false
                                }
                            },
                            onSecondaryErrorFielderChanged = { secondaryErrorFielder = it },
                            onToggleSecondaryErrorPicker = {
                                if (showSecondaryErrorPicker) {
                                    showSecondaryErrorPicker = false
                                    secondaryErrorFielder = null
                                } else {
                                    showSecondaryErrorPicker = true
                                }
                            },
                            onPickoffTargetChanged = { pickoffErrorTargetFielder = it },
                            onInterferenceFielderSelected = { interferenceFielder = it },
                            onForceOutChanged = { isForceOut = it },
                            onRundownErrorSafeChanged = { isRundownErrorSafe = it },
                            onOutBaseCoverSuffixChanged = { outBaseCoverSuffix = it },
                            onToggleAdvancedOptions = { showAdvancedOptions = !showAdvancedOptions },
                            onToggleEarnedRun = { isEarnedRun = !isEarnedRun },
                            onTogglePending = { isPending = !isPending },
                            onMemoChanged = { memo = it }
                        )
                    }
                }
            }

            val targetPlayer = availableRunners.find { it.first == selectedBase }?.second
                ?: availableRunners.firstOrNull()?.second
                ?: return@ModalBottomSheet

            val createInput = {
                buildRunnerEventInput(
                    selectedEvent = selectedEvent,
                    effectiveEventName = effectiveEventName,
                    stealWithError = stealWithError,
                    targetPlayerId = targetPlayer.id,
                    r1Dest = r1Dest,
                    r2Dest = r2Dest,
                    r3Dest = r3Dest,
                    showPitchSection = showPitchSection,
                    accompanyingPitch = accompanyingPitch,
                    currentBalls = currentBalls,
                    currentStrikes = currentStrikes,
                    isErrorEvent = isErrorEvent,
                    isRundownEvent = isRundownEvent,
                    isRundownErrorSafe = isRundownErrorSafe,
                    isInterferenceEvent = isInterferenceEvent,
                    isOverrunOutEvent = isOverrunOutEvent,
                    errorFielder = errorFielder,
                    secondaryErrorFielder = secondaryErrorFielder,
                    pickoffErrorTargetFielder = pickoffErrorTargetFielder,
                    interferenceFielder = interferenceFielder,
                    outFielders = outFielders,
                    outBaseCoverSuffix = outBaseCoverSuffix,
                    hasRunScored = hasRunScored,
                    isEarnedRun = isEarnedRun,
                    isPending = isPending,
                    memo = memo,
                    isForceOut = isForceOut,
                    usePreviousBatter = usePreviousBatter,
                    previousBattingOrder = previousBattingOrder
                )
            }

            val canContinueStep = onConfirmAndContinue != null && shouldAllowFollowUpRunnerEvent(
                outsBefore = outs,
                batterDest = null,
                hasRunner1 = runner1 != null,
                runner1Dest = r1Dest,
                hasRunner2 = runner2 != null,
                runner2Dest = r2Dest,
                hasRunner3 = runner3 != null,
                runner3Dest = r3Dest
            )

            if (previousBattingOrder != null && previousBattingOrder != currentBattingOrder) {
                RunnerEventBattingOrderSelector(
                    previousBattingOrder = previousBattingOrder,
                    currentBattingOrder = currentBattingOrder,
                    usePreviousBatter = usePreviousBatter,
                    onUsePreviousBatterChanged = { usePreviousBatter = it }
                )
            }
            PendingQuickToggle(isPending = isPending, onToggle = { isPending = !isPending })

            RunnerEventSheetFooter(
                currentStep = currentStep,
                effectiveEventName = effectiveEventName,
                accompanyingPitch = if (showPitchSection) accompanyingPitch else null,
                isRunnerStateInvalid = validation.isInvalid,
                canContinueStep = canContinueStep,
                onNextStep = { currentStep = RunnerInputStep.DETAIL },
                onConfirm = { onConfirm(createInput()) },
                onConfirmAndContinue = { onConfirmAndContinue?.invoke(createInput()) }
            )
        }
    }
}

@Composable
private fun RunnerStepBreadcrumbBar(
    currentStep: RunnerInputStep,
    effectiveEventName: String,
    onStepSelected: (RunnerInputStep) -> Unit
) {
    val steps = listOf(
        Triple(RunnerInputStep.EVENT, "イベント", effectiveEventName),
        Triple(RunnerInputStep.DETAIL, "走者・詳細", "移動先")
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEachIndexed { index, (step, title, value) ->
                val selected = currentStep == step
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onStepSelected(step) }
                        .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(20.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (index < steps.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.width(AppSpacing.md),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun RunnerTargetSelectorRow(
    availableRunners: List<Pair<Int, Player>>,
    selectedBase: Int,
    context: RunnerEventContext,
    onSelectBase: (Int) -> Unit,
    onRequestPinchRunner: () -> Unit
) {
    Text("対象走者", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        availableRunners.forEach { (base, player) ->
            FilterChip(
                selected = selectedBase == base,
                onClick = { onSelectBase(base) },
                label = { Text("${base}塁: ${player.name}") }
            )
        }
        if (context == RunnerEventContext.GENERAL) {
            OutlinedButton(
                onClick = onRequestPinchRunner,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("代走起用", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun RunnerEventTypeGridSection(
    sections: List<PlayButtonSection>,
    selectedEvent: String,
    onSelectEvent: (String) -> Unit
) {
    val refined = com.example.baseballscoresheet.theme.LocalRefinedUi.current
    Text(
        text = "イベントを選択（タップで走者確認へ進みます）",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(modifier = Modifier.height(AppSpacing.xs))
    sections.forEachIndexed { index, section ->
        if (index > 0) Spacer(modifier = Modifier.height(AppSpacing.sm))
        val isOutSection = section.title == SECTION_OUT
        val displayTitle = if (refined) {
            when (section.title) {
                SECTION_ADVANCE -> "→ 進塁・盗塁"
                SECTION_OUT -> "× 走者アウト"
                else -> section.title
            }
        } else {
            section.title
        }
        displayTitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (refined) FontWeight.SemiBold else FontWeight.Normal,
                color = if (refined && isOutSection) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
        }
        if (refined && isOutSection) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Box(modifier = Modifier.weight(1f)) {
                    EventOptionGrid(
                        items = section.buttons,
                        selectedEvent = selectedEvent,
                        onSelectEvent = onSelectEvent
                    )
                }
            }
        } else {
            EventOptionGrid(
                items = section.buttons,
                selectedEvent = selectedEvent,
                onSelectEvent = onSelectEvent
            )
        }
    }
}

@Composable
private fun EventOptionGrid(
    items: List<PlayButton>,
    selectedEvent: String,
    onSelectEvent: (String) -> Unit
) {
    val columns = 3
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        items.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                rowItems.forEach { btn ->
                    val ev = btn.value
                    val selected = selectedEvent == ev
                    Surface(
                        onClick = { onSelectEvent(ev) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = btn.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RunnerEventErrorFielderSection(
    effectiveEventName: String,
    errorFielder: Int?,
    secondaryErrorFielder: Int?,
    showSecondaryErrorPicker: Boolean,
    pickoffErrorTargetFielder: Int?,
    onErrorFielderChanged: (Int?) -> Unit,
    onSecondaryErrorFielderChanged: (Int?) -> Unit,
    onToggleSecondaryErrorPicker: () -> Unit,
    onPickoffTargetChanged: (Int?) -> Unit,
    maxFielders: Int = 9
) {
    Spacer(modifier = Modifier.height(8.dp))
    val errorSummary = buildString {
        append(errorFielder?.let { "E$it" } ?: "未選択")
        if (errorFielder != null && secondaryErrorFielder != null) {
            append(" → E$secondaryErrorFielder")
        }
    }
    Text(
        text = "送球・捕球エラーした野手: $errorSummary",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        fielderChipOptions(maxFielders = maxFielders).forEach { (num, label) ->
            FilterChip(
                selected = errorFielder == num,
                onClick = { onErrorFielderChanged(if (errorFielder == num) null else num) },
                label = { Text(label, fontSize = 10.sp) },
                modifier = Modifier.height(28.dp)
            )
        }
    }
    if (errorFielder != null && effectiveEventName in listOf("盗塁+送球エラー", "送球エラー進塁", "けん制悪送球")) {
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = onToggleSecondaryErrorPicker,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.height(28.dp)
        ) {
            Text(
                text = when {
                    secondaryErrorFielder != null -> "2つ目のエラー: E$secondaryErrorFielder（タップで解除/変更）"
                    showSecondaryErrorPicker -> "2つ目のエラーを閉じる"
                    else -> "+ 2つ目のエラーを追加（中継・外野の連続悪送球など）"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (secondaryErrorFielder != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        if (showSecondaryErrorPicker || secondaryErrorFielder != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                fielderChipOptions(maxFielders = maxFielders).chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowItems.forEach { (num, label) ->
                            val selected = secondaryErrorFielder == num
                            FilterChip(
                                selected = selected,
                                onClick = { onSecondaryErrorFielderChanged(if (selected) null else num) },
                                label = { Text("$label (E$num)", fontSize = 10.sp, maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    if (effectiveEventName == "けん制悪送球") {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "牽制送球先（任意）: " + (pickoffErrorTargetFielder?.let { "→ $it" } ?: "未選択"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(3 to "一塁(3)", 4 to "二塁(4)", 6 to "遊(6)", 5 to "三塁(5)").forEach { (num, label) ->
                FilterChip(
                    selected = pickoffErrorTargetFielder == num,
                    onClick = { onPickoffTargetChanged(if (pickoffErrorTargetFielder == num) null else num) },
                    label = { Text(label, fontSize = 10.sp) },
                    modifier = Modifier.height(28.dp)
                )
            }
        }
    }
}

