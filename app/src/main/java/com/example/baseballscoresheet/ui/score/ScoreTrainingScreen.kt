package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.ScoreInputMode
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.ButtonBall
import com.example.baseballscoresheet.theme.ButtonBatting
import com.example.baseballscoresheet.theme.ButtonFoul
import com.example.baseballscoresheet.theme.ButtonStrike
import com.example.baseballscoresheet.theme.OutRed
import com.example.baseballscoresheet.theme.ScoreboardBg
import com.example.baseballscoresheet.theme.ScoreboardHighlight
import com.example.baseballscoresheet.theme.ScoreboardMuted
import com.example.baseballscoresheet.theme.ScoreboardText
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.TermHelpSheet
import com.example.baseballscoresheet.ui.components.TermHelpTab

/**
 * 実況付きスコア入力トレーニング画面（完全サンドボックス）。
 * 本番の GameDataStore / DataRepository には一切書き込まない。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScoreTrainingScreen(
    scenarioId: String,
    onNavigateToRuleGuide: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSwitchScenario: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val vm: ScoreTrainingViewModel = viewModel(
        key = "score_training_$scenarioId",
        factory = ScoreTrainingViewModelFactory(scenarioId)
    )
    val state by vm.uiState.collectAsState()
    val gs = state.gameState
    val currentPlay = state.currentPlay

    var activePlaySheet by remember { mutableStateOf<Pair<PlayCategory, String?>?>(null) }
    var activePlaySheetStartOnField by remember { mutableStateOf(false) }
    var showRunnerEventSheet by remember { mutableStateOf(false) }
    var runnerEventInitialName by remember { mutableStateOf<String?>(null) }
    var showStrikeoutSheet by remember { mutableStateOf(false) }
    var showSubstitutionSheet by remember { mutableStateOf(false) }
    var showTermHelpSheet by remember { mutableStateOf<TermHelpTab?>(null) }
    var showScenarioSelectSheet by remember { mutableStateOf(false) }
    var completedIds by remember { mutableStateOf(ScoreTrainingProgressStore.loadCompletedIds(context)) }
    var selectedScenarioId by remember { mutableStateOf(scenarioId) }

    // 完走時に軽量プリファレンスへ完走済みIDのみ保存
    LaunchedEffect(state.isCompleted, state.scenario.id) {
        if (state.isCompleted) {
            completedIds = ScoreTrainingProgressStore.markCompleted(context, state.scenario.id)
        }
    }

    // 選択シートから別の試合に切り替えられた場合は Back で戻すか通知
    val effectiveHelpTab = currentPlay?.expected?.helpTab ?: TermHelpTab.BATTING

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "練習 #${state.scenario.number} ${state.scenario.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "サンドボックス（本番データ保存なし）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    TextButton(onClick = { showTermHelpSheet = effectiveHelpTab }) {
                        Text("? 用語", fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ClampFontScale(maxFontScale = 1.15f) {
            if (state.isCompleted) {
                TrainingCompletedSummaryView(
                    scenario = state.scenario,
                    records = state.completedRecords,
                    onOpenScenarioList = { showScenarioSelectSheet = true },
                    onRestart = { vm.restartScenario() },
                    onBackToGame = onBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    // 1. コンパクト実況バナー（最大2〜3行 + 進捗 + ? ヒント）
                    TrainingCommentaryBanner(
                        playNumber = state.displayPlayNumber,
                        totalPlays = state.scenario.totalPlays,
                        commentary = currentPlay?.commentary.orEmpty(),
                        hintText = currentPlay?.expected?.hint.orEmpty(),
                        isHintVisible = state.isHintVisible,
                        onToggleHint = { vm.toggleHint() }
                    )

                    // 2. 直前フィードバック（正解/不正解の差分）
                    state.lastEvaluation?.let { eval ->
                        TrainingFeedbackCard(
                            eval = eval,
                            helpTab = effectiveHelpTab,
                            onOpenTermHelp = { tab -> showTermHelpSheet = tab },
                            onOpenRuleGuide = onNavigateToRuleGuide
                        )
                    }

                    // 3. ミニスコアボード + 走者ダイヤモンド + BSO
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveFieldDiamondPanel(
                            hasRunner1 = gs.runners.runner1 != null,
                            hasRunner2 = gs.runners.runner2 != null,
                            hasRunner3 = gs.runners.runner3 != null,
                            runner1Player = gs.runners.toDummyPlayer(1),
                            runner2Player = gs.runners.toDummyPlayer(2),
                            runner3Player = gs.runners.toDummyPlayer(3),
                            onBaseClick = {
                                if (gs.runners.hasRunners) {
                                    runnerEventInitialName = null
                                    showRunnerEventSheet = true
                                } else {
                                    AppToast.show("現在、走者はいません")
                                }
                            },
                            modifier = Modifier
                                .width(142.dp)
                                .heightIn(min = 128.dp, max = 180.dp)
                        )

                        TrainingMiniStatusPanel(
                            state = gs,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 4. 補助操作（「1プレーやり直し」「答えを見て次へ」）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { vm.retryCurrentPlay() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "1プレーやり直し",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = { vm.revealAnswerAndAdvance() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Text(
                                text = "答えを見て次へ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 5. 本番と同一の操作感の入力デッキ（サンドボックス動作）
                    TrainingInputDeck(
                        state = gs,
                        onRecordPitch = { pitch -> vm.recordSandboxPitch(pitch) },
                        onOpenStrikeout = { showStrikeoutSheet = true },
                        onOpenPlaySheet = { cat, detail, startOnField ->
                            activePlaySheetStartOnField = startOnField
                            activePlaySheet = cat to detail
                        },
                        onQuickWalk = { vm.submitQuickWalk() },
                        onOpenRunnerEvent = { initial ->
                            if (gs.runners.hasRunners) {
                                runnerEventInitialName = initial
                                showRunnerEventSheet = true
                            } else {
                                AppToast.show("現在、走者はいません")
                            }
                        },
                        onOpenSubstitution = { showSubstitutionSheet = true },
                        onOpenRuleGuide = onNavigateToRuleGuide
                    )
                }
            }
        }
    }

    // 打撃結果ボトムシート（本番再利用）
    activePlaySheet?.let { (cat, detail) ->
        PlayResultBottomSheet(
            initialCategory = cat,
            initialDetail = detail,
            startOnFieldStep = activePlaySheetStartOnField,
            scoreInputMode = ScoreInputMode.STANDARD,
            outs = gs.outs,
            batterName = gs.currentBatter,
            runner1 = gs.runners.toDummyPlayer(1),
            runner2 = gs.runners.toDummyPlayer(2),
            runner3 = gs.runners.toDummyPlayer(3),
            onDismiss = { activePlaySheet = null },
            onConfirm = { input ->
                activePlaySheet = null
                vm.submitPlayResult(input)
            }
        )
    }

    // 走塁イベントボトムシート（本番再利用）
    if (showRunnerEventSheet) {
        RunnerEventBottomSheet(
            runner1 = gs.runners.toDummyPlayer(1),
            runner2 = gs.runners.toDummyPlayer(2),
            runner3 = gs.runners.toDummyPlayer(3),
            initialEventName = runnerEventInitialName,
            currentBalls = gs.balls,
            currentStrikes = gs.strikes,
            outs = gs.outs,
            onDismiss = { showRunnerEventSheet = false },
            onConfirm = { input ->
                showRunnerEventSheet = false
                vm.submitRunnerEvent(input)
            },
            onRequestPinchRunner = {
                showRunnerEventSheet = false
                vm.submitSubstitution(TrainingSubstitutionType.PINCH_RUNNER)
            }
        )
    }

    // 三振選択ボトムシート
    if (showStrikeoutSheet) {
        AppFormBottomSheet(
            title = "三振の種類を選択",
            onDismiss = { showStrikeoutSheet = false },
            dismissText = "閉じる"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                PlayClassification.STRIKEOUT_OUT_DETAILS
                    .filter { it == "空振り三振" || it == "見逃し三振" || it == "スリーバント失敗" }
                    .forEach { option ->
                    OutlinedButton(
                        onClick = {
                            showStrikeoutSheet = false
                            vm.submitStrikeout(option)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(option, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // 選手交代選択ボトムシート
    if (showSubstitutionSheet) {
        AppFormBottomSheet(
            title = "選手交代を選択（練習）",
            onDismiss = { showSubstitutionSheet = false },
            dismissText = "閉じる"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                TrainingSubstitutionType.entries.forEach { subType ->
                    OutlinedButton(
                        onClick = {
                            showSubstitutionSheet = false
                            vm.submitSubstitution(subType)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(subType.label, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // 用語ヘルプ（既存再利用）
    showTermHelpSheet?.let { tab ->
        TermHelpSheet(
            initialTab = tab,
            onDismiss = { showTermHelpSheet = null }
        )
    }

    // 5試合一覧シート（完走後）
    if (showScenarioSelectSheet) {
        ScoreTrainingSelectSheet(
            completedScenarioIds = completedIds,
            onSelectScenario = { id ->
                showScenarioSelectSheet = false
                if (id == selectedScenarioId) {
                    vm.restartScenario()
                } else {
                    selectedScenarioId = id
                    if (onSwitchScenario != null) {
                        onSwitchScenario(id)
                    } else {
                        onBack()
                    }
                }
            },
            onDismiss = { showScenarioSelectSheet = false }
        )
    }
}

@Composable
private fun TrainingCommentaryBanner(
    playNumber: Int,
    totalPlays: Int,
    commentary: String,
    hintText: String,
    isHintVisible: Boolean,
    onToggleHint: () -> Unit
) {
    val refined = LocalRefinedUi.current
    val progress = (playNumber.toFloat() / totalPlays.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (refined) 0.dp else 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(if (refined) 6.dp else 999.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "プレー $playNumber / $totalPlays",
                        style = if (refined) {
                            MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                        } else {
                            MaterialTheme.typography.labelSmall
                        },
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                TextButton(
                    onClick = onToggleHint,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isHintVisible) "ヒントを隠す" else "? ヒント",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            )
            Text(
                text = commentary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (isHintVisible && hintText.isNotBlank()) {
                Text(
                    text = "ヒント: $hintText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainingFeedbackCard(
    eval: TrainingEvalResult,
    helpTab: TermHelpTab,
    onOpenTermHelp: (TermHelpTab) -> Unit,
    onOpenRuleGuide: () -> Unit
) {
    val bgColor = if (eval.isCorrect) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    }
    val borderColor = if (eval.isCorrect) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (eval.isCorrect) {
                Text(
                    text = "正解！ [${eval.notation}] ${eval.explanation}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "惜しい！入力内容を確認しましょう",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                eval.diffs.take(3).forEach { diff ->
                    Text(
                        text = "・$diff",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "ヒント: ${eval.hint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = { onOpenTermHelp(helpTab) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("? 用語ヘルプ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = onOpenRuleGuide,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("ルール図解を開く", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingMiniStatusPanel(
    state: TrainingGameState,
    modifier: Modifier = Modifier
) {
    val refined = LocalRefinedUi.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = ScoreboardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = if (refined) 0.dp else 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${state.inning}回${if (state.isTop) "表" else "裏"}",
                    style = if (refined) {
                        MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                    fontWeight = FontWeight.ExtraBold,
                    color = ScoreboardHighlight
                )
                Text(
                    text = "${state.visitorTeamName} ${state.visitorScore}-${state.homeScore} ${state.homeTeamName}",
                    style = if (refined) {
                        MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                    } else {
                        MaterialTheme.typography.labelSmall
                    },
                    color = ScoreboardText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BsoLampRow(label = "B", count = state.balls, max = 3, activeColor = ButtonBall, inactiveColor = ScoreboardMuted.copy(alpha = 0.35f))
                BsoLampRow(label = "S", count = state.strikes, max = 2, activeColor = ButtonStrike, inactiveColor = ScoreboardMuted.copy(alpha = 0.35f))
                BsoLampRow(label = "O", count = state.outs, max = 2, activeColor = OutRed, inactiveColor = ScoreboardMuted.copy(alpha = 0.35f))
            }
            HorizontalDivider(color = ScoreboardMuted.copy(alpha = 0.3f))
            Text(
                text = "打者: ${state.currentBatter}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "投手: ${state.currentPitcher}（${state.pitcherPitchCount}球）",
                style = MaterialTheme.typography.labelSmall,
                color = ScoreboardText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "状況: ${state.lastSummary}",
                style = MaterialTheme.typography.labelSmall,
                color = ScoreboardHighlight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrainingInputDeck(
    state: TrainingGameState,
    onRecordPitch: (String) -> Unit,
    onOpenStrikeout: () -> Unit,
    onOpenPlaySheet: (PlayCategory, String?, Boolean) -> Unit,
    onQuickWalk: () -> Unit,
    onOpenRunnerEvent: (String?) -> Unit,
    onOpenSubstitution: () -> Unit,
    onOpenRuleGuide: () -> Unit
) {
    val mainBtnH = 44.dp
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ActionCategorySection(
            title = "投球カウント",
            hint = "練習用（2Sで三振選択）",
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            isCompact = true
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { onRecordPitch("ボール") },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonBall, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.weight(1f).height(mainBtnH)
                ) {
                    Text(
                        text = if (state.balls >= 3) "ボール(四球)" else "● ボール",
                        fontSize = if (state.balls >= 3) 11.sp else 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = {
                        if (state.strikes >= 2) onOpenStrikeout() else onRecordPitch("ストライク")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonStrike, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.weight(1f).height(mainBtnH)
                ) {
                    Text(
                        text = if (state.strikes >= 2) "ストライク(三振)" else "● ストライク",
                        fontSize = if (state.strikes >= 2) 11.sp else 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { onRecordPitch("ファウル") },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonFoul, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.weight(1f).height(mainBtnH)
                ) {
                    Text("ファウル", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
        }

        ActionCategorySection(
            title = "打撃結果",
            hint = "タップまたはフリックで入力",
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
            isCompact = true
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlickActionButton(
                    label = "ヒット",
                    subHint = "→単 ↑二 ←三 ↓本",
                    containerColor = ButtonBatting,
                    contentColor = Color.White,
                    flickLabels = mapOf(
                        FlickDirection.RIGHT to "単打",
                        FlickDirection.UP to "二塁打",
                        FlickDirection.LEFT to "三塁打",
                        FlickDirection.DOWN to "本塁打"
                    ),
                    onTap = { onOpenPlaySheet(PlayCategory.HIT, "単打", false) },
                    onFlick = { dir ->
                        val detail = when (dir) {
                            FlickDirection.RIGHT -> "単打"
                            FlickDirection.UP -> "二塁打"
                            FlickDirection.LEFT -> "三塁打"
                            FlickDirection.DOWN -> "本塁打"
                            else -> "単打"
                        }
                        onOpenPlaySheet(PlayCategory.HIT, detail, true)
                    },
                    modifier = Modifier.weight(1f).height(mainBtnH)
                )
                FlickActionButton(
                    label = "アウト",
                    subHint = if (state.runners.hasRunners) "↓ゴロ ↑飛 →直 ←併" else "↓ゴロ ↑飛 →直",
                    containerColor = OutRed,
                    contentColor = Color.White,
                    flickLabels = buildMap {
                        put(FlickDirection.DOWN, "ゴロ")
                        put(FlickDirection.UP, "フライ")
                        put(FlickDirection.RIGHT, "ライナー")
                        if (state.runners.hasRunners) put(FlickDirection.LEFT, "併殺打")
                    },
                    onTap = { onOpenPlaySheet(PlayCategory.OUT, "ゴロ", false) },
                    onFlick = { dir ->
                        val detail = when (dir) {
                            FlickDirection.DOWN -> "ゴロ"
                            FlickDirection.UP -> "フライ"
                            FlickDirection.RIGHT -> "ライナー"
                            FlickDirection.LEFT -> if (state.runners.hasRunners) "併殺打" else "ゴロ"
                            else -> "ゴロ"
                        }
                        onOpenPlaySheet(PlayCategory.OUT, detail, true)
                    },
                    modifier = Modifier.weight(1f).height(mainBtnH)
                )
                FlickActionButton(
                    label = "四死球・他",
                    subHint = if (state.runners.hasRunners) "→四 ←死 ↑失 ↓野" else "→四 ←死 ↑失",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    flickLabels = buildMap {
                        put(FlickDirection.RIGHT, "四球(即記録)")
                        put(FlickDirection.LEFT, "死球")
                        put(FlickDirection.UP, "エラー")
                        if (state.runners.hasRunners) put(FlickDirection.DOWN, "野選")
                    },
                    onTap = { onOpenPlaySheet(PlayCategory.WALK_OTHER, "四球", false) },
                    onFlick = { dir ->
                        when (dir) {
                            FlickDirection.RIGHT -> onQuickWalk()
                            FlickDirection.LEFT -> onOpenPlaySheet(PlayCategory.WALK_OTHER, "死球", false)
                            FlickDirection.UP -> onOpenPlaySheet(PlayCategory.WALK_OTHER, "エラー", false)
                            FlickDirection.DOWN -> if (state.runners.hasRunners) {
                                onOpenPlaySheet(PlayCategory.WALK_OTHER, "野選", true)
                            }
                            else -> onOpenPlaySheet(PlayCategory.WALK_OTHER, "四球", false)
                        }
                    },
                    modifier = Modifier.weight(1f).height(mainBtnH)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ContextualQuickFlickButton(
                hasRunners = state.runners.hasRunners,
                onOpenRunnerEvent = onOpenRunnerEvent,
                onOpenPickoff = { onOpenRunnerEvent("牽制死") },
                modifier = Modifier.weight(1.2f).height(40.dp)
            )
            OutlinedButton(
                onClick = onOpenSubstitution,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.weight(0.85f).height(40.dp)
            ) {
                Text("交代", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenRuleGuide,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.weight(0.95f).height(40.dp)
            ) {
                Text("ルール図解", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TrainingCompletedSummaryView(
    scenario: TrainingScenario,
    records: List<TrainingCompletedPlayRecord>,
    onOpenScenarioList: () -> Unit,
    onRestart: () -> Unit,
    onBackToGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val refined = LocalRefinedUi.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (refined) 0.dp else 1.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "完走",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "完走おめでとうございます！",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "第${scenario.number}試合「${scenario.title}」全${scenario.totalPlays}プレー完了",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            text = "振り返り（早稲田式表記一覧）",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            items(records, key = { it.playNumber }) { rec ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "プレー${rec.playNumber}: ${rec.resultLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = rec.notation,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = rec.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (rec.revealedByAnswer) {
                            Text(
                                text = "※答えを見て進んだプレー",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            OutlinedButton(
                onClick = onRestart,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("もう一度")
            }
            Button(
                onClick = onOpenScenarioList,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("5試合一覧へ")
            }
        }
        TextButton(
            onClick = onBackToGame,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("スコア記録一覧に戻る")
        }
    }
}
