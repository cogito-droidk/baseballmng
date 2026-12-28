package com.example.baseballscoresheet.ui.stats

import com.example.baseballscoresheet.ui.components.AppToast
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
import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.ClampFontScale
import com.example.baseballscoresheet.ui.components.DeleteConfirmContent
import com.example.baseballscoresheet.ui.components.DeleteConfirmDialog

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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var boards by remember { mutableStateOf(TournamentBoardStore.loadBoards(context)) }
    var selectedBoardId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<TournamentBoard?>(null) }
    var editingMatch by remember { mutableStateOf<BoardMatchResult?>(null) }
    var boardToDelete by remember { mutableStateOf<TournamentBoard?>(null) }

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
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                text = "${activeBoard.type.label} ・ ${activeBoard.teams.size}チーム",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                val ok = if (activeBoard.type == TournamentBoardType.LEAGUE) {
                                    LeagueBoardImageExporter.shareBoardPng(context, activeBoard, standings)
                                } else {
                                    TournamentBracketImageExporter.shareBracketPng(context, activeBoard)
                                }
                                if (!ok) {
                                    AppToast.show("PNG共有に失敗しました")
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
                                Button(
                                    onClick = {
                                        val (synced, count) = LeagueStandingCalculator.syncAllMatchingGames(
                                            board = activeBoard,
                                            candidates = gameCandidates
                                        )
                                        boards = TournamentBoardStore.upsertBoard(context, synced)
                                        AppToast.show("${count}件の試合結果を反映しました")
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
                            text = "作成済みの大会表（${boards.size}）",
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

                if (boards.isEmpty()) {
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
                                    text = "まだ大会表がありません",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "リーグ星取表やトーナメント表を作成して、登録済みの試合結果と連動できます。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (myTeam != null) showCreateSheet = true
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("＋ 大会表を作成")
                                }
                            }
                        }
                    }
                } else {
                    items(boards, key = { it.id }) { board ->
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
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                TextButton(onClick = { editingBoard = board }) {
                                    Text("編集")
                                }
                                TextButton(onClick = { boardToDelete = board }) {
                                    Text("削除", color = MaterialTheme.colorScheme.error)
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
            initialBoard = editingBoard,
            onCreate = { saved ->
                boards = TournamentBoardStore.upsertBoard(context, saved)
                selectedBoardId = saved.id
                showCreateSheet = false
                editingBoard = null
            },
            onDismiss = {
                showCreateSheet = false
                editingBoard = null
            }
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
                boards = TournamentBoardStore.upsertBoard(context, nextBoard)
                editingMatch = null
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
                boards = TournamentBoardStore.deleteBoard(context, target.id)
                if (selectedBoardId == target.id) selectedBoardId = null
                boardToDelete = null
            },
            onDismiss = { boardToDelete = null }
        )
    }
}
