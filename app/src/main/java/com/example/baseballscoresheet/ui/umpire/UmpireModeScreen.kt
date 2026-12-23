package com.example.baseballscoresheet.ui.umpire

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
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
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.UmpireSavedState
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.ResponsiveWindowPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
        totalVisitorPitch == 0 &&
        totalHomePitch == 0 &&
        visitorScore == 0 &&
        homeScore == 0 &&
        startTimeHour == null &&
        quickMemos.isEmpty()
}

@Composable
fun UmpireModeScreen(
    repository: DataRepository,
    defaultMuted: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UmpireViewModel = viewModel(LocalActivity.current as ComponentActivity)
) {
    val context = LocalContext.current
    val presets by repository.presets.collectAsState()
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

    var selectedPresetId by rememberSaveable { mutableStateOf<Long?>(null) }
    val dialogStates = remember { UmpireDialogStates() }

    LaunchedEffect(Unit) {
        val saved = repository.getUmpireState()
        if (saved != null && !saved.isInitialState()) {
            dialogStates.loadedState = saved
            dialogStates.showRestoreDialog = true
        } else {
            dialogStates.hasCheckedRestore = true
        }
    }

    // 状態の自動保存
    if (dialogStates.hasCheckedRestore) {
        UmpireStateAutoSaver(repository = repository, viewModel = viewModel)
    }

    // 消音モードの初期値反映
    LaunchedEffect(defaultMuted) {
        viewModel.isMuted = defaultMuted
    }

    // 画面常時点灯 (スリープ無効化)
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val haptics = remember(context) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        UmpireHaptics(vibrator = vibrator, isEnabled = { viewModel.isVibrationEnabled })
    }

    // TTS（画面遷移アニメーションのカクつきを防ぐため、遷移完了後に非同期で初期化・ボイス取得）
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var availableJaVoices by remember { mutableStateOf<List<JapaneseVoiceOption>>(emptyList()) }

    LaunchedEffect(context) {
        delay(300L) // 画面遷移アニメーション（240ms）完了後に TTS を初期化してカクつきを防止
        val instance = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
            }
        }
        tts = instance
    }

    DisposableEffect(Unit) {
        onDispose {
            val toRelease = tts
            tts = null
            ttsReady = false
            if (toRelease != null) {
                scope.launch(Dispatchers.IO) {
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

    fun applyPreset(preset: GamePreset) {
        selectedPresetId = preset.id
        viewModel.durationMinutes = preset.durationMinutes
        viewModel.pitchLimit1 = preset.pitchLimit1
        viewModel.pitchLimit2 = preset.pitchLimit2
        viewModel.maxInnings = preset.maxInnings
        viewModel.changeRuleText = preset.changeRuleText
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
        Toast.makeText(context, "ロック解除してから戻ってください", Toast.LENGTH_SHORT).show()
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
            val baseMinFitHeight = when {
                viewModel.isSimpleScoreMode -> 500f
                viewModel.isLocked -> 840f
                else -> 800f
            }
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
                    presets = presets,
                    selectedPresetId = selectedPresetId,
                    changeRuleText = viewModel.changeRuleText,
                    isLocked = viewModel.isLocked,
                    onSelectPreset = ::applyPreset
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

                    if (viewModel.isLocked) {
                        UmpireLockedBanner()
                    }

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

                    if (viewModel.isLocked) {
                        UmpireLockedBanner()
                    }

                    if (viewModel.isSimpleScoreMode) {
                        scheduleCard()
                        simpleScoreCard(fitsInViewport, if (fitsInViewport) Modifier.weight(1f) else Modifier)
                        simpleActionRow()
                    } else {
                        rulePresetCard()
                        scheduleCard()
                        if (fitsInViewport) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                scoreboardCard(true, Modifier.fillMaxWidth())
                            }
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
        presets = presets,
        selectedPresetId = selectedPresetId,
        onSelectedPresetIdChange = { selectedPresetId = it },
        onApplyPreset = ::applyPreset,
        teams = teams,
        myTeam = myTeam,
        umpireHistories = umpireHistories,
        appSettings = appSettings,
        availableJaVoices = availableJaVoices,
        onTestVoice = { speakWithTuner("ストライク！ バッターアウト！", forcePlay = true) },
        onVibrateUndo = { haptics.vibrateUndo() }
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
    haptics: UmpireHaptics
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

            val startTotal = startHour * 60 + startMinute
            val endTotal = startTotal + viewModel.durationMinutes
            val currentTotal = currentHour * 60 + currentMinute

            val adjustedCurrentTotal = if (currentTotal < startTotal) currentTotal + (24 * 60) else currentTotal

            val rawRemainingMinutes = endTotal - adjustedCurrentTotal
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
    var lastAnnouncedInning by remember { mutableIntStateOf(0) }
    LaunchedEffect(viewModel.inning, viewModel.maxInnings) {
        if (viewModel.inning == viewModel.maxInnings && lastAnnouncedInning != viewModel.inning) {
            currentOnSpeak("最終回に入りました")
            haptics.vibratePattern(longArrayOf(0, 300, 100, 300), intArrayOf(0, 255, 0, 255))
            lastAnnouncedInning = viewModel.inning
        }
    }
}

@Composable
private fun UmpireVolumeKeyEffect(
    mainActivity: MainActivity?,
    viewModel: UmpireViewModel,
    haptics: UmpireHaptics,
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
                            handler.removeCallbacksAndMessages(null)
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
                            handler.removeCallbacksAndMessages(null)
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
                            handler.removeCallbacksAndMessages(null)
                            val currentClickCount = upClickCount
                            handler.postDelayed({
                                if (currentClickCount == 1) {
                                    currentHandleStrike()
                                } else if (currentClickCount >= 2) {
                                    currentHandleFoul()
                                }
                                upClickCount = 0
                            }, 250)
                        }
                    } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                        val duration = System.currentTimeMillis() - downKeyDownTime
                        if (duration < 600 && !isDownLongPressed) {
                            downClickCount++
                            handler.removeCallbacksAndMessages(null)
                            val currentClickCount = downClickCount
                            handler.postDelayed({
                                if (currentClickCount == 1) {
                                    currentHandleBall()
                                }
                                downClickCount = 0
                            }, 250)
                        }
                    }
                    true
                } else {
                    false
                }
            }
        }
        onDispose {
            handler.removeCallbacksAndMessages(null)
            mainActivity?.volumeKeyListener = null
        }
    }
}

private class UmpireHaptics(
    private val vibrator: Vibrator?,
    private val isEnabled: () -> Boolean
) {
    // ハプティクス（触覚フィードバック）関数群 (強度指定を明示化し、確実に強力な振動を発生させる)
    fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        if (!isEnabled()) return
        val vib = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(timings, -1)
        }
    }

    fun vibrateStrike() {
        // ストライク：非対称の2回振動（ピッ・ピィー：70ms振動 -> 80ms休止 -> 180ms振動）
        vibratePattern(longArrayOf(0, 70, 80, 180), intArrayOf(0, 255, 0, 255))
    }

    fun vibrateBall() {
        // ボール：等間隔の2回振動（ピピッ：100ms振動 -> 100ms休止 -> 100ms振動。元の動作パターン）
        vibratePattern(longArrayOf(0, 100, 100, 100), intArrayOf(0, 255, 0, 255))
    }

    fun vibrateFoul() {
        // ファウル：非対称の2回振動（ピィー・ピッ：220ms振動 -> 80ms休止 -> 70ms振動）
        vibratePattern(longArrayOf(0, 220, 80, 70), intArrayOf(0, 255, 0, 255))
    }

    fun vibrateOut() {
        // アウト：ブーブー（300ms振動、150ms休止、300ms振動。強度最大）
        vibratePattern(longArrayOf(0, 300, 150, 300), intArrayOf(0, 255, 0, 255))
    }

    fun vibrateNextBatter() {
        // 次打者：ピッ、ブー（100ms振動、100ms休止、300ms振動。強度最大）
        vibratePattern(longArrayOf(0, 100, 100, 300), intArrayOf(0, 255, 0, 255))
    }

    fun vibrateUndo() {
        // Undo：ピピピッ（80ms振動、80ms休止、80ms振動、80ms休止、80ms振動。強度最大）
        vibratePattern(longArrayOf(0, 80, 80, 80, 80, 80), intArrayOf(0, 255, 0, 255, 0, 255))
    }

    fun vibrateLimitWarning() {
        // 制限警告：ブーー、ブーー、ブーー（500ms振動、250ms休止、500ms振動、250ms休止、500ms振動。強度最大）
        vibratePattern(longArrayOf(0, 500, 250, 500, 250, 500), intArrayOf(0, 255, 0, 255, 0, 255))
    }
}
