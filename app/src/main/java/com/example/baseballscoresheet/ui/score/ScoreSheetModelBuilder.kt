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

        val respTracker = com.example.baseballscoresheet.data.PitchingResponsibilityTracker()
        var trackerInning = -1
        var trackerIsTop = isTop
        var trackerBalls = 0
        var trackerStrikes = 0
        for (record in sortedRecords) {
            val evType = GameStateReducer.resolveEventType(record)
            if (evType == PitchRecord.EVENT_INNING_CHANGE) {
                respTracker.reset()
                trackerInning = record.inning
                trackerIsTop = record.isTop
                trackerBalls = 0
                trackerStrikes = 0
                ctx.currentRecordEarnedByRunner = emptyMap()
                ctx.currentRecordFallbackUnearned = false
                processRecord(ctx, record)
                continue
            }
            if (PlayClassification.isNeutralizedAfterThirdOut(record)) {
                continue
            }
            if (record.isTop == isTop) {
                if (record.inning != trackerInning || record.isTop != trackerIsTop) {
                    respTracker.reset()
                    trackerInning = record.inning
                    trackerIsTop = record.isTop
                    trackerBalls = 0
                    trackerStrikes = 0
                }
                if (evType == PitchRecord.EVENT_SUBSTITUTION) {
                    val newId = record.subNewPlayerId
                    val hasValidBatter = GameStateReducer.isValidPlayerId(record.batterId)
                    if (newId != null && GameStateReducer.isValidPlayerId(newId)) {
                        val subBase = record.subBase
                        if (subBase != null && hasValidBatter) {
                            respTracker.onPinchRunner(subBase, newId, record.batterId)
                        } else if (record.playResultDetail == "代打" && hasValidBatter) {
                            respTracker.onPinchHitter(record.batterId, newId)
                        }
                    }
                    ctx.currentRecordEarnedByRunner = emptyMap()
                    ctx.currentRecordFallbackUnearned = false
                } else {
                    val inferred = if (evType == PitchRecord.EVENT_PITCH) {
                        PlayClassification.inferCountFinishDetail(record, trackerBalls, trackerStrikes)
                    } else null
                    val trackerRec = if (inferred != null && record.playResultDetail.isNullOrBlank()) {
                        record.copy(playResultDetail = inferred)
                    } else record
                    val legacyScoredIds = if (trackerRec.runnerMovements.isEmpty() && trackerRec.runsScored > 0) {
                        buildLegacyScoredIds(ctx, trackerRec)
                    } else {
                        emptyList()
                    }
                    val resp = respTracker.processPlay(
                        record = trackerRec,
                        legacyScoredIds = legacyScoredIds
                    )
                    ctx.currentRecordEarnedByRunner = resp.scoredRunnerEarnedMap
                    ctx.currentRecordFallbackUnearned = record.runsScored > 0 &&
                        resp.scoredRunnerEarnedMap.isEmpty() &&
                        resp.runAttributions.all { it.earnedRuns == 0 }
                    if (evType == PitchRecord.EVENT_PITCH && !GameStateReducer.isAtBatFinishedRecord(record, trackerBalls, trackerStrikes)) {
                        when (record.pitchResult) {
                            "ボール" -> trackerBalls = (trackerBalls + 1).coerceAtMost(3)
                            "ストライク" -> trackerStrikes = (trackerStrikes + 1).coerceAtMost(2)
                            "ファウル" -> if (trackerStrikes < 2) trackerStrikes++
                        }
                    } else if (evType != PitchRecord.EVENT_RUNNER) {
                        trackerBalls = 0
                        trackerStrikes = 0
                    }
                }
            } else {
                ctx.currentRecordEarnedByRunner = emptyMap()
                ctx.currentRecordFallbackUnearned = false
            }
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

    internal class ScoreSheetBuildContext(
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
        var currentRecordEarnedByRunner: Map<Long, Boolean> = emptyMap()
        var currentRecordFallbackUnearned = false

        /** 走者ID単位の自責点判定（true=自責, false=非自責） */
        fun isCurrentRunEarned(runnerId: Long?): Boolean {
            if (runnerId != null && runnerId != 0L && runnerId != -1L) {
                currentRecordEarnedByRunner[runnerId]?.let { return it }
            }
            return !currentRecordFallbackUnearned
        }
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
            if (!GameStateReducer.isValidPlayerId(playerId)) return false
            val list = orderToPlayerIds.getOrPut(order) { mutableListOf() }
            // Q10: リエントリー（A→B→A）は残し、直前と同一IDの連続重複のみ除外
            if (list.lastOrNull() == playerId) {
                return list.size > 1
            }
            val hadOther = list.isNotEmpty()
            list.add(playerId)
            return hadOther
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
            record.playResultDetail in setOf("守備交代", "守備変更", "投手交代")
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
        val shouldAddNormalLabel = label.isNotBlank() && label !in ctx.pendingDefenseChanges
        val isPureReliefPitcherChange = posNum == null && record.playResultDetail == "投手交代"
        if (posNum != 1 && !isPureReliefPitcherChange && shouldAddNormalLabel) {
            ctx.pendingDefenseChanges.add(label)
        } else if (record.playResultDetail == "投手交代" && record.memo.contains("→")) {
            // 投手⇄野手スワップ（旧投手の野手移動）も守備変更ラベルへ反映
            val fromPos = ScoreSheetFieldingBuilder.extractPositionTokenBeforeArrow(record.memo)
            if (fromPos != null && fromPos != 1 && GameStateReducer.isValidPlayerId(record.batterId)) {
                val oldPitcher = ctx.opponentPlayers.find { it.id == record.batterId }
                    ?: ctx.allPlayers.find { it.id == record.batterId }
                val oldName = oldPitcher?.name?.trim()?.split(Regex("[\\s　]+"))?.firstOrNull()?.take(4)
                val swapLabel = listOfNotNull(fromPos.toString(), oldName?.takeIf { it.isNotBlank() }).joinToString(" ")
                if (swapLabel.isNotBlank() && swapLabel !in ctx.pendingDefenseChanges) {
                    ctx.pendingDefenseChanges.add(swapLabel)
                }
            }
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
            if (newId != null && GameStateReducer.isValidPlayerId(newId) && oldKey != null) {
                if (record.batterId != 0L && record.batterId != -1L) {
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
                if (record.batterId != 0L && record.batterId != -1L) ctx.ensurePlayerInOrder(subOrder, record.batterId)
                if (newId != null && newId != 0L && newId != -1L) ctx.ensurePlayerInOrder(subOrder, newId)
            }
        }
    }


    private fun accumulatePitchCountAndSymbol(ctx: ScoreSheetBuildContext, record: PitchRecord, evType: String) {
        if (GameStateReducer.isCountedPitch(record)) {
            ctx.inningPitchCount++
            ctx.pendingAtBatPitches++
        }
        val shouldAddSymbol = record.playResultDetail != "申告敬遠" &&
            record.pitchResult != "インプレイ" &&
            (evType == PitchRecord.EVENT_PITCH ||
                (evType == PitchRecord.EVENT_AT_BAT && record.pitchResult in setOf("ボール", "ストライク", "ファウル")))
        if (shouldAddSymbol) {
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

    internal data class RunnerStepResult(
        var next1: Pair<Int, Int>? = null,
        var next2: Pair<Int, Int>? = null,
        var next3: Pair<Int, Int>? = null,
        var localOuts: Int = 0,
        var lastOutCell: MutableCellBuilder? = null,
        val movedFromBases: MutableSet<Int> = mutableSetOf()
    )

    @Suppress("CyclomaticComplexMethod")
    private fun processAtBatCompletion(ctx: ScoreSheetBuildContext, record: PitchRecord, evType: String) {
        val order = ctx.resolveOrderForRecord(record)
        val existingCell = ctx.cellMap[ctx.currentCol to order]
        val isTbOccupied = existingCell != null &&
            (existingCell.dest1Cause == "TB" || existingCell.dest2Cause == "TB" || existingCell.dest3Cause == "TB")
        if (order in ctx.ordersSeenInCol || isTbOccupied) {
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
            it.inning == ctx.currentInning &&
                it.battingOrder == order &&
                it.batterId == record.batterId &&
                !it.battingSubLabel.isNullOrBlank()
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
        val isFlyTagUpContext = detail in setOf("フライ", "ライナー", "ファウルフライ", "犠飛", "インフィールドフライ")
        val orderStr = if (isFlyTagUpContext) circledOrderNumber(order) else "($order)"
        val eventDpGroupId = if (detail == "併殺打" || detail == "三重殺") ctx.nextDoublePlayGroupId++ else null

        val step = RunnerStepResult(localOuts = ctx.outsInHalf)
        applyExistingRunnerMovements(ctx, record, order, effType, detail, isFlyTagUpContext, orderStr, eventDpGroupId, step)
        applyBatterResult(ctx, record, cell, atBatKey, effType, detail, orderStr, eventDpGroupId, step)

        if (record.runnerMovements.isNotEmpty()) {
            val unmoved = listOf(
                3 to ctx.base3Key,
                2 to ctx.base2Key,
                1 to ctx.base1Key
            ).filter { (base, key) -> key != null && base !in step.movedFromBases }
            for ((base, key) in unmoved) {
                val stayed = key ?: continue
                when (base) {
                    3 -> if (step.next3 == null) step.next3 = stayed
                    2 -> if (step.next2 == null) {
                        step.next2 = stayed
                    } else if (step.next3 == null) {
                        step.next3 = stayed
                    }
                    1 -> if (step.next1 == null) {
                        step.next1 = stayed
                    } else if (step.next2 == null) {
                        step.next2 = stayed
                    } else if (step.next3 == null) {
                        step.next3 = stayed
                    }
                }
            }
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
        val isWalk = PlayClassification.isWalk(effectiveRec)
        val isHbp = PlayClassification.isHbp(effectiveRec)
        val isWalkOrHbp = isWalk || isHbp || PlayClassification.isWalkOrHbp(effectiveRec)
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
            isWalkOrHbp -> {
                if (isHbp) os.hbp++ else os.walks++
            }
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

    private fun buildLegacyScoredIds(ctx: ScoreSheetBuildContext, record: PitchRecord): List<Long> {
        val result = mutableListOf<Long>()
        val a1 = record.runnerStatusAfter.getOrNull(0) == '1'
        val a2 = record.runnerStatusAfter.getOrNull(1) == '1'
        val a3 = record.runnerStatusAfter.getOrNull(2) == '1'
        val detail = record.playResultDetail.orEmpty()
        if (detail == "本塁打" || detail == "ランニング本塁打") {
            if (record.batterId != 0L && record.batterId != -1L) result.add(record.batterId)
        }
        fun addIfScored(baseIndex: Int, afterOccupied: Boolean, key: Pair<Int, Int>?) {
            val id = key?.let { ctx.cellMap[it]?.batterId } ?: return
            if (record.runnerStatusBefore.getOrNull(baseIndex) == '1' && !afterOccupied && GameStateReducer.isValidPlayerId(id)) {
                result.add(id)
            }
        }
        addIfScored(2, a3, ctx.base3Key)
        addIfScored(1, a2, ctx.base2Key)
        addIfScored(0, a1, ctx.base1Key)
        return result.take(record.runsScored)
    }

    private fun resolvePitcherOrGuest(ctx: ScoreSheetBuildContext, pitcherId: Long): Player? {
        if (!GameStateReducer.isValidPlayerId(pitcherId)) return null
        ctx.opponentPlayers.find { it.id == pitcherId }?.let { return it }
        ctx.allPlayers.find { it.id == pitcherId }?.let { return it }
        val lu = ctx.lineups.find { it.playerId == pitcherId } ?: return null
        if (lu.playerId >= 0L && lu.guestDisplayName.isBlank()) return null
        return Player(
            id = lu.playerId,
            teamId = lu.teamId,
            name = lu.guestDisplayName.takeIf { it.isNotBlank() } ?: "助っ人",
            kana = "",
            defaultUniformNumber = lu.uniformNumber ?: Player.UNIFORM_NUMBER_NONE,
            throwBat = "右投右打",
            defaultPosition = lu.position,
            isActive = true,
            isTemporary = true
        )
    }

    private fun resolvePitcherChangeLabel(ctx: ScoreSheetBuildContext, record: PitchRecord): String? {
        if (!GameStateReducer.isValidPlayerId(record.pitcherId)) return null
        var label: String? = null
        if (ctx.lastPitcherId != null && ctx.lastPitcherId != record.pitcherId) {
            val newPitcher = resolvePitcherOrGuest(ctx, record.pitcherId)
            val pLabel = newPitcher?.let {
                if (it.hasUniformNumber) "#${it.uniformNumberDisplay}" else it.name.take(3)
            } ?: ""
            label = "${ctx.symbols.pitcherChange} $pLabel".trim()
        }
        ctx.lastPitcherId = record.pitcherId
        return label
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
        val activeTeamId = if (ctx.isTop) ctx.game.visitorTeamId else ctx.game.homeTeamId
        val defenseOnlyLineups = ctx.lineups.filter {
            it.teamId == activeTeamId && it.isDefenseOnly && it.battingOrder <= 0
        }
        val fieldingLineups = ctx.currentLineups + defenseOnlyLineups
        val fieldingByOrder = computeFieldingByOrder(
            records = sortedRecords,
            lineups = fieldingLineups,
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
                    name = player?.name?.takeIf { it.isNotBlank() } ?: lineup?.guestDisplayName?.takeIf { it.isNotBlank() } ?: "-",
                    uniformNumberDisplay = lineup?.uniformNumber?.takeIf { it >= 0 }?.toString() ?: player?.uniformNumberDisplay ?: "-",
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
                hbp = os?.hbp ?: 0,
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

        val defenseOnlyFieldingByPlayerId = ScoreSheetFieldingBuilder.computeFieldingByPlayerId(
            records = sortedRecords,
            lineups = fieldingLineups,
            defenseAttackIsTop = !ctx.isTop,
            isTeeBall = ctx.game.isTeeBall,
            isTossBall = ctx.game.isTossBall
        )
        val defenseOnlyRows = defenseOnlyLineups.distinctBy { it.playerId }.map { lineup ->
            val player = ctx.teamPlayers.find { it.id == lineup.playerId } ?: ctx.allPlayers.find { it.id == lineup.playerId }
            val fielding = defenseOnlyFieldingByPlayerId[lineup.playerId]
            ScoreSheetRow(
                battingOrder = 0,
                players = listOf(
                    ScoreSheetRowPlayer(
                        playerId = lineup.playerId,
                        name = player?.name?.takeIf { it.isNotBlank() } ?: lineup.guestDisplayName.takeIf { it.isNotBlank() } ?: "-",
                        uniformNumberDisplay = lineup.uniformNumber?.takeIf { it >= 0 }?.toString() ?: player?.uniformNumberDisplay ?: "-",
                        positionShort = com.example.baseballscoresheet.ui.PositionUtils.toShort[lineup.position] ?: lineup.position.take(2),
                        isStarter = lineup.isStarter
                    )
                ),
                stats = BatterGameStats(playerId = lineup.playerId),
                putOuts = fielding?.putOuts ?: 0,
                assists = fielding?.assists ?: 0,
                fieldingErrors = fielding?.errors ?: 0
            )
        }
        val allRows = rows + defenseOnlyRows
        val activePitcherIds = teamRecords.map { it.pitcherId }.filter { GameStateReducer.isValidPlayerId(it) }.distinct()
        val opponentPitcherList = activePitcherIds.mapNotNull { pid ->
            val p = resolvePitcherOrGuest(ctx, pid)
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
            rows = allRows,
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

    internal fun computeFieldingByOrder(
        records: List<PitchRecord>,
        lineups: List<GameLineup>,
        defenseAttackIsTop: Boolean? = null,
        isTeeBall: Boolean = false,
        isTossBall: Boolean = false
    ): Map<Int, FieldingSummary> = ScoreSheetFieldingBuilder.computeFieldingByOrder(
        records = records,
        lineups = lineups,
        defenseAttackIsTop = defenseAttackIsTop,
        isTeeBall = isTeeBall,
        isTossBall = isTossBall
    )

    internal fun String.containsAnyDelimiter(): Boolean =
        contains("-") || contains("・") || contains(".") || contains("→")

    private fun parseFielderSequence(seq: String?, maxFielders: Int = 10): List<Int> =
        PlayClassification.parseFielderSequence(seq, maxFielders = maxFielders)

    internal fun splitPlaySequenceParts(seq: String?): List<String> =
        ScoreSheetFieldingBuilder.splitPlaySequenceParts(seq)

    private fun extractPositionTokenBeforeArrow(memo: String): Int? =
        ScoreSheetFieldingBuilder.extractPositionTokenBeforeArrow(memo)

    private fun extractPositionTokenAfterArrow(memo: String): Int? =
        ScoreSheetFieldingBuilder.extractPositionTokenAfterArrow(memo)

    private fun resolveDefensePositionNumber(position: String?): Int? =
        ScoreSheetFieldingBuilder.resolveDefensePositionNumber(position)

    internal const val PASS_THROUGH_2ND = "←"
    internal const val PASS_THROUGH_3RD = "↓"

    /** 打者が複数塁進塁する際、通過塁は矢印、最終到達塁のみ原因を設定する */
    internal fun assignBatterAdvance(cell: MutableCellBuilder, targetBase: Int, cause: String) {
        if (targetBase >= 2) cell.dest2Cause = if (targetBase > 2) PASS_THROUGH_2ND else cause
        if (targetBase >= 3) cell.dest3Cause = if (targetBase > 3) PASS_THROUGH_3RD else cause
        if (targetBase >= 4) { cell.destHCause = cause; cell.scored = true }
    }

    internal fun circledOrderNumber(order: Int): String {
        return if (order in 1..20) {
            ('\u2460'.code + order - 1).toChar().toString()
        } else {
            "($order)"
        }
    }

    internal class OrderStatsTally(
        var plateAppearances: Int = 0,
        var atBats: Int = 0,
        var hits: Int = 0,
        var doubles: Int = 0,
        var triples: Int = 0,
        var homeRuns: Int = 0,
        var rbi: Int = 0,
        var walks: Int = 0,
        var hbp: Int = 0,
        var strikeouts: Int = 0,
        var sacrifices: Int = 0,
        var stolenBases: Int = 0,
        var sacrificeBunts: Int = 0,
        var sacrificeFlies: Int = 0
    )

    internal class MutableCellBuilder(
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
