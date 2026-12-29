package com.example.baseballscoresheet.ui.score

import android.view.WindowManager
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import com.example.baseballscoresheet.ui.components.rememberPitchHaptics
import com.example.baseballscoresheet.ui.icons.automirrored.outlined.Assignment
import com.example.baseballscoresheet.ui.icons.outlined.ReportProblem
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import com.example.baseballscoresheet.ui.icons.outlined.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.ScoreInputMode
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.detail.PitchRecordEditHelper
import com.example.baseballscoresheet.ui.detail.ScoreSheetRenderer
import com.example.baseballscoresheet.ui.toPositionShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreEntryScreen(
    repository: DataRepository,
    gameId: Long,
    onNavigateToPositionEdit: (Boolean) -> Unit,
    onGameFinished: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val vm: ScoreEntryViewModel = viewModel(
        key = "score_entry_$gameId",
        factory = ScoreEntryViewModelFactory(repository, gameId)
    )
    val state by vm.uiState.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    val scope = rememberCoroutineScope()

    // ローカルUI状態（ダイアログ・シート表示フラグを状態ホルダーへ集約）
    val dialogState = remember { ScoreEntryDialogHostState() }
    var savedWalkoffDismissed by rememberSaveable(gameId) { mutableStateOf(false) }
    var savedPromptedTieBreaker by rememberSaveable(gameId) { mutableStateOf("") }
    var restoredDialogFlags by remember(gameId) { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (savedWalkoffDismissed) dialogState.walkoffDismissed = true
        if (savedPromptedTieBreaker.isNotBlank()) {
            dialogState.promptedTieBreakerInnings = savedPromptedTieBreaker
                .split(',')
                .mapNotNull { it.toIntOrNull() }
                .toSet()
        }
        restoredDialogFlags = true
    }
    LaunchedEffect(dialogState.walkoffDismissed, restoredDialogFlags) {
        if (restoredDialogFlags) {
            savedWalkoffDismissed = dialogState.walkoffDismissed
        }
    }
    LaunchedEffect(dialogState.promptedTieBreakerInnings, restoredDialogFlags) {
        if (restoredDialogFlags) {
            savedPromptedTieBreaker = dialogState.promptedTieBreakerInnings.sorted().joinToString(",")
        }
    }
    val haptics = rememberPitchHaptics(isEnabled = { appSettings.scoreVibrationEnabled })

    // 試合ローカルルール・時間制限設定（Gameへ永続化・再開時も保持）
    val maxInnings = state.game?.maxInnings ?: 7
    val durationMinutes = state.game?.durationMinutes ?: 90
    val changeRuleRunsLimit = state.game?.effectiveChangeRuleRunsLimit
    val batterAroundChangeEnabled = state.game?.batterAroundChangeEnabled ?: false
    val pitchLimitWarning = state.game?.pitchLimitWarning ?: 60
    val pitchLimitMax = state.game?.pitchLimitMax ?: 70
    var lastAnnouncedPitchWarningPlayerId by rememberSaveable { mutableLongStateOf(-1L) }
    var lastAnnouncedPitchLimitPlayerId by rememberSaveable { mutableLongStateOf(-1L) }
    var remainingMinutes by remember { mutableStateOf<Int?>(null) }

    // 投球数警告・上限アラート
    val currentPitcherId = state.currentPitcher?.id ?: -1L
    val currentPitchCount = state.currentPitcherStats?.pitchCount ?: 0
    LaunchedEffect(currentPitchCount, currentPitcherId, pitchLimitWarning, pitchLimitMax) {
        if (currentPitcherId > 0L) {
            if (currentPitchCount >= pitchLimitMax && lastAnnouncedPitchLimitPlayerId != currentPitcherId) {
                haptics.vibrateLimitWarning()
                AppToast.show("${state.currentPitcher?.name ?: "投手"}の球数が上限（$pitchLimitMax 球）に達しました", longDuration = true)
                lastAnnouncedPitchLimitPlayerId = currentPitcherId
                lastAnnouncedPitchWarningPlayerId = currentPitcherId
            } else if (currentPitchCount >= pitchLimitWarning && lastAnnouncedPitchWarningPlayerId != currentPitcherId) {
                haptics.vibrateLimitWarning()
                AppToast.show("${state.currentPitcher?.name ?: "投手"}の球数が警告ライン（$pitchLimitWarning 球）に達しました", longDuration = true)
                lastAnnouncedPitchWarningPlayerId = currentPitcherId
            }
        }
    }

    // サヨナラ勝ち検知
    val live = state.liveState
    LaunchedEffect(live.homeTotalRuns, live.visitorTotalRuns, live.inning, live.isTop, maxInnings) {
        if (!live.isTop && live.inning >= maxInnings && live.homeTotalRuns > live.visitorTotalRuns && !dialogState.walkoffDismissed && state.game != null) {
            dialogState.showWalkoffDialog = true
        }
    }

    // 試合終了予定時刻から残り時間を30秒ごとに再計算（旧データ互換として未終了時のendTimeにもフォールバック）
    val scheduledEndTimeValue = state.game?.let { g ->
        g.scheduledEndTime.ifBlank { if (!g.isFinished) g.endTime else "" }
    } ?: ""
    LaunchedEffect(scheduledEndTimeValue) {
        if (scheduledEndTimeValue.isBlank()) {
            remainingMinutes = null
        } else {
            while (true) {
                val cal = Calendar.getInstance()
                val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                remainingMinutes = ScoreStatsUtils.calculateRemainingMinutes(scheduledEndTimeValue, nowMinutes)
                delay(30_000L)
            }
        }
    }

    var showExitConfirmDialog by remember { mutableStateOf(false) }

    // 音量ボタンによる投球カウントショートカット（ダイアログ表示中・試合終了時は自動無効）
    val canUseVolumeKey = appSettings.scoreVolumeKeyEnabled &&
        !state.isLoading &&
        state.game != null &&
        state.game?.isFinished != true &&
        !dialogState.hasAnyModalOpen &&
        !showExitConfirmDialog
    ScoreEntryVolumeKeyEffect(
        enabled = canUseVolumeKey,
        onStrike = {
            if (live.strikes >= 2) {
                haptics.vibrateOut()
            } else {
                haptics.vibrateStrike()
            }
            vm.recordPitch("ストライク")
        },
        onBall = {
            haptics.vibrateBall()
            vm.recordPitch("ボール")
        },
        onFoul = {
            haptics.vibrateFoul()
            vm.recordPitch("ファウル")
        }
    )

    if (dialogState.showAssistSettingsSheet) {
        ScoreEntryAssistSettingsSheet(
            vibrationEnabled = appSettings.scoreVibrationEnabled,
            volumeKeyEnabled = appSettings.scoreVolumeKeyEnabled,
            onVibrationChange = { enabled ->
                scope.launch {
                    repository.updateScoreAssistSettings(
                        vibrationEnabled = enabled,
                        volumeKeyEnabled = appSettings.scoreVolumeKeyEnabled
                    )
                }
            },
            onVolumeKeyChange = { enabled ->
                scope.launch {
                    repository.updateScoreAssistSettings(
                        vibrationEnabled = appSettings.scoreVibrationEnabled,
                        volumeKeyEnabled = enabled
                    )
                }
                AppToast.show(if (enabled) "音量ボタン操作をONにしました" else "音量ボタン操作をOFFにしました")
            },
            onDismiss = { dialogState.showAssistSettingsSheet = false }
        )
    }

    BackHandler(enabled = !state.isLoading && state.game != null) {
        showExitConfirmDialog = true
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            title = { Text("スコア入力を閉じますか？") },
            text = { Text("ここまでの記録は保存されています。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirmDialog = false
                        onBack()
                    }
                ) {
                    Text("閉じる")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmDialog = false }) {
                    Text("続ける")
                }
            }
        )
    }

    if (state.isLoading || state.game == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("スコア記録") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                        }
                    }
                )
            },
            modifier = modifier
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator()
                } else {
                    Text(
                        text = "試合データが見つかりません",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    val refined = LocalRefinedUi.current
    val maxDeckFontScale = if (refined) 1.06f else 1.15f
    val game = state.game!!
    val visitorAbbr = state.visitorTeam?.abbreviation?.take(5) ?: state.visitorTeam?.name?.take(5) ?: "先攻"
    val homeAbbr = state.homeTeam?.abbreviation?.take(5) ?: state.homeTeam?.name?.take(5) ?: "後攻"

    val currentHalfScore = if (live.isTop) {
        live.visitorInningScores.getOrNull(live.inning - 1) ?: 0
    } else {
        live.homeInningScores.getOrNull(live.inning - 1) ?: 0
    }
    val isRunLimitReached = changeRuleRunsLimit != null && currentHalfScore >= changeRuleRunsLimit

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr",
                        style = if (refined) {
                            MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { showExitConfirmDialog = true }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    if (state.pendingRecords.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = {
                                dialogState.historyViewMode = 1
                                dialogState.historyFilterMode = 2
                                dialogState.showHistorySheet = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(if (refined) 8.dp else 12.dp),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .height(34.dp)
                        ) {
                            Text(
                                text = if (refined) "? 要確認 ${state.pendingRecords.size}" else "要確認 ${state.pendingRecords.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = { dialogState.showLiveSheetDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(if (refined) 8.dp else 12.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        if (refined) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Assignment,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = "シート",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    IconButton(onClick = { dialogState.showAssistSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Vibration,
                            contentDescription = "バイブ・音量ボタン操作設定",
                            tint = if (appSettings.scoreVolumeKeyEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Box {
                        IconButton(onClick = { dialogState.showOverflowMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "メニュー")
                        }
                        DropdownMenu(
                            expanded = dialogState.showOverflowMenu,
                            onDismissRequest = { dialogState.showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (appSettings.scoreVolumeKeyEnabled) {
                                            "バイブ・音量ボタン操作（音量ON）"
                                        } else {
                                            "バイブ・音量ボタン操作設定"
                                        }
                                    )
                                },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    dialogState.showAssistSettingsSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("フリック・操作ガイド") },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    dialogState.showFlickGuideDialog = true
                                }
                            )
                            HorizontalDivider()
                            ScoreInputMode.entries.forEach { mode ->
                                val isSelected = mode == appSettings.scoreInputMode
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isSelected) "入力モード: ${mode.label} ✓" else "入力モード: ${mode.label}",
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        dialogState.showOverflowMenu = false
                                        if (!isSelected) {
                                            scope.launch {
                                                repository.updateScoreInputMode(mode)
                                                AppToast.show("${mode.label}モードに切替")
                                            }
                                        }
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("守備配置・選手交代（守備側）") },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    onNavigateToPositionEdit(live.isTop)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("登録選手の編集（先攻／後攻）") },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    dialogState.showRosterEditDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ルール・球数制限設定") },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    dialogState.showLocalSettingsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("タイブレーク開始（走者配置）") },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    dialogState.showTieBreakerDialog = true
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "試合を終了する",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    dialogState.showOverflowMenu = false
                                    if (shouldShowFinishPendingConfirm(state.pitchRecords)) {
                                        dialogState.showFinishPendingConfirm = true
                                    } else {
                                        dialogState.showFinishGameConfirm = true
                                    }
                                }
                            )
                        }
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        val topScoreboardSection: @Composable () -> Unit = {
            ClampFontScale(maxFontScale = maxDeckFontScale) {
                // 1. 試合時間バー（開始〜終了時刻＋残り時間＋経過ゲージ）
                GameTimeBannerCard(
                    startTime = game.startTime,
                    endTime = scheduledEndTimeValue,
                    remainingMinutes = remainingMinutes,
                    durationMinutes = durationMinutes,
                    onClick = { dialogState.showLocalSettingsDialog = true }
                )

                // 2. コンパクト電光掲示板 (R / H / E 付き・正確な 0 / - / X タイミング)
                CompactScoreboardCard(
                    visitorName = visitorAbbr,
                    homeName = homeAbbr,
                    live = live,
                    isGameFinished = game.isFinished
                )

                // 3. 点差コールド規定リアルタイムチップ（#129・未設定時は非表示）
                val mercyEval = remember(
                    game.mercyRules, game.maxInnings, game.isFinished,
                    live.inning, live.isTop, live.outs,
                    live.visitorInningScores, live.homeInningScores,
                    state.homeTeam?.isMyTeam, state.visitorTeam?.isMyTeam
                ) {
                    if (game.isFinished || game.mercyRules.isEmpty()) {
                        null
                    } else {
                        com.example.baseballscoresheet.data.TournamentRuleLogic.evaluateMercyRule(
                            inning = live.inning,
                            isTop = live.isTop,
                            outs = live.outs,
                            visitorScore = live.visitorInningScores.sum(),
                            homeScore = live.homeInningScores.sum(),
                            myTeamIsHome = state.homeTeam?.isMyTeam == true && state.visitorTeam?.isMyTeam != true,
                            maxInnings = game.maxInnings,
                            mercyRules = game.mercyRules
                        )
                    }
                }
                mercyEval?.let { eval ->
                    MercyRuleStatusChip(
                        evaluation = eval,
                        onClickCalled = {
                            dialogState.showFinishGameConfirm = true
                        }
                    )
                }
            }
        }

        val matchupCardSection: @Composable (Boolean) -> Unit = { isCompact ->
            val visitorIsMy = state.visitorTeam?.isMyTeam == true
            val homeIsMy = state.homeTeam?.isMyTeam == true
            val putHomeFirst = homeIsMy && !visitorIsMy
            fun formatPitcherLabel(pitcher: Player?, fallbackAbbr: String): String {
                if (pitcher == null) return "$fallbackAbbr 投手"
                return if (pitcher.hasUniformNumber) "${pitcher.name} ${pitcher.uniformNumberTag}" else pitcher.name
            }
            val topPitcher = if (putHomeFirst) state.homeCurrentPitcher else state.visitorCurrentPitcher
            val bottomPitcher = if (putHomeFirst) state.visitorCurrentPitcher else state.homeCurrentPitcher
            val topPitcherLabel = formatPitcherLabel(topPitcher, if (putHomeFirst) homeAbbr else visitorAbbr)
            val bottomPitcherLabel = formatPitcherLabel(bottomPitcher, if (putHomeFirst) visitorAbbr else homeAbbr)
            val topPitchCount = if (putHomeFirst) state.homeCurrentPitcherCount else state.visitorCurrentPitcherCount
            val bottomPitchCount = if (putHomeFirst) state.visitorCurrentPitcherCount else state.homeCurrentPitcherCount
            val isTopPitcherActive = if (putHomeFirst) live.isTop else !live.isTop
            val isBottomPitcherActive = if (putHomeFirst) !live.isTop else live.isTop

            // 対戦ステータスカード（BSO ＋ 投球数両チーム2本/打者/次打者3人：入力ボタンの直上で視認性確保）
            ClampFontScale(maxFontScale = maxDeckFontScale) {
                MatchupStatusCard(
                    state = state,
                    topPitcherLabel = topPitcherLabel,
                    topPitchCount = topPitchCount,
                    isTopPitcherActive = isTopPitcherActive,
                    bottomPitcherLabel = bottomPitcherLabel,
                    bottomPitchCount = bottomPitchCount,
                    isBottomPitcherActive = isBottomPitcherActive,
                    pitchLimitWarning = pitchLimitWarning,
                    pitchLimitMax = pitchLimitMax,
                    isCompact = isCompact,
                    onPitcherClick = {
                        val p = state.currentPitcher
                        if (p != null) dialogState.editingPlayerTarget = p to "現在の投手" else dialogState.showQuickPitcherSelect = true
                    },
                    onPitchLimitClick = { dialogState.showLocalSettingsDialog = true },
                    onPitchConditionClick = { dialogState.showPitchConditionSheet = true },
                    onBatterClick = {
                        state.currentBatter?.let { dialogState.editingPlayerTarget = it to "${state.currentBattingOrderNumber}番打者" }
                    },
                    onPinchHitClick = { dialogState.showQuickBatterSelect = true }
                )
            }
        }

        val centerMainPanel: @Composable (Modifier) -> Unit = { panelModifier ->
            // 中段パネル（左：ランナー表示、右：記録履歴）
            ClampFontScale(maxFontScale = maxDeckFontScale) {
                Row(
                    modifier = panelModifier,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    LiveFieldDiamondPanel(
                        hasRunner1 = live.runner1 != null,
                        hasRunner2 = live.runner2 != null,
                        hasRunner3 = live.runner3 != null,
                        runner1Player = state.runner1Player,
                        runner2Player = state.runner2Player,
                        runner3Player = state.runner3Player,
                        onBaseClick = { base ->
                            if (state.hasRunners) {
                                dialogState.runnerEventInitialBase = base
                                dialogState.runnerEventContext = RunnerEventContext.GENERAL
                                dialogState.runnerEventInitialName = null
                                dialogState.showRunnerEventSheet = true
                            }
                        },
                        modifier = Modifier
                            .width(156.dp)
                            .fillMaxHeight()
                    )

                    // 右：イニング実況ログカード（縦スペースを活かして直近プレイを表示＋ワンタップ Undo/Redo）
                    InningPlayLogCard(
                        inning = live.inning,
                        isTop = live.isTop,
                        records = state.pitchRecords,
                        allPlayers = state.allPlayers,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        onOpenFullHistory = {
                            dialogState.historyFilterMode = 0
                            dialogState.showHistorySheet = true
                        },
                        onUndo = {
                            haptics.vibrateUndo()
                            val isRetro = vm.isTopUndoRetroactive()
                            vm.undoLastRecord()
                            if (!isRetro) {
                                AppToast.show("直前の記録を1つ戻しました")
                            }
                        },
                        onRedo = {
                            vm.redoLastRecord()
                            AppToast.show("直前の記録をやり直しました")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        val actionDeck: @Composable (Boolean) -> Unit = { isCompact ->
            val mainBtnH = if (isCompact) 44.dp else 54.dp
            // 4. 下部：カテゴライズされた操作デッキ（投球グループ / 打撃結果グループ / 試合操作バー）
            ClampFontScale(maxFontScale = maxDeckFontScale) {
                Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 6.dp)
            ) {
                // ── カテゴリ①：投球カウント ──
                ActionCategorySection(
                    title = "投球カウント",
                    hint = "ストライク/ファウルはフリックで種別・バント対応",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    isCompact = isCompact,
                    trailingAction = if (state.hasRunners) {
                        {
                            val isDark = isSystemInDarkTheme()
                            val chipBg = if (isDark) Color(0xFF14532D).copy(alpha = 0.55f) else Color(0xFFDCFCE7)
                            val chipBorder = if (isDark) Color(0xFF4ADE80).copy(alpha = 0.7f) else Color(0xFF16A34A)
                            val chipFg = if (isDark) Color(0xFF86EFAC) else Color(0xFF166534)
                            Surface(
                                onClick = { dialogState.showPickoffDialog = true },
                                shape = RoundedCornerShape(if (refined) 8.dp else 999.dp),
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
                                modifier = Modifier.heightIn(min = if (refined) 30.dp else 36.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = if (refined) 3.dp else 6.dp)
                                ) {
                                    Text(
                                        text = "牽制 ▸",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = chipFg,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.vibrateBall()
                                vm.recordPitch("ボール")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = com.example.baseballscoresheet.theme.ButtonBall,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(if (refined) 10.dp else 12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        ) {
                            Text(
                                text = if (live.balls == 3) "ボール (四球)" else "● ボール",
                                fontSize = if (live.balls == 3) 11.5.sp else 14.sp,
                                fontWeight = if (refined) FontWeight.Bold else FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val isTwoStrikes = live.strikes >= 2
                        FlickActionButton(
                            label = if (isTwoStrikes) "ストライク(三振)" else "● ストライク",
                            subHint = if (isTwoStrikes) "↑見 ↓空 →バント" else "↑見逃 ↓空振 →バント",
                            containerColor = com.example.baseballscoresheet.theme.ButtonStrike,
                            contentColor = Color.White,
                            centerPopupLabel = if (isTwoStrikes) "三振選択" else "ストライク",
                            flickLabels = mapOf(
                                FlickDirection.UP to if (isTwoStrikes) "見逃し三振" else "見逃し (○)",
                                FlickDirection.DOWN to if (isTwoStrikes) "空振り三振" else "空振り (×)",
                                FlickDirection.RIGHT to if (isTwoStrikes) "バント空三振" else "バント空振 (◎)"
                            ),
                            onTap = {
                                if (isTwoStrikes) {
                                    dialogState.showStrikeoutDialog = true
                                } else {
                                    haptics.vibrateStrike()
                                    vm.recordPitch("ストライク")
                                }
                            },
                            onFlick = { dir ->
                                when (dir) {
                                    FlickDirection.UP -> {
                                        if (isTwoStrikes) {
                                            haptics.vibrateOut()
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_CALLED, strikeoutDetail = "見逃し三振")
                                            AppToast.show("見逃し三振を記録しました")
                                        } else {
                                            haptics.vibrateStrike()
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_CALLED)
                                        }
                                    }
                                    FlickDirection.DOWN -> {
                                        if (isTwoStrikes) {
                                            haptics.vibrateOut()
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_SWING, strikeoutDetail = "空振り三振")
                                            AppToast.show("空振り三振を記録しました")
                                        } else {
                                            haptics.vibrateStrike()
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_SWING)
                                        }
                                    }
                                    FlickDirection.RIGHT -> {
                                        if (isTwoStrikes) {
                                            haptics.vibrateOut()
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_SWING, strikeoutDetail = "空振り三振")
                                            AppToast.show("バント空振り三振を記録しました")
                                        } else {
                                            haptics.vibrateStrike()
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_SWING)
                                        }
                                    }
                                    else -> Unit
                                }
                            },
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        )

                        FlickActionButton(
                            label = "ファウル",
                            subHint = if (isTwoStrikes) "↑スリーバント失敗" else "↑バントファウル(◬)",
                            containerColor = com.example.baseballscoresheet.theme.ButtonFoul,
                            contentColor = Color.White,
                            centerPopupLabel = "ファウル (△)",
                            flickLabels = mapOf(
                                FlickDirection.UP to if (isTwoStrikes) "スリーバント失敗" else "バントファウル (◬)"
                            ),
                            onTap = {
                                haptics.vibrateFoul()
                                vm.recordPitch("ファウル")
                            },
                            onFlick = { dir ->
                                if (dir == FlickDirection.UP) {
                                    if (isTwoStrikes) {
                                        haptics.vibrateOut()
                                        vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL, strikeoutDetail = "スリーバント失敗")
                                        AppToast.show("スリーバント失敗を記録しました")
                                    } else {
                                        haptics.vibrateFoul()
                                        vm.recordPitch("ファウル", pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        )
                    }
                }

                // ── カテゴリ②：打撃結果（4方向フリック対応） ──
                ActionCategorySection(
                    title = "打撃結果",
                    hint = "4方向フリック対応（右上メニューで説明）",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    isCompact = isCompact
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FlickActionButton(
                            label = "ヒット",
                            subHint = "→単 ↑二 ←三 ↓本",
                            containerColor = com.example.baseballscoresheet.theme.ButtonBatting,
                            contentColor = Color.White,
                            flickLabels = mapOf(
                                FlickDirection.RIGHT to "単打",
                                FlickDirection.UP to "二塁打",
                                FlickDirection.LEFT to "三塁打",
                                FlickDirection.DOWN to "本塁打"
                            ),
                            onTap = { dialogState.openPlaySheet(PlayCategory.HIT, "単打") },
                            onFlick = { dir ->
                                val detail = when (dir) {
                                    FlickDirection.RIGHT -> "単打"
                                    FlickDirection.UP -> "二塁打"
                                    FlickDirection.LEFT -> "三塁打"
                                    FlickDirection.DOWN -> "本塁打"
                                    else -> "単打"
                                }
                                dialogState.openPlaySheet(PlayCategory.HIT, detail, startOnFieldStep = true)
                            },
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        )

                        val canDoublePlay = ScoreStatsUtils.isPlayDetailEnabled("併殺打", live.outs, state.hasRunners)
                        FlickActionButton(
                            label = "アウト",
                            subHint = if (canDoublePlay) "↓ゴロ ↑飛 →直 ←併" else "↓ゴロ ↑飛 →直",
                            containerColor = com.example.baseballscoresheet.theme.OutRed,
                            contentColor = Color.White,
                            flickLabels = buildMap {
                                put(FlickDirection.DOWN, "ゴロ")
                                put(FlickDirection.UP, "フライ")
                                put(FlickDirection.RIGHT, "ライナー")
                                if (canDoublePlay) put(FlickDirection.LEFT, "併殺打")
                            },
                            onTap = { dialogState.openPlaySheet(PlayCategory.OUT, "ゴロ") },
                            onFlick = { dir ->
                                val detail = when (dir) {
                                    FlickDirection.DOWN -> "ゴロ"
                                    FlickDirection.UP -> "フライ"
                                    FlickDirection.RIGHT -> "ライナー"
                                    FlickDirection.LEFT -> if (canDoublePlay) "併殺打" else "ゴロ"
                                    else -> "ゴロ"
                                }
                                dialogState.openPlaySheet(PlayCategory.OUT, detail, startOnFieldStep = true)
                            },
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        )

                        val canFieldersChoice = ScoreStatsUtils.isPlayDetailEnabled("野選", live.outs, state.hasRunners)
                        FlickActionButton(
                            label = "四死球・他",
                            subHint = if (canFieldersChoice) "→四 ←死 ↑失 ↓野" else "→四 ←死 ↑失",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            flickLabels = buildMap {
                                put(FlickDirection.RIGHT, "四球(即記録)")
                                put(FlickDirection.LEFT, "死球(即記録)")
                                put(FlickDirection.UP, "エラー")
                                if (canFieldersChoice) put(FlickDirection.DOWN, "野選")
                            },
                            onTap = { dialogState.openPlaySheet(PlayCategory.WALK_OTHER, "四球") },
                            onFlick = { dir ->
                                when (dir) {
                                    FlickDirection.RIGHT -> {
                                        vm.recordQuickWalkOrHbp("四球")
                                        AppToast.show("四球を記録しました")
                                    }
                                    FlickDirection.LEFT -> {
                                        vm.recordQuickWalkOrHbp("死球")
                                        AppToast.show("死球を記録しました")
                                    }
                                    FlickDirection.UP -> dialogState.openPlaySheet(PlayCategory.WALK_OTHER, "エラー", startOnFieldStep = false)
                                    FlickDirection.DOWN -> if (canFieldersChoice) {
                                        dialogState.openPlaySheet(PlayCategory.WALK_OTHER, "野選", startOnFieldStep = true)
                                    }
                                    else -> dialogState.openPlaySheet(PlayCategory.WALK_OTHER, "四球")
                                }
                            },
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        )
                    }
                }

                // ── サブ操作バー：走塁 / 特殊・少年 / 交代 / 攻守交代 ──
                val subBarHeight = if (isCompact) 42.dp else 46.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ContextualQuickFlickButton(
                        hasRunners = state.hasRunners,
                        onOpenRunnerEvent = { initialEvent ->
                            dialogState.runnerEventInitialBase = null
                            dialogState.runnerEventContext = RunnerEventContext.GENERAL
                            dialogState.runnerEventInitialName = initialEvent
                            dialogState.showRunnerEventSheet = true
                        },
                        onOpenPickoff = { dialogState.showPickoffDialog = true },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(subBarHeight)
                    )

                    val neutralSubButtonBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    val neutralSubButtonColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                    val subBtnShape = RoundedCornerShape(if (refined) 8.dp else 12.dp)
                    Button(
                        onClick = { dialogState.showYouthQuickPlaySheet = true },
                        colors = neutralSubButtonColors,
                        border = neutralSubButtonBorder,
                        shape = subBtnShape,
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(subBarHeight)
                    ) {
                        if (refined) {
                            Icon(
                                imageVector = Icons.Outlined.ReportProblem,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text("特殊・少年", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = { dialogState.showSubstitutionMenuSheet = true },
                        colors = neutralSubButtonColors,
                        border = neutralSubButtonBorder,
                        shape = subBtnShape,
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(0.75f)
                            .height(subBarHeight)
                    ) {
                        if (refined) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text("交代", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = { dialogState.showChangeConfirm = true },
                        colors = if (isRunLimitReached) {
                            ButtonDefaults.buttonColors(
                                containerColor = com.example.baseballscoresheet.theme.PitchWarningOrange,
                                contentColor = Color.White
                            )
                        } else {
                            neutralSubButtonColors
                        },
                        border = if (isRunLimitReached) null else neutralSubButtonBorder,
                        shape = subBtnShape,
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(subBarHeight)
                    ) {
                        if (refined) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = if (isRunLimitReached && changeRuleRunsLimit != null) "${changeRuleRunsLimit}点交代" else "攻守交代",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            }
        }

        // 攻守交代時の上部オーバーレイバナー状態（通常レイアウトを押し下げず最前面に表示）
        var prevHalf by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
        var activeChangeBanner by remember { mutableStateOf<InningChangeBannerData?>(null) }
        var bannerDetailPitcher by remember { mutableStateOf<Pair<Long, String>?>(null) }
        LaunchedEffect(live.inning, live.isTop) {
            val prev = prevHalf
            if (prev != null && (prev.first != live.inning || prev.second != live.isTop)) {
                if (PitcherConditionPrefs.isChangeSummaryEnabled(context)) {
                    activeChangeBanner = buildInningChangeBanner(
                        records = state.pitchRecords,
                        allPlayers = state.allPlayers,
                        inning = prev.first,
                        isTop = prev.second
                    )
                }
            }
            prevHalf = live.inning to live.isTop
        }

        // 1画面完結コックピット（見るゾーンを上〜中段、BSO＋操作ゾーンを下部に集約）
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val fontScale = LocalDensity.current.fontScale
            val layoutMode = ScoreEntryLayoutPolicy.resolveLayoutMode(
                maxWidthDp = maxWidth.value.toInt(),
                maxHeightDp = maxHeight.value.toInt(),
                fontScale = fontScale
            )
            val isCompact = (layoutMode == ScoreEntryLayoutMode.PORTRAIT_FIT) &&
                ScoreEntryLayoutPolicy.isCompactPortrait(maxHeight.value.toInt(), fontScale)
            when (layoutMode) {
                ScoreEntryLayoutMode.PORTRAIT_FIT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = if (isCompact) 2.dp else 4.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 5.dp)
                    ) {
                        topScoreboardSection()
                        centerMainPanel(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .heightIn(min = 140.dp)
                        )
                        matchupCardSection(isCompact)
                        actionDeck(isCompact)
                    }
                }
                ScoreEntryLayoutMode.PORTRAIT_SCROLL_FALLBACK -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        topScoreboardSection()
                        centerMainPanel(
                            Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        )
                        matchupCardSection(false)
                        actionDeck(false)
                    }
                }
                ScoreEntryLayoutMode.LANDSCAPE_TWO_PANE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            topScoreboardSection()
                            centerMainPanel(
                                Modifier
                                    .fillMaxWidth()
                                    .height(168.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchupCardSection(false)
                            actionDeck(false)
                        }
                    }
                }
            }

            InningChangeSummaryOverlayBanner(
                data = activeChangeBanner,
                onTapDetail = {
                    activeChangeBanner?.primaryPitcher?.let { p ->
                        bannerDetailPitcher = p.pitcherId to p.pitcherName
                    }
                },
                onDismiss = { activeChangeBanner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        bannerDetailPitcher?.let { (pid, pname) ->
            PitcherConditionBottomSheet(
                records = state.pitchRecords,
                pitcherId = pid,
                pitcherName = pname,
                pitchLimitMax = pitchLimitMax,
                onDismiss = { bannerDetailPitcher = null },
                allPlayers = state.allPlayers,
                visitorTeamLabel = visitorAbbr,
                homeTeamLabel = homeAbbr
            )
        }
    }

    ScoreEntryDialogsHost(
        gameId = gameId,
        game = game,
        state = state,
        appSettings = appSettings,
        vm = vm,
        dialogState = dialogState,
        visitorAbbr = visitorAbbr,
        homeAbbr = homeAbbr,
        isRunLimitReached = isRunLimitReached,
        durationMinutes = durationMinutes,
        maxInnings = maxInnings,
        changeRuleRunsLimit = changeRuleRunsLimit,
        batterAroundChangeEnabled = batterAroundChangeEnabled,
        pitchLimitWarning = pitchLimitWarning,
        pitchLimitMax = pitchLimitMax,
        onNavigateToPositionEdit = onNavigateToPositionEdit,
        onGameFinished = onGameFinished
    )
}