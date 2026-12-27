package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.Player

/**
 * 保留（あとで確認 / ?）一覧シート表示用の不変データモデル。
 */
internal data class PendingPlayItem(
    val record: PitchRecord,
    val inningLabel: String,
    val battingOrderLabel: String,
    val batterName: String,
    val summary: String
)

/**
 * 保留（isPending = true）プレーをイニング昇順・表裏（表→裏）・打順昇順・記録ID昇順で抽出する純粋関数。
 */
internal fun extractPendingPlays(
    records: List<PitchRecord>,
    allPlayers: List<Player>
): List<PendingPlayItem> {
    val playerNameById = allPlayers.associate { it.id to it.name }
    return records
        .asSequence()
        .filter { it.isPending }
        .sortedWith(
            compareBy<PitchRecord>(
                { it.inning },
                { if (it.isTop) 0 else 1 },
                { orderSortKey(it.battingOrder) },
                { it.id }
            )
        )
        .map { record ->
            val halfLabel = if (record.isTop) "表" else "裏"
            val orderLabel = record.battingOrder
                ?.takeIf { it > 0 }
                ?.let { "${it}番" }
                ?: "-"
            val batterName = playerNameById[record.batterId] ?: "打者"
            PendingPlayItem(
                record = record,
                inningLabel = "${record.inning}回$halfLabel",
                battingOrderLabel = orderLabel,
                batterName = batterName,
                summary = formatRecordSummary(record, allPlayers, includeInning = false)
            )
        }
        .toList()
}

fun countPendingPlaysByGame(records: List<PitchRecord>): Map<Long, Int> =
    records
        .asSequence()
        .filter { it.isPending }
        .groupingBy { it.gameId }
        .eachCount()

fun countPendingPlays(records: List<PitchRecord>): Int =
    records.count { it.isPending }

fun shouldShowFinishPendingConfirm(records: List<PitchRecord>): Boolean =
    records.any { it.isPending }

fun formatPendingBadgeText(count: Int): String = "? 要確認 $count"

fun formatPendingFinishConfirmTitle(count: Int): String =
    "あとで確認（?）が ${count}件 残っています"

private fun orderSortKey(battingOrder: Int?): Int =
    if (battingOrder != null && battingOrder > 0) battingOrder else Int.MAX_VALUE
