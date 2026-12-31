@file:Suppress("MatchingDeclarationName")
package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.ScorebookSymbols
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.ui.detail.ScorebookConfig

import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.MutableCellBuilder
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.OrderStatsTally
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.PASS_THROUGH_2ND
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.PASS_THROUGH_3RD
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.ScoreSheetBuildContext

private val ORDER_PREFIX_REGEX = Regex("""^\(\d+\)""")

internal fun ScoreSheetModelBuilder.processRunnerEvent(ctx: ScoreSheetBuildContext, record: PitchRecord) {
    if (PlayClassification.isTieBreakerRecord(record)) {
        applyTieBreakerPlacement(ctx, record)
        return
    }
    val isSimplePickoff = record.pitchResult == "牽制" &&
        record.playResultType != "アウト" &&
        record.playResultDetail !in setOf("牽制死", "けん制悪送球")
    if (isSimplePickoff) {
        ctx.pendingPitchSymbols.add(ctx.symbols.pickoff)
        return
    }
    if (GameStateReducer.isCountedPitch(record)) {
        ctx.inningPitchCount++
        ctx.pendingAtBatPitches++
        if (record.playResultDetail == "ファウル落球エラー" || record.pitchResult == "ファウル") {
            ctx.pendingPitchSymbols.add(ctx.symbols.foul)
        }
    }
    val expectedBatterOrder = (ctx.simulatedBatterIndex % ctx.orderCount) + 1
    val runnerBatterOrder = record.battingOrder?.takeIf { it in 1..ctx.orderCount } ?: expectedBatterOrder
    val isBattedAroundOnRunnerEvent = expectedBatterOrder in ctx.ordersSeenInCol &&
        (record.battingOrder == null || record.battingOrder == expectedBatterOrder)
    if (isBattedAroundOnRunnerEvent) {
        ctx.currentCol++
        ctx.ordersSeenInCol.clear()
        ctx.colToInning[ctx.currentCol] = ctx.currentInning
    }
    val runnerEffType = GameStateReducer.effectivePlayResultType(record)
    if (runnerEffType == "エラー" || record.errorFielder != null) {
        ctx.colToInning.putIfAbsent(ctx.currentCol, ctx.currentInning)
        ctx.errorsByCol[ctx.currentCol] = (ctx.errorsByCol[ctx.currentCol] ?: 0) + 1
    }
    if (record.secondaryErrorFielder != null) {
        ctx.colToInning.putIfAbsent(ctx.currentCol, ctx.currentInning)
        ctx.errorsByCol[ctx.currentCol] = (ctx.errorsByCol[ctx.currentCol] ?: 0) + 1
    }
    val detail = record.playResultDetail ?: ""
    val isRunnerUnearnedEvent = detail in PlayClassification.RUNNER_UNEARNED_ADVANCE_DETAILS ||
        !record.isEarnedRun
    val baseCode = resolveRunnerEventBaseCode(detail, ctx.symbols)
    if (record.runsScored > 0) {
        ctx.colToInning.putIfAbsent(ctx.currentCol, ctx.currentInning)
        ctx.runsByCol[ctx.currentCol] = (ctx.runsByCol[ctx.currentCol] ?: 0) + record.runsScored
    }
    val runnerOutSeq = record.runnerOutSequence?.takeIf { it.isNotBlank() }
        ?: record.playSequence?.takeIf { it.isNotBlank() }
    val causeText = if (detail in listOf("重盗", "ボーク", "ボールデッド")) {
        baseCode
    } else {
        "($runnerBatterOrder)$baseCode"
    }

    if (record.runnerMovements.isNotEmpty()) {
        applyRunnerEventMovements(ctx, record, detail, runnerBatterOrder, isRunnerUnearnedEvent, runnerOutSeq, causeText)
    } else {
        applyLegacyRunnerEvent(ctx, record, detail, isRunnerUnearnedEvent, causeText)
    }

    if (ctx.outsInHalf >= 3) {
        ctx.flushPendingPitches()
        ctx.finalizeInningLob()
        ctx.outsInHalf = 0
    }
}

internal fun ScoreSheetModelBuilder.applyTieBreakerPlacement(ctx: ScoreSheetBuildContext, record: PitchRecord) {
    ctx.colToInning.putIfAbsent(ctx.currentCol, ctx.currentInning)
    if (record.outsBefore >= 1) {
        ctx.outsInHalf = maxOf(ctx.outsInHalf, record.outsBefore.coerceIn(1, 2))
    } else if (record.runnerStatusAfter.contains("一死") || record.memo.contains("一死")) {
        ctx.outsInHalf = maxOf(ctx.outsInHalf, 1)
    }
    val usedOrders = mutableSetOf<Int>()
    val sortedMovements = record.runnerMovements.sortedBy { it.toBase }
    sortedMovements.forEachIndexed { offset, mv ->
        // 試合終了後の currentLineups は代走・リエントリーで打順が変わっていることがあるため、
        // まず再生済みの過去打席セル（直近列優先）から配置時点の実打順を解決し、同一TB内の打順衝突も防ぐ。
        val recentCellOrder = ctx.cellMap.values
            .filter { it.batterId == mv.playerId && it.battingOrder in 1..ctx.orderCount && it.battingOrder !in usedOrders }
            .maxByOrNull { it.column }
            ?.battingOrder
        val historyOrder = ctx.orderToPlayerIds.entries
            .firstOrNull { (ord, ids) -> ord in 1..ctx.orderCount && ord !in usedOrders && mv.playerId in ids }
            ?.key
        val lineupOrder = ctx.currentLineups
            .find { it.playerId == mv.playerId }
            ?.battingOrder
            ?.takeIf { it in 1..ctx.orderCount && it !in usedOrders }
        val fallbackOrder = record.battingOrder
            ?.takeIf { it in 1..ctx.orderCount }
            ?.let { baseOrder ->
                val computed = ((baseOrder - 2 - offset) % ctx.orderCount + ctx.orderCount) % ctx.orderCount + 1
                computed.takeIf { it !in usedOrders }
            }
        val order = recentCellOrder ?: historyOrder ?: lineupOrder ?: fallbackOrder ?: return@forEachIndexed
        usedOrders.add(order)
        ctx.ensurePlayerInOrder(order, mv.playerId)
        val key = ctx.currentCol to order
        val cell = ctx.cellMap.getOrPut(key) {
            MutableCellBuilder(
                column = ctx.currentCol,
                battingOrder = order,
                inning = ctx.currentInning,
                batterId = mv.playerId,
                pitchSymbols = emptyList(),
                isSubstitutionBoundary = false
            )
        }
        // タイブレーク配置走者は常に非自責（ordersSeenInCol は汚さず1打席目での不要な列分割を防ぐ）
        cell.isEarnedRun = false
        when (mv.toBase) {
            1 -> {
                cell.dest1Cause = "TB"
                ctx.base1Key = key
                ctx.runnerPlayerToKey[mv.playerId] = key
            }
            2 -> {
                cell.dest2Cause = "TB"
                ctx.base2Key = key
                ctx.runnerPlayerToKey[mv.playerId] = key
            }
            3 -> {
                cell.dest3Cause = "TB"
                ctx.base3Key = key
                ctx.runnerPlayerToKey[mv.playerId] = key
            }
        }
    }
}

internal fun ScoreSheetModelBuilder.resolveRunnerEventBaseCode(detail: String, symbols: ScorebookSymbols): String = when (detail) {
    "盗塁" -> symbols.stolenBase
    "ディレードスチール" -> symbols.doubleSteal
    "重盗" -> symbols.doubleSteal
    "盗塁+送球エラー" -> "${symbols.stolenBase}+${symbols.error}"
    "暴投" -> symbols.wildPitch
    "捕逸" -> symbols.passedBall
    "ボーク" -> symbols.balk
    "ボールデッド" -> symbols.ballDead
    "牽制死" -> symbols.pickoff
    "盗塁死" -> symbols.caughtStealing
    "挟殺死", "挟殺(アウト)", "挟殺", "オーバーラン死", "走塁死" -> symbols.touchOut
    "離塁アウト" -> "AP"
    "守備妨害" -> symbols.illegalPlay
    "走塁妨害" -> symbols.obstruction
    "けん制悪送球" -> "${symbols.pickoff}${symbols.error}"
    "送球エラー進塁", "挟殺エラー" -> symbols.error
    "送球間進塁", "その他進塁" -> "進"
    else -> "進"
}

@Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
internal fun ScoreSheetModelBuilder.applyRunnerEventMovements(
    ctx: ScoreSheetBuildContext,
    record: PitchRecord,
    detail: String,
    runnerBatterOrder: Int,
    isRunnerUnearnedEvent: Boolean,
    runnerOutSeq: String?,
    causeText: String
) {
    var next1: Pair<Int, Int>? = null
    var next2: Pair<Int, Int>? = null
    var next3: Pair<Int, Int>? = null
    var localOuts = ctx.outsInHalf
    var lastOutCell: MutableCellBuilder? = null
    val movedFromBases = mutableSetOf<Int>()
    var eventDsGroupId: Int? = null

    val stolenRunners = record.runnerMovements.filter { PlayClassification.isStolenBaseMovement(record, it) }
    for (mv in stolenRunners) {
        val stealOrder = when (mv.fromBase) {
            1 -> ctx.base1Key
            2 -> ctx.base2Key
            3 -> ctx.base3Key
            else -> ctx.runnerPlayerToKey[mv.playerId]
        }?.second ?: ctx.orderToPlayerIds.entries.firstOrNull { mv.playerId in it.value }?.key
        if (stealOrder != null) {
            ctx.orderStatsMap.getOrPut(stealOrder) { OrderStatsTally() }.stolenBases++
        }
    }

    for (mv in record.runnerMovements) {
        movedFromBases.add(mv.fromBase)
        val key = when (mv.fromBase) {
            1 -> ctx.base1Key
            2 -> ctx.base2Key
            3 -> ctx.base3Key
            else -> ctx.runnerPlayerToKey[mv.playerId]
        } ?: continue
        val cell = ctx.cellMap[key] ?: continue
        if (record.isPending) cell.isPending = true
        // Q8: 「重盗・ボーク・ボールデッド」のみ (n) 省略、それ以外は統一して (n) 付与
        val needsOrderPrefix = detail !in setOf("重盗", "ボーク", "ボールデッド")
        val mvCause = when {
            mv.cause.isBlank() && mv.isOut && runnerOutSeq != null ->
                if (needsOrderPrefix) "($runnerBatterOrder)$runnerOutSeq" else runnerOutSeq
            mv.cause.isBlank() -> causeText
            needsOrderPrefix && !ORDER_PREFIX_REGEX.containsMatchIn(mv.cause) -> "($runnerBatterOrder)${mv.cause}"
            else -> mv.cause
        }

        if (mv.isOut) {
            localOuts++
            cell.isOut = true
            cell.outCount = mv.outCount ?: localOuts
            if (detail == "重盗") {
                val gid = eventDsGroupId ?: (ctx.nextDoubleStealGroupId++).also { eventDsGroupId = it }
                cell.isDoubleStealPart = true
                cell.doubleStealGroupId = gid
            }
            // Q7: 牽制死は帰塁先の元の塁（fromBase）の小部屋へ記入する
            cell.outOnBase = if (detail == "牽制死") {
                mv.fromBase.coerceIn(1, 3)
            } else if (mv.toBase in 2..4) {
                mv.toBase
            } else {
                (mv.fromBase + 1).coerceIn(2, 4)
            }
            if (cell.outText.isNullOrBlank()) cell.outText = mvCause
            when (cell.outOnBase) {
                1 -> cell.dest1Cause = appendAdvanceCause(cell.dest1Cause, mvCause)
                2 -> cell.dest2Cause = appendAdvanceCause(cell.dest2Cause, mvCause)
                3 -> cell.dest3Cause = appendAdvanceCause(cell.dest3Cause, mvCause)
                4 -> cell.destHCause = appendAdvanceCause(cell.destHCause, mvCause)
            }
            lastOutCell = cell
        } else {
            if (detail == "重盗" && mv.toBase > mv.fromBase) {
                val gid = eventDsGroupId ?: (ctx.nextDoubleStealGroupId++).also { eventDsGroupId = it }
                cell.isDoubleStealPart = true
                cell.doubleStealGroupId = gid
            }
            if (detail == "挟殺エラー" && mv.toBase == mv.fromBase) {
                when (mv.fromBase) {
                    1 -> cell.dest1Cause = appendAdvanceCause(cell.dest1Cause, mvCause)
                    2 -> cell.dest2Cause = appendAdvanceCause(cell.dest2Cause, mvCause)
                    3 -> cell.dest3Cause = appendAdvanceCause(cell.dest3Cause, mvCause)
                }
            }
            when (mv.toBase) {
                1 -> next1 = key
                2 -> {
                    if (mv.fromBase < 2) cell.dest2Cause = appendAdvanceCause(cell.dest2Cause, mvCause)
                    next2 = key
                }
                3 -> {
                    if (mv.fromBase < 2 && cell.dest2Cause == null) cell.dest2Cause = PASS_THROUGH_2ND
                    if (mv.fromBase < 3) cell.dest3Cause = appendAdvanceCause(cell.dest3Cause, mvCause)
                    next3 = key
                }
                4 -> {
                    if (mv.fromBase < 2 && cell.dest2Cause == null) cell.dest2Cause = PASS_THROUGH_2ND
                    if (mv.fromBase < 3 && cell.dest3Cause == null) cell.dest3Cause = PASS_THROUGH_3RD
                    cell.destHCause = appendAdvanceCause(cell.destHCause, mvCause)
                    cell.scored = true
                    if (isRunnerUnearnedEvent || !ctx.isCurrentRunEarned(mv.playerId)) cell.isEarnedRun = false
                }
            }
        }
    }
    // 未記載の既存走者を保持し、移動先と衝突する場合は空き塁へ押し出す（サイレント消失防止）
    fun placePreserved(preferredBase: Int, key: Pair<Int, Int>) {
        when (preferredBase) {
            1 -> when {
                next1 == null -> next1 = key
                next2 == null -> next2 = key
                next3 == null -> next3 = key
            }
            2 -> when {
                next2 == null -> next2 = key
                next3 == null -> next3 = key
            }
            3 -> if (next3 == null) next3 = key
        }
    }
    if (3 !in movedFromBases) ctx.base3Key?.let { placePreserved(3, it) }
    if (2 !in movedFromBases) ctx.base2Key?.let { placePreserved(2, it) }
    if (1 !in movedFromBases) ctx.base1Key?.let { placePreserved(1, it) }
    ctx.base1Key = next1
    ctx.base2Key = next2
    ctx.base3Key = next3
    ctx.outsInHalf = localOuts
    if (ctx.outsInHalf >= 3) {
        lastOutCell?.isInningEnd = true
    }
}

@Suppress("CyclomaticComplexMethod")
internal fun ScoreSheetModelBuilder.applyLegacyRunnerEvent(
    ctx: ScoreSheetBuildContext,
    record: PitchRecord,
    detail: String,
    isRunnerUnearnedEvent: Boolean,
    causeText: String
) {
    val b1 = record.runnerStatusBefore.getOrNull(0) == '1'
    val b2 = record.runnerStatusBefore.getOrNull(1) == '1'
    val b3 = record.runnerStatusBefore.getOrNull(2) == '1'
    val a1 = record.runnerStatusAfter.getOrNull(0) == '1'
    val a2 = record.runnerStatusAfter.getOrNull(1) == '1'
    val a3 = record.runnerStatusAfter.getOrNull(2) == '1'

    if (detail in GameStateReducer.RUNNER_OUT_DETAILS) {
        ctx.outsInHalf++
        var outCell: MutableCellBuilder? = null
        val b3k = ctx.base3Key
        val b2k = ctx.base2Key
        val b1k = ctx.base1Key
        when {
            b3 && !a3 && b3k != null -> {
                outCell = ctx.cellMap[b3k]?.apply {
                    isOut = true; outText = causeText; outCount = ctx.outsInHalf; outOnBase = 4; destHCause = causeText
                    if (record.isPending) isPending = true
                }
                ctx.base3Key = null
            }
            b2 && !a2 && !a3 && b2k != null -> {
                outCell = ctx.cellMap[b2k]?.apply {
                    isOut = true; outText = causeText; outCount = ctx.outsInHalf; outOnBase = 3; dest3Cause = causeText
                    if (record.isPending) isPending = true
                }
                ctx.base2Key = null
            }
            b1 && !a1 && !a2 && b1k != null -> {
                outCell = ctx.cellMap[b1k]?.apply {
                    isOut = true; outText = causeText; outCount = ctx.outsInHalf; outOnBase = 2; dest2Cause = causeText
                    if (record.isPending) isPending = true
                }
                ctx.base1Key = null
            }
        }
        if (ctx.outsInHalf >= 3) outCell?.isInningEnd = true
    } else {
        val b3k = ctx.base3Key
        val b3Scored = b3 && !a3 && record.runsScored > 0
        if (b3Scored && b3k != null) {
            ctx.cellMap[b3k]?.apply {
                destHCause = causeText
                scored = true
                if (isRunnerUnearnedEvent || !ctx.isCurrentRunEarned(batterId)) isEarnedRun = false
                if (record.isPending) isPending = true
            }
            ctx.base3Key = null
        }
        val b2k = ctx.base2Key
        val b2To3 = b2 && !a2 && a3
        if (b2To3 && b2k != null) {
            ctx.cellMap[b2k]?.apply {
                dest3Cause = causeText
                if (record.isPending) isPending = true
            }
            ctx.base3Key = b2k
            ctx.base2Key = null
        }
        val b1k = ctx.base1Key
        val b1To2 = b1 && !a1 && a2
        if (b1To2 && b1k != null) {
            ctx.cellMap[b1k]?.apply {
                dest2Cause = causeText
                if (record.isPending) isPending = true
            }
            ctx.base2Key = b1k
            ctx.base1Key = null
        }
        if (detail in PlayClassification.STEAL_EVENT_DETAILS) {
            val stolenOrders = buildList {
                if (b3Scored && b3k != null) add(b3k.second)
                if (b2To3 && b2k != null) add(b2k.second)
                if (b1To2 && b1k != null) add(b1k.second)
            }.distinct()
            if (stolenOrders.isNotEmpty()) {
                stolenOrders.forEach { order ->
                    ctx.orderStatsMap.getOrPut(order) { OrderStatsTally() }.stolenBases++
                }
            } else {
                val stealOrder = record.battingOrder?.takeIf { it in 1..ctx.orderCount }
                    ?: ctx.base2Key?.second ?: ctx.base1Key?.second ?: ctx.base3Key?.second
                    ?: ((ctx.simulatedBatterIndex % ctx.orderCount) + 1)
                ctx.orderStatsMap.getOrPut(stealOrder) { OrderStatsTally() }.stolenBases++
            }
        }
    }
}
