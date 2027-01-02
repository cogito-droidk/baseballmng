package com.example.baseballscoresheet.ui.detail

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.TermHelpIconButton
import com.example.baseballscoresheet.ui.components.TermHelpTab
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import com.example.baseballscoresheet.ui.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.baseballscoresheet.theme.AppSpacing
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppWindowWidthClass
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.LocationNameField
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.ResponsiveWindowPolicy
import com.example.baseballscoresheet.ui.components.TimeInputField
import com.example.baseballscoresheet.ui.components.TournamentNameField
import com.example.baseballscoresheet.ui.score.BatterGameStats
import com.example.baseballscoresheet.ui.score.GameStateReducer
import com.example.baseballscoresheet.ui.score.PendingPlayBadge
import com.example.baseballscoresheet.ui.score.PendingPlayCheckBottomSheet
import com.example.baseballscoresheet.ui.score.PendingPlayEditDialog
import com.example.baseballscoresheet.ui.score.RetroactiveSnapshot
import com.example.baseballscoresheet.ui.score.RetroactiveSubstitutionEngine
import com.example.baseballscoresheet.ui.score.RetroactiveSubstitutionSheet
import com.example.baseballscoresheet.ui.score.TeamBoxStats
import com.example.baseballscoresheet.ui.score.countPendingPlays
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import com.example.baseballscoresheet.ui.share.ShareFullScreenDialogScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailScreen(
    repository: DataRepository,
    gameId: Long,
    onBackToHome: () -> Unit,
    onNavigateToHome: () -> Unit = onBackToHome,
    fromGameFinished: Boolean = false,
    onResumeScoreEntry: (Long) -> Unit = {},
    onResumeFastTranscribe: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val games by repository.games.collectAsState()
    val allLineups by repository.lineups.collectAsState()
    val rawPlayers by repository.players.collectAsState()
    val allSeasonPlayers by repository.seasonPlayers.collectAsState()
    val allPitchRecords by repository.pitchRecords.collectAsState()
    val allSubstitutions by repository.substitutions.collectAsState()
    val teams by repository.teams.collectAsState()
    val appSettings by repository.appSettings.collectAsState()

    val game = games.find { it.id == gameId }
    val lineups = allLineups.filter { it.gameId == gameId }
    val allPlayers = remember(rawPlayers, lineups, game?.seasonId, allSeasonPlayers) {
        val lineupMap = lineups.associateBy { it.playerId }
        val spMap = game?.seasonId?.let { sid ->
            allSeasonPlayers.filter { it.seasonId == sid }.associateBy { it.playerId }
        } ?: emptyMap()
        rawPlayers.map { p ->
            p.withLineupUniform(lineupMap[p.id], spMap[p.id])
        }
    }
    val pitchRecords = allPitchRecords.filter { it.gameId == gameId }.sortedBy { it.id }
    val substitutions = allSubstitutions.filter { it.gameId == gameId }.sortedBy { it.id }

    BackHandler {
        if (fromGameFinished) onNavigateToHome() else onBackToHome()
    }

    if (game == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("試合結果詳細") },
                    navigationIcon = {
                        if (fromGameFinished) {
                            IconButton(onClick = onNavigateToHome) {
                                Icon(Icons.Outlined.Home, contentDescription = "ホームへ戻る")
                            }
                        } else {
                            IconButton(onClick = onBackToHome) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                            }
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
                Text(
                    text = "試合データが見つかりません",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val homeTeam = teams.find { it.id == game.homeTeamId }
    val visitorTeam = teams.find { it.id == game.visitorTeamId }

    var sheetInningsOverride by remember { mutableStateOf<Int?>(null) }

    val topSheetModel = remember(game, visitorTeam, homeTeam, lineups, allPlayers, pitchRecords, sheetInningsOverride) {
        GameStateReducer.buildScoreSheetModel(
            isTop = true,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = allPlayers,
            pitchRecords = pitchRecords,
            overrideInnings = sheetInningsOverride
        )
    }
    val bottomSheetModel = remember(game, visitorTeam, homeTeam, lineups, allPlayers, pitchRecords, sheetInningsOverride) {
        GameStateReducer.buildScoreSheetModel(
            isTop = false,
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            lineups = lineups,
            allPlayers = allPlayers,
            pitchRecords = pitchRecords,
            overrideInnings = sheetInningsOverride
        )
    }
    val liveState = remember(game, lineups, pitchRecords) {
        GameStateReducer.reduceGameState(game, lineups, pitchRecords)
    }

    val totalVisitor = liveState.visitorTotalRuns
    val totalHome = liveState.homeTotalRuns

    var previewIsTop by rememberSaveable { mutableStateOf(true) }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var zoomPreviewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showZoomDialog by rememberSaveable { mutableStateOf(false) }
    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    var showShareActionSheet by rememberSaveable { mutableStateOf(false) }
    var showEditActionSheet by rememberSaveable { mutableStateOf(false) }
    var showDeleteGameConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showHighlightShareSheet by rememberSaveable { mutableStateOf(false) }
    var showMetaEditDialog by rememberSaveable { mutableStateOf(false) }
    var showResumeConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var pendingPlayEditImpact by remember { mutableStateOf<Triple<PitchRecord, List<PitchRecord>, Int>?>(null) }
    var isMutatingHistory by remember(gameId) { mutableStateOf(false) }
    var showPendingCheckSheet by rememberSaveable { mutableStateOf(false) }
    var editingPendingRecord by remember { mutableStateOf<PitchRecord?>(null) }
    val pendingPlayCount = remember(pitchRecords) { countPendingPlays(pitchRecords) }

    LaunchedEffect(previewIsTop, topSheetModel, bottomSheetModel, substitutions, allPlayers) {
        val model = if (previewIsTop) topSheetModel else bottomSheetModel
        previewBitmap = withContext(Dispatchers.Default) {
            ScoreSheetRenderer.renderToBitmap(model, scale = 1.6f, substitutions = substitutions, allPlayers = allPlayers)?.asImageBitmap()
        }
    }

    LaunchedEffect(showZoomDialog, previewIsTop, topSheetModel, bottomSheetModel, substitutions, allPlayers) {
        if (!showZoomDialog) {
            zoomPreviewBitmap = null
            return@LaunchedEffect
        }
        val model = if (previewIsTop) topSheetModel else bottomSheetModel
        zoomPreviewBitmap = withContext(Dispatchers.Default) {
            ScoreSheetRenderer.renderToBitmap(
                model,
                scale = 2.2f,
                maxDimensionPx = 8192,
                substitutions = substitutions,
                allPlayers = allPlayers
            )?.asImageBitmap()
        }
    }

    fun buildTextReport(): String = GameDetailExportHelper.buildTextReport(
        game = game,
        visitorTeam = visitorTeam,
        homeTeam = homeTeam,
        liveState = liveState,
        pitchRecords = pitchRecords,
        allPlayers = allPlayers,
        topSheetModel = topSheetModel,
        bottomSheetModel = bottomSheetModel
    )

    fun copyTextReport() = GameDetailExportHelper.copyTextReport(context, buildTextReport())

    fun shareTextReport() = GameDetailExportHelper.shareTextReport(context, buildTextReport())

    var isExporting by remember { mutableStateOf(false) }

    fun launchExport(
        errorMessage: String,
        action: suspend () -> Unit
    ) {
        if (isExporting) return
        coroutineScope.launch {
            isExporting = true
            try {
                action()
            } catch (_: OutOfMemoryError) {
                AppToast.show(errorMessage)
            } catch (_: Exception) {
                AppToast.show(errorMessage)
            } finally {
                isExporting = false
            }
        }
    }

    fun shareScoreSheetImage(isTop: Boolean) {
        val model = if (isTop) topSheetModel else bottomSheetModel
        launchExport("画像の共有に失敗しました") {
            GameDetailExportHelper.shareScoreSheetImage(
                context = context,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                model = model,
                isTop = isTop,
                substitutions = substitutions,
                allPlayers = allPlayers
            )
        }
    }

    fun shareHighlightWithScoreboardImage(highlightText: String) {
        launchExport("スコアボード画像の共有に失敗しました") {
            GameDetailExportHelper.shareHighlightWithScoreboardImage(
                context = context,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                liveState = liveState,
                highlightText = highlightText
            )
        }
    }

    fun exportTeamComparisonImage(share: Boolean) {
        launchExport(if (share) "画像の共有に失敗しました" else "画像の保存に失敗しました") {
            GameDetailExportHelper.exportTeamComparisonImage(
                context = context,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                liveState = liveState,
                totalVisitor = totalVisitor,
                totalHome = totalHome,
                share = share
            )
        }
    }

    fun exportTeamCombinedStatsImage(isVisitor: Boolean, share: Boolean) {
        launchExport(if (share) "画像の共有に失敗しました" else "画像の保存に失敗しました") {
            GameDetailExportHelper.exportTeamCombinedStatsImage(
                context = context,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                topSheetModel = topSheetModel,
                bottomSheetModel = bottomSheetModel,
                liveState = liveState,
                totalVisitor = totalVisitor,
                totalHome = totalHome,
                isVisitor = isVisitor,
                share = share
            )
        }
    }

    fun saveScoreSheetImage(isTop: Boolean) {
        val model = if (isTop) topSheetModel else bottomSheetModel
        launchExport("画像の保存に失敗しました") {
            GameDetailExportHelper.saveScoreSheetImage(
                context = context,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                model = model,
                isTop = isTop,
                substitutions = substitutions,
                allPlayers = allPlayers
            )
        }
    }

    fun exportToPdf() {
        launchExport("PDF出力に失敗しました") {
            GameDetailExportHelper.exportToPdf(
                context = context,
                game = game,
                visitorTeam = visitorTeam,
                homeTeam = homeTeam,
                topSheetModel = topSheetModel,
                bottomSheetModel = bottomSheetModel,
                substitutions = substitutions,
                allPlayers = allPlayers
            )
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var exportStatsIsVisitor by remember { mutableStateOf(visitorTeam?.isMyTeam == true || homeTeam?.isMyTeam != true) }
    var showRetroactiveSubSheet by remember { mutableStateOf(false) }
    var showHealthCheckSheet by rememberSaveable { mutableStateOf(false) }
    var dismissedHealthIds by rememberSaveable { mutableStateOf(listOf<String>()) }
    val myTeamIdForFlow = remember(homeTeam, visitorTeam) {
        when {
            homeTeam?.isMyTeam == true -> homeTeam.id
            visitorTeam?.isMyTeam == true -> visitorTeam.id
            else -> game.homeTeamId
        }
    }
    val healthReport = remember(game, lineups, pitchRecords, dismissedHealthIds) {
        ScoreHealthCheckAnalyzer.analyze(
            game = game,
            lineups = lineups,
            pitchRecords = pitchRecords,
            dismissedIds = dismissedHealthIds.toSet()
        )
    }
    val playersById = remember(allPlayers) { allPlayers.associateBy { it.id } }
    val gameFlowSummary = remember(game, pitchRecords, myTeamIdForFlow, playersById) {
        GameFlowAnalyzer.analyze(
            game = game,
            pitchRecords = pitchRecords,
            myTeamId = myTeamIdForFlow,
            playerNameResolver = { id -> playersById[id]?.name.orEmpty() }
        )
    }
    var lastRetroSnapshot by remember { mutableStateOf<RetroactiveSnapshot?>(null) }
    val tabs = listOf("スコアシート", "チーム別表", "打撃成績", "投手成績", "履歴・修正")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("試合結果詳細") },
                navigationIcon = {
                    if (fromGameFinished) {
                        IconButton(onClick = onNavigateToHome) {
                            Icon(Icons.Outlined.Home, contentDescription = "ホームへ戻る")
                        }
                    } else {
                        IconButton(onClick = onBackToHome) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                        }
                    }
                },
                actions = {
                    TermHelpIconButton(initialTab = TermHelpTab.SYMBOLS)
                    IconButton(onClick = { showEditActionSheet = true }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "試合を修正")
                    }
                    IconButton(onClick = { showShareActionSheet = true }) {
                        Icon(Icons.Outlined.Share, contentDescription = "共有・出力")
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpandedWidth = ResponsiveWindowPolicy.resolveWindowWidthClass(maxWidth.value.toInt()) ==
                AppWindowWidthClass.EXPANDED
            ResponsiveContentContainer(
                maxWidth = if (isExpandedWidth) ResponsiveMaxWidth.Wide else ResponsiveMaxWidth.List
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
            lastRetroSnapshot?.let { snap ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "遡及修正を適用しました",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                coroutineScope.launch {
                                    repository.replaceGamePitchAndSubs(
                                        gameId = snap.gameId,
                                        pitchRecords = snap.pitchRecordsBefore,
                                        substitutions = snap.substitutionsBefore
                                    )
                                    if (snap.lineupsBefore.isNotEmpty()) {
                                        repository.insertLineups(snap.lineupsBefore)
                                    }
                                    lastRetroSnapshot = null
                                    AppToast.show("遡及修正を元に戻しました")
                                }
                            }
                        ) {
                            Text("元に戻す", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, maxLines = 1, fontSize = 12.sp) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (selectedTab) {
                    0 -> {
                        val scoreSummarySection: @Composable () -> Unit = {
                            Text(
                                text = game.date,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            // 得点サマリーカード
                            FlatSectionCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                borderColor = MaterialTheme.colorScheme.primary
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp, vertical = 16.dp)
                                        .fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val vName = visitorTeam?.name ?: "先攻"
                                        val hName = homeTeam?.name ?: "後攻"
                                        val vNameStyle = when {
                                            vName.length <= 6 -> MaterialTheme.typography.titleMedium
                                            vName.length <= 8 -> MaterialTheme.typography.titleSmall
                                            else -> MaterialTheme.typography.labelLarge
                                        }
                                        val hNameStyle = when {
                                            hName.length <= 6 -> MaterialTheme.typography.titleMedium
                                            hName.length <= 8 -> MaterialTheme.typography.titleSmall
                                            else -> MaterialTheme.typography.labelLarge
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = vName,
                                                style = vNameStyle,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text("（先攻）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "$totalVisitor - $totalHome",
                                                style = MaterialTheme.typography.headlineLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                            if (game.endReason.isNotBlank()) {
                                                Text(
                                                    text = game.endReason,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                            if (pendingPlayCount > 0) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                PendingPlayBadge(
                                                    count = pendingPlayCount,
                                                    onClick = { showPendingCheckSheet = true }
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = hName,
                                                style = hNameStyle,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text("（後攻）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                    }
                                    if (game.location.isNotEmpty() || game.memo.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (game.location.isNotEmpty()) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(game.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            if (game.memo.isNotEmpty()) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(game.memo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    TextButton(
                                        onClick = { showMetaEditDialog = true },
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("公式シート情報（大会・天候・審判等）を編集", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        ScoreHealthCheckCard(
                            report = healthReport,
                            onOpenSheet = { showHealthCheckSheet = true }
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        val scoreSheetPreviewSection: @Composable () -> Unit = {
                            Text("公式スコアシート（タップで拡大）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                FilterChip(
                                    selected = previewIsTop,
                                    onClick = { previewIsTop = true },
                                    label = { Text("先攻 (${visitorTeam?.abbreviation ?: "先攻"})") },
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                FilterChip(
                                    selected = !previewIsTop,
                                    onClick = { previewIsTop = false },
                                    label = { Text("後攻 (${homeTeam?.abbreviation ?: "後攻"})") },
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "枠数:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                val options = listOf<Pair<Int?, String>>(
                                    null to "既定(${ScorebookConfig.defaultSheetInnings}回)",
                                    7 to "7回",
                                    9 to "9回",
                                    12 to "12回"
                                )
                                options.forEach { (inn, label) ->
                                    FilterChip(
                                        selected = sheetInningsOverride == inn,
                                        onClick = { sheetInningsOverride = inn },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                }
                            }

                            FlatSectionCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(
                                        previewBitmap?.let { it.width.coerceAtLeast(1).toFloat() / it.height.coerceAtLeast(1).toFloat() }
                                            ?: (ScoreSheetRenderer.PAGE_WIDTH.toFloat() / ScoreSheetRenderer.PAGE_HEIGHT.toFloat())
                                    )
                                    .padding(vertical = 8.dp),
                                onClick = { showZoomDialog = true }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val currentPreview = previewBitmap
                                    if (currentPreview != null) {
                                        Image(
                                            bitmap = currentPreview,
                                            contentDescription = "スコアシートプレビュー",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }

                        val shareButtonSection: @Composable () -> Unit = {
                            val refined = LocalRefinedUi.current
                            val btnShape = RoundedCornerShape(if (refined) 10.dp else 16.dp)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 他画面と統一：共有画面を開くメイン導線（TopAppBarの共有アイコンからも同じ画面が開く）
                                Button(
                                    onClick = { showShareDialog = true },
                                    shape = btnShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "スコアシートを共有・保存",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = if (refined) 1 else Int.MAX_VALUE,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showHighlightShareSheet = true },
                                    shape = btnShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "試合ハイライト・LINE速報を作成",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = if (refined) 1 else Int.MAX_VALUE,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        val gameReviewSummarySection: @Composable () -> Unit = {
                            if (pitchRecords.isNotEmpty()) {
                                val review = remember(
                                    pitchRecords,
                                    liveState,
                                    visitorTeam,
                                    homeTeam,
                                    topSheetModel.opponentPitchers,
                                    bottomSheetModel.opponentPitchers
                                ) {
                                    val vName = visitorTeam?.abbreviation?.ifBlank { visitorTeam.name } ?: "先攻"
                                    val hName = homeTeam?.abbreviation?.ifBlank { homeTeam.name } ?: "後攻"
                                    buildGameReviewSummary(
                                        pitchRecords = pitchRecords,
                                        liveState = liveState,
                                        visitorShortName = vName,
                                        homeShortName = hName,
                                        visitorPitchers = bottomSheetModel.opponentPitchers,
                                        homePitchers = topSheetModel.opponentPitchers
                                    )
                                }
                                val tags = review.tags
                                val vBb = review.visitorWalksAllowed
                                val hBb = review.homeWalksAllowed
                                val vErr = review.visitorErrors
                                val hErr = review.homeErrors
                                val wp = review.wildPitches
                                val pb = review.passedBalls
                                val vPitchText = review.visitorPitchersText
                                val hPitchText = review.homePitchersText
                                val pendingMemos = review.pendingMemos

                                Spacer(modifier = Modifier.height(12.dp))
                                FlatSectionCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "試合ふりかえりサマリー",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (tags.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                tags.forEach { tag ->
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = tag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        @Composable
                                        fun ReviewRow(label: String, value: String) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = value,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    textAlign = TextAlign.End,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                            }
                                        }

                                        ReviewRow("与四死球（先攻 / 後攻）", "$vBb / $hBb")
                                        ReviewRow("失策（先攻 / 後攻）", "$vErr / $hErr")
                                        ReviewRow("暴投(WP) ・ 捕逸(PB)", "WP $wp ・ PB $pb")
                                        ReviewRow("登板投手（先攻）", vPitchText)
                                        ReviewRow("登板投手（後攻）", hPitchText)

                                        if (pendingMemos.isNotEmpty()) {
                                            val isDarkMemo = com.example.baseballscoresheet.theme.LocalIsDarkTheme.current
                                            val memoBg = if (isDarkMemo) Color(0xFF3B280A) else Color(0xFFFEF9C3)
                                            val memoFg = if (isDarkMemo) Color(0xFFFDE68A) else Color(0xFF713F12)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(memoBg, RoundedCornerShape(8.dp))
                                                    .padding(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "保留・メモ",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = memoFg
                                                )
                                                pendingMemos.forEach { rec ->
                                                    Text(
                                                        text = "${rec.inning}回${if (rec.isTop) "表" else "裏"}: ${rec.memo.ifBlank { "保留プレイ（要確認）" }}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = memoFg
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isExpandedWidth) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(0.42f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    scoreSummarySection()
                                    Spacer(modifier = Modifier.height(AppSpacing.md))
                                    GameFlowGraphCard(summary = gameFlowSummary)
                                    Spacer(modifier = Modifier.height(AppSpacing.md))
                                    gameReviewSummarySection()
                                    Spacer(modifier = Modifier.height(16.dp))
                                    shareButtonSection()
                                }
                                Column(
                                    modifier = Modifier.weight(0.58f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    scoreSheetPreviewSection()
                                }
                            }
                        } else {
                            scoreSummarySection()
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            GameFlowGraphCard(summary = gameFlowSummary)
                            Spacer(modifier = Modifier.height(AppSpacing.md))
                            gameReviewSummarySection()
                            Spacer(modifier = Modifier.height(16.dp))
                            scoreSheetPreviewSection()
                            Spacer(modifier = Modifier.height(12.dp))
                            shareButtonSection()
                        }
                    }

                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { exportTeamComparisonImage(share = true) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("チーム別表を画像共有", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { exportTeamComparisonImage(share = false) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(0.65f).heightIn(min = 44.dp)
                            ) {
                                Text("保存", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                        ClampFontScale(maxFontScale = 1.15f) {
                            TeamComparisonStatsTab(
                                visitorName = visitorTeam?.name ?: "先攻",
                                homeName = homeTeam?.name ?: "後攻",
                                visitorStats = liveState.visitorTeamStats,
                                homeStats = liveState.homeTeamStats
                            )
                        }
                    }

                    2 -> {
                        Text("打撃成績サマリー", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        TeamCombinedExportBar(
                            visitorName = visitorTeam?.name ?: "先攻",
                            homeName = homeTeam?.name ?: "後攻",
                            selectedIsVisitor = exportStatsIsVisitor,
                            onSelectSide = { exportStatsIsVisitor = it },
                            onShare = { exportTeamCombinedStatsImage(isVisitor = exportStatsIsVisitor, share = true) },
                            onSave = { exportTeamCombinedStatsImage(isVisitor = exportStatsIsVisitor, share = false) }
                        )
                        listOf(
                            Triple(visitorTeam?.name ?: "先攻", topSheetModel.rows, liveState.visitorTeamStats),
                            Triple(homeTeam?.name ?: "後攻", bottomSheetModel.rows, liveState.homeTeamStats)
                        ).forEach { (teamName, rows, teamTotal) ->
                            Text(
                                text = "$teamName の打撃成績",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.Start)
                                    .padding(vertical = 8.dp)
                            )
                            ClampFontScale(maxFontScale = 1.15f) {
                                BattingStatsTable(rows = rows.map { row ->
                                    val name = row.players.joinToString(" / ") { it.name }.ifBlank { "-" }
                                    Triple(row.battingOrder, name, row.stats)
                                }, teamTotal = teamTotal)
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }

                    3 -> {
                        Text("投手成績サマリー", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        TeamCombinedExportBar(
                            visitorName = visitorTeam?.name ?: "先攻",
                            homeName = homeTeam?.name ?: "後攻",
                            selectedIsVisitor = exportStatsIsVisitor,
                            onSelectSide = { exportStatsIsVisitor = it },
                            onShare = { exportTeamCombinedStatsImage(isVisitor = exportStatsIsVisitor, share = true) },
                            onSave = { exportTeamCombinedStatsImage(isVisitor = exportStatsIsVisitor, share = false) }
                        )
                        listOf(
                            Pair(homeTeam?.name ?: "後攻", topSheetModel.opponentPitchers),
                            Pair(visitorTeam?.name ?: "先攻", bottomSheetModel.opponentPitchers)
                        ).forEach { (teamName, pitchers) ->
                            Text(
                                text = "$teamName の投手成績",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.Start)
                                    .padding(vertical = 8.dp)
                            )
                            ClampFontScale(maxFontScale = 1.15f) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(8.dp)
                                ) {
                                    Text("投手名", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                    Text("回", modifier = Modifier.width(30.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                                    Text("球数", modifier = Modifier.width(36.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                                    Text("被安", modifier = Modifier.width(32.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                                    Text("三振", modifier = Modifier.width(32.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                                    Text("四死", modifier = Modifier.width(32.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                                    Text("失", modifier = Modifier.width(26.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
                                    Text("自", modifier = Modifier.width(26.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.End, maxLines = 1)
                                }
                                if (pitchers.isEmpty()) {
                                    Text(
                                        text = "登板記録なし",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                } else {
                                    pitchers.forEach { (pitcher, stat) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(pitcher.name, modifier = Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(stat.inningsPitchedDisplay, modifier = Modifier.width(30.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text("${stat.pitchCount}", modifier = Modifier.width(36.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text("${stat.hitsAllowed}", modifier = Modifier.width(32.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text("${stat.strikeouts}", modifier = Modifier.width(32.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text("${stat.walksAllowed + stat.hbpAllowed}", modifier = Modifier.width(32.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text("${stat.runsAllowed}", modifier = Modifier.width(26.dp), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                                            Text("${stat.earnedRuns}", modifier = Modifier.width(26.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1)
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                    4 -> {
                        PlayHistoryEditTab(
                            pitchRecords = pitchRecords,
                            maxFielders = com.example.baseballscoresheet.data.PlayClassification.maxFieldersFor(
                                isTeeBall = game.isTeeBall,
                                isTossBall = game.isTossBall
                            ),
                            allPlayers = allPlayers,
                            visitorName = visitorTeam?.name ?: "先攻",
                            homeName = homeTeam?.name ?: "後攻",
                            isGameFinished = game.isFinished,
                            onResumeGameClick = { showResumeConfirmDialog = true },
                            onUpdateRecord = { updated ->
                                if (isMutatingHistory) return@PlayHistoryEditTab
                                val latestGameRecords = repository.pitchRecords.value
                                    .filter { it.gameId == gameId }
                                    .sortedBy { it.id }
                                val previous = latestGameRecords.find { it.id == updated.id }
                                val replacedList = latestGameRecords.map { if (it.id == updated.id) updated else it }
                                val impact = PitchRecordEditHelper.normalizeHalfInningAfterEditWithImpact(
                                    allRecords = replacedList,
                                    inning = updated.inning,
                                    isTop = updated.isTop,
                                    oldBatterId = previous?.batterId,
                                    newBatterId = updated.batterId,
                                    editedRecordId = updated.id
                                )
                                if (impact.neutralizedCount > 0) {
                                    pendingPlayEditImpact = Triple(updated, impact.changedRecords, impact.neutralizedCount)
                                } else {
                                    isMutatingHistory = true
                                    coroutineScope.launch {
                                        try {
                                            repository.insertPitchRecord(updated)
                                            // batterId/pitcherId 変更時は同一半イニングで直前に連続する同一打者の未完了 EVENT_PITCH も追従更新
                                            propagateUnfinishedPitchIds(repository, latestGameRecords, previous, updated)
                                            impact.changedRecords.forEach { rec -> repository.insertPitchRecord(rec) }
                                            AppToast.show("記録を更新し、成績を再計算しました")
                                        } finally {
                                            isMutatingHistory = false
                                        }
                                    }
                                }
                            },
                            onDeleteRecord = { recordId ->
                                if (isMutatingHistory) return@PlayHistoryEditTab
                                isMutatingHistory = true
                                coroutineScope.launch {
                                    try {
                                    val latestRecords = repository.pitchRecords.value
                                        .filter { it.gameId == gameId }
                                        .sortedBy { it.id }
                                    val target = latestRecords.find { it.id == recordId }
                                    val deleteIds = mutableSetOf(recordId)
                                    if (target != null &&
                                        PlayClassification.isPlateAppearance(target) &&
                                        GameStateReducer.isValidPlayerId(target.batterId)
                                    ) {
                                        // 確定打席の削除時は、同一打席に属する直前の未完了 EVENT_PITCH も一括削除してカウント・球数の孤立を防ぐ
                                        val precedingInHalf = latestRecords
                                            .filter { it.inning == target.inning && it.isTop == target.isTop && it.id < target.id }
                                            .sortedByDescending { it.id }
                                        for (prev in precedingInHalf) {
                                            when (prev.eventType) {
                                                PitchRecord.EVENT_PITCH -> {
                                                    if (prev.batterId == target.batterId && !PlayClassification.isPlateAppearance(prev)) {
                                                        deleteIds.add(prev.id)
                                                    } else {
                                                        break
                                                    }
                                                }
                                                PitchRecord.EVENT_RUNNER, PitchRecord.EVENT_SUBSTITUTION -> {
                                                    // 打席途中の走塁イベントや選手交代はスキップして直前の投球を確認
                                                    continue
                                                }
                                                else -> break
                                            }
                                        }
                                    }
                                    deleteIds.forEach { id -> repository.deletePitchRecord(id) }
                                    if (target != null) {
                                        val remaining = latestRecords.filter { it.id !in deleteIds }
                                        val normalized = PitchRecordEditHelper.normalizeHalfInningAfterEdit(
                                            allRecords = remaining,
                                            inning = target.inning,
                                            isTop = target.isTop
                                        )
                                        normalized.forEach { rec -> repository.insertPitchRecord(rec) }
                                    }
                                    val deletedPitchCount = (deleteIds.size - 1).coerceAtLeast(0)
                                    val message = if (deletedPitchCount > 0) {
                                        "プレイ記録（関連投球${deletedPitchCount}球含む）を削除し、成績を再計算しました"
                                    } else {
                                        "プレイ記録を削除し、成績を再計算しました"
                                    }
                                    AppToast.show(message)
                                    } finally {
                                        isMutatingHistory = false
                                    }
                                }
                            }
                        )
                    }
                }
            }
            }
        }
        }
    }

    pendingPlayEditImpact?.let { (updated, normalizedChanges, neutralizedCount) ->
        PlayEditImpactConfirmDialog(
            neutralizedCount = neutralizedCount,
            onConfirm = {
                if (isMutatingHistory) return@PlayEditImpactConfirmDialog
                pendingPlayEditImpact = null
                isMutatingHistory = true
                coroutineScope.launch {
                    try {
                        val latestGameRecords = repository.pitchRecords.value
                            .filter { it.gameId == gameId }
                            .sortedBy { it.id }
                        val previous = latestGameRecords.find { it.id == updated.id }
                        repository.insertPitchRecord(updated)
                        propagateUnfinishedPitchIds(repository, latestGameRecords, previous, updated)
                        normalizedChanges.forEach { rec -> repository.insertPitchRecord(rec) }
                        AppToast.show("記録を更新し、成績を再計算しました")
                    } finally {
                        isMutatingHistory = false
                    }
                }
            },
            onDismiss = { pendingPlayEditImpact = null }
        )
    }

    if (showResumeConfirmDialog) {
        ResumeGameConfirmDialog(
            onResumeScoreEntry = {
                showResumeConfirmDialog = false
                coroutineScope.launch {
                    repository.insertGame(game.copy(isFinished = false, endTime = "", endReason = ""))
                    onResumeScoreEntry(game.id)
                }
            },
            onResumeFastTranscribe = {
                showResumeConfirmDialog = false
                coroutineScope.launch {
                    repository.insertGame(game.copy(isFinished = false, endTime = "", endReason = ""))
                    onResumeFastTranscribe(game.id)
                }
            },
            onDismiss = { showResumeConfirmDialog = false }
        )
    }

    if (showMetaEditDialog) {
        GameMetaEditBottomSheet(
            game = game,
            games = games,
            appSettings = appSettings,
            onSave = { updated ->
                coroutineScope.launch {
                    repository.insertGame(updated)
                }
                showMetaEditDialog = false
                AppToast.show("公式シート情報を保存しました")
            },
            onDismiss = { showMetaEditDialog = false }
        )
    }

    if (showShareActionSheet) {
        GameDetailShareSheet(
            sideLabel = if (previewIsTop) "先攻" else "後攻",
            onOpenSharePreview = { showShareDialog = true },
            onShareScoreSheetImage = { shareScoreSheetImage(previewIsTop) },
            onSaveScoreSheetImage = { saveScoreSheetImage(previewIsTop) },
            onExportPdf = { exportToPdf() },
            onOpenHighlightShare = { showHighlightShareSheet = true },
            onShareTextReport = { shareTextReport() },
            onCopyTextReport = { copyTextReport() },
            onDismiss = { showShareActionSheet = false }
        )
    }

    if (showEditActionSheet) {
        GameDetailEditSheet(
            isFinished = game.isFinished,
            onOpenRetroactiveSub = { showRetroactiveSubSheet = true },
            onOpenMetaEdit = { showMetaEditDialog = true },
            onResumeScoreEntry = {
                if (game.isFinished) {
                    showResumeConfirmDialog = true
                } else {
                    onResumeScoreEntry(game.id)
                }
            },
            onResumeFastTranscribe = { onResumeFastTranscribe(game.id) },
            onRequestDeleteGame = { showDeleteGameConfirmDialog = true },
            onDismiss = { showEditActionSheet = false }
        )
    }

    if (showDeleteGameConfirmDialog) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "この試合を削除しますか？",
                message = "${game.date} ${visitorTeam?.name ?: "先攻"} vs ${homeTeam?.name ?: "後攻"} の試合記録と関連する打席・投球データを完全に削除します。",
                confirmLabel = "削除"
            ),
            onConfirm = {
                showDeleteGameConfirmDialog = false
                coroutineScope.launch {
                    runCatching { repository.deleteGame(game.id) }
                        .onSuccess {
                            AppToast.show("試合を削除しました")
                            onBackToHome()
                        }
                        .onFailure { e ->
                            AppToast.error("削除に失敗しました: ${e.message}")
                        }
                }
            },
            onDismiss = { showDeleteGameConfirmDialog = false }
        )
    }

    // ── 他画面（Lineup / Practice / Umpire）と完全統一した全画面共有ダイアログ ──
    if (showShareDialog) {
        ScoreSheetShareDialog(
            subtitle = "${visitorTeam?.abbreviation ?: "先攻"} $totalVisitor - $totalHome ${homeTeam?.abbreviation ?: "後攻"} (${game.date})",
            visitorLabel = visitorTeam?.abbreviation ?: "先攻",
            homeLabel = homeTeam?.abbreviation ?: "後攻",
            previewIsTop = previewIsTop,
            onPreviewSideChange = { previewIsTop = it },
            previewBitmap = previewBitmap,
            onShareImage = { shareScoreSheetImage(previewIsTop) },
            onSaveImage = { saveScoreSheetImage(previewIsTop) },
            onSharePdf = { exportToPdf() },
            onShareText = { shareTextReport() },
            onCopyText = { copyTextReport() },
            onOpenHighlightShare = {
                showShareDialog = false
                showHighlightShareSheet = true
            },
            onZoomPreview = { showZoomDialog = true },
            onDismiss = { showShareDialog = false }
        )
    }

    if (showHighlightShareSheet) {
        GameHighlightShareSheet(
            game = game,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            liveState = liveState,
            pitchRecords = pitchRecords,
            allPlayers = allPlayers,
            visitorPitchers = bottomSheetModel.opponentPitchers,
            homePitchers = topSheetModel.opponentPitchers,
            onShareWithScoreboardImage = { text -> shareHighlightWithScoreboardImage(text) },
            onDismiss = { showHighlightShareSheet = false }
        )
    }

    val zoomBitmap = zoomPreviewBitmap ?: previewBitmap
    if (showZoomDialog && zoomBitmap != null) {
        ScoreSheetZoomDialog(
            zoomBitmap = zoomBitmap,
            onDismiss = { showZoomDialog = false }
        )
    }

    if (showPendingCheckSheet) {
        PendingPlayCheckBottomSheet(
            records = pitchRecords,
            allPlayers = allPlayers,
            onSelectRecord = { rec ->
                showPendingCheckSheet = false
                editingPendingRecord = rec
            },
            onClearPending = { rec ->
                coroutineScope.launch {
                    repository.insertPitchRecord(rec.copy(isPending = false))
                    AppToast.show("保留（?）を解除しました")
                }
            },
            onDismiss = { showPendingCheckSheet = false }
        )
    }

    editingPendingRecord?.let { target ->
        PendingPlayEditDialog(
            record = target,
            allPlayers = allPlayers,
            maxFielders = PlayClassification.maxFieldersFor(
                isTeeBall = game.isTeeBall,
                isTossBall = game.isTossBall
            ),
            onDismiss = { editingPendingRecord = null },
            onSaveUpdatedRecord = { updated, stillPending ->
                if (isMutatingHistory) return@PendingPlayEditDialog
                val latestGameRecords = repository.pitchRecords.value
                    .filter { it.gameId == gameId }
                    .sortedBy { it.id }
                val previous = latestGameRecords.find { it.id == updated.id }
                val replacedList = latestGameRecords.map { if (it.id == updated.id) updated else it }
                val impact = PitchRecordEditHelper.normalizeHalfInningAfterEditWithImpact(
                    allRecords = replacedList,
                    inning = updated.inning,
                    isTop = updated.isTop,
                    oldBatterId = previous?.batterId,
                    newBatterId = updated.batterId,
                    editedRecordId = updated.id
                )
                editingPendingRecord = null
                if (impact.neutralizedCount > 0) {
                    pendingPlayEditImpact = Triple(updated, impact.changedRecords, impact.neutralizedCount)
                } else {
                    isMutatingHistory = true
                    coroutineScope.launch {
                        try {
                            repository.insertPitchRecord(updated)
                            propagateUnfinishedPitchIds(repository, latestGameRecords, previous, updated)
                            impact.changedRecords.forEach { rec -> repository.insertPitchRecord(rec) }
                            AppToast.show(if (stillPending) "プレイ内容を更新しました（要確認のまま）" else "プレイ内容を更新しました")
                        } finally {
                            isMutatingHistory = false
                        }
                    }
                }
            }
        )
    }

    if (showRetroactiveSubSheet) {
        var retroIsTopDefense by remember(gameId) { mutableStateOf(!exportStatsIsVisitor) }
        val defenseTeamId = if (retroIsTopDefense) game.homeTeamId else game.visitorTeamId
        val defenseTeamName = (if (retroIsTopDefense) homeTeam else visitorTeam)?.name ?: "守備側"
        val gameLineupPlayerIds = remember(lineups) { lineups.map { it.playerId }.toSet() }
        val teamPlayers = allPlayers.filter {
            it.teamId == defenseTeamId && (!it.isTemporary || it.id in gameLineupPlayerIds)
        }
        RetroactiveSubstitutionSheet(
            gameId = gameId,
            defenseTeamId = defenseTeamId,
            defenseTeamName = defenseTeamName,
            isTopDefense = retroIsTopDefense,
            allPitchRecords = pitchRecords,
            allSubstitutions = substitutions,
            allLineups = lineups,
            teamPlayers = teamPlayers,
            allPlayers = allPlayers,
            isTenFielderGame = game.isTeeBall || game.isTossBall,
            onSwitchDefenseSide = { retroIsTopDefense = it },
            onApply = { req ->
                showRetroactiveSubSheet = false
                coroutineScope.launch {
                    val latestRecords = repository.pitchRecords.value.filter { it.gameId == gameId }
                    val latestSubs = repository.substitutions.value.filter { it.gameId == gameId }
                    val latestLineups = repository.lineups.value.filter { it.gameId == gameId }
                    val result = RetroactiveSubstitutionEngine.applySubstitution(
                        request = req,
                        allPitchRecords = latestRecords,
                        allSubstitutions = latestSubs,
                        allLineups = latestLineups
                    )
                    if (result.affectedRecordIds.isNotEmpty()) {
                        repository.replaceGamePitchAndSubs(
                            gameId = gameId,
                            pitchRecords = result.updatedRecords,
                            substitutions = result.updatedSubstitutions
                        )
                        if (result.reachesLatestDefensePlay && result.insertedSubstitution != null) {
                            val updatedLineups = com.example.baseballscoresheet.ui.score.swapLineupPositionIfPresent(
                                lineups = result.snapshot.lineupsBefore,
                                teamId = req.defenseTeamId,
                                oldPlayerId = req.oldPlayerId,
                                newPlayerId = req.newPlayerId,
                                position = result.insertedSubstitution.newPosition
                            )
                            if (updatedLineups != result.snapshot.lineupsBefore) {
                                repository.insertLineups(updatedLineups)
                            }
                        }
                        lastRetroSnapshot = result.snapshot
                        AppToast.show("${result.affectedRecordIds.size}件の記録を遡及修正しました（画面上の「元に戻す」で復元可）", longDuration = true)
                    }
                }
            },
            onDismiss = { showRetroactiveSubSheet = false }
        )
    }

    if (showHealthCheckSheet) {
        ScoreHealthCheckSheet(
            report = healthReport,
            onDismiss = { showHealthCheckSheet = false },
            onActionItem = { item ->
                showHealthCheckSheet = false
                when (item.target) {
                    HealthCheckTarget.PENDING_PLAY -> showPendingCheckSheet = true
                    HealthCheckTarget.RETROACTIVE_SUB -> showRetroactiveSubSheet = true
                    HealthCheckTarget.ZERO_PITCH_AT_BAT,
                    HealthCheckTarget.INNING_CONSISTENCY -> selectedTab = 4
                }
            },
            onDismissItem = { item ->
                if (item.id !in dismissedHealthIds) {
                    dismissedHealthIds = dismissedHealthIds + item.id
                }
            },
            onShare = {
                showHealthCheckSheet = false
                showHighlightShareSheet = true
            }
        )
    }
}

private suspend fun propagateUnfinishedPitchIds(
    repository: DataRepository,
    latestGameRecords: List<PitchRecord>,
    previous: PitchRecord?,
    updated: PitchRecord
) {
    if (previous == null || (previous.batterId == updated.batterId && previous.pitcherId == updated.pitcherId)) {
        return
    }
    val sameHalf = latestGameRecords
        .filter { it.inning == updated.inning && it.isTop == updated.isTop }
        .sortedBy { it.id }
    val targetIdx = sameHalf.indexOfFirst { it.id == updated.id }
    var idx = targetIdx - 1
    while (idx >= 0) {
        val prevRec = sameHalf[idx]
        val isUnfinishedPitch = prevRec.eventType == PitchRecord.EVENT_PITCH &&
            prevRec.playResultType.isNullOrBlank() &&
            prevRec.playResultDetail.isNullOrBlank() &&
            prevRec.batterId == previous.batterId
        if (!isUnfinishedPitch) break
        repository.insertPitchRecord(
            prevRec.copy(batterId = updated.batterId, pitcherId = updated.pitcherId)
        )
        idx--
    }
}
