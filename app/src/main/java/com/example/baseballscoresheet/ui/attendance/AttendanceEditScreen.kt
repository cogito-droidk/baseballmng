package com.example.baseballscoresheet.ui.attendance

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.*
import kotlinx.coroutines.launch

private val QUICK_NOTE_PRESETS = listOf("10:00〜", "〜12:00早退", "午後から", "午前のみ", "遅刻")
private val TITLE_PRESETS = listOf("午前練習", "午後練習", "1日練習", "練習試合", "公式戦")

private data class AttendanceEditSnapshot(
    val date: String,
    val title: String,
    val seasonId: Long?,
    val divisionIds: List<Long>,
    val playerStatuses: Map<Long, AttendanceStatus>,
    val playerNotes: Map<Long, String>,
    val coachStatuses: Map<Long, AttendanceStatus>,
    val coachNotes: Map<Long, String>,
    val guestPlayerNames: List<String>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AttendanceEditScreen(
    repository: DataRepository,
    recordId: Long,
    teamId: Long,
    isCopy: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val allPlayers by repository.players.collectAsState()
    val allCoaches by repository.coaches.collectAsState()
    val allSeasons by repository.teamSeasons.collectAsState()
    val allSeasonPlayers by repository.seasonPlayers.collectAsState()
    val allSeasonCoaches by repository.seasonCoaches.collectAsState()
    val allDivisions by repository.teamDivisions.collectAsState()
    val allRecords by repository.attendanceRecords.collectAsState()

    val myTeam = remember(teams, teamId) {
        teams.find { it.id == teamId } ?: teams.find { it.isMyTeam } ?: teams.firstOrNull()
    }
    val activeTeamId = myTeam?.id ?: 1L

    val teamSeasons = remember(allSeasons, activeTeamId) {
        allSeasons.filter { it.teamId == activeTeamId }.sortedForFilter()
    }
    val defaultSeasonId = remember(teamSeasons) {
        teamSeasons.find { it.isCurrent }?.id ?: teamSeasons.firstOrNull()?.id
    }
    val teamDivisions = remember(allDivisions, activeTeamId) {
        allDivisions
            .filter { it.teamId == activeTeamId && it.isActive }
            .sortedWith(compareBy<TeamDivision> { it.sortOrder }.thenBy { it.id })
    }

    val existingRecord = remember(allRecords, recordId) {
        if (recordId == 0L) null else allRecords.find { it.id == recordId }
    }
    val todayStr = remember { AttendanceLogic.todayDateString() }

    var date by remember(recordId, isCopy) {
        mutableStateOf(
            when {
                existingRecord == null -> todayStr
                isCopy -> todayStr
                else -> existingRecord.date
            }
        )
    }
    var title by remember(recordId, isCopy) {
        mutableStateOf(
            when {
                existingRecord == null -> "午前練習"
                isCopy -> if (existingRecord.title.isBlank()) "" else "${existingRecord.title} (コピー)"
                else -> existingRecord.title
            }
        )
    }
    var selectedSeasonId by remember(recordId, defaultSeasonId) {
        mutableStateOf(existingRecord?.seasonId ?: defaultSeasonId)
    }
    val selectedDivisionIds = remember(recordId) {
        mutableStateListOf<Long>().apply {
            if (existingRecord != null) addAll(existingRecord.divisionIds)
        }
    }
    val playerStatuses = remember(recordId) {
        mutableStateMapOf<Long, AttendanceStatus>().apply {
            if (existingRecord != null) putAll(existingRecord.playerStatuses)
        }
    }
    val playerNotes = remember(recordId) {
        mutableStateMapOf<Long, String>().apply {
            if (existingRecord != null) putAll(existingRecord.playerNotes)
        }
    }
    val coachStatuses = remember(recordId) {
        mutableStateMapOf<Long, AttendanceStatus>().apply {
            if (existingRecord != null) putAll(existingRecord.coachStatuses)
        }
    }
    val coachNotes = remember(recordId) {
        mutableStateMapOf<Long, String>().apply {
            if (existingRecord != null) putAll(existingRecord.coachNotes)
        }
    }
    val guestPlayerNames = remember(recordId) {
        mutableStateListOf<String>().apply {
            if (existingRecord != null) addAll(existingRecord.guestPlayerNames)
        }
    }

    fun currentSnapshot() = AttendanceEditSnapshot(
        date = date,
        title = title,
        seasonId = selectedSeasonId,
        divisionIds = selectedDivisionIds.toList(),
        playerStatuses = playerStatuses.toMap(),
        playerNotes = playerNotes.toMap(),
        coachStatuses = coachStatuses.toMap(),
        coachNotes = coachNotes.toMap(),
        guestPlayerNames = guestPlayerNames.toList()
    )
    var initialSnapshot by remember(recordId, isCopy) { mutableStateOf(currentSnapshot()) }

    var isSyncedFromRepo by remember(recordId) { mutableStateOf(existingRecord != null) }
    LaunchedEffect(existingRecord, defaultSeasonId) {
        if (!isSyncedFromRepo && existingRecord != null) {
            date = if (isCopy) todayStr else existingRecord.date
            title = if (isCopy) {
                if (existingRecord.title.isBlank()) "" else "${existingRecord.title} (コピー)"
            } else {
                existingRecord.title
            }
            selectedSeasonId = existingRecord.seasonId ?: defaultSeasonId
            selectedDivisionIds.clear()
            selectedDivisionIds.addAll(existingRecord.divisionIds)
            playerStatuses.clear()
            playerStatuses.putAll(existingRecord.playerStatuses)
            playerNotes.clear()
            playerNotes.putAll(existingRecord.playerNotes)
            coachStatuses.clear()
            coachStatuses.putAll(existingRecord.coachStatuses)
            coachNotes.clear()
            coachNotes.putAll(existingRecord.coachNotes)
            guestPlayerNames.clear()
            guestPlayerNames.addAll(existingRecord.guestPlayerNames)
            isSyncedFromRepo = true
            initialSnapshot = currentSnapshot()
        } else if (existingRecord == null && initialSnapshot.seasonId == null && selectedSeasonId != null) {
            initialSnapshot = initialSnapshot.copy(seasonId = selectedSeasonId)
        }
    }

    val hasUnsavedChanges by remember {
        derivedStateOf { currentSnapshot() != initialSnapshot }
    }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val handleBack: () -> Unit = {
        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
    }
    BackHandler(enabled = hasUnsavedChanges) {
        showDiscardDialog = true
    }

    val eligiblePlayers = remember(
        allPlayers, allSeasonPlayers, activeTeamId, selectedSeasonId, selectedDivisionIds.toList()
    ) {
        AttendanceLogic.resolveEligiblePlayers(
            players = allPlayers,
            seasonPlayers = allSeasonPlayers,
            teamId = activeTeamId,
            seasonId = selectedSeasonId,
            divisionIds = selectedDivisionIds.toList()
        )
    }

    val eligibleCoaches = remember(allCoaches, allSeasonCoaches, activeTeamId, selectedSeasonId) {
        AttendanceLogic.resolveEligibleCoaches(
            coaches = allCoaches,
            seasonCoaches = allSeasonCoaches,
            teamId = activeTeamId,
            seasonId = selectedSeasonId
        )
    }

    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    if (showDatePicker) {
        CalendarDatePickerDialog(
            initialDate = date,
            onDateSelected = { date = it },
            onDismiss = { showDatePicker = false }
        )
    }

    var isSaving by remember { mutableStateOf(false) }

    fun saveAndExit() {
        if (isSaving) return
        isSaving = true
        val targetId = if (recordId == 0L || isCopy) 0L else recordId
        val cleanedPlayerNotes = playerNotes
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }
        val cleanedCoachNotes = coachNotes
            .mapValues { it.value.trim() }
            .filterValues { it.isNotEmpty() }
        val record = AttendanceRecord(
            id = targetId,
            teamId = activeTeamId,
            seasonId = selectedSeasonId,
            divisionIds = selectedDivisionIds.distinct().sorted(),
            date = date.trim().ifEmpty { todayStr },
            title = title.trim(),
            playerStatuses = playerStatuses.toMap(),
            playerNotes = cleanedPlayerNotes,
            coachStatuses = coachStatuses.toMap(),
            coachNotes = cleanedCoachNotes,
            guestPlayerNames = guestPlayerNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            updatedAt = System.currentTimeMillis()
        )
        scope.launch {
            try {
                repository.insertAttendanceRecord(record)
                Toast.makeText(context, "出欠を保存しました", Toast.LENGTH_SHORT).show()
                onBack()
            } finally {
                isSaving = false
            }
        }
    }

    AttendanceEditContent(
        isNewOrCopy = recordId == 0L || isCopy,
        date = date,
        onPickDate = { showDatePicker = true },
        title = title,
        onTitleChange = { title = it },
        seasons = teamSeasons,
        selectedSeasonId = selectedSeasonId,
        onSeasonSelected = { selectedSeasonId = it },
        divisions = teamDivisions,
        selectedDivisionIds = selectedDivisionIds,
        onToggleDivision = { divId ->
            if (divId in selectedDivisionIds) {
                selectedDivisionIds.remove(divId)
            } else {
                selectedDivisionIds.add(divId)
            }
        },
        onClearDivisions = { selectedDivisionIds.clear() },
        players = eligiblePlayers,
        playerStatuses = playerStatuses,
        playerNotes = playerNotes,
        onTogglePlayerStatus = { playerId ->
            val current = playerStatuses[playerId] ?: AttendanceStatus.UNDECIDED
            playerStatuses[playerId] = AttendanceLogic.nextStatus(current)
        },
        onUpdatePlayerNote = { playerId, note ->
            val trimmed = note.trim()
            if (trimmed.isEmpty()) playerNotes.remove(playerId) else playerNotes[playerId] = trimmed
        },
        onSetAllPlayers = { status ->
            eligiblePlayers.forEach { playerStatuses[it.id] = status }
        },
        coaches = eligibleCoaches,
        coachStatuses = coachStatuses,
        coachNotes = coachNotes,
        onToggleCoachStatus = { coachId ->
            val current = coachStatuses[coachId] ?: AttendanceStatus.UNDECIDED
            coachStatuses[coachId] = AttendanceLogic.nextStatus(current)
        },
        onUpdateCoachNote = { coachId, note ->
            val trimmed = note.trim()
            if (trimmed.isEmpty()) coachNotes.remove(coachId) else coachNotes[coachId] = trimmed
        },
        onSetAllCoaches = { status ->
            eligibleCoaches.forEach { coachStatuses[it.id] = status }
        },
        guestPlayerNames = guestPlayerNames,
        onAddGuest = { guestName ->
            val trimmed = guestName.trim()
            if (trimmed.isNotEmpty() && !guestPlayerNames.contains(trimmed)) {
                guestPlayerNames.add(trimmed)
            }
        },
        onRemoveGuest = { guestName -> guestPlayerNames.remove(guestName) },
        onShare = {
            val shareText = AttendanceLogic.buildShareText(
                date = date.trim().ifEmpty { todayStr },
                title = title,
                players = eligiblePlayers,
                playerStatuses = playerStatuses,
                playerNotes = playerNotes,
                coaches = eligibleCoaches,
                coachStatuses = coachStatuses,
                coachNotes = coachNotes,
                guestPlayerNames = guestPlayerNames
            )
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_SUBJECT, "出欠状況 ${date.trim().ifEmpty { todayStr }}")
                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
            }
            runCatching {
                context.startActivity(android.content.Intent.createChooser(sendIntent, "出欠状況を共有"))
            }.onFailure {
                Toast.makeText(context, "共有アプリを開けませんでした", Toast.LENGTH_SHORT).show()
            }
        },
        onSave = ::saveAndExit,
        isSaving = isSaving,
        onBack = handleBack,
        modifier = modifier
    )

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("変更を破棄しますか？") },
            text = { Text("保存されていない変更は失われます。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    }
                ) {
                    Text("破棄する", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("キャンセル")
                }
            }
        )
    }
}

private enum class AttendanceMemberTab(val label: String) {
    PLAYERS("選手"),
    COACHES("指導者"),
    GUESTS("ゲスト")
}

private data class NoteEditTarget(
    val isCoach: Boolean,
    val id: Long,
    val displayName: String,
    val currentNote: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AttendanceEditContent(
    isNewOrCopy: Boolean,
    date: String,
    onPickDate: () -> Unit,
    title: String,
    onTitleChange: (String) -> Unit,
    seasons: List<TeamSeason>,
    selectedSeasonId: Long?,
    onSeasonSelected: (Long) -> Unit,
    divisions: List<TeamDivision>,
    selectedDivisionIds: List<Long>,
    onToggleDivision: (Long) -> Unit,
    onClearDivisions: () -> Unit,
    players: List<Player>,
    playerStatuses: Map<Long, AttendanceStatus>,
    playerNotes: Map<Long, String>,
    onTogglePlayerStatus: (Long) -> Unit,
    onUpdatePlayerNote: (Long, String) -> Unit,
    onSetAllPlayers: (AttendanceStatus) -> Unit,
    coaches: List<Coach>,
    coachStatuses: Map<Long, AttendanceStatus>,
    coachNotes: Map<Long, String>,
    onToggleCoachStatus: (Long) -> Unit,
    onUpdateCoachNote: (Long, String) -> Unit,
    onSetAllCoaches: (AttendanceStatus) -> Unit,
    guestPlayerNames: List<String>,
    onAddGuest: (String) -> Unit,
    onRemoveGuest: (String) -> Unit,
    onShare: () -> Unit = {},
    onSave: () -> Unit,
    isSaving: Boolean = false,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var noteEditTarget by remember { mutableStateOf<NoteEditTarget?>(null) }
    var guestInputText by rememberSaveable { mutableStateOf("") }
    var isBasicExpanded by remember(isNewOrCopy) { mutableStateOf(isNewOrCopy) }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = AttendanceMemberTab.entries.getOrElse(selectedTabIndex) { AttendanceMemberTab.PLAYERS }

    val playerSummary by remember(players, playerStatuses) {
        derivedStateOf {
            var present = 0
            var absent = 0
            var undecided = 0
            players.forEach { p ->
                when (playerStatuses[p.id] ?: AttendanceStatus.UNDECIDED) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.UNDECIDED -> undecided++
                }
            }
            AttendanceLogic.AttendanceSummary(present, absent, undecided)
        }
    }
    val coachSummary by remember(coaches, coachStatuses) {
        derivedStateOf {
            var present = 0
            var absent = 0
            var undecided = 0
            coaches.forEach { c ->
                when (coachStatuses[c.id] ?: AttendanceStatus.UNDECIDED) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.UNDECIDED -> undecided++
                }
            }
            AttendanceLogic.AttendanceSummary(present, absent, undecided)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isNewOrCopy) "出欠を作成" else "出欠を編集",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "出欠をテキスト共有"
                        )
                    }
                    TextButton(onClick = onSave, enabled = !isSaving) {
                        Text(
                            text = "保存",
                            fontWeight = FontWeight.SemiBold
                        )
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
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
            // ── 基本情報カード（新規時は展開、既存編集時は1行サマリーに折りたたみ） ──
            FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isBasicExpanded = !isBasicExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "基本情報",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isBasicExpanded) {
                                val divLabels = SeasonLogic.resolveDivisionNames(selectedDivisionIds, divisions, useShortName = true)
                                val summaryText = buildString {
                                    append(date)
                                    if (title.isNotBlank()) append(" ・ ${title.trim()}")
                                    if (divLabels.isNotEmpty()) append("（${divLabels.joinToString("/")}）")
                                }
                                Text(
                                    text = summaryText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = if (isBasicExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (isBasicExpanded) "基本情報を閉じる" else "基本情報を開く",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isBasicExpanded) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onPickDate,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.md,
                                        vertical = AppSpacing.sm
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    Text(
                                        text = "日付",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DateRange,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = date,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = title,
                                onValueChange = onTitleChange,
                                label = { Text("イベント名") },
                                placeholder = { Text("例: 市民大会 1回戦") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.5f)
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            TITLE_PRESETS.forEach { preset ->
                                SuggestionChip(
                                    onClick = { onTitleChange(preset) },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        if (seasons.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text(
                                    text = "対象年度",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                ) {
                                    seasons.forEach { season ->
                                        FilterChip(
                                            selected = selectedSeasonId == season.id,
                                            onClick = { onSeasonSelected(season.id) },
                                            label = {
                                                Text(
                                                    text = if (season.isCurrent) "${season.name}（今年度）" else season.name,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (divisions.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text(
                                    text = "対象部門（未選択＝チーム全体）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                DivisionMultiSelectRow(
                                    divisions = divisions,
                                    selectedDivisionIds = selectedDivisionIds,
                                    onToggle = onToggleDivision,
                                    showAllClearOption = true,
                                    allClearLabel = "チーム全体",
                                    onClearAll = onClearDivisions
                                )
                            }
                        }
                    }
                }
            }

            // ── 対象メンバー切替タブ（選手 / 指導者 / 体験・ゲスト） ──
            PrimaryTabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                AttendanceMemberTab.entries.forEach { tab ->
                    val countSuffix = when (tab) {
                        AttendanceMemberTab.PLAYERS -> " (${playerSummary.presentCount}/${players.size})"
                        AttendanceMemberTab.COACHES -> " (${coachSummary.presentCount}/${coaches.size})"
                        AttendanceMemberTab.GUESTS -> " (${guestPlayerNames.size})"
                    }
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTabIndex = tab.ordinal },
                        text = {
                            Text(
                                text = "${tab.label}$countSuffix",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTab == tab) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                AttendanceMemberTab.PLAYERS -> {
                    // ── 選手セクション ──
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        SectionLabel(
                            title = "選手（${players.size}名）",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                    OutlinedButton(
                                        onClick = { onSetAllPlayers(AttendanceStatus.PRESENT) },
                                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                        modifier = Modifier.heightIn(min = 34.dp)
                                    ) {
                                        Text("全員参加", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = { onSetAllPlayers(AttendanceStatus.UNDECIDED) },
                                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                        modifier = Modifier.heightIn(min = 34.dp)
                                    ) {
                                        Text("全員未定", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            NeutralTag(
                                text = "参加 ${playerSummary.presentCount}",
                                dotColor = MaterialTheme.colorScheme.primary
                            )
                            NeutralTag(
                                text = "欠席 ${playerSummary.absentCount}",
                                dotColor = MaterialTheme.colorScheme.error
                            )
                            NeutralTag(
                                text = "未定 ${playerSummary.undecidedCount}",
                                dotColor = MaterialTheme.colorScheme.outline
                            )
                        }
                        Text(
                            text = "行をタップして 参加 / 欠席 / 未定 を切り替え",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (players.isEmpty()) {
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "対象年度・部門に在籍する選手がいません",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(AppSpacing.lg)
                            )
                        }
                    } else {
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                players.forEachIndexed { index, player ->
                                    key(player.id) {
                                        val status = playerStatuses[player.id] ?: AttendanceStatus.UNDECIDED
                                        val note = playerNotes[player.id].orEmpty()
                                        val subLabel = listOfNotNull(
                                            player.uniformNumberTag.takeIf { it.isNotEmpty() },
                                            player.grade.takeIf { it.isNotEmpty() }
                                        ).joinToString(" ・ ")
                                        AttendanceMemberRow(
                                            name = player.name,
                                            subLabel = subLabel,
                                            status = status,
                                            note = note,
                                            onToggleStatus = { onTogglePlayerStatus(player.id) },
                                            onEditNote = {
                                                noteEditTarget = NoteEditTarget(
                                                    isCoach = false,
                                                    id = player.id,
                                                    displayName = player.name,
                                                    currentNote = note
                                                )
                                            }
                                        )
                                        if (index < players.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AttendanceMemberTab.COACHES -> {
                    // ── コーチセクション ──
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        SectionLabel(
                            title = "指導者・コーチ（${coaches.size}名）",
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                    OutlinedButton(
                                        onClick = { onSetAllCoaches(AttendanceStatus.PRESENT) },
                                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("全員参加", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { onSetAllCoaches(AttendanceStatus.UNDECIDED) },
                                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("全員未定", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            NeutralTag(
                                text = "参加 ${coachSummary.presentCount}",
                                dotColor = MaterialTheme.colorScheme.primary
                            )
                            NeutralTag(
                                text = "欠席 ${coachSummary.absentCount}",
                                dotColor = MaterialTheme.colorScheme.error
                            )
                            NeutralTag(
                                text = "未定 ${coachSummary.undecidedCount}",
                                dotColor = MaterialTheme.colorScheme.outline
                            )
                        }
                        Text(
                            text = "行をタップして 参加 / 欠席 / 未定 を切り替え",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (coaches.isEmpty()) {
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "対象年度に在籍する指導者・コーチがいません",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(AppSpacing.lg)
                            )
                        }
                    } else {
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                coaches.forEachIndexed { index, coach ->
                                    key(coach.id) {
                                        val status = coachStatuses[coach.id] ?: AttendanceStatus.UNDECIDED
                                        val note = coachNotes[coach.id].orEmpty()
                                        val subLabel = listOfNotNull(
                                            coach.role.takeIf { it.isNotBlank() },
                                            coach.label.takeIf { it.isNotBlank() }
                                        ).joinToString(" ・ ")
                                        AttendanceMemberRow(
                                            name = coach.name,
                                            subLabel = subLabel,
                                            status = status,
                                            note = note,
                                            onToggleStatus = { onToggleCoachStatus(coach.id) },
                                            onEditNote = {
                                                noteEditTarget = NoteEditTarget(
                                                    isCoach = true,
                                                    id = coach.id,
                                                    displayName = coach.name,
                                                    currentNote = note
                                                )
                                            }
                                        )
                                        if (index < coaches.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AttendanceMemberTab.GUESTS -> {
                    // ── 体験生・ゲストセクション ──
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        SectionLabel(title = "体験生・ゲスト（${guestPlayerNames.size}名）")
                        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = guestInputText,
                                        onValueChange = { guestInputText = it },
                                        label = { Text("体験生名を追加") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            if (guestInputText.isNotBlank()) {
                                                onAddGuest(guestInputText)
                                                guestInputText = ""
                                            }
                                        },
                                        enabled = guestInputText.isNotBlank()
                                    ) {
                                        Text("追加")
                                    }
                                }
                                if (guestPlayerNames.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                                    ) {
                                        guestPlayerNames.forEach { guest ->
                                            InputChip(
                                                selected = false,
                                                onClick = { onRemoveGuest(guest) },
                                                label = { Text(guest) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = "削除",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))
            }
        }
    }

    noteEditTarget?.let { target ->
        var text by remember(target) { mutableStateOf(target.currentNote) }
        AppFormBottomSheet(
            title = "${target.displayName} のメモ",
            onDismiss = { noteEditTarget = null },
            confirmText = "保存",
            onConfirm = {
                if (target.isCoach) {
                    onUpdateCoachNote(target.id, text)
                } else {
                    onUpdatePlayerNote(target.id, text)
                }
                noteEditTarget = null
            },
            dismissText = "キャンセル"
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("遅刻・早退など", style = MaterialTheme.typography.bodyMedium) },
                placeholder = { Text("例: 10:00〜 / 〜12:00早退", style = MaterialTheme.typography.bodyMedium) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                QUICK_NOTE_PRESETS.forEach { preset ->
                    SuggestionChip(
                        onClick = { text = preset },
                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            if (target.currentNote.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            if (target.isCoach) {
                                onUpdateCoachNote(target.id, "")
                            } else {
                                onUpdatePlayerNote(target.id, "")
                            }
                            noteEditTarget = null
                        }
                    ) {
                        Text("クリア", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceMemberRow(
    name: String,
    subLabel: String,
    status: AttendanceStatus,
    note: String,
    onToggleStatus: () -> Unit,
    onEditNote: () -> Unit
) {
    val dotColor = when (status) {
        AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.primary
        AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.error
        AttendanceStatus.UNDECIDED -> MaterialTheme.colorScheme.outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleStatus)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (status == AttendanceStatus.ABSENT) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subLabel.isNotEmpty()) {
                    Text(
                        text = subLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            if (note.isNotEmpty()) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onEditNote,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = "一言メモ",
                tint = if (note.isNotEmpty()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
        }

        NeutralTag(
            text = status.label,
            dotColor = dotColor,
            accent = status == AttendanceStatus.PRESENT
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AttendanceEditContentPreview() {
    BaseballScoreSheetTheme {
        AttendanceEditContent(
            isNewOrCopy = true,
            date = "2026-05-10",
            onPickDate = {},
            title = "午前練習",
            onTitleChange = {},
            seasons = listOf(TeamSeason(1L, 1L, "2026年度", 2026, isCurrent = true)),
            selectedSeasonId = 1L,
            onSeasonSelected = {},
            divisions = listOf(TeamDivision(1L, 1L, "Aチーム", "A"), TeamDivision(2L, 1L, "Bチーム", "B")),
            selectedDivisionIds = emptyList(),
            onToggleDivision = {},
            onClearDivisions = {},
            players = listOf(
                Player(1L, 1L, "山田 太郎", "やまだ", 1, "右投右打", "ピッチャー", "6年"),
                Player(2L, 1L, "佐藤 次郎", "さとう", 2, "右投左打", "キャッチャー", "5年")
            ),
            playerStatuses = mapOf(1L to AttendanceStatus.PRESENT, 2L to AttendanceStatus.ABSENT),
            playerNotes = mapOf(1L to "10:00〜"),
            onTogglePlayerStatus = {},
            onUpdatePlayerNote = { _, _ -> },
            onSetAllPlayers = {},
            coaches = listOf(Coach(1L, 1L, "鈴木監督", "監督", "6年父")),
            coachStatuses = mapOf(1L to AttendanceStatus.PRESENT),
            coachNotes = emptyMap(),
            onToggleCoachStatus = {},
            onUpdateCoachNote = { _, _ -> },
            onSetAllCoaches = {},
            guestPlayerNames = listOf("体験 花子"),
            onAddGuest = {},
            onRemoveGuest = {},
            onSave = {},
            onBack = {}
        )
    }
}
