package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import androidx.activity.compose.BackHandler
import com.example.baseballscoresheet.ui.components.AppToast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.PlayArrow
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.SportsBaseball
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.baseballscoresheet.theme.AppSpacing
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.StepWizardFooter
import com.example.baseballscoresheet.ui.components.StepWizardItem
import com.example.baseballscoresheet.ui.components.StepWizardTabBar
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSetupScreen(
    repository: DataRepository,
    onNavigateToSimulator: (planId: Long, teamId: Long) -> Unit,
    onNavigateToPlayerManager: (teamId: Long) -> Unit,
    onStartGame: (Long) -> Unit,
    onStartFastTranscribe: ((Long) -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val games by repository.games.collectAsState()
    val dbLineups by repository.lineups.collectAsState()
    val lineupPlans by repository.lineupPlans.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    var maxInnings by rememberSaveable { mutableIntStateOf(appSettings.defaultSheetInnings) }
    var durationMinutes by rememberSaveable { mutableIntStateOf(90) }
    var noNewInningMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var changeRule5RunsEnabled by rememberSaveable { mutableStateOf(false) }
    var changeRuleRunsLimit by rememberSaveable { mutableStateOf<Int?>(null) }
    var batterAroundChangeEnabled by rememberSaveable { mutableStateOf(false) }
    var pitchLimitWarning by rememberSaveable { mutableIntStateOf(60) }
    var pitchLimitMax by rememberSaveable { mutableIntStateOf(70) }
    var battingOrderRuleName by rememberSaveable { mutableStateOf(TournamentBattingOrderRule.STANDARD.name) }
    var tieBreakerDefaultName by rememberSaveable { mutableStateOf(TournamentTieBreakerDefault.NONE.name) }
    var appliedTournamentRuleName by rememberSaveable { mutableStateOf<String?>(null) }
    var rulesExpanded by rememberSaveable { mutableStateOf(false) }
    var useFastTranscribeMode by rememberSaveable { mutableStateOf(false) }

    val battingOrderRule = remember(battingOrderRuleName) {
        TournamentBattingOrderRule.entries.find { it.name == battingOrderRuleName }
            ?: TournamentBattingOrderRule.STANDARD
    }
    var mercyRules by rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.Saver(
            save = { list -> list.joinToString(",") { "${it.inning}:${it.runDiff}" } },
            restore = { encoded ->
                if (encoded.isBlank()) {
                    emptyList()
                } else {
                    encoded.split(',').mapNotNull { part ->
                        val kv = part.split(':')
                        val inn = kv.getOrNull(0)?.toIntOrNull()
                        val diff = kv.getOrNull(1)?.toIntOrNull()
                        if (inn != null && diff != null) MercyRuleCondition(inn, diff) else null
                    }
                }
            }
        )
    ) { mutableStateOf<List<MercyRuleCondition>>(emptyList()) }
    val tieBreakerDefault = remember(tieBreakerDefaultName) {
        TournamentTieBreakerDefault.entries.find { it.name == tieBreakerDefaultName }
            ?: TournamentTieBreakerDefault.NONE
    }

    // 試合の基本情報
    var gameDate by rememberSaveable { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) }
    var startTime by rememberSaveable { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var tournamentName by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var memo by rememberSaveable { mutableStateOf("") }

    val selectableTeams = remember(teams) {
        teams.filter { it.isMyTeam || it.isSelectableOpponent }
    }
    val tournamentSuggestions = remember(games, appSettings.savedTournaments, appSettings.tournamentRules) {
        (appSettings.savedTournaments.map { it.trim() } +
            appSettings.tournamentRules.map { it.tournamentName.trim() } +
            games.map { it.tournamentName.trim() })
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val locationSuggestions = remember(games, appSettings.savedLocations) {
        (appSettings.savedLocations.map { it.trim() } + games.map { it.location.trim() })
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val memoSuggestions = remember(games) { games.map { it.memo }.filter { it.isNotEmpty() }.distinct() }
    var locationExpanded by remember { mutableStateOf(false) }
    var memoExpanded by remember { mutableStateOf(false) }
    var optionalDetailsExpanded by remember { mutableStateOf(false) }

    // 試合形式（0: 通常9人制, 1: Tボール10人, 2: トスボール10人）
    var formatType by rememberSaveable { mutableIntStateOf(0) }
    val isTeeBall = formatType == 1
    val isTossBall = formatType == 2
    val positions = remember(formatType) {
        when (formatType) {
            1 -> PositionUtils.teeBallPositions
            2 -> PositionUtils.tossBallPositions
            else -> PositionUtils.standardPositions
        }
    }

    val currentRuleState = GameSetupRuleState(
        maxInnings = maxInnings,
        durationMinutes = durationMinutes,
        noNewInningMinutes = noNewInningMinutes,
        pitchLimitWarning = pitchLimitWarning,
        pitchLimitMax = pitchLimitMax,
        changeRule5RunsEnabled = changeRule5RunsEnabled,
        changeRuleRunsLimit = changeRuleRunsLimit,
        batterAroundChangeEnabled = batterAroundChangeEnabled,
        battingOrderRule = battingOrderRule,
        ballFormat = TournamentBallFormat.fromFormatType(formatType),
        tieBreakerDefault = tieBreakerDefault,
        mercyRules = mercyRules
    )

    fun applyRuleState(newState: GameSetupRuleState) {
        val runsLimit = newState.effectiveChangeRuleRunsLimit
        maxInnings = newState.maxInnings
        durationMinutes = newState.durationMinutes
        noNewInningMinutes = newState.noNewInningMinutes
        pitchLimitWarning = newState.pitchLimitWarning
        pitchLimitMax = newState.pitchLimitMax
        changeRuleRunsLimit = runsLimit
        changeRule5RunsEnabled = runsLimit == 5
        batterAroundChangeEnabled = newState.batterAroundChangeEnabled
        mercyRules = newState.mercyRules
        battingOrderRuleName = newState.battingOrderRule.name
        formatType = newState.ballFormat.formatType
        tieBreakerDefaultName = newState.tieBreakerDefault.name
    }

    fun onTournamentNameChanged(newName: String) {
        tournamentName = newName
        val matchedRule = TournamentRuleLogic.findRuleForTournament(appSettings.tournamentRules, newName)
        if (matchedRule != null) {
            if (appliedTournamentRuleName != matchedRule.tournamentName) {
                appliedTournamentRuleName = matchedRule.tournamentName
                val applied = TournamentRuleLogic.applyTournamentRule(matchedRule)
                applyRuleState(applied)
                AppToast.show("「${matchedRule.tournamentName}」のルール（${TournamentRuleLogic.formatRuleSummary(applied)}）を自動反映しました")
            }
        } else if (appliedTournamentRuleName != null) {
            appliedTournamentRuleName = null
        }
    }

    val myTeam = teams.find { it.isMyTeam } ?: teams.firstOrNull()
    val allDivisions by repository.teamDivisions.collectAsState()
    val myTeamDivisions = remember(allDivisions, myTeam?.id) {
        val tid = myTeam?.id ?: return@remember emptyList()
        allDivisions
            .filter { it.teamId == tid && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionId by rememberSaveable { mutableStateOf<Long?>(null) }

    // 先攻 (ビジター) / 後攻 (ホーム)
    var visitorTeamName by rememberSaveable { mutableStateOf("") }
    var visitorTeamAbbr by rememberSaveable { mutableStateOf("") }
    var visitorTeamId by rememberSaveable { mutableStateOf<Long?>(null) }
    var expandedVisitor by remember { mutableStateOf(false) }

    var homeTeamName by rememberSaveable { mutableStateOf("") }
    var homeTeamAbbr by rememberSaveable { mutableStateOf("") }
    var homeTeamId by rememberSaveable { mutableStateOf<Long?>(null) }
    var expandedHome by remember { mutableStateOf(false) }

    // 自チームをデフォルトで後攻（ホーム）に割り当て
    LaunchedEffect(myTeam) {
        if (myTeam != null && homeTeamId == null && visitorTeamId == null) {
            homeTeamId = myTeam.id
            homeTeamName = myTeam.name
            homeTeamAbbr = myTeam.abbreviation
        }
    }

    var visitorPlanId by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var homePlanId by rememberSaveable { mutableLongStateOf(System.currentTimeMillis() + 1) }

    fun nextPlanId(): Long = maxOf(System.currentTimeMillis(), maxOf(visitorPlanId, homePlanId) + 1L)

    val visitorLineup = remember { mutableStateListOf<GameLineup>() }
    val homeLineup = remember { mutableStateListOf<GameLineup>() }


    // 読込モーダル用（true=先攻向け, false=後攻向け）
    var showPastGamePickerForTop by remember { mutableStateOf<Boolean?>(null) }
    var showPlanPickerForTop by remember { mutableStateOf<Boolean?>(null) }
    var showSourcePickerForTop by remember { mutableStateOf<Boolean?>(null) }
    var currentStep by rememberSaveable { mutableIntStateOf(0) }

    // ラインナップ監視
    LaunchedEffect(dbLineups, visitorTeamId, homeTeamId, visitorPlanId, homePlanId) {
        val v = dbLineups
            .filter { it.gameId == visitorPlanId && (it.battingOrder > 0 || it.isDefenseOnly) }
            .sortedWith(compareBy<GameLineup> { if (it.battingOrder > 0) it.battingOrder else Int.MAX_VALUE }.thenBy { it.playerId })
        visitorLineup.clear()
        visitorLineup.addAll(v)

        val h = dbLineups
            .filter { it.gameId == homePlanId && (it.battingOrder > 0 || it.isDefenseOnly) }
            .sortedWith(compareBy<GameLineup> { if (it.battingOrder > 0) it.battingOrder else Int.MAX_VALUE }.thenBy { it.playerId })
        homeLineup.clear()
        homeLineup.addAll(h)
    }

    // チームがDBに未登録なら登録してIDを確定する（短縮名も保存・更新）
    suspend fun ensureTeamSaved(
        name: String,
        existingId: Long?,
        fallbackName: String,
        shortName: String = ""
    ): Pair<Long, String> {
        val resolvedName = name.trim().ifBlank { fallbackName }
        val trimmedShort = shortName.trim()
        val resolvedAbbr = trimmedShort.ifEmpty { resolvedName.take(3) }
        val existingById = existingId?.let { id -> teams.find { it.id == id } }
        if (existingById != null) {
            if (!existingById.isMyTeam && trimmedShort.isNotEmpty() && existingById.abbreviation != trimmedShort) {
                repository.insertTeam(existingById.copy(abbreviation = trimmedShort))
            }
            return existingById.id to resolvedName
        }
        val matched = teams.find { it.name == resolvedName }
        if (matched != null) {
            if (!matched.isMyTeam && trimmedShort.isNotEmpty() && matched.abbreviation != trimmedShort) {
                repository.insertTeam(matched.copy(abbreviation = trimmedShort))
            }
            return matched.id to matched.name
        }
        val newId = existingId ?: System.currentTimeMillis() + (0..999).random()
        repository.insertTeam(Team(id = newId, name = resolvedName, abbreviation = resolvedAbbr))
        return newId to resolvedName
    }

    // 仮オーダーを正しくリポジトリに保存して自動生成する（相手チーム未保存バグを完全解消）
    suspend fun createTemporaryLineup(teamId: Long, teamName: String, planId: Long): List<GameLineup> {
        val allRegularPlayers = allPlayers.filter { it.teamId == teamId && !it.isTemporary }
        val activeRegularPlayers = allRegularPlayers.filter { it.isActive }
        val baseRegularPlayers = activeRegularPlayers.ifEmpty { allRegularPlayers }
        val divisionFiltered = if (teamId == myTeam?.id && selectedDivisionId != null) {
            SeasonLogic.filterPlayersByDivision(baseRegularPlayers, selectedDivisionId)
        } else {
            emptyList()
        }
        val existingRegularPlayers = divisionFiltered.ifEmpty { baseRegularPlayers }
        val existingTempPlayers = allPlayers
            .filter { it.teamId == teamId && it.isTemporary }
            .sortedBy { it.defaultUniformNumber }
        val lineupPlayers: List<Player> = if (existingRegularPlayers.isNotEmpty()) {
            existingRegularPlayers
        } else if (existingTempPlayers.size >= positions.size) {
            existingTempPlayers.take(positions.size)
        } else {
            val baseId = System.currentTimeMillis() * 10 + (10..99).random()
            val reuseCount = existingTempPlayers.size
            val generated = positions.drop(reuseCount).mapIndexed { offset, pos ->
                val num = reuseCount + offset + 1
                val p = Player(
                    id = baseId + offset,
                    teamId = teamId,
                    name = "${teamName.take(4)}#${num}",
                    kana = "",
                    defaultUniformNumber = num,
                    throwBat = "右投右打",
                    defaultPosition = pos,
                    isTemporary = true
                )
                // 相手チームであっても必ずリポジトリに保存する（試合中・スコアシートで名前/背番号が消えない）
                repository.insertPlayer(p)
                p
            }
            existingTempPlayers + generated
        }

        val assignedIds = mutableSetOf<Long>()
        val newLineups = mutableListOf<GameLineup>()
        positions.forEachIndexed { idx, pos ->
            val candidate = lineupPlayers.find { p ->
                p.id !in assignedIds && p.defaultPosition.split(",").map { it.trim() }.contains(pos)
            } ?: lineupPlayers.find { it.id !in assignedIds }
            if (candidate != null) {
                assignedIds.add(candidate.id)
                newLineups.add(
                    GameLineup(
                        gameId = planId,
                        playerId = candidate.id,
                        teamId = teamId,
                        battingOrder = idx + 1,
                        position = pos,
                        isStarter = true
                    )
                )
            }
        }
        lineupPlayers.filter { it.id !in assignedIds }.forEach { p ->
            newLineups.add(GameLineup(planId, p.id, teamId, 0, "控え", false))
        }
        repository.insertPlanLineups(planId, newLineups)
        return newLineups
    }

    val isMyTeamTop = visitorTeamId != null && visitorTeamId == myTeam?.id
    val isOpponentTop = !isMyTeamTop
    val opponentPlanId = if (isOpponentTop) visitorPlanId else homePlanId
    val opponentLineup = if (isOpponentTop) visitorLineup else homeLineup
    val opponentPositionOptions = remember(formatType) {
        when (formatType) {
            1 -> PositionUtils.teeBallPositions
            2 -> PositionUtils.tossBallPositions
            else -> PositionUtils.selectionList
        }
    }

    var quickOpponentRows by remember {
        mutableStateOf(OpponentQuickLineupLogic.createEmptyRows(positions.size))
    }
    var quickOpponentDirty by remember { mutableStateOf(false) }

    val opponentAllPlanLineups = remember(dbLineups, opponentPlanId) {
        dbLineups
            .filter { it.gameId == opponentPlanId }
            .sortedWith(
                compareBy<GameLineup>(
                    { if (!it.isDefenseOnly && it.battingOrder > 0) 0 else if (it.isDefenseOnly) 1 else 2 },
                    { if (it.battingOrder > 0) it.battingOrder else Int.MAX_VALUE },
                    { it.playerId }
                )
            )
    }

    val opponentLineupSnapshotKey = remember(opponentAllPlanLineups, allPlayers, opponentPlanId) {
        val playersById = allPlayers.associateBy { it.id }
        val slots = opponentAllPlanLineups.joinToString("|") { slot ->
            val p = playersById[slot.playerId]
            "${slot.battingOrder}:${slot.isDefenseOnly}:${slot.playerId}:${slot.position}:${slot.guestDisplayName.orEmpty()}:${p?.name.orEmpty()}:${p?.defaultUniformNumber ?: Player.UNIFORM_NUMBER_NONE}"
        }
        "$opponentPlanId#$slots"
    }

    LaunchedEffect(opponentLineupSnapshotKey, positions.size) {
        if (opponentAllPlanLineups.isNotEmpty()) {
            quickOpponentRows = OpponentQuickLineupLogic.fromLineup(
                lineup = opponentAllPlanLineups,
                allPlayers = allPlayers,
                minRows = positions.size
            )
            quickOpponentDirty = false
        } else if (!quickOpponentDirty) {
            quickOpponentRows = OpponentQuickLineupLogic.createEmptyRows(positions.size)
        }
    }

    // クイック入力行をDBの Player / GameLineup として永続化
    // 控え・助っ人守備も quickOpponentRows 側で直接管理するため existingBench は引き継がない（削除反映）
    suspend fun persistQuickOpponentLineup(
        teamId: Long,
        teamName: String,
        teamAbbr: String,
        planId: Long
    ): List<GameLineup> {
        val resolved = OpponentQuickLineupLogic.resolveForSave(
            rows = quickOpponentRows,
            teamId = teamId,
            teamAbbr = teamAbbr,
            teamName = teamName,
            planId = planId,
            existingPlayers = allPlayers,
            defaultPositions = positions,
            existingBench = emptyList()
        )
        resolved.playersToUpsert.forEach { player ->
            repository.insertPlayer(player)
        }
        repository.insertTeamPlanLineups(planId, teamId, resolved.lineups)
        quickOpponentDirty = false
        return resolved.lineups
    }

    fun shouldPersistQuickOpponent(isOpponentSide: Boolean, hasExistingStarters: Boolean): Boolean {
        if (!isOpponentSide) return false
        return quickOpponentDirty ||
            (!hasExistingStarters && OpponentQuickLineupLogic.hasAnyInput(quickOpponentRows))
    }

    // シミュレータ画面を開く前の準備
    var isOpeningSimulator by remember { mutableStateOf(false) }
    fun openSimulatorFor(isTop: Boolean) {
        if (isOpeningSimulator) return
        isOpeningSimulator = true
        scope.launch {
            try {
                val (tid, tName) = if (isTop) {
                    ensureTeamSaved(visitorTeamName, visitorTeamId, "先攻チーム", visitorTeamAbbr).also {
                        visitorTeamId = it.first; visitorTeamName = it.second
                    }
                } else {
                    ensureTeamSaved(homeTeamName, homeTeamId, "後攻チーム", homeTeamAbbr).also {
                        homeTeamId = it.first; homeTeamName = it.second
                    }
                }
                val tAbbr = if (isTop) visitorTeamAbbr else homeTeamAbbr
                val planId = if (isTop) visitorPlanId else homePlanId
                val current = dbLineups.filter { it.gameId == planId }
                if (shouldPersistQuickOpponent(isTop == isOpponentTop, current.isNotEmpty())) {
                    persistQuickOpponentLineup(
                        teamId = tid,
                        teamName = tName,
                        teamAbbr = tAbbr,
                        planId = planId
                    )
                } else if (current.isEmpty()) {
                    createTemporaryLineup(tid, tName, planId)
                }
                // 試合セットアップの一時スタメンはスタメン検討一覧（自チーム専用）へ混入させないため LineupPlan には登録しない
                onNavigateToSimulator(planId, tid)
            } finally {
                isOpeningSimulator = false
            }
        }
    }

    // 過去試合（スコアシート）または既存スタメンプランからスタメンをコピー
    fun importLineupFromSource(sourceGameOrPlanId: Long, sourceTeamId: Long, isTop: Boolean, sourceLabel: String) {
        scope.launch {
            val planId = if (isTop) visitorPlanId else homePlanId
            val targetTeamId = if (isTop) visitorTeamId else homeTeamId
            val sourceLineups = dbLineups.filter { it.gameId == sourceGameOrPlanId && it.teamId == sourceTeamId }
            if (sourceLineups.isEmpty()) {
                AppToast.show("読み込み元のスタメンが見つかりませんでした")
                return@launch
            }
            // スタメン先発者を優先しつつ現在の打順を復元
            val starters = sourceLineups.filter { it.isStarter && !it.isDefenseOnly && it.battingOrder > 0 }.sortedBy { it.battingOrder }
            val activeList = if (starters.isNotEmpty()) starters else sourceLineups.filter { !it.isDefenseOnly && it.battingOrder > 0 }.sortedBy { it.battingOrder }
            val activeIds = activeList.map { it.playerId }.toSet()
            val defenseOnlyList = sourceLineups.filter { it.isDefenseOnly && it.playerId !in activeIds }
            val defenseOnlyIds = defenseOnlyList.map { it.playerId }.toSet()
            val bench = sourceLineups.filter { it.playerId !in activeIds && it.playerId !in defenseOnlyIds }

            val tid = targetTeamId ?: sourceTeamId
            if (isTop) {
                visitorTeamId = tid
                if (visitorTeamName.isBlank()) visitorTeamName = teams.find { it.id == tid }?.name ?: "先攻"
            } else {
                homeTeamId = tid
                if (homeTeamName.isBlank()) homeTeamName = teams.find { it.id == tid }?.name ?: "後攻"
            }

            val usedOrders = mutableSetOf<Int>()
            val copied = activeList.map { l ->
                val preservedOrder = if (l.battingOrder >= 1 && l.battingOrder !in usedOrders) {
                    l.battingOrder
                } else {
                    generateSequence(1) { it + 1 }.first { it !in usedOrders }
                }
                usedOrders.add(preservedOrder)
                l.copy(gameId = planId, teamId = tid, battingOrder = preservedOrder, isStarter = true)
            } + defenseOnlyList.map { l ->
                l.copy(gameId = planId, teamId = tid, battingOrder = 0, isStarter = true, isDefenseOnly = true)
            } + bench.map { l ->
                l.copy(gameId = planId, teamId = tid, battingOrder = 0, position = "控え", isStarter = false)
            }
            repository.insertTeamPlanLineups(planId, tid, copied)
            AppToast.show("「$sourceLabel」からスタメンを読み込みました")
        }
    }

    var isStarting by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    val hasUnsavedInput = visitorLineup.isNotEmpty() ||
        homeLineup.isNotEmpty() ||
        OpponentQuickLineupLogic.hasAnyInput(quickOpponentRows) ||
        tournamentName.isNotBlank() ||
        location.isNotBlank() ||
        memo.isNotBlank()
    val handleBack: () -> Unit = {
        if (hasUnsavedInput) showDiscardDialog = true else onBack()
    }
    BackHandler(enabled = hasUnsavedInput) {
        showDiscardDialog = true
    }

    // 試合開始（スタメン未設定でも仮オーダーを自動生成して即開始できる！）
    fun startGameNow() {
        if (isStarting) return
        isStarting = true
        scope.launch {
            try {
                val (finalVisitorId, finalVisitorName) = ensureTeamSaved(visitorTeamName, visitorTeamId, "先攻チーム", visitorTeamAbbr)
                val (finalHomeId, finalHomeName) = ensureTeamSaved(homeTeamName, homeTeamId, "後攻チーム", homeTeamAbbr)

                if (finalVisitorId == finalHomeId) {
                    AppToast.show("先攻と後攻に同じチームは指定できません")
                    isStarting = false
                    return@launch
                }

                val gameId = System.currentTimeMillis()

                val visitorStarters = dbLineups.filter { it.gameId == visitorPlanId && !it.isDefenseOnly && it.battingOrder > 0 }
                    .distinctBy { it.playerId }
                val visitorStarterIds = visitorStarters.map { it.playerId }.toSet()
                val visitorBench = dbLineups.filter { it.gameId == visitorPlanId && (it.isDefenseOnly || it.battingOrder <= 0) && it.playerId !in visitorStarterIds }
                    .distinctBy { it.playerId }
                val visitorAll = if (shouldPersistQuickOpponent(isOpponentTop, visitorStarters.isNotEmpty())) {
                    persistQuickOpponentLineup(
                        teamId = finalVisitorId,
                        teamName = finalVisitorName,
                        teamAbbr = visitorTeamAbbr,
                        planId = visitorPlanId
                    )
                } else if (visitorStarters.isNotEmpty()) {
                    visitorStarters + visitorBench
                } else {
                    val temp = createTemporaryLineup(finalVisitorId, finalVisitorName, visitorPlanId)
                    val tempIds = temp.map { it.playerId }.toSet()
                    temp + visitorBench.filter { it.playerId !in tempIds }
                }

                val homeStarters = dbLineups.filter { it.gameId == homePlanId && !it.isDefenseOnly && it.battingOrder > 0 }
                    .distinctBy { it.playerId }
                val homeStarterIds = homeStarters.map { it.playerId }.toSet()
                val homeBench = dbLineups.filter { it.gameId == homePlanId && (it.isDefenseOnly || it.battingOrder <= 0) && it.playerId !in homeStarterIds }
                    .distinctBy { it.playerId }
                val homeAll = if (shouldPersistQuickOpponent(!isOpponentTop, homeStarters.isNotEmpty())) {
                    persistQuickOpponentLineup(
                        teamId = finalHomeId,
                        teamName = finalHomeName,
                        teamAbbr = homeTeamAbbr,
                        planId = homePlanId
                    )
                } else if (homeStarters.isNotEmpty()) {
                    homeStarters + homeBench
                } else {
                    val temp = createTemporaryLineup(finalHomeId, finalHomeName, homePlanId)
                    val tempIds = temp.map { it.playerId }.toSet()
                    temp + homeBench.filter { it.playerId !in tempIds }
                }

                val visitorFinal = visitorAll.map { it.copy(gameId = gameId, teamId = finalVisitorId) }
                val homeFinal = homeAll.map { it.copy(gameId = gameId, teamId = finalHomeId) }

                fun hasInvalidLineup(teamName: String, teamLineups: List<GameLineup>): Boolean {
                    val error = validateStartingLineup(
                        teamName = teamName,
                        teamLineups = teamLineups,
                        isTeeBall = isTeeBall,
                        isTossBall = isTossBall
                    )
                    if (error != null) {
                        AppToast.show(error)
                        return true
                    }
                    return false
                }
                if (hasInvalidLineup(finalVisitorName, visitorFinal) || hasInvalidLineup(finalHomeName, homeFinal)) {
                    isStarting = false
                    return@launch
                }

                val trimmedStartTime = startTime.trim()
                val scheduledEnd = if (trimmedStartTime.isNotBlank()) {
                    ScoreStatsUtils.calculateEndTime(trimmedStartTime, durationMinutes) ?: ""
                } else {
                    ""
                }

                val newGame = Game(
                    id = gameId,
                    date = gameDate,
                    homeTeamId = finalHomeId,
                    visitorTeamId = finalVisitorId,
                    location = location.trim(),
                    memo = memo.trim(),
                    tournamentName = tournamentName.trim(),
                    isFinished = false,
                    startTime = trimmedStartTime,
                    scheduledEndTime = scheduledEnd,
                    maxInnings = maxInnings,
                    durationMinutes = durationMinutes,
                    noNewInningMinutes = noNewInningMinutes,
                    changeRule5RunsEnabled = changeRule5RunsEnabled,
                    changeRuleRunsLimit = changeRuleRunsLimit,
                    batterAroundChangeEnabled = batterAroundChangeEnabled,
                    pitchLimitWarning = pitchLimitWarning,
                    pitchLimitMax = pitchLimitMax,
                    battingOrderRule = battingOrderRule,
                    tieBreakerDefault = tieBreakerDefault,
                    mercyRules = mercyRules,
                    isTeeBall = isTeeBall,
                    isTossBall = isTossBall,
                    divisionId = selectedDivisionId
                )

                repository.insertGame(newGame)
                repository.insertLineups(visitorFinal + homeFinal)
                repository.updateDefaultSheetInnings(maxInnings)
                if (useFastTranscribeMode && onStartFastTranscribe != null) {
                    onStartFastTranscribe(gameId)
                } else {
                    onStartGame(gameId)
                }
            } finally {
                isStarting = false
            }
        }
    }

    val mySideLabel = if (isMyTeamTop) "先攻（自チーム）" else "後攻（自チーム）"
    val mySideTeamName = if (isMyTeamTop) visitorTeamName.ifBlank { "先攻チーム" } else homeTeamName.ifBlank { "後攻チーム" }
    val mySideLineup = if (isMyTeamTop) visitorLineup else homeLineup
    val mySidePlanId = if (isMyTeamTop) visitorPlanId else homePlanId

    val opponentSideLabel = if (isOpponentTop) "先攻（相手）" else "後攻（相手）"
    val opponentTeamName = if (isOpponentTop) visitorTeamName.ifBlank { "先攻チーム" } else homeTeamName.ifBlank { "後攻チーム" }
    val opponentTeamAbbr = if (isOpponentTop) visitorTeamAbbr else homeTeamAbbr
    val opponentQuickEnteredCount = quickOpponentRows.count { it.hasUserInput }
    val opponentDisplayCount = if (opponentLineup.isNotEmpty()) opponentLineup.size else opponentQuickEnteredCount

    val swapTeams: () -> Unit = {
        val tmpName = visitorTeamName
        val tmpAbbr = visitorTeamAbbr
        val tmpId = visitorTeamId
        val tmpPlanId = visitorPlanId
        visitorTeamName = homeTeamName
        visitorTeamAbbr = homeTeamAbbr
        visitorTeamId = homeTeamId
        visitorPlanId = homePlanId
        homeTeamName = tmpName
        homeTeamAbbr = tmpAbbr
        homeTeamId = tmpId
        homePlanId = tmpPlanId
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "新規試合設定",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                }
            )
        },
        bottomBar = {
            when (currentStep) {
                0 -> StepWizardFooter(
                    secondaryActionText = "仮で即開始",
                    secondaryLeadingIcon = Icons.Outlined.PlayArrow,
                    secondaryEnabled = !isStarting,
                    onSecondaryAction = { startGameNow() },
                    primaryActionText = "次へ：自チーム",
                    primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                    onPrimaryAction = { currentStep = 1 }
                )
                1 -> StepWizardFooter(
                    secondaryActionText = "戻る",
                    secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                    onSecondaryAction = { currentStep = 0 },
                    primaryActionText = "次へ：相手・開始",
                    primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                    onPrimaryAction = { currentStep = 2 }
                )
                else -> StepWizardFooter(
                    secondaryActionText = "戻る",
                    secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                    onSecondaryAction = { currentStep = 1 },
                    primaryActionText = if (useFastTranscribeMode && onStartFastTranscribe != null) {
                        "高速転記を開始"
                    } else {
                        "プレイボール"
                    },
                    primaryLeadingIcon = Icons.Outlined.SportsBaseball,
                    isPrimaryLoading = isStarting,
                    onPrimaryAction = { startGameNow() }
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                StepWizardTabBar(
                    steps = listOf(
                        StepWizardItem(label = "試合・相手"),
                        StepWizardItem(
                            label = "自チーム",
                            badgeText = mySideLineup.size.takeIf { it > 0 }?.let { "${it}名" }
                        ),
                        StepWizardItem(
                            label = "相手・開始",
                            badgeText = opponentDisplayCount.takeIf { it > 0 }?.let { "${it}名" }
                        )
                    ),
                    currentStep = currentStep,
                    onStepSelected = { currentStep = it }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    when (currentStep) {
                        0 -> GameSetupStep1BasicContent(
                            formatType = formatType,
                            onFormatTypeChange = { formatType = it },
                            myTeamDivisions = myTeamDivisions,
                            selectedDivisionId = selectedDivisionId,
                            onSelectDivision = { selectedDivisionId = it },
                            tournamentName = tournamentName,
                            onTournamentNameChange = { onTournamentNameChanged(it) },
                            tournamentSuggestions = tournamentSuggestions,
                            currentRuleState = currentRuleState,
                            appliedTournamentRuleName = appliedTournamentRuleName,
                            rulesExpanded = rulesExpanded,
                            onToggleRulesExpanded = { rulesExpanded = !rulesExpanded },
                            onRuleStateChange = { applyRuleState(it) },
                            gameDate = gameDate,
                            onGameDateChange = { gameDate = it },
                            startTime = startTime,
                            onStartTimeChange = { startTime = it },
                            optionalDetailsExpanded = optionalDetailsExpanded,
                            onToggleOptionalDetails = { optionalDetailsExpanded = !optionalDetailsExpanded },
                            location = location,
                            onLocationChange = { location = it },
                            locationSuggestions = locationSuggestions,
                            memo = memo,
                            onMemoChange = { memo = it },
                            memoSuggestions = memoSuggestions,
                            memoExpanded = memoExpanded,
                            onMemoExpandedChange = { memoExpanded = it },
                            selectableTeams = selectableTeams,
                            myTeamId = myTeam?.id,
                            visitorTeamName = visitorTeamName,
                            visitorTeamAbbr = visitorTeamAbbr,
                            visitorTeamId = visitorTeamId,
                            onVisitorNameChange = {
                                visitorTeamName = it
                                if (visitorTeamId != null) {
                                    visitorTeamId = null
                                    visitorPlanId = nextPlanId()
                                }
                            },
                            onVisitorAbbrChange = { visitorTeamAbbr = it },
                            onSelectVisitorTeam = { team ->
                                if (visitorTeamId != team.id) visitorPlanId = nextPlanId()
                                visitorTeamId = team.id
                                visitorTeamName = team.name
                                visitorTeamAbbr = team.abbreviation
                            },
                            homeTeamName = homeTeamName,
                            homeTeamAbbr = homeTeamAbbr,
                            homeTeamId = homeTeamId,
                            onHomeNameChange = {
                                homeTeamName = it
                                if (homeTeamId != null) {
                                    homeTeamId = null
                                    homePlanId = nextPlanId()
                                }
                            },
                            onHomeAbbrChange = { homeTeamAbbr = it },
                            onSelectHomeTeam = { team ->
                                if (homeTeamId != team.id) homePlanId = nextPlanId()
                                homeTeamId = team.id
                                homeTeamName = team.name
                                homeTeamAbbr = team.abbreviation
                            },
                            onSwapTeams = swapTeams
                        )

                        1 -> GameSetupStep2MyTeamContent(
                            sideLabel = mySideLabel,
                            teamName = mySideTeamName,
                            lineup = mySideLineup,
                            allPlayers = allPlayers,
                            onOpenSourcePicker = { showSourcePickerForTop = isMyTeamTop },
                            onOpenSimulator = { openSimulatorFor(isTop = isMyTeamTop) },
                            onCreateTempOrder = {
                                scope.launch {
                                    val fallback = if (isMyTeamTop) "先攻チーム" else "後攻チーム"
                                    val (tid, tName) = if (isMyTeamTop) {
                                        ensureTeamSaved(visitorTeamName, visitorTeamId, fallback, visitorTeamAbbr).also {
                                            visitorTeamId = it.first; visitorTeamName = it.second
                                        }
                                    } else {
                                        ensureTeamSaved(homeTeamName, homeTeamId, fallback, homeTeamAbbr).also {
                                            homeTeamId = it.first; homeTeamName = it.second
                                        }
                                    }
                                    createTemporaryLineup(tid, tName, mySidePlanId)
                                    AppToast.show("${tName}の仮オーダーを作成しました")
                                }
                            },
                            onOpenPlayerManager = {
                                scope.launch {
                                    val fallback = if (isMyTeamTop) "先攻チーム" else "後攻チーム"
                                    val (tid, tName) = if (isMyTeamTop) {
                                        ensureTeamSaved(visitorTeamName, visitorTeamId, fallback, visitorTeamAbbr).also {
                                            visitorTeamId = it.first; visitorTeamName = it.second
                                        }
                                    } else {
                                        ensureTeamSaved(homeTeamName, homeTeamId, fallback, homeTeamAbbr).also {
                                            homeTeamId = it.first; homeTeamName = it.second
                                        }
                                    }
                                    onNavigateToPlayerManager(tid)
                                }
                            }
                        )

                        else -> GameSetupStep3OpponentAndStartContent(
                            opponentSideLabel = opponentSideLabel,
                            opponentTeamName = opponentTeamName,
                            opponentTeamAbbr = opponentTeamAbbr,
                            opponentLineup = opponentLineup,
                            quickOpponentRows = quickOpponentRows,
                            positionOptions = opponentPositionOptions,
                            onQuickUniformChange = { index, value ->
                                if (index in quickOpponentRows.indices) {
                                    quickOpponentRows = quickOpponentRows.toMutableList().apply {
                                        this[index] = this[index].copy(uniformNumberText = value)
                                    }
                                    quickOpponentDirty = true
                                }
                            },
                            onQuickNameChange = { index, value ->
                                if (index in quickOpponentRows.indices) {
                                    quickOpponentRows = quickOpponentRows.toMutableList().apply {
                                        this[index] = this[index].copy(name = value)
                                    }
                                    quickOpponentDirty = true
                                }
                            },
                            onQuickPositionChange = { index, value ->
                                if (index in quickOpponentRows.indices) {
                                    quickOpponentRows = quickOpponentRows.toMutableList().apply {
                                        this[index] = this[index].copy(position = value)
                                    }
                                    quickOpponentDirty = true
                                }
                            },
                            onQuickAddRow = {
                                quickOpponentRows = OpponentQuickLineupLogic.appendRow(quickOpponentRows)
                                quickOpponentDirty = true
                            },
                            onQuickAddBenchRow = {
                                quickOpponentRows = OpponentQuickLineupLogic.appendBenchRow(quickOpponentRows)
                                quickOpponentDirty = true
                            },
                            onQuickAddDefenseOnlyRow = {
                                quickOpponentRows = OpponentQuickLineupLogic.appendDefenseOnlyRow(quickOpponentRows)
                                quickOpponentDirty = true
                            },
                            onQuickRemoveRow = { index ->
                                quickOpponentRows = OpponentQuickLineupLogic.removeRowAt(quickOpponentRows, index)
                                quickOpponentDirty = true
                            },
                            onCreateOpponentTempOrder = {
                                scope.launch {
                                    val fallback = if (isOpponentTop) "先攻チーム" else "後攻チーム"
                                    val (tid, tName) = if (isOpponentTop) {
                                        ensureTeamSaved(visitorTeamName, visitorTeamId, fallback, visitorTeamAbbr).also {
                                            visitorTeamId = it.first; visitorTeamName = it.second
                                        }
                                    } else {
                                        ensureTeamSaved(homeTeamName, homeTeamId, fallback, homeTeamAbbr).also {
                                            homeTeamId = it.first; homeTeamName = it.second
                                        }
                                    }
                                    createTemporaryLineup(tid, tName, opponentPlanId)
                                    quickOpponentDirty = false
                                    AppToast.show("${tName}の仮オーダーを作成しました")
                                }
                            },
                            onOpponentOpenSimulator = { openSimulatorFor(isTop = isOpponentTop) },
                            onOpponentLoadFromPastGame = { showPastGamePickerForTop = isOpponentTop },
                            onOpponentOpenPlayerManager = {
                                scope.launch {
                                    val fallback = if (isOpponentTop) "先攻チーム" else "後攻チーム"
                                    val (tid, tName) = if (isOpponentTop) {
                                        ensureTeamSaved(visitorTeamName, visitorTeamId, fallback, visitorTeamAbbr).also {
                                            visitorTeamId = it.first; visitorTeamName = it.second
                                        }
                                    } else {
                                        ensureTeamSaved(homeTeamName, homeTeamId, fallback, homeTeamAbbr).also {
                                            homeTeamId = it.first; homeTeamName = it.second
                                        }
                                    }
                                    onNavigateToPlayerManager(tid)
                                }
                            },
                            hasFastTranscribe = onStartFastTranscribe != null,
                            useFastTranscribeMode = useFastTranscribeMode,
                            onUseFastTranscribeModeChange = { useFastTranscribeMode = it },
                            gameDate = gameDate,
                            startTime = startTime,
                            tournamentName = tournamentName,
                            ruleState = currentRuleState,
                            visitorTeamName = visitorTeamName,
                            homeTeamName = homeTeamName,
                            visitorLineupCount = if (isOpponentTop) opponentDisplayCount else visitorLineup.size,
                            homeLineupCount = if (!isOpponentTop) opponentDisplayCount else homeLineup.size
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.lg))
                }
            }
        }
    }

    // ── ダイアログ：過去試合 / スタメンプラン読込選択シート ──
    showSourcePickerForTop?.let { isTop ->
        val isSelectedMyTeam = if (isTop) {
            visitorTeamId != null && teams.find { it.id == visitorTeamId }?.isMyTeam == true
        } else {
            homeTeamId != null && teams.find { it.id == homeTeamId }?.isMyTeam == true
        }
        AppFormBottomSheet(
            title = "過去・プランから読込",
            headerIcon = Icons.Outlined.History,
            onDismiss = { showSourcePickerForTop = null },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                FlatSectionCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        showSourcePickerForTop = null
                        showPastGamePickerForTop = isTop
                    }
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.md)) {
                        Text(
                            text = "過去の試合から読込",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "記録済みのスコアシートから打順・守備をコピーします",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isSelectedMyTeam) {
                    FlatSectionCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            showSourcePickerForTop = null
                            showPlanPickerForTop = isTop
                        }
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.md)) {
                            Text(
                                text = "スタメンプランから読込",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "保存済みのスタメンプランを読み込みます",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // ── ダイアログ：過去スコアシート（過去試合）からスタメン読込 ──
    showPastGamePickerForTop?.let { isTop ->
        val targetTeamId = if (isTop) visitorTeamId else homeTeamId
        // 該当チームの試合を優先表示し、なければ全過去試合を表示
        val candidateGames = remember(games, targetTeamId) {
            val sorted = games.sortedByDescending { it.id }
            if (targetTeamId != null) {
                val matching = sorted.filter { it.homeTeamId == targetTeamId || it.visitorTeamId == targetTeamId }
                matching.ifEmpty { sorted }
            } else sorted
        }

        AppFormBottomSheet(
            title = "過去の試合（スコアシート）から読込",
            onDismiss = { showPastGamePickerForTop = null },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (candidateGames.isEmpty()) {
                    Text("過去の試合記録がありません。", style = MaterialTheme.typography.bodyMedium)
                }
                candidateGames.forEach { pastGame ->
                    val vTeam = teams.find { it.id == pastGame.visitorTeamId }
                    val hTeam = teams.find { it.id == pastGame.homeTeamId }
                    // どのチームのスタメンを読み込むか決定
                    val pickTeamId = when {
                        targetTeamId != null && (pastGame.homeTeamId == targetTeamId || pastGame.visitorTeamId == targetTeamId) -> targetTeamId
                        myTeam != null && (pastGame.homeTeamId == myTeam.id || pastGame.visitorTeamId == myTeam.id) -> myTeam.id
                        else -> pastGame.homeTeamId
                    }
                    val pickTeamName = teams.find { it.id == pickTeamId }?.name ?: "チーム"
                    val starterCount = dbLineups.count { it.gameId == pastGame.id && it.teamId == pickTeamId && it.battingOrder > 0 }

                    if (starterCount > 0) {
                        FlatSectionCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                importLineupFromSource(
                                    sourceGameOrPlanId = pastGame.id,
                                    sourceTeamId = pickTeamId,
                                    isTop = isTop,
                                    sourceLabel = "${pastGame.date} $pickTeamName"
                                )
                                showPastGamePickerForTop = null
                            }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${pastGame.date}  ${vTeam?.abbreviation ?: "先攻"} vs ${hTeam?.abbreviation ?: "後攻"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "読込対象: $pickTeamName（${starterCount}名）" + if (pastGame.memo.isNotBlank()) " / ${pastGame.memo}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ── ダイアログ：保存済みスタメンプランから読込 ──
    showPlanPickerForTop?.let { isTop ->
        val targetTeamId = if (isTop) visitorTeamId else homeTeamId
        val candidatePlans = remember(lineupPlans, targetTeamId) {
            if (targetTeamId != null) {
                val filtered = lineupPlans.filter { it.teamId == targetTeamId }
                filtered.ifEmpty { lineupPlans }
            } else lineupPlans
        }

        AppFormBottomSheet(
            title = "スタメンプランから読込",
            onDismiss = { showPlanPickerForTop = null },
            dismissText = "閉じる"
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (candidatePlans.isEmpty()) {
                    Text("保存済みのスタメンプランがありません。", style = MaterialTheme.typography.bodyMedium)
                }
                candidatePlans.forEach { plan ->
                    val pTeam = teams.find { it.id == plan.teamId }?.name ?: ""
                    val count = dbLineups.count { it.gameId == plan.id && it.battingOrder > 0 }
                    if (count > 0) {
                        FlatSectionCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                importLineupFromSource(
                                    sourceGameOrPlanId = plan.id,
                                    sourceTeamId = plan.teamId,
                                    isTop = isTop,
                                    sourceLabel = plan.title
                                )
                                showPlanPickerForTop = null
                            }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(plan.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${plan.date} / $pTeam（${count}名）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }


    if (showDiscardDialog) {
        UnsavedChangesDialog(
            onDiscard = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false },
            title = "試合設定を破棄しますか？",
            message = "入力中の試合設定・読み込み済みスタメンは破棄されます。"
        )
    }
}

private val NON_UNIQUE_STARTING_POSITIONS = setOf("控え", "DH", "ＤＨ", "未設定")

internal fun validateStartingLineup(
    teamName: String,
    teamLineups: List<GameLineup>,
    isTeeBall: Boolean,
    isTossBall: Boolean
): String? {
    val starters = teamLineups.filter { it.isStarter || it.battingOrder > 0 }
    val dupOrders = starters.map { it.battingOrder }
        .filter { it > 0 }
        .groupingBy { it }
        .eachCount()
        .any { it.value > 1 }
    if (dupOrders) {
        return "${teamName}の打順に重複があります。スタメンを確認してください"
    }
    val dupPositions = starters
        .map { it.position.trim() }
        .filter { it.isNotEmpty() && it !in NON_UNIQUE_STARTING_POSITIONS }
        .groupingBy { it }
        .eachCount()
        .filter { it.value > 1 }
        .keys
    if (dupPositions.isNotEmpty()) {
        return "${teamName}の守備位置に重複があります（${dupPositions.joinToString("・")}）"
    }
    if (!isTeeBall && !isTossBall) {
        if (starters.none { it.position == "ピッチャー" } || starters.none { it.position == "キャッチャー" }) {
            return "${teamName}の投手・捕手を配置してください"
        }
    }
    return null
}
