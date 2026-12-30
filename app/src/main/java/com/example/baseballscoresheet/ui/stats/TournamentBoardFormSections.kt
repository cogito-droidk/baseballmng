@file:Suppress("MatchingDeclarationName")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardCreateTopAppBar(
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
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
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "閉じる")
            }
        },
        actions = {
            TextButton(onClick = onSave) {
                Text(if (isEditing) "保存" else "作成", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun BoardValidationErrorBanner(error: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardBasicSettingsSection(
    boardType: TournamentBoardType,
    isEditing: Boolean,
    onBoardTypeChange: (TournamentBoardType) -> Unit,
    seasons: List<TeamSeason>,
    selectedSeasonId: Long?,
    onSeasonChange: (Long?) -> Unit,
    savedTournaments: List<String>,
    tournamentName: String,
    onTournamentNameChange: (String) -> Unit,
    title: String,
    onTitleChange: (String) -> Unit
) {
    // 形式切替
    Text("形式", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        TournamentBoardType.entries.forEach { t ->
            FilterChip(
                selected = boardType == t,
                enabled = !isEditing || boardType == t,
                onClick = { onBoardTypeChange(t) },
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
                onClick = { onSeasonChange(null) },
                label = { Text("年度指定なし", maxLines = 1) }
            )
            seasons.forEach { season ->
                FilterChip(
                    selected = selectedSeasonId == season.id,
                    onClick = { onSeasonChange(season.id) },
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
                        onTournamentNameChange(nextTournament)
                    },
                    label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
    OutlinedTextField(
        value = tournamentName,
        onValueChange = onTournamentNameChange,
        label = { Text("大会名（手入力可）") },
        singleLine = true,
        shape = AppInputFieldShape,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = title,
        onValueChange = onTitleChange,
        label = { Text("表示タイトル（空欄なら大会名を使用）") },
        singleLine = true,
        shape = AppInputFieldShape,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardFormatSettingsSection(
    boardType: TournamentBoardType,
    pointRule: PointRule,
    onPointRuleChange: (PointRule) -> Unit,
    bracketSize: Int,
    assembledTeamCount: Int,
    onBracketSizeChange: (Int) -> Unit
) {
    if (boardType == TournamentBoardType.LEAGUE) {
        Text("勝点ルール", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PointRule.entries.forEach { rule ->
                FilterChip(
                    selected = pointRule == rule,
                    onClick = { onPointRuleChange(rule) },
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
                    onBracketSizeChange((bracketSize - 4).coerceAtLeast(TournamentBracketLogic.MIN_BRACKET_SIZE))
                },
                enabled = bracketSize > TournamentBracketLogic.MIN_BRACKET_SIZE,
                shape = RoundedCornerShape(12.dp)
            ) { Text("-4") }
            OutlinedButton(
                onClick = {
                    onBracketSizeChange((bracketSize - 1).coerceAtLeast(TournamentBracketLogic.MIN_BRACKET_SIZE))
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
                assembledTeamCount,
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
                    onBracketSizeChange((bracketSize + 1).coerceAtMost(TournamentBracketLogic.MAX_BRACKET_SIZE))
                },
                enabled = bracketSize < TournamentBracketLogic.MAX_BRACKET_SIZE,
                shape = RoundedCornerShape(12.dp)
            ) { Text("+1") }
            OutlinedButton(
                onClick = {
                    onBracketSizeChange((bracketSize + 4).coerceAtMost(TournamentBracketLogic.MAX_BRACKET_SIZE))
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardTeamSelectionSection(
    myTeam: Team,
    assembledTeamCount: Int,
    teamSearchQuery: String,
    onTeamSearchQueryChange: (String) -> Unit,
    filteredOpponents: List<Team>,
    selectedMasterOpponentIds: List<Long>,
    onToggleOpponent: (Long, Boolean) -> Unit,
    manualTeamName: String,
    onManualTeamNameChange: (String) -> Unit,
    onAddFromSearch: (String) -> Unit,
    onAddManual: () -> Unit
) {
    // 参加チーム登録
    Text(
        text = "参加チーム（${assembledTeamCount}チーム）",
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
        onValueChange = onTeamSearchQueryChange,
        label = { Text("登録済みチームを検索") },
        singleLine = true,
        shape = AppInputFieldShape,
        trailingIcon = {
            if (teamSearchQuery.isNotEmpty()) {
                IconButton(onClick = { onTeamSearchQueryChange("") }) {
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
                    onClick = { onToggleOpponent(opp.id, selected) },
                    label = { Text(opp.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    } else if (teamSearchQuery.isNotBlank()) {
        val queryTrimmed = teamSearchQuery.trim()
        OutlinedButton(
            onClick = { onAddFromSearch(queryTrimmed) },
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
            onValueChange = onManualTeamNameChange,
            label = { Text("未対戦チームを手入力") },
            singleLine = true,
            shape = AppInputFieldShape,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = onAddManual,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("追加")
        }
    }
}

@Composable
internal fun BoardTeamOrderListSection(
    boardType: TournamentBoardType,
    assembledTeams: List<BoardTeam>,
    seedTeamIds: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    shortNameOverrides: Map<String, String>,
    onShortNameChange: (String, String) -> Unit,
    moveTeamToIndex: (String, Int) -> Unit,
    moveTeam: (String, Int) -> Unit,
    onRemoveTeam: (BoardTeam) -> Unit
) {
    // 略称編集・シード設定・並び替え（打順変更 BattingOrderList と同一の固定スロット＋リアルタイム入替）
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
        buildBracketSlotHeaders(boardType, assembledTeams, seedTeamIds)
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
                BoardSlotPairHeader(headerEntry.first, headerEntry.second, slotIdx > 0)
            }

            BoardTeamSlotCard(
                boardType = boardType,
                slotIdx = slotIdx,
                lastSlotIdx = assembledTeams.lastIndex,
                teamCount = assembledTeams.size,
                team = team,
                isDragging = isDragging,
                dragOffsetY = dragOffsetY,
                isSeed = isSeed,
                shortNameValue = shortNameOverrides[team.id] ?: team.shortName,
                onRowHeightChanged = { if (it > 0) rowHeightPx = it.toFloat() },
                onDragStart = { startIdx ->
                    draggedSlot = startIdx
                    dragOffsetY = 0f
                },
                onDragEndOrCancel = {
                    draggedSlot = null
                    dragOffsetY = 0f
                },
                onDragStep = { currentIdx, deltaY ->
                    dragOffsetY += deltaY
                    val stepPx = (rowHeightPx + 8f).coerceAtLeast(64f)
                    val threshold = stepPx * 0.55f
                    val teamsSnapshot = latestTeams.value
                    var nextIdx = currentIdx
                    if (dragOffsetY > threshold && currentIdx < teamsSnapshot.lastIndex) {
                        latestMoveTeamToIndex.value(teamsSnapshot[currentIdx].id, currentIdx + 1)
                        nextIdx = currentIdx + 1
                        draggedSlot = nextIdx
                        dragOffsetY -= stepPx
                    } else if (dragOffsetY < -threshold && currentIdx > 0) {
                        latestMoveTeamToIndex.value(teamsSnapshot[currentIdx].id, currentIdx - 1)
                        nextIdx = currentIdx - 1
                        draggedSlot = nextIdx
                        dragOffsetY += stepPx
                    }
                    nextIdx
                },
                onDragFinally = { currentIdx ->
                    if (draggedSlot == currentIdx) {
                        draggedSlot = null
                        dragOffsetY = 0f
                    }
                },
                onMoveTeam = { delta -> moveTeam(team.id, delta) },
                onRemoveTeam = { onRemoveTeam(team) },
                onToggleSeed = {
                    if (isSeed) seedTeamIds.remove(team.id) else seedTeamIds.add(team.id)
                },
                onShortNameChange = { v -> onShortNameChange(team.id, v) }
            )
        }
    }
}

@Composable
internal fun BoardSlotPairHeader(
    pairHeaderLabel: String,
    isSeedHeader: Boolean,
    addTopPadding: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (addTopPadding) 6.dp else 2.dp),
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

@Composable
internal fun BoardTeamSlotCard(
    boardType: TournamentBoardType,
    slotIdx: Int,
    lastSlotIdx: Int,
    teamCount: Int,
    team: BoardTeam,
    isDragging: Boolean,
    dragOffsetY: Float,
    isSeed: Boolean,
    shortNameValue: String,
    onRowHeightChanged: (Int) -> Unit,
    onDragStart: (Int) -> Unit,
    onDragEndOrCancel: () -> Unit,
    onDragStep: (Int, Float) -> Int,
    onDragFinally: (Int) -> Unit,
    onMoveTeam: (Int) -> Unit,
    onRemoveTeam: () -> Unit,
    onToggleSeed: () -> Unit,
    onShortNameChange: (String) -> Unit
) {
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
            .onSizeChanged { size -> onRowHeightChanged(size.height) }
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
                    BoardTeamOrderDragHandle(
                        boardType = boardType,
                        teamCount = teamCount,
                        slotIdx = slotIdx,
                        isDragging = isDragging,
                        onDragStart = onDragStart,
                        onDragEndOrCancel = onDragEndOrCancel,
                        onDragStep = onDragStep,
                        onDragFinally = onDragFinally
                    )
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(20.dp)
                    ) {
                        IconButton(
                            onClick = { onMoveTeam(-1) },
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
                            onClick = { onMoveTeam(1) },
                            enabled = slotIdx < lastSlotIdx,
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
                    IconButton(onClick = onRemoveTeam, modifier = Modifier.size(24.dp)) {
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
                        onClick = onToggleSeed,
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
                    value = shortNameValue,
                    onValueChange = onShortNameChange,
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

@Composable
internal fun BoardTeamOrderDragHandle(
    boardType: TournamentBoardType,
    teamCount: Int,
    slotIdx: Int,
    isDragging: Boolean,
    onDragStart: (Int) -> Unit,
    onDragEndOrCancel: () -> Unit,
    onDragStep: (Int, Float) -> Int,
    onDragFinally: (Int) -> Unit
) {
    val currentSlotIdx by rememberUpdatedState(slotIdx)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEndOrCancel by rememberUpdatedState(onDragEndOrCancel)
    val currentOnDragStep by rememberUpdatedState(onDragStep)
    val currentOnDragFinally by rememberUpdatedState(onDragFinally)
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 28.dp)
            .pointerInput(boardType, teamCount) {
                var currentIdx = currentSlotIdx
                try {
                    detectDragGestures(
                        onDragStart = {
                            currentIdx = currentSlotIdx
                            currentOnDragStart(currentIdx)
                        },
                        onDragEnd = { currentOnDragEndOrCancel() },
                        onDragCancel = { currentOnDragEndOrCancel() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            currentIdx = currentOnDragStep(currentIdx, dragAmount.y)
                        }
                    )
                } finally {
                    currentOnDragFinally(currentIdx)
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
}

@Composable
internal fun BoardBracketPreviewSection(
    boardType: TournamentBoardType,
    assembledTeams: List<BoardTeam>,
    bracketSize: Int,
    seedTeamIds: List<String>,
    bracketPreviewMatches: List<BoardMatchResult>
) {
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
