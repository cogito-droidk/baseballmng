package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.example.baseballscoresheet.data.DataRepository
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.ManualBatterLine
import com.example.baseballscoresheet.data.ManualPitcherLine
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.StatsGameTypeFilter
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.theme.BaseballScoreSheetTheme
import com.example.baseballscoresheet.ui.components.AppEditScreenScaffold
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DateInputField
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.LocationNameField
import com.example.baseballscoresheet.ui.components.OpponentTeamField
import com.example.baseballscoresheet.ui.components.SectionLabel
import com.example.baseballscoresheet.ui.components.TournamentNameField
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

@Composable
fun ManualGameEntryScreen(
    repository: DataRepository,
    editGameId: Long = 0L,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val loader = remember(repository) { ManualGameEntryLoader(repository) }
    var entryData by remember(repository, editGameId) { mutableStateOf(ManualGameEntryData(isLoading = true)) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(loader, editGameId) {
        entryData = loader.load(editGameId)
    }

    ManualGameEntryContent(
        myTeamId = entryData.myTeam?.id,
        myTeamName = entryData.myTeam?.name ?: "自チーム",
        myPlayers = entryData.myPlayers,
        myTeamDivisions = entryData.myTeamDivisions,
        opponentTeams = entryData.opponentTeams,
        allTeams = entryData.allTeams,
        availableTournaments = entryData.availableTournaments,
        availableLocations = entryData.availableLocations,
        editGameId = editGameId,
        editingGame = entryData.editingGame,
        isLoading = entryData.isLoading,
        isSaving = isSaving,
        onSave = { date, oppId, newOppName, newOppAbbr, myScore, oppScore, gameType, endReason, tournamentName, location, memo, batters, pitchers, divisionId ->
            if (isSaving) return@ManualGameEntryContent
            isSaving = true
            scope.launch {
                try {
                    val ok = loader.save(
                        myTeam = entryData.myTeam,
                        date = date,
                        opponentTeamId = oppId,
                        newOpponentName = newOppName,
                        myTeamScore = myScore,
                        opponentScore = oppScore,
                        gameType = gameType,
                        tournamentName = tournamentName,
                        location = location,
                        memo = memo,
                        batterLines = batters,
                        pitcherLines = pitchers,
                        divisionId = divisionId,
                        newOpponentAbbr = newOppAbbr,
                        endReason = endReason,
                        editGameId = entryData.editingGame?.id
                    )
                    if (ok) onSaved()
                } finally {
                    isSaving = false
                }
            }
        },
        onBack = onBack,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ManualGameEntryContent(
    myTeamId: Long? = null,
    myTeamName: String,
    myPlayers: List<Player>,
    myTeamDivisions: List<TeamDivision> = emptyList(),
    opponentTeams: List<Team>,
    allTeams: List<Team> = opponentTeams,
    availableTournaments: List<String> = emptyList(),
    availableLocations: List<String> = emptyList(),
    editGameId: Long = 0L,
    editingGame: Game? = null,
    isLoading: Boolean = false,
    isSaving: Boolean = false,
    onSave: (
        date: String,
        opponentTeamId: Long?,
        newOpponentName: String,
        newOpponentAbbr: String,
        myTeamScore: Int,
        opponentScore: Int,
        gameType: StatsGameTypeFilter,
        endReason: String,
        tournamentName: String,
        location: String,
        memo: String,
        batters: List<ManualBatterLine>,
        pitchers: List<ManualPitcherLine>,
        divisionId: Long?
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayStr = remember {
        val cal = Calendar.getInstance()
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    var date by remember { mutableStateOf(todayStr) }
    var selectedOpponentId by remember { mutableStateOf<Long?>(null) }
    var newOpponentName by remember { mutableStateOf("") }
    var newOpponentAbbr by remember { mutableStateOf("") }
    var myScoreStr by remember { mutableStateOf("0") }
    var oppScoreStr by remember { mutableStateOf("0") }
    var gameType by remember { mutableStateOf(StatsGameTypeFilter.REGULAR) }
    var endReason by remember { mutableStateOf("") }
    var selectedDivisionId by remember { mutableStateOf<Long?>(null) }
    var tournamentName by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }

    val batterDrafts = remember { mutableStateListOf<BatterDraft>() }
    val pitcherDrafts = remember { mutableStateListOf<PitcherDraft>() }
    var pickerMode by remember { mutableStateOf<String?>(null) } // "batter" / "pitcher"

    var optionalDetailsExpanded by remember { mutableStateOf(false) }
    var initializedGameId by remember { mutableStateOf<Long?>(null) }
    var linesInitializedGameId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(editingGame?.id, allTeams, myTeamId) {
        val game = editingGame ?: return@LaunchedEffect
        if (initializedGameId == game.id) return@LaunchedEffect
        date = game.date.ifBlank { todayStr }
        val oppId = if (myTeamId != null && game.visitorTeamId == myTeamId) game.homeTeamId else game.visitorTeamId
        val oppTeam = allTeams.firstOrNull { it.id == oppId }
        if (oppTeam != null) {
            selectedOpponentId = oppTeam.id
            newOpponentName = oppTeam.name
            newOpponentAbbr = oppTeam.abbreviation
        } else {
            selectedOpponentId = null
            newOpponentName = ""
            newOpponentAbbr = ""
        }
        val ms = game.manualStats
        myScoreStr = (ms?.myTeamScore ?: 0).toString()
        oppScoreStr = (ms?.opponentScore ?: 0).toString()
        gameType = when {
            game.isTeeBall -> StatsGameTypeFilter.TEE_BALL
            game.isTossBall -> StatsGameTypeFilter.TOSS_BALL
            else -> StatsGameTypeFilter.REGULAR
        }
        endReason = game.endReason
        selectedDivisionId = game.divisionId
        tournamentName = game.tournamentName
        location = game.location
        memo = game.memo
        if (tournamentName.isNotBlank() || location.isNotBlank() || memo.isNotBlank()) {
            optionalDetailsExpanded = true
        }
        initializedGameId = game.id
    }

    LaunchedEffect(editingGame?.id, myPlayers, isLoading) {
        val game = editingGame ?: return@LaunchedEffect
        if (linesInitializedGameId == game.id) return@LaunchedEffect
        if (isLoading) return@LaunchedEffect
        val playerById = myPlayers.associateBy { it.id }
        val fallbackTeamId = allTeams.firstOrNull { it.isMyTeam }?.id ?: game.homeTeamId
        fun resolveOrPlaceholder(playerId: Long): Player =
            playerById[playerId] ?: Player(
                id = playerId,
                teamId = fallbackTeamId,
                name = "退団/不明選手 (#$playerId)",
                kana = "",
                defaultUniformNumber = 0,
                throwBat = ""
            )
        val ms = game.manualStats
        batterDrafts.clear()
        ms?.batterLines?.distinctBy { it.playerId }?.forEach { line ->
            val player = resolveOrPlaceholder(line.playerId)
            batterDrafts.add(
                BatterDraft(
                    player = player,
                    gamesPlayed = line.gamesPlayed.coerceAtLeast(1),
                    pa = line.pa.takeIf { it > 0 }?.toString() ?: "",
                    walks = line.walks.takeIf { it > 0 }?.toString() ?: "",
                    hbp = line.hbp.takeIf { it > 0 }?.toString() ?: "",
                    singles = line.singles.takeIf { it > 0 }?.toString() ?: "",
                    doubles = line.doubles.takeIf { it > 0 }?.toString() ?: "",
                    triples = line.triples.takeIf { it > 0 }?.toString() ?: "",
                    homeRuns = line.homeRuns.takeIf { it > 0 }?.toString() ?: "",
                    strikeouts = line.strikeouts.takeIf { it > 0 }?.toString() ?: "",
                    runs = line.runs.takeIf { it > 0 }?.toString() ?: "",
                    rbi = line.rbi.takeIf { it > 0 }?.toString() ?: "",
                    stolenBases = line.stolenBases.takeIf { it > 0 }?.toString() ?: "",
                    sacHits = line.sacHits.takeIf { it > 0 }?.toString() ?: "",
                    sacFlies = line.sacFlies.takeIf { it > 0 }?.toString() ?: "",
                    showSacFields = line.sacHits > 0 || line.sacFlies > 0
                )
            )
        }
        pitcherDrafts.clear()
        ms?.pitcherLines?.distinctBy { it.playerId }?.forEach { line ->
            val player = resolveOrPlaceholder(line.playerId)
            val whole = line.outsRecorded / 3
            val partial = line.outsRecorded % 3
            pitcherDrafts.add(
                PitcherDraft(
                    player = player,
                    gamesPitched = line.gamesPitched.coerceAtLeast(1),
                    wholeInnings = whole.takeIf { it > 0 }?.toString() ?: "",
                    partialOuts = partial,
                    pitchCount = line.pitchCount.takeIf { it > 0 }?.toString() ?: "",
                    hitsAllowed = line.hitsAllowed.takeIf { it > 0 }?.toString() ?: "",
                    runsAllowed = line.runsAllowed.takeIf { it > 0 }?.toString() ?: "",
                    earnedRuns = line.earnedRuns?.toString() ?: "",
                    strikeouts = line.strikeouts.takeIf { it > 0 }?.toString() ?: "",
                    walks = line.walks.takeIf { it > 0 }?.toString() ?: "",
                    hbp = line.hbp.takeIf { it > 0 }?.toString() ?: ""
                )
            )
        }
        linesInitializedGameId = game.id
    }

    val isEditMode = editGameId > 0L || editingGame != null
    val isEditReady = when {
        isLoading -> false
        editingGame != null -> initializedGameId == editingGame.id && linesInitializedGameId == editingGame.id
        else -> true
    }
    val showLoading = isEditMode && !isEditReady

    val initialEditBatterIds = editingGame?.manualStats?.batterLines?.map { it.playerId }
    val initialEditPitcherIds = editingGame?.manualStats?.pitcherLines?.map { it.playerId }
    val hasUnsavedChanges = if (isEditMode && !isEditReady) {
        false
    } else if (editingGame != null) {
        val g = editingGame
        val ms = g.manualStats
        val expectedGameType = when {
            g.isTeeBall -> StatsGameTypeFilter.TEE_BALL
            g.isTossBall -> StatsGameTypeFilter.TOSS_BALL
            else -> StatsGameTypeFilter.REGULAR
        }
        val initialOpponentTeam = run {
            val oppId = if (myTeamId != null && g.visitorTeamId == myTeamId) g.homeTeamId else g.visitorTeamId
            allTeams.firstOrNull { it.id == oppId }
        }
        val initialOpponentId = initialOpponentTeam?.id
        date != g.date ||
            selectedOpponentId != initialOpponentId ||
            newOpponentName != (initialOpponentTeam?.name ?: "") ||
            newOpponentAbbr != (initialOpponentTeam?.abbreviation ?: "") ||
            myScoreStr != (ms?.myTeamScore ?: 0).toString() ||
            oppScoreStr != (ms?.opponentScore ?: 0).toString() ||
            gameType != expectedGameType ||
            endReason != g.endReason ||
            selectedDivisionId != g.divisionId ||
            tournamentName != g.tournamentName ||
            location != g.location ||
            memo != g.memo ||
            (linesInitializedGameId == g.id && (
                batterDrafts.map { it.player.id } != (initialEditBatterIds ?: emptyList<Long>()) ||
                    pitcherDrafts.map { it.player.id } != (initialEditPitcherIds ?: emptyList<Long>()) ||
                    batterDrafts.zip(ms?.batterLines.orEmpty()).any { (d, l) ->
                        (d.pa.toIntOrNull() ?: 0) != l.pa ||
                            (d.walks.toIntOrNull() ?: 0) != l.walks ||
                            (d.hbp.toIntOrNull() ?: 0) != l.hbp ||
                            (d.singles.toIntOrNull() ?: 0) != l.singles ||
                            (d.doubles.toIntOrNull() ?: 0) != l.doubles ||
                            (d.triples.toIntOrNull() ?: 0) != l.triples ||
                            (d.homeRuns.toIntOrNull() ?: 0) != l.homeRuns ||
                            (d.strikeouts.toIntOrNull() ?: 0) != l.strikeouts ||
                            (d.runs.toIntOrNull() ?: 0) != l.runs ||
                            (d.rbi.toIntOrNull() ?: 0) != l.rbi ||
                            (d.stolenBases.toIntOrNull() ?: 0) != l.stolenBases ||
                            (d.sacHits.toIntOrNull() ?: 0) != l.sacHits ||
                            (d.sacFlies.toIntOrNull() ?: 0) != l.sacFlies
                    } ||
                    pitcherDrafts.zip(ms?.pitcherLines.orEmpty()).any { (d, l) ->
                        ((d.wholeInnings.toIntOrNull() ?: 0) * 3 + d.partialOuts) != l.outsRecorded ||
                            (d.pitchCount.toIntOrNull() ?: 0) != l.pitchCount ||
                            (d.hitsAllowed.toIntOrNull() ?: 0) != l.hitsAllowed ||
                            (d.runsAllowed.toIntOrNull() ?: 0) != l.runsAllowed ||
                            d.earnedRuns.trim().toIntOrNull()?.coerceAtLeast(0) != l.earnedRuns ||
                            (d.strikeouts.toIntOrNull() ?: 0) != l.strikeouts ||
                            (d.walks.toIntOrNull() ?: 0) != l.walks ||
                            (d.hbp.toIntOrNull() ?: 0) != l.hbp
                    }
                ))
    } else {
        date != todayStr ||
            selectedOpponentId != null ||
            newOpponentName.isNotEmpty() ||
            newOpponentAbbr.isNotEmpty() ||
            myScoreStr != "0" ||
            oppScoreStr != "0" ||
            gameType != StatsGameTypeFilter.REGULAR ||
            endReason.isNotEmpty() ||
            selectedDivisionId != null ||
            tournamentName.isNotEmpty() ||
            location.isNotEmpty() ||
            memo.isNotEmpty() ||
            batterDrafts.isNotEmpty() ||
            pitcherDrafts.isNotEmpty()
    }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var dateError by remember { mutableStateOf<String?>(null) }
    var batterValidationIssues by remember { mutableStateOf<List<ManualBatterValidationIssue>>(emptyList()) }
    var pitcherValidationIssues by remember { mutableStateOf<List<ManualPitcherValidationIssue>>(emptyList()) }

    val performSave: (String, List<ManualBatterLine>, List<ManualPitcherLine>) -> Unit =
        { normalizedDate, batterLines, pitcherLines ->
            onSave(
                normalizedDate,
                selectedOpponentId,
                newOpponentName,
                newOpponentAbbr,
                (myScoreStr.toIntOrNull() ?: 0).coerceIn(0, MAX_MANUAL_SCORE),
                (oppScoreStr.toIntOrNull() ?: 0).coerceIn(0, MAX_MANUAL_SCORE),
                gameType,
                endReason,
                tournamentName,
                location,
                memo,
                batterLines,
                pitcherLines,
                selectedDivisionId
            )
        }

    val continueSaveAfterBatterCheck: (String, List<ManualBatterLine>) -> Unit = { normalizedDate, batterLines ->
        val pitcherLines = pitcherDrafts.map { it.toLine() }
        val pitcherNames = pitcherDrafts.associate { it.player.id to it.player.nameWithUniform }
        val pIssues = validateManualPitcherLines(pitcherLines, pitcherNames)
        if (pIssues.isNotEmpty()) {
            pitcherValidationIssues = pIssues
        } else {
            performSave(normalizedDate, batterLines, pitcherLines)
        }
    }

    val triggerSave: () -> Unit = {
        if (isEditReady && !isSaving) {
            val normalizedDate = SeasonLogic.normalizeDateOrNull(date)
            if (normalizedDate == null) {
                dateError = "試合日は YYYY-MM-DD 形式で正しい日付を入力してください"
            } else {
                dateError = null
                date = normalizedDate
                val batterLines = batterDrafts.map { it.toLine() }
                val playerNames = batterDrafts.associate { it.player.id to it.player.nameWithUniform }
                val issues = validateManualBatterLines(batterLines, playerNames)
                if (issues.isNotEmpty()) {
                    batterValidationIssues = issues
                } else {
                    continueSaveAfterBatterCheck(normalizedDate, batterLines)
                }
            }
        }
    }

    AppEditScreenScaffold(
        title = if (isEditMode) "簡易試合・成績の編集" else "簡易試合・成績登録",
        isLoading = showLoading,
        hasUnsavedChanges = hasUnsavedChanges,
        onBack = onBack,
        onRequestDiscard = { showDiscardDialog = true },
        actions = {
            TextButton(onClick = triggerSave, enabled = !isSaving && isEditReady) {
                Text("保存", fontWeight = FontWeight.SemiBold)
            }
        },
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            item(key = "basic_info_header") {
                SectionLabel(title = "試合結果（これだけでも登録可能）")
            }

            item(key = "basic_info_card") {
                FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                    ) {
                        DateInputField(
                            value = date,
                            onValueChange = {
                                date = it
                                if (dateError != null) dateError = null
                            },
                            label = "試合日",
                            isError = dateError != null,
                            errorMessage = dateError,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (myTeamDivisions.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                Text(
                                    text = "部門・クラス",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                DivisionSingleSelectRow(
                                    divisions = myTeamDivisions,
                                    selectedDivisionId = selectedDivisionId,
                                    onSelect = { selectedDivisionId = it }
                                )
                            }
                        }

                        OpponentTeamField(
                            value = newOpponentName,
                            teams = opponentTeams,
                            onValueChange = { next ->
                                selectedOpponentId = null
                                newOpponentName = next
                            },
                            onSelectTeam = { team ->
                                selectedOpponentId = team.id
                                newOpponentName = team.name
                                newOpponentAbbr = team.abbreviation
                            },
                            label = "対戦相手チーム名",
                            placeholder = "入力または登録済みチームを選択"
                        )
                        OutlinedTextField(
                            value = newOpponentAbbr,
                            onValueChange = { newOpponentAbbr = it },
                            label = { Text("短縮名・略称（任意・例: 東町）") },
                            placeholder = { Text("未入力時は先頭3文字") },
                            singleLine = true,
                            shape = AppInputFieldShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
                        ) {
                            OutlinedTextField(
                                value = myScoreStr,
                                onValueChange = { myScoreStr = it.filter(Char::isDigit).take(MAX_MANUAL_SCORE_DIGITS) },
                                label = { Text("$myTeamName 得点") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = AppInputFieldShape,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = oppScoreStr,
                                onValueChange = { oppScoreStr = it.filter(Char::isDigit).take(MAX_MANUAL_SCORE_DIGITS) },
                                label = { Text("相手得点") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = AppInputFieldShape,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            listOf(
                                StatsGameTypeFilter.REGULAR to "通常(9人)",
                                StatsGameTypeFilter.TEE_BALL to "Tボール(10人)",
                                StatsGameTypeFilter.TOSS_BALL to "トスボール(10人)"
                            ).forEach { (gt, label) ->
                                FilterChip(
                                    selected = gameType == gt,
                                    onClick = { gameType = gt },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            Text(
                                text = "終了種別",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                            ) {
                                Game.END_REASON_OPTIONS.forEach { (value, label) ->
                                    FilterChip(
                                        selected = endReason == value,
                                        onClick = { endReason = value },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { optionalDetailsExpanded = !optionalDetailsExpanded }
                                .padding(vertical = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "大会名・球場・メモ（任意）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!optionalDetailsExpanded) {
                                    val summary = listOf(tournamentName, location, memo)
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .joinToString(" ・ ")
                                    if (summary.isNotEmpty()) {
                                        Text(
                                            text = summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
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
                            TournamentNameField(
                                value = tournamentName,
                                onValueChange = { tournamentName = it },
                                suggestions = availableTournaments,
                                label = "大会名（任意）",
                                placeholder = "例: 春季大会、練習試合"
                            )

                            LocationNameField(
                                value = location,
                                onValueChange = { location = it },
                                suggestions = availableLocations,
                                label = "球場・場所（任意）",
                                placeholder = "例: 中央小学校、市民球場"
                            )

                            OutlinedTextField(
                                value = memo,
                                onValueChange = { memo = it },
                                label = { Text("メモ（任意）") },
                                singleLine = true,
                                shape = AppInputFieldShape,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 個人打撃成績（任意）
            item(key = "batters_header") {
                SectionLabel(
                    title = "個人打撃成績（任意・打数は自動算出）",
                    trailing = {
                        OutlinedButton(onClick = { pickerMode = "batter" }) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(AppSpacing.xs))
                            Text("選手を追加")
                        }
                    }
                )
            }

            items(
                items = batterDrafts,
                key = { draft -> "batter_${draft.player.id}" }
            ) { draft ->
                val playerId = draft.player.id
                ManualBatterCard(
                    draft = draft,
                    onUpdate = { updated ->
                        val targetIdx = batterDrafts.indexOfFirst { it.player.id == playerId }
                        if (targetIdx >= 0) batterDrafts[targetIdx] = updated
                    },
                    onRemove = {
                        val targetIdx = batterDrafts.indexOfFirst { it.player.id == playerId }
                        if (targetIdx >= 0) batterDrafts.removeAt(targetIdx)
                    }
                )
            }

            // 個人投球成績（任意）
            item(key = "pitchers_header") {
                SectionLabel(
                    title = "個人投球成績（任意・投球数含む）",
                    trailing = {
                        OutlinedButton(onClick = { pickerMode = "pitcher" }) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(AppSpacing.xs))
                            Text("投手を追加")
                        }
                    }
                )
            }

            items(
                items = pitcherDrafts,
                key = { draft -> "pitcher_${draft.player.id}" }
            ) { draft ->
                val playerId = draft.player.id
                ManualPitcherCard(
                    draft = draft,
                    onUpdate = { updated ->
                        val targetIdx = pitcherDrafts.indexOfFirst { it.player.id == playerId }
                        if (targetIdx >= 0) pitcherDrafts[targetIdx] = updated
                    },
                    onRemove = {
                        val targetIdx = pitcherDrafts.indexOfFirst { it.player.id == playerId }
                        if (targetIdx >= 0) pitcherDrafts.removeAt(targetIdx)
                    }
                )
            }

            item(key = "submit_button") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Button(
                        onClick = triggerSave,
                        enabled = !isSaving && isEditReady,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("この内容で登録する")
                    }
                }
            }
        }
    }

    pickerMode?.let { mode ->
        val existingIds = if (mode == "batter") {
            batterDrafts.map { it.player.id }.toSet()
        } else {
            pitcherDrafts.map { it.player.id }.toSet()
        }
        var showAllPlayersInPicker by remember(mode, selectedDivisionId) { mutableStateOf(false) }
        val baseCandidates = myPlayers.filter { it.id !in existingIds }
        val candidates = if (selectedDivisionId != null && !showAllPlayersInPicker) {
            SeasonLogic.filterPlayersByDivision(baseCandidates, selectedDivisionId)
        } else {
            baseCandidates
        }

        AppFormBottomSheet(
            title = if (mode == "batter") "打者を選択" else "投手を選択",
            onDismiss = { pickerMode = null },
            dismissText = "閉じる"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                if (selectedDivisionId != null) {
                    val divName = SeasonLogic.resolveDivisionName(selectedDivisionId, myTeamDivisions) ?: ""
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showAllPlayersInPicker) "全選手を表示中" else "部門「$divName」で絞り込み中",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { showAllPlayersInPicker = !showAllPlayersInPicker }) {
                            Text(if (showAllPlayersInPicker) "部門のみ" else "全員表示")
                        }
                    }
                }
                if (candidates.isEmpty()) {
                    Text(
                        text = "追加できる自チーム選手がいません。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    candidates.forEach { p ->
                        TextButton(
                            onClick = {
                                if (mode == "batter") {
                                    batterDrafts.add(BatterDraft(player = p))
                                } else {
                                    pitcherDrafts.add(PitcherDraft(player = p))
                                }
                                pickerMode = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = p.nameWithUniform,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (batterValidationIssues.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { batterValidationIssues = emptyList() },
            title = { Text("打席数の確認") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("以下の選手で打席数が安打・四死球・犠打・犠飛の合計を下回っています。")
                    batterValidationIssues.forEach { issue ->
                        Text(
                            text = "・${issue.playerName}: 打席 ${issue.currentPa}（最低 ${issue.requiredPa}）",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val corrected = autoCorrectManualBatterLines(batterDrafts.map { it.toLine() })
                        for (i in batterDrafts.indices) {
                            val line = corrected[i]
                            if (line.pa != (batterDrafts[i].pa.toIntOrNull() ?: 0)) {
                                batterDrafts[i] = batterDrafts[i].copy(pa = line.pa.toString())
                            }
                        }
                        batterValidationIssues = emptyList()
                        val normalizedDate = SeasonLogic.normalizeDateOrNull(date)
                        if (normalizedDate != null) {
                            continueSaveAfterBatterCheck(normalizedDate, corrected)
                        } else {
                            dateError = "試合日は YYYY-MM-DD 形式で正しい日付を入力してください"
                        }
                    }
                ) {
                    Text("打席数を自動補正して保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { batterValidationIssues = emptyList() }) {
                    Text("修正する")
                }
            }
        )
    }

    if (pitcherValidationIssues.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pitcherValidationIssues = emptyList() },
            title = { Text("投球成績の確認") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("以下の投手で自責点が失点を上回っています。")
                    pitcherValidationIssues.forEach { issue ->
                        Text(
                            text = "・${issue.playerName}: 自責点 ${issue.earnedRuns}（失点 ${issue.runsAllowed}）",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val correctedPitchers = autoCorrectManualPitcherLines(pitcherDrafts.map { it.toLine() })
                        for (i in pitcherDrafts.indices) {
                            val line = correctedPitchers[i]
                            val currentEr = pitcherDrafts[i].earnedRuns.trim().toIntOrNull()?.coerceAtLeast(0)
                            if (line.earnedRuns != currentEr) {
                                pitcherDrafts[i] = pitcherDrafts[i].copy(
                                    earnedRuns = line.earnedRuns?.toString() ?: ""
                                )
                            }
                        }
                        pitcherValidationIssues = emptyList()
                        val normalizedDate = SeasonLogic.normalizeDateOrNull(date)
                        if (normalizedDate != null) {
                            performSave(normalizedDate, batterDrafts.map { it.toLine() }, correctedPitchers)
                        } else {
                            dateError = "試合日は YYYY-MM-DD 形式で正しい日付を入力してください"
                        }
                    }
                ) {
                    Text("自責点を失点に合わせて保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { pitcherValidationIssues = emptyList() }) {
                    Text("修正する")
                }
            }
        )
    }

    if (showDiscardDialog) {
        UnsavedChangesDialog(
            onDiscard = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }
}

internal const val MAX_MANUAL_SCORE = 999
internal const val MAX_MANUAL_SCORE_DIGITS = 3

internal data class ManualBatterValidationIssue(
    val playerId: Long,
    val playerName: String,
    val currentPa: Int,
    val requiredPa: Long
)

private fun computeRequiredPaLong(line: ManualBatterLine): Long =
    line.walks.toLong() + line.hbp.toLong() + line.sacHits.toLong() +
        line.sacFlies.toLong() + line.hits.toLong() + line.strikeouts.toLong()

internal fun validateManualBatterLines(
    lines: List<ManualBatterLine>,
    playerNames: Map<Long, String> = emptyMap()
): List<ManualBatterValidationIssue> = lines.mapNotNull { line ->
    val requiredPa = computeRequiredPaLong(line)
    if (line.pa.toLong() < requiredPa) {
        ManualBatterValidationIssue(
            playerId = line.playerId,
            playerName = playerNames[line.playerId] ?: "選手#${line.playerId}",
            currentPa = line.pa,
            requiredPa = requiredPa
        )
    } else {
        null
    }
}

internal fun autoCorrectManualBatterLines(
    lines: List<ManualBatterLine>
): List<ManualBatterLine> = lines.map { line ->
    val requiredPa = computeRequiredPaLong(line)
    if (line.pa.toLong() < requiredPa) {
        line.copy(pa = requiredPa.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    } else {
        line
    }
}

internal data class ManualPitcherValidationIssue(
    val playerId: Long,
    val playerName: String,
    val runsAllowed: Int,
    val earnedRuns: Int
)

internal fun validateManualPitcherLines(
    lines: List<ManualPitcherLine>,
    playerNames: Map<Long, String> = emptyMap()
): List<ManualPitcherValidationIssue> = lines.mapNotNull { line ->
    val er = line.earnedRuns
    if (er != null && er > line.runsAllowed) {
        ManualPitcherValidationIssue(
            playerId = line.playerId,
            playerName = playerNames[line.playerId] ?: "選手#${line.playerId}",
            runsAllowed = line.runsAllowed,
            earnedRuns = er
        )
    } else {
        null
    }
}

internal fun autoCorrectManualPitcherLines(
    lines: List<ManualPitcherLine>
): List<ManualPitcherLine> = lines.map { line ->
    val er = line.earnedRuns
    if (er != null && er > line.runsAllowed) line.copy(earnedRuns = line.runsAllowed) else line
}

@Preview(showBackground = true)
@Composable
private fun ManualGameEntryPreview() {
    BaseballScoreSheetTheme {
        ManualGameEntryContent(
            myTeamName = "ベボマネ少年団",
            myPlayers = listOf(Player(1L, 1L, "山田 太郎", "やまだ", 10, "右投右打")),
            opponentTeams = listOf(Team(2L, "東小ベアーズ", "東小")),
            availableTournaments = listOf("春季大会", "練習試合"),
            availableLocations = listOf("中央小学校", "市民球場"),
            onSave = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
            onBack = {}
        )
    }
}
