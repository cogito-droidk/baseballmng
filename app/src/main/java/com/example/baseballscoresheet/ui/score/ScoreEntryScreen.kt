package com.example.baseballscoresheet.ui.score

import android.app.TimePickerDialog
import android.view.WindowManager
import android.widget.Toast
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
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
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

    // ローカルUI状態（ダイアログ・シート表示フラグ）
    var activePlaySheetRequest by remember { mutableStateOf<Pair<PlayCategory, String?>?>(null) }
    var activePlaySheetStartOnRunner by remember { mutableStateOf(false) }
    var activePlaySheetStartOnField by remember { mutableStateOf(false) }
    fun openPlaySheet(category: PlayCategory, detail: String?, startOnRunnerStep: Boolean = false, startOnFieldStep: Boolean = false) {
        activePlaySheetStartOnRunner = startOnRunnerStep
        activePlaySheetStartOnField = startOnFieldStep
        activePlaySheetRequest = category to detail
    }
    var showStrikeoutDialog by rememberSaveable { mutableStateOf(false) }
    var showYouthQuickPlaySheet by rememberSaveable { mutableStateOf(false) }
    var showRunnerEventSheet by rememberSaveable { mutableStateOf(false) }
    var pendingRunnerSheetRecordCount by remember { mutableStateOf<Int?>(null) }
    var runnerEventInitialBase by rememberSaveable { mutableStateOf<Int?>(null) }
    var runnerEventContext by rememberSaveable { mutableStateOf(RunnerEventContext.GENERAL) }
    var runnerEventInitialName by rememberSaveable { mutableStateOf<String?>(null) }
    var showPickoffDialog by rememberSaveable { mutableStateOf(false) }
    var showHistorySheet by rememberSaveable { mutableStateOf(false) }
    var historyFilterMode by rememberSaveable { mutableIntStateOf(0) } // 0: 結果のみ, 1: 全投球, 2: 要確認のみ
    var historyViewMode by rememberSaveable { mutableIntStateOf(0) } // 0: マトリクス, 1: リスト
    var historyMatrixIsTop by rememberSaveable { mutableStateOf(true) }
    var matrixCellRecordsToPick by remember { mutableStateOf<List<PitchRecord>>(emptyList()) }
    var editingPlayRecord by remember { mutableStateOf<PitchRecord?>(null) }
    var showLiveSheetDialog by rememberSaveable { mutableStateOf(false) }
    var showFlickGuideDialog by rememberSaveable { mutableStateOf(false) }
    var showOverflowMenu by rememberSaveable { mutableStateOf(false) }
    var showLocalSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showFinishGameConfirm by rememberSaveable { mutableStateOf(false) }
    var showChangeConfirm by rememberSaveable { mutableStateOf(false) }
    var showTieBreakerDialog by rememberSaveable { mutableStateOf(false) }
    var showRosterEditDialog by rememberSaveable { mutableStateOf(false) }

    // 選手編集・交代用ダイアログ状態
    var editingPlayerTarget by remember { mutableStateOf<Pair<Player, String>?>(null) }
    var showSubstitutionMenuSheet by rememberSaveable { mutableStateOf(false) }
    var showQuickPitcherSelect by rememberSaveable { mutableStateOf(false) }
    var showQuickBatterSelect by rememberSaveable { mutableStateOf(false) }
    var quickRunnerSelectBase by rememberSaveable { mutableStateOf<Int?>(null) }

    // 試合ローカルルール・時間制限設定
    var maxInnings by rememberSaveable { mutableIntStateOf(7) }
    var durationMinutes by rememberSaveable { mutableIntStateOf(90) }
    var changeRule5RunsEnabled by rememberSaveable { mutableStateOf(false) }
    var pitchLimitWarning by rememberSaveable { mutableIntStateOf(60) }
    var pitchLimitMax by rememberSaveable { mutableIntStateOf(70) }
    var lastAnnouncedPitchLimitPlayerId by rememberSaveable { mutableLongStateOf(-1L) }
    var remainingMinutes by remember { mutableStateOf<Int?>(null) }
    var showWalkoffDialog by rememberSaveable { mutableStateOf(false) }
    var walkoffDismissed by rememberSaveable { mutableStateOf(false) }

    // 投球数上限アラート
    val currentPitcherId = state.currentPitcher?.id ?: -1L
    val currentPitchCount = state.currentPitcherStats?.pitchCount ?: 0
    LaunchedEffect(currentPitchCount, currentPitcherId, pitchLimitMax) {
        if (currentPitcherId > 0L && currentPitchCount >= pitchLimitMax && lastAnnouncedPitchLimitPlayerId != currentPitcherId) {
            Toast.makeText(
                context,
                "${state.currentPitcher?.name ?: "投手"}の球数が上限（$pitchLimitMax 球）に達しました",
                Toast.LENGTH_LONG
            ).show()
            lastAnnouncedPitchLimitPlayerId = currentPitcherId
        }
    }

    // サヨナラ勝ち検知
    val live = state.liveState
    LaunchedEffect(live.homeTotalRuns, live.visitorTotalRuns, live.inning, live.isTop, maxInnings) {
        if (!live.isTop && live.inning >= maxInnings && live.homeTotalRuns > live.visitorTotalRuns && !walkoffDismissed && state.game != null) {
            showWalkoffDialog = true
        }
    }

    // 試合終了予定時刻から残り時間を30秒ごとに再計算
    val endTimeValue = state.game?.endTime ?: ""
    LaunchedEffect(endTimeValue) {
        if (endTimeValue.isBlank()) {
            remainingMinutes = null
        } else {
            while (true) {
                val cal = Calendar.getInstance()
                val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                remainingMinutes = ScoreStatsUtils.calculateRemainingMinutes(endTimeValue, nowMinutes)
                delay(30_000L)
            }
        }
    }

    var showExitConfirmDialog by remember { mutableStateOf(false) }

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

    val game = state.game!!
    val visitorAbbr = state.visitorTeam?.abbreviation?.take(5) ?: state.visitorTeam?.name?.take(5) ?: "先攻"
    val homeAbbr = state.homeTeam?.abbreviation?.take(5) ?: state.homeTeam?.name?.take(5) ?: "後攻"

    val currentHalfScore = if (live.isTop) {
        live.visitorInningScores.getOrNull(live.inning - 1) ?: 0
    } else {
        live.homeInningScores.getOrNull(live.inning - 1) ?: 0
    }
    val is5RunsReached = changeRule5RunsEnabled && currentHalfScore >= 5

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr",
                        style = MaterialTheme.typography.titleMedium,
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
                                historyViewMode = 1
                                historyFilterMode = 2
                                showHistorySheet = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .height(34.dp)
                        ) {
                            Text(
                                text = "要確認 ${state.pendingRecords.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    ScoreInputModeChipDropdown(
                        currentMode = appSettings.scoreInputMode,
                        onSelectMode = { mode ->
                            scope.launch {
                                repository.updateScoreInputMode(mode)
                                Toast.makeText(context, "${mode.label}モードに切替", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.padding(end = 4.dp).height(34.dp)
                    )
                    IconButton(onClick = { showFlickGuideDialog = true }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "フリック・操作ガイド"
                        )
                    }
                    FilledTonalButton(
                        onClick = { showLiveSheetDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("シート", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "メニュー")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("守備配置・選手交代（守備側）") },
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToPositionEdit(live.isTop)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("登録選手の編集（先攻／後攻）") },
                                onClick = {
                                    showOverflowMenu = false
                                    showRosterEditDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ルール・球数制限設定") },
                                onClick = {
                                    showOverflowMenu = false
                                    showLocalSettingsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("タイブレーク開始（走者配置）") },
                                onClick = {
                                    showOverflowMenu = false
                                    showTieBreakerDialog = true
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
                                    showOverflowMenu = false
                                    showFinishGameConfirm = true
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
            ClampFontScale(maxFontScale = 1.15f) {
                // 1. 試合時間バー（開始〜終了時刻＋残り時間＋経過ゲージ）
                GameTimeBannerCard(
                    startTime = game.startTime,
                    endTime = game.endTime,
                    remainingMinutes = remainingMinutes,
                    durationMinutes = durationMinutes,
                    onClick = { showLocalSettingsDialog = true }
                )

                // 2. コンパクト電光掲示板 (R / H / E 付き・正確な 0 / - / X タイミング)
                CompactScoreboardCard(
                    visitorName = visitorAbbr,
                    homeName = homeAbbr,
                    live = live,
                    isGameFinished = game.isFinished
                )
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
            ClampFontScale(maxFontScale = 1.15f) {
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
                        if (p != null) editingPlayerTarget = p to "現在の投手" else showQuickPitcherSelect = true
                    },
                    onPitchLimitClick = { showLocalSettingsDialog = true },
                    onBatterClick = {
                        state.currentBatter?.let { editingPlayerTarget = it to "${state.currentBattingOrderNumber}番打者" }
                    },
                    onPinchHitClick = { showQuickBatterSelect = true }
                )
            }
        }

        val centerMainPanel: @Composable (Modifier) -> Unit = { panelModifier ->
            // 中段パネル（左：ランナー表示、右：記録履歴）
            ClampFontScale(maxFontScale = 1.15f) {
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
                                runnerEventInitialBase = base
                                runnerEventContext = RunnerEventContext.GENERAL
                                runnerEventInitialName = null
                                showRunnerEventSheet = true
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
                            historyFilterMode = 0
                            showHistorySheet = true
                        },
                        onUndo = {
                            vm.undoLastRecord()
                            Toast.makeText(context, "直前の記録を1つ戻しました", Toast.LENGTH_SHORT).show()
                        },
                        onRedo = {
                            vm.redoLastRecord()
                            Toast.makeText(context, "直前の記録をやり直しました", Toast.LENGTH_SHORT).show()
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
            ClampFontScale(maxFontScale = 1.15f) {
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
                                onClick = { showPickoffDialog = true },
                                shape = RoundedCornerShape(999.dp),
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp)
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
                            onClick = { vm.recordPitch("ボール") },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = com.example.baseballscoresheet.theme.ButtonBall,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        ) {
                            Text(
                                text = if (live.balls == 3) "ボール (四球)" else "● ボール",
                                fontSize = if (live.balls == 3) 12.sp else 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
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
                                if (isTwoStrikes) showStrikeoutDialog = true
                                else vm.recordPitch("ストライク")
                            },
                            onFlick = { dir ->
                                when (dir) {
                                    FlickDirection.UP -> {
                                        if (isTwoStrikes) {
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_CALLED, strikeoutDetail = "見逃し三振")
                                            Toast.makeText(context, "見逃し三振を記録しました", Toast.LENGTH_SHORT).show()
                                        } else {
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_CALLED)
                                        }
                                    }
                                    FlickDirection.DOWN -> {
                                        if (isTwoStrikes) {
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_SWING, strikeoutDetail = "空振り三振")
                                            Toast.makeText(context, "空振り三振を記録しました", Toast.LENGTH_SHORT).show()
                                        } else {
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_SWING)
                                        }
                                    }
                                    FlickDirection.RIGHT -> {
                                        if (isTwoStrikes) {
                                            vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_SWING, strikeoutDetail = "空振り三振")
                                            Toast.makeText(context, "バント空振り三振を記録しました", Toast.LENGTH_SHORT).show()
                                        } else {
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
                            onTap = { vm.recordPitch("ファウル") },
                            onFlick = { dir ->
                                if (dir == FlickDirection.UP) {
                                    if (isTwoStrikes) {
                                        vm.recordPitch("ストライク", pitchSubType = PitchRecord.PITCH_SUB_BUNT_FOUL, strikeoutDetail = "スリーバント失敗")
                                        Toast.makeText(context, "スリーバント失敗を記録しました", Toast.LENGTH_SHORT).show()
                                    } else {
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
                    hint = "4方向フリック対応（?で説明）",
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
                            onTap = { openPlaySheet(PlayCategory.HIT, "単打") },
                            onFlick = { dir ->
                                val detail = when (dir) {
                                    FlickDirection.RIGHT -> "単打"
                                    FlickDirection.UP -> "二塁打"
                                    FlickDirection.LEFT -> "三塁打"
                                    FlickDirection.DOWN -> "本塁打"
                                    else -> "単打"
                                }
                                openPlaySheet(PlayCategory.HIT, detail, startOnFieldStep = true)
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
                            onTap = { openPlaySheet(PlayCategory.OUT, "ゴロ") },
                            onFlick = { dir ->
                                val detail = when (dir) {
                                    FlickDirection.DOWN -> "ゴロ"
                                    FlickDirection.UP -> "フライ"
                                    FlickDirection.RIGHT -> "ライナー"
                                    FlickDirection.LEFT -> if (canDoublePlay) "併殺打" else "ゴロ"
                                    else -> "ゴロ"
                                }
                                openPlaySheet(PlayCategory.OUT, detail, startOnFieldStep = true)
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
                            onTap = { openPlaySheet(PlayCategory.WALK_OTHER, "四球") },
                            onFlick = { dir ->
                                when (dir) {
                                    FlickDirection.RIGHT -> {
                                        vm.recordQuickWalkOrHbp("四球")
                                        Toast.makeText(context, "四球を記録しました", Toast.LENGTH_SHORT).show()
                                    }
                                    FlickDirection.LEFT -> {
                                        vm.recordQuickWalkOrHbp("死球")
                                        Toast.makeText(context, "死球を記録しました", Toast.LENGTH_SHORT).show()
                                    }
                                    FlickDirection.UP -> openPlaySheet(PlayCategory.WALK_OTHER, "エラー", startOnFieldStep = false)
                                    FlickDirection.DOWN -> if (canFieldersChoice) {
                                        openPlaySheet(PlayCategory.WALK_OTHER, "野選", startOnFieldStep = true)
                                    }
                                    else -> openPlaySheet(PlayCategory.WALK_OTHER, "四球")
                                }
                            },
                            modifier = Modifier.weight(1f).height(mainBtnH)
                        )
                    }
                }

                // ── サブ操作バー：走塁・試合クイック / 特殊・少年 / 交代 / 攻守交代 ──
                val subBarHeight = if (isCompact) 42.dp else 46.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ContextualQuickFlickButton(
                        hasRunners = state.hasRunners,
                        onOpenRunnerEvent = { initialEvent ->
                            runnerEventInitialBase = null
                            runnerEventContext = RunnerEventContext.GENERAL
                            runnerEventInitialName = initialEvent
                            showRunnerEventSheet = true
                        },
                        onOpenPickoff = { showPickoffDialog = true },
                        onOpenLiveSheet = { showLiveSheetDialog = true },
                        onOpenPitcherChange = { showQuickPitcherSelect = true },
                        onOpenPinchHitter = { showQuickBatterSelect = true },
                        onUndo = {
                            vm.undoLastRecord()
                            Toast.makeText(context, "直前の記録を1つ戻しました", Toast.LENGTH_SHORT).show()
                        },
                        onOpenHistory = {
                            historyFilterMode = 0
                            showHistorySheet = true
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(subBarHeight)
                    )

                    val neutralSubButtonBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    val neutralSubButtonColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = { showYouthQuickPlaySheet = true },
                        colors = neutralSubButtonColors,
                        border = neutralSubButtonBorder,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(subBarHeight)
                    ) {
                        Text("特殊・少年", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = { showSubstitutionMenuSheet = true },
                        colors = neutralSubButtonColors,
                        border = neutralSubButtonBorder,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(0.75f)
                            .height(subBarHeight)
                    ) {
                        Text("交代", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = { showChangeConfirm = true },
                        colors = if (is5RunsReached) {
                            ButtonDefaults.buttonColors(
                                containerColor = com.example.baseballscoresheet.theme.PitchWarningOrange,
                                contentColor = Color.White
                            )
                        } else {
                            neutralSubButtonColors
                        },
                        border = if (is5RunsReached) null else neutralSubButtonBorder,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(subBarHeight)
                    ) {
                        Text(
                            text = if (is5RunsReached) "5点交代" else "攻守交代",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            }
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
        }
    }

    // ── ボトムシート：打撃結果＆送球つなぎ ──
    activePlaySheetRequest?.let { (cat, initialDetail) ->
        PlayResultBottomSheet(
            initialCategory = cat,
            initialDetail = initialDetail,
            startOnRunnerStep = activePlaySheetStartOnRunner,
            startOnFieldStep = activePlaySheetStartOnField,
            scoreInputMode = appSettings.scoreInputMode,
            outs = live.outs,
            batterName = state.currentBatter?.name ?: "${state.currentBattingOrderNumber}番打者",
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            onDismiss = { activePlaySheetRequest = null },
            onConfirm = { input ->
                vm.recordPlayResult(input)
                activePlaySheetRequest = null
            },
            onConfirmAndContinueRunner = { input ->
                pendingRunnerSheetRecordCount = state.pitchRecords.size
                vm.recordPlayResult(input)
                activePlaySheetRequest = null
                runnerEventInitialBase = null
                runnerEventContext = resolveRunnerEventContextForPlay(input.detail)
                runnerEventInitialName = null
            }
        )
    }

    LaunchedEffect(pendingRunnerSheetRecordCount, state.pitchRecords.size, state.hasRunners) {
        val pendingCount = pendingRunnerSheetRecordCount ?: return@LaunchedEffect
        if (state.pitchRecords.size > pendingCount) {
            pendingRunnerSheetRecordCount = null
            if (state.hasRunners) {
                showRunnerEventSheet = true
            }
        }
    }

    // ── ダイアログ：フリック・一筆書き操作ガイド ──
    if (showFlickGuideDialog) {
        FlickOperationGuideDialog(
            onDismiss = { showFlickGuideDialog = false }
        )
    }

    // ── ダイアログ：牽制記録 ──
    if (showPickoffDialog) {
        val runnersList = listOfNotNull(
            state.runner1Player?.let { 1 to it },
            state.runner2Player?.let { 2 to it },
            state.runner3Player?.let { 3 to it }
        )
        AppFormBottomSheet(
            title = "牽制を記録",
            onDismiss = { showPickoffDialog = false },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "牽制先の塁を選択してください（セーフ時は球数に含まれず、スコアシートに「ケ」が記録されます）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                runnersList.forEach { (base, runner) ->
                    Button(
                        onClick = {
                            vm.recordPickoffAttempt(base)
                            showPickoffDialog = false
                            Toast.makeText(context, "${base}塁へ牽制（セーフ）を記録しました", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${base}塁へ牽制（${runner.name}・セーフ）")
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OutlinedButton(
                    onClick = {
                        showPickoffDialog = false
                        runnerEventInitialBase = runnersList.firstOrNull()?.first
                        runnerEventContext = RunnerEventContext.PICKOFF
                        runnerEventInitialName = "牽制死"
                        showRunnerEventSheet = true
                    },
                    enabled = runnersList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("牽制死を記録")
                }
                OutlinedButton(
                    onClick = {
                        showPickoffDialog = false
                        runnerEventInitialBase = runnersList.firstOrNull()?.first
                        runnerEventContext = RunnerEventContext.PICKOFF
                        runnerEventInitialName = "けん制悪送球"
                        showRunnerEventSheet = true
                    },
                    enabled = runnersList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("けん制悪送球・捕球ミス（E1 / E3等）")
                }
            }
        }
    }

    // ── ボトムシート：走塁・盗塁イベント ──
    if (showRunnerEventSheet) {
        RunnerEventBottomSheet(
            outs = live.outs,
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            initialSelectedBase = runnerEventInitialBase,
            context = runnerEventContext,
            initialEventName = runnerEventInitialName,
            currentBalls = live.balls,
            currentStrikes = live.strikes,
            onDismiss = { showRunnerEventSheet = false },
            onConfirm = { input ->
                vm.recordRunnerEvent(input)
                showRunnerEventSheet = false
            },
            onConfirmAndContinue = { input ->
                vm.recordRunnerEvent(input)
                runnerEventInitialBase = null
                runnerEventContext = RunnerEventContext.AFTER_BATTED_PLAY
                runnerEventInitialName = null
            },
            onRequestPinchRunner = { base ->
                quickRunnerSelectBase = base
            },
            previousBattingOrder = ScoreInputAssist.previousAtBatOrder(
                records = state.pitchRecords,
                inning = live.inning,
                isTop = live.isTop,
                currentAtBatPitchCount = live.currentAtBatPitchCount
            ),
            currentBattingOrder = state.currentBattingOrderNumber
        )
    }

    // ── ボトムシート：スコア履歴・修正（マトリクス＆リスト切替） ──
    if (showHistorySheet) {
        LaunchedEffect(showHistorySheet) {
            historyMatrixIsTop = live.isTop
        }
        val historySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = historySheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            val pendingCount = state.pendingRecords.size
            val resultOnlyRecords = remember(state.pitchRecords) {
                state.pitchRecords.filter { rec ->
                    val evType = GameStateReducer.resolveEventType(rec)
                    when (evType) {
                        PitchRecord.EVENT_AT_BAT, PitchRecord.EVENT_RUNNER -> true
                        PitchRecord.EVENT_SUBSTITUTION -> rec.playResultDetail != "投手交代"
                        PitchRecord.EVENT_PITCH -> !rec.playResultDetail.isNullOrBlank()
                        else -> false
                    }
                }
            }
            val displayedRecords = remember(state.pitchRecords, resultOnlyRecords, historyFilterMode) {
                val base = when (historyFilterMode) {
                    0 -> resultOnlyRecords
                    2 -> state.pendingRecords
                    else -> state.pitchRecords
                }
                base.sortedByDescending { it.id }.take(80)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "スコア内容修正（${live.inning}回${if (live.isTop) "表" else "裏"}・全${state.pitchRecords.size}件）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "マトリクスのセル、または履歴行をタップすると打撃結果・送球経路を修正できます",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = historyViewMode == 0,
                        onClick = { historyViewMode = 0 },
                        label = { Text("マトリクス") }
                    )
                    FilterChip(
                        selected = historyViewMode == 1,
                        onClick = { historyViewMode = 1 },
                        label = {
                            Text(if (pendingCount > 0) "試合記録履歴 (要確認$pendingCount)" else "試合記録履歴")
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))

                if (historyViewMode == 0) {
                    ScoreEditMatrixSection(
                        state = state,
                        isTop = historyMatrixIsTop,
                        onIsTopChanged = { historyMatrixIsTop = it },
                        onSelectCellRecords = { records ->
                            if (records.size == 1) {
                                editingPlayRecord = records.first()
                            } else if (records.size > 1) {
                                matrixCellRecordsToPick = records
                            }
                        }
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = historyFilterMode == 0,
                            onClick = { historyFilterMode = 0 },
                            label = { Text("結果のみ (${resultOnlyRecords.size})") }
                        )
                        FilterChip(
                            selected = historyFilterMode == 1,
                            onClick = { historyFilterMode = 1 },
                            label = { Text("全投球 (${state.pitchRecords.size})") }
                        )
                        FilterChip(
                            selected = historyFilterMode == 2,
                            onClick = { historyFilterMode = 2 },
                            label = { Text("要確認 ($pendingCount)") }
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (displayedRecords.isEmpty()) {
                        Text(
                            text = if (historyFilterMode == 2) "要確認（保留中）のプレイはありません" else "まだ記録がありません",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        // 表ヘッダー（回・結果｜打者｜球｜内容）
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "回/結果",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(74.dp)
                                )
                                Text(
                                    text = "打者",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "球",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(30.dp)
                                )
                                Text(
                                    text = "内容",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1.3f)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                displayedRecords.forEachIndexed { idx, record ->
                                    val evType = GameStateReducer.resolveEventType(record)
                                    val badge = ScoreStatsUtils.formatPlayLogBadge(record)
                                    val inningLabel = "${record.inning}${if (record.isTop) "表" else "裏"}"
                                    val batterName = state.allPlayers.find { it.id == record.batterId }?.name ?: "-"
                                    val orderPrefix = record.battingOrder?.takeIf { it > 0 }?.let { "${it}番 " } ?: ""
                                    val pitchText = if (record.pitchNumberInAtBat > 0) "${record.pitchNumberInAtBat}" else "-"
                                    val isEditable = evType != PitchRecord.EVENT_INNING_CHANGE && evType != PitchRecord.EVENT_SUBSTITUTION
                                    val contentText = when (evType) {
                                        PitchRecord.EVENT_INNING_CHANGE -> "攻守交代"
                                        PitchRecord.EVENT_SUBSTITUTION -> formatSubstitutionSummary(record, state.allPlayers)
                                        PitchRecord.EVENT_RUNNER -> {
                                            val runs = if (record.runsScored > 0) " +${record.runsScored}点" else ""
                                            "${record.playResultDetail ?: "走塁"}$runs"
                                        }
                                        PitchRecord.EVENT_AT_BAT -> {
                                            val seq = record.playSequence?.let { " ($it)" } ?: ""
                                            val runs = if (record.runsScored > 0) " +${record.runsScored}点" else ""
                                            "${record.playResultDetail ?: "打撃"}$seq$runs"
                                        }
                                        else -> {
                                            val sub = when (record.pitchSubType) {
                                                PitchRecord.PITCH_SUB_SWING -> "(空振)"
                                                PitchRecord.PITCH_SUB_CALLED -> "(見逃)"
                                                else -> ""
                                            }
                                            val detail = record.playResultDetail?.let { "→$it" } ?: ""
                                            "${record.pitchResult}$sub$detail"
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (record.isPending) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                                                else Color.Transparent
                                            )
                                            .then(if (isEditable) Modifier.clickable { editingPlayRecord = record } else Modifier)
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        if (evType == PitchRecord.EVENT_SUBSTITUTION || evType == PitchRecord.EVENT_INNING_CHANGE) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = inningLabel,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.width(26.dp)
                                                )
                                                if (badge != null) {
                                                    val (bgColor, fgColor) = resolvePowerProBadgeColors(badge.category)
                                                    Surface(shape = RoundedCornerShape(4.dp), color = bgColor) {
                                                        Text(
                                                            text = badge.label,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = fgColor,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = contentText,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.width(74.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Text(
                                                        text = inningLabel,
                                                        fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.width(24.dp)
                                                    )
                                                    if (badge != null) {
                                                        val (bgColor, fgColor) = resolvePowerProBadgeColors(badge.category)
                                                        Surface(shape = RoundedCornerShape(4.dp), color = bgColor) {
                                                            Text(
                                                                text = badge.label,
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = fgColor,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    } else {
                                                        Text(
                                                            text = record.pitchResult.take(2),
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "$orderPrefix$batterName",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = pitchText,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.width(30.dp)
                                                )
                                                Row(
                                                    modifier = Modifier.weight(1.3f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = contentText,
                                                        fontSize = 11.sp,
                                                        fontWeight = if (record.isPending) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (record.isPending) {
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.tertiary,
                                                            shape = RoundedCornerShape(4.dp),
                                                            modifier = Modifier.padding(start = 4.dp)
                                                        ) {
                                                            Text(
                                                                text = "要",
                                                                fontSize = 9.sp,
                                                                color = MaterialTheme.colorScheme.onTertiary,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (record.memo.isNotBlank() && evType != PitchRecord.EVENT_SUBSTITUTION) {
                                            Text(
                                                text = "メモ: ${record.memo}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(top = 2.dp)
                                            )
                                        }
                                    }
                                    if (idx < displayedRecords.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (matrixCellRecordsToPick.isNotEmpty()) {
        AppFormBottomSheet(
            title = "修正する記録を選択",
            onDismiss = { matrixCellRecordsToPick = emptyList() },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                matrixCellRecordsToPick.forEach { rec ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingPlayRecord = rec
                                matrixCellRecordsToPick = emptyList()
                            }
                    ) {
                        Text(
                            text = formatRecordSummary(rec, state.allPlayers, includeInning = true),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    // ── ダイアログ：記録済みプレイの打撃結果・送球経路・メモ・保留状態を後から修正 ──
    editingPlayRecord?.let { targetRecord ->
        EditPlayRecordDialog(
            record = targetRecord,
            summaryText = formatRecordSummary(targetRecord, state.allPlayers, includeInning = true),
            onDismiss = { editingPlayRecord = null },
            onSave = { fielders, newMemo, stillPending, newRunnerDetail, newPlayDetail ->
                vm.updatePitchRecordDetails(
                    record = targetRecord,
                    selectedFielders = fielders,
                    memo = newMemo,
                    isPending = stillPending,
                    newRunnerEventDetail = newRunnerDetail,
                    newPlayResultDetail = newPlayDetail
                )
                editingPlayRecord = null
                Toast.makeText(
                    context,
                    if (stillPending) "プレイ内容を更新しました（要確認のまま）" else "プレイ内容を更新しました",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // ── ダイアログ：試合中リアルタイム早稲田式スコアシート確認 ──
    if (showLiveSheetDialog) {
        LiveScoreSheetPreviewDialog(
            state = state,
            onDismiss = { showLiveSheetDialog = false }
        )
    }

    // ── ダイアログ：3つ目のストライク（三振種別） ──
    if (showYouthQuickPlaySheet) {
        YouthQuickPlaySheet(
            outs = live.outs,
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            onDismiss = { showYouthQuickPlaySheet = false },
            onDroppedThirdStrikeSafe = {
                vm.recordQuickDroppedThirdStrike(isSafe = true)
                Toast.makeText(context, "振り逃げ（セーフ）を記録しました", Toast.LENGTH_SHORT).show()
            },
            onDroppedThirdStrikeOut = {
                vm.recordQuickDroppedThirdStrike(isSafe = false)
                Toast.makeText(context, "振り逃げ（アウト）を記録しました", Toast.LENGTH_SHORT).show()
            },
            onIntentionalWalk = {
                vm.recordQuickIntentionalWalk()
                Toast.makeText(context, "申告敬遠（0球）を記録しました", Toast.LENGTH_SHORT).show()
            },
            onGroundRuleDouble = {
                vm.recordQuickGroundRuleDouble()
                Toast.makeText(context, "エンタイトル二塁打を記録しました", Toast.LENGTH_SHORT).show()
            },
            onInfieldFly = {
                vm.recordQuickInfieldFly()
                Toast.makeText(context, "インフィールドフライを記録しました", Toast.LENGTH_SHORT).show()
            },
            onCatcherInterference = {
                vm.recordQuickCatcherInterference()
                Toast.makeText(context, "打撃妨害を記録しました", Toast.LENGTH_SHORT).show()
            },
            onAppealOut = { base ->
                vm.recordQuickAppealOut(base)
                Toast.makeText(context, "${base}塁走者の離塁アウトを記録しました", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showStrikeoutDialog) {
        val canUncaught = live.outs == 2 || live.runner1 == null
        StrikeoutDecisionBottomSheet(
            canUncaught = canUncaught,
            hasRunners = state.hasRunners,
            onSelectStrikeout = { detail, subType ->
                val isUncaught = detail == "振り逃げ(セーフ)" || detail == "振り逃げ(アウト)"
                if (isUncaught && state.hasRunners) {
                    showStrikeoutDialog = false
                    val cat = if (detail == "振り逃げ(セーフ)") PlayCategory.WALK_OTHER else PlayCategory.OUT
                    openPlaySheet(cat, detail, startOnRunnerStep = true)
                } else {
                    vm.recordPitch("ストライク", pitchSubType = subType, strikeoutDetail = detail)
                    showStrikeoutDialog = false
                }
            },
            onOpenDetailSheet = {
                showStrikeoutDialog = false
                openPlaySheet(PlayCategory.OUT, "空振り三振")
            },
            onDismiss = { showStrikeoutDialog = false }
        )
    }

    // ── ダイアログ：オンザフライ選手編集（名前・背番号のみ） ──
    editingPlayerTarget?.let { (player, roleTitle) ->
        QuickPlayerEditDialog(
            player = player,
            roleTitle = roleTitle,
            onDismiss = { editingPlayerTarget = null },
            onSave = { newName, newNum ->
                vm.quickEditPlayer(player, newName, newNum, null)
                editingPlayerTarget = null
                Toast.makeText(context, "選手情報を更新しました", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ── ボトムシート：統合選手交代メニュー（下部「守備・交代」から開く） ──
    if (showSubstitutionMenuSheet) {
        val attackTeamName = (if (live.isTop) state.visitorTeam else state.homeTeam)?.name ?: "攻撃側"
        val defenseTeamName = (if (live.isTop) state.homeTeam else state.visitorTeam)?.name ?: "守備側"
        SubstitutionMenuBottomSheet(
            inning = live.inning,
            isTop = live.isTop,
            attackTeamName = attackTeamName,
            defenseTeamName = defenseTeamName,
            currentBattingOrder = state.currentBattingOrderNumber,
            currentBatter = state.currentBatter,
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            currentPitcher = state.currentPitcher,
            onSelectPinchHitter = { showQuickBatterSelect = true },
            onSelectPinchRunner = { base -> quickRunnerSelectBase = base },
            onSelectPitcherChange = { showQuickPitcherSelect = true },
            onOpenDefensePositionEdit = { onNavigateToPositionEdit(live.isTop) },
            onDismiss = { showSubstitutionMenuSheet = false }
        )
    }

    // ── ダイアログ：試合中の登録選手一覧編集（先攻・後攻／相手チーム対応） ──
    if (showRosterEditDialog) {
        GameRosterEditDialog(
            visitorTeam = state.visitorTeam,
            homeTeam = state.homeTeam,
            visitorPlayers = state.gameRosterForTeam(game.visitorTeamId),
            homePlayers = state.gameRosterForTeam(game.homeTeamId),
            lineups = state.lineups,
            initialSelectVisitor = !live.isTop,
            onUpdatePlayer = { p, newName, newNum ->
                vm.updateTeamPlayer(p, newName, newNum)
                Toast.makeText(context, "選手情報を更新しました", Toast.LENGTH_SHORT).show()
            },
            onAddBenchPlayer = { teamId, name, num, isTemp ->
                vm.addBenchPlayerForTeam(teamId, name, num, isTemp)
                Toast.makeText(context, "控え選手を追加しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showRosterEditDialog = false }
        )
    }

    // ── ダイアログ：投手交代（相手チームの控え選手追加にも対応！） ──
    if (showQuickPitcherSelect) {
        val defenseTeamId = if (live.isTop) game.homeTeamId else game.visitorTeamId
        val defenseTeam = if (live.isTop) state.homeTeam else state.visitorTeam
        val (baseCandidates, reentryCandidates) = state.pitcherCandidatesForTeam(defenseTeamId)
            .partition { it.second != "交代済" }

        SubstituteWithQuickAddDialog(
            title = "ピッチャー交代（${defenseTeam?.name ?: "守備側"}）",
            subtitle = state.currentPitcher?.let { "現在の投手：${it.name}" },
            candidates = baseCandidates,
            reentryCandidates = reentryCandidates,
            emptyMessage = "交代候補がいません。下から新しい控え選手を追加してそのまま登板できます。",
            addActionLabel = "新しい投手を追加して交代",
            onSelectCandidate = { p ->
                vm.substitutePitcher(p.id)
                showQuickPitcherSelect = false
                Toast.makeText(context, "${p.name}に投手交代しました", Toast.LENGTH_SHORT).show()
            },
            onAddAndSubstitute = { name, num ->
                vm.addPlayerAndSubstitute(
                    teamId = defenseTeamId,
                    name = name,
                    uniformNumber = num,
                    substituteRole = "PITCHER",
                    isTemporaryTeam = defenseTeam?.isMyTeam != true
                )
                showQuickPitcherSelect = false
                Toast.makeText(context, "新しい投手を追加して交代しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showQuickPitcherSelect = false }
        )
    }

    // ── ダイアログ：代打起用（相手チームの控え選手追加にも対応！） ──
    if (showQuickBatterSelect) {
        val attackTeamId = if (live.isTop) game.visitorTeamId else game.homeTeamId
        val attackTeam = if (live.isTop) state.visitorTeam else state.homeTeam
        val (baseCandidates, reentryCandidates) = state.benchCandidatesForTeam(attackTeamId)
            .partition { it.second != "交代済" }

        SubstituteWithQuickAddDialog(
            title = "代打の起用（${state.currentBattingOrderNumber}番）",
            subtitle = "交代対象：${state.currentBattingOrderNumber}番 ${state.currentBatter?.name ?: "打者"}",
            candidates = baseCandidates,
            reentryCandidates = reentryCandidates,
            emptyMessage = "控え選手が未登録です。下から新しい選手を追加してそのまま代打起用できます。",
            addActionLabel = "新しい選手を追加して代打起用",
            onSelectCandidate = { p ->
                vm.substituteBatter(p.id)
                showQuickBatterSelect = false
                Toast.makeText(context, "代打：${p.name}を起用しました", Toast.LENGTH_SHORT).show()
            },
            onAddAndSubstitute = { name, num ->
                vm.addPlayerAndSubstitute(
                    teamId = attackTeamId,
                    name = name,
                    uniformNumber = num,
                    substituteRole = "BATTER",
                    isTemporaryTeam = attackTeam?.isMyTeam != true
                )
                showQuickBatterSelect = false
                Toast.makeText(context, "新しい選手を代打に起用しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showQuickBatterSelect = false }
        )
    }

    // ── ダイアログ：代走起用（相手チームの控え選手追加にも対応！） ──
    quickRunnerSelectBase?.let { base ->
        val attackTeamId = if (live.isTop) game.visitorTeamId else game.homeTeamId
        val attackTeam = if (live.isTop) state.visitorTeam else state.homeTeam
        val (baseCandidates, reentryCandidates) = state.benchCandidatesForTeam(attackTeamId)
            .partition { it.second != "交代済" }
        val targetRunner = when (base) {
            1 -> state.runner1Player
            2 -> state.runner2Player
            3 -> state.runner3Player
            else -> null
        }

        SubstituteWithQuickAddDialog(
            title = "${base}塁走者の代走起用",
            subtitle = targetRunner?.let { "交代対象：${base}塁 ${it.name}" },
            candidates = baseCandidates,
            reentryCandidates = reentryCandidates,
            emptyMessage = "控え選手が未登録です。下から新しい選手を追加してそのまま代走起用できます。",
            addActionLabel = "新しい選手を追加して代走起用",
            onSelectCandidate = { p ->
                vm.substituteRunner(base, p.id)
                quickRunnerSelectBase = null
                Toast.makeText(context, "代走：${p.name}を起用しました", Toast.LENGTH_SHORT).show()
            },
            onAddAndSubstitute = { name, num ->
                vm.addPlayerAndSubstitute(
                    teamId = attackTeamId,
                    name = name,
                    uniformNumber = num,
                    substituteRole = "RUNNER_$base",
                    isTemporaryTeam = attackTeam?.isMyTeam != true
                )
                quickRunnerSelectBase = null
                Toast.makeText(context, "新しい選手を代走に起用しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { quickRunnerSelectBase = null }
        )
    }

    // ── 確認ダイアログ：攻守交代 ──
    if (showChangeConfirm) {
        AlertDialog(
            onDismissRequest = { showChangeConfirm = false },
            title = { Text(if (is5RunsReached) "5点チェンジを行いますか？" else "攻守交代を行いますか？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("現在の攻撃（${live.inning}回${if (live.isTop) "表" else "裏"}）を終了し、次の攻撃へ移ります。")
                    OutlinedButton(
                        onClick = {
                            showChangeConfirm = false
                            showTieBreakerDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("タイブレーク走者を配置する")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.recordManualChange()
                    showChangeConfirm = false
                }) {
                    Text("攻守交代")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangeConfirm = false }) { Text("キャンセル") }
            }
        )
    }

    // ── ダイアログ：タイブレーク開始（走者配置） ──
    if (showTieBreakerDialog) {
        AlertDialog(
            onDismissRequest = { showTieBreakerDialog = false },
            title = { Text("タイブレーク開始（走者配置）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${live.inning}回${if (live.isTop) "表" else "裏"}のタイブレーク配置を選択してください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TieBreakerMode.entries.forEach { mode ->
                        OutlinedButton(
                            onClick = {
                                vm.startTieBreaker(mode)
                                showTieBreakerDialog = false
                                Toast.makeText(context, "タイブレーク（${mode.memoLabel}）を配置しました", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTieBreakerDialog = false }) { Text("キャンセル") }
            }
        )
    }

    // ── 確認ダイアログ：試合終了 ──
    if (showFinishGameConfirm) {
        var selectedEndReason by remember(game?.endReason) { mutableStateOf(game?.endReason.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showFinishGameConfirm = false },
            title = { Text("試合を終了しますか？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("現在のスコア（$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr）で試合を確定し、スコアシート詳細画面へ移動します。")
                    Text(
                        text = "終了種別（任意）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Game.END_REASON_OPTIONS.forEach { (value, label) ->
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
                    onClick = {
                        showFinishGameConfirm = false
                        vm.finishGame(endReason = selectedEndReason) { onGameFinished(gameId) }
                    }
                ) {
                    Text("試合終了", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishGameConfirm = false }) { Text("キャンセル") }
            }
        )
    }

    // ── サヨナラ勝ち検知ダイアログ ──
    if (showWalkoffDialog) {
        AlertDialog(
            onDismissRequest = {
                showWalkoffDialog = false
                walkoffDismissed = true
            },
            title = { Text("サヨナラゲームセット") },
            text = {
                Text("${live.inning}回裏、後攻チームが勝ち越しました（$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr）。試合を終了しますか？")
            },
            confirmButton = {
                TextButton(onClick = {
                    showWalkoffDialog = false
                    vm.finishGame { onGameFinished(gameId) }
                }) {
                    Text("試合終了にする")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showWalkoffDialog = false
                    walkoffDismissed = true
                }) {
                    Text("記録を続ける")
                }
            }
        )
    }

    // ── ルール・球数制限・試合時間設定ダイアログ ──
    if (showLocalSettingsDialog) {
        var expandedPreset by remember { mutableStateOf(false) }
        AppFormBottomSheet(
            title = "試合時間・ルール設定",
            onDismiss = { showLocalSettingsDialog = false },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.presets.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { expandedPreset = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("プリセットから一括設定")
                        }
                        DropdownMenu(expanded = expandedPreset, onDismissRequest = { expandedPreset = false }) {
                            state.presets.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text("${preset.name} (${preset.durationMinutes}分 / ${preset.maxInnings}回 / ${preset.pitchLimit2}球)") },
                                    onClick = {
                                        durationMinutes = preset.durationMinutes
                                        maxInnings = preset.maxInnings
                                        changeRule5RunsEnabled = preset.changeRuleText.contains("5点")
                                        pitchLimitWarning = preset.pitchLimit1
                                        pitchLimitMax = preset.pitchLimit2
                                        if (game.startTime.isNotBlank()) {
                                            ScoreStatsUtils.calculateEndTime(game.startTime, preset.durationMinutes)?.let { newEnd ->
                                                vm.updateGameTime(game.startTime, newEnd)
                                            }
                                        }
                                        expandedPreset = false
                                    }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("開始〜終了予定", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (game.startTime.isNotBlank() && game.endTime.isNotBlank()) {
                                "${game.startTime} 〜 ${game.endTime}"
                            } else {
                                "未設定"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val cal = Calendar.getInstance()
                            val startMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                            val startStr = ScoreStatsUtils.formatClockTime(startMin)
                            val endStr = ScoreStatsUtils.calculateEndTime(startStr, durationMinutes) ?: ""
                            vm.updateGameTime(startStr, endStr)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("今すぐ開始", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance()
                        val parsedStart = ScoreStatsUtils.parseClockTimeToMinutes(game.startTime)
                        val initHour = parsedStart?.div(60) ?: cal.get(Calendar.HOUR_OF_DAY)
                        val initMin = parsedStart?.rem(60) ?: cal.get(Calendar.MINUTE)
                        TimePickerDialog(context, { _, h, m ->
                            val startStr = ScoreStatsUtils.formatClockTime(h * 60 + m)
                            val endStr = ScoreStatsUtils.calculateEndTime(startStr, durationMinutes) ?: ""
                            vm.updateGameTime(startStr, endStr)
                        }, initHour, initMin, true).show()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (game.startTime.isNotBlank()) "開始時刻を変更 (${game.startTime})" else "開始時刻を手動選択",
                        fontSize = 12.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("試合制限時間", modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        if (durationMinutes > 10) {
                            durationMinutes -= 10
                            if (game.startTime.isNotBlank()) {
                                ScoreStatsUtils.calculateEndTime(game.startTime, durationMinutes)?.let { newEnd ->
                                    vm.updateGameTime(game.startTime, newEnd)
                                }
                            }
                        }
                    }) { Text("-", fontWeight = FontWeight.Bold) }
                    Text("${durationMinutes}分", fontWeight = FontWeight.Bold)
                    IconButton(onClick = {
                        durationMinutes += 10
                        if (game.startTime.isNotBlank()) {
                            ScoreStatsUtils.calculateEndTime(game.startTime, durationMinutes)?.let { newEnd ->
                                vm.updateGameTime(game.startTime, newEnd)
                            }
                        }
                    }) { Text("+", fontWeight = FontWeight.Bold) }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最大イニング数", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (maxInnings > 1) maxInnings-- }) { Text("-", fontWeight = FontWeight.Bold) }
                    Text("$maxInnings", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { maxInnings++ }) { Text("+", fontWeight = FontWeight.Bold) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("5点交代ルール", modifier = Modifier.weight(1f))
                    Switch(checked = changeRule5RunsEnabled, onCheckedChange = { changeRule5RunsEnabled = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("警告球数", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (pitchLimitWarning > 10) pitchLimitWarning -= 5 }) { Text("-", fontWeight = FontWeight.Bold) }
                    Text("$pitchLimitWarning", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { pitchLimitWarning += 5 }) { Text("+", fontWeight = FontWeight.Bold) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("上限球数", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (pitchLimitMax > 10) pitchLimitMax -= 5 }) { Text("-", fontWeight = FontWeight.Bold) }
                    Text("$pitchLimitMax", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { pitchLimitMax += 5 }) { Text("+", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
