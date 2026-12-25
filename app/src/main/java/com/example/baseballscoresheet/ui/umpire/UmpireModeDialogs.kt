package com.example.baseballscoresheet.ui.umpire

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import com.example.baseballscoresheet.ui.icons.outlined.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.AppSettings
import com.example.baseballscoresheet.data.AttendanceLogic
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.GamePreset
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.UmpireGameHistory
import com.example.baseballscoresheet.data.UmpireSavedState
import com.example.baseballscoresheet.data.UmpireVoiceStyle
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import kotlinx.coroutines.launch

internal class UmpireDialogStates {
    var showTeamNameDialog by mutableStateOf(false)
    var editingHomeTeamName by mutableStateOf("")
    var editingVisitorTeamName by mutableStateOf("")
    var showSavePresetDialog by mutableStateOf(false)
    var newPresetName by mutableStateOf("")

    var showHistoryDialog by mutableStateOf(false)
    var showShareDialog by mutableStateOf(false)
    var showQuickMemoSheet by mutableStateOf(false)
    var showSaveHistoryDialog by mutableStateOf(false)
    var showResetConfirmDialog by mutableStateOf(false)
    var resetAfterSaveHistory by mutableStateOf(false)
    var historyTitleInput by mutableStateOf("")
    var historyMemoInput by mutableStateOf("")
    var editingHistoryId by mutableStateOf<Long?>(null)
    var selectedHistoryItem by mutableStateOf<UmpireGameHistory?>(null)
    var historyToDelete by mutableStateOf<UmpireGameHistory?>(null)

    var showRestoreDialog by mutableStateOf(false)
    var loadedState by mutableStateOf<UmpireSavedState?>(null)
    var hasCheckedRestore by mutableStateOf(false)

    var showSettingsDialog by mutableStateOf(false)
    var showEditPitcherDialog by mutableStateOf(false)
    var isVisitorEditing by mutableStateOf(false)
    var editingPitcherIndex by mutableIntStateOf(0)
    var editingUniformNumber by mutableStateOf("")
    var showHelpDialog by mutableStateOf(false)
}

@Composable
internal fun UmpireModeDialogsHost(
    dialogStates: UmpireDialogStates,
    repository: DataRepository,
    viewModel: UmpireViewModel,
    presets: List<GamePreset>,
    selectedPresetId: Long?,
    onSelectedPresetIdChange: (Long?) -> Unit,
    onApplyPreset: (GamePreset) -> Unit,
    teams: List<Team>,
    myTeam: Team?,
    umpireHistories: List<UmpireGameHistory>,
    appSettings: AppSettings,
    availableJaVoices: List<JapaneseVoiceOption>,
    onTestVoice: () -> Unit,
    onVibrateUndo: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 復元確認ダイアログ
    if (dialogStates.showRestoreDialog) {
        UmpireRestoreDialog(
            onRestore = {
                dialogStates.loadedState?.let { viewModel.restoreState(it) }
                dialogStates.hasCheckedRestore = true
                dialogStates.showRestoreDialog = false
            },
            onStartNew = {
                scope.launch { repository.clearUmpireState() }
                viewModel.resetAll()
                dialogStates.hasCheckedRestore = true
                dialogStates.showRestoreDialog = false
            },
            onDismiss = { dialogStates.showRestoreDialog = false }
        )
    }

    // 説明書（ヘルプ）ダイアログ
    if (dialogStates.showHelpDialog) {
        UmpireHelpDialog(onDismiss = { dialogStates.showHelpDialog = false })
    }

    // 投手背番号編集ダイアログ
    if (dialogStates.showEditPitcherDialog) {
        UmpireEditPitcherDialog(
            teamName = if (dialogStates.isVisitorEditing) viewModel.effectiveVisitorTeamName() else viewModel.effectiveHomeTeamName(),
            uniformNumber = dialogStates.editingUniformNumber,
            onUniformNumberChange = { dialogStates.editingUniformNumber = it },
            onSave = {
                if (dialogStates.isVisitorEditing) {
                    viewModel.updateVisitorPitcherUniformNumber(dialogStates.editingPitcherIndex, dialogStates.editingUniformNumber)
                } else {
                    viewModel.updateHomePitcherUniformNumber(dialogStates.editingPitcherIndex, dialogStates.editingUniformNumber)
                }
                dialogStates.showEditPitcherDialog = false
            },
            onDismiss = { dialogStates.showEditPitcherDialog = false }
        )
    }

    // 設定ダイアログ
    if (dialogStates.showSettingsDialog) {
        UmpireSettingsDialog(
            viewModel = viewModel,
            presets = presets,
            selectedPresetId = selectedPresetId,
            appSettings = appSettings,
            availableJaVoices = availableJaVoices,
            onSelectPreset = onApplyPreset,
            onOpenSavePresetDialog = {
                dialogStates.newPresetName = ""
                dialogStates.showSavePresetDialog = true
            },
            onDeletePreset = { presetId ->
                scope.launch {
                    repository.deletePreset(presetId)
                    onSelectedPresetIdChange(null)
                }
            },
            onRenamePreset = { activePreset, newName ->
                scope.launch {
                    repository.insertPreset(activePreset.copy(name = newName))
                }
            },
            onUpdatePreset = { activePreset ->
                scope.launch {
                    val updated = activePreset.copy(
                        durationMinutes = viewModel.durationMinutes,
                        pitchLimit1 = viewModel.pitchLimit1,
                        pitchLimit2 = viewModel.pitchLimit2,
                        maxInnings = viewModel.maxInnings,
                        changeRuleText = viewModel.changeRuleText
                    )
                    repository.insertPreset(updated)
                    Toast.makeText(context, "プリセットを更新しました", Toast.LENGTH_SHORT).show()
                }
            },
            onUpdateVoiceSettings = { voiceName, style ->
                scope.launch {
                    repository.updateUmpireVoiceSettings(voiceName = voiceName, style = style)
                }
            },
            onTestVoice = onTestVoice,
            onDismiss = { dialogStates.showSettingsDialog = false }
        )
    }

    // プリセット保存ダイアログ
    if (dialogStates.showSavePresetDialog) {
        UmpireSavePresetDialog(
            durationMinutes = viewModel.durationMinutes,
            maxInnings = viewModel.maxInnings,
            pitchLimit1 = viewModel.pitchLimit1,
            pitchLimit2 = viewModel.pitchLimit2,
            presetName = dialogStates.newPresetName,
            onPresetNameChange = { dialogStates.newPresetName = it },
            onSave = {
                scope.launch {
                    val newId = System.currentTimeMillis()
                    val newPreset = GamePreset(
                        id = newId,
                        name = dialogStates.newPresetName.trim(),
                        durationMinutes = viewModel.durationMinutes,
                        pitchLimit1 = viewModel.pitchLimit1,
                        pitchLimit2 = viewModel.pitchLimit2,
                        maxInnings = viewModel.maxInnings,
                        changeRuleText = viewModel.changeRuleText,
                        isSystemPreset = false
                    )
                    repository.insertPreset(newPreset)
                    onSelectedPresetIdChange(newId)
                    dialogStates.showSavePresetDialog = false
                }
            },
            onDismiss = { dialogStates.showSavePresetDialog = false }
        )
    }

    // チーム名変更ダイアログ
    if (dialogStates.showTeamNameDialog) {
        UmpireTeamNameDialog(
            defaultHomeTeamName = viewModel.defaultHomeTeamName,
            homeTeamName = dialogStates.editingHomeTeamName,
            visitorTeamName = dialogStates.editingVisitorTeamName,
            opponentTeams = teams.filter { it.isSelectableOpponent }.sortedBy { it.name },
            onHomeTeamNameChange = { dialogStates.editingHomeTeamName = it },
            onVisitorTeamNameChange = { dialogStates.editingVisitorTeamName = it },
            onSave = {
                viewModel.homeTeamName = dialogStates.editingHomeTeamName.trim()
                viewModel.visitorTeamName = dialogStates.editingVisitorTeamName.trim()
                dialogStates.showTeamNameDialog = false
            },
            onDismiss = { dialogStates.showTeamNameDialog = false }
        )
    }

    // 全リセット確認ダイアログ（試合進行中の場合、履歴保存を促す）
    if (dialogStates.showResetConfirmDialog) {
        UmpireResetConfirmDialog(
            onSaveAndReset = {
                dialogStates.showResetConfirmDialog = false
                dialogStates.editingHistoryId = null
                dialogStates.historyTitleInput = ""
                dialogStates.historyMemoInput = ""
                dialogStates.resetAfterSaveHistory = true
                dialogStates.showSaveHistoryDialog = true
            },
            onResetWithoutSaving = {
                dialogStates.showResetConfirmDialog = false
                viewModel.resetAll()
                onVibrateUndo()
            },
            onDismiss = { dialogStates.showResetConfirmDialog = false }
        )
    }

    // 履歴保存・編集ダイアログ
    if (dialogStates.showSaveHistoryDialog) {
        val isEditing = dialogStates.editingHistoryId != null
        UmpireSaveHistoryDialog(
            isEditing = isEditing,
            titleInput = dialogStates.historyTitleInput,
            memoInput = dialogStates.historyMemoInput,
            onTitleChange = { dialogStates.historyTitleInput = it },
            onMemoChange = { dialogStates.historyMemoInput = it },
            onSave = {
                scope.launch {
                    val existing = dialogStates.editingHistoryId?.let { id -> umpireHistories.find { it.id == id } }
                    val savedItem = if (existing != null) {
                        existing.copy(
                            title = dialogStates.historyTitleInput.trim(),
                            memo = dialogStates.historyMemoInput.trim()
                        )
                    } else {
                        viewModel.exportGameHistory(
                            title = dialogStates.historyTitleInput,
                            memo = dialogStates.historyMemoInput
                        )
                    }
                    repository.insertUmpireHistory(savedItem)
                    if (dialogStates.selectedHistoryItem?.id == savedItem.id) {
                        dialogStates.selectedHistoryItem = savedItem
                    }
                    dialogStates.showSaveHistoryDialog = false
                    if (dialogStates.resetAfterSaveHistory) {
                        dialogStates.resetAfterSaveHistory = false
                        viewModel.resetAll()
                        onVibrateUndo()
                        Toast.makeText(context, "履歴に保存してリセットしました", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, if (isEditing) "履歴を更新しました" else "履歴に保存しました", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = {
                dialogStates.showSaveHistoryDialog = false
                dialogStates.resetAfterSaveHistory = false
            }
        )
    }

    // クイックメモシート
    if (dialogStates.showQuickMemoSheet) {
        val allPlayers by repository.players.collectAsState()
        val allSeasons by repository.teamSeasons.collectAsState()
        val allSeasonPlayers by repository.seasonPlayers.collectAsState()
        val myTeamId = myTeam?.id ?: 1L
        val currentSeasonId = allSeasons.find { it.teamId == myTeamId && it.isCurrent }?.id
            ?: allSeasons.firstOrNull { it.teamId == myTeamId }?.id
        val activePlayers = remember(allPlayers, allSeasonPlayers, myTeamId, currentSeasonId) {
            AttendanceLogic.resolveEligiblePlayers(
                players = allPlayers,
                seasonPlayers = allSeasonPlayers,
                teamId = myTeamId,
                seasonId = currentSeasonId
            )
        }
        UmpireQuickMemoSheet(
            currentInning = viewModel.inning,
            currentIsTop = viewModel.isTopInning,
            memos = viewModel.quickMemos,
            activePlayers = activePlayers,
            onAddMemo = { tag, playerId, playerName, note ->
                viewModel.addQuickMemo(
                    tag = tag,
                    playerId = playerId,
                    playerName = playerName,
                    note = note
                )
            },
            onUpdateMemo = { updated -> viewModel.updateQuickMemo(updated) },
            onDeleteMemo = { memoId -> viewModel.deleteQuickMemo(memoId) },
            onDismiss = { dialogStates.showQuickMemoSheet = false }
        )
    }

    // 試合カウント画像保存・共有ダイアログ
    if (dialogStates.showShareDialog) {
        UmpireShareDialog(
            viewModel = viewModel,
            onDismiss = { dialogStates.showShareDialog = false }
        )
    }

    // 試合カウント履歴一覧ダイアログ
    if (dialogStates.showHistoryDialog) {
        UmpireHistoryListDialog(
            histories = umpireHistories,
            canSaveCurrent = viewModel.hasGameProgress(),
            onSaveCurrent = {
                dialogStates.editingHistoryId = null
                dialogStates.historyTitleInput = ""
                dialogStates.historyMemoInput = ""
                dialogStates.resetAfterSaveHistory = false
                dialogStates.showSaveHistoryDialog = true
            },
            onSelectHistory = { item ->
                dialogStates.selectedHistoryItem = item
            },
            onDeleteHistory = { item ->
                dialogStates.historyToDelete = item
            },
            onDismiss = { dialogStates.showHistoryDialog = false }
        )
    }

    // 試合カウント履歴詳細（振り返り）ダイアログ
    dialogStates.selectedHistoryItem?.let { historyItem ->
        UmpireHistoryDetailDialog(
            history = historyItem,
            onEdit = {
                dialogStates.editingHistoryId = historyItem.id
                dialogStates.historyTitleInput = historyItem.title
                dialogStates.historyMemoInput = historyItem.memo
                dialogStates.resetAfterSaveHistory = false
                dialogStates.showSaveHistoryDialog = true
            },
            onRestore = historyItem.savedState?.let { savedState ->
                {
                    viewModel.restoreState(savedState)
                    dialogStates.selectedHistoryItem = null
                    dialogStates.showHistoryDialog = false
                    Toast.makeText(context, "履歴の状態をカウント画面に復元しました", Toast.LENGTH_SHORT).show()
                }
            },
            onRegisterAsGameHistory = {
                scope.launch {
                    val teams = repository.teams.value
                    val myTeam = teams.firstOrNull { it.isMyTeam } ?: teams.firstOrNull()
                    if (myTeam == null) {
                        Toast.makeText(context, "自チームが未登録のため登録できません", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val oppName = historyItem.visitorTeamName.trim().ifBlank { "相手チーム" }
                    val existingOpp = teams.firstOrNull { !it.isMyTeam && it.name == oppName }
                    val oppId = if (existingOpp != null) {
                        existingOpp.id
                    } else {
                        val newOppId = System.currentTimeMillis()
                        repository.insertTeam(
                            Team(
                                id = newOppId,
                                name = oppName,
                                abbreviation = oppName.take(3)
                            )
                        )
                        newOppId
                    }
                    val currentSeasonId = repository.teamSeasons.value
                        .firstOrNull { it.teamId == myTeam.id && it.isCurrent }?.id
                    val manualGame = com.example.baseballscoresheet.data.buildManualGameFromUmpireHistory(
                        history = historyItem,
                        myTeamId = myTeam.id,
                        opponentTeamId = oppId,
                        seasonId = currentSeasonId
                    )
                    repository.insertGame(manualGame)
                    Toast.makeText(context, "試合履歴（チーム成績）へ登録しました", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { dialogStates.selectedHistoryItem = null }
        )
    }

    // 履歴削除確認ダイアログ
    dialogStates.historyToDelete?.let { target ->
        UmpireDeleteHistoryDialog(
            onConfirmDelete = {
                scope.launch {
                    repository.deleteUmpireHistory(target.id)
                    if (dialogStates.selectedHistoryItem?.id == target.id) {
                        dialogStates.selectedHistoryItem = null
                    }
                    dialogStates.historyToDelete = null
                }
            },
            onDismiss = { dialogStates.historyToDelete = null }
        )
    }
}

@Composable
internal fun UmpireRestoreDialog(
    onRestore: () -> Unit,
    onStartNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "データの復元",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "前回の試合データが残っています。前回の状態から再開しますか？それとも新しく開始しますか？",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onRestore) {
                Text("前回の続きから")
            }
        },
        dismissButton = {
            TextButton(onClick = onStartNew) {
                Text("新しく開始する", color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
internal fun UmpireHelpDialog(
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "試合カウントモード説明書",
        subtitle = "各機能の試合シーンにおける意義と使い方",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 誤操作防止ロック
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "誤操作防止ロックモード",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "【試合中の想定シーン】\n" +
                            "ベンチ内のコーチや監督が、スマホをポケットに入れたり片手で強く握りしめたりしている際に、不意の画面接触により試合スケジュールや現在のイニング、累積球数などが勝手にリセット・変更されてしまうミスを防ぎます。\n\n" +
                            "【動作仕様】\n" +
                            "ロック中であっても、試合中に頻繁に行う「得点変更（＋/ー）」や「各種カウント入力（画面、音量キー）」は操作可能です。スケジュール変更、イニング手動変更、全リセット、投手交代、球数リセットなどのシステム設定項目のみがロックされ、誤操作をブロックします。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // 物理音量キー操作
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "物理音量キー操作",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "【試合中の想定シーン】\n" +
                            "ランナーコーチの指示やバッター・守備陣の動きから目を離せない緊迫した試合中、スマホの画面を見ずに、手元やポケットの中で片手で正確にカウントを入力するために使用します。戦況から一切目を離さずに済みます。\n\n" +
                            "【動作仕様】\n" +
                            "消音（試合カウントモード）ONの時のみ動作。音量UP短（ストライク）、ダブル（ファウル）、長（アウト） / 音量DOWN短（ボール）、長（次打者）で操作します。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // ハプティクス
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "ハプティクス（触覚フィードバック）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "【試合中の想定シーン】\n" +
                            "ポケットの中などで画面を見ずにブラインド操作している際、入力が正しく受け付けられたか、何に入力されたかを指先の振動パターンだけで確実に把握し、入力ミスを防ぎます。\n\n" +
                            "【動作仕様】\n" +
                            "・ストライク：ピッ・ピィー（短い＋少し長い2回振動）\n" +
                            "・ボール：ピピッ（等間隔の短い2回振動）\n" +
                            "・ファウル：ピィー・ピッ（少し長い＋短い2回振動）\n" +
                            "・アウト：長めに2回（ブーブー）\n" +
                            "・出塁 / 次打者：短い＋長い（ピッ、ブー）\n" +
                            "・1球戻す (Undo)：細かく3回（ピピピッ）",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // 投手交代と背番号入力
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "投手交代と背番号入力",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "【試合中の想定シーン】\n" +
                            "少年野球など投球数制限ルールがある試合で、A投手→B投手→A投手と再登板が発生した際、どの背番号の投手が累計で何球投げているかを正確に管理し、ルール違反（球数制限オーバー）を完全に防ぎます。\n\n" +
                            "【動作仕様】\n" +
                            "投手名（投手1等）をタップすると背番号を入力・保持できます。`[<]` `[>]`（追加は `[+]`）で投手を切り替えると、それぞれの投手の球数が記憶されたまま戻ります。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
internal fun UmpireEditPitcherDialog(
    teamName: String,
    uniformNumber: String,
    onUniformNumberChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "$teamName 投手背番号入力",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = onSave
    ) {
        OutlinedTextField(
            value = uniformNumber,
            onValueChange = onUniformNumberChange,
            label = { Text("背番号") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun UmpireSettingsDialog(
    viewModel: UmpireViewModel,
    presets: List<GamePreset>,
    selectedPresetId: Long?,
    appSettings: AppSettings,
    availableJaVoices: List<JapaneseVoiceOption>,
    onSelectPreset: (GamePreset) -> Unit,
    onOpenSavePresetDialog: () -> Unit,
    onDeletePreset: (Long) -> Unit,
    onRenamePreset: (GamePreset, String) -> Unit,
    onUpdatePreset: (GamePreset) -> Unit,
    onUpdateVoiceSettings: (voiceName: String, style: UmpireVoiceStyle) -> Unit,
    onTestVoice: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "試合設定",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        val activePreset = presets.find { it.id == selectedPresetId }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            UmpireRuleSettingsSection(
                viewModel = viewModel,
                presets = presets,
                activePreset = activePreset,
                onSelectPreset = onSelectPreset,
                onOpenSavePresetDialog = onOpenSavePresetDialog,
                onDeletePreset = onDeletePreset,
                onRenamePreset = onRenamePreset,
                onUpdatePreset = onUpdatePreset
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            UmpireSystemSettingsSection(
                viewModel = viewModel,
                appSettings = appSettings,
                availableJaVoices = availableJaVoices,
                onUpdateVoiceSettings = onUpdateVoiceSettings,
                onTestVoice = onTestVoice
            )
        }
    }
}

@Composable
private fun UmpireRuleSettingsSection(
    viewModel: UmpireViewModel,
    presets: List<GamePreset>,
    activePreset: GamePreset?,
    onSelectPreset: (GamePreset) -> Unit,
    onOpenSavePresetDialog: () -> Unit,
    onDeletePreset: (Long) -> Unit,
    onRenamePreset: (GamePreset, String) -> Unit,
    onUpdatePreset: (GamePreset) -> Unit
) {
    var presetDropdownExpanded by remember { mutableStateOf(false) }

    // ================= ルール設定セクション =================
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "【ルール設定】",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 14.sp
        )

        // ルールプリセットの選択 & 削除
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("ルールプリセット", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val buttonText = activePreset?.name ?: "選択してください（カスタム）"
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { presetDropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(buttonText, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(
                                Icons.Outlined.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = presetDropdownExpanded,
                        onDismissRequest = { presetDropdownExpanded = false }
                    ) {
                        presets.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(preset.name) },
                                onClick = {
                                    onSelectPreset(preset)
                                    presetDropdownExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("現在の設定を新規保存...") },
                            onClick = {
                                onOpenSavePresetDialog()
                                presetDropdownExpanded = false
                            }
                        )
                    }
                }

                // 選択中のカスタムプリセットを削除できるゴミ箱ボタン
                if (activePreset != null && !activePreset.isSystemPreset) {
                    IconButton(
                        onClick = { onDeletePreset(activePreset.id) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "プリセット削除",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // プリセット名修正・プリセット更新ボタン (カスタムプリセットのみ表示)
            if (activePreset != null && !activePreset.isSystemPreset) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
                    var renameValue by rememberSaveable { mutableStateOf("") }

                    Button(
                        onClick = {
                            renameValue = activePreset.name
                            showRenameDialog = true
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Text("プリセット名修正", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = { onUpdatePreset(activePreset) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Text("プリセット更新", style = MaterialTheme.typography.labelMedium)
                    }

                    if (showRenameDialog) {
                        AppFormBottomSheet(
                            title = "プリセット名の修正",
                            onDismiss = { showRenameDialog = false },
                            confirmText = "保存",
                            confirmEnabled = renameValue.isNotBlank(),
                            onConfirm = {
                                onRenamePreset(activePreset, renameValue.trim())
                                showRenameDialog = false
                            }
                        ) {
                            OutlinedTextField(
                                value = renameValue,
                                onValueChange = { renameValue = it },
                                label = { Text("新しいプリセット名") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // 備考 (手動設定)
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("備考 (フリーテキスト)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = viewModel.changeRuleText,
                onValueChange = { viewModel.changeRuleText = it },
                placeholder = { Text("例: 3アウト、5点交代、延長タイブレーク など") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 試合時間設定 (ダイアログ内)
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("試合時間 (時間切れ警告用)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (viewModel.durationMinutes > 10) viewModel.durationMinutes -= 10 }) {
                    Text("-10", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text("${viewModel.durationMinutes} 分", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = { viewModel.durationMinutes += 10 }) {
                    Text("+10", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // 最大イニング数設定
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("最大イニング数 (最終回アナウンス用)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (viewModel.maxInnings > 1) viewModel.maxInnings -= 1 }) {
                    Text("-1", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text("${viewModel.maxInnings} 回", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = { viewModel.maxInnings += 1 }) {
                    Text("+1", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // 投球数制限警告 1
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("投球数警告 1 (警告球数)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (viewModel.pitchLimit1 > 5) viewModel.pitchLimit1 -= 5 }) {
                    Text("-5", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text("${viewModel.pitchLimit1} 球で警告", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = { viewModel.pitchLimit1 += 5 }) {
                    Text("+5", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // 投球数制限警告 2
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("投球数警告 2 (上限球数)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (viewModel.pitchLimit2 > 5) viewModel.pitchLimit2 -= 5 }) {
                    Text("-5", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text("${viewModel.pitchLimit2} 球で上限", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = { viewModel.pitchLimit2 += 5 }) {
                    Text("+5", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun UmpireSystemSettingsSection(
    viewModel: UmpireViewModel,
    appSettings: AppSettings,
    availableJaVoices: List<JapaneseVoiceOption>,
    onUpdateVoiceSettings: (voiceName: String, style: UmpireVoiceStyle) -> Unit,
    onTestVoice: () -> Unit
) {
    var voiceDropdownExpanded by remember { mutableStateOf(false) }

    // ================= 機能設定セクション =================
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "【システム設定】",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 14.sp
        )

        // 審判モード（音声読み上げ）スイッチ
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("審判モード（音声読み上げ）", fontWeight = FontWeight.Medium)
                Text(
                    "ONにするとカウントを音声で読み上げます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = !viewModel.isMuted,
                onCheckedChange = { viewModel.isMuted = !it }
            )
        }

        // 審判音声スタイル・ボイス選択
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "音声のトーン・抑揚",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UmpireVoiceStyle.entries.forEach { styleOption ->
                    FilterChip(
                        selected = appSettings.umpireVoiceStyle == styleOption,
                        onClick = { onUpdateVoiceSettings(appSettings.umpireVoiceName, styleOption) },
                        label = { Text(styleOption.label, fontSize = 12.sp) }
                    )
                }
            }
            Text(
                text = appSettings.umpireVoiceStyle.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (availableJaVoices.isNotEmpty()) {
                val currentVoiceLabel = availableJaVoices
                    .firstOrNull { it.name == appSettings.umpireVoiceName }
                    ?.label ?: "自動選択（推奨）"
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { voiceDropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "使用ボイス: $currentVoiceLabel",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                Icons.Outlined.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = voiceDropdownExpanded,
                        onDismissRequest = { voiceDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("自動選択（推奨）") },
                            onClick = {
                                voiceDropdownExpanded = false
                                onUpdateVoiceSettings("", appSettings.umpireVoiceStyle)
                            }
                        )
                        availableJaVoices.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    voiceDropdownExpanded = false
                                    onUpdateVoiceSettings(option.name, appSettings.umpireVoiceStyle)
                                }
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onTestVoice,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.RecordVoiceOver,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("音声をテスト再生")
            }
        }

        // バイブレーションスイッチ
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("バイブレーション機能", fontWeight = FontWeight.Medium)
            Switch(
                checked = viewModel.isVibrationEnabled,
                onCheckedChange = { viewModel.isVibrationEnabled = it }
            )
        }

        // 誤操作防止ロックスイッチ
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("誤操作防止ロック", fontWeight = FontWeight.Medium)
            Switch(
                checked = viewModel.isLocked,
                onCheckedChange = { viewModel.isLocked = it }
            )
        }
    }
}

@Composable
internal fun UmpireSavePresetDialog(
    durationMinutes: Int,
    maxInnings: Int,
    pitchLimit1: Int,
    pitchLimit2: Int,
    presetName: String,
    onPresetNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "カスタムプリセットの保存",
        onDismiss = onDismiss,
        confirmText = "保存",
        confirmEnabled = presetName.isNotBlank(),
        onConfirm = onSave
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "現在の設定（試合時間: ${durationMinutes}分, 回数: ${maxInnings}回, 警告: ${pitchLimit1}球, 上限: ${pitchLimit2}球）を保存します。プリセット名を入力してください。",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = presetName,
                onValueChange = onPresetNameChange,
                label = { Text("プリセット名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun UmpireTeamNameDialog(
    defaultHomeTeamName: String,
    homeTeamName: String,
    visitorTeamName: String,
    opponentTeams: List<Team>,
    onHomeTeamNameChange: (String) -> Unit,
    onVisitorTeamNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = "チーム名の設定",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = onSave
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = homeTeamName,
                onValueChange = onHomeTeamNameChange,
                label = { Text("自チーム名") },
                placeholder = { Text(defaultHomeTeamName.ifBlank { "自チーム" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (defaultHomeTeamName.isNotBlank() && homeTeamName != defaultHomeTeamName) {
                TextButton(
                    onClick = { onHomeTeamNameChange(defaultHomeTeamName) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "登録済みの自チーム名（${defaultHomeTeamName}）に戻す",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            com.example.baseballscoresheet.ui.components.OpponentTeamField(
                value = visitorTeamName,
                teams = opponentTeams,
                onValueChange = onVisitorTeamNameChange,
                onSelectTeam = { team -> onVisitorTeamNameChange(team.name) },
                label = "相手チーム名",
                placeholder = "相手チームを入力または選択"
            )
        }
    }
}

@Composable
internal fun UmpireResetConfirmDialog(
    onSaveAndReset: () -> Unit,
    onResetWithoutSaving: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "全リセットの確認",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "現在のカウント・スコアを履歴に保存してからリセットしますか？",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onSaveAndReset) {
                Text("履歴に保存してリセット")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) {
                    Text("キャンセル")
                }
                TextButton(onClick = onResetWithoutSaving) {
                    Text("保存せずリセット", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}

@Composable
internal fun UmpireSaveHistoryDialog(
    isEditing: Boolean,
    titleInput: String,
    memoInput: String,
    onTitleChange: (String) -> Unit,
    onMemoChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AppFormBottomSheet(
        title = if (isEditing) "履歴の編集" else "試合カウントを履歴に保存",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = onSave
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = titleInput,
                onValueChange = onTitleChange,
                label = { Text("試合タイトル（任意）") },
                placeholder = { Text("例: 練習試合 vs ○○") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = memoInput,
                onValueChange = onMemoChange,
                label = { Text("振り返りメモ（任意）") },
                placeholder = { Text("例: 先発○番が50球で好投") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun UmpireDeleteHistoryDialog(
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "履歴の削除",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "この試合履歴を削除しますか？",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirmDelete) {
                Text("削除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("キャンセル")
            }
        }
    )
}
