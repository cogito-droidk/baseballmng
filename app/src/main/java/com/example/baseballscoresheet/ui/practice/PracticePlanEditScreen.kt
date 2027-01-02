package com.example.baseballscoresheet.ui.practice

import com.example.baseballscoresheet.ui.components.AppToast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import com.example.baseballscoresheet.ui.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.LocalIsDarkTheme
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.components.StepWizardFooter
import com.example.baseballscoresheet.ui.components.StepWizardItem
import com.example.baseballscoresheet.ui.components.StepWizardTabBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

@Composable
fun PracticePlanEditScreen(
    repository: DataRepository,
    planId: Long,
    teamId: Long,
    isCopy: Boolean,
    initialReadOnly: Boolean = false,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val viewModel: PracticePlanEditViewModel = viewModel(
        factory = PracticePlanEditViewModel.provideFactory(repository)
    )

    val teams by repository.teams.collectAsState()
    val myTeam = remember(teams, teamId) {
        teams.find { it.id == teamId } ?: teams.find { it.isMyTeam } ?: teams.firstOrNull()
    }
    val activeTeamId = myTeam?.id ?: 1L
    val teamName = myTeam?.name ?: "自チーム"

    val allCoaches by repository.coaches.collectAsState()
    val teamCoaches = remember(allCoaches, activeTeamId) {
        allCoaches.filter { it.teamId == activeTeamId }.sortedByRoleAndLabel()
    }
    val defaultPracticeCoaches = remember(teamCoaches) {
        teamCoaches.filter { it.isActive && !it.excludeFromDefaultPractice }
    }
    val optionalPracticeCoaches = remember(teamCoaches) {
        teamCoaches.filter { !it.isActive || it.excludeFromDefaultPractice }
    }
    var showOptionalCoaches by rememberSaveable { mutableStateOf(false) }

    val allPlayers by repository.players.collectAsState()
    val teamPlayers = remember(allPlayers, activeTeamId) {
        allPlayers.filter { it.teamId == activeTeamId && !it.isTemporary }.sortedByGradeAndNumber()
    }
    val defaultPracticePlayers = remember(teamPlayers) {
        teamPlayers.filter { it.isActive && !it.excludeFromDefaultPractice }
    }
    val optionalPracticePlayers = remember(teamPlayers) {
        teamPlayers.filter { !it.isActive || it.excludeFromDefaultPractice }
    }
    var showOptionalPlayers by rememberSaveable { mutableStateOf(false) }

    val practicePlans by repository.practicePlans.collectAsState()
    val allAttendanceRecords by repository.attendanceRecords.collectAsState()
    val teamAttendanceRecords = remember(allAttendanceRecords, activeTeamId) {
        allAttendanceRecords.filter { it.teamId == activeTeamId }
    }
    val allDivisions by repository.teamDivisions.collectAsState()
    val teamSeasons by repository.teamSeasons.collectAsState()
    val currentSeasonId = remember(teamSeasons, activeTeamId) {
        teamSeasons.firstOrNull { it.teamId == activeTeamId && it.isCurrent }?.id
    }
    val teamDivisions = remember(allDivisions, activeTeamId) {
        allDivisions
            .filter { it.teamId == activeTeamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }

    val existingPlan = remember(practicePlans, planId) {
        if (planId == 0L) null else practicePlans.find { it.id == planId }
    }

    val todayStr = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.JAPAN).format(Calendar.getInstance().time)
    }

    // 基本設定のアコーディオン開閉ステート（新規作成時は開く、既存編集時は折りたたみ）
    var isBasicExpanded by rememberSaveable { mutableStateOf(planId == 0L || isCopy) }

    val appSettings by repository.appSettings.collectAsState()
    val allGames by repository.games.collectAsState()

    // 過去のグラウンド履歴サジェスト用リスト（基本設定を開いたときのみ算出して初期遷移負荷を抑制）
    val suggestedLocations = remember(isBasicExpanded, practicePlans, allGames, appSettings.savedLocations) {
        if (!isBasicExpanded) {
            emptyList()
        } else {
            viewModel.buildSuggestedLocations(
                practicePlans = practicePlans,
                games = allGames,
                savedLocations = appSettings.savedLocations
            )
        }
    }

    // 基本情報ステート（既存プランが取得済みの場合は初回コンポーズから同期初期化し、遷移時のちらつき・再描画を防止）
    val seedPlan = remember(planId) { existingPlan }
    var date by remember(planId, isCopy) {
        mutableStateOf(
            when {
                seedPlan == null -> todayStr
                isCopy -> todayStr
                else -> seedPlan.date
            }
        )
    }
    var title by remember(planId, isCopy) {
        mutableStateOf(
            when {
                seedPlan == null -> "半日練習"
                isCopy -> "${seedPlan.title} (コピー)"
                else -> seedPlan.title
            }
        )
    }
    var startTime by remember(planId) { mutableStateOf(seedPlan?.startTime ?: "09:00") }
    var endTime by remember(planId) { mutableStateOf(seedPlan?.endTime ?: "12:30") }
    var location by remember(planId) { mutableStateOf(seedPlan?.location ?: "本拠地グラウンド") }
    var notes by remember(planId) { mutableStateOf(seedPlan?.notes ?: "") }
    var isCancelled by remember(planId, isCopy) {
        mutableStateOf(if (isCopy) false else (seedPlan?.isCancelled ?: false))
    }
    val participatingCoaches = remember(planId) {
        mutableStateListOf<String>().apply {
            if (seedPlan != null) addAll(seedPlan.participatingCoachNames)
        }
    }
    val participatingPlayerIds = remember(planId) {
        mutableStateListOf<Long>().apply {
            if (seedPlan != null) addAll(seedPlan.participatingPlayerIds)
        }
    }
    val selectedDivisionIds = remember(planId) {
        mutableStateListOf<Long>().apply {
            if (seedPlan != null) addAll(seedPlan.divisionIds)
        }
    }
    val coachAttendances = remember(planId) {
        mutableStateMapOf<String, String>().apply {
            if (seedPlan != null) putAll(seedPlan.coachAttendances)
        }
    }
    val playerAttendances = remember(planId) {
        mutableStateMapOf<Long, String>().apply {
            if (seedPlan != null) putAll(seedPlan.playerAttendances)
        }
    }
    val guestPlayerNames = remember(planId) {
        mutableStateListOf<String>().apply {
            if (seedPlan != null) addAll(seedPlan.guestPlayerNames)
        }
    }
    val items = remember(planId) {
        mutableStateListOf<PracticeItem>().apply {
            if (seedPlan != null) addAll(seedPlan.items)
        }
    }

    // 文字サイズ調整倍率（端末設定として永続化）
    var practiceFontScale by remember { mutableFloatStateOf(PracticePreferences.getFontScale(context)) }
    var showFontSizeMenu by remember { mutableStateOf(false) }

    // タイムテーブルの午前・午後表示切り替え（0: すべて, 1: 午前の部, 2: 午後の部）
    var selectedPeriodFilter by rememberSaveable { mutableIntStateOf(1) }

    fun currentComparablePlan(): PracticePlan {
        return PracticePlan(
            id = 0L,
            teamId = 0L,
            date = date,
            title = title.trim(),
            startTime = startTime.trim(),
            endTime = endTime.trim(),
            location = location.trim(),
            notes = notes.trim(),
            items = items.toList(),
            participatingCoachNames = participatingCoaches.toList(),
            participatingPlayerIds = participatingPlayerIds.toList(),
            coachAttendances = coachAttendances.toMap(),
            playerAttendances = playerAttendances.toMap(),
            guestPlayerNames = guestPlayerNames.toList(),
            createdAt = 0L,
            isCancelled = isCancelled,
            divisionIds = selectedDivisionIds.distinct().sorted()
        )
    }

    // 初期化（既存プランが初回で同期取得できた場合は即座に初期化済みとする）
    var isInitialized by remember(planId) { mutableStateOf(seedPlan != null) }
    var initialPlanSnapshot by remember(planId) {
        mutableStateOf(if (seedPlan != null) currentComparablePlan() else null)
    }

    LaunchedEffect(existingPlan) {
        if (!isInitialized && existingPlan != null) {
            date = if (isCopy) todayStr else existingPlan.date
            title = if (isCopy) "${existingPlan.title} (コピー)" else existingPlan.title
            startTime = existingPlan.startTime
            endTime = existingPlan.endTime
            location = existingPlan.location
            notes = existingPlan.notes
            isCancelled = if (isCopy) false else existingPlan.isCancelled
            participatingCoaches.clear()
            participatingCoaches.addAll(existingPlan.participatingCoachNames)
            participatingPlayerIds.clear()
            participatingPlayerIds.addAll(existingPlan.participatingPlayerIds)
            coachAttendances.clear()
            coachAttendances.putAll(existingPlan.coachAttendances)
            playerAttendances.clear()
            playerAttendances.putAll(existingPlan.playerAttendances)
            guestPlayerNames.clear()
            guestPlayerNames.addAll(existingPlan.guestPlayerNames)
            selectedDivisionIds.clear()
            selectedDivisionIds.addAll(existingPlan.divisionIds)
            items.clear()
            items.addAll(existingPlan.items)
            isInitialized = true
            initialPlanSnapshot = currentComparablePlan()
        } else if (!isInitialized && planId == 0L) {
            // 新規作成時の初期デフォルト（移行済・未入団など既定除外メンバーは含めない）
            participatingCoaches.addAll(defaultPracticeCoaches.map { it.name })
            participatingPlayerIds.addAll(defaultPracticePlayers.map { it.id })
            coachAttendances.clear()
            playerAttendances.clear()
            guestPlayerNames.clear()
            // デフォルトの基本メニュー
            items.addAll(
                viewModel.buildDefaultNewPlanItems(
                    defaultCoaches = defaultPracticeCoaches,
                    defaultPlayers = defaultPracticePlayers
                )
            )
            isInitialized = true
            initialPlanSnapshot = currentComparablePlan()
        }
    }

    val drillNotes by repository.drillNotes.collectAsState()
    val practicePresets by repository.practicePresets.collectAsState()
    val rotationStationTemplates by repository.rotationStationTemplates.collectAsState()
    val dialogState = remember { PracticeEditDialogState() }

    val itemsSnapshot = items.toList()
    val itemTimes = remember(startTime, itemsSnapshot) {
        viewModel.calculateItemTimes(startTime, itemsSnapshot)
    }
    val itemPeriods = remember(itemsSnapshot, itemTimes) { classifyPracticePeriods(itemsSnapshot, itemTimes.map { it.first }) }
    val morningCount = remember(itemPeriods) { itemPeriods.count { it == PracticeSessionPeriod.MORNING } }
    val afternoonCount = remember(itemPeriods) { itemPeriods.count { it == PracticeSessionPeriod.AFTERNOON } }
    val hasBothPeriods = morningCount > 0 && afternoonCount > 0
    val effectivePeriodFilter = if (hasBothPeriods) selectedPeriodFilter else 0

    // 閲覧モード／編集モード切替（新規作成・コピー時は常に編集モード）
    var isReadOnly by rememberSaveable(planId, isCopy, initialReadOnly) {
        mutableStateOf(initialReadOnly && planId != 0L && !isCopy)
    }

    // 閲覧モード用の現在時刻（30秒間隔で自動更新）
    var currentDateAndMinute by remember { mutableStateOf(currentDateAndMinuteOfDay()) }
    LaunchedEffect(isReadOnly) {
        if (isReadOnly) {
            while (true) {
                currentDateAndMinute = currentDateAndMinuteOfDay()
                delay(30_000L)
            }
        }
    }
    val activeStatus = remember(isReadOnly, date, startTime, itemsSnapshot, currentDateAndMinute) {
        if (!isReadOnly) {
            null
        } else {
            findActivePracticeItem(
                planDate = date,
                startTime = startTime,
                items = itemsSnapshot,
                currentDateStr = currentDateAndMinute.first,
                currentMinuteOfDay = currentDateAndMinute.second
            )
        }
    }

    // 表示中のタブ（すべて／午前の部／午後の部）の末尾へ追加する共通ヘルパー
    fun insertItemForCurrentTab(newItem: PracticeItem, showToast: Boolean = true) {
        val insertIndex = resolveInsertIndexForPeriodTab(itemPeriods, effectivePeriodFilter)
        items.add(insertIndex, newItem)
        if (showToast) {
            val tabLabel = when (effectivePeriodFilter) {
                1 -> "午前の部の最後"
                2 -> "午後の部の最後"
                else -> "最後"
            }
            AppToast.show("「${newItem.title}」を${tabLabel}に追加しました")
        }
    }

    fun addPreset(preset: PracticePreset) {
        val newItem = viewModel.buildPresetItem(
            title = preset.title,
            duration = preset.durationMinutes,
            category = preset.category,
            type = preset.type,
            rounds = preset.rounds,
            restMinutes = preset.restBetweenRoundsMinutes,
            notes = preset.notes,
            participatingCoaches = participatingCoaches.toList(),
            participatingPlayerIds = participatingPlayerIds.toList(),
            teamPlayers = teamPlayers,
            guestPlayerNames = guestPlayerNames.toList(),
            rotationStationTemplates = rotationStationTemplates,
            existingItems = items.toList()
        )
        insertItemForCurrentTab(newItem)
    }

    fun buildPlan(): PracticePlan {
        val finalId = if (isCopy || planId == 0L) System.currentTimeMillis() else planId
        return PracticePlan(
            id = finalId,
            teamId = activeTeamId,
            date = date,
            title = title.trim(),
            startTime = startTime.trim(),
            endTime = endTime.trim(),
            location = location.trim(),
            notes = notes.trim(),
            items = items.toList(),
            participatingCoachNames = participatingCoaches.toList(),
            participatingPlayerIds = participatingPlayerIds.toList(),
            coachAttendances = coachAttendances.toMap(),
            playerAttendances = playerAttendances.toMap(),
            guestPlayerNames = guestPlayerNames.toList(),
            createdAt = System.currentTimeMillis(),
            seasonId = if (isCopy || planId == 0L) currentSeasonId else existingPlan?.seasonId,
            isCancelled = isCancelled,
            divisionIds = selectedDivisionIds.distinct()
        )
    }

    val hasUnsavedChanges by remember {
        derivedStateOf {
            val snap = initialPlanSnapshot ?: return@derivedStateOf false
            snap != currentComparablePlan()
        }
    }

    fun handleBack() {
        if (!isReadOnly && hasUnsavedChanges) {
            dialogState.showDiscardDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = !isReadOnly && hasUnsavedChanges) {
        dialogState.showDiscardDialog = true
    }

    var isSaving by remember { mutableStateOf(false) }

    fun savePlan(onSaved: () -> Unit = { onBack() }) {
        if (isSaving) return
        if (title.isBlank()) {
            AppToast.show("練習名を入力してください")
            return
        }
        isSaving = true
        val plan = buildPlan()
        scope.launch {
            try {
                viewModel.savePlan(plan)
                initialPlanSnapshot = currentComparablePlan()
                AppToast.show("練習計画を保存しました")
                onSaved()
            } finally {
                isSaving = false
            }
        }
    }

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    val totalPlannedMinutes = remember(startTime, endTime) {
        val s = parseTimeToMinutesOrNull(startTime)
        val e = parseTimeToMinutesOrNull(endTime)
        if (s != null && e != null && e > s) e - s else null
    }
    val usedMenuMinutes = remember(items.toList()) {
        items.sumOf { calculatePracticeItemDurationMinutes(it) }
    }

    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * practiceFontScale
        )
    ) {
        Scaffold(
            topBar = {
                if (isReadOnly) {
                    PracticePlanViewTopBar(
                        practiceFontScale = practiceFontScale,
                        showFontSizeMenu = showFontSizeMenu,
                        onShowFontSizeMenuChange = { showFontSizeMenu = it },
                        onSelectFontScale = { scale ->
                            practiceFontScale = scale
                            PracticePreferences.setFontScale(context, scale)
                            showFontSizeMenu = false
                        },
                        onBackClick = { handleBack() },
                        onShareClick = { dialogState.showShareDialog = true },
                        onSwitchToEditClick = { isReadOnly = false }
                    )
                } else {
                    PracticePlanEditTopBar(
                        isNewOrCopy = planId == 0L || isCopy,
                        practiceFontScale = practiceFontScale,
                        showFontSizeMenu = showFontSizeMenu,
                        onShowFontSizeMenuChange = { showFontSizeMenu = it },
                        onSelectFontScale = { scale ->
                            practiceFontScale = scale
                            PracticePreferences.setFontScale(context, scale)
                            showFontSizeMenu = false
                        },
                        onBackClick = { handleBack() },
                        onShareClick = { dialogState.showShareDialog = true },
                        onSaveClick = { savePlan() },
                        isSaving = isSaving
                    )
                }
            },
            bottomBar = {
                if (!isReadOnly) {
                    if (currentStep == 0) {
                        StepWizardFooter(
                            secondaryActionText = "キャンセル",
                            onSecondaryAction = { handleBack() },
                            primaryActionText = "次へ：タイムテーブル",
                            primaryTrailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                            onPrimaryAction = { currentStep = 1 }
                        )
                    } else {
                        StepWizardFooter(
                            secondaryActionText = "戻る",
                            secondaryLeadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                            onSecondaryAction = { currentStep = 0 },
                            primaryActionText = "保存",
                            primaryLeadingIcon = Icons.Outlined.Save,
                            isPrimaryLoading = isSaving,
                            onPrimaryAction = { savePlan() }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (!isReadOnly && currentStep == 1) {
                    ExtendedFloatingActionButton(
                        onClick = { dialogState.showAddMenuSheet = true },
                        icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        text = { Text("メニューを追加") }
                    )
                }
            },
            modifier = modifier
        ) { innerPadding ->
            ResponsiveContentContainer(
                maxWidth = ResponsiveMaxWidth.Form,
                modifier = Modifier.padding(innerPadding)
            ) {
                if (isReadOnly) {
                    PracticePlanViewBody(
                        planId = planId,
                        date = date,
                        title = title,
                        startTime = startTime,
                        endTime = endTime,
                        location = location,
                        notes = notes,
                        isCancelled = isCancelled,
                        teamDivisions = teamDivisions,
                        selectedDivisionIds = selectedDivisionIds.toList(),
                        participatingCoaches = participatingCoaches.toList(),
                        participatingPlayerIds = participatingPlayerIds.toList(),
                        guestPlayerNames = guestPlayerNames.toList(),
                        coachAttendances = coachAttendances.toMap(),
                        playerAttendances = playerAttendances.toMap(),
                        allPlayers = allPlayers,
                        items = itemsSnapshot,
                        itemTimes = itemTimes,
                        itemPeriods = itemPeriods,
                        morningCount = morningCount,
                        afternoonCount = afternoonCount,
                        hasBothPeriods = hasBothPeriods,
                        effectivePeriodFilter = effectivePeriodFilter,
                        onSelectPeriodFilter = { selectedPeriodFilter = it },
                        onShareClick = { dialogState.showShareDialog = true },
                        activeStatus = activeStatus,
                        isDark = isDark
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StepWizardTabBar(
                            steps = listOf(
                                StepWizardItem(
                                    label = "基本・参加",
                                    badgeText = "${participatingPlayerIds.size}名"
                                ),
                                StepWizardItem(
                                    label = "タイムテーブル",
                                    badgeText = items.size.takeIf { it > 0 }?.let { "${it}件" }
                                )
                            ),
                            currentStep = currentStep,
                            onStepSelected = { currentStep = it }
                        )

                        val lazyListState = rememberLazyListState()
                        val reorderableLazyListState = rememberReorderableLazyListState(lazyListState) { from, to ->
                            val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
                            val toKey = to.key as? String ?: return@rememberReorderableLazyListState
                            val fromIdx = items.indexOfFirst { it.id == fromKey }
                            val toIdx = items.indexOfFirst { it.id == toKey }
                            if (fromIdx != -1 && toIdx != -1 && fromIdx != toIdx) {
                                items.add(toIdx, items.removeAt(fromIdx))
                            }
                        }

                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(top = AppSpacing.sm, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            if (currentStep == 0) {
                                item {
                                    PracticeBasicSettingsCard(
                                        isBasicExpanded = true,
                                        onToggleExpanded = { isBasicExpanded = !isBasicExpanded },
                                        isDark = isDark,
                                        date = date,
                                        onDateChange = { date = it },
                                        title = title,
                                        onTitleChange = { title = it },
                                        startTime = startTime,
                                        onStartTimeChange = { startTime = it },
                                        endTime = endTime,
                                        onEndTimeChange = { endTime = it },
                                        location = location,
                                        onLocationChange = { location = it },
                                        notes = notes,
                                        onNotesChange = { notes = it },
                                        isCancelled = isCancelled,
                                        onIsCancelledChange = { isCancelled = it },
                                        suggestedLocations = suggestedLocations,
                                        teamDivisions = teamDivisions,
                                        selectedDivisionIds = selectedDivisionIds.toList(),
                                        onToggleDivision = { divId ->
                                            if (divId in selectedDivisionIds) selectedDivisionIds.remove(divId)
                                            else selectedDivisionIds.add(divId)
                                        },
                                        onClearAllDivisions = { selectedDivisionIds.clear() },
                                        onApplyDivisionPlayers = {
                                            val targetDivIds = selectedDivisionIds.toSet()
                                            val matchedPlayers = if (targetDivIds.isEmpty()) defaultPracticePlayers
                                            else defaultPracticePlayers.filter { p -> p.divisionIds.any { it in targetDivIds } }
                                            participatingPlayerIds.clear()
                                            participatingPlayerIds.addAll(matchedPlayers.map { it.id })
                                            AppToast.show("対象選手（${matchedPlayers.size}名）を出席に反映しました")
                                        },
                                        teamCoaches = teamCoaches,
                                        defaultPracticeCoaches = defaultPracticeCoaches,
                                        optionalPracticeCoaches = optionalPracticeCoaches,
                                        showOptionalCoaches = showOptionalCoaches,
                                        onToggleOptionalCoaches = { showOptionalCoaches = !showOptionalCoaches },
                                        participatingCoaches = participatingCoaches.toList(),
                                        coachAttendances = coachAttendances.toMap(),
                                        onSelectAllCoaches = {
                                            val selectedOptional = participatingCoaches.filter { name ->
                                                optionalPracticeCoaches.any { it.name == name }
                                            }
                                            participatingCoaches.clear()
                                            participatingCoaches.addAll(defaultPracticeCoaches.map { it.name })
                                            selectedOptional.forEach { if (!participatingCoaches.contains(it)) participatingCoaches.add(it) }
                                        },
                                        onClearAllCoaches = {
                                            participatingCoaches.clear()
                                            coachAttendances.clear()
                                        },
                                        onAddCustomCoachClick = { dialogState.showCustomCoachDialog = true },
                                        onCoachChipClick = { coachName, isSelected, attNote ->
                                            if (isSelected) dialogState.openCoachAttendance(coachName, attNote)
                                            else participatingCoaches.add(coachName)
                                        },
                                        teamPlayers = teamPlayers,
                                        defaultPracticePlayers = defaultPracticePlayers,
                                        optionalPracticePlayers = optionalPracticePlayers,
                                        showOptionalPlayers = showOptionalPlayers,
                                        onToggleOptionalPlayers = { showOptionalPlayers = !showOptionalPlayers },
                                        participatingPlayerIds = participatingPlayerIds.toList(),
                                        playerAttendances = playerAttendances.toMap(),
                                        guestPlayerNames = guestPlayerNames.toList(),
                                        onSelectAllPlayers = {
                                            val preEnrolledIds = participatingPlayerIds.filter { id ->
                                                teamPlayers.find { it.id == id }?.isPreEnrolled() == true
                                            }
                                            participatingPlayerIds.clear()
                                            participatingPlayerIds.addAll(defaultPracticePlayers.filterNot { it.isPreEnrolled() }.map { it.id })
                                            participatingPlayerIds.addAll(preEnrolledIds)
                                        },
                                        onClearAllPlayers = {
                                            participatingPlayerIds.clear()
                                            playerAttendances.clear()
                                        },
                                        onAddGuestPlayerClick = { dialogState.showGuestPlayerDialog = true },
                                        onPlayerChipClick = { player, isSelected, attNote ->
                                            if (isSelected) dialogState.openPlayerAttendance(player, attNote)
                                            else participatingPlayerIds.add(player.id)
                                        },
                                        onRemoveGuestPlayer = { guestPlayerNames.remove(it) },
                                        onAttendanceImportClick = { dialogState.showAttendanceImportDialog = true }
                                    )
                                }
                            } else {
                                item {
                                    PracticeStep2SummaryBar(
                                        date = date,
                                        startTime = startTime,
                                        endTime = endTime,
                                        location = location,
                                        playerCount = participatingPlayerIds.size + guestPlayerNames.size,
                                        coachCount = participatingCoaches.size,
                                        onClick = { currentStep = 0 }
                                    )
                                }
                                item {
                                    PracticeDurationAllocationBar(
                                        usedMinutes = usedMenuMinutes,
                                        totalMinutes = totalPlannedMinutes
                                    )
                                }
                                item {
                                    PracticeTimetableHeader(
                                        totalCount = items.size,
                                        morningCount = morningCount,
                                        afternoonCount = afternoonCount,
                                        hasBothPeriods = hasBothPeriods,
                                        effectivePeriodFilter = effectivePeriodFilter,
                                        onSelectPeriodFilter = { selectedPeriodFilter = it }
                                    )
                                }

                                practiceTimetableItems(
                                    items = items,
                                    reorderableState = reorderableLazyListState,
                                    itemTimes = itemTimes,
                                    itemPeriods = itemPeriods,
                                    effectivePeriodFilter = effectivePeriodFilter,
                                    isDark = isDark,
                                    allPlayers = allPlayers,
                                    coachAttendances = coachAttendances,
                                    playerAttendances = playerAttendances,
                                    onEditItem = { dialogState.openEditItem(it) },
                                    onDuplicateItem = { index, item ->
                                        val copied = item.copy(
                                            id = UUID.randomUUID().toString(),
                                            stations = item.stations.map { it.copy(id = UUID.randomUUID().toString()) }
                                        )
                                        items.add(index + 1, copied)
                                        AppToast.show("「${item.title}」を複製しました")
                                    }
                                )
                            }
                        }
                    }
                }
            }

            PracticePlanEditOverlays(
                dialogState = dialogState,
                repository = repository,
                date = date,
                teamName = teamName,
                teamDivisions = teamDivisions,
                teamCoaches = teamCoaches,
                teamPlayers = teamPlayers,
                allPlayers = allPlayers,
                teamAttendanceRecords = teamAttendanceRecords,
                drillNotes = drillNotes,
                practicePresets = practicePresets,
                rotationStationTemplates = rotationStationTemplates,
                items = items,
                participatingCoaches = participatingCoaches,
                participatingPlayerIds = participatingPlayerIds,
                coachAttendances = coachAttendances,
                playerAttendances = playerAttendances,
                guestPlayerNames = guestPlayerNames,
                onBuildPlan = { buildPlan() },
                onInsertItemForCurrentTab = { insertItemForCurrentTab(it) },
                onAddPreset = { addPreset(it) },
                onSavePlan = { savePlan() },
                onBack = onBack
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PracticePlanEditTopBar(
    isNewOrCopy: Boolean,
    practiceFontScale: Float,
    showFontSizeMenu: Boolean,
    onShowFontSizeMenuChange: (Boolean) -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onSaveClick: () -> Unit,
    isSaving: Boolean = false
) {
    TopAppBar(
        title = {
            Text(
                text = if (isNewOrCopy) "練習計画の新規作成" else "練習計画の編集",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る")
            }
        },
        actions = {
            Box {
                TextButton(
                    onClick = { onShowFontSizeMenuChange(true) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = when {
                            practiceFontScale >= 1.25f -> "Aa大"
                            practiceFontScale >= 1.1f -> "Aa中"
                            else -> "Aa"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                DropdownMenu(
                    expanded = showFontSizeMenu,
                    onDismissRequest = { onShowFontSizeMenuChange(false) }
                ) {
                    listOf(
                        1.0f to "文字サイズ: 標準 (100%)",
                        1.15f to "文字サイズ: やや大 (115%)",
                        1.3f to "文字サイズ: 大 (130%)"
                    ).forEach { (scale, label) ->
                        val selected = kotlin.math.abs(practiceFontScale - scale) < 0.05f
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (selected) "✓ $label" else "　 $label",
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = { onSelectFontScale(scale) }
                        )
                    }
                }
            }
            IconButton(onClick = onShareClick) {
                Icon(Icons.Outlined.Share, contentDescription = "練習メニュー画像を共有")
            }
            TextButton(onClick = onSaveClick, enabled = !isSaving) {
                Text("保存", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
