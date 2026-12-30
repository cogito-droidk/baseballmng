package com.example.baseballscoresheet.ui.score

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.ui.components.AppFormBottomSheet

/**
 * 試合一覧・試合詳細で控えめに表示する「? 要確認 N」バッジ。
 * 0件以下の場合は何も描画しない。
 */
@Composable
fun PendingPlayBadge(
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    if (count <= 0) return
    val baseModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = baseModifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
    ) {
        Text(
            text = formatPendingBadgeText(count),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * 試合終了時に保留プレーが1件以上残っている場合のみ表示する確認ダイアログ。
 */
@Composable
internal fun PendingPlayFinishConfirmDialog(
    pendingCount: Int,
    onReviewList: () -> Unit,
    onFinishAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = formatPendingFinishConfirmTitle(pendingCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "試合を確定する前に保留プレーを確認・解除できます。このまま終了して、あとから試合詳細画面で確認することもできます。",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onReviewList) {
                Text("一覧で確認する")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text("キャンセル")
                }
                TextButton(onClick = onFinishAnyway) {
                    Text(
                        text = "このまま終了する",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    )
}

/**
 * 保留プレー（?）の一覧確認・編集遷移・ワンタップ解除シート。
 * ScoreEntryScreen / GameDetailScreen で共用する。
 */
@Composable
fun PendingPlayCheckBottomSheet(
    records: List<PitchRecord>,
    allPlayers: List<Player>,
    onSelectRecord: (PitchRecord) -> Unit,
    onClearPending: (PitchRecord) -> Unit,
    onDismiss: () -> Unit,
    onFinishGame: (() -> Unit)? = null
) {
    val items = remember(records, allPlayers) {
        extractPendingPlays(records, allPlayers)
    }

    AppFormBottomSheet(
        title = if (items.isEmpty()) "あとで確認（?）完了" else "あとで確認（?）一覧（${items.size}件）",
        onDismiss = onDismiss,
        dismissText = "閉じる"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (items.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "未確認の保留プレーはありません",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (onFinishGame != null) {
                                "このまま試合を終了できます。"
                            } else {
                                "すべての保留プレーを確認済みです。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                if (onFinishGame != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onFinishGame,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("試合を終了する")
                    }
                }
            } else {
                Text(
                    text = "行をタップして修正画面へ進むか、「解除」で?を外せます。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                items.forEach { item ->
                    PendingPlayRowCard(
                        item = item,
                        onClick = { onSelectRecord(item.record) },
                        onClear = { onClearPending(item.record) }
                    )
                }
            }
        }
    }
}

@Composable
fun PendingPlayEditDialog(
    record: PitchRecord,
    allPlayers: List<Player>,
    onDismiss: () -> Unit,
    onSaveUpdatedRecord: (PitchRecord, Boolean) -> Unit,
    maxFielders: Int = 9
) {
    EditPlayRecordDialog(
        record = record,
        maxFielders = maxFielders,
        summaryText = formatRecordSummary(record, allPlayers, includeInning = true),
        onDismiss = onDismiss,
        onSave = { fielders, newMemo, stillPending, newRunnerDetail, newPlayDetail ->
            val updated = applyPlayRecordEdit(
                record = record,
                selectedFielders = fielders,
                memo = newMemo,
                isPending = stillPending,
                newRunnerEventDetail = newRunnerDetail,
                newPlayResultDetail = newPlayDetail,
                maxFielders = maxFielders
            )
            onSaveUpdatedRecord(updated, stillPending)
        }
    )
}

@Composable
private fun PendingPlayRowCard(
    item: PendingPlayItem,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.inningLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${item.battingOrderLabel} ${item.batterName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onClear,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "解除",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
