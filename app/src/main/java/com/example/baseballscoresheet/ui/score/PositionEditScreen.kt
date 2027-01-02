package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Refresh
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.insertPlayerWithCurrentSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.getMultiColorBrush
import com.example.baseballscoresheet.ui.toPositionShort
import com.example.baseballscoresheet.ui.toPositionShortMulti
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.setup.GroundFieldView
import com.example.baseballscoresheet.ui.setup.BattingOrderList
import com.example.baseballscoresheet.ui.setup.BenchPlayerList
import com.example.baseballscoresheet.ui.setup.PositionCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PositionEditScreen(
    repository: DataRepository,
    gameId: Long,
    isTop: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val games by repository.games.collectAsState()
    val lineups by repository.lineups.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val teams by repository.teams.collectAsState()
    val allPitchRecords by repository.pitchRecords.collectAsState()
    val gamePitchRecords = remember(allPitchRecords, gameId) {
        allPitchRecords.filter { it.gameId == gameId }.sortedBy { it.id }
    }
    val game = games.find { it.id == gameId }
    val liveState = remember(game, lineups, gamePitchRecords) {
        game?.let { GameStateReducer.reduceGameState(it, lineups.filter { l -> l.gameId == gameId }, gamePitchRecords) }
    }
    val currentInning = liveState?.inning ?: (gamePitchRecords.maxOfOrNull { it.inning } ?: 1)
    val currentIsTop = liveState?.isTop ?: isTop
    val teamId = if (game != null) {
        if (isTop) game.homeTeamId else game.visitorTeamId
    } else {
        null
    }
    val team = teams.find { it.id == teamId }
    val teamPlayers = allPlayers.filter { it.teamId == teamId }

    // 画面内での編集用ラインナップ状態
    val currentLineups = remember { mutableStateListOf<GameLineup>() }
    var hasChanges by remember { mutableStateOf(false) }

    LaunchedEffect(lineups, gameId, teamId) {
        if (teamId == null || hasChanges) return@LaunchedEffect
        val dbLineups = lineups.filter { it.gameId == gameId && it.teamId == teamId }
        currentLineups.clear()
        if (dbLineups.isNotEmpty()) {
            currentLineups.addAll(dbLineups)
        }
        
        // チームの正規選手のうち、lineupsに登録されていない選手がいれば、控え（battingOrder=0, position="控え"）として追加する
        val registeredPlayerIds = currentLineups.map { it.playerId }.toSet()
        val missingPlayers = teamPlayers.filter { it.id !in registeredPlayerIds && !it.isTemporary }
        missingPlayers.forEach { player ->
            currentLineups.add(
                GameLineup(
                    gameId = gameId,
                    playerId = player.id,
                    teamId = teamId,
                    battingOrder = 0,
                    position = "控え",
                    isStarter = false
                )
            )
        }
    }

    var selectedPlayerId by remember { mutableStateOf<Long?>(null) }
    var selectedEmptyPosition by remember { mutableStateOf<String?>(null) }
    var selectedEmptyOrder by remember { mutableStateOf<Int?>(null) }
    var isRotationMode by remember { mutableStateOf(false) }
    val rotationPlayerIds = remember { mutableStateListOf<Long>() }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showAddBenchDialog by remember { mutableStateOf(false) }
    var newBenchName by remember { mutableStateOf("") }
    var newBenchNum by remember { mutableStateOf("") }

    val isTeeBall = game?.isTeeBall ?: false
    val isTossBall = game?.isTossBall ?: false
    val defaultMaxBattingOrder = if (isTeeBall || isTossBall) 10 else 9
    val maxBattingOrder = maxOf(
        defaultMaxBattingOrder,
        currentLineups.maxOfOrNull { it.battingOrder } ?: defaultMaxBattingOrder
    )

    BackHandler {
        if (hasChanges) {
            showUnsavedDialog = true
        } else {
            onBack()
        }
    }

    // 点滅アニメーション（交代候補ハイライト用）
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    // 現在グラウンドに出場中の選手判定（先発・途中出場を問わず打順に入っているかDH時の投手で控えでない選手）
    fun isActiveLineup(l: GameLineup): Boolean =
        l.position != "控え" && (l.isStarter || l.battingOrder > 0 || l.position == "ピッチャー")

    fun findMinEmptyBattingOrder(): Int? {
        val usedOrders = currentLineups
            .filter { isActiveLineup(it) && it.battingOrder in 1..maxBattingOrder }
            .map { it.battingOrder }
            .toSet()
        return (1..maxBattingOrder).firstOrNull { it !in usedOrders }
    }

    fun findFirstEmptyPosition(): String {
        val allPositions = when {
            isTeeBall -> listOf("キャッチャー", "ファースト", "第1遊撃手", "セカンド", "第2遊撃手", "サード", "レフト", "レフトセンター", "ライトセンター", "ライト")
            isTossBall -> listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "中セン", "レフト", "センター", "ライト")
            else -> listOf("ピッチャー", "キャッチャー", "ファースト", "セカンド", "サード", "ショート", "レフト", "センター", "ライト")
        }
        val usedPositions = currentLineups
            .filter { isActiveLineup(it) }
            .map { it.position }
            .toSet()
        return allPositions.firstOrNull { it !in usedPositions } ?: "未設定"
    }

    fun placePlayerIntoEmptyPosition(playerId: Long, targetPosition: String) {
        val idx = currentLineups.indexOfFirst { it.playerId == playerId }
        if (idx == -1) return
        val lineup = currentLineups[idx]
        if (isActiveLineup(lineup)) {
            currentLineups[idx] = lineup.copy(position = targetPosition)
            hasChanges = true
            AppToast.show("守備位置を${targetPosition.toPositionShort()}に変更しました")
        } else {
            val isDhActive = !isTeeBall && currentLineups.any { it.position == "ＤＨ" && isActiveLineup(it) }
            val targetOrder = selectedEmptyOrder ?: findMinEmptyBattingOrder()
            if (targetOrder == null && !(isDhActive && targetPosition == "ピッチャー")) {
                AppToast.show("空き打順がありません")
                return
            }
            currentLineups[idx] = lineup.copy(
                battingOrder = targetOrder ?: 0,
                position = targetPosition
            )
            hasChanges = true
            AppToast.show("${targetPosition.toPositionShort()}に配置しました")
        }
        selectedPlayerId = null
        selectedEmptyPosition = null
        selectedEmptyOrder = null
    }

    fun placePlayerIntoEmptyOrder(playerId: Long, targetOrder: Int) {
        val idx = currentLineups.indexOfFirst { it.playerId == playerId }
        if (idx == -1) return
        val lineup = currentLineups[idx]
        if (isActiveLineup(lineup)) {
            AppToast.show("出場中選手の打順は変更できません。控え選手を選択してください")
            return
        }
        val targetPos = selectedEmptyPosition ?: if (targetOrder == 0) "ピッチャー" else findFirstEmptyPosition()
        currentLineups[idx] = lineup.copy(
            battingOrder = targetOrder,
            position = targetPos
        )
        hasChanges = true
        val message = if (targetOrder > 0) {
            "${targetOrder}番（${targetPos.toPositionShort()}）に配置しました"
        } else {
            "投手に配置しました"
        }
        AppToast.show(message)
        selectedPlayerId = null
        selectedEmptyPosition = null
        selectedEmptyOrder = null
    }

    fun onEmptyPositionTapped(posName: String) {
        if (isRotationMode) return
        val selId = selectedPlayerId
        if (selId != null) {
            placePlayerIntoEmptyPosition(selId, posName)
        } else if (selectedEmptyPosition == posName) {
            selectedEmptyPosition = null
        } else {
            selectedEmptyPosition = posName
            selectedEmptyOrder = null
        }
    }

    fun onEmptyOrderTapped(order: Int) {
        if (isRotationMode) return
        val selId = selectedPlayerId
        if (selId != null) {
            placePlayerIntoEmptyOrder(selId, order)
        } else if (selectedEmptyOrder == order) {
            selectedEmptyOrder = null
        } else {
            selectedEmptyOrder = order
            selectedEmptyPosition = null
        }
    }

    fun isSwapCandidate(playerId: Long): Boolean {
        if (isRotationMode) {
            return playerId in rotationPlayerIds && rotationPlayerIds.lastOrNull() != playerId
        }
        if (selectedEmptyPosition != null) return true
        if (selectedEmptyOrder != null) {
            val lineup = currentLineups.find { it.playerId == playerId }
            return lineup != null && !isActiveLineup(lineup)
        }
        val selId = selectedPlayerId ?: return false
        if (selId == playerId) return false
        return true // 自分以外は全員交代候補
    }

    fun applyRotation() {
        if (rotationPlayerIds.size < 2) return
        val positions = rotationPlayerIds.mapNotNull { pid ->
            currentLineups.find { it.playerId == pid && isActiveLineup(it) }?.position
        }
        if (positions.size != rotationPlayerIds.size) {
            rotationPlayerIds.clear()
            return
        }
        rotationPlayerIds.forEachIndexed { index, pid ->
            val nextPosition = positions[(index + 1) % positions.size]
            val idx = currentLineups.indexOfFirst { it.playerId == pid }
            if (idx != -1) {
                currentLineups[idx] = currentLineups[idx].copy(position = nextPosition)
            }
        }
        hasChanges = true
        val count = rotationPlayerIds.size
        rotationPlayerIds.clear()
        AppToast.show("${count}人の守備位置をローテーションしました")
    }

    fun onPlayerTapped(playerId: Long) {
        if (isRotationMode) {
            val lineup = currentLineups.find { it.playerId == playerId } ?: return
            if (!isActiveLineup(lineup)) {
                AppToast.show("ローテーションは出場中の選手を選択してください")
                return
            }
            if (playerId in rotationPlayerIds) {
                rotationPlayerIds.remove(playerId)
            } else {
                rotationPlayerIds.add(playerId)
            }
            return
        }

        selectedEmptyPosition?.let { targetPos ->
            placePlayerIntoEmptyPosition(playerId, targetPos)
            return
        }
        selectedEmptyOrder?.let { targetOrder ->
            placePlayerIntoEmptyOrder(playerId, targetOrder)
            return
        }

        val selectedId = selectedPlayerId

        if (selectedId == null) {
            // 1人目の選択
            selectedPlayerId = playerId
        } else {
            if (selectedId == playerId) {
                // 同じ選手をタップしたら選択解除
                selectedPlayerId = null
            } else {
                // 2人目の選択 -> 入れ替え/交代実行
                val idx1 = currentLineups.indexOfFirst { it.playerId == selectedId }
                val idx2 = currentLineups.indexOfFirst { it.playerId == playerId }

                if (idx1 != -1 && idx2 != -1) {
                    val l1 = currentLineups[idx1]
                    val l2 = currentLineups[idx2]
                    val active1 = isActiveLineup(l1)
                    val active2 = isActiveLineup(l2)

                    if (active1 && active2) {
                        // 両方出場中 -> ポジションのみをスワップ
                        currentLineups[idx1] = l1.copy(position = l2.position)
                        currentLineups[idx2] = l2.copy(position = l1.position)
                        hasChanges = true
                        AppToast.show("守備位置を入れ替えました")
                    } else if (!active1 && !active2) {
                        // 両方控え -> 選択対象を切り替えるだけ
                        selectedPlayerId = playerId
                        return
                    } else {
                        // 一方が出場中、他方が控え
                        val activeIdx = if (active1) idx1 else idx2
                        val subIdx = if (active1) idx2 else idx1

                        val activePlayer = currentLineups[activeIdx]
                        val sub = currentLineups[subIdx]

                        // 控え選手が出場中選手の打順・守備位置・守備専任フラグを引き継ぐ（再出場時の先発フラグは維持）
                        currentLineups[subIdx] = sub.copy(
                            battingOrder = activePlayer.battingOrder,
                            position = activePlayer.position,
                            isDefenseOnly = activePlayer.isDefenseOnly
                        )
                        // 退いた選手は控えになる（先発フラグ isStarter は維持し、守備専任は解除）
                        currentLineups[activeIdx] = activePlayer.copy(
                            battingOrder = 0,
                            position = "控え",
                            isDefenseOnly = false
                        )
                        hasChanges = true
                        AppToast.show("選手を交代しました")
                    }
                    selectedPlayerId = null
                }
            }
        }
    }

    var isSaving by remember { mutableStateOf(false) }

    fun saveAndExit() {
        if (teamId == null || isSaving) return
        isSaving = true
        scope.launch {
            try {
            val maxOrder = maxOf(
                maxBattingOrder,
                currentLineups.maxOfOrNull { it.battingOrder } ?: 9
            )
            // 変更前後の差分から守備交代・選手交代履歴を記録
            val latestLineups = repository.lineups.value
            val originalByOrder = latestLineups
                .filter { it.gameId == gameId && it.teamId == teamId && it.battingOrder in 1..maxOrder }
                .associateBy { it.battingOrder }
            val updatedByOrder = currentLineups
                .filter { it.battingOrder in 1..maxOrder }
                .associateBy { it.battingOrder }
            val newSubs = mutableListOf<GameSubstitution>()
            val newSubRecords = mutableListOf<PitchRecord>()
            val maxExistingId = maxOf(
                repository.pitchRecords.value.maxOfOrNull { it.id } ?: 0L,
                repository.substitutions.value.maxOfOrNull { it.id } ?: 0L
            )
            var seq = maxOf(System.currentTimeMillis(), maxExistingId + 1L)
            val curRunnerBits = liveState?.let {
                "${if (it.runner1 != null) '1' else '0'}${if (it.runner2 != null) '1' else '0'}${if (it.runner3 != null) '1' else '0'}"
            } ?: "000"
            val curOuts = liveState?.outs ?: 0
            val curPitcherId = currentLineups.find { it.position == "ピッチャー" && isActiveLineup(it) }?.playerId ?: -1L

            for (order in 1..maxOrder) {
                val orig = originalByOrder[order]
                val upd = updatedByOrder[order]
                if (orig == null && upd != null) {
                    val subType = if (upd.position == "ピッチャー") "投手交代" else "守備交代"
                    newSubs.add(
                        GameSubstitution(
                            id = seq++,
                            gameId = gameId,
                            inning = currentInning,
                            isTop = currentIsTop,
                            teamId = teamId,
                            battingOrder = order,
                            outPlayerId = -1L,
                            inPlayerId = upd.playerId,
                            type = subType,
                            oldPosition = "未設定",
                            newPosition = upd.position
                        )
                    )
                    newSubRecords.add(
                        PitchRecord(
                            id = seq++,
                            gameId = gameId,
                            inning = currentInning,
                            isTop = currentIsTop,
                            batterId = upd.playerId,
                            pitcherId = curPitcherId,
                            pitchNumberInAtBat = 0,
                            pitchResult = "選手交代",
                            playResultType = "その他",
                            playResultDetail = subType,
                            outsBefore = curOuts,
                            runnerStatusBefore = curRunnerBits,
                            runnerStatusAfter = curRunnerBits,
                            eventType = PitchRecord.EVENT_SUBSTITUTION,
                            battingOrder = order,
                            isPitchCounted = false,
                            subNewPlayerId = upd.playerId,
                            memo = "未設定→${upd.position.toPositionShort()}"
                        )
                    )
                } else if (orig != null && upd != null && orig.playerId != upd.playerId) {
                    val subType = if (upd.position == "ピッチャー") "投手交代" else "守備交代"
                    newSubs.add(
                        GameSubstitution(
                            id = seq++,
                            gameId = gameId,
                            inning = currentInning,
                            isTop = currentIsTop,
                            teamId = teamId,
                            battingOrder = order,
                            outPlayerId = orig.playerId,
                            inPlayerId = upd.playerId,
                            type = subType,
                            oldPosition = orig.position,
                            newPosition = upd.position
                        )
                    )
                    newSubRecords.add(
                        PitchRecord(
                            id = seq++,
                            gameId = gameId,
                            inning = currentInning,
                            isTop = currentIsTop,
                            batterId = orig.playerId,
                            pitcherId = curPitcherId,
                            pitchNumberInAtBat = 0,
                            pitchResult = "選手交代",
                            playResultType = "その他",
                            playResultDetail = subType,
                            outsBefore = curOuts,
                            runnerStatusBefore = curRunnerBits,
                            runnerStatusAfter = curRunnerBits,
                            eventType = PitchRecord.EVENT_SUBSTITUTION,
                            battingOrder = order,
                            isPitchCounted = false,
                            subNewPlayerId = upd.playerId,
                            memo = "${orig.position.toPositionShort()}→${upd.position.toPositionShort()}"
                        )
                    )
                } else if (orig != null && upd != null && orig.playerId == upd.playerId && orig.position != upd.position) {
                    newSubs.add(
                        GameSubstitution(
                            id = seq++,
                            gameId = gameId,
                            inning = currentInning,
                            isTop = currentIsTop,
                            teamId = teamId,
                            battingOrder = order,
                            outPlayerId = orig.playerId,
                            inPlayerId = upd.playerId,
                            type = "守備交代",
                            oldPosition = orig.position,
                            newPosition = upd.position
                        )
                    )
                    newSubRecords.add(
                        PitchRecord(
                            id = seq++,
                            gameId = gameId,
                            inning = currentInning,
                            isTop = currentIsTop,
                            batterId = orig.playerId,
                            pitcherId = curPitcherId,
                            pitchNumberInAtBat = 0,
                            pitchResult = "選手交代",
                            playResultType = "その他",
                            playResultDetail = if (upd.position == "ピッチャー") "投手交代" else "守備変更",
                            outsBefore = curOuts,
                            runnerStatusBefore = curRunnerBits,
                            runnerStatusAfter = curRunnerBits,
                            eventType = PitchRecord.EVENT_SUBSTITUTION,
                            battingOrder = order,
                            isPitchCounted = false,
                            subNewPlayerId = upd.playerId,
                            memo = "${orig.position.toPositionShort()}→${upd.position.toPositionShort()}"
                        )
                    )
                }
            }

            // DH制の投手（battingOrder == 0 && position == "ピッチャー"）交代履歴も記録
            val origDhPitcher = latestLineups.find { it.gameId == gameId && it.teamId == teamId && it.battingOrder == 0 && it.position == "ピッチャー" }
            val updDhPitcher = currentLineups.find { it.battingOrder == 0 && it.position == "ピッチャー" }
            if (origDhPitcher?.playerId != updDhPitcher?.playerId && updDhPitcher != null) {
                val outId = origDhPitcher?.playerId ?: -1L
                val oldPos = if (origDhPitcher != null) "ピッチャー" else "未設定"
                newSubs.add(
                    GameSubstitution(
                        id = seq++,
                        gameId = gameId,
                        inning = currentInning,
                        isTop = currentIsTop,
                        teamId = teamId,
                        battingOrder = 0,
                        outPlayerId = outId,
                        inPlayerId = updDhPitcher.playerId,
                        type = "投手交代",
                        oldPosition = oldPos,
                        newPosition = "ピッチャー"
                    )
                )
                newSubRecords.add(
                    PitchRecord(
                        id = seq++,
                        gameId = gameId,
                        inning = currentInning,
                        isTop = currentIsTop,
                        batterId = if (origDhPitcher != null) origDhPitcher.playerId else updDhPitcher.playerId,
                        pitcherId = updDhPitcher.playerId,
                        pitchNumberInAtBat = 0,
                        pitchResult = "選手交代",
                        playResultType = "その他",
                        playResultDetail = "投手交代",
                        outsBefore = curOuts,
                        runnerStatusBefore = curRunnerBits,
                        runnerStatusAfter = curRunnerBits,
                        eventType = PitchRecord.EVENT_SUBSTITUTION,
                        battingOrder = 0,
                        isPitchCounted = false,
                        subNewPlayerId = updDhPitcher.playerId,
                        memo = if (origDhPitcher != null) "投→投" else "未設定→投"
                    )
                )
            }

            // 他チームのラインナップを保持したまま保存する
            val otherTeamLineups = latestLineups.filter { it.gameId == gameId && it.teamId != teamId }
            repository.insertLineups(otherTeamLineups + currentLineups.toList())
            if (newSubs.isNotEmpty()) {
                repository.insertSubstitutions(newSubs)
            }
            newSubRecords.forEach { repository.insertPitchRecord(it) }
            AppToast.show("守備配置・選手交代を保存しました")
            onBack()
            } finally {
                isSaving = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "${team?.name ?: "守備側"} 守備・選手交代",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (hasChanges) showUnsavedDialog = true else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                },
                actions = {
                    TextButton(onClick = { saveAndExit() }, enabled = !isSaving) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        if (teamId == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
            val effectiveSelectedPlayerId = if (isRotationMode) rotationPlayerIds.lastOrNull() else selectedPlayerId

            // モード切替（通常入替・交代 / ローテーション入替）
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                FilterChip(
                    selected = !isRotationMode,
                    onClick = {
                        if (isRotationMode) {
                            isRotationMode = false
                            rotationPlayerIds.clear()
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "通常入替・交代",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
                FilterChip(
                    selected = isRotationMode,
                    onClick = {
                        if (!isRotationMode) {
                            isRotationMode = true
                            selectedPlayerId = null
                            selectedEmptyPosition = null
                            selectedEmptyOrder = null
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "ローテーション入替",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            }

            if (isRotationMode) {
                // ローテーション選択順パネル（1 → 2 → 3 番号バッジ＋確定ボタン）
                FlatSectionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    borderColor = if (rotationPlayerIds.size >= 2) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(
                            text = if (rotationPlayerIds.isEmpty()) {
                                "出場中の選手を2人以上順番にタップ（1→2→3の順に守備位置を玉突き移動）"
                            } else {
                                "選択順に守備位置を玉突きシフト（タップで解除）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (rotationPlayerIds.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                rotationPlayerIds.forEachIndexed { idx, pid ->
                                    val player = teamPlayers.find { it.id == pid }
                                    val curPos = currentLineups.find { it.playerId == pid }?.position?.toPositionShort().orEmpty()
                                    val nextPid = rotationPlayerIds[(idx + 1) % rotationPlayerIds.size]
                                    val nextPos = currentLineups.find { it.playerId == nextPid }?.position?.toPositionShort().orEmpty()

                                    Surface(
                                        onClick = { rotationPlayerIds.remove(pid) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                            Text(
                                                text = if (rotationPlayerIds.size >= 2 && curPos.isNotBlank() && nextPos.isNotBlank()) {
                                                    "${player?.name ?: "選手"} ($curPos→$nextPos)"
                                                } else {
                                                    "${player?.name ?: "選手"}${if (curPos.isNotBlank()) " ($curPos)" else ""}"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (idx < rotationPlayerIds.lastIndex) {
                                        Text(
                                            text = "→",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { rotationPlayerIds.clear() },
                                enabled = rotationPlayerIds.isNotEmpty()
                            ) {
                                Text("クリア")
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Button(
                                onClick = { applyRotation() },
                                enabled = rotationPlayerIds.size >= 2,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("確定 (${rotationPlayerIds.size}人)")
                            }
                        }
                    }
                }
            } else {
                // 操作案内（通常モード）
                val currentEmptyPosition = selectedEmptyPosition
                val hasActiveSelection = selectedPlayerId != null || currentEmptyPosition != null || selectedEmptyOrder != null
                val guidanceText = when {
                    currentEmptyPosition != null ->
                        "未設定（${currentEmptyPosition.toPositionShort()}）に配置する選手をタップしてください"
                    selectedEmptyOrder != null -> {
                        val slotLabel = if (selectedEmptyOrder == 0) "投手" else "${selectedEmptyOrder}番"
                        "未設定（${slotLabel}）に配置する選手をタップしてください"
                    }
                    selectedPlayerId != null -> {
                        val selPlayer = teamPlayers.find { it.id == selectedPlayerId }
                        "「${selPlayer?.name ?: "選択中の選手"}」の交代相手または未設定枠をタップ → 交代・配置が実行されます"
                    }
                    else -> "入れ替えまたは交代したい選手（または未設定枠）をタップしてください"
                }
                Surface(
                    color = if (!hasActiveSelection)
                        MaterialTheme.colorScheme.primaryContainer
                    else
                        com.example.baseballscoresheet.theme.PitchWarningOrange.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = guidanceText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (!hasActiveSelection)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            com.example.baseballscoresheet.theme.PitchWarningOrange,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            val isGameDHActive = !isTeeBall && currentLineups.any { it.position == "ＤＨ" && isActiveLineup(it) }

            GroundFieldView(
                lineups = currentLineups,
                teamPlayers = teamPlayers,
                selectedPlayerId = effectiveSelectedPlayerId,
                selectedEmptyPosition = if (isRotationMode) null else selectedEmptyPosition,
                pulseAlpha = pulseAlpha,
                onPlayerTapped = { onPlayerTapped(it) },
                onPositionTapped = { onEmptyPositionTapped(it) },
                isSwapCandidate = { isSwapCandidate(it) },
                useDH = isGameDHActive,
                isTeeBall = isTeeBall,
                isTossBall = isTossBall
            )

            if (!isTeeBall) {
                // DH（指名打者）枠
                val dhItem = currentLineups.find { it.position == "ＤＨ" && isActiveLineup(it) }
                val dhPlayer = teamPlayers.find { it.id == dhItem?.playerId }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "指名打者 (DH):",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    if (dhPlayer != null) {
                        val isSelected = effectiveSelectedPlayerId != null && effectiveSelectedPlayerId == dhPlayer.id
                        val isCandidate = (effectiveSelectedPlayerId != null || selectedEmptyPosition != null) && isSwapCandidate(dhPlayer.id)
                        PositionCard(
                            positionName = "ＤＨ",
                            player = dhPlayer,
                            battingOrder = dhItem?.battingOrder,
                            isSelected = isSelected,
                            isSwapCandidate = isCandidate,
                            pulseAlpha = pulseAlpha,
                            onClick = { onPlayerTapped(dhPlayer.id) },
                            modifier = Modifier.size(width = 82.dp, height = 44.dp)
                        )
                    } else {
                        val isDhEmptySelected = !isRotationMode && selectedEmptyPosition == "ＤＨ"
                        Box(
                            modifier = Modifier
                                .size(width = 82.dp, height = 44.dp)
                                .border(
                                    width = if (isDhEmptySelected) 2.5.dp else 1.dp,
                                    color = if (isDhEmptySelected) Color(0xFFFF9800) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .background(
                                    color = if (isDhEmptySelected) Color(0xFFFF9800).copy(alpha = 0.12f) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onEmptyPositionTapped("ＤＨ") },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "未設定",
                                fontSize = 10.sp,
                                color = if (isDhEmptySelected) Color(0xFFC2410C) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 打順リスト
            Text(
                text = "打順リスト (1〜${maxBattingOrder}番)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
            ) {
                BattingOrderList(
                    lineups = currentLineups,
                    teamPlayers = teamPlayers,
                    selectedPlayerId = effectiveSelectedPlayerId,
                    selectedEmptyOrder = if (isRotationMode) null else selectedEmptyOrder,
                    pulseAlpha = pulseAlpha,
                    draggingOrder = null,
                    dragOverOrder = null,
                    onPlayerTapped = { onPlayerTapped(it) },
                    onEmptySlotTapped = { onEmptyOrderTapped(it) },
                    isSwapCandidate = { isSwapCandidate(it) },
                    useDH = isGameDHActive,
                    maxBattingOrder = maxBattingOrder,
                    canReorder = false
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 控え選手リスト
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "控え選手一覧",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = {
                        newBenchName = ""
                        newBenchNum = ""
                        showAddBenchDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("＋ 控え選手を追加", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            val benchLineups = currentLineups.filter { !isActiveLineup(it) }
            val benchPlayers = teamPlayers.filter { p -> benchLineups.any { it.playerId == p.id } }

            BenchPlayerList(
                benchPlayers = benchPlayers,
                selectedPlayerId = effectiveSelectedPlayerId,
                hasExternalSelection = !isRotationMode && (selectedEmptyPosition != null || selectedEmptyOrder != null),
                pulseAlpha = pulseAlpha,
                onPlayerTapped = { onPlayerTapped(it) },
                isSwapCandidate = { isSwapCandidate(it) },
                onToggleRest = {},
                simulatorLineups = currentLineups
            )
            }
        }

        if (showAddBenchDialog) {
            var isAddingBench by remember { mutableStateOf(false) }
            AppFormBottomSheet(
                title = "${team?.name ?: "チーム"} の控え選手を追加",
                onDismiss = { if (!isAddingBench) showAddBenchDialog = false },
                confirmText = "追加",
                confirmEnabled = !isAddingBench,
                onConfirm = {
                    if (isAddingBench) return@AppFormBottomSheet
                    isAddingBench = true
                    scope.launch {
                        try {
                            val nextNum = newBenchNum.toIntOrNull() ?: Player.UNIFORM_NUMBER_NONE
                            val resolvedName = newBenchName.trim().ifBlank { "${team?.abbreviation ?: "控え"}#${teamPlayers.size + 1}" }
                            val newId = (repository.players.value.maxOfOrNull { it.id } ?: 0L) + 1L
                            val newPlayer = Player(
                                id = newId,
                                teamId = teamId,
                                name = resolvedName,
                                kana = "",
                                defaultUniformNumber = nextNum,
                                throwBat = "右投右打",
                                defaultPosition = "控え",
                                isTemporary = team?.isMyTeam != true
                            )
                            repository.insertPlayerWithCurrentSeason(newPlayer)
                            currentLineups.add(
                                GameLineup(
                                    gameId = gameId,
                                    playerId = newId,
                                    teamId = teamId,
                                    battingOrder = 0,
                                    position = "控え",
                                    isStarter = false
                                )
                            )
                            hasChanges = true
                            showAddBenchDialog = false
                            AppToast.show("控え選手「$resolvedName」を追加しました")
                        } finally {
                            isAddingBench = false
                        }
                    }
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "相手チームや当日追加の控え選手をその場で登録できます（空欄でも自動命名）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newBenchName,
                        onValueChange = { newBenchName = it },
                        label = { Text("選手名（任意）") },
                        singleLine = true,
                        shape = AppInputFieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newBenchNum,
                        onValueChange = { v -> newBenchNum = v.filter { it.isDigit() }.take(3) },
                        label = { Text("背番号（任意）") },
                        singleLine = true,
                        shape = AppInputFieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (showUnsavedDialog) {
            UnsavedChangesDialog(
                onDiscard = {
                    showUnsavedDialog = false
                    onBack()
                },
                onDismiss = { showUnsavedDialog = false },
                onSaveAndExit = {
                    showUnsavedDialog = false
                    saveAndExit()
                },
                title = "変更を保存しますか？",
                message = "編集中の内容が保存されていません。\nこのまま戻ると変更内容が破棄されます。"
            )
        }
    }
}
