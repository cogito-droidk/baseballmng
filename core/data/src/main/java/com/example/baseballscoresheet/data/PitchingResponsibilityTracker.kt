package com.example.baseballscoresheet.data

/**
 * 1イベントで発生した失点・自責点の責任投手ごとの帰属結果。
 */
data class PitcherRunAttribution(
    val pitcherId: Long,
    val runsAllowed: Int,
    val earnedRuns: Int
)

/**
 * [PitchingResponsibilityTracker.processPlay] の処理結果。
 *
 * @property runAttributions 責任投手ごとの失点・自責点増分
 * @property outsAdded このプレーで半イニング3アウト上限内に収まった実アウト加算数
 * @property scoredRunnerEarnedMap 生還走者IDごとの自責点判定（true=自責, false=非自責）
 */
data class PlayResponsibilityResult(
    val runAttributions: List<PitcherRunAttribution>,
    val outsAdded: Int,
    val scoredRunnerEarnedMap: Map<Long, Boolean> = emptyMap()
)

/**
 * 公認野球規則 9.16 に準拠した、ハーフイニング単位の責任走者（Inherited Runners）および
 * 自責点（ER）判定トラッカー。
 *
 * `StatsCalculator` / `GameStateReducer` / `ScoreStatsUtils` の3エンジンで共通利用する。
 * ハーフイニング切替または `EVENT_INNING_CHANGE` 時に [reset] を呼び出すこと。
 */
class PitchingResponsibilityTracker {

    private val baseRunners = arrayOfNulls<Long>(4) // index 1..3 = 1..3塁走者ID
    private val runnerPitcherId = mutableMapOf<Long, Long>()
    private val unearnedRunnerIds = mutableSetOf<Long>()
    private val unearnedAdvanceRunnerBase = mutableMapOf<Long, Int>() // playerId -> 非自責進塁で到達した基準塁(1..3)
    private var foulDropErrorBatterId: Long? = null

    /** 現在の実アウト数（0..3） */
    var actualOuts: Int = 0
        private set

    /** 守備ミスがなければアウトになっていた仮想アウト数（0..3）。3以上でイニング延命（以降すべて非自責）。 */
    var virtualOuts: Int = 0
        private set

    /** ハーフイニング切替時に全状態をリセットする。 */
    fun reset() {
        baseRunners[1] = null
        baseRunners[2] = null
        baseRunners[3] = null
        runnerPitcherId.clear()
        unearnedRunnerIds.clear()
        unearnedAdvanceRunnerBase.clear()
        foulDropErrorBatterId = null
        actualOuts = 0
        virtualOuts = 0
    }

    private fun isValidId(id: Long): Boolean = id != 0L && id != -1L

    /**
     * 代走交代時に、被交代走者の責任投手IDおよび非自責フラグを新走者へ継承する。
     */
    fun onPinchRunner(base: Int, newRunnerId: Long, fallbackReplacedId: Long? = null) {
        if (base !in 1..3 || !isValidId(newRunnerId)) return
        val replacedId = baseRunners[base] ?: fallbackReplacedId
        baseRunners[base] = newRunnerId
        if (replacedId != null && isValidId(replacedId)) {
            val prevPitcher = runnerPitcherId[replacedId]
            if (prevPitcher != null) {
                runnerPitcherId[newRunnerId] = prevPitcher
            } else {
                runnerPitcherId.remove(newRunnerId)
            }
            if (replacedId in unearnedRunnerIds) {
                unearnedRunnerIds.add(newRunnerId)
            } else {
                unearnedRunnerIds.remove(newRunnerId)
            }
            val prevAdvBase = unearnedAdvanceRunnerBase[replacedId]
            if (prevAdvBase != null) {
                unearnedAdvanceRunnerBase[newRunnerId] = prevAdvBase
            } else {
                unearnedAdvanceRunnerBase.remove(newRunnerId)
            }
        }
    }

    /**
     * 打席途中の代打交代時に、ファウル落球エラーの延命対象打者IDを新打者へ引き継ぐ。
     */
    fun onPinchHitter(oldBatterId: Long, newBatterId: Long) {
        val validPair = isValidId(oldBatterId) && isValidId(newBatterId)
        if (validPair && foulDropErrorBatterId == oldBatterId) {
            foulDropErrorBatterId = newBatterId
        }
    }

    /**
     * 1プレー（[record] は `inferCountFinishDetail` 適用後の実効レコードを推奨）を処理し、
     * 責任投手別の失点・自責点帰属と、3アウト上限クランプ済みの実アウト加算数を返す。
     *
     * @param record 処理対象レコード
     * @param legacyScoredIds `runnerMovements` が空のレガシーレコードで推定された生還走者ID一覧
     * @param runnersAfter `runnerMovements` が空のレガシーレコードにおけるプレー後の (1塁, 2塁, 3塁) 走者ID
     */
    fun processPlay(
        record: PitchRecord,
        legacyScoredIds: List<Long> = emptyList(),
        runnersAfter: Triple<Long?, Long?, Long?>? = null
    ): PlayResponsibilityResult {
        val isRunnerEvent = record.eventType == PitchRecord.EVENT_RUNNER ||
            record.pitchResult == "走塁イベント" ||
            record.pitchResult == "牽制"
        val effType = PlayClassification.effectivePlayResultType(record)
        val detail = record.playResultDetail
        val isPa = PlayClassification.isPlateAppearance(record)

        // 1. タイブレーク配置（走者は非自責、一死満塁配置時はアウト数1）
        if (isRunnerEvent && PlayClassification.isTieBreakerRecord(record)) {
            val isLegacyTieBreakDetail = detail == "タイブレーク配置"
            record.runnerMovements.forEach { mv ->
                val isTbRunner = isLegacyTieBreakDetail || PlayClassification.isTieBreakerRunnerMovement(mv)
                if (isValidId(mv.playerId) && isTbRunner) {
                    unearnedRunnerIds.add(mv.playerId)
                    if (isValidId(record.pitcherId)) {
                        runnerPitcherId[mv.playerId] = record.pitcherId
                    }
                    if (!mv.isOut && mv.toBase in 1..3) {
                        baseRunners[mv.toBase] = mv.playerId
                    }
                }
            }
            if (record.outsBefore >= 1 ||
                record.runnerStatusAfter.contains("一死") ||
                record.memo.contains("一死")
            ) {
                val tbOuts = record.outsBefore.coerceIn(1, 2)
                actualOuts = maxOf(actualOuts, tbOuts)
                virtualOuts = maxOf(virtualOuts, tbOuts)
            }
            return PlayResponsibilityResult(emptyList(), 0)
        }

        // 2. ファウル落球エラー検知（この打者が後にアウトにならず出塁/生還した時点で延命扱い）
        if (detail == "ファウル落球エラー" && isValidId(record.batterId)) {
            foulDropErrorBatterId = record.batterId
        }
        val isFoulDropSurvived = isPa &&
            isValidId(record.batterId) &&
            foulDropErrorBatterId == record.batterId &&
            effType != "アウト"
        if (isFoulDropSurvived) {
            unearnedRunnerIds.add(record.batterId)
            virtualOuts = (virtualOuts + 1).coerceAtMost(3)
        }

        // 3. 振り逃げ(セーフ)の暴投/捕逸区別（捕逸由来のみ非自責、暴投/通常振り逃げは自責対象）
        val isDtsSafe = detail == "振り逃げ(セーフ)" || detail == "振り逃げ"
        val isDtsPassedBall = isDtsSafe && isPassedBallOrigin(record)
        val isErrorReach = isPa && detail != "ファウル落球エラー" &&
            (effType == "エラー" || detail == "打撃妨害" || isDtsPassedBall)

        // 4. 得点（生還走者）の責任投手・自責点帰属計算
        val (attributions, runnerEarnedMap) = if (record.runsScored > 0) {
            computeRunAttributions(
                record = record,
                effType = effType,
                detail = detail,
                isDtsPassedBall = isDtsPassedBall,
                legacyScoredIds = legacyScoredIds
            )
        } else {
            emptyList<PitcherRunAttribution>() to emptyMap()
        }

        // 5. プレー後の責任投手・非自責フラグ・塁上走者更新
        val fcInheritedOutRunnerId = if (effType == "野選") {
            record.runnerMovements.firstOrNull { it.fromBase > 0 && it.isOut }?.playerId
        } else null

        if (record.runnerMovements.isNotEmpty()) {
            val batterMv = record.runnerMovements.firstOrNull { it.fromBase == 0 }
            if (batterMv != null && !batterMv.isOut) {
                if (batterMv.toBase in 1..3 && isValidId(batterMv.playerId)) {
                    assignBatterRunnerResponsibility(
                        batterId = batterMv.playerId,
                        currentPitcherId = record.pitcherId,
                        fcInheritedOutRunnerId = fcInheritedOutRunnerId,
                        preserveUnearned = isFoulDropSurvived
                    )
                }
            }
        } else if (isPa && isValidId(record.batterId) && runnersAfter != null) {
            val batterOnBase = runnersAfter.first == record.batterId ||
                runnersAfter.second == record.batterId ||
                runnersAfter.third == record.batterId
            if (batterOnBase) {
                assignBatterRunnerResponsibility(
                    batterId = record.batterId,
                    currentPitcherId = record.pitcherId,
                    fcInheritedOutRunnerId = fcInheritedOutRunnerId,
                    preserveUnearned = isFoulDropSurvived
                )
            }
        }

        if (isErrorReach && isValidId(record.batterId)) {
            unearnedRunnerIds.add(record.batterId)
        }

        // 捕逸・送球エラー進塁等で進塁した走者を非自責進塁としてマーク（複合プレー内の mv.cause / scoredByError も検知）
        val isUnearnedAdvanceEvent = detail in PlayClassification.RUNNER_UNEARNED_ADVANCE_DETAILS ||
            PlayClassification.isPassedBallRecord(record)
        if (record.runnerMovements.isNotEmpty()) {
            for (mv in record.runnerMovements) {
                val advancedBase = mv.fromBase in 1..3 && !mv.isOut && mv.toBase > mv.fromBase
                val isMvUnearnedAdv = isUnearnedAdvanceEvent ||
                    mv.scoredByError ||
                    isErrorOrPbCause(mv.cause)
                val shouldMarkUnearned = advancedBase && mv.toBase in 1..3 && isMvUnearnedAdv
                if (shouldMarkUnearned && isValidId(mv.playerId)) {
                    val prev = unearnedAdvanceRunnerBase[mv.playerId] ?: 0
                    unearnedAdvanceRunnerBase[mv.playerId] = maxOf(prev, mv.toBase)
                }
            }
        }

        if (isPa && record.batterId == foulDropErrorBatterId) {
            foulDropErrorBatterId = null
        }

        // 6. 実アウト数・仮想アウト数の更新
        val rawOuts = PlayClassification.computeOutsRecorded(record)
        val outsAdded = rawOuts.coerceAtMost((3 - actualOuts).coerceAtLeast(0))
        if (outsAdded > 0) {
            actualOuts += outsAdded
            virtualOuts = (virtualOuts + outsAdded).coerceAtMost(3)
        }
        val batterWasOut = record.runnerMovements.any { it.fromBase == 0 && it.isOut }
        if (isErrorReach && !isFoulDropSurvived && !batterWasOut) {
            virtualOuts = (virtualOuts + 1).coerceAtMost(3)
        }

        // 7. 塁上走者マップの更新
        updateBaseRunners(record, runnersAfter)

        return PlayResponsibilityResult(
            runAttributions = attributions,
            outsAdded = outsAdded,
            scoredRunnerEarnedMap = runnerEarnedMap
        )
    }

    private fun isUnearnedAdvanceBlocking(
        playerId: Long,
        isHomeRun: Boolean,
        isExtraBaseHit: Boolean,
        isTriple: Boolean = false
    ): Boolean {
        val advBase = unearnedAdvanceRunnerBase[playerId] ?: return false
        if (isHomeRun) return false
        if (isTriple && advBase <= 3) return false
        return !(isExtraBaseHit && advBase == 2)
    }

    private fun isErrorOrPbCause(cause: String): Boolean =
        cause.contains("PB", ignoreCase = true) ||
            cause.contains("捕逸") ||
            cause.contains("エラー") ||
            cause.contains("E")

    private fun assignBatterRunnerResponsibility(
        batterId: Long,
        currentPitcherId: Long,
        fcInheritedOutRunnerId: Long?,
        preserveUnearned: Boolean
    ) {
        if (!preserveUnearned) {
            unearnedRunnerIds.remove(batterId)
        }
        unearnedAdvanceRunnerBase.remove(batterId)
        if (fcInheritedOutRunnerId != null && isValidId(fcInheritedOutRunnerId)) {
            val inheritedPitcher = runnerPitcherId[fcInheritedOutRunnerId] ?: currentPitcherId
            runnerPitcherId[batterId] = inheritedPitcher
            if (fcInheritedOutRunnerId in unearnedRunnerIds) {
                unearnedRunnerIds.add(batterId)
            }
        } else {
            runnerPitcherId[batterId] = currentPitcherId
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun computeRunAttributions(
        record: PitchRecord,
        effType: String?,
        detail: String?,
        isDtsPassedBall: Boolean,
        legacyScoredIds: List<Long>
    ): Pair<List<PitcherRunAttribution>, Map<Long, Boolean>> {
        val isBatterErrorPlay = effType == "エラー" || detail == "エラー"
        val isRecordBaseUnearned = !record.isEarnedRun ||
            isDtsPassedBall ||
            (record.runnerMovements.isEmpty() && detail in PlayClassification.RUNNER_UNEARNED_ADVANCE_DETAILS)
        val isPlayUnearned = isRecordBaseUnearned ||
            isBatterErrorPlay ||
            detail in PlayClassification.RUNNER_UNEARNED_ADVANCE_DETAILS ||
            (record.runnerMovements.isEmpty() && PlayClassification.isPassedBallRecord(record))

        val runsByPitcher = linkedMapOf<Long, Pair<Int, Int>>() // pitcherId -> (runs, earnedRuns)
        val runnerEarnedMap = linkedMapOf<Long, Boolean>()
        fun addAttribution(pitcherId: Long, isEarned: Boolean) {
            val prev = runsByPitcher[pitcherId] ?: (0 to 0)
            runsByPitcher[pitcherId] = (prev.first + 1) to (prev.second + if (isEarned) 1 else 0)
        }

        val isHomeRun = detail == "本塁打" || detail == "ランニング本塁打"
        val isTriple = detail == "三塁打"
        val isExtraBaseHit = detail in setOf("二塁打", "エンタイトル二塁打", "三塁打")
        if (record.runnerMovements.isNotEmpty()) {
            val scoredMovements = record.runnerMovements
                .filter { !it.isOut && it.toBase == 4 }
                .take(record.runsScored)
            val hasMovementLevelPb = scoredMovements.any { it.cause.contains("PB") || it.cause.contains("捕逸") }
            val recordLevelPbUnearned = PlayClassification.isPassedBallRecord(record) && !hasMovementLevelPb
            for (mv in scoredMovements) {
                val respPitcherId = if (mv.fromBase == 0) {
                    record.pitcherId
                } else {
                    runnerPitcherId[mv.playerId] ?: record.pitcherId
                }
                val isMvPbOrErr = mv.scoredByError || isErrorOrPbCause(mv.cause)
                // 2アウト時の打者エラー出塁は「エラーがなければ3アウトでイニング終了」のため既存走者生還も非自責
                val isBlockedByBatterError = isBatterErrorPlay && (mv.fromBase == 0 || virtualOuts >= 2)
                val isBlockedByUnearnedAdv = isUnearnedAdvanceBlocking(mv.playerId, isHomeRun, isExtraBaseHit, isTriple)
                val isEarned = !isRecordBaseUnearned &&
                    !isBlockedByBatterError &&
                    !recordLevelPbUnearned &&
                    virtualOuts < 3 &&
                    !isMvPbOrErr &&
                    mv.playerId !in unearnedRunnerIds &&
                    !isBlockedByUnearnedAdv
                addAttribution(respPitcherId, isEarned)
                if (mv.playerId != 0L && mv.playerId != -1L) {
                    runnerEarnedMap[mv.playerId] = isEarned
                }
            }
            val remaining = (record.runsScored - scoredMovements.size).coerceAtLeast(0)
            repeat(remaining) {
                addAttribution(record.pitcherId, isEarned = false)
            }
        } else {
            val scoredList = legacyScoredIds.take(record.runsScored)
            for (scoredId in scoredList) {
                val respPitcherId = if (scoredId == record.batterId) {
                    record.pitcherId
                } else {
                    runnerPitcherId[scoredId] ?: record.pitcherId
                }
                val isBlockedByUnearnedAdv = isUnearnedAdvanceBlocking(scoredId, isHomeRun, isExtraBaseHit, isTriple)
                val isEarned = !isPlayUnearned &&
                    virtualOuts < 3 &&
                    scoredId !in unearnedRunnerIds &&
                    !isBlockedByUnearnedAdv
                addAttribution(respPitcherId, isEarned)
                if (isValidId(scoredId)) {
                    runnerEarnedMap[scoredId] = isEarned
                }
            }
            val remaining = (record.runsScored - scoredList.size).coerceAtLeast(0)
            repeat(remaining) {
                addAttribution(record.pitcherId, isEarned = false)
            }
        }

        val attrs = runsByPitcher.map { (pid, pair) ->
            PitcherRunAttribution(
                pitcherId = pid,
                runsAllowed = pair.first,
                earnedRuns = pair.second
            )
        }
        return attrs to runnerEarnedMap
    }

    private fun updateBaseRunners(
        record: PitchRecord,
        runnersAfter: Triple<Long?, Long?, Long?>?
    ) {
        if (record.runnerMovements.isNotEmpty()) {
            var n1 = baseRunners[1]
            var n2 = baseRunners[2]
            var n3 = baseRunners[3]
            for (mv in record.runnerMovements) {
                when (mv.fromBase) {
                    1 -> if (n1 == mv.playerId) n1 = null
                    2 -> if (n2 == mv.playerId) n2 = null
                    3 -> if (n3 == mv.playerId) n3 = null
                }
            }
            for (mv in record.runnerMovements) {
                val validRunner = mv.playerId != 0L && mv.playerId != -1L
                if (!mv.isOut && validRunner && mv.toBase in 1..3) {
                    val target = mv.toBase
                    when (target) {
                        1 -> {
                            if (n1 != null && n1 != mv.playerId) {
                                if (n2 == null) n2 = n1 else if (n3 == null) n3 = n1
                            }
                            n1 = mv.playerId
                        }
                        2 -> {
                            if (n2 != null && n2 != mv.playerId && n3 == null) n3 = n2
                            n2 = mv.playerId
                        }
                        3 -> n3 = mv.playerId
                    }
                }
            }
            baseRunners[1] = n1
            baseRunners[2] = n2
            baseRunners[3] = n3
        } else if (runnersAfter != null) {
            baseRunners[1] = runnersAfter.first
            baseRunners[2] = runnersAfter.second
            baseRunners[3] = runnersAfter.third
        }
    }

    companion object {
        /**
         * 振り逃げ等が捕逸（パスボール）由来かどうかを判定する。
         */
        fun isPassedBallOrigin(record: PitchRecord): Boolean {
            if (PlayClassification.isPassedBallRecord(record)) return true
            val memo = record.memo
            return memo.contains("捕逸") || memo.contains("パスボール")
        }
    }
}
