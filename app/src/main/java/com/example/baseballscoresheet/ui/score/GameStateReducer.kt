package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.data.Game
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.PitchRecord
import com.example.baseballscoresheet.data.PitchingResponsibilityTracker
import com.example.baseballscoresheet.data.PlayClassification
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.RunnerMovement
import com.example.baseballscoresheet.data.Team

object GameStateReducer {

    /** 負IDの助っ人を含め、未設定（0 / -1）以外の有効な選手IDかどうかを判定する。 */
    internal fun isValidPlayerId(id: Long): Boolean = id != 0L && id != -1L

    val RUNNER_OUT_DETAILS = setOf("牽制死", "走塁死", "盗塁死", "離塁アウト", "挟殺死", "挟殺(アウト)", "オーバーラン死", "守備妨害")

    /**
     * 公式ルールに基づくスコアボードの各イニングセル表示文字列を返す
     * - 終了済み・現在攻撃中の半イニングは確定/現在得点（0点なら "0"）
     * - まだ攻撃が始まっていない未来の半イニングは emptyPlaceholder（電光掲示板は "-"、スコアシートは ""）
     * - 試合終了時、後攻リードで最終回裏が未実施だった場合は "X"
     */
    fun resolveScoreboardCellText(
        inning: Int,
        isTopTeam: Boolean,
        currentInning: Int,
        currentIsTop: Boolean,
        isGameFinished: Boolean,
        score: Int?,
        hasTeamBattedInInning: Boolean,
        visitorTotalRuns: Int,
        homeTotalRuns: Int,
        emptyPlaceholder: String = "-"
    ): String {
        if (inning > currentInning) return emptyPlaceholder
        if (inning < currentInning) return (score ?: 0).toString()

        // inning == currentInning
        return if (isTopTeam) {
            // 先攻は現在イニングの表で攻撃中、または表終了して裏に入っているため必ず表示
            (score ?: 0).toString()
        } else {
            if (!currentIsTop) {
                // 裏の攻撃中または裏で終了
                if (isGameFinished && !hasTeamBattedInInning && homeTotalRuns > visitorTotalRuns) {
                    "X"
                } else {
                    (score ?: 0).toString()
                }
            } else {
                // まだ表の攻撃中（裏は未実施）
                if (isGameFinished && !hasTeamBattedInInning && homeTotalRuns > visitorTotalRuns) {
                    "X"
                } else {
                    emptyPlaceholder
                }
            }
        }
    }

    /**
     * 詳細結果から正規化された playResultType を返す
     */
    fun normalizePlayResultType(detail: String?, isSafe: Boolean): String {
        return when (detail) {
            in PlayClassification.HIT_DETAILS -> "安打"
            in PlayClassification.WALK_AND_HBP_DETAILS -> "四死球"
            "エラー" -> "エラー"
            "野選" -> "野選"
            "振り逃げ(セーフ)", "振り逃げ" -> "その他"
            else -> if (isSafe) "その他" else "アウト"
        }
    }

    /**
     * レコードの実効的なイベント種別を判定（旧データ互換）
     */
    fun resolveEventType(record: PitchRecord): String {
        record.eventType?.let { return it }
        return when (record.pitchResult) {
            "チェンジ" -> PitchRecord.EVENT_INNING_CHANGE
            "走塁イベント", "牽制" -> PitchRecord.EVENT_RUNNER
            "選手交代" -> PitchRecord.EVENT_SUBSTITUTION
            "インプレイ" -> PitchRecord.EVENT_AT_BAT
            else -> PitchRecord.EVENT_PITCH
        }
    }

    /**
     * レコードの実効的な playResultType を返す（旧データの誤分類バグを救済）
     */
    fun effectivePlayResultType(record: PitchRecord): String? =
        PlayClassification.effectivePlayResultType(record)

    /**
     * このレコードが投手の投球数にカウントされるか
     */
    fun isCountedPitch(record: PitchRecord): Boolean =
        PlayClassification.isCountedPitch(record)

    /**
     * レコードが1打席の完了イベントかどうか
     */
    fun isAtBatFinishedRecord(record: PitchRecord, ballsBefore: Int, strikesBefore: Int): Boolean {
        val type = resolveEventType(record)
        return when (type) {
            PitchRecord.EVENT_AT_BAT -> true
            PitchRecord.EVENT_PITCH -> {
                if (record.isOverCountContinue) return false
                when (record.pitchResult) {
                    "ボール" -> ballsBefore >= 3 || record.playResultDetail in PlayClassification.WALK_AND_HBP_DETAILS
                    "ストライク" -> strikesBefore >= 2 || record.playResultDetail in PlayClassification.STRIKEOUT_DETAILS
                    else -> {
                        val detail = record.playResultDetail
                        !detail.isNullOrBlank() && (
                            detail in PlayClassification.WALK_AND_HBP_DETAILS ||
                                detail in PlayClassification.HIT_DETAILS ||
                                detail in PlayClassification.STRIKEOUT_DETAILS ||
                                PlayClassification.isSacrifice(record) ||
                                PlayClassification.isInterference(record)
                            )
                    }
                }
            }
            else -> false
        }
    }

    /**
     * チームのアクティブな打順リスト（1..N、全員打ち・Tボール対応）
     */
    fun getTeamOrder(lineups: List<GameLineup>, teamId: Long): List<GameLineup> =
        com.example.baseballscoresheet.data.GuestFielderHelper.activeBattingLineup(lineups, teamId)

    /**
     * 試合レコード全件から現在の試合状態・全成績を正確にリプレイ集計する
     */
    fun reduceGameState(
        game: Game,
        lineups: List<GameLineup>,
        pitchRecords: List<PitchRecord>
    ): LiveGameState {
        val sortedRecords = pitchRecords.sortedBy { it.id }
        val visitorOrder = getTeamOrder(lineups, game.visitorTeamId)
        val homeOrder = getTeamOrder(lineups, game.homeTeamId)
        val visitorOrderSize = maxOf(1, visitorOrder.size)
        val homeOrderSize = maxOf(1, homeOrder.size)

        var inning = 1
        var isTop = true
        var outs = 0
        var balls = 0
        var strikes = 0
        var runner1: Long? = null
        var runner2: Long? = null
        var runner3: Long? = null
        var visitorBatterIndex = 0
        var homeBatterIndex = 0
        var currentAtBatPitches = 0
        var currentInningBatterCount = 1
        var overCountPitchesInAtBat = 0
        val responsibilityTracker = PitchingResponsibilityTracker()

        // 集計用マップ
        val batterStats = mutableMapOf<Long, MutableBatterStats>()
        val pitcherStats = mutableMapOf<Long, MutablePitcherStats>()
        val visitorStats = MutableTeamStats()
        val homeStats = MutableTeamStats()

        fun getBatter(id: Long): MutableBatterStats = batterStats.getOrPut(id) { MutableBatterStats(id) }
        fun getPitcher(id: Long): MutablePitcherStats = pitcherStats.getOrPut(id) { MutablePitcherStats(id) }

        var trackerInning = 1
        var trackerIsTop = true

        fun recordLobAndSwitchHalfInning(battingIsTop: Boolean) {
            val lobRunners = listOfNotNull(runner1, runner2, runner3)
            if (battingIsTop) visitorStats.leftOnBase += lobRunners.size else homeStats.leftOnBase += lobRunners.size
            lobRunners.forEach { id ->
                if (isValidPlayerId(id)) getBatter(id).leftOnBase++
            }
            outs = 0
            runner1 = null
            runner2 = null
            runner3 = null
            balls = 0
            strikes = 0
            currentAtBatPitches = 0
            currentInningBatterCount = 1
            overCountPitchesInAtBat = 0
            if (battingIsTop) {
                isTop = false
            } else {
                isTop = true
                inning++
            }
        }

        for (record in sortedRecords) {
            val evType = resolveEventType(record)

            // 手動攻守交代（チェンジ）はレコードに次のイニングが書かれている場合があるため先に処理
            fun addLeftOnBase(attackIsTop: Boolean) {
                val lobRunners = listOfNotNull(runner1, runner2, runner3)
                if (attackIsTop) visitorStats.leftOnBase += lobRunners.size else homeStats.leftOnBase += lobRunners.size
                lobRunners.forEach { id ->
                    if (isValidPlayerId(id)) getBatter(id).leftOnBase++
                }
            }

            if (evType == PitchRecord.EVENT_INNING_CHANGE) {
                addLeftOnBase(isTop)
                outs = 0
                runner1 = null
                runner2 = null
                runner3 = null
                balls = 0
                strikes = 0
                currentAtBatPitches = 0
                currentInningBatterCount = 1
                overCountPitchesInAtBat = 0
                responsibilityTracker.reset()
                inning = record.inning
                isTop = record.isTop
                trackerInning = record.inning
                trackerIsTop = record.isTop
                continue
            }

            if (record.inning != trackerInning || record.isTop != trackerIsTop) {
                responsibilityTracker.reset()
                trackerInning = record.inning
                trackerIsTop = record.isTop
            }
            if (record.inning != inning || record.isTop != isTop) {
                addLeftOnBase(isTop)
                outs = 0
                runner1 = null
                runner2 = null
                runner3 = null
                balls = 0
                strikes = 0
                currentAtBatPitches = 0
                currentInningBatterCount = 1
                overCountPitchesInAtBat = 0
            }
            // normalizeHalfInningAfterEditWithImpact で3アウト後に無効化されたレコードはスキップし、
            // 終了済みイニングの再オープンや打順・打席数の誤加算を防ぐ
            if (PlayClassification.isNeutralizedAfterThirdOut(record)) {
                continue
            }
            inning = record.inning
            isTop = record.isTop

            val attackTeamStats = if (isTop) visitorStats else homeStats
            val defenseTeamStats = if (isTop) homeStats else visitorStats

            // 選手交代（代走・代打）
            if (evType == PitchRecord.EVENT_SUBSTITUTION) {
                val newId = record.subNewPlayerId
                if (newId != null && isValidPlayerId(newId)) {
                    val subBase = record.subBase
                    if (subBase != null) {
                        val replacedId = when (subBase) {
                            1 -> runner1?.also { runner1 = newId }
                            2 -> runner2?.also { runner2 = newId }
                            3 -> runner3?.also { runner3 = newId }
                            else -> null
                        }
                        if (replacedId != null) {
                            responsibilityTracker.onPinchRunner(subBase, newId, replacedId)
                        }
                    } else if (isValidPlayerId(record.batterId) &&
                        (record.playResultDetail == "代打" ||
                            record.playResultDetail !in PlayClassification.NON_PINCH_HITTER_SUB_DETAILS)
                    ) {
                        responsibilityTracker.onPinchHitter(record.batterId, newId)
                    }
                }
                continue
            }

            // 投手投球数・ストライク/ボール集計（投球数補完レコードは総球数のみ加算）
            if (isCountedPitch(record) && isValidPlayerId(record.pitcherId)) {
                val pStat = getPitcher(record.pitcherId)
                pStat.pitchCount++
                if (!PlayClassification.isPitchSupplementRecord(record)) {
                    when {
                        record.pitchResult == "ボール" -> pStat.balls++
                        PlayClassification.isStrikePitchResult(record) -> pStat.strikes++
                    }
                }
            }

            val effType = effectivePlayResultType(record)
            val detail = record.playResultDetail

            // 失策カウント（守備側チームに加算）
            if (effType == "エラー" || record.errorFielder != null) {
                defenseTeamStats.errors++
            }
            if (record.secondaryErrorFielder != null) {
                defenseTeamStats.errors++
            }

            // 暴投・ボークカウント
            if (isValidPlayerId(record.pitcherId)) {
                if (PlayClassification.isWildPitchRecord(record)) {
                    getPitcher(record.pitcherId).wildPitches++
                }
                if (detail == "ボーク") {
                    getPitcher(record.pitcherId).balks++
                }
            }

            // チーム得点加算（投手別の失点・自責点は PitchingResponsibilityTracker で責任投手へ帰属）
            if (record.runsScored > 0) {
                attackTeamStats.runs += record.runsScored
            }

            val ballsBeforeThisEvent = balls
            val strikesBeforeThisEvent = strikes
            val legacyScoredThisEvent = mutableListOf<Long>()

            // 走者ごとの得点加算（runnerMovements がある場合）
            val preCountedScoredIds = mutableSetOf<Long>()
            if (record.runnerMovements.isNotEmpty()) {
                record.runnerMovements.forEach { mv ->
                    if (!mv.isOut && mv.toBase == 4 && isValidPlayerId(mv.playerId)) {
                        getBatter(mv.playerId).runs++
                        preCountedScoredIds.add(mv.playerId)
                    }
                }
            }

            val outsBeforeThisEvent = outs

            fun applyCompletedAtBat(rec: PitchRecord) {
                val recEffType = effectivePlayResultType(rec)
                val recDetail = rec.playResultDetail
                // 走者＆アウト更新
                if (rec.runnerMovements.isNotEmpty()) {
                    val applied = applyRunnerMovements(rec.runnerMovements, runner1, runner2, runner3)
                    runner1 = applied.r1
                    runner2 = applied.r2
                    runner3 = applied.r3
                    outs += applied.outsAdded
                    applied.scoredIds.forEach { if (isValidPlayerId(it) && it !in preCountedScoredIds) getBatter(it).runs++ }
                } else {
                    // レガシーデータ用フォールバック
                    val legacy = applyLegacyAtBat(rec, recEffType, runner1, runner2, runner3)
                    runner1 = legacy.r1
                    runner2 = legacy.r2
                    runner3 = legacy.r3
                    outs += legacy.outsAdded
                    legacy.scoredIds.forEach {
                        if (isValidPlayerId(it)) {
                            getBatter(it).runs++
                            legacyScoredThisEvent.add(it)
                        }
                    }
                }

                // 打撃成績集計
                val isHit = PlayClassification.isHit(rec)
                val isWalk = PlayClassification.isWalk(rec)
                val isHbp = PlayClassification.isHbp(rec)
                val isWalkOrHbp = isWalk || isHbp
                val isInterference = PlayClassification.isInterference(rec)
                val isSacrifice = PlayClassification.isSacrifice(rec)
                val isSacFly = PlayClassification.isSacFly(rec)
                val isStrikeout = PlayClassification.isStrikeout(rec)

                if (isValidPlayerId(rec.batterId)) {
                    val b = getBatter(rec.batterId)
                    b.plateAppearances++
                    b.rbi += rec.rbi
                    when {
                        isHit -> {
                            b.atBats++
                            b.hits++
                            when (recDetail) {
                                "二塁打", "エンタイトル二塁打" -> b.doubles++
                                "三塁打" -> b.triples++
                                "本塁打", "ランニング本塁打" -> b.homeRuns++
                            }
                        }
                        isWalk -> b.walks++
                        isHbp -> b.hbp++
                        isInterference -> {
                            // 打撃妨害・走塁妨害は打席には含むが打数には含めない
                        }
                        isSacrifice -> {
                            b.sacrifices++
                            if (isSacFly) b.sacrificeFlies++ else b.sacrificeBunts++
                        }
                        isStrikeout -> {
                            b.atBats++
                            b.strikeouts++
                        }
                        else -> b.atBats++
                    }
                }

                // チーム・投手集計
                attackTeamStats.rbi += rec.rbi
                when {
                    isHit -> {
                        attackTeamStats.atBats++
                        attackTeamStats.hits++
                        if (isValidPlayerId(rec.pitcherId)) getPitcher(rec.pitcherId).hitsAllowed++
                    }
                    isWalkOrHbp -> {
                        attackTeamStats.walks++
                        if (isValidPlayerId(rec.pitcherId)) {
                            if (isHbp) getPitcher(rec.pitcherId).hbpAllowed++
                            else getPitcher(rec.pitcherId).walksAllowed++
                        }
                    }
                    isInterference -> {
                        // 打撃妨害・走塁妨害は打数に含めない
                    }
                    isSacrifice -> {
                        attackTeamStats.sacrifices++
                    }
                    isStrikeout -> {
                        attackTeamStats.atBats++
                        attackTeamStats.strikeouts++
                        if (isValidPlayerId(rec.pitcherId)) getPitcher(rec.pitcherId).strikeouts++
                    }
                    else -> {
                        attackTeamStats.atBats++
                        if (recDetail == "併殺打") attackTeamStats.doublePlays++
                    }
                }

                balls = 0
                strikes = 0
                currentAtBatPitches = 0
                overCountPitchesInAtBat = 0
                currentInningBatterCount++
                if (isTop) visitorBatterIndex = (visitorBatterIndex + 1) % visitorOrderSize
                else homeBatterIndex = (homeBatterIndex + 1) % homeOrderSize
            }

            when (evType) {
                PitchRecord.EVENT_PITCH -> {
                    currentAtBatPitches++
                    when (record.pitchResult) {
                        "ボール" -> {
                            if (record.isOverCountContinue) {
                                balls = (balls + 1).coerceAtMost(3)
                                overCountPitchesInAtBat++
                            } else if (!detail.isNullOrBlank() && detail !in PlayClassification.WALK_AND_HBP_DETAILS) {
                                applyCompletedAtBat(record)
                            } else {
                                balls++
                                if (balls >= 4 || detail in PlayClassification.WALK_AND_HBP_DETAILS) {
                                    // 四球確定
                                    if (record.runnerMovements.isNotEmpty()) {
                                        val applied = applyRunnerMovements(record.runnerMovements, runner1, runner2, runner3)
                                        runner1 = applied.r1; runner2 = applied.r2; runner3 = applied.r3
                                        outs += applied.outsAdded
                                        applied.scoredIds.forEach { if (isValidPlayerId(it) && it !in preCountedScoredIds) getBatter(it).runs++ }
                                    } else {
                                        applyWalk(record, runner1, runner2, runner3).let { (n1, n2, n3, scoredIds) ->
                                            scoredIds.forEach {
                                                if (isValidPlayerId(it)) {
                                                    getBatter(it).runs++
                                                    legacyScoredThisEvent.add(it)
                                                }
                                            }
                                            runner1 = n1; runner2 = n2; runner3 = n3
                                        }
                                    }
                                    val isHbpPitch = PlayClassification.isHbp(record)
                                    if (isValidPlayerId(record.batterId)) {
                                        val b = getBatter(record.batterId)
                                        b.plateAppearances++
                                        if (isHbpPitch) b.hbp++ else b.walks++
                                        b.rbi += record.rbi
                                    }
                                    attackTeamStats.walks++
                                    attackTeamStats.rbi += record.rbi
                                    if (isValidPlayerId(record.pitcherId)) {
                                        if (isHbpPitch) getPitcher(record.pitcherId).hbpAllowed++
                                        else getPitcher(record.pitcherId).walksAllowed++
                                    }

                                    balls = 0; strikes = 0; currentAtBatPitches = 0; overCountPitchesInAtBat = 0
                                    currentInningBatterCount++
                                    if (isTop) visitorBatterIndex = (visitorBatterIndex + 1) % visitorOrderSize
                                    else homeBatterIndex = (homeBatterIndex + 1) % homeOrderSize
                                }
                            }
                        }
                        "ストライク" -> {
                            if (record.isOverCountContinue) {
                                strikes = (strikes + 1).coerceAtMost(2)
                                overCountPitchesInAtBat++
                            } else if (!detail.isNullOrBlank() && detail !in PlayClassification.STRIKEOUT_DETAILS) {
                                applyCompletedAtBat(record)
                            } else {
                                strikes++
                                if (strikes >= 3 || detail in PlayClassification.STRIKEOUT_DETAILS) {
                                    val isStrikeoutSafe = detail == "振り逃げ(セーフ)" || detail == "振り逃げ"
                                    if (record.runnerMovements.isNotEmpty()) {
                                        val applied = applyRunnerMovements(record.runnerMovements, runner1, runner2, runner3)
                                        runner1 = applied.r1; runner2 = applied.r2; runner3 = applied.r3
                                        outs += applied.outsAdded
                                        applied.scoredIds.forEach { if (isValidPlayerId(it) && it !in preCountedScoredIds) getBatter(it).runs++ }
                                    } else {
                                        if (isStrikeoutSafe) {
                                            applyWalk(record, runner1, runner2, runner3).let { (n1, n2, n3, scoredIds) ->
                                                scoredIds.forEach {
                                                    if (isValidPlayerId(it)) {
                                                        getBatter(it).runs++
                                                        legacyScoredThisEvent.add(it)
                                                    }
                                                }
                                                runner1 = n1; runner2 = n2; runner3 = n3
                                            }
                                        } else {
                                            outs++
                                        }
                                    }
                                    if (isValidPlayerId(record.batterId)) {
                                        val b = getBatter(record.batterId)
                                        b.plateAppearances++
                                        b.atBats++
                                        b.strikeouts++
                                        b.rbi += record.rbi
                                    }
                                    attackTeamStats.rbi += record.rbi
                                    attackTeamStats.atBats++
                                    attackTeamStats.strikeouts++
                                    if (isValidPlayerId(record.pitcherId)) getPitcher(record.pitcherId).strikeouts++

                                    balls = 0; strikes = 0; currentAtBatPitches = 0; overCountPitchesInAtBat = 0
                                    currentInningBatterCount++
                                    if (isTop) visitorBatterIndex = (visitorBatterIndex + 1) % visitorOrderSize
                                    else homeBatterIndex = (homeBatterIndex + 1) % homeOrderSize
                                }
                            }
                        }
                        "ファウル" -> {
                            if (!detail.isNullOrBlank() && PlayClassification.isPlateAppearance(record)) {
                                applyCompletedAtBat(record)
                            } else if (strikes < 2) {
                                strikes++
                            }
                        }
                        else -> {
                            if (isAtBatFinishedRecord(record, balls, strikes)) {
                                applyCompletedAtBat(record)
                            }
                        }
                    }
                }
                PitchRecord.EVENT_AT_BAT -> {
                    applyCompletedAtBat(record)
                }
                PitchRecord.EVENT_RUNNER -> {
                    if (PlayClassification.isTieBreakerRecord(record)) {
                        val applied = applyRunnerMovements(record.runnerMovements, null, null, null)
                        runner1 = applied.r1
                        runner2 = applied.r2
                        runner3 = applied.r3
                        if (record.outsBefore >= 1 || record.memo.contains("一死")) {
                            outs = maxOf(outs, record.outsBefore.coerceIn(1, 2))
                        }
                        val customOrder = record.battingOrder
                        if (customOrder != null && record.memo.contains(TieBreakerPreset.CUSTOM_ORDER.memoLabel)) {
                            val orderSize = if (isTop) visitorOrderSize else homeOrderSize
                            val targetIdx = (customOrder - 1).coerceIn(0, maxOf(0, orderSize - 1))
                            if (isTop) visitorBatterIndex = targetIdx else homeBatterIndex = targetIdx
                        }
                    } else if (record.runnerMovements.isNotEmpty()) {
                        val applied = applyRunnerMovements(record.runnerMovements, runner1, runner2, runner3)
                        runner1 = applied.r1
                        runner2 = applied.r2
                        runner3 = applied.r3
                        outs += applied.outsAdded
                        applied.scoredIds.forEach { if (isValidPlayerId(it) && it !in preCountedScoredIds) getBatter(it).runs++ }
                    } else {
                        val legacy = applyLegacyRunnerEvent(record, effType, runner1, runner2, runner3)
                        runner1 = legacy.r1
                        runner2 = legacy.r2
                        runner3 = legacy.r3
                        outs += legacy.outsAdded
                        legacy.scoredIds.forEach {
                            if (isValidPlayerId(it)) {
                                getBatter(it).runs++
                                legacyScoredThisEvent.add(it)
                            }
                        }
                    }
                    if (isCountedPitch(record)) {
                        currentAtBatPitches++
                        when (record.pitchResult) {
                            "ボール" -> if (balls < 3) balls++
                            "ストライク", "ファウル" -> if (strikes < 2) strikes++
                        }
                    }
                }
            }

            // 盗塁集計（走塁イベント単独に加え、打席イベント内の同時盗塁ムーブメントも対象）
            val stolenRunners = record.runnerMovements
                .filter { PlayClassification.isStolenBaseMovement(record, it) }
            if (stolenRunners.isNotEmpty()) {
                attackTeamStats.stolenBases += stolenRunners.size
                stolenRunners.forEach { mv ->
                    if (isValidPlayerId(mv.playerId)) getBatter(mv.playerId).stolenBases++
                }
            } else if (detail in PlayClassification.STEAL_EVENT_DETAILS) {
                attackTeamStats.stolenBases++
                if (isValidPlayerId(record.batterId)) getBatter(record.batterId).stolenBases++
            }

            // 責任走者・自責点（公認野球規則 9.16）および投手の奪アウト数加算
            val inferredFinishDetail = PlayClassification.inferCountFinishDetail(
                record,
                ballsBeforeThisEvent,
                strikesBeforeThisEvent
            )
            val effectiveRecForTracker = if (inferredFinishDetail != null) {
                record.copy(
                    playResultDetail = inferredFinishDetail,
                    playResultType = if (inferredFinishDetail == "四球") "四死球" else "アウト"
                )
            } else {
                record
            }
            val responsibilityResult = responsibilityTracker.processPlay(
                record = effectiveRecForTracker,
                legacyScoredIds = legacyScoredThisEvent,
                runnersAfter = Triple(runner1, runner2, runner3)
            )
            for (attr in responsibilityResult.runAttributions) {
                if (isValidPlayerId(attr.pitcherId)) {
                    val pStat = getPitcher(attr.pitcherId)
                    pStat.runsAllowed += attr.runsAllowed
                    pStat.earnedRuns += attr.earnedRuns
                }
            }
            val outsGained = responsibilityResult.outsAdded
            if (outsGained > 0 && isValidPlayerId(record.pitcherId)) {
                getPitcher(record.pitcherId).outsRecorded += outsGained
            }

            // 3アウトでチェンジ
            if (outs >= 3) {
                recordLobAndSwitchHalfInning(isTop)
            }
        }

        // 試合終了時（3アウト未満のサヨナラ・コールド・時間切れ終了）の残塁を計上
        if (game.isFinished && outs < 3) {
            val lobRunners = listOfNotNull(runner1, runner2, runner3)
            if (isTop) visitorStats.leftOnBase += lobRunners.size else homeStats.leftOnBase += lobRunners.size
            lobRunners.forEach { id ->
                if (isValidPlayerId(id)) getBatter(id).leftOnBase++
            }
        }

        // イニング別得点計算
        val maxInningReached = maxOf(inning, sortedRecords.maxOfOrNull { it.inning } ?: 1)
        val visitorScores = (1..maxInningReached).map { inn ->
            sortedRecords.filter { it.inning == inn && it.isTop && !PlayClassification.isNeutralizedAfterThirdOut(it) }.sumOf { it.runsScored }
        }
        val homeScores = (1..maxInningReached).map { inn ->
            sortedRecords.filter { it.inning == inn && !it.isTop && !PlayClassification.isNeutralizedAfterThirdOut(it) }.sumOf { it.runsScored }
        }
        val visitorBattedInnings = sortedRecords
            .filter { it.isTop && resolveEventType(it) != PitchRecord.EVENT_INNING_CHANGE }
            .map { it.inning }
            .toSet()
        val homeBattedInnings = sortedRecords
            .filter { !it.isTop && resolveEventType(it) != PitchRecord.EVENT_INNING_CHANGE }
            .map { it.inning }
            .toSet()

        return LiveGameState(
            inning = inning,
            isTop = isTop,
            outs = outs,
            balls = balls,
            strikes = strikes,
            runner1 = runner1,
            runner2 = runner2,
            runner3 = runner3,
            visitorBatterIndex = visitorBatterIndex,
            homeBatterIndex = homeBatterIndex,
            visitorInningScores = visitorScores,
            homeInningScores = homeScores,
            visitorBattedInnings = visitorBattedInnings,
            homeBattedInnings = homeBattedInnings,
            visitorTeamStats = visitorStats.toImmutable(),
            homeTeamStats = homeStats.toImmutable(),
            batterStatsMap = batterStats.mapValues { it.value.toImmutable() },
            pitcherStatsMap = pitcherStats.mapValues { it.value.toImmutable() },
            currentAtBatPitchCount = currentAtBatPitches,
            currentInningBatterCount = currentInningBatterCount,
            overCountPitchesInAtBat = overCountPitchesInAtBat
        )
    }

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
    ): ScoreSheetModel = ScoreSheetModelBuilder.buildScoreSheetModel(
        isTop, game, visitorTeam, homeTeam, lineups, allPlayers, pitchRecords, overrideInnings
    )

    /** 守備側記録から守備位置番号ごとの刺殺・補殺・失策を集計し、ラインナップ経由で打順へ変換する */
    internal fun computeFieldingByOrder(
        records: List<PitchRecord>,
        lineups: List<GameLineup>
    ): Map<Int, FieldingSummary> = ScoreSheetModelBuilder.computeFieldingByOrder(records, lineups)

    /**
     * 同じ進塁小部屋に複数の進塁イベントが重なった場合、既存表記を上書きせず「→」で連結する。
     * 例: existing="(4)S", next="(5)" -> "(4)S→(5)"
     */
    internal fun appendAdvanceCause(existing: String?, next: String): String =
        ScoreSheetModelBuilder.appendAdvanceCause(existing, next)

    // ── 内部ヘルパー ──

    private data class AppliedRunners(
        val r1: Long?,
        val r2: Long?,
        val r3: Long?,
        val outsAdded: Int,
        val scoredIds: List<Long> = emptyList()
    )

    private fun applyRunnerMovements(
        movements: List<RunnerMovement>,
        prevR1: Long?,
        prevR2: Long?,
        prevR3: Long?
    ): AppliedRunners {
        var n1: Long? = null
        var n2: Long? = null
        var n3: Long? = null
        var outsAdded = 0
        val movedFromBases = mutableSetOf<Int>()
        val scoredIds = mutableListOf<Long>()

        for (mv in movements) {
            movedFromBases.add(mv.fromBase)
            if (mv.isOut) outsAdded++
        }
        // 未記載の既存走者を「その塁に留まる移動」として先に組み込み、押し出し解決できるようにする
        val implicitStays = buildList {
            if (3 !in movedFromBases && prevR3 != null) add(RunnerMovement(playerId = prevR3, fromBase = 3, toBase = 3))
            if (2 !in movedFromBases && prevR2 != null) add(RunnerMovement(playerId = prevR2, fromBase = 2, toBase = 2))
            if (1 !in movedFromBases && prevR1 != null) add(RunnerMovement(playerId = prevR1, fromBase = 1, toBase = 1))
        }
        // 先行走者から順に処理し、後続走者との同塁衝突を検知して押し出し保護する
        val safeSorted = (implicitStays + movements.filter { !it.isOut }).sortedByDescending { it.fromBase }

        fun placeRunner(base: Int, playerId: Long) {
            when (base) {
                1 -> {
                    val existing = n1
                    n1 = playerId
                    if (existing != null && existing != playerId) placeRunner(2, existing)
                }
                2 -> {
                    val existing = n2
                    n2 = playerId
                    if (existing != null && existing != playerId) placeRunner(3, existing)
                }
                3 -> {
                    val existing = n3
                    n3 = playerId
                    if (existing != null && existing != playerId) scoredIds.add(existing)
                }
            }
        }
        for (mv in safeSorted) {
            if (mv.toBase in 1..3) {
                placeRunner(mv.toBase, mv.playerId)
            }
        }

        return AppliedRunners(n1, n2, n3, outsAdded, scoredIds)
    }

    private data class WalkResult(val r1: Long?, val r2: Long?, val r3: Long?, val scoredIds: List<Long>)

    private fun applyWalk(record: PitchRecord, r1: Long?, r2: Long?, r3: Long?): WalkResult {
        val batterId = record.batterId
        return when {
            r1 == null -> WalkResult(batterId, r2, r3, emptyList())
            r2 == null -> WalkResult(batterId, r1, r3, emptyList())
            r3 == null -> WalkResult(batterId, r1, r2, emptyList())
            else -> WalkResult(batterId, r1, r2, listOfNotNull(r3))
        }
    }

    private fun applyLegacyAtBat(
        record: PitchRecord,
        effType: String?,
        prevR1: Long?,
        prevR2: Long?,
        prevR3: Long?
    ): AppliedRunners {
        val outsAdded = PlayClassification.computeOutsRecorded(record)

        val status = record.runnerStatusAfter
        val batterId = record.batterId
        val a1 = status.getOrNull(0) == '1'
        val a2 = status.getOrNull(1) == '1'
        val a3 = status.getOrNull(2) == '1'

        val n1 = if (a1) {
            if (effType == "アウト" && prevR1 != null) prevR1 else batterId
        } else null
        val n2 = if (a2) {
            when {
                record.playResultDetail == "二塁打" || record.playResultDetail == "エンタイトル二塁打" -> batterId
                prevR1 != null && prevR1 != n1 -> prevR1
                prevR2 != null -> prevR2
                else -> batterId
            }
        } else null
        val n3 = if (a3) {
            when {
                record.playResultDetail == "三塁打" -> batterId
                prevR2 != null && prevR2 != n2 -> prevR2
                prevR1 != null && prevR1 != n1 && prevR1 != n2 -> prevR1
                prevR3 != null -> prevR3
                else -> batterId
            }
        } else null

        val scored = mutableListOf<Long>()
        if (record.runsScored > 0) {
            val isHr = record.playResultDetail == "本塁打" || record.playResultDetail == "ランニング本塁打"
            val candidates = listOfNotNull(prevR3, prevR2, prevR1, if (isHr) batterId else null)
                .filter { it != n1 && it != n2 && it != n3 }
            scored.addAll(candidates.take(record.runsScored))
        }
        return AppliedRunners(n1, n2, n3, outsAdded, scored)
    }

    private fun applyLegacyRunnerEvent(
        record: PitchRecord,
        effType: String?,
        prevR1: Long?,
        prevR2: Long?,
        prevR3: Long?
    ): AppliedRunners {
        val outsAdded = PlayClassification.computeOutsRecorded(record)
        val status = record.runnerStatusAfter
        val targetId = record.batterId
        val n3 = if (status.getOrNull(2) == '1') {
            when {
                prevR3 != null && prevR3 != targetId -> prevR3
                prevR2 != null && (prevR2 == targetId || status.getOrNull(1) == '0') -> prevR2
                prevR1 != null && prevR1 == targetId -> prevR1
                else -> targetId
            }
        } else null
        val n2 = if (status.getOrNull(1) == '1') {
            when {
                prevR2 != null && prevR2 != targetId -> prevR2
                prevR1 != null && (prevR1 == targetId || status.getOrNull(0) == '0') -> prevR1
                else -> targetId
            }
        } else null
        val n1 = if (status.getOrNull(0) == '1') {
            prevR1 ?: targetId
        } else null
        val scored = mutableListOf<Long>()
        if (record.runsScored > 0) {
            val candidates = listOfNotNull(prevR3, prevR2, prevR1)
                .filter { it != n1 && it != n2 && it != n3 }
            scored.addAll(candidates.take(record.runsScored))
        }
        return AppliedRunners(n1, n2, n3, outsAdded, scored)
    }

    private class MutableTeamStats {
        var runs = 0; var atBats = 0; var hits = 0; var rbi = 0; var errors = 0
        var walks = 0; var strikeouts = 0; var sacrifices = 0; var stolenBases = 0
        var leftOnBase = 0; var doublePlays = 0
        fun toImmutable() = TeamBoxStats(runs, atBats, hits, rbi, errors, walks, strikeouts, sacrifices, stolenBases, leftOnBase, doublePlays)
    }

    private class MutableBatterStats(val playerId: Long) {
        var plateAppearances = 0; var atBats = 0; var hits = 0
        var doubles = 0; var triples = 0; var homeRuns = 0
        var rbi = 0; var runs = 0; var walks = 0; var strikeouts = 0
        var sacrifices = 0; var stolenBases = 0
        var sacrificeBunts = 0; var sacrificeFlies = 0; var leftOnBase = 0
        var hbp = 0
        fun toImmutable() = BatterGameStats(
            playerId, plateAppearances, atBats, hits, doubles, triples, homeRuns,
            rbi, runs, walks, strikeouts, sacrifices, stolenBases,
            sacrificeBunts, sacrificeFlies, leftOnBase, hbp
        )
    }

    private class MutablePitcherStats(val playerId: Long) {
        var pitchCount = 0; var strikes = 0; var balls = 0; var outsRecorded = 0
        var hitsAllowed = 0; var walksAllowed = 0; var strikeouts = 0; var runsAllowed = 0
        var wildPitches = 0; var balks = 0; var earnedRuns = 0; var hbpAllowed = 0
        fun toImmutable() = PitcherGameStats(
            playerId, pitchCount, strikes, balls, outsRecorded,
            hitsAllowed, walksAllowed, strikeouts, runsAllowed,
            wildPitches, balks, earnedRuns, hbpAllowed
        )
    }
}
