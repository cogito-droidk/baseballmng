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

/**
 * リーグ星取表マス／トーナメント試合枠タップで開く共通の試合結果登録・紐づけボトムシート。
 */
@Suppress("LongMethod")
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
                        onDecrement = {
                            scoreA = (scoreA - 1).coerceAtLeast(0)
                            linkedGameId = null
                            if (scoreA != scoreB && isLotteryWin) {
                                isLotteryWin = false
                                status = BoardMatchStatus.FINAL
                            }
                        },
                        onIncrement = {
                            scoreA = (scoreA + 1).coerceAtMost(99)
                            linkedGameId = null
                            if (scoreA != scoreB && isLotteryWin) {
                                isLotteryWin = false
                                status = BoardMatchStatus.FINAL
                            }
                        }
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
                        onDecrement = {
                            scoreB = (scoreB - 1).coerceAtLeast(0)
                            linkedGameId = null
                            if (scoreA != scoreB && isLotteryWin) {
                                isLotteryWin = false
                                status = BoardMatchStatus.FINAL
                            }
                        },
                        onIncrement = {
                            scoreB = (scoreB + 1).coerceAtMost(99)
                            linkedGameId = null
                            if (scoreA != scoreB && isLotteryWin) {
                                isLotteryWin = false
                                status = BoardMatchStatus.FINAL
                            }
                        }
                    )
                }
                if (scoreA == scoreB || isLotteryWin) {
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
