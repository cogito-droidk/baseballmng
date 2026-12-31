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
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.PASS_THROUGH_2ND
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.PASS_THROUGH_3RD
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.RunnerStepResult
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.ScoreSheetBuildContext
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.assignBatterAdvance
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.circledOrderNumber
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.containsAnyDelimiter
import com.example.baseballscoresheet.ui.score.ScoreSheetModelBuilder.splitPlaySequenceParts

@Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements", "ComplexCondition")
internal fun ScoreSheetModelBuilder.applyExistingRunnerMovements(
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
        val stolenRunners = record.runnerMovements.filter { PlayClassification.isStolenBaseMovement(record, it) }
        for (mv in stolenRunners) {
            val stealOrder = when (mv.fromBase) {
                1 -> ctx.base1Key
                2 -> ctx.base2Key
                3 -> ctx.base3Key
                else -> ctx.runnerPlayerToKey[mv.playerId]
            }?.second ?: ctx.orderToPlayerIds.entries.firstOrNull { mv.playerId in it.value }?.key
            if (stealOrder != null) {
                ctx.orderStatsMap.getOrPut(stealOrder) { ScoreSheetModelBuilder.OrderStatsTally() }.stolenBases++
            }
        }
        for (mv in record.runnerMovements.filter { it.fromBase > 0 }) {
            step.movedFromBases.add(mv.fromBase)
            val rKey = when (mv.fromBase) {
                1 -> ctx.base1Key
                2 -> ctx.base2Key
                3 -> ctx.base3Key
                else -> ctx.runnerPlayerToKey[mv.playerId]
            } ?: continue
            val rCell = ctx.cellMap[rKey] ?: continue
            val rawCause = when {
                mv.scoredByError && mv.cause.isBlank() -> record.errorFielder?.let { "${ctx.symbols.error}$it" } ?: ctx.symbols.error
                mv.cause.isBlank() || mv.cause == "$order" -> orderStr
                else -> mv.cause
            }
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
                val parsedTagOutBase = when {
                    mv.cause.contains("(本)") || mv.cause.contains("(4)") -> 4
                    mv.cause.contains("(3)") -> 3
                    mv.cause.contains("(2)") -> 2
                    else -> null
                }
                rCell.outOnBase = parsedTagOutBase ?: if (mv.toBase in 2..4) mv.toBase else (mv.fromBase + 1).coerceIn(2, 4)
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
                            detail != "エラー" &&
                            detail !in PlayClassification.NON_RBI_DETAILS &&
                            detail !in PlayClassification.STRIKEOUT_DETAILS
                        val homeLabel = when {
                            mv.scoredByError && mv.cause.isBlank() ->
                                record.errorFielder?.let { "${ctx.symbols.error}$it" } ?: ctx.symbols.error
                            isRbiScore && (mv.cause.isBlank() || mv.cause == "$order") ->
                                circledOrderNumber(order)
                            else -> causeLabel
                        }
                        rCell.destHCause = appendAdvanceCause(rCell.destHCause, homeLabel)
                        rCell.scored = true
                        if (!record.isEarnedRun || mv.scoredByError || !ctx.isCurrentRunEarned(mv.playerId)) {
                            rCell.isEarnedRun = false
                        }
                    }
                }
            }
        }
        return
    }

    applyLegacyExistingRunnerMovements(ctx, record, order, effType, detail, orderStr, eventDpGroupId, step)
}

@Suppress("CyclomaticComplexMethod")
internal fun ScoreSheetModelBuilder.applyLegacyExistingRunnerMovements(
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
    val isRbiEligibleDetail = detail != "エラー" &&
        detail !in PlayClassification.NON_RBI_DETAILS &&
        detail !in PlayClassification.STRIKEOUT_DETAILS
    val legacyHomeCause = if (record.rbi > 0 && isRbiEligibleDetail) {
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
                    if (!record.isEarnedRun || !ctx.isCurrentRunEarned(batterId)) isEarnedRun = false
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
                    if (!record.isEarnedRun || !ctx.isCurrentRunEarned(batterId)) isEarnedRun = false
                }
                remainingRuns--
            } else {
                step.localOuts++
                step.lastOutCell = ctx.cellMap[b3k]?.apply {
                    isOut = true
                    outCount = step.localOuts
                    outOnBase = 4
                    applyLegacyDoubleOrTriplePlayMeta(this, ctx, detail, eventDpGroupId, 4)
                }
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
                    if (!record.isEarnedRun || !ctx.isCurrentRunEarned(batterId)) isEarnedRun = false
                }
                remainingRuns--
            } else {
                step.localOuts++
                step.lastOutCell = ctx.cellMap[b2k]?.apply {
                    isOut = true
                    outCount = step.localOuts
                    outOnBase = 3
                    applyLegacyDoubleOrTriplePlayMeta(this, ctx, detail, eventDpGroupId, 3)
                }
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
                    if (!record.isEarnedRun || !ctx.isCurrentRunEarned(batterId)) isEarnedRun = false
                }
                remainingRuns--
            } else if (detail == "併殺打" || detail == "三重殺") {
                step.localOuts++
                step.lastOutCell = ctx.cellMap[b1k]?.apply {
                    isOut = true
                    outCount = step.localOuts
                    outOnBase = 2
                    applyLegacyDoubleOrTriplePlayMeta(this, ctx, detail, eventDpGroupId, 2)
                }
            } else if (a1 && effType == "アウト") {
                step.next1 = b1k
            }
        } else {
            step.next1 = b1k
        }
    }
}

internal fun ScoreSheetModelBuilder.applyBatterResult(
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
        val safeAdvanceCause = resolveExtraAdvanceCause(ctx, record, orderStr)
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
                assignBatterAdvance(cell, targetBase, safeAdvanceCause)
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
                assignBatterAdvance(cell, targetBase, safeAdvanceCause)
            }
            else -> applyBatterOtherSafeResult(ctx, record, cell, detail, pSeq, safeAdvanceCause, targetBase)
        }

        if (!batterIsOut) {
            when (targetBase) {
                1 -> step.next1 = atBatKey
                2 -> step.next2 = atBatKey
                3 -> step.next3 = atBatKey
            }
            if (targetBase in 1..3 && GameStateReducer.isValidPlayerId(record.batterId)) {
                ctx.runnerPlayerToKey[record.batterId] = atBatKey
            }
        }
    } else {
        applyBatterOutResult(ctx, record, cell, detail, pSeq, batterMovement, eventDpGroupId, step)
    }
}

@Suppress("CyclomaticComplexMethod")
internal fun ScoreSheetModelBuilder.applyBatterHitResult(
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
    val maxOutfieldPos = if (ctx.game.isTeeBall || ctx.game.isTossBall) 10 else 9
    val isOutfieldGap = seqParts.size == 2 && seqParts.all { it in 7..maxOutfieldPos }
    val isInfield = record.isBuntHit || (bases == 1 && (record.fielderInvolved in 1..6) && !isOutfieldGap)
    cell.isInfieldHit = isInfield
    cell.hitLocation = if (record.hitLocation == "TEXAS") null else record.hitLocation
    if (!record.isEarnedRun || batterMovement?.scoredByError == true || !ctx.isCurrentRunEarned(record.batterId)) {
        cell.isEarnedRun = false
    }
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
    val secErrSuffix = record.secondaryErrorFielder?.let { "+${symbols.error}$it" }.orEmpty()
    val extraErrCause = record.errorFielder?.let { "${symbols.error}$it$secErrSuffix" }
        ?: record.secondaryErrorFielder?.let { "${symbols.error}$it" }
        ?: batterMovement?.cause?.takeIf { it == "E" || it.contains(symbols.error) }?.let { symbols.error }
    if (batterIsOut) {
        val mvCauseStr = batterMovement?.cause.orEmpty()
        val parsedOutBase = when {
            mvCauseStr.contains("(本)") || mvCauseStr.contains("(4)") -> 4
            mvCauseStr.contains("(3)") -> 3
            mvCauseStr.contains("(2)") -> 2
            batterMovement != null && batterMovement.toBase in 2..4 -> batterMovement.toBase
            else -> null
        }
        val outBase = parsedOutBase ?: (bases + 1).coerceIn(2, 4)
        // 通過したセーフ塁には赤辺＋←/↓（またはBD）を残す
        for (b in 2 until outBase) {
            val isHitBase = b <= bases
            when (b) {
                2 -> {
                    cell.dest2Cause = when {
                        isHitBase && detail == "エンタイトル二塁打" -> symbols.ballDead
                        isHitBase -> ""
                        else -> PASS_THROUGH_2ND
                    }
                    cell.dest2IsHit = isHitBase
                }
                3 -> {
                    cell.dest3Cause = if (isHitBase) "" else PASS_THROUGH_3RD
                    cell.dest3IsHit = isHitBase
                }
            }
        }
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

internal fun ScoreSheetModelBuilder.applyBatterErrorResult(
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
    val secSuffix = record.secondaryErrorFielder?.let { "+$errSym$it" }.orEmpty()
    val errLabel = when (record.battedBallType) {
        "フライ" -> "⌒${ef ?: ""}$errSym$secSuffix"
        "ライナー" -> "¯${ef ?: ""}$errSym$secSuffix"
        "送球" -> {
            val parts = splitPlaySequenceParts(seq)
            if (parts.size >= 2) {
                val efIdx = if (ef != null) {
                    parts.indexOfFirst { part -> ef in extractFielderNumbers(part) }
                } else {
                    -1
                }
                val baseLabel = if (efIdx >= 0) {
                    parts.mapIndexed { idx, p -> if (idx == efIdx) "$p$errSym" else p }.joinToString("-")
                } else {
                    "${parts.first()}$errSym-${parts.drop(1).joinToString("-")}"
                }
                "$baseLabel$secSuffix"
            } else {
                "${ef ?: ""}$errSym$secSuffix"
            }
        }
        "捕球" -> (if (!seq.isNullOrBlank()) "$seq$errSym" else "${ef ?: ""}$errSym") + secSuffix
        else -> (if (!seq.isNullOrBlank() && seq.containsAnyDelimiter()) {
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
        }) + secSuffix
    }
    cell.dest1Cause = errLabel
    // 2塁以上への進塁時、1塁小部屋と同一 E{ef} の重複を避ける（第2失策があれば E{sec}）
    val advanceErrCause = record.secondaryErrorFielder?.let { "$errSym$it" } ?: "進"
    assignBatterAdvance(cell, targetBase, advanceErrCause)
}

internal fun ScoreSheetModelBuilder.applyBatterOtherSafeResult(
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
        "打撃妨害" -> "${record.fielderInvolved ?: record.errorFielder ?: 2}${symbols.interference}"
        "走塁妨害" -> "${record.fielderInvolved ?: ""}${symbols.obstruction}"
        "バント失敗" -> symbols.sacrificeBuntFail + (pSeq ?: record.fielderInvolved?.toString() ?: "")
        else -> "出"
    }
    cell.dest1IsWalk = detail != "バント失敗"
    assignBatterAdvance(cell, targetBase, orderStr)
}

@Suppress("CyclomaticComplexMethod")
internal fun ScoreSheetModelBuilder.applyBatterOutResult(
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
        "ゴロ" -> pSeq ?: record.fielderInvolved?.let { if (it == 3) "3A" else "$it-3" } ?: "ゴロ"
        "フライ" -> "⌒" + (pSeq ?: record.fielderInvolved?.toString() ?: "飛")
        "ファウルフライ" -> "⌒" + (pSeq ?: record.fielderInvolved?.toString() ?: "飛") + "F"
        "インフィールドフライ" -> "⌒IF" + ((pSeq ?: record.fielderInvolved?.toString())?.let { "($it)" } ?: "")
        "ライナー" -> "¯" + (pSeq ?: record.fielderInvolved?.toString() ?: "直")
        "反則打球" -> "×"
        "三振", "空振り三振" -> symbols.strikeoutSwinging
        "見逃し三振" -> symbols.strikeoutLooking
        "スリーバント失敗" -> symbols.threeBuntStrikeout
        "振り逃げ(アウト)" -> {
            if (isDroppedThirdStrikeTagOut(pSeq, record.runnerOutSequence)) {
                "${symbols.droppedThirdStrike} 2 ${symbols.touchOut}"
            } else if (!pSeq.isNullOrBlank()) {
                "${symbols.droppedThirdStrike} $pSeq"
            } else {
                symbols.droppedThirdStrike
            }
        }
        "犠打", "送りバント" -> symbols.sacrificeBunt + (pSeq ?: record.fielderInvolved?.let { if (it == 3) "3A" else "$it-3" } ?: "犠")
        "バント失敗" -> symbols.sacrificeBuntFail + (pSeq ?: record.fielderInvolved?.let { if (it == 3) "3A" else "$it-3" } ?: "バ")
        "犠飛" -> "${symbols.sacrificeFly}⌒" + (pSeq ?: record.fielderInvolved?.toString() ?: "飛")
        "併殺打" -> "${pSeq ?: ""} ${symbols.doublePlay}".trim()
        "三重殺" -> "${pSeq ?: ""} ${symbols.triplePlay}".trim()
        "守備妨害" -> "${symbols.illegalPlay}${(pSeq ?: record.fielderInvolved?.toString())?.let { "-$it" } ?: ""}"
        "走塁死" -> symbols.touchOut
        else -> pSeq ?: "OUT"
    }
    step.lastOutCell = cell
}

private fun resolveExtraAdvanceCause(
    ctx: ScoreSheetBuildContext,
    record: PitchRecord,
    orderStr: String
): String {
    val errFielder = record.errorFielder
    if (errFielder != null) {
        val secSuffix = record.secondaryErrorFielder?.let { "+${ctx.symbols.error}$it" }.orEmpty()
        return "${ctx.symbols.error}$errFielder$secSuffix"
    }
    if (PlayClassification.isWildPitchRecord(record)) return ctx.symbols.wildPitch
    val memoUpper = record.memo.uppercase()
    if (PlayClassification.isPassedBallRecord(record) || record.memo.contains("捕逸") || memoUpper.contains("PB")) {
        return ctx.symbols.passedBall
    }
    return orderStr
}

private fun applyLegacyDoubleOrTriplePlayMeta(
    cell: MutableCellBuilder,
    ctx: ScoreSheetBuildContext,
    detail: String,
    eventDpGroupId: Int?,
    outBase: Int
) {
    if (detail != "併殺打" && detail != "三重殺") return
    val isTp = detail == "三重殺"
    val sym = if (isTp) ctx.symbols.triplePlay else ctx.symbols.doublePlay
    cell.outText = sym
    when (outBase) {
        2 -> cell.dest2Cause = sym
        3 -> cell.dest3Cause = sym
        4 -> cell.destHCause = sym
    }
    if (isTp) cell.isTriplePlayPart = true else cell.isDoublePlayPart = true
    cell.doublePlayGroupId = eventDpGroupId
}

