package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.TermHelpIconButton
import com.example.baseballscoresheet.ui.components.TermHelpTab
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.ScoreInputMode
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.detail.ScorebookConfig

/**
 * ステップ式・全幅ボトムシートによる打撃結果＆送球つなぎ入力
 * - 思考順「1.結果種別 → 2.打球方向/送球つなぎ(自動補完付) → 3.走者進塁確認」で2〜3タップ完結
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayResultBottomSheet(
    initialCategory: PlayCategory,
    initialDetail: String? = null,
    startOnRunnerStep: Boolean = false,
    startOnFieldStep: Boolean = false,
    scoreInputMode: ScoreInputMode = ScoreInputMode.STANDARD,
    outs: Int,
    batterName: String,
    runner1: Player?,
    runner2: Player?,
    runner3: Player?,
    onDismiss: () -> Unit,
    onConfirm: (PlayResultInput) -> Unit,
    onConfirmAndContinueRunner: ((PlayResultInput) -> Unit)? = null,
    maxFielders: Int = 9
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var category by remember { mutableStateOf(initialCategory) }
    var detail by remember {
        mutableStateOf(
            initialDetail ?: when (initialCategory) {
                PlayCategory.HIT -> "単打"
                PlayCategory.OUT -> "ゴロ"
                PlayCategory.WALK_OTHER -> "四球"
            }
        )
    }

    // 初期値は空（旧バグ：5番が勝手に入る問題を撤廃）
    val selectedFielders = remember { mutableStateListOf<Int>() }
    val runnerOutFielders = remember { mutableStateListOf<Int>() }
    var showRunnerOutFieldPicker by remember { mutableStateOf(false) }
    var isRunnerOutManualOverride by remember { mutableStateOf(false) }
    var autoAppendedFirstBase by remember { mutableStateOf(false) }
    var errorBattedBallType by remember { mutableStateOf("ゴロ") } // エラー時の打球/送球種別 ("ゴロ", "フライ", "ライナー", "送球", "捕球")
    var hitBattedBallType by remember { mutableStateOf<String?>(null) } // 安打時の打球種別 ("ゴロ", "フライ", "ライナー")
    var hitExtraErrorFielder by remember { mutableStateOf<Int?>(null) } // 安打＋追加エラーの失策野手 (1..9)
    var showHitExtraErrorPicker by remember { mutableStateOf(false) }
    var hitLocation by remember { mutableStateOf<String?>(null) }
    var isBuntHit by remember { mutableStateOf(false) }
    var deflectedBoundaryIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var isForceOut by remember { mutableStateOf(false) }
    var isForceOutManuallyOverridden by remember { mutableStateOf(false) }

    val hasRunners = runner1 != null || runner2 != null || runner3 != null
    val hasRunner1 = runner1 != null
    val hasRunner2 = runner2 != null
    val hasRunner3 = runner3 != null
    LaunchedEffect(category, outs, hasRunners, hasRunner1, hasRunner2, hasRunner3) {
        if (!ScoreStatsUtils.isPlayDetailEnabled(detail, outs, hasRunners, hasRunner1, hasRunner2, hasRunner3)) {
            detail = when (category) {
                PlayCategory.HIT -> "単打"
                PlayCategory.OUT -> "ゴロ"
                PlayCategory.WALK_OTHER -> "四球"
            }
        }
    }

    // 走者目的地（0=アウト, 1=1塁, 2=2塁, 3=3塁, 4=生還）
    var batterDest by remember { mutableIntStateOf(1) }
    var runner1Dest by remember { mutableStateOf<Int?>(null) }
    var runner2Dest by remember { mutableStateOf<Int?>(null) }
    var runner3Dest by remember { mutableStateOf<Int?>(null) }
    var manualRbi by remember { mutableIntStateOf(0) }
    var countAsPitch by remember { mutableStateOf(true) }
    var isEarnedRun by remember { mutableStateOf(true) }
    var baseCoverSuffix by remember { mutableStateOf<String?>(null) }
    var isPending by remember { mutableStateOf(false) }
    var memo by remember { mutableStateOf("") }
    var scoredByErrorBases by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var currentStep by remember {
        val initialNeedsField = detail !in listOf(
            "四球", "死球", "敬遠", "申告敬遠", "空振り三振", "見逃し三振", "スリーバント失敗", "反則打球"
        )
        mutableStateOf(
            when {
                startOnRunnerStep -> PlayInputStep.RUNNERS
                startOnFieldStep && initialNeedsField -> PlayInputStep.FIELD
                else -> PlayInputStep.RESULT
            }
        )
    }
    var showFieldOptionsExpanded by remember(scoreInputMode) { mutableStateOf(scoreInputMode == ScoreInputMode.DETAIL) }
    var showRunnerDetailsExpanded by remember { mutableStateOf(false) }
    var isRbiManuallyEdited by remember { mutableStateOf(false) }

    // 種別切り替え時の初期進塁＆打点の自動計算
    LaunchedEffect(detail, outs, runner1?.id, runner2?.id, runner3?.id) {
        isRbiManuallyEdited = false
        selectedFielders.clear()
        if (detail == "打撃妨害") {
            selectedFielders.add(2)
        }
        runnerOutFielders.clear()
        showRunnerOutFieldPicker = false
        isRunnerOutManualOverride = false
        autoAppendedFirstBase = false
        hitBattedBallType = null
        hitExtraErrorFielder = null
        showHitExtraErrorPicker = false
        hitLocation = null
        isBuntHit = false
        baseCoverSuffix = null
        deflectedBoundaryIndices = emptySet()
        scoredByErrorBases = emptySet()
        isEarnedRun = detail != "エラー"

        val hasR1 = runner1 != null
        val hasR2 = runner2 != null
        val hasR3 = runner3 != null

        when (detail) {
            "単打" -> {
                batterDest = 1
                runner1Dest = if (hasR1) 2 else null
                runner2Dest = if (hasR2) 3 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "二塁打", "エンタイトル二塁打" -> {
                batterDest = 2
                runner1Dest = if (hasR1) 3 else null
                runner2Dest = if (hasR2) 4 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "三塁打" -> {
                batterDest = 3
                runner1Dest = if (hasR1) 4 else null
                runner2Dest = if (hasR2) 4 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "本塁打", "ランニング本塁打" -> {
                batterDest = 4
                runner1Dest = if (hasR1) 4 else null
                runner2Dest = if (hasR2) 4 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "四球", "死球", "敬遠", "申告敬遠", "打撃妨害", "走塁妨害", "振り逃げ(セーフ)" -> {
                batterDest = 1
                // フォース進塁のみ
                runner1Dest = if (hasR1) 2 else null
                runner2Dest = if (hasR2) (if (hasR1) 3 else 2) else null
                runner3Dest = if (hasR3) (if (hasR1 && hasR2) 4 else 3) else null
            }
            "エラー" -> {
                batterDest = 1
                runner1Dest = if (hasR1) 2 else null
                runner2Dest = if (hasR2) 3 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "野選" -> {
                // 野選はオールセーフを標準とし、アウトになった走者がいれば1タップで0へ変更可能
                batterDest = 1
                runner1Dest = if (hasR1) 2 else null
                runner2Dest = if (hasR2) (if (hasR1) 3 else 2) else null
                runner3Dest = if (hasR3) (if (hasR1 && hasR2) 4 else 3) else null
            }
            "犠打" -> {
                batterDest = 0
                runner1Dest = if (hasR1) 2 else null
                runner2Dest = if (hasR2) 3 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "犠飛" -> {
                batterDest = 0
                runner1Dest = if (hasR1) 1 else null
                runner2Dest = if (hasR2) 2 else null
                runner3Dest = if (hasR3) 4 else null
            }
            "併殺打" -> {
                batterDest = 0
                runner1Dest = if (hasR1) 0 else null
                runner2Dest = if (hasR2) (if (hasR1) 3 else 0) else null
                // 1アウト以上の併殺打は3アウトチェンジ（第3アウトがフォース/打者アウトのため無得点）
                runner3Dest = if (hasR3) (if (outs == 0) 4 else 3) else null
            }
            "三重殺" -> {
                batterDest = 0
                var remainingOutsToAssign = 2
                runner1Dest = if (hasR1) {
                    if (remainingOutsToAssign > 0) { remainingOutsToAssign--; 0 } else 1
                } else null
                runner2Dest = if (hasR2) {
                    if (remainingOutsToAssign > 0) { remainingOutsToAssign--; 0 } else 2
                } else null
                runner3Dest = if (hasR3) {
                    if (remainingOutsToAssign > 0) { remainingOutsToAssign--; 0 } else 3
                } else null
            }
            "ゴロ", "フライ", "ライナー", "インフィールドフライ", "空振り三振", "見逃し三振", "振り逃げ(アウト)" -> {
                batterDest = 0
                runner1Dest = if (hasR1) 1 else null
                runner2Dest = if (hasR2) 2 else null
                runner3Dest = if (hasR3) 3 else null
            }
            else -> {
                batterDest = 0
                runner1Dest = if (hasR1) 1 else null
                runner2Dest = if (hasR2) 2 else null
                runner3Dest = if (hasR3) 3 else null
            }
        }
        countAsPitch = detail != "申告敬遠"
    }

    // 得点変化に応じた打点のリアルタイム再計算（手動修正済みなら上書きしない）
    val expectedRuns = remember(batterDest, runner1Dest, runner2Dest, runner3Dest) {
        listOfNotNull(
            if (batterDest == 4) 1 else null,
            if (runner1Dest == 4) 1 else null,
            if (runner2Dest == 4) 1 else null,
            if (runner3Dest == 4) 1 else null
        ).size
    }
    val newOutsCount = remember(batterDest, runner1Dest, runner2Dest, runner3Dest, runner1?.id, runner2?.id, runner3?.id) {
        countNewOutsInPlay(
            batterDest = batterDest,
            hasRunner1 = runner1 != null,
            runner1Dest = runner1Dest,
            hasRunner2 = runner2 != null,
            runner2Dest = runner2Dest,
            hasRunner3 = runner3 != null,
            runner3Dest = runner3Dest
        )
    }
    val isOutsExceeded = remember(outs, newOutsCount) {
        isOutsExceeded(outs, newOutsCount)
    }
    val isInvalidThirdOutRun = remember(
        outs, batterDest, runner1Dest, runner2Dest, runner3Dest,
        runner1?.id, runner2?.id, runner3?.id, isForceOut, detail
    ) {
        hasInvalidThirdOutRun(
            outsBefore = outs,
            batterDest = batterDest,
            hasRunner1 = runner1 != null,
            runner1Dest = runner1Dest,
            hasRunner2 = runner2 != null,
            runner2Dest = runner2Dest,
            hasRunner3 = runner3 != null,
            runner3Dest = runner3Dest,
            isForceOut = isForceOut,
            detail = detail
        )
    }

    val supportsExtraError = category == PlayCategory.HIT || detail in listOf("野選", "振り逃げ(セーフ)", "犠打")
    val isHitWithExtraError = supportsExtraError && hitExtraErrorFielder != null
    var secondaryErrorFielder by remember { mutableStateOf<Int?>(null) }
    var runnerOutIsInterference by remember { mutableStateOf(false) }
    LaunchedEffect(isHitWithExtraError, batterDest, runner1Dest, runner2Dest, runner3Dest) {
        if (!isHitWithExtraError) {
            if (scoredByErrorBases.isNotEmpty()) scoredByErrorBases = emptySet()
        } else {
            val validScoringBases = buildSet {
                if (batterDest == 4) add(0)
                if (runner1 != null && runner1Dest == 4) add(1)
                if (runner2 != null && runner2Dest == 4) add(2)
                if (runner3 != null && runner3Dest == 4) add(3)
            }
            val pruned = scoredByErrorBases.intersect(validScoringBases)
            if (pruned != scoredByErrorBases) scoredByErrorBases = pruned
        }
    }
    val activeErrorScoredCount = remember(
        isHitWithExtraError, scoredByErrorBases,
        batterDest, runner1?.id, runner1Dest, runner2?.id, runner2Dest, runner3?.id, runner3Dest
    ) {
        if (!isHitWithExtraError) {
            0
        } else {
            listOf(
                0 to (batterDest == 4),
                1 to (runner1 != null && runner1Dest == 4),
                2 to (runner2 != null && runner2Dest == 4),
                3 to (runner3 != null && runner3Dest == 4)
            ).count { (base, scored) -> scored && base in scoredByErrorBases }
        }
    }

    LaunchedEffect(expectedRuns, detail, isInvalidThirdOutRun, activeErrorScoredCount) {
        if (!isRbiManuallyEdited) {
            val isNonRbiDetail = detail == "エラー" ||
                detail in PlayClassification.NON_RBI_DETAILS ||
                detail in PlayClassification.STRIKEOUT_DETAILS
            manualRbi = if (isNonRbiDetail || isInvalidThirdOutRun) {
                0
            } else {
                (expectedRuns - activeErrorScoredCount).coerceAtLeast(0)
            }
        } else {
            manualRbi = manualRbi.coerceIn(0, expectedRuns.coerceAtLeast(0))
        }
    }

    // 単打で2塁以上・二塁打で3塁以上・三塁打で本塁へ進んだ場合、ステップ3で追加エラーカードを強調＆自動展開
    val shouldHighlightExtraError = supportsExtraError && ScoreInputAssist.shouldExpandHitError(detail, batterDest)
    LaunchedEffect(shouldHighlightExtraError) {
        if (shouldHighlightExtraError) {
            showHitExtraErrorPicker = true
        }
    }

    // 併殺打・三重殺・ゴロ・犠打・バント失敗・野選でステップ2に2野手以上の送球経路がある場合、走者アウト送球繋ぎを先頭2野手に自動連動
    val autoLinkedRunnerOutRoute = remember(detail, selectedFielders.toList()) {
        ScoreInputAssist.autoLinkedRunnerOutSequence(detail, selectedFielders.toList())
    }
    LaunchedEffect(autoLinkedRunnerOutRoute, isRunnerOutManualOverride) {
        if (autoLinkedRunnerOutRoute != null && !isRunnerOutManualOverride) {
            if (runnerOutFielders.toList() != autoLinkedRunnerOutRoute) {
                runnerOutFielders.clear()
                runnerOutFielders.addAll(autoLinkedRunnerOutRoute)
            }
            showRunnerOutFieldPicker = false
        }
    }

    // 走者がアウトになったら返球経路入力を展開（自動連動が有効な場合は重複フィールド図を開かない）
    fun onRunnerMarkedOut(dest: Int) {
        if (dest != 0) return
        if (autoLinkedRunnerOutRoute != null && !isRunnerOutManualOverride) {
            if (runnerOutFielders.toList() != autoLinkedRunnerOutRoute) {
                runnerOutFielders.clear()
                runnerOutFielders.addAll(autoLinkedRunnerOutRoute)
            }
            showRunnerOutFieldPicker = false
            return
        }
        showRunnerOutFieldPicker = true
        val preset = ScoreInputAssist.presetRunnerOutSequence(runnerOutFielders.toList(), selectedFielders.toList())
        if (preset != runnerOutFielders.toList()) {
            runnerOutFielders.clear()
            runnerOutFielders.addAll(preset)
        }
    }

    LaunchedEffect(selectedFielders.size) {
        val maxBoundary = (selectedFielders.size - 2).coerceAtLeast(-1)
        if (deflectedBoundaryIndices.any { it > maxBoundary }) {
            deflectedBoundaryIndices = deflectedBoundaryIndices.filter { it <= maxBoundary }.toSet()
        }
    }

    // 種別変更時のみ手動のフォース/タッチ切替をリセット
    LaunchedEffect(detail) {
        isForceOutManuallyOverridden = false
    }

    // ゴロ・バント失敗・野選・併殺打・三重殺でフォース状態の走者がアウトになった場合は F.O を自動提案
    LaunchedEffect(detail, runner1Dest, runner2Dest, runner3Dest, runner1?.id, runner2?.id, runner3?.id) {
        if (isForceOutManuallyOverridden) return@LaunchedEffect
        val isForcePlayDetail = detail in listOf("ゴロ", "バント失敗", "野選", "エラー", "併殺打", "三重殺")
        val hasForceRunnerOut = (runner1 != null && runner1Dest == 0) ||
            (runner1 != null && runner2 != null && runner2Dest == 0) ||
            (runner1 != null && runner2 != null && runner3 != null && runner3Dest == 0)
        isForceOut = isForcePlayDetail && hasForceRunnerOut
    }

    // 塁重複・追い越し・アウト数超過・第3アウト無効得点チェック
    val isDuplicated = remember(batterDest, runner1Dest, runner2Dest, runner3Dest) {
        val occupied = listOfNotNull(
            batterDest.takeIf { it in 1..3 },
            runner1Dest?.takeIf { it in 1..3 },
            runner2Dest?.takeIf { it in 1..3 },
            runner3Dest?.takeIf { it in 1..3 }
        )
        occupied.size != occupied.distinct().size
    }
    val isOvertaken = remember(batterDest, runner1Dest, runner2Dest, runner3Dest, runner1?.id, runner2?.id, runner3?.id) {
        hasRunnerOvertake(
            batterDest = batterDest,
            runner1Dest = runner1Dest,
            runner2Dest = runner2Dest,
            runner3Dest = runner3Dest,
            hasRunner1 = runner1 != null,
            hasRunner2 = runner2 != null,
            hasRunner3 = runner3 != null
        )
    }
    val isRunnerStateInvalid = isDuplicated || isOvertaken || isOutsExceeded || isInvalidThirdOutRun

    val needsFieldPicker = detail !in listOf("四球", "死球", "敬遠", "申告敬遠", "空振り三振", "見逃し三振", "スリーバント失敗", "反則打球")
    val hasAnyRunner = runner1 != null || runner2 != null || runner3 != null
    val needsRunnerStep = hasAnyRunner || batterDest > 0
    LaunchedEffect(needsFieldPicker, needsRunnerStep) {
        if (currentStep == PlayInputStep.FIELD && !needsFieldPicker) {
            currentStep = if (needsRunnerStep) PlayInputStep.RUNNERS else PlayInputStep.RESULT
        } else if (currentStep == PlayInputStep.RUNNERS && !needsRunnerStep) {
            currentStep = if (needsFieldPicker) PlayInputStep.FIELD else PlayInputStep.RESULT
        }
    }
    val allowChaining = category == PlayCategory.HIT ||
        detail in listOf("ゴロ", "犠打", "バント失敗", "併殺打", "三重殺", "野選", "振り逃げ(アウト)") ||
        (detail == "エラー" && errorBattedBallType in listOf("送球", "捕球"))
    val autoCompleteGroundOut = detail in listOf("ゴロ", "犠打", "バント失敗") ||
        (detail == "エラー" && errorBattedBallType in listOf("送球", "捕球"))

    // 種別ごとのワンタップ送球・方向候補
    val quickSuggestions = remember(detail, errorBattedBallType, selectedFielders.toList()) {
        buildQuickThrowSuggestions(
            detail = detail,
            errorBattedBallType = errorBattedBallType,
            selectedFielders = selectedFielders.toList()
        )
    }

    val showBaseCoverSelector = allowChaining && category != PlayCategory.HIT && detail != "エラー" && detail != "野選"
    val routePreview = formatPlaySequenceWithDeflections(
        selectedFielders = selectedFielders,
        deflectedBoundaryIndices = if (allowChaining) deflectedBoundaryIndices else emptySet(),
        baseCoverSuffix = if (showBaseCoverSelector) baseCoverSuffix else null
    )
    val resolvedErrorFielder = if (detail == "エラー") {
        ScoreInputAssist.autoErrorFielder(errorBattedBallType, selectedFielders.toList())
    } else {
        null
    }
    val isSimpleSkipStep = scoreInputMode == ScoreInputMode.SIMPLE &&
        currentStep == PlayInputStep.RESULT &&
        !hasAnyRunner &&
        needsFieldPicker
    val buttonLabel = buildString {
        append(
            when {
                isPending -> "保留として記録：$detail"
                isSimpleSkipStep -> "そのまま確定：$detail（方向省略）"
                else -> "記録する：$detail"
            }
        )
        if (detail == "エラー") append("[$errorBattedBallType]")
        if (routePreview != null) {
            if (detail == "エラー" && resolvedErrorFielder != null && selectedFielders.size >= 2) {
                append(" ($routePreview / E$resolvedErrorFielder)")
            } else {
                append(" ($routePreview)")
            }
        }
        if (expectedRuns > 0) append(" / +${expectedRuns}点")
    }

    fun buildInput(): PlayResultInput {
        val finalErrorFielder = when {
            detail == "エラー" -> resolvedErrorFielder
            supportsExtraError -> hitExtraErrorFielder
            else -> null
        }
        val finalSecondaryErrorFielder = if (finalErrorFielder != null) secondaryErrorFielder else null
        val finalBattedBallType = when {
            detail == "エラー" -> errorBattedBallType
            category == PlayCategory.HIT -> hitBattedBallType
            else -> null
        }
        return PlayResultInput(
            category = category,
            detail = detail,
            selectedFielders = selectedFielders.toList(),
            batterDest = batterDest,
            runner1Dest = runner1Dest,
            runner2Dest = runner2Dest,
            runner3Dest = runner3Dest,
            rbi = manualRbi,
            errorFielder = finalErrorFielder,
            secondaryErrorFielder = finalSecondaryErrorFielder,
            battedBallType = finalBattedBallType,
            hitLocation = if (category == PlayCategory.HIT) hitLocation else null,
            isBuntHit = detail == "単打" && isBuntHit,
            runnerOutSequence = runnerOutFielders.takeIf { it.isNotEmpty() }?.joinToString("-"),
            baseCoverSuffix = if (showBaseCoverSelector) baseCoverSuffix else null,
            countAsPitch = countAsPitch,
            isEarnedRun = when {
                detail == "エラー" -> false
                detail == "振り逃げ(セーフ)" && (memo.contains("捕逸") || memo.contains("パスボール") || memo.contains("PB")) -> false
                expectedRuns > 0 -> isEarnedRun
                else -> true
            },
            isPending = isPending,
            memo = memo.trim(),
            deflectedBoundaryIndices = if (allowChaining) deflectedBoundaryIndices else emptySet(),
            isForceOut = isForceOut && !runnerOutIsInterference,
            runnerOutIsInterference = runnerOutIsInterference,
            scoredByErrorBases = if (isHitWithExtraError) scoredByErrorBases else emptySet()
        )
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
            // 固定ヘッダー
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
                    if (currentStep != PlayInputStep.RESULT) {
                        IconButton(
                            onClick = {
                                currentStep = when (currentStep) {
                                    PlayInputStep.RUNNERS -> if (needsFieldPicker) PlayInputStep.FIELD else PlayInputStep.RESULT
                                    PlayInputStep.FIELD -> PlayInputStep.RESULT
                                    PlayInputStep.RESULT -> PlayInputStep.RESULT
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "前のステップへ"
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                    } else if (refined) {
                        Icon(
                            imageVector = Icons.Outlined.SportsBaseball,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = "打撃結果の記録（$batterName）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (refined) FontWeight.SemiBold else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TermHelpIconButton(initialTab = TermHelpTab.BATTING)
                TextButton(onClick = onDismiss) {
                    Text("閉じる")
                }
            }

            // ステップ・パンくずバー
            PlayStepBreadcrumbBar(
                currentStep = currentStep,
                category = category,
                detail = detail,
                routePreview = routePreview,
                needsFieldPicker = needsFieldPicker,
                needsRunnerStep = needsRunnerStep,
                onStepSelected = { currentStep = it }
            )

            // スクロール入力エリア（現在のステップのみ表示）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
            ) {
                when (currentStep) {
                    PlayInputStep.RESULT -> {
                        PlayResultCategoryAndDetailSection(
                            category = category,
                            detail = detail,
                            outs = outs,
                            runner1 = runner1,
                            runner2 = runner2,
                            runner3 = runner3,
                            errorBattedBallType = errorBattedBallType,
                            onCategorySelected = { cat ->
                                category = cat
                                detail = when (cat) {
                                    PlayCategory.HIT -> "単打"
                                    PlayCategory.OUT -> "ゴロ"
                                    PlayCategory.WALK_OTHER -> "四球"
                                }
                            },
                            onDetailSelected = { chosen ->
                                detail = chosen
                                val nextNeedsField = chosen !in listOf(
                                    "四球", "死球", "敬遠", "申告敬遠",
                                    "空振り三振", "見逃し三振", "スリーバント失敗", "反則打球"
                                )
                                currentStep = when {
                                    chosen == "エラー" -> PlayInputStep.RESULT
                                    scoreInputMode == ScoreInputMode.SIMPLE && !hasAnyRunner -> PlayInputStep.RESULT
                                    nextNeedsField -> PlayInputStep.FIELD
                                    hasAnyRunner -> PlayInputStep.RUNNERS
                                    else -> PlayInputStep.RESULT
                                }
                            },
                            onErrorBattedBallTypeSelected = { key ->
                                errorBattedBallType = key
                                selectedFielders.clear()
                                autoAppendedFirstBase = false
                                currentStep = PlayInputStep.FIELD
                            }
                        )

                        if (!needsFieldPicker && !needsRunnerStep) {
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            val summary = buildList {
                                if (isPending) add("保留")
                                if (memo.isNotBlank()) add("メモあり")
                            }.joinToString(" / ")
                            CollapsibleOptionCard(
                                title = "あとで確認（保留）・メモ（任意）",
                                summary = summary,
                                expanded = showRunnerDetailsExpanded,
                                onToggle = { showRunnerDetailsExpanded = !showRunnerDetailsExpanded }
                            ) {
                                PlayResultPendingMemoSection(
                                    isPending = isPending,
                                    memo = memo,
                                    onPendingChanged = { isPending = it },
                                    onMemoChanged = { memo = it }
                                )
                            }
                        }
                    }

                    PlayInputStep.FIELD -> {
                        PlayResultFieldPickerSection(
                            scoreInputMode = scoreInputMode,
                            maxFielders = maxFielders,
                            category = category,
                            detail = detail,
                            errorBattedBallType = errorBattedBallType,
                            autoCompleteGroundOut = autoCompleteGroundOut,
                            allowChaining = allowChaining,
                            selectedFielders = selectedFielders,
                            quickSuggestions = quickSuggestions,
                            showBaseCoverSelector = showBaseCoverSelector,
                            baseCoverSuffix = baseCoverSuffix,
                            deflectedBoundaryIndices = deflectedBoundaryIndices,
                            hitBattedBallType = hitBattedBallType,
                            isBuntHit = isBuntHit,
                            hitLocation = hitLocation,
                            showFieldOptionsExpanded = showFieldOptionsExpanded,
                            onToggleFieldOptionsExpanded = { showFieldOptionsExpanded = !showFieldOptionsExpanded },
                            onDeflectionBoundaryToggle = { boundaryIdx ->
                                deflectedBoundaryIndices = if (boundaryIdx in deflectedBoundaryIndices) {
                                    deflectedBoundaryIndices - boundaryIdx
                                } else {
                                    deflectedBoundaryIndices + boundaryIdx
                                }
                            },
                            onFielderTapped = { num ->
                                val (nextRoute, nextAutoAppended) = applyFielderTapToRoute(
                                    current = selectedFielders.toList(),
                                    tappedFielder = num,
                                    allowChaining = allowChaining,
                                    isHit = category == PlayCategory.HIT,
                                    autoCompleteGroundOut = autoCompleteGroundOut,
                                    autoAppendedFirstBase = autoAppendedFirstBase
                                )
                                selectedFielders.clear()
                                selectedFielders.addAll(nextRoute)
                                autoAppendedFirstBase = nextAutoAppended
                                if (hitLocation == "GAP") {
                                    hitLocation = null
                                }
                            },
                            onUndoFielder = {
                                selectedFielders.removeLastOrNull()
                                autoAppendedFirstBase = false
                                if (hitLocation == "GAP" && selectedFielders.size < 2) {
                                    hitLocation = null
                                }
                            },
                            onClearFielders = {
                                selectedFielders.clear()
                                autoAppendedFirstBase = false
                                if (hitLocation == "GAP") {
                                    hitLocation = null
                                }
                            },
                            onSuggestionSelected = { route ->
                                selectedFielders.clear()
                                selectedFielders.addAll(route)
                                autoAppendedFirstBase = false
                                if (hitLocation == "GAP" && route != listOf(7, 8) && route != listOf(8, 9)) {
                                    hitLocation = null
                                }
                            },
                            onChainDragged = { chain ->
                                selectedFielders.clear()
                                selectedFielders.addAll(chain)
                                autoAppendedFirstBase = false
                                if (hitLocation == "GAP" && chain != listOf(7, 8) && chain != listOf(8, 9)) {
                                    hitLocation = null
                                }
                            },
                            onGapTapped = { gapRoute ->
                                selectedFielders.clear()
                                selectedFielders.addAll(gapRoute)
                                autoAppendedFirstBase = false
                                hitLocation = "GAP"
                            },
                            onBaseCoverSuffixChanged = { baseCoverSuffix = it },
                            onHitBattedBallTypeChanged = { hitBattedBallType = it },
                            onBuntHitToggle = {
                                isBuntHit = !isBuntHit
                                if (isBuntHit && hitLocation == "TEXAS") hitLocation = null
                            },
                            onHitLocationChanged = { hitLocation = it },
                            onTexasHitToggle = {
                                hitLocation = if (hitLocation == "TEXAS") null else "TEXAS"
                                if (hitLocation == "TEXAS") isBuntHit = false
                            }
                        )

                        if (!needsRunnerStep) {
                            Spacer(modifier = Modifier.height(AppSpacing.sm))
                            val summary = buildList {
                                if (isPending) add("保留")
                                if (memo.isNotBlank()) add("メモあり")
                            }.joinToString(" / ")
                            CollapsibleOptionCard(
                                title = "あとで確認（保留）・メモ（任意）",
                                summary = summary,
                                expanded = showRunnerDetailsExpanded,
                                onToggle = { showRunnerDetailsExpanded = !showRunnerDetailsExpanded }
                            ) {
                                PlayResultPendingMemoSection(
                                    isPending = isPending,
                                    memo = memo,
                                    onPendingChanged = { isPending = it },
                                    onMemoChanged = { memo = it }
                                )
                            }
                        }
                    }

                    PlayInputStep.RUNNERS -> {
                        PlayResultRunnerAdvanceSection(
                            category = category,
                            maxFielders = maxFielders,
                            detail = detail,
                            outs = outs,
                            batterName = batterName,
                            runner1 = runner1,
                            runner2 = runner2,
                            runner3 = runner3,
                            batterDest = batterDest,
                            runner1Dest = runner1Dest,
                            runner2Dest = runner2Dest,
                            runner3Dest = runner3Dest,
                            isDuplicated = isDuplicated,
                            isOvertaken = isOvertaken,
                            isOutsExceeded = isOutsExceeded,
                            isInvalidThirdOutRun = isInvalidThirdOutRun,
                            newOutsCount = newOutsCount,
                            expectedRuns = expectedRuns,
                            manualRbi = manualRbi,
                            selectedFielders = selectedFielders,
                            runnerOutFielders = runnerOutFielders,
                            showRunnerOutFieldPicker = showRunnerOutFieldPicker,
                            isForceOut = isForceOut,
                            runnerOutIsInterference = runnerOutIsInterference,
                            forceOutSymbol = ScorebookConfig.symbols.forceOut,
                            touchOutSymbol = ScorebookConfig.symbols.touchOut,
                            interferenceSymbol = ScorebookConfig.symbols.illegalPlay,
                            onForceOutChanged = {
                                isForceOut = it
                                isForceOutManuallyOverridden = true
                                runnerOutIsInterference = false
                            },
                            onRunnerOutInterferenceChanged = {
                                runnerOutIsInterference = it
                                if (it) {
                                    isForceOut = false
                                    isForceOutManuallyOverridden = true
                                }
                            },
                            onBatterDestSelected = { batterDest = it; onRunnerMarkedOut(it) },
                            onRunner1DestSelected = { runner1Dest = it; onRunnerMarkedOut(it) },
                            onRunner2DestSelected = { runner2Dest = it; onRunnerMarkedOut(it) },
                            onRunner3DestSelected = { runner3Dest = it; onRunnerMarkedOut(it) },
                            onToggleRunnerOutFieldPicker = { showRunnerOutFieldPicker = !showRunnerOutFieldPicker },
                            onRunnerOutFielderTapped = { num ->
                                if (runnerOutFielders.lastOrNull() != num) {
                                    runnerOutFielders.add(num)
                                }
                            },
                            onRunnerOutUndo = { runnerOutFielders.removeLastOrNull() },
                            onRunnerOutClear = { runnerOutFielders.clear() },
                            onRunnerOutRouteSelected = { route ->
                                runnerOutFielders.clear()
                                runnerOutFielders.addAll(route)
                            },
                            memo = memo,
                            onMemoChanged = { memo = it },
                            isHitWithExtraError = isHitWithExtraError,
                            supportsExtraError = supportsExtraError,
                            hitExtraErrorFielder = hitExtraErrorFielder,
                            shouldHighlightExtraError = shouldHighlightExtraError,
                            showExtraErrorCard = showHitExtraErrorPicker,
                            onToggleExtraErrorCard = { showHitExtraErrorPicker = !showHitExtraErrorPicker },
                            onHitExtraErrorFielderChanged = { hitExtraErrorFielder = it },
                            autoLinkedRunnerOutRoute = autoLinkedRunnerOutRoute,
                            isRunnerOutManualOverride = isRunnerOutManualOverride,
                            onEnableRunnerOutManualOverride = { isRunnerOutManualOverride = true },
                            onResetRunnerOutAutoLink = { isRunnerOutManualOverride = false },
                            scoredByErrorBases = scoredByErrorBases,
                            onToggleScoredByError = { base ->
                                scoredByErrorBases = if (base in scoredByErrorBases) {
                                    scoredByErrorBases - base
                                } else {
                                    scoredByErrorBases + base
                                }
                            },
                            onManualRbiChanged = {
                                manualRbi = it
                                isRbiManuallyEdited = true
                            }
                        )

                        val detailSummary = buildList {
                            if (expectedRuns > 0 && detail != "エラー" && !isEarnedRun) add("非自責点")
                            if (isPending) add("保留")
                            if (memo.isNotBlank()) add("メモあり")
                        }.joinToString(" / ")

                        CollapsibleOptionCard(
                            title = "詳細・保留・メモ（任意）",
                            summary = detailSummary,
                            expanded = showRunnerDetailsExpanded,
                            onToggle = { showRunnerDetailsExpanded = !showRunnerDetailsExpanded }
                        ) {
                            if (expectedRuns > 0 && detail != "エラー") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FilterChip(
                                        selected = !isEarnedRun,
                                        onClick = { isEarnedRun = !isEarnedRun },
                                        label = {
                                            Text(
                                                text = "非自責点として記録（○）",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    )
                                    if (!isEarnedRun) {
                                        Text(
                                            text = "失策絡みの得点",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            PlayResultPendingMemoSection(
                                isPending = isPending,
                                memo = memo,
                                onPendingChanged = { isPending = it },
                                onMemoChanged = { memo = it }
                            )
                        }
                    }
                }
            } // スクロール入力エリア終了

            PendingQuickToggle(isPending = isPending, onToggle = { isPending = !isPending })

            val canContinueRunner = onConfirmAndContinueRunner != null && shouldAllowFollowUpRunnerEvent(
                outsBefore = outs,
                batterDest = batterDest,
                hasRunner1 = runner1 != null,
                runner1Dest = runner1Dest,
                hasRunner2 = runner2 != null,
                runner2Dest = runner2Dest,
                hasRunner3 = runner3 != null,
                runner3Dest = runner3Dest,
                playDetail = detail
            )

            val fieldStepNextLabel = if (category == PlayCategory.HIT) {
                if (isSimpleSkipStep) "打球方向も入力する（任意） →" else "次へ：打球方向を選ぶ →"
            } else {
                if (isSimpleSkipStep) "守備・送球も入力する（任意） →" else "次へ：守備・送球を選ぶ →"
            }
            val (nextStepLabel, onNextStepAction) = when (currentStep) {
                PlayInputStep.RESULT -> when {
                    needsFieldPicker -> fieldStepNextLabel to { currentStep = PlayInputStep.FIELD }
                    needsRunnerStep -> "次へ：走者・打点を確認する →" to { currentStep = PlayInputStep.RUNNERS }
                    else -> null to null
                }
                PlayInputStep.FIELD -> if (needsRunnerStep) {
                    "次へ：走者・打点・メモを確認 →" to { currentStep = PlayInputStep.RUNNERS }
                } else {
                    null to null
                }
                PlayInputStep.RUNNERS -> null to null
            }

            // 下部固定フッター（スクロールなしでいつでも確定可能）
            PlayResultSheetFooter(
                buttonLabel = buttonLabel,
                isRunnerStateInvalid = isRunnerStateInvalid,
                canContinueRunner = canContinueRunner && currentStep != PlayInputStep.RESULT,
                nextStepLabel = nextStepLabel,
                onNextStep = onNextStepAction,
                onConfirm = { onConfirm(buildInput()) },
                onConfirmAndContinueRunner = { onConfirmAndContinueRunner?.invoke(buildInput()) }
            )
        }
    }
}

private fun buildQuickThrowSuggestions(
    detail: String,
    errorBattedBallType: String,
    selectedFielders: List<Int>
): List<Pair<String, List<Int>>> {
    return when {
        detail == "バント失敗" -> listOf(
            "1-4 投→二" to listOf(1, 4),
            "1-5 投→三" to listOf(1, 5),
            "2-6 捕→遊" to listOf(2, 6),
            "5-4 三→二" to listOf(5, 4),
            "1-3 投→一" to listOf(1, 3)
        )
        detail in listOf("ゴロ", "犠打") || (detail == "エラー" && errorBattedBallType in listOf("送球", "捕球")) -> {
            val first = selectedFielders.firstOrNull()
            if (first != null && first != 3) {
                filterValidThrowSuggestions(
                    listOf(
                        "$first-3 (一塁)" to listOf(first, 3),
                        "$first-4 (二塁)" to listOf(first, 4),
                        "$first-5 (三塁)" to listOf(first, 5),
                        "$first-2 (本塁)" to listOf(first, 2),
                        "$first-6-3" to listOf(first, 6, 3)
                    )
                )
            } else {
                listOf(
                    "6-3 遊→一" to listOf(6, 3),
                    "4-3 二→一" to listOf(4, 3),
                    "5-3 三→一" to listOf(5, 3),
                    "1-3 投→一" to listOf(1, 3),
                    "3 一塁" to listOf(3)
                )
            }
        }
        detail == "併殺打" || detail == "三重殺" -> listOf(
            "6-4-3" to listOf(6, 4, 3),
            "4-6-3" to listOf(4, 6, 3),
            "5-4-3" to listOf(5, 4, 3),
            "1-6-3" to listOf(1, 6, 3),
            "3-6-3" to listOf(3, 6, 3),
            "6-3" to listOf(6, 3)
        )
        detail in PlayClassification.HIT_DETAILS -> listOf(
            "左 (7)" to listOf(7),
            "左中 (7・8)" to listOf(7, 8),
            "中 (8)" to listOf(8),
            "右中 (8・9)" to listOf(8, 9),
            "右 (9)" to listOf(9),
            "内野 (6)" to listOf(6),
            "内野 (5-3)" to listOf(5, 3)
        )
        detail == "エラー" -> listOf(
            "6 遊" to listOf(6),
            "4 二" to listOf(4),
            "5 三" to listOf(5),
            "3 一" to listOf(3),
            "7 左" to listOf(7),
            "8 中" to listOf(8),
            "9 右" to listOf(9)
        )
        detail == "打撃妨害" -> listOf(
            "2 捕(2IF)" to listOf(2),
            "1 投" to listOf(1),
            "3 一" to listOf(3),
            "5 三" to listOf(5)
        )
        detail == "振り逃げ(アウト)" -> listOf(
            "2-3 捕→一" to listOf(2, 3),
            "2 T.O 捕タッチ" to listOf(2)
        )
        else -> emptyList()
    }
}

internal fun hasConsecutiveDuplicateFielder(route: List<Int>): Boolean =
    route.zipWithNext().any { (a, b) -> a == b }

internal fun filterValidThrowSuggestions(
    suggestions: List<Pair<String, List<Int>>>
): List<Pair<String, List<Int>>> =
    suggestions
        .filterNot { (_, route) -> hasConsecutiveDuplicateFielder(route) }
        .distinctBy { it.second }

internal fun applyFielderTapToRoute(
    current: List<Int>,
    tappedFielder: Int,
    allowChaining: Boolean,
    isHit: Boolean,
    autoCompleteGroundOut: Boolean,
    autoAppendedFirstBase: Boolean
): Pair<List<Int>, Boolean> {
    if (!allowChaining) {
        return listOf(tappedFielder) to false
    }
    if (isHit) {
        return when {
            current.size >= 2 -> listOf(tappedFielder) to false
            current.lastOrNull() != tappedFielder -> (current + tappedFielder) to false
            else -> current to false
        }
    }
    if (autoCompleteGroundOut) {
        return when {
            current.isEmpty() -> {
                if (ScoreInputAssist.shouldPresetFirstBase(tappedFielder)) {
                    listOf(tappedFielder, 3) to true
                } else {
                    listOf(tappedFielder) to false
                }
            }
            autoAppendedFirstBase && current.size == 2 && current[1] == 3 -> {
                // 自動補完した3を別送球先で置き換える（例: 6-3 → 6-4）。
                // 最初の捕球者と同じ守備位置は連続送球としてありえないため無視する。
                when (tappedFielder) {
                    current[0] -> current to true
                    3 -> current to false
                    else -> listOf(current[0], tappedFielder) to false
                }
            }
            else -> {
                val next = if (current.lastOrNull() != tappedFielder) current + tappedFielder else current
                next to false
            }
        }
    }
    val next = if (current.lastOrNull() != tappedFielder) current + tappedFielder else current
    return next to false
}
