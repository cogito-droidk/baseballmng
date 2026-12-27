package com.example.baseballscoresheet.ui.score

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

@Stable
internal class ScoreEntryDialogHostState {
    var activePlaySheetRequest by mutableStateOf<Pair<PlayCategory, String?>?>(null)
    var activePlaySheetStartOnRunner by mutableStateOf(false)
    var activePlaySheetStartOnField by mutableStateOf(false)
    var showStrikeoutDialog by mutableStateOf(false)
    var showYouthQuickPlaySheet by mutableStateOf(false)
    var showRunnerEventSheet by mutableStateOf(false)
    var pendingRunnerSheetRecordCount by mutableStateOf<Int?>(null)
    var runnerEventInitialBase by mutableStateOf<Int?>(null)
    var runnerEventContext by mutableStateOf(RunnerEventContext.GENERAL)
    var runnerEventInitialName by mutableStateOf<String?>(null)
    var showPickoffDialog by mutableStateOf(false)
    var showHistorySheet by mutableStateOf(false)
    var historyFilterMode by mutableIntStateOf(0)
    var historyViewMode by mutableIntStateOf(0)
    var showLiveSheetDialog by mutableStateOf(false)
    var showFlickGuideDialog by mutableStateOf(false)
    var showOverflowMenu by mutableStateOf(false)
    var showLocalSettingsDialog by mutableStateOf(false)
    var showFinishGameConfirm by mutableStateOf(false)
    var showFinishPendingConfirm by mutableStateOf(false)
    var showPendingCheckSheet by mutableStateOf(false)
    var showPitchConditionSheet by mutableStateOf(false)
    var showChangeConfirm by mutableStateOf(false)
    var showTieBreakerDialog by mutableStateOf(false)
    var isRegulationTiePrompt by mutableStateOf(false)
    var promptedTieBreakerInnings by mutableStateOf<Set<Int>>(emptySet())
    var showRosterEditDialog by mutableStateOf(false)
    var editingPlayerTarget by mutableStateOf<Pair<Player, String>?>(null)
    var showSubstitutionMenuSheet by mutableStateOf(false)
    var showQuickPitcherSelect by mutableStateOf(false)
    var showQuickBatterSelect by mutableStateOf(false)
    var quickRunnerSelectBase by mutableStateOf<Int?>(null)
    var showWalkoffDialog by mutableStateOf(false)
    var walkoffDismissed by mutableStateOf(false)
    var showAssistSettingsSheet by mutableStateOf(false)
    var showRetroactiveSubSheet by mutableStateOf(false)

    val hasAnyModalOpen: Boolean
        get() = listOf(
            activePlaySheetRequest != null,
            showStrikeoutDialog,
            showYouthQuickPlaySheet,
            showRunnerEventSheet,
            showPickoffDialog,
            showHistorySheet,
            showLiveSheetDialog,
            showFlickGuideDialog,
            showOverflowMenu,
            showLocalSettingsDialog,
            showFinishGameConfirm,
            showFinishPendingConfirm,
            showPendingCheckSheet,
            showPitchConditionSheet,
            showChangeConfirm,
            showTieBreakerDialog,
            showRosterEditDialog,
            editingPlayerTarget != null,
            showSubstitutionMenuSheet,
            showQuickPitcherSelect,
            showQuickBatterSelect,
            quickRunnerSelectBase != null,
            showWalkoffDialog,
            showAssistSettingsSheet,
            showRetroactiveSubSheet
        ).any { it }

    fun openPlaySheet(
        category: PlayCategory,
        detail: String?,
        startOnRunnerStep: Boolean = false,
        startOnFieldStep: Boolean = false
    ) {
        activePlaySheetStartOnRunner = startOnRunnerStep
        activePlaySheetStartOnField = startOnFieldStep
        activePlaySheetRequest = category to detail
    }
}

@Composable
internal fun ScoreEntryDialogsHost(
    gameId: Long,
    game: Game,
    state: ScoreEntryUiState,
    appSettings: AppSettings,
    vm: ScoreEntryViewModel,
    dialogState: ScoreEntryDialogHostState,
    visitorAbbr: String,
    homeAbbr: String,
    isRunLimitReached: Boolean,
    durationMinutes: Int,
    maxInnings: Int,
    changeRuleRunsLimit: Int?,
    batterAroundChangeEnabled: Boolean,
    pitchLimitWarning: Int,
    pitchLimitMax: Int,
    onNavigateToPositionEdit: (Boolean) -> Unit,
    onGameFinished: (Long) -> Unit
) {
    PlayAndRunnerSheetsHost(
        state = state,
        appSettings = appSettings,
        vm = vm,
        dialogState = dialogState
    )
    ScoreEntryHistoryAndEditHost(
        state = state,
        vm = vm,
        dialogState = dialogState
    )
    SubstitutionAndPlayerDialogsHost(
        game = game,
        state = state,
        vm = vm,
        dialogState = dialogState,
        onNavigateToPositionEdit = onNavigateToPositionEdit
    )
    GameControlDialogsHost(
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
        onGameFinished = onGameFinished
    )
}

@Composable
private fun PlayAndRunnerSheetsHost(
    state: ScoreEntryUiState,
    appSettings: AppSettings,
    vm: ScoreEntryViewModel,
    dialogState: ScoreEntryDialogHostState
) {
    val context = LocalContext.current
    val live = state.liveState

    dialogState.activePlaySheetRequest?.let { (cat, initialDetail) ->
        PlayResultBottomSheet(
            initialCategory = cat,
            initialDetail = initialDetail,
            startOnRunnerStep = dialogState.activePlaySheetStartOnRunner,
            startOnFieldStep = dialogState.activePlaySheetStartOnField,
            scoreInputMode = appSettings.scoreInputMode,
            outs = live.outs,
            batterName = state.currentBatter?.name ?: "${state.currentBattingOrderNumber}番打者",
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            onDismiss = { dialogState.activePlaySheetRequest = null },
            onConfirm = { input ->
                vm.recordPlayResult(input)
                dialogState.activePlaySheetRequest = null
            },
            onConfirmAndContinueRunner = { input ->
                dialogState.pendingRunnerSheetRecordCount = state.pitchRecords.size
                vm.recordPlayResult(input)
                dialogState.activePlaySheetRequest = null
                dialogState.runnerEventInitialBase = null
                dialogState.runnerEventContext = resolveRunnerEventContextForPlay(input.detail)
                dialogState.runnerEventInitialName = null
            }
        )
    }

    LaunchedEffect(dialogState.pendingRunnerSheetRecordCount, state.pitchRecords.size, state.hasRunners) {
        val pendingCount = dialogState.pendingRunnerSheetRecordCount ?: return@LaunchedEffect
        if (state.pitchRecords.size > pendingCount) {
            dialogState.pendingRunnerSheetRecordCount = null
            if (state.hasRunners) {
                dialogState.showRunnerEventSheet = true
            }
        }
    }

    if (dialogState.showFlickGuideDialog) {
        FlickOperationGuideDialog(
            onDismiss = { dialogState.showFlickGuideDialog = false }
        )
    }

    if (dialogState.showPickoffDialog) {
        val runnersList = listOfNotNull(
            state.runner1Player?.let { 1 to it },
            state.runner2Player?.let { 2 to it },
            state.runner3Player?.let { 3 to it }
        )
        AppFormBottomSheet(
            title = "牽制を記録",
            onDismiss = { dialogState.showPickoffDialog = false },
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
                            dialogState.showPickoffDialog = false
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
                        dialogState.showPickoffDialog = false
                        dialogState.runnerEventInitialBase = runnersList.firstOrNull()?.first
                        dialogState.runnerEventContext = RunnerEventContext.PICKOFF
                        dialogState.runnerEventInitialName = "牽制死"
                        dialogState.showRunnerEventSheet = true
                    },
                    enabled = runnersList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("牽制死を記録")
                }
                OutlinedButton(
                    onClick = {
                        dialogState.showPickoffDialog = false
                        dialogState.runnerEventInitialBase = runnersList.firstOrNull()?.first
                        dialogState.runnerEventContext = RunnerEventContext.PICKOFF
                        dialogState.runnerEventInitialName = "けん制悪送球"
                        dialogState.showRunnerEventSheet = true
                    },
                    enabled = runnersList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("けん制悪送球・捕球ミス（E1 / E3等）")
                }
            }
        }
    }

    if (dialogState.showRunnerEventSheet) {
        RunnerEventBottomSheet(
            outs = live.outs,
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            initialSelectedBase = dialogState.runnerEventInitialBase,
            context = dialogState.runnerEventContext,
            initialEventName = dialogState.runnerEventInitialName,
            currentBalls = live.balls,
            currentStrikes = live.strikes,
            onDismiss = { dialogState.showRunnerEventSheet = false },
            onConfirm = { input ->
                vm.recordRunnerEvent(input)
                dialogState.showRunnerEventSheet = false
            },
            onConfirmAndContinue = { input ->
                vm.recordRunnerEvent(input)
                dialogState.runnerEventInitialBase = null
                dialogState.runnerEventContext = RunnerEventContext.AFTER_BATTED_PLAY
                dialogState.runnerEventInitialName = null
            },
            onRequestPinchRunner = { base ->
                dialogState.quickRunnerSelectBase = base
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

    if (dialogState.showLiveSheetDialog) {
        LiveScoreSheetPreviewDialog(
            state = state,
            onDismiss = { dialogState.showLiveSheetDialog = false }
        )
    }

    if (dialogState.showYouthQuickPlaySheet) {
        YouthQuickPlaySheet(
            outs = live.outs,
            balls = live.balls,
            strikes = live.strikes,
            runner1 = state.runner1Player,
            runner2 = state.runner2Player,
            runner3 = state.runner3Player,
            onDismiss = { dialogState.showYouthQuickPlaySheet = false },
            onDroppedThirdStrikeSafe = {
                if (state.hasRunners) {
                    dialogState.openPlaySheet(PlayCategory.WALK_OTHER, "振り逃げ(セーフ)", startOnRunnerStep = true)
                } else {
                    vm.recordQuickDroppedThirdStrike(isSafe = true)
                    Toast.makeText(context, "振り逃げ（セーフ）を記録しました", Toast.LENGTH_SHORT).show()
                }
            },
            onDroppedThirdStrikeOut = {
                if (state.hasRunners) {
                    dialogState.openPlaySheet(PlayCategory.WALK_OTHER, "振り逃げ(アウト)", startOnRunnerStep = true)
                } else {
                    vm.recordQuickDroppedThirdStrike(isSafe = false)
                    Toast.makeText(context, "振り逃げ（アウト）を記録しました", Toast.LENGTH_SHORT).show()
                }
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
            onFoulFlyDropError = { fielder ->
                vm.recordFoulFlyDropError(fielder)
                Toast.makeText(context, "ファウルフライ落球エラー(E$fielder)を記録しました", Toast.LENGTH_SHORT).show()
            },
            onCatcherInterference = {
                vm.recordQuickCatcherInterference()
                Toast.makeText(context, "打撃妨害を記録しました", Toast.LENGTH_SHORT).show()
            },
            onAppealOut = { base ->
                vm.recordQuickAppealOut(base)
                Toast.makeText(context, "${base}塁走者の離塁アウトを記録しました", Toast.LENGTH_SHORT).show()
            },
            onOverCountStrikeContinue = {
                vm.recordOverCountContinuePitch("ストライク")
                Toast.makeText(context, "ストライク（続行・カウント誤り）を記録しました", Toast.LENGTH_SHORT).show()
            },
            onOverCountBallContinue = {
                vm.recordOverCountContinuePitch("ボール")
                Toast.makeText(context, "ボール（続行・カウント誤り）を記録しました", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (dialogState.showStrikeoutDialog) {
        val canUncaught = live.outs == 2 || live.runner1 == null
        StrikeoutDecisionBottomSheet(
            canUncaught = canUncaught,
            hasRunners = state.hasRunners,
            onSelectStrikeout = { detail, subType ->
                val isUncaught = detail == "振り逃げ(セーフ)" || detail == "振り逃げ(アウト)"
                if (isUncaught && state.hasRunners) {
                    dialogState.showStrikeoutDialog = false
                    dialogState.openPlaySheet(PlayCategory.WALK_OTHER, detail, startOnRunnerStep = true)
                } else {
                    vm.recordPitch("ストライク", pitchSubType = subType, strikeoutDetail = detail)
                    dialogState.showStrikeoutDialog = false
                }
            },
            onOpenDetailSheet = {
                dialogState.showStrikeoutDialog = false
                dialogState.openPlaySheet(PlayCategory.OUT, "空振り三振")
            },
            onContinueOverCount = {
                vm.recordOverCountContinuePitch("ストライク")
                Toast.makeText(context, "ストライク（続行・カウント誤り）を記録しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { dialogState.showStrikeoutDialog = false }
        )
    }
}

@Composable
private fun SubstitutionAndPlayerDialogsHost(
    game: Game,
    state: ScoreEntryUiState,
    vm: ScoreEntryViewModel,
    dialogState: ScoreEntryDialogHostState,
    onNavigateToPositionEdit: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val live = state.liveState

    dialogState.editingPlayerTarget?.let { (player, roleTitle) ->
        QuickPlayerEditDialog(
            player = player,
            roleTitle = roleTitle,
            onDismiss = { dialogState.editingPlayerTarget = null },
            onSave = { newName, newNum ->
                vm.quickEditPlayer(player, newName, newNum, null)
                dialogState.editingPlayerTarget = null
                Toast.makeText(context, "選手情報を更新しました", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (dialogState.showSubstitutionMenuSheet) {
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
            onSelectPinchHitter = { dialogState.showQuickBatterSelect = true },
            onSelectPinchRunner = { base -> dialogState.quickRunnerSelectBase = base },
            onSelectPitcherChange = { dialogState.showQuickPitcherSelect = true },
            onOpenDefensePositionEdit = { onNavigateToPositionEdit(live.isTop) },
            onOpenRetroactiveSub = { dialogState.showRetroactiveSubSheet = true },
            onDismiss = { dialogState.showSubstitutionMenuSheet = false }
        )
    }

    if (dialogState.showRetroactiveSubSheet) {
        val defenseTeamId = if (live.isTop) game.homeTeamId else game.visitorTeamId
        val defenseTeamName = (if (live.isTop) state.homeTeam else state.visitorTeam)?.name ?: "守備側"
        RetroactiveSubstitutionSheet(
            gameId = game.id,
            defenseTeamId = defenseTeamId,
            defenseTeamName = defenseTeamName,
            isTopDefense = live.isTop,
            allPitchRecords = state.pitchRecords,
            allSubstitutions = state.substitutions,
            allLineups = state.lineups,
            teamPlayers = state.gameRosterForTeam(defenseTeamId),
            allPlayers = state.allPlayers,
            onApply = { req ->
                dialogState.showRetroactiveSubSheet = false
                vm.applyRetroactiveSubstitution(req) { result ->
                    if (result.affectedRecordIds.isNotEmpty()) {
                        Toast.makeText(
                            context,
                            "${result.affectedRecordIds.size}件の記録を遡及修正しました（Undoで元に戻せます）",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onDismiss = { dialogState.showRetroactiveSubSheet = false }
        )
    }

    if (dialogState.showRosterEditDialog) {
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
            onDismiss = { dialogState.showRosterEditDialog = false }
        )
    }

    if (dialogState.showQuickPitcherSelect) {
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
                dialogState.showQuickPitcherSelect = false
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
                dialogState.showQuickPitcherSelect = false
                Toast.makeText(context, "新しい投手を追加して交代しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { dialogState.showQuickPitcherSelect = false }
        )
    }

    if (dialogState.showQuickBatterSelect) {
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
                dialogState.showQuickBatterSelect = false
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
                dialogState.showQuickBatterSelect = false
                Toast.makeText(context, "新しい選手を代打に起用しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { dialogState.showQuickBatterSelect = false }
        )
    }

    dialogState.quickRunnerSelectBase?.let { base ->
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
                dialogState.quickRunnerSelectBase = null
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
                dialogState.quickRunnerSelectBase = null
                Toast.makeText(context, "新しい選手を代走に起用しました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { dialogState.quickRunnerSelectBase = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameControlDialogsHost(
    gameId: Long,
    game: Game,
    state: ScoreEntryUiState,
    appSettings: AppSettings,
    vm: ScoreEntryViewModel,
    dialogState: ScoreEntryDialogHostState,
    visitorAbbr: String,
    homeAbbr: String,
    isRunLimitReached: Boolean,
    durationMinutes: Int,
    maxInnings: Int,
    changeRuleRunsLimit: Int?,
    batterAroundChangeEnabled: Boolean,
    pitchLimitWarning: Int,
    pitchLimitMax: Int,
    onGameFinished: (Long) -> Unit
) {
    val context = LocalContext.current
    val live = state.liveState

    if (dialogState.showChangeConfirm) {
        val changeTitle = if (isRunLimitReached && changeRuleRunsLimit != null) {
            "${changeRuleRunsLimit}点チェンジを行いますか？"
        } else {
            "攻守交代を行いますか？"
        }
        AlertDialog(
            onDismissRequest = { dialogState.showChangeConfirm = false },
            title = { Text(changeTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("現在の攻撃（${live.inning}回${if (live.isTop) "表" else "裏"}）を終了し、次の攻撃へ移ります。")
                    OutlinedButton(
                        onClick = {
                            dialogState.showChangeConfirm = false
                            dialogState.showTieBreakerDialog = true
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
                    dialogState.showChangeConfirm = false
                }) {
                    Text("攻守交代")
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogState.showChangeConfirm = false }) { Text("キャンセル") }
            }
        )
    }

    // 規定イニング裏終了・同点時のタイブレーク案内シート自動表示（#51）
    androidx.compose.runtime.LaunchedEffect(
        live.inning,
        live.isTop,
        live.outs,
        live.runner1,
        live.runner2,
        live.runner3,
        live.visitorTotalRuns,
        live.homeTotalRuns,
        maxInnings,
        game.isFinished,
        state.pitchRecords.size
    ) {
        if (!game.isFinished && !dialogState.hasAnyModalOpen) {
            val currentHalfRecords = state.pitchRecords.filter { it.inning == live.inning && it.isTop == live.isTop }
            val shouldPrompt = TieBreakerGuideLogic.shouldAutoPromptRegulationTie(
                inning = live.inning,
                isTop = live.isTop,
                outs = live.outs,
                hasAnyRunner = live.runner1 != null || live.runner2 != null || live.runner3 != null,
                visitorRuns = live.visitorTotalRuns,
                homeRuns = live.homeTotalRuns,
                maxInnings = maxInnings,
                alreadyPromptedInnings = dialogState.promptedTieBreakerInnings,
                pitchRecordsInCurrentHalf = currentHalfRecords
            )
            if (shouldPrompt) {
                dialogState.promptedTieBreakerInnings = dialogState.promptedTieBreakerInnings + live.inning
                dialogState.isRegulationTiePrompt = true
                dialogState.showTieBreakerDialog = true
            }
        }
    }

    if (dialogState.showTieBreakerDialog) {
        val attackTeamId = if (live.isTop) game.visitorTeamId else game.homeTeamId
        val activeOrder = remember(state.lineups, attackTeamId) {
            GameStateReducer.getTeamOrder(state.lineups, attackTeamId)
        }
        val currentBatterIndex = if (live.isTop) live.visitorBatterIndex else live.homeBatterIndex
        val wasRegulationPrompt = dialogState.isRegulationTiePrompt
        TieBreakerStartSheet(
            inning = live.inning,
            isTop = live.isTop,
            visitorAbbr = visitorAbbr,
            homeAbbr = homeAbbr,
            visitorRuns = live.visitorTotalRuns,
            homeRuns = live.homeTotalRuns,
            tournamentDefault = game.tieBreakerDefault,
            activeOrder = activeOrder,
            players = state.allPlayers,
            currentBatterIndex = currentBatterIndex,
            isRegulationTiePrompt = wasRegulationPrompt,
            onStartTieBreaker = { preset, customStartIdx, customInitialOuts ->
                vm.startTieBreakerPreset(
                    preset = preset,
                    customStartBatterIndex = customStartIdx,
                    customInitialOuts = customInitialOuts
                )
                dialogState.showTieBreakerDialog = false
                dialogState.isRegulationTiePrompt = false
                Toast.makeText(context, "タイブレーク（${preset.memoLabel}）を配置しました", Toast.LENGTH_SHORT).show()
            },
            onContinueNormalExtra = {
                dialogState.showTieBreakerDialog = false
                dialogState.isRegulationTiePrompt = false
            },
            onFinishGame = {
                dialogState.showTieBreakerDialog = false
                dialogState.isRegulationTiePrompt = false
                dialogState.showFinishGameConfirm = true
            },
            onDismiss = {
                dialogState.showTieBreakerDialog = false
                dialogState.isRegulationTiePrompt = false
            }
        )
    }

    if (dialogState.showPitchConditionSheet) {
        val pitcher = state.currentPitcher
        PitcherConditionBottomSheet(
            records = state.pitchRecords,
            pitcherId = pitcher?.id ?: -1L,
            pitcherName = pitcher?.name ?: "投手",
            pitchLimitMax = pitchLimitMax,
            onDismiss = { dialogState.showPitchConditionSheet = false }
        )
    }

    if (dialogState.showFinishPendingConfirm) {
        PendingPlayFinishConfirmDialog(
            pendingCount = state.pendingRecords.size,
            onReviewList = {
                dialogState.showFinishPendingConfirm = false
                dialogState.showPendingCheckSheet = true
            },
            onFinishAnyway = {
                dialogState.showFinishPendingConfirm = false
                vm.finishGame(endReason = game.endReason) { onGameFinished(gameId) }
            },
            onDismiss = { dialogState.showFinishPendingConfirm = false }
        )
    }

    if (dialogState.showFinishGameConfirm) {
        var selectedEndReason by remember(game.endReason) { mutableStateOf(game.endReason) }
        AlertDialog(
            onDismissRequest = { dialogState.showFinishGameConfirm = false },
            title = { Text("試合を終了しますか？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("現在のスコア（$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr）で試合を確定し、スコアシート詳細画面へ移動します。")
                    if (state.pendingRecords.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "※ 要確認（保留）のプレイが ${state.pendingRecords.size} 件残っています。そのまま終了しても試合詳細画面から後から修正できます。",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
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
                        dialogState.showFinishGameConfirm = false
                        vm.finishGame(endReason = selectedEndReason) { onGameFinished(gameId) }
                    }
                ) {
                    Text("試合終了", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogState.showFinishGameConfirm = false }) { Text("キャンセル") }
            }
        )
    }

    if (dialogState.showWalkoffDialog) {
        val isActualWalkoff = live.inning in live.homeBattedInnings
        AlertDialog(
            onDismissRequest = {
                dialogState.showWalkoffDialog = false
                dialogState.walkoffDismissed = true
            },
            title = {
                Text(
                    if (isActualWalkoff) "サヨナラゲームセット"
                    else "試合終了（後攻リード・裏の攻撃不要）"
                )
            },
            text = {
                Text(
                    if (isActualWalkoff) {
                        "${live.inning}回裏、後攻チームが勝ち越しました（$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr）。試合を終了しますか？"
                    } else {
                        "${live.inning}回表終了時点で後攻チームがリードしています（$visitorAbbr ${live.visitorTotalRuns} - ${live.homeTotalRuns} $homeAbbr）。裏の攻撃を行わず試合を終了しますか？"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dialogState.showWalkoffDialog = false
                    vm.finishGame(endReason = if (isActualWalkoff) "サヨナラ" else "") {
                        onGameFinished(gameId)
                    }
                }) {
                    Text(
                        text = "試合終了にする",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    dialogState.showWalkoffDialog = false
                    dialogState.walkoffDismissed = true
                }) {
                    Text("記録を続ける")
                }
            }
        )
    }

    if (dialogState.showLocalSettingsDialog) {
        ScoreEntryLocalSettingsSheet(
            game = game,
            tournamentRules = appSettings.tournamentRules,
            durationMinutes = durationMinutes,
            maxInnings = maxInnings,
            changeRuleRunsLimit = changeRuleRunsLimit,
            batterAroundChangeEnabled = batterAroundChangeEnabled,
            pitchLimitWarning = pitchLimitWarning,
            pitchLimitMax = pitchLimitMax,
            onDurationMinutesChange = { vm.updateLocalRules(durationMinutes = it) },
            onMaxInningsChange = { vm.updateLocalRules(maxInnings = it) },
            onChangeRuleRunsLimitChange = { limit ->
                if (limit == null || limit <= 0) {
                    vm.updateLocalRules(clearChangeRuleRunsLimit = true)
                } else {
                    vm.updateLocalRules(changeRuleRunsLimit = limit)
                }
            },
            onBatterAroundChangeEnabledChange = { vm.updateLocalRules(batterAroundChangeEnabled = it) },
            onPitchLimitWarningChange = { vm.updateLocalRules(pitchLimitWarning = it) },
            onPitchLimitMaxChange = { vm.updateLocalRules(pitchLimitMax = it) },
            onApplyTournamentRule = { rule ->
                val safe = com.example.baseballscoresheet.data.TournamentRuleLogic.sanitize(rule)
                val runsLimit = safe.effectiveChangeRuleRunsLimit
                vm.updateLocalRules(
                    maxInnings = safe.maxInnings,
                    durationMinutes = safe.durationMinutes,
                    changeRuleRunsLimit = runsLimit,
                    clearChangeRuleRunsLimit = runsLimit == null,
                    batterAroundChangeEnabled = safe.batterAroundChangeEnabled,
                    pitchLimitWarning = safe.pitchLimitWarning,
                    pitchLimitMax = safe.pitchLimitMax
                )
            },
            onUpdateGameTime = { start, scheduledEnd -> vm.updateGameTime(start, scheduledEnd) },
            onDismiss = { dialogState.showLocalSettingsDialog = false }
        )
    }
}
