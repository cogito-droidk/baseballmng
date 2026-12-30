package com.example.baseballscoresheet.data

import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * フィルタ条件・試合詳細・出欠データから選手の6軸レーダー能力値と特殊能力バッジを算出する。
 * プレー結果の分類は必ず PlayClassification を単一ソースとして参照する。
 */
object PlayerAbilityCalculator {

    private val POSITION_NAME_TO_NUMBER: Map<String, Int> = mapOf(
        "ピッチャー" to 1, "投" to 1, "投手" to 1,
        "キャッチャー" to 2, "捕" to 2, "捕手" to 2,
        "ファースト" to 3, "一" to 3, "一塁手" to 3,
        "セカンド" to 4, "二" to 4, "二塁手" to 4,
        "サード" to 5, "三" to 5, "三塁手" to 5,
        "ショート" to 6, "遊" to 6, "遊撃手" to 6,
        "レフト" to 7, "左" to 7, "左翼手" to 7,
        "センター" to 8, "中" to 8, "中堅手" to 8,
        "ライト" to 9, "右" to 9, "右翼手" to 9,
        "中セン" to 10, "中セ" to 10
    )

    private val POSITION_NUMBER_TO_CANONICAL: Map<Int, String> = mapOf(
        1 to "ピッチャー", 2 to "キャッチャー", 3 to "ファースト",
        4 to "セカンド", 5 to "サード", 6 to "ショート",
        7 to "レフト", 8 to "センター", 9 to "ライト",
        10 to "中セン"
    )

    private data class MutableExtraAcc(
        val participatedGameIds: MutableSet<Long> = mutableSetOf(),
        val hitsByGame: MutableMap<Long, Int> = mutableMapOf(),
        var basesLoadedHits: Int = 0,
        var twoOutHits: Int = 0,
        var leadoffHits: Int = 0,
        var goAheadOrTieHits: Int = 0,
        var walkOffHits: Int = 0,
        var pinchHits: Int = 0,
        var infieldHits: Int = 0,
        var pullHits: Int = 0,
        var oppositeHits: Int = 0,
        var centerHits: Int = 0,
        var completeGames: Int = 0,
        var shutouts: Int = 0,
        var scorelessStarts: Int = 0,
        var scorelessReliefGames: Int = 0,
        var saveLikeGames: Int = 0,
        var pinchEscapeCount: Int = 0,
        val positionsPlayed: MutableSet<String> = mutableSetOf(),
        val catcherGameIds: MutableSet<Long> = mutableSetOf(),
        val infieldGameIds: MutableSet<Long> = mutableSetOf(),
        val outfieldGameIds: MutableSet<Long> = mutableSetOf(),
        val defensiveGameIds: MutableSet<Long> = mutableSetOf(),
        val errorsByGame: MutableMap<Long, Int> = mutableMapOf(),
        var defensiveErrors: Int = 0,
        var assists: Int = 0,
        var outfieldAssists: Int = 0,
        var doublePlays: Int = 0,
        var caughtStealingAssists: Int = 0,
        var catcherPassedBalls: Int = 0
    )

    fun calculateAll(
        teams: List<Team>,
        players: List<Player>,
        games: List<Game>,
        pitchRecords: List<PitchRecord>,
        lineups: List<GameLineup>,
        substitutions: List<GameSubstitution>,
        attendanceRecords: List<AttendanceRecord>,
        filter: StatsFilterConfig,
        snapshot: TeamStatsSnapshot,
        risingPlayerIds: Set<Long> = emptySet(),
        referenceDate: Calendar = Calendar.getInstance(),
        currentSeason: TeamSeason? = null
    ): Map<Long, PlayerAbilityProfile> {
        val myTeam = snapshot.myTeam ?: teams.firstOrNull { it.isMyTeam } ?: return emptyMap()
        val myPlayers = players.filter { it.teamId == myTeam.id && !it.isTemporary }
        if (myPlayers.isEmpty()) return emptyMap()

        val playerMap = myPlayers.associateBy { it.id }
        val batterMap = snapshot.batters.associateBy { it.playerId }
        val pitcherMap = snapshot.pitchers.associateBy { it.playerId }
        val dateBounds = resolveDateBounds(filter, referenceDate, currentSeason)
        val filteredGames = filterGames(games, myTeam.id, filter, dateBounds)
        val sortedGamesAsc = filteredGames.sortedWith(compareBy<Game> { it.date }.thenBy { it.id })

        val recordsByGame = pitchRecords.groupBy { it.gameId }
        val lineupsByGame = lineups.groupBy { it.gameId }
        val subsByGame = substitutions.groupBy { it.gameId }
        val accMap = myPlayers.associate { it.id to MutableExtraAcc() }

        for (game in sortedGamesAsc) {
            val myTeamIsHome = game.homeTeamId == myTeam.id
            val gameLineups = lineupsByGame[game.id].orEmpty().filter { it.teamId == myTeam.id }
            val gameSubs = subsByGame[game.id].orEmpty().filter { it.teamId == myTeam.id }
            val gameRecords = recordsByGame[game.id].orEmpty().sortedBy { it.id }

            val fielderByPos = mutableMapOf<Int, Long>()
            for (lu in gameLineups) {
                val acc = accMap[lu.playerId] ?: continue
                val posNum = POSITION_NAME_TO_NUMBER[lu.position.trim()]
                if (lu.isStarter || lu.battingOrder > 0 || posNum != null) acc.participatedGameIds.add(game.id)
                if (posNum != null) {
                    registerPosition(acc, game.id, posNum)
                    if (lu.isStarter) fielderByPos[posNum] = lu.playerId
                }
            }

            val pinchHittersPending = mutableSetOf<Long>()
            for (sub in gameSubs) {
                accMap[sub.inPlayerId]?.let { inAcc ->
                    inAcc.participatedGameIds.add(game.id)
                    POSITION_NAME_TO_NUMBER[sub.newPosition.trim()]?.let { registerPosition(inAcc, game.id, it) }
                    if (sub.type == "代打") pinchHittersPending.add(sub.inPlayerId)
                }
            }

            if (game.manualStats != null && gameRecords.isEmpty()) {
                game.manualStats.batterLines.forEach { bLine ->
                    accMap[bLine.playerId]?.let { acc ->
                        acc.participatedGameIds.add(game.id)
                        if (bLine.gamesPlayed <= 1) acc.hitsByGame[game.id] = (acc.hitsByGame[game.id] ?: 0) + bLine.hits
                    }
                }
                game.manualStats.pitcherLines.forEach { pLine ->
                    accMap[pLine.playerId]?.let { acc ->
                        acc.participatedGameIds.add(game.id)
                        acc.positionsPlayed.add("ピッチャー")
                    }
                }
                continue
            }

            processScoreSheetGame(
                game = game, myTeamIsHome = myTeamIsHome, records = gameRecords, subs = gameSubs,
                initialFielders = fielderByPos, pinchHittersPending = pinchHittersPending,
                playerMap = playerMap, accMap = accMap
            )
        }

        val filteredAttendance = attendanceRecords.filter { rec ->
            rec.teamId == myTeam.id &&
                SeasonLogic.isDateInBounds(rec.date, dateBounds.first, dateBounds.second) &&
                (filter.divisionId == null || rec.divisionIds.isEmpty() || filter.divisionId in rec.divisionIds)
        }
        val seasonGamesTotal = snapshot.filteredGameCount.coerceAtLeast(filteredGames.size)
        val gameOrderAsc = sortedGamesAsc.map { it.id }
        val filteredGameIdSet = filteredGames.map { it.id }.toSet()
        val weightedCountsMap = BattingSkillEstimator.aggregateFromRecords(
            pitchRecords = pitchRecords.filter { it.gameId in filteredGameIdSet },
            games = filteredGames,
            teamId = myTeam.id,
            useTimeDecay = true
        )
        val lowerOrderPrior = BattingSkillEstimator.computeLowerOrderPrior(
            countsMap = weightedCountsMap,
            teamPlayerIds = myPlayers.map { it.id }.toSet()
        )

        return myPlayers.associate { player ->
            val acc = accMap[player.id] ?: MutableExtraAcc()
            val batter = batterMap[player.id]
            val pitcher = pitcherMap[player.id]
            val gamesPlayed = maxOf(batter?.games ?: 0, pitcher?.games ?: 0, acc.participatedGameIds.size)
            val (multiHit, threeHit, hitStreak) = computeHitGameMetrics(gameOrderAsc, acc.hitsByGame, batter?.recentGames.orEmpty())
            val (errorlessGames, errorlessStreak) = computeErrorlessMetrics(gameOrderAsc, acc.defensiveGameIds, acc.errorsByGame)

            var presentCount = 0
            var totalEvents = 0
            for (att in filteredAttendance) {
                val status = att.playerStatuses[player.id] ?: continue
                totalEvents++
                if (status == AttendanceStatus.PRESENT) presentCount++
            }
            val attendanceRate = if (totalEvents > 0) presentCount.toDouble() / totalEvents else 0.0

            val input = PlayerAbilityInput(
                player = player, batterStats = batter, pitcherStats = pitcher,
                gamesPlayed = gamesPlayed, multiHitGames = multiHit, threeHitGames = threeHit,
                maxHitStreak = hitStreak, basesLoadedHits = acc.basesLoadedHits, twoOutHits = acc.twoOutHits,
                leadoffHits = acc.leadoffHits, goAheadOrTieHits = acc.goAheadOrTieHits,
                walkOffHits = acc.walkOffHits, pinchHits = acc.pinchHits, infieldHits = acc.infieldHits,
                pullHits = acc.pullHits, oppositeHits = acc.oppositeHits, centerHits = acc.centerHits,
                completeGames = acc.completeGames, shutouts = acc.shutouts, scorelessStarts = acc.scorelessStarts,
                scorelessReliefGames = acc.scorelessReliefGames, saveLikeGames = acc.saveLikeGames,
                pinchEscapeCount = acc.pinchEscapeCount, positionsPlayed = acc.positionsPlayed.toSet(),
                infieldGames = acc.infieldGameIds.size, outfieldGames = acc.outfieldGameIds.size,
                defensiveErrors = acc.defensiveErrors, errorlessGames = errorlessGames,
                maxErrorlessStreak = errorlessStreak, assists = acc.assists, outfieldAssists = acc.outfieldAssists,
                doublePlays = acc.doublePlays, catcherGames = acc.catcherGameIds.size,
                caughtStealingAssists = acc.caughtStealingAssists, catcherPassedBalls = acc.catcherPassedBalls, attendanceCount = presentCount,
                attendanceTotalEvents = totalEvents, attendanceRate = attendanceRate,
                isRisingTrend = player.id in risingPlayerIds, seasonGamesTotal = seasonGamesTotal,
                baseInnings = filter.baseInnings,
                weightedCounts = weightedCountsMap[player.id],
                lowerOrderPrior = lowerOrderPrior
            )

            val radar = computeRadar(input)
            val evaluated = evaluateBadges(input)
            val unlocked = evaluated.filter { it.isUnlocked }
                .sortedWith(compareByDescending<EvaluatedSpecialBadge> { it.definition.tier.rank }.thenBy { it.definition.category.ordinal })
            val nextGoals = evaluated.filter { !it.isUnlocked && it.nextHint != null }
                .sortedWith(compareByDescending<EvaluatedSpecialBadge> { it.progressRatio }.thenBy { it.definition.tier.rank })
                .take(5)
            val evaluatedNegatives = evaluateNegativeBadges(input)
            val unlockedNegatives = evaluatedNegatives.filter { it.isUnlocked }

            player.id to PlayerAbilityProfile(
                player = player,
                radar = radar,
                badges = evaluated,
                unlockedBadges = unlocked,
                nextGoalHints = nextGoals,
                negativeBadges = evaluatedNegatives,
                unlockedNegativeBadges = unlockedNegatives
            )
        }
    }

    private fun processScoreSheetGame(
        game: Game,
        myTeamIsHome: Boolean,
        records: List<PitchRecord>,
        subs: List<GameSubstitution>,
        initialFielders: MutableMap<Int, Long>,
        pinchHittersPending: MutableSet<Long>,
        playerMap: Map<Long, Player>,
        accMap: Map<Long, MutableExtraAcc>
    ) {
        if (records.isEmpty()) return

        val fielders = initialFielders.toMutableMap()
        val subsByHalfInning = subs.groupBy { it.inning to it.isTop }
        val appliedSubKeys = mutableSetOf<Pair<Int, Boolean>>()

        var myScore = 0
        var oppScore = 0
        val seenLeadoffHalfInning = mutableSetOf<Pair<Int, Boolean>>()
        val pitcherOrder = mutableListOf<Long>()
        val pitcherOuts = mutableMapOf<Long, Int>()
        val pitcherRuns = mutableMapOf<Long, Int>()
        var totalDefensiveOuts = 0
        var maxDefensiveInning = 0
        val finalInningPitchers = mutableSetOf<Long>()

        var currentDefHalfKey: Pair<Int, Boolean>? = null
        val pitchingTracker = PitchingResponsibilityTracker()
        val halfInningPinchPitchers = mutableSetOf<Long>()
        val halfInningScoredPitchers = mutableSetOf<Long>()
        val halfInningFacedPitchers = mutableSetOf<Long>()

        fun flushDefensiveHalfInning() {
            for (pid in halfInningPinchPitchers) {
                if (pid !in halfInningScoredPitchers && pid in halfInningFacedPitchers) {
                    accMap[pid]?.let { it.pinchEscapeCount++ }
                }
            }
            halfInningPinchPitchers.clear()
            halfInningScoredPitchers.clear()
            halfInningFacedPitchers.clear()
            pitchingTracker.reset()
        }

        val lastMyHitId = records.lastOrNull { rec ->
            val myAttack = (myTeamIsHome && !rec.isTop) || (!myTeamIsHome && rec.isTop)
            myAttack && PlayClassification.isHit(rec)
        }?.id

        for (rec in records) {
            val halfKey = rec.inning to rec.isTop
            if (appliedSubKeys.add(halfKey)) {
                subsByHalfInning[halfKey].orEmpty().forEach { sub ->
                    POSITION_NAME_TO_NUMBER[sub.newPosition.trim()]?.let { fielders[it] = sub.inPlayerId }
                }
            }

            val myAttack = (myTeamIsHome && !rec.isTop) || (!myTeamIsHome && rec.isTop)
            if (myAttack) {
                if (currentDefHalfKey != null) {
                    flushDefensiveHalfInning()
                    currentDefHalfKey = null
                }
                val bAcc = accMap[rec.batterId]
                bAcc?.participatedGameIds?.add(game.id)
                val isPa = PlayClassification.isPlateAppearance(rec)
                val isHit = PlayClassification.isHit(rec)
                val isLeadoffPa = isPa && seenLeadoffHalfInning.add(halfKey)

                if (bAcc != null && isHit) {
                    bAcc.hitsByGame[game.id] = (bAcc.hitsByGame[game.id] ?: 0) + 1
                    if (rec.runnerStatusBefore == "111") bAcc.basesLoadedHits++
                    if (rec.outsBefore == 2) bAcc.twoOutHits++
                    if (isLeadoffPa) bAcc.leadoffHits++
                    if (rec.runsScored > 0 && myScore <= oppScore && myScore + rec.runsScored >= oppScore) bAcc.goAheadOrTieHits++
                    val isWalkOffSituation = game.endReason == "サヨナラ" && myTeamIsHome && !rec.isTop
                    if (isWalkOffSituation && rec.id == lastMyHitId && myScore + rec.runsScored > oppScore) {
                        bAcc.walkOffHits++
                    }
                    if (rec.batterId in pinchHittersPending) bAcc.pinchHits++
                    if (rec.isBuntHit || (rec.playResultDetail == "単打" && rec.fielderInvolved in 1..6)) bAcc.infieldHits++
                    rec.fielderInvolved?.let { fielder ->
                        val throwBat = playerMap[rec.batterId]?.throwBat.orEmpty()
                        val isSwitchBat = throwBat.contains("両打")
                        val isLeftBat = throwBat.contains("左打")
                        when (fielder) {
                            1, 2, 8 -> bAcc.centerHits++
                            5, 6, 7 -> when {
                                isSwitchBat -> Unit
                                isLeftBat -> bAcc.oppositeHits++
                                else -> bAcc.pullHits++
                            }
                            3, 4, 9 -> when {
                                isSwitchBat -> Unit
                                isLeftBat -> bAcc.pullHits++
                                else -> bAcc.oppositeHits++
                            }
                        }
                    }
                }
                if (isPa) pinchHittersPending.remove(rec.batterId)
                myScore += rec.runsScored.coerceAtLeast(0)
            } else {
                if (currentDefHalfKey != null && currentDefHalfKey != halfKey) flushDefensiveHalfInning()
                currentDefHalfKey = halfKey
                if (rec.inning > maxDefensiveInning) {
                    maxDefensiveInning = rec.inning
                    finalInningPitchers.clear()
                }

                val isInningChange = rec.eventType == PitchRecord.EVENT_INNING_CHANGE || rec.pitchResult == "チェンジ"
                val isSubstitution = rec.eventType == PitchRecord.EVENT_SUBSTITUTION || rec.pitchResult == "選手交代"
                when {
                    isInningChange -> {
                        flushDefensiveHalfInning()
                        currentDefHalfKey = null
                    }
                    isSubstitution -> applySubstitutionToTracker(pitchingTracker, rec)
                    else -> {
                        val resp = pitchingTracker.processPlay(rec)
                        val pId = rec.pitcherId
                        accMap[pId]?.let { pAcc ->
                            pAcc.participatedGameIds.add(game.id)
                            registerPosition(pAcc, game.id, 1)
                            fielders[1] = pId
                            if (pId !in pitcherOrder) pitcherOrder.add(pId)
                            if (rec.inning == maxDefensiveInning) finalInningPitchers.add(pId)
                            pitcherOuts[pId] = (pitcherOuts[pId] ?: 0) + resp.outsAdded
                            totalDefensiveOuts += resp.outsAdded
                            if (PlayClassification.isPlateAppearance(rec)) halfInningFacedPitchers.add(pId)
                            if (isRisp(rec.runnerStatusBefore)) halfInningPinchPitchers.add(pId)
                        }
                        for (attr in resp.runAttributions.filter { it.runsAllowed > 0 && it.pitcherId in accMap }) {
                            pitcherRuns[attr.pitcherId] = (pitcherRuns[attr.pitcherId] ?: 0) + attr.runsAllowed
                            halfInningScoredPitchers.add(attr.pitcherId)
                        }

                        recordDefensivePlayExtras(
                            gameId = game.id,
                            rec = rec,
                            fielders = fielders,
                            accMap = accMap,
                            isTeeBall = game.isTeeBall,
                            isTossBall = game.isTossBall
                        )
                        oppScore += rec.runsScored.coerceAtLeast(0)
                    }
                }
            }
        }

        if (currentDefHalfKey != null) flushDefensiveHalfInning()

        val starterId = pitcherOrder.firstOrNull()
        if (starterId != null) {
            val starterRuns = pitcherRuns[starterId] ?: 0
            val starterOuts = pitcherOuts[starterId] ?: 0
            if (pitcherOrder.size == 1 && totalDefensiveOuts >= 9) {
                accMap[starterId]?.let {
                    it.completeGames++
                    if (starterRuns == 0) it.shutouts++
                }
            }
            if (starterOuts >= 6 && starterRuns == 0) accMap[starterId]?.let { it.scorelessStarts++ }
        }
        val teamWon = myScore > oppScore
        for (pid in pitcherOrder.drop(1)) {
            val runs = pitcherRuns[pid] ?: 0
            val outs = pitcherOuts[pid] ?: 0
            if (outs >= 3 && runs == 0) accMap[pid]?.let { it.scorelessReliefGames++ }
            val finishedScoreless = pid in finalInningPitchers && runs == 0 && outs >= 1
            if (finishedScoreless && teamWon) {
                accMap[pid]?.let { it.saveLikeGames++ }
            }
        }
    }

    private fun applySubstitutionToTracker(tracker: PitchingResponsibilityTracker, rec: PitchRecord) {
        val subBase = rec.subBase
        val subNewId = rec.subNewPlayerId ?: return
        if (subBase != null && subBase in 1..3 && subNewId > 0L) {
            tracker.onPinchRunner(subBase, subNewId)
        } else if (rec.batterId > 0L) {
            tracker.onPinchHitter(rec.batterId, subNewId)
        }
    }

    private fun recordDefensivePlayExtras(
        gameId: Long,
        rec: PitchRecord,
        fielders: Map<Int, Long>,
        accMap: Map<Long, MutableExtraAcc>,
        isTeeBall: Boolean = false,
        isTossBall: Boolean = false
    ) {
        val validFielders = PlayClassification.validFielderRange(isTeeBall = isTeeBall, isTossBall = isTossBall)
        listOfNotNull(rec.errorFielder, rec.secondaryErrorFielder)
            .filter { it in validFielders }
            .forEach { errPos ->
                val fAcc = fielders[errPos]?.let { accMap[it] } ?: return@forEach
                fAcc.defensiveErrors++
                fAcc.errorsByGame[gameId] = (fAcc.errorsByGame[gameId] ?: 0) + 1
            }

        val isDoublePlay = PlayClassification.computeOutsRecorded(rec) >= 2 || rec.playResultDetail == "併殺打"
        val dpCredited = mutableSetOf<Long>()
        val assistCredited = mutableSetOf<Long>()
        var hasParsedSequence = false
        listOfNotNull(rec.playSequence, rec.runnerOutSequence).forEach { seq ->
            val nums = parseFielderSequence(seq, validFielders)
            if (nums.isNotEmpty()) hasParsedSequence = true
            if (nums.size >= 2) {
                nums.dropLast(1).distinct().forEach { pos ->
                    val fId = fielders[pos] ?: return@forEach
                    if (!assistCredited.add(fId)) return@forEach
                    val fAcc = accMap[fId] ?: return@forEach
                    fAcc.assists++
                    if (pos in 7..10) fAcc.outfieldAssists++
                }
            }
            if (isDoublePlay) {
                nums.distinct().forEach { pos ->
                    val fId = fielders[pos] ?: return@forEach
                    if (dpCredited.add(fId)) accMap[fId]?.let { it.doublePlays++ }
                }
            }
        }
        if (!hasParsedSequence && isDoublePlay) {
            rec.fielderInvolved?.takeIf { it in validFielders }?.let { pos ->
                fielders[pos]?.let { fId ->
                    if (dpCredited.add(fId)) accMap[fId]?.let { it.doublePlays++ }
                }
            }
        }

        val isCaughtStealing = rec.runnerMovements.any { it.isOut && it.cause == "CS" } ||
            rec.playResultDetail == "盗塁死" || rec.playResultDetail == "盗塁失敗"
        if (isCaughtStealing) {
            fielders[2]?.let { catcherId -> accMap[catcherId]?.let { it.caughtStealingAssists++ } }
        }
        if (PlayClassification.isPassedBallRecord(rec)) {
            fielders[2]?.let { catcherId -> accMap[catcherId]?.let { it.catcherPassedBalls++ } }
        }
    }

    /**
     * 6軸レーダーパラメータを 0..99 の範囲で算出する。
     * 少数打席・少数登板での S / 99 カンストを防ぐため、共通 [BattingSkillEstimator] のベイズ平滑化・下位打線基準を適用する。
     */
    fun computeRadar(input: PlayerAbilityInput): PlayerRadarParams {
        val b = input.batterStats
        val p = input.pitcherStats
        val wc = input.weightedCounts
        val prior = input.lowerOrderPrior ?: LowerOrderPrior.DEFAULT

        val wPa = wc?.weightedPa ?: (b?.pa?.toDouble() ?: 0.0)
        val wAb = wc?.weightedAb ?: (b?.ab?.toDouble() ?: 0.0)
        val wHits = wc?.weightedHits ?: (b?.hits?.toDouble() ?: 0.0)
        val wTotalBases = wc?.weightedTotalBases
            ?: ((b?.singles ?: 0) + (b?.doubles ?: 0) * 2 + (b?.triples ?: 0) * 3 + (b?.homeRuns ?: 0) * 4).toDouble()
        val wWalks = wc?.weightedWalksAndHbp ?: (b?.bbAndHbp?.toDouble() ?: 0.0)
        val wStrikeouts = wc?.weightedStrikeouts ?: (b?.strikeouts?.toDouble() ?: 0.0)
        val wSteals = wc?.weightedStolenBases ?: (b?.stolenBases?.toDouble() ?: 0.0)
        val wReach = (wc?.weightedReachCount ?: ((b?.singles ?: 0) + (b?.bbAndHbp ?: 0)).toDouble()).coerceAtLeast(0.0)
        val samplePa = wc?.rawPa ?: (b?.pa ?: 0)

        val contact = if (wAb > 0.0 || (b != null && b.ab > 0)) {
            val effectiveAvg = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wHits,
                weightedTrials = wAb,
                dummyTrials = BattingSkillEstimator.M_ABILITY_CONTACT,
                priorRate = prior.avg
            )
            val effectiveKRate = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wStrikeouts,
                weightedTrials = maxOf(wPa, wAb),
                dummyTrials = BattingSkillEstimator.M_ABILITY_CONTACT,
                priorRate = prior.kRate
            )
            val avgScore = (effectiveAvg / 0.480).coerceIn(0.0, 1.0) * 52.0
            val kBonus = ((0.30 - effectiveKRate).coerceIn(0.0, 0.30) / 0.30) * 14.0
            val volumeBonus = ((b?.hits ?: 0) / 35.0).coerceIn(0.0, 1.0) * 13.0
            (20.0 + avgScore + kBonus + volumeBonus).roundToInt().coerceIn(0, 99)
        } else 30

        val power = if (wAb > 0.0 || (b != null && b.ab > 0)) {
            val extraBases = (wTotalBases - wHits).coerceAtLeast(0.0)
            val effectiveSlg = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wTotalBases,
                weightedTrials = wAb,
                dummyTrials = BattingSkillEstimator.M_ABILITY_POWER,
                priorRate = prior.slg,
                maxValue = 4.0
            )
            val effectiveIso = BattingSkillEstimator.smoothRate(
                weightedSuccesses = extraBases,
                weightedTrials = wAb,
                dummyTrials = BattingSkillEstimator.M_ABILITY_POWER,
                priorRate = prior.iso,
                maxValue = 3.0
            )
            val slgScore = (effectiveSlg / 0.850).coerceIn(0.0, 1.0) * 44.0
            val isoScore = (effectiveIso / 0.380).coerceIn(0.0, 1.0) * 19.0
            val hrBonus = ((b?.homeRuns ?: 0) * 4.5 + input.extraBaseHits * 0.9).coerceAtMost(18.0)
            (18.0 + slgScore + isoScore + hrBonus).roundToInt().coerceIn(0, 99)
        } else 28

        val baseSpeed = if (b != null && (b.games > 0 || input.gamesPlayed > 0)) {
            val games = maxOf(b.games, input.gamesPlayed, 1)
            val effectiveSbRate = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wSteals,
                weightedTrials = wReach,
                dummyTrials = BattingSkillEstimator.M_ABILITY_SPEED,
                priorRate = prior.stealRate
            )
            val effectiveSbPerGame = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wSteals,
                weightedTrials = games.toDouble(),
                dummyTrials = BattingSkillEstimator.M_ABILITY_SPEED,
                priorRate = prior.stealRate,
                maxValue = 4.0
            )
            val sbScore = ((effectiveSbPerGame / 1.4) * 0.6 + (effectiveSbRate / 0.45) * 0.4).coerceIn(0.0, 1.0) * 34.0
            val sbTotalBonus = (b.stolenBases / 25.0).coerceIn(0.0, 1.0) * 24.0
            val extraSpeed = (b.triples * 5.0 + input.infieldHits * 3.0 + b.runs * 0.45).coerceAtMost(21.0)
            (20.0 + sbScore + sbTotalBonus + extraSpeed).roundToInt().coerceIn(0, 99)
        } else 30
        val speed = baseSpeed.coerceIn(0, 99)

        val eye = if (wPa > 0.0 || (b != null && b.pa > 0)) {
            val effectiveObp = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wHits + wWalks,
                weightedTrials = wPa,
                dummyTrials = BattingSkillEstimator.M_ABILITY_EYE,
                priorRate = prior.obp
            )
            val effectiveBbRate = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wWalks,
                weightedTrials = wPa,
                dummyTrials = BattingSkillEstimator.M_ABILITY_EYE,
                priorRate = prior.bbRate
            )
            val obpScore = (effectiveObp / 0.600).coerceIn(0.0, 1.0) * 42.0
            val bbScore = (effectiveBbRate / 0.28).coerceIn(0.0, 1.0) * 25.0
            val paConfidence = ((b?.pa ?: samplePa) / 20.0).coerceIn(0.0, 1.0)
            val pitchBonus = (((b?.pitchesPerPa?.takeIf { it.isFinite() } ?: 3.2) - 2.6).coerceIn(0.0, 2.2) / 2.2) * 12.0 * paConfidence
            (20.0 + obpScore + bbScore + pitchBonus).roundToInt().coerceIn(0, 99)
        } else 30

        val defense = run {
            val games = input.gamesPlayed
            val hasDefenseData = input.defensiveErrors > 0 ||
                input.errorlessGames > 0 ||
                input.assists > 0 ||
                input.doublePlays > 0 ||
                input.caughtStealingAssists > 0 ||
                input.positionsPlayed.any { it != "ピッチャー" && it != "DH" }
            val sampleConfidence = (games / 12.0).coerceIn(0.0, 1.0)
            val cleanScore = if (games > 0 && hasDefenseData) {
                (1.0 - (input.defensiveErrors.toDouble() / games).coerceIn(0.0, 1.0)) * 32.0 * sampleConfidence
            } else 0.0
            val expBonus = (input.errorlessGames * 1.8).coerceAtMost(24.0)
            val versatility = (input.positionsPlayed.size * 3.0).coerceAtMost(12.0)
            val playBonus = (input.assists * 1.2 + input.doublePlays * 4.0 + input.caughtStealingAssists * 4.0).coerceAtMost(13.0)
            val base = if (games > 0 && hasDefenseData) 18.0 else 30.0
            (base + cleanScore + expBonus + versatility + playBonus).roundToInt().coerceIn(0, 99)
        }

        val isPitcherAxis = (p?.outsRecorded ?: 0) >= 3 || (p?.games ?: 0) >= 1
        val sixthAxis = if (isPitcherAxis && p != null) {
            val ip = p.inningsPitched
            val ipConfidence = (ip / 12.0).coerceIn(0.0, 1.0)
            val eraScore = ((6.0 - (p.era?.takeIf { it.isFinite() } ?: 5.0)).coerceIn(0.0, 6.0) / 6.0) * 34.0 * ipConfidence
            val whipScore = ((2.2 - (p.whip?.takeIf { it.isFinite() } ?: 1.8)).coerceIn(0.0, 2.2) / 2.2) * 20.0 * ipConfidence
            val kScore = ((p.kPerBase?.takeIf { it.isFinite() } ?: 0.0) / 8.0).coerceIn(0.0, 1.0) * 17.0 * ipConfidence
            val volumeBonus = (ip / 25.0).coerceIn(0.0, 1.0) * 10.0
            (18.0 + eraScore + whipScore + kScore + volumeBonus).roundToInt().coerceIn(0, 99)
        } else {
            val rbiRuns = (b?.rbi ?: 0) + (b?.runs ?: 0)
            val smallBall = (b?.sacHits ?: 0) + (b?.sacFlies ?: 0)
            val effectiveRisp = BattingSkillEstimator.smoothRate(
                weightedSuccesses = wc?.weightedRispHits ?: 0.0,
                weightedTrials = wc?.weightedRispAb ?: 0.0,
                dummyTrials = BattingSkillEstimator.M_ABILITY_RISP,
                priorRate = prior.rispAvg
            )
            val rispScore = (effectiveRisp / 0.450).coerceIn(0.0, 1.0) * 14.0
            val prodScore = (rbiRuns / 40.0).coerceIn(0.0, 1.0) * 24.0
            val smallScore = (smallBall * 3.5).coerceAtMost(13.0)
            val attendConfidence = (input.attendanceTotalEvents / 10.0).coerceIn(0.0, 1.0)
            val attendScore = (input.attendanceRate * 15.0 * attendConfidence).coerceIn(0.0, 15.0)
            val gamesScore = (input.gamesPlayed / 25.0).coerceIn(0.0, 1.0) * 13.0
            (20.0 + prodScore + rispScore + smallScore + attendScore + gamesScore).roundToInt().coerceIn(0, 99)
        }

        val hasEnoughBatting = samplePa >= BattingSkillEstimator.LOW_SAMPLE_PA_THRESHOLD
        val hasEnoughPitching = isPitcherAxis && p != null && p.inningsPitched >= BattingSkillEstimator.LOW_SAMPLE_IP_THRESHOLD
        val isLowSample = !hasEnoughBatting && !hasEnoughPitching

        return PlayerRadarParams(
            contact = contact,
            power = power,
            speed = speed,
            eye = eye,
            defense = defense,
            pitchingOrContribution = sixthAxis,
            isPitcherAxis = isPitcherAxis,
            isLowSample = isLowSample,
            samplePlateAppearances = samplePa
        )
    }

    /**
     * カタログ内の全特殊能力バッジを評価する。
     */
    fun evaluateBadges(input: PlayerAbilityInput): List<EvaluatedSpecialBadge> {
        return PlayerAbilityCatalog.allBadges.map { def ->
            val rawValue = def.evaluator(input)
            if (!rawValue.isFinite()) {
                return@map EvaluatedSpecialBadge(def, isUnlocked = false, currentValue = 0.0, progressRatio = 0f, nextHint = null)
            }
            val currentValue = rawValue
            val meetsSample = def.minSampleEvaluator?.invoke(input) ?: true
            val isUnlocked = meetsSample && if (def.lowerIsBetter) {
                currentValue <= def.targetValue
            } else {
                currentValue >= def.targetValue
            }
            val progressRatio = when {
                isUnlocked -> 1f
                !meetsSample -> 0f
                def.lowerIsBetter -> if (currentValue <= 0.0) 1f else (def.targetValue / currentValue).toFloat().coerceIn(0f, 0.99f)
                def.targetValue <= 0.0 -> 0f
                else -> (currentValue / def.targetValue).toFloat().coerceIn(0f, 0.99f)
            }
            val nextHint = if (!isUnlocked) buildNextHint(def, currentValue, meetsSample, progressRatio) else null
            EvaluatedSpecialBadge(def, isUnlocked, currentValue, progressRatio, nextHint)
        }
    }

    /**
     * オプトイン表示用の課題（マイナス）能力バッジを評価する。
     */
    fun evaluateNegativeBadges(input: PlayerAbilityInput): List<EvaluatedSpecialBadge> {
        return PlayerAbilityCatalog.negativeBadges.map { def ->
            val rawValue = def.evaluator(input)
            if (!rawValue.isFinite()) {
                return@map EvaluatedSpecialBadge(def, isUnlocked = false, currentValue = 0.0, progressRatio = 0f, nextHint = null)
            }
            val currentValue = rawValue
            val meetsSample = def.minSampleEvaluator?.invoke(input) ?: true
            val isTriggered = meetsSample && if (def.lowerIsBetter) {
                currentValue <= def.targetValue
            } else {
                currentValue >= def.targetValue
            }
            val progressRatio = if (isTriggered) 1f else 0f
            EvaluatedSpecialBadge(
                definition = def,
                isUnlocked = isTriggered,
                currentValue = currentValue,
                progressRatio = progressRatio,
                nextHint = null
            )
        }
    }

    private fun buildNextHint(
        def: SpecialBadgeDefinition,
        currentValue: Double,
        meetsSample: Boolean,
        progressRatio: Float
    ): String? {
        if (!meetsSample) return null
        if (def.lowerIsBetter) {
            if (progressRatio < 0.5f) return null
            val diff = (currentValue - def.targetValue).coerceAtLeast(0.0)
            val diffText = String.format(Locale.US, "%.2f", diff)
            return "あと${diffText}${def.unit}改善で『${def.name}』！"
        }
        val remaining = (def.targetValue - currentValue).coerceAtLeast(0.0)
        if (remaining <= 0.0) return null
        if (def.targetValue == 1.0 && def.unit.isNotEmpty()) return "あと1${def.unit}で『${def.name}』！"
        if (progressRatio < 0.25f) return null
        return when {
            def.unit == "%" -> "あと${ceil(remaining * 100.0).toInt().coerceAtLeast(1)}%で『${def.name}』！"
            def.targetValue < 2.0 && def.unit.isEmpty() -> {
                val diffText = if (remaining >= 1.0) {
                    String.format(Locale.US, "%.3f", remaining)
                } else {
                    String.format(Locale.US, ".%03d", (remaining * 1000.0).roundToInt().coerceIn(1, 999))
                }
                "あと${diffText}で『${def.name}』！"
            }
            def.targetValue == def.targetValue.roundToInt().toDouble() -> {
                "あと${ceil(remaining).toInt().coerceAtLeast(1)}${def.unit}で『${def.name}』！"
            }
            else -> "あと${String.format(Locale.US, "%.1f", remaining)}${def.unit}で『${def.name}』！"
        }
    }

    private fun registerPosition(acc: MutableExtraAcc, gameId: Long, posNum: Int) {
        POSITION_NUMBER_TO_CANONICAL[posNum]?.let { acc.positionsPlayed.add(it) }
        acc.defensiveGameIds.add(gameId)
        when (posNum) {
            2 -> acc.catcherGameIds.add(gameId)
            in 3..6 -> acc.infieldGameIds.add(gameId)
            in 7..10 -> acc.outfieldGameIds.add(gameId)
        }
    }

    private fun computeHitGameMetrics(
        gameOrderAsc: List<Long>,
        hitsByGame: Map<Long, Int>,
        recentGames: List<RecentBatterGameBrief>
    ): Triple<Int, Int, Int> {
        val mergedHits = mutableMapOf<Long, Int>()
        recentGames.forEach { mergedHits[it.gameId] = it.hits }
        hitsByGame.forEach { (gid, hits) -> mergedHits[gid] = maxOf(mergedHits[gid] ?: 0, hits) }
        val multi = mergedHits.values.count { it >= 2 }
        val three = mergedHits.values.count { it >= 3 }
        var streak = 0
        var maxStreak = 0
        val orderedIds = gameOrderAsc.ifEmpty { recentGames.sortedBy { it.date }.map { it.gameId } }
        for (gid in orderedIds) {
            val hits = mergedHits[gid] ?: continue
            if (hits > 0) {
                streak++
                if (streak > maxStreak) maxStreak = streak
            } else streak = 0
        }
        return Triple(multi, three, maxStreak)
    }

    private fun computeErrorlessMetrics(
        gameOrderAsc: List<Long>,
        defensiveGameIds: Set<Long>,
        errorsByGame: Map<Long, Int>
    ): Pair<Int, Int> {
        var errorless = 0
        var streak = 0
        var maxStreak = 0
        for (gid in gameOrderAsc) {
            if (gid !in defensiveGameIds) continue
            if ((errorsByGame[gid] ?: 0) == 0) {
                errorless++
                streak++
                if (streak > maxStreak) maxStreak = streak
            } else streak = 0
        }
        return errorless to maxStreak
    }

    private fun parseFielderSequence(seq: String, validFielders: IntRange = 1..10): List<Int> =
        seq.split("-", "・", ".", " ", "→").mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n in validFielders } }

    private fun isRisp(runnerStatusBefore: String): Boolean =
        runnerStatusBefore.length >= 3 && (runnerStatusBefore[1] == '1' || runnerStatusBefore[2] == '1')

    private fun filterGames(
        games: List<Game>,
        myTeamId: Long,
        filter: StatsFilterConfig,
        dateBounds: Pair<String?, String?>
    ): List<Game> {
        val base = games
            .filter { game ->
                val involvesMyTeam = game.homeTeamId == myTeamId || game.visitorTeamId == myTeamId
                involvesMyTeam &&
                    (game.isFinished || game.manualStats != null) &&
                    matchesGameType(game, filter.gameType) &&
                    SeasonLogic.isDateInBounds(game.date, dateBounds.first, dateBounds.second) &&
                    (filter.tournamentName.isBlank() || game.tournamentName.trim() == filter.tournamentName.trim()) &&
                    (filter.divisionId == null || game.divisionId == filter.divisionId)
            }
            .sortedWith(compareByDescending<Game> { it.date }.thenByDescending { it.id })

        return filter.recentGamesLimit?.takeIf { it > 0 }?.let { limit ->
            base.filterNot { g ->
                val override = g.manualStats?.gameCountOverride
                override != null && (override > 1 || override == 0)
            }.take(limit)
        } ?: base
    }

    private fun matchesGameType(game: Game, filter: StatsGameTypeFilter): Boolean = when (filter) {
        StatsGameTypeFilter.ALL -> true
        StatsGameTypeFilter.REGULAR -> !game.isTeeBall && !game.isTossBall
        StatsGameTypeFilter.TEE_BALL -> game.isTeeBall
        StatsGameTypeFilter.TOSS_BALL -> game.isTossBall
    }

    private fun resolveDateBounds(
        filter: StatsFilterConfig,
        ref: Calendar,
        currentSeason: TeamSeason? = null
    ): Pair<String?, String?> {
        val year = ref.get(Calendar.YEAR)
        val month = ref.get(Calendar.MONTH) + 1
        return when (filter.period) {
            StatsPeriodFilter.THIS_FISCAL_YEAR -> SeasonLogic.resolveFiscalYearDateBounds(currentSeason, ref)
            StatsPeriodFilter.ALL -> null to null
            StatsPeriodFilter.THIS_YEAR -> {
                String.format(Locale.US, "%04d-01-01", year) to String.format(Locale.US, "%04d-12-31", year)
            }
            StatsPeriodFilter.THIS_MONTH -> {
                val cal = (ref.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                String.format(Locale.US, "%04d-%02d-01", year, month) to
                    String.format(Locale.US, "%04d-%02d-%02d", year, month, lastDay)
            }
            StatsPeriodFilter.LAST_MONTH -> {
                val cal = (ref.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -1)
                }
                val ly = cal.get(Calendar.YEAR)
                val lm = cal.get(Calendar.MONTH) + 1
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                String.format(Locale.US, "%04d-%02d-01", ly, lm) to
                    String.format(Locale.US, "%04d-%02d-%02d", ly, lm, lastDay)
            }
            StatsPeriodFilter.CUSTOM -> {
                filter.customStartDate.takeIf { it.isNotBlank() } to
                    filter.customEndDate.takeIf { it.isNotBlank() }
            }
        }
    }
}
