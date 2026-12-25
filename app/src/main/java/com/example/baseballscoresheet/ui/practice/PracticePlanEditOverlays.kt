package com.example.baseballscoresheet.ui.practice

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.baseballscoresheet.data.*
import com.example.baseballscoresheet.ui.attendance.AttendancePickerDialog
import kotlinx.coroutines.launch
import java.util.UUID

@Stable
internal class PracticeEditDialogState {
    var showAddMenuSheet by mutableStateOf(false)
    var showGeneralDialog by mutableStateOf(false)
    var editingGeneralItem by mutableStateOf<PracticeItem?>(null)

    var showRotationDialog by mutableStateOf(false)
    var editingRotationItem by mutableStateOf<PracticeItem?>(null)

    var showTwoTeamDialog by mutableStateOf(false)
    var editingTwoTeamItem by mutableStateOf<PracticeItem?>(null)

    var showCustomCoachDialog by mutableStateOf(false)
    var showGuestPlayerDialog by mutableStateOf(false)

    var showShareDialog by mutableStateOf(false)
    var showSelectDrillDialog by mutableStateOf(false)
    var showDiscardDialog by mutableStateOf(false)
    var showPresetManagerDialog by mutableStateOf(false)
    var selectedPresetFilter by mutableStateOf("すべて")
    var showAttendanceImportDialog by mutableStateOf(false)

    // 途中参加・早退 出欠ダイアログステート
    var showAttendanceDialog by mutableStateOf(false)
    var editingAttendanceName by mutableStateOf("")
    var editingAttendanceIsCoach by mutableStateOf(true)
    var editingAttendancePlayerId by mutableLongStateOf(0L)
    var editingAttendanceInitialNote by mutableStateOf("")

    fun openEditItem(item: PracticeItem) {
        when (item.type) {
            PracticeItemType.ROTATION -> {
                editingRotationItem = item
                showRotationDialog = true
            }
            PracticeItemType.TWO_TEAM -> {
                editingTwoTeamItem = item
                showTwoTeamDialog = true
            }
            PracticeItemType.GENERAL -> {
                editingGeneralItem = item
                showGeneralDialog = true
            }
        }
    }

    fun openCoachAttendance(coachName: String, initialNote: String?) {
        editingAttendanceName = coachName
        editingAttendanceIsCoach = true
        editingAttendancePlayerId = 0L
        editingAttendanceInitialNote = initialNote ?: ""
        showAttendanceDialog = true
    }

    fun openPlayerAttendance(player: Player, initialNote: String?) {
        editingAttendanceName = player.practiceDisplayName()
        editingAttendanceIsCoach = false
        editingAttendancePlayerId = player.id
        editingAttendanceInitialNote = initialNote ?: ""
        showAttendanceDialog = true
    }
}

@Composable
internal fun PracticePlanEditOverlays(
    dialogState: PracticeEditDialogState,
    repository: DataRepository,
    date: String,
    teamName: String,
    teamDivisions: List<TeamDivision>,
    teamCoaches: List<Coach>,
    teamPlayers: List<Player>,
    allPlayers: List<Player>,
    teamAttendanceRecords: List<AttendanceRecord>,
    drillNotes: List<DrillNote>,
    practicePresets: List<PracticePreset>,
    rotationStationTemplates: List<RotationStationTemplate>,
    items: MutableList<PracticeItem>,
    participatingCoaches: MutableList<String>,
    participatingPlayerIds: MutableList<Long>,
    coachAttendances: MutableMap<String, String>,
    playerAttendances: MutableMap<Long, String>,
    guestPlayerNames: MutableList<String>,
    onBuildPlan: () -> PracticePlan,
    onInsertItemForCurrentTab: (PracticeItem) -> Unit,
    onAddPreset: (PracticePreset) -> Unit,
    onSavePlan: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (dialogState.showAddMenuSheet) {
        PracticeAddMenuBottomSheet(
            practicePresets = practicePresets,
            selectedPresetFilter = dialogState.selectedPresetFilter,
            onSelectPresetFilter = { dialogState.selectedPresetFilter = it },
            onDismiss = { dialogState.showAddMenuSheet = false },
            onSelectDrillClick = {
                dialogState.showAddMenuSheet = false
                dialogState.showSelectDrillDialog = true
            },
            onAddGeneralClick = {
                dialogState.showAddMenuSheet = false
                dialogState.editingGeneralItem = null
                dialogState.showGeneralDialog = true
            },
            onAddRotationClick = {
                dialogState.showAddMenuSheet = false
                dialogState.editingRotationItem = null
                dialogState.showRotationDialog = true
            },
            onAddTwoTeamClick = {
                dialogState.showAddMenuSheet = false
                dialogState.editingTwoTeamItem = null
                dialogState.showTwoTeamDialog = true
            },
            onManagePresetsClick = {
                dialogState.showAddMenuSheet = false
                dialogState.showPresetManagerDialog = true
            },
            onPresetClick = onAddPreset
        )
    }

    if (dialogState.showDiscardDialog) {
        PracticeDiscardConfirmDialog(
            onDismiss = { dialogState.showDiscardDialog = false },
            onSaveAndBack = {
                dialogState.showDiscardDialog = false
                onSavePlan()
            },
            onDiscardAndBack = {
                dialogState.showDiscardDialog = false
                onBack()
            }
        )
    }

    if (dialogState.showShareDialog) {
        PracticeShareDialog(
            plan = onBuildPlan(),
            teamName = teamName,
            allPlayers = allPlayers,
            onDismiss = { dialogState.showShareDialog = false }
        )
    }

    if (dialogState.showGeneralDialog) {
        PracticeGeneralItemDialog(
            editingItem = dialogState.editingGeneralItem,
            defaultCoach = participatingCoaches.firstOrNull() ?: "",
            participatingCoaches = participatingCoaches,
            onDismiss = { dialogState.showGeneralDialog = false },
            onConfirm = { itemTitle, category, durationMinutes, coachName, itemLocation, itemNotes ->
                val editing = dialogState.editingGeneralItem
                if (editing != null) {
                    val index = items.indexOfFirst { it.id == editing.id }
                    if (index != -1) {
                        items[index] = editing.copy(
                            title = itemTitle,
                            category = category,
                            durationMinutes = durationMinutes,
                            coachName = coachName,
                            location = itemLocation,
                            notes = itemNotes
                        )
                    }
                } else {
                    onInsertItemForCurrentTab(
                        PracticeItem(
                            id = UUID.randomUUID().toString(),
                            type = PracticeItemType.GENERAL,
                            title = itemTitle,
                            category = category,
                            durationMinutes = durationMinutes,
                            coachName = coachName,
                            location = itemLocation,
                            notes = itemNotes
                        )
                    )
                }
                dialogState.showGeneralDialog = false
            }
        )
    }

    if (dialogState.showRotationDialog) {
        val editing = dialogState.editingRotationItem
        val otherGroupSources = items.filter {
            (it.type == PracticeItemType.ROTATION || it.type == PracticeItemType.TWO_TEAM) &&
                it.id != editing?.id &&
                it.groups.any { g -> g.playerIds.isNotEmpty() || g.customPlayerNames.isNotEmpty() }
        }
        RotationEditDialog(
            initialItem = editing,
            availableCoaches = participatingCoaches,
            availablePlayers = teamPlayers.filter { participatingPlayerIds.contains(it.id) },
            allTeamPlayers = teamPlayers,
            guestPlayerNames = guestPlayerNames.toList(),
            otherGroupSources = otherGroupSources,
            stationTemplates = rotationStationTemplates,
            onSaveStationTemplate = { tpl ->
                scope.launch { repository.insertRotationStationTemplate(tpl) }
            },
            onDeleteStationTemplate = { tplId ->
                scope.launch { repository.deleteRotationStationTemplate(tplId) }
            },
            onResetStationTemplates = {
                scope.launch {
                    repository.resetRotationStationTemplatesToDefault()
                    Toast.makeText(context, "練習テンプレを初期状態に戻しました", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { dialogState.showRotationDialog = false },
            onConfirm = { newItem ->
                if (editing != null) {
                    val index = items.indexOfFirst { it.id == editing.id }
                    if (index != -1) {
                        items[index] = newItem
                    }
                } else {
                    onInsertItemForCurrentTab(newItem)
                }
                dialogState.showRotationDialog = false
            }
        )
    }

    if (dialogState.showTwoTeamDialog) {
        val editing = dialogState.editingTwoTeamItem
        TwoTeamEditDialog(
            initialItem = editing,
            availableCoaches = participatingCoaches,
            availablePlayers = teamPlayers.filter { participatingPlayerIds.contains(it.id) },
            allTeamPlayers = teamPlayers,
            guestPlayerNames = guestPlayerNames.toList(),
            onDismiss = { dialogState.showTwoTeamDialog = false },
            onConfirm = { newItem ->
                if (editing != null) {
                    val index = items.indexOfFirst { it.id == editing.id }
                    if (index != -1) {
                        items[index] = newItem
                    }
                } else {
                    onInsertItemForCurrentTab(newItem)
                }
                dialogState.showTwoTeamDialog = false
            }
        )
    }

    if (dialogState.showPresetManagerDialog) {
        PresetManagerDialog(
            presets = practicePresets,
            onSavePreset = { preset ->
                scope.launch { repository.insertPracticePreset(preset) }
            },
            onDeletePreset = { presetId ->
                scope.launch { repository.deletePracticePreset(presetId) }
            },
            onResetDefault = {
                scope.launch {
                    repository.resetPracticePresetsToDefault()
                    Toast.makeText(context, "定番メニューを初期状態に戻しました", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { dialogState.showPresetManagerDialog = false }
        )
    }

    if (dialogState.showAttendanceImportDialog) {
        AttendancePickerDialog(
            title = "出欠から取り込む",
            records = teamAttendanceRecords,
            targetDate = date,
            divisions = teamDivisions,
            onSelect = { selectedRecord ->
                val resolvedSeasonId = selectedRecord.seasonId
                    ?: SeasonLogic.resolveCurrentSeason(repository.teamSeasons.value, selectedRecord.teamId)?.id
                val eligiblePlayers = AttendanceLogic.resolveEligiblePlayers(
                    players = teamPlayers,
                    seasonPlayers = repository.seasonPlayers.value,
                    teamId = selectedRecord.teamId,
                    seasonId = resolvedSeasonId,
                    divisionIds = selectedRecord.divisionIds
                )
                val eligibleCoaches = AttendanceLogic.resolveEligibleCoaches(
                    coaches = teamCoaches,
                    seasonCoaches = repository.seasonCoaches.value,
                    teamId = selectedRecord.teamId,
                    seasonId = resolvedSeasonId
                )
                val imported = AttendanceLogic.toPracticeImportResult(
                    record = selectedRecord,
                    teamCoaches = teamCoaches,
                    teamPlayers = teamPlayers,
                    eligiblePlayerIds = eligiblePlayers.map { it.id }.toSet(),
                    eligibleCoachIds = eligibleCoaches.map { it.id }.toSet()
                )
                participatingPlayerIds.clear()
                participatingPlayerIds.addAll(imported.participatingPlayerIds)
                playerAttendances.clear()
                playerAttendances.putAll(imported.playerAttendances)
                participatingCoaches.clear()
                participatingCoaches.addAll(imported.participatingCoachNames)
                coachAttendances.clear()
                coachAttendances.putAll(imported.coachAttendances)
                guestPlayerNames.clear()
                guestPlayerNames.addAll(imported.guestPlayerNames)
                dialogState.showAttendanceImportDialog = false
                Toast.makeText(
                    context,
                    "出欠を反映しました（選手 ${imported.participatingPlayerIds.size}名・指導者 ${imported.participatingCoachNames.size}名）",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { dialogState.showAttendanceImportDialog = false }
        )
    }

    if (dialogState.showCustomCoachDialog) {
        PracticeCustomCoachDialog(
            onDismiss = { dialogState.showCustomCoachDialog = false },
            onConfirm = { coachName ->
                participatingCoaches.add(coachName)
                dialogState.showCustomCoachDialog = false
            }
        )
    }

    if (dialogState.showGuestPlayerDialog) {
        PracticeGuestPlayerDialog(
            onDismiss = { dialogState.showGuestPlayerDialog = false },
            onConfirm = { entries ->
                entries.forEach { name ->
                    if (!guestPlayerNames.contains(name)) {
                        guestPlayerNames.add(name)
                    }
                }
                dialogState.showGuestPlayerDialog = false
            }
        )
    }

    if (dialogState.showAttendanceDialog) {
        AttendanceEditDialog(
            targetName = dialogState.editingAttendanceName,
            isCoach = dialogState.editingAttendanceIsCoach,
            initialNote = dialogState.editingAttendanceInitialNote,
            onDismiss = { dialogState.showAttendanceDialog = false },
            onConfirm = { newNote ->
                if (dialogState.editingAttendanceIsCoach) {
                    if (newNote.isBlank()) {
                        coachAttendances.remove(dialogState.editingAttendanceName)
                    } else {
                        coachAttendances[dialogState.editingAttendanceName] = newNote
                    }
                } else {
                    if (newNote.isBlank()) {
                        playerAttendances.remove(dialogState.editingAttendancePlayerId)
                    } else {
                        playerAttendances[dialogState.editingAttendancePlayerId] = newNote
                    }
                }
                dialogState.showAttendanceDialog = false
            },
            onRemoveFromParticipation = {
                if (dialogState.editingAttendanceIsCoach) {
                    participatingCoaches.remove(dialogState.editingAttendanceName)
                    coachAttendances.remove(dialogState.editingAttendanceName)
                } else {
                    participatingPlayerIds.remove(dialogState.editingAttendancePlayerId)
                    playerAttendances.remove(dialogState.editingAttendancePlayerId)
                }
                dialogState.showAttendanceDialog = false
            }
        )
    }

    if (dialogState.showSelectDrillDialog) {
        SelectDrillNoteDialog(
            drillNotes = drillNotes,
            onDismiss = { dialogState.showSelectDrillDialog = false },
            onSelect = { selectedDrill ->
                val newItem = PracticeItem(
                    id = UUID.randomUUID().toString(),
                    type = PracticeItemType.GENERAL,
                    title = selectedDrill.title,
                    category = com.example.baseballscoresheet.data.PracticeCategories.normalizeDrillCategoryToPractice(selectedDrill.category),
                    durationMinutes = if (selectedDrill.estimatedMinutes > 0) selectedDrill.estimatedMinutes else 15,
                    coachName = participatingCoaches.firstOrNull() ?: "",
                    notes = com.example.baseballscoresheet.data.PracticeCategories.formatDrillNotesForPractice(
                        selectedDrill.keyPoints,
                        selectedDrill.description
                    )
                )
                onInsertItemForCurrentTab(newItem)
                dialogState.showSelectDrillDialog = false
            }
        )
    }
}
