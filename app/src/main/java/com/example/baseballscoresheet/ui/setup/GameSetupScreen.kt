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
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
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
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.DateInputField
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.theme.LocalRefinedUi
import com.example.baseballscoresheet.ui.components.LocationNameField
import com.example.baseballscoresheet.ui.components.OpponentTeamField
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.TimeInputField
import com.example.baseballscoresheet.ui.components.TournamentNameField
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.score.ScoreStatsUtils
import com.example.baseballscoresheet.ui.toPositionJapanese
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
    var showOcrImportForTop by rememberSaveable { mutableStateOf<Boolean?>(null) }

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
                val planId = if (isTop) visitorPlanId else homePlanId
                val current = dbLineups.filter { it.gameId == planId }
                if (current.isEmpty()) {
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
                val visitorAll = if (visitorStarters.isNotEmpty()) {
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
                val homeAll = if (homeStarters.isNotEmpty()) {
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("新規試合設定") },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.Form,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            // ── クイックガイドバナー ──
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "スタメン未設定のままでも開始できます（自動で仮メンバーを作成）。試合中でも打者・投手をタップして名前や背番号を追記できます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            // ── 1. 試合基本情報カード ──
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("試合基本情報", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                    // 試合ルール形式（通常 / Tボール / トスボール）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = formatType == 0,
                            onClick = { formatType = 0 },
                            label = { Text("通常(9人)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = formatType == 1,
                            onClick = { formatType = 1 },
                            label = { Text("Tボール(10人)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = formatType == 2,
                            onClick = { formatType = 2 },
                            label = { Text("トスボール(10人)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }

                    if (myTeamDivisions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "部門・クラス（自チーム）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DivisionSingleSelectRow(
                                divisions = myTeamDivisions,
                                selectedDivisionId = selectedDivisionId,
                                onSelect = { selectedDivisionId = it }
                            )
                        }
                    }

                    // 大会名選択（大会マスタにルールが紐づく場合は自動反映）
                    TournamentNameField(
                        value = tournamentName,
                        onValueChange = { onTournamentNameChanged(it) },
                        suggestions = tournamentSuggestions,
                        label = "大会名（任意・ルール自動反映）",
                        placeholder = "例: 春季大会 1回戦、練習試合"
                    )

                    // 適用中の試合ルールサマリー＆個別微調整
                    GameSetupRulesSection(
                        ruleState = currentRuleState,
                        appliedTournamentRuleName = appliedTournamentRuleName,
                        expanded = rulesExpanded,
                        onToggleExpanded = { rulesExpanded = !rulesExpanded },
                        onRuleStateChange = { updated ->
                            applyRuleState(updated)
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DateInputField(
                            value = gameDate,
                            onValueChange = { gameDate = it },
                            label = "試合日",
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                        TimeInputField(
                            value = startTime,
                            onValueChange = { startTime = it },
                            label = "開始時刻",
                            onClear = { startTime = "" },
                            compact = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { optionalDetailsExpanded = !optionalDetailsExpanded }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "球場・メモ（任意）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!optionalDetailsExpanded) {
                                val summary = listOf(location, memo)
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .joinToString(" ・ ")
                                if (summary.isNotEmpty()) {
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = if (optionalDetailsExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (optionalDetailsExpanded) "閉じる" else "開く",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (optionalDetailsExpanded) {
                        LocationNameField(
                            value = location,
                            onValueChange = { location = it },
                            suggestions = locationSuggestions,
                            label = "球場・場所（任意）",
                            placeholder = "例: 中央小学校、市民球場"
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = memo,
                                onValueChange = { memo = it; memoExpanded = true },
                                label = { Text("メモ（任意）") },
                                shape = AppInputFieldShape,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (memoSuggestions.isNotEmpty() && memoExpanded) {
                                val filtered = memoSuggestions.filter { it.contains(memo, ignoreCase = true) }
                                if (filtered.isNotEmpty()) {
                                    DropdownMenu(
                                        expanded = memoExpanded,
                                        onDismissRequest = { memoExpanded = false },
                                        properties = androidx.compose.ui.window.PopupProperties(focusable = false)
                                    ) {
                                        filtered.forEach { sug ->
                                            DropdownMenuItem(text = { Text(sug) }, onClick = { memo = sug; memoExpanded = false })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── 2. 対戦チーム設定カード ──
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("対戦チーム", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        TextButton(
                            onClick = {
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
                        ) {
                            Text("先攻/後攻を入れ替え", fontSize = 12.sp)
                        }
                    }

                    // 先攻
                    OpponentTeamField(
                        label = "先攻 (ビジター) チーム名",
                        placeholder = "未入力なら「先攻チーム」",
                        value = visitorTeamName,
                        onValueChange = {
                            visitorTeamName = it
                            if (visitorTeamId != null) {
                                visitorTeamId = null
                                visitorPlanId = nextPlanId()
                            }
                        },
                        teams = selectableTeams.filter { it.id != homeTeamId },
                        onSelectTeam = { team ->
                            if (visitorTeamId != team.id) {
                                visitorPlanId = nextPlanId()
                            }
                            visitorTeamId = team.id
                            visitorTeamName = team.name
                            visitorTeamAbbr = team.abbreviation
                        }
                    )
                    if (visitorTeamId != myTeam?.id) {
                        OutlinedTextField(
                            value = visitorTeamAbbr,
                            onValueChange = { visitorTeamAbbr = it },
                            label = { Text("先攻チーム 短縮名（任意・スコアボード用）") },
                            placeholder = { Text("未入力時は先頭3文字") },
                            singleLine = true,
                            shape = AppInputFieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 後攻
                    OpponentTeamField(
                        label = "後攻 (ホーム) チーム名",
                        placeholder = "未入力なら「後攻チーム」",
                        value = homeTeamName,
                        onValueChange = {
                            homeTeamName = it
                            if (homeTeamId != null) {
                                homeTeamId = null
                                homePlanId = nextPlanId()
                            }
                        },
                        teams = selectableTeams.filter { it.id != visitorTeamId },
                        onSelectTeam = { team ->
                            if (homeTeamId != team.id) {
                                homePlanId = nextPlanId()
                            }
                            homeTeamId = team.id
                            homeTeamName = team.name
                            homeTeamAbbr = team.abbreviation
                        }
                    )
                    if (homeTeamId != myTeam?.id) {
                        OutlinedTextField(
                            value = homeTeamAbbr,
                            onValueChange = { homeTeamAbbr = it },
                            label = { Text("後攻チーム 短縮名（任意・スコアボード用）") },
                            placeholder = { Text("未入力時は先頭3文字") },
                            singleLine = true,
                            shape = AppInputFieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ── 3. スタメン設定（先攻／後攻タブ切替で縦スクロールを短縮） ──
            var showVisitorLineupTab by rememberSaveable { mutableStateOf(true) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                FilterChip(
                    selected = showVisitorLineupTab,
                    onClick = { showVisitorLineupTab = true },
                    label = {
                        val countLabel = if (visitorLineup.isNotEmpty()) " (${visitorLineup.size}名)" else ""
                        Text("先攻：${visitorTeamName.ifBlank { "先攻" }.take(6)}$countLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !showVisitorLineupTab,
                    onClick = { showVisitorLineupTab = false },
                    label = {
                        val countLabel = if (homeLineup.isNotEmpty()) " (${homeLineup.size}名)" else ""
                        Text("後攻：${homeTeamName.ifBlank { "後攻" }.take(6)}$countLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (showVisitorLineupTab) {
                val isVisitorMyTeam = visitorTeamId != null && teams.find { it.id == visitorTeamId }?.isMyTeam == true
                TeamLineupSetupCard(
                    sideLabel = "先攻",
                    teamName = visitorTeamName.ifBlank { "先攻チーム" },
                    isMyTeam = isVisitorMyTeam,
                    lineup = visitorLineup,
                    allPlayers = allPlayers,
                    onLoadFromPastGame = { showPastGamePickerForTop = true },
                    onLoadFromPlan = { showPlanPickerForTop = true },
                    onOcrImport = { showOcrImportForTop = true },
                    onOpenSimulator = { openSimulatorFor(isTop = true) },
                    onCreateTempOrder = {
                        scope.launch {
                            val (tid, tName) = ensureTeamSaved(visitorTeamName, visitorTeamId, "先攻チーム")
                            visitorTeamId = tid; visitorTeamName = tName
                            createTemporaryLineup(tid, tName, visitorPlanId)
                            AppToast.show("${tName}の仮オーダーを作成しました")
                        }
                    },
                    onOpenPlayerManager = {
                        scope.launch {
                            val (tid, tName) = ensureTeamSaved(visitorTeamName, visitorTeamId, "先攻チーム")
                            visitorTeamId = tid; visitorTeamName = tName
                            onNavigateToPlayerManager(tid)
                        }
                    }
                )
            } else {
                val isHomeMyTeam = homeTeamId != null && teams.find { it.id == homeTeamId }?.isMyTeam == true
                TeamLineupSetupCard(
                    sideLabel = "後攻",
                    teamName = homeTeamName.ifBlank { "後攻チーム" },
                    isMyTeam = isHomeMyTeam,
                    lineup = homeLineup,
                    allPlayers = allPlayers,
                    onLoadFromPastGame = { showPastGamePickerForTop = false },
                    onLoadFromPlan = { showPlanPickerForTop = false },
                    onOcrImport = { showOcrImportForTop = false },
                    onOpenSimulator = { openSimulatorFor(isTop = false) },
                    onCreateTempOrder = {
                        scope.launch {
                            val (tid, tName) = ensureTeamSaved(homeTeamName, homeTeamId, "後攻チーム")
                            homeTeamId = tid; homeTeamName = tName
                            createTemporaryLineup(tid, tName, homePlanId)
                            AppToast.show("${tName}の仮オーダーを作成しました")
                        }
                    },
                    onOpenPlayerManager = {
                        scope.launch {
                            val (tid, tName) = ensureTeamSaved(homeTeamName, homeTeamId, "後攻チーム")
                            homeTeamId = tid; homeTeamName = tName
                            onNavigateToPlayerManager(tid)
                        }
                    }
                )
            }

            // ── 開始方式（リアルタイム入力 / 紙スコア高速転記） ──
            if (onStartFastTranscribe != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !useFastTranscribeMode,
                        onClick = { useFastTranscribeMode = false },
                        label = { Text("リアルタイム入力", maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = useFastTranscribeMode,
                        onClick = { useFastTranscribeMode = true },
                        label = { Text("紙スコア高速転記", maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // ── 試合開始ボタン（スタメン未設定でも自動補完で即開始可能！） ──
            val refined = LocalRefinedUi.current
            Button(
                onClick = { startGameNow() },
                enabled = !isStarting,
                shape = RoundedCornerShape(if (refined) 10.dp else 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                val quickHint = if (visitorLineup.isEmpty() || homeLineup.isEmpty()) "（未設定チームは仮オーダーで開始）" else ""
                val modePrefix = if (useFastTranscribeMode && onStartFastTranscribe != null) "高速転記を開始する" else "試合記録を開始する"
                Text(
                    text = "$modePrefix$quickHint",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (refined) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // ── ダイアログ：スタメン表 写真OCR取込 ──
    showOcrImportForTop?.let { isTop ->
        val targetTeamName = if (isTop) visitorTeamName.ifBlank { "先攻チーム" } else homeTeamName.ifBlank { "後攻チーム" }
        LineupOcrImportDialog(
            teamName = targetTeamName,
            expectedStarterCount = if (isTeeBall || isTossBall) 10 else 9,
            onDismiss = { showOcrImportForTop = null },
            onConfirmImport = { rows ->
                scope.launch {
                    val (tid, tName) = if (isTop) {
                        ensureTeamSaved(visitorTeamName, visitorTeamId, "先攻チーム").also {
                            visitorTeamId = it.first; visitorTeamName = it.second
                        }
                    } else {
                        ensureTeamSaved(homeTeamName, homeTeamId, "後攻チーム").also {
                            homeTeamId = it.first; homeTeamName = it.second
                        }
                    }
                    val planId = if (isTop) visitorPlanId else homePlanId
                    val existingTeamPlayers = allPlayers.filter { it.teamId == tid }.toMutableList()
                    val newLineups = mutableListOf<GameLineup>()
                    val baseId = System.currentTimeMillis()
                    var starterOrderCounter = 1

                    rows.forEachIndexed { idx, row ->
                        val trimmedName = row.name.trim()
                        if (trimmedName.isBlank()) return@forEachIndexed
                        val matched = existingTeamPlayers.find { it.name == trimmedName }
                        val playerId = if (matched != null) {
                            matched.id
                        } else {
                            val newPlayer = Player(
                                id = baseId + idx + 1,
                                teamId = tid,
                                name = trimmedName,
                                kana = trimmedName,
                                defaultUniformNumber = row.uniformNumber ?: -1,
                                defaultPosition = row.position,
                                throwBat = "右投右打"
                            )
                            repository.insertPlayer(newPlayer)
                            existingTeamPlayers.add(newPlayer)
                            newPlayer.id
                        }
                        if (row.isReserve) {
                            newLineups.add(
                                GameLineup(
                                    gameId = planId,
                                    playerId = playerId,
                                    teamId = tid,
                                    battingOrder = 0,
                                    position = "控え",
                                    isStarter = false
                                )
                            )
                        } else {
                            val order = row.battingOrder ?: starterOrderCounter
                            starterOrderCounter = maxOf(starterOrderCounter + 1, order + 1)
                            newLineups.add(
                                GameLineup(
                                    gameId = planId,
                                    playerId = playerId,
                                    teamId = tid,
                                    battingOrder = order,
                                    position = row.position.ifBlank { "控え" },
                                    isStarter = true
                                )
                            )
                        }
                    }
                    if (newLineups.isNotEmpty()) {
                        repository.insertTeamPlanLineups(planId, tid, newLineups.distinctBy { it.playerId })
                        AppToast.show("${tName}のスタメンをOCRから${newLineups.size}名登録しました")
                    }
                    showOcrImportForTop = null
                }
            }
        )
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

@Composable
private fun TeamLineupSetupCard(
    sideLabel: String,
    teamName: String,
    isMyTeam: Boolean,
    lineup: List<GameLineup>,
    allPlayers: List<Player>,
    onLoadFromPastGame: () -> Unit,
    onLoadFromPlan: () -> Unit,
    onOcrImport: () -> Unit,
    onOpenSimulator: () -> Unit,
    onCreateTempOrder: () -> Unit,
    onOpenPlayerManager: () -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$sideLabel：$teamName のスタメン",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (lineup.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (lineup.isNotEmpty()) "${lineup.size}名設定済" else "未設定(自動生成可)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // ワンタップ操作チップ群（過去試合読込 / プラン読込 / 仮オーダー / 詳細編集 / 選手登録）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onOcrImport,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Text("写真OCR", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
                FilledTonalButton(
                    onClick = onLoadFromPastGame,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Text("過去試合から読込", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                if (isMyTeam) {
                    FilledTonalButton(
                        onClick = onLoadFromPlan,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 38.dp)
                    ) {
                        Text("プランから読込", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = onOpenSimulator,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Text("スタメン編集", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onCreateTempOrder,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Text("仮オーダー作成", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onOpenPlayerManager,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Text("選手登録", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }

            if (lineup.isNotEmpty()) {
                val defenseCount = lineup.count { it.position.isNotBlank() && it.position != "控え" }
                val batterCount = lineup.count { !it.isDefenseOnly && it.battingOrder > 0 }
                val guestCount = lineup.count { it.isDefenseOnly || !it.guestDisplayName.isNullOrBlank() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "守備登録 ${defenseCount}名 / 打席あり ${batterCount}名 / うち助っ人 ${guestCount}名",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onOpenSimulator,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 32.dp)
                    ) {
                        Text("助っ人編集", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (lineup.isEmpty()) {
                Text(
                    text = "このまま開始すると「${teamName.take(4)}#1〜」の仮オーダーが自動生成され、試合中に打席で名前・背番号を上書きできます。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                ) {
                    lineup.forEachIndexed { index, item ->
                        val player = allPlayers.find { it.id == item.playerId }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                shape = CircleShape,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (item.isDefenseOnly || item.battingOrder <= 0) "—" else "${item.battingOrder}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item.position.toPositionJapanese(),
                                modifier = Modifier.width(64.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = item.guestDisplayName?.takeIf { it.isNotBlank() }
                                    ?: player?.name
                                    ?: if (item.isDefenseOnly) "助っ人守備" else "仮選手#${item.battingOrder}",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "#${player?.uniformNumberDisplay ?: "-"}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (index < lineup.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                    }
                }
            }
        }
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
