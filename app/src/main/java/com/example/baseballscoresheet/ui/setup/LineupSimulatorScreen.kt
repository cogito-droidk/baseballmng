package com.example.baseballscoresheet.ui.setup

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.AttendanceLogic
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.ui.PositionUtils
import com.example.baseballscoresheet.ui.components.DivisionFilterBar
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineupSimulatorScreen(
    repository: DataRepository,
    planId: Long,
    teamId: Long,
    onItemClick: (androidx.navigation3.runtime.NavKey) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: LineupSimulatorViewModel = viewModel(
        factory = LineupSimulatorViewModel.provideFactory(repository)
    )

    val teams by viewModel.teams.collectAsState()
    val allPlayers by viewModel.players.collectAsState()
    val allLineups by viewModel.lineups.collectAsState()
    val allLineupPlans by viewModel.lineupPlans.collectAsState()
    val allSeasonPlayers by viewModel.seasonPlayers.collectAsState()
    val allDivisions by viewModel.teamDivisions.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val allAttendanceRecords by viewModel.attendanceRecords.collectAsState()
    val allGames by viewModel.games.collectAsState()
    val allPitchRecords by viewModel.pitchRecords.collectAsState()

    val simGameId = planId // planIdをgameId代わりに使用
    val currentPlan = remember(allLineupPlans, planId) { allLineupPlans.find { it.id == planId } }

    // Tボール / トスボール フラグ & 想定イニング数（未設定時はアプリ設定の基本イニング数）
    var isTeeBall by remember(planId) { mutableStateOf(currentPlan?.isTeeBall ?: false) }
    var isTossBall by remember(planId) { mutableStateOf(currentPlan?.isTossBall ?: false) }
    var plannedInnings by remember(planId) { mutableIntStateOf(currentPlan?.plannedInnings ?: appSettings.defaultSheetInnings) }
    var hasSyncedPlannedInnings by remember(planId) { mutableStateOf(false) }
    var hasSyncedPlanRules by remember(planId) { mutableStateOf(false) }
    LaunchedEffect(planId, currentPlan?.id, appSettings.defaultSheetInnings) {
        if (currentPlan != null) {
            if (!hasSyncedPlanRules) {
                isTeeBall = currentPlan.isTeeBall
                isTossBall = currentPlan.isTossBall
                hasSyncedPlanRules = true
            }
            if (!hasSyncedPlannedInnings) {
                plannedInnings = currentPlan.plannedInnings ?: appSettings.defaultSheetInnings
                hasSyncedPlannedInnings = true
            }
        }
    }
    val minBattingOrder = LineupSimulatorViewModel.minBattingOrder(isTeeBall, isTossBall)
    var customMaxBattingOrder by rememberSaveable(planId) { mutableIntStateOf(minBattingOrder) }
    val maxBattingOrder = customMaxBattingOrder.coerceIn(minBattingOrder, LineupSimulatorViewModel.MAX_BATTING_ORDER)
    val battingOrderModeLabel = LineupSimulatorViewModel.resolveBattingOrderModeLabel(
        orderCount = maxBattingOrder,
        isTeeBall = isTeeBall,
        isTossBall = isTossBall
    )

    var selectedTeamId by rememberSaveable { mutableStateOf<Long?>(teamId) }
    val teamDivisions = remember(allDivisions, selectedTeamId) {
        val tid = selectedTeamId ?: return@remember emptyList()
        allDivisions
            .filter { it.teamId == tid && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }
    var selectedDivisionFilterId by rememberSaveable(planId) { mutableStateOf<Long?>(currentPlan?.divisionId) }
    var hasSyncedDivision by remember(planId) { mutableStateOf(currentPlan != null) }
    LaunchedEffect(currentPlan) {
        if (!hasSyncedDivision && currentPlan != null) {
            selectedDivisionFilterId = currentPlan.divisionId
            hasSyncedDivision = true
        }
    }
    LaunchedEffect(currentPlan, allLineups, planId, teamId) {
        if (selectedTeamId == null) selectedTeamId = teamId
    }

    val simulatorLineups = remember(planId) { mutableStateListOf<GameLineup>() }
    val subSteps = remember(planId) { mutableStateListOf<SubStep>() }
    var showBenchPlayers by remember { mutableStateOf(true) }
    var hideRestingPlayers by remember { mutableStateOf(true) }
    var isTeamOptionsExpanded by remember { mutableStateOf(false) }
    var inningToClearConfirm by remember { mutableStateOf<String?>(null) }
    var selectedAttendanceRecordId by rememberSaveable(planId) { mutableStateOf<Long?>(null) }
    var hideAttendanceAbsentPlayers by remember(planId) { mutableStateOf(false) }
    var showAttendancePickerDialog by remember { mutableStateOf(false) }
    var showAddSubStepDialog by remember { mutableStateOf(false) }
    var useDH by remember(planId) { mutableStateOf(false) }
    var selectedInningForPreview by rememberSaveable(planId) { mutableStateOf("スタメン") }
    var selectedTabIndex by rememberSaveable(planId) { mutableIntStateOf(0) }
    var selectedPlayerId by remember(planId) { mutableStateOf<Long?>(null) }
    var selectedFromField by remember { mutableStateOf(false) }
    var activeIndexForPositionSelect by remember { mutableStateOf<Int?>(null) }
    var draggingOrder by remember { mutableStateOf<Int?>(null) }
    var dragOverOrder by remember { mutableStateOf<Int?>(null) }
    var showEditTitleDialog by remember { mutableStateOf(false) }
    var editingTitleText by remember { mutableStateOf("") }
    var showShareDialog by remember { mutableStateOf(false) }
    var showClearAllStartersDialog by remember { mutableStateOf(false) }
    var showSimulationSheet by remember { mutableStateOf(false) }
    var simulationCount by remember { mutableIntStateOf(LineupExpectedRunsSimulator.DEFAULT_SIMULATIONS) }
    var simulationRerunTrigger by remember { mutableIntStateOf(0) }
    var batterPresetOverrides by remember { mutableStateOf<Map<Long, BatterProfilePreset>>(emptyMap()) }
    var simulationResult by remember { mutableStateOf<ExpectedRunsResult?>(null) }
    var baselineSimulation by remember { mutableStateOf<ExpectedRunsResult?>(null) }
    var isSimulationRunning by remember { mutableStateOf(false) }
    var simulationRules by remember { mutableStateOf(SimulationRules()) }
    var lockedSlotIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val teamAttendanceRecords = remember(allAttendanceRecords, selectedTeamId) {
        val tid = selectedTeamId ?: return@remember emptyList()
        allAttendanceRecords.filter { it.teamId == tid }
    }
    val selectedAttendanceRecord = remember(teamAttendanceRecords, selectedAttendanceRecordId) {
        val id = selectedAttendanceRecordId ?: return@remember null
        teamAttendanceRecords.find { it.id == id }
    }

    val teamPlayers = remember(allPlayers, selectedTeamId, currentPlan?.seasonId, allSeasonPlayers, simulatorLineups.toList(), selectedDivisionFilterId) {
        resolveSimulatorTeamPlayers(
            allPlayers = allPlayers,
            selectedTeamId = selectedTeamId,
            planSeasonId = currentPlan?.seasonId,
            allSeasonPlayers = allSeasonPlayers,
            simulatorLineups = simulatorLineups.toList(),
            selectedDivisionFilterId = selectedDivisionFilterId
        )
    }

    val attendanceFilterResult = remember(teamPlayers, selectedAttendanceRecord, hideAttendanceAbsentPlayers, simulatorLineups.toList()) {
        val starterIds = simulatorLineups.filter { it.isStarter }.map { it.playerId }.toSet()
        AttendanceLogic.filterLineupCandidates(
            candidates = teamPlayers,
            attendanceRecord = selectedAttendanceRecord,
            hideAbsent = hideAttendanceAbsentPlayers,
            starterPlayerIds = starterIds
        )
    }

    val effectiveLineupsForPreview = remember(
        simulatorLineups.toList(), subSteps.toList(), selectedInningForPreview, teamPlayers, isTeeBall, isTossBall
    ) {
        LineupSubstitutionLogic.computeEffectiveLineups(
            starterLineups = simulatorLineups.toList(),
            subSteps = subSteps.toList(),
            targetInning = selectedInningForPreview,
            teamPlayers = teamPlayers,
            simGameId = simGameId,
            teamId = selectedTeamId ?: 0L,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall
        )
    }

    val positions = remember(isTeeBall, isTossBall) {
        when {
            isTeeBall -> PositionUtils.teeBallPositions
            isTossBall -> PositionUtils.tossBallPositions
            else -> PositionUtils.standardPositions
        }
    }

    var savedSnapshot by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    fun computeCurrentSnapshot(): String {
        val lineupsKey = simulatorLineups
            .sortedWith(compareBy<GameLineup> { it.battingOrder }.thenBy { it.playerId })
            .joinToString("|") { "${it.playerId}:${it.battingOrder}:${it.position}:${it.isStarter}:${it.isDefenseOnly}:${it.guestDisplayName}" }
        val subsKey = subSteps.joinToString("|") { it.toString() }
        return "$selectedTeamId;$isTeeBall;$isTossBall;$useDH;$plannedInnings;$selectedDivisionFilterId;$lineupsKey;$subsKey"
    }

    LaunchedEffect(currentPlan?.subNotes) {
        val notes = currentPlan?.subNotes ?: ""
        if (notes.startsWith("[{")) {
            try {
                val simJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }
                val list = simJson.decodeFromString<List<SubStep>>(notes)
                subSteps.clear()
                subSteps.addAll(list)
                savedSnapshot = computeCurrentSnapshot()
            } catch (_: Exception) {
                // 古いテキスト形式の場合は無視
            }
        }
    }

    var dhRestoredForPlanKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(allLineups, selectedTeamId, currentPlan?.id) {
        selectedTeamId?.let { tid ->
            val planKey = "${currentPlan?.id ?: simGameId}:$tid"
            val shouldRestoreDh = dhRestoredForPlanKey != planKey
            syncSimulatorLineupsFromDb(
                tid = tid,
                simGameId = simGameId,
                allLineups = allLineups,
                allPlayers = allPlayers,
                positions = positions,
                simulatorLineups = simulatorLineups,
                onUseDhDetected = { detected ->
                    if (shouldRestoreDh) {
                        useDH = detected || (currentPlan?.useDH == true)
                        dhRestoredForPlanKey = planKey
                    }
                }
            )
            savedSnapshot = computeCurrentSnapshot()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "simPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "simPulseAlpha"
    )

    fun commitInningEdit(nextLineups: List<GameLineup>) {
        commitSimulatorInningEdit(
            selectedInningForPreview = selectedInningForPreview,
            nextLineups = nextLineups,
            simulatorLineups = simulatorLineups.toList(),
            subSteps = subSteps,
            teamPlayers = teamPlayers,
            simGameId = simGameId,
            teamId = selectedTeamId ?: 0L,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            maxBattingOrder = maxBattingOrder,
            useDH = useDH
        )
    }

    fun isSwapCandidate(playerId: Long): Boolean = selectedPlayerId != null && selectedPlayerId != playerId

    fun onPlayerTapped(playerId: Long, fromField: Boolean = false) {
        handleSimulatorPlayerTap(
            context = context,
            playerId = playerId,
            fromField = fromField,
            selectedInningForPreview = selectedInningForPreview,
            selectedPlayerId = selectedPlayerId,
            selectedFromField = selectedFromField,
            simulatorLineups = simulatorLineups,
            effectiveLineupsForPreview = effectiveLineupsForPreview,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            useDH = useDH,
            onSelectionChange = { id, field ->
                selectedPlayerId = id
                selectedFromField = field
            },
            onCommitInningEdit = ::commitInningEdit
        )
    }

    fun onPositionTapped(posName: String) {
        handleSimulatorPositionTap(
            context = context,
            posName = posName,
            selectedInningForPreview = selectedInningForPreview,
            selectedPlayerId = selectedPlayerId,
            simulatorLineups = simulatorLineups,
            effectiveLineupsForPreview = effectiveLineupsForPreview,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            useDH = useDH,
            maxBattingOrder = maxBattingOrder,
            onSelectionChange = { id, field ->
                selectedPlayerId = id
                selectedFromField = field
            },
            onPlayerTapped = ::onPlayerTapped,
            onCommitInningEdit = ::commitInningEdit
        )
    }

    var isSavingSimulator by remember(planId) { mutableStateOf(false) }
    fun saveSimulatorLineup(onSaved: (() -> Unit)? = null) {
        if (isSavingSimulator) return
        if (selectedTeamId == null) {
            onSaved?.invoke()
            return
        }
        isSavingSimulator = true
        scope.launch {
            try {
                val validation = viewModel.saveSimulatorLineup(
                    lineups = simulatorLineups.toList(),
                    subSteps = subSteps.toList(),
                    currentPlan = currentPlan,
                    isTeeBall = isTeeBall,
                    isTossBall = isTossBall,
                    useDH = useDH,
                    plannedInnings = plannedInnings,
                    divisionId = selectedDivisionFilterId
                )
                savedSnapshot = computeCurrentSnapshot()
                AppToast.show(if (validation.isDraft) "下書き（未設定項目あり）を保存しました" else "スタメン設定を保存しました")
                onSaved?.invoke()
            } finally {
                isSavingSimulator = false
            }
        }
    }

    val handleBack: () -> Unit = {
        val hasUnsaved = savedSnapshot != null && savedSnapshot != computeCurrentSnapshot()
        if (hasUnsaved) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    BackHandler { handleBack() }

    Scaffold(
        topBar = {
            LineupSimulatorTopBar(
                currentPlan = currentPlan,
                hasSelectedTeam = selectedTeamId != null,
                onEditTitleClick = {
                    editingTitleText = currentPlan?.title ?: ""
                    showEditTitleDialog = true
                },
                onBackClick = handleBack,
                onShareClick = {
                    saveSimulatorLineup()
                    showShareDialog = true
                },
                onSaveClick = { saveSimulatorLineup(onSaved = onBack) }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        LineupSimulatorDialogHost(
            currentPlan = currentPlan,
            teams = teams,
            selectedTeamId = selectedTeamId,
            teamDivisions = teamDivisions,
            teamAttendanceRecords = teamAttendanceRecords,
            selectedAttendanceRecord = selectedAttendanceRecord,
            showAttendancePickerDialog = showAttendancePickerDialog,
            onSelectAttendanceRecord = { id ->
                selectedAttendanceRecordId = id
                showAttendancePickerDialog = false
            },
            onClearAttendanceRecord = {
                selectedAttendanceRecordId = null
                hideAttendanceAbsentPlayers = false
                showAttendancePickerDialog = false
            },
            onDismissAttendancePicker = { showAttendancePickerDialog = false },
            showEditTitleDialog = showEditTitleDialog,
            editingTitleText = editingTitleText,
            onEditingTitleTextChange = { editingTitleText = it },
            onConfirmEditTitle = { plan ->
                if (editingTitleText.isNotBlank()) {
                    scope.launch {
                        viewModel.updatePlanTitle(plan, editingTitleText)
                        AppToast.show("プラン名を変更しました")
                        showEditTitleDialog = false
                    }
                }
            },
            onDismissEditTitle = { showEditTitleDialog = false },
            showShareDialog = showShareDialog,
            selectedInningForPreview = selectedInningForPreview,
            effectiveLineupsForPreview = effectiveLineupsForPreview,
            teamPlayers = teamPlayers,
            subSteps = subSteps,
            useDH = useDH,
            isTeeBall = isTeeBall,
            isTossBall = isTossBall,
            onDismissShare = { showShareDialog = false },
            inningToClearConfirm = inningToClearConfirm,
            onConfirmClearInning = { targetInn ->
                subSteps.removeAll { it.inning == targetInn }
                selectedPlayerId = null
                selectedFromField = false
                inningToClearConfirm = null
            },
            onDismissClearInning = { inningToClearConfirm = null },
            showAddSubStepDialog = showAddSubStepDialog,
            positions = positions,
            simulatorLineups = simulatorLineups,
            maxInnings = plannedInnings,
            onDismissAddSubStep = { showAddSubStepDialog = false },
            activeIndexForPositionSelect = activeIndexForPositionSelect,
            onCommitInningEdit = ::commitInningEdit,
            onDismissPositionSelect = { activeIndexForPositionSelect = null },
            showClearAllStartersDialog = showClearAllStartersDialog,
            onConfirmClearAllStarters = {
                clearAllStarters(simulatorLineups)
                selectedPlayerId = null
                selectedFromField = false
                showClearAllStartersDialog = false
                AppToast.show("スタメンをすべて未設定にしました")
            },
            onDismissClearAllStarters = { showClearAllStartersDialog = false }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            DivisionFilterBar(
                divisions = teamDivisions,
                selectedDivisionId = selectedDivisionFilterId,
                onDivisionSelected = { selectedDivisionFilterId = it },
                allLabel = "全員表示"
            )

            AttendanceReferenceBar(
                selectedAttendanceRecord = selectedAttendanceRecord,
                absentCount = attendanceFilterResult.absentPlayerIds.count { id -> teamPlayers.any { it.id == id } },
                hideAttendanceAbsentPlayers = hideAttendanceAbsentPlayers,
                onOpenPicker = { showAttendancePickerDialog = true },
                onToggleHideAbsent = { hideAttendanceAbsentPlayers = !hideAttendanceAbsentPlayers },
                onClearAttendance = {
                    selectedAttendanceRecordId = null
                    hideAttendanceAbsentPlayers = false
                }
            )

            LineupSimulatorTabBar(
                selectedTabIndex = selectedTabIndex,
                subStepCount = subSteps.size,
                onSelectTab = { index ->
                    selectedTabIndex = index
                    if (index == 2) {
                        selectedPlayerId = null
                        selectedFromField = false
                    }
                }
            )

            // 9人未満時のみ表示する「助っ人守備（守備専任・打席なし）」バー（#127）
            var showAddGuestDialog by rememberSaveable { mutableStateOf(false) }
            val activeBattingCount = simulatorLineups.count { !it.isDefenseOnly && it.battingOrder > 0 }
            GuestFielderBanner(
                currentBatterCount = activeBattingCount,
                onAddGuestFielder = { showAddGuestDialog = true }
            )
            if (showAddGuestDialog) {
                var guestDefenseOnly by rememberSaveable { mutableStateOf(true) }
                AlertDialog(
                    onDismissRequest = { showAddGuestDialog = false },
                    title = { Text("助っ人を追加") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = guestDefenseOnly,
                                    onClick = { guestDefenseOnly = true },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                                ) {
                                    Text("打席なし", maxLines = 1)
                                }
                                SegmentedButton(
                                    selected = !guestDefenseOnly,
                                    onClick = { guestDefenseOnly = false },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                                ) {
                                    Text("打席あり", maxLines = 1)
                                }
                            }
                            com.example.baseballscoresheet.data.GuestFielderHelper.PRESET_LABELS.forEach { presetLabel ->
                                OutlinedButton(
                                    onClick = {
                                        val existingIds = simulatorLineups.map { it.playerId }.toSet()
                                        var candidateIdx = (simulatorLineups
                                            .filter { it.playerId < 0L }
                                            .maxOfOrNull { (-it.playerId - planId) / 1000L } ?: 0L) + 1L
                                        var nextGuestId = -(candidateIdx * 1000L + planId)
                                        while (nextGuestId in existingIds) {
                                            candidateIdx++
                                            nextGuestId = -(candidateIdx * 1000L + planId)
                                        }
                                        val occupied = simulatorLineups.filter { it.isStarter }.map { it.position }.toSet()
                                        val freePos = positions.firstOrNull { it !in occupied } ?: positions.last()
                                        val usedOrders = simulatorLineups.filter { it.battingOrder > 0 }.map { it.battingOrder }.toSet()
                                        val assignedOrder = if (guestDefenseOnly) {
                                            0
                                        } else {
                                            (1..maxBattingOrder).firstOrNull { it !in usedOrders } ?: 0
                                        }
                                        simulatorLineups.add(
                                            GameLineup(
                                                gameId = planId,
                                                playerId = nextGuestId,
                                                teamId = selectedTeamId ?: teamId,
                                                battingOrder = assignedOrder,
                                                position = freePos,
                                                isStarter = true,
                                                isDefenseOnly = guestDefenseOnly,
                                                guestDisplayName = presetLabel
                                            )
                                        )
                                        showAddGuestDialog = false
                                        val modeLabel = when {
                                            guestDefenseOnly -> "打席なし"
                                            assignedOrder > 0 -> "打席あり（${assignedOrder}番）"
                                            else -> "打席あり（打順未割当）"
                                        }
                                        AppToast.show("$presetLabel（$freePos・$modeLabel）を追加しました")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(presetLabel)
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { showAddGuestDialog = false }) {
                            Text("閉じる")
                        }
                    }
                )
            }

            val restingCount = simulatorLineups.count { it.position == "休み" }
            val attendanceCount = simulatorLineups.count { it.position != "休み" }
            currentPlan?.let { plan ->
                val team = teams.find { it.id == plan.teamId }
                TeamOptionsCard(
                    teamName = team?.name ?: "不明",
                    isTeeBall = isTeeBall,
                    isTossBall = isTossBall,
                    useDH = useDH,
                    plannedInnings = plannedInnings,
                    attendanceCount = attendanceCount,
                    restingCount = restingCount,
                    hideRestingPlayers = hideRestingPlayers,
                    presets = presets,
                    isExpanded = isTeamOptionsExpanded,
                    onToggleExpanded = { isTeamOptionsExpanded = !isTeamOptionsExpanded },
                    onSelectStandardMode = {
                        isTeeBall = false
                        isTossBall = false
                        val validPositions = if (useDH) {
                            PositionUtils.standardPositions + "ＤＨ"
                        } else {
                            PositionUtils.standardPositions
                        }
                        for (i in simulatorLineups.indices) {
                            val item = simulatorLineups[i]
                            if (item.isStarter && (item.battingOrder > 9 || (item.position !in validPositions && item.position != "未設定"))) {
                                simulatorLineups[i] = item.copy(
                                    isStarter = if (item.battingOrder > 9) false else item.isStarter,
                                    battingOrder = if (item.battingOrder > 9) 0 else item.battingOrder,
                                    position = if (item.battingOrder > 9) "控え" else "未設定"
                                )
                            }
                        }
                    },
                    onSelectTeeBallMode = { isTeeBall = true; isTossBall = false; useDH = false },
                    onSelectTossBallMode = { isTeeBall = false; isTossBall = true; useDH = false },
                    onSelectPlannedInnings = { plannedInnings = it },
                    onToggleHideResting = { hideRestingPlayers = it },
                    onToggleUseDH = { checked ->
                        useDH = checked
                        applyUseDhChange(checked, simulatorLineups, maxBattingOrder = maxBattingOrder)
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "打順人数",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    com.example.baseballscoresheet.ui.components.NumberStepperRow(
                        valueText = "${maxBattingOrder}人",
                        onDecrement = {
                            customMaxBattingOrder = (maxBattingOrder - 1).coerceAtLeast(minBattingOrder)
                        },
                        onIncrement = {
                            customMaxBattingOrder = (maxBattingOrder + 1).coerceAtMost(LineupSimulatorViewModel.MAX_BATTING_ORDER)
                        },
                        canDecrement = maxBattingOrder > minBattingOrder,
                        canIncrement = maxBattingOrder < LineupSimulatorViewModel.MAX_BATTING_ORDER,
                        decrementDescription = "打順人数を減らす",
                        incrementDescription = "打順人数を増やす"
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = battingOrderModeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (maxBattingOrder >= LineupSimulatorViewModel.MAX_BATTING_ORDER) {
                    Text(
                        text = "上限15人です（超過分はベンチ控え扱い）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            if (selectedTeamId != null) {
                val isStarterMode = selectedInningForPreview == "スタメン"
                val currentInningStepCount = remember(subSteps.toList(), selectedInningForPreview) {
                    if (isStarterMode) 0 else subSteps.count { it.inning == selectedInningForPreview }
                }
                val changedPlayerIdsInInning = remember(
                    simulatorLineups.toList(), subSteps.toList(), selectedInningForPreview,
                    effectiveLineupsForPreview, teamPlayers, isTeeBall, isTossBall
                ) {
                    computeChangedPlayerIdsInInning(
                        isStarterMode = isStarterMode,
                        selectedInningForPreview = selectedInningForPreview,
                        simulatorLineups = simulatorLineups.toList(),
                        subSteps = subSteps.toList(),
                        effectiveLineupsForPreview = effectiveLineupsForPreview,
                        teamPlayers = teamPlayers,
                        simGameId = simGameId,
                        teamId = selectedTeamId ?: 0L,
                        isTeeBall = isTeeBall,
                        isTossBall = isTossBall
                    )
                }

                if (selectedTabIndex == 0 || selectedTabIndex == 1) {
                    val currentDisplayLineups = if (isStarterMode) simulatorLineups else effectiveLineupsForPreview
                    val selectedStarterLineup = selectedPlayerId?.let { id ->
                        currentDisplayLineups.find { it.playerId == id && it.isStarter }
                    }
                    InningSelectorBar(
                        selectedInningForPreview = selectedInningForPreview,
                        plannedInnings = plannedInnings,
                        subSteps = subSteps.toList(),
                        isStarterMode = isStarterMode,
                        currentInningStepCount = currentInningStepCount,
                        hasAnyStarter = simulatorLineups.any { it.isStarter },
                        onSelectInning = { inn ->
                            selectedInningForPreview = inn
                            selectedPlayerId = null
                            selectedFromField = false
                        },
                        onRequestClearInning = { inningToClearConfirm = it },
                        onRequestClearAllStarters = { showClearAllStartersDialog = true }
                    )
                    if (selectedStarterLineup != null) {
                        val playerName = teamPlayers.find { it.id == selectedStarterLineup.playerId }?.name ?: "選択中"
                        SelectedStarterActionBar(
                            playerName = playerName,
                            battingOrder = selectedStarterLineup.battingOrder,
                            position = selectedStarterLineup.position,
                            onRemoveFromStarter = {
                                val removed = removePlayerFromStarter(
                                    playerId = selectedStarterLineup.playerId,
                                    isStarterMode = isStarterMode,
                                    simulatorLineups = simulatorLineups,
                                    effectiveLineupsForPreview = effectiveLineupsForPreview,
                                    onCommitInningEdit = ::commitInningEdit
                                )
                                selectedPlayerId = null
                                selectedFromField = false
                                if (removed) {
                                    AppToast.show("${playerName}を未設定（控え）にしました")
                                }
                            },
                            onClearSelection = {
                                selectedPlayerId = null
                                selectedFromField = false
                            }
                        )
                    }
                }

                val benchContent: @Composable () -> Unit = {
                    SimulatorBenchSection(
                        restingCount = restingCount,
                        hideRestingPlayers = hideRestingPlayers,
                        showBenchPlayers = showBenchPlayers,
                        teamPlayers = teamPlayers,
                        currentDisplayLineups = if (isStarterMode) simulatorLineups else effectiveLineupsForPreview,
                        hasAttendanceFilter = selectedAttendanceRecord != null && hideAttendanceAbsentPlayers,
                        absentPlayerIds = attendanceFilterResult.absentPlayerIds,
                        selectedPlayerId = selectedPlayerId,
                        pulseAlpha = pulseAlpha,
                        isSwapCandidate = ::isSwapCandidate,
                        onToggleHideResting = { hideRestingPlayers = !hideRestingPlayers },
                        onToggleShowBench = { showBenchPlayers = it },
                        onPlayerTapped = { onPlayerTapped(it, fromField = false) },
                        onToggleRest = { playerId ->
                            toggleSimulatorPlayerRest(context, playerId, isStarterMode, simulatorLineups)
                        }
                    )
                }

                when (selectedTabIndex) {
                    0 -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        GroundFieldView(
                            lineups = effectiveLineupsForPreview,
                            teamPlayers = teamPlayers,
                            selectedPlayerId = selectedPlayerId,
                            pulseAlpha = pulseAlpha,
                            onPlayerTapped = { onPlayerTapped(it, fromField = true) },
                            onPositionTapped = ::onPositionTapped,
                            isSwapCandidate = ::isSwapCandidate,
                            useDH = useDH,
                            isTeeBall = isTeeBall,
                            isTossBall = isTossBall,
                            changedPlayerIds = changedPlayerIdsInInning
                        )
                        benchContent()
                    }

                    1 -> BattingOrderTabContent(
                        isStarterMode = isStarterMode,
                        isTeeBall = isTeeBall,
                        isTossBall = isTossBall,
                        useDH = useDH,
                        maxBattingOrder = maxBattingOrder,
                        selectedInningForPreview = selectedInningForPreview,
                        effectiveLineupsForPreview = effectiveLineupsForPreview,
                        simulatorLineups = simulatorLineups.toList(),
                        teamPlayers = teamPlayers,
                        selectedPlayerId = selectedPlayerId,
                        pulseAlpha = pulseAlpha,
                        draggingOrder = draggingOrder,
                        dragOverOrder = dragOverOrder,
                        absentPlayerIds = attendanceFilterResult.absentPlayerIds,
                        isSwapCandidate = ::isSwapCandidate,
                        onShareClick = { saveSimulatorLineup(); showShareDialog = true },
                        onPlayerTapped = { onPlayerTapped(it, fromField = false) },
                        onDraggingOrderChange = { draggingOrder = it },
                        onDragOverOrderChange = { dragOverOrder = it },
                        onMoveLineupItem = { from, to ->
                            moveSimulatorLineupItem(from, to, maxBattingOrder, simulatorLineups)
                        },
                        onEmptySlotTapped = { order ->
                            applyEmptySlotAssignment(
                                context = context,
                                order = order,
                                selectedPlayerId = selectedPlayerId,
                                isStarterMode = isStarterMode,
                                isTeeBall = isTeeBall,
                                isTossBall = isTossBall,
                                selectedInningForPreview = selectedInningForPreview,
                                simulatorLineups = simulatorLineups,
                                effectiveLineupsForPreview = effectiveLineupsForPreview,
                                onClearSelection = {
                                    selectedPlayerId = null
                                    selectedFromField = false
                                },
                                onCommitInningEdit = ::commitInningEdit
                            )
                        },
                        onPositionClick = { activeIndexForPositionSelect = it },
                        benchContent = benchContent,
                        modifier = Modifier.weight(1f),
                        onOpenSimulationClick = { showSimulationSheet = true }
                    )

                    2 -> SubstitutionPlanTabContent(
                        simulatorLineups = simulatorLineups.toList(),
                        subSteps = subSteps.toList(),
                        teamPlayers = teamPlayers,
                        simGameId = simGameId,
                        teamId = selectedTeamId ?: 0L,
                        isTeeBall = isTeeBall,
                        isTossBall = isTossBall,
                        useDH = useDH,
                        hideRestingPlayers = hideRestingPlayers,
                        onSelectInningToEdit = { inn ->
                            selectedInningForPreview = inn
                            selectedTabIndex = 0
                        },
                        onRequestAddSubStep = { showAddSubStepDialog = true },
                        onRequestClearInning = { inningToClearConfirm = it },
                        onDeleteSubStep = { subSteps.remove(it) },
                        onSaveClick = { saveSimulatorLineup() },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("スタメンを検討するチームを選択してください。")
                }
            }
        }
    }

    if (showSimulationSheet) {
        val currentOrderLineups = simulatorLineups
            .filter { it.isStarter && it.battingOrder > 0 }
            .sortedBy { it.battingOrder }
        val (countsMap, teamAvgProfile) = remember(allPitchRecords, allGames, selectedTeamId, teamPlayers) {
            val counts = LineupExpectedRunsSimulator.extractBatterCountsFromRecords(
                pitchRecords = allPitchRecords,
                games = allGames,
                teamId = selectedTeamId
            )
            val playerIds = teamPlayers.map { it.id }.toSet()
            val teamAvg = LineupExpectedRunsSimulator.buildTeamAverageProfile(
                countsMap = counts,
                teamPlayerIds = playerIds
            )
            counts to teamAvg
        }
        val batterProfiles = remember(currentOrderLineups, teamPlayers, countsMap, teamAvgProfile, batterPresetOverrides) {
            currentOrderLineups.map { lp ->
                val pName = teamPlayers.find { it.id == lp.playerId }?.name ?: "選手"
                LineupExpectedRunsSimulator.resolveBatterProfile(
                    playerId = lp.playerId,
                    playerName = pName,
                    counts = countsMap[lp.playerId],
                    teamAverage = teamAvgProfile,
                    presetOverride = batterPresetOverrides[lp.playerId]
                )
            }
        }
        LaunchedEffect(batterProfiles, plannedInnings, simulationCount, simulationRules, simulationRerunTrigger) {
            isSimulationRunning = true
            try {
                val res = withContext(Dispatchers.Default) {
                    LineupExpectedRunsSimulator.simulate(
                        battingOrder = batterProfiles,
                        innings = plannedInnings,
                        simulations = simulationCount,
                        seed = LineupExpectedRunsSimulator.DEFAULT_SEED,
                        rules = simulationRules
                    )
                }
                simulationResult = res
            } finally {
                isSimulationRunning = false
            }
        }
        LineupSimulationSheet(
            innings = plannedInnings,
            simulations = simulationCount,
            profiles = batterProfiles,
            presetOverrides = batterPresetOverrides,
            result = simulationResult,
            baseline = baselineSimulation,
            isRunning = isSimulationRunning,
            onSelectSimulations = { simulationCount = it },
            onSelectInnings = { plannedInnings = it },
            simulationRules = simulationRules,
            onSelectSimulationRules = { simulationRules = it },
            savedTournamentRules = appSettings.tournamentRules,
            lockedSlotIndices = lockedSlotIndices,
            onToggleLockSlot = { slotIdx ->
                lockedSlotIndices = if (slotIdx in lockedSlotIndices) {
                    lockedSlotIndices - slotIdx
                } else {
                    lockedSlotIndices + slotIdx
                }
            },
            teamAverage = teamAvgProfile,
            onReorderOrder = { orderedIds ->
                applyOrderedLineupWithSubStepRemap(orderedIds, simulatorLineups, subSteps)
            },
            onApplyOrder = { orderedIds ->
                applyOrderedLineupWithSubStepRemap(orderedIds, simulatorLineups, subSteps)
                AppToast.success("打順をスタメンへ適用しました（守備位置は固定）")
            },
            onSaveBaseline = {
                simulationResult?.let {
                    baselineSimulation = it
                    AppToast.show("現在の打順を基準(A)として保存しました")
                }
            },
            onClearBaseline = { baselineSimulation = null },
            onPresetChange = { playerId, preset ->
                batterPresetOverrides = if (preset == null) {
                    batterPresetOverrides - playerId
                } else {
                    batterPresetOverrides + (playerId to preset)
                }
            },
            onResetPresets = { batterPresetOverrides = emptyMap() },
            onRerun = { simulationRerunTrigger++ },
            onDismiss = { showSimulationSheet = false }
        )
    }

    if (showDiscardDialog) {
        UnsavedChangesDialog(
            onSaveAndExit = {
                showDiscardDialog = false
                saveSimulatorLineup(onSaved = onBack)
            },
            onDiscard = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false },
            title = "未保存の変更があります"
        )
    }
}
