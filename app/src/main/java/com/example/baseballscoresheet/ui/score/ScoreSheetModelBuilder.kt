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

internal object ScoreSheetModelBuilder {

    /**
     * 早稲田式スコアシート描画用モデルを構築する（先攻または後攻1ページ分）
     */
    fun buildScoreSheetModel(
        isTop: Boolean,
        game: Game,
        visitorTeam: Team?,
        homeTeam: Team?,
        lineups: List<GameLineup>,
        allPlayers: List<Player>,
        pitchRecords: List<PitchRecord>,
        overrideInnings: Int? = null
    ): ScoreSheetModel {
        val liveState = GameStateReducer.reduceGameState(game, lineups, pitchRecords)
        val sortedRecords = pitchRecords.sortedBy { it.id }
        val teamRecords = sortedRecords.filter { it.isTop == isTop }

        val activeTeamId = if (isTop) game.visitorTeamId else game.homeTeamId
        val opponentTeamId = if (isTop) game.homeTeamId else game.visitorTeamId

        val currentLineups = GameStateReducer.getTeamOrder(lineups, activeTeamId)
        val teamPlayers = allPlayers.filter { it.teamId == activeTeamId }
        val opponentPlayers = allPlayers.filter { it.teamId == opponentTeamId }

        val defaultOrderCount = if (game.isTeeBall || game.isTossBall) 10 else 9
        val maxLineupOrder = currentLineups.maxOfOrNull { it.battingOrder } ?: defaultOrderCount
        val maxRecordedOrder = teamRecords.mapNotNull { it.battingOrder }.maxOrNull() ?: defaultOrderCount
        val orderCount = maxOf(defaultOrderCount, maxLineupOrder, maxRecordedOrder)

        val ctx = ScoreSheetBuildContext(
            isTop = isTop,
            game = game,
            lineups = lineups,
            allPlayers = allPlayers,
            currentLineups = currentLineups,
            teamPlayers = teamPlayers,
            opponentPlayers = opponentPlayers,
            orderCount = orderCount
        )

        for (record in sortedRecords) {
            processRecord(ctx, record)
        }

        if (game.isFinished) {
            ctx.finalizeInningLob()
        }
        ctx.flushPendingPitches()

        currentLineups.forEach { l ->
            val list = ctx.orderToPlayerIds.getOrPut(l.battingOrder) { mutableListOf() }
            if (l.playerId !in list) list.add(l.playerId)
        }

        return buildFinalScoreSheetModel(
            ctx = ctx,
            liveState = liveState,
            sortedRecords = sortedRecords,
            teamRecords = teamRecords,
            visitorTeam = visitorTeam,
            homeTeam = homeTeam,
            overrideInnings = overrideInnings
        )
    }

    private class ScoreSheetBuildContext(
        val isTop: Boolean,
        val game: Game,
        val lineups: List<GameLineup>,
        val allPlayers: List<Player>,
        val currentLineups: List<GameLineup>,
        val teamPlayers: List<Player>,
        val opponentPlayers: List<Player>,
        val orderCount: Int
    ) {
        val symbols = ScorebookConfig.symbols
        val defensePlayerIds: Set<Long> = opponentPlayers.map { it.id }.toSet()
        val battingPlayerIds: Set<Long> = teamPlayers.map { it.id }.toSet()

        val orderToPlayerIds: MutableMap<Int, MutableList<Long>> =
            (1..orderCount).associateWith { mutableListOf<Long>() }.toMutableMap().also { map ->
                currentLineups.filter { it.isStarter }.forEach { l ->
                    val list = map.getOrPut(l.battingOrder) { mutableListOf() }
                    if (l.playerId !in list) list.add(l.playerId)
                }
            }

        val cellMap = mutableMapOf<Pair<Int, Int>, MutableCellBuilder>()
        val colToInning = mutableMapOf<Int, Int>()
        val ordersSeenInCol = mutableSetOf<Int>()
        val pendingPitchSymbols = mutableListOf<String>()
        val runnerPlayerToKey = mutableMapOf<Long, Pair<Int, Int>>()
        val pendingDefenseChanges = mutableListOf<String>()
        val errorsByCol = mutableMapOf<Int, Int>()
        val pitchesByCol = mutableMapOf<Int, Int>()
        val runsByCol = mutableMapOf<Int, Int>()
        val orderStatsMap = mutableMapOf<Int, OrderStatsTally>()

        var currentInning = 1
        var currentCol = 0
        var simulatedBatterIndex = 0
        var balls = 0
        var strikes = 0
        var base1Key: Pair<Int, Int>? = null
        var base2Key: Pair<Int, Int>? = null
        var base3Key: Pair<Int, Int>? = null
        var outsInHalf = 0
        var inningPitchCount = 0
        var lastPitcherId: Long? = null
        var pendingAtBatPitches = 0
        var nextDoublePlayGroupId = 1
        var nextDoubleStealGroupId = 1

        fun finalizeInningLob() {
            base1Key?.let { cellMap[it]?.isLeftOnBase = true }
            base2Key?.let { cellMap[it]?.isLeftOnBase = true }
            base3Key?.let { cellMap[it]?.isLeftOnBase = true }
            base1Key = null
            base2Key = null
            base3Key = null
            runnerPlayerToKey.clear()
        }

        fun resolveOrderForRecord(record: PitchRecord): Int {
            record.battingOrder?.let { if (it in 1..orderCount) return it }
            val foundLineup = currentLineups.find { it.playerId == record.batterId }
            if (foundLineup != null && foundLineup.battingOrder in 1..orderCount) {
                return foundLineup.battingOrder
            }
            return (simulatedBatterIndex % orderCount) + 1
        }

        fun ensurePlayerInOrder(order: Int, playerId: Long): Boolean {
            if (playerId <= 0L) return false
            val list = orderToPlayerIds.getOrPut(order) { mutableListOf() }
            if (playerId !in list) {
                val hadOther = list.isNotEmpty()
                list.add(playerId)
                return hadOther
            }
            return list.indexOf(playerId) > 0
        }

        fun flushPendingPitches() {
            if (pendingAtBatPitches > 0) {
                colToInning.putIfAbsent(currentCol, currentInning)
                pitchesByCol[currentCol] = (pitchesByCol[currentCol] ?: 0) + pendingAtBatPitches
                pendingAtBatPitches = 0
            }
        }
    }

    private fun processRecord(ctx: ScoreSheetBuildContext, record: PitchRecord) {
        val evType = GameStateReducer.resolveEventType(record)

        if (evType == PitchRecord.EVENT_INNING_CHANGE) {
            if (record.isTop != ctx.isTop) {
                ctx.flushPendingPitches()
                ctx.finalizeInningLob()
                ctx.outsInHalf = 0
                ctx.inningPitchCount = 0
                ctx.balls = 0
                ctx.strikes = 0
                ctx.pendingPitchSymbols.clear()
            }
            return
        }

        if (evType == PitchRecord.EVENT_SUBSTITUTION &&
            record.playResultDetail in setOf("守備交代", "守備変更")
        ) {
            processDefenseSubstitution(ctx, record)
        }

        if (record.isTop != ctx.isTop) return

        val safeRecordInning = record.inning.coerceIn(1, 30)
        if (safeRecordInning > ctx.currentInning) {
            ctx.flushPendingPitches()
            ctx.finalizeInningLob()
            ctx.currentCol += (safeRecordInning - ctx.currentInning)
            ctx.currentInning = safeRecordInning
            ctx.ordersSeenInCol.clear()
            ctx.outsInHalf = 0
            ctx.inningPitchCount = 0
            ctx.balls = 0
            ctx.strikes = 0
            ctx.pendingPitchSymbols.clear()
        }

        if (evType == PitchRecord.EVENT_SUBSTITUTION) {
            processBattingSubstitution(ctx, record)
            return
        }

        if (evType == PitchRecord.EVENT_RUNNER) {
            processRunnerEvent(ctx, record)
            return
        }

        accumulatePitchCountAndSymbol(ctx, record, evType)
        val atBatDone = GameStateReducer.isAtBatFinishedRecord(record, ctx.balls, ctx.strikes)
        if (!atBatDone) {
            when (record.pitchResult) {
                "ボール" -> ctx.balls = (ctx.balls + 1).coerceAtMost(3)
                "ストライク" -> ctx.strikes = (ctx.strikes + 1).coerceAtMost(2)
                "ファウル" -> if (ctx.strikes < 2) ctx.strikes++
            }
            return
        }

        processAtBatCompletion(ctx, record, evType)
    }

    private fun processDefenseSubstitution(ctx: ScoreSheetBuildContext, record: PitchRecord) {
        val targetId = record.subNewPlayerId ?: record.batterId
        val isDefenseSub = (targetId in ctx.defensePlayerIds) ||
            (record.isTop != ctx.isTop && targetId !in ctx.battingPlayerIds)
        if (!isDefenseSub) return

        val memoPos = record.memo.substringAfter("→", "").trim().takeIf { it.isNotEmpty() }
        val validFielders = PlayClassification.validFielderRange(ctx.game.isTeeBall, ctx.game.isTossBall)
        val posNum = resolveDefensePositionNumber(memoPos)
            ?: record.fielderInvolved?.takeIf { it in validFielders }
            ?: resolveDefensePositionNumber(ctx.lineups.find { it.playerId == targetId }?.position)
        val targetPlayer = ctx.opponentPlayers.find { it.id == targetId }
            ?: ctx.allPlayers.find { it.id == targetId }
        val shortName = targetPlayer?.name?.trim()
            ?.split(Regex("[\\s　]+"))
            ?.firstOrNull()
            ?.take(4)
        val label = listOfNotNull(
            posNum?.toString(),
            shortName?.takeIf { it.isNotBlank() }
        ).joinToString(" ")
        if (posNum != 1 && label.isNotBlank() && label !in ctx.pendingDefenseChanges) {
            ctx.pendingDefenseChanges.add(label)
        }
    }

    private fun processBattingSubstitution(ctx: ScoreSheetBuildContext, record: PitchRecord) {
        val newId = record.subNewPlayerId
        if (record.subBase != null) {
            val oldKey = when (record.subBase) {
                1 -> ctx.base1Key
                2 -> ctx.base2Key
                3 -> ctx.base3Key
                else -> null
            }
            if (newId != null && oldKey != null) {
                if (record.batterId > 0L) {
                    ctx.runnerPlayerToKey.remove(record.batterId)
                }
                ctx.runnerPlayerToKey[newId] = oldKey
                ctx.ensurePlayerInOrder(oldKey.second, newId)
                ctx.cellMap[oldKey]?.let { existingCell ->
                    val prev = existingCell.battingSubLabel?.takeIf { it.isNotBlank() }
                    existingCell.battingSubLabel = if (prev != null && !prev.endsWith(ctx.symbols.pinchRunner)) {
                        "${prev}→${ctx.symbols.pinchRunner}"
                    } else {
                        ctx.symbols.pinchRunner
                    }
                }
            }
        } else if (record.playResultDetail == "代打") {
            val subOrder = record.battingOrder
            if (subOrder != null && subOrder in 1..ctx.orderCount) {
                if (record.batterId > 0L) ctx.ensurePlayerInOrder(subOrder, record.batterId)
                if (newId != null && newId > 0L) ctx.ensurePlayerInOrder(subOrder, newId)
            }
        }
    }

    private fun processRunnerEvent(ctx: ScoreSheetBuildContext, record: PitchRecord) {
        if (record.playResultDetail == "タイブレーク配置") {
            applyTieBreakerPlacement(ctx, record)
            return
        }
        if (record.pitchResult == "牽制") {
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
        val runnerBatterOrder = record.battingOrder?.takeIf { it in 1..ctx.orderCount }
            ?: ((ctx.simulatedBatterIndex % ctx.orderCount) + 1)
        val isRunnerUnearnedEvent = detail in setOf("送球エラー進塁", "けん制悪送球", "盗塁+送球エラー", "挟殺エラー", "捕逸") ||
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

    private fun applyTieBreakerPlacement(ctx: ScoreSheetBuildContext, record: PitchRecord) {
        ctx.colToInning.putIfAbsent(ctx.currentCol, ctx.currentInning)
        if (record.outsBefore >= 1 || record.memo.contains("一死")) {
            ctx.outsInHalf = maxOf(ctx.outsInHalf, 1)
        }
        for (mv in record.runnerMovements) {
            val order = ctx.currentLineups.find { it.playerId == mv.playerId }?.battingOrder
                ?.takeIf { it in 1..ctx.orderCount }
                ?: ctx.orderToPlayerIds.entries.firstOrNull { mv.playerId in it.value }?.key
                ?: continue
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
            ctx.ordersSeenInCol.add(order)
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

    private fun resolveRunnerEventBaseCode(detail: String, symbols: ScorebookSymbols): String = when (detail) {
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
        "挟殺死", "オーバーラン死", "走塁死" -> symbols.touchOut
        "離塁アウト" -> "AP"
        "守備妨害" -> symbols.illegalPlay
        "走塁妨害" -> symbols.obstruction
        "けん制悪送球" -> "${symbols.pickoff}${symbols.error}"
        "送球エラー進塁", "挟殺エラー" -> symbols.error
        "送球間進塁", "その他進塁" -> "進"
        else -> "進"
    }

    private fun applyRunnerEventMovements(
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
            val needsOrderPrefix = if (mv.isOut) {
                detail in GameStateReducer.RUNNER_OUT_DETAILS
            } else {
                detail in setOf(
                    "盗塁", "ディレードスチール", "盗塁+送球エラー",
                    "暴投", "捕逸", "けん制悪送球", "送球エラー進塁"
                )
            }
            val mvCause = when {
                mv.cause.isBlank() && mv.isOut && runnerOutSeq != null ->
                    if (detail in GameStateReducer.RUNNER_OUT_DETAILS) "($runnerBatterOrder)$runnerOutSeq" else runnerOutSeq
                mv.cause.isBlank() -> causeText
                needsOrderPrefix && !mv.cause.startsWith("(") -> "($runnerBatterOrder)${mv.cause}"
                else -> mv.cause
            }

            if (mv.isOut) {
                localOuts++
                cell.isOut = true
                cell.outCount = mv.outCount ?: localOuts
                cell.outOnBase = if (mv.toBase in 2..4) mv.toBase else (mv.fromBase + 1).coerceIn(2, 4)
                if (cell.outText.isNullOrBlank()) cell.outText = mvCause
                when (cell.outOnBase) {
                    2 -> if (cell.dest2Cause == null) cell.dest2Cause = mvCause
                    3 -> if (cell.dest3Cause == null) cell.dest3Cause = mvCause
                    4 -> if (cell.destHCause == null) cell.destHCause = mvCause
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
                        if (isRunnerUnearnedEvent) cell.isEarnedRun = false
                    }
                }
            }
        }
        if (1 !in movedFromBases && ctx.base1Key != null && next1 == null) next1 = ctx.base1Key
        if (2 !in movedFromBases && ctx.base2Key != null && next2 == null) next2 = ctx.base2Key
        if (3 !in movedFromBases && ctx.base3Key != null && next3 == null) next3 = ctx.base3Key
        ctx.base1Key = next1
        ctx.base2Key = next2
        ctx.base3Key = next3
        ctx.outsInHalf = localOuts
        if (ctx.outsInHalf >= 3) {
            lastOutCell?.isInningEnd = true
        }
    }

    private fun applyLegacyRunnerEvent(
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
                    if (isRunnerUnearnedEvent) isEarnedRun = false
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
                val stealOrder = record.battingOrder?.takeIf { it in 1..ctx.orderCount }
                    ?: ctx.base2Key?.second ?: ctx.base1Key?.second ?: ctx.base3Key?.second
                    ?: ((ctx.simulatedBatterIndex % ctx.orderCount) + 1)
                ctx.orderStatsMap.getOrPut(stealOrder) { OrderStatsTally() }.stolenBases++
            }
        }
    }

    private fun accumulatePitchCountAndSymbol(ctx: ScoreSheetBuildContext, record: PitchRecord, evType: String) {
        if (GameStateReducer.isCountedPitch(record)) {
            ctx.inningPitchCount++
            ctx.pendingAtBatPitches++
        }
        if (evType == PitchRecord.EVENT_PITCH && record.playResultDetail != "申告敬遠") {
            val sym = when (record.pitchResult) {
                "ボール" -> ctx.symbols.ball
                "ストライク" -> {
                    val isSwing = record.pitchSubType == PitchRecord.PITCH_SUB_SWING ||
                        record.playResultDetail in listOf("空振り三振", "三振", "振り逃げ(アウト)", "振り逃げ(セーフ)")
                    when (record.pitchSubType) {
                        PitchRecord.PITCH_SUB_BUNT_SWING -> ctx.symbols.buntSwingStrike
                        PitchRecord.PITCH_SUB_BUNT_FOUL -> ctx.symbols.buntFoul
                        else -> if (isSwing) ctx.symbols.swingingStrike else ctx.symbols.calledStrike
                    }
                }
                "ファウル" -> if (record.pitchSubType == PitchRecord.PITCH_SUB_BUNT_FOUL) ctx.symbols.buntFoul else ctx.symbols.foul
                else -> ""
            }
            if (sym.isNotEmpty()) ctx.pendingPitchSymbols.add(sym)
        }
    }

    private data class RunnerStepResult(
        var next1: Pair<Int, Int>? = null,
        var next2: Pair<Int, Int>? = null,
        var next3: Pair<Int, Int>? = null,
        var localOuts: Int = 0,
        var lastOutCell: MutableCellBuilder? = null,
        val movedFromBases: MutableSet<Int> = mutableSetOf()
    )

    private fun processAtBatCompletion(ctx: ScoreSheetBuildContext, record: PitchRecord, evType: String) {
        val order = ctx.resolveOrderForRecord(record)
        if (order in ctx.ordersSeenInCol) {
            ctx.currentCol++
            ctx.ordersSeenInCol.clear()
        }
        ctx.colToInning[ctx.currentCol] = ctx.currentInning
        ctx.ordersSeenInCol.add(order)
        ctx.flushPendingPitches()

        val isSub = ctx.ensurePlayerInOrder(order, record.batterId)
        val prevCell = ctx.cellMap.entries
            .filter { (k, _) -> k.second == order && k.first < ctx.currentCol }
            .maxByOrNull { (k, _) -> k.first }
            ?.value
        val isSubBoundary = if (prevCell != null) prevCell.batterId != record.batterId else isSub
        val alreadyHasSubLabelInInningOrder = ctx.cellMap.values.any {
            it.inning == ctx.currentInning && it.battingOrder == order && !it.battingSubLabel.isNullOrBlank()
        }

        val inferredFinishDetail = PlayClassification.inferCountFinishDetail(record, ctx.balls, ctx.strikes)
        val effectiveRec = if (record.playResultDetail.isNullOrBlank() && inferredFinishDetail != null) {
            record.copy(playResultDetail = inferredFinishDetail)
        } else {
            record
        }
        tallyOrderBattingStats(ctx, order, effectiveRec, evType)

        val pitcherChangeLabel = resolvePitcherChangeLabel(ctx, record)
        val defenseChangeLabel = ctx.pendingDefenseChanges.takeIf { it.isNotEmpty() }?.let { list ->
            if (list.size <= 2) list.joinToString(" / ") else "${list.take(2).joinToString(" / ")} +他${list.size - 2}名"
        }
        ctx.pendingDefenseChanges.clear()

        val atBatKey = Pair(ctx.currentCol, order)
        val cell = MutableCellBuilder(
            column = ctx.currentCol,
            battingOrder = order,
            inning = ctx.currentInning,
            batterId = record.batterId,
            pitchSymbols = ctx.pendingPitchSymbols.toList(),
            isSubstitutionBoundary = isSubBoundary,
            cumulativePitchCount = if (ctx.inningPitchCount > 0) ctx.inningPitchCount else null,
            pitcherChangeLabel = pitcherChangeLabel,
            defenseChangeLabel = defenseChangeLabel,
            battingSubLabel = if (isSubBoundary && !alreadyHasSubLabelInInningOrder) ctx.symbols.pinchHitter else null
        ).apply {
            isPending = record.isPending
        }
        ctx.cellMap[atBatKey] = cell

        val effType = when {
            inferredFinishDetail == "四球" -> "四死球"
            inferredFinishDetail != null -> "アウト"
            else -> PlayClassification.effectivePlayResultType(record)
        }.orEmpty()
        if (effType == "エラー" || record.errorFielder != null) {
            ctx.errorsByCol[ctx.currentCol] = (ctx.errorsByCol[ctx.currentCol] ?: 0) + 1
        }
        if (record.secondaryErrorFielder != null) {
            ctx.errorsByCol[ctx.currentCol] = (ctx.errorsByCol[ctx.currentCol] ?: 0) + 1
        }
        if (record.runsScored > 0) {
            ctx.runsByCol[ctx.currentCol] = (ctx.runsByCol[ctx.currentCol] ?: 0) + record.runsScored
        }

        val detail = record.playResultDetail?.takeIf { it.isNotBlank() } ?: inferredFinishDetail.orEmpty()
        val isFlyTagUpContext = detail in setOf("フライ", "ファウルフライ", "犠飛", "インフィールドフライ")
        val orderStr = if (isFlyTagUpContext) circledOrderNumber(order) else "($order)"
        val eventDpGroupId = if (detail == "併殺打" || detail == "三重殺") ctx.nextDoublePlayGroupId++ else null

        val step = RunnerStepResult(localOuts = ctx.outsInHalf)
        applyExistingRunnerMovements(ctx, record, order, effType, detail, isFlyTagUpContext, orderStr, eventDpGroupId, step)
        applyBatterResult(ctx, record, cell, atBatKey, effType, detail, orderStr, eventDpGroupId, step)

        if (record.runnerMovements.isNotEmpty()) {
            if (1 !in step.movedFromBases && ctx.base1Key != null && step.next1 == null) step.next1 = ctx.base1Key
            if (2 !in step.movedFromBases && ctx.base2Key != null && step.next2 == null) step.next2 = ctx.base2Key
            if (3 !in step.movedFromBases && ctx.base3Key != null && step.next3 == null) step.next3 = ctx.base3Key
        }
        ctx.base1Key = step.next1
        ctx.base2Key = step.next2
        ctx.base3Key = step.next3
        ctx.outsInHalf = step.localOuts

        ctx.balls = 0
        ctx.strikes = 0
        ctx.pendingPitchSymbols.clear()
        ctx.simulatedBatterIndex = (ctx.simulatedBatterIndex + 1) % ctx.orderCount

        if (ctx.outsInHalf >= 3) {
            step.lastOutCell?.isInningEnd = true
            ctx.finalizeInningLob()
            ctx.outsInHalf = 0
        }
    }

    private fun tallyOrderBattingStats(
        ctx: ScoreSheetBuildContext,
        order: Int,
        effectiveRec: PitchRecord,
        evType: String
    ) {
        val os = ctx.orderStatsMap.getOrPut(order) { OrderStatsTally() }
        if (evType != PitchRecord.EVENT_PITCH && evType != PitchRecord.EVENT_AT_BAT) return

        val isHit = PlayClassification.isHit(effectiveRec)
        val isWalkOrHbp = PlayClassification.isWalkOrHbp(effectiveRec)
        val isInterference = PlayClassification.isInterference(effectiveRec)
        val isSacrifice = PlayClassification.isSacrifice(effectiveRec)
        val isSacFly = PlayClassification.isSacFly(effectiveRec)
        val isStrikeout = PlayClassification.isStrikeout(effectiveRec)
        os.plateAppearances++
        os.rbi += effectiveRec.rbi
        when {
            isHit -> {
                os.atBats++
                os.hits++
                when (effectiveRec.playResultDetail) {
                    "二塁打", "エンタイトル二塁打" -> os.doubles++
                    "三塁打" -> os.triples++
                    "本塁打", "ランニング本塁打" -> os.homeRuns++
                }
            }
            isWalkOrHbp -> os.walks++
            isInterference -> { /* 打撃妨害・走塁妨害は打数に含めない */ }
            isSacrifice -> {
                os.sacrifices++
                if (isSacFly) os.sacrificeFlies++ else os.sacrificeBunts++
            }
            isStrikeout -> {
                os.atBats++
                os.strikeouts++
            }
            else -> os.atBats++
        }
    }

    private fun resolvePitcherChangeLabel(ctx: ScoreSheetBuildContext, record: PitchRecord): String? {
        if (record.pitcherId <= 0L) return null
        var label: String? = null
        if (ctx.lastPitcherId != null && ctx.lastPitcherId != record.pitcherId) {
            val newPitcher = ctx.opponentPlayers.find { it.id == record.pitcherId }
                ?: ctx.allPlayers.find { it.id == record.pitcherId }
            val pLabel = newPitcher?.let {
                if (it.hasUniformNumber) "#${it.uniformNumberDisplay}" else it.name.take(3)
            } ?: ""
            label = "${ctx.symbols.pitcherChange} $pLabel".trim()
        }
        ctx.lastPitcherId = record.pitcherId
        return label
    }

    private fun applyExistingRunnerMovements(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        order: Int,
        effType: String,
        detail: String,
        isFlyTagUpContext: Boolean,
        orderStr: String,
        eventDpGroupId: Int?,
        step: RunnerStepResult
    ) {
        if (record.runnerMovements.isNotEmpty()) {
            for (mv in record.runnerMovements.filter { it.fromBase > 0 }) {
                step.movedFromBases.add(mv.fromBase)
                val rKey = when (mv.fromBase) {
                    1 -> ctx.base1Key
                    2 -> ctx.base2Key
                    3 -> ctx.base3Key
                    else -> ctx.runnerPlayerToKey[mv.playerId]
                } ?: continue
                val rCell = ctx.cellMap[rKey] ?: continue
                val rawCause = if (mv.cause.isBlank() || mv.cause == "$order") orderStr else mv.cause
                val causeLabel = if (isFlyTagUpContext && !mv.isOut && mv.toBase > mv.fromBase &&
                    !mv.scoredByError && (mv.cause.isBlank() || mv.cause == "$order")
                ) {
                    orderStr
                } else {
                    rawCause
                }

                if (mv.isOut) {
                    step.localOuts++
                    rCell.isOut = true
                    rCell.outCount = mv.outCount ?: step.localOuts
                    rCell.outOnBase = if (mv.toBase in 2..4) mv.toBase else (mv.fromBase + 1).coerceIn(2, 4)
                    if (detail == "併殺打") {
                        rCell.isDoublePlayPart = true
                        rCell.doublePlayGroupId = eventDpGroupId
                    }
                    if (detail == "三重殺") {
                        rCell.isTriplePlayPart = true
                        rCell.doublePlayGroupId = eventDpGroupId
                    }
                    if (rCell.outText.isNullOrBlank()) {
                        rCell.outText = when (detail) {
                            "三重殺" -> if (rawCause.contains(ctx.symbols.forceOut) || rawCause.contains(ctx.symbols.touchOut)) rawCause else ctx.symbols.triplePlay
                            "併殺打" -> if (rawCause.contains(ctx.symbols.forceOut) || rawCause.contains(ctx.symbols.touchOut)) rawCause else ctx.symbols.doublePlay
                            else -> causeLabel
                        }
                    }
                    when (rCell.outOnBase) {
                        2 -> if (rCell.dest2Cause == null) rCell.dest2Cause = rCell.outText
                        3 -> if (rCell.dest3Cause == null) rCell.dest3Cause = rCell.outText
                        4 -> if (rCell.destHCause == null) rCell.destHCause = rCell.outText
                    }
                    step.lastOutCell = rCell
                } else {
                    when (mv.toBase) {
                        1 -> step.next1 = rKey
                        2 -> {
                            if (mv.fromBase < 2) rCell.dest2Cause = appendAdvanceCause(rCell.dest2Cause, causeLabel)
                            step.next2 = rKey
                        }
                        3 -> {
                            if (mv.fromBase < 2 && rCell.dest2Cause == null) rCell.dest2Cause = PASS_THROUGH_2ND
                            if (mv.fromBase < 3) rCell.dest3Cause = appendAdvanceCause(rCell.dest3Cause, causeLabel)
                            step.next3 = rKey
                        }
                        4 -> {
                            if (mv.fromBase < 2 && rCell.dest2Cause == null) rCell.dest2Cause = PASS_THROUGH_2ND
                            if (mv.fromBase < 3 && rCell.dest3Cause == null) rCell.dest3Cause = PASS_THROUGH_3RD
                            val isRbiScore = record.rbi > 0 && !mv.scoredByError &&
                                detail !in setOf("エラー", "併殺打", "三重殺", "振り逃げ(セーフ)", "振り逃げ(アウト)")
                            val homeLabel = if (isRbiScore && (mv.cause.isBlank() || mv.cause == "$order")) {
                                circledOrderNumber(order)
                            } else {
                                causeLabel
                            }
                            rCell.destHCause = appendAdvanceCause(rCell.destHCause, homeLabel)
                            rCell.scored = true
                            if (!record.isEarnedRun || mv.scoredByError) rCell.isEarnedRun = false
                        }
                    }
                }
            }
            return
        }

        applyLegacyExistingRunnerMovements(ctx, record, order, effType, detail, orderStr, eventDpGroupId, step)
    }

    private fun applyLegacyExistingRunnerMovements(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        order: Int,
        effType: String,
        detail: String,
        orderStr: String,
        eventDpGroupId: Int?,
        step: RunnerStepResult
    ) {
        val b1 = record.runnerStatusBefore.getOrNull(0) == '1'
        val b2 = record.runnerStatusBefore.getOrNull(1) == '1'
        val b3 = record.runnerStatusBefore.getOrNull(2) == '1'
        val a1 = record.runnerStatusAfter.getOrNull(0) == '1'
        val a2 = record.runnerStatusAfter.getOrNull(1) == '1'
        val a3 = record.runnerStatusAfter.getOrNull(2) == '1'
        val legacyHomeCause = if (
            record.rbi > 0 &&
            detail !in setOf("エラー", "併殺打", "三重殺", "振り逃げ(セーフ)", "振り逃げ(アウト)")
        ) {
            circledOrderNumber(order)
        } else {
            orderStr
        }

        val b1k = ctx.base1Key
        val b2k = ctx.base2Key
        val b3k = ctx.base3Key

        if (effType == "四死球") {
            if (b1 && b2 && b3) {
                b3k?.let {
                    ctx.cellMap[it]?.apply {
                        destHCause = legacyHomeCause
                        scored = true
                        if (!record.isEarnedRun) isEarnedRun = false
                    }
                }
                step.next3 = b2k?.also { ctx.cellMap[it]?.dest3Cause = orderStr }
                step.next2 = b1k?.also { ctx.cellMap[it]?.dest2Cause = orderStr }
            } else if (b1 && b2) {
                step.next3 = b2k?.also { ctx.cellMap[it]?.dest3Cause = orderStr }
                step.next2 = b1k?.also { ctx.cellMap[it]?.dest2Cause = orderStr }
            } else if (b1) {
                step.next3 = b3k
                step.next2 = b1k?.also { ctx.cellMap[it]?.dest2Cause = orderStr }
            } else {
                step.next3 = b3k
                step.next2 = b2k
            }
            return
        }

        var remainingRuns = record.runsScored - (if (detail == "本塁打" || detail == "ランニング本塁打") 1 else 0)
        if (b3 && b3k != null) {
            if (!a3) {
                if (remainingRuns > 0) {
                    ctx.cellMap[b3k]?.apply {
                        destHCause = legacyHomeCause
                        scored = true
                        if (!record.isEarnedRun) isEarnedRun = false
                    }
                    remainingRuns--
                } else {
                    step.localOuts++
                    step.lastOutCell = ctx.cellMap[b3k]?.apply { isOut = true; outCount = step.localOuts; outOnBase = 4 }
                }
            } else {
                step.next3 = b3k
            }
        }
        if (b2 && b2k != null) {
            if (a3 && step.next3 == null && detail != "三塁打") {
                ctx.cellMap[b2k]?.dest3Cause = orderStr
                step.next3 = b2k
            } else if (!a2) {
                if (remainingRuns > 0) {
                    ctx.cellMap[b2k]?.apply {
                        if (dest3Cause == null) dest3Cause = PASS_THROUGH_3RD
                        destHCause = legacyHomeCause
                        scored = true
                        if (!record.isEarnedRun) isEarnedRun = false
                    }
                    remainingRuns--
                } else {
                    step.localOuts++
                    step.lastOutCell = ctx.cellMap[b2k]?.apply { isOut = true; outCount = step.localOuts; outOnBase = 3 }
                }
            } else {
                step.next2 = b2k
            }
        }
        if (b1 && b1k != null) {
            val isDoubleHit = detail == "二塁打" || detail == "エンタイトル二塁打"
            if (a2 && step.next2 == null && !isDoubleHit) {
                ctx.cellMap[b1k]?.dest2Cause = orderStr
                step.next2 = b1k
            } else if (a3 && step.next3 == null && detail != "三塁打") {
                ctx.cellMap[b1k]?.apply {
                    dest2Cause = PASS_THROUGH_2ND
                    dest3Cause = orderStr
                }
                step.next3 = b1k
            } else if (!a1 || effType in listOf("安打", "エラー", "野選")) {
                if (remainingRuns > 0) {
                    ctx.cellMap[b1k]?.apply {
                        dest2Cause = PASS_THROUGH_2ND; dest3Cause = PASS_THROUGH_3RD; destHCause = legacyHomeCause; scored = true
                        if (!record.isEarnedRun) isEarnedRun = false
                    }
                    remainingRuns--
                } else if (detail == "併殺打" || detail == "三重殺") {
                    step.localOuts++
                    val isTp = detail == "三重殺"
                    val sym = if (isTp) ctx.symbols.triplePlay else ctx.symbols.doublePlay
                    step.lastOutCell = ctx.cellMap[b1k]?.apply {
                        isOut = true
                        outCount = step.localOuts
                        outText = sym
                        outOnBase = 2
                        dest2Cause = sym
                        if (isTp) isTriplePlayPart = true else isDoublePlayPart = true
                        doublePlayGroupId = eventDpGroupId
                    }
                } else if (a1 && effType == "アウト") {
                    step.next1 = b1k
                }
            } else {
                step.next1 = b1k
            }
        }
    }

    private fun applyBatterResult(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        cell: MutableCellBuilder,
        atBatKey: Pair<Int, Int>,
        effType: String,
        detail: String,
        orderStr: String,
        eventDpGroupId: Int?,
        step: RunnerStepResult
    ) {
        val pSeq = record.playSequence
        val batterMovement = record.runnerMovements.find { it.fromBase == 0 }
        val batterIsOut = batterMovement?.isOut ?: (effType == "アウト")

        if (!batterIsOut || effType == "安打") {
            val targetBase = batterMovement?.toBase ?: when (detail) {
                "本塁打", "ランニング本塁打" -> 4
                "三塁打" -> 3
                "二塁打", "エンタイトル二塁打" -> 2
                else -> 1
            }
            when (effType) {
                "安打" -> applyBatterHitResult(ctx, record, cell, detail, pSeq, orderStr, targetBase, batterMovement, batterIsOut, step)
                "四死球" -> {
                    if (!record.isEarnedRun) cell.isEarnedRun = false
                    cell.dest1Cause = when (detail) {
                        "死球" -> ctx.symbols.hitByPitch
                        "敬遠", "申告敬遠" -> ctx.symbols.intentionalWalk
                        else -> ctx.symbols.walk
                    }
                    cell.dest1IsWalk = true
                    cell.isCountedWalk = true
                    assignBatterAdvance(cell, targetBase, orderStr)
                }
                "エラー" -> applyBatterErrorResult(ctx, record, cell, targetBase)
                "野選" -> {
                    if (!record.isEarnedRun) cell.isEarnedRun = false
                    val parts = splitPlaySequenceParts(pSeq)
                    cell.dest1Cause = if (parts.size >= 2) {
                        "${parts.first()}${ctx.symbols.fieldersChoice}${parts.drop(1).joinToString("-")}"
                    } else {
                        "${record.fielderInvolved ?: ""}${ctx.symbols.fieldersChoice}"
                    }
                    assignBatterAdvance(cell, targetBase, orderStr)
                }
                else -> applyBatterOtherSafeResult(ctx, record, cell, detail, pSeq, orderStr, targetBase)
            }

            if (!batterIsOut) {
                when (targetBase) {
                    1 -> step.next1 = atBatKey
                    2 -> step.next2 = atBatKey
                    3 -> step.next3 = atBatKey
                }
                if (targetBase in 1..3 && record.batterId > 0L) {
                    ctx.runnerPlayerToKey[record.batterId] = atBatKey
                }
            }
        } else {
            applyBatterOutResult(ctx, record, cell, detail, pSeq, batterMovement, eventDpGroupId, step)
        }
    }

    private fun applyBatterHitResult(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        cell: MutableCellBuilder,
        detail: String,
        pSeq: String?,
        orderStr: String,
        targetBase: Int,
        batterMovement: RunnerMovement?,
        batterIsOut: Boolean,
        step: RunnerStepResult
    ) {
        val symbols = ctx.symbols
        val isRunningHr = detail == "ランニング本塁打"
        val bases = when (detail) {
            "本塁打", "ランニング本塁打" -> 4
            "三塁打" -> 3
            "二塁打", "エンタイトル二塁打" -> 2
            else -> 1
        }
        cell.hitBases = bases
        cell.isRunningHomeRun = isRunningHr
        val seqParts = extractFielderNumbers(pSeq)
        val isOutfieldGap = seqParts.size == 2 && seqParts.all { it in 7..9 }
        val isInfield = record.isBuntHit || (bases == 1 && (record.fielderInvolved in 1..6) && !isOutfieldGap)
        cell.isInfieldHit = isInfield
        cell.hitLocation = if (record.hitLocation == "TEXAS") null else record.hitLocation
        if (!record.isEarnedRun || batterMovement?.scoredByError == true) cell.isEarnedRun = false
        val ballPrefix = when (record.battedBallType) {
            "フライ" -> "⌒"
            "ライナー" -> "¯"
            "ゴロ" -> if (isInfield) "" else "ˇ"
            else -> ""
        }
        val hitSym = when (bases) {
            1 -> symbols.singleHit
            2 -> symbols.doubleHit
            3 -> symbols.tripleHit
            4 -> if (isRunningHr) symbols.runningHomeRun else symbols.homeRun
            else -> symbols.singleHit
        }
        val fielderToken = when {
            isOutfieldGap -> "${seqParts[0]}・${seqParts[1]}"
            isInfield && seqParts.size >= 2 -> if (!pSeq.isNullOrBlank() && pSeq.contains("・")) pSeq else seqParts.joinToString("-")
            else -> record.fielderInvolved?.toString()
        }
        val dirText = when {
            record.isBuntHit -> "${symbols.buntHit}${record.fielderInvolved ?: ""}"
            record.hitLocation == "TEXAS" -> "${symbols.texasHit}${record.fielderInvolved ?: ""}"
            fielderToken != null -> "$ballPrefix$fielderToken"
            else -> hitSym
        }
        cell.dest1Cause = when {
            isRunningHr -> if (fielderToken != null) "${symbols.runningHomeRun}$ballPrefix$fielderToken" else symbols.runningHomeRun
            bases == 4 -> if (fielderToken != null) "${symbols.homeRun}$ballPrefix$fielderToken" else symbols.homeRun
            else -> dirText
        }
        cell.dest1IsHit = true
        val extraErrCause = record.errorFielder?.let { "${symbols.error}$it" }
        if (batterIsOut) {
            if (bases >= 2) {
                cell.dest2Cause = ""
                cell.dest2IsHit = true
            }
            if (bases >= 3) {
                cell.dest3Cause = ""
                cell.dest3IsHit = true
            }
            val outBase = (bases + 1).coerceIn(2, 4)
            step.localOuts++
            cell.isOut = true
            cell.outCount = batterMovement?.outCount ?: step.localOuts
            cell.outOnBase = outBase
            val outSeq = record.runnerOutSequence?.takeIf { it.isNotBlank() }
                ?: batterMovement?.cause?.takeIf { it.isNotBlank() && it != detail }
            val outLabel = when {
                outSeq == null -> symbols.touchOut
                outSeq.endsWith(symbols.touchOut) || outSeq.endsWith(symbols.forceOut) -> outSeq
                else -> "$outSeq ${symbols.touchOut}"
            }
            cell.outText = outLabel
            when (outBase) {
                2 -> cell.dest2Cause = outLabel
                3 -> cell.dest3Cause = outLabel
                4 -> cell.destHCause = outLabel
            }
            step.lastOutCell = cell
        } else {
            val advanceCause = extraErrCause ?: orderStr
            for (b in 2..targetBase) {
                val isHitBase = b <= bases
                val text = when {
                    isHitBase -> if (b == 2 && detail == "エンタイトル二塁打") symbols.ballDead else ""
                    b < targetBase -> if (b == 2) PASS_THROUGH_2ND else PASS_THROUGH_3RD
                    else -> advanceCause
                }
                when (b) {
                    2 -> { cell.dest2Cause = text; cell.dest2IsHit = isHitBase }
                    3 -> { cell.dest3Cause = text; cell.dest3IsHit = isHitBase }
                    4 -> { cell.destHCause = text; cell.destHIsHit = isHitBase; cell.scored = true }
                }
            }
        }
    }

    private fun applyBatterErrorResult(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        cell: MutableCellBuilder,
        targetBase: Int
    ) {
        cell.dest1IsError = true
        cell.isEarnedRun = false
        val ef = record.errorFielder ?: record.fielderInvolved
        val seq = record.playSequence
        val errSym = ctx.symbols.error
        val errLabel = when (record.battedBallType) {
            "フライ" -> "⌒${ef ?: ""}$errSym"
            "ライナー" -> "¯${ef ?: ""}$errSym"
            "送球" -> {
                val parts = splitPlaySequenceParts(seq)
                if (parts.size >= 2) {
                    "${parts.first()}$errSym-${parts.drop(1).joinToString("-")}"
                } else {
                    "${ef ?: ""}$errSym"
                }
            }
            "捕球" -> if (!seq.isNullOrBlank()) "$seq$errSym" else "${ef ?: ""}$errSym"
            else -> if (!seq.isNullOrBlank() && seq.containsAnyDelimiter()) {
                val parts = splitPlaySequenceParts(seq)
                val efIdx = if (ef != null) {
                    parts.indexOfFirst { part -> ef in extractFielderNumbers(part) }
                } else {
                    -1
                }
                if (parts.size >= 2 && efIdx >= 0) {
                    parts.mapIndexed { idx, p -> if (idx == efIdx) "$p$errSym" else p }.joinToString("-")
                } else {
                    "$seq$errSym"
                }
            } else {
                "${ef ?: ""}$errSym"
            }
        }
        cell.dest1Cause = errLabel
        assignBatterAdvance(cell, targetBase, ef?.let { "$errSym$it" } ?: errSym)
    }

    private fun applyBatterOtherSafeResult(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        cell: MutableCellBuilder,
        detail: String,
        pSeq: String?,
        orderStr: String,
        targetBase: Int
    ) {
        val symbols = ctx.symbols
        if (!record.isEarnedRun) cell.isEarnedRun = false
        cell.dest1Cause = when (detail) {
            "振り逃げ(セーフ)", "振り逃げ" -> {
                val memoUpper = record.memo.uppercase()
                val suffix = when {
                    PlayClassification.isWildPitchRecord(record) -> " ${symbols.wildPitch}"
                    record.memo.contains("捕逸") || memoUpper.contains("PB") -> " ${symbols.passedBall}"
                    else -> ""
                }
                "${symbols.droppedThirdStrike}'$suffix"
            }
            "打撃妨害" -> "${record.fielderInvolved ?: ""}${symbols.interference}"
            "走塁妨害" -> "${record.fielderInvolved ?: ""}${symbols.obstruction}"
            "バント失敗" -> symbols.sacrificeBuntFail + (pSeq ?: record.fielderInvolved?.toString() ?: "")
            else -> "出"
        }
        cell.dest1IsWalk = detail != "バント失敗"
        assignBatterAdvance(cell, targetBase, orderStr)
    }

    private fun applyBatterOutResult(
        ctx: ScoreSheetBuildContext,
        record: PitchRecord,
        cell: MutableCellBuilder,
        detail: String,
        pSeq: String?,
        batterMovement: RunnerMovement?,
        eventDpGroupId: Int?,
        step: RunnerStepResult
    ) {
        val symbols = ctx.symbols
        step.localOuts++
        cell.isOut = true
        cell.outCount = batterMovement?.outCount ?: step.localOuts
        if (detail == "併殺打") {
            cell.isDoublePlayPart = true
            cell.doublePlayGroupId = eventDpGroupId
        }
        if (detail == "三重殺") {
            cell.isTriplePlayPart = true
            cell.doublePlayGroupId = eventDpGroupId
        }
        cell.outText = when (detail) {
            "ゴロ" -> pSeq ?: record.fielderInvolved?.let { "$it-3" } ?: "ゴロ"
            "フライ" -> "⌒" + (pSeq ?: record.fielderInvolved?.toString() ?: "飛")
            "ファウルフライ" -> "⌒" + (record.fielderInvolved?.toString() ?: "") + "F"
            "インフィールドフライ" -> "⌒IF" + (record.fielderInvolved?.let { "($it)" } ?: "")
            "ライナー" -> "¯" + (pSeq ?: record.fielderInvolved?.toString() ?: "直")
            "反則打球" -> "×"
            "三振", "空振り三振" -> symbols.strikeoutSwinging
            "見逃し三振" -> symbols.strikeoutLooking
            "スリーバント失敗" -> symbols.threeBuntStrikeout
            "振り逃げ(アウト)" -> {
                if (pSeq == "2" || record.runnerOutSequence == "T.O") {
                    "${symbols.droppedThirdStrike} 2 ${symbols.touchOut}"
                } else {
                    "${symbols.droppedThirdStrike} ${pSeq ?: "2-3"}"
                }
            }
            "犠打" -> symbols.sacrificeBunt + (pSeq ?: record.fielderInvolved?.let { "$it-3" } ?: "犠")
            "バント失敗" -> symbols.sacrificeBuntFail + (pSeq ?: record.fielderInvolved?.let { "$it-3" } ?: "バ")
            "犠飛" -> "${symbols.sacrificeFly}⌒" + (pSeq ?: record.fielderInvolved?.toString() ?: "飛")
            "併殺打" -> "${pSeq ?: ""} ${symbols.doublePlay}".trim()
            "三重殺" -> "${pSeq ?: ""} ${symbols.triplePlay}".trim()
            "守備妨害" -> "${symbols.illegalPlay}${record.fielderInvolved?.let { "-$it" } ?: ""}"
            "走塁死" -> symbols.touchOut
            else -> pSeq ?: "OUT"
        }
        step.lastOutCell = cell
    }

    private fun buildFinalScoreSheetModel(
        ctx: ScoreSheetBuildContext,
        liveState: LiveGameState,
        sortedRecords: List<PitchRecord>,
        teamRecords: List<PitchRecord>,
        visitorTeam: Team?,
        homeTeam: Team?,
        overrideInnings: Int?
    ): ScoreSheetModel {
        val fieldingByOrder = computeFieldingByOrder(
            records = sortedRecords,
            lineups = ctx.currentLineups,
            defenseAttackIsTop = !ctx.isTop,
            isTeeBall = ctx.game.isTeeBall,
            isTossBall = ctx.game.isTossBall
        )

        val rows = (1..ctx.orderCount).map { order ->
            val pIds = ctx.orderToPlayerIds[order].orEmpty()
            val rowPlayers = pIds.mapIndexed { idx, pid ->
                val player = ctx.teamPlayers.find { it.id == pid } ?: ctx.allPlayers.find { it.id == pid }
                val lineup = ctx.currentLineups.find { it.playerId == pid }
                ScoreSheetRowPlayer(
                    playerId = pid,
                    name = player?.name ?: "-",
                    uniformNumberDisplay = player?.uniformNumberDisplay ?: "-",
                    positionShort = lineup?.position?.let {
                        com.example.baseballscoresheet.ui.PositionUtils.toShort[it] ?: it.take(2)
                    } ?: if (idx > 0) "代" else "-",
                    isStarter = lineup?.isStarter ?: (idx == 0)
                )
            }
            val lobForOrder = ctx.cellMap.values.count { it.battingOrder == order && it.isLeftOnBase }
            val runsForOrder = ctx.cellMap.values.count { it.battingOrder == order && it.scored }
            val os = ctx.orderStatsMap[order]
            val combined = BatterGameStats(
                playerId = pIds.firstOrNull() ?: -1L,
                plateAppearances = os?.plateAppearances ?: 0,
                atBats = os?.atBats ?: 0,
                hits = os?.hits ?: 0,
                doubles = os?.doubles ?: 0,
                triples = os?.triples ?: 0,
                homeRuns = os?.homeRuns ?: 0,
                rbi = os?.rbi ?: 0,
                runs = runsForOrder,
                walks = os?.walks ?: 0,
                strikeouts = os?.strikeouts ?: 0,
                sacrifices = os?.sacrifices ?: 0,
                stolenBases = os?.stolenBases ?: 0,
                sacrificeBunts = os?.sacrificeBunts ?: 0,
                sacrificeFlies = os?.sacrificeFlies ?: 0
            ).copy(leftOnBase = lobForOrder)
            val fielding = fieldingByOrder[order]
            ScoreSheetRow(
                battingOrder = order,
                players = rowPlayers,
                stats = combined,
                putOuts = fielding?.putOuts ?: 0,
                assists = fielding?.assists ?: 0,
                fieldingErrors = fielding?.errors ?: 0
            )
        }

        val activePitcherIds = teamRecords.map { it.pitcherId }.filter { it > 0L }.distinct()
        val opponentPitcherList = activePitcherIds.mapNotNull { pid ->
            val p = ctx.opponentPlayers.find { it.id == pid } ?: ctx.allPlayers.find { it.id == pid }
            val stats = liveState.pitcherStatsMap[pid] ?: PitcherGameStats(pid)
            p?.let { it to stats }
        }

        val baseInnings = (overrideInnings ?: ScorebookConfig.defaultSheetInnings).coerceIn(1, 15)
        val maxInning = maxOf(
            baseInnings,
            liveState.visitorInningScores.size,
            liveState.homeInningScores.size
        )
        val maxCol = maxOf(maxInning, (ctx.colToInning.keys.maxOrNull() ?: 0) + 1)

        val inningColumnStats = buildInningColumnStats(ctx, liveState, maxCol)

        return ScoreSheetModel(
            isTop = ctx.isTop,
            game = ctx.game,
            visitorTeamName = visitorTeam?.name ?: "先攻",
            visitorTeamAbbr = visitorTeam?.abbreviation ?: visitorTeam?.name?.take(3) ?: "先攻",
            homeTeamName = homeTeam?.name ?: "後攻",
            homeTeamAbbr = homeTeam?.abbreviation ?: homeTeam?.name?.take(3) ?: "後攻",
            battingTeamName = if (ctx.isTop) visitorTeam?.name ?: "先攻" else homeTeam?.name ?: "後攻",
            maxInning = maxInning,
            maxColumn = maxCol,
            currentInning = liveState.inning,
            currentIsTop = liveState.isTop,
            colToInning = ctx.colToInning,
            visitorInningScores = liveState.visitorInningScores,
            homeInningScores = liveState.homeInningScores,
            visitorBattedInnings = liveState.visitorBattedInnings,
            homeBattedInnings = liveState.homeBattedInnings,
            visitorTeamStats = liveState.visitorTeamStats,
            homeTeamStats = liveState.homeTeamStats,
            rows = rows,
            cells = ctx.cellMap.mapValues { it.value.toImmutable() },
            opponentPitchers = opponentPitcherList,
            inningColumnStats = inningColumnStats,
            symbols = ctx.symbols
        )
    }

    private fun buildInningColumnStats(
        ctx: ScoreSheetBuildContext,
        liveState: LiveGameState,
        maxCol: Int
    ): Map<Int, InningColumnStats> {
        val inningColumnStats = mutableMapOf<Int, InningColumnStats>()
        var cumRuns = 0
        var cumPitches = 0
        val inningScores = if (ctx.isTop) liveState.visitorInningScores else liveState.homeInningScores
        val battedInnings = if (ctx.isTop) liveState.visitorBattedInnings else liveState.homeBattedInnings
        val processedInningsForRun = mutableSetOf<Int>()

        for (col in 0 until maxCol) {
            val inn = ctx.colToInning[col] ?: (col + 1)
            val colCells = ctx.cellMap.values.filter { it.column == col }
            val addedPitches = ctx.pitchesByCol[col] ?: 0
            val errorsInCol = ctx.errorsByCol[col] ?: 0
            val runsFromEvents = ctx.runsByCol[col] ?: 0
            val hasActivity = colCells.isNotEmpty() || inn in battedInnings || addedPitches > 0 || errorsInCol > 0 || runsFromEvents > 0
            if (!hasActivity) continue

            val hitsInCol = colCells.count { it.dest1IsHit }
            val walksInCol = colCells.count { it.isCountedWalk }

            val runsInCol = if (ctx.runsByCol.containsKey(col)) {
                runsFromEvents
            } else if (inn !in processedInningsForRun) {
                processedInningsForRun.add(inn)
                val otherColsHaveRuns = ctx.colToInning.entries.any { (c, i) -> i == inn && ctx.runsByCol.containsKey(c) }
                if (otherColsHaveRuns) 0 else inningScores.getOrElse(inn - 1) { 0 }
            } else {
                0
            }
            cumRuns += runsInCol
            cumPitches += addedPitches

            inningColumnStats[col] = InningColumnStats(
                hits = hitsInCol,
                walks = walksInCol,
                errors = errorsInCol,
                runs = runsInCol,
                cumulativeRuns = cumRuns,
                pitches = addedPitches,
                cumulativePitches = cumPitches
            )
        }
        return inningColumnStats
    }

    // ── 内部ヘルパー ──

    private class FieldingTally(var putOuts: Int = 0, var assists: Int = 0, var errors: Int = 0)

    private fun String.containsAnyDelimiter(): Boolean =
        contains("-") || contains("・") || contains(".") || contains("→")

    private fun parseFielderSequence(seq: String?, maxFielders: Int = 10): List<Int> =
        extractFielderNumbers(seq, maxFielders = maxFielders)

    /** 守備側記録から守備位置番号ごとの刺殺・補殺・失策を時系列で集計し、各時点の守備選手（打順）へ帰属させる */
    internal fun computeFieldingByOrder(
        records: List<PitchRecord>,
        lineups: List<GameLineup>,
        defenseAttackIsTop: Boolean? = null,
        isTeeBall: Boolean = false,
        isTossBall: Boolean = false
    ): Map<Int, FieldingSummary> {
        val validFielders = PlayClassification.validFielderRange(isTeeBall, isTossBall)
        val maxFielders = validFielders.last
        val orderToPos = mutableMapOf<Int, Int>()
        val playerToOrder = mutableMapOf<Long, Int>()
        lineups.forEach { l ->
            if (l.battingOrder > 0) {
                playerToOrder[l.playerId] = l.battingOrder
                val pos = resolveDefensePositionNumber(l.position)
                if (pos != null && !orderToPos.containsKey(l.battingOrder)) {
                    orderToPos[l.battingOrder] = pos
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
        records.forEachIndexed { idx, rec ->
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
            val rec = records[idx]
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
            val order = orderToPos.entries.firstOrNull { it.value == pos }?.key ?: return null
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
        var currentInning = records.firstOrNull()?.inning ?: 1
        var currentIsTop = records.firstOrNull()?.isTop ?: true
        records.forEachIndexed { idx, record ->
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
                val runnerOuts = record.runnerMovements.count { it.isOut }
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
                        if (record.runnerOutSequence == "T.O") {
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
                        } else if (detail == "ゴロ" || detail == "犠打") {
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
                        seq = parseFielderSequence(runnerSeqStr),
                        doublePlayLike = runnerOutsCount >= 2,
                        outsInPlay = runnerOutsCount
                    )
                }
            }
        }
        return byOrder.mapValues { (_, t) -> FieldingSummary(t.putOuts, t.assists, t.errors) }
    }

    private const val PASS_THROUGH_2ND = "←"
    private const val PASS_THROUGH_3RD = "↓"

    /** 打者が複数塁進塁する際、通過塁は矢印、最終到達塁のみ原因を設定する */
    private fun assignBatterAdvance(cell: MutableCellBuilder, targetBase: Int, cause: String) {
        if (targetBase >= 2) cell.dest2Cause = if (targetBase > 2) PASS_THROUGH_2ND else cause
        if (targetBase >= 3) cell.dest3Cause = if (targetBase > 3) PASS_THROUGH_3RD else cause
        if (targetBase >= 4) { cell.destHCause = cause; cell.scored = true }
    }

    private fun circledOrderNumber(order: Int): String {
        return if (order in 1..20) {
            ('\u2460'.code + order - 1).toChar().toString()
        } else {
            "($order)"
        }
    }

    private class OrderStatsTally(
        var plateAppearances: Int = 0,
        var atBats: Int = 0,
        var hits: Int = 0,
        var doubles: Int = 0,
        var triples: Int = 0,
        var homeRuns: Int = 0,
        var rbi: Int = 0,
        var walks: Int = 0,
        var strikeouts: Int = 0,
        var sacrifices: Int = 0,
        var stolenBases: Int = 0,
        var sacrificeBunts: Int = 0,
        var sacrificeFlies: Int = 0
    )

    private class MutableCellBuilder(
        val column: Int,
        val battingOrder: Int,
        val inning: Int,
        val batterId: Long,
        val pitchSymbols: List<String>,
        val isSubstitutionBoundary: Boolean,
        val cumulativePitchCount: Int? = null,
        val pitcherChangeLabel: String? = null,
        val defenseChangeLabel: String? = null,
        var battingSubLabel: String? = null
    ) {
        var dest1Cause: String? = null
        var dest1IsHit: Boolean = false
        var dest1IsWalk: Boolean = false
        var isCountedWalk: Boolean = false
        var dest1IsError: Boolean = false
        var dest2Cause: String? = null
        var dest2IsHit: Boolean = false
        var dest3Cause: String? = null
        var dest3IsHit: Boolean = false
        var destHCause: String? = null
        var destHIsHit: Boolean = false
        var isOut: Boolean = false
        var outText: String? = null
        var outCount: Int? = null
        var isLeftOnBase: Boolean = false
        var scored: Boolean = false
        var isInningEnd: Boolean = false
        var isDoublePlayPart: Boolean = false
        var isTriplePlayPart: Boolean = false
        var isDoubleStealPart: Boolean = false
        var doublePlayGroupId: Int? = null
        var doubleStealGroupId: Int? = null
        var isRunningHomeRun: Boolean = false
        var isEarnedRun: Boolean = true
        var hitBases: Int = 0
        var isInfieldHit: Boolean = false
        var hitLocation: String? = null
        var outOnBase: Int? = null
        var isPending: Boolean = false

        fun toImmutable() = ScoreSheetCell(
            column = column,
            battingOrder = battingOrder,
            inning = inning,
            batterId = batterId,
            pitchSymbols = pitchSymbols,
            dest1Cause = dest1Cause,
            dest1IsHit = dest1IsHit,
            dest1IsWalk = dest1IsWalk,
            dest1IsError = dest1IsError,
            dest2Cause = dest2Cause,
            dest2IsHit = dest2IsHit,
            dest3Cause = dest3Cause,
            dest3IsHit = dest3IsHit,
            destHCause = destHCause,
            destHIsHit = destHIsHit,
            isOut = isOut,
            outText = outText,
            outCount = outCount,
            isLeftOnBase = isLeftOnBase,
            scored = scored,
            isSubstitutionBoundary = isSubstitutionBoundary,
            cumulativePitchCount = cumulativePitchCount,
            isInningEnd = isInningEnd,
            isDoublePlayPart = isDoublePlayPart,
            isTriplePlayPart = isTriplePlayPart,
            isDoubleStealPart = isDoubleStealPart,
            doublePlayGroupId = doublePlayGroupId,
            doubleStealGroupId = doubleStealGroupId,
            isRunningHomeRun = isRunningHomeRun,
            isEarnedRun = isEarnedRun,
            hitBases = hitBases,
            isInfieldHit = isInfieldHit,
            hitLocation = hitLocation,
            outOnBase = outOnBase,
            pitcherChangeLabel = pitcherChangeLabel,
            defenseChangeLabel = defenseChangeLabel,
            battingSubLabel = battingSubLabel,
            isPending = isPending
        )
    }

    private val UNIFIED_SEQ_DELIMITER_REGEX = Regex("[-・.→]")
    private val THROW_SEQ_DELIMITER_REGEX = Regex("[-→]")

    private fun splitPlaySequenceParts(seq: String?): List<String> {
        if (seq.isNullOrBlank()) return emptyList()
        val throwParts = seq.split(THROW_SEQ_DELIMITER_REGEX).filter { it.isNotBlank() }
        if (throwParts.size >= 2) return throwParts
        return seq.split(UNIFIED_SEQ_DELIMITER_REGEX).filter { it.isNotBlank() }
    }

    private val DEFENSE_POS_TOKEN_REGEX = Regex("(ピッチャー|キャッチャー|ファースト|セカンド|サード|ショート|レフト|センター|ライト|一塁手?|二塁手?|三塁手?|遊撃手|左翼手|中堅手|右翼手|中セン|中堅|投手|捕手|10|DH|1B|2B|3B|SS|LF|CF|RF|[投捕一二三遊左中右]|[1-9]|(?<![A-Za-z])[PC](?![A-Za-z]))")

    private fun extractPositionTokenBeforeArrow(memo: String): Int? {
        val before = memo.substringBefore("→").trim()
        resolveDefensePositionNumber(before)?.let { return it }
        val match = DEFENSE_POS_TOKEN_REGEX.findAll(before).lastOrNull()?.value ?: return null
        return resolveDefensePositionNumber(match)
    }

    private fun extractPositionTokenAfterArrow(memo: String): Int? {
        val after = memo.substringAfter("→").trim()
        resolveDefensePositionNumber(after)?.let { return it }
        val match = DEFENSE_POS_TOKEN_REGEX.find(after)?.value ?: return null
        return resolveDefensePositionNumber(match)
    }

    private fun resolveDefensePositionNumber(position: String?): Int? {
        val normalized = position?.trim()?.uppercase() ?: return null
        return when (normalized) {
            "1", "投", "ピッチャー", "投手", "P" -> 1
            "2", "捕", "キャッチャー", "捕手", "C" -> 2
            "3", "一", "ファースト", "一塁", "一塁手", "1B" -> 3
            "4", "二", "セカンド", "二塁", "二塁手", "2B" -> 4
            "5", "三", "サード", "三塁", "三塁手", "3B" -> 5
            "6", "遊", "ショート", "遊撃手", "SS" -> 6
            "7", "左", "レフト", "左翼手", "LF" -> 7
            "8", "中", "センター", "中堅手", "CF" -> 8
            "9", "右", "ライト", "右翼手", "RF" -> 9
            "10", "中セン", "中堅" -> 10
            else -> null
        }
    }

    /**
     * 同じ進塁小部屋に複数の進塁イベントが重なった場合、既存表記を上書きせず「→」で連結する。
     * 例: existing="(4)S", next="(5)" -> "(4)S→(5)"
     */
    internal fun appendAdvanceCause(existing: String?, next: String): String {
        val prev = existing?.trim().orEmpty()
        val curr = next.trim()
        if (prev.isEmpty()) return curr
        if (curr.isEmpty() || prev == curr || prev.endsWith("→$curr")) return prev
        return "$prev→$curr"
    }
}
