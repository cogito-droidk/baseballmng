package com.example.baseballscoresheet.ui.stats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import com.example.baseballscoresheet.ui.components.UnsavedChangesDialog
import com.example.baseballscoresheet.ui.icons.outlined.DragHandle
import java.util.UUID

private data class BoardDraftSnapshot(
    val boardType: TournamentBoardType,
    val tournamentName: String,
    val title: String,
    val pointRule: PointRule,
    val bracketSize: Int,
    val seasonId: Long?,
    val teamIds: List<String>,
    val seedTeamIds: List<String>,
    val shortNames: Map<String, String>
)

/**
 * 大会表（リーグ星取表／トーナメント表）の新規作成・編集フルスクリーンダイアログ。
 * 本番の対戦相手マスタや大会マスタは一切書き換えない。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TournamentBoardCreateSheet(
    myTeam: Team,
    opponentTeams: List<Team>,
    savedTournaments: List<String>,
    onCreate: (TournamentBoard) -> Unit,
    onDismiss: () -> Unit,
    initialBoard: TournamentBoard? = null,
    seasons: List<TeamSeason> = emptyList(),
    defaultSeasonId: Long? = null
) {
    val isEditing = initialBoard != null
    var boardType by remember(initialBoard?.id) {
        mutableStateOf(initialBoard?.type ?: TournamentBoardType.LEAGUE)
    }
    var selectedSeasonId by remember(initialBoard?.id, defaultSeasonId) {
        mutableStateOf(if (initialBoard != null) initialBoard.seasonId else defaultSeasonId)
    }
    var tournamentName by androidx.compose.runtime.saveable.rememberSaveable(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateOf(initialBoard?.tournamentName ?: "")
    }
    var title by androidx.compose.runtime.saveable.rememberSaveable(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateOf(initialBoard?.title ?: "")
    }
    var isTitleManuallyEdited by androidx.compose.runtime.saveable.rememberSaveable(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateOf(initialBoard != null && initialBoard.title.isNotBlank() && initialBoard.title != initialBoard.tournamentName)
    }
    var pointRule by remember(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateOf(initialBoard?.pointRule ?: PointRule.WIN3_DRAW1_LOSS0)
    }
    var bracketSize by androidx.compose.runtime.saveable.rememberSaveable(initialBoard?.id, initialBoard?.updatedAt) {
        mutableIntStateOf(initialBoard?.bracketSize ?: 8)
    }
    var teamSearchQuery by androidx.compose.runtime.saveable.rememberSaveable(initialBoard?.id, initialBoard?.updatedAt) { mutableStateOf("") }
    var manualTeamName by androidx.compose.runtime.saveable.rememberSaveable(initialBoard?.id, initialBoard?.updatedAt) { mutableStateOf("") }
    var validationError by remember(initialBoard?.id, initialBoard?.updatedAt) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(initialBoard?.id, initialBoard?.updatedAt) { mutableStateOf(false) }

    val selectedMasterOpponentIds = remember(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateListOf<Long>().apply {
            initialBoard?.teams
                ?.filter { !it.isMyTeam && it.linkedTeamId != null }
                ?.mapNotNull { it.linkedTeamId }
                ?.let { addAll(it) }
        }
    }
    val manualTeams = remember(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateListOf<BoardTeam>().apply {
            initialBoard?.teams
                ?.filter { !it.isMyTeam && it.linkedTeamId == null }
                ?.let { addAll(it) }
        }
    }
    val shortNameOverrides = remember(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateOf<Map<String, String>>(
            initialBoard?.teams?.associate { it.id to it.shortName } ?: emptyMap()
        )
    }
    val seedTeamIds = remember(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateListOf<String>().apply {
            initialBoard?.seedTeamIds?.let { addAll(it) }
        }
    }
    val teamOrderIds = remember(initialBoard?.id, initialBoard?.updatedAt) {
        mutableStateListOf<String>().apply {
            initialBoard?.teams?.map { it.id }?.let { addAll(it) }
        }
    }

    val myBoardTeam = remember(myTeam) {
        BoardTeam(
            id = "my_${myTeam.id}",
            name = myTeam.name,
            shortName = myTeam.abbreviation.ifBlank { TournamentBoardHelpers.generateShortName(myTeam.name) },
            isMyTeam = true,
            linkedTeamId = myTeam.id
        )
    }

    val assembledTeams = remember(
        myBoardTeam,
        opponentTeams,
        selectedMasterOpponentIds.toList(),
        manualTeams.toList(),
        shortNameOverrides.value,
        teamOrderIds.toList()
    ) {
        val masterSelected = opponentTeams
            .filter { it.id in selectedMasterOpponentIds }
            .map { opp ->
                val id = "opp_${opp.id}"
                BoardTeam(
                    id = id,
                    name = opp.name,
                    shortName = shortNameOverrides.value[id]
                        ?: opp.abbreviation.ifBlank { TournamentBoardHelpers.generateShortName(opp.name) },
                    isMyTeam = false,
                    linkedTeamId = opp.id
                )
            }
        val manualResolved = manualTeams.map { t ->
            t.copy(shortName = shortNameOverrides.value[t.id] ?: t.shortName)
        }
        val base = listOf(myBoardTeam.copy(shortName = shortNameOverrides.value[myBoardTeam.id] ?: myBoardTeam.shortName)) +
            masterSelected + manualResolved
        val orderMap = teamOrderIds.withIndex().associate { (idx, id) -> id to idx }
        base.sortedWith(compareBy { orderMap[it.id] ?: Int.MAX_VALUE })
    }

    val moveTeamToIndex: (String, Int) -> Unit = { teamId, targetIdx ->
        val currentOrder = assembledTeams.map { it.id }.toMutableList()
        val fromIdx = currentOrder.indexOf(teamId)
        if (fromIdx >= 0 && targetIdx in currentOrder.indices && fromIdx != targetIdx) {
            val moved = currentOrder.removeAt(fromIdx)
            currentOrder.add(targetIdx, moved)
            teamOrderIds.clear()
            teamOrderIds.addAll(currentOrder)
        }
    }

    val moveTeam: (String, Int) -> Unit = { teamId, delta ->
        val idx = assembledTeams.indexOfFirst { it.id == teamId }
        if (idx >= 0) {
            moveTeamToIndex(teamId, idx + delta)
        }
    }

    val bracketPreviewMatches = remember(boardType, assembledTeams, bracketSize, seedTeamIds.toList()) {
        if (boardType == TournamentBoardType.BRACKET && assembledTeams.size in 2..bracketSize) {
            val validSeeds = seedTeamIds.filter { id -> assembledTeams.any { it.id == id } }
                .take(bracketSize / 2)
            TournamentBracketLogic.buildInitialBracketMatches(
                teams = assembledTeams,
                bracketSize = bracketSize,
                seedTeamIds = validSeeds
            ).filter { it.round == 1 }
        } else {
            emptyList()
        }
    }

    val filteredOpponents = remember(opponentTeams, teamSearchQuery) {
        val q = teamSearchQuery.trim()
        if (q.isEmpty()) opponentTeams else opponentTeams.filter { it.name.contains(q, ignoreCase = true) }
    }

    val currentSnapshot = BoardDraftSnapshot(
        boardType = boardType,
        tournamentName = tournamentName,
        title = title,
        pointRule = pointRule,
        bracketSize = bracketSize,
        seasonId = selectedSeasonId,
        teamIds = assembledTeams.map { it.id },
        seedTeamIds = seedTeamIds.filter { id -> assembledTeams.any { it.id == id } },
        shortNames = assembledTeams.associate { it.id to it.shortName }
    )
    val initialSnapshot = remember(initialBoard?.id) { currentSnapshot }
    val hasUnsavedChanges = currentSnapshot != initialSnapshot
    var showDiscardConfirm by remember(initialBoard?.id) { mutableStateOf(false) }

    val requestDismiss: () -> Unit = {
        if (hasUnsavedChanges) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    val showValidationError: (String) -> Unit = { message ->
        validationError = message
        AppToast.error(message)
    }

    val handleSave: () -> Unit = save@{
        if (isSubmitting) return@save
        if (assembledTeams.size < 2) {
            showValidationError("参加チームを2チーム以上登録してください。")
            return@save
        }
        if (boardType == TournamentBoardType.BRACKET && assembledTeams.size > bracketSize) {
            showValidationError("山組サイズ（$bracketSize）を超えています。サイズを大きくしてください。")
            return@save
        }
        val validSeedCount = seedTeamIds.count { id -> assembledTeams.any { it.id == id } }
        if (boardType == TournamentBoardType.BRACKET && validSeedCount > bracketSize / 2) {
            showValidationError("シード指定は${bracketSize / 2}チーム以下にしてください（現在: ${validSeedCount}チーム）。")
            return@save
        }
        val effectiveTournament = tournamentName.trim()
        val effectiveTitle = title.trim().ifEmpty {
            effectiveTournament.ifEmpty { "${boardType.label}" }
        }
        val savedBracketSize = if (boardType == TournamentBoardType.BRACKET) {
            TournamentBracketLogic.effectiveBracketSize(assembledTeams.size, bracketSize)
        } else {
            bracketSize
        }
        val freshMatches = if (boardType == TournamentBoardType.LEAGUE) {
            TournamentBoardHelpers.buildLeagueMatches(assembledTeams)
        } else {
            TournamentBracketLogic.buildInitialBracketMatches(
                teams = assembledTeams,
                bracketSize = savedBracketSize,
                seedTeamIds = seedTeamIds.toList()
            )
        }
        val baseBoard = TournamentBoard(
            id = initialBoard?.id ?: UUID.randomUUID().toString(),
            title = effectiveTitle,
            tournamentName = effectiveTournament,
            type = boardType,
            pointRule = pointRule,
            bracketSize = savedBracketSize,
            teams = assembledTeams.map { t ->
                val customShort = shortNameOverrides.value[t.id]?.trim().orEmpty()
                t.copy(shortName = customShort.ifBlank { TournamentBoardHelpers.generateShortName(t.name) })
            },
            seedTeamIds = seedTeamIds.filter { id -> assembledTeams.any { it.id == id } },
            matches = freshMatches,
            updatedAt = System.currentTimeMillis(),
            seasonId = selectedSeasonId
        )
        val finalBoard = if (initialBoard != null && initialBoard.type == boardType) {
            if (boardType == TournamentBoardType.BRACKET) {
                var currentBoard = baseBoard
                val rounds = currentBoard.matches.map { it.round }.distinct().sorted()
                for (round in rounds) {
                    val prevByPair = initialBoard.matches
                        .filter { it.round == round && it.isPlayed && it.teamAId != null && it.teamBId != null }
                        .associateBy { setOf(it.teamAId, it.teamBId) }
                    val updatedRoundMatches = currentBoard.matches.map { fm ->
                        if (fm.round != round || fm.teamAId == null || fm.teamBId == null) return@map fm
                        val prev = prevByPair[setOf(fm.teamAId, fm.teamBId)] ?: return@map fm
                        val sameOrder = prev.teamAId == fm.teamAId && prev.teamBId == fm.teamBId
                        fm.copy(
                            scoreA = if (sameOrder) prev.scoreA else prev.scoreB,
                            scoreB = if (sameOrder) prev.scoreB else prev.scoreA,
                            status = when {
                                sameOrder -> prev.status
                                prev.status == BoardMatchStatus.FORFEIT_A -> BoardMatchStatus.FORFEIT_B
                                prev.status == BoardMatchStatus.FORFEIT_B -> BoardMatchStatus.FORFEIT_A
                                else -> prev.status
                            },
                            linkedGameId = prev.linkedGameId
                        )
                    }
                    currentBoard = TournamentBracketLogic.propagateBracketResults(
                        currentBoard.copy(matches = updatedRoundMatches)
                    )
                }
                currentBoard
            } else {
                val existingByPair = initialBoard.matches
                    .filter { it.isPlayed && it.teamAId != null && it.teamBId != null }
                    .associateBy { setOf(it.teamAId, it.teamBId) }
                val mergedLeagueMatches = freshMatches.map { fm ->
                    val pairKey = if (fm.teamAId != null && fm.teamBId != null) setOf(fm.teamAId, fm.teamBId) else null
                    val prev = pairKey?.let { existingByPair[it] } ?: return@map fm
                    val sameOrder = prev.teamAId == fm.teamAId && prev.teamBId == fm.teamBId
                    fm.copy(
                        scoreA = if (sameOrder) prev.scoreA else prev.scoreB,
                        scoreB = if (sameOrder) prev.scoreB else prev.scoreA,
                        status = when {
                            sameOrder -> prev.status
                            prev.status == BoardMatchStatus.FORFEIT_A -> BoardMatchStatus.FORFEIT_B
                            prev.status == BoardMatchStatus.FORFEIT_B -> BoardMatchStatus.FORFEIT_A
                            else -> prev.status
                        },
                        linkedGameId = prev.linkedGameId
                    )
                }
                baseBoard.copy(matches = mergedLeagueMatches)
            }
        } else {
            if (baseBoard.type == TournamentBoardType.BRACKET) {
                TournamentBracketLogic.propagateBracketResults(baseBoard)
            } else {
                baseBoard
            }
        }
        isSubmitting = true
        onCreate(finalBoard)
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(enabled = true) {
            requestDismiss()
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isEditing) "大会表を編集" else "大会表を作成",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = requestDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "閉じる")
                        }
                    },
                    actions = {
                        TextButton(onClick = handleSave) {
                            Text(if (isEditing) "保存" else "作成", fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
            }
        ) { innerPadding ->
            val scrollState = rememberScrollState()
            LaunchedEffect(validationError) {
                if (validationError != null) {
                    scrollState.animateScrollTo(0)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
            validationError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
            // 形式切替
            Text("形式", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                TournamentBoardType.entries.forEach { t ->
                    FilterChip(
                        selected = boardType == t,
                        enabled = !isEditing || boardType == t,
                        onClick = { boardType = t; validationError = null },
                        label = { Text(t.label) }
                    )
                }
            }

            // 年度設定（成績画面の年度フィルタと連動）
            if (seasons.isNotEmpty()) {
                Text("年度（任意）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedSeasonId == null,
                        onClick = { selectedSeasonId = null },
                        label = { Text("年度指定なし", maxLines = 1) }
                    )
                    seasons.forEach { season ->
                        FilterChip(
                            selected = selectedSeasonId == season.id,
                            onClick = { selectedSeasonId = season.id },
                            label = { Text(season.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            // 大会名（大会マスタ #50 から選択＋手入力可）
            Text("大会名（任意・マスタ一致で自動反映）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            if (savedTournaments.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    savedTournaments.distinct().forEach { name ->
                        FilterChip(
                            selected = tournamentName == name,
                            onClick = {
                                val nextTournament = if (tournamentName == name) "" else name
                                tournamentName = nextTournament
                                if (!isTitleManuallyEdited) {
                                    title = nextTournament
                                }
                            },
                            label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = tournamentName,
                onValueChange = { next ->
                    tournamentName = next
                    if (!isTitleManuallyEdited) {
                        title = next
                    }
                },
                label = { Text("大会名（手入力可）") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = title,
                onValueChange = { next ->
                    title = next
                    isTitleManuallyEdited = next.isNotBlank()
                },
                label = { Text("表示タイトル（空欄なら大会名を使用）") },
                singleLine = true,
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )

            // 形式別設定
            if (boardType == TournamentBoardType.LEAGUE) {
                Text("勝点ルール", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PointRule.entries.forEach { rule ->
                        FilterChip(
                            selected = pointRule == rule,
                            onClick = { pointRule = rule },
                            label = { Text(rule.label) }
                        )
                    }
                }
            } else {
                Text("山組サイズ（2〜64チーム）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            bracketSize = (bracketSize - 4).coerceAtLeast(TournamentBracketLogic.MIN_BRACKET_SIZE)
                            validationError = null
                        },
                        enabled = bracketSize > TournamentBracketLogic.MIN_BRACKET_SIZE,
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("-4") }
                    OutlinedButton(
                        onClick = {
                            bracketSize = (bracketSize - 1).coerceAtLeast(TournamentBracketLogic.MIN_BRACKET_SIZE)
                            validationError = null
                        },
                        enabled = bracketSize > TournamentBracketLogic.MIN_BRACKET_SIZE,
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("-1") }
                    Text(
                        text = "${bracketSize}チーム",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = AppSpacing.xs)
                    )
                    val effectivePreviewSize = TournamentBracketLogic.effectiveBracketSize(
                        assembledTeams.size,
                        bracketSize
                    )
                    if (effectivePreviewSize != bracketSize) {
                        Text(
                            text = "実枠:${effectivePreviewSize}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            bracketSize = (bracketSize + 1).coerceAtMost(TournamentBracketLogic.MAX_BRACKET_SIZE)
                            validationError = null
                        },
                        enabled = bracketSize < TournamentBracketLogic.MAX_BRACKET_SIZE,
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("+1") }
                    OutlinedButton(
                        onClick = {
                            bracketSize = (bracketSize + 4).coerceAtMost(TournamentBracketLogic.MAX_BRACKET_SIZE)
                            validationError = null
                        },
                        enabled = bracketSize < TournamentBracketLogic.MAX_BRACKET_SIZE,
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("+4") }
                }
                if (bracketSize in 33..TournamentBracketLogic.MAX_BRACKET_SIZE) {
                    Text(
                        text = "大規模表示（横スクロール広め）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider()

            // 参加チーム登録
            Text(
                text = "参加チーム（${assembledTeams.size}チーム）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "自チーム（${myTeam.name}）は先頭に自動登録されます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 検索バー＋絞り込み
            OutlinedTextField(
                value = teamSearchQuery,
                onValueChange = { teamSearchQuery = it },
                label = { Text("登録済みチームを検索") },
                singleLine = true,
                shape = AppInputFieldShape,
                trailingIcon = {
                    if (teamSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { teamSearchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "検索クリア")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (filteredOpponents.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    filteredOpponents.forEach { opp ->
                        val selected = opp.id in selectedMasterOpponentIds
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected) {
                                    selectedMasterOpponentIds.remove(opp.id)
                                } else {
                                    selectedMasterOpponentIds.add(opp.id)
                                }
                                validationError = null
                            },
                            label = { Text(opp.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            } else if (teamSearchQuery.isNotBlank()) {
                val queryTrimmed = teamSearchQuery.trim()
                OutlinedButton(
                    onClick = {
                        val normNew = TournamentBoardHelpers.normalizeName(queryTrimmed)
                        val existingNormNames = (manualTeams.map { it.name } + opponentTeams.filter { it.id in selectedMasterOpponentIds }.map { it.name } + listOf(myTeam.name))
                            .map { TournamentBoardHelpers.normalizeName(it) }
                            .toSet()
                        val totalTeamCount = 1 + selectedMasterOpponentIds.size + manualTeams.size
                        when {
                            normNew.isEmpty() -> showValidationError("チーム名を入力してください")
                            normNew in existingNormNames -> showValidationError("同じ名前のチームが既に追加されています")
                            boardType == TournamentBoardType.BRACKET && totalTeamCount >= TournamentBracketLogic.MAX_BRACKET_SIZE ->
                                showValidationError("トーナメント表は最大${TournamentBracketLogic.MAX_BRACKET_SIZE}チームまでです")
                            else -> {
                                manualTeams.add(
                                    BoardTeam(
                                        id = "manual_${UUID.randomUUID().toString().take(8)}",
                                        name = queryTrimmed,
                                        shortName = TournamentBoardHelpers.generateShortName(queryTrimmed),
                                        isMyTeam = false
                                    )
                                )
                                teamSearchQuery = ""
                                validationError = null
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("「$queryTrimmed」を新規チームとして追加")
                }
            }

            // 手入力チーム追加（本番マスタは変更しない）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = manualTeamName,
                    onValueChange = { manualTeamName = it },
                    label = { Text("未対戦チームを手入力") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = manualTeamName.trim()
                        val normNew = TournamentBoardHelpers.normalizeName(trimmed)
                        val existingNormNames = (manualTeams.map { it.name } + opponentTeams.filter { it.id in selectedMasterOpponentIds }.map { it.name } + listOf(myTeam.name))
                            .map { TournamentBoardHelpers.normalizeName(it) }
                            .toSet()
                        val totalTeamCount = 1 + selectedMasterOpponentIds.size + manualTeams.size
                        when {
                            normNew.isEmpty() -> showValidationError("チーム名を入力してください")
                            normNew in existingNormNames -> showValidationError("同じ名前のチームが既に追加されています")
                            boardType == TournamentBoardType.BRACKET && totalTeamCount >= TournamentBracketLogic.MAX_BRACKET_SIZE ->
                                showValidationError("トーナメント表は最大${TournamentBracketLogic.MAX_BRACKET_SIZE}チームまでです")
                            else -> {
                                manualTeams.add(
                                    BoardTeam(
                                        id = "manual_${UUID.randomUUID().toString().take(8)}",
                                        name = trimmed,
                                        shortName = TournamentBoardHelpers.generateShortName(trimmed),
                                        isMyTeam = false
                                    )
                                )
                                manualTeamName = ""
                                validationError = null
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("追加")
                }
            }

            // 略称編集・シード設定・並び替え（打順変更 BattingOrderList と同一の固定スロット＋リアルタイム入替）
            if (assembledTeams.isNotEmpty()) {
                var draggedSlot by remember { mutableStateOf<Int?>(null) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }
                var rowHeightPx by remember { mutableFloatStateOf(110f) }
                val latestTeams = rememberUpdatedState(assembledTeams)
                val latestMoveTeamToIndex = rememberUpdatedState(moveTeamToIndex)

                LaunchedEffect(boardType, assembledTeams.size) {
                    if (boardType != TournamentBoardType.BRACKET || (draggedSlot != null && draggedSlot !in assembledTeams.indices)) {
                        draggedSlot = null
                        dragOffsetY = 0f
                    }
                }

                // トーナメント表示用：シードは単独グループ、非シードは順番に2チームペア見出しを割り当て
                val bracketSlotHeaders: Map<Int, Pair<String, Boolean>> = remember(boardType, assembledTeams, seedTeamIds.toList()) {
                    if (boardType != TournamentBoardType.BRACKET) {
                        emptyMap()
                    } else {
                        val headers = mutableMapOf<Int, Pair<String, Boolean>>()
                        val nonSeedSlots = assembledTeams.indices.filter { assembledTeams[it].id !in seedTeamIds }
                        var matchNum = 1
                        var cursor = 0
                        while (cursor < nonSeedSlots.size) {
                            val slotA = nonSeedSlots[cursor]
                            val slotB = nonSeedSlots.getOrNull(cursor + 1)
                            val nameA = assembledTeams[slotA].shortName
                            val label = if (slotB != null) {
                                "第${matchNum}試合：$nameA vs ${assembledTeams[slotB].shortName}"
                            } else {
                                "第${matchNum}試合：$nameA（相手未定）"
                            }
                            headers[slotA] = label to false
                            if (slotB != null && slotB > slotA + 1) {
                                headers[slotB] = "第${matchNum}試合（対戦相手：$nameA）" to false
                            }
                            matchNum += 1
                            cursor += 2
                        }
                        assembledTeams.forEachIndexed { idx, t ->
                            if (t.id in seedTeamIds) {
                                headers[idx] = "シード（1回戦免除・2回戦から）" to true
                            }
                        }
                        headers
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (boardType == TournamentBoardType.BRACKET) {
                            "対戦ペア・並び順・略称（上から順に対戦）"
                        } else {
                            "略称（ヘッダ表示用・2〜4文字）"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (boardType == TournamentBoardType.BRACKET) {
                        Text(
                            text = "ハンドルをドラッグまたは↑↓で入れ替え。「シード」ONのチームは単独枠（1回戦免除・2回戦から登場）になります。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    for (slotIdx in 0 until assembledTeams.size) {
                        val team = assembledTeams[slotIdx]
                        val isDragging = boardType == TournamentBoardType.BRACKET && draggedSlot == slotIdx
                        val isSeed = team.id in seedTeamIds
                        val headerEntry = bracketSlotHeaders[slotIdx]

                        if (headerEntry != null) {
                            val (pairHeaderLabel, isSeedHeader) = headerEntry
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (slotIdx > 0) 6.dp else 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSeedHeader) {
                                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    }
                                ) {
                                    Text(
                                        text = pairHeaderLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSeedHeader) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.weight(1f))
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDragging) {
                                MaterialTheme.colorScheme.surface
                            } else if (isSeed && boardType == TournamentBoardType.BRACKET) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isDragging) 2.5.dp else 1.dp,
                                color = when {
                                    isDragging -> MaterialTheme.colorScheme.primary
                                    isSeed && boardType == TournamentBoardType.BRACKET -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                        shadowElevation = 14f
                                    }
                                }
                                .onSizeChanged { size ->
                                    if (size.height > 0) rowHeightPx = size.height.toFloat()
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // 1段目：ハンドル ＋ ↑↓ ＋ 番号 ＋ チーム名 ＋ 解除ボタン
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (boardType == TournamentBoardType.BRACKET) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 24.dp, height = 28.dp)
                                                .pointerInput(boardType, assembledTeams.size) {
                                                    var currentIdx = slotIdx
                                                    try {
                                                        detectDragGestures(
                                                            onDragStart = {
                                                                currentIdx = slotIdx
                                                                draggedSlot = currentIdx
                                                                dragOffsetY = 0f
                                                            },
                                                            onDragEnd = {
                                                                draggedSlot = null
                                                                dragOffsetY = 0f
                                                            },
                                                            onDragCancel = {
                                                                draggedSlot = null
                                                                dragOffsetY = 0f
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                dragOffsetY += dragAmount.y
                                                                val stepPx = (rowHeightPx + 8f).coerceAtLeast(64f)
                                                                val threshold = stepPx * 0.55f
                                                                val teamsSnapshot = latestTeams.value
                                                                if (dragOffsetY > threshold && currentIdx < teamsSnapshot.lastIndex) {
                                                                    latestMoveTeamToIndex.value(teamsSnapshot[currentIdx].id, currentIdx + 1)
                                                                    currentIdx += 1
                                                                    draggedSlot = currentIdx
                                                                    dragOffsetY -= stepPx
                                                                } else if (dragOffsetY < -threshold && currentIdx > 0) {
                                                                    latestMoveTeamToIndex.value(teamsSnapshot[currentIdx].id, currentIdx - 1)
                                                                    currentIdx -= 1
                                                                    draggedSlot = currentIdx
                                                                    dragOffsetY += stepPx
                                                                }
                                                            }
                                                        )
                                                    } finally {
                                                        if (draggedSlot == currentIdx) {
                                                            draggedSlot = null
                                                            dragOffsetY = 0f
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DragHandle,
                                                contentDescription = "ドラッグして並び替え",
                                                modifier = Modifier.size(18.dp),
                                                tint = if (isDragging) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        Column(
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(20.dp)
                                        ) {
                                            IconButton(
                                                onClick = { moveTeam(team.id, -1) },
                                                enabled = slotIdx > 0,
                                                modifier = Modifier.size(16.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.KeyboardArrowUp,
                                                    contentDescription = "上へ",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { moveTeam(team.id, 1) },
                                                enabled = slotIdx < assembledTeams.lastIndex,
                                                modifier = Modifier.size(16.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                                    contentDescription = "下へ",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${slotIdx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.widthIn(min = 14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (team.isMyTeam) "${team.name}（自）" else team.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!team.isMyTeam) {
                                        IconButton(
                                            onClick = {
                                                if (team.linkedTeamId != null) {
                                                    selectedMasterOpponentIds.remove(team.linkedTeamId)
                                                } else {
                                                    manualTeams.removeAll { it.id == team.id }
                                                }
                                                seedTeamIds.remove(team.id)
                                                teamOrderIds.remove(team.id)
                                                validationError = null
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "${team.name}を外す",
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // 2段目：シードトグルチップ ＋ スリムな略称入力欄
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (boardType == TournamentBoardType.BRACKET) {
                                        FilterChip(
                                            selected = isSeed,
                                            onClick = {
                                                if (isSeed) {
                                                    seedTeamIds.remove(team.id)
                                                } else {
                                                    seedTeamIds.add(team.id)
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = if (isSeed) "1回戦免除" else "シード",
                                                    fontSize = 10.sp,
                                                    maxLines = 1
                                                )
                                            },
                                            modifier = Modifier.height(28.dp)
                                        )
                                        if (isSeed) {
                                            Text(
                                                text = "2回戦から登場",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    OutlinedTextField(
                                        value = shortNameOverrides.value[team.id] ?: team.shortName,
                                        onValueChange = { v ->
                                            shortNameOverrides.value = shortNameOverrides.value + (team.id to v.take(4))
                                        },
                                        label = { Text("略称", fontSize = 10.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        shape = AppInputFieldShape,
                                        modifier = Modifier
                                            .widthIn(min = 100.dp)
                                            .width(108.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // トーナメント1回戦組み合わせプレビュー
            if (boardType == TournamentBoardType.BRACKET && assembledTeams.size > bracketSize) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "山組サイズ（${bracketSize}チーム）に対して登録チームが${assembledTeams.size}チームあります（${assembledTeams.size - bracketSize}チーム超過）。チームを外すか山組サイズを大きくしてください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (boardType == TournamentBoardType.BRACKET && bracketPreviewMatches.isNotEmpty()) {
                val teamById = assembledTeams.associateBy { it.id }
                val effectiveSize = TournamentBracketLogic.effectiveBracketSize(assembledTeams.size, bracketSize)
                val totalByes = (effectiveSize - assembledTeams.size).coerceAtLeast(0)
                val manualSeedSet = seedTeamIds.toSet()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "1回戦の組み合わせプレビュー",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (totalByes > 0) {
                            Text(
                                text = "${effectiveSize}枠 − ${assembledTeams.size}チーム ＝ ${totalByes}枠が1回戦免除（シード指定以外は自動割当）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        bracketPreviewMatches.forEachIndexed { i, m ->
                            val a = m.teamAId?.let { teamById[it] }
                            val b = m.teamBId?.let { teamById[it] }
                            val label = when {
                                a != null && b != null -> "第${i + 1}試合：${a.name} vs ${b.name}"
                                a != null -> {
                                    val byeTag = if (a.id in manualSeedSet) "シード免除" else "不戦勝・自動免除"
                                    "第${i + 1}試合：${a.name}（$byeTag）"
                                }
                                b != null -> {
                                    val byeTag = if (b.id in manualSeedSet) "シード免除" else "不戦勝・自動免除"
                                    "第${i + 1}試合：${b.name}（$byeTag）"
                                }
                                else -> "第${i + 1}試合：未定"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            }
        }

        if (showDiscardConfirm) {
            UnsavedChangesDialog(
                onDiscard = {
                    showDiscardConfirm = false
                    onDismiss()
                },
                onDismiss = { showDiscardConfirm = false }
            )
        }
    }
}

/**
 * リーグ星取表マス／トーナメント試合枠タップで開く共通の試合結果登録・紐づけボトムシート。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoardMatchResultSheet(
    board: TournamentBoard,
    match: BoardMatchResult,
    gameCandidates: List<BoardGameCandidate>,
    onSave: (BoardMatchResult) -> Unit,
    onDismiss: () -> Unit
) {
    val teamA = board.teamById(match.teamAId)
    val teamB = board.teamById(match.teamBId)
    val nameA = teamA?.name ?: "未定"
    val nameB = teamB?.name ?: "未定"

    var status by remember(match.id) { mutableStateOf(match.status) }
    var isLotteryWin by remember(match.id) {
        mutableStateOf(
            (match.status == BoardMatchStatus.FORFEIT_A || match.status == BoardMatchStatus.FORFEIT_B) &&
                match.scoreA != null && match.scoreB != null
        )
    }
    var scoreA by remember(match.id) { mutableIntStateOf(match.scoreA ?: 0) }
    var scoreB by remember(match.id) { mutableIntStateOf(match.scoreB ?: 0) }
    var linkedGameId by remember(match.id) { mutableStateOf(match.linkedGameId) }
    var showResetConfirm by remember(match.id) { mutableStateOf(false) }

    val matchingCandidates = remember(board.tournamentName, teamA, teamB, gameCandidates) {
        TournamentBoardHelpers.matchCandidatesForPair(
            boardTournamentName = board.tournamentName,
            teamA = teamA,
            teamB = teamB,
            allCandidates = gameCandidates
        )
    }

    if (showResetConfirm) {
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "試合結果をリセットしますか？",
                message = "「$nameA vs $nameB」を未消化状態に戻します。",
                confirmLabel = "リセット"
            ),
            onConfirm = {
                showResetConfirm = false
                onSave(
                    match.copy(
                        scoreA = null,
                        scoreB = null,
                        status = BoardMatchStatus.UNPLAYED,
                        linkedGameId = null
                    )
                )
            },
            onDismiss = { showResetConfirm = false }
        )
    }

    AppFormBottomSheet(
        title = "$nameA vs $nameB",
        onDismiss = onDismiss,
        dismissText = "閉じる",
        confirmText = "保存",
        onConfirm = {
            val saved = when (status) {
                BoardMatchStatus.UNPLAYED -> match.copy(
                    scoreA = null,
                    scoreB = null,
                    status = BoardMatchStatus.UNPLAYED,
                    linkedGameId = null
                )
                BoardMatchStatus.FINAL -> match.copy(
                    scoreA = scoreA,
                    scoreB = scoreB,
                    status = BoardMatchStatus.FINAL,
                    linkedGameId = linkedGameId
                )
                BoardMatchStatus.FORFEIT_A, BoardMatchStatus.FORFEIT_B -> if (isLotteryWin) {
                    match.copy(
                        scoreA = scoreA,
                        scoreB = scoreB,
                        status = status,
                        linkedGameId = linkedGameId
                    )
                } else {
                    match.copy(
                        scoreA = null,
                        scoreB = null,
                        status = status,
                        linkedGameId = null
                    )
                }
            }
            onSave(saved)
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            // 自チーム試合の1タップ紐づけ
            if (matchingCandidates.isNotEmpty()) {
                Text(
                    text = "登録済み試合から1タップ紐づけ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                matchingCandidates.take(5).forEach { cand ->
                    val isLinked = linkedGameId == cand.gameId
                    Surface(
                        onClick = {
                            linkedGameId = cand.gameId
                            val aIsMy = teamA?.isMyTeam == true
                            val nextStatus = TournamentBoardHelpers.resolveBoardMatchStatusForCandidate(cand, aIsMy)
                            status = nextStatus
                            isLotteryWin = nextStatus == BoardMatchStatus.FORFEIT_A ||
                                nextStatus == BoardMatchStatus.FORFEIT_B
                            if (aIsMy) {
                                scoreA = cand.myScore
                                scoreB = cand.opponentScore
                            } else {
                                scoreA = cand.opponentScore
                                scoreB = cand.myScore
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isLinked) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isLinked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${cand.date} vs ${cand.opponentName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cand.tournamentName.isNotBlank()) {
                                    Text(
                                        text = cand.tournamentName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = if (isLinked) "紐づけ中 ${cand.myScore}-${cand.opponentScore}" else "${cand.myScore}-${cand.opponentScore}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                HorizontalDivider()
            }

            // 状態切替チップ
            Text("結果種別", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = status == BoardMatchStatus.FINAL,
                    onClick = { status = BoardMatchStatus.FINAL; isLotteryWin = false },
                    label = { Text("通常スコア") }
                )
                FilterChip(
                    selected = status == BoardMatchStatus.FORFEIT_A && !isLotteryWin,
                    onClick = { status = BoardMatchStatus.FORFEIT_A; isLotteryWin = false; linkedGameId = null },
                    label = { Text("${teamA?.shortName ?: "A"} 不戦勝") }
                )
                FilterChip(
                    selected = status == BoardMatchStatus.FORFEIT_B && !isLotteryWin,
                    onClick = { status = BoardMatchStatus.FORFEIT_B; isLotteryWin = false; linkedGameId = null },
                    label = { Text("${teamB?.shortName ?: "B"} 不戦勝") }
                )
                FilterChip(
                    selected = status == BoardMatchStatus.UNPLAYED,
                    onClick = { status = BoardMatchStatus.UNPLAYED; isLotteryWin = false; linkedGameId = null },
                    label = { Text("未消化") }
                )
            }

            // 得点手入力（共通 NumberStepperRow 使用）
            if (status == BoardMatchStatus.FINAL || isLotteryWin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = nameA,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    NumberStepperRow(
                        valueText = "${scoreA}点",
                        canDecrement = scoreA > 0,
                        canIncrement = scoreA < 99,
                        onDecrement = { scoreA = (scoreA - 1).coerceAtLeast(0); linkedGameId = null },
                        onIncrement = { scoreA = (scoreA + 1).coerceAtMost(99); linkedGameId = null }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = nameB,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    NumberStepperRow(
                        valueText = "${scoreB}点",
                        canDecrement = scoreB > 0,
                        canIncrement = scoreB < 99,
                        onDecrement = { scoreB = (scoreB - 1).coerceAtLeast(0); linkedGameId = null },
                        onIncrement = { scoreB = (scoreB + 1).coerceAtMost(99); linkedGameId = null }
                    )
                }
                if (board.type == TournamentBoardType.BRACKET && (scoreA == scoreB || isLotteryWin)) {
                    Text(
                        text = "同点時の勝者（抽選勝ち）を選択できます",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = status == BoardMatchStatus.FORFEIT_A && isLotteryWin,
                            onClick = { status = BoardMatchStatus.FORFEIT_A; isLotteryWin = true },
                            label = { Text("${teamA?.shortName ?: "A"} 抽選勝ち") }
                        )
                        FilterChip(
                            selected = status == BoardMatchStatus.FORFEIT_B && isLotteryWin,
                            onClick = { status = BoardMatchStatus.FORFEIT_B; isLotteryWin = true },
                            label = { Text("${teamB?.shortName ?: "B"} 抽選勝ち") }
                        )
                    }
                }
            }

            if (match.isPlayed) {
                TextButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("結果をリセット", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
