package com.example.baseballscoresheet.ui.umpire

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import android.view.WindowManager
import com.example.baseballscoresheet.ui.components.PitchHaptics
import com.example.baseballscoresheet.ui.components.rememberPitchHaptics
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.MainActivity
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.TournamentRuleConfig
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.data.UmpireSavedState
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.ResponsiveWindowPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

// 初期状態かどうかを判定するヘルパー関数
internal fun UmpireSavedState.isInitialState(): Boolean {
    val totalVisitorPitch = visitorPitchers.sumOf { it.pitchCount }
    val totalHomePitch = homePitchers.sumOf { it.pitchCount }
    val visitorScore = visitorInningScores.sum()
    val homeScore = homeInningScores.sum()
    return strikes == 0 &&
        balls == 0 &&
        outs == 0 &&
        inning == 1 &&
        isTopInning &&
        totalVisitorPitch == 0 &&
        totalHomePitch == 0 &&
        visitorScore == 0 &&
        homeScore == 0 &&
        startTimeHour == null &&
        quickMemos.isEmpty()
}

internal fun computeUmpireRemainingMinutes(
    startHour: Int,
    startMinute: Int,
    currentHour: Int,
    currentMinute: Int,
    durationMinutes: Int
): Int {
    val startTotal = startHour * 60 + startMinute
    val currentTotal = currentHour * 60 + currentMinute
    val elapsedMinutes = if (currentTotal < startTotal) {
        val diff = startTotal - currentTotal
        if (diff <= 12 * 60) -diff else (24 * 60 - diff)
    } else {
        currentTotal - startTotal
    }
    return durationMinutes - elapsedMinutes
}

@Composable
fun UmpireModeScreen(
    repository: DataRepository,
    defaultMuted: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UmpireViewModel = run {
        val owner = LocalActivity.current as? ComponentActivity
        if (owner != null) viewModel(owner) else viewModel()
    }
) {
    val context = LocalContext.current
    val teams by repository.teams.collectAsState()
    val umpireHistories by repository.umpireHistories.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    val scope = rememberCoroutineScope()
    val myTeam = teams.find { it.isMyTeam } ?: teams.firstOrNull()

    LaunchedEffect(myTeam?.id, myTeam?.name, myTeam?.abbreviation) {
        if (myTeam != null) {
            viewModel.applyDefaultHomeTeam(myTeam.name, myTeam.abbreviation)
        }
    }

    var selectedTournamentRuleName: String?
        get() = viewModel.selectedTournamentRuleName
        set(value) { viewModel.selectedTournamentRuleName = value }
    val dialogStates = remember { UmpireDialogStates() }
    var hasCheckedRestoreSaved: Boolean
        get() = viewModel.hasCheckedRestoreSaved
        set(value) { viewModel.hasCheckedRestoreSaved = value }
    var defaultMutedApplied: Boolean
        get() = viewModel.defaultMutedApplied
        set(value) { viewModel.defaultMutedApplied = value }

    LaunchedEffect(hasCheckedRestoreSaved) {
        if (!hasCheckedRestoreSaved) {
            val saved = repository.getUmpireState()
            if (saved != null && !saved.isInitialState()) {
                dialogStates.loadedState = saved
                dialogStates.showRestoreDialog = true
            } else {
                dialogStates.hasCheckedRestore = true
                hasCheckedRestoreSaved = true
            }
        } else {
            dialogStates.hasCheckedRestore = true
        }
    }

    // 状態の自動保存
    if (dialogStates.hasCheckedRestore || hasCheckedRestoreSaved) {
        UmpireStateAutoSaver(repository = repository, viewModel = viewModel)
    }

    // 消音モードの初期値反映（初回のみ）
    LaunchedEffect(defaultMuted) {
        if (!defaultMutedApplied) {
            viewModel.isMuted = defaultMuted
            defaultMutedApplied = true
        }
    }

    // 画面常時点灯 (スリープ無効化)
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val haptics = rememberPitchHaptics(isEnabled = { viewModel.isVibrationEnabled })

    // TTS（画面遷移アニメーションのカクつきを防ぐため、遷移完了後に非同期で初期化・ボイス取得）
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var availableJaVoices by remember { mutableStateOf<List<JapaneseVoiceOption>>(emptyList()) }

    val isDisposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    LaunchedEffect(context) {
        delay(300L) // 画面遷移アニメーション（240ms）完了後に TTS を初期化してカクつきを防止
        val instance = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS && !isDisposed.get()) {
                    ttsReady = true
                }
            }
        }.getOrNull()
        if (instance != null && (isDisposed.get() || !isActive)) {
            runCatching {
                instance.stop()
                instance.shutdown()
            }
        } else {
            tts = instance
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            val toRelease = tts
            tts = null
            ttsReady = false
            if (toRelease != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        toRelease.stop()
                        toRelease.shutdown()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    LaunchedEffect(tts, ttsReady, appSettings.umpireVoiceName) {
        val engine = tts
        if (engine != null && ttsReady) {
            val preferred = appSettings.umpireVoiceName
            val voices = withContext(Dispatchers.IO) {
                UmpireVoiceTuner.applyPreferredVoice(engine, preferred)
                UmpireVoiceTuner.getAvailableJapaneseVoices(engine)
            }
            availableJaVoices = voices
        }
    }

    fun speakWithTuner(text: String, forcePlay: Boolean = false) {
        val engine = tts
        if ((forcePlay || !viewModel.isMuted) && engine != null && ttsReady) {
            runCatching {
                val params = UmpireVoiceTuner.resolveSpeechParams(text, appSettings.umpireVoiceStyle)
                engine.setPitch(params.pitch)
                engine.setSpeechRate(params.speechRate)
                engine.speak(params.text, TextToSpeech.QUEUE_FLUSH, null, "umpire_${System.currentTimeMillis()}")
            }
        }
    }

    fun speak(text: String) {
        speakWithTuner(text, forcePlay = false)
    }

    var remainingMinutes by remember { mutableStateOf<Int?>(null) }

    UmpireTimerAndInningMonitor(
        viewModel = viewModel,
        onRemainingMinutesChanged = { remainingMinutes = it },
        onSpeak = ::speak,
        haptics = haptics
    )

    fun incrementPitchCount() {
        val warningLimit = viewModel.incrementPitchCount()
        if (warningLimit != null) {
            haptics.vibrateLimitWarning()
        }
    }

    fun handleStrike() {
        viewModel.saveHistory()
        incrementPitchCount()
        if (viewModel.strikes < 2) {
            viewModel.strikes++
            speak("ストライク！")
            haptics.vibrateStrike()
        } else {
            viewModel.strikes = 0
            viewModel.balls = 0
            if (viewModel.outs < 2) {
                viewModel.outs++
                viewModel.batterNumber++
                haptics.vibrateOut()
            } else {
                viewModel.outs = 0
                viewModel.batterNumber = 1
                val wasBottom = !viewModel.isTopInning
                viewModel.isTopInning = !viewModel.isTopInning
                if (wasBottom) {
                    viewModel.inning++
                }
                haptics.vibrateOut()
            }
            speak("ストライク！！！バッターアウト！！")
        }
    }

    fun handleBall() {
        viewModel.saveHistory()
        incrementPitchCount()
        if (viewModel.balls < 3) {
            viewModel.balls++
            speak("ボール！")
            haptics.vibrateBall()
        } else {
            viewModel.strikes = 0
            viewModel.balls = 0
            viewModel.batterNumber++
            speak("フォアボール！")
            haptics.vibrateNextBatter()
        }
    }

    fun handleFoul() {
        viewModel.saveHistory()
        incrementPitchCount()
        if (viewModel.strikes < 2) {
            viewModel.strikes++
        }
        speak("ファウルボール！")
        haptics.vibrateFoul()
    }

    fun applyTournamentRule(rule: TournamentRuleConfig) {
        val safe = TournamentRuleLogic.sanitize(rule)
        selectedTournamentRuleName = safe.tournamentName
        viewModel.durationMinutes = safe.durationMinutes
        viewModel.pitchLimit1 = safe.pitchLimitWarning
        viewModel.pitchLimit2 = safe.pitchLimitMax
        viewModel.maxInnings = safe.maxInnings
        viewModel.changeRuleText = TournamentRuleLogic.formatChangeRuleText(safe)
    }

    // 物理音量キーイベントリスナー
    UmpireVolumeKeyEffect(
        mainActivity = context as? MainActivity,
        viewModel = viewModel,
        haptics = haptics,
        onStrike = ::handleStrike,
        onBall = ::handleBall,
        onFoul = ::handleFoul
    )

    BackHandler(enabled = viewModel.isLocked) {
        AppToast.show("ロック解除してから戻ってください")
    }

    Scaffold(
        topBar = {
            UmpireModeTopBar(
                isSimpleScoreMode = viewModel.isSimpleScoreMode,
                isMuted = viewModel.isMuted,
                isVibrationEnabled = viewModel.isVibrationEnabled,
                isLocked = viewModel.isLocked,
                onBack = onBack,
                onToggleMute = { viewModel.isMuted = !viewModel.isMuted },
                onToggleVibration = { viewModel.isVibrationEnabled = !viewModel.isVibrationEnabled },
                onToggleLock = { viewModel.isLocked = !viewModel.isLocked },
                onOpenShare = { dialogStates.showShareDialog = true },
                onOpenSettings = { dialogStates.showSettingsDialog = true },
                onOpenHelp = { dialogStates.showHelpDialog = true },
                onReset = {
                    if (viewModel.hasGameProgress()) {
                        dialogStates.showResetConfirmDialog = true
                    } else {
                        viewModel.resetAll()
                        haptics.vibrateUndo()
                    }
                }
            )
        },
        bottomBar = {
            UmpireModeBottomBar(
                quickMemoCount = viewModel.quickMemos.size,
                historyCount = umpireHistories.size,
                onOpenQuickMemo = { dialogStates.showQuickMemoSheet = true },
                onOpenHistory = { dialogStates.showHistoryDialog = true }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1.0f)
            val isCompactHeight = maxHeight < 760.dp
            val baseMinFitHeight = if (viewModel.isSimpleScoreMode) 500f else 860f
            val minFitHeight = (baseMinFitHeight * fontScale).dp
            val fitsInViewport = maxHeight >= minFitHeight
            val useTwoPane = ResponsiveWindowPolicy.shouldUseTwoPane(
                widthDp = maxWidth.value.toInt(),
                heightDp = maxHeight.value.toInt()
            )

            val scheduleCard: @Composable () -> Unit = {
                UmpireScheduleCard(
                    viewModel = viewModel,
                    remainingMinutes = remainingMinutes
                )
            }
            val simpleScoreCard: @Composable (Boolean, Modifier) -> Unit = { fillSpace, cardModifier ->
                UmpireSimpleScoreCard(
                    viewModel = viewModel,
                    fillSpace = fillSpace,
                    modifier = cardModifier,
                    onEditTeamNames = {
                        dialogStates.editingHomeTeamName = viewModel.effectiveHomeTeamName()
                        dialogStates.editingVisitorTeamName = viewModel.visitorTeamName
                        dialogStates.showTeamNameDialog = true
                    },
                    onDecrementScore = {
                        viewModel.adjustCurrentInningScore(-1)
                        haptics.vibrateUndo()
                    },
                    onIncrementScore = {
                        viewModel.adjustCurrentInningScore(1)
                        haptics.vibrateNextBatter()
                    },
                    onAdvanceHalfInning = {
                        viewModel.advanceHalfInning()
                        haptics.vibrateOut()
                    }
                )
            }
            val simpleActionRow: @Composable () -> Unit = {
                UmpireSimpleActionButtonRow(
                    onUndo = {
                        viewModel.undo()
                        haptics.vibrateUndo()
                    }
                )
            }
            val rulePresetCard: @Composable () -> Unit = {
                UmpireRulePresetCard(
                    tournamentRules = appSettings.tournamentRules,
                    selectedTournamentRuleName = selectedTournamentRuleName,
                    changeRuleText = viewModel.changeRuleText,
                    isLocked = viewModel.isLocked,
                    onSelectTournamentRule = ::applyTournamentRule
                )
            }
            val scoreboardCard: @Composable (Boolean, Modifier) -> Unit = { fillSpace, cardModifier ->
                UmpireScoreboardCard(
                    viewModel = viewModel,
                    fillSpace = fillSpace,
                    modifier = cardModifier,
                    onEditTeamNames = {
                        dialogStates.editingHomeTeamName = viewModel.effectiveHomeTeamName()
                        dialogStates.editingVisitorTeamName = viewModel.visitorTeamName
                        dialogStates.showTeamNameDialog = true
                    },
                    onEditVisitorPitcher = { index, uniformNumber ->
                        dialogStates.editingPitcherIndex = index
                        dialogStates.isVisitorEditing = true
                        dialogStates.editingUniformNumber = uniformNumber
                        dialogStates.showEditPitcherDialog = true
                    },
                    onEditHomePitcher = { index, uniformNumber ->
                        dialogStates.editingPitcherIndex = index
                        dialogStates.isVisitorEditing = false
                        dialogStates.editingUniformNumber = uniformNumber
                        dialogStates.showEditPitcherDialog = true
                    }
                )
            }
            val bsoBoardCard: @Composable (Boolean) -> Unit = { compact ->
                val battingTeamName = if (viewModel.isVisitorBatting) {
                    viewModel.effectiveVisitorTeamName()
                } else {
                    viewModel.effectiveHomeTeamName()
                }
                UmpireBsoBoardCard(
                    balls = viewModel.balls,
                    strikes = viewModel.strikes,
                    outs = viewModel.outs,
                    batterNumber = viewModel.batterNumber,
                    battingTeamName = battingTeamName,
                    isCompactHeight = compact,
                    onBall = ::handleBall,
                    onFoul = ::handleFoul,
                    onStrike = ::handleStrike,
                    onRunnerOut = {
                        val warningLimit = viewModel.handleOut(incrementPitch = false)
                        haptics.vibrateOut()
                        if (warningLimit != null) {
                            haptics.vibrateLimitWarning()
                        }
                    },
                    onOut = {
                        val warningLimit = viewModel.handleOut()
                        haptics.vibrateOut()
                        if (warningLimit != null) {
                            haptics.vibrateLimitWarning()
                        }
                    }
                )
            }
            val actionButtonRow: @Composable (Boolean) -> Unit = { compact ->
                UmpireActionButtonRow(
                    isCompactHeight = compact,
                    onUndo = {
                        viewModel.undo()
                        haptics.vibrateUndo()
                    },
                    onNextBatter = {
                        val warningLimit = viewModel.handleNextBatter()
                        haptics.vibrateNextBatter()
                        if (warningLimit != null) {
                            haptics.vibrateLimitWarning()
                        }
                    }
                )
            }

            if (useTwoPane) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    UmpireModeToggleBar(
                        isSimpleScoreMode = viewModel.isSimpleScoreMode,
                        onSelectSimpleScoreMode = { viewModel.isSimpleScoreMode = it }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        if (viewModel.isSimpleScoreMode) {
                            Column(
                                modifier = Modifier
                                    .weight(0.45f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                scheduleCard()
                                simpleActionRow()
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.55f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                simpleScoreCard(false, Modifier.fillMaxWidth())
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(0.50f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                rulePresetCard()
                                scheduleCard()
                                scoreboardCard(false, Modifier.fillMaxWidth())
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.50f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                bsoBoardCard(true)
                                actionButtonRow(true)
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!fitsInViewport) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) AppSpacing.xs else AppSpacing.sm)
                ) {
                    UmpireModeToggleBar(
                        isSimpleScoreMode = viewModel.isSimpleScoreMode,
                        onSelectSimpleScoreMode = { viewModel.isSimpleScoreMode = it }
                    )

                    if (viewModel.isSimpleScoreMode) {
                        scheduleCard()
                        simpleScoreCard(fitsInViewport, if (fitsInViewport) Modifier.weight(1f) else Modifier)
                        simpleActionRow()
                    } else {
                        rulePresetCard()
                        scheduleCard()
                        if (fitsInViewport) {
                            scoreboardCard(true, Modifier.fillMaxWidth().weight(1f))
                        } else {
                            scoreboardCard(false, Modifier.fillMaxWidth())
                        }
                        bsoBoardCard(isCompactHeight)
                        actionButtonRow(isCompactHeight)
                    }
                }
            }
        }
    }

    UmpireModeDialogsHost(
        dialogStates = dialogStates,
        repository = repository,
        viewModel = viewModel,
        tournamentRules = appSettings.tournamentRules,
        selectedTournamentRuleName = selectedTournamentRuleName,
        onApplyTournamentRule = ::applyTournamentRule,
        teams = teams,
        myTeam = myTeam,
        umpireHistories = umpireHistories,
        appSettings = appSettings,
        availableJaVoices = availableJaVoices,
        onTestVoice = { speakWithTuner("ストライク！ バッターアウト！", forcePlay = true) },
        onVibrateUndo = { haptics.vibrateUndo() },
        onRestoreChecked = { hasCheckedRestoreSaved = true }
    )
}

@Composable
private fun UmpireStateAutoSaver(
    repository: DataRepository,
    viewModel: UmpireViewModel
) {
    val strikes = viewModel.strikes
    val balls = viewModel.balls
    val outs = viewModel.outs
    val batterNumber = viewModel.batterNumber
    val isTopInning = viewModel.isTopInning
    val isHomeBattingFirst = viewModel.isHomeBattingFirst
    val visitorPitchers = viewModel.visitorPitchers
    val visitorCurrentPitcherIndex = viewModel.visitorCurrentPitcherIndex
    val homePitchers = viewModel.homePitchers
    val homeCurrentPitcherIndex = viewModel.homeCurrentPitcherIndex
    val visitorInningScores = viewModel.visitorInningScores
    val homeInningScores = viewModel.homeInningScores
    val inning = viewModel.inning
    val isVibrationEnabled = viewModel.isVibrationEnabled
    val changeRuleText = viewModel.changeRuleText
    val isMuted = viewModel.isMuted
    val pitchLimit1 = viewModel.pitchLimit1
    val pitchLimit2 = viewModel.pitchLimit2
    val maxInnings = viewModel.maxInnings
    val durationMinutes = viewModel.durationMinutes
    val startTimeHour = viewModel.startTimeHour
    val startTimeMinute = viewModel.startTimeMinute
    val isLocked = viewModel.isLocked
    val homeTeamName = viewModel.homeTeamName
    val visitorTeamName = viewModel.visitorTeamName
    val quickMemos = viewModel.quickMemos
    val isSimpleScoreMode = viewModel.isSimpleScoreMode

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner, repository, viewModel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                scope.launch {
                    repository.saveUmpireState(viewModel.exportSavedState())
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(
        strikes, balls, outs, batterNumber, isTopInning, isHomeBattingFirst,
        visitorPitchers, visitorCurrentPitcherIndex, homePitchers, homeCurrentPitcherIndex,
        visitorInningScores, homeInningScores, inning, isVibrationEnabled, changeRuleText,
        isMuted, pitchLimit1, pitchLimit2, maxInnings, durationMinutes,
        startTimeHour, startTimeMinute, isLocked, homeTeamName, visitorTeamName, quickMemos,
        isSimpleScoreMode
    ) {
        delay(500L) // 500msのデバウンスを挟む
        repository.saveUmpireState(viewModel.exportSavedState())
    }
}

@Composable
private fun UmpireTimerAndInningMonitor(
    viewModel: UmpireViewModel,
    onRemainingMinutesChanged: (Int?) -> Unit,
    onSpeak: (String) -> Unit,
    haptics: PitchHaptics
) {
    val currentOnSpeak by rememberUpdatedState(onSpeak)
    val currentOnRemainingChanged by rememberUpdatedState(onRemainingMinutesChanged)

    // タイマー監視ループ
    LaunchedEffect(viewModel.startTimeHour, viewModel.startTimeMinute, viewModel.durationMinutes) {
        val startHour = viewModel.startTimeHour ?: run {
            currentOnRemainingChanged(null)
            return@LaunchedEffect
        }
        val startMinute = viewModel.startTimeMinute ?: run {
            currentOnRemainingChanged(null)
            return@LaunchedEffect
        }

        while (true) {
            val calendar = Calendar.getInstance()
            val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
            val currentMinute = calendar.get(Calendar.MINUTE)

            val rawRemainingMinutes = computeUmpireRemainingMinutes(
                startHour = startHour,
                startMinute = startMinute,
                currentHour = currentHour,
                currentMinute = currentMinute,
                durationMinutes = viewModel.durationMinutes
            )
            currentOnRemainingChanged(rawRemainingMinutes.coerceAtLeast(0))
            val remainingMinutesValue = rawRemainingMinutes

            if (remainingMinutesValue == 10 && !viewModel.announced10Min) {
                currentOnSpeak("試合終了まで、あと10分です")
                haptics.vibratePattern(longArrayOf(0, 500, 200, 500), intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0, VibrationEffect.DEFAULT_AMPLITUDE))
                viewModel.announced10Min = true
            } else if (remainingMinutesValue == 5 && !viewModel.announced5Min) {
                currentOnSpeak("試合終了まで、あと5分です")
                haptics.vibratePattern(longArrayOf(0, 500), intArrayOf(0, 255))
                viewModel.announced5Min = true
            } else if (remainingMinutesValue <= 0 && remainingMinutesValue >= -5 && !viewModel.announcedEnd) {
                currentOnSpeak("規定時間に達しました。試合終了です")
                haptics.vibratePattern(longArrayOf(0, 500, 200, 500), intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0, VibrationEffect.DEFAULT_AMPLITUDE))
                viewModel.announcedEnd = true
            }

            if (remainingMinutesValue > 10) {
                viewModel.announced10Min = false
                viewModel.announced5Min = false
                viewModel.announcedEnd = false
            }

            delay(10000L) // 10秒ごとにチェック
        }
    }

    // イニング制限監視（最終イニング通知）
    LaunchedEffect(viewModel.inning, viewModel.maxInnings) {
        if (viewModel.inning == viewModel.maxInnings && viewModel.lastAnnouncedInning != viewModel.inning) {
            currentOnSpeak("最終回に入りました")
            haptics.vibratePattern(longArrayOf(0, 300, 100, 300), intArrayOf(0, 255, 0, 255))
            viewModel.lastAnnouncedInning = viewModel.inning
        }
    }
}

@Composable
private fun UmpireVolumeKeyEffect(
    mainActivity: MainActivity?,
    viewModel: UmpireViewModel,
    haptics: PitchHaptics,
    onStrike: () -> Unit,
    onBall: () -> Unit,
    onFoul: () -> Unit
) {
    // 物理キーの時間測定用
    var upKeyDownTime by remember { mutableLongStateOf(0L) }
    var downKeyDownTime by remember { mutableLongStateOf(0L) }
    var isUpLongPressed by remember { mutableStateOf(false) }
    var isDownLongPressed by remember { mutableStateOf(false) }
    var upClickCount by remember { mutableIntStateOf(0) }
    var downClickCount by remember { mutableIntStateOf(0) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    var upRunnable by remember { mutableStateOf<Runnable?>(null) }
    var downRunnable by remember { mutableStateOf<Runnable?>(null) }

    val currentHandleStrike by rememberUpdatedState(onStrike)
    val currentHandleBall by rememberUpdatedState(onBall)
    val currentHandleFoul by rememberUpdatedState(onFoul)

    // 物理音量キーイベントリスナー (通常モードかつ消音ミュートモード時のみ有効。表裏変更検知のためにviewModel.isHomePitchingもキーに設定)
    DisposableEffect(mainActivity, viewModel.isMuted, viewModel.isHomePitching, viewModel.isSimpleScoreMode) {
        if (mainActivity != null && viewModel.isMuted && !viewModel.isSimpleScoreMode) {
            mainActivity.volumeKeyListener = { event ->
                val keyCode = event.keyCode
                val action = event.action

                if (action == KeyEvent.ACTION_DOWN) {
                    if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        if (event.repeatCount == 0) {
                            upKeyDownTime = System.currentTimeMillis()
                            isUpLongPressed = false
                        } else if (event.repeatCount > 12 && !isUpLongPressed) {
                            isUpLongPressed = true
                            upRunnable?.let { handler.removeCallbacks(it) }
                            upRunnable = null
                            upClickCount = 0
                            val warningLimit = viewModel.handleOut()
                            haptics.vibrateOut()
                            if (warningLimit != null) {
                                haptics.vibrateLimitWarning()
                            }
                        }
                    } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                        if (event.repeatCount == 0) {
                            downKeyDownTime = System.currentTimeMillis()
                            isDownLongPressed = false
                        } else if (event.repeatCount > 12 && !isDownLongPressed) {
                            isDownLongPressed = true
                            downRunnable?.let { handler.removeCallbacks(it) }
                            downRunnable = null
                            downClickCount = 0
                            val warningLimit = viewModel.handleNextBatter()
                            haptics.vibrateNextBatter()
                            if (warningLimit != null) {
                                haptics.vibrateLimitWarning()
                            }
                        }
                    }
                    true
                } else if (action == KeyEvent.ACTION_UP) {
                    if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        val duration = System.currentTimeMillis() - upKeyDownTime
                        if (duration < 600 && !isUpLongPressed) {
                            upClickCount++
                            upRunnable?.let { handler.removeCallbacks(it) }
                            val currentClickCount = upClickCount
                            val runnable = Runnable {
                                if (currentClickCount == 1) {
                                    currentHandleStrike()
                                } else if (currentClickCount >= 2) {
                                    currentHandleFoul()
                                }
                                upClickCount = 0
                                upRunnable = null
                            }
                            upRunnable = runnable
                            handler.postDelayed(runnable, 250)
                        }
                    } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                        val duration = System.currentTimeMillis() - downKeyDownTime
                        if (duration < 600 && !isDownLongPressed) {
                            downClickCount++
                            downRunnable?.let { handler.removeCallbacks(it) }
                            val currentClickCount = downClickCount
                            val runnable = Runnable {
                                if (currentClickCount == 1) {
                                    currentHandleBall()
                                }
                                downClickCount = 0
                                downRunnable = null
                            }
                            downRunnable = runnable
                            handler.postDelayed(runnable, 250)
                        }
                    }
                    true
                } else {
                    false
                }
            }
        }
        onDispose {
            upRunnable?.let { handler.removeCallbacks(it) }
            downRunnable?.let { handler.removeCallbacks(it) }
            upRunnable = null
            downRunnable = null
            mainActivity?.volumeKeyListener = null
        }
    }
}
