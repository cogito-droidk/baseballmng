package com.example.baseballscoresheet.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.components.NumberStepperRow
import java.util.UUID

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import com.example.baseballscoresheet.ui.icons.outlined.DragHandle

/**
 * 大会表（リーグ星取表／トーナメント表）の新規作成・編集ボトムシート。
 * 本番の対戦相手マスタや大会マスタは一切書き換えない。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TournamentBoardCreateSheet(
    myTeam: Team,
    opponentTeams: List<Team>,
    savedTournaments: List<String>,
    onCreate: (TournamentBoard) -> Unit,
    onDismiss: () -> Unit,
    initialBoard: TournamentBoard? = null
) {
    val isEditing = initialBoard != null
    var boardType by remember(initialBoard?.id) {
        mutableStateOf(initialBoard?.type ?: TournamentBoardType.LEAGUE)
    }
    var tournamentName by remember(initialBoard?.id) {
        mutableStateOf(initialBoard?.tournamentName ?: "")
    }
    var title by remember(initialBoard?.id) {
        mutableStateOf(initialBoard?.title ?: "")
    }
    var isTitleManuallyEdited by remember(initialBoard?.id) {
        mutableStateOf(initialBoard != null && initialBoard.title.isNotBlank() && initialBoard.title != initialBoard.tournamentName)
    }
    var pointRule by remember(initialBoard?.id) {
        mutableStateOf(initialBoard?.pointRule ?: PointRule.WIN3_DRAW1_LOSS0)
    }
    var bracketSize by remember(initialBoard?.id) {
        mutableIntStateOf(initialBoard?.bracketSize ?: 8)
    }
    var teamSearchQuery by remember { mutableStateOf("") }
    var manualTeamName by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedMasterOpponentIds = remember(initialBoard?.id) {
        mutableStateListOf<Long>().apply {
            initialBoard?.teams
                ?.filter { !it.isMyTeam && it.linkedTeamId != null }
                ?.mapNotNull { it.linkedTeamId }
                ?.let { addAll(it) }
        }
    }
    val manualTeams = remember(initialBoard?.id) {
        mutableStateListOf<BoardTeam>().apply {
            initialBoard?.teams
                ?.filter { !it.isMyTeam && it.linkedTeamId == null }
                ?.let { addAll(it) }
        }
    }
    val shortNameOverrides = remember(initialBoard?.id) {
        mutableStateOf<Map<String, String>>(
            initialBoard?.teams?.associate { it.id to it.shortName } ?: emptyMap()
        )
    }
    val seedTeamIds = remember(initialBoard?.id) {
        mutableStateListOf<String>().apply {
            initialBoard?.seedTeamIds?.let { addAll(it) }
        }
    }
    val teamOrderIds = remember(initialBoard?.id) {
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

    val moveTeam: (String, Int) -> Unit = { teamId, delta ->
        val currentOrder = assembledTeams.map { it.id }.toMutableList()
        val idx = currentOrder.indexOf(teamId)
        val targetIdx = idx + delta
        if (idx >= 0 && targetIdx in currentOrder.indices) {
            val moved = currentOrder.removeAt(idx)
            currentOrder.add(targetIdx, moved)
            teamOrderIds.clear()
            teamOrderIds.addAll(currentOrder)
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

    AppFormBottomSheet(
        title = if (isEditing) "大会表を編集" else "大会表を作成",
        onDismiss = onDismiss,
        dismissText = "キャンセル",
        confirmText = if (isEditing) "保存" else "作成",
        onConfirm = {
            if (assembledTeams.size < 2) {
                validationError = "参加チームを2チーム以上登録してください。"
                return@AppFormBottomSheet
            }
            if (boardType == TournamentBoardType.BRACKET && assembledTeams.size > bracketSize) {
                validationError = "山組サイズ（$bracketSize）を超えています。サイズを大きくしてください。"
                return@AppFormBottomSheet
            }
            val validSeedCount = seedTeamIds.count { id -> assembledTeams.any { it.id == id } }
            if (boardType == TournamentBoardType.BRACKET && validSeedCount > bracketSize / 2) {
                validationError = "シード指定は${bracketSize / 2}チーム以下にしてください（現在: ${validSeedCount}チーム）。"
                return@AppFormBottomSheet
            }
            val effectiveTournament = tournamentName.trim()
            val effectiveTitle = title.trim().ifEmpty {
                effectiveTournament.ifEmpty { "${boardType.label}" }
            }
            val freshMatches = if (boardType == TournamentBoardType.LEAGUE) {
                TournamentBoardHelpers.buildLeagueMatches(assembledTeams)
            } else {
                TournamentBracketLogic.buildInitialBracketMatches(
                    teams = assembledTeams,
                    bracketSize = bracketSize,
                    seedTeamIds = seedTeamIds.toList()
                )
            }
            val mergedMatches = if (initialBoard != null && initialBoard.type == boardType) {
                val existingByPair = initialBoard.matches
                    .filter { it.isPlayed && it.teamAId != null && it.teamBId != null }
                    .associateBy { setOf(it.teamAId, it.teamBId) }
                freshMatches.map { fm ->
                    val pairKey = if (fm.teamAId != null && fm.teamBId != null) setOf(fm.teamAId, fm.teamBId) else null
                    val prev = pairKey?.let { existingByPair[it] }
                    if (prev != null) {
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
                    } else {
                        fm
                    }
                }
            } else {
                freshMatches
            }
            val board = TournamentBoard(
                id = initialBoard?.id ?: UUID.randomUUID().toString(),
                title = effectiveTitle,
                tournamentName = effectiveTournament,
                type = boardType,
                pointRule = pointRule,
                bracketSize = bracketSize,
                teams = assembledTeams,
                seedTeamIds = seedTeamIds.filter { id -> assembledTeams.any { it.id == id } },
                matches = mergedMatches,
                updatedAt = System.currentTimeMillis()
            )
            onCreate(
                if (board.type == TournamentBoardType.BRACKET) {
                    TournamentBracketLogic.propagateBracketResults(board)
                } else {
                    board
                }
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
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
                Text("山組サイズ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(4, 8, 16).forEach { size ->
                        FilterChip(
                            selected = bracketSize == size,
                            onClick = { bracketSize = size; validationError = null },
                            label = { Text("${size}チーム") }
                        )
                    }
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
                        val newTeam = BoardTeam(
                            id = "manual_${UUID.randomUUID().toString().take(8)}",
                            name = queryTrimmed,
                            shortName = TournamentBoardHelpers.generateShortName(queryTrimmed),
                            isMyTeam = false
                        )
                        manualTeams.add(newTeam)
                        teamSearchQuery = ""
                        validationError = null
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
                        if (trimmed.isNotEmpty()) {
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
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("追加")
                }
            }

            // 略称編集・シード設定・並び替え（打順変更と同じドラッグハンドル＋上下矢印）
            if (assembledTeams.isNotEmpty()) {
                var draggedTeamId by remember { mutableStateOf<String?>(null) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }
                var rowHeightPx by remember { mutableFloatStateOf(88f) }
                val latestTeams = rememberUpdatedState(assembledTeams)
                val teamIds = remember(assembledTeams) { assembledTeams.map { it.id } }

                androidx.compose.runtime.LaunchedEffect(boardType, teamIds) {
                    if (boardType != TournamentBoardType.BRACKET || (draggedTeamId != null && draggedTeamId !in teamIds)) {
                        draggedTeamId = null
                        dragOffsetY = 0f
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (boardType == TournamentBoardType.BRACKET) {
                            "並び順・シード・略称（上から順に対戦）"
                        } else {
                            "略称（ヘッダ表示用・2〜3文字）"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (boardType == TournamentBoardType.BRACKET) {
                        Text(
                            text = "左のハンドルをドラッグ、または上下矢印で位置を入れ替えできます（1番と2番、3番と4番…が対戦）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    assembledTeams.forEachIndexed { index, team ->
                        androidx.compose.runtime.key(team.id) {
                            val isDragging = draggedTeamId == team.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDragging) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isDragging) 1.5.dp else 1.dp,
                                    color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        shadowElevation = if (isDragging) 8f else 0f
                                    }
                                    .onSizeChanged { size ->
                                        if (size.height > 0) rowHeightPx = size.height.toFloat()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (boardType == TournamentBoardType.BRACKET) {
                                        // ドラッグハンドル（打順変更と同一UI）
                                        Box(
                                            modifier = Modifier
                                                .size(width = 24.dp, height = 34.dp)
                                                .pointerInput(team.id) {
                                                    try {
                                                        detectDragGestures(
                                                            onDragStart = {
                                                                draggedTeamId = team.id
                                                                dragOffsetY = 0f
                                                            },
                                                            onDragEnd = {
                                                                if (draggedTeamId == team.id) {
                                                                    draggedTeamId = null
                                                                    dragOffsetY = 0f
                                                                }
                                                            },
                                                            onDragCancel = {
                                                                if (draggedTeamId == team.id) {
                                                                    draggedTeamId = null
                                                                    dragOffsetY = 0f
                                                                }
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                val curIdx = latestTeams.value.indexOfFirst { it.id == team.id }
                                                                if (curIdx < 0) return@detectDragGestures
                                                                val stepPx = (rowHeightPx + 12f).coerceAtLeast(64f)
                                                                val threshold = stepPx * 0.6f
                                                                val minOffset = if (curIdx == 0) 0f else -stepPx
                                                                val maxOffset = if (curIdx == latestTeams.value.lastIndex) 0f else stepPx
                                                                dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(minOffset, maxOffset)
                                                                if (dragOffsetY > threshold && curIdx < latestTeams.value.lastIndex) {
                                                                    moveTeam(team.id, 1)
                                                                    dragOffsetY = (dragOffsetY - stepPx).coerceIn(-stepPx, stepPx)
                                                                } else if (dragOffsetY < -threshold && curIdx > 0) {
                                                                    moveTeam(team.id, -1)
                                                                    dragOffsetY = (dragOffsetY + stepPx).coerceIn(-stepPx, stepPx)
                                                                }
                                                            }
                                                        )
                                                    } finally {
                                                        if (draggedTeamId == team.id) {
                                                            draggedTeamId = null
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
                                            modifier = Modifier.width(22.dp)
                                        ) {
                                            IconButton(
                                                onClick = { moveTeam(team.id, -1) },
                                                enabled = index > 0,
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.KeyboardArrowUp,
                                                    contentDescription = "上へ",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { moveTeam(team.id, 1) },
                                                enabled = index < assembledTeams.lastIndex,
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                                    contentDescription = "下へ",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    if (boardType == TournamentBoardType.BRACKET) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = team.id in seedTeamIds,
                                                onCheckedChange = { checked ->
                                                    if (checked && team.id !in seedTeamIds) {
                                                        seedTeamIds.add(team.id)
                                                    } else if (!checked) {
                                                        seedTeamIds.remove(team.id)
                                                    }
                                                }
                                            )
                                            Text("シード", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    OutlinedTextField(
                                        value = shortNameOverrides.value[team.id] ?: team.shortName,
                                        onValueChange = { v ->
                                            shortNameOverrides.value = shortNameOverrides.value + (team.id to v.take(4))
                                        },
                                        label = { Text("略") },
                                        singleLine = true,
                                        shape = AppInputFieldShape,
                                        modifier = Modifier.fillMaxWidth(0.26f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // トーナメント1回戦組み合わせプレビュー
            if (boardType == TournamentBoardType.BRACKET && bracketPreviewMatches.isNotEmpty()) {
                val teamById = assembledTeams.associateBy { it.id }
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
                        bracketPreviewMatches.forEachIndexed { i, m ->
                            val a = m.teamAId?.let { teamById[it]?.name }
                            val b = m.teamBId?.let { teamById[it]?.name }
                            val label = when {
                                a != null && b != null -> "第${i + 1}試合：$a vs $b"
                                a != null -> "第${i + 1}試合：$a（シード免除）"
                                b != null -> "第${i + 1}試合：$b（シード免除）"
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

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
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
    var scoreA by remember(match.id) { mutableIntStateOf(match.scoreA ?: 0) }
    var scoreB by remember(match.id) { mutableIntStateOf(match.scoreB ?: 0) }
    var linkedGameId by remember(match.id) { mutableStateOf(match.linkedGameId) }
    var showResetConfirm by remember { mutableStateOf(false) }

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
                BoardMatchStatus.FORFEIT_A, BoardMatchStatus.FORFEIT_B -> match.copy(
                    scoreA = null,
                    scoreB = null,
                    status = status,
                    linkedGameId = null
                )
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
                            status = BoardMatchStatus.FINAL
                            if (teamA?.isMyTeam == true) {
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
                    onClick = { status = BoardMatchStatus.FINAL },
                    label = { Text("通常スコア") }
                )
                FilterChip(
                    selected = status == BoardMatchStatus.FORFEIT_A,
                    onClick = { status = BoardMatchStatus.FORFEIT_A; linkedGameId = null },
                    label = { Text("${teamA?.shortName ?: "A"} 不戦勝") }
                )
                FilterChip(
                    selected = status == BoardMatchStatus.FORFEIT_B,
                    onClick = { status = BoardMatchStatus.FORFEIT_B; linkedGameId = null },
                    label = { Text("${teamB?.shortName ?: "B"} 不戦勝") }
                )
                FilterChip(
                    selected = status == BoardMatchStatus.UNPLAYED,
                    onClick = { status = BoardMatchStatus.UNPLAYED; linkedGameId = null },
                    label = { Text("未消化") }
                )
            }

            // 得点手入力（共通 NumberStepperRow 使用）
            if (status == BoardMatchStatus.FINAL) {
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
