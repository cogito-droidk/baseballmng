package com.example.baseballscoresheet.ui.message

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AttendanceRecord
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.DispatchLogic
import com.example.baseballscoresheet.data.DispatchPlan
import com.example.baseballscoresheet.data.MessageAudience
import com.example.baseballscoresheet.data.PracticeMatchMessageBuilder
import com.example.baseballscoresheet.data.PracticeMatchMessageInput
import com.example.baseballscoresheet.data.PracticeMatchTemplateType
import com.example.baseballscoresheet.data.PracticePlan
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.CalendarDatePickerDialog
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.ResponsiveContentContainer
import com.example.baseballscoresheet.ui.components.ResponsiveMaxWidth
import com.example.baseballscoresheet.ui.icons.outlined.ContentCopy
import com.example.baseballscoresheet.ui.icons.outlined.EditNote
import com.example.baseballscoresheet.ui.icons.outlined.Tune
import com.example.baseballscoresheet.ui.share.ShareFileHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeMatchMessageScreen(
    repository: DataRepository,
    initialOpponentName: String = "",
    initialDate: String = "",
    initialDispatchPlanId: Long? = null,
    initialAttendanceRecordId: Long? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val teams by repository.teams.collectAsState()
    val players by repository.players.collectAsState()
    val coaches by repository.coaches.collectAsState()
    val seasonPlayers by repository.seasonPlayers.collectAsState()
    val seasonCoaches by repository.seasonCoaches.collectAsState()
    val appSettings by repository.appSettings.collectAsState()
    val dispatchPlans by repository.dispatchPlans.collectAsState()
    val attendanceRecords by repository.attendanceRecords.collectAsState()
    val practicePlans by repository.practicePlans.collectAsState()

    val contactSettings = appSettings.practiceMatchContactSettings
    val myTeam = remember(teams) { teams.find { it.isMyTeam } ?: teams.firstOrNull() }
    val myTeamName = myTeam?.name?.ifBlank { "自チーム" } ?: "自チーム"
    val myTeamId = myTeam?.id
    val opponentCandidates = remember(teams) {
        teams.filter { it.isSelectableOpponent }.sortedBy { it.name }
    }
    val playersById = remember(players) { players.associateBy { it.id } }
    val coachesById = remember(coaches) { coaches.associateBy { it.id } }

    val sortedDispatchPlans = remember(dispatchPlans, myTeamId) {
        dispatchPlans
            .filter { myTeamId == null || it.teamId == myTeamId }
            .sortedWith(compareByDescending<DispatchPlan> { it.date }.thenByDescending { it.updatedAt })
    }
    val sortedAttendanceRecords = remember(attendanceRecords, myTeamId) {
        attendanceRecords
            .filter { myTeamId == null || it.teamId == myTeamId }
            .sortedWith(compareByDescending<AttendanceRecord> { it.date }.thenByDescending { it.updatedAt })
    }
    val sortedPracticePlans = remember(practicePlans, myTeamId) {
        practicePlans
            .filter { myTeamId == null || it.teamId == myTeamId }
            .sortedWith(compareByDescending<PracticePlan> { it.date }.thenByDescending { it.createdAt })
    }

    var selectedAudienceName by rememberSaveable { mutableStateOf(MessageAudience.OPPONENT.name) }
    val selectedAudience = remember(selectedAudienceName) {
        MessageAudience.entries.firstOrNull { it.name == selectedAudienceName } ?: MessageAudience.OPPONENT
    }

    val templatesForAudience = remember(contactSettings, selectedAudience) {
        PracticeMatchMessageBuilder.resolveTemplates(contactSettings, selectedAudience)
    }
    var selectedTemplateId by rememberSaveable {
        mutableStateOf(PracticeMatchTemplateType.OPPONENT_REQUEST.id)
    }
    LaunchedEffect(templatesForAudience) {
        if (templatesForAudience.none { it.id == selectedTemplateId }) {
            selectedTemplateId = templatesForAudience.firstOrNull()?.id
                ?: PracticeMatchTemplateType.OPPONENT_REQUEST.id
        }
    }
    val activeTemplate = remember(templatesForAudience, selectedTemplateId) {
        templatesForAudience.firstOrNull { it.id == selectedTemplateId }
            ?: templatesForAudience.firstOrNull()
            ?: PracticeMatchMessageBuilder.builtInTemplates().first()
    }

    var opponentName by rememberSaveable { mutableStateOf(initialOpponentName) }
    var date by rememberSaveable {
        mutableStateOf(initialDate.ifBlank { DispatchLogic.todayDateString() })
    }
    var candidateDatesText by rememberSaveable { mutableStateOf("") }
    var startTime by rememberSaveable { mutableStateOf("10:00") }
    var arrivalTime by rememberSaveable { mutableStateOf("09:00") }
    var meetingTime by rememberSaveable { mutableStateOf("08:15") }
    var meetingPlace by rememberSaveable { mutableStateOf("") }
    var venueName by rememberSaveable { mutableStateOf("") }
    var venueMemo by rememberSaveable { mutableStateOf("") }
    var gameCount by rememberSaveable { mutableStateOf("2試合") }
    var ballRule by rememberSaveable { mutableStateOf("") }
    var umpireRule by rememberSaveable { mutableStateOf("") }
    var uniformNote by rememberSaveable { mutableStateOf("") }
    var belongingsNote by rememberSaveable { mutableStateOf("") }
    var attendanceSummary by rememberSaveable { mutableStateOf("") }
    var dispatchSummary by rememberSaveable { mutableStateOf("") }
    var extraNote by rememberSaveable { mutableStateOf("") }

    var showDetailsExpanded by rememberSaveable { mutableStateOf(false) }
    var isPreviewManuallyEdited by rememberSaveable { mutableStateOf(false) }
    var previewText by rememberSaveable { mutableStateOf("") }

    var showDatePicker by remember { mutableStateOf(false) }
    var showImportSheet by remember { mutableStateOf(false) }
    var showDefaultsSheet by remember { mutableStateOf(false) }
    var showTemplateManagerSheet by remember { mutableStateOf(false) }

    var initialLinkedApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialDispatchPlanId, initialAttendanceRecordId, dispatchPlans, attendanceRecords) {
        if (initialLinkedApplied) return@LaunchedEffect
        var applied = false
        initialDispatchPlanId?.let { planId ->
            val plan = dispatchPlans.firstOrNull { it.id == planId }
            if (plan != null) {
                val next = PracticeMatchMessageBuilder.applyDispatchPlan(
                    current = PracticeMatchMessageInput(
                        date = date,
                        meetingTime = meetingTime,
                        meetingPlace = meetingPlace,
                        venueName = venueName,
                        venueMemo = venueMemo,
                        dispatchSummary = dispatchSummary
                    ),
                    plan = plan,
                    playersById = playersById,
                    coachesById = coachesById,
                    settings = contactSettings
                )
                date = next.date
                meetingTime = next.meetingTime
                meetingPlace = next.meetingPlace
                venueName = next.venueName
                venueMemo = next.venueMemo
                dispatchSummary = next.dispatchSummary
                selectedAudienceName = MessageAudience.PARENTS.name
                applied = true
            }
        }
        initialAttendanceRecordId?.let { recordId ->
            val record = attendanceRecords.firstOrNull { it.id == recordId }
            if (record != null) {
                val next = PracticeMatchMessageBuilder.applyAttendanceRecord(
                    current = PracticeMatchMessageInput(date = date, attendanceSummary = attendanceSummary),
                    record = record,
                    players = players,
                    seasonPlayers = seasonPlayers,
                    coaches = coaches,
                    seasonCoaches = seasonCoaches
                )
                date = next.date
                attendanceSummary = next.attendanceSummary
                applied = true
            }
        }
        if (applied || (initialDispatchPlanId == null && initialAttendanceRecordId == null)) {
            initialLinkedApplied = true
        }
    }

    val currentInput = remember(
        myTeamName, opponentName, date, candidateDatesText, startTime, arrivalTime,
        meetingTime, meetingPlace, venueName, venueMemo, gameCount, ballRule, umpireRule,
        uniformNote, belongingsNote, attendanceSummary, dispatchSummary, extraNote
    ) {
        PracticeMatchMessageInput(
            myTeamName = myTeamName,
            opponentTeamName = opponentName,
            date = date,
            candidateDatesText = candidateDatesText,
            startTime = startTime,
            arrivalTime = arrivalTime,
            meetingTime = meetingTime,
            meetingPlace = meetingPlace,
            venueName = venueName,
            venueMemo = venueMemo,
            gameCount = gameCount,
            ballRule = ballRule,
            umpireRule = umpireRule,
            uniformNote = uniformNote,
            belongingsNote = belongingsNote,
            attendanceSummary = attendanceSummary,
            dispatchSummary = dispatchSummary,
            extraNote = extraNote
        )
    }

    val generatedPreview = remember(activeTemplate, currentInput, contactSettings) {
        PracticeMatchMessageBuilder.render(
            template = activeTemplate,
            input = currentInput,
            settings = contactSettings
        )
    }

    LaunchedEffect(generatedPreview, isPreviewManuallyEdited) {
        if (!isPreviewManuallyEdited) {
            previewText = generatedPreview
        }
    }

    val locationOptions = remember(appSettings.savedLocations, contactSettings.venueNotes) {
        (appSettings.savedLocations + contactSettings.venueNotes.keys)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "練習試合メッセージ作成",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                    IconButton(onClick = { showDefaultsSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "定番ルール・挨拶設定"
                        )
                    }
                    IconButton(onClick = { showTemplateManagerSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = "テンプレート管理"
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = {
                                ShareFileHelper.copyTextToClipboard(
                                    context = context,
                                    label = activeTemplate.name,
                                    text = previewText,
                                    toastMessage = "メッセージをコピーしました"
                                )
                            },
                            enabled = previewText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text("コピー", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                val ok = ShareFileHelper.sharePlainText(
                                    context = context,
                                    text = previewText,
                                    chooserTitle = "メッセージを共有",
                                    subject = activeTemplate.name
                                )
                                if (!ok) {
                                    Toast.makeText(context, "共有アプリを開けませんでした", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = previewText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Text("LINE等で共有", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = ResponsiveMaxWidth.List,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                PrimaryTabRow(
                    selectedTabIndex = if (selectedAudience == MessageAudience.OPPONENT) 0 else 1
                ) {
                    MessageAudience.entries.forEach { aud ->
                        Tab(
                            selected = selectedAudience == aud,
                            onClick = {
                                selectedAudienceName = aud.name
                                isPreviewManuallyEdited = false
                            },
                            text = { Text(aud.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    templatesForAudience.forEach { template ->
                        val isSelected = template.id == activeTemplate.id
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedTemplateId = template.id
                                isPreviewManuallyEdited = false
                            },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(text = template.name, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                FlatSectionCard(
                    onClick = { showImportSheet = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "登録済みデータから自動差し込み",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "配車 ${sortedDispatchPlans.size}件 ・ 出欠 ${sortedAttendanceRecords.size}件 ・ 練習 ${sortedPracticePlans.size}件",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        NeutralTag(text = "選択", accent = true)
                    }
                }

                PracticeMatchBasicInfoSection(
                    selectedAudience = selectedAudience,
                    opponentName = opponentName,
                    onOpponentNameChange = { opponentName = it },
                    opponentCandidates = opponentCandidates,
                    date = date,
                    onDateChange = { date = it },
                    onOpenDatePicker = { showDatePicker = true },
                    startTime = startTime,
                    onStartTimeChange = { startTime = it },
                    arrivalTime = arrivalTime,
                    onArrivalTimeChange = { arrivalTime = it },
                    gameCount = gameCount,
                    onGameCountChange = { gameCount = it },
                    meetingTime = meetingTime,
                    onMeetingTimeChange = { meetingTime = it },
                    meetingPlace = meetingPlace,
                    onMeetingPlaceChange = { meetingPlace = it },
                    venueName = venueName,
                    onVenueNameChange = { next ->
                        venueName = next
                        val savedMemo = contactSettings.venueNotes[next.trim()]
                        if (!savedMemo.isNullOrBlank()) {
                            venueMemo = savedMemo
                        }
                    },
                    venueMemo = venueMemo,
                    onVenueMemoChange = { venueMemo = it },
                    locationOptions = locationOptions,
                    onSelectSavedLocation = { loc ->
                        venueName = loc
                        contactSettings.venueNotes[loc]?.let { memo ->
                            if (memo.isNotBlank()) venueMemo = memo
                        }
                    },
                    onSaveVenueMemo = {
                        val key = venueName.trim()
                        val updatedNotes = contactSettings.venueNotes + (key to venueMemo.trim())
                        val updatedLocations = (appSettings.savedLocations + key).distinct()
                        scope.launch {
                            repository.updateSavedLocations(updatedLocations)
                            repository.updatePracticeMatchContactSettings(
                                contactSettings.copy(venueNotes = updatedNotes)
                            )
                            Toast.makeText(
                                context,
                                "「$key」の駐車場メモを保存しました",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )

                PracticeMatchDetailsAccordionSection(
                    selectedAudience = selectedAudience,
                    expanded = showDetailsExpanded,
                    onToggleExpanded = { showDetailsExpanded = !showDetailsExpanded },
                    contactSettings = contactSettings,
                    candidateDatesText = candidateDatesText,
                    onCandidateDatesChange = { candidateDatesText = it },
                    ballRule = ballRule,
                    onBallRuleChange = { ballRule = it },
                    umpireRule = umpireRule,
                    onUmpireRuleChange = { umpireRule = it },
                    uniformNote = uniformNote,
                    onUniformNoteChange = { uniformNote = it },
                    belongingsNote = belongingsNote,
                    onBelongingsNoteChange = { belongingsNote = it },
                    dispatchSummary = dispatchSummary,
                    onDispatchSummaryChange = { dispatchSummary = it },
                    attendanceSummary = attendanceSummary,
                    onAttendanceSummaryChange = { attendanceSummary = it },
                    extraNote = extraNote,
                    onExtraNoteChange = { extraNote = it }
                )

                PracticeMatchPreviewSection(
                    previewText = previewText,
                    isManuallyEdited = isPreviewManuallyEdited,
                    onPreviewTextChange = {
                        previewText = it
                        isPreviewManuallyEdited = true
                    },
                    onRegenerate = {
                        isPreviewManuallyEdited = false
                        previewText = generatedPreview
                    }
                )

                Spacer(modifier = Modifier.height(AppSpacing.md))
            }
        }
    }

    if (showDatePicker) {
        CalendarDatePickerDialog(
            initialDate = date,
            onDateSelected = { selected -> date = selected },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showImportSheet) {
        ScheduleImportSheet(
            dispatchPlans = sortedDispatchPlans,
            attendanceRecords = sortedAttendanceRecords,
            practicePlans = sortedPracticePlans,
            onSelectDispatchPlan = { plan ->
                val next = PracticeMatchMessageBuilder.applyDispatchPlan(
                    current = currentInput,
                    plan = plan,
                    playersById = playersById,
                    coachesById = coachesById,
                    settings = contactSettings
                )
                date = next.date
                meetingTime = next.meetingTime
                meetingPlace = next.meetingPlace
                venueName = next.venueName
                venueMemo = next.venueMemo
                dispatchSummary = next.dispatchSummary
                isPreviewManuallyEdited = false
                Toast.makeText(context, "配車計画を差し込みました", Toast.LENGTH_SHORT).show()
            },
            onSelectAttendanceRecord = { record ->
                val next = PracticeMatchMessageBuilder.applyAttendanceRecord(
                    current = currentInput,
                    record = record,
                    players = players,
                    seasonPlayers = seasonPlayers,
                    coaches = coaches,
                    seasonCoaches = seasonCoaches
                )
                date = next.date
                attendanceSummary = next.attendanceSummary
                isPreviewManuallyEdited = false
                Toast.makeText(context, "出欠情報を差し込みました", Toast.LENGTH_SHORT).show()
            },
            onSelectPracticePlan = { plan ->
                val next = PracticeMatchMessageBuilder.applyPracticePlan(
                    current = currentInput,
                    plan = plan,
                    settings = contactSettings
                )
                date = next.date
                startTime = next.startTime
                venueName = next.venueName
                venueMemo = next.venueMemo
                isPreviewManuallyEdited = false
                Toast.makeText(context, "練習計画を差し込みました", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showImportSheet = false }
        )
    }

    if (showDefaultsSheet) {
        ContactDefaultsSheet(
            currentSettings = contactSettings,
            onSave = { updated ->
                scope.launch {
                    repository.updatePracticeMatchContactSettings(updated)
                    Toast.makeText(context, "定番ルールを保存しました", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showDefaultsSheet = false }
        )
    }

    if (showTemplateManagerSheet) {
        TemplateManagerSheet(
            settings = contactSettings,
            onSaveSettings = { updated ->
                scope.launch {
                    repository.updatePracticeMatchContactSettings(updated)
                    Toast.makeText(context, "テンプレートを保存しました", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showTemplateManagerSheet = false }
        )
    }
}
