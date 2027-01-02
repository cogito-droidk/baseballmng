package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSubstitution
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.ui.detail.ScorebookConfig

/**
 * Issue #54「紙スコアからの後追い高速転記モード」の純粋エンジン。
 *
 * 既存のリアルタイム入力（ScoreEntryViewModel）と完全同一の PitchRecord / GameLineup /
 * GameSubstitution を生成し、集計・判定は PlayClassification / GameStateReducer を単一ソースとする。
 */
object FastTranscribeEngine {

    const val PITCH_SUPPLEMENT_DETAIL = "投球数補完"

    private fun runnerBits(r1: Boolean, r2: Boolean, r3: Boolean): String =
        "${if (r1) "1" else "0"}${if (r2) "1" else "0"}${if (r3) "1" else "0"}"

    /**
     * 状況（アウト数・走者有無）に応じて下段の状況別打席結果ボタンを返す。
     */
    fun availableContextualAtBatKinds(liveState: LiveGameState): List<FastTranscribeAtBatKind> {
        val hasRunner1 = liveState.runner1 != null
        val hasRunner2 = liveState.runner2 != null
        val hasRunner3 = liveState.runner3 != null
        val runnerCount = listOf(hasRunner1, hasRunner2, hasRunner3).count { it }
        val hasAnyRunner = runnerCount > 0
        val outs = liveState.outs
        return buildList {
            if (outs < 2 && hasRunner1) {
                add(FastTranscribeAtBatKind.DOUBLE_PLAY)
            }
            if (outs == 0 && runnerCount >= 2) {
                add(FastTranscribeAtBatKind.TRIPLE_PLAY)
            }
            if (outs < 2 && hasAnyRunner) {
                add(FastTranscribeAtBatKind.SAC_HIT)
            }
            if (outs < 2 && hasRunner3) {
                add(FastTranscribeAtBatKind.SAC_FLY)
            }
            if (hasAnyRunner) {
                add(FastTranscribeAtBatKind.FIELDERS_CHOICE)
            }
            if (outs == 2 || !hasRunner1) {
                add(FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE)
            }
            add(FastTranscribeAtBatKind.INTENTIONAL_WALK)
            add(FastTranscribeAtBatKind.INTERFERENCE)
        }
    }

    /**
     * 現在の走者状況に応じて、走塁イベントの対象候補（塁番号）を返す（先行走者優先: 3→2→1）。
     */
    fun activeRunnerBases(liveState: LiveGameState): List<Int> = buildList {
        if (liveState.runner3 != null) add(3)
        if (liveState.runner2 != null) add(2)
        if (liveState.runner1 != null) add(1)
    }

    /**
     * 打球方向（任意）と打席結果から、送球経路・守備帰属・打球種別・落下位置を自動補完する。
     */
    fun resolveFieldingAutoComplete(
        kind: FastTranscribeAtBatKind,
        direction: FastTranscribeDirection?
    ): FastTranscribeFieldingResolution {
        val primary = direction?.primaryFielder
        return when (kind) {
            FastTranscribeAtBatKind.SINGLE,
            FastTranscribeAtBatKind.DOUBLE,
            FastTranscribeAtBatKind.TRIPLE,
            FastTranscribeAtBatKind.HOME_RUN -> {
                val fielders = direction?.fielders.orEmpty()
                val seq = direction?.takeIf { it.isGap }?.code
                val hitLoc = if (direction?.isGap == true) PitchRecord.HIT_LOC_GAP else null
                FastTranscribeFieldingResolution(
                    selectedFielders = fielders,
                    playSequence = seq,
                    battedBallType = null,
                    hitLocation = hitLoc
                )
            }

            FastTranscribeAtBatKind.GROUND_OUT -> {
                val fielders = when {
                    primary == null -> emptyList()
                    primary == 3 -> listOf(3)
                    primary in 1..6 -> listOf(primary, 3)
                    else -> listOf(primary, 3)
                }
                FastTranscribeFieldingResolution(
                    selectedFielders = fielders,
                    playSequence = if (fielders.isNotEmpty()) fielders.joinToString("-") else null,
                    battedBallType = "ゴロ"
                )
            }

            FastTranscribeAtBatKind.FLY_OUT -> {
                val fielders = primary?.let { listOf(it) }.orEmpty()
                FastTranscribeFieldingResolution(
                    selectedFielders = fielders,
                    playSequence = if (fielders.isNotEmpty()) fielders.joinToString("-") else null,
                    battedBallType = "フライ"
                )
            }

            FastTranscribeAtBatKind.LINE_OUT -> {
                val fielders = primary?.let { listOf(it) }.orEmpty()
                FastTranscribeFieldingResolution(
                    selectedFielders = fielders,
                    playSequence = if (fielders.isNotEmpty()) fielders.joinToString("-") else null,
                    battedBallType = "ライナー"
                )
            }

            FastTranscribeAtBatKind.ERROR -> {
                if (primary != null) {
                    FastTranscribeFieldingResolution(
                        selectedFielders = listOf(primary),
                        playSequence = "${primary}E",
                        errorFielder = primary,
                        battedBallType = null
                    )
                } else {
                    FastTranscribeFieldingResolution(
                        selectedFielders = emptyList(),
                        playSequence = null,
                        errorFielder = null,
                        battedBallType = null
                    )
                }
            }

            FastTranscribeAtBatKind.DOUBLE_PLAY -> {
                val dpFielders = when (primary) {
                    6 -> listOf(6, 4, 3)
                    4 -> listOf(4, 6, 3)
                    5 -> listOf(5, 4, 3)
                    1 -> listOf(1, 6, 3)
                    3 -> listOf(3, 6, 3)
                    2 -> listOf(2, 6, 3)
                    null -> listOf(6, 4, 3)
                    else -> listOf(primary, 4, 3)
                }
                FastTranscribeFieldingResolution(
                    selectedFielders = dpFielders,
                    playSequence = dpFielders.joinToString("-"),
                    battedBallType = "ゴロ"
                )
            }

            FastTranscribeAtBatKind.SAC_HIT -> {
                val fielders = when (primary) {
                    null -> listOf(1, 3)
                    3 -> listOf(3)
                    else -> listOf(primary, 3)
                }
                FastTranscribeFieldingResolution(
                    selectedFielders = fielders,
                    playSequence = fielders.joinToString("-"),
                    battedBallType = "バント"
                )
            }

            FastTranscribeAtBatKind.SAC_FLY -> {
                val fielders = primary?.let { listOf(it) } ?: listOf(8)
                FastTranscribeFieldingResolution(
                    selectedFielders = fielders,
                    playSequence = fielders.joinToString("-"),
                    battedBallType = "フライ"
                )
            }

            FastTranscribeAtBatKind.FIELDERS_CHOICE -> {
                val f = primary ?: 6
                FastTranscribeFieldingResolution(
                    selectedFielders = listOf(f),
                    playSequence = "${f}FC",
                    battedBallType = "ゴロ"
                )
            }

            FastTranscribeAtBatKind.STRIKEOUT -> {
                FastTranscribeFieldingResolution(
                    selectedFielders = emptyList(),
                    playSequence = null
                )
            }

            FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE -> {
                FastTranscribeFieldingResolution(
                    selectedFielders = listOf(2),
                    playSequence = null
                )
            }

            FastTranscribeAtBatKind.TRIPLE_PLAY -> {
                val tpFielders = when (primary) {
                    5 -> listOf(5, 4, 3)
                    6 -> listOf(6, 4, 3)
                    4 -> listOf(4, 6, 3)
                    null -> listOf(5, 4, 3)
                    else -> listOf(primary, 4, 3)
                }
                FastTranscribeFieldingResolution(
                    selectedFielders = tpFielders,
                    playSequence = tpFielders.joinToString("-"),
                    battedBallType = "ゴロ"
                )
            }

            FastTranscribeAtBatKind.INTERFERENCE -> FastTranscribeFieldingResolution(
                selectedFielders = listOf(2),
                playSequence = "2打妨",
                errorFielder = 2
            )

            FastTranscribeAtBatKind.WALK,
            FastTranscribeAtBatKind.INTENTIONAL_WALK,
            FastTranscribeAtBatKind.HBP -> FastTranscribeFieldingResolution()
        }
    }

    /**
     * 打席結果レコード（EVENT_AT_BAT）を生成する。
     * ScoreEntryViewModel.recordPlayResultUnlocked と完全同一の形式で PitchRecord を構築する。
     */
    fun buildAtBatRecord(
        id: Long,
        gameId: Long,
        liveState: LiveGameState,
        batterId: Long,
        pitcherId: Long,
        battingOrder: Int,
        kind: FastTranscribeAtBatKind,
        direction: FastTranscribeDirection?,
        countAsPitch: Boolean = false,
        memo: String = ""
    ): PitchRecord {
        val statusBefore = runnerBits(
            liveState.runner1 != null,
            liveState.runner2 != null,
            liveState.runner3 != null
        )
        val symbols = ScorebookConfig.symbols
        val fielding = resolveFieldingAutoComplete(kind, direction)

        // 振り逃げは 2アウトまたは1塁空きならセーフ、そうでなければアウトとして整合を保つ
        val isDroppedStrikeSafe = kind == FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE &&
            (liveState.outs == 2 || liveState.runner1 == null)
        val effectiveDetail = if (kind == FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE && !isDroppedStrikeSafe) {
            "振り逃げ(アウト)"
        } else {
            kind.detail
        }

        val (batterDest, r1Dest, r2Dest, r3Dest) = computeStandardDestinations(
            kind = kind,
            isDroppedStrikeSafe = isDroppedStrikeSafe,
            liveState = liveState
        )

        val movements = mutableListOf<RunnerMovement>()
        var runningOuts = liveState.outs
        var runs = 0

        fun addExistingRunner(playerId: Long?, fromBase: Int, dest: Int?) {
            if (playerId == null) return
            val target = dest ?: fromBase
            if (target == 0) {
                runningOuts++
                val cause = when (kind) {
                    FastTranscribeAtBatKind.DOUBLE_PLAY -> symbols.doublePlay
                    else -> "$battingOrder"
                }
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = 0,
                        isOut = true,
                        outCount = runningOuts,
                        cause = cause
                    )
                )
            } else {
                if (target == 4) runs++
                val scoredByErr = target == 4 && kind == FastTranscribeAtBatKind.ERROR
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = target,
                        isOut = false,
                        cause = if (target > fromBase) "$battingOrder" else "",
                        scoredByError = scoredByErr
                    )
                )
            }
        }

        addExistingRunner(liveState.runner3, 3, r3Dest)
        addExistingRunner(liveState.runner2, 2, r2Dest)
        addExistingRunner(liveState.runner1, 1, r1Dest)

        if (batterDest == 0) {
            runningOuts++
            movements.add(
                RunnerMovement(
                    playerId = batterId,
                    fromBase = 0,
                    toBase = 0,
                    isOut = true,
                    outCount = runningOuts,
                    cause = effectiveDetail
                )
            )
        } else {
            if (batterDest == 4) runs++
            movements.add(
                RunnerMovement(
                    playerId = batterId,
                    fromBase = 0,
                    toBase = batterDest,
                    isOut = false,
                    cause = effectiveDetail,
                    scoredByError = batterDest == 4 && kind == FastTranscribeAtBatKind.ERROR
                )
            )
        }

        val a1 = movements.any { !it.isOut && it.toBase == 1 }
        val a2 = movements.any { !it.isOut && it.toBase == 2 }
        val a3 = movements.any { !it.isOut && it.toBase == 3 }

        val isSafe = batterDest > 0
        val normalizedType = GameStateReducer.normalizePlayResultType(effectiveDetail, isSafe)
        val effectivePlaySeq = if (kind == FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE && !isDroppedStrikeSafe) {
            "2-3"
        } else {
            fielding.playSequence
        }
        val firstFielder = fielding.selectedFielders.firstOrNull()
        val pitchResultLabel = when (effectiveDetail) {
            in PlayClassification.WALK_AND_HBP_DETAILS -> "ボール"
            in PlayClassification.STRIKEOUT_DETAILS -> "ストライク"
            else -> "インプレイ"
        }
        val rbi = computeStandardRbi(kind, runs, liveState)
        val outsRecorded = movements.count { it.isOut }

        return PitchRecord(
            id = id,
            gameId = gameId,
            inning = liveState.inning,
            isTop = liveState.isTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = if (countAsPitch) 1 else 0,
            pitchResult = pitchResultLabel,
            playResultType = normalizedType,
            playResultDetail = effectiveDetail,
            fielderInvolved = firstFielder,
            outsBefore = liveState.outs,
            rbi = rbi,
            runsScored = runs,
            runnerStatusBefore = statusBefore,
            runnerStatusAfter = runnerBits(a1, a2, a3),
            playSequence = effectivePlaySeq,
            outsRecorded = outsRecorded,
            eventType = PitchRecord.EVENT_AT_BAT,
            battingOrder = battingOrder,
            pitchSubType = when (effectiveDetail) {
                "見逃し三振" -> PitchRecord.PITCH_SUB_CALLED
                "空振り三振", "振り逃げ(セーフ)", "振り逃げ(アウト)" -> PitchRecord.PITCH_SUB_SWING
                else -> null
            },
            runnerMovements = movements,
            isPitchCounted = countAsPitch,
            errorFielder = fielding.errorFielder,
            battedBallType = fielding.battedBallType,
            hitLocation = fielding.hitLocation,
            isEarnedRun = PlayClassification.resolveAtBatIsEarnedRun(
                playResultType = normalizedType,
                playResultDetail = effectiveDetail,
                memo = memo.trim().ifBlank { fielding.memo }
            ),
            memo = memo.trim().ifBlank { fielding.memo }
        )
    }

    /**
     * 現在の打者の打席中イベント（盗塁/ダブルスチール/盗塁死/暴投/捕逸/牽制死）を生成する。
     * 打順を進めず、battingOrder は現在打者のものを維持する。
     */
    fun buildRunnerEventRecord(
        id: Long,
        gameId: Long,
        liveState: LiveGameState,
        pitcherId: Long,
        currentBattingOrder: Int,
        eventKind: FastTranscribeRunnerEventKind,
        targetBase: Int? = null,
        memo: String = ""
    ): PitchRecord? {
        val activeBases = activeRunnerBases(liveState)
        if (activeBases.isEmpty()) return null

        val runnerByBase = mapOf(
            1 to liveState.runner1,
            2 to liveState.runner2,
            3 to liveState.runner3
        )
        val statusBefore = runnerBits(
            liveState.runner1 != null,
            liveState.runner2 != null,
            liveState.runner3 != null
        )

        val chosenBase = targetBase?.takeIf { it in activeBases } ?: activeBases.first()
        val chosenPlayerId = runnerByBase[chosenBase] ?: return null

        var r1Dest: Int? = if (liveState.runner1 != null) 1 else null
        var r2Dest: Int? = if (liveState.runner2 != null) 2 else null
        var r3Dest: Int? = if (liveState.runner3 != null) 3 else null

        val playSeq: String? = when (eventKind) {
            FastTranscribeRunnerEventKind.CAUGHT_STEALING -> when (chosenBase) {
                1 -> "2-6"
                2 -> "2-5"
                3 -> "2"
                else -> "2-6"
            }
            FastTranscribeRunnerEventKind.PICKOFF_OUT -> when (chosenBase) {
                1 -> "1-3"
                2 -> "1-4"
                3 -> "1-5"
                else -> "1-3"
            }
            else -> null
        }

        val outCauseCode = when (eventKind) {
            FastTranscribeRunnerEventKind.CAUGHT_STEALING -> if (playSeq != null) "CS $playSeq" else "CS"
            FastTranscribeRunnerEventKind.PICKOFF_OUT -> if (playSeq != null) "ケ$playSeq" else "ケ"
            else -> eventKind.causeCode
        }

        val advancedBases = mutableSetOf<Int>()
        when (eventKind) {
            FastTranscribeRunnerEventKind.STEAL -> {
                if (chosenBase < 3 && runnerByBase[chosenBase + 1] != null) return null
                val next = (chosenBase + 1).coerceAtMost(4)
                when (chosenBase) {
                    1 -> r1Dest = next
                    2 -> r2Dest = next
                    3 -> r3Dest = next
                }
                advancedBases.add(chosenBase)
            }

            FastTranscribeRunnerEventKind.DOUBLE_STEAL -> {
                if (activeBases.size >= 2) {
                    // 先頭2走者を同時に+1塁
                    activeBases.take(2).forEach { b ->
                        val next = (b + 1).coerceAtMost(4)
                        when (b) {
                            1 -> r1Dest = next
                            2 -> r2Dest = next
                            3 -> r3Dest = next
                        }
                        advancedBases.add(b)
                    }
                } else {
                    val b = activeBases.first()
                    val next = (b + 1).coerceAtMost(4)
                    when (b) {
                        1 -> r1Dest = next
                        2 -> r2Dest = next
                        3 -> r3Dest = next
                    }
                    advancedBases.add(b)
                }
            }

            FastTranscribeRunnerEventKind.WILD_PITCH,
            FastTranscribeRunnerEventKind.PASSED_BALL,
            FastTranscribeRunnerEventKind.BALK -> {
                // 全走者が+1塁進塁
                if (liveState.runner3 != null) { r3Dest = 4; advancedBases.add(3) }
                if (liveState.runner2 != null) { r2Dest = 3; advancedBases.add(2) }
                if (liveState.runner1 != null) { r1Dest = 2; advancedBases.add(1) }
            }

            FastTranscribeRunnerEventKind.CAUGHT_STEALING,
            FastTranscribeRunnerEventKind.PICKOFF_OUT -> {
                when (chosenBase) {
                    1 -> r1Dest = 0
                    2 -> r2Dest = 0
                    3 -> r3Dest = 0
                }
            }
        }

        val movements = mutableListOf<RunnerMovement>()
        var runningOuts = liveState.outs
        var runs = 0

        fun addRunner(playerId: Long?, fromBase: Int, dest: Int?) {
            if (playerId == null) return
            val target = dest ?: fromBase
            if (target == 0) {
                runningOuts++
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = 0,
                        isOut = true,
                        outCount = runningOuts,
                        cause = outCauseCode
                    )
                )
            } else {
                if (target == 4) runs++
                val moved = fromBase in advancedBases && target > fromBase
                movements.add(
                    RunnerMovement(
                        playerId = playerId,
                        fromBase = fromBase,
                        toBase = target,
                        isOut = false,
                        cause = if (moved) eventKind.causeCode else ""
                    )
                )
            }
        }

        addRunner(liveState.runner3, 3, r3Dest)
        addRunner(liveState.runner2, 2, r2Dest)
        addRunner(liveState.runner1, 1, r1Dest)

        val a1 = movements.any { !it.isOut && it.toBase == 1 }
        val a2 = movements.any { !it.isOut && it.toBase == 2 }
        val a3 = movements.any { !it.isOut && it.toBase == 3 }
        val outsRecorded = movements.count { it.isOut }

        return PitchRecord(
            id = id,
            gameId = gameId,
            inning = liveState.inning,
            isTop = liveState.isTop,
            batterId = chosenPlayerId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = if (outsRecorded > 0) "アウト" else "その他",
            playResultDetail = eventKind.eventName,
            fielderInvolved = extractFielderNumbers(playSeq).firstOrNull(),
            outsBefore = liveState.outs,
            rbi = 0,
            runsScored = runs,
            runnerStatusBefore = statusBefore,
            runnerStatusAfter = runnerBits(a1, a2, a3),
            playSequence = playSeq,
            runnerOutSequence = if (outsRecorded > 0) playSeq else null,
            outsRecorded = outsRecorded,
            eventType = PitchRecord.EVENT_RUNNER,
            battingOrder = currentBattingOrder,
            runnerMovements = movements,
            isPitchCounted = false,
            isEarnedRun = eventKind != FastTranscribeRunnerEventKind.PASSED_BALL,
            memo = memo.trim()
        )
    }

    /**
     * 直前の確定打球（EVENT_AT_BAT）へ例外進塁補正を適用して更新済み PitchRecord を返す。
     * 変更できない場合は null を返す。
     */
    @Suppress("CyclomaticComplexMethod")
    fun adjustPreviousAtBatRecord(
        record: PitchRecord,
        adjustKind: FastTranscribeAdvanceAdjustKind
    ): PitchRecord? {
        if (GameStateReducer.resolveEventType(record) != PitchRecord.EVENT_AT_BAT) return null
        if (record.runnerMovements.isEmpty()) return null

        val movements = record.runnerMovements.toMutableList()
        val orderNum = record.battingOrder ?: 1

        when (adjustKind) {
            FastTranscribeAdvanceAdjustKind.RUNNER_SCORE -> {
                if (record.outsBefore + movements.count { it.isOut } >= 3) return null
                // 塁上（1〜3塁）の最も進んでいる走者を生還させる
                val idx = movements.indices
                    .filter { !movements[it].isOut && movements[it].toBase in 1..3 }
                    .maxByOrNull { movements[it].toBase } ?: return null
                val mv = movements[idx]
                val isErrorPlay = record.playResultType == "エラー" || record.playResultDetail == "エラー"
                movements[idx] = mv.copy(
                    toBase = 4,
                    isOut = false,
                    cause = mv.cause.ifBlank { "$orderNum" },
                    scoredByError = isErrorPlay
                )
            }

            FastTranscribeAdvanceAdjustKind.EXTRA_BASE,
            FastTranscribeAdvanceAdjustKind.ERROR_EXTRA_BASE -> {
                if (record.outsBefore + movements.count { it.isOut } >= 3) return null
                // 塁上の最も進んでいる走者を+1塁（衝突する場合は先行走者優先）
                val occupied = movements.filter { !it.isOut && it.toBase in 1..3 }.map { it.toBase }.toSet()
                val idx = movements.indices
                    .filter { !movements[it].isOut && movements[it].toBase in 1..3 }
                    .sortedByDescending { movements[it].toBase }
                    .firstOrNull { i ->
                        val next = movements[i].toBase + 1
                        next == 4 || next !in occupied
                    } ?: return null
                val mv = movements[idx]
                val nextBase = (mv.toBase + 1).coerceAtMost(4)
                val isErrorAdvance = adjustKind == FastTranscribeAdvanceAdjustKind.ERROR_EXTRA_BASE
                val isErrorPlay = isErrorAdvance || record.playResultType == "エラー" || record.playResultDetail == "エラー"
                movements[idx] = mv.copy(
                    toBase = nextBase,
                    cause = if (isErrorAdvance) "E" else mv.cause.ifBlank { "$orderNum" },
                    scoredByError = nextBase == 4 && isErrorPlay
                )
            }

            FastTranscribeAdvanceAdjustKind.HOME_TAG_OUT -> {
                if (record.outsBefore + movements.count { it.isOut } >= 3) return null
                // 生還した走者（打者以外を優先）または3塁走者を本塁タッチアウトにする
                val scoredIdx = movements.indices
                    .filter { !movements[it].isOut && movements[it].toBase == 4 }
                    .sortedByDescending { movements[it].fromBase }
                    .firstOrNull()
                val targetIdx = scoredIdx ?: movements.indices
                    .filter { !movements[it].isOut && movements[it].toBase == 3 }
                    .firstOrNull() ?: return null
                val mv = movements[targetIdx]
                val outNum = (record.outsBefore + movements.count { it.isOut } + 1).coerceAtMost(3)
                movements[targetIdx] = mv.copy(
                    toBase = 0,
                    isOut = true,
                    outCount = outNum,
                    cause = "T.O(本)",
                    scoredByError = false
                )
            }

            FastTranscribeAdvanceAdjustKind.SECOND_TAG_OUT,
            FastTranscribeAdvanceAdjustKind.THIRD_TAG_OUT -> {
                if (record.outsBefore + movements.count { it.isOut } >= 3) return null
                val baseTarget = if (adjustKind == FastTranscribeAdvanceAdjustKind.SECOND_TAG_OUT) 2 else 3
                val targetIdx = movements.indices
                    .filter { !movements[it].isOut && movements[it].toBase == baseTarget }
                    .sortedByDescending { movements[it].fromBase }
                    .firstOrNull() ?: return null
                val mv = movements[targetIdx]
                val outNum = (record.outsBefore + movements.count { it.isOut } + 1).coerceAtMost(3)
                movements[targetIdx] = mv.copy(
                    toBase = 0,
                    isOut = true,
                    outCount = outNum,
                    cause = "T.O($baseTarget)",
                    scoredByError = false
                )
            }
        }

        val a1 = movements.any { !it.isOut && it.toBase == 1 }
        val a2 = movements.any { !it.isOut && it.toBase == 2 }
        val a3 = movements.any { !it.isOut && it.toBase == 3 }
        val runsScored = movements.count { !it.isOut && it.toBase == 4 }
        val nonErrorRunsScored = movements.count { mv ->
            !mv.isOut &&
                mv.toBase == 4 &&
                !mv.scoredByError &&
                !mv.cause.contains("E") &&
                !mv.cause.contains("PB", ignoreCase = true) &&
                !mv.cause.contains("捕逸")
        }
        val outsRecorded = movements.count { it.isOut }
        val isErrorAdjust = adjustKind == FastTranscribeAdvanceAdjustKind.ERROR_EXTRA_BASE
        val isNonRbiDetail = record.playResultDetail in PlayClassification.NON_RBI_DETAILS ||
            record.playResultDetail in PlayClassification.STRIKEOUT_DETAILS
        val rbi = when {
            isNonRbiDetail -> 0
            record.playResultType == "エラー" || record.playResultDetail == "エラー" -> 0
            isErrorAdjust -> record.rbi.coerceAtMost(nonErrorRunsScored)
            adjustKind in setOf(
                FastTranscribeAdvanceAdjustKind.HOME_TAG_OUT,
                FastTranscribeAdvanceAdjustKind.SECOND_TAG_OUT,
                FastTranscribeAdvanceAdjustKind.THIRD_TAG_OUT
            ) -> record.rbi.coerceAtMost(nonErrorRunsScored)
            else -> nonErrorRunsScored
        }
        val nextErrorFielder = if (isErrorAdjust && record.errorFielder == null) {
            record.fielderInvolved?.takeIf { it > 0 }
        } else {
            record.errorFielder
        }
        val canSetSecondaryError = isErrorAdjust && record.errorFielder != null && record.secondaryErrorFielder == null
        val nextSecondaryErrorFielder = if (canSetSecondaryError && record.fielderInvolved != record.errorFielder) {
            record.fielderInvolved?.takeIf { it > 0 }
        } else {
            record.secondaryErrorFielder
        }

        return record.copy(
            runnerMovements = movements,
            runnerStatusAfter = runnerBits(a1, a2, a3),
            runsScored = runsScored,
            outsRecorded = outsRecorded,
            rbi = rbi,
            errorFielder = nextErrorFielder,
            secondaryErrorFielder = nextSecondaryErrorFielder,
            isEarnedRun = if (isErrorAdjust && record.runsScored == 0) false else record.isEarnedRun
        )
    }

    /**
     * 交代挿入（投手交代・代打・代走・守備交代）の GameSubstitution / PitchRecord / 更新後ラインナップを生成する。
     */
    @Suppress("CyclomaticComplexMethod")
    fun buildSubstitution(
        recordId: Long,
        subId: Long,
        game: Game,
        lineups: List<GameLineup>,
        liveState: LiveGameState,
        subType: FastTranscribeSubstitutionType,
        teamId: Long,
        outPlayerId: Long,
        inPlayerId: Long,
        newPosition: String? = null,
        subBase: Int? = null,
        currentPitcherId: Long = outPlayerId
    ): FastTranscribeSubstitutionResult? {
        if (inPlayerId == outPlayerId) return null
        val outLineup = lineups.find { it.gameId == game.id && it.teamId == teamId && it.playerId == outPlayerId }
            ?: return null
        val inLineup = lineups.find { it.gameId == game.id && it.teamId == teamId && it.playerId == inPlayerId }
        val resolvedNewPos = when (subType) {
            FastTranscribeSubstitutionType.PITCHER -> "ピッチャー"
            FastTranscribeSubstitutionType.DEFENSE -> newPosition?.takeIf { it.isNotBlank() } ?: outLineup.position
            FastTranscribeSubstitutionType.PINCH_HITTER,
            FastTranscribeSubstitutionType.PINCH_RUNNER -> outLineup.position
        }

        val hasActivePosition = inLineup != null &&
            inLineup.position.isNotBlank() &&
            inLineup.position != "控え"
        val isInPlayerActive = inLineup != null &&
            (inLineup.battingOrder > 0 || inLineup.isDefenseOnly || hasActivePosition)
        val effectiveNewPos = if (isInPlayerActive && subType == FastTranscribeSubstitutionType.DEFENSE) {
            inLineup.position
        } else {
            resolvedNewPos
        }
        val updatedLineups = if (isInPlayerActive) {
            // 出場中選手同士の守備位置交換（打順スロットは維持）
            lineups.map { item ->
                if (item.gameId != game.id || item.teamId != teamId) {
                    item
                } else {
                    when (item.playerId) {
                        outPlayerId -> item.copy(position = inLineup.position)
                        inPlayerId -> item.copy(position = outLineup.position)
                        else -> item
                    }
                }
            }
        } else {
            val mapped = lineups.map { item ->
                if (item.gameId != game.id || item.teamId != teamId) {
                    item
                } else {
                    when (item.playerId) {
                        outPlayerId -> item.copy(
                            battingOrder = 0,
                            position = "控え",
                            isDefenseOnly = false
                        )
                        inPlayerId -> item.copy(
                            battingOrder = if (outLineup.isDefenseOnly) 0 else outLineup.battingOrder,
                            position = resolvedNewPos,
                            isDefenseOnly = outLineup.isDefenseOnly,
                            guestDisplayName = when {
                                item.guestDisplayName.isNotBlank() -> item.guestDisplayName
                                else -> ""
                            }
                        )
                        else -> item
                    }
                }
            }
            if (inLineup == null) {
                mapped + GameLineup(
                    gameId = game.id,
                    playerId = inPlayerId,
                    teamId = teamId,
                    battingOrder = if (outLineup.isDefenseOnly) 0 else outLineup.battingOrder,
                    position = resolvedNewPos,
                    isStarter = false,
                    isDefenseOnly = outLineup.isDefenseOnly,
                    guestDisplayName = ""
                )
            } else {
                mapped
            }
        }

        val resolvedSubBase = if (subType == FastTranscribeSubstitutionType.PINCH_RUNNER) {
            subBase?.takeIf { it in 1..3 } ?: when (outPlayerId) {
                liveState.runner1 -> 1
                liveState.runner2 -> 2
                liveState.runner3 -> 3
                else -> null
            }
        } else {
            null
        }

        val substitution = GameSubstitution(
            id = subId,
            gameId = game.id,
            inning = liveState.inning,
            isTop = liveState.isTop,
            teamId = teamId,
            battingOrder = outLineup.battingOrder,
            outPlayerId = outPlayerId,
            inPlayerId = inPlayerId,
            type = subType.label,
            oldPosition = outLineup.position,
            newPosition = effectiveNewPos
        )

        val status = runnerBits(
            liveState.runner1 != null,
            liveState.runner2 != null,
            liveState.runner3 != null
        )
        val memoText = when (subType) {
            FastTranscribeSubstitutionType.PITCHER -> {
                val isActiveFielder = inLineup != null &&
                    inLineup.battingOrder > 0 &&
                    inLineup.position != "控え" &&
                    inLineup.position != "ピッチャー"
                if (isActiveFielder) "${inLineup.position}→投" else "投手交代"
            }
            FastTranscribeSubstitutionType.DEFENSE -> "${outLineup.position}→$effectiveNewPos"
            FastTranscribeSubstitutionType.PINCH_HITTER -> "PH"
            FastTranscribeSubstitutionType.PINCH_RUNNER -> "PR"
        }
        val record = PitchRecord(
            id = recordId,
            gameId = game.id,
            inning = liveState.inning,
            isTop = liveState.isTop,
            batterId = outPlayerId,
            pitcherId = if (subType == FastTranscribeSubstitutionType.PITCHER) inPlayerId else currentPitcherId,
            pitchNumberInAtBat = 0,
            pitchResult = "選手交代",
            playResultType = "その他",
            playResultDetail = subType.label,
            outsBefore = liveState.outs,
            rbi = 0,
            runsScored = 0,
            runnerStatusBefore = status,
            runnerStatusAfter = status,
            eventType = PitchRecord.EVENT_SUBSTITUTION,
            battingOrder = outLineup.battingOrder,
            subBase = resolvedSubBase,
            subNewPlayerId = inPlayerId,
            isPitchCounted = false,
            memo = memoText
        )

        return FastTranscribeSubstitutionResult(
            updatedLineups = updatedLineups,
            substitution = substitution,
            record = record
        )
    }

    /**
     * 投球数補完レコード群を生成する（既存レコードは変更せず、差分のみを補完）。
     * - OMIT: 空リスト
     * - BY_INNING / GAME_TOTAL: PlayClassification.isCountedPitch == true かつ isPlateAppearance == false な
     *   EVENT_RUNNER("投球数補完") レコードを count 分生成する。
     */
    fun buildPitchSupplementRecords(
        startId: Long,
        gameId: Long,
        inning: Int,
        isTop: Boolean,
        pitcherId: Long,
        targetPitchCount: Int,
        existingCountedPitches: Int
    ): List<PitchRecord> {
        val delta = (targetPitchCount - existingCountedPitches).coerceAtLeast(0)
        if (delta == 0 || pitcherId == 0L || pitcherId == -1L) return emptyList()
        return List(delta) { idx ->
            PitchRecord(
                id = startId + idx,
                gameId = gameId,
                inning = inning,
                isTop = isTop,
                batterId = -1L,
                pitcherId = pitcherId,
                pitchNumberInAtBat = 1,
                pitchResult = "走塁イベント",
                playResultType = null,
                playResultDetail = PITCH_SUPPLEMENT_DETAIL,
                outsBefore = 0,
                rbi = 0,
                runsScored = 0,
                runnerStatusBefore = "000",
                runnerStatusAfter = "000",
                eventType = PitchRecord.EVENT_RUNNER,
                isPitchCounted = true,
                memo = PITCH_SUPPLEMENT_DETAIL
            )
        }
    }

    /**
     * イニング×打順のミニスコアグリッド用データを構築する。
     */
    fun buildMiniGridCells(
        records: List<PitchRecord>,
        isTop: Boolean,
        orderList: List<GameLineup>
    ): Map<Pair<Int, Int>, FastTranscribeGridCell> {
        val playerToOrder = orderList.associate { it.playerId to it.battingOrder }
        val filtered = records
            .filter { rec ->
                rec.isTop == isTop &&
                    GameStateReducer.resolveEventType(rec) !in setOf(
                        PitchRecord.EVENT_INNING_CHANGE,
                        PitchRecord.EVENT_SUBSTITUTION
                    ) &&
                    rec.playResultDetail != PITCH_SUPPLEMENT_DETAIL &&
                    (!rec.playResultDetail.isNullOrBlank() || !rec.playResultType.isNullOrBlank())
            }
            .mapNotNull { rec ->
                val order = rec.battingOrder?.takeIf { it > 0 } ?: playerToOrder[rec.batterId]
                if (order != null && order > 0) Triple(rec.inning, order, rec) else null
            }

        return filtered
            .groupBy({ it.first to it.second }, { it.third })
            .mapValues { (key, list) ->
                val main = list.lastOrNull { PlayClassification.isPlateAppearance(it) } ?: list.last()
                val label = formatMatrixCellLabel(main)
                val effType = PlayClassification.effectivePlayResultType(main)
                FastTranscribeGridCell(
                    inning = key.first,
                    battingOrder = key.second,
                    records = list,
                    label = label,
                    isHit = effType == "安打",
                    isWalkOrSac = effType == "四死球" || PlayClassification.isSacrifice(main),
                    isOut = effType == "アウト"
                )
            }
    }

    private data class StandardDestinations(
        val batterDest: Int,
        val r1Dest: Int?,
        val r2Dest: Int?,
        val r3Dest: Int?
    )

    private fun computeStandardDestinations(
        kind: FastTranscribeAtBatKind,
        isDroppedStrikeSafe: Boolean,
        liveState: LiveGameState
    ): StandardDestinations {
        val r1 = liveState.runner1 != null
        val r2 = liveState.runner2 != null
        val r3 = liveState.runner3 != null

        return when (kind) {
            FastTranscribeAtBatKind.SINGLE -> StandardDestinations(
                batterDest = 1,
                r1Dest = if (r1) 2 else null,
                r2Dest = if (r2) 3 else null,
                r3Dest = if (r3) 4 else null
            )

            FastTranscribeAtBatKind.DOUBLE -> StandardDestinations(
                batterDest = 2,
                r1Dest = if (r1) 3 else null,
                r2Dest = if (r2) 4 else null,
                r3Dest = if (r3) 4 else null
            )

            FastTranscribeAtBatKind.TRIPLE -> StandardDestinations(
                batterDest = 3,
                r1Dest = if (r1) 4 else null,
                r2Dest = if (r2) 4 else null,
                r3Dest = if (r3) 4 else null
            )

            FastTranscribeAtBatKind.HOME_RUN -> StandardDestinations(
                batterDest = 4,
                r1Dest = if (r1) 4 else null,
                r2Dest = if (r2) 4 else null,
                r3Dest = if (r3) 4 else null
            )

            FastTranscribeAtBatKind.WALK,
            FastTranscribeAtBatKind.INTENTIONAL_WALK,
            FastTranscribeAtBatKind.INTERFERENCE,
            FastTranscribeAtBatKind.HBP,
            FastTranscribeAtBatKind.ERROR -> StandardDestinations(
                batterDest = 1,
                r1Dest = if (r1) 2 else null,
                r2Dest = if (r2) (if (r1) 3 else 2) else null,
                r3Dest = if (r3) (if (r1 && r2) 4 else 3) else null
            )

            FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE -> if (isDroppedStrikeSafe) {
                StandardDestinations(
                    batterDest = 1,
                    r1Dest = if (r1) 2 else null,
                    r2Dest = if (r2) (if (r1) 3 else 2) else null,
                    r3Dest = if (r3) (if (r1 && r2) 4 else 3) else null
                )
            } else {
                StandardDestinations(
                    batterDest = 0,
                    r1Dest = if (r1) 1 else null,
                    r2Dest = if (r2) 2 else null,
                    r3Dest = if (r3) 3 else null
                )
            }

            FastTranscribeAtBatKind.GROUND_OUT,
            FastTranscribeAtBatKind.FLY_OUT,
            FastTranscribeAtBatKind.LINE_OUT,
            FastTranscribeAtBatKind.STRIKEOUT -> StandardDestinations(
                batterDest = 0,
                r1Dest = if (r1) 1 else null,
                r2Dest = if (r2) 2 else null,
                r3Dest = if (r3) 3 else null
            )

            FastTranscribeAtBatKind.DOUBLE_PLAY -> if (liveState.outs >= 2) {
                StandardDestinations(
                    batterDest = 0,
                    r1Dest = if (r1) 1 else null,
                    r2Dest = if (r2) 2 else null,
                    r3Dest = if (r3) 3 else null
                )
            } else {
                StandardDestinations(
                    batterDest = 0,
                    r1Dest = if (r1) 0 else null,
                    r2Dest = if (r2) (if (r3 && liveState.outs > 0) 2 else 3) else null,
                    r3Dest = if (r3) (if (liveState.outs == 0) 4 else 3) else null
                )
            }

            FastTranscribeAtBatKind.TRIPLE_PLAY -> when {
                liveState.outs >= 2 -> StandardDestinations(
                    batterDest = 0,
                    r1Dest = if (r1) 1 else null,
                    r2Dest = if (r2) 2 else null,
                    r3Dest = if (r3) 3 else null
                )
                liveState.outs == 1 -> StandardDestinations(
                    batterDest = 0,
                    r1Dest = if (r1) 0 else null,
                    r2Dest = if (r2) 2 else null,
                    r3Dest = if (r3) 3 else null
                )
                else -> StandardDestinations(
                    batterDest = 0,
                    r1Dest = if (r1) 0 else null,
                    r2Dest = if (r2 && (!r1 || !r3)) 0 else if (r2) 2 else null,
                    r3Dest = if (r3 && (r2 || r1)) 0 else if (r3) 3 else null
                )
            }

            FastTranscribeAtBatKind.SAC_HIT -> StandardDestinations(
                batterDest = 0,
                r1Dest = if (r1) 2 else null,
                r2Dest = if (r2) 3 else null,
                r3Dest = if (r3) 4 else null
            )

            FastTranscribeAtBatKind.SAC_FLY -> StandardDestinations(
                batterDest = 0,
                r1Dest = if (r1) 1 else null,
                r2Dest = if (r2) 2 else null,
                r3Dest = if (r3) 4 else null
            )

            FastTranscribeAtBatKind.FIELDERS_CHOICE -> when {
                r3 -> StandardDestinations(
                    batterDest = 1,
                    r1Dest = if (r1) 2 else null,
                    r2Dest = if (r2) 3 else null,
                    r3Dest = 0
                )
                r2 -> StandardDestinations(
                    batterDest = 1,
                    r1Dest = if (r1) 2 else null,
                    r2Dest = 0,
                    r3Dest = null
                )
                r1 -> StandardDestinations(
                    batterDest = 1,
                    r1Dest = 0,
                    r2Dest = null,
                    r3Dest = null
                )
                else -> StandardDestinations(
                    batterDest = 1,
                    r1Dest = null,
                    r2Dest = null,
                    r3Dest = null
                )
            }
        }
    }

    private fun computeStandardRbi(
        kind: FastTranscribeAtBatKind,
        runsScored: Int,
        @Suppress("UNUSED_PARAMETER") liveState: LiveGameState
    ): Int {
        val (type, detail) = when (kind) {
            FastTranscribeAtBatKind.ERROR -> "エラー" to "エラー"
            FastTranscribeAtBatKind.DOUBLE_PLAY -> "アウト" to "併殺打"
            FastTranscribeAtBatKind.TRIPLE_PLAY -> "アウト" to "三重殺"
            FastTranscribeAtBatKind.INTERFERENCE -> "その他" to "打撃妨害"
            FastTranscribeAtBatKind.DROPPED_THIRD_STRIKE -> "その他" to "振り逃げ(セーフ)"
            else -> null to null
        }
        return PlayClassification.computeStandardRbi(
            isRunnerEvent = false,
            playResultType = type,
            playResultDetail = detail,
            runsScored = runsScored
        )
    }

    /**
     * 3アウト未満の強制攻守交代（得点交代制・時間切れ等）レコードを生成する。
     */
    fun buildManualChangeRecord(
        id: Long,
        gameId: Long,
        liveState: LiveGameState,
        batterId: Long,
        pitcherId: Long
    ): PitchRecord {
        val nextIsTop = !liveState.isTop
        val nextInning = if (liveState.isTop) liveState.inning else liveState.inning + 1
        return PitchRecord(
            id = id,
            gameId = gameId,
            inning = nextInning,
            isTop = nextIsTop,
            batterId = batterId,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 0,
            pitchResult = "チェンジ",
            playResultType = "その他",
            playResultDetail = "攻守交代",
            runnerStatusBefore = "000",
            runnerStatusAfter = "000",
            runsScored = 0,
            outsBefore = liveState.outs,
            eventType = PitchRecord.EVENT_INNING_CHANGE,
            isPitchCounted = false
        )
    }

    /**
     * タイブレーク配置（GameStateReducer 互換の EVENT_RUNNER / "タイブレーク配置"）レコードを生成する。
     */
    fun buildTieBreakerRecord(
        id: Long,
        gameId: Long,
        liveState: LiveGameState,
        pitcherId: Long,
        currentBattingOrder: Int,
        mode: FastTranscribeTieBreakerMode,
        runnerPlayerIds: Map<Int, Long>
    ): PitchRecord {
        val movements = mode.runnerBases.sorted().mapNotNull { base ->
            val pid = runnerPlayerIds[base] ?: return@mapNotNull null
            RunnerMovement(
                playerId = pid,
                fromBase = 0,
                toBase = base,
                isOut = false,
                cause = "TB",
                isTieBreakerRunner = true
            )
        }
        val statusAfter = runnerBits(
            movements.any { it.toBase == 1 },
            movements.any { it.toBase == 2 },
            movements.any { it.toBase == 3 }
        )
        return PitchRecord(
            id = id,
            gameId = gameId,
            inning = liveState.inning,
            isTop = liveState.isTop,
            batterId = -1L,
            pitcherId = pitcherId,
            pitchNumberInAtBat = 0,
            pitchResult = "走塁イベント",
            playResultType = "その他",
            playResultDetail = "タイブレーク配置",
            outsBefore = mode.outs,
            outsRecorded = 0,
            rbi = 0,
            runsScored = 0,
            runnerStatusBefore = "000",
            runnerStatusAfter = statusAfter,
            eventType = PitchRecord.EVENT_RUNNER,
            battingOrder = currentBattingOrder,
            runnerMovements = movements,
            isPitchCounted = false,
            isEarnedRun = false,
            memo = "タイブレーク配置（${mode.label}）"
        )
    }
}
