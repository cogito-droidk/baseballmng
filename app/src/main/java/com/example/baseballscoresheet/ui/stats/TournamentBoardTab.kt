package com.example.baseballscoresheet.ui.stats

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppToast
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog
import com.example.baseballscoresheet.ui.share.BitmapSharePreviewDialog

/**
 * 成績画面（TeamStatsScreen）の「大会表」タブ。
 * リーグ星取表・トーナメント表の一覧表示・作成・詳細編集・既存試合一括反映・PNG 共有を統合する。
 * 既存の試合データ・通算成績計算ロジックには一切書き込まない（読み取り参照のみ）。
 */
@Composable
fun TournamentBoardTab(
    myTeam: Team?,
    allTeams: List<Team>,
    allGames: List<Game>,
    allPitchRecords: List<PitchRecord>,
    savedTournaments: List<String>,
    modifier: Modifier = Modifier,
    seasons: List<TeamSeason> = emptyList(),
    selectedSeasonId: Long? = null,
    selectedTournamentFilter: String = "",
    selectedTeamIdFilter: Long? = null
) {
    val context = LocalContext.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    var boards by remember { mutableStateOf<List<TournamentBoard>>(emptyList()) }
    var isExporting by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(context) {
        boards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            TournamentBoardStore.loadBoards(context)
        }
    }
    var selectedBoardId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreateSheet by rememberSaveable { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<TournamentBoard?>(null) }
    var editingMatch by remember { mutableStateOf<BoardMatchResult?>(null) }
    var boardToDelete by remember { mutableStateOf<TournamentBoard?>(null) }
    var sharePreview by remember { mutableStateOf<Pair<TournamentBoard, Bitmap>?>(null) }
    var showAllBoards by rememberSaveable { mutableStateOf(false) }

    val seasonNameById = remember(seasons) {
        seasons.associate { it.id to it.name }
    }
    val hasActiveFilter = selectedSeasonId != null ||
        selectedTournamentFilter.isNotBlank() ||
        selectedTeamIdFilter != null

    val displayedBoards = remember(
        boards,
        selectedSeasonId,
        selectedTournamentFilter,
        selectedTeamIdFilter,
        showAllBoards
    ) {
        if (showAllBoards || !hasActiveFilter) {
            boards
        } else {
            val normTournament = TournamentBoardHelpers.normalizeName(selectedTournamentFilter)
            boards.filter { board ->
                val seasonOk = selectedSeasonId == null || board.seasonId == selectedSeasonId
                val tournamentOk = normTournament.isEmpty() ||
                    TournamentBoardHelpers.normalizeName(board.tournamentName) == normTournament ||
                    TournamentBoardHelpers.normalizeName(board.title).contains(normTournament)
                val teamOk = selectedTeamIdFilter == null ||
                    board.teams.any { it.linkedTeamId == selectedTeamIdFilter }
                seasonOk && tournamentOk && teamOk
            }
        }
    }

    val opponentTeams = remember(allTeams, myTeam?.id) {
        allTeams.filter { it.isSelectableOpponent }
    }
    val gameCandidates = remember(allGames, allTeams, allPitchRecords, myTeam?.id) {
        TournamentBoardHelpers.buildGameCandidates(
            games = allGames,
            teams = allTeams,
            pitchRecords = allPitchRecords,
            myTeamId = myTeam?.id
        )
    }

    val activeBoard = remember(boards, selectedBoardId) {
        boards.firstOrNull { it.id == selectedBoardId }
    }

    ClampFontScale(maxFontScale = 1.15f) {
        if (activeBoard != null) {
            val standings = remember(activeBoard) {
                if (activeBoard.type == TournamentBoardType.LEAGUE) {
                    LeagueStandingCalculator.calculateStandings(activeBoard)
                } else {
                    emptyList()
                }
            }
            val pendingSyncCount = remember(activeBoard, gameCandidates) {
                LeagueStandingCalculator.countPendingAutoSyncMatches(activeBoard, gameCandidates)
            }

            LazyColumn(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "board_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = { selectedBoardId = null }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "一覧へ戻る")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeBoard.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(activeBoard.type.label)
                                    append(" ・ ${activeBoard.teams.size}チーム")
                                    activeBoard.seasonId?.let { sId ->
                                        seasonNameById[sId]?.let { append(" ・ $it") }
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { editingBoard = activeBoard }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "大会表を編集")
                        }
                        IconButton(
                            enabled = !isExporting,
                            onClick = {
                                if (isExporting) return@IconButton
                                isExporting = true
                                coroutineScope.launch {
                                    try {
                                        val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                            if (activeBoard.type == TournamentBoardType.LEAGUE) {
                                                LeagueBoardImageExporter.renderBitmap(activeBoard, standings)
                                            } else {
                                                TournamentBracketImageExporter.renderBitmap(activeBoard)
                                            }
                                        }
                                        if (bmp != null) {
                                            sharePreview = activeBoard to bmp
                                        } else {
                                            com.example.baseballscoresheet.ui.components.AppToast.error("画像生成に失敗しました（メモリ不足）")
                                        }
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "PNG共有")
                        }
                        IconButton(onClick = { boardToDelete = activeBoard }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "削除",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // 一括自動反映バナー
                if (pendingSyncCount > 0) {
                    item(key = "auto_sync_banner") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "登録済み試合から一括反映（${pendingSyncCount}件）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                var isSyncing by remember(activeBoard.id) { mutableStateOf(false) }
                                Button(
                                    enabled = !isSyncing,
                                    onClick = {
                                        if (isSyncing) return@Button
                                        isSyncing = true
                                        val (synced, count) = LeagueStandingCalculator.syncAllMatchingGames(
                                            board = activeBoard,
                                            candidates = gameCandidates
                                        )
                                        coroutineScope.launch {
                                            try {
                                                boards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    TournamentBoardStore.upsertBoard(context, synced)
                                                }
                                                AppToast.show("${count}件の試合結果を反映しました")
                                            } catch (_: Exception) {
                                                AppToast.show("試合結果の反映に失敗しました")
                                            } finally {
                                                isSyncing = false
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("反映", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                item(key = "board_body") {
                    if (activeBoard.type == TournamentBoardType.LEAGUE) {
                        LeagueStandingView(
                            board = activeBoard,
                            standings = standings,
                            onMatchClick = { match -> editingMatch = match }
                        )
                    } else {
                        TournamentBracketView(
                            board = activeBoard,
                            onMatchClick = { match -> editingMatch = match }
                        )
                    }
                }
            }
        } else {
            // 大会表一覧
            LazyColumn(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                contentPadding = PaddingValues(vertical = AppSpacing.sm)
            ) {
                item(key = "create_button") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasActiveFilter && !showAllBoards) {
                                "大会表（${displayedBoards.size} / ${boards.size}）"
                            } else {
                                "作成済みの大会表（${boards.size}）"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = {
                                if (myTeam == null) {
                                    AppToast.show("先に自チームを設定してください")
                                } else {
                                    showCreateSheet = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("大会表を作成")
                        }
                    }
                }

                if (displayedBoards.isEmpty()) {
                    item(key = "empty_boards") {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (boards.isEmpty()) "まだ大会表がありません" else "条件に一致する大会表がありません",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (boards.isEmpty()) {
                                        "リーグ星取表やトーナメント表を作成して、登録済みの試合結果と連動できます。"
                                    } else {
                                        "年度や大会の絞り込み条件を変更するか、「すべて表示」で全件を確認できます。"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (boards.isEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            if (myTeam != null) showCreateSheet = true
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("＋ 大会表を作成")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { showAllBoards = true },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("すべての大会表を表示")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(displayedBoards, key = { it.id }) { board ->
                        Card(
                            onClick = { selectedBoardId = board.id },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = board.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(board.type.label)
                                            append(" ・ ")
                                            append("${board.teams.size}チーム")
                                            board.seasonId?.let { sId ->
                                                seasonNameById[sId]?.let { append(" ・ $it") }
                                            }
                                            if (board.tournamentName.isNotBlank()) {
                                                append(" ・ ")
                                                append(board.tournamentName)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { editingBoard = board },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "編集",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { boardToDelete = board },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "削除",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if ((showCreateSheet || editingBoard != null) && myTeam != null) {
        TournamentBoardCreateSheet(
            myTeam = myTeam,
            opponentTeams = opponentTeams,
            savedTournaments = savedTournaments,
            seasons = seasons,
            defaultSeasonId = selectedSeasonId,
            initialBoard = editingBoard,
            onCreate = { saved, onDone ->
                coroutineScope.launch {
                    try {
                        boards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            TournamentBoardStore.upsertBoard(context, saved)
                        }
                        selectedBoardId = saved.id
                        showCreateSheet = false
                        editingBoard = null
                        onDone(true)
                    } catch (_: Exception) {
                        AppToast.show("大会表の保存に失敗しました")
                        onDone(false)
                    }
                }
            },
            onDismiss = {
                showCreateSheet = false
                editingBoard = null
            }
        )
    }

    androidx.compose.runtime.DisposableEffect(sharePreview) {
        val previewBmp = sharePreview?.second
        onDispose {
            if (previewBmp != null && !previewBmp.isRecycled) {
                runCatching { previewBmp.recycle() }
            }
        }
    }

    sharePreview?.let { (board, bitmap) ->
        BitmapSharePreviewDialog(
            title = if (board.type == TournamentBoardType.LEAGUE) "${board.title} 星取表" else "${board.title} トーナメント表",
            subtitle = "${board.type.label} ・ ${board.teams.size}チーム",
            bitmap = bitmap,
            filePrefix = if (board.type == TournamentBoardType.LEAGUE) "league_standing" else "tournament_bracket",
            chooserTitle = "${board.title} を共有",
            onDismiss = { sharePreview = null }
        )
    }

    val matchForSheet = editingMatch
    if (activeBoard != null && matchForSheet != null) {
        BoardMatchResultSheet(
            board = activeBoard,
            match = matchForSheet,
            gameCandidates = gameCandidates,
            onSave = { updated ->
                val nextBoard = TournamentBracketLogic.updateMatchAndPropagate(activeBoard, updated)
                coroutineScope.launch {
                    try {
                        boards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            TournamentBoardStore.upsertBoard(context, nextBoard)
                        }
                        editingMatch = null
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        AppToast.show("試合結果の保存に失敗しました")
                    }
                }
            },
            onDismiss = { editingMatch = null }
        )
    }

    boardToDelete?.let { target ->
        DeleteConfirmDialog(
            content = DeleteConfirmContent(
                title = "大会表を削除しますか？",
                message = "「${target.title}」を削除します。元の試合記録は削除されません。",
                confirmLabel = "削除"
            ),
            onConfirm = {
                coroutineScope.launch {
                    try {
                        boards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            TournamentBoardStore.deleteBoard(context, target.id)
                        }
                        if (selectedBoardId == target.id) selectedBoardId = null
                        boardToDelete = null
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        AppToast.show("大会表の削除に失敗しました")
                    }
                }
            },
            onDismiss = { boardToDelete = null }
        )
    }
}
