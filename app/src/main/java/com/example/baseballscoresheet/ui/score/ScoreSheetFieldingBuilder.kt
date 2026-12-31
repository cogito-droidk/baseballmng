package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification

internal object ScoreSheetFieldingBuilder {
    internal class FieldingTally(var putOuts: Int = 0, var assists: Int = 0, var errors: Int = 0)

    internal fun String.containsAnyDelimiter(): Boolean =
        contains("-") || contains("・") || contains(".") || contains("→")

    internal fun parseFielderSequence(seq: String?, maxFielders: Int = 10): List<Int> =
        PlayClassification.parseFielderSequence(seq, maxFielders = maxFielders)

    fun computeFieldingByPlayerId(
        records: List<PitchRecord>,
        lineups: List<GameLineup>,
        defenseAttackIsTop: Boolean? = null,
        isTeeBall: Boolean = false,
        isTossBall: Boolean = false
    ): Map<Long, FieldingSummary> {
        val orderMap = computeFieldingByOrder(records, lineups, defenseAttackIsTop, isTeeBall, isTossBall)
        val result = mutableMapOf<Long, FieldingSummary>()
        val defenseOnlyOrders = buildDefenseOnlyOrderMap(lineups)
        defenseOnlyOrders.forEach { (playerId, virtualOrder) ->
            orderMap[virtualOrder]?.let { result[playerId] = it }
        }
        return result
    }

    private fun buildDefenseOnlyOrderMap(lineups: List<GameLineup>): Map<Long, Int> {
        var nextKey = DEFENSE_ONLY_ORDER_BASE
        val map = linkedMapOf<Long, Int>()
        lineups.forEach { l ->
            val isDefenseOnlyTarget = l.battingOrder <= 0 && l.isDefenseOnly
            val hasValidId = l.playerId != 0L && l.playerId != -1L
            if (isDefenseOnlyTarget && hasValidId && l.playerId !in map) {
                map[l.playerId] = nextKey++
            }
        }
        return map
    }

    /** 守備側記録から守備位置番号ごとの刺殺・補殺・失策を時系列で集計し、各時点の守備選手（打順）へ帰属させる */
    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
    fun computeFieldingByOrder(
        records: List<PitchRecord>,
        lineups: List<GameLineup>,
        defenseAttackIsTop: Boolean? = null,
        isTeeBall: Boolean = false,
        isTossBall: Boolean = false
    ): Map<Int, FieldingSummary> {
        val sortedRecords = records.sortedBy { it.id }
        val validFielders = PlayClassification.validFielderRange(isTeeBall, isTossBall)
        val maxFielders = validFielders.last
        val orderToPos = mutableMapOf<Int, Int>()
        val playerToOrder = mutableMapOf<Long, Int>()
        // 守備専任（isDefenseOnly && battingOrder <= 0）は playerId 基準の安定マップで仮想打順へ割り当てる
        val defenseOnlyOrders = buildDefenseOnlyOrderMap(lineups)
        lineups.forEach { l ->
            if (l.battingOrder > 0) {
                playerToOrder[l.playerId] = l.battingOrder
                val pos = resolveDefensePositionNumber(l.position)
                if (pos != null && !orderToPos.containsKey(l.battingOrder)) {
                    orderToPos[l.battingOrder] = pos
                }
            } else if (l.isDefenseOnly) {
                val key = defenseOnlyOrders[l.playerId] ?: return@forEach
                playerToOrder[l.playerId] = key
                val pos = resolveDefensePositionNumber(l.position)
                if (pos != null && !orderToPos.containsKey(key)) {
                    orderToPos[key] = pos
                }
            }
        }

        // 守備交代・守備位置変更・投手⇔野手入替イベントを抽出し、最終lineupsからスタメン守備位置へ巻き戻す
        data class DefensePosTransition(
            val recordIndex: Int,
            val updatesForward: List<Pair<Int, Int>>,  // (order -> newPos)
            val updatesBackward: List<Pair<Int, Int>>  // (order -> oldPos)
        )

        val transitions = mutableMapOf<Int, DefensePosTransition>()
        val subIndices = mutableListOf<Int>()
        sortedRecords.forEachIndexed { idx, rec ->
            if (GameStateReducer.resolveEventType(rec) == PitchRecord.EVENT_SUBSTITUTION) {
                val belongsToDefenseTeam = defenseAttackIsTop == null ||
                    rec.batterId in playerToOrder ||
                    (rec.subNewPlayerId != null && rec.subNewPlayerId in playerToOrder) ||
                    rec.isTop == defenseAttackIsTop
                if (belongsToDefenseTeam) {
                    subIndices.add(idx)
                }
            }
        }

        // 逆順に巻き戻して試合開始時の orderToPos を復元
        for (idx in subIndices.asReversed()) {
            val rec = sortedRecords[idx]
            val memo = rec.memo
            if (!memo.contains("→")) continue
            val fromPos = extractPositionTokenBeforeArrow(memo) ?: continue
            val toPos = extractPositionTokenAfterArrow(memo) ?: continue
            if (fromPos == toPos) continue

            val isSingleSwapPitcherChange = rec.playResultDetail == "投手交代" &&
                rec.subNewPlayerId != null &&
                rec.subNewPlayerId != rec.batterId &&
                toPos == 1
            if (isSingleSwapPitcherChange) {
                val oldPitcherOrder = playerToOrder[rec.batterId]
                    ?: rec.battingOrder?.takeIf { it > 0 }
                    ?: orderToPos.entries.firstOrNull { it.value == fromPos }?.key
                val newPitcherOrder = playerToOrder[rec.subNewPlayerId]
                    ?: orderToPos.entries.firstOrNull { it.value == toPos }?.key
                if (oldPitcherOrder != null && newPitcherOrder != null && oldPitcherOrder != newPitcherOrder) {
                    if (orderToPos[oldPitcherOrder] == fromPos && orderToPos[newPitcherOrder] == toPos) {
                        orderToPos[oldPitcherOrder] = toPos
                        orderToPos[newPitcherOrder] = fromPos
                    }
                    transitions[idx] = DefensePosTransition(
                        recordIndex = idx,
                        updatesForward = listOf(oldPitcherOrder to fromPos, newPitcherOrder to toPos),
                        updatesBackward = listOf(oldPitcherOrder to toPos, newPitcherOrder to fromPos)
                    )
                }
            } else {
                val targetOrder = rec.subNewPlayerId?.let { playerToOrder[it] }
                    ?: playerToOrder[rec.batterId]
                    ?: rec.battingOrder?.takeIf { it > 0 }
                if (targetOrder != null) {
                    if (orderToPos[targetOrder] == toPos) {
                        orderToPos[targetOrder] = fromPos
                    }
                    transitions[idx] = DefensePosTransition(
                        recordIndex = idx,
                        updatesForward = listOf(targetOrder to toPos),
                        updatesBackward = listOf(targetOrder to fromPos)
                    )
                }
            }
        }

        val byOrder = mutableMapOf<Int, FieldingTally>()
        fun tally(pos: Int): FieldingTally? {
            // 同一ポジションが重複する場合、打順付き選手を優先し決定的に先頭エントリを返す
            val order = orderToPos.entries
                .filter { it.value == pos }
                .minByOrNull { it.key }
                ?.key ?: return null
            return byOrder.getOrPut(order) { FieldingTally() }
        }
        fun applySequence(seq: List<Int>, doublePlayLike: Boolean, outsInPlay: Int = 2) {
            if (seq.isEmpty()) return
            if (seq.size == 1) {
                tally(seq[0])?.let { it.putOuts += if (doublePlayLike) outsInPlay.coerceAtLeast(2) else 1 }
                return
            }
            if (!doublePlayLike) {
                // 1アウトプレー: 最後の野手に刺殺1、それ以外の各野手には1アウト最大1補殺（挟殺の重複触球を排除）
                val assisted = mutableSetOf<Int>()
                for (i in 0 until seq.lastIndex) {
                    val pos = seq[i]
                    if (assisted.add(pos)) {
                        tally(pos)?.let { it.assists++ }
                    }
                }
                tally(seq.last())?.let { it.putOuts++ }
                return
            }

            // 併殺・三重殺・複数走者アウト: 総刺殺数は outsInPlay を上限とし、4人以上関与時のPO過大計上を防ぐ
            val targetOuts = outsInPlay.coerceAtLeast(2)
            if (seq.size == 2) {
                tally(seq[0])?.let { it.putOuts++; it.assists++ }
                tally(seq[1])?.let { it.putOuts += (targetOuts - 1).coerceAtLeast(1) }
                return
            }
            // 最終野手に1PO、残りの (targetOuts - 1) 個のPOを最後から手前の中間野手へ1つずつ割り当て
            val putOutIndices = mutableSetOf(seq.lastIndex)
            var remainingOuts = targetOuts - 1
            for (i in (seq.lastIndex - 1) downTo 1) {
                if (remainingOuts <= 0) break
                putOutIndices.add(i)
                remainingOuts--
            }
            val assistCounts = mutableMapOf<Int, Int>()
            seq.forEachIndexed { i, pos ->
                if (i in putOutIndices) {
                    tally(pos)?.let { it.putOuts++ }
                }
                if (i < seq.lastIndex) {
                    val prevCount = assistCounts[pos] ?: 0
                    if (prevCount < targetOuts) {
                        assistCounts[pos] = prevCount + 1
                        tally(pos)?.let { it.assists++ }
                    }
                }
            }
            if (remainingOuts > 0) {
                tally(seq.last())?.let { it.putOuts += remainingOuts }
            }
        }
        var balls = 0
        var strikes = 0
        var currentInning = sortedRecords.firstOrNull()?.inning ?: 1
        var currentIsTop = sortedRecords.firstOrNull()?.isTop ?: true
        sortedRecords.forEachIndexed { idx, record ->
            if (PlayClassification.isNeutralizedAfterThirdOut(record)) return@forEachIndexed
            val evType = GameStateReducer.resolveEventType(record)
            if (evType == PitchRecord.EVENT_INNING_CHANGE) {
                balls = 0
                strikes = 0
                currentInning = record.inning
                currentIsTop = record.isTop
                return@forEachIndexed
            }
            if (record.inning != currentInning || record.isTop != currentIsTop) {
                balls = 0
                strikes = 0
                currentInning = record.inning
                currentIsTop = record.isTop
            }
            if (evType == PitchRecord.EVENT_SUBSTITUTION) {
                transitions[idx]?.updatesForward?.forEach { (order, newPos) ->
                    orderToPos[order] = newPos
                }
                return@forEachIndexed
            }
            if (defenseAttackIsTop != null && record.isTop != defenseAttackIsTop) return@forEachIndexed
            if (evType != PitchRecord.EVENT_AT_BAT && evType != PitchRecord.EVENT_RUNNER && evType != PitchRecord.EVENT_PITCH) return@forEachIndexed
            val effType = PlayClassification.effectivePlayResultType(record)
            val errPos = record.errorFielder ?: record.fielderInvolved.takeIf { effType == "エラー" }
            if (errPos != null && errPos in validFielders) tally(errPos)?.let { it.errors++ }
            val secErrPos = record.secondaryErrorFielder
            if (secErrPos != null && secErrPos in validFielders) tally(secErrPos)?.let { it.errors++ }
            val inferredFinish = if (evType == PitchRecord.EVENT_PITCH) {
                PlayClassification.inferCountFinishDetail(record, balls, strikes)
            } else {
                null
            }
            val detail = record.playResultDetail?.takeIf { it.isNotBlank() } ?: inferredFinish
            if (evType == PitchRecord.EVENT_PITCH && !GameStateReducer.isAtBatFinishedRecord(record, balls, strikes)) {
                when (record.pitchResult) {
                    "ボール" -> balls = (balls + 1).coerceAtMost(3)
                    "ストライク" -> strikes = (strikes + 1).coerceAtMost(2)
                    "ファウル" -> if (strikes < 2) strikes++
                }
                return@forEachIndexed
            }
            if (detail == null) {
                if (evType != PitchRecord.EVENT_RUNNER) {
                    balls = 0
                    strikes = 0
                }
                return@forEachIndexed
            }

            if (evType == PitchRecord.EVENT_RUNNER) {
                val runnerOuts = record.runnerMovements.count { it.isOut }.let { count ->
                    if (count == 0 && record.runnerMovements.isEmpty() && detail in GameStateReducer.RUNNER_OUT_DETAILS) {
                        PlayClassification.computeOutsRecorded(record)
                    } else {
                        count
                    }
                }
                if (runnerOuts > 0) {
                    val seqStr = record.playSequence?.takeIf { it.isNotBlank() }
                        ?: record.runnerOutSequence?.takeIf { it.isNotBlank() }
                    applySequence(
                        seq = parseFielderSequence(seqStr, maxFielders = maxFielders),
                        doublePlayLike = runnerOuts >= 2,
                        outsInPlay = runnerOuts
                    )
                }
                return@forEachIndexed
            }
            balls = 0
            strikes = 0
            val effectiveType = effType ?: when {
                inferredFinish == "四球" -> "四死球"
                inferredFinish != null -> "アウト"
                else -> null
            }
            val batterMovement = record.runnerMovements.find { it.fromBase == 0 }
            val batterIsOut = (effectiveType == "安打" && batterMovement?.isOut == true) ||
                (effectiveType != "安打" && (batterMovement?.isOut ?: (effectiveType == "アウト")))
            val isDp = detail == "併殺打" || detail == "三重殺"
            if (batterIsOut) {
                val seqStr = if (effectiveType == "安打") {
                    record.runnerOutSequence?.takeIf { it.isNotBlank() }
                        ?: record.playSequence?.takeIf { it.isNotBlank() }
                } else {
                    record.playSequence?.takeIf { it.isNotBlank() }
                }
                val seq = parseFielderSequence(seqStr, maxFielders = maxFielders)
                val dpOuts = record.runnerMovements.count { it.isOut }.takeIf { it >= 2 }
                    ?: if (detail == "三重殺") 3 else 2
                when {
                    seq.isNotEmpty() -> applySequence(seq, isDp, dpOuts)
                    detail == "振り逃げ(アウト)" -> {
                        if (isDroppedThirdStrikeTagOut(record.playSequence, record.runnerOutSequence)) {
                            tally(2)?.let { it.putOuts++ }
                        } else {
                            // 経路未設定の振り逃げアウトは標準的な 2-3（捕手補殺・一塁手刺殺）として計上
                            tally(2)?.let { it.assists++ }
                            tally(3)?.let { it.putOuts++ }
                        }
                    }
                    detail in PlayClassification.STRIKEOUT_DETAILS -> tally(2)?.let { it.putOuts++ }
                    record.fielderInvolved in validFielders -> {
                        val f = record.fielderInvolved ?: return@forEachIndexed
                        if (isDp) {
                            tally(f)?.let { it.putOuts += dpOuts }
                        } else if (detail == "ゴロ" || detail in PlayClassification.SAC_HIT_DETAILS) {
                            if (f != 3) tally(f)?.let { it.assists++ }
                            tally(3)?.let { it.putOuts++ }
                        } else {
                            tally(f)?.let { it.putOuts++ }
                        }
                    }
                }
            }
            if (!isDp) {
                val runnerOutsCount = record.runnerMovements.count { it.fromBase > 0 && it.isOut }
                if (runnerOutsCount > 0) {
                    val runnerSeqStr = record.runnerOutSequence?.takeIf { it.isNotBlank() }
                        ?: record.playSequence?.takeIf { !batterIsOut && it.isNotBlank() }
                    applySequence(
                        seq = parseFielderSequence(runnerSeqStr, maxFielders = maxFielders),
                        doublePlayLike = runnerOutsCount >= 2,
                        outsInPlay = runnerOutsCount
                    )
                }
            }
        }
        return byOrder.mapValues { (_, t) -> FieldingSummary(t.putOuts, t.assists, t.errors) }
    }

    internal const val DEFENSE_ONLY_ORDER_BASE = 1001
    internal val UNIFIED_SEQ_DELIMITER_REGEX = Regex("[-・.→]")
    internal val THROW_SEQ_DELIMITER_REGEX = Regex("[-→]")

    internal fun splitPlaySequenceParts(seq: String?): List<String> {
        if (seq.isNullOrBlank()) return emptyList()
        val throwParts = seq.split(THROW_SEQ_DELIMITER_REGEX).filter { it.isNotBlank() }
        if (throwParts.size >= 2) return throwParts
        return seq.split(UNIFIED_SEQ_DELIMITER_REGEX).filter { it.isNotBlank() }
    }

    internal val DEFENSE_POS_TOKEN_REGEX = Regex("(ピッチャー|キャッチャー|ファースト|セカンド|サード|ショート|レフト|センター|ライト|一塁手?|二塁手?|三塁手?|遊撃手|左翼手|中堅手|右翼手|中セン|中堅|投手|捕手|10|DH|1B|2B|3B|SS|LF|CF|RF|[投捕一二三遊左中右]|[1-9]|(?<![A-Za-z])[PC](?![A-Za-z]))")

    internal fun extractPositionTokenBeforeArrow(memo: String): Int? {
        val before = memo.substringBefore("→").trim()
        resolveDefensePositionNumber(before)?.let { return it }
        val match = DEFENSE_POS_TOKEN_REGEX.findAll(before).lastOrNull()?.value ?: return null
        return resolveDefensePositionNumber(match)
    }

    internal fun extractPositionTokenAfterArrow(memo: String): Int? {
        val after = memo.substringAfter("→").trim()
        resolveDefensePositionNumber(after)?.let { return it }
        val match = DEFENSE_POS_TOKEN_REGEX.find(after)?.value ?: return null
        return resolveDefensePositionNumber(match)
    }

    internal fun resolveDefensePositionNumber(position: String?): Int? {
        val normalized = position?.trim()?.uppercase() ?: return null
        return when (normalized) {
            "1", "投", "ピッチャー", "投手", "P" -> 1
            "2", "捕", "キャッチャー", "捕手", "C" -> 2
            "3", "一", "ファースト", "一塁", "一塁手", "1B" -> 3
            "4", "二", "セカンド", "二塁", "二塁手", "2B" -> 4
            "5", "三", "サード", "三塁", "三塁手", "3B" -> 5
            "6", "遊", "ショート", "遊撃手", "SS" -> 6
            "7", "左", "レフト", "左翼手", "LF" -> 7
            "8", "中", "センター", "中堅手", "中堅", "CF" -> 8
            "9", "右", "ライト", "右翼手", "RF" -> 9
            "10", "中セン" -> 10
            else -> null
        }
    }
}

internal fun isDroppedThirdStrikeTagOut(playSequence: String?, runnerOutSequence: String?): Boolean =
    playSequence == "2" || runnerOutSequence == "T.O"
